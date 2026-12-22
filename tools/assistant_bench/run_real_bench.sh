#!/usr/bin/env bash
# Benches of the AI assistant on the REAL application, each case in a SANDBOX of its own (bubblewrap): the whole machine
# read only, a copy of the world of the benches (real/make_world.py: the projects of projects.json as real projects, the
# files the requests name) as the home folder, a private /tmp, no network, the graphics cards given, its own virtual screen
# (Xvnc inside the sandbox). The application started on the project of the case, the request typed into the chat, the
# assistant seeing the window and acting for real (RealBench); what it did compared with the plan expected (plans,
# heldout) or its help checked (help). Nothing a case does can reach another case or the files of this machine: the
# sandbox is deleted after the case, the models are read only (a download fails).
#
#   tools/assistant_bench/run_real_bench.sh <model id> <plans|heldout|train|help> [ids or categories or languages, comma separated]
#
# REAL_TAG (default the model id): name of the results, log/real/<tag>/<bench>/ (results.jsonl, one line a case, the
# cases already there skipped: a run stopped goes on); REAL_GPU: the cards shown to the sandbox (nvidia-smi indexes, comma
# separated, default 0: the sandbox sees them as its cards 0, 1...; two runs at once: one card each, a model spread over
# two cards: "0,1"); REAL_JAVA_OPTS: options of the application (-Dtde.assistantModelDir=<folder>,
# -Dtde.assistantFull=on...); REAL_BUILD / REAL_NO_BUILD as BENCH_BUILD / E2E_NO_BUILD. The other variables of the
# environment go into the sandbox (PYTHONPATH: packages of a bench only, see real/jobs.json). REAL_LORA_FOLDS: a JSON file
# case id -> folder of a LoRA adapter (tools/assistant_bench/lora): each case run with the adapter that never learned its
# decisions (-Dtde.assistantLora=<folder>; the mode and its threshold in REAL_JAVA_OPTS, -Dtde.assistantLoraMode=...).
# The images given to the model are kept with the log of each case (<case>.images/, the training data of the decisions).
# REAL_TUTO=1: each case filmed as a tutorial (RealBench -Dtde.tuto=on: the recorder of the application, the pointer of the
# user typing the request, the montage played at the end), the video kept as <case>.mp4 (tools/assistant_bench/tutos/);
# REAL_OUT: the folder of the results instead of log/real/<tag>/<bench> (the tutorials are no evaluation of the report).
#
#   tools/assistant_bench/run_real_bench.sh - cmd
#
# A command of the queue (real/queue.py) on its cards, outside any sandbox (the training of an adapter, the answers of a
# teacher): REAL_CMD run from the root of the project with the cards REAL_GPU only (CUDA_VISIBLE_DEVICES).
set -uo pipefail
ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
BENCH="$ROOT/tools/assistant_bench"
MODEL="$1"
KIND="$2"
FILTER="${3:-}"
TAG="${REAL_TAG:-$MODEL}"
GPU="${REAL_GPU:-0}"
WORLD="$BENCH/real/world"
if [ "$KIND" = cmd ]; then
	cd "$ROOT" || exit 1
	echo "$(date +%H:%M:%S) $TAG: cards $GPU: ${REAL_CMD:-}"
	CUDA_DEVICE_ORDER=PCI_BUS_ID CUDA_VISIBLE_DEVICES="$GPU" exec bash -c "${REAL_CMD:?REAL_CMD: the command}"
fi
case "$KIND" in
	plans) CASES="$BENCH/cases.json"; MODE=plans ;;
	heldout) CASES="$BENCH/cases_heldout.json"; MODE=plans ;;
	train) CASES="$BENCH/cases_train.json"; MODE=plans ;;
	help) CASES="$BENCH/help_cases.json"; MODE=help ;;
	# The tutorials (tutos/tutos.json): chains of cases, each one starting from the montage the case before made
	tutos) CASES="$BENCH/tutos/tutos.json"; MODE=plans ;;
	# Each step of the tutorials in the other languages (tutos/make_tuto_train.py), from the same official start state:
	# the training data of the LoRA adapters
	tutos_train) CASES="$BENCH/tutos/tutos_train.json"; MODE=plans ;;
	*) echo "plans, heldout, train, help, tutos or tutos_train" >&2; exit 2 ;;
