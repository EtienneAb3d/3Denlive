# Quick Start: the basic concepts and actions to begin with 3Denlive

- From the user guide of the web site (`3denlive.com/doc/EN`), checked against the application of now.
- The path of a first montage, in order:
  1. [import a photo or a video](quick-start.md#step-1) into the media list;
  2. [put it on the time lines](quick-start.md#step-2): a clip;
  3. [align its two views](quick-start.md#step-3);
  4. [add effects](quick-start.md#step-4) to the clip;
  5. [animate them with key frames](quick-start.md#step-5);
  6. [save the image, render the video, save the project](quick-start.md#step-6).
- A first question of a user ("how do I start?", "what are the panels?"): answer from these sections.
- Details: [interface overview](interface-overview.md), [editing basics](editing-basics.md),
  [stereoscopy](stereoscopy.md).

## What 3Denlive makes: stereo images and stereo video montages

- Stereoscopic (3D) software: every image = a left view + a right view.
- Makes:
  - still stereo compositions: JPG, PNG (AVIF in HDR);
  - animated stereo montages: MP4 videos (several formats: side by side, crossed, anaglyph...).
- A montage = clips of photos, videos, sounds, color backgrounds, texts, 3D objects, placed in time on lines.
- 2D photos and videos can be converted to 3D ([2D to 3D](recipes.md#convert-a-2d-photo)).
- Viewing the depth: glasses / view modes of the monitor ([view modes](monitor-and-playback.md#stereo-view-modes)).

## The main window: five panels to know first

- **Media list** (left): the photos, videos, sounds of the project, and the backgrounds, texts, 3D objects made in
  the application.
  - One row per media: thumbnail, name, kind badges.
  - Each media keeps its own format (size, ratio, file type).
  - A still picture lasts 5 s by default (time logic of the montage).
- **Time lines** (bottom): the clips of the montage.
  - Clip = a media of the list placed on a line, with a start and a duration.
  - All clips are shown in the project format (size and ratio of the output): each media is resized to fit.
- **Monitor** (center):
  - at the start: the news page of the web site (main toolbar `News`, lamp icon, shows it again);
  - a media clicked: shown in its own format;
  - a clip clicked: shown in the project format, at the time cursor;
  - player: play, pause, stop, time, steps.
- **Properties panel** (right of the monitor):
  - a media clicked: media panel (name, rotation of the views, metadata / EXIF tree);
  - a clip clicked: "Processors of the clip" with its "+", the clip panel (start, duration, fades...) and the boxes of
    its processors;
  - a click on the title of a box shows / hides it.
- **Processor library**: the "+" above the processors of a clip opens it over them; the effects by folders (Stereo,
  Colors, Image, Composition, Video, Sound...).
- Full map and help keys: [Map of the main window](interface-overview.md#map-of-the-main-window).

## Step 1 — import a photo or a video into the media list

- Media list header: "+" (key `AddMedia`) → window "medias", one button per layout of the file:
  - `OpenP` parallel side by side (left view on the left), MPO too;
  - a JPS (stereo JPEG, `.jps`): any button, its layout is read from the file;
  - `OpenX` crossed (right view on the left);
  - `OpenLR` two files, one per eye: the left file, then the right file;
  - `OpenFlat` 2D photo or video (a flat picture: no need to give the same file twice);
  - `OpenAnaglyph` red / cyan image; `OpenAudio` a sound.
- Each button → file chooser; several files may be added before closing the window ("Done").
- The window may stay open while working in the main window.
- Result: one thumbnail per media in the list.
- A click on a thumbnail: the monitor shows it (anaglyph by default: convenient to work); the media panel gives its
  information and the rotation of each view (camera not level when shooting).
- Assistant: `add_media layout=<layout> path=<file>`.
- Details: [Add photos, videos and sounds](medias.md#add-photos-videos-and-sounds),
  [import: copied into the project](medias.md#import-a-file-copied).

## Step 2 — put a media on the time lines: the first clip

- Double click on a media of the list → a clip:
  - on V1 by default, at 0 s; duration = that of the media (5 s for a still picture);
  - on another line: click the head of that line first (`select_line`), then double click;
  - a clip selected first: the new clip goes after it.
- The monitor now shows the clip in the project format (it may look different from the media: 4:3 media in a
  16:9 project).
- Change the start: drag the clip on its line, or type in the clip panel (start, duration, fade in / out): the time
  lines follow.
- Each clip gets two boxes in its panel:
  - the clip panel (TimeController): shown / hidden by its title, never moved nor deleted;
  - an alignment processor (StereoAligner): may be moved or deleted.
- Assistant: `select_line line=V2`, `add_to_timeline name=<media>`; then `select_clip`, `type key=ClipStartTime`...
- Details: [Put a media on a given line](recipes.md#put-a-media-on-a-given-line),
  [clip times](editing-basics.md#clip-times-start-end-duration-shift).

## Lines and layers: which clip covers which

- Lines are drawn from the bottom up: V1 = bottom (background), V2 over it, V3 over V2...
  - Logo on V2 over a photo on V1: the logo is seen over the photo.
  - Logo on V1, photo on V2: the photo hides the logo.
- Two clips overlapping on the same line: the last inserted covers the first; moved by the mouse, either may end
  up before the other.
- New line: green "+" at the top left of the time lines (video line), speaker "+" (sound line): `add_line`.
- Details: [Lines and layers](editing-basics.md#lines-and-layers-which-clip-is-seen), [lines](timelines.md#lines).

## Step 3 — align the two views of a stereo photo (first alignment)

- Select the clip; its StereoAligner box (added to every clip).
- "Automatic alignment" (key `AutoAlign`): fits the views together: vertical position, rotation, size (Y, R, W, H);
  X is set to a mean value, not to the best one.
- X (`AlignX`) = the stereo window: the depth of the whole image. Set it so that nothing near the frame edges comes
  out of the screen (window violation).
- Y, W, H, R: vertical position, width, height, rotation of one view against the other, by hand.
- Moving a slider: drag its button; click or shift + click its arrows; the middle button = back to "no effect"
  (`ScaleZero`); mouse wheel over it (shift: bigger steps); arrow keys after clicking it.
- Assistant: `select_clip`, `click key=AutoAlign`, `set_value key=AlignX value=<v>`.
- Details: [StereoAligner](processors-stereo.md#stereoaligner), [depth = parallax](stereoscopy.md#depth--parallax).

## Step 4 — add effects to a clip: the stack of processors

- Processors (effects) are processings applied to the clip they are attached to.
- Add: select the clip, "+" above its processors (the library), one click on the processor
  (`add_processor name=<name>`).
- The stack is applied from top to bottom, starting from the original media: the order changes the result.
  - Example: a crop placed first crops the original image; placed after a Placer, it crops the placed image.
  - Reorder: arrows of each box (`ProcUp`, `ProcDown`); remove: `ProcDelete`.
- The same processor may be added several times: several crops combined; a second alignment of a zoomed part.
  One per clip only: the depth processor, Speed, TrackMixer.
- Cropper: each border of each view on its own:
  - a different crop on the two views = the edge gets a depth;
  - the same crop on both = a cut "at the window";
  - a shear = an edge inclined in depth; several crops + a rotation = complex shapes.
- Details: [Add a processor](processors.md#add-a-processor), [Cropper](processors-composition-sound.md#cropper),
  [the processors](processors.md#the-processors).

## Step 5 — animate a clip with key frames

- Each processor has a K row: its key frames. The first key = the settings made; one key = the same for the
  whole clip.
- Animate:
  1. move the time cursor (click on the ruler, or `go_to`), select the clip again;
  2. "+" of the K row (`KeyAdd`): a key there, with the same values;
  3. at another time, change the sliders: a new key; the values are interpolated between the keys.
- Example of the guide (a photo of a garden gnome): clip of 25 s; align at the start; a Placer zooms on a detail
  around 10 s; X of the alignment stronger there = the detail comes out of the screen; back at the end.
- A zoomed image needs a second StereoAligner at the end of the stack, on the whole image at its final size.
- A black background gives the eyes no reference for the depth: a colored or textured background under the photo
  helps.
- Details: [Settings and key frames](processors.md#settings-and-key-frames),
  [Working in the panel of a processor](processors.md#working-in-the-panel-of-a-processor).

## Step 6 — save the result: an image, a video, the project

- Image: `SaveView` (main toolbar) = the current image in full quality: left, right, parallel and crossed views
  (PNG, AVIF in HDR), in the render folder; the place is told at the end.
- Video: `Render` (main toolbar) → rendering window: formats, quality, then the video and its viewer page.
- Project: `SaveProject` → `.3De` file (the medias stay in their own files).
- Details: [Images of the monitor](monitor-and-playback.md#images-of-the-monitor),
  [Render the montage](rendering.md#render-the-montage), [Save](projects.md#save).
