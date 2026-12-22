#!/usr/bin/env python3
"""
The training data of the decisions of the AI assistant (Jevify format: screenshot + prompt + the probabilities expected
over the allowed answers), from the logs of the real benches (log/real/<tag>/<bench>/<case>.Assistant.log).

    tools/assistant_bench/lora/make_dataset.py [--out assistant_train_data] [--teacher-scores <file>...]

Each closed decision logged (state, question, options, image, the probabilities the model gave) is a sample, the same
decision asked in both orders of its options (or by several models, or several versions of the code with the same
state) being ONE sample (contentKey()). Its expected answer is the weighted mean of what the TEACHERS answered
(TEACHERS: the models measured best on the real benches, by family, whatever the version of the code), each answer
counted half when its case failed; the decisions no teacher saw (those of the smaller models: their own splits and
states, the ones the student meets) get their expected answer from teacher_scores.jsonl (score_teacher.py: the teacher
run offline on them, both orders).

Images: the exact copy when the log names one (2.0.168, IMAGES:), else the screenshot of the case before the request
(<case>_before.png, the window cropped as the assistant copies it) for the first screenshot of the request, the screen
after the request (<case>_after.png) for the later ones (after a task of a request of several: approximate). The checks
of an effect (WITHOUT / WITH image) are left out (no image to give them).

Splits: the cases of the plans bench in FOLDS folds (by category, round robin), so that an adapter is measured on cases
whose decisions it never learned; the cases of the held-out and help benches are "test" (never learned); those of the
training bench (cases_train.json, make_train_cases.py: their own projects and files) "train" (always learned).

Output (--out, gitignored): decisions.jsonl (one line per sample), images/, folds.json, stats.json, README.md.
"""
import argparse
import collections
import glob
import hashlib
import json
import os
import re
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import decision_logs as dl

ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), "..", "..", ".."))
BENCH = os.path.join(ROOT, "tools", "assistant_bench")
FOLDS = 3
# Longest side of the image given to the model (IMAGE_SIDE of assistant_chat.py): the images are stored at that size,
# thumbnail() of PIL as the script does (the same pixels: a second thumbnail at that size changes nothing)
IMAGE_SIDE = 1280
# The window in the virtual screen of the benches (1920 x 1080, the window 40 px less high): what the assistant copies
WINDOW = (0, 0, 1920, 1040)

# The teachers: weight of their answers, by family of model (the first matching pattern). The weights follow the real
# benches (MODELS.md): Qwen3-VL-4B 4 bits 108 / 117 plans on 2.0.167; Gemma 4 E4B bf16 and Bonsai 103; the older runs of
# the 4B bf16, of Gemma E4B 4 bits, of the GGUF Q4 and of the 8B 4 bits measured against the 4B 4 bits of their version
TEACHERS = [
	# Qwen3-VL-4B Q8_0 served by llama.cpp (2.0.172: 107 / 117 plans, the best measured), the teacher of the training bench
	(r"^qwen3vl4b_q8", 1.0),
	(r"^qwen3vl4b_4bit", 1.0),
	(r"^qwen3vl4b_bf16", 1.0),
	(r"^gemma4e4b_bf16", 0.8),
	(r"^bonsai27b", 0.8),
	(r"^gemma4e4b_4bit", 0.7),
	(r"^qwen3vl4b_q4_gguf", 0.7),
	# The bench of the tutorials (2.0.181): Gemma 4 E4B Q4_0 and Qwen3-VL-4B Q4_K_M 46 / 50 steps (the 4B Q8_0 50)
	(r"^gemma4e4b_q4_0", 0.8),
	(r"^qwen3vl4b_q4km", 0.8),
	(r"^qwen3vl8b_4bit", 0.6),
]
# The models whose prompts are left out: their splits are not tasks (SmolVLM2: 1 to 13 plans of 117, Qwen3.5-0.8B: 39),
# their states are not those the student meets
SKIP = [r"^smolvlm2", r"^qwen35_08b", r"^_aborted"]
# The student (its observations kept apart: hard cases = where it differs from the teachers)
STUDENT = r"^qwen3vl2b_"
FAILED_FACTOR = 0.5


