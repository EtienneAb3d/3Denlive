#!/usr/bin/env python3
"""
The right answer of a decision when the plan expected of its case says it, without any model (the ground truth of the
data of the LoRA adapter: the teachers are not perfect, see make_dataset.py). Conservative: a decision gets a label only
when its kind of question maps onto the steps expected of its case with exactly one possible answer, and the same in
every case it was seen in; else None (its target stays that of the teachers).

    python3 truth.py [--data assistant_train_data]     the coverage and the agreement of the teachers and of the student

Kinds handled (the start of the question):
- "Which action does this Task need": the cases whose expected steps make ONE action (ACTION_OF_STEP);
- "Which effect (processor) does the task need": the one processor added;
- "Which setting does the task change": the one slider set;
- "Which fade is asked": the one fade typed;
- "What change of the 3D object does the task ask": rotate_clip (edit_3d_clip rotate=), spin (edit_3d_model spin=);
- "Around which axis does it turn": axis= of the rotation;
- "Which clip must be changed / gets the fade / must be moved", "Which media must be put on the time lines": the one
  clip or media named by the steps (select_clip name=, add_processor clip=, add_to_timeline name=), the option whose
  name starts with it.
"""
import argparse
import collections
import json
import os
import re

HERE = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.abspath(os.path.join(HERE, "..", "..", ".."))
BENCH = os.path.join(ROOT, "tools", "assistant_bench")
CASE_FILES = {"plans": "cases.json", "heldout": "cases_heldout.json", "train": "cases_train.json",
	"tutos": os.path.join("tutos", "tutos.json"), "tutos_train": os.path.join("tutos", "tutos_train.json")}


def args(aStep):
	"""tool, {key: value} of a step line ("add_processor name=X clip=Y": a value runs up to the next key=)"""
	aTool, _, aRest = aStep.partition(" ")
	aOut = {}
	for m in re.finditer(r"(\w+)=(.*?)(?=\s+\w+=|$)", aRest):
		aOut[m.group(1)] = m.group(2).strip()
	return aTool, aOut


def actionOf(aSteps):
	"""The actions of the planner the expected steps make (a set): each step mapped, the steps that only help (select_*,
	set_time before a cut, the start or the fades typed after a placement) given to the action they serve"""
	aTools = [args(s) for s in aSteps]
	aNames = [t for t, _ in aTools]
	aKeys = [a.get("key", "") for t, a in aTools if t in ("type", "click")]
	aOut = set()
	for t, a in aTools:
		if t in ("save_project", "save_project_as"):
			aOut.add("save_project")
		elif t == "open_project":
			aOut.add("open_project")
		elif t == "add_media":
			aOut.add("add_media")
		elif t == "add_background":
			aOut.add("add_background")
		elif t == "add_color_clip":
			aOut.add("add_color_clip")
		elif t == "add_to_timeline":
			aOut.add("add_to_timeline")
		elif t in ("add_processor", "set_value", "simulate"):
			aOut.add("processor")
		elif t == "build_3d_model":
			aOut.add("build_3d_model")
		elif t in ("edit_3d_clip", "edit_3d_model"):
			aOut.add("edit_3d")
		elif t in ("undo", "redo"):
			aOut.add("undo")
		elif t == "delete_clip":
			aOut.add("delete_clip")
		elif t.startswith("executor") or t.startswith("answer") or t == "rounds:":
			return None
	if "click" in aNames and "CutAtPos" in aKeys:
		aOut.add("cut_clip")
	if "TrashClip" in aKeys:
		aOut.add("delete_clip")
	if any(k in ("MoveClipUp", "MoveClipDown") for k in aKeys):
		aOut.add("move_clip")
	aTime = [k for k in aKeys if k in ("ClipDuration", "ClipEndTime", "ClipShift")]
	aFade = [k for k in aKeys if k in ("ClipFadeIn", "ClipFadeOut")]
	if "add_to_timeline" not in aOut:
		if aTime:
			aOut.add("clip_time")
		if aFade and not aTime and "move_clip" not in aOut:
			aOut.add("fade")
		if "ClipStartTime" in aKeys and not aOut:
			aOut.add("move_clip")
	return aOut


def named(aSteps):
	"""The clips / medias the expected steps name"""
	aOut = set()
	for s in aSteps:
		t, a = args(s)
		if t in ("select_clip", "add_to_timeline", "select_media") and a.get("name"):
			aOut.add(a["name"])
		if t == "add_processor" and a.get("clip"):
			aOut.add(a["clip"])
		if t in ("edit_3d_clip", "edit_3d_model") and (a.get("clip") or a.get("name")):
			aOut.add(a.get("clip") or a.get("name"))
	return aOut


