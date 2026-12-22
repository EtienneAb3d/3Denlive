package com.cubaix.TDenlive.GUI;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import com.cubaix.TDenlive.ai.Assistant;

/**
 * The executor of the AI assistant: a small model that carries out ONE task, one tool per turn, and nothing else.
 * <p>
 * The roles (the orchestrator, AssistantPlanner, plans, controls and reports; the executor only does):
 * <ul>
 * <li>input of a turn, built here: the protocol and the cards of the tools of the task (a few lines each, from
 * AssistantCards), then the task, the goals the orchestrator added (a checklist ticked by the code), a short state of
 * the project, the controls of the windows when the task needs them, and the steps done with their results (the last
 * result in full, the older ones cut). No conversation, no other task, no documentation.</li>
 * <li>output: ONE line, generated under a grammar and stopped at its end (assistant_chat.py ExecGrammar): STEP &lt;tool&gt;
 * &lt;parameters&gt;, DONE, FAIL &lt;reason&gt;, ASK &lt;question for the user&gt; or ANSWER &lt;text&gt;. It cannot write a report.
 * Which lines are allowed depends on the turn: a task must be tried before it can be given up (FAIL) or called done, a
 * question may be asked after two steps (ASK), a task that only reads ends with ANSWER.</li>
 * <li>each STEP is checked by the code (a tool of the task, its required parameters), run by the application as
 * gestures of a user (Env.run), its result goes into the next turn; a step already done is not done again, a step that
 * failed is not tried again as it is.</li>
 * <li>DONE is refused by the code while a goal of the checklist is open.</li>
 * <li>a step outside the task (Spec.refuse: a save, an opening, an undo, a deletion, a rendering the task does not ask) is
 * refused by the code, not run.</li>
 * <li>the task ends as soon as the code sees it done (Spec.endTools, Spec.reached): the executor is not asked what to do
 * next (after an import that had worked it saved the project).</li>
 * <li>it stops at DONE, FAIL, ASK, ANSWER, after MAX_TURNS turns, after MAX_FAILS failed steps or when it repeats itself
 * (a change that succeeded, repeated beyond MAX_REPEATS: nothing left to do, DONE; a selection or a failed step: FAIL).</li>
 * </ul>
 */
public class AssistantExecutor {
	//Turns at most for a task (one tool each)
	//The end of a step line that is the end of the task, written on the same line: "   DONE", "DONE DONE"
	static final Pattern STEP_THEN_DONE = Pattern.compile("(?:\\s+DONE\\b[^=]*)+$");

	/**
	 * A step line without what the model wrote after its parameters: the 2B copied a text of its prompt or of the result
	 * before ("select_clip name=Statue line=V2   (one tool call, with the parameters of ONE card below)", "line=V2
	 * (already done) (no need to repeat)...", x18 / d04 / x08 of the real benches of 2.0.173): the line V2 read as "V2
	 * (one tool call...", the step failed three times. Cut at a bracket after two spaces or more, and at brackets of
	 * several words ending the line after a value that is not a text to type
	 */
	static String stripComment(String aLine) {
		String aL = aLine.replaceFirst("\\s{2,}\\(.*$", "").trim();
		Matcher aM = TRAILING_COMMENT.matcher(aL);
		if(aM.find()) {
			String aBefore = aL.substring(0, aM.start());
			//The bracket is a part of a text to type ("text=Hello (world)"): kept
			if(!aBefore.matches("(?s).*\\btext=[^=]*$")) {
				aL = aBefore.trim();
			}
		}
		return aL;
	}
	//Brackets of three words or more ending a line ("(the clip is already selected)")
	static final Pattern TRAILING_COMMENT = Pattern.compile("(?:\\s+\\((?:[^()=]*\\s){2,}[^()=]*\\))+\\s*$");

