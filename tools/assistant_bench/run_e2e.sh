#!/usr/bin/env bash
# End to end test of the AI assistant on the REAL application, as a person would use it: the interface open on a virtual
# X display (Xvnc :99, nothing on your screen), a reference project of e2e/projects opened, each request typed into the
# chat, the assistant driving the interface with its real model and its screenshots, then the state of the project checked.
#
#   tools/assistant_bench/run_e2e.sh <scenario id> [more ids...]      (scenarios: e2e/scenarios.json)
#
# Everything is isolated in a temporary home (your 3De.conf copied, the models linked, the project copied): your projects and
# your logs are not touched. Report and screens: log/e2e/<scenario>.txt, <scenario>_<n>_before|after.png, 3De.log of the run.
# Needs the model installed (as the benches) and Xvnc + ImageMagick (import).
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
BENCH="$ROOT/tools/assistant_bench"
JAVA_RELEASE=27
source "$ROOT/find_jdk.sh"
JAVAC_BIN="$(find_java_bin "$JAVA_RELEASE" javac)"
[ -n "$JAVAC_BIN" ] || { echo "No JDK $JAVA_RELEASE+ found" >&2; exit 1; }
BUILD="${BENCH_BUILD:-$BENCH/build}"
OUT="${E2E_OUT:-$ROOT/log/e2e}"
mkdir -p "$OUT" "$BUILD"
if [ -z "${E2E_NO_BUILD:-}" ]; then
	rm -rf "$BUILD"; mkdir -p "$BUILD"
	( cd "$ROOT" && "$JAVAC_BIN/javac" --release "$JAVA_RELEASE" -encoding UTF-8 -nowarn -d "$BUILD" -cp "distrib/*:distrib/Linux/swt.jar" \
		$(find src "$BENCH/src" -name '*.java') 2>&1 | grep -v '^Note:' || true )
fi
[ -f "$BUILD/com/cubaix/TDenlive/GUI/ScenarioMain.class" ] || { echo "Compilation failed" >&2; exit 1; }

# The virtual display
DISP="${E2E_DISPLAY:-:99}"
if [ ! -S "/tmp/.X11-unix/X${DISP#:}" ]; then
	Xvnc "$DISP" -geometry 1920x1080 -depth 24 -SecurityTypes None -localhost >/dev/null 2>&1 &
	for i in $(seq 1 50); do [ -S "/tmp/.X11-unix/X${DISP#:}" ] && break; sleep 0.2; done
fi

JAVA="$ROOT/JVMs/Linux/bin/java"
STATUS=0
for ID in "$@"; do
	PROJECT=$(python3 -c "import json,sys; print([s['project'] for s in json.load(open('$BENCH/e2e/scenarios.json'))['scenarios'] if s['id']=='$ID'][0])")
	E="$(mktemp -d /tmp/3de_e2e_XXXXXX)"
	mkdir -p "$E/home/3Denlive" "$E/log" "$E/distrib"
	cp "$HOME/3Denlive/3De.conf" "$E/home/3Denlive/"
	ln -s "$HOME/3Denlive/Models" "$E/home/3Denlive/Models"
	cp -r "$BENCH/e2e/projects/$PROJECT" "$E/home/3Denlive/$PROJECT"
	for F in "$ROOT"/distrib/*; do ln -s "$F" "$E/distrib/$(basename "$F")"; done
	( cd "$E/distrib" && \
	  HOME="$E/home" DISPLAY="$DISP" GTK_OVERLAY_SCROLLING=0 GDK_BACKEND=x11 \
	  "$JAVA" -XX:MaxRAMPercentage=50 --enable-native-access=ALL-UNNAMED -Duser.home="$E/home" ${E2E_JAVA_OPTS:-} \
		-cp "$BUILD:$ROOT/src:$ROOT/distrib/*:$ROOT/distrib/Linux/swt.jar" -Djava.library.path="$ROOT/distrib/Linux/lib" \
		com.cubaix.TDenlive.GUI.ScenarioMain "$BENCH/e2e/scenarios.json" "$E/home/3Denlive/$PROJECT/$PROJECT.3De" \
		"$OUT/$ID.txt" "$OUT" "$ID" > "$OUT/$ID.3De.log" 2>&1 ) || STATUS=1
	cp "$E/log/Assistant.log" "$OUT/$ID.Assistant.log" 2>/dev/null || true
	# The video of the run (Recorded folder of the application: 10 images a second, to sample it afterwards)
	REC=$(ls -t "$E"/home/3Denlive/Recorded/*.mp4 2>/dev/null | head -1 || true)
	[ -n "$REC" ] && cp "$REC" "$OUT/$ID.mp4" || true
	grep -E "^(===|CHECK)" "$OUT/$ID.txt" 2>/dev/null || { echo "scenario $ID: no report (see $OUT/$ID.3De.log)"; STATUS=1; }
	rm -rf "$E"
done
exit $STATUS
