# Video editing basics: clip times, fades, layers, joins and overlaps

- State of the project: times in seconds.
- Clip listed as `"<media>" 5.0-197.7 s (fade in 5.0-6.0 s) (fade out 196.7-197.7 s)`.
- Clip panel fields: `hh:mm:ss:cc` (cc = hundredths). 4.0 s = `00:00:04:00`, 63.5 s = `00:01:03:50`.
- First steps (import, first clip, alignment, effects): [Quick Start](quick-start.md).

## Where things are: the library, the time lines, the clips, the lines

- Library = the media list (left column). It holds the medias of the project: files added, color clips, 3D models, shapes. A media in the library is not in the montage.
- Time lines (bottom) = the montage. They hold the clips.
- Clip = a media placed on a line at a start time. The same media can have several clips. Removing a clip does not remove the media.
- Lines: video lines V1 (bottom), V2 above it, V3...; sound lines A1, A2... A higher video line is drawn over the lower ones.
- "On the line V2", "to V2", "in V2" = V2 is the destination. It does not say the thing is on V2 now.
  - Media only in the library: `select_line line=V2`, then `add_to_timeline name=<media>`.
  - Clip already on a line: `select_clip name=<media> line=<its line now>`, then `click key=MoveClipUp` / `MoveClipDown` until it is on V2.
  - Never `select_clip` a media that has no clip: the state shows `[not on the time lines]`.
- Effects, fades, start time and size of a clip: select the clip first (`select_clip`), then its panel.
- The state of the project lists the library and the time lines apart, then the selection, the time cursor and the effects of the selected clip with their values.
- Links: [put on a line](recipes.md#put-a-media-on-a-given-line), [time lines](timelines.md), [media list](medias.md), [clip panel](processors-composition-sound.md#the-clip-panel).

## Clip times: start, end, duration, shift

- Start: begin in the montage (`ClipStartTime`).
- End = start + duration (`ClipEndTime`).
- Duration: `ClipDuration`.
- Shift: begin inside its media (`ClipShift`). Shift 10 s = first 10 s skipped ("trim the beginning").
- "Move to 12 s" = start 12 s: `type key=ClipStartTime text=00:00:12:00` (duration kept, end moves).
- "Shorten to 5 s" = duration 5 s. "End at 20 s" = end 20 s.
- [Clip panel](processors-composition-sound.md#the-clip-panel).

## Fades: where a fade in ends, where a fade out starts

- Fade in of d: transparent → visible, from start to start + d.
- Fade out of d: visible → transparent, from end - d to end.
- **Start of the fade out** = end - fade out. Example: clip 0.0-5.0 s, fade out 1 s → 4.0 to 5.0 s.
- **End of the fade in** = start + fade in.
- State gives both: `(fade out 4.0-5.0 s)`.
- Fields `ClipFadeIn` / `ClipFadeOut` = durations: `type key=ClipFadeOut text=00:00:01:00`.

## Lines and layers: which clip is seen

- Video lines = layers: V1 bottom, V2 above...
- Same time: upper line seen over lower.
- Fading / transparent clip: lower clip shows through. Over a black background on V1: fade to black.
- Audio line clip: plays with the montage. Sound of a video clip: plays unless muted (`ClipSoundOn`).

## Joins, overlaps and cross-fades

| User says | Start of the second clip |
| --- | --- |
| "stick after", "glue to", "right after", "joined" | END of the first |
| "start at the fade out", "cover / overlap / during the fade out" | START OF THE FADE OUT of the first (end - fade out) |
| "cross-fade", "dissolve", "transition" | end of the first - d; fade out d on the first, fade in d on the second |
| "overlap by 2 s" | end of the first - 2 s |
| "start together" | start of the first |

- Transition: the two clips on different lines (no overlap on one line). Usually first on the upper line, fading out.
- The times come from STATE: "V2: Jasmine clip.mp4 (video, 0.0-20.0 s, fade out 1.0 s)" → its fade out starts at 19.0 s.
- A media put on a line with such a place: its start is typed right after `add_to_timeline`
  ([put on a line](recipes.md#put-a-media-on-a-given-line)).
- Example: logo on V3, 0.0-5.0 s, fade out 1 s; "V2 clip starts at the fade out of the logo" → 4.0 s:
  - `select_clip clip=<clip of V2> line=V2`
  - `type key=ClipStartTime text=00:00:04:00`

## Cut, trim, split

- Cut at a time: `go_to` or `set_time`, then `click key=CutAtPos`.
- Trim beginning by s: shift + s, start + s, duration - s.
- Trim end by s: duration - s.
- Delete: `delete_clip clip=<media> line=V1`. [Keyboard shortcuts](timelines.md#keyboard-shortcuts).
