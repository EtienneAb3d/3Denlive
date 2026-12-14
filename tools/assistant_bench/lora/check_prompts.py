#!/usr/bin/env python3
"""
Check that jev.py builds the prompts of the decisions exactly as assistant_chat.py builds them: the script started on
the CPU with TDE_DUMP_DECIDE (it writes each decision prompt before reading it), a batch of samples of the data sent,
the prompts written compared with those of jev.Prompts (text, tokens, tokens of the answers), then the script stopped.

    <python of the environment> check_prompts.py [--data assistant_train_data] [--model ~/3Denlive/Models/Qwen3-VL-2B-Instruct] [--n 12]
"""
import argparse
import json
import os
import random
import subprocess
import sys
import tempfile
import time

HERE = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.abspath(os.path.join(HERE, "..", "..", ".."))
sys.path.insert(0, HERE)
SCRIPT = os.path.join(ROOT, "src", "com", "cubaix", "TDenlive", "res", "ai", "assistant_chat.py")
import jev
from score_teacher import decideOf


def main():
	aP = argparse.ArgumentParser()
	aP.add_argument("--data", default=os.path.join(ROOT, "assistant_train_data"))
	aP.add_argument("--model", default=os.path.expanduser("~/3Denlive/Models/Qwen3-VL-2B-Instruct"))
	aP.add_argument("--n", type=int, default=12)
	aArgs = aP.parse_args()
	aAll = [json.loads(l) for l in open(os.path.join(aArgs.data, "decisions.jsonl"), encoding="utf-8")]
	aRng = random.Random(1)
	aPick = []
	for aType in ("choice", "noul", "score"):
		aL = [x for x in aAll if x["type"] == aType and x.get("image")]
		aPick += aRng.sample(aL, min(len(aL), aArgs.n // 3))
	# A choice of many options (two-letter identifiers are not reached: at most 26 options here)
	aMany = max((x for x in aAll if x["type"] == "choice"), key=lambda x: len(x["options"]))
	aPick.append(aMany)
	aDump = tempfile.mktemp(suffix=".jsonl")
	aEnv = dict(os.environ, TDE_DUMP_DECIDE=aDump)
	p = subprocess.Popen([sys.executable, "-u", "-s", SCRIPT, "--model-dir", aArgs.model, "--device", "cpu"], stdin=subprocess.PIPE,
		stdout=subprocess.PIPE, stderr=subprocess.DEVNULL, text=True, env=aEnv)
	while "AssistantReady" not in p.stdout.readline():
		pass
	aItems = [{"decide": decideOf(x, [tuple(o) for o in x["options"]], os.path.join(aArgs.data, x["image"]))} for x in aPick]
	# One decision alone too (decide(), not a batch)
	p.stdin.write(json.dumps({"batch": aItems}) + "\n")
	p.stdin.flush()
	t0 = time.time()
	while time.time() - t0 < 600:
		if os.path.exists(aDump) and sum(1 for _ in open(aDump)) >= len(aItems):
			break
		time.sleep(1)
	p.kill()
	aGot = [json.loads(l) for l in open(aDump, encoding="utf-8")]
	os.unlink(aDump)
	aPr = jev.Prompts(aArgs.model)
	aOk = 0
	for x, g in zip(aPick, aGot):
		aText, aCands, aKeys, aTemp = aPr.build(x["type"], x["state"], x["question"], jev.optionsFor(x, [tuple(o) for o in x["options"]]),
			os.path.join(aArgs.data, x["image"]))
		aSame = aText == g["text"] and aCands == g["cands"] and aKeys == g["keys"] and aPr.ids(aText) == aPr.ids(g["text"])
		aOk += aSame
		if not aSame:
			i = next((k for k in range(min(len(aText), len(g["text"]))) if aText[k] != g["text"][k]), min(len(aText), len(g["text"])))
			print("DIFFERENT (%s): ...%r... vs ...%r..." % (x["type"], aText[max(0, i - 80):i + 80], g["text"][max(0, i - 80):i + 80]))
	print("%d / %d prompts identical (%d tokens for the first)" % (aOk, len(aPick), len(aPr.ids(aGot[0]["text"]))))
	sys.exit(0 if aOk == len(aPick) else 1)


if __name__ == "__main__":
	main()
