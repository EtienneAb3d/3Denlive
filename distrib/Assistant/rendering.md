# Rendering

## Render the montage

- Button: main toolbar, key `Render` (record.gif) → rendering window.
- Fields: output path (no format suffix), resolution, ratio, images per second, rendering quality, video quality.
- Formats (checkboxes, one pass):
  - `_P` parallel side by side (default)
  - `_X` crossed
  - `_Left`, `_Right`
  - `_A` anaglyph red / cyan, `_Dubois` anaglyph Dubois
  - "Anaglyphs with colors at full resolution": better colors, fewer players.
- Processing SDR / HDR; output SDR / HLG / PQ (HDR = HEVC 10 bits).
- "Only the selected time range": when a range is set on the ruler.
- Image sequences possible instead of a video.
- Included montages out of date → rendered first (asked).
- During: images shown in the monitor, progress thumbnail in the window.
- End: HTML viewer page next to each video, opened.
- Long montage = long: start it, let the user follow.

## Other renderings

- `SaveView`: current image → file (PNG, or AVIF HDR).
- `Snapshot` (monitor toolbar): current image → media list.
- `RangeClip` (monitor toolbar): time range, else selected clips → video in media list (`Clips/` folder).
