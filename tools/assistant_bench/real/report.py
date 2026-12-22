#!/usr/bin/env python3
"""
The report of the benches on the real application, in tools/assistant_bench/MODELS.md: the results table and one
section per model, made from log/real/<tag>/<bench>/results.jsonl, real/jobs.json and log/real/queue.log. The analysis
of a model is written by hand in real/notes/<tag>.md and included as it is. Only the parts of MODELS.md between its
markers are rewritten, the rest of the file is kept:
- <!-- tutos:begin --> ... <!-- tutos:end -->: the bench since 2.0.181, the tutorials of the assistant (tutosTable(),
  from real/tuto_bench.py: steps right, same montage, questions right); the tables below it come from the test set
  before (plans, held-out, help on the older worlds): every row of them has the state OBSOLETE (greyed in MODELS.html),
  kept until the model is run on the tutorials;
- <!-- latest:begin --> ... <!-- latest:end -->: the main table, one row per model (base(): its name and its precision
  without the version of the code), each bench from the latest version of the code that ran it whole (latest()), the
  versions in "Code tested" (version(): "version" of the entry, else VERSION.txt of its build), the models waiting in
  the queue too;
- <!-- results-drawn:begin --> ... <!-- results-drawn:end -->: the same for the models whose decisions are drawn;
- <!-- lora-jobs:begin --> ... <!-- lora-jobs:end -->: the jobs of commands of the queue (bench "cmd": the preparation
  of the LoRA adapters, never a model) with their state, then the trainings they made (assistant_train_data/adapters:
  the trials and the final adapters, their steps, their measures on the validation), apart from the benches;
- <!-- results-lora:begin --> ... <!-- results-lora:end -->: the same for the models optimized by a LoRA adapter (an
  entry with "lora" in jobs.json: {"mode": "decide" | "arbitrate", "adapter": what it was trained on, "base": the tag of
  the run of the same model without adapter on the same code, compared}), with the gain over that base run;
- <!-- results:begin --> ... <!-- results:end -->: the history at the end of the document, every run (tag) of every
  model, oldest version first (the name of the markers of the first table, which an older report.py still running
  keeps writing: its table then goes into the history, never over the main table);
- <!-- reports:begin --> ... <!-- reports:end -->: one section per run.
A table whose markers are missing is not written (but the history and the sections). MODELS.html (models_html.py,
easier to read: navigation, tables sorted by a click, scores as bars, progress by version, runs folded) is made again
from MODELS.md at each report.

    tools/assistant_bench/real/report.py            once
    tools/assistant_bench/real/report.py --watch    while the queue runs (started with it): every 2 s the memory of the
                                                    cards given to each job running (nvidia-smi), the report made again
                                                    when a result or the queue changes; ends with the queue

References (real/references.json, run outside the queue: a model of an API, no card) have their sections first; a
reference run on a part of a bench says why in its "note".

Two tables: the models whose decisions are read in the way of Jevify (the probabilities of the allowed answers in one
pass: transformers, llama.cpp), and apart (between <!-- results-drawn:begin --> ... <!-- results-drawn:end -->) those
that cannot be read so, "readout": "drawn" in their entry of references.json / jobs.json (an API without logprobs:
each decision drawn several times, its probabilities = the parts of the draws, noisier near the thresholds of the
orchestrator, which were set on read probabilities); "readoutText" says how.

Columns "Parameters": read from the headers of the files of the model (GGUF, safetensors; a model of an API: the figures
its provider published, "params" of its entry): the language model, its vision encoder, a LoRA adapter, and what the names
do not say (the part of a MoE that runs for a token, the per-layer embeddings of Gemma 4: tables, nothing computed);
"Download": the files a run reads (GGUF: the model and its vision projector, as measure_vram.py chooses them), in GB of
10^9 bytes; "Quantization": how the weights are stored (GGUF: the bits a weight on average, read from the header of the file:
bytes of the tensor data x 8 / weights); "GPU memory needed, GB (observed)": a model served by llama.cpp measured again
by measure_vram.py (log/real/vram.json: its peak with the options of llama-server of that version), else the highest of
the two measures below; "GPU memory: how measured" says which (in the popup of the model in MODELS.html).

GPU memory of a model: the peak it reports ("AI GPU memory peak" in the output of its cases: torch / llama.cpp), and
the highest sum of memory.used of its cards while a job runs (log/real/<tag>/gpu_peak.json, MiB per bench, sampled every
2 s: a shorter peak may be missed; the CUDA contexts included).
"""
import glob, json, os, re, subprocess, sys, time

ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), "..", "..", ".."))
BENCH = os.path.join(ROOT, "tools", "assistant_bench")
REAL = os.path.join(BENCH, "real")
LOG = os.path.join(ROOT, "log", "real")
MODELS_MD = os.path.join(BENCH, "MODELS.md")
NOTES = os.path.join(REAL, "notes")
QUEUE_LOG = os.path.join(LOG, "queue.log")
CASES = {"plans": "cases.json", "heldout": "cases_heldout.json", "help": "help_cases.json"}
BENCHES = ("plans", "heldout", "help")
CUT = 220
# The state of a row of the benches before the tutorials (2.0.181): its test set replaced, to compute again
OBSOLETE = "obsolete: old test set, to compute again on the tutorials"
VERSIONS = {}


def load(aPath, aDefault):
	try:
		with open(aPath, encoding="utf-8") as f:
			return json.load(f)
	except Exception:
		return aDefault


def cases():
	aR = {}
	for b, f in CASES.items():
		aR[b] = {c["id"]: c for c in load(os.path.join(BENCH, f), {"cases": []})["cases"]}
	return aR


def references():
	"""The references, run outside the queue (a model of an API: no card), shown first: real/references.json, the same
	fields as a job + "api" (what is known of the model)"""
	return {j["tag"]: j for j in load(os.path.join(REAL, "references.json"), [])}


def drawn(j):
	"""Its decisions cannot be read in the way of Jevify (no probability of the answers: an API without logprobs): drawn"""
	return j.get("readout") == "drawn"


def lora(j):
	"""The LoRA adapter of a run ("lora" of its entry: mode, adapter, base), None without"""
	return j.get("lora")


def allJobs():
	"""Every model of jobs.json, retired ones included: tag -> {name, precision, id, gpus, opts}; the jobs of commands
	(bench "cmd": the training of the LoRA adapters, the scoring by a teacher...) are no model"""
	aR = {}
	for j in load(os.path.join(REAL, "jobs.json"), []):
		# The training bench (cases_train.json: the decisions the LoRA adapter learns) is no measure of a model
		if j.get("bench") in ("cmd", "train"):
			continue
		if j["tag"] not in aR:
			aR[j["tag"]] = j
	return aR


def jobs():
	"""The models evaluated, in the order of jobs.json (allJobs() without the retired ones: retired())"""
	aR = allJobs()
	aOut = retired(aR)
	return {t: j for t, j in aR.items() if t not in aOut}


def family(j):
	"""The model whatever its engine and its quantization: its name without the adapter ("Qwen3-VL-2B-Instruct")"""
	return re.sub(r"\s*\+\s*LoRA$", "", j.get("name", j["tag"]))


def engine(j):
	"""What serves it: llama.cpp (a GGUF file), api, else transformers"""
	if j.get("api"):
		return "api"
	return "llama.cpp" if ggufFile(j)[0] else "transformers"


# One line per platform (<br>: the column stays narrow)
PLATFORMS = {
	"llama.cpp": "Linux x64, arm64: llama.cpp (CUDA, Vulkan, CPU)<br>Windows x64: llama.cpp (CUDA, Vulkan, CPU)<br>macOS Apple Silicon: llama.cpp (Metal)",
	"transformers": "Linux x64, arm64: transformers (CUDA, CPU)<br>Windows x64: transformers (CUDA, CPU)<br>macOS Apple Silicon: transformers (MPS)",
	"api": "every platform: API (network)",
}


def platforms(j):
	"""The platforms where it runs and the engine on each (the builds of llama.cpp the application installs, ai.LlamaCpp:
	no Intel Mac nor Windows arm64, as the assistant)"""
	return PLATFORMS.get(engine(j), "?")


def retired(aAll=None):
	"""The models no longer evaluated nor shown in the tables: tag -> reason. A model llama.cpp serves on every platform is
	evaluated only through it (its transformers runs, bf16 / nf4 / AWQ, retired: one engine per model); a model that does not
	run on every platform is retired (nf4 of bitsandbytes: NVIDIA cards only); a model retired by hand: "retired": "<reason>"
	in its jobs of jobs.json: left out of the report entirely, its results kept in log/real"""
	if aAll is None:
		aAll = allJobs()
	aLlama = {family(j) for j in aAll.values() if engine(j) == "llama.cpp"}
	aR = {}
	for t, j in aAll.items():
		e = engine(j)
		if j.get("retired"):
			aR[t] = j["retired"]
		elif e == "transformers" and family(j) in aLlama:
			aR[t] = "served by llama.cpp on every platform: only its GGUF versions are evaluated"
		elif e == "transformers" and j["id"].endswith("-4bit") and not quantConfig(j):
			aR[t] = "4 bits nf4 of bitsandbytes: NVIDIA cards only"
	return aR


def queueState():
	"""tag/bench -> ("running", cards) or ("done", exit code), from queue.log"""
	aR = {}
	try:
		for l in open(QUEUE_LOG, encoding="utf-8"):
			m = re.match(r"\S+ START (\S+) cards \[([0-9, ]*)\]", l)
			if m:
				aR[m.group(1)] = ("running", [int(x) for x in m.group(2).split(",") if x.strip()])
			m = re.match(r"\S+ END (\S+) exit (-?\d+)", l)
			if m:
				aR[m.group(1)] = ("done", int(m.group(2)))
			# A job stopped by hand (a line "STOPPED <tag>/<bench> ..." written into queue.log): not running any more
			m = re.match(r"\S+ STOPPED (\S+/\S+)", l)
			if m and m.group(1) in aR and aR[m.group(1)][0] == "running":
				aR[m.group(1)] = ("done", -9)
			# A queue started again (FROM), ended (ALL DONE) or stopped by hand ("STOPPED by hand: ..."): the jobs still
			# said running were killed with the queue before (the cards sampled meanwhile hold other programs: the vLLM
			# runs of the engine evaluation were counted as 11.1 GB of the 2B in 4 bits + LoRA of 2.0.171)
			elif re.match(r"\S+ (FROM |ALL DONE|STOPPED)", l):
				for k, v in list(aR.items()):
					if v[0] == "running":
						aR[k] = ("done", -9)
	except FileNotFoundError:
		pass
	return aR


