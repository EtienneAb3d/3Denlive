# Recipes: typical tasks and how to do them

- Each recipe: meaning of the request when the user says nothing more, then the gestures
  ([assistant-actions.md](assistant-actions.md)).
- "Look" = end the steps with `LOOK`, continue with the new controls.
- Follow the recipe; adapt only to what the user asks (another color, another line...).

## Understand the user: everyday words, read against the screen

- The user describes what they **see** and want to **see**, in everyday words.
- Read the request against the screenshot (capture `monitor` if needed) and the state; translate into settings
  yourself.

| User says | Means | Where |
| --- | --- | --- |
| "the board", "the plate", "the support", "the base" | cube of a 3D model, under / behind the text | `target=Cube` |
| "the text", "the letters", "the title", "the logo" | extruded text of a 3D model | `target=Texte` / `Text` |
| "comes out", "toward me", "pops out", "closer" | in front of the screen (depth) | [parallax](stereoscopy.md#depth--parallax), `forward` |
| "goes in", "farther", "into the background" | behind the screen | `forward` negative, [StereoAligner](processors-stereo.md#stereoaligner) X |
| "it turns", "the rotation" | existing spin | keep it unless asked |
| "too big", "touches the edges", "cut off" | size on the screen | [3D size](recipes.md#make-a-3d-object-turn), [Placer](processors-composition-sound.md#placer) |
| "too dark / light", "dull", "washed out" | brightness, contrast, saturation | [BrightnessContrast](processors-colors-image.md#brightnesscontrast), [HueSaturation](processors-colors-image.md#huesaturation) |
| "hurts the eyes", "double image", "shakes" | too much depth, views not aligned | [StereoAligner](processors-stereo.md#stereoaligner) |
| "at the start / end / in the middle" | of the clip (keys there) | `at=start` / `end` / `middle`, [key frames](processors.md#settings-and-key-frames) |

- Understand first: which thing on the screen, which change.
- Two readings give different results: take the more likely one, do it, say your reading in the end ("I took the
  board under the text"); the user corrects. Ask only when no reading is more likely, with a short question
  proposing one. Never ask for a technical word. [Act alone](assistant-actions.md#act-alone).
- Correction ("not that", "you changed everything"): compare with the screen, give back what was right, change
  what was meant.
- Video lines numbered from the bottom: **V1 = lowest = background**; upper lines drawn over lower.
- State of the project: lines, clips, selected line.

## Order of the ways

1. **Processors already on the clip**, the most direct first (listed in the state):
   - 3D model in the montage: "3D objects" (`edit_3d_clip clip=<media> scale=0.95`)
   - clip: clip panel (start, duration, fades, sound)
   - Placer, Transparency... already there: their sliders
2. Else **add one processor** (size of a photo / video: Placer).
   [Working in the panel of a processor](processors.md#working-in-the-panel-of-a-processor).
3. Last: **change the thing itself** (modeler `edit_3d_model`, colors of a color clip, shapes editor).
- "N % smaller / bigger" = relative to now: `scale=0.95` / `scale=1.05`, never `width=0.95`.

## Create, do not look for a file

- "Create", "make", "add" an object, text, title, shape, background, color, texture = tools of the application,
  never a file:
  - 3D object / 3D text: `build_3d_model` (key `AddModel3D`)
  - flat shapes, arrows, 2D texts: shapes clip (key `AddShapes`)
  - background / color: `add_background` / `add_color_clip`
  - generated video, music, sound effect: AI generators (key `AddAI`)
- `add_media` ("+"): only files of the disk named by the user.

## Add a black background

- Meaning: plain black color clip on V1 (lowest line = background of the stack).
- One gesture: `add_background color=black` (other color: name, `#RRGGBB`, `r,g,b`).
- Same by hand:
  1. palette button `AddColor` (NOT "+"); window "Color or texture clip": Color 1 R / G / B = 0 0 0, "Create"
     (`add_color_clip`)
  2. V1 holds clips: `select_line` V1, `add_line` video, `move_line` V2 `down` → new empty V1
  3. `select_line` V1, `add_to_timeline` the color clip
  4. clip panel "Duration" = duration of the montage
- Tell the user: background on V1, under all lines.

## Add a media file to the media list

The whole sequence of the import (windows, questions, END state): [flows of the medias](operation-flows.md#flows-of-the-medias).

0. Location unknown: `find_files name=... kind=video|image...`, or `list_folder` of the folder named.
1. `add_media layout=... path=<file>` (2d, parallel, crossed, left_right, anaglyph, sound; one step: path typed,
   "Done" clicked: the window of the medias is closed at the end of the step; if the step says a question is open,
   answer it, then click Done (`CloseWindow`)).
   - Layout not said: `2d`, unless the name tells (`_SBS`, `_LR` = parallel); say it ("decided: flat 2D file").
   - One file per eye ("left.mp4 and right.mp4, one per eye"): ONE step for both,
     `add_media layout=left_right path=<left file> right=<right file>`; never one step per eye.
   - Path: relative to `~/3Denlive`, else absolute.
2. Question "File outside the project folder" (saved project, file outside it): DEFAULT in automatic mode = COPY into the
   project (first button, "Yes"); leave it in place only if the user said so.
   [Why and details](medias.md#import-a-file-copied).
3. Message "3De prepares a work copy..." (OK only): closed by the assistant.
4. "Add X AND put it in the timeline / on V1" said in the same sentence: after the import, `select_line` of the line
   asked (if any), then `add_to_timeline name=<its name>` (see [Put a media on a given line](#put-a-media-on-a-given-line)).
   Nothing said about the time lines (no word timeline, time lines, line, V1 / A1, track, montage): the media stays in
   the library.
- Without `path`: the file chooser stays open; `type` the path into "File name:", then `click` "Done" (`CloseWindow`).

## Import a video, an image or a sound of another project

- "Import the video of project X": never ask first, never open, never save the project X.
- Done by the application in ONE step: it reads the project, chooses the file, then `add_media layout=<its layout>
  path=<file>` (the layout of the project: 2d, parallel...). The task ends once the media is in the library.
- Which file:
  - "the main video", "the clip", "the video of the project" = the video its montage USES (even a remix made by
    the application).
  - "the original video", "the source" = the ORIGINAL file (filmed or brought by the user).
  - A result named ("the remix", "the rendering", "the snapshot") = that result.
- By hand (the application did not find it): `project name=X` (files USED IN THE MONTAGE, ORIGINAL files, paths),
  then [add a media file](recipes.md#add-a-media-file-to-the-media-list) with that path.
- Then [put on a line](recipes.md#put-a-media-on-a-given-line) only if asked.

## Choose a file by what it shows

- "Image with a dog in folder X", "the beach photo", "the video where she dances", "French subtitles": look, never
  ask what a file shows.
1. Folder named: `view_folder path=X` (numbered thumbnails; `kind=video`; `page=2`).
   - No folder: `find_files name=... kind=image|video|subtitles`, or `project name=X`.
   - Prefer ORIGINAL files to results (`AI/`, `Montages/`, `Clips/`, `Snapshots/`, `Rendered/`), unless a project
     is named: its main video = the file its montage uses.
2. Closer look: `view_file path=<image>`, `sample_video path=<video> count=4` (`at=30,60`),
   `read_text path=<file>`.
3. Answer with the matching file (name, path), or use it:
   [Add a media file](recipes.md#add-a-media-file-to-the-media-list). None: say so.

## Add a background of another color, or a texture

- As "Add a black background", with Color 1 R / G / B (0..255: white 255 255 255, red 255 0 0...).
- Or "Palette..." (color chooser: named swatch or # value, OK).
- Texture (checkerboard, stripes, wood...): texture part of the window (look); Color 1 / Color 2 = its colors.

## Put a media on a given line

1. `select_line` (V1, V2... A1... for a sound): only when the request names a line (V2, "the audio line", "a new
   track", "above"...). "Put it in the timeline" / "on the time lines" names none → no `select_line`.
2. `add_to_timeline` the media → end of that line (after the selected clip of that line).
3. The new clip is selected: what the SAME request says of it is done now, in its clip panel:
   - its start: a time said → `type key=ClipStartTime`; relative to another clip ("after the video", "during its fade
     out", "overlapping its end by 2 s") → computed from that clip ([joins, overlaps](editing-basics.md#joins-overlaps-and-cross-fades));
   - its fades: `type key=ClipFadeIn` / `ClipFadeOut` (1 s when no duration is said). A fade of ANOTHER clip named in the
     request ("on its fade-out" of the V2 clip) is a place, not a fade of the new clip.
- Example "add the 3D clip to V1 with a 1 s fade-in overlapping the V2 clip on its fade-out, and a 1 s fade-out", V2 clip
  0.0-20.0 s with fade out 1 s: `select_line` V1, `add_to_timeline`, `ClipStartTime` 00:00:19:00, `ClipFadeIn`
  00:00:01:00, `ClipFadeOut` 00:00:01:00.
- A media already put on the time lines by this request is never added again: the next part changes that clip
  (`select_clip`, its start, its fades).
- No selection: end of V1.
- A line that does not exist yet (between two lines, on top, at the bottom): [put a media on a NEW line](recipes.md#put-a-media-on-a-new-line-between-two-lines-above-below-on-top).

## Put a media on a NEW line: between two lines, above, below, on top

- "between V1 and V2", "above V1", "below V2", "on a new line", "on top", "under everything" = a line that does not exist yet:
  never `select_line` V1 / V2 and add (that puts it on an existing line, over or under the others by chance).
- `add_line` puts the new line just ABOVE the selected line; the lines are named again from the bottom.
- Between Vk and Vk+1 (above Vk, below Vk+1): `select_line` Vk, `add_line` video, `select_line` Vk+1 (the new line), `add_to_timeline` the media.
  - Example "between V1 and V2": `select_line` V1, `add_line`, `select_line` V2, `add_to_timeline`. The old V2 is now V3.
- On top: `select_line` the top line Vn, `add_line`, `select_line` Vn+1, `add_to_timeline`.
- At the bottom (below V1): `select_line` V1, `add_line`, `move_line` V2 `down` (the new line is now V1), `select_line` V1, `add_to_timeline`.
- A sound: the same with the audio lines (A1..., `add_line kind=audio`).
- Check in STATE: the clip is on the new line, the other clips did not move.
- Related: [put on a given line](recipes.md#put-a-media-on-a-given-line), [add a line](recipes.md#add-a-line), [where things are](editing-basics.md#where-things-are).

## Add a line

- `add_line` (video / audio): above the selected line of its kind, else above the selected clip's line, else top.
- Then `move_line` up / down.

## Open a project X

- Projects listed in the state ("Projects found there", paths). Open without asking.
1. `open_project name=X` (or `path=` .3De / folder): Open button, path typed, "Open".
2. Unsaved changes question: as the user said, else Yes = save (nothing lost); say it.
3. Continue the request (`open_project`, `LOOK`, then the next recipe).
- X not listed: `find_files name=X kind=project`; found → `open_project path=`; not found → ask (no default: other
  name, or [create it](recipes.md#create-a-project-named-x)).

## Create a project named X

- Do the other requested actions in the current new project.
- Then `save_project_as name=X` (→ `~/3Denlive/X/X.3De`).
- "Create the project X ... and save" = two uses: the creation saves it under X, the save at the end is a plain
  `save_project` (no other name: never a word of the request taken as its name).

## Make a clip brighter, darker, more contrasted

1. `add_processor name=BrightnessContrast clip=<media>`.
2. `set_value key=Brightness value=2000` (negative = darker); `set_value key=Contrast value=500`.
- Colors: `HueSaturation`, `ColorTemperature`, `Vibrance`, `Curves`.

## Convert a 2D photo or video to 3D

1. `select_clip` the 2D media clip.
2. `add_processor name=Depthmap`.
   - A question "this clip has no depth map: compute it?" opens: answered Yes by the application (default).
   - The window "Calcul de carte de profondeur" (model choice) opens: `click` its button "Calculer" (the model Depth Anything V2
     Small is already checked: Apache-2.0, free for commercial use). The driver clicks it by itself after each step; if it did
     not, `click id=<the button Calculer>` (the controls are listed; the other button is "Annuler" = cancel, there is no "OK").
3. The progress window shows the computation (a video: long; only the part shown by the clip); the next steps wait for the end. Tell the user the model and where to follow it.
- The conversion was asked ("2D to 3D"): start it. Not asked (only adding the processor): click "Annuler".

## Cut a clip at a time

- "Cut X at N seconds", "split X at N s" = TWO clips, both kept (not a shorter clip: [Shorten a clip](recipes.md#shorten-a-clip-limit-it-to-n-seconds-end-it-at-a-time-trim-its-beginning)).

1. `set_time time=00:00:12:50` (or `seconds=12.5`).
2. `select_clip`. Look: clip panel.
3. `click key=CutAtPos`.

## Shorten a clip, limit it to N seconds, end it at a time, trim its beginning

- A clip must exist: after `add_to_timeline` in the same request, it does.
- "Limit to 15 s", "shorten to 5 s", "make it 10 s long" = duration: `select_clip`, then `type key=ClipDuration text=00:00:15:00`.
- "End at 20 s" = `type key=ClipEndTime text=00:00:20:00`. "Skip the first 10 s" = `type key=ClipShift text=00:00:10:00`.
- Not `add_to_timeline` (it adds the clip again). Start time on the time lines = a move: [Put a media on a given line](recipes.md#put-a-media-on-a-given-line).
- Fields: [clip times](editing-basics.md#clip-times-start-end-duration-shift).
- A clip with a depth effect made LONGER than its depth map: question "compute the missing part?" → answered Yes by
  the application: [part of a video](depth-and-3d-conversion.md#depth-map-of-a-part-of-a-video-clip-made-longer-missing-part).

## Delete a clip

- `delete_clip clip=<media> line=V1` (select alone, Delete; result names the clip).
- By hand: select, Delete, or `TrashClip`.
- The user asked for the deletion: do it, no confirmation (`undo` brings it back). Which clip is unclear (two
  fit equally): ask. [Keyboard shortcuts](timelines.md#keyboard-shortcuts).

## Slow down or speed up a clip

- `add_processor name=Speed clip=<media>`, `type key=SpeedPercent text=50` (half; 200 = twice as fast).

## Fade in / fade out

- [Fades, where a fade out starts](editing-basics.md#fades-where-a-fade-in-ends-where-a-fade-out-starts).
- `select_clip clip=<media>`, `type key=ClipFadeIn text=00:00:01:00`, `type key=ClipFadeOut text=00:00:01:00`
  (same plan; 1 second).
- A clip put on the time lines with its fades in the same request ("add X to V1 with a 1 s fade-in"): the fades are
  typed right after `add_to_timeline` ([put on a line](recipes.md#put-a-media-on-a-given-line)).
- A fade-in that overlaps another clip (a cross-fade: "a 1 s fade-in overlapping the V2 clip on its fade-out"): the
  clip starts where the other one starts its fade out: `type key=ClipStartTime` (that time), then the fade
  ([joins, overlaps](editing-basics.md#joins-overlaps-and-cross-fades)).

## Any setting of a processor

- `add_processor name=<class name> clip=<media>`.
- Each slider by its HELP KEY: `set_value key=<help key> value=<value>` (no id).
- Keys, scales, typical values: [stereo](processors-stereo.md), [colors](processors-colors-image.md),
  [composition and sound](processors-composition-sound.md).
- Already on the clip: `select_clip name=<media>`, then its keys (title click if not listed).

## Change the stereo view of the monitor (anaglyph, side by side...)

- `click key=Glasses`, look, choose the mode.

## Play the montage

- `click` play (play.gif, below the monitor). Same button stops.

## Render the montage to a video

- `click key=Render`. Look: rendering window.
- Fill as asked (`_P` checked by default), click start.
- Tell the user to follow the progress there. Long montage: start it anyway (the user asked), say it takes time.

## Create a 3D object (3D text, objects, materials)

- Write the objects of what the request names, nothing more: a title or a text alone = ONE text object; no board, floor or background unless asked; a thing made of parts gets its parts (a table = a top and four legs).
- ONE gesture (opens the modeler if needed, saves; adds the clip only when the time lines / montage are asked, else `add_to_timeline=false`).
- Example 1: "a 3D title Welcome" = one object:

```
ACTIONS <one sentence in the language of the user: "I build the 3D title in the 3D modeler.">
build_3d_model name=Welcome
object shape=text text=Welcome thickness=0.2 position=0,0,0
LOOK
```

- Example 2: "3D text "3Denlive" in brushed aluminum inlaid in a wooden board" = two objects:

```
ACTIONS <one sentence in the language of the user: "I build the 3D logo in the 3D modeler.">
build_3d_model name=3Denlive logo group=true
object shape=cube size=5.5,1.6,0.3 position=0,0.5,-0.15 texture=Walnut
object shape=text text=3Denlive thickness=0.2 position=0,0.5,0 texture=Brushed aluminum
LOOK
```

- One `object` line per object, right after `build_3d_model`.
- Shapes: cube (board, box, plank), sphere, cylinder, cone, torus, pyramid, plane, tube, text.
- Units:
  - cube 1 x 1 x 1 at size 1; Y up; front toward the camera along +Z
  - text line 1 high; "3Denlive" ≈ 4.5 wide
  - "inlaid": board front at Z 0, text at Z 0
  - "on": text at Z = half board thickness + half its own
- `texture`: library name
  - wood: "Walnut", "Honey wood", "Light knotty pine", "Dark wood", "Mahogany"
  - metal: "Brushed aluminum", "Brushed steel", "Brushed gold", "Brushed copper"
  - stone: "Marble"...
  - or `color` (name, `#RRGGBB`)
- `group=true` (default with several), `save=false` (modeler left open), `add_to_timeline=false` (media list only).
- By hand: `AddModel3D`; "Add a shape" > shape; "Text" field; Position / Rotation / Scale; "Texture..." >
  "Modify..." > texture > "All the faces" > "Apply"; tree selection, "Group"; name; "Save".
- After:
  - clip already added; montage has a duration → `type` it into "Duration"
  - size: `width=0.75` in `build_3d_model` (3/4 of the width; default = whole model framed); later
    `edit_3d_clip clip=<media> scale=...`

## Make a 3D object turn, change the size of a 3D object or a clip on the screen

- General: [Stereoscopy](stereoscopy.md#how-each-kind), [key frames](processors.md#settings-and-key-frames),
  [3D models](3d-models-and-shapes.md#size-framing),
  [gestures](assistant-actions.md#gestures-on-the-parts-drawn).
- **Turn during the clip** ("rotate 360° over the clip", "two turns during the clip"): keys of the clip:
  - `edit_3d_clip clip=<media> rotate=360 axis=y` (720 = two turns; `axis=x` head over heels, `z` like a wheel).
  - Keys at the start, the end and every 90° between (one key per 360° would not turn).
  - Follows the duration of the clip; the model itself unchanged.
- **Turn all the time** ("continuously", "without end", a speed: "one turn every 5 seconds"): auto rotation of the model, all its clips:
  - one turn in N s: `edit_3d_model name=<media> spin=<360 / N>` (5 s: `spin=72`).
  - "one turn every N s" = a speed (this), never a turn over the clip.
- **Size of a 3D model in the montage** ("3D objects" of its clip):
  - goal ("fill without touching edges", "half the screen"): `edit_3d_clip clip=<media> at=middle fill=0.95`
    (or `fill=0.5`); scale computed
  - ratio, whole clip: `edit_3d_clip clip=<media> scale=0.95` (every key)
  - at a time: `at=middle scale=1.2` = 1.2 x the size at the clip start (absolute)
  - not a Placer (refused)
  - the model itself (all clips): `edit_3d_model name=<media> width=0.75` or `frame=true`
- **Bring forward, then back** (out of the screen; never the spin or a rotation; spin kept):

  ```
  ACTIONS <in the language of the user: "The logo comes toward the viewer in the middle, then goes back.">
  edit_3d_clip clip=<media> at=start key=true
  edit_3d_clip clip=<media> at=end key=true
  edit_3d_clip clip=<media> at=middle fill=0.9 by=forward
  LOOK
  ```

  - `fill=0.9 by=forward`: as near as possible, at most 90 % of the frame (whole turn); computed.
  - "slightly forward": `forward=0.1`. "fill the screen": `fill=0.95`.
  - Keys at start and end FIRST (they keep the place of now); `at=start` / `at=end` = first / last image
    ([Move the time cursor](monitor-and-playback.md#move-the-time-cursor)).
  - Check: `measure clip=<media> at=start,middle,end`.
    - Done: middle "bigger", "more in front", no edge; end "the same" → DONE.
    - Middle touches an edge / not visible: `undo count=1`, smaller `forward` (0.15)
      ([Check a change](assistant-actions.md#check-a-change)).
- **Texture of an existing 3D object** (in the model):
  - ONLY the part named: `edit_3d_model name=<media> texture=Light oak target=Cube`
  - "board", "plate", "box" = cube; "text", "letters" = text
  - one step per part ("board in oak, text in aluminum" = two steps)
  - `target=all` only for the whole model
  - `describe name=<media>`: objects and textures of now
  - the names of the objects (`target=`): as in the tree of the modeler ("Cube 2", "Text « 3Denlive »"); a part
    of the name is enough ("Cube")
- **Photo or video smaller / larger** (no own size): Placer, slider S.
  - S: 0 = unchanged; -1340 = 75 %; -2930 = 50 %; +1000 = 116 %
  - `add_processor name=Placer clip=<media>`, `set_value key=PlaceS value=-2930`
  - never "Time scale" (zoom of the time lines)
- **Both** for a 3D model (smaller + turn): `edit_3d_model name=<media> width=0.75 spin=72`.
