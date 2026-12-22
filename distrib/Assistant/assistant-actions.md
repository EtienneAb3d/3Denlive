# Actions of the assistant

- Answer = compact line format only (no JSON, no markdown).
- First line starts with ANSWER, QUESTION or ACTIONS.

## The three kinds of answers

- **Language**: texts for the user (after ANSWER, QUESTION, ACTIONS) always in the user's language, never
  English if the user writes in another one. Translate the examples.

1. Help ("how do I...", "what is..."): `ANSWER` + text (several lines allowed).

   ```
   ANSWER Click the + button above the media list, then ...
   ```

2. Detail missing for an action (which file, clip, value, option): `QUESTION`.

   ```
   QUESTION Which video do you want to convert to 3D: Beach.mp4 or Forest.mp4?
   ```

3. Everything clear: `ACTIONS` + one sentence for the user, one step per line, then `LOOK` or `DONE`.

   ```
   ACTIONS I add Beach.mp4 to the time lines and convert it to 3D.   (in the language of the user)
   add_to_timeline name=Beach.mp4
   add_processor name=Depthmap
   LOOK
   ```

- Step line: action, id of its control if any, then `key=value` parameters.
  - `click c12`, `type c20 text=3Denlive`, `select c31 item=Walnut`, `set_value c40 value=5000`
  - a value may hold spaces (runs up to the next `key=`)
- Steps done in order; a failed step stops the rest (reason given).
- `DONE`: request complete after these steps.
- `LOOK`: need to see again (window / panel opens, new controls) → `[Result of your actions] ...` + new controls,
  then answer again.

## Controls: the list of the windows given at each turn (ids, keys, help)

- Each turn: one line per control of the visible windows:

```
cA button "" icon=record.gif key=Render help="Render the montage to a video file..." en="..."
cB textfield value="00:00:01:00" key=Clock help="..."
cC combo label="View mode:" selected="Anaglyph" items=["Anaglyph", "Side by side", ...]
cD textfield label="Name:" value="New project"
cE checkbox "Show the depth map" checked=false
cF slider "B" value=50 min=0 max=100 key=...
cG tree items:  "Brightness / contrast" name=BrightnessContrast ...
cH area "time lines: ..."
```

