"""
Reading of the decisions of the AI assistant from its logs (log/Assistant.log of the application, <case>.Assistant.log
of the real benches): each closed decision (Jevify format: state, question, options, image) with the probabilities the
model gave. Shared by make_dataset.py and the evaluations.

A decision is logged in two ways by com.cubaix.TDenlive.ai.Assistant:
- in a batch: "BATCH of N ..." then "ITEMS: <JSON list>" (each decision {"decide": {...}}) and "RESULTS: <JSON list>";
- alone: "DECISION (<type>) in <ms> ms: <question>" then "STATE: <text over several lines>", "OPTIONS: <Java toString of a
  Map or a List, or null>", "IMAGE: <path>" (optional), "PROBABILITIES: <JSON object>"; since 2.0.168 also
  "REQUEST: <the JSON of the decision>" (exact), read first.
Since 2.0.168 the images sent to the model are copied next to the log (-Dtde.assistantImageLog, the real benches:
<case>.images/<sha1>.png) and each section that names one ends with "IMAGES: <path>=<file> ..." (the exact image).
"""
import json
import os
import re

SECTION_RE = re.compile(r"^===== (\d\d:\d\d:\d\d\.\d{3}) (.*)$")

# The levels of the score decisions of the planner (AssistantPlanner.processorSteps(): "How much does the task change
# it?"), whose lone log prints them as a Java list (their levels hold commas)
LEVELS = [["a little, slightly, a bit", "clearly, noticeably (when nothing is said)", "much, a lot, strongly, very"]]


def sections(aPath):
	"""(time, title, text) of each section of a log"""
	aTitle, aTime, aLines = None, None, []
	with open(aPath, encoding="utf-8", errors="replace") as aF:
		for aL in aF:
			m = SECTION_RE.match(aL.rstrip("\n"))
			if m:
				if aTitle is not None:
					yield aTime, aTitle, "".join(aLines)
				aTime, aTitle, aLines = m.group(1), m.group(2), []
			elif aTitle is not None:
				aLines.append(aL)
	if aTitle is not None:
		yield aTime, aTitle, "".join(aLines)


def field(aText, aName, aNext):
	"""The value of "aName: ..." up to the line starting with one of aNext (or the end)"""
	i = aText.find(aName + ": ")
	if i < 0:
		return None
	i += len(aName) + 2
	aEnd = len(aText)
	for n in aNext:
		j = aText.find("\n" + n + ": ", i)
		if 0 <= j < aEnd:
			aEnd = j
	return aText[i:aEnd].rstrip("\n")


def imagesMap(aText):
	"""IMAGES: path=file ... (exact copies of the images sent, 2.0.168)"""
	aR = {}
	v = field(aText, "IMAGES", [])
	if v:
		for aPart in v.split("\n")[0].split(" "):
			if "=" in aPart:
				p, f = aPart.rsplit("=", 1)
				aR[p] = f
	return aR


def splitJavaMap(aS, aKeys):
	"""{k1=desc1, k2=desc2} of Java with the keys known (in order): their descriptions, None when it does not match"""
	if not (aS.startswith("{") and aS.endswith("}")):
		return None
	aS = aS[1:-1]
	aR = {}
	aPos = 0
	for i, k in enumerate(aKeys):
		if not aS.startswith(k + "=", aPos):
			return None
		aStart = aPos + len(k) + 1
		if i + 1 < len(aKeys):
			j = aS.find(", " + aKeys[i + 1] + "=", aStart)
			if j < 0:
				return None
			aR[k] = aS[aStart:j]
			aPos = j + 2
		else:
			aR[k] = aS[aStart:]
	return aR


