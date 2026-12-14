"""
The prompts of the closed decisions of the AI assistant (Jevify format), built as assistant_chat.py builds them
(decidePrompt(), prepare(), cueFor(), candToken() of a Qwen3-VL model: the same chat template, image tokens, cue and
tokens of the answers; checked by check_prompts.py against the prompts the script itself writes, TDE_DUMP_DECIDE), and
their reading packed as the script reads a batch: the start the prompts share (the screenshot, the state) once, then
each prompt after it in one row, each seeing the shared start and itself only (a 4D mask, explicit M-RoPE positions).
Shared by train_lora.py and eval_lora.py.
"""
import itertools
import json
import os
import string

import torch

CUE = "Answer: "
DECIDE_T = {"choice": 1.0, "score": 1.0, "noul": 1.3}
# Longest side of the image (IMAGE_SIDE of assistant_chat.py)
IMAGE_SIDE = 1280


class Prompts:
	"""The prompts of the decisions for the tokenizer, template and image processor of a Qwen3-VL model"""

	def __init__(self, aModelDir):
		from transformers import AutoTokenizer
		try:
			from transformers import Qwen2VLImageProcessorPil as ImageProcessor
		except ImportError:
			from transformers import Qwen2VLImageProcessor as ImageProcessor
		self.tok = AutoTokenizer.from_pretrained(aModelDir)
		aTemplateFile = os.path.join(aModelDir, "chat_template.json")
		if os.path.exists(aTemplateFile):
			with open(aTemplateFile, encoding="utf-8") as aF:
				self.template = json.load(aF)["chat_template"]
		else:
			self.template = self.tok.chat_template
		self.imageProc = ImageProcessor.from_pretrained(aModelDir)
		self.cueBase = self.tok(CUE, add_special_tokens=False)["input_ids"]
		self.imagePad = self.tok.convert_tokens_to_ids("<|image_pad|>")
		self.idents = []
		for aC in itertools.chain(string.ascii_uppercase, ("".join(p) for p in itertools.product(string.ascii_uppercase, repeat=2))):
			if self.candToken(aC)[1] == 1:
				self.idents.append(aC)
			if len(self.idents) >= 255:
				break
		self.images = {}

	def candToken(self, aCand):
		aIds = self.tok(CUE + aCand, add_special_tokens=False)["input_ids"]
		n = 0
		while n < min(len(self.cueBase), len(aIds)) and self.cueBase[n] == aIds[n]:
			n += 1
		return (aIds[n] if n < len(aIds) else aIds[-1]), len(aIds) - n, n

	def cueFor(self, aCands):
		return self.tok.decode(self.cueBase[:min(self.candToken(c)[2] for c in aCands)])

	def image(self, aPath):
		"""The tensors of an image (cached: the images of the samples are few)"""
		if aPath not in self.images:
			from PIL import Image
			aI = Image.open(aPath).convert("RGB")
			aI.thumbnail((IMAGE_SIDE, IMAGE_SIDE))
			aPix = self.imageProc(images=[aI], return_tensors="pt")
			aN = int(aPix["image_grid_thw"][0].prod()) // (self.imageProc.merge_size ** 2)
			self.images[aPath] = (aPix["pixel_values"], aPix["image_grid_thw"], aN)
			if len(self.images) > 64:
				self.images.pop(next(iter(self.images)))
		return self.images[aPath]

	def build(self, aType, aState, aQuestion, aOptions, aImage):
		"""The prompt of a decision: (text, tokens of its allowed answers, keys of its answers, temperature). aOptions: the
		list of (key, description) in the order asked (choice), the levels (score), None (noul)"""
		aLines = ["Question: " + aQuestion]
		if aType == "noul":
			aLines.append("Allowed answers: yes, no")
			aCands, aKeys = ["yes", "no"], ["1", "0"]
		elif aType == "score":
			aLines.append("Levels (ordered from lowest to highest):")
			aLines += [str(i) + ". " + str(c) for i, c in enumerate(aOptions)]
			aKeys = [str(i) for i in range(len(aOptions))]
			aCands = aKeys
			aLines.append("Allowed answers: " + ", ".join(aKeys))
		else:
			aKeys = [k for k, _ in aOptions]
			aCands = self.idents[:len(aKeys)]
			aLines.append("Options:")
			for aId, (k, aDesc) in zip(aCands, aOptions):
				aLines.append(aId + ". " + k + ((" — " + aDesc) if aDesc and aDesc != k else ""))
			aLines.append("Allowed answers: " + ", ".join(aCands))
		aUser = "State:\n" + aState + "\n\n" + "\n".join(aLines)
		aContent = [{"type": "text", "text": aUser}]
		if aImage:
			aContent = [{"type": "image"}] + aContent
		aText = self.tok.apply_chat_template([{"role": "user", "content": aContent}], chat_template=self.template, tokenize=False,
			add_generation_prompt=True, **({"enable_thinking": False} if self.template and "enable_thinking" in self.template else {}))
		if aImage and "<|image_pad|>" in aText:
			aN = self.image(aImage)[2]
			aText = aText.replace("<|image_pad|>", "<|image_pad|>" * aN, 1)
		return aText + self.cueFor(aCands), [self.candToken(c)[0] for c in aCands], aKeys, DECIDE_T.get(aType, 1.0)

	def ids(self, aText):
		return self.tok([aText], add_special_tokens=False).input_ids[0]


