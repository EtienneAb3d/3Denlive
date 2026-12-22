#!/usr/bin/env python3
"""
GPU memory of the models of the tables served by llama.cpp, measured again outside the benches (their scores do not
depend on it; the options of llama-server do: --cache-ram, --image-max-tokens of 2.0.178).

Each model (report.jobs(): not retired; its latest run per model, report.base()) is run as the application runs it:
assistant_chat.py of src with the arguments of Assistant.start() (--model-dir, --max-tokens, --device auto, the
llama-server installed here (LlamaCpp.TAG, the CUDA build), --gguf, --mmproj of its bench, --context LlamaCpp.CONTEXT,
--lora of a model with an adapter (the adapter trained on all the folds), --gpus: the cards of its bench (2: the model
spread, --gpu-mem = the free memory of each less 1 GB, as Assistant.start())). Then the requests of a real request: a
decision with a screenshot of the window (1920 x 1040, reduced to 1280 px by the script), a batch of 4 decisions on it,
a generation from a text of about 4000 tokens (the longest prompts of the real benches: 4251 tokens). The memory of the
processes of the script on the cards (llama-server: nvidia-smi --query-compute-apps, the CUDA contexts included)
sampled every 0.1 s: its peak, and once loaded. The buffers llama-server reserves (its log at -lv 4: weights, KV cache,
computation, vision encoder, LoRA) kept with it.

Results: log/real/vram.json (key = report.baseLabel(): the model whatever the version of the code), read by report.py
for the column "GPU memory needed" (the models measured so; the others: the memory seen while their benches ran);
the logs of llama-server in log/real/vram/. Run by the queue as a job of commands, the cards free:
	REAL_CMD="python3 tools/assistant_bench/real/measure_vram.py [tags...]"
"""
import glob, gzip, json, os, re, shutil, subprocess, sys, threading, time
# Not "import queue": the queue of the benches (queue.py) is next to this file
from _queue import SimpleQueue, Empty

REAL = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, REAL)
import report as R

ROOT = R.ROOT
MODELS = os.path.expanduser("~/3Denlive/Models")
SCRIPT = os.path.join(ROOT, "src", "com", "cubaix", "TDenlive", "res", "ai", "assistant_chat.py")
JAR_ADAPTER = os.path.join(ROOT, "src", "com", "cubaix", "TDenlive", "res", "ai", "assistant_lora_2b")
OUT = os.path.join(R.LOG, "vram.json")
LOGS = os.path.join(R.LOG, "vram")
SHOT = "qwen3vl2b_q4km_lora_v173/plans/c01.images/3cc901ed8c203d13.png"
# Assistant.MAX_TOKENS, Assistant.GPU_MARGIN
MAX_TOKENS = 1200
GPU_MARGIN_MIB = 1024


def javaConst(aFile, aName):
	aT = open(os.path.join(ROOT, "src", "com", "cubaix", "TDenlive", aFile), encoding="utf-8").read()
	return re.search(r"\b%s\s*=\s*\"?([^\";]+)\"?;" % aName, aT).group(1).strip()


def server():
	"""The llama-server LlamaCpp installs on this machine (its TAG; the CUDA build of NVIDIA)"""
	aTag = javaConst("ai/LlamaCpp.java", "TAG")
	aDirs = sorted(glob.glob(os.path.join(MODELS, "llama.cpp", aTag + "-*cuda*")), reverse=True)
	for d in aDirs:
		if os.path.exists(os.path.join(d, "llama-server")):
			return os.path.join(d, "llama-server")
	raise SystemExit("measure_vram: no llama-server " + aTag + " installed (LlamaCpp.main)")


def python():
	for p in ("assistant-env", "wan-env"):
		f = os.path.join(MODELS, "Python", p, "bin", "python")
		if os.path.exists(f):
			return f
	return sys.executable


