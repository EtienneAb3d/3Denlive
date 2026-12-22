# Interface overview

- 3Denlive: stereoscopic (3D) photos and videos; every image = left view + right view.
- This page: map of the main window, help keys (`key=`), page of each part.
- First steps with the application: [Quick Start](quick-start.md).

## Map of the main window

```
+---------------------------------------------------------------------------------------------+
| (1) Main toolbar: Demos Open Save Pack Settings Machine SaveView Render  Undo Redo ... Copy News Guide Web |
+--------------+-------------------------------------------+---------------------------------+
| (3) Media    | (5) Monitor toolbar: ratio, resolution,   | (7) Properties / processors     |
|     list     |     SDR/HDR, quality, glasses, grid,      |     panel                       |
| Medias    +  |     edges, snapshot, range clip, full     | (a clip: "Processors of the     |
| [palette]    |     screen, fps                           |  clip  +"; the "+" opens        |
| [shapes]     | (6) Monitor: the image at the time cursor |  (8) the processor library      |
| [cube] [AI]  |     (or a web page / this documentation)  |  over the stack)                |
| rows of the  |     monitor ruler (whole duration)        |  media panel, clip panel and    |
| medias       |     player controls: play, clock, steps,  |  its processors, montage or     |
+--------------+     clip start / end, zoom                |  line props                     |
| (4) Montages |                                           |                                 |
| Montages  +  |                                           |                                 |
| Master       |                                           |                                 |
+--------------+-------------------------------------------+---------------------------------+
| (9) Time lines: [+video line] [+audio line] [menu] | ruler 00:00:00:00 ...                    |
|   V2  head (thumbnail, title, sound, active, arrows, trash) | clips of V2 ...                 |
|   V1  head                                                  | clips of V1 (bottom video line) |
|   A1  head                                                  | sound clips                      |
|   time zoom (bottom right)                                                                   |
+---------------------------------------------------------------------------------------------+
| [tools of the time lines]                   | (2) AI assistant: [chat icon] [ask .....] [stop]|
+---------------------------------------------------------------------------------------------+
```

