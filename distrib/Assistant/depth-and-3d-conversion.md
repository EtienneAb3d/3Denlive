# Depth maps and 2D to 3D conversion

## Convert a 2D photo or video to 3D

1. Add the file as a 2D media (layout `2d`), put it in the time lines, select its clip.
2. Add the `Depthmap` processor (Stereo folder of the library).
3. The application proposes to compute the depth map with AI (Depth Anything V2): a window with the model
   (Small: free licence Apache-2.0; Large: better, non-commercial licence), where it runs (GPU / CPU) and the
   download size the first time. A progress window follows; for a video it can be interrupted and resumed.
4. The maps are saved next to the media (`<name>_3eDepthMap.png` / `.mp4`) and reused.
5. Settings of `Depthmap`: depth (parallax) and its position (screen plane), M (mixes the depth map over the
   image, to check it), "Show the depth map", "Show the holes".

A stereo media whose depth must change uses `DepthmapStereo` (one depth map per view; "Recolorize" rebuilds the
colors of an anaglyph).

## Hole filling

Moving pixels in depth leaves holes behind the near objects. The button "Hole filling: interpolation / AI..." of
both processors chooses, per mode (work, full screen, final rendering): interpolation (fast), AI precomputed
(an inpainting model fills the holes in the background; progress window at the bottom right, violet progress on
the monitor ruler), or AI at the rendering. "Recompute the disocclusion" computes them again.

## 2D → 3D scenes

`Scene3D` turns each image of a 2D photo / video into a 3D scene (AI: Flash3D by default, Depth Pro, or a depth
map), and renders it with two cameras: B (spacing of the eyes), P (screen plane), the view can be moved with the
mouse in the small view of the panel, with key frames (camera moves). "Smart filling" fills what the cameras see
behind the objects (iw3 light, LaMa, or SDXL creative, slow). "Compute the 3D scenes" computes them.

## Stereo alignment

`StereoAligner` (always on every clip): horizontal offset (the depth of the screen plane), vertical offset,
rotation, zoom of one view, keystone. The edges display of the monitor (`EdgesOff`) helps to check the
alignment.