esac
# The states of the montages after the cases (a case "after": <id> starts from the project saved after the case <id>):
# saved for the tutorials (or REAL_SAVE_STATE=1), in REAL_STATES (default <results>/../states, shared by the benches of a
# run: the help questions of the tutorials are asked on a montage of them)
{ [ "$KIND" = tutos ] || [ "$KIND" = tutos_train ] || [ "$KIND" = help ]; } && export REAL_CASE_LNG=1
[ -f "$WORLD/worlds.json" ] || { echo "No world: run tools/assistant_bench/real/make_world.py" >&2; exit 1; }
command -v bwrap >/dev/null || { echo "bubblewrap (bwrap) is needed" >&2; exit 1; }
source "$ROOT/find_jdk.sh"
JAVAC_BIN="$(find_java_bin 27 javac)"
BUILD="${REAL_BUILD:-$BENCH/build_real}"
if [ -z "${REAL_NO_BUILD:-}" ]; then
	rm -rf "$BUILD"; mkdir -p "$BUILD"
	( cd "$ROOT" && "$JAVAC_BIN/javac" --release 27 -encoding UTF-8 -nowarn -d "$BUILD" -cp "distrib/*:distrib/Linux/swt.jar" \
		$(find src "$BENCH/src" -name '*.java') 2>&1 | grep -v '^Note:' || true )
	# The resources of src (languages, scripts of the models, images) and the documentation of the assistant copied with
	# the classes: the jobs of the queue (REAL_NO_BUILD) read the version built, not the files edited meanwhile (the
	# documentation and src were read live from the folder of the project: an edit changed the cases in progress)
	( cd "$ROOT/src" && tar cf - --exclude='*.java' --exclude='__pycache__' . ) | ( cd "$BUILD" && tar xf - )
	cp -r "$ROOT/distrib/Assistant" "$BUILD/Assistant"
fi
[ -f "$BUILD/com/cubaix/TDenlive/GUI/RealBench.class" ] || { echo "Compilation failed" >&2; exit 1; }
JAVA="$ROOT/JVMs/Linux/bin/java"
OUT="${REAL_OUT:-$ROOT/log/real/$TAG/$KIND}"
STATES="${REAL_STATES:-$(dirname "$OUT")/states}"
SAVE_STATE=0
{ [ "$KIND" = tutos ] || [ -n "${REAL_SAVE_STATE:-}" ]; } && SAVE_STATE=1
# Where a case "after": <id> takes its project from. The generation of the official tutorials (REAL_TUTO) chains its own
# cases (STATES). An evaluation of a model (the bench = the tutorials, tutos and help) starts each step from the state the
# OFFICIAL tutorials left before it (REAL_OFFICIAL, default log/tutos: states/, and the results compared by
# real/tuto_bench.py), never from what the model itself made at the step before (one failure no longer spoils the steps
# after it), and writes its own states elsewhere (STATES: log/real/<tag>/states): the official tutorials are never written
OFFICIAL="${REAL_OFFICIAL:-$ROOT/log/tutos}"
if [ -n "${REAL_START_STATES:-}" ]; then
	START_STATES="$REAL_START_STATES"
elif [ -n "${REAL_TUTO:-}" ]; then
	START_STATES="$STATES"
else
	START_STATES="$OFFICIAL/states"
	if [ "$(realpath -m "$STATES")" = "$(realpath -m "$START_STATES")" ]; then
		echo "An evaluation never writes the states of the official tutorials ($START_STATES): give another REAL_STATES / REAL_OUT" >&2
		exit 2
	fi
fi
mkdir -p "$OUT"
RES="$OUT/results.jsonl"
touch "$RES"

# The cases: id and project (world) of each, filtered
mapfile -t CASELIST < <(python3 - "$CASES" "$FILTER" "$RES" <<'EOF'
import json, sys
cases = json.load(open(sys.argv[1], encoding="utf-8"))["cases"]
filt = [f.strip().lower() for f in sys.argv[2].split(",") if f.strip()]
done = set()
for l in open(sys.argv[3], encoding="utf-8"):
	try:
		done.add(json.loads(l)["id"])
	except Exception:
		pass
for c in cases:
	if filt and not ({c["id"].lower(), str(c.get("cat", "")).lower(), str(c.get("lng", "")).lower()} & set(filt)):
		continue
	if c["id"] in done:
		continue
	print(c["id"], c.get("project", "empty"), c.get("after", "-"))
EOF
)
echo "$TAG $KIND: ${#CASELIST[@]} cases to run (card $GPU)"

