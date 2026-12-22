package com.cubaix.TDenlive.GUI;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

import com.cubaix.TDenlive.TDenlive;

/**
 * End to end test of the AI assistant on the real application, as a person would use it: the interface open (on a
 * virtual screen: Xvnc on Linux, a virtual display of CoreGraphics on macOS, its place given by -Dtde.e2eScreen=x,y,w,h),
 * a reference project saved on disk opened, each request typed into the chat field and sent, the
 * assistant driving the interface by itself with its real model and the screenshots of the window; then the state of the
 * project (as the assistant reads it) is checked by regular expressions, and the screen is copied.
 *
 * Usage (run_e2e.sh): ScenarioMain <scenarios.json> <project.3De> <report.txt> <screens folder> <scenario id>
 */
@SuppressWarnings("unchecked")
public class ScenarioMain {
	static final long REQUEST_MAX_MS = 15*60*1000;
	static File projectDir = null;
	//The virtual screen (global points): x, y, width, height (-Dtde.e2eScreen; the X display of Linux: 0,0,1920,1080)
	static int[] screen = {0, 0, 1920, 1080};
	static final boolean MAC = System.getProperty("os.name").toLowerCase().contains("mac");

	public static void main(String[] aArgs) throws Exception {
		System.setProperty("java.awt.headless", "true");
		//The models measured by the benches only (Assistant.BENCH_MODELS) may be named by the configuration
		System.setProperty("tde.assistantBenchModels", "on");
		String aScr = System.getProperty("tde.e2eScreen");
		if(aScr != null && aScr.matches("-?\\d+,-?\\d+,\\d+,\\d+")) {
			String[] aV = aScr.split(",");
			for(int i = 0;i < 4;i++) {
				screen[i] = Integer.parseInt(aV[i]);
			}
		}
		Map<String,Object> aFile = (Map<String,Object>)AssistantBench.json(aArgs[0]);
		String aProject = aArgs[1];
		projectDir = new File(aProject).getAbsoluteFile().getParentFile();
		File aReport = new File(aArgs[2]);
		File aScreens = new File(aArgs[3]);
		String aId = aArgs[4];
		Map<String,Object> aSc = null;
		for(Object aO : (List<Object>)aFile.get("scenarios")) {
			if(aId.equals(((Map<String,Object>)aO).get("id"))) {
				aSc = (Map<String,Object>)aO;
			}
		}
		if(aSc == null) {
			System.err.println("No scenario "+aId);
			System.exit(2);
		}
		aScreens.mkdirs();
		final Map<String,Object> aScenario = aSc;
		TDenlive aTDe = new TDenlive();
		Thread aDriver = new Thread(() -> {
			int aFailed = 0, aTotal = 0;
			StringBuilder aOut = new StringBuilder();
			try {
				drive(aTDe, aScenario, aScreens, aOut);
				for(String aL : aOut.toString().split("\n")) {
					if(aL.startsWith("CHECK ")) {
						aTotal++;
						aFailed += aL.startsWith("CHECK FAIL") ? 1 : 0;
					}
				}
			}
			catch(Throwable t) {
				t.printStackTrace(System.err);
				aOut.append("ERROR ").append(t).append("\n");
				aFailed++;
			}
			aOut.append(String.format("=== scenario %s: %d checks, %d failed\n", aScenario.get("id"), aTotal, aFailed));
			try {
				java.nio.file.Files.writeString(aReport.toPath(), aOut.toString());
			}
			catch(Exception e) {
				e.printStackTrace(System.err);
			}
			System.out.print(aOut);
			System.out.flush();
			System.exit(aFailed == 0 ? 0 : 1);
		}, "Scenario");
		aDriver.setDaemon(true);
		aDriver.start();
		aTDe.start(aProject);
	}

