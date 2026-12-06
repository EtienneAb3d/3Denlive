# Settings, HDR and machine

## Settings window

Main toolbar, key `Settings` (gear): interface language (EN, FR, DE, ES, IT, PT: the window is rebuilt in the new
language), render folder, resolution and SDR / HDR processing of each mode (work = monitor, full screen, final
rendering), output ratio, images per second, images prepared ahead per video (1 to 30: more is smoother, uses more
memory).

## Model of the AI assistant

Settings window, combo "AI assistant model" (key `AssistantModel`): "Automatic" (default: the largest model that
fits in the free memory of the graphics card, one already downloaded first), or a model chosen by the user:
Qwen3-VL-8B (20-21 GB of GPU memory), 4B (10-11 GB) or 2B (6-7 GB, also on the CPU), each said installed or with
its size to download (asked at the next request). A larger model understands better, but is slower. The change
applies at the next request: the model loaded is unloaded. "Use a bigger / smaller / faster assistant" = this combo.
See [the AI model of the assistant](chat-assistant.md#the-ai-model-of-the-assistant).

## HDR

- HDR photos and videos (HLG, PQ / HDR10, gain map HEIF / AVIF) are read in HDR when the processing of the mode
  is HDR (combo SDR / HDR of the monitor, key `WorkHdr`, and of the rendering window).
- On an SDR output, HDR clips are tone mapped by a default curve; the `HdrCompression` processor (Colors folder)
  adjusts it (contrast, middle, white) with graphs of the image.
- The monitor shows HDR on an HDR screen (macOS XDR screens, Windows with HDR on).
- HDR rendering: HLG or PQ output in the rendering window.
- An HLG clip has a slider of the peak of its display in the clip panel.

## Evaluation of the machine

Main toolbar, key `Machine`: the system, the graphics cards and their memory, then for each AI function and model
whether it runs here on the GPU (green), on the CPU (red), not at all, and the HDR capabilities of the screens and
of ffmpeg.
