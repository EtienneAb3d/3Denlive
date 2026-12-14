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
