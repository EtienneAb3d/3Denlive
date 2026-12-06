# Recipes: typical tasks and how to do them

Each recipe says what a request means when the user says nothing more, then the gestures to carry it out (see
assistant-actions.md). "Look" means: end the steps with `LOOK` and continue with the new controls.
Follow the recipe; adapt it only when the user asks for something else (another color, another line...).

## Understand the user: everyday words, read against the screen

The user does not know the technical vocabulary of 3D editing. He describes what he **sees** and what he wants
to **see**, with his everyday words. Interpret the request against the screenshot (capture `monitor` when needed)
and the state of the project, then translate it into the settings yourself:

| The user says | He means | Where |
| --- | --- | --- |
| "the board", "the plate", "the support", "the base" | the cube (box) of a 3D model, under / behind the text | `target=Cube` |
| "the text", "the letters", "the title", "the logo" (its letters) | the extruded text of a 3D model | `target=Texte` / `Text` |
| "comes out", "toward me", "pops out", "closer" | in front of the screen (depth, parallax) | [Stereoscopy](stereoscopy.md#depth--parallax), `forward` |
| "goes in", "farther", "into the background" | behind the screen | `forward` negative, [StereoAligner](processors-stereo.md#stereoaligner) X |
| "it turns", "the rotation" | the auto rotation (spin) already there | keep it unless asked |
| "too big", "touches the edges", "cut off" | the size on the screen | [Size of a 3D object](recipes.md#make-a-3d-object-turn), [Placer](processors-composition-sound.md#placer) |
| "too dark / too light", "dull", "washed out" | brightness, contrast, saturation | [BrightnessContrast](processors-colors-image.md#brightnesscontrast), [HueSaturation](processors-colors-image.md#huesaturation) |
| "it hurts the eyes", "double image", "it shakes" | too much depth, or the views not aligned | [StereoAligner](processors-stereo.md#stereoaligner) |
| "at the start", "at the end", "in the middle" | of the clip (key frames there) | `at=start` / `end` / `middle`, [key frames](processors.md#settings-and-key-frames) |

- Always try to understand first: the thing on the screen he means, the change he wants to see.
- Ask only when two readings remain and they give different results, with a short question that proposes your
  reading ("Do you mean the wooden board under the text?"). Never ask for a technical word he cannot know.
- A correction ("not that", "you changed everything") says what he sees is wrong: compare with the screen, give
  back what was right, and change what he meant.

The video lines are numbered from the bottom: **V1 is the lowest line, the background of the stack**; a line above
is drawn over the lines below it. The state of the project lists the lines, their clips and which line is
selected.

## Order of the ways

1. **The processors already on the clip**, the one most directly about what is to change first (listed in the
   state): a 3D model in the montage = its processor "3D objects" (`edit_3d_clip clip=<media> scale=0.95`); a
   clip = its clip panel (start, duration, fades, sound); a Placer, Transparency... already there = its sliders.
2. Only when they cannot: **add one processor** that does what they cannot (the size of a photo or a video:
   Placer).
   The processors and their panels: [Working in the panel of a processor](processors.md#working-in-the-panel-of-a-processor).
3. Last: **change the thing itself** (the modeler of a 3D model `edit_3d_model`, the colors of a color clip, the
   shapes editor): its change goes through the processors of its clips, which may undo it.

"N % smaller / bigger" is relative to the size of now: `scale=0.95` / `scale=1.05`, never `width=0.95`.

## Create, do not look for a file

"Create", "make", "add" a 3D object, a text, a title, a shape, a background, a color, a texture... = build it with
the tools of the application, never look for a file: 3D object or 3D text = `build_3d_model` (the 3D modeler, key `AddModel3D`,
cube icon of the media list); flat shapes, arrows, 2D texts = the shapes clip (key `AddShapes`); background or color =
`add_background` / `add_color_clip`; video, music, sound effect generated from a text = the AI generators (key
`AddAI`). `add_media` ("+") is only for files of the disk that the user names (a photo, a video, a sound).

## Add a black background

Meaning, when the user says nothing more: a plain black color clip, on the lowest video line (V1), which becomes
the background of the whole stack.

One gesture does it all: `add_background color=black` (another color: its name, `#RRGGBB` or
`r,g,b`). It is the same as the steps below, done by hand by the user:

1. Create the color clip: the palette button (key `AddColor`) of the media list (NOT "+", which adds files); in
   the window "Color or texture clip", Color 1 R / G / B = 0 0 0, then "Create" (gesture `add_color_clip`).
2. V1 holds clips: `select_line` V1, `add_line` (video), `move_line` V2 `down`: the new empty line is V1.
3. `select_line` V1, then `add_to_timeline` with the name of the color clip.
4. In the clip panel, "Duration" = the duration of the montage.

Tell the user that the background is on V1, under all the other lines.

## Add a media file to the media list

0. Not sure where the file is: `find_files` with its name (kind `video`, `image`...), or `list_folder` of the folder
   the user named (inquiries).
1. `add_media` with the layout (2d, parallel, crossed, left_right, anaglyph, sound; ask when the user does not say
   and the file name does not tell, e.g. `_SBS`, `_LR` = parallel). Look: the file chooser of the application.
2. `type` the path of the file into "File name:" (relative to `~/3Denlive`, else absolute; Enter). A question may ask to copy the file into the
   project folder: answer as the user said, else "Yes" for a saved project.
3. The loading of a video may show the message "3De prepares a work copy..." (OK only): the assistant closes it
   by itself. Then `click` "Done" (key `CloseWindow`) of the window of the medias, in the same plan: the procedure
   ends on the main window. Look: the media is in the media list, its work copies made (shown over the monitor).

## Import a video, an image or a sound of another project

"Import the video of the project X", "take the clip of my project X": never ask its name first; read the
project:

1. `project name=X` (inquiry; X as the user says it, the projects are listed in the state). It gives:
   - its medias: kind, name, file, duration, references in its montages;
   - the renderings of its montages;
   - the media files of its folder.
2. Choose from them. **The ORIGINAL file first**, the source the user filmed or brought; `project` marks the files
   [ORIGINAL] / made by the application. "the video", "the clip" = its original video, even when the project
   uses an AI result made from it (a remix in `AI/`). A result of the application only when the user says so:
   "the remix", "the AI video", "the rendering of the montage", "the snapshot". Ask only when several originals fit
   equally.
3. Add it here: [Add a media file to the media list](recipes.md#add-a-media-file-to-the-media-list)
   (`add_media layout=2d`, then `type` its path into "File name:"), then
   [put it on the time lines](recipes.md#put-a-media-on-a-given-line) when asked.

## Choose a file by what it shows

"Find an image with a dog in the folder X", "take the photo of the beach", "the video where she dances", "the
subtitles in French": look at the candidates before choosing, never ask the user what a file shows:

1. A folder named: `view_folder path=X` (all its images as numbered thumbnails in one look; `kind=video` for its
   videos, `page=2` for the next ones). No folder named: `find_files name=... kind=image|video|subtitles` (or
   `project name=X` for the files of a project).
   Prefer the ORIGINAL files to those the application made (in `AI/`, `Montages/`, `Clips/`, `Snapshots/`,
   `Rendered/`), unless the user asks for a result.
2. Look closer at the candidate: `view_file path=<image>` for a photo, `sample_video path=<video> count=4` for a video (one sheet
   of images with their times; `at=30,60` around a scene), `read_text path=<file>` for subtitles or notes.
3. Answer with the file that matches (its name and path), or use it when asked:
   [Add a media file to the media list](recipes.md#add-a-media-file-to-the-media-list). None matches: say so.

## Add a background of another color, or a texture

As "Add a black background", with the color typed into "Color 1 R / G / B" (0 to 255: white 255 255 255, red 255
0 0...), or chosen with its button "Palette..." (the color chooser of the application: a named swatch, or the #
value, then OK). For a texture (checkerboard, stripes, wood...): choose it in the texture part of the window (look at its
controls), Color 1 and Color 2 being its two colors.

## Put a media on a given line

1. `select_line` with the line (V1, V2... or A1... for a sound).
2. `add_to_timeline` with the name of the media: the clip goes at the end of that line (after the selected clip
   when a clip of that line is selected).

Without a selection, `add_to_timeline` puts the media at the end of V1.

## Add a line

`add_line` (video or audio): inserted just above the selected line of its kind, else above the line of the
selected clip, else on top. Then `move_line` up / down to place it.

## Open a project X

The projects found in the folder of the projects are listed in the state of the project ("Projects found there",
with their paths). The assistant opens it by itself, without asking the user to choose:

1. `open_project` with `name` X (a project of that list) or `path` (its .3De file or its folder). The gesture
   clicks Open of the main toolbar, types the path into "Project file:" of the window "Open a project" and clicks
   its "Open" button, as the user would.
2. When the project in progress has unsaved changes, the application asks first whether to save them (a question
   window): answer as the user said, else ask the user.
3. Then go on with the rest of the request ("Open X and add a black background": `open_project`, `LOOK`,
   then the recipe "Add a black background").

When X is not in the list: `find_files` with `name` X and `kind` `project` (inquiry); found: `open_project` with its
`path`; not found: ask the user (another name, or create it: "Create a project named X").

## Create a project named X

See the basic rules of assistant-actions.md: do the other requested actions in the current new project, then
`save_project_as` with the name X (stored in `~/3Denlive/X/X.3De`).

## Make a clip brighter, darker, more contrasted

1. `add_processor name=BrightnessContrast clip=<name of the media of the clip>` (the clip is selected first).
2. `set_value key=Brightness value=2000` (brighter; negative: darker), `set_value key=Contrast value=500`.

Colors: `HueSaturation` (saturation, hue), `ColorTemperature` (warmer / cooler), `Vibrance`, `Curves`.

## Convert a 2D photo or video to 3D

1. `select_clip` with the clip of the 2D media.
2. `add_processor` `Depthmap`. Look: the application proposes to compute the depth map with AI (a window).
3. Tell the user what it will compute (model, time); `click` its button to start only when the user asked for
   the conversion. The progress is in its own window.

## Cut a clip at a time

1. `set_time` with the time of the cut (`set_time time=00:00:12:50` or `set_time seconds=12.5`).
2. `select_clip` with the clip. Look: the clip panel is shown.
3. `click` the button of key `CutAtPos` ("Cut at position").

## Delete a clip

`delete_clip clip=<media> line=V1`: it selects that clip alone, then presses Delete over the time lines (the
result says which clip was deleted). By hand: select the clip, then Delete, or the button of key `TrashClip` of the
clip panel. Ask the user first when the request is
not explicit. See [Keyboard shortcuts](timelines.md#keyboard-shortcuts).

## Slow down or speed up a clip

`add_processor name=Speed clip=<media>`, then `type key=SpeedPercent text=50` (half speed; 200: twice as fast).

## Fade in / fade out

(What a fade is, where a fade out starts, cross-fades: [Video editing basics](editing-basics.md#fades-where-a-fade-in-ends-where-a-fade-out-starts).)

`select_clip clip=<media>`, then `type key=ClipFadeIn text=00:00:01:00` and `type key=ClipFadeOut text=00:00:01:00`
(clock hh:mm:ss:cc: 1 second) in the same plan (the fields named by their help keys).

## Any setting of a processor

`add_processor name=<class name> clip=<name of the media of the clip>`, then each slider named by its HELP KEY:
`set_value key=<help key> value=<value>` (no id needed). The help keys, scales and typical values of every
processor are in processors-stereo.md, processors-colors-image.md and processors-composition-sound.md. A
processor already on the clip: `select_clip name=<media>`, then its sliders by their keys (open its panel by its
title when its sliders are not listed).

## Change the stereo view of the monitor (anaglyph, side by side...)

`click` the button of key `Glasses` (monitor toolbar), look, then choose the mode in what opens.

## Play the montage

`click` the play button (icon play.gif, below the monitor). The same button stops.

## Render the montage to a video

`click` the button of key `Render` (main toolbar). Look: the rendering window. Fill its fields as asked (formats:
`_P` parallel is checked by default), then click its button to start, and tell the user to follow the progress in
that window. Ask first when the montage is long.

## Create a 3D object (3D text, objects, materials)

Example: "a 3D text "3Denlive" in brushed aluminum inlaid in a wooden board". The 3D modeler builds it from basic
shapes; then it becomes a media and a clip. ONE gesture does it all (it opens the modeler when needed, works in
it even when it is open, then saves the model and adds its clip):

```
ACTIONS <one sentence in the language of the user: "I build the 3D logo in the 3D modeler.">
build_3d_model name=3Denlive logo group=true
object shape=cube size=5.5,1.6,0.3 position=0,0.5,-0.15 texture=Walnut
object shape=text text=3Denlive thickness=0.2 position=0,0.5,0 texture=Brushed aluminum
LOOK
```

(one `object` line per object, just after the `build_3d_model` line)

- Shapes: cube (a board, a box, a plank), sphere, cylinder, cone, torus, pyramid, plane, tube, text.
- Units: a cube is 1 x 1 x 1 at size 1; Y is up; the front faces the camera along +Z. A line of text is 1 high,
  "3Denlive" about 4.5 wide. "Inlaid" (incrusté) = the text sunk half its thickness into the front of the board
  (board front at Z 0, text at Z 0); "on" = in front of it (text at Z = half the board thickness + half its own).
- `texture`: a name of the texture library (wood: "Walnut", "Honey wood", "Light knotty pine", "Dark wood",
  "Mahogany"; metal: "Brushed aluminum", "Brushed steel", "Brushed gold", "Brushed copper"; stone: "Marble"...);
  or `color` (a name, `#RRGGBB`).
- `"group": true` groups the objects (default with several); `"save": false` leaves the modeler open;
  `"add_to_timeline": false` keeps it only in the media list.

By hand (the same steps, for the user): cube button (key `AddModel3D`); "Add a shape" > a shape button; the text
in the field of the section "Text"; the fields "Position", "Rotation", "Scale"; "Texture..." > "Modify..." > the
texture > "All the faces" > "Apply"; select the objects in the tree, "Group"; a name; "Save".

After the gesture:

7. The clip is already added (after the selected clip). When the montage has a duration, `type` it into
   "Duration" of the clip panel.
8. Size on the screen: in `build_3d_model` itself, `width=0.75` = the object takes 3/4 of the width of the image
   (by default the whole model is framed). Later, in the montage: `edit_3d_clip clip=<media> scale=...`.

## Make a 3D object turn, change the size of a 3D object or a clip on the screen

General parts: [Stereoscopy](stereoscopy.md#how-each-kind), [key frames](processors.md#settings-and-key-frames), [the 3D models](3d-models-and-shapes.md#size-framing),
the gestures `edit_3d_clip` / `edit_3d_model` ([Gestures on the parts drawn](assistant-actions.md#gestures-on-the-parts-drawn)).

- **Turn** (a full turn in N seconds, around its vertical axis): the auto rotation of the model, in degrees per
  second = 360 / N, e.g. a turn in 5 s: `edit_3d_model name=<the 3D model media> spin=72`. Not key frames of
  rotation: 0 and 360 degrees are the same orientation (nothing turns). Then the clip lasts N s for one turn
  ("Duration" of the clip panel).
- **Size on the screen of a 3D model in the montage**: its processor "3D objects", on its clip.
  - A goal ("fill the screen without touching the edges", "half of the screen"):
    `edit_3d_clip clip=<media> at=middle fill=0.95` (or `fill=0.5`): the application computes the scale.
  - A change by a ratio, for the whole clip: `edit_3d_clip clip=<media> scale=0.95` (no time: every key 5 %
    smaller). At a time (`at=middle scale=1.2`): 1.2 times its size at the start of the clip (absolute). Not a Placer (refused). Only when the model itself is to change (all its clips):
  `edit_3d_model name=<media> width=0.75` (3/4 of the width of the image) or `frame=true`.
- **Bring a 3D object forward, then back to its place** (stereo: out of the screen toward the viewer, see
  stereoscopy.md; never the spin nor a rotation; a spin already there stays):
  ```
  ACTIONS <in the language of the user: "The logo comes toward the viewer in the middle, then goes back.">
  edit_3d_clip clip=<media> at=start key=true
  edit_3d_clip clip=<media> at=end key=true
  edit_3d_clip clip=<media> at=middle fill=0.9 by=forward
  LOOK
  ```
  `fill=0.9 by=forward`: as near as possible while it takes at most 90 % of the frame (over a whole turn), the
  value computed by the application; "slightly forward": `forward=0.1` instead; "fill the screen": `fill=0.95`.
  The keys at the start and the end keep the place of now (`at=start` / `at=end` = the buttons of the clip: its
  first and last images, [Move the time cursor](monitor-and-playback.md#move-the-time-cursor)); add them BEFORE
  the change of the middle, so that they hold the value of the start (a key added after it copies the changed
  value). The middle one brings it 30 % nearer. Then check it:
  `measure clip=<media> at=start,middle,end`. Done when, compared with the start, the middle is "bigger" and
  "more in front" and does not touch an edge, and the end is "the same": then DONE. Only when the middle touches
  an edge or is not visible: `undo count=1` (the forward only: the keys of the start and the end stay), then
  `forward` smaller (0.15) ([Check a change](assistant-actions.md#check-a-change)).
- **Change the texture of a 3D object already made** (its own setting, in the model):
  ONLY the part the user names: `edit_3d_model name=<media> texture=Light oak target=Cube` ("the board",
  "the plate", "the box" = the cube; "the text", "the letters" = the text). One step per part, each with its
  own texture ("the board in oak, the text in brushed aluminum" = two steps). `target=all` only when the user
  asks for the whole model. `describe name=<media>` gives the objects and their textures of now.
- **Smaller / larger on the screen, a photo or a video** (no size of its own): the Placer of the clip, slider S
  (0 = unchanged; -1340 = 75 %, -2930 = 50 %; +1000 = 116 %): `add_processor name=Placer clip=<media>`,
  `set_value key=PlaceS value=-2930`. Never the "Time scale" slider (zoom of the time lines).
- **Both** for a 3D model ("make it smaller and make it turn"): one gesture,
  `edit_3d_model name=<media> width=0.75 spin=72`.