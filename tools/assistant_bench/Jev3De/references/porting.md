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
- **The readout** needs the log-probability of GIVEN token ids at the next position, not only the top-k. SGLang can
  return the log-probabilities of chosen token ids (llm2jev uses its `token_ids_logprob`). With a top-k only, an answer
  outside it has no exact value. 3Denlive's llama.cpp path then puts it 2 nats below the last token returned (below):
  say that it is an approximation.
- **Packing**: SGLang's multi-item scoring scores several items after one shared prefix in one sequence, with the same
  mask and positions as here, behind a delimiter between items. Without such a feature, each decision is one request
  after the cached prefix. That is still far cheaper than re-reading the state, but one pass per decision.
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
  mask (SDPA with a boolean mask, FlexAttention's `BlockMask`) or eager attention is needed.

## 7. Troubleshooting

| Symptom | Likely cause | Check / fix |
|---|---|---|
| Packed ≠ alone by more than 0.005 | A recurrent or sliding-window layer; positions not passed or numbered from the cache length; the mask not used by the attention kernel | `layer_types` of the config → hybrid path; pass `position_ids`; force SDPA / eager |
| Packed ≠ alone only for decisions with an image | The image is not inside the shared start, or its M-RoPE offset is missing from the positions of the ends | Image first in the content; `get_rope_index()` on the start, `delta` added |
| Every probability nearly flat | Reasoning mode on (the model starts with a "think" token); a double space before the answer (old cue); the wrong answer token (a letter without its space) | Render the prompt and look at its end; `candToken()` |
| An option never chosen whatever the question | Its identifier is not a single token after the cue and was dropped, or it is beyond 255 | `check_identity.py` "identifiers" |
| The same probabilities by position in both orders | The model answers a position (not a bug); bf16 logits round both gaps alike | The protocol averages to 0.5 / 0.5: treat it as "unknown" |
| "Image features and image tokens do not match" | A cached prefix kept the tokens of another image | Reuse the image part of the cache only with the same md5 |
| Out of memory on a long shared start | Gradients kept, or logits of every position computed | `torch.no_grad()`; `logits_to_keep` |
| "indices should be either on cpu or on the same device" | `logits_to_keep` as a tensor on a model spread over several GPUs | Pass it as a list |
| Answers right at full precision, wrong in 4 bits | Quantization moved near ties | Measure and tune with the quantized model |
| The CPU run takes minutes | bf16 emulated on the CPU | Expected for checks; serve on a GPU |
