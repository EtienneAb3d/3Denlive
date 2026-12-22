# LoRA adapters of the AI assistant of 3Denlive: low rank matrices added to the linear layers of the model (Hu et al.
# 2021), trained on its closed decisions (tools/assistant_bench/lora/train_lora.py) and applied by assistant_chat.py
# (--lora <folder>), next to which 3Denlive copies this file. No dependency (peft is not in the environment of the
# application): each linear layer chosen (a bitsandbytes 4-bit layer too) is wrapped by LoraLinear, whose output is
# that of the layer + B A x x alpha / r while the adapters are on (STATE.on, switched per request: the decisions with
# them, the generations without them).
#
# An adapter folder: adapter.json ({"r", "alpha", "dropout", "targets": [module names], "base": the model, ...}) and
# adapter.safetensors (<module name>.lora_A: r x in, <module name>.lora_B: out x r), in fp32 or fp16 (the adapter
# delivered with the application, res/ai/assistant_lora_2b: half the size, read back in fp32).
import json
import math
import os
import re

import torch


class _State:
	"""The adapters applied (True) or not: one switch for the whole model"""
	on = False


STATE = _State()


class enabled:
	"""with enabled(True / False): the adapters on / off inside the block, as before after it"""

	def __init__(self, aOn):
		self.on = bool(aOn)
		self.before = None

	def __enter__(self):
		self.before = STATE.on
		STATE.on = self.on
		return self

	def __exit__(self, *aA):
		STATE.on = self.before
		return False


class LoraLinear(torch.nn.Module):
	"""A linear layer (torch, or bitsandbytes 4 / 8 bits) with its adapter"""

	def __init__(self, aBase, aR, aAlpha, aDropout=0.0, aDtype=torch.float32):
		super().__init__()
		self.base = aBase
		self.r = aR
		self.scale = aAlpha / aR
		aIn, aOut = aBase.in_features, aBase.out_features
		aDev = next(aBase.parameters()).device
		self.lora_A = torch.nn.Parameter(torch.empty(aR, aIn, device=aDev, dtype=aDtype))
		self.lora_B = torch.nn.Parameter(torch.zeros(aOut, aR, device=aDev, dtype=aDtype))
		# As LoRA: A random (Kaiming), B zero: the adapter starts as nothing
		torch.nn.init.kaiming_uniform_(self.lora_A, a=math.sqrt(5))
		self.drop = torch.nn.Dropout(aDropout) if aDropout > 0 else torch.nn.Identity()

	# The code of a model may read the weight of a layer (its dtype, its device)
	@property
	def weight(self):
		return self.base.weight

	@property
	def bias(self):
		return self.base.bias

	@property
	def in_features(self):
		return self.base.in_features

	@property
	def out_features(self):
		return self.base.out_features

	def forward(self, x, *aA, **aKw):
		y = self.base(x, *aA, **aKw)
		if not STATE.on:
			return y
		aX = self.drop(x).to(self.lora_A.dtype)
		return y + ((aX @ self.lora_A.t()) @ self.lora_B.t()).to(y.dtype) * self.scale


def isLinear(aM):
	"""A linear layer an adapter can wrap: torch.nn.Linear or a layer of bitsandbytes (Linear4bit, Linear8bitLt)"""
	if isinstance(aM, LoraLinear):
		return False
	if isinstance(aM, torch.nn.Linear):
		return True
	return type(aM).__name__ in ("Linear4bit", "Linear8bitLt") and hasattr(aM, "in_features")


# The layers adapted: "all" = every linear layer of the language model and of the vision encoder and its adapters
# (the output layer lm_head excepted: it is the matrix of the embeddings, read by every token generated); "language" =
# those of the language model only; else a regular expression on the names of the modules
def targets(aModel, aSpec="all"):
	aR = []
	for aName, aM in aModel.named_modules():
		if not isLinear(aM) or "lm_head" in aName.split("."):
			continue
		if aSpec == "all" or (aSpec == "language" and ".language_model." in "." + aName + ".") or (aSpec not in ("all", "language") and re.search(aSpec, aName)):
			aR.append(aName)
	return aR


