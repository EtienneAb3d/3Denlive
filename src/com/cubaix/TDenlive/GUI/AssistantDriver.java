package com.cubaix.TDenlive.GUI;

import java.io.File;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Vector;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Supplier;

import org.eclipse.swt.SWT;
import org.eclipse.swt.browser.Browser;
import org.eclipse.swt.custom.CCombo;
import org.eclipse.swt.custom.CLabel;
import org.eclipse.swt.custom.CTabFolder;
import org.eclipse.swt.custom.CTabItem;
import org.eclipse.swt.graphics.Image;
import org.eclipse.swt.graphics.Point;
import org.eclipse.swt.widgets.ToolBar;
import org.eclipse.swt.widgets.ToolItem;
import org.eclipse.swt.graphics.Rectangle;
import org.eclipse.swt.widgets.Button;
import org.eclipse.swt.widgets.Canvas;
import org.eclipse.swt.widgets.Combo;
import org.eclipse.swt.widgets.Composite;
import org.eclipse.swt.widgets.Control;
import org.eclipse.swt.widgets.Event;
import org.eclipse.swt.widgets.Label;
import org.eclipse.swt.widgets.Link;
import org.eclipse.swt.widgets.Scale;
import org.eclipse.swt.widgets.ScrollBar;
import org.eclipse.swt.widgets.Shell;
import org.eclipse.swt.widgets.Slider;
import org.eclipse.swt.widgets.Spinner;
import org.eclipse.swt.widgets.TabFolder;
import org.eclipse.swt.widgets.TabItem;
import org.eclipse.swt.widgets.Table;
import org.eclipse.swt.widgets.TableItem;
import org.eclipse.swt.widgets.Text;
import org.eclipse.swt.widgets.Tree;
import org.eclipse.swt.widgets.TreeItem;

import com.cubaix.TDenlive.TDenlive;
import com.cubaix.TDenlive.GUI.widgets.LabelScale;
import com.cubaix.TDenlive.GUI.widgets.ScaleBar;
import com.cubaix.TDenlive.medias.AudioTimeLine;
import com.cubaix.TDenlive.medias.Clip;
import com.cubaix.TDenlive.medias.Media;
import com.cubaix.TDenlive.medias.MediaList;
import com.cubaix.TDenlive.medias.VideoTimeLine;
import com.cubaix.TDenlive.processors.Processor;
import com.cubaix.TDenlive.res.Lngs;
import com.cubaix.TDenlive.utils.StringUtils;

/**
 * Hands of the AI assistant on the interface. snapshot() lists the controls of the visible windows (an id per
 * control: c1, c2...; w1... per window) with what a user sees of them (text, help, icon, value, items) and the
 * language key of their help (Tip.<key>, set by TDeGUI.tip()), plus the state of the project (state()). execute()
 * runs one step of a plan. PRINCIPLE: the assistant drives the interface in place of the user and has no other
 * power: a step is only gestures of a user sent to the controls (notifyListeners: the listeners of the application
 * run as for a real click, drag, typing), the gestures on the parts drawn by the application (media list, time
 * lines, library) included: clicks at the places where they are drawn, scroll bars moved to them. Each gesture is
 * animated by the cursor of the assistant (glide, frame, click ring, typing character by character, drag).
 * The events are sent with asyncExec: a click that opens a window of the application runs its loop, which handles
 * the next steps; a dialog of the system (file chooser, alert) holds the UI thread until the user answers it,
 * waited for (awaitUser()).
 */
public class AssistantDriver {
	//Data of a control: the language key of its help (TDeGUI.tip())
	public static final String TIP_KEY = "3De.tipKey";
	//Data of a shell of the assistant itself (overlay, cursor): not listed
	public static final String OWN = "3De.assistant";
	static final long UI_WAIT_MS = 2500;
	static final int MAX_ITEMS = 40;

	final TDenlive tde;
	//Ids of the last snapshot
	final Map<String,Object> ids = new HashMap<String,Object>();
	final IdentityHashMap<Object,String> idOf = new IdentityHashMap<Object,String>();
	int nextC = 1;
	int nextW = 1;

	public AssistantDriver(TDenlive aTDe) {
		tde = aTDe;
	}

	/** Error of a step, said to the model */
	public static class StepException extends Exception {
		private static final long serialVersionUID = 1L;
		public StepException(String aMsg) {
			super(aMsg);
		}
	}

	/** The UI is blocked by a dialog of the system */
	public static class BlockedException extends StepException {
		private static final long serialVersionUID = 1L;
		public BlockedException() {
			super("the interface is blocked by a dialog window of the system: the user must answer it");
		}
	}

	// ---------------------------------------------------------------- UI thread calls from the worker

	//How long the assistant waits for the user to answer a dialog of the system (file chooser, alert)
	static final long USER_WAIT_MS = 10*60*1000L;
	//Cursor of the assistant (its gestures shown), stop of the user, messages to the discussion
	AssistantCursor cursor = null;
	BooleanSupplier stopped = () -> false;
	Consumer<String> notifier = aS -> {};

	public void setVisual(AssistantCursor aCursor,BooleanSupplier aStopped,Consumer<String> aNotifier) {
		cursor = aCursor;
		stopped = aStopped;
		notifier = aNotifier;
	}

	/** The user pressed Stop */
	public static class StoppedStep extends StepException {
		private static final long serialVersionUID = 1L;
		public StoppedStep() {
			super("stopped by the user");
		}
	}

	void checkStop() throws StepException {
		if(stopped.getAsBoolean()) {
			throw new StoppedStep();
		}
	}

	/**
	 * aS run on the UI thread, its result. A dialog of the system holding the UI thread (file chooser, alert of
	 * the application): waited for, the user answers it (at most USER_WAIT_MS, Stop ends the wait)
	 */
	<T> T ui(Supplier<T> aS) throws Exception {
		if(tde.gui.display.getThread() == Thread.currentThread()) {
			return aS.get();
		}
		CountDownLatch aL = new CountDownLatch(1);
		AtomicReference<T> aR = new AtomicReference<T>();
		AtomicReference<Throwable> aE = new AtomicReference<Throwable>();
		tde.gui.display.asyncExec(() -> {
			try {
				aR.set(aS.get());
			}
			catch(Throwable t) {
				aE.set(t);
			}
			finally {
				aL.countDown();
			}
		});
		awaitUser(aL);
		if(aE.get() != null) {
			Throwable t = aE.get();
			if(t instanceof StepRuntime) {
				throw new StepException(t.getMessage());
			}
			t.printStackTrace(System.err);
			throw new StepException("error: "+t);
		}
		return aR.get();
	}

	/**
	 * Waits for aL: at once, else while a dialog of the system is answered by the user
	 */
	void awaitUser(CountDownLatch aL) throws Exception {
		if(aL.await(UI_WAIT_MS, TimeUnit.MILLISECONDS)) {
			return;
		}
		long aEnd = System.currentTimeMillis()+USER_WAIT_MS;
		while(!aL.await(300, TimeUnit.MILLISECONDS)) {
			if(stopped.getAsBoolean()) {
				throw new StoppedStep();
			}
			if(System.currentTimeMillis() > aEnd) {
				throw new BlockedException();
			}
		}
	}

	/** A step error thrown on the UI thread */
	static class StepRuntime extends RuntimeException {
		private static final long serialVersionUID = 1L;
		StepRuntime(String aMsg) {
			super(aMsg);
		}
	}

	/**
	 * aR (an event sent to a control) run on the UI thread. It may open a window: a window of the application runs
	 * its own loop, which handles the next steps (returns false at once); a dialog of the system holds the UI thread
	 * until the user answers it (waited for)
	 * @return true if it ended
	 */
	//The next event opens a dialog of the system: uiFire() waits for its end (the answer of the user)
	volatile boolean untilEnd = false;

	boolean uiFire(Runnable aR) throws Exception {
		CountDownLatch aL = new CountDownLatch(1);
		AtomicReference<Throwable> aE = new AtomicReference<Throwable>();
		tde.gui.display.asyncExec(() -> {
			try {
				aR.run();
			}
			catch(Throwable t) {
				aE.set(t);
				if(!(t instanceof StepRuntime)) {
					t.printStackTrace(System.err);
				}
			}
			finally {
				aL.countDown();
			}
		});
		boolean aDone = aL.await(UI_WAIT_MS, TimeUnit.MILLISECONDS);
		if(!aDone && untilEnd) {
			//A dialog of the system (file chooser): its end waited for, whether the UI thread still runs the other
			//events meanwhile (macOS) or not
			awaitUser(aL);
			aDone = true;
		}
		else if(!aDone) {
			//A window of the application (its loop handles the other events), or a dialog of the system
			CountDownLatch aProbe = new CountDownLatch(1);
			tde.gui.display.asyncExec(aProbe::countDown);
			if(!aProbe.await(1000, TimeUnit.MILLISECONDS)) {
				awaitUser(aProbe);
				aDone = aL.getCount() == 0;
			}
		}
		if(aE.get() instanceof StepRuntime) {
			throw new StepException(aE.get().getMessage());
		}
		return aDone;
	}

	/**
	 * Waits (at most aMS) until aFind gives something on the UI thread
	 */
	<T> T waitFor(Supplier<T> aFind,long aMS) throws Exception {
		long aEnd = System.currentTimeMillis()+aMS;
		while(true) {
			checkStop();
			T aT = ui(aFind);
			if(aT != null || System.currentTimeMillis() > aEnd) {
				return aT;
			}
			Thread.sleep(150);
		}
	}

	static void sleep(long aMS) {
		try {
			Thread.sleep(aMS);
		}
		catch(InterruptedException e) {
		}
	}


	// ---------------------------------------------------------------- snapshot (UI thread)

	static String clip(String aS,int aMax) {
		if(aS == null) {
			return "";
		}
		aS = aS.replace('\n', ' ').replace('\r', ' ').replace('"', '\'').trim();
		return aS.length() > aMax ? aS.substring(0, aMax-1)+"…" : aS;
	}

	String id(Object aO,boolean aWindow) {
		String aId = idOf.get(aO);
		if(aId == null) {
			aId = aWindow ? "w"+(nextW++) : "c"+(nextC++);
			idOf.put(aO, aId);
			ids.put(aId, aO);
			//What identifies it besides its id: its help key, its text (found again when its panel is made again)
			if(aO instanceof Control) {
				Control aC = (Control)aO;
				Object aK = aC.getData(TIP_KEY);
				String aT = aC instanceof Button ? ((Button)aC).getText() : aC instanceof Label ? ((Label)aC).getText()
						: aC instanceof CLabel ? ((CLabel)aC).getText() : null;
				idDesc.put(aId, new Object[] {aK, aT, aC.getClass()});
			}
		}
		return aId;
	}

	//Id -> {help key, text, class} of its control when listed
	final Map<String,Object[]> idDesc = new HashMap<String,Object[]>();

	/**
	 * The control that replaces the control of aId, disposed since it was listed (a panel made again by a step: the
	 * panel of a clip after select_clip): the visible control of the same help key, else of the same class and text.
	 * UI thread.
	 */
	Control relisted(String aId) {
		Object[] aD = idDesc.get(aId);
		if(aD == null) {
			return null;
		}
		if(aD[0] != null) {
			Control aC = findByKey(aD[0].toString());
			if(aC != null) {
				return aC;
			}
		}
		if(aD[1] != null && !aD[1].toString().isEmpty()) {
			for(Shell aS : windows()) {
				for(Control aC : controlsOf(aS, Control.class)) {
					if(aC.getClass() == aD[2] && shown(aC)) {
						String aT = aC instanceof Button ? ((Button)aC).getText() : aC instanceof Label ? ((Label)aC).getText()
								: aC instanceof CLabel ? ((CLabel)aC).getText() : null;
						if(aD[1].equals(aT)) {
							return aC;
						}
					}
				}
			}
		}
		return null;
	}

	/**
	 * Help of a control: in the language of the interface, and in English (the documentation) when it differs
	 */
	String help(Control aC) {
		String aTip = aC.getToolTipText();
		Object aKey = aC.getData(TIP_KEY);
		StringBuilder aSB = new StringBuilder();
		if(aKey != null) {
			aSB.append(" key=").append(aKey);
		}
		if(aTip != null && !aTip.trim().isEmpty()) {
			aSB.append(" help=\"").append(clip(aTip, 90)).append("\"");
			if(aKey != null && !"EN".equalsIgnoreCase(tde.config.lng)) {
				String aEn = Lngs.text("EN", "Tip."+aKey);
				if(aEn != null && !aEn.equals(aTip)) {
					aSB.append(" en=\"").append(clip(aEn, 90)).append("\"");
				}
			}
		}
		return aSB.toString();
	}

	/**
	 * The label shown before a field (" label=\"Name:\"", "" if none): the nearest text label before it among its
	 * siblings, else among the siblings of its parent (a field in its own frame)
	 */
	/** The text of the label before aC ("" when none) */
	static String labelText(Control aC) {
		String aL = label(aC);
		return aL == null ? "" : aL.replaceFirst("^ label=\"", "").replaceFirst("\"$", "");
	}

	static String label(Control aC) {
		for(Control aF = aC;aF != null && aF.getParent() != null && !(aF instanceof Shell);aF = aF.getParent()) {
			Control[] aSibs = aF.getParent().getChildren();
			int i = java.util.Arrays.asList(aSibs).indexOf(aF);
			for(int k = i-1;k >= 0 && k >= i-2;k--) {
				Control aS = aSibs[k];
				String aT = aS instanceof Label ? ((Label)aS).getText() : aS instanceof CLabel ? ((CLabel)aS).getText() : null;
				if(aT != null && !aT.trim().isEmpty() && !aS.isListening(SWT.MouseDown)) {
					//A short label (a letter: R, G, B...) completed by the name of its row (Color 1)
					if(aT.trim().length() <= 3) {
						for(Control aR : aF.getParent().getChildren()) {
							String aRT = aR instanceof Label ? ((Label)aR).getText() : aR instanceof CLabel ? ((CLabel)aR).getText() : null;
							if(aR == aS) {
								break;
							}
							if(aRT != null && aRT.trim().length() > 3) {
								aT = aRT.trim()+" "+aT.trim();
								break;
							}
						}
					}
					return " label=\""+clip(aT, 50)+"\"";
				}
				if(!(aS instanceof Label || aS instanceof CLabel)) {
					break;
				}
			}
			if(aF != aC) {
				break;
			}
		}
		return "";
	}

	String icon(Image aI) {
		String aN = aI == null ? null : tde.gui.imgsSwt.nameOf(aI);
		return aN == null ? "" : " icon="+aN;
	}

	static boolean shown(Control aC) {
		return aC != null && !aC.isDisposed() && aC.isVisible();
	}

	/**
	 * The controls of the visible windows (main window first, then the others), with their ids (new ids: the
	 * previous ones are forgotten)
	 */
	public String snapshot() {
		return snapshot(false);
	}

	/**
	 * Same, the windows other than the main one first when aOthersFirst: the list given to the executor is cut at a maximum of
	 * characters and the main window alone is longer than it, so the window the executor has to answer (the import window with
	 * its Done button, a question) was cut off and never seen: it ended the request with that window open
	 */
	public String snapshot(boolean aOthersFirst) {
		ids.clear();
		idOf.clear();
		nextC = 1;
		nextW = 1;
		StringBuilder aSB = new StringBuilder();
		List<Shell> aShells = new ArrayList<Shell>();
		aShells.add(tde.gui.shell);
		for(Shell aS : tde.gui.display.getShells()) {
			collectShells(aS, aShells);
		}
		Map<Control,String> aSections = sections();
		//A modal window open: only it (and its own windows) can be used, the others are not listed (the model
		//planned clicks on the main window below it again and again)
		Shell aModalTop = null;
		for(Shell aS : aShells) {
			if(aS != tde.gui.shell && !aS.isDisposed() && aS.isVisible() && isModal(aS)
					&& (aModalTop == null || isChildOf(aS, aModalTop))) {
				aModalTop = aS;
			}
		}
		if(aModalTop != null) {
			aSB.append("ONLY the window \"").append(clip(aModalTop.getText(), 80)).append("\" can be used now (modal): the ")
				.append("main window and the others are blocked below it and not listed. Do the request with its controls ")
				.append("(or a gesture that works in it), then close it with its buttons.\n");
		}
		if(aOthersFirst) {
			aShells.remove(tde.gui.shell);
			aShells.add(tde.gui.shell);
		}
		for(Shell aS : aShells) {
			if(aS.isDisposed() || !aS.isVisible()) {
				continue;
			}
			if(aModalTop != null && aS != aModalTop && !isChildOf(aS, aModalTop)) {
				continue;
			}
			boolean aModal = aS != tde.gui.shell && (aS.getStyle() & (SWT.APPLICATION_MODAL | SWT.PRIMARY_MODAL | SWT.SYSTEM_MODAL)) != 0;
			aSB.append("\n# Window ").append(id(aS, true)).append(" \"").append(clip(aS.getText(), 80)).append("\"")
				.append(aModal ? " (modal, in front: fill it and close it with its buttons before anything else)" : "")
				.append(aS == tde.gui.shell ? " (main window)" : "").append("\n");
			walk(aS, aSB, aSections);
		}
		return aSB.toString();
	}

	void collectShells(Shell aS,List<Shell> aL) {
		if(aS.isDisposed() || aL.contains(aS) || aS.getData(OWN) != null) {
			return;
		}
		if(aS.isVisible()) {
			aL.add(aS);
		}
		for(Shell aC : aS.getShells()) {
			collectShells(aC, aL);
		}
	}

	Map<Control,String> sections() {
		Map<Control,String> aM = new IdentityHashMap<Control,String>();
		TDeGUI g = tde.gui;
		put(aM, g.toolBar, "Main toolbar (top of the window)");
		if(g.mediaListControlGUI != null) {
			put(aM, g.mediaListControlGUI.container, "Media list (left column, top)");
		}
		if(g.montageListGUI != null) {
			put(aM, g.montageListGUI.canvas, null);
		}
		if(g.monitorControlGUI != null) {
			put(aM, g.monitorControlGUI.container, "Monitor (center): its toolbar, image, ruler and player controls");
		}
		if(g.playerControlGUI != null) {
			put(aM, g.playerControlGUI.container, "Player controls (below the monitor)");
		}
		if(g.browserGUI != null) {
			put(aM, g.browserGUI.container, "Web page / documentation shown in the center instead of the monitor");
		}
		if(g.multiPropsPanel != null) {
			put(aM, g.multiPropsPanel.container, "Properties / processors panel (right of the monitor)");
		}
		if(g.processorLibGUI != null) {
			put(aM, g.processorLibGUI.container, "Processor library (panel of the + button above the processors of the clip)");
		}
		return aM;
	}

	static void put(Map<Control,String> aM,Control aC,String aName) {
		if(aC != null && !aC.isDisposed()) {
			aM.put(aC, aName);
		}
	}

	void walk(Composite aParent,StringBuilder aSB,Map<Control,String> aSections) {
		for(Control aC : aParent.getChildren()) {
			if(!shown(aC) || aC.getData(OWN) != null) {
				continue;
			}
			String aSection = aSections.get(aC);
			if(aSection != null) {
				aSB.append("## ").append(aSection).append("\n");
			}
			if(describe(aC, aSB)) {
				continue;
			}
			if(aC instanceof Composite) {
				walk((Composite)aC, aSB, aSections);
			}
		}
	}

	/**
	 * One line for aC
	 * @return true if its children are not to be listed
	 */
	boolean describe(Control aC,StringBuilder aSB) {
		String aDis = aC.isEnabled() ? "" : " disabled";
		Object aLS = aC.getData(LabelScale.ASSISTANT_KEY);
		if(aLS instanceof LabelScale) {
			LabelScale aS = (LabelScale)aLS;
			//Its help (LabelScale.tip()) is on its children, after the help of their own buttons
			Control aTipC = null;
			if(aC.getData(TIP_KEY) != null) {
				for(Control aK : ((Composite)aC).getChildren()) {
					if(aK.getToolTipText() != null && aC.getData(TIP_KEY).equals(aK.getData(TIP_KEY))) {
						aTipC = aK;
						break;
					}
				}
			}
			aSB.append(id(aS, false)).append(" slider \"").append(clip(aS.getLabel(), 30)).append("\" value=")
				.append(aS.getSelection()).append(" min=").append(aS.getMin()).append(" max=").append(aS.getMax())
				.append(aTipC != null ? help(aTipC) : "").append(aDis).append("\n");
			return true;
		}
		if(tde.gui.assistantGUI != null && aC == tde.gui.assistantGUI.field()) {
			return true;
		}
		if(aC instanceof Button) {
			Button aB = (Button)aC;
			int aSt = aB.getStyle();
			String aKind = (aSt & SWT.CHECK) != 0 ? "checkbox" : (aSt & SWT.RADIO) != 0 ? "radio" : (aSt & SWT.TOGGLE) != 0 ? "toggle" : "button";
			aSB.append(id(aB, false)).append(" ").append(aKind).append(" \"").append(clip(aB.getText(), 60)).append("\"")
				.append(icon(aB.getImage())).append(help(aB));
			if(!"button".equals(aKind)) {
				aSB.append(" checked=").append(aB.getSelection());
			}
			aSB.append(aDis).append("\n");
			return true;
		}
		if(aC instanceof CLabel || aC instanceof Label) {
			String aText = aC instanceof CLabel ? ((CLabel)aC).getText() : ((Label)aC).getText();
			Image aImg = aC instanceof CLabel ? ((CLabel)aC).getImage() : ((Label)aC).getImage();
			boolean aClick = aC.isListening(SWT.MouseDown) || aC.isListening(SWT.MouseUp);
			if(aClick) {
				aSB.append(id(aC, false)).append(" button \"").append(clip(aText, 60)).append("\"").append(icon(aImg))
					.append(help(aC)).append(aDis).append("\n");
			}
			else if(aText != null && !aText.trim().isEmpty()) {
				aSB.append("   text \"").append(clip(aText, 100)).append("\"\n");
			}
			return true;
		}
		if(aC instanceof Link) {
			aSB.append(id(aC, false)).append(" link \"").append(clip(((Link)aC).getText().replaceAll("<[^>]*>", ""), 80))
				.append("\"").append(help(aC)).append(aDis).append("\n");
			return true;
		}
		if(aC instanceof Text) {
			Text aT = (Text)aC;
			aSB.append(id(aT, false)).append(" textfield").append(label(aT)).append(" value=\"").append(clip(aT.getText(), 80)).append("\"");
			if(aT.getMessage() != null && !aT.getMessage().isEmpty()) {
				aSB.append(" hint=\"").append(clip(aT.getMessage(), 60)).append("\"");
			}
			aSB.append(help(aT)).append(aT.getEditable() ? "" : " readonly").append(aDis).append("\n");
			return true;
		}
		if(aC instanceof Combo || aC instanceof CCombo) {
			String[] aItems = aC instanceof Combo ? ((Combo)aC).getItems() : ((CCombo)aC).getItems();
			String aSel = aC instanceof Combo ? ((Combo)aC).getText() : ((CCombo)aC).getText();
			aSB.append(id(aC, false)).append(" combo").append(label(aC)).append(" selected=\"").append(clip(aSel, 60)).append("\" items=")
				.append(items(aItems)).append(help(aC)).append(aDis).append("\n");
			return true;
		}
		if(aC instanceof org.eclipse.swt.widgets.List) {
			org.eclipse.swt.widgets.List aL = (org.eclipse.swt.widgets.List)aC;
			String[] aSel = aL.getSelection();
			aSB.append(id(aL, false)).append(" list").append(label(aL)).append(" selected=\"").append(aSel.length > 0 ? clip(aSel[0], 60) : "")
				.append("\" items=").append(items(aL.getItems())).append(help(aL)).append(aDis).append("\n");
			return true;
		}
		if(aC instanceof Spinner) {
			Spinner aS = (Spinner)aC;
			aSB.append(id(aS, false)).append(" number").append(label(aS)).append(" value=").append(aS.getSelection()).append(" min=").append(aS.getMinimum())
				.append(" max=").append(aS.getMaximum()).append(aS.getDigits() > 0 ? " digits="+aS.getDigits() : "")
				.append(help(aS)).append(aDis).append("\n");
			return true;
		}
		if(aC instanceof Scale) {
			Scale aS = (Scale)aC;
			aSB.append(id(aS, false)).append(" slider").append(label(aS)).append(" value=").append(aS.getSelection()).append(" min=").append(aS.getMinimum())
				.append(" max=").append(aS.getMaximum()).append(help(aS)).append(aDis).append("\n");
			return true;
		}
		if(aC instanceof Slider) {
			//Scroll bars of the panels
			return true;
		}
		if(aC instanceof Tree) {
			Tree aT = (Tree)aC;
			aSB.append(id(aT, false)).append(" tree").append(help(aT)).append(aDis).append(" items:\n");
			int[] aN = {0};
			for(TreeItem aI : aT.getItems()) {
				treeItems(aI, "", aSB, aN, 0);
			}
			return true;
		}
		if(aC instanceof Table) {
			Table aT = (Table)aC;
			aSB.append(id(aT, false)).append(" table").append(help(aT)).append(aDis).append(" rows:\n");
			int aN = 0;
			for(TableItem aI : aT.getItems()) {
				if(aN++ >= MAX_ITEMS) {
					aSB.append("    …\n");
					break;
				}
				StringBuilder aRow = new StringBuilder();
				for(int k = 0;k < Math.max(1, aT.getColumnCount());k++) {
					aRow.append(k > 0 ? " | " : "").append(clip(aI.getText(k), 40));
				}
				aSB.append("    \"").append(aRow).append("\"\n");
			}
			return true;
		}
		if(aC instanceof TabFolder) {
			TabFolder aT = (TabFolder)aC;
			aSB.append(id(aT, false)).append(" tabs selected=\"")
				.append(aT.getSelectionIndex() >= 0 ? clip(aT.getItem(aT.getSelectionIndex()).getText(), 40) : "").append("\" items=");
			List<String> aL = new ArrayList<String>();
			for(TabItem aI : aT.getItems()) {
				aL.add(aI.getText());
			}
			aSB.append(items(aL.toArray(new String[0]))).append("\n");
			return false;
		}
		if(aC instanceof CTabFolder) {
			CTabFolder aT = (CTabFolder)aC;
			aSB.append(id(aT, false)).append(" tabs selected=\"")
				.append(aT.getSelection() != null ? clip(aT.getSelection().getText(), 40) : "").append("\" items=");
			List<String> aL = new ArrayList<String>();
			for(CTabItem aI : aT.getItems()) {
				aL.add(aI.getText());
			}
			aSB.append(items(aL.toArray(new String[0]))).append("\n");
			return false;
		}
		if(aC instanceof Browser) {
			aSB.append("   (web page)\n");
			return true;
		}
		if(aC instanceof Canvas && aC.getData(TextureLibrary.ASSISTANT_KEY) != null) {
			TextureLibrary aLib = (TextureLibrary)aC.getData(TextureLibrary.ASSISTANT_KEY);
			aSB.append(id(aC, false)).append(" textures (thumbnails of the texture library; select one by its name with ")
				.append("\"select\", its category is chosen first) items: ").append(String.join("; ", aLib.allLabels())).append("\n");
			return true;
		}
		if(aC instanceof Canvas) {
			String aArea = areaName((Canvas)aC);
			if(aArea != null) {
				aSB.append(id(aC, false)).append(" area \"").append(aArea).append("\"").append(help(aC)).append("\n");
				return true;
			}
		}
		return false;
	}

	String areaName(Canvas aC) {
		TDeGUI g = tde.gui;
		if(g.mediaListGUI != null && aC == g.mediaListGUI.canvas) {
			return "media list: thumbnails of the medias (use select_media / add_to_timeline / open_media_editor)";
		}
		if(g.montageListGUI != null && aC == g.montageListGUI.canvas) {
			return "montage list (left column, bottom)";
		}
		if(g.timeLinesGUI != null && aC == g.timeLinesGUI.canvas) {
			return "time lines: video lines V1.., audio lines A1.., clips (use select_clip / select_line / set_time)";
		}
		if(g.monitorGUI != null && aC == g.monitorGUI.canvas) {
			return "monitor image";
		}
		if(g.monitorRulerGUI != null && aC == g.monitorRulerGUI.canvas) {
			return "monitor ruler: time of the montage (use set_time)";
		}
		return null;
	}

