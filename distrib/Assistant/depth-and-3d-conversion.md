# Depth maps and 2D to 3D conversion

## Convert a 2D photo or video to 3D

1. Add the file as 2D (layout `2d`), put it in the time lines, select its clip.
2. Add processor `Depthmap` (Stereo folder).
3. Application proposes AI depth map (Depth Anything V2):
   - Small: Apache-2.0. Large: better, non-commercial.
   - Shows GPU / CPU, download size the first time.
   - Progress window; a video can be interrupted and resumed.
   - A video: only the part shown by the clip (a shortened clip: its duration only), see
     [part of a video](#depth-map-of-a-part-of-a-video-clip-made-longer-missing-part).
4. Maps saved next to the media (`<name>_3eDepthMap.png` / `.mp4`), reused.
5. `Depthmap` settings:
   - depth (parallax), position (screen plane)
   - M: depth map mixed over the image (to check it)
   - "Show the depth map", "Show the holes"
- Stereo media whose depth must change: `DepthmapStereo` (one map per view; "Recolorize" for an anaglyph).
- One view later than the other after the conversion (Pulfrich relief of a sideways motion, out of sync views):
  `ViewTimeShift` on the same clip, applied after the conversion, see [time shift](processors-stereo.md#viewtimeshift).

## Depth map of a part of a video: clip made longer, missing part

- Video clip with `Depthmap` / `DepthmapStereo`: depth computed only for the part the clip shows (a shortened clip:
  its duration; other clips of the same video with a depth effect: their parts too).
- Clip made longer than its depth map (`ClipDuration`, `ClipEndTime`, `ClipShift`, trim, slower `Speed`):
  - question "compute the missing part now?" → default "Compute the missing part" (answered by the application);
  - "Later": the part without depth map is not converted; not asked again unless the clip grows again.
- Status right of "Compute the depth map..." (violet): "Computed for P % of the clip" + button "Compute the missing
  part" (key `DepthResume`): same model, frames done kept (also after "Interrupt").
- Project opened with clips not covered: the same question.
- Related: [clip times](editing-basics.md#clip-times-start-end-duration-shift),
  [flows of the effects](operation-flows.md#flows-of-the-effects).

## Hole filling

- Depth move → holes behind near objects.
- Button "Hole filling: interpolation / AI..." (both processors), per mode (work, full screen, rendering):
  - interpolation: fast
  - AI precomputed: inpainting in the background (progress window bottom right, violet text on the monitor ruler)
  - AI at the rendering
- "Recompute the disocclusion": compute again.

## 2D → 3D scenes

- `Scene3D`: each image of a 2D photo / video → 3D scene (AI: Flash3D default, Depth Pro, or depth map).
- Rendered by two cameras:
  - B: spacing of the eyes
  - P: screen plane
  - view moved with the mouse in the small view; key frames = camera moves
- "Smart filling": fills what is seen behind objects (iw3 light, LaMa, SDXL creative = slow).
- "Compute the 3D scenes": compute them.

## Stereo alignment

- `StereoAligner`: always on every clip.
- Settings: horizontal offset (= depth of the screen plane), vertical offset, rotation, zoom of one view, keystone.
- Check: edges display of the monitor (`EdgesOff`).
