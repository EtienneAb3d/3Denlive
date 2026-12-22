# Tool cards of the executor

What the executor (the model that carries out ONE task, one tool per turn) knows of the tools.
Read by the application (`AssistantCards`), not by the documentation reader of the chat (this file is not in the
table of contents of the README). Editable: the changes are taken at the next request.

Format of a card (`## id`, then lines `- key: value`):

- `group`: the groups it belongs to (comma separated). The groups of a task come from its action (import: medias,
  files; effect: effects...; chosen by the orchestrator only for an action it does not know); the executor gets the
  cards of those groups only. The cards that save, open, undo, delete or render are given (and allowed) only to the
  task of that action ([do only the task](assistant-actions.md#do-only-the-task)).
- `tool`: the name of the tool (default: the id). The grammar of the executor only allows these names.
- `card`: THE line the executor reads: the tool, its parameters, what it does, one example. About 300 characters at most.
- `after`: what the executor reads as a note after the card (one line).
- `flow`: what the tool does BY ITSELF, in order: windows it opens and closes, questions it answers, messages it
  closes, and the END state (what is left open). Read by the executor after the card ("Flow:"): it does not repeat
  those gestures and knows nothing is left to click. About 250 characters at most; only for tools that open something.
- `then`, `when`, `only`: a conditional continuation decided BEFORE the execution: `when` and `only` are the two
  concrete states of what the task asks (a closed choice of the orchestrator: "what does the task ask?"); when it
  is `when`, the step `then` becomes an explicit goal of the task. (Judging the results, or each tool, was measured
  unreliable on the small models; classifying the request between two concrete states worked: 8 / 9.)
- `alias`: other names the application accepts for a parameter, `alias: clip=name` (a step `select_clip clip=X`
  counts as `name=X`).
- `controls`: `yes` = the controls of the windows are given to the executor (it clicks and types on them).
- `see`: `yes` = its result is images, seen with the next turn.

Rules for a card: the first words of `card` are the tool as it is written in a step; ONE CARD = ONE USE = ONE SET OF
PARAMETERS (a tool with several uses has one card each: the small model mixes the parameters of a card that lists
them all); a tool that needs another first says `AFTER <that tool>` in its card; the words of the user next to the
technical ones; no section of documentation copied here (the long recipes stay in the other files, for the questions).

## Groups

- project: save, open or create a project; undo and redo
- medias: add a file, a color clip or a background to the media list; put a media on the time lines
- timeline: the clips and the lines of the time lines: select, move, cut, delete, fades, start time, time cursor
- effects: add an effect to a clip (colors, light, speed, volume, crop, size, transparency, depth) and set it
- model3d: a 3D object or a 3D clip already there: turn, come forward, size, texture, place
- shapes: flat 2D shapes (rectangle, circle, star, arrow, 2D text): create them, move and animate them in their clip
- files: find a file or a project on the disk, read another project, look at files
- look: see the result: measure a 3D clip, capture the monitor, describe a media
- render: export the montage to a video file, snapshots
- ai: generate something with an AI: music, sound effects, video, image, voice, subtitles
- controls: click, type or select on the buttons and the fields of a window that is open

## The application

- The LIBRARY (media list, left column) holds the MEDIAS of the project: the files added, color clips, 3D models. A media of the library is NOT in the montage.
- The TIME LINES (bottom) hold the CLIPS = the medias placed in the montage, each on a line at a start time. Video lines: V1 at the bottom, V2 above it, V3... (a higher line is drawn over the lower ones). Sound lines: A1, A2...
- "on the line V2", "to V2", "in V2" = V2 is the DESTINATION: the media goes there. It does not say the clip is on V2 now.
- A media only in the library (STATE: [not on the time lines]): select_line line=V2, then add_to_timeline name=<media>. Never select_clip it: it has no clip yet.
- A clip already on the time lines: select_clip name=<media> (line = the line it is on NOW, shown in STATE), then click key=MoveClipUp / MoveClipDown to change its line.
- The effects, fades, start time and position of a clip are changed on the clip: select it first.
- The STATE lists the LIBRARY and the TIME LINES apart. A thing is where STATE shows it, not where the task puts it.

## save_project

- group: project
- card: save_project — save the project (Save button).
- after: if it was never saved, use save_project_as name=<name>.

## save_project_as

- group: project
- card: save_project_as name=<name> — save the project under that name (creating a new project = this).
- flow: opens the save window, types the name and the folder (~/3Denlive), clicks Save; medias outside the new folder: question copy / leave answered COPY. END: window closed, project saved under that name.

## open_project

- group: project, files
- card: open_project name=<project name> — open a saved project of the projects folder. A project elsewhere: open_project path=<.3De file or folder>.
- flow: clicks Open, types the path in "Project file", clicks Open; unsaved changes in the open project: a question "save?" is for the USER (wait). END: window closed, project loaded.

## undo

- group: project, timeline, effects, model3d
- card: undo count=1 — undo the last change(s) (max 10). redo count=1 does the contrary.

## redo

- group: project
- card: redo count=1 — redo what was undone.

## add_media

- group: medias, files
- card: add_media path=<file> layout=2d|parallel|crossed|anaglyph|sound — add a file of the disk to the media list (not to the time lines). A question about copying the file into the project folder is answered by the application itself: COPY (add copy=no only if the task says to leave the file where it is). Never ask. layout: 2d = flat video or photo (default); parallel = ONE file with the two views side by side (SBS); crossed = one file, views crossed; anaglyph = red / cyan file; sound = music or voice. path is required.
- card: add_media layout=left_right path=<file of the left eye> right=<file of the right eye> — ONE media made of TWO files, one per eye: both files in ONE step (never one step per eye).
- then: add_to_timeline name=<the file name>
- when: the task also asks to put the media on the time lines (the montage), for example on the line V2
- only: the task only asks to add the media to the media list

## add_color_clip

- group: medias
- card: add_color_clip color=<name or #RRGGBB> — make a plain color clip in the media list.

## add_background

- group: medias
- card: add_background color=<name> — plain color background under everything (color clip put on V1, a line added when V1 is not empty).

## select_media

- group: medias
- card: select_media name=<media> — click the media in the media list (shown in the monitor, its panel opens).

## add_to_timeline

- group: medias, timeline, model3d
- card: add_to_timeline name=<media> — put a media of the LIBRARY on the time lines, on the selected line (else V1), after the selected clip. To put it on the line V2: select_line line=V2 first, then this.

## select_clip

- group: timeline, effects, model3d
- alias: clip=name
- card: select_clip name=<media> line=V1 — click a CLIP already on the time lines (line = the line it is on NOW in STATE, never the destination): selected, its panel and its effects shown. It does NOT delete, move or change the clip (other tools do). A media only in the LIBRARY has no clip: add_to_timeline. add=true adds it to the selection.

## delete_clip

- group: timeline
- card: delete_clip clip=<media> line=V1 — DELETE that clip of the time lines (line = the line it is on NOW). One step does it: no select_clip needed first.

## select_line

- group: timeline, medias, model3d
- card: select_line line=V2 — click the head of a line: the next media added goes to that line (destination; not for moving a clip). Lines: V1 is the bottom video line, V2 above it, A1 the first audio line.

## add_line

- group: timeline
- card: add_line kind=video|audio — add an empty line above the selected line.

## move_line

- group: timeline
- card: move_line line=V2 direction=up|down — swap a whole LINE (with all its clips) with its neighbor. Not for moving one clip.

## go_to

- group: timeline, model3d, look
- card: go_to clip=<media> at=start|middle|end|25% — time cursor at that place of the clip. For the whole montage: go_to of=montage at=start|end.

## set_time

- group: timeline
- card: set_time time=hh:mm:ss:cc — type that exact time into the clock (only for a time the user gave).

## clip-start

- group: timeline
- tool: type
- card: type key=ClipStartTime text=hh:mm:ss:cc — AFTER select_clip: start time of that clip on the time lines. Same fields: key=ClipDuration (shorten / limit to N s), key=ClipEndTime (end at N s), key=ClipShift (skip the first N s of the media), key=ClipFadeIn, key=ClipFadeOut (a fade of 1 second: text=00:00:01:00).

## clip-buttons

- group: timeline
- tool: click
- card: click key=MoveClipUp — AFTER select_clip: move that CLIP to the line above (use this to move a clip to another line). Same buttons: key=MoveClipDown (below), key=CutAtPos (cut at the time cursor), key=TrashClip (delete), key=DuplicateClipUp.

## add_processor

- group: effects
- card: add_processor name=<Class> clip=<media> — add an effect to the clip: BrightnessContrast, ColorTemperature, HueSaturation, Vibrance, Sharpen, Vignette, Grain, Speed, Volume, Placer, Cropper, Transparency, Depthmap, Subtitles, Framing (stereo frame around the image), Chromakey (green background removed), Curves, Despill.
- after: then set_value key=<slider key> value=N.

## effect-brightness

- group: effects
- tool: set_value
- card: set_value key=Brightness value=N — AFTER add_processor name=BrightnessContrast: -10000..10000 (+1000 a bit brighter, +3000 much; negative darker). Same slider kind: key=Contrast (+500 a bit more), key=Gamma.

## effect-color

- group: effects
- tool: set_value
- card: set_value key=<slider key> value=N — AFTER add_processor name=<Class>: ColorTemperature (warmer / cooler), HueSaturation (more or less color, black and white), Vibrance, Sharpen, Vignette, Grain: the keys are the names of their sliders in the panel.
- controls: yes

## effect-speed

- group: effects
- tool: type
- card: type key=SpeedPercent text=50 — AFTER add_processor name=Speed: 10..800 % (50 = half speed, 200 = twice as fast). check key=SpeedKeepPitch value=true keeps the pitch.

## effect-volume

- group: effects
- tool: set_value
- card: set_value key=Gain value=N — AFTER add_processor name=Volume: 0..40000, 10000 = unchanged, 5000 = half, 0 = mute.

## effect-place

- group: effects
- tool: set_value
- card: set_value key=PlaceS value=N — AFTER add_processor name=Placer (picture in picture): size; key=PlaceX / key=PlaceY = position; -10000..10000, 0 = centered / unchanged.
- controls: yes

## set_value

- group: effects, controls
- card: set_value key=<key> value=N — drag a slider (or type a number field) by its help key; or id=<c12> when the controls are listed.

## check

- group: effects, controls
- card: check key=<key> value=true|false — set a checkbox or a radio button (key or id).

## select

- group: effects, controls
- card: select key=<key> item=<text> — choose an item of a combo, a list, a tree or a table (key or id).

## edit_3d_clip-turn

- group: model3d
- tool: edit_3d_clip
- card: edit_3d_clip clip=<media> rotate=360 axis=y — the 3D clip turns once over its whole duration (degrees; axis x|y|z, y = like on a turntable).
- then: add_to_timeline name=<the media>
- when: the task says to add the 3D object to a line of the time lines
- only: the task does not say to add anything: it changes the 3D object

## edit_3d_clip-forward

- group: model3d
- tool: edit_3d_clip
- card: edit_3d_clip clip=<media> at=middle fill=0.9 by=forward — at the middle of the clip the object comes toward the viewer to fill 90 % of the screen without touching the edges (the value is computed).
- then: add_to_timeline name=<the media>
- when: the task says to add the 3D object to a line of the time lines
- only: the task does not say to add anything: it changes the 3D object

## edit_3d_clip-key

- group: model3d
- tool: edit_3d_clip
- card: edit_3d_clip clip=<media> at=end forward=0 — at the end (or start, middle) the object is back at the place and size it has at the start of the clip (forward=0.3 = 30 % nearer).
- then: add_to_timeline name=<the media>
- when: the task says to add the 3D object to a line of the time lines
- only: the task does not say to add anything: it changes the 3D object

## edit_3d_clip-size

- group: model3d
- tool: edit_3d_clip
- card: edit_3d_clip clip=<media> scale=0.5 — the object at half its size (scale=1.2 = 20 % bigger), in every key of the clip.
- then: add_to_timeline name=<the media>
- when: the task says to add the 3D object to a line of the time lines
- only: the task does not say to add anything: it changes the 3D object

## build_shapes

- group: shapes
- card: build_shapes name=<name> — a NEW clip of flat 2D shapes; then one line per shape: object shape=<rectangle|ellipse|star|arrow|line|text> text=<text> x=<0..1> y=<0..1> size=<0..1> color=<color> depth=<% of the width, negative = in front>
- after: x, y = the middle of the shape in the frame (0 left / top, 1 right / bottom); size = its height, part of the frame.
- flow: opens the window of the shapes, draws each shape, saves; the clip goes on the time lines unless add_to_timeline=false.

## animate_shapes

- group: shapes
- card: animate_shapes clip=<shapes clip> shape=<its text, kind or number> at=<start|middle|end|N%> x=<0..1> y=<0..1> depth=<%> opacity=<%> — the shape at that time (a key): it moves from key to key
- after: a move = two steps, the place at=start then the place at=end; coming toward the viewer = depth more negative at the end.

## edit_3d_model

- group: model3d
- card: edit_3d_model name=<media> spin=72 — the 3D model itself: turns all the time (degrees per second, 360 / seconds of a turn); texture=<name> target=<object|all>; scale=0.5; width=0.75 (part of the image width).

## measure

- group: model3d, look
- card: measure clip=<media> at=start,middle,end — place, size, edges touched and depth of a 3D clip at those times (read only).

## try_3d

- group: model3d, look
- card: try_3d clip=<media> at=middle forward=<several values, with commas> — what each value of forward gives (size, edges); the largest value touching no edge (read only).
- card: try_3d clip=<media> at=middle scale=<several values, with commas> — what each value of scale gives (size, edges); the largest value touching no edge (read only).

## capture

- group: look
- card: capture what=monitor|window — an image of the monitor or of the window, seen with the next turn.
- see: yes

## describe

- group: look, files
- card: describe name=<media> — all the characteristics of the media and of its clips (settings, effects, keys) (read only).

## find_files

- group: files
- card: find_files name=<part of the name> kind=project|video|image|sound|folder — search the disk when the task does NOT say where something is (read only). Not for reading what a project holds.

## list_folder

- group: files
- card: list_folder path=<folder> — the folders and the files of a folder (default: the projects folder; ~ = home).

## project

- group: files, medias
- card: project name=<project name or path, as written in the task> — read a saved project WITHOUT searching and without opening it: the files its montage uses and its original files, with their paths. Use it whenever the task names a project. To import a video of that project: then add_media path=<the file the task means>.
- after: add_media path=<the file USED IN THE MONTAGE for "the main video", an ORIGINAL file for "the original"> layout=2d.

## file_info

- group: files
- card: file_info path=<file> — kind, size, format, resolution, duration, streams of a file (read only).

## read_text

- group: files
- card: read_text path=<file> — the beginning of a text file (read only).

## view_folder

- group: files
- card: view_folder path=<folder> kind=image|video|all — numbered thumbnails of a folder, to find a file by what it shows (read only).
- see: yes

## view_file

- group: files
- card: view_file path=<image> — look at an image file (read only).
- see: yes

## sample_video

- group: files
- card: sample_video path=<video> count=4 — images of a video at several times (read only).
- see: yes

## render

- group: render
- tool: click
- card: click key=Render — open the rendering window; then type the output path, select the format and the resolution, check the formats, and click the Render button of that window.
- flow: opens the rendering window; Render starts it, the progress is there; at the end a window lists the files made (close it with OK) and the browser opens the viewer pages.
- controls: yes

## render-view

- group: render
- tool: click
- card: click key=SaveView — save the current image of the monitor to a file. click key=Snapshot (monitor toolbar): the current image into the media list.
- controls: yes

## ai-open

- group: ai
- tool: click
- card: click key=AddAI — open the AI generators window; choose the tool in its menu, type the prompt, set the duration and the name, then click OK. Models run on this computer.
- flow: the AI window: choose the tool, type, OK; then a progress window; then a result window (Play, Add to the media list, Retry, Something else, Discard). Add to the media list keeps the window open: close it after.
- controls: yes

## click

- group: controls
- card: click key=<help key> or click id=<c12> — click a button, an icon, a checkbox or a radio button of the controls listed.
- controls: yes

## double_click

- group: controls
- card: double_click id=<c12> — double click (open or add an item).
- controls: yes

## type

- group: controls
- card: type id=<c12> text=<text> — click a field, select its text, type, Enter. Or type key=<help key> text=<text>.
- controls: yes

## key

- group: controls
- card: key key=Enter|Escape|Delete|Space|Tab — press a key. key key=Delete on=timelines deletes the selected clips.

## close_window

- group: controls
- card: close_window id=<w1> — close a secondary window (never the main one).
- controls: yes

## wait

- group: controls
- card: wait ms=1000 — wait (max 10000), for a long computation.
