#!/usr/bin/env bash
# Bench of the help of the AI assistant (HelpBench): each request for help of help_cases.json routed by the real
# planner (one question, in English), its documentation found by the knowledge graph and by the decisions, the answer
# written with each, checked by the words it must say.
#
#   tools/assistant_bench/run_help_bench.sh [2B|4B|2B-4bit|4B-4bit|8B-4bit] [filter: case ids or languages, comma separated]
#
# Same needs as run_bench.sh (the model installed, its GPU memory free). BENCH_JAVA_OPTS / BENCH_BUILD as there.
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
BENCH="$ROOT/tools/assistant_bench"
MODEL="${1:-2B}"
FILTER="${2:-}"
JAVA_RELEASE=27
source "$ROOT/find_jdk.sh"
JAVAC_BIN="$(find_java_bin "$JAVA_RELEASE" javac)"
[ -n "$JAVAC_BIN" ] || { echo "No JDK $JAVA_RELEASE+ found" >&2; exit 1; }
BUILD="${BENCH_BUILD:-$BENCH/build}"
rm -rf "$BUILD"
mkdir -p "$BUILD" "$ROOT/log"
cd "$ROOT"
"$JAVAC_BIN/javac" --release "$JAVA_RELEASE" -encoding UTF-8 -nowarn -d "$BUILD" -cp "distrib/*:distrib/Linux/swt.jar" \
	$(find src "$BENCH/src" -name '*.java') 2>&1 | grep -v '^Note:' || true
[ -f "$BUILD/com/cubaix/TDenlive/GUI/HelpBench.class" ] || { echo "Compilation failed" >&2; exit 1; }
cd "$ROOT/distrib"
SWT="Linux/swt.jar"
[ "$(uname)" = Darwin ] && SWT="$( [ "$(uname -m)" = arm64 ] && echo MacSilicon || echo MacIntel )/swt.jar"
"$JAVAC_BIN/java" ${BENCH_JAVA_OPTS:-} -Djava.awt.headless=true -cp "$BUILD:../src:*:$SWT" com.cubaix.TDenlive.GUI.HelpBench \
	"$MODEL" "$BENCH/help_cases.json" "$BENCH/projects.json" "$ROOT/log/assistant_help_bench_$MODEL.json" $FILTER
