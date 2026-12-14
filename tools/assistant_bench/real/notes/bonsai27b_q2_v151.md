- Results on 2.0.151 (the fixes of 2.0.149 to 2.0.151), against 2.0.148:
  - plans: 98 / 117 exact (93), 101 with the right actions (97): as many as the Qwen3-VL-4B in 4 bits on 2.0.151;
  - held-out: 23 / 24 (the same; h14 "Taglia la musica a 6 secondi" still a duration instead of a cut);
  - help: no fault (24 / 24 on the three criteria, 8 / 8 requests to do kept);
  - one request stopped: h02 (plan right) waited 9 min after the verification of its only task, nothing logged; the
    stacks of the threads are now written at a timeout (`<id>_threads.txt`, 2.0.152).
- Time and memory unchanged: 48 s a request on the plans, 16-19 s on the help; peak 10.6 GB on one card.
- Gained: e06, e09, m02, m14 (one file per eye: `add_media layout=left_right ... right=`), n02 (the line options
  named by their place); lost: none.
- Against the Qwen3-VL-4B in 4 bits on 2.0.151:
  - right where the 4B fails: d10, e06, e14, e24, m08, t13, x03;
  - fails where the 4B is right: d08, d11, j02, n03, t04, x04, x14.
- Its failures left:
  - n03 "Add Statue on a new line below all the others": cut into "add a new line below all the others" + "add Statue on
    the new line"; the first did all; the second, the clip already on the new bottom line V1, became a move to V3
    (0.66, the options not saying which line was new); its "done by the tasks before" 0.468 (< 0.75). 2.0.152: the line
    made by the request is said in the options of a move.
  - d11 "Crea una sfera d'oro su una colonna di marmo": the first task built both objects; "create a marble column" went
    to the executor and the placement became `add_processor Placer` (refused on a 3D model): "done by the tasks before"
    not reached either.
  - t04 "Corta el vídeo de esquí a los 8 segundos": clip_time 0.570 against cut_clip; the duel with the words chose
    clip_time 0.663 as well.
  - x09 "Cria o projeto Praia com fundo azul e guarda": the duel corrected "add a blue background" (save_project 0.501
    -> add_background 0.652), the request still wrong on another step; in 2.0.152 that duel is not held ("fundo" is
    not a word of a background in `vocabulary.md`: it also means "at the back").
  - j01 / j02, d08: the right state with other steps (the fades typed one task each; a 3D title put on the time lines
    by `add_to_timeline` instead of `build_3d_model add_to_timeline=true`): counted wrong by the bench of steps.
- Its decisions stay softer than those of the Qwen3-VL (see "What the benches favor"): the thresholds set on the Qwen
  (`DONE_BEFORE_P` 0.75, `END_P` 0.85) are reached less often.
