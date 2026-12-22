# Glossary (English)

The words of video editing a user may write, and what they mean in 3Denlive.
- Read by the AI assistant (knowledge graph): the meaning of the words of a request, and the definitions of the answers of the help.
- One row = one meaning of its terms. A term of several meanings has several rows: the usual meaning first, then the others.
- Context: the words that make that meaning the more probable when they are in the request.
- Graph: the thing of the application this meaning is (a control, a setting, an effect, an action), or a notion `concept:<id>`; `concept:<id> > <thing>` = the notion is done by that thing. The column keeps its name "Graph" in every language.
- Editable: a row added or changed is read at the next request.

## Project and files

| Terms | Meaning | Context | Graph | Definition |
|---|---|---|---|---|
| project, project file, .3De file | the project |  | `concept:project` | The .3De file that holds the work: its medias, its time lines, their clips and effects, its montages. Saved, opened, packed as a zip. |
| new project, create a project, start a project | a new project |  | `fn:new_project` | A new empty project: Save gives it its name and its folder (by default a new folder of that name). |
| save, save the project | save the project |  | `control:SaveProject` | Writes the project file. The first time, the save window asks its name and folder. |
| record the screen, screen recording, record the application | record the screen | screen, application, window | `concept:screen_recording` | Films the main window of 3Denlive into a video (copy button of the main toolbar, Ctrl+Shift+R). Not a sound recording: 3Denlive records no microphone. |
| save as, save under another name, save a copy | save under another name |  | `fn:save_project_as` | Saves the project under another name or in another folder; the medias outside its folder may be copied with it. |
| open, open a project, reopen | open a project | project, file, .3De | `control:OpenProject` | Opens a project: the window of the projects found (most recent first), or a .3De file chosen. |
| pack, pack the project, archive the project, zip the project | pack the project |  | `concept:pack_project` | Puts the project and all its files (medias, depth maps, renderings of montages, fonts) into one zip, to move it or send it. |
| project folder, gather the files, collect the files, consolidate | the folder of the project |  | `concept:project_folder` | The folder of the .3De file. The medias are best inside it: 3Denlive proposes to copy an imported file there, and to move or copy the outside files when the folder changes. |
| import, import a file, add a file, load a file, bring in | import a file | file, video, photo, sound, folder, disk | `action:add_media` | Adds a file of the disk (video, photo, sound, 3D scene) to the media list, with its stereo layout; it is not on the time lines yet. |
| undo, cancel the last change, go back | undo the last change | change, last, mistake | `action:undo` | Undo button right of Render (Ctrl+Z, Cmd+Z on macOS): the project as it was before the last change; Redo gives it back. |
| redo | redo what was undone |  | `fn:redo` | Redo button (Shift+Ctrl+Z): gives back the change undone. |
| proxy, proxy clip, work copy | a work copy |  | `concept:proxy` | A lighter copy of a video (work resolution, 15 images per second) that 3Denlive makes by itself in the WorkCache folder for the monitor; the rendering reads the original. |
| settings, preferences, options | the settings of the application | application, language, resolution, model | `concept:settings` | The settings button of the main toolbar: language, work and rendering resolutions, SDR / HDR, the AI model of the assistant, the images prepared ahead. |
| demo, demos, demo project, example project | the demos |  | `concept:demos` | The first button of the main toolbar shows the demos page of the web site; its Project buttons download a demo project and open it. |

## Library and medias

| Terms | Meaning | Context | Graph | Definition |
|---|---|---|---|---|
| library, media list, bin, project bin, media pool | the media list |  | `concept:media_list` | The list at the top left of the window: every media of the project (files, color clips, shapes, 3D models, renderings of montages). A media there is not in the montage until it has a clip on a line. |
| media, source, footage, asset, rushes | a media |  | `concept:media` | A thing of the media list: a video, a photo, a sound, a color clip, a shapes clip, a 3D model, a 3D scene. Its clips are its placements on the time lines. |
| video, film, movie, footage, video file | a video |  | `kind:video` | A video file of the media list (mp4, mov, mkv, webm...), 2D or stereo, with its sound. |
| photo, picture, still image, still, photograph | a photo |  | `kind:image` | A still image file of the media list (jpg, png, webp, heic, avif...), 2D, or stereo (MPO, JPS, side by side, one file per eye). |
| image, picture | the picture shown |  | `concept:picture` | What a clip shows at a time, or the whole picture of the montage in the monitor; not necessarily a photo. |
| sound, audio, music, song, voice, soundtrack, audio file | a sound |  | `kind:sound` | A sound file of the media list (wav, mp3, m4a...), put on an audio line; a video carries its own sound too. |
| color clip, solid color, plain color, color background, solid | a color clip |  | `kind:color background` | A media made in 3Denlive (palette button of the media list): a plain color, a texture of two colors or a picture repeated, filling the frame. |
| background, backdrop | a background under the images | color, black, white, blue, red, green, add, put | `action:add_background` | A color clip on the lowest video line V1, under all the other clips, as long as the montage; a new line is added below when V1 holds clips. |
| 3D model, 3D object, 3D text, 3D title, 3D logo | a 3D model |  | `kind:3D model` | A media made in the 3D modeler of 3Denlive (cube button of the media list): shapes, extruded texts, objects of the library, with textures; seen in relief, it may turn. |
| shapes, drawing, vector shapes, arrow, rectangle, circle, ellipse | a shapes clip |  | `kind:shapes` | A media of vector shapes and texts drawn in 3Denlive (shapes button of the media list), each with a depth; edited in the shapes editor or on the monitor. |
| thumbnail, film strip | a thumbnail |  | `concept:thumbnail` | The small image of a media in the lists, and the strip of images drawn on the clips of the time lines. |
| properties, metadata, media panel, rename a media | the panel of a media |  | `concept:media_panel` | A click on a media of the list shows its panel: width, rotation, name, its clips in the montages, the medias it uses, its metadata (EXIF, codecs). |

## Time lines, lines and clips