def teacherWeight(aTag):
	for r, w in TEACHERS:
		if re.search(r, aTag):
			return w
	return 0.0


def versionOf(aTag):
	m = re.search(r"_v(\d+)$", aTag)
	return "2.0." + m.group(1) if m else "2.0.148"


def results():
	"""(tag, bench, case) -> result of the real bench"""
	aR = {}
	for f in glob.glob(os.path.join(ROOT, "log", "real", "*", "*", "results.jsonl")):
		aT, aB = f.split(os.sep)[-3], f.split(os.sep)[-2]
		for l in open(f, encoding="utf-8"):
			if l.strip():
				try:
					x = json.loads(l)
					aR[(aT, aB, x["id"])] = x
				except Exception:
					pass
	return aR


def foldsTutos():
	"""The splits since 2.0.181, the bench being the tutorials: their steps in FOLDS folds by SERIES (round robin over the
	series of tutos.json, a series whole in one fold: its steps chain), each variant of a step in another language
	(tutos_train, make_tuto_train.py) in the fold of its step; the questions (help) "test"; the cases of the benches before
	the tutorials (plans, held-out, the training bench: other worlds, other requests) "train" (always learned)"""
	aT = json.load(open(os.path.join(BENCH, "tutos", "tutos.json"), encoding="utf-8"))
	aF = {}
	aStep = {}
	for k, g in enumerate(aT["groups"]):
		for c in g["cases"]:
			aStep[c] = k % FOLDS
			aF["tutos/" + c] = k % FOLDS
	aTr = os.path.join(BENCH, "tutos", "tutos_train.json")
	if os.path.exists(aTr):
		for c in json.load(open(aTr, encoding="utf-8"))["cases"]:
			if c.get("variantOf") in aStep:
				aF["tutos_train/" + c["id"]] = aStep[c["variantOf"]]
	for c in json.load(open(os.path.join(BENCH, "help_cases.json"), encoding="utf-8"))["cases"]:
		aF["help/" + c["id"]] = "test"
	for aB, aFile in (("plans", "cases.json"), ("heldout", "cases_heldout.json"), ("train", "cases_train.json")):
		if os.path.exists(os.path.join(BENCH, aFile)):
			for c in json.load(open(os.path.join(BENCH, aFile), encoding="utf-8"))["cases"]:
				aF[aB + "/" + c["id"]] = "train"
	return aF


def folds():
	"""case id -> fold (plans bench, by category round robin), the other benches -> "test" """
	aCases = json.load(open(os.path.join(BENCH, "cases.json"), encoding="utf-8"))["cases"]
	aByCat = collections.defaultdict(list)
	for c in aCases:
		aByCat[c.get("cat", "")].append(c["id"])
	aF = {}
	k = 0
	for aCat in sorted(aByCat):
		for i in sorted(aByCat[aCat]):
			aF["plans/" + i] = k % FOLDS
			k += 1
	for aB, aFile in (("heldout", "cases_heldout.json"), ("help", "help_cases.json")):
		for c in json.load(open(os.path.join(BENCH, aFile), encoding="utf-8"))["cases"]:
			aF[aB + "/" + c["id"]] = "test"
	# The training bench (cases_train.json, lora/make_train_cases.py): always learned, never measured
	aTrain = os.path.join(BENCH, "cases_train.json")
	if os.path.exists(aTrain):
		for c in json.load(open(aTrain, encoding="utf-8"))["cases"]:
			aF["train/" + c["id"]] = "train"
	return aF


class Images:
	"""The images of the samples, stored once (by the hash of their pixels) at the size the model reads"""

	def __init__(self, aOut):
		self.dir = os.path.join(aOut, "images")
		os.makedirs(self.dir, exist_ok=True)
		self.done = {}

	def store(self, aSrc, aCrop):
		aK = (aSrc, aCrop)
		if aK in self.done:
			return self.done[aK]
		from PIL import Image
		try:
			aI = Image.open(aSrc).convert("RGB")
		except Exception:
			self.done[aK] = None
			return None
		if aCrop and aI.size == (1920, 1080):
			aI = aI.crop(WINDOW)
		aI.thumbnail((IMAGE_SIDE, IMAGE_SIDE))
		aH = hashlib.sha1(aI.tobytes()).hexdigest()[:16]
		aName = "images/" + aH + ".png"
		aPath = os.path.join(self.dir, aH + ".png")
		if not os.path.exists(aPath):
			aI.save(aPath)
		self.done[aK] = aName
		return aName


