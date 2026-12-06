package com.cubaix.TDenlive.GUI;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.eclipse.swt.SWT;
import org.eclipse.swt.custom.CLabel;
import org.eclipse.swt.layout.GridData;
import org.eclipse.swt.layout.GridLayout;
import org.eclipse.swt.widgets.Composite;
import com.cubaix.TDenlive.GUI.AppMessageBox;
import org.eclipse.swt.widgets.Text;

import com.cubaix.TDenlive.TDenlive;
import com.cubaix.TDenlive.ai.Assistant;
import com.cubaix.TDenlive.ai.PythonAI;
import com.cubaix.TDenlive.depth.DepthModel;
import com.cubaix.TDenlive.model3d.Gltf;

/**
 * AI assistant of the main window: a row below the main toolbar with the chat icon (3De logo with a speech bubble:
 * shows the documentation of the assistant, AssistantDocs, in the central panel), a text field the whole width of
 * the window where the user types a request, and a Stop button.
 * At the start, the Qwen3-VL model suited to the machine is chosen (Assistant.choose(), in a thread); none: the
 * field and Stop are disabled. The field focused shows the discussion over the monitor (AssistantOverlay), with a
 * greeting in the language of the interface; the focus lost hides it (unless the assistant is working).
 * A request (Enter) loads the model (downloaded first, asked) and runs in a thread (run()): the model chooses the
 * files of the documentation that help (README.md, its table of contents), then, with them, the state of the project
 * and the controls of the windows (AssistantDriver.snapshot()), answers in a compact line format: an answer (help), a
 * question (the request is not clear) or a plan of actions, carried out step by step by AssistantDriver with the
 * cursor of the assistant (AssistantCursor) moving onto each target; the result of the steps goes back to the model
 * when it asked to look again ("then": "look") or when a step failed (at most MAX_ROUNDS). Stop ends the generation
 * and the plan at once. The object lives as long as the application: the language rebuild of the window only
 * creates the row again (createBar()), the discussion is kept.
 */
public class AssistantGUI {
	static final int MAX_ROUNDS = 6;
	//Messages of the conversation given to the model
	static final int HISTORY = 16;
	//Pause after each step (the interface updates, the user follows it)
	static final long STEP_PAUSE_MS = 600;
	//Documentation files always given to the model (actions, typical tasks, controls)
	//Sections always given to the model when it acts: the gestures it can do (file, start of the heading)
	static final String[][] ALWAYS = {{"assistant-actions.md", "Gestures on the controls"},
			{"assistant-actions.md", "Gestures on the parts drawn"}, {"assistant-actions.md", "Check a change"}};
	//Reading of the documentation before acting: turns of choice, sections per turn, characters read in all
	static final int READ_ROUNDS = 4;
	static final int READ_PER_ROUND = 4;
	static final int READ_MAX_CHARS = 22000;
	//Characters of a documentation file given at most

	final TDenlive tde;
	Composite bar = null;
	CLabel icon = null;
	Text text = null;
	CLabel stop = null;
	final AssistantOverlay overlay;
	final AssistantCursor cursor;
	final AssistantDriver driver;
	final AssistantInquiry inquiry;
	//The application as a server of tools (phase 2: compute before acting)
	AssistantTools tools;
	//Model for this machine: null while it is chosen
	volatile Assistant.Choice choice = null;
	Assistant model = null;
	boolean downloadConfirmed = false;
	//Conversation for the model: {role, text}
	//Conversation of the discussion shown, given to the model (that of the discussion: replaced when another is shown)
	List<String[]> history = new ArrayList<String[]>();

	/** A discussion: its messages shown, and its conversation for the model */
	static class Discussion {
		long created = System.currentTimeMillis();
		List<AssistantOverlay.Msg> msgs = new ArrayList<AssistantOverlay.Msg>();
		List<String[]> history = new ArrayList<String[]>();

		/** Something asked in it (the greeting alone is not a discussion) */
		boolean hasContent() {
			for(AssistantOverlay.Msg aM : msgs) {
				if(aM.kind == AssistantOverlay.USER) {
					return true;
				}
			}
			return false;
		}
	}
	//The discussions of the project (saved in its folder, DISCUSSIONS_SUFFIX), the one shown
	final List<Discussion> discussions = new ArrayList<Discussion>();
	int current = -1;
	static final String DISCUSSIONS_SUFFIX = "_Assistant.json";
	volatile boolean busy = false;
	volatile boolean stopRequested = false;
	boolean shellListeners = false;
	//The documentation is the page shown in the central panel
	boolean docsShown = false;

	public AssistantGUI(TDenlive aTDe) {
		tde = aTDe;
		overlay = new AssistantOverlay(aTDe);
		newDiscussion();
		//A click of the user on another part of the interface than the chat (its row, its discussion): the
		//discussion is hidden. Not while the assistant works: its own gestures are mouse events too
		org.eclipse.swt.widgets.Display.getCurrent().addFilter(SWT.MouseDown, e -> {
			if(busy || !overlay.isShown() || !(e.widget instanceof org.eclipse.swt.widgets.Control)) {
				return;
			}
			org.eclipse.swt.widgets.Control aC = (org.eclipse.swt.widgets.Control)e.widget;
			if(aC.isDisposed() || aC.getShell().getData(AssistantDriver.OWN) != null) {
				return;
			}
			for(org.eclipse.swt.widgets.Control aP = aC;aP != null;aP = aP.getParent()) {
				if(aP == bar) {
					return;
				}
			}
			overlay.hide();
		});
		overlay.nav = new AssistantOverlay.Nav() {
			public boolean busy() {
				return busy;
			}
			public int index() {
				return current;
			}
			public int count() {
				return discussions.size();
			}
			public boolean canNew() {
				return discussions.get(current).hasContent();
			}
			public void previous() {
				showDiscussion(current-1);
			}
			public void next() {
				showDiscussion(current+1);
			}
			public void newDiscussion() {
				AssistantGUI.this.newDiscussion();
				showOverlay();
				focusField();
			}
			public void reuse(String aText) {
				if(text != null && !text.isDisposed()) {
					text.setText(aText);
					focusField();
					text.setSelection(aText.length());
				}
			}
			public List<String> inputLines() {
				return inputLines;
			}
			public int inputCurrent() {
				return inputCur;
			}
			public String inputText() {
				return text == null || text.isDisposed() ? "" : text.getText();
			}
			public String inputHint() {
				return text == null || text.isDisposed() ? null : text.getMessage();
			}
			public int inputCaret() {
				return text == null || text.isDisposed() ? 0 : text.getCaretPosition();
			}
			public boolean inputEnabled() {
				return text != null && !text.isDisposed() && text.isEnabled();
			}
			public boolean inputFocused() {
				return text != null && !text.isDisposed() && text.isFocusControl();
			}
			public void focusInput() {
				if(inputEnabled()) {
					//The main window brought to the front (the application may be in the background), unless a modal
					//window of the application holds the keyboard
					org.eclipse.swt.widgets.Shell aA = tde.gui.display.getActiveShell();
					if(aA != tde.gui.shell && (aA == null || (aA.getStyle() & (SWT.APPLICATION_MODAL | SWT.PRIMARY_MODAL | SWT.SYSTEM_MODAL)) == 0)) {
						tde.gui.shell.forceActive();
					}
					focusField();
					text.setSelection(text.getText().length());
					overlay.redraw();
				}
			}
			public void toggleDocs() {
				AssistantGUI.this.toggleDocs();
			}
			public void stop() {
				if(busy) {
					AssistantGUI.this.stop();
				}
			}
		};
		cursor = new AssistantCursor(aTDe);
		driver = new AssistantDriver(aTDe);
		inquiry = new AssistantInquiry(aTDe);
		tools = new AssistantTools(aTDe, inquiry);
		//Its gestures shown by its cursor, stopped by Stop, its notes in the discussion
		driver.setVisual(cursor, () -> stopRequested, aMsg -> say(AssistantOverlay.INFO, aMsg));
	}

	//Lines typed with Shift + Enter before the line of the field (shown in the field of the discussion)
	//The other lines of the message (Shift + Enter), the line of the field being the line inputCur among them: the
	//field shows the line being typed, the arrows up / down change it (the field of the discussion shows them all)
	final List<String> inputLines = new ArrayList<String>();
	int inputCur = 0;
	boolean shiftEnter = false;

	/** The whole message: the other lines with the line of the field at its place */
	List<String> allInputLines() {
		List<String> aAll = new ArrayList<String>(inputLines);
		aAll.add(Math.max(0, Math.min(inputCur, aAll.size())), text == null || text.isDisposed() ? "" : text.getText());
		return aAll;
	}

	/** The field on another line of the message (aTo), the caret at the same column */
	void switchLine(int aTo,int aCaret) {
		String aCur = text.getText();
		String aNew = inputLines.remove(aTo < inputCur ? aTo : aTo-1);
		inputLines.add(aTo < inputCur ? aTo : aTo-1, aCur);
		inputCur = aTo;
		text.setText(aNew);
		text.setSelection(Math.min(aCaret, aNew.length()));
		overlay.refresh();
	}

	public Text field() {
		return text;
	}

	public boolean isBusy() {
		return busy;
	}

	// ---------------------------------------------------------------- the row of the chat

	/**
	 * The row below the main toolbar (again after a rebuild of the window)
	 */
	public void createBar(Composite aParent) {
		TDeGUI g = tde.gui;
		bar = new Composite(aParent, SWT.NONE);
		//Not among the controls the assistant drives
		bar.setData(AssistantDriver.OWN, Boolean.TRUE);
		GridData aGD = new GridData(GridData.FILL_HORIZONTAL);
		bar.setLayoutData(aGD);
		g.applyColorFont(bar);
		GridLayout aGL = new GridLayout(3, false);
		aGL.marginHeight = 2;
		aGL.marginWidth = 0;
		aGL.horizontalSpacing = 4;
		bar.setLayout(aGL);

		icon = new CLabel(bar, SWT.NONE);
		icon.setImage(g.imgsSwt.getIcon("assistantChat.png"));
		icon.setAlignment(SWT.CENTER);
		GridData aIGD = new GridData(GridData.VERTICAL_ALIGN_CENTER);
		aIGD.widthHint = 32;
		aIGD.heightHint = g.h(26);
		icon.setLayoutData(aIGD);
		g.applyColorFont(icon);
		icon.setToolTipText(g.lngs.get("Assistant.TipChat"));
		icon.addListener(SWT.MouseDown, e -> {
			if(e.button == 1) {
				toggleDocs();
			}
		});

		text = new Text(bar, SWT.SINGLE | SWT.BORDER);
		GridData aTGD = new GridData(GridData.FILL_HORIZONTAL | GridData.VERTICAL_ALIGN_CENTER);
		text.setLayoutData(aTGD);
		text.addListener(SWT.FocusIn, e -> {
			showOverlay();
			overlay.redraw();
		});
		text.addListener(SWT.FocusOut, e -> {
			overlay.redraw();
			g.display.asyncExec(this::hideIfIdle);
		});
		//The field mirrored at the bottom of the discussion: its text and caret
		text.addListener(SWT.Modify, e -> overlay.redraw());
		text.addListener(SWT.KeyUp, e -> overlay.redraw());
		text.addListener(SWT.MouseUp, e -> overlay.redraw());
		text.addListener(SWT.DefaultSelection, e -> {
			if(shiftEnter) {
				shiftEnter = false;
				return;
			}
			submit();
		});
		text.addListener(SWT.KeyDown, e -> {
			//Shift + Enter: a new line, shown in the field of the discussion only (the field of the row stays on one
			//line: the line typed goes above it in the discussion)
			if((e.keyCode == SWT.CR || e.keyCode == SWT.KEYPAD_CR) && (e.stateMask & SWT.SHIFT) != 0) {
				e.doit = false;
				shiftEnter = true;
				//The line cut at the caret: the part before stays as a line, the field goes on with the part after
				String aT = text.getText();
				int aP = Math.max(0, Math.min(aT.length(), text.getCaretPosition()));
				inputLines.add(inputCur, aT.substring(0, aP));
				inputCur++;
				text.setText(aT.substring(aP));
				text.setSelection(0);
				showOverlay();
				overlay.refresh();
				g.display.asyncExec(() -> shiftEnter = false);
				return;
			}
			//Up / down: the line before / after in the field
			if(e.keyCode == SWT.ARROW_UP && inputCur > 0) {
				e.doit = false;
				switchLine(inputCur-1, text.getCaretPosition());
				return;
			}
			if(e.keyCode == SWT.ARROW_DOWN && inputCur < inputLines.size()) {
				e.doit = false;
				switchLine(inputCur+1, text.getCaretPosition());
				return;
			}
			//Backspace at the start of a line: joined to the line before
			if(e.keyCode == SWT.BS && inputCur > 0 && text.getCaretPosition() == 0 && text.getSelectionCount() == 0) {
				e.doit = false;
				String aPrev = inputLines.remove(inputCur-1);
				inputCur--;
				String aT = text.getText();
				text.setText(aPrev+aT);
				text.setSelection(aPrev.length());
				overlay.refresh();
				return;
			}
			//Delete at the end of a line: the line after joined to it
			if(e.keyCode == SWT.DEL && inputCur < inputLines.size() && text.getCaretPosition() == text.getText().length()
					&& text.getSelectionCount() == 0) {
				e.doit = false;
				String aT = text.getText();
				String aNext = inputLines.remove(inputCur);
				text.setText(aT+aNext);
				text.setSelection(aT.length());
				overlay.refresh();
				return;
			}
			//Cmd / Ctrl + C without text selected in the field: the text selected in the discussion
			if((e.stateMask & SWT.MOD1) != 0 && (e.keyCode == 'c' || e.keyCode == 'C') && text.getSelectionCount() == 0
					&& overlay.isShown() && overlay.copySelection()) {
				e.doit = false;
				return;
			}
			if(e.keyCode == SWT.ESC) {
				if(busy) {
					stop();
				}
				else {
					overlay.hide();
				}
			}
		});

		stop = new CLabel(bar, SWT.NONE);
		stop.setAlignment(SWT.CENTER);
		GridData aSGD = new GridData(GridData.VERTICAL_ALIGN_CENTER);
		aSGD.widthHint = 32;
		aSGD.heightHint = g.h(26);
		stop.setLayoutData(aSGD);
		g.applyColorFont(stop);
		stop.setToolTipText(g.lngs.get("Assistant.TipStop"));
		stop.addListener(SWT.MouseDown, e -> {
			if(e.button == 1 && busy) {
				stop();
			}
		});
		updateState();

		if(!shellListeners) {
			shellListeners = true;
			g.shell.addListener(SWT.Move, e -> overlay.refresh());
			g.shell.addListener(SWT.Resize, e -> overlay.refresh());
			g.shell.addListener(SWT.Iconify, e -> {
				overlay.hide();
				cursor.hide();
			});
			g.shell.addListener(SWT.Activate, e -> {
				if(busy || (text != null && !text.isDisposed() && text.isFocusControl())) {
					showOverlay();
				}
			});
			g.shell.addListener(SWT.Dispose, e -> {
				overlay.dispose();
				cursor.dispose();
				if(model != null) {
					model.close();
				}
			});
			detect();
		}
	}

