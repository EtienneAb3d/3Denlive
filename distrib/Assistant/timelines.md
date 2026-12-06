# Time lines and clips

The time lines (bottom of the window) hold the montage being edited: video lines V1, V2... and audio lines A1,
A2... A clip is a placement of a media on a line, from a start time for a duration. The upper video lines are
drawn over the lower ones (V2 over V1).

## Add a media

- Double click on a media of the media list (action `add_to_timeline`): a clip after the selected clip, else at
  the end of the selected line (click its head first), else at the end of V1.
- Drag a media onto a line: a clip at the time of the mouse (sounds only on audio lines; a video dropped on an
  audio line gives its sound).

A video clip carries its own sound (bar under its film strip).

## Select clips

- Click on a clip: selects it alone; its processors appear in the processors panel (action `select_clip`).
- Shift + click: adds / removes a clip.
- Click on a line head: selects the line and all its clips.
- Cmd (macOS) / Ctrl + drag: rectangle selection.
- Cmd / Ctrl + Shift + click: all the clips starting at that time or after.
- The burger menu right of the "add line" buttons: select the clips after the time cursor, rectangle selection,
  time range, cut the selected clips at the time cursor.

## Move, cut, delete

- Drag a clip: moves it (and all the selected clips) in time and to another line of the same kind; edges are
  sticky.
- Clip panel (first processor, TimeController): start and duration fields, "Cut at position" (key `CutAtPos`, cuts
  at the time cursor), "Delete clip" (`TrashClip`), move to the line above / below (`MoveClipUp`,
  `MoveClipDown`), duplicate to the line above (`DuplicateClipUp`), sound on / off (`ClipSoundOn`), put the clip
  into a new montage (`ClipToNewMontage`).
- Delete key: removes the selected clips.
- The ends of a clip can be dragged to trim it.

## Lines

- "Add line" buttons (video / audio) insert a line above the selected one.
- Line head: thumbnail, title (click the head: line panel, where the title can be typed), sound source icon
  (left video, right video, mute), active checkbox (hides the line in the montage), up / down arrows (move the
  line), trash (deletes the line with its clips).

## Time cursor and time range

- Click on the ruler of the time lines or of the monitor: moves the time cursor (action `set_time`).
- Shift + drag on the ruler: a time range (light blue); Play then plays only that range; the rendering window can
  render only that range; the eraser at its start clears it.
- The time zoom is at the bottom right of the time lines.

## Speed

The Speed processor (Video / Sound folders of the library) changes the speed of a clip (10 to 800 %), with key
frames; "Keep the pitch of the sound" keeps the voice natural.

## Keyboard shortcuts (actions without a button)

Some actions have no button, or have one in a panel that is not shown: the user does them with the keyboard or the
mouse. The assistant does them with the gesture given.

| Action | The user | The assistant |
| --- | --- | --- |
| Delete a clip | select it, then Delete (or Backspace) over the time lines | `delete_clip clip=<media> line=V1` (Delete alone, with no clip selected, is refused) |
| Undo / redo | Cmd+Z / Shift+Cmd+Z (Ctrl on Windows / Linux) | `undo count=1` / `redo count=1` |
| Select a time range | Shift + drag on the ruler | the burger menu of the time lines |
| Rectangle selection of clips | Cmd (Ctrl) + drag on the lines | `select_clip ... add=true` for each clip |
| Select the clips from a time | Cmd (Ctrl) + Shift + click | the burger menu of the time lines |
| Cancel a selection mode | Escape over the time lines | `key key=Escape on=timelines` |
| Copy the screen to the clipboard | Cmd (Ctrl) + Shift + C | (not needed by the assistant: `capture`) |
| Move a clip in time | drag it | `type key=ClipStartTime text=<time>` in its clip panel |
| Fades of a clip | the fields of the clip panel | `type key=ClipFadeIn text=00:00:01:00`, `key=ClipFadeOut` |

The fields and buttons of a panel are named by their help key (`key=ClipDuration`, `key=TrashClip`): their ids
change each time the panel is made again (after `select_clip`). See
[the clip panel](processors-composition-sound.md#the-clip-panel).