	static String items(String[] aItems) {
		StringBuilder aSB = new StringBuilder("[");
		for(int i = 0;i < aItems.length;i++) {
			if(i >= MAX_ITEMS) {
				aSB.append(", …");
				break;
			}
			aSB.append(i > 0 ? ", " : "").append("\"").append(clip(aItems[i], 40)).append("\"");
		}
		return aSB.append("]").toString();
	}

	void treeItems(TreeItem aI,String aIndent,StringBuilder aSB,int[] aN,int aDepth) {
		if(aN[0]++ >= MAX_ITEMS*3) {
			if(aN[0] == MAX_ITEMS*3+1) {
				aSB.append("    …\n");
			}
			return;
		}
		Object aData = aI.getData();
		aSB.append("    ").append(aIndent).append("\"").append(clip(aI.getText(), 50)).append("\"");
		if(aData instanceof String && !"Unavailable".equals(aData)) {
			aSB.append(" name=").append(aData);
		}
		aSB.append("\n");
		if(aDepth < 3 && (aI.getExpanded() || aI.getParentItem() == null)) {
			for(TreeItem aK : aI.getItems()) {
				treeItems(aK, aIndent+"  ", aSB, aN, aDepth+1);
			}
		}
	}

	// ---------------------------------------------------------------- state of the project (UI thread)

	static final String[] KINDS = {"image", "video", "sound", "shapes", "3D model"};

	public String state() {
		StringBuilder aSB = new StringBuilder();
		aSB.append("Project: ").append(tde.projectName == null ? "new project, never saved" : tde.projectName
				+" in "+tde.projectDir).append(tde.isModified() ? " (unsaved changes)" : "").append("\n");
		aSB.append("Base folder: ").append(defaultProjectsDir()).append(" (~/3Denlive): the windows of files show and take "
				+"the paths relative to it (\"Demos/X/X.3De\" = ").append(defaultProjectsDir()).append("/Demos/X/X.3De); it is also "
				+"the folder of the projects when the user names none\n");
		aSB.append("Projects found there (paths relative to the base folder):").append(projectsFound()).append("\n");
		boolean aMonitor = tde.gui.monitorControlGUI != null && !tde.gui.monitorControlGUI.container.isDisposed()
				&& tde.gui.monitorControlGUI.container.isVisible();
		aSB.append("Center panel: ").append(aMonitor ? "the monitor" : "a web page / the documentation").append("\n");
		if(tde.gui.monitorGUI != null) {
			Media aShown = tde.gui.monitorGUI.getMedia();
			if(aShown == tde.timeLineStack) {
				aSB.append("Monitor shows the montage at ").append(StringUtils.time2Clock(tde.timeLineStack.getRequestedTimePosMS()))
					.append(" (duration ").append(StringUtils.time2Clock(tde.timeLineStack.getMaxTimePosMS())).append(")\n");
			}
			else if(aShown != null) {
				aSB.append("Monitor shows the media \"").append(aShown.displayName()).append("\"\n");
			}
		}
		Vector<Media> aMs = tde.mediaList.mediaList;
		aSB.append("Medias of the media list (").append(aMs.size()).append("):");
		int aN = 0;
		for(Media aM : aMs) {
			if(aN++ >= MAX_ITEMS) {
				aSB.append(" …");
				break;
			}
			int aK = MediaList.kindOf(aM);
			aSB.append(aN == 1 ? " " : "; ").append("\"").append(aM.displayName()).append("\" (")
				.append(aK >= 0 && aK < KINDS.length ? KINDS[aK] : "media").append(MediaList.isStereo(aM) ? ", 3D" : ", 2D")
				.append(tde.selected.medias.contains(aM) ? ", selected" : "").append(")");
		}
		aSB.append("\n");
		aSB.append("Montage edited: \"").append(tde.montage != null ? tde.montage.displayName(tde) : "").append("\", duration ")
			.append(StringUtils.time2Clock(tde.timeLineStack.getMaxTimePosMS())).append(" (").append(sec(tde.timeLineStack.getMaxTimePosMS())).append(" s)\n");
		aSB.append("Lines (video lines from the bottom: V1 is the lowest, the background of the stack; the upper ones are drawn over it):\n");
		Vector<VideoTimeLine> aLines = new Vector<VideoTimeLine>(tde.timeLineStack.videoTimeLineStack);
		aLines.addAll(tde.timeLineStack.audioTimeLineStack);
		for(VideoTimeLine aTL : aLines) {
			aSB.append("Line ").append(aTL.getName()).append(aTL.selState > 0 ? " (selected)" : "").append(aTL instanceof AudioTimeLine ? " (audio)" : " (video)").append(":");
			if(aTL.clipList.isEmpty()) {
				aSB.append(" empty");
			}
			int aC = 0;
			for(Clip aClip : aTL.clipList) {
				if(aC++ >= 20) {
					aSB.append(" …");
					break;
				}
				aSB.append(aC == 1 ? " " : "; ").append("\"").append(aClip.getMedia() != null ? aClip.getMedia().displayName() : "?")
					.append("\" ").append(sec(aClip.getStartTimeMS())).append("-").append(sec(aClip.getMaxTimePosMS())).append(" s")
					//Its fades: where the fade in ends, where the fade out starts (times of the montage)
					.append(aClip.getFadeInMS() > 0 ? " (fade in "+sec(aClip.getStartTimeMS())+"-"+sec(aClip.getStartTimeMS()+aClip.getFadeInMS())+" s)" : "")
					.append(aClip.getFadeOutMS() > 0 ? " (fade out "+sec(aClip.getMaxTimePosMS()-aClip.getFadeOutMS())+"-"+sec(aClip.getMaxTimePosMS())+" s)" : "")
					.append(tde.selected.clips.contains(aClip) ? " (selected)" : "");
			}
			aSB.append("\n");
		}
		if(!tde.selected.clips.isEmpty()) {
			Clip aClip = tde.selected.clips.lastElement();
			aSB.append("Processors of the selected clip:");
			for(Processor aP : aClip.getProcessors()) {
				aSB.append(" ").append(aP.getClass().getSimpleName()).append(aP.isActive ? "" : " (off)").append(",");
			}
			aSB.setLength(aSB.length()-1);
			aSB.append("\n");
		}
		return aSB.toString();
	}

	static String sec(long aMS) {
		return String.format(java.util.Locale.ROOT, "%.1f", aMS/1000.0);
	}

	// ---------------------------------------------------------------- gestures, shown by the cursor of the assistant

	/** Bounds of aC on the display (UI thread), null if not shown */
	static Rectangle onDisplay(Control aC) {
		if(!shown(aC)) {
			return null;
		}
		if(aC instanceof Shell) {
			return aC.getBounds();
		}
		Rectangle aB = aC.getBounds();
		Point aP = aC.getParent().toDisplay(aB.x, aB.y);
		return new Rectangle(aP.x, aP.y, aB.width, aB.height);
	}

	/**
	 * The cursor glides onto the point (aX, aY) of aC and the frame shows aFrame (in aC, null: the whole control)
	 */
	void pointTo(Control aC,int aX,int aY,Rectangle aFrame) throws Exception {
		checkStop();
		//Its window in front first (a window without parent, as the window of the medias and its file chooser, stayed
		//behind the main one: the cursor clicked and typed in a window the user did not see)
		if(ui(() -> toFront(aC))) {
			sleep(300);
		}
		//A control hidden in a scrolled panel (the processors...): scrolled into view first, so that the user sees
		//where the gesture goes
		if(ui(() -> reveal(aC))) {
			sleep(250);
		}
		Object[] aT = ui(() -> {
			if(aC.isDisposed()) {
				return null;
			}
			Point aP = aC.toDisplay(aX, aY);
			Rectangle aR = aFrame == null ? onDisplay(aC) : null;
			if(aFrame != null) {
				Point aO = aC.toDisplay(aFrame.x, aFrame.y);
				aR = new Rectangle(aO.x, aO.y, aFrame.width, aFrame.height);
			}
			return new Object[] {aP, aR};
		});
		if(aT == null) {
			throw new StepException("the control no longer exists");
		}
		if(cursor != null) {
			cursor.move((Point)aT[0], stopped);
			checkStop();
			cursor.highlight((Rectangle)aT[1]);
		}
	}

	/**
	 * The window of aC (and the windows it belongs to) brought in front of the others when it is not the main one and
	 * not already active, without taking the keyboard from a modal window above it. UI thread.
	 * @return true if a window was moved
	 */
	boolean toFront(Control aC) {
		if(aC == null || aC.isDisposed()) {
			return false;
		}
		Shell aS = aC.getShell();
		if(aS == tde.gui.shell || aS.getData(OWN) != null) {
			return false;
		}
		//A panel that never takes the focus (the library of the processors): always in front, made active it would
		//take the place of the main window (its panel closed by the main window deactivated)
		if((aS.getStyle() & SWT.NO_FOCUS) != 0) {
			return false;
		}
		Shell aActive = aS.getDisplay().getActiveShell();
		if(aActive == aS) {
			return false;
		}
		//From the outermost window of the chain to the window of the control
		List<Shell> aChain = new ArrayList<Shell>();
		for(org.eclipse.swt.widgets.Composite aP = aS;aP != null;aP = aP.getParent()) {
			if(aP instanceof Shell && aP != tde.gui.shell) {
				aChain.add(0, (Shell)aP);
			}
		}
		for(Shell aW : aChain) {
			if(!aW.isDisposed() && aW.isVisible()) {
				aW.moveAbove(null);
			}
		}
		aS.forceActive();
		return true;
	}

	/**
	 * Scrolls the scrolled panels holding aC so that it is shown (the inner one first). UI thread.
	 * @return true if something scrolled
	 */
	static boolean reveal(Control aC) {
		if(aC == null || aC.isDisposed()) {
			return false;
		}
		boolean aMoved = false;
		for(Composite aP = aC.getParent();aP != null;aP = aP.getParent()) {
			if(aP instanceof org.eclipse.swt.custom.ScrolledComposite) {
				org.eclipse.swt.custom.ScrolledComposite aSC = (org.eclipse.swt.custom.ScrolledComposite)aP;
				if(aSC.getContent() == null) {
					continue;
				}
				Point aBefore = aSC.getOrigin();
				//The whole control when it fits, else its top (showControl() shows its top left corner)
				Rectangle aB = aC.getDisplay().map(aC.getParent(), aSC.getContent(), aC.getBounds());
				Rectangle aView = aSC.getClientArea();
				int aY = aBefore.y, aX = aBefore.x;
				if(aB.y < aY || aB.y+Math.min(aB.height, aView.height) > aY+aView.height) {
					aY = aB.height <= aView.height ? Math.max(0, aB.y+aB.height-aView.height+8) : aB.y;
					if(aB.y < aY) {
						aY = aB.y;
					}
				}
				if(aB.x < aX || aB.x+Math.min(aB.width, aView.width) > aX+aView.width) {
					aX = Math.max(0, aB.x);
				}
				if(aX != aBefore.x || aY != aBefore.y) {
					aSC.setOrigin(aX, aY);
					aMoved = aMoved || !aSC.getOrigin().equals(aBefore);
				}
			}
		}
		return aMoved;
	}

	/** The cursor onto the middle of aC (the height of a line for a tall one) */
	void pointTo(Control aC) throws Exception {
		Point aS = ui(() -> aC.isDisposed() ? null : aC.getSize());
		if(aS == null) {
			throw new StepException("the control no longer exists");
		}
		pointTo(aC, aS.x/2, Math.min(aS.y/2, 12), null);
	}

	void press() {
		if(cursor != null) {
			cursor.click();
		}
	}

	//Mark of the events sent by the assistant (Event.data): while it works, the other mouse / keyboard events (the
	//user's) are refused by AssistantGUI.blockUser()
	public static final Object SENT = new Object();

	static Event event(Control aC,int aButton) {
		Event aE = new Event();
		aE.data = SENT;
		Rectangle aB = aC.getBounds();
		aE.x = aB.width/2;
		aE.y = Math.min(aB.height/2, 12);
		aE.button = aButton;
		aE.count = 1;
		aE.widget = aC;
		aE.display = aC.getDisplay();
		aE.time = (int)System.currentTimeMillis();
		return aE;
	}

	static Event event(Control aC,int aX,int aY,int aButton,int aCount) {
		Event aE = event(aC, aButton);
		aE.x = aX;
		aE.y = aY;
		aE.count = aCount;
		return aE;
	}

	/**
	 * A click (aCount 2: a double click) of the user at (aX, aY) of aC: the cursor goes there, presses, then the
	 * mouse events
	 * @return true if the events ended (false: a window of the application opened)
	 */
	boolean clickAt(Control aC,int aX,int aY,int aCount,Rectangle aFrame) throws Exception {
		pointTo(aC, aX, aY, aFrame);
		press();
		boolean aDone = uiFire(() -> {
			if(aC.isDisposed()) {
				throw new StepRuntime("the control no longer exists");
			}
			if(!aC.isEnabled()) {
				throw new StepRuntime("the control is disabled");
			}
			aC.notifyListeners(SWT.MouseDown, event(aC, aX, aY, 1, 1));
			if(!aC.isDisposed()) {
				aC.notifyListeners(SWT.MouseUp, event(aC, aX, aY, 1, 1));
			}
		});
		if(aCount > 1 && aDone) {
			press();
			aDone = uiFire(() -> {
				if(aC.isDisposed()) {
					return;
				}
				aC.notifyListeners(SWT.MouseDown, event(aC, aX, aY, 1, 2));
				if(!aC.isDisposed()) {
					aC.notifyListeners(SWT.MouseDoubleClick, event(aC, aX, aY, 1, 2));
				}
				if(!aC.isDisposed()) {
					aC.notifyListeners(SWT.MouseUp, event(aC, aX, aY, 1, 2));
				}
			});
		}
		return aDone;
	}

	/**
	 * A click of the user on aC: a button / checkbox / radio is pressed (its selection event), the other controls
	 * get the mouse events at their middle
	 * @return true if the events ended (false: a window of the application opened)
	 */
	boolean clickControl(Control aC,boolean aDouble) throws Exception {
		String aKey = ui(() -> aC.isDisposed() ? null : (String)aC.getData(TIP_KEY));
		if(aKey != null && SYSTEM_DIALOG_KEYS.contains(";"+aKey+";")) {
			//The dialog of the system holds the interface: said before it opens, then its end waited for
			notifier.accept(tde.gui.lngs.get("Assistant.SystemDialog"));
			sleep(700);
			untilEnd = true;
			try {
				return clickControlNow(aC, aDouble);
			}
			finally {
				untilEnd = false;
			}
		}
		return clickControlNow(aC, aDouble);
	}

	boolean clickControlNow(Control aC,boolean aDouble) throws Exception {
		if(!(aC instanceof Button) && !(aC instanceof Link)) {
			Point aS = ui(() -> aC.isDisposed() ? null : aC.getSize());
			if(aS == null) {
				throw new StepException("the control no longer exists");
			}
			if(aC instanceof Text || aC instanceof Combo) {
				ui(() -> aC.setFocus());
			}
			return clickAt(aC, aS.x/2, Math.min(aS.y/2, 12), aDouble ? 2 : 1, null);
		}
		pointTo(aC);
		press();
		return uiFire(() -> {
			if(aC.isDisposed()) {
				throw new StepRuntime("the control no longer exists");
			}
			if(!aC.isEnabled()) {
				throw new StepRuntime("the control is disabled");
			}
			if(aC instanceof Link) {
				Event aE = event(aC, 1);
				aE.text = ((Link)aC).getText().replaceAll("(?s).*<a[^>]*?(href=\"([^\"]*)\")?[^>]*>.*", "$2");
				aC.notifyListeners(SWT.Selection, aE);
				return;
			}
			Button aB = (Button)aC;
			if((aB.getStyle() & (SWT.CHECK | SWT.TOGGLE)) != 0) {
				aB.setSelection(!aB.getSelection());
			}
			else if((aB.getStyle() & SWT.RADIO) != 0) {
				selectRadio(aB);
			}
			aB.notifyListeners(SWT.Selection, event(aB, 1));
			if(aDouble && !aB.isDisposed()) {
				aB.notifyListeners(SWT.DefaultSelection, event(aB, 1));
			}
		});
	}

	//Help keys of the buttons that open a dialog of the system (file chooser): the user answers it
	//(none since the dialogs of the system were replaced by those of the application: AppFileDialog...)
	static final String SYSTEM_DIALOG_KEYS = ";";

	static void selectRadio(Button aB) {
		for(Control aS : aB.getParent().getChildren()) {
			if(aS instanceof Button && aS != aB && (aS.getStyle() & SWT.RADIO) != 0) {
				((Button)aS).setSelection(false);
			}
		}
		aB.setSelection(true);
	}

	/**
	 * Text typed by the user into aC (a text field, an editable combo, a number field): a click into it, its text
	 * selected and replaced, then the characters one after the other, Enter if asked
	 */
	void typeInto(Control aC,String aText,boolean aEnter) throws Exception {
		clickAt(aC, 8, Math.min(ui(() -> aC.getSize().y)/2, 12), 1, null);
		boolean aOk = ui(() -> {
			if(aC.isDisposed() || !aC.isEnabled()) {
				return false;
			}
			if(aC instanceof Text && !((Text)aC).getEditable()) {
				return false;
			}
			aC.setFocus();
			return aC instanceof Text || aC instanceof Combo || aC instanceof Spinner;
		});
		if(!aOk) {
			throw new StepException("not an editable text field");
		}
		if(aC instanceof Spinner) {
			ui(() -> {
				Spinner aS = (Spinner)aC;
				try {
					double aV = Double.parseDouble(aText.trim().replace(',', '.'));
					aS.setSelection((int)Math.round(aV*Math.pow(10, aS.getDigits())));
				}
				catch(NumberFormatException e) {
					throw new StepRuntime("not a number: "+aText);
				}
				aS.notifyListeners(SWT.Selection, event(aS, 0));
				aS.notifyListeners(SWT.Modify, event(aS, 0));
				return null;
			});
		}
		else {
			//Selected (as a triple click), then replaced character by character
			ui(() -> {
				if(aC instanceof Text) {
					((Text)aC).selectAll();
				}
				return null;
			});
			sleep(250);
			int aN = aText.length();
			long aPerChar = aN == 0 ? 0 : Math.max(12, Math.min(70, 1800/aN));
			if(aN == 0) {
				setText(aC, "");
			}
			for(int i = 1;i <= aN;i++) {
				checkStop();
				String aPart = aText.substring(0, i);
				setText(aC, aPart);
				sleep(aPerChar);
			}
		}
		if(aEnter) {
			sleep(150);
			uiFire(() -> {
				if(aC.isDisposed()) {
					return;
				}
				Event aE = event(aC, 0);
				aE.character = SWT.CR;
				aE.keyCode = SWT.CR;
				aC.notifyListeners(SWT.KeyDown, aE);
				if(!aC.isDisposed()) {
					aC.notifyListeners(SWT.DefaultSelection, event(aC, 0));
				}
				if(!aC.isDisposed()) {
					aC.notifyListeners(SWT.KeyUp, aE);
				}
			});
		}
	}

	void setText(Control aC,String aText) throws Exception {
		ui(() -> {
			if(aC.isDisposed()) {
				return null;
			}
			if(aC instanceof Text) {
				Text aT = (Text)aC;
				aT.setText(aText);
				aT.setSelection(aT.getText().length());
			}
			else if(aC instanceof Combo) {
				((Combo)aC).setText(aText);
				aC.notifyListeners(SWT.Modify, event(aC, 0));
			}
			return null;
		});
	}

	/**
	 * The bar of aS dragged by the mouse from its value to aValue (cursor following the thumb)
	 */
	void dragSlider(LabelScale aS,int aValue) throws Exception {
		ScaleBar aBar = aS.getBar();
		Control aC = aBar.getContainer();
		int[] aXs = ui(() -> new int[] {aBar.xOf(aBar.getSelection()), aBar.xOf(aValue), aC.getSize().y/2});
		Rectangle aFrame = ui(() -> new Rectangle(0, 0, aC.getSize().x, aC.getSize().y));
		pointTo(aC, aXs[0], aXs[2], aFrame);
		press();
		uiFire(() -> aC.notifyListeners(SWT.MouseDown, event(aC, aXs[0], aXs[2], 1, 1)));
		int aSteps = 12;
		for(int i = 1;i <= aSteps;i++) {
			checkStop();
			int x = aXs[0]+(aXs[1]-aXs[0])*i/aSteps;
			if(cursor != null) {
				Point aP = ui(() -> aC.toDisplay(x, aXs[2]));
				cursor.jump(aP);
			}
			uiFire(() -> {
				if(!aC.isDisposed()) {
					aC.notifyListeners(SWT.MouseMove, event(aC, x, aXs[2], 0, 0));
				}
			});
			sleep(35);
		}
		uiFire(() -> {
			if(!aC.isDisposed()) {
				aC.notifyListeners(SWT.MouseUp, event(aC, aXs[1], aXs[2], 1, 1));
			}
		});
	}

	/**
	 * A scroll bar (of a canvas) or a Slider dragged by the user to aValue
	 */
	void scrollBar(Control aOwner,org.eclipse.swt.widgets.Widget aBar,boolean aVertical,int aValue) throws Exception {
		int[] aFrom = ui(() -> new int[] {aBar instanceof ScrollBar ? ((ScrollBar)aBar).getSelection() : ((Slider)aBar).getSelection()});
		Point aSize = ui(() -> aOwner.getSize());
		//The cursor on the bar: right edge (vertical) or bottom edge (horizontal) of its owner
		int aX = aVertical ? aSize.x-6 : aSize.x/2;
		int aY = aVertical ? aSize.y/2 : aSize.y-6;
		pointTo(aOwner, aX, aY, aVertical ? new Rectangle(aSize.x-14, 0, 14, aSize.y) : new Rectangle(0, aSize.y-14, aSize.x, 14));
		press();
		int aSteps = 6;
		for(int i = 1;i <= aSteps;i++) {
			checkStop();
			int v = aFrom[0]+(aValue-aFrom[0])*i/aSteps;
			ui(() -> {
				if(aBar.isDisposed()) {
					return null;
				}
				if(aBar instanceof ScrollBar) {
					((ScrollBar)aBar).setSelection(v);
				}
				else {
					((Slider)aBar).setSelection(v);
				}
				Event aE = new Event();
				aE.data = SENT;
				aE.detail = SWT.DRAG;
				aBar.notifyListeners(SWT.Selection, aE);
				return null;
			});
			sleep(40);
		}
	}

	// ---------------------------------------------------------------- execution of a step

	static String str(Map<String,Object> aStep,String aKey) {
		Object aO = aStep.get(aKey);
		if(aO == null) {
			return null;
		}
		if(aO instanceof Double && ((Double)aO) == Math.rint((Double)aO)) {
			return ""+((Double)aO).longValue();
		}
		return aO.toString();
	}

	static double num(Map<String,Object> aStep,String aKey) throws StepException {
		Object aO = aStep.get(aKey);
		if(aO instanceof Number) {
			return ((Number)aO).doubleValue();
		}
		try {
			return Double.parseDouble(String.valueOf(aO).trim().replace(',', '.'));
		}
		catch(Throwable t) {
			//Several values (the list of try_3d given to edit_3d_clip, x18 of Gemma 4 E4B): said so, with the tool that takes them
			if(String.valueOf(aO).matches("\\s*-?[0-9.]+\\s*(,\\s*-?[0-9.]+\\s*)+")) {
				throw new StepException("\""+aKey+"\" must be ONE number, not a list (to compare several values without changing anything: try_3d)");
			}
			throw new StepException("\""+aKey+"\" must be a number");
		}
	}

	static boolean bool(Map<String,Object> aStep,String aKey,boolean aDef) {
		Object aO = aStep.get(aKey);
		if(aO instanceof Boolean) {
			return (Boolean)aO;
		}
		if(aO == null) {
			return aDef;
		}
		return "true".equalsIgnoreCase(aO.toString().trim());
	}

	Object control(Map<String,Object> aStep) throws StepException {
		String aId = str(aStep, "id");
		if(aId == null && str(aStep, "key") != null && !"key".equals(str(aStep, "do"))) {
			//The control named by its help key (key=PlaceS: the slider S of the Placer), as the recipes give them
			String aKey = str(aStep, "key");
			Object[] aF;
			try {
				aF = ui(() -> keyed(findByKey(aKey)));
				if(aF == null && CLIP_PANEL_KEYS.contains(aKey) && openClipPanel()) {
					//A field or button of the clip panel: the panel opened by its title (as the user does), then again
					aF = ui(() -> keyed(findByKey(aKey)));
				}
				if(aF == null && str(aStep, "processor") != null && openProcessorPanel(str(aStep, "processor"))) {
					//A setting of a processor of the selected clip whose panel is closed (processor=<name>): opened by its
					//title, then again
					aF = ui(() -> keyed(findByKey(aKey)));
				}
			}
			catch(StepException e) {
				throw e;
			}
			catch(Exception e) {
				throw new StepException(e.getMessage());
			}
			if(aF == null) {
				throw new StepException("no visible control of help key "+aKey+" (select the clip, then open the panel "
						+"of its processor by its title)");
			}
			return aF[1] != null ? aF[1] : aF[0];
		}
		if(aId == null) {
			//The small models name the control by its text instead of its id: found among the controls listed
			aId = byText(aStep);
		}
		if(aId == null) {
			throw new StepException("\"id\" missing");
		}
		Object aO = ids.get(aId);
		if(aO == null) {
			throw new StepException("no control "+aId+" in the list of the controls");
		}
		if(aO instanceof org.eclipse.swt.widgets.Widget && ((org.eclipse.swt.widgets.Widget)aO).isDisposed()) {
			//Its panel made again by a previous step: the same control found again by its help key or its text
			final String aFId = aId;
			Control aNew = null;
			try {
				aNew = ui(() -> relisted(aFId));
			}
			catch(Exception e) {
			}
			if(aNew == null) {
				throw new StepException("the control "+aId+" no longer exists (the window changed): look, or name it by its "
						+"help key (key=...)");
			}
			return aNew;
		}
		return aO;
	}