	static void drive(TDenlive aTDe,Map<String,Object> aSc,File aScreens,StringBuilder aOut) throws Exception {
		//The application up: window, assistant, project opened
		long aT0 = System.currentTimeMillis();
		while(aTDe.gui == null || aTDe.gui.assistantGUI == null || aTDe.gui.shell == null || aTDe.gui.shell.isDisposed()) {
			Thread.sleep(500);
			if(System.currentTimeMillis()-aT0 > 120000) {
				throw new Exception("the application did not start");
			}
		}
		AssistantGUI aG = aTDe.gui.assistantGUI;
		while(!aG.available()) {
			Thread.sleep(500);
			if(System.currentTimeMillis()-aT0 > 300000) {
				throw new Exception("no assistant model");
			}
		}
		//A window as a person has it: the whole screen (no window manager on the virtual display to maximize it; on macOS the
		//menu bar of that screen at its top, the window put below it by the system)
		aTDe.gui.display.syncExec(() -> aTDe.gui.shell.setBounds(screen[0], screen[1], screen[2], screen[3]-40));
		Thread.sleep(2000);
		//The application filmed (Recorded folder), as a person would with Ctrl+Shift+R: to analyze it afterwards by sampling
		aTDe.gui.display.syncExec(() -> ScreenRecorder.start(aTDe));
		//The screen copy (menu of the copy button): its image must really be in the clipboard
		aTDe.gui.display.syncExec(() -> ScreenCopyGUI.copyScreen(aTDe, false));
		Thread.sleep(1000);
		String[] aClip = {"no image"};
		aTDe.gui.display.syncExec(() -> {
			org.eclipse.swt.dnd.Clipboard aCB = new org.eclipse.swt.dnd.Clipboard(aTDe.gui.display);
			try {
				Object aI = aCB.getContents(org.eclipse.swt.dnd.ImageTransfer.getInstance());
				if(aI instanceof org.eclipse.swt.graphics.ImageData) {
					aClip[0] = ((org.eclipse.swt.graphics.ImageData)aI).width+"x"+((org.eclipse.swt.graphics.ImageData)aI).height;
				}
			}
			finally {
				aCB.dispose();
			}
		});
		aOut.append("CLIPBOARD ").append(aClip[0]).append("\n");
		aOut.append("no image".equals(aClip[0]) ? "CHECK FAIL " : "CHECK ok   ").append("the screen copy is in the clipboard\n");
		//A question of the application that declares no default (Yes / No): the assistant answers Yes, the most logical answer
		int[] aAnswer = {0};
		aTDe.gui.display.asyncExec(() -> {
			AppMessageBox aBox = new AppMessageBox(aTDe.gui.shell, org.eclipse.swt.SWT.YES | org.eclipse.swt.SWT.NO | org.eclipse.swt.SWT.ICON_QUESTION);
			aBox.setMessage("Test question: continue?");
			aAnswer[0] = aBox.open();
		});
		Thread.sleep(1500);
		List<String> aDefs = aG.driver.answerDefaults();
		Thread.sleep(1000);
		aOut.append("DIALOG answered by default: ").append(aDefs).append(" result ").append(aAnswer[0]).append("\n");
		aOut.append(aAnswer[0] == org.eclipse.swt.SWT.YES ? "CHECK ok   " : "CHECK FAIL ").append("a Yes / No question without default is answered Yes\n");
		//The project loaded (wait cursor off, medias there)
		Thread.sleep(3000);
		while(aG.busyWork() != null) {
			Thread.sleep(500);
		}
		Thread.sleep(2000);
		aOut.append("SCENARIO ").append(aSc.get("id")).append(": ").append(aSc.get("about")).append("\n");
		aOut.append("MODEL ").append(aG.choice == null || aG.choice.model == null ? "?" : aG.choice.model.id).append("\n");
		try {
			run(aTDe, aG, aSc, aScreens, aOut);
		}
		finally {
			aTDe.gui.display.syncExec(() -> ScreenRecorder.stop(aTDe));
			Thread.sleep(4000);
		}
	}

