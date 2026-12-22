#!/usr/bin/env python3
"""
Jev3De on vLLM: the decisions of jev3de.py (the same prompts, the same cue, the same readout), read by vLLM, with the
shared start of a batch computed ONCE and given back to each decision by a uuid instead of being found again by its content.

Why: the packing of jev3de.py (the ends of the decisions in one row with a 4D mask) rules out the attention kernels that
take no arbitrary mask (FlashAttention) and cannot pack a hybrid model (a recurrent layer, Mamba / Gated DeltaNet, carries
a summary of every earlier token that no mask stops). vLLM reads each decision as a sequence of its own: paged KV, the
blocks of the shared start shared by the block tables, FlashAttention, continuous batching (all the decisions in the same
passes), and a prefix cache for the hybrid models too (the state of their recurrent layers kept at a block boundary).

The uuid. llm2jev (github.com/tic-top/llm2jev, MIT) renders its prompts around a uuid that is only a text marker
(LLM2JEV_<uuid>, cut out, never sent) and its vLLM backend sends each question whole: the engine hashes the tokens of every
request and finds the shared start again by matching those hashes in its cache. UuidPrefixVLLM (a subclass of
llm2jev.backends.VLLM, run in-process) makes the uuid the INDEX of the prefix:
- warm(): the prefix read once, as a request of its own (one token generated), its prompt cut at a block boundary of the
  prefix cache (so that its last block is cached, and the state of a hybrid model is kept exactly there); recorded under a
  new uuid: its tokens as the engine made them (images expanded), its multimodal features (each image processed once, its
  id = the md5 of its file), and the hashes of its blocks, the keys of its KV blocks in the prefix cache;
- a decision is then (uuid, its own tokens): its request is made from the record, and its block hashes are given by the
  frontend (EngineCoreRequest.block_hashes, vLLM >= 0.35): those of the prefix copied from the record, only the blocks
  after it hashed. The engine looks the blocks of the warm-up up by these keys: no tokenization, no image processing, no
  hashing and no matching of the content of the prefix in the requests of the batch.
The uuid indexes the blocks; it does not pin them: a prefix evicted by memory pressure is computed again by the decision
itself (the same result, slower; seen as fewer cached tokens).

Use it in-process (the Python of an environment with vLLM >= 0.35 and llm2jev 0.6.1):

	from jev3de_vllm import Jev3DeVLLM
	jev = Jev3DeVLLM("~/models/Qwen3-VL-4B-Instruct", quant=4)
	jev.batch([{"type": "noul", ...}, {"type": "choice", ...}])

or with llm2jev's own engine (its prompts, not those of Jev3De):

	from llm2jev import LLM2Jev
	from jev3de_vllm import UuidPrefixVLLM
	backend = UuidPrefixVLLM("~/models/Qwen3-VL-4B-Instruct")
	jev = LLM2Jev(backend.tok, backend)

or as a process speaking the protocol of assistant_chat.py (as jev3de.py):

	python jev3de_vllm.py --model-dir ~/models/Qwen3-VL-4B-Instruct [--quant 0|4] [--max-model-len 32768]
		[--gpu-mem-util 0.85] [--enforce-eager]
"""
import argparse
import hashlib
import io
import itertools
import json
import os
import sys
import threading
import time
import traceback
import types
import uuid
from collections import OrderedDict
from concurrent.futures import Future

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, HERE)

# The engine in this process: the uuid index reaches the hasher and the prefix hash configuration of its EngineCore
os.environ.setdefault("VLLM_ENABLE_V1_MULTIPROCESSING", "0")

import jev3de as J
from llm2jev.backends import VLLM as Llm2JevVLLM, _finite, _read

# Options of a choice at most: vLLM returns the log-probabilities of at most 256 given tokens per request
MAX_LOGPROB_IDS = 256
# vLLM's prefix_match_unit (its block hashes every N tokens, finer than the physical blocks of a hybrid model: 576
# tokens for Qwen3.5-4B in bf16 on a card): NOT set by default. vLLM refuses it for a model of one cache group (full
# attention only: its hits land on its block size); for a hybrid model, measured on Qwen3.5-4B (vLLM 0.35, RTX 3060,
# 447 decisions of the real benches): 16 = no decision found its prefix and the engine stopped after 28 batches
# ("AssertionError: Chained block copies", copies of the recurrent states); 16 + enable_mamba_shared_prefix_checkpoint
# = 36 of 779 found; the block grain (unset) = 169 of 779, no error. Pass it in the engine arguments to try it
PREFIX_MATCH_UNIT = 16


def imagesKey(aImages):
	"""The id of images in the engine (its multimodal uuid): the md5 of their bytes, so that the same images share their
	processing, their encoder outputs and the blocks of the prefix cache that hold them, whatever the uuid of the prefix"""
	if not aImages:
		return None
	aH = hashlib.md5()
	for aI in aImages:
		if isinstance(aI, (bytes, bytearray)):
			aH.update(aI)
		else:
			aB = io.BytesIO()
			aI.save(aB, format="PNG")
			aH.update(aB.getvalue())
	aH.update(str(len(aImages)).encode())
	return aH.hexdigest()


