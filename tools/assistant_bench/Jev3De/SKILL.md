---
name: jev3de
description: "Reproduce exactly, in another project, the Jev-like closed decisions of 3Denlive's AI assistant: a chat model (any transformers model, text or vision) chooses among options, answers yes / no or rates on a scale by READING the probability of each answer after the cue \"Answer:\" (one forward pass, no generation); many decisions on one state or screenshot read with their shared start computed once (in transformers, the ends packed in one pass with a 4D mask and explicit positions, or one pass each without a mask; in vLLM, the shared start indexed by a uuid and given back to each decision, FlashAttention and hybrid models included); and the caller protocol that corrects small-model biases (both orders, a question and its contrary, near ties, expected level). Use it whenever an LLM / VLM must classify, route, choose, judge or score with probabilities instead of free text, when many such decisions over one prompt must be fast, or when someone mentions Jev, Jevify, llm2jev, logprob classification, multi-item scoring or Jev3De, even without naming the technique."
---

# Jev3De: closed decisions read from the logits, packed, and asked without bias

This skill carries the decision engine of 3Denlive's AI assistant (version 2.0.168) so that another project gets the
same prompts and the same probabilities. It works with any model of transformers that meets the constraints below;
nothing in it depends on one model. The reference code is a copy of the original functions, with the same names and
operations in the same order, so that it can be compared line by line with
`src/com/cubaix/TDenlive/res/ai/assistant_chat.py` (decisions) and `GUI/AssistantPlanner.java` (the caller).

| File | What it holds |
|---|---|
| `scripts/jev3de.py` | The engine on transformers: prompt, cue, readout, one decision alone, several decisions packed with a 4D mask (`pack`, the default) or one pass each from the shared start (`pack` off), prefix cache, fallback for hybrid models. In-process class `Jev3De`, or a process speaking the line protocol of `assistant_chat.py` |
| `scripts/jev3de_vllm.py` | The same decisions on vLLM: `UuidPrefixVLLM`, a subclass of llm2jev's vLLM backend whose uuid is the index of a prefix read once, and `Jev3DeVLLM` (the prompts and readout of `Jev3De`). FlashAttention, continuous batching, hybrid models |
| `scripts/caller.py` | The caller protocol: both orders, the contrary question, near ties, expected level. The thresholds of 3Denlive |
| `scripts/check_identity.py` | The checks to run on the target model and engine (`--engine transformers|vllm`, `--pack on|off`): format, identifiers, batch = alone, prefix cache or uuid index, and identical to 3Denlive when its `assistant_chat.py` is reachable |
| `assets/screen.png` | A screenshot of 3Denlive, the image of the checks |
| `references/rationale.md` | Why each choice, with what was measured in 3Denlive; related work |
| `references/porting.md` | Porting to another runtime (vLLM / SGLang, llama.cpp, an API without logprobs, another language) |

Read `references/rationale.md` before changing any detail: each one was kept because a measure said so, and a change
that looks harmless (a space in the cue, the order of the options, one question instead of two) moves the answers.

## When the technique fits

- A program must decide something from a state (text, a screenshot): which of N options, yes or no, how much.
- The answer must be a probability distribution, so that the program can compare it with thresholds, average two
  readings, or detect that the model does not know.
- Many decisions are asked about the same state: their shared start is read once.

It does not fit an answer that must be written (a name, a number not in a list, code): that is a generation.

## Constraints on the model

Check them before choosing a model; `check_identity.py` measures most of them.

1. **A causal language model with a chat template**, run where the logits of the last prompt position can be read
   over the whole vocabulary, or at least exactly for the token ids of the answers. An instruct model works zero-shot.
   A top-k of the most probable tokens is only an approximation: an answer outside it has no exact value.
2. **Reasoning off.** A template with a thinking mode must accept `enable_thinking=False` (or
   `reasoning_effort="disabled"`, or open its answer channel), so that the token read right after the cue is the
   answer.
3. **The tokenizer.** The identifiers `A`..`Z`, then `AA`, `AB`... must each be ONE token after the cue: checked at the
   loading, and only those are used (at most 255 options). The answers `yes` / `no` and the digits of a score are read
   by their first token after the cue.