	/**
	 * After the creation of the central panel (createContents()): the overlay follows its size
	 */
	public void followPanel(Composite aPanel) {
		aPanel.addListener(SWT.Resize, e -> overlay.refresh());
	}

	/**
	 * The model of this machine chosen in a thread (nvidia-smi...), then the field enabled or not
	 */
	void detect() {
		Thread aT = new Thread(() -> {
			Assistant.Choice aC;
			try {
				aC = Assistant.choose(tde.tdeDir, tde.config.aiAssistantModel);
			}
			catch(Throwable t) {
				t.printStackTrace(System.err);
				aC = null;
			}
			Assistant.Choice aF = aC;
			if(tde.gui.display.isDisposed()) {
				return;
			}
			tde.gui.display.asyncExec(() -> {
				choice = aF != null ? aF : new Assistant.Choice(null, Assistant.NO_PYTHON);
				updateState();
			});
		}, "Assistant model choice");
		aT.setDaemon(true);
		aT.start();
	}

	/**
	 * The model of the settings changed (SettingsGUI, UI thread): chosen again; the model loaded is unloaded now when
	 * no request runs, else at the next request (ensureModel())
	 */
	public void modelChanged() {
		Assistant.reset();
		choice = null;
		downloadConfirmed = false;
		if(!busy && model != null) {
			Assistant aM = model;
			model = null;
			new Thread(aM::close, "Assistant model unloaded").start();
		}
		updateState();
		detect();
	}

	/**
	 * The model chosen now (null: not known yet / none)
	 */
	public Assistant.Model chosenModel() {
		Assistant.Choice aC = choice;
		return aC == null ? null : aC.model;
	}

	boolean available() {
		Assistant.Choice aC = choice;
		return aC != null && aC.model != null;
	}

	/**
	 * Field, its hint and help, Stop, as the state (UI thread)
	 */
	void updateState() {
		if(text == null || text.isDisposed()) {
			return;
		}
		Lngs l = new Lngs();
		Assistant.Choice aC = choice;
		if(aC == null) {
			text.setEnabled(false);
			text.setMessage(l.get("Assistant.Detecting"));
			text.setToolTipText(null);
		}
		else if(aC.model == null) {
			text.setEnabled(false);
			text.setMessage(l.get("Assistant.Unavailable"));
			text.setToolTipText(Assistant.NO_PYTHON.equals(aC.reason) ? l.get("Assistant.NoPython")
					: l.get("Assistant.NoMemory").replace("%GPU%", DepthModel.gb(Assistant.MODELS[Assistant.MODELS.length-1].gpuMemory()))
						.replace("%RAM%", DepthModel.gb(12L*1024*1024*1024)));
		}
		else {
			text.setEnabled(true);
			text.setMessage(l.get("Assistant.Hint"));
			String aModel = aC.model.repo.replaceAll("^.*/", "");
			text.setToolTipText((aC.onGpu() ? l.get("Assistant.ModelGpu") : l.get("Assistant.ModelCpu")).replace("%MODEL%", aModel));
		}
		stop.setImage(tde.gui.imgsSwt.getIcon(busy ? "assistantStop.png" : "assistantStopOff.png"));
		overlay.redraw();
		stop.setEnabled(busy);
	}

	/** Language entries */
	class Lngs {
		String get(String aKey) {
			return tde.gui.lngs.get(aKey);
		}
	}

	void focusField() {
		if(text != null && !text.isDisposed()) {
			text.setFocus();
		}
	}

	/**
	 * A new empty discussion shown (the last one when it is still empty); the empty ones elsewhere removed
	 */
	void newDiscussion() {
		discussions.removeIf(d -> !d.hasContent() && (current < 0 || d != discussions.get(current)));
		Discussion aD = !discussions.isEmpty() && !discussions.get(discussions.size()-1).hasContent()
				? discussions.get(discussions.size()-1) : new Discussion();
		if(!discussions.contains(aD)) {
			discussions.add(aD);
		}
		showDiscussion(discussions.indexOf(aD));
	}

	/** The discussion aI shown, its conversation given to the model at the next request */
	void showDiscussion(int aI) {
		if(busy || aI < 0 || aI >= discussions.size()) {
			return;
		}
		Discussion aOld = current >= 0 && current < discussions.size() ? discussions.get(current) : null;
		current = aI;
		Discussion aD = discussions.get(aI);
		history = aD.history;
		overlay.setMessages(aD.msgs);
		//An empty discussion left: removed
		if(aOld != null && aOld != aD && !aOld.hasContent() && discussions.size() > 1) {
			discussions.remove(aOld);
			current = discussions.indexOf(aD);
		}
		if(overlay.isShown()) {
			showOverlay();
		}
	}

	/** File of the discussions of the project (null: never saved) */
	File discussionsFile() {
		if(tde.projectDir == null || tde.projectName == null) {
			return null;
		}
		return new File(tde.projectDir, tde.projectName.replaceAll("(?i)[.]3de$", "")+DISCUSSIONS_SUFFIX);
	}

	static String json(String aS) {
		StringBuilder aSB = new StringBuilder("\"");
		for(char c : (aS == null ? "" : aS).toCharArray()) {
			switch(c) {
			case '"': aSB.append("\\\""); break;
			case '\\': aSB.append("\\\\"); break;
			case '\n': aSB.append("\\n"); break;
			case '\r': aSB.append("\\r"); break;
			case '\t': aSB.append("\\t"); break;
			default:
				if(c < 0x20) {
					aSB.append(String.format("\\u%04x", (int)c));
				}
				else {
					aSB.append(c);
				}
			}
		}
		return aSB.append('"').toString();
	}

	/**
	 * The discussions written into the folder of the project (at each save of the project: a project saved
	 * elsewhere takes them along; and at the end of each request of a saved project). UI thread.
	 */
	public void saveDiscussions() {
		File aF = discussionsFile();
		if(aF == null) {
			return;
		}
		String aJson = discussionsJson();
		try {
			if(aJson == null) {
				//Nothing asked: no file (an old one removed)
				if(aF.exists()) {
					aF.delete();
				}
			}
			else {
				java.nio.file.Files.write(aF.toPath(), aJson.getBytes(java.nio.charset.StandardCharsets.UTF_8));
			}
			savedJson = aJson;
			savedFile = aF;
		}
		catch(Throwable t) {
			t.printStackTrace(System.err);
		}
	}

	//Last discussions written (or read), and their file: what is not saved differs
	String savedJson = null;
	File savedFile = null;

	/**
	 * Discussions not saved: something asked and the project never saved, or changed since they were written into
	 * the folder of the project
	 */
	public boolean discussionsUnsaved() {
		String aJson = discussionsJson();
		if(aJson == null) {
			return false;
		}
		File aF = discussionsFile();
		return aF == null || !aF.equals(savedFile) || !aJson.equals(savedJson);
	}

	/** The discussions in JSON, null when nothing was asked */
	String discussionsJson() {
		StringBuilder aSB = new StringBuilder("{\"discussions\": [\n");
		boolean aFirst = true;
		for(Discussion aD : discussions) {
			if(!aD.hasContent()) {
				continue;
			}
			aSB.append(aFirst ? "" : ",\n").append("{\"created\": ").append(aD.created).append(", \"messages\": [");
			aFirst = false;
			for(int i = 0;i < aD.msgs.size();i++) {
				AssistantOverlay.Msg aM = aD.msgs.get(i);
				aSB.append(i > 0 ? ", " : "").append("{\"kind\": ").append(aM.kind).append(", \"text\": ").append(json(aM.text)).append("}");
			}
			aSB.append("], \"history\": [");
			for(int i = 0;i < aD.history.size();i++) {
				String[] aH = aD.history.get(i);
				aSB.append(i > 0 ? ", " : "").append("[").append(json(aH[0])).append(", ").append(json(aH[1])).append("]");
			}
			aSB.append("]}");
		}
		aSB.append("\n]}\n");
		return aFirst ? null : aSB.toString();
	}

	/**
	 * The discussions of the project just opened (its file, else none), the last one shown (a new empty one when
	 * there is none). UI thread.
	 */
	@SuppressWarnings("unchecked")
	public void loadDiscussions() {
		if(busy) {
			//A project opened by the assistant itself: read at the end of the request, its discussion kept
			loadPending = true;
			return;
		}
		//The discussion in progress goes on in the project opened: added to its discussions (what the user was doing
		//when opening it is not lost)
		Discussion aKeep = current >= 0 && current < discussions.size() && discussions.get(current).hasContent()
				? discussions.get(current) : null;
		discussions.clear();
		current = -1;
		File aF = discussionsFile();
		if(aF != null && aF.isFile()) {
			try {
				Object aO = com.cubaix.TDenlive.model3d.Gltf.Json.parse(new String(java.nio.file.Files.readAllBytes(aF.toPath()),
						java.nio.charset.StandardCharsets.UTF_8));
				for(Object aDO : (List<Object>)((Map<String,Object>)aO).get("discussions")) {
					Map<String,Object> aDM = (Map<String,Object>)aDO;
					Discussion aD = new Discussion();
					if(aDM.get("created") instanceof Number) {
						aD.created = ((Number)aDM.get("created")).longValue();
					}
					for(Object aMO : (List<Object>)aDM.get("messages")) {
						Map<String,Object> aMM = (Map<String,Object>)aMO;
						aD.msgs.add(new AssistantOverlay.Msg(((Number)aMM.get("kind")).intValue(), String.valueOf(aMM.get("text"))));
					}
					Object aHO = aDM.get("history");
					if(aHO instanceof List) {
						for(Object aH : (List<Object>)aHO) {
							List<Object> aHL = (List<Object>)aH;
							aD.history.add(new String[] {String.valueOf(aHL.get(0)), String.valueOf(aHL.get(1))});
						}
					}
					if(aD.hasContent()) {
						discussions.add(aD);
					}
				}
				System.err.println("Assistant: "+discussions.size()+" discussion(s) read from "+aF);
			}
			catch(Throwable t) {
				System.err.println("Assistant: discussions of "+aF+" not read");
				t.printStackTrace(System.err);
			}
		}
		savedJson = discussionsJson();
		savedFile = discussionsFile();
		if(aKeep != null) {
			//The same project opened again: its version read replaced by the one in progress (not doubled)
			long aCreated = aKeep.created;
			discussions.removeIf(d -> d.created == aCreated);
			discussions.add(aKeep);
			showDiscussion(discussions.size()-1);
			saveDiscussions();
			return;
		}
		//The last discussion of the project shown, a new one when it has none
		if(!discussions.isEmpty()) {
			showDiscussion(discussions.size()-1);
			return;
		}
		newDiscussion();
	}
	//A project opened while the assistant worked: its discussions read at the end (the discussion of the request
	//kept, added to them)
	boolean loadPending = false;

	void showOverlay() {
		if(overlay.msgs.isEmpty()) {
			overlay.add(AssistantOverlay.ASSISTANT, tde.gui.lngs.get("Assistant.Greeting"));
		}
		overlay.show();
	}

