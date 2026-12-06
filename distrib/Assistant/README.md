# 3Denlive AI Assistant — Documentation

This folder is the knowledge of the AI assistant of 3Denlive. It is plain Markdown: you can read it, and you can
improve it. At each request, the assistant reads this table of contents, picks the files that help, reads them,
then answers or acts on the interface.

The assistant runs on your computer only (a Qwen3-VL model chosen for your graphics card): nothing is sent to
the Internet.

## How this documentation is organized

Each file covers one part of the application and is cut into sections (`## ` headings). The assistant does not
read everything: it first reads the **index of the sections** (the title of each file, then the heading of each
section) and chooses the sections it needs, in several short turns, until it has what the request needs. So:

- one subject per section, self-contained (the gestures, help keys and typical values it needs are in it);
- a heading that says exactly what the section holds (the task, the window, the processor), in the words of the
  index: "Make a 3D object turn...", not "Rules" or "Other";
- the recipes (how to do a task) in `recipes.md` and the recipes of the processors; the reference of the
  actions in `assistant-actions.md`; the principles (stereoscopy, the words of the user) in their own sections.

## Topics

A topic gathers every section about one kind of task, from all the files: the assistant reads a whole topic at
once (`READ T1`), and nothing of the others. One line per topic: its name in bold, then the links of its sections
(a link to a file without `#` = all its sections).

