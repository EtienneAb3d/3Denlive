---
name: project-management
description: Rules to follow after any change of the interface or of the functions of 3Denlive (a control, a window, a processor, a gesture, a default value, a behavior). The documentation of the AI assistant (distrib/Assistant/*.md) must be adapted in the same set of changes, following its organization rules (sections, self-contained, explicit headings, links both ways, topics). Use it whenever code under src/ changes what the user sees or can do, and when editing distrib/Assistant.
---

# Project management: every change of the interface or of a function updates the Assistant documentation

3Denlive has an AI assistant that drives the interface in place of the user (`GUI/AssistantGUI`,
`GUI/AssistantDriver`). Everything it knows about the application comes from `distrib/Assistant/*.md`.
That folder is plain Markdown, copied into the deliveries and readable by the user.

If the documentation is not updated, the assistant keeps doing the old thing: it clicks controls that no longer
exist, uses wrong values, and never uses the new functions.

**Rule: any change of the interface or of the functions is not finished until the Assistant documentation
describes it.** The documentation update goes in the same set of changes as the code, together with the usual
CLAUDE.md update and version increment.

## When it applies

Any change that alters what the user sees or can do:

- **Controls and windows**
  - a control added, removed, moved or renamed: button, slider, combo, checkbox, field, menu item;
  - its help key (`tde.gui.tip(control, "Key")`) or its label;
  - a window, a panel or a dialog added or changed, or its fields.
- **Processors**
  - a new processor, or new or changed settings;
  - slider scales, default values, typical values;
  - a library folder.
- **Behavior and defaults**
  - a new function or workflow;
  - a changed default;
  - a changed order of steps, a new question of the application, a new limitation.
- **The assistant itself**
  - a gesture or an inquiry of the assistant added or changed (`AssistantDriver.execute()`,
    `AssistantInquiry.STEPS`, `AssistantGUI.POSITIONAL`).
  - Keep `assistant-actions.md` in step with `AssistantDriver.execute()`.

## Which part of the documentation to change

| Change | Where |
| --- | --- |
| A processor (new or changed) | its section in `processors-stereo.md`, `processors-colors-image.md` or `processors-composition-sound.md` (controls, help keys, slider scales, typical values, typical requests), plus its line in the table of `processors.md`, "The processors (name for `add_processor`)" |
| A control or window of the main window | its part in `interface-overview.md` (map, help keys), plus the file of that function (`medias.md`, `timelines.md`, `monitor-and-playback.md`, `projects.md`...) |
| A typical task done differently | its recipe in `recipes.md` (what the request means when the user says nothing more, the gestures in order) |
| An operation that opens, asks or closes windows, or its sequence / default answers changed | its flow in `operation-flows.md` (windows opened, questions and their default answers, messages, END state: what is left open); and `flow:` in its card of `tool-cards.md` ONLY when the executor drives it by clicks (render, AI generators, save / open): a flow on every card made the 4B worse on the executor bench (add_media, add_processor: 11 / 19 against 13 / 19), the macros say what they did in their result instead |
| A gesture or an inquiry of the assistant | `assistant-actions.md` ("Gestures on the controls", "Gestures on the parts drawn by the application", "Inquiries"): parameters, what it does, failures |
| A tool or a gesture the executor may use (a case of `AssistantDriver.execute()`, an inquiry) | its card in `tool-cards.md` (groups, one line: tool, parameters, what it does; ONE CARD = ONE USE = ONE SET OF PARAMETERS; no example with a real value, the small model copies it; `AFTER <tool>` for a precondition; `then` / `when` / `only` for a continuation), then `run_exec_bench.sh` |
| A principle of interpretation (stereo, depth, words of the user) | `stereoscopy.md`, or `recipes.md` "Understand the user" / "Order of the ways" |
| A new file | its line in the "## Table of contents" of `README.md` |
| A new kind of task | a topic in "## Topics" of `README.md`, or its sections added to the existing topic |

## Organization rules (the assistant reads sections, not files)

The assistant does not read whole files (`AssistantGUI.readDocs()`):

- It reads the **index of the sections**: the topics of `README.md`, then the title of each file and the id and
  heading of each `## ` section.
- It asks in one turn for the topics and sections it needs: `READ T1 S40 S77`.
- It may ask more before acting, or later with the step `read_doc`.

So:

1. **One subject per section (`## ` heading), self-contained.**
   - A section holds what is needed to act: controls, help keys, slider scales, typical values, gestures in order.
   - Never rely on the text of a neighboring section being read too.
   - Keep sections short: a few hundred to about 2500 characters. Split a section that grows.
2. **Headings say exactly what the section holds**, in the words of a task, a window or a processor, e.g.
   "Make a 3D object turn, change the size of a 3D object or a clip on the screen". Never "Rules", "Other",
   "Misc" or "Notes".
   - The heading is all the assistant sees in the index when it chooses.
   - Processors: `## Name — what it does`.
3. **Link the general and the specific parts both ways**, with Markdown links:
   - `[label](file.md#anchor)` points to a section. The anchor is the start of its heading's slug: lower case,
     only `a-z 0-9 space -` kept, each space turned into `-`. For example, "Settings and key frames" gives
     `#settings-and-key-frames`, and "Placer — move..." can be linked as `#placer`.
   - `[label](file.md)` points to the first section of a file.
   - The assistant receives each link as "label (section S77)" and can read that section. The same anchors work
     in the HTML pages of the user.
   - A specific part links to the general parts it relies on. For example, every processor setting that can be
     animated links to `[key frames](processors.md#settings-and-key-frames)`. The common steps of a processor
     link to `[Working in the panel of a processor](processors.md#working-in-the-panel-of-a-processor)`.
   - A general part links to the specific parts that apply it. For example, "Settings and key frames" links to
     the recipe of a change that comes and goes, and stereoscopy links to StereoAligner, Depthmap and the 3D
     object recipes.
4. **Topics** (`README.md`, "## Topics") group every section about one kind of task across files. For example,
   the 3D objects topic holds the modeler, its recipes, depth and key frames, and nothing about colors.
   - The assistant reads a whole topic at once.
   - Format: `- **name: what it covers**: [label](file.md#anchor), ...`. A link to a file without `#` means all
     of its sections.
   - When a section is added, add it to the topic(s) of its kind of task.
   - Keep each topic under about 15000 characters: the assistant reads at most `READ_MAX_CHARS` 22000 in all.
5. **The introduction of a file** (before its first `## `) is its general part. Every section of the file points
   to it automatically. Put there what is common to all the sections: the common steps, plus links to the
   general sections.
6. **Write for the assistant: plain English, concrete, telegraphic.**
   - The default model is small (Qwen3-VL-2B): minimal wording, telegraphic style, bullet lists everywhere
     (tables for controls / keys / scales). No prose paragraphs, no "the user would...", no repetition.
   - One fact per bullet; sub-bullets for details; `→` for consequences, `=` for meanings.
   - Name the gestures (`select_clip`, `add_processor name=...`, `set_value key=PlaceS value=...`), the help keys
     and the typical values.
   - Use the everyday words of the user next to the technical ones, e.g. "the board" = the cube.
   - Do not repeat the code internals: say what the user sees and does.
7. **Data given to the model costs tokens: compact formats.**
   - What the model reads (state, controls, XML of a media, results) goes through `AssistantFormat`: the controls as TSV
     (header line, merged duplicates, no help for a keyed control of the main window), the XML as `name{ key=value }`.
     Never JSON (a JSON object per control cost 108 % of the old lines, TSV 42 %).
   - Measure with the tokenizer, not in characters: `tools/assistant_bench/tokens.py` (`--log` = the parts of a real
     request of the executor; `PromptDump` writes the real state / controls). A new listing or result: measure it.
   - Budgets in characters cut at the end of a line (`AssistantFormat.cutLines()`), the open windows first.
8. **Keep the prompt of `AssistantGUI.systemPrompt()` short.**
   - Rules of interpretation and know-how go into the documentation, in a section with an explicit heading.
   - The prompt only keeps a one-line reminder of a key rule, pointing to its section.

## Tools for the computation step of the assistant (processors.Simulable)

The assistant works in three steps: documentation, computation with the tools of the application (as an MCP
server: `GUI/AssistantTools`, `AssistantGUI.decide()`), then gestures. The values are found by computation, not by
trying them on the interface.

- **A processor whose result can be computed exposes tools**: it implements `processors.Simulable`.
  - `tools()` returns `{name, arguments, what it returns}`.
  - `callTool()` computes without changing the project and without showing anything. It receives `aInput`, the
    image entering the processor at that time, computed on demand.
  - Existing implementations:
    - `Objects3D.extent` / `fit`: part of the frame, edges, depth, over a whole turn;
    - `Placer.box` / `fit`: place and size, slider S for a size;
    - `ImageParamProcessor.light`: the light of the image for slider values, generic for every processor made of
      sliders.
  - A new processor, or a new setting with a measurable effect (size, place, edges, depth, light, color,
    duration), gets its tools in the same set of changes.
  - The arguments are the values of the sliders as `set_value` takes them, so that the decided value goes
    straight into the gesture.
- **Global tools** of the application, not of a processor, go into `AssistantTools.GLOBAL` (and
  `AssistantInquiry`).
- **Documentation**: the tools of a processor are listed in its section, with an example `CALL` line. The general
  section is "The three steps of a request" in `assistant-actions.md`.

## Check before finishing

1. **Every link resolves to a section.** Run, from the root of the project:
   `python3 .claude/skills/project-management/check_links.py`. It must end with `bad 0`.
2. **The sections and topics build, with their sizes.** The index is made by `AssistantDocs.sections()` and
   `AssistantDocs.topics()`. Compile into the scratchpad (never `bin/`), then run a small class that prints:
   - the number of sections;
   - each topic with its number of sections and characters.
3. **The help keys and the action names in the docs exist in the code.** Grep the key in `src/`:
   `tip(..., "Key")`, or the case of `AssistantDriver.execute()`.
4. **A change of the AI assistant itself** (the orchestrator `GUI/AssistantPlanner`, its decisions, the executor
   `GUI/AssistantExecutor`, the cards `tool-cards.md`, the prompts, the macros of the driver it plans): run the
   regression benches before and after: `tools/assistant_bench/run_bench.sh 4B-4bit` (the plans of the requests) and
   `tools/assistant_bench/run_exec_bench.sh 4B-4bit` (the executor alone on a simulated application: protocol, choice of
   the tools, recovery, questions), and compare the counts. A measure on real data decides a formulation (a small
   model judges badly the results or each tool, well a choice between concrete states of the request). Fix the general cause of a failure, never the one
   request (add a case to `cases.json` for a new kind of request, several languages).
5. **The usual rules of the project, in the same set of changes:**
   - CLAUDE.md updated;
   - the last number of `VERSION.txt` incremented once (read the file in the same command);
   - new language keys added to the 6 `res/lngs/<LNG>.xml` files.
