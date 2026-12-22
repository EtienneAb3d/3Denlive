#!/usr/bin/env python3
"""
Runs the benches on the real application (run_real_bench.sh) for a list of models, on the graphics cards of this
machine, in the order of the evaluations (order_jobs.rank(): the models with a LoRA adapter first, then from the best to
the worst of their latest evaluation, then the models never measured; a job of commands keeps its place in the list):
a job takes the cards it needs (1, or 2 for a model spread over both) as they get free; a job that waits for its cards
holds the jobs after it (the order is kept).

    tools/assistant_bench/real/queue.py <jobs.json> [--from <tag/bench>]

--from: a queue started again (killed): the jobs before that one in the list as it is at the start are taken as done
(never run); the jobs added later run as usual. Start it detached (setsid nohup ... &), so that it survives the session
that starts it (a reload of VS Code / Claude killed the queue, a background task of its session, 2026-12-15).

jobs.json: [{"tag": "qwen3vl4b_4bit", "id": "4B-4bit", "bench": "plans|heldout|help", "gpus": 1, "opts": "<java options>",
"env": {"VAR": "value"}}, ...]. The file is read again at each turn: jobs can be added while it runs (a job is known by
tag + bench). Logs: log/real/<tag>/<bench>.log. The code is NOT compiled here: the jobs run build_real as it is (make
it first: run_real_bench.sh once without REAL_NO_BUILD, or its javac line); assistant_chat.py is read from src.
"""
import json, os, subprocess, sys, time

ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), "..", "..", ".."))
BENCH = os.path.join(ROOT, "tools", "assistant_bench")
CARDS = [0, 1]


ORDER = {"key": None, "jobs": None}


def ordered(aWaiting, aEnded):
	"""The jobs waiting in the order of the evaluations (order_jobs.rank()), computed again when the jobs waiting change or a
	job ends (its results move its model); the order of the list when it cannot be computed"""
	aKey = (tuple(j["tag"] + "/" + j["bench"] for j in aWaiting), aEnded)
	if ORDER["key"] != aKey:
		try:
			sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
			import order_jobs
			ORDER["jobs"] = order_jobs.rank(aWaiting)
		except Exception as e:
			print(time.strftime("%H:%M:%S"), "ORDER not computed (" + str(e) + "): the order of the list", flush=True)
			ORDER["jobs"] = aWaiting
		ORDER["key"] = aKey
	return ORDER["jobs"]


def main():
	aJobsFile = sys.argv[1]
	aStarted, aRunning, aFree = set(), [], list(CARDS)
	if len(sys.argv) > 3 and sys.argv[2] == "--from":
		aKeys = [j["tag"] + "/" + j["bench"] for j in json.load(open(aJobsFile, encoding="utf-8"))]
		if sys.argv[3] not in aKeys:
			raise SystemExit("queue: no job " + sys.argv[3] + " in " + aJobsFile)
		aStarted.update(aKeys[:aKeys.index(sys.argv[3])])
		print(time.strftime("%H:%M:%S"), "FROM", sys.argv[3], "(" + str(len(aStarted)) + " jobs before it taken as done)", flush=True)
	while True:
		aJobs = json.load(open(aJobsFile, encoding="utf-8"))
		# Ended jobs give their cards back
		for aR in list(aRunning):
			if aR["p"].poll() is not None:
				aFree += aR["cards"]
				aRunning.remove(aR)
				print(time.strftime("%H:%M:%S"), "END", aR["key"], "exit", aR["p"].returncode, flush=True)
		aWaiting = ordered([j for j in aJobs if j["tag"] + "/" + j["bench"] not in aStarted], len(aStarted) - len(aRunning))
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