	/**
	 * Id of the control listed whose text is the "name" / "text" / "label" of aStep (a button, a label, a check box...),
	 * else of the list, table, combo or tree holding an item of that text (then "item" is set for select()); also sets
	 * "id" in aStep. Null when none (or no such field).
	 */
	String byText(Map<String,Object> aStep) {
		String aName = null;
		for(String aK : new String[] {"name", "label", "text", "item"}) {
			if(aName == null && str(aStep, aK) != null && !str(aStep, aK).trim().isEmpty()) {
				aName = str(aStep, aK).trim();
				//"text" of a "type" step is what is typed, not the name of the field
				if("text".equals(aK) && "type".equals(str(aStep, "do"))) {
					aName = null;
				}
			}
		}
		if(aName == null) {
			return null;
		}
		String aWanted = aName;
		try {
			String[] aFound = ui(() -> {
				String aContains = null;
				String aItemOf = null;
				for(Map.Entry<String,Object> aE : ids.entrySet()) {
					Object aO = aE.getValue();
					if(!(aO instanceof Control) || ((Control)aO).isDisposed() || !((Control)aO).isVisible()) {
						continue;
					}
					String aT = null;
					if(aO instanceof Button) {
						aT = ((Button)aO).getText();
					}
					else if(aO instanceof Label) {
						aT = ((Label)aO).getText();
					}
					else if(aO instanceof org.eclipse.swt.custom.CLabel) {
						aT = ((org.eclipse.swt.custom.CLabel)aO).getText();
					}
					else if(aO instanceof Text || aO instanceof Spinner) {
						aT = labelText((Control)aO);
					}
					if(aT != null) {
						aT = aT.replace("&", "").trim();
						if(aT.equalsIgnoreCase(aWanted)) {
							return new String[] {aE.getKey(), null};
						}
						if(aContains == null && !aT.isEmpty() && aT.toLowerCase().contains(aWanted.toLowerCase())) {
							aContains = aE.getKey();
						}
						continue;
					}
					if(aItemOf != null) {
						continue;
					}
					String[] aItems = null;
					if(aO instanceof Table) {
						TableItem[] aIs = ((Table)aO).getItems();
						aItems = new String[aIs.length];
						for(int i = 0;i < aIs.length;i++) {
							aItems[i] = aIs[i].getText(0);
						}
					}
					else if(aO instanceof Combo) {
						aItems = ((Combo)aO).getItems();
					}
					else if(aO instanceof CCombo) {
						aItems = ((CCombo)aO).getItems();
					}
					else if(aO instanceof org.eclipse.swt.widgets.List) {
						aItems = ((org.eclipse.swt.widgets.List)aO).getItems();
					}
					else if(aO instanceof Tree) {
						aItems = findItem((Tree)aO, aWanted) != null ? new String[] {aWanted} : new String[0];
					}
					if(aItems != null && indexOf(aItems, aWanted) >= 0) {
						aItemOf = aE.getKey();
					}
				}
				if(aContains != null) {
					return new String[] {aContains, null};
				}
				return aItemOf != null ? new String[] {aItemOf, aWanted} : null;
			});
			if(aFound == null) {
				return null;
			}
			aStep.put("id", aFound[0]);
			if(aFound[1] != null && aStep.get("item") == null) {
				aStep.put("item", aFound[1]);
			}
			return aFound[0];
		}
		catch(Throwable t) {
			return null;
		}
	}

	/**
	 * Run one step of a plan (worker thread): only gestures of a user on the interface, each shown by the cursor
	 * of the assistant
	 * @return what was done (said to the model)
	 */
	public String execute(Map<String,Object> aStep) throws Exception {
		String aDo = str(aStep, "do");
		if(aDo == null) {
			throw new StepException("\"do\" missing");
		}
		//A question for the user still open: its answer first
		waitUserDecision();
		checkModal(aStep, aDo);
		try {
			switch(aDo) {
			case "click": return click(aStep, false);
			case "double_click": return click(aStep, true);
			case "type": return type(aStep);
			case "select": return select(aStep, false);
			case "open_item": return select(aStep, true);
			case "check": return check(aStep);
			case "set_value": return setValue(aStep);
			case "key": return key(aStep);
			case "close_window": return closeWindow(aStep);
			case "wait": {
				long aMS = (long)Math.max(0, Math.min(10000, aStep.get("ms") != null ? num(aStep, "ms") : 1000));
				Thread.sleep(aMS);
				return "waited "+aMS+" ms";
			}
			case "add_media": return addMedia(aStep);
			case "select_media": return mediaGesture(aStep, false);
			case "add_to_timeline": return mediaGesture(aStep, true);
			case "select_clip": return selectClip(aStep);
			case "add_processor": return addProcessor(aStep);
			case "set_time": return setTime(aStep);
			case "select_line": return lineGesture(aStep, "select");
			case "move_line": return lineGesture(aStep, "move");
			case "add_line": return addLine(aStep);
			case "save_project": return saveProject(aStep, false);
			case "save_project_as": return saveProject(aStep, true);
			case "open_project": return openProject(aStep);
			case "add_color_clip": return addColorClip(aStep);
			case "add_background": return addBackground(aStep);
			case "build_3d_model": return build3DModel(aStep);
			case "edit_3d_model": return edit3DModel(aStep);
			case "edit_3d_clip": return edit3DClip(aStep);
			case "build_shapes": return buildShapes(aStep);
			case "animate_shapes": return animateShapes(aStep);
			case "go_to": return goTo(aStep);
			case "delete_clip": return deleteClip(aStep);
			case "undo": return undoRedo(aStep, true);
			case "redo": return undoRedo(aStep, false);
			default: {
				//The help key of a button written as an action (TrashClip): the click on that button
				final String aK = aDo;
				Control aB = ui(() -> findByKey(aK));
				if(aB != null) {
					Map<String,Object> aClick = new HashMap<String,Object>();
					aClick.put("do", "click");
					aClick.put("key", aK);
					return click(aClick, false)+" (\""+aK+"\" is the help key of a button: write click key="+aK+")";
				}
				throw new StepException("unknown action \""+aDo+"\" (a button by its help key: click key=<it>)");
			}
			}
		}
		finally {
			if(cursor != null) {
				sleep(250);
				cursor.highlight(null);
			}
		}
	}

	String click(Map<String,Object> aStep,boolean aDouble) throws Exception {
		Object aO = control(aStep);
		if((aO instanceof Tree || aO instanceof Table || aO instanceof Combo || aO instanceof CCombo
				|| aO instanceof org.eclipse.swt.widgets.List) && aStep.get("item") != null) {
			return select(aStep, aDouble);
		}
		if(aO instanceof LabelScale) {
			throw new StepException("a slider: use set_value");
		}
		if(aO instanceof Shell) {
			throw new StepException("a window: use close_window, or click one of its controls");
		}
		if(!(aO instanceof Control)) {
			throw new StepException("not a control: "+str(aStep, "id"));
		}
		boolean aDone = clickControl((Control)aO, aDouble);
		return (aDouble ? "double clicked " : "clicked ")+str(aStep, "id")+(aDone ? "" : " (a window opened)");
	}

	String type(Map<String,Object> aStep) throws Exception {
		Object aO = control(aStep);
		String aText = str(aStep, "text");
		if(aText == null) {
			throw new StepException("\"text\" missing");
		}
		if(!(aO instanceof Control)) {
			throw new StepException("not a text field: "+str(aStep, "id"));
		}
		typeInto((Control)aO, aText, bool(aStep, "enter", true));
		return "typed \""+aText+"\" into "+(str(aStep, "id") != null ? str(aStep, "id") : str(aStep, "key"));
	}

	static TreeItem findItem(Tree aT,String aText) {
		if(aText == null) {
			return null;
		}
		String aL = aText.trim().toLowerCase();
		TreeItem[] aBest = {null};
		for(TreeItem aI : aT.getItems()) {
			findItem(aI, aL, aBest);
		}
		return aBest[0];
	}

	static void findItem(TreeItem aI,String aText,TreeItem[] aBest) {
		String aT = aI.getText().trim().toLowerCase();
		if(aT.equals(aText) || (aI.getData() instanceof String && ((String)aI.getData()).equalsIgnoreCase(aText))) {
			aBest[0] = aI;
			return;
		}
		if(aBest[0] == null && aT.contains(aText)) {
			aBest[0] = aI;
		}
		for(TreeItem aK : aI.getItems()) {
			findItem(aK, aText, aBest);
		}
	}

	static TreeItem findItemByData(Tree aT,String aData) {
		if(aData == null) {
			return null;
		}
		for(TreeItem aI : aT.getItems()) {
			TreeItem aF = findByData(aI, aData);
			if(aF != null) {
				return aF;
			}
		}
		return null;
	}

	static TreeItem findByData(TreeItem aI,String aData) {
		if(aI.getData() instanceof String && ((String)aI.getData()).equalsIgnoreCase(aData)) {
			return aI;
		}
		for(TreeItem aK : aI.getItems()) {
			TreeItem aF = findByData(aK, aData);
			if(aF != null) {
				return aF;
			}
		}
		return null;
	}

	static int indexOf(String[] aItems,String aText) {
		String aL = aText.trim().toLowerCase();
		for(int i = 0;i < aItems.length;i++) {
			if(aItems[i].trim().toLowerCase().equals(aL)) {
				return i;
			}
		}
		for(int i = 0;i < aItems.length;i++) {
			if(aItems[i].toLowerCase().contains(aL)) {
				return i;
			}
		}
		return -1;
	}

	/**
	 * A tree item clicked (aOpen: double clicked) as the user does: its closed folders opened by a click on each,
	 * the tree scrolled to it, then the cursor on it
	 */
	boolean clickTreeItem(Tree aT,TreeItem aI,boolean aOpen) throws Exception {
		//Closed folders: opened one after the other (the cursor on each)
		List<TreeItem> aFolders = ui(() -> {
			List<TreeItem> aL = new ArrayList<TreeItem>();
			for(TreeItem aP = aI.getParentItem();aP != null;aP = aP.getParentItem()) {
				if(!aP.getExpanded()) {
					aL.add(0, aP);
				}
			}
			return aL;
		});
		for(TreeItem aF : aFolders) {
			Rectangle aB = ui(() -> {
				aT.showItem(aF);
				return aF.getBounds();
			});
			pointTo(aT, Math.max(2, aB.x-8), aB.y+aB.height/2, new Rectangle(aB.x-16, aB.y, aB.width+16, aB.height));
			press();
			ui(() -> {
				aF.setExpanded(true);
				Event aE = new Event();
				aE.data = SENT;
				aE.item = aF;
				aT.notifyListeners(SWT.Expand, aE);
				return null;
			});
		}
		Rectangle aB = ui(() -> {
			aT.showItem(aI);
			return aI.getBounds();
		});
		int aX = aB.x+Math.min(aB.width/2, 20);
		int aY = aB.y+aB.height/2;
		pointTo(aT, aX, aY, aB);
		press();
		boolean aDone = uiFire(() -> {
			aT.setSelection(aI);
			Event aE = event(aT, aX, aY, 1, 1);
			aE.item = aI;
			aT.notifyListeners(SWT.MouseDown, aE);
			aT.notifyListeners(SWT.Selection, aE);
			aT.notifyListeners(SWT.MouseUp, aE);
		});
		if(aOpen && aDone) {
			press();
			aDone = uiFire(() -> {
				Event aD = event(aT, aX, aY, 1, 2);
				aD.item = aI;
				aT.notifyListeners(SWT.MouseDown, aD);
				aT.notifyListeners(SWT.MouseDoubleClick, aD);
				if(!aT.isDisposed()) {
					aT.notifyListeners(SWT.DefaultSelection, aD);
				}
			});
		}
		return aDone;
	}

	String select(Map<String,Object> aStep,boolean aOpen) throws Exception {
		Object aO = control(aStep);
		String aItem = str(aStep, "item");
		if(aItem == null) {
			throw new StepException("\"item\" missing");
		}
		boolean aDone = true;
		if(aO instanceof Tree) {
			Tree aT = (Tree)aO;
			TreeItem aI = ui(() -> findItem(aT, aItem));
			if(aI == null) {
				throw new StepException("no item \""+aItem+"\" in "+str(aStep, "id"));
			}
			aDone = clickTreeItem(aT, aI, aOpen);
		}
		else if(aO instanceof Combo || aO instanceof CCombo) {
			Control aC = (Control)aO;
			int i = ui(() -> {
				int k = indexOf(aO instanceof Combo ? ((Combo)aO).getItems() : ((CCombo)aO).getItems(), aItem);
				//An item named by its value (the texts are translated: "Brown" = "Brun")
				if(k < 0 && ((Control)aO).getData(com.cubaix.TDenlive.GUI.widgets.LabelCombo.VALUE_IDS) instanceof String[] aIds) {
					k = indexOf(aIds, aItem);
				}
				return k;
			});
			if(i < 0) {
				throw new StepException("no item \""+aItem+"\" in "+str(aStep, "id"));
			}
			pointTo(aC);
			press();
			sleep(200);
			aDone = uiFire(() -> {
				if(!aC.isEnabled()) {
					throw new StepRuntime("the control is disabled");
				}
				if(aO instanceof Combo) {
					((Combo)aO).select(i);
				}
				else {
					((CCombo)aO).select(i);
				}
				aC.notifyListeners(SWT.Selection, event(aC, 0));
			});
		}
		else if(aO instanceof org.eclipse.swt.widgets.List) {
			org.eclipse.swt.widgets.List aL = (org.eclipse.swt.widgets.List)aO;
			int i = ui(() -> indexOf(aL.getItems(), aItem));
			if(i < 0) {
				throw new StepException("no item \""+aItem+"\" in "+str(aStep, "id"));
			}
			int[] aY = ui(() -> {
				aL.showSelection();
				aL.setTopIndex(Math.max(0, Math.min(i, aL.getTopIndex())));
				int h = aL.getItemHeight();
				return new int[] {(i-aL.getTopIndex())*h+h/2, h};
			});
			pointTo(aL, 20, aY[0], new Rectangle(0, aY[0]-aY[1]/2, aL.getSize().x, aY[1]));
			press();
			aDone = uiFire(() -> {
				aL.setSelection(i);
				aL.notifyListeners(SWT.Selection, event(aL, 0));
				if(aOpen) {
					aL.notifyListeners(SWT.DefaultSelection, event(aL, 0));
				}
			});
		}
		else if(aO instanceof Canvas && ((Canvas)aO).getData(TextureLibrary.ASSISTANT_KEY) != null) {
			//The texture library: its category chosen in its combo, then a click on the thumbnail
			aDone = selectTexture((Canvas)aO, aItem);
		}
		else if(aO instanceof Table) {
			Table aT = (Table)aO;
			Object[] aR = ui(() -> {
				TableItem[] aIs = aT.getItems();
				String[] aTexts = new String[aIs.length];
				for(int i = 0;i < aIs.length;i++) {
					StringBuilder aRow = new StringBuilder();
					for(int k = 0;k < Math.max(1, aT.getColumnCount());k++) {
						aRow.append(k > 0 ? " | " : "").append(aIs[i].getText(k));
					}
					aTexts[i] = aRow.toString();
				}
				int i = indexOf(aTexts, aItem);
				if(i < 0) {
					return null;
				}
				aT.showItem(aIs[i]);
				return new Object[] {aIs[i], aIs[i].getBounds()};
			});
			if(aR == null) {
				throw new StepException("no row \""+aItem+"\" in "+str(aStep, "id"));
			}
			TableItem aI = (TableItem)aR[0];
			Rectangle aB = (Rectangle)aR[1];
			int aX = aB.x+Math.min(aB.width/2, 30), aY = aB.y+aB.height/2;
			pointTo(aT, aX, aY, aB);
			press();
			aDone = uiFire(() -> {
				aT.setSelection(aI);
				Event aE = event(aT, aX, aY, 1, 1);
				aE.item = aI;
				aT.notifyListeners(SWT.MouseDown, aE);
				aT.notifyListeners(SWT.Selection, aE);
				aT.notifyListeners(SWT.MouseUp, aE);
				if(aOpen) {
					aT.notifyListeners(SWT.DefaultSelection, aE);
				}
			});
		}
		else if(aO instanceof TabFolder || aO instanceof CTabFolder) {
			Control aC = (Control)aO;
			Object[] aR = ui(() -> {
				if(aO instanceof TabFolder) {
					TabFolder aT = (TabFolder)aO;
					for(TabItem aI : aT.getItems()) {
						if(aI.getText().trim().equalsIgnoreCase(aItem.trim())) {
							return new Object[] {aI, aI.getBounds()};
						}
					}
				}
				else {
					for(CTabItem aI : ((CTabFolder)aO).getItems()) {
						if(aI.getText().trim().equalsIgnoreCase(aItem.trim())) {
							return new Object[] {aI, aI.getBounds()};
						}
					}
				}
				return null;
			});
			if(aR == null) {
				throw new StepException("no tab \""+aItem+"\"");
			}
			Rectangle aB = (Rectangle)aR[1];
			pointTo(aC, aB.x+aB.width/2, aB.y+aB.height/2, aB);
			press();
			aDone = uiFire(() -> {
				Event aE = event(aC, 0);
				aE.item = (org.eclipse.swt.widgets.Item)aR[0];
				if(aO instanceof TabFolder) {
					((TabFolder)aO).setSelection((TabItem)aR[0]);
				}
				else {
					((CTabFolder)aO).setSelection((CTabItem)aR[0]);
				}
				aC.notifyListeners(SWT.Selection, aE);
			});
		}
		else {
			throw new StepException("no items in "+str(aStep, "id"));
		}
		return (aOpen ? "opened " : "selected ")+"\""+aItem+"\" in "+str(aStep, "id")+(aDone ? "" : " (a window opened)");
	}

	String check(Map<String,Object> aStep) throws Exception {
		Object aO = control(aStep);
		boolean aV = bool(aStep, "value", true);
		if(!(aO instanceof Button) || (((Button)aO).getStyle() & (SWT.CHECK | SWT.RADIO | SWT.TOGGLE)) == 0) {
			throw new StepException("not a checkbox: "+str(aStep, "id"));
		}
		Button aB = (Button)aO;
		boolean aNow = ui(() -> aB.getSelection());
		if(aNow == aV) {
			pointTo(aB);
			return str(aStep, "id")+" already "+(aV ? "checked" : "unchecked");
		}
		clickControl(aB, false);
		return (aV ? "checked " : "unchecked ")+str(aStep, "id");
	}

	String setValue(Map<String,Object> aStep) throws Exception {
		panelOpened = null;
		Object aO = control(aStep);
		String aOpened = panelOpened != null ? " (the panel of "+panelOpened+" opened by its title first)" : "";
		double aV = num(aStep, "value");
		if(aO instanceof LabelScale) {
			LabelScale aS = (LabelScale)aO;
			int aI = ui(() -> (int)Math.round(Math.max(aS.getMin(), Math.min(aS.getMax(), aV))));
			dragSlider(aS, aI);
			int aGot = ui(() -> aS.getSelection());
			//The processor of the slider: the one focused by the click in its panel (checked after the round)
			touchedProcessor = ui(() -> tde.selected.clips.isEmpty() ? null : tde.selected.clips.lastElement().getFocused());
			return "dragged the slider "+(str(aStep, "id") != null ? str(aStep, "id") : str(aStep, "key"))+" to "+aGot+aOpened;
		}
		if(aO instanceof Scale) {
			Scale aS = (Scale)aO;
			pointTo(aS);
			press();
			ui(() -> {
				aS.setSelection((int)Math.round(aV));
				aS.notifyListeners(SWT.Selection, event(aS, 0));
				return null;
			});
			return "set "+str(aStep, "id")+" to "+str(aStep, "value");
		}
		if(aO instanceof Spinner || aO instanceof Text) {
			typeInto((Control)aO, aV == Math.rint(aV) ? ""+(long)aV : ""+aV, true);
			return "set "+str(aStep, "id")+" to "+str(aStep, "value");
		}
		throw new StepException("not a slider or a number: "+str(aStep, "id"));
	}

	String key(Map<String,Object> aStep) throws Exception {
		String aKey = str(aStep, "key");
		if(aKey == null) {
			throw new StepException("\"key\" missing");
		}
		Object aO = aStep.get("id") != null ? control(aStep) : null;
		//A part drawn by the application: the time lines (Delete = the selected clips), the media list
		String aOn = str(aStep, "on");
		if(aO == null && aOn != null) {
			String aW = aOn.toLowerCase();
			aO = aW.startsWith("time") || aW.startsWith("line") || aW.startsWith("clip") ? tde.gui.timeLinesGUI.canvas
					: aW.startsWith("media") ? tde.gui.mediaListGUI.canvas : null;
			if(aO == null) {
				throw new StepException("on=timelines or on=medias");
			}
			final Control aT = (Control)aO;
			if(aT == tde.gui.timeLinesGUI.canvas && (aKey.equalsIgnoreCase("delete") || aKey.equalsIgnoreCase("del")
					|| aKey.equalsIgnoreCase("backspace")) && ui(() -> tde.selected.clips.isEmpty())) {
				throw new StepException("no clip selected: nothing to delete (delete_clip clip=<media> line=V1 selects then deletes)");
			}
			ui(() -> aT.setFocus());
		}
		Control aC = aO instanceof Control ? (Control)aO : ui(() -> tde.gui.display.getFocusControl());
		if(aC == null) {
			throw new StepException("no control to send the key to");
		}
		pointTo(aC);
		uiFire(() -> {
			if(aC.isDisposed()) {
				throw new StepRuntime("no control to send the key to");
			}
			Event aE = event(aC, 0);
			switch(aKey.toLowerCase()) {
			case "enter": case "return": aE.character = SWT.CR; aE.keyCode = SWT.CR; break;
			case "escape": case "esc": aE.character = SWT.ESC; aE.keyCode = SWT.ESC; break;
			case "delete": case "del": aE.character = SWT.DEL; aE.keyCode = SWT.DEL; break;
			case "backspace": aE.character = SWT.BS; aE.keyCode = SWT.BS; break;
			case "space": aE.character = ' '; aE.keyCode = ' '; break;
			case "tab": aE.character = SWT.TAB; aE.keyCode = SWT.TAB; break;
			default:
				if(aKey.length() == 1) {
					aE.character = aKey.charAt(0);
					aE.keyCode = Character.toLowerCase(aKey.charAt(0));
				}
				else {
					throw new StepRuntime("unknown key \""+aKey+"\"");
				}
			}
			aC.notifyListeners(SWT.KeyDown, aE);
			if(!aC.isDisposed()) {
				aC.notifyListeners(SWT.KeyUp, aE);
			}
			if(aE.keyCode == SWT.CR && !aC.isDisposed()) {
				aC.notifyListeners(SWT.DefaultSelection, event(aC, 0));
			}
		});
		return "key "+aKey;
	}

	String closeWindow(Map<String,Object> aStep) throws Exception {
		Object aO = control(aStep);
		if(!(aO instanceof Shell)) {
			throw new StepException("not a window: "+str(aStep, "id"));
		}
		Shell aS = (Shell)aO;
		if(aS == tde.gui.shell) {
			throw new StepException("the main window is never closed by the assistant");
		}
		//The close button of its title bar
		Rectangle aB = ui(() -> aS.getBounds());
		if(cursor != null) {
			boolean aMac = "cocoa".equals(SWT.getPlatform());
			cursor.move(new Point(aMac ? aB.x+14 : aB.x+aB.width-16, aB.y+12), stopped);
			cursor.highlight(aB);
			press();
		}
		uiFire(() -> aS.close());
		return "closed the window "+str(aStep, "id");
	}

	// ---------------------------------------------------------------- gestures on the parts drawn by the application

	/**
	 * The visible windows of the application (not those of the assistant), UI thread: compared before / after a step
	 */
	public java.util.Set<Shell> windows() {
		List<Shell> aL = new ArrayList<Shell>();
		for(Shell aS : tde.gui.display.getShells()) {
			collectShells(aS, aL);
		}
		return new java.util.HashSet<Shell>(aL);
	}

	/** A visible control of the windows of the application with the help key aKey (main window first) */
	/**
	 * A control found by its help key, and the slider (LabelScale) it is a part of: its letter, its bar and its buttons
	 * carry the key of the slider too; on UI thread
	 */
	static Object[] keyed(Control aC) {
		if(aC == null) {
			return null;
		}
		for(Control aP = aC;aP != null;aP = aP.getParent()) {
			if(aP.getData(LabelScale.ASSISTANT_KEY) != null) {
				return new Object[] {aC, aP.getData(LabelScale.ASSISTANT_KEY)};
			}
		}
		return new Object[] {aC, null};
	}

	Control findByKey(String aKey) {
		List<Shell> aShells = new ArrayList<Shell>();
		aShells.add(tde.gui.shell);
		for(Shell aS : tde.gui.display.getShells()) {
			collectShells(aS, aShells);
		}
		for(int i = aShells.size()-1;i >= 0;i--) {
			Control aC = findByKey(aShells.get(i), aKey);
			if(aC != null) {
				return aC;
			}
		}
		return null;
	}

	static Control findByKey(Composite aP,String aKey) {
		if(aP.isDisposed() || !aP.isVisible()) {
			return null;
		}
		for(Control aC : aP.getChildren()) {
			if(!shown(aC) || aC.getData(OWN) != null) {
				continue;
			}
			//A slider (LabelScale): its container, a plain Composite, IS the control (the rule below for the parts that
			//do nothing skipped it, so set_value found the letter of the slider and failed: "not a slider or a
			//number", for every slider of every processor, since that rule)
			if(aKey.equals(aC.getData(TIP_KEY)) && aC.getData(LabelScale.ASSISTANT_KEY) != null) {
				return aC;
			}
			if(aKey.equals(aC.getData(TIP_KEY)) && !(aC instanceof Composite && ((Composite)aC).getChildren().length > 0
					&& !(aC instanceof Canvas))
					//Not a part that does nothing (the separators of a LabelImageButton carry its key too: a click on
					//one of them did not open the file chooser of add_media)
					&& !(aC.getClass() == Composite.class && !aC.isListening(SWT.MouseDown) && !aC.isListening(SWT.MouseUp))) {
				return aC;
			}
			if(aC instanceof Composite) {
				Control aF = findByKey((Composite)aC, aKey);
				if(aF != null) {
					return aF;
				}
			}
		}
		return null;
	}

	/** A visible window of the application titled aTitle */
	Shell findShell(String aTitle) {
		List<Shell> aShells = new ArrayList<Shell>();
		for(Shell aS : tde.gui.display.getShells()) {
			collectShells(aS, aShells);
		}
		for(Shell aS : aShells) {
			if(aS != tde.gui.shell && aTitle.equals(aS.getText())) {
				return aS;
			}
		}
		return null;
	}

	static <T extends Control> List<T> controlsOf(Composite aP,Class<T> aClass) {
		List<T> aL = new ArrayList<T>();
		for(Control aC : aP.getChildren()) {
			if(aClass.isInstance(aC)) {
				aL.add(aClass.cast(aC));
			}
			if(aC instanceof Composite) {
				aL.addAll(controlsOf((Composite)aC, aClass));
			}
		}
		return aL;
	}

	/** A click on the button of help key aKey */
	boolean clickKey(String aKey) throws Exception {
		Control aC = ui(() -> findByKey(aKey));
		if(aC == null) {
			throw new StepException("no visible button "+aKey);
		}
		return clickControl(aC, false);
	}

	Media findMedia(String aName) throws StepException {
		if(aName == null) {
			throw new StepException("\"name\" missing");
		}
		String aL = aName.trim().toLowerCase();
		Media aContains = null;
		for(Media aM : tde.mediaList.mediaList) {
			String aN = aM.displayName().toLowerCase();
			if(aN.equals(aL)) {
				return aM;
			}
			if(aContains == null && (aN.contains(aL) || aN.replaceAll("[.][^.]*$", "").equals(aL))) {
				aContains = aM;
			}
		}
		if(aContains == null) {
			throw new StepException("no media \""+aName+"\" in the media list");
		}
		return aContains;
	}

