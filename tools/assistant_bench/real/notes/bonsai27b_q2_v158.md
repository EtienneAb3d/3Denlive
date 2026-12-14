- Results on 2.0.158 (the fixes of 2.0.156 to 2.0.158), against 2.0.155:
  - plans: 101 / 117 exact (100), 103 with the right actions (102);
  - held-out: 23 / 24 (22): h02 back ("Pon la playa en blanco y negro": the end of the setting named by the words,
    no longer a decision at 0.8498 under `END_P`); h14 still ("Taglia la musica a 6 secondi" read as a length);
  - no harness error, no request stopped; 49.0 s a request on the plans (53.2), 41.7 s on the held-out (49.1).
- Plans gained: d11 ("Crea una sfera d'oro su una colonna di marmo": the three tasks of one 3D model joined, one model
  built), x04 ("Crée un projet Test avec un fond rouge et un titre 3D Bonjour": the 3D title written from its task
  alone, no red plane).
- Plan lost: d10 ("Créer un clip 3D avec un texte "3Denlive" en alu brossé incrusté dans une planche en bois clair").
  Bonsai wrote the right texture for the board, "Light knotty pine"; the check of a written texture of 2.0.158
  refused it (yes 0.07 / something else 0.61) and the kind of its surface was chosen for "the cube": brushed 0.81,
  the material of the text. On the CPU the 4B gives about 0.5 to that check for any wood texture (no signal);
  2.0.160 describes the object by its proportions ("the cube (flat: a board, a plate or a panel)") and the other
  objects of the model: wood 1.00 for the 4B on the CPU.
- Its failures left:
  - d04 ("Lass das Logo ständig drehen, eine Umdrehung in 5 Sekunden"): the spin right (72 degrees per second), then
    "set the rotation duration to 5 seconds per turn" a task of its own, "done by the tasks before" 0.541, decided
    again as a Speed effect on the 3D model (refused); 2.0.159 / 2.0.160: a task that only gives a value the task
    before used is done by it (the acting nodes of its own action only: "duration" is the duration of a clip for the
    graph);
  - t04, h14: "cut X at N seconds" read as a length;
  - x13, x17: its executor asks instead of deciding (x13: 2.0.159 no longer gives "Déplace" to the task of the board);
  - d08, j01, j02, x06, x09, x11, x14, x15, x18, x19, x21: as on 2.0.155 (most of them right results counted wrong).