def wrap(aModel, aNames, aR, aAlpha, aDropout=0.0, aDtype=torch.float32):
	"""The layers aNames of the model wrapped with a new adapter each: their LoraLinear by name"""
	aOut = {}
	aMods = dict(aModel.named_modules())
	for aName in aNames:
		aParent, aChild = aName.rsplit(".", 1) if "." in aName else ("", aName)
		aP = aMods[aParent] if aParent else aModel
		aL = LoraLinear(getattr(aP, aChild), aR, aAlpha, aDropout, aDtype)
		setattr(aP, aChild, aL)
		aOut[aName] = aL
	return aOut


def parameters(aLayers):
	"""The parameters of the adapters (the only ones trained)"""
	for aL in aLayers.values():
		yield aL.lora_A
		yield aL.lora_B


def save(aLayers, aDir, aConfig):
	"""adapter.json + adapter.safetensors in aDir"""
	from safetensors.torch import save_file
	os.makedirs(aDir, exist_ok=True)
	aT = {}
	for aName, aL in aLayers.items():
		aT[aName + ".lora_A"] = aL.lora_A.detach().to(torch.float32).cpu().contiguous()
		aT[aName + ".lora_B"] = aL.lora_B.detach().to(torch.float32).cpu().contiguous()
	save_file(aT, os.path.join(aDir, "adapter.safetensors"))
	aC = dict(aConfig)
	aC["targets"] = list(aLayers.keys())
	with open(os.path.join(aDir, "adapter.json"), "w", encoding="utf-8") as aF:
		json.dump(aC, aF, indent=1, ensure_ascii=False)


def load(aModel, aDir, aDtype=torch.bfloat16):
	"""The adapter of aDir added to the model (off until STATE.on): (its layers, its configuration)"""
	from safetensors.torch import load_file
	with open(os.path.join(aDir, "adapter.json"), encoding="utf-8") as aF:
		aC = json.load(aF)
	aLayers = wrap(aModel, aC["targets"], int(aC["r"]), float(aC["alpha"]), 0.0, aDtype)
	aT = load_file(os.path.join(aDir, "adapter.safetensors"))
	for aName, aL in aLayers.items():
		with torch.no_grad():
			aL.lora_A.copy_(aT[aName + ".lora_A"].to(aL.lora_A.device, aL.lora_A.dtype))
			aL.lora_B.copy_(aT[aName + ".lora_B"].to(aL.lora_B.device, aL.lora_B.dtype))
		aL.lora_A.requires_grad_(False)
		aL.lora_B.requires_grad_(False)
	return aLayers, aC


# ===== The 4-bit base of an adapter where bitsandbytes does not run (Apple Silicon, the CPU) =====
# An adapter trained on the model quantized in NF4 by bitsandbytes (--quant 4: blocks of 64, absmax quantized again in
# 8 bits by blocks of 256, compute in bf16) corrects that base, not the model of full precision. Where bitsandbytes
# cannot quantize (no CUDA), the weights of the layers it would quantize are replaced by their NF4 round trip: the same
# values as the dequantized weights of bitsandbytes (its pure torch kernels, backends/default/ops.py, the same buckets
# as its CUDA kernels), kept in bf16: the same base, without the memory saved (the matrix products in bf16, as
# bitsandbytes does them for a prompt).
NF4 = [-1.0, -0.6961928009986877, -0.5250730514526367, -0.39491748809814453, -0.28444138169288635,
	-0.18477343022823334, -0.09105003625154495, 0.0, 0.07958029955625534, 0.16093020141124725, 0.24611230194568634,
	0.33791524171829224, 0.44070982933044434, 0.5626170039176941, 0.7229568362236023, 1.0]


