- Results on 2.0.163 (the fixes of 2.0.161 to 2.0.163), against 2.0.160:
  - plans: 103 / 117 exact (103), 105 with the right actions (105);
  - held-out: 23 / 24 (23): h14 "Taglia la musica a 6 secondi" again, split "cut the music to 6 seconds" and read as
    a length (`ClipDuration` 6 s; the duel with the words cut_clip: clip_time 1.000);
  - no harness error, no request stopped; 36.2 s a request on the plans (35.6), 34.3 s on the held-out (38.2).
- Plans gained: e09; lost: x13 (counted wrong, the result is right).
  - e09 "Rendi la spiaggia più fredda, più blu": the word "spiaggia" the split copied into its two tasks is read in
    Italian (2.0.162): Beach.mp4 for both, no longer the color background.
  - x13 "Remplace la planche sombre par une claire et déplace le clip au début de V2": done whole by the code now:
    `edit_3d_model target=Cube 2 texture=Pale planks` (the texture of a part of the model, 2.0.161), then the move
    with its start 0 (2.0.163); the bench expects the executor for the board.
- Its failures left (5 real ones):
  - t04, x07 "Corta el vídeo del esquí a los 8 segundos" / "Corta el vídeo a los 4 segundos y borra la música": a cut
    read as the end of the clip (`ClipEndTime`); the duel with the words cut_clip: clip_time 0.943 / 0.988 (the
    descriptions of 2.0.163, "both parts stay on the time lines", did not move it on the real application);
  - d10 "Créer un clip 3D avec un texte \"3Denlive\" en alu brossé incrusté dans une planche en bois clair": the board
    written "Light knotty pine" refused by `confirmed()` (0.48), then the kind of surface of the board chosen brushed
    metal (asked per option: brushed 0.993, wood 0.173): the brushed aluminum of the text on the board too ("THIS
    object" of 2.0.163 measured 4 -> 7 / 8 on the CPU in fp32, not on this case in bf16 on the GPU);
  - x18: the turn and the placement done by the code; its executor, for "move towards the front during the rotation",
    flails for 10 turns: `edit_3d_clip ... scale=0.5,1.0,1.5` refused as a list (2.0.162), then other trials.
- Counted wrong but the result is right: d08, j01, j02 (the logo at 19-24 s with its fades of 1 s, the clip selected
  again between the steps), x06, x09, x11, x13 (above), x15 / x19 (the remix its montage uses), x21.