- Control lists of the assistant use these part names ("Main toolbar", "Media list", "Monitor", "Processors
  panel", "Processor library", "Time lines"...).
- Drawn by the application (no control): media list, montage list, monitor image, ruler, time lines.
  - Reached by gestures: `select_media`, `add_to_timeline`, `select_clip`, `select_line`, `add_line`,
    `move_line`, `set_time`... ([assistant-actions.md](assistant-actions.md)).

## (1) Main toolbar (top)

| Key | Icon | Action | Page |
| --- | --- | --- | --- |
| `Demos` | demos.png | demos page; "Project" buttons open demo projects | [projects.md](projects.md) |
| `OpenProject` | openProject.png | window "Open a project"; gesture `open_project` | [projects.md](projects.md) |
| `SaveProject` | saveProject.png | save (first time: name + folder); `save_project`, `save_project_as` | [projects.md](projects.md) |
| `PackProject` | packProject.png | project + medias → zip | [projects.md](projects.md) |
| `Settings` | gear.gif | settings: language, folders, resolutions, HDR | [settings-and-hdr.md](settings-and-hdr.md) |
| `Machine` | machine.png | which AI functions run here (GPU / CPU) | [settings-and-hdr.md](settings-and-hdr.md) |
| `SaveView` | saveView.png | current image, full quality → render folder | [rendering.md](rendering.md) |
| `Render` | record.gif (red dot) | rendering window | [rendering.md](rendering.md) |
| (undo / redo) | curved arrows | undo / redo (Ctrl+Z / Shift+Ctrl+Z, Cmd on macOS) | [projects.md](projects.md) |
| `CopyImage` | copy.png | monitor / window / screen → clipboard (Ctrl+Shift+C); menu: record the application (Ctrl+Shift+R, red dot while recording) | [monitor-and-playback.md](monitor-and-playback.md) |
| `News` | lamp.png | news (web site) | |
| `Guide` | book.png | user guide (system browser) | |
| `WebSite` | 3Denlive16.png | web site | |

## (2) AI assistant row (bottom right of the window)

- Own row at the very bottom, right third of the width (nothing covered above it).
- Left: 3De logo + bubble → this documentation (click again: monitor).
- Middle: text field (Enter sends).
- Right: red square = stop.
- Discussion opens just above it: 75 % of the window height while the user writes, its last 5 lines while the
  assistant works, hidden otherwise. [chat-assistant.md](chat-assistant.md).

## (3) Media list (left column, top)

- Medias of the project: photos, videos, sounds, backgrounds, shapes, 3D models, AI results.
  [medias.md](medias.md).
- Title "Medias" + **"+"** (key `AddMedia`): add files, one button per layout. Gesture `add_media`.
- Buttons below, left to right:
  - palette `AddColor`: color / texture clip (`add_color_clip`, `add_background`)
  - shapes `AddShapes`: shapes clip
  - cube `AddModel3D`: 3D model ([3d-models-and-shapes.md](3d-models-and-shapes.md))
  - "AI" `AddAI`: AI generators ([ai-tools.md](ai-tools.md))
- One row per media: thumbnail + badges, name, pencil (made in the app), trash.
  - Click: `select_media`. Double click: `add_to_timeline`.

## (4) Montage list (left column, bottom)

- Title "Montages" + "+" (`MontageAdd`).
- One row per montage, "Master" (whole project) first. [montages.md](montages.md).

## (5) Monitor toolbar (above the image)

- Left to right:
  - `Ratio`: output ratio
  - `WorkRes`: preview resolution (576, 720...)
  - `WorkHdr`: SDR / HDR
  - `FastMode`: preview quality
  - `MonitorFps`: images per second (15, output, original of the videos)
  - `Glasses`: stereo view mode
  - `Grid`: floor grid
  - `EdgesOff` / `EdgesOn`: edges
  - `Snapshot` (camera): image → library
  - `RangeClip` (video camera): range → video
  - `FullScreen`
  - `Status`: preview fps
- [monitor-and-playback.md](monitor-and-playback.md), [settings-and-hdr.md](settings-and-hdr.md).

## (6) Monitor (center)

- Image of the montage at the time cursor (or a media played alone).
- Checkerboard = nothing (transparent) at that time.
- Assistant sees it: `capture what=monitor`.
- Central panel may show a web page (news, demos, documentation): `select_media` / `select_clip` brings the monitor
  back.
- Monitor ruler (below the image): whole duration, cursor (pink triangle); click = move the time.
- Player controls, left to right:
  - play (becomes stop), pause, `StopHere`
  - `MontageStart`, `PrevFrame`, `Clock` (type a time: `set_time`), `NextFrame`, `MontageEnd`
  - `StepBack`, `StepSeconds`, `StepForward`
  - `ClipStart`, `ClipClock`, `ClipEnd`
  - right: `MonitorZoomOut`, `MonitorZoomPercent`, `MonitorZoomIn`, `MonitorZoomFit`
- [monitor-and-playback.md](monitor-and-playback.md).

## (7) Properties / processors panel (right column, right of the monitor)

- Content = what was clicked last:
  - media → **media panel** (width, rotations, name, uses, metadata). [medias.md](medias.md).
  - clip → head "Processors of the clip" with the "+" (`ProcAdd`: opens the
    [processor library](interface-overview.md#8-processor-library)), then the **clip panel** (TimeController: start,
    shift, duration, end, fades, `CutAtPos`, `TrashClip`, line above / below, duplicate, sound, new montage), then its
    **processors** in order.
  - several clips selected → a message only (no "+", no processors).
  - montage → its properties (name, rendering, inclusions). [montages.md](montages.md).
  - line head → line properties (title, clips). [timelines.md](timelines.md).
- Each processor:
  - title `ProcTitle` (click = show / hide settings), focus icon
  - `ProcActive` checkbox, `ProcUp` / `ProcDown`, `ProcLoad` / `ProcSave`, `ProcDelete`
  - its settings, key frame row (K)
- "Hide all": `ProcCollapseAll`.
- [processors.md](processors.md); recipes: [stereo](processors-stereo.md),
  [colors and image](processors-colors-image.md), [composition and sound](processors-composition-sound.md).

## (8) Processor library (panel of the "+" above the processors of a clip)

- No column of its own: "+" (`ProcAdd`) at the top of the processors of the selected clip opens it over the stack,
  as wide as the panel (7); "+" again closes it.
- Title "Add a processor", tree by folder (`ProcLib`): Stereo, Colors, Image, Composition, Design, Video, Sound,
  Monitor, Expert.
  - Folder: its arrow or a double click opens it; folders opened stay open at the next opening (session).
  - Help on hover: what the processor does.
- One click on a processor → panel closed, processor added to the selected clip (its panel open at the end of the
  stack); refused (wrong kind of clip, one per clip): a message says why.
- Closed without adding: a click outside it, Esc.
- Assistant: `add_processor name=<class name> clip=<media>` does it all (the "+", then the processor).
  [processors.md](processors.md#add-a-processor).

## (9) Time lines (bottom)

- Top left: "add a video line" (green "+"), "add an audio line" (speaker "+"): `add_line`.
- Tools of the time lines: icons at the bottom left of the window, left of the AI assistant row (help on hover):
  `TimeLineSelectAfter` (clips from the time cursor), `TimeLineSelectRect` (rectangle selection), `TimeLineTimeRange`
  (time range), `TimeLineCutSelected` (cut the selected clips at the cursor), `TimeLineToNewMontage` (selected clips
  into a new montage): `click key=<key>`.
- Ruler: time hh:mm:ss:cc, time cursor.
- Video lines V2, V1... (V1 = bottom = background), then audio lines A1, A2...
- Line head: thumbnail, title (click: `select_line`), sound source icon, active checkbox, yellow arrows
  (`move_line`), trash.
- Clips: film strip + sound bar; click: `select_clip`, panel in (7).
- Bottom right: time zoom.
- [timelines.md](timelines.md).
