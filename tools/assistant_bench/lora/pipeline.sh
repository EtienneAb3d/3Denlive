#!/usr/bin/env bash
# The whole preparation of the LoRA adapters of the decisions, as one job of the queue of the real benches
# (real/queue.py, "bench": "cmd", REAL_CMD="bash tools/assistant_bench/lora/pipeline.sh [steps]"), on the cards REAL_GPU
# (nvidia-smi indexes, comma separated):
#   teacher  the decisions no teacher answered scored by Qwen3-VL-4B 4 bits (score_teacher.py, one part a card)
#   data     the data made again with them (make_dataset.py), then the ideal targets (ideal.py: decisions_ideal.jsonl,
#            what train_lora.py learns by default; LORA_DECISIONS=decisions.jsonl: the teachers as they are)
#   smoke    a short training on one card (64 samples), to stop at once on an error
#   sweep    the learning rate, the duration, then the final adapters (sweep.py, one training a card)
#   trials   only the learning rate and the duration (sweep.py --only duration)
#   final    the final adapters at the best setting of the trials (sweep.py: the trials done are not trained again);
#            LORA_SWEEP_ARGS="--best <lr>,<epochs>": the setting known best, no trial; LORA_ROOT: another folder of adapters
#   gguf     the final adapters as GGUF LoRA adapters of llama.cpp (lora_to_gguf.py: adapter.gguf of each fold)
# Default: all of them in that order. Each step goes on where it stopped (scores and trainings already done kept).
# LORA_SWEEP_ARGS: other arguments of sweep.py (sweep / trials / final), e.g. "--max-epochs 2".
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/../../.." && pwd)"
L="$ROOT/tools/assistant_bench/lora"
DATA="${LORA_DATA:-$ROOT/assistant_train_data}"
PY="${LORA_PY:-$HOME/3Denlive/Models/Python/wan-env/bin/python}"
CARDS="${REAL_GPU:-0}"
STEPS="${*:-teacher data smoke sweep}"
export CUDA_DEVICE_ORDER=PCI_BUS_ID
IFS=, read -r -a CARD <<< "$CARDS"
N=${#CARD[@]}
say() { echo "$(date +%H:%M:%S) PIPELINE $*"; }
for S in $STEPS; do
	case "$S" in
	teacher)
		say "teacher on cards $CARDS"
		PIDS=()
		for i in "${!CARD[@]}"; do
			CUDA_VISIBLE_DEVICES="${CARD[$i]}" "$PY" -u "$L/score_teacher.py" --data "$DATA" --part "$i/$N" > "$DATA/teacher_part$i.log" 2>&1 &
			PIDS+=($!)
		done
		for p in "${PIDS[@]}"; do wait "$p"; done
		tail -n 2 "$DATA"/teacher_part*.log
		;;
	data)
		say "data"
		"$PY" -u "$L/make_dataset.py" --out "$DATA"
		"$PY" -u "$L/ideal.py" --data "$DATA"
		;;
	smoke)
		say "smoke on card ${CARD[0]}"
		rm -rf "$DATA/adapters/smoke"
		CUDA_VISIBLE_DEVICES="${CARD[0]}" "$PY" -u "$L/train_lora.py" --data "$DATA" --out "$DATA/adapters/smoke" --fold 0 \
			--max-train 64 --epochs 1 --max-val 64 --no-test
		;;
	sweep|final)
		say "$S on cards $CARDS"
		"$PY" -u "$L/sweep.py" --data "$DATA" --cards "$CARDS" ${LORA_ROOT:+--root "$LORA_ROOT"} ${LORA_SWEEP_ARGS:-}
		;;
	gguf)
		# The final adapters as GGUF LoRA adapters of llama.cpp (the 2B-LoRA of the benches: adapter.gguf of each fold)
		R="${LORA_ROOT:-$DATA/adapters}"
		for D in "$R"/final/fold*; do
			[ -f "$D/adapter.safetensors" ] || continue
			say "gguf $D"
			"$PY" -u "$L/lora_to_gguf.py" "$D" "$D/adapter.gguf"
		done
		;;
	trials)
		say "trials on cards $CARDS"
		"$PY" -u "$L/sweep.py" --data "$DATA" --cards "$CARDS" --only duration ${LORA_SWEEP_ARGS:-}
		;;
	*)
		say "unknown step $S"; exit 2;;
	esac
done
say "done: $STEPS"
