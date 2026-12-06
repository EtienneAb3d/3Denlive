# Projects

A project is a `.3De` file (XML) holding the media list, the montages and their time lines, and the settings of
every clip and processor. The medias themselves stay in their files.

## Open

- Main toolbar, key `OpenProject`: the window "Open a project": the projects found in `~/3Denlive` (and its
  sub-folders, the demos too) and in the last folder used, most recent first (name, folder, date); a click on a row
  fills the field "Project file:", a double click or "Open" opens it; "Browse..." opens the file chooser of the
  application for a project elsewhere.
- When the current project has unsaved changes, the application asks to save it first.
- Opening a project may ask questions: precomputations of AI hole filling, depth maps to resume, 3D scenes to
  compute. They are windows of the application.

## Where the projects are stored

When the user names no folder, a project is stored in `~/3Denlive` (the folder of the application data, in the
home folder of the user), in a folder of its name: `~/3Denlive/<name>/<name>.3De`. (The save window proposes the
last folder used, else `~/3Denlive`.) The windows of files (open, save, file and folder choosers) show and take
the paths relative to `~/3Denlive`: `Demos/X/X.3De` = `~/3Denlive/Demos/X/X.3De`, an empty folder = `~/3Denlive`;
a path outside it stays absolute.

## New project

There is no "new project" command: the application starts with a new, empty project ("New project" in the title
of the window). To create the project "X": work in that new project, then save it under the name X (the assistant:
`save_project_as` with the name X).

## Save

- Key `SaveProject`. The first save opens the save window: project name, folder, and "create a new folder for
  the project" (checked by default: `<folder>/<name>/<name>.3De`).
- When the project folder changes, the application proposes to move or copy the medias that are outside it into
  the project folder (so the project can be moved as a whole).
- Paths inside the project folder are saved relative to it.
- Next to the project: `WorkCache/` (work copies of the videos, sound caches), `Montages/`, `AI/` (generated
  files), `Snapshots/`, `Clips/`, `Fonts/`.

## Pack

Key `PackProject`: a zip of the project with all its medias, depth maps, scenes and fonts, in the `Packed`
folder. Good to send a project to someone.

## Demos

Key `Demos`: the demos page of the web site in the central panel. Its "Project" buttons download a demo project
into `~/3Denlive/Demos/<name>/` and open it.

## Undo / redo

The two arrows right of the Render button undo / redo the changes (100 steps). Shortcuts: Ctrl+Z and Shift+Ctrl+Z
(Cmd on macOS). Their help tells which change will be undone.

## Quit

Closing the window asks to save the changes.
