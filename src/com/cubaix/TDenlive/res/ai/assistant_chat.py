# AI assistant of 3Denlive (run by com.cubaix.TDenlive.ai.Assistant).
#
# A Qwen3-VL Instruct model (2B, 4B or 8B, Apache-2.0, multilingual vision language model, transformers
# Qwen3VLForConditionalGeneration) chosen by 3Denlive for the GPU of the machine. Generic chat completion: the
# application builds the system prompt (rules, documentation of the Assistant folder, controls of the windows) and
# the conversation, the model answers (a JSON object the application reads). bf16 on CUDA, MPS or the CPU
# (--device cpu forces it; --gpus <nvidia-smi indexes>: the NVIDIA GPUs used, several = the model spread over them,
# each its part of the weights and of the context, --gpu-mem <MiB per GPU>). The model files are downloaded by 3Denlive before (no network access here).
# No torchvision in the environment: the image (optional, a capture of the window) goes through the PIL image
# processor and the image tokens are expanded here, as Qwen3VLProcessor does.
#
# Protocol on stdout, one line per message:
#  STATUS <key>              step (key of the AI.* language entries)
#  DEVICE <cuda|mps|cpu>     device used
#  STEP <done> <total>       generated tokens
#  PEAK <stage> <bytes>      peak GPU memory reserved (CUDA)
#  TIMING <text>             tokens of the prompt (cached = read from the prefix cache), durations
#  RESULT <json string>      answer of a request (one JSON line per request on stdin)
#  FAIL <OOM|STOPPED|text>   failure of a request (the server goes on)
#  ERROR <OOM|text>          failure
# Request: {"system": text, "messages": [{"role": "user"|"assistant", "text": text}...], "images": [paths] or absent,
#  "max_tokens": n, "stop_file": path or absent (created by 3Denlive: the generation stops at once),
#  "steps": [action names] or absent: the answer constrained while it is generated (StepGrammar): its first line
#  starts with ANSWER / QUESTION / ACTIONS; after an ACTIONS line, every line starts with one of the steps (an action
#  name followed by a space) or is LOOK / DONE: a small model can no longer invent an action}
# Decision request (no generation, one forward pass): {"decide": {"type": "choice"|"noul"|"score", "state": text,
#  "question": text, "options": {key: description} (choice) or [levels from lowest to highest] (score),
#  "image": path or absent}}: the prompt of Jevify (Apache-2.0, github.com/uspraveen/Jevify: state, question, options
#  lettered A, B..., "Allowed answers", cue "Answer: "), the logits of the allowed answers at the cue renormalized
#  over them (softmax / T); RESULT = a JSON object {key: probability} (noul: {"1": p yes, "0": p no})
import argparse
import json
import os
import re
import sys
import traceback

os.environ.setdefault("HF_HUB_OFFLINE", "1")
os.environ.setdefault("TRANSFORMERS_OFFLINE", "1")
# No kernels of the Hugging Face hub: transformers loads them by default when the package "kernels" is installed (it
# is, in the shared environment), and asks the hub for them: offline, the loading failed ("Version 2 of
# kernels-community/activation is not available in the local cache")
os.environ.setdefault("USE_HUB_KERNELS", "0")

# Longest side of the image given to the model
IMAGE_SIDE = 1280


def out(*aArgs):
	print(*aArgs, flush=True)


class Stopped(Exception):
	pass