def queueTimes():
	"""tag/bench -> {"start", "end"} (the times of its last START / END lines of queue.log, HH:MM:SS)"""
	aR = {}
	try:
		for l in open(QUEUE_LOG, encoding="utf-8"):
			m = re.match(r"(\S+) (START|END) (\S+) ", l)
			if m:
				aT = aR.setdefault(m.group(3), {})
				if m.group(2) == "START":
					aT.clear()
				aT[m.group(2).lower()] = m.group(1)
	except FileNotFoundError:
		pass
	return aR


def minutes(aFrom, aTo=None):
	"""Minutes from aFrom to aTo (HH:MM:SS; aTo None: now), a day later when aTo is before aFrom"""
	def sec(x):
		h, m, s = (int(v) for v in x.split(":"))
		return h * 3600 + m * 60 + s
	aB = sec(aTo) if aTo else sec(time.strftime("%H:%M:%S"))
	return ((aB - sec(aFrom)) % 86400) / 60.0


def duration(aMin):
	return "%d min" % round(aMin) if aMin < 90 else "%.1f h" % (aMin / 60)


PIPELINE_STEPS = {"teacher": "decisions without teacher scored by Qwen3-VL-4B 4 bits",
	"data": "data made again, ideal targets", "smoke": "short training (64 samples)",
	"sweep": "trials (learning rate, duration, raw teachers compared), then the final adapters",
	"trials": "trials (learning rate, duration)", "final": "final adapters"}
ADAPTERS = os.path.join(ROOT, "assistant_train_data", "adapters")


def loraJobsTable(aQ):
	"""The jobs of commands of the queue (bench "cmd": the preparation of the LoRA adapters), in the order of jobs.json; a
	job with "report": false (the evaluation of the engines, run_engine_quant.sh) left out"""
	aTimes = queueTimes()
	aOut = ["| Job | Steps | Cards | Started | Ended | Duration | Status |", "|---|---|---|---|---|---|---|"]
	for j in load(os.path.join(REAL, "jobs.json"), []):
		if j.get("bench") != "cmd" or j.get("report") is False:
			continue
		aKey = j["tag"] + "/cmd"
		aCmd = j.get("env", {}).get("REAL_CMD", "")
		m = re.search(r"pipeline\.sh\s*(.*)$", aCmd)
		aSteps = "; ".join(PIPELINE_STEPS.get(x, x) for x in (m.group(1).split() if m else [])) or "`%s`" % aCmd
		st, t = aQ.get(aKey), aTimes.get(aKey, {})
		if st is None:
			aStatus, aDur = "waiting", "—"
		elif st[0] == "running":
			aStatus, aDur = "running on cards %s" % ", ".join(map(str, st[1])), duration(minutes(t["start"])) if t.get("start") else "—"
		else:
			aStatus = "done" if st[1] == 0 else "ended with exit %d" % st[1]
			aDur = duration(minutes(t["start"], t["end"])) if t.get("start") and t.get("end") else "—"
		aOut.append("| %s | %s | %d | %s | %s | %s | %s |" % (j["tag"], aSteps, j.get("gpus", 1), t.get("start", "—"),
			t.get("end", "—") if st and st[0] == "done" else "—", aDur, aStatus))
	if len(aOut) == 2:
		aOut.append("| (no job) |" + " |" * 6)
	return "\n".join(aOut)


def pct(v):
	return "—" if v is None else "%.1f %%" % (100 * v)


def trainingOuts():
	"""The --out folders of the train_lora.py processes alive (/proc of this machine); None when they cannot be read.
	A training killed (the queue stopped, a reload of VS Code) is "stopped" at once, not "running" while its log is
	recent"""
	try:
		aR = set()
		for p in glob.glob("/proc/[0-9]*/cmdline"):
			try:
				a = open(p, "rb").read().split(b"\0")
			except OSError:
				continue
			if any(x.endswith(b"train_lora.py") for x in a) and b"--out" in a:
				i = a.index(b"--out")
				if i + 1 < len(a):
					aR.add(os.path.realpath(a[i + 1].decode("utf-8", "replace")))
		return aR
	except Exception:
		return None


def trainingsTable():
	"""The trainings of the adapters (the folders of assistant_train_data/adapters holding a train.log): settings, steps,
	measures on the validation (the clear decisions: the model alone -> with the adapter; against the truth of ideal.py;
	the best arbitration), state"""
	aOut = ["| Training | Targets learned | Learning rate | Passes | Training samples | Steps | Validation samples | Right on the validation, alone -> adapter | Right against the truth, alone -> adapter | Best arbitration (threshold) | Status |",
			"|---|---|---|---|---|---|---|---|---|---|---|"]
	aDirs = sorted(glob.glob(os.path.join(ADAPTERS, "*", "train.log")) + glob.glob(os.path.join(ADAPTERS, "*", "*", "train.log")), key=mtime)
	aAlive = trainingOuts()
	for aLogF in aDirs:
		aDir = os.path.dirname(aLogF)
		aName = os.path.relpath(aDir, ADAPTERS)
		aTxt = open(aLogF, encoding="utf-8", errors="replace").read()
		aJson = load(os.path.join(aDir, "train.json"), None)
		aArgs = (aJson or {}).get("args", {})
		m = re.search(r"samples: train (\d+), validation (\d+), test \d+(?:; targets (\S+),)?", aTxt)
		aTrain, aVal, aTargets = (m.group(1), m.group(2), m.group(3) or "decisions.jsonl") if m else ("—", "—", aArgs.get("decisions", "—"))
		m = re.search(r"steps (\d+) \(warm-up \d+\), batch \d+ samples, lr (\S+), (\S+) passes", aTxt)
		aTotal, aLr, aPasses = (m.group(1), m.group(2), m.group(3)) if m else ("?", "—", "—")
		aSteps = re.findall(r"^step (\d+)/(\d+) .*?([0-9.]+) min left", aTxt, re.M)
		v = ((aJson or {}).get("evals") or [{}])[-1].get("validation") or {}
		aArb = [(k.split("@")[1], x) for k, x in v.items() if k.startswith("acc_arbitrate@")]
		aBest = max(aArb, key=lambda x: x[1]) if aArb else None
		if aJson:
			aStatus, aDone = "done", "%d / %s" % (len(aJson.get("steps", [])), aTotal)
		elif re.search(r"Traceback|Error", aTxt) and time.time() - mtime(aLogF) > 60:
			aStatus, aDone = "ended with an error", "%s / %s" % (aSteps[-1][0] if aSteps else 0, aTotal)
		elif (os.path.realpath(aDir) in aAlive) if aAlive is not None else (time.time() - mtime(aLogF) < 1800):
			aStatus = "running" + (" (%s min left)" % aSteps[-1][2] if aSteps else " (loading, measuring)")
			aDone = "%s / %s" % (aSteps[-1][0] if aSteps else 0, aTotal)
		else:
			aStatus, aDone = "stopped", "%s / %s" % (aSteps[-1][0] if aSteps else 0, aTotal)
		aOut.append("| %s | %s | %s | %s | %s | %s | %s | %s | %s | %s | %s |" % (aName, aTargets.replace(".jsonl", ""), aLr, aPasses, aTrain, aDone, aVal,
			"%s -> %s" % (pct(v.get("acc_base")), pct(v.get("acc_lora"))) if v else "—",
			("%s -> %s (%d)" % (pct(v.get("acc_truth_base")), pct(v.get("acc_truth_lora")), v["truth_n"])) if v.get("truth_n") else "—",
			("%s (%s)" % (pct(aBest[1]), aBest[0])) if aBest else "—", aStatus))
	if len(aOut) == 2:
		aOut.append("| (no training yet) |" + " |" * 10)
	return "\n".join(aOut)


def results(aTag, aBench):
	"""The last result of each case (a case run again replaces the line before)"""
	aR = {}
	aPath = os.path.join(LOG, aTag, aBench, "results.jsonl")
	if os.path.exists(aPath):
		for l in open(aPath, encoding="utf-8"):
			if l.strip():
				try:
					x = json.loads(l)
					aR[x["id"]] = x
				except Exception:
					pass
	return aR


def loadedAs(aTag):
	"""What the application said it loaded (the first case that kept its output)"""
	aLines = []
	for f in sorted(glob.glob(os.path.join(LOG, aTag, "*", "*.out")))[:3]:
		for l in open(f, encoding="utf-8", errors="replace"):
			l = l.strip()
			if ((l.startswith("AI assistant:") and (" on the GPU" in l or " on the CPU" in l)) or "Assistant model:" in l or "images read by" in l or "text only" in l
					or "Assistant images:" in l) and l not in aLines:
				aLines.append(l)
		# The name of that line is the one of the id of the job (its memory class), not the model of the folder
		# loaded (-Dtde.assistantModelDir): only where it runs is kept
		aLines = [re.sub(r"^AI assistant: .*? (on the (GPU|CPU))", r"AI assistant \1", x) for x in aLines]
		if aLines:
			break
	return aLines


def cut(aText, aN=CUT):
	aText = str(aText).replace("\n", " ")
	return aText if len(aText) <= aN else aText[:aN - 1] + "…"


def frac(a, n):
	return "%d / %d" % (a, n)


