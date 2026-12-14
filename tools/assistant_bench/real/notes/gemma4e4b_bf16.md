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
