# 3D models, shapes and texts

## Shapes clips

Media list button key `AddShapes`: a popup to create a shapes clip (rectangles, ellipses, arrows, lines, texts),
each with a depth (in front of or behind the screen). Its clips have the Shapes processor: the shapes can be
edited on the monitor, with key frames (shapes moving over time). The pencil of the media edits the shapes again.

## Subtitles (texts over a clip)

The `Subtitles` processor (Video folder) shows the subtitles of a .srt / .vtt file over any clip; its panel
chooses the file and the style of the text.

## 3D modeler

Media list button key `AddModel3D` (cube icon): the mini 3D modeler (window "3D model"). Step by step recipe:
"Create a 3D object" in recipes.md.

Layout of the window: the 3D view in the middle; on the left: "Add a shape" (combo "Basic shapes" / "Objects",
then one button per shape: Cube, Sphere, Cylinder, Cone, Torus, Pyramid, Plane, Tube, Text), "Snap", the tree of
the objects, Duplicate / Delete / Color / Texture..., Group / Ungroup; section "Selection": tools Move / Rotate /
Scale, axes Free / X / Y / Z, rows Position / Rotation / Scale (X, Y, Z number fields); section "Text": the text
field, font, Bold / Italic, Thickness; section "View": Front / Right / Top / Perspective / Frame (F), Floor grid,
Stereo preview; section "Stereo and animation": Depth, Turntable (°/s); Lamp; Undo / Redo; name field; Cancel /
Save.

- "Add a shape": basic shapes (cube, sphere, cylinder, cone, torus, pyramid, plane, tube, 3D text) or objects of
  the library (542 objects: furniture, animals, vehicles... downloaded at their first use).
- Select with a click; tools Move / Rotate / Scale with handles; X / Y / Z constraints; numeric fields; groups.
- Texture... : colors, procedural textures, images, or an image / video of the media list on each face.
- Camera: orbit, depth (eye separation), spin (turntable). Lamp: on the camera or placed in the scene.
- The stereo preview uses the view mode of the monitor.

Its clips get the Objects3D processor: key frames moving the objects and the camera over time ("Edit the 3D
model" reopens the modeler).

## Color backgrounds and textures

Media list button key `AddColor`: a plain color, a texture of two colors, a texture of the library (wood, metal,
stone...) or an image, tiled, with tile size, offset and rotation.

## Size, framing, rotation and texture of a 3D model

Recipes: [Make a 3D object turn, change its size, bring it forward](recipes.md#make-a-3d-object-turn),
[Create a 3D object](recipes.md#create-a-3d-object); depth: [Stereoscopy](stereoscopy.md#how-each-kind).

In the montage, first the processor "3D objects" of its clip: `edit_3d_clip clip=<media> scale=0.95` (5 %
smaller than now; its panel: the tree, the Scale fields, in the keys). The model itself, for all its clips:
`edit_3d_model name=<media> width=0.75` (the
model takes 3/4 of the width of the image), `frame=true` (the whole model fitted in the image), `scale=0.5` (the
objects themselves at half size), `spin=72` (a full turn in 5 s: 360 / the duration). By hand: the pencil of the
media, then "Frame (F)", the wheel of the mouse in the view (nearer / farther), the Scale fields, "Auto rotation".