def stats(aTag, aCases):
	"""Totals of a model: per bench, the counts, the times, the errors"""
	aS = {}
	for b in BENCHES:
		r = results(aTag, b)
		ok = [x for x in r.values() if "error" not in x]
		s = {"n": len(r), "total": len(aCases[b]), "errors": [x for x in r.values() if "error" in x],
			"timeouts": sum(1 for x in ok if x.get("timeout")), "r": r,
			"ms": sum(x["ms"] for x in ok) / max(1, len(ok)) / 1000 if ok else None,
			"load": sum(x["loadMs"] for x in ok) / max(1, len(ok)) / 1000 if ok else None}
		if b == "help":
			q = [x for x in ok if not x.get("do")]
			d = [x for x in ok if x.get("do")]
			s.update({"q": len(q), "routed": sum(1 for x in q if x.get("routed")), "docs": sum(1 for x in q if x.get("docs")),
					"answer": sum(1 for x in q if x.get("answer")), "all": sum(1 for x in q if x.get("pass")),
					"d": len(d), "kept": sum(1 for x in d if x.get("pass")),
					"qTotal": sum(1 for c in aCases[b].values() if not c.get("do")),
					"dTotal": sum(1 for c in aCases[b].values() if c.get("do"))})
		else:
			s.update({"pass": sum(1 for x in ok if x.get("pass")), "actions": sum(1 for x in ok if x.get("actions"))})
		aS[b] = s
	return aS


def status(aTag, aQ, aS):
	"""The state of a run: "done", or what it has not ended yet (its benches in the queue)"""
	aRefs = references()
	j = aRefs.get(aTag) or jobs().get(aTag, {"tag": aTag, "id": "?"})
	p = pending(aTag, j, aQ, aS, jobBenches(), aRefs)
	return ("reference, " if aTag in aRefs else "") + (p or "done")


def peak(aTag):
	"""GB: the peak the model reports (torch / llama.cpp, "AI GPU memory peak" of the output of the cases), else the
	memory sampled on its cards"""
	aMax = None
	for f in glob.glob(os.path.join(LOG, aTag, "*", "*.out")):
		for l in open(f, encoding="utf-8", errors="replace"):
			m = re.search(r"AI GPU memory peak: assistant ([0-9]+[.,]?[0-9]*) GB", l)
			if m:
				v = float(m.group(1).replace(",", "."))
				aMax = v if aMax is None else max(aMax, v)
	if aMax is not None:
		return aMax
	p = load(os.path.join(LOG, aTag, "gpu_peak.json"), {})
	return max(p.values()) / 1024 if p else None


GGUF_TYPES = {0: "F32", 1: "F16", 2: "Q4_0", 3: "Q4_1", 6: "Q5_0", 7: "Q5_1", 8: "Q8_0", 9: "Q8_1", 10: "Q2_K", 11: "Q3_K",
	12: "Q4_K", 13: "Q5_K", 14: "Q6_K", 15: "Q8_K", 16: "IQ2_XXS", 17: "IQ2_XS", 18: "IQ3_XXS", 19: "IQ1_S", 20: "IQ4_NL",
	21: "IQ3_S", 22: "IQ2_S", 23: "IQ4_XS", 24: "I8", 25: "I16", 26: "I32", 27: "I64", 28: "F64", 29: "IQ1_M", 30: "BF16",
	34: "TQ1_0", 35: "TQ2_0", 39: "MXFP4", 40: "NVFP4", 41: "Q1_0", 42: "Q2_0", 43: "F8_E4M3"}


GGUF_INFO_V = 2


def ggufPart(aName):
	"""What a tensor of a GGUF file is, by the names of llama.cpp: "experts" (the routed experts of a MoE, blk.N.ffn_*_exps:
	only expert_used_count of expert_count run for a token; the shared experts, _shexp, always run), "per-layer embeddings"
	(Gemma 3n / 4: a table read per token and per layer, nothing computed), "embeddings" (token_embd, output: the tables of
	the vocabulary), "vision" / "audio" / "projector" (an mmproj file: v.*, a.*, mm.*), else "layers" (the other tensors)"""
	if "_exps." in aName or aName.endswith("_exps"):
		return "experts"
	if aName.startswith("per_layer_token_embd"):
		return "per-layer embeddings"
	if aName.split(".")[0] in ("token_embd", "output"):
		return "embeddings"
	aHead = aName.split(".")[0]
	return {"v": "vision", "a": "audio", "mm": "projector"}.get(aHead, "layers")


def ggufInfo(aPath):
	"""The tensors of a GGUF file read from its header: weights (elements), bytes of their data, elements per type.
	Cached by path / size / date in log/real/gguf_info.json (the vocabulary of the header takes a few seconds)"""
	import struct
	aCache = os.path.join(LOG, "gguf_info.json")
	c = load(aCache, {})
	st = os.stat(aPath)
	aKey = "%s|%d|%d" % (aPath, st.st_size, int(st.st_mtime))
	if aKey in c and c[aKey].get("v") == GGUF_INFO_V:
		return c[aKey]
	with open(aPath, "rb") as f:
		def rd(fmt):
			n = struct.calcsize(fmt)
			return struct.unpack("<" + fmt, f.read(n))
		def string():
			n, = rd("Q")
			return f.read(n).decode("utf-8", "replace")
		SIZES = {0: "B", 1: "b", 2: "H", 3: "h", 4: "I", 5: "i", 6: "f", 7: "?", 10: "Q", 11: "q", 12: "d"}
		def value(t):
			if t == 8:
				return string()
			if t == 9:
				at, n = rd("I")[0], rd("Q")[0]
				if at in SIZES:
					f.seek(struct.calcsize(SIZES[at]) * n, 1)
					return None
				return [value(at) for _ in range(n)]
			return rd(SIZES[t])[0]
		if f.read(4) != b"GGUF":
			return None
		aVer, = rd("I")
		aNT, aNKV = rd("QQ")
		aAlign = 32
		aKv = {}
		for _ in range(aNKV):
			k = string()
			t, = rd("I")
			v = value(t)
			if k == "general.alignment":
				aAlign = v
			if k == "general.architecture" or k.endswith((".expert_count", ".expert_used_count", ".projector_type")):
				aKv[k] = v
		aElems, aTypes, aParts = 0, {}, {}
		for _ in range(aNT):
			aTn = string()
			nd, = rd("I")
			n = 1
			for d in rd("Q" * nd):
				n *= d
			t, = rd("I")
			rd("Q")
			aElems += n
			aName = GGUF_TYPES.get(t, "type %d" % t)
			aTypes[aName] = aTypes.get(aName, 0) + n
			aP = ggufPart(aTn)
			aParts[aP] = aParts.get(aP, 0) + n
		aStart = (f.tell() + aAlign - 1) // aAlign * aAlign
	aArch = aKv.get("general.architecture", "")
	r = {"v": GGUF_INFO_V, "elements": aElems, "bytes": st.st_size - aStart, "types": aTypes, "parts": aParts,
		"experts": aKv.get(aArch + ".expert_count"), "expertsUsed": aKv.get(aArch + ".expert_used_count"),
		"projectors": [v for k, v in aKv.items() if k.endswith(".projector_type")]}
	c[aKey] = r
	with open(aCache + ".tmp", "w") as g:
		json.dump(c, g)
	os.replace(aCache + ".tmp", aCache)
	return r


def modelDir(j):
	m = re.search(r"-Dtde\.assistantModelDir=(\S+)", j.get("opts", ""))
	return m.group(1) if m else None


def ggufFile(j):
	"""The GGUF file of a run (llama.cpp) and the GGUF files of its folder, (None, ...) for another engine. Since 2.0.172
	the models of the application (no model dir given) are the GGUF files of llama.cpp: <name>-GGUF of the Models folder,
	Q8_0 for a full id, Q4_K_M for a "-4bit" one (Assistant.MODELS)"""
	d = modelDir(j)
	aWant = None
	if not d and vkey(version(j)) >= (2, 0, 172) and j.get("name"):
		d = os.path.join(os.path.expanduser("~/3Denlive/Models"), family(j) + "-GGUF")
		aWant = "Q4_K_M" if j["id"].endswith("-4bit") else "Q8_0"
	m = re.search(r"-Dtde\.assistantGguf=(\S+)", j.get("opts", ""))
	if m:
		aWant = m.group(1)
	aG = sorted(glob.glob(os.path.join(d, "*.gguf"))) if d else []
	aMain = [g for g in aG if "mmproj" not in os.path.basename(g).lower()
		and (aWant is None or aWant.lower() in os.path.basename(g).lower())]
	return (aMain[0] if aMain else None), aG


def quantConfig(j):
	"""The quantization_config of a checkpoint quantized beforehand (AWQ / QAT in compressed-tensors, GPTQ...), else None"""
	try:
		with open(os.path.join(modelDir(j) or "", "config.json"), encoding="utf-8") as f:
			c = json.load(f)
		return c.get("quantization_config") or (c.get("text_config") or {}).get("quantization_config")
	except Exception:
		return None


