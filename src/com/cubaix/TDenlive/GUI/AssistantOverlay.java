package com.cubaix.TDenlive.GUI;

import java.util.ArrayList;
import java.util.List;

import org.eclipse.swt.SWT;
import org.eclipse.swt.graphics.Color;
import org.eclipse.swt.graphics.Font;
import org.eclipse.swt.graphics.FontData;
import org.eclipse.swt.graphics.GC;
import org.eclipse.swt.graphics.Point;
import org.eclipse.swt.graphics.Rectangle;
import org.eclipse.swt.widgets.Canvas;
import org.eclipse.swt.widgets.Composite;
import org.eclipse.swt.widgets.Shell;

import com.cubaix.TDenlive.TDenlive;

/**
 * Discussion with the AI assistant shown over the central panel (the monitor): a window without frame and without
 * focus (the text field of the chat keeps it), slightly transparent, placed at the top of the central panel and
 * following it (move / resize of the main window, of the panels). Messages of the user on the right, of the
 * assistant on the left, steps of a plan in violet, the step in progress in a violet status line at the bottom.
 * The latest messages at the bottom; the mouse wheel scrolls back. UI thread only.
 */
public class AssistantOverlay {
	public static final int USER = 0;
	public static final int ASSISTANT = 1;
	//A step of a plan (done, failed or in progress)
	public static final int STEP = 2;
	//An error / information of the application
	public static final int INFO = 3;

	public static class Msg {
		public final int kind;
		public final String text;
		public Msg(int aKind,String aText) {
			kind = aKind;
			text = aText;
		}
	}

	final TDenlive tde;
	List<Msg> msgs = new ArrayList<Msg>();

	/**
	 * Navigation in the discussions (bar at the bottom: previous, new discussion, next) and the button of the
	 * messages of the user (the question put back into the field)
	 */
	public interface Nav {
		boolean busy();
		int index();
		int count();
		boolean canNew();
		void previous();
		void next();
		void newDiscussion();
		void reuse(String aText);
		//The field of the chat, mirrored at the bottom of the panel: the text typed goes to the field of the row of
		//the chat (the panel never takes the keyboard), its text and caret drawn here
		String inputText();
		//The lines already typed above the line of the field (Shift + Enter), shown here only
		List<String> inputLines();
		//Index of the line of the field among them
		int inputCurrent();
		String inputHint();
		int inputCaret();
		boolean inputEnabled();
		boolean inputFocused();
		void focusInput();
		void toggleDocs();
		void stop();
	}
	Nav nav = null;
	//Clickable places of the last paint: {Rectangle, action ("prev", "new", "next", "reuse"), text, tooltip}
	final List<Object[]> hotspots = new ArrayList<Object[]>();
	static final int BAR_H = 28;
	//Row of the field, above the bar of the discussions (the chat icon, the field, Stop)
	static final int INPUT_H = 34;
	static final int REUSE_W = 20;
	//Status line (null: none)
	String status = null;
	Shell shell = null;
	Canvas canvas = null;
	Font bold = null;
	Font small = null;
	//Background of the messages of the user: a light blue, the black text well read on it
	Color userBck = null;
	//Scrolled back by the wheel (pixels from the bottom)
	int scroll = 0;
	int contentH = 0;
	//Lines drawn at the last paint (for the selection of the text): message, text, font, x, y, height, end of a
	//paragraph
	static class LineBox {
		int msg;
		String text;
		Font font;
		int x, y, h;
		boolean paraEnd;
	}
	final List<LineBox> lines = new ArrayList<LineBox>();
	//Selection: line and character of its anchor and of its end (-1: none)
	int selL0 = -1, selC0 = 0, selL1 = -1, selC1 = 0;
	boolean selecting = false;
	Color selBck = null;
	//Moved / resized by the user (drag on the background / the edges): offset from the top left corner of the central
	//panel and size; null = the default place / size. Session of the panel only: reset when it is hidden
	Point userOff = null;
	Point userSize = null;
	//While the assistant works on a request: the discussion reduced to its last COMPACT_LINES lines (with the row of
	//the field and its Stop, and the bar), at the bottom of the main window, so that the monitor and the panels it
	//works on are seen; back to its place at the end of the request
	boolean compact = false;
	static final int COMPACT_LINES = 5;
	//Part of the height of the main window taken while the user writes
	static final double FULL_PART = 0.75;
	//Drag in progress: DRAG_MOVE, or the edges resized (DRAG_LEFT...), 0 = none
	static final int DRAG_MOVE = 1, DRAG_LEFT = 2, DRAG_RIGHT = 4, DRAG_TOP = 8, DRAG_BOTTOM = 16;
	static final int EDGE = 6;
	static final int MIN_W = 240, MIN_H = 130;
	int drag = 0;
	Point dragStart = null;
	Rectangle dragBounds = null;
	static final int MAX_W = 760;
	static final int PAD = 10;
	static final int BUBBLE_PAD = 7;

	public AssistantOverlay(TDenlive aTDe) {
		tde = aTDe;
	}

	public void add(int aKind,String aText) {
		msgs.add(new Msg(aKind, aText == null ? "" : aText.trim()));
		scroll = 0;
		refresh();
	}

	/** The last message replaced (a step done) */
	/**
	 * aOld replaced in place by a new message (a list updated while the assistant works: the tasks of the request),
	 * added at the end when aOld is null or no longer shown
	 * @return the new message
	 */
	public Msg update(Msg aOld,int aKind,String aText) {
		Msg aNew = new Msg(aKind, aText == null ? "" : aText.trim());
		int aI = aOld == null ? -1 : msgs.indexOf(aOld);
		if(aI < 0) {
			msgs.add(aNew);
			scroll = 0;
		}
		else {
			msgs.set(aI, aNew);
		}
		refresh();
		return aNew;
	}

	public void replaceLast(int aKind,String aText) {
		if(!msgs.isEmpty()) {
			msgs.remove(msgs.size()-1);
		}
		add(aKind, aText);
	}

	public void setStatus(String aStatus) {
		status = aStatus;
		refresh();
	}

	/** The messages of another discussion shown (the list itself: the messages added go into it) */
	public void setMessages(List<Msg> aMsgs) {
		msgs = aMsgs;
		selL0 = selL1 = -1;
		scroll = 0;
		refresh();
	}

