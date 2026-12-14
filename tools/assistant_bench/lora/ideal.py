#!/usr/bin/env python3
"""
The "ideal" expected probabilities of the decisions, from decisions.jsonl (make_dataset.py) into decisions_ideal.jsonl
(the same lines, "target" replaced; train_lora.py --decisions decisions_ideal.jsonl). The teachers are not perfect and
not alike:
1. Their sharpness made the same: a temperature per family of teachers (TEACHERS of make_dataset.py), teacher^(1/T),
   such that on the decisions it saw with Qwen3-VL-4B 4 bits AND answered as it did, its mean entropy is that of the
   reference (the thresholds of the orchestrator were set on its probabilities). Not a fit of KL(reference || teacher):
   it softens every teacher where it disagrees (T 1.1 to 2.7 measured), the opposite of the aim. The target = the
   weighted mean of the calibrated teachers (the same weights as make_dataset.py) and of the offline scores (the
   reference itself).
2. The truth of the plans expected (truth.py), when it says the answer:
   - a decision about a thing (a clip, a media, an effect, a setting, a fade, an axis: "object"): the right answer
     whatever the split of the request; the target set to IDEAL_P on it when the teachers chose another one
     ("corrected"), at least SURE_P on it when they were right but unsure ("sharpened");
   - a decision that depends on the task the split made (the action, the kind of 3D change: "task"), only for the cases
     of one category but "multi": corrected / sharpened when the teachers were unsure (below SURE_P), LEFT OUT when they
     were sure of another answer ("conflict": a sub-task of a split may need that answer; measured: half of these
     disagreements were right for the sub-task).
   The other options keep the shares the teachers gave them.

    python3 ideal.py [--data assistant_train_data]
"""
import argparse
import collections
import json
import math
import os
import re
import sys

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, HERE)
import make_dataset as MD
import truth as TR

REF = r"^qwen3vl4b_4bit"
IDEAL_P = 0.99
SURE_P = 0.95
TASK_KINDS = ("Which action does this Task need", "What change of the 3D object does the task ask")
GRID = [math.exp(math.log(0.25) + i * (math.log(4.0) - math.log(0.25)) / 48) for i in range(49)]


def family(aTag):
	for r, _ in MD.TEACHERS:
		if re.search(r, aTag):
			return r
	return None


def temper(p, aT):
	"""p^(1/T), renormalized"""
	q = {k: max(1e-12, v) ** (1.0 / aT) for k, v in p.items()}
	s = sum(q.values())
	return {k: v / s for k, v in q.items()}


def entropy(p):
	return -sum(v * math.log(v) for v in p.values() if v > 0)


def offlineScores(aData):
	"""key -> the mean of the orders the reference answered offline"""
	import glob
	aOut = {}
	for f in glob.glob(os.path.join(aData, "teacher_scores*.jsonl")):
		for l in open(f, encoding="utf-8"):
			if not l.strip():
				continue
			x = json.loads(l)
			aPs = [MD.normProbs(p) for _, p in x["orders"]]
			aPs = [p for p in aPs if p]
			if aPs:
				aK = set().union(*aPs)
				aOut[x["key"]] = {k: sum(p.get(k, 0.0) for p in aPs) / len(aPs) for k in aK}
	return aOut


def towards(p, aKey, aP):
	"""aP on aKey, the rest shared as in p"""
	aRest = {k: v for k, v in p.items() if k != aKey}
	s = sum(aRest.values())
	aOut = {k: (1 - aP) * (v / s if s > 0 else 1.0 / max(1, len(aRest))) for k, v in aRest.items()}
	aOut[aKey] = aP
	return aOut


