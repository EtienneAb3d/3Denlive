#!/usr/bin/env python3
"""
Jev3De: the closed decisions of the AI assistant of 3Denlive, alone, as assistant_chat.py makes them (2.0.168).

A decision = one forward pass, all the options in one prompt, the probability of each allowed answer read at the one
position after the cue "Answer:", renormalized over the allowed answers. Several decisions sharing their start (the
state, the screenshot) = that start read once into the KV cache, then all their ends packed in ONE row of tokens with a
4D mask (each token sees the shared start and its own decision only) and explicit positions (each decision numbered as
if it came right after the start): the same probabilities as one by one, in one pass.

Every function below is copied from src/com/cubaix/TDenlive/res/ai/assistant_chat.py (same names, same operations, same
order), keeping only the decision path: prepare(), candToken(), cueFor(), the identifiers, decidePrompt(), decideBase(),
sharedStart(), packedPass(), runDecisions(), keepStart(), runBatchNoGrad() (decisions only), genericProcessor(),
procIds(), genImageSpan(), perToken() (the images of the vision models whose image tokens are not Qwen's). Left out: the
generations, grammars, LoRA adapters, multi-GPU spreading, llama.cpp, the API models, and the rewrites of one model's own
code (bandAttention(), fastExperts() of Olala). Any model of transformers with a chat template; the constraints on the
model are in ../SKILL.md. Checked against the original by check_identity.py (the same prompts, the same probabilities).

Use it in-process:

	from jev3de import Jev3De
	jev = Jev3De("~/models/Qwen3-VL-4B-Instruct", device="auto", quant=4)
	jev.decide({"type": "choice", "state": "...", "question": "...", "options": {"key": "description", ...}, "image": "screen.png"})
	jev.batch([{"type": "noul", ...}, {"type": "score", ...}])

or as a process speaking the protocol of assistant_chat.py (one JSON request per stdin line: {"decide": {...}} or
{"batch": [{"decide": {...}}, ...]}; answers "RESULT <json>" / "FAIL <reason>", then "STATUS AssistantReady"):

	python jev3de.py --model-dir ~/models/Qwen3-VL-4B-Instruct [--device auto|cpu] [--quant 0|4|8] [--pack on|off] [--attn <impl>]

The packing with a 4D mask is an option (pack=True by default, the way of 3Denlive 2.0.168): it rules out the attention
kernels that take no arbitrary mask (FlashAttention) and it cannot pack a hybrid model. pack=False reads the decisions one
after the other from the shared start, without mask (any kernel, one pass per decision). The other way, for every model
(hybrid included) with FlashAttention and one pass for all the decisions: jev3de_vllm.py (vLLM, the shared start
computed once and indexed by a uuid, its blocks given back to each decision by that uuid).
"""
import argparse
import copy
import hashlib
import inspect
import itertools
import json
import os
import re
import string
import sys
import time
import traceback

os.environ.setdefault("USE_HUB_KERNELS", "0")

# Longest side of the image given to the model
IMAGE_SIDE = 1280
# The cue of the decisions as written (the prompt ends with the part of it the answers share, cueFor())
CUE = "Answer: "
# Temperature of the readout per type of decision
DECIDE_T = {"choice": 1.0, "score": 1.0, "noul": 1.3}
# New tokens of a pass at most (its attention: tokens x columns)
PACK_TOKENS = 1024
# A shared start kept from the request before is reused when at least that many of its tokens match
PREFIX_REUSE_MIN = 64
# Options of a choice at most (identifiers A..Z, then AA, AB...: single tokens after the cue)
MAX_IDENTS = 255


def out(*aArgs):
	print(*aArgs, flush=True)


def genericProcessor(aDir, aTok, aTemplate):
	"""The processor of the images of a vision model whose image tokens are not those of Qwen (Gemma 4, SmolVLM2): its
	class built from its image processor of PIL and the tokenizer, without its video / audio processors (their classes
	need torchvision). It expands the image placeholder of the chat template into the tokens of each image and gives the
	tensors of the images. None, or an exception, when it cannot be built: text only"""
	import transformers
	from transformers import AutoImageProcessor
	from transformers.processing_utils import ProcessorMixin
	aPc = {}
	for aName in ("processor_config.json", "preprocessor_config.json"):
		aF = os.path.join(aDir, aName)
		if os.path.exists(aF):
			with open(aF, encoding="utf-8") as aIn:
				aD = json.load(aIn)
			aPc = dict(aD, **aPc)
	aCls = getattr(transformers, aPc.get("processor_class") or "", None)
	if aCls is None:
		return None
	aIp = AutoImageProcessor.from_pretrained(aDir)
	# The budget of image tokens (Gemma 4: max_soft_tokens): the largest; TDE_IMAGE_TOKENS: another budget
	if hasattr(aIp, "max_soft_tokens"):
		aBudgets = getattr(sys.modules.get(type(aIp).__module__), "_SUPPORTED_SOFT_TOKENS", None) or (aIp.max_soft_tokens,)
		aIp.max_soft_tokens = int(os.environ.get("TDE_IMAGE_TOKENS") or max(aBudgets))
	aSig = inspect.signature(aCls.__init__).parameters
	aKw = {k: v for k, v in aPc.items() if k in aSig and not isinstance(v, dict)}
	if "image_seq_length" in aSig and hasattr(aIp, "max_soft_tokens"):
		aKw["image_seq_length"] = aIp.max_soft_tokens
	for k in ("feature_extractor", "video_processor"):
		if k in aSig:
			aKw[k] = None
	aKw.update({"image_processor": aIp, "tokenizer": aTok, "chat_template": aTemplate})
	aMod = sys.modules.get(aCls.__module__)
	if aMod is not None and hasattr(aMod, "num2words") and not aMod.num2words:
		# SmolVLM: its processor requires the package num2words, which only writes the number of frames of a video
		aMod.num2words = lambda n, **k: str(n)
	aCheck = ProcessorMixin.check_argument_for_proper_class
	# The video / audio processors left out (None): their class is not checked
	ProcessorMixin.check_argument_for_proper_class = lambda self, aName, aArg: None if aArg is None else aCheck(self, aName, aArg)
	try:
		return aCls(**aKw)
	finally:
		ProcessorMixin.check_argument_for_proper_class = aCheck