	/**
	 * The values that are one token (a line V2, an axis, a number) without the words written after them ("line=V2 is
	 * correct": "no clip on the line V2 is correct"); the free texts (a name, a path, a text to type, a texture) are kept
	 */
	static void cleanValues(Map<String,Object> aStep) {
		for(Map.Entry<String,Object> aE : aStep.entrySet()) {
			if(!(aE.getValue() instanceof String) || "do".equals(aE.getKey()) || FREE_VALUES.contains(aE.getKey())) {
				continue;
			}
			Matcher aM = ONE_TOKEN.matcher((String)aE.getValue());
			if(aM.matches()) {
				Assistant.log("EXECUTOR", "words after the value of "+aE.getKey()+" left out: "+aE.getValue()+" -> "+aM.group(1));
				aE.setValue(aM.group(1));
			}
		}
		//A time or a number typed into a field of times or numbers, followed by a comment of several words: "type
		//key=ClipStartTime text=00:00:05:00 (the start of the clip)" (a text of a shape keeps its brackets)
		if(aStep.get("text") instanceof String aT && aStep.get("key") instanceof String aK && NUMBER_FIELD.matcher(aK).matches()) {
			Matcher aM = NUMBER_COMMENT.matcher(aT);
			if(aM.matches()) {
				Assistant.log("EXECUTOR", "words after the value of text left out: "+aT+" -> "+aM.group(1));
				aStep.put("text", aM.group(1));
			}
		}
	}
	static final Pattern NUMBER_FIELD = Pattern.compile("(?i).*(time|duration|fade|shift|percent|speed|seconds).*");
	static final Pattern NUMBER_COMMENT = Pattern.compile("(-?\\d[\\d:.,]*\\s*(?:s|%)?)\\s+\\((?:[^()]*\\s){2,}[^()]*\\)\\s*");
	static final Set<String> FREE_VALUES = Set.of("name", "clip", "text", "path", "right", "texture", "color", "target", "label", "item",
			"title", "query", "what", "file", "folder", "media", "object", "objects", "sentence", "processor", "key");
	static final Pattern ONE_TOKEN = Pattern.compile("([VvAa]\\d{1,2}|-?\\d+(?:[.,]\\d+)?%?|[xyzXYZ])\\s+[^=]+");
	static final int MAX_TURNS = 10;
	//Failed steps at most: the task fails
	static final int MAX_FAILS = 3;
	//Lines that are not a valid line at most
	static final int MAX_INVALID = 2;
	//Steps asked again although done (or failed), and DONE refused, at most
	static final int MAX_REPEATS = 2;
	//Tokens of a turn (one line)
	static final int MAX_TOKENS = 120;
	//Characters kept of a result: the last one, the older ones
	static final int RESULT_LAST = 700;
	static final int RESULT_OLD = 160;
	//Characters of the state and of the controls given to a turn
	static final int STATE_MAX = 2200;
	static final int CONTROLS_MAX = 4500;
	//Steps tried before the executor may ASK
	static final int ASK_AFTER = 2;

	/** What the executor needs of the application (the bench gives a simulated one) */
	public interface Env {
		/** The project in a few lines (medias, clips, lines) */
		String state() throws Exception;
		/** The controls of the windows (ids, help keys, texts), null: none */
		String controls() throws Exception;
		/** The step run as gestures; its result. Throws StepFailed with what went wrong */
		String run(Map<String,Object> aStep) throws Exception;
		/** The window as the user sees it now (a PNG file), seen with each turn: null = none */
		default String screen() {
			return null;
		}
		/** The images made by the last steps (captures, thumbnails), to be seen with the next turn; emptied */
		List<String> takeImages();
		/** The user asked to stop */
		boolean stopped();
		/** The language the questions for the user are written in */
		String language();
	}

	/** The model: one turn, the line generated */
	public interface Model {
		String turn(String aSystem,String aUser,List<String> aImages,List<String> aTools,List<String> aHeads) throws Exception;
	}

	/** A step that could not be done */
	public static class StepFailed extends Exception {
		private static final long serialVersionUID = 1L;
		public StepFailed(String aMessage) {
			super(aMessage);
		}
	}

	public enum End {
		/** DONE said (to be controlled by the orchestrator) */
		DONE,
		/** FAIL said, or too many failed steps, or no valid line, or it repeats itself */
		FAILED,
		/** a value is missing after two steps: ASK, the question in text */
		ASK,
		/** the task asked for an information: ANSWER, the answer in text (nothing to control) */
		ANSWER,
		/** MAX_TURNS turns without DONE */
		EXHAUSTED,
		/** stopped by the user */
		STOPPED
	}

