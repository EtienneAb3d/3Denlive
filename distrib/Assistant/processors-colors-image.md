# Recipes of the colors and image processors

- Common steps: [Working in the panel of a processor](processors.md#working-in-the-panel-of-a-processor).
- Animated settings: [key frames](processors.md#settings-and-key-frames).
- `select_clip`, `add_processor` NAME, look; title click if settings not listed.
- `set_value` = slider value. Combos: `select` (items in the user's language).
- Moderate values first, look at the monitor, adjust.

## BrightnessContrast — brightness, contrast, gamma

| Slider | Key | Scale | Effect |
| --- | --- | --- | --- |
| B | `Brightness` | -10000..10000 (x 10000) | +1000 a bit brighter, +3000 much; negative darker |
| C | `Contrast` | -10000..10000 (x 1000) | +500 a bit more; negative less |
| G | `Gamma` | -10000..10000 | mid-tones only |
| T | `SmoothContrast` | -10000..10000 | S curve, no clipping |

- "Apply to": L / R (views; both default), R G B C M Y (layers).
- Brighter / darker: B. More punch: C or T. Faces lighter, sky kept: G.
- One view darker than the other: uncheck the other view, then B.

## HueSaturation — hue, saturation, brightness, of all the colors or one

| Slider | Key | Scale | Effect |
| --- | --- | --- | --- |
| H | `Hue` | -18000..18000 (degrees x 100) | hue shift |
| S | `Saturation` | -10000..10000 | -10000 = black and white; +1000 = twice as saturated |
| B | `HSBrightness` | -10000..10000 | brightness |
| T | `Threshold` | -10000..20000 | with a color: pixels changed |
| R | `Range` | 0..36000 (default 3000) | with a color: hue range |

- "Apply to" L / R + color buttons R G B C M Y.
- Black and white: S -10000. More vivid: S +300..+800. One color (bluer sky): choose it, then H / S.

## Curves — tone curves and presets

| Setting | Key | Scale | Effect |
| --- | --- | --- | --- |
| Preset (combo) | `Curves_preset` | None, Vintage, Cross process, Color negative, Negative, Darker, Lighter, Increase contrast, Linear / Medium / Strong contrast... | ffmpeg curves |
| Intensity | `Curves_amount` | 0..100 % | mix with the image |
| Shadows / Midtones / Highlights | `Curves_shadows`... | -100..100 | dark / middle / light tones |

- Vintage: preset Vintage, intensity 60..100. Negative: preset Negative. Lift shadows: +20..+40.

## ColorTemperature — warmer or cooler

| Setting | Scale | Effect |
| --- | --- | --- |
| `ColorTemperature_kelvin` | 1000..15000 K (6500 = unchanged) | below: warmer (orange); above: cooler (blue) |
| `ColorTemperature_tint` | -100..100 | negative greener, positive magenta |
| Keep the lightness (combo) | Yes / No | colors only |

- Warmer (sunset): 4500..5500. Cooler: 8000..10000. Green cast: tint +10..+30.

## ColorBalance — colors of the shadows, midtones, highlights

- 9 sliders R / G / B under "Shadows", "Midtones", "Highlights": -100..100 (right adds, left removes).
- "Keep the lightness".
- Teal and orange: shadows B +20, R -10; highlights R +20, B -10.
- Blue cast in shadows: shadows B -10..-30.

## Vibrance — saturation of the dull colors

- `Vibrance_intensity`: -200..200 %.
- Positive: dull colors livened (skin kept). Negative: vivid ones muted.

## HdrCompression — HDR video to SDR

- Contrast: 50..200 (default 90).
- Middle: 50..4000 nits (default 715; higher = darker).
- White: 203..10000 nits (default 1000; lower = brighter, highlights burnt).
- Graphs of source and result in the panel.
- Only HDR sources (HLG / PQ) or images brighter than white.
- HDR video too dark: middle 400..600 or white 600..800.

## LensCorrection — lens distortion

- `LensK1`: main barrel / pincushion. `LensK2`: borders.
- `LensCX`, `LensCY`: center (5000 = middle).
- "Left/right difference": same between views (`LensK1LR`...).
- Curved lines (barrel, GoPro): K1 step by step, sign by trial.

## Sharpen — sharper details

- `Sharpen_amount`: 0..500 %. `Sharpen_radius`: 3..100 (= 0.3..10 px). `Sharpen_threshold`: 0..200 (noise left
  out).
- A bit sharper: amount 50..100, radius 10. Contours: radius 20..30. Noisy: threshold 20..50.

## Smoothing — smooth skin and flat areas, edges kept

- `Smoothing_radius` 1..50, `Smoothing_smooth` 1..100, `Smoothing_mix` 0..100 %.
- Natural skin: radius 8, smoothness 30..40, mix 60..80.

## Vignette — darkened edges

- `Vignette_angle`: strength 0..90 (0 = none).
- `Vignette_x`, `Vignette_y`: center -100..100. Shape: Circle / Frame.
- Light: 30..40. Strong: 60..70.

## Grain — film grain

- `Grain_strength` 0..100 %, `Grain_size` 10..50 (= 1..5 px), `Grain_parallax` -200..200 (depth).
- Mono / Color; new grain each image Yes / No.
- Film look: strength 15..30, size 15, mono, animated.

## Pixelize — hide a face or a license plate

- `Pixelize_blockSize`: 2..200 px.
- `Pixelize_x`, `Pixelize_y`: center -100..100. `Pixelize_w`, `Pixelize_h`: 1..100 % of the image.
- `Pixelize_parallax`: depth. Shape: Rect / Ellipse.
- Hide a face: Ellipse, X / Y on the face, W / H 15..30, block 20..40.
  - Face moving: X / Y at several times ([key frames](processors.md#settings-and-key-frames)).
- Whole image: W and H 100.
