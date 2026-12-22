# Monitor and playback

## What the monitor shows

- The montage at the time cursor, or a media selected alone in the media list (Play plays it alone).
- Preview resolution: key `WorkRes` (576 lines default; lower = faster).
- SDR / HDR: key `WorkHdr`.
- Images per second: combo key `MonitorFps` (`select key=MonitorFps item=...`):
  - "15 fps" (default, lightest)
  - "Output (30 fps)": the rate of the rendering
  - "Original of the videos": each video at its own rate (most faithful, heaviest)
  - = rate of the work copies of the videos (made in the background, kept) and of the images computed while playing.
  - Smooth fast motions, a time shift of 1 frame of a 30 fps video ([time shift](processors-stereo.md#viewtimeshift)):
    Output or Original.

## Stereo view modes

- Button key `Glasses` (glasses icon) → how both views are shown:
  - anaglyphs: red / cyan (simple, Dubois, Zhang-Allister), amber / blue, green / magenta
  - side by side (parallel, crossed), above / below
  - interlaced (lines, columns): 3D screens
  - left eye or right eye alone
  - wobble (views alternated)
- Other buttons of the monitor toolbar:
  - `Grid`: floor grid
  - `EdgesOff`: edges (check the left / right alignment)
  - preview resolution, color depth
  - `Snapshot`: image in final quality → media list (both views side by side)
  - `RangeClip`: time range or selected clips → video in media list
  - `FullScreen`: presentation (Esc to quit)

## Play

- Play (play.gif, becomes Stop): plays from the time cursor, with sound. Stop = back to where Play was clicked.
- Pause (pause.png). "Stop here" (`StopHere`): stop at the current position.
- `MontageStart`, `MontageEnd`: start / end of the montage.
- `PrevFrame`, `NextFrame`: previous / next image.
- `Clock`: shows the time; type hh:mm:ss:cc + Enter = go there.
- Double arrows: step back / forward by the seconds of the step field.
- `ClipStart`, `ClipEnd`: start / end of the selected clip; `ClipClock`: clip clock.
- Max images / s while playing = the rate of the monitor (`MonitorFps`: 15 by default, the output rate, 60 for
  the originals); heavy effects play slower.

## Move the time cursor: start / end of a clip, middle, a percentage (go_to)

- **Never type a computed time into the clock** for a start / end: misses the last image.
- Start / end of a clip: `go_to clip=<media> at=start` / `at=end` (buttons `ClipStart` / `ClipEnd`).
- Start / end of the montage: `go_to of=montage at=start` / `at=end` (`MontageStart` / `MontageEnd`).
- Middle or a part: `go_to clip=<media> at=middle`, `at=25%`; `go_to of=montage at=75%` (click on the ruler).
- Key to key of a processor: arrows of its K row (`KeyPrev` / `KeyNext`).
  [Settings and key frames](processors.md#settings-and-key-frames).
- Exact time asked by the user ("at 12 seconds"): `set_time time=00:00:12:00`.

## Zoom

- `MonitorZoomOut`, `MonitorZoomIn`, `MonitorZoomFit` (right of the player controls).
- `MonitorZoomPercent`: percentage.

## Images of the monitor

- `SaveView` (main toolbar): current image, full quality → left / right / parallel / crossed PNG (AVIF in HDR),
  render folder.
- `Snapshot` (monitor toolbar): final quality → media list (anaglyph if the monitor shows one).
- `CopyImage` (main toolbar): monitor, window or screen → clipboard.
  - Same menu: "Record the application" / "Stop the recording" = a video of the main window (all the panels, the mouse of the user,
    the mouse of the assistant) at 10 images a second, into the folder `Recorded` (next to `Rendered`).
  - Shortcut Ctrl+Shift+R (Cmd+Shift+R on macOS) starts and stops it, from any window and whatever control has the focus. A red dot on the icon = recording.
  - The assistant does not need it; the user (or the tests) films a session to look at it afterwards.
