#!/usr/bin/env python3
"""Totals of the bench of the models = the tutorials of the AI assistant (tutos/run_tuto_bench.sh: each step of
tutos/tutos.json, then each question of help_cases.json, run by the model from the state the official tutorials left
before it). For each run (log/real/<tag>/tutos|help/results.jsonl), compared with the official tutorials (log/tutos):

- steps right: the plan done is the plan expected (as every real bench: RealBench, cases "expect");
- same montage: the final state of the step (the state the assistant reads, `after` of the result: project, library
  and time lines) is the one of the official tutorial; the names of the medias the step creates (a 3D model, shapes: a free name)
  are not compared, their kind, place, times, fades and effects are;
- help: routed as help, the sections and the words of the answer (RealBench, mode help).

	tools/assistant_bench/real/tuto_bench.py [tag...]   (none: every log/real/*_tuto*)

Writes tools/assistant_bench/TUTO_BENCH.md (one row per run, then the steps failed by each run) and prints it.
"""
import glob, json, os, re, sys

HERE = os.path.dirname(os.path.abspath(__file__))
BENCH = os.path.dirname(HERE)
ROOT = os.path.dirname(os.path.dirname(BENCH))
REAL = os.path.join(ROOT, "log", "real")
OFFICIAL = os.environ.get("REAL_OFFICIAL", os.path.join(ROOT, "log", "tutos"))
OUT = os.path.join(BENCH, "TUTO_BENCH.md")

# The runs: tag -> how the model runs (shown in the table)
NAMES = {
	"qwen3vl4b_q8": ("Qwen3-VL-4B-Instruct, Q8_0 GGUF", "reference"),
	"qwen3vl4b_q4km": ("Qwen3-VL-4B-Instruct, Q4_K_M GGUF", ""),
	"gemma4e4b_q4_0": ("Gemma 4 E4B-it, Q4_0 GGUF", ""),
	"qwen3vl2b_q4km_lora": ("Qwen3-VL-2B-Instruct + LoRA, Q4_K_M GGUF", ""),
	"qwen3vl2b_q4km": ("Qwen3-VL-2B-Instruct, Q4_K_M GGUF (no adapter)", ""),
	"qwen3vl2b_q8_lora": ("Qwen3-VL-2B-Instruct + LoRA, Q8_0 GGUF", ""),
	"qwen35_2b_q4km": ("Qwen3.5-2B, Q4_K_M GGUF", ""),
}
# GPU memory needed (MiB, peak measured by real/measure_vram.py: log/real/vram.json), by the tag of its measure
VRAM_TAG = {"qwen3vl4b_q8": "qwen3vl4b_q8_v173", "qwen3vl4b_q4km": "qwen3vl4b_q4km_v173", "gemma4e4b_q4_0": "gemma4e4b_q4_0_v173",
			"qwen3vl2b_q4km_lora": "qwen3vl2b_q4km_lora_v173", "qwen3vl2b_q8_lora": "qwen3vl2b_q8_lora_v173",
			"qwen35_2b_q4km": "qwen35_2b_q4km_v173", "qwen3vl2b_q4km": "qwen3vl2b_q4km_v173"}


def results(aPath):
	aLast = {}
	if os.path.exists(aPath):
		for l in open(aPath, encoding="utf-8"):
			if l.strip():
				x = json.loads(l)
				aLast[x["id"]] = x
	return aLast


def section(aState, aName):
	"""The lines of a section of the state (LIBRARY / TIME LINES)"""
	aOut, aIn = [], False
	for l in (aState or "").splitlines():
		if l.startswith(aName):
			aIn = True
			continue
		if aIn:
			if re.match(r"^[A-Z][A-Z ]+[:(]", l) and not re.match(r"^[VA]\d+:", l):
				break
			aOut.append(l.strip())
	return aOut


def libNames(aState):
	return {re.sub(r"^- ", "", l).rsplit(" (", 1)[0] for l in section(aState, "LIBRARY") if l.startswith("- ")}


def montage(aState, aKnown):
	"""The library (kinds) and the time lines of a state, the names of the medias not in aKnown replaced by *"""
	def name(n):
		return n if n in aKnown else "*"
	aLib = sorted(name(n) + " (" + l.rsplit(" (", 1)[1] for l in section(aState, "LIBRARY") if l.startswith("- ")
				  for n in [re.sub(r"^- ", "", l).rsplit(" (", 1)[0]])
	aLines = []
	for l in section(aState, "TIME LINES"):
		m = re.match(r"^([VA]\d+): (.*)$", l)
		if not m:
			continue
		aClips = [] if m.group(2).strip() == "empty" else [c.strip() for c in m.group(2).split(");") if c.strip()]
		aOut = []
		for c in aClips:
			n, _, rest = c.partition(" (")
			aOut.append(name(n) + " (" + rest.rstrip(");"))
		aLines.append(m.group(1) + ": " + " ; ".join(aOut))
	aProject = [l for l in (aState or "").splitlines() if l.startswith("PROJECT:")]
	return aProject, aLib, aLines


def sameMontage(aOff, aMine):
	"""The final state of the run is the one of the official tutorial (start: the same official state)"""
	if not aOff.get("after") or not aMine.get("after"):
		return None
	aKnown = libNames(aOff.get("before"))
	return montage(aOff["after"], aKnown) == montage(aMine["after"], aKnown)


# The tag of a run: <base>_tuto<last number of the version>[r<round>] (a round = the same version run again, after fixes
# or with other adapters); the training runs (_tutotrain...) are no rows
TAG_RE = re.compile(r"_tuto(\d+)(?:r(\d+))?$")


def base(aTag):
	return TAG_RE.sub("", aTag)


