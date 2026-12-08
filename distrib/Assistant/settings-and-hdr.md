# Settings, HDR and machine

## Settings window

- Button: main toolbar, key `Settings` (gear).
- Interface language: EN, FR, DE, ES, IT, PT (window rebuilt).
- Render folder.
- Per mode (work = monitor, full screen, final rendering): resolution, SDR / HDR processing.
- Output ratio, images per second.
- Images prepared ahead per video: 1 to 30 (more = smoother, more memory).

## Model of the AI assistant

- Settings window, combo "AI assistant model" (key `AssistantModel`).
- "Automatic" (default): the model advised for this machine (marked "advised here" in the list).
  - = best quality measured that fits in the free memory of the graphics card; else 2B on the CPU.
- Choices (GPU memory NVIDIA / Apple Silicon):
  - Qwen3-VL-8B: 24 / 21 GB
  - 4B: 13.5 / 11 GB
  - 2B: 7 / 7 GB, also on the CPU
  - 8B 4 bits: 10.5 GB, 4B 4 bits: 7 GB, 2B 4 bits: 4.5 GB (NVIDIA only; same files as the full model)
    - listed only with NVIDIA; a 4-bit model of the settings on a Mac / without NVIDIA = the full model loaded
- A full model chosen that does not fit in the free GPU memory: its 4-bit version loaded instead (said in the discussion).
- Quality measured (requests right of 100): 4B 82, 8B 80, 4B 4 bits 79, 8B 4 bits 75, 2B 4 bits 72, 2B 65.
- NVIDIA: memory of several cards added up (model spread).
- Several NVIDIA cards: combo "Graphics cards of the AI assistant" (key `AssistantGpus`), shown only then.
  - "All the cards" (default): model spread when it does not fit in one.
  - "One card": only the card with the most free memory (as on most machines; may then run on the CPU).
  - Applied at the next request.
- Each item: installed, or size to download (asked at next request).
- Larger = understands better, slower.
- Applied at the next request (loaded model unloaded).
- "Use a bigger / smaller / faster assistant" = this combo.
- See [the AI model of the assistant](chat-assistant.md#the-ai-model-of-the-assistant).

## HDR

- HDR sources (HLG, PQ / HDR10, gain map HEIF / AVIF): read in HDR when the processing of the mode is HDR.
  - Monitor combo SDR / HDR: key `WorkHdr`; same combo in the rendering window.
- SDR output: HDR clips tone mapped by a default curve.
  - `HdrCompression` processor (Colors folder): contrast, middle, white, with graphs.
- Monitor in HDR: on an HDR screen (macOS XDR, Windows with HDR on).
- HDR rendering: output HLG or PQ in the rendering window.
- HLG clip: slider "peak of the display" in the clip panel.

## Evaluation of the machine

- Button: main toolbar, key `Machine`.
- Shows: system, graphics cards and memory.
- Per AI function and model: GPU (green), CPU (red), not possible.
  - First row: the AI assistant (its models 8B / 4B / 2B).
- HDR capabilities of the screens and of ffmpeg.
