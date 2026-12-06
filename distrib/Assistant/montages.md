# Montages

A project holds several montages. The main one ("Master", the whole project) is always first; the others are
parts edited apart (a heavy sequence, a title...) and included in another montage through their rendering.

## Montage list (left column, bottom)

- "+" (key `MontageAdd`): a new montage.
- A click on a row selects it: its rendering in the monitor, its properties in the right panel.
- The pencil of a row, or the button "Edit in the time lines" of its panel: edits that montage in the time lines
  (the main montage: a click on its row).
- A double click, or a drag onto a line: includes its rendering in the montage edited (never itself, never a
  montage that includes it, never the main one). A montage not rendered yet: the application asks to compute it
  now or later (a provisional image "Montage not computed" meanwhile).
- The trash of a row deletes the montage.

## Renderings

Each montage is rendered into `Montages/<name>_NNNN.mp4` of the project folder. When a montage changes, the
renderings of the montages that include it become out of date: the application proposes to render them again
before a rendering, and in the montage panel.

## Put clips into a new montage

Burger menu of the time lines: "Put the selected clips into a new montage"; or in the clip panel "Put the clip
into a new montage" (`ClipToNewMontage`). The clips move into the new montage, rendered and placed where they
were.
