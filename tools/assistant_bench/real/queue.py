#!/usr/bin/env python3
"""
Runs the benches on the real application (run_real_bench.sh) for a list of models, on the graphics cards of this
machine, in the order of the list: a job takes the cards it needs (1, or 2 for a model spread over both) as they get free;
a job that waits for its cards holds the jobs after it (the order of the list is kept).

    tools/assistant_bench/real/queue.py <jobs.json>

jobs.json: [{"tag": "qwen3vl4b_4bit", "id": "4B-4bit", "bench": "plans|heldout|help", "gpus": 1, "opts": "<java options>",
"env": {"VAR": "value"}}, ...]. The file is read again at each turn: jobs can be added while it runs (a job is known by
tag + bench). Logs: log/real/<tag>/<bench>.log. The code is NOT compiled here: the jobs run build_real as it is (make
it first: run_real_bench.sh once without REAL_NO_BUILD, or its javac line); assistant_chat.py is read from src.
"""
import json, os, subprocess, sys, time

ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), "..", "..", ".."))
BENCH = os.path.join(ROOT, "tools", "assistant_bench")
CARDS = [0, 1]


def main():
	aJobsFile = sys.argv[1]
	aStarted, aRunning, aFree = set(), [], list(CARDS)
	while True:
		aJobs = json.load(open(aJobsFile, encoding="utf-8"))
		# Ended jobs give their cards back
		for aR in list(aRunning):
			if aR["p"].poll() is not None:
				aFree += aR["cards"]
				aRunning.remove(aR)
				print(time.strftime("%H:%M:%S"), "END", aR["key"], "exit", aR["p"].returncode, flush=True)
		aWaiting = [j for j in aJobs if j["tag"] + "/" + j["bench"] not in aStarted]
		if not aWaiting and not aRunning:
			print(time.strftime("%H:%M:%S"), "ALL DONE", flush=True)
			return
		if aWaiting:
			j = aWaiting[0]
			n = int(j.get("gpus", 1))
			if len(aFree) >= n:
				aFree.sort()
				aCards, aFree = aFree[:n], aFree[n:]
				aKey = j["tag"] + "/" + j["bench"]
				aLog = os.path.join(ROOT, "log", "real", j["tag"])
				os.makedirs(aLog, exist_ok=True)
				aEnv = dict(os.environ)
				aEnv.update({"REAL_TAG": j["tag"], "REAL_GPU": ",".join(map(str, aCards)), "REAL_JAVA_OPTS": j.get("opts", ""),
							 "REAL_NO_BUILD": "1", "REAL_BUILD": os.path.join(BENCH, "build_real")})
				aEnv.update(j.get("env", {}))
				p = subprocess.Popen([os.path.join(BENCH, "run_real_bench.sh"), j["id"], j["bench"]], env=aEnv,
									 stdout=open(os.path.join(aLog, j["bench"] + ".log"), "a"), stderr=subprocess.STDOUT)
				aRunning.append({"p": p, "cards": aCards, "key": aKey})
				aStarted.add(aKey)
				print(time.strftime("%H:%M:%S"), "START", aKey, "cards", aCards, flush=True)
				continue
		time.sleep(10)


if __name__ == "__main__":
	main()