	public void clear() {
		msgs.clear();
		selL0 = selL1 = -1;
		status = null;
		refresh();
	}

	/** Drawn again (the field mirrored at the bottom, Stop) when shown */
	public void redraw() {
		if(isShown() && canvas != null && !canvas.isDisposed()) {
			canvas.redraw();
		}
	}

	public boolean isShown() {
		return shell != null && !shell.isDisposed() && shell.isVisible();
	}

	//The window transparent pixel by pixel (macOS): the background of the panel at BACK_ALPHA (very slightly transparent: 90 %
	//opaque; at 40 %, a white veil over the light gray interface could not be seen, the panel looked fully transparent), the
	//messages (questions / answers) opaque, the backing of the steps and the bar drawn over it
	boolean perPixel = false;
	static final int BACK_ALPHA = 230;
	static final int STEP_ALPHA = 200;
	static final int BAR_ALPHA = 225;

	/**
	 * macOS: the NSWindow of aS made not opaque, with a clear background and no shadow (through the internal classes of
	 * SWT Cocoa, by reflection: the code is compiled with any SWT); false when it fails
	 */
	static boolean clearWindow(Shell aS) {
		try {
			Object aView = Shell.class.getField("view").get(aS);
			Object aWin = aView.getClass().getMethod("window").invoke(aView);
			Class<?> aWC = aWin.getClass();
			aWC.getMethod("setOpaque", boolean.class).invoke(aWin, false);
			Class<?> aNSColor = Class.forName("org.eclipse.swt.internal.cocoa.NSColor");
			aWC.getMethod("setBackgroundColor", aNSColor).invoke(aWin, aNSColor.getMethod("clearColor").invoke(null));
			aWC.getMethod("setHasShadow", boolean.class).invoke(aWin, false);
			return true;
		}
		catch(Throwable t) {
			System.err.println("AI assistant: no transparent window ("+t+")");
			return false;
		}
	}

	/**
	 * The window the discussion belongs to: the modal window of the application shown last (the 3D modeler, a
	 * dialog...), else the main window. A modal window takes the mouse from every window that is not its own: the
	 * discussion, a child of the main window, could no longer be scrolled, selected or copied over the modeler
	 */
	Shell owner() {
		Shell aMain = tde.gui.shell;
		List<Shell> aModals = new ArrayList<Shell>();
		collectModals(aMain, aModals);
		for(Shell aS : tde.gui.display.getShells()) {
			collectModals(aS, aModals);
		}
		//The deepest one: no other modal window is its child
		for(Shell aS : aModals) {
			boolean aParentOfOther = false;
			for(Shell aO : aModals) {
				for(org.eclipse.swt.widgets.Composite aP = aO.getParent();aO != aS && aP != null;aP = aP.getParent()) {
					if(aP == aS) {
						aParentOfOther = true;
						break;
					}
				}
			}
			if(!aParentOfOther) {
				return aS;
			}
		}
		return aMain;
	}

	static void collectModals(Shell aS,List<Shell> aL) {
		if(aS == null || aS.isDisposed() || aL.contains(aS) || aS.getData(AssistantDriver.OWN) != null || !aS.isVisible()) {
			return;
		}
		if(AssistantDriver.isModal(aS)) {
			aL.add(aS);
		}
		for(Shell aC : aS.getShells()) {
			collectModals(aC, aL);
		}
	}

	//Shown by show() (not hidden since): made again when its window changes or is closed
	boolean wanted = false;
	boolean watching = false;

	/** Every half second while wanted: the discussion moved to the modal window opened / closed meanwhile */
	void watchOwner() {
		if(watching) {
			return;
		}
		watching = true;
		tde.gui.display.timerExec(500, new Runnable() {
			public void run() {
				if(!wanted || tde.gui.shell == null || tde.gui.shell.isDisposed()) {
					watching = false;
					return;
				}
				if(questionForUser()) {
					//A question for the user (save before quitting...): the discussion does not cover it
					hide();
					watching = false;
					return;
				}
				if(shell == null || shell.isDisposed() || shell.getParent() != owner()) {
					show();
				}
				tde.gui.display.timerExec(500, this);
			}
		});
	}

