# AI generators

## Open the AI window and choose a tool

- Button: "AI" of the media list (key `AddAI`).
- Burger menu (top left) = choice of the tool:
  - Image: Video, Colorization, Mask, Eraser, 3D scene
  - Sound: Music, Sound effects, Remix, Subtitles, Dubbing
- Each tool shows: description, models (advised one in bold), GPU / CPU, download size, fields (prompt, examples,
  duration, file name), OK.
- Models run locally (downloaded into `~/3Denlive/Models/` at first use).
- Results: `AI/` folder of the project; once validated → media list.

## The AI tools: what each one makes, with which model

| Tool | Model | Makes |
| --- | --- | --- |
| Video | Wan2.2 TI2V 5B (GPU only, 8 GB+) | 2D video up to 5 s from a text or a reference image; prompt rewritten in English (2 boxes) |
| Music | MusicGen Small / Medium / Large | music from a text or an image; "longer" versions; proposals in series, keep the good ones |
| Sound effects | Woosh (Sony AI) | sound of 1 to 10 s from a text or an image; "No background noise" = isolated sound |
| Colorization | DDColor | colors a black and white photo |
| Mask | SAM 2.1 | objects delimited by clicks, tracked in a video → mask (white on black) for Transparency |
| Eraser | SAM 2.1 + filling | removes objects (filled) or makes them transparent |
| 3D scene | Flash3D, Depth Pro, depth map | photo → 3D scene; add a stereo image, or the scene as a media |
| Remix | Demucs | separates tracks (drums, bass, vocals, other...) → mixer, multi-track file |
| Subtitles | Qwen3-ASR (+ Qwen3-VL translation) | .srt of a video, several languages |
| Dubbing | Qwen3-TTS or Hibiki-Zero | translated voice of a video |

- Which run here: evaluation of the machine (key `Machine`).

## What the assistant does with them (start with the defaults, say them)

- Generation = seconds to minutes.
- Assistant may: open the AI window, choose the tool, fill prompt and name.
- Long generation asked by the user: start it with the defaults (advised model, default duration), say the choices
  ("decided: advised model, 10 s") and where to follow it; the user can cancel or ask again otherwise.
  Ask only when the prompt itself is missing.
  [Act alone](assistant-actions.md#act-alone).