def main():
	aP = argparse.ArgumentParser()
	aP.add_argument("--model-dir", required=True)
	aP.add_argument("--max-tokens", type=int, default=1200)
	aP.add_argument("--device", default="auto")
	aP.add_argument("--gpus", default=None)
	aP.add_argument("--gpu-mem", default=None)
	# 4 / 8: the weights of the language model quantized by bitsandbytes at the loading (NVIDIA only; the same files),
	# the vision encoder and the output layer kept in bf16
	aP.add_argument("--quant", type=int, default=0)
	aArgs = aP.parse_args()

	# Before torch: the GPUs chosen by 3Denlive (nvidia-smi order = PCI bus order), and less fragmentation of the
	# memory (an out of memory of 258 MB with 920 MB reserved but unallocated)
	aGpus = [g for g in (aArgs.gpus or "").split(",") if g.strip() != ""]
	if aArgs.device != "cpu" and aGpus:
		os.environ["CUDA_DEVICE_ORDER"] = "PCI_BUS_ID"
		os.environ["CUDA_VISIBLE_DEVICES"] = ",".join(aGpus)
	os.environ.setdefault("PYTORCH_CUDA_ALLOC_CONF", "expandable_segments:True")

	out("STATUS Starting")
	import torch

	if aArgs.device != "cpu" and torch.cuda.is_available():
		aDevice = torch.device("cuda", 0)
	elif aArgs.device != "cpu" and getattr(torch.backends, "mps", None) is not None and torch.backends.mps.is_available():
		aDevice = torch.device("mps")
	else:
		aDevice = torch.device("cpu")
	aCuda = aDevice.type == "cuda"
	out("DEVICE " + aDevice.type)
	aSpread = aCuda and torch.cuda.device_count() > 1
	print("Device: " + str(aDevice) + ("".join(" [" + str(i) + "] " + torch.cuda.get_device_name(i) for i in range(torch.cuda.device_count())) if aCuda else ""), file=sys.stderr, flush=True)
	if aDevice.type == "cpu":
		torch.set_num_threads(max(1, os.cpu_count() or 1))

	from transformers import AutoTokenizer, Qwen3VLForConditionalGeneration
	from transformers import LogitsProcessor, LogitsProcessorList, StoppingCriteria, StoppingCriteriaList
	try:
		from transformers import Qwen2VLImageProcessorPil as ImageProcessor
	except ImportError:
		from transformers import Qwen2VLImageProcessor as ImageProcessor
	from PIL import Image

	torch.manual_seed(0)
	out("STATUS LoadingAssistant")
	aTok = AutoTokenizer.from_pretrained(aArgs.model_dir)
	aImageProc = ImageProcessor.from_pretrained(aArgs.model_dir)
	with open(os.path.join(aArgs.model_dir, "chat_template.json"), encoding="utf-8") as aF:
		aTemplate = json.load(aF)["chat_template"]
	aQuant = {}
	if aCuda and aArgs.quant in (4, 8):
		from transformers import BitsAndBytesConfig
		aSkip = ["visual", "lm_head"]
		if aArgs.quant == 4:
			aQuant["quantization_config"] = BitsAndBytesConfig(load_in_4bit=True, bnb_4bit_quant_type="nf4",
				bnb_4bit_compute_dtype=torch.bfloat16, bnb_4bit_use_double_quant=True, llm_int8_skip_modules=aSkip)
		else:
			aQuant["quantization_config"] = BitsAndBytesConfig(load_in_8bit=True, llm_int8_skip_modules=aSkip)
		print("Assistant quantized in " + str(aArgs.quant) + " bits", file=sys.stderr, flush=True)
	if aSpread:
		# Spread over the GPUs, as evenly as their memory allows: each holds its part of the KV cache too
		aMem = None
		if aArgs.gpu_mem:
			aMem = {i: str(int(m)) + "MiB" for i, m in enumerate(aArgs.gpu_mem.split(","))}
		aModel = Qwen3VLForConditionalGeneration.from_pretrained(aArgs.model_dir, dtype=torch.bfloat16, device_map="balanced", max_memory=aMem, **aQuant)
		print("Assistant spread over " + str(torch.cuda.device_count()) + " GPUs", file=sys.stderr, flush=True)
	elif aQuant:
		# bitsandbytes places the quantized weights itself (no .to())
		aModel = Qwen3VLForConditionalGeneration.from_pretrained(aArgs.model_dir, dtype=torch.bfloat16, device_map={"": 0}, **aQuant)
	else:
		aModel = Qwen3VLForConditionalGeneration.from_pretrained(aArgs.model_dir, dtype=torch.bfloat16)
		aModel.to(aDevice)
	aModel.eval()

	import time

	# Text of each token, once (the grammar of the steps works on the text)
	aVocab = [aTok.decode([i]) for i in range(len(aTok))]
	aNewlineIds = [i for i, t in enumerate(aVocab) if "\n" in t]
	# Tokens starting with a space (the parameters after a complete action name)
	aSpaceIds = [i for i, t in enumerate(aVocab) if t.startswith(" ") and len(t) > 1 and "\n" not in t]
	aEos = aModel.generation_config.eos_token_id
	aEos = set(aEos if isinstance(aEos, (list, tuple)) else ([aEos] if aEos is not None else []))
	aEos.add(aTok.convert_tokens_to_ids("<|im_end|>"))

	HEADS = ["ANSWER ", "QUESTION ", "ACTIONS "]
	ENDS = ["LOOK", "DONE"]

	class StepGrammar(LogitsProcessor):
		"""Constrains the answer: first line ANSWER / QUESTION / ACTIONS; after ACTIONS, each line starts with
		"<step> " (a name of aSteps) or is LOOK / DONE. Only the start of each line is constrained (the
		parameters are free): the tokens that would make a line start otherwise are masked."""

		def __init__(self, aStart, aSteps):
			self.start = aStart
			self.steps = [w + " " for w in aSteps] + ENDS
			# Candidate tokens of the start of a line: their text (before a newline) is part of an option
			aSubs = set()
			for o in HEADS + self.steps:
				for a in range(len(o)):
					for b in range(a + 1, len(o) + 1):
						aSubs.add(o[a:b])
			self.cand = [i for i, t in enumerate(aVocab) if t and (t in aSubs or ("\n" in t and t.split("\n")[0] in aSubs))]
			self.badNl = None

		def partial(self, aSeg, aOpts):
			return aSeg == "" or any(o.startswith(aSeg) or aSeg.startswith(o) for o in aOpts)

		def complete(self, aSeg, aOpts):
			return any(aSeg.startswith(o) for o in aOpts) or aSeg.strip() in ENDS

		def ok(self, aText, aFirstLine):
			"""aText: the line in progress + a token. aFirstLine: that line is the first (the ACTIONS sentence)"""
			aSegs = aText.split("\n")
			for k, aSeg in enumerate(aSegs[:-1]):
				if not (k == 0 and aFirstLine) and not self.complete(aSeg, self.steps):
					return False
			if len(aSegs) == 1 and aFirstLine:
				return True
			return self.partial(aSegs[-1], self.steps)

		def __call__(self, aIds, aScores):
			aText = aTok.decode(aIds[0][self.start:])
			aLines = aText.split("\n")
			aFirst = aLines[0]
			aLine = aLines[-1]
			aKeep = None
			if len(aLines) == 1 and not any(aFirst.startswith(h) for h in HEADS):
				# The first word: ANSWER / QUESTION / ACTIONS
				aKeep = [i for i in self.cand if "\n" not in aVocab[i] and self.partial(aFirst + aVocab[i], HEADS)]
				if aFirst + " " in HEADS:
					# The word is complete: its text may follow (" Je...")
					aKeep += aSpaceIds
			elif not aFirst.startswith("ACTIONS "):
				return aScores
			elif len(aLines) > 1 and not any(aLine.startswith(o) for o in self.steps):
				# The start of a step line
				aKeep = [i for i in self.cand if self.ok(aLine + aVocab[i], False)]
				if aLine + " " in self.steps:
					# The action name is complete: its parameters may follow (" color=...")
					aKeep += aSpaceIds
				if aLine == "":
					aKeep += list(aEos)
			else:
				# A line already started well (the ACTIONS sentence, the parameters of a step): free, but a newline
				# must start a valid step line
				if self.badNl is None:
					self.badNl = [i for i in aNewlineIds if not self.ok(aVocab[i], True)]
				if self.badNl:
					aScores[:, self.badNl] = float("-inf")
				return aScores
			aMask = torch.full_like(aScores, float("-inf"))
			if aKeep:
				aMask[:, aKeep] = 0
				return aScores + aMask
			return aScores

	EXEC_HEADS = ["STEP", "DONE", "FAIL", "ASK", "ANSWER"]

	class ExecGrammar(LogitsProcessor):
		"""The answer of the executor: ONE line, STEP <tool> <parameters>, DONE, FAIL <reason>, ASK <question> or ANSWER <text>. The first
		word and the name of the tool (among aTools) are constrained: the tokens that would start otherwise are masked;
		the parameters and the reason are free, but OneLine stops the generation at the end of the line (the executor
		cannot write a report)."""

		def __init__(self, aStart, aTools, aHeads):
			self.start = aStart
			self.tools = list(aTools)
			# The first words allowed (ASK and ANSWER only when the orchestrator allows them)
			self.heads = [h for h in EXEC_HEADS if h in aHeads]
			aSubs = set()
			for o in self.heads + [" " + t for t in self.tools]:
				for a in range(len(o)):
					for b in range(a + 1, len(o) + 1):
						aSubs.add(o[a:b])
			self.cand = [i for i, t in enumerate(aVocab) if t and "\n" not in t and t in aSubs]
			self.ends = list(aEos) + aNewlineIds

		def okTool(self, aS):
			"""aS: what follows "STEP" (starts with a space): the name in progress is the start of a tool, or complete
			when something follows it"""
			if not aS.startswith(" "):
				return False
			aName = aS[1:]
			for k, c in enumerate(aName):
				if c in " \n":
					return aName[:k] in self.tools
			return any(t.startswith(aName) for t in self.tools)

		def __call__(self, aIds, aScores):
			aText = aTok.decode(aIds[0][self.start:])
			if aText.startswith("STEP"):
				aRest = aText[4:]
				if aRest[1:].count(" ") > 0 or "\n" in aRest:
					return aScores
				aKeep = [i for i in self.cand if self.okTool(aRest + aVocab[i])]
				if aRest[1:] in self.tools:
					# The name is complete: the parameters follow (any token starting with a space), or the line ends (a
					# tool without parameters)
					aKeep += self.ends + aSpaceIds + [i for i, t in enumerate(aVocab) if t == " "]
			elif aText == "DONE":
				aKeep = self.ends
			elif aText.startswith("DONE") or aText.startswith("FAIL") or aText.startswith("ASK") or aText.startswith("ANSWER"):
				return aScores
			else:
				aKeep = [i for i in self.cand if any(h.startswith(aText + aVocab[i]) for h in self.heads)]
			if not aKeep:
				return aScores
			aMask = torch.full_like(aScores, float("-inf"))
			aMask[:, aKeep] = 0
			return aScores + aMask

	class OneLine(StoppingCriteria):
		"""Stops the generation at the end of the first line (the executor answers with one line)"""

		def __init__(self, aStart):
			self.start = aStart

		def __call__(self, aIds, aScores, **aKw):
			return "\n" in aTok.decode(aIds[0][self.start:])

	class Progress(LogitsProcessor):
		def __init__(self, aMax):
			self.n = 0
			self.max = aMax
			# Time of the first token: the end of the reading of the prompt (prefill)
			self.first = None

		def __call__(self, aIds, aScores):
			self.n += 1
			if self.first is None:
				# The GPU computes asynchronously: synchronized to time the reading of the prompt
				if aDevice.type == "mps":
					torch.mps.synchronize()
				elif aCuda:
					for i in range(torch.cuda.device_count()):
						torch.cuda.synchronize(i)
				self.first = time.time()
			if self.n % 10 == 0:
				out("STEP " + str(min(self.n, self.max)) + " " + str(self.max))
			return aScores

	class StopFile(StoppingCriteria):
		def __init__(self, aPath):
			self.path = aPath
			self.n = 0
			self.stopped = False

		def __call__(self, aIds, aScores, **aKw):
			self.n += 1
			if self.path and self.n % 4 == 0 and os.path.exists(self.path):
				self.stopped = True
			return self.stopped

	class Loop(StoppingCriteria):
		"""A greedy small model may repeat the same step until the maximum ({"do": "click", "id": "c20"}, ... x 100):
		stopped once the last tokens are the same block of 4 to 60 tokens repeated LOOP_TIMES times (the application
		reads the steps given so far and drops the repeats)"""
		LOOP_TIMES = 4

		def __init__(self, aStart):
			self.start = aStart
			self.n = 0
			self.looped = False

		def __call__(self, aIds, aScores, **aKw):
			self.n += 1
			if self.n % 8 != 0:
				return False
			aT = aIds[0][self.start:].tolist()
			for k in range(4, 61):
				if len(aT) < k * self.LOOP_TIMES:
					break
				aB = aT[-k:]
				if all(aT[-k * (i + 1):len(aT) - k * i] == aB for i in range(1, self.LOOP_TIMES)):
					self.looped = True
					return True
			return False

	# Prefix cache: the keys / values of the last prompt read (the rules and the documentation of the system prompt
	# stay the same from one round of a request to the next, and between requests): a new prompt starting with the
	# same tokens reads only the rest (an image comes in the last message, after the cached part). Only for the prompts
	# of at least PREFIX_MIN tokens (the routing of the documentation, small, keeps the cache of the chat).
	PREFIX_MIN = 2000
	aPrefix = {"ids": None, "cache": None}

	def commonPrefix(aA, aB):
		n = min(aA.shape[0], aB.shape[0])
		if n == 0:
			return 0
		aEq = (aA[:n] == aB[:n]).to(torch.int8)
		aDiff = (aEq == 0).nonzero()
		return int(aDiff[0][0]) if aDiff.numel() > 0 else n

	def prepare(aMessages, aPaths):
		"""Prompt text (chat template, generation prompt) and image inputs of a conversation (images with the last
		user message)"""
		aImgs = []
		for aPath in aPaths:
			aI = Image.open(aPath).convert("RGB")
			# Several images: each smaller (the tokens of the prompt)
			aSide = IMAGE_SIDE if len(aPaths) == 1 else max(640, IMAGE_SIDE * 2 // (len(aPaths) + 1))
			aI.thumbnail((aSide, aSide))
			aImgs.append(aI)
		aMs = []
		for i, m in enumerate(aMessages):
			aContent = [{"type": "text", "text": m["text"]}]
			if aImgs and i == len(aMessages) - 1 and m["role"] == "user":
				aContent = [{"type": "image"} for _ in aImgs] + aContent
			aMs.append({"role": m["role"], "content": aContent})
		# Reasoning as low as possible: the Instruct models of Qwen3-VL do not reason (no thinking in their template);
		# a template with a thinking mode (a Thinking model) gets it disabled (Qwen3 has no "low" level)
		aThink = {"enable_thinking": False} if "enable_thinking" in aTemplate else {}
		aText = aTok.apply_chat_template(aMs, chat_template=aTemplate, tokenize=False, add_generation_prompt=True, **aThink)
		aExtra = {}
		if aImgs and "<|image_pad|>" in aText:
			aPix = aImageProc(images=aImgs, return_tensors="pt")
			# Each <|image_pad|> expanded to the tokens of its image, in order
			for k in range(len(aImgs)):
				aN = int(aPix["image_grid_thw"][k].prod()) // (aImageProc.merge_size ** 2)
				aText = aText.replace("<|image_pad|>", "<|placeholder|>" * aN, 1)
			aText = aText.replace("<|placeholder|>", "<|image_pad|>")
			aExtra = {"pixel_values": aPix["pixel_values"].to(aDevice, dtype=torch.bfloat16), "image_grid_thw": aPix["image_grid_thw"].to(aDevice)}
		return aText, aExtra, len(aImgs)

	def inputs(aText, aExtra):
		aIn = aTok([aText], return_tensors="pt", add_special_tokens=False).to(aDevice)
		if aExtra:
			# Which tokens are those of the image (1) or of the text (0): the M-RoPE positions of the image (its rows
			# and columns) are computed from them; without them the image tokens were placed as a line of text
			aExtra["mm_token_type_ids"] = (aIn.input_ids == aTok.convert_tokens_to_ids("<|image_pad|>")).to(torch.int32)
		return aIn

	# Decisions (Jevify format): the cue, the identifiers of the options (single tokens after the cue: A..Z, then
	# two letters), the temperatures of the readout
	CUE = "Answer: "
	DECIDE_T = {"choice": 1.0, "score": 1.0, "noul": 1.3}

	def candToken(aCand):
		aBase = aTok(CUE, add_special_tokens=False)["input_ids"]
		aIds = aTok(CUE + aCand, add_special_tokens=False)["input_ids"]
		n = 0
		while n < min(len(aBase), len(aIds)) and aBase[n] == aIds[n]:
			n += 1
		return (aIds[n] if n < len(aIds) else aIds[-1]), len(aIds) - n

	import itertools
	import string
	aIdents = []
	for aC in itertools.chain(string.ascii_uppercase, ("".join(p) for p in itertools.product(string.ascii_uppercase, repeat=2))):
		if candToken(aC)[1] == 1:
			aIdents.append(aC)
		if len(aIdents) >= 255:
			break

	def decide(aD):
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
			aCands = aIdents[:len(aKeys)]
			aLines.append("Options:")
			for aId, k in zip(aCands, aKeys):
				aDesc = aOpts[k]
				aLines.append(aId + ". " + k + ((" — " + aDesc) if aDesc and aDesc != k else ""))
			aLines.append("Allowed answers: " + ", ".join(aCands))
		aUser = "State:\n" + aD.get("state", "") + "\n\n" + "\n".join(aLines)
		aText, aExtra, aNImg = prepare([{"role": "user", "text": aUser}], [aD["image"]] if aD.get("image") else [])
		aIn = inputs(aText + CUE, aExtra)
		t0 = time.time()
		with torch.no_grad():
			aModel.model.rope_deltas = None
			# Only the logits of the last token (all of them: 151k values a token, 4.8 GB at 16000 tokens)
			aLogits = aModel(**aIn, **aExtra, logits_to_keep=1).logits[0, -1].float()
		aLp = torch.log_softmax(aLogits, -1)
		aT = DECIDE_T.get(aType, 1.0)
		aS = torch.tensor([float(aLp[candToken(c)[0]]) for c in aCands]) / aT
		aP = torch.softmax(aS, -1).tolist()
		out("TIMING decide " + aType + " prompt=" + str(aIn.input_ids.shape[1]) + " options=" + str(len(aKeys)) + " time=" + ("%.2f" % (time.time() - t0)) + "s" + ((" images=" + str(aNImg)) if aExtra else ""))
		return json.dumps(dict(zip(aKeys, aP)))

	def generate(aReq):
		if aReq.get("decide"):
			return decide(aReq["decide"])
		aMax = int(aReq.get("max_tokens") or aArgs.max_tokens)
		aStopPath = aReq.get("stop_file")
		# The images (captures of the window, of the monitor, checks), in their order, with the last message
		aPaths = list(aReq.get("images") or [])
		if aReq.get("image"):
			aPaths = [aReq["image"]] + aPaths
		aMessages = [{"role": "system", "text": aReq.get("system", "")}] + [{"role": m.get("role", "user"), "text": m.get("text", "")} for m in aReq.get("messages", [])]
		aText, aExtra, aNImg = prepare(aMessages, aPaths)
		aIn = inputs(aText, aExtra)
		print("Assistant request: " + str(aIn.input_ids.shape[1]) + " tokens" + ((", " + str(aNImg) + " image(s)") if aExtra else ""), file=sys.stderr, flush=True)
		aStop = StopFile(aStopPath)
		aLoop = Loop(aIn.input_ids.shape[1])
		aProg = Progress(aMax)
		aLen = aIn.input_ids.shape[1]
		aProcs = [aProg]
		aExec = bool(aReq.get("exec"))
		if aExec:
			aProcs.append(ExecGrammar(aLen, aReq["exec"], aReq.get("exec_heads") or EXEC_HEADS))
		elif aReq.get("steps"):
			aProcs.append(StepGrammar(aLen, aReq["steps"]))
		aUseCache = aLen >= PREFIX_MIN
		aCache = None
		aCached = 0
		if aUseCache and aPrefix["cache"] is not None:
			# The common start, less one token (the model needs at least one token to read)
			aCached = min(commonPrefix(aPrefix["ids"], aIn.input_ids[0]), aPrefix["cache"].get_seq_length(), aLen - 1)
			if aExtra:
				# The image must be read with this prompt: the cached part stops before it (a prompt the same as the
				# previous one up to after its image, a task done again, kept its image tokens in the cache: "Image
				# features and image tokens do not match, tokens: 0")
				aVs = (aIn.input_ids[0] == aTok.convert_tokens_to_ids("<|vision_start|>")).nonzero()
				if len(aVs) > 0:
					aCached = min(aCached, int(aVs[0][0]))
			if aCached >= 512:
				aCache = aPrefix["cache"]
				# crop(-n): the last n tokens removed (transformers 5)
				aRemove = aCache.get_seq_length() - aCached
				if aRemove > 0:
					aCache.crop(-aRemove)
			else:
				aCached = 0
		if aUseCache:
			# The cache is changed by the generation: forgotten until it ends well
			aPrefix["cache"] = None
			aPrefix["ids"] = None
			if aCache is None:
				from transformers import DynamicCache
				aCache = DynamicCache(config=aModel.config)
			# Text only: the positions of M-RoPE are those of the text. With an image (in the last message, after the
			# cached part): computed again on the whole prompt (the cached tokens before the image are text: the same)
			aModel.model.rope_deltas = None if aExtra else torch.zeros((1, 1), dtype=torch.long, device=aDevice)
		t0 = time.time()
		with torch.no_grad():
			# Greedy: the answer is read by the application
			aKw = {"past_key_values": aCache} if aCache is not None else {}
			# use_cache: the KV cache of the generation (each token reads only itself, not the whole prompt again)
			aIds = aModel.generate(**aIn, **aExtra, **aKw, max_new_tokens=aMax, do_sample=False, use_cache=True
				, logits_processor=LogitsProcessorList(aProcs)
				, stopping_criteria=StoppingCriteriaList([aStop, aLoop] + ([OneLine(aLen)] if aExec else [])))
		t1 = time.time()
		if aStop.stopped:
			raise Stopped()
		if aUseCache:
			aPrefix["cache"] = aCache
			aPrefix["ids"] = aIds[0].detach()
		aOut = aIds.shape[1] - aLen
		aPre = (aProg.first or t1) - t0
		out("TIMING kv=" + ("on" if aModel.generation_config.use_cache is not False else "off") + " prompt=" + str(aLen) + " cached=" + str(aCached) + " read=" + ("%.1f" % aPre) + "s output=" + str(aOut)
			+ " generated=" + ("%.1f" % (t1 - t0 - aPre)) + "s" + ((" images=" + str(aNImg)) if aExtra else "") + (" looped" if aLoop.looped else ""))
		if aCuda:
			out("PEAK assistant " + str(sum(torch.cuda.max_memory_reserved(i) for i in range(torch.cuda.device_count()))))
		aR = aTok.decode(aIds[0][aIn.input_ids.shape[1]:], skip_special_tokens=True).strip()
		aR = re.sub(r"<think>.*?</think>", "", aR, flags=re.S).strip()
		if aExec:
			aR = aR.split("\n")[0].strip()
		if aLoop.looped:
			print("Assistant: generation stopped, the same tokens repeated", file=sys.stderr, flush=True)
		print("Assistant answer: " + aR.replace("\n", " ")[:2000], file=sys.stderr, flush=True)
		return aR

	out("STATUS AssistantReady")
	for aLine in sys.stdin:
		aLine = aLine.strip()
		if not aLine:
			continue
		try:
			aR = generate(json.loads(aLine))
			out("RESULT " + json.dumps(aR))
		except Stopped:
			out("FAIL STOPPED")
		except Exception as e:
			traceback.print_exc()
			aOom = "out of memory" in str(e).lower() or type(e).__name__ == "OutOfMemoryError"
			out("FAIL " + ("OOM" if aOom else (type(e).__name__ + ": " + str(e)).replace("\n", " ")))
			aPrefix["cache"] = None
			aPrefix["ids"] = None
			if aCuda:
				import gc
				gc.collect()
				torch.cuda.empty_cache()
		out("STATUS AssistantReady")
	return 0


if __name__ == "__main__":
	try:
		sys.exit(main())
	except Exception as e:
		traceback.print_exc()
		aOom = "out of memory" in str(e).lower() or type(e).__name__ == "OutOfMemoryError"
		out("ERROR " + ("OOM" if aOom else (type(e).__name__ + ": " + str(e)).replace("\n", " ")))
		sys.exit(1)
