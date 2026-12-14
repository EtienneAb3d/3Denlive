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
