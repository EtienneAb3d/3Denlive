# Porting Jev3De to another runtime, and troubleshooting

`scripts/jev3de.py` is the reference: PyTorch + transformers, as 3Denlive runs it. When the target project uses
something else, keep the specification of `SKILL.md` and check the port against the reference with the same model.

## Contents

1. What must stay identical
2. Checking a port against the reference
3. vLLM, SGLang and other serving engines
4. llama.cpp (GGUF models)
5. An API without log-probabilities
6. Packing in your own attention code
7. Troubleshooting

## 1. What must stay identical

- The text of the user message, to the character (`userText()`), and the chat template applied with reasoning off.
- The end of the prompt as the tokenizer reads it: `cueFor()` and `candToken()` work on token ids, not on strings.
  The first token of each answer is the token after the common part of `"Answer: " + answer` and `"Answer: "`.
- The readout: log-softmax over the WHOLE vocabulary, the answers' values / T, a softmax over the answers.
  (Renormalizing over the answers gives the same result as a softmax of their raw logits / T: log-softmax only shifts
  every logit by the same constant.)
- The caller protocol and its thresholds, or thresholds measured again.

## 2. Checking a port against the reference

1. Dump the prompts of the reference. `assistant_chat.py` with `TDE_DUMP_DECIDE=<file>` writes one JSON line per
   decision: `{text, cands, keys}`, i.e. the prompt text, the token ids read and their keys. `jev3de.py` builds the
   same with `decidePrompt()`.
2. Dump the same from the port on the same decisions, and compare: text identical, `cands` identical.
3. Compare the probabilities on the same model and precision: identical on the same device for a faithful port of the
   PyTorch path. Another runtime or kernel rounds differently: compare the distributions (largest difference,
   agreement of the best option) on a set of decisions of the project, and look at the near ties, where a rounding
   flips the answer.

`check_identity.py --original <assistant_chat.py>` does steps 1 to 3 for the reference engine.

## 3. vLLM, SGLang and other serving engines

- **The shared start**: their automatic prefix caching reads it once when the prompts are byte-identical up to it.
  Keep images first, and send the decisions of one state together.
- **A handle that names a cached prefix: vLLM ≥ 0.35 only, in-process.** Their caches are found by content (vLLM hashes
  blocks of tokens, SGLang matches token sequences in its radix tree): every request carries its whole prompt, images
  included, and the engine skips the computation of the part it finds. vLLM 0.35 also accepts the hashes of the blocks
  of a prompt computed by the frontend (`EngineCoreRequest.block_hashes`, taken when there is exactly one per full
  block, `frontend_block_hashes()`; else it hashes the prompt itself). `scripts/jev3de_vllm.py` uses them as an index:
  the start read once by a request of its own and recorded under a uuid with its tokens, multimodal features and block
  hashes; each decision then = (uuid, its own tokens), its request cloned from the record and its prefix hashes copied
  from it (SKILL.md, "Three ways"). It needs the EngineCore in the same process (`VLLM_ENABLE_V1_MULTIPROCESSING=0`:
  its hasher and its `prefix_hash_config`); without them, or with lookahead tokens (speculative decoding), the requests
  carry no hashes and the engine matches the content. SGLang's `session_id` (session radix cache) only protects
  references from eviction: "each request must still contain the intended prompt". Its streaming sessions
  (`open_session`) continue a conversation without resending it, but only append: no branches, so not N questions
  after one start (NVIDIA Dynamo's documentation of SGLang; not found in SGLang's own documentation). llm2jev's
  `LLM2JEV_<uuid>` is only a text marker to cut the rendered template around the question, never sent.
- **The readout** needs the log-probability of GIVEN token ids at the next position, not only the top-k. SGLang can
  return the log-probabilities of chosen token ids (llm2jev uses its `token_ids_logprob`). With a top-k only, an answer
  outside it has no exact value. 3Denlive's llama.cpp path then puts it 2 nats below the last token returned (below):
  say that it is an approximation.
- **Packing**: SGLang's multi-item scoring scores several items after one shared prefix in one sequence, with the same
  mask and positions as here, behind a delimiter between items. Without such a feature, each decision is one request
  after the cached prefix. In vLLM those requests are scheduled together (continuous batching): the decisions of a
  batch are read in the same passes, each its own sequence in the paged KV, the blocks of the start shared by the block
  tables. No mask: FlashAttention works, and hybrid models too: vLLM keeps the state of their recurrent layers at
  checkpoints (the tail of each prompt; a shared-prefix junction only with `enable_mamba_shared_prefix_checkpoint`;
  periodic ones with `prefix_cache_retention_interval`), so the shared start is read by a request of its own that ends
  at the cut. Measured on Qwen3.5-4B (vLLM 0.35, RTX 3060): only 169 of 779 decisions found that state (block grain,
  576 tokens), no faster than transformers; `prefix_match_unit` 16 found none and stopped the engine ("Chained block
  copies"), 16 + the junction checkpoint 36 of 779. It is not set by default (vLLM refuses it for a model of one group
  of KV caches anyway).
