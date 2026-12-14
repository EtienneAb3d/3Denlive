- Results on 2.0.160 (the fixes of 2.0.156 to 2.0.160), against 2.0.155:
  - plans: 103 / 117 exact (100), 105 with the right actions (102);
  - held-out: 23 / 24 (23): h14 "Taglia la musica a 6 secondi" again, read as a length (`ClipDuration` 6 s);
  - no harness error, no request stopped; 35.6 s a request on the plans (34.7), 38.2 s on the held-out (36.6).
- Plans gained: m06, t13, d04, x04; lost: d10.
  - m06 "Aggiungi il video ~/Video/gara.mp4 e mettilo nella timeline": "mettilo" = the media the task before imported,
    placed by the code (2.0.156), no longer by the executor.
  - t13 "Mets la plage sur la même ligne que la couleur": the lines of the move offered with their clips ("line V1,
    the bottom one, the line of Color", 2.0.160): Beach.mp4 moved down to V1.
  - d04 "Lass das Logo ständig drehen, eine Umdrehung in 5 Sekunden": its second task "set the rotation duration to 5
    seconds for one revolution" only gives the value the task before used (spin 72 = a turn in 5.0 s): "the same",
    without the model (2.0.159, the numbers of the results read as words in 2.0.160).
  - x04 "Crée un projet Test avec un fond rouge et un titre 3D Bonjour": right for the bench, but the title is still
    red (the color of the background of another task; fixed in 2.0.161: the material from its own task).
  - d10 lost: "Créer un clip 3D avec un texte \"3Denlive\" en alu brossé incrusté dans une planche en bois clair":
    the generation wrote the board right ("Light knotty pine"), `confirmed()` refused it (yes 0.002, "something
    else" 0.04: the user did not say that exact name), then the kind of surface of "the cube (flat: a board, a
    plate or a panel)" chosen "brushed" (0.75 / 0.99 in the two orders): the brushed aluminum of the text given to
    the board too.
- Its failures left (5 real ones):
  - d10 (above: the material of one object given to another);
  - e09 "Rendi la spiaggia più fredda, più blu": split into "make the spiaggia colder" / "make the spiaggia bluer";
    the translation of the names of the medias (2.0.159: beach = spiaggia) is a label in Italian, the English tasks
    were linked in English only, and for a request of several tasks the medias of the request are left out: no fact
    "spiaggia" = Beach.mp4; Beach.mp4 0.95 listed second, a near tie, then Color asked per candidate (0.666 against
    0.553): the colder effect on the color background (fixed in 2.0.162: a word the split copied from the request
    into the task is read in the languages of the request);
  - t04, x07, h14: "cut X at N seconds" read as its end or its length (`ClipEndTime`, `ClipDuration`; the duel with
    the words cut_clip: clip_time 0.994 / 0.998);
  - x18: its executor, its task done, gives `edit_3d_clip forward=` the list of values of the card of `try_3d`
    (`0.1,0.2,0.3`), refused twice (2.0.162: no real values in that card; a list refused with the name of `try_3d`).
- Counted wrong but the result is right: d08 (the title placed by its own task), j01 and j02 (the logo at 19-24 s
  with its fades of 1 s; j02 typed a start 0 before 19), x06 (the conversion to 3D done by the code), x09 (the save
  at the end asked: "e guarda"), x11 (the volume lowered by the code), x15 / x19 (the remix its montage uses), x21
  (the duration of 15 s).
