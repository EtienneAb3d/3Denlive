# Processors (effects)

A processor is an effect applied to a clip. Each clip has an ordered list of processors, applied from top to
bottom. Every clip starts with a TimeController (the clip panel: start, duration, cut, delete...) and a
StereoAligner (alignment of the views).

## Add a processor

1. Select the clip (click in the time lines; action `select_clip`). Only one clip.
2. Double click the processor in the library tree (right column; action `add_processor` with its name below).

Image processors are refused on audio clips, sound processors need a clip with a sound. Only one depth processor,
one Speed and one TrackMixer per clip.

## Settings and key frames

- The title of a processor shows / hides its settings. The checkbox enables / disables it (`ProcActive`).
  Arrows move it (`ProcUp`, `ProcDown`), the trash removes it (`ProcDelete`).
- Sliders (letter + bar + - / default / + buttons); the assistant sets them with `set_value`.
- Key frames: each processor has a K row (its arrows `KeyPrev` / `KeyNext` go from key to key; the start, the end,
  the middle of the clip: [Move the time cursor](monitor-and-playback.md#move-the-time-cursor)). A change at the time cursor creates a key there (automatic mode); the
  values are interpolated between keys. "Select" selects the key at the cursor (then the changes go to the
  selected keys), "Unselect" goes back to the automatic mode. So an effect can change over time: set a value at
  one time, move the time cursor, set another value. The gestures: step 5 of
  [Working in the panel of a processor](processors.md#working-in-the-panel-of-a-processor); a change that comes and
  goes over a clip: [Bring a 3D object forward, then back](recipes.md#make-a-3d-object-turn) (keys at the start and
  the end first, the change in the middle).

## Working in the panel of a processor (common to every recipe)

1. `select_clip` with the clip, then `add_processor` with the name of the processor; or, when the processor is
   already on the clip, `select_clip` only. Look: the processors panel lists the processors of the clip.
2. The settings of a processor are shown only when it is open: when its sliders are not in the list of the
   controls, `click` its title (key `ProcTitle`), then look.
3. Sliders: the list of the controls gives each slider with its letter, its help, its `value`, `min` and `max`.
   `set_value` takes a value of the SLIDER, between its min and max (the recipes give the scale: "value x 100"
   means that 0.25 is the slider value 25). The `-` / default / `+` buttons next to a slider (keys `ScaleMinus`,
   `ScaleZero`, `ScalePlus`) nudge it or put it back to its default value.
4. Enable / disable a processor: `click` its checkbox (key `ProcActive`). Order: `click` `ProcUp` / `ProcDown`
   (the processors run from top to bottom). Remove it: `click` `ProcDelete` (ask the user first).
5. Animate a setting (key frames, K row of each processor): `go_to clip=<media> at=start`, set the value (a key is
   created at the time cursor), `go_to clip=<media> at=end`, set the other value (another key)
   ([Move the time cursor](monitor-and-playback.md#move-the-time-cursor): never a clock time computed for the
   start or the end): the values are
   interpolated between the keys. `KeyPrev` / `KeyNext` go to the previous / next key, `KeyAdd` adds a key at the
   time cursor, `KeyDelete` deletes the selected key, `KeySelect` / `KeyUnselect` select the keys that the next
   changes go to.
   (how the keys work: [Settings and key frames](processors.md#settings-and-key-frames); check the result at
   several times and undo a wrong one: [Check a change](assistant-actions.md#check-a-change)).
6. Without key frames to animate, set the values once: one key, at the time cursor, holds them for the whole clip.

The recipes of each processor, folder by folder:

- [Stereo processors](processors-stereo.md): align, adapt the colors of anaglyphs, 2D to 3D, depth, 3D scenes.
- [Colors and image processors](processors-colors-image.md): brightness, contrast, saturation, curves,
  temperature, balance, vibrance, HDR compression, lens, sharpen, smooth, vignette, grain, pixelize.
- [Composition, video and sound processors](processors-composition-sound.md): crop, place, transparency, chroma
  key, despill, frame, subtitles, speed, the clip panel, volume, track mixer, loudness, equalizer, de-esser,
  monitors, script.

## The processors (name for `add_processor`)

Stereo folder:

| Name | What it does |
| --- | --- |
| `StereoAligner` | Aligns the views: horizontal / vertical offset, rotation, zoom, depth of the image (parallax), keystone. Always present. |
| `ColorAdapter` | Adapts the reds and the cyans to reduce the ghosting of the anaglyphs. |
| `Depthmap` | 2D image + depth map → stereo (conversion of a 2D media to 3D; the depth map can be computed by AI). |
| `DepthmapStereo` | Stereo media + depth map per view: changes the depth of a stereo image. |
| `Scene3D` | 2D → 3D scene (AI 3D scene, the camera can move in it). |

Colors folder: `HueSaturation`, `BrightnessContrast`, `Curves` (presets + 3 points), `ColorTemperature`,
`ColorBalance`, `Vibrance`, `HdrCompression` (HDR to SDR tone mapping).

Image folder: `LensCorrection`, `Sharpen`, `Smoothing`, `Vignette`, `Grain`, `Pixelize`.

Composition folder: `Cropper`, `Placer` (position, size, rotation in the frame: picture in picture),
`Transparency` (opacity, fades, luma transitions, masks), `Chromakey` (green screen), `Despill`.

Video folder: `Framing` (frames over the image), `Subtitles` (subtitles from a .srt / .vtt), `Speed`.

Sound folder: `Volume`, `TrackMixer` (several audio tracks), `Speed`, `Loudness` (EBU R128 normalization),
`Equalizer`, `DeEsser`.

Monitor folder (analysis only, drawn in their panel): `Histogram`, `Waveform`, `Vectorscope`, `HdrCurve`,
`AudioMeter`, `Spectrum`.

Script folder: `Scripter` (BeanShell scripts).

## Fades of a clip

Transparency gives fade in / fade out and transitions between clips on different lines (luma masks of the
`lumas` folder).

## Typical requests on the processors

- "Make the clip brighter": select the clip, `add_processor` `BrightnessContrast`, then look at the panel and
  `set_value` its brightness slider.
- "Convert this 2D video to 3D": the clip of a 2D media, `add_processor` `Depthmap`; the application proposes to
  compute the depth map with AI (a window: look at it). See depth-and-3d-conversion.md.
- "Slow down the clip": `add_processor` `Speed`, then its slider.
