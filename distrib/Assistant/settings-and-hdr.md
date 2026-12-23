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
  - = the largest that fits in the free memory of the graphics card (in the order of the list below); else the 2B + LoRA on the CPU (5 GB of RAM).
- Engine: llama.cpp, on every computer (NVIDIA: CUDA, Apple Silicon: Metal, other: Vulkan or the CPU).
  - Downloaded once with the first model: about 670 MB with NVIDIA (CUDA), 20 to 30 MB otherwise.
  - Flash attention everywhere; nothing else to install (no PyTorch).
  - Systems needed: Linux with glibc 2.38 (Ubuntu 24.04, Debian 13), only the Vulkan build on x64: glibc 2.34 (Ubuntu 22.04); macOS 13.3 on Apple Silicon; Windows 10 x64.
  - Checked before the download, then the engine started once: a build that does not start is noted, the next one tried (CUDA 13, CUDA 12, Vulkan); none: the chat field says why.
- Three models offered; each item of the list says the graphics memory (VRAM) it needs, then installed / size to download:
  - Qwen3-VL-4B-Instruct, Q8_0: 7 GB of VRAM (the reference: 50 / 50 steps of the tutorials)
  - Gemma 4 E4B-it, Q4_0: 5 GB of VRAM (50 / 50)
  - Qwen3-VL-2B-Instruct + LoRA, Q4_K_M: 4 GB of VRAM (44 / 50), also on the CPU (5 GB of RAM)
    - = the 2B Q4_K_M + an adapter trained on the decisions of 3Denlive (35 MB, delivered with the application)
    - the adapter is used for the decisions only (choices, yes / no), not for the texts written
- Memory of the system: llama.cpp keeps at most 1 GB of past requests in RAM (read again faster when they come back).
- A model chosen that does not fit in the free GPU memory: loaded all the same (may be very slow or fail).
- An older choice of another model (8B, 2B Q8_0...) in the settings: replaced by "Automatic".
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
  - First row: the AI assistant (its three models: 4B Q8_0, Gemma 4 E4B Q4_0, 2B + LoRA Q4_K_M).
- HDR capabilities of the screens and of ffmpeg.
