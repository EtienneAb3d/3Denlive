# Interface overview

3Denlive edits stereoscopic (3D) photos and videos: every image has a left view and a right view. This page is
the map of the main window: where each part is, what it holds, its help keys (`key=` in the list of the controls),
and the page that explains it.

## Map of the main window

```
+---------------------------------------------------------------------------------------------+
| (1) Main toolbar: Demos Open Save Pack Settings Machine SaveView Render  Undo Redo ... Copy News Guide Web |
| (2) AI assistant row: [chat icon] [ask the assistant .................................] [stop] |
+--------------+-------------------------------------------+------------------+---------------+
| (3) Media    | (5) Monitor toolbar: ratio, resolution,   | (7) Properties / | (8) Processor |
|     list     |     SDR/HDR, quality, glasses, grid,      |     processors   |     library   |
| Medias    +  |     edges, snapshot, range clip, full     |     panel        |  > Stereo     |
| [palette]    |     screen, fps                           |                  |  > Colors     |
| [shapes]     | (6) Monitor: the image at the time cursor |  (media panel,   |  > Image      |
| [cube] [AI]  |     (or a web page / this documentation)  |   clip panel and |  > Composition|
| rows of the  |     monitor ruler (whole duration)        |   its processors,|  > Design     |
| medias       |     player controls: play, clock, steps,  |   montage or     |  > Video      |
+--------------+     clip start / end, zoom                |   line props)    |  > Sound      |
| (4) Montages |                                           |                  |  > Monitor    |
| Montages  +  |                                           |                  |  > Expert     |
| Master       |                                           |                  |               |
+--------------+-------------------------------------------+------------------+---------------+
| (9) Time lines: [+video line] [+audio line] [menu] | ruler 00:00:00:00 ...                    |
|   V2  head (thumbnail, title, sound, active, arrows, trash) | clips of V2 ...                 |
|   V1  head                                                  | clips of V1 (bottom video line) |
|   A1  head                                                  | sound clips                      |
|   time zoom (bottom right)                                                                   |
+---------------------------------------------------------------------------------------------+
```

The lists of the controls given to the assistant name these parts in their section titles ("Main toolbar",
"Media list", "Monitor", "Processors panel", "Processor library", "Time lines"...). The media list, the montage
list, the monitor image, the ruler and the time lines are drawn by the application: they are reached with the
gestures of [assistant-actions.md](assistant-actions.md) (`select_media`, `add_to_timeline`, `select_clip`,
`select_line`, `add_line`, `move_line`, `set_time`...).

## (1) Main toolbar (top)

Left group, then right group:

| Key | Icon | Action | Explained in |
| --- | --- | --- | --- |
| `Demos` | demos.png (clapperboard) | Demos page of the web site in the central panel; its "Project" buttons download and open demo projects. | [projects.md](projects.md) |
| `OpenProject` | openProject.png | Open a project (.3De): the window "Open a project" (projects found, path, Browse...). Gesture `open_project`. | [projects.md](projects.md), [recipes.md](recipes.md) |
| `SaveProject` | saveProject.png | Save the project (first time: the save window asks a name and a folder). Gestures `save_project`, `save_project_as`. | [projects.md](projects.md) |
| `PackProject` | packProject.png | Pack the project and all its medias into a zip (Packed folder). | [projects.md](projects.md) |
| `Settings` | gear.gif | Settings window: language, folders, resolutions, HDR... | [settings-and-hdr.md](settings-and-hdr.md) |
| `Machine` | machine.png | Evaluation of the machine: which AI functions run here, on the GPU or the CPU. | [settings-and-hdr.md](settings-and-hdr.md) |
| `SaveView` | saveView.png | Save the current image in full quality (left, right, parallel, crossed) in the render folder. | [rendering.md](rendering.md) |
| `Render` | record.gif (red dot) | Rendering window: the montage to a video file or images. | [rendering.md](rendering.md) |
| (undo / redo) | curved arrows | Undo and redo the last changes (also Ctrl+Z / Shift+Ctrl+Z, Cmd on macOS). | [projects.md](projects.md) |
| `CopyImage` | copy.png (right group) | Copy the monitor image, the window or the screen to the clipboard (menu). Shortcut Ctrl+Shift+C (Cmd+Shift+C on macOS). | [monitor-and-playback.md](monitor-and-playback.md) |
| `News` | lamp.png | News of 3Denlive (web site). | |
| `Guide` | book.png | User guide (web site, in the browser of the system). | |
| `WebSite` | 3Denlive16.png | Web site of 3Denlive. | |

## (2) AI assistant row (below the toolbar)

The 3De logo with a speech bubble (left) shows this documentation in the central panel (click again: back to the
monitor). The text field, the whole width, is where the user talks to the assistant (Enter sends); the red square
(right) stops the assistant. The discussion is shown over the top of the monitor. See
[chat-assistant.md](chat-assistant.md).

## (3) Media list (left column, top)

The medias of the project: photos, videos, sounds, color backgrounds, shapes, 3D models, AI results. See
[medias.md](medias.md).

- Title line "Medias" with the **"+"** button at its right (key `AddMedia`): the window to add files, one button
  per layout (2D, parallel, crossed, left + right, anaglyph, sound). Gesture `add_media`.
