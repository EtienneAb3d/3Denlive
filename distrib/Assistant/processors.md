# Processors (effects)

- Processor = effect on a clip.
- Each clip: ordered list, applied top to bottom.
- Every clip starts with TimeController (clip panel: start, duration, cut, delete...) and StereoAligner.

## Add a processor

1. Select one clip (`select_clip`).
2. "+" above its processors (`ProcAdd`, head "Processors of the clip") → the library of the processors over the stack
   ([its panel](interface-overview.md#8-processor-library)).
3. One click on the processor in its tree → added to the clip, panel closed.
- Assistant: `add_processor name=<name> clip=<media>` = steps 1 to 3 in one step.
- Image processors refused on audio clips; sound processors need a clip with sound.
- Max one per clip: depth processor, Speed, TrackMixer, ViewTimeShift.
- Effect already on the clip, added by this request: change it, never a second one.
  - `select_clip`, then `set_value key=<slider> value=N processor=<name>` (its panel opened by its title when closed).
  - Same setting, same way twice ("colder, bluer"): one change, done once.

## Settings and key frames

- Title: show / hide its settings (`ProcTitle`).
- Checkbox: enable / disable (`ProcActive`).
- Arrows: move (`ProcUp`, `ProcDown`). Trash: remove (`ProcDelete`).
- Sliders: letter + bar + `-` / default / `+`; set with `set_value`.
- Key frames (K row of each processor):
  - change at the time cursor → key created there (automatic mode)
  - values interpolated between keys
  - `KeyPrev` / `KeyNext`: key to key
  - "Select": key at the cursor; then changes go to the selected keys. "Unselect": back to automatic.
  - start / end / middle of a clip: [Move the time cursor](monitor-and-playback.md#move-the-time-cursor)
- Effect changing over time: value at one time, move the cursor, other value.
- Gestures: step 5 of [Working in the panel of a processor](processors.md#working-in-the-panel-of-a-processor).
- Change that comes and goes: [Bring a 3D object forward, then back](recipes.md#make-a-3d-object-turn) (keys at
  start and end first, change in the middle).

## Working in the panel of a processor (common to every recipe)

1. `select_clip`, then `add_processor name=<name>`; already on the clip: `select_clip` only. Look.
2. Sliders not listed → `click` its title (key `ProcTitle`), look.
3. Sliders: the controls list gives letter, help, `value`, `min`, `max`.
   - `set_value` = SLIDER value, between min and max ("value x 100": 0.25 → 25).
   - `ScaleMinus`, `ScaleZero`, `ScalePlus`: nudge / back to default.
4. Enable / disable: `click` `ProcActive`. Order: `ProcUp` / `ProcDown`. Remove: `ProcDelete` (asked by the user: no confirmation; `undo` brings it back).
5. Animate (key frames):
   - `go_to clip=<media> at=start`, set the value (key created)
   - `go_to clip=<media> at=end`, set the other value
   - never a computed clock time for start / end
   - `KeyPrev` / `KeyNext`, `KeyAdd` (key at cursor), `KeyDelete`, `KeySelect` / `KeyUnselect`
   - [Settings and key frames](processors.md#settings-and-key-frames); check:
     [Check a change](assistant-actions.md#check-a-change)
6. Not animated: set once (one key holds for the whole clip).

- Recipes per folder:
  - [Stereo](processors-stereo.md): align, anaglyph colors, 2D to 3D, depth, 3D scenes
  - [Colors and image](processors-colors-image.md): brightness, contrast, saturation, curves, temperature,
    balance, vibrance, HDR, lens, sharpen, smooth, vignette, grain, pixelize
  - [Composition, video, sound](processors-composition-sound.md): crop, place, transparency, chroma key,
    despill, frame, subtitles, speed, clip panel, volume, track mixer, loudness, equalizer, de-esser, monitors,
    script

## The processors (name for `add_processor`)

Stereo folder:

| Name | Does |
| --- | --- |
| `StereoAligner` | aligns the views: offsets, rotation, zoom, depth (parallax), keystone; always present |
| `ViewTimeShift` | left / right time shift: one view later than the other (1 frame to 1 s): cameras out of sync, Pulfrich relief |
| `ColorAdapter` | reds / cyans adapted: less anaglyph ghosting |
| `Depthmap` | 2D + depth map → stereo (2D to 3D; map by AI) |
| `DepthmapStereo` | stereo + depth map per view: changes the depth |
| `Scene3D` | 2D → 3D scene (AI), moving camera |

- Colors: `HueSaturation`, `BrightnessContrast`, `Curves`, `ColorTemperature`, `ColorBalance`, `Vibrance`,
  `HdrCompression` (HDR → SDR).
- Image: `LensCorrection`, `Sharpen`, `Smoothing`, `Vignette`, `Grain`, `Pixelize`.
- Composition: `Cropper`, `Placer` (position, size, rotation: picture in picture), `Transparency` (opacity, fades,
  transitions, masks), `Chromakey` (green screen), `Despill`.
- Video: `Framing` (frames), `Subtitles` (.srt / .vtt), `Speed`.
- Sound: `Volume`, `TrackMixer` (several tracks), `Speed`, `Loudness` (EBU R128), `Equalizer`, `DeEsser`.
- Monitor (analysis only): `Histogram`, `Waveform`, `Vectorscope`, `HdrCurve`, `AudioMeter`, `Spectrum`.
- Script: `Scripter` (BeanShell).

## Fades of a clip

- Fades: fields of the clip panel ([fades](editing-basics.md#fades)).
- Transparency: fades and transitions between clips on different lines (luma masks, `lumas` folder).

## Typical requests on the processors

- "Brighter": `select_clip`, `add_processor name=BrightnessContrast`, look, `set_value` B.
- "Convert this 2D video to 3D": clip of a 2D media, `add_processor name=Depthmap`; AI depth map proposed (window:
  look). [2D to 3D](depth-and-3d-conversion.md).
- "Slow down": `add_processor name=Speed`, its slider.
