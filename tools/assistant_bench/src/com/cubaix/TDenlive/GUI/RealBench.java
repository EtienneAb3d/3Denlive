package com.cubaix.TDenlive.GUI;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

import com.cubaix.TDenlive.TDenlive;
import com.cubaix.TDenlive.ai.Assistant;

/**
 * ONE case of a bench of the AI assistant on the REAL application (run_real_bench.sh, in a sandbox of its own: a copy of
 * the world of the benches, its own virtual screen, the rest of the machine read only): the application started on the
 * project of the case (none: a new project never saved), the model loaded, the request typed into the chat and sent as a
 * person does, the assistant seeing the window and acting on it for real; then what it did (AssistantPlanner.trace, the
 * lines of dryRun()) compared with the plan expected (plans, held-out), or the help checked (routed as help, sections,
 * words of the answer); the state, the chat and the screens kept.
 *
 * Usage: RealBench <plans|help> <cases.json> <case id> <project.3De | -> <result.json> <screens folder>
 */
@SuppressWarnings("unchecked")
public class RealBench {
	static final long REQUEST_MAX_MS = 10*60*1000;
	//A question for the user (FOR_USER: save the project before opening another...) left open this long: answered as a
	//person who wants the request done would (No to "save first?", else its first button), logged
	static final long USER_ANSWER_MS = 20000;

	public static void main(String[] aArgs) throws Exception {
		System.setProperty("java.awt.headless", "true");
		//The models measured by the benches only (Assistant.BENCH_MODELS) may be named by the configuration
		System.setProperty("tde.assistantBenchModels", "on");
		String aMode = aArgs[0];
		Map<String,Object> aFile = (Map<String,Object>)AssistantBench.json(aArgs[1]);
		String aId = aArgs[2];
		String aProject = "-".equals(aArgs[3]) ? null : aArgs[3];
		File aResult = new File(aArgs[4]);
		File aScreens = new File(aArgs[5]);
		aScreens.mkdirs();
		Map<String,Object> aCase = null;
		for(Object aO : (List<Object>)aFile.get("cases")) {
			if(aId.equals(((Map<String,Object>)aO).get("id"))) {
				aCase = (Map<String,Object>)aO;
			}
		}
		if(aCase == null) {
			System.err.println("No case "+aId);
			System.exit(2);
		}
		final Map<String,Object> aC = aCase;
		TDenlive aTDe = new TDenlive();
		Thread aDriver = new Thread(() -> {
			StringBuilder aJ = new StringBuilder();
			int aCode = 0;
			try {
				run(aTDe, aMode, aC, aScreens, aJ);
			}
			catch(Throwable t) {
				t.printStackTrace(System.err);
				aJ.setLength(0);
				aJ.append("{\"id\": ").append(Assistant.toJson(aId)).append(", \"error\": ").append(Assistant.toJson(String.valueOf(t))).append("}");
				aCode = 1;
			}
			try {
				Files.writeString(aResult.toPath(), aJ.toString()+"\n", StandardCharsets.UTF_8);
			}
			catch(Exception e) {
				e.printStackTrace(System.err);
			}
			System.out.println(aJ);
			System.out.flush();
			System.exit(aCode);
		}, "RealBench");
		aDriver.setDaemon(true);
		aDriver.start();
		aTDe.start(aProject);
	}

