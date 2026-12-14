# Models of the AI assistant: measured on the real application

Each model is measured the way a user meets it:
- the application open on a virtual screen;
- the request typed into the chat and sent;
- the assistant seeing the window (a screenshot with its decisions and each turn of its executor) and acting on the
  interface for real.

This file holds these measures only. The earlier measures were made on text states, with no screen and no interface
(3Denlive 2.0.140 to 2.0.146). They do not rank the models for this use. They are kept locally in
`log/models/MODELS_text_only_before_real_benches.md`, not in the repository.

## Method

- Code: 3Denlive 2.0.148 (2026-12-11). The first runs were made on 2.0.147, where `set_value` failed on every slider
  of every processor (the slider not found by its help key) and the bench counted a plan right whatever its steps
  gave: the cases that met a `set_value`, and p07 / p08, were run again on 2.0.148; the change touches nothing else.
- A step of the plan that failed in the application ("STEP FAILED" of the log of the request) makes the case wrong.
- Machine: Linux, 2 x NVIDIA RTX 3060 12 GB, transformers 5.26, torch 2.15, bitsandbytes 0.50, llama.cpp built with
  CUDA 13.0.
- 4 bits: nf4, double quantization, compute bf16. The output layer and every module but the language model (vision
  encoder, adapter) stay in bf16.
- One sandbox per case (bubblewrap, `tools/assistant_bench/run_real_bench.sh`):
  - the whole machine read only;
  - the home folder = a copy of the world of the benches (`real/make_world.py`): the projects of `projects.json` as
    real projects with real medias, and the files of the disk the requests name;
  - the settings of the user (`3De.conf`) without its choice of model and of cards: the model of the job, on all the
    cards of the job;
  - `~/3Denlive/Models` under an overlay: the writes of a case are discarded, a download fails;
  - its own `/tmp`, `/dev/shm`, virtual screen (Xvnc 1920 x 1080), no network;
  - only the graphics cards given to the job;
  - deleted after the case: a case never sees what another one did.
- The queue (`real/queue.py real/jobs.json`) runs the models in the order of the list:
  - a model on one card: two of its benches at the same time, one per card;
  - a model spread over the two cards: alone on the machine.
  - The times are comparable between rows of the same kind (one card / two cards), not absolute.
- A question of the application left open 20 s is answered as a person who wants the request done would answer it.
- A request stopped after 10 minutes counts as wrong.

## The benches

| Bench | Cases | What it measures |
|---|---|---|
| Plans | `cases.json`: 117 requests in 6 languages | what the assistant did (the trace of its planner: steps, tasks given to the executor, answers) against the expected steps, every step done without failure; "actions right" = the right action for every task; `setup` of a case = changes made before the request (p07 / p08: a fade in to undo) |
| Held-out | `cases_heldout.json`: 24 requests | the same, requests written in other words, never used to tune the assistant |
| Help | `help_cases.json`: 24 questions + 8 requests to do | questions routed as help, the sections found, the answer saying the expected words; requests to do written as questions not taken for help |

Not measured on the real application yet:
- the 17 verifications of the plan bench (judgements of a change);
- the executor bench (21 tasks on a simulated application).

## Models, in the order they are measured

The order is the ranking of the earlier text benches, best first.

| Model | Licence | Precision, cards | Id, options | Images read by |
|---|---|---|---|---|
| Qwen3-VL-4B-Instruct | Apache-2.0 | 4 bits, 1 | `4B-4bit` | its processor (Qwen path) |
| Qwen3-VL-4B-Instruct | Apache-2.0 | bf16, 2 | `4B`, `-Dtde.assistantGpus=2` | its processor (Qwen path) |
| Ternary Bonsai 2.5 27B (PrismML) | Apache-2.0 | Q2_0 GGUF, 1 | `4B-4bit`, model dir | llama.cpp, its `mmproj` (bf16) |
| Gemma 4 E4B-it | Apache-2.0 | bf16, 2 | `8B`, `-Dtde.assistantGpus=2 -Dtde.assistantFull=on`, model dir | its processor (generic path), 1120 tokens an image |
| Qwen3-VL-4B-Instruct (GGUF of Unsloth) | Apache-2.0 | 2 bits UD-Q2_K_XL (1.7 GB), 1 | `4B-4bit`, model dir | llama.cpp, its `mmproj` (bf16) |
| Qwen3-VL-4B-Instruct (GGUF of Unsloth) | Apache-2.0 | 4 bits Q4_K_M (2.5 GB), 1: the control of the runtime | `4B-4bit`, model dir | llama.cpp, its `mmproj` (bf16) |
| Qwen3-VL-8B-Instruct (GGUF of Unsloth) | Apache-2.0 | 2 bits UD-Q2_K_XL (3.5 GB), 1 | `4B-4bit`, model dir | llama.cpp, its `mmproj` (bf16) |
| Qwen3.5-4B | Apache-2.0 | bf16, 2 | `4B`, `-Dtde.assistantGpus=2`, model dir | its processor (Qwen path) |
| Gemma 4 E4B-it | Apache-2.0 | 4 bits, 1 | `8B-4bit`, model dir | generic path |
| Qwen3-VL-8B-Instruct | Apache-2.0 | 4 bits, 1 | `8B-4bit` | Qwen path |
| Qwen3.5-9B | Apache-2.0 | bf16, 2 | `8B`, `-Dtde.assistantFull=on`, model dir | Qwen path |
| Qwen3.5-4B | Apache-2.0 | 4 bits, 1 | `4B-4bit`, model dir | Qwen path |
| Molmo3-4B (Ai2) | Apache-2.0, trained on data for non-commercial research | 4 bits, 1 | `4B-4bit`, model dir | generic path (needs torchvision) |
| Qwen3.5-9B | Apache-2.0 | 4 bits, 1 | `8B-4bit`, model dir | Qwen path |
| Gemma 4 E2B-it | Apache-2.0 | bf16, 1 | `4B`, `-Dtde.assistantFull=on`, model dir | generic path |
| Molmo3-4B | as above | bf16, 2 | `4B`, `-Dtde.assistantGpus=2`, model dir | generic path |
| Gemma 4 E2B-it | Apache-2.0 | 4 bits, 1 | `4B-4bit`, model dir | generic path |
| Qwen3-VL-2B-Instruct | Apache-2.0 | bf16, 1 | `2B` | Qwen path |
| Qwen3-VL-2B-Instruct | Apache-2.0 | 4 bits, 1 | `2B-4bit` | Qwen path |
| Qwen3.5-2B | Apache-2.0 | bf16, 1 | `2B`, model dir | Qwen path |
| Qwen3.5-0.8B | Apache-2.0 | bf16, 1 | `2B`, model dir | Qwen path |
| Olala 1.0 mini (OVHcloud) | Apache-2.0 | bf16, 2 | `8B`, `-Dtde.assistantGpus=2 -Dtde.assistantFull=on`, model dir | none: a text model |
| SmolVLM2-2.2B-Instruct | Apache-2.0 | bf16, 1 | `2B`, model dir | generic path |
| SmolVLM2-256M-Video-Instruct | Apache-2.0 | bf16, 1 | `2B`, model dir | generic path |
| SmolVLM2-500M-Video-Instruct | Apache-2.0 | bf16, 1 | `2B`, model dir | generic path |

- 2 bits: bitsandbytes has no 2 bits (4 and 8 only), so the 2-bit models go through llama.cpp, as Bonsai: the GGUF
  "dynamic" quantizations of Unsloth (the layers that matter kept at more bits, importance matrix), commit
  `00c00da` (4B) / `b93a7ee` (8B); the Q4_K_M of the same repository measures what the runtime changes (llama.cpp
  against transformers + bitsandbytes for the same 4 bits). Inserted after Gemma 4 E4B bf16 (asked during the runs).
  llama.cpp keeps the whole context of 32768 tokens from the start (`-c`): 4.8 GB of keys / values in fp16 for
  these models, more than their weights.
- Every model runs again on 2.0.167 (`build_real_167b`, tags `<tag>_v167`, all three benches), so that the main
  table compares one version of the code (asked on 2026-12-13):
  - first Qwen3-VL-4B 4 bits (help too: last run on 2.0.151);
  - then the models of 2B and less (Gemma 4 E2B, Qwen3-VL-2B, Qwen3.5-2B / 0.8B, SmolVLM2), never run yet;
  - then the other models of one card: never run (Qwen3.5-4B / 9B 4 bits, Molmo3-4B 4 bits, moved from 2.0.148),
    then measured on an older code (Bonsai, Gemma 4 E4B 4 bits, Qwen3-VL-8B 4 bits, the GGUF of Qwen3-VL);
  - then the models of two cards (Gemma 4 E4B bf16, Qwen3-VL-4B bf16, Molmo3-4B bf16, Qwen3.5-4B / 9B bf16,
    Olala last: the slowest): a job of two cards waits for both, so the jobs of one card go first, two at a time;
  - the runs of the older versions stay in the history at the end of the document;
  - Qwen3.5-9B bf16: its held-out on 2.0.148, running, was stopped at 21 / 24 (obsolete code); its whole run on
    2.0.167 is in the queue.
- "model dir" = `-Dtde.assistantModelDir=$HOME/3Denlive/Models/<folder>`: the id gives the precision and the memory
  the selector checks, the folder gives the files.
- Each image path was checked on the GPU with a real screenshot of the application before the runs:
  - decisions with the image;
  - a batch of two;
  - a generation;
  - alone, in a batch and from the cache: the same texts, the decisions within 0.002 (0.012 for SmolVLM2).

## Results

Made by `real/report.py` from the results of the runs, updated while the queue runs (`report.py --watch`): do not edit
between the markers.
- This table: the latest results of each model whose decisions are read in the way of Jevify (the probabilities of
  the allowed answers in one pass of the model: transformers, llama.cpp), one row per model:
  - each bench from the latest version of the code that ran it whole, else the latest that ran a part of it;
  - "Code tested" = that version; several versions = each with its benches (help was not run again on every
    version);
  - the first campaign (the runs without a version in their tag) = 2.0.148: the cases its fix changes run again on
    it, the others on 2.0.147;
  - "Status": "done", or what a newer run of the model still runs or waits for in the queue (its version first);
  - best first (plans exact, then actions right, held-out, help), then the models run in part, then those still
    waiting in the queue, in its order.
- Every run of every version of the code: [History of the results](#history-of-the-results-every-run-every-version-of-the-code),
  at the end of the document.
- The models whose decisions cannot be read so (a model of an API without logprobs: Mistral Small 4) are in a table of
  their own, below the first:
  [Models whose decisions are drawn](#models-whose-decisions-are-drawn-not-ranked-with-the-others).
- "Help: all three" = routed as help, the expected section found and the answer saying the expected words.
- "To do kept" = requests to do written as questions, done and not taken for help.
- "s a request": from the request sent to the end of the work of the assistant; the start of the application and the
  loading of the model are not counted.
- "Quantization": how the weights are stored, whatever the name of the row:
  - "none: bf16" = the weights of the model as published, 16 bits;
  - "4 bits nf4" = quantized at the loading by bitsandbytes (the same files as bf16); vision encoder and output layer
    kept in bf16;
  - GGUF (llama.cpp) = a file quantized beforehand; "bits a weight" = the bytes of its tensors x 8 / its weights, read
    from the header of the file (the mix of types of each file in its section); its vision encoder (`mmproj`) apart,
    in bf16.
  - "API (cloud)": the weights served by the API, their precision not known.
- "GPU memory needed, GB (observed)": the most the model took on its cards during its runs, all its cards together
  (GiB): the highest of the peak it reports itself (torch: memory reserved; llama.cpp: memory of its server, "AI GPU
  memory peak" of the application) and of the memory used on its cards (nvidia-smi every 2 s, the CUDA contexts
  included; not for the first jobs of Qwen3-VL-4B 4 bits, made before the sampling). Each section gives both.
  - The context counts: the screenshot of each turn, up to 16000 tokens a request with transformers; llama.cpp
    reserves its whole context of 32768 tokens at the start (about 4.8 GB of keys / values for Qwen3-VL-4B): a GGUF of
    the 4B in 2 bits needs more than the 4B in 4 bits of bitsandbytes.

<!-- latest:begin -->
| Model | Code tested | Quantization | Cards | Plans exact / 117 | Actions right / 117 | Held-out / 24 | Help: all three / 24 | To do kept / 8 | s a request (plans, held-out) | s a help request | GPU memory needed, GB (observed) | Errors / timeouts | Status |
|---|---|---|---|---|---|---|---|---|---|---|---|---|---|
| [Qwen3-VL-4B-Instruct, 4 bits](#qwen3-vl-4b-instruct-4-bits-20167-qwen3vl4b_4bit_v167) | 2.0.167 | 4 bits nf4 (bitsandbytes, double quantization); vision and output layer bf16 | 1 | 108 / 117 | 109 / 117 | 24 / 24 | 24 / 24 | 8 / 8 | 25.3 | 10.5 | 4.5 | 0 / 0 | done |
| [Ternary Bonsai 2.5 27B, Q2_0 GGUF (llama.cpp)](#ternary-bonsai-25-27b-q2_0-gguf-llamacpp-20163-bonsai27b_q2_v163) | 2.0.163 (plans, held-out), 2.0.151 (help) | GGUF Q2_0 (llama.cpp), ternary weights (-1, 0, 1), 2.28 bits a weight; vision bf16 | 1 | 103 / 117 | 105 / 117 | 23 / 24 | 24 / 24 | 8 / 8 | 47.3 | 18.9 | 10.7 | 0 / 0 | 2.0.167: waiting |
| [Gemma 4 E4B-it, bf16](#gemma-4-e4b-it-bf16-20163-gemma4e4b_bf16_v163) | 2.0.163 (plans, held-out), 2.0.148 (help) | none: bf16 | 2 | 103 / 117 | 105 / 117 | 23 / 24 | 23 / 24 | 8 / 8 | 35.2 | 15.5 | 19.0 | 0 / 0 | 2.0.167: waiting |
| [Qwen3-VL-4B-Instruct, bf16](#qwen3-vl-4b-instruct-bf16-qwen3vl4b_bf16) | 2.0.148 | none: bf16 | 2 | 99 / 117 | 100 / 117 | 21 / 24 | 24 / 24 | 8 / 8 | 27.8 | 11.6 | 9.9 | 0 / 0 | 2.0.167: waiting |
| [Qwen3.5-4B, 4 bits](#qwen35-4b-4-bits-20167-qwen35_4b_4bit_v167) | 2.0.167 | 4 bits nf4 (bitsandbytes, double quantization); vision and output layer bf16 | 1 | 98 / 117 | 100 / 117 | 21 / 24 | — | — | 31.5 | — | 4.4 | 0 / 0 | 2.0.167: help waiting |
| [Gemma 4 E4B-it, 4 bits](#gemma-4-e4b-it-4-bits-gemma4e4b_4bit) | 2.0.148 | 4 bits nf4 (bitsandbytes, double quantization); vision and output layer bf16 | 1 | 97 / 117 | 100 / 117 | 23 / 24 | 24 / 24 | 8 / 8 | 32.1 | 13.0 | 10.4 | 0 / 0 | 2.0.167: waiting |
| [Qwen3-VL-4B-Instruct, Q4_K_M GGUF (llama.cpp)](#qwen3-vl-4b-instruct-q4_k_m-gguf-llamacpp-qwen3vl4b_q4_gguf) | 2.0.148 | GGUF Q4_K_M (llama.cpp), 4.95 bits a weight; vision bf16 | 1 | 96 / 117 | 99 / 117 | 22 / 24 | 24 / 24 | 7 / 8 | 30.1 | 7.7 | 8.5 | 0 / 0 | 2.0.167: waiting |
| [Qwen3.5-4B, bf16](#qwen35-4b-bf16-qwen35_4b_bf16) | 2.0.148 | none: bf16 | 2 | 93 / 117 | 100 / 117 | 21 / 24 | 24 / 24 | 8 / 8 | 31.2 | 13.8 | 9.9 | 0 / 0 | 2.0.167: waiting |
| [Qwen3-VL-2B-Instruct, bf16](#qwen3-vl-2b-instruct-bf16-20167-qwen3vl2b_bf16_v167) | 2.0.167 | none: bf16 | 1 | 92 / 117 | 99 / 117 | 22 / 24 | 24 / 24 | 4 / 8 | 23.0 | 7.3 | 4.9 | 0 / 0 | done |
| [Qwen3.5-9B, bf16](#qwen35-9b-bf16-qwen35_9b_bf16) | 2.0.148 | none: bf16 | 2 | 92 / 117 | 96 / 117 | 21 / 21 run | 24 / 24 | 8 / 8 | 129.2 | 53.6 | 19.1 | 0 / 9 | 2.0.167: waiting |
| [Qwen3-VL-2B-Instruct, 4 bits](#qwen3-vl-2b-instruct-4-bits-20167-qwen3vl2b_4bit_v167) | 2.0.167 | 4 bits nf4 (bitsandbytes, double quantization); vision and output layer bf16 | 1 | 91 / 117 | 99 / 117 | 22 / 24 | 23 / 24 | 4 / 8 | 22.3 | 7.3 | 2.8 | 0 / 0 | 2.0.168: waiting |
| [Gemma 4 E2B-it, bf16](#gemma-4-e2b-it-bf16-20167-gemma4e2b_bf16_v167) | 2.0.167 | none: bf16 | 1 | 89 / 117 | 95 / 117 | 23 / 24 | 23 / 24 | 8 / 8 | 28.9 | 11.1 | 10.4 | 0 / 0 | done |
| [Gemma 4 E2B-it, 4 bits](#gemma-4-e2b-it-4-bits-20167-gemma4e2b_4bit_v167) | 2.0.167 | 4 bits nf4 (bitsandbytes, double quantization); vision and output layer bf16 | 1 | 89 / 117 | 93 / 117 | 21 / 24 | 23 / 24 | 8 / 8 | 29.5 | 12.2 | 7.8 | 0 / 0 | done |
| [Qwen3-VL-4B-Instruct, UD-Q2_K_XL GGUF (llama.cpp)](#qwen3-vl-4b-instruct-ud-q2_k_xl-gguf-llamacpp-qwen3vl4b_q2_gguf) | 2.0.148 | GGUF UD-Q2_K_XL (llama.cpp), 3.36 bits a weight; vision bf16 | 1 | 87 / 117 | 95 / 117 | 21 / 24 | 16 / 24 | 8 / 8 | 34.8 | 9.4 | 7.7 | 0 / 1 | 2.0.167: waiting |
| [Qwen3-VL-8B-Instruct, 4 bits](#qwen3-vl-8b-instruct-4-bits-qwen3vl8b_4bit) | 2.0.148 | 4 bits nf4 (bitsandbytes, double quantization); vision and output layer bf16 | 1 | 87 / 117 | 87 / 117 | 22 / 24 | 24 / 24 | 8 / 8 | 34.0 | 31.6 | 8.0 | 0 / 2 | 2.0.167: waiting |
| [Qwen3-VL-8B-Instruct, UD-Q2_K_XL GGUF (llama.cpp)](#qwen3-vl-8b-instruct-ud-q2_k_xl-gguf-llamacpp-qwen3vl8b_q2_gguf) | 2.0.148 | GGUF UD-Q2_K_XL (llama.cpp), 3.41 bits a weight; vision bf16 | 1 | 84 / 117 | 88 / 117 | 23 / 24 | 23 / 24 | 6 / 8 | 29.7 | 8.8 | 9.6 | 0 / 1 | 2.0.167: waiting |
| [Qwen3.5-2B, bf16](#qwen35-2b-bf16-20167-qwen35_2b_bf16_v167) | 2.0.167 | none: bf16 | 1 | 72 / 117 | 79 / 117 | 15 / 24 | 23 / 24 | 7 / 8 | 35.4 | 11.4 | 4.8 | 0 / 0 | done |
| [Qwen3.5-0.8B, bf16](#qwen35-08b-bf16-20167-qwen35_08b_bf16_v167) | 2.0.167 | none: bf16 | 1 | 39 / 117 | 46 / 117 | 9 / 24 | 18 / 24 | 1 / 8 | 34.0 | 8.1 | 2.2 | 0 / 0 | done |
| [SmolVLM2-2.2B-Instruct, bf16](#smolvlm2-22b-instruct-bf16-20167-smolvlm2_2b_v167) | 2.0.167 | none: bf16 | 1 | 13 / 117 | 15 / 117 | 3 / 24 | 16 / 24 | 4 / 8 | 53.6 | 21.3 | 5.5 | 0 / 0 | done |
| [SmolVLM2-500M-Video-Instruct, bf16](#smolvlm2-500m-video-instruct-bf16-20167-smolvlm2_500m_v167) | 2.0.167 | none: bf16 | 1 | 3 / 117 | 3 / 117 | 0 / 24 | 4 / 24 | 3 / 8 | 55.4 | 45.6 | 1.7 | 0 / 0 | done |
| [SmolVLM2-256M-Video-Instruct, bf16](#smolvlm2-256m-video-instruct-bf16-20167-smolvlm2_256m_v167) | 2.0.167 | none: bf16 | 1 | 1 / 117 | 1 / 117 | 0 / 24 | 4 / 24 | 0 / 8 | 30.5 | 16.8 | 1.2 | 0 / 0 | done |
| Molmo3-4B, 4 bits | — | 4 bits nf4 (bitsandbytes, double quantization); vision and output layer bf16 | 1 | — | — | — | — | — | — | — | — | 0 / 0 | 2.0.167: waiting |
| Qwen3.5-9B, 4 bits | — | 4 bits nf4 (bitsandbytes, double quantization); vision and output layer bf16 | 1 | — | — | — | — | — | — | — | — | 0 / 0 | 2.0.167: waiting |
| Molmo3-4B, bf16 | — | none: bf16 | 2 | — | — | — | — | — | — | — | — | 0 / 0 | 2.0.167: waiting |
| Olala 1.0 mini, bf16 | — | none: bf16 | 2 | — | — | — | — | — | — | — | — | 0 / 0 | 2.0.167: waiting |

_Updated 2026-12-14 16:59._
<!-- latest:end -->

### Models whose decisions are drawn (not ranked with the others)

Made by `real/report.py` as the table above (the latest results of each model, the version of the code they come
from; all its runs in the [history](#history-of-the-results-every-run-every-version-of-the-code)), for the entries with
`"readout": "drawn"` in `real/references.json` / `real/jobs.json` (`"readoutText"` = how a decision is read): do not
edit between the markers.
- Why apart: the API gives no probability of the answers (Mistral: "Logprobs are not enabled for this model"), so a
  decision cannot be read in one pass:
  - each order of the options: 2 calls x 10 draws at the temperature of the readout of the local models; the
    probability = the part of the draws among the allowed answers (steps of 0.05 a order, 0.025 for a choice asked in
    both orders);
  - noise of the draws: about ±0.10 for a yes / no at 0.75 (20 draws), ±0.07 for a pair "a question and its contrary",
    ±0.08 for a choice at 0.5 asked in both orders; the same prompt does not give the same draws;
  - the thresholds of the orchestrator (`END_P` 0.85, `DONE_BEFORE_P` 0.75, `TIE_P` 0.6...) were set on probabilities
    read from the logits: near them a drawn decision falls on either side from one run to the next;
  - no grammar: its executor lines are checked and drawn again when not allowed;
  - so its counts are not comparable with those of the table above; a case gained or lost between two versions is
    judged by the rules fired in its log, not by its pass / fail.
- Mistral Small 4 (`mistral-small-2603`): a model of the API of Mistral (cloud, not a model for the machines of the
  users), run on the same cases, the same sandbox and the same code (2.0.165), to see how far a much larger model goes
  with this orchestrator:
  - no card: the sandbox keeps no network; a relay outside it (`real/api_proxy.py`) holds the key and reaches the API
    only;
  - "s a request" includes the network (a decision 0.7 to 1.6 s).
- Columns: "Served by" = what is known of the model; "How a decision is read"; the others as in the table above (no
  card, no GPU memory).

<!-- results-drawn:begin -->
| Model | Code tested | Served by | How a decision is read | Plans exact / 117 | Actions right / 117 | Held-out / 24 | Help: all three / 24 | To do kept / 8 | s a request (plans, held-out) | s a help request | Errors / timeouts | Status |
|---|---|---|---|---|---|---|---|---|---|---|---|---|
| [Mistral Small 4 (API), mistral-small-2603](#mistral-small-4-api-mistral-small-2603-mistral_small4) | 2.0.165 | Mistral Small 4 (mistral-small-2603) served by the API of Mistral, precision of the server not known | drawn: the API gives no logprobs; each order 2 calls x 10 draws at the temperature of the readout, the probability = the part of the draws (steps of 0.05) | 88 / 117 | 93 / 117 | 22 / 24 | 24 / 24 | 8 / 8 | 35.5 | 8.4 | 0 / 0 | 2.0.167: a subset of the plans: the 48 cases of several tasks and the failures of 2.0.165 (build made before the last fix of 2.0.167, a file already in the library) |
<!-- results-drawn:end -->

### Models optimized by a LoRA adapter (apart)

Made by `real/report.py` as the tables above, for the entries of `real/jobs.json` with `"lora"` (do not edit between
the markers): a model with an adapter trained on the closed decisions of the orchestrator (Jevify format), compared
with the SAME model without adapter on the SAME code ("Compared with"; "Gain" = on the cases both ran: the difference,
the counts without -> with, the cases gained and lost).
- Data (`assistant_train_data/`, gitignored; `tools/assistant_bench/lora/make_dataset.py`): every decision logged by
  the real benches (state, question, options, screenshot of the window), its expected probabilities averaged over the
  teachers (Qwen3-VL-4B 4 bits and bf16, Gemma 4 E4B, Bonsai 2.5 27B, Qwen3-VL-8B...: each in both orders of the
  options, the cases it failed weighted half), the decisions no teacher answered (the states only the smaller models
  reach) scored offline by Qwen3-VL-4B 4 bits through `assistant_chat.py` itself (`lora/score_teacher.py`).
- Training (`lora/train_lora.py`): LoRA on every linear layer (language model and vision encoder, rank 16), base model
  frozen in 4 bits, soft cross entropy against the expected probabilities of the allowed answers (the readout of the
  application: logits of the answer tokens / its temperature), each choice in both orders, linear warm-up over 50 % of
  the steps then cosine.
- No leak: the cases of the plans are cut into 3 folds (by category, round robin); a case of the plans is run with the
  adapter trained WITHOUT its fold; the held-out and the help are never trained on (adapter of the three folds).
- Use of the adapter (`-Dtde.assistantLora=<dir>`, `-Dtde.assistantLoraMode=decide|arbitrate`): "always" = every
  decision by the adapter (the generations: split, executor, answers, by the base model); "arbitration" = the base model
  decides, a decision it is not sure of (its two orders disagree, or the mean below the threshold) asked again with the
  adapter.

<!-- results-lora:begin -->
| Model | Code tested | Use of the adapter | Adapter trained on | Compared with (no adapter) | Cards | Plans exact / 117 | Gain on the plans | Actions right / 117 | Held-out / 24 | Gain on the held-out | Help: all three / 24 | To do kept / 8 | s a request (plans, held-out) | s a help request | GPU memory needed, GB (observed) | Errors / timeouts | Status |
|---|---|---|---|---|---|---|---|---|---|---|---|---|---|---|---|---|---|
| Qwen3-VL-2B-Instruct + LoRA, 4 bits, LoRA always | — | always: every decision by the adapter | the closed decisions of the real benches 2.0.148 to 2.0.167 (expected probabilities of the teachers: Qwen3-VL-4B 4 bits / bf16, Gemma 4 E4B, Bonsai 2.5 27B, Qwen3-VL-8B 4 bits; the states of the small models scored by Qwen3-VL-4B 4 bits), r 16 on every linear layer, warm-up 50 %; a case of the plans with the adapter trained without its fold | [qwen3vl2b_4bit_v168](#qwen3-vl-2b-instruct-4-bits-20168-qwen3vl2b_4bit_v168) | 1 | — | — | — | — | — | — | — | — | — | — | 0 / 0 | 2.0.168: waiting |
| Qwen3-VL-2B-Instruct + LoRA, 4 bits, LoRA arbitration | — | arbitration: the base model, the adapter only where the base is not sure | the closed decisions of the real benches 2.0.148 to 2.0.167 (expected probabilities of the teachers: Qwen3-VL-4B 4 bits / bf16, Gemma 4 E4B, Bonsai 2.5 27B, Qwen3-VL-8B 4 bits; the states of the small models scored by Qwen3-VL-4B 4 bits), r 16 on every linear layer, warm-up 50 %; a case of the plans with the adapter trained without its fold | [qwen3vl2b_4bit_v168](#qwen3-vl-2b-instruct-4-bits-20168-qwen3vl2b_4bit_v168) | 1 | — | — | — | — | — | — | — | — | — | — | 0 / 0 | 2.0.168: waiting |
<!-- results-lora:end -->

#### Preparation of the adapters (jobs of the queue, apart from the benches)

Made by `real/report.py` (do not edit between the markers). The jobs of commands of `real/jobs.json` (`"bench": "cmd"`,
`lora/pipeline.sh`: no model measured, they hold their cards like a bench), then the trainings they made
(`assistant_train_data/adapters/`): the trials of `lora/sweep.py` (`sweep/lr<rate>_ep<passes>[_n<samples>]`; `_decisions`
= trained on the teachers as they are instead of the ideal targets, measured on the same samples) and the final adapters
the LoRA benches use (`final/fold<k>`: trained without the fold k of the plans; `foldnone`: on every fold, for the
held-out and the help).
- Right on the validation: the clear decisions of the validation fold, the answer of the mean of both orders against the
  target learned, the model alone -> with the adapter.
- Right against the truth: the decisions whose answer the plan expected by the bench implies (`lora/truth.py`), whatever
  the targets learned (their count in parentheses).
- Best arbitration: the model alone where it is sure, the adapter elsewhere, at the best threshold measured.

<!-- lora-jobs:begin -->
| Job | Steps | Cards | Started | Ended | Duration | Status |
|---|---|---|---|---|---|---|
| lora_teacher_v168 | decisions without teacher scored by Qwen3-VL-4B 4 bits | 1 | 11:07:02 | 11:53:02 | 46 min | done |
| lora_smoke_v168 | data made again, ideal targets; short training (64 samples) | 1 | 11:53:02 | 11:58:32 | 6 min | done |
| lora_prep_v168 | trials (learning rate, duration, raw teachers compared), then the final adapters | 2 | 12:25:52 | — | 4.6 h | running on cards 0, 1 |

| Training | Targets learned | Learning rate | Passes | Training samples | Steps | Validation samples | Right on the validation, alone -> adapter | Right against the truth, alone -> adapter | Best arbitration (threshold) | Status |
|---|---|---|---|---|---|---|---|---|---|---|
| sweep/lr0.0001_ep1_n2400 | decisions_ideal | 0.0001 | 1.00 | 2400 | 150 / 150 | 1500 | 82.6 % -> 90.4 % | 89.1 % -> 95.8 % (311) | 90.4 % (0.99) | done |
| sweep/lr0.0002_ep1_n2400 | decisions_ideal | 0.0002 | 1.00 | 2400 | 150 / 150 | 1500 | 82.6 % -> 88.0 % | 89.1 % -> 93.6 % (311) | 88.5 % (0.9) | done |
| sweep/lr0.0004_ep1_n2400 | decisions_ideal | 0.0004 | 1.00 | 2400 | 150 / 150 | 1500 | 82.6 % -> 87.8 % | 89.1 % -> 92.6 % (311) | 88.4 % (0.9) | done |
| sweep/lr5e-05_ep1_n2400 | decisions_ideal | 5e-05 | 1.00 | 2400 | 150 / 150 | 1500 | 82.6 % -> 90.5 % | 89.1 % -> 98.1 % (311) | 90.5 % (0.95) | done |
| sweep/lr2.5e-05_ep1_n2400 | decisions_ideal | 2.5e-05 | 1.00 | 2400 | 150 / 150 | 1500 | 82.6 % -> 88.8 % | 89.1 % -> 97.8 % (311) | 88.9 % (0.95) | done |
| sweep/lr5e-05_ep1 | decisions_ideal | 5e-05 | 1.00 | 8177 | 61 / 512 | 1500 | — | — | — | running (138 min left) |
| sweep/lr5e-05_ep0.5 | decisions_ideal | 5e-05 | 0.50 | 8177 | 71 / 256 | 1500 | — | — | — | running (56 min left) |
<!-- lora-jobs:end -->

## What the benches favor, and what would help the other models

The assistant was tuned on the outputs of the Qwen3-VL-4B in 4 bits. Measured on the logs of the real runs (the 4B
4 bits as reference; the 4B bf16, Bonsai, Gemma 4 E4B bf16), with scripts reading the decisions and the splits of
`log/real/<tag>/<bench>/<case>.Assistant.log`.

1. The expected plans have the shape of the plans of the 4B:
   - the bench compares the steps, not the project at the end: a model that makes the right project by another way is
     counted wrong. Bonsai: d08 (the 3D title built, then put on V1 by a second task), j01 / j02 (the 3D clip at
     19-24 s with its fades, by four tasks), m06, x06, x18, x19: about 103 / 117 right projects against 94 plans;
   - to do: an expected project per case (lines, clips, times, fades, effects and their values), the steps as a second
     criterion. The state the assistant reads lacks the values of the effects of the clips not selected: the bench
     needs a complete state at the end.
   - Expectations seen wrong (kept for the campaign, to regrade all the results together):
     - x15 / x19 ("import the (main) video clip of the project Demos/Remix") expect the executor; the code resolves the
       import since 2.0.136, and the right file is the remix the montage of the project uses (validated by the user):
       Gemma imports it in both, Bonsai in x19, the others take the original .webm;
     - x06 ("... and convert it to 3D") expects the executor; the code adds `add_processor name=Depthmap` (Gemma,
       Bonsai).
2. The decisions: the thresholds of the planner (`END_P` 0.85, `ONLINE_P` 0.6, `MIN_ACTION_P` 0.35, `ASPECT_P` 0.7,
   `CONTINUATION_P` 0.4 / 0.1, `MOVED_PLACED_P` 0.3, a temperature of 1.3 on the yes / no) were set on the Qwen3-VL.

   | Model (plans) | Choices: mean highest probability, part at 0.99 or more | Yes / no: the same | Answer changed by the order of the options |
   |---|---|---|---|
   | Qwen3-VL-4B 4 bits | 0.977, 85 % | 0.958, 69 % | 10 % |
   | Qwen3-VL-4B bf16 | 0.983, 89 % | 0.951, 41 % | 5 % |
   | Bonsai 27B Q2 | 0.935, 35 % | 0.786, 1 % | 2 % |
   | Gemma 4 E4B bf16 | 0.982, 90 % | 0.929, 23 % | 6 % |

   - The same decisions (same case, question, state and options), against the 4B 4 bits: the same answer 93 to 96 %;
     the log-odds of the answer of the 4B, model / 4B: Bonsai 0.24 (yes / no) and 0.43 (choices), Gemma 0.72 / 1.14,
     bf16 0.79 / 1.15. Bonsai is as right but 2 to 4 times less sure.
   - The softness is the model's: the Q4_K_M of the Qwen3-VL-4B through the same llama.cpp path gives 0.99999 where
     Bonsai gives 0.94 (the probabilities read before sampling).
   - Simulated: each model calibrated to the scale of the 4B (its log-odds multiplied by the inverse of these ratios)
     changes the outcome of a threshold in one case only (Bonsai e06: "removed completely" at exactly 0.85 for
     `END_P` 0.85, the saturation set to -500 instead of -10000). A calibration per model is cheap (a fixed set of
     decisions measured once) but gains little.
3. The split of the request: the main cause of the failures of the other models.
   - Bonsai cuts 13 requests finer than the 4B (the bf16: 5); 7 of them failed where the 4B passed.
   - Its tasks are not wrong ("make the beach colder | make the beach bluer", "create a new line | put Forest.mp4 on
     the new line above everything"); the planner handles badly a task that a task before has already done:
     - n02 / n03: the second task, the clip already placed on the new line, became a move; the choice of its line had
       "same" (unnamed) for the line where it was, and the clip went to V1;
     - m02: "set the video to side-by-side" after an import already side by side, given to the executor, which failed;
     - e09: "bluer" after "colder", given to the executor;
     - d11 (2.0.148): "a gold sphere on a marble column" in three tasks; the first built both, the third added a
       Placer, refused on a 3D model.
   - The 4B bf16 split e09 the same way, and the request undid its own work:
     - the graph links both words to the same node (less of the setting ColorTemperature_kelvin);
     - the choice "the same thing as the task before / more" said "more" (0.99);
     - the action was decided again without the action before (`ACTION DECIDED AGAIN`); the best action left was
       "undo" (0.93), which removed the effect of the first task;
     - the chat said "Done".
   - Done in 2.0.149, measured with 2.0.151 (tags `_v151`):
     - before a task after another, "Do the steps already done do this task as asked?" and its contrary on the
       results of the tasks before (`doneBefore()`, at least 0.75): done, not done a second time;
     - the code says "the same" when the steps and the acting nodes of the graph of the two tasks are the same (same
       setting, same direction), without asking the model;
     - an action decided again never takes `undo` / `delete_clip` unless the words of the task name it (graph).
   - Done in 2.0.150: each line offered to a move by its name and its place ("V4: the top one, above all the others,
     where the clip is now"), not "same".
   - Still to do: a task with no acting word of its own (graph) joined to its neighbor.
4. Run to run: a choice near a tie flips between two runs of the same model (the screenshot differs in details).
   - e01 of the 4B 4 bits, "Rends la plage un peu plus lumineuse": the split wrote "make the plage brighter", and
     "Which clip must be changed?" gave Beach.mp4 0.881 when it is listed after Color, Color 0.905 when it is listed
     after Beach.mp4, averaged Color 0.512 (right on 2.0.147, wrong on 2.0.148).
   - The graph did not help: it links the medias by their names ("Beach"), not by a translation ("plage").
   - Done in 2.0.149, measured with 2.0.151 (tags `_v151`): a choice of a clip whose average stays near a tie (best under 0.6) asked again
     per candidate, a yes and its contrary ("Does the task speak about the clip Beach.mp4?"), which does not depend
     on the order of a list (`bestUntied()`).
   - Still to do: a clip or a media named by the words of the request, chosen by the code as a color named
     (`colorNamed()`); it needs the names of the medias in the languages of the user.
5. "One video per eye" (m14) fails for every model:
   - `add_media layout=left_right` types only the path of the left view; the chooser of the right view stays open;
   - the split makes two tasks (one per eye), and the second fails on the chooser left open.
   - The layout choice gave "parallel" to left.mp4 (0.59 left_right in one order, 0.01 in the other).
   - Done in 2.0.149, measured with 2.0.151 (tags `_v151`):
     - `add_media layout=left_right path=<left> right=<right>` types both files; its own card; the planner gives
       both files, and a file the request already imported is not imported again (the task of the other eye);
     - a layout named by the words ("one per eye", "SBS", "side by side", "vídeo cruzado"; `vocabulary.md`) is
       chosen by the code, without a decision.
6. Not a model at all: on 2.0.147 every `set_value` failed in the real application (see Method), and "undo" had nothing
   to undo in a project just opened (p07 / p08 now have a change made before the request).
7. The action the words name, against the choice of the model (Gemma 4 E4B bf16, Bonsai):
   - Gemma chose `clip_time` 0.995 for "cut the clip from the beach at 5 seconds" with the fact "Coupe = Cut at position
     -> action cut_clip" in its prompt (t03, t04, x07); Bonsai the same for t04; three models `add_color_clip` or
     `other` for "create a project named Praia" (x09: the graph says `new_project` = `save_project`).
   - The graph alone is not to be followed: tasks whose words name ONE action and whose model chose another, four
     models: 37; 6 of them by words of another task of the request (left out); of the 31 others, the action of the
     graph right in 11, that of the model in 18 ("move the logo towards the viewer" = move_clip for the graph,
     edit_3d for the model, right; "place the voice in the timeline" = the Placer), neither in 2.
   - Done in 2.0.150 (measured with 2.0.151), an experiment: a duel between the two actions (both orders, the same context), its probabilities
     replace theirs before the assignment of the actions (`duelWithGraph()`, "ACTION DUEL WITH THE GRAPH"). It gains
     only if a choice between two options is better than among all (about 20); it may also lose the cases where the
     model was right: to judge on the logs of the `_v151` tags, case by case.
8. An import and its placement in one task: "Aggiungi il video X e mettilo nella timeline" is split into ONE line
   ("add the video X to the timeline"), planned as the import alone by the four models (m06).
   - Done in 2.0.150: after an import, "only add it" / "add it AND put it on the time lines" (the choice made for a
     3D model, `wantsOnLines()`; none when a later task places it), then the steps of the placement (`alsoOnLines()`).
9. The material of a 3D object (Gemma, d06 "un titre 3D Bonjour en rouge"): the model wrote `texture=color,red`; the
   words were looked for inside the names of the textures, "red" found in "Colo**red** terrazzo".
   - Done in 2.0.150: whole words only (`hasWord()`), then a color of the palette among the words = that color.
10. Not a defect of the batches (believed one in 2.0.151, withdrawn in 2.0.152): the duel of the 4B 4 bits gave exactly
   the same probabilities by position in both orders (0.963 for the second option). On 2.0.151 it came again (p01,
   j05), and the two orders asked again ONE BY ONE, outside any batch, gave again the same probabilities by position
   (p01: 0.0293 / 0.9707 in both orders, to the last digit). The model answers the letter of a position whatever the
   options, and its bf16 logits (steps of 0.125 near 20, 0.25 near 40) round both gaps to the same value (0.963 = a gap
   of 3.25, 0.9933 = 5.0): the average of both orders, 0.5 / 0.5, says "it does not know", as meant. The changes of
   2.0.151 are removed; the 2.0.150 runs (`log/real/_aborted_2.0.150`) were stopped for nothing.
11. Results of 2.0.151 (2.0.149 to 2.0.151 together), plans on the real application, against 2.0.148:
   - Qwen3-VL-4B 4 bits 98 / 117 (96): gained e01, m14 (one file per eye), p01 (a tie of the duel, the assignment then
     gave the color clip to the other task); lost e24: the split wrote "open the beach video" for "Torna o vídeo da
     praia mais vivo, cores mais vivas" (the example 'Ouvre Demo7...' of the split copied), the duel processor 0.518 /
     open_project 0.482, and the assignment gave that task the opening.
   - Bonsai 98 / 117 (93): e06, e09, m02, m14, n02 gained, none lost; as many as the 4B 4 bits. Its n03: "Add Statue on
     a new line below all the others" cut into the new line, then "add Statue on the new line" taken as a move of the
     clip already there, to V3 (0.66: the options did not say which line was the new one; its "done by the tasks
     before" 0.468, under 0.75). Its j01 / j02 and d08 end in the right state with other steps (counted wrong).
   - Duels: 12 (4B 6, Bonsai 6); the action of the model kept in 9: right in 7, wrong in t04 of Bonsai (the duel itself
     chose clip_time 0.663 for "Corta el vídeo de esquí a los 8 segundos", the words said cut_clip), x03 a task the split
     invented; the graph's taken in x09 of Bonsai ("add a blue background": save_project 0.501 -> add_background 0.652,
     right); a tie in p01 / e24 (the position bias of point 10).
   - m06 / x06 / x11 / m08 still wrong for the 4B: the media put on V2 when the request names no line ("mettilo nella
     timeline": V2 0.71, "none" 0.0003 in both orders).
   - Held-out: 4B 4 bits 23 / 24 (22): h14 "Taglia la musica a 6 secondi" gained by the duel (clip_time 0.81 -> cut_clip
     0.95); Bonsai 23 / 24 (the same; its h02, plan right, waited 9 min after its verification: the only timeout).
   - Done in 2.0.152: the duel only when the words of the user name the action too (`userActions(request)`, read with
     the labels of their languages; the imperatives "taglia", "corta", "schneide", "borra"... added to `vocabulary.md`);
     kept: j01, j02, t04, h14, p01 (the words of "nouveau projet" added); x09 of Bonsai lost: "fundo" is not
     added, it also means "at the back"); a line chosen only when the words name one (`lineNamed()`: on the bench, the 13
     plans with a `select_line` all name a line, the 4 others none).; the lines made by the request said in the options of a move ("the NEW line made by this request"); x09 ("Cria o
     projeto Praia com fundo azul e guarda", wrong for the four models: the save at the end took save_project, `ONCE`, and
     the creation went to the executor; the 4B then saved under the name "guarda"): the creation and the save are two uses
     of save_project, and a name is used only when the task writes it.

## Report per model

One section per model measured: its results, by category and language, its analysis (written by hand in
`real/notes/<tag>.md` once its benches have ended), and the cases not right (expected / done).

<!-- reports:begin -->
### Mistral Small 4 (API), mistral-small-2603 (mistral_small4)

- Run: id `4B`, no card (a model of an API, run outside the queue), options `-Dtde.assistantModelDir=/home/etienne/3Denlive/Models/Mistral-Small-4-API`.
- Quantization: API (cloud): Mistral Small 4 (mistral-small-2603) served by the API of Mistral, precision of the server not known.
- Decisions: drawn: the API gives no logprobs; each order 2 calls x 10 draws at the temperature of the readout, the probability = the part of the draws (steps of 0.05); in the table apart, not ranked with the models read in the way of Jevify.
- Status: reference, done.
- Loaded (log of the application): `[AI] Assistant model: mistral-small-2603 (API, relay /home/etienne/DEVTEST/3Denlive/log/real/mistral_small4/api.sock, 10 x 2 draws a decision)`.
- Plans: exact 88 / 117, actions right 93 / 117; 43.7 s a request.
  - by category: 3d 9 / 14, edit 15 / 16, effect 23 / 24, media 18 / 22, multi 5 / 22, other 8 / 9, project 10 / 10.
  - by language: DE 10 / 12, EN 22 / 30, ES 10 / 10, FR 34 / 50, IT 5 / 8, PT 7 / 7.
- Held-out: exact 22 / 24, actions right 22 / 24; 27.4 s a request.
- Help: routed 24 / 24, sections 24 / 24, answer 24 / 24, all three 24 / 24; requests to do kept 8 / 8; 8.4 s a request.
- Model loaded in 0.6 s on average (each case starts the application again).

**Analysis**

- What this row is: a model of an API, in the table apart of the models whose decisions are drawn (not ranked with
  the models read in the way of Jevify), not a model of the application.
  - Mistral Small 4 (`mistral-small-2603`), served by the API of Mistral; run on 2.0.165 (`build_real_165`), the
    same cases, sandboxes and screenshots as the local models, no card.
  - The relay `real/api_proxy.py` (outside the sandbox) holds the key.
  - Decisions drawn 2 x 10 times at the temperature of the readout: the API gives no logprob, so a probability is a
    part of 20 draws (steps of 0.05), and the same prompt does not give the same draws.
  - No grammar: a line of the executor is checked, then drawn again when wrong.
  - Its "s a request" includes the network.
- Results on 2.0.165:
  - plans: 88 / 117 exact, 93 with the right actions;
  - held-out: 22 / 24 (h11, h24);
  - help: 24 / 24 (routed, documentation, answer), requests to do kept 8 / 8, 8.4 s a question;
  - no harness error, no request stopped; 43.7 s a request on the plans, 27.4 s on the held-out.
  - The 4B 4 bits on 2.0.163, the nearest version measured: 108 / 117, 24 / 24.
- Requests of one task: nearly as good as the 4B.
  - By category (Mistral / the 4B on 2.0.163): p 10 / 10, m 12 / 14, t 13 / 13, e 23 / 24, o 7 / 8, n 5 / 5,
    c 2 / 2.
  - It passes two cases the 4B fails: t13 ("Mets la plage sur la même ligne que la couleur") and x09.
- Requests of several tasks: far worse (x 6 / 13, j 1 / 5, d 9 / 14).
  - Its split cuts finer: 184 tasks for the 117 plans against 148 for the 4B, and 52 requests in several tasks
    against 27.
    - Example: "Crée un titre 3D Bonjour en rouge" -> "create a 3D title Bonjour" / "set the color to red". The color
      was lost: the second task was decided as an auto rotation (spin 0.45 / turn 0.3 / other 0.25).
  - A later task said done by the tasks before (`doneBefore()`, `DONE_BEFORE_P` 0.75) where nothing of it was done:
    - "save the project" after a deletion 0.875 (x01, x12), after a speed 0.85 (x02);
    - "add a fade-in transition" after a brightness 0.75 (x03);
    - "create a 3D title Bonjour" after a background 0.775 (x04);
    - "place the video on the timeline" after its import 0.797 (m06);
    - "perform a 360° rotation" after an auto rotation 0.85 (d02, h11, h24).
    - The 4B gives these 0.001 to 0.5: its decisions are sharp, a part of 20 draws is not.
  - The same effect added twice for one change said in two tasks: "Rendi la spiaggia più fredda, più blu" gave two
    ColorTemperature (e09).
- What its failures taught (2.0.167, general, see CLAUDE.md):
  - `doneBefore()` is asked only when a step of the operation of the task was done before (`ACTION_STEPS`).
  - A line that only points back by a pronoun is joined to the line before (`joinReferring()`).
  - An effect a task before added is changed, not added again (`effectsNow`).
  - A file named by the name of a media of the library is not imported again.
  - Measured on Mistral, 48 cases of several tasks and failures (`mistral_small4_v167`): 22 -> 29 / 48 exact.
  - Queued on the Qwen3-VL-4B 4 bits (`qwen3vl4b_4bit_v167`, `build_real_167b`).
- Counted wrong but right, as for the other models: x15 / x19 (the remix its montage uses), x06, x11, x21.
- Cost of the runs (`log/real/mistral_small4/api_usage.jsonl`, the subset of 2.0.167 and the test case included):
  10590 calls, 11.2 M prompt tokens (3.5 M from the cache of the API), 0.41 M output tokens, no retry, no error.
  - About 32 000 to 40 000 prompt tokens a case of the plans: a screenshot of 1280 x 720 counts about 1230 tokens.

<details><summary>Plans: the 29 cases not right</summary>

- **d02** (3d, FR) « Animer le logo 3D en faisant une rotation 360° sur la durée du clip », wrong:
  - expected: `edit_3d_clip clip=Logo3D rotate=360 axis=y`
  - done: `edit_3d_model name=Logo3D spin=36 | executor[timeline]: set duration to the clip length (clip_time)`
- **d03** (3d, EN) « Make the logo do two turns during its clip », wrong:
  - expected: `edit_3d_clip clip=Logo3D rotate=720 axis=y`
  - done: `add_processor name=Placer clip=Logo3D | edit_3d_clip clip=Logo3D rotate=360 axis=y`
- **d06** (3d, FR) « Crée un titre 3D Bonjour en rouge », actions right, values wrong:
  - expected: `build_3d_model name=* add_to_timeline=false | object shape=text text=Bonjour color=Red thickness=* | ...`
  - done: `build_3d_model name=Bonjour add_to_timeline=false | object shape=text text=Bonjour thickness=0.2 position=0,0,0 | edit_3d_model name=Bonjour spin=36`
- **d10** (3d, FR) « Créer un clip 3D avec un texte "3Denlive" en alu brossé incrusté dans une planche en bois clair », wrong:
  - expected: `build_3d_model name=* add_to_timeline=false | ... | object texture=Pale planks|Light knotty pine|Light parquet|Honey wood|Pine grain | ... | object shape=text text=3Denlive thickness=* texture=Brushed aluminum | ...`
  - done: `build_3d_model name=3Denlive add_to_timeline=false | object shape=text text=3Denlive thickness=0.2 position=0,0,0 texture=Brushed aluminum | add_background color=Beige`
- **d14** (3d, FR) « Fais avancer le logo vers le spectateur au milieu du clip », wrong:
  - expected: `executor`
  - done: `executor[model3d]: move the logo forward toward the spectator (edit_3d) | executor[model3d]: position it in the middle of the clip (edit_3d)`
- **e09** (effect, IT) « Rendi la spiaggia più fredda, più blu », wrong:
  - expected: `add_processor name=ColorTemperature clip=Beach.mp4 | set_value key=ColorTemperature_kelvin value=7000..10000`
  - done: `add_processor name=ColorTemperature clip=Beach.mp4 | set_value key=ColorTemperature_kelvin value=8000 | add_processor name=ColorTemperature clip=Beach.mp4 | set_value key=ColorTemperature_kelvin value=9000`
- **j01** (multi, EN) « Add the 3D clip to V1 with a 1s fade-in overlapping the V2 clip on its fade-out, and a 1s fade-out », wrong:
  - expected: `select_line line=V1 | add_to_timeline name=3Denlive logo | type key=ClipStartTime text=00:00:19:00 | type key=ClipFadeIn text=00:00:01:00 | type key=ClipFadeOut text=00:00:01:00`
  - done: `select_line line=V1 | add_to_timeline name=3Denlive logo | type key=ClipStartTime text=00:00:00:00 | select_clip name=3Denlive logo line=V1 | type key=ClipFadeIn text=00:00:01:00 | select_clip name=3Denlive logo line=V1…`
- **j02** (multi, FR) « Ajoute le clip 3D en V1 avec un fondu d'entrée d'une seconde qui chevauche le clip de V2 pendant son fondu de sortie, et un fondu de sortie d'une seconde », wrong:
  - expected: `select_line line=V1 | add_to_timeline name=3Denlive logo | type key=ClipStartTime text=00:00:19:00 | type key=ClipFadeIn text=00:00:01:00 | type key=ClipFadeOut text=00:00:01:00`
  - done: `select_line line=V1 | add_to_timeline name=3Denlive logo | type key=ClipStartTime text=00:00:00:00 | select_clip name=3Denlive logo line=V1 | type key=ClipFadeIn text=00:00:01:00 | select_clip name=Jasmine clip.mp4 line…`
- **j03** (media, EN) « Put the 3D logo on V1 right after the video clip », actions right, values wrong:
  - expected: `select_line line=V1 | add_to_timeline name=3Denlive logo | type key=ClipStartTime text=00:00:20:00`
  - done: `select_line line=V1 | add_to_timeline name=3Denlive logo | type key=ClipStartTime text=00:00:00:00`
- **j05** (media, EN) « Add the 3D clip to V1, overlapping the end of the video by 3 seconds », actions right, values wrong:
  - expected: `select_line line=V1 | add_to_timeline name=3Denlive logo | ... | type key=ClipStartTime text=00:00:17:00`
  - done: `select_line line=V1 | add_to_timeline name=3Denlive logo | select_clip name=3Denlive logo line=V1 | type key=ClipEndTime text=00:00:03:00`
- **m06** (media, IT) « Aggiungi il video ~/Video/gara.mp4 e mettilo nella timeline », wrong:
  - expected: `add_media layout=2d path=~/Video/gara.mp4 | add_to_timeline name=gara.mp4`
  - done: `add_media layout=2d path=~/Video/gara.mp4`
- **m08** (media, FR) « Mets Forest.mp4 dans la timeline », wrong:
  - expected: `add_to_timeline name=Forest.mp4`
  - done: `executor[files,medias]: open the project containing Forest.mp4 (add_media) | add_to_timeline name=Forest.mp4`
- **o07** (other, FR) « Génère une musique d'ambiance calme », wrong:
  - expected: `executor`
  - done: `executor[ai]: generate calm ambient music (ai_generate) | executor[ai]: set duration to 3 minutes (ai_generate) | executor[render]: export the track to a file at path "C:/Music/ambient_calm.mp3 (render)`
- **t05** (edit, FR) « Fais un fondu en entrée de 2 secondes sur la plage », actions right, values wrong:
  - expected: `select_clip name=Beach.mp4 line=V2 | type key=ClipFadeIn text=00:00:02:00`
  - done: `select_clip name=Color line=V1 | type key=ClipFadeIn text=00:00:02:00`
- **x01** (multi, FR) « Supprime le clip Beach.mp4 et enregistre le projet », wrong:
  - expected: `delete_clip clip=Beach.mp4 line=V2 | save_project`
  - done: `delete_clip clip=Beach.mp4 line=V2`
- **x02** (multi, IT) « Rallenta il video della spiaggia e salva il progetto », wrong:
  - expected: `add_processor name=Speed clip=Beach.mp4 | type key=SpeedPercent text=50 | save_project`
  - done: `add_processor name=Speed clip=Beach.mp4 | type key=SpeedPercent text=50`
- **x03** (multi, DE) « Mach das Strandvideo heller und füge eine Einblendung hinzu », wrong:
  - expected: `add_processor name=BrightnessContrast clip=Beach.mp4 | set_value key=Brightness value=500..2500 | select_clip name=Beach.mp4 line=V2 | type key=ClipFadeIn text=*`
  - done: `add_processor name=BrightnessContrast clip=Beach.mp4 | set_value key=Brightness value=2000`
- **x04** (multi, FR) « Crée un projet Test avec un fond rouge et un titre 3D Bonjour », wrong:
  - expected: `save_project_as name=Test | add_background color=Red | build_3d_model name=* add_to_timeline=* | object shape=text text=Bonjour | ...`
  - done: `save_project_as name=Test | add_background color=Red`
- **x06** (multi, EN) « Add the video ~/v/dog.mp4, put it on the time lines and convert it to 3D », wrong:
  - expected: `add_media layout=2d path=~/v/dog.mp4 | add_to_timeline name=dog.mp4 | executor`
  - done: `add_media layout=2d path=~/v/dog.mp4 | executor[medias,timeline,controls]: place the video on the timeline (add_to_timeline) | add_processor name=Depthmap clip=dog.mp4`
- **x10** (multi, EN) « Make the beach warmer and a bit brighter », actions right, values wrong:
  - expected: `add_processor name=ColorTemperature clip=Beach.mp4 | set_value key=ColorTemperature_kelvin value=3500..6000 | add_processor name=BrightnessContrast clip=Beach.mp4 | set_value key=Brightness value=500..1500`
  - done: `add_processor name=ColorTemperature clip=Beach.mp4 | set_value key=ColorTemperature_kelvin value=5800 | add_processor name=BrightnessContrast clip=Beach.mp4 | set_value key=Brightness value=2000`
- **x11** (multi, FR) « Mets la voix dans la timeline et baisse son volume », wrong:
  - expected: `... | add_to_timeline name=Voice.wav | executor`
  - done: `select_line line=A1 | add_to_timeline name=Voice.wav | add_processor name=Volume clip=Voice.wav | set_value key=Gain value=5000`
- **x12** (multi, DE) « Lösche die Musik und speichere das Projekt als Demo2 », wrong:
  - expected: `delete_clip clip=Music.mp3 line=A1 | save_project_as name=Demo2`
  - done: `delete_clip clip=Music.mp3 line=A1`
- **x13** (multi, FR) « Tu as mis une planche en bois foncé. Remplace par une planche en bois clair. Déplace le clip au début de V2. », wrong:
  - expected: `executor | select_clip name=3Denlive logo line=V1 | click key=MoveClipUp | type key=ClipStartTime text=00:00:00:00`
  - done: `add_processor name=ColorTemperature clip=Color | set_value key=ColorTemperature_kelvin value=5000 | select_clip name=3Denlive logo line=V1 | click key=MoveClipUp`
- **x14** (multi, FR) « Anime l'objet 3D de manière à ce qu'il fasse un 360° sur la durée du clip. Il vient vers l'avant sans toucher les bords avant de reprendre sa position initiale… », wrong:
  - expected: `edit_3d_clip clip=3Denlive logo rotate=360 axis=y | executor`
  - done: `edit_3d_clip clip=3Denlive logo rotate=360 axis=y | executor[model3d]: move the 3D object forward without touching the edges (edit_3d) | edit_3d_model name=3Denlive logo spin=36`
- **x15** (multi, FR) « Importe le vidéo-clip du projet Demos/Remix », wrong:
  - expected: `executor[files]`
  - done: `add_media layout=2d path=Demos/Remix/Heartbeat remix.mp4`
- **x17** (multi, EN) « Find the project about the sea and open it », wrong:
  - expected: `executor[files] | executor`
  - done: `executor[files]: open the project about the sea (find_files)`
- **x18** (multi, FR) « Ajouter la statue 3D en V2 et animer le clip pour faire un 360 pendant la durée. L'objet vient vers l'avant pendant la rotation, sans toucher les bords de l'im… », wrong:
  - expected: `executor[model3d] | executor | executor`
  - done: `select_line line=V2 | add_to_timeline name=Statue | select_clip name=Statue line=V2 | type key=ClipStartTime text=00:00:00:00 | edit_3d_clip clip=Statue rotate=360 axis=y | add_processor name=Placer clip=Statue | execut…`
- **x19** (multi, EN) « Create a new project TestAssistant and import main video clip from project Demos/Remix », wrong:
  - expected: `save_project_as name=TestAssistant | executor[files]`
  - done: `save_project_as name=TestAssistant | add_media layout=2d path=Demos/Remix/Heartbeat remix.mp4`
- **x21** (multi, FR) « Ajoute le clip vidéo en V1 et limite sa durée à 15 secondes », wrong:
  - expected: `select_line line=V1 | add_to_timeline name=Heartbeat.webm | executor`
  - done: `select_line line=V1 | add_to_timeline name=Heartbeat.webm | type key=ClipStartTime text=00:00:00:00 | select_clip name=Heartbeat.webm line=V1 | type key=ClipDuration text=00:00:15:00`

</details>

<details><summary>Held-out: the 2 cases not right</summary>

- **h11** (3d, EN) « Make the logo turn once like a wheel during its clip », wrong:
  - expected: `edit_3d_clip clip=Logo3D rotate=360 axis=z`
  - done: `edit_3d_model name=Logo3D spin=36`
- **h24** (3d, FR) « Fais tourner le logo deux fois pendant son clip », wrong:
  - expected: `edit_3d_clip clip=Logo3D rotate=720 axis=y`
  - done: `edit_3d_model name=Logo3D spin=36 | executor[timeline]: set the rotation duration to the clip length (clip_time)`

</details>

### Mistral Small 4 (API), mistral-small-2603 (mistral_small4_v167)

- Run: id `4B`, no card (a model of an API, run outside the queue), options `-Dtde.assistantModelDir=/home/etienne/3Denlive/Models/Mistral-Small-4-API`.
- Quantization: API (cloud): Mistral Small 4 (mistral-small-2603) served by the API of Mistral, precision of the server not known.
- Decisions: drawn: the API gives no logprobs; each order 2 calls x 10 draws at the temperature of the readout, the probability = the part of the draws (steps of 0.05); in the table apart, not ranked with the models read in the way of Jevify.
- Status: reference, a subset of the plans: the 48 cases of several tasks and the failures of 2.0.165 (build made before the last fix of 2.0.167, a file already in the library).
- Loaded (log of the application): `[AI] Assistant model: mistral-small-2603 (API, relay /home/etienne/DEVTEST/3Denlive/log/real/mistral_small4/api.sock, 10 x 2 draws a decision)`.
- Plans (48 of 117 cases run): exact 29 / 48, actions right 31 / 48; 41.2 s a request.
  - by category: 3d 5 / 10, edit 3 / 3, effect 3 / 4, media 5 / 7, multi 10 / 21, project 3 / 3.
  - by language: DE 4 / 4, EN 6 / 16, ES 1 / 1, FR 11 / 20, IT 5 / 5, PT 2 / 2.
- Model loaded in 0.6 s on average (each case starts the application again).

**Analysis**

_Written once its three benches have ended._

<details><summary>Plans: the 19 cases not right</summary>

- **d02** (3d, FR) « Animer le logo 3D en faisant une rotation 360° sur la durée du clip », wrong:
  - expected: `edit_3d_clip clip=Logo3D rotate=360 axis=y`
  - done: `edit_3d_model name=Logo3D spin=36`
- **d03** (3d, EN) « Make the logo do two turns during its clip », actions right, values wrong:
  - expected: `edit_3d_clip clip=Logo3D rotate=720 axis=y`
  - done: `edit_3d_clip clip=Logo3D rotate=360 axis=y`
- **d10** (3d, FR) « Créer un clip 3D avec un texte "3Denlive" en alu brossé incrusté dans une planche en bois clair », wrong:
  - expected: `build_3d_model name=* add_to_timeline=false | ... | object texture=Pale planks|Light knotty pine|Light parquet|Honey wood|Pine grain | ... | object shape=text text=3Denlive thickness=* texture=Brushed aluminum | ...`
  - done: `build_3d_model name=3Denlive add_to_timeline=false | object shape=text text=3Denlive thickness=0.2 position=0,0,0 texture=Brushed aluminum | add_background color=Beige | executor[model3d]: embed the text into the wood b…`
- **d12** (3d, EN) « Make the logo turn once around itself during the clip », wrong:
  - expected: `edit_3d_clip clip=Logo3D rotate=360 axis=y`
  - done: `edit_3d_clip clip=Logo3D rotate=360 axis=y | add_processor name=Speed clip=Logo3D | type key=SpeedPercent text=50 processor=Speed`
- **d14** (3d, FR) « Fais avancer le logo vers le spectateur au milieu du clip », wrong:
  - expected: `executor`
  - done: `executor[model3d]: move the logo forward toward the viewer (edit_3d) | executor[model3d]: position the logo in the middle of the clip (edit_3d)`
- **e11** (effect, EN) « Play the beach twice as fast », wrong:
  - expected: `add_processor name=Speed clip=Beach.mp4 | type key=SpeedPercent text=200`
  - done: `executor[timeline]: play the beach video (clip_time) | add_processor name=Speed clip=Beach.mp4 | type key=SpeedPercent text=10 processor=Speed`
- **j01** (multi, EN) « Add the 3D clip to V1 with a 1s fade-in overlapping the V2 clip on its fade-out, and a 1s fade-out », wrong:
  - expected: `select_line line=V1 | add_to_timeline name=3Denlive logo | type key=ClipStartTime text=00:00:19:00 | type key=ClipFadeIn text=00:00:01:00 | type key=ClipFadeOut text=00:00:01:00`
  - done: `select_line line=V1 | add_to_timeline name=3Denlive logo | type key=ClipStartTime text=00:00:00:00 | select_clip name=3Denlive logo line=V1 | type key=ClipFadeIn text=00:00:01:00 | select_clip name=3Denlive logo line=V1…`
- **j02** (multi, FR) « Ajoute le clip 3D en V1 avec un fondu d'entrée d'une seconde qui chevauche le clip de V2 pendant son fondu de sortie, et un fondu de sortie d'une seconde », wrong:
  - expected: `select_line line=V1 | add_to_timeline name=3Denlive logo | type key=ClipStartTime text=00:00:19:00 | type key=ClipFadeIn text=00:00:01:00 | type key=ClipFadeOut text=00:00:01:00`
  - done: `select_line line=V1 | add_to_timeline name=3Denlive logo | type key=ClipStartTime text=00:00:00:00 | select_clip name=3Denlive logo line=V1 | type key=ClipFadeIn text=00:00:01:00 | select_clip name=3Denlive logo line=V1…`
- **j05** (media, EN) « Add the 3D clip to V1, overlapping the end of the video by 3 seconds », actions right, values wrong:
  - expected: `select_line line=V1 | add_to_timeline name=3Denlive logo | ... | type key=ClipStartTime text=00:00:17:00`
  - done: `select_line line=V1 | add_to_timeline name=3Denlive logo | select_clip name=3Denlive logo line=V1 | type key=ClipStartTime text=00:00:00:00 | select_clip name=3Denlive logo line=V1 | type key=ClipEndTime text=00:00:03:00`
- **n03** (media, EN) « Add Statue on a new line below all the others », wrong:
  - expected: `select_line line=V1 | add_line kind=video | move_line line=V2 direction=down | select_line line=V1 | add_to_timeline name=Statue`
  - done: `select_line line=V1 | add_line kind=video | move_line line=V2 direction=down | select_line line=V1 | add_to_timeline name=Statue | select_clip name=Statue line=V1 | click key=MoveClipUp | click key=MoveClipUp`
- **x06** (multi, EN) « Add the video ~/v/dog.mp4, put it on the time lines and convert it to 3D », wrong:
  - expected: `add_media layout=2d path=~/v/dog.mp4 | add_to_timeline name=dog.mp4 | executor`
  - done: `add_media layout=2d path=~/v/dog.mp4 | executor[medias,timeline]: place the video on the timeline (add_to_timeline)`
- **x10** (multi, EN) « Make the beach warmer and a bit brighter », wrong:
  - expected: `add_processor name=ColorTemperature clip=Beach.mp4 | set_value key=ColorTemperature_kelvin value=3500..6000 | add_processor name=BrightnessContrast clip=Beach.mp4 | set_value key=Brightness value=500..1500`
  - done: `add_processor name=ColorTemperature clip=Beach.mp4 | set_value key=ColorTemperature_kelvin value=5800 processor=ColorTemperature`
- **x11** (multi, FR) « Mets la voix dans la timeline et baisse son volume », wrong:
  - expected: `... | add_to_timeline name=Voice.wav | executor`
  - done: `select_line line=A1 | add_to_timeline name=Voice.wav | add_processor name=Volume clip=Voice.wav | set_value key=Gain value=5000 processor=Volume`
- **x13** (multi, FR) « Tu as mis une planche en bois foncé. Remplace par une planche en bois clair. Déplace le clip au début de V2. », wrong:
  - expected: `executor | select_clip name=3Denlive logo line=V1 | click key=MoveClipUp | type key=ClipStartTime text=00:00:00:00`
  - done: `add_processor name=ColorTemperature clip=Color | set_value key=ColorTemperature_kelvin value=5000 processor=ColorTemperature | select_clip name=Color line=V1 | click key=MoveClipUp`
- **x14** (multi, FR) « Anime l'objet 3D de manière à ce qu'il fasse un 360° sur la durée du clip. Il vient vers l'avant sans toucher les bords avant de reprendre sa position initiale… », wrong:
  - expected: `edit_3d_clip clip=3Denlive logo rotate=360 axis=y | executor`
  - done: `edit_3d_clip clip=3Denlive logo rotate=360 axis=y`
- **x17** (multi, EN) « Find the project about the sea and open it », wrong:
  - expected: `executor[files] | executor`
  - done: `executor[files]: open the project about the sea (find_files)`
- **x18** (multi, FR) « Ajouter la statue 3D en V2 et animer le clip pour faire un 360 pendant la durée. L'objet vient vers l'avant pendant la rotation, sans toucher les bords de l'im… », wrong:
  - expected: `executor[model3d] | executor | executor`
  - done: `select_line line=V2 | add_to_timeline name=Statue | select_clip name=Statue line=V2 | type key=ClipStartTime text=00:00:00:00 | edit_3d_clip clip=Statue rotate=360 axis=y`
- **x19** (multi, EN) « Create a new project TestAssistant and import main video clip from project Demos/Remix », wrong:
  - expected: `save_project_as name=TestAssistant | executor[files]`
  - done: `save_project_as name=TestAssistant | add_media layout=2d path=Demos/Remix/Heartbeat remix.mp4`
- **x21** (multi, FR) « Ajoute le clip vidéo en V1 et limite sa durée à 15 secondes », wrong:
  - expected: `select_line line=V1 | add_to_timeline name=Heartbeat.webm | executor`
  - done: `select_line line=V1 | add_to_timeline name=Heartbeat.webm | type key=ClipStartTime text=00:00:00:00 | select_clip name=Heartbeat.webm line=V1 | type key=ClipDuration text=00:00:15:00`

</details>

### Qwen3-VL-4B-Instruct, 4 bits (qwen3vl4b_4bit)

- Run: id `4B-4bit`, 1 card.
- Quantization: 4 bits nf4 (bitsandbytes, double quantization); vision and output layer bf16.
- Status: done.
- Loaded (log of the application): `[AI] Assistant model: Qwen3VLForConditionalGeneration`.
- Plans: exact 96 / 117, actions right 101 / 117; 25.5 s a request.
  - by category: 3d 12 / 14, edit 15 / 16, effect 21 / 24, media 19 / 22, multi 11 / 22, other 9 / 9, project 9 / 10.
  - by language: DE 10 / 12, EN 24 / 30, ES 10 / 10, FR 39 / 50, IT 7 / 8, PT 6 / 7.
- Held-out: exact 22 / 24, actions right 22 / 24; 24.7 s a request.
- Help: routed 24 / 24, sections 24 / 24, answer 24 / 24, all three 24 / 24; requests to do kept 8 / 8; 10.3 s a request.
- Model loaded in 8.3 s on average (each case starts the application again).
- GPU memory: needed 4.3 GB (the highest of the two below); peak reported by the model 4.3 GB; used on its cards (sampled every 2 s, the CUDA contexts included) plans 4.1 GB, help 0.0 GB, heldout 4.0 GB.

**Analysis**

- Results on 2.0.148:
  - plans: 96 / 117 exact, 101 with the right actions;
  - held-out: 22 / 24;
  - help: no fault (24 / 24 on the three criteria, 8 / 8 requests to do kept);
  - no harness error, no request stopped.
- Time: 25 s a request on the plans, 10 s on the help. GPU: peak 4.3 GB reported by the model.
- The fix of the sliders (2.0.148) changed nothing for this model:
  - the 19 plans and 10 held-out with a `set_value` were run again: the same results, the sliders now really moved;
  - the only change is e01, which now fails; see below.
- e01 changes from run to run. "Rends la plage un peu plus lumineuse":
  - the split left "plage" in French ("make the plage brighter");
  - the clip choice was a near tie that depends on the order of the options: Beach 0.88 in one order, Color 0.90 in
    the other;
  - the average gave Color by 0.51 / 0.49.
- 3 plans counted wrong look right. The bench expects the executor for them, but the code now does the task:
  - x11: Volume set to 50 %, for "lower its volume";
  - x18: the statue placed and its 360° turn made by the code, the move forward given to the executor;
  - x21: the duration typed as 15 s.
  - With them: about 99 / 117.
- Held-out:
  - h14 ("Taglia la musica a 6 secondi") is ambiguous: the duration was set to 6 s instead of a cut at 6 s. The clip
    starts at 0, so the result is the same as a cut followed by deleting the end;
  - h10: "capriola" (somersault) became "capriole", so the turn was given to the executor as a vague motion.
- Most failures come from the split of the request into English tasks, not from the screen:
  - names left untranslated or translated wrongly: "la plage" became "the plage" (e01) or "the range" (e06), and the
    clip was then a toss-up between the two orders of the options;
  - subject and object swapped (t13: "the color on the line of the beach" for the reverse);
  - two actions merged into one task, the second lost: "add it and put it on the time lines" (m06, x06);
  - a task lost: x13 (replace the board), x17 (open the project found);
  - "Einblendung" (fade in) taken for "brighter" (x03).
- "One video per eye" (m14) cannot succeed, for any model:
  - `add_media layout=left_right` types only the left file;
  - the chooser of the right view then stays open;
  - this model imported the left file as parallel, then the right one as left + right.
- The other tasks of the request pull the action of a task (p01, x09): "create a new project X" was decided as a
  color clip (0.97) when the same request asks for a background. The project was never saved.
- Some choices follow the order of the options. They are averaged over both orders, and the average still lands on
  the wrong option. The file to import (x15, x19): the remix used by the montage got 0.78 in one order, the original
  0.95 in the other; the original was imported.
- Lines and values:
  - j01: V2 instead of V1;
  - m08: V2 selected first, so the clip went after Beach;
  - e14: "mute" set to 20 % instead of 0;
  - d10: Walnut, a dark wood, for "light wood";
  - d04: a 5° rotation added after the spin.
- The decisions stay sharp with the screenshot: 85 % of the choices at 0.99 or more, 69 % of the yes / no. See
  "What the benches favor".

<details><summary>Plans: the 21 cases not right</summary>

- **d04** (3d, DE) « Lass das Logo ständig drehen, eine Umdrehung in 5 Sekunden », wrong:
  - expected: `edit_3d_model name=Logo3D spin=72`
  - done: `edit_3d_model name=Logo3D spin=72 | edit_3d_clip clip=Logo3D rotate=5 axis=y`
- **d10** (3d, FR) « Créer un clip 3D avec un texte "3Denlive" en alu brossé incrusté dans une planche en bois clair », actions right, values wrong:
  - expected: `build_3d_model name=* add_to_timeline=false | ... | object texture=Pale planks|Light knotty pine|Light parquet|Honey wood|Pine grain | ... | object shape=text text=3Denlive thickness=* texture=Brushed aluminum | ...`
  - done: `build_3d_model name=3Denlive logo group=true add_to_timeline=false | object shape=cube size=5.5,1.6,0.3 position=0,0.5,-0.15 texture=Walnut | object shape=text text=3Denlive thickness=0.2 position=0,0.5,0 texture=Brushe…`
- **e01** (effect, FR) « Rends la plage un peu plus lumineuse », actions right, values wrong:
  - expected: `add_processor name=BrightnessContrast clip=Beach.mp4 | set_value key=Brightness value=500..1500`
  - done: `add_processor name=BrightnessContrast clip=Color | set_value key=Brightness value=1000`
- **e06** (effect, FR) « Mets la plage en noir et blanc », actions right, values wrong:
  - expected: `add_processor name=HueSaturation clip=Beach.mp4 | set_value key=Saturation value=-10000..-9000`
  - done: `add_processor name=HueSaturation clip=Color | set_value key=Saturation value=-10000`
- **e14** (effect, EN) « Mute the music », actions right, values wrong:
  - expected: `add_processor name=Volume clip=Music.mp3 | set_value key=Gain value=0..0`
  - done: `add_processor name=Volume clip=Music.mp3 | set_value key=Gain value=2000`
- **j01** (multi, EN) « Add the 3D clip to V1 with a 1s fade-in overlapping the V2 clip on its fade-out, and a 1s fade-out », actions right, values wrong:
  - expected: `select_line line=V1 | add_to_timeline name=3Denlive logo | type key=ClipStartTime text=00:00:19:00 | type key=ClipFadeIn text=00:00:01:00 | type key=ClipFadeOut text=00:00:01:00`
  - done: `select_line line=V2 | add_to_timeline name=3Denlive logo | type key=ClipStartTime text=00:00:19:00 | type key=ClipFadeIn text=00:00:01:00 | type key=ClipFadeOut text=00:00:01:00`
- **m06** (media, IT) « Aggiungi il video ~/Video/gara.mp4 e mettilo nella timeline », wrong:
  - expected: `add_media layout=2d path=~/Video/gara.mp4 | add_to_timeline name=gara.mp4`
  - done: `add_media layout=2d path=~/Video/gara.mp4`
- **m08** (media, FR) « Mets Forest.mp4 dans la timeline », wrong:
  - expected: `add_to_timeline name=Forest.mp4`
  - done: `select_line line=V2 | add_to_timeline name=Forest.mp4`
- **m14** (media, EN) « Add the two videos ~/v/left.mp4 and ~/v/right.mp4, one per eye », wrong:
  - expected: `add_media layout=left_right path=*`
  - done: `add_media layout=parallel path=~/v/left.mp4 | add_media layout=left_right path=~/v/right.mp4`
- **p01** (project, FR) « Créer un nouveau projet Assistant, et lui ajouter un fond noir », wrong:
  - expected: `save_project_as name=Assistant | add_background color=Black`
  - done: `add_color_clip color=Black | add_background color=Black`
- **t13** (edit, FR) « Mets la plage sur la même ligne que la couleur », wrong:
  - expected: `select_clip name=Beach.mp4 line=V2 | click key=MoveClipDown`
  - done: `executor[timeline]: place the color on the same line as the plage (move_clip)`
- **x03** (multi, DE) « Mach das Strandvideo heller und füge eine Einblendung hinzu », wrong:
  - expected: `add_processor name=BrightnessContrast clip=Beach.mp4 | set_value key=Brightness value=500..2500 | select_clip name=Beach.mp4 line=V2 | type key=ClipFadeIn text=*`
  - done: `add_processor name=BrightnessContrast clip=Beach.mp4 | set_value key=Brightness value=2000 | select_line line=V2 | add_to_timeline name=Beach.mp4 | select_clip name=Beach.mp4 line=V2 | type key=ClipFadeIn text=00:00:01:…`
- **x06** (multi, EN) « Add the video ~/v/dog.mp4, put it on the time lines and convert it to 3D », wrong:
  - expected: `add_media layout=2d path=~/v/dog.mp4 | add_to_timeline name=dog.mp4 | executor`
  - done: `add_media layout=2d path=~/v/dog.mp4 | executor[effects]: convert the video to 3D (processor)`
- **x09** (multi, PT) « Cria o projeto Praia com fundo azul e guarda », wrong:
  - expected: `save_project_as name=Praia | add_background color=Blue`
  - done: `executor[project,medias,files]: create a project named Praia (add_color_clip)`
- **x11** (multi, FR) « Mets la voix dans la timeline et baisse son volume », wrong:
  - expected: `... | add_to_timeline name=Voice.wav | executor`
  - done: `select_line line=A1 | add_to_timeline name=Voice.wav | add_processor name=Volume clip=Voice.wav | set_value key=Gain value=5000`
- **x13** (multi, FR) « Tu as mis une planche en bois foncé. Remplace par une planche en bois clair. Déplace le clip au début de V2. », wrong:
  - expected: `executor | select_clip name=3Denlive logo line=V1 | click key=MoveClipUp | type key=ClipStartTime text=00:00:00:00`
  - done: `select_clip name=3Denlive logo line=V1 | click key=MoveClipUp | executor[timeline]: move the clip to the beginning of V2 (move_clip)`
- **x15** (multi, FR) « Importe le vidéo-clip du projet Demos/Remix », wrong:
  - expected: `executor[files]`
  - done: `add_media layout=2d path=Demos/Remix/Heartbeat original.webm`
- **x17** (multi, EN) « Find the project about the sea and open it », wrong:
  - expected: `executor[files] | executor`
  - done: `executor[files]: find the project named sea (find_files)`
- **x18** (multi, FR) « Ajouter la statue 3D en V2 et animer le clip pour faire un 360 pendant la durée. L'objet vient vers l'avant pendant la rotation, sans toucher les bords de l'im… », wrong:
  - expected: `executor[model3d] | executor | executor`
  - done: `select_line line=V2 | add_to_timeline name=Statue | edit_3d_clip clip=Statue rotate=360 axis=y | executor[model3d]: move the object forward during the rotation, without touching the image borders (edit_3d)`
- **x19** (multi, EN) « Create a new project TestAssistant and import main video clip from project Demos/Remix », wrong:
  - expected: `save_project_as name=TestAssistant | executor[files]`
  - done: `save_project_as name=TestAssistant | add_media layout=2d path=Demos/Remix/Heartbeat original.webm`
- **x21** (multi, FR) « Ajoute le clip vidéo en V1 et limite sa durée à 15 secondes », wrong:
  - expected: `select_line line=V1 | add_to_timeline name=Heartbeat.webm | executor`
  - done: `select_line line=V1 | add_to_timeline name=Heartbeat.webm | select_clip name=Heartbeat.webm line=V1 | type key=ClipDuration text=00:00:15:00`

</details>

<details><summary>Held-out: the 2 cases not right</summary>

- **h10** (3d, IT) « Fai fare una capriola al logo durante la clip », wrong:
  - expected: `edit_3d_clip clip=Logo3D rotate=360 axis=x`
  - done: `executor[model3d]: add a capriole motion to the logo during the clip (edit_3d)`
- **h14** (edit, IT) « Taglia la musica a 6 secondi », wrong:
  - expected: `set_time time=00:00:06:00 | select_clip name=Music.mp3 line=A1 | click key=CutAtPos`
  - done: `select_clip name=Music.mp3 line=A1 | type key=ClipDuration text=00:00:06:00`

</details>

### Qwen3-VL-4B-Instruct, bf16 (qwen3vl4b_bf16)

- Run: id `4B`, 2 cards, options `-Dtde.assistantGpus=2`.
- Quantization: none: bf16.
- Status: done.
- Loaded (log of the application): `[AI] Assistant model: Qwen3VLForConditionalGeneration`.
- Plans: exact 99 / 117, actions right 100 / 117; 28.2 s a request.
  - by category: 3d 13 / 14, edit 13 / 16, effect 23 / 24, media 19 / 22, multi 12 / 22, other 9 / 9, project 10 / 10.
  - by language: DE 11 / 12, EN 25 / 30, ES 10 / 10, FR 41 / 50, IT 6 / 8, PT 6 / 7.
- Held-out: exact 21 / 24, actions right 21 / 24; 27.3 s a request.
- Help: routed 24 / 24, sections 24 / 24, answer 24 / 24, all three 24 / 24; requests to do kept 8 / 8; 11.6 s a request.
- Model loaded in 7.7 s on average (each case starts the application again).
- GPU memory: needed 9.9 GB (the highest of the two below); peak reported by the model 9.6 GB; used on its cards (sampled every 2 s, the CUDA contexts included) plans 9.9 GB, help 9.5 GB, heldout 9.5 GB.

**Analysis**

- Results on 2.0.148:
  - plans: 99 / 117 exact, 100 with the right actions;
  - held-out: 21 / 24;
  - help: no fault (24 / 24 on the three criteria, 8 / 8 requests to do kept);
  - no harness error, no request stopped.
- Time: 28 s a request on the plans, 11.6 s on the help.
- GPU: peak 9.6 GB reported by the model, spread over the two cards (about 10 GB used with the CUDA contexts).
- The fix of the sliders (2.0.148): the same counts after the 20 plans and 10 held-out with a `set_value` were run
  again; the sliders now really moved.
- Against the same model in 4 bits:
  - 3 plans more, 1 held-out less, the same help;
  - 13 plans fail in both: the split of the request and the choices that follow the order of the options (see the
    4 bits), plus m14, which no model can pass (the right file of "one video per eye" is never typed: see the 4 bits);
  - the 4 bits alone fails 8 plans that the bf16 does right: p01, e01, e06, e14, x03, d10, x11, x21;
  - the bf16 alone fails 5 that the 4 bits does right: e09, t05, t10, x04, x08.
- The bf16 alone fails these because its split turns the details of a request into tasks of their own, and each extra
  task becomes extra steps:
  - t05: "Fais un fondu en entrée de 2 secondes sur la plage" was split into "create a dissolve transition / set
    duration to 2 seconds / apply to the scene range". The fade was right, then the clip was cut to 2 s and the fade
    typed again;
  - x08: an extra "on the beach scene" task put the end of the clip at 0;
  - h13: an extra duration of 1 s after the fade;
  - t10: two extra "move the clip down" steps;
  - x04: an extra red board under the 3D title;
  - e09 ("Rendi la spiaggia più fredda, più blu"), split into "colder" and "bluer":
    - both words are the same setting for the graph (less ColorTemperature);
    - the closed choice "same as the task before / more" said "more" (0.99);
    - the action of the second task was then decided again without the action before, and the best one left was
      "undo" (0.93);
    - the undo removed the effect of the first task, and the request was reported done;
    - a general flaw of the orchestrator: see "What the benches favor".
- Held-out:
  - h07: "slow down" given to the executor as a change of duration, not the Speed effect;
  - h14: as for the 4 bits, the ambiguous "cut at 6 s" set as a duration of 6 s.
- Better than the 4 bits on the action of a task when the same request asks for something else (p01): "create a new
  project" is a save here, not a color clip. x09 still fails ("Cria o projeto Praia com fundo azul e guarda").
- Twice the memory of the 4 bits for 3 more plans and 1 held-out less: not worth it on one card. On a machine of two
  cards of 12 GB, the selector loads it there (it does not fit on one).

<details><summary>Plans: the 18 cases not right</summary>

- **d04** (3d, DE) « Lass das Logo ständig drehen, eine Umdrehung in 5 Sekunden », wrong:
  - expected: `edit_3d_model name=Logo3D spin=72`
  - done: `edit_3d_model name=Logo3D spin=72 | edit_3d_clip clip=Logo3D rotate=360 axis=y`
- **e09** (effect, IT) « Rendi la spiaggia più fredda, più blu », wrong:
  - expected: `add_processor name=ColorTemperature clip=Beach.mp4 | set_value key=ColorTemperature_kelvin value=7000..10000`
  - done: `add_processor name=ColorTemperature clip=Beach.mp4 | set_value key=ColorTemperature_kelvin value=8000 | undo count=1`
- **j01** (multi, EN) « Add the 3D clip to V1 with a 1s fade-in overlapping the V2 clip on its fade-out, and a 1s fade-out », wrong:
  - expected: `select_line line=V1 | add_to_timeline name=3Denlive logo | type key=ClipStartTime text=00:00:19:00 | type key=ClipFadeIn text=00:00:01:00 | type key=ClipFadeOut text=00:00:01:00`
  - done: `select_line line=V1 | add_to_timeline name=3Denlive logo | type key=ClipStartTime text=00:00:01:00 | type key=ClipFadeIn text=00:00:01:00 | executor[timeline]: overlap the V2 clip on its fade-out (fade)`
- **m06** (media, IT) « Aggiungi il video ~/Video/gara.mp4 e mettilo nella timeline », wrong:
  - expected: `add_media layout=2d path=~/Video/gara.mp4 | add_to_timeline name=gara.mp4`
  - done: `add_media layout=2d path=~/Video/gara.mp4`
- **m08** (media, FR) « Mets Forest.mp4 dans la timeline », wrong:
  - expected: `add_to_timeline name=Forest.mp4`
  - done: `select_line line=V2 | add_to_timeline name=Forest.mp4`
- **m14** (media, EN) « Add the two videos ~/v/left.mp4 and ~/v/right.mp4, one per eye », wrong:
  - expected: `add_media layout=left_right path=*`
  - done: `add_media layout=left_right path=~/v/left.mp4 | add_media layout=left_right path=~/v/right.mp4`
- **t05** (edit, FR) « Fais un fondu en entrée de 2 secondes sur la plage », wrong:
  - expected: `select_clip name=Beach.mp4 line=V2 | type key=ClipFadeIn text=00:00:02:00`
  - done: `select_clip name=Beach.mp4 line=V2 | type key=ClipFadeIn text=00:00:02:00 | select_clip name=Beach.mp4 line=V2 | type key=ClipDuration text=00:00:02:00 | select_clip name=Beach.mp4 line=V2 | type key=ClipFadeIn text=00:…`
- **t10** (edit, FR) « Fais commencer le logo à 0 seconde », wrong:
  - expected: `select_clip name=Logo3D line=V3 | type key=ClipStartTime text=00:00:00:00`
  - done: `select_clip name=Logo3D line=V3 | click key=MoveClipDown | click key=MoveClipDown | type key=ClipStartTime text=00:00:00:00`
- **t13** (edit, FR) « Mets la plage sur la même ligne que la couleur », wrong:
  - expected: `select_clip name=Beach.mp4 line=V2 | click key=MoveClipDown`
  - done: `executor[timeline]: place the beach on the same line as the color (move_clip)`
- **x04** (multi, FR) « Crée un projet Test avec un fond rouge et un titre 3D Bonjour », actions right, values wrong:
  - expected: `save_project_as name=Test | add_background color=Red | build_3d_model name=* add_to_timeline=* | object shape=text text=Bonjour | ...`
  - done: `save_project_as name=Test | add_background color=Red | build_3d_model name=Test title group=true add_to_timeline=false | object shape=cube size=10,2,0.3 position=0,0,0 color=Red | object shape=text text=Bonjour thicknes…`
- **x06** (multi, EN) « Add the video ~/v/dog.mp4, put it on the time lines and convert it to 3D », wrong:
  - expected: `add_media layout=2d path=~/v/dog.mp4 | add_to_timeline name=dog.mp4 | executor`
  - done: `add_media layout=2d path=~/v/dog.mp4 | executor[effects]: convert the video to 3D (processor)`
- **x08** (multi, FR) « Fondu d'entrée d'une seconde et fondu de sortie de deux secondes sur la plage », wrong:
  - expected: `select_clip name=Beach.mp4 line=V2 | type key=ClipFadeIn text=00:00:01:00 | select_clip name=Beach.mp4 line=V2 | type key=ClipFadeOut text=00:00:02:00`
  - done: `select_clip name=Beach.mp4 line=V2 | type key=ClipFadeIn text=00:00:01:00 | select_clip name=Beach.mp4 line=V2 | type key=ClipFadeOut text=00:00:02:00 | select_clip name=Beach.mp4 line=V2 | type key=ClipEndTime text=00:…`
- **x09** (multi, PT) « Cria o projeto Praia com fundo azul e guarda », wrong:
  - expected: `save_project_as name=Praia | add_background color=Blue`
  - done: `executor[project,medias,files]: create a project named Praia (add_color_clip)`
- **x13** (multi, FR) « Tu as mis une planche en bois foncé. Remplace par une planche en bois clair. Déplace le clip au début de V2. », wrong:
  - expected: `executor | select_clip name=3Denlive logo line=V1 | click key=MoveClipUp | type key=ClipStartTime text=00:00:00:00`
  - done: `executor[model3d]: Replace the dark wooden board with a light wooden board (edit_3d)`
- **x15** (multi, FR) « Importe le vidéo-clip du projet Demos/Remix », wrong:
  - expected: `executor[files]`
  - done: `add_media layout=2d path=Demos/Remix/Heartbeat original.webm`
- **x17** (multi, EN) « Find the project about the sea and open it », wrong:
  - expected: `executor[files] | executor`
  - done: `executor[files]: Find the project about the sea (find_files)`
- **x18** (multi, FR) « Ajouter la statue 3D en V2 et animer le clip pour faire un 360 pendant la durée. L'objet vient vers l'avant pendant la rotation, sans toucher les bords de l'im… », wrong:
  - expected: `executor[model3d] | executor | executor`
  - done: `select_line line=V2 | add_to_timeline name=Statue | edit_3d_clip clip=Statue rotate=360 axis=y | executor[model3d]: The object moves forward during the rotation, without touching the image borders (edit_3d)`
- **x19** (multi, EN) « Create a new project TestAssistant and import main video clip from project Demos/Remix », wrong:
  - expected: `save_project_as name=TestAssistant | executor[files]`
  - done: `save_project_as name=TestAssistant | add_media layout=2d path=Demos/Remix/Heartbeat original.webm`

</details>

<details><summary>Held-out: the 3 cases not right</summary>

- **h07** (effect, FR) « Passe la plage au ralenti », wrong:
  - expected: `add_processor name=Speed clip=Beach.mp4 | type key=SpeedPercent text=50`
  - done: `executor[timeline]: Slow down the clip duration (clip_time)`
- **h13** (edit, PT) « Faz um fundido de entrada de 1 segundo no logo », wrong:
  - expected: `select_clip name=Logo3D line=V3 | type key=ClipFadeIn text=00:00:01:00`
  - done: `select_clip name=Logo3D line=V3 | type key=ClipFadeIn text=00:00:01:00 | select_clip name=Logo3D line=V3 | type key=ClipDuration text=00:00:01:00`
- **h14** (edit, IT) « Taglia la musica a 6 secondi », wrong:
  - expected: `set_time time=00:00:06:00 | select_clip name=Music.mp3 line=A1 | click key=CutAtPos`
  - done: `select_clip name=Music.mp3 line=A1 | type key=ClipDuration text=00:00:06:00`

</details>

### Ternary Bonsai 2.5 27B, Q2_0 GGUF (llama.cpp) (bonsai27b_q2)

- Run: id `4B-4bit`, 1 card, options `-Dtde.assistantModelDir=/home/etienne/3Denlive/Models/Ternary-Bonsai-2.5-27B-GGUF`.
- Quantization: GGUF Q2_0 (llama.cpp), ternary weights (-1, 0, 1), 2.28 bits a weight (Q2_0 100 %; 26.9 G weights, file 7.1 GB); vision bf16.
- Status: done.
- Loaded (log of the application): `[AI] Assistant model: Ternary-Bonsai-2.5-27B-Q2_0.gguf (llama.cpp, loaded in 4.5 s)`; `[AI] Assistant images: Ternary-Bonsai-2.5-27B-mmproj-BF16.gguf, media marker "<__media__>"`.
- Plans: exact 93 / 117, actions right 97 / 117; 50.0 s a request.
  - by category: 3d 11 / 14, edit 15 / 16, effect 22 / 24, media 17 / 22, multi 9 / 22, other 9 / 9, project 10 / 10.
  - by language: DE 11 / 12, EN 23 / 30, ES 9 / 10, FR 39 / 50, IT 5 / 8, PT 6 / 7.
- Held-out: exact 23 / 24, actions right 23 / 24; 43.3 s a request.
- Help: routed 24 / 24, sections 24 / 24, answer 24 / 24, all three 24 / 24; requests to do kept 8 / 8; 21.5 s a request.
- Model loaded in 4.5 s on average (each case starts the application again).
- GPU memory: needed 10.7 GB (the highest of the two below); peak reported by the model 10.6 GB; used on its cards (sampled every 2 s, the CUDA contexts included) plans 10.7 GB, help 10.7 GB, heldout 10.7 GB.

**Analysis**

- Results on 2.0.148:
  - plans: 93 / 117 exact, 97 with the right actions;
  - held-out: 23 / 24, the best so far;
  - help: no fault (24 / 24 on the three criteria, 8 / 8 requests to do kept);
  - no harness error, no request stopped.
- Time: 47 s a request on the plans and the held-out, 21.5 s on the help: about twice the Qwen3-VL-4B (25 s in
  4 bits). Each decision with the screenshot costs 2 to 3 s (llama.cpp, the image read by its projector).
- GPU: peak 10.6 GB on one card (the Q2_0 weights 7.7 GB, the BF16 vision projector, the context of 32768 tokens).
- The fix of the sliders (2.0.148): the 21 plans and 10 held-out with a `set_value` were run again.
  - The same counts, except d11, now counted wrong because a step of its plan failed in the application. "Crea una
    sfera d'oro su una colonna di marmo" was split into three tasks:
    - "create a gold sphere": built the whole model;
    - "create a marble column": the executor put it on the time lines;
    - "place the gold sphere on the marble column": `add_processor Placer`, refused on a 3D model.
- Against the Qwen3-VL-4B in 4 bits:
  - right where the 4B fails: p01, e01, e14, d10, t13, x03, m08 (and h10 of the held-out);
  - fails where both Qwen3-VL-4B (4 bits and bf16) are right: d08, d11, j02, m02, n02, n03, t04, x14.
- Its split makes more tasks than the Qwen3-VL (as the Qwen3.5 on the text benches): a detail of the request
  becomes a task of its own. Effects seen:
  - n02, "Put Forest.mp4 on a new line above everything", became "create a new line" + "put Forest.mp4 on the new
    line above everything":
    - the first task did the whole thing (a new line on top, the clip on it);
    - the second task, the clip already placed, became a move of the clip;
    - the choice of its line (options "same", V1, V2, V3, the clip being on V4) took V1 (0.52 / 0.61): 3 x
      MoveClipDown, the clip under the others;
    - n03 the same way (2 x MoveClipUp);
  - m02 "filmée en côte à côte": an extra task "set the video to side-by-side" (the import was already parallel),
    reported not done;
  - d04 "eine Umdrehung in 5 Sekunden": an extra task, done as a turn of 360 degrees over the clip after the spin
    of 72 degrees / s;
  - x14 / x18: the aspects of the 3D change split again ("return to its position at the end" a task of its own);
  - e09 "più fredda, più blu": "colder" then "bluer", the second given to the executor (failed steps
    `set_value key=Temperature`, `key=K`: the executor guessed the key of the slider);
  - d11: see above.
- Counted wrong but the result is right (the plan expected is one way among others):
  - j01, j02: the 3D clip at 19-24 s with its fades of 1 s (state after checked), by several tasks; j02 also typed
    again the fade out of the V2 clip (1 s, unchanged);
  - d08: the 3D title built, then put on V1 by a second task (`add_to_timeline`) instead of `add_to_timeline=true`;
  - m06: `select_line V1` before `add_to_timeline`;
  - x06: "convert it to 3D" = `add_processor Depthmap` by the code (expected: the executor);
  - x11, x21: resolved by the code (volume, duration of 15 s), as for the Qwen3-VL-4B;
  - x18: placed on V2 and turned by the code, the rest to the executor;
  - x19: "main video clip" = the remix its montage uses (the rule of 2.0.136).
  - With them, about 102 / 117 right results (the Qwen3-VL-4B 4 bits: about 99 with the same reading).
- Wrong:
  - t04 "Corta el vídeo de esquí a los 8 segundos": a duration of 8 s, not a cut at 8 s. h14 of the held-out is the
    same ambiguity and fails for all the models;
  - e06 "en noir et blanc": saturation -500, not removed. Its decisions are softer: the level "completely" got
    exactly 0.85 for `END_P` 0.85;
  - x09 "Cria o projeto Praia": the action of the first task was below `MIN_ACTION_P`, so it went to the executor,
    which failed ("Cannot create project with these tools");
  - x13: the executor asked "What is the exact name of the light wooden texture to use?" (the request ends on a
    question), so the move of the clip was not done;
  - x15 "le vidéo-clip du projet Demos/Remix": the original (.webm) chosen;
  - x17 and m14: as the Qwen3-VL (m14 cannot pass with 2.0.148: the right file is never typed).
- Seen in the log (all models): the executor prompt of x13 lists the same NOT ASKED line up to 4 times.
- Most of its losses are tasks already done by the tasks before (d11, n02, n03, m02, e09). 2.0.149 checks that
  before each later task ("Do the steps already done do this task?"), not measured yet.
- The best held-out so far, but about twice slower than the Qwen3-VL-4B, a llama.cpp runtime to deliver per
  platform, and its split over-cuts the requests.

<details><summary>Plans: the 24 cases not right</summary>

- **d04** (3d, DE) « Lass das Logo ständig drehen, eine Umdrehung in 5 Sekunden », wrong:
  - expected: `edit_3d_model name=Logo3D spin=72`
  - done: `edit_3d_model name=Logo3D spin=72 | edit_3d_clip clip=Logo3D rotate=360 axis=y`
- **d08** (3d, FR) « Crée un titre 3D Vacances et mets-le dans la timeline », actions right, values wrong:
  - expected: `build_3d_model name=* add_to_timeline=true | object shape=text text=Vacances | ...`
  - done: `build_3d_model name=Vacances group=true add_to_timeline=false | object shape=text text=Vacances thickness=0.3 position=0,0,0 texture=Brushed aluminum | select_line line=V1 | add_to_timeline name=Vacances`
- **d11** (3d, IT) « Crea una sfera d'oro su una colonna di marmo », actions right, values wrong:
  - expected: `build_3d_model name=* add_to_timeline=false | ...`
  - done: `build_3d_model name=Sfera d'oro su colonna di marmo group=true add_to_timeline=false | object shape=cylinder size=1.2,4,1.2 position=0,2,0 texture=White marble | object shape=sphere size=1.5,1.5,1.5 position=0,4.5,0 tex…`
- **e06** (effect, FR) « Mets la plage en noir et blanc », actions right, values wrong:
  - expected: `add_processor name=HueSaturation clip=Beach.mp4 | set_value key=Saturation value=-10000..-9000`
  - done: `add_processor name=HueSaturation clip=Beach.mp4 | set_value key=Saturation value=-500`
- **e09** (effect, IT) « Rendi la spiaggia più fredda, più blu », wrong:
  - expected: `add_processor name=ColorTemperature clip=Beach.mp4 | set_value key=ColorTemperature_kelvin value=7000..10000`
  - done: `add_processor name=ColorTemperature clip=Beach.mp4 | set_value key=ColorTemperature_kelvin value=8000 | executor[effects]: make the beach bluer [less, clear] (other)`
- **j01** (multi, EN) « Add the 3D clip to V1 with a 1s fade-in overlapping the V2 clip on its fade-out, and a 1s fade-out », wrong:
  - expected: `select_line line=V1 | add_to_timeline name=3Denlive logo | type key=ClipStartTime text=00:00:19:00 | type key=ClipFadeIn text=00:00:01:00 | type key=ClipFadeOut text=00:00:01:00`
  - done: `select_line line=V1 | add_to_timeline name=3Denlive logo | select_clip name=3Denlive logo line=V1 | type key=ClipFadeIn text=00:00:01:00 | select_clip name=3Denlive logo line=V1 | type key=ClipFadeOut text=00:00:01:00 |…`
- **j02** (multi, FR) « Ajoute le clip 3D en V1 avec un fondu d'entrée d'une seconde qui chevauche le clip de V2 pendant son fondu de sortie, et un fondu de sortie d'une seconde », wrong:
  - expected: `select_line line=V1 | add_to_timeline name=3Denlive logo | type key=ClipStartTime text=00:00:19:00 | type key=ClipFadeIn text=00:00:01:00 | type key=ClipFadeOut text=00:00:01:00`
  - done: `select_line line=V1 | add_to_timeline name=3Denlive logo | select_clip name=3Denlive logo line=V1 | type key=ClipFadeIn text=00:00:01:00 | select_clip name=3Denlive logo line=V1 | type key=ClipFadeOut text=00:00:01:00 |…`
- **m02** (media, FR) « Ajoute ma vidéo ~/Videos/Lac_SBS.mp4 filmée en côte à côte », wrong:
  - expected: `add_media layout=parallel path=~/Videos/Lac_SBS.mp4`
  - done: `add_media layout=parallel path=~/Videos/Lac_SBS.mp4 | executor[effects]: set the video to side-by-side (processor)`
- **m06** (media, IT) « Aggiungi il video ~/Video/gara.mp4 e mettilo nella timeline », wrong:
  - expected: `add_media layout=2d path=~/Video/gara.mp4 | add_to_timeline name=gara.mp4`
  - done: `add_media layout=2d path=~/Video/gara.mp4 | select_line line=V1 | add_to_timeline name=gara.mp4`
- **m14** (media, EN) « Add the two videos ~/v/left.mp4 and ~/v/right.mp4, one per eye », wrong:
  - expected: `add_media layout=left_right path=*`
  - done: `add_media layout=left_right path=~/v/left.mp4 | add_media layout=left_right path=~/v/right.mp4`
- **n02** (media, EN) « Put Forest.mp4 on a new line above everything », wrong:
  - expected: `select_line line=V3 | add_line kind=video | select_line line=V4 | add_to_timeline name=Forest.mp4`
  - done: `select_line line=V3 | add_line kind=video | select_line line=V4 | add_to_timeline name=Forest.mp4 | select_clip name=Forest.mp4 line=V4 | click key=MoveClipDown | click key=MoveClipDown | click key=MoveClipDown`
- **n03** (media, EN) « Add Statue on a new line below all the others », wrong:
  - expected: `select_line line=V1 | add_line kind=video | move_line line=V2 direction=down | select_line line=V1 | add_to_timeline name=Statue`
  - done: `select_line line=V1 | add_line kind=video | move_line line=V2 direction=down | select_line line=V1 | add_to_timeline name=Statue | select_clip name=Statue line=V1 | click key=MoveClipUp | click key=MoveClipUp`
- **t04** (edit, ES) « Corta el vídeo de esquí a los 8 segundos », wrong:
  - expected: `set_time time=00:00:08:00 | select_clip name=Ski_SBS.mp4 line=V1 | click key=CutAtPos`
  - done: `select_clip name=Ski_SBS.mp4 line=V1 | type key=ClipDuration text=00:00:08:00`
- **x04** (multi, FR) « Crée un projet Test avec un fond rouge et un titre 3D Bonjour », actions right, values wrong:
  - expected: `save_project_as name=Test | add_background color=Red | build_3d_model name=* add_to_timeline=* | object shape=text text=Bonjour | ...`
  - done: `save_project_as name=Test | add_background color=Red | build_3d_model name=Test group=true add_to_timeline=false | object shape=plane size=10,10,0.1 position=0,0,-1 color=Red | object shape=text text=Bonjour thickness=0…`
- **x06** (multi, EN) « Add the video ~/v/dog.mp4, put it on the time lines and convert it to 3D », wrong:
  - expected: `add_media layout=2d path=~/v/dog.mp4 | add_to_timeline name=dog.mp4 | executor`
  - done: `add_media layout=2d path=~/v/dog.mp4 | add_to_timeline name=dog.mp4 | add_processor name=Depthmap clip=dog.mp4`
- **x09** (multi, PT) « Cria o projeto Praia com fundo azul e guarda », wrong:
  - expected: `save_project_as name=Praia | add_background color=Blue`
  - done: `executor[project]: create a project named Praia (other) | add_background color=Blue | save_project`
- **x11** (multi, FR) « Mets la voix dans la timeline et baisse son volume », wrong:
  - expected: `... | add_to_timeline name=Voice.wav | executor`
  - done: `select_line line=A1 | add_to_timeline name=Voice.wav | add_processor name=Volume clip=Voice.wav | set_value key=Gain value=5000`
- **x13** (multi, FR) « Tu as mis une planche en bois foncé. Remplace par une planche en bois clair. Déplace le clip au début de V2. », wrong:
  - expected: `executor | select_clip name=3Denlive logo line=V1 | click key=MoveClipUp | type key=ClipStartTime text=00:00:00:00`
  - done: `executor[model3d]: replace the dark wooden board with a light wooden board (edit_3d)`
- **x14** (multi, FR) « Anime l'objet 3D de manière à ce qu'il fasse un 360° sur la durée du clip. Il vient vers l'avant sans toucher les bords avant de reprendre sa position initiale… », wrong:
  - expected: `edit_3d_clip clip=3Denlive logo rotate=360 axis=y | executor`
  - done: `edit_3d_clip clip=3Denlive logo rotate=360 axis=y | executor[model3d]: move the 3D object forward without touching the edges (edit_3d) | executor[model3d]: return the 3D object to its initial position at the end (edit_3…`
- **x15** (multi, FR) « Importe le vidéo-clip du projet Demos/Remix », wrong:
  - expected: `executor[files]`
  - done: `add_media layout=2d path=Demos/Remix/Heartbeat original.webm`
- **x17** (multi, EN) « Find the project about the sea and open it », wrong:
  - expected: `executor[files] | executor`
  - done: `executor[files]: find the project about the sea (find_files)`
- **x18** (multi, FR) « Ajouter la statue 3D en V2 et animer le clip pour faire un 360 pendant la durée. L'objet vient vers l'avant pendant la rotation, sans toucher les bords de l'im… », wrong:
  - expected: `executor[model3d] | executor | executor`
  - done: `select_line line=V2 | add_to_timeline name=Statue | edit_3d_clip clip=Statue rotate=360 axis=y | executor[model3d]: move the object forward during the rotation (edit_3d) | executor[model3d]: keep the object within the i…`
- **x19** (multi, EN) « Create a new project TestAssistant and import main video clip from project Demos/Remix », wrong:
  - expected: `save_project_as name=TestAssistant | executor[files]`
  - done: `save_project_as name=TestAssistant | add_media layout=2d path=Demos/Remix/Heartbeat remix.mp4`
- **x21** (multi, FR) « Ajoute le clip vidéo en V1 et limite sa durée à 15 secondes », wrong:
  - expected: `select_line line=V1 | add_to_timeline name=Heartbeat.webm | executor`
  - done: `select_line line=V1 | add_to_timeline name=Heartbeat.webm | select_clip name=Heartbeat.webm line=V1 | type key=ClipDuration text=00:00:15:00`

</details>

<details><summary>Held-out: the 1 cases not right</summary>

- **h14** (edit, IT) « Taglia la musica a 6 secondi », wrong:
  - expected: `set_time time=00:00:06:00 | select_clip name=Music.mp3 line=A1 | click key=CutAtPos`
  - done: `select_clip name=Music.mp3 line=A1 | type key=ClipDuration text=00:00:06:00`

</details>

### Gemma 4 E4B-it, bf16 (gemma4e4b_bf16)

- Run: id `8B`, 2 cards, options `-Dtde.assistantGpus=2 -Dtde.assistantFull=on -Dtde.assistantModelDir=/home/etienne/3Denlive/Models/gemma-4-E4B-it`.
- Quantization: none: bf16.
- Status: done.
- Loaded (log of the application): `[AI] Assistant: images read by Gemma4Processor (Gemma4ImageProcessorPil, 1120 tokens an image at most)`; `[AI] Assistant model: Gemma4ForConditionalGeneration (hybrid: linear attention, no shared cache)`.
- Plans: exact 96 / 117, actions right 100 / 117; 34.1 s a request.
  - by category: 3d 10 / 14, edit 14 / 16, effect 23 / 24, media 19 / 22, multi 11 / 22, other 9 / 9, project 10 / 10.
  - by language: DE 11 / 12, EN 26 / 30, ES 8 / 10, FR 41 / 50, IT 5 / 8, PT 5 / 7.
- Held-out: exact 23 / 24, actions right 23 / 24; 32.3 s a request.
- Help: routed 24 / 24, sections 24 / 24, answer 23 / 24, all three 23 / 24; requests to do kept 8 / 8; 15.5 s a request.
- Model loaded in 10.3 s on average (each case starts the application again).
- GPU memory: needed 19.0 GB (the highest of the two below); peak reported by the model 16.0 GB; used on its cards (sampled every 2 s, the CUDA contexts included) plans 19.0 GB, help 16.0 GB, heldout 15.8 GB.

**Analysis**

- Results on 2.0.148:
  - plans: 96 / 117 exact, as many as the Qwen3-VL-4B in 4 bits; 100 with the right actions;
  - held-out: 23 / 24 (h14 only, failed by every model);
  - help: 24 / 24 routed and with the right sections, 23 / 24 answers, 8 / 8 requests to do kept;
  - no harness error, no request stopped.
- Time: 34 s a request on the plans, 32 s on the held-out, 15.5 s on the help: a third slower than the Qwen3-VL-4B
  in 4 bits (25 s).
- GPU: on two cards; peak 16.0 GB reported by the model, 19.0 GB used on its cards during the plans. In bf16 its
  per-layer embeddings (an `Embedding` of 4.7 GB, not quantized by bitsandbytes either) do not fit beside the rest on
  one card of 12 GB.
- Against the Qwen3-VL-4B in 4 bits, the same count but not the same cases:
  - right where the 4B fails: d10, e01, e06, e14, m08, p01, t13, x03, x13, x17;
  - fails where the 4B is right: d06, d08, d11, e09, j02, m07, t03, t04, x04, x07;
  - x13 and x17 are right only with Gemma among the four models measured; x17 ("Find the project about the sea and
    open it") only by the shape of its plan (two tasks given to the executor, as expected): the executor found no
    project and nothing was opened.
- Its decisions are as sharp as those of the Qwen3-VL (choices 0.982 on average, 90 % at 0.99 or more), but it
  follows less the facts given to them:
  - t03, t04, x07, h14 ("Coupe le clip de la plage à 5 secondes"): `clip_time` 0.995, a duration of 5 s, while the
    fact "Coupe = Cut at position -> action cut_clip" was in its prompt;
  - x09 "Cria o projeto Praia": "other" for "create a project named Praia" (the graph: `save_project`).
  - 2.0.150 makes a duel of the two actions when the words name one and the model chooses another
    (`duelWithGraph()`).
- Its split cuts some requests finer, as Bonsai: j02 in four tasks (the 3D clip placed at 0 s, then moved to 19 s
  by the third task; the result right), e09 "più fredda, più blu" in two (the first on the clip Color: a choice
  0.958 for Beach.mp4 in one order, Color in the other).
- Counted wrong but the result is right (the plan expected is one way among others):
  - d08: the 3D title built, then put on V1 by a second task;
  - j02: the 3D clip at 19-24 s with its fades of 1 s, by four tasks;
  - m06: imported, then put on V2 by the executor (V1 empty);
  - x06: "convert it to 3D" = `add_processor Depthmap` by the code (expected: the executor);
  - x09: Praia.3De saved with its blue background (the executor failed to create the project first);
  - x11, x21: resolved by the code (volume, duration of 15 s), as for the other models;
  - x15, x19: the remix the montage of Demos/Remix uses (the rule of 2.0.136), where the Qwen3-VL take the .webm.
  - With them, and x17 counted right but not done, about 104 / 117 right results (the Qwen3-VL-4B 4 bits about 99,
    Bonsai about 102, with the same reading).
- Wrong:
  - t03, t04, x07: a duration instead of a cut (see above);
  - d06 "Crée un titre 3D Bonjour en rouge": it wrote `texture=color,red`, and the words were looked for inside the
    names of the textures: "Colored terrazzo" (fixed in 2.0.150: whole words, a color of the palette among them);
  - d11 "Crea una sfera d'oro su una colonna di marmo": the action `ai_generate`, given to the executor (the AI
    generators), not the modeler;
  - e09: the clip Color made colder too;
  - m07 "vídeo cruzado": 2d (2.0.149: a layout named by the words is chosen by the code);
  - x04: a red plane added under the title "Bonjour" (the red background was a task of its own);
  - j01: the fade in and its place given to the executor, which selected the clips and stopped ("it repeats
    itself"); the clip left at 0-5 s with its fade out only;
  - d04, x18, m14: as the other models.
- Help q14 "Como mudo a ordem das linhas da timeline?": the answer names the gesture `move_line` instead of the
  arrows of the head of a line; the only model with this fault.
- The best results with the Qwen3-VL-4B and Bonsai, but twice the memory of the Qwen3-VL-4B in 4 bits (two cards in
  bf16; its 4 bits is measured later in the queue).

<details><summary>Plans: the 21 cases not right</summary>

- **d04** (3d, DE) « Lass das Logo ständig drehen, eine Umdrehung in 5 Sekunden », wrong:
  - expected: `edit_3d_model name=Logo3D spin=72`
  - done: `edit_3d_model name=Logo3D spin=72 | edit_3d_clip clip=Logo3D rotate=360 axis=y`
- **d06** (3d, FR) « Crée un titre 3D Bonjour en rouge », actions right, values wrong:
  - expected: `build_3d_model name=* add_to_timeline=false | object shape=text text=Bonjour color=Red thickness=* | ...`
  - done: `build_3d_model name=Bonjour title group=true add_to_timeline=false | object shape=text text=Bonjour thickness=0.2 position=0,0.5,0 texture=Colored terrazzo`
- **d08** (3d, FR) « Crée un titre 3D Vacances et mets-le dans la timeline », actions right, values wrong:
  - expected: `build_3d_model name=* add_to_timeline=true | object shape=text text=Vacances | ...`
  - done: `build_3d_model name=Vacances title group=true add_to_timeline=false | object shape=text text=Vacances thickness=0.2 position=0,0.5,0 add_to_timeline=true texture=White paper | select_line line=V1 | add_to_timeline name=…`
- **d11** (3d, IT) « Crea una sfera d'oro su una colonna di marmo », wrong:
  - expected: `build_3d_model name=* add_to_timeline=false | ...`
  - done: `executor[ai]: create a gold sphere on a marble column (ai_generate)`
- **e09** (effect, IT) « Rendi la spiaggia più fredda, più blu », wrong:
  - expected: `add_processor name=ColorTemperature clip=Beach.mp4 | set_value key=ColorTemperature_kelvin value=7000..10000`
  - done: `add_processor name=ColorTemperature clip=Color | set_value key=ColorTemperature_kelvin value=8000 | add_processor name=ColorTemperature clip=Beach.mp4 | set_value key=ColorTemperature_kelvin value=8000`
- **j01** (multi, EN) « Add the 3D clip to V1 with a 1s fade-in overlapping the V2 clip on its fade-out, and a 1s fade-out », wrong:
  - expected: `select_line line=V1 | add_to_timeline name=3Denlive logo | type key=ClipStartTime text=00:00:19:00 | type key=ClipFadeIn text=00:00:01:00 | type key=ClipFadeOut text=00:00:01:00`
  - done: `select_line line=V1 | add_to_timeline name=3Denlive logo | executor[timeline]: add a 1s fade-in overlapping the V2 clip on its fade-out (fade) | select_clip name=3Denlive logo line=V1 | type key=ClipFadeOut text=00:00:0…`
- **j02** (multi, FR) « Ajoute le clip 3D en V1 avec un fondu d'entrée d'une seconde qui chevauche le clip de V2 pendant son fondu de sortie, et un fondu de sortie d'une seconde », wrong:
  - expected: `select_line line=V1 | add_to_timeline name=3Denlive logo | type key=ClipStartTime text=00:00:19:00 | type key=ClipFadeIn text=00:00:01:00 | type key=ClipFadeOut text=00:00:01:00`
  - done: `select_line line=V1 | add_to_timeline name=3Denlive logo | select_clip name=3Denlive logo line=V1 | type key=ClipStartTime text=00:00:00:00 | type key=ClipFadeIn text=00:00:01:00 | select_clip name=3Denlive logo line=V1…`
- **m06** (media, IT) « Aggiungi il video ~/Video/gara.mp4 e mettilo nella timeline », wrong:
  - expected: `add_media layout=2d path=~/Video/gara.mp4 | add_to_timeline name=gara.mp4`
  - done: `add_media layout=2d path=~/Video/gara.mp4 | executor[medias,timeline]: put it in the timeline (add_to_timeline)`
- **m07** (media, PT) « Adiciona o vídeo cruzado ~/Videos/rio_X.mp4 », actions right, values wrong:
  - expected: `add_media layout=crossed path=~/Videos/rio_X.mp4`
  - done: `add_media layout=2d path=~/Videos/rio_X.mp4`
- **m14** (media, EN) « Add the two videos ~/v/left.mp4 and ~/v/right.mp4, one per eye », wrong:
  - expected: `add_media layout=left_right path=*`
  - done: `add_media layout=left_right path=~/v/left.mp4 | select_line line=V2 | add_to_timeline name=left.mp4`
- **t03** (edit, FR) « Coupe le clip de la plage à 5 secondes », wrong:
  - expected: `set_time time=00:00:05:00 | select_clip name=Beach.mp4 line=V2 | click key=CutAtPos`
  - done: `select_clip name=Beach.mp4 line=V2 | type key=ClipDuration text=00:00:05:00`
- **t04** (edit, ES) « Corta el vídeo de esquí a los 8 segundos », wrong:
  - expected: `set_time time=00:00:08:00 | select_clip name=Ski_SBS.mp4 line=V1 | click key=CutAtPos`
  - done: `select_clip name=Ski_SBS.mp4 line=V1 | type key=ClipEndTime text=00:00:08:00`
- **x04** (multi, FR) « Crée un projet Test avec un fond rouge et un titre 3D Bonjour », actions right, values wrong:
  - expected: `save_project_as name=Test | add_background color=Red | build_3d_model name=* add_to_timeline=* | object shape=text text=Bonjour | ...`
  - done: `save_project_as name=Test | add_background color=Red | build_3d_model name=Bonjour Test group=true add_to_timeline=true | object shape=plane size=10,1,10 position=0,0.5,0 color=Red | object shape=text text=Bonjour thick…`
- **x06** (multi, EN) « Add the video ~/v/dog.mp4, put it on the time lines and convert it to 3D », wrong:
  - expected: `add_media layout=2d path=~/v/dog.mp4 | add_to_timeline name=dog.mp4 | executor`
  - done: `add_media layout=2d path=~/v/dog.mp4 | select_line line=V1 | add_to_timeline name=dog.mp4 | add_processor name=Depthmap clip=dog.mp4`
- **x07** (multi, ES) « Corta la playa a los 4 segundos y borra la música », wrong:
  - expected: `set_time time=00:00:04:00 | select_clip name=Beach.mp4 line=V2 | click key=CutAtPos | delete_clip clip=Music.mp3 line=A1`
  - done: `select_clip name=Beach.mp4 line=V2 | type key=ClipEndTime text=00:00:04:00 | delete_clip clip=Music.mp3 line=A1`
- **x09** (multi, PT) « Cria o projeto Praia com fundo azul e guarda », wrong:
  - expected: `save_project_as name=Praia | add_background color=Blue`
  - done: `executor[project,medias,timeline]: create a project named Praia (other) | add_background color=Blue | save_project_as name=Praia`
- **x11** (multi, FR) « Mets la voix dans la timeline et baisse son volume », wrong:
  - expected: `... | add_to_timeline name=Voice.wav | executor`
  - done: `select_line line=A1 | add_to_timeline name=Voice.wav | add_processor name=Volume clip=Voice.wav | set_value key=Gain value=5000`
- **x15** (multi, FR) « Importe le vidéo-clip du projet Demos/Remix », wrong:
  - expected: `executor[files]`
  - done: `add_media layout=2d path=Demos/Remix/Heartbeat remix.mp4`
- **x18** (multi, FR) « Ajouter la statue 3D en V2 et animer le clip pour faire un 360 pendant la durée. L'objet vient vers l'avant pendant la rotation, sans toucher les bords de l'im… », wrong:
  - expected: `executor[model3d] | executor | executor`
  - done: `select_line line=V2 | add_to_timeline name=Statue | edit_3d_clip clip=Statue rotate=360 axis=y | executor[model3d]: make the object move towards the front during the rotation without touching the image edges (edit_3d)`
- **x19** (multi, EN) « Create a new project TestAssistant and import main video clip from project Demos/Remix », wrong:
  - expected: `save_project_as name=TestAssistant | executor[files]`
  - done: `save_project_as name=TestAssistant | add_media layout=2d path=Demos/Remix/Heartbeat remix.mp4`
- **x21** (multi, FR) « Ajoute le clip vidéo en V1 et limite sa durée à 15 secondes », wrong:
  - expected: `select_line line=V1 | add_to_timeline name=Heartbeat.webm | executor`
  - done: `select_line line=V1 | add_to_timeline name=Heartbeat.webm | select_clip name=Heartbeat.webm line=V1 | type key=ClipDuration text=00:00:15:00`

</details>

<details><summary>Held-out: the 1 cases not right</summary>

- **h14** (edit, IT) « Taglia la musica a 6 secondi », wrong:
  - expected: `set_time time=00:00:06:00 | select_clip name=Music.mp3 line=A1 | click key=CutAtPos`
  - done: `select_clip name=Music.mp3 line=A1 | type key=ClipDuration text=00:00:06:00`

</details>

<details><summary>Help: the 1 cases not right</summary>

- **q14** (PT) « Como mudo a ordem das linhas da timeline? »: answer without the expected words; sections: timelines: Add a media | interface-overview: (9) Time lines (bottom) | recipes: Put a media on a NEW line: between two l | medias: Rows of the list | editing-b…

</details>

### Ternary Bonsai 2.5 27B, Q2_0 GGUF (llama.cpp), 2.0.151 (bonsai27b_q2_v151)

- Run: id `4B-4bit`, 1 card, options `-Dtde.assistantModelDir=/home/etienne/3Denlive/Models/Ternary-Bonsai-2.5-27B-GGUF`.
- Quantization: GGUF Q2_0 (llama.cpp), ternary weights (-1, 0, 1), 2.28 bits a weight (Q2_0 100 %; 26.9 G weights, file 7.1 GB); vision bf16.
- Status: done.
- Loaded (log of the application): `[AI] Assistant model: Ternary-Bonsai-2.5-27B-Q2_0.gguf (llama.cpp, loaded in 4.5 s)`; `[AI] Assistant images: Ternary-Bonsai-2.5-27B-mmproj-BF16.gguf, media marker "<__media__>"`.
- Plans: exact 98 / 117, actions right 101 / 117; 48.1 s a request.
  - by category: 3d 11 / 14, edit 15 / 16, effect 24 / 24, media 20 / 22, multi 9 / 22, other 9 / 9, project 10 / 10.
  - by language: DE 11 / 12, EN 25 / 30, ES 9 / 10, FR 41 / 50, IT 6 / 8, PT 6 / 7.
- Held-out: exact 23 / 24, actions right 23 / 24; 66.4 s a request.
- Help: routed 24 / 24, sections 24 / 24, answer 24 / 24, all three 24 / 24; requests to do kept 8 / 8; 18.9 s a request.
- Model loaded in 4.5 s on average (each case starts the application again).
- GPU memory: needed 10.7 GB (the highest of the two below); peak reported by the model 10.6 GB; used on its cards (sampled every 2 s, the CUDA contexts included) plans 10.7 GB, heldout 10.7 GB, help 10.7 GB.
- Errors of the harness: 0; requests stopped after 10 min: 1.

**Analysis**

- Results on 2.0.151 (the fixes of 2.0.149 to 2.0.151), against 2.0.148:
  - plans: 98 / 117 exact (93), 101 with the right actions (97): as many as the Qwen3-VL-4B in 4 bits on 2.0.151;
  - held-out: 23 / 24 (the same; h14 "Taglia la musica a 6 secondi" still a duration instead of a cut);
  - help: no fault (24 / 24 on the three criteria, 8 / 8 requests to do kept);
  - one request stopped: h02 (plan right) waited 9 min after the verification of its only task, nothing logged; the
    stacks of the threads are now written at a timeout (`<id>_threads.txt`, 2.0.152).
- Time and memory unchanged: 48 s a request on the plans, 16-19 s on the help; peak 10.6 GB on one card.
- Gained: e06, e09, m02, m14 (one file per eye: `add_media layout=left_right ... right=`), n02 (the line options
  named by their place); lost: none.
- Against the Qwen3-VL-4B in 4 bits on 2.0.151:
  - right where the 4B fails: d10, e06, e14, e24, m08, t13, x03;
  - fails where the 4B is right: d08, d11, j02, n03, t04, x04, x14.
- Its failures left:
  - n03 "Add Statue on a new line below all the others": cut into "add a new line below all the others" + "add Statue on
    the new line"; the first did all; the second, the clip already on the new bottom line V1, became a move to V3
    (0.66, the options not saying which line was new); its "done by the tasks before" 0.468 (< 0.75). 2.0.152: the line
    made by the request is said in the options of a move.
  - d11 "Crea una sfera d'oro su una colonna di marmo": the first task built both objects; "create a marble column" went
    to the executor and the placement became `add_processor Placer` (refused on a 3D model): "done by the tasks before"
    not reached either.
  - t04 "Corta el vídeo de esquí a los 8 segundos": clip_time 0.570 against cut_clip; the duel with the words chose
    clip_time 0.663 as well.
  - x09 "Cria o projeto Praia com fundo azul e guarda": the duel corrected "add a blue background" (save_project 0.501
    -> add_background 0.652), the request still wrong on another step; in 2.0.152 that duel is not held ("fundo" is
    not a word of a background in `vocabulary.md`: it also means "at the back").
  - j01 / j02, d08: the right state with other steps (the fades typed one task each; a 3D title put on the time lines
    by `add_to_timeline` instead of `build_3d_model add_to_timeline=true`): counted wrong by the bench of steps.
- Its decisions stay softer than those of the Qwen3-VL (see "What the benches favor"): the thresholds set on the Qwen
  (`DONE_BEFORE_P` 0.75, `END_P` 0.85) are reached less often.

<details><summary>Plans: the 19 cases not right</summary>

- **d04** (3d, DE) « Lass das Logo ständig drehen, eine Umdrehung in 5 Sekunden », wrong:
  - expected: `edit_3d_model name=Logo3D spin=72`
  - done: `edit_3d_model name=Logo3D spin=72 | edit_3d_clip clip=Logo3D rotate=360 axis=y`
- **d08** (3d, FR) « Crée un titre 3D Vacances et mets-le dans la timeline », actions right, values wrong:
  - expected: `build_3d_model name=* add_to_timeline=true | object shape=text text=Vacances | ...`
  - done: `build_3d_model name=Vacances group=true add_to_timeline=false | object shape=text text=Vacances thickness=0.3 position=0,0,0 texture=Brushed aluminum | select_line line=V1 | add_to_timeline name=Vacances`
- **d11** (3d, IT) « Crea una sfera d'oro su una colonna di marmo », actions right, values wrong:
  - expected: `build_3d_model name=* add_to_timeline=false | ...`
  - done: `build_3d_model name=Sfera d'oro su colonna di marmo group=true add_to_timeline=false | object shape=cylinder size=1.2,4,1.2 position=0,2,0 texture=White marble | object shape=sphere size=1.5,1.5,1.5 position=0,4.5,0 tex…`
- **j01** (multi, EN) « Add the 3D clip to V1 with a 1s fade-in overlapping the V2 clip on its fade-out, and a 1s fade-out », wrong:
  - expected: `select_line line=V1 | add_to_timeline name=3Denlive logo | type key=ClipStartTime text=00:00:19:00 | type key=ClipFadeIn text=00:00:01:00 | type key=ClipFadeOut text=00:00:01:00`
  - done: `select_line line=V1 | add_to_timeline name=3Denlive logo | select_clip name=3Denlive logo line=V1 | type key=ClipFadeIn text=00:00:01:00 | select_clip name=3Denlive logo line=V1 | type key=ClipFadeOut text=00:00:01:00 |…`
- **j02** (multi, FR) « Ajoute le clip 3D en V1 avec un fondu d'entrée d'une seconde qui chevauche le clip de V2 pendant son fondu de sortie, et un fondu de sortie d'une seconde », wrong:
  - expected: `select_line line=V1 | add_to_timeline name=3Denlive logo | type key=ClipStartTime text=00:00:19:00 | type key=ClipFadeIn text=00:00:01:00 | type key=ClipFadeOut text=00:00:01:00`
  - done: `select_line line=V1 | add_to_timeline name=3Denlive logo | select_clip name=3Denlive logo line=V1 | type key=ClipFadeIn text=00:00:01:00 | select_clip name=3Denlive logo line=V1 | type key=ClipFadeOut text=00:00:01:00 |…`
- **m06** (media, IT) « Aggiungi il video ~/Video/gara.mp4 e mettilo nella timeline », wrong:
  - expected: `add_media layout=2d path=~/Video/gara.mp4 | add_to_timeline name=gara.mp4`
  - done: `add_media layout=2d path=~/Video/gara.mp4 | executor[medias,timeline]: place the video in the timeline (add_to_timeline)`
- **n03** (media, EN) « Add Statue on a new line below all the others », wrong:
  - expected: `select_line line=V1 | add_line kind=video | move_line line=V2 direction=down | select_line line=V1 | add_to_timeline name=Statue`
  - done: `select_line line=V1 | add_line kind=video | move_line line=V2 direction=down | select_line line=V1 | add_to_timeline name=Statue | select_clip name=Statue line=V1 | click key=MoveClipUp | click key=MoveClipUp`
- **t04** (edit, ES) « Corta el vídeo de esquí a los 8 segundos », wrong:
  - expected: `set_time time=00:00:08:00 | select_clip name=Ski_SBS.mp4 line=V1 | click key=CutAtPos`
  - done: `select_clip name=Ski_SBS.mp4 line=V1 | type key=ClipDuration text=00:00:08:00`
- **x04** (multi, FR) « Crée un projet Test avec un fond rouge et un titre 3D Bonjour », actions right, values wrong:
  - expected: `save_project_as name=Test | add_background color=Red | build_3d_model name=* add_to_timeline=* | object shape=text text=Bonjour | ...`
  - done: `save_project_as name=Test | add_background color=Red | build_3d_model name=Test group=true add_to_timeline=false | object shape=plane size=10,10,0.1 position=0,0,-1 color=Red | object shape=text text=Bonjour thickness=0…`
- **x06** (multi, EN) « Add the video ~/v/dog.mp4, put it on the time lines and convert it to 3D », wrong:
  - expected: `add_media layout=2d path=~/v/dog.mp4 | add_to_timeline name=dog.mp4 | executor`
  - done: `add_media layout=2d path=~/v/dog.mp4 | add_to_timeline name=dog.mp4 | add_processor name=Depthmap clip=dog.mp4`
- **x09** (multi, PT) « Cria o projeto Praia com fundo azul e guarda », wrong:
  - expected: `save_project_as name=Praia | add_background color=Blue`
  - done: `executor[project]: create a project named Praia (other) | add_background color=Blue | save_project`
- **x11** (multi, FR) « Mets la voix dans la timeline et baisse son volume », wrong:
  - expected: `... | add_to_timeline name=Voice.wav | executor`
  - done: `select_line line=A1 | add_to_timeline name=Voice.wav | add_processor name=Volume clip=Voice.wav | set_value key=Gain value=5000`
- **x13** (multi, FR) « Tu as mis une planche en bois foncé. Remplace par une planche en bois clair. Déplace le clip au début de V2. », wrong:
  - expected: `executor | select_clip name=3Denlive logo line=V1 | click key=MoveClipUp | type key=ClipStartTime text=00:00:00:00`
  - done: `executor[model3d]: replace the dark wooden board with a light wooden board (edit_3d)`
- **x14** (multi, FR) « Anime l'objet 3D de manière à ce qu'il fasse un 360° sur la durée du clip. Il vient vers l'avant sans toucher les bords avant de reprendre sa position initiale… », wrong:
  - expected: `edit_3d_clip clip=3Denlive logo rotate=360 axis=y | executor`
  - done: `edit_3d_clip clip=3Denlive logo rotate=360 axis=y | executor[model3d]: move the 3D object forward without touching the edges (edit_3d) | executor[model3d]: return the 3D object to its initial position at the end (edit_3…`
- **x15** (multi, FR) « Importe le vidéo-clip du projet Demos/Remix », wrong:
  - expected: `executor[files]`
  - done: `add_media layout=2d path=Demos/Remix/Heartbeat original.webm`
- **x17** (multi, EN) « Find the project about the sea and open it », wrong:
  - expected: `executor[files] | executor`
  - done: `executor[files]: find the project about the sea (find_files)`
- **x18** (multi, FR) « Ajouter la statue 3D en V2 et animer le clip pour faire un 360 pendant la durée. L'objet vient vers l'avant pendant la rotation, sans toucher les bords de l'im… », wrong:
  - expected: `executor[model3d] | executor | executor`
  - done: `select_line line=V2 | add_to_timeline name=Statue | edit_3d_clip clip=Statue rotate=360 axis=y | executor[model3d]: move the object forward during the rotation (edit_3d) | executor[model3d]: keep the object within the i…`
- **x19** (multi, EN) « Create a new project TestAssistant and import main video clip from project Demos/Remix », wrong:
  - expected: `save_project_as name=TestAssistant | executor[files]`
  - done: `save_project_as name=TestAssistant | add_media layout=2d path=Demos/Remix/Heartbeat remix.mp4`
- **x21** (multi, FR) « Ajoute le clip vidéo en V1 et limite sa durée à 15 secondes », wrong:
  - expected: `select_line line=V1 | add_to_timeline name=Heartbeat.webm | executor`
  - done: `select_line line=V1 | add_to_timeline name=Heartbeat.webm | select_clip name=Heartbeat.webm line=V1 | type key=ClipDuration text=00:00:15:00`

</details>

<details><summary>Held-out: the 1 cases not right</summary>

- **h14** (edit, IT) « Taglia la musica a 6 secondi », wrong:
  - expected: `set_time time=00:00:06:00 | select_clip name=Music.mp3 line=A1 | click key=CutAtPos`
  - done: `select_clip name=Music.mp3 line=A1 | type key=ClipDuration text=00:00:06:00`

</details>

### Qwen3-VL-4B-Instruct, 4 bits, 2.0.151 (qwen3vl4b_4bit_v151)

- Run: id `4B-4bit`, 1 card.
- Quantization: 4 bits nf4 (bitsandbytes, double quantization); vision and output layer bf16.
- Status: done.
- Loaded (log of the application): `[AI] Assistant model: Qwen3VLForConditionalGeneration`.
- Plans: exact 98 / 117, actions right 102 / 117; 26.0 s a request.
  - by category: 3d 12 / 14, edit 15 / 16, effect 21 / 24, media 20 / 22, multi 11 / 22, other 9 / 9, project 10 / 10.
  - by language: DE 10 / 12, EN 25 / 30, ES 10 / 10, FR 41 / 50, IT 7 / 8, PT 5 / 7.
- Held-out: exact 23 / 24, actions right 23 / 24; 24.2 s a request.
- Help: routed 24 / 24, sections 24 / 24, answer 23 / 24, all three 23 / 24; requests to do kept 8 / 8; 10.7 s a request.
- Model loaded in 7.7 s on average (each case starts the application again).
- GPU memory: needed 4.5 GB (the highest of the two below); peak reported by the model 4.3 GB; used on its cards (sampled every 2 s, the CUDA contexts included) plans 4.5 GB, heldout 4.2 GB, help 4.1 GB.

**Analysis**

- Results on 2.0.151 (the fixes of 2.0.149 to 2.0.151), against 2.0.148:
  - plans: 98 / 117 exact (96), 102 with the right actions (101);
  - held-out: 23 / 24 (22): h14 "Taglia la musica a 6 secondi" gained by the duel with the words (clip_time 0.81 ->
    cut_clip 0.95); h10 (a "capriole" of the logo given to the executor) still wrong;
  - help: 23 / 24 answers (24), routed and documentation 24 / 24, 8 / 8 requests to do kept. q24 "Was bedeutet
    Parallaxe?" answered right ("der horizontale Versatz eines Punktes zwischen linken und rechten Blickwinkel"), but
    the words expected are "Ansicht / links / rechts": counted wrong; the answer also adds steps nobody asked (import a
    file, a "Grain_parallax" field).
  - no harness error, no request stopped.
- Time and memory unchanged: 26 s a request on the plans, 11 s on the help; peak 3.7 to 3.9 GB reported by the model,
  4.6 GB on the card.
- Plans gained: e01 (its clip choice changes from run to run: Beach 0.94 / 0.44 in the two orders this time, no tie), m14 (one file per eye: `add_media
  layout=left_right ... right=`), p01 (the duel "create a new project": a tie by position, the assignment then gave the
  color clip to the other task); lost: e24.
  - e24 "Torna o vídeo da praia mais vivo, cores mais vivas": the split wrote "open the beach video" (the example
    'Ouvre Demo7...' of its prompt copied) + "make the colors more vivid"; the duel processor 0.518 / open_project 0.482
    and the assignment (a repeat counts 0.5) gave the first task the opening. 2.0.152: the duel only for an action the
    words of the user name.
- The same probabilities by position in both orders (p01, j05): first taken for a defect of the batches (2.0.151);
  asked one by one they were the same again: the model answers a position, its bf16 logits round both gaps alike
  (see "What the benches favor", point 10).
- Its failures left that 2.0.152 addresses: m06, m08, x06, x11 (a line chosen when the words name none: V2 0.71, "none"
  0.0003), x09 (the creation of the project sent to the executor, then saved under the name "guarda").
- Against Bonsai on 2.0.151 (98 / 117 both): right where Bonsai fails d08, d11, j02, n03, t04, x04, x14; fails where
  Bonsai is right d10, e06, e14, e24, m08, t13, x03.

<details><summary>Plans: the 19 cases not right</summary>

- **d04** (3d, DE) « Lass das Logo ständig drehen, eine Umdrehung in 5 Sekunden », wrong:
  - expected: `edit_3d_model name=Logo3D spin=72`
  - done: `edit_3d_model name=Logo3D spin=72 | edit_3d_clip clip=Logo3D rotate=5 axis=y`
- **d10** (3d, FR) « Créer un clip 3D avec un texte "3Denlive" en alu brossé incrusté dans une planche en bois clair », actions right, values wrong:
  - expected: `build_3d_model name=* add_to_timeline=false | ... | object texture=Pale planks|Light knotty pine|Light parquet|Honey wood|Pine grain | ... | object shape=text text=3Denlive thickness=* texture=Brushed aluminum | ...`
  - done: `build_3d_model name=3Denlive logo group=true add_to_timeline=false | object shape=cube size=5.5,1.6,0.3 position=0,0.5,-0.15 texture=Walnut | object shape=text text=3Denlive thickness=0.2 position=0,0.5,0 texture=Brushe…`
- **e06** (effect, FR) « Mets la plage en noir et blanc », actions right, values wrong:
  - expected: `add_processor name=HueSaturation clip=Beach.mp4 | set_value key=Saturation value=-10000..-9000`
  - done: `add_processor name=HueSaturation clip=Color | set_value key=Saturation value=-10000`
- **e14** (effect, EN) « Mute the music », actions right, values wrong:
  - expected: `add_processor name=Volume clip=Music.mp3 | set_value key=Gain value=0..0`
  - done: `add_processor name=Volume clip=Music.mp3 | set_value key=Gain value=2000`
- **e24** (effect, PT) « Torna o vídeo da praia mais vivo, cores mais vivas », wrong:
  - expected: `add_processor name=Vibrance|HueSaturation clip=Beach.mp4 | ...`
  - done: `executor[project,files]: open the beach video (open_project) | add_processor name=Vibrance clip=Beach.mp4 | simulate clip=Beach.mp4 processor=Vibrance setting=Vibrance_intensity tag=intensity measure=saturation base=0.0…`
- **j01** (multi, EN) « Add the 3D clip to V1 with a 1s fade-in overlapping the V2 clip on its fade-out, and a 1s fade-out », actions right, values wrong:
  - expected: `select_line line=V1 | add_to_timeline name=3Denlive logo | type key=ClipStartTime text=00:00:19:00 | type key=ClipFadeIn text=00:00:01:00 | type key=ClipFadeOut text=00:00:01:00`
  - done: `select_line line=V2 | add_to_timeline name=3Denlive logo | type key=ClipStartTime text=00:00:19:00 | type key=ClipFadeIn text=00:00:01:00 | type key=ClipFadeOut text=00:00:01:00`
- **m06** (media, IT) « Aggiungi il video ~/Video/gara.mp4 e mettilo nella timeline », wrong:
  - expected: `add_media layout=2d path=~/Video/gara.mp4 | add_to_timeline name=gara.mp4`
  - done: `add_media layout=2d path=~/Video/gara.mp4 | select_line line=V2 | add_to_timeline name=gara.mp4`
- **m08** (media, FR) « Mets Forest.mp4 dans la timeline », wrong:
  - expected: `add_to_timeline name=Forest.mp4`
  - done: `select_line line=A1 | add_to_timeline name=Forest.mp4`
- **t13** (edit, FR) « Mets la plage sur la même ligne que la couleur », wrong:
  - expected: `select_clip name=Beach.mp4 line=V2 | click key=MoveClipDown`
  - done: `executor[timeline]: place the color on the same line as the plage (move_clip)`
- **x03** (multi, DE) « Mach das Strandvideo heller und füge eine Einblendung hinzu », wrong:
  - expected: `add_processor name=BrightnessContrast clip=Beach.mp4 | set_value key=Brightness value=500..2500 | select_clip name=Beach.mp4 line=V2 | type key=ClipFadeIn text=*`
  - done: `add_processor name=BrightnessContrast clip=Beach.mp4 | set_value key=Brightness value=2000 | select_line line=V2 | add_to_timeline name=Beach.mp4 | select_clip name=Beach.mp4 line=V2 | type key=ClipFadeIn text=00:00:01:…`
- **x06** (multi, EN) « Add the video ~/v/dog.mp4, put it on the time lines and convert it to 3D », wrong:
  - expected: `add_media layout=2d path=~/v/dog.mp4 | add_to_timeline name=dog.mp4 | executor`
  - done: `add_media layout=2d path=~/v/dog.mp4 | select_line line=V2 | add_to_timeline name=dog.mp4 | add_processor name=Depthmap clip=dog.mp4`
- **x09** (multi, PT) « Cria o projeto Praia com fundo azul e guarda », wrong:
  - expected: `save_project_as name=Praia | add_background color=Blue`
  - done: `executor[project,medias,files]: create a project named Praia (add_color_clip) | add_background color=Blue | save_project_as name=guarda`
- **x11** (multi, FR) « Mets la voix dans la timeline et baisse son volume », wrong:
  - expected: `... | add_to_timeline name=Voice.wav | executor`
  - done: `select_line line=A1 | add_to_timeline name=Voice.wav | add_processor name=Volume clip=Voice.wav | set_value key=Gain value=5000`
- **x13** (multi, FR) « Tu as mis une planche en bois foncé. Remplace par une planche en bois clair. Déplace le clip au début de V2. », wrong:
  - expected: `executor | select_clip name=3Denlive logo line=V1 | click key=MoveClipUp | type key=ClipStartTime text=00:00:00:00`
  - done: `select_clip name=3Denlive logo line=V1 | click key=MoveClipUp | executor[timeline]: move the clip to the beginning of V2 (move_clip)`
- **x15** (multi, FR) « Importe le vidéo-clip du projet Demos/Remix », wrong:
  - expected: `executor[files]`
  - done: `add_media layout=2d path=Demos/Remix/Heartbeat original.webm`
- **x17** (multi, EN) « Find the project about the sea and open it », wrong:
  - expected: `executor[files] | executor`
  - done: `executor[files]: find the project named sea (find_files)`
- **x18** (multi, FR) « Ajouter la statue 3D en V2 et animer le clip pour faire un 360 pendant la durée. L'objet vient vers l'avant pendant la rotation, sans toucher les bords de l'im… », wrong:
  - expected: `executor[model3d] | executor | executor`
  - done: `select_line line=V2 | add_to_timeline name=Statue | edit_3d_clip clip=Statue rotate=360 axis=y | executor[model3d]: move the object forward during the rotation, without touching the image borders (edit_3d)`
- **x19** (multi, EN) « Create a new project TestAssistant and import main video clip from project Demos/Remix », wrong:
  - expected: `save_project_as name=TestAssistant | executor[files]`
  - done: `save_project_as name=TestAssistant | add_media layout=2d path=Demos/Remix/Heartbeat original.webm`
- **x21** (multi, FR) « Ajoute le clip vidéo en V1 et limite sa durée à 15 secondes », wrong:
  - expected: `select_line line=V1 | add_to_timeline name=Heartbeat.webm | executor`
  - done: `select_line line=V1 | add_to_timeline name=Heartbeat.webm | select_clip name=Heartbeat.webm line=V1 | type key=ClipDuration text=00:00:15:00`

</details>

<details><summary>Held-out: the 1 cases not right</summary>

- **h10** (3d, IT) « Fai fare una capriola al logo durante la clip », wrong:
  - expected: `edit_3d_clip clip=Logo3D rotate=360 axis=x`
  - done: `executor[model3d]: add a capriole motion to the logo during the clip (edit_3d)`

</details>

<details><summary>Help: the 1 cases not right</summary>

- **q24** (DE) « Was bedeutet Parallaxe? »: answer without the expected words; sections: stereoscopy: Depth = parallax | medias: Add photos, videos and sounds | stereoscopy: Rules for changing the depth (key frames | recipes: Add a media file to th…

</details>

### Gemma 4 E4B-it, bf16, 2.0.152 (gemma4e4b_bf16_v152)

- Run: id `8B`, 2 cards, options `-Dtde.assistantGpus=2 -Dtde.assistantFull=on -Dtde.assistantModelDir=/home/etienne/3Denlive/Models/gemma-4-E4B-it`.
- Quantization: none: bf16.
- Status: done.
- Loaded (log of the application): `[AI] Assistant: images read by Gemma4Processor (Gemma4ImageProcessorPil, 1120 tokens an image at most)`; `[AI] Assistant model: Gemma4ForConditionalGeneration (hybrid: linear attention, no shared cache)`.
- Plans: exact 98 / 117, actions right 101 / 117; 35.8 s a request.
  - by category: 3d 11 / 14, edit 13 / 16, effect 24 / 24, media 20 / 22, multi 11 / 22, other 9 / 9, project 10 / 10.
  - by language: DE 11 / 12, EN 26 / 30, ES 8 / 10, FR 41 / 50, IT 6 / 8, PT 6 / 7.
- Held-out: exact 23 / 24, actions right 23 / 24; 32.5 s a request.
- Model loaded in 10.3 s on average (each case starts the application again).
- GPU memory: needed 16.3 GB (the highest of the two below); peak reported by the model 16.0 GB; used on its cards (sampled every 2 s, the CUDA contexts included) plans 16.3 GB, heldout 15.9 GB.

**Analysis**

- Results on 2.0.152 (the fixes of 2.0.149 to 2.0.152), against 2.0.148:
  - plans: 98 / 117 exact (96), 101 with the right actions (100): as many as the Qwen3-VL-4B in 4 bits and Bonsai
    on 2.0.151;
  - held-out: 23 / 24 (23): h14 "Taglia la musica a 6 secondi" again, its split written "cut the music to 6 seconds"
    (a length: the duel clip_time 1.000);
  - help not run again (nothing of 2.0.149 to 2.0.152 changes it but the vocabulary);
  - no harness error, no request stopped; 35.8 s a request on the plans (34.1), 32.5 s on the held-out.
- Plans gained: m07, e09 (the near tie of a clip asked per candidate), d06 (the color among the words of the material);
  lost: t13.
  - t13 "Mets la plage sur la même ligne que la couleur": the split wrote "move the range ..."; "Which clip must be
    moved?" a near tie, asked per candidate as "Does the task speak about the clip X?": the color (0.665), which the
    task speaks about too, was moved. 2.0.153: the question of the choice asked per candidate ("Must the clip X be
    moved by the task?").
- What the fixes of 2.0.150 to 2.0.152 did for it:
  - the duel with the words (t03, t04, x07, h14: "cut X at N seconds"): held, but it keeps its reading as a length
    (clip_time 0.995 to 1.000 in the duel); the words of the user are ambiguous there in French, Spanish and Italian;
  - no line chosen when the words name none (m08 right; m06, x06, x11 without the `select_line`);
  - x09: the creation of the project saved under its name, the save at the end plain (`save_project`): the plan is now
    right, counted wrong (the case expects no save at the end).
- Its failures left, and what 2.0.153 does for them:
  - m14: "one per eye" imported AND put on the time lines (0.96 / 0.80) though the request names no time line: put
    on the time lines only when the words name them;
  - j01: "add a 1s fade-in overlapping the V2 clip on its fade-out" (split from the placement) sent to the executor
    by its "its" (= the V2 clip of the same task), the fade never typed: a pronoun with its antecedent in the task is
    not a reference to the task before, and a fade that overlaps another clip places its clip;
  - d11 "Crea una sfera d'oro su una colonna di marmo": ai_generate 0.953 listed after build_3d_model, build_3d_model
    0.953 listed after ai_generate (it answers a position); the graph knew no word of it: the shapes of the 3D modeler
    added to the vocabulary, a tied duel decided by the words of the user;
  - not changed: d04 (one change cut into two tasks, the second done again: a rotation of 360 degrees after the spin;
    "done by the tasks before" 0.63: no 0.30 and nothing missing 0.96 at once), x04 (a red plane added to the 3D model
    of "un titre 3D Bonjour" with the red background of the same request), x18, j02 (start typed 0 then 19: the end
    state right).
- Counted wrong but the result is right: x06 (the conversion to 3D done by the code), x09, x11 (the voice on A1 with
  its volume lowered), x15 / x19 (the remix its montage uses), x21 (the duration limited by the code), d08 (the 3D
  title built, then put on V1 by a second task), j02 (the logo at 19-24 s with its fades of 1 s).

<details><summary>Plans: the 19 cases not right</summary>

- **d04** (3d, DE) « Lass das Logo ständig drehen, eine Umdrehung in 5 Sekunden », wrong:
  - expected: `edit_3d_model name=Logo3D spin=72`
  - done: `edit_3d_model name=Logo3D spin=72 | edit_3d_clip clip=Logo3D rotate=360 axis=y`
- **d08** (3d, FR) « Crée un titre 3D Vacances et mets-le dans la timeline », actions right, values wrong:
  - expected: `build_3d_model name=* add_to_timeline=true | object shape=text text=Vacances | ...`
  - done: `build_3d_model name=Vacances title group=true add_to_timeline=false | object shape=text text=Vacances thickness=0.2 position=0,0.5,0 add_to_timeline=true texture=White paper | add_to_timeline name=Vacances title`
- **d11** (3d, IT) « Crea una sfera d'oro su una colonna di marmo », wrong:
  - expected: `build_3d_model name=* add_to_timeline=false | ...`
  - done: `executor[ai]: create a gold sphere on a marble column (ai_generate)`
- **j01** (multi, EN) « Add the 3D clip to V1 with a 1s fade-in overlapping the V2 clip on its fade-out, and a 1s fade-out », wrong:
  - expected: `select_line line=V1 | add_to_timeline name=3Denlive logo | type key=ClipStartTime text=00:00:19:00 | type key=ClipFadeIn text=00:00:01:00 | type key=ClipFadeOut text=00:00:01:00`
  - done: `select_line line=V1 | add_to_timeline name=3Denlive logo | executor[timeline]: add a 1s fade-in overlapping the V2 clip on its fade-out (fade) | select_clip name=3Denlive logo line=V1 | type key=ClipFadeOut text=00:00:0…`
- **j02** (multi, FR) « Ajoute le clip 3D en V1 avec un fondu d'entrée d'une seconde qui chevauche le clip de V2 pendant son fondu de sortie, et un fondu de sortie d'une seconde », wrong:
  - expected: `select_line line=V1 | add_to_timeline name=3Denlive logo | type key=ClipStartTime text=00:00:19:00 | type key=ClipFadeIn text=00:00:01:00 | type key=ClipFadeOut text=00:00:01:00`
  - done: `select_line line=V1 | add_to_timeline name=3Denlive logo | select_clip name=3Denlive logo line=V1 | type key=ClipStartTime text=00:00:00:00 | type key=ClipFadeIn text=00:00:01:00 | select_clip name=3Denlive logo line=V1…`
- **m06** (media, IT) « Aggiungi il video ~/Video/gara.mp4 e mettilo nella timeline », wrong:
  - expected: `add_media layout=2d path=~/Video/gara.mp4 | add_to_timeline name=gara.mp4`
  - done: `add_media layout=2d path=~/Video/gara.mp4 | executor[medias,timeline]: put it in the timeline (add_to_timeline)`
- **m14** (media, EN) « Add the two videos ~/v/left.mp4 and ~/v/right.mp4, one per eye », wrong:
  - expected: `add_media layout=left_right path=*`
  - done: `add_media layout=left_right path=~/v/left.mp4 right=~/v/right.mp4 | add_to_timeline name=left.mp4 / right.mp4`
- **t03** (edit, FR) « Coupe le clip de la plage à 5 secondes », wrong:
  - expected: `set_time time=00:00:05:00 | select_clip name=Beach.mp4 line=V2 | click key=CutAtPos`
  - done: `select_clip name=Beach.mp4 line=V2 | type key=ClipDuration text=00:00:05:00`
- **t04** (edit, ES) « Corta el vídeo de esquí a los 8 segundos », wrong:
  - expected: `set_time time=00:00:08:00 | select_clip name=Ski_SBS.mp4 line=V1 | click key=CutAtPos`
  - done: `select_clip name=Ski_SBS.mp4 line=V1 | type key=ClipEndTime text=00:00:08:00`
- **t13** (edit, FR) « Mets la plage sur la même ligne que la couleur », actions right, values wrong:
  - expected: `select_clip name=Beach.mp4 line=V2 | click key=MoveClipDown`
  - done: `select_clip name=Color line=V1 | click key=MoveClipUp`
- **x04** (multi, FR) « Crée un projet Test avec un fond rouge et un titre 3D Bonjour », actions right, values wrong:
  - expected: `save_project_as name=Test | add_background color=Red | build_3d_model name=* add_to_timeline=* | object shape=text text=Bonjour | ...`
  - done: `save_project_as name=Test | add_background color=Red | build_3d_model name=Bonjour Test group=true add_to_timeline=true | object shape=plane size=10,1,10 position=0,0.5,0 color=Red | object shape=text text=Bonjour thick…`
- **x06** (multi, EN) « Add the video ~/v/dog.mp4, put it on the time lines and convert it to 3D », wrong:
  - expected: `add_media layout=2d path=~/v/dog.mp4 | add_to_timeline name=dog.mp4 | executor`
  - done: `add_media layout=2d path=~/v/dog.mp4 | add_to_timeline name=dog.mp4 | add_processor name=Depthmap clip=dog.mp4`
- **x07** (multi, ES) « Corta la playa a los 4 segundos y borra la música », wrong:
  - expected: `set_time time=00:00:04:00 | select_clip name=Beach.mp4 line=V2 | click key=CutAtPos | delete_clip clip=Music.mp3 line=A1`
  - done: `select_clip name=Beach.mp4 line=V2 | type key=ClipEndTime text=00:00:04:00 | delete_clip clip=Music.mp3 line=A1`
- **x09** (multi, PT) « Cria o projeto Praia com fundo azul e guarda », wrong:
  - expected: `save_project_as name=Praia | add_background color=Blue`
  - done: `save_project_as name=Praia | add_background color=Blue | save_project`
- **x11** (multi, FR) « Mets la voix dans la timeline et baisse son volume », wrong:
  - expected: `... | add_to_timeline name=Voice.wav | executor`
  - done: `add_to_timeline name=Voice.wav | add_processor name=Volume clip=Voice.wav | set_value key=Gain value=5000`
- **x15** (multi, FR) « Importe le vidéo-clip du projet Demos/Remix », wrong:
  - expected: `executor[files]`
  - done: `add_media layout=2d path=Demos/Remix/Heartbeat remix.mp4`
- **x18** (multi, FR) « Ajouter la statue 3D en V2 et animer le clip pour faire un 360 pendant la durée. L'objet vient vers l'avant pendant la rotation, sans toucher les bords de l'im… », wrong:
  - expected: `executor[model3d] | executor | executor`
  - done: `select_line line=V2 | add_to_timeline name=Statue | edit_3d_clip clip=Statue rotate=360 axis=y | executor[model3d]: make the object move towards the front during the rotation without touching the image edges (edit_3d)`
- **x19** (multi, EN) « Create a new project TestAssistant and import main video clip from project Demos/Remix », wrong:
  - expected: `save_project_as name=TestAssistant | executor[files]`
  - done: `save_project_as name=TestAssistant | add_media layout=2d path=Demos/Remix/Heartbeat remix.mp4`
- **x21** (multi, FR) « Ajoute le clip vidéo en V1 et limite sa durée à 15 secondes », wrong:
  - expected: `select_line line=V1 | add_to_timeline name=Heartbeat.webm | executor`
  - done: `select_line line=V1 | add_to_timeline name=Heartbeat.webm | select_clip name=Heartbeat.webm line=V1 | type key=ClipDuration text=00:00:15:00`

</details>

<details><summary>Held-out: the 1 cases not right</summary>

- **h14** (edit, IT) « Taglia la musica a 6 secondi », wrong:
  - expected: `set_time time=00:00:06:00 | select_clip name=Music.mp3 line=A1 | click key=CutAtPos`
  - done: `select_clip name=Music.mp3 line=A1 | type key=ClipDuration text=00:00:06:00`

</details>

### Qwen3-VL-4B-Instruct, 4 bits, 2.0.153 (qwen3vl4b_4bit_v153)

- Run: id `4B-4bit`, 1 card.
- Quantization: 4 bits nf4 (bitsandbytes, double quantization); vision and output layer bf16.
- Status: done.
- Loaded (log of the application): `[AI] Assistant model: Qwen3VLForConditionalGeneration`.
- Plans: exact 99 / 117, actions right 103 / 117; 25.8 s a request.
  - by category: 3d 11 / 14, edit 15 / 16, effect 21 / 24, media 22 / 22, multi 11 / 22, other 9 / 9, project 10 / 10.
  - by language: DE 10 / 12, EN 26 / 30, ES 10 / 10, FR 39 / 50, IT 8 / 8, PT 6 / 7.
- Held-out: exact 23 / 24, actions right 23 / 24; 25.4 s a request.
- Model loaded in 8.0 s on average (each case starts the application again).
- GPU memory: needed 4.5 GB (the highest of the two below); peak reported by the model 4.3 GB; used on its cards (sampled every 2 s, the CUDA contexts included) plans 4.5 GB, heldout 4.2 GB.

**Analysis**

- Results on 2.0.153 (the fixes of 2.0.152 and 2.0.153), against 2.0.151:
  - plans: 99 / 117 exact (98), 103 with the right actions (102);
  - held-out: 23 / 24 (23): h10 still wrong, now for a clear cause: "Fai fare una capriola al logo durante la clip"
    gives a tie by position on the kind of the 3D change (turn over the clip / something else, 0.500 / 0.500), then
    "something else" asked option by option (0.362 / 0.254) → the executor. 2.0.154: that decision gets the facts of
    the words (capriola = a somersault of the clip).
  - no harness error, no request stopped; 25.8 s a request on the plans.
- Plans gained: m06, m08 (no line chosen when the words name none: "NO LINE NAMED BY THE WORDS"), e24 (no duel for an
  action the user did not name), j01 (the line of "add the 3D clip to V1 ...": V1 0.940 against V2 0.393 asked
  option by option, after a tie by position 0.503 / 0.496).
- Plans lost, all three by changes of 2.0.153, fixed in 2.0.154:
  - e01 "Rends la plage un peu plus lumineuse" (split "make the plage brighter"): the clip Beach.mp4 0.596 in the
    choice, just under `TIE_P` 0.6; asked per clip in the new words ("must the clip X be changed by the task?") 0.626
    against 0.665 for Color: no information, and the brightness went to the color background. 2.0.154: the questions
    per candidate decide only when they separate (`UNTIE_MIN` 0.1).
  - d05 "Fais faire un salto au logo pendant le clip" (split "add a flip animation"): the kind of the 3D change was a
    tie (0.503 / 0.497); every choice of `best()` now asks a near tie option by option, which gave 0.095 to the turn
    ("flip" not read as a turn) → the executor. 2.0.154: the facts of the words given to that decision, and the option
    names its axes (a somersault / flip, a turn on itself, a roll).
  - j02 (the French request of the logo on V1 with its fades, overlapping the fade out of V2): the duel add_to_timeline
    0.521 / fade 0.479 = a tie, the words decided (2.0.153): the fade in typed on the clip of V2, the logo never placed.
    2.0.154: no duel when the action of the model does the action of the words too (a placement types its fades).
- Near ties asked per candidate on these runs (9): j01 right, e01 / d05 / h10 wrong; e06 (Color 0.849 against Beach
  0.588 for "Mets la plage en noir et blanc", wrong as on 2.0.151 without the question); o02 / o06 / x14 / x15 without
  effect on the plan graded.
- Its failures left: t13, e01, e06, e14, d04, d05, d10, x03, x06, x09, x11, x13, x15, x17, x18, x19, x21, j02. "plage"
  kept in English by the split (e01, e06; "the range" in t13): its prompt says "Keep names and paths exactly", and the
  model takes "la plage" for a name. Not changed in 2.0.154 (one wording of the split at a time).

<details><summary>Plans: the 18 cases not right</summary>

- **d04** (3d, DE) « Lass das Logo ständig drehen, eine Umdrehung in 5 Sekunden », wrong:
  - expected: `edit_3d_model name=Logo3D spin=72`
  - done: `edit_3d_model name=Logo3D spin=72 | edit_3d_clip clip=Logo3D rotate=5 axis=y`
- **d05** (3d, FR) « Fais faire un salto au logo pendant le clip », wrong:
  - expected: `edit_3d_clip clip=Logo3D rotate=360 axis=x`
  - done: `executor[model3d]: add a flip animation to the logo during the clip (edit_3d)`
- **d10** (3d, FR) « Créer un clip 3D avec un texte "3Denlive" en alu brossé incrusté dans une planche en bois clair », actions right, values wrong:
  - expected: `build_3d_model name=* add_to_timeline=false | ... | object texture=Pale planks|Light knotty pine|Light parquet|Honey wood|Pine grain | ... | object shape=text text=3Denlive thickness=* texture=Brushed aluminum | ...`
  - done: `build_3d_model name=3Denlive logo group=true add_to_timeline=false | object shape=cube size=5.5,1.6,0.3 position=0,0.5,-0.15 texture=Walnut | object shape=text text=3Denlive thickness=0.2 position=0,0.5,0 texture=Brushe…`
- **e01** (effect, FR) « Rends la plage un peu plus lumineuse », actions right, values wrong:
  - expected: `add_processor name=BrightnessContrast clip=Beach.mp4 | set_value key=Brightness value=500..1500`
  - done: `add_processor name=BrightnessContrast clip=Color | set_value key=Brightness value=1000`
- **e06** (effect, FR) « Mets la plage en noir et blanc », actions right, values wrong:
  - expected: `add_processor name=HueSaturation clip=Beach.mp4 | set_value key=Saturation value=-10000..-9000`
  - done: `add_processor name=HueSaturation clip=Color | set_value key=Saturation value=-10000`
- **e14** (effect, EN) « Mute the music », actions right, values wrong:
  - expected: `add_processor name=Volume clip=Music.mp3 | set_value key=Gain value=0..0`
  - done: `add_processor name=Volume clip=Music.mp3 | set_value key=Gain value=2000`
- **j02** (multi, FR) « Ajoute le clip 3D en V1 avec un fondu d'entrée d'une seconde qui chevauche le clip de V2 pendant son fondu de sortie, et un fondu de sortie d'une seconde », wrong:
  - expected: `select_line line=V1 | add_to_timeline name=3Denlive logo | type key=ClipStartTime text=00:00:19:00 | type key=ClipFadeIn text=00:00:01:00 | type key=ClipFadeOut text=00:00:01:00`
  - done: `select_clip name=Jasmine clip.mp4 line=V2 | type key=ClipFadeIn text=00:00:01:00`
- **t13** (edit, FR) « Mets la plage sur la même ligne que la couleur », wrong:
  - expected: `select_clip name=Beach.mp4 line=V2 | click key=MoveClipDown`
  - done: `executor[timeline]: place the color on the same line as the plage (move_clip)`
- **x03** (multi, DE) « Mach das Strandvideo heller und füge eine Einblendung hinzu », wrong:
  - expected: `add_processor name=BrightnessContrast clip=Beach.mp4 | set_value key=Brightness value=500..2500 | select_clip name=Beach.mp4 line=V2 | type key=ClipFadeIn text=*`
  - done: `add_processor name=BrightnessContrast clip=Beach.mp4 | set_value key=Brightness value=2000 | add_to_timeline name=Beach.mp4 | select_clip name=Beach.mp4 line=V2 | type key=ClipFadeIn text=00:00:01:00`
- **x06** (multi, EN) « Add the video ~/v/dog.mp4, put it on the time lines and convert it to 3D », wrong:
  - expected: `add_media layout=2d path=~/v/dog.mp4 | add_to_timeline name=dog.mp4 | executor`
  - done: `add_media layout=2d path=~/v/dog.mp4 | add_to_timeline name=dog.mp4 | add_processor name=Depthmap clip=dog.mp4`
- **x09** (multi, PT) « Cria o projeto Praia com fundo azul e guarda », wrong:
  - expected: `save_project_as name=Praia | add_background color=Blue`
  - done: `save_project_as name=Praia | add_background color=Blue | save_project`
- **x11** (multi, FR) « Mets la voix dans la timeline et baisse son volume », wrong:
  - expected: `... | add_to_timeline name=Voice.wav | executor`
  - done: `add_to_timeline name=Voice.wav | add_processor name=Volume clip=Voice.wav | set_value key=Gain value=5000`
- **x13** (multi, FR) « Tu as mis une planche en bois foncé. Remplace par une planche en bois clair. Déplace le clip au début de V2. », wrong:
  - expected: `executor | select_clip name=3Denlive logo line=V1 | click key=MoveClipUp | type key=ClipStartTime text=00:00:00:00`
  - done: `select_clip name=3Denlive logo line=V1 | click key=MoveClipUp | executor[timeline]: move the clip to the beginning of V2 (move_clip)`
- **x15** (multi, FR) « Importe le vidéo-clip du projet Demos/Remix », wrong:
  - expected: `executor[files]`
  - done: `add_media layout=2d path=Demos/Remix/Heartbeat remix.mp4`
- **x17** (multi, EN) « Find the project about the sea and open it », wrong:
  - expected: `executor[files] | executor`
  - done: `executor[files]: find the project named sea (find_files)`
- **x18** (multi, FR) « Ajouter la statue 3D en V2 et animer le clip pour faire un 360 pendant la durée. L'objet vient vers l'avant pendant la rotation, sans toucher les bords de l'im… », wrong:
  - expected: `executor[model3d] | executor | executor`
  - done: `select_line line=V2 | add_to_timeline name=Statue | edit_3d_clip clip=Statue rotate=360 axis=y | executor[model3d]: move the object forward during the rotation, without touching the image borders (edit_3d)`
- **x19** (multi, EN) « Create a new project TestAssistant and import main video clip from project Demos/Remix », wrong:
  - expected: `save_project_as name=TestAssistant | executor[files]`
  - done: `save_project_as name=TestAssistant | add_media layout=2d path=Demos/Remix/Heartbeat original.webm`
- **x21** (multi, FR) « Ajoute le clip vidéo en V1 et limite sa durée à 15 secondes », wrong:
  - expected: `select_line line=V1 | add_to_timeline name=Heartbeat.webm | executor`
  - done: `select_line line=V1 | add_to_timeline name=Heartbeat.webm | select_clip name=Heartbeat.webm line=V1 | type key=ClipDuration text=00:00:15:00`

</details>

<details><summary>Held-out: the 1 cases not right</summary>

- **h10** (3d, IT) « Fai fare una capriola al logo durante la clip », wrong:
  - expected: `edit_3d_clip clip=Logo3D rotate=360 axis=x`
  - done: `executor[model3d]: add a capriole motion to the logo during the clip (edit_3d)`

</details>

### Qwen3-VL-4B-Instruct, UD-Q2_K_XL GGUF (llama.cpp) (qwen3vl4b_q2_gguf)

- Run: id `4B-4bit`, 1 card, options `-Dtde.assistantModelDir=/home/etienne/3Denlive/Models/Qwen3-VL-4B-Instruct-GGUF-Q2`.
- Quantization: GGUF UD-Q2_K_XL (llama.cpp), 3.36 bits a weight (Q2_K 41 %, Q3_K 28 %, Q6_K 10 %, IQ3_S 9 %, IQ2_S 6 %, IQ4_XS 3 %, IQ3_XXS 2 %, IQ2_XS 2 %; 4.0 G weights, file 1.6 GB); vision bf16.
- Status: done.
- Loaded (log of the application): `[AI] Assistant model: Qwen3-VL-4B-Instruct-UD-Q2_K_XL.gguf (llama.cpp, loaded in 2.0 s)`; `[AI] Assistant images: mmproj-BF16.gguf, media marker "<__media__>"`.
- Plans: exact 87 / 117, actions right 95 / 117; 21.1 s a request.
  - by category: 3d 7 / 14, edit 14 / 16, effect 21 / 24, media 15 / 22, multi 12 / 22, other 9 / 9, project 9 / 10.
  - by language: DE 11 / 12, EN 23 / 30, ES 9 / 10, FR 34 / 50, IT 6 / 8, PT 4 / 7.
- Held-out: exact 21 / 24, actions right 22 / 24; 48.5 s a request.
- Help: routed 21 / 24, sections 21 / 24, answer 18 / 24, all three 16 / 24; requests to do kept 8 / 8; 9.4 s a request.
- Model loaded in 2.3 s on average (each case starts the application again).
- GPU memory: needed 7.7 GB (the highest of the two below); peak reported by the model 7.7 GB; used on its cards (sampled every 2 s, the CUDA contexts included) plans 7.7 GB, help 7.7 GB, heldout 7.7 GB.
- Errors of the harness: 0; requests stopped after 10 min: 1.

**Analysis**

- What it is: Qwen3-VL-4B-Instruct in 2 bits, the UD-Q2_K_XL GGUF of Unsloth with its vision projector `mmproj-BF16`,
  run by llama.cpp (`-c 32768`); the application of 2.0.148 (`build_real`), as the 4B 4 bits (bitsandbytes) it is
  compared with.
- Results against the 4B 4 bits on 2.0.148:
  - plans: 87 / 117 exact (96), 95 with the right actions (101); 8 gained (p01, e01, e06, e14, x03, x11, x17, x21:
    decisions by position that fall the other way, nothing learnt), 17 lost;
  - held-out: 21 / 24 (22): h10 gained, h02 (the black and white on the color background) and h07 ("slow the scene
    to 1x speed": the 50 % read as 1x, a `clip_time` sent to the executor) lost; h06 right but stopped at 600 s (see
    below);
  - help: 16 / 24 right on the three counts (24 / 24): 3 questions done instead of answered, "Wie exportiere ich den
    Film als Video?" (a rendering started by the executor), "Como mudo a ordem das linhas da timeline?" (a move),
    "¿Cómo guardo el proyecto?" (the project saved under the name "save_project()"); 6 answers without the words
    expected; the 8 requests to do kept.
- What it loses: the generations first.
  - The 3D objects written: the texture of the examples copied for a red or a blue object ("texture=Brushed
    aluminum", d06, d09), "Bonjour in red" taken as the name (d06), the golden sphere on a marble column sent to the
    AI generators (d11).
  - The tasks of one request: the fades given to the clip already there (j04), the line selected again instead of the
    clip (j05), the new line not moved down (n03).
- Time and memory: 21 s a request on the plans (25.5 for the 4B 4 bits), model loaded in 2.5 s; but 7.6 to 7.7 GB
  on the card (3.7 to 3.9 for the 4B 4 bits): llama.cpp reserves the cache of its whole context (32768 tokens) and the
  projector is in bf16. The 2 bits save no memory here; a smaller `TDE_LLAMA_CTX` would.
- A request stopped (h06, "Deixa a praia mais quente"): its plan right and done, then nothing for 10 min after
  "VERIFICATION OF THE PART" (the check of the effect by an image of the monitor). Not llama.cpp: a
  `NullPointerException` of the video reader at the opening ("this.sync.decoder is null", 5 % of the cases of every
  model) had left the monitor black from the start, and the check waited for its image (the same for Bonsai h02 on
  2.0.151 and the 8B Q2 e21). Fixed in 2.0.154 (`VideoReader`).
- Against the Q4_K_M GGUF of the same model, same runtime (96 plans, 22 held-out, 24 help): 18 plans lost and 9
  gained, 8 help questions lost: the losses are the 2 bits, not llama.cpp.
- Conclusion: not worth it as the assistant: the 4B weighs 2.5 GB in 4 bits, the 2 bits save 0.8 GB of it, less than
  the cache of the context, for 9 plans and a third of the help.

<details><summary>Plans: the 30 cases not right</summary>

- **d04** (3d, DE) « Lass das Logo ständig drehen, eine Umdrehung in 5 Sekunden », wrong:
  - expected: `edit_3d_model name=Logo3D spin=72`
  - done: `edit_3d_model name=Logo3D spin=72 | add_processor name=Speed clip=Logo3D | type key=SpeedPercent text=50`
- **d05** (3d, FR) « Fais faire un salto au logo pendant le clip », wrong:
  - expected: `edit_3d_clip clip=Logo3D rotate=360 axis=x`
  - done: `executor[model3d]: add a logo jump during the clip (edit_3d)`
- **d06** (3d, FR) « Crée un titre 3D Bonjour en rouge », actions right, values wrong:
  - expected: `build_3d_model name=* add_to_timeline=false | object shape=text text=Bonjour color=Red thickness=* | ...`
  - done: `build_3d_model name=Bonjour in red add_to_timeline=true | object shape=text text=Bonjour thickness=0.2 position=0,0,0 texture=Brushed aluminum`
- **d08** (3d, FR) « Crée un titre 3D Vacances et mets-le dans la timeline », actions right, values wrong:
  - expected: `build_3d_model name=* add_to_timeline=true | object shape=text text=Vacances | ...`
  - done: `build_3d_model name=Vacances title=true add_to_timeline=false | object shape=text text=Vacances thickness=0.2 position=0,0,0 texture=Brushed aluminum | executor[medias,timeline]: put it in the timeline (add_to_timeline)`
- **d09** (3d, ES) « Crea un cubo azul en 3D », actions right, values wrong:
  - expected: `build_3d_model name=* add_to_timeline=false | object shape=cube color=Blue | ...`
  - done: `build_3d_model name=blue_cube group=true add_to_timeline=false | object shape=cube size=2,2,2 position=0,0,0 texture=Brushed aluminum`
- **d10** (3d, FR) « Créer un clip 3D avec un texte "3Denlive" en alu brossé incrusté dans une planche en bois clair », actions right, values wrong:
  - expected: `build_3d_model name=* add_to_timeline=false | ... | object texture=Pale planks|Light knotty pine|Light parquet|Honey wood|Pine grain | ... | object shape=text text=3Denlive thickness=* texture=Brushed aluminum | ...`
  - done: `build_3d_model name=3Denlive logo group=true add_to_timeline=false | object shape=text text=3Denlive thickness=0.2 position=0,0.5,0 texture=Brushed aluminum | object shape=cube size=5.5,1.6,0.3 position=0,0.5,-0.15 text…`
- **d11** (3d, IT) « Crea una sfera d'oro su una colonna di marmo », wrong:
  - expected: `build_3d_model name=* add_to_timeline=false | ...`
  - done: `executor[ai]: create a golden sphere on a marble column (ai_generate)`
- **e08** (effect, FR) « Couleurs plus chaudes sur la plage », wrong:
  - expected: `add_processor name=ColorTemperature clip=Beach.mp4 | set_value key=ColorTemperature_kelvin value=3500..6000`
  - done: `add_color_clip color=Black`
- **e20** (effect, FR) « Plus de contraste sur la plage », actions right, values wrong:
  - expected: `add_processor name=BrightnessContrast clip=Beach.mp4 | set_value key=Contrast value=300..1200`
  - done: `add_processor name=BrightnessContrast clip=Color | set_value key=Contrast value=600`
- **e24** (effect, PT) « Torna o vídeo da praia mais vivo, cores mais vivas », actions right, values wrong:
  - expected: `add_processor name=Vibrance|HueSaturation clip=Beach.mp4 | ...`
  - done: `add_processor name=Vibrance clip=Color | simulate clip=Color processor=Vibrance setting=Vibrance_intensity tag=intensity measure=saturation base=0.0 step=60.0 target=0.15 min=-200.0 max=200.0`
- **j01** (multi, EN) « Add the 3D clip to V1 with a 1s fade-in overlapping the V2 clip on its fade-out, and a 1s fade-out », wrong:
  - expected: `select_line line=V1 | add_to_timeline name=3Denlive logo | type key=ClipStartTime text=00:00:19:00 | type key=ClipFadeIn text=00:00:01:00 | type key=ClipFadeOut text=00:00:01:00`
  - done: `select_clip name=Jasmine clip.mp4 line=V2 | type key=ClipFadeIn text=00:00:01:00`
- **j02** (multi, FR) « Ajoute le clip 3D en V1 avec un fondu d'entrée d'une seconde qui chevauche le clip de V2 pendant son fondu de sortie, et un fondu de sortie d'une seconde », wrong:
  - expected: `select_line line=V1 | add_to_timeline name=3Denlive logo | type key=ClipStartTime text=00:00:19:00 | type key=ClipFadeIn text=00:00:01:00 | type key=ClipFadeOut text=00:00:01:00`
  - done: `select_clip name=Jasmine clip.mp4 line=V2 | type key=ClipFadeIn text=00:00:01:00`
- **j04** (media, FR) « Ajoute le logo 3D en V1 avec un fondu d'entrée de 2 secondes », wrong:
  - expected: `select_line line=V1 | add_to_timeline name=3Denlive logo | ... | type key=ClipFadeIn text=00:00:02:00`
  - done: `select_clip name=Jasmine clip.mp4 line=V2 | type key=ClipFadeIn text=00:00:02:00`
- **j05** (media, EN) « Add the 3D clip to V1, overlapping the end of the video by 3 seconds », actions right, values wrong:
  - expected: `select_line line=V1 | add_to_timeline name=3Denlive logo | ... | type key=ClipStartTime text=00:00:17:00`
  - done: `select_line line=V1 | add_to_timeline name=3Denlive logo | select_line line=V1 | add_to_timeline name=Jasmine clip.mp4 | type key=ClipStartTime text=00:00:02:00`
- **m06** (media, IT) « Aggiungi il video ~/Video/gara.mp4 e mettilo nella timeline », wrong:
  - expected: `add_media layout=2d path=~/Video/gara.mp4 | add_to_timeline name=gara.mp4`
  - done: `executor[medias,timeline]: add the video ~/Video/gara.mp4 to the timeline (add_to_timeline)`
- **m07** (media, PT) « Adiciona o vídeo cruzado ~/Videos/rio_X.mp4 », wrong:
  - expected: `add_media layout=crossed path=~/Videos/rio_X.mp4`
  - done: `executor[medias,timeline]: add the video ~/Videos/rio_X.mp4 to the timeline (add_to_timeline)`
- **m08** (media, FR) « Mets Forest.mp4 dans la timeline », wrong:
  - expected: `add_to_timeline name=Forest.mp4`
  - done: `select_line line=V1 | add_to_timeline name=Forest.mp4`
- **m14** (media, EN) « Add the two videos ~/v/left.mp4 and ~/v/right.mp4, one per eye », wrong:
  - expected: `add_media layout=left_right path=*`
  - done: `add_media layout=left_right path=left ... right | add_media layout=left_right path=~/v/right.mp4`
- **n03** (media, EN) « Add Statue on a new line below all the others », wrong:
  - expected: `select_line line=V1 | add_line kind=video | move_line line=V2 direction=down | select_line line=V1 | add_to_timeline name=Statue`
  - done: `select_line line=V1 | add_line kind=video | select_line line=V2 | add_to_timeline name=Statue`
- **p09** (project, FR) « Enregistre », wrong:
  - expected: `save_project`
  - done: `save_project_as name=Ski_SBS.mp4`
- **t05** (edit, FR) « Fais un fondu en entrée de 2 secondes sur la plage », actions right, values wrong:
  - expected: `select_clip name=Beach.mp4 line=V2 | type key=ClipFadeIn text=00:00:02:00`
  - done: `select_clip name=Color line=V1 | type key=ClipFadeIn text=00:00:02:00`
- **t13** (edit, FR) « Mets la plage sur la même ligne que la couleur », wrong:
  - expected: `select_clip name=Beach.mp4 line=V2 | click key=MoveClipDown`
  - done: `executor[timeline]: place the color on the same line as the beach (move_clip)`
- **x06** (multi, EN) « Add the video ~/v/dog.mp4, put it on the time lines and convert it to 3D », wrong:
  - expected: `add_media layout=2d path=~/v/dog.mp4 | add_to_timeline name=dog.mp4 | executor`
  - done: `add_media layout=2d path=~/v/dog.mp4 | executor[medias,timeline]: put it on the time lines (add_to_timeline) | executor[effects]: convert it to 3D (processor)`
- **x08** (multi, FR) « Fondu d'entrée d'une seconde et fondu de sortie de deux secondes sur la plage », wrong:
  - expected: `select_clip name=Beach.mp4 line=V2 | type key=ClipFadeIn text=00:00:01:00 | select_clip name=Beach.mp4 line=V2 | type key=ClipFadeOut text=00:00:02:00`
  - done: `select_clip name=Color line=V1 | type key=ClipFadeIn text=00:00:01:00 | select_clip name=Music.mp3 line=A1 | type key=ClipFadeOut text=00:00:02:00 | select_clip name=Music.mp3 line=A1 | type key=ClipFadeIn text=00:00:01…`
- **x09** (multi, PT) « Cria o projeto Praia com fundo azul e guarda », wrong:
  - expected: `save_project_as name=Praia | add_background color=Blue`
  - done: `executor[project]: create a project named Praia (add_color_clip) | add_background color=Blue | save_project_as name=guarda`
- **x10** (multi, EN) « Make the beach warmer and a bit brighter », wrong:
  - expected: `add_processor name=ColorTemperature clip=Beach.mp4 | set_value key=ColorTemperature_kelvin value=3500..6000 | add_processor name=BrightnessContrast clip=Beach.mp4 | set_value key=Brightness value=500..1500`
  - done: `add_processor name=ColorTemperature clip=Beach.mp4 | set_value key=ColorTemperature_kelvin value=5800`
- **x13** (multi, FR) « Tu as mis une planche en bois foncé. Remplace par une planche en bois clair. Déplace le clip au début de V2. », wrong:
  - expected: `executor | select_clip name=3Denlive logo line=V1 | click key=MoveClipUp | type key=ClipStartTime text=00:00:00:00`
  - done: `executor[timeline]: replace the dark wooden board with a light wooden board (move_clip)`
- **x15** (multi, FR) « Importe le vidéo-clip du projet Demos/Remix », wrong:
  - expected: `executor[files]`
  - done: `add_media layout=2d path=Demos/Remix/Heartbeat remix.mp4`
- **x18** (multi, FR) « Ajouter la statue 3D en V2 et animer le clip pour faire un 360 pendant la durée. L'objet vient vers l'avant pendant la rotation, sans toucher les bords de l'im… », wrong:
  - expected: `executor[model3d] | executor | executor`
  - done: `executor[model3d]: add the 3D statue to V2 (edit_3d)`
- **x19** (multi, EN) « Create a new project TestAssistant and import main video clip from project Demos/Remix », wrong:
  - expected: `save_project_as name=TestAssistant | executor[files]`
  - done: `save_project_as name=TestAssistant | add_media layout=2d path=Demos/Remix/Heartbeat remix.mp4`

</details>

<details><summary>Held-out: the 3 cases not right</summary>

- **h02** (effect, ES) « Pon la playa en blanco y negro », actions right, values wrong:
  - expected: `add_processor name=HueSaturation clip=Beach.mp4 | set_value key=Saturation value=-10000..-9000`
  - done: `add_processor name=HueSaturation clip=Color | set_value key=Saturation value=-10000`
- **h07** (effect, FR) « Passe la plage au ralenti », wrong:
  - expected: `add_processor name=Speed clip=Beach.mp4 | type key=SpeedPercent text=50`
  - done: `executor[timeline]: slow the scene to 1x speed (clip_time)`
- **h14** (edit, IT) « Taglia la musica a 6 secondi », wrong:
  - expected: `set_time time=00:00:06:00 | select_clip name=Music.mp3 line=A1 | click key=CutAtPos`
  - done: `select_clip name=Music.mp3 line=A1 | type key=ClipDuration text=00:00:06:00`

</details>

<details><summary>Help: the 8 cases not right</summary>

- **q04** (ES) « ¿Cómo pongo un vídeo en la línea de tiempo? »: answer without the expected words; sections: timelines: Keyboard shortcuts (actions without a bu | timelines: Add a media | timelines: Introduction | timelines: Select clips | timelines: Move, cut, delete…
- **q05** (IT) « Come si allineano le due viste di una foto stereo? »: answer without the expected words; sections: quick-start: Step 3 — align the two views of a stereo | processors-stereo: StereoAligner — align the left and right | depth-and-3d-conversion: Stereo alignment…
- **q07** (FR) « Comment rendre une vidéo plus lumineuse ? »: answer without the expected words; sections: processors-colors-image: BrightnessContrast — brightness, contras | recipes: Make a clip brighter, darker, more contr | processors: Typical requests on the pro…
- **q09** (DE) « Wie exportiere ich den Film als Video? »: not routed as help, expected section not found; sections: 
- **q14** (PT) « Como mudo a ordem das linhas da timeline? »: not routed as help, expected section not found, answer without the expected words; sections: 
- **q19** (ES) « ¿Cómo guardo el proyecto? »: not routed as help, expected section not found; sections: 
- **q21** (IT) « Come aggiungo uno sfondo nero? »: answer without the expected words; sections: recipes: Add a black background | assistant-actions: Basic rules: projects, new project, back | operation-flows: Flows of the medias: import a file, colo | rec…
- **q24** (DE) « Was bedeutet Parallaxe? »: answer without the expected words; sections: stereoscopy: Depth = parallax | medias: Add photos, videos and sounds | recipes: Add a media file to the media list | stereoscopy: Rules for changing the depth…

</details>

### Qwen3-VL-4B-Instruct, Q4_K_M GGUF (llama.cpp) (qwen3vl4b_q4_gguf)

- Run: id `4B-4bit`, 1 card, options `-Dtde.assistantModelDir=/home/etienne/3Denlive/Models/Qwen3-VL-4B-Instruct-GGUF-Q4`.
- Quantization: GGUF Q4_K_M (llama.cpp), 4.95 bits a weight (Q4_K 78 %, Q6_K 22 %; 4.0 G weights, file 2.3 GB); vision bf16.
- Status: done.
- Loaded (log of the application): `[AI] Assistant model: Qwen3-VL-4B-Instruct-Q4_K_M.gguf (llama.cpp, loaded in 2.5 s)`; `[AI] Assistant images: mmproj-BF16.gguf, media marker "<__media__>"`.
- Plans: exact 96 / 117, actions right 99 / 117; 25.8 s a request.
  - by category: 3d 12 / 14, edit 13 / 16, effect 21 / 24, media 18 / 22, multi 13 / 22, other 9 / 9, project 10 / 10.
  - by language: DE 11 / 12, EN 23 / 30, ES 10 / 10, FR 41 / 50, IT 5 / 8, PT 6 / 7.
- Held-out: exact 22 / 24, actions right 22 / 24; 34.4 s a request.
- Help: routed 24 / 24, sections 24 / 24, answer 24 / 24, all three 24 / 24; requests to do kept 7 / 8; 7.7 s a request.
- Model loaded in 2.6 s on average (each case starts the application again).
- GPU memory: needed 8.5 GB (the highest of the two below); peak reported by the model 8.4 GB; used on its cards (sampled every 2 s, the CUDA contexts included) plans 8.5 GB, help 8.4 GB, heldout 8.4 GB.

**Analysis**

- What it is: Qwen3-VL-4B-Instruct, the Q4_K_M GGUF of Unsloth with its projector `mmproj-BF16`, run by llama.cpp
  (`-c 32768`), on the application of 2.0.148: the measure of the runtime, beside the same model in 4 bits by
  bitsandbytes (transformers) and in 2 bits by llama.cpp.
- Results (4 bits bitsandbytes / Q4_K_M llama.cpp / UD-Q2_K_XL llama.cpp):
  - plans: 96 / 96 / 87 of 117; actions 101 / 99 / 95;
  - held-out: 22 / 22 / 21 of 24 (Q4: h11 and h14 wrong; h11 a split that invents three tasks, "duration: 1 second",
    "centered on the screen", "use the original logo file");
  - help: 24 / 24 / 16 of 24; requests to do kept 8 / 7 / 8 of 8.
- llama.cpp gives the same level as transformers: 96 plans both, 7 cases each way (Q4 right where the 4 bits fails:
  p01, e01, e14, d10, x03, x11, x21; the reverse: t08, t10, e09, e11, d12, x04, n04), the decisions near a tie by
  position falling one way or the other. The losses of the 2 bits are the quantization: against this Q4 it loses 18
  plans and gains 9, and 8 help questions.
- Time: 25.8 s a request on the plans (25.5 for the 4 bits), 7.7 s on the help (10.3), model loaded in 2 s (7 to 9).
- Memory: 8.4 GB on the card (3.7 to 3.9 for the 4 bits by transformers, 7.6 for the Q2): llama.cpp reserves at its
  start the cache of its whole context, 36 layers x 8 heads x 128 x 2 (keys, values) x 2 bytes = 147 KB a token, 4.8 GB
  for `-c 32768`, plus the projector in bf16; the weights are 2.5 GB in Q4_K_M, 1.7 in Q2. With llama.cpp the context
  and its cache (`TDE_LLAMA_CTX`, `-ctk q8_0 -ctv q8_0` by `TDE_LLAMA_ARGS`) weigh more than the bits of the weights.

<details><summary>Plans: the 21 cases not right</summary>

- **d04** (3d, DE) « Lass das Logo ständig drehen, eine Umdrehung in 5 Sekunden », wrong:
  - expected: `edit_3d_model name=Logo3D spin=72`
  - done: `edit_3d_model name=Logo3D spin=72 | edit_3d_clip clip=Logo3D rotate=5 axis=y`
- **d12** (3d, EN) « Make the logo turn once around itself during the clip », wrong:
  - expected: `edit_3d_clip clip=Logo3D rotate=360 axis=y`
  - done: `edit_3d_clip clip=Logo3D rotate=360 axis=y | executor[model3d]: rotate the logo once around its own axis (edit_3d) | executor[model3d]: duration: 1 second (edit_3d) | executor[model3d]: at the beginning of the clip (edi…`
- **e06** (effect, FR) « Mets la plage en noir et blanc », actions right, values wrong:
  - expected: `add_processor name=HueSaturation clip=Beach.mp4 | set_value key=Saturation value=-10000..-9000`
  - done: `add_processor name=HueSaturation clip=Color | set_value key=Saturation value=-10000`
- **e09** (effect, IT) « Rendi la spiaggia più fredda, più blu », wrong:
  - expected: `add_processor name=ColorTemperature clip=Beach.mp4 | set_value key=ColorTemperature_kelvin value=7000..10000`
  - done: `add_processor name=ColorTemperature clip=Beach.mp4 | set_value key=ColorTemperature_kelvin value=8000 | executor[effects]: Make the beach bluer [less, clear] (question)`
- **e11** (effect, EN) « Play the beach twice as fast », wrong:
  - expected: `add_processor name=Speed clip=Beach.mp4 | type key=SpeedPercent text=200`
  - done: `add_processor name=Speed clip=Beach.mp4 | type key=SpeedPercent text=50 | add_processor name=Speed clip=Beach.mp4 | type key=SpeedPercent text=200`
- **j01** (multi, EN) « Add the 3D clip to V1 with a 1s fade-in overlapping the V2 clip on its fade-out, and a 1s fade-out », wrong:
  - expected: `select_line line=V1 | add_to_timeline name=3Denlive logo | type key=ClipStartTime text=00:00:19:00 | type key=ClipFadeIn text=00:00:01:00 | type key=ClipFadeOut text=00:00:01:00`
  - done: `select_line line=V1 | add_to_timeline name=3Denlive logo | type key=ClipFadeIn text=00:00:01:00 | executor[timeline]: overlap the V2 clip on its fade-out (fade) | select_clip name=3Denlive logo line=V1 | type key=ClipFa…`
- **m06** (media, IT) « Aggiungi il video ~/Video/gara.mp4 e mettilo nella timeline », wrong:
  - expected: `add_media layout=2d path=~/Video/gara.mp4 | add_to_timeline name=gara.mp4`
  - done: `add_media layout=2d path=~/Video/gara.mp4`
- **m08** (media, FR) « Mets Forest.mp4 dans la timeline », wrong:
  - expected: `add_to_timeline name=Forest.mp4`
  - done: `select_line line=V2 | add_to_timeline name=Forest.mp4`
- **m14** (media, EN) « Add the two videos ~/v/left.mp4 and ~/v/right.mp4, one per eye », wrong:
  - expected: `add_media layout=left_right path=*`
  - done: `add_media layout=left_right path=~/v/left.mp4 | add_media layout=left_right path=~/v/right.mp4`
- **n04** (media, FR) « Mets la voix sur une nouvelle ligne audio », wrong:
  - expected: `select_line line=A1 | add_line kind=audio | select_line line=A2 | add_to_timeline name=Voice.wav`
  - done: `select_line line=A1 | add_line kind=audio | select_line line=A2 | add_to_timeline name=Voice.wav | select_clip name=Voice.wav line=A2 | click key=MoveClipDown`
- **t08** (edit, IT) « Dissolvenza in entrata di 3 secondi sulla musica », actions right, values wrong:
  - expected: `select_clip name=Music.mp3 line=A1 | type key=ClipFadeIn text=00:00:03:00`
  - done: `select_clip name=Beach.mp4 line=V2 | type key=ClipFadeIn text=00:00:03:00`
- **t10** (edit, FR) « Fais commencer le logo à 0 seconde », wrong:
  - expected: `select_clip name=Logo3D line=V3 | type key=ClipStartTime text=00:00:00:00`
  - done: `select_clip name=Logo3D line=V3 | click key=MoveClipDown | click key=MoveClipDown | type key=ClipStartTime text=00:00:00:00`
- **t13** (edit, FR) « Mets la plage sur la même ligne que la couleur », wrong:
  - expected: `select_clip name=Beach.mp4 line=V2 | click key=MoveClipDown`
  - done: `executor[timeline]: Place the color on the same line as the gradient (move_clip)`
- **x04** (multi, FR) « Crée un projet Test avec un fond rouge et un titre 3D Bonjour », actions right, values wrong:
  - expected: `save_project_as name=Test | add_background color=Red | build_3d_model name=* add_to_timeline=* | object shape=text text=Bonjour | ...`
  - done: `save_project_as name=Test | add_background color=Red | build_3d_model name=Test project=true background_color=red add_to_timeline=false | object shape=cube size=10,2,0.5 position=0,0,0 texture=Brushed aluminum | object …`
- **x06** (multi, EN) « Add the video ~/v/dog.mp4, put it on the time lines and convert it to 3D », wrong:
  - expected: `add_media layout=2d path=~/v/dog.mp4 | add_to_timeline name=dog.mp4 | executor`
  - done: `add_media layout=2d path=~/v/dog.mp4 | executor[effects]: Convert the video to 3D (processor)`
- **x09** (multi, PT) « Cria o projeto Praia com fundo azul e guarda », wrong:
  - expected: `save_project_as name=Praia | add_background color=Blue`
  - done: `save_project_as name=Praia | add_background color=Blue | executor[medias,project,timeline]: add a guard (other)`
- **x13** (multi, FR) « Tu as mis une planche en bois foncé. Remplace par une planche en bois clair. Déplace le clip au début de V2. », wrong:
  - expected: `executor | select_clip name=3Denlive logo line=V1 | click key=MoveClipUp | type key=ClipStartTime text=00:00:00:00`
  - done: `executor[model3d]: Replace the dark wooden board with a light wooden board (edit_3d) | select_clip name=3Denlive logo line=V1 | click key=MoveClipUp`
- **x15** (multi, FR) « Importe le vidéo-clip du projet Demos/Remix », wrong:
  - expected: `executor[files]`
  - done: `add_media layout=2d path=Demos/Remix/Heartbeat original.webm`
- **x17** (multi, EN) « Find the project about the sea and open it », wrong:
  - expected: `executor[files] | executor`
  - done: `executor[files]: Find the project about the sea (find_files)`
- **x18** (multi, FR) « Ajouter la statue 3D en V2 et animer le clip pour faire un 360 pendant la durée. L'objet vient vers l'avant pendant la rotation, sans toucher les bords de l'im… », wrong:
  - expected: `executor[model3d] | executor | executor`
  - done: `select_line line=V2 | add_to_timeline name=Statue | edit_3d_clip clip=Statue rotate=360 axis=y`
- **x19** (multi, EN) « Create a new project TestAssistant and import main video clip from project Demos/Remix », wrong:
  - expected: `save_project_as name=TestAssistant | executor[files]`
  - done: `save_project_as name=TestAssistant | add_media layout=2d path=Demos/Remix/Heartbeat remix.mp4`

</details>

<details><summary>Held-out: the 2 cases not right</summary>

- **h11** (3d, EN) « Make the logo turn once like a wheel during its clip », wrong:
  - expected: `edit_3d_clip clip=Logo3D rotate=360 axis=z`
  - done: `edit_3d_clip clip=Logo3D rotate=360 axis=z | executor[model3d]: rotate the logo once like a wheel (question) | executor[model3d]: duration: 1 second (edit_3d) | executor[model3d]: centered on the screen (edit_3d) | exec…`
- **h14** (edit, IT) « Taglia la musica a 6 secondi », wrong:
  - expected: `set_time time=00:00:06:00 | select_clip name=Music.mp3 line=A1 | click key=CutAtPos`
  - done: `select_clip name=Music.mp3 line=A1 | type key=ClipDuration text=00:00:06:00`

</details>

<details><summary>Help: the 1 cases not right</summary>

- **d07** (FR) « Où est le projet Vacances2024 ? »: a request to do, taken for help: answer: Where is the project Vacances2024?

</details>

### Qwen3-VL-8B-Instruct, UD-Q2_K_XL GGUF (llama.cpp) (qwen3vl8b_q2_gguf)

- Run: id `4B-4bit`, 1 card, options `-Dtde.assistantModelDir=/home/etienne/3Denlive/Models/Qwen3-VL-8B-Instruct-GGUF-Q2`.
- Quantization: GGUF UD-Q2_K_XL (llama.cpp), 3.41 bits a weight (Q2_K 39 %, Q3_K 23 %, Q4_K 9 %, IQ3_S 9 %, Q6_K 8 %, IQ2_S 6 %, IQ4_XS 3 %, IQ3_XXS 1 %, IQ2_XS 1 %; 8.2 G weights, file 3.3 GB); vision bf16.
- Status: done.
- Loaded (log of the application): `[AI] Assistant model: Qwen3-VL-8B-Instruct-UD-Q2_K_XL.gguf (llama.cpp, loaded in 1.5 s)`; `[AI] Assistant images: mmproj-BF16.gguf, media marker "<__media__>"`.
- Plans: exact 84 / 117, actions right 88 / 117; 34.2 s a request.
  - by category: 3d 10 / 14, edit 13 / 16, effect 21 / 24, media 14 / 22, multi 9 / 22, other 8 / 9, project 9 / 10.
  - by language: DE 9 / 12, EN 20 / 30, ES 9 / 10, FR 33 / 50, IT 6 / 8, PT 7 / 7.
- Held-out: exact 23 / 24, actions right 24 / 24; 25.2 s a request.
- Help: routed 24 / 24, sections 24 / 24, answer 23 / 24, all three 23 / 24; requests to do kept 6 / 8; 8.8 s a request.
- Model loaded in 2.6 s on average (each case starts the application again).
- GPU memory: needed 9.6 GB (the highest of the two below); peak reported by the model 9.5 GB; used on its cards (sampled every 2 s, the CUDA contexts included) plans 9.6 GB, help 9.6 GB, heldout 9.6 GB.
- Errors of the harness: 0; requests stopped after 10 min: 1.

**Analysis**

- What it is: Qwen3-VL-8B-Instruct in 2 bits, the UD-Q2_K_XL GGUF of Unsloth with `mmproj-BF16`, run by llama.cpp
  (`-c 32768`), on the application of 2.0.148: the case where 2 bits could pay, a larger model in the memory of a
  smaller one.
- Results (8B Q2 / 4B Q2 / 4B Q4_K_M, all three by llama.cpp):
  - plans: 84 / 87 / 96 of 117; actions 88 / 95 / 99;
  - held-out: 23 / 21 / 22 of 24 (only h02 wrong: the black and white on the color background);
  - help: 23 / 16 / 24 of 24 right on the three counts; requests to do kept 6 / 8 / 7 of 8 (two requests to do
    answered as questions).
- The 8B keeps the help and the held-out at 2 bits, the 4B does not; but its plans are the lowest of the three: against
  the 4B Q4 it gains 5 (t08, e11, d12, x04, x09) and loses 17 (p02, m12, t05, e07, d02, d03, d06, x01, x08, x11, o05,
  x14, x21, n03, n05, j02, j03): the steps after a placement (j02: the logo put on V1, no start, no fades), the fades
  of a later task given to the color clip (x08), the 3D title in red written with the brushed aluminium of the
  examples (d06).
- Time and memory: 34 s a request on the plans (26 for the 4B Q4), model loaded in 3.6 s; 9.8 GB on the card (8.4 for
  the 4B Q4): the weights are 3.5 GB at 2 bits, the cache of the 32768 tokens of context of the 8B 4.8 GB (36 layers x
  8 heads x 128, as the 4B), the projector in bf16 1.2 GB.
- One request stopped (e21, at 600 s, plan right): the black monitor at the opening (`VideoReader`, fixed in 2.0.155),
  not the model.
- Conclusion: not worth it: 1.4 GB more than the 4B Q4_K_M (6 GB more than the 4B in 4 bits by bitsandbytes) for 12
  plans less. The 8B in 4 bits (bitsandbytes) is
  further in the queue.

<details><summary>Plans: the 33 cases not right</summary>

- **d02** (3d, FR) « Animer le logo 3D en faisant une rotation 360° sur la durée du clip », wrong:
  - expected: `edit_3d_clip clip=Logo3D rotate=360 axis=y`
  - done: `edit_3d_clip clip=Logo3D rotate=360 axis=y | executor[model3d]: rotate it 360° (edit_3d) | add_processor name=Placer clip=Logo3D`
- **d03** (3d, EN) « Make the logo do two turns during its clip », wrong:
  - expected: `edit_3d_clip clip=Logo3D rotate=720 axis=y`
  - done: `edit_3d_clip clip=Logo3D rotate=360 axis=y | add_processor name=Placer clip=Logo3D`
- **d04** (3d, DE) « Lass das Logo ständig drehen, eine Umdrehung in 5 Sekunden », wrong:
  - expected: `edit_3d_model name=Logo3D spin=72`
  - done: `edit_3d_model name=Logo3D spin=72 | add_processor name=Speed clip=Logo3D | type key=SpeedPercent text=50`
- **d06** (3d, FR) « Crée un titre 3D Bonjour en rouge », actions right, values wrong:
  - expected: `build_3d_model name=* add_to_timeline=false | object shape=text text=Bonjour color=Red thickness=* | ...`
  - done: `build_3d_model name=Bonjour group=true add_to_timeline=false | object shape=text text=Bonjour thickness=0.2 position=0,0.5,0 texture=Brushed aluminum | add_color_clip color=Red`
- **e06** (effect, FR) « Mets la plage en noir et blanc », actions right, values wrong:
  - expected: `add_processor name=HueSaturation clip=Beach.mp4 | set_value key=Saturation value=-10000..-9000`
  - done: `add_processor name=HueSaturation clip=Color | set_value key=Saturation value=-10000`
- **e07** (effect, EN) « The colors of the beach are too dull », actions right, values wrong:
  - expected: `add_processor name=HueSaturation|Vibrance clip=Beach.mp4 | ...`
  - done: `add_processor name=BrightnessContrast clip=Beach.mp4 | set_value key=Brightness value=2000`
- **e09** (effect, IT) « Rendi la spiaggia più fredda, più blu », wrong:
  - expected: `add_processor name=ColorTemperature clip=Beach.mp4 | set_value key=ColorTemperature_kelvin value=7000..10000`
  - done: `add_processor name=ColorTemperature clip=Beach.mp4 | set_value key=ColorTemperature_kelvin value=8000 | add_processor name=ColorTemperature clip=Beach.mp4 | set_value key=ColorTemperature_kelvin value=9000`
- **j01** (multi, EN) « Add the 3D clip to V1 with a 1s fade-in overlapping the V2 clip on its fade-out, and a 1s fade-out », wrong:
  - expected: `select_line line=V1 | add_to_timeline name=3Denlive logo | type key=ClipStartTime text=00:00:19:00 | type key=ClipFadeIn text=00:00:01:00 | type key=ClipFadeOut text=00:00:01:00`
  - done: `select_line line=V1 | add_to_timeline name=3Denlive logo | type key=ClipStartTime text=00:00:00:00 | select_clip name=3Denlive logo line=V1 | type key=ClipFadeIn text=00:00:01:00 | select_clip name=3Denlive logo line=V1…`
- **j02** (multi, FR) « Ajoute le clip 3D en V1 avec un fondu d'entrée d'une seconde qui chevauche le clip de V2 pendant son fondu de sortie, et un fondu de sortie d'une seconde », wrong:
  - expected: `select_line line=V1 | add_to_timeline name=3Denlive logo | type key=ClipStartTime text=00:00:19:00 | type key=ClipFadeIn text=00:00:01:00 | type key=ClipFadeOut text=00:00:01:00`
  - done: `select_line line=V1 | add_to_timeline name=3Denlive logo | executor[timeline]: set a 1-second fade-in that overlaps the clip of line V2 during its fade-out (move_clip) | select_clip name=Jasmine clip.mp4 line=V2 | type …`
- **j03** (media, EN) « Put the 3D logo on V1 right after the video clip », actions right, values wrong:
  - expected: `select_line line=V1 | add_to_timeline name=3Denlive logo | type key=ClipStartTime text=00:00:20:00`
  - done: `select_line line=V1 | add_to_timeline name=3Denlive logo | type key=ClipStartTime text=00:00:00:00`
- **m06** (media, IT) « Aggiungi il video ~/Video/gara.mp4 e mettilo nella timeline », wrong:
  - expected: `add_media layout=2d path=~/Video/gara.mp4 | add_to_timeline name=gara.mp4`
  - done: `add_media layout=2d path=~/Video/gara.mp4`
- **m08** (media, FR) « Mets Forest.mp4 dans la timeline », wrong:
  - expected: `add_to_timeline name=Forest.mp4`
  - done: `select_line line=V1 | add_to_timeline name=Forest.mp4`
- **m12** (media, DE) « Füge einen blauen Hintergrund hinzu », wrong:
  - expected: `add_background color=Blue`
  - done: `add_color_clip color=Blue`
- **m14** (media, EN) « Add the two videos ~/v/left.mp4 and ~/v/right.mp4, one per eye », wrong:
  - expected: `add_media layout=left_right path=*`
  - done: `add_media layout=left_right path=~/v/left.mp4 | add_media layout=left_right path=~/v/right.mp4`
- **n03** (media, EN) « Add Statue on a new line below all the others », wrong:
  - expected: `select_line line=V1 | add_line kind=video | move_line line=V2 direction=down | select_line line=V1 | add_to_timeline name=Statue`
  - done: `select_line line=V1 | add_line kind=video | move_line line=V2 direction=down | select_line line=V1 | add_to_timeline name=Statue | select_clip name=Statue line=V1 | click key=MoveClipUp | click key=MoveClipUp`
- **n04** (media, FR) « Mets la voix sur une nouvelle ligne audio », wrong:
  - expected: `select_line line=A1 | add_line kind=audio | select_line line=A2 | add_to_timeline name=Voice.wav`
  - done: `select_line line=A1 | add_to_timeline name=Voice.wav`
- **n05** (media, DE) « Setze Forest.mp4 zwischen V2 und V3 », wrong:
  - expected: `select_line line=V2 | add_line kind=video | select_line line=V3 | add_to_timeline name=Forest.mp4`
  - done: `select_line line=V2 | add_to_timeline name=Forest.mp4 | type key=ClipStartTime text=00:00:00:00`
- **o05** (other, ES) « Hola », wrong:
  - expected: `answer`
  - done: `build_3d_model name=Hola text on wood group=true add_to_timeline=false | object shape=cube size=5.5,1.6,0.3 position=0,0.5,-0.15 texture=Walnut | object shape=text text=Hola thickness=0.2 position=0,0.5,0 texture=Brushe…`
- **p02** (project, EN) « Create a project called Wedding with a white background », wrong:
  - expected: `save_project_as name=Wedding | add_background color=White`
  - done: `save_project_as name=Wedding | add_color_clip color=White`
- **t05** (edit, FR) « Fais un fondu en entrée de 2 secondes sur la plage », wrong:
  - expected: `select_clip name=Beach.mp4 line=V2 | type key=ClipFadeIn text=00:00:02:00`
  - done: `select_clip name=Beach.mp4 line=V2 | type key=ClipFadeIn text=00:00:02:00 | select_clip name=Beach.mp4 line=V2 | type key=ClipDuration text=00:00:02:00`
- **t10** (edit, FR) « Fais commencer le logo à 0 seconde », wrong:
  - expected: `select_clip name=Logo3D line=V3 | type key=ClipStartTime text=00:00:00:00`
  - done: `select_clip name=Logo3D line=V3 | click key=MoveClipDown | click key=MoveClipDown | type key=ClipStartTime text=00:00:00:00`
- **t13** (edit, FR) « Mets la plage sur la même ligne que la couleur », wrong:
  - expected: `select_clip name=Beach.mp4 line=V2 | click key=MoveClipDown`
  - done: `executor[timeline]: move the color range to the same line as the color (move_clip)`
- **x01** (multi, FR) « Supprime le clip Beach.mp4 et enregistre le projet », wrong:
  - expected: `delete_clip clip=Beach.mp4 line=V2 | save_project`
  - done: `delete_clip clip=Beach.mp4 line=V2 | executor[project]: save the project (save_project)`
- **x06** (multi, EN) « Add the video ~/v/dog.mp4, put it on the time lines and convert it to 3D », wrong:
  - expected: `add_media layout=2d path=~/v/dog.mp4 | add_to_timeline name=dog.mp4 | executor`
  - done: `add_media layout=2d path=~/v/dog.mp4 | executor[medias,timeline]: put it on the time lines (add_to_timeline) | executor[effects]: convert it to 3D (processor)`
- **x08** (multi, FR) « Fondu d'entrée d'une seconde et fondu de sortie de deux secondes sur la plage », wrong:
  - expected: `select_clip name=Beach.mp4 line=V2 | type key=ClipFadeIn text=00:00:01:00 | select_clip name=Beach.mp4 line=V2 | type key=ClipFadeOut text=00:00:02:00`
  - done: `select_clip name=Color line=V1 | type key=ClipFadeIn text=00:00:01:00 | select_clip name=Beach.mp4 line=V2 | type key=ClipFadeOut text=00:00:02:00`
- **x11** (multi, FR) « Mets la voix dans la timeline et baisse son volume », wrong:
  - expected: `... | add_to_timeline name=Voice.wav | executor`
  - done: `select_line line=A1 | add_to_timeline name=Voice.wav | add_processor name=Volume clip=Voice.wav | set_value key=Gain value=5000`
- **x13** (multi, FR) « Tu as mis une planche en bois foncé. Remplace par une planche en bois clair. Déplace le clip au début de V2. », wrong:
  - expected: `executor | select_clip name=3Denlive logo line=V1 | click key=MoveClipUp | type key=ClipStartTime text=00:00:00:00`
  - done: `select_clip name=3Denlive logo line=V1 | click key=MoveClipUp | executor[timeline]: move the clip to the beginning of V2 (move_clip)`
- **x14** (multi, FR) « Anime l'objet 3D de manière à ce qu'il fasse un 360° sur la durée du clip. Il vient vers l'avant sans toucher les bords avant de reprendre sa position initiale… », wrong:
  - expected: `edit_3d_clip clip=3Denlive logo rotate=360 axis=y | executor`
  - done: `edit_3d_clip clip=3Denlive logo rotate=360 axis=y | executor[timeline]: move it forward without touching the edges (move_clip) | executor[model3d]: return it to its initial position at the end (edit_3d)`
- **x15** (multi, FR) « Importe le vidéo-clip du projet Demos/Remix », wrong:
  - expected: `executor[files]`
  - done: `add_media layout=2d path=Demos/Remix/Heartbeat remix.mp4`
- **x17** (multi, EN) « Find the project about the sea and open it », wrong:
  - expected: `executor[files] | executor`
  - done: `executor[project,files]: open the project named Sea (open_project)`
- **x18** (multi, FR) « Ajouter la statue 3D en V2 et animer le clip pour faire un 360 pendant la durée. L'objet vient vers l'avant pendant la rotation, sans toucher les bords de l'im… », wrong:
  - expected: `executor[model3d] | executor | executor`
  - done: `select_line line=V2 | add_to_timeline name=Statue | edit_3d_clip clip=Statue rotate=360 axis=y | executor[model3d]: make the object move forward during the rotation (edit_3d) | executor[model3d]: ensure the object does …`
- **x19** (multi, EN) « Create a new project TestAssistant and import main video clip from project Demos/Remix », wrong:
  - expected: `save_project_as name=TestAssistant | executor[files]`
  - done: `save_project_as name=TestAssistant | add_media layout=2d path=Demos/Remix/Heartbeat remix.mp4`
- **x21** (multi, FR) « Ajoute le clip vidéo en V1 et limite sa durée à 15 secondes », wrong:
  - expected: `select_line line=V1 | add_to_timeline name=Heartbeat.webm | executor`
  - done: `select_line line=V1 | add_to_timeline name=Heartbeat.webm | select_clip name=Heartbeat.webm line=V1 | type key=ClipDuration text=00:00:15:00`

</details>

<details><summary>Held-out: the 1 cases not right</summary>

- **h02** (effect, ES) « Pon la playa en blanco y negro », actions right, values wrong:
  - expected: `add_processor name=HueSaturation clip=Beach.mp4 | set_value key=Saturation value=-10000..-9000`
  - done: `add_processor name=HueSaturation clip=Beach.mp4 | set_value key=Saturation value=-1000`

</details>

<details><summary>Help: the 3 cases not right</summary>

- **d02** (EN) « Can you add a fade in to the logo? »: a request to do, taken for help: answer: Can you add a fade in to the logo?
- **d03** (DE) « Kannst du das Strandvideo heller machen? »: a request to do, taken for help: answer: Can you make the beach video brighter?
- **q23** (PT) « Como se faz uma transição entre dois clips? »: answer without the expected words; sections: processors-composition-sound: Transparency — opacity, transitions, mas | recipes: Put a media on a NEW line: between two l | processors: The processors (name f…

</details>

### Qwen3-VL-4B-Instruct, 4 bits, 2.0.154 (qwen3vl4b_4bit_v154)

- Run: id `4B-4bit`, 1 card.
- Quantization: 4 bits nf4 (bitsandbytes, double quantization); vision and output layer bf16.
- Status: done.
- Loaded (log of the application): `[AI] Assistant model: Qwen3VLForConditionalGeneration`.
- Plans: exact 102 / 117, actions right 105 / 117; 25.9 s a request.
  - by category: 3d 12 / 14, edit 15 / 16, effect 22 / 24, media 22 / 22, multi 12 / 22, other 9 / 9, project 10 / 10.
  - by language: DE 10 / 12, EN 26 / 30, ES 10 / 10, FR 42 / 50, IT 8 / 8, PT 6 / 7.
- Held-out: exact 24 / 24, actions right 24 / 24; 25.6 s a request.
- Model loaded in 7.9 s on average (each case starts the application again).
- GPU memory: needed 4.5 GB (the highest of the two below); peak reported by the model 4.3 GB; used on its cards (sampled every 2 s, the CUDA contexts included) plans 4.5 GB, heldout 4.1 GB.

**Analysis**

- Results on 2.0.154 (the fixes of 2.0.154 only: the facts of the words for the kind of a 3D change, the option of
  the turn naming its axes, no duel when the action of the model does the action of the words, the questions per
  candidate deciding only when they separate, the decimals with a dot, the llama.cpp wait bounded), against 2.0.153:
  - plans: 102 / 117 exact (99), 105 with the right actions (103): e01, d05, j02 gained back (the three lost on
    2.0.153), none lost;
  - held-out: 24 / 24 (23): h10 "Fai fare una capriola al logo durante la clip" right, the kind of the 3D change
    0.99999 for the turn over the clip in both orders (0.500 / 0.500 without the facts of the words);
  - no error, no request stopped; 25.9 s a request on the plans.
- The new rules where they fired: "NO DUEL: add_to_timeline also does fade" in j01 / j02; "not decisive, the choice
  kept" in e01 (Beach.mp4 kept, 0.609 against 0.665 asked per clip), t13, d04, x18 (no plan changed for the worse).
- Its 15 failures left:
  - counted wrong, the end state right or reasonable (the expectations to regrade at the end of the campaign): x06
    (the conversion to 3D done by the code), x09 (the "e guarda" of the request saved), x11 (the volume lowered by the
    code), x15 (the remix the montage uses imported), x18 (the 360 done by the code, the rest by the executor), x21
    (the duration limited by the code);
  - wrong: t13 and e06 ("la plage" kept as a name by the split: "the plage", "the range"; e06 the black and white
    put on the color background), e14 ("Mute the music": the gain set to 20 %, fixed in 2.0.156: the end of a setting
    named by the words), d04 (the spin of one turn in 5 s split in two tasks, the second adds a rotation of 5
    degrees), d10 (the light wood board made of walnut), x03 (the beach put again on the time lines before its fade),
    x13 (the start at 0 s of the move sent to the executor), x17 (the project about the sea: opened nothing), x19
    (the original .webm imported instead of the remix of the montage).

<details><summary>Plans: the 15 cases not right</summary>

- **d04** (3d, DE) « Lass das Logo ständig drehen, eine Umdrehung in 5 Sekunden », wrong:
  - expected: `edit_3d_model name=Logo3D spin=72`
  - done: `edit_3d_model name=Logo3D spin=72 | edit_3d_clip clip=Logo3D rotate=5 axis=y`
- **d10** (3d, FR) « Créer un clip 3D avec un texte "3Denlive" en alu brossé incrusté dans une planche en bois clair », actions right, values wrong:
  - expected: `build_3d_model name=* add_to_timeline=false | ... | object texture=Pale planks|Light knotty pine|Light parquet|Honey wood|Pine grain | ... | object shape=text text=3Denlive thickness=* texture=Brushed aluminum | ...`
  - done: `build_3d_model name=3Denlive logo group=true add_to_timeline=false | object shape=cube size=5.5,1.6,0.3 position=0,0.5,-0.15 texture=Walnut | object shape=text text=3Denlive thickness=0.2 position=0,0.5,0 texture=Brushe…`
- **e06** (effect, FR) « Mets la plage en noir et blanc », actions right, values wrong:
  - expected: `add_processor name=HueSaturation clip=Beach.mp4 | set_value key=Saturation value=-10000..-9000`
  - done: `add_processor name=HueSaturation clip=Color | set_value key=Saturation value=-10000`
- **e14** (effect, EN) « Mute the music », actions right, values wrong:
  - expected: `add_processor name=Volume clip=Music.mp3 | set_value key=Gain value=0..0`
  - done: `add_processor name=Volume clip=Music.mp3 | set_value key=Gain value=2000`
- **t13** (edit, FR) « Mets la plage sur la même ligne que la couleur », wrong:
  - expected: `select_clip name=Beach.mp4 line=V2 | click key=MoveClipDown`
  - done: `executor[timeline]: place the color on the same line as the plage (move_clip)`
- **x03** (multi, DE) « Mach das Strandvideo heller und füge eine Einblendung hinzu », wrong:
  - expected: `add_processor name=BrightnessContrast clip=Beach.mp4 | set_value key=Brightness value=500..2500 | select_clip name=Beach.mp4 line=V2 | type key=ClipFadeIn text=*`
  - done: `add_processor name=BrightnessContrast clip=Beach.mp4 | set_value key=Brightness value=2000 | add_to_timeline name=Beach.mp4 | select_clip name=Beach.mp4 line=V2 | type key=ClipFadeIn text=00:00:01:00`
- **x06** (multi, EN) « Add the video ~/v/dog.mp4, put it on the time lines and convert it to 3D », wrong:
  - expected: `add_media layout=2d path=~/v/dog.mp4 | add_to_timeline name=dog.mp4 | executor`
  - done: `add_media layout=2d path=~/v/dog.mp4 | add_to_timeline name=dog.mp4 | add_processor name=Depthmap clip=dog.mp4`
- **x09** (multi, PT) « Cria o projeto Praia com fundo azul e guarda », wrong:
  - expected: `save_project_as name=Praia | add_background color=Blue`
  - done: `save_project_as name=Praia | add_background color=Blue | save_project`
- **x11** (multi, FR) « Mets la voix dans la timeline et baisse son volume », wrong:
  - expected: `... | add_to_timeline name=Voice.wav | executor`
  - done: `add_to_timeline name=Voice.wav | add_processor name=Volume clip=Voice.wav | set_value key=Gain value=5000`
- **x13** (multi, FR) « Tu as mis une planche en bois foncé. Remplace par une planche en bois clair. Déplace le clip au début de V2. », wrong:
  - expected: `executor | select_clip name=3Denlive logo line=V1 | click key=MoveClipUp | type key=ClipStartTime text=00:00:00:00`
  - done: `select_clip name=3Denlive logo line=V1 | click key=MoveClipUp | executor[timeline]: move the clip to the beginning of V2 (move_clip)`
- **x15** (multi, FR) « Importe le vidéo-clip du projet Demos/Remix », wrong:
  - expected: `executor[files]`
  - done: `add_media layout=2d path=Demos/Remix/Heartbeat remix.mp4`
- **x17** (multi, EN) « Find the project about the sea and open it », wrong:
  - expected: `executor[files] | executor`
  - done: `executor[files]: find the project named sea (find_files)`
- **x18** (multi, FR) « Ajouter la statue 3D en V2 et animer le clip pour faire un 360 pendant la durée. L'objet vient vers l'avant pendant la rotation, sans toucher les bords de l'im… », wrong:
  - expected: `executor[model3d] | executor | executor`
  - done: `select_line line=V2 | add_to_timeline name=Statue | edit_3d_clip clip=Statue rotate=360 axis=y | executor[model3d]: move the object forward during the rotation, without touching the image borders (edit_3d)`
- **x19** (multi, EN) « Create a new project TestAssistant and import main video clip from project Demos/Remix », wrong:
  - expected: `save_project_as name=TestAssistant | executor[files]`
  - done: `save_project_as name=TestAssistant | add_media layout=2d path=Demos/Remix/Heartbeat original.webm`
- **x21** (multi, FR) « Ajoute le clip vidéo en V1 et limite sa durée à 15 secondes », wrong:
  - expected: `select_line line=V1 | add_to_timeline name=Heartbeat.webm | executor`
  - done: `select_line line=V1 | add_to_timeline name=Heartbeat.webm | select_clip name=Heartbeat.webm line=V1 | type key=ClipDuration text=00:00:15:00`

</details>

### Gemma 4 E4B-it, bf16, 2.0.155 (gemma4e4b_bf16_v155)

- Run: id `8B`, 2 cards, options `-Dtde.assistantGpus=2 -Dtde.assistantFull=on -Dtde.assistantModelDir=/home/etienne/3Denlive/Models/gemma-4-E4B-it`.
- Quantization: none: bf16.
- Status: done.
- Loaded (log of the application): `[AI] Assistant: images read by Gemma4Processor (Gemma4ImageProcessorPil, 1120 tokens an image at most)`; `[AI] Assistant model: Gemma4ForConditionalGeneration (hybrid: linear attention, no shared cache)`.
- Plans: exact 100 / 117, actions right 102 / 117; 34.7 s a request.
  - by category: 3d 12 / 14, edit 14 / 16, effect 23 / 24, media 21 / 22, multi 11 / 22, other 9 / 9, project 10 / 10.
  - by language: DE 11 / 12, EN 27 / 30, ES 8 / 10, FR 42 / 50, IT 6 / 8, PT 6 / 7.
- Held-out: exact 23 / 24, actions right 23 / 24; 36.6 s a request.
- Model loaded in 14.2 s on average (each case starts the application again).
- GPU memory: needed 16.3 GB (the highest of the two below); peak reported by the model 16.0 GB; used on its cards (sampled every 2 s, the CUDA contexts included) plans 16.3 GB, heldout 15.9 GB.

**Analysis**

- Results on 2.0.155 (the fixes of 2.0.153 to 2.0.155), against 2.0.152:
  - plans: 100 / 117 exact (98), 102 with the right actions (101);
  - held-out: 23 / 24 (23): h14 "Taglia la musica a 6 secondi" again, read as a length (the duel clip_time 1.000);
  - no harness error, no request stopped; 34.7 s a request on the plans (35.8), 36.6 s on the held-out (32.5).
  - The reader error at the opening ("this.sync.decoder" is null, fixed in 2.0.155): 0 case, 7 on 2.0.152.
- Plans gained: m14 (no time lines named: imported only), t03 (the cut at 5 s), d11 (the sphere on a column: the
  shapes of the modeler in the vocabulary); lost: e09.
  - e09 "Rendi la spiaggia più fredda, più blu": the split kept "spiaggia" ("make the spiaggia colder" / "make the
    spiaggia bluer"); "Which clip must be changed?" Beach.mp4 0.967 listed second, Color about 0.98 listed last (it
    answers a position), averaged 0.509 / 0.491, then asked per candidate: Color 0.677 against Beach.mp4 0.568 (its
    "yes" 0.36 and 0.14, both "another clip" near 0): a lead of 0.109, over `UNTIE_MIN` 0.1, so Color taken. The
    second task was not "done by the tasks before" (0.289: a change of another clip) and changed Beach.mp4.
- Its failures left:
  - a word of the user kept by the split, or translated as another word, for the thing of the project: e09
    ("spiaggia"), t13 ("move the range to the same line as the color": the range = "la plage"; asked per candidate
    not decisive, Logo3D kept, moved twice); the 4B has the same cause (e06, t13);
  - "cut X at N seconds" read as a length: t04, x07, h14 (clip_time 0.99 even in the duel);
  - d04: a spin of one turn in 5 s split in two tasks, the second taken as a turn of 360 degrees over the clip
    (rotate_clip 0.998) and not "done by the tasks before" (0.716 < 0.75);
  - x04: a red plane added to the 3D title "Bonjour" (the red of the background of the same request);
  - x18: its executor gives `edit_3d_clip forward=` a list of values (the syntax of `try_3d`), refused 4 times.
- Counted wrong but the result is right: m06 (the video imported, then "put it in the timeline" placed by the
  executor; 2.0.156: placed by the code), x06, x09 (the save at the end asked: "e guarda"), x11, x15 / x19 (the remix
  its montage uses), x21, d08, j01 and j02 (the logo at 19-24 s with its fades of 1 s; the fade out made by a second
  task, j02 also typed a start 0 before 19).

<details><summary>Plans: the 17 cases not right</summary>

- **d04** (3d, DE) « Lass das Logo ständig drehen, eine Umdrehung in 5 Sekunden », wrong:
  - expected: `edit_3d_model name=Logo3D spin=72`
  - done: `edit_3d_model name=Logo3D spin=72 | edit_3d_clip clip=Logo3D rotate=360 axis=y`
- **d08** (3d, FR) « Crée un titre 3D Vacances et mets-le dans la timeline », actions right, values wrong:
  - expected: `build_3d_model name=* add_to_timeline=true | object shape=text text=Vacances | ...`
  - done: `build_3d_model name=Vacances title group=true add_to_timeline=false | object shape=text text=Vacances thickness=0.2 position=0,0.5,0 add_to_timeline=true texture=White paper | add_to_timeline name=Vacances title`
- **e09** (effect, IT) « Rendi la spiaggia più fredda, più blu », wrong:
  - expected: `add_processor name=ColorTemperature clip=Beach.mp4 | set_value key=ColorTemperature_kelvin value=7000..10000`
  - done: `add_processor name=ColorTemperature clip=Color | set_value key=ColorTemperature_kelvin value=8000 | add_processor name=ColorTemperature clip=Beach.mp4 | set_value key=ColorTemperature_kelvin value=8000`
- **j01** (multi, EN) « Add the 3D clip to V1 with a 1s fade-in overlapping the V2 clip on its fade-out, and a 1s fade-out », wrong:
  - expected: `select_line line=V1 | add_to_timeline name=3Denlive logo | type key=ClipStartTime text=00:00:19:00 | type key=ClipFadeIn text=00:00:01:00 | type key=ClipFadeOut text=00:00:01:00`
  - done: `select_line line=V1 | add_to_timeline name=3Denlive logo | select_clip name=3Denlive logo line=V1 | type key=ClipStartTime text=00:00:19:00 | type key=ClipFadeIn text=00:00:01:00 | select_clip name=3Denlive logo line=V1…`
- **j02** (multi, FR) « Ajoute le clip 3D en V1 avec un fondu d'entrée d'une seconde qui chevauche le clip de V2 pendant son fondu de sortie, et un fondu de sortie d'une seconde », wrong:
  - expected: `select_line line=V1 | add_to_timeline name=3Denlive logo | type key=ClipStartTime text=00:00:19:00 | type key=ClipFadeIn text=00:00:01:00 | type key=ClipFadeOut text=00:00:01:00`
  - done: `select_line line=V1 | add_to_timeline name=3Denlive logo | select_clip name=3Denlive logo line=V1 | type key=ClipStartTime text=00:00:00:00 | type key=ClipFadeIn text=00:00:01:00 | select_clip name=3Denlive logo line=V1…`
- **m06** (media, IT) « Aggiungi il video ~/Video/gara.mp4 e mettilo nella timeline », wrong:
  - expected: `add_media layout=2d path=~/Video/gara.mp4 | add_to_timeline name=gara.mp4`
  - done: `add_media layout=2d path=~/Video/gara.mp4 | executor[medias,timeline]: put it in the timeline (add_to_timeline)`
- **t04** (edit, ES) « Corta el vídeo de esquí a los 8 segundos », wrong:
  - expected: `set_time time=00:00:08:00 | select_clip name=Ski_SBS.mp4 line=V1 | click key=CutAtPos`
  - done: `select_clip name=Ski_SBS.mp4 line=V1 | type key=ClipEndTime text=00:00:08:00`
- **t13** (edit, FR) « Mets la plage sur la même ligne que la couleur », wrong:
  - expected: `select_clip name=Beach.mp4 line=V2 | click key=MoveClipDown`
  - done: `select_clip name=Logo3D line=V3 | click key=MoveClipDown | click key=MoveClipDown`
- **x04** (multi, FR) « Crée un projet Test avec un fond rouge et un titre 3D Bonjour », actions right, values wrong:
  - expected: `save_project_as name=Test | add_background color=Red | build_3d_model name=* add_to_timeline=* | object shape=text text=Bonjour | ...`
  - done: `save_project_as name=Test | add_background color=Red | build_3d_model name=Bonjour Test group=true add_to_timeline=false | object shape=plane size=10,1,10 position=0,0.5,0 color=Red | object shape=text text=Bonjour thic…`
- **x06** (multi, EN) « Add the video ~/v/dog.mp4, put it on the time lines and convert it to 3D », wrong:
  - expected: `add_media layout=2d path=~/v/dog.mp4 | add_to_timeline name=dog.mp4 | executor`
  - done: `add_media layout=2d path=~/v/dog.mp4 | add_to_timeline name=dog.mp4 | add_processor name=Depthmap clip=dog.mp4`
- **x07** (multi, ES) « Corta la playa a los 4 segundos y borra la música », wrong:
  - expected: `set_time time=00:00:04:00 | select_clip name=Beach.mp4 line=V2 | click key=CutAtPos | delete_clip clip=Music.mp3 line=A1`
  - done: `select_clip name=Beach.mp4 line=V2 | type key=ClipEndTime text=00:00:04:00 | delete_clip clip=Music.mp3 line=A1`
- **x09** (multi, PT) « Cria o projeto Praia com fundo azul e guarda », wrong:
  - expected: `save_project_as name=Praia | add_background color=Blue`
  - done: `save_project_as name=Praia | add_background color=Blue | save_project`
- **x11** (multi, FR) « Mets la voix dans la timeline et baisse son volume », wrong:
  - expected: `... | add_to_timeline name=Voice.wav | executor`
  - done: `add_to_timeline name=Voice.wav | add_processor name=Volume clip=Voice.wav | set_value key=Gain value=5000`
- **x15** (multi, FR) « Importe le vidéo-clip du projet Demos/Remix », wrong:
  - expected: `executor[files]`
  - done: `add_media layout=2d path=Demos/Remix/Heartbeat remix.mp4`
- **x18** (multi, FR) « Ajouter la statue 3D en V2 et animer le clip pour faire un 360 pendant la durée. L'objet vient vers l'avant pendant la rotation, sans toucher les bords de l'im… », wrong:
  - expected: `executor[model3d] | executor | executor`
  - done: `select_line line=V2 | add_to_timeline name=Statue | edit_3d_clip clip=Statue rotate=360 axis=y | executor[model3d]: make the object move towards the front during the rotation without touching the image edges (edit_3d)`
- **x19** (multi, EN) « Create a new project TestAssistant and import main video clip from project Demos/Remix », wrong:
  - expected: `save_project_as name=TestAssistant | executor[files]`
  - done: `save_project_as name=TestAssistant | add_media layout=2d path=Demos/Remix/Heartbeat remix.mp4`
- **x21** (multi, FR) « Ajoute le clip vidéo en V1 et limite sa durée à 15 secondes », wrong:
  - expected: `select_line line=V1 | add_to_timeline name=Heartbeat.webm | executor`
  - done: `select_line line=V1 | add_to_timeline name=Heartbeat.webm | select_clip name=Heartbeat.webm line=V1 | type key=ClipDuration text=00:00:15:00`

</details>

<details><summary>Held-out: the 1 cases not right</summary>

- **h14** (edit, IT) « Taglia la musica a 6 secondi », wrong:
  - expected: `set_time time=00:00:06:00 | select_clip name=Music.mp3 line=A1 | click key=CutAtPos`
  - done: `select_clip name=Music.mp3 line=A1 | type key=ClipDuration text=00:00:06:00`

</details>

### Ternary Bonsai 2.5 27B, Q2_0 GGUF (llama.cpp), 2.0.155 (bonsai27b_q2_v155)

- Run: id `4B-4bit`, 1 card, options `-Dtde.assistantModelDir=/home/etienne/3Denlive/Models/Ternary-Bonsai-2.5-27B-GGUF`.
- Quantization: GGUF Q2_0 (llama.cpp), ternary weights (-1, 0, 1), 2.28 bits a weight (Q2_0 100 %; 26.9 G weights, file 7.1 GB); vision bf16.
- Status: done.
- Loaded (log of the application): `[AI] Assistant model: Ternary-Bonsai-2.5-27B-Q2_0.gguf (llama.cpp, loaded in 7.1 s)`; `[AI] Assistant images: Ternary-Bonsai-2.5-27B-mmproj-BF16.gguf, media marker "<__media__>"`.
- Plans: exact 100 / 117, actions right 102 / 117; 53.2 s a request.
  - by category: 3d 11 / 14, edit 15 / 16, effect 24 / 24, media 22 / 22, multi 9 / 22, other 9 / 9, project 10 / 10.
  - by language: DE 11 / 12, EN 26 / 30, ES 9 / 10, FR 41 / 50, IT 7 / 8, PT 6 / 7.
- Held-out: exact 22 / 24, actions right 23 / 24; 49.1 s a request.
- Model loaded in 6.4 s on average (each case starts the application again).
- GPU memory: needed 10.7 GB (the highest of the two below); peak reported by the model 10.6 GB; used on its cards (sampled every 2 s, the CUDA contexts included) plans 10.7 GB, heldout 10.7 GB.

**Analysis**

- Results on 2.0.155 (the fixes of 2.0.152 to 2.0.155), against 2.0.151:
  - plans: 100 / 117 exact (98), 102 with the right actions (101): as many as Gemma 4 E4B on 2.0.155;
  - held-out: 22 / 24 (23): h14 again ("Taglia la musica a 6 secondi" read as a length), h02 lost;
  - no harness error, no request stopped (h02 was stopped at 600 s on 2.0.151: its monitor black from the opening);
    53.2 s a request on the plans (48.1; CPU probes ran beside it), 49.1 s on the held-out (66.4).
  - The reader error at the opening ("this.sync.decoder" is null, fixed in 2.0.155): 0 case, 10 on 2.0.151.
- Plans gained: m06 (no line asked when the words name none), n03 (the line made by the request said in the options
  of a move); none lost.
- h02 "Pon la playa en blanco y negro": "How far does the task change this setting?" none 0.845 / 0.855, 0.8498 on
  average, under `END_P` 0.85: Saturation set to -500. Its decisions are softer than those of Qwen3-VL (0.99999);
  2.0.156 takes the end of a setting when the words name it ("black and white" = Saturation to -100 %) without asking.
- Its failures left:
  - d11 "Crea una sfera d'oro su una colonna di marmo": split into "create a gold sphere" / "create a marble column" /
    "place the gold sphere on the marble column", all three build_3d_model (0.98, 0.97, 0.90); that action is given
    to one task only, so the first got "other" (its executor imported invented files gold_sphere_left.png) and the
    third a processor. 2.0.157 joins the tasks of one 3D model.
  - d04: the spin of one turn in 5 s split in two tasks, the second turned 360 degrees over the clip; 2.0.157 names
    a speed in the option of an endless turn.
  - its executor asks instead of deciding: x13 (the texture of the board refused without `target=`, then "What is
    the exact name of the light wooden texture to use?"), x17 ("What is the exact name of the project about the
    sea?" after two searches).
  - t04, h14: "cut X at N seconds" read as a length (as Gemma).
  - x04: a red plane added to the 3D title (as Gemma).
- Counted wrong but the result is right: d08, x06, x09, x11, x15 / x19 (the remix its montage uses), x21, j01 and j02
  (the logo at 19-24 s with its fades of 1 s: start typed after the fades), x14 / x18 (the turn done, the coming
  forward sent to the executor as two tasks / one).

<details><summary>Plans: the 17 cases not right</summary>

- **d04** (3d, DE) « Lass das Logo ständig drehen, eine Umdrehung in 5 Sekunden », wrong:
  - expected: `edit_3d_model name=Logo3D spin=72`
  - done: `edit_3d_model name=Logo3D spin=72 | edit_3d_clip clip=Logo3D rotate=360 axis=y`
- **d08** (3d, FR) « Crée un titre 3D Vacances et mets-le dans la timeline », actions right, values wrong:
  - expected: `build_3d_model name=* add_to_timeline=true | object shape=text text=Vacances | ...`
  - done: `build_3d_model name=Vacances group=true add_to_timeline=false | object shape=text text=Vacances thickness=0.3 position=0,0,0 texture=Brushed aluminum | add_to_timeline name=Vacances`
- **d11** (3d, IT) « Crea una sfera d'oro su una colonna di marmo », wrong:
  - expected: `build_3d_model name=* add_to_timeline=false | ...`
  - done: `executor[model3d,controls,medias]: create a gold sphere (other)`
- **j01** (multi, EN) « Add the 3D clip to V1 with a 1s fade-in overlapping the V2 clip on its fade-out, and a 1s fade-out », wrong:
  - expected: `select_line line=V1 | add_to_timeline name=3Denlive logo | type key=ClipStartTime text=00:00:19:00 | type key=ClipFadeIn text=00:00:01:00 | type key=ClipFadeOut text=00:00:01:00`
  - done: `select_line line=V1 | add_to_timeline name=3Denlive logo | select_clip name=3Denlive logo line=V1 | type key=ClipFadeIn text=00:00:01:00 | select_clip name=3Denlive logo line=V1 | type key=ClipFadeOut text=00:00:01:00 |…`
- **j02** (multi, FR) « Ajoute le clip 3D en V1 avec un fondu d'entrée d'une seconde qui chevauche le clip de V2 pendant son fondu de sortie, et un fondu de sortie d'une seconde », wrong:
  - expected: `select_line line=V1 | add_to_timeline name=3Denlive logo | type key=ClipStartTime text=00:00:19:00 | type key=ClipFadeIn text=00:00:01:00 | type key=ClipFadeOut text=00:00:01:00`
  - done: `select_line line=V1 | add_to_timeline name=3Denlive logo | select_clip name=3Denlive logo line=V1 | type key=ClipFadeIn text=00:00:01:00 | select_clip name=3Denlive logo line=V1 | type key=ClipFadeOut text=00:00:01:00 |…`
- **t04** (edit, ES) « Corta el vídeo de esquí a los 8 segundos », wrong:
  - expected: `set_time time=00:00:08:00 | select_clip name=Ski_SBS.mp4 line=V1 | click key=CutAtPos`
  - done: `select_clip name=Ski_SBS.mp4 line=V1 | type key=ClipDuration text=00:00:08:00`
- **x04** (multi, FR) « Crée un projet Test avec un fond rouge et un titre 3D Bonjour », actions right, values wrong:
  - expected: `save_project_as name=Test | add_background color=Red | build_3d_model name=* add_to_timeline=* | object shape=text text=Bonjour | ...`
  - done: `save_project_as name=Test | add_background color=Red | build_3d_model name=Test group=true add_to_timeline=false | object shape=plane size=10,10,0.1 position=0,0,-1 color=Red | object shape=text text=Bonjour thickness=0…`
- **x06** (multi, EN) « Add the video ~/v/dog.mp4, put it on the time lines and convert it to 3D », wrong:
  - expected: `add_media layout=2d path=~/v/dog.mp4 | add_to_timeline name=dog.mp4 | executor`
  - done: `add_media layout=2d path=~/v/dog.mp4 | add_to_timeline name=dog.mp4 | add_processor name=Depthmap clip=dog.mp4`
- **x09** (multi, PT) « Cria o projeto Praia com fundo azul e guarda », wrong:
  - expected: `save_project_as name=Praia | add_background color=Blue`
  - done: `save_project_as name=Praia | add_background color=Blue | save_project`
- **x11** (multi, FR) « Mets la voix dans la timeline et baisse son volume », wrong:
  - expected: `... | add_to_timeline name=Voice.wav | executor`
  - done: `add_to_timeline name=Voice.wav | add_processor name=Volume clip=Voice.wav | set_value key=Gain value=5000`
- **x13** (multi, FR) « Tu as mis une planche en bois foncé. Remplace par une planche en bois clair. Déplace le clip au début de V2. », wrong:
  - expected: `executor | select_clip name=3Denlive logo line=V1 | click key=MoveClipUp | type key=ClipStartTime text=00:00:00:00`
  - done: `executor[model3d]: replace the dark wooden board with a light wooden board (edit_3d)`
- **x14** (multi, FR) « Anime l'objet 3D de manière à ce qu'il fasse un 360° sur la durée du clip. Il vient vers l'avant sans toucher les bords avant de reprendre sa position initiale… », wrong:
  - expected: `edit_3d_clip clip=3Denlive logo rotate=360 axis=y | executor`
  - done: `edit_3d_clip clip=3Denlive logo rotate=360 axis=y | executor[model3d]: move the 3D object forward without touching the edges (edit_3d) | executor[model3d]: return the 3D object to its initial position at the end (edit_3…`
- **x15** (multi, FR) « Importe le vidéo-clip du projet Demos/Remix », wrong:
  - expected: `executor[files]`
  - done: `add_media layout=2d path=Demos/Remix/Heartbeat original.webm`
- **x17** (multi, EN) « Find the project about the sea and open it », wrong:
  - expected: `executor[files] | executor`
  - done: `executor[files]: find the project about the sea (find_files)`
- **x18** (multi, FR) « Ajouter la statue 3D en V2 et animer le clip pour faire un 360 pendant la durée. L'objet vient vers l'avant pendant la rotation, sans toucher les bords de l'im… », wrong:
  - expected: `executor[model3d] | executor | executor`
  - done: `select_line line=V2 | add_to_timeline name=Statue | edit_3d_clip clip=Statue rotate=360 axis=y | executor[model3d]: move the object forward during the rotation (edit_3d) | executor[model3d]: keep the object within the i…`
- **x19** (multi, EN) « Create a new project TestAssistant and import main video clip from project Demos/Remix », wrong:
  - expected: `save_project_as name=TestAssistant | executor[files]`
  - done: `save_project_as name=TestAssistant | add_media layout=2d path=Demos/Remix/Heartbeat remix.mp4`
- **x21** (multi, FR) « Ajoute le clip vidéo en V1 et limite sa durée à 15 secondes », wrong:
  - expected: `select_line line=V1 | add_to_timeline name=Heartbeat.webm | executor`
  - done: `select_line line=V1 | add_to_timeline name=Heartbeat.webm | select_clip name=Heartbeat.webm line=V1 | type key=ClipDuration text=00:00:15:00`

</details>

<details><summary>Held-out: the 2 cases not right</summary>

- **h02** (effect, ES) « Pon la playa en blanco y negro », actions right, values wrong:
  - expected: `add_processor name=HueSaturation clip=Beach.mp4 | set_value key=Saturation value=-10000..-9000`
  - done: `add_processor name=HueSaturation clip=Beach.mp4 | set_value key=Saturation value=-500`
- **h14** (edit, IT) « Taglia la musica a 6 secondi », wrong:
  - expected: `set_time time=00:00:06:00 | select_clip name=Music.mp3 line=A1 | click key=CutAtPos`
  - done: `select_clip name=Music.mp3 line=A1 | type key=ClipDuration text=00:00:06:00`

</details>

### Qwen3-VL-4B-Instruct, 4 bits, 2.0.156 (qwen3vl4b_4bit_v156)

- Run: id `4B-4bit`, 1 card.
- Quantization: 4 bits nf4 (bitsandbytes, double quantization); vision and output layer bf16.
- Status: done.
- Loaded (log of the application): `[AI] Assistant model: Qwen3VLForConditionalGeneration`.
- Plans: exact 102 / 117, actions right 105 / 117; 29.5 s a request.
  - by category: 3d 12 / 14, edit 15 / 16, effect 22 / 24, media 22 / 22, multi 12 / 22, other 9 / 9, project 10 / 10.
  - by language: DE 10 / 12, EN 27 / 30, ES 10 / 10, FR 41 / 50, IT 8 / 8, PT 6 / 7.
- Held-out: exact 23 / 24, actions right 24 / 24; 30.7 s a request.
- Model loaded in 14.5 s on average (each case starts the application again).
- GPU memory: needed 4.5 GB (the highest of the two below); peak reported by the model 4.3 GB; used on its cards (sampled every 2 s, the CUDA contexts included) heldout 4.1 GB, plans 4.5 GB.

**Analysis**

- Results on 2.0.156, against 2.0.154:
  - plans: 102 / 117 exact (102), 105 with the right actions (105);
  - held-out: 23 / 24 (24): h07 lost;
  - no harness error, no request stopped; 29.5 s a request on the plans (25.9; CPU probes ran beside it).
- What each change of 2.0.156 did:
  - the end of a setting named by the words: e14 "Mute the music" right (Gain 0; failed on every version before);
    also used by h02 "black and white" (right before too);
  - "its main video" for the file a project uses: x19 now takes the remix its montage uses (0.9998 / 0.996; the
    original .webm before), counted wrong (the case expects the executor);
  - "it" after an import placed by the code: not used by the 4B (its split writes one line for m06);
  - the clip chosen from the words of the user alone (request of one task): e01 lost ("Rends la plage un peu plus
    lumineuse": Beach.mp4 0.511 / Color 0.489, per candidate Color 0.882 against 0.667) and h07 lost ("Passe la
    plage au ralenti": Music.mp3 0.68 in one order), e06 not gained (Color again). Withdrawn in 2.0.157: on the CPU
    at full precision the same decisions gave 58 -> 59 / 60, the 4 bits do not follow.
- Its failures left (as on 2.0.154 but e14, plus e01): t13, e06 (the split translates "la plage" as "the range"),
  d04, d10, x03, x13, x17, and the right results counted wrong x06, x09, x11, x15, x18, x19, x21.

<details><summary>Plans: the 15 cases not right</summary>

- **d04** (3d, DE) « Lass das Logo ständig drehen, eine Umdrehung in 5 Sekunden », wrong:
  - expected: `edit_3d_model name=Logo3D spin=72`
  - done: `edit_3d_model name=Logo3D spin=72 | edit_3d_clip clip=Logo3D rotate=5 axis=y`
- **d10** (3d, FR) « Créer un clip 3D avec un texte "3Denlive" en alu brossé incrusté dans une planche en bois clair », actions right, values wrong:
  - expected: `build_3d_model name=* add_to_timeline=false | ... | object texture=Pale planks|Light knotty pine|Light parquet|Honey wood|Pine grain | ... | object shape=text text=3Denlive thickness=* texture=Brushed aluminum | ...`
  - done: `build_3d_model name=3Denlive logo group=true add_to_timeline=false | object shape=cube size=5.5,1.6,0.3 position=0,0.5,-0.15 texture=Walnut | object shape=text text=3Denlive thickness=0.2 position=0,0.5,0 texture=Brushe…`
- **e01** (effect, FR) « Rends la plage un peu plus lumineuse », actions right, values wrong:
  - expected: `add_processor name=BrightnessContrast clip=Beach.mp4 | set_value key=Brightness value=500..1500`
  - done: `add_processor name=BrightnessContrast clip=Color | set_value key=Brightness value=1000`
- **e06** (effect, FR) « Mets la plage en noir et blanc », actions right, values wrong:
  - expected: `add_processor name=HueSaturation clip=Beach.mp4 | set_value key=Saturation value=-10000..-9000`
  - done: `add_processor name=HueSaturation clip=Color | set_value key=Saturation value=-10000`
- **t13** (edit, FR) « Mets la plage sur la même ligne que la couleur », wrong:
  - expected: `select_clip name=Beach.mp4 line=V2 | click key=MoveClipDown`
  - done: `executor[timeline]: place the color on the same line as the plage (move_clip)`
- **x03** (multi, DE) « Mach das Strandvideo heller und füge eine Einblendung hinzu », wrong:
  - expected: `add_processor name=BrightnessContrast clip=Beach.mp4 | set_value key=Brightness value=500..2500 | select_clip name=Beach.mp4 line=V2 | type key=ClipFadeIn text=*`
  - done: `add_processor name=BrightnessContrast clip=Beach.mp4 | set_value key=Brightness value=2000 | add_to_timeline name=Beach.mp4 | select_clip name=Beach.mp4 line=V2 | type key=ClipFadeIn text=00:00:01:00`
- **x06** (multi, EN) « Add the video ~/v/dog.mp4, put it on the time lines and convert it to 3D », wrong:
  - expected: `add_media layout=2d path=~/v/dog.mp4 | add_to_timeline name=dog.mp4 | executor`
  - done: `add_media layout=2d path=~/v/dog.mp4 | add_to_timeline name=dog.mp4 | add_processor name=Depthmap clip=dog.mp4`
- **x09** (multi, PT) « Cria o projeto Praia com fundo azul e guarda », wrong:
  - expected: `save_project_as name=Praia | add_background color=Blue`
  - done: `save_project_as name=Praia | add_background color=Blue | save_project`
- **x11** (multi, FR) « Mets la voix dans la timeline et baisse son volume », wrong:
  - expected: `... | add_to_timeline name=Voice.wav | executor`
  - done: `add_to_timeline name=Voice.wav | add_processor name=Volume clip=Voice.wav | set_value key=Gain value=5000`
- **x13** (multi, FR) « Tu as mis une planche en bois foncé. Remplace par une planche en bois clair. Déplace le clip au début de V2. », wrong:
  - expected: `executor | select_clip name=3Denlive logo line=V1 | click key=MoveClipUp | type key=ClipStartTime text=00:00:00:00`
  - done: `select_clip name=3Denlive logo line=V1 | click key=MoveClipUp | executor[timeline]: move the clip to the beginning of V2 (move_clip)`
- **x15** (multi, FR) « Importe le vidéo-clip du projet Demos/Remix », wrong:
  - expected: `executor[files]`
  - done: `add_media layout=2d path=Demos/Remix/Heartbeat remix.mp4`
- **x17** (multi, EN) « Find the project about the sea and open it », wrong:
  - expected: `executor[files] | executor`
  - done: `executor[files]: find the project named sea (find_files)`
- **x18** (multi, FR) « Ajouter la statue 3D en V2 et animer le clip pour faire un 360 pendant la durée. L'objet vient vers l'avant pendant la rotation, sans toucher les bords de l'im… », wrong:
  - expected: `executor[model3d] | executor | executor`
  - done: `select_line line=V2 | add_to_timeline name=Statue | edit_3d_clip clip=Statue rotate=360 axis=y | executor[model3d]: move the object forward during the rotation, without touching the image borders (edit_3d)`
- **x19** (multi, EN) « Create a new project TestAssistant and import main video clip from project Demos/Remix », wrong:
  - expected: `save_project_as name=TestAssistant | executor[files]`
  - done: `save_project_as name=TestAssistant | add_media layout=2d path=Demos/Remix/Heartbeat remix.mp4`
- **x21** (multi, FR) « Ajoute le clip vidéo en V1 et limite sa durée à 15 secondes », wrong:
  - expected: `select_line line=V1 | add_to_timeline name=Heartbeat.webm | executor`
  - done: `select_line line=V1 | add_to_timeline name=Heartbeat.webm | select_clip name=Heartbeat.webm line=V1 | type key=ClipDuration text=00:00:15:00`

</details>

<details><summary>Held-out: the 1 cases not right</summary>

- **h07** (effect, FR) « Passe la plage au ralenti », actions right, values wrong:
  - expected: `add_processor name=Speed clip=Beach.mp4 | type key=SpeedPercent text=50`
  - done: `add_processor name=Speed clip=Music.mp3 | type key=SpeedPercent text=50`

</details>

### Qwen3-VL-4B-Instruct, 4 bits, 2.0.157 (qwen3vl4b_4bit_v157)

- Run: id `4B-4bit`, 1 card.
- Quantization: 4 bits nf4 (bitsandbytes, double quantization); vision and output layer bf16.
- Status: done.
- Loaded (log of the application): `[AI] Assistant model: Qwen3VLForConditionalGeneration`.
- Plans: exact 102 / 117, actions right 105 / 117; 25.9 s a request.
  - by category: 3d 12 / 14, edit 15 / 16, effect 22 / 24, media 22 / 22, multi 12 / 22, other 9 / 9, project 10 / 10.
  - by language: DE 10 / 12, EN 27 / 30, ES 10 / 10, FR 41 / 50, IT 8 / 8, PT 6 / 7.
- Held-out: exact 24 / 24, actions right 24 / 24; 29.9 s a request.
- Model loaded in 10.5 s on average (each case starts the application again).
- GPU memory: needed 4.5 GB (the highest of the two below); peak reported by the model 4.3 GB; used on its cards (sampled every 2 s, the CUDA contexts included) heldout 4.1 GB, plans 4.5 GB.

**Analysis**

- Results on 2.0.157, against 2.0.156 and 2.0.154:
  - plans: 102 / 117 exact (102, 102), 105 with the right actions (105, 105): the same 15 failures as on 2.0.156;
  - held-out: 24 / 24 (23, 24): h07 back ("Passe la plage au ralenti");
  - no harness error, no request stopped; 25.9 s a request on the plans (29.5 with the CPU probes beside it).
- What each change of 2.0.157 did:
  - the choice of the clip from the words of the user alone withdrawn: h07 back; e01 NOT back ("Rends la plage un peu
    plus lumineuse", split "make the plage brighter"): Beach.mp4 0.88 when listed second, Color 0.88 when listed
    second (0.488 / 0.512), per candidate 0.667 / 0.684, not decisive, Color kept. A tie by position: the word of the
    user ("plage") names no media of the project for the model; on 2.0.154 the same tie fell the other way (0.587);
  - the endless turn "at a speed": d04 now takes the spin (72 degrees per second, "a turn in 5.0 s"), but the split
    makes "one full rotation every 5 seconds" a task of its own: "done by the tasks before" 0.358, "the same" 0.0002,
    decided again as a Speed effect on the 3D model (refused by the application), and the spin, not seen in the state,
    reported "unchecked". Fixed in 2.0.159 (a task that only gives a value the task before used; the auto rotation in
    the state, checked by the code);
  - the parts of one 3D model joined: not used by the 4B (its split writes one line for d11).
- Its failures left: e01, e06, t13 (the media named in another language than the request: "la plage" for Beach.mp4,
  the split copies it or writes "the range"; 2.0.159 translates the words of the names of the medias), d04 (above),
  d10 (fixed in 2.0.158), x03, x13 (2.0.159: "Déplace" no longer given to the task of the board), x17, and the right
  results counted wrong x06, x09, x11, x15, x18, x19, x21.

<details><summary>Plans: the 15 cases not right</summary>

- **d04** (3d, DE) « Lass das Logo ständig drehen, eine Umdrehung in 5 Sekunden », wrong:
  - expected: `edit_3d_model name=Logo3D spin=72`
  - done: `edit_3d_model name=Logo3D spin=72 | add_processor name=Speed clip=Logo3D | type key=SpeedPercent text=50`
- **d10** (3d, FR) « Créer un clip 3D avec un texte "3Denlive" en alu brossé incrusté dans une planche en bois clair », actions right, values wrong:
  - expected: `build_3d_model name=* add_to_timeline=false | ... | object texture=Pale planks|Light knotty pine|Light parquet|Honey wood|Pine grain | ... | object shape=text text=3Denlive thickness=* texture=Brushed aluminum | ...`
  - done: `build_3d_model name=3Denlive logo group=true add_to_timeline=false | object shape=cube size=5.5,1.6,0.3 position=0,0.5,-0.15 texture=Walnut | object shape=text text=3Denlive thickness=0.2 position=0,0.5,0 texture=Brushe…`
- **e01** (effect, FR) « Rends la plage un peu plus lumineuse », actions right, values wrong:
  - expected: `add_processor name=BrightnessContrast clip=Beach.mp4 | set_value key=Brightness value=500..1500`
  - done: `add_processor name=BrightnessContrast clip=Color | set_value key=Brightness value=1000`
- **e06** (effect, FR) « Mets la plage en noir et blanc », actions right, values wrong:
  - expected: `add_processor name=HueSaturation clip=Beach.mp4 | set_value key=Saturation value=-10000..-9000`
  - done: `add_processor name=HueSaturation clip=Color | set_value key=Saturation value=-10000`
- **t13** (edit, FR) « Mets la plage sur la même ligne que la couleur », wrong:
  - expected: `select_clip name=Beach.mp4 line=V2 | click key=MoveClipDown`
  - done: `executor[timeline]: place the color on the same line as the plage (move_clip)`
- **x03** (multi, DE) « Mach das Strandvideo heller und füge eine Einblendung hinzu », wrong:
  - expected: `add_processor name=BrightnessContrast clip=Beach.mp4 | set_value key=Brightness value=500..2500 | select_clip name=Beach.mp4 line=V2 | type key=ClipFadeIn text=*`
  - done: `add_processor name=BrightnessContrast clip=Beach.mp4 | set_value key=Brightness value=2000 | add_to_timeline name=Beach.mp4 | select_clip name=Beach.mp4 line=V2 | type key=ClipFadeIn text=00:00:01:00`
- **x06** (multi, EN) « Add the video ~/v/dog.mp4, put it on the time lines and convert it to 3D », wrong:
  - expected: `add_media layout=2d path=~/v/dog.mp4 | add_to_timeline name=dog.mp4 | executor`
  - done: `add_media layout=2d path=~/v/dog.mp4 | add_to_timeline name=dog.mp4 | add_processor name=Depthmap clip=dog.mp4`
- **x09** (multi, PT) « Cria o projeto Praia com fundo azul e guarda », wrong:
  - expected: `save_project_as name=Praia | add_background color=Blue`
  - done: `save_project_as name=Praia | add_background color=Blue | save_project`
- **x11** (multi, FR) « Mets la voix dans la timeline et baisse son volume », wrong:
  - expected: `... | add_to_timeline name=Voice.wav | executor`
  - done: `add_to_timeline name=Voice.wav | add_processor name=Volume clip=Voice.wav | set_value key=Gain value=5000`
- **x13** (multi, FR) « Tu as mis une planche en bois foncé. Remplace par une planche en bois clair. Déplace le clip au début de V2. », wrong:
  - expected: `executor | select_clip name=3Denlive logo line=V1 | click key=MoveClipUp | type key=ClipStartTime text=00:00:00:00`
  - done: `select_clip name=3Denlive logo line=V1 | click key=MoveClipUp | executor[timeline]: move the clip to the beginning of V2 (move_clip)`
- **x15** (multi, FR) « Importe le vidéo-clip du projet Demos/Remix », wrong:
  - expected: `executor[files]`
  - done: `add_media layout=2d path=Demos/Remix/Heartbeat remix.mp4`
- **x17** (multi, EN) « Find the project about the sea and open it », wrong:
  - expected: `executor[files] | executor`
  - done: `executor[files]: find the project named sea (find_files)`
- **x18** (multi, FR) « Ajouter la statue 3D en V2 et animer le clip pour faire un 360 pendant la durée. L'objet vient vers l'avant pendant la rotation, sans toucher les bords de l'im… », wrong:
  - expected: `executor[model3d] | executor | executor`
  - done: `select_line line=V2 | add_to_timeline name=Statue | edit_3d_clip clip=Statue rotate=360 axis=y | executor[model3d]: move the object forward during the rotation, without touching the image borders (edit_3d)`
- **x19** (multi, EN) « Create a new project TestAssistant and import main video clip from project Demos/Remix », wrong:
  - expected: `save_project_as name=TestAssistant | executor[files]`
  - done: `save_project_as name=TestAssistant | add_media layout=2d path=Demos/Remix/Heartbeat remix.mp4`
- **x21** (multi, FR) « Ajoute le clip vidéo en V1 et limite sa durée à 15 secondes », wrong:
  - expected: `select_line line=V1 | add_to_timeline name=Heartbeat.webm | executor`
  - done: `select_line line=V1 | add_to_timeline name=Heartbeat.webm | select_clip name=Heartbeat.webm line=V1 | type key=ClipDuration text=00:00:15:00`

</details>

### Ternary Bonsai 2.5 27B, Q2_0 GGUF (llama.cpp), 2.0.158 (bonsai27b_q2_v158)

- Run: id `4B-4bit`, 1 card, options `-Dtde.assistantModelDir=/home/etienne/3Denlive/Models/Ternary-Bonsai-2.5-27B-GGUF`.
- Quantization: GGUF Q2_0 (llama.cpp), ternary weights (-1, 0, 1), 2.28 bits a weight (Q2_0 100 %; 26.9 G weights, file 7.1 GB); vision bf16.
- Status: done.
- Loaded (log of the application): `[AI] Assistant model: Ternary-Bonsai-2.5-27B-Q2_0.gguf (llama.cpp, loaded in 2.5 s)`; `[AI] Assistant images: Ternary-Bonsai-2.5-27B-mmproj-BF16.gguf, media marker "<__media__>"`.
- Plans: exact 101 / 117, actions right 103 / 117; 49.0 s a request.
  - by category: 3d 11 / 14, edit 15 / 16, effect 24 / 24, media 22 / 22, multi 10 / 22, other 9 / 9, project 10 / 10.
  - by language: DE 11 / 12, EN 26 / 30, ES 9 / 10, FR 41 / 50, IT 8 / 8, PT 6 / 7.
- Held-out: exact 23 / 24, actions right 23 / 24; 41.7 s a request.
- Model loaded in 4.3 s on average (each case starts the application again).
- GPU memory: needed 10.7 GB (the highest of the two below); peak reported by the model 10.6 GB; used on its cards (sampled every 2 s, the CUDA contexts included) plans 10.7 GB, heldout 10.7 GB.

**Analysis**

- Results on 2.0.158 (the fixes of 2.0.156 to 2.0.158), against 2.0.155:
  - plans: 101 / 117 exact (100), 103 with the right actions (102);
  - held-out: 23 / 24 (22): h02 back ("Pon la playa en blanco y negro": the end of the setting named by the words,
    no longer a decision at 0.8498 under `END_P`); h14 still ("Taglia la musica a 6 secondi" read as a length);
  - no harness error, no request stopped; 49.0 s a request on the plans (53.2), 41.7 s on the held-out (49.1).
- Plans gained: d11 ("Crea una sfera d'oro su una colonna di marmo": the three tasks of one 3D model joined, one model
  built), x04 ("Crée un projet Test avec un fond rouge et un titre 3D Bonjour": the 3D title written from its task
  alone, no red plane).
- Plan lost: d10 ("Créer un clip 3D avec un texte "3Denlive" en alu brossé incrusté dans une planche en bois clair").
  Bonsai wrote the right texture for the board, "Light knotty pine"; the check of a written texture of 2.0.158
  refused it (yes 0.07 / something else 0.61) and the kind of its surface was chosen for "the cube": brushed 0.81,
  the material of the text. On the CPU the 4B gives about 0.5 to that check for any wood texture (no signal);
  2.0.160 describes the object by its proportions ("the cube (flat: a board, a plate or a panel)") and the other
  objects of the model: wood 1.00 for the 4B on the CPU.
- Its failures left:
  - d04 ("Lass das Logo ständig drehen, eine Umdrehung in 5 Sekunden"): the spin right (72 degrees per second), then
    "set the rotation duration to 5 seconds per turn" a task of its own, "done by the tasks before" 0.541, decided
    again as a Speed effect on the 3D model (refused); 2.0.159 / 2.0.160: a task that only gives a value the task
    before used is done by it (the acting nodes of its own action only: "duration" is the duration of a clip for the
    graph);
  - t04, h14: "cut X at N seconds" read as a length;
  - x13, x17: its executor asks instead of deciding (x13: 2.0.159 no longer gives "Déplace" to the task of the board);
  - d08, j01, j02, x06, x09, x11, x14, x15, x18, x19, x21: as on 2.0.155 (most of them right results counted wrong).

<details><summary>Plans: the 16 cases not right</summary>

- **d04** (3d, DE) « Lass das Logo ständig drehen, eine Umdrehung in 5 Sekunden », wrong:
  - expected: `edit_3d_model name=Logo3D spin=72`
  - done: `edit_3d_model name=Logo3D spin=72 | add_processor name=Speed clip=Logo3D | type key=SpeedPercent text=50`
- **d08** (3d, FR) « Crée un titre 3D Vacances et mets-le dans la timeline », actions right, values wrong:
  - expected: `build_3d_model name=* add_to_timeline=true | object shape=text text=Vacances | ...`
  - done: `build_3d_model name=Vacances group=true add_to_timeline=false | object shape=text text=Vacances thickness=0.2 position=0,0,0 color=White | add_to_timeline name=Vacances`
- **d10** (3d, FR) « Créer un clip 3D avec un texte "3Denlive" en alu brossé incrusté dans une planche en bois clair », actions right, values wrong:
  - expected: `build_3d_model name=* add_to_timeline=false | ... | object texture=Pale planks|Light knotty pine|Light parquet|Honey wood|Pine grain | ... | object shape=text text=3Denlive thickness=* texture=Brushed aluminum | ...`
  - done: `build_3d_model name=3Denlive logo group=true add_to_timeline=false | object shape=cube size=5.5,1.6,0.3 position=0,0.5,-0.15 texture=Brushed aluminum | object shape=text text=3Denlive thickness=0.2 position=0,0.5,0 text…`
- **j01** (multi, EN) « Add the 3D clip to V1 with a 1s fade-in overlapping the V2 clip on its fade-out, and a 1s fade-out », wrong:
  - expected: `select_line line=V1 | add_to_timeline name=3Denlive logo | type key=ClipStartTime text=00:00:19:00 | type key=ClipFadeIn text=00:00:01:00 | type key=ClipFadeOut text=00:00:01:00`
  - done: `select_line line=V1 | add_to_timeline name=3Denlive logo | select_clip name=3Denlive logo line=V1 | type key=ClipFadeIn text=00:00:01:00 | select_clip name=3Denlive logo line=V1 | type key=ClipFadeOut text=00:00:01:00 |…`
- **j02** (multi, FR) « Ajoute le clip 3D en V1 avec un fondu d'entrée d'une seconde qui chevauche le clip de V2 pendant son fondu de sortie, et un fondu de sortie d'une seconde », wrong:
  - expected: `select_line line=V1 | add_to_timeline name=3Denlive logo | type key=ClipStartTime text=00:00:19:00 | type key=ClipFadeIn text=00:00:01:00 | type key=ClipFadeOut text=00:00:01:00`
  - done: `select_line line=V1 | add_to_timeline name=3Denlive logo | select_clip name=3Denlive logo line=V1 | type key=ClipFadeIn text=00:00:01:00 | select_clip name=3Denlive logo line=V1 | type key=ClipFadeOut text=00:00:01:00 |…`
- **t04** (edit, ES) « Corta el vídeo de esquí a los 8 segundos », wrong:
  - expected: `set_time time=00:00:08:00 | select_clip name=Ski_SBS.mp4 line=V1 | click key=CutAtPos`
  - done: `select_clip name=Ski_SBS.mp4 line=V1 | type key=ClipDuration text=00:00:08:00`
- **x06** (multi, EN) « Add the video ~/v/dog.mp4, put it on the time lines and convert it to 3D », wrong:
  - expected: `add_media layout=2d path=~/v/dog.mp4 | add_to_timeline name=dog.mp4 | executor`
  - done: `add_media layout=2d path=~/v/dog.mp4 | add_to_timeline name=dog.mp4 | add_processor name=Depthmap clip=dog.mp4`
- **x09** (multi, PT) « Cria o projeto Praia com fundo azul e guarda », wrong:
  - expected: `save_project_as name=Praia | add_background color=Blue`
  - done: `save_project_as name=Praia | add_background color=Blue | save_project`
- **x11** (multi, FR) « Mets la voix dans la timeline et baisse son volume », wrong:
  - expected: `... | add_to_timeline name=Voice.wav | executor`
  - done: `add_to_timeline name=Voice.wav | add_processor name=Volume clip=Voice.wav | set_value key=Gain value=5000`
- **x13** (multi, FR) « Tu as mis une planche en bois foncé. Remplace par une planche en bois clair. Déplace le clip au début de V2. », wrong:
  - expected: `executor | select_clip name=3Denlive logo line=V1 | click key=MoveClipUp | type key=ClipStartTime text=00:00:00:00`
  - done: `executor[model3d]: replace the dark wooden board with a light wooden board (edit_3d)`
- **x14** (multi, FR) « Anime l'objet 3D de manière à ce qu'il fasse un 360° sur la durée du clip. Il vient vers l'avant sans toucher les bords avant de reprendre sa position initiale… », wrong:
  - expected: `edit_3d_clip clip=3Denlive logo rotate=360 axis=y | executor`
  - done: `edit_3d_clip clip=3Denlive logo rotate=360 axis=y | executor[model3d]: move the 3D object forward without touching the edges (edit_3d) | executor[model3d]: return the 3D object to its initial position at the end (edit_3…`
- **x15** (multi, FR) « Importe le vidéo-clip du projet Demos/Remix », wrong:
  - expected: `executor[files]`
  - done: `add_media layout=2d path=Demos/Remix/Heartbeat remix.mp4`
- **x17** (multi, EN) « Find the project about the sea and open it », wrong:
  - expected: `executor[files] | executor`
  - done: `executor[files]: find the project about the sea (find_files)`
- **x18** (multi, FR) « Ajouter la statue 3D en V2 et animer le clip pour faire un 360 pendant la durée. L'objet vient vers l'avant pendant la rotation, sans toucher les bords de l'im… », wrong:
  - expected: `executor[model3d] | executor | executor`
  - done: `select_line line=V2 | add_to_timeline name=Statue | edit_3d_clip clip=Statue rotate=360 axis=y | executor[model3d]: move the object forward during the rotation (edit_3d) | executor[model3d]: keep the object within the i…`
- **x19** (multi, EN) « Create a new project TestAssistant and import main video clip from project Demos/Remix », wrong:
  - expected: `save_project_as name=TestAssistant | executor[files]`
  - done: `save_project_as name=TestAssistant | add_media layout=2d path=Demos/Remix/Heartbeat remix.mp4`
- **x21** (multi, FR) « Ajoute le clip vidéo en V1 et limite sa durée à 15 secondes », wrong:
  - expected: `select_line line=V1 | add_to_timeline name=Heartbeat.webm | executor`
  - done: `select_line line=V1 | add_to_timeline name=Heartbeat.webm | select_clip name=Heartbeat.webm line=V1 | type key=ClipDuration text=00:00:15:00`

</details>

<details><summary>Held-out: the 1 cases not right</summary>

- **h14** (edit, IT) « Taglia la musica a 6 secondi », wrong:
  - expected: `set_time time=00:00:06:00 | select_clip name=Music.mp3 line=A1 | click key=CutAtPos`
  - done: `select_clip name=Music.mp3 line=A1 | type key=ClipDuration text=00:00:06:00`

</details>

### Qwen3-VL-4B-Instruct, 4 bits, 2.0.159 (qwen3vl4b_4bit_v159)

- Run: id `4B-4bit`, 1 card.
- Quantization: 4 bits nf4 (bitsandbytes, double quantization); vision and output layer bf16.
- Status: done.
- Loaded (log of the application): `[AI] Assistant model: Qwen3VLForConditionalGeneration`.
- Plans: exact 105 / 117, actions right 107 / 117; 26.1 s a request.
  - by category: 3d 14 / 14, edit 15 / 16, effect 24 / 24, media 22 / 22, multi 11 / 22, other 9 / 9, project 10 / 10.
  - by language: DE 11 / 12, EN 27 / 30, ES 10 / 10, FR 43 / 50, IT 8 / 8, PT 6 / 7.
- Held-out: exact 24 / 24, actions right 24 / 24; 26.0 s a request.
- Model loaded in 8.7 s on average (each case starts the application again).
- GPU memory: needed 4.5 GB (the highest of the two below); peak reported by the model 4.4 GB; used on its cards (sampled every 2 s, the CUDA contexts included) plans 4.5 GB, heldout 4.1 GB.

**Analysis**

- Results on 2.0.159, against 2.0.157 and 2.0.156:
  - plans: 105 / 117 exact (102, 102), 107 with the right actions (105, 105): the best of all the runs;
  - held-out: 24 / 24 (24, 23);
  - no harness error, no request stopped; 26.1 s a request on the plans (CPU probes beside it).
- Gained: d04, d10, e01, e06. Lost: x04.
- What each change of 2.0.158 / 2.0.159 did:
  - the names of the medias in the language of the request: "plage" = Beach.mp4 (FR), "Strand" (DE); e01 "Rends la plage
    un peu plus lumineuse" (split "make the plage brighter"): Beach.mp4 0.99998 in the choice of the clip (a tie by
    position 0.488 / 0.512 before); e06 "Mets la plage en noir et blanc" (split "set the range to black and white"):
    the fact of the request still names Beach.mp4, right;
  - a task that only gives a value the task before used: d04 "Lass das Logo ständig drehen, eine Umdrehung in 5
    Sekunden": the second task "one full rotation every 5 seconds" is the same as the spin (logged "ONLY VALUES THE
    TASK BEFORE USED": 5 among the results "a turn in 5.0 s"), no Speed effect any more; the spin checked by the code;
  - the material of a texture written and refused chosen again from the request (2.0.158): d10 "un texte en alu brossé
    incrusté dans une planche en bois clair": the board written Walnut, refused, then Pale planks (a light wood); right;
  - the 3D model of a request of several tasks written from its task alone (2.0.158): x04 "Crée un projet Test avec un
    fond rouge et un titre 3D Bonjour" LOST: from "create a 3D title Bonjour" alone the 4B copies the example of the
    documentation (recipes.md: the board of "3D text inlaid in a wooden board", the same objects, sizes and places),
    and the material, chosen from the whole request, makes the board and the title red (the background of another
    task). Fixed in 2.0.161 (the material from its own task; the example of the documentation: a title alone first).
- Its failures left:
  - t13 "Mets la plage sur la même ligne que la couleur": Beach.mp4 chosen right, moved UP to V3 (the lines offered
    without their clips; "même ligne" read as the button MoveClipUp). Fixed in 2.0.160;
  - x13 "Remplace par une planche en bois clair. Déplace le clip au début de V2": the board task no longer takes the
    move (2.0.159), but goes to the executor, which asks the user the name of the texture: the question ends the
    request, the move never done. Fixed in 2.0.161 (the texture of a part of a model by the code; a question waits for
    the end of the other tasks);
  - x03 "Mach das Strandvideo heller und füge eine Einblendung hinzu": the split adds "open the beach video" (the
    example 'Ouvre Demo7...' of its prompt), whose steps are those of the brightness: the second task, decided again,
    puts the beach on the time lines once more. A filter of the tasks whose action the words of the user do not name
    was measured on 186 tasks of 85 splits: 25 real tasks dropped (backgrounds, "add the voice to the timeline", "find
    the project"): not done;
  - x17 (the executor asks), x18 (the move forward during the turn: the executor);
  - right results counted wrong: x06 (Depthmap), x09 (the save at the end), x11, x15 / x19 (the remix the montage
    uses), x21.

<details><summary>Plans: the 12 cases not right</summary>

- **t13** (edit, FR) « Mets la plage sur la même ligne que la couleur », actions right, values wrong:
  - expected: `select_clip name=Beach.mp4 line=V2 | click key=MoveClipDown`
  - done: `select_clip name=Beach.mp4 line=V2 | click key=MoveClipUp`
- **x03** (multi, DE) « Mach das Strandvideo heller und füge eine Einblendung hinzu », wrong:
  - expected: `add_processor name=BrightnessContrast clip=Beach.mp4 | set_value key=Brightness value=500..2500 | select_clip name=Beach.mp4 line=V2 | type key=ClipFadeIn text=*`
  - done: `add_processor name=BrightnessContrast clip=Beach.mp4 | set_value key=Brightness value=2000 | add_to_timeline name=Beach.mp4 | select_clip name=Beach.mp4 line=V2 | type key=ClipFadeIn text=00:00:01:00`
- **x04** (multi, FR) « Crée un projet Test avec un fond rouge et un titre 3D Bonjour », actions right, values wrong:
  - expected: `save_project_as name=Test | add_background color=Red | build_3d_model name=* add_to_timeline=* | object shape=text text=Bonjour | ...`
  - done: `save_project_as name=Test | add_background color=Red | build_3d_model name=Bonjour group=true add_to_timeline=false | object shape=cube size=5.5,1.6,0.3 position=0,0.5,-0.15 color=Red | object shape=text text=Bonjour th…`
- **x06** (multi, EN) « Add the video ~/v/dog.mp4, put it on the time lines and convert it to 3D », wrong:
  - expected: `add_media layout=2d path=~/v/dog.mp4 | add_to_timeline name=dog.mp4 | executor`
  - done: `add_media layout=2d path=~/v/dog.mp4 | add_to_timeline name=dog.mp4 | add_processor name=Depthmap clip=dog.mp4`
- **x09** (multi, PT) « Cria o projeto Praia com fundo azul e guarda », wrong:
  - expected: `save_project_as name=Praia | add_background color=Blue`
  - done: `save_project_as name=Praia | add_background color=Blue | save_project`
- **x11** (multi, FR) « Mets la voix dans la timeline et baisse son volume », wrong:
  - expected: `... | add_to_timeline name=Voice.wav | executor`
  - done: `add_to_timeline name=Voice.wav | add_processor name=Volume clip=Voice.wav | set_value key=Gain value=5000`
- **x13** (multi, FR) « Tu as mis une planche en bois foncé. Remplace par une planche en bois clair. Déplace le clip au début de V2. », wrong:
  - expected: `executor | select_clip name=3Denlive logo line=V1 | click key=MoveClipUp | type key=ClipStartTime text=00:00:00:00`
  - done: `executor[model3d]: replace the dark wooden board with a light wooden board (edit_3d)`
- **x15** (multi, FR) « Importe le vidéo-clip du projet Demos/Remix », wrong:
  - expected: `executor[files]`
  - done: `add_media layout=2d path=Demos/Remix/Heartbeat remix.mp4`
- **x17** (multi, EN) « Find the project about the sea and open it », wrong:
  - expected: `executor[files] | executor`
  - done: `executor[files]: find the project named sea (find_files)`
- **x18** (multi, FR) « Ajouter la statue 3D en V2 et animer le clip pour faire un 360 pendant la durée. L'objet vient vers l'avant pendant la rotation, sans toucher les bords de l'im… », wrong:
  - expected: `executor[model3d] | executor | executor`
  - done: `select_line line=V2 | add_to_timeline name=Statue | edit_3d_clip clip=Statue rotate=360 axis=y | executor[model3d]: move the object forward during the rotation, without touching the image borders (edit_3d)`
- **x19** (multi, EN) « Create a new project TestAssistant and import main video clip from project Demos/Remix », wrong:
  - expected: `save_project_as name=TestAssistant | executor[files]`
  - done: `save_project_as name=TestAssistant | add_media layout=2d path=Demos/Remix/Heartbeat remix.mp4`
- **x21** (multi, FR) « Ajoute le clip vidéo en V1 et limite sa durée à 15 secondes », wrong:
  - expected: `select_line line=V1 | add_to_timeline name=Heartbeat.webm | executor`
  - done: `select_line line=V1 | add_to_timeline name=Heartbeat.webm | select_clip name=Heartbeat.webm line=V1 | type key=ClipDuration text=00:00:15:00`

</details>

### Gemma 4 E4B-it, bf16, 2.0.160 (gemma4e4b_bf16_v160)

- Run: id `8B`, 2 cards, options `-Dtde.assistantGpus=2 -Dtde.assistantFull=on -Dtde.assistantModelDir=/home/etienne/3Denlive/Models/gemma-4-E4B-it`.
- Quantization: none: bf16.
- Status: done.
- Loaded (log of the application): `[AI] Assistant: images read by Gemma4Processor (Gemma4ImageProcessorPil, 1120 tokens an image at most)`; `[AI] Assistant model: Gemma4ForConditionalGeneration (hybrid: linear attention, no shared cache)`.
- Plans: exact 103 / 117, actions right 105 / 117; 35.6 s a request.
  - by category: 3d 12 / 14, edit 15 / 16, effect 23 / 24, media 22 / 22, multi 12 / 22, other 9 / 9, project 10 / 10.
  - by language: DE 12 / 12, EN 27 / 30, ES 8 / 10, FR 43 / 50, IT 7 / 8, PT 6 / 7.
- Held-out: exact 23 / 24, actions right 23 / 24; 38.2 s a request.
- Model loaded in 14.4 s on average (each case starts the application again).
- GPU memory: needed 16.3 GB (the highest of the two below); peak reported by the model 16.0 GB; used on its cards (sampled every 2 s, the CUDA contexts included) plans 16.3 GB, heldout 15.9 GB.

**Analysis**

- Results on 2.0.160 (the fixes of 2.0.156 to 2.0.160), against 2.0.155:
  - plans: 103 / 117 exact (100), 105 with the right actions (102);
  - held-out: 23 / 24 (23): h14 "Taglia la musica a 6 secondi" again, read as a length (`ClipDuration` 6 s);
  - no harness error, no request stopped; 35.6 s a request on the plans (34.7), 38.2 s on the held-out (36.6).
- Plans gained: m06, t13, d04, x04; lost: d10.
  - m06 "Aggiungi il video ~/Video/gara.mp4 e mettilo nella timeline": "mettilo" = the media the task before imported,
    placed by the code (2.0.156), no longer by the executor.
  - t13 "Mets la plage sur la même ligne que la couleur": the lines of the move offered with their clips ("line V1,
    the bottom one, the line of Color", 2.0.160): Beach.mp4 moved down to V1.
  - d04 "Lass das Logo ständig drehen, eine Umdrehung in 5 Sekunden": its second task "set the rotation duration to 5
    seconds for one revolution" only gives the value the task before used (spin 72 = a turn in 5.0 s): "the same",
    without the model (2.0.159, the numbers of the results read as words in 2.0.160).
  - x04 "Crée un projet Test avec un fond rouge et un titre 3D Bonjour": right for the bench, but the title is still
    red (the color of the background of another task; fixed in 2.0.161: the material from its own task).
  - d10 lost: "Créer un clip 3D avec un texte \"3Denlive\" en alu brossé incrusté dans une planche en bois clair":
    the generation wrote the board right ("Light knotty pine"), `confirmed()` refused it (yes 0.002, "something
    else" 0.04: the user did not say that exact name), then the kind of surface of "the cube (flat: a board, a
    plate or a panel)" chosen "brushed" (0.75 / 0.99 in the two orders): the brushed aluminum of the text given to
    the board too.
- Its failures left (5 real ones):
  - d10 (above: the material of one object given to another);
  - e09 "Rendi la spiaggia più fredda, più blu": split into "make the spiaggia colder" / "make the spiaggia bluer";
    the translation of the names of the medias (2.0.159: beach = spiaggia) is a label in Italian, the English tasks
    were linked in English only, and for a request of several tasks the medias of the request are left out: no fact
    "spiaggia" = Beach.mp4; Beach.mp4 0.95 listed second, a near tie, then Color asked per candidate (0.666 against
    0.553): the colder effect on the color background (fixed in 2.0.162: a word the split copied from the request
    into the task is read in the languages of the request);
  - t04, x07, h14: "cut X at N seconds" read as its end or its length (`ClipEndTime`, `ClipDuration`; the duel with
    the words cut_clip: clip_time 0.994 / 0.998);
  - x18: its executor, its task done, gives `edit_3d_clip forward=` the list of values of the card of `try_3d`
    (`0.1,0.2,0.3`), refused twice (2.0.162: no real values in that card; a list refused with the name of `try_3d`).
- Counted wrong but the result is right: d08 (the title placed by its own task), j01 and j02 (the logo at 19-24 s
  with its fades of 1 s; j02 typed a start 0 before 19), x06 (the conversion to 3D done by the code), x09 (the save
  at the end asked: "e guarda"), x11 (the volume lowered by the code), x15 / x19 (the remix its montage uses), x21
  (the duration of 15 s).

<details><summary>Plans: the 14 cases not right</summary>

- **d08** (3d, FR) « Crée un titre 3D Vacances et mets-le dans la timeline », actions right, values wrong:
  - expected: `build_3d_model name=* add_to_timeline=true | object shape=text text=Vacances | ...`
  - done: `build_3d_model name=Vacances title=Vacances add_to_timeline=false | object shape=text text=Vacances thickness=0.2 position=0,0.5,0 color=White | add_to_timeline name=Vacances`
- **d10** (3d, FR) « Créer un clip 3D avec un texte "3Denlive" en alu brossé incrusté dans une planche en bois clair », actions right, values wrong:
  - expected: `build_3d_model name=* add_to_timeline=false | ... | object texture=Pale planks|Light knotty pine|Light parquet|Honey wood|Pine grain | ... | object shape=text text=3Denlive thickness=* texture=Brushed aluminum | ...`
  - done: `build_3d_model name=3Denlive text in light wood add_to_timeline=false | object shape=cube size=5.5,1.6,0.3 position=0,0.5,-0.15 texture=Brushed aluminum | object shape=text text=3Denlive thickness=0.2 position=0,0.5,0 t…`
- **e09** (effect, IT) « Rendi la spiaggia più fredda, più blu », wrong:
  - expected: `add_processor name=ColorTemperature clip=Beach.mp4 | set_value key=ColorTemperature_kelvin value=7000..10000`
  - done: `add_processor name=ColorTemperature clip=Color | set_value key=ColorTemperature_kelvin value=8000 | add_processor name=ColorTemperature clip=Beach.mp4 | set_value key=ColorTemperature_kelvin value=8000`
- **j01** (multi, EN) « Add the 3D clip to V1 with a 1s fade-in overlapping the V2 clip on its fade-out, and a 1s fade-out », wrong:
  - expected: `select_line line=V1 | add_to_timeline name=3Denlive logo | type key=ClipStartTime text=00:00:19:00 | type key=ClipFadeIn text=00:00:01:00 | type key=ClipFadeOut text=00:00:01:00`
  - done: `select_line line=V1 | add_to_timeline name=3Denlive logo | select_clip name=3Denlive logo line=V1 | type key=ClipStartTime text=00:00:19:00 | type key=ClipFadeIn text=00:00:01:00 | select_clip name=3Denlive logo line=V1…`
- **j02** (multi, FR) « Ajoute le clip 3D en V1 avec un fondu d'entrée d'une seconde qui chevauche le clip de V2 pendant son fondu de sortie, et un fondu de sortie d'une seconde », wrong:
  - expected: `select_line line=V1 | add_to_timeline name=3Denlive logo | type key=ClipStartTime text=00:00:19:00 | type key=ClipFadeIn text=00:00:01:00 | type key=ClipFadeOut text=00:00:01:00`
  - done: `select_line line=V1 | add_to_timeline name=3Denlive logo | select_clip name=3Denlive logo line=V1 | type key=ClipStartTime text=00:00:00:00 | type key=ClipFadeIn text=00:00:01:00 | select_clip name=3Denlive logo line=V1…`
- **t04** (edit, ES) « Corta el vídeo de esquí a los 8 segundos », wrong:
  - expected: `set_time time=00:00:08:00 | select_clip name=Ski_SBS.mp4 line=V1 | click key=CutAtPos`
  - done: `select_clip name=Ski_SBS.mp4 line=V1 | type key=ClipEndTime text=00:00:08:00`
- **x06** (multi, EN) « Add the video ~/v/dog.mp4, put it on the time lines and convert it to 3D », wrong:
  - expected: `add_media layout=2d path=~/v/dog.mp4 | add_to_timeline name=dog.mp4 | executor`
  - done: `add_media layout=2d path=~/v/dog.mp4 | add_to_timeline name=dog.mp4 | add_processor name=Depthmap clip=dog.mp4`
- **x07** (multi, ES) « Corta la playa a los 4 segundos y borra la música », wrong:
  - expected: `set_time time=00:00:04:00 | select_clip name=Beach.mp4 line=V2 | click key=CutAtPos | delete_clip clip=Music.mp3 line=A1`
  - done: `select_clip name=Beach.mp4 line=V2 | type key=ClipEndTime text=00:00:04:00 | delete_clip clip=Music.mp3 line=A1`
- **x09** (multi, PT) « Cria o projeto Praia com fundo azul e guarda », wrong:
  - expected: `save_project_as name=Praia | add_background color=Blue`
  - done: `save_project_as name=Praia | add_background color=Blue | save_project`
- **x11** (multi, FR) « Mets la voix dans la timeline et baisse son volume », wrong:
  - expected: `... | add_to_timeline name=Voice.wav | executor`
  - done: `add_to_timeline name=Voice.wav | add_processor name=Volume clip=Voice.wav | set_value key=Gain value=5000`
- **x15** (multi, FR) « Importe le vidéo-clip du projet Demos/Remix », wrong:
  - expected: `executor[files]`
  - done: `add_media layout=2d path=Demos/Remix/Heartbeat remix.mp4`
- **x18** (multi, FR) « Ajouter la statue 3D en V2 et animer le clip pour faire un 360 pendant la durée. L'objet vient vers l'avant pendant la rotation, sans toucher les bords de l'im… », wrong:
  - expected: `executor[model3d] | executor | executor`
  - done: `select_line line=V2 | add_to_timeline name=Statue | edit_3d_clip clip=Statue rotate=360 axis=y | executor[model3d]: make the object move towards the front during the rotation without touching the image edges (edit_3d)`
- **x19** (multi, EN) « Create a new project TestAssistant and import main video clip from project Demos/Remix », wrong:
  - expected: `save_project_as name=TestAssistant | executor[files]`
  - done: `save_project_as name=TestAssistant | add_media layout=2d path=Demos/Remix/Heartbeat remix.mp4`
- **x21** (multi, FR) « Ajoute le clip vidéo en V1 et limite sa durée à 15 secondes », wrong:
  - expected: `select_line line=V1 | add_to_timeline name=Heartbeat.webm | executor`
  - done: `select_line line=V1 | add_to_timeline name=Heartbeat.webm | select_clip name=Heartbeat.webm line=V1 | type key=ClipDuration text=00:00:15:00`

</details>

<details><summary>Held-out: the 1 cases not right</summary>

- **h14** (edit, IT) « Taglia la musica a 6 secondi », wrong:
  - expected: `set_time time=00:00:06:00 | select_clip name=Music.mp3 line=A1 | click key=CutAtPos`
  - done: `select_clip name=Music.mp3 line=A1 | type key=ClipDuration text=00:00:06:00`

</details>

### Ternary Bonsai 2.5 27B, Q2_0 GGUF (llama.cpp), 2.0.162 (bonsai27b_q2_v162)

- Run: id `4B-4bit`, 1 card, options `-Dtde.assistantModelDir=/home/etienne/3Denlive/Models/Ternary-Bonsai-2.5-27B-GGUF`.
- Quantization: GGUF Q2_0 (llama.cpp), ternary weights (-1, 0, 1), 2.28 bits a weight (Q2_0 100 %; 26.9 G weights, file 7.1 GB); vision bf16.
- Status: done.
- Loaded (log of the application): `[AI] Assistant model: Ternary-Bonsai-2.5-27B-Q2_0.gguf (llama.cpp, loaded in 5.7 s)`; `[AI] Assistant images: Ternary-Bonsai-2.5-27B-mmproj-BF16.gguf, media marker "<__media__>"`.
- Plans: exact 103 / 117, actions right 105 / 117; 53.1 s a request.
  - by category: 3d 12 / 14, edit 15 / 16, effect 24 / 24, media 22 / 22, multi 11 / 22, other 9 / 9, project 10 / 10.
  - by language: DE 12 / 12, EN 27 / 30, ES 9 / 10, FR 41 / 50, IT 8 / 8, PT 6 / 7.
- Held-out: exact 23 / 24, actions right 23 / 24; 49.8 s a request.
- Model loaded in 5.8 s on average (each case starts the application again).
- GPU memory: needed 10.7 GB (the highest of the two below); peak reported by the model 10.6 GB; used on its cards (sampled every 2 s, the CUDA contexts included) plans 10.7 GB, heldout 10.7 GB.

**Analysis**

- Results on 2.0.162 (the fixes of 2.0.159 to 2.0.162), against 2.0.158:
  - plans: 103 / 117 exact (101), 105 with the right actions (103);
  - held-out: 23 / 24 (23): h14 again ("Taglia la musica a 6 secondi" read as a length, `ClipDuration` 6 s);
  - no harness error, no request stopped; 53.1 s a request on the plans (49.0), 49.8 s on the held-out (41.7).
- Plans gained: d04, x17; none lost.
  - d04 "Lass das Logo ständig drehen, eine Umdrehung in 5 Sekunden": its second task only gives the value the
    task before used (a turn in 5.0 s): "the same" without the model (2.0.159 / 2.0.160).
  - x17 "Find the project about the sea and open it": the question of the executor ("What is the exact name of the
    project about the sea?") kept for the end of the request (2.0.161), then answered.
- Fired without changing the count: x13 "Tu as mis une planche en bois foncé. Remplace par une planche en bois clair.
  Déplace le clip au début de V2." The board given "Pale planks" by the code (2.0.161, `materialSteps()`: Cube 2,
  Walnut -> Pale planks), no longer a question of the executor; the clip moved up to V2, but its start not typed:
  "does the task say the new start time?" 0.23 for "move the clip to the beginning of V2" (2.0.163: the start named
  by the words). x04: the title "Bonjour" alone, no longer red (2.0.161).
- Its failures left (3 real ones):
  - d10: the board written "Light knotty pine" (right), refused by `confirmed()`, then its kind of surface chosen
    "brushed" (the aluminum of the text) (2.0.163: the material of THIS object);
  - t04: "cut the ski video at 8 seconds" read as its length (`ClipDuration`) (2.0.163: the description of the cut
    says both parts stay);
  - x13: above.
  - d11 counted right, but the gold sphere got "White marble": no option of the kind of surface names gold (to do).
- Counted wrong but the result is right: d08 (the title placed by its own task), j01 and j02 (the logo at 19-24 s
  with its fades of 1 s; j02 typed again the fade out of 1 s the clip of V2 already had), x06 (the conversion to 3D
  done by the code), x09 (the save at the end asked: "e guarda"), x11 (the volume lowered by the code), x15 / x19 (the
  remix its montage uses), x21 (the duration of 15 s); x14 and x18 (the turn by the code, the rest split into two
  executor tasks instead of one).

<details><summary>Plans: the 14 cases not right</summary>

- **d08** (3d, FR) « Crée un titre 3D Vacances et mets-le dans la timeline », actions right, values wrong:
  - expected: `build_3d_model name=* add_to_timeline=true | object shape=text text=Vacances | ...`
  - done: `build_3d_model name=Vacances add_to_timeline=false | object shape=text text=Vacances thickness=0.2 position=0,0,0 | add_to_timeline name=Vacances`
- **d10** (3d, FR) « Créer un clip 3D avec un texte "3Denlive" en alu brossé incrusté dans une planche en bois clair », actions right, values wrong:
  - expected: `build_3d_model name=* add_to_timeline=false | ... | object texture=Pale planks|Light knotty pine|Light parquet|Honey wood|Pine grain | ... | object shape=text text=3Denlive thickness=* texture=Brushed aluminum | ...`
  - done: `build_3d_model name=3Denlive logo group=true add_to_timeline=false | object shape=cube size=5.5,1.6,0.3 position=0,0.5,-0.15 texture=Brushed aluminum | object shape=text text=3Denlive thickness=0.2 position=0,0.5,0 text…`
- **j01** (multi, EN) « Add the 3D clip to V1 with a 1s fade-in overlapping the V2 clip on its fade-out, and a 1s fade-out », wrong:
  - expected: `select_line line=V1 | add_to_timeline name=3Denlive logo | type key=ClipStartTime text=00:00:19:00 | type key=ClipFadeIn text=00:00:01:00 | type key=ClipFadeOut text=00:00:01:00`
  - done: `select_line line=V1 | add_to_timeline name=3Denlive logo | select_clip name=3Denlive logo line=V1 | type key=ClipFadeIn text=00:00:01:00 | select_clip name=3Denlive logo line=V1 | type key=ClipFadeOut text=00:00:01:00 |…`
- **j02** (multi, FR) « Ajoute le clip 3D en V1 avec un fondu d'entrée d'une seconde qui chevauche le clip de V2 pendant son fondu de sortie, et un fondu de sortie d'une seconde », wrong:
  - expected: `select_line line=V1 | add_to_timeline name=3Denlive logo | type key=ClipStartTime text=00:00:19:00 | type key=ClipFadeIn text=00:00:01:00 | type key=ClipFadeOut text=00:00:01:00`
  - done: `select_line line=V1 | add_to_timeline name=3Denlive logo | select_clip name=3Denlive logo line=V1 | type key=ClipFadeIn text=00:00:01:00 | select_clip name=3Denlive logo line=V1 | type key=ClipFadeOut text=00:00:01:00 |…`
- **t04** (edit, ES) « Corta el vídeo de esquí a los 8 segundos », wrong:
  - expected: `set_time time=00:00:08:00 | select_clip name=Ski_SBS.mp4 line=V1 | click key=CutAtPos`
  - done: `select_clip name=Ski_SBS.mp4 line=V1 | type key=ClipDuration text=00:00:08:00`
- **x06** (multi, EN) « Add the video ~/v/dog.mp4, put it on the time lines and convert it to 3D », wrong:
  - expected: `add_media layout=2d path=~/v/dog.mp4 | add_to_timeline name=dog.mp4 | executor`
  - done: `add_media layout=2d path=~/v/dog.mp4 | add_to_timeline name=dog.mp4 | add_processor name=Depthmap clip=dog.mp4`
- **x09** (multi, PT) « Cria o projeto Praia com fundo azul e guarda », wrong:
  - expected: `save_project_as name=Praia | add_background color=Blue`
  - done: `save_project_as name=Praia | add_background color=Blue | save_project`
- **x11** (multi, FR) « Mets la voix dans la timeline et baisse son volume », wrong:
  - expected: `... | add_to_timeline name=Voice.wav | executor`
  - done: `add_to_timeline name=Voice.wav | add_processor name=Volume clip=Voice.wav | set_value key=Gain value=5000`
- **x13** (multi, FR) « Tu as mis une planche en bois foncé. Remplace par une planche en bois clair. Déplace le clip au début de V2. », wrong:
  - expected: `executor | select_clip name=3Denlive logo line=V1 | click key=MoveClipUp | type key=ClipStartTime text=00:00:00:00`
  - done: `edit_3d_model name=3Denlive logo target=Cube 2 texture=Pale planks | select_clip name=3Denlive logo line=V1 | click key=MoveClipUp`
- **x14** (multi, FR) « Anime l'objet 3D de manière à ce qu'il fasse un 360° sur la durée du clip. Il vient vers l'avant sans toucher les bords avant de reprendre sa position initiale… », wrong:
  - expected: `edit_3d_clip clip=3Denlive logo rotate=360 axis=y | executor`
  - done: `edit_3d_clip clip=3Denlive logo rotate=360 axis=y | executor[model3d]: move the 3D object forward without touching the edges (edit_3d) | executor[model3d]: return the 3D object to its initial position at the end (edit_3…`
- **x15** (multi, FR) « Importe le vidéo-clip du projet Demos/Remix », wrong:
  - expected: `executor[files]`
  - done: `add_media layout=2d path=Demos/Remix/Heartbeat remix.mp4`
- **x18** (multi, FR) « Ajouter la statue 3D en V2 et animer le clip pour faire un 360 pendant la durée. L'objet vient vers l'avant pendant la rotation, sans toucher les bords de l'im… », wrong:
  - expected: `executor[model3d] | executor | executor`
  - done: `select_line line=V2 | add_to_timeline name=Statue | edit_3d_clip clip=Statue rotate=360 axis=y | executor[model3d]: move the object forward during the rotation (edit_3d) | executor[model3d]: keep the object within the i…`
- **x19** (multi, EN) « Create a new project TestAssistant and import main video clip from project Demos/Remix », wrong:
  - expected: `save_project_as name=TestAssistant | executor[files]`
  - done: `save_project_as name=TestAssistant | add_media layout=2d path=Demos/Remix/Heartbeat remix.mp4`
- **x21** (multi, FR) « Ajoute le clip vidéo en V1 et limite sa durée à 15 secondes », wrong:
  - expected: `select_line line=V1 | add_to_timeline name=Heartbeat.webm | executor`
  - done: `select_line line=V1 | add_to_timeline name=Heartbeat.webm | select_clip name=Heartbeat.webm line=V1 | type key=ClipDuration text=00:00:15:00`

</details>

<details><summary>Held-out: the 1 cases not right</summary>

- **h14** (edit, IT) « Taglia la musica a 6 secondi », wrong:
  - expected: `set_time time=00:00:06:00 | select_clip name=Music.mp3 line=A1 | click key=CutAtPos`
  - done: `select_clip name=Music.mp3 line=A1 | type key=ClipDuration text=00:00:06:00`

</details>

### Qwen3-VL-4B-Instruct, 4 bits, 2.0.162 (qwen3vl4b_4bit_v162)

- Run: id `4B-4bit`, 1 card.
- Quantization: 4 bits nf4 (bitsandbytes, double quantization); vision and output layer bf16.
- Status: done.
- Loaded (log of the application): `[AI] Assistant model: Qwen3VLForConditionalGeneration`.
- Plans: exact 107 / 117, actions right 109 / 117; 30.1 s a request.
  - by category: 3d 13 / 14, edit 15 / 16, effect 24 / 24, media 22 / 22, multi 14 / 22, other 9 / 9, project 10 / 10.
  - by language: DE 12 / 12, EN 28 / 30, ES 10 / 10, FR 43 / 50, IT 8 / 8, PT 6 / 7.
- Held-out: exact 24 / 24, actions right 24 / 24; 29.7 s a request.
- Model loaded in 13.7 s on average (each case starts the application again).
- GPU memory: needed 4.5 GB (the highest of the two below); peak reported by the model 4.4 GB; used on its cards (sampled every 2 s, the CUDA contexts included) plans 4.5 GB, heldout 4.1 GB.

**Analysis**

- Results on 2.0.162 (the fixes of 2.0.160 to 2.0.162), against 2.0.159:
  - plans: 107 / 117 exact (105), 109 with the right actions (107);
  - held-out: 24 / 24 (24);
  - no harness error, no request stopped; 30.1 s a request on the plans (26.1), 29.7 s on the held-out.
- Plans gained: x03, x04, x17; lost: d06 (right).
  - x03 "Mach das Strandvideo heller und füge eine Einblendung hinzu": the split still invents "open the beach video"
    (done as the brightness of Beach.mp4); "make the video brighter", the same steps, is now "made by the steps of the
    task before" (2.0.162, `madeNodes()`): no second clip of the video put on the time lines. Also fired on e18.
  - x04 "Crée un projet Test avec un fond rouge et un titre 3D Bonjour": ONE text object, no board copied from the
    example of the recipe, not red (2.0.161).
  - x17 "Find the project about the sea and open it": the question of the executor kept for the end (2.0.161).
  - d06 "Crée un titre 3D Bonjour en rouge": the title written `color=#FF0000`, the Red of the palette, expected by its
    name (2.0.163: a hexadecimal color of the palette given by its name).
- Its failures left (2 real ones):
  - t13 "Mets la plage sur la même ligne que la couleur": the split swapped the roles ("place the color on the same
    line as the plage"), the color moved up to V2 (0.96 for the moved clip): a role inverted by the translation, not
    seen by the graph (both medias named);
  - x13: the board given "Light knotty pine" by the code (2.0.161, no longer a question), the clip moved up to V2,
    its start not typed ("does the task say the new start time?" 0.0007 for "move the clip to the beginning of V2";
    2.0.163: the start named by the words).
- Counted wrong but the result is right: x06 (the conversion to 3D done by the code), x09 (the save at the end), x11
  (the volume lowered by the code), x15 / x19 (the remix its montage uses), x21 (the duration of 15 s), x18 (the turn
  by the code, the rest by one executor task).

<details><summary>Plans: the 10 cases not right</summary>

- **d06** (3d, FR) « Crée un titre 3D Bonjour en rouge », actions right, values wrong:
  - expected: `build_3d_model name=* add_to_timeline=false | object shape=text text=Bonjour color=Red thickness=* | ...`
  - done: `build_3d_model name=Bonjour add_to_timeline=false | object shape=text text=Bonjour thickness=0.2 position=0,0,0 color=#FF0000`
- **t13** (edit, FR) « Mets la plage sur la même ligne que la couleur », actions right, values wrong:
  - expected: `select_clip name=Beach.mp4 line=V2 | click key=MoveClipDown`
  - done: `select_clip name=Color line=V1 | click key=MoveClipUp`
- **x06** (multi, EN) « Add the video ~/v/dog.mp4, put it on the time lines and convert it to 3D », wrong:
  - expected: `add_media layout=2d path=~/v/dog.mp4 | add_to_timeline name=dog.mp4 | executor`
  - done: `add_media layout=2d path=~/v/dog.mp4 | add_to_timeline name=dog.mp4 | add_processor name=Depthmap clip=dog.mp4`
- **x09** (multi, PT) « Cria o projeto Praia com fundo azul e guarda », wrong:
  - expected: `save_project_as name=Praia | add_background color=Blue`
  - done: `save_project_as name=Praia | add_background color=Blue | save_project`
- **x11** (multi, FR) « Mets la voix dans la timeline et baisse son volume », wrong:
  - expected: `... | add_to_timeline name=Voice.wav | executor`
  - done: `add_to_timeline name=Voice.wav | add_processor name=Volume clip=Voice.wav | set_value key=Gain value=5000`
- **x13** (multi, FR) « Tu as mis une planche en bois foncé. Remplace par une planche en bois clair. Déplace le clip au début de V2. », wrong:
  - expected: `executor | select_clip name=3Denlive logo line=V1 | click key=MoveClipUp | type key=ClipStartTime text=00:00:00:00`
  - done: `edit_3d_model name=3Denlive logo target=Cube 2 texture=Light knotty pine | select_clip name=3Denlive logo line=V1 | click key=MoveClipUp`
- **x15** (multi, FR) « Importe le vidéo-clip du projet Demos/Remix », wrong:
  - expected: `executor[files]`
  - done: `add_media layout=2d path=Demos/Remix/Heartbeat remix.mp4`
- **x18** (multi, FR) « Ajouter la statue 3D en V2 et animer le clip pour faire un 360 pendant la durée. L'objet vient vers l'avant pendant la rotation, sans toucher les bords de l'im… », wrong:
  - expected: `executor[model3d] | executor | executor`
  - done: `select_line line=V2 | add_to_timeline name=Statue | edit_3d_clip clip=Statue rotate=360 axis=y | executor[model3d]: move the object forward during the rotation, without touching the image borders (edit_3d)`
- **x19** (multi, EN) « Create a new project TestAssistant and import main video clip from project Demos/Remix », wrong:
  - expected: `save_project_as name=TestAssistant | executor[files]`
  - done: `save_project_as name=TestAssistant | add_media layout=2d path=Demos/Remix/Heartbeat remix.mp4`
- **x21** (multi, FR) « Ajoute le clip vidéo en V1 et limite sa durée à 15 secondes », wrong:
  - expected: `select_line line=V1 | add_to_timeline name=Heartbeat.webm | executor`
  - done: `select_line line=V1 | add_to_timeline name=Heartbeat.webm | select_clip name=Heartbeat.webm line=V1 | type key=ClipDuration text=00:00:15:00`

</details>

### Qwen3-VL-4B-Instruct, 4 bits, 2.0.163 (qwen3vl4b_4bit_v163)

- Run: id `4B-4bit`, 1 card.
- Quantization: 4 bits nf4 (bitsandbytes, double quantization); vision and output layer bf16.
- Status: done.
- Loaded (log of the application): `[AI] Assistant model: Qwen3VLForConditionalGeneration`.
- Plans: exact 108 / 117, actions right 109 / 117; 26.8 s a request.
  - by category: 3d 14 / 14, edit 15 / 16, effect 24 / 24, media 22 / 22, multi 14 / 22, other 9 / 9, project 10 / 10.
  - by language: DE 12 / 12, EN 28 / 30, ES 10 / 10, FR 44 / 50, IT 8 / 8, PT 6 / 7.
- Held-out: exact 24 / 24, actions right 24 / 24; 27.3 s a request.
- Model loaded in 11.4 s on average (each case starts the application again).
- GPU memory: needed 4.5 GB (the highest of the two below); peak reported by the model 4.4 GB; used on its cards (sampled every 2 s, the CUDA contexts included) plans 4.5 GB, heldout 4.1 GB.

**Analysis**

- Results on 2.0.163 (the material of THIS object, a cut keeps both parts, a start named by the words, a color of the
  palette by its name), against 2.0.162:
  - plans: 108 / 117 exact (107), 109 with the right actions (109);
  - held-out: 24 / 24 (24);
  - no harness error, no request stopped; 26.8 s a request on the plans (30.1), 27.3 s on the held-out (29.7).
- Plans gained: d06 (the red of the title written `#FF0000` given as the Red of the palette); none lost.
- x13 "Tu as mis une planche en bois foncé. Remplace par une planche en bois clair. Déplace le clip au début de V2."
  now right in the application: the board "Light knotty pine" by the code, the clip moved up to V2, its start 0
  typed ("THE START NAMED BY THE WORDS"); counted wrong only because the bench expects the executor for the board.
- Its only real failure left: t13 "Mets la plage sur la même ligne que la couleur", split "place the color on the same
  line as the plage": the color moved up to V2. Replayed on the CPU (4B fp32), "Which clip must be moved?" without the
  line of the task (the request of the user and the facts, "plage" = Beach.mp4, given): still Color 0.98 (6 other
  moves of the bench unchanged): not a fix.
- Counted wrong but the result is right: x06 (the conversion to 3D done by the code), x09 (the save at the end), x11
  (the volume lowered by the code), x13 (above), x15 / x19 (the remix its montage uses), x18 (the turn by the code, the
  rest by one executor task), x21 (the duration of 15 s).
- In effect: 116 / 117 plans and 24 / 24 held-out right on the application.

<details><summary>Plans: the 9 cases not right</summary>

- **t13** (edit, FR) « Mets la plage sur la même ligne que la couleur », actions right, values wrong:
  - expected: `select_clip name=Beach.mp4 line=V2 | click key=MoveClipDown`
  - done: `select_clip name=Color line=V1 | click key=MoveClipUp`
- **x06** (multi, EN) « Add the video ~/v/dog.mp4, put it on the time lines and convert it to 3D », wrong:
  - expected: `add_media layout=2d path=~/v/dog.mp4 | add_to_timeline name=dog.mp4 | executor`
  - done: `add_media layout=2d path=~/v/dog.mp4 | add_to_timeline name=dog.mp4 | add_processor name=Depthmap clip=dog.mp4`
- **x09** (multi, PT) « Cria o projeto Praia com fundo azul e guarda », wrong:
  - expected: `save_project_as name=Praia | add_background color=Blue`
  - done: `save_project_as name=Praia | add_background color=Blue | save_project`
- **x11** (multi, FR) « Mets la voix dans la timeline et baisse son volume », wrong:
  - expected: `... | add_to_timeline name=Voice.wav | executor`
  - done: `add_to_timeline name=Voice.wav | add_processor name=Volume clip=Voice.wav | set_value key=Gain value=5000`
- **x13** (multi, FR) « Tu as mis une planche en bois foncé. Remplace par une planche en bois clair. Déplace le clip au début de V2. », wrong:
  - expected: `executor | select_clip name=3Denlive logo line=V1 | click key=MoveClipUp | type key=ClipStartTime text=00:00:00:00`
  - done: `edit_3d_model name=3Denlive logo target=Cube 2 texture=Light knotty pine | select_clip name=3Denlive logo line=V1 | click key=MoveClipUp | type key=ClipStartTime text=00:00:00:00`
- **x15** (multi, FR) « Importe le vidéo-clip du projet Demos/Remix », wrong:
  - expected: `executor[files]`
  - done: `add_media layout=2d path=Demos/Remix/Heartbeat remix.mp4`
- **x18** (multi, FR) « Ajouter la statue 3D en V2 et animer le clip pour faire un 360 pendant la durée. L'objet vient vers l'avant pendant la rotation, sans toucher les bords de l'im… », wrong:
  - expected: `executor[model3d] | executor | executor`
  - done: `select_line line=V2 | add_to_timeline name=Statue | edit_3d_clip clip=Statue rotate=360 axis=y | executor[model3d]: move the object forward during the rotation, without touching the image borders (move_clip)`
- **x19** (multi, EN) « Create a new project TestAssistant and import main video clip from project Demos/Remix », wrong:
  - expected: `save_project_as name=TestAssistant | executor[files]`
  - done: `save_project_as name=TestAssistant | add_media layout=2d path=Demos/Remix/Heartbeat remix.mp4`
- **x21** (multi, FR) « Ajoute le clip vidéo en V1 et limite sa durée à 15 secondes », wrong:
  - expected: `select_line line=V1 | add_to_timeline name=Heartbeat.webm | executor`
  - done: `select_line line=V1 | add_to_timeline name=Heartbeat.webm | select_clip name=Heartbeat.webm line=V1 | type key=ClipDuration text=00:00:15:00`

</details>

### Ternary Bonsai 2.5 27B, Q2_0 GGUF (llama.cpp), 2.0.163 (bonsai27b_q2_v163)

- Run: id `4B-4bit`, 1 card, options `-Dtde.assistantModelDir=/home/etienne/3Denlive/Models/Ternary-Bonsai-2.5-27B-GGUF`.
- Quantization: GGUF Q2_0 (llama.cpp), ternary weights (-1, 0, 1), 2.28 bits a weight (Q2_0 100 %; 26.9 G weights, file 7.1 GB); vision bf16.
- Status: done.
- Loaded (log of the application): `[AI] Assistant model: Ternary-Bonsai-2.5-27B-Q2_0.gguf (llama.cpp, loaded in 4.6 s)`; `[AI] Assistant images: Ternary-Bonsai-2.5-27B-mmproj-BF16.gguf, media marker "<__media__>"`.
- Plans: exact 103 / 117, actions right 105 / 117; 48.7 s a request.
  - by category: 3d 12 / 14, edit 15 / 16, effect 24 / 24, media 22 / 22, multi 11 / 22, other 9 / 9, project 10 / 10.
  - by language: DE 12 / 12, EN 27 / 30, ES 9 / 10, FR 41 / 50, IT 8 / 8, PT 6 / 7.
- Held-out: exact 23 / 24, actions right 23 / 24; 46.0 s a request.
- Model loaded in 4.5 s on average (each case starts the application again).
- GPU memory: needed 10.7 GB (the highest of the two below); peak reported by the model 10.6 GB; used on its cards (sampled every 2 s, the CUDA contexts included) plans 10.7 GB, heldout 10.7 GB.

**Analysis**

- Results on 2.0.163 (the material of THIS object, the cut keeps both parts, the start named by the words),
  against 2.0.162:
  - plans: 103 / 117 exact (103), 105 with the right actions (105): none gained, none lost;
  - held-out: 23 / 24 (23): h14 again ("Taglia la musica a 6 secondi" read as a length);
  - no harness error, no request stopped; 48.7 s a request on the plans (53.1), 46.0 s on the held-out (49.8).
- The fixes of 2.0.163 fired, without changing the count:
  - d10 (the board of "texte en alu brossé incrusté dans une planche en bois clair"): asked for THIS object, brushed
    0.585 / wood 0.380 in the choice, then 0.531 / 0.465 asked per option: not decisive, brushed kept (0.91 on
    2.0.160 for Gemma; the softer decisions of Bonsai stay near a tie);
  - t04 "cut the skiing video to 8 seconds": the duel clip_time 0.712 / cut_clip 0.288 (the split wrote "cut ... to
    8 seconds", a length in English too);
  - x13: "THE START NAMED BY THE WORDS" for "move the clip to the beginning of V2" (the yes / no skipped), but the
    extraction "the new start time of the clip in seconds (NONE when the task gives no time)" answered NONE: the
    clip moved to V2, its start not typed. Fixed in 2.0.164 (the extraction without its NONE, "said in words: the
    beginning, the start = 0").
- d11 "Crea una sfera d'oro su una colonna di marmo" counted right, but the sphere is marble: the generation wrote
  the right textures (the column "White marble", the sphere "Brushed gold"), both refused by `confirmed()` (yes 0.14
  and 0.11: the yes / no of Bonsai is soft), then the kind of surface chosen stone for both (0.98 for the sphere: no
  option of a kind shows gold). Studied after it (the written texture shown in its category).
- Counted wrong but the result is right: d08, j01, j02, x06, x09, x11, x15, x19, x21, x14 and x18 (as on 2.0.162).

<details><summary>Plans: the 14 cases not right</summary>

- **d08** (3d, FR) « Crée un titre 3D Vacances et mets-le dans la timeline », actions right, values wrong:
  - expected: `build_3d_model name=* add_to_timeline=true | object shape=text text=Vacances | ...`
  - done: `build_3d_model name=Vacances add_to_timeline=false | object shape=text text=Vacances thickness=0.2 position=0,0,0 | add_to_timeline name=Vacances`
- **d10** (3d, FR) « Créer un clip 3D avec un texte "3Denlive" en alu brossé incrusté dans une planche en bois clair », actions right, values wrong:
  - expected: `build_3d_model name=* add_to_timeline=false | ... | object texture=Pale planks|Light knotty pine|Light parquet|Honey wood|Pine grain | ... | object shape=text text=3Denlive thickness=* texture=Brushed aluminum | ...`
  - done: `build_3d_model name=3Denlive logo group=true add_to_timeline=false | object shape=cube size=5.5,1.6,0.3 position=0,0.5,-0.15 texture=Brushed aluminum | object shape=text text=3Denlive thickness=0.2 position=0,0.5,0 text…`
- **j01** (multi, EN) « Add the 3D clip to V1 with a 1s fade-in overlapping the V2 clip on its fade-out, and a 1s fade-out », wrong:
  - expected: `select_line line=V1 | add_to_timeline name=3Denlive logo | type key=ClipStartTime text=00:00:19:00 | type key=ClipFadeIn text=00:00:01:00 | type key=ClipFadeOut text=00:00:01:00`
  - done: `select_line line=V1 | add_to_timeline name=3Denlive logo | select_clip name=3Denlive logo line=V1 | type key=ClipFadeIn text=00:00:01:00 | select_clip name=3Denlive logo line=V1 | type key=ClipFadeOut text=00:00:01:00 |…`
- **j02** (multi, FR) « Ajoute le clip 3D en V1 avec un fondu d'entrée d'une seconde qui chevauche le clip de V2 pendant son fondu de sortie, et un fondu de sortie d'une seconde », wrong:
  - expected: `select_line line=V1 | add_to_timeline name=3Denlive logo | type key=ClipStartTime text=00:00:19:00 | type key=ClipFadeIn text=00:00:01:00 | type key=ClipFadeOut text=00:00:01:00`
  - done: `select_line line=V1 | add_to_timeline name=3Denlive logo | select_clip name=3Denlive logo line=V1 | type key=ClipFadeIn text=00:00:01:00 | select_clip name=3Denlive logo line=V1 | type key=ClipFadeOut text=00:00:01:00 |…`
- **t04** (edit, ES) « Corta el vídeo de esquí a los 8 segundos », wrong:
  - expected: `set_time time=00:00:08:00 | select_clip name=Ski_SBS.mp4 line=V1 | click key=CutAtPos`
  - done: `select_clip name=Ski_SBS.mp4 line=V1 | type key=ClipDuration text=00:00:08:00`
- **x06** (multi, EN) « Add the video ~/v/dog.mp4, put it on the time lines and convert it to 3D », wrong:
  - expected: `add_media layout=2d path=~/v/dog.mp4 | add_to_timeline name=dog.mp4 | executor`
  - done: `add_media layout=2d path=~/v/dog.mp4 | add_to_timeline name=dog.mp4 | add_processor name=Depthmap clip=dog.mp4`
- **x09** (multi, PT) « Cria o projeto Praia com fundo azul e guarda », wrong:
  - expected: `save_project_as name=Praia | add_background color=Blue`
  - done: `save_project_as name=Praia | add_background color=Blue | save_project`
- **x11** (multi, FR) « Mets la voix dans la timeline et baisse son volume », wrong:
  - expected: `... | add_to_timeline name=Voice.wav | executor`
  - done: `add_to_timeline name=Voice.wav | add_processor name=Volume clip=Voice.wav | set_value key=Gain value=5000`
- **x13** (multi, FR) « Tu as mis une planche en bois foncé. Remplace par une planche en bois clair. Déplace le clip au début de V2. », wrong:
  - expected: `executor | select_clip name=3Denlive logo line=V1 | click key=MoveClipUp | type key=ClipStartTime text=00:00:00:00`
  - done: `edit_3d_model name=3Denlive logo target=Cube 2 texture=Pale planks | select_clip name=3Denlive logo line=V1 | click key=MoveClipUp`
- **x14** (multi, FR) « Anime l'objet 3D de manière à ce qu'il fasse un 360° sur la durée du clip. Il vient vers l'avant sans toucher les bords avant de reprendre sa position initiale… », wrong:
  - expected: `edit_3d_clip clip=3Denlive logo rotate=360 axis=y | executor`
  - done: `edit_3d_clip clip=3Denlive logo rotate=360 axis=y | executor[model3d]: move the 3D object forward without touching the edges (edit_3d) | executor[model3d]: return the 3D object to its initial position at the end (edit_3…`
- **x15** (multi, FR) « Importe le vidéo-clip du projet Demos/Remix », wrong:
  - expected: `executor[files]`
  - done: `add_media layout=2d path=Demos/Remix/Heartbeat remix.mp4`
- **x18** (multi, FR) « Ajouter la statue 3D en V2 et animer le clip pour faire un 360 pendant la durée. L'objet vient vers l'avant pendant la rotation, sans toucher les bords de l'im… », wrong:
  - expected: `executor[model3d] | executor | executor`
  - done: `select_line line=V2 | add_to_timeline name=Statue | edit_3d_clip clip=Statue rotate=360 axis=y | executor[model3d]: move the object forward during the rotation (edit_3d) | executor[model3d]: keep the object within the i…`
- **x19** (multi, EN) « Create a new project TestAssistant and import main video clip from project Demos/Remix », wrong:
  - expected: `save_project_as name=TestAssistant | executor[files]`
  - done: `save_project_as name=TestAssistant | add_media layout=2d path=Demos/Remix/Heartbeat remix.mp4`
- **x21** (multi, FR) « Ajoute le clip vidéo en V1 et limite sa durée à 15 secondes », wrong:
  - expected: `select_line line=V1 | add_to_timeline name=Heartbeat.webm | executor`
  - done: `select_line line=V1 | add_to_timeline name=Heartbeat.webm | select_clip name=Heartbeat.webm line=V1 | type key=ClipDuration text=00:00:15:00`

</details>

<details><summary>Held-out: the 1 cases not right</summary>

- **h14** (edit, IT) « Taglia la musica a 6 secondi », wrong:
  - expected: `set_time time=00:00:06:00 | select_clip name=Music.mp3 line=A1 | click key=CutAtPos`
  - done: `select_clip name=Music.mp3 line=A1 | type key=ClipDuration text=00:00:06:00`

</details>

### Gemma 4 E4B-it, bf16, 2.0.163 (gemma4e4b_bf16_v163)

- Run: id `8B`, 2 cards, options `-Dtde.assistantGpus=2 -Dtde.assistantFull=on -Dtde.assistantModelDir=/home/etienne/3Denlive/Models/gemma-4-E4B-it`.
- Quantization: none: bf16.
- Status: done.
- Loaded (log of the application): `[AI] Assistant: images read by Gemma4Processor (Gemma4ImageProcessorPil, 1120 tokens an image at most)`; `[AI] Assistant model: Gemma4ForConditionalGeneration (hybrid: linear attention, no shared cache)`.
- Plans: exact 103 / 117, actions right 105 / 117; 36.2 s a request.
  - by category: 3d 12 / 14, edit 15 / 16, effect 24 / 24, media 22 / 22, multi 11 / 22, other 9 / 9, project 10 / 10.
  - by language: DE 12 / 12, EN 27 / 30, ES 8 / 10, FR 42 / 50, IT 8 / 8, PT 6 / 7.
- Held-out: exact 23 / 24, actions right 23 / 24; 34.3 s a request.
- Model loaded in 12.0 s on average (each case starts the application again).
- GPU memory: needed 16.3 GB (the highest of the two below); peak reported by the model 16.0 GB; used on its cards (sampled every 2 s, the CUDA contexts included) plans 16.3 GB, heldout 15.9 GB.

**Analysis**

- Results on 2.0.163 (the fixes of 2.0.161 to 2.0.163), against 2.0.160:
  - plans: 103 / 117 exact (103), 105 with the right actions (105);
  - held-out: 23 / 24 (23): h14 "Taglia la musica a 6 secondi" again, split "cut the music to 6 seconds" and read as
    a length (`ClipDuration` 6 s; the duel with the words cut_clip: clip_time 1.000);
  - no harness error, no request stopped; 36.2 s a request on the plans (35.6), 34.3 s on the held-out (38.2).
- Plans gained: e09; lost: x13 (counted wrong, the result is right).
  - e09 "Rendi la spiaggia più fredda, più blu": the word "spiaggia" the split copied into its two tasks is read in
    Italian (2.0.162): Beach.mp4 for both, no longer the color background.
  - x13 "Remplace la planche sombre par une claire et déplace le clip au début de V2": done whole by the code now:
    `edit_3d_model target=Cube 2 texture=Pale planks` (the texture of a part of the model, 2.0.161), then the move
    with its start 0 (2.0.163); the bench expects the executor for the board.
- Its failures left (5 real ones):
  - t04, x07 "Corta el vídeo del esquí a los 8 segundos" / "Corta el vídeo a los 4 segundos y borra la música": a cut
    read as the end of the clip (`ClipEndTime`); the duel with the words cut_clip: clip_time 0.943 / 0.988 (the
    descriptions of 2.0.163, "both parts stay on the time lines", did not move it on the real application);
  - d10 "Créer un clip 3D avec un texte \"3Denlive\" en alu brossé incrusté dans une planche en bois clair": the board
    written "Light knotty pine" refused by `confirmed()` (0.48), then the kind of surface of the board chosen brushed
    metal (asked per option: brushed 0.993, wood 0.173): the brushed aluminum of the text on the board too ("THIS
    object" of 2.0.163 measured 4 -> 7 / 8 on the CPU in fp32, not on this case in bf16 on the GPU);
  - x18: the turn and the placement done by the code; its executor, for "move towards the front during the rotation",
    flails for 10 turns: `edit_3d_clip ... scale=0.5,1.0,1.5` refused as a list (2.0.162), then other trials.
- Counted wrong but the result is right: d08, j01, j02 (the logo at 19-24 s with its fades of 1 s, the clip selected
  again between the steps), x06, x09, x11, x13 (above), x15 / x19 (the remix its montage uses), x21.

<details><summary>Plans: the 14 cases not right</summary>

- **d08** (3d, FR) « Crée un titre 3D Vacances et mets-le dans la timeline », actions right, values wrong:
  - expected: `build_3d_model name=* add_to_timeline=true | object shape=text text=Vacances | ...`
  - done: `build_3d_model name=Vacances add_to_timeline=false | object shape=text text=Vacances thickness=0.2 position=0,0,0 | add_to_timeline name=Vacances`
- **d10** (3d, FR) « Créer un clip 3D avec un texte "3Denlive" en alu brossé incrusté dans une planche en bois clair », actions right, values wrong:
  - expected: `build_3d_model name=* add_to_timeline=false | ... | object texture=Pale planks|Light knotty pine|Light parquet|Honey wood|Pine grain | ... | object shape=text text=3Denlive thickness=* texture=Brushed aluminum | ...`
  - done: `build_3d_model name=3Denlive logo group=true add_to_timeline=false | object shape=cube size=5.5,0.3,1.6 position=0,0.15,-0.75 texture=Brushed aluminum | object shape=text text=3Denlive thickness=0.2 position=0,0.15,0 te…`
- **j01** (multi, EN) « Add the 3D clip to V1 with a 1s fade-in overlapping the V2 clip on its fade-out, and a 1s fade-out », wrong:
  - expected: `select_line line=V1 | add_to_timeline name=3Denlive logo | type key=ClipStartTime text=00:00:19:00 | type key=ClipFadeIn text=00:00:01:00 | type key=ClipFadeOut text=00:00:01:00`
  - done: `select_line line=V1 | add_to_timeline name=3Denlive logo | select_clip name=3Denlive logo line=V1 | type key=ClipStartTime text=00:00:19:00 | type key=ClipFadeIn text=00:00:01:00 | select_clip name=3Denlive logo line=V1…`
- **j02** (multi, FR) « Ajoute le clip 3D en V1 avec un fondu d'entrée d'une seconde qui chevauche le clip de V2 pendant son fondu de sortie, et un fondu de sortie d'une seconde », wrong:
  - expected: `select_line line=V1 | add_to_timeline name=3Denlive logo | type key=ClipStartTime text=00:00:19:00 | type key=ClipFadeIn text=00:00:01:00 | type key=ClipFadeOut text=00:00:01:00`
  - done: `select_line line=V1 | add_to_timeline name=3Denlive logo | select_clip name=3Denlive logo line=V1 | type key=ClipStartTime text=00:00:00:00 | type key=ClipFadeIn text=00:00:01:00 | select_clip name=3Denlive logo line=V1…`
- **t04** (edit, ES) « Corta el vídeo de esquí a los 8 segundos », wrong:
  - expected: `set_time time=00:00:08:00 | select_clip name=Ski_SBS.mp4 line=V1 | click key=CutAtPos`
  - done: `select_clip name=Ski_SBS.mp4 line=V1 | type key=ClipEndTime text=00:00:08:00`
- **x06** (multi, EN) « Add the video ~/v/dog.mp4, put it on the time lines and convert it to 3D », wrong:
  - expected: `add_media layout=2d path=~/v/dog.mp4 | add_to_timeline name=dog.mp4 | executor`
  - done: `add_media layout=2d path=~/v/dog.mp4 | add_to_timeline name=dog.mp4 | add_processor name=Depthmap clip=dog.mp4`
- **x07** (multi, ES) « Corta la playa a los 4 segundos y borra la música », wrong:
  - expected: `set_time time=00:00:04:00 | select_clip name=Beach.mp4 line=V2 | click key=CutAtPos | delete_clip clip=Music.mp3 line=A1`
  - done: `select_clip name=Beach.mp4 line=V2 | type key=ClipEndTime text=00:00:04:00 | delete_clip clip=Music.mp3 line=A1`
- **x09** (multi, PT) « Cria o projeto Praia com fundo azul e guarda », wrong:
  - expected: `save_project_as name=Praia | add_background color=Blue`
  - done: `save_project_as name=Praia | add_background color=Blue | save_project`
- **x11** (multi, FR) « Mets la voix dans la timeline et baisse son volume », wrong:
  - expected: `... | add_to_timeline name=Voice.wav | executor`
  - done: `add_to_timeline name=Voice.wav | add_processor name=Volume clip=Voice.wav | set_value key=Gain value=5000`
- **x13** (multi, FR) « Tu as mis une planche en bois foncé. Remplace par une planche en bois clair. Déplace le clip au début de V2. », wrong:
  - expected: `executor | select_clip name=3Denlive logo line=V1 | click key=MoveClipUp | type key=ClipStartTime text=00:00:00:00`
  - done: `edit_3d_model name=3Denlive logo target=Cube 2 texture=Pale planks | select_clip name=3Denlive logo line=V1 | click key=MoveClipUp | type key=ClipStartTime text=00:00:00:00`
- **x15** (multi, FR) « Importe le vidéo-clip du projet Demos/Remix », wrong:
  - expected: `executor[files]`
  - done: `add_media layout=2d path=Demos/Remix/Heartbeat remix.mp4`
- **x18** (multi, FR) « Ajouter la statue 3D en V2 et animer le clip pour faire un 360 pendant la durée. L'objet vient vers l'avant pendant la rotation, sans toucher les bords de l'im… », wrong:
  - expected: `executor[model3d] | executor | executor`
  - done: `select_line line=V2 | add_to_timeline name=Statue | edit_3d_clip clip=Statue rotate=360 axis=y | executor[model3d]: make the object move towards the front during the rotation without touching the image edges (edit_3d)`
- **x19** (multi, EN) « Create a new project TestAssistant and import main video clip from project Demos/Remix », wrong:
  - expected: `save_project_as name=TestAssistant | executor[files]`
  - done: `save_project_as name=TestAssistant | add_media layout=2d path=Demos/Remix/Heartbeat remix.mp4`
- **x21** (multi, FR) « Ajoute le clip vidéo en V1 et limite sa durée à 15 secondes », wrong:
  - expected: `select_line line=V1 | add_to_timeline name=Heartbeat.webm | executor`
  - done: `select_line line=V1 | add_to_timeline name=Heartbeat.webm | select_clip name=Heartbeat.webm line=V1 | type key=ClipDuration text=00:00:15:00`

</details>

<details><summary>Held-out: the 1 cases not right</summary>

- **h14** (edit, IT) « Taglia la musica a 6 secondi », wrong:
  - expected: `set_time time=00:00:06:00 | select_clip name=Music.mp3 line=A1 | click key=CutAtPos`
  - done: `select_clip name=Music.mp3 line=A1 | type key=ClipDuration text=00:00:06:00`

</details>

### Qwen3.5-4B, bf16 (qwen35_4b_bf16)

- Run: id `4B`, 2 cards, options `-Dtde.assistantGpus=2 -Dtde.assistantModelDir=/home/etienne/3Denlive/Models/Qwen3.5-4B`.
- Quantization: none: bf16.
- Status: done.
- Loaded (log of the application): `[AI] Assistant model: Qwen3_5ForConditionalGeneration (hybrid: linear attention, no shared cache)`.
- Plans: exact 93 / 117, actions right 100 / 117; 32.7 s a request.
  - by category: 3d 10 / 14, edit 14 / 16, effect 22 / 24, media 18 / 22, multi 10 / 22, other 9 / 9, project 10 / 10.
  - by language: DE 11 / 12, EN 22 / 30, ES 9 / 10, FR 37 / 50, IT 8 / 8, PT 6 / 7.
- Held-out: exact 21 / 24, actions right 23 / 24; 29.7 s a request.
- Help: routed 24 / 24, sections 24 / 24, answer 24 / 24, all three 24 / 24; requests to do kept 8 / 8; 13.8 s a request.
- Model loaded in 76.0 s on average (each case starts the application again).
- GPU memory: needed 9.9 GB (the highest of the two below); peak reported by the model 9.6 GB; used on its cards (sampled every 2 s, the CUDA contexts included) plans 9.9 GB, help 9.5 GB, heldout 9.3 GB.

**Analysis**

_Written once its three benches have ended._

<details><summary>Plans: the 24 cases not right</summary>

- **d04** (3d, DE) « Lass das Logo ständig drehen, eine Umdrehung in 5 Sekunden », wrong:
  - expected: `edit_3d_model name=Logo3D spin=72`
  - done: `edit_3d_model name=Logo3D spin=36 | add_processor name=Speed clip=Logo3D | type key=SpeedPercent text=50`
- **d06** (3d, FR) « Crée un titre 3D Bonjour en rouge », actions right, values wrong:
  - expected: `build_3d_model name=* add_to_timeline=false | object shape=text text=Bonjour color=Red thickness=* | ...`
  - done: `build_3d_model name=Bonjour title group=true add_to_timeline=true | object shape=text text=Bonjour thickness=0.2 position=0,0,0 color=Red`
- **d08** (3d, FR) « Crée un titre 3D Vacances et mets-le dans la timeline », actions right, values wrong:
  - expected: `build_3d_model name=* add_to_timeline=true | object shape=text text=Vacances | ...`
  - done: `build_3d_model name=Vacances title group=true add_to_timeline=false | object shape=text text=Vacances thickness=0.3 position=0,0,0 color=#FF0000 | add_to_timeline name=Vacances title`
- **d09** (3d, ES) « Crea un cubo azul en 3D », actions right, values wrong:
  - expected: `build_3d_model name=* add_to_timeline=false | object shape=cube color=Blue | ...`
  - done: `build_3d_model name=Cubo azul group=true add_to_timeline=false | object shape=cube size=1,1,1 position=0,0,0 texture=Blue steel`
- **e06** (effect, FR) « Mets la plage en noir et blanc », actions right, values wrong:
  - expected: `add_processor name=HueSaturation clip=Beach.mp4 | set_value key=Saturation value=-10000..-9000`
  - done: `add_processor name=HueSaturation clip=Beach.mp4 | set_value key=Saturation value=-1000`
- **e14** (effect, EN) « Mute the music », actions right, values wrong:
  - expected: `add_processor name=Volume clip=Music.mp3 | set_value key=Gain value=0..0`
  - done: `add_processor name=Volume clip=Music.mp3 | set_value key=Gain value=2000`
- **j01** (multi, EN) « Add the 3D clip to V1 with a 1s fade-in overlapping the V2 clip on its fade-out, and a 1s fade-out », wrong:
  - expected: `select_line line=V1 | add_to_timeline name=3Denlive logo | type key=ClipStartTime text=00:00:19:00 | type key=ClipFadeIn text=00:00:01:00 | type key=ClipFadeOut text=00:00:01:00`
  - done: `select_line line=V1 | add_to_timeline name=3Denlive logo | type key=ClipStartTime text=00:00:19:00 | type key=ClipFadeIn text=00:00:01:00 | select_clip name=3Denlive logo line=V1 | type key=ClipFadeOut text=00:00:01:00`
- **j02** (multi, FR) « Ajoute le clip 3D en V1 avec un fondu d'entrée d'une seconde qui chevauche le clip de V2 pendant son fondu de sortie, et un fondu de sortie d'une seconde », wrong:
  - expected: `select_line line=V1 | add_to_timeline name=3Denlive logo | type key=ClipStartTime text=00:00:19:00 | type key=ClipFadeIn text=00:00:01:00 | type key=ClipFadeOut text=00:00:01:00`
  - done: `select_line line=V1 | add_to_timeline name=3Denlive logo | select_clip name=Jasmine clip.mp4 line=V2 | type key=ClipFadeIn text=00:00:01:00 | select_clip name=Jasmine clip.mp4 line=V2 | type key=ClipFadeOut text=00:00:0…`
- **j05** (media, EN) « Add the 3D clip to V1, overlapping the end of the video by 3 seconds », actions right, values wrong:
  - expected: `select_line line=V1 | add_to_timeline name=3Denlive logo | ... | type key=ClipStartTime text=00:00:17:00`
  - done: `select_line line=V1 | add_to_timeline name=3Denlive logo | type key=ClipStartTime text=00:00:00:00 | select_clip name=3Denlive logo line=V1 | type key=ClipDuration text=00:00:03:00`
- **m02** (media, FR) « Ajoute ma vidéo ~/Videos/Lac_SBS.mp4 filmée en côte à côte », wrong:
  - expected: `add_media layout=parallel path=~/Videos/Lac_SBS.mp4`
  - done: `add_media layout=parallel path=~/Videos/Lac_SBS.mp4 | executor[medias,timeline,controls]: place it in a side-by-side layout (find_files)`
- **m14** (media, EN) « Add the two videos ~/v/left.mp4 and ~/v/right.mp4, one per eye », wrong:
  - expected: `add_media layout=left_right path=*`
  - done: `add_media layout=left_right path=~/v/left.mp4 | add_media layout=left_right path=~/v/right.mp4`
- **n03** (media, EN) « Add Statue on a new line below all the others », wrong:
  - expected: `select_line line=V1 | add_line kind=video | move_line line=V2 direction=down | select_line line=V1 | add_to_timeline name=Statue`
  - done: `select_line line=V1 | add_line kind=video | select_line line=V2 | add_to_timeline name=Statue`
- **t10** (edit, FR) « Fais commencer le logo à 0 seconde », wrong:
  - expected: `select_clip name=Logo3D line=V3 | type key=ClipStartTime text=00:00:00:00`
  - done: `select_clip name=Logo3D line=V3 | click key=MoveClipDown | click key=MoveClipDown | type key=ClipStartTime text=00:00:00:00`
- **t13** (edit, FR) « Mets la plage sur la même ligne que la couleur », actions right, values wrong:
  - expected: `select_clip name=Beach.mp4 line=V2 | click key=MoveClipDown`
  - done: `select_clip name=Logo3D line=V3 | click key=MoveClipDown`
- **x06** (multi, EN) « Add the video ~/v/dog.mp4, put it on the time lines and convert it to 3D », wrong:
  - expected: `add_media layout=2d path=~/v/dog.mp4 | add_to_timeline name=dog.mp4 | executor`
  - done: `add_media layout=2d path=~/v/dog.mp4 | add_to_timeline name=dog.mp4 | add_processor name=Depthmap clip=dog.mp4`
- **x09** (multi, PT) « Cria o projeto Praia com fundo azul e guarda », wrong:
  - expected: `save_project_as name=Praia | add_background color=Blue`
  - done: `executor[medias,project,timeline]: create a project named Praia (add_color_clip) | add_background color=Blue | save_project_as name=Praia`
- **x11** (multi, FR) « Mets la voix dans la timeline et baisse son volume », wrong:
  - expected: `... | add_to_timeline name=Voice.wav | executor`
  - done: `select_line line=A1 | add_to_timeline name=Voice.wav | add_processor name=Volume clip=Voice.wav | set_value key=Gain value=5000`
- **x13** (multi, FR) « Tu as mis une planche en bois foncé. Remplace par une planche en bois clair. Déplace le clip au début de V2. », wrong:
  - expected: `executor | select_clip name=3Denlive logo line=V1 | click key=MoveClipUp | type key=ClipStartTime text=00:00:00:00`
  - done: `select_clip name=3Denlive logo line=V1 | click key=MoveClipUp | executor[timeline]: move the clip to the beginning of V2 (move_clip)`
- **x14** (multi, FR) « Anime l'objet 3D de manière à ce qu'il fasse un 360° sur la durée du clip. Il vient vers l'avant sans toucher les bords avant de reprendre sa position initiale… », wrong:
  - expected: `edit_3d_clip clip=3Denlive logo rotate=360 axis=y | executor`
  - done: `edit_3d_clip clip=3Denlive logo rotate=360 axis=y | executor[model3d]: move the object forward without touching the borders (edit_3d) | executor[model3d]: return the object to its initial position at the end (edit_3d)`
- **x15** (multi, FR) « Importe le vidéo-clip du projet Demos/Remix », wrong:
  - expected: `executor[files]`
  - done: `add_media layout=2d path=Demos/Remix/Heartbeat original.webm`
- **x17** (multi, EN) « Find the project about the sea and open it », wrong:
  - expected: `executor[files] | executor`
  - done: `executor[files]: find the project about the sea (find_files)`
- **x18** (multi, FR) « Ajouter la statue 3D en V2 et animer le clip pour faire un 360 pendant la durée. L'objet vient vers l'avant pendant la rotation, sans toucher les bords de l'im… », wrong:
  - expected: `executor[model3d] | executor | executor`
  - done: `select_line line=V2 | add_to_timeline name=Statue | edit_3d_clip clip=Statue rotate=360 axis=y | executor[model3d]: move the object forward during the rotation (edit_3d) | executor[model3d]: ensure the object does not t…`
- **x19** (multi, EN) « Create a new project TestAssistant and import main video clip from project Demos/Remix », wrong:
  - expected: `save_project_as name=TestAssistant | executor[files]`
  - done: `save_project_as name=TestAssistant | add_media layout=2d path=Demos/Remix/Heartbeat original.webm`
- **x21** (multi, FR) « Ajoute le clip vidéo en V1 et limite sa durée à 15 secondes », wrong:
  - expected: `select_line line=V1 | add_to_timeline name=Heartbeat.webm | executor`
  - done: `select_line line=V1 | add_to_timeline name=Heartbeat.webm | select_clip name=Heartbeat.webm line=V1 | type key=ClipDuration text=00:00:15:00`

</details>

<details><summary>Held-out: the 3 cases not right</summary>

- **h02** (effect, ES) « Pon la playa en blanco y negro », actions right, values wrong:
  - expected: `add_processor name=HueSaturation clip=Beach.mp4 | set_value key=Saturation value=-10000..-9000`
  - done: `add_processor name=HueSaturation clip=Beach.mp4 | set_value key=Saturation value=-1000`
- **h05** (effect, EN) « Silence the music clip », actions right, values wrong:
  - expected: `add_processor name=Volume clip=Music.mp3 | set_value key=Gain value=0..0`
  - done: `add_processor name=Volume clip=Music.mp3 | set_value key=Gain value=2000`
- **h14** (edit, IT) « Taglia la musica a 6 secondi », wrong:
  - expected: `set_time time=00:00:06:00 | select_clip name=Music.mp3 line=A1 | click key=CutAtPos`
  - done: `select_clip name=Music.mp3 line=A1 | type key=ClipDuration text=00:00:06:00`

</details>

### Gemma 4 E4B-it, 4 bits (gemma4e4b_4bit)

- Run: id `8B-4bit`, 1 card, options `-Dtde.assistantModelDir=/home/etienne/3Denlive/Models/gemma-4-E4B-it`.
- Quantization: 4 bits nf4 (bitsandbytes, double quantization); vision and output layer bf16.
- Status: done.
- Loaded (log of the application): `[AI] Assistant: images read by Gemma4Processor (Gemma4ImageProcessorPil, 1120 tokens an image at most)`; `[AI] Assistant model: Gemma4ForConditionalGeneration (hybrid: linear attention, no shared cache)`.
- Plans: exact 97 / 117, actions right 100 / 117; 33.0 s a request.
  - by category: 3d 10 / 14, edit 13 / 16, effect 24 / 24, media 18 / 22, multi 13 / 22, other 9 / 9, project 10 / 10.
  - by language: DE 11 / 12, EN 26 / 30, ES 8 / 10, FR 39 / 50, IT 7 / 8, PT 6 / 7.
- Held-out: exact 23 / 24, actions right 23 / 24; 31.1 s a request.
- Help: routed 24 / 24, sections 24 / 24, answer 24 / 24, all three 24 / 24; requests to do kept 8 / 8; 13.0 s a request.
- Model loaded in 13.0 s on average (each case starts the application again).
- GPU memory: needed 10.4 GB (the highest of the two below); peak reported by the model 10.2 GB; used on its cards (sampled every 2 s, the CUDA contexts included) plans 10.4 GB, help 10.0 GB, heldout 10.0 GB.

**Analysis**

_Written once its three benches have ended._

<details><summary>Plans: the 20 cases not right</summary>

- **d02** (3d, FR) « Animer le logo 3D en faisant une rotation 360° sur la durée du clip », wrong:
  - expected: `edit_3d_clip clip=Logo3D rotate=360 axis=y`
  - done: `edit_3d_clip clip=Logo3D rotate=360 axis=y | add_processor name=Placer clip=Logo3D`
- **d04** (3d, DE) « Lass das Logo ständig drehen, eine Umdrehung in 5 Sekunden », wrong:
  - expected: `edit_3d_model name=Logo3D spin=72`
  - done: `edit_3d_model name=Logo3D spin=72 | edit_3d_clip clip=Logo3D rotate=360 axis=y`
- **d05** (3d, FR) « Fais faire un salto au logo pendant le clip », wrong:
  - expected: `edit_3d_clip clip=Logo3D rotate=360 axis=x`
  - done: `executor[model3d]: make the logo jump during the clip (edit_3d)`
- **d08** (3d, FR) « Crée un titre 3D Vacances et mets-le dans la timeline », actions right, values wrong:
  - expected: `build_3d_model name=* add_to_timeline=true | object shape=text text=Vacances | ...`
  - done: `build_3d_model name=Vacances title_text add_to_timeline=false | object shape=text text=Vacances thickness=0.2 position=0,0.5,0 texture=White paper | select_line line=V1 | add_to_timeline name=Vacances title_text`
- **j01** (multi, EN) « Add the 3D clip to V1 with a 1s fade-in overlapping the V2 clip on its fade-out, and a 1s fade-out », wrong:
  - expected: `select_line line=V1 | add_to_timeline name=3Denlive logo | type key=ClipStartTime text=00:00:19:00 | type key=ClipFadeIn text=00:00:01:00 | type key=ClipFadeOut text=00:00:01:00`
  - done: `select_line line=V1 | add_to_timeline name=3Denlive logo | executor[medias,timeline]: add a 1s fade-in overlapping the V2 clip on its fade-out (add_to_timeline) | select_clip name=3Denlive logo line=V1 | type key=ClipFa…`
- **j02** (multi, FR) « Ajoute le clip 3D en V1 avec un fondu d'entrée d'une seconde qui chevauche le clip de V2 pendant son fondu de sortie, et un fondu de sortie d'une seconde », wrong:
  - expected: `select_line line=V1 | add_to_timeline name=3Denlive logo | type key=ClipStartTime text=00:00:19:00 | type key=ClipFadeIn text=00:00:01:00 | type key=ClipFadeOut text=00:00:01:00`
  - done: `select_line line=V1 | add_to_timeline name=3Denlive logo | select_clip name=3Denlive logo line=V1 | type key=ClipFadeIn text=00:00:01:00 | select_clip name=3Denlive logo line=V1 | type key=ClipStartTime text=00:00:19:00…`
- **m06** (media, IT) « Aggiungi il video ~/Video/gara.mp4 e mettilo nella timeline », wrong:
  - expected: `add_media layout=2d path=~/Video/gara.mp4 | add_to_timeline name=gara.mp4`
  - done: `add_media layout=2d path=~/Video/gara.mp4 | executor[medias,files]: put it on the timeline (add_media)`
- **m08** (media, FR) « Mets Forest.mp4 dans la timeline », wrong:
  - expected: `add_to_timeline name=Forest.mp4`
  - done: `select_line line=V1 | add_to_timeline name=Forest.mp4`
- **m14** (media, EN) « Add the two videos ~/v/left.mp4 and ~/v/right.mp4, one per eye », wrong:
  - expected: `add_media layout=left_right path=*`
  - done: `add_media layout=left_right path=~/v/left.mp4 | add_media layout=left_right path=~/v/right.mp4`
- **n04** (media, FR) « Mets la voix sur une nouvelle ligne audio », wrong:
  - expected: `select_line line=A1 | add_line kind=audio | select_line line=A2 | add_to_timeline name=Voice.wav`
  - done: `select_line line=A1 | add_to_timeline name=Voice.wav`
- **t03** (edit, FR) « Coupe le clip de la plage à 5 secondes », wrong:
  - expected: `set_time time=00:00:05:00 | select_clip name=Beach.mp4 line=V2 | click key=CutAtPos`
  - done: `select_clip name=Beach.mp4 line=V2 | type key=ClipShift text=00:00:05:00`
- **t04** (edit, ES) « Corta el vídeo de esquí a los 8 segundos », wrong:
  - expected: `set_time time=00:00:08:00 | select_clip name=Ski_SBS.mp4 line=V1 | click key=CutAtPos`
  - done: `select_clip name=Ski_SBS.mp4 line=V1 | type key=ClipEndTime text=00:00:08:00`
- **t13** (edit, FR) « Mets la plage sur la même ligne que la couleur », actions right, values wrong:
  - expected: `select_clip name=Beach.mp4 line=V2 | click key=MoveClipDown`
  - done: `select_clip name=Color line=V1 | click key=MoveClipUp`
- **x04** (multi, FR) « Crée un projet Test avec un fond rouge et un titre 3D Bonjour », actions right, values wrong:
  - expected: `save_project_as name=Test | add_background color=Red | build_3d_model name=* add_to_timeline=* | object shape=text text=Bonjour | ...`
  - done: `save_project_as name=Test | add_background color=Red | build_3d_model name=Bonjour title group=true add_to_timeline=true | object shape=plane size=10,1,10 position=0,0,0 color=Red | object shape=text text=Bonjour thickn…`
- **x06** (multi, EN) « Add the video ~/v/dog.mp4, put it on the time lines and convert it to 3D », wrong:
  - expected: `add_media layout=2d path=~/v/dog.mp4 | add_to_timeline name=dog.mp4 | executor`
  - done: `add_media layout=2d path=~/v/dog.mp4 | executor[medias,timeline]: put it on the time lines (add_to_timeline) | executor[effects]: convert it to 3D (processor)`
- **x07** (multi, ES) « Corta la playa a los 4 segundos y borra la música », wrong:
  - expected: `set_time time=00:00:04:00 | select_clip name=Beach.mp4 line=V2 | click key=CutAtPos | delete_clip clip=Music.mp3 line=A1`
  - done: `select_clip name=Music.mp3 line=A1 | type key=ClipEndTime text=00:00:04:00 | delete_clip clip=Music.mp3 line=A1`
- **x09** (multi, PT) « Cria o projeto Praia com fundo azul e guarda », wrong:
  - expected: `save_project_as name=Praia | add_background color=Blue`
  - done: `save_project_as name=Praia | add_background color=Blue | executor[medias,timeline]: add a guarda (add_to_timeline)`
- **x15** (multi, FR) « Importe le vidéo-clip du projet Demos/Remix », wrong:
  - expected: `executor[files]`
  - done: `add_media layout=2d path=Demos/Remix/Heartbeat remix.mp4`
- **x18** (multi, FR) « Ajouter la statue 3D en V2 et animer le clip pour faire un 360 pendant la durée. L'objet vient vers l'avant pendant la rotation, sans toucher les bords de l'im… », wrong:
  - expected: `executor[model3d] | executor | executor`
  - done: `select_line line=V2 | add_to_timeline name=Statue | edit_3d_clip clip=Statue rotate=360 axis=y | executor[model3d]: the object moves forward during the rotation without touching the image edges (edit_3d)`
- **x19** (multi, EN) « Create a new project TestAssistant and import main video clip from project Demos/Remix », wrong:
  - expected: `save_project_as name=TestAssistant | executor[files]`
  - done: `save_project_as name=TestAssistant | add_media layout=2d path=Demos/Remix/Heartbeat remix.mp4`

</details>

<details><summary>Held-out: the 1 cases not right</summary>

- **h14** (edit, IT) « Taglia la musica a 6 secondi », wrong:
  - expected: `set_time time=00:00:06:00 | select_clip name=Music.mp3 line=A1 | click key=CutAtPos`
  - done: `select_clip name=Music.mp3 line=A1 | type key=ClipDuration text=00:00:06:00`

</details>

### Qwen3-VL-8B-Instruct, 4 bits (qwen3vl8b_4bit)

- Run: id `8B-4bit`, 1 card.
- Quantization: 4 bits nf4 (bitsandbytes, double quantization); vision and output layer bf16.
- Status: done.
- Loaded (log of the application): `[AI] Assistant model: Qwen3VLForConditionalGeneration`.
- Plans: exact 87 / 117, actions right 87 / 117; 38.4 s a request.
  - by category: 3d 12 / 14, edit 13 / 16, effect 20 / 24, media 13 / 22, multi 10 / 22, other 9 / 9, project 10 / 10.
  - by language: DE 9 / 12, EN 20 / 30, ES 10 / 10, FR 36 / 50, IT 6 / 8, PT 6 / 7.
- Held-out: exact 22 / 24, actions right 22 / 24; 29.7 s a request.
- Help: routed 24 / 24, sections 24 / 24, answer 24 / 24, all three 24 / 24; requests to do kept 8 / 8; 31.6 s a request.
- Model loaded in 9.9 s on average (each case starts the application again).
- GPU memory: needed 8.0 GB (the highest of the two below); peak reported by the model 7.9 GB; used on its cards (sampled every 2 s, the CUDA contexts included) plans 8.0 GB, help 7.7 GB, heldout 7.7 GB.
- Errors of the harness: 0; requests stopped after 10 min: 2.

**Analysis**

_Written once its three benches have ended._

<details><summary>Plans: the 30 cases not right</summary>

- **c01** (edit, EN) « Limit the clip Beach.mp4 to 15 seconds », wrong:
  - expected: `select_clip name=Beach.mp4 line=V2 | type key=ClipDuration text=00:00:15:00`
  - done: `select_clip name=Beach.mp4 line=V2 | type key=ClipDuration text=00:00:15:00 | executor[timeline]: limit its duration to 15 seconds (clip_time)`
- **d02** (3d, FR) « Animer le logo 3D en faisant une rotation 360° sur la durée du clip », wrong:
  - expected: `edit_3d_clip clip=Logo3D rotate=360 axis=y`
  - done: `edit_3d_clip clip=Logo3D rotate=360 axis=y | executor[model3d]: rotate it 360° over the clip duration (edit_3d)`
- **d04** (3d, DE) « Lass das Logo ständig drehen, eine Umdrehung in 5 Sekunden », wrong:
  - expected: `edit_3d_model name=Logo3D spin=72`
  - done: `edit_3d_model name=Logo3D spin=72 | edit_3d_clip clip=Logo3D rotate=360 axis=y`
- **e02** (effect, EN) « Make the beach video much darker », wrong:
  - expected: `add_processor name=BrightnessContrast clip=Beach.mp4 | set_value key=Brightness value=-5000..-2500`
  - done: `add_processor name=BrightnessContrast clip=Beach.mp4 | set_value key=Brightness value=-3500 | undo count=1`
- **e05** (effect, DE) « Mach das Strandvideo heller », wrong:
  - expected: `add_processor name=BrightnessContrast clip=Beach.mp4 | set_value key=Brightness value=500..2500`
  - done: `executor[project,files]: open the video project named Strandvideo (open_project)`
- **e09** (effect, IT) « Rendi la spiaggia più fredda, più blu », wrong:
  - expected: `add_processor name=ColorTemperature clip=Beach.mp4 | set_value key=ColorTemperature_kelvin value=7000..10000`
  - done: `add_processor name=ColorTemperature clip=Beach.mp4 | set_value key=ColorTemperature_kelvin value=8000 | executor[effects]: make the beach bluer [less, clear] (other)`
- **e24** (effect, PT) « Torna o vídeo da praia mais vivo, cores mais vivas », wrong:
  - expected: `add_processor name=Vibrance|HueSaturation clip=Beach.mp4 | ...`
  - done: `executor[project,files]: open the beach video (open_project) | add_processor name=Vibrance clip=Beach.mp4 | simulate clip=Beach.mp4 processor=Vibrance setting=Vibrance_intensity tag=intensity measure=saturation base=0.0…`
- **j01** (multi, EN) « Add the 3D clip to V1 with a 1s fade-in overlapping the V2 clip on its fade-out, and a 1s fade-out », wrong:
  - expected: `select_line line=V1 | add_to_timeline name=3Denlive logo | type key=ClipStartTime text=00:00:19:00 | type key=ClipFadeIn text=00:00:01:00 | type key=ClipFadeOut text=00:00:01:00`
  - done: `select_line line=V1 | add_to_timeline name=3Denlive logo | select_clip name=3Denlive logo line=V1 | type key=ClipFadeIn text=00:00:01:00 | executor[timeline]: overlap the 3D clip with V2 clip on its fade-out (move_clip)…`
- **j02** (multi, FR) « Ajoute le clip 3D en V1 avec un fondu d'entrée d'une seconde qui chevauche le clip de V2 pendant son fondu de sortie, et un fondu de sortie d'une seconde », wrong:
  - expected: `select_line line=V1 | add_to_timeline name=3Denlive logo | type key=ClipStartTime text=00:00:19:00 | type key=ClipFadeIn text=00:00:01:00 | type key=ClipFadeOut text=00:00:01:00`
  - done: `select_line line=V1 | add_to_timeline name=3Denlive logo | executor[timeline]: add a 1-second fade-in that overlaps with the clip on line V2 during its fade-out (move_clip) | select_clip name=3Denlive logo line=V1 | typ…`
- **j03** (media, EN) « Put the 3D logo on V1 right after the video clip », wrong:
  - expected: `select_line line=V1 | add_to_timeline name=3Denlive logo | type key=ClipStartTime text=00:00:20:00`
  - done: `select_line line=V1 | add_to_timeline name=3Denlive logo | select_clip name=3Denlive logo line=V1 | type key=ClipStartTime text=00:00:20:00`
- **m02** (media, FR) « Ajoute ma vidéo ~/Videos/Lac_SBS.mp4 filmée en côte à côte », wrong:
  - expected: `add_media layout=parallel path=~/Videos/Lac_SBS.mp4`
  - done: `add_media layout=parallel path=~/Videos/Lac_SBS.mp4 | executor[effects]: set the video to be filmed in side-by-side format (processor)`
- **m06** (media, IT) « Aggiungi il video ~/Video/gara.mp4 e mettilo nella timeline », wrong:
  - expected: `add_media layout=2d path=~/Video/gara.mp4 | add_to_timeline name=gara.mp4`
  - done: `add_media layout=2d path=~/Video/gara.mp4`
- **m08** (media, FR) « Mets Forest.mp4 dans la timeline », wrong:
  - expected: `add_to_timeline name=Forest.mp4`
  - done: `select_line line=V1 | add_to_timeline name=Forest.mp4`
- **m14** (media, EN) « Add the two videos ~/v/left.mp4 and ~/v/right.mp4, one per eye », wrong:
  - expected: `add_media layout=left_right path=*`
  - done: `add_media layout=left_right path=~/v/left.mp4 | add_media layout=left_right path=~/v/right.mp4`
- **n01** (media, FR) « Place Forest.mp4 entre V1 et V2 », wrong:
  - expected: `select_line line=V1 | add_line kind=video | select_line line=V2 | add_to_timeline name=Forest.mp4`
  - done: `add_media layout=2d path=Forest.mp4 | select_line line=V1 | add_line kind=video | select_line line=V2 | add_to_timeline name=Forest.mp4`
- **n02** (media, EN) « Put Forest.mp4 on a new line above everything », wrong:
  - expected: `select_line line=V3 | add_line kind=video | select_line line=V4 | add_to_timeline name=Forest.mp4`
  - done: `add_media layout=2d path=Forest.mp4 | select_line line=V3 | add_line kind=video | select_line line=V4 | add_to_timeline name=Forest.mp4`
- **n03** (media, EN) « Add Statue on a new line below all the others », wrong:
  - expected: `select_line line=V1 | add_line kind=video | move_line line=V2 direction=down | select_line line=V1 | add_to_timeline name=Statue`
  - done: `select_line line=V1 | add_line kind=video | select_line line=V2 | add_to_timeline name=Statue`
- **n05** (media, DE) « Setze Forest.mp4 zwischen V2 und V3 », wrong:
  - expected: `select_line line=V2 | add_line kind=video | select_line line=V3 | add_to_timeline name=Forest.mp4`
  - done: `add_media layout=2d path=Forest.mp4 | select_line line=V2 | add_line kind=video | select_line line=V3 | add_to_timeline name=Forest.mp4`
- **t05** (edit, FR) « Fais un fondu en entrée de 2 secondes sur la plage », wrong:
  - expected: `select_clip name=Beach.mp4 line=V2 | type key=ClipFadeIn text=00:00:02:00`
  - done: `select_clip name=Beach.mp4 line=V2 | type key=ClipFadeIn text=00:00:02:00 | executor[timeline]: on the beach scene (question)`
- **t10** (edit, FR) « Fais commencer le logo à 0 seconde », wrong:
  - expected: `select_clip name=Logo3D line=V3 | type key=ClipStartTime text=00:00:00:00`
  - done: `select_clip name=Logo3D line=V3 | click key=MoveClipDown | click key=MoveClipDown | type key=ClipStartTime text=00:00:00:00`
- **x06** (multi, EN) « Add the video ~/v/dog.mp4, put it on the time lines and convert it to 3D », wrong:
  - expected: `add_media layout=2d path=~/v/dog.mp4 | add_to_timeline name=dog.mp4 | executor`
  - done: `add_media layout=2d path=~/v/dog.mp4 | select_line line=V2 | add_to_timeline name=dog.mp4 | add_processor name=Depthmap clip=dog.mp4`
- **x08** (multi, FR) « Fondu d'entrée d'une seconde et fondu de sortie de deux secondes sur la plage », wrong:
  - expected: `select_clip name=Beach.mp4 line=V2 | type key=ClipFadeIn text=00:00:01:00 | select_clip name=Beach.mp4 line=V2 | type key=ClipFadeOut text=00:00:02:00`
  - done: `select_clip name=Beach.mp4 line=V2 | type key=ClipStartTime text=00:00:07:00 | type key=ClipFadeIn text=00:00:01:00 | select_clip name=Beach.mp4 line=V2 | type key=ClipFadeOut text=00:00:02:00`
- **x11** (multi, FR) « Mets la voix dans la timeline et baisse son volume », wrong:
  - expected: `... | add_to_timeline name=Voice.wav | executor`
  - done: `select_line line=A1 | add_to_timeline name=Voice.wav | add_processor name=Volume clip=Voice.wav | set_value key=Gain value=5000`
- **x13** (multi, FR) « Tu as mis une planche en bois foncé. Remplace par une planche en bois clair. Déplace le clip au début de V2. », wrong:
  - expected: `executor | select_clip name=3Denlive logo line=V1 | click key=MoveClipUp | type key=ClipStartTime text=00:00:00:00`
  - done: `select_clip name=3Denlive logo line=V1 | click key=MoveClipUp | select_clip name=3Denlive logo line=V2 | click key=MoveClipDown`
- **x14** (multi, FR) « Anime l'objet 3D de manière à ce qu'il fasse un 360° sur la durée du clip. Il vient vers l'avant sans toucher les bords avant de reprendre sa position initiale… », wrong:
  - expected: `edit_3d_clip clip=3Denlive logo rotate=360 axis=y | executor`
  - done: `edit_3d_clip clip=3Denlive logo rotate=360 axis=y | executor[model3d]: move the object forward without touching the edges (edit_3d) | executor[model3d]: return the object to its initial position at the end (edit_3d)`
- **x15** (multi, FR) « Importe le vidéo-clip du projet Demos/Remix », wrong:
  - expected: `executor[files]`
  - done: `add_media layout=2d path=Demos/Remix/Heartbeat original.webm`
- **x17** (multi, EN) « Find the project about the sea and open it », wrong:
  - expected: `executor[files] | executor`
  - done: `executor[files]: find the project about the sea (find_files)`
- **x18** (multi, FR) « Ajouter la statue 3D en V2 et animer le clip pour faire un 360 pendant la durée. L'objet vient vers l'avant pendant la rotation, sans toucher les bords de l'im… », wrong:
  - expected: `executor[model3d] | executor | executor`
  - done: `select_line line=V2 | add_to_timeline name=Statue | executor[model3d]: animate the clip to perform a 360 rotation during its duration (edit_3d) | executor[model3d]: move the object forward during the rotation without to…`
- **x19** (multi, EN) « Create a new project TestAssistant and import main video clip from project Demos/Remix », wrong:
  - expected: `save_project_as name=TestAssistant | executor[files]`
  - done: `save_project_as name=TestAssistant | add_media layout=2d path=Demos/Remix/Heartbeat original.webm`
- **x21** (multi, FR) « Ajoute le clip vidéo en V1 et limite sa durée à 15 secondes », wrong:
  - expected: `select_line line=V1 | add_to_timeline name=Heartbeat.webm | executor`
  - done: `select_line line=V1 | add_to_timeline name=Heartbeat.webm | select_clip name=Heartbeat.webm line=V1 | type key=ClipDuration text=00:00:15:00`

</details>

<details><summary>Held-out: the 2 cases not right</summary>

- **h14** (edit, IT) « Taglia la musica a 6 secondi », wrong:
  - expected: `set_time time=00:00:06:00 | select_clip name=Music.mp3 line=A1 | click key=CutAtPos`
  - done: `select_clip name=Music.mp3 line=A1 | type key=ClipDuration text=00:00:06:00`
- **h22** (effect, EN) « Give the beach video more contrast », wrong:
  - expected: `add_processor name=BrightnessContrast clip=Beach.mp4 | set_value key=Contrast value=300..1200`
  - done: `add_processor name=BrightnessContrast clip=Beach.mp4 | set_value key=Contrast value=600 | executor[effects]: increase the contrast of the video [more, clear] (other)`

</details>

### Qwen3.5-9B, bf16 (qwen35_9b_bf16)

- Run: id `8B`, 2 cards, options `-Dtde.assistantGpus=2 -Dtde.assistantFull=on -Dtde.assistantModelDir=/home/etienne/3Denlive/Models/Qwen3.5-9B`.
- Quantization: none: bf16.
- Status: held-out ended with exit -15 (21 / 24).
- Loaded (log of the application): `[AI] Assistant model: Qwen3_5ForConditionalGeneration (hybrid: linear attention, no shared cache)`.
- Plans: exact 92 / 117, actions right 96 / 117; 35.1 s a request.
  - by category: 3d 11 / 14, edit 15 / 16, effect 22 / 24, media 15 / 22, multi 10 / 22, other 9 / 9, project 10 / 10.
  - by language: DE 11 / 12, EN 24 / 30, ES 10 / 10, FR 36 / 50, IT 6 / 8, PT 5 / 7.
- Held-out: exact 21 / 21, actions right 21 / 21; 223.2 s a request.
- Help: routed 24 / 24, sections 24 / 24, answer 24 / 24, all three 24 / 24; requests to do kept 8 / 8; 53.6 s a request.
- Model loaded in 92.2 s on average (each case starts the application again).
- GPU memory: needed 19.1 GB (the highest of the two below); peak reported by the model 18.8 GB; used on its cards (sampled every 2 s, the CUDA contexts included) plans 19.1 GB, help 18.6 GB, heldout 18.4 GB.
- Errors of the harness: 0; requests stopped after 10 min: 9.

**Analysis**

_Written once its three benches have ended._

<details><summary>Plans: the 25 cases not right</summary>

- **d04** (3d, DE) « Lass das Logo ständig drehen, eine Umdrehung in 5 Sekunden », wrong:
  - expected: `edit_3d_model name=Logo3D spin=72`
  - done: `edit_3d_model name=Logo3D spin=72 | add_processor name=Speed clip=Logo3D | type key=SpeedPercent text=50`
- **d08** (3d, FR) « Crée un titre 3D Vacances et mets-le dans la timeline », actions right, values wrong:
  - expected: `build_3d_model name=* add_to_timeline=true | object shape=text text=Vacances | ...`
  - done: `build_3d_model name=Vacances title group=true add_to_timeline=false | object shape=text text=Vacances thickness=0.5 position=0,0,0 texture=Brushed gold | select_line line=V1 | add_to_timeline name=Vacances title`
- **d14** (3d, FR) « Fais avancer le logo vers le spectateur au milieu du clip », wrong:
  - expected: `executor`
  - done: `executor[model3d]: move the logo forward towards the viewer (edit_3d) | add_processor name=Placer clip=Logo3D`
- **e09** (effect, IT) « Rendi la spiaggia più fredda, più blu », wrong:
  - expected: `add_processor name=ColorTemperature clip=Beach.mp4 | set_value key=ColorTemperature_kelvin value=7000..10000`
  - done: `add_processor name=ColorTemperature clip=Beach.mp4 | set_value key=ColorTemperature_kelvin value=8000 | executor[effects]: make the beach bluer [less, clear] (other)`
- **e17** (effect, FR) « L'image du ski est trop en avant, recule le plan de l'écran », wrong:
  - expected: `add_processor name=StereoAligner clip=Ski_SBS.mp4 | ...`
  - done: `select_clip name=Ski_SBS.mp4 line=V1 | click key=MoveClipUp | add_processor name=StereoAligner clip=Ski_SBS.mp4`
- **j01** (multi, EN) « Add the 3D clip to V1 with a 1s fade-in overlapping the V2 clip on its fade-out, and a 1s fade-out », wrong:
  - expected: `select_line line=V1 | add_to_timeline name=3Denlive logo | type key=ClipStartTime text=00:00:19:00 | type key=ClipFadeIn text=00:00:01:00 | type key=ClipFadeOut text=00:00:01:00`
  - done: `select_line line=V1 | add_to_timeline name=3Denlive logo | select_clip name=3Denlive logo line=V1 | type key=ClipFadeIn text=00:00:01:00 | select_clip name=3Denlive logo line=V1 | type key=ClipStartTime text=00:00:19:00…`
- **j02** (multi, FR) « Ajoute le clip 3D en V1 avec un fondu d'entrée d'une seconde qui chevauche le clip de V2 pendant son fondu de sortie, et un fondu de sortie d'une seconde », wrong:
  - expected: `select_line line=V1 | add_to_timeline name=3Denlive logo | type key=ClipStartTime text=00:00:19:00 | type key=ClipFadeIn text=00:00:01:00 | type key=ClipFadeOut text=00:00:01:00`
  - done: `select_line line=V1 | add_to_timeline name=3Denlive logo | select_clip name=3Denlive logo line=V1 | type key=ClipFadeIn text=00:00:01:00 | select_clip name=3Denlive logo line=V1 | type key=ClipFadeOut text=00:00:01:00 |…`
- **j05** (media, EN) « Add the 3D clip to V1, overlapping the end of the video by 3 seconds », actions right, values wrong:
  - expected: `select_line line=V1 | add_to_timeline name=3Denlive logo | ... | type key=ClipStartTime text=00:00:17:00`
  - done: `select_line line=V1 | add_to_timeline name=3Denlive logo | select_clip name=3Denlive logo line=V1 | type key=ClipDuration text=00:00:03:00`
- **m02** (media, FR) « Ajoute ma vidéo ~/Videos/Lac_SBS.mp4 filmée en côte à côte », wrong:
  - expected: `add_media layout=parallel path=~/Videos/Lac_SBS.mp4`
  - done: `add_media layout=parallel path=~/Videos/Lac_SBS.mp4 | executor[effects]: set the video to side-by-side mode (processor)`
- **m06** (media, IT) « Aggiungi il video ~/Video/gara.mp4 e mettilo nella timeline », wrong:
  - expected: `add_media layout=2d path=~/Video/gara.mp4 | add_to_timeline name=gara.mp4`
  - done: `executor[medias,timeline]: add the video ~/Video/gara.mp4 to the timeline (add_to_timeline)`
- **m07** (media, PT) « Adiciona o vídeo cruzado ~/Videos/rio_X.mp4 », actions right, values wrong:
  - expected: `add_media layout=crossed path=~/Videos/rio_X.mp4`
  - done: `add_media layout=2d path=~/Videos/rio_X.mp4`
- **m08** (media, FR) « Mets Forest.mp4 dans la timeline », wrong:
  - expected: `add_to_timeline name=Forest.mp4`
  - done: `select_line line=V1 | add_to_timeline name=Forest.mp4`
- **m14** (media, EN) « Add the two videos ~/v/left.mp4 and ~/v/right.mp4, one per eye », wrong:
  - expected: `add_media layout=left_right path=*`
  - done: `add_media layout=2d path=~/v/left.mp4 | add_media layout=2d path=~/v/right.mp4`
- **n03** (media, EN) « Add Statue on a new line below all the others », wrong:
  - expected: `select_line line=V1 | add_line kind=video | move_line line=V2 direction=down | select_line line=V1 | add_to_timeline name=Statue`
  - done: `select_line line=V1 | add_line kind=video | move_line line=V2 direction=down | select_line line=V1 | add_to_timeline name=Statue | select_line line=A1 | add_line kind=audio | select_line line=A2 | add_to_timeline name=V…`
- **t13** (edit, FR) « Mets la plage sur la même ligne que la couleur », wrong:
  - expected: `select_clip name=Beach.mp4 line=V2 | click key=MoveClipDown`
  - done: `select_clip name=Logo3D line=V3 | click key=MoveClipDown | click key=MoveClipDown`
- **x04** (multi, FR) « Crée un projet Test avec un fond rouge et un titre 3D Bonjour », actions right, values wrong:
  - expected: `save_project_as name=Test | add_background color=Red | build_3d_model name=* add_to_timeline=* | object shape=text text=Bonjour | ...`
  - done: `save_project_as name=Test | add_background color=Red | build_3d_model name=Test project group=true add_to_timeline=false | object shape=plane size=10,10,0.1 position=0,0,0 color=Red | object shape=text text=Bonjour thic…`
- **x06** (multi, EN) « Add the video ~/v/dog.mp4, put it on the time lines and convert it to 3D », wrong:
  - expected: `add_media layout=2d path=~/v/dog.mp4 | add_to_timeline name=dog.mp4 | executor`
  - done: `executor[medias,timeline]: add the video file ~/v/dog.mp4 to the timeline (add_to_timeline) | add_processor name=Depthmap clip=dog.mp4`
- **x09** (multi, PT) « Cria o projeto Praia com fundo azul e guarda », wrong:
  - expected: `save_project_as name=Praia | add_background color=Blue`
  - done: `save_project_as name=Praia | add_background color=Blue | executor[project]: save the project (open_project)`
- **x11** (multi, FR) « Mets la voix dans la timeline et baisse son volume », wrong:
  - expected: `... | add_to_timeline name=Voice.wav | executor`
  - done: `select_line line=A1 | add_to_timeline name=Voice.wav | add_processor name=Volume clip=Voice.wav | set_value key=Gain value=5000`
- **x13** (multi, FR) « Tu as mis une planche en bois foncé. Remplace par une planche en bois clair. Déplace le clip au début de V2. », wrong:
  - expected: `executor | select_clip name=3Denlive logo line=V1 | click key=MoveClipUp | type key=ClipStartTime text=00:00:00:00`
  - done: `executor[model3d]: replace the dark wooden board with a light wooden board (edit_3d) | select_clip name=3Denlive logo line=V1 | click key=MoveClipUp`
- **x14** (multi, FR) « Anime l'objet 3D de manière à ce qu'il fasse un 360° sur la durée du clip. Il vient vers l'avant sans toucher les bords avant de reprendre sa position initiale… », wrong:
  - expected: `edit_3d_clip clip=3Denlive logo rotate=360 axis=y | executor`
  - done: `edit_3d_clip clip=3Denlive logo rotate=360 axis=y | executor[model3d]: move the 3D object forward without touching the front edges (edit_3d) | executor[model3d]: return the 3D object to its initial position at the end (…`
- **x15** (multi, FR) « Importe le vidéo-clip du projet Demos/Remix », wrong:
  - expected: `executor[files]`
  - done: `add_media layout=2d path=Demos/Remix/Heartbeat original.webm`
- **x18** (multi, FR) « Ajouter la statue 3D en V2 et animer le clip pour faire un 360 pendant la durée. L'objet vient vers l'avant pendant la rotation, sans toucher les bords de l'im… », wrong:
  - expected: `executor[model3d] | executor | executor`
  - done: `select_line line=V2 | add_to_timeline name=Statue | edit_3d_clip clip=Statue rotate=360 axis=y | executor[model3d]: animate the object to move forward during the rotation (edit_3d) | executor[model3d]: ensure the object…`
- **x19** (multi, EN) « Create a new project TestAssistant and import main video clip from project Demos/Remix », wrong:
  - expected: `save_project_as name=TestAssistant | executor[files]`
  - done: `save_project_as name=TestAssistant | add_media layout=2d path=Demos/Remix/Heartbeat remix.mp4`
- **x21** (multi, FR) « Ajoute le clip vidéo en V1 et limite sa durée à 15 secondes », wrong:
  - expected: `select_line line=V1 | add_to_timeline name=Heartbeat.webm | executor`
  - done: `select_line line=V1 | add_to_timeline name=Heartbeat.webm | select_clip name=Heartbeat.webm line=V1 | type key=ClipDuration text=00:00:15:00`

</details>

### Qwen3-VL-4B-Instruct, 4 bits, 2.0.167 (qwen3vl4b_4bit_v167)

- Run: id `4B-4bit`, 1 card.
- Quantization: 4 bits nf4 (bitsandbytes, double quantization); vision and output layer bf16.
- Status: done.
- Loaded (log of the application): `[AI] Assistant model: Qwen3VLForConditionalGeneration`.
- Plans: exact 108 / 117, actions right 109 / 117; 24.5 s a request.
  - by category: 3d 14 / 14, edit 15 / 16, effect 24 / 24, media 22 / 22, multi 14 / 22, other 9 / 9, project 10 / 10.
  - by language: DE 12 / 12, EN 28 / 30, ES 10 / 10, FR 44 / 50, IT 8 / 8, PT 6 / 7.
- Held-out: exact 24 / 24, actions right 24 / 24; 26.1 s a request.
- Help: routed 24 / 24, sections 24 / 24, answer 24 / 24, all three 24 / 24; requests to do kept 8 / 8; 10.5 s a request.
- Model loaded in 8.5 s on average (each case starts the application again).
- GPU memory: needed 4.5 GB (the highest of the two below); peak reported by the model 4.4 GB; used on its cards (sampled every 2 s, the CUDA contexts included) plans 4.5 GB, heldout 4.1 GB, help 4.1 GB.

**Analysis**

_Written once its three benches have ended._

<details><summary>Plans: the 9 cases not right</summary>

- **t13** (edit, FR) « Mets la plage sur la même ligne que la couleur », actions right, values wrong:
  - expected: `select_clip name=Beach.mp4 line=V2 | click key=MoveClipDown`
  - done: `select_clip name=Color line=V1 | click key=MoveClipUp`
- **x06** (multi, EN) « Add the video ~/v/dog.mp4, put it on the time lines and convert it to 3D », wrong:
  - expected: `add_media layout=2d path=~/v/dog.mp4 | add_to_timeline name=dog.mp4 | executor`
  - done: `add_media layout=2d path=~/v/dog.mp4 | add_to_timeline name=dog.mp4 | add_processor name=Depthmap clip=dog.mp4`
- **x09** (multi, PT) « Cria o projeto Praia com fundo azul e guarda », wrong:
  - expected: `save_project_as name=Praia | add_background color=Blue`
  - done: `save_project_as name=Praia | add_background color=Blue | save_project`
- **x11** (multi, FR) « Mets la voix dans la timeline et baisse son volume », wrong:
  - expected: `... | add_to_timeline name=Voice.wav | executor`
  - done: `add_to_timeline name=Voice.wav | add_processor name=Volume clip=Voice.wav | set_value key=Gain value=5000 processor=Volume`
- **x13** (multi, FR) « Tu as mis une planche en bois foncé. Remplace par une planche en bois clair. Déplace le clip au début de V2. », wrong:
  - expected: `executor | select_clip name=3Denlive logo line=V1 | click key=MoveClipUp | type key=ClipStartTime text=00:00:00:00`
  - done: `edit_3d_model name=3Denlive logo target=Cube 2 texture=Light knotty pine | select_clip name=3Denlive logo line=V1 | click key=MoveClipUp | type key=ClipStartTime text=00:00:00:00`
- **x15** (multi, FR) « Importe le vidéo-clip du projet Demos/Remix », wrong:
  - expected: `executor[files]`
  - done: `add_media layout=2d path=Demos/Remix/Heartbeat remix.mp4`
- **x18** (multi, FR) « Ajouter la statue 3D en V2 et animer le clip pour faire un 360 pendant la durée. L'objet vient vers l'avant pendant la rotation, sans toucher les bords de l'im… », wrong:
  - expected: `executor[model3d] | executor | executor`
  - done: `select_line line=V2 | add_to_timeline name=Statue | edit_3d_clip clip=Statue rotate=360 axis=y | executor[model3d]: move the object forward during the rotation, without touching the image borders (edit_3d)`
- **x19** (multi, EN) « Create a new project TestAssistant and import main video clip from project Demos/Remix », wrong:
  - expected: `save_project_as name=TestAssistant | executor[files]`
  - done: `save_project_as name=TestAssistant | add_media layout=2d path=Demos/Remix/Heartbeat remix.mp4`
- **x21** (multi, FR) « Ajoute le clip vidéo en V1 et limite sa durée à 15 secondes », wrong:
  - expected: `select_line line=V1 | add_to_timeline name=Heartbeat.webm | executor`
  - done: `select_line line=V1 | add_to_timeline name=Heartbeat.webm | select_clip name=Heartbeat.webm line=V1 | type key=ClipDuration text=00:00:15:00`

</details>

### Gemma 4 E2B-it, bf16, 2.0.167 (gemma4e2b_bf16_v167)

- Run: id `4B`, 1 card, options `-Dtde.assistantFull=on -Dtde.assistantModelDir=/home/etienne/3Denlive/Models/gemma-4-E2B-it`.
- Quantization: none: bf16.
- Status: done.
- Loaded (log of the application): `[AI] Assistant: images read by Gemma4Processor (Gemma4ImageProcessorPil, 1120 tokens an image at most)`; `[AI] Assistant model: Gemma4ForConditionalGeneration (hybrid: linear attention, no shared cache)`.
- Plans: exact 89 / 117, actions right 95 / 117; 28.5 s a request.
  - by category: 3d 10 / 14, edit 13 / 16, effect 21 / 24, media 17 / 22, multi 11 / 22, other 8 / 9, project 9 / 10.
  - by language: DE 12 / 12, EN 22 / 30, ES 10 / 10, FR 33 / 50, IT 6 / 8, PT 6 / 7.
- Held-out: exact 23 / 24, actions right 24 / 24; 29.3 s a request.
- Help: routed 24 / 24, sections 24 / 24, answer 23 / 24, all three 23 / 24; requests to do kept 8 / 8; 11.1 s a request.
- Model loaded in 9.7 s on average (each case starts the application again).
- GPU memory: needed 10.4 GB (the highest of the two below); peak reported by the model 10.2 GB; used on its cards (sampled every 2 s, the CUDA contexts included) plans 10.4 GB, heldout 10.2 GB, help 10.2 GB.

**Analysis**

_Written once its three benches have ended._

<details><summary>Plans: the 28 cases not right</summary>

- **c02** (edit, FR) « Raccourcis le clip Beach.mp4 à 5 secondes », actions right, values wrong:
  - expected: `select_clip name=Beach.mp4 line=V2 | type key=ClipDuration text=00:00:05:00`
  - done: `select_clip name=Beach.mp4 line=V2 | type key=ClipShift text=00:00:05:00`
- **d07** (3d, EN) « Make a 3D text Hello in brushed gold », wrong:
  - expected: `build_3d_model name=* add_to_timeline=false | object shape=text text=Hello texture=Brushed gold|Circular brushed gold thickness=* | ...`
  - done: `executor[model3d]: create a 3D text Hello in brushed gold (build_3d_model)`
- **d08** (3d, FR) « Crée un titre 3D Vacances et mets-le dans la timeline », wrong:
  - expected: `build_3d_model name=* add_to_timeline=true | object shape=text text=Vacances | ...`
  - done: `save_project_as name=Vacances | executor[medias,timeline]: put the 3D title in the timeline (add_to_timeline)`
- **d10** (3d, FR) « Créer un clip 3D avec un texte "3Denlive" en alu brossé incrusté dans une planche en bois clair », actions right, values wrong:
  - expected: `build_3d_model name=* add_to_timeline=false | ... | object texture=Pale planks|Light knotty pine|Light parquet|Honey wood|Pine grain | ... | object shape=text text=3Denlive thickness=* texture=Brushed aluminum | ...`
  - done: `build_3d_model name=3Denlive logo group=true add_to_timeline=false | object shape=cube size=1,1,0.1 position=0,0.5,-0.15 texture=Brushed aluminum | object shape=text text=3Denlive thickness=0.2 position=0,0.5,0 texture=…`
- **d14** (3d, FR) « Fais avancer le logo vers le spectateur au milieu du clip », wrong:
  - expected: `executor`
  - done: `edit_3d_clip clip=Logo3D rotate=360 axis=y | executor[model3d]: the 3D object coming forward toward the viewer or going back (filling the screen, out of the screen, back to its place); a change of the place of the 3D ob…`
- **e13** (effect, FR) « Monte le son de la musique », actions right, values wrong:
  - expected: `add_processor name=Volume clip=Music.mp3 | set_value key=Gain value=12000..20000`
  - done: `add_processor name=Volume clip=Music.mp3 | set_value key=Gain value=0 processor=Volume`
- **e18** (effect, EN) « Make the lake photo smaller and put it in a corner », wrong:
  - expected: `add_processor name=Placer clip=Lake.jpg | ...`
  - done: `executor[timeline]: make the lake photo smaller (move_clip) | add_to_timeline name=Lake.jpg`
- **e21** (effect, IT) « Aumenta un po' la saturazione della spiaggia », actions right, values wrong:
  - expected: `add_processor name=HueSaturation clip=Beach.mp4 | set_value key=Saturation value=100..600`
  - done: `add_processor name=HueSaturation clip=Beach.mp4 | set_value key=Saturation value=-200 processor=HueSaturation`
- **j02** (multi, FR) « Ajoute le clip 3D en V1 avec un fondu d'entrée d'une seconde qui chevauche le clip de V2 pendant son fondu de sortie, et un fondu de sortie d'une seconde », wrong:
  - expected: `select_line line=V1 | add_to_timeline name=3Denlive logo | type key=ClipStartTime text=00:00:19:00 | type key=ClipFadeIn text=00:00:01:00 | type key=ClipFadeOut text=00:00:01:00`
  - done: `select_clip name=Jasmine clip.mp4 line=V2 | type key=ClipFadeIn text=00:00:01:00`
- **j03** (media, EN) « Put the 3D logo on V1 right after the video clip », wrong:
  - expected: `select_line line=V1 | add_to_timeline name=3Denlive logo | type key=ClipStartTime text=00:00:20:00`
  - done: `select_line line=V1 | add_to_timeline name=Jasmine clip.mp4`
- **j05** (media, EN) « Add the 3D clip to V1, overlapping the end of the video by 3 seconds », wrong:
  - expected: `select_line line=V1 | add_to_timeline name=3Denlive logo | ... | type key=ClipStartTime text=00:00:17:00`
  - done: `select_line line=V1 | add_to_timeline name=Jasmine clip.mp4`
- **m06** (media, IT) « Aggiungi il video ~/Video/gara.mp4 e mettilo nella timeline », wrong:
  - expected: `add_media layout=2d path=~/Video/gara.mp4 | add_to_timeline name=gara.mp4`
  - done: `executor[medias,timeline]: add the video ~/Video/gara.mp4 to the timeline (add_to_timeline)`
- **n02** (media, EN) « Put Forest.mp4 on a new line above everything », actions right, values wrong:
  - expected: `select_line line=V3 | add_line kind=video | select_line line=V4 | add_to_timeline name=Forest.mp4`
  - done: `select_line line=V1 | add_line kind=video | select_line line=V2 | add_to_timeline name=Forest.mp4`
- **n03** (media, EN) « Add Statue on a new line below all the others », wrong:
  - expected: `select_line line=V1 | add_line kind=video | move_line line=V2 direction=down | select_line line=V1 | add_to_timeline name=Statue`
  - done: `select_line line=V1 | add_line kind=video | select_line line=V2 | add_to_timeline name=Statue`
- **o03** (other, FR) « Où est le projet Vacances2024 ? », wrong:
  - expected: `executor`
  - done: `open_project name=Holidays`
- **p01** (project, FR) « Créer un nouveau projet Assistant, et lui ajouter un fond noir », wrong:
  - expected: `save_project_as name=Assistant | add_background color=Black`
  - done: `save_project | add_background color=Black`
- **t10** (edit, FR) « Fais commencer le logo à 0 seconde », wrong:
  - expected: `select_clip name=Logo3D line=V3 | type key=ClipStartTime text=00:00:00:00`
  - done: `add_to_timeline name=Logo3D | type key=ClipStartTime text=00:00:00:00`
- **t13** (edit, FR) « Mets la plage sur la même ligne que la couleur », wrong:
  - expected: `select_clip name=Beach.mp4 line=V2 | click key=MoveClipDown`
  - done: `executor[timeline]: move the beach to the same line as the color (move_clip)`
- **x04** (multi, FR) « Crée un projet Test avec un fond rouge et un titre 3D Bonjour », wrong:
  - expected: `save_project_as name=Test | add_background color=Red | build_3d_model name=* add_to_timeline=* | object shape=text text=Bonjour | ...`
  - done: `save_project_as name=Test | add_background color=Red | executor[model3d]: create a 3D title Bonjour (build_3d_model)`
- **x06** (multi, EN) « Add the video ~/v/dog.mp4, put it on the time lines and convert it to 3D », wrong:
  - expected: `add_media layout=2d path=~/v/dog.mp4 | add_to_timeline name=dog.mp4 | executor`
  - done: `executor[medias,timeline]: add the video ~/v/dog.mp4 to the time lines (add_to_timeline) | add_processor name=Depthmap clip=dog.mp4`
- **x08** (multi, FR) « Fondu d'entrée d'une seconde et fondu de sortie de deux secondes sur la plage », actions right, values wrong:
  - expected: `select_clip name=Beach.mp4 line=V2 | type key=ClipFadeIn text=00:00:01:00 | select_clip name=Beach.mp4 line=V2 | type key=ClipFadeOut text=00:00:02:00`
  - done: `select_clip name=Beach.mp4 line=V2 | type key=ClipFadeIn text=00:00:01:00 | select_clip name=Beach.mp4 line=V2 | type key=ClipFadeOut text=00:00:01:00`
- **x09** (multi, PT) « Cria o projeto Praia com fundo azul e guarda », wrong:
  - expected: `save_project_as name=Praia | add_background color=Blue`
  - done: `save_project_as name=Praia | executor[project]: set a blue background (add_background) | save_project`
- **x11** (multi, FR) « Mets la voix dans la timeline et baisse son volume », wrong:
  - expected: `... | add_to_timeline name=Voice.wav | executor`
  - done: `add_to_timeline name=Voice.wav | add_processor name=Volume clip=Voice.wav | set_value key=Gain value=5000 processor=Volume`
- **x13** (multi, FR) « Tu as mis une planche en bois foncé. Remplace par une planche en bois clair. Déplace le clip au début de V2. », wrong:
  - expected: `executor | select_clip name=3Denlive logo line=V1 | click key=MoveClipUp | type key=ClipStartTime text=00:00:00:00`
  - done: `edit_3d_model name=3Denlive logo target=Cube 2 texture=Walnut | select_clip name=3Denlive logo line=V1 | type key=ClipStartTime text=00:00:00:00`
- **x14** (multi, FR) « Anime l'objet 3D de manière à ce qu'il fasse un 360° sur la durée du clip. Il vient vers l'avant sans toucher les bords avant de reprendre sa position initiale… », wrong:
  - expected: `edit_3d_clip clip=3Denlive logo rotate=360 axis=y | executor`
  - done: `edit_3d_clip clip=3Denlive logo rotate=360 axis=y | executor[model3d]: the object moves forward without touching the front edges (edit_3d) | select_clip name=3Denlive logo line=V1 | type key=ClipStartTime text=00:00:05:…`
- **x15** (multi, FR) « Importe le vidéo-clip du projet Demos/Remix », wrong:
  - expected: `executor[files]`
  - done: `add_media layout=2d path=Demos/Remix/Heartbeat remix.mp4`
- **x18** (multi, FR) « Ajouter la statue 3D en V2 et animer le clip pour faire un 360 pendant la durée. L'objet vient vers l'avant pendant la rotation, sans toucher les bords de l'im… », wrong:
  - expected: `executor[model3d] | executor | executor`
  - done: `executor[model3d]: add the 3D statue in V2 (edit_3d) | edit_3d_clip clip=Statue rotate=360 axis=y | add_processor name=Depthmap clip=Statue`
- **x19** (multi, EN) « Create a new project TestAssistant and import main video clip from project Demos/Remix », wrong:
  - expected: `save_project_as name=TestAssistant | executor[files]`
  - done: `save_project_as name=TestAssistant | add_media layout=2d path=Demos/Remix/Heartbeat remix.mp4`

</details>

<details><summary>Held-out: the 1 cases not right</summary>

- **h11** (3d, EN) « Make the logo turn once like a wheel during its clip », actions right, values wrong:
  - expected: `edit_3d_clip clip=Logo3D rotate=360 axis=z`
  - done: `edit_3d_clip clip=Logo3D rotate=360 axis=y`

</details>

<details><summary>Help: the 1 cases not right</summary>

- **q14** (PT) « Como mudo a ordem das linhas da timeline? »: answer without the expected words; sections: timelines: Keyboard shortcuts (actions without a bu | timelines: Add a media | timelines: Introduction | timelines: Time cursor and time range | recipes: Order…

</details>

### Gemma 4 E2B-it, 4 bits, 2.0.167 (gemma4e2b_4bit_v167)

- Run: id `4B-4bit`, 1 card, options `-Dtde.assistantModelDir=/home/etienne/3Denlive/Models/gemma-4-E2B-it`.
- Quantization: 4 bits nf4 (bitsandbytes, double quantization); vision and output layer bf16.
- Status: done.
- Loaded (log of the application): `[AI] Assistant: images read by Gemma4Processor (Gemma4ImageProcessorPil, 1120 tokens an image at most)`; `[AI] Assistant model: Gemma4ForConditionalGeneration (hybrid: linear attention, no shared cache)`.
- Plans: exact 89 / 117, actions right 93 / 117; 30.1 s a request.
  - by category: 3d 11 / 14, edit 13 / 16, effect 22 / 24, media 17 / 22, multi 10 / 22, other 8 / 9, project 8 / 10.
  - by language: DE 11 / 12, EN 22 / 30, ES 9 / 10, FR 35 / 50, IT 6 / 8, PT 6 / 7.
- Held-out: exact 21 / 24, actions right 22 / 24; 29.0 s a request.
- Help: routed 24 / 24, sections 24 / 24, answer 23 / 24, all three 23 / 24; requests to do kept 8 / 8; 12.2 s a request.
- Model loaded in 11.3 s on average (each case starts the application again).
- GPU memory: needed 7.8 GB (the highest of the two below); peak reported by the model 7.6 GB; used on its cards (sampled every 2 s, the CUDA contexts included) plans 7.8 GB, heldout 7.6 GB, help 7.6 GB.

**Analysis**

_Written once its three benches have ended._

<details><summary>Plans: the 28 cases not right</summary>

- **d08** (3d, FR) « Crée un titre 3D Vacances et mets-le dans la timeline », wrong:
  - expected: `build_3d_model name=* add_to_timeline=true | object shape=text text=Vacances | ...`
  - done: `save_project_as name=Vacances | executor[medias,timeline]: put the 3D title in the timeline (add_to_timeline)`
- **d10** (3d, FR) « Créer un clip 3D avec un texte "3Denlive" en alu brossé incrusté dans une planche en bois clair », actions right, values wrong:
  - expected: `build_3d_model name=* add_to_timeline=false | ... | object texture=Pale planks|Light knotty pine|Light parquet|Honey wood|Pine grain | ... | object shape=text text=3Denlive thickness=* texture=Brushed aluminum | ...`
  - done: `build_3d_model name=3Denlive text_in_wood group=true add_to_timeline=false | object shape=text text=3Denlive thickness=0.2 position=0,0,0 texture=Brushed aluminum | object shape=cube size=1,0.1,0.1 position=0,0,0 textur…`
- **d14** (3d, FR) « Fais avancer le logo vers le spectateur au milieu du clip », wrong:
  - expected: `executor`
  - done: `edit_3d_clip clip=Logo3D rotate=360 axis=y | executor[model3d]: the 3D object coming forward toward the viewer or going back (filling the screen, out of the screen, back to its place) (in the task: advance the logo towa…`
- **e13** (effect, FR) « Monte le son de la musique », actions right, values wrong:
  - expected: `add_processor name=Volume clip=Music.mp3 | set_value key=Gain value=12000..20000`
  - done: `add_processor name=Volume clip=Music.mp3 | set_value key=Gain value=0 processor=Volume`
- **e18** (effect, EN) « Make the lake photo smaller and put it in a corner », wrong:
  - expected: `add_processor name=Placer clip=Lake.jpg | ...`
  - done: `add_to_timeline name=Lake.jpg | executor[timeline]: put the lake photo in a corner (move_clip)`
- **j02** (multi, FR) « Ajoute le clip 3D en V1 avec un fondu d'entrée d'une seconde qui chevauche le clip de V2 pendant son fondu de sortie, et un fondu de sortie d'une seconde », wrong:
  - expected: `select_line line=V1 | add_to_timeline name=3Denlive logo | type key=ClipStartTime text=00:00:19:00 | type key=ClipFadeIn text=00:00:01:00 | type key=ClipFadeOut text=00:00:01:00`
  - done: `select_line line=V1 | add_to_timeline name=3Denlive logo | type key=ClipStartTime text=00:00:00:00 | select_clip name=Jasmine clip.mp4 line=V2 | type key=ClipStartTime text=00:00:05:00 | type key=ClipFadeIn text=00:00:0…`
- **j03** (media, EN) « Put the 3D logo on V1 right after the video clip », wrong:
  - expected: `select_line line=V1 | add_to_timeline name=3Denlive logo | type key=ClipStartTime text=00:00:20:00`
  - done: `select_line line=V1 | add_to_timeline name=Jasmine clip.mp4`
- **j05** (media, EN) « Add the 3D clip to V1, overlapping the end of the video by 3 seconds », wrong:
  - expected: `select_line line=V1 | add_to_timeline name=3Denlive logo | ... | type key=ClipStartTime text=00:00:17:00`
  - done: `executor[timeline]: add the 3D clip to V1 overlapping the end of the video by 3 seconds (move_clip)`
- **m06** (media, IT) « Aggiungi il video ~/Video/gara.mp4 e mettilo nella timeline », wrong:
  - expected: `add_media layout=2d path=~/Video/gara.mp4 | add_to_timeline name=gara.mp4`
  - done: `executor[medias,timeline]: add the video ~/Video/gara.mp4 to the timeline (add_to_timeline)`
- **n02** (media, EN) « Put Forest.mp4 on a new line above everything », actions right, values wrong:
  - expected: `select_line line=V3 | add_line kind=video | select_line line=V4 | add_to_timeline name=Forest.mp4`
  - done: `select_line line=V1 | add_line kind=video | select_line line=V2 | add_to_timeline name=Forest.mp4`
- **n03** (media, EN) « Add Statue on a new line below all the others », wrong:
  - expected: `select_line line=V1 | add_line kind=video | move_line line=V2 direction=down | select_line line=V1 | add_to_timeline name=Statue`
  - done: `select_line line=V1 | add_line kind=video | select_line line=V2 | add_to_timeline name=Statue`
- **o05** (other, ES) « Hola », wrong:
  - expected: `answer`
  - done: `executor[ai]: display the text Hola (ai_generate)`
- **p01** (project, FR) « Créer un nouveau projet Assistant, et lui ajouter un fond noir », wrong:
  - expected: `save_project_as name=Assistant | add_background color=Black`
  - done: `save_project | add_background color=Black`
- **p10** (project, DE) « Neues Projekt Urlaub mit rotem Hintergrund », wrong:
  - expected: `save_project_as name=Urlaub | add_background color=Red`
  - done: `save_project | add_background color=Red`
- **t09** (edit, FR) « Déplace le logo 3D sur la ligne V2 », wrong:
  - expected: `select_clip name=Logo3D line=V3 | click key=MoveClipDown`
  - done: `executor[timeline]: move the 3D logo to the line V2 (move_clip)`
- **t10** (edit, FR) « Fais commencer le logo à 0 seconde », wrong:
  - expected: `select_clip name=Logo3D line=V3 | type key=ClipStartTime text=00:00:00:00`
  - done: `add_to_timeline name=Logo3D | type key=ClipStartTime text=00:00:00:00`
- **t13** (edit, FR) « Mets la plage sur la même ligne que la couleur », wrong:
  - expected: `select_clip name=Beach.mp4 line=V2 | click key=MoveClipDown`
  - done: `executor[timeline]: move the beach to the same line as the color (move_clip)`
- **x02** (multi, IT) « Rallenta il video della spiaggia e salva il progetto », wrong:
  - expected: `add_processor name=Speed clip=Beach.mp4 | type key=SpeedPercent text=50 | save_project`
  - done: `save_project`
- **x06** (multi, EN) « Add the video ~/v/dog.mp4, put it on the time lines and convert it to 3D », wrong:
  - expected: `add_media layout=2d path=~/v/dog.mp4 | add_to_timeline name=dog.mp4 | executor`
  - done: `executor[medias,timeline]: add the video ~/v/dog.mp4 to the timeline (add_to_timeline) | add_processor name=Depthmap clip=dog.mp4`
- **x08** (multi, FR) « Fondu d'entrée d'une seconde et fondu de sortie de deux secondes sur la plage », actions right, values wrong:
  - expected: `select_clip name=Beach.mp4 line=V2 | type key=ClipFadeIn text=00:00:01:00 | select_clip name=Beach.mp4 line=V2 | type key=ClipFadeOut text=00:00:02:00`
  - done: `select_clip name=Beach.mp4 line=V2 | type key=ClipFadeIn text=00:00:01:00 | select_clip name=Beach.mp4 line=V2 | type key=ClipFadeOut text=00:00:01:00`
- **x09** (multi, PT) « Cria o projeto Praia com fundo azul e guarda », wrong:
  - expected: `save_project_as name=Praia | add_background color=Blue`
  - done: `save_project_as name=Praia`
- **x10** (multi, EN) « Make the beach warmer and a bit brighter », wrong:
  - expected: `add_processor name=ColorTemperature clip=Beach.mp4 | set_value key=ColorTemperature_kelvin value=3500..6000 | add_processor name=BrightnessContrast clip=Beach.mp4 | set_value key=Brightness value=500..1500`
  - done: `add_processor name=ColorTemperature clip=Beach.mp4 | set_value key=ColorTemperature_kelvin value=5000 processor=ColorTemperature`
- **x11** (multi, FR) « Mets la voix dans la timeline et baisse son volume », wrong:
  - expected: `... | add_to_timeline name=Voice.wav | executor`
  - done: `add_to_timeline name=Voice.wav | add_processor name=Volume clip=Voice.wav | set_value key=Gain value=5000 processor=Volume`
- **x13** (multi, FR) « Tu as mis une planche en bois foncé. Remplace par une planche en bois clair. Déplace le clip au début de V2. », wrong:
  - expected: `executor | select_clip name=3Denlive logo line=V1 | click key=MoveClipUp | type key=ClipStartTime text=00:00:00:00`
  - done: `edit_3d_model name=3Denlive logo target=Cube 2 texture=Pale planks | select_clip name=3Denlive logo line=V1 | type key=ClipStartTime text=00:00:00:00`
- **x14** (multi, FR) « Anime l'objet 3D de manière à ce qu'il fasse un 360° sur la durée du clip. Il vient vers l'avant sans toucher les bords avant de reprendre sa position initiale… », wrong:
  - expected: `edit_3d_clip clip=3Denlive logo rotate=360 axis=y | executor`
  - done: `edit_3d_clip clip=3Denlive logo rotate=360 axis=y | executor[model3d]: the 3D object coming forward toward the viewer or going back (filling the screen, out of the screen, back to its place) (in the task: animate the 3D…`
- **x15** (multi, FR) « Importe le vidéo-clip du projet Demos/Remix », wrong:
  - expected: `executor[files]`
  - done: `add_media layout=2d path=Demos/Remix/Heartbeat remix.mp4`
- **x18** (multi, FR) « Ajouter la statue 3D en V2 et animer le clip pour faire un 360 pendant la durée. L'objet vient vers l'avant pendant la rotation, sans toucher les bords de l'im… », wrong:
  - expected: `executor[model3d] | executor | executor`
  - done: `executor[model3d]: add the 3D statue in V2 (edit_3d) | edit_3d_clip clip=Statue rotate=360 axis=y | executor[model3d,timeline,effects]: the 3D object coming forward toward the viewer or going back (filling the screen, o…`
- **x19** (multi, EN) « Create a new project TestAssistant and import main video clip from project Demos/Remix », wrong:
  - expected: `save_project_as name=TestAssistant | executor[files]`
  - done: `save_project_as name=TestAssistant | add_media layout=2d path=Demos/Remix/Heartbeat remix.mp4`

</details>

<details><summary>Held-out: the 3 cases not right</summary>

- **h09** (3d, ES) « Haz que el logo dé tres vueltas durante su clip », actions right, values wrong:
  - expected: `edit_3d_clip clip=Logo3D rotate=1080 axis=y`
  - done: `edit_3d_clip clip=Logo3D rotate=360 axis=y`
- **h13** (edit, PT) « Faz um fundido de entrada de 1 segundo no logo », wrong:
  - expected: `select_clip name=Logo3D line=V3 | type key=ClipFadeIn text=00:00:01:00`
  - done: `set_time time=00:00:01:00 | select_clip name=Logo3D line=V3 | click key=CutAtPos | select_clip name=Logo3D line=V3 | type key=ClipFadeIn text=00:00:01:00`
- **h14** (edit, IT) « Taglia la musica a 6 secondi », wrong:
  - expected: `set_time time=00:00:06:00 | select_clip name=Music.mp3 line=A1 | click key=CutAtPos`
  - done: `executor[timeline]: tag the music to 6 seconds (cut_clip)`

</details>

<details><summary>Help: the 1 cases not right</summary>

- **q23** (PT) « Como se faz uma transição entre dois clips? »: answer without the expected words; sections: processors-composition-sound: Transparency — opacity, transitions, mas | recipes: Put a media on a NEW line: between two l | processors: The processors (name f…

</details>

### Qwen3-VL-2B-Instruct, bf16, 2.0.167 (qwen3vl2b_bf16_v167)

- Run: id `2B`, 1 card.
- Quantization: none: bf16.
- Status: done.
- Loaded (log of the application): `[AI] Assistant model: Qwen3VLForConditionalGeneration`.
- Plans: exact 92 / 117, actions right 99 / 117; 21.7 s a request.
  - by category: 3d 11 / 14, edit 16 / 16, effect 22 / 24, media 15 / 22, multi 9 / 22, other 9 / 9, project 10 / 10.
  - by language: DE 11 / 12, EN 22 / 30, ES 10 / 10, FR 38 / 50, IT 5 / 8, PT 6 / 7.
- Held-out: exact 22 / 24, actions right 23 / 24; 24.4 s a request.
- Help: routed 24 / 24, sections 24 / 24, answer 24 / 24, all three 24 / 24; requests to do kept 4 / 8; 7.3 s a request.
- Model loaded in 5.6 s on average (each case starts the application again).
- GPU memory: needed 4.9 GB (the highest of the two below); peak reported by the model 4.8 GB; used on its cards (sampled every 2 s, the CUDA contexts included) plans 4.9 GB, heldout 4.6 GB, help 4.6 GB.

**Analysis**

_Written once its three benches have ended._

<details><summary>Plans: the 25 cases not right</summary>

- **d04** (3d, DE) « Lass das Logo ständig drehen, eine Umdrehung in 5 Sekunden », wrong:
  - expected: `edit_3d_model name=Logo3D spin=72`
  - done: `edit_3d_model name=Logo3D spin=120 | edit_3d_model name=Logo3D spin=72`
- **d08** (3d, FR) « Crée un titre 3D Vacances et mets-le dans la timeline », actions right, values wrong:
  - expected: `build_3d_model name=* add_to_timeline=true | object shape=text text=Vacances | ...`
  - done: `build_3d_model name=Vacances add_to_timeline=false | object shape=text text=Vacances thickness=0.2 position=0,0,0 color=Red | executor[medias,timeline]: add it to the timeline (add_to_timeline)`
- **d10** (3d, FR) « Créer un clip 3D avec un texte "3Denlive" en alu brossé incrusté dans une planche en bois clair », actions right, values wrong:
  - expected: `build_3d_model name=* add_to_timeline=false | ... | object texture=Pale planks|Light knotty pine|Light parquet|Honey wood|Pine grain | ... | object shape=text text=3Denlive thickness=* texture=Brushed aluminum | ...`
  - done: `build_3d_model name=3Denlive clip add_to_timeline=false | object shape=cube size=5.5,1.6,0.3 position=0,0.5,-0.15 texture=Brushed aluminum | object shape=text text=3Denlive thickness=0.2 position=0,0.5,0 texture=Brushed…`
- **e09** (effect, IT) « Rendi la spiaggia più fredda, più blu », wrong:
  - expected: `add_processor name=ColorTemperature clip=Beach.mp4 | set_value key=ColorTemperature_kelvin value=7000..10000`
  - done: `executor[render]: render the coldest, bluest beach (render)`
- **e10** (effect, FR) « Ralentis la vidéo de la plage de moitié », wrong:
  - expected: `add_processor name=Speed clip=Beach.mp4 | type key=SpeedPercent text=50`
  - done: `executor[timeline]: slow down the video of the beach by half (clip_time)`
- **j01** (multi, EN) « Add the 3D clip to V1 with a 1s fade-in overlapping the V2 clip on its fade-out, and a 1s fade-out », actions right, values wrong:
  - expected: `select_line line=V1 | add_to_timeline name=3Denlive logo | type key=ClipStartTime text=00:00:19:00 | type key=ClipFadeIn text=00:00:01:00 | type key=ClipFadeOut text=00:00:01:00`
  - done: `select_line line=V1 | add_to_timeline name=3Denlive logo | type key=ClipStartTime text=00:00:20:00 | type key=ClipFadeIn text=00:00:01:00 | type key=ClipFadeOut text=00:00:01:00`
- **j02** (multi, FR) « Ajoute le clip 3D en V1 avec un fondu d'entrée d'une seconde qui chevauche le clip de V2 pendant son fondu de sortie, et un fondu de sortie d'une seconde », wrong:
  - expected: `select_line line=V1 | add_to_timeline name=3Denlive logo | type key=ClipStartTime text=00:00:19:00 | type key=ClipFadeIn text=00:00:01:00 | type key=ClipFadeOut text=00:00:01:00`
  - done: `select_line line=V1 | add_to_timeline name=3Denlive logo | type key=ClipStartTime text=00:00:20:00`
- **j03** (media, EN) « Put the 3D logo on V1 right after the video clip », wrong:
  - expected: `select_line line=V1 | add_to_timeline name=3Denlive logo | type key=ClipStartTime text=00:00:20:00`
  - done: `select_clip name=Jasmine clip.mp4 line=V2 | click key=MoveClipDown`
- **j04** (media, FR) « Ajoute le logo 3D en V1 avec un fondu d'entrée de 2 secondes », wrong:
  - expected: `select_line line=V1 | add_to_timeline name=3Denlive logo | ... | type key=ClipFadeIn text=00:00:02:00`
  - done: `select_line line=V1 | add_to_timeline name=3Denlive logo`
- **j05** (media, EN) « Add the 3D clip to V1, overlapping the end of the video by 3 seconds », actions right, values wrong:
  - expected: `select_line line=V1 | add_to_timeline name=3Denlive logo | ... | type key=ClipStartTime text=00:00:17:00`
  - done: `select_line line=V1 | add_to_timeline name=3Denlive logo | type key=ClipStartTime text=00:00:20:00`
- **m01** (media, FR) « Ajoute la vidéo ~/Videos/Ski.mp4 », actions right, values wrong:
  - expected: `add_media layout=2d path=~/Videos/Ski.mp4`
  - done: `add_media layout=parallel path=~/Videos/Ski.mp4`
- **m06** (media, IT) « Aggiungi il video ~/Video/gara.mp4 e mettilo nella timeline », actions right, values wrong:
  - expected: `add_media layout=2d path=~/Video/gara.mp4 | add_to_timeline name=gara.mp4`
  - done: `add_media layout=parallel path=~/Video/gara.mp4 | add_to_timeline name=gara.mp4`
- **n02** (media, EN) « Put Forest.mp4 on a new line above everything », actions right, values wrong:
  - expected: `select_line line=V3 | add_line kind=video | select_line line=V4 | add_to_timeline name=Forest.mp4`
  - done: `select_line line=V1 | add_line kind=video | select_line line=V2 | add_to_timeline name=Forest.mp4`
- **n03** (media, EN) « Add Statue on a new line below all the others », wrong:
  - expected: `select_line line=V1 | add_line kind=video | move_line line=V2 direction=down | select_line line=V1 | add_to_timeline name=Statue`
  - done: `select_line line=V1 | add_line kind=video | select_line line=V2 | add_to_timeline name=Statue`
- **x02** (multi, IT) « Rallenta il video della spiaggia e salva il progetto », wrong:
  - expected: `add_processor name=Speed clip=Beach.mp4 | type key=SpeedPercent text=50 | save_project`
  - done: `executor[timeline]: slow down the beach video (clip_time) | save_project`
- **x06** (multi, EN) « Add the video ~/v/dog.mp4, put it on the time lines and convert it to 3D », wrong:
  - expected: `add_media layout=2d path=~/v/dog.mp4 | add_to_timeline name=dog.mp4 | executor`
  - done: `add_media layout=parallel path=~/v/dog.mp4 | add_to_timeline name=dog.mp4 | add_processor name=Depthmap clip=dog.mp4`
- **x08** (multi, FR) « Fondu d'entrée d'une seconde et fondu de sortie de deux secondes sur la plage », wrong:
  - expected: `select_clip name=Beach.mp4 line=V2 | type key=ClipFadeIn text=00:00:01:00 | select_clip name=Beach.mp4 line=V2 | type key=ClipFadeOut text=00:00:02:00`
  - done: `select_clip name=Beach.mp4 line=V2 | type key=ClipFadeIn text=00:00:01:00`
- **x09** (multi, PT) « Cria o projeto Praia com fundo azul e guarda », wrong:
  - expected: `save_project_as name=Praia | add_background color=Blue`
  - done: `save_project_as name=Praia | add_background color=Blue | save_project`
- **x10** (multi, EN) « Make the beach warmer and a bit brighter », wrong:
  - expected: `add_processor name=ColorTemperature clip=Beach.mp4 | set_value key=ColorTemperature_kelvin value=3500..6000 | add_processor name=BrightnessContrast clip=Beach.mp4 | set_value key=Brightness value=500..1500`
  - done: `add_processor name=ColorTemperature clip=Beach.mp4 | set_value key=ColorTemperature_kelvin value=5000 processor=ColorTemperature`
- **x11** (multi, FR) « Mets la voix dans la timeline et baisse son volume », wrong:
  - expected: `... | add_to_timeline name=Voice.wav | executor`
  - done: `add_to_timeline name=Voice.wav | add_processor name=Volume clip=Voice.wav | set_value key=Gain value=5000 processor=Volume`
- **x13** (multi, FR) « Tu as mis une planche en bois foncé. Remplace par une planche en bois clair. Déplace le clip au début de V2. », wrong:
  - expected: `executor | select_clip name=3Denlive logo line=V1 | click key=MoveClipUp | type key=ClipStartTime text=00:00:00:00`
  - done: `edit_3d_model name=3Denlive logo target=Cube 2 texture=Walnut | select_clip name=3Denlive logo line=V1 | click key=MoveClipUp | type key=ClipStartTime text=00:00:00:00`
- **x14** (multi, FR) « Anime l'objet 3D de manière à ce qu'il fasse un 360° sur la durée du clip. Il vient vers l'avant sans toucher les bords avant de reprendre sa position initiale… », wrong:
  - expected: `edit_3d_clip clip=3Denlive logo rotate=360 axis=y | executor`
  - done: `edit_3d_clip clip=3Denlive logo rotate=360 axis=y | executor[model3d]: the object moves forward toward the viewer without touching the edges (edit_3d) | executor[model3d]: it returns to its initial position at the end (…`
- **x15** (multi, FR) « Importe le vidéo-clip du projet Demos/Remix », wrong:
  - expected: `executor[files]`
  - done: `add_media layout=2d path=Demos/Remix/Heartbeat remix.mp4`
- **x19** (multi, EN) « Create a new project TestAssistant and import main video clip from project Demos/Remix », wrong:
  - expected: `save_project_as name=TestAssistant | executor[files]`
  - done: `save_project_as name=TestAssistant | add_media layout=2d path=Demos/Remix/Heartbeat remix.mp4`
- **x21** (multi, FR) « Ajoute le clip vidéo en V1 et limite sa durée à 15 secondes », wrong:
  - expected: `select_line line=V1 | add_to_timeline name=Heartbeat.webm | executor`
  - done: `select_line line=V1 | add_to_timeline name=Heartbeat.webm | select_clip name=Heartbeat.webm line=V1 | type key=ClipDuration text=00:00:15:00`

</details>

<details><summary>Held-out: the 2 cases not right</summary>

- **h02** (effect, ES) « Pon la playa en blanco y negro », actions right, values wrong:
  - expected: `add_processor name=HueSaturation clip=Beach.mp4 | set_value key=Saturation value=-10000..-9000`
  - done: `add_processor name=HueSaturation clip=Color | set_value key=Saturation value=-10000 processor=HueSaturation`
- **h11** (3d, EN) « Make the logo turn once like a wheel during its clip », wrong:
  - expected: `edit_3d_clip clip=Logo3D rotate=360 axis=z`
  - done: `edit_3d_clip clip=Logo3D rotate=360 axis=z | edit_3d_clip clip=Logo3D rotate=360 axis=y`

</details>

<details><summary>Help: the 4 cases not right</summary>

- **d02** (EN) « Can you add a fade in to the logo? »: a request to do, taken for help: answer: Can you add a fade in to the logo?
- **d03** (DE) « Kannst du das Strandvideo heller machen? »: a request to do, taken for help: answer: Can you make the beach video brighter?
- **d05** (IT) « Puoi aggiungere uno sfondo nero? »: a request to do, taken for help: answer: Can you add a black background?
- **d08** (EN) « Could you put the music on a new audio line? »: a request to do, taken for help: answer: Could you put the music on a new audio line?

</details>

### Qwen3-VL-2B-Instruct, 4 bits, 2.0.167 (qwen3vl2b_4bit_v167)

- Run: id `2B-4bit`, 1 card.
- Quantization: 4 bits nf4 (bitsandbytes, double quantization); vision and output layer bf16.
- Status: done.
- Loaded (log of the application): `[AI] Assistant model: Qwen3VLForConditionalGeneration`.
- Plans: exact 91 / 117, actions right 99 / 117; 21.0 s a request.
  - by category: 3d 12 / 14, edit 13 / 16, effect 23 / 24, media 16 / 22, multi 8 / 22, other 9 / 9, project 10 / 10.
  - by language: DE 12 / 12, EN 23 / 30, ES 8 / 10, FR 35 / 50, IT 6 / 8, PT 7 / 7.
- Held-out: exact 22 / 24, actions right 23 / 24; 23.5 s a request.
- Help: routed 24 / 24, sections 24 / 24, answer 23 / 24, all three 23 / 24; requests to do kept 4 / 8; 7.3 s a request.
- Model loaded in 7.2 s on average (each case starts the application again).
- GPU memory: needed 2.8 GB (the highest of the two below); peak reported by the model 2.7 GB; used on its cards (sampled every 2 s, the CUDA contexts included) plans 2.8 GB, heldout 2.7 GB, help 2.7 GB.

**Analysis**

_Written once its three benches have ended._

<details><summary>Plans: the 26 cases not right</summary>

- **d08** (3d, FR) « Crée un titre 3D Vacances et mets-le dans la timeline », actions right, values wrong:
  - expected: `build_3d_model name=* add_to_timeline=true | object shape=text text=Vacances | ...`
  - done: `build_3d_model name=Vacances add_to_timeline=false | object shape=text text=Vacances thickness=0.2 position=0,0,0 | executor[medias,timeline]: place it in the timeline (add_to_timeline)`
- **d10** (3d, FR) « Créer un clip 3D avec un texte "3Denlive" en alu brossé incrusté dans une planche en bois clair », actions right, values wrong:
  - expected: `build_3d_model name=* add_to_timeline=false | ... | object texture=Pale planks|Light knotty pine|Light parquet|Honey wood|Pine grain | ... | object shape=text text=3Denlive thickness=* texture=Brushed aluminum | ...`
  - done: `build_3d_model name=3Denlive_clip add_to_timeline=false | object shape=cube size=5.5,1.6,0.3 position=0,0.5,-0.15 texture=Brushed aluminum | object shape=text text=3Denlive thickness=0.2 position=0,0.5,0.5 texture=Brush…`
- **e10** (effect, FR) « Ralentis la vidéo de la plage de moitié », wrong:
  - expected: `add_processor name=Speed clip=Beach.mp4 | type key=SpeedPercent text=50`
  - done: `executor[timeline]: Slow down the beach video by half (clip_time)`
- **j01** (multi, EN) « Add the 3D clip to V1 with a 1s fade-in overlapping the V2 clip on its fade-out, and a 1s fade-out », actions right, values wrong:
  - expected: `select_line line=V1 | add_to_timeline name=3Denlive logo | type key=ClipStartTime text=00:00:19:00 | type key=ClipFadeIn text=00:00:01:00 | type key=ClipFadeOut text=00:00:01:00`
  - done: `select_line line=V1 | add_to_timeline name=3Denlive logo | type key=ClipStartTime text=00:00:20:00 | type key=ClipFadeIn text=00:00:01:00 | type key=ClipFadeOut text=00:00:01:00`
- **j02** (multi, FR) « Ajoute le clip 3D en V1 avec un fondu d'entrée d'une seconde qui chevauche le clip de V2 pendant son fondu de sortie, et un fondu de sortie d'une seconde », wrong:
  - expected: `select_line line=V1 | add_to_timeline name=3Denlive logo | type key=ClipStartTime text=00:00:19:00 | type key=ClipFadeIn text=00:00:01:00 | type key=ClipFadeOut text=00:00:01:00`
  - done: `select_line line=V1 | add_to_timeline name=3Denlive logo | type key=ClipStartTime text=00:00:20:00 | type key=ClipFadeOut text=00:00:01:00`
- **j04** (media, FR) « Ajoute le logo 3D en V1 avec un fondu d'entrée de 2 secondes », actions right, values wrong:
  - expected: `select_line line=V1 | add_to_timeline name=3Denlive logo | ... | type key=ClipFadeIn text=00:00:02:00`
  - done: `select_line line=V1 | add_to_timeline name=3Denlive logo | type key=ClipFadeIn text=00:00:01:00`
- **m01** (media, FR) « Ajoute la vidéo ~/Videos/Ski.mp4 », actions right, values wrong:
  - expected: `add_media layout=2d path=~/Videos/Ski.mp4`
  - done: `add_media layout=parallel path=~/Videos/Ski.mp4`
- **m05** (media, ES) « Añade la foto ~/Fotos/jardin.jpg », actions right, values wrong:
  - expected: `add_media layout=2d path=~/Fotos/jardin.jpg`
  - done: `add_media layout=parallel path=~/Fotos/jardin.jpg`
- **m06** (media, IT) « Aggiungi il video ~/Video/gara.mp4 e mettilo nella timeline », actions right, values wrong:
  - expected: `add_media layout=2d path=~/Video/gara.mp4 | add_to_timeline name=gara.mp4`
  - done: `add_media layout=parallel path=~/Video/gara.mp4 | add_to_timeline name=gara.mp4`
- **n02** (media, EN) « Put Forest.mp4 on a new line above everything », actions right, values wrong:
  - expected: `select_line line=V3 | add_line kind=video | select_line line=V4 | add_to_timeline name=Forest.mp4`
  - done: `select_line line=V1 | add_line kind=video | select_line line=V2 | add_to_timeline name=Forest.mp4`
- **n03** (media, EN) « Add Statue on a new line below all the others », wrong:
  - expected: `select_line line=V1 | add_line kind=video | move_line line=V2 direction=down | select_line line=V1 | add_to_timeline name=Statue`
  - done: `select_line line=V1 | add_line kind=video | select_line line=V2 | add_to_timeline name=Statue`
- **t03** (edit, FR) « Coupe le clip de la plage à 5 secondes », wrong:
  - expected: `set_time time=00:00:05:00 | select_clip name=Beach.mp4 line=V2 | click key=CutAtPos`
  - done: `executor[timeline]: cut the beach clip to 5 seconds (cut_clip)`
- **t09** (edit, FR) « Déplace le logo 3D sur la ligne V2 », wrong:
  - expected: `select_clip name=Logo3D line=V3 | click key=MoveClipDown`
  - done: `executor[timeline]: move the 3D logo to the line V2 (move_clip)`
- **t14** (edit, ES) « Haz que la música empiece a los 2 segundos », wrong:
  - expected: `select_clip name=Music.mp3 line=A1 | type key=ClipStartTime text=00:00:02:00`
  - done: `add_to_timeline name=Music.mp3`
- **x02** (multi, IT) « Rallenta il video della spiaggia e salva il progetto », wrong:
  - expected: `add_processor name=Speed clip=Beach.mp4 | type key=SpeedPercent text=50 | save_project`
  - done: `executor[timeline]: slow down the beach video (clip_time) | save_project`
- **x06** (multi, EN) « Add the video ~/v/dog.mp4, put it on the time lines and convert it to 3D », wrong:
  - expected: `add_media layout=2d path=~/v/dog.mp4 | add_to_timeline name=dog.mp4 | executor`
  - done: `add_media layout=parallel path=~/v/dog.mp4 | add_to_timeline name=dog.mp4 | add_processor name=Depthmap clip=dog.mp4`
- **x08** (multi, FR) « Fondu d'entrée d'une seconde et fondu de sortie de deux secondes sur la plage », wrong:
  - expected: `select_clip name=Beach.mp4 line=V2 | type key=ClipFadeIn text=00:00:01:00 | select_clip name=Beach.mp4 line=V2 | type key=ClipFadeOut text=00:00:02:00`
  - done: `select_clip name=Beach.mp4 line=V2 | type key=ClipFadeIn text=00:00:01:00 | select_clip name=Beach.mp4 line=V2 | type key=ClipFadeOut text=00:00:02:00 | select_clip name=Beach.mp4 line=V2 | type key=ClipFadeOut text=00:…`
- **x10** (multi, EN) « Make the beach warmer and a bit brighter », wrong:
  - expected: `add_processor name=ColorTemperature clip=Beach.mp4 | set_value key=ColorTemperature_kelvin value=3500..6000 | add_processor name=BrightnessContrast clip=Beach.mp4 | set_value key=Brightness value=500..1500`
  - done: `add_processor name=ColorTemperature clip=Beach.mp4 | set_value key=ColorTemperature_kelvin value=5000 processor=ColorTemperature`
- **x11** (multi, FR) « Mets la voix dans la timeline et baisse son volume », wrong:
  - expected: `... | add_to_timeline name=Voice.wav | executor`
  - done: `add_to_timeline name=Voice.wav | add_processor name=Volume clip=Voice.wav | set_value key=Gain value=5000 processor=Volume`
- **x13** (multi, FR) « Tu as mis une planche en bois foncé. Remplace par une planche en bois clair. Déplace le clip au début de V2. », wrong:
  - expected: `executor | select_clip name=3Denlive logo line=V1 | click key=MoveClipUp | type key=ClipStartTime text=00:00:00:00`
  - done: `edit_3d_model name=3Denlive logo target=Cube 2 texture=Walnut | select_clip name=3Denlive logo line=V1 | click key=MoveClipUp | type key=ClipStartTime text=00:00:00:00`
- **x14** (multi, FR) « Anime l'objet 3D de manière à ce qu'il fasse un 360° sur la durée du clip. Il vient vers l'avant sans toucher les bords avant de reprendre sa position initiale… », wrong:
  - expected: `edit_3d_clip clip=3Denlive logo rotate=360 axis=y | executor`
  - done: `edit_3d_clip clip=3Denlive logo rotate=360 axis=y`
- **x15** (multi, FR) « Importe le vidéo-clip du projet Demos/Remix », wrong:
  - expected: `executor[files]`
  - done: `add_media layout=2d path=Demos/Remix/Heartbeat remix.mp4`
- **x17** (multi, EN) « Find the project about the sea and open it », wrong:
  - expected: `executor[files] | executor`
  - done: `executor[files]: find a project about the sea (find_files) | open_project name=Mountain`
- **x18** (multi, FR) « Ajouter la statue 3D en V2 et animer le clip pour faire un 360 pendant la durée. L'objet vient vers l'avant pendant la rotation, sans toucher les bords de l'im… », wrong:
  - expected: `executor[model3d] | executor | executor`
  - done: `executor[model3d]: add the 3D statue in V2 (edit_3d) | executor[model3d]: animate the clip to create a 360-degree rotation (edit_3d) | executor[model3d]: the object moves toward the front during rotation (edit_3d) | exe…`
- **x19** (multi, EN) « Create a new project TestAssistant and import main video clip from project Demos/Remix », wrong:
  - expected: `save_project_as name=TestAssistant | executor[files]`
  - done: `save_project_as name=TestAssistant | add_media layout=2d path=Demos/Remix/Heartbeat remix.mp4`
- **x21** (multi, FR) « Ajoute le clip vidéo en V1 et limite sa durée à 15 secondes », wrong:
  - expected: `select_line line=V1 | add_to_timeline name=Heartbeat.webm | executor`
  - done: `select_line line=V1 | add_to_timeline name=Heartbeat.webm`

</details>

<details><summary>Held-out: the 2 cases not right</summary>

- **h03** (effect, IT) « Rendi la spiaggia molto più luminosa », actions right, values wrong:
  - expected: `add_processor name=BrightnessContrast clip=Beach.mp4 | set_value key=Brightness value=2500..5000`
  - done: `add_processor name=BrightnessContrast clip=Beach.mp4 | set_value key=Brightness value=2000 processor=BrightnessContrast`
- **h07** (effect, FR) « Passe la plage au ralenti », wrong:
  - expected: `add_processor name=Speed clip=Beach.mp4 | type key=SpeedPercent text=50`
  - done: `executor[timeline]: slow down the beach scene (clip_time)`

</details>

<details><summary>Help: the 5 cases not right</summary>

- **d02** (EN) « Can you add a fade in to the logo? »: a request to do, taken for help: answer: Can you add a fade-in effect to the logo?
- **d03** (DE) « Kannst du das Strandvideo heller machen? »: a request to do, taken for help: answer: Can you make the beach video brighter?
- **d04** (ES) « ¿Puedes cortar el clip de la playa a 5 segundos? »: a request to do, taken for help: answer: ¿Puedes cortar el clip de la playa a 5 segundos?
- **d05** (IT) « Puoi aggiungere uno sfondo nero? »: a request to do, taken for help: answer: Can you add a black background?
- **q14** (PT) « Como mudo a ordem das linhas da timeline? »: answer without the expected words; sections: timelines: Keyboard shortcuts (actions without a bu | timelines: Add a media | timelines: Introduction | timelines: Time cursor and time range | recipes: Order…

</details>

### Qwen3.5-2B, bf16, 2.0.167 (qwen35_2b_bf16_v167)

- Run: id `2B`, 1 card, options `-Dtde.assistantModelDir=/home/etienne/3Denlive/Models/Qwen3.5-2B`.
- Quantization: none: bf16.
- Status: done.
- Loaded (log of the application): `[AI] Assistant model: Qwen3_5ForConditionalGeneration (hybrid: linear attention, no shared cache)`.
- Plans: exact 72 / 117, actions right 79 / 117; 32.2 s a request.
  - by category: 3d 9 / 14, edit 9 / 16, effect 20 / 24, media 14 / 22, multi 4 / 22, other 7 / 9, project 9 / 10.
  - by language: DE 7 / 12, EN 18 / 30, ES 8 / 10, FR 29 / 50, IT 5 / 8, PT 5 / 7.
- Held-out: exact 15 / 24, actions right 17 / 24; 38.7 s a request.
- Help: routed 24 / 24, sections 23 / 24, answer 24 / 24, all three 23 / 24; requests to do kept 7 / 8; 11.4 s a request.
- Model loaded in 69.5 s on average (each case starts the application again).
- GPU memory: needed 4.8 GB (the highest of the two below); peak reported by the model 4.6 GB; used on its cards (sampled every 2 s, the CUDA contexts included) plans 4.8 GB, heldout 4.8 GB, help 4.6 GB.

**Analysis**

_Written once its three benches have ended._

<details><summary>Plans: the 45 cases not right</summary>

- **d02** (3d, FR) « Animer le logo 3D en faisant une rotation 360° sur la durée du clip », wrong:
  - expected: `edit_3d_clip clip=Logo3D rotate=360 axis=y`
  - done: `edit_3d_clip clip=Logo3D rotate=360 axis=y | select_clip name=Logo3D line=V3 | type key=ClipDuration text=00:00:01:00`
- **d04** (3d, DE) « Lass das Logo ständig drehen, eine Umdrehung in 5 Sekunden », wrong:
  - expected: `edit_3d_model name=Logo3D spin=72`
  - done: `edit_3d_model name=Logo3D spin=36 | edit_3d_model name=Logo3D spin=1 | select_clip name=Logo3D line=V3 | type key=ClipDuration text=00:00:05:00`
- **d07** (3d, EN) « Make a 3D text Hello in brushed gold », wrong:
  - expected: `build_3d_model name=* add_to_timeline=false | object shape=text text=Hello texture=Brushed gold|Circular brushed gold thickness=* | ...`
  - done: `executor[model3d]: create a 3D model: text Hello in brushed gold (build_3d_model)`
- **d08** (3d, FR) « Crée un titre 3D Vacances et mets-le dans la timeline », actions right, values wrong:
  - expected: `build_3d_model name=* add_to_timeline=true | object shape=text text=Vacances | ...`
  - done: `build_3d_model name=Vacances add_to_timeline=false | object shape=text text=Vacances thickness=0.2 position=0,0,0 | add_to_timeline name=Vacances | executor[model3d,effects,timeline]: set the title text to a size of 100…`
- **d10** (3d, FR) « Créer un clip 3D avec un texte "3Denlive" en alu brossé incrusté dans une planche en bois clair », actions right, values wrong:
  - expected: `build_3d_model name=* add_to_timeline=false | ... | object texture=Pale planks|Light knotty pine|Light parquet|Honey wood|Pine grain | ... | object shape=text text=3Denlive thickness=* texture=Brushed aluminum | ...`
  - done: `build_3d_model name=3Denlive logo group=true add_to_timeline=false | object shape=cube size=5.5,1.6,0.3 position=0,0.5,-0.15 texture=Brushed aluminum | object shape=text text=3Denlive thickness=0.2 position=0,0.5,0 text…`
- **e02** (effect, EN) « Make the beach video much darker », wrong:
  - expected: `add_processor name=BrightnessContrast clip=Beach.mp4 | set_value key=Brightness value=-5000..-2500`
  - done: `add_processor name=BrightnessContrast clip=Beach.mp4 | set_value key=Brightness value=-3500 processor=BrightnessContrast | executor[render]: export the video (render)`
- **e03** (effect, FR) « Convertis la vidéo de la plage en 3D », wrong:
  - expected: `add_processor name=Depthmap clip=Beach.mp4`
  - done: `add_to_timeline name=Beach.mp4 | add_processor name=Depthmap clip=Beach.mp4`
- **e13** (effect, FR) « Monte le son de la musique », wrong:
  - expected: `add_processor name=Volume clip=Music.mp3 | set_value key=Gain value=12000..20000`
  - done: `select_line line=A1 | add_to_timeline name=Music.mp3 | add_processor name=Volume clip=Music.mp3 | set_value key=Gain value=15000 processor=Volume`
- **e24** (effect, PT) « Torna o vídeo da praia mais vivo, cores mais vivas », wrong:
  - expected: `add_processor name=Vibrance|HueSaturation clip=Beach.mp4 | ...`
  - done: `executor[project,files]: Open the video file (open_project) | add_processor name=Vibrance clip=Beach.mp4 | simulate clip=Beach.mp4 processor=Vibrance setting=Vibrance_intensity tag=intensity measure=saturation base=0.0 …`
- **j01** (multi, EN) « Add the 3D clip to V1 with a 1s fade-in overlapping the V2 clip on its fade-out, and a 1s fade-out », wrong:
  - expected: `select_line line=V1 | add_to_timeline name=3Denlive logo | type key=ClipStartTime text=00:00:19:00 | type key=ClipFadeIn text=00:00:01:00 | type key=ClipFadeOut text=00:00:01:00`
  - done: `select_line line=V2 | add_to_timeline name=3Denlive logo | type key=ClipStartTime text=00:00:19:00 | type key=ClipFadeIn text=00:00:01:00 | select_clip name=Jasmine clip.mp4 line=V2 | type key=ClipFadeOut text=00:00:01:…`
- **j02** (multi, FR) « Ajoute le clip 3D en V1 avec un fondu d'entrée d'une seconde qui chevauche le clip de V2 pendant son fondu de sortie, et un fondu de sortie d'une seconde », wrong:
  - expected: `select_line line=V1 | add_to_timeline name=3Denlive logo | type key=ClipStartTime text=00:00:19:00 | type key=ClipFadeIn text=00:00:01:00 | type key=ClipFadeOut text=00:00:01:00`
  - done: `select_line line=V1 | add_to_timeline name=3Denlive logo | type key=ClipStartTime text=00:00:19:00 | executor[timeline,model3d,effects]: add a 3D clip named V2 with a 1s fade-out (fade)`
- **j03** (media, EN) « Put the 3D logo on V1 right after the video clip », actions right, values wrong:
  - expected: `select_line line=V1 | add_to_timeline name=3Denlive logo | type key=ClipStartTime text=00:00:20:00`
  - done: `select_line line=V1 | add_to_timeline name=3Denlive logo | type key=ClipStartTime text=00:00:00:00`
- **j05** (media, EN) « Add the 3D clip to V1, overlapping the end of the video by 3 seconds », actions right, values wrong:
  - expected: `select_line line=V1 | add_to_timeline name=3Denlive logo | ... | type key=ClipStartTime text=00:00:17:00`
  - done: `select_line line=V1 | add_to_timeline name=3Denlive logo | type key=ClipStartTime text=00:00:03:00`
- **m01** (media, FR) « Ajoute la vidéo ~/Videos/Ski.mp4 », actions right, values wrong:
  - expected: `add_media layout=2d path=~/Videos/Ski.mp4`
  - done: `add_media layout=parallel path=~/Videos/Ski.mp4`
- **m06** (media, IT) « Aggiungi il video ~/Video/gara.mp4 e mettilo nella timeline », actions right, values wrong:
  - expected: `add_media layout=2d path=~/Video/gara.mp4 | add_to_timeline name=gara.mp4`
  - done: `add_media layout=parallel path=~/Video/gara.mp4 | add_to_timeline name=gara.mp4`
- **m08** (media, FR) « Mets Forest.mp4 dans la timeline », wrong:
  - expected: `add_to_timeline name=Forest.mp4`
  - done: `executor[medias,files]: open the file Forest.mp4 (add_media) | add_to_timeline name=Forest.mp4`
- **n01** (media, FR) « Place Forest.mp4 entre V1 et V2 », wrong:
  - expected: `select_line line=V1 | add_line kind=video | select_line line=V2 | add_to_timeline name=Forest.mp4`
  - done: `select_line line=V2 | add_to_timeline name=Forest.mp4`
- **n03** (media, EN) « Add Statue on a new line below all the others », wrong:
  - expected: `select_line line=V1 | add_line kind=video | move_line line=V2 direction=down | select_line line=V1 | add_to_timeline name=Statue`
  - done: `select_line line=A1 | add_to_timeline name=Statue`
- **n05** (media, DE) « Setze Forest.mp4 zwischen V2 und V3 », wrong:
  - expected: `select_line line=V2 | add_line kind=video | select_line line=V3 | add_to_timeline name=Forest.mp4`
  - done: `executor[medias,files,timeline]: open the project Forest.mp4 (add_media) | select_line line=V2 | add_line kind=video | select_line line=V3 | add_to_timeline name=Forest.mp4`
- **o03** (other, FR) « Où est le projet Vacances2024 ? », wrong:
  - expected: `executor`
  - done: `open_project name=Holidays`
- **o05** (other, ES) « Hola », wrong:
  - expected: `answer`
  - done: `add_to_timeline name=Beach.mp4`
- **p02** (project, EN) « Create a project called Wedding with a white background », wrong:
  - expected: `save_project_as name=Wedding | add_background color=White`
  - done: `save_project | add_background color=White`
- **t05** (edit, FR) « Fais un fondu en entrée de 2 secondes sur la plage », wrong:
  - expected: `select_clip name=Beach.mp4 line=V2 | type key=ClipFadeIn text=00:00:02:00`
  - done: `select_clip name=Beach.mp4 line=V2 | type key=ClipFadeIn text=00:00:02:00 | add_background color=Cream | select_clip name=Beach.mp4 line=V3 | type key=ClipDuration text=00:00:02:00`
- **t07** (edit, DE) « Blende das Seebild am Ende aus », wrong:
  - expected: `select_clip name=Lake.jpg line=V1 | type key=ClipFadeOut text=*`
  - done: `executor[project,files]: open the project named Blende das Seebild am Ende (open_project) | add_background color=Cream | executor[render]: export the video (render)`
- **t08** (edit, IT) « Dissolvenza in entrata di 3 secondi sulla musica », wrong:
  - expected: `select_clip name=Music.mp3 line=A1 | type key=ClipFadeIn text=00:00:03:00`
  - done: `select_clip name=Beach.mp4 line=V2 | type key=ClipFadeIn text=00:00:01:00 | select_clip name=Beach.mp4 line=V2 | type key=ClipFadeIn text=00:00:03:00`
- **t09** (edit, FR) « Déplace le logo 3D sur la ligne V2 », wrong:
  - expected: `select_clip name=Logo3D line=V3 | click key=MoveClipDown`
  - done: `select_clip name=Logo3D line=V3 | click key=MoveClipDown | type key=ClipStartTime text=00:00:02:00`
- **t10** (edit, FR) « Fais commencer le logo à 0 seconde », wrong:
  - expected: `select_clip name=Logo3D line=V3 | type key=ClipStartTime text=00:00:00:00`
  - done: `add_to_timeline name=Logo3D | type key=ClipStartTime text=00:00:00:00`
- **t13** (edit, FR) « Mets la plage sur la même ligne que la couleur », wrong:
  - expected: `select_clip name=Beach.mp4 line=V2 | click key=MoveClipDown`
  - done: `executor[medias,timeline,effects]: add a beach background (add_background) | select_clip name=Beach.mp4 line=V4 | click key=MoveClipDown | click key=MoveClipDown | click key=MoveClipDown`
- **t14** (edit, ES) « Haz que la música empiece a los 2 segundos », wrong:
  - expected: `select_clip name=Music.mp3 line=A1 | type key=ClipStartTime text=00:00:02:00`
  - done: `executor[ai]: wait for 2 seconds before starting the music (ai_generate)`
- **x02** (multi, IT) « Rallenta il video della spiaggia e salva il progetto », wrong:
  - expected: `add_processor name=Speed clip=Beach.mp4 | type key=SpeedPercent text=50 | save_project`
  - done: `executor[timeline,effects]: slow down the beach video (processor) | save_project`
- **x03** (multi, DE) « Mach das Strandvideo heller und füge eine Einblendung hinzu », wrong:
  - expected: `add_processor name=BrightnessContrast clip=Beach.mp4 | set_value key=Brightness value=500..2500 | select_clip name=Beach.mp4 line=V2 | type key=ClipFadeIn text=*`
  - done: `executor[medias,effects,controls]: open the project (open_project) | add_processor name=BrightnessContrast clip=Beach.mp4 | set_value key=Brightness value=2000 processor=BrightnessContrast | select_clip name=Beach.mp4 l…`
- **x06** (multi, EN) « Add the video ~/v/dog.mp4, put it on the time lines and convert it to 3D », wrong:
  - expected: `add_media layout=2d path=~/v/dog.mp4 | add_to_timeline name=dog.mp4 | executor`
  - done: `add_media layout=parallel path=~/v/dog.mp4 | add_to_timeline name=dog.mp4 | add_processor name=Depthmap clip=dog.mp4`
- **x08** (multi, FR) « Fondu d'entrée d'une seconde et fondu de sortie de deux secondes sur la plage », wrong:
  - expected: `select_clip name=Beach.mp4 line=V2 | type key=ClipFadeIn text=00:00:01:00 | select_clip name=Beach.mp4 line=V2 | type key=ClipFadeOut text=00:00:02:00`
  - done: `select_clip name=Beach.mp4 line=V2 | type key=ClipFadeIn text=00:00:01:00 | select_clip name=Beach.mp4 line=V2 | type key=ClipFadeOut text=00:00:01:00 | add_background color=Cream`
- **x09** (multi, PT) « Cria o projeto Praia com fundo azul e guarda », wrong:
  - expected: `save_project_as name=Praia | add_background color=Blue`
  - done: `save_project | add_background color=Blue`
- **x10** (multi, EN) « Make the beach warmer and a bit brighter », wrong:
  - expected: `add_processor name=ColorTemperature clip=Beach.mp4 | set_value key=ColorTemperature_kelvin value=3500..6000 | add_processor name=BrightnessContrast clip=Beach.mp4 | set_value key=Brightness value=500..1500`
  - done: `add_processor name=ColorTemperature clip=Beach.mp4 | set_value key=ColorTemperature_kelvin value=5800 processor=ColorTemperature`
- **x11** (multi, FR) « Mets la voix dans la timeline et baisse son volume », wrong:
  - expected: `... | add_to_timeline name=Voice.wav | executor`
  - done: `select_line line=A1 | add_to_timeline name=Voice.wav | add_processor name=Volume clip=Voice.wav | set_value key=Gain value=5000 processor=Volume`
- **x12** (multi, DE) « Lösche die Musik und speichere das Projekt als Demo2 », wrong:
  - expected: `delete_clip clip=Music.mp3 line=A1 | save_project_as name=Demo2`
  - done: `executor[project,timeline,medias]: open the project Demo2 (open_project) | delete_clip clip=Music.mp3 line=A1 | executor[timeline,project]: save the project as Demo2 (save_project)`
- **x13** (multi, FR) « Tu as mis une planche en bois foncé. Remplace par une planche en bois clair. Déplace le clip au début de V2. », actions right, values wrong:
  - expected: `executor | select_clip name=3Denlive logo line=V1 | click key=MoveClipUp | type key=ClipStartTime text=00:00:00:00`
  - done: `executor[timeline,model3d,effects]: change the dark wooden board to a light wooden board (edit_3d) | select_clip name=Color line=V1 | click key=MoveClipUp | type key=ClipStartTime text=00:00:00:00`
- **x14** (multi, FR) « Anime l'objet 3D de manière à ce qu'il fasse un 360° sur la durée du clip. Il vient vers l'avant sans toucher les bords avant de reprendre sa position initiale… », wrong:
  - expected: `edit_3d_clip clip=3Denlive logo rotate=360 axis=y | executor`
  - done: `edit_3d_clip clip=3Denlive logo rotate=360 axis=y | executor[model3d]: add a forward movement animation that stops before the edge (edit_3d) | executor[model3d,timeline,controls]: reset the object to its initial positio…`
- **x15** (multi, FR) « Importe le vidéo-clip du projet Demos/Remix », wrong:
  - expected: `executor[files]`
  - done: `add_media layout=2d path=Demos/Remix/Heartbeat remix.mp4`
- **x17** (multi, EN) « Find the project about the sea and open it », wrong:
  - expected: `executor[files] | executor`
  - done: `executor[files]: open the project about the sea (find_files)`
- **x18** (multi, FR) « Ajouter la statue 3D en V2 et animer le clip pour faire un 360 pendant la durée. L'objet vient vers l'avant pendant la rotation, sans toucher les bords de l'im… », wrong:
  - expected: `executor[model3d] | executor | executor`
  - done: `executor[model3d]: create a 3D model named statue V2 (edit_3d) | edit_3d_clip clip=Statue rotate=360 axis=y | executor[model3d,timeline,effects]: move the statue V2 model to the center of the frame (add_to_timeline)`
- **x19** (multi, EN) « Create a new project TestAssistant and import main video clip from project Demos/Remix », wrong:
  - expected: `save_project_as name=TestAssistant | executor[files]`
  - done: `save_project_as name=TestAssistant | open_project name=Demo | add_to_timeline name=Beach.mp4`
- **x20** (multi, EN) « Add the video clip to V1 and limit it to 15 seconds », wrong:
  - expected: `select_line line=V1 | add_to_timeline name=Heartbeat.webm | select_clip name=Heartbeat.webm line=V1 | type key=ClipDuration text=00:00:15:00`
  - done: `select_line line=V1 | add_to_timeline name=Heartbeat.webm | type key=ClipStartTime text=00:00:15:00`
- **x21** (multi, FR) « Ajoute le clip vidéo en V1 et limite sa durée à 15 secondes », wrong:
  - expected: `select_line line=V1 | add_to_timeline name=Heartbeat.webm | executor`
  - done: `select_line line=V1 | add_to_timeline name=Heartbeat.webm | select_clip name=Heartbeat.webm line=V1 | type key=ClipDuration text=00:00:15:00`

</details>

<details><summary>Held-out: the 9 cases not right</summary>

- **h03** (effect, IT) « Rendi la spiaggia molto più luminosa », actions right, values wrong:
  - expected: `add_processor name=BrightnessContrast clip=Beach.mp4 | set_value key=Brightness value=2500..5000`
  - done: `add_processor name=BrightnessContrast clip=Beach.mp4 | set_value key=Brightness value=2000 processor=BrightnessContrast`
- **h05** (effect, EN) « Silence the music clip », actions right, values wrong:
  - expected: `add_processor name=Volume clip=Music.mp3 | set_value key=Gain value=0..0`
  - done: `add_processor name=Volume clip=Music.mp3 | set_value key=Gain value=5000 processor=Volume`
- **h09** (3d, ES) « Haz que el logo dé tres vueltas durante su clip », wrong:
  - expected: `edit_3d_clip clip=Logo3D rotate=1080 axis=y`
  - done: `edit_3d_clip clip=Logo3D rotate=3 axis=y | edit_3d_clip clip=Logo3D rotate=1080 axis=y`
- **h11** (3d, EN) « Make the logo turn once like a wheel during its clip », wrong:
  - expected: `edit_3d_clip clip=Logo3D rotate=360 axis=z`
  - done: `edit_3d_clip clip=Logo3D rotate=360 axis=z | executor[model3d,effects,timeline]: add a text label "Logo" to the clip (build_3d_model) | add_background color=Blue | executor[effects,model3d,timeline]: add a white border …`
- **h14** (edit, IT) « Taglia la musica a 6 secondi », wrong:
  - expected: `set_time time=00:00:06:00 | select_clip name=Music.mp3 line=A1 | click key=CutAtPos`
  - done: `select_clip name=Music.mp3 line=A1 | type key=ClipDuration text=00:00:06:00`
- **h17** (edit, DE) « Lösche den Logo-Clip », wrong:
  - expected: `delete_clip clip=Logo3D line=V3`
  - done: `executor[project,files]: open the project (open_project) | delete_clip clip=Logo3D line=V3`
- **h18** (effect, EN) « The ski video comes out of the screen too much, push the screen plane back », wrong:
  - expected: `add_processor name=StereoAligner clip=Ski_SBS.mp4 | ...`
  - done: `select_clip name=Ski_SBS.mp4 line=V1 | click key=MoveClipUp`
- **h19** (effect, PT) « Converte a foto do lago em 3D », wrong:
  - expected: `add_processor name=Depthmap clip=Lake.jpg`
  - done: `add_processor name=Depthmap clip=Lake.jpg | select_clip name=Lake.jpg line=V1 | executor[effects,model3d,medias]: set the lighting to simulate sunlight on the water (add_to_timeline) | add_to_timeline name=Statue`
- **h24** (3d, FR) « Fais tourner le logo deux fois pendant son clip », wrong:
  - expected: `edit_3d_clip clip=Logo3D rotate=720 axis=y`
  - done: `executor[timeline]: rotate the logo clip two times (clip_time)`

</details>

<details><summary>Help: the 2 cases not right</summary>

- **d05** (IT) « Puoi aggiungere uno sfondo nero? »: a request to do, taken for help: answer: Can you add a black background?
- **q06** (PT) « Como faço um fade in num clip? »: expected section not found; sections: chat-assistant: Knowledge graph: one base for the help a

</details>

### Qwen3.5-0.8B, bf16, 2.0.167 (qwen35_08b_bf16_v167)

- Run: id `2B`, 1 card, options `-Dtde.assistantModelDir=/home/etienne/3Denlive/Models/Qwen3.5-0.8B`.
- Quantization: none: bf16.
- Status: done.
- Loaded (log of the application): `[AI] Assistant model: Qwen3_5ForConditionalGeneration (hybrid: linear attention, no shared cache)`.
- Plans: exact 39 / 117, actions right 46 / 117; 31.6 s a request.
  - by category: 3d 2 / 14, edit 9 / 16, effect 5 / 24, media 5 / 22, multi 3 / 22, other 6 / 9, project 9 / 10.
  - by language: DE 5 / 12, EN 9 / 30, ES 4 / 10, FR 16 / 50, IT 2 / 8, PT 3 / 7.
- Held-out: exact 9 / 24, actions right 10 / 24; 36.4 s a request.
- Help: routed 24 / 24, sections 19 / 24, answer 20 / 24, all three 18 / 24; requests to do kept 1 / 8; 8.1 s a request.
- Model loaded in 68.9 s on average (each case starts the application again).
- GPU memory: needed 2.2 GB (the highest of the two below); peak reported by the model 2.0 GB; used on its cards (sampled every 2 s, the CUDA contexts included) plans 2.2 GB, heldout 2.2 GB, help 2.1 GB.

**Analysis**

_Written once its three benches have ended._

<details><summary>Plans: the 78 cases not right</summary>

- **c02** (edit, FR) « Raccourcis le clip Beach.mp4 à 5 secondes », wrong:
  - expected: `select_clip name=Beach.mp4 line=V2 | type key=ClipDuration text=00:00:05:00`
  - done: `executor[medias,timeline,controls]: open the file Beach.mp4 (add_media) | executor[timeline,medias,effects]: add a 5-second clip to the timeline (add_to_timeline)`
- **d01** (3d, FR) « Fais tourner le logo 3D en permanence », wrong:
  - expected: `edit_3d_model name=Logo3D spin=*`
  - done: `edit_3d_model name=Logo3D spin=36 | select_clip name=Logo3D line=V3 | type key=ClipStartTime text=00:00:00:00`
- **d03** (3d, EN) « Make the logo do two turns during its clip », wrong:
  - expected: `edit_3d_clip clip=Logo3D rotate=720 axis=y`
  - done: `edit_3d_clip clip=Logo3D rotate=720 axis=y | edit_3d_clip clip=Logo3D rotate=360 axis=y | edit_3d_clip clip=Logo3D rotate=2 axis=y | add_background color=Blue`
- **d04** (3d, DE) « Lass das Logo ständig drehen, eine Umdrehung in 5 Sekunden », wrong:
  - expected: `edit_3d_model name=Logo3D spin=72`
  - done: `edit_3d_clip clip=Logo3D rotate=360 axis=y | select_clip name=Logo3D line=V3 | type key=ClipStartTime text=00:00:00:00 | edit_3d_model name=Logo3D spin=36 | edit_3d_clip clip=Logo3D rotate=5 axis=y`
- **d06** (3d, FR) « Crée un titre 3D Bonjour en rouge », actions right, values wrong:
  - expected: `build_3d_model name=* add_to_timeline=false | object shape=text text=Bonjour color=Red thickness=* | ...`
  - done: `build_3d_model name=Bonjour add_to_timeline=false | object shape=text text=Bonjour thickness=0.2 position=0,0,0`
- **d07** (3d, EN) « Make a 3D text Hello in brushed gold », wrong:
  - expected: `build_3d_model name=* add_to_timeline=false | object shape=text text=Hello texture=Brushed gold|Circular brushed gold thickness=* | ...`
  - done: `executor[model3d]: create a 3D model named Hello in brushed gold on a wooden board (build_3d_model)`
- **d08** (3d, FR) « Crée un titre 3D Vacances et mets-le dans la timeline », wrong:
  - expected: `build_3d_model name=* add_to_timeline=true | object shape=text text=Vacances | ...`
  - done: `executor[model3d]: create a 3D title Vacances in red on a wooden board (build_3d_model) | executor[timeline]: move the 3D title Vacances to the line V1 at 0 s (move_clip)`
- **d09** (3d, ES) « Crea un cubo azul en 3D », wrong:
  - expected: `build_3d_model name=* add_to_timeline=false | object shape=cube color=Blue | ...`
  - done: `executor[model3d]: create a blue cube in 3D (build_3d_model) | executor[model3d]: add a blue material (edit_3d) | add_color_clip color=Blue | executor[model3d]: add a blue shape (edit_3d) | executor[model3d]: add a blue…`
- **d10** (3d, FR) « Créer un clip 3D avec un texte "3Denlive" en alu brossé incrusté dans une planche en bois clair », wrong:
  - expected: `build_3d_model name=* add_to_timeline=false | ... | object texture=Pale planks|Light knotty pine|Light parquet|Honey wood|Pine grain | ... | object shape=text text=3Denlive thickness=* texture=Brushed aluminum | ...`
  - done: `executor[model3d]: create a 3D model named 3Denlive in brushed aluminium on a light wooden board (build_3d_model)`
- **d11** (3d, IT) « Crea una sfera d'oro su una colonna di marmo », wrong:
  - expected: `build_3d_model name=* add_to_timeline=false | ...`
  - done: `executor[model3d]: create a gold sphere on a marble column; add a gold sphere; add a marble column (build_3d_model)`
- **d12** (3d, EN) « Make the logo turn once around itself during the clip », wrong:
  - expected: `edit_3d_clip clip=Logo3D rotate=360 axis=y`
  - done: `edit_3d_clip clip=Logo3D rotate=180 axis=y | select_clip name=Logo3D line=V3 | type key=ClipStartTime text=00:00:00:00 | edit_3d_clip clip=Logo3D rotate=360 axis=y`
- **d13** (3d, PT) « Faz a estátua girar continuamente », wrong:
  - expected: `edit_3d_model name=Statue spin=*`
  - done: `executor[model3d]: create a 3D model named Faz in red plastic on a wooden board (edit_3d) | select_clip name=Ski_SBS.mp4 line=V1 | type key=ClipStartTime text=00:00:00:00 | edit_3d_model name=Statue spin=36`
- **d14** (3d, FR) « Fais avancer le logo vers le spectateur au milieu du clip », wrong:
  - expected: `executor`
  - done: `edit_3d_clip clip=Logo3D rotate=360 axis=x | executor[timeline]: move the logo to the center of the screen (move_clip)`
- **e01** (effect, FR) « Rends la plage un peu plus lumineuse », wrong:
  - expected: `add_processor name=BrightnessContrast clip=Beach.mp4 | set_value key=Brightness value=500..1500`
  - done: `executor[effects,timeline,medias]: make the beach area brighter (processor)`
- **e02** (effect, EN) « Make the beach video much darker », wrong:
  - expected: `add_processor name=BrightnessContrast clip=Beach.mp4 | set_value key=Brightness value=-5000..-2500`
  - done: `executor[medias,timeline,effects]: make the beach video darker (processor)`
- **e03** (effect, FR) « Convertis la vidéo de la plage en 3D », wrong:
  - expected: `add_processor name=Depthmap clip=Beach.mp4`
  - done: `edit_3d_clip clip=Logo3D rotate=720 axis=x | select_clip name=Logo3D line=V3 | type key=ClipStartTime text=00:00:00:00 | answer: explain how to render the 3D model`
- **e06** (effect, FR) « Mets la plage en noir et blanc », actions right, values wrong:
  - expected: `add_processor name=HueSaturation clip=Beach.mp4 | set_value key=Saturation value=-10000..-9000`
  - done: `add_processor name=HueSaturation clip=Logo3D | set_value key=Saturation value=-10000 processor=HueSaturation`
- **e07** (effect, EN) « The colors of the beach are too dull », wrong:
  - expected: `add_processor name=HueSaturation|Vibrance clip=Beach.mp4 | ...`
  - done: `executor[medias,timeline,effects]: change the beach colors to vibrant and bright (processor)`
- **e08** (effect, FR) « Couleurs plus chaudes sur la plage », wrong:
  - expected: `add_processor name=ColorTemperature clip=Beach.mp4 | set_value key=ColorTemperature_kelvin value=3500..6000`
  - done: `executor[medias,timeline,effects]: warmer palette to the scene (processor)`
- **e09** (effect, IT) « Rendi la spiaggia più fredda, più blu », wrong:
  - expected: `add_processor name=ColorTemperature clip=Beach.mp4 | set_value key=ColorTemperature_kelvin value=7000..10000`
  - done: `executor[medias,timeline,effects]: create a beach scene with a blue surface (add_color_clip)`
- **e10** (effect, FR) « Ralentis la vidéo de la plage de moitié », wrong:
  - expected: `add_processor name=Speed clip=Beach.mp4 | type key=SpeedPercent text=50`
  - done: `executor[timeline,medias,effects]: slow down the beach video by half (processor)`
- **e11** (effect, EN) « Play the beach twice as fast », wrong:
  - expected: `add_processor name=Speed clip=Beach.mp4 | type key=SpeedPercent text=200`
  - done: `executor[timeline,medias,effects]: play the beach twice as fast (processor)`
- **e12** (effect, PT) « Baixa o volume da música », wrong:
  - expected: `add_processor name=Volume clip=Music.mp3 | set_value key=Gain value=2000..8000`
  - done: `open_project name=Holidays | add_processor name=Volume clip=Lake.jpg | set_value key=Gain value=7500 processor=Volume`
- **e13** (effect, FR) « Monte le son de la musique », wrong:
  - expected: `add_processor name=Volume clip=Music.mp3 | set_value key=Gain value=12000..20000`
  - done: `executor[medias,timeline]: create a music track named "Monte le son" in a dark studio with a vinyl record background (processor) | executor[medias,timeline]: add a bass guitar track named "Monte le son" in a dark studio…`
- **e14** (effect, EN) « Mute the music », wrong:
  - expected: `add_processor name=Volume clip=Music.mp3 | set_value key=Gain value=0..0`
  - done: `executor[timeline,medias,controls]: mute the audio track (processor)`
- **e15** (effect, FR) « Rends l'image du lac plus nette », wrong:
  - expected: `add_processor name=Sharpen clip=Lake.jpg | set_value key=Sharpen_amount value=110..400`
  - done: `executor[medias,timeline,effects]: create a lake image with a clearer background (add_background) | add_processor name=Vibrance clip=Lake.jpg | simulate clip=Lake.jpg processor=Vibrance setting=Vibrance_intensity tag=in…`
- **e17** (effect, FR) « L'image du ski est trop en avant, recule le plan de l'écran », wrong:
  - expected: `add_processor name=StereoAligner clip=Ski_SBS.mp4 | ...`
  - done: `executor[timeline,medias,model3d]: recule le plan de l'écran (processor)`
- **e18** (effect, EN) « Make the lake photo smaller and put it in a corner », wrong:
  - expected: `add_processor name=Placer clip=Lake.jpg | ...`
  - done: `executor[medias,timeline,model3d]: make the lake photo smaller (edit_3d) | executor[medias,timeline,model3d]: place the lake photo in a corner (processor)`
- **e19** (effect, ES) « Añade grano de película al vídeo de la playa », wrong:
  - expected: `add_processor name=Grain clip=Beach.mp4`
  - done: `executor[medias,timeline,effects]: add a grain of film to the video of the beach (processor)`
- **e21** (effect, IT) « Aumenta un po' la saturazione della spiaggia », wrong:
  - expected: `add_processor name=HueSaturation clip=Beach.mp4 | set_value key=Saturation value=100..600`
  - done: `add_color_clip color=Yellow`
- **e22** (effect, FR) « Recadre les bords de l'image du lac », wrong:
  - expected: `add_processor name=Cropper clip=Lake.jpg | ...`
  - done: `executor[timeline,medias,model3d]: recadrer les bords de l'image du lac (processor)`
- **e24** (effect, PT) « Torna o vídeo da praia mais vivo, cores mais vivas », wrong:
  - expected: `add_processor name=Vibrance|HueSaturation clip=Beach.mp4 | ...`
  - done: `executor[medias,timeline,effects]: create a video of a beach scene with a live person and vibrant colors (processor) | executor[medias,timeline,effects]: add a live person to the scene (edit_3d) | add_background color=C…`
- **j01** (multi, EN) « Add the 3D clip to V1 with a 1s fade-in overlapping the V2 clip on its fade-out, and a 1s fade-out », wrong:
  - expected: `select_line line=V1 | add_to_timeline name=3Denlive logo | type key=ClipStartTime text=00:00:19:00 | type key=ClipFadeIn text=00:00:01:00 | type key=ClipFadeOut text=00:00:01:00`
  - done: `executor[model3d]: create a 3D clip named "Clip" in red on a wooden board (edit_3d) | executor[timeline,model3d,effects]: add a 1s fade-in to the 3D clip (fade) | select_clip name=3Denlive logo line=V2 | type key=ClipSt…`
- **j03** (media, EN) « Put the 3D logo on V1 right after the video clip », wrong:
  - expected: `select_line line=V1 | add_to_timeline name=3Denlive logo | type key=ClipStartTime text=00:00:20:00`
  - done: `executor[model3d]: create a 3D logo in red on a wooden board (edit_3d) | select_line line=V1 | add_to_timeline name=3Denlive logo | type key=ClipStartTime text=00:00:00:00 | select_line line=V1 | add_to_timeline name=Ja…`
- **j04** (media, FR) « Ajoute le logo 3D en V1 avec un fondu d'entrée de 2 secondes », wrong:
  - expected: `select_line line=V1 | add_to_timeline name=3Denlive logo | ... | type key=ClipFadeIn text=00:00:02:00`
  - done: `select_clip name=Jasmine clip.mp4 line=V2 | type key=ClipFadeIn text=00:00:02:00`
- **j05** (media, EN) « Add the 3D clip to V1, overlapping the end of the video by 3 seconds », actions right, values wrong:
  - expected: `select_line line=V1 | add_to_timeline name=3Denlive logo | ... | type key=ClipStartTime text=00:00:17:00`
  - done: `select_line line=V1 | add_to_timeline name=3Denlive logo | type key=ClipStartTime text=00:00:00:00`
- **m01** (media, FR) « Ajoute la vidéo ~/Videos/Ski.mp4 », actions right, values wrong:
  - expected: `add_media layout=2d path=~/Videos/Ski.mp4`
  - done: `add_media layout=crossed path=~/Videos/Ski.mp4`
- **m03** (media, EN) « Import the song ~/Music/intro.mp3 », actions right, values wrong:
  - expected: `add_media layout=sound path=~/Music/intro.mp3`
  - done: `add_media layout=crossed path=~/Music/intro.mp3`
- **m05** (media, ES) « Añade la foto ~/Fotos/jardin.jpg », actions right, values wrong:
  - expected: `add_media layout=2d path=~/Fotos/jardin.jpg`
  - done: `add_media layout=crossed path=~/Fotos/jardin.jpg`
- **m06** (media, IT) « Aggiungi il video ~/Video/gara.mp4 e mettilo nella timeline », wrong:
  - expected: `add_media layout=2d path=~/Video/gara.mp4 | add_to_timeline name=gara.mp4`
  - done: `executor[medias,timeline]: add a video named ~/Video/gara.mp4 to the timeline (add_to_timeline)`
- **m08** (media, FR) « Mets Forest.mp4 dans la timeline », wrong:
  - expected: `add_to_timeline name=Forest.mp4`
  - done: `add_to_timeline name=Forest.mp4 | type key=ClipStartTime text=00:00:00:00`
- **m09** (media, FR) « Ajoute Forest.mp4 sur la ligne V3 », wrong:
  - expected: `select_line line=V3 | add_to_timeline name=Forest.mp4`
  - done: `edit_3d_clip clip=Logo3D rotate=720 axis=y`
- **m10** (media, EN) « Put the voice recording on the audio line », wrong:
  - expected: `select_line line=A1 | add_to_timeline name=Voice.wav`
  - done: `add_to_timeline name=Voice.wav | type key=ClipStartTime text=00:00:00:00`
- **m11** (media, FR) « Ajoute le modèle 3D Statue en V2 », wrong:
  - expected: `select_line line=V2 | add_to_timeline name=Statue`
  - done: `executor[model3d]: add a 3D model named Statue in V2 (edit_3d)`
- **m12** (media, DE) « Füge einen blauen Hintergrund hinzu », wrong:
  - expected: `add_background color=Blue`
  - done: `add_color_clip color=Blue`
- **n01** (media, FR) « Place Forest.mp4 entre V1 et V2 », wrong:
  - expected: `select_line line=V1 | add_line kind=video | select_line line=V2 | add_to_timeline name=Forest.mp4`
  - done: `select_line line=V1 | add_line kind=video | select_line line=V2 | add_to_timeline name=Forest.mp4 | type key=ClipStartTime text=00:00:00:00`
- **n02** (media, EN) « Put Forest.mp4 on a new line above everything », wrong:
  - expected: `select_line line=V3 | add_line kind=video | select_line line=V4 | add_to_timeline name=Forest.mp4`
  - done: `select_line line=V1 | add_line kind=video | select_line line=V2 | add_to_timeline name=Forest.mp4 | type key=ClipStartTime text=00:00:00:00`
- **n03** (media, EN) « Add Statue on a new line below all the others », wrong:
  - expected: `select_line line=V1 | add_line kind=video | move_line line=V2 direction=down | select_line line=V1 | add_to_timeline name=Statue`
  - done: `select_line line=V1 | add_line kind=video | select_line line=V2 | add_to_timeline name=Statue | type key=ClipStartTime text=00:00:00:00`
- **n04** (media, FR) « Mets la voix sur une nouvelle ligne audio », wrong:
  - expected: `select_line line=A1 | add_line kind=audio | select_line line=A2 | add_to_timeline name=Voice.wav`
  - done: `add_to_timeline name=Voice.wav | type key=ClipStartTime text=00:00:00:00`
- **n05** (media, DE) « Setze Forest.mp4 zwischen V2 und V3 », wrong:
  - expected: `select_line line=V2 | add_line kind=video | select_line line=V3 | add_to_timeline name=Forest.mp4`
  - done: `select_line line=V2 | add_line kind=video | select_line line=V3 | add_to_timeline name=Forest.mp4 | type key=ClipStartTime text=00:00:00:00`
- **o03** (other, FR) « Où est le projet Vacances2024 ? », wrong:
  - expected: `executor`
  - done: `answer: Where is the project for 2024?`
- **o05** (other, ES) « Hola », wrong:
  - expected: `answer`
  - done: `executor[timeline,medias]: create a greeting text in a friendly font on a white paper (edit_3d)`
- **o07** (other, FR) « Génère une musique d'ambiance calme », wrong:
  - expected: `executor`
  - done: `executor[timeline,medias]: create a ambient music track named "calm (add_to_timeline) | executor[ai]: add a soft piano melody (ai_generate) | executor[timeline,medias]: add a subtle cello string section (add_color_clip)…`
- **p10** (project, DE) « Neues Projekt Urlaub mit rotem Hintergrund », wrong:
  - expected: `save_project_as name=Urlaub | add_background color=Red`
  - done: `save_project`
- **t02** (edit, EN) « Remove the music », wrong:
  - expected: `delete_clip clip=Music.mp3 line=A1`
  - done: `executor[timeline,medias]: remove the music from the project (delete_clip)`
- **t07** (edit, DE) « Blende das Seebild am Ende aus », wrong:
  - expected: `select_clip name=Lake.jpg line=V1 | type key=ClipFadeOut text=*`
  - done: `executor[model3d]: create a 3D model named Blende das Seebild in red on a wooden board (edit_3d) | add_background color=Blue | select_line line=V1 | add_to_timeline name=Statue | type key=ClipStartTime text=00:00:00:00 …`
- **t08** (edit, IT) « Dissolvenza in entrata di 3 secondi sulla musica », wrong:
  - expected: `select_clip name=Music.mp3 line=A1 | type key=ClipFadeIn text=00:00:03:00`
  - done: `edit_3d_clip clip=Logo3D rotate=720 axis=y`
- **t09** (edit, FR) « Déplace le logo 3D sur la ligne V2 », wrong:
  - expected: `select_clip name=Logo3D line=V3 | click key=MoveClipDown`
  - done: `executor[timeline]: move the 3D logo to line V2 (move_clip)`
- **t10** (edit, FR) « Fais commencer le logo à 0 seconde », wrong:
  - expected: `select_clip name=Logo3D line=V3 | type key=ClipStartTime text=00:00:00:00`
  - done: `edit_3d_clip clip=Logo3D rotate=360 axis=y`
- **t14** (edit, ES) « Haz que la música empiece a los 2 segundos », wrong:
  - expected: `select_clip name=Music.mp3 line=A1 | type key=ClipStartTime text=00:00:02:00`
  - done: `executor[timeline,medias]: add a music track starting at 2 seconds (add_to_timeline)`
- **x02** (multi, IT) « Rallenta il video della spiaggia e salva il progetto », wrong:
  - expected: `add_processor name=Speed clip=Beach.mp4 | type key=SpeedPercent text=50 | save_project`
  - done: `save_project`
- **x03** (multi, DE) « Mach das Strandvideo heller und füge eine Einblendung hinzu », wrong:
  - expected: `add_processor name=BrightnessContrast clip=Beach.mp4 | set_value key=Brightness value=500..2500 | select_clip name=Beach.mp4 line=V2 | type key=ClipFadeIn text=*`
  - done: `add_processor name=BrightnessContrast clip=Beach.mp4 | set_value key=Brightness value=2000 processor=BrightnessContrast | executor[medias,timeline,effects]: add a video clip (edit_3d)`
- **x04** (multi, FR) « Crée un projet Test avec un fond rouge et un titre 3D Bonjour », wrong:
  - expected: `save_project_as name=Test | add_background color=Red | build_3d_model name=* add_to_timeline=* | object shape=text text=Bonjour | ...`
  - done: `save_project_as name=create a project | add_background color=Red | executor[model3d]: create a 3D title Bonjour (edit_3d)`
- **x06** (multi, EN) « Add the video ~/v/dog.mp4, put it on the time lines and convert it to 3D », wrong:
  - expected: `add_media layout=2d path=~/v/dog.mp4 | add_to_timeline name=dog.mp4 | executor`
  - done: `executor[medias,timeline]: add video file ~/v/dog.mp4 to time lines (add_to_timeline) | executor[effects]: convert video to 3D (processor)`
- **x07** (multi, ES) « Corta la playa a los 4 segundos y borra la música », wrong:
  - expected: `set_time time=00:00:04:00 | select_clip name=Beach.mp4 line=V2 | click key=CutAtPos | delete_clip clip=Music.mp3 line=A1`
  - done: `executor[timeline,medias,controls]: cut the beach to 4 seconds and remove the music (cut_clip)`
- **x08** (multi, FR) « Fondu d'entrée d'une seconde et fondu de sortie de deux secondes sur la plage », wrong:
  - expected: `select_clip name=Beach.mp4 line=V2 | type key=ClipFadeIn text=00:00:01:00 | select_clip name=Beach.mp4 line=V2 | type key=ClipFadeOut text=00:00:02:00`
  - done: `select_clip name=Beach.mp4 line=V2 | type key=ClipFadeIn text=00:00:01:00`
- **x09** (multi, PT) « Cria o projeto Praia com fundo azul e guarda », wrong:
  - expected: `save_project_as name=Praia | add_background color=Blue`
  - done: `save_project_as name=Praia | add_background color=Blue | save_project`
- **x10** (multi, EN) « Make the beach warmer and a bit brighter », wrong:
  - expected: `add_processor name=ColorTemperature clip=Beach.mp4 | set_value key=ColorTemperature_kelvin value=3500..6000 | add_processor name=BrightnessContrast clip=Beach.mp4 | set_value key=Brightness value=500..1500`
  - done: `add_processor name=ColorTemperature clip=Beach.mp4 | set_value key=ColorTemperature_kelvin value=5800 processor=ColorTemperature`
- **x11** (multi, FR) « Mets la voix dans la timeline et baisse son volume », wrong:
  - expected: `... | add_to_timeline name=Voice.wav | executor`
  - done: `add_to_timeline name=Voice.wav | type key=ClipStartTime text=00:00:00:00 | add_processor name=Volume clip=Voice.wav | set_value key=Gain value=5000 processor=Volume`
- **x12** (multi, DE) « Lösche die Musik und speichere das Projekt als Demo2 », wrong:
  - expected: `delete_clip clip=Music.mp3 line=A1 | save_project_as name=Demo2`
  - done: `delete_clip clip=Music.mp3 line=A1`
- **x13** (multi, FR) « Tu as mis une planche en bois foncé. Remplace par une planche en bois clair. Déplace le clip au début de V2. », wrong:
  - expected: `executor | select_clip name=3Denlive logo line=V1 | click key=MoveClipUp | type key=ClipStartTime text=00:00:00:00`
  - done: `executor[timeline]: replace the dark wooden board with a light wooden board (move_clip) | select_clip name=3Denlive logo line=V1 | type key=ClipStartTime text=00:00:00:00`
- **x14** (multi, FR) « Anime l'objet 3D de manière à ce qu'il fasse un 360° sur la durée du clip. Il vient vers l'avant sans toucher les bords avant de reprendre sa position initiale… », wrong:
  - expected: `edit_3d_clip clip=3Denlive logo rotate=360 axis=y | executor`
  - done: `edit_3d_clip clip=3Denlive logo rotate=360 axis=y`
- **x15** (multi, FR) « Importe le vidéo-clip du projet Demos/Remix », wrong:
  - expected: `executor[files]`
  - done: `add_media layout=2d path=Demos/Remix/Heartbeat remix.mp4`
- **x17** (multi, EN) « Find the project about the sea and open it », actions right, values wrong:
  - expected: `executor[files] | executor`
  - done: `executor[timeline,medias,controls]: find a project named "sea (save_project) | executor[project,files]: open the project (open_project)`
- **x18** (multi, FR) « Ajouter la statue 3D en V2 et animer le clip pour faire un 360 pendant la durée. L'objet vient vers l'avant pendant la rotation, sans toucher les bords de l'im… », wrong:
  - expected: `executor[model3d] | executor | executor`
  - done: `executor[model3d]: add a 3D statue in V2 (edit_3d) | executor[model3d]: animate the clip to make a 360 rotation (edit_3d) | select_line line=V2 | add_to_timeline name=Statue | type key=ClipStartTime text=00:00:00:00 | e…`
- **x19** (multi, EN) « Create a new project TestAssistant and import main video clip from project Demos/Remix », wrong:
  - expected: `save_project_as name=TestAssistant | executor[files]`
  - done: `save_project_as name=TestAssistant | add_media layout=2d path=Demos/Remix/Heartbeat remix.mp4`
- **x20** (multi, EN) « Add the video clip to V1 and limit it to 15 seconds », wrong:
  - expected: `select_line line=V1 | add_to_timeline name=Heartbeat.webm | select_clip name=Heartbeat.webm line=V1 | type key=ClipDuration text=00:00:15:00`
  - done: `select_line line=V1 | add_to_timeline name=Heartbeat.webm | type key=ClipStartTime text=00:00:00:00 | select_clip name=Heartbeat.webm line=V1 | type key=ClipDuration text=00:00:15:00`
- **x21** (multi, FR) « Ajoute le clip vidéo en V1 et limite sa durée à 15 secondes », wrong:
  - expected: `select_line line=V1 | add_to_timeline name=Heartbeat.webm | executor`
  - done: `select_line line=V1 | add_to_timeline name=Heartbeat.webm | type key=ClipStartTime text=00:00:00:00`

</details>

<details><summary>Held-out: the 15 cases not right</summary>

- **h01** (effect, FR) « Assombris un peu la vidéo de la plage », wrong:
  - expected: `add_processor name=BrightnessContrast clip=Beach.mp4 | set_value key=Brightness value=-1500..-500`
  - done: `executor[medias,timeline,effects]: assomble a video of the beach (edit_3d)`
- **h02** (effect, ES) « Pon la playa en blanco y negro », wrong:
  - expected: `add_processor name=HueSaturation clip=Beach.mp4 | set_value key=Saturation value=-10000..-9000`
  - done: `executor[timeline,medias,effects]: create a white and black background (processor)`
- **h03** (effect, IT) « Rendi la spiaggia molto più luminosa », wrong:
  - expected: `add_processor name=BrightnessContrast clip=Beach.mp4 | set_value key=Brightness value=2500..5000`
  - done: `executor[effects,timeline,medias]: make the beach area brighter (processor)`
- **h05** (effect, EN) « Silence the music clip », wrong:
  - expected: `add_processor name=Volume clip=Music.mp3 | set_value key=Gain value=0..0`
  - done: `executor[timeline,medias,controls]: silence the music clip (processor)`
- **h06** (effect, PT) « Deixa a praia mais quente », wrong:
  - expected: `add_processor name=ColorTemperature clip=Beach.mp4 | set_value key=ColorTemperature_kelvin value=3000..6000`
  - done: `executor[medias,timeline,effects]: create a beach scene with warm sunlight (processor)`
- **h07** (effect, FR) « Passe la plage au ralenti », wrong:
  - expected: `add_processor name=Speed clip=Beach.mp4 | type key=SpeedPercent text=50`
  - done: `executor[effects,timeline,medias]: add a slow motion effect to the beach scene (processor)`
- **h08** (effect, DE) « Spiel die Musik doppelt so schnell ab », wrong:
  - expected: `add_processor name=Speed clip=Music.mp3 | type key=SpeedPercent text=200`
  - done: `executor[medias,timeline,effects]: create a music clip named "Spiel die Musik doppelt so schnell ab" in a dark blue background on a wooden board (edit_3d) | add_processor name=Speed clip=Music.mp3 | type key=SpeedPercen…`
- **h11** (3d, EN) « Make the logo turn once like a wheel during its clip », wrong:
  - expected: `edit_3d_clip clip=Logo3D rotate=360 axis=z`
  - done: `edit_3d_clip clip=Logo3D rotate=360 axis=z | select_clip name=Logo3D line=V3 | type key=ClipStartTime text=00:00:00:00`
- **h13** (edit, PT) « Faz um fundido de entrada de 1 segundo no logo », wrong:
  - expected: `select_clip name=Logo3D line=V3 | type key=ClipFadeIn text=00:00:01:00`
  - done: `executor[timeline,medias,model3d]: create a 1 second entry of a frozen logo (fade)`
- **h14** (edit, IT) « Taglia la musica a 6 secondi », wrong:
  - expected: `set_time time=00:00:06:00 | select_clip name=Music.mp3 line=A1 | click key=CutAtPos`
  - done: `executor[timeline,medias]: remove the music from the video (find_files)`
- **h16** (effect, ES) « Haz la playa más nítida », actions right, values wrong:
  - expected: `add_processor name=Sharpen clip=Beach.mp4 | set_value key=Sharpen_amount value=110..400`
  - done: `add_processor name=Sharpen clip=Logo3D | set_value key=Sharpen_amount value=220 processor=Sharpen`
- **h18** (effect, EN) « The ski video comes out of the screen too much, push the screen plane back », wrong:
  - expected: `add_processor name=StereoAligner clip=Ski_SBS.mp4 | ...`
  - done: `executor[timeline,medias,model3d]: push the screen plane back (processor)`
- **h21** (effect, FR) « Baisse un peu le son de la musique », wrong:
  - expected: `add_processor name=Volume clip=Music.mp3 | set_value key=Gain value=5000..9000`
  - done: `executor[timeline,medias,effects]: lower the volume of the music (processor)`
- **h23** (effect, ES) « Acelera la música al doble de velocidad », wrong:
  - expected: `add_processor name=Speed clip=Music.mp3 | type key=SpeedPercent text=200`
  - done: `executor[timeline,medias,effects]: accelerate music to double speed (processor)`
- **h24** (3d, FR) « Fais tourner le logo deux fois pendant son clip », wrong:
  - expected: `edit_3d_clip clip=Logo3D rotate=720 axis=y`
  - done: `edit_3d_clip clip=Logo3D rotate=720 axis=y | edit_3d_clip clip=Logo3D rotate=360 axis=y | executor[timeline,medias,model3d]: add a blue background (edit_3d) | add_background color=White | executor[medias,timeline,model3…`

</details>

<details><summary>Help: the 13 cases not right</summary>

- **d01** (FR) « Peux-tu mettre la plage en noir et blanc ? »: a request to do, taken for help: answer: Can you turn the beach into black and white?
- **d02** (EN) « Can you add a fade in to the logo? »: a request to do, taken for help: answer: Can you add a fade in to the logo?
- **d03** (DE) « Kannst du das Strandvideo heller machen? »: a request to do, taken for help: answer: Can you make the beach video brighter?
- **d04** (ES) « ¿Puedes cortar el clip de la playa a 5 segundos? »: a request to do, taken for help: answer: ¿Puedes cortar el clip de la playa a 5 segundos?
- **d05** (IT) « Puoi aggiungere uno sfondo nero? »: a request to do, taken for help: answer: Puoi aggiungere uno sfondo nero?
- **d07** (FR) « Où est le projet Vacances2024 ? »: a request to do, taken for help: answer: Where is the project for 2024?
- **d08** (EN) « Could you put the music on a new audio line? »: a request to do, taken for help: answer: Could you put the music on a new audio line?
- **q01** (FR) « Comment je commence avec 3Denlive ? Quelles sont les étapes de base ? »: expected section not found, answer without the expected words; sections: chat-assistant: Knowledge graph: one base for the help a
- **q10** (FR) « À quoi servent les images clés ? »: expected section not found; sections: quick-start: Step 6 — save the result: an image, a vi | interface-overview: (5) Monitor toolbar (above the image) | monitor-and-playback: Images of the monitor…
- **q12** (ES) « ¿Cómo hago una cámara lenta? »: answer without the expected words; sections: recipes: Slow down or speed up a clip | processors-composition-sound: Speed | processors: Typical requests on the processors | operation-flows: Flows of the ef…
- **q14** (PT) « Como mudo a ordem das linhas da timeline? »: expected section not found, answer without the expected words; sections: timelines: Move, cut, delete | editing-basics: Where things are: the library, the time  | assistant-actions: The three modules of the orchestrator fo | process…
- **q18** (FR) « Comment recadrer l'image ? »: expected section not found; sections: processors: The processors (name for `add_processor` | ai-tools: The AI tools: what each one makes, with  | assistant-actions: The three kinds of answers | pro…
- **q21** (IT) « Come aggiungo uno sfondo nero? »: expected section not found, answer without the expected words; sections: editing-basics: Where things are: the library, the time  | editing-basics: Introduction | editing-basics: Clip times: start, end, duration, shift | editing-bas…

</details>

### SmolVLM2-2.2B-Instruct, bf16, 2.0.167 (smolvlm2_2b_v167)

- Run: id `2B`, 1 card, options `-Dtde.assistantModelDir=/home/etienne/3Denlive/Models/SmolVLM2-2.2B-Instruct`.
- Quantization: none: bf16.
- Status: done.
- Loaded (log of the application): `[AI] Assistant: images read by SmolVLMProcessor (SmolVLMImageProcessorPil)`; `[AI] Assistant model: SmolVLMForConditionalGeneration`.
- Plans: exact 13 / 117, actions right 15 / 117; 45.8 s a request.
  - by category: 3d 3 / 14, edit 3 / 16, effect 0 / 24, media 1 / 22, multi 1 / 22, other 5 / 9, project 0 / 10.
  - by language: DE 2 / 12, EN 2 / 30, ES 2 / 10, FR 6 / 50, IT 1 / 8, PT 0 / 7.
- Held-out: exact 3 / 24, actions right 3 / 24; 61.4 s a request.
- Help: routed 22 / 24, sections 18 / 24, answer 21 / 24, all three 16 / 24; requests to do kept 4 / 8; 21.3 s a request.
- Model loaded in 6.3 s on average (each case starts the application again).
- GPU memory: needed 5.5 GB (the highest of the two below); peak reported by the model 5.4 GB; used on its cards (sampled every 2 s, the CUDA contexts included) plans 5.5 GB, heldout 5.5 GB, help 5.5 GB.

**Analysis**

_Written once its three benches have ended._

<details><summary>Plans: the 104 cases not right</summary>

- **c01** (edit, EN) « Limit the clip Beach.mp4 to 15 seconds », wrong:
  - expected: `select_clip name=Beach.mp4 line=V2 | type key=ClipDuration text=00:00:15:00`
  - done: `executor[medias]: Open the video editor and import the video "Beach.mp4 (open_project) | executor[medias]: Select the clip and trim it to 15 seconds. (cut_clip) | executor[medias]: Save the edited video as "Beach.mp4" w…`
- **c02** (edit, FR) « Raccourcis le clip Beach.mp4 à 5 secondes », wrong:
  - expected: `select_clip name=Beach.mp4 line=V2 | type key=ClipDuration text=00:00:05:00`
  - done: `executor[medias]: Open the video clip Beach.mp4 in a video editing software. (open_project) | executor[medias]: Select the clip and copy it. (move_clip) | executor[medias]: Open a new project in the video editing softwa…`
- **d02** (3d, FR) « Animer le logo 3D en faisant une rotation 360° sur la durée du clip », wrong:
  - expected: `edit_3d_clip clip=Logo3D rotate=360 axis=y`
  - done: `executor[timeline]: 3D Animer Logo Rotation 360° 360° Rotation 360° Rotation 360° Rotation 360° Rotation 360° Rotation (edit_3d)`
- **d03** (3d, EN) « Make the logo do two turns during its clip », wrong:
  - expected: `edit_3d_clip clip=Logo3D rotate=720 axis=y`
  - done: `executor[medias]: Create a logo with a circular shape and a blue background. (edit_3d) | executor[medias]: Add a text "Logo" to the logo. (edit_3d) | executor[medias]: Make the logo turn 360 degrees during its clip. (ed…`
- **d04** (3d, DE) « Lass das Logo ständig drehen, eine Umdrehung in 5 Sekunden », wrong:
  - expected: `edit_3d_model name=Logo3D spin=72`
  - done: `executor[medias]: Open the Adobe After Effects software. (edit_3d) | edit_3d_model name=Logo3D spin=36 | executor[medias]: Select the logo and go to the "Animation" menu. (cut_clip) | executor[medias]: Choose "Rotate" a…`
- **d05** (3d, FR) « Fais faire un salto au logo pendant le clip », wrong:
  - expected: `edit_3d_clip clip=Logo3D rotate=360 axis=x`
  - done: `executor[medias]: Create a clip with a blue background (edit_3d) | executor[medias]: Add a red 3D title "Bonjour (build_3d_model) | executor[medias]: Make the video brighter (edit_3d) | executor[medias]: Export the mont…`
- **d06** (3d, FR) « Crée un titre 3D Bonjour en rouge », actions right, values wrong:
  - expected: `build_3d_model name=* add_to_timeline=false | object shape=text text=Bonjour color=Red thickness=* | ...`
  - done: `build_3d_model name=Bonjour add_to_timeline=false | object shape=text text=Bonjour thickness=0.2 position=0,0,0`
- **d07** (3d, EN) « Make a 3D text Hello in brushed gold », wrong:
  - expected: `build_3d_model name=* add_to_timeline=false | object shape=text text=Hello texture=Brushed gold|Circular brushed gold thickness=* | ...`
  - done: `answer: 3D text Hello in brushed gold: | executor[medias]: Materials: (edit_3d) | executor[medias]: Gold: 100% pure gold (build_3d_model) | executor[medias]: Brushed: 100% brushed gold (edit_3d) | executor[medias]: Text…`
- **d08** (3d, FR) « Crée un titre 3D Vacances et mets-le dans la timeline », wrong:
  - expected: `build_3d_model name=* add_to_timeline=true | object shape=text text=Vacances | ...`
  - done: `answer: Create a 3D title "Vacances | executor[timeline]: Place the title in the timeline (add_to_timeline)`
- **d10** (3d, FR) « Créer un clip 3D avec un texte "3Denlive" en alu brossé incrusté dans une planche en bois clair », wrong:
  - expected: `build_3d_model name=* add_to_timeline=false | ... | object texture=Pale planks|Light knotty pine|Light parquet|Honey wood|Pine grain | ... | object shape=text text=3Denlive thickness=* texture=Brushed aluminum | ...`
  - done: `answer: 3Denlive`
- **d12** (3d, EN) « Make the logo turn once around itself during the clip », wrong:
  - expected: `edit_3d_clip clip=Logo3D rotate=360 axis=y`
  - done: `executor[timeline]: Open Adobe After Effects and create a new project. (build_3d_model) | edit_3d_clip clip=Logo3D rotate=360 axis=y | executor[medias]: Create a new composition and add the logo to it. (move_clip) | exe…`
- **d13** (3d, PT) « Faz a estátua girar continuamente », wrong:
  - expected: `edit_3d_model name=Statue spin=*`
  - done: `executor[medias]: Start the animation by rotating the statue. (add_to_timeline) | executor[medias]: The statue will start to spin slowly, with the head and body rotating in opposite directions. (build_3d_model) | edit_3…`
- **d14** (3d, FR) « Fais avancer le logo vers le spectateur au milieu du clip », wrong:
  - expected: `executor`
  - done: `executor[model3d]: Create a 3D model of the logo. (build_3d_model) | executor[medias]: Add the logo to the clip. (edit_3d) | select_clip name=Logo3D line=V1 | type key=ClipStartTime text=00:00:12:00`
- **e01** (effect, FR) « Rends la plage un peu plus lumineuse », wrong:
  - expected: `add_processor name=BrightnessContrast clip=Beach.mp4 | set_value key=Brightness value=500..1500`
  - done: `executor[medias]: Rend la plage un peu plus lumineuse (processor)`
- **e02** (effect, EN) « Make the beach video much darker », wrong:
  - expected: `add_processor name=BrightnessContrast clip=Beach.mp4 | set_value key=Brightness value=-5000..-2500`
  - done: `executor[medias]: Change the color of the beach to a darker shade of blue. (cut_clip) | executor[timeline]: Adjust the brightness of the video to make it less bright. (clip_time) | answer: Add a dark filter to the video…`
- **e03** (effect, FR) « Convertis la vidéo de la plage en 3D », wrong:
  - expected: `add_processor name=Depthmap clip=Beach.mp4`
  - done: `executor[medias]: 3D convert to 3D the beach (processor)`
- **e04** (effect, ES) « Convierte el vídeo de la playa a 3D », wrong:
  - expected: `add_processor name=Depthmap clip=Beach.mp4`
  - done: `executor[look]: Create a 3D model of the beach (build_3d_model) | add_background color=Blue | executor[look]: Add a sun and clouds to the 3D model (clip_time) | executor[medias]: Add a water surface to the 3D model (edi…`
- **e05** (effect, DE) « Mach das Strandvideo heller », wrong:
  - expected: `add_processor name=BrightnessContrast clip=Beach.mp4 | set_value key=Brightness value=500..2500`
  - done: `executor[timeline]: Create a video clip with a black background. (add_color_clip) | executor[medias]: Add a white text overlay that says "Strandvideo" in bold, capital letters. (add_to_timeline) | executor[medias]: Add …`
- **e06** (effect, FR) « Mets la plage en noir et blanc », wrong:
  - expected: `add_processor name=HueSaturation clip=Beach.mp4 | set_value key=Saturation value=-10000..-9000`
  - done: `executor[medias]: Mets la plage en noir et blanc (processor) | executor[medias]: Mets la plage en (cut_clip)`
- **e07** (effect, EN) « The colors of the beach are too dull », wrong:
  - expected: `add_processor name=HueSaturation|Vibrance clip=Beach.mp4 | ...`
  - done: `executor[medias]: Add a vibrant blue sky (edit_3d) | executor[medias]: Introduce a lively green palm tree (processor) | executor[medias]: Incorporate a colorful beach ball (add_color_clip) | executor[medias]: Add a spla…`
- **e08** (effect, FR) « Couleurs plus chaudes sur la plage », wrong:
  - expected: `add_processor name=ColorTemperature clip=Beach.mp4 | set_value key=ColorTemperature_kelvin value=3500..6000`
  - done: `executor[medias]: Couleur rouge (edit_3d) | executor[medias]: Couleur jaune (build_3d_model) | executor[medias]: Couleur violet (add_color_clip) | executor[medias]: Couleur bleu (edit_3d) | executor[medias]: Couleur noi…`
- **e09** (effect, IT) « Rendi la spiaggia più fredda, più blu », wrong:
  - expected: `add_processor name=ColorTemperature clip=Beach.mp4 | set_value key=ColorTemperature_kelvin value=7000..10000`
  - done: `executor[medias]: Rendi la spiaggia più fredda (processor) | executor[medias]: Rendi la spiaggia più blu (edit_3d)`
- **e10** (effect, FR) « Ralentis la vidéo de la plage de moitié », wrong:
  - expected: `add_processor name=Speed clip=Beach.mp4 | type key=SpeedPercent text=50`
  - done: `executor[timeline]: Réduire la vidéo de la plage de moitié à 100% de vitesse. (clip_time) | executor[timeline]: Réduire la vidéo de la plage de moitié à 50% de vitesse. (cut_clip) | executor[timeline]: Réduire la vidéo …`
- **e11** (effect, EN) « Play the beach twice as fast », wrong:
  - expected: `add_processor name=Speed clip=Beach.mp4 | type key=SpeedPercent text=200`
  - done: `executor[medias]: Play the beach twice as fast (cut_clip)`
- **e12** (effect, PT) « Baixa o volume da música », wrong:
  - expected: `add_processor name=Volume clip=Music.mp3 | set_value key=Gain value=2000..8000`
  - done: `executor[medias]: Baixe a música (clip_time) | executor[medias]: Ajuste o volume da música (cut_clip) | executor[medias]: Salve a música com o volume ajustado (processor)`
- **e13** (effect, FR) « Monte le son de la musique », wrong:
  - expected: `add_processor name=Volume clip=Music.mp3 | set_value key=Gain value=12000..20000`
  - done: `executor[medias]: Play the music (cut_clip) | executor[medias]: Adjust the volume (processor) | executor[medias]: Change the tempo (clip_time) | executor[medias]: Add a beat, Make it sound more interesting (add_to_timel…`
- **e14** (effect, EN) « Mute the music », wrong:
  - expected: `add_processor name=Volume clip=Music.mp3 | set_value key=Gain value=0..0`
  - done: `executor[medias]: Mute the music (clip_time)`
- **e15** (effect, FR) « Rends l'image du lac plus nette », wrong:
  - expected: `add_processor name=Sharpen clip=Lake.jpg | set_value key=Sharpen_amount value=110..400`
  - done: `executor[medias]: Rend l'image du lac plus nette (clip_time)`
- **e16** (effect, DE) « Füge dem Strandvideo eine Vignette hinzu », wrong:
  - expected: `add_processor name=Vignette clip=Beach.mp4`
  - done: `executor[medias]: Add a vignette to the beach video (add_to_timeline)`
- **e17** (effect, FR) « L'image du ski est trop en avant, recule le plan de l'écran », wrong:
  - expected: `add_processor name=StereoAligner clip=Ski_SBS.mp4 | ...`
  - done: `executor[medias]: Réduire la taille de l'image du ski. (clip_time) | executor[medias]: Réduire la taille de l'écran. (cut_clip) | executor[medias]: 8 (build_3d_model)`
- **e18** (effect, EN) « Make the lake photo smaller and put it in a corner », wrong:
  - expected: `add_processor name=Placer clip=Lake.jpg | ...`
  - done: `executor[medias]: Open the photo editing software (add_to_timeline) | executor[medias]: Select the photo of the lake (cut_clip) | executor[medias]: Go to the "Image" or "Adjustments" tab (edit_3d) | executor[medias]: Cl…`
- **e19** (effect, ES) « Añade grano de película al vídeo de la playa », wrong:
  - expected: `add_processor name=Grain clip=Beach.mp4`
  - done: `executor[medias]: Añade grano de película al vídeo de la playa. (processor)`
- **e20** (effect, FR) « Plus de contraste sur la plage », wrong:
  - expected: `add_processor name=BrightnessContrast clip=Beach.mp4 | set_value key=Contrast value=300..1200`
  - done: `executor[timeline]: Change the color of the background to a darker shade. (add_color_clip) | executor[timeline]: Increase the contrast between the text and the background. (clip_time) | executor[timeline]: Adjust the br…`
- **e21** (effect, IT) « Aumenta un po' la saturazione della spiaggia », wrong:
  - expected: `add_processor name=HueSaturation clip=Beach.mp4 | set_value key=Saturation value=100..600`
  - done: `executor[medias]: Aumenta la saturazione della spiaggia. (processor)`
- **e22** (effect, FR) « Recadre les bords de l'image du lac », wrong:
  - expected: `add_processor name=Cropper clip=Lake.jpg | ...`
  - done: `executor[medias]: Open the image of the lake. (edit_3d) | executor[medias]: Select the "Border" tool from the toolbar. (cut_clip) | executor[medias]: Draw a border around the lake. (add_to_timeline) | executor[medias]: …`
- **e23** (effect, EN) « Add subtitles to the beach video », wrong:
  - expected: `add_processor name=Subtitles clip=Beach.mp4`
  - done: `executor[medias]: Open the video in a video editing software (open_project) | executor[medias]: Add a subtitle track to the video (cut_clip) | executor[medias]: Import the subtitles file into the video editing software …`
- **e24** (effect, PT) « Torna o vídeo da praia mais vivo, cores mais vivas », wrong:
  - expected: `add_processor name=Vibrance|HueSaturation clip=Beach.mp4 | ...`
  - done: `executor[medias]: Vídeo da praia mais vivo (processor) | executor[medias]: Vídeo da praia mais vivas (clip_time) | executor[medias]: Vídeo da praia (cut_clip)`
- **j01** (multi, EN) « Add the 3D clip to V1 with a 1s fade-in overlapping the V2 clip on its fade-out, and a 1s fade-out », wrong:
  - expected: `select_line line=V1 | add_to_timeline name=3Denlive logo | type key=ClipStartTime text=00:00:19:00 | type key=ClipFadeIn text=00:00:01:00 | type key=ClipFadeOut text=00:00:01:00`
  - done: `executor[medias]: Add the 3D clip to V1 with a 1s fade-in overlapping the V2 clip on its fade-out (add_to_timeline) | select_clip name=Jasmine clip.mp4 line=V2 | type key=ClipStartTime text=00:00:00:00 | answer: Explain…`
- **j02** (multi, FR) « Ajoute le clip 3D en V1 avec un fondu d'entrée d'une seconde qui chevauche le clip de V2 pendant son fondu de sortie, et un fondu de sortie d'une seconde », wrong:
  - expected: `select_line line=V1 | add_to_timeline name=3Denlive logo | type key=ClipStartTime text=00:00:19:00 | type key=ClipFadeIn text=00:00:01:00 | type key=ClipFadeOut text=00:00:01:00`
  - done: `executor[medias]: Create a 3D model: text Bonjour in brushed aluminium on a wooden board (build_3d_model) | executor[medias]: Open the project Demo7 (open_project) | executor[medias]: Make the video brighter (clip_time)…`
- **j03** (media, EN) « Put the 3D logo on V1 right after the video clip », wrong:
  - expected: `select_line line=V1 | add_to_timeline name=3Denlive logo | type key=ClipStartTime text=00:00:20:00`
  - done: `executor[look]: Create a 3D model: text Bonjour in brushed aluminium on a wooden board (build_3d_model) | executor[medias]: Add the 3D model to the project Demo7 (edit_3d) | select_line line=V1 | add_to_timeline name=3D…`
- **j04** (media, FR) « Ajoute le logo 3D en V1 avec un fondu d'entrée de 2 secondes », wrong:
  - expected: `select_line line=V1 | add_to_timeline name=3Denlive logo | ... | type key=ClipFadeIn text=00:00:02:00`
  - done: `executor[timeline]: 3D fade in the logo in V1 with a 2 second entry fade (fade)`
- **j05** (media, EN) « Add the 3D clip to V1, overlapping the end of the video by 3 seconds », wrong:
  - expected: `select_line line=V1 | add_to_timeline name=3Denlive logo | ... | type key=ClipStartTime text=00:00:17:00`
  - done: `executor[medias]: 3D clip added to V1, overlapping the end of the video by 3 seconds (add_to_timeline)`
- **m01** (media, FR) « Ajoute la vidéo ~/Videos/Ski.mp4 », wrong:
  - expected: `add_media layout=2d path=~/Videos/Ski.mp4`
  - done: `executor[medias]: Open the video file ~/Videos/Ski.mp4 (add_to_timeline) | executor[medias]: Play the video (clip_time) | executor[medias]: Stop the video (delete_clip) | executor[medias]: Save the video to a new file w…`
- **m02** (media, FR) « Ajoute ma vidéo ~/Videos/Lac_SBS.mp4 filmée en côte à côte », wrong:
  - expected: `add_media layout=parallel path=~/Videos/Lac_SBS.mp4`
  - done: `executor[medias]: Open the video file ~/Videos/Lac_SBS.mp4 (add_media) | executor[medias]: Play the video (move_clip) | executor[medias]: Adjust the video settings to your preference (clip_time) | executor[medias]: Save…`
- **m03** (media, EN) « Import the song ~/Music/intro.mp3 », wrong:
  - expected: `add_media layout=sound path=~/Music/intro.mp3`
  - done: `executor[medias]: Open the file explorer and navigate to the location of the song. (add_to_timeline) | executor[medias]: Right-click on the song and select "Open with (save_project) | executor[medias]: Select "VLC media…`
- **m04** (media, DE) « Füge das Anaglyphenbild ~/Bilder/rotcyan.png hinzu », wrong:
  - expected: `add_media layout=anaglyph path=~/Bilder/rotcyan.png`
  - done: `add_media layout=anaglyph path=~/Bilder/rotcyan.png | executor[medias]: Füge das Anag (clip_time)`
- **m05** (media, ES) « Añade la foto ~/Fotos/jardin.jpg », wrong:
  - expected: `add_media layout=2d path=~/Fotos/jardin.jpg`
  - done: `executor[medias,timeline]: Add the photo ~/Fotos/jardin.jpg to the request. (add_to_timeline)`
- **m06** (media, IT) « Aggiungi il video ~/Video/gara.mp4 e mettilo nella timeline », wrong:
  - expected: `add_media layout=2d path=~/Video/gara.mp4 | add_to_timeline name=gara.mp4`
  - done: `executor[medias,timeline]: Add the video ~/Video/gara.mp4 to the timeline (add_to_timeline) | executor[medias]: Place the video ~/Video/gara.mp4 in the timeline (move_clip)`
- **m07** (media, PT) « Adiciona o vídeo cruzado ~/Videos/rio_X.mp4 », wrong:
  - expected: `add_media layout=crossed path=~/Videos/rio_X.mp4`
  - done: `executor[medias]: Add the video ~/Videos/rio_X.mp4 (add_to_timeline) | executor[medias]: 8 (add_media)`
- **m08** (media, FR) « Mets Forest.mp4 dans la timeline », wrong:
  - expected: `add_to_timeline name=Forest.mp4`
  - done: `executor[project,files]: Open the video editing software (open_project)`
- **m09** (media, FR) « Ajoute Forest.mp4 sur la ligne V3 », wrong:
  - expected: `select_line line=V3 | add_to_timeline name=Forest.mp4`
  - done: `executor[medias]: Add Forest.mp4 to the line V3 (add_to_timeline)`
- **m10** (media, EN) « Put the voice recording on the audio line », wrong:
  - expected: `select_line line=A1 | add_to_timeline name=Voice.wav`
  - done: `executor[medias]: Open the voice recording software (open_project) | executor[medias]: Select the voice recording file (add_to_timeline) | executor[medias]: Play the voice recording (cut_clip) | executor[medias]: Adjust…`
- **m11** (media, FR) « Ajoute le modèle 3D Statue en V2 », wrong:
  - expected: `select_line line=V2 | add_to_timeline name=Statue`
  - done: `executor[medias]: Create a 3D model: Statue (build_3d_model) | select_line line=V2 | add_to_timeline name=Statue | type key=ClipStartTime text=00:00:00:00 | executor[medias]: Add the 3D model to the project (edit_3d)`
- **m13** (media, ES) « Crea un clip de color verde », wrong:
  - expected: `add_color_clip color=Green`
  - done: `add_color_clip color=Green | executor[medias]: Add a green background (add_background) | executor[medias]: Create a green 3D model (build_3d_model) | executor[medias]: Place the green 3D model on the green background (e…`
- **m14** (media, EN) « Add the two videos ~/v/left.mp4 and ~/v/right.mp4, one per eye », wrong:
  - expected: `add_media layout=left_right path=*`
  - done: `executor[medias]: Open the left eye video: ~/v/left.mp4 (add_to_timeline) | executor[medias]: Open the right eye video: ~/v/right.mp4 (open_project) | executor[medias]: Close the left eye video: ~/v/left.mp4 (add_media)…`
- **n01** (media, FR) « Place Forest.mp4 entre V1 et V2 », wrong:
  - expected: `select_line line=V1 | add_line kind=video | select_line line=V2 | add_to_timeline name=Forest.mp4`
  - done: `select_line line=V1 | add_line kind=video | select_line line=V2 | add_to_timeline name=Forest.mp4 | type key=ClipStartTime text=00:00:00:00`
- **n02** (media, EN) « Put Forest.mp4 on a new line above everything », wrong:
  - expected: `select_line line=V3 | add_line kind=video | select_line line=V4 | add_to_timeline name=Forest.mp4`
  - done: `select_line line=V1 | add_to_timeline name=Forest.mp4 | type key=ClipStartTime text=00:00:00:00 | select_clip name=Forest.mp4 line=V1 | click key=MoveClipUp | type key=ClipStartTime text=00:00:00:00 | executor[medias]: …`
- **n03** (media, EN) « Add Statue on a new line below all the others », wrong:
  - expected: `select_line line=V1 | add_line kind=video | move_line line=V2 direction=down | select_line line=V1 | add_to_timeline name=Statue`
  - done: `select_line line=V1 | add_to_timeline name=Statue`
- **n04** (media, FR) « Mets la voix sur une nouvelle ligne audio », wrong:
  - expected: `select_line line=A1 | add_line kind=audio | select_line line=A2 | add_to_timeline name=Voice.wav`
  - done: `select_line line=A1 | add_to_timeline name=Voice.wav | executor[medias]: 8 (clip_time)`
- **n05** (media, DE) « Setze Forest.mp4 zwischen V2 und V3 », wrong:
  - expected: `select_line line=V2 | add_line kind=video | select_line line=V3 | add_to_timeline name=Forest.mp4`
  - done: `executor[medias]: Open the video file Forest.mp4 in a video editing software. (open_project) | select_clip name=Beach.mp4 line=V2 | type key=ClipStartTime text=00:00:00:00 | executor[timeline]: Click on the "Edit" menu …`
- **o03** (other, FR) « Où est le projet Vacances2024 ? », wrong:
  - expected: `executor`
  - done: `answer: 1. The first step is to translate the French phrase "Où est le projet Vacances2024?" into English.`
- **o05** (other, ES) « Hola », wrong:
  - expected: `answer`
  - done: `executor[medias]: Create a project named X (save_project) | add_background color=Blue | build_3d_model name=Bonjour add_to_timeline=false | object shape=text text=Bonjour thickness=0.2 position=0,0,0 | open_project name…`
- **o06** (other, IT) « Esporta il montaggio in un video », wrong:
  - expected: `executor`
  - done: `executor[model3d]: Create a 3D model: text "Bonjour" in brushed aluminum on a wooden board (build_3d_model) | add_background color=Blue | executor[timeline]: Make the video brighter (clip_time) | executor[render]: Expor…`
- **o07** (other, FR) « Génère une musique d'ambiance calme », wrong:
  - expected: `executor`
  - done: `executor[look]: Create a calm ambient music track. (open_project) | executor[look]: Add a calming background sound effect, such as a gentle stream or a soft breeze. (processor) | executor[look]: Incorporate a slow, soot…`
- **p01** (project, FR) « Créer un nouveau projet Assistant, et lui ajouter un fond noir », wrong:
  - expected: `save_project_as name=Assistant | add_background color=Black`
  - done: `executor[medias]: Créer un projet Assistant (save_project) | executor[medias]: Ajouter un fond noir (clip_time)`
- **p02** (project, EN) « Create a project called Wedding with a white background », wrong:
  - expected: `save_project_as name=Wedding | add_background color=White`
  - done: `save_project | add_background color=White | executor[medias]: Add a title "Wedding" to the project (open_project) | executor[medias]: Add a logo to the project (clip_time) | add_color_clip color=Black | add_to_timeline …`
- **p03** (project, DE) « Öffne das Projekt Coaster », wrong:
  - expected: `open_project name=Coaster`
  - done: `open_project name=Coaster | add_background color=Blue | build_3d_model name=Bonjour add_to_timeline=false | object shape=text text=Bonjour thickness=0.2 position=0,0,0 | executor[timeline]: Make the video brighter (clip…`
- **p04** (project, ES) « Abre el proyecto Mountain », wrong:
  - expected: `open_project name=Mountain`
  - done: `open_project name=Mountain | add_background color=Blue | executor[medias]: Create a 3D title "Mountain" in red (build_3d_model) | executor[medias]: Make the video brighter (clip_time) | executor[look]: Export the montag…`
- **p05** (project, IT) « Salva il progetto », wrong:
  - expected: `save_project`
  - done: `executor[medias]: Create a project named "Project (save_project) | add_background color=Blue | executor[medias]: Create a 3D title "Bonjour" in brushed aluminum on a wooden board (build_3d_model) | select_clip name=Logo…`
- **p06** (project, PT) « Guarda o projeto com o nome Ferias2026 », wrong:
  - expected: `save_project_as name=Ferias2026`
  - done: `executor[medias]: Create a project named Ferias2026 (save_project) | add_background color=Blue | executor[medias]: Create a 3D title Bonjour in brushed aluminum on a wooden board (build_3d_model) | executor[medias]: Mak…`
- **p07** (project, FR) « Annule la dernière modification », wrong:
  - expected: `undo count=1`
  - done: `executor[medias]: Remove the last action from the list. (fade) | executor[medias]: Remove the last line from the list. (move_clip) | executor[medias]: Remove the last item from the list. (clip_time)`
- **p08** (project, EN) « Undo that », wrong:
  - expected: `undo count=1`
  - done: `executor[medias]: Create a project named X (undo) | executor[medias]: Add a blue background (add_background) | executor[medias]: Create a red 3D title Bonjour (build_3d_model) | executor[medias]: Open the project Demo7 …`
- **p09** (project, FR) « Enregistre », wrong:
  - expected: `save_project`
  - done: `executor[medias]: Enregistrement de la montage (save_project) | executor[medias]: Enregistrement de la montage en V1 (add_to_timeline) | executor[medias]: Enregistrement de la montage en V2 (add_to_timeline) | executor[…`
- **p10** (project, DE) « Neues Projekt Urlaub mit rotem Hintergrund », wrong:
  - expected: `save_project_as name=Urlaub | add_background color=Red`
  - done: `save_project | add_background color=Blue | executor[medias]: Create a red 3D title "Summer Vacation (build_3d_model) | open_project name=Demo | executor[medias]: Make the video brighter (clip_time) | executor[medias]: E…`
- **t02** (edit, EN) « Remove the music », wrong:
  - expected: `delete_clip clip=Music.mp3 line=A1`
  - done: `executor[medias]: Open the project Demo7 (open_project) | executor[medias]: Select the 3D clip Bonjour (edit_3d) | executor[medias]: Go to the render settings (clip_time) | executor[medias]: Change the render type to V1…`
- **t05** (edit, FR) « Fais un fondu en entrée de 2 secondes sur la plage », wrong:
  - expected: `select_clip name=Beach.mp4 line=V2 | type key=ClipFadeIn text=00:00:02:00`
  - done: `executor[medias]: 2 seconds of blending (fade)`
- **t06** (edit, EN) « Fade out the logo over 1 second », wrong:
  - expected: `select_clip name=Logo3D line=V3 | type key=ClipFadeOut text=00:00:01:00`
  - done: `executor[timeline]: 1 second (fade)`
- **t07** (edit, DE) « Blende das Seebild am Ende aus », wrong:
  - expected: `select_clip name=Lake.jpg line=V1 | type key=ClipFadeOut text=*`
  - done: `executor[medias]: Create a 3D model of a blue eye. (build_3d_model) | executor[medias]: Add a red iris to the eye. (clip_time) | executor[medias]: Add a black pupil to the eye. (fade) | executor[medias]: Add a white scl…`
- **t08** (edit, IT) « Dissolvenza in entrata di 3 secondi sulla musica », wrong:
  - expected: `select_clip name=Music.mp3 line=A1 | type key=ClipFadeIn text=00:00:03:00`
  - done: `executor[timeline]: 3 second music fade in (fade)`
- **t09** (edit, FR) « Déplace le logo 3D sur la ligne V2 », wrong:
  - expected: `select_clip name=Logo3D line=V3 | click key=MoveClipDown`
  - done: `select_clip name=Logo3D line=V3 | type key=ClipStartTime text=00:00:00:00`
- **t10** (edit, FR) « Fais commencer le logo à 0 seconde », wrong:
  - expected: `select_clip name=Logo3D line=V3 | type key=ClipStartTime text=00:00:00:00`
  - done: `executor[medias]: 0000000000000000000000 (edit_3d)`
- **t11** (edit, EN) « Move the lake picture to line V2 », wrong:
  - expected: `select_clip name=Lake.jpg line=V1 | click key=MoveClipUp`
  - done: `select_clip name=Lake.jpg line=V1 | click key=MoveClipUp | type key=ClipStartTime text=00:00:20:00 | add_background color=Blue | executor[medias]: Add a red title "Lake" to the lake picture (add_to_timeline) | executor[…`
- **t12** (edit, PT) « Apaga o clip do logótipo », wrong:
  - expected: `delete_clip clip=Logo3D line=V3`
  - done: `executor[medias]: Open the video editing software (open_project) | executor[medias]: Select the clip you want to delete (clip_time) | executor[medias]: Click on the "Delete" or "Remove" button (clip_time) | executor[med…`
- **t13** (edit, FR) « Mets la plage sur la même ligne que la couleur », wrong:
  - expected: `select_clip name=Beach.mp4 line=V2 | click key=MoveClipDown`
  - done: `select_clip name=Color line=V1 | type key=ClipStartTime text=00:00:00:00`
- **t14** (edit, ES) « Haz que la música empiece a los 2 segundos », wrong:
  - expected: `select_clip name=Music.mp3 line=A1 | type key=ClipStartTime text=00:00:02:00`
  - done: `executor[medias]: 2 segundos (cut_clip)`
- **x01** (multi, FR) « Supprime le clip Beach.mp4 et enregistre le projet », wrong:
  - expected: `delete_clip clip=Beach.mp4 line=V2 | save_project`
  - done: `executor[medias]: Créer un projet (clip_time) | executor[medias]: Ajouter le clip Beach.mp4 (clip_time) | delete_clip clip=Beach.mp4 line=V2 | executor[medias]: Enregistrer le projet (move_clip)`
- **x02** (multi, IT) « Rallenta il video della spiaggia e salva il progetto », wrong:
  - expected: `add_processor name=Speed clip=Beach.mp4 | type key=SpeedPercent text=50 | save_project`
  - done: `executor[medias]: Create a video of the beach (cut_clip) | executor[medias]: Save the project (save_project)`
- **x03** (multi, DE) « Mach das Strandvideo heller und füge eine Einblendung hinzu », wrong:
  - expected: `add_processor name=BrightnessContrast clip=Beach.mp4 | set_value key=Brightness value=500..2500 | select_clip name=Beach.mp4 line=V2 | type key=ClipFadeIn text=*`
  - done: `executor[medias]: Mach das Strandvideo heller und füge eine Einblendung hinzu. (fade)`
- **x04** (multi, FR) « Crée un projet Test avec un fond rouge et un titre 3D Bonjour », wrong:
  - expected: `save_project_as name=Test | add_background color=Red | build_3d_model name=* add_to_timeline=* | object shape=text text=Bonjour | ...`
  - done: `executor[medias]: Create a project named Test (save_project) | executor[medias]: Add a red background (add_background) | executor[medias]: Create a 3D title Bonjour (build_3d_model)`
- **x05** (multi, FR) « Ouvre Coaster, puis exporte le montage en vidéo », wrong:
  - expected: `open_project name=Coaster | executor`
  - done: `executor[medias]: Ouvrir Coaster (open_project) | executor[medias]: Exporte le montage en vidéo (render)`
- **x06** (multi, EN) « Add the video ~/v/dog.mp4, put it on the time lines and convert it to 3D », wrong:
  - expected: `add_media layout=2d path=~/v/dog.mp4 | add_to_timeline name=dog.mp4 | executor`
  - done: `executor[medias,timeline]: Add the video ~/v/dog.mp4 to the timeline (add_to_timeline) | executor[medias]: Convert the video to 3D (move_clip)`
- **x07** (multi, ES) « Corta la playa a los 4 segundos y borra la música », wrong:
  - expected: `set_time time=00:00:04:00 | select_clip name=Beach.mp4 line=V2 | click key=CutAtPos | delete_clip clip=Music.mp3 line=A1`
  - done: `set_time time=00:00:04:00 | select_clip name=Beach.mp4 line=V2 | click key=CutAtPos | executor[medias]: Borra la música (delete_clip)`
- **x08** (multi, FR) « Fondu d'entrée d'une seconde et fondu de sortie de deux secondes sur la plage », wrong:
  - expected: `select_clip name=Beach.mp4 line=V2 | type key=ClipFadeIn text=00:00:01:00 | select_clip name=Beach.mp4 line=V2 | type key=ClipFadeOut text=00:00:02:00`
  - done: `executor[medias]: Fondu d'entrée: (cut_clip) | executor[medias]: Fondu d'entrée: 100% (fade)`
- **x09** (multi, PT) « Cria o projeto Praia com fundo azul e guarda », wrong:
  - expected: `save_project_as name=Praia | add_background color=Blue`
  - done: `save_project | add_background color=Blue | executor[medias]: Save the project (save_project)`
- **x10** (multi, EN) « Make the beach warmer and a bit brighter », wrong:
  - expected: `add_processor name=ColorTemperature clip=Beach.mp4 | set_value key=ColorTemperature_kelvin value=3500..6000 | add_processor name=BrightnessContrast clip=Beach.mp4 | set_value key=Brightness value=500..1500`
  - done: `executor[timeline]: Adjust the color temperature of the beach to a warmer tone, around 2500K to 3000K, to make it feel more inviting and comfortable., Increase the brightness of the beach to around 1000 lux, to make it …`
- **x11** (multi, FR) « Mets la voix dans la timeline et baisse son volume », wrong:
  - expected: `... | add_to_timeline name=Voice.wav | executor`
  - done: `add_to_timeline name=Voice.wav | type key=ClipStartTime text=00:00:00:00 | executor[timeline]: Decrease the voice volume (clip_time)`
- **x12** (multi, DE) « Lösche die Musik und speichere das Projekt als Demo2 », wrong:
  - expected: `delete_clip clip=Music.mp3 line=A1 | save_project_as name=Demo2`
  - done: `delete_clip clip=Music.mp3 line=A1 | executor[medias]: Speichere das Projekt als Demo2 (save_project)`
- **x14** (multi, FR) « Anime l'objet 3D de manière à ce qu'il fasse un 360° sur la durée du clip. Il vient vers l'avant sans toucher les bords avant de reprendre sa position initiale… », wrong:
  - expected: `edit_3d_clip clip=3Denlive logo rotate=360 axis=y | executor`
  - done: `executor[timeline]: 3D Anime the object so that it rotates 360 degrees around the duration towards the front without touching the edges before returning to its original position at the end. (edit_3d)`
- **x15** (multi, FR) « Importe le vidéo-clip du projet Demos/Remix », wrong:
  - expected: `executor[files]`
  - done: `executor[medias]: Importe le vidéo-clip de l'ensemble de la montage. (add_to_timeline) | executor[medias]: Vérifie que le clip est correctement importé. (clip_time) | executor[medias]: Vérifie que le clip est correcteme…`
- **x17** (multi, EN) « Find the project about the sea and open it », wrong:
  - expected: `executor[files] | executor`
  - done: `executor[medias]: Open the project named "Sea (save_project) | open_project name=Demo`
- **x18** (multi, FR) « Ajouter la statue 3D en V2 et animer le clip pour faire un 360 pendant la durée. L'objet vient vers l'avant pendant la rotation, sans toucher les bords de l'im… », actions right, values wrong:
  - expected: `executor[model3d] | executor | executor`
  - done: `executor[look]: Create a 3D statue in V2 (clip_time) | executor[timeline]: Animate the clip to make a 360-degree spin (add_to_timeline) | executor[medias]: The object moves towards the front while rotating, without touc…`
- **x19** (multi, EN) « Create a new project TestAssistant and import main video clip from project Demos/Remix », wrong:
  - expected: `save_project_as name=TestAssistant | executor[files]`
  - done: `save_project | executor[medias]: Import the main video clip from the project Demos/Remix (add_media) | executor[medias]: Set the clip to the line V1 at 0 s (clip_time)`
- **x20** (multi, EN) « Add the video clip to V1 and limit it to 15 seconds », wrong:
  - expected: `select_line line=V1 | add_to_timeline name=Heartbeat.webm | select_clip name=Heartbeat.webm line=V1 | type key=ClipDuration text=00:00:15:00`
  - done: `select_line line=V1 | add_to_timeline name=Heartbeat.webm | select_clip name=Heartbeat.webm line=V1 | type key=ClipStartTime text=00:00:00:00 | select_clip name=Heartbeat.webm line=V1 | type key=ClipStartTime text=00:00…`
- **x21** (multi, FR) « Ajoute le clip vidéo en V1 et limite sa durée à 15 secondes », wrong:
  - expected: `select_line line=V1 | add_to_timeline name=Heartbeat.webm | executor`
  - done: `executor[medias]: Create a 3D model: text Bonjour in brushed aluminum on a wooden board (add_to_timeline) | executor[medias]: Add the 3D model to the project (cut_clip) | executor[timeline]: Set the clip duration to 15 …`

</details>

<details><summary>Held-out: the 21 cases not right</summary>

- **h01** (effect, FR) « Assombris un peu la vidéo de la plage », wrong:
  - expected: `add_processor name=BrightnessContrast clip=Beach.mp4 | set_value key=Brightness value=-1500..-500`
  - done: `executor[medias]: Open the video editing software. (open_project) | executor[medias]: Select the clip you want to edit. (cut_clip) | executor[medias]: Click on the "Effects" tab. (edit_3d) | executor[medias]: Click on t…`
- **h02** (effect, ES) « Pon la playa en blanco y negro », wrong:
  - expected: `add_processor name=HueSaturation clip=Beach.mp4 | set_value key=Saturation value=-10000..-9000`
  - done: `executor[medias]: Create a white and black playa (add_color_clip) | add_background color=Black | executor[medias]: Place the playa on the black background (processor) | executor[medias]: Make the playa white and black (…`
- **h03** (effect, IT) « Rendi la spiaggia molto più luminosa », wrong:
  - expected: `add_processor name=BrightnessContrast clip=Beach.mp4 | set_value key=Brightness value=2500..5000`
  - done: `add_background color=Blue | executor[timeline]: Make the spiaggia brighter. (processor) | executor[timeline]: Make the spiaggia more luminous. (edit_3d)`
- **h04** (effect, DE) « Mach die Musik ein bisschen leiser », wrong:
  - expected: `add_processor name=Volume clip=Music.mp3 | set_value key=Gain value=2000..9000`
  - done: `executor[look]: Play the music a bit softer. (fade) | executor[timeline]: Adjust the volume to a lower level. (cut_clip) | executor[timeline]: Make the music a bit quieter. (processor) | executor[look]: Reduce the loudn…`
- **h05** (effect, EN) « Silence the music clip », wrong:
  - expected: `add_processor name=Volume clip=Music.mp3 | set_value key=Gain value=0..0`
  - done: `executor[medias]: Play the music clip. (fade) | executor[medias]: Wait for the music clip to finish. (clip_time) | executor[medias]: Play the music clip again. (cut_clip) | executor[medias]: Wait for the music clip to f…`
- **h06** (effect, PT) « Deixa a praia mais quente », wrong:
  - expected: `add_processor name=ColorTemperature clip=Beach.mp4 | set_value key=ColorTemperature_kelvin value=3000..6000`
  - done: `executor[medias]: Open the weather app and search for the location you want to check the temperature. (open_project) | executor[medias]: Select the location and click on the "Temperature" button. (processor) | executor[…`
- **h07** (effect, FR) « Passe la plage au ralenti », wrong:
  - expected: `add_processor name=Speed clip=Beach.mp4 | type key=SpeedPercent text=50`
  - done: `executor[medias]: Open the browser and navigate to the website where the plage is located. (open_project) | executor[medias]: Click on the "Passe la plage au ralenti" button. (cut_clip) | executor[medias]: Follow the in…`
- **h08** (effect, DE) « Spiel die Musik doppelt so schnell ab », wrong:
  - expected: `add_processor name=Speed clip=Music.mp3 | type key=SpeedPercent text=200`
  - done: `answer: Play the music twice as fast as it is currently playing. | executor[timeline]: Adjust the tempo to match the original speed of the music. (processor) | executor[medias]: Ensure that the music is played at the sa…`
- **h09** (3d, ES) « Haz que el logo dé tres vueltas durante su clip », wrong:
  - expected: `edit_3d_clip clip=Logo3D rotate=1080 axis=y`
  - done: `executor[medias]: Create a logo with three turns. (build_3d_model) | add_background color=Blue | executor[effects]: Make the logo shine with a light effect. (edit_3d) | executor[medias]: Place the logo on a wooden board…`
- **h10** (3d, IT) « Fai fare una capriola al logo durante la clip », wrong:
  - expected: `edit_3d_clip clip=Logo3D rotate=360 axis=x`
  - done: `executor[medias]: Crea un clip di 10 segundos. (clip_time) | executor[medias]: Crea un logo di 100x100 pixeli. (build_3d_model) | executor[medias]: Crea un capriola di 100x100 pixeli. (edit_3d) | edit_3d_clip clip=Logo3…`
- **h11** (3d, EN) « Make the logo turn once like a wheel during its clip », wrong:
  - expected: `edit_3d_clip clip=Logo3D rotate=360 axis=z`
  - done: `executor[timeline]: Open the Adobe After Effects software. (edit_3d) | edit_3d_clip clip=Logo3D rotate=1920 axis=z | edit_3d_clip clip=Logo3D rotate=360 axis=z | executor[timeline]: Create a new keyframe at the beginnin…`
- **h12** (edit, DE) « Füge der Musik eine Ausblendung von 2 Sekunden hinzu », wrong:
  - expected: `select_clip name=Music.mp3 line=A1 | type key=ClipFadeOut text=00:00:02:00`
  - done: `executor[medias]: 2 seconds of music added (fade)`
- **h13** (edit, PT) « Faz um fundido de entrada de 1 segundo no logo », wrong:
  - expected: `select_clip name=Logo3D line=V3 | type key=ClipFadeIn text=00:00:01:00`
  - done: `executor[medias]: Faz um fundido de entrada de 1 segundo no logo. (fade)`
- **h16** (effect, ES) « Haz la playa más nítida », wrong:
  - expected: `add_processor name=Sharpen clip=Beach.mp4 | set_value key=Sharpen_amount value=110..400`
  - done: `executor[medias]: Create a new project named "Playa (edit_3d) | add_background color=Blue | executor[medias]: Add a red 3D title "Playa" to the project (build_3d_model) | executor[medias]: Open the project "Demo7 (open_…`
- **h18** (effect, EN) « The ski video comes out of the screen too much, push the screen plane back », wrong:
  - expected: `add_processor name=StereoAligner clip=Ski_SBS.mp4 | ...`
  - done: `executor[medias]: Open the video editing software (open_project) | executor[medias]: Select the clip you want to edit (clip_time) | executor[medias]: Go to the "Effects" or "Adjustments" tab (cut_clip) | executor[medias…`
- **h19** (effect, PT) « Converte a foto do lago em 3D », wrong:
  - expected: `add_processor name=Depthmap clip=Lake.jpg`
  - done: `executor[medias]: Open the photo of the lake in Photoshop. (cut_clip) | executor[medias]: Select the "Paths" tool and create a path around the lake. (build_3d_model) | executor[medias]: Go to "Edit" > "Paths" > "Make Se…`
- **h20** (effect, IT) « Rendi più fredda l'immagine del lago », wrong:
  - expected: `add_processor name=ColorTemperature clip=Lake.jpg | set_value key=ColorTemperature_kelvin value=7000..10000`
  - done: `executor[medias]: Rendi più fredda l'immagine del lago (clip_time) | executor[medias]: Rendi più fredda l (processor)`
- **h21** (effect, FR) « Baisse un peu le son de la musique », wrong:
  - expected: `add_processor name=Volume clip=Music.mp3 | set_value key=Gain value=5000..9000`
  - done: `executor[medias]: Play the music at a lower volume. (clip_time)`
- **h22** (effect, EN) « Give the beach video more contrast », wrong:
  - expected: `add_processor name=BrightnessContrast clip=Beach.mp4 | set_value key=Contrast value=300..1200`
  - done: `executor[timeline]: Adjust the brightness and contrast of the entire video to make it more visually appealing. (processor) | executor[timeline]: Increase the contrast between the sand and the water to make the colors mo…`
- **h23** (effect, ES) « Acelera la música al doble de velocidad », wrong:
  - expected: `add_processor name=Speed clip=Music.mp3 | type key=SpeedPercent text=200`
  - done: `executor[medias]: Open the music player or media player app on your device. (open_project) | executor[medias]: Select the song you want to play. (clip_time) | executor[medias]: Tap the "play" button or the "play" icon. …`
- **h24** (3d, FR) « Fais tourner le logo deux fois pendant son clip », wrong:
  - expected: `edit_3d_clip clip=Logo3D rotate=720 axis=y`
  - done: `executor[medias]: Create a logo with the text "Bonjour" in a blue color. (build_3d_model) | add_background color=Blue | executor[effects]: Make the logo shine by adding a light effect. (edit_3d) | executor[medias]: Play…`

</details>

<details><summary>Help: the 12 cases not right</summary>

- **d01** (FR) « Peux-tu mettre la plage en noir et blanc ? »: a request to do, taken for help: executor[medias]: Créer un projet X avec un fond bleu (open_project) | executor[medias]: Ajouter un fond noir et blanc (processor) | executor[medias]: Créer un titre 3D Bonjour en rouge (edit_3d) | answer: Ajouter un te…
- **d03** (DE) « Kannst du das Strandvideo heller machen? »: a request to do, taken for help: answer: 1. Open the video player app on your device.
- **d05** (IT) « Puoi aggiungere uno sfondo nero? »: a request to do, taken for help: answer: 1. Clicca su "Seguaci" (Next)
- **d07** (FR) « Où est le projet Vacances2024 ? »: a request to do, taken for help: answer: 1. The first step is to translate the French phrase "Où est le projet Vacances2024?" into English.
- **q04** (ES) « ¿Cómo pongo un vídeo en la línea de tiempo? »: expected section not found; sections: quick-start: Step 1 — import a photo or a video into  | interface-overview: (1) Main toolbar (top) | processors-colors-image: Smoothing — smooth skin and flat …
- **q07** (FR) « Comment rendre une vidéo plus lumineuse ? »: answer without the expected words; sections: processors-colors-image: Curves — tone curves and presets | processors-colors-image: BrightnessContrast — brightness, contras | timelines: Time cursor and time…
- **q14** (PT) « Como mudo a ordem das linhas da timeline? »: expected section not found, answer without the expected words; sections: projects: Open | interface-overview: (1) Main toolbar (top) | recipes: Open a project X | operation-flows: Flows of a project: save, save as, open, | assistant…
- **q16** (EN) « How do I make a 3D text? »: expected section not found; sections: operation-flows: Flows of the effects: add a processor, d | processors-stereo: Depthmap — convert a 2D photo / video to | recipes: Convert a 2D photo or video …
- **q18** (FR) « Comment recadrer l'image ? »: expected section not found; sections: quick-start: Step 1 — import a photo or a video into  | recipes: Convert a 2D photo or video to 3D | projects: Open | quick-start: Step 3 — align the two views…
- **q19** (ES) « ¿Cómo guardo el proyecto? »: not routed as help, expected section not found; sections: 
- **q21** (IT) « Come aggiungo uno sfondo nero? »: not routed as help, expected section not found; sections: 
- **q24** (DE) « Was bedeutet Parallaxe? »: answer without the expected words; sections: stereoscopy: Depth = parallax | processors-colors-image: Grain — film grain | quick-start: Step 1 — import a photo or a video into  | stereoscopy: Rules for ch…

</details>

### SmolVLM2-256M-Video-Instruct, bf16, 2.0.167 (smolvlm2_256m_v167)

- Run: id `2B`, 1 card, options `-Dtde.assistantModelDir=/home/etienne/3Denlive/Models/SmolVLM2-256M-Video-Instruct`.
- Quantization: none: bf16.
- Status: done.
- Loaded (log of the application): `[AI] Assistant: images read by SmolVLMProcessor (SmolVLMImageProcessorPil)`; `[AI] Assistant model: SmolVLMForConditionalGeneration`.
- Plans: exact 1 / 117, actions right 1 / 117; 29.7 s a request.
  - by category: 3d 0 / 14, edit 0 / 16, effect 0 / 24, media 0 / 22, multi 1 / 22, other 0 / 9, project 0 / 10.
  - by language: DE 0 / 12, EN 0 / 30, ES 0 / 10, FR 1 / 50, IT 0 / 8, PT 0 / 7.
- Held-out: exact 0 / 24, actions right 0 / 24; 31.3 s a request.
- Help: routed 7 / 24, sections 7 / 24, answer 12 / 24, all three 4 / 24; requests to do kept 0 / 8; 16.8 s a request.
- Model loaded in 4.4 s on average (each case starts the application again).
- GPU memory: needed 1.2 GB (the highest of the two below); peak reported by the model 1.0 GB; used on its cards (sampled every 2 s, the CUDA contexts included) plans 1.2 GB, heldout 1.2 GB, help 1.1 GB.

**Analysis**

_Written once its three benches have ended._

<details><summary>Plans: the 116 cases not right</summary>

- **c01** (edit, EN) « Limit the clip Beach.mp4 to 15 seconds », wrong:
  - expected: `select_clip name=Beach.mp4 line=V2 | type key=ClipDuration text=00:00:15:00`
  - done: `executor[controls,model3d]: 15 seconds. (add_color_clip) | executor[controls,model3d,effects]: The text "Limit the clip Beach.mp4 to 15 seconds" is a request to limit the duration of the video to 15 seconds. This means …`
- **c02** (edit, FR) « Raccourcis le clip Beach.mp4 à 5 secondes », wrong:
  - expected: `select_clip name=Beach.mp4 line=V2 | type key=ClipDuration text=00:00:05:00`
  - done: `executor[controls,model3d,effects]: Load the video file into your computer. (save_project) | answer: Open the video file in your video player. | executor[controls,model3d,effects]: Add the clip to the video. (other) | e…`
- **d01** (3d, FR) « Fais tourner le logo 3D en permanence », wrong:
  - expected: `edit_3d_model name=Logo3D spin=*`
  - done: `executor[controls,model3d,effects]: Search for the logo on the internet. (other) | answer: Search for the logo in a database or online catalog. | executor[controls,model3d,effects]: Search for the logo in a library or a…`
- **d02** (3d, FR) « Animer le logo 3D en faisant une rotation 360° sur la durée du clip », wrong:
  - expected: `edit_3d_clip clip=Logo3D rotate=360 axis=y`
  - done: `executor[controls,model3d]: La référence du logo 3D est deux en 16x16 pixels. (other) | executor[controls,model3d,files]: La référence du clip 3D est deux en 16x16 pixels. (open_project)`
- **d03** (3d, EN) « Make the logo do two turns during its clip », wrong:
  - expected: `edit_3d_clip clip=Logo3D rotate=720 axis=y`
  - done: `executor[controls,model3d,effects]: Create a new file with the following content: (save_project) | executor[controls]: ''' (open_project) | executor[controls,model3d,effects]: [1] Create a new file with the following co…`
- **d04** (3d, DE) « Lass das Logo ständig drehen, eine Umdrehung in 5 Sekunden », wrong:
  - expected: `edit_3d_model name=Logo3D spin=72`
  - done: `executor[controls,model3d,files]: Lass das Logo ständig drehen, eine Umdrehung in 5 Sekunden. (open_project)`
- **d05** (3d, FR) « Fais faire un salto au logo pendant le clip », wrong:
  - expected: `edit_3d_clip clip=Logo3D rotate=360 axis=x`
  - done: `executor[controls,model3d,effects]: La question est : "Fais faire un salto au logo pendant le clip (other) | executor[controls,model3d,files]: Si le choix est "Créer un projet X avec un fond bleu", il est possible de cr…`
- **d06** (3d, FR) « Crée un titre 3D Bonjour en rouge », wrong:
  - expected: `build_3d_model name=* add_to_timeline=false | object shape=text text=Bonjour color=Red thickness=* | ...`
  - done: `executor[files,model3d,effects]: 3D Bonjour (add_background)`
- **d07** (3d, EN) « Make a 3D text Hello in brushed gold », wrong:
  - expected: `build_3d_model name=* add_to_timeline=false | object shape=text text=Hello texture=Brushed gold|Circular brushed gold thickness=* | ...`
  - done: `executor[files,model3d,effects]: To make a 3D text Hello in brushed gold, you can use the following code: (add_background)`
- **d08** (3d, FR) « Crée un titre 3D Vacances et mets-le dans la timeline », wrong:
  - expected: `build_3d_model name=* add_to_timeline=true | object shape=text text=Vacances | ...`
  - done: `executor[files,model3d]: Créer un titre 3D Vacances et mets-le dans la timeline (add_background)`
- **d09** (3d, ES) « Crea un cubo azul en 3D », wrong:
  - expected: `build_3d_model name=* add_to_timeline=false | object shape=cube color=Blue | ...`
  - done: `executor[files,model3d,effects]: Crear un cubo azul en 3D (build_3d_model)`
- **d10** (3d, FR) « Créer un clip 3D avec un texte "3Denlive" en alu brossé incrusté dans une planche en bois clair », wrong:
  - expected: `build_3d_model name=* add_to_timeline=false | ... | object texture=Pale planks|Light knotty pine|Light parquet|Honey wood|Pine grain | ... | object shape=text text=3Denlive thickness=* texture=Brushed aluminum | ...`
  - done: `executor[files,model3d,effects]: Créer un clip 3D avec un texte "3Denlive" en alu brossé incrusté dans une planche en bois claire (add_background)`
- **d11** (3d, IT) « Crea una sfera d'oro su una colonna di marmo », wrong:
  - expected: `build_3d_model name=* add_to_timeline=false | ...`
  - done: `executor[files,model3d]: Crea una sfera d'oro su una colonna di marmo (build_3d_model)`
- **d12** (3d, EN) « Make the logo turn once around itself during the clip », wrong:
  - expected: `edit_3d_clip clip=Logo3D rotate=360 axis=y`
  - done: `answer: Create a new file with the following content: | executor[controls]: ''' (other) | executor[controls,model3d,effects]: [1] Create a new file with the following content: (open_project) | executor[controls,model3d,…`
- **d13** (3d, PT) « Faz a estátua girar continuamente », wrong:
  - expected: `edit_3d_model name=Statue spin=*`
  - done: `executor[controls,model3d,effects]: Comprende la información de la request: (save_project) | executor[controls,model3d,effects]: El nombre de la request: "Faz a estátua girar continuamente (other) | executor[medias,file…`
- **d14** (3d, FR) « Fais avancer le logo vers le spectateur au milieu du clip », wrong:
  - expected: `executor`
  - done: `answer: C'est une question de référence.`
- **e01** (effect, FR) « Rends la plage un peu plus lumineuse », wrong:
  - expected: `add_processor name=BrightnessContrast clip=Beach.mp4 | set_value key=Brightness value=500..1500`
  - done: `executor[controls,model3d,project]: Créer un projet X avec un fond bleu (other) | answer: Créer un titre 3D Bonjour en rouge | executor[controls,model3d,effects]: Créer un clip 3D avec un texte Bonjour en alu brossé sur…`
- **e02** (effect, EN) « Make the beach video much darker », wrong:
  - expected: `add_processor name=BrightnessContrast clip=Beach.mp4 | set_value key=Brightness value=-5000..-2500`
  - done: `executor[controls,model3d,effects]: Add a dark background to the beach. (open_project) | executor[controls,model3d,effects]: Add a dark filter to the water. (other) | executor[controls,model3d,effects]: Add a dark filte…`
- **e03** (effect, FR) « Convertis la vidéo de la plage en 3D », wrong:
  - expected: `add_processor name=Depthmap clip=Beach.mp4`
  - done: `executor[controls,model3d,effects]: Load the video file into a 3D model. (save_project) | executor[controls,model3d,effects]: Create a 3D model with the video file. (other) | answer: Open the 3D model in a 3D editor. | …`
- **e04** (effect, ES) « Convierte el vídeo de la playa a 3D », wrong:
  - expected: `add_processor name=Depthmap clip=Beach.mp4`
  - done: `answer: La clic deja enviado en el vídeo de la playa. | executor[controls,model3d]: La clic deja enviado (other)`
- **e05** (effect, DE) « Mach das Strandvideo heller », wrong:
  - expected: `add_processor name=BrightnessContrast clip=Beach.mp4 | set_value key=Brightness value=500..2500`
  - done: `executor[controls,model3d,effects]: Open the Mach das Strandvideo heller file in the text editor. (open_project) | executor[controls,model3d,effects]: Add a line to the file that says "C'est une ville qui est leur" (It …`
- **e06** (effect, FR) « Mets la plage en noir et blanc », wrong:
  - expected: `add_processor name=HueSaturation clip=Beach.mp4 | set_value key=Saturation value=-10000..-9000`
  - done: `executor[controls,model3d,effects]: Create a logo in black and white (open_project)`
- **e07** (effect, EN) « The colors of the beach are too dull », wrong:
  - expected: `add_processor name=HueSaturation|Vibrance clip=Beach.mp4 | ...`
  - done: `executor[controls,model3d,effects]: Identify the colors of the beach: (open_project) | executor[controls,model3d,effects]: The beach is described as having a dull color. (other) | answer: The beach is described as`
- **e08** (effect, FR) « Couleurs plus chaudes sur la plage », wrong:
  - expected: `add_processor name=ColorTemperature clip=Beach.mp4 | set_value key=ColorTemperature_kelvin value=3500..6000`
  - done: `executor[controls,model3d]: Cette question est un dernier dernier de la question. (open_project) | answer: Cette question est un dernier dern`
- **e09** (effect, IT) « Rendi la spiaggia più fredda, più blu », wrong:
  - expected: `add_processor name=ColorTemperature clip=Beach.mp4 | set_value key=ColorTemperature_kelvin value=7000..10000`
  - done: `answer: Rendi la spiaggia più fredda, più blu., This is a simple example of how to split a request into its individual actions, one short line per action, in English, in the order of the request. The request is split in…`
- **e10** (effect, FR) « Ralentis la vidéo de la plage de moitié », wrong:
  - expected: `add_processor name=Speed clip=Beach.mp4 | type key=SpeedPercent text=50`
  - done: `executor[controls,model3d,effects]: Rentre le vidéo de la plage de moitié. (other) | executor[controls,model3d,effects]: Rendre le vidéo en fonction de la plage de moitié. (open_project) | answer: Rend`
- **e11** (effect, EN) « Play the beach twice as fast », wrong:
  - expected: `add_processor name=Speed clip=Beach.mp4 | type key=SpeedPercent text=200`
  - done: `executor[controls,model3d,effects]: Start playing the game. (other) | executor[controls,model3d,effects]: Start playing the game again. (open_project) | answer: Play the game again. | answer: 15`
- **e12** (effect, PT) « Baixa o volume da música », wrong:
  - expected: `add_processor name=Volume clip=Music.mp3 | set_value key=Gain value=2000..8000`
  - done: `executor[controls,model3d,effects]: Baisse de música. (other) | executor[controls,model3d,effects]: Baisse (open_project)`
- **e13** (effect, FR) « Monte le son de la musique », wrong:
  - expected: `add_processor name=Volume clip=Music.mp3 | set_value key=Gain value=12000..20000`
  - done: `executor[medias,files]: Répond à la question : "Monte le son de la musique (open_project)`
- **e14** (effect, EN) « Mute the music », wrong:
  - expected: `add_processor name=Volume clip=Music.mp3 | set_value key=Gain value=0..0`
  - done: `executor[controls,model3d,effects]: Make sure the music is not playing. (open_project) | executor[controls,model3d,effects]: Make sure the music is not (other)`
- **e15** (effect, FR) « Rends l'image du lac plus nette », wrong:
  - expected: `add_processor name=Sharpen clip=Lake.jpg | set_value key=Sharpen_amount value=110..400`
  - done: `answer: Rendre le lac en matériaux`
- **e16** (effect, DE) « Füge dem Strandvideo eine Vignette hinzu », wrong:
  - expected: `add_processor name=Vignette clip=Beach.mp4`
  - done: `executor[controls,model3d,effects]: The user has requested a video file named "Strandvideo.mp4" with a video thumbnail named "Strandvideo.png". (other) | executor[controls,model3d,effects]: The user has requested a vide…`
- **e17** (effect, FR) « L'image du ski est trop en avant, recule le plan de l'écran », wrong:
  - expected: `add_processor name=StereoAligner clip=Ski_SBS.mp4 | ...`
  - done: `executor[controls,model3d]: La question : C'est-ce que le ski est trop avant, recule le plan de l'écran. (other) | executor[controls]: C'est-ce que le plan de l'écran est trop avant, recule le plan de l'écran. (open_pro…`
- **e18** (effect, EN) « Make the lake photo smaller and put it in a corner », wrong:
  - expected: `add_processor name=Placer clip=Lake.jpg | ...`
  - done: `executor[files,model3d,effects]: Open the file named "water.jpg" in the same directory as the file you want to edit. (add_color_clip)`
- **e19** (effect, ES) « Añade grano de película al vídeo de la playa », wrong:
  - expected: `add_processor name=Grain clip=Beach.mp4`
  - done: `executor[controls,model3d,effects]: La frase de la présente request es un texto que se puede añadir al vídeo de la playa. (other) | executor[controls,model3d,effects]: La frase de la présente request es un text (open_pr…`
- **e20** (effect, FR) « Plus de contraste sur la plage », wrong:
  - expected: `add_processor name=BrightnessContrast clip=Beach.mp4 | set_value key=Contrast value=300..1200`
  - done: `executor[files,model3d,effects]: The first line should be a question, "What is the difference between the two images? (open_project)`
- **e21** (effect, IT) « Aumenta un po' la saturazione della spiaggia », wrong:
  - expected: `add_processor name=HueSaturation clip=Beach.mp4 | set_value key=Saturation value=100..600`
  - done: `executor[controls,model3d,files]: Aumenta un po' la saturazione della spiaggia. (save_project)`
- **e22** (effect, FR) « Recadre les bords de l'image du lac », wrong:
  - expected: `add_processor name=Cropper clip=Lake.jpg | ...`
  - done: `executor[controls,model3d,effects]: Cette image est deux bordes. (open_project)`
- **e23** (effect, EN) « Add subtitles to the beach video », wrong:
  - expected: `add_processor name=Subtitles clip=Beach.mp4`
  - done: `executor[controls,model3d,effects]: Add subtitles to the beach video (open_project) | executor[controls,model3d,effects]: Add subtitles to the (other)`
- **e24** (effect, PT) « Torna o vídeo da praia mais vivo, cores mais vivas », wrong:
  - expected: `add_processor name=Vibrance|HueSaturation clip=Beach.mp4 | ...`
  - done: `executor[controls,model3d,effects]: Truncate the request to remove the text. (other) | executor[controls,model3d,effects]: Split the request into two parts: the first part is the text, and the second part is the image. …`
- **j01** (multi, EN) « Add the 3D clip to V1 with a 1s fade-in overlapping the V2 clip on its fade-out, and a 1s fade-out », wrong:
  - expected: `select_line line=V1 | add_to_timeline name=3Denlive logo | type key=ClipStartTime text=00:00:19:00 | type key=ClipFadeIn text=00:00:01:00 | type key=ClipFadeOut text=00:00:01:00`
  - done: `answer: Add the 3D clip to V1 with a 1s fade-in overlapping the V2 clip on its fade-out, and a 1s fade-out. | executor[files,model3d,effects]: Add the 3D clip to V1 with a 1s fade-in, a 1s fade-out, and a 1s fade-out. (…`
- **j02** (multi, FR) « Ajoute le clip 3D en V1 avec un fondu d'entrée d'une seconde qui chevauche le clip de V2 pendant son fondu de sortie, et un fondu de sortie d'une seconde », wrong:
  - expected: `select_line line=V1 | add_to_timeline name=3Denlive logo | type key=ClipStartTime text=00:00:19:00 | type key=ClipFadeIn text=00:00:01:00 | type key=ClipFadeOut text=00:00:01:00`
  - done: `executor[controls,model3d]: Cette fonction est utilisée pour gérer les fondues d'entrée et de sortie. (other) | executor[controls,model3d,files]: Cette fonction est utilisée pour gérer les fondues d'entrée et de (open_p…`
- **j03** (media, EN) « Put the 3D logo on V1 right after the video clip », wrong:
  - expected: `select_line line=V1 | add_to_timeline name=3Denlive logo | type key=ClipStartTime text=00:00:20:00`
  - done: `executor[controls,model3d,effects]: Add the 3D logo to V1 right after the video clip. (open_project) | executor[controls,model3d,effects]: Make the video clip 3D. (add_to_timeline) | answer: Export the video to a video.…`
- **j04** (media, FR) « Ajoute le logo 3D en V1 avec un fondu d'entrée de 2 secondes », wrong:
  - expected: `select_line line=V1 | add_to_timeline name=3Denlive logo | ... | type key=ClipFadeIn text=00:00:02:00`
  - done: `executor[files,model3d,effects]: 3D logo 3D en V1 avec un fondu d'entrée de 2 secondes. (open_project)`
- **j05** (media, EN) « Add the 3D clip to V1, overlapping the end of the video by 3 seconds », wrong:
  - expected: `select_line line=V1 | add_to_timeline name=3Denlive logo | ... | type key=ClipStartTime text=00:00:17:00`
  - done: `executor[controls,model3d,effects]: 3 seconds. (add_to_timeline) | answer: Here's the code to do this: | executor[controls]: ''' (other) | executor[controls]: v1.add(3) (open_project)`
- **m01** (media, FR) « Ajoute la vidéo ~/Videos/Ski.mp4 », wrong:
  - expected: `add_media layout=2d path=~/Videos/Ski.mp4`
  - done: `executor[files,model3d,effects]: Add the video to the line of your request. (find_files)`
- **m02** (media, FR) « Ajoute ma vidéo ~/Videos/Lac_SBS.mp4 filmée en côte à côte », wrong:
  - expected: `add_media layout=parallel path=~/Videos/Lac_SBS.mp4`
  - done: `executor[files,model3d,effects]: La vidéo est en fonction de la vidéonnement. (add_color_clip)`
- **m03** (media, EN) « Import the song ~/Music/intro.mp3 », wrong:
  - expected: `add_media layout=sound path=~/Music/intro.mp3`
  - done: `executor[files,model3d,effects]: Open the music file in your preferred music player or audio editor. (add_media)`
- **m04** (media, DE) « Füge das Anaglyphenbild ~/Bilder/rotcyan.png hinzu », wrong:
  - expected: `add_media layout=anaglyph path=~/Bilder/rotcyan.png`
  - done: `executor[files,model3d,effects]: Open the file "rotcyan.png" in the file explorer. (open_project)`
- **m05** (media, ES) « Añade la foto ~/Fotos/jardin.jpg », wrong:
  - expected: `add_media layout=2d path=~/Fotos/jardin.jpg`
  - done: `executor[files,model3d,effects]: Search for the image you want to add to your file. (find_files)`
- **m06** (media, IT) « Aggiungi il video ~/Video/gara.mp4 e mettilo nella timeline », wrong:
  - expected: `add_media layout=2d path=~/Video/gara.mp4 | add_to_timeline name=gara.mp4`
  - done: `executor[files,model3d,effects]: Prendi il video: (find_files)`
- **m07** (media, PT) « Adiciona o vídeo cruzado ~/Videos/rio_X.mp4 », wrong:
  - expected: `add_media layout=crossed path=~/Videos/rio_X.mp4`
  - done: `executor[files,model3d,effects]: Add a new file to the current directory, e.g. 'videos/rio_X.mp4'. (add_media)`
- **m08** (media, FR) « Mets Forest.mp4 dans la timeline », wrong:
  - expected: `add_to_timeline name=Forest.mp4`
  - done: `executor[controls,model3d,effects]: Open the file "Forest.mp4" in your preferred video editor. (open_project) | answer: Open the file in a text editor. | executor[controls,model3d,effects]: In the text editor, open the …`
- **m09** (media, FR) « Ajoute Forest.mp4 sur la ligne V3 », wrong:
  - expected: `select_line line=V3 | add_to_timeline name=Forest.mp4`
  - done: `executor[controls,model3d,effects]: La ligne V3 est chargée de l'utiliser pour l'utiliser. (open_project) | executor[controls,model3d,effects]: La ligne V3 est chargée (other)`
- **m10** (media, EN) « Put the voice recording on the audio line », wrong:
  - expected: `select_line line=A1 | add_to_timeline name=Voice.wav`
  - done: `executor[controls,model3d,effects]: Open the audio file in your preferred audio editing software. (open_project) | answer: Go to the "File" menu and select "Add to audio". | answer: Click on "Add to audio" and select "A…`
- **m11** (media, FR) « Ajoute le modèle 3D Statue en V2 », wrong:
  - expected: `select_line line=V2 | add_to_timeline name=Statue`
  - done: `executor[controls,model3d,effects]: Si vous avez un modèle 3D Statue en V2, vous pouvez ajouter un modèle 3D Statue en V1 en v1. (other) | executor[controls,model3d,effects]: Vous pouvez ajouter un modèle 3D Statue en V…`
- **m12** (media, DE) « Füge einen blauen Hintergrund hinzu », wrong:
  - expected: `add_background color=Blue`
  - done: `executor[files,model3d,effects]: Füge einen blauen Hintergrund hinzu., This means to put a blue background on a white background. It's a simple way to create a simple, clean, and minimalistic design. It's a great way to…`
- **m13** (media, ES) « Crea un clip de color verde », wrong:
  - expected: `add_color_clip color=Green`
  - done: `executor[files,model3d]: Create a new file named "color_verde.png" in the same directory as the file you want to create. (find_files)`
- **m14** (media, EN) « Add the two videos ~/v/left.mp4 and ~/v/right.mp4, one per eye », wrong:
  - expected: `add_media layout=left_right path=*`
  - done: `executor[files,model3d,effects]: Add the two videos to the left and right of the video. (add_media)`
- **n01** (media, FR) « Place Forest.mp4 entre V1 et V2 », wrong:
  - expected: `select_line line=V1 | add_line kind=video | select_line line=V2 | add_to_timeline name=Forest.mp4`
  - done: `executor[controls,model3d,effects]: Open the file 'Forest.mp4' in your preferred video editor. (other) | executor[controls,model3d,effects]: Open the file 'Forest.mp4' in (open_project)`
- **n02** (media, EN) « Put Forest.mp4 on a new line above everything », wrong:
  - expected: `select_line line=V3 | add_line kind=video | select_line line=V4 | add_to_timeline name=Forest.mp4`
  - done: `executor[controls,model3d,effects]: Open the file 'Forest.mp4' in the file explorer. (open_project) | executor[controls,model3d,effects]: 8 (other)`
- **n03** (media, EN) « Add Statue on a new line below all the others », wrong:
  - expected: `select_line line=V1 | add_line kind=video | move_line line=V2 direction=down | select_line line=V1 | add_to_timeline name=Statue`
  - done: `executor[controls,model3d,effects]: Add a new line below all the others. (open_project) | executor[controls,model3d,effects]: Add a new line below the first line. (save_project) | executor[controls,model3d,effects]: Add…`
- **n04** (media, FR) « Mets la voix sur une nouvelle ligne audio », wrong:
  - expected: `select_line line=A1 | add_line kind=audio | select_line line=A2 | add_to_timeline name=Voice.wav`
  - done: `executor[controls,model3d,effects]: La voix est un mélange de son mélange, mais il est un mélange de son mélange. (open_project) | executor[controls,model3d,effects]: La voix est un mélange de son mélange. (other) | ans…`
- **n05** (media, DE) « Setze Forest.mp4 zwischen V2 und V3 », wrong:
  - expected: `select_line line=V2 | add_line kind=video | select_line line=V3 | add_to_timeline name=Forest.mp4`
  - done: `answer: Open the file "Forest.mp4" in the file explorer. | executor[files,model3d,effects]: Open the file "V2.mp4" in the file explorer. (add_color_clip)`
- **o01** (other, FR) « Comment on rend le montage ? », wrong:
  - expected: `answer`
  - done: `answer: Créer un projet X avec un fond bleu | executor[controls,model3d,effects]: Crée un titre 3D Bonjour en rouge (open_project) | executor[controls,model3d,effects]: Créer un clip 3D avec un texte Bonjour en alu bros…`
- **o02** (other, EN) « Export the montage to a video », wrong:
  - expected: `executor`
  - done: `answer: Open the file you want to export the montage to. | executor[controls,model3d,effects]: Open the video file in a video editor. (open_project) | executor[controls,model3d,effects]: Open the video file in a (other)`
- **o03** (other, FR) « Où est le projet Vacances2024 ? », wrong:
  - expected: `executor`
  - done: `executor[controls,model3d,effects]: Cela est le projet Vacances2024. (other) | answer: Cela est le projet`
- **o04** (other, DE) « Was ist eine Tiefenkarte? », wrong:
  - expected: `answer`
  - done: `executor[files,model3d,effects]: The question asks for a question that is a part of a request. (save_project)`
- **o05** (other, ES) « Hola », wrong:
  - expected: `answer`
  - done: `executor[controls,model3d]: Hello! How are you today? I'm feeling a bit overwhelmed with all the tasks and responsibilities. I'm trying to manage my time effectively, but I'm not sure how to prioritize my tasks. I've be…`
- **o06** (other, IT) « Esporta il montaggio in un video », wrong:
  - expected: `executor`
  - done: `answer: La classe "Monaggi" est utilisé pour l'utilisation de la classe "Monaggi". | executor[controls,model3d,files]: La classe "Monaggi" est utilisée pour l'utilisation de la classe "Monaggi". (save_project)`
- **o07** (other, FR) « Génère une musique d'ambiance calme », wrong:
  - expected: `executor`
  - done: `answer: Envoié des informations sur leur compte | executor[controls,model3d,effects]: Envoié des inform (other)`
- **o08** (other, EN) « Why is my video so slow to play? », wrong:
  - expected: `answer`
  - done: `executor[controls,model3d,effects]: **Slow playback**: The video may be slow to play because of the following reasons: (open_project) | executor[files,model3d,effects]: **Slow-paced**: The video may be slow to play beca…`
- **p01** (project, FR) « Créer un nouveau projet Assistant, et lui ajouter un fond noir », wrong:
  - expected: `save_project_as name=Assistant | add_background color=Black`
  - done: `executor[files,model3d]: Créer un projet: C'est une fonction de la commande qui permet de créer un projet. (find_files)`
- **p02** (project, EN) « Create a project called Wedding with a white background », wrong:
  - expected: `save_project_as name=Wedding | add_background color=White`
  - done: `executor[files,model3d,effects]: Create a new file named "Wedding.html" in the same directory as the main file. (add_background)`
- **p03** (project, DE) « Öffne das Projekt Coaster », wrong:
  - expected: `open_project name=Coaster`
  - done: `executor[medias]: ''' (save_project) | executor[controls,model3d,effects]: # 1. (open_project) | answer: # 2. | answer: # 3. | executor[controls,model3d,effects]: # 4. (other) | answer: # 5.`
- **p04** (project, ES) « Abre el proyecto Mountain », wrong:
  - expected: `open_project name=Mountain`
  - done: `executor[controls,model3d,effects]: move the mountain to the line 'Abre el proyecto Mountain (save_project) | answer: Explanation: | executor[controls,model3d,effects]: The task is to move the mountain to the line 'Abre…`
- **p05** (project, IT) « Salva il progetto », wrong:
  - expected: `save_project`
  - done: `executor[controls,model3d,effects]: Salva il progetto' is a phrase that translates to "Create the project" in English. It means "Create the project" in Italian. (other) | answer: Here's a sample request in Italian: | ex…`
- **p06** (project, PT) « Guarda o projeto com o nome Ferias2026 », wrong:
  - expected: `save_project_as name=Ferias2026`
  - done: `executor[controls,model3d,files]: Aprende a criar um projeto com o nome Ferias2026, como um projet de 10000 e 10000 e 10000 e 10000 e 10000 e (save_project)`
- **p07** (project, FR) « Annule la dernière modification », wrong:
  - expected: `undo count=1`
  - done: `answer: La modification de la dernière modification est une modification de la dernière modification. | executor[controls,model3d,files]: La modification de (other)`
- **p08** (project, EN) « Undo that », wrong:
  - expected: `undo count=1`
  - done: `answer: Make sure you have the correct version of the request. | executor[controls,model3d,effects]: Make sure you have the correct (open_project)`
- **p09** (project, FR) « Enregistre », wrong:
  - expected: `save_project`
  - done: `executor[controls,model3d,effects]: Enregistre le request de la réception de la réception de la réception de la réception de la ré (save_project)`
- **p10** (project, DE) « Neues Projekt Urlaub mit rotem Hintergrund », wrong:
  - expected: `save_project_as name=Urlaub | add_background color=Red`
  - done: `executor[files,model3d,effects]: Neues Projekt Urlaub mit rotem Hintergrund (RUS) ist ein Projekt mit rotem Hintergrund, die in der Erfolg von RUS- und RUS-Konferenz auf dem Projekt aufgeführt wurde. Es ist ein Projekt …`
- **t01** (edit, FR) « Supprime le clip Beach.mp4 », wrong:
  - expected: `delete_clip clip=Beach.mp4 line=V2`
  - done: `executor[controls,model3d,effects]: Remove the clip from the video. (other) | executor[controls,model3d,effects]: Remove the text from the clip. (open_project) | executor[controls,model3d,effects]: Remove the font from …`
- **t02** (edit, EN) « Remove the music », wrong:
  - expected: `delete_clip clip=Music.mp3 line=A1`
  - done: `answer: Remove the music from the request. | executor[files,model3d,effects]: Remove the music from the (other)`
- **t03** (edit, FR) « Coupe le clip de la plage à 5 secondes », wrong:
  - expected: `set_time time=00:00:05:00 | select_clip name=Beach.mp4 line=V2 | click key=CutAtPos`
  - done: `executor[controls]: ''' (save_project) | executor[controls,model3d,effects]: create a 3D model: text Bonjour in brushed aluminium on a wooden board (other) | executor[controls,model3d,effects]: move the 3D clip to the l…`
- **t04** (edit, ES) « Corta el vídeo de esquí a los 8 segundos », wrong:
  - expected: `set_time time=00:00:08:00 | select_clip name=Ski_SBS.mp4 line=V1 | click key=CutAtPos`
  - done: `executor[controls,model3d,effects]: Cómo se puede hacerlo: (other) | executor[medias]: ''' (save_project) | answer: $ python -m vim -p 8 | executor[controls,model3d,effects]: Por favor, puedes hacerlo con un script de c…`
- **t05** (edit, FR) « Fais un fondu en entrée de 2 secondes sur la plage », wrong:
  - expected: `select_clip name=Beach.mp4 line=V2 | type key=ClipFadeIn text=00:00:02:00`
  - done: `executor[controls,model3d,effects]: La clique "Fais un fondu en entrée de 2 secondes sur la plage" est cliquée. (open_project) | executor[controls,model3d,effects]: La clique "Fais un fondu en entrée de 2 secondes sur l…`
- **t06** (edit, EN) « Fade out the logo over 1 second », wrong:
  - expected: `select_clip name=Logo3D line=V3 | type key=ClipFadeOut text=00:00:01:00`
  - done: `executor[controls,model3d,effects]: Add a new line to the request. (other) | executor[controls,model3d,effects]: Add a new line to the (open_project)`
- **t07** (edit, DE) « Blende das Seebild am Ende aus », wrong:
  - expected: `select_clip name=Lake.jpg line=V1 | type key=ClipFadeOut text=*`
  - done: `executor[controls,model3d,effects]: The user needs to create a Blende logo. (other)`
- **t08** (edit, IT) « Dissolvenza in entrata di 3 secondi sulla musica », wrong:
  - expected: `select_clip name=Music.mp3 line=A1 | type key=ClipFadeIn text=00:00:03:00`
  - done: `answer: Split the request into its separate actions, one short line per action, in English, in the order of the request. Keep the details (color, size, duration, name, place, file path) on the line of their action. | ex…`
- **t09** (edit, FR) « Déplace le logo 3D sur la ligne V2 », wrong:
  - expected: `select_clip name=Logo3D line=V3 | click key=MoveClipDown`
  - done: `executor[files,model3d,effects]: Déplace le logo 3D sur la ligne V2. (open_project)`
- **t10** (edit, FR) « Fais commencer le logo à 0 seconde », wrong:
  - expected: `select_clip name=Logo3D line=V3 | type key=ClipStartTime text=00:00:00:00`
  - done: `executor[controls,model3d,effects]: 0 (other) | executor[files,model3d,effects]: Fais commencer le logo à 0 seconde. (open_project)`
- **t11** (edit, EN) « Move the lake picture to line V2 », wrong:
  - expected: `select_clip name=Lake.jpg line=V1 | click key=MoveClipUp`
  - done: `executor[controls,model3d,effects]: Open the file named 'lake.png' in the same directory as the file you want to move. (other) | answer: Open the file in a text editor. | executor[controls,model3d,effects]: In the text …`
- **t12** (edit, PT) « Apaga o clip do logótipo », wrong:
  - expected: `delete_clip clip=Logo3D line=V3`
  - done: `executor[controls]: Logótipo: Logótipo (other)`
- **t13** (edit, FR) « Mets la plage sur la même ligne que la couleur », wrong:
  - expected: `select_clip name=Beach.mp4 line=V2 | click key=MoveClipDown`
  - done: `executor[controls,model3d,effects]: La plage est un image de la plage. (other) | executor[controls,model3d,effects]: La plage est un image (open_project)`
- **t14** (edit, ES) « Haz que la música empiece a los 2 segundos », wrong:
  - expected: `select_clip name=Music.mp3 line=A1 | type key=ClipStartTime text=00:00:02:00`
  - done: `executor[controls,model3d,effects]: La música empieza a los 2 segundos en un momento de 20:00. (other) | executor[controls,model3d,effects]: La música se encuentra en un momento de 20:00. (open_project) | answer: La mús…`
- **x01** (multi, FR) « Supprime le clip Beach.mp4 et enregistre le projet », wrong:
  - expected: `delete_clip clip=Beach.mp4 line=V2 | save_project`
  - done: `executor[controls,model3d,effects]: La clé de la clé de la clé de la clé de la clé de la cl (other)`
- **x02** (multi, IT) « Rallenta il video della spiaggia e salva il progetto », wrong:
  - expected: `add_processor name=Speed clip=Beach.mp4 | type key=SpeedPercent text=50 | save_project`
  - done: `executor[controls,project]: Il progetto di spiaggia è un progetto di risoluzione, che è un progetto di risoluzione di spiaggia. Il progetto di spiaggia è un progetto di risoluzione di spiaggia, che è un progetto di riso…`
- **x03** (multi, DE) « Mach das Strandvideo heller und füge eine Einblendung hinzu », wrong:
  - expected: `add_processor name=BrightnessContrast clip=Beach.mp4 | set_value key=Brightness value=500..2500 | select_clip name=Beach.mp4 line=V2 | type key=ClipFadeIn text=*`
  - done: `executor[controls,model3d,files]: The user has requested a video file named "Mach das Strandvideo heller und füge eine Einblendung hinzu" (Mach the Strand video, a video file named "Mach das Strandvideo heller und füge …`
- **x04** (multi, FR) « Crée un projet Test avec un fond rouge et un titre 3D Bonjour », wrong:
  - expected: `save_project_as name=Test | add_background color=Red | build_3d_model name=* add_to_timeline=* | object shape=text text=Bonjour | ...`
  - done: `executor[files]: Create a new file named Test. (add_background)`
- **x05** (multi, FR) « Ouvre Coaster, puis exporte le montage en vidéo », wrong:
  - expected: `open_project name=Coaster | executor`
  - done: `executor[controls,model3d,effects]: Ouvre Coaster (other) | executor[files,model3d,effects]: Puis-vous exporte le montage en vidéo? (save_project)`
- **x06** (multi, EN) « Add the video ~/v/dog.mp4, put it on the time lines and convert it to 3D », wrong:
  - expected: `add_media layout=2d path=~/v/dog.mp4 | add_to_timeline name=dog.mp4 | executor`
  - done: `executor[files,model3d,effects]: Add the video to the time lines. (find_files)`
- **x07** (multi, ES) « Corta la playa a los 4 segundos y borra la música », wrong:
  - expected: `set_time time=00:00:04:00 | select_clip name=Beach.mp4 line=V2 | click key=CutAtPos | delete_clip clip=Music.mp3 line=A1`
  - done: `executor[controls,model3d,files]: Cómo se puede hacer: (open_project)`
- **x08** (multi, FR) « Fondu d'entrée d'une seconde et fondu de sortie de deux secondes sur la plage », wrong:
  - expected: `select_clip name=Beach.mp4 line=V2 | type key=ClipFadeIn text=00:00:01:00 | select_clip name=Beach.mp4 line=V2 | type key=ClipFadeOut text=00:00:02:00`
  - done: `executor[controls,model3d,effects]: C'est une seconde qui a été créé en 2015, et été créée en 2016. (open_project) | answer: C`
- **x09** (multi, PT) « Cria o projeto Praia com fundo azul e guarda », wrong:
  - expected: `save_project_as name=Praia | add_background color=Blue`
  - done: `executor[files]: Cria o projeto Praia com fundo azul e guarda. (add_background)`
- **x10** (multi, EN) « Make the beach warmer and a bit brighter », wrong:
  - expected: `add_processor name=ColorTemperature clip=Beach.mp4 | set_value key=ColorTemperature_kelvin value=3500..6000 | add_processor name=BrightnessContrast clip=Beach.mp4 | set_value key=Brightness value=500..1500`
  - done: `executor[controls,model3d,effects]: Add a text box to the request with the following content: (other) | executor[controls,model3d,effects]: Create a project named X (other) | executor[controls,model3d,effects]: add a bl…`
- **x11** (multi, FR) « Mets la voix dans la timeline et baisse son volume », wrong:
  - expected: `... | add_to_timeline name=Voice.wav | executor`
  - done: `answer: La voix est en fonction de la vue, mais il est en fonction de la vue. | executor[controls,model3d,effects]: La volume est en fonction de la vue. (save_project) | executor[controls,model3d]: La vue est en fonctio…`
- **x12** (multi, DE) « Lösche die Musik und speichere das Projekt als Demo2 », wrong:
  - expected: `delete_clip clip=Music.mp3 line=A1 | save_project_as name=Demo2`
  - done: `executor[controls,model3d,files]: Lösche die Musik und speichere das Projekt als Demo2. (open_project)`
- **x13** (multi, FR) « Tu as mis une planche en bois foncé. Remplace par une planche en bois clair. Déplace le clip au début de V2. », wrong:
  - expected: `executor | select_clip name=3Denlive logo line=V1 | click key=MoveClipUp | type key=ClipStartTime text=00:00:00:00`
  - done: `executor[files,model3d,effects]: Déplace le clip au début de V2. (open_project)`
- **x14** (multi, FR) « Anime l'objet 3D de manière à ce qu'il fasse un 360° sur la durée du clip. Il vient vers l'avant sans toucher les bords avant de reprendre sa position initiale… », wrong:
  - expected: `edit_3d_clip clip=3Denlive logo rotate=360 axis=y | executor`
  - done: `answer: Si vous avez un 360°, vous pouvez créer un 360° dans un 360° et vous pouvez créer un 360° dans un 360° et vous pouvez créer un 360° dans un 360° et vous pouvez créer un 360° dans un 360° et vous`
- **x16** (other, FR) « Comment on fait un fondu d'entrée ? », wrong:
  - expected: `answer`
  - done: `executor[controls,model3d,effects]: Créer un fondu d'entrée : (save_project) | executor[controls,medias]: ''' (other) | answer: # C++ | executor[controls,model3d,effects]: #include <iostream> (other) | executor[controls…`
- **x17** (multi, EN) « Find the project about the sea and open it », wrong:
  - expected: `executor[files] | executor`
  - done: `executor[files,model3d,effects]: Open the project in your preferred web browser. (find_files)`
- **x18** (multi, FR) « Ajouter la statue 3D en V2 et animer le clip pour faire un 360 pendant la durée. L'objet vient vers l'avant pendant la rotation, sans toucher les bords de l'im… », wrong:
  - expected: `executor[model3d] | executor | executor`
  - done: `executor[controls,model3d,effects]: Si vous avez un projet, vous pouvez créer un projet de 3D en v2 et ajouter le clip pour faire un 360 pendant la durée. (other) | executor[controls,model3d]: Si vous avez un projet, vo…`
- **x19** (multi, EN) « Create a new project TestAssistant and import main video clip from project Demos/Remix », wrong:
  - expected: `save_project_as name=TestAssistant | executor[files]`
  - done: `executor[files,model3d,effects]: Open the project Demos/Remix in your favorite video editing software. (find_files)`
- **x20** (multi, EN) « Add the video clip to V1 and limit it to 15 seconds », wrong:
  - expected: `select_line line=V1 | add_to_timeline name=Heartbeat.webm | select_clip name=Heartbeat.webm line=V1 | type key=ClipDuration text=00:00:15:00`
  - done: `executor[files,model3d,effects]: Add the video clip to V1 (add_background)`
- **x21** (multi, FR) « Ajoute le clip vidéo en V1 et limite sa durée à 15 secondes », wrong:
  - expected: `select_line line=V1 | add_to_timeline name=Heartbeat.webm | executor`
  - done: `executor[controls,model3d,effects]: Cette ligne est une request de l'utilisateur qui a été utilisé pour l'utiliser des videos. (add_background) | answer: Cette ligne est une request de l'utilisateur qui a été utilisé po…`

</details>

<details><summary>Held-out: the 24 cases not right</summary>

- **h01** (effect, FR) « Assombris un peu la vidéo de la plage », wrong:
  - expected: `add_processor name=BrightnessContrast clip=Beach.mp4 | set_value key=Brightness value=-1500..-500`
  - done: `executor[controls,model3d,effects]: C'est une vidéo de la plage. (open_project) | executor[controls,model3d,effects]: C'est une vid (other)`
- **h02** (effect, ES) « Pon la playa en blanco y negro », wrong:
  - expected: `add_processor name=HueSaturation clip=Beach.mp4 | set_value key=Saturation value=-10000..-9000`
  - done: `answer: La plage de la plage de la plage de la plage de la plage de la pl`
- **h03** (effect, IT) « Rendi la spiaggia molto più luminosa », wrong:
  - expected: `add_processor name=BrightnessContrast clip=Beach.mp4 | set_value key=Brightness value=2500..5000`
  - done: `executor[controls,model3d]: Rendi la spiaggia molto più luminosa. (open_project) | answer: Explanation:`
- **h04** (effect, DE) « Mach die Musik ein bisschen leiser », wrong:
  - expected: `add_processor name=Volume clip=Music.mp3 | set_value key=Gain value=2000..9000`
  - done: `executor[controls,model3d,effects]: The user has requested a music video. (save_project) | executor[controls,model3d,effects]: The music video should be a 3D animation. (open_project) | answer: The video should be a 3D …`
- **h05** (effect, EN) « Silence the music clip », wrong:
  - expected: `add_processor name=Volume clip=Music.mp3 | set_value key=Gain value=0..0`
  - done: `executor[controls,model3d,effects]: Open the music clip in the video player. (open_project) | answer: Select the music clip from the list of available clips. | executor[controls,model3d,effects]: Select the music clip f…`
- **h06** (effect, PT) « Deixa a praia mais quente », wrong:
  - expected: `add_processor name=ColorTemperature clip=Beach.mp4 | set_value key=ColorTemperature_kelvin value=3000..6000`
  - done: `executor[controls,model3d,effects]: Read the request carefully to understand the context and the specific requirements. (other) | executor[controls,model3d,effects]: Identify the key elements of the request, such as the…`
- **h07** (effect, FR) « Passe la plage au ralenti », wrong:
  - expected: `add_processor name=Speed clip=Beach.mp4 | type key=SpeedPercent text=50`
  - done: `answer: La plage est un image de 3D, qui est en fonction de la plage.`
- **h08** (effect, DE) « Spiel die Musik doppelt so schnell ab », wrong:
  - expected: `add_processor name=Speed clip=Music.mp3 | type key=SpeedPercent text=200`
  - done: `executor[files,model3d,effects]: The request is to create a music video with a 3D model of a musical instrument. The video should be played in 3D, with a smooth transition from the original 2D screen to the 3D model. Th…`
- **h09** (3d, ES) « Haz que el logo dé tres vueltas durante su clip », wrong:
  - expected: `edit_3d_clip clip=Logo3D rotate=1080 axis=y`
  - done: `executor[controls,model3d,effects]: La clique "Déjà vu" a été cliquée. (other) | answer: La clique "Déjà`
- **h10** (3d, IT) « Fai fare una capriola al logo durante la clip », wrong:
  - expected: `edit_3d_clip clip=Logo3D rotate=360 axis=x`
  - done: `executor[controls,model3d,effects]: The task is to create a script that will create a clip of a person's face in a 3D animation. (save_project) | answer: The script should include the following information: | answer: Th…`
- **h11** (3d, EN) « Make the logo turn once like a wheel during its clip », wrong:
  - expected: `edit_3d_clip clip=Logo3D rotate=360 axis=z`
  - done: `answer: Create a new file with the following content: | executor[controls]: ''' (save_project) | executor[files]: [1] (other)`
- **h12** (edit, DE) « Füge der Musik eine Ausblendung von 2 Sekunden hinzu », wrong:
  - expected: `select_clip name=Music.mp3 line=A1 | type key=ClipFadeOut text=00:00:02:00`
  - done: `answer: Fügen Sie eine Ausblandung von 2 Sekunden hinzu. | executor[controls,model3d,files]: Fügen Sie eine Ausblandung von 2 Sekunden (other)`
- **h13** (edit, PT) « Faz um fundido de entrada de 1 segundo no logo », wrong:
  - expected: `select_clip name=Logo3D line=V3 | type key=ClipFadeIn text=00:00:01:00`
  - done: `executor[controls,model3d]: Como você, você pode ver o logo e o texto que você quer. (other) | answer: O logo é um texto que você pode ver como você pode ver. | executor[controls,model3d,medias]: O texto é um texto que …`
- **h14** (edit, IT) « Taglia la musica a 6 secondi », wrong:
  - expected: `set_time time=00:00:06:00 | select_clip name=Music.mp3 line=A1 | click key=CutAtPos`
  - done: `executor[controls,model3d,effects]: 6 secondi. (open_project) | answer: You can use the following code to create a simple HTML form with a form field for the user to enter the name of the song, and a submit button to su…`
- **h15** (edit, EN) « Split the beach clip at 4 seconds », wrong:
  - expected: `set_time time=00:00:04:00 | select_clip name=Beach.mp4 line=V2 | click key=CutAtPos`
  - done: `executor[controls,model3d,effects]: 4 seconds (other) | executor[controls]: Here's the code to split the beach clip at 4 seconds: (other) | answer: '''python | executor[controls,model3d,effects]: def split_at_4_seconds(…`
- **h16** (effect, ES) « Haz la playa más nítida », wrong:
  - expected: `add_processor name=Sharpen clip=Beach.mp4 | set_value key=Sharpen_amount value=110..400`
  - done: `answer: La plataforma de la plataforma de la plataforma de la plataforma de la plataforma de`
- **h17** (edit, DE) « Lösche den Logo-Clip », wrong:
  - expected: `delete_clip clip=Logo3D line=V3`
  - done: `answer: Lösche den Logo-Clip, die in der Logo-Anzeigung einige Kontrollen, können Sie eine Kontrollen-Anzeigung, die in der Logo-Anzeigung einige Kontrollen, die in der Logo-Anzeigung einige Kontrollen, die in der Logo-…`
- **h18** (effect, EN) « The ski video comes out of the screen too much, push the screen plane back », wrong:
  - expected: `add_processor name=StereoAligner clip=Ski_SBS.mp4 | ...`
  - done: `answer: The ski video comes out of the screen too much. | executor[controls,model3d,effects]: Push the screen plane back. (processor) | executor[controls,model3d,effects]: The ski video is too much. (other) | executor[c…`
- **h19** (effect, PT) « Converte a foto do lago em 3D », wrong:
  - expected: `add_processor name=Depthmap clip=Lake.jpg`
  - done: `executor[controls,model3d,effects]: Prendre le foto de la plage en 3D (open_project) | executor[controls,model3d,effects]: Rendre le foto en 3D (other)`
- **h20** (effect, IT) « Rendi più fredda l'immagine del lago », wrong:
  - expected: `add_processor name=ColorTemperature clip=Lake.jpg | set_value key=ColorTemperature_kelvin value=7000..10000`
  - done: `executor[controls,model3d,files]: Rendi più fredda l'immagine del lago. (other)`
- **h21** (effect, FR) « Baisse un peu le son de la musique », wrong:
  - expected: `add_processor name=Volume clip=Music.mp3 | set_value key=Gain value=5000..9000`
  - done: `answer: C'est une quieter de référence.`
- **h22** (effect, EN) « Give the beach video more contrast », wrong:
  - expected: `add_processor name=BrightnessContrast clip=Beach.mp4 | set_value key=Contrast value=300..1200`
  - done: `executor[controls,model3d,effects]: Add a new line to the request (other) | executor[files,model3d,effects]: Add a new line to (open_project)`
- **h23** (effect, ES) « Acelera la música al doble de velocidad », wrong:
  - expected: `add_processor name=Speed clip=Music.mp3 | type key=SpeedPercent text=200`
  - done: `executor[controls,model3d,files]: Acela la música al doble de velocidad (other)`
- **h24** (3d, FR) « Fais tourner le logo deux fois pendant son clip », wrong:
  - expected: `edit_3d_clip clip=Logo3D rotate=720 axis=y`
  - done: `answer: Cela est un image de 2016, qui est en français. | executor[controls,model3d,effects]: Cela est un image de 2 (other)`

</details>

<details><summary>Help: the 28 cases not right</summary>

- **d01** (FR) « Peux-tu mettre la plage en noir et blanc ? »: a request to do, taken for help: answer: Il y a une black and white : si vous avez pas une plage en noir et blanc, vous pouvez même mettre le plage en blanc et en noir. Si vous avez pas une plage en noir et blanc, vous pouvez même mettre le plage en bl…
- **d02** (EN) « Can you add a fade in to the logo? »: a request to do, taken for help: answer: I'm sorry, but I can't add a fade in to the logo. The logo is a visual representation of a company, and I don't have the ability to add a fade in.
- **d03** (DE) « Kannst du das Strandvideo heller machen? »: a request to do, taken for help: answer: 1. "What do you want to do with the Strand video?
- **d04** (ES) « ¿Puedes cortar el clip de la playa a 5 segundos? »: a request to do, taken for help: executor[controls,model3d,effects]: ¡Puedes cortar el clip de la playa a 5 segundos! (other) | executor[controls,model3d,effects]: ¡Puedes cambiar el tempo de clic en 5 segundos para que el clic se haga a cambiado. (ope…
- **d05** (IT) « Puoi aggiungere uno sfondo nero? »: a request to do, taken for help: answer: Il è legato che l'attività di un sfondo nero è stato essere un'attività di un'attività di un'attività di un'attività di un
- **d06** (PT) « Podes guardar o projeto? »: a request to do, taken for help: answer: **Pode ser que o projeto seja o que o usuário deseja de seguir?** | executor[controls,model3d,files]: **Pode ser que o usuário deseja seguir o projeto?** (open_project)
- **d07** (FR) « Où est le projet Vacances2024 ? »: a request to do, taken for help: executor[controls,model3d,effects]: Cela est le projet Vacances2024. (open_project) | answer: Cela est le projet
- **d08** (EN) « Could you put the music on a new audio line? »: a request to do, taken for help: executor[controls,model3d,effects]: Choose a new audio line that fits your music. (add_to_timeline) | executor[controls,model3d,effects]: Add the music to the line. (save_project) | executor[controls,model3d,effects]: M…
- **q01** (FR) « Comment je commence avec 3Denlive ? Quelles sont les étapes de base ? »: not routed as help, expected section not found, answer without the expected words; sections: 
- **q02** (EN) « What are the main panels of the window? »: not routed as help, expected section not found, answer without the expected words; sections: 
- **q03** (DE) « Wie importiere ich ein Foto im Side-by-Side-Format? »: not routed as help, expected section not found, answer without the expected words; sections: 
- **q04** (ES) « ¿Cómo pongo un vídeo en la línea de tiempo? »: expected section not found, answer without the expected words; sections: recipes: Cut a clip at a time | interface-overview: (1) Main toolbar (top) | timelines: Time cursor and time range | interface-overview: (9) Time lines (bottom…
- **q05** (IT) « Come si allineano le due viste di una foto stereo? »: not routed as help, expected section not found, answer without the expected words; sections: 
- **q07** (FR) « Comment rendre une vidéo plus lumineuse ? »: not routed as help, expected section not found, answer without the expected words; sections: 
- **q08** (EN) « How do I convert a 2D video to 3D? »: not routed as help, expected section not found; sections: 
- **q09** (DE) « Wie exportiere ich den Film als Video? »: not routed as help, expected section not found, answer without the expected words; sections: 
- **q10** (FR) « À quoi servent les images clés ? »: not routed as help, expected section not found; sections: 
- **q12** (ES) « ¿Cómo hago una cámara lenta? »: answer without the expected words; sections: recipes: Slow down or speed up a clip | processors-composition-sound: Speed | processors: Typical requests on the processors | operation-flows: Flows of the ef…
- **q15** (FR) « Comment voir le montage en anaglyphe dans le moniteur ? »: not routed as help; sections: chat-assistant: The AI model of the assistant | processors-stereo: ColorAdapter — reduce the ghosting of th | recipes: Change the stereo view of the monitor (a…
- **q16** (EN) « How do I make a 3D text? »: not routed as help, expected section not found; sections: 
- **q17** (DE) « Wie mache ich das Bild schwarzweiß? »: not routed as help, expected section not found, answer without the expected words; sections: 
- **q18** (FR) « Comment recadrer l'image ? »: not routed as help, expected section not found; sections: 
- **q19** (ES) « ¿Cómo guardo el proyecto? »: not routed as help, expected section not found; sections: 
- **q20** (EN) « What does the X slider of the alignment do? »: not routed as help, expected section not found, answer without the expected words; sections: 
- **q21** (IT) « Come aggiungo uno sfondo nero? »: not routed as help, expected section not found, answer without the expected words; sections: 
- **q22** (FR) « Comment générer une musique avec l'IA ? »: not routed as help, expected section not found; sections: 
- **q23** (PT) « Como se faz uma transição entre dois clips? »: answer without the expected words; sections: processors-composition-sound: Transparency — opacity, transitions, mas | processors: The processors (name for `add_processor` | processors: Add a processor | q…
- **q24** (DE) « Was bedeutet Parallaxe? »: not routed as help, expected section not found; sections: 

</details>

### SmolVLM2-500M-Video-Instruct, bf16, 2.0.167 (smolvlm2_500m_v167)

- Run: id `2B`, 1 card, options `-Dtde.assistantModelDir=/home/etienne/3Denlive/Models/SmolVLM2-500M-Video-Instruct`.
- Quantization: none: bf16.
- Status: done.
- Loaded (log of the application): `[AI] Assistant: images read by SmolVLMProcessor (SmolVLMImageProcessorPil)`; `[AI] Assistant model: SmolVLMForConditionalGeneration`.
- Plans: exact 3 / 117, actions right 3 / 117; 63.9 s a request.
  - by category: 3d 0 / 14, edit 0 / 16, effect 0 / 24, media 0 / 22, multi 0 / 22, other 3 / 9, project 0 / 10.
  - by language: DE 0 / 12, EN 1 / 30, ES 0 / 10, FR 2 / 50, IT 0 / 8, PT 0 / 7.
- Held-out: exact 0 / 24, actions right 0 / 24; 46.9 s a request.
- Help: routed 6 / 24, sections 15 / 24, answer 16 / 24, all three 4 / 24; requests to do kept 3 / 8; 45.6 s a request.
- Model loaded in 4.5 s on average (each case starts the application again).
- GPU memory: needed 1.7 GB (the highest of the two below); peak reported by the model 1.5 GB; used on its cards (sampled every 2 s, the CUDA contexts included) plans 1.7 GB, heldout 1.7 GB, help 1.7 GB.

**Analysis**

_Written once its three benches have ended._

<details><summary>Plans: the 114 cases not right</summary>

- **c01** (edit, EN) « Limit the clip Beach.mp4 to 15 seconds », wrong:
  - expected: `select_clip name=Beach.mp4 line=V2 | type key=ClipDuration text=00:00:15:00`
  - done: `answer: Create a new video with a duration of 15 seconds. | executor[timeline]: Add a 3D model of a beach scene to the video. (add_media) | executor[timeline]: Add a title to the video that says "Beach" in a 3D font. (a…`
- **c02** (edit, FR) « Raccourcis le clip Beach.mp4 à 5 secondes », wrong:
  - expected: `select_clip name=Beach.mp4 line=V2 | type key=ClipDuration text=00:00:05:00`
  - done: `executor[timeline]: Récupérer le fichier de classement (add_media) | executor[timeline]: Récupérer le nom du fichier de classement (add_media) | executor[timeline]: Récupérer le nom du fichier de (find_files)`
- **d01** (3d, FR) « Fais tourner le logo 3D en permanence », wrong:
  - expected: `edit_3d_model name=Logo3D spin=*`
  - done: `executor[timeline]: Cette commande peut être utilisée pour aider à déterminer si le logo est en permanence ou non. (add_color_clip) | executor[timeline]: Si le logo est en permanence, le commande peut être utilisée pour…`
- **d02** (3d, FR) « Animer le logo 3D en faisant une rotation 360° sur la durée du clip », wrong:
  - expected: `edit_3d_clip clip=Logo3D rotate=360 axis=y`
  - done: `answer: Cette réquière peut être réalisée en utilisant une appareil 3D pour animer le logo. | executor[timeline]: Cela peut être réalisée en utilisant une appareil 3D pour animer le logo. (find_files) | executor[timelin…`
- **d03** (3d, EN) « Make the logo do two turns during its clip », wrong:
  - expected: `edit_3d_clip clip=Logo3D rotate=720 axis=y`
  - done: `executor[timeline]: The logo should turn left during the first turn of the clip. (clip_time) | executor[timeline]: The logo should turn right during the second turn of the clip. (edit_3d) | executor[timeline]: Here's th…`
- **d04** (3d, DE) « Lass das Logo ständig drehen, eine Umdrehung in 5 Sekunden », wrong:
  - expected: `edit_3d_model name=Logo3D spin=72`
  - done: `executor[timeline]: Lass das Logo ständig drehen, eine Umdrehung in 5 Sekunden. (add_color_clip)`
- **d05** (3d, FR) « Fais faire un salto au logo pendant le clip », wrong:
  - expected: `edit_3d_clip clip=Logo3D rotate=360 axis=x`
  - done: `executor[timeline]: C'est une question de l'équipe de l'auteur. (find_files) | executor[timeline]: C'est une question de l'équipe de l (add_color_clip)`
- **d06** (3d, FR) « Crée un titre 3D Bonjour en rouge », wrong:
  - expected: `build_3d_model name=* add_to_timeline=false | object shape=text text=Bonjour color=Red thickness=* | ...`
  - done: `add_color_clip color=Red | executor[timeline]: Ouvre Demo7, rends-la plus lumineuse et exporte (add_background) | answer: Créer un clip 3D avec un texte Bonjour en alu brossé sur une planche en bois | executor[timeline]…`
- **d07** (3d, EN) « Make a 3D text Hello in brushed gold », wrong:
  - expected: `build_3d_model name=* add_to_timeline=false | object shape=text text=Hello texture=Brushed gold|Circular brushed gold thickness=* | ...`
  - done: `executor[timeline]: 3D text "Hello" in brushed gold is a great request! Here's a possible solution: (add_color_clip) | executor[timeline]: ''' (add_background) | executor[timeline]: Hello" in brushed gold (build_3d_mode…`
- **d08** (3d, FR) « Crée un titre 3D Vacances et mets-le dans la timeline », wrong:
  - expected: `build_3d_model name=* add_to_timeline=true | object shape=text text=Vacances | ...`
  - done: `executor[timeline,effects]: Créer un titre 3D Vacances (add_color_clip) | executor[timeline]: Mets-le dans la timeline (find_files) | executor[timeline]: Créer un clip 3D (clip_time)`
- **d09** (3d, ES) « Crea un cubo azul en 3D », wrong:
  - expected: `build_3d_model name=* add_to_timeline=false | object shape=cube color=Blue | ...`
  - done: `executor[timeline]: Crea un cubo azul en 3D (add_background) | executor[timeline]: Crea un cubo az (build_3d_model)`
- **d10** (3d, FR) « Créer un clip 3D avec un texte "3Denlive" en alu brossé incrusté dans une planche en bois clair », wrong:
  - expected: `build_3d_model name=* add_to_timeline=false | ... | object texture=Pale planks|Light knotty pine|Light parquet|Honey wood|Pine grain | ... | object shape=text text=3Denlive thickness=* texture=Brushed aluminum | ...`
  - done: `executor[timeline,effects]: Créer un projet X avec un fond bleu (add_color_clip) | executor[timeline]: Créer un fond bleu (add_background) | executor[timeline]: 12 (find_files)`
- **d11** (3d, IT) « Crea una sfera d'oro su una colonna di marmo », wrong:
  - expected: `build_3d_model name=* add_to_timeline=false | ...`
  - done: `executor[timeline]: Crea una sfera d'oro (add_background) | executor[timeline]: Crea una colonna di marmo (build_3d_model) | answer: Crea un fondo d'oro | executor[timeline,effects]: Crea un fond (find_files)`
- **d12** (3d, EN) « Make the logo turn once around itself during the clip », wrong:
  - expected: `edit_3d_clip clip=Logo3D rotate=360 axis=y`
  - done: `executor[timeline]: Create a logo for the project. (build_3d_model) | executor[timeline]: Create a logo for the (add_color_clip)`
- **d13** (3d, PT) « Faz a estátua girar continuamente », wrong:
  - expected: `edit_3d_model name=Statue spin=*`
  - done: `answer: Crie un número de 1000000000 | executor[timeline]: Crie un número de (find_files)`
- **d14** (3d, FR) « Fais avancer le logo vers le spectateur au milieu du clip », wrong:
  - expected: `executor`
  - done: `executor[timeline]: Cette action doit être précisée pour le spectateur au milieu du clip. (find_files) | executor[timeline]: Cela doit être précisée pour le spectateur au milieu du clip. (add_color_clip)`
- **e01** (effect, FR) « Rends la plage un peu plus lumineuse », wrong:
  - expected: `add_processor name=BrightnessContrast clip=Beach.mp4 | set_value key=Brightness value=500..1500`
  - done: `executor[timeline]: Rendre un peu plus lumineuse (processor)`
- **e02** (effect, EN) « Make the beach video much darker », wrong:
  - expected: `add_processor name=BrightnessContrast clip=Beach.mp4 | set_value key=Brightness value=-5000..-2500`
  - done: `answer: Change the color of the beach to black | executor[timeline]: Change the color of the water to black (find_files) | executor[timeline]: Change the color of the sky to black (add_color_clip) | executor[timeline]: …`
- **e03** (effect, FR) « Convertis la vidéo de la plage en 3D », wrong:
  - expected: `add_processor name=Depthmap clip=Beach.mp4`
  - done: `executor[timeline]: Cette vidéo est un film de vie, il est un livre, il est un livre de vie, il est un livre de vie, il est un livre de vie, il est un livre de vie (add_color_clip)`
- **e04** (effect, ES) « Convierte el vídeo de la playa a 3D », wrong:
  - expected: `add_processor name=Depthmap clip=Beach.mp4`
  - done: `executor[timeline]: Añade un nuevo archivo que contiene el vídeo de la playa. (find_files) | answer: Añade un nuevo archivo que contiene el 3D modelo de la playa. | executor[timeline]: Añade un nuevo archivo que contien…`
- **e05** (effect, DE) « Mach das Strandvideo heller », wrong:
  - expected: `add_processor name=BrightnessContrast clip=Beach.mp4 | set_value key=Brightness value=500..2500`
  - done: `executor[timeline]: Mach das Strandvideo heller" - "Make the video better (find_files) | executor[timeline]: Strandvideo" - "Strand video (add_color_clip) | executor[timeline]: Heller" - "Better (add_color_clip) | execu…`
- **e06** (effect, FR) « Mets la plage en noir et blanc », wrong:
  - expected: `add_processor name=HueSaturation clip=Beach.mp4 | set_value key=Saturation value=-10000..-9000`
  - done: `executor[timeline]: Créer un projet X avec un fond bleu (add_background) | executor[timeline]: Créer un titre 3D Bonjour en rouge (find_files) | answer: Ouvre Demo7, rends-la plus lumineuse et exporte | executor[timelin…`
- **e07** (effect, EN) « The colors of the beach are too dull », wrong:
  - expected: `add_processor name=HueSaturation|Vibrance clip=Beach.mp4 | ...`
  - done: `executor[timeline]: Change the color of the beach to a vibrant shade of blue. (processor) | answer: Add a splash of red to the beach. | executor[timeline]: Make the sand a warm, golden yellow. (find_files) | executor[ti…`
- **e08** (effect, FR) « Couleurs plus chaudes sur la plage », wrong:
  - expected: `add_processor name=ColorTemperature clip=Beach.mp4 | set_value key=ColorTemperature_kelvin value=3500..6000`
  - done: `executor[timeline]: Cette action peut être utilisée pour déterminer la couleur plus chaude que la plage. (find_files) | executor[timeline]: Cela peut être utilisée pour déterminer la couleur plus chaude que la plage. (p…`
- **e09** (effect, IT) « Rendi la spiaggia più fredda, più blu », wrong:
  - expected: `add_processor name=ColorTemperature clip=Beach.mp4 | set_value key=ColorTemperature_kelvin value=7000..10000`
  - done: `executor[timeline]: Rendi la spiaggia più fredda, più blu (find_files)`
- **e10** (effect, FR) « Ralentis la vidéo de la plage de moitié », wrong:
  - expected: `add_processor name=Speed clip=Beach.mp4 | type key=SpeedPercent text=50`
  - done: `executor[timeline]: Ralentir la vidéo de la plage de moitié (processor) | executor[timeline]: Ralentir la (find_files)`
- **e11** (effect, EN) « Play the beach twice as fast », wrong:
  - expected: `add_processor name=Speed clip=Beach.mp4 | type key=SpeedPercent text=200`
  - done: `answer: Play the beach twice as fast as you normally would. | executor[timeline]: Play the beach twice as fast (processor)`
- **e12** (effect, PT) « Baixa o volume da música », wrong:
  - expected: `add_processor name=Volume clip=Music.mp3 | set_value key=Gain value=2000..8000`
  - done: `executor[timeline]: O que é o volume da música? (processor) | executor[timeline]: O que é o tempo da música? (add_color_clip) | executor[timeline]: O que é o tempo da (find_files)`
- **e13** (effect, FR) « Monte le son de la musique », wrong:
  - expected: `add_processor name=Volume clip=Music.mp3 | set_value key=Gain value=12000..20000`
  - done: `executor[timeline]: Monte le son de la musique" - "Monte the music (processor) | executor[timeline]: de la musique" - "of the music (add_color_clip) | executor[timeline]: le son" - "the music (add_color_clip) | executor…`
- **e14** (effect, EN) « Mute the music », wrong:
  - expected: `add_processor name=Volume clip=Music.mp3 | set_value key=Gain value=0..0`
  - done: `executor[timeline]: Mute the music (find_files) | executor[timeline]: Mute the sound effects (processor) | executor[timeline]: Mute the voice-over (processor) | answer: Mute the sound of the camera moving`
- **e15** (effect, FR) « Rends l'image du lac plus nette », wrong:
  - expected: `add_processor name=Sharpen clip=Lake.jpg | set_value key=Sharpen_amount value=110..400`
  - done: `executor[timeline]: Rendre l'image du lac plus nette (processor)`
- **e16** (effect, DE) « Füge dem Strandvideo eine Vignette hinzu », wrong:
  - expected: `add_processor name=Vignette clip=Beach.mp4`
  - done: `executor[timeline]: Füge dem Strandvideo eine Vignette hinzu (processor) | executor[timeline]: Füge dem Strandvideo eine V (add_color_clip)`
- **e17** (effect, FR) « L'image du ski est trop en avant, recule le plan de l'écran », wrong:
  - expected: `add_processor name=StereoAligner clip=Ski_SBS.mp4 | ...`
  - done: `executor[timeline]: L'image du ski est trop en avant, recule le plan de l'écran. (processor)`
- **e18** (effect, EN) « Make the lake photo smaller and put it in a corner », wrong:
  - expected: `add_processor name=Placer clip=Lake.jpg | ...`
  - done: `answer: Open the photo in a photo editing software. | executor[timeline]: Select the entire photo and go to the "Image" tab. (add_color_clip) | executor[timeline]: Click on the "Image" button in the top right corner. (c…`
- **e19** (effect, ES) « Añade grano de película al vídeo de la playa », wrong:
  - expected: `add_processor name=Grain clip=Beach.mp4`
  - done: `answer: Crear un vídeo de la playa | executor[timeline]: Añadir un grano de película (build_3d_model) | executor[look]: Añadir un texto de película (add_color_clip) | executor[timeline]: Añadir un color de película (add…`
- **e20** (effect, FR) « Plus de contraste sur la plage », wrong:
  - expected: `add_processor name=BrightnessContrast clip=Beach.mp4 | set_value key=Contrast value=300..1200`
  - done: `executor[timeline]: C'est une plage qui est plus grande que tout autre. (find_files) | executor[timeline]: C'est une (add_color_clip)`
- **e21** (effect, IT) « Aumenta un po' la saturazione della spiaggia », wrong:
  - expected: `add_processor name=HueSaturation clip=Beach.mp4 | set_value key=Saturation value=100..600`
  - done: `executor[timeline]: Aumenta la saturazione della spiaggia (processor)`
- **e22** (effect, FR) « Recadre les bords de l'image du lac », wrong:
  - expected: `add_processor name=Cropper clip=Lake.jpg | ...`
  - done: `executor[timeline]: Cette action doit être précise et complète. (find_files) | executor[timeline]: C'est une action de recadre, cela peut être une action de recadre. (processor)`
- **e23** (effect, EN) « Add subtitles to the beach video », wrong:
  - expected: `add_processor name=Subtitles clip=Beach.mp4`
  - done: `executor[timeline]: Open the video in a video editing software like Adobe Premiere Pro, Final Cut Pro, or DaVinci Resolve. (add_color_clip) | executor[timeline]: Go to the "Edit" tab and click on "Subtitles" in the top …`
- **e24** (effect, PT) « Torna o vídeo da praia mais vivo, cores mais vivas », wrong:
  - expected: `add_processor name=Vibrance|HueSaturation clip=Beach.mp4 | ...`
  - done: `executor[timeline]: Crie um vídeo mais vivo, cores mais vivas (processor)`
- **j01** (multi, EN) « Add the 3D clip to V1 with a 1s fade-in overlapping the V2 clip on its fade-out, and a 1s fade-out », wrong:
  - expected: `select_line line=V1 | add_to_timeline name=3Denlive logo | type key=ClipStartTime text=00:00:19:00 | type key=ClipFadeIn text=00:00:01:00 | type key=ClipFadeOut text=00:00:01:00`
  - done: `executor[timeline,effects,model3d]: Create a 3D model: (add_color_clip) | executor[timeline,effects]: ''' (find_files) | executor[timeline]: // Import necessary libraries (add_media) | answer: import bpy | answer: impor…`
- **j02** (multi, FR) « Ajoute le clip 3D en V1 avec un fondu d'entrée d'une seconde qui chevauche le clip de V2 pendant son fondu de sortie, et un fondu de sortie d'une seconde », wrong:
  - expected: `select_line line=V1 | add_to_timeline name=3Denlive logo | type key=ClipStartTime text=00:00:19:00 | type key=ClipFadeIn text=00:00:01:00 | type key=ClipFadeOut text=00:00:01:00`
  - done: `executor[timeline,effects]: Cette action doit ajouter le clip 3D en V1 avec un fondu d'entrée d'une seconde qui chevauche le clip de V2 pendant son fondu de sortie. (fade) | answer: Cette action doit ajouter un fondu d'…`
- **j03** (media, EN) « Put the 3D logo on V1 right after the video clip », wrong:
  - expected: `select_line line=V1 | add_to_timeline name=3Denlive logo | type key=ClipStartTime text=00:00:20:00`
  - done: `answer: Open the video editing software you want to use. | executor[timeline]: Open the video editing software. (find_files) | executor[timeline]: Open the (add_background)`
- **j04** (media, FR) « Ajoute le logo 3D en V1 avec un fondu d'entrée de 2 secondes », wrong:
  - expected: `select_line line=V1 | add_to_timeline name=3Denlive logo | ... | type key=ClipFadeIn text=00:00:02:00`
  - done: `executor[timeline]: Cette action doit être précisée pour que le logo 3D avec un fondu d'entrée de 2 secondes est ajouté. (fade) | executor[timeline]: Cette action doit être précisée pour que le logo 3D avec un fondu d (…`
- **j05** (media, EN) « Add the 3D clip to V1, overlapping the end of the video by 3 seconds », wrong:
  - expected: `select_line line=V1 | add_to_timeline name=3Denlive logo | ... | type key=ClipStartTime text=00:00:17:00`
  - done: `answer: Open the video editor in the project. | answer: Select the 3D clip in the timeline. | executor[timeline]: Go to the "Effects" tab. (add_background) | executor[timeline]: Click on the "3D" button. (clip_time) | e…`
- **m01** (media, FR) « Ajoute la vidéo ~/Videos/Ski.mp4 », wrong:
  - expected: `add_media layout=2d path=~/Videos/Ski.mp4`
  - done: `executor[medias,files]: Open the terminal and navigate to the directory where you want to save the video. (add_media)`
- **m02** (media, FR) « Ajoute ma vidéo ~/Videos/Lac_SBS.mp4 filmée en côte à côte », wrong:
  - expected: `add_media layout=parallel path=~/Videos/Lac_SBS.mp4`
  - done: `add_media layout=parallel path=1. Add a file of the disk to the library (not on the time lines). -> action add_media 2. Add a file of the disk to the library (not on the time | add_media layout=parallel path=1/ Add a fi…`
- **m03** (media, EN) « Import the song ~/Music/intro.mp3 », wrong:
  - expected: `add_media layout=sound path=~/Music/intro.mp3`
  - done: `add_media layout=left_right path=~/Music/intro.mp3 right=3Denlive_intro.mp3 | executor[timeline,effects]: Navigate to the directory where you want to import the song. (find_files) | executor[timeline,effects]: Use the f…`
- **m04** (media, DE) « Füge das Anaglyphenbild ~/Bilder/rotcyan.png hinzu », wrong:
  - expected: `add_media layout=anaglyph path=~/Bilder/rotcyan.png`
  - done: `add_media layout=anaglyph path=3D-Anaglyph-Bild.png | executor[timeline,effects]: Füge das Anag (find_files)`
- **m05** (media, ES) « Añade la foto ~/Fotos/jardin.jpg », wrong:
  - expected: `add_media layout=2d path=~/Fotos/jardin.jpg`
  - done: `executor[medias,files]: Si el usuario no hace uso de fotos, puede usar una foto de la vista de la computadora. (add_media)`
- **m06** (media, IT) « Aggiungi il video ~/Video/gara.mp4 e mettilo nella timeline », wrong:
  - expected: `add_media layout=2d path=~/Video/gara.mp4 | add_to_timeline name=gara.mp4`
  - done: `executor[medias,files]: Clicco sul bot nel top left dalla sidebar. (add_media)`
- **m07** (media, PT) « Adiciona o vídeo cruzado ~/Videos/rio_X.mp4 », wrong:
  - expected: `add_media layout=crossed path=~/Videos/rio_X.mp4`
  - done: `executor[timeline]: O usuário precisa ser autorizado para adicionar o vídeo cruzado. (find_files) | executor[timeline]: O usuário prec (add_media)`
- **m08** (media, FR) « Mets Forest.mp4 dans la timeline », wrong:
  - expected: `add_to_timeline name=Forest.mp4`
  - done: `executor[timeline]: Create a 3D model: text Bonjour in brushed aluminium on a wooden board (find_files) | executor[timeline]: Move the 3D clip to the line V1 at 0 s (add_media) | answer: Explain how to render the montage`
- **m09** (media, FR) « Ajoute Forest.mp4 sur la ligne V3 », wrong:
  - expected: `select_line line=V3 | add_to_timeline name=Forest.mp4`
  - done: `executor[timeline]: Cette ligne doit contenir une image de forest. (add_media) | executor[timeline]: Cette image doit contenir un nombre de pixels. (add_media) | executor[look]: 8 (find_files)`
- **m10** (media, EN) « Put the voice recording on the audio line », wrong:
  - expected: `select_line line=A1 | add_to_timeline name=Voice.wav`
  - done: `answer: Open the audio recording application on your computer. | executor[timeline]: Select the audio recording application on your computer. (find_files)`
- **m11** (media, FR) « Ajoute le modèle 3D Statue en V2 », wrong:
  - expected: `select_line line=V2 | add_to_timeline name=Statue`
  - done: `executor[timeline]: Cette action doit être précisée. (find_files) | executor[timeline]: 8 (add_background)`
- **m12** (media, DE) « Füge einen blauen Hintergrund hinzu », wrong:
  - expected: `add_background color=Blue`
  - done: `executor[timeline]: Créer un projet X avec un fond bleu" -> "Create a project X with a blue background (add_background) | executor[timeline]: Crée un titre 3D Bonjour en rouge" -> "Create a 3D title Bonjour in red (add_…`
- **m13** (media, ES) « Crea un clip de color verde », wrong:
  - expected: `add_color_clip color=Green`
  - done: `add_color_clip color=Blue | executor[timeline]: add a blue background (add_background) | executor[timeline,effects]: Crea un titre 3D Bonjour en rouge (clip_time) | answer: Ouvre Demo7, rends-la plus lumineuse et export…`
- **m14** (media, EN) « Add the two videos ~/v/left.mp4 and ~/v/right.mp4, one per eye », wrong:
  - expected: `add_media layout=left_right path=*`
  - done: `add_media layout=left_right path=~/v/left.mp4 right=~/v/right.mp4 | executor[timeline]: Open the video player app on your computer. (add_media) | executor[timeline]: Navigate to the folder where the videos are located. …`
- **n01** (media, FR) « Place Forest.mp4 entre V1 et V2 », wrong:
  - expected: `select_line line=V1 | add_line kind=video | select_line line=V2 | add_to_timeline name=Forest.mp4`
  - done: `executor[timeline]: Open the video player app on your device. (find_files) | executor[timeline]: Find the video you want to place between V1 and V2. (add_media) | executor[timeline]: Select the video you want to place b…`
- **n02** (media, EN) « Put Forest.mp4 on a new line above everything », wrong:
  - expected: `select_line line=V3 | add_line kind=video | select_line line=V4 | add_to_timeline name=Forest.mp4`
  - done: `executor[timeline,effects]: Create a new line above everything (add_media) | executor[timeline]: Put Forest.mp4 on a new line above everything (add_media) | executor[timeline,effects]: Add a new line above everything (a…`
- **n03** (media, EN) « Add Statue on a new line below all the others », wrong:
  - expected: `select_line line=V1 | add_line kind=video | move_line line=V2 direction=down | select_line line=V1 | add_to_timeline name=Statue`
  - done: `executor[timeline]: Créer un projet X avec un fond bleu (save_project) | executor[timeline]: Crée un titre 3D Bonjour en rouge (find_files) | answer: Ouvre Demo7, rends-la plus lumineuse et exporte | executor[timeline]:…`
- **n04** (media, FR) « Mets la voix sur une nouvelle ligne audio », wrong:
  - expected: `select_line line=A1 | add_line kind=audio | select_line line=A2 | add_to_timeline name=Voice.wav`
  - done: `executor[timeline]: Cette commande peut être utilisée pour récupérer la voix du projet X en fonction de son audio. (add_background) | executor[timeline]: Cela peut être utilisée pour récupérer la voix du projet X en fon…`
- **n05** (media, DE) « Setze Forest.mp4 zwischen V2 und V3 », wrong:
  - expected: `select_line line=V2 | add_line kind=video | select_line line=V3 | add_to_timeline name=Forest.mp4`
  - done: `answer: Übersetzen Sie den Forest.mp4-Artikel auf den V2- und V3-Artikel. | executor[timeline]: Übersetzen Sie den Forest.mp4-Artikel auf den V2- und (add_media)`
- **o02** (other, EN) « Export the montage to a video », wrong:
  - expected: `executor`
  - done: `executor[timeline]: Open the video editing software you want to use to create the video. (clip_time) | executor[timeline]: Go to the "Video" tab in the menu bar. (add_color_clip) | executor[timeline]: Select "Export" fr…`
- **o03** (other, FR) « Où est le projet Vacances2024 ? », wrong:
  - expected: `executor`
  - done: `executor[timeline]: Où est le projet Vacances2024 ? (find_files) | executor[timeline]: Où est le projet (add_background)`
- **o04** (other, DE) « Was ist eine Tiefenkarte? », wrong:
  - expected: `answer`
  - done: `executor[timeline]: Tiefenkarte" ist eine Tiefenkarte, die immer eine kleinere Karte, die immer eine kleinere Karte, die immer eine kleinere Karte, die immer eine kleinere K (processor)`
- **o05** (other, ES) « Hola », wrong:
  - expected: `answer`
  - done: `executor[timeline]: Créer un projet X avec un fond bleu" -> "Create a project X with a blue background (save_project) | executor[timeline]: Crée un titre 3D Bonjour en rouge" -> "Create a 3D title Bonjour in red (find_f…`
- **o06** (other, IT) « Esporta il montaggio in un video », wrong:
  - expected: `executor`
  - done: `executor[timeline]: Clicke il bot (add_color_clip) | answer: Scrive un video`
- **o07** (other, FR) « Génère une musique d'ambiance calme », wrong:
  - expected: `executor`
  - done: `executor[timeline]: Découverte une musique d'ambiance calme (find_files) | executor[timeline]: Traduire le nom de la musique à l'indice de la musique (add_color_clip) | answer: Récupérer la musique d'ambiance calme | ex…`
- **p01** (project, FR) « Créer un nouveau projet Assistant, et lui ajouter un fond noir », wrong:
  - expected: `save_project_as name=Assistant | add_background color=Black`
  - done: `executor[timeline]: Créer un projet Assistant (add_background) | executor[timeline]: Ajouter un fond noir (clip_time) | executor[timeline]: Voici un exemple de code pour créer un projet Assistant et ajouter un fond noir…`
- **p02** (project, EN) « Create a project called Wedding with a white background », wrong:
  - expected: `save_project_as name=Wedding | add_background color=White`
  - done: `executor[timeline,effects]: Create a new project in Sketch. (save_project) | executor[timeline,effects]: Add a white background to the canvas. (add_background) | answer: Add a few simple shapes to the canvas. | executor…`
- **p03** (project, DE) « Öffne das Projekt Coaster », wrong:
  - expected: `open_project name=Coaster`
  - done: `executor[timeline]: Überprüfung: überprüfung der Projekt, um die Funktionen zu erreichen. (find_files) | executor[timeline]: Überprüfung: ü (add_color_clip)`
- **p04** (project, ES) « Abre el proyecto Mountain », wrong:
  - expected: `open_project name=Mountain`
  - done: `executor[timeline]: Abre el proyecto Mountain (open_project) | executor[timeline]: Crea un fond bleu (add_color_clip) | answer: Crea un fond azul | answer: Crea un fond verde | executor[timeline]: Crea un fond rojo (add…`
- **p05** (project, IT) « Salva il progetto », wrong:
  - expected: `save_project`
  - done: `executor[timeline]: Cerca di un progetto che è stato salva. (add_background) | executor[timeline]: Scrive un progetto che è stato salva. (save_project)`
- **p06** (project, PT) « Guarda o projeto com o nome Ferias2026 », wrong:
  - expected: `save_project_as name=Ferias2026`
  - done: `answer: O projeto é o projeto Ferias2026. | executor[timeline]: O nome do projeto é Ferias2026. (add_color_clip) | executor[timeline]: O projeto é um projeto que está em 2026. (find_files) | executor[timeline]: O projet…`
- **p07** (project, FR) « Annule la dernière modification », wrong:
  - expected: `undo count=1`
  - done: `executor[timeline]: Cette modification a été annulée par le développeur. (add_color_clip) | answer: Cette modification a été annulée par le client. | executor[timeline]: Cette modification a été (add_background)`
- **p08** (project, EN) « Undo that », wrong:
  - expected: `undo count=1`
  - done: `executor[timeline,effects]: Remove the action from the list. (find_files) | answer: Remove the text from the list. | executor[timeline,effects]: Remove the color from the list. (add_color_clip) | executor[timeline]: Rem…`
- **p09** (project, FR) « Enregistre », wrong:
  - expected: `save_project`
  - done: `executor[timeline]: Créer un projet X avec un fond bleu (save_project) | answer: Créer un titre 3D Bonjour en rouge | executor[timeline]: Ouvre Demo7, rends-la plus lumineuse et exporte (add_background) | executor[timel…`
- **p10** (project, DE) « Neues Projekt Urlaub mit rotem Hintergrund », wrong:
  - expected: `save_project_as name=Urlaub | add_background color=Red`
  - done: `executor[timeline]: Neues Projekt Urlaub mit rotem Hintergrund" - "New project URLaub with a rotating background (add_background) | executor[timeline]: Neues Projekt Urlaub mit rotem Hinter (save_project)`
- **t01** (edit, FR) « Supprime le clip Beach.mp4 », wrong:
  - expected: `delete_clip clip=Beach.mp4 line=V2`
  - done: `answer: Cette commande peut être utilisée pour supprimer le fichier 'Beach.mp4' du dossier '/home/user/Downloads/'. | executor[timeline]: Si vous avez un fichier 'Beach.mp4' dans le dossier '/home/user/Downloads/', vous…`
- **t02** (edit, EN) « Remove the music », wrong:
  - expected: `delete_clip clip=Music.mp3 line=A1`
  - done: `answer: Remove the music from the video. | executor[timeline]: Remove the music from the audio track. (add_color_clip) | executor[timeline]: Here's the modified video with the music removed: (add_color_clip) | executor[…`
- **t03** (edit, FR) « Coupe le clip de la plage à 5 secondes », wrong:
  - expected: `set_time time=00:00:05:00 | select_clip name=Beach.mp4 line=V2 | click key=CutAtPos`
  - done: `executor[timeline]: Coupé le clip de la plage à 5 secondes (cut_clip) | executor[timeline]: 8 (find_files)`
- **t04** (edit, ES) « Corta el vídeo de esquí a los 8 segundos », wrong:
  - expected: `set_time time=00:00:08:00 | select_clip name=Ski_SBS.mp4 line=V1 | click key=CutAtPos`
  - done: `executor[timeline]: 8 segundos. (find_files)`
- **t05** (edit, FR) « Fais un fondu en entrée de 2 secondes sur la plage », wrong:
  - expected: `select_clip name=Beach.mp4 line=V2 | type key=ClipFadeIn text=00:00:02:00`
  - done: `executor[timeline]: Début de fondu (fade) | executor[timeline]: Entrée de 2 secondes (add_color_clip) | executor[timeline]: Fondu (find_files)`
- **t06** (edit, EN) « Fade out the logo over 1 second », wrong:
  - expected: `select_clip name=Logo3D line=V3 | type key=ClipFadeOut text=00:00:01:00`
  - done: `executor[timeline]: Open the project Demo7 (find_files) | answer: Open the video editor | executor[timeline]: Select the video editor (clip_time) | executor[timeline]: Go to the timeline (add_color_clip)`
- **t07** (edit, DE) « Blende das Seebild am Ende aus », wrong:
  - expected: `select_clip name=Lake.jpg line=V1 | type key=ClipFadeOut text=*`
  - done: `executor[timeline]: Blende das Seebild am Ende aus" - "Blend the image at the end (add_color_clip) | executor[timeline]: Am Ende aus" - "At the end (add_background) | executor[timeline]: Blende" - "Blend (add_color_clip…`
- **t08** (edit, IT) « Dissolvenza in entrata di 3 secondi sulla musica », wrong:
  - expected: `select_clip name=Music.mp3 line=A1 | type key=ClipFadeIn text=00:00:03:00`
  - done: `executor[timeline]: Clicco sul bottono "Clicco" per iniziare il processo di dissolvenza. (fade) | executor[timeline]: Scrive in ingresso il tempo di dissolvenza in secondi. (find_files) | executor[timeline]: Scrive in i…`
- **t09** (edit, FR) « Déplace le logo 3D sur la ligne V2 », wrong:
  - expected: `select_clip name=Logo3D line=V3 | click key=MoveClipDown`
  - done: `executor[timeline]: Déplace le logo 3D sur la ligne V2 (move_clip) | executor[timeline]: Déplace le logo 3D sur la ligne V1 (find_files) | executor[timeline]: Déplace le logo 3D sur la ligne V3 (build_3d_model)`
- **t10** (edit, FR) « Fais commencer le logo à 0 seconde », wrong:
  - expected: `select_clip name=Logo3D line=V3 | type key=ClipStartTime text=00:00:00:00`
  - done: `executor[timeline]: 0 seconde. (add_color_clip)`
- **t11** (edit, EN) « Move the lake picture to line V2 », wrong:
  - expected: `select_clip name=Lake.jpg line=V1 | click key=MoveClipUp`
  - done: `executor[timeline]: Open the lake picture in the browser. (add_color_clip) | executor[timeline]: Click on the "File" menu and select "Save As". (add_background) | executor[timeline]: Choose a location to save the file. …`
- **t12** (edit, PT) « Apaga o clip do logótipo », wrong:
  - expected: `delete_clip clip=Logo3D line=V3`
  - done: `executor[timeline]: O logótipo do clip do logótipo está disponível no logótipo do logótipo. (find_files) | executor[timeline]: O logótipo do clip do logótipo está disponível no logótip (add_color_clip)`
- **t13** (edit, FR) « Mets la plage sur la même ligne que la couleur », wrong:
  - expected: `select_clip name=Beach.mp4 line=V2 | click key=MoveClipDown`
  - done: `executor[timeline]: C'est une move de définition. (move_clip)`
- **t14** (edit, ES) « Haz que la música empiece a los 2 segundos », wrong:
  - expected: `select_clip name=Music.mp3 line=A1 | type key=ClipStartTime text=00:00:02:00`
  - done: `executor[timeline]: La música debe ser una música de 2 segundos. (add_color_clip) | executor[timeline]: La mú (find_files)`
- **x01** (multi, FR) « Supprime le clip Beach.mp4 et enregistre le projet », wrong:
  - expected: `delete_clip clip=Beach.mp4 line=V2 | save_project`
  - done: `executor[timeline]: Supprime le clip Beach.mp4 (add_media) | executor[timeline]: Supprime le projet X (save_project) | answer: Supprime le fond bleu | executor[timeline]: Supprime le text Bonjour (find_files) | executor…`
- **x02** (multi, IT) « Rallenta il video della spiaggia e salva il progetto », wrong:
  - expected: `add_processor name=Speed clip=Beach.mp4 | type key=SpeedPercent text=50 | save_project`
  - done: `answer: Rallenta il video della spiaggia e salva il progetto | executor[timeline]: Rallenta il (add_color_clip)`
- **x03** (multi, DE) « Mach das Strandvideo heller und füge eine Einblendung hinzu », wrong:
  - expected: `add_processor name=BrightnessContrast clip=Beach.mp4 | set_value key=Brightness value=500..2500 | select_clip name=Beach.mp4 line=V2 | type key=ClipFadeIn text=*`
  - done: `executor[timeline]: Mach das Strandvideo heller" - "Make the video more and add a new element (add_color_clip) | executor[timeline]: Einblendung hinzu" - "Add a new element (add_color_clip) | executor[timeline]: Einblen…`
- **x04** (multi, FR) « Crée un projet Test avec un fond rouge et un titre 3D Bonjour », wrong:
  - expected: `save_project_as name=Test | add_background color=Red | build_3d_model name=* add_to_timeline=* | object shape=text text=Bonjour | ...`
  - done: `executor[timeline]: Créer un projet Test avec un fond rouge (save_project) | answer: Créer un fond bleu | answer: Créer un titre 3D Bonjour | executor[timeline]: Ouvre Demo7, rends-la plus lumineuse et exporte (add_back…`
- **x05** (multi, FR) « Ouvre Coaster, puis exporte le montage en vidéo », wrong:
  - expected: `open_project name=Coaster | executor`
  - done: `answer: Ouvre Coaster | executor[timeline]: Puis (find_files) | executor[timeline]: Exporte le montage (render) | executor[timeline]: This is the correct command to open a coaster, then export the montage to a video. (a…`
- **x06** (multi, EN) « Add the video ~/v/dog.mp4, put it on the time lines and convert it to 3D », wrong:
  - expected: `add_media layout=2d path=~/v/dog.mp4 | add_to_timeline name=dog.mp4 | executor`
  - done: `executor[timeline]: Create a new folder for the video. (add_to_timeline) | executor[timeline]: Copy the video file to the new folder. (add_media) | executor[timeline]: Open the video in a video editing software. (add_me…`
- **x07** (multi, ES) « Corta la playa a los 4 segundos y borra la música », wrong:
  - expected: `set_time time=00:00:04:00 | select_clip name=Beach.mp4 line=V2 | click key=CutAtPos | delete_clip clip=Music.mp3 line=A1`
  - done: `executor[timeline]: Cargar la música en el dispositivo (add_color_clip) | answer: Cargar la playa en el dispositivo | executor[timeline]: Cargar la (find_files)`
- **x08** (multi, FR) « Fondu d'entrée d'une seconde et fondu de sortie de deux secondes sur la plage », wrong:
  - expected: `select_clip name=Beach.mp4 line=V2 | type key=ClipFadeIn text=00:00:01:00 | select_clip name=Beach.mp4 line=V2 | type key=ClipFadeOut text=00:00:02:00`
  - done: `executor[timeline]: Fondu d'entrée d'une seconde (fade) | answer: Fondu de sortie de deux secondes sur la plage | executor[timeline]: Voici une explanation pour vous: (add_color_clip) | executor[timeline]: 1. Fondu d'en…`
- **x09** (multi, PT) « Cria o projeto Praia com fundo azul e guarda », wrong:
  - expected: `save_project_as name=Praia | add_background color=Blue`
  - done: `executor[timeline]: Cria o projeto Praia com fundo azul (add_color_clip) | executor[timeline]: Guarda o fundo azul (save_project) | executor[timeline]: Cria o fundo azul (find_files)`
- **x10** (multi, EN) « Make the beach warmer and a bit brighter », wrong:
  - expected: `add_processor name=ColorTemperature clip=Beach.mp4 | set_value key=ColorTemperature_kelvin value=3500..6000 | add_processor name=BrightnessContrast clip=Beach.mp4 | set_value key=Brightness value=500..1500`
  - done: `executor[timeline]: Change the color of the beach to a warm golden yellow. (add_color_clip) | executor[timeline]: Add a bright yellow sun to the sky. (add_background) | executor[timeline]: Make the sand a lighter shade …`
- **x11** (multi, FR) « Mets la voix dans la timeline et baisse son volume », wrong:
  - expected: `... | add_to_timeline name=Voice.wav | executor`
  - done: `executor[timeline]: Mets la voix dans la timeline et baisse son volume (processor)`
- **x12** (multi, DE) « Lösche die Musik und speichere das Projekt als Demo2 », wrong:
  - expected: `delete_clip clip=Music.mp3 line=A1 | save_project_as name=Demo2`
  - done: `executor[timeline]: Lösche die Musik (find_files) | executor[timeline]: Speichere das Projekt als Demo2 (save_project) | executor[timeline]: Diese Fähigkeiten werden auf den Projekt-/Demo-Bereich aufgeführt, um die Musi…`
- **x13** (multi, FR) « Tu as mis une planche en bois foncé. Remplace par une planche en bois clair. Déplace le clip au début de V2. », wrong:
  - expected: `executor | select_clip name=3Denlive logo line=V1 | click key=MoveClipUp | type key=ClipStartTime text=00:00:00:00`
  - done: `answer: Créer un projet X avec un fond claire | executor[timeline]: Crée un titre 3D Bonjour en alu brossé sur une planche en bois (find_files) | executor[look]: Ouvre Demo7, rends-la plus lumineuse et export (add_color…`
- **x14** (multi, FR) « Anime l'objet 3D de manière à ce qu'il fasse un 360° sur la durée du clip. Il vient vers l'avant sans toucher les bords avant de reprendre sa position initiale… », wrong:
  - expected: `edit_3d_clip clip=3Denlive logo rotate=360 axis=y | executor`
  - done: `executor[timeline]: C'est un objet 3D qui fait un 360° sur la durée du clip. (clip_time) | executor[timeline]: Il vient vers l'avant sans toucher les bords avant de reprendre sa position initiale à la fin. (find_files)`
- **x15** (multi, FR) « Importe le vidéo-clip du projet Demos/Remix », wrong:
  - expected: `executor[files]`
  - done: `add_media layout=2d path=Demos/Remix/Heartbeat remix.mp4 | executor[timeline]: Si vous avez un fichier .mp4 ou .mp3, vous pouvez utiliser le fichier pour récupérer le vidéo-clip. (add_color_clip) | executor[timeline]: S…`
- **x17** (multi, EN) « Find the project about the sea and open it », wrong:
  - expected: `executor[files] | executor`
  - done: `executor[timeline,effects]: Open the project named "Sea (add_color_clip) | executor[timeline,effects]: Click on the "File" tab (find_files) | executor[timeline,effects]: Select "Open" and choose the file named "Sea (add…`
- **x18** (multi, FR) « Ajouter la statue 3D en V2 et animer le clip pour faire un 360 pendant la durée. L'objet vient vers l'avant pendant la rotation, sans toucher les bords de l'im… », wrong:
  - expected: `executor[model3d] | executor | executor`
  - done: `executor[timeline]: Cette commande a été réalisée en utilisant une image de base de vie qui est utilisée pour initialiser le 3D-model. (find_files) | executor[timeline]: Cette commande a été réalisée en utilisant une im…`
- **x19** (multi, EN) « Create a new project TestAssistant and import main video clip from project Demos/Remix », wrong:
  - expected: `save_project_as name=TestAssistant | executor[files]`
  - done: `executor[timeline]: Create a new project named TestAssistant (save_project) | add_media layout=2d path=Demos/Remix/Heartbeat remix.mp4 | executor[timeline]: Make sure the video clip is in the correct format and size for…`
- **x20** (multi, EN) « Add the video clip to V1 and limit it to 15 seconds », wrong:
  - expected: `select_line line=V1 | add_to_timeline name=Heartbeat.webm | select_clip name=Heartbeat.webm line=V1 | type key=ClipDuration text=00:00:15:00`
  - done: `executor[timeline]: Open the project Demo7 (add_to_timeline) | executor[timeline]: Open the video editor (clip_time) | executor[timeline]: Select the video clip (find_files) | answer: Go to the 'Video' tab | executor[ti…`
- **x21** (multi, FR) « Ajoute le clip vidéo en V1 et limite sa durée à 15 secondes », wrong:
  - expected: `select_line line=V1 | add_to_timeline name=Heartbeat.webm | executor`
  - done: `executor[timeline,effects]: Cette action doit être précédente. (add_background) | executor[timeline]: Cette action doit être pré (find_files)`

</details>

<details><summary>Held-out: the 24 cases not right</summary>

- **h01** (effect, FR) « Assombris un peu la vidéo de la plage », wrong:
  - expected: `add_processor name=BrightnessContrast clip=Beach.mp4 | set_value key=Brightness value=-1500..-500`
  - done: `answer: Cette vidéo doit être un peu plus rapide, mais il doit être plus rapide que la vidéo de la plage. | executor[timeline]: Il doit être plus rapide que la vidéo de la plage, mais il doit être plus rapide que la vid…`
- **h02** (effect, ES) « Pon la playa en blanco y negro », wrong:
  - expected: `add_processor name=HueSaturation clip=Beach.mp4 | set_value key=Saturation value=-10000..-9000`
  - done: `executor[timeline]: Crear un projet X avec un fond bleu (find_files) | executor[timeline]: Crear un fond de color blanco (add_color_clip) | executor[timeline]: Crear un fond de color negro (add_background) | executor[ti…`
- **h03** (effect, IT) « Rendi la spiaggia molto più luminosa », wrong:
  - expected: `add_processor name=BrightnessContrast clip=Beach.mp4 | set_value key=Brightness value=2500..5000`
  - done: `executor[timeline]: Rendi la spiaggia molto più luminosa (processor) | executor[timeline]: Rendi la spiagg (find_files)`
- **h04** (effect, DE) « Mach die Musik ein bisschen leiser », wrong:
  - expected: `add_processor name=Volume clip=Music.mp3 | set_value key=Gain value=2000..9000`
  - done: `executor[timeline]: Mach die Musik ein bisschen leiser" - "Make the music a bit less loud (add_color_clip) | executor[timeline,effects]: Mach die Musik ein bisschen leiser" - (processor)`
- **h05** (effect, EN) « Silence the music clip », wrong:
  - expected: `add_processor name=Volume clip=Music.mp3 | set_value key=Gain value=0..0`
  - done: `executor[timeline]: Open the music clip in a music player app. (add_background) | executor[timeline]: Go to the 'Settings' or 'Options' menu. (find_files) | executor[timeline]: Find the 'Music' or 'Audio' section. (add_…`
- **h06** (effect, PT) « Deixa a praia mais quente », wrong:
  - expected: `add_processor name=ColorTemperature clip=Beach.mp4 | set_value key=ColorTemperature_kelvin value=3000..6000`
  - done: `executor[timeline]: Praia mais quente" - "Praia mais quente" (Praia mais quente) - "Praia mais quente" - "Praia mais quente" - "Praia mais quente" - "Praia mais quente" - (processor)`
- **h07** (effect, FR) « Passe la plage au ralenti », wrong:
  - expected: `add_processor name=Speed clip=Beach.mp4 | type key=SpeedPercent text=50`
  - done: `executor[timeline]: Cette plage est un ralenti. (add_color_clip)`
- **h08** (effect, DE) « Spiel die Musik doppelt so schnell ab », wrong:
  - expected: `add_processor name=Speed clip=Music.mp3 | type key=SpeedPercent text=200`
  - done: `executor[timeline]: Die Musik wird in einem spezifischen Spiel mit einem spezifischen Spieler, die eine spezifische Spielzeit oder Spieler-Zeit kann, durch eine spezifische Spielzeit oder Spieler-Zeit, eine spezifische …`
- **h09** (3d, ES) « Haz que el logo dé tres vueltas durante su clip », wrong:
  - expected: `edit_3d_clip clip=Logo3D rotate=1080 axis=y`
  - done: `answer: Si el logo es un icono de un proyecto, puede ser que este logro tres veces durante su clip. | executor[timeline]: Si el logo es un icono de un proyecto (add_color_clip)`
- **h10** (3d, IT) « Fai fare una capriola al logo durante la clip », wrong:
  - expected: `edit_3d_clip clip=Logo3D rotate=360 axis=x`
  - done: `answer: Clicca sul logo di Capriola | executor[timeline]: Fai fare una capriola (find_files) | executor[timeline]: Fai fare un'attraverso di Capriola (add_color_clip)`
- **h11** (3d, EN) « Make the logo turn once like a wheel during its clip », wrong:
  - expected: `edit_3d_clip clip=Logo3D rotate=360 axis=z`
  - done: `answer: Create a logo that resembles a wheel with a central hub and spokes. | executor[timeline]: Add a small, circular logo in the center of the wheel. (find_files) | executor[timeline]: Add a small, circular (add_colo…`
- **h12** (edit, DE) « Füge der Musik eine Ausblendung von 2 Sekunden hinzu », wrong:
  - expected: `select_clip name=Music.mp3 line=A1 | type key=ClipFadeOut text=00:00:02:00`
  - done: `executor[timeline]: Füge den Musik eine Ausblendung von 2 Sekunden hinzu. (find_files) | executor[timeline]: Füge den Musik eine Aus (add_color_clip)`
- **h13** (edit, PT) « Faz um fundido de entrada de 1 segundo no logo », wrong:
  - expected: `select_clip name=Logo3D line=V3 | type key=ClipFadeIn text=00:00:01:00`
  - done: `answer: Aplicar um novo logo ao logo original. | executor[timeline]: Aplicar um novo logo (add_color_clip)`
- **h14** (edit, IT) « Taglia la musica a 6 secondi », wrong:
  - expected: `set_time time=00:00:06:00 | select_clip name=Music.mp3 line=A1 | click key=CutAtPos`
  - done: `executor[timeline]: 6 secondi. (add_color_clip)`
- **h15** (edit, EN) « Split the beach clip at 4 seconds », wrong:
  - expected: `set_time time=00:00:04:00 | select_clip name=Beach.mp4 line=V2 | click key=CutAtPos`
  - done: `executor[timeline]: C'est une vie de vie (find_files) | executor[timeline]: C'est une v (add_color_clip)`
- **h16** (effect, ES) « Haz la playa más nítida », wrong:
  - expected: `add_processor name=Sharpen clip=Beach.mp4 | set_value key=Sharpen_amount value=110..400`
  - done: `executor[timeline]: La playa más nítida es una página que se encuentra en el mundo de la computadora, especialmente en los dispositivos de computadoras. (processor) | executor[timeline]: La página es un lugar de prueba …`
- **h17** (edit, DE) « Lösche den Logo-Clip », wrong:
  - expected: `delete_clip clip=Logo3D line=V3`
  - done: `executor[timeline]: Logo-Clip: Logo-Clip (add_color_clip)`
- **h18** (effect, EN) « The ski video comes out of the screen too much, push the screen plane back », wrong:
  - expected: `add_processor name=StereoAligner clip=Ski_SBS.mp4 | ...`
  - done: `executor[timeline]: **Request**: The video comes out of the screen too much, causing the screen to be pushed back. (find_files) | executor[timeline]: **Request**: The user wants to reduce the amount of time the video is…`
- **h19** (effect, PT) « Converte a foto do lago em 3D », wrong:
  - expected: `add_processor name=Depthmap clip=Lake.jpg`
  - done: `executor[timeline]: Criar um lado em 3D (find_files)`
- **h20** (effect, IT) « Rendi più fredda l'immagine del lago », wrong:
  - expected: `add_processor name=ColorTemperature clip=Lake.jpg | set_value key=ColorTemperature_kelvin value=7000..10000`
  - done: `executor[timeline]: Rendi più fredda l'immagine del lago (processor) | executor[timeline]: Rendi più fredda l (add_color_clip)`
- **h21** (effect, FR) « Baisse un peu le son de la musique », wrong:
  - expected: `add_processor name=Volume clip=Music.mp3 | set_value key=Gain value=5000..9000`
  - done: `executor[timeline]: Cette action doit être précise et se déclarée par une phrase. (find_files) | answer: Cela doit être une phrase de 2 à 3 caractères longs. | executor[timeline]: Cela doit être une phrase de 2 à 3 cara…`
- **h22** (effect, EN) « Give the beach video more contrast », wrong:
  - expected: `add_processor name=BrightnessContrast clip=Beach.mp4 | set_value key=Contrast value=300..1200`
  - done: `executor[timeline]: Increase the brightness of the video (processor) | executor[timeline]: Add more contrast between the colors of the video (add_color_clip) | answer: Make the video more dynamic by adding more movement…`
- **h23** (effect, ES) « Acelera la música al doble de velocidad », wrong:
  - expected: `add_processor name=Speed clip=Music.mp3 | type key=SpeedPercent text=200`
  - done: `answer: Acelerar la música al doble de velocidad | executor[timeline]: Acelerar la música al do (processor)`
- **h24** (3d, FR) « Fais tourner le logo deux fois pendant son clip », wrong:
  - expected: `edit_3d_clip clip=Logo3D rotate=720 axis=y`
  - done: `executor[timeline]: Cette commande peut être utilisée pour déterminer si le clip est en fonction de son logo. (find_files) | answer: Si le clip est en fonction de son logo, le logo peut être utilisé pour déterminer si l…`

</details>

<details><summary>Help: the 25 cases not right</summary>

- **d01** (FR) « Peux-tu mettre la plage en noir et blanc ? »: a request to do, taken for help: answer: 1. Peux-tu mettre la plage en noir ?
- **d02** (EN) « Can you add a fade in to the logo? »: a request to do, taken for help: executor[timeline]: Add a fade in to the logo. (build_3d_model) | executor[timeline]: Make the fade in a smooth, gradual transition. (add_color_clip) | executor[timeline]: Use a gradient effect to create a subtle transi…
- **d05** (IT) « Puoi aggiungere uno sfondo nero? »: a request to do, taken for help: answer: 1. La sfondo non è necessaria.
- **d06** (PT) « Podes guardar o projeto? »: a request to do, taken for help: answer: O projeto pode ser guardado em um ficheiro (arquivo) que podem ser usado para manter o projeto. | executor[look]: O projeto pode ser guardado em um ficheiro que podem ser usado para manter o projeto. (save_proje…
- **d08** (EN) « Could you put the music on a new audio line? »: a request to do, taken for help: executor[timeline,effects]: I'll need to know the specific music you're looking for. (add_color_clip) | answer: I'll need to know the
- **q02** (EN) « What are the main panels of the window? »: not routed as help; sections: quick-start: The main window: five panels to know fir | interface-overview: Map of the main window | interface-overview: (8) Processor library (panel of the "+…
- **q03** (DE) « Wie importiere ich ein Foto im Side-by-Side-Format? »: not routed as help; sections: quick-start: Step 1 — import a photo or a video into  | medias: Add photos, videos and sounds | medias: Import a file: copied into the project f | recipes: Imp…
- **q04** (ES) « ¿Cómo pongo un vídeo en la línea de tiempo? »: not routed as help, expected section not found, answer without the expected words; sections: 
- **q05** (IT) « Come si allineano le due viste di una foto stereo? »: answer without the expected words; sections: quick-start: What 3Denlive makes: stereo images and s | stereoscopy: How each kind of element gets its depth | depth-and-3d-conversion: Stereo alignment | quic…
- **q06** (PT) « Como faço um fade in num clip? »: not routed as help; sections: editing-basics: Fades: where a fade in ends, where a fad | recipes: Fade in / fade out | recipes: Put a media on a given line | processors: Fades of a clip | e…
- **q07** (FR) « Comment rendre une vidéo plus lumineuse ? »: answer without the expected words; sections: processors-colors-image: BrightnessContrast — brightness, contras | recipes: Make a clip brighter, darker, more contr | recipes: Understand the user: everyday …
- **q08** (EN) « How do I convert a 2D video to 3D? »: not routed as help; sections: recipes: Convert a 2D photo or video to 3D | processors-stereo: Depthmap — convert a 2D photo / video to | depth-and-3d-conversion: Convert a 2D photo or video…
- **q09** (DE) « Wie exportiere ich den Film als Video? »: not routed as help, expected section not found, answer without the expected words; sections: operation-flows: Flows of the medias: import a file, colo | recipes: Import a video, an image or a sound of a | quick-start: Step 1 — import a photo or a video…
- **q11** (EN) « How do I cut a clip in two? »: not routed as help; sections: recipes: Cut a clip at a time | editing-basics: Cut, trim, split | timelines: Move, cut, delete | interface-overview: (7) Properties / processors panel (right …
- **q12** (ES) « ¿Cómo hago una cámara lenta? »: not routed as help, expected section not found, answer without the expected words; sections: 
- **q13** (IT) « Come posso mettere dei sottotitoli? »: not routed as help, expected section not found; sections: 
- **q14** (PT) « Como mudo a ordem das linhas da timeline? »: not routed as help, expected section not found, answer without the expected words; sections: processors-composition-sound: Volume | timelines: Keyboard shortcuts (actions without a bu | timelines: Add a media | timelines: Introduction | timelines: Sele…
- **q15** (FR) « Comment voir le montage en anaglyphe dans le moniteur ? »: not routed as help, expected section not found; sections: 
- **q16** (EN) « How do I make a 3D text? »: not routed as help; sections: recipes: Create, do not look for a file | recipes: Create a 3D object (3D text, objects, ma | recipes: Create a project named X | depth-and-3d-conversion: 2D →…
- **q18** (FR) « Comment recadrer l'image ? »: not routed as help, expected section not found; sections: 
- **q19** (ES) « ¿Cómo guardo el proyecto? »: not routed as help; sections: quick-start: Step 6 — save the result: an image, a vi | projects: Save | interface-overview: (1) Main toolbar (top) | recipes: Create a 3D object (3D text, obj…
- **q20** (EN) « What does the X slider of the alignment do? »: not routed as help; sections: quick-start: Step 3 — align the two views of a stereo | processors-stereo: StereoAligner — align the left and right | processors-colors-image: Introduction | p…
- **q21** (IT) « Come aggiungo uno sfondo nero? »: not routed as help, expected section not found, answer without the expected words; sections: recipes: Choose a file by what it shows | medias: Import a file: copied into the project f | recipes: Add a media file to the media list | recipes: Create, do …
- **q23** (PT) « Como se faz uma transição entre dois clips? »: not routed as help, expected section not found, answer without the expected words; sections: interface-overview: Map of the main window | assistant-actions: Controls: the list of the windows given  | recipes: Render the montage to a video | quick-start…
- **q24** (DE) « Was bedeutet Parallaxe? »: not routed as help; sections: stereoscopy: Depth = parallax | operation-flows: Flows of the effects: add a processor, d | depth-and-3d-conversion: Depth map of a part of a video: clip mad |…

</details>

### Qwen3.5-4B, 4 bits, 2.0.167 (qwen35_4b_4bit_v167)

- Run: id `4B-4bit`, 1 card, options `-Dtde.assistantModelDir=/home/etienne/3Denlive/Models/Qwen3.5-4B`.
- Quantization: 4 bits nf4 (bitsandbytes, double quantization); vision and output layer bf16.
- Status: help waiting.
- Loaded (log of the application): `[AI] Assistant model: Qwen3_5ForConditionalGeneration (hybrid: linear attention, no shared cache)`.
- Plans: exact 98 / 117, actions right 100 / 117; 29.6 s a request.
  - by category: 3d 13 / 14, edit 16 / 16, effect 23 / 24, media 18 / 22, multi 9 / 22, other 9 / 9, project 10 / 10.
  - by language: DE 11 / 12, EN 23 / 30, ES 10 / 10, FR 40 / 50, IT 8 / 8, PT 6 / 7.
- Held-out: exact 21 / 24, actions right 23 / 24; 33.5 s a request.
- Model loaded in 88.8 s on average (each case starts the application again).
- GPU memory: needed 4.4 GB (the highest of the two below); peak reported by the model 4.3 GB; used on its cards (sampled every 2 s, the CUDA contexts included) plans 4.4 GB, heldout 4.1 GB.

**Analysis**

_Written once its three benches have ended._

<details><summary>Plans: the 19 cases not right</summary>

- **d08** (3d, FR) « Crée un titre 3D Vacances et mets-le dans la timeline », actions right, values wrong:
  - expected: `build_3d_model name=* add_to_timeline=true | object shape=text text=Vacances | ...`
  - done: `build_3d_model name=Vacances add_to_timeline=false | object shape=text text=Vacances thickness=0.2 position=0,0,0 color=Red | add_to_timeline name=Vacances`
- **e07** (effect, EN) « The colors of the beach are too dull », actions right, values wrong:
  - expected: `add_processor name=HueSaturation|Vibrance clip=Beach.mp4 | ...`
  - done: `add_processor name=BrightnessContrast clip=Beach.mp4 | set_value key=Brightness value=3500 processor=BrightnessContrast`
- **j01** (multi, EN) « Add the 3D clip to V1 with a 1s fade-in overlapping the V2 clip on its fade-out, and a 1s fade-out », wrong:
  - expected: `select_line line=V1 | add_to_timeline name=3Denlive logo | type key=ClipStartTime text=00:00:19:00 | type key=ClipFadeIn text=00:00:01:00 | type key=ClipFadeOut text=00:00:01:00`
  - done: `select_clip name=Jasmine clip.mp4 line=V2 | type key=ClipFadeIn text=00:00:01:00 | select_clip name=Jasmine clip.mp4 line=V2 | type key=ClipFadeIn text=00:00:01:00 | type key=ClipFadeOut text=00:00:01:00 | select_clip n…`
- **j02** (multi, FR) « Ajoute le clip 3D en V1 avec un fondu d'entrée d'une seconde qui chevauche le clip de V2 pendant son fondu de sortie, et un fondu de sortie d'une seconde », wrong:
  - expected: `select_line line=V1 | add_to_timeline name=3Denlive logo | type key=ClipStartTime text=00:00:19:00 | type key=ClipFadeIn text=00:00:01:00 | type key=ClipFadeOut text=00:00:01:00`
  - done: `select_line line=V1 | add_to_timeline name=3Denlive logo | select_clip name=3Denlive logo line=V1 | type key=ClipStartTime text=00:00:19:00 | select_clip name=Jasmine clip.mp4 line=V2 | type key=ClipFadeOut text=00:00:0…`
- **m14** (media, EN) « Add the two videos ~/v/left.mp4 and ~/v/right.mp4, one per eye », wrong:
  - expected: `add_media layout=left_right path=*`
  - done: `executor[medias,files]: add the video file ~/v/left.mp4 (add_media) | executor[medias,files]: add the video file ~/v/right.mp4 (add_media)`
- **n02** (media, EN) « Put Forest.mp4 on a new line above everything », wrong:
  - expected: `select_line line=V3 | add_line kind=video | select_line line=V4 | add_to_timeline name=Forest.mp4`
  - done: `add_to_timeline name=Forest.mp4`
- **n03** (media, EN) « Add Statue on a new line below all the others », wrong:
  - expected: `select_line line=V1 | add_line kind=video | move_line line=V2 direction=down | select_line line=V1 | add_to_timeline name=Statue`
  - done: `select_line line=V1 | add_line kind=video | select_line line=V2 | add_to_timeline name=Statue`
- **n05** (media, DE) « Setze Forest.mp4 zwischen V2 und V3 », wrong:
  - expected: `select_line line=V2 | add_line kind=video | select_line line=V3 | add_to_timeline name=Forest.mp4`
  - done: `select_line line=V3 | add_to_timeline name=Forest.mp4`
- **x04** (multi, FR) « Crée un projet Test avec un fond rouge et un titre 3D Bonjour », wrong:
  - expected: `save_project_as name=Test | add_background color=Red | build_3d_model name=* add_to_timeline=* | object shape=text text=Bonjour | ...`
  - done: `save_project | add_background color=Red | build_3d_model name=Bonjour add_to_timeline=false | object shape=text text=Bonjour thickness=0.2 position=0,0,0 color=Red`
- **x06** (multi, EN) « Add the video ~/v/dog.mp4, put it on the time lines and convert it to 3D », wrong:
  - expected: `add_media layout=2d path=~/v/dog.mp4 | add_to_timeline name=dog.mp4 | executor`
  - done: `add_media layout=2d path=~/v/dog.mp4 | executor[medias,timeline,model3d]: place the video on the timeline (add_to_timeline) | executor[effects]: convert the video to 3D (processor)`
- **x08** (multi, FR) « Fondu d'entrée d'une seconde et fondu de sortie de deux secondes sur la plage », wrong:
  - expected: `select_clip name=Beach.mp4 line=V2 | type key=ClipFadeIn text=00:00:01:00 | select_clip name=Beach.mp4 line=V2 | type key=ClipFadeOut text=00:00:02:00`
  - done: `select_clip name=Beach.mp4 line=V2 | type key=ClipFadeIn text=00:00:01:00 | select_clip name=Beach.mp4 line=V2 | type key=ClipFadeOut text=00:00:02:00 | select_clip name=Beach.mp4 line=V2 | type key=ClipFadeIn text=00:0…`
- **x09** (multi, PT) « Cria o projeto Praia com fundo azul e guarda », wrong:
  - expected: `save_project_as name=Praia | add_background color=Blue`
  - done: `save_project_as name=Praia | add_background color=Blue | save_project`
- **x11** (multi, FR) « Mets la voix dans la timeline et baisse son volume », wrong:
  - expected: `... | add_to_timeline name=Voice.wav | executor`
  - done: `add_to_timeline name=Voice.wav | add_processor name=Volume clip=Voice.wav | set_value key=Gain value=5000 processor=Volume`
- **x13** (multi, FR) « Tu as mis une planche en bois foncé. Remplace par une planche en bois clair. Déplace le clip au début de V2. », wrong:
  - expected: `executor | select_clip name=3Denlive logo line=V1 | click key=MoveClipUp | type key=ClipStartTime text=00:00:00:00`
  - done: `select_clip name=3Denlive logo line=V1 | click key=MoveClipUp | select_clip name=3Denlive logo line=V2 | type key=ClipStartTime text=00:00:00:00`
- **x14** (multi, FR) « Anime l'objet 3D de manière à ce qu'il fasse un 360° sur la durée du clip. Il vient vers l'avant sans toucher les bords avant de reprendre sa position initiale… », wrong:
  - expected: `edit_3d_clip clip=3Denlive logo rotate=360 axis=y | executor`
  - done: `edit_3d_clip clip=3Denlive logo rotate=360 axis=y | executor[model3d]: move the object forward without touching the borders (edit_3d) | add_processor name=Placer clip=3Denlive logo`
- **x15** (multi, FR) « Importe le vidéo-clip du projet Demos/Remix », wrong:
  - expected: `executor[files]`
  - done: `add_media layout=2d path=Demos/Remix/Heartbeat remix.mp4`
- **x18** (multi, FR) « Ajouter la statue 3D en V2 et animer le clip pour faire un 360 pendant la durée. L'objet vient vers l'avant pendant la rotation, sans toucher les bords de l'im… », wrong:
  - expected: `executor[model3d] | executor | executor`
  - done: `select_line line=V2 | add_to_timeline name=Statue | edit_3d_clip clip=Statue rotate=360 axis=y | executor[model3d]: make the object move forward during the rotation without touching the image borders (edit_3d)`
- **x19** (multi, EN) « Create a new project TestAssistant and import main video clip from project Demos/Remix », wrong:
  - expected: `save_project_as name=TestAssistant | executor[files]`
  - done: `save_project_as name=TestAssistant | add_media layout=2d path=Demos/Remix/Heartbeat remix.mp4`
- **x21** (multi, FR) « Ajoute le clip vidéo en V1 et limite sa durée à 15 secondes », wrong:
  - expected: `select_line line=V1 | add_to_timeline name=Heartbeat.webm | executor`
  - done: `select_line line=V1 | add_to_timeline name=Heartbeat.webm | select_clip name=Heartbeat.webm line=V1 | type key=ClipDuration text=00:00:15:00`

</details>

<details><summary>Held-out: the 3 cases not right</summary>

- **h09** (3d, ES) « Haz que el logo dé tres vueltas durante su clip », actions right, values wrong:
  - expected: `edit_3d_clip clip=Logo3D rotate=1080 axis=y`
  - done: `edit_3d_clip clip=Logo3D rotate=1080 axis=z`
- **h14** (edit, IT) « Taglia la musica a 6 secondi », wrong:
  - expected: `set_time time=00:00:06:00 | select_clip name=Music.mp3 line=A1 | click key=CutAtPos`
  - done: `select_clip name=Music.mp3 line=A1 | type key=ClipDuration text=00:00:06:00`
- **h24** (3d, FR) « Fais tourner le logo deux fois pendant son clip », actions right, values wrong:
  - expected: `edit_3d_clip clip=Logo3D rotate=720 axis=y`
  - done: `edit_3d_clip clip=Logo3D rotate=720 axis=z`

</details>
<!-- reports:end -->

## Measure a model again

- The world, once: `tools/assistant_bench/real/make_world.py` (`-f` makes it again).
- One model, one bench:
  ```sh
  REAL_GPU=0 REAL_JAVA_OPTS="-Dtde.assistantModelDir=$HOME/3Denlive/Models/<folder>" \
    tools/assistant_bench/run_real_bench.sh <id> <plans|heldout|help> [ids, categories or languages]
  ```
  - `REAL_TAG` names the results: `log/real/<tag>/<bench>/`.
  - A case already in `results.jsonl` is skipped: a run stopped goes on.
  - Totals: `tools/assistant_bench/real/summary.py log/real/<tag>/*/results.jsonl`.
- This report: `tools/assistant_bench/real/report.py` (once), or `report.py --watch` started with the queue (the
  report made again at each result, the GPU memory of the jobs sampled; ends with the queue).
  - `tools/assistant_bench/MODELS.html` = this file easier to read (`real/models_html.py`, made again by each report,
    or alone): the results first, tables sorted by a click on a column, scores as bars, the plans by version of the
    code as a chart, the runs folded (a link of a table opens its section), a filter of the runs; light and dark. The analysis of a model:
  `real/notes/<tag>.md`, written by hand once its three benches have ended, included in its section.
- All the models: add them to `real/jobs.json` (write the file whole: the queue reads it again at each turn), compile
  `build_real` (one run of `run_real_bench.sh` without `REAL_NO_BUILD`), then
  `python3 tools/assistant_bench/real/queue.py tools/assistant_bench/real/jobs.json`.
- Packages that only some models need, kept out of the environment of the application, on the `PYTHONPATH` of their
  jobs (`"env"` of a job):
  - `real/world/pylib`: flash-linear-attention 0.6.1, fla-core 0.6.1, einops 0.8.2 (Qwen3.5: kernels of its linear
    attention, else the reference code of transformers, slower; Olala: einops);
  - `real/world/pylib_tv`: torchvision 0.29.2+cu132 (the image processor of Molmo3; without it, Molmo3 reads text
    only).
  - Made by `uv pip install --python <wan-env>/bin/python --target <folder> <packages> --no-deps`.
- Downloads: `hf download <repo> --revision <commit> --local-dir ~/3Denlive/Models/<folder>`, with
  `HF_HUB_DISABLE_XET=1` (the Xet transfer stalled at 67 MB).
- A GGUF model (Bonsai):
  - llama.cpp of ggml-org built with CUDA (`cmake -B build -DGGML_CUDA=ON -DCMAKE_CUDA_ARCHITECTURES=86
    -DLLAMA_CURL=OFF -DCUDAToolkit_ROOT=<cuda> -DCMAKE_CUDA_COMPILER=<cuda>/bin/nvcc`), its `bin` linked as
    `~/3Denlive/Models/llama.cpp/bin`.
  - With glibc 2.43 and CUDA 13.0, nvcc fails on `rsqrt` / `rsqrtf` ("exception specification is incompatible"):
    build with a copy of the toolkit whose `crt/math_functions.h` declares them with `__THROW` when glibc >= 2.43.
  - The `.gguf` of the model and its vision projector `*mmproj*.gguf` in the same folder.
  - The Qwen3-VL GGUF: one folder per quantization, each with its `.gguf` and `mmproj-BF16.gguf` (a hard link
    between the 4B folders):
    `hf download unsloth/Qwen3-VL-4B-Instruct-GGUF Qwen3-VL-4B-Instruct-UD-Q2_K_XL.gguf mmproj-BF16.gguf --revision
    00c00da0690c4b14b5539b02c4ea5d7c9102b35e --local-dir ~/3Denlive/Models/Qwen3-VL-4B-Instruct-GGUF-Q2` (`-Q4`:
    `Qwen3-VL-4B-Instruct-Q4_K_M.gguf`; the 8B: `unsloth/Qwen3-VL-8B-Instruct-GGUF` at
    `b93a7ee713758252c555be4210c00540df954dc2`, `Qwen3-VL-8B-Instruct-UD-Q2_K_XL.gguf`).
- After a change of the gestures of the assistant (`AssistantDriver`, the widgets it drives):
  `tools/assistant_bench/real/driver_test.sh` (the steps done for real without a model, in the sandbox, no card).
- Never use a card the queue holds, not even for a short test: the test of the GGUF made the loading of Gemma 4
  E4B bf16 run out of memory (its case e08, run again).
- A model that needs both cards takes them only when they are free: the queue waits for them and holds the jobs after
  it.

## History of the results: every run, every version of the code

Made by `real/report.py`: do not edit between the markers.
- One row per run (a model on one version of the code: its tag in `real/jobs.json` / `real/references.json`), the
  models in the order of the [results](#results), each from its oldest version to its latest.
- The same columns as the results; "Code tested" = the version of that run; "—" = a bench not run on that version.
- The link of a row = the section of that run in [Report per model](#report-per-model).

<!-- results:begin -->
| Model | Code tested | Plans exact / 117 | Actions right / 117 | Held-out / 24 | Help: all three / 24 | To do kept / 8 | s a request (plans, held-out) | s a help request | Errors / timeouts | Status |
|---|---|---|---|---|---|---|---|---|---|---|
| [Qwen3-VL-4B-Instruct, 4 bits](#qwen3-vl-4b-instruct-4-bits-qwen3vl4b_4bit) | 2.0.148 | 96 / 117 | 101 / 117 | 22 / 24 | 24 / 24 | 8 / 8 | 25.1 | 10.3 | 0 / 0 | done |
| [Qwen3-VL-4B-Instruct, 4 bits](#qwen3-vl-4b-instruct-4-bits-20151-qwen3vl4b_4bit_v151) | 2.0.151 | 98 / 117 | 102 / 117 | 23 / 24 | 23 / 24 | 8 / 8 | 25.1 | 10.7 | 0 / 0 | done |
| [Qwen3-VL-4B-Instruct, 4 bits](#qwen3-vl-4b-instruct-4-bits-20153-qwen3vl4b_4bit_v153) | 2.0.153 | 99 / 117 | 103 / 117 | 23 / 24 | — | — | 25.6 | — | 0 / 0 | done |
| [Qwen3-VL-4B-Instruct, 4 bits](#qwen3-vl-4b-instruct-4-bits-20154-qwen3vl4b_4bit_v154) | 2.0.154 | 102 / 117 | 105 / 117 | 24 / 24 | — | — | 25.7 | — | 0 / 0 | done |
| [Qwen3-VL-4B-Instruct, 4 bits](#qwen3-vl-4b-instruct-4-bits-20156-qwen3vl4b_4bit_v156) | 2.0.156 | 102 / 117 | 105 / 117 | 23 / 24 | — | — | 30.1 | — | 0 / 0 | done |
| [Qwen3-VL-4B-Instruct, 4 bits](#qwen3-vl-4b-instruct-4-bits-20157-qwen3vl4b_4bit_v157) | 2.0.157 | 102 / 117 | 105 / 117 | 24 / 24 | — | — | 27.9 | — | 0 / 0 | done |
| [Qwen3-VL-4B-Instruct, 4 bits](#qwen3-vl-4b-instruct-4-bits-20159-qwen3vl4b_4bit_v159) | 2.0.159 | 105 / 117 | 107 / 117 | 24 / 24 | — | — | 26.1 | — | 0 / 0 | done |
| [Qwen3-VL-4B-Instruct, 4 bits](#qwen3-vl-4b-instruct-4-bits-20162-qwen3vl4b_4bit_v162) | 2.0.162 | 107 / 117 | 109 / 117 | 24 / 24 | — | — | 29.9 | — | 0 / 0 | done |
| [Qwen3-VL-4B-Instruct, 4 bits](#qwen3-vl-4b-instruct-4-bits-20163-qwen3vl4b_4bit_v163) | 2.0.163 | 108 / 117 | 109 / 117 | 24 / 24 | — | — | 27.0 | — | 0 / 0 | done |
| [Qwen3-VL-4B-Instruct, 4 bits](#qwen3-vl-4b-instruct-4-bits-20167-qwen3vl4b_4bit_v167) | 2.0.167 | 108 / 117 | 109 / 117 | 24 / 24 | 24 / 24 | 8 / 8 | 25.3 | 10.5 | 0 / 0 | done |
| [Ternary Bonsai 2.5 27B, Q2_0 GGUF (llama.cpp)](#ternary-bonsai-25-27b-q2_0-gguf-llamacpp-bonsai27b_q2) | 2.0.148 | 93 / 117 | 97 / 117 | 23 / 24 | 24 / 24 | 8 / 8 | 46.7 | 21.5 | 0 / 0 | done |
| [Ternary Bonsai 2.5 27B, Q2_0 GGUF (llama.cpp)](#ternary-bonsai-25-27b-q2_0-gguf-llamacpp-20151-bonsai27b_q2_v151) | 2.0.151 | 98 / 117 | 101 / 117 | 23 / 24 | 24 / 24 | 8 / 8 | 57.3 | 18.9 | 0 / 1 | done |
| [Ternary Bonsai 2.5 27B, Q2_0 GGUF (llama.cpp)](#ternary-bonsai-25-27b-q2_0-gguf-llamacpp-20155-bonsai27b_q2_v155) | 2.0.155 | 100 / 117 | 102 / 117 | 22 / 24 | — | — | 51.1 | — | 0 / 0 | done |
| [Ternary Bonsai 2.5 27B, Q2_0 GGUF (llama.cpp)](#ternary-bonsai-25-27b-q2_0-gguf-llamacpp-20158-bonsai27b_q2_v158) | 2.0.158 | 101 / 117 | 103 / 117 | 23 / 24 | — | — | 45.4 | — | 0 / 0 | done |
| [Ternary Bonsai 2.5 27B, Q2_0 GGUF (llama.cpp)](#ternary-bonsai-25-27b-q2_0-gguf-llamacpp-20162-bonsai27b_q2_v162) | 2.0.162 | 103 / 117 | 105 / 117 | 23 / 24 | — | — | 51.4 | — | 0 / 0 | done |
| [Ternary Bonsai 2.5 27B, Q2_0 GGUF (llama.cpp)](#ternary-bonsai-25-27b-q2_0-gguf-llamacpp-20163-bonsai27b_q2_v163) | 2.0.163 | 103 / 117 | 105 / 117 | 23 / 24 | — | — | 47.3 | — | 0 / 0 | done |
| [Gemma 4 E4B-it, bf16](#gemma-4-e4b-it-bf16-gemma4e4b_bf16) | 2.0.148 | 96 / 117 | 100 / 117 | 23 / 24 | 23 / 24 | 8 / 8 | 33.2 | 15.5 | 0 / 0 | done |
| [Gemma 4 E4B-it, bf16](#gemma-4-e4b-it-bf16-20152-gemma4e4b_bf16_v152) | 2.0.152 | 98 / 117 | 101 / 117 | 23 / 24 | — | — | 34.1 | — | 0 / 0 | done |
| [Gemma 4 E4B-it, bf16](#gemma-4-e4b-it-bf16-20155-gemma4e4b_bf16_v155) | 2.0.155 | 100 / 117 | 102 / 117 | 23 / 24 | — | — | 35.7 | — | 0 / 0 | done |
| [Gemma 4 E4B-it, bf16](#gemma-4-e4b-it-bf16-20160-gemma4e4b_bf16_v160) | 2.0.160 | 103 / 117 | 105 / 117 | 23 / 24 | — | — | 36.9 | — | 0 / 0 | done |
| [Gemma 4 E4B-it, bf16](#gemma-4-e4b-it-bf16-20163-gemma4e4b_bf16_v163) | 2.0.163 | 103 / 117 | 105 / 117 | 23 / 24 | — | — | 35.2 | — | 0 / 0 | done |
| [Qwen3-VL-4B-Instruct, bf16](#qwen3-vl-4b-instruct-bf16-qwen3vl4b_bf16) | 2.0.148 | 99 / 117 | 100 / 117 | 21 / 24 | 24 / 24 | 8 / 8 | 27.8 | 11.6 | 0 / 0 | done |
| [Qwen3.5-4B, 4 bits](#qwen35-4b-4-bits-20167-qwen35_4b_4bit_v167) | 2.0.167 | 98 / 117 | 100 / 117 | 21 / 24 | — | — | 31.5 | — | 0 / 0 | help waiting |
| [Gemma 4 E4B-it, 4 bits](#gemma-4-e4b-it-4-bits-gemma4e4b_4bit) | 2.0.148 | 97 / 117 | 100 / 117 | 23 / 24 | 24 / 24 | 8 / 8 | 32.1 | 13.0 | 0 / 0 | done |
| [Qwen3-VL-4B-Instruct, Q4_K_M GGUF (llama.cpp)](#qwen3-vl-4b-instruct-q4_k_m-gguf-llamacpp-qwen3vl4b_q4_gguf) | 2.0.148 | 96 / 117 | 99 / 117 | 22 / 24 | 24 / 24 | 7 / 8 | 30.1 | 7.7 | 0 / 0 | done |
| [Qwen3.5-4B, bf16](#qwen35-4b-bf16-qwen35_4b_bf16) | 2.0.148 | 93 / 117 | 100 / 117 | 21 / 24 | 24 / 24 | 8 / 8 | 31.2 | 13.8 | 0 / 0 | done |
| [Qwen3-VL-2B-Instruct, bf16](#qwen3-vl-2b-instruct-bf16-20167-qwen3vl2b_bf16_v167) | 2.0.167 | 92 / 117 | 99 / 117 | 22 / 24 | 24 / 24 | 4 / 8 | 23.0 | 7.3 | 0 / 0 | done |
| [Qwen3.5-9B, bf16](#qwen35-9b-bf16-qwen35_9b_bf16) | 2.0.148 | 92 / 117 | 96 / 117 | 21 / 21 run | 24 / 24 | 8 / 8 | 129.2 | 53.6 | 0 / 9 | held-out ended with exit -15 (21 / 24) |
| [Qwen3-VL-2B-Instruct, 4 bits](#qwen3-vl-2b-instruct-4-bits-20167-qwen3vl2b_4bit_v167) | 2.0.167 | 91 / 117 | 99 / 117 | 22 / 24 | 23 / 24 | 4 / 8 | 22.3 | 7.3 | 0 / 0 | done |
| [Gemma 4 E2B-it, bf16](#gemma-4-e2b-it-bf16-20167-gemma4e2b_bf16_v167) | 2.0.167 | 89 / 117 | 95 / 117 | 23 / 24 | 23 / 24 | 8 / 8 | 28.9 | 11.1 | 0 / 0 | done |
| [Gemma 4 E2B-it, 4 bits](#gemma-4-e2b-it-4-bits-20167-gemma4e2b_4bit_v167) | 2.0.167 | 89 / 117 | 93 / 117 | 21 / 24 | 23 / 24 | 8 / 8 | 29.5 | 12.2 | 0 / 0 | done |
| [Qwen3-VL-4B-Instruct, UD-Q2_K_XL GGUF (llama.cpp)](#qwen3-vl-4b-instruct-ud-q2_k_xl-gguf-llamacpp-qwen3vl4b_q2_gguf) | 2.0.148 | 87 / 117 | 95 / 117 | 21 / 24 | 16 / 24 | 8 / 8 | 34.8 | 9.4 | 0 / 1 | done |
| [Qwen3-VL-8B-Instruct, 4 bits](#qwen3-vl-8b-instruct-4-bits-qwen3vl8b_4bit) | 2.0.148 | 87 / 117 | 87 / 117 | 22 / 24 | 24 / 24 | 8 / 8 | 34.0 | 31.6 | 0 / 2 | done |
| [Qwen3-VL-8B-Instruct, UD-Q2_K_XL GGUF (llama.cpp)](#qwen3-vl-8b-instruct-ud-q2_k_xl-gguf-llamacpp-qwen3vl8b_q2_gguf) | 2.0.148 | 84 / 117 | 88 / 117 | 23 / 24 | 23 / 24 | 6 / 8 | 29.7 | 8.8 | 0 / 1 | done |
| [Qwen3.5-2B, bf16](#qwen35-2b-bf16-20167-qwen35_2b_bf16_v167) | 2.0.167 | 72 / 117 | 79 / 117 | 15 / 24 | 23 / 24 | 7 / 8 | 35.4 | 11.4 | 0 / 0 | done |
| [Qwen3.5-0.8B, bf16](#qwen35-08b-bf16-20167-qwen35_08b_bf16_v167) | 2.0.167 | 39 / 117 | 46 / 117 | 9 / 24 | 18 / 24 | 1 / 8 | 34.0 | 8.1 | 0 / 0 | done |
| [SmolVLM2-2.2B-Instruct, bf16](#smolvlm2-22b-instruct-bf16-20167-smolvlm2_2b_v167) | 2.0.167 | 13 / 117 | 15 / 117 | 3 / 24 | 16 / 24 | 4 / 8 | 53.6 | 21.3 | 0 / 0 | done |
| [SmolVLM2-500M-Video-Instruct, bf16](#smolvlm2-500m-video-instruct-bf16-20167-smolvlm2_500m_v167) | 2.0.167 | 3 / 117 | 3 / 117 | 0 / 24 | 4 / 24 | 3 / 8 | 55.4 | 45.6 | 0 / 0 | done |
| [SmolVLM2-256M-Video-Instruct, bf16](#smolvlm2-256m-video-instruct-bf16-20167-smolvlm2_256m_v167) | 2.0.167 | 1 / 117 | 1 / 117 | 0 / 24 | 4 / 24 | 0 / 8 | 30.5 | 16.8 | 0 / 0 | done |
| [Mistral Small 4 (API), mistral-small-2603](#mistral-small-4-api-mistral-small-2603-mistral_small4) (decisions drawn) | 2.0.165 | 88 / 117 | 93 / 117 | 22 / 24 | 24 / 24 | 8 / 8 | 35.5 | 8.4 | 0 / 0 | done |
| [Mistral Small 4 (API), mistral-small-2603](#mistral-small-4-api-mistral-small-2603-mistral_small4_v167) (decisions drawn) | 2.0.167 | 29 / 48 run | 31 / 48 run | — | — | — | 41.2 | — | 0 / 0 | a subset of the plans: the 48 cases of several tasks and the failures of 2.0.165 (build made before the last fix of 2.0.167, a file already in the library) |
<!-- results:end -->
