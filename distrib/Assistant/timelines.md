# Time lines and clips

- Place: bottom of the window. Montage being edited.
- Lines: video V1, V2...; audio A1, A2...
- Clip = a media placed on a line, start + duration.
- Upper video lines drawn over lower (V2 over V1).

## Add a media

- Double click on a media (`add_to_timeline`): after the selected clip, else end of the selected line (click its
  head first), else end of V1.
- Drag onto a line: at the time of the mouse. Sounds only on audio lines; a video on an audio line = its sound.
- Video clip carries its sound (bar under its film strip).

## Select clips

- Click on a clip: select alone, processors shown (`select_clip`); the monitor shows the montage, the time cursor moved to the start of the clip when it is not already inside it (its first image seen).
- Shift + click: add / remove.
- Click on a line head: line + all its clips.
- Cmd (macOS) / Ctrl + drag: rectangle selection.
- Cmd / Ctrl + Shift + click: clips starting at that time or after.
- Tools (icons at the bottom left of the window, left of the AI assistant row): clips after the cursor, rectangle, time range, cut selected clips at the cursor, selected clips into a new montage.

## Move, cut, delete

- Drag a clip: moves it (and the selected ones) in time and to another line of the same kind; sticky edges.
- Clip panel (first processor, TimeController):
  - start, duration fields
  - `CutAtPos`: cut at the time cursor
  - `TrashClip`: delete
  - `MoveClipUp`, `MoveClipDown`: line above / below
  - `DuplicateClipUp`: duplicate to the line above
  - `ClipSoundOn`: sound on / off
  - `ClipToNewMontage`: into a new montage
- Delete key: removes the selected clips.
- Drag the ends of a clip: trim.

## Lines

- "Add line" buttons (video / audio): line inserted above the selected one.
- Line head:
  - thumbnail, title (click head → line panel, title editable)
  - sound source icon: left video, right video, mute
  - active checkbox: hides the line
  - up / down yellow arrows: move the line up / down (the order of the lines: a higher line is drawn over the lower ones)
  - trash: delete line + clips

## Time cursor and time range

- Click on the ruler (time lines or monitor): moves the cursor (`set_time`).
- Shift + drag on the ruler: time range (light blue).
  - Play: only the range. Rendering: "only the range" possible.
  - Eraser at its start: clears it.
- Time zoom: bottom right of the time lines.

## Speed

- Processor Speed (Video / Sound folders): 10 to 800 %, key frames.
- "Keep the pitch of the sound": natural voice.

## Keyboard shortcuts (actions without a button)

| Action | User | Assistant |
| --- | --- | --- |
| Delete a clip | select + Delete over the time lines | `delete_clip clip=<media> line=V1` (Delete alone without selection: refused) |
| Undo / redo | Cmd+Z / Shift+Cmd+Z (Ctrl elsewhere) | `undo count=1` / `redo count=1` |
| Time range | Shift + drag on the ruler | `click key=TimeLineTimeRange` (tool at the bottom left), then drag |
| Rectangle selection | Cmd (Ctrl) + drag | `select_clip ... add=true` per clip |
| Clips from a time | Cmd (Ctrl) + Shift + click | `set_time`, then `click key=TimeLineSelectAfter` |
| Cancel a selection mode | Escape | `key key=Escape on=timelines` |
| Copy the screen | Cmd (Ctrl) + Shift + C | not needed (`capture`) |
| Move a clip in time | drag | `type key=ClipStartTime text=<time>` |
| Fades | clip panel fields | `type key=ClipFadeIn text=00:00:01:00`, `key=ClipFadeOut` |

- Panel fields and buttons: name them by help key (`key=ClipDuration`, `key=TrashClip`); ids change after
  `select_clip`. [Clip panel](processors-composition-sound.md#the-clip-panel).