	/**
	 * After the focus left the field: hidden only when another control of the application has the focus (a click
	 * outside the application, or on a button that takes no focus, as the copy of illustrations, keeps it)
	 */
	void hideIfIdle() {
		if(busy || text == null || text.isDisposed() || text.isFocusControl()) {
			return;
		}
		org.eclipse.swt.widgets.Display aD = tde.gui.display;
		if(aD.getActiveShell() == null) {
			return;
		}
		org.eclipse.swt.widgets.Control aF = aD.getFocusControl();
		if(aF == null || aF.isDisposed() || aF.getShell().getData(AssistantDriver.OWN) != null) {
			return;
		}
		overlay.hide();
	}

	// ---------------------------------------------------------------- documentation

	/**
	 * The documentation in the central panel, or the monitor again when it is shown
	 */
	void toggleDocs() {
		TDeGUI g = tde.gui;
		boolean aBrowser = g.browserGUI != null && !g.browserGUI.container.isDisposed() && g.browserGUI.container.isVisible();
		if(docsShown && aBrowser) {
			docsShown = false;
			g.setMultiMonitorPanel(TDeGUI.MULTIMONITORPANEL_MONITOR);
			return;
		}
		showDocs();
	}

	/**
	 * README.md of the Assistant folder (and the pages it links to) rendered in HTML in the central panel
	 */
	public void showDocs() {
		File aPage = AssistantDocs.render(new File(tde.tdeDir, "AssistantDoc"));
		if(aPage == null) {
			AppMessageBox aMB = new AppMessageBox(tde.gui.shell, SWT.ICON_WARNING | SWT.OK);
			aMB.setMessage(tde.gui.lngs.get("Assistant.NoDocs")+"\n"+AssistantDocs.dir());
			aMB.open();
			return;
		}
		docsShown = true;
		tde.gui.setMultiMonitorPanel(TDeGUI.MULTIMONITORPANEL_BROWSER, aPage.toURI().toString());
	}

	// ---------------------------------------------------------------- requests

	void submit() {
		if(text == null || text.isDisposed() || !available()) {
			return;
		}
		//The lines typed with Shift + Enter, then the line of the field
		List<String> aAll = allInputLines();
		String aPrompt = String.join("\n", aAll).trim();
		if(aPrompt.isEmpty()) {
			return;
		}
		showOverlay();
		if(busy) {
			overlay.add(AssistantOverlay.INFO, tde.gui.lngs.get("Assistant.Busy"));
			return;
		}
		text.setText("");
		inputLines.clear();
		inputCur = 0;
		overlay.add(AssistantOverlay.USER, aPrompt);
		busy = true;
		stopRequested = false;
		updateState();
		Thread aT = new Thread(() -> run(aPrompt), "Assistant");
		aT.setDaemon(true);
		aT.start();
	}

	/**
	 * Stop button: the generation and the plan in progress stopped
	 */
	public void stop() {
		if(!busy) {
			return;
		}
		stopRequested = true;
		if(model != null) {
			model.stopRequest();
		}
		cursor.hide();
		overlay.setStatus(tde.gui.lngs.get("Assistant.Stopping"));
	}

	void ui(Runnable aR) {
		if(!tde.gui.display.isDisposed()) {
			tde.gui.display.asyncExec(() -> {
				if(!tde.gui.shell.isDisposed()) {
					aR.run();
				}
			});
		}
	}

	void say(int aKind,String aText) {
		Assistant.log("SHOWN IN THE CHAT", aText);
		ui(() -> {
			overlay.add(aKind, aText);
			if(busy) {
				overlay.show();
			}
		});
	}

	void sayKey(int aKind,String aKey) {
		say(aKind, tde.gui.lngs.get(aKey));
	}

	//Time without a long computation before the next step (one may start just after another: the media loaded,
	//then its work copies)
	static final long IDLE_STABLE_MS = 1500;

	/**
	 * The long computation in progress (language key of its name, and its detail), else null. Any thread.
	 */
	String[] busyWork() throws Exception {
		//What really runs, the most precise first (the loading of a video is mostly: its copy into the project
		//folder, its sound decoded, then its work copies made)
		String aImporting = com.cubaix.TDenlive.utils.ProjectFiles.importing;
		if(aImporting != null) {
			return new String[] {"Assistant.WaitImport", " ("+aImporting+")"};
		}
		int aCopies = Math.max(com.cubaix.TDenlive.ffmpeg.VideoReader.workCopiesInProgress(),
				com.cubaix.TDenlive.ffmpeg.FfmpegTranscoder.activeCount());
		if(aCopies > 0) {
			long[] aP = com.cubaix.TDenlive.ffmpeg.FfmpegTranscoder.workCopyProgress();
			return new String[] {"Assistant.WaitWorkCopies", " ("+aCopies+(aP != null && aP[1] > 0 ? ", "+(100*aP[0]/aP[1])+" %" : "")+")"};
		}
		if(com.cubaix.TDenlive.ffmpeg.AudioReader.DECODING.get() > 0) {
			return new String[] {"Assistant.WaitSound", ""};
		}
		if(DepthmapConvertGUI.running) {
			return new String[] {"Assistant.WaitDepth", ""};
		}
		if(SceneConvertGUI.running) {
			return new String[] {"Assistant.WaitScenes", ""};
		}
		if(MontageRenderGUI.isRunning() || RangeClipGUI.running != null
				|| com.cubaix.TDenlive.processors.Inpainting.Precomputer.rendering) {
			return new String[] {"Assistant.WaitRendering", ""};
		}
		if(com.cubaix.TDenlive.model3d.SmartFill.isComputing()) {
			return new String[] {"Assistant.WaitFilling", ""};
		}
		if(com.cubaix.TDenlive.processors.InpaintVideos.restoring) {
			return new String[] {"Assistant.WaitRestoring", ""};
		}
		Boolean aUi = driver.ui(() -> (tde.gui.monitorGUI != null && tde.gui.monitorGUI.isRenderingOutput())
				|| tde.gui.isWaitCursor());
		if(aUi != null && aUi) {
			return new String[] {"Assistant.WaitLoading", ""};
		}
		return null;
	}

	/**
	 * Waits until no long computation runs (IDLE_STABLE_MS in a row), the status line saying which one; Stop ends the
	 * wait. Returns what was waited for (English, for the model), else null.
	 */
	//The messages with only OK closed during waitIdle() (a loading may show one, and waits for it: the wait never
	//ended), said with the result of the step
	final List<String> idleMessages = new ArrayList<String>();

	String waitIdle() throws Exception {
		idleMessages.clear();
		String aWaited = null;
		long aIdleSince = -1;
		long aStart = System.currentTimeMillis();
		while(!stopRequested) {
			//A message of the application with only OK (it blocks the loading in progress): read and closed; a
			//question for the user: its answer waited for
			List<String> aShown = driver.closeInfoMessages();
			if(!aShown.isEmpty()) {
				idleMessages.addAll(aShown);
				Assistant.log("MESSAGE CLOSED (while waiting)", String.join("\n", aShown));
			}
			driver.waitUserDecision();
			String[] aB = busyWork();
			long aNow = System.currentTimeMillis();
			if(aB == null) {
				if(aWaited == null) {
					//Nothing started by the step: no stability wait
					break;
				}
				if(aIdleSince < 0) {
					aIdleSince = aNow;
				}
				if(aNow-aIdleSince >= IDLE_STABLE_MS) {
					break;
				}
			}
			else {
				aIdleSince = -1;
				String aName = com.cubaix.TDenlive.res.Lngs.text("EN", aB[0]);
				if(aWaited == null) {
					aWaited = aName;
				}
				else if(!aWaited.contains(aName)) {
					aWaited += ", "+aName;
				}
				status(tde.gui.lngs.get(aB[0])+aB[1]+" - "+((aNow-aStart)/1000)+" s");
			}
			Thread.sleep(500);
		}
		status(null);
		return aWaited;
	}

	//Steps done / failed in a request that ended with a question of the assistant: carried to the answer of the user
	List<String> carryDone = new ArrayList<String>();
	java.util.Set<String> carryFailed = new java.util.HashSet<String>();
	List<String> carryFailedText = new ArrayList<String>();

	//Requests to the model (VLM) in the request of the user in progress: shown in the status "thinking"
	volatile int vlmCalls = 0;

	/** "The assistant is thinking... (step n)" */
	String thinking() {
		return tde.gui.lngs.get("Assistant.Thinking")+" ("+tde.gui.lngs.get("Assistant.VlmStep").replace("%N%", ""+vlmCalls)+")";
	}

	void status(String aText) {
		ui(() -> overlay.setStatus(aText));
	}

	/** Progress of the downloads and of the model: the status line */
	final PythonAI.Progress progress = new PythonAI.Progress() {
		@Override
		public void status(String aKey,String aDetail,long aDone,long aTotal) {
			String aS = "Assistant.Thinking".equals(aKey) && vlmCalls > 0 ? thinking() : tde.gui.lngs.get(aKey);
			if(aKey.startsWith("Assistant.Downloading") && aDetail != null) {
				aS += " "+aDetail;
			}
			//Tokens generated: no percentage (the answer ends before the maximum)
			if(aTotal > 0 && !"Assistant.Thinking".equals(aKey)) {
				aS += " "+(int)(100*aDone/Math.max(1, aTotal))+" %";
			}
			AssistantGUI.this.status(aS);
		}

		@Override
		public boolean isCanceled() {
			return stopRequested;
		}
	};

	/**
	 * The model downloaded (asked) and loaded (worker thread)
	 * @return false if refused / stopped
	 */
	boolean ensureModel() throws Exception {
		Assistant.Choice aC = choice;
		if(aC == null || aC.model == null) {
			return false;
		}
		if(model != null && model.getModel() != aC.model) {
			//Another model chosen in the settings
			model.close();
			model = null;
		}
		if(model == null) {
			model = new Assistant(tde.tdeDir, aC, progress);
		}
		model.setProgress(progress);
		long aBytes = model.bytesToInstall();
		if(aBytes > 0 && !downloadConfirmed) {
			boolean[] aYes = {false};
			tde.gui.display.syncExec(() -> {
				AppMessageBox aMB = new AppMessageBox(tde.gui.shell, SWT.ICON_QUESTION | SWT.YES | SWT.NO);
				aMB.setMessage(tde.gui.lngs.get("Assistant.DownloadAsk")
						.replace("%MODEL%", aC.model.repo.replaceAll("^.*/", ""))
						.replace("%SIZE%", DepthModel.gb(aBytes))
						.replace("%DIR%", DepthModel.getModelsDir(tde.tdeDir).getAbsolutePath()));
				aYes[0] = aMB.open() == SWT.YES;
			});
			if(!aYes[0]) {
				sayKey(AssistantOverlay.INFO, "Assistant.DownloadRefused");
				return false;
			}
			downloadConfirmed = true;
		}
		if(!model.isStarted()) {
			status(tde.gui.lngs.get("Assistant.Starting"));
		}
		return model.start() && !stopRequested;
	}

	static final String[][] LANGUAGE_NAMES = {{"EN", "English"}, {"FR", "French"}, {"DE", "German"}, {"ES", "Spanish"},
			{"IT", "Italian"}, {"PT", "Portuguese"}};

	//The sentence of the example of ACTIONS, in the language of the user (an English example made the model write
	//its sentences in English)
	static final String[][] EXAMPLE_SENTENCES = {{"EN", "I add the video and convert it to 3D."},
			{"FR", "J'ajoute la vidéo et je la convertis en 3D."}, {"DE", "Ich füge das Video hinzu und wandle es in 3D um."},
			{"ES", "Añado el vídeo y lo convierto a 3D."}, {"IT", "Aggiungo il video e lo converto in 3D."},
			{"PT", "Adiciono o vídeo e converto-o em 3D."}};

	String exampleSentence() {
		for(String[] aL : EXAMPLE_SENTENCES) {
			if(aL[0].equalsIgnoreCase(tde.config.lng)) {
				return aL[1];
			}
		}
		return EXAMPLE_SENTENCES[0][1];
	}

	/** The reminder of the language, at the end of the prompt and of each result (the documentation is in English) */
	String languageRule() {
		return "LANGUAGE: every text for the user (the line ANSWER, QUESTION, the sentence after ACTIONS) is in "+language()
				+", ALWAYS, even though the documentation and these instructions are in English: never write them in "
				+("English".equals(language()) ? "another language" : "English")+".";
	}

	String language() {
		for(String[] aL : LANGUAGE_NAMES) {
			if(aL[0].equalsIgnoreCase(tde.config.lng)) {
				return aL[1];
			}
		}
		return "English";
	}

	List<String[]> recentHistory() {
		int aFrom = Math.max(0, history.size()-HISTORY);
		List<String[]> aL = new ArrayList<String[]>(history.subList(aFrom, history.size()));
		//The conversation starts with the user
		while(!aL.isEmpty() && !"user".equals(aL.get(0)[0])) {
			aL.remove(0);
		}
		return aL;
	}