| Terms | Meaning | Context | Graph | Definition |
|---|---|---|---|---|
| timeline, time lines, time line | the time lines |  | `concept:timeline` | The bottom part of the window: the lines V1, V2... (images) and A1, A2... (sounds) with their clips along the time; what they show is the montage. |
| track, line, layer | a line of the time lines |  | `concept:line` | One line of the time lines: V1, V2... hold images (V1 at the bottom, a higher line is drawn over the lower ones), A1, A2... hold sounds. |
| track, audio track | an audio track of a file | language, file, stream, multi, stems, dubbed | `concept:audio_stream` | One of the sound streams of a file (a language, a stem of a remix): chosen with the TrackMixer effect, added by itself to a clip of a file of several streams. |
| track, music track | a piece of music | music, song, soundtrack, play | `kind:sound` | A sound file (a song, a music) of the media list, put on an audio line. |
| video track, video line | a video line |  | `concept:video_line` | A line of images V1, V2...: the higher lines are drawn over the lower ones (V1 at the bottom); a video clip there carries its own sound too. |
| audio track, audio line, sound track | an audio line |  | `concept:audio_line` | A line of sounds A1, A2... below the video lines: sound files only; all the lines are mixed. |
| add a track, new track, add a line, new line, another track | add a line |  | `fn:new_line` | The add line buttons of the time lines: a new line just above the selected line of its kind (else on top); the lines are named again. |
| clip, shot | a clip |  | `concept:clip` | A placement of a media on a line of the time lines: its start, end, the part of the media it shows, its fades and its effects. One media may have several clips. |
| scene, sequence | a scene |  | `concept:scene` | A part of a film: one or several clips that follow each other. |
| playhead, time cursor, cursor, current time | the time cursor |  | `concept:time_cursor` | The pink mark of the time on the ruler of the time lines and of the monitor: the image shown, the time where a clip is cut, a key added. |
| ruler, time ruler, timeline ruler | the ruler |  | `concept:ruler` | The scale of the time above the lines and under the monitor; a click there moves the time cursor. |
| start time, beginning, starts at, start of the clip | the start of the clip on its line |  | `control:ClipStartTime` | Field Start of the clip panel: the time where the clip begins on its line; changing it moves the clip, not its content. |
| start of the montage, beginning of the montage | the start of the montage | montage, film, project, play, playback, whole | `concept:montage_start` | Time 0 of the montage: the button with two black arrows left of the clock puts the time cursor there. |
| end time, ends at, out point | the end of the clip on its line |  | `control:ClipEndTime` | Field End of the clip panel: the time where the clip ends on its line; a smaller end shortens the clip. |
| duration, length, how long, lasts | the duration of the clip |  | `control:ClipDuration` | Field Duration of the clip panel: how long the clip lasts on its line; its end follows. |
| shift, offset, slip, in point, skip the start of the media | the part of the media the clip shows |  | `control:ClipShift` | Field Shift of the clip panel: where in its media the clip starts (seconds skipped); the clip stays in place on its line and shows another part of the media. |
| linked clips, twin clips, group, grouped clips | linked clips |  | `concept:linked_clips` | Clips that move together (the two views of a stereo media of two files, a depth map clip); Unlink in the clip panel separates them. Several clips selected with Shift move together. |
| zone, time range, range, in and out, selected range | a time range |  | `concept:time_range` | A part of the time chosen with the range tool (clock icon, or Shift + drag on the ruler): the play stops at its end, the rendering may render only it, the video camera button makes a clip of it. |
| snap, snapping, magnetic | snapping |  | `concept:snap` | A clip dragged sticks to the edges of the other clips and to the time cursor when it comes near them. |
| hide a track, disable a track, deactivate a line, lock a track | deactivate a line |  | `concept:line_active` | The checkbox of the head of a line turns its images and its sound off; the sound icon chooses its sound (left video, right video, mute). 3Denlive has no lock of the lines. |
| gap, empty space, hole | a gap between clips |  | `concept:gap` | A time without clip on a line: the lines below show through, black when none. Deleting a clip leaves a gap; 3Denlive has no ripple delete: select the clips after it (tool of the time lines) and move them. |
| marker, guide, timeline marker | a marker |  | `concept:markers` | 3Denlive has no markers: a time range, the keys of an effect or the time cursor mark a time. |
| duplicate, copy a clip, copy and paste | duplicate a clip |  | `concept:duplicate` | Button Duplicate to the line above of the clip panel: the same clip on the line above, at the same time (its sound off); a media may also be put again on the lines from the media list. |

## Cut, trim, move, delete

| Terms | Meaning | Context | Graph | Definition |
|---|---|---|---|---|
| cut, split, razor, blade, cut in two, split the clip | cut a clip in two at a time |  | `control:CutAtPos` | Button Cut at position of the clip panel (or the cut tool of the time lines for all the selected clips): the clip becomes two clips at the time cursor, both stay on the line. |
| trim, shorten, cut, make shorter | shorten a clip from an end | first, last, beginning, end, shorter, keep, only, limit, remove | `concept:trim > action:clip_time` | The clip stays one clip, shorter: its end earlier (End, Duration), or its start later in its media (Shift); "cut the first 2 seconds", "keep only 10 seconds". |
| cut, hard cut, straight cut | a cut between two shots | between, shots, transition, without, abrupt, jump | `concept:hard_cut` | Two clips one after the other with no transition: the image changes at once. In 3Denlive: the second clip starts where the first ends, without fades. |
| move, move the clip, put elsewhere, shift the clip | move a clip in time or to another line |  | `action:move_clip` | Changes the place of a clip: its start on its line (field Start, or drag), or its line (buttons Move to above / below timeline). Its content and length stay. |
| move, place | move the picture inside the frame | !corner, frame, smaller, inset | `proc:Placer` | The Placer effect: moves and resizes the picture of a clip inside the frame (picture in picture), the lines below show around it. |
| move, bring | move a 3D object | viewer, closer, forward, camera, toward, nearer | `concept:move_3d > action:edit_3d` | A 3D object moved in its scene by the keys of its 3D objects effect (forward / back toward the viewer, its size, its turn), not the place of its clip. |
| move up, line above, upper track, one track up | move the clip to the line above |  | `control:MoveClipUp` | Button Move to above timeline of the clip panel: the clip goes to the line above, at the same time. |
| move down, line below, lower track, one track down | move the clip to the line below |  | `control:MoveClipDown` | Button Move to below timeline of the clip panel: the clip goes to the line below, at the same time. |
| delete, remove, take out, erase, get rid of, delete the clip | delete a clip |  | `action:delete_clip` | Button Delete clip of the clip panel (or Delete on the time lines): the clip leaves its line, with its linked clips; its media stays in the media list. |
| remove, delete, take off | remove an effect | @effect, effect, filter, processor, correction | `concept:remove_effect` | The trash of the title of an effect in the panel of the processors of the clip removes it; its checkbox only turns it off. |
| erase, remove an object, object removal, erase a person, rub out | erase an object of the picture | object, person, people, car, wire, sign, passer | `concept:eraser > control:AddAI` | The Eraser tool of the AI generators: delimit the objects by clicks, tracked by SAM 2.1 along the video, then filled by a model (or made transparent). |
| ripple delete, ripple edit, close the gap | delete and close the gap |  | `concept:ripple` | Not in 3Denlive: a deleted clip leaves a gap. To close it: the tool that selects the clips after the time cursor, then move them all. |

