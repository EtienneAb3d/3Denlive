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
