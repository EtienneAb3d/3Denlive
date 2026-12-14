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
