# Media list

The media list (left column, top) holds every media of the project: photos, videos, sounds, color backgrounds,
shapes clips, 3D models, 3D scenes, renderings of montages.

## Add photos, videos and sounds

The "+" button of the header (key `AddMedia`) opens a window with one button per layout of the file:

| Button key | Layout | `add_media` layout |
| --- | --- | --- |
| `OpenP` | Parallel: left view on the left, right view on the right (side by side). MPO photos too. | `parallel` |
| `OpenX` | Crossed: right view on the left. | `crossed` |
| `OpenLR` | Two separate files: the left view, then the right view. | `left_right` |
| `OpenFlat` | 2D image or video, the same for both eyes (to convert to 3D later). | `2d` |
| `OpenAnaglyph` | An anaglyph (red / cyan...), with a combo of the colors. | `anaglyph` |
| `OpenAudio` | A sound (music, voice). | `sound` |

Each button opens the file chooser of the application ("Places", "Folder", the files, "File name:"); the assistant
types the path (relative to `~/3Denlive`, else absolute) into "File name:".
When the project is saved and the file is outside its folder, the application proposes to copy it there.

Supported: images (JPEG, PNG, TIFF, WebP, HEIC / HEIF, AVIF, MPO...), videos (mp4, mov, mkv, webm, avi, mts...),
sounds (wav, mp3, m4a, flac, ogg...). HDR photos and videos (HLG / PQ) are read in HDR.

Files can also be dragged from the file manager onto the media list: a window asks their layout.

Videos get work copies (smaller, 15 images per second) made in the background for a fluid preview; the monitor
shows their progress at its top left.

## Other medias made in the application

- Color / texture background (key `AddColor`): a plain color, a procedural texture, a texture of the library or
  an image, tiled.
- Shapes clip (key `AddShapes`): rectangles, ellipses, arrows, texts, with a depth. See 3d-models-and-shapes.md.
- 3D model (key `AddModel3D`): the mini 3D modeler. See 3d-models-and-shapes.md.
- AI ("AI" button, key `AddAI`): AI generators. See ai-tools.md.

## Rows of the list

- Thumbnail with badges: kind (image, video, sound, shapes, 3D model) and 2D / 3D.
- A click selects the media: it is shown alone in the monitor (Play plays it alone) and its media panel is shown.
  Action: `select_media`.
- A double click adds it to the time lines after the selected clip. Action: `add_to_timeline`.
- A drag onto a line of the time lines puts it there at the time of the mouse.
- A drag within the list changes the order.
- Pencil (shapes, 3D models): edit it again.
- Trash: removes the media; when clips use it, a confirmation first, then its clips are removed too.

## Media panel

Shown when a media is selected: width / rotation (turn a video shot sideways, anamorphosis), the name of the
media (rename it: the name shown everywhere), where it is used in the time lines of all the montages (a click
goes there), which processors and medias use it, and its metadata (EXIF, codecs, resolution, HDR...).