## Fades and transitions

| Terms | Meaning | Context | Graph | Definition |
|---|---|---|---|---|
| fade | a fade of a clip |  | `concept:fade > action:fade` | A clip that appears or disappears gradually: its fade in at its start, its fade out at its end (fields of the clip panel, in seconds), image and sound together. |
| fade in, fade-in, fade from black, fade up, appears gradually | a fade in |  | `control:ClipFadeIn` | Field Fade in of the clip panel: seconds during which the clip appears at its start, from what is below it (black when nothing). |
| fade out, fade-out, fade to black, fade down, disappears gradually | a fade out |  | `control:ClipFadeOut` | Field Fade out of the clip panel: seconds during which the clip disappears at its end; with nothing below, a fade to black. |
| cross-fade, crossfade, cross fade, dissolve, cross dissolve, mix | a cross-fade between two clips |  | `concept:cross_fade > action:fade` | One clip changes into the next: the next clip, on a line above, starts before the end of the other (an overlap) with a fade in as long as the overlap (the other may fade out). |
| overlap, overlapping, overlay the end | an overlap of two clips |  | `concept:overlap` | Two clips on two lines that play at the same time for a while: the start of the upper one is before the end of the lower one; with a fade in of the upper one, a cross-fade. |
| transition | a transition between two clips |  | `concept:transition > action:fade` | In 3Denlive the transitions are made with the fades of overlapping clips (cross-fade), or with the Transparency effect and its luma masks (wipes). |
| wipe, luma wipe, opacity, transparency, transparent | a wipe or the opacity of a clip |  | `proc:Transparency` | The Transparency effect: the opacity of a clip, a luma mask that wipes it in or out (lumas folder), or a mask media (AI Mask tool); keyed along the time. |
| audio fade, sound fade, fade the music | a fade of the sound |  | `concept:audio_fade > action:fade` | The fades of a clip act on its sound too; a sound on an audio line gets its own fade in / fade out in its clip panel. |

## Key frames and animation

| Terms | Meaning | Context | Graph | Definition |
|---|---|---|---|---|
| keyframe, key frame, key, keyframes | a key frame |  | `control:KeyAdd` | A value of the settings of an effect at a time (the K row of each effect, the + button adds one at the time cursor); between two keys the values change gradually. |
| animation, animate, keyframe animation | an animation |  | `concept:animation` | A change along the time: the keys of an effect (a zoom, a move, a color), the turn or the motion of a 3D object over its clip, the spin of a 3D model. |
| interpolation, interpolate | the values between two keys | key, keys, keyframe, between | `concept:interpolation` | Between two keys the values go linearly from one to the other; before the first key and after the last one they stay. |
| Ken Burns, pan and zoom, slow zoom | a slow zoom and pan on a picture |  | `proc:Placer` | The Placer effect with two keys: a start size and place, an end size and place; the picture moves and grows gradually between them. |

## Effects and composition

