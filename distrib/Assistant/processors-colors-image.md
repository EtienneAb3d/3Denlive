# Recipes of the colors and image processors

Common steps ([Working in the panel of a processor](processors.md#working-in-the-panel-of-a-processor); animated settings: [key frames](processors.md#settings-and-key-frames)): `select_clip`, `add_processor` NAME, look;
open the processor by its title when its settings are not listed; `set_value` takes the value of the slider; the
combos are set with `select` (their items are in the language of the user). Moderate values first, then look at
the monitor and adjust.

## BrightnessContrast — brightness, contrast, gamma

| Slider | Help key | Scale | Effect |
| --- | --- | --- | --- |
| B | `Brightness` | -10000..10000 (value x 10000) | Brightness: +1000 slightly brighter, +3000 much brighter; negative darker. |
| C | `Contrast` | -10000..10000 (value x 1000) | Contrast: +500 slightly more, negative less. |
| G | `Gamma` | -10000..10000 | Brightness of the mid-tones (shadows and highlights kept). |
| T | `SmoothContrast` | -10000..10000 | Smooth contrast (S curve, no clipping). |

"Apply to": L / R (the views changed: both by default) and the colors R G B C M Y (the layers changed).

- **Brighter / darker**: B. **More punch**: C or T. **Lighten the faces without burning the sky**: G.
- **Fix one view that is darker than the other**: apply to that view only (uncheck the other one), then B.

## HueSaturation — hue, saturation, brightness, of all the colors or one

| Slider | Help key | Scale | Effect |
| --- | --- | --- | --- |
| H | `Hue` | -18000..18000 (degrees x 100) | Hue shift. |
| S | `Saturation` | -10000..10000 | Saturation: -10000 = black and white, below 0 less colored; above 0 more (1000 = twice as saturated). |
| B | `HSBrightness` | -10000..10000 | Brightness. |
| T | `Threshold` | -10000..20000 | With a selected color: which pixels are changed. |
| R | `Range` | 0..36000 (degrees x 100, 3000 default) | With a selected color: the hue range around it. |

"Apply to" L / R and the color buttons R G B C M Y choose the views and the color changed.

- **Black and white**: S at -10000. **More vivid**: S at +300..+800. **Change one color** (the sky bluer): choose
  that color, then H / S.

## Curves — tone curves and presets

| Setting | Help key | Scale | Effect |
| --- | --- | --- | --- |
| Preset (combo) | `Curves_preset` | None, Vintage, Cross process, Color negative, Negative, Darker, Lighter, Increase contrast, Linear contrast, Medium contrast, Strong contrast... | Curves of ffmpeg. |
| Intensity | `Curves_amount` | 0..100 (%) | Mix of the result with the image. |
| Shadows / Midtones / Highlights | `Curves_shadows`... | -100..100 | Raise or lower the dark / middle / light tones. |

- **Vintage look**: preset Vintage, intensity 60..100. **Negative**: preset Negative.
- **Lift the shadows**: Shadows +20..+40.

## ColorTemperature — warmer or cooler

| Setting | Scale | Effect |
| --- | --- | --- |
| Temperature (`ColorTemperature_kelvin`) | 1000..15000 (K, 6500 unchanged) | Below 6500: warmer (orange); above: cooler (blue). |
| Tint (`ColorTemperature_tint`) | -100..100 | Negative greener, positive more magenta. |
| Keep the lightness (combo) | Yes / No | Only the colors change. |

- **Warmer (sunset)**: 4500..5500. **Cooler**: 8000..10000. **Remove a green cast**: tint +10..+30.

## ColorBalance — colors of the shadows, midtones, highlights

Nine sliders R / G / B under "Shadows", "Midtones", "Highlights" (-100..100: right adds the color, left removes it)
and "Keep the lightness".

- **Teal and orange look**: shadows B +20 and R -10, highlights R +20 and B -10.
- **Remove a blue cast in the shadows**: shadows B -10..-30.

## Vibrance — saturation of the dull colors

One slider (`Vibrance_intensity`, -200..200 %): positive livens the dull colors (skin tones kept), negative mutes
the vivid ones.

## HdrCompression — HDR video to SDR

Settings: contrast (50..200, slope of the S, default 90), middle of the S (50..4000 nits, default 715: higher =
darker), white (203..10000 nits, default 1000: lower = brighter, more highlights burnt). Graphs of the source and
of the result in its panel. Only for HDR sources (HLG / PQ) or images made brighter than white.

- **The HDR video looks too dark**: lower the middle (400..600) or the white (600..800).

## LensCorrection — lens distortion

Sliders K1 (`LensK1`, main barrel / pincushion), K2 (`LensK2`, borders), CX / CY (`LensCX`, `LensCY`, center of
the distortion, 5000 = middle), and under "Left/right difference" the same differences between the views
(`LensK1LR`...).

- **Straighten curved lines (barrel, GoPro...)**: K1 progressively, the sign by trial.

## Sharpen — sharper details

Amount (`Sharpen_amount`, 0..500 %), radius (`Sharpen_radius`, 3..100 = 0.3..10 pixels), threshold
(`Sharpen_threshold`, 0..200: noise left out).

- **A bit sharper**: amount 50..100, radius 10. **Contours**: radius 20..30. **Noisy video**: threshold 20..50.

## Smoothing — smooth skin and flat areas, edges kept

Radius (`Smoothing_radius`, 1..50), smoothness (`Smoothing_smooth`, 1..100), mix (`Smoothing_mix`, 0..100 %).

- **Natural skin smoothing**: radius 8, smoothness 30..40, mix 60..80.

## Vignette — darkened edges

Strength (`Vignette_angle`, 0..90 degrees, 0 = none), center X / Y (`Vignette_x`, `Vignette_y`, -100..100), shape
(Circle / Frame).

- **Light vignette**: strength 30..40. **Strong**: 60..70.

## Grain — film grain

Strength (`Grain_strength`, 0..100 %), size (`Grain_size`, 10..50 = 1..5 pixels), depth (`Grain_parallax`,
-200..200), grain Mono / Color, new grain at each image Yes / No.

- **Film look**: strength 15..30, size 15, mono, animated.

## Pixelize — hide a face or a license plate

Block size (`Pixelize_blockSize`, 2..200 pixels), zone center X / Y (`Pixelize_x`, `Pixelize_y`, -100..100), width
/ height (`Pixelize_w`, `Pixelize_h`, 1..100 % of the image), depth (`Pixelize_parallax`), shape (Rect / Ellipse).

- **Blur a face**: shape Ellipse, place X / Y on the face, W / H around it (15..30), block size 20..40; when the
  face moves, set X / Y at several times ([key frames](processors.md#settings-and-key-frames)).
- **Pixelate the whole image**: W and H at 100.