	static final Pattern MD_FILE = Pattern.compile("[A-Za-z0-9_.-]+[.]md");

	/** The ids of the sections always given (ALWAYS) */
	static List<String> alwaysSections(List<AssistantDocs.Section> aAll) {
		List<String> aL = new ArrayList<String>();
		for(String[] aA : ALWAYS) {
			for(AssistantDocs.Section aS : aAll) {
				if(aS.file.equals(aA[0]) && aS.heading.startsWith(aA[1])) {
					aL.add(aS.id);
				}
			}
		}
		return aL;
	}

	/** The index: the topics (all their sections at once), then the sections, one line each, under their file */
	static String sectionIndex(List<AssistantDocs.Section> aAll) {
		StringBuilder aSB = new StringBuilder();
		List<AssistantDocs.Topic> aTopics = AssistantDocs.topics(aAll);
		if(!aTopics.isEmpty()) {
			aSB.append("Topics (READ T1 = all the sections of that topic, from all the files):\n");
			for(AssistantDocs.Topic aT : aTopics) {
				aSB.append(aT.id).append(" ").append(aT.name).append(" (").append(String.join(" ", aT.sections)).append(")\n");
			}
			aSB.append("Sections:\n");
		}
		String aFile = null;
		for(AssistantDocs.Section aS : aAll) {
			if(!aS.file.equals(aFile)) {
				aFile = aS.file;
				aSB.append("# ").append(aS.title).append(" (").append(aS.file).append(")\n");
			}
			aSB.append(aS.id).append(" ").append(aS.heading).append("\n");
		}
		return aSB.toString();
	}

	/** The text of the sections aIds, each under its title */
	static String sectionTexts(List<AssistantDocs.Section> aAll,List<String> aIds) {
		StringBuilder aSB = new StringBuilder();
		for(String aId : aIds) {
			for(AssistantDocs.Section aS : aAll) {
				if(aS.id.equals(aId)) {
					aSB.append("\n=== ").append(aS.id).append(" ").append(aS.title).append(" > ").append(aS.heading)
						.append(" ===\n").append(aS.text).append("\n");
				}
			}
		}
		return aSB.toString();
	}

	static final Pattern SECTION_ID = Pattern.compile("\\bS(\\d+)\\b");

	/** Adds the ids of aText (S12...) to aIds within the budget of characters; the ids added */
	static List<String> addSections(List<AssistantDocs.Section> aAll,List<String> aIds,String aText,int aMax) {
		List<String> aAdded = new ArrayList<String>();
		int aChars = 0;
		for(String aId : aIds) {
			for(AssistantDocs.Section aS : aAll) {
				if(aS.id.equals(aId)) {
					aChars += aS.text.length();
				}
			}
		}
		//A topic (T3) = all its sections
		String aT = aText == null ? "" : aText;
		Matcher aTM = Pattern.compile("\\bT(\\d+)\\b").matcher(aT);
		StringBuilder aExp = new StringBuilder();
		List<AssistantDocs.Topic> aTopics = null;
		while(aTM.find()) {
			if(aTopics == null) {
				aTopics = AssistantDocs.topics(aAll);
			}
			int aK = Integer.parseInt(aTM.group(1))-1;
			if(aK >= 0 && aK < aTopics.size()) {
				aExp.append(' ').append(String.join(" ", aTopics.get(aK).sections));
				//Its sections do not count among the sections asked one by one
				aMax += aTopics.get(aK).sections.size();
			}
		}
		aT = aExp+" "+aT;
		Matcher aM = SECTION_ID.matcher(aT);
		while(aM.find() && aAdded.size() < aMax) {
			String aId = "S"+aM.group(1);
			if(aIds.contains(aId)) {
				continue;
			}
			for(AssistantDocs.Section aS : aAll) {
				if(aS.id.equals(aId) && aChars+aS.text.length() <= READ_MAX_CHARS) {
					aIds.add(aId);
					aAdded.add(aId);
					aChars += aS.text.length();
				}
			}
		}
		return aAdded;
	}

	/**
	 * The documentation read before acting, in several short turns: the model sees the index of the sections (and
	 * the request, the state of the project), asks the sections it needs (READ S12 S40), reads them, asks more when
	 * something is missing, and says READY when all it needs is there (at most READ_ROUNDS turns, READ_MAX_CHARS
	 * characters). Each turn only adds text at the end of the prompt (prefix cache).
	 * @return the ids of the sections read, in their order
	 */
	List<String> readDocs(String aPrompt,String aState) throws Exception {
		List<AssistantDocs.Section> aAll = AssistantDocs.sections();
		List<String> aRead = new ArrayList<String>();
		if(aAll.isEmpty()) {
			return aRead;
		}
		List<String> aAlways = alwaysSections(aAll);
		status(tde.gui.lngs.get("Assistant.ReadingDocs"));
		//The previous request of the user gives the context of a short answer ("yes", "the second one")
		String aPrev = null;
		for(int i = history.size()-1;i >= 0;i--) {
			if("user".equals(history.get(i)[0]) && !history.get(i)[1].startsWith("[")) {
				aPrev = history.get(i)[1];
				break;
			}
		}
		String aUser = (aPrev != null ? "Previous request: "+aPrev+"\n" : "")+"Request: "+aPrompt
				+"\n\nState of the project now:\n"+aState;
		String aIntro = "You prepare the answer to a request of a user of 3Denlive, a stereoscopic (3D) photo and "
				+"video editing application, by reading only the parts of its documentation that this request needs. "
				+"Target them: what the request changes (a 3D object, a clip, colors, sound...) and how; nothing about "
				+"other functions (a 3D object made bigger needs nothing about depth maps, alignment or colors).\n";
		//Turn 1: the topic(s) only, a short list (the index of all the sections lost the model: it read the stereo
		//processors for a 3D object)
		List<AssistantDocs.Topic> aTopics = AssistantDocs.topics(aAll);
		if(!aTopics.isEmpty()) {
			StringBuilder aTL = new StringBuilder();
			for(AssistantDocs.Topic aT : aTopics) {
				aTL.append(aT.id).append(" ").append(aT.name).append("\n");
			}
			String aSystem = aIntro+"Step 1: choose the TOPIC of the request in the list: the kind of thing it changes. "
					+"Answer ONLY with one line: TOPICS followed by the number of one topic (T and its number), or of two "
					+"when the request really touches two kinds of things; or READY for a greeting or a question that needs "
					+"no documentation.\n\n=== Topics ===\n"+aTL;
			List<String[]> aMsgs = new ArrayList<String[]>();
			aMsgs.add(new String[] {"user", aUser});
			vlmCalls++;
			status(thinking());
			String aAns = model.chat(aSystem, aMsgs, (List<String>)null, 20);
			if(aAns == null || stopRequested) {
				return aRead;
			}
			String aA = aAns.trim();
			if(aA.toUpperCase().startsWith("READY")) {
				Assistant.log("DOCUMENTATION TOPICS", aA+"\n-> none");
				return aRead;
			}
			//At most two topics: only the T numbers of the answer
			Matcher aTM = Pattern.compile("\\bT(\\d+)\\b").matcher(aA);
			StringBuilder aTs = new StringBuilder();
			int aNT = 0;
			while(aTM.find() && aNT < 2) {
				aTs.append(" T").append(aTM.group(1));
				aNT++;
			}
			List<String> aAdded = addSections(aAll, aRead, aTs.toString(), 0);
			Assistant.log("DOCUMENTATION TOPICS", aA+"\n-> "+aTs.toString().trim()+": "+aAdded);
		}
		//Then: the sections read, and the headings of the others, for what is still missing (a few)
		for(int aRound = 1;aRound < READ_ROUNDS && !stopRequested;aRound++) {
			StringBuilder aOthers = new StringBuilder();
			String aFile = null;
			for(AssistantDocs.Section aS : aAll) {
				if(aRead.contains(aS.id) || aAlways.contains(aS.id)) {
					continue;
				}
				if(!aS.file.equals(aFile)) {
					aFile = aS.file;
					aOthers.append("# ").append(aS.title).append("\n");
				}
				aOthers.append(aS.id).append(" ").append(aS.heading).append("\n");
			}
			String aSystem = aIntro+"Step 2: the sections already read are below. Is something the request needs still "
					+"missing (a gesture, a window, a setting it names)? Answer ONLY with one line: MORE followed by the "
					+"ids of at most "+READ_PER_ROUND+" other sections (S and their number) whose heading names exactly "
					+"that; or READY when the sections read are enough (most of the time). Never a section about another "
					+"function than the one of the request.\n"
					+"\n=== Sections read ===\n"+sectionTexts(aAll, aRead)
					+"\n=== Other sections (headings only) ===\n"+aOthers;
			List<String[]> aMsgs = new ArrayList<String[]>();
			aMsgs.add(new String[] {"user", aUser});
			vlmCalls++;
			status(thinking());
			String aAns = model.chat(aSystem, aMsgs, (List<String>)null, 40);
			if(aAns == null) {
				break;
			}
			String aA = aAns.trim();
			//Only the section ids (S), never a topic again
			List<String> aAdded = aA.toUpperCase().startsWith("READY") ? List.of()
					: addSections(aAll, aRead, aA.replaceAll("\\bT\\d+\\b", ""), READ_PER_ROUND);
			Assistant.log("DOCUMENTATION TURN "+(aRound+1), aA+"\n-> added "+aAdded+", read "+aRead);
			if(aAdded.isEmpty()) {
				break;
			}
		}
		System.out.println("AI assistant: documentation "+aRead);
		return aRead;
	}

	static final int DECIDE_ROUNDS = 3;
	static final int DECIDE_CALLS = 6;

	/**
	 * Phase 2 of a request: the model calls the tools of the application (AssistantTools, as an MCP server: the
	 * inquiries and the tools of the processors of the clips) to compute what its actions will give, and decides the
	 * values before any gesture. "CALL Tool.name key=value..." lines (several at once), the results given back, up to
	 * DECIDE_ROUNDS turns; "DECIDED <the values and the way>" or "NONE" (nothing to compute). The calls, their
	 * results and the decision go with the request to phase 3 (the gestures).
	 */
	String decide(String aPrompt,List<String> aDocs) throws Exception {
		String[] aCat = driver.ui(() -> new String[] {tools.catalogue(), driver.state()});
		List<AssistantDocs.Section> aSecs = AssistantDocs.sections();
		StringBuilder aResults = new StringBuilder();
		String aDecision = null;
		//The images of the tools (view_file, sample_video), given with the next turn
		List<String> aImgs = new ArrayList<String>();
		//The calls already made (a call repeated is not made again: its result is already there)
		java.util.Set<String> aMade = new java.util.HashSet<String>();
		inquiry.images.clear();
		status(tde.gui.lngs.get("Assistant.Computing"));
		for(int aRound = 0;aRound < DECIDE_ROUNDS && !stopRequested;aRound++) {
			String aSystem = "You prepare the answer to a request of a user of 3Denlive, a stereoscopic (3D) photo and video "
					+"editing application. The application is a server of TOOLS for you (as an MCP server): they compute "
					+"what a setting would give (a size, the edges touched, a depth, the light of an image), without "
					+"images and without changing anything. Step 2: BEFORE any gesture, decide the values by computing "
					+"them with the tools: the goal of the request (\"fill the screen without touching the edges\", "
					+"\"brighter\", \"half of the screen\") is reached by the value the tools give, not by trying on the "
					+"interface. A goal of size or of edges (\"without touching the edges\", \"fill the screen\", \"half of the "
					+"screen\", \"as big as possible\") is computed by the tool fit of the processor (Objects3D.fit, "
					+"Placer.fit): it gives the value directly, never guess it (its value may be negative: farther back). "
					+"Answer ONLY with lines, either the calls, or the decision, never both in one answer (you decide "
					+"once you have read the results):\n"
					+"CALL <tool> key=value ... (one line per call, all the calls you need now, at most "+DECIDE_CALLS+")\n"
					+"DECIDED <in English: the values you will set and how (the gestures), taken from the results>\n"
					+"NONE (nothing to compute: a question, a gesture without a value to choose)\n"
					+"The results of your calls come back below; call again only for what is still missing.\n"
					+"\n=== Tools (tool arguments -> result) ===\n"+aCat[0]
					+"\n=== Documentation read ===\n"+sectionTexts(aSecs, aDocs)
					+"\n=== State of the project now ===\n"+aCat[1]
					+(aResults.length() == 0 ? "" : "\n=== Results of your calls ===\n"+aResults);
			List<String[]> aMsgs = new ArrayList<String[]>();
			aMsgs.add(new String[] {"user", "Request: "+aPrompt});
			vlmCalls++;
			status(thinking());
			String aAns = model.chat(aSystem, aMsgs, aImgs.isEmpty() ? (List<String>)null : new ArrayList<String>(aImgs), 200);
			aImgs.clear();
			if(aAns == null) {
				break;
			}
			Assistant.log("TOOLS TURN "+(aRound+1), aAns.trim());
			int aCalls = 0;
			String aDec = null;
			for(String aLine : aAns.split("\n")) {
				String aL = aLine.trim();
				if(aL.toUpperCase().startsWith("CALL ") && aCalls < DECIDE_CALLS) {
					if(!aMade.add(aL.substring(5).trim().replaceAll("\\s+", " "))) {
						//Already made: its result is above
						continue;
					}
					Object[] aC = AssistantTools.parse(aL.substring(5));
					@SuppressWarnings("unchecked")
					Map<String,String> aArgs = (Map<String,String>)aC[1];
					String aDesc = aL.substring(5).trim();
					say(AssistantOverlay.STEP, "▸ "+aDesc);
					String aR = tools.call((String)aC[0], aArgs);
					ui(() -> overlay.replaceLast(AssistantOverlay.STEP, (aR.startsWith("error") || aR.startsWith("no ") ? "✗ " : "✓ ")+aDesc));
					Assistant.log("TOOL CALL", aDesc+"\n-> "+aR);
					aResults.append("- ").append(aDesc).append(" -> ").append(aR).append("\n");
					for(String aImg : inquiry.images) {
						if(aImgs.size() < MAX_IMAGES) {
							aImgs.add(aImg);
						}
					}
					inquiry.images.clear();
					aCalls++;
				}
				else if(aL.toUpperCase().startsWith("DECIDED")) {
					aDec = aL.substring(7).trim();
				}
				else if(aL.toUpperCase().startsWith("NONE")) {
					aDec = "";
				}
			}
			//A decision written with calls in the same answer was made without their results: not kept, the
			//model decides at the next turn, from them
			if(aDec != null && aCalls == 0) {
				aDecision = aDec;
				break;
			}
			if(aCalls == 0) {
				break;
			}
		}
		if(aResults.length() == 0 && (aDecision == null || aDecision.isEmpty())) {
			return "";
		}
		return "\n[Step 2, your computations with the tools of the application:\n"+aResults
				+(aDecision != null && !aDecision.isEmpty() ? "Your decision: "+aDecision+"\n" : "")
				+"Now step 3: do it with the gestures on the interface, with these values and these paths (no trial and "
				+"error; never ask the user for what these results give: a path above is typed as it is).]";
	}

