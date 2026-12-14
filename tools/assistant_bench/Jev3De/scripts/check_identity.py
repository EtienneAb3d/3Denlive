#!/usr/bin/env python3
"""
Check a Jev3De implementation on any model of transformers:

1. the format: the user message of three decisions equals the expected text (Jevify layout);
2. the identifiers: A..Z then AA.. are single tokens after the cue, the cue as the tokenizer reads it;
3. packed = alone: each decision of a batch (shared start + packed ends) against the same decision read alone (its
   whole prompt in one pass), and the same batch asked again (its start taken from the prefix cache);
4. identical to 3Denlive (when its assistant_chat.py is reachable, --original): the original started first as a process
   (TDE_DUMP_DECIDE: it writes each prompt it reads), the same requests sent, then stopped; then Jev3De loaded; the
   prompts compared character for character, the probabilities number for number.

	python check_identity.py --model-dir <model folder> [--device cpu|auto] [--quant 0|4] [--image screen.png]
		[--original <assistant_chat.py> | --no-original] [--tol 0.005] [--out report.json]

Run it with the Python of the environment of the model (transformers, torch, PIL). On the CPU the model runs in bf16 as
the original does (emulated by most CPUs: slow, a few minutes for a 2B). Exit code 0 when every check passes.
"""
import argparse
import json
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
	return aWith + aWithout + aAlone


class Original:
	"""assistant_chat.py as a process (its protocol: one JSON request per line, RESULT <json of json> / FAIL)"""

	def __init__(self, aScript, aModelDir, aDevice, aQuant, aDump):
		aEnv = dict(os.environ, TDE_DUMP_DECIDE=aDump)
		aCmd = [sys.executable, "-u", "-s", aScript, "--model-dir", aModelDir, "--device", aDevice]
		if aQuant:
			aCmd += ["--quant", str(aQuant)]
		self.p = subprocess.Popen(aCmd, stdin=subprocess.PIPE, stdout=subprocess.PIPE, stderr=subprocess.DEVNULL, text=True, env=aEnv)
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
			if aLine.startswith("RESULT "):
				aR = json.loads(json.loads(aLine[7:]))
			elif aLine.startswith("FAIL"):
				raise RuntimeError("assistant_chat.py: " + aLine.strip())
			elif "AssistantReady" in aLine:
				return aR

	def close(self):
		self.p.kill()
		self.p.wait()


def maxDiff(aA, aB):
	if set(aA) != set(aB):
		return float("inf")
	return max(abs(aA[k] - aB[k]) for k in aA)


def run(aAsk, aDs):
	"""The sequence of requests of the check: the batch, the same batch again (its start from the prefix cache), then each
	decision alone"""
	aB1 = aAsk({"batch": [{"decide": d} for d in aDs]})
	aB2 = aAsk({"batch": [{"decide": d} for d in aDs]})
	aAlone = [aAsk({"decide": d}) for d in aDs]
	return aB1, aB2, aAlone