	/**
	 * Add a media as the user: the "+" button of the media list, then the button of the layout in the window that
	 * opens; the file chooser of the application opens (AppFileDialog), filled at the next turn
	 */
	String addMedia(Map<String,Object> aStep) throws Exception {
		String aLayout = str(aStep, "layout");
		aLayout = aLayout == null ? "2d" : aLayout.toLowerCase().replace(' ', '_');
		String aKey;
		switch(aLayout) {
		case "parallel": case "side_by_side": case "sbs": aKey = "OpenP"; break;
		case "crossed": aKey = "OpenX"; break;
		case "left_right": aKey = "OpenLR"; break;
		case "anaglyph": aKey = "OpenAnaglyph"; break;
		case "sound": aKey = "OpenAudio"; break;
		case "2d": case "flat": case "mono": case "image": case "video": aKey = "OpenFlat"; break;
		default:
			throw new StepException("unknown layout \""+aLayout+"\" (2d, parallel, crossed, left_right, anaglyph, sound). "
					+"add_media only adds a file of the disk: to create a 3D object use build_3d_model (the 3D modeler), "
					+"a background add_background, shapes AddShapes");
		}
		clickKey("AddMedia");
		Control aButton = waitFor(() -> findByKey(aKey), 4000);
		if(aButton == null) {
			throw new StepException("the window to add medias did not open");
		}
		//The window of the medias has no parent: in front of the main one
		ui(() -> {
			aButton.getShell().moveAbove(null);
			aButton.getShell().forceActive();
			return null;
		});
		sleep(300);
		//The file chooser of the application opens: the model fills it at its next turn (folder, file name, Open),
		//then clicks "Done" of the window of the medias
		java.util.Set<Shell> aBefore = ui(this::windows);
		clickControl(aButton, false);
		Shell aChooser = waitFor(() -> {
			for(Shell aS : windows()) {
				if(!aBefore.contains(aS) && isModal(aS)) {
					aS.moveAbove(null);
					aS.forceActive();
					return aS;
				}
			}
			return null;
		}, 4000);
		if(aChooser == null) {
			throw new StepException("the button of the layout was clicked but the file chooser did not open (look)");
		}
		String aPath = str(aStep, "path");
		if(aPath == null || aPath.trim().isEmpty()) {
			return "clicked \"+\" of the media list then the button of the layout: the file chooser opened, fill it (look)";
		}
		//The whole procedure as the user: the path typed into "File name:" of the chooser (Enter opens it), then
		//"Done" of the window of the medias
		File aFile = AppDialog.typedPath(aPath.trim());
		if(!aFile.isFile()) {
			throw new StepException("no file "+aPath+" (the file chooser is open: fill it, or find the file with find_files)");
		}
		//Two files, one per eye: both checked before the first is typed (the chooser of the right view opens when the left
		//one is chosen; without right=, it stayed open and the next step failed on it: "one video per eye" never worked)
		String aRight = "OpenLR".equals(aKey) ? str(aStep, "right") : null;
		File aRightFile = aRight == null || aRight.trim().isEmpty() ? null : AppDialog.typedPath(aRight.trim());
		if(aRightFile != null && !aRightFile.isFile()) {
			throw new StepException("no file "+aRight+" for the right view (the file chooser of the left view is open: fill it, or find the file with find_files)");
		}
		typeIntoChooser(aChooser, aFile);
		if("OpenLR".equals(aKey)) {
			Shell aChooser2 = waitFor(() -> {
				for(Shell aS : windows()) {
					if(!aBefore.contains(aS) && aS != aChooser && !aS.isDisposed() && isModal(aS) && fileNameField(aS) != null) {
						aS.moveAbove(null);
						aS.forceActive();
						return aS;
					}
				}
				return null;
			}, 4000);
			if(aChooser2 != null) {
				if(aRightFile == null) {
					return "left view "+aFile.getName()+" chosen; the file chooser of the RIGHT view is open: fill it (look), "
						+"or give both files to add_media (right=<file of the right view>)";
				}
				typeIntoChooser(aChooser2, aRightFile);
			}
		}
		sleep(500);
		//A question of the application with a default answer (copy the file into the project folder): answered by default
		//(copy=no: the other answer, the file stays where it is); another question: left to the executor, which has the controls
		preferOther = "no".equalsIgnoreCase(str(aStep, "copy")) || "false".equalsIgnoreCase(str(aStep, "copy"));
		//(the question comes when the file is outside the folder of a saved project: waited for, so that "Done" is not clicked under it)
		boolean aWillAsk = !com.cubaix.TDenlive.utils.ProjectFiles.outside(tde, aFile.getPath()).isEmpty();
		long aAskEnd = System.currentTimeMillis()+(aWillAsk ? 4000 : 0);
		List<String> aDecided = new ArrayList<String>();
		do {
			aDecided.addAll(answerDefaults());
			if(!aDecided.isEmpty() || System.currentTimeMillis() >= aAskEnd) {
				break;
			}
			sleep(200);
		} while(true);
		preferOther = false;
		//What is still open after a moment is a question for the executor: the question just answered closes a little later, and an
		//information message (OK only: "preparing a working copy") is closed here. Before, either of them made the step return
		//"a question is open" without clicking "Done" below: the window of the medias stayed open under a request said finished
		//(the style of a window is read on the UI thread: "Invalid thread access" stopped the request with the question open)
		List<String> aInfos = new ArrayList<String>();
		boolean aQuestion;
		long aSettle = System.currentTimeMillis()+3000;
		do {
			aInfos.addAll(closeInfoMessages());
			aQuestion = ui(() -> {
				for(Shell aS : windows()) {
					if(!aBefore.contains(aS) && !aS.isDisposed() && isModal(aS)) {
						return true;
					}
				}
				return false;
			});
			if(!aQuestion || System.currentTimeMillis() >= aSettle) {
				break;
			}
			sleep(250);
			aDecided.addAll(answerDefaults());
		} while(true);
		if(aQuestion) {
			return "file "+aFile.getName()+" chosen; a question of the application is open: answer it by clicking its button (the controls are given), "
				+"then close the window of the medias with its Done button (key CloseWindow)";
		}
		Control aDone = ui(() -> findByKey("CloseWindow"));
		if(aDone != null) {
			clickControl(aDone, false);
		}
		String aListed = aRightFile == null ? aFile.getName() : aFile.getName()+" / "+aRightFile.getName();
		return "media "+aListed+" added to the media list"+(aRightFile == null ? "" : " (left view "+aFile.getName()+", right view "+aRightFile.getName()+")")
			+" (its name in the list: "+aListed+"); the window of the medias closed"
			+(aDecided.isEmpty() ? "" : " (the application asked a question, answered by default: "+String.join("; ", aDecided)+")")
			+(aInfos.isEmpty() ? "" : " (a message closed with OK: \""+String.join("; ", aInfos).replace("\n", " ")+"\")");
	}

	/** The field "File name:" of a file chooser of the application, null when aS is not one (UI thread) */
	Text fileNameField(Shell aS) {
		for(Text aT : controlsOf(aS, Text.class)) {
			if("FileName".equals(aT.getData(TIP_KEY))) {
				return aT;
			}
		}
		return null;
	}

	/** At most this many folders opened one by one to reach a file; farther: its path typed */
	static final int NAVIGATE_MAX = 8;

	/**
	 * aFile chosen in the file chooser aChooser as a user does: the folders opened one by one in its table (".." to go
	 * up, a double click on a folder to go down), the file clicked, then Open; when a folder is not found or the way is
	 * too long, its path typed into "File name:" (Enter opens it); then its closing waited for
	 */
	void typeIntoChooser(Shell aChooser,File aFile) throws Exception {
		if(navigateChooser(aChooser, aFile)) {
			if(waitFor(() -> aChooser.isDisposed() ? Boolean.TRUE : null, 4000) != null) {
				System.err.println("File chooser: "+aFile.getName()+" reached by its folders");
				return;
			}
		}
		System.err.println("File chooser: the path of "+aFile.getName()+" typed (its folders not reached)");
		if(aChooser.isDisposed()) {
			return;
		}
		Control aName = ui(() -> fileNameField(aChooser));
		if(aName == null) {
			throw new StepException("no field \"File name:\" in the file chooser (look)");
		}
		typeInto(aName, AppDialog.shownPath(aFile), true);
		if(waitFor(() -> aChooser.isDisposed() ? Boolean.TRUE : null, 4000) == null) {
			throw new StepException("the file chooser is still open after the path was typed (look)");
		}
	}

	/** The folders and the file opened / clicked in the table of the file chooser; false: not possible (its path typed) */
	boolean navigateChooser(Shell aChooser,File aFile) throws Exception {
		AppFileDialog aD = ui(() -> aChooser.isDisposed() || !(aChooser.getData(AppDialog.DIALOG_KEY) instanceof AppFileDialog)
				? null : (AppFileDialog)aChooser.getData(AppDialog.DIALOG_KEY));
		if(aD == null || aFile == null) {
			return false;
		}
		File aTarget = aFile.getAbsoluteFile();
		File aDir = aTarget.getParentFile();
		File aCur = ui(() -> aD.current);
		if(aDir == null || aCur == null || !aTarget.isFile()) {
			return false;
		}
		//The way: up to the folder holding both, then down
		java.util.List<File> aDown = new java.util.ArrayList<File>();
		File aCommon = aDir;
		while(aCommon != null && !isUnder(aCur, aCommon)) {
			aDown.add(0, aCommon);
			aCommon = aCommon.getParentFile();
		}
		if(aCommon == null) {
			return false;
		}
		int aUps = 0;
		for(File f = aCur;f != null && !f.equals(aCommon);f = f.getParentFile()) {
			aUps++;
		}
		if(aUps+aDown.size() > NAVIGATE_MAX) {
			return false;
		}
		for(int i = 0;i < aUps;i++) {
			if(!openRow(aD, f -> "..".equals(f[1]))) {
				return false;
			}
		}
		for(File aF : aDown) {
			if(!openRow(aD, f -> aF.equals(f[0]))) {
				return false;
			}
		}
		//The file clicked (its name in "File name:"), then Open
		TableItem aI = ui(() -> rowOf(aD, f -> aTarget.equals(f[0])));
		if(aI == null) {
			return false;
		}
		if(!clickRow(aD.table, aI, false)) {
			return false;
		}
		sleep(400);
		Button aOk = ui(() -> aD.okB == null || aD.okB.isDisposed() || !aD.okB.isEnabled() ? null : aD.okB);
		if(aOk == null) {
			return false;
		}
		clickControl(aOk, false);
		return true;
	}

	static boolean isUnder(File aF,File aDir) {
		for(File f = aF;f != null;f = f.getParentFile()) {
			if(f.equals(aDir)) {
				return true;
			}
		}
		return false;
	}

	/** The row of the table of the chooser whose {file, first text} matches (UI thread) */
	static TableItem rowOf(AppFileDialog aD,java.util.function.Predicate<Object[]> aMatch) {
		if(aD.table == null || aD.table.isDisposed()) {
			return null;
		}
		for(TableItem aI : aD.table.getItems()) {
			if(aI.getData() instanceof File && aMatch.test(new Object[] {((File)aI.getData()).getAbsoluteFile(), aI.getText(0)})) {
				return aI;
			}
		}
		return null;
	}

	/** A folder of the chooser opened by a double click on its row, the table filled again waited for */
	boolean openRow(AppFileDialog aD,java.util.function.Predicate<Object[]> aMatch) throws Exception {
		TableItem aI = ui(() -> rowOf(aD, aMatch));
		if(aI == null) {
			return false;
		}
		File aBefore = ui(() -> aD.current);
		if(!clickRow(aD.table, aI, true)) {
			return false;
		}
		boolean aMoved = waitFor(() -> aD.current != null && !aD.current.equals(aBefore) ? Boolean.TRUE : null, 3000) != null;
		sleep(350);
		return aMoved;
	}

	/** A click (aOpen: a double click) on a row of a table, as the user does */
	boolean clickRow(Table aT,TableItem aI,boolean aOpen) throws Exception {
		Rectangle aB = ui(() -> {
			aT.showItem(aI);
			return aI.getBounds();
		});
		int aX = aB.x+Math.min(aB.width/2, 40), aY = aB.y+aB.height/2;
		pointTo(aT, aX, aY, aB);
		press();
		boolean aDone = uiFire(() -> {
			aT.setSelection(aI);
			Event aE = event(aT, aX, aY, 1, 1);
			aE.item = aI;
			aT.notifyListeners(SWT.MouseDown, aE);
			aT.notifyListeners(SWT.Selection, aE);
			aT.notifyListeners(SWT.MouseUp, aE);
		});
		if(aOpen && aDone) {
			sleep(120);
			press();
			aDone = uiFire(() -> {
				Event aE = event(aT, aX, aY, 1, 2);
				aE.item = aI;
				aT.notifyListeners(SWT.MouseDoubleClick, aE);
				if(!aT.isDisposed()) {
					aT.notifyListeners(SWT.DefaultSelection, aE);
				}
			});
		}
		return aDone;
	}

	/**
	 * The row of aM in the media list scrolled into view (its vertical bar dragged), its bounds there
	 */
	Rectangle mediaRow(Media aM) throws Exception {
		Canvas aC = tde.gui.mediaListGUI.canvas;
		Rectangle aB = waitFor(() -> {
			if(aM.bounds == null) {
				aC.redraw();
				return null;
			}
			return new Rectangle(aM.bounds.x, aM.bounds.y, aM.bounds.width, aM.bounds.height);
		}, 3000);
		if(aB == null) {
			throw new StepException("the media is not shown in the media list");
		}
		Rectangle aClient = ui(() -> aC.getClientArea());
		if(aB.y < 0 || aB.y+aB.height > aClient.height) {
			ScrollBar aBar = ui(() -> aC.getVerticalBar());
			int aSel = ui(() -> aBar.getSelection());
			int aTarget = Math.max(0, aSel+aB.y-Math.max(0, (aClient.height-aB.height)/2));
			scrollBar(aC, aBar, true, aTarget);
			sleep(250);
			aB = ui(() -> aM.bounds == null ? null : new Rectangle(aM.bounds.x, aM.bounds.y, aM.bounds.width, aM.bounds.height));
			if(aB == null) {
				throw new StepException("the media is not shown in the media list");
			}
		}
		return aB;
	}

	/**
	 * Click (aDouble: double click, which adds it to the time lines) on a media of the media list
	 */
	String mediaGesture(Map<String,Object> aStep,boolean aDouble) throws Exception {
		Media aM = ui(() -> {
			try {
				return findMedia(str(aStep, "name"));
			}
			catch(StepException e) {
				throw new StepRuntime(e.getMessage());
			}
		});
		Canvas aC = tde.gui.mediaListGUI.canvas;
		Rectangle aB = mediaRow(aM);
		//On its thumbnail (away from its buttons)
		int aX = aB.x+Math.min(aB.width/4, 50), aY = aB.y+aB.height/2;
		clickAt(aC, aX, aY, aDouble ? 2 : 1, aB);
		return (aDouble ? "double clicked the media (added to the time lines): " : "clicked the media ")+"\""+aM.displayName()+"\"";
	}

	/**
	 * Why no clip was found, in the words of the organization of the application: the media list (the library) holds the
	 * medias, the time lines hold the clips (a media placed on a line). A media only in the library has no clip: it
	 * must be put on the time lines (add_to_timeline); a line named is the line a clip is on NOW, not a destination.
	 */
	String noClipMessage(String aName,String aLine) throws Exception {
		return ui(() -> {
			String aN = aName == null ? "" : aName.trim().toLowerCase();
			java.util.TreeSet<String> aOn = new java.util.TreeSet<String>();
			Vector<VideoTimeLine> aLines = new Vector<VideoTimeLine>(tde.timeLineStack.videoTimeLineStack);
			aLines.addAll(tde.timeLineStack.audioTimeLineStack);
			for(VideoTimeLine aTL : aLines) {
				for(Clip aC : aTL.clipList) {
					String aMN = aC.getMedia() != null ? aC.getMedia().displayName().toLowerCase() : "";
					if(aN.isEmpty() || aMN.equals(aN) || aMN.contains(aN)) {
						aOn.add(aTL.getName());
					}
				}
			}
			boolean aInLibrary = false;
			for(Media aM : tde.mediaList.mediaList) {
				String aMN = aM.displayName().toLowerCase();
				aInLibrary |= aMN.equals(aN) || aMN.contains(aN);
			}
			String aWhat = aName != null ? " of \""+aName+"\"" : "";
			if(aOn.isEmpty() && aInLibrary) {
				return "no clip"+aWhat+" on the time lines: it is only in the media list (the library), not placed yet. Use add_to_timeline name="
					+aName+" (select_line line=<the line it must go to> first): a line named in a request is a destination";
			}
			if(!aOn.isEmpty() && aLine != null) {
				return "no clip"+aWhat+" on the line "+aLine+": its clips are on the line(s) "+String.join(", ", aOn)
					+" (select_clip line= is the line the clip is on now, not a destination)";
			}
			if(aOn.isEmpty()) {
				return "no media or clip"+aWhat+": it is neither in the media list nor on the time lines";
			}
			return "no clip"+aWhat+(aLine != null ? " on the line "+aLine : "");
		});
	}

	/**
	 * Click on a clip of the time lines (the time lines scrolled to it by their bars)
	 */
	String selectClip(Map<String,Object> aStep) throws Exception {
		//name=<media>, or clip=<media> as the other gestures on a clip
		final String aName = str(aStep, "name") != null && !str(aStep, "name").isEmpty() ? str(aStep, "name") : str(aStep, "clip");
		String aLine = str(aStep, "line");
		int aIndex = aStep.get("index") != null ? (int)num(aStep, "index") : 1;
		boolean aAdd = bool(aStep, "add", false);
		Clip aFound = ui(() -> {
			Vector<VideoTimeLine> aLines = new Vector<VideoTimeLine>(tde.timeLineStack.videoTimeLineStack);
			aLines.addAll(tde.timeLineStack.audioTimeLineStack);
			int aN = 0;
			for(VideoTimeLine aTL : aLines) {
				if(aLine != null && !aTL.getName().equalsIgnoreCase(aLine.trim())) {
					continue;
				}
				for(Clip aC : aTL.clipList) {
					String aMN = aC.getMedia() != null ? aC.getMedia().displayName().toLowerCase() : "";
					if(aName == null || aMN.equals(aName.trim().toLowerCase()) || aMN.contains(aName.trim().toLowerCase())) {
						if(++aN == aIndex) {
							return aC;
						}
					}
				}
			}
			return null;
		});
		if(aFound == null) {
			throw new StepException(noClipMessage(aName, aLine));
		}
		TimeLineStackGUI aG = tde.gui.timeLinesGUI;
		Canvas aC = aG.canvas;
		Rectangle aB = clipBounds(aFound);
		Rectangle aClient = ui(() -> aC.getClientArea());
		int aHead = tde.config.lineHeadW();
		int aTop = ui(() -> tde.timeLineStack.rulerBounds != null ? tde.timeLineStack.rulerBounds.height : 0);
		//Horizontally: its start (or its middle when it starts before the view) in the view
		if(aB.x+aB.width < aHead+10 || aB.x > aClient.width-20) {
			Slider aS = aG.hSlider;
			int aSel = ui(() -> aS.getSelection());
			scrollBar(aG.bottomRow, aS, false, Math.max(0, aSel+aB.x-aHead-40));
			sleep(300);
			aB = clipBounds(aFound);
		}
		if(aB.y < aTop || aB.y+aB.height > aClient.height) {
			ScrollBar aBar = ui(() -> aC.getVerticalBar());
			int aSel = ui(() -> aBar.getSelection());
			scrollBar(aC, aBar, true, Math.max(0, aSel+aB.y-aTop-10));
			sleep(300);
			aB = clipBounds(aFound);
		}
		int aX0 = Math.max(aB.x, aHead+4), aX1 = Math.min(aB.x+aB.width, aClient.width-4);
		if(aX1 <= aX0) {
			throw new StepException("the clip is not visible in the time lines");
		}
		int aX = (aX0+aX1)/2, aY = aB.y+Math.min(aB.height/2, tde.config.thumbH/2);
		pointTo(aC, aX, aY, aB);
		press();
		uiFire(() -> {
			Event aE = event(aC, aX, aY, 1, 1);
			aE.stateMask = aAdd ? SWT.SHIFT : 0;
			aC.notifyListeners(SWT.MouseDown, aE);
			if(!aC.isDisposed()) {
				aC.notifyListeners(SWT.MouseUp, aE);
			}
		});
		return "clicked the clip of \""+(aFound.getMedia() != null ? aFound.getMedia().displayName() : "?")+"\" at "
				+sec(aFound.getStartTimeMS())+" s";
	}

	Rectangle clipBounds(Clip aClip) throws Exception {
		Rectangle aB = waitFor(() -> {
			if(aClip.bounds == null) {
				tde.gui.timeLinesGUI.redraw();
				return null;
			}
			return new Rectangle(aClip.bounds.x, aClip.bounds.y, aClip.bounds.width, aClip.bounds.height);
		}, 3000);
		if(aB == null) {
			throw new StepException("the clip is not drawn in the time lines");
		}
		return aB;
	}

	VideoTimeLine findLine(String aName) throws Exception {
		if(aName == null) {
			throw new StepException("\"line\" missing (V1, V2..., A1...)");
		}
		VideoTimeLine aL = ui(() -> {
			Vector<VideoTimeLine> aLines = new Vector<VideoTimeLine>(tde.timeLineStack.videoTimeLineStack);
			aLines.addAll(tde.timeLineStack.audioTimeLineStack);
			for(VideoTimeLine aTL : aLines) {
				if(aTL.getName().equalsIgnoreCase(aName.trim())) {
					return aTL;
				}
			}
			return null;
		});
		if(aL == null) {
			throw new StepException("no line "+aName);
		}
		return aL;
	}

	/**
	 * Bounds of the line aTL in the time lines, scrolled vertically into view if needed
	 */
	Rectangle lineRow(VideoTimeLine aTL) throws Exception {
		Canvas aC = tde.gui.timeLinesGUI.canvas;
		Rectangle aB = waitFor(() -> {
			if(aTL.bounds == null) {
				tde.gui.timeLinesGUI.redraw();
				return null;
			}
			return new Rectangle(aTL.bounds.x, aTL.bounds.y, aTL.bounds.width, aTL.bounds.height);
		}, 3000);
		if(aB == null) {
			throw new StepException("the line is not drawn");
		}
		Rectangle aClient = ui(() -> aC.getClientArea());
		int aTop = ui(() -> tde.timeLineStack.rulerBounds != null ? tde.timeLineStack.rulerBounds.height : 0);
		if(aB.y < aTop || aB.y+Math.min(aB.height, 40) > aClient.height) {
			ScrollBar aBar = ui(() -> aC.getVerticalBar());
			int aSel = ui(() -> aBar.getSelection());
			scrollBar(aC, aBar, true, Math.max(0, aSel+aB.y-aTop-10));
			sleep(300);
			aB = ui(() -> aTL.bounds == null ? null : new Rectangle(aTL.bounds.x, aTL.bounds.y, aTL.bounds.width, aTL.bounds.height));
			if(aB == null) {
				throw new StepException("the line is not drawn");
			}
		}
		return aB;
	}

	/**
	 * Click on the head of a line (aKind "select": its title, the line and its clips selected; "move": its up or
	 * down arrow)
	 */
	String lineGesture(Map<String,Object> aStep,String aKind) throws Exception {
		VideoTimeLine aTL = findLine(str(aStep, "line"));
		String aName = aTL.getName();
		Canvas aC = tde.gui.timeLinesGUI.canvas;
		Rectangle aB = lineRow(aTL);
		int aHeadW = tde.config.lineHeadW();
		Rectangle aHead = new Rectangle(0, aB.y, aHeadW, Math.min(aB.height, tde.config.thumbH));
		int aX, aY;
		if("move".equals(aKind)) {
			String aDir = str(aStep, "direction");
			boolean aUp = aDir != null && aDir.trim().equalsIgnoreCase("up");
			if(aDir == null || (!aUp && !aDir.trim().equalsIgnoreCase("down"))) {
				throw new StepException("\"direction\" must be up or down");
			}
			Rectangle aA = ui(() -> aUp ? aTL.getUpBounds() : aTL.getDownBounds());
			if(aA == null) {
				throw new StepException("the line "+aName+" cannot move "+(aUp ? "up" : "down")+" (already at the "+(aUp ? "top" : "bottom")+" of its kind)");
			}
			aX = aA.x+aA.width/2;
			aY = aA.y+aA.height/2;
			clickAt(aC, aX, aY, 1, new Rectangle(aA.x-2, aA.y-2, aA.width+4, aA.height+4));
			return "clicked the "+(aUp ? "up" : "down")+" arrow of the line "+aName+": it is now "+ui(() -> aTL.getName());
		}
		//On the title (left of the trash, above the icons)
		aX = tde.config.thumbW+20;
		aY = aB.y+10;
		clickAt(aC, aX, aY, 1, aHead);
		return "clicked the head of the line "+aName+": the line and its clips selected";
	}

	/**
	 * Click on an "add line" button of the time lines (video or audio): the new line is inserted above the selected
	 * line of its kind (else above the line of the selected clip, else on top)
	 */
	String addLine(Map<String,Object> aStep) throws Exception {
		String aKind = str(aStep, "kind");
		boolean aAudio = aKind != null && aKind.trim().equalsIgnoreCase("audio");
		Canvas aC = tde.gui.timeLinesGUI.canvas;
		Rectangle aB = waitFor(() -> {
			Rectangle aR = aAudio ? tde.timeLineStack.soundBounds : tde.timeLineStack.addBounds;
			if(aR == null) {
				tde.gui.timeLinesGUI.redraw();
			}
			return aR == null ? null : new Rectangle(aR.x, aR.y, aR.width, aR.height);
		}, 3000);
		if(aB == null) {
			throw new StepException("the add line buttons are not drawn");
		}
		int aBefore = ui(() -> aAudio ? tde.timeLineStack.audioTimeLineStack.size() : tde.timeLineStack.videoTimeLineStack.size());
		clickAt(aC, aB.x+aB.width/2, aB.y+aB.height/2, 1, new Rectangle(aB.x-2, aB.y-2, aB.width+4, aB.height+4));
		String aLines = ui(() -> {
			StringBuilder aSB = new StringBuilder();
			Vector<? extends VideoTimeLine> aStack = aAudio ? tde.timeLineStack.audioTimeLineStack : tde.timeLineStack.videoTimeLineStack;
			for(VideoTimeLine aTL : aStack) {
				aSB.append(aTL.getName()).append(aTL.clipList.isEmpty() ? " (empty) " : " ("+aTL.clipList.size()+" clips) ");
			}
			return aSB.toString().trim();
		});
		int aAfter = ui(() -> aAudio ? tde.timeLineStack.audioTimeLineStack.size() : tde.timeLineStack.videoTimeLineStack.size());
		if(aAfter <= aBefore) {
			throw new StepException("no line added");
		}
		return "clicked the add "+(aAudio ? "audio" : "video")+" line button; the lines from the bottom: "+aLines;
	}

