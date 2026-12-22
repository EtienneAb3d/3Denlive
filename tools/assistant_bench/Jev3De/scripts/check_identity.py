#!/usr/bin/env python3
"""
Check a Jev3De implementation on any model of transformers:

1. the format: the user message of three decisions equals the expected text (Jevify layout);
2. the identifiers: A..Z then AA.. are single tokens after the cue, the cue as the tokenizer reads it;
3. packed = alone: each decision of a batch (shared start + packed ends) against the same decision read alone (its
   whole prompt in one pass). Not bit for bit: the packed pass and the lone pass add up the attention in another order,
   and the logits of a bf16 model are stepped (the step of a value v is 2^(floor(log2 |v|) - 7): 0.125 between 16 and
   32, 0.25 between 32 and 64), so a logit may move by a step. The readout only depends on the gaps between the logits
   of the answers (a move of all of them by the same amount changes nothing, and it happens: 0.25 to 0.375 for all the
   answers of a decision), so what is measured is how much those gaps changed (the largest raw logit move minus the
   smallest), between the answers that count (probability 0.01 or more in either reading: an answer far down changes
   nothing), in steps of the largest of their logits; accepted up to 2 steps (--tol-steps). Measured on the CPU:
   Qwen3-VL-2B and SmolVLM2-256M 0 to 2 steps (Qwen3.5-0.8B, measured before the raw logits were recorded: the gaps
   within 0.25 logit). Not in probabilities: one step moves a yes at 0.68 by 0.021 and a yes at 0.9999 by nothing;
4. the prefix cache: the decisions of one state and screenshot asked twice, the second time their start taken from the
   start the first request kept (tokens taken > 0, the same probabilities); not applicable to a hybrid model (nothing
   is kept between requests);
5. identical to 3Denlive (when its assistant_chat.py is reachable, --original): the original started first as a process
   (TDE_DUMP_DECIDE: it writes each prompt it reads), the same requests sent, then stopped; then Jev3De loaded; the
   prompts compared character for character, the probabilities number for number, the tokens taken from the cache.

The engine checked (--engine):
- transformers (jev3de.py), packed (--pack on, the default: the ends of a group in one row with a 4D mask) or not
  (--pack off: one pass per decision from the shared start, no mask; any attention, FlashAttention included);
- vllm (jev3de_vllm.py: vLLM, the shared start of each group read once and given back to its decisions by a uuid).
  Check 3 = the decisions after their uuid prefix against the same decisions read whole without the prefix cache;
  check 4 = the uuid index: every decision of a group found the blocks of its prefix in the cache (its cut), and the
  same start asked again is taken from its record, hybrid models included; check 5 = the prompts token for token (the
  ids the engine made, its processor expanding the images, against the tokens of the prompt of the original) and the
  probabilities within --tol-steps bf16 steps of the logits (another engine: not number for number).

	python check_identity.py --model-dir <model folder> [--engine transformers|vllm] [--pack on|off] [--dtype bfloat16|float32]
		[--device cpu|auto] [--quant 0|4] [--image screen.png] [--original <assistant_chat.py> | --no-original]
		[--tol-steps 2] [--max-model-len 16384] [--enforce-eager] [--out report.json]

Run it with the Python of the environment of the model (transformers, torch, PIL; vLLM >= 0.35 and llm2jev 0.6.1 for
--engine vllm). On the CPU the model runs in bf16 as the original does (emulated by most CPUs: slow, a few minutes for a
2B); --dtype float32 compares engines faster there (not with --original, which runs bf16). Exit code 0 when every check
passes.
"""
import argparse
import json
import math
import os
import subprocess
import sys
import tempfile
import time

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, HERE)
DEFAULT_ORIGINAL = os.path.abspath(os.path.join(HERE, "..", "..", "..", "..", "src", "com", "cubaix", "TDenlive", "res", "ai", "assistant_chat.py"))
DEFAULT_IMAGE = os.path.abspath(os.path.join(HERE, "..", "assets", "screen.png"))

