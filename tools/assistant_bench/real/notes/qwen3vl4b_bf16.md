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
