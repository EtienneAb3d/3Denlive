#!/usr/bin/env python3
"""
Training of a LoRA adapter of the closed decisions of the AI assistant (Jevify format) for Qwen3-VL-2B-Instruct
quantized in 4 bits as the application loads it (bitsandbytes nf4, double quantization, compute in bf16, the vision
encoder and the output layer in bf16: assistant_chat.py --quant 4), on the data of make_dataset.py.

    python train_lora.py --data assistant_train_data --out assistant_train_data/adapters/<name> [--fold 0|1|2|none] ...

- Every linear layer adapted (--targets all: the 28 layers of the language model, attention and MLP, the 24 blocks of
  the vision encoder, its merger and the deepstack mergers; the output layer lm_head excepted), rank --r, --alpha.
- What is learned is what the application reads: the probabilities of the allowed answers at the cue (log-softmax over
  the vocabulary, the logits of the answers / the temperature of the readout, renormalized over them), against the
  probabilities expected (the teachers: make_dataset.py), by a soft cross-entropy; each choice read in two orders (a
  random order and its reverse) in the same pass: the position of an option must weigh nothing.
- The prompts sharing their start (the screenshot, the state) are read in one row, as the script reads a batch (jev.py).
- Schedule: linear warm-up over --warmup (0.5 = the first half of the training), then cosine down to 0; AdamW.
- --fold k: the cases of the fold k of the plans bench left out of the training and used to measure it (an adapter
  measured on the real bench only on cases whose decisions it never learned); none: every fold learned. The held-out and
  help benches are never learned ("test", measured at the end).
- At the end (and every --eval-every steps): the measures of lora_eval.py on the validation samples, the model alone and with
  the adapter (eval.json in --out); the adapter (assistant_lora.save()) and train.json (settings, losses, measures).
"""
import argparse
import json
import math
import os
import random
import sys
import time

HERE = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.abspath(os.path.join(HERE, "..", "..", ".."))
sys.path.insert(0, HERE)
sys.path.insert(0, os.path.join(ROOT, "src", "com", "cubaix", "TDenlive", "res", "ai"))
os.environ.setdefault("HF_HUB_OFFLINE", "1")
os.environ.setdefault("TRANSFORMERS_OFFLINE", "1")
os.environ.setdefault("USE_HUB_KERNELS", "0")
os.environ.setdefault("PYTORCH_CUDA_ALLOC_CONF", "expandable_segments:True")


def loadSamples(aData, aMinWeight=0.0, aFile="decisions_ideal.jsonl"):
	"""The samples with a target of aFile: decisions_ideal.jsonl (ideal.py: the teachers calibrated, corrected by the
	truth of the plans expected) or decisions.jsonl (make_dataset.py: the teachers as they are)"""
	aOut = []
	for l in open(os.path.join(aData, aFile), encoding="utf-8"):
		x = json.loads(l)
		if not x.get("target") or not x.get("image") or x.get("teacher_weight", 0) < aMinWeight:
			continue
		x["image"] = os.path.join(aData, x["image"])
		aOut.append(x)
	return aOut


def split(aSamples, aFold):
	"""(train, validation, test): the fold aFold of the plans bench out of the training (validation), the held-out and
	help benches never learned (test)"""
	aTrain, aVal, aTest = [], [], []
	for x in aSamples:
		if x["split"] == "test":
			aTest.append(x)
		elif aFold is not None and aFold in x.get("folds", []):
			# A decision seen in a case of the fold (and maybe in others): never learned by this adapter
			(aVal if x["split"] == "fold" + str(aFold) else []).append(x)
		else:
			aTrain.append(x)
	return aTrain, aVal, aTest


def byHash(aSamples, aSeed):
	"""The samples in an order fixed by their key (not by the list they come from): a part of them taken from two files
	of targets is the same decisions"""
	import hashlib
	return sorted(aSamples, key=lambda x: hashlib.sha1(("%d|%s" % (aSeed, x["key"])).encode()).hexdigest())