	void create() {
		Shell aOwner = owner();
		if(shell != null && !shell.isDisposed()) {
			if(shell.getParent() == aOwner) {
				return;
			}
			//Another window: the shell made again as its child (a shell cannot change its parent)
			Shell aOld = shell;
			shell = null;
			aOld.dispose();
		}
		boolean aMac = SWT.getPlatform().equals("cocoa");
		shell = new Shell(aOwner, SWT.NO_TRIM | SWT.ON_TOP | SWT.TOOL | SWT.NO_FOCUS | (aMac ? SWT.NO_BACKGROUND : 0));
		shell.setData(AssistantDriver.OWN, Boolean.TRUE);
		shell.setLayout(new org.eclipse.swt.layout.FillLayout());
		//macOS: a window not opaque, transparent pixel by pixel (the panel at BACK_ALPHA, the messages opaque);
		//elsewhere the whole window a little transparent
		perPixel = aMac && clearWindow(shell);
		if(!perPixel) {
			shell.setAlpha(238);
		}
		canvas = new Canvas(shell, SWT.NO_FOCUS | (perPixel ? SWT.NO_BACKGROUND | SWT.TRANSPARENT : SWT.DOUBLE_BUFFERED));
		canvas.setData(AssistantDriver.OWN, Boolean.TRUE);
		FontData[] aFD = tde.gui.display.getSystemFont().getFontData();
		userBck = new Color(tde.gui.display, 222, 232, 252);
		selBck = new Color(tde.gui.display, 200, 180, 240);
		bold = new Font(tde.gui.display, aFD[0].getName(), aFD[0].getHeight(), SWT.BOLD);
		small = new Font(tde.gui.display, aFD[0].getName(), Math.max(8, aFD[0].getHeight()-1), SWT.ITALIC);
		canvas.addListener(SWT.Paint, e -> paint(e.gc));
		canvas.addListener(SWT.MouseVerticalWheel, e -> {
			int aMax = Math.max(0, contentH-canvas.getClientArea().height);
			scroll = Math.max(0, Math.min(aMax, scroll+e.count*12));
			canvas.redraw();
		});
		canvas.setCursor(tde.gui.display.getSystemCursor(SWT.CURSOR_IBEAM));
		//Selection of the text: drag (a click alone: nothing selected), double click: the whole message; copied by
		//Cmd / Ctrl + C in the field of the chat, or by the menu of the right button
		canvas.addListener(SWT.MouseDown, e -> {
			if(e.button != 1) {
				return;
			}
			Object[] aHot = hotspotAt(e.x, e.y);
			if(aHot != null) {
				if(nav != null && enabled((String)aHot[1])) {
					switch((String)aHot[1]) {
					case "prev": nav.previous(); break;
					case "next": nav.next(); break;
					case "new": nav.newDiscussion(); break;
					case "reuse": nav.reuse((String)aHot[2]); break;
					case "docs": nav.toggleDocs(); break;
					case "field": nav.focusInput(); break;
					case "stop": nav.stop(); break;
					}
				}
				return;
			}
			int aEdges = edgesAt(e.x, e.y);
			if(aEdges != 0 || !onText(e.x, e.y)) {
				//The edges: resize (not in the compact mode: no edges there); the background: move (also while the
				//assistant works: the cursor of the move was shown there and nothing happened)
				drag = aEdges != 0 ? aEdges : DRAG_MOVE;
				dragStart = canvas.toDisplay(e.x, e.y);
				dragBounds = shell.getBounds();
				if(selL0 >= 0) {
					selL0 = selL1 = -1;
					canvas.redraw();
				}
				return;
			}
			int[] aP = hit(e.x, e.y);
			if(e.count >= 2 && aP != null) {
				int aMsg = lines.get(aP[0]).msg;
				int aFirst = -1, aLast = -1;
				for(int i = 0;i < lines.size();i++) {
					if(lines.get(i).msg == aMsg) {
						aFirst = aFirst < 0 ? i : aFirst;
						aLast = i;
					}
				}
				selL0 = aFirst;
				selC0 = 0;
				selL1 = aLast;
				selC1 = lines.get(aLast).text.length();
				selecting = false;
				canvas.redraw();
				return;
			}
			selecting = aP != null;
			selL0 = selL1 = aP != null ? aP[0] : -1;
			selC0 = selC1 = aP != null ? aP[1] : 0;
			canvas.redraw();
		});
		canvas.addListener(SWT.MouseMove, e -> {
			if(drag != 0) {
				if((e.stateMask & SWT.BUTTON1) == 0) {
					drag = 0;
				}
				else {
					dragTo(canvas.toDisplay(e.x, e.y));
				}
				return;
			}
			if(!selecting) {
				Object[] aHot = hotspotAt(e.x, e.y);
				String aTip = aHot == null ? null : (String)aHot[3];
				if(aTip == null ? canvas.getToolTipText() != null : !aTip.equals(canvas.getToolTipText())) {
					canvas.setToolTipText(aTip);
				}
				canvas.setCursor(tde.gui.display.getSystemCursor(aHot != null && "field".equals(aHot[1]) ? SWT.CURSOR_IBEAM
						: cursorAt(e.x, e.y, aHot != null)));
			}
			if(!selecting || (e.stateMask & SWT.BUTTON1) == 0) {
				return;
			}
			int[] aP = hit(e.x, e.y);
			if(aP != null) {
				selL1 = aP[0];
				selC1 = aP[1];
				canvas.redraw();
			}
		});
		canvas.addListener(SWT.MouseUp, e -> {
			selecting = false;
			drag = 0;
		});
		org.eclipse.swt.widgets.Menu aMenu = new org.eclipse.swt.widgets.Menu(canvas);
		org.eclipse.swt.widgets.MenuItem aCopy = new org.eclipse.swt.widgets.MenuItem(aMenu, SWT.PUSH);
		aCopy.setText(tde.gui.lngs.get("Assistant.Copy"));
		aCopy.addListener(SWT.Selection, e -> copySelection());
		org.eclipse.swt.widgets.MenuItem aCopyAll = new org.eclipse.swt.widgets.MenuItem(aMenu, SWT.PUSH);
		aCopyAll.setText(tde.gui.lngs.get("Assistant.CopyAll"));
		aCopyAll.addListener(SWT.Selection, e -> copy(allText()));
		aMenu.addListener(SWT.Show, e -> aCopy.setEnabled(!selectedText().isEmpty()));
		canvas.setMenu(aMenu);
		shell.addListener(SWT.Dispose, e -> {
			selBck.dispose();
			bold.dispose();
			userBck.dispose();
			small.dispose();
		});
	}

	/** Place of the central panel on the display */
	Rectangle anchor() {
		Composite aC = tde.gui.multiMonitorPanel != null ? tde.gui.multiMonitorPanel.getContainer() : null;
		if(aC == null || aC.isDisposed()) {
			return null;
		}
		Rectangle aB = aC.getClientArea();
		Point aP = aC.toDisplay(aB.x, aB.y);
		return new Rectangle(aP.x, aP.y, aB.width, aB.height);
	}

	/**
	 * A question for the user shown (AppDialog.FOR_USER, TDeGUI.userDeciding: save before quitting...) while the
	 * assistant does not work: the discussion is not shown over it (it followed the modal window and covered it)
	 */
	boolean questionForUser() {
		if(nav != null && nav.busy()) {
			return false;
		}
		if(tde.gui.userDeciding) {
			return true;
		}
		Shell aO = owner();
		return aO != null && aO.getData(AppDialog.FOR_USER) != null;
	}

	public void show() {
		if(tde.gui.shell == null || tde.gui.shell.isDisposed() || tde.gui.shell.getMinimized() || questionForUser()) {
			return;
		}
		wanted = true;
		watchOwner();
		create();
		place();
		if(!shell.isVisible()) {
			shell.setVisible(true);
		}
		canvas.redraw();
	}

	/**
	 * Hidden for a moment (a copy of the window without the discussion over it), then shown again by conceal(false): its
	 * place and size are kept (UI thread)
	 */
	public void conceal(boolean aOn) {
		if(shell == null || shell.isDisposed()) {
			return;
		}
		if(aOn) {
			if(shell.isVisible()) {
				shell.setVisible(false);
			}
		}
		else if(wanted && !shell.isVisible()) {
			shell.setVisible(true);
		}
	}

