#!/usr/bin/env bash
# The evaluation of the ways of reading the decisions (2.0.171) for the models in 4 bits, on ONE graphics card (the one
# CUDA_VISIBLE_DEVICES gives: a job of commands of the queue of the real benches, run_real_bench.sh - cmd):
# vLLM 0.35 has no bitsandbytes, so a model in 4 bits there is a checkpoint quantized beforehand: compressed-tensors
# W4A16 (AWQ, groups of 32, the vision encoder and lm_head in bf16, as the nf4 of the application), downloaded pinned
# into ~/3Denlive/Models/<name>-AWQ (SOURCE.txt). For each model, engine_bench.py on the logged decisions:
#   <m>_nf4     transformers + bitsandbytes nf4 of the original (the application: the reference)
#   <m>_awq_tf  transformers reading the AWQ checkpoint (environment of vLLM: compressed-tensors), packed
#   <m>_awq_vllm vLLM reading the same AWQ checkpoint, the prefix indexed by a uuid
# (_awq_tf -> _awq_vllm = the engine alone; _nf4 -> _awq_tf = the quantization alone), then the tables of comparison.
#     tools/assistant_bench/run_engine_quant.sh A|B [groups]
#   A: Qwen3-VL-4B (+ check_identity.py of vLLM against assistant_chat.py on the AWQ checkpoint), 2B, 8B
#   B: Qwen3.5-4B bf16 by vLLM and its check again (made with prefix_match_unit 16, no longer the default), Qwen3.5-4B
#      (hybrid) and Gemma 4 E4B (sliding window) in 4 bits (Gemma: google/gemma-4-E4B-it-qat-w4a16-ct)
# Results in log/engines/ (gitignored, as log/).
set -u
ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
B="$ROOT/tools/assistant_bench"
OUT="$ROOT/log/engines"
mkdir -p "$OUT"
W="$HOME/3Denlive/Models/Python/wan-env/bin/python"
V="$HOME/3Denlive/Models/Python/vllm-env/bin/python"
M="$HOME/3Denlive/Models"
CHAIN="${1:?A or B}"
G="${2:-120}"
FLA="$B/real/world/pylib"
EB="$B/engine_bench.py"
VL="--max-model-len 4096 --gpu-mem-util 0.92"
export PYTHONUNBUFFERED=1 USE_HUB_KERNELS=0 CUDA_DEVICE_ORDER=PCI_BUS_ID PYTORCH_CUDA_ALLOC_CONF=expandable_segments:True
step() {  # name command...
	local n="$1"; shift
	echo "$(date +%T) START $n (cards ${CUDA_VISIBLE_DEVICES:-all})"
	"$@" > "$OUT/$n.log" 2>&1
	local rc=$?
	echo "$(date +%T) END $n exit $rc"
	return $rc
}
# One model in 4 bits: tag, folder of the original, folder of the AWQ checkpoint, environment for its transformers runs
quantModel() {
	local t="$1" orig="$2" awq="$3" pre="${4:-}"
	step "${t}_awq_vllm" "$V" "$EB" run --engine vllm --model-dir "$M/$awq" --groups "$G" $VL --label "$t AWQ vLLM uuid" --out "$OUT/${t}_awq_vllm.json"
	# transformers decompresses the W4A16 weights to bf16 (measured on the CPU): the same values as vLLM's kernels, in
	# the memory of the full model (the 8B and Gemma 4 E4B may not fit on a card of 12 GB: said by their logs)
	if ! step "${t}_awq_tf" $pre "$V" "$EB" run --engine transformers --model-dir "$M/$awq" --groups "$G" --label "$t AWQ transformers" --out "$OUT/${t}_awq_tf.json" && [ -n "$pre" ]; then
		# The kernels of flash-linear-attention (built for the environment of the application) refused here: the
		# reference code of transformers
		step "${t}_awq_tf" "$V" "$EB" run --engine transformers --model-dir "$M/$awq" --groups "$G" --label "$t AWQ transformers (no FLA)" --out "$OUT/${t}_awq_tf.json"
	fi
	if [ ! -f "$OUT/${t}_nf4.json" ]; then
		step "${t}_nf4" $pre "$W" "$EB" run --engine transformers --model-dir "$M/$orig" --quant 4 --groups "$G" --label "$t nf4 transformers" --out "$OUT/${t}_nf4.json"
	fi
}
compare() {  # name reference others...
	local n="$1"; shift
	"$W" "$EB" compare "$@" > "$OUT/compare_$n.md" 2>&1
}
if [ "$CHAIN" = A ]; then
	# The nf4 of the 4B was measured with the final code (q4b_4bit_pack.json, packed: the application)
	[ -f "$OUT/q4b_nf4.json" ] || cp "$OUT/q4b_4bit_pack.json" "$OUT/q4b_nf4.json"
	quantModel q4b Qwen3-VL-4B-Instruct Qwen3-VL-4B-Instruct-AWQ
	step check_q4b_awq_vllm "$V" "$B/Jev3De/scripts/check_identity.py" --model-dir "$M/Qwen3-VL-4B-Instruct-AWQ" --device auto --engine vllm $VL --out "$OUT/check_q4b_awq_vllm.json"
	quantModel q2b Qwen3-VL-2B-Instruct Qwen3-VL-2B-Instruct-AWQ
	quantModel q8b Qwen3-VL-8B-Instruct Qwen3-VL-8B-Instruct-AWQ
	compare q4b_4bit "$OUT/q4b_nf4.json" "$OUT/q4b_4bit_nopack.json" "$OUT/q4b_awq_tf.json" "$OUT/q4b_awq_vllm.json" "$OUT/q4b_bf16_pack.json"
	compare q4b_awq "$OUT/q4b_awq_tf.json" "$OUT/q4b_awq_vllm.json"
	compare q4b_bf16 "$OUT/q4b_bf16_pack.json" "$OUT/q4b_bf16_nopack.json" "$OUT/q4b_bf16_vllm.json" "$OUT/q4b_nf4.json" "$OUT/q4b_awq_vllm.json"
	compare q2b "$OUT/q2b_nf4.json" "$OUT/q2b_awq_tf.json" "$OUT/q2b_awq_vllm.json"
	compare q8b "$OUT/q8b_nf4.json" "$OUT/q8b_awq_tf.json" "$OUT/q8b_awq_vllm.json"