- **vLLM, in practice** (`jev3de_vllm.py`): its own Python environment (vLLM 0.35 pins torch 2.14 and transformers
  < 5.26: `uv venv`, `uv pip install vllm==0.35.0 llm2jev==0.6.1`); on a CPU, the CPU wheel of its GitHub release
  (`vllm-0.35.0+cpu-cp38-abi3-manylinux_2_39_x86_64.whl`) with `TRITON_DEFAULT_BACKEND=cpu` when an NVIDIA driver is
  installed (else triton picks CUDA and fails), `float32` (bf16 is emulated by most CPUs) and `enforce_eager` (no
  compilation: loaded in 13 to 20 s for a 2B instead of more than 20 min in bf16 with compilation). The images of a
  Qwen model are resized beforehand as the PIL processor of transformers resizes them (`qwenSize()`): the
  torchvision processor of vLLM resizes differently (up to 2 / 255). A hybrid model on a CPU: its Gated DeltaNet needs
  bf16 and compiled / computed on one core (Qwen3.5-0.8B: no request ended after 27 min), and vLLM 0.35 caches no
  state of it there (hash block = the block of the state, 640 tokens): measure the hybrids on a GPU.
- **vLLM on a card of 12 GB**: `max_num_seqs` 32 (the default 256 reserves the state of 256 sequences of a hybrid
  model), `mm_processor_kwargs={"max_pixels": IMAGE_SIDE²}` (vLLM reserves the activations of the largest image it
  accepts, 16 M pixels for Qwen3-VL; the images are reduced to that size anyway: the same logits), `max_model_len` 4096
  for a 4B in bf16, `gpu_memory_utilization` 0.92. No bitsandbytes in vLLM 0.35: a 4-bit model there is an AWQ / GPTQ /
  compressed-tensors checkpoint, another quantization than the nf4 measured with transformers (`Jev3DeVLLM` reads its
  `quantization_config`, whatever `quant` says). Measured (Qwen3-VL-4B, 447 decisions): AWQ W4A16 against the nf4 of
  bitsandbytes 401 / 447 the same answer, each as far from bf16 as the other (416 / 420); vLLM against transformers on
  the same AWQ checkpoint 443 / 447, 33 % faster. transformers decompresses such a checkpoint to bf16 (the memory of the
  full model: the 8B does not fit on 12 GB).
- **Measured** (Qwen3-VL-4B bf16, 447 logged decisions of 3Denlive, `engine_bench.py`): every decision found its prefix
  by its uuid, 95 s against 150 s for transformers packed; 445 / 447 the same answer (the 2 others near ties), mean
  probability difference 0.009 (other kernels in bf16).
- Disable sampling (one token, temperature 0); the readout is on the logits, never on a drawn token.

## 4. llama.cpp (GGUF models)

How `assistant_chat.py` serves a GGUF model (`llamaMain()`):

- `llama-server` with `-c 32768 -ngl 999 -fa on --jinja`, and `--mmproj <file>` for a vision model.
- The prompt is rendered by `/apply-template` (messages with `image_url` parts, `enable_thinking` false), the cue of
  `cueFor()` appended, then sent as token ids to `/completion` with `n_predict` 1, temperature 0, and
  `n_probs` 200 (`LLAMA_NPROBS`).
- `n_probs` gives the probabilities of the most probable tokens before sampling (a softmax of the whole vocabulary).
  The answers are read there. An answer outside the 200 gets the lowest log-probability returned minus 2, then
  everything is divided by T and renormalized over the answers.
- Images: the server is started with `LLAMA_MEDIA_MARKER=<__media__>`, because `/apply-template` writes a random marker
  per request and `/completion` looks for the global one. The random marker is replaced, and the prompt is sent as
  `{"prompt_string", "multimodal_data": [base64 PNG]}`.
- A batch: the shared start (cut after a newline followed by a non-space character, every image marker inside it) is
  read first by a request of that start alone (`warm()`). For a hybrid model, the checkpoint the server keeps then holds
  exactly that start. Then each decision is a request reading only its own end. There is no packing in llama.cpp.
- `TDE_LLAMA_TIMEOUT` 300 s per read of the socket, then the end of the server's log is reported.

## 5. An API without log-probabilities

