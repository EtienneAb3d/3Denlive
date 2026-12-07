# Montages

- Project = several montages.
- "Master" = main montage, whole project, always first.
- Other montages = parts edited apart (heavy sequence, title...), included in another one by their rendering.

## Montage list (left column, bottom)

- "+" (key `MontageAdd`): new montage.
- Click on a row: select it → its rendering in the monitor, its properties in the right panel.
- Pencil of a row, or "Edit in the time lines" of its panel: edit it in the time lines.
- Main montage: click on its row = edit it.
- Double click, or drag onto a line: include its rendering in the edited montage.
  - Never itself, never the main one, never a montage including the target.
  - Not rendered yet: asked "compute now / later" (later = image "Montage not computed").
- Trash of a row: delete the montage.

## Renderings

- File: `Montages/<name>_NNNN.mp4` of the project folder.
- Montage changed → renderings of the montages including it = out of date.
- Re-render proposed: before a rendering, and in the montage panel.

## Put clips into a new montage

- Tool of the time lines (icon at the bottom left of the window, key `TimeLineToNewMontage`): "Put the selected clips into a new montage".
- Or clip panel: "Put the clip into a new montage" (`ClipToNewMontage`).
- Result: clips moved into a new montage, its rendering placed where they were.