def quant(j, aLong=False):
	"""How the weights are stored, said explicitly (the names of the rows are not always explicit)"""
	if j.get("api"):
		return "API (cloud): " + j["api"]
	d = modelDir(j)
	g, aG = ggufFile(j)
	aL = ""
	if lora(j):
		aL = "; + LoRA adapter (%s)" % lora(j).get("weights", "GGUF, f16" if g else "bf16")
	if g:
		m = re.search(r"((?:UD-)?I?Q[0-9]_[0-9A-Z_]+|TQ[0-9]_0|BF16|F16)\.gguf$", os.path.basename(g), re.I)
		aScheme = m.group(1) if m else os.path.basename(g)
		aTxt = "GGUF %s (llama.cpp)%s" % (aScheme, ", ternary weights (-1, 0, 1)" if aScheme.upper() in ("Q2_0", "Q1_0", "TQ1_0", "TQ2_0") else "")
		try:
			i = ggufInfo(g)
			if i and i["elements"]:
				aTxt += ", %.2f bits a weight" % (i["bytes"] * 8.0 / i["elements"])
				if aLong:
					aTot = float(i["elements"])
					aTxt += " (%s; %.1f G weights, file %.1f GB)" % (", ".join("%s %d %%" % (k, round(100 * v / aTot))
						for k, v in sorted(i["types"].items(), key=lambda x: -x[1]) if v / aTot >= 0.01), aTot / 1e9, os.path.getsize(g) / 2**30)
		except Exception as e:
			print("GGUF %s: %s" % (g, e), file=sys.stderr)
		aMM = [x for x in aG if "mmproj" in os.path.basename(x).lower()]
		if aMM:
			mm = re.search(r"(BF16|F16|F32|Q8_0)", os.path.basename(aMM[0]), re.I)
			aTxt += "; vision %s" % (mm.group(1).lower() if mm else "separate")
		return aTxt + aL
	# A checkpoint quantized beforehand (AWQ / QAT in compressed-tensors, GPTQ...): its quantization_config
	q = quantConfig(j)
	if q:
		w = next(iter((q.get("config_groups") or {}).values()), {}).get("weights") or {}
		aBits = w.get("num_bits") or q.get("bits")
		aGroup = w.get("group_size") or q.get("group_size")
		aTxt = "%s bits %s, groups of %s (%s)" % (aBits, "symmetric" if w.get("symmetric", q.get("sym")) else "asymmetric", aGroup,
			q.get("quant_method"))
		if aLong:
			aTxt += "; %d modules left in bf16 (vision, output layer...)" % len(q.get("ignore") or q.get("modules_to_not_convert") or [])
		if not j["id"].endswith("-4bit"):
			aTxt += "; read decompressed in bf16 by transformers"
		return aTxt + aL
	if j["id"].endswith("-4bit"):
		return "4 bits nf4 (bitsandbytes, double quantization); vision and output layer bf16" + aL
	return "none: bf16" + aL


# Files of a model folder put there by the application or the benches, not by the download of the model
COPIED = ("assistant_chat.py", "assistant_lora.py", "ai_serve.py")


def mmprojFile(j):
	"""The vision projector a run reads (as measure_vram.py and assistant_chat.py choose it): -Dtde.assistantMmproj of its
	options, else the projector of its folder (BF16, then F16), None for a model without one or of another engine"""
	g, aG = ggufFile(j)
	if not g:
		return None
	m = re.search(r"-Dtde\.assistantMmproj=(\S+)", j.get("opts", ""))
	if m:
		f = m.group(1) if os.path.isabs(m.group(1)) else os.path.join(os.path.dirname(g), m.group(1))
		return f if os.path.exists(f) else None
	aMM = sorted((x for x in aG if "mmproj" in os.path.basename(x).lower()),
		key=lambda f: 0 if "bf16" in f.lower() else (1 if "f16" in f.lower() else 2))
	return aMM[0] if aMM else None


JAR_ADAPTER = os.path.join(ROOT, "src", "com", "cubaix", "TDenlive", "res", "ai", "assistant_lora_2b", "adapter.gguf")


def adapterFile(j):
	"""The GGUF LoRA adapter of a model with one (llama.cpp): the one trained on all the folds of its bench, else the one
	of the jar (as measure_vram.py); None without adapter"""
	if not lora(j) or not ggufFile(j)[0]:
		return None
	aFolds = j.get("env", {}).get("REAL_LORA_FOLDS")
	if aFolds:
		f = os.path.join(os.path.dirname(aFolds), "foldnone", "adapter.gguf")
		if os.path.exists(f):
			return f
	return JAR_ADAPTER if os.path.exists(JAR_ADAPTER) else None


def bytesText(n):
	"""A size of a file in GB of 10^9 bytes (as Hugging Face shows them), MB below 1 GB"""
	return ("%.2f GB" % (n / 1e9)) if n >= 1e9 else ("%.0f MB" % (n / 1e6))


def countText(n):
	"""A number of parameters: G (10^9), M (10^6)"""
	if n >= 1e9:
		return "%.2f G" % (n / 1e9)
	return ("%.0f M" % (n / 1e6)) if n >= 1e8 else ("%.1f M" % (n / 1e6))


def stInfo(aDir):
	"""The tensors of the safetensors files of a folder (transformers) read from their headers: elements per part
	(experts, embeddings, vision, layers), the main data type, the bytes of the weights and of the whole download (the
	files of the folder but the hidden ones and those copied by the application, COPIED); cached in log/real/model_info.json"""
	import struct
	aFiles = sorted(glob.glob(os.path.join(aDir, "*.safetensors")))
	if not aFiles:
		return None
	aCache = os.path.join(LOG, "model_info.json")
	c = load(aCache, {})
	aKey = aDir + "|" + ";".join("%s:%d:%d" % (os.path.basename(f), os.path.getsize(f), int(os.path.getmtime(f))) for f in aFiles)
	if aKey in c:
		return c[aKey]
	aParts, aTypes = {}, {}
	for p in aFiles:
		with open(p, "rb") as f:
			n, = struct.unpack("<Q", f.read(8))
			h = json.loads(f.read(n))
		h.pop("__metadata__", None)
		for k, v in h.items():
			e = 1
			for d in v["shape"]:
				e *= d
			if ".experts." in k:
				aP = "experts"
			elif re.search(r"(^|\.)(vit|visual|vision[a-z_]*|connector|image[a-z_]*|subpatch[a-z_]*|patch_embed|multi_modal_projector|mm_projector)(\.|$)", k):
				aP = "vision"
			elif re.search(r"(embed_tokens|lm_head|(^|\.)embedding|(^|\.)wte)(\.|$)", k):
				aP = "embeddings"
			else:
				aP = "layers"
			aParts[aP] = aParts.get(aP, 0) + e
			aTypes[v["dtype"]] = aTypes.get(v["dtype"], 0) + e
	aAll = 0
	for aRoot, aDirs, aFs in os.walk(aDir):
		aDirs[:] = [d for d in aDirs if not d.startswith(".") and d != "__pycache__"]
		aAll += sum(os.path.getsize(os.path.join(aRoot, f)) for f in aFs if not f.startswith(".") and f not in COPIED)
	try:
		with open(os.path.join(aDir, "config.json"), encoding="utf-8") as f:
			aC = json.load(f)
	except Exception:
		aC = {}
	aT = aC.get("text_config") or aC
	r = {"parts": aParts, "dtype": max(aTypes, key=aTypes.get) if aTypes else "?", "weights": sum(os.path.getsize(f) for f in aFiles),
		"files": len(aFiles), "download": aAll,
		"experts": aT.get("num_experts") or aT.get("num_local_experts") or aT.get("moe_num_routed_experts"),
		"expertsUsed": aT.get("num_experts_per_tok") or aT.get("moe_num_active_experts")}
	c[aKey] = r
	with open(aCache + ".tmp", "w") as g:
		json.dump(c, g)
	os.replace(aCache + ".tmp", aCache)
	return r


def languageText(aParts, aExperts, aUsed):
	"""The parameters of a language model from its parts: the total, the active part of a MoE, the per-layer embeddings"""
	aLang = sum(v for k, v in aParts.items() if k not in ("vision", "audio", "projector"))
	aTxt = "language model %s" % countText(aLang)
	aExp = aParts.get("experts", 0)
	if aExp and aExperts and aUsed:
		aAct = aLang - aExp + aExp * aUsed / float(aExperts)
		aTxt += ", MoE: %s active per token (%d of %d experts + the layers they share; %s without the embedding and output tables)" % (
			countText(aAct), aUsed, aExperts, countText(aAct - aParts.get("embeddings", 0)))
	aPle = aParts.get("per-layer embeddings", 0)
	if aPle:
		aTxt += " (of which %s per-layer embeddings, a table read per token and per layer: %s computed)" % (countText(aPle), countText(aLang - aPle))
	return aLang, aTxt


def facts(j):
	"""What the names do not say: (parameters, download), read from the files of the model (the headers of its GGUF /
	safetensors files), the published figures of a model of an API ("params" of its entry)"""
	if j.get("api"):
		return j.get("params", "not published by the API"), "nothing: the model runs on the servers of its provider (API)"
	try:
		g, aG = ggufFile(j)
		if g:
			i = ggufInfo(g)
			aTot, aTxt = languageText(i.get("parts", {"layers": i["elements"]}), i.get("experts"), i.get("expertsUsed"))
			aFiles = [g]
			aDown = ["%s %s" % (os.path.basename(g), bytesText(os.path.getsize(g)))]
			mm = mmprojFile(j)
			if mm:
				m = ggufInfo(mm)
				aP = m.get("parts", {})
				aVis = aP.get("vision", 0) + aP.get("projector", 0) + aP.get("layers", 0)
				aTot += m["elements"]
				aTxt += ", vision encoder %s" % countText(aVis)
				if aP.get("audio"):
					aTxt += " (+ audio encoder %s in the same file, not used)" % countText(aP["audio"])
				aFiles.append(mm)
				aDown.append("%s %s" % (os.path.basename(mm), bytesText(os.path.getsize(mm))))
			aAd = adapterFile(j)
			aAdTxt = ""
			if aAd:
				a = ggufInfo(aAd)
				aTxt += ", + LoRA adapter %s" % countText(a["elements"])
				aAdTxt = "; + LoRA adapter %s (%s)" % (bytesText(os.path.getsize(aAd)), "in the jar of the application: nothing more to download"
					if not modelDir(j) else "made for the benches")
			aBytes = sum(os.path.getsize(f) for f in aFiles)
			return "%s: %s" % (countText(aTot + (ggufInfo(aAd)["elements"] if aAd else 0)), aTxt), \
				"%s: %s%s" % (bytesText(aBytes), " + ".join(aDown), aAdTxt)
		d = modelDir(j)
		i = stInfo(d) if d else None
		if i:
			aP = i["parts"]
			aTot, aTxt = languageText(aP, i.get("experts"), i.get("expertsUsed"))
			if aP.get("vision"):
				aTot += aP["vision"]
				aTxt += ", vision encoder %s" % countText(aP["vision"])
			return "%s: %s" % (countText(aTot), aTxt), "%s: %d safetensors file%s %s (weights in %s), the rest tokenizer, configuration%s" % (
				bytesText(i["download"]), i["files"], "s" if i["files"] > 1 else "", bytesText(i["weights"]), i["dtype"],
				", its own code" if glob.glob(os.path.join(d, "modeling_*.py")) else "")
	except Exception as e:
		print("facts %s: %s" % (j["tag"], e), file=sys.stderr)
	return "?", "?"