def loadModel(aModelDir, aQuant, aDevice, aDtype):
	import re
	import torch
	from transformers import Qwen3VLForConditionalGeneration, BitsAndBytesConfig, AutoConfig
	aKw = {}
	if aQuant == 4:
		# As assistant_chat.py --quant 4: everything but the language model kept in bf16 (read from the structure of the
		# model), and the output layer
		aSkip = ["lm_head"]
		with torch.device("meta"):
			aMeta = Qwen3VLForConditionalGeneration._from_config(AutoConfig.from_pretrained(aModelDir))
		aSkip += [re.escape("model." + n) for n, _ in aMeta.model.named_children() if n not in ("language_model", "text_model")]
		del aMeta
		aKw["quantization_config"] = BitsAndBytesConfig(load_in_4bit=True, bnb_4bit_quant_type="nf4",
			bnb_4bit_compute_dtype=torch.bfloat16, bnb_4bit_use_double_quant=True, llm_int8_skip_modules=aSkip)
		aKw["device_map"] = {"": 0}
	aModel = Qwen3VLForConditionalGeneration.from_pretrained(aModelDir, dtype=aDtype, **aKw)
	if not aQuant:
		aModel.to(aDevice)
	return aModel


def main():
	aP = argparse.ArgumentParser()
	aP.add_argument("--data", default=os.path.join(ROOT, "assistant_train_data"))
	aP.add_argument("--out", required=True)
	aP.add_argument("--model", default=os.path.expanduser("~/3Denlive/Models/Qwen3-VL-2B-Instruct"))
	aP.add_argument("--quant", type=int, default=4)
	aP.add_argument("--device", default="cuda")
	aP.add_argument("--fold", default="0", help="0, 1, 2 or none")
	aP.add_argument("--decisions", default=os.environ.get("LORA_DECISIONS", "decisions_ideal.jsonl"),
		help="the targets learned: decisions_ideal.jsonl (ideal.py) or decisions.jsonl (the teachers as they are)")
	aP.add_argument("--eval-decisions", default=None, help="the targets of the measures (default: --decisions)")
	aP.add_argument("--targets", default="all")
	aP.add_argument("--r", type=int, default=16)
	aP.add_argument("--alpha", type=float, default=32)
	aP.add_argument("--dropout", type=float, default=0.05)
	aP.add_argument("--lr", type=float, default=2e-4)
	aP.add_argument("--epochs", type=float, default=2.0, help="duration: passes over the training samples")
	aP.add_argument("--warmup", type=float, default=0.5, help="part of the steps in linear warm-up")
	aP.add_argument("--batch", type=int, default=16, help="samples per step of the optimizer (each choice in two orders)")
	aP.add_argument("--pack-tokens", type=int, default=4800, help="at most this many tokens in a row (the prompts of one screenshot)")
	aP.add_argument("--hard-weight", type=float, default=2.0, help="weight of the samples where the student differs from the teachers")
	aP.add_argument("--min-weight", type=float, default=0.5, help="the samples whose teachers weigh less are left out")
	aP.add_argument("--max-train", type=int, default=0, help="at most this many training samples (0: all), for the trials")
	aP.add_argument("--max-val", type=int, default=1500)
	aP.add_argument("--max-test", type=int, default=1500)
	aP.add_argument("--eval-every", type=int, default=0)
	aP.add_argument("--no-test", action="store_true")
	aP.add_argument("--seed", type=int, default=0)
	aP.add_argument("--grad-ckpt", type=int, default=1)
	aP.add_argument("--group", type=int, default=1, help="1: the samples of a screenshot together in a batch")
	aArgs = aP.parse_args()

	import torch
	import assistant_lora as Lora
	import jev
	import lora_eval as Ev

	random.seed(aArgs.seed)
	torch.manual_seed(aArgs.seed)
	aFold = None if aArgs.fold == "none" else int(aArgs.fold)
	aArgs.eval_decisions = aArgs.eval_decisions or aArgs.decisions
	aTrain, aVal, aTest = split(loadSamples(aArgs.data, aArgs.min_weight, aArgs.decisions), aFold)
	if aArgs.eval_decisions != aArgs.decisions:
		_, aVal, aTest = split(loadSamples(aArgs.data, aArgs.min_weight, aArgs.eval_decisions), aFold)
	aRng = random.Random(aArgs.seed)
	if aArgs.max_train and len(aTrain) > aArgs.max_train:
		aTrain = byHash(aTrain, aArgs.seed)[:aArgs.max_train]
	# The samples measured: the same whatever the training and the file of the targets (an order by their key), so that
	# the trials compare
	aVal = byHash(aVal, aArgs.seed + 1)[:aArgs.max_val]
	aTest = byHash(aTest, aArgs.seed + 1)[:aArgs.max_test]
	print("samples: train %d, validation %d, test %d; targets %s, measured on %s" % (len(aTrain), len(aVal), len(aTest),
		aArgs.decisions, aArgs.eval_decisions), flush=True)

	aDevice = torch.device(aArgs.device if aArgs.device != "cuda" or torch.cuda.is_available() else "cpu")
	aDtype = torch.bfloat16 if aDevice.type == "cuda" else torch.float32
	t0 = time.time()
	aModel = loadModel(aArgs.model, aArgs.quant if aDevice.type == "cuda" else 0, aDevice, aDtype)
	for p in aModel.parameters():
		p.requires_grad_(False)
	aPrompts = jev.Prompts(aArgs.model)
	aNames = Lora.targets(aModel, aArgs.targets)
	aLayers = Lora.wrap(aModel, aNames, aArgs.r, aArgs.alpha, aArgs.dropout, torch.float32)
	aParams = list(Lora.parameters(aLayers))
	print("model loaded in %.0f s; %d layers adapted, %.1f M parameters trained" % (time.time() - t0, len(aLayers),
		sum(p.numel() for p in aParams) / 1e6), flush=True)
	if aArgs.grad_ckpt:
		aModel.gradient_checkpointing_enable(gradient_checkpointing_kwargs={"use_reentrant": False})
	aModel.config.use_cache = False

	aOut = os.path.abspath(aArgs.out)
	os.makedirs(aOut, exist_ok=True)
	aLog = {"args": vars(aArgs), "train": len(aTrain), "validation": len(aVal), "test": len(aTest), "steps": [], "evals": []}

	def measure(aTag, aStep):
		aModel.eval()
		aR = {"step": aStep, "tag": aTag}
		for aName, aSet in (("validation", aVal), ("test", [] if aArgs.no_test else aTest)):
			if not aSet:
				continue
			# The model alone measured once for these samples (the same for every adapter of the trials): cached
			import hashlib
			aKey = hashlib.sha1(json.dumps([os.path.basename(aArgs.model.rstrip("/")), aArgs.quant, [x["key"] for x in aSet]]).encode()).hexdigest()[:16]
			aCache = os.path.join(os.path.abspath(aArgs.data), "adapters", "base_eval", aKey + ".json")
			aBase = json.load(open(aCache, encoding="utf-8")) if os.path.exists(aCache) else None
			if aBase is not None and len(aBase) == len(aSet):
				aRes = Ev.evaluate(aModel, aPrompts, aSet, aDevice, aArgs.pack_tokens, Lora, ("lora",))
				for o, b in zip(aRes, aBase):
					o["base"] = b
			else:
				aRes = Ev.evaluate(aModel, aPrompts, aSet, aDevice, aArgs.pack_tokens, Lora)
				os.makedirs(os.path.dirname(aCache), exist_ok=True)
				json.dump([o["base"] for o in aRes], open(aCache + ".tmp", "w"))
				os.replace(aCache + ".tmp", aCache)
			aR[aName] = Ev.summary(aRes)
			json.dump(aRes, open(os.path.join(aOut, "eval_" + aName + ("_" + aTag if aTag else "") + ".json"), "w"), ensure_ascii=False)
			print("  %s %s: %s" % (aTag, aName, json.dumps(aR[aName])), flush=True)
		aLog["evals"].append(aR)
		aModel.train()
		return aR

	# The steps: the duration in passes over the training samples
	aTotal = max(1, int(math.ceil(aArgs.epochs * len(aTrain) / aArgs.batch)))
	aWarm = int(aTotal * aArgs.warmup)
	aOpt = torch.optim.AdamW(aParams, lr=aArgs.lr, weight_decay=0.0, betas=(0.9, 0.999))

	def lrAt(aStep):
		if aStep < aWarm:
			return aArgs.lr * (aStep + 1) / aWarm
		k = (aStep - aWarm) / max(1, aTotal - aWarm)
		return aArgs.lr * 0.5 * (1 + math.cos(math.pi * k))

	print("steps %d (warm-up %d), batch %d samples, lr %g, %.2f passes" % (aTotal, aWarm, aArgs.batch, aArgs.lr, aArgs.epochs), flush=True)
	aModel.train()
	Lora.STATE.on = True

	def batches():
		"""The training samples in batches, each sample with its orders, endlessly (a new shuffle at each pass). --group:
		the samples of the same screenshot together in a batch, by chunks of at most half a batch (their start, the image
		above all, read once in a pack: several times faster; a batch still holds two screenshots at least), the chunks
		in a random order"""
		while True:
			aL = list(aTrain)
			aRng.shuffle(aL)
			if aArgs.group:
				aG = {}
				for x in aL:
					aG.setdefault(x["image"], []).append(x)
				aChunk = max(1, aArgs.batch // 2)
				aG = [g[i:i + aChunk] for g in aG.values() for i in range(0, len(g), aChunk)]
				aRng.shuffle(aG)
				aL = [x for g in aG for x in g]
			for i in range(0, len(aL) - aArgs.batch + 1, aArgs.batch):
				yield aL[i:i + aArgs.batch]

	aIt = batches()
	aStepT = time.time()
	aEma = None
	for aStep in range(aTotal):
		aBatch = next(aIt)
		aEntries = []
		for x in aBatch:
			w = 1.0
			if x.get("hard"):
				w *= aArgs.hard_weight
			aOrds = jev.orders(x, aRng)
			for aOrd in aOrds:
				aText, aCands, aKeys, aTemp = aPrompts.build(x["type"], x["state"], x["question"], jev.optionsFor(x, aOrd), x["image"])
				aTarget = torch.tensor([float(x["target"].get(k, 0.0)) for k in aKeys])
				aTarget = aTarget / aTarget.sum()
				aEntries.append((x["image"], aText, aCands, aKeys, aTemp, (aTarget, w / len(aOrds)), x["image"]))
		aPacks = jev.packs(aPrompts, aEntries, aArgs.pack_tokens)
		aWsum = sum(e[5][1] for e in aEntries)
		aLoss = 0.0
		try:
			for aPk in aPacks:
				aLps = jev.forward(aModel, aPrompts, aPk, aDevice)
				aL = 0
				for (e, _), aLp in zip(aPk.items, aLps):
					aTarget, w = e[5]
					aL = aL - w * (aTarget.to(aLp.device) * aLp).sum()
				aL = aL / aWsum
				aL.backward()
				aLoss += float(aL.detach())
		except torch.OutOfMemoryError:
			# A pack too long for the card: the step dropped (its gradients partial), the packs made shorter from now on
			aOpt.zero_grad(set_to_none=True)
			aL = aLps = None
			torch.cuda.empty_cache()
			aArgs.pack_tokens = max(2400, int(aArgs.pack_tokens * 0.75))
			aLog.setdefault("oom_steps", []).append(aStep)
			print("step %d: out of memory, dropped; packs of at most %d tokens from now on" % (aStep + 1, aArgs.pack_tokens), flush=True)
			continue
		for g in aOpt.param_groups:
			g["lr"] = lrAt(aStep)
		torch.nn.utils.clip_grad_norm_(aParams, 1.0)
		aOpt.step()
		aOpt.zero_grad(set_to_none=True)
		aEma = aLoss if aEma is None else 0.95 * aEma + 0.05 * aLoss
		aLog["steps"].append({"step": aStep, "loss": round(aLoss, 5), "lr": lrAt(aStep), "packs": len(aPacks)})
		if aStep % 10 == 0 or aStep == aTotal - 1:
			aEl = time.time() - aStepT
			print("step %d/%d loss %.4f (ema %.4f) lr %.2e, %.2f s a step, %.0f min left" % (aStep + 1, aTotal, aLoss, aEma,
				lrAt(aStep), aEl / (aStep + 1), aEl / (aStep + 1) * (aTotal - aStep - 1) / 60), flush=True)
		if aArgs.eval_every and (aStep + 1) % aArgs.eval_every == 0 and aStep + 1 < aTotal:
			measure("step%d" % (aStep + 1), aStep + 1)
	aLog["seconds"] = round(time.time() - aStepT)
	Lora.save(aLayers, aOut, {"r": aArgs.r, "alpha": aArgs.alpha, "dropout": aArgs.dropout, "base": os.path.basename(aArgs.model.rstrip("/")),
		"quant": aArgs.quant, "targets_spec": aArgs.targets, "fold": aArgs.fold, "lr": aArgs.lr, "epochs": aArgs.epochs,
		"warmup": aArgs.warmup, "batch": aArgs.batch, "train_samples": len(aTrain), "data": os.path.abspath(aArgs.data),
		"decisions": aArgs.decisions})
	measure("", aTotal)
	json.dump(aLog, open(os.path.join(aOut, "train.json"), "w"), indent=1, ensure_ascii=False)
	print("done in %.0f min: %s" % ((time.time() - t0) / 60, aOut), flush=True)


if __name__ == "__main__":
	main()
