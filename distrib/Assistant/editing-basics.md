# Video editing basics: clip times, fades, layers, joins and overlaps

The words of video editing that users say, and what they mean in 3Denlive, with the times to compute. All the
times of the montage are given in the state of the project, in seconds. Each clip of a line is listed as
`"<media>" 5.0-197.7 s (fade in 5.0-6.0 s) (fade out 196.7-197.7 s)`. The clock of the fields of the clip panel is
`hh:mm:ss:cc` (cc = hundredths): 4.0 s = `00:00:04:00`, 63.5 s = `00:01:03:50`.

## Clip times: start, end, duration, shift

- **Start**: when the clip begins in the montage (field `ClipStartTime`). **End** = start + duration
  (`ClipEndTime`). **Duration** (`ClipDuration`).
- **Shift**: where the clip begins inside its media (`ClipShift`). A shift of 10 s skips the first 10 seconds of
  the video ("trim the beginning").
- "Move a clip to 12 s" = its start at 12 s (`type key=ClipStartTime text=00:00:12:00`). Its duration does not
  change, so its end moves with it.
- "Shorten it to 5 s" = its duration at 5 s. "Make it end at 20 s" = its end at 20 s.
- See [the clip panel](processors-composition-sound.md#the-clip-panel).

## Fades: where a fade in ends, where a fade out starts

- **Fade in** of d seconds: the clip goes from transparent to visible from its start to start + d.
- **Fade out** of d seconds: the clip goes from visible to transparent from end - d to its end.
- So **"the start of the fade out"** of a clip = its end minus its fade out. For example, a clip 0.0-5.0 s with a
  fade out of 1 s: the fade out starts at 4.0 s and ends at 5.0 s. **"The end of the fade in"** = its start plus its
  fade in.
- The state of the project gives both: `(fade out 4.0-5.0 s)`.
- Fields `ClipFadeIn` / `ClipFadeOut` (durations, not times): `type key=ClipFadeOut text=00:00:01:00`.

## Lines and layers: which clip is seen

- The video lines are layers: V1 at the bottom, then V2 above it, and so on. Where two clips are at the same time,
  the clip of the upper line is seen over the lower one.
- A clip fading out (or transparent) lets the clip below show through. Over a black background (a color clip on
  V1), a fade out goes to black.
- A sound clip on an audio line plays with the montage. The sound of a video clip plays unless it is muted
  (`ClipSoundOn`).

## Joins, overlaps and cross-fades

| The user says | It means | Start of the second clip |
| --- | --- | --- |
| "stick it after", "glue it to", "right after", "joined" | the second starts when the first ends | = the END of the first |
| "start at the fade out", "cover the fade out", "overlap the fade out", "during the fade out" | the second starts when the fade out of the first starts: the two are seen together during the fade | = the START OF THE FADE OUT of the first (end - fade out) |
| "cross-fade", "dissolve", "transition between" | the second fades in while the first fades out, over the same time | = end of the first - d, with a fade out of d on the first and a fade in of d on the second |
| "overlap by 2 s" | they share 2 seconds | = end of the first - 2 s |
| "before", "start together" | the same start | = the start of the first |

- For a transition, the two clips are on different lines (an overlap on one line is not possible). Usually the
  first is on the upper line and fades out, showing the second below it.
- Example: the logo is on V3, 0.0-5.0 s, with a fade out of 1 s. "The clip of V2 must start at the fade out of the
  logo" means its start is 5.0 - 1.0 = 4.0 s. So: `select_clip clip=<the clip of V2> line=V2`, then
  `type key=ClipStartTime text=00:00:04:00`.

## Cut, trim, split

- **Cut / split at a time**: the clip is cut in two at the time cursor (`go_to` or `set_time`, then
  `click key=CutAtPos`).
- **Trim the beginning** by s seconds: shift + s, start + s, duration - s. **Trim the end**: duration - s.
- **Delete a clip**: `delete_clip clip=<media> line=V1`. See [Keyboard shortcuts](timelines.md#keyboard-shortcuts).