def orders(aSample, aRng, aBoth=True):
	"""The orders of the options read for a sample: a choice in the order logged and in the reverse order (or a random
	order and its reverse: the position of an option must weigh nothing), the others as they are"""
	aO = [tuple(x) for x in aSample["options"]]
	if aSample["type"] != "choice":
		return [aO]
	if aRng is not None:
		aO = list(aO)
		aRng.shuffle(aO)
	aR = list(reversed(aO))
	return [aO, aR] if aBoth and aR != aO else [aO]


def optionsFor(aSample, aOrder):
	if aSample["type"] == "score":
		return [d for _, d in aOrder]
	if aSample["type"] == "noul":
		return None
	return list(aOrder)


class Pack:
	"""Items (prompts) sharing their start, read in one row"""

	def __init__(self, aImage, aPrefix, aItems):
		self.image = aImage
		self.prefix = aPrefix
		self.items = aItems


def packs(aPrompts, aEntries, aMaxTokens):
	"""aEntries: (image, text, cands, keys, temp, payload, group). The prompts of a group (the same image: their start up to
	the image and after it is the same) read in packs of at most aMaxTokens tokens; the shared start of a pack = the common start of its
	prompts (the image always inside it)"""
	aByGroup = {}
	for e in aEntries:
		aByGroup.setdefault(e[6], []).append(e)
	aOut = []
	for aL in aByGroup.values():
		aCur, aCurPre = [], None
		for e in aL:
			aIds = aPrompts.ids(e[1])
			if aCur:
				aPre = commonLen(aCurPre, aIds)
				aNew = aPre + sum(len(i) - aPre for _, i in aCur) + len(aIds) - aPre
				if aNew > aMaxTokens:
					aOut.append(makePack(aCur[0][0][0], aCur))
					aCur, aCurPre = [], None
			aCur.append((e, aIds))
			aCurPre = aIds if aCurPre is None else aCurPre[:commonLen(aCurPre, aIds)]
		if aCur:
			aOut.append(makePack(aCur[0][0][0], aCur))
	return aOut


def commonLen(aA, aB):
	n = min(len(aA), len(aB))
	for i in range(n):
		if aA[i] != aB[i]:
			return i
	return n


def makePack(aImg, aItems):
	aPre = aItems[0][1]
	for _, i in aItems[1:]:
		aPre = aPre[:commonLen(aPre, i)]
	# At least one token of its own for each prompt (its last token gives the logits)
	n = min(len(aPre), min(len(i) for _, i in aItems) - 1)
	return Pack(aImg, aItems[0][1][:n], [(e, i[n:]) for e, i in aItems])


def forward(aModel, aPrompts, aPack, aDevice):
	"""The logits of the allowed answers of each prompt of the pack (log-softmax over the vocabulary): a list of tensors
	(one per item, over its candidates), with gradients when enabled"""
	aPre = list(aPack.prefix)
	aIds = list(aPre)
	aOwners = [-1] * len(aPre)
	aLast = []
	for j, (e, aSuf) in enumerate(aPack.items):
		aIds += aSuf
		aOwners += [j] * len(aSuf)
		aLast.append(len(aIds) - 1)
	aT = torch.tensor(aIds, dtype=torch.long, device=aDevice)
	aO = torch.tensor(aOwners, dtype=torch.long, device=aDevice)
	n = aT.shape[0]
	aCols = torch.arange(n, device=aDevice)
	aMask = ((aO[None, :] == -1) | (aO[None, :] == aO[:, None])) & (aCols[None, :] <= aCols[:, None])
	aKw = {}
	aPreT = aT[:len(aPre)]
	if aPack.image:
		aPix, aGrid, _ = aPrompts.image(aPack.image)
		aPix = aPix.to(aDevice, dtype=aModel.model.visual.patch_embed.proj.weight.dtype)
		aGrid = aGrid.to(aDevice)
		aMmPre = (aPreT == aPrompts.imagePad).to(torch.int32)[None]
		aPos3, aDeltas = aModel.model.get_rope_index(aPreT[None], mm_token_type_ids=aMmPre, image_grid_thw=aGrid)
		aDelta = int(aDeltas.view(-1)[0])
		aMm = (aT == aPrompts.imagePad).to(torch.int32)[None]
		aKw = {"pixel_values": aPix, "image_grid_thw": aGrid, "mm_token_type_ids": aMm}
	else:
		aPos3 = torch.arange(len(aPre), device=aDevice).view(1, 1, -1).expand(3, 1, -1)
		aDelta = 0
	aSufPos = []
	for e, aSuf in aPack.items:
		aSufPos.append(torch.arange(len(aPre) + aDelta, len(aPre) + aDelta + len(aSuf), device=aDevice))
	aPos = torch.cat([aPos3.to(aDevice)] + [p.view(1, 1, -1).expand(3, 1, -1) for p in aSufPos], dim=2)
	aModel.model.rope_deltas = None
	aLog = aModel(input_ids=aT[None], attention_mask=aMask[None, None], position_ids=aPos, use_cache=False,
		logits_to_keep=aLast, **aKw).logits[0]
	aOut = []
	for j, (e, aSuf) in enumerate(aPack.items):
		aLp = torch.log_softmax(aLog[j].float(), -1)
		aCands, aTemp = e[2], e[4]
		aS = aLp[torch.tensor(aCands, device=aLp.device)] / aTemp
		aOut.append(torch.log_softmax(aS, -1))
	return aOut
