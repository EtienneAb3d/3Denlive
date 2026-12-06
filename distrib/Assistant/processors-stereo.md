# Recipes of the stereo processors

Common steps ([Working in the panel of a processor](processors.md#working-in-the-panel-of-a-processor); animated settings: [key frames](processors.md#settings-and-key-frames)): `select_clip`, `add_processor` NAME, look;
open the processor by its title when its settings are not listed; `set_value` takes the value of the slider.

## StereoAligner — align the left and right views (on every clip)

Present on every clip (no `add_processor`): `select_clip`, then look for its sliders.

| Slider | Help key | Scale | Effect |
| --- | --- | --- | --- |
| X | `AlignX` | -3000..3000, shift x 10000 of the width (100 = 1 %) | Horizontal shift between the views: the depth of the whole image (where the screen plane is). |
| Y | `AlignY` | -3000..3000 | Vertical shift between the views (to correct, should be 0 on a good pair). |
| W / H | `AlignW` / `AlignH` | -3000..3000, size difference x 10000 | Width / height difference of the views (zoom of one view). |
| R | `AlignR` | -1000..1000 | Rotation difference of the views. |

- **Push the image behind the screen / bring it forward** ([depth and parallax](stereoscopy.md#depth--parallax)): `set_value` X, small steps (±50 to ±300), look at the
  monitor; the sign depends on the pair: try, then correct.
- **Correct a vertical misalignment**: `set_value` Y until the edges match (the edges display of the monitor, key
  `EdgesOff`, helps).
- **Automatic alignment**: `set_time` on a representative image, `click` the button of key `AutoAlign`
  ("Automatic alignment"): it computes X, Y, W, H, R on the current image.
- **Hide the empty borders made by the alignment**: check the secure crop boxes (keys `SecureCropLeft`,
  `SecureCropRight`, `SecureCropTop`, `SecureCropBottom`), and `SecureResize` to zoom the cropped image back to
  the frame; `ShowSecureCropBox` shows the box on the monitor.
- **Animated alignment** (the camera drifts): set the values at several times ([key frames](processors.md#settings-and-key-frames)).

## ColorAdapter — reduce the ghosting of the anaglyphs

`add_processor` `ColorAdapter`.

| Slider | Help key | Scale | Effect |
| --- | --- | --- | --- |
| Q of "Adapt reds" | `AdaptRed` | 0..5000 | Strength of the adaptation of the reds. |
| Q of "Adapt cyans" | `AdaptCyan` | 0..5000 | Strength of the adaptation of the cyans. |

- **Less ghosting with red / cyan glasses**: raise both progressively (500, 1000, 2000...) while the monitor is
  in an anaglyph mode (key `Glasses`); stop when the bright reds and cyans no longer show double.

## Depthmap — convert a 2D photo / video to 3D

`add_processor` `Depthmap` on the clip of a 2D media. Look: the application proposes to compute the depth map with
AI (a window: the model, where it runs, the size of the download): tell the user, and start it only when the user
asked for the conversion. Later, `click` the button of key `DepthConvert` ("Compute the depth map...") to compute it
again, `DepthResume` ("Resume the computation") to finish an interrupted video.

| Control | Help key | Scale | Effect |
| --- | --- | --- | --- |
| Z slider | `DepthZ` | -10000..10000 | Depth intensity: 0 = flat; further from 0 = stronger relief (the sign chooses front / behind). |
| X slider | `DepthX` | -10000..10000 | Position of the backgrounds (the screen plane). |
| P slider | `DepthP` | -10000..10000 | Perspective: shift growing with the distance to the center. |
| M slider | `DepthM` | 0..100 | Mix of the depth map over the image (to check it): 0 = image, 100 = the depth map. |
| "Show the depth map" | `DepthShow` | checkbox | The depth map on the monitor instead of the result (not rendered). |
| "Show the holes" | `DepthShowHoles` | checkbox | The holes of the conversion left transparent (to check them). |
| "Black is front" | `BlackIsFront` | checkbox | For a depth map whose dark areas are near (unchecked for the computed maps). |
| "Hole filling: interpolation / AI..." | | button | Opens the panel of the hole filling: per mode, interpolation (fast) or AI (precomputed). Look and fill it. |

- **More / less relief**: `set_value` Z further from / nearer to 0.
- **Push the scene behind the screen**: `set_value` X.
- **Better filled holes (AI)**: `click` "Hole filling...", look, choose the AI precomputation for the modes asked,
  validate; the precomputation runs in its own window.

## DepthmapStereo — change the depth of a stereo pair

`add_processor` `DepthmapStereo` (a stereo media). Same controls as Depthmap (Z, X, P, M, Show the depth map, Show
the holes, Black is front, hole filling), plus:

- "Depth map" combo: the depth map used, a media of the media list, or "(computed)" (computed by AI).
- "Recolorize" (key `DepthRecolor`): an imported anaglyph gets back its colors (each view takes the color layers
  it lacks from the other view).
- "Fill the holes with the recolorization" (key `DepthRecolorFill`): the anaglyph kept as it is, its holes filled
  from the recolorized views.

- **Restore the colors of an imported anaglyph**: `add_processor` `DepthmapStereo`, compute the depth maps when
  proposed, `check` "Recolorize".

## Scene3D — 2D to 3D scene (and SceneCamera of the 3D scene medias)

`add_processor` `Scene3D` (an image or a video of a file). Look: the computation of the 3D scenes is proposed
(model and time: ask the user). Button `SceneConvert` ("Compute the 3D scenes") computes them later.

| Control | Help key | Effect |
| --- | --- | --- |
| B slider | `SceneBase` | Spacing of the two cameras: larger = stronger depth. |
| P slider | `SceneScreen` | Distance of the screen plane: nearer objects come out of the screen. |
| S slider | `SceneBlur` | Smoothing of the depth (fewer abrupt breaks). |
| C slider | `SceneCos` | Threshold cutting the stretched triangles (holes filled by the smart filling). |
| "Depth" | `SceneDepth` | The depth in gray instead of the colors (to check). |
| "Interpolation" | `SceneInterp` | Mesh of the points (checked) or the Gaussians. |
| "Thresholding" | `SceneCut` | Shows the holes of the threshold. |
| "Smart filling" | `SceneSmartFill` | Fills what the cameras see behind the objects. |
| "L/R carry-over", "F/F+1 carry-over" | `ScenePairCarry`, `ScenePrevCarry` | Same filling in both eyes / from image to image. |
| "Model:", "Hole filling:" combos | | Scene model (Flash3D, Depth Pro, depth map) and filling model (iw3, LaMa, SDXL). |
| "Fill this view" | `SceneFillNow` | SDXL filling of the image of the monitor (slow, about 40 s per eye). |
| "Viewpoint of the image" | `SceneReset` | The cameras back to the viewpoint of the photo. |

- **Stronger / weaker 3D**: `set_value` B. **Objects out of the screen**: lower P.
- **Camera move**: the small view of the panel is dragged with the mouse (not a gesture of the assistant): ask
  the user to drag it at two times ([key frames](processors.md#settings-and-key-frames)), or set B / P at several times.
