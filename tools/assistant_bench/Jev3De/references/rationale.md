# Why each choice: the measures behind Jev3De

The numbers come from 3Denlive's benches (`tools/assistant_bench/MODELS.md`, `CLAUDE.md`). Unless said otherwise,
the model is Qwen3-VL-4B-Instruct quantized to 4 bits (bitsandbytes nf4) on one RTX 3060 12 GB. The benches are:
plans (117 requests in 6 languages), held-out (24 requests written before measuring), and the decisions logged by the
real application with its screenshots. They hold for that setting; on another model, measure again.

## Contents

1. Read the logits instead of generating
2. The prompt of Jevify
3. The cue as the tokenizer reads it
4. Temperatures
5. Both orders of a choice
6. A question and its contrary
7. Near ties asked option by option
8. Expected level of a score
9. Several decisions in one pass
10. The prefix cache between requests
11. Hybrid and sliding-window models
12. Images, quantization, precision
13. What costs what
14. Related work

## 1. Read the logits instead of generating

- A decision is one forward pass and gives a distribution: the program compares it with thresholds, averages two
  readings, and sees "I don't know" as a flat distribution.
- A generation must be parsed, is slower, and gives no confidence. In 3Denlive the judgement "was the task done?" was
  measured on 26 cases: decisions got 24 / 26 in 0.2 s, a generation with a reason got 20 / 26 in 1.6 s, and an OK / KO
  generation also got 20. The generation said OK for the right change on the wrong clip; the decisions never said
  "done" for work not done.
- On 44 decisions in 6 languages, Qwen3-VL-4B got 37 / 44 (189 ms each) and Qwen3-VL-2B 29-31.
- Where a value is not in a closed list (a name, a number), 3Denlive generates a few tokens (`extract()`), often after
  a yes / no "does the task say it?": the generation answered 0 for a start time when the task gave none.

## 2. The prompt of Jevify

- Format from Jevify (Apache-2.0, github.com/uspraveen/Jevify): `State:` / `Question:` / `Options:` lettered /
  `Allowed answers:` / cue. The letters make each option ONE token, whatever the length of its text.
- One user message, no system message: the state is data, the question the instruction. This prompt is a fixed
  point: any LoRA adapter, threshold or cache key depends on it to the character, so the format checks of
  `check_identity.py` compare the exact text.
- `Allowed answers:` lists the tokens read, so the model's next-token distribution is already concentrated on them.
- The option text joins the key and its description with an em dash; a key that already says everything stands alone.

## 3. The cue as the tokenizer reads it

- Version 2.0.146. Every tokenizer measured (Qwen, Gemma, SmolLM2, Molmo) reads `"Answer: A"` as `Answer`
  `:` ` A`. The old prompt ended with `"Answer: "`, i.e. a lone space token, and the token read after it was ` A`: two
  spaces in a row, a sequence never seen in training.
- Measured old → new: Qwen3-VL-4B 4 bits plans 105 → 105 (the same 12 failed), held-out 23 → 24, mean highest
  probability 0.986 → 0.989. Molmo3-4B 92 → 93; SmolVLM2-2.2B 9 → 11 (its mean highest probability 0.25 → 0.30).
- Digits that are tokens of their own (Qwen, SmolLM2 read `Answer: 0` as `Answer` `:` ` ` `0`) keep `"Answer: "`:
  for scores the prompts did not change.
- Option `TDE_DECIDE_CUE=space` in 3Denlive (`cue="space"` here) = the old cue, to reproduce old measures.

## 4. Temperatures

- Choice 1.0, score 1.0, yes / no 1.3 (`DECIDE_T`). Yes / no of an instruct model is the most saturated decision;
  1.3 keeps a "probably" away from 1.0 so that the contrary question can correct it.
- The temperature also changes the averages of section 5 and the thresholds; it is part of the protocol, not a knob.

## 5. Both orders of a choice

- Small models prefer positions. In 3Denlive "the beach" picked Color, the first clip listed, until the options were
  also asked in the reverse order and the two readings averaged (`decideBoth()`).
- Some decisions are pure position: the model gives the same probabilities BY POSITION in both orders (p01 of a real
  bench: 0.0293 / 0.9707 in both orders, to the last digit). The bf16 logits are stepped (0.125 near 20, 0.25 near 40),
  so both gaps round to the same value. That is not a defect of the batch: asked one by one, outside any batch, the
  numbers were the same. The average of both orders gives 0.5 / 0.5, which says "it does not know". 2.0.151 took it
  for a defect and the runs were lost for nothing.
- The two orders of a choice go in the same batch: they share the state and its screenshot.

## 6. A question and its contrary

- An instruct model says yes too readily. The question and its contrary ("Is something of the task missing?") are asked
  in one batch: `p = (P(yes | Q) + 1 − P(yes | contrary)) / 2`.
- The first wording of the judgement ("the task is done as asked" / "something still missing") got 6 / 9 on 3D results;
  the wording now used got 8 / 9. The contrary must be a real contrary, and must be as concrete as the question.