	public void hide() {
		wanted = false;
		//Closed: back to its default place and size at the next opening
		userOff = null;
		userSize = null;
		drag = 0;
		if(shell != null && !shell.isDisposed() && shell.isVisible()) {
			shell.setVisible(false);
		}
	}

	/** The compact mode on / off (AssistantGUI: the start and the end of a request) */
	public void setCompact(boolean aCompact) {
		if(compact == aCompact) {
			return;
		}
		compact = aCompact;
		scroll = 0;
		drag = 0;
		//Another shape: its default place and size again (the place moved in the compact mode, taken as the top of the
		//large one, put the large panel off its place)
		userOff = null;
		userSize = null;
		refresh();
	}

	public void dispose() {
		wanted = false;
		if(shell != null && !shell.isDisposed()) {
			shell.dispose();
		}
		shell = null;
	}

	void refresh() {
		if(isShown()) {
			place();
			canvas.redraw();
		}
	}

	/**
	 * Size and place over the top of the central panel: its width (at most MAX_W), the height of the messages (at
	 * most 60 % of the panel)
	 */
	public void place() {
		if(shell == null || shell.isDisposed()) {
			return;
		}
		Rectangle aA = anchor();
		if(aA == null) {
			return;
		}
		int aW = userSize != null ? userSize.x : Math.max(MIN_W, Math.min(MAX_W, aA.width-2*PAD));
		GC aGC = new GC(canvas);
		int aH;
		try {
			aH = measure(aGC, aW);
		}
		finally {
			aGC.dispose();
		}
		contentH = aH;
		//Always at the bottom of the right third of the main window (its width: the lines wrapped again at it):
		//compact while the assistant works (its last COMPACT_LINES lines: the monitor and the panels it works on seen),
		//else grown upward to FULL_PART of the height of the window, while the user writes
		Rectangle aMain = tde.gui.shell.getClientArea();
		Point aTL = tde.gui.shell.toDisplay(aMain.x, aMain.y);
		//Just above the chat row of the bottom right corner (AssistantGUI.bar), at its width
		Rectangle aBar = null;
		AssistantGUI aAG = tde.gui.assistantGUI;
		if(aAG != null && aAG.bar != null && !aAG.bar.isDisposed() && aAG.bar.isVisible()) {
			Rectangle aB = aAG.bar.getBounds();
			Point aP = aAG.bar.getParent().toDisplay(aB.x, aB.y);
			aBar = new Rectangle(aP.x, aP.y, aB.width, aB.height);
		}
		int aCW = aBar != null ? Math.max(MIN_W, aBar.width) : Math.max(MIN_W, aMain.width/3-PAD);
		int aRight = aBar != null ? aBar.x+aBar.width : aTL.x+aMain.width-PAD;
		int aBottomY = aBar != null ? aBar.y-2 : aTL.y+aMain.height-PAD;
		aGC = new GC(canvas);
		try {
			if(compact) {
				aGC.setFont(tde.gui.display.getSystemFont());
				int aLineH = aGC.getFontMetrics().getHeight();
				aH = Math.min(measure(aGC, aCW), PAD+COMPACT_LINES*aLineH+PAD+BAR_H+inputH(aGC));
			}
			else {
				contentH = measure(aGC, userSize != null ? userSize.x : aCW);
				aH = Math.max(MIN_H, Math.min((int)(aMain.height*FULL_PART), aBottomY-aTL.y-PAD));
			}
		}
		finally {
			aGC.dispose();
		}
		Rectangle aNew;
		if(compact && userOff != null) {
			//Compact (the assistant works): its own size, at the place where the user moved it
			aNew = new Rectangle(aA.x+userOff.x, aA.y+userOff.y, aCW, aH);
		}
		else if(!compact && (userOff != null || userSize != null)) {
			//Moved / resized by the user (until it is hidden)
			int aUW = userSize != null ? userSize.x : aCW, aUH = userSize != null ? userSize.y : aH;
			aNew = userOff != null ? new Rectangle(aA.x+userOff.x, aA.y+userOff.y, aUW, aUH)
					: new Rectangle(aRight-aUW, aBottomY-aUH, aUW, aUH);
		}
		else {
			aNew = new Rectangle(aRight-aCW, aBottomY-aH, aCW, aH);
		}
		if(!aNew.equals(shell.getBounds())) {
			shell.setBounds(aNew);
		}
	}

	static List<String> wrap(GC aGC,String aText,int aW) {
		List<String> aL = new ArrayList<String>();
		for(String aPara : aText.split("\n", -1)) {
			String[] aWords = aPara.split(" ", -1);
			StringBuilder aLine = new StringBuilder();
			for(String aWord : aWords) {
				String aTry = aLine.length() == 0 ? aWord : aLine+" "+aWord;
				if(aGC.textExtent(aTry).x <= aW || aLine.length() == 0) {
					//A word longer than the line: cut
					if(aLine.length() == 0 && aGC.textExtent(aTry).x > aW) {
						String aRest = aWord;
						while(aGC.textExtent(aRest).x > aW && aRest.length() > 1) {
							int n = aRest.length();
							while(n > 1 && aGC.textExtent(aRest.substring(0, n)).x > aW) {
								n--;
							}
							aL.add(aRest.substring(0, n));
							aRest = aRest.substring(n);
						}
						aLine = new StringBuilder(aRest);
						continue;
					}
					aLine = new StringBuilder(aTry);
				}
				else {
					aL.add(aLine.toString());
					aLine = new StringBuilder(aWord);
				}
			}
			aL.add(aLine.toString());
		}
		return aL;
	}

	Font fontOf(int aKind) {
		return aKind == STEP || aKind == INFO ? small : tde.gui.display.getSystemFont();
	}

	/** Height of everything at the width aW */
	int measure(GC aGC,int aW) {
		int aH = PAD;
		int aBubbleW = bubbleW(aW);
		for(Msg aM : msgs) {
			aGC.setFont(fontOf(aM.kind));
			int aLineH = aGC.getFontMetrics().getHeight();
			int aN = wrap(aGC, aM.text, aBubbleW-2*BUBBLE_PAD-(aM.kind == USER ? REUSE_W : 0)).size();
			aH += aN*aLineH+(aM.kind == STEP ? 2 : 2*BUBBLE_PAD+6);
		}
		if(status != null) {
			aGC.setFont(small);
			aH += wrap(aGC, status, aW-2*PAD).size()*aGC.getFontMetrics().getHeight()+6;
		}
		return aH+PAD+BAR_H+inputH(aGC);
	}

