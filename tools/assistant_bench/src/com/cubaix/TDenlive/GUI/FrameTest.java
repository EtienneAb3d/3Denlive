package com.cubaix.TDenlive.GUI;

import com.cubaix.TDenlive.TDenlive;

/**
 * The frame the assistant draws around the control it clicks (AssistantCursor.highlight) must not stay on the screen:
 * a click that closes a window (Done of the window of the medias) is made, then the time the frame stays visible is
 * measured. Usage: FrameTest <project.3De> <report.txt>
 */
public class FrameTest {
	public static void main(String[] aArgs) throws Exception {
		System.setProperty("java.awt.headless", "true");
		TDenlive aTDe = new TDenlive();
		Thread aDriver = new Thread(() -> {
			StringBuilder aOut = new StringBuilder();
			int aCode = 0;
			try {
				long aT0 = System.currentTimeMillis();
				while(aTDe.gui == null || aTDe.gui.assistantGUI == null || aTDe.gui.shell == null || aTDe.gui.shell.isDisposed()) {
					Thread.sleep(500);
					if(System.currentTimeMillis()-aT0 > 120000) {
						throw new Exception("the application did not start");
					}
				}
				AssistantGUI aG = aTDe.gui.assistantGUI;
				AssistantDriver aD = aG.driver;
				aTDe.gui.display.syncExec(() -> aTDe.gui.shell.setBounds(0, 0, 1920, 1040));
				Thread.sleep(8000);
				//Each gesture: the frame visible time after the click is made (the end of clickControl)
				for(String aCase : new String[] {"open the window of the medias (AddMedia)", "close it (CloseWindow: the window disappears)"}) {
					String aKey = aCase.contains("CloseWindow") ? "CloseWindow" : "AddMedia";
					aD.clickKey(aKey);
					long aEnd = System.currentTimeMillis();
					long aVisibleUntil = -1;
					for(int i = 0;i < 40;i++) {
						boolean[] aV = {false};
						aTDe.gui.display.syncExec(() -> aV[0] = aG.cursor.frame != null && !aG.cursor.frame.isDisposed() && aG.cursor.frame.isVisible());
						if(aV[0]) {
							aVisibleUntil = System.currentTimeMillis()-aEnd;
						}
						Thread.sleep(50);
					}
					aOut.append(String.format("%s: frame visible up to %d ms after the click\n", aCase, aVisibleUntil));
					boolean aOk = aVisibleUntil < 250;
					aOut.append(aOk ? "CHECK ok   " : "CHECK FAIL ").append("the frame is gone right after the click: ").append(aCase).append("\n");
					aCode += aOk ? 0 : 1;
				}
				//A frame with no click (a gesture that only points): hidden after FRAME_SHOWN_MS
				aTDe.gui.display.syncExec(() -> aG.cursor.highlight(new org.eclipse.swt.graphics.Rectangle(300, 300, 120, 40)));
				Thread.sleep(300);
				boolean[] aMid = {false};
				aTDe.gui.display.syncExec(() -> aMid[0] = aG.cursor.frame.isVisible());
				Thread.sleep(AssistantCursor.FRAME_SHOWN_MS+400);
				boolean[] aLate = {true};
				aTDe.gui.display.syncExec(() -> aLate[0] = aG.cursor.frame.isVisible());
				aOut.append(aMid[0] && !aLate[0] ? "CHECK ok   " : "CHECK FAIL ").append("a frame without click: seen at 300 ms ("+aMid[0]+"), gone after "+(AssistantCursor.FRAME_SHOWN_MS+700)+" ms (visible: "+aLate[0]+")\n");
				aCode += aMid[0] && !aLate[0] ? 0 : 1;
			}
			catch(Throwable t) {
				t.printStackTrace(System.err);
				aOut.append("ERROR ").append(t).append("\n");
				aCode = 1;
			}
			try {
				java.nio.file.Files.writeString(new java.io.File(aArgs[1]).toPath(), aOut.toString());
			}
			catch(Exception e) {
				e.printStackTrace(System.err);
			}
			System.out.print(aOut);
			System.exit(aCode == 0 ? 0 : 1);
		}, "FrameTest");
		aDriver.setDaemon(true);
		aDriver.start();
		aTDe.start(aArgs[0]);
	}
}
