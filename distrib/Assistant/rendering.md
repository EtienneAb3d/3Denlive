# Rendering

## Render the montage

Main toolbar, key `Render` (record.gif): the rendering window.

- Output file path (without the suffix of the formats), resolution, ratio, images per second, rendering quality
  (resolution of the processing), video quality.
- Formats (checkboxes, all made in one pass): `_P` parallel side by side (checked by default), `_X` crossed,
  `_Left`, `_Right`, `_A` anaglyph red / cyan, `_Dubois` anaglyph Dubois. "Anaglyphs with colors at full
  resolution": better colors, but fewer players read them.
- SDR / HDR processing, and SDR / HLG / PQ output (HDR videos in HEVC 10 bits).
- "Only the selected time range" when a time range is set on the ruler.
- Image sequences instead of a video.

The montages it includes are rendered again first when they are out of date (asked). The monitor shows the
images produced; a progress thumbnail is in the window. At the end, an HTML viewer page is made next to each
video (a 3D player for the web browser) and opened.

Rendering a long montage takes time: start it and let the user follow it in its window.

## Other renderings

- `SaveView`: the current image (PNG / AVIF HDR).
- `Snapshot` (monitor toolbar): the current image to the media list.
- `RangeClip` (monitor toolbar): the time range, or the selected clips, to a video added to the media list
  (`Clips/` folder).