def models(aTags):
	"""The latest run of each model of the tables served by llama.cpp"""
	aBy = {}
	for t, j in R.jobs().items():
		if R.engine(j) != "llama.cpp":
			continue
		k = R.baseLabel(j)
		if k not in aBy or R.vkey(R.version(j)) >= R.vkey(R.version(aBy[k])):
			aBy[k] = j
	return [j for j in aBy.values() if not aTags or j["tag"] in aTags]


def opt(j, aName):
	m = re.search(r"-D%s=(\S+)" % re.escape(aName), j.get("opts", ""))
	return m.group(1) if m else None


def adapter(j):
	"""The adapter of a model with one: the one trained on all the folds of its bench, else the one of the jar"""
	if not R.lora(j):
		return None
	aFolds = j.get("env", {}).get("REAL_LORA_FOLDS")
	if aFolds:
		f = os.path.join(os.path.dirname(aFolds), "foldnone", "adapter.gguf")
		if os.path.exists(f):
			return f
	return JAR_ADAPTER


def cards():
	"""The cards of the job (CUDA_VISIBLE_DEVICES of run_real_bench.sh: nvidia-smi indexes), else all"""
	v = os.environ.get("CUDA_VISIBLE_DEVICES")
	if v:
		return [int(x) for x in v.split(",") if x.strip()]
	return [int(x) for x in subprocess.run(["nvidia-smi", "--query-gpu=index", "--format=csv,noheader"],
		capture_output=True, text=True).stdout.split()]


def freeMiB():
	aR = {}
	for l in subprocess.run(["nvidia-smi", "--query-gpu=index,memory.free", "--format=csv,noheader,nounits"],
			capture_output=True, text=True).stdout.splitlines():
		i, f = [x.strip() for x in l.split(",")]
		aR[int(i)] = int(f)
	return aR


def tree(aPid):
	"""The process and its descendants (llama-server is a child of the script)"""
	aKids = {}
	for d in os.listdir("/proc"):
		if d.isdigit():
			try:
				p = int(open("/proc/%s/stat" % d).read().rsplit(")", 1)[1].split()[1])
				aKids.setdefault(p, []).append(int(d))
			except Exception:
				pass
	aOut, aTodo = set(), [aPid]
	while aTodo:
		p = aTodo.pop()
		if p not in aOut:
			aOut.add(p)
			aTodo += aKids.get(p, [])
	return aOut


class Sampler(threading.Thread):
	"""The GPU memory of the processes of the script, summed over the cards, every 0.1 s"""

	def __init__(self, aPid):
		super().__init__(daemon=True)
		self.pid, self.now, self.peak, self.stop = aPid, 0, 0, False

	def run(self):
		aPids, aAt = set(), 0
		while not self.stop:
			if time.time() - aAt > 1:
				aPids, aAt = tree(self.pid), time.time()
			s = 0
			for l in subprocess.run(["nvidia-smi", "--query-compute-apps=pid,used_memory", "--format=csv,noheader,nounits"],
					capture_output=True, text=True).stdout.splitlines():
				try:
					p, m = [int(x.strip()) for x in l.split(",")]
				except ValueError:
					continue
				if p in aPids:
					s += m
			self.now, self.peak = s, max(self.peak, s)
			time.sleep(0.1)


