#!/usr/bin/env python3
"""
The trials of the learning rate and of the duration of the LoRA adapter, then the final adapters, on the cards given
(one training a card at the same time): train_lora.py run for each setting, measured on the validation fold.

    <python of the environment> sweep.py [--data assistant_train_data] [--cards 0,1] [--root <data>/adapters]
        [--lrs 1e-4,2e-4,4e-4] [--epochs 1] [--lr-train 2400] [--durations 0.5,1] [--max-epochs N] [--folds 0,1,2,none]
        [--only lr|duration|final|finish] [-- <other arguments of train_lora.py>]

1. Learning rate: each of --lrs for --epochs passes over --lr-train training samples of the fold 0 (warm-up 50 %; a
   step of 16 samples takes about 35 s on an RTX 3060, the GPU at 99 %: a pass over all of them about 5.5 h); the best
   at an end of the grid: the grid extended that way (x2 or /2) while it improves;
2. duration: the best learning rate for each of --durations passes over ALL the training samples of the fold 0; the
   longest still the best: twice as long, while it improves (twice at most, never beyond --max-epochs: 2026-12-15, 2
   passes +0.9 point over 1 on the validation, 4 passes not worth 10 h of training and finals twice as long); with
   them, --compare: the trial of the best rate trained on the targets of the teachers as they are (decisions.jsonl),
   measured on the same validation as the others (the ideal targets and the truth of ideal.py): what the ideal targets
   bring;
3. final: the best setting for each of --folds (fold k: trained without the cases of the fold k of the plans bench; none:
   every fold), the adapters the real benches use (adapters/final/fold<k>), then finish() (arbitration threshold of each,
   final/cases.json).
The trials are measured on --max-val samples of the validation (the same for all: the model alone measured once,
adapters/base_eval/), the finals on --final-val.
Best = the right answers with the adapter on the clear decisions of the validation (acc_lora), then the cross-entropy.
A setting already trained (its train.json) is not trained again: the sweep goes on where it stopped. Summary: <root>/sweep.json
and the lines "SWEEP ..." of its output.
"""
import argparse
import json
import os
import subprocess
import sys
import time

HERE = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.abspath(os.path.join(HERE, "..", "..", ".."))


def result(aOut):
	"""The measures of a training done (its train.json), None otherwise"""
	try:
		aL = json.load(open(os.path.join(aOut, "train.json"), encoding="utf-8"))
		return {"validation": aL["evals"][-1].get("validation"), "test": aL["evals"][-1].get("test"), "seconds": aL.get("seconds"),
			"steps": len(aL["steps"]), "last_loss": aL["steps"][-1]["loss"] if aL["steps"] else None}
	except Exception:
		return None


def score(r):
	v = (r or {}).get("validation") or {}
	return (v.get("acc_lora", 0.0), -v.get("ce_lora", 99.0))


def runAll(aArgs, aRuns):
	"""aRuns: [(name, [arguments of train_lora.py])]: run on the cards, one at a time on each; their results"""
	aFree = list(aArgs.cards)
	aTodo = [x for x in aRuns if result(os.path.join(aArgs.root, x[0])) is None]
	aRunning = []
	while aTodo or aRunning:
		for aR in list(aRunning):
			if aR["p"].poll() is not None:
				aRunning.remove(aR)
				aFree.append(aR["card"])
				r = result(aR["out"])
				print(time.strftime("%H:%M:%S"), "SWEEP END", aR["name"], "exit", aR["p"].returncode,
					json.dumps((r or {}).get("validation")), flush=True)
		while aTodo and aFree:
			aName, aA = aTodo.pop(0)
			aCard = aFree.pop(0)
			aOut = os.path.join(aArgs.root, aName)
			os.makedirs(aOut, exist_ok=True)
			aEnv = dict(os.environ)
			aEnv["CUDA_DEVICE_ORDER"] = "PCI_BUS_ID"
			aEnv["CUDA_VISIBLE_DEVICES"] = str(aCard)
			aCmd = [sys.executable, "-u", os.path.join(HERE, "train_lora.py"), "--data", aArgs.data, "--out", aOut] + aA + aArgs.extra
			print(time.strftime("%H:%M:%S"), "SWEEP START", aName, "card", aCard, " ".join(aCmd[2:]), flush=True)
			p = subprocess.Popen(aCmd, env=aEnv, stdout=open(os.path.join(aOut, "train.log"), "a"), stderr=subprocess.STDOUT)
			aRunning.append({"p": p, "card": aCard, "name": aName, "out": aOut})
		time.sleep(5)
	return {x[0]: result(os.path.join(aArgs.root, x[0])) for x in aRuns}


