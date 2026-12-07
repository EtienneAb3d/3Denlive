#!/usr/bin/env bash
# Regression bench of the AI assistant: every request of cases.json planned by the state machine of the application
# (AssistantPlanner.dryRun()) with the real model, on the projects of projects.json, nothing done; the steps planned
# compared with the steps expected. Run it before and after any change of the planner, its prompts or its decisions.
#
#   tools/assistant_bench/run_bench.sh [2B|4B] [filter: ids, categories or languages, comma separated]
#
# Needs the model installed (~/3Denlive/Models, the assistant of the application downloads it) and its GPU memory
# free (close the application, or its assistant model, first). Report: log/assistant_bench_<model>.json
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
[ -f "$BUILD/com/cubaix/TDenlive/GUI/AssistantBench.class" ] || { echo "Compilation failed" >&2; exit 1; }
cd "$ROOT/distrib"
SWT="Linux/swt.jar"
[ "$(uname)" = Darwin ] && SWT="$( [ "$(uname -m)" = arm64 ] && echo MacSilicon || echo MacIntel )/swt.jar"
"$JAVAC_BIN/java" ${BENCH_JAVA_OPTS:-} -Djava.awt.headless=true -cp "$BUILD:../src:*:$SWT" com.cubaix.TDenlive.GUI.AssistantBench \
	"$MODEL" "$BENCH/cases.json" "$BENCH/projects.json" "$ROOT/log/assistant_bench_$MODEL.json" $FILTER