class UuidPrefixVLLM(Llm2JevVLLM):
	"""llm2jev's vLLM backend, in-process, whose uuid is the index of a prefix read once (see the header of the file).
	The API of llm2jev (warm(), score(), score_many()) and its own: warm_ids() / score_refs() with token ids, score_ids()
	for a prompt read whole, release()."""

	def __init__(self, model, engine=None, chunk=MAX_LOGPROB_IDS, max_prefixes=16, log=sys.stderr, **engine_args):
		# No server: the HTTP session of the base class is not used
		super().__init__(url="inproc://vllm", model=model, chunk=chunk)
		self.http = None
		self.log = log
		from vllm import LLM, SamplingParams
		from vllm.v1.request import Request
		self.SamplingParams = SamplingParams
		self.Request = Request
		if engine is None:
			engine_args.setdefault("enable_prefix_caching", True)
			try:
				engine = LLM(model=os.path.expanduser(model), **engine_args)
			except Exception as e:
				# A model whose groups cannot be matched inside a block (sliding-window layers): the block size of the
				# engine as the grain
				if engine_args.get("prefix_match_unit") is None:
					raise
				print("UuidPrefixVLLM: prefix_match_unit " + str(engine_args["prefix_match_unit"]) + " refused (" + type(e).__name__
					+ ": " + str(e).split("\n")[0][:200] + "): the block size of the engine", file=log, flush=True)
				engine_args.pop("prefix_match_unit")
				engine = LLM(model=os.path.expanduser(model), **engine_args)
		self.llm = engine
		self.engine = engine.llm_engine
		self.tasks = self.engine.get_supported_tasks()
		self.tok = engine.get_tokenizer()
		# The EngineCore of this process: its block hasher (the function of the engine itself, so that the hashes given
		# are those it would compute) and the size of its hashed blocks. Absent (an engine in another process, the prefix
		# cache off, another version): the requests carry no hashes, the engine finds the prefix by its content
		aCore = getattr(getattr(self.engine, "engine_core", None), "engine_core", None)
		self.hasher = getattr(aCore, "request_block_hasher", None)
		aCfg = getattr(aCore, "prefix_hash_config", None)
		self.block = int(aCfg.hash_block_size) if aCfg is not None else 0
		self.lookahead = int(getattr(aCfg, "num_lookahead_tokens", 0) or 0) if aCfg is not None else 0
		if self.hasher is None or not self.block or self.lookahead:
			print("UuidPrefixVLLM: no uuid index here (" + ("no hasher of the engine in this process" if self.hasher is None
				else "lookahead tokens" if self.lookahead else "no prefix cache") + "): the prefixes found by their content",
				file=self.log, flush=True)
			self.hasher = None
		self.prefixes = OrderedDict()
		self.maxPrefixes = max_prefixes
		self.params = {}
		self._qLock = threading.Lock()
		self._runLock = threading.Lock()
		# The input processor (tokens checked, images processed) used by one thread at a time
		self._prepLock = threading.Lock()
		self._queue = []
		self._ids = itertools.count(1)
		# The last run: tokens of the prompts, tokens found in the prefix cache, per request
		self.last = {"prompt": 0, "cached": [], "time": 0.0}

	# ---- the engine ----

	def _rid(self, aKind):
		return "jev3de-" + aKind + "-" + str(next(self._ids))

	def _process(self, aKind, aPrompt, aParams):
		"""A prompt made into the request of the engine by its own input processor (tokens checked, images processed)"""
		with self._prepLock:
			return self.engine.input_processor.process_inputs(self._rid(aKind), aPrompt, aParams, supported_tasks=self.tasks)

	def _params(self, aIds, aAlone=False):
		"""The sampling parameters of a decision (one token, greedy, the log-probabilities of the tokens aIds), processed
		once per set of tokens by the input processor (generation config, tokenizer); a copy per request"""
		aKey = (tuple(aIds), aAlone)
		aP = self.params.get(aKey)
		if aP is None:
			aSp = self.SamplingParams(max_tokens=1, temperature=0.0, logprob_token_ids=list(aIds) or None,
				detokenize=False, skip_reading_prefix_cache=True if aAlone else None)
			aP = self.params[aKey] = self._process("params", {"prompt_token_ids": [int(aIds[0]) if aIds else 0]}, aSp).sampling_params
		return aP.clone()

	def _hashes(self, aTemplate, aIds, aBase=()):
		"""The block hashes of a prompt of tokens aIds with the multimodal features of the request aTemplate: aBase (the
		hashes of its first blocks, copied from the record of its prefix), then the following blocks hashed by the hasher
		of the engine. None without the uuid index"""
		if self.hasher is None:
			return None
		from msgspec.structs import replace
		aReq = self.Request.from_engine_core_request(replace(aTemplate, prompt_token_ids=list(aIds), block_hashes=None,
			external_req_id=None), None, list(aBase))
		return list(aBase) + list(self.hasher(aReq))

	@staticmethod
	def _clone(aTemplate, aRid, aIds, aParams, aHashes):
		from msgspec.structs import replace
		return replace(aTemplate, request_id=aRid, prompt_token_ids=list(aIds), sampling_params=aParams, block_hashes=aHashes,
			external_req_id=None, arrival_time=time.time())

	def _submit(self, aReqs):
		"""Requests run by the engine, all in the same passes; the outputs in their order. Thread-safe: the requests of
		threads that ask meanwhile are run together (llm2jev scores the questions with media from a pool of threads)"""
		aFuts = [Future() for _ in aReqs]
		with self._qLock:
			self._queue += list(zip(aReqs, aFuts))
		with self._runLock:
			while not all(f.done() for f in aFuts):
				with self._qLock:
					aItems, self._queue = self._queue, []
				if aItems:
					self._run(aItems)
		return [f.result() for f in aFuts]

	def _run(self, aItems):
		aWait = {}
		for aReq, aFut in aItems:
			aRid = aReq.request_id
			try:
				self.engine.add_request(aRid, aReq, aReq.sampling_params)
				aWait[aRid] = aFut
			except Exception as e:
				aFut.set_exception(e)
		try:
			while aWait:
				for aOut in self.engine.step():
					if aOut.finished and aOut.request_id in aWait:
						aWait.pop(aOut.request_id).set_result(aOut)
		except Exception as e:
			try:
				self.engine.abort_request(list(aWait))
			except Exception:
				pass
			for aFut in aWait.values():
				aFut.set_exception(e)

	@staticmethod
	def _row(aOut, aIds):
		"""The values of the tokens aIds at the first generated position, as the logprobs_mode of the engine gives them:
		raw_logprobs (vLLM's default: log-softmax of the logits over the whole vocabulary, before any processing of the
		sampling) or raw_logits (Jev3DeVLLM: the logits). The readout of llm2jev and of Jev3De is a softmax over the
		answers only: the same with both (they differ by one constant per position)"""
		aLps = aOut.outputs[0].logprobs
		aPos = aLps[0] if aLps else {}
		aRow = []
		for i in aIds:
			try:
				v = aPos[i]
			except (KeyError, IndexError, TypeError):
				v = None
			aRow.append(getattr(v, "logprob", v))
		return _finite(aRow)

	def _images(self, aImages):
		"""PIL images from images or the sources of llm2jev (paths, data: URIs, URLs)"""
		from PIL import Image
		return [aI if hasattr(aI, "save") else Image.open(io.BytesIO(_read(aI))).convert("RGB") for aI in (aImages or [])]

	def _prompt(self, aIds, aImages, aKey):
		aP = {"prompt_token_ids": list(aIds)}
		if aImages:
			aP["multi_modal_data"] = {"image": list(aImages)}
			aP["multi_modal_uuids"] = {"image": [aKey + ":" + str(k) for k in range(len(aImages))]}
		return aP

	# ---- the prefixes indexed by a uuid ----

	def find(self, aIds, aKey):
		"""The uuid of a prefix recorded with these tokens and images, else None"""
		for aUuid, aRec in reversed(self.prefixes.items()):
			if aRec.key == aKey and aRec.ids == list(aIds):
				self.prefixes.move_to_end(aUuid)
				return aUuid
		return None

	def warm_ids(self, aPrefixes):
		"""Prefixes read once, together: aPrefixes = [(token ids, PIL images or None)]. Each one recorded under a new uuid
		(or the uuid of the same prefix already recorded); its prompt cut at the last block boundary of the prefix cache
		that is not inside an image. The list of the uuids; self.last["warmCached"] = the tokens of the warm-ups found in
		the cache (a start shared with an earlier prefix)"""
		aUuids = [None] * len(aPrefixes)
		aReqs = []
		aNew = []
		aReused = 0
		for i, (aIds, aImages) in enumerate(aPrefixes):
			aImages = self._images(aImages)
			aKey = imagesKey(aImages)
			aFound = self.find(aIds, aKey)
			if aFound is not None:
				aUuids[i] = aFound
				aReused += len(self.prefixes[aFound].exp)
				continue
			aSp = self._params([], False)
			aReq = self._process("warm", self._prompt(aIds, aImages, aKey or ""), aSp)
			aExp = list(aReq.prompt_token_ids)
			aMmEnd = max([f.mm_position.offset + f.mm_position.length for f in (aReq.mm_features or [])] or [0])
			aCut = (len(aExp) // self.block) * self.block if self.block else len(aExp)
			if aCut < aMmEnd:
				# The block boundary would cut an image: the prefix read whole (its last partial block not cached: the
				# decisions read again from the last full block, the image encoded again if it is in it)
				aCut = len(aExp)
				print("UuidPrefixVLLM: an image ends in the last block of the prefix (tokens " + str(aMmEnd) + " / " + str(len(aExp))
					+ "): not cut", file=self.log, flush=True)
			aRec = types.SimpleNamespace(uuid=uuid.uuid4().hex, ids=list(aIds), key=aKey, exp=aExp, cut=aCut, req=aReq,
				hashes=self._hashes(aReq, aExp[:aCut]) if aCut else [], warmCached=0)
			if aCut > 0:
				aW = self._clone(aReq, self._rid("warm"), aExp[:aCut], aSp, aRec.hashes)
				aReqs.append(aW)
				aNew.append((aRec, aW))
			self.prefixes[aRec.uuid] = aRec
			aUuids[i] = aRec.uuid
		aOuts = self._submit(aReqs) if aReqs else []
		aWarmCached = aReused
		for (aRec, aW), aOut in zip(aNew, aOuts):
			# The multimodal features as the engine took them (its cache of the processed images filled them): those of
			# the decisions
			aRec.req = self._clone(aRec.req, aRec.req.request_id, aRec.req.prompt_token_ids, aRec.req.sampling_params, None)
			aRec.req.mm_features = aW.mm_features
			aRec.warmCached = int(aOut.num_cached_tokens or 0)
			aWarmCached += aRec.warmCached
		# The oldest records forgotten (their blocks stay in the cache while vLLM keeps them), never those just asked for
		aKeep = set(aUuids)
		for aOld in [u for u in self.prefixes if u not in aKeep][:max(0, len(self.prefixes) - self.maxPrefixes)]:
			del self.prefixes[aOld]
		self.last["warmCached"] = aWarmCached
		self.last["reused"] = aReused
		return aUuids

	def score_refs(self, aRefs):
		"""Decisions after recorded prefixes, all in the same passes: aRefs = [(uuid, its own token ids, the tokens of its
		answers)]. Each request = the tokens of the prefix + its own, the multimodal features of the prefix, and the block
		hashes of the prefix taken from the record (only its own blocks hashed). The rows of log-probabilities; self.last:
		prompt tokens, tokens found in the cache per request (the prefix found = its cut)"""
		aReqs = []
		for aUuid, aSuffix, aIds in aRefs:
			aRec = self.prefixes[aUuid]
			aFull = aRec.exp + list(aSuffix)
			aHashes = self._hashes(aRec.req, aFull, aRec.hashes) if self.hasher is not None else None
			aReqs.append(self._clone(aRec.req, self._rid("dec"), aFull, self._params(aIds), aHashes))
		t0 = time.time()
		aOuts = self._submit(aReqs)
		self.last.update({"prompt": sum(len(r.prompt_token_ids) for r in aReqs), "cached": [int(o.num_cached_tokens or 0) for o in aOuts],
			"cuts": [self.prefixes[u].cut for u, _, _ in aRefs], "time": time.time() - t0})
		return [self._row(aOut, aIds) for aOut, (_, _, aIds) in zip(aOuts, aRefs)]

	def score_ids(self, aItems, aAlone=False):
		"""Prompts read whole (no recorded prefix): aItems = [(token ids, PIL images or None, the tokens of the answers)];
		aAlone: without reading the prefix cache either (a decision read alone, as decide() of Jev3De)"""
		aReqs = []
		for aIds, aImages, aCands in aItems:
			aImages = self._images(aImages)
			aReqs.append(self._process("one", self._prompt(aIds, aImages, imagesKey(aImages) or ""), self._params(aCands, aAlone)))
		aOuts = self._submit(aReqs)
		self.last.update({"prompt": sum(len(r.prompt_token_ids) for r in aReqs), "cached": [int(o.num_cached_tokens or 0) for o in aOuts]})
		return [self._row(aOut, aCands) for aOut, (_, _, aCands) in zip(aOuts, aItems)]

	def release(self, aUuid):
		self.prefixes.pop(aUuid, None)

	def promptIds(self, aUuid, aSuffix):
		"""The tokens a decision after the prefix aUuid is read with (images expanded): for the checks"""
		return self.prefixes[aUuid].exp + list(aSuffix)

	# ---- the API of llm2jev ----

	def warm(self, prefix, images):
		"""llm2jev: the prefix text read once and recorded under a uuid (returned; llm2jev's engine ignores it)"""
		aIds = self.tok.encode(prefix, add_special_tokens=False)
		aUuid = self.warm_ids([(aIds, images)])[0]
		self.prefixes[aUuid].text = prefix
		return aUuid

	def _refOf(self, aText, aKey):
		"""A text that starts with the text of a recorded prefix of the same images: (uuid, its own tokens), else None.
		The text is tokenized here and its first tokens compared with those of the prefix (a list compare in this
		process; the engine is never asked to match anything)"""
		for aUuid, aRec in reversed(self.prefixes.items()):
			aPre = getattr(aRec, "text", None)
			if aPre is not None and aRec.key == aKey and aText.startswith(aPre):
				aIds = self.tok.encode(aText, add_special_tokens=False)
				if aIds[:len(aRec.ids)] == aRec.ids and len(aIds) > len(aRec.ids):
					return aUuid, aIds[len(aRec.ids):]
		return None

	def score_many(self, texts, ids):
		"""llm2jev: text prompts in one run; those that start with a recorded prefix sent as (uuid, their own tokens).
		-> (rows, prompt tokens)"""
		aRows = [None] * len(texts)
		aRefs, aRefIdx, aWhole, aWholeIdx = [], [], [], []
		for i, aText in enumerate(texts):
			aRef = self._refOf(aText, None)
			if aRef is not None:
				aRefs.append((aRef[0], aRef[1], ids))
				aRefIdx.append(i)
			else:
				aWhole.append((self.tok.encode(aText, add_special_tokens=False), None, ids))
				aWholeIdx.append(i)
		aN = 0
		if aRefs:
			for i, r in zip(aRefIdx, self.score_refs(aRefs)):
				aRows[i] = r
			aN += self.last["prompt"]
		if aWhole:
			for i, r in zip(aWholeIdx, self.score_ids(aWhole)):
				aRows[i] = r
			aN += self.last["prompt"]
		return aRows, aN

	def score(self, text, images, ids):
		"""llm2jev: one prompt (with media: called from a pool of threads, the concurrent calls run together)"""
		aImages = self._images(images)
		aRef = self._refOf(text, imagesKey(aImages))
		if aRef is not None:
			aRec = self.prefixes[aRef[0]]
			aFull = aRec.exp + list(aRef[1])
			aOut = self._submit([self._clone(aRec.req, self._rid("dec"), aFull, self._params(ids),
				self._hashes(aRec.req, aFull, aRec.hashes) if self.hasher is not None else None)])[0]
			return self._row(aOut, ids), len(aFull)
		aIds = self.tok.encode(text, add_special_tokens=False)
		return self.score_ids([(aIds, aImages, ids)])[0], len(aIds)


class Jev3DeVLLM(J.Jev3De):
	"""The decisions of Jev3De read by vLLM through UuidPrefixVLLM: decide() = a decision read alone (its whole prompt, the
	prefix cache not read), batch() = decisions read together (grouped by their images; each group's shared start read once
	and indexed by a uuid; all the decisions of all the groups in the same passes). The prompts, the identifiers, the cue
	and the readout are those of Jev3De (its methods); only the image placeholders are left to vLLM to expand."""

	def __init__(self, aModelDir, quant=0, cue=None, log=sys.stderr, backend=None, max_model_len=32768, gpu_mem_util=0.85, max_num_seqs=32,
			enforce_eager=False, **aEngineArgs):
		self.torch = None
		self.log = log
		aModelDir = os.path.expanduser(aModelDir)
		self.modelDir = aModelDir
		with open(os.path.join(aModelDir, "config.json"), encoding="utf-8") as aF:
			aConfig = json.load(aF)
		self.config = aConfig
		aRemote = {"trust_remote_code": True} if "auto_map" in aConfig else {}
		from transformers import AutoTokenizer
		self.tok = AutoTokenizer.from_pretrained(aModelDir, **aRemote)
		aTemplateFile = os.path.join(aModelDir, "chat_template.json")
		if os.path.exists(aTemplateFile):
			with open(aTemplateFile, encoding="utf-8") as aF:
				self.template = json.load(aF)["chat_template"]
		else:
			self.template = self.tok.chat_template
		aVision = "vision_config" in aConfig
		# vLLM reads the images of every vision model it supports (its own processor expands their placeholders)
		self.isVl = aVision and bool(self.template) and "<|image_pad|>" in self.template
		self.genVl = aVision and not self.isVl
		self.sees = aVision
		self.proc = None
		self.imageProc = None
		self.qwenProc = None
		# The images prepared lately (path, date, count of the images of the prompt -> PIL image): each decision of a
		# batch builds its prompt with the same screenshot
		self.imgCache = OrderedDict()
		aTextConfig = aConfig.get("text_config", aConfig)
		aLayerTypes = aTextConfig.get("layer_types") or []
		self.hybrid = "linear_attention" in aLayerTypes or any("mamba" in k or "ssm_state" in k for k in aTextConfig) \
			or "sliding_attention" in aLayerTypes
		self.pack = False
		self.attn = None
		self.answerOpen = "<|channel_start|>final<|content|>" if self.template and "<|channel_start|>final<|content|>" in self.template else ""
		self.cueMode = cue or os.environ.get("TDE_DECIDE_CUE", "natural")
		self.cueBase = self.tok(J.CUE, add_special_tokens=False)["input_ids"]
		import string
		self.idents = []
		for aC in itertools.chain(string.ascii_uppercase, ("".join(p) for p in itertools.product(string.ascii_uppercase, repeat=2))):
			if self.candToken(aC)[1] == 1:
				self.idents.append(aC)
			if len(self.idents) >= min(J.MAX_IDENTS, MAX_LOGPROB_IDS):
				break
		# The tokens of the placeholder of an image in the prompt (before vLLM expands it): those the template writes for
		# an image and not for a text alone
		self.imageTokIds = set()
		if aVision and self.template:
			aWith = self.tok.apply_chat_template([{"role": "user", "content": [{"type": "image"}, {"type": "text", "text": "x"}]}],
				chat_template=self.template, tokenize=False, add_generation_prompt=True)
			aWithout = self.tok.apply_chat_template([{"role": "user", "content": [{"type": "text", "text": "x"}]}],
				chat_template=self.template, tokenize=False, add_generation_prompt=True)
			self.imageTokIds = set(self.tok(aWith, add_special_tokens=False).input_ids) - set(self.tok(aWithout, add_special_tokens=False).input_ids)
		self.prefix = {"ids": None, "cache": None, "delta": 0, "imgKey": None}
		self.lastCached = 0
		# For the checks (check_identity.py): the raw logits of the answers of each decision, as Jev3De
		self.keepRaw = False
		self.raw = {}
		self.lastHits = []
		self.device = types.SimpleNamespace(type="vllm")
		if backend is None:
			# raw_logits: the logits of the answers, as Jev3De reads them (keepRaw: the same values; the readout is the same
			# as from the log-probabilities)
			# max_num_seqs: the decisions of a batch, not hundreds of chats (each sequence reserves its memory: the state of
			# the recurrent layers of a hybrid model took the whole card with the default 256). max_pixels: the images are
			# reduced to IMAGE_SIDE at most by prepare(), so the profiling of vLLM reserves the activations of such an image,
			# not of the largest one of the model (16 M pixels for Qwen3-VL: no memory left for the cache on a card of
			# 12 GB); an image already at that size is not resized again
			aArgs = dict(max_model_len=max_model_len, dtype="bfloat16", enforce_eager=enforce_eager, trust_remote_code=bool(aRemote),
				limit_mm_per_prompt={"image": 4} if aVision else None, logprobs_mode="raw_logits", max_num_seqs=max_num_seqs,
				mm_processor_kwargs={"max_pixels": J.IMAGE_SIDE * J.IMAGE_SIDE} if self.isVl else None,
				prefix_match_unit=None)
			import vllm.platforms
			if vllm.platforms.current_platform.is_cuda_alike():
				aArgs["gpu_memory_utilization"] = gpu_mem_util
			if quant == 4 and "quantization_config" not in aConfig and "quantization_config" not in aTextConfig:
				# vLLM 0.35 has no bitsandbytes any more (its quantizations: AWQ, GPTQ, compressed-tensors, fp8...): the
				# nf4 of Jev3De (--quant 4) cannot be reproduced here. A checkpoint quantized beforehand is read as it is
				# (its quantization_config), whatever quant says: e.g. the compressed-tensors W4A16 (AWQ, groups of 32) of
				# cyankiwi/Qwen3-VL-4B-Instruct-AWQ-4bit, google/gemma-4-E4B-it-qat-w4a16-ct
				raise ValueError("vLLM 0.35 has no bitsandbytes: give a checkpoint quantized in a format vLLM reads (AWQ, GPTQ, compressed-tensors W4A16)")
			aArgs.update(aEngineArgs)
			backend = UuidPrefixVLLM(aModelDir, log=log, **{k: v for k, v in aArgs.items() if v is not None or k == "prefix_match_unit"})
		self.backend = backend
		print("Jev3DeVLLM: " + aModelDir + (" (hybrid)" if self.hybrid else "") + ", prefix cache blocks of " + str(backend.block)
			+ " tokens" + ("" if backend.hasher is not None else " (no uuid index: content matching)"), file=self.log, flush=True)

	def prepare(self, aMessages, aPaths):
		"""As Jev3De.prepare(), the image placeholders left as the template writes them (vLLM expands them to the tokens
		of each image); the images given as PIL images reduced the same way"""
		from PIL import Image
		aImgs = []
		if not self.sees:
			aPaths = []
		for aPath in aPaths:
			aKey = (aPath, os.path.getmtime(aPath), len(aPaths))
			aI = self.imgCache.get(aKey)
			if aI is None:
				aI = Image.open(aPath).convert("RGB")
				aSide = J.IMAGE_SIDE if len(aPaths) == 1 else max(640, J.IMAGE_SIDE * 2 // (len(aPaths) + 1))
				aI.thumbnail((aSide, aSide))
				aI = self.imgCache[aKey] = self.qwenSize(aI) if self.isVl else aI
				while len(self.imgCache) > 8:
					self.imgCache.popitem(last=False)
			aImgs.append(aI)
		aMs = []
		for i, m in enumerate(aMessages):
			aWithImgs = aImgs and i == len(aMessages) - 1 and m["role"] == "user"
			if not self.isVl and not aWithImgs:
				aMs.append({"role": m["role"], "content": m["text"]})
				continue
			aContent = [{"type": "text", "text": m["text"]}]
			if aWithImgs:
				aContent = [{"type": "image"} for _ in aImgs] + aContent
			aMs.append({"role": m["role"], "content": aContent})
		aThink = {"enable_thinking": False} if self.template and "enable_thinking" in self.template else {}
		if self.template and "reasoning_effort" in self.template:
			aThink["reasoning_effort"] = "disabled"
		aText = self.tok.apply_chat_template(aMs, chat_template=self.template, tokenize=False, add_generation_prompt=True, **aThink)
		if self.answerOpen and not aText.endswith(self.answerOpen):
			aText += self.answerOpen
		if aText.endswith(":"):
			aText += " "
		return aText, ({"_images": aImgs} if aImgs else {}), len(aImgs)

	def qwenSize(self, aI):
		"""A Qwen image resized here as the PIL image processor of Jev3De resizes it (smart_resize() of its configuration,
		PIL bicubic), so that the processor of vLLM (torchvision, whose resize differs by up to 2 / 255) gets an image
		already at its size and leaves it: the same pixels as Jev3De (measured: 6e-8 after the normalization)"""
		if self.qwenProc is None:
			try:
				from transformers import Qwen2VLImageProcessorPil as aCls
			except ImportError:
				from transformers import Qwen2VLImageProcessor as aCls
			try:
				from transformers.models.qwen2_vl.image_processing_pil_qwen2_vl import smart_resize
			except ImportError:
				from transformers.models.qwen2_vl.image_processing_qwen2_vl import smart_resize
			aP = aCls.from_pretrained(self.modelDir)
			aSize = getattr(aP, "size", None) or {}
			self.qwenProc = (smart_resize, aP.patch_size * aP.merge_size,
				aSize.get("shortest_edge") or getattr(aP, "min_pixels", None), aSize.get("longest_edge") or getattr(aP, "max_pixels", None))
		aResize, aFactor, aMin, aMax = self.qwenProc
		h, w = aResize(aI.height, aI.width, factor=aFactor, min_pixels=aMin, max_pixels=aMax)
		from PIL import Image
		return aI if (w, h) == aI.size else aI.resize((w, h), resample=Image.BICUBIC)

	def ids(self, aText):
		return self.tok(aText, add_special_tokens=False)["input_ids"]

	def readout(self, aRow, aT):
		"""Jev3De's readout from the log-probabilities of the answers: / T, softmax over the answers"""
		import math
		aS = [x / aT for x in aRow]
		aM = max(aS)
		aW = [math.exp(x - aM) for x in aS]
		aSum = math.fsum(aW)
		return [w / aSum for w in aW]

	def decide(self, aD):
		"""A decision read alone: its whole prompt, the prefix cache of the engine not read"""
		aType = aD.get("type", "choice")
		aText, aPaths, aCands, aKeys, aT = self.decidePrompt(aD)
		aImgs = self.prepare([{"role": "user", "text": ""}], aPaths)[1].get("_images") if aPaths else None
		t0 = time.time()
		aRow = self.backend.score_ids([(self.ids(aText), aImgs, aCands)], aAlone=True)[0]
		if self.keepRaw:
			self.raw = {0: dict(zip(aKeys, aRow))}
		print("TIMING decide " + aType + " prompt=" + str(self.backend.last["prompt"]) + " options=" + str(len(aKeys)) + " time="
			+ ("%.2f" % (time.time() - t0)) + "s" + ((" images=" + str(len(aImgs))) if aImgs else ""), file=self.log, flush=True)
		return dict(zip(aKeys, self.readout(aRow, aT)))

	def expandedIds(self, aD):
		"""The tokens a decision is read with, as the engine made them (the images expanded by its processor): for the
		checks against the prompts of the other engines"""
		aText, aPaths, aCands, _, _ = self.decidePrompt(aD)
		aImgs = self.prepare([{"role": "user", "text": ""}], aPaths)[1].get("_images") if aPaths else None
		return list(self.backend._process("check", self.backend._prompt(self.ids(aText), aImgs, imagesKey(aImgs) or ""),
			self.backend._params(aCands)).prompt_token_ids)

	def imageEnd(self, aIds):
		"""The position after the last placeholder token of an image in a prompt (0: none)"""
		for i in range(len(aIds) - 1, -1, -1):
			if aIds[i] in self.imageTokIds:
				return i + 1
		return 0

	def batch(self, aDecisions):
		"""Decisions read together: grouped by their images; each group's shared start (at least one token of its own left
		to each decision, the images inside it) read once and indexed by a uuid (the same start as the batch before:
		its uuid, nothing read); then every decision of every group in the same passes, as (uuid, its own tokens). A group
		whose images are not in its shared start: its decisions read whole. A list of {key: probability} in their order"""
		t0 = time.time()
		aResults = [None] * len(aDecisions)
		self.raw = {}
		aGroups = {}
		aPrompts = {}
		for i, aD in enumerate(aDecisions):
			aText, aPaths, aCands, aKeys, aTemp = self.decidePrompt(aD)
			aPrompts[i] = (self.ids(aText), aPaths, aCands, aKeys, aTemp)
			aGroups.setdefault(J.Jev3De.imagesKey(aPaths), []).append(i)
		aStarts = []
		aWhole = []
		for aImgKey, aIdx in aGroups.items():
			aPaths = aPrompts[aIdx[0]][1]
			aImgs = self.prepare([{"role": "user", "text": ""}], aPaths)[1].get("_images") if aPaths else None
			aIdsL = [aPrompts[i][0] for i in aIdx]
			aL = min(len(t) for t in aIdsL) - 1
			for t in aIdsL[1:]:
				n = 0
				while n < aL and t[n] == aIdsL[0][n]:
					n += 1
				aL = n
			if len(aIdx) < 2 or aL < 1 or (aImgs and self.imageEnd(aIdsL[0]) > aL):
				aWhole += [(i, aImgs) for i in aIdx]
				continue
			aStarts.append((aIdx, aIdsL[0][:aL], aImgs))
		aUuids = self.backend.warm_ids([(aStart, aImgs) for _, aStart, aImgs in aStarts]) if aStarts else []
		aCached = self.backend.last.get("warmCached", 0) if aStarts else 0
		aRefs, aRefIdx = [], []
		for (aIdx, aStart, _), aUuid in zip(aStarts, aUuids):
			for i in aIdx:
				aRefs.append((aUuid, aPrompts[i][0][len(aStart):], aPrompts[i][2]))
				aRefIdx.append(i)
		aRows = {}
		aHits = []
		if aRefs:
			for i, r in zip(aRefIdx, self.backend.score_refs(aRefs)):
				aRows[i] = r
			# Each decision: the tokens of its prefix found in the cache by the uuid (its cut) or fewer
			aHits = [(c, k) for c, k in zip(self.backend.last["cached"], self.backend.last["cuts"])]
		aTokens = sum(len(s) for _, s, _ in aRefs)
		if aWhole:
			for (i, _), r in zip(aWhole, self.backend.score_ids([(aPrompts[i][0], aImgs, aPrompts[i][2]) for i, aImgs in aWhole])):
				aRows[i] = r
			aTokens += self.backend.last["prompt"]
		for i, aRow in aRows.items():
			aResults[i] = dict(zip(aPrompts[i][3], self.readout(aRow, aPrompts[i][4])))
			if self.keepRaw:
				self.raw[i] = dict(zip(aPrompts[i][3], aRow))
		aFound = sum(1 for c, k in aHits if c >= k)
		print("TIMING batch items=" + str(len(aDecisions)) + " groups=" + str(len(aGroups)) + " tokens=" + str(aTokens)
			+ " cached=" + str(aCached) + " uuid_hits=" + str(aFound) + "/" + str(len(aHits)) + " time=" + ("%.2f" % (time.time() - t0)) + "s",
			file=self.log, flush=True)
		self.lastCached = aCached
		self.lastHits = aHits
		return aResults


def main():
	"""The protocol of assistant_chat.py, decisions only (as jev3de.py)"""
	aP = argparse.ArgumentParser()
	aP.add_argument("--model-dir", required=True)
	aP.add_argument("--quant", type=int, default=0)
	aP.add_argument("--max-model-len", type=int, default=32768)
	aP.add_argument("--gpu-mem-util", type=float, default=0.85)
	aP.add_argument("--enforce-eager", action="store_true")
	aArgs = aP.parse_args()
	J.out("STATUS Starting")
	aJev = Jev3DeVLLM(aArgs.model_dir, quant=aArgs.quant, max_model_len=aArgs.max_model_len, gpu_mem_util=aArgs.gpu_mem_util,
		enforce_eager=aArgs.enforce_eager)
	J.out("DEVICE vllm")
	J.out("STATUS AssistantReady")
	for aLine in sys.stdin:
		aLine = aLine.strip()
		if not aLine:
			continue
		try:
			aReq = json.loads(aLine)
			if aReq.get("batch") is not None:
				aItems = aReq["batch"]
				if not all(isinstance(it, dict) and it.get("decide") for it in aItems):
					raise ValueError("Jev3DeVLLM: a batch of decisions only")
				aR = json.dumps(aJev.batch([it["decide"] for it in aItems]))
			elif aReq.get("decide"):
				aR = json.dumps(aJev.decide(aReq["decide"]))
			else:
				raise ValueError("Jev3DeVLLM: decisions only (decide / batch)")
			J.out("RESULT " + json.dumps(aR))
		except Exception as e:
			traceback.print_exc()
			aOom = "out of memory" in str(e).lower() or type(e).__name__ == "OutOfMemoryError"
			J.out("FAIL " + ("OOM" if aOom else (type(e).__name__ + ": " + str(e)).replace("\n", " ")))
		J.out("STATUS AssistantReady")
	return 0


if __name__ == "__main__":
	sys.exit(main())
