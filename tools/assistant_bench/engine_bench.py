#!/usr/bin/env python3
"""
Compares the ways of reading the closed decisions of the assistant (Jev3De) on the real decisions logged by the real
benches (assistant_train_data/decisions.jsonl: state, question, options, screenshot of each decision): the decisions of
one state and one screenshot form a batch, as in the application (a choice in the order logged and in the reverse
order, as decideBoth() asks it), and each way reads the same batches.

    engine_bench.py run --engine transformers|vllm --model-dir <folder> [--quant 0|4] [--pack on|off] [--attn sdpa]
        [--dtype bfloat16] [--groups 120] [--max-model-len 16384] [--gpu-mem-util 0.85] [--enforce-eager] --out <json>
    engine_bench.py compare <reference.json> <other.json>...

run: the engine of tools/assistant_bench/Jev3De/scripts (jev3de.py: transformers, the 4D mask packing of the application
or one pass per decision; jev3de_vllm.py: vLLM, the shared start indexed by a uuid), with the Python of its environment
(wan-env for transformers, vllm-env for vLLM), on ONE card (CUDA_VISIBLE_DEVICES). A batch from outside the sample is read
first (CUDA, compilation), not timed; the caches emptied before each pass. Pass "whole": each group read as one batch; pass "split": each group read as two
batches in a row (its first half, then the rest: the second one finds the shared start of the first, kept by the engine).
compare: for each run against the reference (the same decisions): probabilities (largest / mean difference), the answer
chosen (the same, and the decisions whose answer changed while the reference was sure of it, 0.6 or more), the time of
the batches, the peak of the GPU memory of the process.
"""
import argparse, hashlib, json, os, sys, time

HERE = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.abspath(os.path.join(HERE, "..", ".."))
DATA = os.path.join(ROOT, "assistant_train_data")
sys.path.insert(0, os.path.join(HERE, "Jev3De", "scripts"))


def requestOf(x, aOrder):
	d = {"type": x["type"], "state": x["state"], "question": x["question"], "image": os.path.join(DATA, x["image"])}
	if x["type"] == "choice":
		d["options"] = {k: v for k, v in aOrder}
	elif x["type"] == "score":
		d["options"] = [v for _, v in aOrder]
	return d


def groups(aCount):
	"""The sample: groups of at least two decisions of one state and screenshot, chosen and ordered by a hash (the same for
	every run), and one more group to warm the engine"""
	aG = {}
	for l in open(os.path.join(DATA, "decisions.jsonl"), encoding="utf-8"):
		x = json.loads(l)
		if x.get("image"):
			aG.setdefault((x["state"], x["image"]), []).append(x)
	aKeys = sorted((k for k, v in aG.items() if len(v) >= 2), key=lambda k: hashlib.md5((k[0] + "|" + k[1]).encode()).hexdigest())
	aOut = []
	for k in aKeys[:aCount + 1]:
		aItems = []
		for x in sorted(aG[k], key=lambda x: x["key"]):
			aO = [tuple(o) for o in x["options"]]
			aOrders = [aO, list(reversed(aO))] if x["type"] == "choice" and len(aO) > 1 else [aO]
			for n, o in enumerate(aOrders):
				aItems.append({"id": x["key"] + ("/r" if n else ""), "type": x["type"], "decide": requestOf(x, o)})
		aOut.append({"gid": hashlib.md5((k[0] + "|" + k[1]).encode()).hexdigest()[:12], "items": aItems})
	return aOut[0], aOut[1:]


def gpuPeak():
	try:
		import torch
		if torch.cuda.is_available():
			return round(sum(torch.cuda.max_memory_allocated(i) for i in range(torch.cuda.device_count())) / 2 ** 30, 2)
	except Exception:
		pass
	return None


def resetCaches(aJev):
	"""Nothing kept from the pass before: its shared starts dropped (transformers: the start kept; vLLM: the records of
	the uuids and its prefix cache)"""
	if hasattr(aJev, "backend"):
		aJev.backend.prefixes.clear()
		aJev.backend.llm.reset_prefix_cache()
	else:
		aJev.prefix = {"ids": None, "cache": None, "delta": 0, "imgKey": None}
	try:
		import torch
		torch.cuda.empty_cache()
	except Exception:
		pass