| Terms | Meaning | Context | Graph | Definition |
|---|---|---|---|---|
| effect, filter, processor, video effect | an effect of a clip |  | `concept:effect > action:processor` | A processor added to a clip (the + above the processors of the clip): colors, image, composition, stereo, sound; it acts on that clip only, with its settings and keys. |
| effect stack, effects of the clip, processors of the clip | the effects of a clip |  | `concept:effect_stack` | The panel at the right shows the processors of the selected clip in their order: each one works on the image the one above gives it. |
| composite, compositing, overlay, superimpose, layering | put images over others |  | `concept:composition` | A clip on a higher line is drawn over the lower ones; Placer makes it smaller, Transparency or Chromakey let the lower lines show through. |
| picture in picture, PiP, resize, scale, inset, make smaller | a smaller picture placed in the frame |  | `proc:Placer` | The Placer effect: size and place of the picture of a clip in the frame, keyed; the lines below show around it. |
| zoom, zoom in, enlarge the picture | enlarge the picture of a clip |  | `proc:Placer` | Placer with a size above 100 %: the picture of the clip larger, its edges out of the frame; with keys, a zoom along the time. |
| zoom | the zoom of the monitor | monitor, preview, view, fit, display | `concept:monitor_zoom` | The zoom buttons right of the player change only how the monitor shows the montage, not the montage. |
| zoom | bring a 3D object closer | 3D, logo, object, model, camera | `concept:zoom_3d > action:edit_3d` | A 3D object brought nearer (forward of its 3D objects effect) or made bigger (its scale), keyed over its clip. |
| crop, crop the edges, trim the edges, cut the edges, rotate the image, straighten, level the horizon, tilt, shear | crop or straighten the picture |  | `proc:Cropper` | The Cropper effect: cuts the edges of the picture (left, right, top, bottom), turns it by any angle, shears it. |
| rotate the video, rotate the photo, turn the photo, portrait, upside down, sideways | turn a media by 90 degrees |  | `concept:rotate_media` | The rotation of a media (its panel in the media list, by 90 degrees) for a photo or a video filmed sideways; its clips follow. Any other angle: Cropper. |
| green screen, blue screen, chroma key, chromakey, keying, key out | remove a green background |  | `proc:Chromakey` | The Chromakey effect: the pixels of a color (green, blue) become transparent, the lines below show through; Despill then removes the green cast of the edges. |
| green background, blue background | remove a green background | !remove, key, transparent, filmed, shot, cut out, removing | `proc:Chromakey` | The Chromakey effect: the pixels of the color of the background become transparent, the lines below show through. |
| inlaid, inlay, embedded | a 3D object inlaid in another | board, wood, 3D, metal, stone, marble, base | `concept:inlay_3d` | In a 3D model, one object sunk into another (a text in a board): their positions and thicknesses in the 3D modeler. |
| despill, green spill, green fringe | remove the green cast after a chroma key |  | `concept:despill > action:processor` | The Despill effect, after Chromakey: removes the green (or blue) light the background left on the edges of the subject. |
| mask, matte, rotoscoping, cut out an object, isolate a subject, object mask | a mask of objects |  | `concept:mask > control:AddAI` | The Mask tool of the AI generators: objects delimited by clicks and tracked by SAM 2.1, made into a mask video; used by the Transparency effect of a clip. |
| frame, border, picture frame, decorative frame | a decorative frame around the picture | around, border, decorative, add | `proc:Framing` | The Framing effect: a frame (a picture of the frames folder) drawn over the edges of the clip. |
| frame, out of frame, in the frame | the frame of the output picture | out, inside, edge, edges, leaves, enters, outside | `concept:output_frame` | The rectangle of the picture the montage makes: what goes out of it is not seen; an object in front of the screen cut by its edge looks wrong in 3D. |
| pixelate, pixelize, mosaic, blur a face, hide a face, censor, anonymize, blur a license plate | hide a face or a plate |  | `proc:Pixelize` | The Pixelize effect: big blocks of color over a zone of the picture (a face, a license plate), keyed to follow it. |
| denoise, smooth, smoothing, soften, reduce noise, smooth skin, blur | smooth the picture, less noise |  | `proc:Smoothing` | The Smoothing effect: smooths the flat zones and the skin, removes the noise, keeps the edges (guided filter). |
| blur | blur a face to hide it | face, plate, hide, censor, anonymous, people | `proc:Pixelize` | The Pixelize effect over the zone to hide, keyed to follow it. |
| sharpen, sharpness, sharper, blurry, out of focus, not sharp, crisper, more detail | make the picture sharper |  | `proc:Sharpen` | The Sharpen effect: sharper details (unsharp mask); for a picture a little blurry. |
| grain, film grain, add grain, film look | add film grain |  | `proc:Grain` | The Grain effect: adds a moving grain like film. |
| grain | less grain, less noise | less, remove, reduce, without, too, much | `proc:Smoothing` | The Smoothing effect removes the noise and the grain of a picture. |
| vignette, vignetting, dark corners, darken the edges | darken the edges of the picture |  | `proc:Vignette` | The Vignette effect: the corners and the edges of the picture darker. |
| lens distortion, lens correction, fisheye, barrel distortion, GoPro distortion | correct the distortion of a lens |  | `concept:lens_correction > action:processor` | The LensCorrection effect: straightens the curved lines of a wide angle lens (fisheye, action cameras). |
| script, scripting, BeanShell | a script effect |  | `concept:scripter` | The Scripter effect runs a BeanShell script of the user on the images of a clip. |

## Colors and light

| Terms | Meaning | Context | Graph | Definition |
|---|---|---|---|---|
| color correction, color grading, grading, grade, color work | color correction |  | `concept:color_correction > action:processor` | Changing the colors and the light of a clip with its effects: BrightnessContrast, HueSaturation, ColorTemperature, ColorBalance, Vibrance, Curves. |
| brightness, exposure, luminosity, light level | the brightness |  | `setting:Brightness` | Setting Brightness of the BrightnessContrast effect: 0 unchanged, above brighter, below darker. |
| lighting, lamp | the light of a 3D scene |  | `concept:lamp` | The lamp of a 3D model (section Lamp of the modeler, and of the keys of its clips): tied to the camera, or placed in the scene. |
| light | the light of a 3D scene | !3D, object, model, lamp, scene, shadow, lit | `concept:lamp` | The lamp of a 3D model (section Lamp of the modeler, and of the keys of its clips): tied to the camera, or placed in the scene. |
| brighter, lighter, lighten, brighten, more light | brighter |  | `setting:Brightness+` | BrightnessContrast, Brightness above 0: the picture lighter. |
| darker, darken, less light, too bright | darker |  | `setting:Brightness-` | BrightnessContrast, Brightness below 0: the picture darker. |
| light, pale | a light color of a material | !wood, color, board, texture, material, gray, blue, green, oak, pine | `concept:light_color` | A light shade of a color or of a material (light wood, light blue): the texture or the color of an object, not the brightness of the picture. |
| dark | a dark color of a material | !wood, color, board, texture, material, gray, blue, green, walnut | `concept:dark_color` | A dark shade of a color or of a material (dark wood, dark blue): the texture or the color of an object. |
| contrast | the contrast |  | `setting:Contrast` | Setting Contrast of the BrightnessContrast effect: more contrast = darker darks and lighter lights. |
| more contrast, punchier, more punch | more contrast |  | `setting:Contrast+` | BrightnessContrast, Contrast above 1. |
| less contrast, flatter, softer contrast | less contrast |  | `setting:Contrast-` | BrightnessContrast, Contrast below 1. |
| gamma, midtones brightness | the gamma |  | `proc:BrightnessContrast` | Setting Gamma of the BrightnessContrast effect: lightens or darkens the middle tones, the black and the white kept. |
| saturation, color intensity | the saturation |  | `setting:Saturation` | Setting Saturation of the HueSaturation effect: the strength of the colors; 0 = black and white. |
| more saturated, more colorful, more vivid colors, stronger colors | more saturated |  | `setting:Saturation+` | HueSaturation, Saturation above 1: stronger colors. |
| less saturated, desaturate, duller, washed out, muted colors | less saturated |  | `setting:Saturation-` | HueSaturation, Saturation below 1: paler colors. |
| black and white, black & white, monochrome, grayscale, greyscale, B&W, no color | black and white |  | `setting:Saturation0` | HueSaturation, Saturation 0: the picture in shades of gray. |
| hue, color shift, change the colors, one color only | the hue of the colors |  | `proc:HueSaturation` | The HueSaturation effect: turns the hues (Hue), the saturation and the brightness, of all the colors or of one range of colors. |
| white balance, color temperature, temperature | the white balance |  | `proc:ColorTemperature` | The ColorTemperature effect: Temperature in kelvins, 6500 unchanged, below cooler (bluer), above warmer (more orange). |
| warmer, warm, more orange, more yellow, golden, sunset look | warmer colors |  | `setting:ColorTemperature_kelvin+` | ColorTemperature, Temperature above 6500 K: more orange. |
| cooler, colder, cool, bluer, more blue, icy | cooler colors |  | `setting:ColorTemperature_kelvin-` | ColorTemperature, Temperature below 6500 K: bluer. |
| color balance, color cast, tint, shadows, midtones, highlights, green tint, magenta tint | the colors of the shadows, midtones and highlights |  | `proc:ColorBalance` | The ColorBalance effect: moves the colors of the shadows, the midtones and the highlights apart (a cast removed, a look). |
| vibrance, livelier colors, more life | the vibrance |  | `proc:Vibrance` | The Vibrance effect: strengthens the dull colors more than the strong ones, the skin tones kept. |
| curves, tone curve, look, preset, vintage, old film look, negative, cross process | tone curves and looks |  | `proc:Curves` | The Curves effect: presets (vintage, negative, cross process, stronger contrast...) or 3 points of a tone curve. 3Denlive reads no LUT file. |
| histogram, waveform monitor, vectorscope, RGB parade, scopes, audio meter, spectrum | an analysis of the image or the sound |  | `concept:scopes > action:processor` | The effects of the Monitor folder: they change nothing, they show an analysis of the image (Histogram, Waveform, Vectorscope, HdrCurve) or of the sound (AudioMeter, Spectrum) at their place among the effects of the clip. |
| colorize, colorization, color a black and white photo, add colors to an old photo | colorize a black and white photo |  | `concept:colorize > control:AddAI` | The Colorization tool of the AI generators (DDColor): gives colors to a black and white photo, its light kept. |