	/** What the orchestrator gives the executor for one task */
	public static class Spec {
		/** The task, with the request it comes from when the request is that one task (the other tasks of a request are never given) */
		public String task;
		public List<AssistantCards.Card> cards = new ArrayList<AssistantCards.Card>();
		/** What the orchestrator knows of a previous attempt (null: none) */
		public String hint = null;
		/** The task only reads: it ends with ANSWER (never DONE) */
		public boolean readOnly = false;
		/** The task is not one the tools describe (the action "other"): it may be given up (FAIL) at the first turn */
		public boolean mayFailAtOnce = false;
		/** Goals the orchestrator added, each {text, tool}: ticked by the code when the tool succeeded; DONE is refused
		 * while one is open */
		public List<String[]> goals = new ArrayList<String[]>();
		/** What the task does NOT ask, decided by the orchestrator (a classification that was clear): shown to the executor */
		public List<String> notAsked = new ArrayList<String>();
		/** The documentation the orchestrator chose for this task by navigating the hierarchy (topic, sections, links): null / empty none */
		public String knowledge = null;
		/** What the prompt analyzer found: where the things of the task are, the destination (one fact per line) */
		public String facts = null;
		/** The plan written by the planner before the execution, one numbered step per line */
		public String plan = null;
		/** The steps done by the previous attempts (signature -> result): not done again */
		public final Map<String,String> done = new HashMap<String,String>();
		/**
		 * The steps already done for this task before this attempt (by the code, by the attempt before), each {description,
		 * result, "ok" | "failed"}: listed first in STEPS DONE, in the format of the steps of the executor. A small model copies
		 * whatever looks like a step, so what was done is never said as a free hint ("Before: open_project ...": repeated)
		 */
		public final List<String[]> prior = new ArrayList<String[]>();
		/** Steps tried by the attempts before: DONE and FAIL are allowed at the first turn (STEP only forced it to repeat a step) */
		public int tried = 0;
		/**
		 * The steps the task must not do, checked by the code before they run: why (a save, an opening, an undo, a deletion
		 * or a rendering the task does not ask), null = allowed; this field null: no check. The import of a video saved the
		 * project of the user under another name: nothing asked a save, the executor had the card of the save.
		 */
		public java.util.function.Function<Map<String,Object>,String> refuse = null;
		/** The effect of the task seen by the code (a media more in the library, a clip more on the time lines...); null: none */
		public java.util.function.BooleanSupplier reached = null;
		/**
		 * The tools that ARE the task (add_media for an import): once one of them succeeded, its effect seen (reached) and no
		 * goal open, the task is done and the executor stops there, whatever it would do next (it went on after an import
		 * that had worked and saved the project)
		 */
		public java.util.Set<String> endTools = java.util.Set.of();

		/** The effect of the task is seen (false: no check, or not seen) */
		public boolean isReached() {
			try {
				return reached != null && reached.getAsBoolean();
			}
			catch(Throwable t) {
				return false;
			}
		}

		/** The results of the prior steps that changed something, as the judges read them */
		public String priorChanges() {
			StringBuilder aSB = new StringBuilder();
			for(String[] aL : prior) {
				if("ok".equals(aL[2]) && !isRead(aL[0].split("\\s+")[0])) {
					aSB.append(aL[0]).append(": ").append(oneLine(aL[1], RESULT_LAST)).append("\n");
				}
			}
			return aSB.toString();
		}
	}

	/** What the executor did */
	public static class Result {
		public End end = End.FAILED;
		/** The reason (FAILED), the question (ASK), the answer (ANSWER) */
		public String text = "";
		/** Steps run that changed something (not the reads: inquiries, captures) */
		public int gestures = 0;
		public int turns = 0;
		/** Each step: {description, result, "ok" | "failed" | "skipped"} */
		public final List<String[]> log = new ArrayList<String[]>();

		/** The steps and their results, for the control and for a new attempt */
		public String observations() {
			StringBuilder aSB = new StringBuilder();
			for(String[] aL : log) {
				if("skipped".equals(aL[2])) {
					continue;
				}
				aSB.append(aL[0]).append(": ").append("failed".equals(aL[2]) ? "FAILED, " : "").append(oneLine(aL[1], RESULT_LAST)).append("\n");
			}
			return aSB.toString();
		}

		/** The results of the steps that changed something, as the orchestrator judges them */
		public String changes() {
			StringBuilder aSB = new StringBuilder();
			for(String[] aL : log) {
				if("ok".equals(aL[2]) && !isRead(aL[0].split("\\s+")[0])) {
					aSB.append(aL[0]).append(": ").append(oneLine(aL[1], RESULT_LAST)).append("\n");
				}
			}
			return aSB.toString();
		}