def needed(aTag):
	"""GB of GPU memory the model needed: the highest of the peak it reports (torch: memory reserved; llama.cpp: memory of
	its server) and of the memory used on its cards (sampled every 2 s, the CUDA contexts included), all its cards together"""
	aR = peak(aTag)
	p = load(os.path.join(LOG, aTag, "gpu_peak.json"), {})
	aS = max(p.values()) / 1024 if p else None
	aV = [v for v in (aR, aS) if v is not None]
	return max(aV) if aV else None


def vram(j):
	"""The GPU memory of a model served by llama.cpp measured again by measure_vram.py (log/real/vram.json: its
	latest options of llama-server), None when not measured so (or its measure failed)"""
	if engine(j) != "llama.cpp":
		return None
	v = load(os.path.join(LOG, "vram.json"), {}).get(baseLabel(j))
	return v if v and v.get("peak_mib") and not v.get("error") else None


VRAM_KINDS = ("weights", "LoRA", "KV cache", "computation", "vision encoder", "vision computation")


def vramText(aV, aBench, aCode):
	"""How the GPU memory of a row was measured"""
	if not aV:
		return ("seen while its benches ran: the highest of the peak it reports and of the memory of its cards "
			"(sampled every 2 s)") if aBench else "—"
	b = aV.get("buffers_mib", {})
	aB = ", ".join("%s %d" % (k, round(b[k])) for k in VRAM_KINDS if b.get(k))
	return ("measured again with the options of llama-server of %s (measure_vram.py, %s: a screenshot, a batch of 4 "
		"decisions, a text of 4000 tokens, %d card%s): peak %.1f GB, %.1f GB once loaded%s%s") % (
		aV.get("version", "?"), aV.get("date", "?")[:10], aV.get("cards", 1), "s" if aV.get("cards", 1) > 1 else "",
		aV["peak_mib"] / 1024, aV.get("loaded_mib", 0) / 1024, ("; reserved by llama-server (MiB): " + aB) if aB else "",
		("; its benches (code %s) had seen %.1f GB" % (aCode, aBench)) if aBench else "")


def label(j):
	return "%s, %s" % (j.get("name", j["tag"]), j.get("precision", j["id"]))


def cell(s, aKey, aTotal):
	if s["n"] == 0:
		return "—"
	return frac(s[aKey], aTotal) if s["n"] >= s["total"] else "%d / %d run" % (s[aKey], s["n"])


def cellHelp(s, aKey, aRun, aTotal):
	if s["n"] == 0:
		return "—"
	return frac(s[aKey], s[aTotal]) if s[aRun] >= s[aTotal] else "%d / %d run" % (s[aKey], s[aRun])


def buildVersion(aDir):
	if aDir not in VERSIONS:
		try:
			VERSIONS[aDir] = open(os.path.join(aDir, "com", "cubaix", "TDenlive", "VERSION.txt"), encoding="utf-8").read().strip()
		except Exception:
			VERSIONS[aDir] = None
	return VERSIONS[aDir]


def version(j):
	"""The version of the code a run tested: "version" of its entry, else the VERSION.txt of the build it ran (its env
	REAL_BUILD, else build_real, kept at 2.0.148 for the first campaign)"""
	if j.get("version"):
		return j["version"]
	return buildVersion(j.get("env", {}).get("REAL_BUILD", os.path.join(BENCH, "build_real"))) or "?"


def vkey(aV):
	return tuple(int(x) for x in re.findall(r"\d+", aV or ""))


def base(j):
	"""The model whatever the version of the code: its name and its precision without the version (", 2.0.151")"""
	return j.get("name", j["tag"]), re.sub(r",\s*\d+\.\d+\.\d+$", "", j.get("precision", j["id"]))


def baseLabel(j):
	return "%s, %s" % base(j)


def jobBenches():
	"""tag -> its benches in jobs.json"""
	aR = {}
	for j in load(os.path.join(REAL, "jobs.json"), []):
		if j.get("bench") == "cmd":
			continue
		if j.get("bench") == "train":
			continue
		aR.setdefault(j["tag"], [])
		if j.get("bench") and j["bench"] not in aR[j["tag"]]:
			aR[j["tag"]].append(j["bench"])
	return aR


BENCH_NAMES = {"plans": "plans", "heldout": "held-out", "help": "help"}


def complete(s):
	return s["n"] > 0 and s["n"] >= s["total"]


QUEUED = {"key": None, "keys": set()}


def queuedKeys():
	"""The jobs (tag/bench) the queue will run: after the job of its last FROM line in jobs.json, without a START line
	since (queue.log); the jobs before it never started were skipped (a campaign left for a newer one: not waiting)"""
	aJobsFile = os.path.join(REAL, "jobs.json")
	aKey = (mtime(aJobsFile), mtime(QUEUE_LOG))
	if QUEUED["key"] != aKey:
		aKeys = [j["tag"] + "/" + j["bench"] for j in load(aJobsFile, [])]
		try:
			aLines = open(QUEUE_LOG, encoding="utf-8").read().splitlines()
		except FileNotFoundError:
			aLines = []
		aFrom = max((i for i, l in enumerate(aLines) if re.match(r"\S+ FROM ", l)), default=None)
		aSet = set()
		if aFrom is not None and aLines[aFrom].split()[2] in aKeys:
			aStarted = {m.group(1) for l in aLines[aFrom:] for m in [re.match(r"\S+ START (\S+) cards", l)] if m}
			aSet = {k for k in aKeys[aKeys.index(aLines[aFrom].split()[2]):] if k not in aStarted}
		elif aFrom is None:
			aStarted = {m.group(1) for l in aLines for m in [re.match(r"\S+ START (\S+) cards", l)] if m}
			aSet = {k for k in aKeys if k not in aStarted}
		QUEUED["key"], QUEUED["keys"] = aKey, aSet
	return QUEUED["keys"]


def currentVersion(aJobs):
	"""The version of the code of the campaign: the newest version of the runs of jobs.json"""
	aV = [version(j) for j in aJobs.values()]
	return max(aV, key=vkey) if aV else "?"


def pending(aTag, j, aQ, s, aBenches, aRefs):
	"""What a run has not ended yet, "" when nothing: the state of its benches in the queue (a reference: its "note", or
	the benches not run whole); a bench the queue will not run (skipped: a campaign left for a newer one) is not pending"""
	if aTag in aRefs:
		aP = ["%s %d / %d run" % (BENCH_NAMES[b], s[b]["n"], s[b]["total"]) for b in BENCHES if 0 < s[b]["n"] < s[b]["total"]]
		return j.get("note", ", ".join(aP)) if aP else ""
	aParts = []
	aMine = aBenches.get(aTag, BENCHES)
	aQd = queuedKeys()
	if aMine and all(aQ.get(aTag + "/" + b) is None and aTag + "/" + b in aQd for b in aMine):
		return "waiting"
	for b in aMine:
		st = aQ.get(aTag + "/" + b)
		if st is None:
			if aTag + "/" + b in aQd:
				aParts.append(BENCH_NAMES[b] + " waiting")
		elif st[0] == "running":
			aParts.append("%s running (%d / %d)" % (BENCH_NAMES[b], s[b]["n"], s[b]["total"]))
		elif st[1] != 0:
			aParts.append("%s ended with exit %d (%d / %d)" % (BENCH_NAMES[b], st[1], s[b]["n"], s[b]["total"]))
	return ", ".join(aParts)


def groups(aJobs, aRefs):
	"""The runs of each model (base()), oldest version first: base -> [(tag, job)]; in the order of references then jobs"""
	aG = {}
	for aTag, j in list(aRefs.items()) + list(aJobs.items()):
		aG.setdefault(base(j), []).append((aTag, j))
	for aK in aG:
		aG[aK].sort(key=lambda x: vkey(version(x[1])))
	return aG


def latest(aRuns, aAll):
	"""For each bench, the run that gives its result: the latest version that ran it whole, else the latest that ran a
	part of it: bench -> (tag, job) or None"""
	aR = {}
	for b in BENCHES:
		aWhole = [x for x in aRuns if complete(aAll[x[0]][b])]
		aPart = [x for x in aRuns if aAll[x[0]][b]["n"] > 0]
		aR[b] = aWhole[-1] if aWhole else (aPart[-1] if aPart else None)
	return aR


def codeText(aChosen):
	"""The versions of the code of a row: one, or each with its benches"""
	aV = {}
	for b in BENCHES:
		if aChosen[b]:
			aV.setdefault(version(aChosen[b][1]), []).append(BENCH_NAMES[b])
	if not aV:
		return "—"
	if len(aV) == 1:
		return list(aV)[0]
	return ", ".join("%s (%s)" % (v, ", ".join(bs)) for v, bs in sorted(aV.items(), key=lambda x: vkey(x[0]), reverse=True))


def benchCells(aStats):
	"""The cells of the results: bench -> its stats (or None)"""
	EMPTY = {"n": 0, "total": 0, "ms": None, "errors": [], "timeouts": 0}
	pl, he, hp = (aStats.get(b) or EMPTY for b in BENCHES)
	aMs = [x["ms"] for x in (pl, he) if x["ms"] is not None]
	return [cell(pl, "pass", pl["total"]), cell(pl, "actions", pl["total"]), cell(he, "pass", he["total"]),
		cellHelp(hp, "all", "q", "qTotal") if hp["n"] else "—", cellHelp(hp, "kept", "d", "dTotal") if hp["n"] else "—",
		("%.1f" % (sum(aMs) / len(aMs))) if aMs else "—", ("%.1f" % hp["ms"]) if hp["ms"] is not None else "—"]