# The devices of the sandbox: the card chosen only (torch and nvidia-smi then see one card)
DEVS=(--dev /dev --tmpfs /dev/shm)
GPUDEVS=()
for G in ${GPU//,/ }; do GPUDEVS+=("/dev/nvidia$G"); done
for D in /dev/nvidiactl /dev/nvidia-uvm /dev/nvidia-uvm-tools /dev/nvidia-modeset "${GPUDEVS[@]}"; do
	[ -e "$D" ] && DEVS+=(--dev-bind "$D" "$D")
done

for LINE in "${CASELIST[@]}"; do
	read -r ID PROJ AFTER <<< "$LINE"
	E="$(mktemp -d /tmp/3de_real_XXXXXX)"
	mkdir -p "$E/home" "$E/log" "$E/distrib" "$E/screens" "$E/run"
	chmod 700 "$E/run"
	cp -a "$WORLD/home/." "$E/home/"
	read -r PDIR PFILE PSAVED < <(python3 -c "import json; w=json.load(open('$WORLD/worlds.json'))['$PROJ']; print(w['dir'], w['file'], w['saved'])")
	if [ "$PROJ" != demo ]; then
		mkdir -p "$E/home/3Denlive/$PDIR"
		cp -a "$WORLD/worlds/$PROJ/." "$E/home/3Denlive/$PDIR/"
	fi
	PROJECT="$E/home/3Denlive/$PDIR/$PFILE"
	# A new project never saved: the application started without project (its file only gave the medias: none)
	[ "$PSAVED" = False ] && PROJECT="-" && rm -rf "$E/home/3Denlive/$PDIR"
	# A case of a chain: the project as the case before left it (its folder, under ~/3Denlive)
	if [ "$AFTER" != "-" ]; then
		if [ ! -f "$START_STATES/$AFTER/state.json" ]; then
			echo "  $ID: no state of $AFTER in $START_STATES: skipped"
			python3 -c "import json,sys; print(json.dumps({'id': sys.argv[1], 'error': 'no state of '+sys.argv[2]}))" "$ID" "$AFTER" >> "$RES"
			chmod -R u+rwx "$E" 2>/dev/null; rm -rf "$E"
			continue
		fi
		read -r SDIR SFILE < <(python3 -c "import json; s=json.load(open('$START_STATES/$AFTER/state.json')); print(s['dir'], s['file'])")
		rm -rf "$E/home/3Denlive/$SDIR"; mkdir -p "$E/home/3Denlive/$SDIR"
		cp -a "$START_STATES/$AFTER/files/." "$E/home/3Denlive/$SDIR/"
		PROJECT="$E/home/3Denlive/$SDIR/$SFILE"
	fi
	# The STANDARD configuration of a new installation, not the one of the user (2.0.181: the tutorials showed a monitor
	# at the output rate, settings of the user): only the language of the interface (EN: a first start asks it), the
	# decoding speed of the HDR videos measured on this machine (a measure, not a setting: <hdrDecodeFps>) and the model
	# of the bench; the defaults of TDConfig for everything else. A case whose test needs another setting gives it in
	# "conf" (cases*.json: {"monitorFps": "Original"} for a time shift of the views, the Pulfrich effect...), tag -> value
	python3 - "$E/home/3Denlive/3De.conf" "$MODEL" "$HOME/3Denlive/3De.conf" "$CASES" "$ID" <<'EOF'
import json, os, re, sys
p, m, user, cases, cid = sys.argv[1:6]
aTags = {"lng": "EN"}
try:
	aM = re.search(r"<hdrDecodeFps>([^<]*)</hdrDecodeFps>", open(user, encoding="utf-8").read())
	if aM:
		aTags["hdrDecodeFps"] = aM.group(1)
except Exception:
	pass
for c in json.load(open(cases, encoding="utf-8"))["cases"]:
	if c["id"] == cid:
		# A tutorial: the interface in the language of its request (the user of the video speaks the language of his
		# interface)
		# (its evaluation too: tutos and help, REAL_CASE_LNG, as the official tutorial it is compared with)
		if (os.environ.get("REAL_TUTO") or os.environ.get("REAL_CASE_LNG")) and c.get("lng"):
			aTags["lng"] = c["lng"].upper()
		aTags.update({k: str(v) for k, v in c.get("conf", {}).items()})
aTags["aiAssistantModel"] = m
open(p, "w", encoding="utf-8").write("".join("<%s>%s</%s>\n" % (k, v, k) for k, v in aTags.items()))
EOF
	# The models: the folder of the user seen through an overlay whose writes (the scripts copied next to the models, a
	# download) go into the sandbox, deleted with it
	mkdir -p "$E/home/3Denlive/Models" "$E/models_up" "$E/models_work"
	for F in "$ROOT"/distrib/*; do ln -s "$F" "$E/distrib/$(basename "$F")"; done
	# The documentation of the version built (see the build)
	[ -d "$BUILD/Assistant" ] && ln -sfn "$BUILD/Assistant" "$E/distrib/Assistant"
	# A model folder of the options under ~/3Denlive/Models: seen through that overlay (the application copies its script
	# next to the model: the folder of the user is read only in the sandbox, every case of Bonsai failed on it)
	export CASE_JAVA_OPTS="${REAL_JAVA_OPTS:-}"; CASE_JAVA_OPTS="${CASE_JAVA_OPTS//"$HOME/3Denlive/Models"/"$E/home/3Denlive/Models"}"
	# The adapter of the case (the one that never learned its decisions)
	if [ -n "${REAL_LORA_FOLDS:-}" ]; then
		LORA="$(python3 -c "import json,sys; print(json.load(open(sys.argv[1])).get(sys.argv[2], ''))" "$REAL_LORA_FOLDS" "$ID" 2>/dev/null)"
		# A run of an adapter never goes on without it (its results would be those of the model alone)
		if [ -z "$LORA" ] || [ ! -f "$LORA/adapter.safetensors" ]; then
			echo "$ID: no LoRA adapter in $REAL_LORA_FOLDS (${LORA:-none}): the bench stops"
			rm -rf "$E"
			exit 3
		fi
		CASE_JAVA_OPTS="$CASE_JAVA_OPTS -Dtde.assistantLora=$LORA"
	fi
	# The images sent to the model, kept with the log of the case (exact images of the training data)
	CASE_JAVA_OPTS="$CASE_JAVA_OPTS -Dtde.assistantImageLog=$E/log/images"
	[ -n "${REAL_TUTO:-}" ] && CASE_JAVA_OPTS="$CASE_JAVA_OPTS -Dtde.tuto=on"
	[ "$SAVE_STATE" = 1 ] && CASE_JAVA_OPTS="$CASE_JAVA_OPTS -Dtde.saveState=on"
	# A window manager for the tutorials (borders and titles of the windows, as on a desktop): openbox
	# unpacked into real/world/openbox (apt-get download openbox libobrender32 libobt2 libimlib2t64 + dpkg -x)
	WM=""
	[ -n "${REAL_TUTO:-}" ] && [ -x "$ROOT/tools/assistant_bench/real/world/openbox/usr/bin/openbox" ] && WM="$ROOT/tools/assistant_bench/real/world/openbox"
	T0=$(date +%s)
	timeout 900 bwrap --ro-bind / / "${DEVS[@]}" --proc /proc --tmpfs /tmp --bind "$E" "$E" \
		--overlay-src "$HOME/3Denlive/Models" --overlay "$E/models_up" "$E/models_work" "$E/home/3Denlive/Models" \
		--setenv HOME "$E/home" --setenv TDE_WM "$WM" --setenv XDG_RUNTIME_DIR "$E/run" --unsetenv DBUS_SESSION_BUS_ADDRESS \
		--unshare-pid --unshare-net --unshare-ipc --die-with-parent --chdir "$E/distrib" \
		bash -c '
			Xvnc :99 -geometry 1920x1080 -depth 24 -SecurityTypes None -localhost -extension GLX > "$HOME/../log/Xvnc.log" 2>&1 &
			for i in $(seq 1 50); do [ -S /tmp/.X11-unix/X99 ] && break; sleep 0.2; done
			export DISPLAY=:99 GTK_OVERLAY_SCROLLING=0 GDK_BACKEND=x11
			# The arrow as pointer (no window manager: the X cross of the root window, filmed by the tutorials)
			command -v xsetroot >/dev/null && xsetroot -cursor_name left_ptr 2>/dev/null
			if [ -n "$TDE_WM" ]; then
				LD_LIBRARY_PATH="$TDE_WM/usr/lib/x86_64-linux-gnu" XDG_DATA_DIRS="$TDE_WM/usr/share" XDG_CONFIG_DIRS="$TDE_WM/etc/xdg" \
					"$TDE_WM/usr/bin/openbox" > "$HOME/../log/openbox.log" 2>&1 &
				sleep 0.5
			fi
			"$0" -XX:MaxRAMPercentage=50 --enable-native-access=ALL-UNNAMED -Duser.home="$HOME" ${CASE_JAVA_OPTS:-} \
				-cp "$1:'"$ROOT"'/src:'"$ROOT"'/distrib/*:'"$ROOT"'/distrib/Linux/swt.jar" -Djava.library.path='"$ROOT"'/distrib/Linux/lib \
				com.cubaix.TDenlive.GUI.RealBench "$2" "$3" "$4" "$5" "$6" "$7"
		' "$JAVA" "$BUILD" "$MODE" "$CASES" "$ID" "$PROJECT" "$E/result.json" "$E/screens" > "$E/log/3De.out" 2>&1
	RC=$?
	if [ -s "$E/result.json" ]; then
		cat "$E/result.json" >> "$RES"
	else
		python3 -c "import json,sys; print(json.dumps({'id': sys.argv[1], 'error': 'no result (exit '+sys.argv[2]+')'}))" "$ID" "$RC" >> "$RES"
	fi
	# The state of the montage after the case: the folder of its project (saved by RealBench), for the cases after it
	if [ "$SAVE_STATE" = 1 ] && [ -s "$E/result.json" ]; then
		SP=$(python3 -c "import json,sys; print(json.load(open(sys.argv[1])).get('projectFile') or '')" "$E/result.json" 2>/dev/null)
		case "$SP" in
			"$E/home/3Denlive/"*)
				SREL="${SP#"$E/home/3Denlive/"}"
				rm -rf "$STATES/$ID"; mkdir -p "$STATES/$ID/files"
				cp -a "$(dirname "$SP")/." "$STATES/$ID/files/"
				rm -rf "$STATES/$ID/files/Recorded"
				python3 -c "import json,sys; json.dump({'dir': sys.argv[1], 'file': sys.argv[2]}, open(sys.argv[3], 'w'))" \
					"$(dirname "$SREL")" "$(basename "$SREL")" "$STATES/$ID/state.json" ;;
		esac
	fi
	cp "$E/log/Assistant.log" "$OUT/$ID.Assistant.log" 2>/dev/null || true
	# The log of llama-server (a GGUF model), compressed
	[ -f "$E/log/Assistant.llama-server.log" ] && gzip -c "$E/log/Assistant.llama-server.log" > "$OUT/$ID.llama-server.log.gz" 2>/dev/null || true
	if [ -d "$E/log/images" ]; then
		rm -rf "$OUT/$ID.images"; cp -r "$E/log/images" "$OUT/$ID.images" 2>/dev/null || true
	fi
	tail -200 "$E/log/3De.out" > "$OUT/$ID.out" 2>/dev/null || true
	grep -a "^Tuto" "$E/log/3De.out" > "$OUT/$ID.tuto.txt" 2>/dev/null || true
	cp "$E/screens/"*.png "$OUT/" 2>/dev/null || true
	cp "$E/screens/"*.mp4 "$OUT/" 2>/dev/null || true
	python3 - "$RES" "$ID" "$(( $(date +%s) - T0 ))" <<'EOF'
import json, sys
r = [json.loads(l) for l in open(sys.argv[1], encoding="utf-8") if l.strip()]
r = [x for x in r if x["id"] == sys.argv[2]][-1]
if "error" in r:
	print("  !! %s ERROR %s (%s s)" % (r["id"], r["error"], sys.argv[3]))
else:
	s = "ok" if r.get("pass") else ("~~" if r.get("actions") else "XX")
	print("  %s %s (%.1f s, model %.1f s, sandbox %s s)%s" % (s, r["id"], r["ms"] / 1000, r["loadMs"] / 1000, sys.argv[3], " TIMEOUT" if r.get("timeout") else ""))
	if not r.get("pass") and r.get("mode") == "plans":
		print("       expected: " + " | ".join(r.get("expected", [])))
		print("       done:     " + " | ".join(r.get("done", [])))
EOF
	chmod -R u+rwx "$E" 2>/dev/null; rm -rf "$E"
done
python3 "$BENCH/real/summary.py" "$RES"
