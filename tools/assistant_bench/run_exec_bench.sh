#!/usr/bin/env bash
# Bench of the executor alone on a simulated application (ExecBench): the real model, its tools given by groups, the
# results of the steps scripted by tools/assistant_bench/exec_cases.json.
#
#   tools/assistant_bench/run_exec_bench.sh [2B|4B|2B-4bit|4B-4bit|8B-4bit] [filter: case ids, comma separated]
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
[ -f "$BUILD/com/cubaix/TDenlive/GUI/ExecBench.class" ] || { echo "Compilation failed" >&2; exit 1; }
cd "$ROOT/distrib"
SWT="Linux/swt.jar"
[ "$(uname)" = Darwin ] && SWT="$( [ "$(uname -m)" = arm64 ] && echo MacSilicon || echo MacIntel )/swt.jar"
"$JAVAC_BIN/java" ${BENCH_JAVA_OPTS:-} -Djava.awt.headless=true -cp "$BUILD:../src:*:$SWT" com.cubaix.TDenlive.GUI.ExecBench \
	"$MODEL" "$BENCH/exec_cases.json" "$ROOT/log/assistant_exec_bench_$MODEL.json" $FILTER
