# 3D models, shapes and texts

## Shapes clips

- Flat 2D drawings over the image: rectangles, ellipses (circles), triangles, diamonds, hexagons, stars, arrows, lines, 2D texts.
- Not a 3D object: a 3D object or a 3D title is made in the [3D modeler](#3d-modeler).
- Media list button, key `AddShapes` → window "Shapes": tools on the left (one per kind of shape), the frame on the right.
- A shape: its tool clicked, then dragged on the frame; its text typed in the text field (key `ShapesText`).
- Its style in the panel: fill color, border, opacity (slider `ShapesOpacity`), depth (slider `ShapesDepth`).
- Depth = parallax in % of the frame width: negative = in front of the screen (toward the viewer), positive = behind.
- Save → a shapes clip in the media list ("Shapes"; its name in the media panel, key `MediaName`).
- Clips get the Shapes processor: the shapes are edited on the monitor at the time cursor, a key is made there.
- Moving shapes = keys: the shapes go from key to key (place, depth, opacity, color interpolated).
- Pencil of the media: edit again. See [create 2D shapes](#create-2d-shapes), [animate 2D shapes](#animate-2d-shapes).

## Create 2D shapes

- Assistant step: `build_shapes name=<name>`, then one `object` line per shape, then the clip on the time lines.
- `object shape=<rectangle|ellipse|triangle|diamond|hexagon|star|arrow|line|text> text=<for a text> x=<0..1> y=<0..1> size=<0..1> color=<color> border=<color|none> depth=<%> opacity=<%>`
- x, y = the MIDDLE of the shape in the frame: x 0 left, 1 right; y 0 top, 1 bottom; 0.5 0.5 = the center.
- size = its height, part of the frame height: 0.25 = a quarter; a text 0.08 to 0.15.
- color = a name of the palette (Red, Yellow, White...) or #RRGGBB; a text takes the color as its letters.
- depth = % of the frame width: -3 = clearly in front of the screen, 0 = on the screen, 3 = behind.
- Only the shapes the user describes, nothing more; a circle = ellipse.
- Example: a yellow star on the left: `object shape=star x=0.2 y=0.5 size=0.25 color=Yellow`.
- Example: the title "Fin" at the top, white: `object shape=text text=Fin x=0.5 y=0.15 size=0.12 color=White`.

## Animate 2D shapes

- Assistant step: `animate_shapes clip=<shapes clip> shape=<its text, its kind or its number> at=<start|middle|end|N%> x= y= depth= opacity=`
- One step = one key: the shape at that time of the clip; between two keys it moves smoothly.
- A move = two steps: the place at `at=start`, then the place at `at=end` (or at a %).
- Across the image from left to right: `at=start x=0.1`, then `at=end x=0.9` (y kept).
- Coming toward the viewer = depth more negative at the end: `at=start depth=0`, then `at=end depth=-5`.
- Going away = depth positive at the end. Appearing = `opacity=0` at start, `opacity=100` later.
- Changing color: `at=end color=Red` (the color goes from the one before to red over the clip).
- Only the values that change at that time are given; x, y are the middle of the shape in the frame (0..1).

## Subtitles (texts over a clip)

- Processor `Subtitles` (Video folder): .srt / .vtt over any clip.
- Panel: file, text style.

## 3D modeler

- Media list button, key `AddModel3D` (cube) → window "3D model".
- Recipe: [Create a 3D object](recipes.md#create-a-3d-object).
- Window layout:
  - middle: 3D view
  - left, "Add a shape": combo "Basic shapes" / "Objects"; buttons Cube, Sphere, Cylinder, Cone, Torus, Pyramid,
    Plane, Tube, Text
  - "Snap", tree of the objects, Duplicate / Delete / Color / Texture..., Group / Ungroup
  - "Selection": tools Move / Rotate / Scale, axes Free / X / Y / Z, rows Position / Rotation / Scale (X, Y, Z)
  - "Text": text field, font, Bold / Italic, Thickness
  - "View": Front / Right / Top / Perspective / Frame (F), Floor grid, Stereo preview
  - "Stereo and animation": Depth, Turntable (°/s); Lamp
  - Undo / Redo, name field, Cancel / Save
- Objects library: 542 objects (furniture, animals, vehicles...), downloaded at first use.
- A 3D object made from a photo by the AI: [3D object from a photo](ai-tools.md#3d-object-from-a-photo-flito);
  its tree node is named as the object (its file `AI/<name>.glb`, gathered and packed with the project).
- Click = select; handles; X / Y / Z constraints; number fields; groups.
- Texture...: colors, procedural, images, or an image / video of the media list, per face.
- Camera: orbit, depth (eye separation), spin (turntable). Lamp: on the camera or in the scene.
- Stereo preview = view mode of the monitor.
- Its clips: processor Objects3D (key frames of objects and camera; "Edit the 3D model" reopens the modeler).

## Color backgrounds and textures

- Media list button, key `AddColor`.
- Plain color, two-color texture, library texture (wood, metal, stone...), or an image.
- Tiled: tile size, offset, rotation.

## Size, framing, rotation and texture of a 3D model

- Recipes: [turn, size, forward](recipes.md#make-a-3d-object-turn), [create](recipes.md#create-a-3d-object).
- Depth: [Stereoscopy](stereoscopy.md#how-each-kind).
- In the montage, first the "3D objects" processor of its clip:
  - `edit_3d_clip clip=<media> scale=0.95` = 5 % smaller than now (in the keys).
- The model itself (all its clips): `edit_3d_model name=<media> ...`
  - `width=0.75`: model = 3/4 of the image width
  - `frame=true`: whole model fitted
  - `scale=0.5`: objects at half size
  - `spin=72`: full turn in 5 s (360 / duration)
- By hand: pencil of the media, "Frame (F)", mouse wheel in the view, Scale fields, "Auto rotation".
