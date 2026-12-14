- Results on 2.0.159, against 2.0.157 and 2.0.156:
  - plans: 105 / 117 exact (102, 102), 107 with the right actions (105, 105): the best of all the runs;
  - held-out: 24 / 24 (24, 23);
  - no harness error, no request stopped; 26.1 s a request on the plans (CPU probes beside it).
- Gained: d04, d10, e01, e06. Lost: x04.
- What each change of 2.0.158 / 2.0.159 did:
  - the names of the medias in the language of the request: "plage" = Beach.mp4 (FR), "Strand" (DE); e01 "Rends la plage
    un peu plus lumineuse" (split "make the plage brighter"): Beach.mp4 0.99998 in the choice of the clip (a tie by
    position 0.488 / 0.512 before); e06 "Mets la plage en noir et blanc" (split "set the range to black and white"):
    the fact of the request still names Beach.mp4, right;
  - a task that only gives a value the task before used: d04 "Lass das Logo ständig drehen, eine Umdrehung in 5
    Sekunden": the second task "one full rotation every 5 seconds" is the same as the spin (logged "ONLY VALUES THE
    TASK BEFORE USED": 5 among the results "a turn in 5.0 s"), no Speed effect any more; the spin checked by the code;
  - the material of a texture written and refused chosen again from the request (2.0.158): d10 "un texte en alu brossé
    incrusté dans une planche en bois clair": the board written Walnut, refused, then Pale planks (a light wood); right;
  - the 3D model of a request of several tasks written from its task alone (2.0.158): x04 "Crée un projet Test avec un
    fond rouge et un titre 3D Bonjour" LOST: from "create a 3D title Bonjour" alone the 4B copies the example of the
    documentation (recipes.md: the board of "3D text inlaid in a wooden board", the same objects, sizes and places),
    and the material, chosen from the whole request, makes the board and the title red (the background of another
    task). Fixed in 2.0.161 (the material from its own task; the example of the documentation: a title alone first).
- Its failures left:
  - t13 "Mets la plage sur la même ligne que la couleur": Beach.mp4 chosen right, moved UP to V3 (the lines offered
    without their clips; "même ligne" read as the button MoveClipUp). Fixed in 2.0.160;
  - x13 "Remplace par une planche en bois clair. Déplace le clip au début de V2": the board task no longer takes the
    move (2.0.159), but goes to the executor, which asks the user the name of the texture: the question ends the
    request, the move never done. Fixed in 2.0.161 (the texture of a part of a model by the code; a question waits for
    the end of the other tasks);
  - x03 "Mach das Strandvideo heller und füge eine Einblendung hinzu": the split adds "open the beach video" (the
    example 'Ouvre Demo7...' of its prompt), whose steps are those of the brightness: the second task, decided again,
    puts the beach on the time lines once more. A filter of the tasks whose action the words of the user do not name
    was measured on 186 tasks of 85 splits: 25 real tasks dropped (backgrounds, "add the voice to the timeline", "find
    the project"): not done;
  - x17 (the executor asks), x18 (the move forward during the turn: the executor);
  - right results counted wrong: x06 (Depthmap), x09 (the save at the end), x11, x15 / x19 (the remix the montage
    uses), x21.