		boolean succeeded(String aTool) {
			for(String[] aL : log) {
				if("ok".equals(aL[2]) && aL[0].split("\\s+")[0].equals(aTool)) {
					return true;
				}
			}
			return false;
		}
	}

	final Model model;
	final Env env;

	public AssistantExecutor(Model aModel,Env aEnv) {
		model = aModel;
		env = aEnv;
	}

	//The tools that only read (nothing changed)
	static boolean isRead(String aTool) {
		return AssistantInquiry.STEPS.contains(aTool) || aTool.equals("capture") || aTool.equals("read_doc") || aTool.equals("wait")
				|| aTool.equals("measure") || aTool.equals("try_3d");
	}

	static String oneLine(String aText,int aMax) {
		String aT = aText == null ? "" : aText.replace("\r", "").trim();
		if(aT.length() > aMax) {
			aT = aT.substring(0, aMax)+"…";
		}
		return aT;
	}

	/** The text of ASK / ANSWER / FAIL without the angle brackets the model writes around it */
	static String text(String aT) {
		String aR = aT.trim();
		if(aR.startsWith("<") && aR.endsWith(">")) {
			aR = aR.substring(1, aR.length()-1).trim();
		}
		return aR;
	}

	/**
	 * The lines the executor may answer at a turn. Before a step is tried: STEP only (a task is tried before it is given
	 * up or called done; FAIL at once only for a task no tool describes). A task that reads ends with ANSWER, never DONE.
	 * ASK once ASK_AFTER steps were tried (a small model asked for everything otherwise).
	 */
	static List<String> heads(int aTried,Spec aSpec) {
		List<String> aH = new ArrayList<String>(List.of("STEP"));
		//(steps tried by an attempt before count: the first turn of the next one had only STEP, so it repeated a step done)
		boolean aAttempted = aTried > 0 || aSpec.tried > 0 || aSpec.mayFailAtOnce;
		if(!aSpec.readOnly && aAttempted) {
			aH.add("DONE");
		}
		if(aAttempted) {
			aH.add("FAIL");
		}
		if(aTried >= ASK_AFTER) {
			aH.add("ASK");
		}
		if(aSpec.readOnly) {
			aH.add("ANSWER");
		}
		return aH;
	}

	/** The protocol: what the executor is, the lines it may answer, its rules; then the cards */
	static String system(String aCards,String aLanguage,List<String> aHeads) {
		StringBuilder aSB = new StringBuilder("You carry out ONE task in the video editor 3Denlive by calling tools, one tool per turn.\n")
			.append("Answer with ONE line and nothing else:\n")
			.append("STEP <tool> key=value ...   (one tool call, with the parameters of ONE card below)\n");
		if(aHeads.contains("DONE")) {
			//(a "DONE decided: <what you chose>" asked here, and a rule to decide by default, made the 4B 4 bits stop after
			//select_clip or invent a path: 11 / 19 against 14 / 19; the defaults are the driver's, see answerDefaults())
			aSB.append("DONE   (the whole task is done)\n");
		}
		if(aHeads.contains("FAIL")) {
			aSB.append("FAIL <reason in 10 words>   (impossible with these tools, even with every value known)\n");
		}
		if(aHeads.contains("ASK")) {
			aSB.append("ASK <one precise question in ").append(aLanguage).append(">   (a value is missing: which file, which name; also when a search found nothing)\n");
		}
		if(aHeads.contains("ANSWER")) {
			aSB.append("ANSWER <the answer in ").append(aLanguage).append(", one or two sentences>   (the task asks for an information: where a file is, what a project holds)\n");
		}
		aSB.append("Rules:\n")
			.append("- Do only this task. No explanation, no comment.\n")
						.append("- Use the tools to find what you need (a file, a project): never ask for what a tool can find.\n")
			.append("- Read the results of the steps done. Never repeat a step that worked. A step that FAILED: try another way.\n")
			.append("- Every GOAL of the list must be ticked [x] before DONE.\n")
			.append("- A tool whose card says AFTER needs that tool first.\n")
			.append("- Names, paths and values exactly as in the task or in a result; never invent a path.\n")
			.append("THE APPLICATION (where things are):\n").append(AssistantCards.world())
			.append("TOOLS:\n").append(aCards);
		return aSB.toString();
	}

