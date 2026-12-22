#!/usr/bin/env bash
# The 2B with its LoRA adapter of the decisions (res/ai/assistant_lora_2b), as the application runs it (transformers,
# the 2B in NF4 + the adapter, mode decide), against the same adapter merged into the 2B and served by llama.cpp
# (lora/merge_gguf.py: the adapter added to the NF4 round trip of the 2B, converted to GGUF Q8_0 / F16, its vision
# projector F16), on the decisions logged by the real benches (engine_bench.py: 447 decisions, 120 groups of one state
# and one screenshot), and the 2B without adapter (llama.cpp Q8_0 / Q4_K_M) to see what the adapter changes there.
# And the adapter kept apart: lora/lora_to_gguf.py writes its layers of the language model as a GGUF LoRA adapter of
# llama.cpp (35 MB, llama-server --lora) on the official GGUF of Qwen (Q8_0 or Q4_K_M), its vision layers left out (the
# official projector) or given by the projector merged by merge_gguf.py: what a delivery without a whole merged 2B
# would give. Each run compared with the application (q2b_lora_tf) and with the 4B bf16 (the main teacher).
#     tools/assistant_bench/run_engine_lora.sh [groups [run names...]]     (one card: CUDA_VISIBLE_DEVICES of the caller,
#     the queue; the run names: only those runs; a run whose results exist is not run again)
# Results in log/engines/ (gitignored, as log/), q2b_lora_*.json, q2b_llama_*.json and compare_lora_*.md.
set -u
ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
B="$ROOT/tools/assistant_bench"
OUT="$ROOT/log/engines"
mkdir -p "$OUT"
W="$HOME/3Denlive/Models/Python/wan-env/bin/python"
M="$HOME/3Denlive/Models"
G="${1:-120}"
ONLY=" ${*:2} "
EB="$B/engine_bench.py"
SRV="$(ls -d "$M"/llama.cpp/b13418-linux-cuda-13.5-x64 2>/dev/null)/llama-server"
LORA="$ROOT/src/com/cubaix/TDenlive/res/ai/assistant_lora_2b"
LG="$M/Qwen3-VL-2B-Instruct-LoRA-GGUF/foldnone"
PG="$M/Qwen3-VL-2B-Instruct-GGUF"
AD="$M/Qwen3-VL-2B-Instruct-LoRA-GGUF/adapter/assistant-lora-2b-F16.gguf"
export PYTHONUNBUFFERED=1 USE_HUB_KERNELS=0 CUDA_DEVICE_ORDER=PCI_BUS_ID PYTORCH_CUDA_ALLOC_CONF=expandable_segments:True
step() {  # name command...
	local n="$1"; shift
	if [ "$ONLY" != "  " ] && [[ "$ONLY" != *" $n "* ]]; then return 0; fi
	if [ -f "$OUT/$n.json" ]; then echo "$(date +%T) $n: done before"; return 0; fi
	echo "$(date +%T) START $n (card ${CUDA_VISIBLE_DEVICES:-?})"
	"$@" > "$OUT/$n.log" 2>&1
	local rc=$?
	echo "$(date +%T) END $n exit $rc"
	return $rc
}
llama() {  # name folder gguf mmproj label [more arguments of llama-server]
	step "$1" "$W" "$EB" run --engine app --model-dir "$2" \
		--app-args "--llama-server $SRV --gguf $3 --mmproj $4 --context 16384" \
		--env "TDE_LLAMA_LOG=$OUT/$1_server.log" --env "TDE_LLAMA_ARGS=${6:-}" --label "$5" --groups "$G" --out "$OUT/$1.json"
}
step q2b_lora_tf "$W" "$EB" run --engine app --model-dir "$M/Qwen3-VL-2B-Instruct" \
	--app-args "--quant 4 --lora $LORA --lora-mode decide" --label "transformers NF4 + LoRA (the application)" \
	--groups "$G" --out "$OUT/q2b_lora_tf.json"
llama q2b_lora_llama_Q8_0 "$LG" Qwen3VL-2B-Instruct-LoRA-Q8_0.gguf mmproj-Qwen3VL-2B-Instruct-LoRA-F16.gguf "llama.cpp LoRA merged Q8_0"
llama q2b_lora_llama_F16 "$LG" Qwen3VL-2B-Instruct-LoRA-F16.gguf mmproj-Qwen3VL-2B-Instruct-LoRA-F16.gguf "llama.cpp LoRA merged F16"
llama q2b_llama_Q8_0 "$PG" Qwen3VL-2B-Instruct-Q8_0.gguf mmproj-Qwen3VL-2B-Instruct-F16.gguf "llama.cpp Q8_0 (no LoRA)"
llama q2b_llama_Q4_K_M "$PG" Qwen3VL-2B-Instruct-Q4_K_M.gguf mmproj-Qwen3VL-2B-Instruct-F16.gguf "llama.cpp Q4_K_M (no LoRA)"
[ -f "$AD" ] || "$W" -I "$B/lora/lora_to_gguf.py" "$LORA" "$AD"
llama q2b_lora_adapter_Q8_0 "$PG" Qwen3VL-2B-Instruct-Q8_0.gguf mmproj-Qwen3VL-2B-Instruct-F16.gguf "llama.cpp Q8_0 + LoRA adapter (text), official projector" "--lora $AD"
llama q2b_lora_adapter_mm_Q8_0 "$PG" Qwen3VL-2B-Instruct-Q8_0.gguf "$LG/mmproj-Qwen3VL-2B-Instruct-LoRA-F16.gguf" "llama.cpp Q8_0 + LoRA adapter (text), merged projector" "--lora $AD"
llama q2b_lora_adapter_Q4_K_M "$PG" Qwen3VL-2B-Instruct-Q4_K_M.gguf mmproj-Qwen3VL-2B-Instruct-F16.gguf "llama.cpp Q4_K_M + LoRA adapter (text), official projector" "--lora $AD"
RUNS="q2b_lora_llama_Q8_0 q2b_lora_llama_F16 q2b_lora_adapter_Q8_0 q2b_lora_adapter_mm_Q8_0 q2b_lora_adapter_Q4_K_M q2b_llama_Q8_0 q2b_llama_Q4_K_M q2b_nf4"
compare() {  # name reference
	local aFiles=("$OUT/$2.json")
	for f in q2b_lora_tf $RUNS; do
		[ "$f" != "$2" ] && [ -f "$OUT/$f.json" ] && aFiles+=("$OUT/$f.json")
	done
	[ ${#aFiles[@]} -ge 2 ] && "$W" "$EB" compare "${aFiles[@]}" > "$OUT/compare_lora_$1.md" 2>&1
}
compare q2b q2b_lora_tf
compare q2b_vs_4b q4b_bf16_pack
echo "$(date +%T) DONE"