## Sound

| Terms | Meaning | Context | Graph | Definition |
|---|---|---|---|---|
| volume, gain, sound level, audio level | the volume |  | `setting:Gain` | Setting Gain of the Volume effect: 100 % unchanged, above louder, 0 silent. |
| louder, volume up, turn up, increase the volume, raise the volume | louder |  | `setting:Gain+` | Volume, Gain above 100 %. |
| quieter, volume down, turn down, lower the volume, reduce the volume | quieter |  | `setting:Gain-` | Volume, Gain below 100 %. |
| mute, silence, silent, no sound, without sound, turn off the sound | mute |  | `setting:Gain0` | Volume, Gain 0 (or the sound checkbox of the clip panel): the clip without sound, its image kept. |
| balance, pan, panning, left and right sound | the balance between left and right |  | `proc:Volume` | Setting Balance of the Volume effect: the sound more on the left or on the right. |
| normalize, normalise, normalization, loudness, LUFS, EBU R128, same level | normalize the loudness |  | `proc:Loudness` | The Loudness effect: measures the loudness of the clip (EBU R128) and brings it to a target level, so that the clips sound alike. |
| equalizer, equaliser, EQ, bass, treble, more bass, less treble | the equalizer |  | `proc:Equalizer` | The Equalizer effect: more or less bass, mids and treble. |
| de-esser, deesser, sibilance, harsh s | soften the s of the voices |  | `concept:deesser > action:processor` | The DeEsser effect: softens the hissing s and sh of a voice. |
| multitrack, multi-track, audio language, language track, stems of the file | the audio tracks of a file |  | `concept:track_mixer > action:processor` | The TrackMixer effect: one slider per audio track of the file (languages, stems of a remix), 0 to 400 %. |
| separate the tracks, stem separation, stems, isolate the voice, remove the vocals, karaoke, remix, instrumental | separate the instruments and the voice |  | `concept:remix > control:AddAI` | The Remix tool of the AI generators (Demucs): separates drums, bass, voice and the rest of a sound into tracks, listened and saved as a multi-track file. |
| dubbing, dub, translated voice, voice over in another language | a voice translated into another language |  | `concept:dubbing > control:AddAI` | The Dubbing tool of the AI generators: recognizes the speech, translates it, speaks it with a voice (native, or the voice of each speaker), as a sound to put on an audio line. |
| generate music, AI music, compose a music, background music | generate a music |  | `concept:music_ai > control:AddAI` | The Music tool of the AI generators (MusicGen): a music from a description, of a few seconds, then made longer. |
| sound effect, sound effects, SFX, foley, noise of | a sound effect |  | `concept:sfx_ai > control:AddAI` | The Sound effects tool of the AI generators (Woosh): a sound (an impact, an animal, a machine, an ambience) from a description and a duration. |
| waveform, sound wave | the waveform of a sound | clip, sound, audio, line, bar | `concept:waveform` | The drawing of the sound under the film strip of a clip and on the clips of the audio lines. |

## Speed and time