def buffers(aLog):
	"""MiB llama-server reserves on the cards, by kind, from its log (-lv 4)"""
	aR = {}
	aT = open(aLog, encoding="utf-8", errors="replace").read()

	def add(k, v):
		aR[k] = round(aR.get(k, 0) + float(v), 1)
	for m in re.finditer(r"load_tensors:\s+CUDA\d+ model buffer size =\s+([\d.]+) MiB", aT):
		add("weights", m.group(1))
	for m in re.finditer(r"llama_kv_cache:\s+CUDA\d+ KV buffer size =\s+([\d.]+) MiB", aT):
		add("KV cache", m.group(1))
	# The text computation reserved once (sched_reserve may log it again at a later reserve: the first of each card)
	aSeen = set()
	for m in re.finditer(r"sched_reserve:\s+(CUDA\d+) compute buffer size =\s+([\d.]+) MiB", aT):
		if m.group(1) not in aSeen:
			aSeen.add(m.group(1))
			add("computation", m.group(2))
	for m in re.finditer(r"CUDA\d+ LoRA buffer size =\s+([\d.]+) MiB", aT):
		add("LoRA", m.group(1))
	m = re.search(r"load_hparams: model size:\s+([\d.]+) MiB", aT)
	if m:
		add("vision encoder", m.group(1))
	for m in re.finditer(r"mtmd_context:\s+CUDA\d+ compute buffer size =\s+([\d.]+) MiB", aT):
		add("vision computation", m.group(1))
	return aR