	static void run(TDenlive aTDe,String aMode,Map<String,Object> aC,File aScreens,StringBuilder aJ) throws Exception {
		String aId = (String)aC.get("id");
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
		//The window as a person has it: the whole screen (no window manager on the virtual display)
		int[] aScr = ScenarioMain.screen;
		aTDe.gui.display.syncExec(() -> aTDe.gui.shell.setBounds(aScr[0], aScr[1], aScr[2], aScr[3]-40));
		//The project loaded (wait cursor off, work copies made...)
		Thread.sleep(3000);
		while(aG.busyWork() != null) {
			Thread.sleep(500);
		}
		//The model loaded before the request (its loading is not part of the time of the request)
		long aL0 = System.currentTimeMillis();
		if(!aG.ensureModel()) {
			throw new Exception("the model could not be loaded");
		}
		//Its start returns once its process runs: one decision waits for the end of its loading
		aG.model.decide("noul", "The application has just started.", "Is the model ready?", null, null);
		long aLoadMs = System.currentTimeMillis()-aL0;
		Thread.sleep(2000);
		//The changes made before the request ("setup": step lines of the driver, as the user would have made them), so that
		//the history holds them: "undo that" in a project just opened had nothing to undo
		if(aC.get("setup") instanceof List) {
			for(Object aL : (List<Object>)aC.get("setup")) {
				if(aG.doStep(AssistantGUI.stepLine(aL.toString())) == null) {
					throw new Exception("setup step failed: "+aL+": "+aG.lastError);
				}
			}
			//The history records a change after its interaction (IDLE_MS, POLL_MS)
			Thread.sleep(4000);
		}
		String aRequest = (String)aC.get("request");
		//Tutorial (-Dtde.tuto=on, run_real_bench.sh REAL_TUTO): the whole case filmed by the recorder of the application,
		//the user's own pointer moved for real (XTest) to the field of the chat, the request typed there
		boolean aTuto = "on".equals(System.getProperty("tde.tuto"));
		if(aTuto) {
			Tuto.start(aTDe);
		}
		ScenarioMain.shot(aScreens, aId+"_before");
		String aBefore = aG.planner.executorState();
		List<String> aTrace = new ArrayList<String>(), aExtra = new ArrayList<String>();
		aG.planner.trace = aTrace;
		aG.planner.traceExtra = aExtra;
		aG.planner.lastHelpDocs = null;
		int aMsgs0 = aG.overlay.msgs.size();
		//The log of the assistant from here: the steps of the request that failed
		File aLog = new File("../log/Assistant.log");
		long aLog0 = aLog.exists() ? aLog.length() : 0;
		long aS = System.currentTimeMillis();
		if(aTuto) {
			Tuto.typeRequest(aTDe, aG, aRequest);
		}
		else {
			aTDe.gui.display.syncExec(() -> {
				aG.text.setText(aRequest);
				aG.submit();
			});
		}
		Thread.sleep(1500);
		List<String> aUserAnswers = new ArrayList<String>();
		long aForUserSince = 0;
		boolean aTimeout = false;
		while(aG.busy) {
			Thread.sleep(1000);
			//A question for the user: answered as a person who wants the request done
			boolean aAsked = forUserOpen(aTDe);
			if(!aAsked) {
				aForUserSince = 0;
			}
			else if(aForUserSince == 0) {
				aForUserSince = System.currentTimeMillis();
			}
			else if(System.currentTimeMillis()-aForUserSince > (aTuto ? 4000 : USER_ANSWER_MS)) {
				aUserAnswers.add(answerForUser(aTDe, aTuto));
				aForUserSince = 0;
			}
			if(System.currentTimeMillis()-aS > REQUEST_MAX_MS) {
				aTimeout = true;
				//Where it waits: the stacks of all the threads, before the stop (Bonsai h02 on 2.0.151 waited 9 min after the
				//verification of its only task, nothing logged)
				StringBuilder aT = new StringBuilder();
				for(Map.Entry<Thread,StackTraceElement[]> aE : Thread.getAllStackTraces().entrySet()) {
					aT.append("\n\"").append(aE.getKey().getName()).append("\" ").append(aE.getKey().getState()).append('\n');
					for(StackTraceElement aF : aE.getValue()) {
						aT.append("    at ").append(aF).append('\n');
					}
				}
				Files.writeString(new File(aScreens, aId+"_threads.txt").toPath(), aT, StandardCharsets.UTF_8);
				aTDe.gui.display.syncExec(() -> aG.stop());
				Thread.sleep(5000);
				break;
			}
		}
		long aMs = System.currentTimeMillis()-aS;
		Thread.sleep(2000);
		ScenarioMain.shot(aScreens, aId+"_after");
		String aAfter = aG.planner.executorState();
		List<String> aChat = new ArrayList<String>();
		aTDe.gui.display.syncExec(() -> {
			for(int i = aMsgs0;i < aG.overlay.msgs.size();i++) {
				aChat.add(aG.overlay.msgs.get(i).text);
			}
		});
		if(aTuto) {
			//The end of the tutorial: the answer read, then the montage played by the user (a help question: its answer
			//read, nothing played); the video next to the screens
			Tuto.finish(aTDe, aG, "help".equals(aMode) && !Boolean.TRUE.equals(aC.get("do")), String.join("\n", aChat), new File(aScreens, aId+".mp4"));
		}
		//The state of the montage after the request (-Dtde.saveState=on, run_real_bench.sh): the project saved where it is,
		//its file given in the result, so that the next case of a chain of tutorials ("after": this case) starts from it
		String[] aSaved = {null};
		if("on".equals(System.getProperty("tde.saveState"))) {
			aTDe.gui.display.syncExec(() -> {
				try {
					if(aTDe.projectDir != null && aTDe.projectName != null) {
						String aP = new File(aTDe.projectDir, aTDe.projectName).getAbsolutePath();
						if(aTDe.saveProject(aP)) {
							aSaved[0] = aP;
						}
					}
				}
				catch(Throwable t) {
					t.printStackTrace(System.err);
				}
			});
			//The sounds and the hole filling written in the background
			Thread.sleep(3000);
		}
		aJ.append("{\"projectFile\": ").append(Assistant.toJson(aSaved[0])).append(", ");
		List<String> aWindows = new ArrayList<String>();
		aTDe.gui.display.syncExec(() -> {
			for(org.eclipse.swt.widgets.Shell aSh : aG.driver.windows()) {
				if(aSh != aTDe.gui.shell && !aSh.isDisposed()) {
					aWindows.add(aSh.getText());
				}
			}
		});
		aJ.append("\"id\": ").append(Assistant.toJson(aId)).append(", \"mode\": ").append(Assistant.toJson(aMode))
			.append(", \"model\": ").append(Assistant.toJson(aG.choice == null || aG.choice.model == null ? "?" : aG.choice.model.id))
			.append(", \"ms\": ").append(aMs).append(", \"loadMs\": ").append(aLoadMs).append(", \"timeout\": ").append(aTimeout);
		if("help".equals(aMode)) {
			grade_help(aC, aTrace, aG.planner.lastHelpDocs, aChat, aJ);
		}
		else {
			List<String> aExp = new ArrayList<String>();
			for(Object aE : (List<Object>)aC.get("expect")) {
				aExp.add(aE.toString());
			}
			//A step of the plan that failed in the application is not done: the plan right with a step that failed
			//(every set_value, "not a slider or a number", while the slider of the processor was not found) was counted
			//right
			List<String> aFailed = failedSteps(aLog, aLog0);
			boolean aStepFailed = false;
			for(String aT : aTrace) {
				aStepFailed |= aFailed.contains(aT);
			}
			boolean aPass = !aStepFailed && AssistantBench.match(AssistantBench.normalized(aTrace), 0, AssistantBench.normalized(aExp), 0);
			boolean aActs = AssistantBench.match(AssistantBench.actions(AssistantBench.normalized(aTrace)), 0, AssistantBench.actions(AssistantBench.normalized(aExp)), 0);
			aJ.append(", \"pass\": ").append(aPass).append(", \"actions\": ").append(aActs).append(", \"expected\": ").append(list(aExp))
				.append(", \"failedSteps\": ").append(list(aFailed));
		}
		aJ.append(", \"done\": ").append(list(aTrace)).append(", \"extra\": ").append(list(aExtra))
			.append(", \"userAnswers\": ").append(list(aUserAnswers)).append(", \"windowsLeft\": ").append(list(aWindows))
			.append(", \"chat\": ").append(list(aChat))
			.append(", \"before\": ").append(Assistant.toJson(aBefore)).append(", \"after\": ").append(Assistant.toJson(aAfter)).append("}");
	}

