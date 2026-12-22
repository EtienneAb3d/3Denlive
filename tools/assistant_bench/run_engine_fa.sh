#!/usr/bin/env bash
# FlashAttention 2 in transformers (the engine of the application) against SDPA, on the decisions logged by the real
# benches (engine_bench.py: 447 decisions, 120 groups of one state and one screenshot). FlashAttention takes no 4D
# mask: the decisions are read one after the other from the shared start kept in the cache (pack off); the reference is
# the application as it was, SDPA with the 4D mask (pack on). The kernel: no flash_attn package (no wheel for torch
# 2.15 + CUDA 13.2), transformers takes kernels-community/flash-attn2 of the Hugging Face hub through the library
# `kernels` (prebuilt, BSD-3-Clause, archs 8.0 / 9.0 / 10.0 / 12.0: the code of 8.0 runs on an RTX 3060, 8.6).
#     tools/assistant_bench/run_engine_fa.sh 0|1 [groups]     (the chain of one card, CUDA_VISIBLE_DEVICES set by it)
#   0: Qwen3-VL-4B nf4, Qwen3-VL-4B bf16, Gemma 4 E4B nf4 (head dimension 512 for its full attention: FlashAttention 2
#      stops at 256)
#   1: Qwen3-VL-2B nf4, Qwen3-VL-8B nf4, Qwen3.5-4B nf4 and bf16 (hybrid: FlashAttention for its 8 layers of full
#      attention and its vision encoder, the kernels of flash-linear-attention for the others)
# Results in log/engines/ (gitignored, as log/), *_fa.json and compare_fa_*.md.
set -u
ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
B="$ROOT/tools/assistant_bench"
OUT="$ROOT/log/engines"
mkdir -p "$OUT"
W="$HOME/3Denlive/Models/Python/wan-env/bin/python"
M="$HOME/3Denlive/Models"
CHAIN="${1:?0 or 1}"
G="${2:-120}"
FLA="$B/real/world/pylib"
EB="$B/engine_bench.py"
FA="--attn flash_attention_2"
export CUDA_VISIBLE_DEVICES="$CHAIN" PYTHONUNBUFFERED=1 USE_HUB_KERNELS=0 CUDA_DEVICE_ORDER=PCI_BUS_ID PYTORCH_CUDA_ALLOC_CONF=expandable_segments:True
step() {  # name command...
	local n="$1"; shift
	echo "$(date +%T) START $n (card $CUDA_VISIBLE_DEVICES)"
	"$@" > "$OUT/$n.log" 2>&1
	local rc=$?
	echo "$(date +%T) END $n exit $rc"
	return $rc
}
compare() {  # name reference others...
	local n="$1"; shift
	local aFiles=()
	for f in "$@"; do [ -f "$f" ] && aFiles+=("$f"); done
	[ ${#aFiles[@]} -ge 2 ] && "$W" "$EB" compare "${aFiles[@]}" > "$OUT/compare_fa_$n.md" 2>&1
}
if [ "$CHAIN" = 0 ]; then
	step q4b_4bit_fa "$W" "$EB" run --engine transformers --model-dir "$M/Qwen3-VL-4B-Instruct" --quant 4 $FA --groups "$G" --out "$OUT/q4b_4bit_fa.json"
	compare q4b_4bit "$OUT/q4b_4bit_pack.json" "$OUT/q4b_4bit_nopack.json" "$OUT/q4b_4bit_fa.json"
	step q4b_bf16_fa "$W" "$EB" run --engine transformers --model-dir "$M/Qwen3-VL-4B-Instruct" $FA --groups "$G" --out "$OUT/q4b_bf16_fa.json"
	compare q4b_bf16 "$OUT/q4b_bf16_pack.json" "$OUT/q4b_bf16_nopack.json" "$OUT/q4b_bf16_fa.json" "$OUT/q4b_bf16_vllm.json"
	step g4e4b_nf4_fa "$W" "$EB" run --engine transformers --model-dir "$M/gemma-4-E4B-it" --quant 4 $FA --groups "$G" --out "$OUT/g4e4b_nf4_fa.json"
	compare g4e4b "$OUT/g4e4b_nf4.json" "$OUT/g4e4b_nf4_fa.json"
else
	step q2b_nf4_fa "$W" "$EB" run --engine transformers --model-dir "$M/Qwen3-VL-2B-Instruct" --quant 4 $FA --groups "$G" --out "$OUT/q2b_nf4_fa.json"
	compare q2b "$OUT/q2b_nf4.json" "$OUT/q2b_nf4_fa.json"
	step q8b_nf4_fa "$W" "$EB" run --engine transformers --model-dir "$M/Qwen3-VL-8B-Instruct" --quant 4 $FA --groups "$G" --out "$OUT/q8b_nf4_fa.json"
	compare q8b "$OUT/q8b_nf4.json" "$OUT/q8b_nf4_fa.json"
	step q35_nf4_fa env PYTHONPATH="$FLA" "$W" "$EB" run --engine transformers --model-dir "$M/Qwen3.5-4B" --quant 4 $FA --groups "$G" --out "$OUT/q35_nf4_fa.json"
	step q35_bf16_fa env PYTHONPATH="$FLA" "$W" "$EB" run --engine transformers --model-dir "$M/Qwen3.5-4B" $FA --groups "$G" --out "$OUT/q35_bf16_fa.json"
	compare q35 "$OUT/q35_4b_bf16_tf.json" "$OUT/q35_bf16_fa.json" "$OUT/q35_nf4.json" "$OUT/q35_nf4_fa.json"
fi
echo "$(date +%T) DONE chain $CHAIN"