def dynamicMap():
	"""The 8-bit map of the second quantization (bitsandbytes.functional.create_dynamic_map(signed=True), 256 sorted
	values)"""
	aData = []
	aNonSign, aExpBits = 7, 7
	aAdditional = 2 ** (aNonSign - aExpBits) - 1
	for i in range(aExpBits):
		aItems = int(2 ** (i + aNonSign - aExpBits) + 1)
		aB = torch.linspace(0.1, 1, aItems, dtype=torch.float32)
		aMeans = (aB[:-1] + aB[1:]) / 2.0
		aData += ((10 ** (-(aExpBits - 1) + i)) * aMeans).tolist()
		aData += (-(10 ** (-(aExpBits - 1) + i)) * aMeans).tolist()
	if aAdditional > 0:
		aB = torch.linspace(0.1, 1, aAdditional + 1, dtype=torch.float32)
		aMeans = (aB[:-1] + aB[1:]) / 2.0
		aData += ((10 ** (-(aExpBits - 1) + i)) * aMeans).tolist()
		aData += (-(10 ** (-(aExpBits - 1) + i)) * aMeans).tolist()
	aData.append(0)
	aData.append(1.0)
	aData += [0] * (256 - len(aData))
	aData.sort()
	return torch.tensor(aData, dtype=torch.float32)


def _searchCuda(aX, aCode):
	"""The index in the 256 sorted values aCode of each value of aX as the CUDA kernel of bitsandbytes finds it
	(dQuantize<0> of quantize_blockwise: a binary search from the middle, then the nearest of the pivot and its neighbor
	by their midpoint). The same as the nearest code but for a value exactly on a midpoint, which goes to one side or the
	other by the path of the search (torch.bucketize, of the pure torch kernels, always puts it below: 17 absmax of 9.2
	million in another bucket than CUDA on the Qwen3-VL-2B)"""
	aPivot = torch.full(aX.shape, 127, dtype=torch.long)
	aUpperP = torch.full(aX.shape, 255, dtype=torch.long)
	aLowerP = torch.zeros(aX.shape, dtype=torch.long)
	aLower = torch.full(aX.shape, -1.0, dtype=torch.float32)
	aUpper = torch.full(aX.shape, 1.0, dtype=torch.float32)
	aVal = aCode[aPivot]
	for i in (64, 32, 16, 8, 4, 2, 1):
		aGt = aX > aVal
		aLowerP = torch.where(aGt, aPivot, aLowerP)
		aLower = torch.where(aGt, aVal, aLower)
		aUpperP = torch.where(aGt, aUpperP, aPivot)
		aUpper = torch.where(aGt, aUpper, aVal)
		aPivot = torch.where(aGt, aPivot + i, aPivot - i)
		aVal = aCode[aPivot]
	aUpper = torch.where(aUpperP == 255, aCode[255], aUpper)
	aLower = torch.where(aLowerP == 0, aCode[0], aLower)
	aGt = aX > aVal
	return torch.where(aGt, torch.where(aX > (aUpper + aVal) * 0.5, aUpperP, aPivot),
		torch.where(aX < (aLower + aVal) * 0.5, aLowerP, aPivot))


def _blockwise(aFlat, aCode, aBlock):
	"""Quantization by blocks of aBlock values (bitsandbytes quantize_4bit / quantize_blockwise): the indexes in the
	sorted aCode (the value scaled by the absmax of its block, the nearest code by the midpoints; 256 codes: the search of
	the CUDA kernel, _searchCuda()) and the absmax of each block (the last one may be shorter)"""
	n = aFlat.numel()
	aRem = n % aBlock
	aFull = n - aRem
	aCom = aFlat[:aFull].reshape(-1, aBlock)
	aAbsmax = aCom.abs().max(dim=-1)[0]
	aScaled = torch.clamp(aCom * (1.0 / aAbsmax.clamp(min=1e-38).view(-1, 1)), -1, 1).reshape(-1)
	if aRem:
		aAm = aFlat[aFull:].abs().max().clamp(min=1e-38)
		aAbsmax = torch.cat([aAbsmax, aAm.unsqueeze(0)])
		aScaled = torch.cat([aScaled, torch.clamp(aFlat[aFull:] / aAm, -1, 1)])
	if aCode.numel() == 256:
		return _searchCuda(aScaled, aCode), aAbsmax
	aBounds = (aCode[:-1] + aCode[1:]) / 2
	return torch.bucketize(aScaled, aBounds), aAbsmax


