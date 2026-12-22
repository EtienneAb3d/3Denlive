#!/usr/bin/env bash
# The evaluation of the ways of reading the decisions (2.0.171) on the graphics cards: engine_bench.py on the real
# decisions of the benches, and check_identity.py, one chain per card (both run at the same time):
#   card 0: Qwen3-VL-4B 4 bits (the model advised): transformers packed (the application), not packed (vLLM 0.35 has no
#           bitsandbytes: no nf4 there)
#   card 1: Qwen3-VL-4B bf16: transformers packed, not packed, vLLM uuid; then Qwen3.5-4B bf16 (hybrid): transformers,
#           vLLM uuid
# then check_identity.py --engine vllm: Qwen3-VL-4B bf16 against the original (assistant_chat.py), Qwen3.5-4B (the uuid
# index of a hybrid model). Results in log/engines/ (gitignored, as log/). Waits for a process first (WAIT_PID).
#     tools/assistant_bench/run_engine_eval.sh [groups] [all|vllm]   (vllm: only the runs of vLLM, both cards)
set -u
ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
B="$ROOT/tools/assistant_bench"
OUT="$ROOT/log/engines"
mkdir -p "$OUT"
W="$HOME/3Denlive/Models/Python/wan-env/bin/python"
V="$HOME/3Denlive/Models/Python/vllm-env/bin/python"
M="$HOME/3Denlive/Models"
G="${1:-120}"
WHAT="${2:-all}"
FLA="$B/real/world/pylib"
export PYTHONUNBUFFERED=1 USE_HUB_KERNELS=0 CUDA_DEVICE_ORDER=PCI_BUS_ID PYTORCH_CUDA_ALLOC_CONF=expandable_segments:True
if [ -n "${WAIT_PID:-}" ]; then
	while kill -0 "$WAIT_PID" 2>/dev/null; do sleep 15; done
fi
step() {  # card name command...
	local c="$1" n="$2"; shift 2
	echo "$(date +%T) START $n (card $c)"
	CUDA_VISIBLE_DEVICES="$c" "$@" > "$OUT/$n.log" 2>&1
	local rc=$?
	echo "$(date +%T) END $n exit $rc"
}
card0() {
	if [ "$WHAT" = vllm ]; then
		step 0 q4b_bf16_vllm "$V" "$B/engine_bench.py" run --engine vllm --model-dir "$M/Qwen3-VL-4B-Instruct" --groups "$G" --max-model-len 4096 --gpu-mem-util 0.92 --out "$OUT/q4b_bf16_vllm.json"
		step 0 check_q4b_bf16_vllm "$V" "$B/Jev3De/scripts/check_identity.py" --model-dir "$M/Qwen3-VL-4B-Instruct" --device auto --engine vllm --max-model-len 4096 --gpu-mem-util 0.92 --out "$OUT/check_q4b_bf16_vllm.json"
		return
	fi
	step 0 q4b_4bit_pack "$W" "$B/engine_bench.py" run --engine transformers --model-dir "$M/Qwen3-VL-4B-Instruct" --quant 4 --groups "$G" --out "$OUT/q4b_4bit_pack.json"
	step 0 q4b_4bit_nopack "$W" "$B/engine_bench.py" run --engine transformers --model-dir "$M/Qwen3-VL-4B-Instruct" --quant 4 --pack off --groups "$G" --out "$OUT/q4b_4bit_nopack.json"
	step 0 check_q4b_bf16_vllm "$V" "$B/Jev3De/scripts/check_identity.py" --model-dir "$M/Qwen3-VL-4B-Instruct" --device auto --engine vllm --max-model-len 4096 --gpu-mem-util 0.92 --out "$OUT/check_q4b_bf16_vllm.json"
}
card1() {
	if [ "$WHAT" = vllm ]; then
		step 1 q35_4b_bf16_vllm "$V" "$B/engine_bench.py" run --engine vllm --model-dir "$M/Qwen3.5-4B" --groups "$G" --max-model-len 4096 --gpu-mem-util 0.92 --out "$OUT/q35_4b_bf16_vllm.json"
		step 1 check_q35_4b_vllm "$V" "$B/Jev3De/scripts/check_identity.py" --model-dir "$M/Qwen3.5-4B" --device auto --engine vllm --no-original --max-model-len 4096 --gpu-mem-util 0.92 --out "$OUT/check_q35_4b_vllm.json"
		return
	fi
	step 1 q4b_bf16_pack "$W" "$B/engine_bench.py" run --engine transformers --model-dir "$M/Qwen3-VL-4B-Instruct" --groups "$G" --out "$OUT/q4b_bf16_pack.json"
	step 1 q4b_bf16_nopack "$W" "$B/engine_bench.py" run --engine transformers --model-dir "$M/Qwen3-VL-4B-Instruct" --pack off --groups "$G" --out "$OUT/q4b_bf16_nopack.json"
	step 1 q4b_bf16_vllm "$V" "$B/engine_bench.py" run --engine vllm --model-dir "$M/Qwen3-VL-4B-Instruct" --groups "$G" --max-model-len 4096 --gpu-mem-util 0.92 --out "$OUT/q4b_bf16_vllm.json"
	step 1 q35_4b_bf16_tf env PYTHONPATH="$FLA" "$W" "$B/engine_bench.py" run --engine transformers --model-dir "$M/Qwen3.5-4B" --groups "$G" --out "$OUT/q35_4b_bf16_tf.json"
	step 1 q35_4b_bf16_vllm "$V" "$B/engine_bench.py" run --engine vllm --model-dir "$M/Qwen3.5-4B" --groups "$G" --max-model-len 4096 --gpu-mem-util 0.92 --out "$OUT/q35_4b_bf16_vllm.json"
	step 1 check_q35_4b_vllm "$V" "$B/Jev3De/scripts/check_identity.py" --model-dir "$M/Qwen3.5-4B" --device auto --engine vllm --no-original --max-model-len 4096 --gpu-mem-util 0.92 --out "$OUT/check_q35_4b_vllm.json"
}
card0 &
card1 &
wait
echo "$(date +%T) ALL DONE"
"$W" "$B/engine_bench.py" compare "$OUT/q4b_4bit_pack.json" "$OUT/q4b_4bit_nopack.json" > "$OUT/compare_q4b_4bit.md" 2>&1
"$W" "$B/engine_bench.py" compare "$OUT/q4b_bf16_pack.json" "$OUT/q4b_bf16_nopack.json" "$OUT/q4b_bf16_vllm.json" "$OUT/q4b_4bit_pack.json" > "$OUT/compare_q4b_bf16.md" 2>&1
"$W" "$B/engine_bench.py" compare "$OUT/q35_4b_bf16_tf.json" "$OUT/q35_4b_bf16_vllm.json" > "$OUT/compare_q35_4b.md" 2>&1
