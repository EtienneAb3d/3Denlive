# Monitor and playback

## What the monitor shows

The montage at the time cursor, or a media of the media list selected alone (played alone by Play). It computes
at the preview resolution (key `WorkRes`, 576 lines by default; lower is faster) in SDR or HDR (`WorkHdr`).

## Stereo view modes

Button key `Glasses` (glasses icon): how both views are shown:

- Anaglyphs: red / cyan (simple, Dubois, Zhang-Allister), amber / blue, green / magenta: for colored glasses.
- Side by side (parallel or crossed), above / below.
- Interlaced (lines, columns), for 3D screens.
- Left eye or right eye alone.
- Wobble (alternates both views).

Other buttons of the monitor toolbar: floor grid (`Grid`), edges (`EdgesOff`: Sobel edges to check the left /
right alignment), preview resolution and color depth, snapshot (`Snapshot`: the image of the monitor in final
quality, both views side by side, added to the media list), range clip (`RangeClip`: renders the time range, or
the selected clips, to a video added to the media list), full screen (`FullScreen`: presentation on a screen,
Esc to quit).

## Play

- Play (play.gif; becomes Stop while playing): plays the montage from the time cursor (or the media shown alone),
  with the sound. Stop goes back to where Play was clicked.
- Pause (pause.png): pauses; "Stop here" (`StopHere`) stops at the current position.
- Start / end of the montage (`MontageStart`, `MontageEnd`), previous / next image (`PrevFrame`, `NextFrame`).
- Clock (`Clock`): shows the time; type a time (hh:mm:ss:cc) and Enter to go there.
- Double arrows step back / forward by the number of seconds of the step field.
- Start / end of the selected clip (`ClipStart`, `ClipEnd`), clip clock (`ClipClock`).

At most 15 images per second are computed while playing; heavy effects may play slower.

## Move the time cursor: start / end of a clip, middle, a percentage (go_to)

To reach the start or the end of a clip or of the montage, or a part of them, **never type a time into the
clock**: a time computed by hand misses the last image or the clip, and a key put there is not at its end.
Use the buttons, as the user does:

- **Start / end of the selected clip**: buttons `ClipStart` / `ClipEnd` below the monitor (its first / last
  image). Gesture: `go_to clip=<media> at=start` / `at=end`.
- **Start / end of the montage**: `MontageStart` / `MontageEnd`. Gesture: `go_to of=montage at=start` / `at=end`.
- **Middle, or a part of a clip or of the montage**: a click on the ruler of the monitor at that place. Gesture:
  `go_to clip=<media> at=middle` or `at=25%`, `go_to of=montage at=75%`.
- **From key to key** of a processor: the arrows of its K row (`KeyPrev` / `KeyNext`). Going right ends at the last
  key; the last key of a change that comes back is at the end of the clip. See
  [Settings and key frames](processors.md#settings-and-key-frames).
- An exact time asked by the user ("at 12 seconds"): `set_time time=00:00:12:00`.

Then a key put "at the end" is on the last image of the clip, where the clip really ends.

## Zoom

Zoom - / + / fit at the right of the player controls (`MonitorZoomOut`, `MonitorZoomIn`, `MonitorZoomFit`); the
percentage (`MonitorZoomPercent`).

## Images of the monitor

- `SaveView` (main toolbar): the current image in full quality, left / right / parallel / crossed PNG (AVIF in
  HDR), in the render folder.
- `Snapshot` (monitor toolbar): the image in final quality added to the media list (an anaglyph when the monitor
  shows an anaglyph).
- `CopyImage` (main toolbar): the monitor, the window or the screen copied to the clipboard.