- A meta question ("more than the step done?") got 4 / 9 where two concrete states got 8 / 9: ask about the thing,
  never about the reasoning.

## 7. Near ties asked option by option

- A best option averaged under 0.6 (`TIE_P`) is a near tie. Each option above 0.15 (at most 4) is asked as a yes and
  its contrary with the question of the choice ("Must the clip X be moved by the task?" / "Must another clip than X be
  moved by the task?"). The answer changes only if the best of these leads the next by 0.1 (`UNTIE_MIN`), else the
  choice is kept.
- The wording repeats the question of the choice: a generic "Does the task speak about X?" picked a clip the task also
  spoke about, but not the one to move.
- Without the 0.1 lead the per-option answers flipped right choices (e01 of a real bench: Beach 0.596 in the choice,
  then 0.626 against 0.665 for Color asked one by one).

## 8. Expected level of a score

- `Σ level × p`, rounded, not the most probable level: a score spreads its probability over neighbor levels, and the
  mean keeps that information where the most probable level throws it away. 3Denlive reads the amount of a change
  (a little / clearly / much) that way.

## 9. Several decisions in one pass

- Packing: the shared start read once, the ends of the decisions in one row of tokens, a 4D boolean mask and explicit
  positions. Each decision sees exactly what it would see alone: the attention scores are masked to zero outside the
  shared start and its own tokens, and every decision gets the positions it would have after the start alone.
- Measured: 8 decisions read one by one 1.17 s, in one batch 0.37 s, again with the same state (prefix cache) 0.14 s;
  probabilities within 0.0011 of the decisions alone (bf16). Five generations 2.7 s → 1.5 s.
- Packed is not bit-identical to alone: the attention sums in another order, and bf16 logits are stepped (0.125 between
  16 and 32). On the CPU with Qwen3-VL-2B, the gap between two answers moved by one step (0.13 logit). That is 0.021 for
  a yes / no at 0.68 (T 1.3), and nothing for the saturated decisions. 3Denlive's script gives exactly the same
  numbers, so this is the technique, not the port.
- `PACK_TOKENS` 1024 new tokens per pass: a bound on the size of one pass (its mask is rows × columns, its activations
  grow with its tokens).
- `logits_to_keep` is the list of the last token of each decision: the output layer (vocabulary × hidden size) runs once
  for N rows, not for the whole sequence. A tensor of indices failed on a model spread over two GPUs: accelerate moved
  it to the first card and the last layer was on the second.
- Under `torch.no_grad()`: without it, a shared start of 2000 tokens kept the activations of 36 layers, out of memory at
  11 GB.
- The mask is in dimensions 3 and 4 of `[batch, heads, rows, columns]`. Batch 1 and the heads are broadcast. There is
  no padding: the decisions of different lengths are simply concatenated.
- Its two limits (since 3Denlive 2.0.171 the packing is an option, `pack` / `TDE_DECIDE_PACK`, on by default): an
  arbitrary mask rules out FlashAttention (its kernels know causal and packed-by-length masks only), and a hybrid model
  cannot be packed (section 11). Without the mask, each decision is one pass after the cached start, the cache cropped
  back after it: any attention kernel, N small passes instead of one. The vLLM engine (`jev3de_vllm.py`) lifts both
  limits differently: each decision is a sequence of its own in a paged KV cache, the blocks of the start shared by the
  block tables, and the decisions are scheduled together in the same passes.

## 10. The prefix cache between requests

- The caller asks again and again about the same state with the same screenshot, so the start (images included) is
  kept, and a new request reads only its own end when at least 64 tokens match (`PREFIX_REUSE_MIN`).
- The cache stops before the first image unless the images are the same (md5). Otherwise a task done again, with the
  same text up to just after the screenshot, kept the image tokens of the old image ("Image features and image tokens
  do not match, tokens: 0").
- The cache is cropped back to the shared start after each pass, so the next pass and the next request find it clean.
- One start is kept: the one of the last group read. A batch of two states (two groups) keeps the second, and the next
  batch of the first state reads it whole again. 3Denlive asks the decisions of one state and its screenshot together,
  so its batches are one group.

## 11. Hybrid and sliding-window models

- Qwen3.5, Ternary Bonsai (Qwen3.8 base), Olala (Mamba-3) and Gemma 4 (sliding-window layers) have layers that a mask
  cannot isolate: a recurrent state is a summary of every earlier token, and a sliding window gets its window replaced.
- Fallback: the shared start read once, each decision from a `copy.deepcopy` of its state. Measured on Qwen3.5 (bf16,
  the recurrence computed in two pieces): decisions of a batch and alone within 0.03.
- Olala's Mamba-3 prefill starts each chunk from a zero state (0.107 apart between a text read whole and read in two
  parts): the probe at the loading (< 0.1) refuses any resume, and every decision reads its whole prompt.
- Those models are slower per decision: N small forward passes instead of one.
- vLLM reads them as any other model, each decision a sequence of its own, scheduled together. Its prefix cache keeps
  the state of the recurrent layers only at checkpoints (Gated DeltaNet of Qwen3.5 included): the tail of each prompt
  (a shared-prefix junction only with `enable_mamba_shared_prefix_checkpoint`). The shared start is therefore read by
  a request of its own (`warm_ids()`) that ends exactly at the cut, so that its tail is a checkpoint the decisions
  could resume from. Measured on a GPU (Qwen3.5-4B bf16, vLLM 0.35, 447 decisions in two passes): only 169 of 779
  found that state (the others read their whole prompt), 155.5 s against 154.6 s for the copies of the state with
  transformers: no gain; `prefix_match_unit` 16 found none and stopped the engine. On the CPU vLLM caches no state of a
  hybrid model at all. For these models the uuid index changes nothing until vLLM keeps the state at the cut.

## 12. Images, quantization, precision

- One screenshot is about 1000 tokens (1280 px on the longest side). It goes first in the message so that it is inside
  the shared start: reading it took 4.6 s on Apple Silicon (the text before it from the cache), so read it once per group.
- A screenshot with each decision: no gain on the 44 text decisions, 10 times slower. On the 7 questions only the screen
  can answer: 4 → 5 / 7. Its value is in the real application, where the state as text misses things.
- 4 bits (nf4, double quantization, compute bf16): keep `lm_head` and every module next to the language model in
  bf16. Since 2.0.146 they are read from the structure built on the meta device: the name `visual` given before
  matched nothing in transformers 5, so the vision encoder had been quantized (0.6 GB more now).
- Quantization moves near ties. A wording that gained 58 → 59 / 60 at full precision on the CPU lost two right decisions
  in 4 bits on the real application (2.0.157). Measure with the model as it will run.
- Other families are softer: mean highest probability 0.941 (Bonsai, Molmo3) against 0.982-0.989 for Qwen3-VL.
  On the same decisions Bonsai's log-odds were 0.24 (yes / no) and 0.43 (choice) of Qwen's. The thresholds of
  section 7 and of `caller.py` then fall elsewhere.
- bf16 on most CPUs is emulated (about 10 times slower). It is fine for the checks, but too slow to serve.

## 13. What costs what

Measured on 914 batches of the real benches (4B 4 bits, RTX 3060): a pass from the cache ≈ 409 ms + 0.52 ms per new
token; a whole prompt with its image ≈ 2.3 s. Estimates for 60 decisions on one state with its screenshot:

| Way | How | Estimate |
|---|---|---|
| No cache, one request per decision | 60 × the whole prompt | about 2 min 20 s |
| One by one, the state cached | 60 passes from the cache | about 29 s |
| Packed (this skill) | the state once + 4 passes of ≤ 1024 tokens | about 6 s |

## 14. Related work

- **llm2jev** (github.com/tic-top/llm2jev, read at commit 2b252d5 of 2026-09-24, none of its code run). The same idea,
  with these differences:
  - the state is given as chat messages, and the question in a final user turn with an INSTRUCTION;
  - letters A / B also for yes / no and for scores;
  - one order of the options;
  - one global temperature, and confidence = 1 − H / log K;
  - it relies on the prefix cache of SGLang / vLLM, with an exact `token_ids_logprob`. The prompts are made
    byte-identical by rendering the template once around a random text marker (`LLM2JEV_<uuid>`, cut out, never sent:
    not a cache handle). Each question is sent whole: text-only, one call with the N prompts; with media, one request
    per question, the image sent each time;
  - its Hugging Face backend has no cache, and media go one request per question with the image sent again.

  Jev3De packs the questions and adds the bias corrections of sections 5 to 8. Since 3Denlive 2.0.171,
  `jev3de_vllm.py` subclasses llm2jev 0.6.1's vLLM backend (`UuidPrefixVLLM`) and changes the role of its uuid: the
  index of a prefix read once (its tokens, images and block hashes recorded under it), each question then sent as that
  uuid and its own tokens. Its API (`warm()`, `score()`, `score_many()`) still works with llm2jev's engine: a text
  that starts with the text of a recorded prefix is sent as a reference to it.
- **Jevify** (github.com/uspraveen/Jevify, Apache-2.0): the prompt format.
- **SGLang multi-item scoring** (LinkedIn, arXiv 2610.36383; LMSYS blog of 2026-09-25): the same principle (one
  sequence, a mask, reused positions) behind a delimiter-based interface. The closest engine feature.
- The same mask-and-position trick elsewhere:
  - tree attention of speculative decoding: SpecInfer (arXiv 2305.09781), Medusa (arXiv 2401.10774);
  - candidate scoring in recommendation: HSTU / M-FALCON (arXiv 2402.17152);
  - prefix sharing for DPO training (arXiv 2410.20305);
  - packing without cross-contamination (Krell et al., arXiv 2107.02027);
  - Parallel Context Windows (ACL 2023);
  - the 4D masks of transformers (Hugging Face blog by poedator).
