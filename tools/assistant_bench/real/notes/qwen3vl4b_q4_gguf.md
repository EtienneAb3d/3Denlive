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