4. **Packing several decisions in one pass (the 4D mask, an option) needs every layer to be full attention**, accepting:
   - a 4D boolean mask given by the caller, `[batch, heads, rows, columns]`;
   - explicit `position_ids`;
   - a KV cache that can be cropped back to a shorter prefix and extended (`DynamicCache`, or the model's own subclass
     of it).

   A recurrent layer (linear attention such as Gated DeltaNet, Mamba / SSM) carries a summary of every earlier token,
   which no mask can stop, and a sliding-window layer would get its window replaced by the mask. For those **hybrid**
   models the engine reads the shared start once, then each decision from a copy of that state (`copy.deepcopy`), with
   no prefix cache between requests. A model whose cache cannot go on with several tokens (probed at the loading:
   next-token difference of 0.1 or more between a text read whole and read in two parts) reads each prompt whole.
   The vLLM engine reads each decision as a sequence of its own, so a hybrid model is read right there too, but its
   prefix cache keeps the state of the recurrent layers only at checkpoints, and measured on Qwen3.5-4B (vLLM 0.35)
   the decisions rarely found the state of their shared start: 169 of 779 with the block grain (576 tokens), no faster
   than transformers (see "Validated"). On the CPU, vLLM 0.35 caches no state of a hybrid model at all.
5. **Positions.** Multimodal rotary positions (M-RoPE, three rows: time, height, width) take `position_ids` of shape
   `(3, 1, n)`, and the image shifts the positions of the text after it by its offset (`get_rope_index()`); other
   models take `(1, n)`. Each packed decision starts at the position right after the shared start (plus that offset).
6. **Images in the shared start.** An image goes first in the user message, so that it sits inside the start the
   decisions share. Decisions with other images are another group; a group whose image would fall after the shared
   start is read one decision at a time.
7. **Attention kernels.** An arbitrary mask rules out the kernels that only know causal or packed-by-length masks
   (FlashAttention 2 / 3 varlen): transformers then uses SDPA with the mask, or eager attention. This is correct but
   slower per token. With FlashAttention, read the decisions without the mask: `pack` off in transformers (set by
   itself when `attn` names a flash kernel), or the vLLM engine (paged attention, one sequence per decision, the blocks
   of the shared start shared by the block tables).
8. **Quantization** (bitsandbytes 4 / 8 bits) works. Keep the output layer and every module next to the language model
   (vision encoder, adapters) in bf16, as 3Denlive does. The probabilities move: see the thresholds below.

## The technique, exactly

### A decision

```python
{"type": "choice", "state": "<text>", "question": "<text>",
 "options": {"<key>": "<description or None>", ...},   # choice: in the order shown
 "image": "<path or None>"}
{"type": "noul",  "state": ..., "question": ...}                       # yes / no: no options
{"type": "score", "state": ..., "question": ..., "options": ["<level 0>", "<level 1>", ...]}  # ordered, lowest first
```

It returns `{key: probability}`: the keys of a choice, `"1"` / `"0"` for yes / no, `"0"`..`"n-1"` for a score.

### The prompt: ONE user message, no system message

```
State:
<state>

Question: <question>
Options:
A. <key> — <description>
B. <key>
Allowed answers: A, B
```

- `noul`: `Question: ...` then `Allowed answers: yes, no`.
- `score`: `Levels (ordered from lowest to highest):`, then `0. <level>`, `1. <level>`..., then `Allowed answers: 0, 1, 2`.
- A description is joined with `" — "` (em dash, spaces) only when it is not empty and differs from its key.
- The image, if any, goes before the text in the content of the message. Qwen-family image tokens are expanded to the
  token count of the image (longest side 1280 px; with several images each is smaller). Other vision models get their
  placeholders expanded by their own processor.
- The chat template is applied with `add_generation_prompt=True` and reasoning off. If the rendered prompt ends with
  `":"` (a role such as `Assistant:`), a space is added.

### The cue and the readout

- The cue is `"Answer: "`, but the prompt ends with **the part of it that every allowed answer shares as the tokenizer
  reads it** (`cueFor()`). Tokenizers read `"Answer: A"` as `Answer`, `:`, ` A`, so the prompt ends with `Answer:` and
  the token read is ` A`. Writing the cue whole would end the prompt with a lone-space token followed by ` A`: two
  spaces, a sequence the model never saw (flat probabilities on small models). A digit that is a token of its own
  (`Answer`, `:`, ` `, `0`) keeps the space in the cue.