def _unblock(aQ, aAbsmax, aCode, aBlock):
	"""aCode[aQ] x the absmax of its block, in float32"""
	n = aQ.numel()
	aOut = aCode[aQ]
	aRem = n % aBlock
	aFull = n - aRem
	aRes = torch.empty(n, dtype=torch.float32)
	aRes[:aFull] = (aOut[:aFull].reshape(-1, aBlock) * aAbsmax[:aFull // aBlock].view(-1, 1)).reshape(-1)
	if aRem:
		aRes[aFull:] = aOut[aFull:] * aAbsmax[-1]
	return aRes


def nf4RoundTrip(aW, aBlock=64, aBlock2=256):
	"""A weight (bf16) as bitsandbytes gives it back after its NF4 quantization with the double quantization of the
	absmax (Linear4bit, compress_statistics): float32 values converted to the dtype of the weight. The mean of the absmax
	(the offset of the second quantization) as CUDA makes it, a float32 sum x float32(1 / n) (MeanOps of torch), the sum in
	float64: CUDA's in 167 of the 196 layers of the Qwen3-VL-2B, the others one float32 unit apart (the order of the float32
	sum of CUDA, which depends on the GPU). Measured against bitsandbytes on CUDA: the same 196 layers, the same 4-bit
	codes, 3 absmax of 22 million in the next 8-bit code, about 1e-5 of the weights different"""
	aCode = torch.tensor(NF4, dtype=torch.float32)
	aFlat = aW.detach().reshape(-1).to("cpu", torch.float32)
	aQ, aAbsmax = _blockwise(aFlat, aCode, aBlock)
	aOffset = aAbsmax.double().sum().float() * torch.tensor(1.0 / aAbsmax.numel(), dtype=torch.float32)
	aDyn = dynamicMap()
	aQ2, aAbsmax2 = _blockwise(aAbsmax - aOffset, aDyn, aBlock2)
	aAbsmaxBack = _unblock(aQ2, aAbsmax2, aDyn, aBlock2) + aOffset
	return _unblock(aQ, aAbsmaxBack, aCode, aBlock).reshape(aW.shape).to(aW.dtype)


def simulateNf4(aModel, aSkip):
	"""The linear layers bitsandbytes would quantize (those transformers converts: every torch.nn.Linear whose name the
	patterns aSkip of llm_int8_skip_modules do not match, quantizers_utils.should_convert_module()) given the weights of
	their NF4 round trip, on the CPU (before the model is moved to its device). The number of layers changed"""
	from transformers.quantizers.quantizers_utils import should_convert_module
	n = 0
	with torch.no_grad():
		for aName, aM in aModel.named_modules():
			if type(aM) is torch.nn.Linear and should_convert_module(aName, aSkip):
				aM.weight.copy_(nf4RoundTrip(aM.weight).to(aM.weight.device))
				n += 1
	return n


# ===== Arbitration: the model alone, the adapter only where the model alone does not decide =====
# The decisions of a batch with the same content (the same type, state, question and options, in another order: the
# planner asks a choice in both orders) are judged together: the mean of their probabilities, by option. The model
# alone decides when every order gives the option of that mean and the mean is at least aMinP; else (a near tie, or each
# order its own option: an answer by position) the adapter answers all of them.
def contentOf(aD):
	aO = aD.get("options")
	if isinstance(aO, dict):
		aO = sorted(aO.items())
	return json.dumps([aD.get("type", "choice"), aD.get("state", ""), aD.get("question", ""), aO], ensure_ascii=False, sort_keys=True)


def undecided(aDecisions, aProbs, aMinP):
	"""The indexes (of aDecisions / aProbs, None = not a decision) the model alone does not decide"""
	aGroups = {}
	for i, d in enumerate(aDecisions):
		if d is not None and isinstance(aProbs[i], dict) and aProbs[i]:
			aGroups.setdefault(contentOf(d), []).append(i)
	aOut = []
	for aIdx in aGroups.values():
		aKeys = list(aProbs[aIdx[0]].keys())
		aMean = {k: sum(float(aProbs[i].get(k, 0.0)) for i in aIdx) / len(aIdx) for k in aKeys}
		aBest = max(aMean, key=aMean.get)
		aSame = all(max(aProbs[i], key=aProbs[i].get) == aBest for i in aIdx)
		if not aSame or aMean[aBest] < aMinP:
			aOut += aIdx
	return sorted(aOut)