class Jev3De:
	"""The model loaded once; decide() = one decision read alone (decideBase() of assistant_chat.py), batch() = decisions
	read together (runBatchNoGrad()); both return {answer key: probability}. The start of the last batch is kept for the
	next one (prefix cache, keyed by its tokens, the md5 of its images and the state of the adapter)."""

	def __init__(self, aModelDir, device="auto", quant=0, cue=None, log=sys.stderr, pack=None, attn=None, dtype=None):
		import torch
		self.torch = torch
		self.log = log
		# pack: the ends of the decisions of a group packed in one row with a 4D mask (True, the default, as 3Denlive), or
		# read one after the other from the shared start, without any mask (False, JEV3DE_PACK=off): the cache cropped back
		# after each decision (a copy of the state for a hybrid model, as always). Without the mask, any attention kernel
		# works (FlashAttention, which takes no arbitrary mask), at the cost of one pass per decision. attn: the attention
		# of transformers (attn_implementation: "flash_attention_2", "sdpa", "eager"; JEV3DE_ATTN); FlashAttention turns
		# the packing off
		self.attn = attn or os.environ.get("JEV3DE_ATTN") or None
		# dtype: that of the weights and of the images ("bfloat16", as 3Denlive; "float32" to compare engines on a CPU
		# without bf16, where bf16 is emulated: JEV3DE_DTYPE). A model in 4 bits computes in bf16 whatever it is
		self.dtype = getattr(torch, dtype or os.environ.get("JEV3DE_DTYPE") or "bfloat16")
		self.pack = (os.environ.get("JEV3DE_PACK", "on").lower() not in ("off", "0", "false", "no")) if pack is None else bool(pack)
		if self.attn and "flash" in self.attn and self.pack:
			print("Jev3De: " + self.attn + " takes no 4D mask: the decisions read one after the other (pack off)", file=self.log, flush=True)
			self.pack = False
		aModelDir = os.path.expanduser(aModelDir)
		self.modelDir = aModelDir
		if device != "cpu" and torch.cuda.is_available():
			self.device = torch.device("cuda", 0)
		elif device != "cpu" and getattr(torch.backends, "mps", None) is not None and torch.backends.mps.is_available():
			self.device = torch.device("mps")
		else:
			self.device = torch.device("cpu")
		self.cuda = self.device.type == "cuda"
		if self.device.type == "cpu":
			torch.set_num_threads(max(1, os.cpu_count() or 1))
		from transformers import AutoTokenizer, Qwen3VLForConditionalGeneration
		try:
			from transformers import Qwen2VLImageProcessorPil as ImageProcessor
		except ImportError:
			from transformers import Qwen2VLImageProcessor as ImageProcessor
		torch.manual_seed(0)
		with open(os.path.join(aModelDir, "config.json"), encoding="utf-8") as aF:
			aConfig = json.load(aF)
		self.config = aConfig
		aRemote = {"trust_remote_code": True} if "auto_map" in aConfig else {}
		self.tok = AutoTokenizer.from_pretrained(aModelDir, **aRemote)
		aTemplateFile = os.path.join(aModelDir, "chat_template.json")
		if os.path.exists(aTemplateFile):
			with open(aTemplateFile, encoding="utf-8") as aF:
				self.template = json.load(aF)["chat_template"]
		else:
			self.template = self.tok.chat_template
		aVision = "vision_config" in aConfig
		# Two ways of reading an image. The image tokens of Qwen (<|image_pad|> expanded here to the tokens of the image,
		# M-RoPE, the Qwen2-VL image processor: Qwen3-VL, Qwen3.5): isVl. Another vision model reads its images through
		# its own processor (genericProcessor(): Gemma 4, SmolVLM2; Molmo3 when torchvision is importable): genVl. Else
		# text only (an image given is ignored, said once)
		self.isVl = aVision and bool(self.template) and "<|image_pad|>" in self.template
		self.proc = None
		if aVision and not self.isVl:
			try:
				self.proc = genericProcessor(aModelDir, self.tok, self.template)
			except Exception as e:
				print("Jev3De: no processor of the images (" + type(e).__name__ + ": " + str(e).split("\n")[0][:300] + ")", file=self.log, flush=True)
			if self.proc is None:
				print("Jev3De: the images of this model are not read: text only", file=self.log, flush=True)
		self.genVl = self.proc is not None
		self.sees = self.isVl or self.genVl
		self.genImageId = self.tok.convert_tokens_to_ids(self.proc.image_token) if self.genVl else -1
		# Hybrid models: a recurrent state (linear attention: Qwen3.5; Mamba / SSM layers) or attention on a sliding window
		# (Gemma 4): their cache cannot be cut back to a shorter prefix nor shared by the items of a packed row (a 4D mask
		# does not stop a recurrence, and it would replace the window of the sliding layers): the shared start read once,
		# then each decision goes on from a copy of that state
		aTextConfig = aConfig.get("text_config", aConfig)
		aLayerTypes = aTextConfig.get("layer_types") or []
		self.hybrid = "linear_attention" in aLayerTypes or any("mamba" in k or "ssm_state" in k for k in aTextConfig) \
			or "sliding_attention" in aLayerTypes
		self.imageProc = None
		if aVision:
			aArch = (aConfig.get("architectures") or [""])[0]
			if aArch == "Qwen3VLForConditionalGeneration":
				aModelClass = Qwen3VLForConditionalGeneration
			else:
				from transformers import AutoModelForImageTextToText as aModelClass
			if self.isVl:
				self.imageProc = ImageProcessor.from_pretrained(aModelDir)
		else:
			from transformers import AutoModelForCausalLM as aModelClass
		aQuant = {}
		if self.cuda and quant in (4, 8):
			from transformers import BitsAndBytesConfig
			# Kept in bf16: the output layer and every module of the model but its language model (vision encoder,
			# adapters), read from its structure on the meta device (the patterns match from the start of the full name)
			aSkip = ["lm_head"]
			if aVision:
				from transformers import AutoConfig
				aMetaConfig = AutoConfig.from_pretrained(aModelDir, **aRemote)
				with torch.device("meta"):
					aMeta = aModelClass.from_config(aMetaConfig, **aRemote) if hasattr(aModelClass, "from_config") else aModelClass._from_config(aMetaConfig)
				aInner, aPre = (aMeta.model, "model.") if hasattr(aMeta, "model") else (aMeta, "")
				aSkip += [re.escape(aPre + n) for n, _ in aInner.named_children() if n not in ("language_model", "text_model")]
				del aMeta
			if quant == 4:
				aQuant["quantization_config"] = BitsAndBytesConfig(load_in_4bit=True, bnb_4bit_quant_type="nf4",
					bnb_4bit_compute_dtype=torch.bfloat16, bnb_4bit_use_double_quant=True, llm_int8_skip_modules=aSkip)
			else:
				aQuant["quantization_config"] = BitsAndBytesConfig(load_in_8bit=True, llm_int8_skip_modules=aSkip)
		aAttn = {"attn_implementation": self.attn} if self.attn else {}
		if aQuant:
			# bitsandbytes places the quantized weights itself (no .to())
			self.dtype = torch.bfloat16
			self.model = aModelClass.from_pretrained(aModelDir, dtype=torch.bfloat16, device_map={"": 0}, **aQuant, **aRemote, **aAttn)
		else:
			self.model = aModelClass.from_pretrained(aModelDir, dtype=self.dtype, **aRemote, **aAttn)
			self.model.to(self.device)
		self.model.eval()
		# The answer channel opened after the generation prompt (a template that writes one first): the cue starts at
		# the answer itself
		self.answerOpen = "<|channel_start|>final<|content|>" if self.template and "<|channel_start|>final<|content|>" in self.template else ""
		# A model with its own code and its own cache class (a subclass of DynamicCache in its module): that class
		self.ownCache = None
		aModule = sys.modules.get(type(self.model).__module__) if aRemote else None
		if aModule is not None:
			from transformers import DynamicCache
			for aObj in vars(aModule).values():
				if isinstance(aObj, type) and issubclass(aObj, DynamicCache) and aObj.__module__ == aModule.__name__:
					self.ownCache = aObj
		print("Jev3De: " + type(self.model).__name__ + " on " + str(self.device) + (" in " + str(quant) + " bits" if aQuant else "")
			+ (" (hybrid: no packed row, a copy of the state per decision)" if self.hybrid else ("" if self.pack else " (pack off: one pass per decision, no mask)"))
			+ ((" attention " + self.attn) if self.attn else ""), file=self.log, flush=True)

		# The cue: "natural" (since 2.0.146) = the prompt ends with the part of "Answer: " every answer shares as the
		# tokenizer reads it; "space" = "Answer: " written whole (before 2.0.146)
		self.cueMode = cue or os.environ.get("TDE_DECIDE_CUE", "natural")
		self.cueBase = self.tok(CUE, add_special_tokens=False)["input_ids"]
		self.idents = []
		for aC in itertools.chain(string.ascii_uppercase, ("".join(p) for p in itertools.product(string.ascii_uppercase, repeat=2))):
			if self.candToken(aC)[1] == 1:
				self.idents.append(aC)
			if len(self.idents) >= MAX_IDENTS:
				break

		self.cacheKw = "cache" if "cache" in inspect.signature(self.model.forward).parameters else "past_key_values"
		self.mrope = self.isVl and hasattr(self.model.model, "get_rope_index")
		self.imagePad = self.tok.convert_tokens_to_ids("<|image_pad|>") if self.isVl else -1
		self.visionStart = self.tok.convert_tokens_to_ids("<|vision_start|>") if self.isVl else -1
		self.visionEnd = self.tok.convert_tokens_to_ids("<|vision_end|>") if self.isVl else -1
		self.prefix = {"ids": None, "cache": None, "delta": 0, "imgKey": None}
		self.lastCached = 0
		# For the checks only (check_identity.py): the raw logits of the answers of each decision, never used by the readout
		self.keepRaw = False
		self.raw = {}

		# Can the cache of a hybrid model go on with several tokens? Measured: the next token after a text read whole and
		# after its start then its end (a recurrent layer whose prompt is always read from a zero state cannot: then each
		# decision reads its whole prompt alone)
		self.resume = True
		if self.hybrid:
			with torch.no_grad():
				aProbe = self.tok("The assistant drives the interface of the application in place of the user: it selects a clip on the time lines, adds an effect to it and checks the result on the monitor before saying that the task is done.",
					return_tensors="pt", add_special_tokens=False).input_ids[0].to(self.device)
				n = aProbe.shape[0]
				aCut = n - 8
				aAr = torch.arange(n, dtype=torch.long, device=self.device)
				aWhole = self.model(input_ids=aProbe[None], position_ids=self.posIds(aAr), use_cache=True, logits_to_keep=1,
					**{self.cacheKw: self.newCache()}).logits[0, -1].float()
				aC = self.newCache()
				self.model(input_ids=aProbe[None, :aCut], position_ids=self.posIds(aAr[:aCut]), use_cache=True, logits_to_keep=1, **{self.cacheKw: aC})
				aPart = self.model(input_ids=aProbe[None, aCut:], position_ids=self.posIds(aAr[aCut:]), use_cache=True, logits_to_keep=1,
					**{self.cacheKw: aC}).logits[0, -1].float()
				aDiff = float((torch.softmax(aWhole, -1) - torch.softmax(aPart, -1)).abs().max())
				self.resume = aDiff < 0.1
				del aC

	# ---- the prompt ----

	def candToken(self, aCand):
		"""The token of an allowed answer after the cue, the tokens it takes, and the tokens of the cue before it"""
		aIds = self.tok(CUE + aCand, add_special_tokens=False)["input_ids"]
		n = 0
		while n < min(len(self.cueBase), len(aIds)) and self.cueBase[n] == aIds[n]:
			n += 1
		return (aIds[n] if n < len(aIds) else aIds[-1]), len(aIds) - n, n

	def cueFor(self, aCands):
		"""The cue of a decision as the tokenizer reads it before its answers: "Answer: A" is read "Answer", ":", " A", so
		the prompt ends with "Answer:" and the answer read is " A" (a prompt ending with a lone space, then " A", is a
		sequence never seen). A digit that is a token of its own ("Answer: 0" = "Answer", ":", " ", "0") keeps the space"""
		if self.cueMode == "space":
			return CUE
		return self.tok.decode(self.cueBase[:min(self.candToken(c)[2] for c in aCands)])

	def prepare(self, aMessages, aPaths):
		"""Prompt text (chat template, generation prompt) and image inputs of a conversation (images with the last user
		message). A decision is one user message: no system role"""
		torch = self.torch
		from PIL import Image
		aImgs = []
		if not self.sees:
			# A text model: no image
			aPaths = []
		for aPath in aPaths:
			aI = Image.open(aPath).convert("RGB")
			# Several images: each smaller (the tokens of the prompt)
			aSide = IMAGE_SIDE if len(aPaths) == 1 else max(640, IMAGE_SIDE * 2 // (len(aPaths) + 1))
			aI.thumbnail((aSide, aSide))
			aImgs.append(aI)
		aMs = []
		for i, m in enumerate(aMessages):
			aWithImgs = aImgs and i == len(aMessages) - 1 and m["role"] == "user"
			if not self.isVl and not aWithImgs:
				aMs.append({"role": m["role"], "content": m["text"]})
				continue
			aContent = [{"type": "text", "text": m["text"]}]
			if aImgs and i == len(aMessages) - 1 and m["role"] == "user":
				aContent = [{"type": "image"} for _ in aImgs] + aContent
			aMs.append({"role": m["role"], "content": aContent})
		# Reasoning off: a template with a thinking mode gets it disabled (the Instruct models of Qwen3-VL have none)
		aThink = {"enable_thinking": False} if self.template and "enable_thinking" in self.template else {}
		if self.template and "reasoning_effort" in self.template:
			aThink["reasoning_effort"] = "disabled"
		aText = self.tok.apply_chat_template(aMs, chat_template=self.template, tokenize=False, add_generation_prompt=True, **aThink)
		if self.answerOpen and not aText.endswith(self.answerOpen):
			aText += self.answerOpen
		# A generation prompt ending with its role and a colon (SmolVLM: "Assistant:"): the space given
		if aText.endswith(":"):
			aText += " "
		aExtra = {}
		if aImgs and "<|image_pad|>" in aText:
			aPix = self.imageProc(images=aImgs, return_tensors="pt")
			# Each <|image_pad|> expanded to the tokens of its image, in order
			for k in range(len(aImgs)):
				aN = int(aPix["image_grid_thw"][k].prod()) // (self.imageProc.merge_size ** 2)
				aText = aText.replace("<|image_pad|>", "<|placeholder|>" * aN, 1)
			aText = aText.replace("<|placeholder|>", "<|image_pad|>")
			aExtra = {"pixel_values": aPix["pixel_values"].to(self.device, dtype=self.dtype), "image_grid_thw": aPix["image_grid_thw"].to(self.device)}
		elif aImgs and self.genVl:
			# Another vision model: its processor expands the placeholders of the images when the prompt is tokenized
			# (inputs(), procIds())
			aExtra = {"_images": aImgs}
		return aText, aExtra, len(aImgs)

	def procIds(self, aText, aImgs):
		"""The tokens of a prompt holding the placeholders of images (another vision model than Qwen): expanded by its
		processor into the tokens of each image; the ids and the tensors of the images (on the device, floats in bf16,
		without the attention mask: causal)"""
		torch = self.torch
		aR = self.proc(text=[aText], images=[aImgs], return_tensors="pt", add_special_tokens=False)
		aExtra = {}
		for k, v in aR.items():
			if k in ("input_ids", "attention_mask") or not hasattr(v, "to"):
				continue
			aExtra[k] = v.to(self.device, dtype=self.dtype) if v.is_floating_point() else v.to(self.device)
		return aR["input_ids"][0].to(self.device), aExtra

	def genImageSpan(self, aIds, aExtra):
		"""First and last positions of the tokens of the images of a prompt read by the processor of another vision model:
		its mm_token_type_ids (the image tokens and their markers), else its image token; (length, -1) when none"""
		aMmT = aExtra.get("mm_token_type_ids") if aExtra else None
		if aMmT is not None and aMmT.shape[-1] == aIds.shape[0]:
			aMask = aMmT.view(-1) != 0
		else:
			aMask = aIds == self.genImageId
		aPos = aMask.nonzero()
		return (int(aPos[0][0]), int(aPos[-1][0])) if len(aPos) > 0 else (aIds.shape[0], -1)

	@staticmethod
	def perToken(aExtra, aFull, aC, aL):
		"""The tensors of the processor of a prompt of aFull tokens for its tokens aC..aL: those given per token (shape
		1 x aFull x ...: mm_token_type_ids...) cut, those of the images as they are"""
		return {k: (v[:, aC:aL] if v.dim() >= 2 and v.shape[0] == 1 and v.shape[1] == aFull and not k.startswith(("pixel", "image")) else v)
			for k, v in aExtra.items()}

	def userText(self, aD):
		"""The user message of a decision (Jevify format) and its allowed answers, their keys, the temperature"""
		aType = aD.get("type", "choice")
		aQ = aD.get("question", "")
		aOpts = aD.get("options")
		aLines = ["Question: " + aQ]
		if aType == "noul":
			aLines.append("Allowed answers: yes, no")
			aCands, aKeys = ["yes", "no"], ["1", "0"]
		elif aType == "score":
			aLines.append("Levels (ordered from lowest to highest):")
			aLines += [str(i) + ". " + str(c) for i, c in enumerate(aOpts)]
			aKeys = [str(i) for i in range(len(aOpts))]
			aCands = aKeys
			aLines.append("Allowed answers: " + ", ".join(aKeys))
		else:
			aKeys = list(aOpts.keys())
			aCands = self.idents[:len(aKeys)]
			aLines.append("Options:")
			for aId, k in zip(aCands, aKeys):
				aDesc = aOpts[k]
				aLines.append(aId + ". " + k + ((" — " + aDesc) if aDesc and aDesc != k else ""))
			aLines.append("Allowed answers: " + ", ".join(aCands))
		return "State:\n" + aD.get("state", "") + "\n\n" + "\n".join(aLines), aCands, aKeys, DECIDE_T.get(aType, 1.0)

	def decidePrompt(self, aD):
		"""The prompt of a decision, its image paths, the tokens of its allowed answers, their keys, the temperature"""
		aUser, aCands, aKeys, aTemp = self.userText(aD)
		aPaths = [aD["image"]] if aD.get("image") and self.sees else []
		aText, aExtra, aNImg = self.prepare([{"role": "user", "text": aUser}], aPaths)
		return aText + self.cueFor(aCands), aPaths, [self.candToken(c)[0] for c in aCands], aKeys, aTemp

	# ---- one decision alone ----

	def inputs(self, aText, aExtra):
		torch = self.torch
		if aExtra and "_images" in aExtra:
			# Another vision model: aExtra becomes the tensors of its processor
			from transformers import BatchEncoding
			aIds, aPix = self.procIds(aText, aExtra.pop("_images"))
			aExtra.update(aPix)
			return BatchEncoding({"input_ids": aIds[None], "attention_mask": torch.ones_like(aIds)[None]})
		aIn = self.tok([aText], return_tensors="pt", add_special_tokens=False).to(self.device)
		if aExtra:
			# Which tokens are those of the image: the M-RoPE positions of the image (rows, columns) are computed from them
			aExtra["mm_token_type_ids"] = (aIn.input_ids == self.imagePad).to(self.torch.int32)
		return aIn

	def decide(self, aD):
		"""A decision read alone, its whole prompt in one forward pass (no cache): {key: probability}"""
		torch = self.torch
		aType = aD.get("type", "choice")
		aUser, aCands, aKeys, aT = self.userText(aD)
		aText, aExtra, aNImg = self.prepare([{"role": "user", "text": aUser}], [aD["image"]] if aD.get("image") else [])
		aIn = self.inputs(aText + self.cueFor(aCands), aExtra)
		t0 = time.time()
		with torch.no_grad():
			self.model.model.rope_deltas = None
			# Only the logits of the last token
			aLogits = self.model(**aIn, **aExtra, logits_to_keep=1).logits[0, -1].float()
		aLp = torch.log_softmax(aLogits, -1)
		aS = torch.tensor([float(aLp[self.candToken(c)[0]]) for c in aCands]) / aT
		aP = torch.softmax(aS, -1).tolist()
		if self.keepRaw:
			self.raw = {0: dict(zip(aKeys, [float(aLogits[self.candToken(c)[0]]) for c in aCands]))}
		print("TIMING decide " + aType + " prompt=" + str(aIn.input_ids.shape[1]) + " options=" + str(len(aKeys)) + " time="
			+ ("%.2f" % (time.time() - t0)) + "s" + ((" images=" + str(aNImg)) if aExtra else ""), file=self.log, flush=True)
		return dict(zip(aKeys, aP))

	# ---- several decisions in one pass ----

	def newCache(self):
		if self.ownCache is not None:
			return self.ownCache(self.model.config)
		from transformers import DynamicCache
		return DynamicCache(config=self.model.config)

	def posIds(self, aPos):
		"""The position ids of the model for text tokens at the positions aPos (1D)"""
		if self.mrope:
			return aPos.view(1, 1, -1).expand(3, 1, -1)
		return aPos.view(1, -1)

	@staticmethod
	def imagesKey(aPaths):
		if not aPaths:
			return None
		aH = hashlib.md5()
		for aP in aPaths:
			with open(aP, "rb") as aF:
				aH.update(aF.read())
		aH.update(str(len(aPaths)).encode())
		return aH.hexdigest()

	def commonPrefix(self, aA, aB):
		n = min(aA.shape[0], aB.shape[0])
		if n == 0:
			return 0
		aEq = (aA[:n] == aB[:n]).to(self.torch.int8)
		aDiff = (aEq == 0).nonzero()
		return int(aDiff[0][0]) if aDiff.numel() > 0 else n

	def sharedStart(self, aIdsL, aExtra, aImgKey):
		"""The start the prompts aIdsL share read into the KV cache (or taken from the start kept): (cache, its length L,
		the position of the token after it, its tokens, the M-RoPE offset of its images, the tokens taken from the kept
		start). None when an image is not in the shared start (each decision read alone then)"""
		torch = self.torch
		aModel = self.model
		# At least one token of its own for each prompt (its last token gives the logits)
		aL = min(t.shape[0] for t in aIdsL) - 1
		for t in aIdsL[1:]:
			aL = min(aL, self.commonPrefix(aIdsL[0], t))
		if aL < 1:
			return None
		aIds = aIdsL[0][:aL]
		aFirstV = aL
		aLastV = -1
		if aExtra and self.genVl:
			# Another vision model: the tokens of its images (those of the first prompt, aExtra its tensors); the same images
			# at the same place in the others when they are in the shared start
			aFirstV, aLastV = self.genImageSpan(aIdsL[0], aExtra)
			if aLastV >= aL:
				return None
			aFirstV = min(aFirstV, aL)
		elif aExtra:
			for t in aIdsL:
				aE = (t == self.visionEnd).nonzero()
				if len(aE) > 0 and int(aE[-1][0]) >= aL:
					return None
			aVs = (aIds == self.visionStart).nonzero()
			aFirstV = int(aVs[0][0]) if len(aVs) > 0 else aL
			aVe = (aIds == self.visionEnd).nonzero()
			aLastV = int(aVe[-1][0]) if len(aVe) > 0 else -1
		aCache = None
		aC = 0
		aDelta = 0
		if self.prefix["cache"] is not None and not self.hybrid:
			aShared = min(self.commonPrefix(self.prefix["ids"], aIds), self.prefix["cache"].get_seq_length(), aL)
			aSameImg = self.prefix.get("imgKey") is not None and self.prefix.get("imgKey") == aImgKey and aShared > aLastV >= 0
			if not aSameImg:
				# The images read again with this prompt: the part taken stops before them
				aShared = min(aShared, aFirstV)
			if aShared >= PREFIX_REUSE_MIN:
				aCache = self.prefix["cache"]
				aRemove = aCache.get_seq_length() - aShared
				if aRemove > 0:
					aCache.crop(-aRemove)
				aC = aShared
				aDelta = self.prefix.get("delta", 0) if aSameImg else 0
		# The cache is changed by the batch: forgotten until it ends well
		self.prefix["cache"] = None
		self.prefix["ids"] = None
		if aCache is None:
			aCache = self.newCache()
		if aC < aL:
			aRest = aIds[aC:aL]
			if aExtra and aC <= aFirstV < aL and self.genVl:
				# Another vision model: the tensors of its images, those given per token cut with the part read, the
				# positions of the text
				aKw = self.perToken(aExtra, aIdsL[0].shape[0], aC, aL)
				aP = torch.arange(aC, aL, dtype=torch.long, device=self.device)
				aModel(input_ids=aRest[None], position_ids=self.posIds(aP), use_cache=True, logits_to_keep=1, **aKw, **{self.cacheKw: aCache})
				aDelta = 0
			elif aExtra and aC <= aFirstV < aL:
				# The images in the part read: the M-RoPE positions of the whole start (rows and columns of the images)
				aMm = (aIds == self.imagePad).to(torch.int32)[None]
				aPos3, aDeltas = aModel.model.get_rope_index(aIds[None], mm_token_type_ids=aMm, image_grid_thw=aExtra["image_grid_thw"])
				aModel.model.rope_deltas = None
				aModel(input_ids=aRest[None], pixel_values=aExtra["pixel_values"], image_grid_thw=aExtra["image_grid_thw"],
					mm_token_type_ids=aMm[:, aC:], position_ids=aPos3[:, :, aC:], use_cache=True, logits_to_keep=1, **{self.cacheKw: aCache})
				aDelta = int(aDeltas.view(-1)[0])
			else:
				aP = torch.arange(aC, aL, dtype=torch.long, device=self.device) + aDelta
				aModel(input_ids=aRest[None], position_ids=self.posIds(aP), use_cache=True, logits_to_keep=1, **{self.cacheKw: aCache})
		return aCache, aL, aL + aDelta, aIds, aDelta, aC

	def keepStart(self, aCache, aL, aIds, aDelta, aImgKey):
		"""The shared start kept for the next requests (the cache cropped back to it)"""
		if self.hybrid:
			# Its state is that of the end of the last decision read: nothing kept
			self.prefix["cache"] = None
			self.prefix["ids"] = None
			return
		aRemove = aCache.get_seq_length() - aL
		if aRemove > 0:
			aCache.crop(-aRemove)
		self.prefix["cache"] = aCache
		self.prefix["ids"] = aIds.detach()
		self.prefix["delta"] = aDelta
		self.prefix["imgKey"] = aImgKey

	def packedPass(self, aCache, aOwnerCols, aToks, aOwners, aPos, aKeep):
		"""One pass: aToks (their decision aOwners, positions aPos) after the columns of the cache (aOwnerCols: the decision
		of each column, -1 = the shared start); each token sees the shared start and the earlier tokens of its decision.
		The logits of the tokens aKeep; the decision of each column after the pass"""
		torch = self.torch
		aDevice = self.device
		aT = torch.tensor(aToks, dtype=torch.long, device=aDevice)
		aO = torch.tensor(aOwners, dtype=torch.long, device=aDevice)
		aAll = torch.cat([aOwnerCols, aO])
		aK0 = aOwnerCols.shape[0]
		aQ = aT.shape[0]
		aColQ = torch.arange(aK0, aK0 + aQ, device=aDevice)
		aCols = torch.arange(aK0 + aQ, device=aDevice)
		# Rows = the tokens of the pass (dim 3), columns = the cache + the tokens of the pass (dim 4): open on the shared
		# start, causal inside its own decision, closed on the others
		aMask = ((aAll[None, :] == -1) | (aAll[None, :] == aO[:, None])) & (aCols[None, :] <= aColQ[:, None])
		aP = torch.tensor(aPos, dtype=torch.long, device=aDevice)
		# logits_to_keep as a list: on a model spread over several GPUs a tensor of indices is moved to the first one
		aLog = self.model(input_ids=aT.view(1, -1), attention_mask=aMask[None, None], position_ids=self.posIds(aP), use_cache=True,
			logits_to_keep=list(aKeep), **{self.cacheKw: aCache}).logits[0]
		return aLog, aAll

	class Job:
		def __init__(self, aIdx, aSuffix):
			self.idx = aIdx
			self.suffix = aSuffix

	def runDecisions(self, aJobs, aCache, aL, aP0):
		"""The decisions read after the shared start, packed by PACK_TOKENS; their tokens removed from the cache after"""
		torch = self.torch
		aRes = {}
		if self.hybrid or not self.pack:
			# One decision after the other from the shared start, no mask (the causal mask of the model: any attention
			# kernel). A hybrid model goes on from a copy of the state of the start; a model of full attention from the
			# cache itself, cropped back to the start after each decision
			for aJ in aJobs:
				aC = copy.deepcopy(aCache) if self.hybrid else aCache
				aP = torch.arange(aP0, aP0 + len(aJ.suffix), dtype=torch.long, device=self.device)
				aLog = self.model(input_ids=torch.tensor([aJ.suffix], dtype=torch.long, device=self.device), position_ids=self.posIds(aP),
					use_cache=True, logits_to_keep=1, **{self.cacheKw: aC}).logits[0, -1]
				if self.hybrid:
					del aC
				else:
					aCache.crop(-len(aJ.suffix))
				aLp = torch.log_softmax(aLog.float(), -1)
				aS = torch.tensor([float(aLp[c]) for c in aJ.cands]) / aJ.temp
				aRes[aJ.idx] = dict(zip(aJ.keys, torch.softmax(aS, -1).tolist()))
				if self.keepRaw:
					self.raw[aJ.idx] = dict(zip(aJ.keys, [float(aLog[c]) for c in aJ.cands]))
			return aRes
		k = 0
		while k < len(aJobs):
			aChunk = []
			aN = 0
			while k < len(aJobs) and (not aChunk or aN + len(aJobs[k].suffix) <= PACK_TOKENS):
				aChunk.append(aJobs[k])
				aN += len(aJobs[k].suffix)
				k += 1
			aToks, aOwn, aPos, aKeep = [], [], [], []
			for j, aJ in enumerate(aChunk):
				aToks += aJ.suffix
				aOwn += [j] * len(aJ.suffix)
				# Each decision numbered from the token after the shared start, as if it were alone
				aPos += [aP0 + i for i in range(len(aJ.suffix))]
				aKeep.append(len(aToks) - 1)
			aLog, _ = self.packedPass(aCache, torch.full((aL,), -1, dtype=torch.long, device=self.device), aToks, aOwn, aPos, aKeep)
			aCache.crop(-len(aToks))
			for j, aJ in enumerate(aChunk):
				aLp = torch.log_softmax(aLog[j].float(), -1)
				aS = torch.tensor([float(aLp[c]) for c in aJ.cands]) / aJ.temp
				aRes[aJ.idx] = dict(zip(aJ.keys, torch.softmax(aS, -1).tolist()))
				if self.keepRaw:
					self.raw[aJ.idx] = dict(zip(aJ.keys, [float(aLog[j][c]) for c in aJ.cands]))
		return aRes

	def batch(self, aDecisions):
		"""Decisions read together: grouped by their images, each group's shared start read once (or taken from the start
		kept), then their ends packed. A list of {key: probability} in their order"""
		torch = self.torch
		with torch.no_grad():
			aResults = [None] * len(aDecisions)
			self.raw = {}
			t0 = time.time()
			aGroups = {}
			aPrompts = {}
			for i, aD in enumerate(aDecisions):
				aText, aPaths, aCands, aKeys, aTemp = self.decidePrompt(aD)
				aPrompts[i] = (aText, aPaths, aCands, aKeys, aTemp)
				aGroups.setdefault(self.imagesKey(aPaths), []).append(i)
			aTokens = 0
			aCachedAll = 0
			for aImgKey, aIdx in aGroups.items():
				aSets = [aIdx]
				aIdsL = {}
				aExtra = None
				aPaths = aPrompts[aIdx[0]][1]
				if aPaths:
					_, aExtra, _ = self.prepare([{"role": "user", "text": ""}], aPaths)
				# Another vision model: the tensors of the images of each prompt (those given per token differ in length)
				aExtraL = {}
				for i in aIdx:
					if aExtra and self.genVl:
						aIdsL[i], aExtraL[i] = self.procIds(aPrompts[i][0], aExtra["_images"])
					else:
						aIdsL[i] = self.tok([aPrompts[i][0]], return_tensors="pt", add_special_tokens=False).input_ids[0].to(self.device)
				if aExtraL:
					aExtra = aExtraL[aIdx[0]]
				aStart = self.sharedStart([aIdsL[i] for i in aIdx], aExtra, aImgKey) if len(aIdx) > 1 and self.resume else None
				if aStart is None:
					aSets = [[i] for i in aIdx]
				for aSet in aSets:
					if aStart is None:
						aStart = self.sharedStart([aIdsL[aSet[0]]], aExtraL.get(aSet[0], aExtra), aImgKey)
					aCache, aL, aP0, aIdsStart, aDelta, aC = aStart
					aCachedAll += aC
					aJobs = []
					for i in aSet:
						aJ = Jev3De.Job(i, aIdsL[i][aL:].tolist())
						aTokens += len(aJ.suffix)
						aJ.cands, aJ.keys, aJ.temp = aPrompts[i][2], aPrompts[i][3], aPrompts[i][4]
						aJobs.append(aJ)
					for k, v in self.runDecisions(aJobs, aCache, aL, aP0).items():
						aResults[k] = v
					self.keepStart(aCache, aL, aIdsStart, aDelta, aImgKey)
					aStart = None
			print("TIMING batch items=" + str(len(aDecisions)) + " groups=" + str(len(aGroups)) + " tokens=" + str(aTokens)
				+ " cached=" + str(aCachedAll) + " time=" + ("%.2f" % (time.time() - t0)) + "s", file=self.log, flush=True)
			# The tokens of the shared starts taken from the start kept by the request before (0: all read)
			self.lastCached = aCachedAll
			return aResults


def main():
	"""The protocol of assistant_chat.py, decisions only: {"decide": {...}} or {"batch": [{"decide": {...}}, ...]} per
	stdin line; "RESULT " + the JSON of the JSON text of the answer (as the original: the answer is a JSON text, quoted
	again), "FAIL <reason>" on an error, then "STATUS AssistantReady"."""
	aP = argparse.ArgumentParser()
	aP.add_argument("--model-dir", required=True)
	aP.add_argument("--device", default="auto")
	aP.add_argument("--quant", type=int, default=0)
	aP.add_argument("--pack", default=None, choices=["on", "off"], help="the 4D mask packing (default on, JEV3DE_PACK)")
	aP.add_argument("--attn", default=None, help="attn_implementation of transformers (flash_attention_2, sdpa, eager; JEV3DE_ATTN)")
	aP.add_argument("--dtype", default=None, help="bfloat16 (default, JEV3DE_DTYPE) or float32")
	aArgs = aP.parse_args()
	out("STATUS Starting")
	aJev = Jev3De(aArgs.model_dir, device=aArgs.device, quant=aArgs.quant, pack=None if aArgs.pack is None else aArgs.pack == "on",
		attn=aArgs.attn, dtype=aArgs.dtype)
	out("DEVICE " + aJev.device.type)
	out("STATUS AssistantReady")
	for aLine in sys.stdin:
		aLine = aLine.strip()
		if not aLine:
			continue
		try:
			aReq = json.loads(aLine)
			if aReq.get("batch") is not None:
				aItems = aReq["batch"]
				if not all(isinstance(it, dict) and it.get("decide") for it in aItems):
					raise ValueError("Jev3De: a batch of decisions only")
				aR = json.dumps(aJev.batch([it["decide"] for it in aItems]))
			elif aReq.get("decide"):
				aR = json.dumps(aJev.decide(aReq["decide"]))
			else:
				raise ValueError("Jev3De: decisions only (decide / batch)")
			out("RESULT " + json.dumps(aR))
		except Exception as e:
			traceback.print_exc()
			aOom = "out of memory" in str(e).lower() or type(e).__name__ == "OutOfMemoryError"
			out("FAIL " + ("OOM" if aOom else (type(e).__name__ + ": " + str(e)).replace("\n", " ")))
			aJev.prefix["cache"] = None
			aJev.prefix["ids"] = None
		out("STATUS AssistantReady")
	return 0


if __name__ == "__main__":
	sys.exit(main())