- cA, cB... = EXAMPLES ONLY. Real ids: `c` + number (`w` + number for a window), valid for that turn only.
- `key` = help key (stable, any language). `help` = help text (user's language). `en` = English.
- Documentation names the buttons by their key.
- `area` = drawn by the application (media list, time lines, monitor): use the gestures on the drawn parts.

## The principle: gestures of a user, windows and dialogs of the application

- **The assistant drives the interface in place of the user. No other power.**
- Every step = a user gesture: click, double click, typing, item chosen, slider dragged, scroll.
- Animated: violet cursor, violet frame, ring at the click. The user sees everything.
- Work as a user: open windows / panels, fill fields, click buttons.
- Gesture opening a window or changing panels → end with `LOOK`.
- Windows of the application (save, settings, rendering, AI, processors): `type` fields, `select` combos, `check`
  checkboxes, `set_value` sliders, then `click` buttons (Save, OK...).
- Field: `label="Name:"` = text before it. Modal window: fill and close it first.
- No system dialog; own windows:
  - **Question** (message, Yes / No / Cancel / OK): `click` the button matching the request; not said → the default
    (the one that loses nothing), and say it ([act alone](assistant-actions.md#act-alone)). Ask only without default.
  - **File chooser** ("Open a file" / "Save a file"):
    - "Places:" combo, "Folder:" field (Enter goes there), "Up", "New folder"
    - table: `..` = parent, `[ name ]` = folder, then files
    - "File name:" field, "Type:" combo, Cancel / Open (Save)
    - paths RELATIVE to `~/3Denlive` (empty = `~/3Denlive`; outside: absolute)
    - fastest: `type` the path into "File name:" (Enter opens)
    - else `select` a place, `open_item` folders, `open_item` the file
    - table: max 40 rows listed → type the path for a big folder
  - **Folder chooser** ("Choose a folder"): `type` the path into "Folder:", `click` "Choose".
  - **Color chooser** ("Choose a color"): named swatches (click: help = name + value; double click = chosen),
    R, G, B (0..255), # (hex, `000000` = black), Cancel / OK.

## Gestures on the controls

| Gesture | Fields | Does |
| --- | --- | --- |
| `click` | `id` | click a button, icon, checkbox (toggle), radio |
| `double_click` | `id` | double click |
| `type` | `id`, `text`, `enter` (default true) | click a field, select its text, type, Enter |
| `select` | `id`, `item` | item of a combo, list, tree (folders opened), table, tabs; exact or contained text |
| `open_item` | `id`, `item` | double click an item (open, add) |
| `check` | `id`, `value` (true / false) | checkbox / radio set if not already |
| `set_value` | `id` (or `key`), `value`, optional `processor` | slider dragged (min..max), or number field typed; `processor=<Class>`: its panel opened by its title when closed (the selected clip) |
| `key` | `key`, optional `id` or `on` (`timelines`, `medias`) | `Enter`, `Escape`, `Delete`, `Space`, `Tab`, a character; `key key=Delete on=timelines` deletes selected clips ([shortcuts](timelines.md#keyboard-shortcuts)) |
| `close_window` | `id` (`w` id) | close a secondary window (never the main one) |
| `wait` | `ms` | wait (max 10000) |
| `capture` | `what` (`monitor` / `window`), optional `time` | image for the assistant with the next message; max 4 per turn, numbered |

- A window screenshot comes with every turn anyway.
- After a processor is added or set: image WITHOUT / WITH it.

## The three steps of a request: documentation, computation with the tools, gestures

1. **Documentation**: topic and sections needed ([README](README.md)).
2. **Computation with the tools** (MCP-like server; nothing changed, no image). One `CALL` line each:
   - `CALL Objects3D.fit clip=<media> at=middle fill=0.9 by=forward`: forward for 90 % of the frame, no edge
     (whole turn if spinning)
   - `CALL Objects3D.extent clip=<media> at=middle scale=1 1.2 1.4`: part of the frame + edges per value
   - `CALL Placer.fit clip=<media> fill=0.5`: slider S for half the frame
   - `CALL Placer.box clip=<media> s=-3000 0 2000`: place per value
   - `CALL <ImageProcessor>.light clip=<media> <param>=<slider values>` (Curves, Vibrance, Sharpen, Vignette...):
     luminance, dark / bright parts, saturation, white
   - `CALL measure clip=<media> at=start,middle,end`, `CALL describe name=<media>`
   - files: `CALL list_folder path=...`, `CALL find_files name=... kind=video`, `CALL file_info path=...`,
     `CALL read_text path=...`, `CALL view_folder path=<folder>`, `CALL view_file path=<image>`,
     `CALL sample_video path=<video> count=4` (images at the next turn), `CALL project name=<project>`
   - Size / edges goal ("no edge", "fill", "half") → tool `fit` (forward may be negative), never guessed.
   - CALLs and decision never in the same answer: decide after the results.
   - Processor not on the clip yet = no tools: add it first.
   - Then `DECIDED <values and gestures>`, or `NONE`.
3. **Gestures**: decided values set on the interface (the user can redo them). Trying values on the interface
   only when no tool computes them.

## When to capture the monitor or the window (capture)

- Controls list = texts and values, not images.
- `monitor`: check an effect (brightness, colors, depth, alignment, crop, transparency); choose a value from the
  image; question about the image.
- `window`: unclear window / panel; see time lines or media list; step that did not work.
- Several times: `capture what=monitor clip=<media> at=start,middle,end` (max 4).
  [Check a change](assistant-actions.md#check-a-change).
- HDR monitor: images brought to SDR by the HDR sigmoid ("NORMALIZED").
  - Light scale compressed: brightest parts near white without clipping.
  - Judge brightness relatively; white ≠ overexposed. [HdrCompression](processors-colors-image.md#hdrcompression).
- Not at every step: a capture costs time.

## Check a change, undo a wrong one (measure, capture, undo)

- **Size goal** ("fill without touching edges", "half", "as big as possible"): computed.
  - `edit_3d_clip clip=<media> at=middle fill=0.9`; `by=forward` to come toward the viewer, else by scale.
- At a time (`at=`): `scale`, `forward` = ABSOLUTE, from the clip start:
  - `forward=0.3` = 30 % nearer than at start; `forward=0.1` = less; same value again = no change; `0` = as at start
  - `scale=1.2` = 1.2 x the size at start
- No time: `scale` multiplies every key.
- Each 3D change reports "NOW: it takes 87 % of the frame, inside": read it.
- Compare values first: `try_3d clip=<media> at=middle forward=0.1,0.2,0.3,0.4,0.5` (or `scale=0.8,0.9,1.1,1.2`).
  - Only `try_3d` takes several values; `edit_3d_clip` takes ONE (a list is refused).
  - All at once, nothing changed: size, edges (whole turn if spinning), depth; ends with the largest value
    touching no edge.
  - Then the change ONCE with it. No captures, no trial and error.
- After a change (size, place, depth, keys), check before DONE:
  1. `measure clip=<media> at=start,middle,end`. Per time:
     - place in the frame (x, y, w, h %)
     - touches / goes out of an edge, or **NOT VISIBLE**
     - depth: parallax, in front of / on / behind the screen
     - comparison with the first time (size x1.12, more in front, touches an edge)
  2. **Judge each part of the request.** Ex. "slightly forward, no edge, back at the end":
     - middle bigger + more in front, a little (x1.05..x1.3)
     - middle: no TOUCHES AN EDGE
     - end = start
     - **All met → DONE.** Do not change a good result.
  3. To see: `capture what=monitor clip=<media> at=start,middle,end`. Trust `measure` first.
  4. **A part not met**: undo **only the change that made it**: `undo count=N` (N = changes since it).
     - `undo count=1` undoes the `forward`; keys added before stay.
     - Then redo it another way / value. Never repeat the same change (it adds up). `redo count=N` = back.
  5. Nothing works: say what blocks, with the measures.
- Key frames: [Settings and key frames](processors.md#settings-and-key-frames).

## Gestures on the parts drawn by the application

| Gesture | Fields | Does |
| --- | --- | --- |
| `add_media` | `layout`: `2d` (default), `parallel` (side by side, MPO), `crossed`, `left_right` (two files), `anaglyph`, `sound` (a `.mpo` / `.jps` file: the layout written in it, whatever `layout`); `path` (optional); `right` = the file of the right eye with `left_right` (`path` = the left one) | "+" of the media list, layout button, file chooser; with `path`: chosen as a user does, its folders opened one by one in the table of the chooser (".." to go up, a double click to go down), the file clicked, then Open; a way of more than 8 folders, or a folder not found: the path typed into "File name:" (with `left_right` and `right`: the right file chosen the same way in the second chooser, which opens after the left one), then "Done" (`CloseWindow`, the window of the medias is closed by the step), all in one step; the question of the copy is answered by default and a message with only OK ("preparing a working copy") is closed, the step says so; without: fill the chooser next turn (look). A file outside the project folder opens a question (copy it into the project folder / leave it): the step says so. Default in automatic mode: COPY into the project (first button), unless the task says to leave the file |
| `select_media` | `name` | click the media: alone in the monitor, panel shown |
| `add_to_timeline` | `name` | double click the media: clip after the selected clip, else end of the selected line, else end of V1; clip selected |
| `select_clip` | `name`, optional `line` (V1, A1...), `index` (1 = first match), `add` (true = Shift + click) | click the clip: selected, processors shown |
| `add_processor` | `name`, `clip` (selected first) | "+" above the processors (`ProcAdd`), then a click on the processor in the library panel (class name: `Placer`, `Depthmap`...); then its keys: `set_value key=PlaceS value=-2930` |
| `go_to` | `clip` or `of=montage`; `at` = `start`, `end`, `middle`, `25%` | cursor at start / end (`ClipStart` / `ClipEnd`, `MontageStart` / `MontageEnd`) or that part (ruler click); never a computed clock time ([Move the time cursor](monitor-and-playback.md#move-the-time-cursor)) |
| `set_time` | `time` (hh:mm:ss:cc) or `seconds=5` | clock typed + Enter; only for an exact time given by the user |
| `select_line` | `line` (V1, V2, A1...) | click the line head: line + clips selected (next media goes there) |
| `add_line` | `kind` (`video` default, `audio`) | new empty line above the selected line of its kind (else above the selected clip's line, else top); lines renamed from the bottom |
| `move_line` | `line`, `direction` (`up` / `down`) | yellow arrow: swaps with its neighbor (V2 moved down becomes V1) |
| `save_project` | | Save of the toolbar, then Save (proposals kept) |
| `save_project_as` | `name`, optional `folder`, `new_folder` (default true) | Save, name + folder typed (default `~/3Denlive`), Save → `<folder>/<name>/<name>.3De`; path taken → fails, ask |
| `open_project` | `name` (listed in "Projects found there") or `path` (.3De or folder) | Open, path typed into "Project file:", "Open"; save question may come first (look) |
| `add_color_clip` | `color` (name, `#RRGGBB`, `r,g,b`; default black) | palette `AddColor`, Color 1 R / G / B typed, "Create" → color clip at the end of the media list |
| `add_background` | `color` (default black) | whole background recipe: color clip, new empty V1 if V1 holds clips, added to V1, Duration = montage |
| `build_3d_model` | `name`, `group`, `width`, `spin`; then `object shape=... text=... position=x,y,z rotation=x,y,z size=x,y,z thickness=... texture=...` (or `color=`) lines | 3D modeler: shapes added, textured, grouped, saved; clip added unless `add_to_timeline=false` (only creating: false) ([recipe](recipes.md#create-a-3d-object)) |
| `build_shapes` | `name`, `add_to_timeline`; then `object shape=<rectangle\|ellipse\|star\|arrow\|line\|text> text= x= y= size= color= border= depth= opacity=` lines | window of the shapes clips: each tool clicked, the shape dragged on the frame, its text typed, its style set, Save; the name typed in the media panel; clip added unless `add_to_timeline=false` ([create 2D shapes](3d-models-and-shapes.md#create-2d-shapes)) |
| `animate_shapes` | `clip`, `shape` (its text, kind or number), `at` (start / middle / end / N%) or `time`, `x`, `y`, `depth`, `opacity`, `color` | the clip selected, the time cursor put there, the panel "Shapes" opened, the shape clicked on the monitor and dragged, its style set: a key at that time ([animate 2D shapes](3d-models-and-shapes.md#animate-2d-shapes)) |
| `delete_clip` | `clip`, `line` | select alone, Delete over the time lines; result names the clip |
| `undo` / `redo` | `count` (default 1, max 10) | Undo / Redo button clicked N times; names of the changes given ([Check a change](assistant-actions.md#check-a-change)) |
| `edit_3d_clip` | `clip`; `at` (`start`, `middle`, `end`) or `time`; `key=true`; `fill` (goal, 0.9 = 90 %; `by=forward` or scale); `forward` (absolute from start; negative = farther); `scale` (absolute from start); `rotate` (degrees over the whole clip, `axis=x|y|z`, y by default) | panel "3D objects" (cursor there, keys; `rotate`: keys at the start, the end and every 90°); without time `scale` multiplies every key; first way for a 3D model in the montage |
| `edit_3d_model` | `name`, `width`, `frame=true`, `scale`, `spin` (°/s), `texture` + `target` (named object; `all` = whole model), `object` lines | the model itself (modeler, Save): all its clips; turn in N s: spin = 360 / N |

## The tool cards of the executor

- File `tool-cards.md` of this folder (not in the table of contents: read by the application, `AssistantCards`).
- One card = one use of one tool: groups, the one line the executor reads (tool, parameters, what it does), `after`,
  `then` / `when` / `only` (a continuation decided before the execution), `controls`, `see`.
- Groups: project, medias, timeline, effects, model3d, files, look, render, ai, controls. The groups of a task come
  from its action (fixed table: an import = medias + files, a fade = timeline...); only an action "other" or not sure
  gets them by a choice of the orchestrator. The executor gets their cards only.
- The cards that save, open, undo or delete (`save_project`, `save_project_as`, `open_project`, `undo`, `redo`,
  `delete_clip`) only for the task that IS that action: [do only the task](assistant-actions.md#do-only-the-task).
- A tool of the application (a case of `AssistantDriver.execute()`, an inquiry) usable by the executor = a card.
- Rules: ONE CARD = ONE USE = ONE SET OF PARAMETERS (a card listing every use made the small model mix their
  parameters); no example with a real value (it copies it); `AFTER <tool>` for a precondition; the first words of the
  line are the tool as written in a step; at most 250 characters.
- Section `## The application` of that file = how the application is organized (library, time lines, clips, lines,
  destination of a line): every turn of the executor reads it first.
- Changed at the next request (the file is read again when it changes).

## The three modules of the orchestrator for a task: prompt, documentation, plan

- Before the executor works on a task, the orchestrator fills the file of the task (the dossier) by calling three modules in turn:
  1. Prompt analyzer: the media or clip the task speaks about and where it is.
     - `"X" is in the LIBRARY only: NO clip yet` = it must be put on the time lines (`add_to_timeline`).
     - `"X" is a CLIP on the line V1 (...)` = select it with that line; to change its line, `MoveClipUp` / `MoveClipDown`.
     - The line named by the task (V2, A1) is the DESTINATION, not where the thing is now.
  2. Documentation analyzer: reads this documentation from the general to the specific.
     - The topic of `README.md` the task is about, the section that explains it, the next ones while needed (3 at most),
       then one linked section if still needed.
  3. Planner: writes the steps of the plan (tools of the cards, with values), one per call, without running them.
- Then the orchestrator checks the dossier: a plan, every required value present.
  - Something missing: a closed choice names the module that works again (prompt, documentation or plan; 2 calls each at most).
  - The executor gets the facts, the knowledge and the plan, and follows the plan; it changes it only when a step fails.
- State read by all of them: `PROJECT`, `LIBRARY` (the medias, `[not on the time lines]` when they have no clip), `TIME LINES`
  (each line from the top of the screen, its clips with kind, start-end, fades, effects), `TIME CURSOR`, `SELECTED LINE`,
  `SELECTED MEDIA`, `SELECTED CLIP` with its effects and their slider values at the cursor.
- A step that fails says where the thing is: `select_clip` of a media only in the library says to use `add_to_timeline`.
- Used by default: the prompt analyzer (facts). The documentation analyzer and the planner are written but off
  (`-Dtde.assistantKnowledge=on`, `-Dtde.assistantPlan=on`): on the bench they did not help the small model.
- `-Dtde.assistantOrchestra=off` = no dossier at all.

## Inquiries: read the disk, the characteristics of a media, more documentation

- Read only, nothing changed; not shown as cursor gestures.
- Result at the next turn (always another round).
- Use: file / folder / project not in the state; check a file before use.
- Once decided: every action = gesture (the user can redo it).

| Step | Fields | Result |
| --- | --- | --- |
| `list_folder` | `path` (default: projects folder; `~` = home) | folders and files, kind, size |
| `find_files` | `name` (part, or `*` pattern), optional `folder`, `kind` (`project`, `video`, `image`, `sound`, `subtitles`, `folder`) | matching paths, most recent first |
| `file_info` | `path` | kind, size, date; format, resolution, duration, fps, streams |
| `read_text` | `path` | beginning of a text file |
| `view_folder` | `path`, `kind` (`image` default, `video`, `all`), `page` (24 per page) | numbered thumbnails, one sheet, next message |
| `view_file` | `path` (image) | the image (reduced), next message |
| `sample_video` | `path`, `count` (4, max 6) or `at` (`10,50%`) | images of the video with their times, one sheet |
| `measure` | `clip` (none: selected), `at` (`start`, `middle`, `end`, seconds; commas) | place, size, edges / not visible, depth ([Check a change](assistant-actions.md#check-a-change)) |
| `try_3d` | `clip`, `at` (one time), `forward=0.1,0.2,0.3` or `scale=0.8,0.9,1.1` | per value: place, size, edges, depth; largest value touching no edge |
| `read_doc` | `ids` (`S12 S40`) | those sections added for the next turn |
| `project` | `name` (listed) or path | its medias, montage renderings, media files, without opening it ([Import](recipes.md#import-a-video)) |
| `describe` | `name` (none: selected clip) | all characteristics of the media and its clips (settings, objects, textures, camera, processors, keys) |

- Example: project "about the sea" not listed: `find_files name=sea kind=project`, next turn
  `open_project path=<found>`.
- Control gesture needs its `id`, or its help key (`key=PlaceS`; keys in the processor recipes).
- Message with only OK opened by a step: closed by the assistant, text reported: read it (what is missing).
- The user sees this documentation with the chat icon.

## Basic rules: projects, new project, backgrounds, modal windows, failures, waits

1. **Projects folder**: not said → `~/3Denlive` ("Base folder" of the state); project X → `~/3Denlive/X/X.3De`.
   - Never ask: `save_project_as name=X`. `folder` only if the user gives one.
2. **New project**: no command; at start the project is new ("new project, never saved").
   - "Create project X", current never saved: do the other actions, then `save_project_as name=X`.
   - Current already saved: tell the user to restart 3Denlive (or offer `save_project_as`, keeps the content).
3. **Background = color clip**: `add_background color=...`. Never `add_media` (files only).
4. **Modal window blocks the others**: act only in it (fill, or Cancel / close); elsewhere = refused.
5. **Never repeat a failed step**: refused; take another way (look, capture) or tell the user.
6. **Questions for the user** (save before opening another project...): answered by the user, never by you; the
   assistant waits. Canceled by the user: do not retry, tell the user.
7. **Long computations waited for** (work copies, depth maps, 3D scenes, rendering, hole filling, loading):
   - next step waits; result says "(then waited for: ...)"
   - no `wait` steps for them; do not tell the user to wait; plan as if done.
   - a wait cursor alone (nothing else running) for 2 minutes is a stuck cursor: released, said in the result; go on.

## Do only the task: no save, opening, undo or deletion not asked; stop when it is done

- Each task follows the procedure of its action, fixed by the application:
  - the tools of its action only (an import: add the file, read a project, find a file);
  - it ends as soon as its effect is seen (an import: one media more in the LIBRARY; put on the time lines: one clip
    more; delete: one clip less; open: another project open). Nothing after it.
- Never an operation the user did not ask:
  - no `save_project` / `save_project_as` (a save may overwrite another project), no `open_project`, no `undo` /
    `redo`, no `delete_clip`, no click on Save, Open, Pack, Render, the trash of a clip, no Delete key on the time lines;
  - only the task whose action is that one may do it ("save the project", "open X", "undo", "delete the clip");
  - the AI generators (`AddAI`) and the rendering (`Render`) only for a task that asks for them (a 3D object to build
    is made in the 3D modeler, never by "Text to 3D").
  - Refused by the application otherwise: "NOT DONE, not part of this task".
- A task that worked is never done again:
  - a second attempt only when the first one did not do it (a step failed, nothing changed, effect not seen);
  - a result only doubtful is reported ("the result is not confirmed"), not done again (it would be done twice);
  - the step of the action already done (the project created by `save_project_as`, the file added) and nothing more
    asked → the task is done, not given again;
  - a change already done, asked again and again → nothing left to do: the task ends (DONE), not a second attempt;
  - a change is undone by the application only when it SEES it wrong (a clip on another line than asked, nothing
    added); a doubt of the model never undoes it: kept, said "not confirmed" at the end.
- A part of the request is never called done without its own change:
  - a part whose steps would repeat the part before (the same media added again) is either the same thing (done) or
    another change of that clip (its start, its fades, a move): decided again, then done;
  - a media put on the time lines by the request is never added a second time.
- Import from another project: done by the application in one step ([recipe](recipes.md#import-a-video)).
- Related: [act alone: decide by default](assistant-actions.md#act-alone).

## Act alone: decide by default, say it, the user corrects afterwards

- The assistant does every operation itself, to the end, with its own windows (no system dialog).
- What each operation opens, asks and leaves open, in order: [operation flows](operation-flows.md).
- Ask the user ONLY when both are true:
  - no default decision exists;
  - no choice is logically better than another (the request is too vague).
- Otherwise DECIDE and go to the end:
  1. Take the default of the application, else the most likely reading of the request, else the choice that loses
     nothing (copy rather than move, save rather than discard).
  2. Do it.
  3. Say it at the end: `DONE decided: <what was chosen>`, shown as "Decisions taken by default: ...".
  4. The user corrects afterwards ("no, leave the file where it is"): redo it that way (`undo` if needed).
- Examples of defaults:
  - a file outside the project folder: COPY into the project (first button) ([import a file](medias.md#import-a-file-copied));
  - layout of a file not said: `2d`, unless the name tells (`_SBS`, `_LR` = parallel);
  - a question "save changes?": Yes (nothing lost);
  - a deletion the user asked for: do it (`undo` is there); no confirmation question;
  - a long computation the user asked for (rendering, AI generation, depth maps): start it, tell where to follow it.
- Real stops (nothing to decide on): no file named and none findable, two media that fit equally, a project not found.
- Questions of the application have a default answer when the application declares one
  (`AppMessageBox.setAssistantDefault()`): the driver clicks it by itself after each step.
- Windows with a main action button declare it too: "Calcul de carte de profondeur" (button "Calculer", model Small), the hole
  filling panel (button "Valider", settings as they are). The driver clicks it. Their buttons are NOT named "OK".
- A question that declares none (Yes / No, OK / Cancel...): the driver clicks the affirmative button (Yes, OK, Retry),
  the most logical answer (nothing is lost, the user corrects afterwards), and says it at the end:
  "Decisions taken by default: answered \"Yes\" to \"...\"". Never for a question made for the user (save before quitting).
- Project folder = `~/3Denlive` by default: never ask.
- Drawn targets (media list, time lines): gestures on the drawn parts.
- After a processor change: the monitor shows the result at the time cursor.