def version(aTag):
	m = TAG_RE.search(aTag)
	return ("2.0." + m.group(1) + (" round " + m.group(2) if m.group(2) else "")) if m else ""


def latestTags():
	"""The last run of each model: the highest version, then round"""
	aBest = {}
	for d in glob.glob(os.path.join(REAL, "*_tuto*")):
		t = os.path.basename(d)
		m = TAG_RE.search(t)
		if not os.path.isdir(d) or not m:
			continue
		k = (int(m.group(1)), int(m.group(2) or 1))
		if base(t) not in aBest or k > aBest[base(t)][0]:
			aBest[base(t)] = (k, t)
	return sorted(t for k, t in aBest.values())


def run(aTag):
	aBase = base(aTag)
	aRow = {"tag": aTag, "name": NAMES.get(aBase, (aTag, ""))[0], "note": NAMES.get(aBase, ("", ""))[1], "version": version(aTag)}
	m = TAG_RE.search(aTag)
	if "lora" in aBase and m and m.group(2):
		aRow["note"] = "adapter retrained on the tutorials"
	try:
		v = json.load(open(os.path.join(REAL, "vram.json"), encoding="utf-8"))
		aV = [x for x in v.values() if isinstance(x, dict) and x.get("tag") == VRAM_TAG.get(aBase)]
		aRow["vram"] = aV[0].get("peak_mib") if aV else None
	except Exception:
		aRow["vram"] = None
	aFail = []
	for aBench in ("tutos", "help"):
		aOff = results(os.path.join(OFFICIAL, aBench, "results.jsonl"))
		aMine = results(os.path.join(REAL, aTag, aBench, "results.jsonl"))
		aCases = json.load(open(os.path.join(BENCH, "tutos", "tutos.json") if aBench == "tutos" else os.path.join(BENCH, "help_cases.json"), encoding="utf-8"))["cases"]
		aIds = [c["id"] for c in aCases]
		n = ok = same = 0
		aMs = []
		for i in aIds:
			if i not in aMine:
				continue
			n += 1
			r = aMine[i]
			p = bool(r.get("pass"))
			ok += p
			s = sameMontage(aOff.get(i, {}), r) if aBench == "tutos" else None
			same += bool(s)
			if r.get("ms"):
				aMs.append(r["ms"])
			if not p or (aBench == "tutos" and s is False):
				aFail.append((aBench, i, r, p, s))
		aRow[aBench] = {"n": n, "total": len(aIds), "ok": ok, "same": same, "s": sum(aMs) / len(aMs) / 1000 if aMs else 0}
	aRow["fail"] = aFail
	return aRow


def table(aRows):
	s = ["# Bench of the models: the tutorials of the AI assistant", "",
		 "Each step of the tutorials (tools/assistant_bench/tutos/tutos.json, the pages of AI-Assistant-Tutos/) and each question "
		 "(help_cases.json) run by the model on the real application, in a sandbox, starting from the state the official tutorials "
		 "(made with the reference model) left before that step. Made by tools/assistant_bench/real/tuto_bench.py.", "",
		 "- **Steps right**: the plan done is the plan expected.",
		 "- **Same montage**: the final state of the step (project, library and time lines) is the one of the official tutorial (names of the medias created not compared).",
		 "- **Questions right**: routed as help, the documentation and the words of the answer expected (requests asked as questions: done).", "",
		 "| Model | GPU memory | Code | Steps right | Same montage | Questions right | Time a step |",
		 "|---|---|---|---|---|---|---|"]
	for r in aRows:
		t, h = r["tutos"], r["help"]
		aV = "%.1f GB" % (r["vram"] / 1024) if r.get("vram") else "?"
		aDone = "" if t["n"] == t["total"] and h["n"] == h["total"] else " (running: %d / %d steps, %d / %d questions)" % (t["n"], t["total"], h["n"], h["total"])
		s.append("| %s%s%s | %s | %s | %d / %d | %d / %d | %d / %d | %.0f s |" % (
			r["name"], " (%s)" % r["note"] if r["note"] else "", aDone, aV, r["version"], t["ok"], t["n"], t["same"], t["n"], h["ok"], h["n"], t["s"]))
	for r in aRows:
		if r["fail"]:
			s += ["", "## %s: steps and questions not as expected" % r["name"], ""]
			for aBench, i, x, p, sm in r["fail"]:
				aWhy = []
				if not p:
					aWhy.append("plan: " + (" | ".join(x.get("done", [])) or x.get("error", "-")))
				if sm is False:
					aWhy.append("montage different")
				s.append("- `%s%s`: %s" % ("help:" if aBench == "help" else "", i, "; ".join(aWhy)[:400]))
	return "\n".join(s) + "\n"


def main():
	aTags = sys.argv[1:] or latestTags()
	aOrder = list(NAMES)
	aRows = sorted([run(t) for t in aTags], key=lambda r: (aOrder.index(base(r["tag"])) if base(r["tag"]) in aOrder else 99, r["tag"]))
	if len(sys.argv) > 1:  # one run: the table of all of them
		aAll = latestTags()
		aRows = sorted([run(t) for t in aAll], key=lambda r: (aOrder.index(base(r["tag"])) if base(r["tag"]) in aOrder else 99, r["tag"]))
	aRows.sort(key=lambda r: ((1,) if not r["tutos"]["n"] and not r["help"]["n"] else (0,)) + tuple(
		-(a / float(n)) if n else 0 for a, n in ((r["tutos"]["ok"], r["tutos"]["n"]), (r["tutos"]["same"], r["tutos"]["n"]), (r["help"]["ok"], r["help"]["n"]))))
	aText = table(aRows)
	open(OUT, "w", encoding="utf-8").write(aText)
	print(aText)


if __name__ == "__main__":
	main()