else
	step q35_4b_bf16_vllm "$V" "$EB" run --engine vllm --model-dir "$M/Qwen3.5-4B" --groups "$G" $VL --label "q35 bf16 vLLM uuid" --out "$OUT/q35_4b_bf16_vllm.json"
	step check_q35_4b_vllm "$V" "$B/Jev3De/scripts/check_identity.py" --model-dir "$M/Qwen3.5-4B" --device auto --engine vllm --no-original $VL --out "$OUT/check_q35_4b_vllm.json"
	quantModel q35 Qwen3.5-4B Qwen3.5-4B-AWQ "env PYTHONPATH=$FLA"
	quantModel g4e4b gemma-4-E4B-it gemma-4-E4B-it-qat-w4a16
	compare q35_4b "$OUT/q35_4b_bf16_tf.json" "$OUT/q35_4b_bf16_vllm.json" "$OUT/q35_nf4.json" "$OUT/q35_awq_tf.json" "$OUT/q35_awq_vllm.json"
	compare q35_awq "$OUT/q35_awq_tf.json" "$OUT/q35_awq_vllm.json"
	compare g4e4b "$OUT/g4e4b_nf4.json" "$OUT/g4e4b_awq_tf.json" "$OUT/g4e4b_awq_vllm.json"
fi
echo "$(date +%T) CHAIN $CHAIN DONE"
