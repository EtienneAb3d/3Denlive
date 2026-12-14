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
