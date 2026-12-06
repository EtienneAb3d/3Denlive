# Stereoscopy: the principles of 3D editing

Everything in 3Denlive is stereoscopic: every image has a **left view** and a **right view**, seen by each eye
(with anaglyph glasses, side by side, on a 3D screen or a headset). A 2D media is shown the same to both eyes
(flat, on the screen plane) until a processor gives it depth.

## Depth = parallax

- The **parallax** is the horizontal shift of a point between the left and the right view.
- **Zero parallax**: the point is on the **screen plane** (the frame of the image).
- The point appears **in front of the screen** (out of the screen, toward the viewer) when it is shifted to the
  left in the right view. It appears **behind the screen** (inside, farther) when it is shifted the other way.
- The more parallax, the farther from the screen plane. Too much hurts the eyes: change it in small steps.

So "come forward", "toward the viewer", "out of the screen", "come closer", "pop out" mean **more depth in
front of the screen**. "Go back", "farther", "behind the screen", "go in" mean the opposite. These words are
**never** a rotation, the spin (turntable) or a move in the image. They are not the size either, though a thing
coming closer also looks bigger.

## How each kind of element gets its depth

| Element | Depth by | Gesture / recipe |
| --- | --- | --- |
| 3D model in a montage | Its camera: nearer to the objects, the screen plane at the same distance, so the objects come out of the screen and grow. | `edit_3d_clip clip=<media> at=middle forward=0.3` ([Bring a 3D object forward](recipes.md#make-a-3d-object-turn)) |
| Whole photo / video (stereo) | X of the StereoAligner: shifts one view, so the whole image moves in depth. | [StereoAligner](processors-stereo.md#stereoaligner) |
| 2D photo / video | A depth map: Depthmap (Z = relief, X = screen plane). | [Depthmap](processors-stereo.md#depthmap) |
| Stereo photo / video | DepthmapStereo (relief from the depth maps of both views). | [DepthmapStereo](processors-stereo.md#depthmapstereo) |
| Shapes, texts | The depth of each shape (L / R parallax) in the shapes editor. | [Shapes clips](3d-models-and-shapes.md#shapes-clips) |

## Rules for changing the depth (key frames, keep the spin, check on the monitor)

- Keep what the user does not ask to change: a 3D model that already turns (spin) keeps its spin. Do not set it
  again.
- An object coming forward and going back over a clip uses **key frames** ([key frames](processors.md#settings-and-key-frames)): a key at the start and at the end with
  the values of now, then the change at the key in the middle.
- Check it: [measure and undo](assistant-actions.md#check-a-change) (`measure` gives the parallax: in front of /
  behind the screen). Look at the result on the monitor (capture `monitor`). In an anaglyph mode, the red / cyan fringes grow with
  the parallax. Fringes on the objects in front, opposite to those of the background, mean the objects are out of
  the screen.
- Before changing an element you do not know, read all its characteristics: `describe name=<media>` (its
  settings, and each of its clips with their processors and keys).