	/**
	 * The "+" above the processors of the selected clip clicked (the library of the processors, a panel over them),
	 * then the processor clicked in it
	 */
	String addProcessor(Map<String,Object> aStep) throws Exception {
		String aName = str(aStep, "name");
		if(aName == null) {
			throw new StepException("\"name\" missing (class name of the processor, e.g. BrightnessContrast)");
		}
		//The clip: "clip" = the name of its media (selected first, as the user does), else the clip selected
		String aClip = str(aStep, "clip");
		if(aClip != null && !aClip.isEmpty()) {
			Map<String,Object> aSel = new HashMap<String,Object>();
			aSel.put("name", aClip);
			selectClip(aSel);
			sleep(400);
		}
		if(ui(() -> tde.selected.clips.isEmpty())) {
			throw new StepException("no clip selected: give clip=<name of the media of the clip> (add_processor name="
					+aName+" clip=...)");
		}
		//The size of a 3D model in its clip: first its processor "3D objects", already in place
		Media aClipMedia = ui(() -> tde.selected.clips.lastElement().getMedia());
		if("placer".equalsIgnoreCase(aName.trim()) && aClipMedia instanceof com.cubaix.TDenlive.medias.Model3DMedia) {
			throw new StepException("refused: the clip of \""+aClipMedia.displayName()+"\" already has the processor "
					+"\"3D objects\", which sets its size: edit_3d_clip clip="+aClipMedia.displayName()+" scale=0.95 "
					+"(factor of the size of now)");
		}
		int aBefore = ui(() -> tde.selected.clips.isEmpty() ? -1 : tde.selected.clips.lastElement().getProcessors().size());
		//The library: the panel of the "+" button above the processors of the clip
		if(!ui(() -> ProcessorLibGUI.isOpen(tde))) {
			Control aPlus = ui(() -> findByKey("ProcAdd"));
			if(aPlus == null) {
				throw new StepException("the \"+\" button above the processors (key ProcAdd) is not shown: select_clip first");
			}
			clickControl(aPlus, false);
			for(int i = 0;i < 20 && !ui(() -> ProcessorLibGUI.isOpen(tde));i++) {
				sleep(100);
			}
			if(!ui(() -> ProcessorLibGUI.isOpen(tde))) {
				throw new StepException("the library of the processors did not open (\"+\" above the processors, key ProcAdd)");
			}
			sleep(300);
		}
		Tree aT = ui(() -> tde.gui.processorLibGUI.tree);
		TreeItem aI = ui(() -> {
			TreeItem aF = findItemByData(aT, aName);
			if(aF == null) {
				aF = findItem(aT, aName);
			}
			return aF != null && aF.getData() instanceof String ? aF : null;
		});
		if(aI == null) {
			ui(() -> {
				ProcessorLibGUI.close(tde);
				return null;
			});
			throw new StepException("no processor \""+aName+"\" in the library");
		}
		java.util.Set<com.cubaix.TDenlive.processors.Processor> aBeforeProcs = ui(() -> tde.selected.clips.isEmpty()
				? new java.util.HashSet<com.cubaix.TDenlive.processors.Processor>()
				: new java.util.HashSet<com.cubaix.TDenlive.processors.Processor>(tde.selected.clips.lastElement().getProcessors()));
		boolean aDone = clickTreeItem(aT, aI, false);
		//The panel closed and the processor added after the click (its questions included): waited for
		ui(() -> null);
		for(int i = 0;i < 20 && ui(() -> ProcessorLibGUI.isOpen(tde));i++) {
			sleep(100);
		}
		//The processor added: checked after the round (AssistantGUI)
		touchedProcessor = ui(() -> {
			if(tde.selected.clips.isEmpty()) {
				return null;
			}
			for(com.cubaix.TDenlive.processors.Processor aP : tde.selected.clips.lastElement().getProcessors()) {
				if(!aBeforeProcs.contains(aP)) {
					return aP;
				}
			}
			return null;
		});
		if(!aDone) {
			return "clicked "+aName+" in the library: a message or a window opened, look at it";
		}
		int aAfter = ui(() -> tde.selected.clips.isEmpty() ? -1 : tde.selected.clips.lastElement().getProcessors().size());
		if(aBefore < 0) {
			return "clicked "+aName+" in the library, but no clip was selected (a message said so)";
		}
		if(aAfter <= aBefore) {
			throw new StepException("the processor "+aName+" was not added (refused by the application: a message says why)");
		}
		return "clicked + above the processors, then "+aName+" in the library: added to the selected clip";
	}

	/**
	 * The time typed into the clock below the monitor
	 */
	String setTime(Map<String,Object> aStep) throws Exception {
		long aMS = Math.max(0, timeMS(aStep));
		Control aClock = ui(() -> findByKey("Clock"));
		if(aClock == null) {
			throw new StepException("the clock of the monitor is not shown: click a clip or a media first");
		}
		typeInto(aClock, StringUtils.time2Clock(aMS), true);
		return "typed "+StringUtils.time2Clock(aMS)+" into the clock: time cursor at "+sec(aMS)+" s";
	}

	/**
	 * A time of aStep: "seconds" (a number), or "time" / "clock" / "at": hh:mm:ss:cc (the clock), mm:ss, "5s",
	 * "1.5" (seconds)
	 */
	static long timeMS(Map<String,Object> aStep) throws StepException {
		Object aO = aStep.get("seconds");
		for(String aK : new String[] {"time", "clock", "at", "position"}) {
			if(aO == null) {
				aO = aStep.get(aK);
			}
		}
		if(aO == null) {
			throw new StepException("give the time: time=hh:mm:ss:cc (as the clock) or seconds=<number>");
		}
		String aT = String.valueOf(aO).trim().toLowerCase().replace(',', '.').replaceAll("\\s*(s|sec|secs|seconds|secondes)$", "");
		try {
			String[] aP = aT.split(":");
			if(aP.length == 1) {
				return Math.round(Double.parseDouble(aP[0])*1000);
			}
			double aSec = 0;
			if(aP.length == 4) {
				//hh:mm:ss:cc
				aSec = Integer.parseInt(aP[0])*3600+Integer.parseInt(aP[1])*60+Integer.parseInt(aP[2])+Integer.parseInt(aP[3])/100.0;
			}
			else if(aP.length == 3) {
				aSec = Integer.parseInt(aP[0])*3600+Integer.parseInt(aP[1])*60+Double.parseDouble(aP[2]);
			}
			else {
				aSec = Integer.parseInt(aP[0])*60+Double.parseDouble(aP[1]);
			}
			return Math.round(aSec*1000);
		}
		catch(NumberFormatException e) {
			throw new StepException("\""+aO+"\" is not a time: give time=hh:mm:ss:cc (as the clock) or seconds=<number>");
		}
	}

	/**
	 * The projects of the folder of the projects (its .3De files and those of its sub-folders), at most 30
	 */
	String projectsFound() {
		StringBuilder aSB = new StringBuilder();
		File aRoot = new File(defaultProjectsDir());
		List<File> aFiles = new ArrayList<File>();
		File[] aTop = aRoot.listFiles();
		if(aTop != null) {
			for(File aF : aTop) {
				if(aF.isFile() && aF.getName().toLowerCase().endsWith(".3de")) {
					aFiles.add(aF);
				}
				else if(aF.isDirectory() && !aF.getName().startsWith(".")) {
					File[] aIn = aF.listFiles((aD, aN) -> aN.toLowerCase().endsWith(".3de"));
					if(aIn != null) {
						aFiles.addAll(java.util.Arrays.asList(aIn));
					}
				}
			}
		}
		aFiles.sort((aA, aB) -> Long.compare(aB.lastModified(), aA.lastModified()));
		int aN = 0;
		for(File aF : aFiles) {
			if(aN++ >= 30) {
				aSB.append(" …");
				break;
			}
			aSB.append(aN == 1 ? " " : "; ").append("\"").append(aF.getName().replaceAll("(?i)[.]3de$", "")).append("\" = ")
				.append(AppDialog.shownPath(aF));
		}
		return aN == 0 ? " none" : aSB.toString();
	}

	/**
	 * Folder of the projects when the user names none: ~/3Denlive (TDenlive.tdeDir)
	 */
	String defaultProjectsDir() {
		return new File(tde.tdeDir).getAbsolutePath();
	}

	/**
	 * Save as the user: the Save button of the main toolbar, then in the save window (aAs) the name, the folder
	 * (default: the folder of the projects) and "new folder" typed / checked, then its Save button
	 */
	String saveProject(Map<String,Object> aStep,boolean aAs) throws Exception {
		String aName = null;
		String aFolder = null;
		boolean aNewFolder = true;
		if(aAs) {
			aName = str(aStep, "name");
			if(aName == null || aName.trim().isEmpty()) {
				throw new StepException("\"name\" missing: ask the user for the name of the project");
			}
			aName = aName.trim().replaceAll("(?i)[.]3de$", "").replaceAll("[\\\\/:*?\"<>|]", "_").trim();
			aFolder = str(aStep, "folder");
			aFolder = AppDialog.typedPath(aFolder).getAbsolutePath();
			aNewFolder = bool(aStep, "new_folder", true);
			File aDir = aNewFolder ? new File(aFolder, aName) : new File(aFolder);
			File aFile = new File(aDir, aName+".3De");
			File aCurrent = tde.projectDir != null && tde.projectName != null ? new File(tde.projectDir, tde.projectName) : null;
			if(aFile.exists() && (aCurrent == null || !aFile.getAbsoluteFile().equals(aCurrent.getAbsoluteFile()))) {
				throw new StepException("a project already exists at "+aFile+": ask the user whether to replace it, or choose another name");
			}
		}
		String aTitle = tde.gui.lngs.get("SaveProject.Title");
		clickKey("SaveProject");
		Shell aS = waitFor(() -> findShell(aTitle), 4000);
		if(aS == null) {
			throw new StepException("the save window did not open");
		}
		sleep(300);
		Object[] aParts = ui(() -> {
			List<Text> aTs = controlsOf(aS, Text.class);
			Button aCheck = null;
			Button aSave = null;
			for(Button aB : controlsOf(aS, Button.class)) {
				if((aB.getStyle() & SWT.CHECK) != 0) {
					aCheck = aB;
				}
				else if(tde.gui.lngs.get("Generic.Save").equals(aB.getText())) {
					aSave = aB;
				}
			}
			return aTs.size() < 2 || aSave == null ? null : new Object[] {aTs.get(0), aTs.get(1), aCheck, aSave};
		});
		if(aParts == null) {
			throw new StepException("the save window is not the expected one");
		}
		if(aAs) {
			typeInto((Text)aParts[0], aName, false);
			//The window shows the paths relative to ~/3Denlive: typed so
			typeInto((Text)aParts[1], AppDialog.shownPath(aFolder), false);
			Button aCheck = (Button)aParts[2];
			if(aCheck != null && ui(() -> aCheck.getSelection()) != aNewFolder) {
				clickControl(aCheck, false);
			}
		}
		sleep(300);
		clickControl((Button)aParts[3], false);
		//Saved: the project name changes (a question of the application may be shown first)
		String aWanted = aAs ? aName+".3De" : null;
		String aGot = waitFor(() -> {
			if(aS.isDisposed() && tde.projectName != null && (aWanted == null || aWanted.equals(tde.projectName))) {
				return tde.projectDir+File.separator+tde.projectName;
			}
			return null;
		}, 8000);
		return aGot != null ? "project saved as "+aGot : "Save clicked in the save window (a question may be shown: look)";
	}

	/**
	 * Open a project as the user: the Open button of the main toolbar, then in the window of the projects its path
	 * typed into "Project file:" and Open clicked. aStep "path" (a .3De file or its folder), else "name": a project
	 * of the folder of the projects (as listed in the state)
	 */
	String openProject(Map<String,Object> aStep) throws Exception {
		String aPath = str(aStep, "path");
		File aFile = null;
		if(aPath != null && !aPath.trim().isEmpty()) {
			aFile = AppDialog.typedPath(aPath);
			if(aFile.isDirectory()) {
				File[] aIn = aFile.listFiles((aD, aN) -> aN.toLowerCase().endsWith(".3de"));
				aFile = aIn != null && aIn.length > 0 ? aIn[0] : null;
			}
		}
		else {
			String aName = str(aStep, "name");
			if(aName == null || aName.trim().isEmpty()) {
				throw new StepException("\"name\" or \"path\" missing: ask the user which project");
			}
			String aL = aName.trim().replaceAll("(?i)[.]3de$", "").toLowerCase();
			File aContains = null;
			for(File aF : OpenProjectGUI.projectsOf(tde)) {
				String aN = aF.getName().replaceAll("(?i)[.]3de$", "").toLowerCase();
				if(aN.equals(aL)) {
					aFile = aF;
					break;
				}
				if(aContains == null && aN.contains(aL)) {
					aContains = aF;
				}
			}
			if(aFile == null) {
				aFile = aContains;
			}
		}
		if(aFile == null || !aFile.isFile()) {
			throw new StepException("no such project"+(aPath != null ? " at "+aPath : "")
					+": look for it with find_files, or ask the user");
		}
		String aTarget = aFile.getAbsolutePath();
		String aTitle = tde.gui.lngs.get("OpenProjectWin.Title");
		clickKey("OpenProject");
		//The question to save the project in progress: answered by the user
		boolean[] aDecided = {false};
		Shell aS = waitForWindow(aTitle, 4000, aDecided);
		if(aS == null) {
			throw new StepException(aDecided[0] ? "the user canceled the opening (answer to the question about saving the "
					+"project in progress): do not open it again, tell the user" : "the window of the projects did not open (look)");
		}
		sleep(300);
		Object[] aParts = ui(() -> {
			List<Text> aTs = controlsOf(aS, Text.class);
			Button aOpen = null;
			for(Button aB : controlsOf(aS, Button.class)) {
				if(tde.gui.lngs.get("OpenProjectWin.Open").equals(aB.getText())) {
					aOpen = aB;
				}
			}
			return aTs.isEmpty() || aOpen == null ? null : new Object[] {aTs.get(0), aOpen};
		});
		if(aParts == null) {
			throw new StepException("the window of the projects is not the expected one");
		}
		typeInto((Text)aParts[0], AppDialog.shownPath(aFile), false);
		sleep(300);
		clickControl((Button)aParts[1], false);
		String aWanted = aFile.getName();
		String aGot = waitFor(() -> aS.isDisposed() && aWanted.equals(tde.projectName) ? aTarget : null, 15000);
		return aGot != null ? "project opened: "+aGot : "Open clicked for "+aTarget+" (a question may be shown: look)";
	}

	/** A question for the user shown (AppDialog.setForUser()), else null. UI thread. */
	Shell userQuestion() {
		if(tde.gui.userDeciding) {
			return tde.gui.shell;
		}
		for(Shell aS : windows()) {
			if(aS.getData(AppDialog.FOR_USER) != null && aS.isVisible()) {
				return aS;
			}
		}
		return null;
	}

	/**
	 * While a question for the user is shown (save the project before...): said in the discussion, then its answer
	 * waited for (at most USER_WAIT_MS, Stop ends the wait). The assistant never answers it.
	 * @return true if a question was waited for
	 */
	public boolean waitUserDecision() throws Exception {
		if(ui(this::userQuestion) == null) {
			return false;
		}
		notifier.accept(tde.gui.lngs.get("Assistant.WaitDecision"));
		if(cursor != null) {
			cursor.hide();
		}
		long aEnd = System.currentTimeMillis()+USER_WAIT_MS;
		while(ui(this::userQuestion) != null) {
			checkStop();
			if(System.currentTimeMillis() > aEnd) {
				throw new BlockedException();
			}
			Thread.sleep(300);
		}
		sleep(300);
		return true;
	}

	/**
	 * The window titled aTitle, waited for at most aMS; a question for the user shown meanwhile is waited for first
	 * (aDecided[0] set), the delay starting again after it
	 */
	Shell waitForWindow(String aTitle,long aMS,boolean[] aDecided) throws Exception {
		long aEnd = System.currentTimeMillis()+aMS;
		while(true) {
			checkStop();
			Shell aS = ui(() -> findShell(aTitle));
			if(aS != null) {
				return aS;
			}
			if(waitUserDecision()) {
				aDecided[0] = true;
				aEnd = System.currentTimeMillis()+aMS;
				continue;
			}
			if(System.currentTimeMillis() > aEnd) {
				return null;
			}
			Thread.sleep(150);
		}
	}

	/** Is aS application / primary modal */
	static boolean isModal(Shell aS) {
		return (aS.getStyle() & (SWT.APPLICATION_MODAL | SWT.PRIMARY_MODAL | SWT.SYSTEM_MODAL)) != 0;
	}

	/**
	 * A user cannot act on a window under a modal one: a step on another window than the last modal window shown
	 * (or its children) is refused, so that the model fills or closes that window first
	 */
	void checkModal(Map<String,Object> aStep,String aDo) throws Exception {
		if("wait".equals(aDo) || "key".equals(aDo) || "close_window".equals(aDo) || "capture".equals(aDo)
				|| "build_3d_model".equals(aDo) || "edit_3d_model".equals(aDo)) {
			return;
		}
		Shell aTarget = null;
		if(str(aStep, "id") != null || byText(aStep) != null) {
			Object aO = ids.get(str(aStep, "id"));
			if(aO instanceof Control && !((Control)aO).isDisposed()) {
				aTarget = ui(() -> ((Control)aO).getShell());
			}
		}
		Shell aT = aTarget;
		String aBlock = ui(() -> {
			Shell aTop = aT != null ? aT : tde.gui.shell;
			Shell aModal = null;
			for(Shell aS : windows()) {
				if(isModal(aS) && aS.isVisible()) {
					//The deepest one (a modal window opened by another)
					if(aModal == null || isChildOf(aS, aModal)) {
						aModal = aS;
					}
				}
			}
			if(aModal == null || aTop == aModal || isChildOf(aTop, aModal)) {
				return null;
			}
			aModal.forceActive();
			return aModal.getText();
		});
		if(aBlock != null) {
			throw new StepException("the window \""+aBlock+"\" is open and blocks the others (modal): fill it or close it "
					+"first (its controls are in the list)");
		}
	}

	/**
	 * A texture of the library chosen as the user: its category chosen in the combo, then a click on its thumbnail.
	 * The name: in the language of the interface or in English, exact or contained, else its words (aluminium =
	 * aluminum), else a category (its first texture)
	 */
	boolean selectTexture(Canvas aCv,String aItem) throws Exception {
		TextureLibrary aLib = (TextureLibrary)ui(() -> aCv.getData(TextureLibrary.ASSISTANT_KEY));
		String aName = ui(() -> textureName(aLib, aItem));
		if(aName == null) {
			throw new StepException("no texture \""+aItem+"\" in the library");
		}
		String aCat = ui(() -> aLib.categoryOf(aName));
		Combo aCombo = ui(() -> aLib.categoryCombo());
		if(!aCat.equals(ui(() -> aCombo.getText()))) {
			pointTo(aCombo);
			press();
			sleep(200);
		}
		int aI = ui(() -> aLib.showTexture(aName));
		Rectangle aR = ui(() -> aLib.thumbBounds(aI));
		return clickAt(aCv, aR.x+aR.width/2, aR.y+aR.height/2, 1, aR);
	}

	/** The name of aItem known by the library (see selectTexture()), null if none */
	static String textureName(TextureLibrary aLib,String aItem) {
		if(aItem == null || aItem.trim().isEmpty()) {
			return null;
		}
		String aL = aItem.trim().toLowerCase().replace("aluminium", "aluminum").replace("alu ", "aluminum ")
				.replaceAll("\\balu$", "aluminum");
		for(String aTry : new String[] {aItem, aL}) {
			if(aLib.categoryOf(aTry) != null) {
				return aTry;
			}
		}
		//Every word found in one name (the longest words first: "brushed aluminum" -> Brushed aluminum)
		String[] aWords = aL.split("[^\\p{L}0-9]+");
		String aBest = null;
		int aBestN = 0;
		for(String aLabel : aLib.allLabels()) {
			String aN = aLabel.replaceAll("\\s*\\([^)]*\\)$", "");
			String aNL = aN.toLowerCase();
			int n = 0;
			for(String aW : aWords) {
				if(aW.length() >= 3 && aNL.contains(aW)) {
					n++;
				}
			}
			if(n > aBestN) {
				aBestN = n;
				aBest = aN;
			}
		}
		if(aBest != null) {
			return aBest;
		}
		//A category: its first texture
		for(String aLabel : aLib.allLabels()) {
			java.util.regex.Matcher aM = java.util.regex.Pattern.compile("^(.*) \\(([^)]*)\\)$").matcher(aLabel);
			if(aM.matches()) {
				for(String aW : aWords) {
					if(aW.length() >= 3 && aM.group(2).toLowerCase().contains(aW)) {
						return aM.group(1);
					}
				}
			}
		}
		return null;
	}

	/** A window of the application opened since aBefore (at most aMS), null if none */
	Shell newWindow(java.util.Set<Shell> aBefore,long aMS) throws Exception {
		return waitFor(() -> {
			for(Shell aS : windows()) {
				if(!aBefore.contains(aS) && aS.isVisible()) {
					return aS;
				}
			}
			return null;
		}, aMS);
	}

	/** The button of aShell whose text is aText (without its "&" / "..."), null if none */
	static Button buttonOf(Composite aShell,String aText) {
		String aT = aText.replace("&", "").replace("...", "").replace("…", "").trim();
		for(Button aB : controlsOf(aShell, Button.class)) {
			if(!aB.isDisposed() && aB.getText().replace("&", "").replace("...", "").replace("…", "").trim().equalsIgnoreCase(aT)) {
				return aB;
			}
		}
		return null;
	}

	static double[] triple(Object aO) {
		if(aO == null) {
			return null;
		}
		double[] aR = new double[3];
		if(aO instanceof List) {
			List<?> aL = (List<?>)aO;
			if(aL.size() < 3) {
				return null;
			}
			for(int i = 0;i < 3;i++) {
				aR[i] = Double.parseDouble(String.valueOf(aL.get(i)).trim().replace(',', '.'));
			}
			return aR;
		}
		String[] aP = String.valueOf(aO).replaceAll("[\\[\\]()]", "").trim().split("\\s*[;, ]\\s*");
		if(aP.length < 3) {
			if(aP.length == 1 && !aP[0].isEmpty()) {
				double v = Double.parseDouble(aP[0]);
				return new double[] {v, v, v};
			}
			return null;
		}
		for(int i = 0;i < 3;i++) {
			aR[i] = Double.parseDouble(aP[i]);
		}
		return aR;
	}

	/**
	 * A 3D model made in the modeler as the user does it (opened by the cube button when it is not open): its name,
	 * then for each object of "objects" (shape, text, position, rotation, size, thickness, color, texture) its shape
	 * button, its text typed, its fields typed, its color chosen (Color...) and its texture (Texture... > Modify... >
	 * the texture of the library > all the faces > Apply); then the objects grouped ("group"), the model saved
	 * ("save", default true) and its clip added to the time lines ("add_to_timeline", default true)
	 */
	@SuppressWarnings("unchecked")
	String build3DModel(Map<String,Object> aStep) throws Exception {
		Object aObjsO = aStep.get("objects");
		if(!(aObjsO instanceof List) || ((List<Object>)aObjsO).isEmpty()) {
			throw new StepException("no object: give one line \"object shape=... text=... size=x,y,z texture=...\" per object "
					+"after the build_3d_model line");
		}
		String aTitle = tde.gui.lngs.get("Model3D.Title");
		Shell aS = ui(() -> findShell(aTitle));
		if(aS == null) {
			clickKey("AddModel3D");
			aS = waitFor(() -> findShell(aTitle), 5000);
			if(aS == null) {
				throw new StepException("the 3D modeler did not open");
			}
			sleep(400);
		}
		Shell aShell = aS;
		Model3DGUI aG = (Model3DGUI)ui(() -> aShell.getData(Model3DGUI.ASSISTANT_KEY));
		if(aG == null) {
			throw new StepException("the window \""+aTitle+"\" is not the 3D modeler");
		}
		StringBuilder aSB = new StringBuilder("in the 3D modeler:");
		String aName = str(aStep, "name");
		if(aName != null && !aName.isEmpty()) {
			typeInto(aG.nameText, aName, false);
			aSB.append(" name \"").append(aName).append("\";");
		}
		//A new model framed in the image, unless asked otherwise
		if(aStep.get("width") == null) {
			aStep.putIfAbsent("frame", "true");
		}
		fillModel(aG, aStep, aSB);
		if("false".equalsIgnoreCase(String.valueOf(aStep.get("save")))) {
			return aSB.append(" the modeler stays open (not saved)").toString();
		}
		Button aSave = ui(() -> buttonOf(aShell, tde.gui.lngs.get("Model3D.Save")));
		if(aSave == null) {
			throw new StepException("no Save button in the modeler");
		}
		int aBefore = ui(() -> tde.mediaList.mediaList.size());
		clickControl(aSave, false);
		Media aM = waitFor(() -> tde.mediaList.mediaList.size() > aBefore ? tde.mediaList.mediaList.lastElement() : null, 8000);
		if(aM == null) {
			return aSB.append(" Save clicked, but no 3D model appeared in the media list (look)").toString();
		}
		aSB.append(" saved: media \"").append(aM.displayName()).append("\" in the media list");
		if(!"false".equalsIgnoreCase(String.valueOf(aStep.get("add_to_timeline")))) {
			sleep(400);
			Map<String,Object> aMedia = new HashMap<String,Object>();
			aMedia.put("name", aM.displayName());
			mediaGesture(aMedia, true);
			aSB.append(", its clip added to the time lines");
		}
		return aSB.toString();
	}

	/**
	 * A 3D model in its clip, as the user does it in the panel of the processor "3D objects" (Objects3D) of the clip
	 * (not the model of the media: what the clip shows is its own setting): the clip selected (aStep "clip": the name
	 * of its media), the processor opened by its title (scrolled into view), then:
	 * - "at" (start, middle, end of the clip) or "time" (seconds of the montage): the time cursor put there;
	 * - "key=true": a key added there by the "+" of the K row (the values of now), when there is none;
	 * - "forward": the camera brought nearer by that part of its distance, the screen plane kept (stereo: the objects
	 *   come out of the screen toward the viewer and grow; negative: they go back), in the key at the cursor;
	 * - "scale": each object at the root selected in its tree and its Scale fields x the factor (0.95 = 5 % smaller):
	 *   with a time, in the key at the cursor; without, in every key (the whole clip).
	 */
	String edit3DClip(Map<String,Object> aStep) throws Exception {
		String aClipName = str(aStep, "clip");
		if(aClipName == null || aClipName.isEmpty()) {
			aClipName = str(aStep, "name");
		}
		if(aClipName != null && !aClipName.isEmpty()) {
			Map<String,Object> aSel = new HashMap<String,Object>();
			aSel.put("name", aClipName);
			selectClip(aSel);
			sleep(400);
		}
		double aF = aStep.get("scale") != null ? num(aStep, "scale") : 1;
		if(aF > 3) {
			//Given in percent of the size of now
			aF /= 100;
		}
		if(aF <= 0) {
			throw new StepException("scale is a factor above 0 (0.95 = 5 % smaller)");
		}
		double aFwd = aStep.get("forward") != null ? num(aStep, "forward") : 0;
		if(Math.abs(aFwd) > 1) {
			//Given in percent
			aFwd /= 100;
		}
		if(aFwd >= 0.95) {
			throw new StepException("forward is a part of the distance of the camera below 1 (0.3 = 30 % nearer)");
		}
		boolean aKey = bool(aStep, "key", false);
		//A goal instead of a value: the part of the frame the model takes (over a whole turn when it spins),
		//the value computed by the application ("by": scale, or forward = coming toward the viewer)
		double aFill = aStep.get("fill") != null ? num(aStep, "fill") : -1;
		if(aFill > 1.5) {
			aFill /= 100;
		}
		String aBy = str(aStep, "by");
		boolean aFillFwd = aBy != null && aBy.toLowerCase().startsWith("f");
		String aAt = str(aStep, "at");
		boolean aTimed = (aAt != null && !aAt.isEmpty()) || aStep.get("time") != null || aStep.get("seconds") != null
				|| aFill > 0;
		//Given: a forward = 0 at a time is a value too (back to the distance of the start)
		final boolean aHasFwd = aStep.get("forward") != null || (aFill > 0 && aFillFwd);
		final boolean aHasScale = aStep.get("scale") != null || (aFill > 0 && !aFillFwd);
		boolean aRotate = aStep.get("rotate") != null;
		if(!aHasFwd && !aHasScale && !aKey && !aRotate) {
			throw new StepException("nothing to do: give fill (part of the frame), scale (factor), forward (part of the distance), rotate (degrees over the clip) or key=true");
		}
		if(aFill > 0 && aStep.get("at") == null && aStep.get("time") == null) {
			aAt = "middle";
		}
		com.cubaix.TDenlive.processors.Objects3D aOb = ui(() -> {
			if(tde.selected.clips.isEmpty()) {
				return null;
			}
			for(com.cubaix.TDenlive.processors.Processor aP : tde.selected.clips.lastElement().getProcessors()) {
				if(aP instanceof com.cubaix.TDenlive.processors.Objects3D) {
					return (com.cubaix.TDenlive.processors.Objects3D)aP;
				}
			}
			return null;
		});
		if(aOb == null) {
			throw new StepException("no clip of a 3D model selected: give clip=<name of the 3D model>");
		}
		com.cubaix.TDenlive.GUI.processors.Objects3DGUI aG = openObjects3D(aOb);
		StringBuilder aSB = new StringBuilder("in the panel of the processor \"3D objects\" of the clip:");
		if(aRotate) {
			aSB.append(rotate3DClip(aStep, aOb, aG));
			touchedProcessor = aOb;
			return aSB.toString();
		}
		if(aTimed) {
			long aT;
			if(aAt != null && !aAt.isEmpty()) {
				//The buttons of the clip below the monitor (its first / last image), the ruler for the middle or a %
				Map<String,Object> aGo = new HashMap<String,Object>();
				aGo.put("at", aAt);
				aGo.put("of", "clip");
				goTo(aGo);
				aT = ui(() -> tde.timeLineStack.getRequestedTimePosMS());
			}
			else {
				aT = timeMS(aStep);
				goToTime(aT);
			}
			aSB.append(" time cursor at ").append(String.format(java.util.Locale.ROOT, "%.2f s", aT/1000.0)).append(";");
			if(aKey) {
				aSB.append(addKeyHere(aG));
			}
			if(aFill > 0) {
				//The value computed: the largest that takes at most that part of the frame, touching no edge
				final long aTF = aT;
				final boolean aBF = aFillFwd;
				final double aFl = Math.min(0.99, aFill);
				double[] aFit = aOb.fit3D((Clip)aOb.targetMedia, aTF, aBF, aFl, tde.config.outRatio);
				if(aFillFwd) {
					aFwd = aFit[0];
				}
				else {
					aF = aFit[0];
				}
				aSB.append(String.format(java.util.Locale.ROOT, " computed for %.0f %% of the frame: %s=%.3f (it will take %.0f %%);",
						aFl*100, aFillFwd ? "forward" : "scale", aFit[0], aFit[1]*100));
			}
			if(aHasFwd || aHasScale) {
				//A change at a time holds before / after it up to the next keys: without a key on a side, it goes to
				//the start / end of the clip
				final long aTT = aT;
				boolean[] aSides = ui(() -> {
					boolean aBefore = false, aAfter = false;
					for(int k = 0;k < aOb.getNbKeys();k++) {
						long aP = aOb.keyTimePos(aOb.getTime(k));
						aBefore |= aP < aTT-20;
						aAfter |= aP > aTT+20;
					}
					return new boolean[] {aBefore, aAfter};
				});
				//Absolute: counted from the start of the clip (the same value again changes nothing)
				final long aTR = aT;
				com.cubaix.TDenlive.model3d.Model3D aRef = ui(() -> aOb.startRef(aTR));
				if(aHasFwd) {
					aSB.append(dolly(aG, aFwd, aRef));
				}
				if(aHasScale) {
					aSB.append(scaleRoots(aG, aF, aRef)).append(" (in the key at the cursor)");
				}
				if(!aSides[0] || !aSides[1]) {
					aSB.append(" WARNING: no key ").append(!aSides[0] && !aSides[1] ? "before nor after" : !aSides[0] ? "before" : "after")
						.append(" this time, so the change holds ").append(!aSides[0] && !aSides[1] ? "over the whole clip" : !aSides[0]
						? "from the start of the clip" : "up to the end of the clip").append(": for a change that comes and goes, ")
						.append("keys at the start and the end first (at=start key=true, at=end key=true), then the change in the middle. ")
						.append("Do not undo it by the opposite value at the same time.");
				}
			}
		}
		else {
			if(aKey) {
				aSB.append(addKeyHere(aG));
			}
			if(aFwd != 0) {
				aSB.append(dolly(aG, aFwd)).append(" (in the key at the cursor)");
			}
			if(aF != 1) {
				//Every key: the whole clip
				List<Long> aTimes = ui(() -> {
					List<Long> aL = new ArrayList<Long>();
					for(int k = 0;k < aOb.getNbKeys();k++) {
						aL.add(aOb.keyTimePos(aOb.getTime(k)));
					}
					return aL;
				});
				if(aTimes.isEmpty()) {
					aSB.append(scaleRoots(aG, aF));
				}
				for(Long aT : aTimes) {
					goToTime(aT);
					aSB.append(scaleRoots(aG, aF));
				}
				aSB.append(" (in its ").append(Math.max(1, aTimes.size())).append(" key(s): the whole clip)");
			}
		}
		touchedProcessor = aOb;
		if(aTimed && (aHasFwd || aHasScale)) {
			//What the change gives, computed: the size reached and the edges
			long aTN = ui(() -> tde.timeLineStack.getRequestedTimePosMS());
			double[] aE = aOb.extent3D((Clip)aOb.targetMedia, aTN, false, 1, tde.config.outRatio);
			aSB.append(String.format(java.util.Locale.ROOT, " NOW at this time: the model takes %.0f %% of the frame (w %.0f %%, h %.0f %%%s), %s.",
					aE[0]*100, aE[2], aE[3], ui(() -> aOb.getBaseModel().spin != 0) ? " over a whole turn" : "",
					aE[1] > 0 ? "it TOUCHES AN EDGE" : "inside the frame"));
		}
		return aSB.toString();
	}

