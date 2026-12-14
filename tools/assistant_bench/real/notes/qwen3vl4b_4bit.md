- Results on 2.0.148:
  - plans: 96 / 117 exact, 101 with the right actions;
  - held-out: 22 / 24;
  - help: no fault (24 / 24 on the three criteria, 8 / 8 requests to do kept);
  - no harness error, no request stopped.
- Time: 25 s a request on the plans, 10 s on the help. GPU: peak 4.3 GB reported by the model.
- The fix of the sliders (2.0.148) changed nothing for this model:
  - the 19 plans and 10 held-out with a `set_value` were run again: the same results, the sliders now really moved;
  - the only change is e01, which now fails; see below.
- e01 changes from run to run. "Rends la plage un peu plus lumineuse":
  - the split left "plage" in French ("make the plage brighter");
  - the clip choice was a near tie that depends on the order of the options: Beach 0.88 in one order, Color 0.90 in
    the other;
  - the average gave Color by 0.51 / 0.49.
- 3 plans counted wrong look right. The bench expects the executor for them, but the code now does the task:
  - x11: Volume set to 50 %, for "lower its volume";
  - x18: the statue placed and its 360° turn made by the code, the move forward given to the executor;
  - x21: the duration typed as 15 s.
  - With them: about 99 / 117.
- Held-out:
  - h14 ("Taglia la musica a 6 secondi") is ambiguous: the duration was set to 6 s instead of a cut at 6 s. The clip
    starts at 0, so the result is the same as a cut followed by deleting the end;
  - h10: "capriola" (somersault) became "capriole", so the turn was given to the executor as a vague motion.
- Most failures come from the split of the request into English tasks, not from the screen:
  - names left untranslated or translated wrongly: "la plage" became "the plage" (e01) or "the range" (e06), and the
    clip was then a toss-up between the two orders of the options;
  - subject and object swapped (t13: "the color on the line of the beach" for the reverse);
  - two actions merged into one task, the second lost: "add it and put it on the time lines" (m06, x06);
  - a task lost: x13 (replace the board), x17 (open the project found);
  - "Einblendung" (fade in) taken for "brighter" (x03).
- "One video per eye" (m14) cannot succeed, for any model:
  - `add_media layout=left_right` types only the left file;
  - the chooser of the right view then stays open;
  - this model imported the left file as parallel, then the right one as left + right.
- The other tasks of the request pull the action of a task (p01, x09): "create a new project X" was decided as a
  color clip (0.97) when the same request asks for a background. The project was never saved.
- Some choices follow the order of the options. They are averaged over both orders, and the average still lands on
  the wrong option. The file to import (x15, x19): the remix used by the montage got 0.78 in one order, the original
  0.95 in the other; the original was imported.
- Lines and values:
  - j01: V2 instead of V1;
  - m08: V2 selected first, so the clip went after Beach;
  - e14: "mute" set to 20 % instead of 0;
  - d10: Walnut, a dark wood, for "light wood";
  - d04: a 5° rotation added after the spin.
- The decisions stay sharp with the screenshot: 85 % of the choices at 0.99 or more, 69 % of the yes / no. See
  "What the benches favor".