	/** Bar at the bottom: previous discussion, new discussion, next discussion, and "n / N" */
	/** The row of the field at the bottom: the chat icon, the field (the text of the field of the chat), Stop */
	/** Height of the row of the field: one line, plus the lines typed above it (Shift + Enter) */
	int inputH(GC aGC) {
		int aN = nav == null || nav.inputLines() == null ? 0 : nav.inputLines().size();
		if(aN == 0) {
			//The field of the chat is just below the discussion: its row drawn only for a message of several lines
			return 0;
		}
		Font aOld = aGC.getFont();
		aGC.setFont(tde.gui.display.getSystemFont());
		int aLH = aGC.getFontMetrics().getHeight();
		aGC.setFont(aOld);
		return INPUT_H+aN*aLH;
	}

	void paintInput(GC aGC,Rectangle aR) {
		ColorsSwt c = tde.gui.colorsSwt;
		int aInH = inputH(aGC);
		if(aInH == 0) {
			return;
		}
		List<String> aLines = nav == null || nav.inputLines() == null ? new ArrayList<String>() : nav.inputLines();
		//Above the bar of the discussions
		int aY = aR.height-BAR_H-aInH;
		aGC.setBackground(c.WHITE);
		if(perPixel) {
			aGC.setAlpha(BAR_ALPHA);
		}
		aGC.fillRectangle(0, aY, aR.width, aInH);
		aGC.setAlpha(255);
		aGC.setForeground(tde.gui.display.getSystemColor(SWT.COLOR_GRAY));
		aGC.drawLine(PAD, aY, aR.width-PAD, aY);
		if(nav == null) {
			return;
		}
		//The icons on the line of the field (the last one)
		int aMid = aY+aInH-INPUT_H/2;
		org.eclipse.swt.graphics.Image aIcon = tde.gui.imgsSwt.getIcon("assistantChat.png");
		int aIX = PAD;
		if(aIcon != null) {
			Rectangle aIB = aIcon.getBounds();
			aGC.drawImage(aIcon, aIX, aMid-aIB.height/2);
			hotspots.add(new Object[] {new Rectangle(aIX-2, aMid-INPUT_H/2+2, aIB.width+4, INPUT_H-4), "docs", null, tde.gui.lngs.get("Assistant.TipChat")});
			aIX += aIB.width+6;
		}
		boolean aBusy = nav.busy();
		org.eclipse.swt.graphics.Image aStop = tde.gui.imgsSwt.getIcon(aBusy ? "assistantStop.png" : "assistantStopOff.png");
		int aSW = aStop != null ? aStop.getBounds().width : 20;
		int aSX = aR.width-PAD-aSW;
		if(aStop != null) {
			aGC.drawImage(aStop, aSX, aMid-aStop.getBounds().height/2);
		}
		hotspots.add(new Object[] {new Rectangle(aSX-2, aMid-INPUT_H/2+2, aSW+4, INPUT_H-4), "stop", null, tde.gui.lngs.get("Assistant.TipStop")});
		//The field
		Rectangle aF = new Rectangle(aIX, aY+5, aSX-6-aIX, aInH-10);
		boolean aOn = nav.inputEnabled();
		boolean aFocus = nav.inputFocused();
		aGC.setBackground(aOn ? c.WHITE : tde.gui.display.getSystemColor(SWT.COLOR_WIDGET_BACKGROUND));
		aGC.fillRoundRectangle(aF.x, aF.y, aF.width, aF.height, 6, 6);
		aGC.setForeground(aFocus ? c.VIOLET : tde.gui.display.getSystemColor(SWT.COLOR_GRAY));
		aGC.setLineWidth(aFocus ? 2 : 1);
		aGC.drawRoundRectangle(aF.x, aF.y, aF.width, aF.height, 6, 6);
		aGC.setLineWidth(1);
		hotspots.add(new Object[] {aF, "field", null, null});
		String aT = nav.inputText();
		Font aOld = aGC.getFont();
		aGC.setFont(tde.gui.display.getSystemFont());
		int aTH = aGC.getFontMetrics().getHeight();
		int aTX = aF.x+6, aTW = aF.width-12;
		aGC.setClipping(aF.x+3, aF.y+1, aF.width-6, aF.height-2);
		//All the lines of the message, the line of the field (with the caret) at its place
		int aCur = Math.max(0, Math.min(aLines.size(), nav.inputCurrent()));
		int aN = aLines.size()+1;
		boolean aEmpty = aN == 1 && (aT == null || aT.isEmpty());
		if(aEmpty) {
			aGC.setForeground(tde.gui.display.getSystemColor(SWT.COLOR_GRAY));
			String aH = nav.inputHint();
			if(aH != null) {
				aGC.drawText(aH, aTX, aMid-aTH/2, true);
			}
			if(aFocus) {
				aGC.setForeground(c.CUBAIX_BLUE);
				aGC.drawLine(aTX, aMid-aTH/2+1, aTX, aMid+aTH/2-1);
			}
		}
		else {
			//The lines from the top of the field, the last one on the row of the icons
			int aY0 = aMid-aTH/2-(aN-1)*aTH;
			Color aTextC = aOn ? tde.gui.display.getSystemColor(SWT.COLOR_BLACK) : tde.gui.display.getSystemColor(SWT.COLOR_GRAY);
			for(int i = 0, k = 0;i < aN;i++) {
				int aLY = aY0+i*aTH;
				if(i == aCur) {
					String aL = aT == null ? "" : aT;
					int aCaret = Math.max(0, Math.min(aL.length(), nav.inputCaret()));
					int aCX = aGC.textExtent(aL.substring(0, aCaret)).x;
					//Shifted to the left when the caret would be out of the field
					int aShift = Math.max(0, aCX-aTW+4);
					aGC.setForeground(aTextC);
					aGC.drawText(aL, aTX-aShift, aLY, true);
					if(aFocus) {
						aGC.setForeground(c.CUBAIX_BLUE);
						aGC.drawLine(aTX-aShift+aCX, aLY+1, aTX-aShift+aCX, aLY+aTH-1);
					}
				}
				else {
					aGC.setForeground(aTextC);
					aGC.drawText(aLines.get(k++), aTX, aLY, true);
				}
			}
		}
		aGC.setClipping((Rectangle)null);
		aGC.setFont(aOld);
	}

