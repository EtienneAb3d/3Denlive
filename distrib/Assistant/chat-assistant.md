# The chat assistant

## Where it is

- Below the main toolbar:
  - 3De logo + bubble: this documentation in the central panel (click again: monitor)
  - text field (whole width)
  - Stop (red square)

## How to use it

- Field at the bottom right of the window (right third). Click in it: discussion above it (75 % of the window height), greeting. Click elsewhere: hidden (kept while working).
- Type a question or a request, Enter.
  - Shift + Enter: new line. Up / down: line before / after.
- A request = 3 steps:
  1. read the documentation needed
  2. compute the values with the tools of the application (calls in violet, nothing changed)
  3. gestures with those values
- Question → text answer.
- Request → plan done at once **on the interface only, as the user would**:
  - violet cursor glides to each control, violet frame, ring at each click
  - texts typed, sliders dragged
  - each step listed (✓ done, ✗ failed)
  - no other power than these gestures
- Something missing (file, clip...) → the assistant asks.
- Stop (or Esc): interrupts at once.
- While the assistant works, the discussion shrinks to its last 5 lines, at the same place (monitor and
  panels visible), with its field and Stop; back to its place at the end ("Done").
- While the assistant works, the interface is its own:
  - clicks and keys of the user refused (said once in the discussion)
  - still usable: the discussion, its field, Stop (or Esc), the questions left to the user (save before...)
  - to take the hand back: Stop
- End of a request: "Done" in the discussion; nothing else after it.
  - a part not done: said on its own line, the other parts go on
- Mouse wheel over the discussion: scroll back.

## The AI model of the assistant

- Qwen3-VL (Apache-2.0): 2B, 4B, 8B; on NVIDIA also in 4 bits (smaller cards, little loss).
- Default ("Automatic"): the model advised for the machine = best measured that fits in the free GPU memory.
  - Order of quality: 4B, 8B, 4B 4 bits, 8B 4 bits, 2B 4 bits, 2B.
  - NVIDIA 12 GB card: 4B 4 bits (6.4 GB); 6 GB card: 2B 4 bits (4.5 GB); two 12 GB cards: 4B spread.
  - No GPU fits: 2B on the CPU if 12 GB of RAM (slow); else chat disabled (field says why).
- With every model (2B, 4B, 8B, also 4 bits) the work is shared between an ORCHESTRATOR (code + closed decisions) and an
  EXECUTOR (the model, one tool per turn):
  1. Plan (orchestrator): the request cut into tasks (one change each), shown as a list updated while they are done
     (☐ ▸ ✓ ✗); the action of each by a choice in a list (open, save, add a file, background, put on the time lines,
     delete, move a clip, cut, fade, effect, undo...).
  2. Execute: a task the code understands is done by steps it builds (checked: the project before / after; undone
     only when the code sees it wrong, never on a doubt of the model); any other
     task goes ALONE to the executor (also a task that says "it" / "its" for what the task before made: it gets what
     was done), with the tools of its action only, and stops as soon as the task is seen done
     ([do only the task](assistant-actions.md#do-only-the-task)). A question is answered from the documentation, in a few lines.
     A media put on a line gets in the same task its start (a time, or computed from another clip: after it, during
     its fade out) and its fades; a part that would repeat the part before is decided again, never called done.
  3. Control (orchestrator): at least one gesture for a change; the project must have changed; the effect of the task
     seen when it can be (a media more, a clip more...). A second attempt only when the first did not do the task; a
     task that worked is never done again (a doubt is reported).
  4. Report (code, never the model): "Done", or "Done, except: <task> (<reason>)".
- The executor of a task:
  - gets only: the task, a short state of the project, and the cards of the tools of its groups (a few lines each:
    [tool cards](assistant-actions.md#the-tool-cards-of-the-executor));
  - answers ONE line per turn: `STEP <tool> ...`, `DONE`, `FAIL <reason>`, `ASK <question>` or `ANSWER <text>`
    (it cannot write a report);
  - acts alone: the questions of the application that have a default answer (copy a file into the project...) are
    answered by the driver itself after each step, and the end of the request says "Decisions taken by default";
    ASK only for a value missing that no tool finds ([act alone](assistant-actions.md#act-alone));
  - a step is checked by the code (tool of the task, required parameters, not a save / opening / undo / deletion the
    task does not ask), run as visible gestures, its result goes into the next turn;
  - it stops as soon as the code sees the task done (no "what next?" after an import that worked);
  - a change already done repeated again and again = nothing left to do: the task ends there (never a second attempt);
  - FAIL / DONE only after a step was tried; ASK after two steps; a task that only reads ends with ANSWER;
  - a continuation the task asks for ("add the video to the time lines") is a goal ticked by the code: DONE refused
    until done; one it does not ask for is told as NOT ASKED.
- A question for the user (a value still missing after two steps) ends the request; the next message answers it.
- A question about the application: answered from the documentation of its topics, in a few lines.
- Effect added: checked on the images without / with it; doubtful → message.
- Downloaded at the first request (asked, 4 to 18 GB, `~/3Denlive/Models/`).
- Stays loaded until another AI model needs the memory.
- Runs on the computer only.
- Other model: [Model of the AI assistant](settings-and-hdr.md#model-of-the-ai-assistant).

## Limits of the assistant

- Reads the controls of the windows (texts, help, values).
- To see: captures the monitor or the window.
- No system dialog in 3Denlive: questions, file / folder / color choosers = own windows, filled by the assistant.
- Long computations (renderings, AI) in their own windows.
- Knowledge = this folder.

## Discussions: previous, new, saved with the project

- Bar below the discussion: previous / new ("+") / next, "n / N".
- New discussion: previous exchanges forgotten.
- Saved with the project (`<project>_Assistant.json`), at each save and after each request; read at opening.
- Quit / open another project: unsaved project / discussions → save offered.
- Curved arrow right of a user message: question back into the field.
- Text selectable (double click = message), Cmd / Ctrl + C, right button menu ("Copy the whole discussion").