class AppEngine:
	"""The engine of the application itself: assistant_chat.py (src/.../res/ai) run as 3Denlive runs it, each group sent
	as the application sends a batch of decisions ({"batch": [{"decide": ...}]}): transformers, llama.cpp (a folder of
	GGUF files) or an API, whichever the folder of the model is"""

	def __init__(self, aModelDir, aExtraArgs, aEnv):
		import subprocess
		aScript = os.path.join(ROOT, "src", "com", "cubaix", "TDenlive", "res", "ai", "assistant_chat.py")
		aE = dict(os.environ)
		aE.update(aEnv)
		self.proc = subprocess.Popen([sys.executable, "-u", "-s", aScript, "--model-dir", aModelDir] + aExtraArgs,
			stdin=subprocess.PIPE, stdout=subprocess.PIPE, text=True, env=aE, bufsize=1)
		self.raw = {}
		self.lastCached = None
		self.peak = 0
		self.hybrid = False
		while True:
			aL = self.proc.stdout.readline()
			if not aL:
				raise RuntimeError("assistant_chat.py ended before it was ready")
			if aL.startswith("STATUS AssistantReady"):
				break
			self.line(aL)

	def line(self, aL):
		if aL.startswith("TIMING "):
			m = dict(kv.split("=", 1) for kv in aL.split()[1:] if "=" in kv)
			if "cached" in m:
				self.lastCached = int(m["cached"])
		elif aL.startswith("PEAK "):
			self.peak = max(self.peak, int(aL.split()[-1]))
		elif aL.startswith("ERROR ") or aL.startswith("FAIL "):
			raise RuntimeError(aL.strip())

	def batch(self, aDecisions):
		self.proc.stdin.write(json.dumps({"batch": [{"decide": d} for d in aDecisions]}) + "\n")
		self.proc.stdin.flush()
		while True:
			aL = self.proc.stdout.readline()
			if not aL:
				raise RuntimeError("assistant_chat.py ended")
			if aL.startswith("RESULT "):
				aR = json.loads(json.loads(aL[7:]))
				# The status line that follows each answer
				self.proc.stdout.readline()
				return aR
			self.line(aL)

	def close(self):
		try:
			self.proc.stdin.close()
			self.proc.wait(timeout=60)
		except Exception:
			self.proc.kill()


