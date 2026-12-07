# 3D models, shapes and texts

## Shapes clips

- Media list button, key `AddShapes` → popup.
- Shapes: rectangles, ellipses, arrows, lines, texts; each with a depth (front / behind the screen).
- Clips get the Shapes processor: edit on the monitor, key frames (moving shapes).
- Pencil of the media: edit again.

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
