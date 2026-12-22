#!/bin/bash
# The bench of the models = the tutorials of the AI assistant (tutos/tutos.json, then the questions help_cases.json): each
# step run by the model on the real application, in a sandbox (run_real_bench.sh: bubblewrap, its own home, X display and
# card), starting from the state the OFFICIAL tutorials (log/tutos, REAL_OFFICIAL) left before that step, its final state
# kept in log/real/<tag>/states (never in the official tutorials). Not filmed. Totals: real/tuto_bench.py.
#
#	tools/assistant_bench/tutos/run_tuto_bench.sh <tag> <model id> <card> ["java options"]
#
# REAL_BUILD: the classes (default tools/assistant_bench/build_tutobench, compiled once by the first run: REAL_NO_BUILD for
# the others).
ROOT="$(cd "$(dirname "$0")/../../.." && pwd)"
TAG="${1:?tag}"; ID="${2:?model id}"; GPU="${3:?card}"; OPTS="${4:-}"
export REAL_TAG="$TAG" REAL_GPU="$GPU" REAL_JAVA_OPTS="$OPTS" REAL_BUILD="${REAL_BUILD:-$ROOT/tools/assistant_bench/build_tutobench}"
unset REAL_TUTO REAL_OUT REAL_STATES CUDA_VISIBLE_DEVICES
for B in tutos help; do
	"$ROOT/tools/assistant_bench/run_real_bench.sh" "$ID" "$B"
	export REAL_NO_BUILD=1
done
python3 "$ROOT/tools/assistant_bench/real/tuto_bench.py" "$TAG"