- Row of buttons below it, left to right: **palette** (key `AddColor`): a color or texture clip (the window "Color
  or texture clip"; gestures `add_color_clip`, `add_background`); **shapes** (key `AddShapes`): a shapes clip;
  **cube** (key `AddModel3D`): a 3D model ([3d-models-and-shapes.md](3d-models-and-shapes.md)); **"AI"** text
  button (key `AddAI`): the AI generators ([ai-tools.md](ai-tools.md)).
- One row per media: thumbnail with badges (kind, 2D / 3D), name, a pencil for the medias made in the
  application, a trash. A click selects it (shown alone in the monitor, its media panel on the right): gesture
  `select_media`; a double click adds it to the time lines: gesture `add_to_timeline`.

## (4) Montage list (left column, bottom)

Title line "Montages" with "+" (key `MontageAdd`: a new montage), then one row per montage, "Master" (the whole
project) first. See [montages.md](montages.md).

## (5) Monitor toolbar (above the image)

Left to right: output ratio combo (`Ratio`), preview resolution combo (`WorkRes`, e.g. 576, 720), color depth
combo SDR / HDR (`WorkHdr`), preview quality combo (`FastMode`), stereo view mode button (`Glasses`: anaglyph,
side by side, interlaced, one eye...), floor grid (`Grid`), edges (`EdgesOff` / `EdgesOn`), snapshot to the
library (`Snapshot`, camera icon), range clip (`RangeClip`, video camera icon), full screen (`FullScreen`), and
the speed of the preview in fps (`Status`). See [monitor-and-playback.md](monitor-and-playback.md) and
[settings-and-hdr.md](settings-and-hdr.md).

## (6) Monitor (center)

- The image of the montage at the time cursor, in the view mode chosen (or a media of the media list played
  alone). A checkerboard = nothing (transparent) at that time. The assistant sees it with the step `capture`
  `monitor`.
- The central panel may show a web page instead (news at startup, demos, this documentation): any action on a
  media or a clip brings the monitor back (`select_media`, `select_clip`).
- The **monitor ruler** below the image: the whole duration, the time cursor (pink triangle); a click moves the
  time.
- **Player controls** below the ruler, left to right: play (it becomes stop while playing), pause, stop here
  (`StopHere`), start of the montage (`MontageStart`), previous image (`PrevFrame`), clock (`Clock`: type a time;
  gesture `set_time`), next image (`NextFrame`), end of the montage (`MontageEnd`), step back (`StepBack`), step in
  seconds (`StepSeconds`), step forward (`StepForward`), start of the selected clip (`ClipStart`), clip clock
  (`ClipClock`), end of the clip (`ClipEnd`); at the right: zoom - / % / + / fit (`MonitorZoomOut`,
  `MonitorZoomPercent`, `MonitorZoomIn`, `MonitorZoomFit`).

See [monitor-and-playback.md](monitor-and-playback.md).

## (7) Properties / processors panel (right of the monitor)

Its content depends on what was clicked last:

- A media of the media list: its **media panel** (width, rotations of the views, name, where it is used,
  metadata). See [medias.md](medias.md).
- A clip of the time lines: the **clip panel** first (TimeController: start, shift, duration, end, fade in / out,
  cut at position `CutAtPos`, delete `TrashClip`, move to the line above / below, duplicate, sound on / off, put
  into a new montage), then its **processors** (effects) in order. Each processor: a title (key `ProcTitle`:
  click = show / hide its settings), focus icon, active checkbox (`ProcActive`), up / down (`ProcUp`,
  `ProcDown`), load / save settings (`ProcLoad`, `ProcSave`), delete (`ProcDelete`), then its settings and its key
  frame row (K). "Hide all" = `ProcCollapseAll`. See [processors.md](processors.md) and the recipes of each
  processor: [processors-stereo.md](processors-stereo.md),
  [processors-colors-image.md](processors-colors-image.md),
  [processors-composition-sound.md](processors-composition-sound.md) (the clip panel too).
- A montage: its properties (name, rendering, inclusions). See [montages.md](montages.md).
- The head of a line: the properties of the line (title, clips). See [timelines.md](timelines.md).

## (8) Processor library (right column)

A tree of the processors by folder: Stereo, Colors, Image, Composition, Design, Video, Sound, Monitor, Expert
(key `ProcLib`). A double click on a processor adds it to the selected clip: gesture `add_processor` with its class
name. See [processors.md](processors.md).

## (9) Time lines (bottom)

- Top left: the "add a video line" button (green "+"), the "add an audio line" button (speaker "+"): gesture
  `add_line`; the burger menu (selections, time range, cut the selected clips).
- The ruler: the time (hh:mm:ss:cc); the time cursor.
- Video lines V2, V1... (V1 = the bottom video line: the background of the stack, the lines above are drawn over
  it), then the audio lines A1, A2... below them. Each line head: thumbnail, title (click: the line and its clips
  selected, gesture `select_line`), sound source icon, active checkbox, yellow up / down arrows (gesture
  `move_line`), trash.
- The clips: a film strip and a sound bar; a click selects one (gesture `select_clip`), its panel shown in (7).
- Bottom right: the time zoom.

See [timelines.md](timelines.md).
