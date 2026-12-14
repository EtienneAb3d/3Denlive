- What this row is: a model of an API, in the table apart of the models whose decisions are drawn (not ranked with
  the models read in the way of Jevify), not a model of the application.
  - Mistral Small 4 (`mistral-small-2603`), served by the API of Mistral; run on 2.0.165 (`build_real_165`), the
    same cases, sandboxes and screenshots as the local models, no card.
  - The relay `real/api_proxy.py` (outside the sandbox) holds the key.
  - Decisions drawn 2 x 10 times at the temperature of the readout: the API gives no logprob, so a probability is a
    part of 20 draws (steps of 0.05), and the same prompt does not give the same draws.
  - No grammar: a line of the executor is checked, then drawn again when wrong.
  - Its "s a request" includes the network.
- Results on 2.0.165:
  - plans: 88 / 117 exact, 93 with the right actions;
  - held-out: 22 / 24 (h11, h24);
  - help: 24 / 24 (routed, documentation, answer), requests to do kept 8 / 8, 8.4 s a question;
  - no harness error, no request stopped; 43.7 s a request on the plans, 27.4 s on the held-out.
  - The 4B 4 bits on 2.0.163, the nearest version measured: 108 / 117, 24 / 24.
- Requests of one task: nearly as good as the 4B.
  - By category (Mistral / the 4B on 2.0.163): p 10 / 10, m 12 / 14, t 13 / 13, e 23 / 24, o 7 / 8, n 5 / 5,
    c 2 / 2.
  - It passes two cases the 4B fails: t13 ("Mets la plage sur la même ligne que la couleur") and x09.
- Requests of several tasks: far worse (x 6 / 13, j 1 / 5, d 9 / 14).
  - Its split cuts finer: 184 tasks for the 117 plans against 148 for the 4B, and 52 requests in several tasks
    against 27.
    - Example: "Crée un titre 3D Bonjour en rouge" -> "create a 3D title Bonjour" / "set the color to red". The color
      was lost: the second task was decided as an auto rotation (spin 0.45 / turn 0.3 / other 0.25).
  - A later task said done by the tasks before (`doneBefore()`, `DONE_BEFORE_P` 0.75) where nothing of it was done:
    - "save the project" after a deletion 0.875 (x01, x12), after a speed 0.85 (x02);
    - "add a fade-in transition" after a brightness 0.75 (x03);
    - "create a 3D title Bonjour" after a background 0.775 (x04);
    - "place the video on the timeline" after its import 0.797 (m06);
    - "perform a 360° rotation" after an auto rotation 0.85 (d02, h11, h24).
    - The 4B gives these 0.001 to 0.5: its decisions are sharp, a part of 20 draws is not.
  - The same effect added twice for one change said in two tasks: "Rendi la spiaggia più fredda, più blu" gave two
    ColorTemperature (e09).
- What its failures taught (2.0.167, general, see CLAUDE.md):
  - `doneBefore()` is asked only when a step of the operation of the task was done before (`ACTION_STEPS`).
  - A line that only points back by a pronoun is joined to the line before (`joinReferring()`).
  - An effect a task before added is changed, not added again (`effectsNow`).
  - A file named by the name of a media of the library is not imported again.
  - Measured on Mistral, 48 cases of several tasks and failures (`mistral_small4_v167`): 22 -> 29 / 48 exact.
  - Queued on the Qwen3-VL-4B 4 bits (`qwen3vl4b_4bit_v167`, `build_real_167b`).
- Counted wrong but right, as for the other models: x15 / x19 (the remix its montage uses), x06, x11, x21.
- Cost of the runs (`log/real/mistral_small4/api_usage.jsonl`, the subset of 2.0.167 and the test case included):
  10590 calls, 11.2 M prompt tokens (3.5 M from the cache of the API), 0.41 M output tokens, no retry, no error.
  - About 32 000 to 40 000 prompt tokens a case of the plans: a screenshot of 1280 x 720 counts about 1230 tokens.