	/**
	 * Undo (aUndo) or redo the last changes as the user: the button of the main toolbar clicked "count" times (1
	 * by default, at most 10); each change undone said by the help of the button (the change it undoes)
	 */
	//
	// 2D shapes (a shapes clip): drawn in the window of the shapes clips, animated on the monitor in the keys of the
	// processor "Shapes" of its clip, as the user does it (tools clicked, shapes dragged with the mouse)
	//

	/** The type of shape of a word (rectangle, circle, star, text...), -1 if unknown */
	static int shapeType(String aName) {
		if(aName == null || aName.trim().isEmpty()) {
			return -1;
		}
		String aN = java.text.Normalizer.normalize(aName.toLowerCase(java.util.Locale.ROOT), java.text.Normalizer.Form.NFD).replaceAll("[^a-z]", "");
		//The names of the shapes in the other languages (the model writes the word of the user: "shape=Stern", h2 of the
		//tutorials: no shape found, the task given to the executor)
		if(aN.matches("etoile|stern|estrella|stella|estrela")) {
			aN = "star";
		}
		else if(aN.matches("fleche|pfeil|flecha|freccia|seta")) {
			aN = "arrow";
		}
		else if(aN.matches("cercle|kreis|circulo|cerchio")) {
			aN = "circle";
		}
		else if(aN.matches("carre|rectangle|rechteck|quadrat|cuadrado|rectangulo|quadrato|rettangolo|quadrado|retangulo")) {
			aN = "rect";
		}
		else if(aN.matches("triangle|dreieck|triangulo|triangolo")) {
			aN = "triangle";
		}
		else if(aN.matches("ligne|linie|linea|linha")) {
			aN = "line";
		}
		else if(aN.matches("text|titel|titre|texto|testo|titulo|titolo")) {
			aN = "texte";
		}
		for(int t = 0;t < com.cubaix.TDenlive.shapes.Shape.TYPE_NAMES.length;t++) {
			if(com.cubaix.TDenlive.shapes.Shape.TYPE_NAMES[t].toLowerCase(java.util.Locale.ROOT).equals(aN)) {
				return t;
			}
		}
		if(aN.matches("circle|disc|disk|oval|round|ball|dot|point")) {
			return com.cubaix.TDenlive.shapes.Shape.ELLIPSE;
		}
		if(aN.matches("square|rect|box|frame|banner|panel|bar|band")) {
			return com.cubaix.TDenlive.shapes.Shape.RECT;
		}
		if(aN.matches("rhombus|lozenge|losange")) {
			return com.cubaix.TDenlive.shapes.Shape.DIAMOND;
		}
		if(aN.matches("title|word|label|caption|letters|texte")) {
			return com.cubaix.TDenlive.shapes.Shape.TEXT;
		}
		if(aN.matches("arrowline|linewitharrow|pointer")) {
			return com.cubaix.TDenlive.shapes.Shape.LINE_ARROW;
		}
		return -1;
	}

	/** A click of the user on a tool of a tool bar (a radio item: the others unselected) */
	void clickToolItem(ToolItem aTI) throws Exception {
		Object[] aB = ui(() -> new Object[] {aTI.getParent(), aTI.getBounds()});
		ToolBar aTB = (ToolBar)aB[0];
		Rectangle aR = (Rectangle)aB[1];
		pointTo(aTB, aR.x+aR.width/2, aR.y+aR.height/2, aR);
		press();
		uiFire(() -> {
			for(ToolItem aO : aTB.getItems()) {
				if((aO.getStyle() & SWT.RADIO) != 0) {
					aO.setSelection(aO == aTI);
				}
			}
			Event aE = new Event();
			aE.data = SENT;
			aTI.notifyListeners(SWT.Selection, aE);
		});
	}

	/** A drag of the user on aC from (aX0, aY0) to (aX1, aY1) (pixels of aC), the left button down */
	void dragOn(Control aC,int aX0,int aY0,int aX1,int aY1) throws Exception {
		pointTo(aC, aX0, aY0, new Rectangle(aX0-6, aY0-6, 12, 12));
		press();
		uiFire(() -> aC.notifyListeners(SWT.MouseDown, event(aC, aX0, aY0, 1, 1)));
		int aSteps = 14;
		for(int i = 1;i <= aSteps;i++) {
			checkStop();
			int x = aX0+(aX1-aX0)*i/aSteps, y = aY0+(aY1-aY0)*i/aSteps;
			if(cursor != null) {
				Point aP = ui(() -> aC.toDisplay(x, y));
				cursor.jump(aP);
			}
			uiFire(() -> {
				if(!aC.isDisposed()) {
					Event aE = event(aC, x, y, 0, 0);
					aE.stateMask = SWT.BUTTON1;
					aC.notifyListeners(SWT.MouseMove, aE);
				}
			});
			sleep(35);
		}
		uiFire(() -> {
			if(!aC.isDisposed()) {
				aC.notifyListeners(SWT.MouseUp, event(aC, aX1, aY1, 1, 1));
			}
		});
	}

	/** A color button clicked, the color typed in hexadecimal into the color window, OK */
	void pickColorWith(Button aB,String aColor,String aWhat) throws Exception {
		Map<String,Object> aM = new HashMap<String,Object>();
		aM.put("color", aColor);
		int[] aRGB = color(aM);
		java.util.Set<Shell> aBefore = ui(this::windows);
		clickControl(aB, false);
		Shell aCS = newWindow(aBefore, 3000);
		if(aCS == null) {
			throw new StepException(aWhat+": the color window did not open");
		}
		sleep(300);
		Text aHex = ui(() -> controlsOf(aCS, Text.class).isEmpty() ? null : controlsOf(aCS, Text.class).get(0));
		Button aOk = ui(() -> buttonOf(aCS, AppDialog.lng("OK", "OK")));
		if(aHex == null || aOk == null) {
			throw new StepException(aWhat+": the color window is not the expected one");
		}
		typeInto(aHex, String.format("#%02X%02X%02X", aRGB[0], aRGB[1], aRGB[2]), false);
		sleep(200);
		clickControl(aOk, false);
		sleep(300);
	}

	/** Center of the box of a shape (frame coordinates 0..1) */
	static double[] centerOf(com.cubaix.TDenlive.shapes.Shape aS) {
		double[] aB = aS.getBox();
		return new double[] {(aB[0]+aB[2])/2, (aB[1]+aB[3])/2};
	}

	/**
	 * The shape aS (selected or not) dragged by its middle so that its middle is at (aX, aY) of the frame, in the editor
	 * aE drawn on aC; nothing when it is already there
	 * @return true if dragged
	 */
	boolean moveShapeTo(Control aC,com.cubaix.TDenlive.shapes.ShapesEditor aE,com.cubaix.TDenlive.shapes.Shape aS,double aX,double aY) throws Exception {
		double[] aM = centerOf(aS);
		if(Math.abs(aM[0]-aX) < 0.005 && Math.abs(aM[1]-aY) < 0.005) {
			return false;
		}
		java.awt.geom.Point2D.Double[] aPs = ui(() -> new java.awt.geom.Point2D.Double[] {aE.screenPoint(aS, aM[0], aM[1]), aE.screenPoint(aS, aX, aY)});
		if(aPs[0] == null || aPs[1] == null) {
			throw new StepException("the frame of the shapes is not shown");
		}
		dragOn(aC, (int)Math.round(aPs[0].x), (int)Math.round(aPs[0].y), (int)Math.round(aPs[1].x), (int)Math.round(aPs[1].y));
		sleep(300);
		return true;
	}

	static double numOr(Map<String,Object> aStep,String aKey,double aDef) throws StepException {
		return aStep.get(aKey) == null || String.valueOf(aStep.get(aKey)).trim().isEmpty() ? aDef : num(aStep, aKey);
	}

	/** A place of the frame: 0..1, or given in percent */
	static double framePart(Map<String,Object> aStep,String aKey,double aDef) throws StepException {
		double aV = numOr(aStep, aKey, aDef);
		return Math.abs(aV) > 1.5 ? aV/100 : aV;
	}

	/**
	 * Color, border, depth and opacity of the selected shape, from the panel of the shapes (aO: color, border, depth = its
	 * parallax in % of the frame width, negative = in front of the screen, opacity in %)
	 */
	void shapeStyle(ShapesPanel aPanel,com.cubaix.TDenlive.shapes.Shape aS,Map<String,Object> aO,StringBuilder aSB,String aWhat) throws Exception {
		String aColor = str(aO, "color");
		if(aColor != null && !aColor.isEmpty()) {
			pickColorWith(aS.isLine() ? aPanel.strokeColor : aPanel.fillColor, aColor, aWhat);
			aSB.append(", color ").append(aColor);
		}
		String aBorder = str(aO, "border");
		if(aBorder != null && !aBorder.isEmpty() && !aS.isLine()) {
			if("none".equalsIgnoreCase(aBorder) || "false".equalsIgnoreCase(aBorder)) {
				if(ui(() -> aPanel.stroke.getSelection())) {
					clickControl(aPanel.stroke, false);
				}
				aSB.append(", no border");
			}
			else {
				pickColorWith(aPanel.strokeColor, aBorder, aWhat);
				aSB.append(", border ").append(aBorder);
			}
		}
		if(aO.get("depth") != null) {
			double aD = num(aO, "depth");
			int aV = (int)Math.round(Math.max(-10, Math.min(10, aD))*100);
			dragSlider(aPanel.depthLS, aV);
			sleep(250);
			int aGot = ui(() -> aPanel.depthLS.getSelection());
			aSB.append(String.format(java.util.Locale.ROOT, ", depth %.1f %% of the width (%s)", aGot/100.0,
					aGot <= -5 ? "in front of the screen" : aGot >= 5 ? "behind the screen" : "on the screen"));
		}
		if(aO.get("opacity") != null) {
			double aOp = num(aO, "opacity");
			if(aOp <= 1 && aOp > 0 && !String.valueOf(aO.get("opacity")).contains("%")) {
				aOp *= 100;
			}
			int aV = (int)Math.round(Math.max(0, Math.min(100, aOp)));
			dragSlider(aPanel.opacityLS, aV);
			sleep(250);
			aSB.append(", opacity ").append(ui(() -> aPanel.opacityLS.getSelection())).append(" %");
		}
	}

	/**
	 * A new shapes clip as the user makes it: the shapes button of the media list (key AddShapes), then in its window
	 * for each "object" line (shape: rectangle, ellipse / circle, triangle, diamond, hexagon, star, arrow, line, text;
	 * text; x, y = its middle in the frame 0..1; size = its height, part of the frame height; color, border, depth,
	 * opacity) its tool clicked, the shape dragged on the frame, its text typed, its style set; then Save; "name" typed
	 * into the name of the media; its clip added to the time lines unless add_to_timeline=false
	 */
	@SuppressWarnings("unchecked")
	String buildShapes(Map<String,Object> aStep) throws Exception {
		Object aObjsO = aStep.get("objects");
		if(!(aObjsO instanceof List) || ((List<Object>)aObjsO).isEmpty()) {
			throw new StepException("no shape: give one line \"object shape=... text=... x=... y=... size=... color=...\" per shape "
					+"after the build_shapes line");
		}
		String aTitle = tde.gui.lngs.get("Shapes.Title");
		Shell aS = ui(() -> findShell(aTitle));
		if(aS == null) {
			clickKey("AddShapes");
			aS = waitFor(() -> findShell(aTitle), 5000);
			if(aS == null) {
				throw new StepException("the window of the shapes clips did not open");
			}
			sleep(500);
		}
		Shell aShell = aS;
		ShapesClipGUI aG = (ShapesClipGUI)ui(() -> aShell.getData(ShapesClipGUI.ASSISTANT_KEY));
		if(aG == null) {
			throw new StepException("the window \""+aTitle+"\" is not the window of the shapes clips");
		}
		StringBuilder aSB = new StringBuilder("in the window of the shapes clips:");
		int aK = 0;
		for(Object aOO : (List<Object>)aObjsO) {
			if(!(aOO instanceof Map)) {
				continue;
			}
			Map<String,Object> aO = (Map<String,Object>)aOO;
			aK++;
			String aWhat = "shape "+aK;
			String aText = str(aO, "text");
			int aType = shapeType(str(aO, "shape"));
			if(aType < 0 && str(aO, "shape") == null && aText != null) {
				aType = com.cubaix.TDenlive.shapes.Shape.TEXT;
			}
			if(aType < 0) {
				throw new StepException(aWhat+": unknown shape \""+str(aO, "shape")+"\" (rectangle, ellipse, triangle, diamond, hexagon, star, arrow, line, text)");
			}
			final int aT = aType;
			boolean aIsText = aType == com.cubaix.TDenlive.shapes.Shape.TEXT;
			double aX = framePart(aO, "x", 0.5), aY = framePart(aO, "y", 0.5);
			double aSize = framePart(aO, "size", aIsText ? 0.12 : 0.25);
			aSize = Math.max(0.02, Math.min(1, aSize));
			clickToolItem(aG.panel.toolItems[aType+1]);
			sleep(250);
			//The frame on the screen of the window
			double[] aF = ui(() -> {
				aG.setView();
				java.awt.geom.Point2D.Double aP = aG.editor.screenPoint(null, aX, aY);
				return aP == null ? null : new double[] {aP.x, aP.y, aG.editor.viewHeight()};
			});
			if(aF == null) {
				throw new StepException(aWhat+": the frame of the shapes is not shown");
			}
			int aHalf = (int)Math.round(aSize*aF[2]/2);
			int aCX = (int)Math.round(aF[0]), aCY = (int)Math.round(aF[1]);
			com.cubaix.TDenlive.shapes.Shape aBefore = ui(() -> aG.editor.getSelected());
			if(aT == com.cubaix.TDenlive.shapes.Shape.LINE || aT == com.cubaix.TDenlive.shapes.Shape.LINE_ARROW) {
				dragOn(aG.canvas, aCX-aHalf, aCY, aCX+aHalf, aCY);
			}
			else if(aIsText) {
				//The height of the drag gives the size of the text, its width follows its letters
				dragOn(aG.canvas, aCX, aCY-aHalf, aCX, aCY+aHalf);
			}
			else {
				dragOn(aG.canvas, aCX-aHalf, aCY-aHalf, aCX+aHalf, aCY+aHalf);
			}
			sleep(300);
			com.cubaix.TDenlive.shapes.Shape aNew = ui(() -> aG.editor.getSelected());
			if(aNew == null || aNew == aBefore || aNew.type != aT) {
				throw new StepException(aWhat+": no shape drawn on the frame (look)");
			}
			aSB.append(" ").append(aWhat).append(": ").append(com.cubaix.TDenlive.shapes.Shape.TYPE_NAMES[aT].toLowerCase(java.util.Locale.ROOT));
			if(aIsText && aText != null && !aText.isEmpty()) {
				typeInto(aG.panel.text, aText, false);
				sleep(300);
				aSB.append(" \"").append(aText).append("\"");
			}
			shapeStyle(aG.panel, aNew, aO, aSB, aWhat);
			//Its middle where it was asked (a text grows to the right of its start while it is typed)
			com.cubaix.TDenlive.shapes.Shape aNow = ui(() -> aG.editor.getSelected());
			if(aNow != null) {
				moveShapeTo(aG.canvas, aG.editor, aNow, aX, aY);
			}
			aSB.append(String.format(java.util.Locale.ROOT, ", its middle at x %.2f y %.2f of the frame;", aX, aY));
		}
		if("false".equalsIgnoreCase(String.valueOf(aStep.get("save")))) {
			return aSB.append(" the window stays open (not saved)").toString();
		}
		Button aSave = ui(() -> buttonOf(aShell, tde.gui.lngs.get("Shapes.Save")));
		if(aSave == null) {
			throw new StepException("no Save button in the window of the shapes clips");
		}
		int aBefore = ui(() -> tde.mediaList.mediaList.size());
		clickControl(aSave, false);
		Media aM = waitFor(() -> tde.mediaList.mediaList.size() > aBefore ? tde.mediaList.mediaList.lastElement() : null, 8000);
		if(aM == null) {
			return aSB.append(" Save clicked, but no shapes clip appeared in the media list (look)").toString();
		}
		sleep(400);
		String aName = str(aStep, "name");
		if(aName != null && !aName.trim().isEmpty()) {
			//Its name, in the panel of the media (selected by a click on its row)
			Rectangle aB = mediaRow(aM);
			clickAt(tde.gui.mediaListGUI.canvas, aB.x+Math.min(aB.width/4, 50), aB.y+aB.height/2, 1, aB);
			sleep(500);
			Control aNameT = ui(() -> findByKey("MediaName"));
			if(aNameT != null) {
				typeInto(aNameT, aName.trim(), true);
				sleep(300);
			}
		}
		aSB.append(" saved: media \"").append(ui(() -> aM.displayName())).append("\" in the media list");
		if(!"false".equalsIgnoreCase(String.valueOf(aStep.get("add_to_timeline")))) {
			Rectangle aB = mediaRow(aM);
			clickAt(tde.gui.mediaListGUI.canvas, aB.x+Math.min(aB.width/4, 50), aB.y+aB.height/2, 2, aB);
			sleep(400);
			aSB.append(", its clip added to the time lines");
		}
		return aSB.toString();
	}

	/** The shape of aShapes a word names: its text, its type (star, circle...), or its number (1 = the first); null if none */
	static com.cubaix.TDenlive.shapes.Shape shapeNamed(Vector<com.cubaix.TDenlive.shapes.Shape> aShapes,String aRef) {
		List<com.cubaix.TDenlive.shapes.Shape> aShown = new ArrayList<com.cubaix.TDenlive.shapes.Shape>();
		for(com.cubaix.TDenlive.shapes.Shape aS : aShapes) {
			if(!aS.hidden) {
				aShown.add(aS);
			}
		}
		if(aRef == null || aRef.trim().isEmpty() || "all".equalsIgnoreCase(aRef.trim())) {
			return aShown.size() == 1 ? aShown.get(0) : null;
		}
		String aR = aRef.trim();
		if(aR.matches("\\d+")) {
			int aI = Integer.parseInt(aR)-1;
			return aI >= 0 && aI < aShown.size() ? aShown.get(aI) : null;
		}
		String aL = aR.toLowerCase(java.util.Locale.ROOT).replaceAll("^[\"'«»“”]+|[\"'«»“”]+$", "").trim();
		for(com.cubaix.TDenlive.shapes.Shape aS : aShown) {
			if(aS.text != null && aS.isText() && aS.text.trim().toLowerCase(java.util.Locale.ROOT).equals(aL)) {
				return aS;
			}
		}
		for(com.cubaix.TDenlive.shapes.Shape aS : aShown) {
			if(aS.text != null && aS.isText() && aS.text.toLowerCase(java.util.Locale.ROOT).contains(aL)) {
				return aS;
			}
		}
		int aT = shapeType(aL.replaceAll("^(the|a|an)\\s+", ""));
		for(com.cubaix.TDenlive.shapes.Shape aS : aShown) {
			if(aS.type == aT) {
				return aS;
			}
		}
		return null;
	}

	/** The shapes of a list as the user may name them */
	static String shapesList(Vector<com.cubaix.TDenlive.shapes.Shape> aShapes) {
		StringBuilder aSB = new StringBuilder();
		int aN = 0;
		for(com.cubaix.TDenlive.shapes.Shape aS : aShapes) {
			if(aS.hidden) {
				continue;
			}
			aN++;
			aSB.append(aSB.length() == 0 ? "" : ", ").append(aN).append(" ")
					.append(com.cubaix.TDenlive.shapes.Shape.TYPE_NAMES[Math.max(0, Math.min(com.cubaix.TDenlive.shapes.Shape.TYPE_NAMES.length-1, aS.type))].toLowerCase(java.util.Locale.ROOT));
			if(aS.isText() && aS.text != null) {
				aSB.append(" \"").append(aS.text.replace("\n", " ")).append("\"");
			}
		}
		return aSB.toString();
	}

	/**
	 * A shape of a shapes clip changed at a time of its clip, as the user does it: the clip selected, the time cursor at
	 * "at" (start, middle, end, a percentage) or "time" (seconds of the montage), the panel of its processor "Shapes"
	 * opened, the shape ("shape": its text, its type or its number) clicked on the monitor then dragged so that its middle
	 * is at x, y (0..1 of the frame), its depth / opacity set in the panel: a key is made there (the shapes move from key
	 * to key)
	 */
	String animateShapes(Map<String,Object> aStep) throws Exception {
		String aClipName = str(aStep, "clip");
		if(aClipName == null || aClipName.isEmpty()) {
			aClipName = str(aStep, "name");
		}
		if(aClipName != null && !aClipName.isEmpty()) {
			Map<String,Object> aSel = new HashMap<String,Object>();
			aSel.put("name", aClipName);
			selectClip(aSel);
			sleep(400);
		}
		com.cubaix.TDenlive.processors.Shapes aSh = ui(() -> {
			if(tde.selected.clips.isEmpty()) {
				return null;
			}
			for(com.cubaix.TDenlive.processors.Processor aP : tde.selected.clips.lastElement().getProcessors()) {
				if(aP.getClass() == com.cubaix.TDenlive.processors.Shapes.class) {
					return (com.cubaix.TDenlive.processors.Shapes)aP;
				}
			}
			return null;
		});
		if(aSh == null) {
			throw new StepException("no clip of 2D shapes selected: give clip=<name of the shapes clip>");
		}
		boolean aHasPlace = aStep.get("x") != null || aStep.get("y") != null;
		if(!aHasPlace && aStep.get("depth") == null && aStep.get("opacity") == null && aStep.get("color") == null) {
			throw new StepException("nothing to do: give x / y (its middle in the frame, 0..1), depth (% of the width, negative = in front), opacity or color");
		}
		//The time of the key
		String aAt = str(aStep, "at");
		if(aStep.get("time") != null || aStep.get("seconds") != null) {
			Map<String,Object> aT = new HashMap<String,Object>(aStep);
			setTime(aT);
		}
		else {
			Map<String,Object> aGo = new HashMap<String,Object>();
			aGo.put("at", aAt == null || aAt.isEmpty() ? "start" : aAt);
			aGo.put("of", "clip");
			goTo(aGo);
		}
		sleep(400);
		long aTime = ui(() -> tde.timeLineStack.getRequestedTimePosMS());
		//Its panel opened (the shapes are edited on the monitor while the clip is selected)
		openProcessorPanel("Shapes");
		com.cubaix.TDenlive.GUI.processors.ShapesGUI aGui = waitFor(() -> {
			for(Shell aS : windows()) {
				for(Composite aC : controlsOf(aS, Composite.class)) {
					if(aC.getData(ProcessorsGUI.PROC_BOX) == aSh && aC.getData() instanceof com.cubaix.TDenlive.GUI.processors.ShapesGUI) {
						return (com.cubaix.TDenlive.GUI.processors.ShapesGUI)aC.getData();
					}
				}
			}
			return null;
		}, 3000);
		if(aGui == null) {
			throw new StepException("the panel of the processor \"Shapes\" of the clip did not open");
		}
		MonitorGUI aMon = tde.gui.monitorGUI;
		com.cubaix.TDenlive.shapes.ShapesEditor aE = aSh.getEditor();
		//The frames of the shapes on the monitor (made at its paint)
		Boolean aViews = waitFor(() -> {
			if(aMon.getEditedShapes() != aSh) {
				aMon.redraw();
				return null;
			}
			if(aMon.shapesViews == null) {
				aMon.redraw();
				return null;
			}
			aE.setViews(aMon.shapesViews);
			return true;
		}, 4000);
		if(aViews == null) {
			throw new StepException("the shapes of the clip cannot be edited on the monitor at this time");
		}
		com.cubaix.TDenlive.shapes.Shape aS = ui(() -> shapeNamed(aE.getSource().getDisplayedShapes(), str(aStep, "shape")));
		if(aS == null) {
			String aList = ui(() -> shapesList(aE.getSource().getDisplayedShapes()));
			throw new StepException("no shape \""+str(aStep, "shape")+"\" in the clip: give shape=<its text, its type or its number> among: "+aList);
		}
		int aId = aS.id;
		StringBuilder aSB = new StringBuilder(String.format(java.util.Locale.ROOT, "at %.2f s of the montage, on the monitor: ", aTime/1000.0));
		//Selected by a click on it where it is drawn
		double[] aM = centerOf(aS);
		java.awt.geom.Point2D.Double aP = ui(() -> aE.screenPoint(aS, aM[0], aM[1]));
		if(aP == null) {
			throw new StepException("the frame of the shapes is not shown on the monitor");
		}
		clickAt(aMon.canvas, (int)Math.round(aP.x), (int)Math.round(aP.y), 1, null);
		sleep(300);
		if(ui(() -> aE.getSelectedId()) != aId) {
			uiFire(() -> aE.select(aId));
			sleep(200);
		}
		aSB.append("shape ").append(com.cubaix.TDenlive.shapes.Shape.TYPE_NAMES[Math.max(0, Math.min(com.cubaix.TDenlive.shapes.Shape.TYPE_NAMES.length-1, aS.type))].toLowerCase(java.util.Locale.ROOT));
		if(aS.isText() && aS.text != null) {
			aSB.append(" \"").append(aS.text.replace("\n", " ")).append("\"");
		}
		aSB.append(" selected");
		if(aHasPlace) {
			double aX = framePart(aStep, "x", aM[0]), aY = framePart(aStep, "y", aM[1]);
			com.cubaix.TDenlive.shapes.Shape aCur = ui(() -> com.cubaix.TDenlive.shapes.Shape.findById(aE.getSource().getDisplayedShapes(), aId));
			moveShapeTo(aMon.canvas, aE, aCur != null ? aCur : aS, aX, aY);
			aSB.append(String.format(java.util.Locale.ROOT, ", dragged: its middle at x %.2f y %.2f of the frame", aX, aY));
		}
		shapeStyle(aGui.panel, aS, aStep, aSB, "the shape");
		//The key of that time, read back
		boolean aKey = ui(() -> {
			int aK = aSh.getPrevKeyGT(aTime);
			return aK >= 0 && aSh.isKeyAt(aK, aTime);
		});
		com.cubaix.TDenlive.shapes.Shape aAfter = ui(() -> com.cubaix.TDenlive.shapes.Shape.findById(aE.getSource().getShapes(), aId));
		if(aAfter != null) {
			double[] aC = centerOf(aAfter);
			aSB.append(String.format(java.util.Locale.ROOT, "; NOW at that time its middle is at x %.2f y %.2f, depth %.1f %%", aC[0], aC[1], aAfter.depth*100));
		}
		aSB.append(aKey ? "; KEY SET at that time (the shape moves from the key before to this one)" : "; no key at that time (look)");
		touchedProcessor = aSh;
		return aSB.toString();
	}