	/** The steps the log of the assistant says failed after the byte aFrom ("STEP FAILED: <step>") */
	static List<String> failedSteps(File aLog,long aFrom) {
		List<String> aOut = new ArrayList<String>();
		try {
			byte[] aB = Files.readAllBytes(aLog.toPath());
			String aText = new String(aB, (int)Math.min(aFrom, aB.length), (int)(aB.length-Math.min(aFrom, aB.length)), StandardCharsets.UTF_8);
			java.util.regex.Matcher aM = Pattern.compile("(?m)^===== \\S+ STEP FAILED: (.*)$").matcher(aText);
			while(aM.find()) {
				aOut.add(aM.group(1).trim());
			}
		}
		catch(Exception e) {
			e.printStackTrace(System.err);
		}
		return aOut;
	}

	/** The help: routed as help (one answer and nothing else done), an expected section used, the answer saying it */
	static void grade_help(Map<String,Object> aC,List<String> aTrace,List<String> aDocs,List<String> aChat,StringBuilder aJ) {
		boolean aOnlyAnswer = !aTrace.isEmpty() && aTrace.stream().allMatch(l -> l.startsWith("answer"));
		if(Boolean.TRUE.equals(aC.get("do"))) {
			//A request to do something written as a question: never taken for help
			boolean aOk = aTrace.stream().noneMatch(l -> l.startsWith("answer"));
			aJ.append(", \"do\": true, \"pass\": ").append(aOk);
			return;
		}
		Map<String,AssistantDocs.Section> aById = new java.util.HashMap<String,AssistantDocs.Section>();
		for(AssistantDocs.Section aS : AssistantDocs.sections()) {
			aById.put(aS.id, aS);
		}
		boolean aDocsOk = aDocs != null && HelpBench.hit(aDocs, (List<Object>)aC.get("sections"), aById);
		String aAnswer = String.join("\n", aChat);
		boolean aSays = HelpBench.says(aAnswer, (List<Object>)aC.get("answer"));
		aJ.append(", \"do\": false, \"routed\": ").append(aOnlyAnswer).append(", \"docs\": ").append(aDocsOk).append(", \"answer\": ").append(aSays)
			.append(", \"pass\": ").append(aOnlyAnswer && aDocsOk && aSays)
			.append(", \"sections\": ").append(Assistant.toJson(aDocs == null ? "" : HelpBench.names(aDocs, aById)));
	}

