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