	String systemPrompt(List<String> aDocs,String aState,String aControls) {
		StringBuilder aSB = new StringBuilder();
		aSB.append("You are the assistant built into 3Denlive, a stereoscopic (3D) photo and video editing application. ")
			.append("The user writes in ").append(language()).append(": every text you write for the user is in ")
			.append(language()).append(", short and friendly.\n")
			.append("Answer in the compact line format below, nothing else (no JSON, no markdown, no comment). Be brief: ")
			.append("every token you write costs time.\n")
			.append("- A question about the application (help, how to...): a line ANSWER <text> (the text may go on over ")
			.append("the next lines). ")
			.append("Answer from the documentation below: concrete steps naming the buttons and fields as the user sees them ")
			.append("(their help texts in the language of the user). Do not invent functions.\n")
			.append("- A request to DO something in the application, that is not clear enough (which file, which clip, which value, ")
			.append("which choice...): a line QUESTION <one precise question>.\n")
			.append("- A request to DO something that is clear: a line ACTIONS <what you do, one short sentence>, then one ")
			.append("step per line: the action, the id of its control when it acts on one, then its parameters key=value (a ")
			.append("value may hold spaces), e.g. \"click c12\", \"type c20 text=3Denlive\", \"select c31 item=Walnut\", ")
			.append("\"set_value c40 value=5000\", \"add_background color=black\", \"add_processor name=Placer\"; then a last line ")
			.append("LOOK (you need to see the windows again to go on: a window or a panel opens, the controls change) or ")
			.append("DONE (the request is complete after them). The steps are carried out in order (see the action ")
			.append("reference). Example:\nACTIONS ").append(exampleSentence()).append("\nadd_to_timeline name=Beach.mp4\n")
			.append("add_processor name=Depthmap\nLOOK\n")
			.append("PRINCIPLE: you drive the interface in place of the user. You have no other power: every step is a gesture ")
			.append("of a user on the controls of the windows (click, type, select, drag a slider...), shown to the user by your ")
			.append("cursor. The gestures add_media, select_media, add_to_timeline, select_clip, add_processor, set_time, open_project, ")
			.append("save_project(_as) are sequences of such gestures on the parts drawn by the application. Do it as a user ")
			.append("would: open the windows and panels, fill their fields, click their buttons; after a gesture that opens a ")
			.append("window or changes the panels, end your steps with LOOK to see the new controls. The file ")
			.append("choosers of the system are answered by the user (say so in your text). The windows of the application ")
			.append("(save window, settings, rendering, AI...) are filled field by field: type their texts (the name of the ")
			.append("project in the save window...), select in their combos, check their boxes, then click their buttons; ")
			.append("You see the windows as the list of their controls (their ids) and, at each turn, as a screenshot of the ")
			.append("window of the application with the last message: look at it to know where you are (which window is ")
			.append("open, what the panels show, what the last steps did). To see the image of the monitor in detail (an ")
			.append("effect, colors, depth, alignment), add the step \"capture what=monitor\"; add several to compare ")
			.append("(\"capture what=monitor time=00:00:01:00\", then time=00:00:03:00: an animation at several times; at ")
			.append("most 4): the images come with the next message, numbered in their order, instead of the screenshot. ")
			.append("CHECK WHAT YOU DID: after you add or set a processor, you receive an image of the monitor WITHOUT ")
			.append("it (left) and WITH it (right): compare it with the request (the direction: smaller / larger, ")
			.append("brighter / darker; the amount) and correct the settings when it is not what was asked; capture ")
			.append("again whenever you need to verify a result. ")
			.append("CHECK AND RECOVER: after a change, check it: measure clip=<media> at=start,middle,end (where the clip ")
			.append("is in the frame, its size, whether it goes out of the frame or is NOT VISIBLE, its depth, compared ")
			.append("with the first time) and / or capture what=monitor clip=<media> at=start,middle,end. Judge the numbers ")
			.append("against EACH part of the request (trust them more than small images): all parts met = DONE, do not ")
			.append("touch a good result. A SIZE GOAL for a 3D object (\"fill the screen without touching the edges\", ")
			.append("\"half of the screen\", \"as big as possible\"): give the goal, not a value: edit_3d_clip clip=<media> ")
			.append("at=middle fill=0.9 (the part of the frame it takes, over a whole turn when it turns; by=forward ")
			.append("when it must come toward the viewer, else by the scale): the application computes the value. The ")
			.append("values scale and forward at a time (at=...) are ABSOLUTE, counted from the START of the clip, as the ")
			.append("fields of the panel: forward=0.3 = 30 % nearer than at the start, forward=0.1 then = less near, the ")
			.append("same value again changes nothing, forward=0 = as at the start; scale=1.2 = 1.2 times its size at the ")
			.append("start. Without a time, scale multiplies the size of every key. Each change of a 3D object says what it ")
			.append("gives (NOW: the part of the frame, touches an edge or not): read it. A part not met (too much, touches an edge, lost): undo only the change that made ")
			.append("it (undo count=1 = the last change; earlier ones such as the keys stay), then that change another way ")
			.append("or with another value; never repeat the same change. ")
			.append("KEY RULES (details in the documentation): everything is stereoscopic: \"forward\", \"out of the ")
			.append("screen\" = the depth, never the rotation or the spin (section Stereoscopy). Change only the part the ")
			.append("user names, one step per part, keep the rest (a correction: give back what you changed by mistake). ")
			.append("The user speaks with everyday words: read them against the screen and translate them yourself ")
			.append("(section Understand the user). Try first the processors already on the clip, then add one, last ")
			.append("change the thing itself (section Order of the ways); \"N % smaller\" = than now: compute it from the values of now. ")
			.append("Delete a clip: delete_clip clip=<media> line=V1 (it selects it, then presses Delete). An action without ")
			.append("a button is done by its keyboard shortcut (section Keyboard shortcuts). Name the fields and buttons of a panel by their ")
			.append("help key (type key=ClipFadeIn text=00:00:01:00, click key=TrashClip): their ids change when the panel ")
			.append("is made again. ")
			.append("DOCUMENTATION: the sections read are below, with the index of all the sections: when something is ")
			.append("missing, the step read_doc ids=S12 S40 adds sections for the next turn. ")
			.append("INQUIRIES: to find out before deciding (where a file or a project is, what a folder holds, what a ")
			.append("video is), you may use the steps list_folder path=..., find_files name=... (folder=..., kind=...), ")
			.append("file_info path=..., read_text path=..., view_folder path=<folder> (all its images as numbered thumbnails: to find the one that shows something), view_file path=<image> and sample_video path=<video> count=4 (the image, or images of the video, given to you to SEE them), project name=<project> (what another project holds: its videos, images, sounds and their files, to find \"the video of the project X\"), and describe name=<media> (EVERY characteristic of a media ")
			.append("and of its clips: settings, objects, textures, colors, camera, spin, the processors with their keys; ")
			.append("use it before changing a thing you do not know): they read, change nothing, are not seen by the user ")
			.append("as gestures, and their result comes at the next turn. Once you know, every action is a gesture on the ")
			.append("interface, so that the user can do it again by himself (open_project, add_media, save_project_as...). ")
			.append("The gestures on a control need its id from the list below. ")
			.append("A plan stops at the gesture that opens or closes a window: never plan steps inside a window that is not ")
			.append("open yet, nor with ids you do not see in the list now (the ids of the examples of the documentation are not ")
			.append("real); end with LOOK and plan the rest at the next turn. Never answer that you will try ")
			.append("again or that you are going to do something: do it now with actions. An answer ends the request: give it ")
			.append("only when the request is done, or impossible (then say why). ")
			.append("To CREATE something (a 3D object or 3D text, shapes, a title, a background, a color...), use the tools ")
			.append("of the application (3D modeler AddModel3D, shapes AddShapes, add_background, AI generators AddAI): never ")
			.append("look for a file and never use add_media, which only adds files of the disk that the user names. ")
			.append("Never repeat a step that failed or did not give the expected result: the assistant refuses it; ")
			.append("find another way (look at the controls, capture) or tell the user what blocks. ")
			.append("label= gives the text written before a field.\n")
			.append("HOW TO FIND WHAT TO DO: cut the request into its parts; for each part, follow its recipe of the ")
			.append("documentation read, with the names of the medias of the state; a value not given: the typical value ")
			.append("of the recipe; the sliders of a processor by their help key (set_value key=PlaceS value=-2930). ")
			.append("The start, the end, the middle or a part (25%) of a clip or of the montage: go_to clip=<media> at=end ")
			.append("(the buttons of the clip, the ruler), never a clock time computed by you. ")
			.append("Ask a short question proposing your reading only when two readings give different results. ")
			.append("NEVER ASK WHAT YOU CAN SEE OR WHAT STEP 2 GAVE: the results of your computations (a path, a file, a ")
			.append("value) are in the request: use them. The screenshot, the state of the project and the list of the controls show ")
			.append("the interface, the medias, the clips and what is on the screen (\"too big\" = it goes out of the image ")
			.append("on the screenshot). Ask a QUESTION only for a choice that belongs to the user and that you cannot ")
			.append("decide (which of two files, delete or not). A message of the application after a step is reported ")
			.append("to you (closed with OK): it tells what was missing, fix it (e.g. select the clip) and go on.\n")
			.append("Rules: use only the ids of the controls listed below (they change at each turn: never reuse an id of a ")
			.append("previous turn); when the user names no folder for a project, ")
			.append("it goes into the folder of the projects (~/3Denlive, see the state: save_project_as with the name only, ")
			.append("never ask where); at most 12 steps per answer; for something ")
			.append("that deletes the work of the user or overwrites files, ask first with a question. ")
			.append("A message starting with [Result of your actions] reports the steps you asked: go on from there, ")
			.append("or ANSWER to tell the user that it is done or why it failed.\n");
		List<AssistantDocs.Section> aSecs = AssistantDocs.sections();
		List<String> aIds = new ArrayList<String>(alwaysSections(aSecs));
		for(String aD : aDocs) {
			if(!aIds.contains(aD)) {
				aIds.add(aD);
			}
		}
		aSB.append("\n=== Index of the documentation (step read_doc ids=S12 S40 to read more sections) ===\n")
			.append(sectionIndex(aSecs));
		aSB.append("\n=== Documentation read ===\n").append(sectionTexts(aSecs, aIds));
		aSB.append("\n=== State of the project now ===\n").append(aState);
		aSB.append("\n=== Controls of the windows now (id kind \"text\" key=help key help=\"help in the language of the user\" ")
			.append("en=\"help in English\") ===").append(aControls).append("\n");
		aSB.append("\n").append(languageRule()).append("\n");
		return aSB.toString();
	}

