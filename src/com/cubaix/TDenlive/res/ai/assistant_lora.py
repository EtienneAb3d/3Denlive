# LoRA adapters of the AI assistant of 3Denlive: low rank matrices added to the linear layers of the model (Hu et al.
# 2021), trained on its closed decisions (tools/assistant_bench/lora/train_lora.py) and applied by assistant_chat.py
# (--lora <folder>), next to which 3Denlive copies this file. No dependency (peft is not in the environment of the
# application): each linear layer chosen (a bitsandbytes 4-bit layer too) is wrapped by LoraLinear, whose output is
# that of the layer + B A x x alpha / r while the adapters are on (STATE.on, switched per request: the decisions with
# them, the generations without them).
#
# An adapter folder: adapter.json ({"r", "alpha", "dropout", "targets": [module names], "base": the model, ...}) and
# adapter.safetensors (<module name>.lora_A: r x in, <module name>.lora_B: out x r).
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