	void paintBar(GC aGC,Rectangle aR) {
		ColorsSwt c = tde.gui.colorsSwt;
		paintInput(aGC, aR);
		int aY = aR.height-BAR_H;
		aGC.setBackground(c.WHITE);
		if(perPixel) {
			aGC.setAlpha(BAR_ALPHA);
		}
		aGC.fillRectangle(0, aY, aR.width, BAR_H);
		aGC.setAlpha(255);
		aGC.setForeground(tde.gui.display.getSystemColor(SWT.COLOR_GRAY));
		aGC.setLineWidth(1);
		aGC.drawLine(PAD, aY, aR.width-PAD, aY);
		int aCx = aR.width/2;
		int aMid = aY+BAR_H/2;
		String[][] aBs = {{"prev", "Assistant.PrevDiscussion"}, {"new", "Assistant.NewDiscussion"}, {"next", "Assistant.NextDiscussion"}};
		int[] aXs = {aCx-40, aCx, aCx+40};
		for(int b = 0;b < 3;b++) {
			boolean aOn = enabled(aBs[b][0]);
			Color aCol = aOn ? c.VIOLET : tde.gui.display.getSystemColor(SWT.COLOR_GRAY);
			aGC.setForeground(aCol);
			aGC.setBackground(aCol);
			aGC.setLineWidth(2);
			int x = aXs[b];
			if(b == 1) {
				//A bubble with a "+"
				aGC.drawRoundRectangle(x-10, aMid-8, 20, 14, 6, 6);
				aGC.fillPolygon(new int[] {x-5, aMid+5, x-1, aMid+5, x-6, aMid+10});
				aGC.drawLine(x-4, aMid-1, x+4, aMid-1);
				aGC.drawLine(x, aMid-5, x, aMid+3);
			}
			else {
				int d = b == 0 ? -1 : 1;
				aGC.fillPolygon(new int[] {x+d*6, aMid, x-d*4, aMid-7, x-d*4, aMid+7});
			}
			hotspots.add(new Object[] {new Rectangle(x-13, aY+2, 26, BAR_H-4), aBs[b][0], null, tde.gui.lngs.get(aBs[b][1])});
		}
		if(nav != null && nav.count() > 0) {
			aGC.setFont(small);
			aGC.setForeground(tde.gui.display.getSystemColor(SWT.COLOR_DARK_GRAY));
			String aPos = (nav.index()+1)+" / "+nav.count();
			Point aE = aGC.textExtent(aPos);
			aGC.drawText(aPos, aCx+62, aMid-aE.y/2, true);
		}
	}

	/** The edges of the panel under the point of the canvas (DRAG_LEFT...), 0 = none */
	int edgesAt(int aX,int aY) {
		if(compact) {
			return 0;
		}
		Rectangle aR = canvas.getClientArea();
		int aE = 0;
		aE |= aX < EDGE ? DRAG_LEFT : aX >= aR.width-EDGE ? DRAG_RIGHT : 0;
		aE |= aY < EDGE ? DRAG_TOP : aY >= aR.height-EDGE ? DRAG_BOTTOM : 0;
		return aE;
	}

	/** Is the point on a line of text of a message (the selection), not on the background (the move) */
	boolean onText(int aX,int aY) {
		GC aGC = new GC(canvas);
		try {
			for(LineBox aB : lines) {
				if(aY < aB.y-2 || aY >= aB.y+aB.h+2) {
					continue;
				}
				aGC.setFont(aB.font);
				int aW = aGC.textExtent(aB.text).x;
				if(aX >= aB.x-BUBBLE_PAD && aX <= aB.x+aW+BUBBLE_PAD) {
					return true;
				}
			}
		}
		finally {
			aGC.dispose();
		}
		return false;
	}

	int cursorAt(int aX,int aY,boolean aHot) {
		if(aHot) {
			return SWT.CURSOR_HAND;
		}
		switch(edgesAt(aX, aY)) {
		case DRAG_LEFT: return SWT.CURSOR_SIZEW;
		case DRAG_RIGHT: return SWT.CURSOR_SIZEE;
		case DRAG_TOP: return SWT.CURSOR_SIZEN;
		case DRAG_BOTTOM: return SWT.CURSOR_SIZES;
		case DRAG_LEFT | DRAG_TOP: return SWT.CURSOR_SIZENW;
		case DRAG_RIGHT | DRAG_TOP: return SWT.CURSOR_SIZENE;
		case DRAG_LEFT | DRAG_BOTTOM: return SWT.CURSOR_SIZESW;
		case DRAG_RIGHT | DRAG_BOTTOM: return SWT.CURSOR_SIZESE;
		}
		return onText(aX, aY) ? SWT.CURSOR_IBEAM : SWT.CURSOR_SIZEALL;
	}

	/** Drag of the background (move) or of the edges (resize) to that point of the display */
	void dragTo(Point aP) {
		Rectangle aA = anchor();
		if(aA == null || dragStart == null || dragBounds == null) {
			return;
		}
		int aDX = aP.x-dragStart.x, aDY = aP.y-dragStart.y;
		Rectangle aR = new Rectangle(dragBounds.x, dragBounds.y, dragBounds.width, dragBounds.height);
		if(drag == DRAG_MOVE) {
			aR.x += aDX;
			aR.y += aDY;
		}
		else {
			if((drag & DRAG_LEFT) != 0) {
				int aW = Math.max(MIN_W, dragBounds.width-aDX);
				aR.x = dragBounds.x+dragBounds.width-aW;
				aR.width = aW;
			}
			if((drag & DRAG_RIGHT) != 0) {
				aR.width = Math.max(MIN_W, dragBounds.width+aDX);
			}
			if((drag & DRAG_TOP) != 0) {
				int aH = Math.max(MIN_H, dragBounds.height-aDY);
				aR.y = dragBounds.y+dragBounds.height-aH;
				aR.height = aH;
			}
			if((drag & DRAG_BOTTOM) != 0) {
				aR.height = Math.max(MIN_H, dragBounds.height+aDY);
			}
			userSize = new Point(aR.width, aR.height);
		}
		userOff = new Point(aR.x-aA.x, aR.y-aA.y);
		place();
		canvas.redraw();
	}

