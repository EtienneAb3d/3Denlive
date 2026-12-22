# AI assistant of 3Denlive (run by com.cubaix.TDenlive.ai.Assistant).
#
# A Qwen3-VL Instruct model (2B, 4B or 8B, Apache-2.0, multilingual vision language model, transformers
# Qwen3VLForConditionalGeneration) chosen by 3Denlive for the GPU of the machine; a Qwen3.5 model is read too (0.8B to
# 9B, Apache-2.0, the same image tokens and processor; hybrid: linear attention layers whose cache is a recurrent
# state, see aHybrid; its kernels flash-linear-attention used when importable, else the reference code of
# transformers), and a text model (no vision_config: a model made for code; Olala 1.0 mini of OVHcloud, Mamba-3 layers
# with attention layers, its own code (auto_map: trust_remote_code), a reasoning model whose reasoning is disabled and
# whose answer channel is opened here, see aAnswerOpen), and a model released as a GGUF file only (a folder holding a
# .gguf and no config.json: the ternary Bonsai 2.5 27B of PrismML), served by llama-server (llamaMain(): the same
# requests, see the llama.cpp backend below), and a model of an API of chat completions (a folder holding an
# api.json: Mistral Small 4 for the benches, a reference; apiMain(), its decisions drawn, no logprob). Other vision language models (Gemma 4, SmolVLM2) read their images
# through their own processor (genericProcessor(): built from its image processor of PIL, aGenVl); Molmo3, whose image
# processor needs torchvision (absent from the environment of the application; the benches give it a folder of their
# own on PYTHONPATH), is read as text only without it. Generic chat completion: the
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
# Batch request: {"batch": [items], "stop_file": path}: decisions and generations read in one pass, the start of the
#  prompts they share read once (runBatch()); RESULT = a JSON list in the order of the items.
# Decision request (no generation, one forward pass): {"decide": {"type": "choice"|"noul"|"score", "state": text,
#  "question": text, "options": {key: description} (choice) or [levels from lowest to highest] (score),
#  "image": path or absent}}: the prompt of Jevify (Apache-2.0, github.com/uspraveen/Jevify: state, question, options
#  lettered A, B..., "Allowed answers", cue "Answer: " cut before the space the answers carry, cueFor()), the logits
#  of the allowed answers at the cue renormalized over them (softmax / T); RESULT = a JSON object {key: probability} (noul: {"1": p yes, "0": p no})
import argparse
import importlib.util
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


def fastExperts(aModel):
	"""The PyTorch experts of a mixture of experts without its Triton kernels (Olala without scattermoe: TorchMoEMLP,
	one pair of matmuls per expert used, 256 experts in each of 36 layers: 1.1 s of the 1.9 s of a prompt of 1081
	tokens, launches mostly) computed in one batched matmul pair per layer: the tokens of each expert gathered in a row
	of its own, padded to the largest count; the same products (bf16, the sums of the gates in fp32). A step of a few
	tokens keeps the loop (6 experts)"""
	import torch
	aModule = sys.modules.get(type(aModel).__module__)
	aCls = getattr(aModule, "TorchMoEMLP", None) if aModule is not None else None
	if aCls is None or getattr(aModule, "MOE_IMPL", "") != "torch":
		return
	aLoop = aCls.forward

	def forward(self, x, expert_p, expert_idxs):
		aShape = x.shape
		aX = x.reshape(-1, aShape[-1])
		aTopK = expert_idxs.shape[-1]
		aFlat = expert_idxs.reshape(-1)
		if aFlat.numel() < 64:
			return aLoop(self, x, expert_p, expert_idxs)
		E = self.num_experts
		aCounts = torch.bincount(aFlat, minlength=E)
		M = int(aCounts.max())
		if E * M * max(self.hidden_size, self.input_size) > (1 << 28):
			# The padded rows above 512 MB (a long prompt whose tokens go mostly to one expert): the loop
			return aLoop(self, x, expert_p, expert_idxs)
		aOrder = torch.argsort(aFlat, stable=True)
		aTokOf = aOrder // aTopK
		aGate = expert_p.reshape(-1)[aOrder].float()
		aExp = aFlat[aOrder]
		aRank = torch.arange(aFlat.numel(), device=aX.device) - (torch.cumsum(aCounts, 0) - aCounts)[aExp]
		aIn = aX.new_zeros(E, M, aX.shape[1])
		aIn[aExp, aRank] = aX[aTokOf]
		aH = self.activation(torch.bmm(aIn, self.experts.weight.to(aX.dtype).transpose(1, 2)))
		aY = torch.bmm(aH, self.output_experts.weight.to(aX.dtype).transpose(1, 2))[aExp, aRank]
		aOut = torch.zeros(aX.shape[0], self.input_size, device=aX.device, dtype=torch.float32)
		aOut.index_add_(0, aTokOf, aY.float() * aGate[:, None])
		return aOut.to(aX.dtype).view(*aShape[:-1], self.input_size)

	import types
	aCls.forward = forward
	n = 0
	for m in aModel.modules():
		if isinstance(m, aCls):
			# A model spread by accelerate: its hook keeps the forward of each module (_old_forward), called by the
			# forward it put on the instance
			if hasattr(m, "_old_forward"):
				m._old_forward = types.MethodType(forward, m)
			else:
				m.forward = types.MethodType(forward, m)
			n += 1
	print("Assistant experts: batched matmuls (no Triton kernels), " + str(n) + " layers", file=sys.stderr, flush=True)


def bandAttention(aModel):
	"""The eager attention of a model with its own code (Olala without flash-attn: eager_attention_forward of its
	module) computes the scores of all the queries against all the keys at once, in fp32: heads x L x L x 4 bytes, 2.3 GB
	for a question of the help (about 5000 tokens), out of memory on a card of 12 GB holding half of the model. The same
	function called on bands of queries, each with the keys up to its last query (causal: the keys after it are masked;
	the function finds the place of the queries from Lk - Lq, so each band gets exactly its rows)"""
	aModule = sys.modules.get(type(aModel).__module__)
	aOld = getattr(aModule, "eager_attention_forward", None) if aModule is not None else None
	if aOld is None:
		return
	import torch

	def forward(query, key, value, causal=True, **kw):
		# query (B, Lq, H, D), key / value (B, Lk, h, D)
		aLq, aLk = query.size(1), key.size(1)
		aRows = max(16, (1 << 27) // max(1, query.size(0) * query.size(2) * aLk * 4))
		if not causal or aLq <= aRows or aLk < aLq:
			return aOld(query, key, value, causal=causal, **kw)
		aPast = aLk - aLq
		aOut = []
		for s in range(0, aLq, aRows):
			e = min(aLq, s + aRows)
			aOut.append(aOld(query[:, s:e], key[:, :aPast + e], value[:, :aPast + e], causal=True, **kw))
		return torch.cat(aOut, dim=1)

	aModule.eager_attention_forward = forward
	print("Assistant attention: eager by bands of queries", file=sys.stderr, flush=True)


# ===== llama.cpp backend =====
# A model given as a GGUF file (a model released for llama.cpp only: the ternary Bonsai 2.5 27B of PrismML): its folder
# holds a .gguf (TDE_GGUF = a part of the name to choose one; the mmproj / -mtp files left out). The script starts
# llama-server (TDE_LLAMA_SERVER, else llama.cpp/bin/llama-server of the Models folder, else the PATH; TDE_LLAMA_ARGS
# = more options; its log in TDE_LLAMA_LOG or the temporary folder) on a free local port, killed with the script
# (PR_SET_PDEATHSIG), and serves the same requests through its HTTP API, with the same prompts (the chat template of
# the GGUF, thinking disabled):
#  - a decision: the probabilities of the first token before sampling (n_probs, softmax of the whole vocabulary), the
#    allowed answers read there and renormalized over them / T, as the transformers path;
#  - a generation: streamed, the grammars of the executor and of the steps given as GBNF, the stops, the loops and
#    the stop file checked here (the connection closed: llama-server stops the task);
#  - a batch: the items one after the other; the start they share read once first (a request of that start alone),
#    so that each item reads only its rest: llama-server keeps a checkpoint of the state at the start of the last
#    batch of a prompt, which a hybrid model needs (its recurrent state cannot be cut back to a shorter prefix).
# Images: the vision projector next to the model (a .gguf with "mmproj" in its name, mmprojOf(); TDE_MMPROJ=off: none)
# loaded by --mmproj; the screenshots reduced as for the other models (IMAGE_SIDE), given in base64: the template puts
# the media marker of the server where they go (/apply-template with image parts), the prompt is then sent as its text
# with the images (multimodal_data). The start of a batch shared by prompts with images is cut after a newline (the
# tokens of the start then those of every prompt). No CodeGrammar (the coder mode).
LLAMA_NPROBS = 200


def genericProcessor(aDir, aTok, aTemplate):
	"""The processor of the images of a vision model whose image tokens are not those of Qwen (Gemma 4, SmolVLM2): its
	class built here from its image processor of PIL and the tokenizer, without its video / audio processors, whose
	classes need torchvision (absent from the environment: from_pretrained() of the processor fails on them although no
	video is read). It expands the image placeholder of the chat template into the tokens of each image and gives the
	tensors of the images. An exception when it cannot be built (Molmo3 without torchvision: its image processor has no
	PIL version): text only"""
	import inspect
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
	# The budget of image tokens (Gemma 4: 70, 140, 280 by default, 560 or 1120, max_soft_tokens): the largest, its card
	# advises the large ones for small texts (OCR, documents, interfaces) and a capture of the window is made of them;
	# 1120 tokens for the 1280 x 700 capture, Qwen3-VL reads it in 880. TDE_IMAGE_TOKENS: another budget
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


# FlashAttention 2 of the assistant (2.0.172): no flash_attn package (no wheel for torch 2.15 + CUDA 13.2), the kernel
# kernels-community/flash-attn2 of the Hugging Face hub (a repository of type kernel, prebuilt by kernel-builder,
# BSD-3-Clause; Linux x86_64 / aarch64 only, CUDA 12.6 to 13.5, archs 8.0 and later), downloaded by 3Denlive into
# <Models>/Kernels/flash-attn2 (build/<variant>/: the variant of the torch of the environment, Assistant.java), loaded by
# the library `kernels` through LOCAL_KERNELS: no network, no cache of the hub (the sandbox of the real benches)
FLASH_KERNEL = "kernels-community/flash-attn2"
FLASH_HEAD_DIM_MAX = 256


def flashKernel(aModelDir, aTorch):
	"""The folder of the kernel of FlashAttention 2 when it can run here (Linux, CUDA, every visible card of compute
	capability 8.0 or more, a build of the CUDA of torch for this processor): (folder, None), else (None, the reason)"""
	import platform
	if not sys.platform.startswith("linux"):
		return None, "not Linux"
	if not aTorch.cuda.is_available() or not aTorch.version.cuda:
		return None, "no CUDA"
	for i in range(aTorch.cuda.device_count()):
		if tuple(aTorch.cuda.get_device_capability(i)) < (8, 0):
			return None, aTorch.cuda.get_device_name(i) + " older than Ampere"
	aDir = os.path.join(os.path.dirname(os.path.abspath(aModelDir)), "Kernels", "flash-attn2")
	aSuffix = "-cu" + aTorch.version.cuda.replace(".", "") + "-" + platform.machine() + "-linux"
	aBuild = os.path.join(aDir, "build")
	if os.path.isdir(aBuild) and any(v.endswith(aSuffix) for v in os.listdir(aBuild)):
		return aDir, None
	return None, "no kernel *" + aSuffix + " in " + aDir


def headDims(aConfig):
	"""The widths of the heads of attention a config declares (head_dim, global_head_dim..., its sub configs included)"""
	aOut = []
	if isinstance(aConfig, dict):
		for k, v in aConfig.items():
			if isinstance(v, dict):
				aOut += headDims(v)
			elif k.endswith("head_dim") and isinstance(v, int) and not isinstance(v, bool):
				aOut.append(v)
	return aOut


def ggufOf(aDir):
	"""The GGUF model file of a folder (or the file itself), None: a transformers model"""
	if os.path.isfile(aDir) and aDir.endswith(".gguf"):
		return aDir
	if not os.path.isdir(aDir) or os.path.exists(os.path.join(aDir, "config.json")):
		return None
	aFs = sorted(f for f in os.listdir(aDir) if f.endswith(".gguf") and "mmproj" not in f.lower() and "-mtp" not in f.lower()
		and not f.lower().startswith("mtp-"))
	aWanted = os.environ.get("TDE_GGUF")
	if aWanted:
		aFs = [f for f in aFs if aWanted in f] or aFs
	return os.path.join(aDir, aFs[0]) if aFs else None


def mmprojOf(aGguf):
	"""The vision projector next to a GGUF model ("mmproj" in its name; TDE_MMPROJ filters, else the BF16 / F16 one),
	None: no image read"""
	aDir = os.path.dirname(os.path.abspath(aGguf))
	aFs = sorted(f for f in os.listdir(aDir) if f.endswith(".gguf") and "mmproj" in f.lower())
	aWanted = os.environ.get("TDE_MMPROJ")
	if aWanted == "off":
		return None
	if aWanted:
		aFs = [f for f in aFs if aWanted in f] or aFs
	else:
		aFs = sorted(aFs, key=lambda f: 0 if "bf16" in f.lower() else (1 if "f16" in f.lower() else 2))
	return os.path.join(aDir, aFs[0]) if aFs else None


def ggufStrings(aPath, aKeys):
	"""The string values of some keys of the metadata of a GGUF file (version 2 or 3; read up to the last of them),
	{} when it cannot be read"""
	import struct
	SIZES = {0: 1, 1: 1, 2: 2, 3: 2, 4: 4, 5: 4, 6: 4, 7: 1, 10: 8, 11: 8, 12: 8}
	aOut = {}
	try:
		with open(aPath, "rb") as f:
			if f.read(4) != b"GGUF":
				return aOut
			aVer, aNt, aNkv = struct.unpack("<IQQ", f.read(20))

			def text():
				(n,) = struct.unpack("<Q", f.read(8))
				return f.read(n).decode("utf-8", "replace")

			def skip(aType):
				if aType == 8:
					text()
				elif aType == 9:
					aItem, n = struct.unpack("<IQ", f.read(12))
					if aItem == 8:
						for _ in range(n):
							text()
					else:
						f.seek(SIZES[aItem] * n, 1)
				else:
					f.seek(SIZES[aType], 1)

			for _ in range(aNkv):
				aKey = text()
				(aType,) = struct.unpack("<I", f.read(4))
				if aKey in aKeys and aType == 8:
					aOut[aKey] = text()
					if len(aOut) == len(aKeys):
						break
				else:
					skip(aType)
	except Exception:
		pass
	return aOut


# The most tokens of an image for the vision projectors of the Qwen-VL family (Qwen2-VL to Qwen3-VL, Qwen3.5: 32 x 32
# pixels a token): the screenshots reduced to IMAGE_SIDE take fewer (1280 x 693: 880 tokens), the default of llama.cpp
# (46 x 46 = 2116) reserved a compute buffer of the vision encoder for 2116 tokens; measured on the 2B: 322 -> 156 MiB on
# the card, the same tokens and probabilities for a screenshot. Only lowers the default of the projector: the other
# families keep theirs (Gemma 4: 280, which a cap of 1024 would raise). TDE_LLAMA_IMAGE_TOKENS: another value, 0 = none
QWEN_IMAGE_TOKENS = 1024


def imageTokensCap(aMmproj):
	"""--image-max-tokens of llama-server for this vision projector, None: its own default"""
	aV = os.environ.get("TDE_LLAMA_IMAGE_TOKENS")
	if aV is not None and aV.strip() != "":
		return int(aV) if int(aV) > 0 else None
	aType = ggufStrings(aMmproj, {"clip.projector_type"}).get("clip.projector_type", "")
	return QWEN_IMAGE_TOKENS if aType.lower().startswith("qwen") else None


def gbnfLit(aS):
	return "\"" + aS.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "\\n") + "\""


