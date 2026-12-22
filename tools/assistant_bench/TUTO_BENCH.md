# Bench of the models: the tutorials of the AI assistant

Each step of the tutorials (tools/assistant_bench/tutos/tutos.json, the pages of AI-Assistant-Tutos/) and each question (help_cases.json) run by the model on the real application, in a sandbox, starting from the state the official tutorials (made with the reference model) left before that step. Made by tools/assistant_bench/real/tuto_bench.py.

- **Steps right**: the plan done is the plan expected.
- **Same montage**: the final state of the step (project, library and time lines) is the one of the official tutorial (names of the medias created not compared).
- **Questions right**: routed as help, the documentation and the words of the answer expected (requests asked as questions: done).

| Model | GPU memory | Code | Steps right | Same montage | Questions right | Time a step |
|---|---|---|---|---|---|---|
| Qwen3-VL-4B-Instruct, Q8_0 GGUF (reference) | 6.6 GB | 2.0.181 | 50 / 50 | 50 / 50 | 32 / 32 | 26 s |
| Gemma 4 E4B-it, Q4_0 GGUF | 4.5 GB | 2.0.181 | 46 / 50 | 47 / 50 | 32 / 32 | 26 s |
| Qwen3-VL-4B-Instruct, Q4_K_M GGUF | 4.9 GB | 2.0.181 | 46 / 50 | 46 / 50 | 32 / 32 | 25 s |
| Qwen3-VL-2B-Instruct + LoRA, Q8_0 GGUF | 4.0 GB | 2.0.181 | 43 / 50 | 45 / 50 | 31 / 32 | 25 s |
| Qwen3-VL-2B-Instruct + LoRA, Q4_K_M GGUF | 3.4 GB | 2.0.181 | 40 / 50 | 44 / 50 | 31 / 32 | 25 s |
| Qwen3-VL-2B-Instruct, Q4_K_M GGUF (no adapter) | 3.3 GB | 2.0.181 | 39 / 50 | 41 / 50 | 30 / 32 | 24 s |
| Qwen3.5-2B, Q4_K_M GGUF | 2.3 GB | 2.0.181 | 32 / 50 | 35 / 50 | 31 / 32 | 30 s |

## Gemma 4 E4B-it, Q4_0 GGUF: steps and questions not as expected

- `f2`: plan: add_media layout=2d path=~/Videos/Les 50 ans de la station du Corbier en Savoie.mp4 | add_to_timeline name=Les 50 ans de la station du Corbier en Savoie.mp4 | type key=ClipStartTime text=00:00:50:00; montage different
- `i0`: plan: add_processor name=HueSaturation clip=Les 50 ans de la station du Corbier en Savoie.mp4 | set_value key=Saturation value=-500 processor=HueSaturation; montage different
- `s4`: plan: select_clip name=Inspired.mp3 line=A1 | set_value key=Gain value=0 processor=Volume; montage different
- `a3`: plan: add_processor name=Placer clip=Les 50 ans de la station du Corbier en Savoie.mp4 | set_value key=PlaceX value=-3000 processor=Placer | select_clip name=Les 50 ans de la station du Corbier en Savoie.mp4 line=V2 | set_value key=PlaceX value=-5000 processor=Placer | set_value key=PlaceY value=5000 processor=Placer

## Qwen3-VL-4B-Instruct, Q4_K_M GGUF: steps and questions not as expected

- `f6`: plan: edit_3d_model name=Le Corbier spin=36; montage different
- `i0`: plan: add_processor name=HueSaturation clip=Les 50 ans de la station du Corbier en Savoie.mp4 | set_value key=Saturation value=-1000 processor=HueSaturation; montage different
- `p6`: plan: add_media layout=anaglyph path=MPO ~/Photos/20170313-112836_islande__L0-R0.mpo | add_to_timeline name=20170313-112836_islande__L0-R0.mpo | type key=ClipStartTime text=00:00:10:00; montage different
- `a3`: plan: executor[timeline]: trim the video (clip_time) | add_processor name=Placer clip=Les 50 ans de la station du Corbier en Savoie.mp4 | set_value key=PlaceX value=-5000 processor=Placer | set_value key=PlaceY value=5000 processor=Placer
- `k2`: montage different

## Qwen3-VL-2B-Instruct + LoRA, Q8_0 GGUF: steps and questions not as expected

