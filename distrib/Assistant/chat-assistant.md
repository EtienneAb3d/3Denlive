# The chat assistant

## Where it is

Below the main toolbar: the 3De logo with a speech bubble (this documentation in the central panel; click again
to go back to the monitor), the text field (the whole width of the window) and a Stop button (red square).

## How to use it

- Click in the text field: the discussion appears over the monitor, with a greeting in the language of the
  interface. Click elsewhere: it disappears (it stays while the assistant works).
- Type a question ("How do I convert a video to 3D?") or a request ("Add Beach.mp4 to the time lines and make
  it brighter"), then Enter. Shift + Enter starts a new line of the same message (cut at the cursor). The field
  at the bottom of the discussion shows all the lines; the field of the toolbar row shows the line being typed.
  The up / down arrows go to the line before / after; Backspace at the start of a line joins it to the line
  before, Delete at its end joins the line after.
- A request is prepared in three steps: the assistant reads the documentation it needs, then computes the
  values with the tools of the application (sizes, edges, light... without changing anything; the calls are
  shown in violet), then does the gestures with those values.
- A question gets a text answer. A request gets a plan, carried out at once **on the interface only, as you would
  do it**: a violet cursor (the cursor of the assistant, besides yours) glides onto each control, a violet frame
  shows it, a ring shows each click, the texts are typed character by character, the sliders are dragged; each
  step is listed in the discussion (✓ done, ✗ failed). The assistant has no other power than these gestures.
- When something is missing (which file, which clip...), the assistant asks: answer in the field.
- Stop (or Esc in the field) interrupts the answer or the actions at once.
- The mouse wheel over the discussion scrolls back.

## The AI model of the assistant

At the start, the application chooses a Qwen3-VL model (Apache-2.0) for the computer: 8B with 20 GB of free GPU
memory, 4B with 10 GB, 2B with 6 GB; without enough GPU memory, 2B on the CPU when the computer has 12 GB of RAM
(slow). Without any, the chat is disabled (its field says why). The model is downloaded at the first request
(asked, 4 to 18 GB, into `~/3Denlive/Models/`), then loaded, and stays loaded until another AI model of the
application needs the memory. Everything runs on the computer.
The user can choose another model in the settings: see [Model of the AI assistant](settings-and-hdr.md#model-of-the-ai-assistant).

## Limits of the assistant

- It reads the controls of the windows (their texts, help, values); when it needs to see, it captures the image of
  the monitor or the whole window (a vision model), and looks at it before going on.
- 3Denlive uses no dialog of the system: its questions, file, folder and color choosers are its own windows, which
  the assistant fills itself (give it the paths of your files).
- Long computations (renderings, AI generations) run in their own windows.
- Its knowledge is this folder: improve the files to improve its answers.

## Discussions: previous, new, saved with the project

- Below the discussion, a small bar: the left arrow shows the previous discussion, the bubble with a "+" starts a
  new discussion (the assistant forgets the exchanges of the current one), the right arrow shows the next one;
  "n / N" is the position of the discussion shown. A discussion taken again goes on where it stopped.
- The discussions are saved with the project, in its folder (`<project>_Assistant.json`), at each save and after
  each request; a project saved elsewhere takes them along; they are read when the project is opened; the discussion in progress is added to them and stays shown (else its last one, or a new one). Before quitting or opening another project, 3Denlive says when the project and / or the discussions are not saved, and offers to save them.
- Right of each message of the user, the curved arrow puts the question back into the field: change it, then
  Enter to send it again.
- The text of the discussion can be selected with the mouse (double click: a whole message) and copied with
  Cmd / Ctrl + C, or with the menu of the right button (also "Copy the whole discussion").