def execGbnf(aTools, aHeads):
	"""ExecGrammar as GBNF: ONE line, STEP <tool> [parameters], DONE, FAIL / ASK / ANSWER [text]"""
	aAlts = []
	for h in ["STEP", "DONE", "FAIL", "ASK", "ANSWER"]:
		if h not in aHeads:
			continue
		if h == "STEP":
			if aTools:
				aAlts.append("\"STEP \" tool (\" \" [^\\n]*)?")
		elif h == "DONE":
			aAlts.append("\"DONE\"")
		else:
			aAlts.append(gbnfLit(h) + " [^\\n]*")
	g = "root ::= " + " | ".join(aAlts or ["[^\\n]*"]) + "\n"
	if aTools:
		g += "tool ::= " + " | ".join(gbnfLit(t) for t in aTools) + "\n"
	return g


def stepsGbnf(aSteps):
	"""StepGrammar as GBNF: ANSWER / QUESTION <text>, or ACTIONS <sentence> then lines "<step> ..." / LOOK / DONE"""
	g = "root ::= \"ANSWER \" any | \"QUESTION \" any | \"ACTIONS \" line (\"\\n\" sline)*\n"
	g += "any ::= [^\\x00]*\nline ::= [^\\n]*\n"
	g += "sline ::= step \" \" line | \"LOOK\" | \"DONE\"\n"
	g += "step ::= " + " | ".join(gbnfLit(s) for s in aSteps) + "\n"
	return g


# The code of the coder mode (parse: "python" of a generation), shared by the paths of transformers and llama.cpp
def reindented(aPrefill, aBody):
	"""The prefill and the answer as one code: the prefill ends with the indentation of the body, and the model
	often starts with a space of its own (" open_project(...)": 5 spaces, an IndentationError that left the body
	empty); the lines of the body put back at 4 spaces, their own indentation kept relative to each other"""
	aInd = len(aPrefill) - len(aPrefill.rstrip(" "))
	aLines = ((" " * aInd) + aBody).split("\n")
	aMin = min([len(l) - len(l.lstrip(" ")) for l in aLines if l.strip()] or [0])
	aOut = [("    " + l[aMin:]) if l.strip() else "" for l in aLines]
	return aPrefill.rstrip(" ") + "\n".join(aOut)

def pyTrace(aCode):
	"""The statements of a Python code (its execution trace to come): each statement with its line, its kind, its
	target, its expressions as trees ({"call": callee, "args", "kw"}, {"name"}, {"attr": [obj, name]}, {"const"},
	{"op", "l", "r"}, {"cmp": [ops], "l", "r": [...]}, {"not"}, {"and" / "or": [...]}, {"list"}, {"neg"}); a code cut
	in the middle of a line (the maximum of tokens) parsed without its last lines"""
	import ast

	def ex(n):
		if n is None:
			return None
		if isinstance(n, ast.Call):
			return {"call": ex(n.func), "args": [ex(a) for a in n.args], "kw": {k.arg: ex(k.value) for k in n.keywords if k.arg}}
		if isinstance(n, ast.Name):
			return {"name": n.id}
		if isinstance(n, ast.Attribute):
			return {"attr": [ex(n.value), n.attr]}
		if isinstance(n, ast.Constant):
			return {"const": n.value if isinstance(n.value, (int, float, str, bool)) or n.value is None else str(n.value)}
		if isinstance(n, ast.BinOp):
			return {"op": type(n.op).__name__, "l": ex(n.left), "r": ex(n.right)}
		if isinstance(n, ast.UnaryOp):
			if isinstance(n.op, ast.Not):
				return {"not": ex(n.operand)}
			if isinstance(n.op, ast.USub):
				return {"neg": ex(n.operand)}
			return ex(n.operand)
		if isinstance(n, ast.Compare):
			return {"cmp": [type(o).__name__ for o in n.ops], "l": ex(n.left), "r": [ex(c) for c in n.comparators]}
		if isinstance(n, ast.BoolOp):
			return {("and" if isinstance(n.op, ast.And) else "or"): [ex(v) for v in n.values]}
		if isinstance(n, (ast.List, ast.Tuple)):
			return {"list": [ex(e) for e in n.elts]}
		if isinstance(n, ast.Subscript):
			return {"index": [ex(n.value), ex(n.slice)]}
		if isinstance(n, ast.JoinedStr):
			return {"const": ast.unparse(n)}
		return {"src": ast.unparse(n)}

	def st(n):
		d = {"line": getattr(n, "lineno", 0), "src": ast.unparse(n).split("\n")[0]}
		if isinstance(n, ast.Assign):
			d["kind"] = "assign"
			d["target"] = ex(n.targets[0])
			d["value"] = ex(n.value)
		elif isinstance(n, ast.AugAssign):
			d["kind"] = "assign"
			d["target"] = ex(n.target)
			d["value"] = {"op": type(n.op).__name__, "l": ex(n.target), "r": ex(n.value)}
		elif isinstance(n, ast.AnnAssign):
			d["kind"] = "assign"
			d["target"] = ex(n.target)
			d["value"] = ex(n.value)
		elif isinstance(n, ast.Expr):
			d["kind"] = "expr"
			d["value"] = ex(n.value)
		elif isinstance(n, ast.Return):
			d["kind"] = "return"
			d["value"] = ex(n.value)
		elif isinstance(n, ast.If):
			d["kind"] = "if"
			d["test"] = ex(n.test)
			d["body"] = [st(b) for b in n.body]
			d["else"] = [st(b) for b in n.orelse]
		elif isinstance(n, ast.For):
			d["kind"] = "for"
			d["target"] = ex(n.target)
			d["iter"] = ex(n.iter)
			d["body"] = [st(b) for b in n.body]
		elif isinstance(n, ast.Pass):
			d["kind"] = "pass"
		elif isinstance(n, ast.Assert):
			d["kind"] = "assert"
			d["test"] = ex(n.test)
		elif isinstance(n, (ast.FunctionDef,)):
			d["kind"] = "def"
			d["name"] = n.name
			d["params"] = [a.arg for a in n.args.args]
			d["body"] = [st(b) for b in n.body]
		else:
			d["kind"] = "other"
		return d

	aLines = aCode.split("\n")
	aErr = None
	for aCut in range(len(aLines), 0, -1):
		try:
			aTree = ast.parse("\n".join(aLines[:aCut]))
			return [st(n) for n in aTree.body], aErr
		except SyntaxError as e:
			if aErr is None:
				aErr = "line " + str(e.lineno) + ": " + str(e.msg)
	return [], aErr