def main():
	aP = argparse.ArgumentParser()
	aP.add_argument("--data", default=os.path.join(MD.ROOT, "assistant_train_data"))
	aArgs = aP.parse_args()
	aData = os.path.abspath(aArgs.data)
	aOff = offlineScores(aData)
	aCases = {}
	for b, f in TR.CASE_FILES.items():
		for c in json.load(open(os.path.join(TR.BENCH, f), encoding="utf-8"))["cases"]:
			aCases[b + "/" + c["id"]] = c
	aExp = TR.expectedSteps()
	aRows = [json.loads(l) for l in open(os.path.join(aData, "decisions.jsonl"), encoding="utf-8") if l.strip()]

	# 1. The temperature of each family against the reference, on the decisions both answered
	aPairs = collections.defaultdict(list)
	for x in aRows:
		aRef = [o["p"] for t, o in x["observed"].items() if re.search(REF, t) and o["p"]]
		r = MD.normProbs(aRef[0]) if aRef else (aOff.get(x["key"]))
		if not r:
			continue
		for t, o in x["observed"].items():
			f = family(t)
			q = MD.normProbs(o["p"]) if o["p"] else None
			if f and f != REF and q and max(q, key=q.get) == max(r, key=r.get):
				aPairs[f].append((r, q))
	aTemp = {REF: 1.0}
	for f, aL in aPairs.items():
		aH = sum(entropy(r) for r, _ in aL) / len(aL)
		aBest = min(GRID, key=lambda T: abs(sum(entropy(temper(q, T)) for _, q in aL) / len(aL) - aH))
		aTemp[f] = aBest if len(aL) >= 30 else 1.0
		print("temperature %-22s %.2f (%d decisions answered as the reference; entropy %.3f -> %.3f, reference %.3f)" % (f, aTemp[f], len(aL),
			sum(entropy(q) for _, q in aL) / len(aL), sum(entropy(temper(q, aTemp[f])) for _, q in aL) / len(aL), aH))

	# 2. The targets
	aSt = collections.Counter()
	aOut = open(os.path.join(aData, "decisions_ideal.jsonl.tmp"), "w", encoding="utf-8")
	for x in aRows:
		aKeys = [k for k, _ in x["options"]]
		aAcc = collections.defaultdict(float)
		aW = 0.0
		for t, o in x["observed"].items():
			f = family(t)
			p = MD.normProbs(o["p"]) if o["p"] else None
			if not f or not p:
				continue
			w = MD.teacherWeight(t) * (o["pass"] + MD.FAILED_FACTOR * (o["n"] - o["pass"])) / max(1, o["n"])
			q = temper(p, aTemp.get(f, 1.0))
			aW += w
			for k in aKeys:
				aAcc[k] += w * q.get(k, 0.0)
		if x["key"] in aOff:
			p = MD.normProbs(aOff[x["key"]])
			if p:
				aW += 1.0
				for k in aKeys:
					aAcc[k] += p.get(k, 0.0)
		x["target_teacher"] = x.get("target")
		aT = {k: aAcc[k] / aW for k in aKeys} if aW > 0 else None
		aKind = "teacher" if aT else None
		aTruth = TR.label(x, aExp)
		aTK = None
		if aTruth is not None:
			aTK = "task" if x["question"].startswith(TASK_KINDS) else "object"
			if aTK == "task" and any(aCases.get(c, {}).get("cat") == "multi" for c in x["cases"]):
				aTruth, aTK = None, None
		if aT and aTruth is not None:
			aArg = max(aT, key=aT.get)
			if aArg != aTruth:
				if aTK == "object" or aT[aArg] < SURE_P:
					aT = towards(aT, aTruth, IDEAL_P)
					aKind = "corrected"
				else:
					aT = None
					aKind = "conflict"
			elif aT[aTruth] < SURE_P:
				aT = towards(aT, aTruth, SURE_P)
				aKind = "sharpened"
		x["truth"], x["truth_kind"], x["target_kind"] = aTruth, aTK, aKind
		x["target"] = {k: round(v, 6) for k, v in aT.items()} if aT else None
		x["target_logits"] = {k: round(math.log(max(v, 1e-9)), 4) for k, v in aT.items()} if aT else None
		x["label"] = max(aT, key=aT.get) if aT else None
		if aT and x.get("student"):
			x["hard"] = bool(max(aT.values()) >= 0.7 and max(x["student"], key=x["student"].get) != x["label"])
		aSt["kind " + str(aKind)] += 1
		if aTK:
			aSt["truth " + aTK] += 1
		if aT:
			aSt["target max >= 0.9"] += max(aT.values()) >= 0.9
			aSt["target max < 0.6"] += max(aT.values()) < 0.6
			aSt["hard"] += bool(x.get("hard"))
		aOut.write(json.dumps(x, ensure_ascii=False) + "\n")
	aOut.close()
	os.replace(os.path.join(aData, "decisions_ideal.jsonl.tmp"), os.path.join(aData, "decisions_ideal.jsonl"))
	aSt = dict(sorted(aSt.items()))
	aSt["temperatures"] = aTemp
	json.dump(aSt, open(os.path.join(aData, "ideal_stats.json"), "w"), indent=1)
	print(json.dumps(aSt, indent=1))


if __name__ == "__main__":
	main()
