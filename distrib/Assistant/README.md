# 3Denlive AI Assistant — Documentation

- Knowledge of the AI assistant of 3Denlive. Plain Markdown: readable, improvable.
- Each request: the assistant reads this index, picks sections, then answers or acts on the interface.
- Runs on the computer only (Qwen3-VL): nothing sent to the Internet.

## How this documentation is organized

- Files cut into sections (`## ` headings); the assistant reads the index, then chooses sections (short turns).
- `tool-cards.md` (not listed in the table of contents below): the cards of the tools of the executor, one line each,
  read by the application ([the tool cards](assistant-actions.md#the-tool-cards-of-the-executor)).
- `glossary-en.md`, `glossary-fr.md`, `glossary-de.md`, `glossary-es.md`, `glossary-it.md`, `glossary-pt.md` (not
  listed below): one glossary per language of the words of video editing a user may write, each meaning with the thing
  of the application it is and its definition; read by the knowledge graph
  ([word meanings](chat-assistant.md#word-meanings-the-glossaries-and-the-choice-of-a-meaning)).
- `api.py` (not listed below): the application as a Python API, for the coder mode of the assistant
  ([coder mode](chat-assistant.md#coder-mode-the-request-written-as-code)): parts of the window (`# ==== part: title ====`),
  functions, objects and their methods, each parameter explained in its docstring, `Name = Literal[...]` = the values a
  parameter takes (`# ordered` = from the lowest to the highest).
- Rules for writers:
  - one subject per section, self-contained (gestures, help keys, typical values in it)
  - heading = exactly what it holds ("Make a 3D object turn...", never "Rules", "Other")
  - telegraphic style, bullet lists, tables
  - recipes in `recipes.md` and the processor recipes; action reference in `assistant-actions.md`; principles
    (stereoscopy, user words) in their own sections

## Topics

- Topic = every section about one kind of task, from all the files; read whole (`READ T1`).
- Format: name in bold, then links of its sections (link to a file without `#` = all its sections).

- **First steps (Quick Start): what 3Denlive makes, the main window and its panels, import, the first clip, layers, first alignment, effects, key frames, saving**:
  [quick start](quick-start.md), [map of the window](interface-overview.md#map-of-the-main-window),
  [where things are](editing-basics.md#where-things-are)
- **3D objects (3D models, 3D texts, logos, an object made from a photo): the modeler, textures, size on the screen, filling the screen, rotation, coming forward / out of the screen, animation with key frames**:
  [3D models](3d-models-and-shapes.md#3d-modeler), [size and texture](3d-models-and-shapes.md#size-framing),
  [create](recipes.md#create-a-3d-object), [from a photo](ai-tools.md#3d-object-from-a-photo-flito), [turn, size, forward](recipes.md#make-a-3d-object-turn),
  [depth](stereoscopy.md#how-each-kind), [depth rules](stereoscopy.md#rules-for-changing-the-depth),
  [order of the ways](recipes.md#order-of-the-ways), [key frames](processors.md#settings-and-key-frames),
  [move the time cursor](monitor-and-playback.md#move-the-time-cursor), [check and undo](assistant-actions.md#check-a-change)
- **Colors and image of a clip: brightness, contrast, saturation, curves, temperature, sharpness, vignette, grain, blur**:
  [colors and image processors](processors-colors-image.md), [brighter / darker](recipes.md#make-a-clip-brighter),
  [working in a processor](processors.md#working-in-the-panel-of-a-processor),
  [key frames](processors.md#settings-and-key-frames)
- **Depth of photos and videos (not 3D objects): 2D to 3D conversion, depth maps, relief, alignment of the left and right views, time shift between the views (out of sync)**:
  [stereoscopy](stereoscopy.md), [stereo processors](processors-stereo.md),
  [2D to 3D](depth-and-3d-conversion.md), [convert](recipes.md#convert-a-2d-photo), [flows of the effects](operation-flows.md#flows-of-the-effects),
  [working in a processor](processors.md#working-in-the-panel-of-a-processor),
  [key frames](processors.md#settings-and-key-frames)
- **Clips and time lines (video editing): start, end, duration, fades (the start of a fade out), joins, overlaps, cross-fades, move, cut, delete, lines, speed**:
  [where things are: library, time lines, clips, lines](editing-basics.md#where-things-are), [editing basics](editing-basics.md), [time lines](timelines.md), [move the time cursor](monitor-and-playback.md#move-the-time-cursor), [keyboard shortcuts](timelines.md#keyboard-shortcuts), [clip panel](processors-composition-sound.md#the-clip-panel),
  [put on a line](recipes.md#put-a-media-on-a-given-line), [put a media on a NEW line](recipes.md#put-a-media-on-a-new-line), [add a line](recipes.md#add-a-line),
  [cut](recipes.md#cut-a-clip), [delete](recipes.md#delete-a-clip), [shorten](recipes.md#shorten-a-clip), [speed](recipes.md#slow-down),
  [fades](recipes.md#fade-in)
- **Composition of photos and videos: place, resize, crop, transparency, transitions, green screen, frames, subtitles**:
  [Cropper](processors-composition-sound.md#cropper), [Placer](processors-composition-sound.md#placer),
  [Transparency](processors-composition-sound.md#transparency), [Chromakey](processors-composition-sound.md#chromakey),
  [Despill](processors-composition-sound.md#despill), [Framing](processors-composition-sound.md#framing),
  [Subtitles](processors-composition-sound.md#subtitles), [shapes and texts](3d-models-and-shapes.md#shapes-clips), [create 2D shapes](3d-models-and-shapes.md#create-2d-shapes), [animate 2D shapes](3d-models-and-shapes.md#animate-2d-shapes),
  [check and undo](assistant-actions.md#check-a-change),
  [working in a processor](processors.md#working-in-the-panel-of-a-processor),
  [key frames](processors.md#settings-and-key-frames)
- **Sound: volume, speed, tracks, loudness, equalizer, voices**:
  [Speed](processors-composition-sound.md#speed), [Volume](processors-composition-sound.md#volume),
  [TrackMixer](processors-composition-sound.md#trackmixer), [Loudness](processors-composition-sound.md#loudness),
  [Equalizer](processors-composition-sound.md#equalizer), [DeEsser](processors-composition-sound.md#deesser),
  [key frames](processors.md#settings-and-key-frames)
- **Medias and backgrounds: add files, color or texture backgrounds, the media list**:
  [media list](medias.md), [import a file: copied into the project by default](medias.md#import-a-file-copied), [where things are: library, time lines, clips, lines](editing-basics.md#where-things-are), [add a file](recipes.md#add-a-media-file), [import from another project](recipes.md#import-a-video), [choose a file by what it shows](recipes.md#choose-a-file), [black background](recipes.md#add-a-black-background),
  [other background](recipes.md#add-a-background-of-another), [create, not a file](recipes.md#create-do-not-look),
  [color backgrounds](3d-models-and-shapes.md#color-backgrounds),
  [flows of the medias](operation-flows.md#flows-of-the-medias)
- **Projects: open, save, new project, folders, demos, undo**:
  [projects](projects.md), [open](recipes.md#open-a-project), [create](recipes.md#create-a-project-named), [import from another project](recipes.md#import-a-video),
  [flows of a project](operation-flows.md#flows-of-a-project)
- **Monitor and rendering: view modes, play, montages, render to a video**:
  [monitor](monitor-and-playback.md), [view mode](recipes.md#change-the-stereo-view), [play](recipes.md#play-the-montage),
  [render](recipes.md#render-the-montage), [rendering](rendering.md), [montages](montages.md),
  [flows of renderings, AI and the modeler](operation-flows.md#flows-of-renderings)
- **AI generators: video, music, sound effects, colorization, masks, eraser, 3D scene, 3D object from a photo, remix, subtitles, dubbing**:
  [AI tools](ai-tools.md), [flows of the AI generators](operation-flows.md#flows-of-renderings)
- **Settings, HDR, the machine**: [settings](settings-and-hdr.md),
  [map of the window](interface-overview.md#map-of-the-main-window)
- **The AI assistant itself: how to use it, its model, how it understands the words, act alone, do only the task**:
  [the assistant](chat-assistant.md),
  [act alone: decide by default, ask only without default](assistant-actions.md#act-alone),
  [do only the task: nothing saved, opened, undone or deleted unasked](assistant-actions.md#do-only-the-task)

## Table of contents

Always read by the assistant:

- [Actions of the assistant](assistant-actions.md): answer format, every action on the interface (click, type,
  select, add media, select clip, add processor...).
- [Recipes](recipes.md): typical tasks (black background, media on a line, brighter, 3D conversion, cut,
  render...), their meaning, their gestures.
- [Interface overview](interface-overview.md): map of the main window (9 parts, help keys), link per part.
- [Operation flows](operation-flows.md): what each operation opens, asks and leaves open (windows, questions and their
  default answers, messages, END state): save, open, import, color clip, effects, depth maps, render, AI, modeler.

Functions of the application:

- [Quick Start](quick-start.md): the basic concepts and actions to begin: the five panels, import a photo or a
  video, the first clip, lines and layers, first alignment, effects, key frames, save the image / video / project.
- [Stereoscopy](stereoscopy.md): left / right views, parallax, screen plane, in front of / behind the screen,
  depth of each element.
- [Projects](projects.md): open, save, save as, pack, demos, project folder, undo / redo.
- [Media list](medias.md): add photos, videos, sounds (layouts), backgrounds, shapes, rename, delete, media panel.
- [Video editing basics](editing-basics.md): clip times, fades, layers, joins, overlaps, cross-fades, cut, trim.
- [Time lines and clips](timelines.md): lines, add / select / move / cut / delete clips, time ranges, shortcuts.
- [Monitor and playback](monitor-and-playback.md): view modes, play, time cursor, zoom, full screen, snapshots.
- [Processors (effects)](processors.md): library, add a processor, its panel (sliders, key frames), the list.
- [Recipes of the stereo processors](processors-stereo.md): StereoAligner, ViewTimeShift (time
  shift left / right), ColorAdapter, Depthmap, DepthmapStereo, Scene3D.
- [Recipes of the colors and image processors](processors-colors-image.md): BrightnessContrast, HueSaturation,
  Curves, ColorTemperature, ColorBalance, Vibrance, HdrCompression, LensCorrection, Sharpen, Smoothing, Vignette,
  Grain, Pixelize.
- [Recipes of the composition, video and sound processors](processors-composition-sound.md): clip panel, Cropper,
  Placer, Transparency, Chromakey, Despill, Framing, Subtitles, Speed, Volume, TrackMixer, Loudness, Equalizer,
  DeEsser, monitors, Scripter.
- [Depth maps and 2D to 3D conversion](depth-and-3d-conversion.md): AI depth maps, 2D → 3D, hole filling, 3D
  scenes, alignment.
- [Montages](montages.md): several montages, inclusion, renderings.
- [Rendering](rendering.md): render to video / images, formats, HDR, viewer pages.
- [AI generators](ai-tools.md): video, music, sound effects, colorization, masks, eraser, 3D scene, remix,
  subtitles, dubbing.
- [3D models, shapes and texts](3d-models-and-shapes.md): 3D modeler, objects library, shapes clips, texts.
- [Settings, HDR and machine](settings-and-hdr.md): settings, language, resolutions, HDR, machine evaluation.
- [The chat assistant itself](chat-assistant.md): how the chat works, model, Stop, limits.
- [Vocabulary of the user](vocabulary.md): everyday words in the 6 languages for the kinds of medias, amounts,
  numbers, turns and speeds, changes of a clip, settings, motions of a 3D object (read by the knowledge graph).
