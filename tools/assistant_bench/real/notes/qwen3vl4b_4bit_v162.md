- Results on 2.0.162 (the fixes of 2.0.160 to 2.0.162), against 2.0.159:
  - plans: 107 / 117 exact (105), 109 with the right actions (107);
  - held-out: 24 / 24 (24);
  - no harness error, no request stopped; 30.1 s a request on the plans (26.1), 29.7 s on the held-out.
- Plans gained: x03, x04, x17; lost: d06 (right).
  - x03 "Mach das Strandvideo heller und füge eine Einblendung hinzu": the split still invents "open the beach video"
    (done as the brightness of Beach.mp4); "make the video brighter", the same steps, is now "made by the steps of the
    task before" (2.0.162, `madeNodes()`): no second clip of the video put on the time lines. Also fired on e18.
  - x04 "Crée un projet Test avec un fond rouge et un titre 3D Bonjour": ONE text object, no board copied from the
    example of the recipe, not red (2.0.161).
  - x17 "Find the project about the sea and open it": the question of the executor kept for the end (2.0.161).
  - d06 "Crée un titre 3D Bonjour en rouge": the title written `color=#FF0000`, the Red of the palette, expected by its
    name (2.0.163: a hexadecimal color of the palette given by its name).
- Its failures left (2 real ones):
  - t13 "Mets la plage sur la même ligne que la couleur": the split swapped the roles ("place the color on the same
    line as the plage"), the color moved up to V2 (0.96 for the moved clip): a role inverted by the translation, not
    seen by the graph (both medias named);
  - x13: the board given "Light knotty pine" by the code (2.0.161, no longer a question), the clip moved up to V2,
    its start not typed ("does the task say the new start time?" 0.0007 for "move the clip to the beginning of V2";
    2.0.163: the start named by the words).
- Counted wrong but the result is right: x06 (the conversion to 3D done by the code), x09 (the save at the end), x11
  (the volume lowered by the code), x15 / x19 (the remix its montage uses), x21 (the duration of 15 s), x18 (the turn
  by the code, the rest by one executor task).