	/**
	 * The JSON object of an answer of the model (the first {...} of the text), null if none
	 */
	@SuppressWarnings("unchecked")
	static Map<String,Object> parse(String aAns) {
		if(aAns == null) {
			return null;
		}
		String aS = aAns.trim().replaceAll("(?s)^```[a-z]*", "").replaceAll("(?s)```$", "").trim();
		if(!aS.startsWith("{")) {
			return compact(aS);
		}
		int aStart = aS.indexOf('{');
		int aEnd = aS.lastIndexOf('}');
		if(aStart < 0 || aEnd <= aStart) {
			return null;
		}
		try {
			Object aO = Gltf.Json.parse(aS.substring(aStart, aEnd+1));
			if(aO instanceof Map) {
				return (Map<String,Object>)aO;
			}
		}
		catch(Throwable t) {
			System.err.println("AI assistant: answer not read as JSON ("+t.getMessage()+"), read field by field");
		}
		return lenient(aS.substring(aStart));
	}

	//First word of the compact answers
	static final Pattern COMPACT_HEAD = Pattern.compile("(?i)^\\s*(ANSWER|QUESTION|ACTIONS)\\b\\s*:?\\s*(.*)$");
	//A parameter key=value of a step line (the value runs up to the next key=)
	static final Pattern COMPACT_KEY = Pattern.compile("(?:^|\\s)([A-Za-z_][A-Za-z0-9_]*)=");
	//The first value without key of a step: its control (cN / wN), else this parameter of the action
	static final Map<String,String> POSITIONAL = Map.ofEntries(Map.entry("add_processor", "name"),
			Map.entry("select_media", "name"), Map.entry("add_to_timeline", "name"), Map.entry("select_clip", "name"),
			Map.entry("open_project", "name"), Map.entry("set_time", "time"), Map.entry("add_background", "color"),
			Map.entry("add_color_clip", "color"), Map.entry("select_line", "line"), Map.entry("move_line", "line"),
			Map.entry("add_line", "kind"), Map.entry("capture", "what"), Map.entry("list_folder", "path"),
			Map.entry("file_info", "path"), Map.entry("read_text", "path"), Map.entry("describe", "name"), Map.entry("read_doc", "ids"), Map.entry("measure", "clip"), Map.entry("project", "name"), Map.entry("view_file", "path"), Map.entry("view_folder", "path"), Map.entry("sample_video", "path"), Map.entry("try_3d", "clip"), Map.entry("undo", "count"), Map.entry("go_to", "at"), Map.entry("delete_clip", "clip"), Map.entry("redo", "count"), Map.entry("find_files", "name"),
			Map.entry("add_media", "layout"), Map.entry("save_project_as", "name"), Map.entry("build_3d_model", "name"),
			Map.entry("edit_3d_model", "name"),
			Map.entry("edit_3d_clip", "clip"),
			Map.entry("wait", "ms"), Map.entry("key", "key"));

	/**
	 * An answer in the compact line format: "ANSWER text" / "QUESTION text" (the text over the next lines too), or
	 * "ACTIONS sentence", one step per line ("action [id] key=value ..."; "object key=value..." lines go into the
	 * "objects" of the step before), then LOOK or DONE. The same map as the JSON answers: type, text, steps, then.
	 * A text without keyword: steps when its lines are steps, else an answer.
	 */
	static Map<String,Object> compact(String aS) {
		Map<String,Object> aM = new java.util.LinkedHashMap<String,Object>();
		String[] aLines = aS.replace("\r", "").split("\n");
		int i = 0;
		while(i < aLines.length && aLines[i].trim().isEmpty()) {
			i++;
		}
		if(i >= aLines.length) {
			return null;
		}
		Matcher aH = COMPACT_HEAD.matcher(aLines[i]);
		String aKind = aH.matches() ? aH.group(1).toUpperCase() : null;
		if(aKind == null && !aLines[i].trim().matches("[a-z_]+(\\s.*)?")) {
			aM.put("type", "answer");
			aM.put("text", aS.trim());
			return aM;
		}
		if(aKind != null && !"ACTIONS".equals(aKind)) {
			StringBuilder aT = new StringBuilder(aH.group(2).trim());
			for(int k = i+1;k < aLines.length;k++) {
				aT.append("\n").append(aLines[k]);
			}
			aM.put("type", aKind.toLowerCase());
			aM.put("text", aT.toString().trim());
			return aM;
		}
		aM.put("type", "actions");
		aM.put("text", aKind != null ? aH.group(2).trim() : "");
		if(aKind != null) {
			i++;
		}
		List<Object> aSteps = new ArrayList<Object>();
		String aThen = null;
		for(;i < aLines.length;i++) {
			String aL = aLines[i].trim().replaceAll("^[-*•]\\s+|^\\d+[.)]\\s+", "");
			if(aL.isEmpty()) {
				continue;
			}
			String aU = aL.toUpperCase().replaceAll("^THEN\\s*:?\\s*", "");
			if(aU.equals("LOOK") || aU.equals("DONE")) {
				aThen = aU.toLowerCase();
				break;
			}
			if(COMPACT_HEAD.matcher(aL).matches()) {
				//Another answer after the steps (an ANSWER line): ignored, the steps are done first
				break;
			}
			Map<String,Object> aStep = stepLine(aL);
			if(aStep == null) {
				continue;
			}
			if("object".equals(aStep.get("do")) && !aSteps.isEmpty()) {
				@SuppressWarnings("unchecked")
				Map<String,Object> aPrev = (Map<String,Object>)aSteps.get(aSteps.size()-1);
				@SuppressWarnings("unchecked")
				List<Object> aObjs = (List<Object>)aPrev.computeIfAbsent("objects", k -> new ArrayList<Object>());
				aStep.remove("do");
				aObjs.add(aStep);
				continue;
			}
			aSteps.add(aStep);
		}
		aM.put("steps", aSteps);
		aM.put("then", aThen != null ? aThen : "look");
		return aM;
	}

	/** A step line: "action [first value] key=value key=value...", null when it is not one */
	static Map<String,Object> stepLine(String aL) {
		Matcher aA = Pattern.compile("^([A-Za-z_][A-Za-z0-9_]*)\\s*(.*)$").matcher(aL);
		if(!aA.matches()) {
			return null;
		}
		Map<String,Object> aStep = new java.util.LinkedHashMap<String,Object>();
		String aDo = aA.group(1).toLowerCase();
		aStep.put("do", aDo);
		String aRest = aA.group(2);
		Matcher aK = COMPACT_KEY.matcher(aRest);
		List<int[]> aKeys = new ArrayList<int[]>();
		while(aK.find()) {
			aKeys.add(new int[] {aK.start(1), aK.end()});
		}
		String aFirst = (aKeys.isEmpty() ? aRest : aRest.substring(0, aKeys.get(0)[0])).trim();
		if(!aFirst.isEmpty()) {
			String aKey = aFirst.matches("[cw]\\d+") ? "id" : POSITIONAL.getOrDefault(aDo, "id");
			aStep.put(aKey, unquote(aFirst));
		}
		for(int k = 0;k < aKeys.size();k++) {
			int[] aP = aKeys.get(k);
			String aName = aRest.substring(aP[0], aP[1]-1);
			String aV = aRest.substring(aP[1], k+1 < aKeys.size() ? aKeys.get(k+1)[0] : aRest.length()).trim();
			aStep.put(aName, unquote(aV));
		}
		return aStep;
	}

	static String unquote(String aV) {
		String aT = aV.trim();
		if(aT.length() >= 2 && ((aT.startsWith("\"") && aT.endsWith("\"")) || (aT.startsWith("'") && aT.endsWith("'")))) {
			aT = aT.substring(1, aT.length()-1);
		}
		return aT;
	}

	/** The answer written again in the compact format with the steps aSteps */
	@SuppressWarnings("unchecked")
	static String compactText(Map<String,Object> aJ,List<Object> aSteps) {
		StringBuilder aSB = new StringBuilder("ACTIONS ").append(String.valueOf(aJ.getOrDefault("text", "")).replace("\n", " "));
		for(Object aO : aSteps) {
			if(!(aO instanceof Map)) {
				continue;
			}
			Map<String,Object> aStep = (Map<String,Object>)aO;
			aSB.append("\n").append(aStep.get("do"));
			List<Object> aObjs = null;
			for(Map.Entry<String,Object> aE : aStep.entrySet()) {
				if("do".equals(aE.getKey())) {
					continue;
				}
				if("objects".equals(aE.getKey()) && aE.getValue() instanceof List) {
					aObjs = (List<Object>)aE.getValue();
					continue;
				}
				//The control written as the model writes it: "click c12"
				aSB.append(" ").append("id".equals(aE.getKey()) ? "" : aE.getKey()+"=").append(flat(aE.getValue()));
			}
			if(aObjs != null) {
				for(Object aOb : aObjs) {
					if(aOb instanceof Map) {
						aSB.append("\nobject");
						for(Map.Entry<?,?> aE : ((Map<?,?>)aOb).entrySet()) {
							aSB.append(" ").append(aE.getKey()).append("=").append(flat(aE.getValue()));
						}
					}
				}
			}
		}
		return aSB.append("\n").append(String.valueOf(aJ.getOrDefault("then", "look")).toUpperCase()).toString();
	}

	static String flat(Object aV) {
		if(aV instanceof List) {
			StringBuilder aSB = new StringBuilder();
			for(Object aO : (List<?>)aV) {
				aSB.append(aSB.length() > 0 ? "," : "").append(aO);
			}
			return aSB.toString();
		}
		return String.valueOf(aV).replace("\n", " ");
	}

	static final Pattern JSON_STRING_FIELD = Pattern.compile("\"(type|text|then)\"\\s*:\\s*\"((?:[^\"\\\\]|\\\\.)*)\"");
	static final Pattern JSON_FLAT_OBJECT = Pattern.compile("\\{[^{}\\[\\]]*\"do\"[^{}\\[\\]]*\\}");

	/**
	 * A broken answer of the model (brackets in the wrong order or missing, e.g. "steps": [{...}, "then": "look"}]),
	 * read field by field: type, text and then as strings, each step as a flat object {"do": ...}
	 * @return null when no type nor text is found
	 */
	@SuppressWarnings("unchecked")
	static Map<String,Object> lenient(String aS) {
		Map<String,Object> aM = new java.util.LinkedHashMap<String,Object>();
		Matcher aF = JSON_STRING_FIELD.matcher(aS);
		while(aF.find()) {
			if(!aM.containsKey(aF.group(1))) {
				try {
					aM.put(aF.group(1), Gltf.Json.parse("\""+aF.group(2)+"\""));
				}
				catch(Throwable t) {
					aM.put(aF.group(1), aF.group(2));
				}
			}
		}
		if(!aM.containsKey("type") && !aM.containsKey("text")) {
			return null;
		}
		List<Object> aSteps = new ArrayList<Object>();
		Matcher aO = JSON_FLAT_OBJECT.matcher(aS);
		while(aO.find()) {
			try {
				Object aStep = Gltf.Json.parse(aO.group());
				if(aStep instanceof Map) {
					aSteps.add(aStep);
				}
			}
			catch(Throwable t) {
			}
		}
		if(!aSteps.isEmpty()) {
			aM.put("steps", aSteps);
		}
		System.out.println("AI assistant: answer read field by field: "+aM);
		return aM;
	}

	/**
	 * Short text of a step for the discussion
	 */
	//Gestures on the parts drawn by the application: the same one in a later turn of a request is not done again
	static final java.util.Set<String> MACROS = java.util.Set.of("add_media", "add_color_clip", "add_background",
			"open_project", "save_project", "save_project_as", "add_to_timeline", "add_processor", "add_line", "move_line", "build_3d_model", "edit_3d_model", "edit_3d_clip", "delete_clip");

	//At most so many steps in an answer (the prompt asks at most 12)
	static final int MAX_STEPS = 12;

	/** The steps without the repeats of the step before (a model looping), at most MAX_STEPS */
	static List<Object> cleanSteps(List<Object> aSteps) {
		List<Object> aR = new java.util.ArrayList<Object>();
		Object aPrev = null;
		for(Object aS : aSteps) {
			if(aS instanceof Map && aPrev instanceof Map && aS.toString().equals(aPrev.toString())) {
				continue;
			}
			aPrev = aS;
			aR.add(aS);
			if(aR.size() >= MAX_STEPS) {
				break;
			}
		}
		return aR;
	}

	//An answer announcing what the model is going to do (in the languages of the application)
	static final Pattern PROMISE = Pattern.compile("(?i)\\b(je vais|nous allons|je m'en occupe|je vous guide|vous guider|"
			+"i will|i'll|i am going to|i'm going to|let me|next,? i|voy a|vamos a|ich werde|werde ich|ich mache jetzt|"
			+"vou |vamos |sto per|ora (creo|aggiungo|faccio)|adesso (creo|aggiungo|faccio))");

	static boolean isPromise(String aText) {
		return aText != null && PROMISE.matcher(aText).find();
	}

	/** A step without its control ids (they change at each turn): the same gesture on the same thing */
	String signature(Map<String,Object> aStep) {
		java.util.TreeMap<String,String> aM = new java.util.TreeMap<String,String>();
		for(Map.Entry<String,Object> aE : aStep.entrySet()) {
			String aV = String.valueOf(aE.getValue()).trim().toLowerCase();
			if("id".equals(aE.getKey())) {
				//The control itself (its id may change from one turn to the next)
				Object aC = driver.ids.get(String.valueOf(aE.getValue()).trim());
				aV = aC != null ? "control@"+System.identityHashCode(aC) : aV;
			}
			aM.put(aE.getKey(), aV);
		}
		return aM.toString();
	}

