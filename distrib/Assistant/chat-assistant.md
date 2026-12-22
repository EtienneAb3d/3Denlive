# The chat assistant

## Where it is

- Below the main toolbar:
  - 3De logo + bubble: this documentation in the central panel (click again: monitor)
  - text field (whole width)
  - Stop (red square)

## How to use it

- Field at the bottom right of the window (right third). Click in it: discussion above it (75 % of the window height), greeting. Click elsewhere: hidden (kept while working).
- Type a question or a request, Enter.
  - Shift + Enter: new line. Up / down: line before / after.
- A request = 3 steps:
  1. read the documentation needed
  2. compute the values with the tools of the application (calls in violet, nothing changed)
  3. gestures with those values
- Question (help: "how do I...", "what is...", "where is...") → text answer from the documentation, in the language
  of the question, nothing done
  ([help and actions: one base](chat-assistant.md#knowledge-graph)).
- A request asked politely ("Can you add a fade in...?", "Peux-tu ...?", "Kannst du ...?") is a request: done, not
  explained (unless it asks to explain).
- Request → plan done at once **on the interface only, as the user would**:
  - violet cursor glides to each control, violet frame, ring at each click
  - texts typed, sliders dragged
  - each step listed (✓ done, ✗ failed)
  - no other power than these gestures
- Something missing (file, clip...) → the assistant asks.
- Stop (or Esc): interrupts at once.
- While the assistant works, the discussion shrinks to its last 5 lines, at the same place (monitor and
  panels visible), with its field and Stop; back to its place at the end ("Done").
- While the assistant works, the interface is its own:
  - clicks and keys of the user refused (said once in the discussion)
  - still usable: the discussion, its field, Stop (or Esc), the questions left to the user (save before...)
  - to take the hand back: Stop
- End of a request: "Done" in the discussion; nothing else after it.
  - a part not done: said on its own line, the other parts go on
- Mouse wheel over the discussion: scroll back.

## The AI model of the assistant

- Three models offered (GGUF files, Apache-2.0), each with the graphics memory (VRAM) it needs:
  - Qwen3-VL-4B-Instruct Q8_0: 7 GB (the best)
  - Gemma 4 E4B-it Q4_0: 5 GB
  - Qwen3-VL-2B-Instruct + LoRA Q4_K_M: 4 GB; also on the CPU (5 GB of RAM, slow)
    - = the 2B + an adapter trained on the decisions of 3Denlive (35 MB, delivered with the application), used for the
      decisions only
- Engine: llama.cpp on every computer (NVIDIA CUDA, Apple Silicon Metal, Vulkan, CPU), downloaded with the first model.
  - Too old a system (Linux before Ubuntu 22.04, macOS before 13.3) or an engine that does not start: chat disabled, the field says why.
- Default ("Automatic"): the best that fits in the free GPU memory (7 GB: 4B, 5 GB: Gemma, 4 GB: 2B + LoRA).
  - No GPU fits: the 2B + LoRA on the CPU if 5 GB of RAM (slow); else chat disabled (field says why).
- Chosen in the settings: "AI assistant model" ([Model of the AI assistant](settings-and-hdr.md#model-of-the-ai-assistant)).
- With every model the work is shared between an ORCHESTRATOR (code + closed decisions) and an
  EXECUTOR (the model, one tool per turn):
  1. Plan (orchestrator): the request cut into tasks (one change each), shown as a list updated while they are done
     (☐ ▸ ✓ ✗); the action of each by a choice in a list (open, save, add a file, background, put on the time lines,
     delete, move a clip, cut, fade, effect, undo...).
  2. Execute: a task the code understands is done by steps it builds (checked: the project before / after; undone
     only when the code sees it wrong, never on a doubt of the model); any other
     task goes ALONE to the executor (also a task that says "it" / "its" for what the task before made: it gets what
     was done), with the tools of its action only, and stops as soon as the task is seen done
     ([do only the task](assistant-actions.md#do-only-the-task)). A question is answered from the documentation, in a few lines.
     A media put on a line gets in the same task its start (a time, or computed from another clip: after it, during
     its fade out) and its fades; a part that would repeat the part before is decided again, never called done.
  3. Control (orchestrator): at least one gesture for a change; the project must have changed; the effect of the task
     seen when it can be (a media more, a clip more...). A second attempt only when the first did not do the task; a
     task that worked is never done again (a doubt is reported).
  4. Report (code, never the model): "Done", or "Done, except: <task> (<reason>)".
- The executor of a task:
  - gets only: the task, a short state of the project, and the cards of the tools of its groups (a few lines each:
    [tool cards](assistant-actions.md#the-tool-cards-of-the-executor));
  - answers ONE line per turn: `STEP <tool> ...`, `DONE`, `FAIL <reason>`, `ASK <question>` or `ANSWER <text>`
    (it cannot write a report);
  - acts alone: the questions of the application that have a default answer (copy a file into the project...) are
    answered by the driver itself after each step, and the end of the request says "Decisions taken by default";
    ASK only for a value missing that no tool finds ([act alone](assistant-actions.md#act-alone));
  - a step is checked by the code (tool of the task, required parameters, not a save / opening / undo / deletion the
    task does not ask), run as visible gestures, its result goes into the next turn;
  - it stops as soon as the code sees the task done (no "what next?" after an import that worked);
  - a change already done repeated again and again = nothing left to do: the task ends there (never a second attempt);
  - FAIL / DONE only after a step was tried; ASK after two steps; a task that only reads ends with ANSWER;
  - a continuation the task asks for ("add the video to the time lines") is a goal ticked by the code: DONE refused
    until done; one it does not ask for is told as NOT ASKED.
- A question for the user (a value still missing after two steps) is asked at the end: the other tasks of the request
  are done first, only those that depend on the task asking (its "it", an aspect of its 3D change) wait for the answer;
  the next message answers it.
- A question about the application: answered from the documentation of its topics, in a few lines.
- Effect added: checked on the images without / with it; doubtful → message.
- Downloaded at the first request (asked, 4 to 18 GB, `~/3Denlive/Models/`).
- Stays loaded until another AI model needs the memory.
- Runs on the computer only.
- Other model: [Model of the AI assistant](settings-and-hdr.md#model-of-the-ai-assistant).

## Knowledge graph: one base for the help and for the actions

- One base for both functions of the assistant: knowing how to answer a question = knowing where the information is
  to do the thing in place of the user.
- `AssistantGraph` (made by the code from the application, no model, a few ms), from the general to the specific:
  - the documentation: each section of these files, linked to what it describes (help keys, processors, settings,
    gestures written in it), its file, its topics; the [Quick Start](quick-start.md) = the general entry;
  - actions of the assistant, functions / values of `api.py`, processors, their settings and directions
    (more / less / to the end), the controls with their place (clip panel, main toolbar, header of the media list:
    "AI", palette; K row of each effect);
  - their names in the 6 languages (language files of the interface);
  - the everyday words of [vocabulary.md](vocabulary.md) (6 languages);
  - the medias of the project by name and by kind, with their clips.
- The words of a request linked to its things (all languages; quantities derived: "two turns" = 720 degrees,
  "twice as fast" = 200 %, "half speed" = 50 %). From them:
  - **a request to do something**: facts given to each decision
    (`"Einblendung" = fade in: "Fade in" of the clip panel (key ClipFadeIn) -> action fade`);
  - **a request for help**: the sections that describe those things, plus the sections whose words and headings
    match the question (in English); the answer is written from them only.
- A request for help (a question: how, what, why, where) = one question, never split into actions; rewritten in
  English for the search; nothing done.
- The words of the user win over the English of the split (a request of one task, not in English):
  - the task names a thing that acts that the request does not say, the request one that the task does not name
    → the word of the task replaced by the English of the word of the user;
  - "Ausblendung" (fade out) translated "fade-in" → "fade out"; "Guarda o projeto" translated "open the project"
    → "save"; "Rendi ... più fredda" translated "render" → "cooler";
  - not for two names of one thing ("Öffne" = the button Open, "open the project" = the function: the same action).
- A color of the palette named by the words (6 languages: "blanc", "weiß", "white"...) = the color of a background
  or color clip, chosen by the code; never a fact (a "bluer" image is not a color clip).
- A layout of a file named by the words ("one per eye", "SBS", "side by side", "crossed views") = the layout of the
  import, chosen without a decision; two files one per eye = ONE import with both (`right=`).
- A media named in the language of the request, its file named in another one ("la plage", "la spiaggia" = Beach.mp4;
  "the forest" = Forêt.mp4): found; the words of the names of the medias are translated into the language of the
  request and into English once per session.
  - Also for a request of several tasks, when a task keeps the word of the user ("make the spiaggia colder").
  - A name written with a capital (not German) is a name, not that word: "the project Praia" is not the beach.
- A word of a request of several tasks that names what another task does ("enregistre" = the save of the last task)
  belongs to that task only: never given as a hint to the other tasks.
- A task that only gives again a value the task before used ("turn the logo all the time" then "one turn every 5 seconds",
  the turn already made in 5 s) = done by it.
- A task whose change the steps of the task before already made (the same effect, the same setting in the same
  direction), whatever that task said = done by it: never a second change, never another action instead.
- The state of the project says when a 3D model turns all the time ("turns all the time: a turn in 5.0 s"): checked
  after the change, seen by every decision.
- A task that says again what the task before did (other words, the same setting: "colder" then "bluer") = done by it;
  never undone.
- A later task that the steps of the tasks before already did (a request cut into too many tasks: "a gold sphere on a
  marble column" built whole by the first) = done, not done a second time.
- The action the words name and the action the model chose differ → a duel between the two, the winner kept, only when
  the words of the user name that action too (the English of a task may hold an action never said: "open the beach
  video" for "Torna o vídeo da praia mais vivo"):
  - "cut the clip at 5 seconds" = Cut at position (`cut_clip`), not its duration;
  - "create a project named X" = the project saved under that name (`save_project_as`), not a color clip;
  - the words alone are not followed ("move the logo towards the viewer" = a change of the 3D object, not a move);
  - a duel tied (the model picks a place in the list, not an option) = the action the words name: "una sfera d'oro su
    una colonna di marmo" = a 3D object of the modeler (sphere, cube, cylinder, cone, torus, pyramid, column), not an AI
    generation.
- "Create the project X ... and save it": the creation (saved under X) and the save at the end are two tasks, both done;
  a project is saved under a name only when the task says it.
- A media put on the time lines goes on a line only when the words name one (V2, "the audio line", "a new track",
  "between V1 and V2", "above"); "put it in the timeline" names none: added as is, no line chosen. A later task that
  says "the new line" = the line this request made.
- An import whose request also says to put the file on the time lines, in the same task ("add the video X and put it
  in the timeline") = the import, then the clip on its line (line, start, fades as said); not when a later task places it.
- A file imported or a 3D object made goes on the time lines only when the words name them (timeline, time lines, a line
  V1 / A2, a track, the montage, in the 6 languages); "Add the two videos left.mp4 and right.mp4, one per eye" = the
  library only.
- Two clips named in one task ("put the beach on the same line as the color"): the clip chosen is the one the task acts
  on (moves, cuts, fades), not the one it compares with; a close choice is asked again clip by clip in those words
  ("must the clip X be moved by the task?"); the lines it may go to are given with the clips they hold ("the same line
  as the color" = the line of Color).
- A choice the model makes by the place of the options in its list (the two orders disagree: "V1" listed third, then
  "V2" listed third) = each option asked alone ("On which line must the media go? Is it V1?"); when those answers are
  just as close, the first choice is kept.
- Words that name the end of a setting ("mute", "silence", "black and white", "no color": [vocabulary.md](vocabulary.md))
  = that setting to its end (Gain 0, Saturation -100 %), never a partial change; "lower the volume", "a bit quieter" =
  a partial change.
- A placement or a move does the fades its task names: "add the 3D clip to V1 with a fade-in and a fade-out" = put it
  on V1 with its fades, not a fade of a clip already there.
- "it", "its" of a task = what the task before made, unless a thing is named before it in the same task ("a fade-in
  overlapping the V2 clip on its fade-out": its = the V2 clip).
- "Put it on the time lines" right after an import = the file just imported.
- One 3D object described in several parts ("a gold sphere on a marble column") = ONE model built, even when the request
  is cut into a task per part.
- A 3D object holds only what the request describes for it: a background, a project asked in the same request are
  other tasks, never objects of the model.
- The material of an object = what the request says for it ("light wood" = a light wood texture, never a dark one
  such as walnut); the object found by its shape: a flat box = the board, the plate, the panel; a long thin one = the
  bar, the column ("a text in brushed aluminium on a light wood board": the text brushed aluminium, the board light wood).
  - Each object gets ITS material, never the material the request gives another object of the model.
- A fade-in that overlaps another clip (a cross-fade) also places its clip: it starts where the other one starts its
  fade out (or overlaps its end by the seconds said).
- The material of a 3D object written by the model: whole words of a texture name ("red" is not in "Colored
  terrazzo"); a color of the palette among other words ("color, red") = that color.
- The material of a new 3D object of a request of several tasks: from its own task only (the red of "a red background
  and a 3D title" is the background's, not the title's).
- The texture of a part of an existing 3D model ("replace the dark board by a light one"): done by the assistant itself:
  the part chosen among the objects of the model (their shapes, their textures of now), the texture chosen as for a new
  object, then `edit_3d_model target=<part> texture=<name>`, checked in the model afterwards.
- A word the assistant misreads: add it to [vocabulary.md](vocabulary.md), on the row of its concept, in its
  language. A missing answer: a section in the file of its function.
- Options: `-Dtde.assistantGraph=off` (no facts), `split` (also the English words inside the request for its split:
  measured worse on the real application); `-Dtde.assistantRag=decide` (help from whole topics chosen by the model).

## Word meanings: the glossaries and the choice of a meaning

- One glossary per language: `glossary-en.md`, `glossary-fr.md`, `glossary-de.md`, `glossary-es.md`,
  `glossary-it.md`, `glossary-pt.md` (about 220 meanings each: project, medias, time lines, clips, cuts and joins,
  fades and transitions, speed, sound, colors, image effects, framing, composition, stereoscopy, depth maps, 3D
  objects, AI tools, playback, rendering, montages, HDR).
- A row = one meaning of its terms: the words, the meaning, its context words, the thing of the application
  (`Graph` column: a control, a setting, an effect, an action, or a notion `concept:<id>`), its definition.
  - A word of several meanings has several rows, the usual meaning first.
  - Context starting with `!`: that meaning only when one of its context words is in the request ("make it 3D" is a
    conversion only with a photo / video / film named).
  - Context `@effect` / `@thing`: an effect / a media must be named ("remove the effect" vs "remove the clip").
- Read by the knowledge graph with [vocabulary.md](vocabulary.md): an expression matches only with all its words, in
  their forms (plural, verb endings); never inside a file path or a file name.
- Choice of a meaning, before the request is cut into tasks:
  - a word whose meanings lead to different actions ("Coupe" = cut in two / shorten; "Einblendung" = fade in /
    title; "fond" = background / at the back; "Déplace" = move a clip / move a 3D object): the model chooses among
    its meanings, with the state of the project and the screenshot, both orders of the options, and "none" (a name,
    a text to write);
  - the usual meaning is replaced only when the model is sure (0.9) AND a context word of the other meaning is in the
    request; a meaning judged nearly impossible (below 0.02) is no longer proposed;
  - the meanings kept are given to the decisions as facts ("the most probable meaning here"), and to the split
    (the English of a word of the user written next to it).
- Help: "what does X mean?" answered from the definition of X in the glossary of the language of the question.
- A line the split invents (V1 / A2 in a task, not in the request) is dropped from the task.
- Words that name nothing: the French "son" right before a word ("pendant son clip" = its clip, not the sound); a
  plural of a noun is not the verb of the same root ("colores" is not "colorear", "colori" not "colorare").
- "vers l'avant", "toward the viewer", "nach vorne"... = a 3D object comes forward, only with a 3D object, logo, title,
  model or a turn named (context `!`): "move the clip forward by 2 seconds" is a move in time.
- A word misread: add or move its row in the glossary of its language (the usual meaning first), or give the other
  meaning a context.
- Options: `-Dtde.assistantGlossary=off` (no glossary), `-Dtde.assistantSenses=off` (no choice of a meaning),
  `-Dtde.assistantPrecheck=on` (each planned step judged before it runs, the action decided again when it is not the
  task: off by default, not measured yet).

## The request cut into tasks: checks by the code

- The request is cut into tasks (one English line each) by the model; the code then checks the cut with the knowledge
  graph, never by asking the model:
  - a line that points back ("rotate it 360°") at the same change of a 3D object as the line before ("animate the 3D
    logo"): one change, joined;
  - a line of only values of the change before ("complete one full rotation in 5 seconds" after "rotate the logo
    continuously"), or naming nothing that acts ("on the media Beach.mp4"): joined into the line before;
  - a line naming another media of the project than the line before: a task of its own, never joined;
  - a line changing two settings ("make the beach warmer and a bit brighter"): cut, one setting per task;
  - a color no word of the request says, in a task that creates (a 3D title, a background, a color clip): removed
    (the cut copied the red of an example);
  - a kind of thing (a 3D title, a sound, a video) or a color the request says and no task says: the request cut again
    without the meanings of its words; the cut that loses fewer is kept.
- Save at the end of a request ("... et enregistre"): done again when a change came after the last save.
- 3D change: a word of coming forward with a 3D object ("vers l'avant", "toward the viewer") = the aspect "comes
  forward" without asking.
- Texture of a part replaced ("remplace la planche sombre par une claire"): the texture of now is not among the
  choices.
- Executor: what the model writes after a step (a comment in brackets, words after a line V2 or a number) is left
  out; a value that is the `<...>` example of a card is refused as missing.

## Coder mode: the request written as code

- Test mode, off by default (`-Dtde.assistantCode=on`); the default = orchestrator + executor above.
- The request becomes a short Python code against the API of the application (`api.py` of this folder):
  - `api.py` = the window by parts (project, library, time lines, monitor, other), their functions, the objects
    (Media, Line, Clip, Effect) and their methods, each parameter explained.
  - The project is given as Python variables: `beach` (a media), `beach_v2` (its clip on V2), `V1`, `A1` (lines).
- Steps of a request:
  1. Code written by the model, several versions at once (one pass); each run on a copy of the project; the version
     most of them give is kept; a version that fails → the error given back, written again.
  2. Checked against the request by closed decisions, in one pass: each value of a list of the API (layout,
     setting, direction, amount, axis) chosen from the request; a line, a start, a duration the user did not say → removed.
  3. Each call made by its gestures, in order; after each one the project read again must be as expected; else the
     model writes the rest from the project of now, else "Done, except".
- What the code cannot do (render, AI generators, an animation that is not a turn) → `do_in_interface()`, done by
  the executor; a question → `answer()`.
- A new function of the application usable by the coder = its function in `api.py` and its gestures in
  `AssistantCoder` (the same set of changes).

## Limits of the assistant

- Reads the controls of the windows (texts, help, values).
- To see: captures the monitor or the window.
- No system dialog in 3Denlive: questions, file / folder / color choosers = own windows, filled by the assistant.
- Long computations (renderings, AI) in their own windows.
- Knowledge = this folder.

## Discussions: previous, new, saved with the project

- Bar below the discussion: previous / new ("+") / next, "n / N".
- New discussion: previous exchanges forgotten.
- Saved with the project (`<project>_Assistant.json`), at each save and after each request; read at opening.
- Quit / open another project: unsaved project / discussions → save offered.
- Curved arrow right of a user message: question back into the field.
- Text selectable (double click = message), Cmd / Ctrl + C, right button menu ("Copy the whole discussion").