- `f3`: plan: select_clip name=Les 50 ans de la station du Corbier en Savoie.mp4 line=V1 | type key=ClipFadeIn text=00:00:01:00; montage different
- `i0`: plan: add_processor name=HueSaturation clip=Les 50 ans de la station du Corbier en Savoie.mp4 | set_value key=Saturation value=-500 processor=HueSaturation; montage different
- `t3`: plan: build_3d_model name=Lake texture cube add_to_timeline=false | object shape=cube size=1,1,1 position=0,0,0 texture=Ice; montage different
- `h1`: plan: executor[shapes]: draw a yellow star on the left of the image; add the 2D text "Bienvenue" in white at the top; on a new line above everything (shapes_2d); montage different
- `h3`: plan: executor[shapes]: add a text "Bienvenue" to the end of the clip (shapes_2d)
- `h4`: plan: executor[shapes]: change the text "Bienvenue" to red at the end of the clip (shapes_2d)
- `a3`: plan: add_processor name=Placer clip=Les 50 ans de la station du Corbier en Savoie.mp4 | set_value key=PlaceX value=-5000 processor=Placer | set_value key=PlaceY value=5000 processor=Placer
- `k2`: montage different
- `help:q06`: plan: answer: How do I create a fade-in effect on a clip?

## Qwen3-VL-2B-Instruct + LoRA, Q4_K_M GGUF: steps and questions not as expected

- `f1`: plan: save_project; montage different
- `f3`: plan: select_clip name=Les 50 ans de la station du Corbier en Savoie.mp4 line=V1 | type key=ClipFadeIn text=00:00:01:00; montage different
- `i0`: plan: add_processor name=HueSaturation clip=Les 50 ans de la station du Corbier en Savoie.mp4 | set_value key=Saturation value=-1000 processor=HueSaturation; montage different
- `t3`: plan: build_3d_model name=Lake Cube add_to_timeline=false | object shape=cube size=5.5,1.6,0.3 position=0,0.5,-0.15 texture=Ice | object shape=text text=Lege das Video des Sees als Textur auf den Würfel thickness=0.2 position=0,0.5,0 texture=Ice; montage different
- `h1`: plan: executor[shapes]: draw a yellow star on the left of the image; add 2D text "Bienvenue" in white at the top, on a new line above everything (shapes_2d); montage different
- `h2`: plan: animate_shapes clip=welcome shape=Stern at=start x=0.20 y=0.50 | animate_shapes clip=welcome shape=Stern at=middle x=0.40 y=0.50 | animate_shapes clip=welcome shape=Stern at=end x=0.60 y=0.50
- `h3`: plan: animate_shapes clip=welcome shape=2 at=end depth=0.0
- `a1`: plan: edit_3d_clip clip=3Denlive logo rotate=360 axis=x | executor[model3d,controls]: a change of the place of the 3D object in the image (left, right, up, down) (in the task: move the 3D logo in the clip to make a jump during the clip) (other)
- `a3`: plan: add_processor name=Placer clip=Les 50 ans de la station du Corbier en Savoie.mp4 | set_value key=PlaceX value=-5000 processor=Placer | set_value key=PlaceY value=5000 processor=Placer
- `k2`: plan: add_media layout=2d path=~/Photos/GirlJump.jpg | select_line line=V2 | add_line kind=video | select_line line=V3 | add_to_timeline name=GirlJump.jpg | add_processor name=Chromakey clip=GirlJump.jpg | executor[medias,files]: use Chromakey (add_media); montage different
- `help:q19`: plan: answer: How do I store the project?

## Qwen3-VL-2B-Instruct, Q4_K_M GGUF (no adapter): steps and questions not as expected

- `f1`: plan: save_project; montage different
- `f3`: plan: select_clip name=Les 50 ans de la station du Corbier en Savoie.mp4 line=V1 | type key=ClipFadeIn text=00:00:01:00; montage different
- `f5`: plan: build_3d_model name=Le Corbier add_to_timeline=false | object shape=text text=Le Corbier thickness=0.2 position=0,0,0 | add_to_timeline name=Le Corbier | type key=ClipStartTime text=00:00:12:00 | add_to_timeline name=Les 50 ans de la station du Corbier en Savoie.mp4; montage different
- `i0`: plan: add_processor name=HueSaturation clip=Les 50 ans de la station du Corbier en Savoie.mp4 | set_value key=Saturation value=-500 processor=HueSaturation; montage different
- `i1`: plan: executor[render]: make the video brighter (render); montage different
- `s1`: plan: add_media layout=sound path=~/Music/Inspired.mp3 | add_to_timeline name=Inspired.mp3
- `d2`: montage different
- `t3`: plan: build_3d_model name=Lake Cube add_to_timeline=false | object shape=cube size=5.5,1.6,0.3 position=0,0.5,-0.15 texture=White marble | object shape=text text=Lege das Video des Sees als Textur auf den Würfel thickness=0.2 position=0,0.5,0 texture=White marble; montage different
- `h1`: plan: executor[shapes]: draw a yellow star on the left of the image; add 2D text "Bienvenue" in white at the top, on a new line above everything (shapes_2d); montage different
- `h2`: plan: executor[timeline]: move the 2D shape called Stern from left to right across the clip's volume (move_clip)
- `h3`: plan: add_to_timeline name=welcome | type key=ClipStartTime text=00:00:17:00; montage different
- `a3`: plan: add_processor name=Placer clip=Les 50 ans de la station du Corbier en Savoie.mp4 | set_value key=PlaceX value=-5000 processor=Placer | set_value key=PlaceY value=5000 processor=Placer
- `help:q19`: plan: answer: How do I store the project?
- `help:d07`: plan: answer: Where is the Vacances2024 project?