STATE = ("PROJECT: Demo.3De\n"
	"LIBRARY: Beach.mp4 (video, 2D) [on the time lines]; Logo3D (3D model, 3D) [not on the time lines]; Color (color background, 2D)\n"
	"TIME LINES:\nV2: Beach.mp4 (video, 0.0-20.0 s, fade in 1.0 s, fade out 1.0 s)\nV1: Color (color background, 0.0-20.0 s)\n"
	"A1: empty\nTIME CURSOR: 5.00 s\nSELECTED CLIP: Beach.mp4 on V2")
TASK = "Request of the user: Rends la plage un peu plus lumineuse\nTask: make the beach brighter"
ACTIONS = {"processor": "add or change an effect of a clip (colors, light, sound...)",
	"move_clip": "move a clip to another line or another time",
	"add_to_timeline": "put a media of the library on the time lines",
	"delete_clip": "delete a clip of the time lines"}
COUNTRIES = ["France", "Japan", "Brazil", "Kenya", "Canada", "India", "Norway", "Chile", "Egypt", "Vietnam", "Peru",
	"Spain", "Italy", "Mexico", "Ghana", "Nepal", "Poland", "Greece", "Turkey", "Iran", "Iraq", "Cuba", "Chad", "Mali",
	"Laos", "Oman", "Fiji", "Togo", "Niger", "Qatar"]

EXPECTED_USER = {
	"choice": "State:\nS\n\nQuestion: Q?\nOptions:\nA. a — the first\nB. b\nC. c\nAllowed answers: A, B, C",
	"noul": "State:\nS\n\nQuestion: Q?\nAllowed answers: yes, no",
	"score": "State:\nS\n\nQuestion: Q?\nLevels (ordered from lowest to highest):\n0. low\n1. mid\n2. high\nAllowed answers: 0, 1, 2",
}


def decisions(aImage):
	"""The decisions checked: with the screenshot (one group: shared start = the image and the state) and without (another
	group), a choice in both orders, a yes / no and its contrary, a score, a choice of 30 options (two-letter identifiers
	when the tokenizer has them), a lone decision of another state"""
	aRev = dict(reversed(list(ACTIONS.items())))
	aWith = [
		{"type": "choice", "state": STATE + "\n" + TASK, "question": "What does the task ask?", "options": ACTIONS, "image": aImage},
		{"type": "choice", "state": STATE + "\n" + TASK, "question": "What does the task ask?", "options": aRev, "image": aImage},
		{"type": "noul", "state": STATE + "\n" + TASK, "question": "Does the task change the clip Beach.mp4?", "image": aImage},
		{"type": "noul", "state": STATE + "\n" + TASK, "question": "Does the task change something else than the clip Beach.mp4?", "image": aImage},
		{"type": "score", "state": STATE + "\n" + TASK, "question": "How much does the task change it?",
			"options": ["a little, slightly, a bit", "clearly, noticeably (when nothing is said)", "much, a lot, strongly, very"], "image": aImage},
	]
	aWithout = [
		{"type": "choice", "state": "Tokyo is the capital city.", "question": "Which country is this city the capital of?", "options": {c: None for c in COUNTRIES}},
		{"type": "noul", "state": "Tokyo is the capital city.", "question": "Is it a city of Asia?"},
	]
	aAlone = [{"type": "noul", "state": "I was charged twice. Please refund the duplicate.", "question": "Does the user request a refund?"}]
	return aWith + aWithout + aAlone, aWith


