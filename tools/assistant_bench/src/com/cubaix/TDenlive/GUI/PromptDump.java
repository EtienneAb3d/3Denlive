package com.cubaix.TDenlive.GUI;

import java.io.File;

import com.cubaix.TDenlive.TDenlive;

/**
 * Writes what the executor reads of the real application: its STATE and the controls of the windows (main window alone,
 * then with the window of the medias open), to measure them in tokens (tools/assistant_bench/tokens.py).
 * Usage: PromptDump <project.3De> <output folder>
 */
public class PromptDump {
	public static void main(String[] aArgs) throws Exception {
		System.setProperty("java.awt.headless", "true");
		File aOut = new File(aArgs[1]);
		aOut.mkdirs();
		TDenlive aTDe = new TDenlive();
		Thread aDriver = new Thread(() -> {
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
				aTDe.gui.display.syncExec(() -> aTDe.gui.shell.setBounds(0, 0, 1920, 1040));
				Thread.sleep(10000);
				write(new File(aOut, "state.txt"), aG.planner.executorState());
				write(new File(aOut, "controls_main.txt"), aG.driver.ui(() -> aG.driver.snapshot(true)));
				//The window of the medias open (the "+" of the media list)
				aTDe.gui.display.syncExec(() -> new OpenMediaGUI(aTDe));
				Thread.sleep(2000);
				write(new File(aOut, "controls_window.txt"), aG.driver.ui(() -> aG.driver.snapshot(true)));
			}
			catch(Throwable t) {
				t.printStackTrace(System.err);
				aCode = 1;
			}
			System.exit(aCode);
		}, "PromptDump");
		aDriver.setDaemon(true);
		aDriver.start();
		aTDe.start(aArgs[0]);
	}

	static void write(File aF,String aT) throws Exception {
		java.nio.file.Files.writeString(aF.toPath(), aT == null ? "" : aT);
	}
}