def errCell(aStats):
	aS = [x for x in aStats.values() if x]
	return str(sum(len(x["errors"]) for x in aS)) + " / " + str(sum(x["timeouts"] for x in aS))


def kindOf(j):
	"""The table of a model: "lora" (optimized by an adapter), "drawn" (its decisions drawn), "read" (the main one)"""
	return "lora" if lora(j) else ("drawn" if drawn(j) else "read")


LORA_MODES = {"decide": "always: every decision by the adapter", "arbitrate": "arbitration: the base model, the adapter only where the base is not sure"}


def loraDelta(j, aStats, aAll, aBench, aKey):
	"""The gain of a LoRA run over its base run (the same model without adapter, "base" of its "lora"), on the cases both
	ran: "+3 (91 -> 94)" """
	aBase = (lora(j) or {}).get("base")
	if not aBase or aBase not in aAll or not aStats:
		return "—"
	b = aAll[aBase][aBench]
	r = aStats.get("r", {})
	aCommon = [c for c in r if c in b["r"] and "error" not in r[c] and "error" not in b["r"][c]]
	if not aCommon:
		return "—"
	aK = "pass" if aKey == "pass" else aKey
	n1 = sum(1 for c in aCommon if r[c].get(aK))
	n0 = sum(1 for c in aCommon if b["r"][c].get(aK))
	aWon = sum(1 for c in aCommon if r[c].get(aK) and not b["r"][c].get(aK))
	aLost = sum(1 for c in aCommon if b["r"][c].get(aK) and not r[c].get(aK))
	return "%+d (%d -> %d; +%d -%d)" % (n1 - n0, n0, n1, aWon, aLost)


def rowStatus(aChosen, aVer, aPend, aCur, aRef):
	"""The state of a row, its first word saying it: "running", "waiting" (a run in the queue, or results of an older version
	of the code than the campaign: obsolete, said even when no newer run is in the queue), "not measured" (no result and no
	run in the queue), else "done" (or the exit of a failed bench)"""
	aVers = [version(aChosen[b][1]) for b in BENCHES if aChosen[b]]
	aOld = not aVers or min(vkey(v) for v in aVers) < vkey(aCur)
	if aPend and "running" in aPend:
		return "running: %s: %s" % (aVer, aPend)
	if aPend and "waiting" in aPend and not aRef:
		return "waiting: %s in the queue%s" % (aVer, "" if aPend == "waiting" else " (" + aPend + ")")
	if not aVers and not aPend:
		# Never measured and no run in the queue: it waits for nothing (a model left out of the campaign)
		return "not measured: no run of %s in the queue" % aCur
	if aOld:
		return "waiting: results of %s, no run of %s %s%s" % (", ".join(sorted(set(aVers), key=vkey)) or "none", aCur,
			"(a reference, run outside the queue)" if aRef else "in the queue", ("; %s: %s" % (aVer, aPend)) if aPend else "")
	return "%s: %s" % (aVer, aPend) if aPend else "done"


def latestRows(aJobs, aQ, aAll, aRefs, aDrawn):
	"""One row per model: its latest results (latest()), the versions of the code they come from, what runs or waits of
	a newer run. Best first (plans exact, actions right, held-out, help) for the models whose plans were run whole, then
	those run in part, then those waiting, in the order of the queue"""
	aBenches = jobBenches()
	aRows = []
	for aOrder, (aK, aRuns) in enumerate(groups(aJobs, aRefs).items()):
		aKind = kindOf(aRuns[-1][1])
		if aKind != ("lora" if aDrawn == "lora" else ("drawn" if aDrawn else "read")):
			continue
		aChosen = latest(aRuns, aAll)
		aStats = {b: (aAll[aChosen[b][0]][b] if aChosen[b] else None) for b in BENCHES}
		aTag, j = aRuns[-1]
		# The section of the run its plans come from, else of its latest run with results
		aWith = [x for x in aRuns if any(aAll[x[0]][b]["n"] for b in BENCHES)]
		aLink = aChosen["plans"] or (aWith[-1] if aWith else None)
		aPend = pending(aTag, j, aQ, aAll[aTag], aBenches, aRefs)
		aUsed = [aChosen[b][0] for b in BENCHES if aChosen[b]]
		aStatus = rowStatus(aChosen, version(j), aPend, currentVersion(aJobs), aTag in aRefs)
		if not aPend or "running" not in aPend:
			# The test set of these benches (plans, held-out, help on the worlds before 2.0.181) is replaced by the tutorials
			# (tutosTable()): every row kept for a later run on them, greyed by models_html.py
			aStatus = OBSOLETE + " (" + aStatus + ")"
		aName = "[%s](#%s)" % (baseLabel(j), anchor(aLink[0], aLink[1])) if aLink else baseLabel(j)
		aCells = [aName, codeText(aChosen)] + list(facts(j))
		if aDrawn == "lora":
			aL = lora(j)
			aCells += [LORA_MODES.get(aL.get("mode"), aL.get("mode", "?")) + ((" (base sure from %s)" % aL["arbP"]) if aL.get("arbP") else ""),
				aL.get("adapter", "?"), "[%s](#%s)" % (aL["base"], anchor(aL["base"], aJobs[aL["base"]])) if aL.get("base") in aJobs else aL.get("base", "—"),
				platforms(j), "%d" % j.get("gpus", 1)]
		elif aDrawn:
			aCells += [j.get("api", quant(j)), platforms(j), j.get("readoutText", "drawn")]
		else:
			aCells += [quant(j), platforms(j), "%d" % j.get("gpus", 1) if not j.get("api") else "none (API)"]
		aBc = benchCells(aStats)
		if aDrawn == "lora":
			# The gain over the same model without adapter right of the plans and of the held-out
			aCells += [aBc[0], loraDelta(j, aStats["plans"], aAll, "plans", "pass"), aBc[1], aBc[2],
				loraDelta(j, aStats["heldout"], aAll, "heldout", "pass")] + aBc[3:]
		else:
			aCells += aBc
		if aDrawn is not True:
			aPk = [needed(t) for t in set(aUsed)]
			aPk = [x for x in aPk if x]
			aV = vram(j)
			aCells.append(("%.1f" % (aV["peak_mib"] / 1024)) if aV else (("%.1f" % max(aPk)) if aPk else "—"))
			aCells.append(vramText(aV, max(aPk) if aPk else None, codeText(aChosen)))
		aCells += [errCell(aStats), aStatus]
		pl, he, hp = (aStats[b] or {} for b in BENCHES)
		aRank = 0 if complete(aStats["plans"] or {"n": 0, "total": 1}) else (1 if aStats["plans"] else 2)
		aRows.append({"rank": aRank, "order": aOrder, "cells": aCells,
			"key": (pl.get("pass", 0), pl.get("actions", 0), he.get("pass", 0), hp.get("all", 0) + hp.get("kept", 0))})
	aRows.sort(key=lambda r: (r["rank"], tuple(-x for x in r["key"]) if r["rank"] == 0 else (), r["order"]))
	return aRows


def table(aJobs, aQ, aAll, aRefs={}):
	"""The main table: the latest results of each model whose decisions are read in the way of Jevify (not drawn())"""
	aOut = ["| Model | Code tested | Parameters | Download | Quantization | Platforms (engine) | Cards | Plans exact / 117 | Actions right / 117 | Held-out / 24 | Help: all three / 24 | To do kept / 8 | s a request (plans, held-out) | s a help request | GPU memory needed, GB (observed) | GPU memory: how measured | Errors / timeouts | Status |",
			"|---|---|---|---|---|---|---|---|---|---|---|---|---|---|---|---|---|---|"]
	for r in latestRows(aJobs, aQ, aAll, aRefs, False):
		aOut.append("| " + " | ".join(r["cells"]) + " |")
	if len(aOut) == 2:
		aOut.append("| (no model measured yet) |" + " |" * 17)
	return "\n".join(aOut)


def tutoScore(r):
	"""The order of the rows of the tutorials: by the PARTS right of their latest results (the number of steps and of
	questions changes over time): steps right, same montage, questions right; the models not measured yet last"""
	t, h = r["tutos"], r["help"]
	if not t["n"] and not h["n"]:
		return (1, 0, 0, 0, r["tag"])
	f = lambda a, n: -(a / float(n)) if n else 0
	return (0, f(t["ok"], t["n"]), f(t["same"], t["n"]), f(h["ok"], h["n"]), r["tag"])


def tutoRunning():
	"""The tags of the runs of the tutorials going on now: a run_real_bench.sh whose environment has REAL_TAG=<tag>"""
	aOut = set()
	if not os.path.isdir("/proc"):
		return aOut
	for p in os.listdir("/proc"):
		if p.isdigit():
			try:
				if b"run_real_bench.sh" not in open("/proc/" + p + "/cmdline", "rb").read():
					continue
				for e in open("/proc/" + p + "/environ", "rb").read().split(b"\0"):
					if e.startswith(b"REAL_TAG="):
						aOut.add(e[9:].decode())
			except OSError:
				pass
	return aOut


