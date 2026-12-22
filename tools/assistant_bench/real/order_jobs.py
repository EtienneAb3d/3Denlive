#!/usr/bin/env python3
"""
The order of the evaluations: the jobs not run yet of the queue, the models served by llama.cpp first (the models of
the application on every platform), the ones with a LoRA adapter first among them, each group from the best to the worst
of its latest evaluation (the plans exact of the latest version of the code that ran them whole, as the tables of
MODELS.md), then the models never measured (in the order of the list); then the models of another engine that run on
every platform, in the same order. The retired models (report.retired(): a model llama.cpp serves evaluated only through
it, a model that does not run on every platform) are not run: left out. A job of commands (bench "cmd": a training, a
scoring...) stays where it is: the jobs after it in the list wait for it (an adapter trained before its bench). The
benches of one model stay together, in their order.

    tools/assistant_bench/real/order_jobs.py [jobs.json] [--dry]

Rewrites jobs.json (atomically) with those jobs in that order; queue.py takes its next job in the same order (rank()),
so that a job added at the end of the list still runs at its place.
"""
import json, os, sys

REAL = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, REAL)
import report as R


def scores():
	"""Model (report.base()) -> its plans exact in its latest whole run, for the models measured whole"""
	aCases = R.cases()
	aJobs, aRefs = R.jobs(), R.references()
	aR = {}
	for aK, aRuns in R.groups(aJobs, aRefs).items():
		aWhole = [t for t, j in aRuns if R.complete(R.stats(t, aCases)["plans"])]
		if aWhole:
			aR[aK] = R.stats(aWhole[-1], aCases)["plans"]["pass"]
	return aR


def rank(aWaiting, aScores=None):
	"""The jobs waiting in the order of the evaluations (see above); a job of commands keeps its place"""
	if aScores is None:
		aScores = scores()
	aOut, aSeg = [], []
	aRetired = R.retired({j["tag"]: j for j in aWaiting} | R.allJobs())

	def flush():
		aFirst = {}
		for k, j in enumerate(aSeg):
			aFirst.setdefault(j["tag"], k)

		def key(j):
			s = aScores.get(R.base(j))
			return (0 if R.engine(j) == "llama.cpp" else 1, 0 if R.lora(j) else 1, 0 if s is not None else 1, -(s or 0), aFirst[j["tag"]])
		aOut.extend(sorted((j for j in aSeg if j["tag"] not in aRetired), key=key))
		aSeg.clear()
	for j in aWaiting:
		if j.get("bench") == "cmd":
			flush()
			aOut.append(j)
		else:
			aSeg.append(j)
	flush()
	return aOut


def main():
	aArgs = [a for a in sys.argv[1:] if not a.startswith("--")]
	aFile = aArgs[0] if aArgs else os.path.join(REAL, "jobs.json")
	aJobs = json.load(open(aFile, encoding="utf-8"))
	aWait = R.queuedKeys()
	aKept = [j for j in aJobs if j["tag"] + "/" + j["bench"] not in aWait]
	aNew = aKept + rank([j for j in aJobs if j["tag"] + "/" + j["bench"] in aWait])
	aRetired = R.retired()
	for j in aJobs:
		if j["tag"] + "/" + j["bench"] in aWait and j["tag"] in aRetired:
			print("removed from the queue (retired: %s): %s/%s" % (aRetired[j["tag"]], j["tag"], j["bench"]))
	aScores = scores()
	for j in aNew[len(aKept):]:
		print("%-34s %-8s %s" % (j["tag"], j["bench"], "LoRA" if R.lora(j) else aScores.get(R.base(j), "-")))
	if "--dry" in sys.argv:
		return
	with open(aFile + ".tmp", "w", encoding="utf-8") as f:
		json.dump(aNew, f, indent=1, ensure_ascii=False)
		f.write("\n")
	os.replace(aFile + ".tmp", aFile)


if __name__ == "__main__":
	main()