def run(aArgs):
	aWarm, aSample = groups(aArgs.groups)
	t0 = time.time()
	if aArgs.engine == "app":
		aJev = AppEngine(aArgs.model_dir, (aArgs.app_args or "").split(), dict(e.split("=", 1) for e in aArgs.env))
	elif aArgs.engine == "vllm":
		from jev3de_vllm import Jev3DeVLLM
		aJev = Jev3DeVLLM(aArgs.model_dir, quant=aArgs.quant, max_model_len=aArgs.max_model_len, gpu_mem_util=aArgs.gpu_mem_util,
						  enforce_eager=aArgs.enforce_eager, **json.loads(aArgs.engine_args or "{}"))
	else:
		from jev3de import Jev3De
		aJev = Jev3De(aArgs.model_dir, quant=aArgs.quant, pack=aArgs.pack, attn=aArgs.attn, dtype=aArgs.dtype)
	aJev.keepRaw = True
	aLoad = time.time() - t0
	aRep = {"label": aArgs.label, "engine_args": aArgs.engine_args, "engine": aArgs.engine, "model": aArgs.model_dir, "quant": aArgs.quant, "pack": aArgs.pack, "attn": aArgs.attn,
			"dtype": aArgs.dtype, "hybrid": bool(getattr(aJev, "hybrid", False)), "load_s": round(aLoad, 1), "items": {}, "batches": {}}
	t0 = time.time()
	aJev.batch([it["decide"] for it in aWarm["items"]])
	aRep["warm_s"] = round(time.time() - t0, 2)
	for aPass in ("whole", "split"):
		resetCaches(aJev)
		aRows = []
		for g in aSample:
			aParts = [g["items"]] if aPass == "whole" else [g["items"][:len(g["items"]) // 2], g["items"][len(g["items"]) // 2:]]
			for n, aPart in enumerate(aParts):
				t0 = time.time()
				aR = aJev.batch([it["decide"] for it in aPart])
				aS = time.time() - t0
				aRows.append({"gid": g["gid"], "part": n, "items": len(aPart), "s": round(aS, 4), "cached": getattr(aJev, "lastCached", None),
							  "hits": [list(h) for h in getattr(aJev, "lastHits", [])] if aArgs.engine == "vllm" else None})
				if aPass == "whole":
					for i, (it, p) in enumerate(zip(aPart, aR)):
						aRep["items"][g["gid"] + "|" + it["id"]] = {"type": it["type"], "p": p, "raw": aJev.raw.get(i)}
		aRep["batches"][aPass] = aRows
		aT = sum(r["s"] for r in aRows)
		aN = sum(r["items"] for r in aRows)
		print("%s: %d batches, %d decisions, %.1f s (%.1f ms a decision)" % (aPass, len(aRows), aN, aT, 1000 * aT / aN), flush=True)
	aRep["gpu_peak_gb"] = round(aJev.peak / 2 ** 30, 2) if aArgs.engine == "app" else gpuPeak()
	if aArgs.engine == "app":
		aRep["app_args"], aRep["env"] = aArgs.app_args, aArgs.env
		aJev.close()
	json.dump(aRep, open(aArgs.out, "w"), indent=0)
	print("written", aArgs.out, "GPU peak", aRep["gpu_peak_gb"], "GB")


def label(r):
	if r.get("label"):
		return r["label"]
	s = r["engine"] + (" pack " + (r["pack"] or "on") if r["engine"] == "transformers" else " uuid")
	s += ", " + ("4 bits" if r["quant"] == 4 else (r["dtype"] or "bf16"))
	return s + (", " + r["attn"] if r.get("attn") else "")


def compare(aFiles):
	aMissing = [f for f in aFiles if not os.path.exists(f)]
	for f in aMissing:
		print("(not run: " + os.path.basename(f) + ")")
	aFiles = [f for f in aFiles if f not in aMissing]
	if not aFiles:
		return
	aRef = json.load(open(aFiles[0]))
	aRuns = [aRef] + [json.load(open(f)) for f in aFiles[1:]]
	print("| Way | Decisions | Answer the same | Changed, reference sure | Largest / mean probability difference | Batches: whole, split (s) | ms a decision | Load (s) | GPU peak (GB) |")
	print("|---|---|---|---|---|---|---|---|---|")
	for r in aRuns:
		aKeys = [k for k in aRef["items"] if k in r["items"]]
		aSame = aSure = 0
		aMax = aSum = 0.0
		for k in aKeys:
			a, b = aRef["items"][k]["p"], r["items"][k]["p"]
			ka, kb = max(a, key=a.get), max(b, key=b.get)
			aSame += ka == kb
			aSure += ka != kb and a[ka] >= 0.6
			d = max(abs(a[x] - b.get(x, 0.0)) for x in a)
			aMax, aSum = max(aMax, d), aSum + d
		w = sum(x["s"] for x in r["batches"]["whole"])
		sp = sum(x["s"] for x in r["batches"]["split"])
		n = sum(x["items"] for x in r["batches"]["whole"])
		print("| %s | %d | %d (%.1f %%) | %d | %.4f / %.5f | %.1f, %.1f | %.1f | %s | %s |" % (label(r), len(aKeys), aSame, 100.0 * aSame / max(1, len(aKeys)),
			aSure, aMax, aSum / max(1, len(aKeys)), w, sp, 1000 * w / max(1, n), r.get("load_s"), r.get("gpu_peak_gb")))
		if r["engine"] == "vllm":
			aH = [h for x in r["batches"]["whole"] + r["batches"]["split"] for h in (x["hits"] or [])]
			print("|  | uuid: %d / %d decisions found their prefix (cached >= cut), %d with a cut of 0 |" % (
				sum(1 for c, k in aH if c >= k), len(aH), sum(1 for c, k in aH if k == 0)))


def main():
	aP = argparse.ArgumentParser()
	aS = aP.add_subparsers(dest="cmd", required=True)
	r = aS.add_parser("run")
	r.add_argument("--engine", choices=["transformers", "vllm", "app"], required=True)
	r.add_argument("--app-args", default=None, help="app: more arguments of assistant_chat.py (--gpus 0, --quant 4...)")
	r.add_argument("--env", action="append", default=[], help="app: KEY=VALUE for assistant_chat.py (TDE_LLAMA_SERVER, TDE_GGUF, TDE_LLAMA_ARGS...)")
	r.add_argument("--model-dir", required=True)
	r.add_argument("--quant", type=int, default=0)
	r.add_argument("--pack", default=None, choices=["on", "off"])
	r.add_argument("--attn", default=None)
	r.add_argument("--dtype", default=None)
	r.add_argument("--groups", type=int, default=120)
	r.add_argument("--max-model-len", type=int, default=16384)
	r.add_argument("--gpu-mem-util", type=float, default=0.85)
	r.add_argument("--enforce-eager", action="store_true")
	r.add_argument("--engine-args", default=None, help='vllm: more arguments of the engine, JSON ({"prefix_match_unit": null})')
	r.add_argument("--label", default=None, help="the name of the run in the comparison")
	r.add_argument("--out", required=True)
	c = aS.add_parser("compare")
	c.add_argument("files", nargs="+")
	a = aP.parse_args()
	run(a) if a.cmd == "run" else compare(a.files)


if __name__ == "__main__":
	main()