def one(aSet):
	return next(iter(aSet)) if aSet and len(aSet) == 1 else None


def labelFor(aQuestion, aKeys, aSteps):
	"""The right key of a decision for the expected steps of one case, or None"""
	if aSteps is None:
		return None
	q = aQuestion
	t = [args(s) for s in aSteps]

	def pick(aValue):
		return aValue if aValue in aKeys else None

	if q.startswith("Which action does this Task need"):
		a = actionOf(aSteps)
		return pick(one(a)) if a else None
	if q.startswith("Which effect (processor) does the task need"):
		return pick(one({a["name"] for n, a in t if n == "add_processor" and a.get("name")}))
	if q.startswith("Which setting does the task change"):
		return pick(one({a["key"] for n, a in t if n in ("set_value", "simulate") and a.get("key")}))
	if q.startswith("Which fade is asked"):
		return pick(one({a["key"] for n, a in t if n == "type" and a.get("key") in ("ClipFadeIn", "ClipFadeOut")}))
	if q.startswith("What change of the 3D object does the task ask"):
		w = set()
		for n, a in t:
			if n == "edit_3d_clip" and "rotate" in a:
				w.add("rotate_clip")
			if n == "edit_3d_model" and "spin" in a:
				w.add("spin")
		return pick(one(w))
	if q.startswith("Around which axis does it turn"):
		return pick(one({a["axis"] for n, a in t if n == "edit_3d_clip" and a.get("axis")}))
	if q.startswith(("Which clip must be changed", "Which clip gets the fade", "Which clip must be moved",
			"Which media must be put on the time lines")):
		x = one(named(aSteps))
		if not x:
			return None
		aHit = [k for k in aKeys if k == x or k.startswith(x + " (")]
		return aHit[0] if len(aHit) == 1 else None
	return None


def expectedSteps():
	"""<bench>/<case id> -> its expected steps"""
	aOut = {}
	for b, f in CASE_FILES.items():
		if not os.path.exists(os.path.join(BENCH, f)):
			continue
		for c in json.load(open(os.path.join(BENCH, f), encoding="utf-8"))["cases"]:
			if c.get("expect") is not None:
				aOut[b + "/" + c["id"]] = c["expect"]
	return aOut


def label(x, aExpected):
	"""The right key of a sample of decisions.jsonl: the same in every case it was seen in, else None"""
	aKeys = [k for k, _ in x["options"]]
	aL = set()
	for c in x["cases"]:
		l = labelFor(x["question"], aKeys, aExpected.get(c))
		if l is None:
			return None
		aL.add(l)
	return one(aL)


def main():
	aP = argparse.ArgumentParser()
	aP.add_argument("--data", default=os.path.join(ROOT, "assistant_train_data"))
	aArgs = aP.parse_args()
	aExp = expectedSteps()
	aBy = collections.defaultdict(lambda: collections.Counter())
	aN = 0
	for l in open(os.path.join(aArgs.data, "decisions.jsonl"), encoding="utf-8"):
		x = json.loads(l)
		if not x.get("target"):
			continue
		aN += 1
		aL = label(x, aExp)
		k = x["question"][:48]
		c = aBy[k]
		c["seen"] += 1
		if aL is None:
			continue
		c["labeled"] += 1
		aT = max(x["target"], key=x["target"].get)
		c["teacher right"] += aT == aL
		c["teacher sure and wrong"] += aT != aL and x["target"][aT] >= 0.9
		if x.get("student"):
			c["student seen"] += 1
			c["student right"] += max(x["student"], key=x["student"].get) == aL
	aTot = collections.Counter()
	for k, c in sorted(aBy.items(), key=lambda x: -x[1]["labeled"]):
		if c["labeled"]:
			aTot.update(c)
			print("%-50s labeled %4d / %4d, teacher right %5.1f %% (sure and wrong %d), student right %s" % (k, c["labeled"], c["seen"],
				100.0 * c["teacher right"] / c["labeled"], c["teacher sure and wrong"],
				("%5.1f %% of %d" % (100.0 * c["student right"] / c["student seen"], c["student seen"])) if c["student seen"] else "-"))
	print("ALL: labeled %d of %d decisions with a target; teacher right %.1f %% (sure >= 0.9 and wrong: %d); student right %.1f %% of %d" % (
		aTot["labeled"], aN, 100.0 * aTot["teacher right"] / max(1, aTot["labeled"]), aTot["teacher sure and wrong"],
		100.0 * aTot["student right"] / max(1, aTot["student seen"]), aTot["student seen"]))


if __name__ == "__main__":
	main()