def llamaMain(aArgs, aGguf):
	import socket
	import subprocess
	import time
	import tempfile
	import urllib.request
	import urllib.error
	import itertools
	import string
	import threading
	import signal

	out("STATUS Starting")
	# The server: given by 3Denlive (--llama-server: the release of llama.cpp it installed for this machine, Assistant.java),
	# else TDE_LLAMA_SERVER, else <Models>/llama.cpp/bin (a build of its own), else the PATH
	aExe = "llama-server.exe" if sys.platform.startswith("win") else "llama-server"
	aServer = aArgs.llama_server or os.environ.get("TDE_LLAMA_SERVER")
	if not aServer:
		aModels = os.path.dirname(os.path.dirname(os.path.abspath(aGguf)))
		aCand = os.path.join(aModels, "llama.cpp", "bin", aExe)
		if os.path.exists(aCand):
			aServer = aCand
		else:
			import shutil
			aServer = shutil.which(aExe)
	if not aServer or not os.path.exists(aServer):
		raise RuntimeError("llama-server not found (" + str(aServer) + ")")
	aSock = socket.socket()
	aSock.bind(("127.0.0.1", 0))
	aPort = aSock.getsockname()[1]
	aSock.close()
	aEnv = dict(os.environ)
	aGpus = [g for g in (aArgs.gpus or "").split(",") if g.strip() != ""]
	aCpu = aArgs.device == "cpu"
	if aCpu:
		aEnv["CUDA_VISIBLE_DEVICES"] = ""
	elif aGpus:
		aEnv["CUDA_DEVICE_ORDER"] = "PCI_BUS_ID"
		aEnv["CUDA_VISIBLE_DEVICES"] = ",".join(aGpus)
	# The context (--context of 3Denlive: LlamaCpp.CONTEXT, else TDE_LLAMA_CTX, else 16384), its cache of keys / values in
	# 8 bits (TDE_LLAMA_KV: another type; measured on the 447 decisions of the real benches, Qwen3-VL-4B Q8_0: the same
	# answers as 16 bits, 443 against 441 of bf16, mean probability difference 0.009, 2 GB less at 32768 tokens)
	aCtx = str(aArgs.context or os.environ.get("TDE_LLAMA_CTX") or 16384)
	aKv = os.environ.get("TDE_LLAMA_KV", "q8_0")
	# The prompt cache of the server in the RAM of the machine (states of the prompts set aside, read again when a
	# prompt comes back): 8192 MiB by default, filled over a session (measured on the 2B: +175 MiB a prompt of 3000
	# tokens, 916 -> 2172 MiB after 8 prompts), the server living as long as the application; TDE_LLAMA_CACHE_RAM:
	# another size in MiB (0 = none, -1 = no limit)
	aCacheRam = os.environ.get("TDE_LLAMA_CACHE_RAM") or "1024"
	aCmd = [aServer, "-m", aGguf, "--host", "127.0.0.1", "--port", str(aPort), "-c", aCtx, "-np", "1",
		"-ngl", "0" if aCpu else "999", "-fa", "on", "-b", "2048", "-ub", "1024", "--jinja", "--no-webui",
		"-ctk", aKv, "-ctv", aKv, "--cache-ram", aCacheRam]
	if aCpu:
		# No GPU at all: a build with a GPU backend would still use it for the large batches of the prompts
		aCmd += ["-dev", "none"]
	elif len(aGpus) > 1 and aArgs.gpu_mem:
		# Spread over several GPUs: their layers in proportion of the part of each (MiB, chosen by 3Denlive)
		aCmd += ["-ts", aArgs.gpu_mem]
	# The vision projector of the model (a "mmproj" GGUF file next to it, loaded only for images): the screenshots read
	aMmproj = os.path.join(os.path.dirname(os.path.abspath(aGguf)), aArgs.mmproj) if aArgs.mmproj else mmprojOf(aGguf)
	# The media marker of the prompts (/completion): the server draws a random one at its start unless it is given
	MEDIA_MARK = "<__media__>"
	if aMmproj:
		aCmd += ["--mmproj", aMmproj]
		aEnv["LLAMA_MEDIA_MARKER"] = MEDIA_MARK
		aCap = imageTokensCap(aMmproj)
		if aCap:
			aCmd += ["--image-max-tokens", str(aCap)]
	# The LoRA adapter of the decisions (--lora: a GGUF LoRA adapter of llama.cpp, or a folder holding its adapter.gguf,
	# tools/assistant_bench/lora/lora_to_gguf.py): loaded without being applied, then given to each request: --lora-mode
	# decide = every decision with it, the generations without it, as the transformers path (the server reads a prompt
	# again when the adapter of its cache differs); arbitrate is not done here (decide)
	aLoraFile = None
	if aArgs.lora:
		aLoraFile = aArgs.lora if aArgs.lora.endswith(".gguf") else os.path.join(aArgs.lora, "adapter.gguf")
		if not os.path.isfile(aLoraFile):
			raise RuntimeError("llama.cpp: no GGUF LoRA adapter " + aLoraFile)
		aCmd += ["--lora", aLoraFile, "--lora-init-without-apply"]
		print("Assistant LoRA adapter: " + aLoraFile + " (llama.cpp, mode decide" + (", arbitrate not done here" if aArgs.lora_mode == "arbitrate" else "")
			+ ")", file=sys.stderr, flush=True)
	aCmd += (os.environ.get("TDE_LLAMA_ARGS") or "").split()
	aLogPath = os.environ.get("TDE_LLAMA_LOG") or os.path.join(tempfile.gettempdir(), "llama-server-" + str(aPort) + ".log")
	aLog = open(aLogPath, "w")

	def dieWithParent():
		# Killed with the script (the application kills the script, which would leave the server holding the GPU)
		try:
			import ctypes
			ctypes.CDLL("libc.so.6").prctl(1, signal.SIGTERM)
		except Exception:
			pass

	print("Assistant llama.cpp: " + " ".join(aCmd) + " (log " + aLogPath + ")", file=sys.stderr, flush=True)
	out("STATUS LoadingAssistant")
	aProc = subprocess.Popen(aCmd, env=aEnv, stdout=aLog, stderr=subprocess.STDOUT, stdin=subprocess.DEVNULL,
		preexec_fn=dieWithParent if sys.platform.startswith("linux") else None,
		creationflags=getattr(subprocess, "CREATE_NO_WINDOW", 0))
	import atexit
	atexit.register(lambda: aProc.poll() is None and aProc.terminate())
	aUrl = "http://127.0.0.1:" + str(aPort)
	# The device as the other scripts say it (cuda, mps, cpu): the GPU of llama.cpp is CUDA, Metal or Vulkan
	out("DEVICE " + ("cpu" if aCpu else ("mps" if sys.platform == "darwin" else "cuda")))

	# The longest wait for one answer of the server (a socket read: between two tokens of a streamed generation): a
	# request never answered fails, with the end of the log of the server, instead of holding the application
	LLAMA_TIMEOUT = float(os.environ.get("TDE_LLAMA_TIMEOUT") or 300)

	def serverLogTail():
		try:
			aLog.flush()
			with open(aLogPath, "r", errors="replace") as f:
				return "".join(f.readlines()[-40:])
		except Exception as e:
			return str(e)

	def timedOut(aPath, e):
		print("Assistant llama.cpp: no answer of " + aPath + " in " + str(LLAMA_TIMEOUT) + " s (" + str(e)
			+ "), alive " + str(aProc.poll() is None) + ", end of the log of the server:\n" + serverLogTail(), file=sys.stderr, flush=True)
		return RuntimeError("llama-server " + aPath + ": no answer in " + str(LLAMA_TIMEOUT) + " s")

	def call(aPath, aBody=None, aTimeout=None):
		aReq = urllib.request.Request(aUrl + aPath, data=None if aBody is None else json.dumps(aBody).encode("utf-8"),
			headers={"Content-Type": "application/json"})
		try:
			with urllib.request.urlopen(aReq, timeout=aTimeout or LLAMA_TIMEOUT) as aR:
				return json.loads(aR.read().decode("utf-8"))
		except urllib.error.HTTPError as e:
			raise RuntimeError("llama-server " + aPath + " " + str(e.code) + ": " + e.read().decode("utf-8", "replace")[:500])
		except (TimeoutError, socket.timeout) as e:
			if aTimeout is not None and aTimeout < LLAMA_TIMEOUT:
				raise
			raise timedOut(aPath, e)

	t0 = time.time()
	while True:
		if aProc.poll() is not None:
			raise RuntimeError("llama-server ended (" + str(aProc.returncode) + "), see " + aLogPath)
		try:
			if call("/health", aTimeout=5).get("status") == "ok":
				break
		except Exception:
			pass
		if time.time() - t0 > 900:
			raise RuntimeError("llama-server not ready after 900 s, see " + aLogPath)
		time.sleep(0.5)
	print("Assistant model: " + os.path.basename(aGguf) + " (llama.cpp, loaded in " + ("%.1f" % (time.time() - t0)) + " s)", file=sys.stderr, flush=True)

	aPeak = {"v": 0, "t": 0.0}

	def peak(aForce=False):
		"""GPU memory used by the server (nvidia-smi), the highest seen; at most every 10 s"""
		if aCpu or sys.platform == "darwin" or (not aForce and time.time() - aPeak["t"] < 10):
			return
		aPeak["t"] = time.time()
		try:
			aO = subprocess.run(["nvidia-smi", "--query-compute-apps=pid,used_memory", "--format=csv,noheader,nounits"],
				capture_output=True, text=True, timeout=10).stdout
			aUsed = sum(int(l.split(",")[1]) for l in aO.strip().split("\n") if l.strip() and int(l.split(",")[0]) == aProc.pid)
			aPeak["v"] = max(aPeak["v"], aUsed * 1024 * 1024)
			out("PEAK assistant " + str(aPeak["v"]))
		except Exception:
			pass

	def toks(aText):
		return call("/tokenize", {"content": aText, "add_special": False, "parse_special": True})["tokens"]

	aImgCache = {}

	def imageData(aPath, aSide):
		"""An image (a capture of the window) reduced as for the other models (its longest side aSide), as base64 PNG"""
		import base64
		import io
		from PIL import Image
		aKey = (aPath, os.path.getmtime(aPath), os.path.getsize(aPath), aSide)
		if aKey not in aImgCache:
			aI = Image.open(aPath).convert("RGB")
			aI.thumbnail((aSide, aSide))
			aB = io.BytesIO()
			aI.save(aB, format="PNG")
			if len(aImgCache) > 16:
				aImgCache.clear()
			aImgCache[aKey] = base64.b64encode(aB.getvalue()).decode("ascii")
		return aImgCache[aKey]

	def images(aPaths):
		"""The images of a request as base64 (none when the model has no vision projector)"""
		if not aMmproj or not aPaths:
			return []
		aSide = IMAGE_SIDE if len(aPaths) == 1 else max(640, IMAGE_SIDE * 2 // (len(aPaths) + 1))
		return [imageData(p, aSide) for p in aPaths]

	def prepare(aMessages, aImgs=None):
		"""The prompt of a conversation by the template of the model; the images (base64) with the last user message: the
		server puts its media marker where they go, the prompt is then sent with them (multimodal_data)"""
		aMs = []
		for i, m in enumerate(aMessages):
			if aImgs and i == len(aMessages) - 1 and m["role"] == "user":
				aMs.append({"role": m["role"], "content": [{"type": "image_url", "image_url": {"url": "data:image/png;base64," + b}} for b in aImgs]
					+ [{"type": "text", "text": m["text"]}]})
			else:
				aMs.append({"role": m["role"], "content": m["text"]})
		aText = call("/apply-template", {"messages": aMs, "add_generation_prompt": True,
			"chat_template_kwargs": {"enable_thinking": False}})["prompt"]
		if aImgs:
			# The template puts a marker drawn for this request (so that a text cannot hold it); the prompt read by
			# /completion holds the marker of the server
			aText = re.sub(r"<__media_[A-Za-z0-9]+__>", MEDIA_MARK, aText)
		return aText

	def promptOf(aText, aImgs):
		"""What /completion reads: the tokens of a text prompt, or the text with its media markers and the images"""
		if aImgs:
			return {"prompt_string": aText, "multimodal_data": aImgs}
		return toks(aText)

	aSample = prepare([{"role": "user", "text": "Hi"}])
	print("Assistant template: " + json.dumps(aSample), file=sys.stderr, flush=True)
	if aMmproj:
		aProps = call("/props")
		print("Assistant images: " + os.path.basename(aMmproj) + ", media marker " + json.dumps(aProps.get("media_marker")), file=sys.stderr, flush=True)
		if aProps.get("media_marker") != MEDIA_MARK:
			raise RuntimeError("llama-server: media marker " + str(aProps.get("media_marker")) + " (LLAMA_MEDIA_MARKER not read)")

	CUE = "Answer: "
	DECIDE_T = {"choice": 1.0, "score": 1.0, "noul": 1.3}
	DECIDE_CUE = os.environ.get("TDE_DECIDE_CUE", "natural")
	aCueToks = toks(CUE)
	aCandCache = {}

	def candToken(aCand):
		"""The token of an allowed answer after the cue, the tokens it takes, and the tokens of the cue before it"""
		if aCand not in aCandCache:
			aIds = toks(CUE + aCand)
			n = 0
			while n < min(len(aCueToks), len(aIds)) and aCueToks[n] == aIds[n]:
				n += 1
			aCandCache[aCand] = ((aIds[n] if n < len(aIds) else aIds[-1]), len(aIds) - n, n)
		return aCandCache[aCand]

	def cueFor(aCands):
		"""The cue before the answers as the tokenizer reads it (see cueFor() of the transformers path)"""
		if DECIDE_CUE == "space":
			return CUE
		n = min(candToken(c)[2] for c in aCands)
		return call("/detokenize", {"tokens": aCueToks[:n]})["content"]

	aIdents = []
	for aC in itertools.chain(string.ascii_uppercase, ("".join(p) for p in itertools.product(string.ascii_uppercase, repeat=2))):
		if candToken(aC)[1] == 1:
			aIdents.append(aC)
		if len(aIdents) >= 255:
			break

	def decidePrompt(aD):
		"""The tokens of a decision (Jevify format, as the transformers path), the tokens of its allowed answers, their
		keys and the temperature of the readout"""
		aType = aD.get("type", "choice")
		aOpts = aD.get("options")
		aLines = ["Question: " + aD.get("question", "")]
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
		aImgs = images([aD["image"]] if aD.get("image") else [])
		aText = prepare([{"role": "user", "text": aUser}], aImgs)
		return promptOf(aText + cueFor(aCands), aImgs), [candToken(c)[0] for c in aCands], aKeys, DECIDE_T.get(aType, 1.0)

	def withLora(aBody, aDecision):
		"""A request with the adapter of the decisions for a decision, without it for a generation"""
		if aLoraFile:
			aBody["lora"] = [{"id": 0, "scale": 1.0 if aDecision else 0.0}]
		return aBody

	def readDecision(aIds, aCands, aKeys, aT):
		r = call("/completion", withLora({"prompt": aIds, "n_predict": 1, "n_probs": LLAMA_NPROBS, "temperature": 0,
			"cache_prompt": True}, True))
		aTop = r["completion_probabilities"][0]["top_logprobs"]
		aLp = {t["id"]: t["logprob"] for t in aTop}
		# An allowed answer outside the most probable tokens: below the last of them
		aFloor = min(aLp.values()) - 2.0 if aLp else -30.0
		aS = [aLp.get(c, aFloor) / aT for c in aCands]
		m = max(aS)
		aE = [pow(2.718281828459045, s - m) for s in aS]
		z = sum(aE)
		aTm = r.get("timings") or {}
		return dict(zip(aKeys, [e / z for e in aE])), int(aTm.get("prompt_n", plen(aIds)))

	def isLoop(aT, aTimes=4):
		for k in range(4, 61):
			if len(aT) < k * aTimes:
				break
			aB = aT[-k:]
			if all(aT[-k * (i + 1):len(aT) - k * i] == aB for i in range(1, aTimes)):
				return True
		return False

	class Stopped2(Exception):
		pass

	def runGeneration(aIds, aIt, aStopPath):
		"""A generation streamed from llama-server; returns (text, tokens generated, prompt tokens read, looped)"""
		aMax = int(aIt.get("max_tokens") or aArgs.max_tokens)
		aTemp = float(aIt.get("temperature") or 0)
		aBody = {"prompt": aIds, "n_predict": aMax, "stream": True, "cache_prompt": True, "return_tokens": True,
			"temperature": aTemp, "top_p": float(aIt.get("top_p") or 1), "top_k": 0, "min_p": 0,
			"seed": int(aIt.get("seed") or 0), "repeat_penalty": 1.0}
		withLora(aBody, False)
		aStops = list(aIt.get("stop") or [])
		aExec = bool(aIt.get("exec"))
		if aExec:
			aBody["grammar"] = execGbnf(aIt["exec"], aIt.get("exec_heads") or ["STEP", "DONE", "FAIL", "ASK", "ANSWER"])
			aStops.append("\n")
		elif aIt.get("steps"):
			aBody["grammar"] = stepsGbnf(aIt["steps"])
		if aIt.get("code"):
			print("Assistant llama.cpp: the code grammar is not applied", file=sys.stderr, flush=True)
		if aStops:
			aBody["stop"] = aStops
		aStopRe = re.compile(aIt["stop_re"]) if aIt.get("stop_re") else None
		aReq = urllib.request.Request(aUrl + "/completion", data=json.dumps(aBody).encode("utf-8"),
			headers={"Content-Type": "application/json"})
		aText = ""
		aOut = []
		aRead = plen(aIds)
		aLooped = False
		n = 0
		try:
			aR = urllib.request.urlopen(aReq, timeout=LLAMA_TIMEOUT)
		except (TimeoutError, socket.timeout) as e:
			raise timedOut("/completion", e)
		try:
			for aLine in aR:
				aLine = aLine.decode("utf-8").strip()
				if not aLine.startswith("data: "):
					continue
				aO = json.loads(aLine[6:])
				aText += aO.get("content", "")
				aOut += aO.get("tokens") or []
				if aO.get("stop"):
					aTm = aO.get("timings") or {}
					aRead = int(aTm.get("prompt_n", aRead))
					break
				n += 1
				if aStopPath and n % 4 == 0 and os.path.exists(aStopPath):
					raise Stopped2()
				if aStopRe and aStopRe.search(aText):
					break
				if n % 8 == 0 and isLoop(aOut):
					aLooped = True
					break
				if n % 10 == 0:
					out("STEP " + str(min(len(aOut), aMax)) + " " + str(aMax))
		except (TimeoutError, socket.timeout) as e:
			raise timedOut("/completion (stream)", e)
		finally:
			# Closed: llama-server ends the task at once
			aR.close()
		return aText, len(aOut), aRead, aLooped

	def finish(aR, aIt):
		for aSt in aIt.get("stop") or []:
			if aSt in aR:
				aR = aR[:aR.index(aSt)]
		if aIt.get("stop_re"):
			aMt = re.search(aIt["stop_re"], aR)
			if aMt:
				aR = aR[:aMt.start()]
		aR = re.sub(r"<think>.*?</think>", "", aR, flags=re.S)
		if aIt.get("exec"):
			aR = aR.strip().split("\n")[0].strip()
		return aR

	def genPrompt(aIt):
		aMs = [{"role": "system", "text": aIt.get("system", "")}] if aIt.get("system") is not None else []
		aMs += [{"role": m.get("role", "user"), "text": m.get("text", "")} for m in aIt.get("messages", [])]
		aPaths = list(aIt.get("images") or [])
		if aIt.get("image"):
			aPaths = [aIt["image"]] + aPaths
		aImgs = images(aPaths)
		return promptOf(prepare(aMs, aImgs) + aIt.get("prefill", ""), aImgs)

	def plen(aP):
		"""Length of a prompt: its tokens, or the characters of a prompt with images"""
		return len(aP["prompt_string"]) if isinstance(aP, dict) else len(aP)

	def lcp(aA, aB):
		if isinstance(aA, dict) or isinstance(aB, dict):
			if not (isinstance(aA, dict) and isinstance(aB, dict)) or aA["multimodal_data"] != aB["multimodal_data"]:
				return 0
			aA, aB = aA["prompt_string"], aB["prompt_string"]
		n = 0
		m = min(len(aA), len(aB))
		while n < m and aA[n] == aB[n]:
			n += 1
		return n

	def startOf(aP, aL):
		"""The first aL of a prompt (tokens), or of a prompt with images its text cut where the tokens of the start are
		those of every prompt holding it: after a newline followed by a character that is not a space (a word starts
		there in any tokenizer), the markers of the images inside; None when there is no such place"""
		if not isinstance(aP, dict):
			return aP[:aL]
		aS = aP["prompt_string"]
		aMark = aS.rfind("\n", 0, aL)
		while aMark >= 0 and (aMark + 1 >= aL or aS[aMark + 1].isspace()):
			aMark = aS.rfind("\n", 0, aMark)
		if aMark < 0 or aS.count(MEDIA_MARK, 0, aMark + 1) < len(aP["multimodal_data"]):
			return None
		return {"prompt_string": aS[:aMark + 1], "multimodal_data": aP["multimodal_data"]}

	def warm(aIds, aDecision):
		"""The shared start read alone (with the adapter of the prompts that follow): the next prompts that start with
		it read only their rest"""
		call("/completion", withLora({"prompt": aIds, "n_predict": 0, "cache_prompt": True}, aDecision))

	def request(aReq):
		aStopPath = aReq.get("stop_file")
		t0 = time.time()
		if aReq.get("batch") is not None:
			aItems = aReq["batch"]
			aRes = [None] * len(aItems)
			aPrompts = {}
			aGroups = {}
			for i, aIt in enumerate(aItems):
				if aIt.get("decide"):
					aPrompts[i] = decidePrompt(aIt["decide"])
					aGroups.setdefault("d", []).append(i)
				else:
					aPrompts[i] = (genPrompt(aIt),)
					aGroups.setdefault("g", []).append(i)
			aTokens = 0
			aReadAll = 0
			for aKind, aIdx in aGroups.items():
				aL = 0
				aWarm = False
				if len(aIdx) > 1:
					aL = min(plen(aPrompts[i][0]) for i in aIdx)
					for i in aIdx[1:]:
						aL = min(aL, lcp(aPrompts[aIdx[0]][0], aPrompts[i][0]))
					if aL >= 64 and aL < min(plen(aPrompts[i][0]) for i in aIdx):
						aStart = startOf(aPrompts[aIdx[0]][0], aL)
						if aStart is not None:
							warm(aStart, aKind == "d")
							aWarm = True
				aReads = []
				for i in aIdx:
					if aStopPath and os.path.exists(aStopPath):
						raise Stopped2()
					aTokens += plen(aPrompts[i][0])
					if aKind == "d":
						aRes[i], aRead = readDecision(*aPrompts[i])
					else:
						aText, _, aRead, _ = runGeneration(aPrompts[i][0], aItems[i], aStopPath)
						aR = finish(aText, aItems[i])
						if aItems[i].get("parse") == "python":
							aTrace, aErr = pyTrace(reindented(aItems[i].get("prefill", ""), aR))
							aRes[i] = {"text": aR, "trace": aTrace, "error": aErr}
						else:
							aRes[i] = aR.strip()
					aReadAll += aRead
					aReads.append(aRead)
				if os.environ.get("TDE_LLAMA_TRACE"):
					print("Assistant llama.cpp batch " + aKind + ": lengths " + str([plen(aPrompts[i][0]) for i in aIdx]) + ", shared "
						+ str(aL) + (" (read first)" if aWarm else "") + ", read " + str(aReads), file=sys.stderr, flush=True)
			out("TIMING batch items=" + str(len(aItems)) + " groups=" + str(len(aGroups)) + " tokens=" + str(aTokens)
				+ " cached=" + str(aTokens - aReadAll) + " time=" + ("%.2f" % (time.time() - t0)) + "s")
			peak()
			return json.dumps(aRes)
		if aReq.get("decide"):
			aD = aReq["decide"]
			aIds, aCands, aKeys, aT = decidePrompt(aD)
			aP, aRead = readDecision(aIds, aCands, aKeys, aT)
			out("TIMING decide " + aD.get("type", "choice") + " prompt=" + str(plen(aIds)) + " read=" + str(aRead)
				+ " options=" + str(len(aKeys)) + " time=" + ("%.2f" % (time.time() - t0)) + "s")
			peak()
			return json.dumps(aP)
		aIt = dict(aReq)
		aIt["messages"] = [{"role": "system", "text": aReq.get("system", "")}] + list(aReq.get("messages", []))
		aIt.pop("system", None)
		aIds = genPrompt(aIt)
		print("Assistant request: " + (str(len(aIds)) + " tokens" if not isinstance(aIds, dict) else str(plen(aIds)) + " characters, "
			+ str(len(aIds["multimodal_data"])) + " image(s)"), file=sys.stderr, flush=True)
		aText, aN, aRead, aLooped = runGeneration(aIds, aIt, aStopPath)
		aR = finish(aText, aIt).strip()
		out("TIMING kv=on prompt=" + str(plen(aIds)) + " read=" + str(aRead) + " output=" + str(aN)
			+ " time=" + ("%.1f" % (time.time() - t0)) + "s" + (" looped" if aLooped else ""))
		peak(True)
		print("Assistant answer: " + aR.replace("\n", " ")[:2000], file=sys.stderr, flush=True)
		return aR

	peak(True)
	out("STATUS AssistantReady")
	for aLine in sys.stdin:
		aLine = aLine.strip()
		if not aLine:
			continue
		try:
			out("RESULT " + json.dumps(request(json.loads(aLine))))
		except Stopped2:
			out("FAIL STOPPED")
		except Exception as e:
			traceback.print_exc()
			if aProc.poll() is not None:
				out("ERROR llama-server ended, see " + aLogPath)
				return 1
			out("FAIL " + (type(e).__name__ + ": " + str(e)).replace("\n", " "))
		out("STATUS AssistantReady")
	aProc.terminate()
	return 0


def apiOf(aDir):
	"""The description of a model served by an API (an api.json in its folder), None: a local model"""
	aP = os.path.join(aDir, "api.json")
	return aP if os.path.isfile(aP) else None


def apiMain(aArgs, aCfgPath):
	"""A model of an API of chat completions of the OpenAI kind (Mistral...): the same requests, the model elsewhere.
	api.json = {"model": name, "socket": path of a Unix socket (a relay outside the sandbox of the benches, which holds
	the key and reaches the API: tools/assistant_bench/real/api_proxy.py) or "url" + "key_env" (the API itself, its key
	in that variable), "samples": draws a call (at most 10 for Mistral), "decide_calls": calls a decision, "parallel":
	requests at once}. Such an API gives no probability of the answers (Mistral: "Logprobs are not enabled for this
	model"): a decision draws its answer samples x decide_calls times at the temperature of the readout of the local
	models (DECIDE_T), its probabilities = the parts of the draws among the allowed answers (the same law as the
	logits renormalized over them, with the noise of the draws). No grammar: an executor line is checked (its head
	among those allowed, the tool among those of the cards), a single head allowed is given as the start of the answer
	(the "prefix" of Mistral), a wrong line drawn again. Nothing is read in a cache here (every call sends its prompt)."""
	import time
	import socket
	import base64
	import io
	import zlib
	import http.client
	import urllib.parse
	import concurrent.futures

	aCfg = json.load(open(aCfgPath, encoding="utf-8"))
	aModel = aCfg["model"]
	aSockPath = os.environ.get("TDE_API_SOCKET") or aCfg.get("socket")
	aUrl = urllib.parse.urlparse(aCfg.get("url") or "http://relay/v1/chat/completions")
	aKey = os.environ.get(aCfg.get("key_env") or "", "") if not aSockPath else ""
	SAMPLES = int(aCfg.get("samples", 10))
	CALLS = int(aCfg.get("decide_calls", 1))
	PARALLEL = int(aCfg.get("parallel", 6))
	TIMEOUT = float(aCfg.get("timeout", 180))
	out("STATUS Starting")

	class UnixConn(http.client.HTTPConnection):
		def connect(self):
			self.sock = socket.socket(socket.AF_UNIX, socket.SOCK_STREAM)
			self.sock.settimeout(TIMEOUT)
			self.sock.connect(aSockPath)

	aUsage = {"prompt": 0, "output": 0, "calls": 0}

	def post(aBody):
		"""One call of chat completions; errors of the network or of the API tried again (the relay already waits for
		the limits of rate)"""
		aBody = dict(aBody)
		aBody["model"] = aModel
		aData = json.dumps(aBody).encode("utf-8")
		aErr = None
		for aTry in range(4):
			try:
				if aSockPath:
					aC = UnixConn("relay", timeout=TIMEOUT)
				elif aUrl.scheme == "https":
					aC = http.client.HTTPSConnection(aUrl.netloc, timeout=TIMEOUT)
				else:
					aC = http.client.HTTPConnection(aUrl.netloc, timeout=TIMEOUT)
				aH = {"Content-Type": "application/json", "Accept": "application/json"}
				if aKey:
					aH["Authorization"] = "Bearer " + aKey
				aC.request("POST", aUrl.path, body=aData, headers=aH)
				aR = aC.getresponse()
				aText = aR.read().decode("utf-8", "replace")
				aC.close()
				if aR.status == 200:
					aJ = json.loads(aText)
					aU = aJ.get("usage") or {}
					aUsage["prompt"] += int(aU.get("prompt_tokens") or 0)
					aUsage["output"] += int(aU.get("completion_tokens") or 0)
					aUsage["calls"] += 1
					return aJ
				aErr = RuntimeError("API " + str(aR.status) + ": " + aText[:400])
				if aR.status in (400, 401, 403, 404, 422):
					raise aErr
			except (OSError, http.client.HTTPException) as e:
				aErr = e
			time.sleep(2 * (aTry + 1))
		raise aErr

	aImgCache = {}

	def imageUrl(aPath, aSide):
		"""An image (a capture of the window) reduced as for the other models (its longest side aSide), as a PNG data URL"""
		from PIL import Image
		aK = (aPath, os.path.getmtime(aPath), os.path.getsize(aPath), aSide)
		if aK not in aImgCache:
			aI = Image.open(aPath).convert("RGB")
			aI.thumbnail((aSide, aSide))
			aB = io.BytesIO()
			aI.save(aB, format="PNG")
			if len(aImgCache) > 16:
				aImgCache.clear()
			aImgCache[aK] = "data:image/png;base64," + base64.b64encode(aB.getvalue()).decode("ascii")
		return aImgCache[aK]

	def content(aText, aPaths):
		if not aPaths:
			return aText
		aSide = IMAGE_SIDE if len(aPaths) == 1 else max(640, IMAGE_SIDE * 2 // (len(aPaths) + 1))
		return [{"type": "image_url", "image_url": imageUrl(p, aSide)} for p in aPaths] + [{"type": "text", "text": aText}]

	def stopped(aStopPath):
		return aStopPath and os.path.exists(aStopPath)

	# The items of a batch at once, and the calls of a decision at once (two pools: an item waits for its calls)
	aPool = concurrent.futures.ThreadPoolExecutor(max_workers=max(1, PARALLEL))
	aCallPool = concurrent.futures.ThreadPoolExecutor(max_workers=max(1, PARALLEL * CALLS))
	DECIDE_T = {"choice": 1.0, "score": 1.0, "noul": 1.3}
	CUE = "Answer:"
	import itertools
	import string
	aIdents = list(string.ascii_uppercase) + ["".join(p) for p in itertools.product(string.ascii_uppercase, repeat=2)]

	def decide(aD, aStopPath):
		"""A decision: the prompt of Jevify (as decidePrompt() of the other paths), the answers drawn; {key: part}"""
		aType = aD.get("type", "choice")
		aOpts = aD.get("options")
		aLines = ["Question: " + aD.get("question", "")]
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
		aMs = [{"role": "user", "content": content(aUser, [aD["image"]] if aD.get("image") else [])},
			{"role": "assistant", "content": CUE, "prefix": True}]
		aSeed = zlib.crc32(aUser.encode("utf-8"))
		aCount = {c: 0 for c in aCands}
		aLow = {c.lower(): c for c in aCands}
		if stopped(aStopPath):
			raise Stopped()
		aJs = list(aCallPool.map(lambda k: post({"messages": aMs, "max_tokens": 3, "temperature": DECIDE_T.get(aType, 1.0),
			"top_p": 1.0, "n": SAMPLES, "random_seed": (aSeed + k) % 2147483647}), range(CALLS)))
		for aJ in aJs:
			for aCh in aJ.get("choices") or []:
				aS = (aCh.get("message") or {}).get("content") or ""
				if aS.startswith(CUE):
					aS = aS[len(CUE):]
				aMt = re.match(r"\s*[*\"'(]*\s*([A-Za-z]{1,3}|\d+)\b", aS)
				if not aMt:
					continue
				aW = aMt.group(1)
				aC = aW if aW in aCount else (aLow.get(aW.lower()) if aType != "choice" else None)
				if aC is not None:
					aCount[aC] += 1
		aN = sum(aCount.values())
		if aN == 0:
			print("Assistant API: no allowed answer drawn, equal parts", file=sys.stderr, flush=True)
			return {k: 1.0 / len(aKeys) for k in aKeys}
		return {k: aCount[c] / aN for k, c in zip(aKeys, aCands)}

	def validExec(aLine, aTools, aHeads):
		aW = aLine.split(" ")
		if not aW or aW[0] not in aHeads:
			return False
		if aW[0] == "STEP":
			return len(aW) > 1 and aW[1] in aTools
		return True

	def generate(aIt, aStopPath):
		"""A generation; returns (text, tokens generated)"""
		if stopped(aStopPath):
			raise Stopped()
		aMs = []
		if aIt.get("system") is not None:
			aMs.append({"role": "system", "content": aIt.get("system", "")})
		aMsgs = list(aIt.get("messages", []))
		aPaths = list(aIt.get("images") or [])
		if aIt.get("image"):
			aPaths = [aIt["image"]] + aPaths
		for i, m in enumerate(aMsgs):
			aLast = i == len(aMsgs) - 1 and m.get("role", "user") == "user"
			aMs.append({"role": m.get("role", "user"), "content": content(m.get("text", ""), aPaths if aLast else [])})
		aExec = aIt.get("exec")
		aHeads = aIt.get("exec_heads") or ["STEP", "DONE", "FAIL", "ASK", "ANSWER"]
		aPrefill = aIt.get("prefill", "")
		aForced = ""
		if aExec and len(aHeads) == 1 and not aPrefill:
			aForced = aHeads[0] + ("" if aHeads[0] == "DONE" else " ")
		aPre = aPrefill + aForced
		if aPre:
			aMs.append({"role": "assistant", "content": aPre, "prefix": True})
		aStops = list(aIt.get("stop") or [])
		if aExec:
			aStops.append("\n")
		aBody = {"messages": aMs, "max_tokens": int(aIt.get("max_tokens") or aArgs.max_tokens),
			"temperature": float(aIt.get("temperature") or 0), "top_p": float(aIt.get("top_p") or 1),
			"random_seed": int(aIt.get("seed") or 0)}
		if aStops:
			aBody["stop"] = aStops[:4]

		def textOf(aCh):
			aS = (aCh.get("message") or {}).get("content") or ""
			if isinstance(aS, list):
				aS = "".join(p.get("text", "") for p in aS if isinstance(p, dict))
			if aPre and aS.startswith(aPre):
				aS = aS[len(aPre):]
			return aForced + aS

		aJ = post(aBody)
		aText = textOf(aJ["choices"][0])
		if aExec:
			aLine = aText.strip().split("\n")[0].strip()
			if aLine.startswith("DONE"):
				aLine = "DONE"
			if not validExec(aLine, aExec, aHeads):
				# Not a line the grammar of the other paths allows: drawn again, the first right one kept
				aB2 = dict(aBody)
				aB2.update({"temperature": 0.7, "n": 5, "random_seed": int(aIt.get("seed") or 0) + 1})
				for aCh in post(aB2).get("choices") or []:
					aL2 = textOf(aCh).strip().split("\n")[0].strip()
					if aL2.startswith("DONE"):
						aL2 = "DONE"
					if validExec(aL2, aExec, aHeads):
						print("Assistant API: line not allowed (" + aLine[:120] + "), drawn again: " + aL2[:120], file=sys.stderr, flush=True)
						aLine = aL2
						break
			aText = aLine
		for aSt in aIt.get("stop") or []:
			if aSt in aText:
				aText = aText[:aText.index(aSt)]
		if aIt.get("stop_re"):
			aMt = re.search(aIt["stop_re"], aText)
			if aMt:
				aText = aText[:aMt.start()]
		aText = re.sub(r"<think>.*?</think>", "", aText, flags=re.S)
		return aText, int((aJ.get("usage") or {}).get("completion_tokens") or 0)

	def item(aIt, aStopPath):
		if aIt.get("decide"):
			return decide(aIt["decide"], aStopPath)
		aText, _ = generate(aIt, aStopPath)
		if aIt.get("parse") == "python":
			return {"text": aText, "trace": [], "error": "not parsed (API backend)"}
		return aText.strip()


	def request(aReq):
		aStopPath = aReq.get("stop_file")
		t0 = time.time()
		aU0 = dict(aUsage)

		def used():
			return " prompt=" + str(aUsage["prompt"] - aU0["prompt"]) + " output=" + str(aUsage["output"] - aU0["output"]) \
				+ " calls=" + str(aUsage["calls"] - aU0["calls"]) + " time=" + ("%.2f" % (time.time() - t0)) + "s"

		if aReq.get("batch") is not None:
			aItems = aReq["batch"]
			aRes = list(aPool.map(lambda it: item(it, aStopPath), aItems))
			out("TIMING batch items=" + str(len(aItems)) + used())
			return json.dumps(aRes)
		if aReq.get("decide"):
			aP = decide(aReq["decide"], aStopPath)
			out("TIMING decide " + aReq["decide"].get("type", "choice") + " options=" + str(len(aP)) + used())
			return json.dumps(aP)
		aIt = dict(aReq)
		aText, aN = generate(aIt, aStopPath)
		aR = aText.strip()
		out("TIMING api" + used())
		print("Assistant answer: " + aR.replace("\n", " ")[:2000], file=sys.stderr, flush=True)
		return aR

	print("Assistant model: " + aModel + " (API" + (", relay " + aSockPath if aSockPath else ", " + aUrl.netloc) + ", " + str(SAMPLES)
		+ " x " + str(CALLS) + " draws a decision)", file=sys.stderr, flush=True)
	out("DEVICE cpu")
	out("STATUS AssistantReady")
	for aLine in sys.stdin:
		aLine = aLine.strip()
		if not aLine:
			continue
		try:
			out("RESULT " + json.dumps(request(json.loads(aLine))))
		except Stopped:
			out("FAIL STOPPED")
		except Exception as e:
			traceback.print_exc()
			out("FAIL " + (type(e).__name__ + ": " + str(e)).replace("\n", " "))
		out("STATUS AssistantReady")
	print("Assistant API: " + json.dumps(aUsage), file=sys.stderr, flush=True)
	return 0


def simulateQuant(aModel, aSkip):
	"""The 4-bit base where bitsandbytes cannot quantize (--simulate-quant): assistant_lora.simulateNf4()"""
	import time
	import assistant_lora
	t = time.time()
	n = assistant_lora.simulateNf4(aModel, aSkip)
	print("Assistant: NF4 of bitsandbytes simulated on " + str(n) + " layers in %.1f s (kept in bf16)" % (time.time() - t), file=sys.stderr, flush=True)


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
	# --quant 4 where bitsandbytes cannot quantize (no CUDA: Apple Silicon, the CPU; or not importable): the weights of the
	# layers it would quantize replaced by their NF4 round trip (assistant_lora.simulateNf4(): the same values as the
	# weights bitsandbytes gives back), kept in bf16: the base an adapter trained on the 4-bit model corrects (the 2B +
	# LoRA of 3Denlive), without the memory saved. Without it, --quant is ignored there (the model of full precision)
	aP.add_argument("--simulate-quant", action="store_true")
	# A LoRA adapter trained on the decisions (tools/assistant_bench/lora, assistant_lora.py next to this script): its
	# folder; --lora-mode decide = every decision with it (the generations without it), arbitrate = the model alone, the
	# adapter only for the decisions the model alone does not decide (assistant_lora.undecided(): the orders of a choice
	# disagree, or their mean is below --lora-arb-p; default: the "arb_p" of its adapter.json, chosen on its validation, else
	# 0.75)
	aP.add_argument("--lora", default=None)
	aP.add_argument("--lora-mode", default="decide", choices=["decide", "arbitrate"])
	aP.add_argument("--lora-arb-p", type=float, default=None)
	# llama.cpp (a GGUF model): the server installed by 3Denlive, the model file and its vision projector of the folder
	# (several quantizations may lie in one folder)
	aP.add_argument("--llama-server", default=None)
	aP.add_argument("--gguf", default=None)
	aP.add_argument("--mmproj", default=None)
	# llama.cpp: the tokens of the context reserved by llama-server
	aP.add_argument("--context", type=int, default=None)
	aArgs = aP.parse_args()
	# A model of an API (an api.json in its folder): apiMain()
	aApi = apiOf(aArgs.model_dir)
	if aApi:
		return apiMain(aArgs, aApi)
	# A GGUF model: served by llama.cpp (llamaMain())
	aGguf = os.path.join(aArgs.model_dir, aArgs.gguf) if aArgs.gguf else ggufOf(aArgs.model_dir)
	if aGguf:
		return llamaMain(aArgs, aGguf)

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
	from transformers import BatchEncoding
	try:
		from transformers import Qwen2VLImageProcessorPil as ImageProcessor
	except ImportError:
		from transformers import Qwen2VLImageProcessor as ImageProcessor
	from PIL import Image

	torch.manual_seed(0)
	out("STATUS LoadingAssistant")
	# A vision language model (Qwen3-VL: the screenshots), or a text model (a model made for code: the state of the
	# application as text, no image)
	with open(os.path.join(aArgs.model_dir, "config.json"), encoding="utf-8") as aF:
		aConfig = json.load(aF)
	# A model with its own code (its classes named by auto_map in its config.json, files of its folder): it runs only
	# with trust_remote_code (the folder was downloaded by 3Denlive, from a revision fixed by its commit). The tokenizer
	# too: it reads the config, and without it transformers asks on stdout and reads the answer on stdin (the requests)
	aRemote = {"trust_remote_code": True} if "auto_map" in aConfig else {}
	aTok = AutoTokenizer.from_pretrained(aArgs.model_dir, **aRemote)
	aTemplateFile = os.path.join(aArgs.model_dir, "chat_template.json")
	if os.path.exists(aTemplateFile):
		with open(aTemplateFile, encoding="utf-8") as aF:
			aTemplate = json.load(aF)["chat_template"]
	else:
		aTemplate = aTok.chat_template
	aVision = "vision_config" in aConfig
	# The image tokens of Qwen (<|image_pad|> expanded here to the tokens of the image, M-RoPE, the Qwen2-VL image
	# processor: Qwen3-VL, Qwen3.5): aIsVl. Another vision model reads its images through its own processor (aProc,
	# genericProcessor(): Gemma 4, SmolVLM2; Molmo3 when torchvision is importable): aGenVl. Else read as text only: no
	# screenshot
	aIsVl = aVision and bool(aTemplate) and "<|image_pad|>" in aTemplate
	aProc = None
	if aVision and not aIsVl:
		try:
			aProc = genericProcessor(aArgs.model_dir, aTok, aTemplate)
		except Exception as e:
			print("Assistant: no processor of the images (" + type(e).__name__ + ": " + str(e).split("\n")[0][:300] + ")", file=sys.stderr, flush=True)
		if aProc is None:
			print("Assistant: the images of this model are not read here: text only", file=sys.stderr, flush=True)
		else:
			print("Assistant: images read by " + type(aProc).__name__ + " (" + type(aProc.image_processor).__name__
				+ ((", " + str(aProc.image_processor.max_soft_tokens) + " tokens an image at most") if hasattr(aProc.image_processor, "max_soft_tokens") else "") + ")",
				file=sys.stderr, flush=True)
	aGenVl = aProc is not None
	# The model reads the images given (the screenshots)
	aSees = aIsVl or aGenVl
	# The token of the images in the prompts read by the processor, when it gives no mm_token_type_ids (genImageSpan())
	aGenImageId = aTok.convert_tokens_to_ids(aProc.image_token) if aGenVl else -1

	def genImageSpan(aIds, aExtra):
		"""First and last positions of the tokens of the images of a prompt read by the processor of another vision model:
		its mm_token_type_ids (Gemma 4, Molmo3: the image tokens and their markers; Molmo3 expands <|image|> into other
		tokens), else its image token; (length, -1) when none"""
		aMmT = aExtra.get("mm_token_type_ids") if aExtra else None
		if aMmT is not None and aMmT.shape[-1] == aIds.shape[0]:
			aMask = aMmT.view(-1) != 0
		else:
			aMask = aIds == aGenImageId
		aPos = aMask.nonzero()
		return (int(aPos[0][0]), int(aPos[-1][0])) if len(aPos) > 0 else (aIds.shape[0], -1)

	def perToken(aExtra, aFull, aC, aL):
		"""The tensors of the processor of a prompt of aFull tokens for its tokens aC..aL: those given per token (shape
		1 x aFull x ...: mm_token_type_ids, grounding_indices of Molmo3) cut, those of the images as they are"""
		return {k: (v[:, aC:aL] if v.dim() >= 2 and v.shape[0] == 1 and v.shape[1] == aFull and not k.startswith(("pixel", "image")) else v)
			for k, v in aExtra.items()}
	# Hybrid models (Qwen3.5: 3 layers of linear attention, Gated DeltaNet, for 1 of full attention): their cache holds
	# a recurrent state, the state after the last token only. It cannot be cut back to a shorter prefix (the prefix
	# cache of the requests) nor shared by the items of a packed row (a 4D mask does not stop a recurrence): the shared
	# start of a batch is read once, then each item goes on from a copy of that state
	aTextConfig = aConfig.get("text_config", aConfig)
	aHybrid = "linear_attention" in (aTextConfig.get("layer_types") or [])
	# A state space model (Mamba layers: Olala) is hybrid too
	aHybrid = aHybrid or any("mamba" in k or "ssm_state" in k for k in aTextConfig)
	# And a model with attention layers on a sliding window (Gemma 4: 512 tokens, with layers sharing the keys / values
	# of others): their cache keeps only the last tokens of the window, it cannot be cut back to a shorter prefix, and a
	# 4D mask given to the model would replace the window of those layers (the tokens of a packed row would see the whole
	# start)
	aHybrid = aHybrid or "sliding_attention" in (aTextConfig.get("layer_types") or [])
	aImageProc = None
	if aVision:
		aArch = (aConfig.get("architectures") or [""])[0]
		if aArch == "Qwen3VLForConditionalGeneration":
			aModelClass = Qwen3VLForConditionalGeneration
		else:
			# Qwen3.5 (Qwen3_5ForConditionalGeneration): the same image tokens, M-RoPE and processor as Qwen3-VL; Molmo3
			# (Molmo3ForConditionalGeneration): read as text only
			from transformers import AutoModelForImageTextToText as aModelClass
		if aIsVl:
			aImageProc = ImageProcessor.from_pretrained(aArgs.model_dir)
	else:
		from transformers import AutoModelForCausalLM as aModelClass
	aAnswerOpen = "<|channel_start|>final<|content|>" if aTemplate and "<|channel_start|>final<|content|>" in aTemplate else ""
	if aRemote:
		# importlib imported at the top of the file (a local import made it a local variable of the whole function: the
		# test of bitsandbytes below failed for every model in 4 bits on CUDA, "cannot access local variable 'importlib'")
		# Olala without flash-attn takes the flex attention of torch, compiled, whose decoding kernel fails with torch
		# 2.15 (InductorError: "Invalid FlexAttention decode kernel options"): its eager attention (7 layers of 36)
		if importlib.util.find_spec("flash_attn") is None and importlib.util.find_spec("flash_attn_interface") is None:
			os.environ.setdefault("OLALA_ATTN_IMPL", "eager")
	aQuant = {}
	# bitsandbytes quantizes here (CUDA, importable); else --simulate-quant gives the 4-bit base by its round trip
	aBnb = aCuda and aArgs.quant in (4, 8) and importlib.util.find_spec("bitsandbytes") is not None
	aSimulate = aArgs.quant == 4 and aArgs.simulate_quant and not aBnb
	if aCuda and aArgs.quant in (4, 8) and not aBnb and not aSimulate:
		print("Assistant: bitsandbytes not importable, the model of full precision", file=sys.stderr, flush=True)
	aSkip = None
	if aBnb or aSimulate:
		# The modules kept in bf16: everything but the language model of a vision model (the encoders of images and
		# sounds, their adapters, the heads of Molmo3: the parts of the model next to its language model, read from its
		# structure on the meta device) and the output layer. The patterns are matched from the start of the full name of
		# a module (transformers 5.26, should_convert_module()): "visual" alone did not match "model.visual.blocks.0...",
		# and the vision encoder of Qwen3-VL was quantized in 4 bits (104 tensors; kept in bf16: 0.6 GB more for the 4B)
		aSkip = ["lm_head"]
		if aVision:
			from transformers import AutoConfig
			aMetaConfig = AutoConfig.from_pretrained(aArgs.model_dir, **aRemote)
			with torch.device("meta"):
				# An auto class (from_config), or the class of the model (_from_config: Qwen3-VL)
				aMeta = aModelClass.from_config(aMetaConfig, **aRemote) if hasattr(aModelClass, "from_config") else aModelClass._from_config(aMetaConfig)
			aInner, aPre = (aMeta.model, "model.") if hasattr(aMeta, "model") else (aMeta, "")
			aSkip += [re.escape(aPre + n) for n, _ in aInner.named_children() if n not in ("language_model", "text_model")]
			del aMeta
			print("Assistant kept in bf16: " + ", ".join(aSkip), file=sys.stderr, flush=True)
		if aBnb:
			from transformers import BitsAndBytesConfig
			if aArgs.quant == 4:
				aQuant["quantization_config"] = BitsAndBytesConfig(load_in_4bit=True, bnb_4bit_quant_type="nf4",
					bnb_4bit_compute_dtype=torch.bfloat16, bnb_4bit_use_double_quant=True, llm_int8_skip_modules=aSkip)
			else:
				aQuant["quantization_config"] = BitsAndBytesConfig(load_in_8bit=True, llm_int8_skip_modules=aSkip)
			print("Assistant quantized in " + str(aArgs.quant) + " bits", file=sys.stderr, flush=True)
	# The attention of transformers: SDPA (it already holds a FlashAttention kernel for the prompts read without mask).
	# FlashAttention 2 of transformers only when asked (TDE_ATTN=flash_attention_2, its kernel taken from
	# <Models>/Kernels when it is there, flashKernel()): measured on the 447 decisions of the real benches (2.0.172, one
	# RTX 3060) the same answers and 3 to 10 % slower in 4 bits (4B 155 s against 151, 2B 107 against 97); the models of
	# the assistant are served by llama.cpp since (its own flash attention), transformers only reads the 2B with its
	# adapter. FlashAttention takes no 4D mask: the decisions of a batch are then read one after the other from the
	# shared start kept in the cache (DECIDE_PACK off). TDE_ATTN: sdpa, eager, flash_attention_2 (a failure stops the
	# loading)
	aAttnImpl = os.environ.get("TDE_ATTN") or None
	aAttnAuto = False
	aAttnWhy = "TDE_ATTN" if aAttnImpl else None
	if aAttnImpl == "flash_attention_2" and aCuda:
		aKernel, aKWhy = flashKernel(aArgs.model_dir, torch)
		if aKernel:
			aLocal = FLASH_KERNEL + "=" + aKernel
			os.environ["LOCAL_KERNELS"] = os.environ["LOCAL_KERNELS"] + ":" + aLocal if os.environ.get("LOCAL_KERNELS") else aLocal
		else:
			print("Assistant attention: no local kernel of FlashAttention 2 (" + str(aKWhy) + "), the one of the hub", file=sys.stderr, flush=True)

	def load(*aA, **aKw):
		# The code of a model may print on stdout when it is imported (Olala: the kernels it found): its lines go to
		# stderr, stdout is the protocol
		nonlocal aAttnImpl, aAttnWhy
		import contextlib
		with contextlib.redirect_stdout(sys.stderr):
			if aAttnImpl:
				try:
					return aModelClass.from_pretrained(*aA, attn_implementation=aAttnImpl, **aKw)
				except Exception as e:
					if not aAttnAuto:
						raise
					aAttnWhy = aAttnImpl + " not loaded: " + ((str(e).splitlines() or [""])[0])[:200]
					aAttnImpl = None
					if aCuda:
						torch.cuda.empty_cache()
			return aModelClass.from_pretrained(*aA, **aKw)

	if aSpread:
		# Spread over the GPUs, as evenly as their memory allows: each holds its part of the KV cache too
		aMem = None
		if aArgs.gpu_mem:
			aMem = {i: str(int(m)) + "MiB" for i, m in enumerate(aArgs.gpu_mem.split(","))}
		aModel = load(aArgs.model_dir, dtype=torch.bfloat16, device_map="balanced", max_memory=aMem, **aQuant, **aRemote)
		print("Assistant spread over " + str(torch.cuda.device_count()) + " GPUs", file=sys.stderr, flush=True)
	elif aQuant:
		# bitsandbytes places the quantized weights itself (no .to())
		aModel = load(aArgs.model_dir, dtype=torch.bfloat16, device_map={"": 0}, **aQuant, **aRemote)
	else:
		aModel = load(aArgs.model_dir, dtype=torch.bfloat16, **aRemote)
		if aSimulate:
			# On the CPU, before the model goes to its device (about 15 s for the 2B on 8 cores)
			simulateQuant(aModel, aSkip)
		aModel.to(aDevice)
	if aSimulate and aSpread:
		simulateQuant(aModel, aSkip)
	aModel.eval()
	# The attention loaded (the kernel of FlashAttention 2: "kernels-community/flash-attn2"), and why not FlashAttention
	aAttnLoaded = str(getattr(aModel.config, "_attn_implementation", None) or "default")
	print("Assistant attention: " + aAttnLoaded + ((" (" + aAttnWhy + ")") if aAttnWhy and "flash" not in aAttnLoaded else ""), file=sys.stderr, flush=True)
	if aRemote:
		fastExperts(aModel)
		bandAttention(aModel)
	Lora = None
	if aArgs.lora:
		import assistant_lora as Lora
		# In fp32, as it was trained and measured (24.6 M parameters for the 2B: about 100 MB)
		aLoraLayers, aLoraConf = Lora.load(aModel, aArgs.lora, torch.float32)
		if aArgs.lora_arb_p is None:
			aArgs.lora_arb_p = float(aLoraConf.get("arb_p", 0.75))
		print("Assistant LoRA adapter: " + aArgs.lora + " (" + str(len(aLoraLayers)) + " layers, r " + str(aLoraConf.get("r"))
			+ ", mode " + aArgs.lora_mode + ((" below " + str(aArgs.lora_arb_p)) if aArgs.lora_mode == "arbitrate" else "") + ")", file=sys.stderr, flush=True)

	def loraNow():
		"""The adapters applied now (None: no adapter): the keys / values of a prompt read with them are not those read
		without them, the prefix cache is kept with it"""
		return None if Lora is None else Lora.STATE.on
	print("Assistant model: " + type(aModel).__name__ + (" (hybrid: linear attention, no shared cache)" if aHybrid else ""), file=sys.stderr, flush=True)

	import time
	import copy

	# Text of each token, once (the grammar of the steps works on the text)
	aVocab = [aTok.decode([i]) for i in range(len(aTok))]
	aNewlineIds = [i for i, t in enumerate(aVocab) if "\n" in t]
	# Tokens starting with a space (the parameters after a complete action name)
	aSpaceIds = [i for i, t in enumerate(aVocab) if t.startswith(" ") and len(t) > 1 and "\n" not in t]
	aEos = aModel.generation_config.eos_token_id
	aEos = set(aEos if isinstance(aEos, (list, tuple)) else ([aEos] if aEos is not None else []))
	aEos.add(aTok.convert_tokens_to_ids("<|im_end|>"))
	# A template with channels (Olala: analysis, final, tools): the answer ends with the end of its channel
	if aTemplate and "<|channel_end|>" in aTemplate:
		aEos.add(aTok.convert_tokens_to_ids("<|channel_end|>"))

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

	# A template that knows no system role (it raises an error for it: Molmo3, "Conversation roles must alternate
	# user/assistant"): tried once
	aNoSystem = False
	try:
		aTok.apply_chat_template([{"role": "system", "content": "S"}, {"role": "user", "content": "U"}], chat_template=aTemplate,
			tokenize=False, add_generation_prompt=True)
	except Exception:
		aNoSystem = True
	if aNoSystem:
		print("Assistant: the template has no system role, the instructions start the first user message", file=sys.stderr, flush=True)

	def prepare(aMessages, aPaths):
		"""Prompt text (chat template, generation prompt) and image inputs of a conversation (images with the last
		user message)"""
		aImgs = []
		if not aSees:
			# A text model: no image (the state of the application is given as text)
			aPaths = []
		for aPath in aPaths:
			aI = Image.open(aPath).convert("RGB")
			# Several images: each smaller (the tokens of the prompt)
			aSide = IMAGE_SIDE if len(aPaths) == 1 else max(640, IMAGE_SIDE * 2 // (len(aPaths) + 1))
			aI.thumbnail((aSide, aSide))
			aImgs.append(aI)
		if aNoSystem and aMessages and aMessages[0]["role"] == "system":
			# A template without a system role (Molmo3: "Conversation roles must alternate user/assistant"): the
			# instructions at the start of the first user message
			aSys = aMessages[0]["text"]
			aMessages = list(aMessages[1:])
			if aMessages and aMessages[0]["role"] == "user":
				aMessages[0] = dict(aMessages[0], text=(aSys + "\n\n" + aMessages[0]["text"]) if aSys else aMessages[0]["text"])
			elif aSys:
				aMessages.insert(0, {"role": "user", "text": aSys})
		aMs = []
		for i, m in enumerate(aMessages):
			aWithImgs = aImgs and i == len(aMessages) - 1 and m["role"] == "user"
			if not aIsVl and not aWithImgs:
				# A text model, or a message without image of another vision model (its template takes a text)
				aMs.append({"role": m["role"], "content": m["text"]})
				continue
			aContent = [{"type": "text", "text": m["text"]}]
			if aImgs and i == len(aMessages) - 1 and m["role"] == "user":
				aContent = [{"type": "image"} for _ in aImgs] + aContent
			aMs.append({"role": m["role"], "content": aContent})
		# Reasoning as low as possible: the Instruct models of Qwen3-VL do not reason (no thinking in their template);
		# a template with a thinking mode (a Thinking model) gets it disabled (Qwen3 has no "low" level)
		aThink = {"enable_thinking": False} if aTemplate and "enable_thinking" in aTemplate else {}
		# Olala: its levels of reasoning (disabled, low, medium by default, high), "disabled" closes its analysis channel
		# empty
		if aTemplate and "reasoning_effort" in aTemplate:
			aThink["reasoning_effort"] = "disabled"
		aText = aTok.apply_chat_template(aMs, chat_template=aTemplate, tokenize=False, add_generation_prompt=True, **aThink)
		# The answer channel opened after the generation prompt (Olala writes "<|channel_start|>final<|content|>" first):
		# the cue of a decision, the prefill of a generation and the grammars start at the answer itself
		if aAnswerOpen and not aText.endswith(aAnswerOpen):
			aText += aAnswerOpen
		# A generation prompt ending with its role and a colon (SmolVLM: "Assistant:", the answer written after a space):
		# the space given, so that the cue of a decision reads "Assistant: Answer: " and a grammar sees the answer from its
		# first word
		if aText.endswith(":"):
			aText += " "
		aExtra = {}
		if aImgs and "<|image_pad|>" in aText:
			aPix = aImageProc(images=aImgs, return_tensors="pt")
			# Each <|image_pad|> expanded to the tokens of its image, in order
			for k in range(len(aImgs)):
				aN = int(aPix["image_grid_thw"][k].prod()) // (aImageProc.merge_size ** 2)
				aText = aText.replace("<|image_pad|>", "<|placeholder|>" * aN, 1)
			aText = aText.replace("<|placeholder|>", "<|image_pad|>")
			aExtra = {"pixel_values": aPix["pixel_values"].to(aDevice, dtype=torch.bfloat16), "image_grid_thw": aPix["image_grid_thw"].to(aDevice)}
		elif aImgs and aGenVl:
			# Another vision model: its processor expands the placeholders of the images when the prompt is tokenized
			# (inputs(), procIds())
			aExtra = {"_images": aImgs}
		return aText, aExtra, len(aImgs)

	def procIds(aText, aImgs):
		"""The tokens of a prompt holding the placeholders of images (another vision model than Qwen): expanded by its
		processor (aProc) into the tokens of each image; the ids and the tensors of the images (on the device, floats in
		bf16, without the attention mask: causal)"""
		aR = aProc(text=[aText], images=[aImgs], return_tensors="pt", add_special_tokens=False)
		aExtra = {}
		for k, v in aR.items():
			if k in ("input_ids", "attention_mask") or not hasattr(v, "to"):
				continue
			aExtra[k] = v.to(aDevice, dtype=torch.bfloat16) if v.is_floating_point() else v.to(aDevice)
		return aR["input_ids"][0].to(aDevice), aExtra

	def inputs(aText, aExtra):
		if aExtra and "_images" in aExtra:
			# Another vision model: aExtra becomes the tensors of its processor
			aIds, aPix = procIds(aText, aExtra.pop("_images"))
			aExtra.update(aPix)
			return BatchEncoding({"input_ids": aIds[None], "attention_mask": torch.ones_like(aIds)[None]})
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
	DECIDE_CUE = os.environ.get("TDE_DECIDE_CUE", "natural")

	aCueBase = aTok(CUE, add_special_tokens=False)["input_ids"]

	def candToken(aCand):
		"""The token of an allowed answer after the cue, the tokens it takes, and the tokens of the cue before it"""
		aIds = aTok(CUE + aCand, add_special_tokens=False)["input_ids"]
		n = 0
		while n < min(len(aCueBase), len(aIds)) and aCueBase[n] == aIds[n]:
			n += 1
		return (aIds[n] if n < len(aIds) else aIds[-1]), len(aIds) - n, n

	def cueFor(aCands):
		"""The cue of a decision as the tokenizer reads it before its answers. "Answer: A" is read "Answer", ":", " A":
		the space belongs to the word after it, so the prompt ends with "Answer:" and the answer read is " A". The cue
		written whole ended the prompt with a token of a lone space, after which the answer " A" (two spaces) is a
		sequence never seen: the small models gave flat probabilities (SmolVLM2: 0.25 on average for the most probable
		option), the larger ones read the order of the options from it all the same. A digit is a token of its own in some
		tokenizers ("Answer: 0" = "Answer", ":", " ", "0"): there the space stays in the cue. TDE_DECIDE_CUE=space: the
		cue written whole (before 2.0.146)"""
		if DECIDE_CUE == "space":
			return CUE
		return aTok.decode(aCueBase[:min(candToken(c)[2] for c in aCands)])

	import itertools
	import string
	aIdents = []
	for aC in itertools.chain(string.ascii_uppercase, ("".join(p) for p in itertools.product(string.ascii_uppercase, repeat=2))):
		if candToken(aC)[1] == 1:
			aIdents.append(aC)
		if len(aIdents) >= 255:
			break

	DUMP_DECIDE = os.environ.get("TDE_DUMP_DECIDE")

	def dumpDecide(aText, aCands, aKeys):
		"""TDE_DUMP_DECIDE=<file>: each decision prompt written there (text, tokens of the answers), to check that the
		training of the adapters (tools/assistant_bench/lora) builds the same prompts"""
		if DUMP_DECIDE:
			with open(DUMP_DECIDE, "a", encoding="utf-8") as aF:
				aF.write(json.dumps({"text": aText, "cands": aCands, "keys": aKeys}, ensure_ascii=False) + "\n")

	def decidePrompt(aD):
		"""The prompt of a decision (Jevify format), its image paths, the tokens of its allowed answers, their keys and the
		temperature of the readout"""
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
		aPaths = [aD["image"]] if aD.get("image") and aSees else []
		aText, aExtra, aNImg = prepare([{"role": "user", "text": aUser}], aPaths)
		dumpDecide(aText + cueFor(aCands), [candToken(c)[0] for c in aCands], aKeys)
		return aText + cueFor(aCands), aPaths, [candToken(c)[0] for c in aCands], aKeys, DECIDE_T.get(aType, 1.0)

	def decide(aD):
		"""A decision alone: with the adapter (--lora-mode decide), or the model alone and the adapter when it does not
		decide (arbitrate: its most probable answer below --lora-arb-p)"""
		if Lora is None:
			return decideBase(aD)
		if aArgs.lora_mode == "decide":
			with Lora.enabled(True):
				return decideBase(aD)
		with Lora.enabled(False):
			aR = decideBase(aD)
		if Lora.undecided([aD], [json.loads(aR)], aArgs.lora_arb_p):
			with Lora.enabled(True):
				aR = decideBase(aD)
			out("TIMING decide lora=1/1")
		return aR

	def decideBase(aD):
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
		dumpDecide(aText + cueFor(aCands), [candToken(c)[0] for c in aCands], aKeys)
		aIn = inputs(aText + cueFor(aCands), aExtra)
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
		if aReq.get("batch") is not None:
			return runBatch(aReq)
		if aReq.get("decide"):
			return decide(aReq["decide"])
		if Lora is not None:
			# A generation (the split, the extractions, the executor): the model alone, the adapter is for the decisions
			with Lora.enabled(False):
				return generateText(aReq)
		return generateText(aReq)

	def generateText(aReq):
		aMax = int(aReq.get("max_tokens") or aArgs.max_tokens)
		aStopPath = aReq.get("stop_file")
		if (aOwnCache is not None and not aSees) or aOwnGenerate:
			# A model with its own cache (Olala): generate() of transformers gives it a DynamicCache, which its forward
			# replaces at each step (its recurrent states lost: "'NoneType' object has no attribute 'float'"); a model
			# with its own generate() (Molmo3: its pointing and segmentation heads, a grounding state at each step): the
			# generation of a batch of one item instead (the same grammars and stops)
			aIt = {k: aReq[k] for k in ("system", "messages", "max_tokens", "exec", "exec_heads", "steps") if k in aReq}
			aIt["max_tokens"] = aMax
			# Its images too ("image" first, as below): without them Molmo3 answered without seeing the screen
			aIt["images"] = ([aReq["image"]] if aReq.get("image") else []) + list(aReq.get("images") or [])
			aR = json.loads(runBatch({"batch": [aIt], "stop_file": aStopPath}))[0]
			print("Assistant answer: " + aR.replace("\n", " ")[:2000], file=sys.stderr, flush=True)
			return aR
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
		aUseCache = aLen >= PREFIX_MIN and not aHybrid
		aCache = None
		aCached = 0
		if aUseCache and aPrefix["cache"] is not None and aPrefix.get("lora") == loraNow():
			# The common start, less one token (the model needs at least one token to read)
			aCached = min(commonPrefix(aPrefix["ids"], aIn.input_ids[0]), aPrefix["cache"].get_seq_length(), aLen - 1)
			if aExtra:
				# The image must be read with this prompt: the cached part stops before it (a prompt the same as the
				# previous one up to after its image, a task done again, kept its image tokens in the cache: "Image
				# features and image tokens do not match, tokens: 0")
				if aGenVl:
					aCached = min(aCached, genImageSpan(aIn.input_ids[0], aExtra)[0])
				else:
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
			aPrefix["lora"] = loraNow()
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

	# ===== Batches: several requests in one pass =====
	# A request {"batch": [items], "stop_file": path}: each item a decision ({"decide": {...}}) or a generation (the fields
	# of a request: system, messages, images, max_tokens, exec / exec_heads / steps, plus "prefill" = the start of the
	# answer written for the model, "stop" = texts that end it, "code" = the names a code may call (CodeGrammar),
	# "parse": "python" = the code parsed into its statements, "temperature", "top_p", "seed"). RESULT = a JSON list, in
	# the order of the items: the probabilities of a decision, the text of a generation ({"text", "trace", "error"} when
	# parsed). The items with the same images are read together: the start their prompts share (the rules, the state,
	# the screenshot) read once into the KV cache, then the rest of each item packed after it in ONE row of tokens, each
	# token seeing the shared start and the tokens of its own item only (a 4D mask), at its own positions: no copy of the
	# shared start per item (0.15 MB a token for the 4B: 8 items of 3000 tokens would be 3.5 GB). The generations run in
	# continuous batching: each pass gives one token to every item in progress and reads the prompts of the items
	# waiting as soon as a place is free (BATCH_ROWS at once). The shared start is kept for the next requests (aPrefix,
	# with the key of its images and its M-RoPE offset): a decision after another with the same state and screenshot
	# reads only its question.
	from collections import deque
	import hashlib
	import inspect
	from transformers import DynamicCache
	BATCH_ROWS = int(os.environ.get("TDE_BATCH_ROWS", "8"))
	# New tokens of a pass at most (its attention: tokens x columns)
	PACK_TOKENS = 1024
	# TDE_DECIDE_PACK=off: the decisions of a batch read one after the other from the shared start, without the 4D mask
	# (the cache cropped back after each; any attention kernel, FlashAttention included; one pass per decision). On (the
	# default): packed in one row with the 4D mask, as since 2.0.139
	DECIDE_PACK = os.environ.get("TDE_DECIDE_PACK", "on").lower() not in ("off", "0", "false", "no")
	if "flash" in aAttnLoaded and DECIDE_PACK:
		print("Assistant: " + aAttnLoaded + " takes no 4D mask: the decisions read one after the other", file=sys.stderr, flush=True)
		DECIDE_PACK = False
	aCacheKw = "cache" if "cache" in inspect.signature(aModel.forward).parameters else "past_key_values"
	# The cache of a model with its own code and its own cache class (Olala: HybridOlalaDynamicCache, the KV of its
	# attention layers and the states of its Mamba-3 layers): a plain DynamicCache given to it is replaced inside its
	# forward, and the state read was lost here
	aOwnCache = None
	aModule = sys.modules.get(type(aModel).__module__) if aRemote else None
	if aModule is not None:
		for aObj in vars(aModule).values():
			if isinstance(aObj, type) and issubclass(aObj, DynamicCache) and aObj.__module__ == aModule.__name__:
				aOwnCache = aObj

	# The generate() of the model is its own, not that of transformers (Molmo3GenerationMixin)
	from transformers.generation.utils import GenerationMixin
	aOwnGenerate = next((k for k in type(aModel).__mro__ if "generate" in vars(k)), GenerationMixin) is not GenerationMixin

	def newCache():
		if aOwnCache is not None:
			return aOwnCache(aModel.config)
		return DynamicCache(config=aModel.config)
	aMrope = aIsVl and hasattr(aModel.model, "get_rope_index")
	aImagePad = aTok.convert_tokens_to_ids("<|image_pad|>") if aIsVl else -1
	aVisionStart = aTok.convert_tokens_to_ids("<|vision_start|>") if aIsVl else -1
	aVisionEnd = aTok.convert_tokens_to_ids("<|vision_end|>") if aIsVl else -1
	aPrefix.setdefault("delta", 0)
	aPrefix.setdefault("imgKey", None)
	# Tokens holding "(": the names called by a code checked at that token (CodeGrammar)
	aParenIds = [i for i, t in enumerate(aVocab) if "(" in t]
	# The name called before a "(" (spaces allowed between them: "open_project (")
	aCallRe = re.compile(r"([A-Za-z_][A-Za-z0-9_]*)\s*$")
	# Called names always allowed in a code (Python built-ins of the expressions)
	CODE_BUILTINS = {"len", "min", "max", "round", "abs", "str", "int", "float", "range", "print", "list", "sorted", "sum"}

	class CodeGrammar(LogitsProcessor):
		"""A code calls only the functions and methods of the API (aNames) and the built-ins: a token holding "(" is
		refused when the name it calls (the identifier before the parenthesis, spaces allowed between them) is not one of
		them; the rest is free (the names of the variables, the values, the texts). The tokens are sorted once: those
		whose called name is inside the token (".add(", " print(") checked once; the others ("(", "_clip(") by the
		identifier that ends the line, at each step"""

		def __init__(self, aStart, aNames):
			self.start = aStart
			self.names = set(aNames) | CODE_BUILTINS
			self.bad = []
			self.byPre = {}
			for i in aParenIds:
				aT = aVocab[i]
				k = aT.index("(")
				aPre = aT[:k]
				aBad = False
				# The other "(" of the token: their names are inside it
				for j in range(k + 1, len(aT)):
					if aT[j] == "(":
						aM = aCallRe.search(aT[:j])
						aBad |= bool(aM) and not self.ok(aM.group(1))
				if aBad:
					self.bad.append(i)
				elif aPre.strip() == "":
					self.byPre.setdefault(aPre, []).append(i)
				elif re.fullmatch(r"[A-Za-z0-9_]+\s*", aPre):
					self.byPre.setdefault(aPre, []).append(i)
				else:
					aM = aCallRe.search(aPre)
					if aM and not self.ok(aM.group(1)):
						self.bad.append(i)

		def ok(self, aName):
			return aName in self.names or aName[0].isupper() or aName[0].isdigit()

		def __call__(self, aIds, aScores):
			aText = aTok.decode(aIds[0][self.start:])
			aLine = aText.split("\n")[-1]
			# Inside a text ("put (the) clip"): free
			if (aLine.count('"') - aLine.count('\\"')) % 2 == 1 or aLine.count("'") % 2 == 1:
				return aScores
			aM = re.search(r"([A-Za-z_][A-Za-z0-9_]*)?(\s*)$", aLine)
			aEnd, aSp = aM.group(1) or "", aM.group(2)
			aBad = list(self.bad)
			for aPre, aL in self.byPre.items():
				aP = aPre.strip()
				# "(" right after the line: the name the line ends with; "_clip(": the end of that name, or a name of its own
				# after a space
				aName = aEnd if aP == "" else (aP if aSp else aEnd + aP)
				if aName and not self.ok(aName):
					aBad.extend(aL)
			if aBad:
				aScores[:, aBad] = float("-inf")
			return aScores

	def imagesKey(aPaths):
		if not aPaths:
			return None
		aH = hashlib.md5()
		for aP in aPaths:
			with open(aP, "rb") as aF:
				aH.update(aF.read())
		aH.update(str(len(aPaths)).encode())
		return aH.hexdigest()

	def posIds(aPos):
		"""The position ids of the model for text tokens at the positions aPos (1D)"""
		if aMrope:
			return aPos.view(1, 1, -1).expand(3, 1, -1)
		return aPos.view(1, -1)

	# Can its cache go on with several tokens? A recurrent layer whose prompt is always read from a zero state cannot
	# (the Mamba-3 layers of Olala: their chunked kernel takes no initial state, only their step of one token reads the
	# state): measured at the loading, the next token after a text read whole and after its start then its end; when
	# they differ, each item of a batch reads its whole prompt alone, its last token a step (aResume)
	aResume = True
	if aHybrid:
		with torch.no_grad():
			aProbe = aTok("The assistant drives the interface of the application in place of the user: it selects a clip on the time lines, adds an effect to it and checks the result on the monitor before saying that the task is done.",
				return_tensors="pt", add_special_tokens=False).input_ids[0].to(aDevice)
			n = aProbe.shape[0]
			aCut = n - 8
			aAr = torch.arange(n, dtype=torch.long, device=aDevice)
			aWhole = aModel(input_ids=aProbe[None], position_ids=posIds(aAr), use_cache=True, logits_to_keep=1,
				**{aCacheKw: newCache()}).logits[0, -1].float()
			aC = newCache()
			aModel(input_ids=aProbe[None, :aCut], position_ids=posIds(aAr[:aCut]), use_cache=True, logits_to_keep=1, **{aCacheKw: aC})
			aPart = aModel(input_ids=aProbe[None, aCut:], position_ids=posIds(aAr[aCut:]), use_cache=True, logits_to_keep=1,
				**{aCacheKw: aC}).logits[0, -1].float()
			aDiff = float((torch.softmax(aWhole, -1) - torch.softmax(aPart, -1)).abs().max())
			aResume = aDiff < 0.1
			del aC
		print("Assistant cache: " + ("goes on with several tokens" if aResume else "goes on only token by token (each prompt read whole)")
			+ " (probabilities differ by " + ("%.4f" % aDiff) + ")", file=sys.stderr, flush=True)

	def packedPass(aCache, aOwnerCols, aToks, aOwners, aPos, aKeep):
		"""One pass: aToks (their item aOwners, positions aPos) after the columns of the cache (aOwnerCols: the item of
		each column, -1 = the shared start); each token sees the shared start and the earlier tokens of its item. The
		logits of the tokens aKeep; the item of each column after the pass"""
		aT = torch.tensor(aToks, dtype=torch.long, device=aDevice)
		aO = torch.tensor(aOwners, dtype=torch.long, device=aDevice)
		aAll = torch.cat([aOwnerCols, aO])
		aK0 = aOwnerCols.shape[0]
		aQ = aT.shape[0]
		aColQ = torch.arange(aK0, aK0 + aQ, device=aDevice)
		aCols = torch.arange(aK0 + aQ, device=aDevice)
		aMask = ((aAll[None, :] == -1) | (aAll[None, :] == aO[:, None])) & (aCols[None, :] <= aColQ[:, None])
		aP = torch.tensor(aPos, dtype=torch.long, device=aDevice)
		# logits_to_keep as a list: a model spread over several GPUs has its last layer on another one than aDevice, and
		# accelerate moves every tensor argument to the first one ("indices should be either on cpu or on the same device as
		# the indexed tensor (cuda:1)": every batch failed); a list indexes the hidden states on any device
		aLog = aModel(input_ids=aT.view(1, -1), attention_mask=aMask[None, None], position_ids=posIds(aP), use_cache=True,
			logits_to_keep=list(aKeep), **{aCacheKw: aCache}).logits[0]
		return aLog, aAll

	def sharedStart(aIdsL, aExtra, aImgKey):
		"""The start the prompts aIdsL share read into the KV cache (or taken from aPrefix): (cache, its length L, the
		position of the token after it). None when an image is not in the shared start (each item read alone then)"""
		aL = min(t.shape[0] for t in aIdsL) - 1
		for t in aIdsL[1:]:
			aL = min(aL, commonPrefix(aIdsL[0], t))
		if aL < 1:
			return None
		aIds = aIdsL[0][:aL]
		aFirstV = aL
		aLastV = -1
		if aExtra and aGenVl:
			# Another vision model: the tokens of its images (those of the first prompt, aExtra its tensors); the same images
			# at the same place in the others when they are in the shared start
			aFirstV, aLastV = genImageSpan(aIdsL[0], aExtra)
			if aLastV >= aL:
				return None
			aFirstV = min(aFirstV, aL)
		elif aExtra:
			for t in aIdsL:
				aE = (t == aVisionEnd).nonzero()
				if len(aE) > 0 and int(aE[-1][0]) >= aL:
					return None
			aVs = (aIds == aVisionStart).nonzero()
			aFirstV = int(aVs[0][0]) if len(aVs) > 0 else aL
			aVe = (aIds == aVisionEnd).nonzero()
			aLastV = int(aVe[-1][0]) if len(aVe) > 0 else -1
		aCache = None
		aC = 0
		aDelta = 0
		if aPrefix["cache"] is not None and not aHybrid and aPrefix.get("lora") == loraNow():
			aShared = min(commonPrefix(aPrefix["ids"], aIds), aPrefix["cache"].get_seq_length(), aL)
			aSameImg = aPrefix.get("imgKey") is not None and aPrefix.get("imgKey") == aImgKey and aShared > aLastV >= 0
			if not aSameImg:
				# The images read again with this prompt: the part taken stops before them
				aShared = min(aShared, aFirstV)
			if aShared >= 64:
				aCache = aPrefix["cache"]
				aRemove = aCache.get_seq_length() - aShared
				if aRemove > 0:
					aCache.crop(-aRemove)
				aC = aShared
				aDelta = aPrefix.get("delta", 0) if aSameImg else 0
		# The cache is changed by the batch: forgotten until it ends well
		aPrefix["cache"] = None
		aPrefix["ids"] = None
		if aCache is None:
			aCache = newCache()
		if aC < aL:
			aRest = aIds[aC:aL]
			if aExtra and aC <= aFirstV < aL and aGenVl:
				# Another vision model: the tensors of its images, those given per token cut with the part read (Gemma 4:
				# mm_token_type_ids, the attention of the tokens of an image on each other), the positions of the text
				aKw = perToken(aExtra, aIdsL[0].shape[0], aC, aL)
				aP = torch.arange(aC, aL, dtype=torch.long, device=aDevice)
				aModel(input_ids=aRest[None], position_ids=posIds(aP), use_cache=True, logits_to_keep=1, **aKw, **{aCacheKw: aCache})
				aDelta = 0
			elif aExtra and aC <= aFirstV < aL:
				# The images in the part read: the positions of M-RoPE of the whole start (rows and columns of the images)
				aMm = (aIds == aImagePad).to(torch.int32)[None]
				aPos3, aDeltas = aModel.model.get_rope_index(aIds[None], mm_token_type_ids=aMm, image_grid_thw=aExtra["image_grid_thw"])
				aModel.model.rope_deltas = None
				aModel(input_ids=aRest[None], pixel_values=aExtra["pixel_values"], image_grid_thw=aExtra["image_grid_thw"],
					mm_token_type_ids=aMm[:, aC:], position_ids=aPos3[:, :, aC:], use_cache=True, logits_to_keep=1, **{aCacheKw: aCache})
				aDelta = int(aDeltas.view(-1)[0])
			else:
				aP = torch.arange(aC, aL, dtype=torch.long, device=aDevice) + aDelta
				aModel(input_ids=aRest[None], position_ids=posIds(aP), use_cache=True, logits_to_keep=1, **{aCacheKw: aCache})
		return aCache, aL, aL + aDelta, aIds, aDelta, aC

	def keepStart(aCache, aL, aIds, aDelta, aImgKey):
		"""The shared start kept for the next requests (the cache cropped back to it)"""
		if aHybrid:
			# Its state is that of the end of the last item read: nothing kept
			aPrefix["cache"] = None
			aPrefix["ids"] = None
			return
		aRemove = aCache.get_seq_length() - aL
		if aRemove > 0:
			aCache.crop(-aRemove)
		aPrefix["cache"] = aCache
		aPrefix["ids"] = aIds.detach()
		aPrefix["delta"] = aDelta
		aPrefix["imgKey"] = aImgKey
		aPrefix["lora"] = loraNow()

	class Job:
		def __init__(self, aIdx, aSuffix):
			self.idx = aIdx
			self.suffix = aSuffix
			self.out = []
			self.n = 0
			self.done = False
			self.last = None

	def runDecisions(aJobs, aCache, aL, aP0):
		"""The decisions read after the shared start, packed by PACK_TOKENS; their tokens removed from the cache after"""
		aRes = {}
		if aHybrid or not DECIDE_PACK:
			# One decision after the other from the shared start, no mask: a hybrid model from a copy of the state of the
			# start, a model of full attention from the cache itself, cropped back to the start after each decision
			for aJ in aJobs:
				aC = copy.deepcopy(aCache) if aHybrid else aCache
				aP = torch.arange(aP0, aP0 + len(aJ.suffix), dtype=torch.long, device=aDevice)
				aLog = aModel(input_ids=torch.tensor([aJ.suffix], dtype=torch.long, device=aDevice), position_ids=posIds(aP),
					use_cache=True, logits_to_keep=1, **{aCacheKw: aC}).logits[0, -1]
				if aHybrid:
					del aC
				else:
					aCache.crop(-len(aJ.suffix))
				aLp = torch.log_softmax(aLog.float(), -1)
				aS = torch.tensor([float(aLp[c]) for c in aJ.cands]) / aJ.temp
				aRes[aJ.idx] = dict(zip(aJ.keys, torch.softmax(aS, -1).tolist()))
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
				aPos += [aP0 + i for i in range(len(aJ.suffix))]
				aKeep.append(len(aToks) - 1)
			aLog, _ = packedPass(aCache, torch.full((aL,), -1, dtype=torch.long, device=aDevice), aToks, aOwn, aPos, aKeep)
			aCache.crop(-len(aToks))
			for j, aJ in enumerate(aChunk):
				aLp = torch.log_softmax(aLog[j].float(), -1)
				aS = torch.tensor([float(aLp[c]) for c in aJ.cands]) / aJ.temp
				aRes[aJ.idx] = dict(zip(aJ.keys, torch.softmax(aS, -1).tolist()))
		return aRes

	def runGenerations(aJobs, aCache, aL, aP0, aStopPath):
		"""Continuous batching of the generations after the shared start: each pass one token of each item in progress,
		and the prompts of the items waiting while there is a place (BATCH_ROWS) and tokens (PACK_TOKENS)"""
		aOwnerCols = torch.full((aL,), -1, dtype=torch.long, device=aDevice)
		aQueue = deque(aJobs)
		aActive = []
		aPasses = 0
		aStop = StopFile(aStopPath)
		while aQueue or aActive:
			if aStop(None, None):
				raise Stopped()
			aToks, aOwn, aPos, aKeep, aWho = [], [], [], [], []
			for aJ in aActive:
				aToks.append(aJ.last)
				aOwn.append(aJ.idx)
				aPos.append(aP0 + aJ.n)
				aKeep.append(len(aToks) - 1)
				aWho.append(aJ)
			aNew = []
			while aQueue and len(aActive) + len(aNew) < BATCH_ROWS and (not aToks or len(aToks) + len(aQueue[0].suffix) <= PACK_TOKENS):
				aJ = aQueue.popleft()
				aToks += aJ.suffix
				aOwn += [aJ.idx] * len(aJ.suffix)
				aPos += [aP0 + i for i in range(len(aJ.suffix))]
				aKeep.append(len(aToks) - 1)
				aWho.append(aJ)
				aNew.append(aJ)
			aLog, aOwnerCols = packedPass(aCache, aOwnerCols, aToks, aOwn, aPos, aKeep)
			aPasses += 1
			for aJ in aNew:
				aJ.n = len(aJ.suffix)
				aActive.append(aJ)
			for k, aJ in enumerate(aWho):
				if aJ not in aNew:
					aJ.n += 1
				if nextToken(aJ, aLog[k]):
					aActive.remove(aJ)
		return aPasses

	def nextToken(aJ, aLogits):
		"""The next token of a generation from the logits of its last token (grammars, temperature, top p); True when it
		ends (end token, maximum, stop texts, stop criteria)"""
		aScores = aLogits.float()[None]
		aIdsT = torch.tensor([aJ.suffix + aJ.out], dtype=torch.long, device=aDevice)
		for aProc in aJ.procs:
			aScores = aProc(aIdsT, aScores)
		if aJ.temperature > 0:
			aPr = torch.softmax(aScores[0] / aJ.temperature, -1)
			if aJ.topP < 1:
				aSorted, aOrder = torch.sort(aPr, descending=True)
				aCum = torch.cumsum(aSorted, -1)
				aSorted[(aCum - aSorted) > aJ.topP] = 0
				aPr = torch.zeros_like(aPr).scatter(0, aOrder, aSorted)
			aNext = int(torch.multinomial(aPr.cpu(), 1, generator=aJ.gen)[0])
		else:
			aNext = int(torch.argmax(aScores[0]))
		if aNext in aEos:
			aJ.done = True
		else:
			aJ.out.append(aNext)
			aJ.last = aNext
			aIdsT = torch.tensor([aJ.suffix + aJ.out], dtype=torch.long, device=aDevice)
			if len(aJ.out) >= aJ.max or any(c(aIdsT, aScores) for c in aJ.crits):
				aJ.done = True
			elif aJ.stops or aJ.stopRe:
				aTxt = aTokDecode(aJ.out)
				if any(st in aTxt for st in aJ.stops) or (aJ.stopRe and aJ.stopRe.search(aTxt)):
					aJ.done = True
		return aJ.done

	def runGenerationsAlone(aJobs, aCache, aP0, aStopPath):
		"""Each generation alone, one token a pass: a hybrid model from a copy of the state of the shared start; without
		the packing (TDE_DECIDE_PACK off: no 4D mask) a model of full attention from the cache itself, cropped back to the
		shared start after each generation"""
		aStop = StopFile(aStopPath)
		aPasses = 0
		aBase = aCache.get_seq_length()
		for aJ in aJobs:
			aC = copy.deepcopy(aCache) if aHybrid else aCache
			aToks = aJ.suffix
			aPos = aP0
			while True:
				if aStop(None, None):
					raise Stopped()
				aP = torch.arange(aPos, aPos + len(aToks), dtype=torch.long, device=aDevice)
				aLog = aModel(input_ids=torch.tensor([aToks], dtype=torch.long, device=aDevice), position_ids=posIds(aP),
					use_cache=True, logits_to_keep=1, **{aCacheKw: aC}).logits[0, -1]
				aPasses += 1
				aPos += len(aToks)
				if nextToken(aJ, aLog):
					break
				aToks = [aJ.last]
			if aHybrid:
				del aC
			else:
				aCache.crop(aBase)
		return aPasses

	def aTokDecode(aT):
		return aTok.decode(aT, skip_special_tokens=True)

	def runBatch(aReq):
		# No gradient anywhere (without it the shared start of 2000 tokens kept the activations of every layer: 11 GB)
		with torch.no_grad():
			if Lora is None:
				return runBatchNoGrad(aReq)
			return runBatchLora(aReq)

	def runBatchLora(aReq):
		"""A batch with the adapter: --lora-mode decide = its decisions read with it, its generations without it (two
		sub-batches); arbitrate = the whole batch read by the model alone, then the decisions it does not decide
		(Lora.undecided()) read again with the adapter, their answers replaced. One TIMING line: that of the batch + which
		decisions the adapter answered (lora=n/N and their indexes)"""
		aItems = aReq["batch"]
		aDec = [it.get("decide") if isinstance(it, dict) else None for it in aItems]
		aRes = [None] * len(aItems)
		aT = {}
		aDecIdx = [i for i, d in enumerate(aDec) if d]
		if aArgs.lora_mode == "decide":
			aByAdapter = aDecIdx
			for aIdx, aOn in (([i for i, d in enumerate(aDec) if not d], False), (aDecIdx, True)):
				if aIdx:
					with Lora.enabled(aOn):
						aR = json.loads(runBatchNoGrad(dict(aReq, batch=[aItems[i] for i in aIdx]), aT))
					for i, r in zip(aIdx, aR):
						aRes[i] = r
		else:
			with Lora.enabled(False):
				aRes = json.loads(runBatchNoGrad(aReq, aT))
			aByAdapter = Lora.undecided(aDec, aRes, aArgs.lora_arb_p)
			if aByAdapter:
				with Lora.enabled(True):
					aR = json.loads(runBatchNoGrad(dict(aReq, batch=[aItems[i] for i in aByAdapter]), aT))
				for i, r in zip(aByAdapter, aR):
					aRes[i] = r
		out("TIMING " + " | ".join(aT.get("lines", [])) + " lora=" + str(len(aByAdapter)) + "/" + str(len(aDecIdx))
			+ ((" (" + ",".join(str(i) for i in aByAdapter) + ")") if aArgs.lora_mode == "arbitrate" and aByAdapter else ""))
		return json.dumps(aRes)

	def runBatchNoGrad(aReq, aTiming=None):
		aItems = aReq["batch"]
		aStopPath = aReq.get("stop_file")
		aResults = [None] * len(aItems)
		t0 = time.time()
		aGroups = {}
		aPrompts = {}
		for i, aIt in enumerate(aItems):
			if aIt.get("decide"):
				aText, aPaths, aCands, aKeys, aTemp = decidePrompt(aIt["decide"])
				aPrompts[i] = (aText, aPaths, aCands, aKeys, aTemp)
				aKind = "d"
			else:
				aPaths = list(aIt.get("images") or [])
				aMs = [{"role": "system", "text": aIt.get("system", "")}] if aIt.get("system") is not None else []
				aMs += [{"role": m.get("role", "user"), "text": m.get("text", "")} for m in aIt.get("messages", [])]
				aText, _, _ = prepare(aMs, aPaths)
				aText += aIt.get("prefill", "")
				aPrompts[i] = (aText, aPaths if aSees else [])
				aKind = "g"
			aGroups.setdefault((aKind, imagesKey(aPrompts[i][1])), []).append(i)
		aTokens = 0
		aCachedAll = 0
		aPassesAll = 0
		for (aKind, aImgKey), aIdx in aGroups.items():
			# The items read together, or one by one when their images are not in their shared start
			aSets = [aIdx]
			aIdsL = {}
			aExtra = None
			aPaths = aPrompts[aIdx[0]][1]
			if aPaths:
				_, aExtra, _ = prepare([{"role": "user", "text": ""}], aPaths)
			# Another vision model: the tensors of the images of each prompt (those given per token differ in length)
			aExtraL = {}
			for i in aIdx:
				if aExtra and aGenVl:
					# Each prompt tokenized by its processor (the placeholders of the images expanded)
					aIdsL[i], aExtraL[i] = procIds(aPrompts[i][0], aExtra["_images"])
				else:
					aIdsL[i] = aTok([aPrompts[i][0]], return_tensors="pt", add_special_tokens=False).input_ids[0].to(aDevice)
			if aExtraL:
				aExtra = aExtraL[aIdx[0]]
			aStart = sharedStart([aIdsL[i] for i in aIdx], aExtra, aImgKey) if len(aIdx) > 1 and aResume else None
			if aStart is None:
				aSets = [[i] for i in aIdx]
			for aSet in aSets:
				if aStart is None:
					aStart = sharedStart([aIdsL[aSet[0]]], aExtraL.get(aSet[0], aExtra), aImgKey)
				aCache, aL, aP0, aIdsStart, aDelta, aC = aStart
				aCachedAll += aC
				aJobs = []
				for i in aSet:
					aJ = Job(i, aIdsL[i][aL:].tolist())
					aTokens += len(aJ.suffix)
					if aKind == "d":
						aJ.cands, aJ.keys, aJ.temp = aPrompts[i][2], aPrompts[i][3], aPrompts[i][4]
					else:
						aIt = aItems[i]
						aJ.max = int(aIt.get("max_tokens") or aArgs.max_tokens)
						aJ.temperature = float(aIt.get("temperature") or 0)
						aJ.topP = float(aIt.get("top_p") or 1)
						aJ.gen = torch.Generator().manual_seed(int(aIt.get("seed") or 0))
						aJ.stops = list(aIt.get("stop") or [])
						# "stop_re": a regular expression that ends the answer where it matches (the end of the body of a
						# function: a line that is not indented)
						aJ.stopRe = re.compile(aIt["stop_re"]) if aIt.get("stop_re") else None
						aStartTok = len(aJ.suffix)
						aJ.procs = []
						aJ.crits = [Loop(aStartTok)]
						if aIt.get("exec"):
							aJ.procs.append(ExecGrammar(aStartTok, aIt["exec"], aIt.get("exec_heads") or EXEC_HEADS))
							aJ.crits.append(OneLine(aStartTok))
						elif aIt.get("steps"):
							aJ.procs.append(StepGrammar(aStartTok, aIt["steps"]))
						if aIt.get("code"):
							aJ.procs.append(CodeGrammar(aStartTok, aIt["code"]))
					aJobs.append(aJ)
				with torch.no_grad():
					if aKind == "d":
						for k, v in runDecisions(aJobs, aCache, aL, aP0).items():
							aResults[k] = v
					else:
						if aHybrid or not DECIDE_PACK:
							aPassesAll += runGenerationsAlone(aJobs, aCache, aP0, aStopPath)
						else:
							aPassesAll += runGenerations(aJobs, aCache, aL, aP0, aStopPath)
						for aJ in aJobs:
							aIt = aItems[aJ.idx]
							aR = aTokDecode(aJ.out)
							for aSt in aJ.stops:
								if aSt in aR:
									aR = aR[:aR.index(aSt)]
							if aJ.stopRe:
								aMt = aJ.stopRe.search(aR)
								if aMt:
									aR = aR[:aMt.start()]
							aR = re.sub(r"<think>.*?</think>", "", aR, flags=re.S)
							if aIt.get("exec"):
								aR = aR.strip().split("\n")[0].strip()
							if aIt.get("parse") == "python":
								aCode = reindented(aIt.get("prefill", ""), aR)
								aTrace, aErr = pyTrace(aCode)
								aResults[aJ.idx] = {"text": aR, "trace": aTrace, "error": aErr}
							else:
								aResults[aJ.idx] = aR.strip()
				keepStart(aCache, aL, aIdsStart, aDelta, aImgKey)
				aStart = None
		aTimingText = ("batch items=" + str(len(aItems)) + " groups=" + str(len(aGroups)) + " tokens=" + str(aTokens) + " cached=" + str(aCachedAll)
			+ " passes=" + str(aPassesAll) + " time=" + ("%.2f" % (time.time() - t0)) + "s")
		if aTiming is not None:
			# A sub-batch of runBatchLora(): its line said with the others
			aTiming.setdefault("lines", []).append(aTimingText)
		else:
			out("TIMING " + aTimingText)
		if aCuda:
			out("PEAK assistant " + str(sum(torch.cuda.max_memory_reserved(i) for i in range(torch.cuda.device_count()))))
		return json.dumps(aResults)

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
