# Stereoscopy: the principles of 3D editing

- Every image = **left view** + **right view** (one per eye).
- Seen with anaglyph glasses, side by side, 3D screen or headset.
- 2D media = same image for both eyes = flat, on the screen plane, until a processor gives it depth.

## Depth = parallax

- **Parallax** = horizontal shift of a point between left and right view.
- Zero parallax = on the **screen plane** (frame of the image).
- Point shifted left in the right view → **in front of the screen** (out, toward the viewer).
- Shifted the other way → **behind the screen** (farther).
- More parallax = farther from the screen plane. Too much hurts the eyes: small steps.
- User words → meaning:
  - "come forward", "toward the viewer", "out of the screen", "come closer", "pop out" = more depth in front.
  - "go back", "farther", "behind the screen", "go in" = the opposite.
  - These words = **never** a rotation, the spin (turntable), a move in the image, or the size.

## How each kind of element gets its depth

| Element | Depth by | Gesture / recipe |
| --- | --- | --- |
| 3D model in a montage | its camera nearer, screen plane kept → objects out of the screen, bigger | `edit_3d_clip clip=<media> at=middle forward=0.3` ([recipe](recipes.md#make-a-3d-object-turn)) |
| Stereo photo / video, whole | X of StereoAligner (shifts one view) | [StereoAligner](processors-stereo.md#stereoaligner) |
| 2D photo / video | depth map: Depthmap (Z = relief, X = screen plane) | [Depthmap](processors-stereo.md#depthmap) |
| Stereo photo / video, relief | DepthmapStereo | [DepthmapStereo](processors-stereo.md#depthmapstereo) |
| Shapes, texts | depth of each shape (L / R parallax), shapes editor | [Shapes clips](3d-models-and-shapes.md#shapes-clips) |

## Rules for changing the depth (key frames, keep the spin, check on the monitor)

- Keep what is not asked: a 3D model that turns keeps its spin (do not set it again).
- Forward then back over a clip = [key frames](processors.md#settings-and-key-frames):
  - key at start and at end with the values of now
  - the change at a key in the middle
- Check: [measure and undo](assistant-actions.md#check-a-change).
  - `measure`: parallax → in front of / behind the screen.
  - capture `monitor`: anaglyph fringes grow with the parallax; fringes of front objects opposite to the
    background = out of the screen.
- Unknown element: first `describe name=<media>` (settings, clips, processors, keys).