def main():
	aP = argparse.ArgumentParser()
	aP.add_argument("--data", default=os.path.join(ROOT, "assistant_train_data"))
	aP.add_argument("--root", default=None)
	aP.add_argument("--cards", default=None, help="default: those of CUDA_VISIBLE_DEVICES, else 0")
	aP.add_argument("--lrs", default="1e-4,2e-4,4e-4")
	aP.add_argument("--epochs", type=float, default=1.0, help="passes of the trials of the learning rate")
	aP.add_argument("--lr-train", type=int, default=2400, help="training samples of the trials of the learning rate (0: all)")
	aP.add_argument("--durations", default="0.5,1", help="passes over all the training samples tried at the best rate")
	aP.add_argument("--max-epochs", type=float, default=0, help="the doubling of the duration never beyond (0: no limit)")
	aP.add_argument("--folds", default="0,1,2,none")
	aP.add_argument("--max-val", type=int, default=1500, help="validation samples of the trials")
	aP.add_argument("--final-val", type=int, default=2000, help="validation samples of the final adapters")
	aP.add_argument("--only", default=None, choices=("lr", "duration", "final", "finish"))
	aP.add_argument("--compare", default="decisions.jsonl", help="targets of the comparison trial ('': none)")
	aP.add_argument("--best", default=None, help="lr,epochs: the setting known best (an earlier sweep): no trial, the final adapters only")
	aP.add_argument("extra", nargs="*")
	aArgs = aP.parse_args()
	aArgs.data = os.path.abspath(aArgs.data)
	aArgs.root = os.path.abspath(aArgs.root or os.path.join(aArgs.data, "adapters"))
	aCards = aArgs.cards or os.environ.get("CUDA_VISIBLE_DEVICES") or "0"
	aArgs.cards = [int(c) for c in aCards.split(",") if c.strip()]
	os.makedirs(aArgs.root, exist_ok=True)
	aSum = {"lr": {}, "duration": {}, "final": {}}
	aSumPath = os.path.join(aArgs.root, "sweep.json")
	if aArgs.only == "finish":
		print(json.dumps(finish(aArgs, aArgs.folds.split(",")))[:300])
		return
	aTrial = ["--fold", "0", "--max-val", str(aArgs.max_val), "--no-test"]
	if aArgs.best:
		# The setting of an earlier sweep (2.0.168: lr 5e-05, 2 passes), the data made again: the final adapters only
		aBestLr, aBestEp = (float(x) for x in aArgs.best.split(","))
		aSum["best"] = {"lr": aBestLr, "epochs": aBestEp, "known": True}
		save_ = lambda: json.dump(aSum, open(aSumPath, "w"), indent=1)
		save_()
		aSum["final"] = runAll(aArgs, [("final/fold" + f, ["--fold", f, "--lr", str(aBestLr), "--epochs", str(aBestEp), "--max-val", str(aArgs.final_val)])
			for f in aArgs.folds.split(",")])
		aSum["cases"] = finish(aArgs, aArgs.folds.split(","))
		save_()
		print("SWEEP DONE (known setting)", aSumPath, flush=True)
		return

	def name(aLr, aEp, aSub=False):
		return "sweep/lr%g_ep%g%s" % (aLr, aEp, ("_n%d" % aArgs.lr_train) if aSub and aArgs.lr_train else "")

	def lrRun(lr):
		return (name(lr, aArgs.epochs, True), aTrial + ["--lr", str(lr), "--epochs", str(aArgs.epochs)]
			+ (["--max-train", str(aArgs.lr_train)] if aArgs.lr_train else []))

	def save():
		json.dump(aSum, open(aSumPath, "w"), indent=1)

	# 1. The learning rate, on a part of the training samples (--lr-train); the best at an end of the grid: the grid
	# extended by a factor 2 that way, while it improves
	aLrs = sorted(float(x) for x in aArgs.lrs.split(","))
	aR = runAll(aArgs, [lrRun(lr) for lr in aLrs])
	if not any(v for v in aR.values()):
		raise SystemExit("SWEEP FAILED: no training ended (see <root>/sweep/*/train.log)")
	for _ in range(3):
		aBestLr = max(aLrs, key=lambda lr: score(aR[lrRun(lr)[0]]))
		if aBestLr not in (aLrs[0], aLrs[-1]):
			break
		lr = aBestLr * (2 if aBestLr == aLrs[-1] else 0.5)
		aR.update(runAll(aArgs, [lrRun(lr)]))
		aLrs = sorted(aLrs + [lr])
		if score(aR[lrRun(lr)[0]]) <= score(aR[lrRun(aBestLr)[0]]):
			break
	aBestLr = max(aLrs, key=lambda lr: score(aR[lrRun(lr)[0]]))
	aSum["lr"] = {k: v for k, v in aR.items()}
	save()
	print("SWEEP BEST LR", aBestLr, json.dumps(score(aR[lrRun(aBestLr)[0]])), flush=True)
	if aArgs.only == "lr":
		return
	# 2. The duration, at that learning rate, on all the training samples; the longest still the best: twice as long,
	# while it improves (at most twice)
	aEps = sorted(float(x) for x in aArgs.durations.split(",") if x.strip())
	aCmp = []
	if aArgs.compare:
		aN, aA = lrRun(aBestLr)
		aCmp = [(aN + "_" + os.path.splitext(aArgs.compare)[0], aA + ["--decisions", aArgs.compare, "--eval-decisions", "decisions_ideal.jsonl"])]
	aR2 = runAll(aArgs, [(name(aBestLr, e), aTrial + ["--lr", str(aBestLr), "--epochs", str(e)]) for e in aEps] + aCmp)
	if aCmp:
		aSum["compare"] = {aCmp[0][0]: aR2.pop(aCmp[0][0]), lrRun(aBestLr)[0]: aR[lrRun(aBestLr)[0]]}
		print("SWEEP COMPARE", json.dumps({k: (v or {}).get("validation") for k, v in aSum["compare"].items()}), flush=True)
	aBestEp = max(aEps, key=lambda e: score(aR2[name(aBestLr, e)]))
	for _ in range(2):
		if aBestEp != max(aEps) or (aArgs.max_epochs and aBestEp * 2 > aArgs.max_epochs):
			break
		e = aBestEp * 2
		aR2.update(runAll(aArgs, [(name(aBestLr, e), aTrial + ["--lr", str(aBestLr), "--epochs", str(e)])]))
		aEps.append(e)
		aBestEp = max(aEps, key=lambda e: score(aR2[name(aBestLr, e)]))
	aSum["duration"] = aR2
	aSum["best"] = {"lr": aBestLr, "epochs": aBestEp}
	save()
	print("SWEEP BEST", json.dumps(aSum["best"]), json.dumps(score(aR2[name(aBestLr, aBestEp)])), flush=True)
	if aArgs.only == "duration":
		return
	# 3. The final adapters, one per fold of the plans bench and one of every fold
	aR3 = runAll(aArgs, [("final/fold" + f, ["--fold", f, "--lr", str(aBestLr), "--epochs", str(aBestEp), "--max-val", str(aArgs.final_val)])
		for f in aArgs.folds.split(",")])
	aSum["final"] = aR3
	aSum["cases"] = finish(aArgs, aArgs.folds.split(","))
	save()
	print("SWEEP DONE", aSumPath, flush=True)


