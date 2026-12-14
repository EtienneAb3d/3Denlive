# Recipes of the stereo processors

- Common steps: [Working in the panel of a processor](processors.md#working-in-the-panel-of-a-processor).
- Animated settings: [key frames](processors.md#settings-and-key-frames).
- `select_clip`, `add_processor` NAME, look; title click if settings not listed; `set_value` = slider value.

## StereoAligner — align the left and right views (on every clip)

- On every clip (no `add_processor`): `select_clip`, then its sliders.

| Slider | Key | Scale | Effect |
| --- | --- | --- | --- |
| X | `AlignX` | -3000..3000 (x 10000 of the width: 100 = 1 %) | horizontal shift = depth of the whole image (screen plane) |
| Y | `AlignY` | -3000..3000 | vertical shift (0 on a good pair) |
| W / H | `AlignW` / `AlignH` | -3000..3000 | size difference of the views |
| R | `AlignR` | -1000..1000 | rotation difference |

- Image behind / in front of the screen ([parallax](stereoscopy.md#depth--parallax)): X, small steps ±50..±300,
  look; sign depends on the pair (try, correct).
- Vertical misalignment: Y until edges match (edges display `EdgesOff`).
- Automatic alignment: `set_time` on a good image, `click key=AutoAlign` (computes X, Y, W, H, R).
- Empty borders: secure crop checkboxes `SecureCropLeft`, `SecureCropRight`, `SecureCropTop`, `SecureCropBottom`;
  `SecureResize` zooms back to the frame; `ShowSecureCropBox` shows the box.
- Drifting camera: values at several times ([key frames](processors.md#settings-and-key-frames)).

## ColorAdapter — reduce the ghosting of the anaglyphs

- `add_processor name=ColorAdapter`.

| Slider | Key | Scale | Effect |
| --- | --- | --- | --- |
| Q of "Adapt reds" | `AdaptRed` | 0..5000 | reds adaptation |
| Q of "Adapt cyans" | `AdaptCyan` | 0..5000 | cyans adaptation |

- Less ghosting (red / cyan glasses): monitor in anaglyph (`Glasses`), raise both (500, 1000, 2000...) until bright
  reds / cyans no longer double.

## Depthmap — convert a 2D photo / video to 3D

- `add_processor name=Depthmap` on a 2D media clip.
- AI depth map proposed (window: model, GPU / CPU, download): start only if the user asked the conversion.
- A video: depth of the part shown by the clip only (a shortened clip: its duration).
- `DepthConvert`: compute again. `DepthResume` ("Compute the missing part", shown with "Computed for P % of the
  clip"): the frames of the clip without depth (interrupted, clip made longer):
  [part of a video](depth-and-3d-conversion.md#depth-map-of-a-part-of-a-video-clip-made-longer-missing-part).

| Control | Key | Scale | Effect |
| --- | --- | --- | --- |
| Z | `DepthZ` | -10000..10000 | relief: 0 flat; farther from 0 = stronger; sign = front / behind; a new Depthmap starts at 808 (the conversion is visible at once) |
| X | `DepthX` | -10000..10000 | backgrounds position (screen plane) |
| P | `DepthP` | -10000..10000 | perspective |
| M | `DepthM` | 0..100 | depth map mixed over the image (check) |
| "Show the depth map" | `DepthShow` | checkbox | map on the monitor (not rendered) |
| "Show the holes" | `DepthShowHoles` | checkbox | holes transparent (check) |
| "Black is front" | `BlackIsFront` | checkbox | dark = near (unchecked for computed maps) |
| "Hole filling: interpolation / AI..." | | button | per mode: interpolation or AI precomputed |

- More / less relief: Z farther from / nearer to 0.
- Scene behind the screen: X.
- AI holes: click "Hole filling...", look, choose AI precomputation, validate (own progress window).

## DepthmapStereo — change the depth of a stereo pair

- `add_processor name=DepthmapStereo` (stereo media).
- Same controls as Depthmap (Z, X, P, M, show map, show holes, black is front, hole filling), plus:
  - "Depth map" combo: a media of the list, or "(computed)" (AI)
  - "Recolorize" (`DepthRecolor`): imported anaglyph gets its colors back
  - "Fill the holes with the recolorization" (`DepthRecolorFill`): anaglyph kept, holes filled from recolorized
    views
- Colors of an imported anaglyph: `add_processor name=DepthmapStereo`, compute the maps when proposed, `check`
  "Recolorize".

## Scene3D — 2D to 3D scene (and SceneCamera of the 3D scene medias)

- `add_processor name=Scene3D` (image or video of a file).
- 3D scenes computation proposed (model, time: ask the user). Later: `SceneConvert`.

| Control | Key | Effect |
| --- | --- | --- |
| B | `SceneBase` | camera spacing: larger = more depth |
| P | `SceneScreen` | screen plane distance: lower = objects out of the screen |
| S | `SceneBlur` | depth smoothing |
| C | `SceneCos` | threshold cutting stretched triangles |
| "Depth" | `SceneDepth` | depth in gray (check) |
| "Interpolation" | `SceneInterp` | mesh (checked) or Gaussians |
| "Thresholding" | `SceneCut` | shows the threshold holes |
| "Smart filling" | `SceneSmartFill` | fills what is behind objects |
| "L/R carry-over", "F/F+1 carry-over" | `ScenePairCarry`, `ScenePrevCarry` | same filling both eyes / image to image |
| "Model:", "Hole filling:" combos | | Flash3D, Depth Pro, depth map / iw3, LaMa, SDXL |
| "Fill this view" | `SceneFillNow` | SDXL on the monitor image (~40 s per eye) |
| "Viewpoint of the image" | `SceneReset` | cameras back to the photo viewpoint |

- Stronger / weaker 3D: B. Objects out of the screen: lower P.
- Camera move: small view dragged with the mouse (not an assistant gesture): ask the user, or B / P at several
  times ([key frames](processors.md#settings-and-key-frames)).
