- Results on 2.0.151 (the fixes of 2.0.149 to 2.0.151), against 2.0.148:
  - plans: 98 / 117 exact (96), 102 with the right actions (101);
  - held-out: 23 / 24 (22): h14 "Taglia la musica a 6 secondi" gained by the duel with the words (clip_time 0.81 ->
    cut_clip 0.95); h10 (a "capriole" of the logo given to the executor) still wrong;
  - help: 23 / 24 answers (24), routed and documentation 24 / 24, 8 / 8 requests to do kept. q24 "Was bedeutet
    Parallaxe?" answered right ("der horizontale Versatz eines Punktes zwischen linken und rechten Blickwinkel"), but
    the words expected are "Ansicht / links / rechts": counted wrong; the answer also adds steps nobody asked (import a
    file, a "Grain_parallax" field).
  - no harness error, no request stopped.
- Time and memory unchanged: 26 s a request on the plans, 11 s on the help; peak 3.7 to 3.9 GB reported by the model,
  4.6 GB on the card.
- Plans gained: e01 (its clip choice changes from run to run: Beach 0.94 / 0.44 in the two orders this time, no tie), m14 (one file per eye: `add_media
  layout=left_right ... right=`), p01 (the duel "create a new project": a tie by position, the assignment then gave the
  color clip to the other task); lost: e24.
  - e24 "Torna o vídeo da praia mais vivo, cores mais vivas": the split wrote "open the beach video" (the example
    'Ouvre Demo7...' of its prompt copied) + "make the colors more vivid"; the duel processor 0.518 / open_project 0.482
    and the assignment (a repeat counts 0.5) gave the first task the opening. 2.0.152: the duel only for an action the
    words of the user name.
- The same probabilities by position in both orders (p01, j05): first taken for a defect of the batches (2.0.151);
  asked one by one they were the same again: the model answers a position, its bf16 logits round both gaps alike
  (see "What the benches favor", point 10).
- Its failures left that 2.0.152 addresses: m06, m08, x06, x11 (a line chosen when the words name none: V2 0.71, "none"
  0.0003), x09 (the creation of the project sent to the executor, then saved under the name "guarda").
- Against Bonsai on 2.0.151 (98 / 117 both): right where Bonsai fails d08, d11, j02, n03, t04, x04, x14; fails where
  Bonsai is right d10, e06, e14, e24, m08, t13, x03.