	/** The signature of a step (the same step asked again) */
	static String signature(Map<String,Object> aStep) {
		TreeMap<String,String> aM = new TreeMap<String,String>();
		for(Map.Entry<String,Object> aE : aStep.entrySet()) {
			aM.put(aE.getKey(), String.valueOf(aE.getValue()).trim().toLowerCase());
		}
		return aM.toString();
	}

	/** A tool succeeded in this attempt or in the previous ones */
	static boolean toolDone(Spec aSpec,Result aR,String aTool) {
		java.util.regex.Pattern aKey = java.util.regex.Pattern.compile("[{ ]do="+java.util.regex.Pattern.quote(aTool)+"[,}]");
		return aR.succeeded(aTool) || aSpec.done.keySet().stream().anyMatch(k -> aKey.matcher(k).find());
	}

	/**
	 * The goals in force: a continuation of a card (its `then`) only counts once the tool of that card was used, the third
	 * element of the goal ("add the video X and put it on the time lines": after add_media). Asked for every card of the groups
	 * from the start, "put the media on the time lines" stayed open for a task that never adds a media (a 2D to 3D conversion
	 * of a clip already on the time lines: the executor was refused DONE, the task reported not done)
	 */
	static List<String[]> activeGoals(Spec aSpec,Result aR) {
		List<String[]> aL = new ArrayList<String[]>();
		for(String[] aG : aSpec.goals) {
			if(aG.length < 3 || aG[2] == null || toolDone(aSpec, aR, aG[2])) {
				aL.add(aG);
			}
		}
		return aL;
	}

	/** The goals still open (no step of their tool succeeded yet, in this attempt or the previous ones) */
	static List<String[]> openGoals(Spec aSpec,Result aR) {
		List<String[]> aOpen = new ArrayList<String[]>();
		for(String[] aG : activeGoals(aSpec, aR)) {
			if(!toolDone(aSpec, aR, aG[1])) {
				aOpen.add(aG);
			}
		}
		return aOpen;
	}

	/**
	 * The task is done after a successful step of aTool, seen by the code: no goal open, the tool is one that IS the task
	 * (endTools) with its effect seen when it has one (reached), or the effect seen whatever the tool (an import done by
	 * clicks), and no window of the application left open (the executor closes it first)
	 */
	boolean finished(Spec aSpec,Result aR,String aTool) throws Exception {
		if(!openGoals(aSpec, aR).isEmpty()) {
			return false;
		}
		boolean aEnd = aSpec.endTools.contains(aTool) ? aSpec.reached == null || aSpec.isReached() : aSpec.isReached();
		if(!aEnd) {
			return false;
		}
		String aWin = env.controls();
		return aWin == null || aWin.isBlank();
	}

	//The turn in preparation comes with the image of the window (image 1)
	boolean screenGiven = false;

	static final String SCREEN_NOTE = "SCREEN: image 1 is the application window right now (the media list at the left, the monitor in the middle, "
			+"the time lines at the bottom with the lines V1, V2... and A1 and their clips, the panel of the selected clip at the right, any "
			+"window open). Look at it with STATE to understand what the task asks and where things are; what the image shows is really there.\n";