| Terms | Meaning | Context | Graph | Definition |
|---|---|---|---|---|
| speed, playback speed, clip speed | the speed of a clip |  | `proc:Speed` | The Speed effect: 10 to 800 %, keyed (a speed ramp); the clip gets longer when slower, its sound follows (or keeps its pitch). |
| slow motion, slow-mo, slowmo, slowed down | slow motion |  | `unit:slow motion` | Speed below 100 % (50 % by default): the clip slower and longer. |
| fast motion, time-lapse, timelapse, hyperlapse, speed up, accelerate | fast motion |  | `unit:faster` | Speed above 100 %: the clip faster and shorter. |
| speed up, faster | a 3D object turning faster | 3D, logo, object, turn, rotation, spin, model | `concept:spin_faster > action:edit_3d` | The spin of a 3D model (degrees per second of its modeler) or the turn of its clip made quicker. |
| speed ramp, time remapping, variable speed, ramp | a speed that changes along the clip |  | `concept:speed_ramp > proc:Speed` | The Speed effect with several keys: the speed goes from one value to the other along the clip. |
| keep the pitch, chipmunk voice, pitch | keep the pitch of the sound |  | `concept:keep_pitch > proc:Speed` | Option Keep the pitch of the sound of the Speed effect: the voice keeps its height when the clip goes faster or slower. |
| reverse, play backwards, rewind effect, backwards | play a clip backwards |  | `concept:reverse` | Not in 3Denlive: a clip always plays forward. A reversed video must be made before importing it. |
| freeze frame, still frame, freeze the image, hold the frame | a frozen image |  | `concept:freeze_frame` | Not a function of its own: the camera button of the monitor adds the image at the time cursor to the media list as a photo, then put it on a line as long as wanted. |
| timecode, clock, time code | the clock of the time |  | `concept:timecode` | The clock of the player: hours:minutes:seconds:hundredths of the time cursor, typed to go to a time. |
| frame rate, fps, frames per second, framerate | the frame rate |  | `concept:frame_rate` | Images per second of a video (24, 25, 30, 60); the rendering has its own (outFps); the work copies of the monitor are at 15. |
| frame, video frame | one image of a video | next, previous, rate, per, second, still, first, last, by | `concept:frame` | One image of a video: a video shows 24, 25, 30... frames per second. The arrows of the player step one frame. |

## Texts, titles and subtitles

| Terms | Meaning | Context | Graph | Definition |
|---|---|---|---|---|
| title, text, caption, title card, lower third, on-screen text, overlay text | a text over the images |  | `concept:title` | A text over the images: a shapes clip with a text (shapes button of the media list) on a higher line, with its depth; or a 3D text (3D modeler). |
| title, name of the line | the name of a line | line, track, V1, V2, A1, rename | `concept:line_name` | The title of a line of the time lines (its head): empty = its name by position, V1, A1... |
| subtitles, subtitle, captions, closed captions, SRT, VTT, subtitle file | subtitles |  | `proc:Subtitles` | The Subtitles effect: the texts of a .srt / .vtt file shown at their times over the clip, their style edited like a text. |
| transcribe, transcription, automatic subtitles, speech to text, generate subtitles, translate the subtitles | subtitles made from the speech |  | `concept:transcription > control:AddAI` | The Subtitles tool of the AI generators: recognizes the speech of a video or a sound and writes .srt files, in its language and translated into others. |
| font, typeface, typography | the font of a text |  | `concept:font` | The font of a text of a shapes clip, of subtitles or of a 3D text; the fonts used go with the project (Fonts folder). |
| draw, drawing tools, shapes editor, annotate, arrow on the image | draw shapes over the image |  | `concept:shapes_editor` | The shapes editor (a shapes clip, or on the monitor when its clip is selected): rectangles, ellipses, arrows, texts, each with its depth, keyed along the time. |

## Stereoscopy (3D relief)

| Terms | Meaning | Context | Graph | Definition |
|---|---|---|---|---|
| stereoscopy, stereoscopic, stereo 3D, stereo | stereoscopy |  | `concept:stereoscopy` | Two views, one for each eye, taken from two places a little apart: the brain sees the relief. 3Denlive edits such pairs and makes them from 2D. |
| parallax, disparity, horizontal shift between the views | the parallax |  | `concept:parallax > proc:StereoAligner` | The horizontal gap between the place of a point in the left view and in the right view: zero on the screen plane, one way in front of it, the other way behind it. |
| screen plane, convergence, zero parallax, stereo window | the screen plane |  | `proc:StereoAligner` | The depth seen on the screen itself: StereoAligner moves it (setting P); what is nearer comes out of the screen, what is farther goes behind. |
| in front of the screen, behind the screen, out of the screen, pop out, into the screen | in front of or behind the screen |  | `proc:StereoAligner` | Where a picture is seen in depth: StereoAligner moves the whole picture in front of or behind the screen plane. |
| out of the screen, pop out | a 3D object coming out of the screen | 3D, logo, object, model, title | `concept:move_3d > action:edit_3d` | A 3D object brought forward (forward of its 3D objects effect): it comes out of the screen toward the viewer. |
| toward the viewer, towards the viewer, toward the front, towards the front, closer to the viewer, come forward, comes forward, coming forward | a 3D object coming forward toward the viewer | !3D, logo, object, model, title, statue, turn, rotation | `concept:forward_3d > action:edit_3d` | A 3D object brought toward the viewer during its clip (forward of its 3D objects effect, by keys), then back to its place when asked; without touching the edges of the image when asked. |
| align the views, alignment, vertical disparity, vertical shift, rotation between the views, auto align | align the two views |  | `concept:alignment > proc:StereoAligner` | StereoAligner on every clip: removes the vertical gap, the rotation and the size difference between the left and right views (automatic alignment button). |
| side by side, SBS, parallel, parallel view, half SBS, full SBS | side by side views |  | `value:Layout.parallel` | A stereo file with the left view on the left half and the right view on the right half (parallel); half SBS = each view squeezed to half its width. |
| crossed views, cross-eyed, cross view, crossed view, crossed | crossed views |  | `value:Layout.crossed` | A side by side stereo file with the right view on the left (to see with the eyes crossed). |
| anaglyph, red cyan, red-cyan, red/cyan glasses, 3D glasses | an anaglyph |  | `value:Layout.anaglyph` | A picture where each view keeps only some colors (red for the left eye, cyan for the right), seen with colored glasses; imported as such, or made by the monitor and the rendering (modes RC, Dubois...). |
| viewing mode, display mode, view in anaglyph, interlaced display, 3D TV mode | how the monitor shows the 3D |  | `concept:display_mode` | The mode of the monitor and of the full screen player: anaglyph (RC, Dubois...), side by side, interlaced lines or columns, one eye; the rendering chooses its formats apart. |
| one file per eye, two files, left and right files, left file, right file | one file per eye |  | `value:Layout.left_right` | A stereo media of two files, the left view in one and the right view in the other. |
| over-under, top-bottom, above-below, top and bottom | views one above the other |  | `concept:over_under` | A stereo file with one view above the other: not an import layout of 3Denlive (side by side, crossed, one file per eye, anaglyph, MPO, JPS). |
| MPO, JPS, stereo photo, 3D photo | a stereo photo file |  | `concept:stereo_photo` | MPO (two images in one file, from 3D cameras) and JPS (a JPEG of two views): imported with their own layout. |
| left eye, right eye, left view, right view, both views, views | the views of the eyes |  | `concept:views` | The two images of a stereo picture; the 2D sources have one view, the conversion to 3D makes the other. |
| stereo base, interaxial, eye separation, baseline, camera separation | the distance between the two eyes |  | `concept:stereo_base` | The distance between the two cameras of a stereo pair: larger = more relief. 3D models: their depth setting; 3D scenes: the slider B. |
| depth, more relief, less relief, stronger 3D, more 3D, flatter 3D | the amount of relief |  | `concept:depth_amount` | How strong the relief is: a 2D picture converted by Depthmap (its setting D), a stereo pair by DepthmapStereo, a 3D model by its depth setting. |
| ghosting, ghost images, crosstalk, double images | the ghost images of an anaglyph |  | `concept:ghosting > action:processor` | Each eye sees a little of the other view through the glasses: the ColorAdapter effect reduces it for the anaglyphs. |
| window violation, edge violation, floating window, cut by the edge | an object in front of the screen cut by the edge |  | `concept:window_violation` | An object out of the screen cut by the edge of the frame hurts the eyes: move the screen plane forward (StereoAligner) so that it is behind the screen at the edges. |
| eye strain, visual comfort, headache, depth budget, too much 3D | the comfort of the 3D |  | `concept:comfort` | Too much parallax, a vertical gap between the views or objects cut by the edges tire the eyes: less relief, aligned views, the screen plane moved. |