def decisions(aPath, aKnownLevels=None):
	"""The decisions of a log, in order: dicts {type, state, question, options, image, probs, time, n (index), exact
	(the request read as JSON), image_file (the exact copy, when logged)}. aKnownLevels: ", ".join(levels) -> levels, the
	levels of the "score" decisions seen in batches (a lone score decision prints them as a Java list whose levels hold
	commas)"""
	aOut = []
	aKnownLevels = dict(aKnownLevels or {})
	for aL in LEVELS:
		aKnownLevels.setdefault(", ".join(aL), aL)
	for aTime, aTitle, aText in sections(aPath):
		if aTitle.startswith("BATCH of"):
			aItems = field(aText, "ITEMS", ["RESULTS", "IMAGES"])
			aRes = field(aText, "RESULTS", ["IMAGES"])
			if not aItems or not aRes or aRes.strip() == "null":
				continue
			try:
				aItems = json.loads(aItems)
				aRes = json.loads(aRes)
			except Exception:
				continue
			aImgs = imagesMap(aText)
			for k, it in enumerate(aItems):
				if not isinstance(it, dict) or "decide" not in it or k >= len(aRes) or not isinstance(aRes[k], dict):
					continue
				d = it["decide"]
				aOut.append({"type": d.get("type", "choice"), "state": d.get("state", ""), "question": d.get("question", ""),
					"options": d.get("options"), "image": d.get("image"), "image_file": aImgs.get(d.get("image")),
					"probs": aRes[k], "time": aTime, "exact": True, "batch": len(aItems)})
		elif aTitle.startswith("DECISION ("):
			m = re.match(r"DECISION \((\w+)\) in \d+ ms: (.*)$", aTitle)
			if not m:
				continue
			aType, aQ = m.group(1), m.group(2)
			aProbs = field(aText, "PROBABILITIES", ["IMAGES", "REQUEST"])
			try:
				aProbs = json.loads(aProbs) if aProbs else None
			except Exception:
				aProbs = None
			if not isinstance(aProbs, dict):
				continue
			aImgs = imagesMap(aText)
			aReq = field(aText, "REQUEST", ["IMAGES"])
			if aReq:
				try:
					d = json.loads(aReq)
					aOut.append({"type": d.get("type", aType), "state": d.get("state", ""), "question": d.get("question", aQ),
						"options": d.get("options"), "image": d.get("image"), "image_file": aImgs.get(d.get("image")),
						"probs": aProbs, "time": aTime, "exact": True, "batch": 1})
					continue
				except Exception:
					pass
			aState = field(aText, "STATE", ["OPTIONS", "IMAGE", "PROBABILITIES"])
			aOpts = field(aText, "OPTIONS", ["IMAGE", "PROBABILITIES"])
			aImage = field(aText, "IMAGE", ["PROBABILITIES"])
			aKeys = list(aProbs.keys())
			if aType == "noul":
				aO = None
			elif aType == "choice":
				aO = splitJavaMap(aOpts or "", aKeys)
				if aO is None:
					continue
			else:
				aS = (aOpts or "").strip()
				aO = None
				if aS.startswith("[") and aS.endswith("]"):
					aInner = aS[1:-1]
					if aKnownLevels and aInner in aKnownLevels and len(aKnownLevels[aInner]) == len(aKeys):
						aO = aKnownLevels[aInner]
					else:
						aParts = aInner.split(", ")
						if len(aParts) == len(aKeys):
							aO = aParts
				if aO is None:
					continue
			aOut.append({"type": aType, "state": aState or "", "question": aQ, "options": aO, "image": aImage,
				"image_file": aImgs.get(aImage), "probs": aProbs, "time": aTime, "exact": False, "batch": 1})
	for i, d in enumerate(aOut):
		d["n"] = i
	return aOut


def knownLevels(aPaths):
	"""", ".join(levels) -> levels of the score decisions of batches (exact JSON) of these logs"""
	aR = {}
	for p in aPaths:
		for aTime, aTitle, aText in sections(p):
			if aTitle.startswith("BATCH of") and '"score"' in aText:
				try:
					for it in json.loads(field(aText, "ITEMS", ["RESULTS", "IMAGES"])):
						d = it.get("decide") if isinstance(it, dict) else None
						if d and d.get("type") == "score" and isinstance(d.get("options"), list):
							aR[", ".join(d["options"])] = d["options"]
				except Exception:
					pass
	return aR


def optionItems(d):
	"""The options of a decision as an ordered list of (key, description): choice = its keys in the order asked, score =
	its levels ("0", level)..., noul = yes / no"""
	if d["type"] == "noul":
		return [("1", "yes"), ("0", "no")]
	if d["type"] == "score":
		return [(str(i), str(v)) for i, v in enumerate(d["options"] or [])]
	return [(str(k), "" if v is None else str(v)) for k, v in (d["options"] or {}).items()]


def contentKey(d):
	"""The same decision whatever the order of its options (the planner asks a choice in both orders): its type, state,
	question and options (a choice: sorted)"""
	import hashlib
	aItems = optionItems(d)
	if d["type"] == "choice":
		aItems = sorted(aItems)
	return hashlib.sha1(json.dumps([d["type"], d["state"], d["question"], aItems], ensure_ascii=False).encode("utf-8")).hexdigest()


def hasScreen(d):
	"""A decision on the screenshot of the window (the note SCREEN at the start of its state)"""
	return bool(d.get("image")) and "3De_assistant_screen_" in str(d.get("image"))