	String user(Spec aSpec,Result aR,List<String[]> aLog,boolean aControls) throws Exception {
		StringBuilder aSB = new StringBuilder("TASK: ").append(aSpec.task).append("\n");
		if(screenGiven) {
			aSB.append(SCREEN_NOTE);
		}
		//Right after the task and before what changes at each turn: the same start of the prompt, read from the cache
		if(aSpec.facts != null && !aSpec.facts.isBlank()) {
			aSB.append("FACTS (where the things of the task are):\n").append(aSpec.facts.trim()).append("\n");
		}
		if(aSpec.knowledge != null && !aSpec.knowledge.isBlank()) {
			aSB.append("KNOWLEDGE (how the application does it; use its tools and values):\n").append(aSpec.knowledge.trim()).append("\n");
		}
		if(aSpec.plan != null && !aSpec.plan.isBlank()) {
			aSB.append("PLAN (the tools to use, in this order, found before from the facts and the knowledge; the values are yours; change it only when a step fails or a result shows another way):\n").append(aSpec.plan.trim()).append("\n");
		}
		if(!activeGoals(aSpec, aR).isEmpty()) {
			aSB.append("GOALS (all required):\n");
			List<String[]> aOpen = openGoals(aSpec, aR);
			for(String[] aG : activeGoals(aSpec, aR)) {
				aSB.append(aOpen.contains(aG) ? "[ ] " : "[x] ").append(aG[0]).append(" (tool ").append(aG[1]).append(")\n");
			}
		}
		for(String aN : aSpec.notAsked) {
			aSB.append("NOT ASKED (do not do it): ").append(aN).append("\n");
		}
		if(aSpec.hint != null && !aSpec.hint.isBlank()) {
			aSB.append("HINT: ").append(oneLine(aSpec.hint, 900)).append("\n");
		}
		aSB.append("STATE:\n").append(oneLine(env.state(), STATE_MAX)).append("\n");
		if(aControls) {
			String aC = env.controls();
			if(aC != null && !aC.isBlank()) {
				aSB.append("CONTROLS:\n").append(AssistantFormat.cutLines(aC.trim(), CONTROLS_MAX)).append("\n");
			}
		}
		if(aLog.isEmpty()) {
			aSB.append("STEPS DONE: none\n");
		}
		else {
			aSB.append("STEPS DONE:\n");
			for(int i = 0;i < aLog.size();i++) {
				String[] aL = aLog.get(i);
				boolean aLast = i == aLog.size()-1;
				String aRes = aL[1] == null ? "" : aL[1];
				String aShown = aLast ? oneLine(aRes, RESULT_LAST) : oneLine(aRes.replace("\n", " | "), RESULT_OLD);
				String aMark = "failed".equals(aL[2]) ? "FAILED: " : "skipped".equals(aL[2]) ? "NOT DONE AGAIN: " : "";
				aSB.append(i+1).append(". ").append(aL[0]).append(" -> ").append(aMark).append(aShown).append("\n");
			}
		}
		aSB.append("Your line?");
		return aSB.toString();
	}

