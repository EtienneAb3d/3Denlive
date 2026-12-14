- Results on 2.0.155 (the fixes of 2.0.152 to 2.0.155), against 2.0.151:
  - plans: 100 / 117 exact (98), 102 with the right actions (101): as many as Gemma 4 E4B on 2.0.155;
  - held-out: 22 / 24 (23): h14 again ("Taglia la musica a 6 secondi" read as a length), h02 lost;
  - no harness error, no request stopped (h02 was stopped at 600 s on 2.0.151: its monitor black from the opening);
    53.2 s a request on the plans (48.1; CPU probes ran beside it), 49.1 s on the held-out (66.4).
  - The reader error at the opening ("this.sync.decoder" is null, fixed in 2.0.155): 0 case, 10 on 2.0.151.
- Plans gained: m06 (no line asked when the words name none), n03 (the line made by the request said in the options
  of a move); none lost.
- h02 "Pon la playa en blanco y negro": "How far does the task change this setting?" none 0.845 / 0.855, 0.8498 on
  average, under `END_P` 0.85: Saturation set to -500. Its decisions are softer than those of Qwen3-VL (0.99999);
  2.0.156 takes the end of a setting when the words name it ("black and white" = Saturation to -100 %) without asking.
- Its failures left:
  - d11 "Crea una sfera d'oro su una colonna di marmo": split into "create a gold sphere" / "create a marble column" /
    "place the gold sphere on the marble column", all three build_3d_model (0.98, 0.97, 0.90); that action is given
    to one task only, so the first got "other" (its executor imported invented files gold_sphere_left.png) and the
    third a processor. 2.0.157 joins the tasks of one 3D model.
  - d04: the spin of one turn in 5 s split in two tasks, the second turned 360 degrees over the clip; 2.0.157 names
    a speed in the option of an endless turn.
  - its executor asks instead of deciding: x13 (the texture of the board refused without `target=`, then "What is
    the exact name of the light wooden texture to use?"), x17 ("What is the exact name of the project about the
    sea?" after two searches).
  - t04, h14: "cut X at N seconds" read as a length (as Gemma).
  - x04: a red plane added to the 3D title (as Gemma).
- Counted wrong but the result is right: d08, x06, x09, x11, x15 / x19 (the remix its montage uses), x21, j01 and j02
  (the logo at 19-24 s with its fades of 1 s: start typed after the fades), x14 / x18 (the turn done, the coming
  forward sent to the executor as two tasks / one).