## Depth and conversion to 3D

| Terms | Meaning | Context | Graph | Definition |
|---|---|---|---|---|
| convert to 3D, 2D to 3D, 2D-3D conversion, add relief, give relief, relief | convert a 2D picture to 3D |  | `proc:Depthmap` | The Depthmap effect: a depth map of the 2D clip (computed by Depth Anything V2) moves its pixels to make the second view; D = the amount of relief. |
| make it 3D, make 3D | convert a 2D picture to 3D | !photo, video, image, picture, 2D, film, flat | `proc:Depthmap` | Making a 2D photo or video 3D is the Depthmap effect (a 3D object or text is made in the 3D modeler). |
| depth map, depthmap, z map, depth image | a depth map |  | `concept:depth_map > proc:Depthmap` | A gray image where white is near and black is far, one per view; computed by Depth Anything V2 next to the media file (_3eDepthMap), or a media of the user. |
| change the depth of a stereo video, adjust the 3D of a stereo pair, more depth on a 3D video | change the depth of a stereo pair |  | `concept:depth_stereo > action:processor` | The DepthmapStereo effect: from the depth maps of both views, remakes a stereo pair with more or less relief; also recolorizes an anaglyph. |
| recolorize, recolor an anaglyph, colors of an anaglyph, full color from an anaglyph | give back the colors of an anaglyph |  | `concept:recolorize > action:processor` | Option Recolorize of DepthmapStereo: each view of an imported anaglyph gets the colors it lacks from the other view. |
| holes, disocclusion, hole filling, fill the holes, inpainting, stretched edges | the holes of a conversion to 3D | 3D, conversion, depth, edges, object, AI, interpolation | `concept:hole_filling > action:processor` | The parts behind the near objects that the second view must show but the source never saw: filled by interpolation, or by an AI model (button Hole filling of Depthmap / DepthmapStereo). |
| 3D scene, point cloud, Gaussian splatting, gaussians, move the camera in a photo, new viewpoint | a 3D scene made from a photo |  | `concept:scene3d > action:processor` | The 3D scene tool of the AI generators (Flash3D, Depth Pro, depth map) and the Scene3D effect: a photo or a video made into a scene seen by a stereo camera that can move. |

## 3D models

| Terms | Meaning | Context | Graph | Definition |
|---|---|---|---|---|
| create a 3D object, make a 3D model | create a 3D model |  | `fn:new_3d_model` | The cube button of the media list opens the 3D modeler: shapes (cube, sphere, cylinder, cone, torus, pyramid, plane, tube), extruded texts, objects of the library, textures; Save adds the model to the media list. |
| 3D modeler, modeler, edit the 3D model, open the modeler | the 3D modeler |  | `fn:Media.edit_in_modeler` | The window of the 3D models: tree of the objects, Position / Rotation / Scale, text, texture, group, camera, lamp, spin; the pencil of a 3D model in the media list opens it again. |
| extrusion, extrude, thickness of the text, thick text | the thickness of a 3D text |  | `concept:extrusion` | A 3D text is its letters pushed into depth: its thickness in the modeler (a line of text is 1 high). |
| texture, material, surface, finish | the texture of a 3D object |  | `concept:texture` | The look of the surface of a 3D object: a color, a texture of the library (woods, metals, stones...), an image or a video; per object or per face (Texture... of the modeler). |
| texture | the texture of a color clip | background, color clip, backdrop, tile | `concept:texture_background` | A color clip may be a texture of the library repeated (tiles), or an image of the disk. |
| turntable, spin, spin continuously, rotate continuously, keep turning, turn all the time | a 3D model turning all the time |  | `fn:Media.spin` | The spin of a 3D model (degrees per second, in its modeler): it turns around its vertical axis as long as its clips last. |
| 3D camera, camera of the model, point of view, viewpoint, orbit | the camera of a 3D model |  | `concept:camera_3d` | The view of a 3D model (target, angle, distance) in its modeler, and per key in the 3D objects effect of its clips: free, or on an axis. |
| library of 3D objects, 3D objects library, ready-made objects, catalog of objects | the library of 3D objects |  | `concept:object_library` | In the modeler, Add a shape > objects: 542 ready-made objects (furniture, animals, vehicles, plants...) to put in a model. |
| group, group the objects, ungroup | group 3D objects | objects, 3D, modeler, model | `concept:group_3d` | In the modeler, objects grouped move, turn and scale together; Ungroup separates them. |

## AI tools