	static LineBox box(int aMsg,Object[] aLine,Font aFont,int aX,int aY,int aH) {
		LineBox aB = new LineBox();
		aB.msg = aMsg;
		aB.text = (String)aLine[0];
		aB.paraEnd = (Boolean)aLine[1];
		aB.font = aFont;
		aB.x = aX;
		aB.y = aY;
		aB.h = aH;
		return aB;
	}

	static int bubbleW(int aW) {
		return Math.max(120, (aW-2*PAD)*4/5);
	}

	Object[] hotspotAt(int aX,int aY) {
		//The bar (drawn last, over the messages) first
		for(int i = hotspots.size()-1;i >= 0;i--) {
			Object[] aH = hotspots.get(i);
			if(((Rectangle)aH[0]).contains(aX, aY)) {
				return aH;
			}
		}
		return null;
	}

	boolean enabled(String aAction) {
		if(nav == null) {
			return false;
		}
		switch(aAction) {
		case "docs": return true;
		case "field": return nav.inputEnabled();
		case "stop": return nav.busy();
		}
		if(nav.busy()) {
			return false;
		}
		switch(aAction) {
		case "prev": return nav.index() > 0;
		case "next": return nav.index() < nav.count()-1;
		case "new": return nav.canNew();
		default: return true;
		}
	}

	/** Line and character under (aX, aY), the nearest line when between them; null when no line */
	int[] hit(int aX,int aY) {
		if(lines.isEmpty()) {
			return null;
		}
		int aBest = 0;
		int aBestD = Integer.MAX_VALUE;
		for(int i = 0;i < lines.size();i++) {
			LineBox aB = lines.get(i);
			int aD = aY < aB.y ? aB.y-aY : aY >= aB.y+aB.h ? aY-(aB.y+aB.h-1) : 0;
			if(aD < aBestD) {
				aBestD = aD;
				aBest = i;
			}
		}
		LineBox aB = lines.get(aBest);
		GC aGC = new GC(canvas);
		try {
			aGC.setFont(aB.font);
			int c = 0;
			while(c < aB.text.length()) {
				int aMid = aB.x+(aGC.textExtent(aB.text.substring(0, c)).x+aGC.textExtent(aB.text.substring(0, c+1)).x)/2;
				if(aX < aMid) {
					break;
				}
				c++;
			}
			return new int[] {aBest, c};
		}
		finally {
			aGC.dispose();
		}
	}

	/** Selection ordered: {first line, its character, last line, its character}, null when empty */
	int[] selection() {
		if(selL0 < 0 || selL1 < 0 || selL0 >= lines.size() || selL1 >= lines.size()) {
			return null;
		}
		boolean aFwd = selL0 < selL1 || (selL0 == selL1 && selC0 <= selC1);
		int[] aS = aFwd ? new int[] {selL0, selC0, selL1, selC1} : new int[] {selL1, selC1, selL0, selC0};
		return aS[0] == aS[2] && aS[1] == aS[3] ? null : aS;
	}

	/** The text selected, its lines joined back as they were written */
	public String selectedText() {
		int[] aS = selection();
		if(aS == null) {
			return "";
		}
		StringBuilder aSB = new StringBuilder();
		for(int i = aS[0];i <= aS[2];i++) {
			LineBox aB = lines.get(i);
			int c0 = i == aS[0] ? Math.min(aS[1], aB.text.length()) : 0;
			int c1 = i == aS[2] ? Math.min(aS[3], aB.text.length()) : aB.text.length();
			aSB.append(aB.text, c0, Math.max(c0, c1));
			if(i < aS[2]) {
				aSB.append(aB.paraEnd || lines.get(i+1).msg != aB.msg ? "\n" : " ");
			}
		}
		return aSB.toString();
	}

	/** The whole discussion, one message per paragraph */
	String allText() {
		StringBuilder aSB = new StringBuilder();
		for(Msg aM : msgs) {
			aSB.append(aM.kind == USER ? "> " : "").append(aM.text).append("\n\n");
		}
		return aSB.toString().trim();
	}

	/** Copies the selection to the clipboard; false when nothing is selected */
	public boolean copySelection() {
		String aT = selectedText();
		if(aT.isEmpty()) {
			return false;
		}
		copy(aT);
		return true;
	}

	void copy(String aText) {
		if(aText == null || aText.isEmpty()) {
			return;
		}
		org.eclipse.swt.dnd.Clipboard aCB = new org.eclipse.swt.dnd.Clipboard(tde.gui.display);
		try {
			aCB.setContents(new Object[] {aText}, new org.eclipse.swt.dnd.Transfer[] {org.eclipse.swt.dnd.TextTransfer.getInstance()});
		}
		finally {
			aCB.dispose();
		}
	}

	/** Lines of aText at the width aW, each with "end of a paragraph" */
	static List<Object[]> wrapMarked(GC aGC,String aText,int aW) {
		List<Object[]> aL = new ArrayList<Object[]>();
		for(String aPara : aText.split("\n", -1)) {
			List<String> aLs = wrap(aGC, aPara, aW);
			for(int i = 0;i < aLs.size();i++) {
				aL.add(new Object[] {aLs.get(i), i == aLs.size()-1});
			}
		}
		return aL;
	}

	/** Draws the line aB (its part selected highlighted first) */
	void drawLine(GC aGC,LineBox aB,int aIndex,int[] aSel) {
		lines.add(aB);
		if(aSel != null && aIndex >= aSel[0] && aIndex <= aSel[2]) {
			int c0 = aIndex == aSel[0] ? Math.min(aSel[1], aB.text.length()) : 0;
			int c1 = aIndex == aSel[2] ? Math.min(aSel[3], aB.text.length()) : aB.text.length();
			int x0 = aB.x+aGC.textExtent(aB.text.substring(0, c0)).x;
			int x1 = aB.x+aGC.textExtent(aB.text.substring(0, Math.max(c0, c1))).x;
			if(aIndex < aSel[2] && c1 >= aB.text.length()) {
				//The selection goes on: a space at the end
				x1 += aGC.textExtent(" ").x;
			}
			Color aOld = aGC.getBackground();
			aGC.setBackground(selBck);
			aGC.fillRectangle(x0, aB.y, x1-x0, aB.h);
			aGC.setBackground(aOld);
		}
		aGC.drawText(aB.text, aB.x, aB.y, true);
	}

