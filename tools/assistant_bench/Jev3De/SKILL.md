---
name: Jev3De
description: Reproduce exactly, in another project, the Jev-like closed decisions of 3Denlive's AI assistant - a chat model (any transformers model, text or vision) chooses among options, answers yes / no or rates on a scale by READING the probability of each answer at one position after the cue "Answer:" (one forward pass, no generation); several decisions on the same long state or screenshot read in ONE pass (shared start in the KV cache, their ends packed in one row with a 4D attention mask and explicit positions); and the caller protocol that corrects the biases of small models (both orders of a choice, a question and its contrary, near ties asked option by option, expected level of a score). Use it whenever someone wants an LLM / VLM to classify, route, choose, judge or score with probabilities instead of free text, wants many such decisions over one prompt to be fast, or mentions Jev, Jevify, llm2jev, System One, decision models, multi-item scoring, logprob classification, constrained choice by logits, or Jev3De - even if they do not name the technique.
---

# Jev3De: closed decisions read from the logits, packed, and asked without bias

This skill carries the decision engine of 3Denlive's AI assistant (version 2.0.168) so that another project gets the
same prompts and the same probabilities. It works with any model of transformers that meets the constraints below;
nothing in it depends on one model. The reference code is a copy of the original functions, with the same names and
operations in the same order, so that it can be compared line by line with
`src/com/cubaix/TDenlive/res/ai/assistant_chat.py` (decisions) and `GUI/AssistantPlanner.java` (the caller).

| File | What it holds |
|---|---|
| `scripts/jev3de.py` | The engine: prompt, cue, readout, one decision alone, several decisions packed, prefix cache, fallback for hybrid models. In-process class `Jev3De`, or a process speaking the line protocol of `assistant_chat.py` |
| `scripts/caller.py` | The caller protocol: both orders, the contrary question, near ties, expected level. The thresholds of 3Denlive |
| `scripts/check_identity.py` | The checks to run on the target model: format, identifiers, packed = alone, prefix cache, and identical to 3Denlive when its `assistant_chat.py` is reachable |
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
4. **Packing several decisions in one pass needs every layer to be full attention**, accepting:
   - a 4D boolean mask given by the caller, `[batch, heads, rows, columns]`;
   - explicit `position_ids`;
   - a KV cache that can be cropped back to a shorter prefix and extended (`DynamicCache`, or the model's own subclass
     of it).

   A recurrent layer (linear attention such as Gated DeltaNet, Mamba / SSM) carries a summary of every earlier token,
   which no mask can stop, and a sliding-window layer would get its window replaced by the mask. For those **hybrid**
   models the engine reads the shared start once, then each decision from a copy of that state (`copy.deepcopy`), with
   no prefix cache between requests. A model whose cache cannot go on with several tokens (probed at the loading:
   next-token difference of 0.1 or more between a text read whole and read in two parts) reads each prompt whole.
5. **Positions.** Multimodal rotary positions (M-RoPE, three rows: time, height, width) take `position_ids` of shape
   `(3, 1, n)`, and the image shifts the positions of the text after it by its offset (`get_rope_index()`); other
   models take `(1, n)`. Each packed decision starts at the position right after the shared start (plus that offset).
6. **Images in the shared start.** An image goes first in the user message, so that it sits inside the start the
   decisions share. Decisions with other images are another group; a group whose image would fall after the shared
   start is read one decision at a time.
7. **Attention kernels.** An arbitrary mask rules out the kernels that only know causal or packed-by-length masks
   (FlashAttention 2 / 3 varlen): transformers then uses SDPA with the mask, or eager attention. This is correct but
   slower per token.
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
5. Keep the shared start for the next request (cache, its ids, `delta`, the md5 of its images). A new request reuses
   it when at least 64 of its tokens match; the image part only with the same md5, otherwise the reuse stops before the
   image. A failed request drops it.
6. Hybrid models: step 4 becomes one forward per decision from a `deepcopy` of the cache after the start, and nothing is
   kept between requests.

All of it runs under `torch.no_grad()`: with gradients, a shared start of 2000 tokens kept the activations of every
layer (out of memory at 11 GB).

A decision asked alone (`decide()`) reads its whole prompt in one forward pass without cache. It gives the same
probabilities as the packed path within bf16 rounding: measured 0.0011 at most on a GPU, the tolerance of the check is
0.005.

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
   runtime, follow the specification above and `references/porting.md`.
2. **Check** on the target model, with the Python of its environment:
   ```bash
   python scripts/check_identity.py --model-dir <model> --device cpu --out report.json
   ```
   It checks the format, the single-token identifiers and the cue as read, packed = alone, and the reuse of the prefix
   cache. If 3Denlive's `assistant_chat.py` is reachable (`--original <path>`; found automatically inside the 3Denlive
   repository), it also checks that the prompts are identical character for character and the probabilities number for
   number. A model that fails "packed = alone" probably breaks constraint 4 (its layer types) or 5 (its positions).
3. **Wire** the caller protocol, not single readings, and log every decision (type, question, options, probabilities,
   time): the bugs of a decision engine show in its numbers.
4. **Calibrate** the thresholds on decisions of the project labeled by hand, with the model and quantization that will
   run, and measure decisions end to end in the real application rather than on text-only benches. In 3Denlive the
   text benches ranked models differently from the real application.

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
