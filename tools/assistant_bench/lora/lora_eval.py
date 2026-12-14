"""
Measures of an adapter of the decisions on samples of make_dataset.py, the model alone and with the adapter, each
choice read in both orders (as the planner asks it), and the two ways of using the adapter compared:
- "lora": every decision with the adapter;
- "arbitrate@P": the model alone when it decides (its two orders give the same option and their mean is at least P), the
  adapter otherwise (assistant_lora.undecided(), what assistant_chat.py --lora-mode arbitrate does);
- "compare": both read; when they disagree, the one surer of itself (the mean of its orders the highest).
Right = the option of the mean of the orders is that of the expected probabilities, on the samples whose expected
answer is clear (its probability at least CLEAR). The samples with a truth (ideal.py: the answer the plan expected by the
bench implies) are also measured against it (acc_truth_*), whatever the targets learned.
"""
import json

import torch

import jev

CLEAR = 0.6
ARB_P = (0.6, 0.75, 0.9, 0.95, 0.99)


def evaluate(aModel, aPrompts, aSamples, aDevice, aPackTokens, Lora, aModes=("base", "lora")):
	"""Per sample: its target and, for each mode (adapter off / on), the probabilities of each order read"""
	aEntries = []
	for n, x in enumerate(aSamples):
		for k, aOrd in enumerate(jev.orders(x, None)):
			aText, aCands, aKeys, aTemp = aPrompts.build(x["type"], x["state"], x["question"], jev.optionsFor(x, aOrd), x["image"])
			aEntries.append((x["image"], aText, aCands, aKeys, aTemp, (n, k), x["image"]))
	aPacks = jev.packs(aPrompts, aEntries, aPackTokens)
	aOut = [{"key": x["key"], "type": x["type"], "target": x["target"], "hard": bool(x.get("hard")), "split": x.get("split"),
		"truth": x.get("truth"), "question": x["question"][:120]} for x in aSamples]
	for aMode in aModes:
		for o in aOut:
			o[aMode] = []
		with torch.no_grad(), Lora.enabled(aMode == "lora"):
			for aPk in aPacks:
				aLps = jev.forward(aModel, aPrompts, aPk, aDevice)
				for (e, _), aLp in zip(aPk.items, aLps):
					n, k = e[5]
					aOut[n][aMode].append(dict(zip(e[3], [round(float(v), 6) for v in torch.exp(aLp).tolist()])))
	return aOut


def mean(aList):
	aKeys = list(aList[0].keys())
	return {k: sum(p.get(k, 0.0) for p in aList) / len(aList) for k in aKeys}


def best(p):
	return max(p, key=p.get)


def decided(aList, aP):
	"""The model decides: its orders give the option of their mean, and the mean is at least aP"""
	m = mean(aList)
	b = best(m)
	return all(best(p) == b for p in aList) and m[b] >= aP


def summary(aRes):
	"""The measures of a list of results of evaluate()"""
	aS = {"n": len(aRes)}
	aClear = [o for o in aRes if max(o["target"].values()) >= CLEAR]
	aS["clear"] = len(aClear)
	if not aClear:
		return aS
	aModes = [m for m in ("base", "lora") if m in aClear[0]]

	def right(o, aProbs):
		return best(mean(aProbs)) == best(o["target"])
	for m in aModes:
		aS["acc_" + m] = round(sum(1 for o in aClear if right(o, o[m])) / len(aClear), 4)
		aS["ce_" + m] = round(sum(-sum(o["target"][k] * __import__("math").log(max(1e-9, mean(o[m])[k])) for k in o["target"]) for o in aRes) / len(aRes), 4)
		aCh = [o for o in aRes if len(o[m]) > 1]
		if aCh:
			aS["position_" + m] = round(sum(1 for o in aCh if len(set(best(p) for p in o[m])) > 1) / len(aCh), 4)
		aHard = [o for o in aClear if o.get("hard")]
		if aHard:
			aS["hard_n"] = len(aHard)
			aS["hard_acc_" + m] = round(sum(1 for o in aHard if right(o, o[m])) / len(aHard), 4)
	if "lora" in aModes:
		aS["fixed"] = sum(1 for o in aClear if not right(o, o["base"]) and right(o, o["lora"]))
		aS["broken"] = sum(1 for o in aClear if right(o, o["base"]) and not right(o, o["lora"]))
		for aP in ARB_P:
			aOk = 0
			aBy = 0
			for o in aClear:
				if decided(o["base"], aP):
					aOk += right(o, o["base"])
				else:
					aBy += 1
					aOk += right(o, o["lora"])
			aS["acc_arbitrate@%g" % aP] = round(aOk / len(aClear), 4)
			aS["by_adapter@%g" % aP] = round(aBy / len(aClear), 4)
		aOk = 0
		for o in aClear:
			mb, ml = mean(o["base"]), mean(o["lora"])
			aPick = o["base"] if best(mb) == best(ml) or max(mb.values()) >= max(ml.values()) else o["lora"]
			aOk += right(o, aPick)
		aS["acc_compare"] = round(aOk / len(aClear), 4)
	# Against the truth (the samples that have one): the base, the adapter, the arbitration
	aTr = [o for o in aRes if o.get("truth")]
	if aTr:
		aS["truth_n"] = len(aTr)

		def ok(o, aProbs):
			return best(mean(aProbs)) == o["truth"]
		for m in aModes:
			aS["acc_truth_" + m] = round(sum(1 for o in aTr if ok(o, o[m])) / len(aTr), 4)
		if "lora" in aModes:
			aS["truth_fixed"] = sum(1 for o in aTr if not ok(o, o["base"]) and ok(o, o["lora"]))
			aS["truth_broken"] = sum(1 for o in aTr if ok(o, o["base"]) and not ok(o, o["lora"]))
			for aP in ARB_P:
				aS["acc_truth_arbitrate@%g" % aP] = round(sum(1 for o in aTr if ok(o, o["base"] if decided(o["base"], aP) else o["lora"])) / len(aTr), 4)
	return aS


if __name__ == "__main__":
	import sys
	for f in sys.argv[1:]:
		print(f, json.dumps(summary(json.load(open(f, encoding="utf-8"))), indent=1))
