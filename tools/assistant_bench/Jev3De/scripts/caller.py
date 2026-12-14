#!/usr/bin/env python3
"""
The way 3Denlive ASKS its closed decisions (GUI/AssistantPlanner.java, 2.0.168), in Python: the model alone has
position and yes biases, so the caller never reads one prompt as the answer.

- choice: asked in the order of its options AND in the reverse order (one batch), the two probabilities averaged
  (decide_both): a small model prefers the first options.
- yes / no: a question AND its contrary (one batch), yes = (P(yes | Q) + 1 - P(yes | not Q)) / 2 (yes_no).
- a near tie of a choice (its best option averaged under TIE_P): each option above TIE_MIN asked alone as a yes and its
  contrary; that decides only when its best leads the next by UNTIE_MIN, else the choice is kept (best_untied).
- score: an ordered scale read by its expected level, sum(level x p) (expected_level), not its most probable level.

`brain` is anything with batch(list of decisions) -> list of {key: probability}, e.g. jev3de.Jev3De. A decision is
{"type": "choice" | "noul" | "score", "state": str, "question": str, "options": {key: description} (choice) or
[level texts] (score) or None (noul), "image": path or None}.

The thresholds were set on Qwen3-VL-4B-Instruct in 4 bits with these prompts and DECIDE_T; another model, another
quantization or another prompt moves its probabilities: check them on its own data before relying on them.
"""
import re

# A choice whose best option, averaged over both orders, stays under TIE_P is a near tie: its options above TIE_MIN (at
# most TIE_MAX) are asked one by one; those questions decide only when their best leads the next by UNTIE_MIN
TIE_P = 0.6
TIE_MIN = 0.15
TIE_MAX = 4
UNTIE_MIN = 0.1
# Other thresholds of the planner, for the reader (their meaning in 3Denlive): a setting "removed completely" above
# END_P; an action kept above MIN_ACTION_P (else the executor); a task "done by the steps before" above DONE_BEFORE_P; a
# duel of two options within DUEL_TIE = a tie
END_P = 0.85
MIN_ACTION_P = 0.35
DONE_BEFORE_P = 0.75
DUEL_TIE = 0.2


def decision(aType, aState, aQuestion, aOptions=None, aImage=None):
	aD = {"type": aType, "state": aState, "question": aQuestion}
	if aOptions is not None:
		aD["options"] = aOptions
	if aImage:
		aD["image"] = aImage
	return aD


