# Recipes of the composition, video and sound processors, and the clip panel

Common steps ([Working in the panel of a processor](processors.md#working-in-the-panel-of-a-processor); animated settings: [key frames](processors.md#settings-and-key-frames)): `select_clip`, `add_processor` NAME, look;
open the processor by its title when its settings are not listed; `set_value` takes the value of the slider.

## The clip panel (TimeController, first of every clip)

Present on every clip: `select_clip`, then its controls. The time fields are clocks hh:mm:ss:cc, typed with
`type` (Enter validates).

| Control | Help key | Effect |
| --- | --- | --- |
| "Start" field | `ClipStartTime` | Start of the clip in the montage. |
| "Shift" field | `ClipShift` | Where the clip starts in its media (trim its beginning). |
| "Duration" field | `ClipDuration` | Duration of the clip in the montage. |
| "End" field | `ClipEndTime` | End of the clip in the montage. |
| "Fade in" / "Fade out" fields | `ClipFadeIn`, `ClipFadeOut` | Fade from / to transparent at the start / end of the clip. |
| "Cut at position" | `CutAtPos` | Cuts the clip at the time cursor. |
| Trash | `TrashClip` | Deletes the clip (ask first). |
| Move up / down | `MoveClipUp`, `MoveClipDown` | Moves the clip to the line above / below. |
| Duplicate | `DuplicateClipUp` | Copies the clip to the line above (without sound). |
| "Sound of the clip" | `ClipSoundOn` | Checkbox: hear the sound of this clip. |
| "Put the clip into a new montage" | `ClipToNewMontage` | The clip computed apart in a montage. |
| Peak of the HLG display (slider) | `HlgPeak` | Only for HLG videos in HDR. |

- **Fade in of 1 second**: `type key=ClipFadeIn text=00:00:01:00`. **Fade out**: `type key=ClipFadeOut text=00:00:01:00`.
- **Put a clip right after the end of another** (its start = the end of the other): read the end of the other
  in the state of the project, then `type key=ClipStartTime text=<that time>` on the clip moved.
- The meaning of start, end, fade out, joins and overlaps, with the times to compute:
  [Video editing basics](editing-basics.md).
- The fields are named by their help key (`key=ClipDuration`): their ids change each time the panel is made
  again (after `select_clip`).
- **Clip of 5 seconds**: `type` `00:00:05:00` into "Duration".
- **Start the clip at 10 s in the montage**: `type` `00:00:10:00` into "Start".
- **Mute a clip**: uncheck "Sound of the clip".

## Cropper — crop, rotate, shear

Sliders (0..10000 = 0..100 % of the image): left borders L / R (`CropLeftL`, `CropLeftR`, per view), right borders
L / R (`CropRightL`, `CropRightR`, 10000 = no crop), top T (`CropTop`, 10000 = no crop) and bottom B (`CropBottom`,
0 = no crop), rotation R (`CropRotation`, -90000..90000 = degrees x 1000), shear per view (`CropShearL`,
`CropShearR`), transparency of the cropped areas (`CropTransparency`); "Show cut lines" (`ShowCutLines`).

- **Crop 10 % on each side**: left L and R at 1000, right L and R at 9000.
- **Straighten a horizon tilted by 2 degrees**: rotation 2000 or -2000.

## Placer — move and resize in the frame (picture in picture)

Sliders X (`PlaceX`), Y (`PlaceY`), S size (`PlaceS`), -10000..10000, 0 = centered / unchanged size.

For photos and videos. NOT for a 3D model: its processor "3D objects" sets its size (`edit_3d_clip`).

- **Small picture in the top right corner** (on a line above another clip): S about -5000, X about +5000, Y
  about +5000 (look and adjust). **Slide in**: X far out at the start, 0 later ([key frames](processors.md#settings-and-key-frames)).

## Transparency — opacity, transitions, masks

| Control | Help key | Effect |
| --- | --- | --- |
| O slider (0..10000) | `TransOpacity` | Opacity of the clip (or progress of the luma transition). |
| Luma combo | `LumaChoice` | Mask of the transition (wipes, circles...); "(luma below)" none. |
| Mask combo | `TransMask` | A mask of the media list (an AI mask) instead of the luma. |
| B slider | `TransBevel` | Softness of the edge. |
| X slider | `TransX` | Depth of the mask. |
| "Invert" | `Invert` | Opposite direction. |
| M slider (0..100) | `TransMaskMix` | Shows the mask in violet, to check it. |

- **Half transparent clip**: O at 5000.
- **Transition between two clips** (the second on the line above, overlapping): on the upper clip, O at 0 at the
  start of the overlap and 10000 at its end ([key frames](processors.md#settings-and-key-frames)), with a luma for a wipe.
- **Simple fades**: prefer "Fade in" / "Fade out" of the clip panel.

## Chromakey — green screen

`add_processor` `Chromakey` on the clip filmed on the green (or blue) background, on a line above the new
background. Color: "Pick the color" (key `PickColor`: then click the background on the monitor: ask the user) or
"Choose the color" (key `ChooseColor`); T tolerance (`ChromaTolerance`, 0..10000), B bevel (`ChromaBevel`,
0..10000).

- **Remove a green background**: pick the color, tolerance about 2000..4000, bevel about 500; then
  `add_processor` `Despill`.

## Despill — remove the green cast after Chromakey

Background color (Green / Blue), spill mix (0..100), expand (0..100), brightness compensation (-100..100).

## Framing — decorative frame

Frame combo (`FrameChoice`), O opacity (`FrameOpacity`, 0..10000), X depth (`FrameX`).

## Subtitles

`add_processor` `Subtitles`: the file chooser of the application opens: `type` the path of the .srt / .vtt
into "File name:". "Add a
subtitle" (`SubtitlesAdd`) chooses another file. The style of the text is set in its panel; the text is moved
and resized on the monitor.

## Speed

`add_processor` `Speed`. Field in % (key `SpeedPercent`, 10..800: `type` the value, Enter), S slider
(logarithmic, center = 100 %), "Keep the pitch of the sound" (`SpeedKeepPitch`), "Fit the end of the clip to the
end of the media" (`SpeedFitToMedia`).

- **Slow motion at half speed**: `type` `50` into the % field, check "Keep the pitch of the sound" when the voice
  matters. **Twice as fast**: `200`.
- **Gradual slow down**: 100 % at one time, 25 % later ([key frames](processors.md#settings-and-key-frames)).

## Volume

V volume (`Gain`, 0..40000, 10000 = 100 % unchanged, 40000 = 400 %), B balance (`Pan`, -10000 left .. 10000
right).

- **Halve the volume**: V at 5000. **Mute**: V at 0 (or uncheck "Sound of the clip"). **Fade the sound out**:
  V 10000 then 0 at the end ([key frames](processors.md#settings-and-key-frames)).

## TrackMixer — several audio tracks (multi-track files, remixes)

One slider per audio track, labeled with its name (0..400 %, 100 = unchanged, 0 = muted).

- **Keep only the voice of a remix**: the Vocals track at 100, the others at 0.

## Loudness — normalize the loudness

Target (`Loudness_target`, -30..-6 LUFS: -14 web, -16 podcast, -23 TV), limit the peaks Yes / No. The sound is
measured once (status in violet in the panel).

- **Same loudness for every clip**: `Loudness` on each clip with the same target.

## Equalizer

Five bands 80 Hz, 300 Hz, 1 kHz, 3 kHz, 10 kHz (-150..150 = ±15 dB), high pass (Off, 40, 80, 120, 200 Hz: rumble,
wind) and low pass (Off, 16, 12, 8, 4 kHz: hiss).

- **Remove the wind**: high pass 80..120 Hz. **Clearer voice**: 3 kHz +30..+60, 300 Hz -20.
- **Less hiss**: low pass 12 kHz.

## DeEsser — soften the "s" of the voices

Frequency (3000..10000 Hz, 6000 default), threshold (-60..0 dB), reduction (0..24 dB), listen Normal / Sibilants.

## Monitors (analysis only, nothing changed)

`Histogram`, `Waveform`, `Vectorscope`, `HdrCurve` (image), `AudioMeter`, `Spectrum` (sound): `add_processor`, then
the graph is drawn in its panel. Placed after another processor (`ProcDown`), it shows the clip at that step.

## Scripter

A BeanShell script (.bsh) run on the images: "Choose the script" (`ChooseScript`, the file chooser of the
application: type the path of the script).