	void paint(GC aGC) {
		Rectangle aR = canvas.getClientArea();
		ColorsSwt c = tde.gui.colorsSwt;
		aGC.setAntialias(SWT.ON);
		aGC.setTextAntialias(SWT.ON);
		aGC.setBackground(c.WHITE);
		if(perPixel) {
			aGC.setAlpha(BACK_ALPHA);
		}
		aGC.fillRectangle(aR);
		aGC.setAlpha(255);
		Color aViolet = c.VIOLET;
		//Layout from the bottom
		int aW = aR.width;
		int aBubbleW = bubbleW(aW);
		List<Object[]> aItems = new ArrayList<Object[]>();
		int aTotal = PAD;
		for(Msg aM : msgs) {
			aGC.setFont(fontOf(aM.kind));
			List<Object[]> aLines = wrapMarked(aGC, aM.text, aBubbleW-2*BUBBLE_PAD-(aM.kind == USER ? REUSE_W : 0));
			int aLineH = aGC.getFontMetrics().getHeight();
			int aH = aLines.size()*aLineH+(aM.kind == STEP ? 2 : 2*BUBBLE_PAD+6);
			aItems.add(new Object[] {aM, aLines, aLineH, aH});
			aTotal += aH;
		}
		List<String> aStatus = null;
		int aStatusH = 0;
		if(status != null) {
			aGC.setFont(small);
			aStatus = wrap(aGC, status, aW-2*PAD);
			aStatusH = aStatus.size()*aGC.getFontMetrics().getHeight()+6;
			aTotal += aStatusH;
		}
		aTotal += PAD+BAR_H+inputH(aGC);
		int y = Math.min(PAD, aR.height-aTotal+PAD)+scroll;
		hotspots.clear();
		int[] aSel = selection();
		lines.clear();
		int aIndex = 0;
		int aMsgI = -1;
		for(Object[] aI : aItems) {
			Msg aM = (Msg)aI[0];
			aMsgI++;
			@SuppressWarnings("unchecked")
			List<Object[]> aLines = (List<Object[]>)aI[1];
			int aLineH = (Integer)aI[2];
			int aH = (Integer)aI[3];
			aGC.setFont(fontOf(aM.kind));
			if(aM.kind == STEP || aM.kind == INFO) {
				if(perPixel) {
					//The steps without bubble: a light backing, legible over the image
					int aTW = 0;
					for(Object[] aL : aLines) {
						aTW = Math.max(aTW, aGC.textExtent((String)aL[0]).x);
					}
					aGC.setBackground(c.WHITE);
					aGC.setAlpha(STEP_ALPHA);
					aGC.fillRoundRectangle(PAD+BUBBLE_PAD-4, y, aTW+8, aH, 6, 6);
					aGC.setAlpha(255);
				}
				aGC.setForeground(aM.kind == STEP ? aViolet : c.CUBAIX_BLUE);
				int ty = y+1;
				for(Object[] aL : aLines) {
					drawLine(aGC, box(aMsgI, aL, fontOf(aM.kind), PAD+BUBBLE_PAD, ty, aLineH), aIndex++, aSel);
					ty += aLineH;
				}
				y += aH;
				continue;
			}
			int aTextW = 0;
			for(Object[] aL : aLines) {
				aTextW = Math.max(aTextW, aGC.textExtent((String)aL[0]).x);
			}
			int bw = aTextW+2*BUBBLE_PAD;
			int bh = aH-6;
			int bx = aM.kind == USER ? aW-PAD-REUSE_W-bw : PAD;
			int by = y+3;
			aGC.setBackground(aM.kind == USER ? userBck : c.WHITE);
			aGC.fillRoundRectangle(bx, by, bw, bh, 12, 12);
			aGC.setForeground(aM.kind == USER ? c.CUBAIX_BLUE : aViolet);
			aGC.drawRoundRectangle(bx, by, bw-1, bh-1, 12, 12);
			aGC.setForeground(aM.kind == USER ? c.BLACK : c.CUBAIX_BLUE);
			int ty = by+BUBBLE_PAD;
			for(Object[] aL : aLines) {
				drawLine(aGC, box(aMsgI, aL, fontOf(aM.kind), bx+BUBBLE_PAD, ty, aLineH), aIndex++, aSel);
				ty += aLineH;
			}
			if(aM.kind == USER) {
				//The question put back into the field, to send it again after a change
				Rectangle aRR = new Rectangle(aW-PAD-REUSE_W+3, by+(Math.min(bh, 30)-16)/2, 16, 16);
				org.eclipse.swt.graphics.Image aImg = tde.gui.imgsSwt.getIcon("redo.png");
				if(aImg != null) {
					aGC.drawImage(aImg, 0, 0, aImg.getBounds().width, aImg.getBounds().height, aRR.x, aRR.y, 16, 16);
				}
				hotspots.add(new Object[] {aRR, "reuse", aM.text, tde.gui.lngs.get("Assistant.Reuse")});
			}
			y += aH;
		}
		if(aStatus != null) {
			aGC.setFont(small);
			aGC.setForeground(aViolet);
			int aLineH = aGC.getFontMetrics().getHeight();
			int ty = y+3;
			if(perPixel) {
				int aTW = 0;
				for(String aL : aStatus) {
					aTW = Math.max(aTW, aGC.textExtent(aL).x);
				}
				aGC.setBackground(c.WHITE);
				aGC.setAlpha(STEP_ALPHA);
				aGC.fillRoundRectangle(PAD-4, ty, aTW+8, aStatus.size()*aLineH, 6, 6);
				aGC.setAlpha(255);
			}
			for(String aL : aStatus) {
				aGC.drawText(aL, PAD, ty, true);
				ty += aLineH;
			}
		}
		paintBar(aGC, aR);
		aGC.setForeground(aViolet);
		aGC.setLineWidth(2);
		aGC.drawRectangle(1, 1, aR.width-2, aR.height-2);
	}
}