- **3D objects (3D models, 3D texts, logos): the modeler, textures, size on the screen, filling the screen, rotation, coming forward / out of the screen, animation with key frames**:
  [3D models](3d-models-and-shapes.md#3d-modeler), [size and texture](3d-models-and-shapes.md#size-framing),
  [create](recipes.md#create-a-3d-object), [turn, size, forward](recipes.md#make-a-3d-object-turn),
  [depth](stereoscopy.md#how-each-kind), [depth rules](stereoscopy.md#rules-for-changing-the-depth),
  [order of the ways](recipes.md#order-of-the-ways), [key frames](processors.md#settings-and-key-frames),
  [move the time cursor](monitor-and-playback.md#move-the-time-cursor), [check and undo](assistant-actions.md#check-a-change)
- **Colors and image of a clip: brightness, contrast, saturation, curves, temperature, sharpness, vignette, grain, blur**:
  [colors and image processors](processors-colors-image.md), [brighter / darker](recipes.md#make-a-clip-brighter),
  [working in a processor](processors.md#working-in-the-panel-of-a-processor),
  [key frames](processors.md#settings-and-key-frames)
- **Depth of photos and videos (not 3D objects): 2D to 3D conversion, depth maps, relief, alignment of the left and right views**:
  [stereoscopy](stereoscopy.md), [stereo processors](processors-stereo.md),
  [2D to 3D](depth-and-3d-conversion.md), [convert](recipes.md#convert-a-2d-photo),
  [working in a processor](processors.md#working-in-the-panel-of-a-processor),
  [key frames](processors.md#settings-and-key-frames)
- **Clips and time lines (video editing): start, end, duration, fades (the start of a fade out), joins, overlaps, cross-fades, move, cut, delete, lines, speed**:
  [editing basics](editing-basics.md), [time lines](timelines.md), [move the time cursor](monitor-and-playback.md#move-the-time-cursor), [keyboard shortcuts](timelines.md#keyboard-shortcuts), [clip panel](processors-composition-sound.md#the-clip-panel),
  [put on a line](recipes.md#put-a-media-on-a-given-line), [add a line](recipes.md#add-a-line),
  [cut](recipes.md#cut-a-clip), [delete](recipes.md#delete-a-clip), [speed](recipes.md#slow-down),
  [fades](recipes.md#fade-in)
- **Composition of photos and videos: place, resize, crop, transparency, transitions, green screen, frames, subtitles**:
  [Cropper](processors-composition-sound.md#cropper), [Placer](processors-composition-sound.md#placer),
  [Transparency](processors-composition-sound.md#transparency), [Chromakey](processors-composition-sound.md#chromakey),
  [Despill](processors-composition-sound.md#despill), [Framing](processors-composition-sound.md#framing),
  [Subtitles](processors-composition-sound.md#subtitles), [shapes and texts](3d-models-and-shapes.md#shapes-clips),
  [check and undo](assistant-actions.md#check-a-change),
  [working in a processor](processors.md#working-in-the-panel-of-a-processor),
  [key frames](processors.md#settings-and-key-frames)
- **Sound: volume, speed, tracks, loudness, equalizer, voices**:
  [Speed](processors-composition-sound.md#speed), [Volume](processors-composition-sound.md#volume),
  [TrackMixer](processors-composition-sound.md#trackmixer), [Loudness](processors-composition-sound.md#loudness),
  [Equalizer](processors-composition-sound.md#equalizer), [DeEsser](processors-composition-sound.md#deesser),
  [key frames](processors.md#settings-and-key-frames)
- **Medias and backgrounds: add files, color or texture backgrounds, the media list**:
  [media list](medias.md), [add a file](recipes.md#add-a-media-file), [import from another project](recipes.md#import-a-video), [choose a file by what it shows](recipes.md#choose-a-file), [black background](recipes.md#add-a-black-background),
  [other background](recipes.md#add-a-background-of-another), [create, not a file](recipes.md#create-do-not-look),
  [color backgrounds](3d-models-and-shapes.md#color-backgrounds)
- **Projects: open, save, new project, folders, demos, undo**:
  [projects](projects.md), [open](recipes.md#open-a-project), [create](recipes.md#create-a-project-named), [import from another project](recipes.md#import-a-video)
- **Monitor and rendering: view modes, play, montages, render to a video**:
  [monitor](monitor-and-playback.md), [view mode](recipes.md#change-the-stereo-view), [play](recipes.md#play-the-montage),
  [render](recipes.md#render-the-montage), [rendering](rendering.md), [montages](montages.md)
- **AI generators: video, music, sound effects, colorization, masks, eraser, 3D scene, remix, subtitles, dubbing**:
  [AI tools](ai-tools.md)
- **Settings, HDR, the machine, the assistant itself**: [settings](settings-and-hdr.md), [the assistant](chat-assistant.md),
  [interface](interface-overview.md)

## Table of contents

Always read by the assistant:

- [Actions of the assistant](assistant-actions.md): the JSON answers and every action the assistant can carry
  out on the interface (click, type, select, add a media, select a clip, add a processor...).
- [Recipes](recipes.md): typical tasks (add a black background, put a media on a line, make a clip brighter,
  convert to 3D, cut, render...), what they mean when the user says nothing more, and the gestures to do them.
- [Interface overview](interface-overview.md): the map of the main window (its 9 parts, where they are, what
  they hold, the help key of every main control) with a link to the page explaining each part.

Functions of the application:

- [Stereoscopy](stereoscopy.md): the principles of 3D editing: left / right views, parallax, screen plane, in front
  of / behind the screen ("come forward", "out of the screen"), how each element gets its depth.
- [Projects](projects.md): open, save, save as, pack, demos, the project folder, undo / redo.
- [Media list](medias.md): add photos, videos, sounds (2D, parallel, crossed, left + right, anaglyph), color
  backgrounds, shapes, rename, delete, the media panel.
- [Video editing basics](editing-basics.md): clip times (start, end, duration, shift), fades (where a fade out
  starts), layers of the lines, joins, overlaps and cross-fades, cut and trim, with the times to compute.
- [Time lines and clips](timelines.md): video and audio lines, add a media to the time lines, select, move, cut,
  delete clips, time ranges, line titles, sound sources.
- [Monitor and playback](monitor-and-playback.md): the monitor, the stereo view modes (anaglyph, side by side...),
  play / pause / stop, time cursor, zoom, full screen, snapshots, range clips, copy of illustrations.
- [Processors (effects)](processors.md): the processor library, adding a processor to a clip, working in its
  panel (sliders, key frames, enable / disable, order), the list of the processors.
- [Recipes of the stereo processors](processors-stereo.md): StereoAligner (align the views, depth of the image,
  automatic alignment, secure crop), ColorAdapter (anaglyph ghosting), Depthmap (2D to 3D, relief, holes),
  DepthmapStereo (depth of a stereo pair, recolorize an anaglyph), Scene3D (3D scenes, cameras, smart filling).
- [Recipes of the colors and image processors](processors-colors-image.md): BrightnessContrast, HueSaturation (black
  and white, saturation), Curves (presets, vintage), ColorTemperature (warmer / cooler), ColorBalance, Vibrance,
  HdrCompression, LensCorrection, Sharpen, Smoothing (skin), Vignette, Grain, Pixelize (hide a face).
- [Recipes of the composition, video and sound processors](processors-composition-sound.md): the clip panel (start,
  duration, fades, cut, delete, mute), Cropper, Placer (picture in picture), Transparency (opacity, transitions),
  Chromakey (green screen), Despill, Framing, Subtitles, Speed (slow motion), Volume, TrackMixer, Loudness,
  Equalizer (wind, voice), DeEsser, monitors, Scripter.
- [Depth maps and 2D to 3D conversion](depth-and-3d-conversion.md): depth maps computed by AI, conversion of a 2D
  photo / video to 3D, hole filling, 2D->3D scenes, stereo alignment.
- [Montages](montages.md): several montages in a project, including a montage in another, their renderings.
- [Rendering](rendering.md): render the montage to a video or images, formats (parallel, crossed, anaglyph...),
  HDR output, the viewer pages.
- [AI generators](ai-tools.md): the AI window: video, music, sound effects, colorization, masks, eraser, 3D scene,
  remix (separation of the tracks), subtitles, dubbing.
- [3D models, shapes and texts](3d-models-and-shapes.md): the 3D modeler, the library of 3D objects, the shapes
  clips, subtitles and texts.
- [Settings, HDR and machine](settings-and-hdr.md): settings window, language, resolutions, HDR processing and
  display, evaluation of the machine.
- [The chat assistant itself](chat-assistant.md): how the chat works, the model, the Stop button, limits.