- The token of each answer = the first token after the common part of `"Answer: " + answer` and `"Answer: "`
  (`candToken()`).
- Probabilities: `log_softmax` of the logits of the last position, the answers' values divided by the temperature
  `T` (choice 1.0, score 1.0, yes / no 1.3), then a softmax over the answers alone. Ask the model for the logits of the
  last position only (`logits_to_keep`): the whole sequence costs gigabytes at 16k tokens.

### Several decisions in one pass

1. Group the decisions by their images (md5 of the files and their count).
2. The shared start of a group = the longest common prefix of their token ids, with at least one token of its own left
   to each decision (its last token gives its logits). An image must be inside it, else read one by one.
3. Read the shared start into the KV cache, or take it from the start kept by the previous request (below). With an
   image, the M-RoPE positions of the whole start come from `get_rope_index()`, and its offset `delta` is kept.
4. Pack the ends of the decisions into passes of at most 1024 new tokens (`PACK_TOKENS`). In a pass:
   - rows = the tokens of the pass, columns = the cache plus the tokens of the pass;
   - a token sees a column when the column is in the shared start, or belongs to its own decision at or before it.
     The mask is the usual causal one with the blocks between decisions closed;
   - positions: every decision is numbered from `L + delta`, as if it came right after the start alone;
   - `logits_to_keep` = the index of the last token of each decision (as a list: a tensor of indices fails on a model
     spread over several GPUs). The output layer then runs once for all of them;
   - after the pass, crop the cache back to the shared start.
5. Keep the shared start for the next request (cache, its ids, `delta`, the md5 of its images). Only one start is
   kept: that of the last group of the batch. A new request reuses it when at least 64 of its tokens match; the image
   part only with the same md5, otherwise the reuse stops before the image. A failed request drops it. Send the
   decisions of one state and screenshot together, as 3Denlive does; a batch mixing two states keeps only the second.
6. Hybrid models: step 4 becomes one forward per decision from a `deepcopy` of the cache after the start, and nothing is
   kept between requests.

All of it runs under `torch.no_grad()`: with gradients, a shared start of 2000 tokens kept the activations of every
layer (out of memory at 11 GB).

A decision asked alone (`decide()`) reads its whole prompt in one forward pass without cache. The packed path gives
the same logits within bf16 rounding, but not bit for bit: the attention adds up in another order, and a logit may move
by one bf16 step (0.125 between 16 and 32). Measured on the CPU with Qwen3-VL-2B (3Denlive's own script gives exactly
the same numbers), the gap between two answers moved by about one step (0.13 logit). That moves a yes at 0.68 by 0.021,
and a saturated answer by nothing. On a GPU with the 4B in 4 bits, the probabilities of 8 decisions were within
0.0011. So compare packed and alone in logits, not in probabilities. The readout depends only on the gaps between
the logits of the answers: all of them often move together by 0.25 to 0.375, which changes nothing. `check_identity.py`
measures how much those gaps changed between the answers that count (probability 0.01 or more), in bf16 steps of the
largest of their logits, and accepts 2 steps.

### Three ways to read the decisions of a batch

The prompts, the cue and the readout are the same in all three; only the way the shared start is shared changes.

| Way | How | Attention | Hybrid models | Option |
|---|---|---|---|---|
| Packed (3Denlive's default) | the shared start in the KV cache, the ends of the decisions in one row with a 4D mask and explicit positions | SDPA with the mask, or eager; not FlashAttention | one pass per decision from a copy of the state | `Jev3De(pack=True)`, `JEV3DE_PACK=on`; `TDE_DECIDE_PACK` in `assistant_chat.py` |
| One pass each, no mask | the shared start in the KV cache, each decision read alone after it, the cache cropped back | any, FlashAttention included (`attn="flash_attention_2"` turns the packing off by itself) | the same | `Jev3De(pack=False)`, `--pack off`; `TDE_DECIDE_PACK=off`, `TDE_ATTN` |
| vLLM, prefix indexed by a uuid | the shared start read once by a request of its own, recorded under a uuid; each decision sent as (uuid, its own tokens), the block hashes of the prefix taken from the record | vLLM's kernels (FlashAttention on NVIDIA), paged KV, all the decisions in the same passes | read right, but the state of the shared start is rarely found again (vLLM 0.35): no gain | `Jev3DeVLLM` (`scripts/jev3de_vllm.py`); 4 bits = a checkpoint quantized beforehand (AWQ / GPTQ / compressed-tensors: vLLM 0.35 has no bitsandbytes) |

The vLLM way, in detail (`UuidPrefixVLLM`, a subclass of `llm2jev.backends.VLLM`, run in-process):

1. `warm_ids()`: the shared start (images included) is made into a request by vLLM's own input processor (its images
   processed once, their id = the md5 of their bytes), cut at the last block boundary of the prefix cache that is not
   inside an image, and read as a request of one generated token. Recorded under a new uuid: the tokens as vLLM made
   them, the multimodal features, and the hashes of its blocks (the keys of its KV blocks in the prefix cache). The
   same start asked again gets its uuid back without being read.
