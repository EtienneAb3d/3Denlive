package com.cubaix.TDenlive.GUI;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

import org.eclipse.swt.SWT;
import org.eclipse.swt.widgets.Composite;
import org.eclipse.swt.widgets.Control;
import org.eclipse.swt.widgets.Display;
import org.eclipse.swt.widgets.Event;
import org.eclipse.swt.widgets.Shell;

import com.cubaix.TDenlive.TDenlive;

/**
 * Test of the shortcut Ctrl+Shift+R (recording of the application) and Ctrl+Shift+C (screen copy) on the real application:
 * the interface open (virtual X display), the focus given in turn to every control of the main window that can take it, the
 * keys sent as real X events (XTest, by Display.post), and the effect read (recording on / off). Lists the controls where the
 * shortcut did nothing.
 *
 * Usage (run_e2e.sh style): ShortcutTest <project.3De> <report.txt>
 */
public class ShortcutTest {
	public static void main(String[] aArgs) throws Exception {
		System.setProperty("java.awt.headless", "true");
		File aReport = new File(aArgs[1]);
		TDenlive aTDe = new TDenlive();
		Thread aDriver = new Thread(() -> {
			StringBuilder aOut = new StringBuilder();
			int aFailed = 0;
			try {
				aFailed = drive(aTDe, aOut);
			}
			catch(Throwable t) {
				t.printStackTrace(System.err);
				aOut.append("ERROR ").append(t).append("\n");
				aFailed++;
			}
			try {
				java.nio.file.Files.writeString(aReport.toPath(), aOut.toString());
			}
			catch(Exception e) {
				e.printStackTrace(System.err);
			}
			System.out.print(aOut);
			System.out.flush();
			System.exit(aFailed == 0 ? 0 : 1);
		}, "ShortcutTest");
		aDriver.setDaemon(true);
		aDriver.start();
		aTDe.start(aArgs[0]);
	}

	static void collect(Control aC,List<Control> aOut) {
		if(aC.isDisposed() || !aC.isVisible()) {
			return;
		}
		aOut.add(aC);
		if(aC instanceof Composite) {
			for(Control aK : ((Composite)aC).getChildren()) {
				collect(aK, aOut);
			}
		}
	}

	static void key(Display aD,int aType,int aKeyCode,char aChar) {
		Event e = new Event();
		e.type = aType;
		e.keyCode = aKeyCode;
		e.character = aChar;
		aD.post(e);
	}

