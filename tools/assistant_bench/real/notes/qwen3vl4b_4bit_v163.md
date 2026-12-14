- Results on 2.0.163 (the material of THIS object, a cut keeps both parts, a start named by the words, a color of the
  palette by its name), against 2.0.162:
  - plans: 108 / 117 exact (107), 109 with the right actions (109);
  - held-out: 24 / 24 (24);
  - no harness error, no request stopped; 26.8 s a request on the plans (30.1), 27.3 s on the held-out (29.7).
- Plans gained: d06 (the red of the title written `#FF0000` given as the Red of the palette); none lost.
- x13 "Tu as mis une planche en bois foncé. Remplace par une planche en bois clair. Déplace le clip au début de V2."
  now right in the application: the board "Light knotty pine" by the code, the clip moved up to V2, its start 0
  typed ("THE START NAMED BY THE WORDS"); counted wrong only because the bench expects the executor for the board.
- Its only real failure left: t13 "Mets la plage sur la même ligne que la couleur", split "place the color on the same
  line as the plage": the color moved up to V2. Replayed on the CPU (4B fp32), "Which clip must be moved?" without the
  line of the task (the request of the user and the facts, "plage" = Beach.mp4, given): still Color 0.98 (6 other
  moves of the bench unchanged): not a fix.
- Counted wrong but the result is right: x06 (the conversion to 3D done by the code), x09 (the save at the end), x11
  (the volume lowered by the code), x13 (above), x15 / x19 (the remix its montage uses), x18 (the turn by the code, the
  rest by one executor task), x21 (the duration of 15 s).
- In effect: 116 / 117 plans and 24 / 24 held-out right on the application.