2. `score_refs()`: each decision = (uuid, its own tokens). Its request is cloned from the record, and its block hashes
   are given by the frontend (`EngineCoreRequest.block_hashes`, vLLM ≥ 0.35): those of the prefix copied from the
   record, only its own blocks hashed. vLLM then finds the blocks of the start by those keys: no tokenization, no image
   processing, no hashing and no matching of the content of the start. All the decisions of all the groups go into the
   engine together and are read in the same passes (continuous batching).
3. The readout is that of `Jev3De` on the logits (`logprobs_mode="raw_logits"`, the given tokens' values by
   `logprob_token_ids`). A decision asked alone reads its whole prompt with `skip_reading_prefix_cache`.

The uuid indexes the blocks, it does not pin them: a start evicted by memory pressure is read again by the decisions
(the same result, slower; seen as fewer cached tokens). The tail of the shared start after the last block boundary
(less than one block of the prefix cache, `UuidPrefixVLLM.block`: 128 tokens on the CPU and 64 on an RTX 3060 for
Qwen3-VL, 576 for the hybrid Qwen3.5-4B) is read again by each decision. `prefix_match_unit` (finer hashes) is not set:
vLLM refuses it for a model of one group of KV caches, and on the hybrid Qwen3.5-4B a grain of 16 found no prefix and
stopped the engine ("Chained block copies").

On a card of 12 GB (`Jev3DeVLLM`): `max_num_seqs` 32 (the decisions of a batch; the default 256 reserved the state of
256 sequences of a hybrid model: no memory left), `mm_processor_kwargs` `max_pixels` = `IMAGE_SIDE`² (vLLM reserves
the activations of the largest image it may get: 16 M pixels for Qwen3-VL, no memory left for the cache; the images
are reduced to that size anyway, so nothing changes: the same logits measured), `max_model_len` 4096 for a 4B in bf16
(8192 did not fit: vLLM said 6080 at most), `gpu_memory_utilization` 0.92.

## The caller protocol

A small model has a position bias (it prefers the first options, or answers a letter whatever the options) and a yes
bias. 3Denlive never takes one reading as the answer (`scripts/caller.py`):

- **choice** → `decide_both()`: the options in their order and in the reverse order, in one batch, the two
  probabilities averaged. When the model answers a position, both orders average to 0.5 / 0.5, which honestly says that
  it does not know.
- **yes / no** → `yes_no()`: the question and its contrary in one batch,
  `p = (P(yes | Q) + 1 − P(yes | contrary)) / 2`.
- **near tie** → `best_untied()`: the best option averaged under `TIE_P` 0.6 means that the options above `TIE_MIN`
  0.15 (at most 4) are each asked alone as a yes and its contrary. The answer changes only if the best of them leads the
  next by `UNTIE_MIN` 0.1, else the choice is kept.
- **score** → `expected_level()`: `Σ level × p`, rounded, not the most probable level: the amount of a change in
  3Denlive (a little / clearly / much) is read that way.

**The thresholds are not part of the model-independent technique.** They were set on Qwen3-VL-4B-Instruct in 4 bits
with these exact prompts and temperatures; a model with softer decisions (other families measured in 3Denlive put
their highest probability at 0.94 on average where Qwen3-VL put 0.98-0.99) falls on the other side of them. Measure the
distribution of the probabilities of the target model on labeled decisions of the project, then set the thresholds.