Some chat APIs (e.g. Mistral's for its Small 4 model, 2.0.165) return no log-probabilities. 3Denlive then reads a
decision by drawing (`apiMain()`):

- The same prompt, with the cue `Answer:` given as the start of the answer (the API's "prefix" or "prefill").
- `samples` × `decide_calls` draws at the temperature of `DECIDE_T` (Mistral: at most 10 samples per call).
- Probabilities = the share of each allowed answer among the draws. With 2 × 10 draws the steps are 0.05, about ±0.10
  at 0.75.
- Such a model is not comparable with models read from their logits: its probabilities fall on either side of the
  thresholds by chance. 3Denlive ranks it in a table apart. Use it as a reference of the decisions, not as the engine,
  unless the thresholds are set on its drawn values.

## 6. Packing in your own attention code

For a runtime other than transformers (a custom PyTorch model, ONNX, C++):

- Mask: rows = the new tokens of the pass, columns = the cached tokens + the new tokens. A row may attend a column if
  the column belongs to the shared start, or to its own decision at or before it. Expand it to
  `[batch, heads, rows, columns]` (batch and heads broadcast). transformers takes a boolean mask as given
  (True = may attend); an additive mask uses 0 and −inf.
- Positions: every decision starts at L (+ the M-RoPE offset of the images). Never let the runtime derive them from the
  cache length, which would put the second decision after the first.
- Cache: write the keys / values of the pass after the shared start, read the logits, then truncate back to L.
- Logits: compute the output layer only for the last token of each decision.
- With FlashAttention-style varlen kernels the packed decisions cannot see a shared prefix. A kernel with a custom
  mask (SDPA with a boolean mask, FlexAttention's `BlockMask`) or eager attention is needed. Or do not pack: one pass
  per decision from the cached start (`pack` off), or a paged-KV engine whose block tables share the start (vLLM).

## 7. Troubleshooting

| Symptom | Likely cause | Check / fix |
|---|---|---|
| A logit of an answer that counts moved by more than two bf16 steps of its value, packed against alone | A recurrent or sliding-window layer; positions not passed or numbered from the cache length; the mask not used by the attention kernel | `layer_types` of the config → hybrid path; pass `position_ids`; force SDPA / eager |
| Packed ≠ alone only for decisions with an image | The image is not inside the shared start, or its M-RoPE offset is missing from the positions of the ends | Image first in the content; `get_rope_index()` on the start, `delta` added |
| Every probability nearly flat | Reasoning mode on (the model starts with a "think" token); a double space before the answer (old cue); the wrong answer token (a letter without its space) | Render the prompt and look at its end; `candToken()` |
| An option never chosen whatever the question | Its identifier is not a single token after the cue and was dropped, or it is beyond 255 | `check_identity.py` "identifiers" |
| The same probabilities by position in both orders | The model answers a position (not a bug); bf16 logits round both gaps alike | The protocol averages to 0.5 / 0.5: treat it as "unknown" |
| "Image features and image tokens do not match" | A cached prefix kept the tokens of another image | Reuse the image part of the cache only with the same md5 |
| Out of memory on a long shared start | Gradients kept, or logits of every position computed | `torch.no_grad()`; `logits_to_keep` |
| "indices should be either on cpu or on the same device" | `logits_to_keep` as a tensor on a model spread over several GPUs | Pass it as a list |
| Answers right at full precision, wrong in 4 bits | Quantization moved near ties | Measure and tune with the quantized model |
| The CPU run takes minutes | bf16 emulated on the CPU | Expected for checks; serve on a GPU; `--dtype float32` to compare engines |
| vLLM: decisions find fewer cached tokens than the cut of their prefix | The start evicted (memory pressure), or the frontend hashes ignored ("Ignoring frontend-computed prompt block hashes" in the log: one hash per full block expected) | More KV memory; `UuidPrefixVLLM.last["cached"]` against `["cuts"]` |
| vLLM: probabilities with an image slightly off those of transformers (about 0.03 logit) | Its torchvision processor resized the image (up to 2 / 255) | Resize Qwen images beforehand as the PIL processor does (`qwenSize()`) |
| vLLM on a CPU: "Torch not compiled with CUDA enabled" from triton | An NVIDIA driver makes triton pick its CUDA backend | `TRITON_DEFAULT_BACKEND=cpu` |
| vLLM: "No available memory for the cache blocks" / "KV cache needed ... available" | The memory profiling reserved the largest image and 256 sequences | `max_num_seqs` 32, `mm_processor_kwargs` `max_pixels`, a smaller `max_model_len` |
| vLLM: "Unknown quantization method: bitsandbytes" | vLLM 0.35 dropped bitsandbytes | A checkpoint quantized in a format vLLM reads (e.g. the compressed-tensors W4A16 AWQ of `cyankiwi/Qwen3-VL-4B-Instruct-AWQ-4bit`), or bf16 |
| vLLM: "AssertionError: Chained block copies" on a hybrid model | `prefix_match_unit` finer than the block of its state | Leave `prefix_match_unit` unset |
