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
