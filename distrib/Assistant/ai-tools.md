# AI generators

## Open the AI window and choose a tool

The "AI" button of the media list (key `AddAI`) opens the AI window. Its burger menu (top left) chooses the tool:

Image: Video, Colorization, Mask, Eraser, 3D scene. Sound: Music, Sound effects, Remix, Subtitles, Dubbing.

Each tool shows its description, its models (the one advised for this machine in bold), where it runs (GPU /
CPU), the size to download the first time, then its fields (prompt, examples, duration, name of the file) and OK.
The models run on the computer (downloaded into `~/3Denlive/Models/` at their first use). The results go into
the `AI/` folder of the project and, once validated, into the media list.

## The AI tools: what each one makes, with which model

| Tool | Model | What it makes |
| --- | --- | --- |
| Video | Wan2.2 TI2V 5B (GPU only, 8 GB+) | A 2D video of up to 5 s from a text, or animating a reference image. The prompt is rewritten in English by a language model (two boxes: your description, the final prompt). |
| Music | MusicGen Small / Medium / Large | Music from a text (or from an image), extended by "longer" versions. Several proposals are generated in series: keep the ones you like. |
| Sound effects | Woosh (Sony AI) | A sound effect of 1 to 10 s from a text (or from an image). "No background noise" for isolated sounds. |
| Colorization | DDColor | Colors a black and white photo. |
| Mask | SAM 2.1 | Delimits objects of an image or a video by clicks, tracked over the video; makes a mask (white objects on black) for the Transparency processor. |
| Eraser | SAM 2.1 + filling | Removes objects from an image or a video, filled from the neighbor images, the other view and an inpainting model; or made transparent. |
| 3D scene | Flash3D, Depth Pro or a depth map | Turns a photo into a 3D scene of points / a mesh, seen by a pair of cameras: add a stereo image, or the scene itself as a media. |
| Remix | Demucs | Separates the tracks of a sound (drums, bass, vocals, other...): listen with a mixer, save a multi-track file. |
| Subtitles | Qwen3-ASR (+ translation by Qwen3-VL) | Subtitles (.srt) of a video, in several languages. |
| Dubbing | Qwen3-TTS or Hibiki-Zero | A translated voice of a video (native voices, or the voices of the speakers). |

The evaluation of the machine (main toolbar, key `Machine`) shows which of them run here.

## What the assistant does with them (ask before a long generation)

AI generations take from seconds to minutes. The assistant can open the AI window and choose the tool, fill the
prompt and the name; ask the user before starting a long generation.