	String undoRedo(Map<String,Object> aStep,boolean aUndo) throws Exception {
		int aCount = aStep.get("count") != null ? (int)Math.round(num(aStep, "count")) : 1;
		aCount = Math.max(1, Math.min(10, aCount));
		History aH = tde.gui.history;
		List<String> aDone = new ArrayList<String>();
		for(int i = 0;i < aCount;i++) {
			Object[] aB = ui(() -> {
				CLabel aL = aUndo ? aH.undoButton : aH.redoButton;
				boolean aCan = aUndo ? aH.canUndo() : aH.canRedo();
				return aL == null || aL.isDisposed() || !aCan ? null : new Object[] {aL, aL.getToolTipText()};
			});
			if(aB == null) {
				break;
			}
			clickControl((CLabel)aB[0], false);
			sleep(500);
			String aTip = aB[1] == null ? "" : aB[1].toString().replaceAll("\\s+", " ").trim();
			aDone.add(aTip.isEmpty() ? "a change" : "\""+aTip+"\"");
		}
		if(aDone.isEmpty()) {
			throw new StepException("nothing to "+(aUndo ? "undo" : "redo"));
		}
		return (aUndo ? "undone " : "redone ")+aDone.size()+" change(s): "+String.join("; ", aDone)
				+" (look, or measure / capture, to see the state now)";
	}

	/**
	 * The time cursor moved as the user does, without typing a clock: "at" = start / end (of the clip: the buttons
	 * ClipStart / ClipEnd below the monitor, its last image; of the montage: MontageStart / MontageEnd), middle, or a
	 * percentage ("25%", or "percent"): a click on the ruler of the monitor at that place. Of the clip when "clip" is
	 * given (selected first) or "of=clip", else of the montage ("of=montage")
	 */
	String goTo(Map<String,Object> aStep) throws Exception {
		String aClipName = str(aStep, "clip");
		if(aClipName != null && !aClipName.isEmpty()) {
			Map<String,Object> aSel = new HashMap<String,Object>();
			aSel.put("name", aClipName);
			selectClip(aSel);
			sleep(300);
		}
		String aOf = str(aStep, "of");
		boolean aClip = aOf != null ? aOf.toLowerCase().startsWith("c") : aClipName != null && !aClipName.isEmpty();
		if(aClip && ui(() -> tde.selected.clips.isEmpty())) {
			throw new StepException("no clip selected: give clip=<name of its media>");
		}
		String aAt = str(aStep, "at");
		if(aAt == null || aAt.isEmpty()) {
			aAt = aStep.get("percent") != null ? str(aStep, "percent")+"%" : "start";
		}
		String aA = aAt.trim().toLowerCase();
		if(aA.startsWith("s") || aA.startsWith("d")) {
			clickKey(aClip ? "ClipStart" : "MontageStart");
		}
		else if(aA.startsWith("e") || aA.startsWith("f")) {
			clickKey(aClip ? "ClipEnd" : "MontageEnd");
		}
		else {
			double aP;
			if(aA.startsWith("m")) {
				aP = 50;
			}
			else {
				try {
					aP = Double.parseDouble(aA.replace("%", "").trim());
				}
				catch(NumberFormatException e) {
					throw new StepException("\"at\": start, end, middle or a percentage (25%)");
				}
			}
			final double aPart = Math.max(0, Math.min(100, aP))/100;
			MonitorRulerGUI aRuler = tde.gui.monitorRulerGUI;
			int[] aX = ui(() -> {
				long aDur = tde.timeLineStack.getMaxTimePosMS();
				long aT;
				if(aClip) {
					Clip aC = tde.selected.clips.lastElement();
					aT = aC.getStartTimeMS()+Math.round(aPart*Math.max(0, aC.getDurationMS()-1));
				}
				else {
					aT = Math.round(aPart*Math.max(0, aDur-1));
				}
				Rectangle aCA = aRuler.canvas.getClientArea();
				if(aDur <= 0 || aCA.width <= 2*MonitorRulerGUI.MARGIN) {
					return null;
				}
				return new int[] {MonitorRulerGUI.MARGIN+(int)Math.round(aT*(aCA.width-2.0*MonitorRulerGUI.MARGIN)/aDur), aCA.height/2};
			});
			if(aX == null) {
				throw new StepException("the ruler of the monitor is not shown (or the montage is empty)");
			}
			if(ui(() -> tde.gui.monitorGUI.getMedia() != tde.timeLineStack)) {
				//The ruler shows the montage only when the monitor shows it
				uiFire(() -> tde.gui.monitorGUI.setMedia(tde.timeLineStack));
				sleep(200);
			}
			clickAt(aRuler.canvas, aX[0], aX[1], 1, null);
		}
		sleep(300);
		long aNow = ui(() -> tde.timeLineStack.getRequestedTimePosMS());
		return "time cursor at "+com.cubaix.TDenlive.utils.StringUtils.time2Clock(aNow)
				+String.format(java.util.Locale.ROOT, " (%.2f s)", aNow/1000.0);
	}

	//Help keys of the clip panel (TimeController): it is opened by its title when it is closed
	static final java.util.Set<String> CLIP_PANEL_KEYS = java.util.Set.of("ClipStartTime", "ClipShift", "ClipDuration",
			"ClipEndTime", "ClipFadeIn", "ClipFadeOut", "TrashClip", "CutAtPos", "MoveClipUp", "MoveClipDown", "DuplicateClipUp",
			"ClipSoundOn", "ClipToNewMontage", "UnlinkTwins", "HlgPeak");

	/** The clip panel of the selected clip opened by a click on its title when it is closed; false if none */
	boolean openClipPanel() throws Exception {
		CLabel aTitle = ui(() -> {
			if(tde.selected.clips.isEmpty()) {
				return null;
			}
			for(Shell aS : windows()) {
				for(Composite aC : controlsOf(aS, Composite.class)) {
					Object aP = aC.getData(ProcessorsGUI.PROC_BOX);
					if(aP instanceof com.cubaix.TDenlive.processors.TimeController && aC.getData() == null) {
						for(CLabel aL : controlsOf(aC, CLabel.class)) {
							if(aL.getData() == aP) {
								return aL;
							}
						}
					}
				}
			}
			return null;
		});
		if(aTitle == null) {
			return false;
		}
		clickControl(aTitle, false);
		sleep(500);
		return true;
	}

	/**
	 * A clip deleted as the user does it: selected alone (clip=<media>, line=V1...), then the key Delete over the time
	 * lines; says which clip was deleted
	 */
	String deleteClip(Map<String,Object> aStep) throws Exception {
		if(str(aStep, "clip") == null && str(aStep, "name") == null) {
			throw new StepException("\"clip\" missing: the media of the clip to delete (and line=V1...)");
		}
		selectClip(aStep);
		sleep(300);
		String aWhat = ui(() -> {
			if(tde.selected.clips.size() != 1) {
				return null;
			}
			Clip aC = tde.selected.clips.lastElement();
			return "\""+(aC.getMedia() == null ? "?" : aC.getMedia().displayName())+"\""+String.format(java.util.Locale.ROOT,
					" (%.2f s to %.2f s)", aC.getStartTimeMS()/1000.0, (aC.getStartTimeMS()+aC.getDurationMS())/1000.0);
		});
		if(aWhat == null) {
			throw new StepException("the clip could not be selected alone");
		}
		Map<String,Object> aKey = new HashMap<String,Object>();
		aKey.put("do", "key");
		aKey.put("key", "Delete");
		aKey.put("on", "timelines");
		key(aKey);
		return "deleted the clip "+aWhat+" (selected, then the key Delete over the time lines)";
	}

	/** The time cursor at aT (montage), typed into the clock as the user does */
	void goToTime(long aT) throws Exception {
		if(ui(() -> tde.timeLineStack.getRequestedTimePosMS()) == aT) {
			return;
		}
		Map<String,Object> aSet = new HashMap<String,Object>();
		aSet.put("seconds", ""+aT/1000.0);
		setTime(aSet);
		sleep(400);
	}

	/** The panel of the processor "3D objects": opened by its title when closed, scrolled into view */
	/**
	 * The panel of the processor aName (its class, as add_processor names it) of the selected clip opened by a click on its
	 * title, as the user does, when it is closed
	 * @return true when a panel was opened
	 */
	//The processor whose panel the last set_value opened (openProcessorPanel()), null: none
	String panelOpened = null;

	boolean openProcessorPanel(String aName) throws StepException {
		try {
			CLabel aTitle = ui(() -> {
				for(Shell aS : windows()) {
					for(Composite aC : controlsOf(aS, Composite.class)) {
						Object aP = aC.getData(ProcessorsGUI.PROC_BOX);
						if(aP != null && !aC.isDisposed() && aC.getData() == null && aP.getClass().getSimpleName().equalsIgnoreCase(aName)) {
							for(CLabel aL : controlsOf(aC, CLabel.class)) {
								if(aL.getData() == aP) {
									return aL;
								}
							}
						}
					}
				}
				return null;
			});
			if(aTitle == null) {
				return false;
			}
			clickControl(aTitle, false);
			sleep(500);
			panelOpened = aName;
			return true;
		}
		catch(StepException e) {
			throw e;
		}
		catch(Exception e) {
			throw new StepException(e.getMessage());
		}
	}

	com.cubaix.TDenlive.GUI.processors.Objects3DGUI openObjects3D(com.cubaix.TDenlive.processors.Objects3D aOb) throws Exception {
		Composite aBox = ui(() -> {
			for(Shell aS : windows()) {
				for(Composite aC : controlsOf(aS, Composite.class)) {
					if(aC.getData(ProcessorsGUI.PROC_BOX) == aOb && !aC.isDisposed()) {
						return aC;
					}
				}
			}
			return null;
		});
		if(aBox == null) {
			throw new StepException("the panel of the processor \"3D objects\" of the clip is not shown");
		}
		if(ui(() -> !(aBox.getData() instanceof com.cubaix.TDenlive.GUI.processors.Objects3DGUI))) {
			CLabel aTitle = ui(() -> {
				for(CLabel aL : controlsOf(aBox, CLabel.class)) {
					if(aL.getData() == aOb) {
						return aL;
					}
				}
				return null;
			});
			if(aTitle == null) {
				throw new StepException("no title for the processor \"3D objects\"");
			}
			clickControl(aTitle, false);
			sleep(500);
		}
		com.cubaix.TDenlive.GUI.processors.Objects3DGUI aG = waitFor(() -> aBox.isDisposed() ? null
				: aBox.getData() instanceof com.cubaix.TDenlive.GUI.processors.Objects3DGUI
				? (com.cubaix.TDenlive.GUI.processors.Objects3DGUI)aBox.getData() : null, 3000);
		if(aG == null) {
			throw new StepException("the panel of the processor \"3D objects\" did not open");
		}
		return aG;
	}

	/**
	 * "rotate" (degrees) over the whole clip around "axis" (x, y = vertical, default, z): keys at the start, at the end
	 * and between them every 90 degrees at most (the rotations of the keys are interpolated by the shortest way:
	 * 360 degrees in one step would not turn), each one added by the "+" of the K row, the Rotation field of each
	 * object at the root typed there (its rotation in the model of the media + the part of the turn)
	 */
	String rotate3DClip(Map<String,Object> aStep,com.cubaix.TDenlive.processors.Objects3D aOb,com.cubaix.TDenlive.GUI.processors.Objects3DGUI aG) throws Exception {
		double aDeg = num(aStep, "rotate");
		String aAx = str(aStep, "axis");
		int aC = aAx == null ? 1 : aAx.trim().toLowerCase().startsWith("x") ? 0 : aAx.trim().toLowerCase().startsWith("z") ? 2 : 1;
		int aN = Math.max(1, (int)Math.ceil(Math.abs(aDeg)/90.0-1e-9));
		List<Integer> aRoots = ui(() -> {
			List<Integer> aL = new ArrayList<Integer>();
			if(aG.model != null) {
				for(com.cubaix.TDenlive.model3d.Object3D aO : aG.model.objects) {
					if(aO.parent < 0) {
						aL.add(aO.id);
					}
				}
			}
			return aL;
		});
		if(aRoots.isEmpty()) {
			throw new StepException("the 3D model of the clip has no object");
		}
		com.cubaix.TDenlive.model3d.Model3D aBase = ui(() -> aOb.getBaseModel());
		for(int i = 0;i <= aN;i++) {
			Map<String,Object> aGo = new HashMap<String,Object>();
			aGo.put("at", i == 0 ? "start" : i == aN ? "end" : Math.round(100.0*i/aN)+"%");
			aGo.put("of", "clip");
			goTo(aGo);
			addKeyHere(aG);
			for(Integer aId : aRoots) {
				pointTo(aG.tree);
				press();
				uiFire(() -> {
					aG.view.selection.clear();
					aG.view.selection.add(aId);
					aG.refreshPanel();
					aG.view.redraw();
				});
				sleep(300);
				com.cubaix.TDenlive.model3d.Object3D aBO = aBase == null ? null : aBase.findById(aId);
				double aR0 = aBO == null ? 0 : aC == 0 ? aBO.rx : aC == 1 ? aBO.ry : aBO.rz;
				double aV = aR0+aDeg*i/aN;
				//The field holds -360..360: the same angle brought back into it
				while(aV > 360) {
					aV -= 360;
				}
				while(aV < -360) {
					aV += 360;
				}
				typeInto(aG.spinners[1][aC], String.format(java.util.Locale.ROOT, "%.1f", aV), false);
				sleep(150);
			}
		}
		return String.format(java.util.Locale.ROOT, " %s %.0f degrees around the %s axis over the whole clip: %d keys (start, end and every %.0f degrees), the Rotation of the %d object(s) at the root typed in each;",
				aDeg >= 0 ? "turned" : "turned back", Math.abs(aDeg), aC == 0 ? "X" : aC == 1 ? "vertical Y" : "Z", aN+1, Math.abs(aDeg)/aN, aRoots.size());
	}

	/** A key at the time cursor by the "+" of the K row, when there is none there */
	String addKeyHere(com.cubaix.TDenlive.GUI.processors.Objects3DGUI aG) throws Exception {
		Label aAdd = ui(() -> aG.lkf.isAddMode() ? aG.lkf.addDeleteButton() : null);
		if(aAdd == null) {
			return " a key was already there;";
		}
		clickControl(aAdd, false);
		sleep(300);
		return " a key added there;";
	}

	/** The camera brought nearer (aPart > 0) by the view of the panel, the screen plane kept */
	String dolly(com.cubaix.TDenlive.GUI.processors.Objects3DGUI aG,double aPart) throws Exception {
		return dolly(aG, aPart, null);
	}

	/** aRef not null: absolute, the camera of aRef (the start of the clip) brought nearer by aPart */
	String dolly(com.cubaix.TDenlive.GUI.processors.Objects3DGUI aG,double aPart,com.cubaix.TDenlive.model3d.Model3D aRef) throws Exception {
		pointTo(aG.view.canvas);
		uiFire(() -> aG.dolly(aPart, aRef));
		sleep(400);
		String aFrom = aRef != null ? " than at the start of the clip" : " (from where it was)";
		return aPart > 0 ? " the objects "+Math.round(aPart*100)+" % of the distance of the camera nearer"+aFrom
				+" (toward the viewer, out of the screen);" : aPart < 0 ? " the objects "+Math.round(-aPart*100)
				+" % of the distance of the camera farther"+aFrom+" (behind the screen);" : " the objects at their distance of the start of the clip;";
	}

	/** Each object at the root selected in the tree of the panel, its Scale fields x aF */
	String scaleRoots(com.cubaix.TDenlive.GUI.processors.Objects3DGUI aG,double aF) throws Exception {
		return scaleRoots(aG, aF, null);
	}

	/** aRef not null: absolute, the scale of each object in aRef (the start of the clip) x aF; else the scale of now x aF */
	String scaleRoots(com.cubaix.TDenlive.GUI.processors.Objects3DGUI aG,double aF,com.cubaix.TDenlive.model3d.Model3D aRef) throws Exception {
		List<Integer> aRoots = ui(() -> {
			List<Integer> aL = new ArrayList<Integer>();
			if(aG.model != null) {
				for(com.cubaix.TDenlive.model3d.Object3D aO : aG.model.objects) {
					if(aO.parent < 0) {
						aL.add(aO.id);
					}
				}
			}
			return aL;
		});
		if(aRoots.isEmpty()) {
			throw new StepException("the 3D model of the clip has no object");
		}
		for(Integer aId : aRoots) {
			pointTo(aG.tree);
			press();
			uiFire(() -> {
				aG.view.selection.clear();
				aG.view.selection.add(aId);
				aG.refreshPanel();
				aG.view.redraw();
			});
			sleep(300);
			com.cubaix.TDenlive.model3d.Object3D aRO = aRef == null ? null : aRef.findById(aId);
			for(int c = 0;c < 3;c++) {
				Spinner aSp = aG.spinners[2][c];
				final int aC = c;
				double aCur = aRO != null ? (aC == 0 ? aRO.sx : aC == 1 ? aRO.sy : aRO.sz) : ui(() -> Model3DGUI.spinnerValue(aSp, 2));
				typeInto(aSp, String.format(java.util.Locale.ROOT, "%.2f", Math.max(0.01, aCur*aF)), false);
				sleep(150);
			}
		}
		return " the "+aRoots.size()+" object(s) at the root at x"+String.format(java.util.Locale.ROOT, "%.3f", aF)
				+(aRef != null ? " of their size at the start of the clip" : " of their size of now");
	}

	/**
	 * A 3D model of the media list changed as the user: the pencil of its row opens the modeler, then its auto
	 * rotation ("spin", degrees per second: 360 / the duration of a turn), the objects of "objects" added, Save (its
	 * clips follow)
	 */
	String edit3DModel(Map<String,Object> aStep) throws Exception {
		Media aM = ui(() -> {
			try {
				return findMedia(str(aStep, "name"));
			}
			catch(StepException e) {
				throw new StepRuntime(e.getMessage());
			}
		});
		if(!(aM instanceof com.cubaix.TDenlive.medias.Model3DMedia)) {
			throw new StepException("\""+aM.displayName()+"\" is not a 3D model of the application");
		}
		String aTitle = tde.gui.lngs.get("Model3D.Title");
		Shell aS = ui(() -> findShell(aTitle));
		if(aS == null) {
			mediaRow(aM);
			Rectangle aR = waitFor(() -> tde.mediaList.editRect(aM), 3000);
			if(aR == null) {
				throw new StepException("no edit button (pencil) on the row of \""+aM.displayName()+"\"");
			}
			clickAt(tde.gui.mediaListGUI.canvas, aR.x+aR.width/2, aR.y+aR.height/2, 1, aR);
			aS = waitFor(() -> findShell(aTitle), 5000);
			if(aS == null) {
				throw new StepException("the 3D modeler did not open");
			}
			sleep(400);
		}
		Shell aShell = aS;
		Model3DGUI aG = (Model3DGUI)ui(() -> aShell.getData(Model3DGUI.ASSISTANT_KEY));
		if(aG == null) {
			throw new StepException("the window \""+aTitle+"\" is not the 3D modeler");
		}
		StringBuilder aSB = new StringBuilder("in the 3D modeler of \""+aM.displayName()+"\":");
		fillModel(aG, aStep, aSB);
		Button aSave = ui(() -> buttonOf(aShell, tde.gui.lngs.get("Model3D.Save")));
		if(aSave == null) {
			throw new StepException("no Save button in the modeler");
		}
		clickControl(aSave, false);
		waitFor(() -> aShell.isDisposed() || !aShell.isVisible() ? Boolean.TRUE : null, 5000);
		return aSB.append(" saved (its clips follow)").toString();
	}

