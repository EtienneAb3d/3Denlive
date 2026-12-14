#!/usr/bin/env python3
"""
The expected answers of the decisions no teacher answered in the logs (needs_teacher.jsonl of make_dataset.py: mostly
the states the smaller models made, those the student meets): the teacher model reads them offline through
assistant_chat.py itself (the same prompts, batches and readout as in the application), each choice in the order logged
and in the reverse order.

    <python of the environment> score_teacher.py [--data assistant_train_data] [--model-dir <teacher>] [--quant 4]
        [--name qwen3vl4b_4bit] [--input needs_teacher.jsonl] [--limit N] [--part K/N]

Writes <data>/teacher_scores_<name>.jsonl ({key, model, weight, orders: [[keys in the order read, {key: p}], ...]}),
read by make_dataset.py (run it again after). --part K/N: the K-th of N parts (by screenshot, so that the batches stay
whole), written into teacher_scores_<name>_p<K>.jsonl: one process a card. Goes on where it stopped (the keys already scored are skipped). The cards:
those of CUDA_VISIBLE_DEVICES (a job of the queue: its card).
"""
import argparse
import json
import os
import subprocess
import sys
import time

HERE = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.abspath(os.path.join(HERE, "..", "..", ".."))
SCRIPT = os.path.join(ROOT, "src", "com", "cubaix", "TDenlive", "res", "ai", "assistant_chat.py")


class Server:
	"""assistant_chat.py run as the application runs it: one JSON request a line, RESULT / FAIL"""

	def __init__(self, aArgs):
		aCmd = [sys.executable, "-u", "-s", SCRIPT, "--model-dir", aArgs.model_dir, "--max-tokens", "64", "--device", "auto"]
		if aArgs.quant:
			aCmd += ["--quant", str(aArgs.quant)]
		aCmd += aArgs.extra
		self.p = subprocess.Popen(aCmd, stdin=subprocess.PIPE, stdout=subprocess.PIPE, stderr=open(aArgs.stderr, "a"),
			text=True, encoding="utf-8", bufsize=1)
		self.wait()

	def wait(self):
		while True:
			aL = self.p.stdout.readline()
			if not aL:
				raise RuntimeError("the script ended (see its stderr)")
			aL = aL.rstrip("\n")
			if aL.startswith("STATUS AssistantReady"):
				return None
			if aL.startswith("RESULT "):
				aR = json.loads(aL[7:])
				self.wait()
				return aR
			if aL.startswith("FAIL") or aL.startswith("ERROR"):
				aR = aL
				if aL.startswith("ERROR"):
					raise RuntimeError(aL)
				self.wait()
				raise RuntimeError(aR)

	def ask(self, aReq):
		self.p.stdin.write(json.dumps(aReq, ensure_ascii=False) + "\n")
		self.p.stdin.flush()
		return self.wait()

	def close(self):
		try:
			self.p.stdin.close()
			self.p.wait(30)
		except Exception:
			self.p.kill()


def decideOf(x, aOrder, aImage):
	"""The decision request of a sample in an order of its options"""
	d = {"type": x["type"], "state": x["state"], "question": x["question"], "image": aImage}
	if x["type"] == "choice":
		d["options"] = {k: v for k, v in aOrder}
	elif x["type"] == "score":
		d["options"] = [v for _, v in aOrder]
	return d


def main():
	aP = argparse.ArgumentParser()
	aP.add_argument("--data", default=os.path.join(ROOT, "assistant_train_data"))
	aP.add_argument("--model-dir", default=os.path.expanduser("~/3Denlive/Models/Qwen3-VL-4B-Instruct"))
	aP.add_argument("--quant", type=int, default=4)
	aP.add_argument("--name", default="qwen3vl4b_4bit")
	aP.add_argument("--weight", type=float, default=1.0)
	aP.add_argument("--input", default=None, help="default: <data>/needs_teacher.jsonl")
	aP.add_argument("--limit", type=int, default=0)
	aP.add_argument("--batch", type=int, default=12)
	aP.add_argument("--extra", nargs="*", default=[], help="other arguments of assistant_chat.py")
	aP.add_argument("--part", default=None, help="K/N: the K-th of N parts (0-based)")
	aArgs = aP.parse_args()
	aData = os.path.abspath(aArgs.data)
	aName = aArgs.name + ("_p" + aArgs.part.split("/")[0] if aArgs.part else "")
	aOutPath = os.path.join(aData, "teacher_scores_" + aName + ".jsonl")
	aArgs.stderr = os.path.join(aData, "teacher_scores_" + aName + ".stderr.log")
	aDone = set()
	import glob
	for f in glob.glob(os.path.join(aData, "teacher_scores_" + aArgs.name + "*.jsonl")):
		for l in open(f, encoding="utf-8"):
			if l.strip():
				aDone.add(json.loads(l)["key"])
	aIn = [json.loads(l) for l in open(aArgs.input or os.path.join(aData, "needs_teacher.jsonl"), encoding="utf-8") if l.strip()]
	aIn = [x for x in aIn if x["key"] not in aDone]
	if aArgs.limit:
		aIn = aIn[:aArgs.limit]
	# The decisions with the same screenshot and state together (their start read once)
	aIn.sort(key=lambda x: (x["image"], x["state"]))
	if aArgs.part:
		k, n = (int(v) for v in aArgs.part.split("/"))
		import zlib
		aIn = [x for x in aIn if zlib.crc32(x["image"].encode()) % n == k]
	print("%d decisions to score (%d already), teacher %s" % (len(aIn), len(aDone), aArgs.model_dir), flush=True)
	if not aIn:
		return
	t0 = time.time()
	aSrv = Server(aArgs)
	print("teacher loaded in %.0f s" % (time.time() - t0), flush=True)
	t0 = time.time()
	aOut = open(aOutPath, "a", encoding="utf-8")
	n = 0
	i = 0
	while i < len(aIn):
		# A batch: samples of the same screenshot, each in its orders
		aImg = aIn[i]["image"]
		aSet = []
		while i < len(aIn) and aIn[i]["image"] == aImg and len(aSet) < aArgs.batch:
			aSet.append(aIn[i])
			i += 1
		aItems = []
		aWhere = []
		for x in aSet:
			aOrds = [[tuple(o) for o in x["options"]]]
			if x["type"] == "choice" and len(x["options"]) > 1:
				aOrds.append(list(reversed(aOrds[0])))
			for aO in aOrds:
				aItems.append({"decide": decideOf(x, aO, os.path.join(aData, x["image"]))})
				aWhere.append((x, [k for k, _ in aO]))
		try:
			aR = json.loads(aSrv.ask({"batch": aItems}))
		except RuntimeError as e:
			print("batch failed:", e, flush=True)
			continue
		aBy = {}
		for (x, aKeys), r in zip(aWhere, aR):
			aBy.setdefault(x["key"], []).append([aKeys, r])
		for x in aSet:
			if x["key"] in aBy:
				aOut.write(json.dumps({"key": x["key"], "model": aArgs.name, "weight": aArgs.weight, "orders": aBy[x["key"]]}, ensure_ascii=False) + "\n")
				n += 1
		aOut.flush()
		if n and (n % 200 < len(aSet)):
			el = time.time() - t0
			print("%d / %d scored, %.2f s each, %.0f min left" % (n, len(aIn), el / n, el / n * (len(aIn) - n) / 60), flush=True)
	aOut.close()
	aSrv.close()
	print("done: %d decisions in %.0f min -> %s" % (n, (time.time() - t0) / 60, aOutPath), flush=True)


if __name__ == "__main__":
	main()
