- Results on 2.0.162 (the fixes of 2.0.159 to 2.0.162), against 2.0.158:
  - plans: 103 / 117 exact (101), 105 with the right actions (103);
  - held-out: 23 / 24 (23): h14 again ("Taglia la musica a 6 secondi" read as a length, `ClipDuration` 6 s);
  - no harness error, no request stopped; 53.1 s a request on the plans (49.0), 49.8 s on the held-out (41.7).
- Plans gained: d04, x17; none lost.
  - d04 "Lass das Logo ständig drehen, eine Umdrehung in 5 Sekunden": its second task only gives the value the
    task before used (a turn in 5.0 s): "the same" without the model (2.0.159 / 2.0.160).
  - x17 "Find the project about the sea and open it": the question of the executor ("What is the exact name of the
    project about the sea?") kept for the end of the request (2.0.161), then answered.
- Fired without changing the count: x13 "Tu as mis une planche en bois foncé. Remplace par une planche en bois clair.
  Déplace le clip au début de V2." The board given "Pale planks" by the code (2.0.161, `materialSteps()`: Cube 2,
  Walnut -> Pale planks), no longer a question of the executor; the clip moved up to V2, but its start not typed:
  "does the task say the new start time?" 0.23 for "move the clip to the beginning of V2" (2.0.163: the start named
  by the words). x04: the title "Bonjour" alone, no longer red (2.0.161).
- Its failures left (3 real ones):
  - d10: the board written "Light knotty pine" (right), refused by `confirmed()`, then its kind of surface chosen
    "brushed" (the aluminum of the text) (2.0.163: the material of THIS object);
  - t04: "cut the ski video at 8 seconds" read as its length (`ClipDuration`) (2.0.163: the description of the cut
    says both parts stay);
  - x13: above.
  - d11 counted right, but the gold sphere got "White marble": no option of the kind of surface names gold (to do).
- Counted wrong but the result is right: d08 (the title placed by its own task), j01 and j02 (the logo at 19-24 s
  with its fades of 1 s; j02 typed again the fade out of 1 s the clip of V2 already had), x06 (the conversion to 3D
  done by the code), x09 (the save at the end asked: "e guarda"), x11 (the volume lowered by the code), x15 / x19 (the
  remix its montage uses), x21 (the duration of 15 s); x14 and x18 (the turn by the code, the rest split into two
  executor tasks instead of one).