## Bringing it into a project

1. **Copy** `scripts/jev3de.py` and `scripts/caller.py`. Keep their names and style (the `a` prefix of the locals,
   tabs) if identity with 3Denlive matters: a diff with `assistant_chat.py` stays readable. For another language or
   runtime, follow the specification above and `references/porting.md`. For vLLM, copy `scripts/jev3de_vllm.py` too
   and give it an environment of its own (vLLM pins its torch and transformers):
   ```bash
   uv venv vllm-env --python 3.12 && uv pip install --python vllm-env/bin/python vllm==0.35.0 llm2jev==0.6.1
   ```
   On a CPU: the CPU wheel of vLLM's GitHub release, `TRITON_DEFAULT_BACKEND=cpu` when an NVIDIA driver is installed,
   `dtype="float32"` (bf16 is emulated) and `enforce_eager=True`. A hybrid model is not practical on a CPU: its Gated
   DeltaNet needs bf16 there and compiled / computed on one core (Qwen3.5-0.8B had not ended its first request after
   27 min).
2. **Check** on the target model, with the Python of its environment:
   ```bash
   python scripts/check_identity.py --model-dir <model> --device cpu --out report.json
   ```
   It checks the format, the single-token identifiers and the cue as read, packed = alone, and the reuse of the prefix
   cache. `--pack off` checks the reading without the mask; `--engine vllm` (with the Python of the vLLM environment)
   checks the vLLM engine: the decisions after their uuid prefix = alone, every decision finding its prefix by the uuid,
   the prompts token for token against the original. If 3Denlive's `assistant_chat.py` is reachable (`--original <path>`; found automatically inside the 3Denlive
   repository), it also checks that the prompts are identical character for character and the probabilities number for
   number. A model that fails "packed = alone" probably breaks constraint 4 (its layer types) or 5 (its positions).
3. **Wire** the caller protocol, not single readings, and log every decision (type, question, options, probabilities,
   time): the bugs of a decision engine show in its numbers.
4. **Calibrate** the thresholds on decisions of the project labeled by hand, with the model and quantization that will
   run, and measure decisions end to end in the real application rather than on text-only benches. In 3Denlive the
   text benches ranked models differently from the real application.

## Validated

`check_identity.py` against 3Denlive 2.0.168's `assistant_chat.py`, same model, on the CPU (bf16), 8 decisions (5 with a
screenshot, 3 text only), in four sequences (a batch of two groups, a batch of one state, the same from the prefix
cache, each decision alone):

| Model | Path it tests | Prompts | Probabilities vs 3Denlive | Packed vs alone | Prefix cache |
|---|---|---|---|---|---|
| Qwen3-VL-2B-Instruct | Qwen images, M-RoPE | 26 / 26 identical | identical (0.0) | ≤ 1 step | 1053 tokens reused (104 s → 19 s) |
| SmolVLM2-256M-Video-Instruct | another vision family (`genVl`) | 26 / 26 identical | identical (0.0) | ≤ 2 steps | 1049 tokens reused (61 s → 7 s) |
| Qwen3.5-0.8B | hybrid (Gated DeltaNet) | 26 / 26 identical | identical (0.0) | gaps ≤ 0.25 logit (raw logits not recorded then) | N/A (nothing kept, as in 3Denlive) |

Qwen3.5 was checked before the raw logits were recorded (`keepRaw`, which only records them); the two other models
were checked again after.

The other ways (3Denlive 2.0.171), on the CPU in float32 (i7-10700F; vLLM 0.35.0 CPU build, `enforce_eager`), 4
decisions on one state (a yes / no, a choice in both orders, a score), with and without the screenshot:

