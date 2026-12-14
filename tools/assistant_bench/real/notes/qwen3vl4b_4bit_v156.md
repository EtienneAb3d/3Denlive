- Results on 2.0.156, against 2.0.154:
  - plans: 102 / 117 exact (102), 105 with the right actions (105);
  - held-out: 23 / 24 (24): h07 lost;
  - no harness error, no request stopped; 29.5 s a request on the plans (25.9; CPU probes ran beside it).
- What each change of 2.0.156 did:
  - the end of a setting named by the words: e14 "Mute the music" right (Gain 0; failed on every version before);
    also used by h02 "black and white" (right before too);
  - "its main video" for the file a project uses: x19 now takes the remix its montage uses (0.9998 / 0.996; the
    original .webm before), counted wrong (the case expects the executor);
  - "it" after an import placed by the code: not used by the 4B (its split writes one line for m06);
  - the clip chosen from the words of the user alone (request of one task): e01 lost ("Rends la plage un peu plus
    lumineuse": Beach.mp4 0.511 / Color 0.489, per candidate Color 0.882 against 0.667) and h07 lost ("Passe la
    plage au ralenti": Music.mp3 0.68 in one order), e06 not gained (Color again). Withdrawn in 2.0.157: on the CPU
    at full precision the same decisions gave 58 -> 59 / 60, the 4 bits do not follow.
- Its failures left (as on 2.0.154 but e14, plus e01): t13, e06 (the split translates "la plage" as "the range"),
  d04, d10, x03, x13, x17, and the right results counted wrong x06, x09, x11, x15, x18, x19, x21.