	/** The objects of aStep added in the modeler, grouped, and its auto rotation ("spin") */
	@SuppressWarnings("unchecked")
	void fillModel(Model3DGUI aG,Map<String,Object> aStep,StringBuilder aSB) throws Exception {
		//The texture of objects already there ("target": the name of an object as in the tree, else all of them)
		String aRetex = str(aStep, "texture");
		if(aRetex != null && !aRetex.isEmpty()) {
			String aTarget = str(aStep, "target");
			String aTL0 = aTarget == null ? "" : aTarget.trim().toLowerCase();
			//The parts of the model: a texture for the whole model only when asked so (target=all), else the part
			//named by the user
			List<String> aParts = ui(() -> {
				List<String> aL = new ArrayList<String>();
				for(com.cubaix.TDenlive.model3d.Object3D aO : aG.model.objects) {
					if(aO.type != com.cubaix.TDenlive.model3d.Object3D.GROUP) {
						aL.add("\""+Model3DGUI.nodeLabel(tde, aG.model, aO)+"\" (texture "+aO.texture+")");
					}
				}
				return aL;
			});
			if(aTL0.isEmpty() && aParts.size() > 1) {
				throw new StepException("the model has "+aParts.size()+" objects: "+String.join(", ", aParts)
						+". Change only the part the user names: target=<its name> (a board, a plate, a box = the cube; "
						+"the letters = the text), one step per part; target=all only when the user asks for the whole model");
			}
			String aTL = aTL0.equals("all") || aTL0.equals("tout") ? "" : aTL0;
			List<Integer> aTIds = ui(() -> {
				List<Integer> aL = new ArrayList<Integer>();
				for(com.cubaix.TDenlive.model3d.Object3D aO : aG.model.objects) {
					if(aO.type == com.cubaix.TDenlive.model3d.Object3D.GROUP) {
						continue;
					}
					String aLabel = Model3DGUI.nodeLabel(tde, aG.model, aO).toLowerCase();
					if(aTL.isEmpty() || aLabel.contains(aTL) || (aO.name != null && aO.name.toLowerCase().contains(aTL))) {
						aL.add(aO.id);
					}
				}
				return aL;
			});
			if(aTIds.isEmpty()) {
				throw new StepException("no object \""+aTarget+"\" in the model; its objects: "+String.join(", ", aParts));
			}
			int aN = 0;
			for(Integer aId : aTIds) {
				pointTo(aG.objTree);
				press();
				uiFire(() -> {
					aG.view.selection.clear();
					aG.view.selection.add(aId);
					aG.refreshPanel();
					aG.view.redraw();
				});
				sleep(300);
				aSB.append(" object ").append(aId).append(": texture ").append(applyModelTexture(aG, aRetex, ++aN)).append(";");
			}
		}
		Object aObjsO = aStep.get("objects");
		if(!(aObjsO instanceof List)) {
			aObjsO = new ArrayList<Object>();
		}
		//The basic shapes shown under "Add a shape"
		if(!((List<Object>)aObjsO).isEmpty() && ui(() -> aG.addKindCombo.getSelectionIndex()) != 0) {
			pointTo(aG.addKindCombo);
			press();
			uiFire(() -> {
				aG.addKindCombo.select(0);
				aG.addKindCombo.notifyListeners(SWT.Selection, event(aG.addKindCombo, 0));
			});
			sleep(300);
		}
		List<Integer> aIds = new ArrayList<Integer>();
		int aK = 0;
		for(Object aOO : (List<Object>)aObjsO) {
			checkStop();
			if(!(aOO instanceof Map)) {
				continue;
			}
			Map<String,Object> aO = (Map<String,Object>)aOO;
			aK++;
			String aShape = str(aO, "shape");
			if(aShape == null) {
				aShape = str(aO, "type");
			}
			if(aShape == null) {
				aShape = aO.get("text") != null ? "text" : "cube";
			}
			int aType = -1;
			String aSL = aShape.trim().toLowerCase();
			String[] aSyn = {"box|board|plank|planche|cube|pavé|block", "sphere|ball|boule", "cylinder|cylindre", "cone|cône",
					"torus|tore|ring", "pyramid|pyramide", "plane|plan|floor|sol", "tube|pipe", "text|texte|letters|word"};
			for(int t = 0;t <= com.cubaix.TDenlive.model3d.Object3D.TEXT && aType < 0;t++) {
				String aLoc = tde.gui.lngs.get("Model3D."+com.cubaix.TDenlive.model3d.Object3D.TYPE_NAMES[t]).toLowerCase();
				if(aSL.equals(com.cubaix.TDenlive.model3d.Object3D.TYPE_NAMES[t].toLowerCase()) || aSL.equals(aLoc)
						|| aSL.matches(aSyn[t])) {
					aType = t;
				}
			}
			if(aType < 0) {
				throw new StepException("object "+aK+": unknown shape \""+aShape+"\" (cube, sphere, cylinder, cone, torus, "
						+"pyramid, plane, tube, text)");
			}
			String aBText = tde.gui.lngs.get("Model3D."+com.cubaix.TDenlive.model3d.Object3D.TYPE_NAMES[aType]);
			Button aB = ui(() -> buttonOf(aG.addPrimitives, aBText));
			if(aB == null) {
				throw new StepException("no button \""+aBText+"\" under \"Add a shape\"");
			}
			int aCount = ui(() -> aG.model.objects.size());
			clickControl(aB, false);
			Integer aId = waitFor(() -> aG.model.objects.size() > aCount ? aG.model.objects.lastElement().id : null, 3000);
			if(aId == null) {
				throw new StepException("object "+aK+": the shape \""+aBText+"\" was not added");
			}
			aIds.add(aId);
			aSB.append(" ").append(aBText);
			sleep(250);
			String aText = str(aO, "text");
			if(aType == com.cubaix.TDenlive.model3d.Object3D.TEXT && aText != null && !aText.isEmpty()) {
				typeInto(aG.textText, aText, false);
				aSB.append(" \"").append(aText).append("\"");
				sleep(800);
			}
			Object aThick = aO.get("thickness") != null ? aO.get("thickness") : aO.get("extrusion");
			if(aType == com.cubaix.TDenlive.model3d.Object3D.TEXT && aThick != null) {
				typeInto(aG.extrusionSpinner, String.valueOf(aThick), false);
				sleep(300);
			}
			String[] aRows = {"position", "rotation", "size"};
			for(int r = 0;r < 3;r++) {
				Object aV = aO.get(aRows[r]);
				if(aV == null && r == 2) {
					aV = aO.get("scale");
				}
				double[] aT;
				try {
					aT = triple(aV);
				}
				catch(NumberFormatException e) {
					throw new StepException("object "+aK+": \""+aRows[r]+"\" is not [x, y, z]");
				}
				if(aT == null) {
					continue;
				}
				for(int c = 0;c < 3;c++) {
					Spinner aSp = aG.spinners[r][c];
					int aRow = r;
					double aCur = ui(() -> Model3DGUI.spinnerValue(aSp, aRow));
					if(Math.abs(aCur-aT[c]) > 1e-6) {
						typeInto(aSp, String.valueOf(aT[c]), false);
						sleep(150);
					}
				}
				aSB.append(", ").append(aRows[r]).append(" ").append(java.util.Arrays.toString(aT));
			}
			if(aO.get("color") != null) {
				int[] aRGB = color(aO);
				java.util.Set<Shell> aBefore = ui(this::windows);
				clickControl(aG.colorButton, false);
				Shell aCS = newWindow(aBefore, 3000);
				if(aCS == null) {
					throw new StepException("object "+aK+": the color window did not open");
				}
				sleep(300);
				Text aHex = ui(() -> controlsOf(aCS, Text.class).isEmpty() ? null : controlsOf(aCS, Text.class).get(0));
				Button aOk = ui(() -> buttonOf(aCS, AppDialog.lng("OK", "OK")));
				if(aHex == null || aOk == null) {
					throw new StepException("object "+aK+": the color window is not the expected one");
				}
				typeInto(aHex, String.format("#%02X%02X%02X", aRGB[0], aRGB[1], aRGB[2]), false);
				sleep(200);
				clickControl(aOk, false);
				aSB.append(", color ").append(str(aO, "color"));
				sleep(300);
			}
			String aTex = str(aO, "texture");
			if(aTex != null && !aTex.isEmpty()) {
				aSB.append(", texture ").append(applyModelTexture(aG, aTex, aK));
			}
			aSB.append(";");
		}
		boolean aGroup = aIds.size() > 1 && !"false".equalsIgnoreCase(String.valueOf(aStep.get("group")));
		if(aGroup) {
			//All the objects made selected in the tree (Cmd / Ctrl + click), then "Group"
			pointTo(aG.objTree);
			press();
			uiFire(() -> {
				aG.view.selection.clear();
				aG.view.selection.addAll(aIds);
				aG.refreshPanel();
				aG.view.redraw();
			});
			sleep(300);
			clickControl(aG.groupButton, false);
			sleep(400);
			aSB.append(" the ").append(aIds.size()).append(" objects grouped;");
		}
		if(aStep.get("scale") != null) {
			//Each object at the root (a group: the whole group) selected in the tree, its Scale fields x the factor
			double aF = num(aStep, "scale");
			if(aF <= 0) {
				throw new StepException("scale is a factor above 0 (0.5 = half size)");
			}
			List<Integer> aRoots = ui(() -> {
				List<Integer> aL = new ArrayList<Integer>();
				for(com.cubaix.TDenlive.model3d.Object3D aO : aG.model.objects) {
					if(aO.parent < 0) {
						aL.add(aO.id);
					}
				}
				return aL;
			});
			for(Integer aId : aRoots) {
				pointTo(aG.objTree);
				press();
				uiFire(() -> {
					aG.view.selection.clear();
					aG.view.selection.add(aId);
					aG.refreshPanel();
					aG.view.redraw();
				});
				sleep(300);
				for(int c = 0;c < 3;c++) {
					Spinner aSp = aG.spinners[2][c];
					double aCur = ui(() -> Model3DGUI.spinnerValue(aSp, 2));
					typeInto(aSp, String.format(java.util.Locale.ROOT, "%.2f", Math.max(0.01, aCur*aF)), false);
					sleep(150);
				}
			}
			aSB.append(" the objects scaled x").append(aF).append(";");
		}
		if(bool(aStep, "frame", false)) {
			//Nothing selected: "Frame (F)" frames the whole model in the image (the camera of the model)
			uiFire(() -> {
				aG.view.selection.clear();
				aG.refreshPanel();
				aG.view.redraw();
			});
			Button aFr = ui(() -> buttonOf(aG.shell, tde.gui.lngs.get("Model3D.Frame")));
			if(aFr == null) {
				throw new StepException("no button \"Frame\" in the modeler");
			}
			clickControl(aFr, false);
			sleep(400);
			aSB.append(" the whole model framed in the image (Frame);");
		}
		if(aStep.get("width") != null) {
			//"Frame (F)", then the camera brought nearer / farther (as the wheel of the view) until the model takes
			//that part of the width of the image
			double aW = num(aStep, "width");
			if(aW > 1.5) {
				//Given in percent
				aW /= 100;
			}
			double aFrac = Math.max(0.05, Math.min(1, aW));
			uiFire(() -> {
				aG.view.selection.clear();
				aG.refreshPanel();
				aG.view.redraw();
			});
			Button aFr = ui(() -> buttonOf(aG.shell, tde.gui.lngs.get("Model3D.Frame")));
			if(aFr != null) {
				clickControl(aFr, false);
				sleep(300);
			}
			pointTo(aG.view.canvas);
			uiFire(() -> aG.view.fitWidth(aFrac));
			sleep(400);
			aSB.append(" the model takes ").append(Math.round(aFrac*100)).append(" % of the width of the image;");
		}
		if(aStep.get("spin") != null) {
			int aSpin = (int)Math.round(Math.max(-360, Math.min(360, num(aStep, "spin"))));
			typeInto(aG.spinSpinner, ""+aSpin, false);
			sleep(300);
			aSB.append(" auto rotation ").append(aSpin).append(" degrees per second (a turn in ")
				.append(aSpin == 0 ? "never" : String.format(java.util.Locale.ROOT, "%.1f s", 360.0/Math.abs(aSpin))).append(");");
		}
	}

	/**
	 * The texture aTex on the selected object of the modeler as the user: "Texture...", the "Modify..." of the first
	 * row, the texture clicked in the library, "All the faces" when asked, "Apply"
	 */
	String applyModelTexture(Model3DGUI aG,String aTex,int aK) throws Exception {
		java.util.Set<Shell> aBefore = ui(this::windows);
		clickControl(aG.textureButton, false);
		Shell aTS = newWindow(aBefore, 4000);
		if(aTS == null) {
			throw new StepException("object "+aK+": the texture window did not open");
		}
		sleep(400);
		Button aModify = ui(() -> buttonOf(aTS, tde.gui.lngs.get("Texture3D.Modify")));
		Button aApply = ui(() -> buttonOf(aTS, tde.gui.lngs.get("Texture3D.Apply")));
		if(aModify == null || aApply == null) {
			throw new StepException("object "+aK+": the texture window is not the expected one");
		}
		java.util.Set<Shell> aBefore2 = ui(this::windows);
		clickControl(aModify, false);
		Shell aLS = newWindow(aBefore2, 4000);
		if(aLS == null) {
			throw new StepException("object "+aK+": the texture library did not open");
		}
		sleep(400);
		Canvas aCv = ui(() -> {
			for(Canvas aC : controlsOf(aLS, Canvas.class)) {
				if(aC.getData(TextureLibrary.ASSISTANT_KEY) != null) {
					return aC;
				}
			}
			return null;
		});
		if(aCv == null) {
			throw new StepException("object "+aK+": no texture library in the window");
		}
		TextureLibrary aLib = (TextureLibrary)ui(() -> aCv.getData(TextureLibrary.ASSISTANT_KEY));
		//An image or a video of the media list (its name): "From the library...", its row, OK
		Media aMed = ui(() -> {
			for(Media aM : TextureLibrary.libraryMedias(tde)) {
				String aN = aM.displayName();
				if(aN != null && (aN.equalsIgnoreCase(aTex.trim()) || aM.fileName != null && aM.fileName.equalsIgnoreCase(aTex.trim()))) {
					return aM;
				}
			}
			return null;
		});
		Button aFromLib = aMed == null ? null : ui(() -> buttonOf(aLS, tde.gui.lngs.get("Texture3D.FromLibrary")));
		if(aFromLib != null) {
			java.util.Set<Shell> aBeforeM = ui(this::windows);
			java.util.Set<Shell> aBeforeQ = ui(this::windows);
			clickControl(aFromLib, false);
			Shell aMS = newWindow(aBeforeM, 4000);
			if(aMS == null) {
				throw new StepException("object "+aK+": the medias of the library were not listed");
			}
			sleep(400);
			Object[] aRow = ui(() -> {
				for(Table aT : controlsOf(aMS, Table.class)) {
					for(TableItem aI : aT.getItems()) {
						if(aI.getData() == aMed) {
							return new Object[] {aT, aI};
						}
					}
				}
				return null;
			});
			if(aRow == null) {
				throw new StepException("object "+aK+": the media "+aMed.displayName()+" is not among the medias a texture may be");
			}
			clickRow((Table)aRow[0], (TableItem)aRow[1], false);
			sleep(300);
			Button aOk = ui(() -> buttonOf(aMS, tde.gui.lngs.get("AI.Ok")));
			if(aOk != null) {
				clickControl(aOk, false);
			}
			sleep(600);
			aBeforeQ.add(aMS);
			Shell aQ = newWindow(aBeforeQ, 1500);
			if(aQ != null && aQ != aLS && !aQ.isDisposed()) {
				Button aAll = ui(() -> buttonOf(aQ, tde.gui.lngs.get("Texture3D.ApplyAllFaces")));
				if(aAll != null) {
					clickControl(aAll, false);
					sleep(300);
				}
			}
			clickControl(aApply, false);
			sleep(400);
			return aMed.displayName();
		}
		String aName = ui(() -> textureName(aLib, aTex));
		if(aName == null) {
			Button aCancel = ui(() -> buttonOf(aLS, tde.gui.lngs.get("ColorBck.Cancel")));
			if(aCancel != null) {
				clickControl(aCancel, false);
			}
			Button aCancel2 = ui(() -> buttonOf(aTS, tde.gui.lngs.get("ColorBck.Cancel")));
			if(aCancel2 != null) {
				clickControl(aCancel2, false);
			}
			throw new StepException("object "+aK+": no texture \""+aTex+"\" in the library (names: "
					+String.join(", ", ui(() -> aLib.allLabels())).replaceAll("(.{1500}).*", "$1…")+")");
		}
		java.util.Set<Shell> aBefore3 = ui(this::windows);
		selectTexture(aCv, aName);
		sleep(500);
		//"All the faces?" for a shape of several faces
		Shell aQ = newWindow(aBefore3, 1500);
		if(aQ != null && aQ != aLS) {
			Button aAll = ui(() -> buttonOf(aQ, tde.gui.lngs.get("Texture3D.ApplyAllFaces")));
			if(aAll != null) {
				clickControl(aAll, false);
				sleep(300);
			}
		}
		clickControl(aApply, false);
		sleep(400);
		return aName;
	}

	//The decisions taken by default since the start of the request (answers to questions of the application): said to the user
	//at its end, so that he can correct them afterwards
	final List<String> decisions = new ArrayList<String>();
	//The step asks for the other answer of the questions that have a default (add_media copy=no: the file stays where it is)
	public volatile boolean preferOther = false;

	/** A decision the executor took where the task left a choice open */
	public synchronized void addDecision(String aWhat) {
		if(aWhat != null && !aWhat.isBlank() && !decisions.contains(aWhat.trim())) {
			decisions.add(aWhat.trim());
		}
	}

	/** The decisions taken by default since the last call (the list emptied) */
	public synchronized List<String> takeDecisions() {
		List<String> aL = new ArrayList<String>(decisions);
		decisions.clear();
		return aL;
	}

	/**
	 * The questions of the application that have a default answer in automatic mode (AppMessageBox.setAssistantDefault()),
	 * answered by clicking that button, as the user would; what was decided (English): a question for the user
	 * (AppDialog.FOR_USER) is never answered. The assistant acts alone: it stops only when a choice has no default.
	 */
	public List<String> answerDefaults() throws Exception {
		List<String> aDone = new ArrayList<String>();
		for(int k = 0;k < 3;k++) {
			Object[] aF = ui(() -> {
				for(Shell aS : windows()) {
					if(aS.isVisible() && aS.getData(AppMessageBox.ASSISTANT_DEFAULT) != null && aS.getData(AppDialog.FOR_USER) == null) {
						return (Object[])aS.getData(AppMessageBox.ASSISTANT_DEFAULT);
					}
				}
				return null;
			});
			if(aF == null) {
				break;
			}
			boolean aOther = preferOther && aF[2] != null;
			Button aB = (Button)(aOther ? aF[2] : aF[0]);
			String aWhat = String.valueOf(aOther ? aF[3] : aF[1]);
			sleep(600);
			clickControl(aB, false);
			sleep(300);
			aDone.add(aWhat);
			synchronized(this) {
				if(!decisions.contains(aWhat)) {
					decisions.add(aWhat);
				}
			}
		}
		return aDone;
	}

	/**
	 * The messages with only OK (information, error) opened by a step: read, and closed by their OK as the user
	 * does; their texts (empty: none)
	 */
	public List<String> closeInfoMessages() throws Exception {
		List<String> aTexts = new ArrayList<String>();
		for(int k = 0;k < 3;k++) {
			Object[] aF = ui(() -> {
				for(Shell aS : windows()) {
					if(aS.isVisible() && aS.getData(AppMessageBox.INFO_ONLY) != null && aS.getData(AppDialog.FOR_USER) == null) {
						return new Object[] {aS, aS.getData(AppMessageBox.INFO_ONLY)};
					}
				}
				return null;
			});
			if(aF == null) {
				break;
			}
			Shell aS = (Shell)aF[0];
			aTexts.add(String.valueOf(aF[1]));
			Button aOk = ui(() -> controlsOf(aS, Button.class).isEmpty() ? null : controlsOf(aS, Button.class).get(0));
			if(aOk == null) {
				break;
			}
			sleep(600);
			clickControl(aOk, false);
			sleep(300);
		}
		return aTexts;
	}

	//The processor added or set by the last steps (add_processor, set_value of one of its sliders): its effect is
	//checked by the assistant after the round (verifyProcessor())
	public volatile com.cubaix.TDenlive.processors.Processor touchedProcessor = null;

	/**
	 * Check of the effect of a processor as the user does it: the monitor copied with the processor active, its
	 * "active" checkbox unchecked, copied again, checked again; the two images side by side (WITHOUT left, WITH right)
	 * into aOut. The time cursor put in the clip first when it is out of it.
	 * @return the description of the image for the model, null when it cannot be checked
	 */
	public String verifyProcessor(com.cubaix.TDenlive.processors.Processor aP,File aOut) throws Exception {
		if(aP == null || !(aP.targetMedia instanceof com.cubaix.TDenlive.medias.Clip)) {
			return null;
		}
		boolean[] aState = ui(() -> new boolean[] {aP.isDeactivable, aP.isActive});
		if(!aState[0] || !aState[1]) {
			return null;
		}
		com.cubaix.TDenlive.medias.Clip aClip = (com.cubaix.TDenlive.medias.Clip)aP.targetMedia;
		long[] aT = ui(() -> new long[] {aClip.getStartTimeMS(), aClip.getStartTimeMS()+aClip.getDurationMS(),
				tde.timeLineStack.getRequestedTimePosMS(), aClip.getFadeInMS(), aClip.getFadeOutMS()});
		//The cursor in the part of the clip shown whole (not in its fades: at the start of a clip faded in, its image is
		//transparent, WITH and WITHOUT the same), else at its middle
		if(aT[2] < aT[0]+aT[3] || aT[2] >= aT[1]-aT[4]) {
			Map<String,Object> aSet = new HashMap<String,Object>();
			aSet.put("seconds", ""+((aT[0]+aT[1])/2)/1000.0);
			setTime(aSet);
			sleep(500);
		}
		Button aCB = ui(() -> {
			for(Shell aS : windows()) {
				for(Button aB : controlsOf(aS, Button.class)) {
					if(aB.getData(ProcessorsGUI.PROC_ACTIVE_KEY) == aP && aB.isVisible()) {
						return aB;
					}
				}
			}
			return null;
		});
		if(aCB == null) {
			return null;
		}
		File aOn = new File(aOut.getParentFile(), "3De_assistant_check_with.png");
		File aOff = new File(aOut.getParentFile(), "3De_assistant_check_without.png");
		boolean aNorm = ScreenCopyGUI.monitorPng(tde, aOn);
		clickControl(aCB, false);
		sleep(600);
		try {
			ScreenCopyGUI.monitorPng(tde, aOff);
		}
		finally {
			Button aCB2 = ui(() -> {
				for(Shell aS : windows()) {
					for(Button aB : controlsOf(aS, Button.class)) {
						if(aB.getData(ProcessorsGUI.PROC_ACTIVE_KEY) == aP && aB.isVisible()) {
							return aB;
						}
					}
				}
				return null;
			});
			if(aCB2 != null && !ui(() -> aCB2.getSelection())) {
				clickControl(aCB2, false);
			}
			else if(!ui(() -> aP.isActive)) {
				ui(() -> {
					aP.isActive = true;
					tde.gui.monitorGUI.redraw();
					return null;
				});
			}
			sleep(400);
		}
		String aName = ui(() -> aP.name != null ? aP.name : aP.getClassName());
		java.awt.image.BufferedImage aA = javax.imageio.ImageIO.read(aOff);
		java.awt.image.BufferedImage aB = javax.imageio.ImageIO.read(aOn);
		if(aA == null || aB == null) {
			return null;
		}
		//Side by side, each at most 800 wide, a title band above
		double aK = Math.min(1, 800.0/Math.max(aA.getWidth(), aB.getWidth()));
		int aW = (int)(aA.getWidth()*aK), aH = (int)(aA.getHeight()*aK), aBand = 34, aGap = 12;
		java.awt.image.BufferedImage aImg = new java.awt.image.BufferedImage(2*aW+aGap, aH+aBand, java.awt.image.BufferedImage.TYPE_INT_RGB);
		java.awt.Graphics2D aG = aImg.createGraphics();
		try {
			aG.setRenderingHint(java.awt.RenderingHints.KEY_INTERPOLATION, java.awt.RenderingHints.VALUE_INTERPOLATION_BILINEAR);
			aG.setRenderingHint(java.awt.RenderingHints.KEY_TEXT_ANTIALIASING, java.awt.RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
			aG.setColor(java.awt.Color.WHITE);
			aG.fillRect(0, 0, aImg.getWidth(), aImg.getHeight());
			aG.drawImage(aA, 0, aBand, aW, aH, null);
			aG.drawImage(aB, aW+aGap, aBand, aW, aH, null);
			aG.setColor(new java.awt.Color(130, 30, 200));
			aG.setFont(new java.awt.Font(java.awt.Font.SANS_SERIF, java.awt.Font.BOLD, 20));
			aG.drawString("WITHOUT "+aName, 8, 24);
			aG.drawString("WITH "+aName, aW+aGap+8, 24);
		}
		finally {
			aG.dispose();
		}
		javax.imageio.ImageIO.write(aImg, "png", aOut);
		aOn.delete();
		aOff.delete();
		return (aNorm ? "[HDR: both images NORMALIZED to SDR by the sigmoid of the HDR compression: compare them with each "
				+"other, not with absolute values] " : "")+"[Check of your result] The image shows the monitor WITHOUT the processor "+aName+" (left) and WITH it "
				+"(right), at the time "+StringUtils.time2Clock(ui(() -> tde.timeLineStack.getRequestedTimePosMS()))
				+" (its active checkbox was unchecked, then checked again). Compare them with the request of the user: "
				+"is the change the one asked (smaller / larger, brighter / darker, more / less, the right place, the "
				+"right amount)? If not (the opposite direction, too weak, too strong), correct the settings now with "
				+"ACTIONS. If yes, ANSWER the user, saying what changed.";
	}

	static boolean isChildOf(Shell aS,Shell aParent) {
		for(org.eclipse.swt.widgets.Composite aP = aS.getParent();aP != null;aP = aP.getParent()) {
			if(aP == aParent) {
				return true;
			}
		}
		return false;
	}

	/**
	 * Color of aStep ("color": a name of the palette of the application (English, or the language of the
	 * interface), #RRGGBB, "r,g,b"; or "r" / "g" / "b"), black by default
	 */
	int[] color(Map<String,Object> aStep) throws StepException {
		if(aStep.get("r") != null || aStep.get("g") != null || aStep.get("b") != null) {
			return new int[] {(int)num(aStep, "r"), (int)num(aStep, "g"), (int)num(aStep, "b")};
		}
		String aC = str(aStep, "color");
		if(aC == null || aC.trim().isEmpty()) {
			return new int[] {0, 0, 0};
		}
		aC = aC.trim();
		java.util.regex.Matcher aM = java.util.regex.Pattern.compile("#?([0-9a-fA-F]{6})").matcher(aC);
		if(aM.matches()) {
			int v = Integer.parseInt(aM.group(1), 16);
			return new int[] {(v>>16)&255, (v>>8)&255, v&255};
		}
		aM = java.util.regex.Pattern.compile("\\(?\\s*(\\d+)\\s*[,; ]\\s*(\\d+)\\s*[,; ]\\s*(\\d+)\\s*\\)?").matcher(aC);
		if(aM.matches()) {
			return new int[] {Integer.parseInt(aM.group(1)), Integer.parseInt(aM.group(2)), Integer.parseInt(aM.group(3))};
		}
		String aL = aC.toLowerCase().replace(" ", "");
		for(String[] aP : AppColorDialog.PALETTE) {
			String aEn = aP[0].toLowerCase().replace(" ", "");
			String aLoc = tde.gui.lngs.get("Dialog.Color_"+aP[0].replace(" ", "")).toLowerCase().replace(" ", "");
			if(aL.equals(aEn) || aL.equals(aLoc)) {
				int v = Integer.parseInt(aP[1], 16);
				return new int[] {(v>>16)&255, (v>>8)&255, v&255};
			}
		}
		throw new StepException("unknown color \""+aC+"\": give #RRGGBB or r,g,b");
	}

	/**
	 * Create a color clip as the user: the palette button of the media list (key AddColor), then in the window "Color
	 * or texture clip" the three values of Color 1 typed (plain color), then Create. Returns the new media.
	 */
	Media createColorClip(Map<String,Object> aStep) throws Exception {
		int[] aRGB = color(aStep);
		int aBefore = ui(() -> tde.mediaList.mediaList.size());
		String aTitle = tde.gui.lngs.get("ColorBck.Title");
		clickKey("AddColor");
		Shell aS = waitFor(() -> findShell(aTitle), 4000);
		if(aS == null) {
			throw new StepException("the window of the color clips did not open");
		}
		sleep(300);
		Object[] aParts = ui(() -> {
			List<Spinner> aSps = controlsOf(aS, Spinner.class);
			Button aCreate = null;
			for(Button aB : controlsOf(aS, Button.class)) {
				if(tde.gui.lngs.get("ColorBck.Create").equals(aB.getText())) {
					aCreate = aB;
				}
			}
			return aSps.size() < 3 || aCreate == null ? null : new Object[] {aSps.get(0), aSps.get(1), aSps.get(2), aCreate};
		});
		if(aParts == null) {
			throw new StepException("the window of the color clips is not the expected one");
		}
		for(int c = 0;c < 3;c++) {
			Spinner aSp = (Spinner)aParts[c];
			int v = Math.max(0, Math.min(255, aRGB[c]));
			if(ui(() -> aSp.getSelection()) != v) {
				typeInto(aSp, ""+v, false);
			}
		}
		sleep(300);
		clickControl((Button)aParts[3], false);
		Media aM = waitFor(() -> tde.mediaList.mediaList.size() > aBefore ? tde.mediaList.mediaList.lastElement() : null, 8000);
		if(aM == null) {
			throw new StepException("Create clicked, but no color clip appeared in the media list (look)");
		}
		return aM;
	}

	String addColorClip(Map<String,Object> aStep) throws Exception {
		Media aM = createColorClip(aStep);
		return "color clip created in the media list: \""+aM.displayName()+"\"";
	}

	/**
	 * The recipe "add a background" as the user does it: a color clip created, room made at the bottom (V1 holding
	 * clips: a line added above it, moved down), the clip put on V1, its duration that of the montage
	 */
	String addBackground(Map<String,Object> aStep) throws Exception {
		long aMontageMS = ui(() -> tde.timeLineStack.getMaxTimePosMS());
		Media aM = createColorClip(aStep);
		StringBuilder aSB = new StringBuilder("color clip \""+aM.displayName()+"\" created");
		boolean aV1Used = ui(() -> {
			try {
				return !findLine("V1").clipList.isEmpty();
			}
			catch(Exception e) {
				return false;
			}
		});
		Map<String,Object> aLine = new HashMap<String,Object>();
		aLine.put("line", "V1");
		if(aV1Used) {
			lineGesture(aLine, "select");
			sleep(300);
			Map<String,Object> aAdd = new HashMap<String,Object>();
			aAdd.put("kind", "video");
			addLine(aAdd);
			sleep(300);
			Map<String,Object> aMove = new HashMap<String,Object>();
			aMove.put("line", "V2");
			aMove.put("direction", "down");
			lineGesture(aMove, "move");
			sleep(300);
			aSB.append(", a new empty line put at the bottom as V1");
		}
		lineGesture(aLine, "select");
		sleep(300);
		Map<String,Object> aMedia = new HashMap<String,Object>();
		aMedia.put("name", aM.displayName());
		mediaGesture(aMedia, true);
		sleep(500);
		aSB.append(", put on V1");
		if(aMontageMS > 0) {
			//The new clip selected (its clip panel shown, opened by its title when closed), then its "Duration" = that of
			//the montage, the whole montage covered (its panel not shown, the field was not found: a background of 5 s,
			//f7 of the tutorials)
			String aClock = StringUtils.time2Clock(aMontageMS);
			try {
				Map<String,Object> aSel = new HashMap<String,Object>();
				aSel.put("name", aM.displayName());
				aSel.put("line", "V1");
				selectClip(aSel);
				sleep(300);
				Map<String,Object> aType = new HashMap<String,Object>();
				aType.put("key", "ClipDuration");
				aType.put("text", aClock);
				type(aType);
				sleep(300);
				long aEnd = ui(() -> {
					try {
						for(Clip aC : findLine("V1").clipList) {
							if(aC.getMedia() == aM) {
								return aC.getMaxTimePosMS();
							}
						}
					}
					catch(Exception e) {}
					return -1L;
				});
				aSB.append(aEnd >= aMontageMS-50 ? ", duration "+aClock+" (that of the montage: it covers it whole)"
						: " (its duration could not be set to that of the montage, "+aClock+": set it with type key=ClipDuration)");
			}
			catch(Throwable t) {
				aSB.append(" (its duration could not be set to that of the montage, "+aClock+": "+t.getMessage()+")");
			}
		}
		return aSB.toString();
	}
}
