# Projects

- Project = `.3De` file (XML): media list, montages, time lines, settings of clips and processors.
- Medias stay in their own files.

## Open

- Main toolbar, key `OpenProject` → window "Open a project".
  - List: projects of `~/3Denlive` (sub-folders, demos) and of the last folder; most recent first.
  - Click on a row → fills "Project file:"; double click or "Open" → opens.
  - "Browse...": file chooser for a project elsewhere.
- Unsaved changes → save asked first.
- After opening, possible questions (windows of the application): AI hole filling, depth maps with a missing part
  (interrupted, clip made longer), 3D scenes.

## Where the projects are stored

- No folder named → `~/3Denlive/<name>/<name>.3De`.
- Save window proposes the last folder, else `~/3Denlive`.
- File windows: paths relative to `~/3Denlive`.
  - `Demos/X/X.3De` = `~/3Denlive/Demos/X/X.3De`
  - empty folder = `~/3Denlive`
  - outside: absolute path.

## New project

- No "new project" command.
- Application starts with an empty project ("New project" in the title).
- Create project "X" = work in it, then `save_project_as` name X.

## Save

- Key `SaveProject`.
- First save → save window: name, folder, "create a new folder for the project" (checked:
  `<folder>/<name>/<name>.3De`).
- Project folder changed → move / copy of the outside medias proposed.
- Paths inside the project folder saved relative.
- Next to the project: `WorkCache/`, `Montages/`, `AI/`, `Snapshots/`, `Clips/`, `Fonts/`.

## Pack

- Key `PackProject`: zip of project + medias, depth maps, scenes, fonts → `Packed` folder.
- Use: send a project to someone.

## Demos

- Key `Demos`: demos page in the central panel.
- "Project" buttons: download into `~/3Denlive/Demos/<name>/` and open.

## Undo / redo

- Two arrows right of Render: undo / redo (100 steps).
- Shortcuts: Ctrl+Z, Shift+Ctrl+Z (Cmd on macOS).
- Help of the buttons = the change undone.

## Quit

- Closing the window → save of changes asked.
