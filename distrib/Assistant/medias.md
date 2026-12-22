# Media list

- Place: left column, top.
- Holds every media: photos, videos, sounds, color backgrounds, shapes clips, 3D models, 3D scenes, montage
  renderings.

## Add photos, videos and sounds

- "+" of the header (key `AddMedia`) → window, one button per layout:

| Button key | Layout | `add_media` layout |
| --- | --- | --- |
| `OpenP` | parallel: left view left, right view right; MPO too | `parallel` |
| `OpenX` | crossed: right view left | `crossed` |
| `OpenLR` | two files: left view, then right view (two choosers in a row) | `left_right` (`path` = left, `right` = right: both in one step) |
| `OpenFlat` | 2D image / video (convert later) | `2d` |
| `OpenAnaglyph` | anaglyph, combo of the colors | `anaglyph` |
| `OpenAudio` | sound (music, voice) | `sound` |

- Each button → file chooser of the application; type the path in "File name:" (relative to `~/3Denlive`, else
  absolute).
- Saved project + file outside its folder → copy proposed. Automatic mode (the assistant acts): always COPY, see
  [import a file](medias.md#import-a-file-copied).
- Formats:
  - images: JPEG, PNG, TIFF, WebP, HEIC / HEIF, AVIF, MPO, JPS...
- Stereo photo files whose layout is written in the file, read so whatever the button / `add_media` layout:
  - MPO (`.mpo`): two images, left and right;
  - JPS (`.jps`, stereo JPEG): one image with both views; its stereoscopic descriptor says where:
    - side by side, by default the right view on the left (crossed); "left view first" = parallel;
    - also over / under, interleaved lines, squeezed views (half width / height: stretched back);
    - an anaglyph JPS = an anaglyph media (red / cyan); a 2D JPS = a 2D photo.
  - The descriptor read is shown in the metadata of the media panel (group "JPS stereo").
  - videos: mp4, mov, mkv, webm, avi, mts...
  - sounds: wav, mp3, m4a, flac, ogg...
  - HDR (HLG / PQ) read in HDR.
- Drag from the file manager onto the list: layout asked.
- A file named by its name only, already a media of the list (same name): nothing to import, it is there.
  - "Put Forest.mp4 on the time lines" = `add_to_timeline` of that media, no import.
- Videos: work copies (smaller, 15 fps) made in the background; progress at top left of the monitor.

## Import a file: copied into the project folder by default (automatic mode)

- Question "File outside the project folder" (`Fichier hors du dossier du projet`), after the file is chosen, when:
  - the project is saved, and
  - the file is outside the project folder.
- Two buttons:
  - first: "Copy into the project folder" (`Copier dans le dossier du projet`);
  - second: "Leave it in place" (`Laisser à son emplacement d'origine`).
- Default in automatic mode (the assistant acts, the user did not say): COPY the file into the project = first button.
  The driver clicks it by itself after `add_media` (`copy=no` = the other button, only when the user said so); the
  end of the request says "Decisions taken by default: the file was copied into the project folder".
  - The project stays complete and movable: the work copies, depth maps and sound caches follow the copy.
  - Never ask the user which one.
- Leave the file in place only when the user says so ("without copying", "leave it where it is").
- Same rule for every import: `add_media`, a file dragged onto the list, a file of another project (`project`, then `add_media`).
- Project never saved: no question, the file is used where it is.
- Links: [add a media file](recipes.md#add-a-media-file-to-the-media-list), [add photos, videos and sounds](medias.md#add-photos-videos-and-sounds).

## Other medias made in the application

- Color / texture background (key `AddColor`): plain color, procedural texture, library texture or image, tiled.
- Shapes clip (key `AddShapes`): rectangles, ellipses, arrows, texts, with depth.
  [Shapes](3d-models-and-shapes.md#shapes-clips).
- 3D model (key `AddModel3D`): mini 3D modeler. [3D modeler](3d-models-and-shapes.md#3d-modeler).
- AI (key `AddAI`): AI generators. [AI tools](ai-tools.md).

## Rows of the list

- Thumbnail + badges: kind (image, video, sound, shapes, 3D model), 2D / 3D.
- Name of the row:
  - one file (2D, side by side, anaglyph, sound) = its file name: `Beach.mp4`;
  - two files (left + right) = both: `left.jpg / right.jpg`;
  - a name given in the [media panel](medias.md#media-panel) replaces it.
  - `select_media` / `add_to_timeline` / `select_clip`: `name=` this name.
- Click: select → shown alone in the monitor (Play plays it alone), media panel shown. Action `select_media`.
- Double click: added to the time lines after the selected clip. Action `add_to_timeline`.
- Drag onto a line: placed at the time of the mouse.
- Drag within the list: order changed.
- Pencil (shapes, 3D models): edit again.
- Trash: remove the media; used by clips → confirmation, its clips removed too.

## Media panel

- Shown when a media is selected.
- Width / rotation (video shot sideways, anamorphosis).
- Name of the media (rename = name shown everywhere).
- Uses in the time lines of all montages (click = go there).
- Processors and medias using it.
- Metadata: EXIF, codecs, resolution, HDR...