| Terms | Meaning | Context | Graph | Definition |
|---|---|---|---|---|
| AI generator, AI tools, generate with AI, artificial intelligence | the AI generators |  | `control:AddAI` | The AI button of the media list: video, colorization, mask, eraser, 3D scene, music, sound effects, remix, subtitles, dubbing; the models run on the computer. |
| generate a video, AI video, text to video, video from a description, create a video with AI | generate a video |  | `concept:text_to_video > control:AddAI` | The Video tool of the AI generators (Wan 2.2): a video of 1 to 5 s from a description, optionally starting from an image; needs an NVIDIA GPU or Apple Silicon. |
| animate a photo, bring a photo to life, image to video, photo to video | animate a photo with AI |  | `concept:image_to_video > control:AddAI` | The Video tool of the AI generators with a reference image: the video starts from that image and the description says what moves. |
| prompt, description, text prompt | the description given to a generator |  | `concept:prompt` | What the user writes to an AI generator; for the video, an LLM rewrites it into an English prompt (shown on the right, editable). |
| assistant, AI assistant, chat, chatbot | the AI assistant |  | `concept:assistant` | The field at the bottom right of the window: a request in words, done by the assistant in the interface, or a question answered from the documentation. |

## Monitor and playback

| Terms | Meaning | Context | Graph | Definition |
|---|---|---|---|---|
| monitor, preview, viewer, program monitor, preview window | the monitor |  | `concept:monitor` | The picture in the middle of the window: the montage (or the media selected) at the time cursor, in the 3D mode chosen (anaglyph, side by side...). |
| play, playback, pause, stop, play the montage | play the montage |  | `concept:playback` | The buttons below the monitor: play, pause, stop (back to the start of the play) or stop here, steps of an image or of some seconds. |
| full screen, fullscreen | the full screen player |  | `concept:full_screen` | The full screen button of the monitor: the montage played on the whole screen (or a second screen, a 3D TV) in its 3D mode. |
| snapshot, still image, export a frame, save the image, grab a frame, capture an image | a still image of the montage |  | `concept:snapshot` | The camera button of the monitor: the picture at the time cursor at the rendering quality, added to the media list (both views side by side, or the anaglyph of the monitor). |
| screenshot, screen capture, copy the screen, copy the window | a copy of the screen |  | `concept:screen_copy` | The copy button of the main toolbar: the monitor, the window or the screen copied to the clipboard (Ctrl+Shift+C). |
| preview quality, work resolution, preview resolution, monitor quality | the resolution of the monitor |  | `concept:work_resolution` | The resolution the monitor computes at (DVD 576 lines by default), set in the settings or the monitor; the rendering has its own. |

## Rendering, formats, montages

| Terms | Meaning | Context | Graph | Definition |
|---|---|---|---|---|
| render, export, export the video, render the video, make the video, final video, output the montage | render the montage to a video file |  | `control:Render` | The Render button of the main toolbar: the montage computed at the rendering quality into a video (formats parallel, crossed, anaglyphs, one eye...), with a web page to play it. |
| anaglyph, anaglyphs, side by side, parallel, crossed, crossed views, one eye, left eye, right eye, Dubois | a 3D format of the rendering | !render, export, rendering, video file, output | `concept:render_format > control:Render` | The formats of the rendering, chosen by checkboxes of its window, all made in one pass: _P parallel (side by side), _X crossed, _A and _Dubois anaglyphs, _Left and _Right one eye. |
| export, export the image, export a picture | a still image | !image, picture, photo, frame, still | `concept:snapshot` | Exporting one image is the camera button of the monitor (a still image of the montage at the time cursor), not the rendering of a video. |
| output format, video format, container, mp4, file format, format of the video | the format of the file rendered |  | `concept:output_format` | The rendering writes MP4 (H.264, or H.265 for HDR) or a sequence of images; the 3D layouts are chosen by checkboxes (_P parallel, _X crossed, _A and _Dubois anaglyphs, _Left, _Right). |
| codec, H.264, H.265, HEVC, encoder, compression, bitrate, video quality | how the video is coded |  | `concept:codec` | The rendering codes with H.264 (H.265 for HDR); its "Video quality" sets the compression; the anaglyphs may keep their colors at full resolution (4:4:4). |
| resolution, size of the video, 1080p, 720p, 4K, full HD, HD | the size of the images |  | `concept:resolution` | The number of lines of the images: the rendering quality (rendering) and the work resolution (monitor) are set apart; 576 (DVD) by default for the monitor. |
| aspect ratio, 16:9, 4:3, 9:16, portrait, landscape, vertical video | the ratio of the image |  | `concept:aspect_ratio` | The ratio width / height of the output; a portrait (vertical) montage is chosen in the settings of the output; a media is turned by the rotations of its media panel. |
| image sequence, sequence of images, PNG sequence, frames as images | a rendering as images |  | `concept:image_sequence` | The rendering may write one image per frame instead of a video (no sound). |
| web page, HTML player, stereo player, page to watch | the page made with a rendering |  | `concept:html_player` | Each video rendered gets a page .html next to it, which plays it in every 3D mode in a browser. |
| render the selection, render a part, export a part, render the range, video of the selected clips | render a part of the montage |  | `concept:range_clip` | The video camera button of the monitor: the time range (or the selected clips alone) rendered into a clip added to the media list; the rendering window can also render only the time range. |
| montage, sequence, nested sequence, sub-montage, compound clip | a montage of the project |  | `concept:montage` | A project holds several montages (the list below the media list): each its own time lines; a montage rendered can be put as a clip into another one (nested). |

## HDR

| Terms | Meaning | Context | Graph | Definition |
|---|---|---|---|---|
| HDR, high dynamic range, HLG, PQ, HDR10, Dolby Vision | a high dynamic range |  | `concept:hdr` | Images whose light goes above the white of an ordinary screen (HLG, PQ / HDR10 videos, HEIC / AVIF photos with gain map); read, computed (floats) and rendered in HDR when the modes are set to HDR. |
| SDR, standard dynamic range, ordinary screen | an ordinary range of light |  | `concept:sdr` | The light of an ordinary screen, white at most; an HDR source is brought to it by the default sigmoid (or the HDR compression effect). |
| tone mapping, HDR compression, convert HDR to SDR, highlights too bright | the HDR compression effect |  | `concept:tone_mapping > action:processor` | The effect HDR compression of the Colors folder: a sigmoid (contrast, middle, white) bringing the light of an HDR clip to an SDR output. |