class Original:
	"""assistant_chat.py as a process (its protocol: one JSON request per line, RESULT <json of json> / FAIL)"""

	def __init__(self, aScript, aModelDir, aDevice, aQuant, aDump):
		aEnv = dict(os.environ, TDE_DUMP_DECIDE=aDump)
		aCmd = [sys.executable, "-u", "-s", aScript, "--model-dir", aModelDir, "--device", aDevice]
		if aQuant:
			aCmd += ["--quant", str(aQuant)]
		self.p = subprocess.Popen(aCmd, stdin=subprocess.PIPE, stdout=subprocess.PIPE, stderr=subprocess.DEVNULL, text=True, env=aEnv)
		self.lastCached = 0
		self.ready()

	def ready(self):
		while True:
			aLine = self.p.stdout.readline()
			if not aLine:
				raise RuntimeError("assistant_chat.py ended")
			if aLine.startswith("ERROR"):
				raise RuntimeError("assistant_chat.py: " + aLine.strip())
			if "AssistantReady" in aLine:
				return

	def ask(self, aReq):
		self.p.stdin.write(json.dumps(aReq) + "\n")
		self.p.stdin.flush()
		aR = None
		while True:
			aLine = self.p.stdout.readline()
			if not aLine:
				raise RuntimeError("assistant_chat.py ended")
			if aLine.startswith("TIMING batch "):
				# The tokens of the shared starts taken from the start kept by the request before
				m = [w for w in aLine.split() if w.startswith("cached=")]
				self.lastCached = int(m[0][7:]) if m else 0
			elif aLine.startswith("RESULT "):
				aR = json.loads(json.loads(aLine[7:]))
			elif aLine.startswith("FAIL"):
				raise RuntimeError("assistant_chat.py: " + aLine.strip())
			elif "AssistantReady" in aLine:
				return aR

	def close(self):
		self.p.kill()
		self.p.wait()


def maxDiff(aA, aB):
	"""The largest difference of probability"""
	if set(aA) != set(aB):
		return float("inf")
	return max(abs(aA[k] - aB[k]) for k in aA)


def logitDiff(aA, aB, aT):
	"""The largest change of the gap between two answers, in logits: T x (max - min) of log pA - log pB over the answers
	(those whose probability did not underflow to 0)"""
	if set(aA) != set(aB):
		return float("inf")
	aD = [math.log(aA[k]) - math.log(aB[k]) for k in aA if aA[k] > 1e-30 and aB[k] > 1e-30]
	return aT * (max(aD) - min(aD)) if len(aD) >= 2 else 0.0


BF16_MANTISSA = 7


def bf16Step(aV):
	"""The distance between two bf16 numbers around aV"""
	aA = abs(aV)
	return 2.0 ** (math.floor(math.log2(aA)) - BF16_MANTISSA) if aA > 0 else 2.0 ** -133


def gapSteps(aRawA, aRawB, aKeys):
	"""How much the gaps between the raw logits of the answers aKeys changed from reading A to reading B (the largest
	move minus the smallest: a common move changes nothing), in bf16 steps of the largest of those logits"""
	if len(aKeys) < 2:
		return 0.0
	aD = [aRawA[k] - aRawB[k] for k in aKeys]
	aUnit = bf16Step(max(max(abs(aRawA[k]), abs(aRawB[k])) for k in aKeys))
	return (max(aD) - min(aD)) / aUnit


def stepsDiff(aRawA, aRawB, aPA, aPB, aMin=0.01):
	"""gapSteps() over the answers of probability aMin or more in either reading, and over all the answers"""
	aCount = [k for k in aRawA if max(aPA[k], aPB[k]) >= aMin]
	return gapSteps(aRawA, aRawB, aCount), gapSteps(aRawA, aRawB, list(aRawA))


def run(aAsk, aCached, aDs, aGroup):
	"""The sequence of requests of the check: the batch of all the decisions (two groups: with the screenshot and
	without), the decisions of one state and screenshot (read whole: the start kept was that of the last group), the
	same again (their start from the start kept), then each decision alone. aCached() = the tokens the last batch took
	from the start kept"""
	aB1 = aAsk({"batch": [{"decide": d} for d in aDs]})
	aB2 = aAsk({"batch": [{"decide": d} for d in aGroup]})
	aC2 = aCached()
	aB3 = aAsk({"batch": [{"decide": d} for d in aGroup]})
	aC3 = aCached()
	aAlone = [aAsk({"decide": d}) for d in aDs]
	return aB1, aB2, aB3, aAlone, (aC2, aC3)


