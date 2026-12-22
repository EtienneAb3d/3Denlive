# What each operation opens, asks and leaves open

The sequence of an operation, known in advance: windows opened, questions asked (and the default answer), messages,
what takes time, and the END state (what is left open, what changed).
Notation: `→` next, `[...]` only sometimes, `END:` the state when the operation is over.
A step that starts an operation says in its result what it did by itself: do not repeat those gestures.
General rules: [act alone: decide by default](assistant-actions.md#act-alone),
[where things are](editing-basics.md#where-things-are).

## Flows of a project: save, save as, open, undo

- `save_project`
  - Saved project: written at once. END: nothing opened.
  - Never saved: the save window opens and stays open → use `save_project_as name=<name>`.
- `save_project_as name=X`
  - Save window → name typed, folder typed (default `~/3Denlive`, a new folder `<name>`), Save clicked.
  - [Medias outside the new folder: question copy / move / leave → answered COPY.]
  - END: window closed, project saved as `<folder>/X/X.3De` (the title of the window shows the new name).
- `open_project name=X`
  - Open button → window of the projects → path typed in "Project file" → Open clicked.
  - [The open project has unsaved changes: question "save?" → for the USER, the assistant waits for the answer.]
  - END: window closed, project loaded (wait cursor while loading), its discussion shown, the monitor on the montage, no media of the library selected.
- `undo` / `redo`: the History buttons. END: nothing opened.
- Related: [projects](projects.md), [recipes: open, create](recipes.md#open-a-project).

## Flows of the medias: import a file, color clip, background, put on the time lines

- `add_media path=F layout=L` (the import of a file)
  - "+" of the media list → window of the medias → button of the layout → file chooser → path typed → Enter.
  - `layout=left_right path=F right=G`: a second file chooser (right view) opens after the left one → G typed → Enter.
  - [File outside the folder of a saved project: question "copy it into the project?" → answered COPY (`copy=no` = leave).]
  - Loading (wait cursor). [Video: message "preparing a working copy" with only OK → closed with OK.]
  - Done of the window of the medias clicked. The work copy is made in the background (the next steps wait for it).
  - END: window of the medias CLOSED, media in the LIBRARY only (not on the time lines). Nothing left to click.
  - Import from another project: ONE step `add_media path=<file of P>`, the file chosen by the application from P
    (read, never opened nor saved): its main video = the one its montage uses, "the original" = its original file.
    Same END. By hand: `project name=P` first.
- `add_color_clip color=C`: palette window → color typed → Create. END: window closed, color clip in the LIBRARY.
- `add_background color=C`: color clip, then on V1 (a line added below when V1 is used), duration = the montage.
  END: no window open, clip on V1.
- `add_to_timeline name=M`: double click on the media of the LIBRARY → clip on the selected line (else V1), after the
  selected clip. No window.
- `select_media`: one click, shows the media in the monitor. Adds nothing.
- `delete_clip`: select the clip, Delete key. No question.
- Related: [import a file](medias.md#import-a-file-copied), [add a file](recipes.md#add-a-media-file-to-the-media-list).

## Flows of the effects: add a processor, depth maps, 3D scenes

- `add_processor name=X clip=M` (most effects): "+" above the processors → library panel → click on X → panel closed,
  the panel of the effect is added to the clip. END: nothing opened, set its sliders next (`set_value`).
- `add_processor name=Depthmap` or `DepthmapStereo` (2D to 3D)
  - [No depth map yet: question "compute it?" → answered Yes.]
  - Window of the model (Depth Anything V2 Small checked): the button is Calculer (never OK; Annuler = cancel) →
    answered by the application.
  - Progress window; the maps are shown in the monitor as computed (a video: long); the next steps wait for the end.
  - A video: only the part shown by the clip computed.
  - END: effect KEPT on the clip, depth map files next to the media, nothing open.
- Clip with a depth effect made longer than its depth map (`ClipDuration`, `ClipEndTime`, `ClipShift`, trim, `Speed`)
  - Question "N clip(s) now go beyond their depth map: compute the missing part now?" → answered "Compute the
    missing part" (default).
  - Progress window (a video: long); the next steps wait for the end.
  - END: the missing part computed, nothing open. [Part of a video](depth-and-3d-conversion.md#depth-map-of-a-part-of-a-video-clip-made-longer-missing-part).
- `add_processor name=Scene3D`: question "compute the 3D scenes?" (also the download of the model, with its size)
  → Yes, progress window at the bottom right (a video: long). END: scenes computed, effect kept.
- Hole filling (AI) panel of a depth effect: Validate downloads the model if needed (progress window), saves the
  settings, starts the precomputation (progress window).
- Related: [convert a 2D photo or video to 3D](recipes.md#convert-a-2d-photo-or-video-to-3d),
  [depth maps](depth-and-3d-conversion.md).

## Flows of renderings, AI generators and the 3D modeler

- Render (`click key=Render`): rendering window → output path, formats, resolution → Render.
  - Progress in that window (the monitor shows the images made). END of a video: a window lists the files made → close it
    with OK; the browser opens the viewer pages (`.html`) of the files.
- Image of the monitor (`click key=SaveView`, `Snapshot`): written / added at once. END: nothing opened.
- AI generators (`click key=AddAI`): form → tool chosen in its menu → prompt, duration, name → OK
  → [first use: question about the download of the models, with their size → Yes] → progress window (long)
  → result window: Play, "Add to the media list", Retry, Something else, Discard.
  - "Add to the media list" loads the file and keeps the result window open: close it after (Close).
  - END: media in the LIBRARY, nothing open.
  - 3D object (FLiTo): no result window: the 3D modeler opens with the object → Save. END: modeler CLOSED, a 3D model
    in the LIBRARY.
- 3D modeler (`build_3d_model`, `edit_3d_model`): cube button or pencil of the media → modeler window → objects
  and textures → Save. END: modeler CLOSED, the media (and its clips) updated.
- Related: [rendering](rendering.md), [AI tools](ai-tools.md), [3D objects](3d-models-and-shapes.md).