def tutosTable():
	"""The bench of the models since 2.0.181: the tutorials of the assistant (real/tuto_bench.py: each step from the state
	the official tutorials left before it, its plan and its final montage compared with them; the questions)"""
	sys.path.insert(0, REAL)
	import tuto_bench
	aTags = tuto_bench.latestTags()
	aOrder = list(tuto_bench.NAMES)
	# The models asked (tuto_bench.NAMES) not run yet: their row too, waiting (tag of the version of the code now)
	aVer = open(os.path.join(ROOT, "src", "com", "cubaix", "TDenlive", "VERSION.txt")).read().strip().split(".")[-1]
	aBases = {tuto_bench.base(t) for t in aTags}
	aTags += [b + "_tuto" + aVer for b in aOrder if b not in aBases]
	aRunning = tutoRunning()
	def rank(r):
		b = tuto_bench.base(r["tag"])
		return (aOrder.index(b) if b in aOrder else 99, r["tag"])
	aRows = sorted([tuto_bench.run(t) for t in aTags], key=tutoScore)
	aSteps = len(json.load(open(os.path.join(BENCH, "tutos", "tutos.json"), encoding="utf-8"))["cases"])
	aQs = len(json.load(open(os.path.join(BENCH, "help_cases.json"), encoding="utf-8"))["cases"])
	# The details of each model (the popup of its name in MODELS.html: the secondary columns), from the job of the same
	# model in jobs.json (its files, its measure of GPU memory)
	aJobs = jobs()
	aVr = load(os.path.join(LOG, "vram.json"), {})
	aOut = ["| Model | Code tested | Parameters | Download | Quantization | Platforms (engine) | Cards | Use of the adapter | Adapter trained on | GPU memory needed, GB | GPU memory: how measured | Steps right / %d | Same montage / %d | Questions right / %d | s a step | Status |" % (aSteps, aSteps, aQs),
			"|---|---|---|---|---|---|---|---|---|---|---|---|---|---|---|---|"]
	for r in aRows:
		t, h = r["tutos"], r["help"]
		aDone = t["n"] == t["total"] and h["n"] == h["total"]
		j = aJobs.get(tuto_bench.VRAM_TAG.get(tuto_bench.base(r["tag"]), ""))
		if j:
			aPar, aDown = facts(j)
			aL = lora(j)
			aV = [x for x in aVr.values() if isinstance(x, dict) and x.get("tag") == j["tag"]]
			aDet = [aPar, aDown, quant(j), platforms(j), "%d" % j.get("gpus", 1),
				LORA_MODES.get(aL.get("mode"), aL.get("mode", "—")) if aL else "—",
				re.sub(r"; a case of the plans with the adapter trained without its fold.*$", "", aL.get("adapter", "")) +
				"; the adapter delivered, trained on all the folds (the tutorials and the questions never learned)" if aL else "—",
				"%.1f" % (r["vram"] / 1024) if r.get("vram") else "—", vramText(aV[0] if aV else None, None, r["version"])]
		else:
			aDet = ["—"] * 7 + ["%.1f" % (r["vram"] / 1024) if r.get("vram") else "—", "—"]
		aOut.append("| " + " | ".join(["%s%s" % (r["name"], " (reference)" if r["note"] else ""), r["version"]] + [x.replace("|", "/") for x in aDet] +
			["%d / %d" % (t["ok"], t["n"]), "%d / %d" % (t["same"], t["n"]), "%d / %d" % (h["ok"], h["n"]), "%.0f" % t["s"],
			"done" if aDone else ("%s: %d / %d steps, %d / %d questions" % ("running" if r["tag"] in aRunning else "waiting", t["n"], t["total"], h["n"], h["total"]))]) + " |")
	if len(aOut) == 2:
		aOut.append("| (no model measured yet) |" + " |" * 15)
	return "\n".join(aOut)


def drawnTable(aJobs, aQ, aAll, aRefs={}):
	"""The latest results of the models whose decisions cannot be read in the way of Jevify (drawn())"""
	aOut = ["| Model | Code tested | Parameters | Download | Served by | Platforms (engine) | How a decision is read | Plans exact / 117 | Actions right / 117 | Held-out / 24 | Help: all three / 24 | To do kept / 8 | s a request (plans, held-out) | s a help request | Errors / timeouts | Status |",
			"|---|---|---|---|---|---|---|---|---|---|---|---|---|---|---|---|"]
	for r in latestRows(aJobs, aQ, aAll, aRefs, True):
		aOut.append("| " + " | ".join(r["cells"]) + " |")
	if len(aOut) == 2:
		aOut.append("| (no model measured yet) |" + " |" * 15)
	return "\n".join(aOut)


def loraTable(aJobs, aQ, aAll, aRefs={}):
	"""The latest results of the models optimized by a LoRA adapter (lora()), with their gain over the same model without
	adapter on the same code"""
	aOut = ["| Model | Code tested | Parameters | Download | Use of the adapter | Adapter trained on | Compared with (no adapter) | Platforms (engine) | Cards | Plans exact / 117 | Gain on the plans | Actions right / 117 | Held-out / 24 | Gain on the held-out | Help: all three / 24 | To do kept / 8 | s a request (plans, held-out) | s a help request | GPU memory needed, GB (observed) | GPU memory: how measured | Errors / timeouts | Status |",
			"|---|---|---|---|---|---|---|---|---|---|---|---|---|---|---|---|---|---|---|---|---|---|"]
	for r in latestRows(aJobs, aQ, aAll, aRefs, "lora"):
		aOut.append("| " + " | ".join(r["cells"]) + " |")
	if len(aOut) == 2:
		aOut.append("| (no model measured yet) |" + " |" * 21)
	return "\n".join(aOut)


def historyTable(aJobs, aQ, aAll, aRefs={}):
	"""Every run of every model, the models in the order of the main tables (then those of the drawn decisions), each
	model oldest version first"""
	aBenches = jobBenches()
	aG = groups(aJobs, aRefs)
	aOrder = []
	for aDrawn in (False, True, "lora"):
		for r in latestRows(aJobs, aQ, aAll, aRefs, aDrawn):
			aOrder.append(r)
	aByName = {}
	for aK, aRuns in aG.items():
		aByName[baseLabel(aRuns[-1][1])] = aRuns
	aOut = ["| Model | Code tested | Plans exact / 117 | Actions right / 117 | Held-out / 24 | Help: all three / 24 | To do kept / 8 | s a request (plans, held-out) | s a help request | Errors / timeouts | Status |",
			"|---|---|---|---|---|---|---|---|---|---|---|"]
	aSeen = set()
	for r in aOrder:
		aName = re.sub(r"^\[(.*)\]\(#.*\)$", r"\1", r["cells"][0])
		if aName in aSeen or aName not in aByName:
			continue
		aSeen.add(aName)
		for aTag, j in aByName[aName]:
			s = aAll[aTag]
			if not any(s[b]["n"] for b in BENCHES):
				continue
			aP = pending(aTag, j, aQ, s, aBenches, aRefs)
			aOut.append("| " + " | ".join(["[%s](#%s)%s" % (aName, anchor(aTag, j), " (decisions drawn)" if drawn(j) else (" (LoRA adapter)" if lora(j) else "")), version(j)]
				+ benchCells({b: s[b] if s[b]["n"] else None for b in BENCHES}) + [errCell({b: s[b] for b in BENCHES}), aP or "done"]) + " |")
	if len(aOut) == 2:
		aOut.append("| (no model measured yet) |" + " |" * 10)
	return "\n".join(aOut)


def anchor(aTag, j):
	"""The anchor of the heading of the section of a model (GitHub slug of "<label> (<tag>)")"""
	h = "%s (%s)" % (label(j), aTag)
	return re.sub(r"[^a-z0-9 _-]", "", h.lower()).replace(" ", "-")


def byGroup(r, aCases, aKey):
	aG = {}
	for x in r.values():
		if "error" in x:
			continue
		c = aCases.get(x["id"], {})
		g = c.get(aKey, "?")
		a = aG.setdefault(g, [0, 0])
		a[1] += 1
		a[0] += 1 if x.get("pass") else 0
	return ", ".join("%s %d / %d" % (g, a[0], a[1]) for g, a in sorted(aG.items()))


def failures(aBench, s, aCases):
	aOut = []
	for aId in sorted(s["r"]):
		x = s["r"][aId]
		c = aCases.get(aId, {})
		aReq = cut(c.get("request", ""), 160)
		if "error" in x:
			aOut.append("- **%s** (%s) « %s »: error %s" % (aId, c.get("lng", "?"), aReq, cut(x["error"], 160)))
			continue
		if x.get("pass"):
			continue
		aT = " (timeout)" if x.get("timeout") else ""
		if aBench == "help":
			if x.get("do"):
				aOut.append("- **%s** (%s) « %s »%s: a request to do, taken for help: %s" % (aId, c.get("lng", "?"), aReq, aT, cut(" | ".join(x.get("done", [])))))
			else:
				aMiss = [k for k, w in (("routed", "not routed as help"), ("docs", "expected section not found"), ("answer", "answer without the expected words")) if not x.get(k)]
				aOut.append("- **%s** (%s) « %s »%s: %s; sections: %s" % (aId, c.get("lng", "?"), aReq, aT,
					", ".join(w for k, w in (("routed", "not routed as help"), ("docs", "expected section not found"), ("answer", "answer without the expected words")) if k in aMiss),
					cut(x.get("sections", ""), 160)))
		else:
			aMark = "actions right, values wrong" if x.get("actions") else "wrong"
			aOut.append("- **%s** (%s, %s) « %s »%s, %s:\n  - expected: `%s`\n  - done: `%s`" % (aId, c.get("cat", "?"), c.get("lng", "?"), aReq, aT, aMark,
				cut(" | ".join(x.get("expected", []))).replace("`", "'"), cut(" | ".join(x.get("done", [])) or "nothing").replace("`", "'")))
	return aOut