	static String list(List<String> aL) {
		StringBuilder aSB = new StringBuilder("[");
		for(int i = 0;i < aL.size();i++) {
			aSB.append(i > 0 ? ", " : "").append(Assistant.toJson(aL.get(i)));
		}
		return aSB.append("]").toString();
	}

	/** A question for the user is open (AppDialog.FOR_USER) */
	static boolean forUserOpen(TDenlive aTDe) {
		boolean[] aR = {false};
		aTDe.gui.display.syncExec(() -> {
			for(org.eclipse.swt.widgets.Shell aSh : aTDe.gui.display.getShells()) {
				if(!aSh.isDisposed() && aSh.isVisible() && Boolean.TRUE.equals(aSh.getData(AppDialog.FOR_USER))) {
					aR[0] = true;
				}
			}
		});
		return aR[0];
	}

	static final Pattern NO = Pattern.compile("(?i)^(no|non|nein|nao|não)$");

	/** The question for the user answered: No (do not save first), else its first button */
	static String answerForUser(TDenlive aTDe,boolean aTuto) {
		String[] aR = {"none"};
		if(aTuto) {
			//The pointer of the user brought to the button first
			org.eclipse.swt.graphics.Point[] aAt = {null};
			aTDe.gui.display.syncExec(() -> {
				for(org.eclipse.swt.widgets.Shell aSh : aTDe.gui.display.getShells()) {
					if(aSh.isDisposed() || !aSh.isVisible() || !Boolean.TRUE.equals(aSh.getData(AppDialog.FOR_USER))) {
						continue;
					}
					List<org.eclipse.swt.widgets.Button> aButtons = new ArrayList<org.eclipse.swt.widgets.Button>();
					buttons(aSh, aButtons);
					org.eclipse.swt.widgets.Button aPick = aButtons.isEmpty() ? null : aButtons.get(0);
					for(org.eclipse.swt.widgets.Button aB : aButtons) {
						if(NO.matcher(aB.getText().replace("&", "").trim()).matches()) {
							aPick = aB;
						}
					}
					if(aPick != null) {
						aAt[0] = Tuto.center(aPick);
					}
					break;
				}
			});
			if(aAt[0] != null) {
				try {
					Tuto.moveTo(aTDe, aAt[0].x, aAt[0].y, 700);
				}
				catch(Exception e) {
					e.printStackTrace(System.err);
				}
			}
		}
		aTDe.gui.display.syncExec(() -> {
			for(org.eclipse.swt.widgets.Shell aSh : aTDe.gui.display.getShells()) {
				if(aSh.isDisposed() || !aSh.isVisible() || !Boolean.TRUE.equals(aSh.getData(AppDialog.FOR_USER))) {
					continue;
				}
				List<org.eclipse.swt.widgets.Button> aButtons = new ArrayList<org.eclipse.swt.widgets.Button>();
				buttons(aSh, aButtons);
				org.eclipse.swt.widgets.Button aPick = null;
				for(org.eclipse.swt.widgets.Button aB : aButtons) {
					if(NO.matcher(aB.getText().replace("&", "").trim()).matches()) {
						aPick = aB;
					}
				}
				if(aPick == null && !aButtons.isEmpty()) {
					aPick = aButtons.get(0);
				}
				if(aPick != null) {
					aR[0] = "\""+aPick.getText()+"\" to the window \""+aSh.getText()+"\"";
					aPick.notifyListeners(org.eclipse.swt.SWT.Selection, new org.eclipse.swt.widgets.Event());
				}
				break;
			}
		});
		return aR[0];
	}

	static void buttons(org.eclipse.swt.widgets.Composite aC,List<org.eclipse.swt.widgets.Button> aL) {
		for(org.eclipse.swt.widgets.Control aK : aC.getChildren()) {
			if(aK instanceof org.eclipse.swt.widgets.Button && (aK.getStyle() & org.eclipse.swt.SWT.PUSH) != 0) {
				aL.add((org.eclipse.swt.widgets.Button)aK);
			}
			if(aK instanceof org.eclipse.swt.widgets.Composite) {
				buttons((org.eclipse.swt.widgets.Composite)aK, aL);
			}
		}
	}
}
