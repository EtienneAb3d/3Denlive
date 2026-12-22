# Recipes of the composition, video and sound processors, and the clip panel

- Common steps: [Working in the panel of a processor](processors.md#working-in-the-panel-of-a-processor).
- Animated settings: [key frames](processors.md#settings-and-key-frames).
- `select_clip`, `add_processor` NAME, look; title click if settings not listed; `set_value` = slider value.

## The clip panel (TimeController, first of every clip)

- On every clip: `select_clip`, then its controls.
- Time fields: hh:mm:ss:cc, `type` (Enter validates).
- Name fields by help key (`key=ClipDuration`): ids change after `select_clip`.

| Control | Key | Effect |
| --- | --- | --- |
| "Start" | `ClipStartTime` | start in the montage |
| "Shift" | `ClipShift` | start inside its media (trim beginning) |
| "Duration" | `ClipDuration` | duration |
| "End" | `ClipEndTime` | end in the montage |
| "Fade in" / "Fade out" | `ClipFadeIn`, `ClipFadeOut` | fades from / to transparent |
| "Cut at position" | `CutAtPos` | cut at the time cursor |
| Trash | `TrashClip` | delete (asked by the user: do it; `undo` brings it back) |
| Move up / down | `MoveClipUp`, `MoveClipDown` | line above / below |
| Duplicate | `DuplicateClipUp` | copy to the line above (no sound) |
| "Sound of the clip" | `ClipSoundOn` | checkbox: sound heard |
| "Put the clip into a new montage" | `ClipToNewMontage` | computed apart |
| HLG peak slider | `HlgPeak` | HLG videos in HDR only |

- Fade in 1 s: `type key=ClipFadeIn text=00:00:01:00`. Fade out: `key=ClipFadeOut`.
- Right after another clip: read its end in the state, `type key=ClipStartTime text=<that time>`.
- Duration 5 s: `type key=ClipDuration text=00:00:05:00`.
- Start at 10 s: `type key=ClipStartTime text=00:00:10:00`.
- Mute: uncheck "Sound of the clip".
- Times to compute (fades, joins, overlaps): [Video editing basics](editing-basics.md).

## Cropper — crop, rotate, shear

- Sliders 0..10000 = 0..100 % of the image:
  - `CropLeftL`, `CropLeftR`: left borders per view (0 = no crop)
  - `CropRightL`, `CropRightR`: right borders (10000 = no crop)
  - `CropTop` (10000 = no crop), `CropBottom` (0 = no crop)
- `CropRotation`: -90000..90000 (degrees x 1000).
- `CropShearL`, `CropShearR`: shear. `CropTransparency`: cropped areas. `ShowCutLines`.
- Crop 10 % each side: left L / R 1000, right L / R 9000.
- Default: crops nothing. "Crop the edges" (no amount said) = 5 % each edge of both views: left L / R 500, right L / R 9500,
  top 9500, bottom 500.
- Horizon tilted 2°: rotation 2000 or -2000.

## Placer — move and resize in the frame (picture in picture)

- `PlaceX`, `PlaceY`, `PlaceS` (size): -10000..10000; 0 = centered / unchanged.
- Photos and videos only. NOT a 3D model (use `edit_3d_clip`).
- Small picture top right (line above another clip): S ≈ -5000, X ≈ +5000, Y ≈ +5000; look, adjust.
- Slide in: X far out at start, 0 later ([key frames](processors.md#settings-and-key-frames)).

## Transparency — opacity, transitions, masks

| Control | Key | Effect |
| --- | --- | --- |
| O (0..10000) | `TransOpacity` | opacity (or progress of the luma transition) |
| Luma combo | `LumaChoice` | transition mask (wipes, circles...); "(luma below)" = none |
| Mask combo | `TransMask` | mask media (AI mask) instead of the luma |
| B | `TransBevel` | edge softness |
| X | `TransX` | mask depth |
| "Invert" | `Invert` | opposite direction |
| M (0..100) | `TransMaskMix` | mask shown in violet (check) |

- Half transparent: O 5000.
- Transition (second clip on the line above, overlapping): upper clip O 0 at overlap start, 10000 at its end
  ([key frames](processors.md#settings-and-key-frames)); luma for a wipe.
- Simple fades: prefer "Fade in" / "Fade out" of the clip panel.

## Chromakey — green screen

- `add_processor name=Chromakey` on the clip with the green / blue background, line above the new background.
- Color: "Pick the color" (`PickColor`, then click on the monitor: ask the user) or "Choose the color"
  (`ChooseColor`).
- `ChromaTolerance` 0..10000, `ChromaBevel` 0..10000.
- Remove green: pick, tolerance 2000..4000, bevel ≈ 500; then `add_processor name=Despill`.

## Despill — remove the green cast after Chromakey

- Background color: Green / Blue.
- Spill mix 0..100, expand 0..100, brightness compensation -100..100.

## Framing — decorative frame

- `FrameChoice` (combo), `FrameOpacity` 0..10000, `FrameX` (depth).

## Subtitles

- `add_processor name=Subtitles` → file chooser: `type` the .srt / .vtt path into "File name:".
- `SubtitlesAdd`: another file.
- Style in its panel; text moved / resized on the monitor.

## Speed

- `add_processor name=Speed`.
- `SpeedPercent`: field 10..800 (`type`, Enter). S slider: logarithmic, center = 100 %.
- `SpeedKeepPitch`: keep the pitch. `SpeedFitToMedia`: end of clip = end of media.
- Half speed: `50` (+ keep pitch if voice). Twice as fast: `200`.
- Gradual slow down: 100 % at one time, 25 % later ([key frames](processors.md#settings-and-key-frames)).

## Volume

- `Gain` (V): 0..40000; 10000 = 100 % unchanged; 40000 = 400 %.
- `Pan` (B): -10000 left .. 10000 right.
- Halve: V 5000. Mute: V 0 (or uncheck "Sound of the clip").
- Fade the sound out: V 10000 then 0 at the end ([key frames](processors.md#settings-and-key-frames)).

## TrackMixer — several audio tracks (multi-track files, remixes)

- One slider per track (its name): 0..400 %, 100 = unchanged, 0 = muted.
- Only the voice of a remix: Vocals 100, others 0.

## Loudness — normalize the loudness

- `Loudness_target`: -30..-6 LUFS (-14 web, -16 podcast, -23 TV). Limit peaks Yes / No.
- Measured once (violet status).
- Same loudness everywhere: `Loudness` on each clip, same target.

## Equalizer

- 5 bands: 80 Hz, 300 Hz, 1 kHz, 3 kHz, 10 kHz (-150..150 = ±15 dB).
- High pass: Off, 40, 80, 120, 200 Hz (rumble, wind). Low pass: Off, 16, 12, 8, 4 kHz (hiss).
- Wind: high pass 80..120. Clearer voice: 3 kHz +30..+60, 300 Hz -20. Less hiss: low pass 12 kHz.

## DeEsser — soften the "s" of the voices

- Frequency 3000..10000 Hz (6000), threshold -60..0 dB, reduction 0..24 dB, listen Normal / Sibilants.

## Monitors (analysis only, nothing changed)

- Image: `Histogram`, `Waveform`, `Vectorscope`, `HdrCurve`. Sound: `AudioMeter`, `Spectrum`.
- `add_processor`, graph in its panel.
- After another processor (`ProcDown`): shows the clip at that step.

## Scripter

- BeanShell script (.bsh) on the images.
- `ChooseScript` → file chooser: type the script path.