def main():
	aP = argparse.ArgumentParser()
	aP.add_argument("--model-dir", required=True)
	aP.add_argument("--device", default="cpu")
	aP.add_argument("--quant", type=int, default=0)
	aP.add_argument("--image", default=DEFAULT_IMAGE)
	aP.add_argument("--original", default=DEFAULT_ORIGINAL)
	aP.add_argument("--no-original", action="store_true")
	aP.add_argument("--tol", type=float, default=0.005, help="packed against alone: probabilities within (bf16 rounding)")
	aP.add_argument("--out", default=None)
	aArgs = aP.parse_args()
	sys.stdout.reconfigure(line_buffering=True)
	aModelDir = os.path.expanduser(aArgs.model_dir)
	aDs = decisions(aArgs.image)
	aReport = {"model": aModelDir, "device": aArgs.device, "quant": aArgs.quant, "checks": {}}
	aFails = 0
	print("check model=" + aModelDir + " device=" + aArgs.device + " quant=" + str(aArgs.quant) + " decisions=" + str(len(aDs)))

	# 4a. the original first (one model in memory at a time)
	aOrig = None
	aDumped = []
	if not aArgs.no_original and os.path.exists(aArgs.original):
		aDump = tempfile.mktemp(suffix=".jsonl")
		t0 = time.time()
		o = Original(aArgs.original, aModelDir, aArgs.device, aArgs.quant, aDump)
		print("original loaded in %.0f s: %s" % (time.time() - t0, aArgs.original))
		try:
			aOrig = run(o.ask, aDs)
		finally:
			o.close()
		if os.path.exists(aDump):
			aDumped = [json.loads(l) for l in open(aDump, encoding="utf-8")]
			os.unlink(aDump)
		print("original answered in %.0f s" % (time.time() - t0))
	else:
		print("original: not compared (" + ("--no-original" if aArgs.no_original else "not found: " + aArgs.original) + ")")

	from jev3de import Jev3De
	t0 = time.time()
	aJev = Jev3De(aModelDir, device=aArgs.device, quant=aArgs.quant)
	print("Jev3De loaded in %.0f s" % (time.time() - t0))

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

	# 3. packed = alone, and the prefix cache
	t0 = time.time()
	aMine = run(lambda r: aJev.batch([it["decide"] for it in r["batch"]]) if "batch" in r else aJev.decide(r["decide"]), aDs)
	print("Jev3De answered in %.0f s" % (time.time() - t0))
	aB1, aB2, aAlone = aMine
	aDiffs = [maxDiff(a, b) for a, b in zip(aB1, aAlone)]
	aOk = max(aDiffs) <= aArgs.tol
	print(("PASS" if aOk else "FAIL") + " packed against alone: max %.5f (tolerance %.3g) per decision %s"
		% (max(aDiffs), aArgs.tol, " ".join("%.5f" % d for d in aDiffs)))
	aReport["checks"]["packed_vs_alone"] = {"ok": aOk, "max": max(aDiffs), "per_decision": aDiffs}
	aFails += not aOk
	aDiffs2 = [maxDiff(a, b) for a, b in zip(aB1, aB2)]
	aOk = max(aDiffs2) <= aArgs.tol
	print(("PASS" if aOk else "FAIL") + " batch again (start from the prefix cache): max %.5f" % max(aDiffs2))
	aReport["checks"]["prefix_cache"] = {"ok": aOk, "max": max(aDiffs2)}
	aFails += not aOk
	for d, r in zip(aDs, aB1):
		aTop = max(r, key=r.get)
		print("  %-6s %-70s -> %s %.3f" % (d["type"], d["question"][:70], aTop, r[aTop]))

	# 4b. identical to the original
	if aOrig is not None:
		# The prompts: each one the original read (TDE_DUMP_DECIDE writes the decisions of the batches and those alone, in
		# the order read; a batch writes all its prompts first), against Jev3De's
		aMinePrompts = []
		for d in aDs:
			aText, _, aCands, aKeys, _ = aJev.decidePrompt(d)
			aMinePrompts.append((aText, aCands, aKeys))
		aSeq = aMinePrompts * 3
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
		for aName, aO, aM in (("batch", aOrig[0], aB1), ("batch again", aOrig[1], aB2), ("alone", aOrig[2], aAlone)):
			aD = [maxDiff(a, b) for a, b in zip(aO, aM)]
			aOk = max(aD) == 0.0
			print(("PASS" if aOk else "FAIL") + " probabilities identical to the original (%s): max difference %.2e" % (aName, max(aD)))
			aReport["checks"]["identical_" + aName.replace(" ", "_")] = {"ok": aOk, "max": max(aD)}
			aFails += not aOk

	aReport["fails"] = aFails
	if aArgs.out:
		with open(aArgs.out, "w", encoding="utf-8") as aF:
			json.dump(aReport, aF, indent=1)
	print("ALL PASS" if not aFails else "FAILED: %d check(s)" % aFails)
	sys.exit(1 if aFails else 0)


if __name__ == "__main__":
	main()