## Qwen3.5-2B, Q4_K_M GGUF: steps and questions not as expected

- `f2`: plan: add_media layout=2d path=~/Videos/Les 50 ans de la station du Corbier en Savoie.mp4 | add_to_timeline name=Les 50 ans de la station du Corbier en Savoie.mp4 | type key=ClipStartTime text=00:00:50:00; montage different
- `f5`: plan: add_to_timeline name=Les 50 ans de la station du Corbier en Savoie.mp4 | executor[timeline]: move the 3D title to the line after the video (move_clip); montage different
- `f6`: plan: build_3d_model name=Hello World add_to_timeline=false | object shape=text text=Hello World thickness=0.2 position=0,0,0 | edit_3d_clip clip=Le Corbier rotate=360 axis=y; montage different
- `i0`: plan: add_processor name=HueSaturation clip=Les 50 ans de la station du Corbier en Savoie.mp4 | set_value key=Saturation value=-500 processor=HueSaturation | add_color_clip color=Brown; montage different
- `c3`: plan: add_processor name=HueSaturation clip=Surf.jpg | set_value key=Saturation value=-200 processor=HueSaturation | add_processor name=Vibrance clip=Surf.jpg | simulate clip=Surf.jpg processor=Vibrance setting=Vibrance_intensity tag=intensity measure=saturation base=0.0 step=-25.0 target=-0.06 min=-200.0 max=200.0; montage different
- `s1`: plan: add_media layout=sound path=~/Music/Inspired.mp3 | add_to_timeline name=Inspired.mp3
- `s4`: plan: select_clip name=Inspired.mp3 line=A1 | set_value key=Gain value=0 processor=Volume; montage different
- `p5`: plan: add_media layout=anaglyph path=~/Photos/ClownX.jpg | add_to_timeline name=ClownX.jpg
- `p6`: plan: add_media layout=anaglyph path=MPO ~/Photos/20170313-112836_islande__L0-R0.mpo | add_to_timeline name=20170313-112836_islande__L0-R0.mpo | type key=ClipStartTime text=00:00:05:00; montage different
- `d2`: montage different
- `d4b`: plan: add_to_timeline name=20240111_103226.jpg; montage different
- `t1`: montage different
- `t3`: plan: build_3d_model name=CubeSees add_to_timeline=false | object shape=cube size=1,1,1 position=0,0,0 texture=Ice; montage different
- `t5`: plan: build_3d_model name=Cubo somersault add_to_timeline=false | object shape=cube size=1,1,1 position=0,0,0 | object shape=cube size=1,1,1 position=0,0,0 | object shape=cube size=1,1,1 position=0,0,0 | object shape=cube size=1,1,1 position=0,0,0 | object shape=cube; montage different
- `h1`: plan: executor[shapes]: create a yellow star on the left of the image; add a white 2D text "Bienvenue" at the top; add a white 2D text "Bienvenue" on a new line above everything (shapes_2d); montage different
- `h2`: plan: animate_shapes clip=welcome shape=star at=end x=0.9 y=0.50 | animate_shapes clip=welcome shape=text at=start x=0.50 y=0.15 | animate_shapes clip=welcome shape=text at=end x=0.50 y=0.15
- `h3`: plan: animate_shapes clip=welcome shape=1 at=start depth=0.0 | animate_shapes clip=welcome shape=2 at=end depth=0.0
- `h4`: plan: executor[shapes]: change the text Bienvenue to red (shapes_2d)
- `a2`: plan: executor[model3d]: move the 3D clip at 0 s (edit_3d) | select_clip name=Le Corbier line=V2 | type key=ClipStartTime text=00:00:01:00; montage different
- `k3`: plan: select_clip name=ClownX.jpg line=V1 | click key=MoveClipUp | type key=ClipStartTime text=00:00:04:00 | type key=ClipFadeIn text=00:00:01:00 | select_clip name=ClownX.jpg line=V2 | type key=ClipDuration text=00:00:01:00; montage different
- `help:q18`: plan: answer: How do I recapture the image?