	static String describe(Map<String,Object> aStep) {
		StringBuilder aSB = new StringBuilder();
		Object aDo = aStep.get("do");
		aSB.append(aDo);
		for(Map.Entry<String,Object> aE : aStep.entrySet()) {
			if("do".equals(aE.getKey())) {
				continue;
			}
			Object aV = aE.getValue();
			String aT = aV instanceof Double && (Double)aV == Math.rint((Double)aV) ? ""+((Double)aV).longValue() : String.valueOf(aV);
			aSB.append(" ").append(aE.getKey()).append("=").append(AssistantDriver.clip(aT, 60));
		}
		return aSB.toString();
	}

	//Captures asked by the model (steps "capture", the check of a processor), given with its next request, in order
	final List<String> pendingImages = new ArrayList<String>();
	//At most so many images with a request (each one costs about 300 to 1000 tokens to read)
	static final int MAX_IMAGES = 4;
	//Checks of the effect of a processor per request (an image without / with it)
	static final int CHECKS = 2;
	static final String[] CAPTURE_TARGETS = {"monitor", "window"};

	/**
	 * Step "capture" (what: "monitor" or "window"; time: the time cursor moved there first, by the clock): a visual
	 * copy for the model (a VLM), seen with its next request; several in a round are all given, in their order. Not a
	 * gesture on the interface: the windows of the assistant are hidden during the copy of the window
	 */
	//Said with an image made from HDR values
	static final String HDR_NOTE = " (HDR: its light NORMALIZED to SDR by the sigmoid of the HDR compression: the "
			+"brightest parts near white without clipping, the scale compressed; judge the brightness relatively, "
			+"not as absolute values: a white area is not necessarily overexposed)";

	String capture(Map<String,Object> aStep) throws Exception {
		if(pendingImages.size() >= MAX_IMAGES) {
			throw new AssistantDriver.StepException("at most "+MAX_IMAGES+" images per turn: look at them first");
		}
		Object aW = aStep.get("what");
		String aWhat = aW == null ? "monitor" : aW.toString().trim().toLowerCase();
		if(aStep.get("at") != null && !"window".equals(aWhat)) {
			//Several images of the monitor at times of a clip (start, middle, end...): one capture each
			String aClipName = aStep.get("clip") != null ? aStep.get("clip").toString() : null;
			List<Long> aTimes = driver.ui(() -> {
				com.cubaix.TDenlive.medias.Clip aC = AssistantInquiry.findClip(tde, aClipName);
				return aC == null ? null : AssistantInquiry.clipTimes(aC, String.valueOf(aStep.get("at")));
			});
			if(aTimes == null) {
				throw new AssistantDriver.StepException("no clip "+(aClipName == null ? "selected" : "of \""+aClipName+"\""));
			}
			List<String> aRes = new ArrayList<String>();
			for(Long aT : aTimes) {
				if(pendingImages.size() >= MAX_IMAGES) {
					break;
				}
				Map<String,Object> aOne = new java.util.HashMap<String,Object>();
				aOne.put("what", "monitor");
				aOne.put("seconds", ""+aT/1000.0);
				aRes.add(capture(aOne));
			}
			return String.join("; ", aRes);
		}
		String aTime = "";
		if(aStep.get("time") != null || aStep.get("seconds") != null) {
			//The monitor at another time (an animation checked at several times): the clock set first
			driver.execute(new java.util.HashMap<String,Object>(Map.of("do", "set_time",
					aStep.get("time") != null ? "time" : "seconds", String.valueOf(aStep.get(aStep.get("time") != null ? "time" : "seconds")))));
			Thread.sleep(500);
			aTime = " at "+com.cubaix.TDenlive.utils.StringUtils.time2Clock(driver.ui(() -> tde.timeLineStack.getRequestedTimePosMS()));
		}
		int aN = pendingImages.size()+1;
		File aOut = new File(System.getProperty("java.io.tmpdir"), "3De_assistant_"+aWhat+"_"+aN+".png");
		if("window".equals(aWhat) || "interface".equals(aWhat) || "screen".equals(aWhat)) {
			org.eclipse.swt.graphics.Rectangle[] aR = {null};
			tde.gui.display.syncExec(() -> {
				overlay.hide();
				aR[0] = tde.gui.shell.getBounds();
			});
			cursor.hide();
			Thread.sleep(300);
			boolean aNorm;
			try {
				aNorm = ScreenCopyGUI.windowPng(tde, aR[0], aOut);
			}
			finally {
				ui(() -> overlay.show());
			}
			pendingImages.add(aOut.getAbsolutePath());
			return "captured the whole window"+aTime+": image "+aN+" of the next message"+(aNorm ? HDR_NOTE : "");
		}
		if(!"monitor".equals(aWhat)) {
			throw new AssistantDriver.StepException("\"what\" must be monitor or window");
		}
		boolean aNorm;
		try {
			aNorm = ScreenCopyGUI.monitorPng(tde, aOut);
		}
		catch(Exception e) {
			throw new AssistantDriver.StepException(e.getMessage());
		}
		pendingImages.add(aOut.getAbsolutePath());
		return "captured the image of the monitor"+aTime+" (in its view mode): image "+aN+" of the next message"+(aNorm ? HDR_NOTE : "");
	}