| Model | Way | Against transformers packed | Batch vs alone | Prefix |
|---|---|---|---|---|
| Qwen3-VL-2B-Instruct | transformers, pack off | within 1e-6 (18.5 s against 11.6 s) | — | — |
| Qwen3-VL-2B-Instruct | vLLM, uuid index | gaps within 0.0001 logit; with the screenshot 0.023 (identical pixels after `qwenSize()`: vLLM's vision encoder; a bf16 step is 0.125 there) | within 1e-6 | 4 / 4 decisions found their prefix by the uuid (256 of 352 tokens with blocks of 128; 1152 of 1234 with the screenshot); the same start again from its record: 1.6 s instead of 13.7 s, 4.5 s instead of 32 s with the screenshot |
| Qwen3-VL-2B-Instruct | llm2jev's own engine (`LLM2Jev.run()`), `UuidPrefixVLLM` as its backend | = llm2jev's HF backend within 8.3e-7 (the same 1748 tokens) | — | the 4 questions found their prefix of 384 tokens by the uuid; the same prefix again 3.0 s instead of 8.3 s (HF backend 20 s, 23.5 s) |

On the GPU (3Denlive 2.0.171, one RTX 3060 12 GB per run, `tools/assistant_bench/engine_bench.py`): 447 decisions of
the real benches of 3Denlive (120 groups of one state and one screenshot, a choice in both orders; whole = a group read
as one batch, split = as two batches in a row), against the packed way of the application in the same precision:

| Model | Way | Answer the same | Changed, the reference sure (0.6 or more) | Probability difference: largest / mean | Time: whole, split | Load |
|---|---|---|---|---|---|---|
| Qwen3-VL-4B bf16 | transformers packed (reference) | — | — | — | 150.5 s, 158.0 s | 9 s |
| Qwen3-VL-4B bf16 | transformers, pack off | 447 / 447 | 0 | 0.0000 / 0.00000 | 143.2 s, 156.8 s | 7 s |
| Qwen3-VL-4B bf16 | vLLM, uuid index | 445 / 447 | 1 (a near tie: 0.68 -> 0.50) | 0.277 / 0.0093 (median 5e-7) | **95.2 s, 106.7 s** | 65 s (compilation) |
| Qwen3-VL-4B 4 bits | transformers packed / pack off | 447 / 447 between them | 0 | 0.0000 / 0.00000 | 151.1 s / 147.2 s | 8 s |
| Qwen3-VL-4B 4 bits (against bf16) | the quantization, not the way | 420 / 447 | 21 | 0.924 / 0.052 | — | — |
| Qwen3.5-4B bf16 (hybrid) | transformers (one pass each from a copy of the state, the reference) | — | — | — | 154.6 s, 238.3 s | 11 s |
| Qwen3.5-4B bf16 (hybrid) | vLLM, uuid index, block grain | 445 / 447 | 0 | 0.145 / 0.0071 | 152.7 s, 161.0 s | 34 s |

vLLM on Qwen3-VL-4B: every decision found the blocks of its prefix by its uuid (779 / 779 over both passes), 37 % less
time; the differences are those of other kernels in bf16 (logits stepped by 0.125: the near ties move).
`check_identity.py --engine vllm` against `assistant_chat.py` (Qwen3-VL-4B bf16): prompts token for token 26 / 26, the
uuid index 18 / 18, batches and states within 2 bf16 steps; the decisions read alone within 2.5 steps (tolerance 2:
FAIL on that line only). On the hybrid Qwen3.5-4B, only 169 of 779 decisions found their prefix (36 with
`prefix_match_unit` 16 + `enable_mamba_shared_prefix_checkpoint`; 0 with 16 alone, then the engine stopped);
`check_identity.py` there: uuid index 7 / 18 (FAIL), uuid prefix = alone within 0 step.

In 4 bits: vLLM 0.35 has no bitsandbytes, so a model in 4 bits there is a checkpoint quantized beforehand. Measured with
compressed-tensors W4A16 checkpoints (AWQ of cyankiwi, groups of 32, symmetric; the vision encoder and the output layer
in bf16, as the nf4 of the application; the same template and tokens as the originals), each read three ways
(`tools/assistant_bench/run_engine_quant.sh`): transformers + bitsandbytes nf4 of the original (the application, the
reference), transformers reading the AWQ checkpoint (it decompresses it to bf16: the memory of the full model), vLLM
reading it (Marlin W4A16 kernels):

| Model | Way | Answer the same | Changed, the reference sure | Probability difference: largest / mean | Time: whole, split | GPU peak |
|---|---|---|---|---|---|---|
| Qwen3-VL-4B | nf4, transformers (reference) | — | — | — | 151.1 s, 163.0 s | 3.7 GB |
| Qwen3-VL-4B | AWQ, transformers | 401 / 447 | 39 | 0.943 / 0.088 | 141.6 s, 159.1 s | 9.6 GB |
| Qwen3-VL-4B | AWQ, vLLM uuid | 401 / 447 | 39 | 0.940 / 0.088 | **95.4 s, 104.1 s** | 5.0 GB |
| Qwen3-VL-4B | AWQ: vLLM against transformers (the engine alone) | 443 / 447 | 1 | 0.325 / 0.0092 | — | — |
| Qwen3-VL-4B | against bf16 (the quantization alone): nf4 / AWQ | 420 / 416 of 447 | 21 / 26 | 0.924 / 0.052, 0.892 / 0.064 | — | — |
| Qwen3-VL-2B | nf4, transformers (reference) | — | — | — | 97.1 s, 111.8 s | 2.3 GB |
| Qwen3-VL-2B | AWQ, transformers / vLLM uuid | 399 / 400 of 447 | 23 / 24 | 0.898 / 0.104, 0.916 / 0.102 | 93.9 s / **56.4 s** (whole) | 4.4 / 2.7 GB |
| Qwen3-VL-8B | nf4, transformers (reference) | — | — | — | 225.2 s, 244.4 s | 7.2 GB |
| Qwen3-VL-8B | AWQ, vLLM uuid (transformers: out of memory, decompressed) | 424 / 447 | 14 | 0.797 / 0.052 | **155.6 s, 165.8 s** | 8.2 GB |
| Qwen3.5-4B (hybrid) | bf16, transformers (reference) | — | — | — | 154.6 s, 238.3 s | 8.7 GB |
| Qwen3.5-4B (hybrid) | nf4 / AWQ transformers / AWQ vLLM uuid | 421 / 424 / 423 of 447 | 9 / 11 / 11 | mean 0.055 / 0.048 / 0.048 | 170.1 / 160.3 / 150.5 s (whole) | 3.8 / 9.0 / 4.9 GB |

The engine alone changes about 1 % of the answers in 4 bits too (near ties), and vLLM is 33 to 42 % faster on
Qwen3-VL; the quantization changes about 10 %: AWQ and nf4 depart from bf16 about as much (4B: 416 against 420 of
447; the hybrid Qwen3.5-4B: AWQ a little closer), each in its own way, so that AWQ and nf4 agree on only 401 of 447.
Thresholds and adapters made on one quantization are to be measured again on the other. Gemma 4 E4B QAT W4A16 of
Google (`google/gemma-4-E4B-it-qat-w4a16-ct`, 11.5 GB: its per-layer embeddings, audio and vision encoders in bf16) does
not fit on a card of 12 GB, neither in vLLM nor decompressed by transformers.

`check_identity.py` on the same model (CPU, float32, `--no-original`; its 8 decisions in 2 groups, 5 of them with its
screenshot): `--engine vllm --enforce-eager` ALL PASS (uuid prefix = alone within 0.00015 bf16 step; 18 / 18 decisions
found the blocks of their prefix by the uuid, 1024 tokens a group with the screenshot; the same start asked again
taken from its record; 127 s), `--pack off` ALL PASS (from the shared start = alone within 0.00017 step; 374 s); vLLM
against transformers without the mask on the 8 decisions: the gaps between the logits of the answers within 0.0001,
the probabilities within 1e-5.

## Pitfalls

- **One reading as the answer.** Order and yes biases are large on 2B-4B models: in 3Denlive, "the beach" picked the
  clip listed first (a color background) until both orders were averaged.
- **Changing the prompt** (a word of the layout, the em dash, a system message, the cue) changes every probability, so
  the thresholds no longer hold and any adapter trained on the prompts is invalid. Re-run the checks and recalibrate.
- **Packing a hybrid or sliding-window model with a mask:** the answers change silently. Detect it from the
  `layer_types` of the config, and let `check_identity.py` confirm.
- **An image after the point where the prompts diverge** cannot be shared. Keep images first.
- **The same probabilities by position in both orders** (0.963 for the second option in both orders) are not a defect
  of the batch. The model answers a letter, and its bf16 logits round both gaps the same way.
- **Reading logits in bf16 on the CPU:** most CPUs emulate bf16 (about 10 times slower). That is fine for the checks,
  but too slow to serve decisions.