def measure(j, aServer, aPy, aShot, aLong):
	aGguf = R.ggufFile(j)[0]
	aDir = R.modelDir(j) or os.path.dirname(aGguf)
	aCards = cards()[:int(j.get("gpus", 1))]
	aCmd = [aPy, SCRIPT, "--model-dir", aDir, "--max-tokens", str(MAX_TOKENS), "--device", os.environ.get("VRAM_DEVICE", "auto"),
		"--llama-server", aServer, "--gguf", os.path.basename(aGguf) if R.modelDir(j) else aGguf]
	aMm = opt(j, "tde.assistantMmproj")
	if not R.modelDir(j):
		# A model of the application: the projector of Assistant.MODELS (the only one of its folder)
		aMm = next(iter(sorted(os.path.basename(f) for f in glob.glob(os.path.join(aDir, "*mmproj*.gguf")))), None)
	if aMm:
		aCmd += ["--mmproj", aMm]
	aCmd += ["--context", javaConst("ai/LlamaCpp.java", "CONTEXT")]
	aAd = adapter(j)
	if aAd:
		aCmd += ["--lora", aAd, "--lora-mode", opt(j, "tde.assistantLoraMode") or "decide"]
	if os.environ.get("VRAM_DEVICE") != "cpu":
		aCmd += ["--gpus", ",".join(map(str, aCards))]
	if len(aCards) > 1 and os.environ.get("VRAM_DEVICE") != "cpu":
		f = freeMiB()
		aCmd += ["--gpu-mem", ",".join(str(max(0, f[c] - GPU_MARGIN_MIB)) for c in aCards)]
	os.makedirs(LOGS, exist_ok=True)
	aLog = os.path.join(LOGS, j["tag"] + ".llama-server.log")
	aEnv = dict(os.environ, TDE_LLAMA_LOG=aLog, TDE_LLAMA_ARGS="-lv 4", CUDA_DEVICE_ORDER="PCI_BUS_ID")
	aEnv.pop("CUDA_VISIBLE_DEVICES", None)
	aErr = open(os.path.join(LOGS, j["tag"] + ".script.log"), "w")
	print(time.strftime("%H:%M:%S"), j["tag"], "cards", aCards, flush=True)
	t0 = time.time()
	p = subprocess.Popen(aCmd, cwd=aDir, env=aEnv, stdin=subprocess.PIPE, stdout=subprocess.PIPE, stderr=aErr, text=True, bufsize=1)
	aS = Sampler(p.pid)
	aS.start()
	aLines = SimpleQueue()
	threading.Thread(target=lambda: [aLines.put(l.rstrip("\n")) for l in p.stdout], daemon=True).start()

	def until(aWhat, aTimeout):
		aEnd = time.time() + aTimeout
		while time.time() < aEnd:
			try:
				l = aLines.get(timeout=1)
			except Empty:
				if p.poll() is not None:
					raise RuntimeError("the script ended (" + str(p.returncode) + ")")
				continue
			if l.startswith("ERROR"):
				raise RuntimeError(l)
			for w in aWhat:
				if l.startswith(w):
					return l
		raise RuntimeError("no " + "/".join(aWhat) + " in " + str(aTimeout) + " s")

	aRes = {"tag": j["tag"], "version": R.buildVersion(os.path.join(ROOT, "src")) or "?",
		"date": time.strftime("%Y-%m-%d %H:%M"), "cards": len(aCards)}
	try:
		until(["STATUS AssistantReady"], 900)
		aRes["load_s"] = round(time.time() - t0, 1)
		time.sleep(2)
		aRes["loaded_mib"] = aS.now
		aState = "Project: Demo. Library: Beach.mp4 (video, 3D), Color (color background). Time lines: V1: Color (0.0-20.0 s); V2: Beach.mp4 (0.0-15.0 s)."
		aOpts = {"a": "Beach.mp4", "b": "Color"}
		aReqs = [
			{"decide": {"type": "choice", "state": aState, "question": "Which clip is the beach?", "options": aOpts, "image": aShot}},
			{"batch": [{"decide": {"type": "choice", "state": aState, "question": q, "options": aOpts, "image": aShot}}
				for q in ("Which clip is the beach?", "Which clip is on V1?", "Which clip is a video?", "Which clip gets the fade?")]},
			{"system": "You answer in one short line.", "messages": [{"role": "user", "text": aLong + "\n\nIn one line: what is this text about?"}],
				"max_tokens": 24},
		]
		aRes["requests"] = []
		for q in aReqs:
			p.stdin.write(json.dumps(q) + "\n")
			p.stdin.flush()
			l = until(["RESULT", "FAIL"], 600)
			aRes["requests"].append(l[:120])
			until(["STATUS AssistantReady"], 60)
		time.sleep(1)
		aRes["peak_mib"] = aS.peak
	except Exception as e:
		aRes["error"] = str(e)
		aRes["peak_mib"] = aS.peak
	finally:
		aS.stop = True
		try:
			p.stdin.close()
		except Exception:
			pass
		try:
			p.wait(30)
		except subprocess.TimeoutExpired:
			for q in sorted(tree(p.pid), reverse=True):
				try:
					os.kill(q, 9)
				except Exception:
					pass
		aErr.close()
	if os.path.exists(aLog):
		aRes["buffers_mib"] = buffers(aLog)
		with open(aLog, "rb") as f, gzip.open(aLog + ".gz", "wb") as g:
			shutil.copyfileobj(f, g)
		os.remove(aLog)
	aRes["options"] = " ".join(x for x in aCmd[2:] if not x.startswith("/"))
	print(time.strftime("%H:%M:%S"), j["tag"], "peak", aRes.get("peak_mib"), "MiB, loaded", aRes.get("loaded_mib"), "MiB",
		aRes.get("buffers_mib", ""), aRes.get("error", ""), flush=True)
	return aRes


def main():
	aTags = sys.argv[1:]
	aServer, aPy = server(), python()
	aShot = os.path.join(R.LOG, SHOT)
	if not os.path.exists(aShot):
		aShot = sorted(glob.glob(os.path.join(R.LOG, "*", "plans", "*.images", "*.png")))[0]
	# About 4000 tokens of text (16000 characters of the documentation of the assistant)
	aLong = ""
	for f in sorted(glob.glob(os.path.join(ROOT, "distrib", "Assistant", "*.md"))):
		aLong += open(f, encoding="utf-8").read()
		if len(aLong) > 16000:
			break
	aLong = aLong[:16000]
	for j in models(aTags):
		aRes = measure(j, aServer, aPy, aShot, aLong)
		aAll = R.load(OUT, {})
		aAll[R.baseLabel(j)] = aRes
		with open(OUT + ".tmp", "w", encoding="utf-8") as f:
			json.dump(aAll, f, indent=1, ensure_ascii=False)
		os.replace(OUT + ".tmp", OUT)


if __name__ == "__main__":
	main()