	/**
	 * A request of the user (worker thread)
	 */
	@SuppressWarnings("unchecked")
	void run(String aPrompt) {
		System.out.println("AI assistant: request \""+aPrompt.replace('\n', ' ')+"\"");
		try {
			if(!ensureModel()) {
				if(stopRequested) {
					sayKey(AssistantOverlay.INFO, "Assistant.Stopped");
				}
				return;
			}
			pendingImages.clear();
			long aReqT0 = System.currentTimeMillis();
			vlmCalls = 0;
			Assistant.log("USER REQUEST", aPrompt);
			List<String> aDocs = readDocs(aPrompt, driver.ui(driver::state));
			Assistant.log("DOCUMENTATION CHOSEN", String.valueOf(aDocs));
			//The answer to a question of the assistant: the request goes on, with what was done and what failed
			//before the question (else the same plan was done again, failed again, and the same question asked)
			boolean aAnswersQuestion = !history.isEmpty() && "assistant".equals(history.get(history.size()-1)[0])
					&& history.get(history.size()-1)[1].startsWith("QUESTION");
			String aCarried = "";
			if(aAnswersQuestion) {
				//The message may answer the question, or be a NEW request (the user goes on with something else): the
				//model decides; said as an answer only, the previous request was done again instead of the new one
				String aPrevReq = null;
				for(int i = history.size()-2;i >= 0;i--) {
					if("user".equals(history.get(i)[0]) && !history.get(i)[1].startsWith("[")) {
						aPrevReq = history.get(i)[1].split("\n")[0];
						break;
					}
				}
				String aQ = history.get(history.size()-1)[1].replaceFirst("^QUESTION\\s*", "");
				aCarried = "\n[Your previous request was: \""+(aPrevReq == null ? "?" : aPrevReq)+"\"; you asked: \""+aQ
						+"\". If this message ANSWERS your question, go on with that previous request"
						+(carryDone.isEmpty() && carryFailed.isEmpty() ? "" : " (already done before the question, never again: "
							+(carryDone.isEmpty() ? "nothing" : String.join("; ", carryDone))+"; failed: "
							+(carryFailedText.isEmpty() ? "nothing" : String.join("; ", carryFailedText))+")")
						+". If it asks something else, it is a NEW request: the previous one is closed, do ONLY this message.]";
			}
			//Phase 2: the values decided by computation, with the tools of the application (no image, nothing changed)
			String aDecided = stopRequested ? "" : decide(aPrompt, aDocs);
			history.add(new String[] {"user", aPrompt+aCarried+aDecided});
			boolean aFinished = false;
			boolean aRetried = false;
			int aPromises = 0;
			int aQuestionsBack = 0;
			int aChecks = 0;
			driver.touchedProcessor = null;
			//Steps done in this request (said at each round: the model, looking at the controls again, planned
			//them again from the start)
			List<String> aDoneList = new ArrayList<String>(aAnswersQuestion ? carryDone : List.of());
			List<String> aFailedList = new ArrayList<String>(aAnswersQuestion ? carryFailedText : List.of());
			//Steps of this request that failed, and the gestures done (by their description) -> their round: a
			//failed step is never done again, a gesture of the parts drawn by the application not in a later round
			java.util.Set<String> aFailedSteps = new java.util.HashSet<String>(aAnswersQuestion ? carryFailed : java.util.Set.of());
			carryDone = new ArrayList<String>();
			carryFailed = new java.util.HashSet<String>();
			carryFailedText = new ArrayList<String>();
			java.util.Map<String,Integer> aDoneSteps = new java.util.HashMap<String,Integer>();
			//Their results (a step done successfully and asked again: skipped, its result said again)
			java.util.Map<String,String> aDoneResults = new java.util.HashMap<String,String>();
			for(int aRound = 0;aRound < MAX_ROUNDS && !stopRequested;aRound++) {
				status(tde.gui.lngs.get("Assistant.Looking"));
				String[] aSnap = driver.ui(() -> new String[] {driver.state(), driver.snapshot()});
				//A capture asked by the model at the previous round (the monitor): seen with this request (once);
				//else a screenshot of the window, at every round (the model sees where it is; its reading is fast,
				//the rules and the documentation before it come from the prefix cache)
				if(pendingImages.isEmpty()) {
					try {
						Map<String,Object> aCap = new java.util.HashMap<String,Object>();
						aCap.put("what", "window");
						capture(aCap);
					}
					catch(Throwable t) {
						System.err.println("AI assistant: no screenshot of the window ("+t.getMessage()+")");
					}
				}
				List<String> aImages = new ArrayList<String>(pendingImages);
				pendingImages.clear();
				vlmCalls++;
				status(thinking());
				String aAns = model.chat(systemPrompt(aDocs, aSnap[0], aSnap[1]), recentHistory(), aImages, Assistant.MAX_TOKENS);
				if(aAns == null || stopRequested) {
					break;
				}
				Map<String,Object> aJ = parse(aAns);
				Assistant.log("ROUND "+(aRound+1)+": ANSWER READ", String.valueOf(aJ));
				if(aJ == null && aAns.trim().startsWith("{") && !aRetried) {
					//Unreadable: the model asked once more (never shown raw to the user)
					aRetried = true;
					history.add(new String[] {"assistant", aAns.trim()});
					history.add(new String[] {"user", "[Your answer is not readable: answer again in the line format (ANSWER, "
							+"QUESTION or ACTIONS + step lines + LOOK / DONE), no JSON.]"});
					continue;
				}
				if(aJ == null && aAns.trim().startsWith("{")) {
					aAns = "{\"type\": \"answer\", \"text\": \"\"}";
					aJ = parse(aAns);
					aJ.put("text", tde.gui.lngs.get("Assistant.Unreadable"));
				}
				String aType = aJ != null && aJ.get("type") != null ? aJ.get("type").toString() : "answer";
				String aText = aJ != null && aJ.get("text") != null ? aJ.get("text").toString() : aAns;
				Object aStepsO = aJ != null ? aJ.get("steps") : null;
				//The same step repeated (a small model looping until its maximum of tokens): the repeats dropped,
				//at most MAX_STEPS, and the conversation keeps the cleaned answer (a looping answer in it makes the
				//next ones loop)
				int aDropped = 0;
				if(aStepsO instanceof List) {
					List<Object> aClean = cleanSteps((List<Object>)aStepsO);
					aDropped = ((List<Object>)aStepsO).size()-aClean.size();
					aStepsO = aClean;
				}
				//The conversation keeps the answers in the line format (the model writes as it reads)
				history.add(new String[] {"assistant", aJ == null || !"actions".equals(aType) ? aType.toUpperCase()+" "+aText
						: compactText(aJ, (List<Object>)aStepsO)});
				if("question".equals(aType) && aQuestionsBack < 1 && aRound > 0) {
					//A question in the middle of a request: most often about what the screenshot or the controls
					//show (the size on the screen, where a control is): sent back once to decide by itself
					aQuestionsBack++;
					System.out.println("AI assistant: question in the middle of the request, sent back once: "+aText);
					history.add(new String[] {"user", "[Do not ask the user what you can see or decide: look at the "
							+"screenshot, the state and the controls, take the recipe and its typical values, and do it with "
							+"ACTIONS. Ask only when it is a choice of the user that you cannot make (which file...); then "
							+"ask the same question again. The request of the user: "+aPrompt+"]"});
					Assistant.log("QUESTION SENT BACK", aText);
					continue;
				}
				if(!"actions".equals(aType) && aPromises < 1 && aRound > 0 && isPromise(aText)) {
					//An answer that says what it is going to do ends the request with nothing done: the model asked
					//once to do it now (it was in the middle of a request: a window opened, a step failed...)
					aPromises++;
					System.out.println("AI assistant: the answer announces actions without doing them, asked again");
					history.add(new String[] {"user", "[Your answer says what you are going to do, but an answer ENDS the "
							+"request: nothing would be done. Do it now: answer with ACTIONS and the step lines on "
							+"the controls listed now. The request of the user: "+aPrompt+"]"});
					continue;
				}
				if(!"actions".equals(aType) || !(aStepsO instanceof List) || ((List<Object>)aStepsO).isEmpty()) {
					status(null);
					if(aText.trim().matches("(?i)(done|look|end|ok)[.!]?")) {
						//"ANSWER DONE" / a line DONE alone: the request is done, said in the language of the user
						sayKey(AssistantOverlay.INFO, "Assistant.Done");
						aFinished = true;
						break;
					}
					say(AssistantOverlay.ASSISTANT, aText);
					if("question".equals(aType)) {
						carryDone = new ArrayList<String>(aDoneList);
						carryFailed = new java.util.HashSet<String>(aFailedSteps);
						carryFailedText = new ArrayList<String>(aFailedList);
					}
					aFinished = true;
					break;
				}
				status(null);
				if(!aText.trim().isEmpty()) {
					say(AssistantOverlay.ASSISTANT, aText);
				}
				StringBuilder aReport = new StringBuilder();
				if(aDropped > 0) {
					aReport.append("(your answer repeated steps or had more than "+MAX_STEPS+": "+aDropped
							+" dropped; never repeat a step to wait or to insist) ");
				}
				boolean aFailed = false;
				boolean aBlocked = false;
				boolean aWindowChanged = false;
				//An inquiry (a folder of the disk...): its result is read at another round
				boolean aInquired = false;
				int aN = 0;
				for(Object aSO : (List<Object>)aStepsO) {
					if(stopRequested) {
						break;
					}
					if(!(aSO instanceof Map)) {
						continue;
					}
					Map<String,Object> aStep = (Map<String,Object>)aSO;
					String aDesc = describe(aStep);
					aN++;
					String aSig = signature(aStep);
					Integer aDoneIn = aDoneSteps.get(aSig);
					if(aFailedSteps.contains(aSig) || (aDoneIn != null && aDoneIn != aRound && MACROS.contains(String.valueOf(aStep.get("do"))))) {
						//Not repeated: the same step failed, or did not give what was expected, before
						boolean aWasFailed = aFailedSteps.contains(aSig);
						if(!aWasFailed && aDoneResults.containsKey(aSig)) {
							//Done successfully at a previous turn: skipped, not a failure (said as failed, the model
							//thought the part was not done and asked the user what to do)
							ui(() -> overlay.add(AssistantOverlay.STEP, "✓ "+aDesc+" : "+tde.gui.lngs.get("Assistant.AlreadyDone")));
							aReport.append("step ").append(aN).append(" SKIPPED: it was already DONE successfully at a previous turn (")
								.append(aDoneResults.get(aSig)).append("): that part of the request is done, never do it again. ")
								.append("When every part of the request is done, answer DONE. ");
							continue;
						}
						ui(() -> overlay.add(AssistantOverlay.STEP, "✗ "+aDesc+" : "+tde.gui.lngs.get("Assistant.NotRepeated")));
						aReport.append("step ").append(aN).append(" NOT DONE: it was already ")
							.append(aWasFailed ? "tried and it failed" : "done at a previous turn without reaching the goal")
							.append(". Never repeat it: when its result is wrong, undo it (undo count=1), then choose another way (another gesture, another control, look at the ")
							.append("windows or capture), or tell the user what blocks. ");
						aFailed = true;
						break;
					}
					aDoneSteps.putIfAbsent(aSig, aRound);
					say(AssistantOverlay.STEP, "▸ "+aDesc);
					java.util.Set<org.eclipse.swt.widgets.Shell> aBefore = driver.ui(driver::windows);
					try {
						if("read_doc".equals(aStep.get("do"))) {
							//More documentation: the sections added to the prompt of the next turn
							List<String> aAdded = addSections(AssistantDocs.sections(), aDocs, String.valueOf(aStep), READ_PER_ROUND);
							ui(() -> overlay.replaceLast(AssistantOverlay.STEP, "✓ "+aDesc));
							aReport.append("step ").append(aN).append(" (documentation) ").append(aAdded.isEmpty()
									? "nothing added (already read, unknown ids, or too much read: use what you have)"
									: "sections "+aAdded+" added below the documentation read").append(". ");
							Assistant.log("DOCUMENTATION ADDED", String.valueOf(aAdded));
							aInquired = true;
							continue;
						}
						if(AssistantInquiry.STEPS.contains(String.valueOf(aStep.get("do")))) {
							String aR = inquiry.run(aStep);
							//Its images (an image or a video of the disk) given with the next request
							for(String aImg : inquiry.images) {
								if(pendingImages.size() < MAX_IMAGES) {
									pendingImages.add(aImg);
								}
							}
							inquiry.images.clear();
							ui(() -> overlay.replaceLast(AssistantOverlay.STEP, "✓ "+aDesc));
							aReport.append("step ").append(aN).append(" (inquiry) ").append(aR).append(". ");
							aInquired = true;
							continue;
						}
						String aR = "capture".equals(aStep.get("do")) ? capture(aStep) : driver.execute(aStep);
						ui(() -> overlay.replaceLast(AssistantOverlay.STEP, "✓ "+aDesc));
						//A long computation started by the step (work copies, depth maps...): waited for, so that
						//the next steps do not load the application meanwhile
						Thread.sleep(300);
						//A question for the user opened by the step (save before...): its answer waited for
						if(driver.waitUserDecision()) {
							aR += " (then the user answered a question of the application)";
						}
						//A message with only OK opened by the step (information, error): read and closed
						List<String> aMsgsShown = driver.closeInfoMessages();
						if(!aMsgsShown.isEmpty()) {
							aR += " (then a message of the application appeared and was closed with OK: \""
									+String.join("\"; \"", aMsgsShown)+"\")";
							Assistant.log("MESSAGE CLOSED", String.join("\n", aMsgsShown));
						}
						String aWaited = waitIdle();
						if(aWaited != null) {
							aR += " (then waited for: "+aWaited+")";
						}
						if(!idleMessages.isEmpty()) {
							aR += " (meanwhile a message of the application was closed with OK: \""
									+String.join("\"; \"", idleMessages)+"\")";
						}
						aReport.append("step ").append(aN).append(" ok: ").append(aR).append(". ");
						aDoneList.add(aDesc);
						aDoneResults.put(aSig, aR.length() > 300 ? aR.substring(0, 300)+"…" : aR);
						Assistant.log("STEP OK: "+aDesc, aR);
						if(!aMsgsShown.isEmpty()) {
							//A message after a step says that something is missing or went wrong: the next steps,
							//planned without it, are not done
							int aLeft = ((List<Object>)aStepsO).size()-aN;
							aReport.append("Read that message: it tells what is missing or wrong; fix it first")
								.append(aLeft > 0 ? " (the "+aLeft+" next step(s) were NOT done). " : ". ");
							aFailed = true;
							break;
						}
						//A window opened or closed: the next steps were planned without its controls, they are not
						//done; the model looks at the windows again
						java.util.Set<org.eclipse.swt.widgets.Shell> aAfter = driver.ui(driver::windows);
						if(!aAfter.equals(aBefore)) {
							aWindowChanged = true;
							//A window opened: in front, so that the user sees it (a window without parent may open
							//behind the main one)
							ui(() -> {
								for(org.eclipse.swt.widgets.Shell aS : aAfter) {
									if(!aBefore.contains(aS) && !aS.isDisposed()) {
										aS.moveAbove(null);
										aS.forceActive();
									}
								}
							});
							int aLeft = ((List<Object>)aStepsO).size()-aN;
							aReport.append(aAfter.size() > aBefore.size() || !aBefore.containsAll(aAfter) ? "A window opened" : "A window closed")
								.append(aLeft > 0 ? ": the "+aLeft+" next step(s) were NOT done. Plan them again with the controls now. " : ". ");
							break;
						}
					}
					catch(AssistantDriver.StoppedStep e) {
						ui(() -> overlay.replaceLast(AssistantOverlay.STEP, "✗ "+aDesc));
						break;
					}
					catch(AssistantDriver.BlockedException e) {
						ui(() -> overlay.replaceLast(AssistantOverlay.STEP, "✗ "+aDesc));
						aBlocked = true;
						break;
					}
					catch(AssistantDriver.StepException e) {
						ui(() -> overlay.replaceLast(AssistantOverlay.STEP, "✗ "+aDesc+" : "+e.getMessage()));
						aReport.append("step ").append(aN).append(" FAILED: ").append(e.getMessage()).append(". ");
						Assistant.log("STEP FAILED: "+aDesc, e.getMessage());
						aFailedSteps.add(aSig);
						aFailedList.add(aDesc+" ("+e.getMessage()+")");
						aFailed = true;
						break;
					}
					Thread.sleep(STEP_PAUSE_MS);
				}
				if(stopRequested) {
					break;
				}
				if(aBlocked) {
					sayKey(AssistantOverlay.INFO, "Assistant.Blocked");
					aFinished = true;
					break;
				}
				//A processor added or set by this round: its effect checked by an image without / with it, looked at by
				//the model at another round (at most CHECKS per request)
				com.cubaix.TDenlive.processors.Processor aTouched = driver.touchedProcessor;
				driver.touchedProcessor = null;
				if(!aFailed && !aWindowChanged && !stopRequested && aTouched != null && aChecks < CHECKS
						&& pendingImages.size() < MAX_IMAGES) {
					try {
						status(tde.gui.lngs.get("Assistant.Checking"));
						File aOut = new File(System.getProperty("java.io.tmpdir"), "3De_assistant_check_"+aChecks+".png");
						String aCheck = driver.verifyProcessor(aTouched, aOut);
						if(aCheck != null) {
							aChecks++;
							pendingImages.add(aOut.getAbsolutePath());
							aReport.append("Image ").append(pendingImages.size()).append(" of the next message: ").append(aCheck).append(" ");
							Assistant.log("CHECK OF THE PROCESSOR", aCheck);
						}
					}
					catch(Throwable t) {
						System.err.println("AI assistant: check of the processor failed ("+t.getMessage()+")");
					}
				}
				String aThen = aJ.get("then") != null ? aJ.get("then").toString() : "done";
				//A capture is looked at: always another round
				if(!aFailed && !aWindowChanged && !aInquired && !"look".equalsIgnoreCase(aThen) && pendingImages.isEmpty()) {
					history.add(new String[] {"user", "[Result of your actions] "+aReport.toString().trim()});
					history.add(new String[] {"assistant", "ANSWER Done."});
					sayKey(AssistantOverlay.INFO, "Assistant.Done");
					aFinished = true;
					break;
				}
				history.add(new String[] {"user", "[Result of your actions] "+aReport.toString().trim()
						+(aDoneList.isEmpty() ? "" : " Already done in this request (never do them again, go on from there): "
								+String.join("; ", aDoneList)+".")
						+(aFailed ? " A step failed: correct the plan with the controls now, or ask the user."
								: " Go on with the controls now, with actions, until the request is done: "+aPrompt)
						+" (Your texts for the user in "+language()+".)"});
				//The interface settles (a window opens) before it is looked at again
				Thread.sleep(400);
			}
			if(stopRequested) {
				sayKey(AssistantOverlay.INFO, "Assistant.Stopped");
			}
			else if(!aFinished) {
				sayKey(AssistantOverlay.INFO, "Assistant.TooManyRounds");
			}
			Assistant.log("REQUEST END in "+String.format("%.1f", (System.currentTimeMillis()-aReqT0)/1000.0)+" s: "
					+(stopRequested ? "stopped" : aFinished ? "finished" : "too many rounds"), null);
		}
		catch(Assistant.StoppedException e) {
			sayKey(AssistantOverlay.INFO, "Assistant.Stopped");
		}
		catch(PythonAI.GenerationException e) {
			if("OOM".equals(e.code)) {
				sayKey(AssistantOverlay.INFO, "Assistant.OOM");
			}
			else {
				say(AssistantOverlay.INFO, tde.gui.lngs.get("Assistant.Error")+" "+e.getMessage());
			}
		}
		catch(Throwable t) {
			t.printStackTrace(System.err);
			if(stopRequested) {
				sayKey(AssistantOverlay.INFO, "Assistant.Stopped");
			}
			else {
				say(AssistantOverlay.INFO, tde.gui.lngs.get("Assistant.Error")+" "+t.getMessage());
			}
		}
		finally {
			cursor.hide();
			ui(() -> {
				busy = false;
				overlay.setStatus(null);
				updateState();
				if(loadPending) {
					loadPending = false;
					loadDiscussions();
				}
				else {
					saveDiscussions();
				}
				//Back in the field: the discussion stays shown with the answer (not over a window opened by the plan)
				if(text != null && !text.isDisposed()) {
					if(tde.gui.display.getActiveShell() == tde.gui.shell) {
						text.setFocus();
					}
					showOverlay();
				}
			});
		}
	}
}