def main():
	aP = argparse.ArgumentParser()
	aP.add_argument("--model-dir", required=True)
	aP.add_argument("--device", default="cpu")
	aP.add_argument("--quant", type=int, default=0)
	aP.add_argument("--image", default=DEFAULT_IMAGE)
	aP.add_argument("--original", default=DEFAULT_ORIGINAL)
	aP.add_argument("--no-original", action="store_true")
	aP.add_argument("--tol-steps", type=float, default=2, help="packed against alone: the gaps between the logits of the answers that count within (bf16 steps)")
	aP.add_argument("--engine", default="transformers", choices=["transformers", "vllm"])
	aP.add_argument("--pack", default=None, choices=["on", "off"], help="transformers: the 4D mask packing (default on)")
	aP.add_argument("--dtype", default=None, help="bfloat16 (default) or float32")
	aP.add_argument("--max-model-len", type=int, default=16384, help="vllm: the context of the engine")
	aP.add_argument("--enforce-eager", action="store_true", help="vllm: no compilation, no CUDA graphs (faster to start)")
	aP.add_argument("--gpu-mem-util", type=float, default=0.85, help="vllm: the part of the memory of the card it takes")
	aP.add_argument("--out", default=None)
	aArgs = aP.parse_args()
	sys.stdout.reconfigure(line_buffering=True)
	aModelDir = os.path.expanduser(aArgs.model_dir)
	aDs, aGroup = decisions(aArgs.image)
	aVllm = aArgs.engine == "vllm"
	aReport = {"model": aModelDir, "engine": aArgs.engine, "pack": aArgs.pack, "dtype": aArgs.dtype, "device": aArgs.device,
		"quant": aArgs.quant, "checks": {}}
	aFails = 0
	print("check model=" + aModelDir + " engine=" + aArgs.engine + ("" if aVllm else " pack=" + (aArgs.pack or "default"))
		+ " dtype=" + (aArgs.dtype or "bfloat16") + " device=" + aArgs.device + " quant=" + str(aArgs.quant) + " decisions=" + str(len(aDs)))

	# 5a. the original first (one model in memory at a time)
	aOrig = None
	aDumped = []
	if not aArgs.no_original and os.path.exists(aArgs.original):
		aDump = tempfile.mktemp(suffix=".jsonl")
		t0 = time.time()
		o = Original(aArgs.original, aModelDir, aArgs.device, aArgs.quant, aDump)
		print("original loaded in %.0f s: %s" % (time.time() - t0, aArgs.original))
		try:
			aOrig = run(o.ask, lambda: o.lastCached, aDs, aGroup)
		finally:
			o.close()
		if os.path.exists(aDump):
			aDumped = [json.loads(l) for l in open(aDump, encoding="utf-8")]
			os.unlink(aDump)
		print("original answered in %.0f s" % (time.time() - t0))
	else:
		print("original: not compared (" + ("--no-original" if aArgs.no_original else "not found: " + aArgs.original) + ")")

	t0 = time.time()
	if aVllm:
		from jev3de_vllm import Jev3DeVLLM
		aJev = Jev3DeVLLM(aModelDir, quant=aArgs.quant, max_model_len=aArgs.max_model_len, enforce_eager=aArgs.enforce_eager,
			gpu_mem_util=aArgs.gpu_mem_util, **({"dtype": aArgs.dtype} if aArgs.dtype else {}))
	else:
		from jev3de import Jev3De
		aJev = Jev3De(aModelDir, device=aArgs.device, quant=aArgs.quant, pack=None if aArgs.pack is None else aArgs.pack == "on",
			dtype=aArgs.dtype)
	aBatchName = "uuid prefix" if aVllm else ("packed" if aJev.pack and not aJev.hybrid else "from the shared start")
	print(type(aJev).__name__ + " loaded in %.0f s" % (time.time() - t0))

	# 1. the format
	aOk = True
	for aType, aExp in EXPECTED_USER.items():
		aD = {"type": aType, "state": "S", "question": "Q?"}
		if aType == "choice":
			aD["options"] = {"a": "the first", "b": None, "c": "c"}
		elif aType == "score":
			aD["options"] = ["low", "mid", "high"]
		aGot = aJev.userText(aD)[0]
		if aGot != aExp:
			aOk = False
			print("FORMAT DIFFERENT (" + aType + "):\n" + aGot + "\n-- expected --\n" + aExp)
	print(("PASS" if aOk else "FAIL") + " format of the user message")
	aReport["checks"]["format"] = aOk
	aFails += not aOk

	# 2. the identifiers and the cue
	aCue = aJev.cueFor(aJev.idents[:3])
	aCueDigits = aJev.cueFor(["0", "1", "2"])
	aCueYes = aJev.cueFor(["yes", "no"])
	aTokA = aJev.tok.convert_ids_to_tokens([aJev.candToken("A")[0]])[0]
	aOk = len(aJev.idents) >= 26 and aJev.idents[:3] == ["A", "B", "C"]
	print(("PASS" if aOk else "FAIL") + " identifiers: %d single-token (%s ... %s); cue %r for letters (A read as %r), %r for digits, %r for yes/no"
		% (len(aJev.idents), aJev.idents[0], aJev.idents[-1], aCue, aTokA, aCueDigits, aCueYes))
	aReport["checks"]["identifiers"] = {"ok": aOk, "count": len(aJev.idents), "cue_letters": aCue, "cue_digits": aCueDigits, "cue_yes_no": aCueYes}
	aFails += not aOk

	# 3. packed = alone
	from jev3de import DECIDE_T
	t0 = time.time()
	# The raw logits of the answers after each request (for the measure in bf16 steps)
	aJev.keepRaw = True
	aRaws = []
	aHits = []

	def askMine(r):
		aR = aJev.batch([it["decide"] for it in r["batch"]]) if "batch" in r else aJev.decide(r["decide"])
		aRaws.append(dict(aJev.raw))
		if "batch" in r:
			aHits.append(list(getattr(aJev, "lastHits", [])))
		return aR
	aMine = run(askMine, lambda: aJev.lastCached, aDs, aGroup)
	print("Jev3De answered in %.0f s" % (time.time() - t0))
	aB1, aB2, aB3, aAlone, aCachedMine = aMine
	aTs = [DECIDE_T.get(d["type"], 1.0) for d in aDs]
	aSteps = [stepsDiff(aRaws[0][i], aRaws[3 + i][0], aB1[i], aAlone[i]) for i in range(len(aDs))]
	aDiffs = [logitDiff(a, b, t) for a, b, t in zip(aB1, aAlone, aTs)]
	aProbs = [maxDiff(a, b) for a, b in zip(aB1, aAlone)]
	aOk = max(c for c, _ in aSteps) <= aArgs.tol_steps
	print(("PASS" if aOk else "FAIL") + " " + aBatchName + " against alone: the gaps between the logits of the answers that count changed by %g"
		" bf16 step(s) at most (tolerance %g), per decision %s; all the answers %g; probabilities within %.5f"
		% (max(c for c, _ in aSteps), aArgs.tol_steps, " ".join("%g" % c for c, _ in aSteps), max(a for _, a in aSteps), max(aProbs)))
	aReport["checks"]["packed_vs_alone"] = {"ok": aOk, "max_steps": max(c for c, _ in aSteps), "per_decision_steps": [c for c, _ in aSteps],
		"per_decision_steps_all_answers": [a for _, a in aSteps], "per_decision_gap_logit": aDiffs,
		"max_probability": max(aProbs), "per_decision_probability": aProbs,
		"raw_packed": [aRaws[0][i] for i in range(len(aDs))], "raw_alone": [aRaws[3 + i][0] for i in range(len(aDs))]}
	aFails += not aOk

	# 4. the prefix cache
	aSteps2 = [stepsDiff(aRaws[1][i], aRaws[2][i], aB2[i], aB3[i])[0] for i in range(len(aGroup))]
	if aVllm:
		# The uuid index: in every batch, each decision read after a recorded prefix found at least its cut in the cache;
		# the start of the third batch (the same as the second) taken from its record
		aAll = [h for b in aHits for h in b]
		aFound = sum(1 for c, k in aAll if c >= k)
		aOk = bool(aAll) and aFound == len(aAll) and aCachedMine[1] > 0 and max(aSteps2) <= aArgs.tol_steps
		print(("PASS" if aOk else "FAIL") + " uuid index: %d / %d decisions found the blocks of their prefix by its uuid (cached / cut: %s);"
			" the same start asked again taken from its record (%d tokens, %d the first time); gaps changed by %g bf16 step(s)"
			% (aFound, len(aAll), " ".join("%d/%d" % h for h in aAll), aCachedMine[1], aCachedMine[0], max(aSteps2)))
		aReport["checks"]["uuid_index"] = {"ok": aOk, "hits": aAll, "cached": aCachedMine, "max_steps": max(aSteps2)}
		aFails += not aOk
	elif aJev.hybrid:
		print("N/A  prefix cache: a hybrid model keeps nothing between requests (cached %d then %d tokens)" % aCachedMine)
		aReport["checks"]["prefix_cache"] = {"ok": None, "cached": aCachedMine, "max_steps": max(aSteps2)}
	else:
		aOk = aCachedMine[1] > 0 and max(aSteps2) <= aArgs.tol_steps
		print(("PASS" if aOk else "FAIL") + " prefix cache: the same decisions asked again, %d tokens of their start taken from the"
			" start kept (%d the first time), gaps between the logits changed by %g bf16 step(s), probabilities within %.5f"
			% (aCachedMine[1], aCachedMine[0], max(aSteps2), max(maxDiff(a, b) for a, b in zip(aB2, aB3))))
		aReport["checks"]["prefix_cache"] = {"ok": aOk, "cached": aCachedMine, "max_steps": max(aSteps2)}
		aFails += not aOk
	for d, r in zip(aDs, aB1):
		aTop = max(r, key=r.get)
		print("  %-6s %-70s -> %s %.3f" % (d["type"], d["question"][:70], aTop, r[aTop]))

	# 5b. identical to the original
	if aOrig is not None and aVllm:
		# Another engine: the prompts token for token (the original's text tokenized, its images already expanded, against
		# the ids vLLM made, its processor expanding the images), the probabilities within the tolerance in bf16 steps
		aSeq = list(range(len(aDs))) + list(range(len(aGroup))) * 2 + list(range(len(aDs)))
		aExp = [aJev.expandedIds(d) for d in aDs]
		aSame = len(aDumped) == len(aSeq)
		aN = 0
		for g, i in zip(aDumped, aSeq):
			aOrigIds = aJev.tok(g["text"], add_special_tokens=False)["input_ids"]
			if aOrigIds == aExp[i]:
				aN += 1
			elif aSame:
				aSame = False
				j = next((k for k in range(min(len(aOrigIds), len(aExp[i]))) if aOrigIds[k] != aExp[i][k]), min(len(aOrigIds), len(aExp[i])))
				print("PROMPT DIFFERENT (decision %d, %d tokens original, %d vLLM, first difference at %d): %r vs %r"
					% (i, len(aOrigIds), len(aExp[i]), j, aJev.tok.decode(aOrigIds[max(0, j - 8):j + 8]), aJev.tok.decode(aExp[i][max(0, j - 8):j + 8])))
		aSame = aSame and aN == len(aSeq)
		print(("PASS" if aSame else "FAIL") + " prompts identical to the original token for token: %d / %d" % (aN, len(aSeq)))
		aReport["checks"]["prompts_identical"] = aSame
		aFails += not aSame
		aRawsByCall = [[aRaws[0][i] for i in range(len(aDs))], [aRaws[1][i] for i in range(len(aGroup))],
			[aRaws[2][i] for i in range(len(aGroup))], [aRaws[3 + i][0] for i in range(len(aDs))]]
		for aName, aO, aM, aR in (("batch", aOrig[0], aB1, aRawsByCall[0]), ("one state", aOrig[1], aB2, aRawsByCall[1]),
				("one state from the cache", aOrig[2], aB3, aRawsByCall[2]), ("alone", aOrig[3], aAlone, aRawsByCall[3])):
			aSt = [logitDiff(a, b, DECIDE_T.get(d["type"], 1.0)) / bf16Step(max(abs(v) for v in r.values())) for a, b, d, r in zip(aO, aM, aDs, aR)]
			aOk = max(aSt) <= aArgs.tol_steps
			print(("PASS" if aOk else "FAIL") + " probabilities as the original (%s): gaps within %g bf16 step(s) (tolerance %g), probabilities within %.5f"
				% (aName, max(aSt), aArgs.tol_steps, max(maxDiff(a, b) for a, b in zip(aO, aM))))
			aReport["checks"]["as_original_" + aName.replace(" ", "_")] = {"ok": aOk, "max_steps": max(aSt)}
			aFails += not aOk
	elif aOrig is not None:
		# The prompts: each one the original read (TDE_DUMP_DECIDE writes the decisions of the batches and those alone, in
		# the order read; a batch writes all its prompts first), against Jev3De's
		aMinePrompts = []
		for d in aDs:
			aText, _, aCands, aKeys, _ = aJev.decidePrompt(d)
			aMinePrompts.append((aText, aCands, aKeys))
		aSeq = aMinePrompts + aMinePrompts[:len(aGroup)] * 2 + aMinePrompts
		aSame = len(aDumped) == len(aSeq) and all(g["text"] == t and g["cands"] == c and g["keys"] == k for g, (t, c, k) in zip(aDumped, aSeq))
		if not aSame:
			for g, (t, c, k) in zip(aDumped, aSeq):
				if g["text"] != t:
					i = next((j for j in range(min(len(t), len(g["text"]))) if t[j] != g["text"][j]), min(len(t), len(g["text"])))
					print("PROMPT DIFFERENT: ...%r... (original) vs ...%r... (Jev3De)" % (g["text"][max(0, i - 80):i + 80], t[max(0, i - 80):i + 80]))
					break
		print(("PASS" if aSame else "FAIL") + " prompts identical to the original: %d / %d" % (sum(g["text"] == t for g, (t, _, _) in zip(aDumped, aSeq)), len(aSeq)))
		aReport["checks"]["prompts_identical"] = aSame
		aFails += not aSame
		for aName, aO, aM in (("batch", aOrig[0], aB1), ("one state", aOrig[1], aB2), ("one state from the cache", aOrig[2], aB3),
				("alone", aOrig[3], aAlone)):
			aD = [maxDiff(a, b) for a, b in zip(aO, aM)]
			aOk = max(aD) == 0.0
			print(("PASS" if aOk else "FAIL") + " probabilities identical to the original (%s): max difference %.2e" % (aName, max(aD)))
			aReport["checks"]["identical_" + aName.replace(" ", "_")] = {"ok": aOk, "max": max(aD)}
			aFails += not aOk
		aOk = aOrig[4] == aCachedMine
		print(("PASS" if aOk else "FAIL") + " tokens taken from the cache as the original: %s (original %s)" % (aCachedMine, aOrig[4]))
		aReport["checks"]["identical_cached"] = {"ok": aOk, "mine": aCachedMine, "original": aOrig[4]}
		aFails += not aOk

	aReport["fails"] = aFails
	if aArgs.out:
		with open(aArgs.out, "w", encoding="utf-8") as aF:
			json.dump(aReport, aF, indent=1)
	print("ALL PASS" if not aFails else "FAILED: %d check(s)" % aFails)
	sys.exit(1 if aFails else 0)


if __name__ == "__main__":
	main()