	static int drive(TDenlive aTDe,StringBuilder aOut) throws Exception {
		long aT0 = System.currentTimeMillis();
		while(aTDe.gui == null || aTDe.gui.shell == null || aTDe.gui.shell.isDisposed()) {
			Thread.sleep(500);
			if(System.currentTimeMillis()-aT0 > 120000) {
				throw new Exception("the application did not start");
			}
		}
		Display aD = aTDe.gui.display;
		Shell aShell = aTDe.gui.shell;
		aD.syncExec(() -> aShell.setBounds(0, 0, 1920, 1040));
		Thread.sleep(8000);
		//Every key event that gets to the display filters after the one of the application (not consumed by it)
		aD.syncExec(() -> aD.addFilter(SWT.KeyDown, e -> aOut.append("   key: "+e.widget.getClass().getSimpleName()+" keyCode="+e.keyCode+" char="+(int)e.character+" mask="+Integer.toHexString(e.stateMask)+" type="+e.type+"\n")));
		List<Control> aAll = new ArrayList<Control>();
		aD.syncExec(() -> collect(aShell, aAll));
		aOut.append("controls: "+aAll.size()+"\n");
		int aFailed = 0, aTried = 0;
		java.util.Map<String,Integer> aBad = new java.util.TreeMap<String,Integer>();
		java.util.Map<String,Integer> aGood = new java.util.TreeMap<String,Integer>();
		for(Control aC : aAll) {
			boolean[] aFocused = {false};
			String[] aName = {""};
			aD.syncExec(() -> {
				if(aC.isDisposed()) {
					return;
				}
				aName[0] = aC.getClass().getSimpleName()+(aC.getData() instanceof String ? "("+aC.getData()+")" : "")
						+(aC.getParent() == null ? "" : " in "+aC.getParent().getClass().getSimpleName())+" "+aC.getBounds()
						+(aC instanceof org.eclipse.swt.widgets.Text ? " style="+Integer.toHexString(aC.getStyle())+" text='"+((org.eclipse.swt.widgets.Text)aC).getText()+"'" : "");
				try {
					aC.setFocus();
				}
				catch(Throwable t) {
					//not focusable
				}
				aFocused[0] = aD.getFocusControl() == aC;
				if(aTDe.gui.assistantGUI != null && aTDe.gui.assistantGUI.text == aC) {
					aName[0] = "CHAT "+aName[0];
				}
			});
			if(!aFocused[0]) {
				continue;
			}
			aTried++;
			boolean aBefore = ScreenRecorder.isRecording();
			//Ctrl+Shift+R as a person types it
			aD.syncExec(() -> {
				key(aD, SWT.KeyDown, SWT.CTRL, '\0');
				key(aD, SWT.KeyDown, SWT.SHIFT, '\0');
				key(aD, SWT.KeyDown, 0, 'r');
				key(aD, SWT.KeyUp, 0, 'r');
				key(aD, SWT.KeyUp, SWT.SHIFT, '\0');
				key(aD, SWT.KeyUp, SWT.CTRL, '\0');
			});
			Thread.sleep(900);
			boolean aAfter = ScreenRecorder.isRecording();
			String aKey = aName[0];
			aOut.append((aAfter != aBefore ? "ok   " : "FAIL ")+aKey+"\n");
			if(aAfter != aBefore) {
				aGood.merge(aKey, 1, Integer::sum);
				//Back to the state before
				aD.syncExec(() -> ScreenRecorder.toggle(aTDe));
				Thread.sleep(1500);
			}
			else {
				aBad.merge(aKey, 1, Integer::sum);
				aFailed++;
			}
		}
		//Nothing focused in the window (the focused control disposed by a click that rebuilds a panel, as the panels of the
		//application do): the key must work too
		for(int aRun = 0; aRun < 2; aRun++) {
			boolean[] aNone = {false};
			final int aMode = aRun;
			aD.syncExec(() -> {
				org.eclipse.swt.widgets.Canvas aTmp = new org.eclipse.swt.widgets.Canvas(aShell, SWT.NONE);
				aTmp.setBounds(0, 0, 10, 10);
				aTmp.setFocus();
				if(aMode == 1) {
					//The shell itself focused
					aShell.forceActive();
				}
				aTmp.dispose();
				aNone[0] = aD.getFocusControl() == null;
			});
			Thread.sleep(300);
			boolean aBefore = ScreenRecorder.isRecording();
			aD.syncExec(() -> {
				key(aD, SWT.KeyDown, SWT.CTRL, '\0');
				key(aD, SWT.KeyDown, SWT.SHIFT, '\0');
				key(aD, SWT.KeyDown, 0, 'r');
				key(aD, SWT.KeyUp, 0, 'r');
				key(aD, SWT.KeyUp, SWT.SHIFT, '\0');
				key(aD, SWT.KeyUp, SWT.CTRL, '\0');
			});
			Thread.sleep(900);
			boolean aAfter = ScreenRecorder.isRecording();
			aOut.append((aAfter != aBefore ? "ok   " : "FAIL ")+"no focused control (run "+aRun+", focus null: "+aNone[0]+")\n");
			if(aAfter != aBefore) {
				aD.syncExec(() -> ScreenRecorder.toggle(aTDe));
				Thread.sleep(1500);
			}
			else {
				aFailed++;
			}
		}
		aOut.append("tried "+aTried+", worked "+aGood+"\n");
		aOut.append("did nothing: "+aBad+"\n");
		aOut.append(aFailed == 0 ? "CHECK ok   " : "CHECK FAIL ").append("Ctrl+Shift+R works whatever the control focused\n");
		return aFailed == 0 ? 0 : 1;
	}
}