	/** Carries out the task of aSpec */
	public Result run(Spec aSpec) throws Exception {
		Result aR = new Result();
		List<String> aTools = AssistantCards.toolsOf(aSpec.cards);
		String aCardsText = AssistantCards.render(aSpec.cards);
		boolean aControls = AssistantCards.needsControls(aSpec.cards);
		//The cards of the group "controls" (click, type, close_window...): a window opened by a step needs them. Not "any card
		//lists the controls" (select, check, set_value do): the executor then had no way to click "Calculer" of the window
		//of the depth maps (it asked for the blocked select_clip, then a select of a key that does not exist, 8 turns)
		boolean aControlsAdded = aSpec.cards.stream().anyMatch(c -> c.groups.contains("controls"));
		Map<String,String> aFailed = new HashMap<String,String>();
		List<String[]> aLog = new ArrayList<String[]>();
		for(String[] aL : aSpec.prior) {
			aLog.add(aL.clone());
		}
		int aFails = 0, aInvalid = 0, aRepeats = 0, aTried = 0;
		boolean aWindowWarned = false;
		//The model wrote DONE after the step of its line: DONE at the next turn, without asking it
		boolean aPendingDone = false;
		for(int aTurn = 0;aTurn < MAX_TURNS;aTurn++) {
			if(env.stopped()) {
				aR.end = End.STOPPED;
				return aR;
			}
			aR.turns++;
			//A window opened by a step (a question of the application, a file chooser): the cards of the controls are given
			//from now on (click, type, select, close), so that the executor can answer it (the task chose its groups before)
			if(!aControlsAdded && !aSpec.readOnly) {
				String aWin = env.controls();
				if(aWin != null && !aWin.isBlank()) {
					List<AssistantCards.Card> aMore = new ArrayList<AssistantCards.Card>(aSpec.cards);
					for(AssistantCards.Card aC : AssistantCards.cardsOf(List.of("controls"))) {
						if(!aMore.contains(aC)) {
							aMore.add(aC);
						}
					}
					aSpec.cards = aMore;
					aTools = AssistantCards.toolsOf(aMore);
					aCardsText = AssistantCards.render(aMore);
					aControls = true;
					aControlsAdded = true;
					Assistant.log("EXECUTOR", "a window is open: the cards of the controls added");
				}
			}
			String aLine;
			List<String> aHeads = heads(aTried, aSpec);
			try {
				//The window as it is now (after the step before), first of the images of the turn
				String aScreen = env.screen();
				List<String> aImages = new ArrayList<String>();
				if(aScreen != null) {
					aImages.add(aScreen);
				}
				aImages.addAll(env.takeImages());
				screenGiven = aScreen != null;
				aLine = aPendingDone ? "DONE" : model.turn(system(aCardsText, env.language(), aHeads), user(aSpec, aR, aLog, aControls), aImages, aTools, aHeads);
			}
			catch(Assistant.StoppedException e) {
				aR.end = End.STOPPED;
				return aR;
			}
			aLine = aLine == null ? "" : aLine.trim();
			Assistant.log("EXECUTOR TURN "+(aTurn+1), aLine+(aPendingDone ? " (written after the step before on its line)" : ""));
			aPendingDone = false;
			//A step and the end of the task written on one line ("STEP edit_3d_clip clip=Statue at=middle forward=0.3   DONE": the
			//DONE was read as a part of the value, "forward must be a number", three times, then a question to the user; x18 and h13
			//of Qwen3-VL-4B Q8_0 on 2.0.172): the step, then DONE at the next turn, with its checks (goals, windows), if the step worked
			Matcher aTail = STEP_THEN_DONE.matcher(aLine);
			boolean aThenDone = false;
			if(aLine.startsWith("STEP ") && aTail.find()) {
				aLine = aLine.substring(0, aTail.start()).trim();
				aThenDone = true;
				Assistant.log("EXECUTOR", "a step and DONE on one line: the step, then DONE");
			}
			if(aLine.equals("DONE") || aLine.startsWith("DONE ")) {
				List<String[]> aOpen = openGoals(aSpec, aR);
				if(!aOpen.isEmpty()) {
					//DONE refused by the code: a goal is open
					if(++aRepeats > MAX_REPEATS) {
						aR.end = End.FAILED;
						aR.text = "goal not done: "+aOpen.get(0)[0];
						return aR;
					}
					aLog.add(new String[] {"DONE", "refused: the goal \""+aOpen.get(0)[0]+"\" is not done yet. Use the tool "+aOpen.get(0)[1]+".", "failed"});
					continue;
				}
				//A window opened by its steps and still open (the window of the medias after an import, whose Done it never clicked: the
				//request ended with it open): told once, before DONE is accepted; it may be what the task asked to leave open
				if(!aWindowWarned && !aSpec.readOnly) {
					String aWin = env.controls();
					if(aWin != null && !aWin.isBlank()) {
						aWindowWarned = true;
						aLog.add(new String[] {"DONE", "refused once: a window of the application is still open (its controls are in CONTROLS). "
							+"If the task is finished, close it with its own button (Done, Close, OK...) unless the task asks to leave it open; then DONE.", "failed"});
						continue;
					}
				}
				aR.end = End.DONE;
				//What it decided where the task left a choice open ("DONE decided: ...")
				aR.text = text(aLine.substring(4)).replaceFirst("(?i)^decided\\s*:\\s*", "");
				return aR;
			}
			if(aLine.startsWith("FAIL")) {
				aR.end = End.FAILED;
				aR.text = text(aLine.substring(4));
				return aR;
			}
			if(aLine.startsWith("ANSWER")) {
				aR.end = End.ANSWER;
				aR.text = text(aLine.substring(6));
				return aR;
			}
			if(aLine.startsWith("ASK")) {
				aR.end = End.ASK;
				aR.text = text(aLine.substring(3));
				return aR;
			}
			//What the model writes after the parameters (" -> a result it imagines", a comment in brackets, a word of
			//its own) is not a parameter
			Map<String,Object> aStep = aLine.startsWith("STEP ") ? AssistantGUI.stepLine(stripComment(aLine.substring(5).split("\\s+(->|=>|→)\\s*")[0].trim())) : null;
			if(aStep != null) {
				cleanValues(aStep);
			}
			if(aStep == null || !aTools.contains(String.valueOf(aStep.get("do")))) {
				//Not a valid line (the grammar makes it rare)
				if(++aInvalid > MAX_INVALID) {
					aR.end = End.FAILED;
					aR.text = "no valid step";
					return aR;
				}
				aLog.add(new String[] {aLine.isEmpty() ? "(nothing)" : oneLine(aLine, 80), "not a valid line: answer STEP <tool> ...", "failed"});
				continue;
			}
			String aDesc = AssistantGUI.describe(aStep);
			aTried++;
			//A value the tool always needs is missing: not run (refused by the code, so that the executor knows)
			List<String> aMissingParams = AssistantCards.missing(aStep, aSpec.cards);
			if(!aMissingParams.isEmpty()) {
				String aMsg = "missing parameter "+String.join(", ", aMissingParams)+": give it, or find it with a tool";
				aLog.add(new String[] {aDesc, aMsg, "failed"});
				aR.log.add(new String[] {aDesc, aMsg, "failed"});
				if(++aFails >= MAX_FAILS) {
					aR.end = End.FAILED;
					aR.text = aMsg;
					return aR;
				}
				continue;
			}
			//A step outside the task (a save, an opening, an undo, a deletion, a rendering it does not ask): refused by the code
			String aOut = aSpec.refuse == null ? null : aSpec.refuse.apply(aStep);
			if(aOut != null) {
				String aMsg = "NOT DONE, not part of this task: "+aOut+". Do only what the task asks; when it is done: DONE.";
				Assistant.log("EXECUTOR STEP OUTSIDE THE TASK", aDesc+": "+aOut);
				aLog.add(new String[] {aDesc, aMsg, "failed"});
				aR.log.add(new String[] {aDesc, aMsg, "failed"});
				if(++aFails >= MAX_FAILS) {
					aR.end = End.FAILED;
					aR.text = aMsg;
					return aR;
				}
				continue;
			}
			String aSig = signature(aStep);
			if(aSpec.done.containsKey(aSig) || aFailed.containsKey(aSig)) {
				//The same step again: not done again, its result said
				if(++aRepeats > MAX_REPEATS) {
					//Again and again a change that succeeded: it has nothing else to do, the task is done as far as it goes (a
					//FAIL sent the task to a second attempt that did it all again: "turn the 3D logo..., then back to its
					//place" ended with its last key repeated). A selection repeated, a step that failed: not done. The
					//effect of a task the code can see is checked by the orchestrator (controlled(): not seen = not done)
					String aTool = String.valueOf(aStep.get("do"));
					if(aSpec.done.containsKey(aSig) && !aFailed.containsKey(aSig) && !isRead(aTool) && !aTool.startsWith("select_")
							&& aR.gestures+aSpec.tried > 0 && openGoals(aSpec, aR).isEmpty()) {
						Assistant.log("EXECUTOR", "repeats a change already done ("+aDesc+"): nothing left to do, end of the task");
						aR.end = End.DONE;
						aR.text = "";
						return aR;
					}
					aR.end = End.FAILED;
					aR.text = "it repeats itself";
					return aR;
				}
				String aBefore = aSpec.done.containsKey(aSig) ? "already done, its result was: "+aSpec.done.get(aSig)+". Do the next part of the task, or DONE."
						: "already failed: "+aFailed.get(aSig)+". Another way.";
				//A step done before, written again with its DONE: the task is done for it
				aPendingDone = aThenDone && aSpec.done.containsKey(aSig) && !aFailed.containsKey(aSig);
				aLog.add(new String[] {aDesc, aBefore, "skipped"});
				aR.log.add(new String[] {aDesc, aBefore, "skipped"});
				continue;
			}
			try {
				String aResult = env.run(aStep);
				aSpec.done.put(aSig, oneLine(aResult, 200));
				aLog.add(new String[] {aDesc, aResult, "ok"});
				aR.log.add(new String[] {aDesc, aResult, "ok"});
				aPendingDone = aThenDone;
				if(!isRead(String.valueOf(aStep.get("do")))) {
					aR.gestures++;
					//The task done, seen by the code: it ends here (the procedure is the task, nothing after it)
					if(finished(aSpec, aR, String.valueOf(aStep.get("do")))) {
						Assistant.log("EXECUTOR", "the task is done (its effect seen by the code after "+aDesc+"): end of the task");
						aR.end = End.DONE;
						aR.text = "";
						return aR;
					}
				}
			}
			catch(StepFailed e) {
				aFailed.put(aSig, oneLine(e.getMessage(), 200));
				aLog.add(new String[] {aDesc, e.getMessage(), "failed"});
				aR.log.add(new String[] {aDesc, e.getMessage(), "failed"});
				if(++aFails >= MAX_FAILS) {
					aR.end = End.FAILED;
					aR.text = oneLine(e.getMessage(), 120);
					return aR;
				}
			}
		}
		aR.end = End.EXHAUSTED;
		aR.text = "too many steps";
		return aR;
	}
}
