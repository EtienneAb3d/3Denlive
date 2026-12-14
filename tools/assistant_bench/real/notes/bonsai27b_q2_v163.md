- Results on 2.0.163 (the material of THIS object, the cut keeps both parts, the start named by the words),
  against 2.0.162:
  - plans: 103 / 117 exact (103), 105 with the right actions (105): none gained, none lost;
  - held-out: 23 / 24 (23): h14 again ("Taglia la musica a 6 secondi" read as a length);
  - no harness error, no request stopped; 48.7 s a request on the plans (53.1), 46.0 s on the held-out (49.8).
- The fixes of 2.0.163 fired, without changing the count:
  - d10 (the board of "texte en alu brossé incrusté dans une planche en bois clair"): asked for THIS object, brushed
    0.585 / wood 0.380 in the choice, then 0.531 / 0.465 asked per option: not decisive, brushed kept (0.91 on
    2.0.160 for Gemma; the softer decisions of Bonsai stay near a tie);
  - t04 "cut the skiing video to 8 seconds": the duel clip_time 0.712 / cut_clip 0.288 (the split wrote "cut ... to
    8 seconds", a length in English too);
  - x13: "THE START NAMED BY THE WORDS" for "move the clip to the beginning of V2" (the yes / no skipped), but the
    extraction "the new start time of the clip in seconds (NONE when the task gives no time)" answered NONE: the
    clip moved to V2, its start not typed. Fixed in 2.0.164 (the extraction without its NONE, "said in words: the
    beginning, the start = 0").
- d11 "Crea una sfera d'oro su una colonna di marmo" counted right, but the sphere is marble: the generation wrote
  the right textures (the column "White marble", the sphere "Brushed gold"), both refused by `confirmed()` (yes 0.14
  and 0.11: the yes / no of Bonsai is soft), then the kind of surface chosen stone for both (0.98 for the sphere: no
  option of a kind shows gold). Studied after it (the written texture shown in its category).
- Counted wrong but the result is right: d08, j01, j02, x06, x09, x11, x15, x19, x21, x14 and x18 (as on 2.0.162).
