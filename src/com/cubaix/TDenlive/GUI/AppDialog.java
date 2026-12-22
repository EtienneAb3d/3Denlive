package com.cubaix.TDenlive.GUI;

import org.eclipse.swt.SWT;
import org.eclipse.swt.graphics.Rectangle;
import org.eclipse.swt.widgets.Display;
import org.eclipse.swt.widgets.Shell;

import com.cubaix.TDenlive.TDenlive;

/**
 * Base of the dialogs of the application that replace the dialogs of the system (AppMessageBox, AppFileDialog,
 * AppDirectoryDialog, AppColorDialog): windows of SWT, with the same API as the dialogs of SWT they replace, so that
 * the AI assistant can drive them as any window of the application (a dialog of the system cannot be driven, and
 * on macOS it even takes the keyboard from the application). Modal, centered on their parent, own event loop.
 */
public abstract class AppDialog {
	//The application (texts in its language, icons), set by TDeGUI at its creation
	static TDenlive tde = null;

	final Shell parent;
	final int style;
	String title = null;
	Shell shell = null;
	/** Data of the shell of a dialog: the dialog */
	public static final String DIALOG_KEY = "AppDialog";
	//A question for the user (protection of the work: save before...): the AI assistant does not answer it, it
	//waits for the answer of the user (AssistantDriver.waitUserDecision())
	public static final String FOR_USER = "appDialogForUser";
	boolean forUser = false;

	public void setForUser(boolean aForUser) {
		forUser = aForUser;
	}

	/** Base folder of the paths shown and typed in the windows of files: ~/3Denlive (TDenlive.tdeDir) */
	public static java.io.File baseDir() {
		String aD = tde != null && tde.tdeDir != null ? tde.tdeDir : System.getProperty("user.home")+java.io.File.separator+"3Denlive";
		return new java.io.File(aD).getAbsoluteFile();
	}

	/**
	 * A path as shown in the windows of files: relative to the base folder (~/3Denlive) when inside it ("" = the base
	 * itself), else absolute
	 */
	public static String shownPath(java.io.File aF) {
		if(aF == null) {
			return "";
		}
		String aP = aF.getAbsolutePath();
		String aB = baseDir().getPath();
		if(aP.equals(aB)) {
			return "";
		}
		if(aP.startsWith(aB+java.io.File.separator)) {
			return aP.substring(aB.length()+1);
		}
		return aP;
	}

	public static String shownPath(String aPath) {
		return aPath == null ? "" : shownPath(new java.io.File(aPath));
	}

	/**
	 * A path typed in a window of files: absolute as it is, "~/..." from the home folder, else relative to the base
	 * folder (~/3Denlive; "" = the base itself)
	 */
	public static java.io.File typedPath(String aText) {
		String aT = aText == null ? "" : aText.trim();
		if(aT.isEmpty()) {
			return baseDir();
		}
		String aHome = System.getProperty("user.home");
		if(aT.equals("~")) {
			return new java.io.File(aHome);
		}
		if(aT.startsWith("~/") || aT.startsWith("~\\")) {
			return new java.io.File(aHome, aT.substring(2));
		}
		java.io.File aF = new java.io.File(aT);
		return aF.isAbsolute() ? aF : new java.io.File(baseDir(), aT);
	}

	AppDialog(Shell aParent,int aStyle) {
		parent = aParent;
		style = aStyle;
	}

	public void setText(String aTitle) {
		title = aTitle;
	}

	public String getText() {
		return title;
	}

	static Display display() {
		Display aD = Display.getCurrent();
		return aD != null ? aD : Display.getDefault();
	}

	/** A text of the language of the interface (Dialog.<aKey>), aDefault before the interface exists */
	static String lng(String aKey,String aDefault) {
		if(tde == null || tde.gui == null || tde.gui.lngs == null) {
			return aDefault;
		}
		String aS = tde.gui.lngs.get("Dialog."+aKey);
		return aS.startsWith("(??)") ? aDefault : aS;
	}

	/** The modal window, its title */
	Shell createShell(boolean aResize) {
		Shell aP = parent != null && !parent.isDisposed() ? parent : (tde != null && tde.gui != null && tde.gui.shell != null
				&& !tde.gui.shell.isDisposed() ? tde.gui.shell : null);
		int aSt = SWT.DIALOG_TRIM | SWT.APPLICATION_MODAL | (aResize ? SWT.RESIZE : 0);
		shell = aP != null ? new Shell(aP, aSt) : new Shell(display(), aSt);
		shell.setText(title != null ? title : "3Denlive");
		//The dialog of the window (the AI assistant navigates in a file chooser: AssistantDriver.navigateChooser())
		shell.setData(DIALOG_KEY, this);
		if(forUser) {
			shell.setData(FOR_USER, Boolean.TRUE);
		}
		if(tde != null && tde.gui != null) {
			tde.gui.applyColorFont(shell);
			if(tde.gui.imgsSwt != null) {
				shell.setImage(tde.gui.imgsSwt.getIcon("3Denlive32.png"));
			}
		}
		return shell;
	}

	void applyFont(org.eclipse.swt.widgets.Control aC) {
		if(tde != null && tde.gui != null) {
			tde.gui.applyColorFont(aC);
		}
	}

	/** Packed, centered on its parent (or the screen), shown, its loop run until it is closed */
	void run(org.eclipse.swt.widgets.Control aFocus) {
		shell.pack();
		Shell aP = (Shell)shell.getParent();
		Rectangle aA = (aP != null ? aP : shell).getMonitor().getClientArea();
		// At most 90 % of the screen, centered on its parent (or the screen), inside the screen
		Rectangle aS = shell.getBounds();
		aS.width = Math.min(aS.width, aA.width*9/10);
		aS.height = Math.min(aS.height, aA.height*9/10);
		Rectangle aR = aP != null && aP.isVisible() ? aP.getBounds() : aA;
		int aX = Math.max(aA.x, Math.min(aR.x+(aR.width-aS.width)/2, aA.x+aA.width-aS.width));
		int aY = Math.max(aA.y, Math.min(aR.y+(aR.height-aS.height)/2, aA.y+aA.height-aS.height));
		shell.setBounds(aX, aY, aS.width, aS.height);
		shell.open();
		if(aFocus != null && !aFocus.isDisposed()) {
			aFocus.setFocus();
		}
		Display aD = shell.getDisplay();
		while(!shell.isDisposed()) {
			if(!aD.readAndDispatch()) {
				aD.sleep();
			}
		}
	}
}