def finish(aArgs, aFolds):
	"""After the final adapters: the threshold of the arbitration of each (the best acc_arbitrate@P of its validation; the
	adapter of every fold: the median of the others) written into its adapter.json ("arb_p", read by assistant_chat.py),
	and final/cases.json = case id of the real benches -> the adapter that never learned its decisions (a case of the
	plans: the adapter without its fold; the held-out and help: the adapter of every fold), REAL_LORA_FOLDS of the jobs"""
	aBest = {}
	for f in aFolds:
		v = ((result(os.path.join(aArgs.root, "final", "fold" + f)) or {}).get("validation")) or {}
		aPs = [(v[k], -float(k.split("@")[1])) for k in v if k.startswith("acc_arbitrate@")]
		if aPs:
			aBest[f] = -max(aPs)[1]
	aKnown = sorted(aBest.values())
	for f in aFolds:
		aDir = os.path.join(aArgs.root, "final", "fold" + f)
		aJ = os.path.join(aDir, "adapter.json")
		if not os.path.exists(aJ):
			continue
		c = json.load(open(aJ, encoding="utf-8"))
		c["arb_p"] = aBest.get(f, aKnown[len(aKnown) // 2] if aKnown else 0.75)
		json.dump(c, open(aJ, "w", encoding="utf-8"), indent=1, ensure_ascii=False)
		print("SWEEP ARBITRATION", "fold" + f, c["arb_p"], flush=True)
	aMap = {}
	# The cases of the bench of now (tutorials, questions) last: their adapter wins over a case of an older bench of the
	# same id (p1 of the tutorials, p1 of nothing else, but the ids of the benches are not unique across them)
	aItems = sorted(json.load(open(os.path.join(aArgs.data, "folds.json"), encoding="utf-8")).items(),
		key=lambda kv: kv[0].split("/")[0] in ("tutos", "tutos_train", "help"))
	for k, v in aItems:
		aId = k.split("/")[-1]
		aF = str(v) if str(v) in aFolds and str(v) != "none" else "none"
		aMap[aId] = os.path.join(aArgs.root, "final", "fold" + aF)
	json.dump(aMap, open(os.path.join(aArgs.root, "final", "cases.json"), "w"), indent=1)
	return aMap


if __name__ == "__main__":
	main()