class Caller:
	def __init__(self, brain, screen=None, screen_note=""):
		"""screen: an image given with every decision that has none of its own (3Denlive: the window right now), and
		screen_note the text that introduces it at the start of the state"""
		self.brain = brain
		self.screen = screen
		self.screenNote = screen_note

	def ask_all(self, aQs):
		"""Several decisions in one batch: aQs = [(type, state, question, options, image)]. An image None = the screen"""
		aItems = []
		for aType, aState, aQuestion, aOptions, aImage in aQs:
			aScreen = aImage is None and self.screen is not None
			aItems.append(decision(aType, (self.screenNote if aScreen else "") + aState, aQuestion, aOptions,
				aImage if aImage is not None else (self.screen if aScreen else None)))
		return self.brain.batch(aItems)

	def ask(self, aType, aState, aQuestion, aOptions=None, aImage=None):
		return self.ask_all([(aType, aState, aQuestion, aOptions, aImage)])[0]

	def decide_both(self, aState, aQuestion, aOpts):
		"""A choice asked in its order and in the reverse order, the probabilities averaged (both in one batch)"""
		aRev = dict(reversed(list(aOpts.items())))
		aP, aR = self.ask_all([("choice", aState, aQuestion, aOpts, None), ("choice", aState, aQuestion, aRev, None)])
		return {k: (aP.get(k, 0.0) + aR.get(k, 0.0)) / 2 for k in aOpts}

	def yes_no(self, aState, aQuestion, aContrary):
		"""P(yes) of a question read with its contrary: (P(yes | Q) + 1 - P(yes | contrary)) / 2"""
		aY, aN = self.ask_all([("noul", aState, aQuestion, None, None), ("noul", aState, aContrary, None, None)])
		return (aY.get("1", 0.0) + 1 - aN.get("1", 0.0)) / 2

	@staticmethod
	def expected_level(aLevels):
		"""The expected level of a score: sum(level x probability)"""
		return sum(int(k) * p for k, p in aLevels.items())

	def score(self, aState, aQuestion, aLevels):
		return self.expected_level(self.ask("score", aState, aQuestion, list(aLevels)))

	@staticmethod
	def per_option(aQuestion, aKey, aDesc):
		"""The question of a choice asked for one of its options, a yes and its contrary"""
		aX = aKey + ("" if not aDesc else " (" + aDesc + ")")
		return aQuestion + " Is it " + aX + "?", aQuestion + " Is it another one than " + aX + "?"

	@staticmethod
	def per_candidate(aQuestion, aWhat, aC):
		"""For a choice among things of the project (aWhat: "the clip"): the question turned per thing ("Which clip must be
		moved?" -> "Must the clip X be moved by the task?" / "Must another clip than X be moved by the task?"); another
		form: "Does the task speak about the clip X?" (3Denlive's wordings, English questions)"""
		aM = re.search(r"^Which clip (?:of [^?]*? )?(must be|is) (\w+)\?$", aQuestion)
		if aM:
			aV = "Must" if aM.group(1) == "must be" else "Is"
			aBe = " be " if aV == "Must" else " "
			return (aV + " " + aWhat + " " + aC + aBe + aM.group(2) + " by the task?",
				aV + " another clip than " + aC + aBe + aM.group(2) + " by the task?")
		aM = re.search(r"^Which clip gets (.+)\?$", aQuestion)
		if aM:
			return ("Does " + aWhat + " " + aC + " get " + aM.group(1) + " in the task?",
				"Does another clip than " + aC + " get " + aM.group(1) + " in the task?")
		return ("Does the task speak about " + aWhat + " " + aC + "?",
			"Does the task speak about something else than " + aWhat + " " + aC + "?")

	def best_untied(self, aState, aQuestion, aOpts, aWhat=None, aLog=None):
		"""The best key of a choice; a near tie asked option by option (the model may answer a place in the list whatever
		the options: the same probabilities by position in both orders average to 0.5 / 0.5)"""
		if len(aOpts) == 1:
			return next(iter(aOpts))
		aP = self.decide_both(aState, aQuestion, aOpts)
		aSorted = sorted(aP.items(), key=lambda e: -e[1])
		aBest = aSorted[0][0]
		if aSorted[0][1] >= TIE_P:
			return aBest
		aCands = [k for k, p in aSorted if p >= TIE_MIN][:TIE_MAX]
		if len(aCands) < 2:
			return aBest
		aQs = []
		for aC in aCands:
			aYes, aNo = self.per_option(aQuestion, aC, aOpts.get(aC)) if aWhat is None else self.per_candidate(aQuestion, aWhat, aC)
			aQs.append(("noul", aState, aYes, None, None))
			aQs.append(("noul", aState, aNo, None, None))
		aYN = self.ask_all(aQs)
		aY = {aC: (aYN[2 * i].get("1", 0.0) + 1 - aYN[2 * i + 1].get("1", 0.0)) / 2 for i, aC in enumerate(aCands)}
		aTop = max(aCands, key=lambda c: aY[c])
		aSecond = max(aY[c] for c in aCands if c != aTop)
		if aLog is not None:
			aLog("NEAR TIE ASKED PER OPTION " + aQuestion + " " + "; ".join("%s %.3f (choice %.3f)" % (c, aY[c], aP[c]) for c in aCands))
		if aY[aTop] - aSecond < UNTIE_MIN:
			# The questions per option do not separate them either: no information, the choice kept
			return aBest
		return aTop

	def best(self, aState, aQuestion, aOpts):
		return self.best_untied(aState, aQuestion, aOpts, None)