def normProbs(p):
	s = sum(max(0.0, float(v)) for v in p.values())
	return {k: max(0.0, float(v)) / s for k, v in p.items()} if s > 0 else None


def main():
	aP = argparse.ArgumentParser()
	aP.add_argument("--out", default=os.path.join(ROOT, "assistant_train_data"))
	aP.add_argument("--teacher-scores", nargs="*", default=None, help="teacher_scores.jsonl files (default: those of --out)")
	aP.add_argument("--folds-on", default=os.environ.get("LORA_FOLDS_ON", "plans"), help="plans (before 2.0.181) or tutos (the tutorials: foldsTutos())")
	aP.add_argument("--old-max", type=int, default=int(os.environ.get("LORA_OLD_MAX", "0")),
		help="with --folds-on tutos: at most this many samples seen only in the benches before the tutorials (the student's hard ones first, then by hash; 0 = all)")
	aArgs = aP.parse_args()
	aOut = os.path.abspath(aArgs.out)
	os.makedirs(aOut, exist_ok=True)
	aRes = results()
	aFolds = foldsTutos() if aArgs.folds_on == "tutos" else folds()
	aImgs = Images(aOut)
	aLogs = sorted(glob.glob(os.path.join(ROOT, "log", "real", "*", "*", "*.Assistant.log")))
	aLogs = [p for p in aLogs if not any(re.search(r, p.split(os.sep)[-3]) for r in SKIP)]
	print(len(aLogs), "logs", flush=True)
	aSamples = {}
	aBefore = {}
	aStats = collections.Counter()
	for p in aLogs:
		aTag, aBench = p.split(os.sep)[-3], p.split(os.sep)[-2]
		aCase = os.path.basename(p).split(".")[0]
		aDir = os.path.dirname(p)
		aR = aRes.get((aTag, aBench, aCase), {})
		aPass = bool(aR.get("pass"))
		aW = teacherWeight(aTag)
		aStudent = bool(re.search(STUDENT, aTag))
		aCaseId = aBench + "/" + aCase
		# Index of the screenshot in the request (0 = the first one, taken at the start of the request)
		aCur, aIdx = None, -1
		for d in dl.decisions(p):
			if not dl.hasScreen(d):
				aStats["left out (no screenshot: the model loaded, a check of an effect)"] += 1
				continue
			if d["image"] != aCur:
				aCur = d["image"]
				aIdx += 1
			aProbs = normProbs(d["probs"])
			aItems = dl.optionItems(d)
			if not aProbs or set(aProbs) != set(k for k, _ in aItems):
				aStats["left out (probabilities not of its options)"] += 1
				continue
			k = dl.contentKey(d)
			s = aSamples.get(k)
			if s is None:
				s = aSamples[k] = {"key": k, "type": d["type"], "state": d["state"], "question": d["question"],
					"options": [list(x) for x in aItems], "cases": set(), "tags": set(), "obs": [], "img": None, "imgRank": (99,)}
			s["cases"].add(aCaseId)
			s["tags"].add(aTag)
			s["obs"].append({"tag": aTag, "w": aW, "pass": aPass, "student": aStudent, "order": [x[0] for x in aItems], "p": aProbs})
			# The image: exact > the screenshot before the request (index 0, the same window for every run of the case:
			# one image per case, that of its best run) > after (later ones, the screen of that run); chosen once all the
			# runs are read (a teacher run of the latest version first)
			if d.get("image_file"):
				aSrc, aRank, aCrop, aKind = os.path.join(aDir, aCase + ".images", d["image_file"]), 0, False, "exact"
			elif aIdx == 0:
				aSrc, aRank, aCrop, aKind = ("before", aCaseId), 1, True, "before"
			else:
				aSrc, aRank, aCrop, aKind = os.path.join(aDir, aCase + "_after.png"), 3, True, "after"
			aRank = (aRank, 0 if aW > 0 else 1, -int(versionOf(aTag).split(".")[-1]))
			if aRank < s["imgRank"]:
				s["imgRank"], s["imgCand"] = aRank, (aSrc, aCrop, aKind)
			if aIdx == 0 and os.path.exists(os.path.join(aDir, aCase + "_before.png")):
				# The best run of the case for its screenshot before the request
				aBR = (0 if aW > 0 else 1, -int(versionOf(aTag).split(".")[-1]), aTag)
				if aCaseId not in aBefore or aBR < aBefore[aCaseId][0]:
					aBefore[aCaseId] = (aBR, os.path.join(aDir, aCase + "_before.png"))
	# The images chosen, stored
	for s in aSamples.values():
		if s.get("imgCand"):
			aSrc, aCrop, aKind = s["imgCand"]
			if isinstance(aSrc, tuple):
				aSrc = aBefore.get(aSrc[1], (None, None))[1]
			aName = aImgs.store(aSrc, aCrop) if aSrc and os.path.exists(aSrc) else None
			if aName:
				s["img"], s["imgKind"] = aName, aKind
	print(len(aSamples), "samples", flush=True)
	# The answers of the teacher run offline (score_teacher.py)
	aScoreFiles = aArgs.teacher_scores if aArgs.teacher_scores is not None else sorted(glob.glob(os.path.join(aOut, "teacher_scores*.jsonl")))
	aOffline = collections.defaultdict(list)
	for f in aScoreFiles:
		for l in open(f, encoding="utf-8"):
			if l.strip():
				x = json.loads(l)
				aOffline[x["key"]].append(x)
	aLines = []
	for s in aSamples.values():
		aKeys = [k for k, _ in s["options"]]
		aAcc = collections.defaultdict(float)
		aTw = 0.0
		aOrders = set()
		aTeachers = set()
		for o in s["obs"]:
			if o["w"] <= 0:
				continue
			w = o["w"] * (1.0 if o["pass"] else FAILED_FACTOR)
			aTw += w
			aOrders.add(tuple(o["order"]))
			aTeachers.add(o["tag"])
			for k in aKeys:
				aAcc[k] += w * o["p"].get(k, 0.0)
		aSrc = "logs"
		for x in aOffline.get(s["key"], []):
			# Each order the teacher answered offline (both orders of a choice: the position of an option weighs nothing)
			for aOrd, aPr in x["orders"]:
				aPr = normProbs(aPr)
				if not aPr:
					continue
				w = float(x.get("weight", 1.0)) / len(x["orders"])
				aTw += w
				aOrders.add(tuple(aOrd))
				aTeachers.add("offline:" + x["model"])
				for k in aKeys:
					aAcc[k] += w * aPr.get(k, 0.0)
				aSrc = "logs+offline" if aSrc == "logs" and any(o["w"] > 0 for o in s["obs"]) else "offline"
		aTarget = {k: aAcc[k] / aTw for k in aKeys} if aTw > 0 else None
		# What the student answered (both orders averaged): where it differs from the teachers = a hard case
		aStu = [o for o in s["obs"] if o["student"]]
		aStuP = None
		if aStu:
			aStuP = {k: sum(o["p"].get(k, 0.0) for o in aStu) / len(aStu) for k in aKeys}
		aCases = sorted(s["cases"])
		aF = sorted(set(str(aFolds.get(c, "other")) for c in aCases))
		if len(aF) > 1 and "train" in aF:
			# Also seen in a case of a fold or of a test bench: kept out of the training as that case
			aF.remove("train")
		if "test" in aF:
			aSplit = "test"
		elif len(aF) == 1:
			aSplit = "fold" + aF[0] if aF[0] not in ("other", "train") else aF[0]
		else:
			aSplit = "multi"
		aObs = collections.defaultdict(lambda: {"n": 0, "p": collections.defaultdict(float), "pass": 0})
		for o in s["obs"]:
			x = aObs[o["tag"]]
			x["n"] += 1
			x["pass"] += 1 if o["pass"] else 0
			for k in aKeys:
				x["p"][k] += o["p"].get(k, 0.0)
		aObsOut = {t: {"n": x["n"], "pass": x["pass"], "p": {k: round(v / x["n"], 5) for k, v in x["p"].items()}} for t, x in aObs.items()}
		aArg = max(aTarget, key=aTarget.get) if aTarget else None
		aHard = bool(aTarget and aStuP and max(aTarget.values()) >= 0.7 and max(aStuP, key=aStuP.get) != aArg)
		aLines.append({"key": s["key"], "type": s["type"], "state": s["state"], "question": s["question"],
			"options": s["options"], "image": s["img"], "image_kind": s.get("imgKind"),
			"target": {k: round(v, 6) for k, v in aTarget.items()} if aTarget else None,
			"target_logits": {k: round(__import__("math").log(max(v, 1e-9)), 4) for k, v in aTarget.items()} if aTarget else None,
			"label": aArg, "target_source": aSrc if aTarget else None, "teacher_weight": round(aTw, 3),
			"teachers": sorted(aTeachers), "teacher_orders": len(aOrders),
			"student": {k: round(v, 5) for k, v in aStuP.items()} if aStuP else None, "hard": aHard,
			"cases": aCases, "folds": [int(f) for f in aF if f.isdigit()], "split": aSplit,
			"versions": sorted(set(versionOf(t) for t in s["tags"])), "observed": aObsOut})
		aStats["samples"] += 1
		aStats["samples with a target"] += 1 if aTarget else 0
		aStats["samples with an image"] += 1 if s["img"] else 0
		aStats["split " + aSplit] += 1
		aStats["type " + s["type"]] += 1
		aStats["hard (the student differs from the teachers)"] += 1 if aHard else 0
		if aTarget:
			aStats["target max >= 0.9"] += 1 if max(aTarget.values()) >= 0.9 else 0
			aStats["target max < 0.6"] += 1 if max(aTarget.values()) < 0.6 else 0
	if aArgs.folds_on == "tutos" and aArgs.old_max > 0:
		# The samples of the benches before the tutorials only (other worlds): a part of them, the hard ones first
		aOld = [x for x in aLines if all(c.split("/")[0] in ("plans", "heldout", "train") for c in x["cases"])]
		if len(aOld) > aArgs.old_max:
			aOld.sort(key=lambda x: (not x["hard"], hashlib.sha1(x["key"].encode("utf-8")).hexdigest()))
			aDrop = set(id(x) for x in aOld[aArgs.old_max:])
			aLines = [x for x in aLines if id(x) not in aDrop]
			aStats["left out (benches before the tutorials, over --old-max)"] = len(aDrop)
	aLines.sort(key=lambda x: (x["split"], x["cases"][0], x["key"]))
	with open(os.path.join(aOut, "decisions.jsonl"), "w", encoding="utf-8") as aF:
		for x in aLines:
			aF.write(json.dumps(x, ensure_ascii=False) + "\n")
	# The decisions without target, to score offline by the teacher (score_teacher.py)
	with open(os.path.join(aOut, "needs_teacher.jsonl"), "w", encoding="utf-8") as aF:
		for x in aLines:
			if x["target"] is None and x["image"]:
				aF.write(json.dumps({"key": x["key"], "type": x["type"], "state": x["state"], "question": x["question"],
					"options": x["options"], "image": x["image"]}, ensure_ascii=False) + "\n")
	json.dump({k: v for k, v in sorted(aFolds.items())}, open(os.path.join(aOut, "folds.json"), "w"), indent=1)
	json.dump(dict(sorted(aStats.items())), open(os.path.join(aOut, "stats.json"), "w"), indent=1, ensure_ascii=False)
	for k, v in sorted(aStats.items()):
		print("  %s: %d" % (k, v))


if __name__ == "__main__":
	main()