	static void run(TDenlive aTDe,AssistantGUI aG,Map<String,Object> aSc,File aScreens,StringBuilder aOut) throws Exception {
		int aN = 0;
		//Another project of the home folder, outside the project opened ("extraProject": "Demos/Remix"): a copy of it with its
		//video under another name, as the projects of the demos the user imports a clip from
		if(aSc.get("extraProject") != null) {
			File aDir = new File(projectDir.getParentFile(), (String)aSc.get("extraProject"));
			aDir.mkdirs();
			File[] aFiles = projectDir.listFiles();
			for(File aF : aFiles == null ? new File[0] : aFiles) {
				if(aF.getName().endsWith(".3De")) {
					String aX = java.nio.file.Files.readString(aF.toPath()).replace("Jasmine clip.mp4", "Heartbeat.mp4");
					java.nio.file.Files.writeString(new File(aDir, aDir.getName()+".3De").toPath(), aX);
				}
				else {
					java.nio.file.Files.copy(aF.toPath(), new File(aDir, aF.getName().replace("Jasmine clip.mp4", "Heartbeat.mp4")).toPath()
							, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
				}
			}
		}
		for(Object aRO : (List<Object>)aSc.get("requests")) {
			Map<String,Object> aR = (Map<String,Object>)aRO;
			aN++;
			String aText = (String)aR.get("text");
			aOut.append("--- REQUEST ").append(aN).append(": ").append(aText).append("\n");
			shot(aScreens, aSc.get("id")+"_"+aN+"_before");
			String aBefore = aG.planner.executorState();
			aOut.append("STATE BEFORE:\n").append(aBefore).append("\n");
			long aS = System.currentTimeMillis();
			//As a person: the text typed in the field, Enter
			aTDe.gui.display.syncExec(() -> {
				aG.text.setText(aText);
				aG.submit();
			});
			Thread.sleep(1500);
			while(aG.busy) {
				Thread.sleep(1000);
				if(System.currentTimeMillis()-aS > REQUEST_MAX_MS) {
					aOut.append("TIMEOUT: the request lasted more than ").append(REQUEST_MAX_MS/1000).append(" s\n");
					aTDe.gui.display.syncExec(() -> aG.stop());
					Thread.sleep(5000);
					break;
				}
			}
			Thread.sleep(2000);
			aOut.append(String.format("REQUEST %d done in %.1f s\n", aN, (System.currentTimeMillis()-aS)/1000.0));
			shot(aScreens, aSc.get("id")+"_"+aN+"_after");
			String aAfter = aG.planner.executorState();
			aOut.append("STATE AFTER:\n").append(aAfter).append("\n");
			StringBuilder aChat = new StringBuilder();
			List<String> aMsgs = new ArrayList<String>();
			aTDe.gui.display.syncExec(() -> {
				for(AssistantOverlay.Msg aM : aG.overlay.msgs) {
					aMsgs.add(aM.text.replace('\n', ' '));
				}
			});
			for(String aM : aMsgs) {
				aChat.append("  | ").append(aM).append("\n");
			}
			aOut.append("CHAT:\n").append(aChat);
			//What the chat must say (an answer to a question: the state does not change)
			if(aR.get("expectChat") != null) {
				for(Object aCO : (List<Object>)aR.get("expectChat")) {
					String aRe = (String)aCO;
					boolean aOk = Pattern.compile(aRe, Pattern.DOTALL).matcher(aChat).find();
					aOut.append(aOk ? "CHECK ok   " : "CHECK FAIL ").append("chat: ").append(aRe).append("\n");
				}
			}
			//Files that must exist after the request (name begins with, anywhere under the project folder)
			if(aR.get("expectFiles") != null) {
				for(Object aFO : (List<Object>)aR.get("expectFiles")) {
					String aPre = (String)aFO;
					List<String> aFound = new ArrayList<String>();
					try(java.util.stream.Stream<java.nio.file.Path> aW = java.nio.file.Files.walk(projectDir.toPath())) {
						aW.filter(f -> f.getFileName().toString().startsWith(aPre)).forEach(f -> aFound.add(f.toString()));
					}
					aOut.append(aFound.isEmpty() ? "CHECK FAIL " : "CHECK ok   ").append("file ").append(aPre).append("*").append(aFound.isEmpty() ? "" : " ("+aFound.size()+")").append("\n");
				}
			}
			//No window of the application left open by the request (the main window only)
			if(Boolean.TRUE.equals(aR.get("expectNoWindow"))) {
				List<String> aOpen = new ArrayList<String>();
				aTDe.gui.display.syncExec(() -> {
					for(org.eclipse.swt.widgets.Shell aSh : aG.driver.windows()) {
						if(aSh != aTDe.gui.shell && !aSh.isDisposed()) {
							aOpen.add(aSh.getText());
						}
					}
				});
				aOut.append(aOpen.isEmpty() ? "CHECK ok   " : "CHECK FAIL ").append("no window left open").append(aOpen.isEmpty() ? "" : " "+aOpen).append("\n");
			}
			for(Object aEO : (List<Object>)aR.get("expect")) {
				String aRe = (String)aEO;
				boolean aOk = Pattern.compile(aRe, Pattern.DOTALL).matcher(aAfter).find();
				aOut.append(aOk ? "CHECK ok   " : "CHECK FAIL ").append(aRe).append("\n");
			}
			//What must NOT be in the state (a media imported twice: the presence checks above passed on it)
			if(aR.get("forbid") != null) {
				for(Object aFO : (List<Object>)aR.get("forbid")) {
					String aRe = (String)aFO;
					boolean aFound = Pattern.compile(aRe, Pattern.DOTALL).matcher(aAfter).find();
					aOut.append(aFound ? "CHECK FAIL " : "CHECK ok   ").append("not: ").append(aRe).append("\n");
				}
			}
		}
	}

	/** The virtual screen copied (ImageMagick import; macOS: screencapture of its area) */
	static void shot(File aDir,String aName) {
		try {
			String aPng = new File(aDir, aName+".png").getPath();
			Process aP = MAC ? new ProcessBuilder("/usr/sbin/screencapture", "-x", "-t", "png", "-R"+screen[0]+","+screen[1]+","+screen[2]+","+screen[3], aPng)
					.redirectErrorStream(true).start()
					: new ProcessBuilder("import", "-display", System.getenv("DISPLAY"), "-window", "root", aPng).redirectErrorStream(true).start();
			aP.getInputStream().readAllBytes();
			aP.waitFor();
		}
		catch(Exception e) {
			e.printStackTrace(System.err);
		}
	}
}