def section(aTag, j, aQ, s, aCases):
	aOut = ["### %s (%s)" % (label(j), aTag), ""]
	aOut.append("- Run: id `%s`, %s%s." % (j["id"], "no card (a model of an API, run outside the queue)" if j.get("api") else ("1 card" if j.get("gpus", 1) == 1 else "%d cards" % j["gpus"]), (", options `%s`" % j["opts"].strip()) if j.get("opts", "").strip() else ""))
	aPar, aDown = facts(j)
	aOut.append("- Parameters: %s; download: %s." % (aPar, aDown))
	aOut.append("- Quantization: %s." % quant(j, True))
	if drawn(j):
		aOut.append("- Decisions: %s; in the table apart, not ranked with the models read in the way of Jevify." % j.get("readoutText", "drawn"))
	if lora(j):
		aL = lora(j)
		aOut.append("- LoRA adapter: %s; use: %s%s; compared with `%s` (the same model without adapter, the same code)." % (aL.get("adapter", "?"),
			LORA_MODES.get(aL.get("mode"), aL.get("mode", "?")), (", the base model sure from %s" % aL["arbP"]) if aL.get("arbP") else "", aL.get("base", "?")))
	aOut.append("- Status: %s." % status(aTag, aQ, s))
	aL = loadedAs(aTag)
	if aL:
		aOut.append("- Loaded (log of the application): " + "; ".join("`%s`" % cut(l, 150).replace("`", "'") for l in aL) + ".")
	pl, he, hp = s["plans"], s["heldout"], s["help"]
	if pl["n"]:
		aOut.append("- Plans%s: exact %s, actions right %s; %.1f s a request." % ("" if pl["n"] >= pl["total"] else " (%d of %d cases run)" % (pl["n"], pl["total"]),
			frac(pl["pass"], pl["n"]), frac(pl["actions"], pl["n"]), pl["ms"] or 0))
		aOut.append("  - by category: " + byGroup(pl["r"], aCases["plans"], "cat") + ".")
		aOut.append("  - by language: " + byGroup(pl["r"], aCases["plans"], "lng") + ".")
	if he["n"]:
		aOut.append("- Held-out: exact %s, actions right %s; %.1f s a request." % (frac(he["pass"], he["n"]), frac(he["actions"], he["n"]), he["ms"] or 0))
	if hp["n"]:
		aOut.append("- Help: routed %s, sections %s, answer %s, all three %s; requests to do kept %s; %.1f s a request." % (
			frac(hp["routed"], hp["q"]), frac(hp["docs"], hp["q"]), frac(hp["answer"], hp["q"]), frac(hp["all"], hp["q"]), frac(hp["kept"], hp["d"]), hp["ms"] or 0))
	aLoad = [s[b]["load"] for b in BENCHES if s[b]["load"] is not None]
	if aLoad:
		aOut.append("- Model loaded in %.1f s on average (each case starts the application again)." % (sum(aLoad) / len(aLoad)))
	pm = peak(aTag)
	pk = load(os.path.join(LOG, aTag, "gpu_peak.json"), {})
	if pm is not None or pk:
		aOut.append("- GPU memory: needed %.1f GB (the highest of the two below); " % needed(aTag) + ("peak reported by the model %.1f GB" % pm if pm is not None else "")
			+ ("; " if pm is not None and pk else "") + ("used on its cards (sampled every 2 s, the CUDA contexts included) " + ", ".join("%s %.1f GB" % (b, v / 1024) for b, v in pk.items()) if pk else "") + ".")
	aV = vram(j)
	if aV and aV.get("tag") == aTag:
		aOut.append("- GPU memory " + vramText(aV, None, "") + ".")
	aErr = sum(len(s[b]["errors"]) for b in BENCHES)
	aTo = sum(s[b]["timeouts"] for b in BENCHES)
	if aErr or aTo:
		aOut.append("- Errors of the harness: %d; requests stopped after 10 min: %d." % (aErr, aTo))
	aNote = os.path.join(NOTES, aTag + ".md")
	aOut.append("")
	aOut.append("**Analysis**")
	aOut.append("")
	if os.path.exists(aNote):
		aOut.append(open(aNote, encoding="utf-8").read().strip())
	else:
		aOut.append("_Written once its three benches have ended._")
	for b, aTitle in (("plans", "Plans"), ("heldout", "Held-out"), ("help", "Help")):
		f = failures(b, s[b], aCases[b])
		if f:
			aOut += ["", "<details><summary>%s: the %d cases not right</summary>" % (aTitle, len(f)), ""] + f + ["", "</details>"]
	return "\n".join(aOut)


def replaceBetween(aText, aName, aBody):
	b, e = "<!-- %s:begin -->" % aName, "<!-- %s:end -->" % aName
	i, k = aText.find(b), aText.find(e)
	if i < 0 or k < i:
		raise SystemExit("MODELS.md has no markers " + aName)
	return aText[:i + len(b)] + "\n" + aBody + "\n" + aText[k:]


def retiredText():
	"""The models no longer in the tables, by reason (their results stay in log/real)"""
	aAll = allJobs()
	aBy = {}
	for t, r in retired(aAll).items():
		# A model retired by hand ("retired" of its jobs) is left out of the report entirely, this list included
		if aAll[t].get("retired"):
			continue
		aBy.setdefault(r, set()).add(baseLabel(aAll[t]))
	if not aBy:
		return ""
	return "Not in the tables any more (retired; their results stay in log/real):\n" + "\n".join(
		"- %s: %s." % (r[0].upper() + r[1:], "; ".join(sorted(n))) for r, n in sorted(aBy.items()))


def make():
	aCases = cases()
	aJobs = jobs()
	aRefs = references()
	aQ = queueState()
	aAll = {t: stats(t, aCases) for t in list(aJobs) + list(aRefs)}
	aSec = [section(t, j, aQ, aAll[t], aCases) for t, j in list(aRefs.items()) + list(aJobs.items()) if any(aAll[t][b]["n"] for b in BENCHES)]
	VERSIONS.clear()
	aText = open(MODELS_MD, encoding="utf-8").read()
	aNew = aText
	# Each table only where its markers are (an older report.py still running keeps writing its own ones)
	if "<!-- tutos:begin -->" in aNew:
		aNew = replaceBetween(aNew, "tutos", tutosTable())
	if "<!-- latest:begin -->" in aNew:
		aNew = replaceBetween(aNew, "latest", table(aJobs, aQ, aAll, aRefs) + "\n\n" + retiredText() + "\n\n_Updated " + time.strftime("%Y-%m-%d %H:%M") + "._")
	if "<!-- results-drawn:begin -->" in aNew:
		aNew = replaceBetween(aNew, "results-drawn", drawnTable(aJobs, aQ, aAll, aRefs))
	if "<!-- results-lora:begin -->" in aNew:
		aNew = replaceBetween(aNew, "results-lora", loraTable(aJobs, aQ, aAll, aRefs))
	if "<!-- lora-jobs:begin -->" in aNew:
		aNew = replaceBetween(aNew, "lora-jobs", loraJobsTable(aQ) + "\n\n" + trainingsTable())
	aNew = replaceBetween(aNew, "results", historyTable(aJobs, aQ, aAll, aRefs))
	aNew = replaceBetween(aNew, "reports", "\n\n".join(aSec) if aSec else "_No model measured yet._")
	# Only the date changed: not written again
	aWritten = re.sub(r"_Updated [^_]*_", "", aNew) != re.sub(r"_Updated [^_]*_", "", aText)
	if aWritten:
		with open(MODELS_MD + ".tmp", "w", encoding="utf-8") as f:
			f.write(aNew)
		os.replace(MODELS_MD + ".tmp", MODELS_MD)
	# MODELS.html made again from it (models_html.py), also when it is missing or older
	aHtml = os.path.join(BENCH, "MODELS.html")
	if aWritten or mtime(aHtml) < mtime(MODELS_MD):
		try:
			import models_html
			models_html.write()
		except Exception as e:
			print("MODELS.html:", e, file=sys.stderr)
	return aWritten


def gpuMem():
	try:
		o = subprocess.run(["nvidia-smi", "--query-gpu=index,memory.used", "--format=csv,noheader,nounits"],
						capture_output=True, text=True, timeout=20).stdout
		return {int(a): int(b) for a, b in (l.split(",") for l in o.strip().splitlines())}
	except Exception:
		return {}


def queueAlive():
	"""Whether the queue (real/queue.py) runs now: killed without a line in queue.log, its jobs still look running
	(the cards then held the engine benches: 18.6 GB counted for Qwen3.5-4B bf16 of 2.0.171); no /proc: true"""
	if not os.path.isdir("/proc"):
		return True
	for p in os.listdir("/proc"):
		if p.isdigit():
			try:
				if b"real/queue.py" in open("/proc/" + p + "/cmdline", "rb").read():
					return True
			except OSError:
				pass
	return False


def sample():
	"""The memory used now on the cards of each job running, its peak kept"""
	if not queueAlive():
		return
	aQ = queueState()
	aMem = gpuMem()
	for aKey, st in aQ.items():
		if st[0] != "running" or not aMem:
			continue
		aTag, aBench = aKey.split("/")
		aUsed = sum(aMem.get(c, 0) for c in st[1])
		aPath = os.path.join(LOG, aTag, "gpu_peak.json")
		if not os.path.isdir(os.path.dirname(aPath)):
			continue
		p = load(aPath, {})
		if aUsed > p.get(aBench, 0):
			p[aBench] = aUsed
			with open(aPath + ".tmp", "w") as f:
				json.dump(p, f)
			os.replace(aPath + ".tmp", aPath)


def mtime(aPath):
	"""Its date, 0 when it is missing (a file renamed or deleted meanwhile: the watch goes on)"""
	try:
		return os.path.getmtime(aPath)
	except OSError:
		return 0


def watch():
	aLast = None
	aNext = 0
	while True:
		try:
			sample()
		except Exception as e:
			print("sample:", e, file=sys.stderr, flush=True)
		# The report made again when a result, the queue or a note changed (at most every 20 s)
		aStamp = tuple(sorted((f, mtime(f)) for f in glob.glob(os.path.join(LOG, "*", "*", "results.jsonl"))
							+ glob.glob(os.path.join(NOTES, "*.md")) + [QUEUE_LOG, os.path.join(REAL, "jobs.json"), os.path.join(LOG, "vram.json")]
							+ glob.glob(os.path.join(ADAPTERS, "*", "train.log")) + glob.glob(os.path.join(ADAPTERS, "*", "*", "train.log"))))
		if aStamp != aLast and time.time() >= aNext:
			try:
				make()
			except Exception as e:
				print("report:", e, file=sys.stderr, flush=True)
			aLast = aStamp
			aNext = time.time() + 20
		try:
			# The queue ended: its LAST line (queue.log is appended by every queue started)
			aLines = [l for l in open(QUEUE_LOG, encoding="utf-8").read().splitlines() if l.strip()]
			if aLines and "ALL DONE" in aLines[-1]:
				make()
				return
		except FileNotFoundError:
			pass
		time.sleep(2)


if __name__ == "__main__":
	if "--watch" in sys.argv:
		watch()
	else:
		print("written" if make() else "unchanged")
