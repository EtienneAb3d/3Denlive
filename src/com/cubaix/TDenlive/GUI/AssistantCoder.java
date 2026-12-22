package com.cubaix.TDenlive.GUI;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.cubaix.TDenlive.ai.Assistant;

/**
 * The AI assistant as a programmer: driving the interface written as code. The model writes short Python functions
 * against the API of the application (distrib/Assistant/api.py, AssistantApi), a kind of text it was trained on far more
 * than our own formats; the code is never run by a Python engine: its trace (the statements, parsed by the script,
 * pyTrace()) is read here call by call, each call made by the gestures of the driver and checked on the project.
 * Many short requests, read in batches by the model (Brain.batch(): the start they share read once):
 * 1. Analysis: the request as main() = one task("...") per thing to do, the result of a task given to the tasks that act
 *    on it (x = task("..."); task("...", x)): the sub-requests and their order;
 * 2. Study: for each task, the parts of the API it needs (a closed choice among the parts of the interface, both
 *    orders, all the tasks in one batch): their documentation down to each parameter goes with the task; an effect is
 *    documented deeper when the code uses it (Effect.configure(): its section of the processor documentation);
 * 3. Plan: for each task, the body of its function, K candidates (the first greedy, the others sampled) of all the
 *    tasks in one batch; each candidate run on a copy of the project SIMULATED (Sim: medias, lines, clips, the effect of
 *    each call); the trace most candidates give kept (a candidate that fails is left out); none: the error given back
 *    to the model (REPAIRS), then the task goes to the executor;
 * 4. Execution: each call of the trace = its gestures (macros of AssistantDriver) on the application (run()), or its
 *    lines (dryRun(), the bench);
 * 5. Verification: each call has its effect on the simulated project; the project of the application read again
 *    after it must show it (the code checks, never the model).
 * The plan of each task (its trigger: the tasks it uses done; its key steps: its calls; its end: their effects seen;
 * its control) is written in the log.
 */
@SuppressWarnings("unchecked")
class AssistantCoder {
	final AssistantPlanner planner;
	final AssistantGUI g;
	AssistantApi api;
	//Candidates of the code of a task (the first greedy)
	static final int K = Integer.getInteger("tde.assistantCodeK", 3);
	//"tasks": the request cut into tasks, each written apart; "whole": one code for the whole request
	static final String MODE = System.getProperty("tde.assistantCodeMode", "tasks");
	//The parts of the API a task needs chosen by decisions; off: the documentation of every part
	static final boolean STUDY = !"off".equals(System.getProperty("tde.assistantCodeStudy"));
	//Temperature of the sampled candidates
	static final double SAMPLE_T = 0.7;
	//New tries of a task whose candidates all fail, the error given back
	static final int REPAIRS = 2;
	//A part of the API kept for a task from this probability (the best one always)
	static final double PART_P = 0.25;
	static final int TASKS_MAX = 6;

	String prompt;

	AssistantCoder(AssistantPlanner aP) {
		planner = aP;
		g = aP.g;
		api = AssistantApi.get();
	}

	/** Coder mode: -Dtde.assistantCode=on (off by default until measured better than the planner) */
	static boolean on() {
		return "on".equals(System.getProperty("tde.assistantCode")) && AssistantApi.get() != null;
	}

	// ===================================================================================================== the project

	static class Med {
		String name, kind = "", var;
		boolean onTimeline;
		//Put on the time lines by this request (a second place() is a mistake: its clip is changed instead)
		boolean placedNow;
		//Built by this request (new_3d_model): its step, whose add_to_timeline a place() without line sets
		Map<String,Object> build;

		boolean sound() {
			return kind.startsWith("sound") || kind.startsWith("audio");
		}

		public String toString() {
			return name;
		}
	}

	static class Ln {
		String name;
		boolean audio;

		public String toString() {
			return name;
		}
	}

	static class Cl {
		Med media;
		Ln line;
		//Its line chosen by the application (place() without a line): taken from the project once made
		boolean lineGuessed;
		double start = Double.NaN, end = Double.NaN, fadeIn, fadeOut;
		final List<String> effects = new ArrayList<String>();
		String var;

		public String toString() {
			return media.name+" (line "+line.name+")";
		}
	}

	static class Fx {
		Cl clip;
		String name;
	}

	/** A value the planning does not know (found by the executor when the code runs) */
	static class Unknown {
		final String what;

		Unknown(String aWhat) {
			what = aWhat;
		}

		public String toString() {
			return "<"+what+">";
		}
	}

	/** The project, simulated: what each call changes */
	static class Sim {
		String project;
		List<String> projects = new ArrayList<String>();
		List<Med> medias = new ArrayList<Med>();
		//The video lines from V1 (the bottom) up, then the sound lines
		List<Ln> lines = new ArrayList<Ln>();
		List<Cl> clips = new ArrayList<Cl>();
		//The clip the last gesture selected or made (its methods need no selection), the line selected
		Cl current;
		Ln selectedLine;

		/** A copy, aMap: each thing of this project -> its copy */
		Sim copy(IdentityHashMap<Object,Object> aMap) {
			Sim aS = new Sim();
			aS.project = project;
			aS.projects = new ArrayList<String>(projects);
			for(Med aM : medias) {
				Med aN = new Med();
				aN.name = aM.name;
				aN.kind = aM.kind;
				aN.var = aM.var;
				aN.onTimeline = aM.onTimeline;
				aN.placedNow = aM.placedNow;
				aN.build = aM.build;
				aS.medias.add(aN);
				aMap.put(aM, aN);
			}
			for(Ln aL : lines) {
				Ln aN = new Ln();
				aN.name = aL.name;
				aN.audio = aL.audio;
				aS.lines.add(aN);
				aMap.put(aL, aN);
			}
			for(Cl aC : clips) {
				Cl aN = new Cl();
				aN.media = (Med)aMap.get(aC.media);
				aN.line = (Ln)aMap.get(aC.line);
				aN.start = aC.start;
				aN.end = aC.end;
				aN.fadeIn = aC.fadeIn;
				aN.fadeOut = aC.fadeOut;
				aN.effects.addAll(aC.effects);
				aN.var = aC.var;
				aN.lineGuessed = aC.lineGuessed;
				aS.clips.add(aN);
				aMap.put(aC, aN);
			}
			aS.current = (Cl)aMap.get(current);
			aS.selectedLine = (Ln)aMap.get(selectedLine);
			return aS;
		}

		/** The lines of a kind, from V1 / A1 */
		List<Ln> stack(boolean aAudio) {
			List<Ln> aL = new ArrayList<Ln>();
			for(Ln aX : lines) {
				if(aX.audio == aAudio) {
					aL.add(aX);
				}
			}
			return aL;
		}

		/** The lines named again by their place, as the application does (V1 = the bottom one) */
		void rename() {
			int aV = 0, aA = 0;
			for(Ln aX : lines) {
				aX.name = aX.audio ? "A"+(++aA) : "V"+(++aV);
			}
		}

		Ln line(String aName) {
			for(Ln aX : lines) {
				if(aX.name.equals(aName)) {
					return aX;
				}
			}
			return null;
		}

		Med media(String aName) {
			for(Med aX : medias) {
				if(aX.name.equals(aName)) {
					return aX;
				}
			}
			return null;
		}

		double montageEnd() {
			double aE = 0;
			for(Cl aC : clips) {
				if(!Double.isNaN(aC.end)) {
					aE = Math.max(aE, aC.end);
				}
			}
			return aE;
		}
	}

	static final Set<String> RESERVED = Set.of("False", "None", "True", "and", "as", "assert", "async", "await", "break", "class",
			"continue", "def", "del", "elif", "else", "except", "finally", "for", "from", "global", "if", "import", "in", "is", "lambda",
			"nonlocal", "not", "or", "pass", "raise", "return", "try", "while", "with", "yield", "print", "len", "min", "max", "list",
			"str", "int", "float", "round", "project", "projects", "main", "task", "self", "line", "clip", "media");

	/** A Python variable for a name of the project, not one of aUsed */
	String varOf(String aName,Set<String> aUsed,String aSuffix) {
		//A media of two files is shown "left.mp4 / right.mp4": named after its first one
		String aFirst = aName.contains(" / ") ? aName.substring(0, aName.indexOf(" / ")) : aName;
		String aB = aFirst.replaceFirst("\\.[A-Za-z0-9]{2,4}$", "").toLowerCase().replaceAll("[^a-z0-9]+", "_").replaceAll("^_+|_+$", "");
		if(aB.isEmpty()) {
			aB = "media";
		}
		if(Character.isDigit(aB.charAt(0))) {
			aB = "m_"+aB;
		}
		aB += aSuffix;
		if(RESERVED.contains(aB) || (api != null && api.fns.containsKey(aB)) || aB.matches("[va][0-9]+")) {
			aB += "_media";
		}
		String aV = aB;
		for(int k = 2;aUsed.contains(aV);k++) {
			aV = aB+"_"+k;
		}
		aUsed.add(aV);
		return aV;
	}

	static final java.util.regex.Pattern FADE_IN = java.util.regex.Pattern.compile("fade in ([0-9.]+) s");
	static final java.util.regex.Pattern FADE_OUT = java.util.regex.Pattern.compile("fade out ([0-9.]+) s");
	static final java.util.regex.Pattern EFFECTS = java.util.regex.Pattern.compile("effects ([^;]*)");

	/** The project as the planner sees it, simulated */
	Sim simOf(AssistantPlanner.World aW) throws Exception {
		Sim aS = new Sim();
		aS.project = aW.projectName();
		aS.projects = new ArrayList<String>(aW.projects().keySet());
		for(AssistantPlanner.Ent aE : aW.lines()) {
			Ln aL = new Ln();
			aL.name = aE.name;
			aL.audio = aE.audio;
			aS.lines.add(aL);
		}
		Set<String> aUsed = new java.util.HashSet<String>();
		for(AssistantPlanner.Ent aE : aW.medias()) {
			Med aM = new Med();
			aM.name = aE.name;
			aM.kind = aE.kind == null ? "" : aE.kind;
			aM.onTimeline = aE.used;
			aM.var = varOf(aM.name, aUsed, "");
			aS.medias.add(aM);
		}
		for(AssistantPlanner.Ent aE : aW.clips()) {
			Cl aC = new Cl();
			aC.media = aS.media(aE.name);
			if(aC.media == null) {
				aC.media = new Med();
				aC.media.name = aE.name;
				aC.media.kind = aE.kind == null ? "" : aE.kind;
				aC.media.onTimeline = true;
				aC.media.var = varOf(aE.name, aUsed, "");
				aS.medias.add(aC.media);
			}
			aC.line = aS.line(aE.line);
			if(aC.line == null) {
				continue;
			}
			aC.start = aE.start;
			aC.end = aE.end;
			String aX = aE.extra == null ? "" : aE.extra;
			java.util.regex.Matcher aM = FADE_IN.matcher(aX);
			if(aM.find()) {
				aC.fadeIn = Double.parseDouble(aM.group(1));
			}
			aM = FADE_OUT.matcher(aX);
			if(aM.find()) {
				aC.fadeOut = Double.parseDouble(aM.group(1));
			}
			aM = EFFECTS.matcher(aX);
			if(aM.find()) {
				//"effects BrightnessContrast Speed (off)" (the application), "effects BrightnessContrast, Speed" (the bench)
				for(String aF : aM.group(1).split("[,\\s]+")) {
					if(!aF.isBlank() && !aF.equals("(off)")) {
						aC.effects.add(aF.trim());
					}
				}
			}
			aC.var = varOf(aC.media.name, aUsed, "_"+aC.line.name.toLowerCase());
			aS.clips.add(aC);
		}
		return aS;
	}

	static String py(String aS) {
		return aS == null ? "None" : "\""+aS.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", " ")+"\"";
	}

	static String num(double aV) {
		if(Double.isNaN(aV)) {
			return "None";
		}
		return String.format(java.util.Locale.ROOT, "%.1f", aV);
	}

	/** The project as Python variables (THE PROJECT NOW of the prompts) */
	String stateCode(Sim aS) {
		StringBuilder aSB = new StringBuilder();
		aSB.append("project = ").append(aS.project == null ? "None  # never saved" : py(aS.project)).append("\n");
		aSB.append("projects = [");
		for(int i = 0;i < aS.projects.size() && i < 30;i++) {
			aSB.append(i > 0 ? ", " : "").append(py(aS.projects.get(i)));
		}
		aSB.append("]  # the projects on the disk\n\n# The library (media list)\n");
		if(aS.medias.isEmpty()) {
			aSB.append("# (empty)\n");
		}
		for(Med aM : aS.medias) {
			aSB.append(aM.var).append(" = Media(").append(py(aM.name)).append(", kind=").append(py(aM.kind))
				.append(", on_timeline=").append(aM.onTimeline ? "True" : "False").append(")\n");
		}
		aSB.append("\n# The time lines: the video lines from the bottom (V1, under the others) up, then the sound lines\n");
		for(Ln aL : aS.lines) {
			aSB.append(aL.name).append(" = Line(").append(py(aL.name)).append(aL.audio ? ", audio=True" : "").append(")\n");
		}
		for(Cl aC : aS.clips) {
			aSB.append(aC.var).append(" = Clip(").append(aC.media.var).append(", line=").append(aC.line.name).append(", start=")
				.append(num(aC.start)).append(", end=").append(num(aC.end));
			if(aC.fadeIn > 0) {
				aSB.append(", fade_in=").append(num(aC.fadeIn));
			}
			if(aC.fadeOut > 0) {
				aSB.append(", fade_out=").append(num(aC.fadeOut));
			}
			if(!aC.effects.isEmpty()) {
				aSB.append(", effects=[");
				for(int i = 0;i < aC.effects.size();i++) {
					aSB.append(i > 0 ? ", " : "").append(py(aC.effects.get(i)));
				}
				aSB.append("]");
			}
			aSB.append(")\n");
		}
		if(aS.clips.isEmpty()) {
			aSB.append("# (no clip on the time lines)\n");
		}
		return aSB.toString();
	}

	// ===================================================================================================== the tasks

	static class Task {
		int index;
		String text;
		//The tasks whose result this one acts on (their index), and the names of their results in its code
		final List<Integer> inputs = new ArrayList<Integer>();
		final List<String> params = new ArrayList<String>();
		//The variable of main() holding its result (null: none)
		String outVar;
		//A question (answered from the documentation)
		boolean question;
		List<String> parts = new ArrayList<String>();
		//The answers of the model (text, trace, error), the run kept
		List<Object> candidates = new ArrayList<Object>();
		Run run;
		//The answer of the model kept (its trace), its code
		Object kept;
		String code;
		Object result;
		String failed;

		public String toString() {
			return (index+1)+". "+text+(inputs.isEmpty() ? "" : " (uses the result of task "+inputs.stream().map(i -> ""+(i+1)).toList()+")");
		}
	}

	static final String SYSTEM = "You are the programmer of the video editor 3Denlive. You write Python code with its API (below): the "
			+"application makes each call on its interface, in order, and checks it.\n"
			+"Rules:\n"
			+"- Only the functions and methods of the API. The objects of the project are the variables of THE PROJECT NOW: use them "
			+"(beach, beach_v2, V2...), never their names as text.\n"
			+"- A question about the application (how, what is, why) or a greeting: answer(question).\n"
			+"- Do exactly what is asked, nothing more: no save, no undo, no other change. An optional argument (a line, a start, a "
			+"duration) only when the user says it: the application has its defaults.\n"
			+"- Values: the numbers the user says; a time relative to another clip computed from it (other.end - 2).\n"
			+"- Short code, one call per line, no comment, no print, no import.";

	/** The start shared by the prompts of a request: the API, the project, the request */
	String head(Sim aS) {
		StringBuilder aSB = new StringBuilder("# ===== API of 3Denlive =====\n").append(api.listing())
			.append("\n# ===== THE PROJECT NOW =====\n").append(stateCode(aS))
			.append("\n# ===== REQUEST OF THE USER (any language) =====\n");
		for(String aL : prompt.split("\n")) {
			aSB.append("# ").append(aL).append("\n");
		}
		return aSB.toString();
	}

	static Map<String,Object> gen(String aUser,String aPrefill,List<String> aNames,int aMax,double aTemp,int aSeed) {
		Map<String,Object> aI = new LinkedHashMap<String,Object>();
		aI.put("system", SYSTEM);
		aI.put("messages", List.of(Map.of("role", "user", "text", aUser)));
		aI.put("prefill", aPrefill);
		aI.put("max_tokens", aMax);
		aI.put("code", aNames);
		aI.put("parse", "python");
		//The body ends at a line that is not indented (another def, a call of main()...)
		aI.put("stop_re", "\\n(?=[^ \\t\\n])");
		aI.put("stop", List.of("```"));
		if(aTemp > 0) {
			aI.put("temperature", aTemp);
			aI.put("top_p", 0.95);
			aI.put("seed", aSeed);
		}
		return aI;
	}

	static Map<String,Object> decision(String aState,String aQuestion,LinkedHashMap<String,String> aOpts) {
		Map<String,Object> aD = new LinkedHashMap<String,Object>();
		aD.put("type", "choice");
		aD.put("state", aState);
		aD.put("question", aQuestion);
		aD.put("options", aOpts);
		return Map.of("decide", aD);
	}

	/**
	 * 1. The request as tasks: a Python list of texts, one per thing to do (main() of task("...") calls was refused by the
	 * model: it wrote the API calls themselves, then, its calls forbidden, calls without parentheses). Each task gets the
	 * results of the tasks before it (result_1...)
	 */
	List<Task> analyze(Sim aS) throws Exception {
		String aUser = head(aS)+"\n# The request as a list of tasks: one sentence in English per thing to do, in the order of the request, "
				+"with all its details (names, numbers, lines, colors, places, materials). One thing described with its details is ONE task. "
				+"A question about the application (how, why, what is) or a greeting: one task \"answer: <the question>\".";
		Map<String,Object> aI = gen(aUser, "tasks = [\n", List.of("__no_call__"), 200, 0, 0);
		aI.remove("parse");
		aI.put("stop", List.of("]", "```"));
		aI.remove("stop_re");
		List<Object> aR = planner.brain.batch(List.of(aI));
		if(aR == null) {
			throw new Assistant.StoppedException();
		}
		List<Task> aTasks = new ArrayList<Task>();
		java.util.regex.Matcher aM = java.util.regex.Pattern.compile("\"((?:[^\"\\\\]|\\\\.)*)\"").matcher(String.valueOf(aR.get(0)));
		while(aM.find() && aTasks.size() < TASKS_MAX) {
			String aTx = aM.group(1).replace("\\\"", "\"").trim();
			if(aTx.isEmpty() || aTasks.stream().anyMatch(t -> AssistantPlanner.sameWords(t.text, aTx))) {
				continue;
			}
			Task aT = new Task();
			aT.index = aTasks.size();
			aT.text = aTx;
			if(aT.text.toLowerCase().startsWith("answer:")) {
				aT.question = true;
				aT.text = aT.text.substring(7).trim();
			}
			aTasks.add(aT);
		}
		if(aTasks.isEmpty()) {
			Task aT = new Task();
			aT.text = prompt;
			aTasks.add(aT);
		}
		//Every task gets the results of the tasks before it
		for(Task aT : aTasks) {
			for(int i = 0;i < aT.index;i++) {
				if(!aTasks.get(i).question) {
					aT.inputs.add(i);
					aT.params.add("result_"+(i+1));
				}
			}
		}
		Assistant.log("CODER: THE TASKS", aR.get(0)+"\n->\n"+String.join("\n", aTasks.stream().map(Task::toString).toList()));
		return aTasks;
	}

	/** The statements of the body of the function an answer of the model wrote (its first def) */
	static List<Object> body(Object aAnswer) {
		if(!(aAnswer instanceof Map)) {
			return List.of();
		}
		Object aT = ((Map<String,Object>)aAnswer).get("trace");
		if(!(aT instanceof List)) {
			return List.of();
		}
		for(Object aSt : (List<Object>)aT) {
			if(aSt instanceof Map && "def".equals(((Map<String,Object>)aSt).get("kind"))) {
				Object aB = ((Map<String,Object>)aSt).get("body");
				return aB instanceof List ? (List<Object>)aB : List.of();
			}
		}
		return (List<Object>)aT;
	}

	static String text(Object aAnswer) {
		return aAnswer instanceof Map ? String.valueOf(((Map<String,Object>)aAnswer).get("text")) : String.valueOf(aAnswer);
	}

	/** 2. The parts of the API each task needs: a choice among the parts, both orders, every task in one batch */
	void study(List<Task> aTasks) throws Exception {
		List<Task> aAsked = new ArrayList<Task>();
		List<Map<String,Object>> aItems = new ArrayList<Map<String,Object>>();
		LinkedHashMap<String,String> aOpts = api.partOptions();
		List<String> aRevKeys = new ArrayList<String>(aOpts.keySet());
		java.util.Collections.reverse(aRevKeys);
		LinkedHashMap<String,String> aRev = new LinkedHashMap<String,String>();
		for(String aK : aRevKeys) {
			aRev.put(aK, aOpts.get(aK));
		}
		for(Task aT : aTasks) {
			if(aT.question || !STUDY) {
				continue;
			}
			String aState = "Request of the user: "+prompt+"\nTask: "+aT.text;
			aItems.add(decision(aState, "Which part of the application does this task use?", aOpts));
			aItems.add(decision(aState, "Which part of the application does this task use?", aRev));
			aAsked.add(aT);
		}
		if(!STUDY) {
			for(Task aT : aTasks) {
				aT.parts = new ArrayList<String>(aOpts.keySet());
			}
			return;
		}
		if(aItems.isEmpty()) {
			return;
		}
		List<Object> aR = planner.brain.batch(aItems);
		if(aR == null) {
			throw new Assistant.StoppedException();
		}
		for(int i = 0;i < aAsked.size();i++) {
			Map<String,Object> aA = (Map<String,Object>)aR.get(2*i), aB = (Map<String,Object>)aR.get(2*i+1);
			List<Map.Entry<String,Double>> aP = new ArrayList<Map.Entry<String,Double>>();
			for(String aK : aOpts.keySet()) {
				double aV = (((Number)aA.getOrDefault(aK, 0.0)).doubleValue()+((Number)aB.getOrDefault(aK, 0.0)).doubleValue())/2;
				aP.add(Map.entry(aK, aV));
			}
			aP.sort((x, y) -> Double.compare(y.getValue(), x.getValue()));
			Task aT = aAsked.get(i);
			aT.parts = new ArrayList<String>();
			for(Map.Entry<String,Double> aE : aP) {
				if(aT.parts.isEmpty() || aE.getValue() >= PART_P) {
					aT.parts.add(aE.getKey());
				}
			}
			Assistant.log("CODER: STUDY OF THE TASK", aT.text+" -> "+aT.parts+" "+aP);
		}
	}

	/** The function a task is written in: its name, its parameters, its docstring (the prefill of its answer) */
	static String defOf(Task aT) {
		return "def task_"+(aT.index+1)+"("+String.join(", ", aT.params)+"):\n    \"\"\""+aT.text.replace("\"\"\"", "'")+"\"\"\"\n    ";
	}

	/** The prompt of the code of a task (aRepair: a first code and its error, null: none) */
	String taskPrompt(Sim aS,List<Task> aTasks,Task aT,String aRepair) {
		StringBuilder aSB = new StringBuilder(head(aS));
		aSB.append("# The tasks of the request:\n");
		for(Task aX : aTasks) {
			aSB.append("#   ").append(aX).append("\n");
		}
		aSB.append("\n# ===== DOCUMENTATION OF THE PARTS THIS TASK USES =====\n").append(api.partText(aT.parts));
		aSB.append("\n# Write the body of task_").append(aT.index+1).append(": this task only (the other tasks are done apart), with the API "
				+"and the variables of the project; return what the task makes (a new clip, media or line) when it makes one.");
		for(int k = 0;k < aT.inputs.size();k++) {
			aSB.append("\n# ").append(aT.params.get(k)).append(" = what task ").append(aT.inputs.get(k)+1).append(" made (")
				.append(aTasks.get(aT.inputs.get(k)).text).append("), None if it made nothing");
		}
		if(aRepair != null) {
			aSB.append("\n").append(aRepair);
		}
		return aSB.toString();
	}

	/** The code of the whole request in one function (MODE "whole") */
	String wholePrompt(Sim aS) {
		List<String> aAll = new ArrayList<String>();
		for(AssistantApi.Part aP : api.parts) {
			aAll.add(aP.id);
		}
		return head(aS)+"\n# ===== DOCUMENTATION =====\n"+api.partText(aAll)
				+"\n# Write main(): the whole request with the API and the variables of the project, in the order of the request.";
	}

	// ===================================================================================================== the interpreter

	static class CodeError extends Exception {
		private static final long serialVersionUID = 1L;
		final int line;

		CodeError(String aMsg,int aLine) {
			super(aMsg);
			line = aLine;
		}
	}

	/** One run of a code on a project (simulated: the steps only; real: each call made on the application) */
	class Run {
		final Sim sim;
		final Map<String,Object> vars = new LinkedHashMap<String,Object>();
		final boolean real;
		final List<Map<String,Object>> steps = new ArrayList<Map<String,Object>>();
		//The calls made: source line, its steps (from, to in steps)
		final List<Object[]> calls = new ArrayList<Object[]>();
		Object ret;
		boolean returned;
		String error;
		int errorLine;
		//The task it does, the steps made on the application (their results), a question of the executor to the user
		Task task;
		final List<String> done = new ArrayList<String>();
		AssistantPlanner.Part asking;

		Run(Sim aSim,boolean aReal) {
			sim = aSim;
			real = aReal;
			vars.put("project", aSim.project);
			vars.put("projects", new ArrayList<Object>(aSim.projects));
			for(Med aM : aSim.medias) {
				vars.put(aM.var, aM);
			}
			for(Ln aL : aSim.lines) {
				vars.put(aL.name, aL);
			}
			for(Cl aC : aSim.clips) {
				if(aC.var != null) {
					vars.put(aC.var, aC);
				}
			}
		}

		/** The lines of its steps (the bench, the vote) */
		List<String> lines() {
			List<String> aL = new ArrayList<String>();
			for(Map<String,Object> aS : steps) {
				aL.addAll(stepLines(aS));
			}
			return aL;
		}
	}

	/** The lines of a step: "do key=value ...", the objects of a 3D model, "executor[groups]: task", "answer: question" */
	static List<String> stepLines(Map<String,Object> aS) {
		List<String> aL = new ArrayList<String>();
		String aDo = String.valueOf(aS.get("do"));
		if("@executor".equals(aDo)) {
			Object aG = aS.get("groups");
			aL.add("executor"+(aG instanceof List ? "["+String.join(",", (List<String>)aG)+"]" : "")+": "+aS.get("task"));
			return aL;
		}
		if("@answer".equals(aDo)) {
			aL.add("answer: "+aS.get("question"));
			return aL;
		}
		StringBuilder aSB = new StringBuilder(aDo);
		List<Object> aObjs = null;
		for(Map.Entry<String,Object> aE : aS.entrySet()) {
			if("do".equals(aE.getKey()) || aE.getKey().startsWith("_")) {
				continue;
			}
			if("objects".equals(aE.getKey()) && aE.getValue() instanceof List) {
				aObjs = (List<Object>)aE.getValue();
				continue;
			}
			aSB.append(" ").append(aE.getKey()).append("=").append(aE.getValue());
		}
		aL.add(aSB.toString());
		if(aObjs != null) {
			for(Object aO : aObjs) {
				StringBuilder aOB = new StringBuilder("object");
				if(aO instanceof Map) {
					for(Map.Entry<String,Object> aE : ((Map<String,Object>)aO).entrySet()) {
						aOB.append(" ").append(aE.getKey()).append("=").append(aE.getValue());
					}
				}
				aL.add(aOB.toString());
			}
		}
		return aL;
	}

	static Map<String,Object> step(String aDo,Object... aKV) {
		return AssistantPlanner.step(aDo, aKV);
	}

	/** A step made by the code (its media resolved later: a 3D model named when it is built) */
	void emit(Run aR,Map<String,Object> aS) {
		aR.steps.add(aS);
	}

	void execBody(Run aR,List<Object> aBody) throws Exception {
		for(Object aO : aBody) {
			if(aR.returned) {
				return;
			}
			if(g != null && g.stopRequested) {
				throw new Assistant.StoppedException();
			}
			Map<String,Object> aSt = (Map<String,Object>)aO;
			int aLine = ((Number)aSt.getOrDefault("line", 0.0)).intValue();
			String aKind = String.valueOf(aSt.get("kind"));
			switch(aKind) {
				case "assign": {
					Map<String,Object> aT = (Map<String,Object>)aSt.get("target");
					Object aV = eval(aR, aSt.get("value"), aLine);
					if(aT != null && aT.get("name") != null) {
						aR.vars.put((String)aT.get("name"), aV);
					}
					else if(aT != null && aT.get("attr") instanceof List) {
						List<Object> aA = (List<Object>)aT.get("attr");
						int aFrom = aR.steps.size();
						setAttr(aR, eval(aR, aA.get(0), aLine), (String)aA.get(1), aV, aLine);
						perform(aR, aFrom, aLine, String.valueOf(aSt.get("src")));
					}
					else {
						throw new CodeError("SyntaxError: only a variable or an attribute can be assigned", aLine);
					}
					break;
				}
				case "expr":
					eval(aR, aSt.get("value"), aLine);
					break;
				case "return":
					aR.ret = aSt.get("value") == null ? null : eval(aR, aSt.get("value"), aLine);
					aR.returned = true;
					break;
				case "if":
					execBody(aR, (List<Object>)(truthy(eval(aR, aSt.get("test"), aLine)) ? aSt.get("body") : aSt.get("else")));
					break;
				case "for": {
					Object aIt = eval(aR, aSt.get("iter"), aLine);
					Map<String,Object> aT = (Map<String,Object>)aSt.get("target");
					if(!(aIt instanceof List) || aT == null || aT.get("name") == null) {
						throw new CodeError("TypeError: a for loop goes over a list into a variable", aLine);
					}
					for(Object aX : new ArrayList<Object>((List<Object>)aIt)) {
						aR.vars.put((String)aT.get("name"), aX);
						execBody(aR, (List<Object>)aSt.get("body"));
					}
					break;
				}
				case "pass":
				case "assert":
					break;
				default:
					throw new CodeError("SyntaxError: not supported here: "+aSt.get("src"), aLine);
			}
		}
	}

	static boolean truthy(Object aV) {
		if(aV == null) {
			return false;
		}
		if(aV instanceof Boolean) {
			return (Boolean)aV;
		}
		if(aV instanceof Number) {
			return ((Number)aV).doubleValue() != 0;
		}
		if(aV instanceof String) {
			return !((String)aV).isEmpty();
		}
		if(aV instanceof List) {
			return !((List<?>)aV).isEmpty();
		}
		return true;
	}

	static String typeName(Object aV) {
		return aV == null ? "None" : aV instanceof Med ? "Media" : aV instanceof Cl ? "Clip" : aV instanceof Ln ? "Line" : aV instanceof Fx ? "Effect"
				: aV instanceof String ? "str" : aV instanceof Number ? "float" : aV instanceof Boolean ? "bool" : aV instanceof List ? "list" : "object";
	}

	Object eval(Run aR,Object aE,int aLine) throws Exception {
		if(!(aE instanceof Map)) {
			return null;
		}
		Map<String,Object> aM = (Map<String,Object>)aE;
		if(aM.containsKey("const")) {
			return aM.get("const");
		}
		if(aM.containsKey("name")) {
			String aN = (String)aM.get("name");
			if(aR.vars.containsKey(aN)) {
				return aR.vars.get(aN);
			}
			if("None".equals(aN)) {
				return null;
			}
			throw new CodeError("NameError: name '"+aN+"' is not defined (use the variables of THE PROJECT NOW)", aLine);
		}
		if(aM.containsKey("attr")) {
			List<Object> aA = (List<Object>)aM.get("attr");
			return getAttr(eval(aR, aA.get(0), aLine), (String)aA.get(1), aLine);
		}
		if(aM.containsKey("call")) {
			List<Object> aArgs = new ArrayList<Object>();
			for(Object aX : (List<Object>)aM.getOrDefault("args", List.of())) {
				aArgs.add(eval(aR, aX, aLine));
			}
			Map<String,Object> aKw = new LinkedHashMap<String,Object>();
			for(Map.Entry<String,Object> aX : ((Map<String,Object>)aM.getOrDefault("kw", Map.of())).entrySet()) {
				aKw.put(aX.getKey(), eval(aR, aX.getValue(), aLine));
			}
			return call(aR, (Map<String,Object>)aM.get("call"), aArgs, aKw, aLine);
		}
		if(aM.containsKey("op")) {
			Object aL = eval(aR, aM.get("l"), aLine), aRt = eval(aR, aM.get("r"), aLine);
			String aOp = (String)aM.get("op");
			if(aL instanceof Unknown || aRt instanceof Unknown) {
				return aL instanceof Unknown ? aL : aRt;
			}
			if("Add".equals(aOp) && (aL instanceof String || aRt instanceof String)) {
				return String.valueOf(aL)+aRt;
			}
			double aX = number(aL, aLine), aY = number(aRt, aLine);
			if(Double.isNaN(aX) || Double.isNaN(aY)) {
				return Double.NaN;
			}
			switch(aOp) {
				case "Add": return aX+aY;
				case "Sub": return aX-aY;
				case "Mult": return aX*aY;
				case "Div": return aX/aY;
				case "FloorDiv": return Math.floor(aX/aY);
				case "Mod": return aX%aY;
				default: throw new CodeError("TypeError: operator "+aOp+" not supported", aLine);
			}
		}
		if(aM.containsKey("neg")) {
			return -number(eval(aR, aM.get("neg"), aLine), aLine);
		}
		if(aM.containsKey("not")) {
			return !truthy(eval(aR, aM.get("not"), aLine));
		}
		if(aM.containsKey("and")) {
			Object aV = true;
			for(Object aX : (List<Object>)aM.get("and")) {
				aV = eval(aR, aX, aLine);
				if(!truthy(aV)) {
					return aV;
				}
			}
			return aV;
		}
		if(aM.containsKey("or")) {
			Object aV = false;
			for(Object aX : (List<Object>)aM.get("or")) {
				aV = eval(aR, aX, aLine);
				if(truthy(aV)) {
					return aV;
				}
			}
			return aV;
		}
		if(aM.containsKey("cmp")) {
			Object aL = eval(aR, aM.get("l"), aLine);
			List<Object> aOps = (List<Object>)aM.get("cmp");
			List<Object> aRs = (List<Object>)aM.get("r");
			for(int i = 0;i < aOps.size();i++) {
				Object aRt = eval(aR, aRs.get(i), aLine);
				if(!compare((String)aOps.get(i), aL, aRt, aLine)) {
					return false;
				}
				aL = aRt;
			}
			return true;
		}
		if(aM.containsKey("list")) {
			List<Object> aL = new ArrayList<Object>();
			for(Object aX : (List<Object>)aM.get("list")) {
				aL.add(eval(aR, aX, aLine));
			}
			return aL;
		}
		if(aM.containsKey("index")) {
			List<Object> aA = (List<Object>)aM.get("index");
			Object aL = eval(aR, aA.get(0), aLine);
			Object aI = eval(aR, aA.get(1), aLine);
			if(aL instanceof List && aI instanceof Number) {
				List<Object> aX = (List<Object>)aL;
				int k = ((Number)aI).intValue();
				k = k < 0 ? aX.size()+k : k;
				if(k < 0 || k >= aX.size()) {
					throw new CodeError("IndexError: list index out of range", aLine);
				}
				return aX.get(k);
			}
			throw new CodeError("TypeError: only a list can be indexed", aLine);
		}
		throw new CodeError("SyntaxError: not supported here: "+aM.getOrDefault("src", aM), aLine);
	}

	boolean compare(String aOp,Object aL,Object aR,int aLine) throws CodeError {
		switch(aOp) {
			case "Eq": return eq(aL, aR);
			case "NotEq": return !eq(aL, aR);
			case "Is": return aL == aR || eq(aL, aR);
			case "IsNot": return !(aL == aR || eq(aL, aR));
			case "In": return aR instanceof List ? ((List<?>)aR).stream().anyMatch(x -> eq(x, aL)) : String.valueOf(aR).contains(String.valueOf(aL));
			case "NotIn": return !(aR instanceof List ? ((List<?>)aR).stream().anyMatch(x -> eq(x, aL)) : String.valueOf(aR).contains(String.valueOf(aL)));
		}
		double aX = number(aL, aLine), aY = number(aR, aLine);
		switch(aOp) {
			case "Lt": return aX < aY;
			case "LtE": return aX <= aY;
			case "Gt": return aX > aY;
			case "GtE": return aX >= aY;
		}
		throw new CodeError("TypeError: comparison "+aOp+" not supported", aLine);
	}

	static boolean eq(Object aA,Object aB) {
		if(aA instanceof Number && aB instanceof Number) {
			return ((Number)aA).doubleValue() == ((Number)aB).doubleValue();
		}
		return aA == null ? aB == null : aA == aB || aA.equals(aB);
	}

	static double number(Object aV,int aLine) throws CodeError {
		if(aV instanceof Number) {
			return ((Number)aV).doubleValue();
		}
		if(aV instanceof Boolean) {
			return (Boolean)aV ? 1 : 0;
		}
		throw new CodeError("TypeError: a number is needed, not "+typeName(aV)+(aV == null ? "" : " ("+aV+")"), aLine);
	}

	Object getAttr(Object aO,String aA,int aLine) throws CodeError {
		if(aO instanceof Unknown) {
			return aO;
		}
		if(aO instanceof Med) {
			Med aM = (Med)aO;
			switch(aA) {
				case "name": return aM.name;
				case "kind": return aM.kind;
				case "on_timeline": return aM.onTimeline;
			}
		}
		else if(aO instanceof Cl) {
			Cl aC = (Cl)aO;
			switch(aA) {
				case "media": return aC.media;
				case "name": return aC.media.name;
				case "line": return aC.line;
				case "start": return aC.start;
				case "end": return aC.end;
				case "duration": return aC.end-aC.start;
				case "fade_in": return aC.fadeIn;
				case "fade_out": return aC.fadeOut;
				case "effects": return new ArrayList<Object>(aC.effects);
			}
		}
		else if(aO instanceof Ln) {
			Ln aL = (Ln)aO;
			switch(aA) {
				case "name": return aL.name;
				case "audio": return aL.audio;
			}
		}
		else if(aO instanceof Fx) {
			if("name".equals(aA)) {
				return ((Fx)aO).name;
			}
		}
		throw new CodeError("AttributeError: '"+typeName(aO)+"' object has no attribute '"+aA+"'", aLine);
	}

	/** clip.start = 5, clip.fade_in = 1...: the method that changes it */
	void setAttr(Run aR,Object aO,String aA,Object aV,int aLine) throws Exception {
		if(aO instanceof Cl) {
			String aM = switch(aA) {
				case "start", "line" -> "move";
				case "duration" -> "set_duration";
				case "end" -> "set_end";
				case "fade_in" -> "fade_in";
				case "fade_out" -> "fade_out";
				default -> null;
			};
			if(aM != null) {
				Map<String,Object> aKw = new LinkedHashMap<String,Object>();
				aKw.put("move".equals(aM) ? aA : api.fn("Clip", aM).params.get(0)[0], aV);
				method(aR, "Clip", aO, aM, bind(api.fn("Clip", aM), List.of(), aKw, aLine), aLine);
				return;
			}
		}
		throw new CodeError("AttributeError: '"+typeName(aO)+"' attribute '"+aA+"' cannot be set: call its method", aLine);
	}

	/** The arguments of a call by the names of the parameters (defaults filled) */
	Map<String,Object> bind(AssistantApi.Fn aF,List<Object> aArgs,Map<String,Object> aKw,int aLine) throws CodeError {
		Map<String,Object> aB = new LinkedHashMap<String,Object>();
		List<String> aNames = new ArrayList<String>();
		for(String[] aP : aF.params) {
			aNames.add(aP[0]);
		}
		if(aArgs.size() > aNames.size()) {
			throw new CodeError("TypeError: "+aF.name+"() takes "+aNames.size()+" arguments ("+String.join(", ", aNames)+"), "+aArgs.size()+" given", aLine);
		}
		for(int i = 0;i < aArgs.size();i++) {
			aB.put(aNames.get(i), aArgs.get(i));
		}
		for(Map.Entry<String,Object> aE : aKw.entrySet()) {
			if(!aNames.contains(aE.getKey())) {
				throw new CodeError("TypeError: "+aF.name+"() got an unexpected keyword argument '"+aE.getKey()+"' (its parameters: "+String.join(", ", aNames)+")", aLine);
			}
			aB.put(aE.getKey(), aE.getValue());
		}
		for(String[] aP : aF.params) {
			if(!aB.containsKey(aP[0])) {
				if(aP[1] == null) {
					throw new CodeError("TypeError: "+aF.name+"() missing the argument '"+aP[0]+"'", aLine);
				}
				aB.put(aP[0], literal(aP[1]));
			}
		}
		return aB;
	}

	static Object literal(String aS) {
		String aT = aS.trim();
		if(aT.equals("None")) {
			return null;
		}
		if(aT.equals("True") || aT.equals("False")) {
			return aT.equals("True");
		}
		if(aT.startsWith("\"") || aT.startsWith("'")) {
			return aT.substring(1, aT.length()-1);
		}
		try {
			return Double.parseDouble(aT);
		}
		catch(NumberFormatException e) {
			return aT;
		}
	}

	Object call(Run aR,Map<String,Object> aCallee,List<Object> aArgs,Map<String,Object> aKw,int aLine) throws Exception {
		if(aCallee.get("name") != null) {
			String aN = (String)aCallee.get("name");
			switch(aN) {
				case "len": return (double)(aArgs.get(0) instanceof List ? ((List<?>)aArgs.get(0)).size() : String.valueOf(aArgs.get(0)).length());
				case "min": case "max": {
					List<Object> aL = aArgs.size() == 1 && aArgs.get(0) instanceof List ? (List<Object>)aArgs.get(0) : aArgs;
					double aV = "min".equals(aN) ? Double.MAX_VALUE : -Double.MAX_VALUE;
					for(Object aX : aL) {
						aV = "min".equals(aN) ? Math.min(aV, number(aX, aLine)) : Math.max(aV, number(aX, aLine));
					}
					return aV;
				}
				case "round": return (double)Math.round(number(aArgs.get(0), aLine));
				case "abs": return Math.abs(number(aArgs.get(0), aLine));
				case "int": return Math.floor(number(aArgs.get(0), aLine));
				case "float": return number(aArgs.get(0), aLine);
				case "str": return String.valueOf(aArgs.get(0));
				case "print": return null;
			}
			AssistantApi.Fn aF = api.fn(null, aN);
			if(aF == null) {
				throw new CodeError("NameError: '"+aN+"' is not a function of the API", aLine);
			}
			Map<String,Object> aB = bind(aF, aArgs, aKw, aLine);
			Object aU = unknownIn(aB);
			int aFrom = aR.steps.size();
			Object aRes = aU != null ? delegate(aR, aN, aB, (Unknown)aU, aLine) : function(aR, aN, aB, aLine);
			perform(aR, aFrom, aLine, aN+"()");
			return aRes;
		}
		List<Object> aA = (List<Object>)aCallee.get("attr");
		Object aObj = eval(aR, aA.get(0), aLine);
		String aM = (String)aA.get(1);
		if(aObj instanceof Unknown) {
			int aFrom = aR.steps.size();
			Object aRes = delegate(aR, aM, Map.of(), (Unknown)aObj, aLine);
			perform(aR, aFrom, aLine, aM+"()");
			return aRes;
		}
		String aCls = aObj instanceof Med ? "Media" : aObj instanceof Cl ? "Clip" : aObj instanceof Ln ? "Line" : aObj instanceof Fx ? "Effect" : null;
		AssistantApi.Fn aF = aCls == null ? null : api.fn(aCls, aM);
		if(aF == null && aObj instanceof Cl && api.fn("Media", aM) != null) {
			//A method of a media called on one of its clips (logo3d_v3.spin(...)): its media
			aObj = ((Cl)aObj).media;
			aCls = "Media";
			aF = api.fn("Media", aM);
		}
		if(aF == null && aObj instanceof Med && api.fn("Clip", aM) != null) {
			//A method of a clip called on its media (voice.adjust(...) after voice.place(...)): the clip of that media when it
			//has one only, else the clips to choose from
			List<Cl> aOf = new ArrayList<Cl>();
			for(Cl aC : aR.sim.clips) {
				if(aC.media == aObj) {
					aOf.add(aC);
				}
			}
			if(aOf.size() == 1) {
				aObj = aOf.get(0);
				aCls = "Clip";
				aF = api.fn("Clip", aM);
			}
			else {
				throw new CodeError("AttributeError: "+aM+"() is a method of a Clip, not of the Media "+((Med)aObj).name+": call it on "
						+(aOf.isEmpty() ? "the Clip that place() returns" : "one of its clips ("+String.join(", ", aOf.stream().map(c -> c.var != null ? c.var : c.toString()).toList())+")"), aLine);
			}
		}
		if(aF == null) {
			AssistantApi.Cls aC = aCls == null ? null : api.classes.get(aCls);
			throw new CodeError("AttributeError: '"+typeName(aObj)+"' object has no method '"+aM+"'"
					+(aC == null ? "" : " (its methods: "+String.join(", ", aC.methods.stream().map(x -> x.name).toList())+")"), aLine);
		}
		Map<String,Object> aB = bind(aF, aArgs, aKw, aLine);
		Object aU = unknownIn(aB);
		int aFrom = aR.steps.size();
		Object aRes = aU != null ? delegate(aR, aM, aB, (Unknown)aU, aLine) : method(aR, aCls, aObj, aM, aB, aLine);
		perform(aR, aFrom, aLine, aCls+"."+aM+"()");
		return aRes;
	}

	static Object unknownIn(Map<String,Object> aB) {
		for(Object aV : aB.values()) {
			if(aV instanceof Unknown) {
				return aV;
			}
		}
		return null;
	}

	/** A call with a value found when the code runs (a file found): the executor does it */
	Object delegate(Run aR,String aName,Map<String,Object> aArgs,Unknown aU,int aLine) {
		emit(aR, step("@executor", "task", aName.replace('_', ' ')+" "+aU.what));
		return new Unknown(aName+" of "+aU.what);
	}

	static String str(Object aV,String aWhat,int aLine) throws CodeError {
		if(aV instanceof String) {
			return (String)aV;
		}
		if(aV instanceof Number) {
			return AssistantPlanner.fmt(((Number)aV).doubleValue());
		}
		throw new CodeError("TypeError: "+aWhat+" must be a text, not "+typeName(aV), aLine);
	}

	static Ln lineArg(Object aV,String aWhat,int aLine) throws CodeError {
		if(aV == null || aV instanceof Ln) {
			return (Ln)aV;
		}
		throw new CodeError("TypeError: "+aWhat+" must be a Line (V1, V2, A1...: the variables), not "+typeName(aV), aLine);
	}

	static Double numArg(Object aV,String aWhat,int aLine) throws CodeError {
		if(aV == null) {
			return null;
		}
		if(aV instanceof Number) {
			double aD = ((Number)aV).doubleValue();
			if(Double.isNaN(aD)) {
				throw new CodeError("ValueError: "+aWhat+" is not known yet", aLine);
			}
			return aD;
		}
		throw new CodeError("TypeError: "+aWhat+" must be a number, not "+typeName(aV), aLine);
	}

	/** A color of the palette (case kept as the palette writes it), or #RRGGBB */
	static String color(Object aV,int aLine) throws CodeError {
		String aC = str(aV, "color", aLine).trim();
		if(aC.matches("#[0-9A-Fa-f]{6}")) {
			return aC;
		}
		for(String aK : AssistantPlanner.colors().keySet()) {
			if(aK.equalsIgnoreCase(aC)) {
				return aK;
			}
		}
		throw new CodeError("ValueError: unknown color '"+aC+"': a name ("+String.join(", ", AssistantPlanner.colors().keySet())+") or \"#RRGGBB\"", aLine);
	}

	Object function(Run aR,String aN,Map<String,Object> aA,int aLine) throws Exception {
		Sim aS = aR.sim;
		switch(aN) {
			case "open_project": {
				String aP = str(aA.get("name"), "name", aLine);
				emit(aR, step("open_project", "name", aP));
				aS.project = aP;
				return null;
			}
			case "new_project":
			case "save_project_as": {
				String aP = str(aA.get("name"), "name", aLine);
				emit(aR, step("save_project_as", "name", aP));
				aS.project = aP;
				return null;
			}
			case "save_project":
				emit(aR, step("save_project"));
				return null;
			case "undo":
			case "redo":
				emit(aR, step(aN, "count", ""+Math.max(1, Math.round(numArg(aA.get("count"), "count", aLine)))));
				return null;
			case "import_file": {
				String aPath = str(aA.get("path"), "path", aLine);
				if(aA.get("right_path") != null) {
					aPath += ";"+str(aA.get("right_path"), "right_path", aLine);
				}
				String aLayout = str(aA.get("layout"), "layout", aLine).toLowerCase();
				if(!AssistantPlanner.LAYOUTS.containsKey(aLayout)) {
					throw new CodeError("ValueError: layout must be one of "+AssistantPlanner.LAYOUTS.keySet(), aLine);
				}
				emit(aR, step("add_media", "layout", aLayout, "path", aPath));
				Med aM = new Med();
				aM.name = new java.io.File(aPath.split(";")[0].trim()).getName();
				aM.kind = "sound".equals(aLayout) ? "sound" : (aM.name.matches("(?i).*\\.(jpe?g|png|tiff?|webp|heic|heif|avif|mpo|jps|bmp|gif)$") ? "image" : "video")
						+("2d".equals(aLayout) ? ", 2D" : ", 3D");
				aM.var = aM.name;
				aS.medias.add(aM);
				return aM;
			}
			case "import_from_project": {
				String aP = str(aA.get("project"), "project", aLine), aW = str(aA.get("what"), "what", aLine);
				Med aM = new Med();
				aM.name = "(the file imported from "+aP+")";
				aM.kind = "video";
				aS.medias.add(aM);
				emit(aR, step("@import", "project", aP, "what", aW, "_media", aM));
				return aM;
			}
			case "new_color_clip": {
				String aC = color(aA.get("color"), aLine);
				emit(aR, step("add_color_clip", "color", aC));
				Med aM = new Med();
				aM.name = "Color";
				aM.kind = "color background";
				aS.medias.add(aM);
				return aM;
			}
			case "new_3d_model": {
				String aD = str(aA.get("description"), "description", aLine);
				Med aM = new Med();
				aM.name = "(the 3D model: "+aD+")";
				aM.kind = "3D model";
				aM.build = step("@build3d", "description", aD, "add_to_timeline", "false", "_media", aM);
				emit(aR, aM.build);
				aS.medias.add(aM);
				return aM;
			}
			case "new_line": {
				Ln aAbove = lineArg(aA.get("above"), "above", aLine), aBelow = lineArg(aA.get("below"), "below", aLine);
				if(aAbove != null) {
					//Between two lines: just above the lower one
					aBelow = null;
				}
				boolean aAudio = aAbove != null ? aAbove.audio : aBelow != null ? aBelow.audio : truthy(aA.get("audio"));
				List<Ln> aSt = aS.stack(aAudio);
				Ln aRef = aAbove != null ? aAbove : aBelow != null ? aBelow : aSt.isEmpty() ? null : aSt.get(aSt.size()-1);
				if(aRef != null) {
					emit(aR, step("select_line", "line", aRef.name));
				}
				emit(aR, step("add_line", "kind", aAudio ? "audio" : "video"));
				Ln aNew = new Ln();
				aNew.audio = aAudio;
				//The application adds it just above the line selected
				int aI = aRef == null ? (aAudio ? aS.lines.size() : aS.stack(false).size()) : aS.lines.indexOf(aRef)+1;
				aS.lines.add(aI, aNew);
				aS.rename();
				if(aBelow != null) {
					emit(aR, step("move_line", "line", aNew.name, "direction", "down"));
					aS.lines.remove(aNew);
					aS.lines.add(aS.lines.indexOf(aBelow), aNew);
					aS.rename();
				}
				aS.selectedLine = null;
				return aNew;
			}
			case "add_background": {
				String aC = color(aA.get("color"), aLine);
				emit(aR, step("add_background", "color", aC));
				Med aM = new Med();
				aM.name = "Color";
				aM.kind = "color background";
				aM.onTimeline = true;
				aS.medias.add(aM);
				List<Ln> aV = aS.stack(false);
				boolean aHeld = !aV.isEmpty() && aS.clips.stream().anyMatch(c -> c.line == aV.get(0));
				if(aHeld || aV.isEmpty()) {
					Ln aNew = new Ln();
					aS.lines.add(0, aNew);
					aS.rename();
				}
				Cl aCl = new Cl();
				aCl.media = aM;
				aCl.line = aS.stack(false).get(0);
				aCl.start = 0;
				aCl.end = aS.montageEnd();
				aS.clips.add(aCl);
				aS.current = aCl;
				return aCl;
			}
			case "set_time": {
				Double aT = numArg(aA.get("seconds"), "seconds", aLine);
				emit(aR, step("set_time", "time", AssistantPlanner.clock(aT)));
				return null;
			}
			case "answer":
				emit(aR, step("@answer", "question", str(aA.get("question"), "question", aLine)));
				return null;
			case "find_file": {
				String aD = str(aA.get("description"), "description", aLine);
				emit(aR, step("@executor", "task", "find "+aD, "groups", new ArrayList<String>(List.of("files")), "_action", "find_files"));
				return new Unknown("the file found: "+aD);
			}
			case "do_in_interface":
				emit(aR, step("@executor", "task", str(aA.get("task"), "task", aLine)));
				return null;
		}
		throw new CodeError("NameError: '"+aN+"' is not done by the application yet", aLine);
	}

	/** The clip selected first when it is not the one the last gesture selected or made */
	void select(Run aR,Cl aC) {
		if(aR.sim.current != aC) {
			emit(aR, step("select_clip", "name", aC.media, "line", aC.line.name));
			aR.sim.current = aC;
		}
	}

	//The settings of Clip.adjust(): the processor and the key of its slider (AssistantPlanner.SETTINGS)
	static final Map<String,String[]> ADJUST = Map.of("brightness", new String[] {"BrightnessContrast", "Brightness"},
			"contrast", new String[] {"BrightnessContrast", "Contrast"}, "saturation", new String[] {"HueSaturation", "Saturation"},
			"warmth", new String[] {"ColorTemperature", "ColorTemperature_kelvin"}, "vibrance", new String[] {"Vibrance", "Vibrance_intensity"},
			"sharpness", new String[] {"Sharpen", "Sharpen_amount"}, "volume", new String[] {"Volume", "Gain"});

	static AssistantPlanner.Setting setting(String aProc,String aKey) {
		for(AssistantPlanner.Setting aS : AssistantPlanner.SETTINGS.getOrDefault(aProc, List.of())) {
			if(aS.key.equals(aKey)) {
				return aS;
			}
		}
		return null;
	}

	/** An effect added to a clip unless this request already added it (its sliders then set) */
	void addEffect(Run aR,Cl aC,String aName) {
		if(!aC.effects.contains(aName)) {
			emit(aR, step("add_processor", "name", aName, "clip", aC.media));
			aC.effects.add(aName);
		}
		else {
			select(aR, aC);
		}
		aR.sim.current = aC;
	}

	Object method(Run aR,String aCls,Object aO,String aM,Map<String,Object> aA,int aLine) throws Exception {
		Sim aS = aR.sim;
		if(aO instanceof Med) {
			Med aMe = (Med)aO;
			switch(aM) {
				case "place": {
					Ln aL = lineArg(aA.get("line"), "line", aLine);
					Double aSt = numArg(aA.get("start"), "start", aLine);
					if(aMe.placedNow) {
						throw new CodeError("ValueError: "+aMe.name+" was already put on the time lines by this request: change its clip "
								+"(the Clip its place() returned, or its clip variable) instead", aLine);
					}
					//A sound goes on a sound line only; a video on a sound line gives its sound (as a drop of the user)
					if(aL != null && aMe.sound() && !aL.audio) {
						throw new CodeError("ValueError: a sound goes on a sound line (A1...)", aLine);
					}
					if(aL != null && aL.audio && (aMe.kind.startsWith("image") || aMe.kind.startsWith("3D model") || aMe.kind.startsWith("color")
							|| aMe.kind.startsWith("shapes"))) {
						throw new CodeError("ValueError: "+aMe.name+" has no sound: it goes on a video line (V1...)", aLine);
					}
					if(aMe.build != null && aL == null && aSt == null) {
						aMe.build.put("add_to_timeline", "true");
					}
					else {
						if(aL != null) {
							emit(aR, step("select_line", "line", aL.name));
							aS.selectedLine = aL;
						}
						emit(aR, step("add_to_timeline", "name", aMe));
						if(aSt != null) {
							emit(aR, step("type", "key", "ClipStartTime", "text", AssistantPlanner.clock(aSt)));
						}
					}
					Cl aC = new Cl();
					aC.media = aMe;
					List<Ln> aKind = aS.stack(aMe.sound());
					aC.line = aL != null ? aL : aS.selectedLine != null && aS.selectedLine.audio == aMe.sound() ? aS.selectedLine
							: aKind.isEmpty() ? null : aKind.get(0);
					if(aC.line == null) {
						throw new CodeError("ValueError: no line for it: add one with new_line()", aLine);
					}
					aC.start = aSt == null ? Double.NaN : aSt;
					aC.lineGuessed = aL == null;
					aS.clips.add(aC);
					aMe.onTimeline = true;
					aMe.placedNow = true;
					aS.current = aC;
					return aC;
				}
				case "spin": {
					double aT = numArg(aA.get("seconds_per_turn"), "seconds_per_turn", aLine);
					if(!aMe.kind.startsWith("3D model")) {
						throw new CodeError("ValueError: "+aMe.name+" is not a 3D model", aLine);
					}
					emit(aR, step("edit_3d_model", "name", aMe, "spin", ""+Math.round(360/Math.max(0.1, aT))));
					return null;
				}
				case "edit_in_modeler": {
					if(!aMe.kind.startsWith("3D model")) {
						throw new CodeError("ValueError: "+aMe.name+" is not a 3D model", aLine);
					}
					emit(aR, step("@executor", "task", "change the 3D model "+aMe.name+": "+str(aA.get("change"), "change", aLine),
							"groups", new ArrayList<String>(List.of("model3d")), "_action", "edit_3d"));
					return null;
				}
			}
		}
		else if(aO instanceof Cl) {
			Cl aC = (Cl)aO;
			if(!aS.clips.contains(aC)) {
				throw new CodeError("ValueError: this clip of "+aC.media.name+" is no longer on the time lines", aLine);
			}
			switch(aM) {
				case "move": {
					Ln aL = lineArg(aA.get("line"), "line", aLine);
					Double aSt = numArg(aA.get("start"), "start", aLine);
					if(aL == null && aSt == null) {
						throw new CodeError("TypeError: move() needs line or start", aLine);
					}
					select(aR, aC);
					if(aL != null && aL != aC.line) {
						if(aL.audio != aC.line.audio) {
							throw new CodeError("ValueError: a clip stays on the lines of its kind (video V1..., sound A1...)", aLine);
						}
						List<Ln> aSt2 = aS.stack(aC.line.audio);
						int aD = aSt2.indexOf(aL)-aSt2.indexOf(aC.line);
						for(int i = 0;i < Math.abs(aD);i++) {
							emit(aR, step("click", "key", aD > 0 ? "MoveClipUp" : "MoveClipDown"));
						}
						aC.line = aL;
					}
					if(aSt != null) {
						emit(aR, step("type", "key", "ClipStartTime", "text", AssistantPlanner.clock(aSt)));
						if(!Double.isNaN(aC.end) && !Double.isNaN(aC.start)) {
							aC.end += aSt-aC.start;
						}
						aC.start = aSt;
					}
					return null;
				}
				case "set_duration": {
					double aD = numArg(aA.get("seconds"), "seconds", aLine);
					select(aR, aC);
					emit(aR, step("type", "key", "ClipDuration", "text", AssistantPlanner.clock(aD)));
					aC.end = aC.start+aD;
					return null;
				}
				case "set_end": {
					double aE = numArg(aA.get("at"), "at", aLine);
					select(aR, aC);
					emit(aR, step("type", "key", "ClipEndTime", "text", AssistantPlanner.clock(aE)));
					aC.end = aE;
					return null;
				}
				case "skip_start": {
					double aD = numArg(aA.get("seconds"), "seconds", aLine);
					select(aR, aC);
					emit(aR, step("type", "key", "ClipShift", "text", AssistantPlanner.clock(aD)));
					return null;
				}
				case "fade_in":
				case "fade_out": {
					double aD = numArg(aA.get("seconds"), "seconds", aLine);
					select(aR, aC);
					emit(aR, step("type", "key", "fade_in".equals(aM) ? "ClipFadeIn" : "ClipFadeOut", "text", AssistantPlanner.clock(aD)));
					if("fade_in".equals(aM)) {
						aC.fadeIn = aD;
					}
					else {
						aC.fadeOut = aD;
					}
					return null;
				}
				case "cut": {
					double aT = numArg(aA.get("at"), "at", aLine);
					if(!Double.isNaN(aC.start) && !Double.isNaN(aC.end) && (aT <= aC.start || aT >= aC.end)) {
						throw new CodeError("ValueError: "+AssistantPlanner.fmt(aT)+" s is not inside the clip ("+num(aC.start)+"-"+num(aC.end)+" s)", aLine);
					}
					emit(aR, step("set_time", "time", AssistantPlanner.clock(aT)));
					emit(aR, step("select_clip", "name", aC.media, "line", aC.line.name));
					emit(aR, step("click", "key", "CutAtPos"));
					Cl aN = new Cl();
					aN.media = aC.media;
					aN.line = aC.line;
					aN.start = aT;
					aN.end = aC.end;
					aN.effects.addAll(aC.effects);
					aC.end = aT;
					aS.clips.add(aN);
					aS.current = aC;
					return aN;
				}
				case "delete":
					emit(aR, step("delete_clip", "clip", aC.media, "line", aC.line.name));
					aS.clips.remove(aC);
					aS.current = null;
					return null;
				case "adjust": {
					String aSet = str(aA.get("setting"), "setting", aLine).toLowerCase(), aDir = str(aA.get("direction"), "direction", aLine).toLowerCase();
					String aAmount = str(aA.get("amount"), "amount", aLine).toLowerCase();
					String[] aPK = ADJUST.get(aSet);
					if(aPK == null) {
						throw new CodeError("ValueError: setting must be one of "+ADJUST.keySet(), aLine);
					}
					if(!aDir.equals("more") && !aDir.equals("less")) {
						throw new CodeError("ValueError: direction must be \"more\" or \"less\"", aLine);
					}
					int aAmp = aAmount.startsWith("a little") || aAmount.startsWith("little") ? 0 : aAmount.startsWith("much") ? 2 : 1;
					AssistantPlanner.Setting aSt = setting(aPK[0], aPK[1]);
					addEffect(aR, aC, aPK[0]);
					double aSign = "more".equals(aDir) ? 1 : -1;
					double aStep = aAmp == 0 ? aSt.little : aAmp == 1 ? aSt.clear : aSt.much;
					if(aSt.measure != null && aSt.tag != null) {
						emit(aR, step("simulate", "clip", aC.media, "processor", aPK[0], "setting", aSt.key, "tag", aSt.tag, "measure", aSt.measure,
								"base", ""+aSt.neutral, "step", ""+aSign*aSt.sign*aStep, "target", ""+aSign*AssistantPlanner.TARGET[aAmp], "min", ""+aSt.min, "max", ""+aSt.max));
					}
					else {
						double aV = Math.max(aSt.min, Math.min(aSt.max, aSt.neutral+aSign*aSt.sign*aStep));
						emit(aR, step("set_value", "key", aSt.key, "value", ""+Math.round(aV)));
					}
					return null;
				}
				case "black_and_white": {
					addEffect(aR, aC, "HueSaturation");
					emit(aR, step("set_value", "key", "Saturation", "value", ""+Math.round(setting("HueSaturation", "Saturation").min)));
					return null;
				}
				case "mute": {
					addEffect(aR, aC, "Volume");
					emit(aR, step("set_value", "key", "Gain", "value", "0"));
					return null;
				}
				case "set_speed": {
					double aP = numArg(aA.get("percent"), "percent", aLine);
					if(aP < 10 || aP > 800) {
						throw new CodeError("ValueError: percent goes from 10 to 800", aLine);
					}
					addEffect(aR, aC, "Speed");
					emit(aR, step("type", "key", "SpeedPercent", "text", ""+Math.round(aP)));
					return null;
				}
				case "convert_to_3d":
					addEffect(aR, aC, "Depthmap");
					return null;
				case "add_effect": {
					String aName = str(aA.get("name"), "name", aLine);
					List<String> aOk = effectNames();
					String aFound = null;
					for(String aE : aOk) {
						if(aE.equalsIgnoreCase(aName)) {
							aFound = aE;
						}
					}
					if(aFound == null) {
						throw new CodeError("ValueError: unknown effect '"+aName+"': one of "+aOk, aLine);
					}
					addEffect(aR, aC, aFound);
					Fx aF = new Fx();
					aF.clip = aC;
					aF.name = aFound;
					return aF;
				}
				case "animate_3d": {
					if(!aC.media.kind.startsWith("3D model")) {
						throw new CodeError("ValueError: "+aC.media.name+" is not a 3D model", aLine);
					}
					emit(aR, step("@executor", "task", "animate the 3D clip "+aC.media.name+" (line "+aC.line.name+"): "+str(aA.get("change"), "change", aLine),
							"groups", new ArrayList<String>(List.of("model3d", "timeline")), "_action", "edit_3d"));
					return null;
				}
				case "rotate_3d": {
					double aD = numArg(aA.get("degrees"), "degrees", aLine);
					String aAx = str(aA.get("axis"), "axis", aLine).toLowerCase();
					if(!aAx.matches("[xyz]")) {
						throw new CodeError("ValueError: axis is \"x\", \"y\" or \"z\"", aLine);
					}
					if(!aC.media.kind.startsWith("3D model")) {
						throw new CodeError("ValueError: "+aC.media.name+" is not a 3D model", aLine);
					}
					emit(aR, step("edit_3d_clip", "clip", aC.media, "rotate", ""+Math.round(aD), "axis", aAx));
					return null;
				}
			}
		}
		else if(aO instanceof Fx) {
			Fx aF = (Fx)aO;
			if("configure".equals(aM)) {
				emit(aR, step("@configure", "effect", aF.name, "change", str(aA.get("change"), "change", aLine), "_clip", aF.clip));
				return null;
			}
		}
		throw new CodeError("AttributeError: '"+aCls+"' object has no method '"+aM+"'", aLine);
	}

	/** The effects add_effect() takes: the values of EffectName in the API */
	List<String> effectNames() {
		List<String> aL = new ArrayList<String>();
		for(AssistantApi.Part aP : api.parts) {
			for(String aA : aP.aliases) {
				if(aA.startsWith("EffectName")) {
					java.util.regex.Matcher aM = java.util.regex.Pattern.compile("\"([^\"]+)\"").matcher(aA);
					while(aM.find()) {
						aL.add(aM.group(1));
					}
				}
			}
		}
		return aL;
	}

	// ===================================================================================================== plan and vote

	/** A candidate code of a task run on a copy of the project */
	Run simulate(Sim aCur,Task aT,List<Task> aTasks,Object aAnswer) {
		IdentityHashMap<Object,Object> aMap = new IdentityHashMap<Object,Object>();
		Sim aS = aCur.copy(aMap);
		aS.current = null;
		Run aR = new Run(aS, false);
		for(int k = 0;k < aT.inputs.size();k++) {
			Object aV = aTasks.get(aT.inputs.get(k)).result;
			aR.vars.put(aT.params.get(k), aMap.getOrDefault(aV, aV));
		}
		try {
			Object aErr = aAnswer instanceof Map ? ((Map<String,Object>)aAnswer).get("error") : null;
			List<Object> aBody = body(aAnswer);
			if(aBody.isEmpty()) {
				throw new CodeError(aErr != null ? "SyntaxError: "+aErr : "the body is empty: write the calls of the task", 2);
			}
			execBody(aR, aBody);
			if(aR.steps.isEmpty()) {
				throw new CodeError("the code makes no call of the API: the task is not done", 2);
			}
		}
		catch(CodeError e) {
			aR.error = e.getMessage();
			aR.errorLine = e.line;
		}
		catch(Throwable t) {
			aR.error = t.getClass().getSimpleName()+": "+t.getMessage();
		}
		return aR;
	}

	/** The run most candidates give (the first candidate's group on a tie); null: all failed */
	static Run vote(List<Run> aRuns) {
		LinkedHashMap<String,List<Run>> aGroups = new LinkedHashMap<String,List<Run>>();
		for(Run aR : aRuns) {
			if(aR.error == null) {
				aGroups.computeIfAbsent(String.join("\n", aR.lines()), k -> new ArrayList<Run>()).add(aR);
			}
		}
		List<Run> aBest = null;
		for(List<Run> aG : aGroups.values()) {
			if(aBest == null || aG.size() > aBest.size()) {
				aBest = aG;
			}
		}
		return aBest == null ? null : aBest.get(0);
	}

	/** The code of each task, K candidates of all the tasks in one batch, the trace most of them give, run on the project */
	void plan(List<Task> aTasks,Sim aSim) throws Exception {
		List<Map<String,Object>> aItems = new ArrayList<Map<String,Object>>();
		List<Task> aWho = new ArrayList<Task>();
		for(Task aT : aTasks) {
			if(aT.question) {
				continue;
			}
			String aUser = taskPrompt(aSim, aTasks, aT, null);
			for(int k = 0;k < K;k++) {
				aItems.add(gen(aUser, defOf(aT), api.names(), 220, k == 0 ? 0 : SAMPLE_T, k));
				aWho.add(aT);
			}
		}
		List<Object> aR = aItems.isEmpty() ? List.of() : planner.brain.batch(aItems);
		if(aR == null) {
			throw new Assistant.StoppedException();
		}
		for(int i = 0;i < aR.size();i++) {
			aWho.get(i).candidates.add(aR.get(i));
		}
		Sim aCur = aSim;
		for(Task aT : aTasks) {
			if(aT.question) {
				Run aRun = new Run(aCur.copy(new IdentityHashMap<Object,Object>()), false);
				emit(aRun, step("@answer", "question", aT.text));
				aT.run = aRun;
				aCur = aRun.sim;
				continue;
			}
			Run aWin = choose(aCur, aT, aTasks, aT.candidates);
			for(int aTry = 0;aWin == null && aTry < REPAIRS;aTry++) {
				//The error of the first candidate given back to the model, K new candidates
				Run aFirst = simulate(aCur, aT, aTasks, aT.candidates.get(0));
				String aRepair = "# A first code failed:\n"+indent(text(aT.candidates.get(0)))+"\n# Error at line "+aFirst.errorLine+": "+aFirst.error
						+"\n# Write the body again, correctly.";
				List<Map<String,Object>> aRep = new ArrayList<Map<String,Object>>();
				String aUser = taskPrompt(aSim, aTasks, aT, aRepair);
				for(int k = 0;k < K;k++) {
					aRep.add(gen(aUser, defOf(aT), api.names(), 220, k == 0 ? 0 : SAMPLE_T, 100+k));
				}
				List<Object> aR2 = planner.brain.batch(aRep);
				if(aR2 == null) {
					throw new Assistant.StoppedException();
				}
				Assistant.log("CODER: REPAIR OF THE TASK", aT.text+"\nERROR: "+aFirst.error);
				aT.candidates = new ArrayList<Object>(aR2);
				aWin = choose(aCur, aT, aTasks, aT.candidates);
			}
			if(aWin == null) {
				//No code works: the executor does the task
				Run aRun = new Run(aCur.copy(new IdentityHashMap<Object,Object>()), false);
				emit(aRun, step("@executor", "task", aT.text));
				aT.failed = simulate(aCur, aT, aTasks, aT.candidates.get(0)).error;
				aT.run = aRun;
				aCur = aRun.sim;
				Assistant.log("CODER: TASK GIVEN TO THE EXECUTOR", aT.text+": "+aT.failed);
				continue;
			}
			if(GROUND) {
				Run aM = methodsChecked(aWin, aCur, aT, aTasks, taskPrompt(aSim, aTasks, aT, null), defOf(aT));
				aWin = grounded(aM != null ? aM : aWin, aCur, aT, aTasks);
			}
			aT.run = aWin;
			aT.result = aWin.ret;
			aCur = aWin.sim;
		}
	}

	static String indent(String aCode) {
		StringBuilder aSB = new StringBuilder();
		for(String aL : aCode.split("\n")) {
			aSB.append("#     ").append(aL.trim()).append("\n");
		}
		return aSB.toString().trim();
	}

	Run choose(Sim aCur,Task aT,List<Task> aTasks,List<Object> aCands) {
		List<Run> aRuns = new ArrayList<Run>();
		StringBuilder aLog = new StringBuilder();
		for(Object aC : aCands) {
			Run aR = simulate(aCur, aT, aTasks, aC);
			aRuns.add(aR);
			aLog.append("--- ").append(text(aC).trim().replace("\n", " | ")).append("\n    -> ")
				.append(aR.error != null ? "ERROR "+aR.error : String.join(" ; ", aR.lines())).append("\n");
		}
		Run aWin = vote(aRuns);
		if(aWin != null) {
			aT.kept = aCands.get(aRuns.indexOf(aWin));
			aT.code = text(aT.kept);
		}
		Assistant.log("CODER: CANDIDATES OF THE TASK", aT.text+"\n"+aLog+"KEPT: "+(aWin == null ? "none" : String.join(" ; ", aWin.lines())));
		return aWin;
	}

	// ===================================================================================================== dry run (the bench)

	/** The steps of the request as the bench reads them (nothing done) */
	List<String> dryRun(String aPrompt) throws Exception {
		prompt = aPrompt;
		api = AssistantApi.get();
		long aT0 = System.currentTimeMillis();
		List<Task> aTasks = planAll(simOf(planner.world));
		List<String> aL = new ArrayList<String>();
		for(Task aT : aTasks) {
			for(Map<String,Object> aS : aT.run.steps) {
				for(Map<String,Object> aX : expand(aS, aT, true)) {
					aL.addAll(stepLines(aX));
				}
			}
		}
		Assistant.log("CODER: PLAN", "Request: "+aPrompt+"\n"+planText(aTasks)+"\nSTEPS:\n"+String.join("\n", aL)
				+"\n("+(System.currentTimeMillis()-aT0)+" ms)");
		return aL;
	}

	/** The code of the request (MODE whole: one function; tasks: the tasks, studied, one function each) */
	List<Task> planAll(Sim aSim) throws Exception {
		if("whole".equals(MODE) || "guided".equals(MODE)) {
			Task aT = new Task();
			aT.text = prompt;
			List<Task> aTasks = new ArrayList<Task>(List.of(aT));
			//"guided": the request cut into its tasks in English first, given to the code as its outline
			planWhole(aT, aSim, "guided".equals(MODE) ? analyze(aSim) : null);
			return aTasks;
		}
		List<Task> aTasks = analyze(aSim);
		planner.parts = new ArrayList<AssistantPlanner.Part>();
		study(aTasks);
		plan(aTasks, aSim);
		return aTasks;
	}

	/** MODE "whole" / "guided": the request in one function, K candidates (aGuide: the tasks in English, null: none) */
	void planWhole(Task aT,Sim aSim,List<Task> aGuide) throws Exception {
		List<Map<String,Object>> aItems = new ArrayList<Map<String,Object>>();
		String aUser = wholePrompt(aSim);
		if(aGuide != null && !aGuide.isEmpty()) {
			StringBuilder aSB = new StringBuilder("\n# The request in English, task by task:");
			for(Task aX : aGuide) {
				aSB.append("\n#   ").append(aX.index+1).append(". ").append(aX.question ? "answer: " : "").append(aX.text);
			}
			aUser += aSB;
		}
		for(int k = 0;k < K;k++) {
			aItems.add(gen(aUser, "def main():\n    ", api.names(), 320, k == 0 ? 0 : SAMPLE_T, k));
		}
		List<Object> aR = planner.brain.batch(aItems);
		if(aR == null) {
			throw new Assistant.StoppedException();
		}
		aT.candidates = new ArrayList<Object>(aR);
		List<Task> aOne = List.of(aT);
		Run aWin = choose(aSim, aT, aOne, aT.candidates);
		for(int aTry = 0;aWin == null && aTry < REPAIRS;aTry++) {
			Run aFirst = simulate(aSim, aT, aOne, aT.candidates.get(0));
			String aRepair = "\n# A first code failed:\n"+indent(text(aT.candidates.get(0)))+"\n# Error at line "+aFirst.errorLine+": "+aFirst.error
					+"\n# Write main() again, correctly.";
			List<Map<String,Object>> aRep = new ArrayList<Map<String,Object>>();
			for(int k = 0;k < K;k++) {
				aRep.add(gen(aUser+aRepair, "def main():\n    ", api.names(), 320, k == 0 ? 0 : SAMPLE_T, 100+k));
			}
			List<Object> aR2 = planner.brain.batch(aRep);
			if(aR2 == null) {
				throw new Assistant.StoppedException();
			}
			Assistant.log("CODER: REPAIR", aT.text+"\nERROR: "+aFirst.error);
			aT.candidates = new ArrayList<Object>(aR2);
			aWin = choose(aSim, aT, aOne, aT.candidates);
		}
		if(aWin == null) {
			aWin = new Run(aSim.copy(new IdentityHashMap<Object,Object>()), false);
			emit(aWin, step("@executor", "task", aT.text));
		}
		else if(GROUND) {
			Run aM = methodsChecked(aWin, aSim, aT, aOne, aUser, "def main():\n    ");
			aWin = grounded(aM != null ? aM : aWin, aSim, aT, aOne);
		}
		aT.run = aWin;
	}

	/** The plan of each task: trigger, key steps, end, control (written by the code, from the code kept) */
	String planText(List<Task> aTasks) {
		StringBuilder aSB = new StringBuilder();
		for(Task aT : aTasks) {
			aSB.append("TASK ").append(aT.index+1).append(": ").append(aT.text).append("\n");
			aSB.append("  trigger: ").append(aT.inputs.isEmpty() ? "at once" : "once tasks "+aT.inputs.stream().map(i -> ""+(i+1)).toList()+" are done (their results: "+aT.params+")").append("\n");
			if(aT.code != null) {
				aSB.append("  code:\n").append(indent(aT.code).replace("#     ", "    ")).append("\n");
			}
			if(aT.failed != null) {
				aSB.append("  no code works (").append(aT.failed).append("): the executor\n");
			}
			List<String> aSteps = new ArrayList<String>(), aEnd = new ArrayList<String>();
			for(Map<String,Object> aS : aT.run == null ? List.<Map<String,Object>>of() : aT.run.steps) {
				aSteps.addAll(stepLines(aS));
				String aE = endOf(aS);
				if(aE != null) {
					aEnd.add(aE);
				}
			}
			aSB.append("  key steps: ").append(String.join(" ; ", aSteps)).append("\n");
			aSB.append("  end: ").append(aEnd.isEmpty() ? "its steps done" : String.join("; ", aEnd)).append("\n");
			aSB.append("  control: ").append(controlOf(aT)).append("\n");
		}
		return aSB.toString();
	}

	/** What a step leaves in the project (its end condition), null: nothing the project shows */
	static String endOf(Map<String,Object> aS) {
		String aDo = String.valueOf(aS.get("do"));
		return switch(aDo) {
			case "add_media", "add_color_clip", "@build3d", "@import" -> "one media more in the library";
			case "add_to_timeline", "add_background" -> "the clip of "+aS.getOrDefault("name", "the media")+" on the time lines";
			case "add_line" -> "one line more";
			case "delete_clip" -> "the clip of "+aS.get("clip")+" gone";
			case "add_processor" -> aS.get("name")+" on the clip of "+aS.get("clip");
			case "type" -> aS.get("key")+" = "+aS.get("text");
			case "save_project_as", "open_project" -> "the project named "+aS.get("name");
			default -> null;
		};
	}

	static String controlOf(Task aT) {
		if(aT.question) {
			return "the answer given";
		}
		boolean aExec = false, aImage = false;
		for(Map<String,Object> aS : aT.run == null ? List.<Map<String,Object>>of() : aT.run.steps) {
			String aDo = String.valueOf(aS.get("do"));
			aExec |= aDo.startsWith("@executor");
			aImage |= aDo.equals("set_value") || aDo.equals("simulate") || aDo.equals("edit_3d_clip");
		}
		return (aExec ? "the result of the executor; " : "")+"each call checked on the project read again"+(aImage ? "; the image without / with the effect" : "");
	}

	/**
	 * The steps a step of the code stands for, once the code is chosen: a 3D model built (its objects written by the
	 * model), a file of a project chosen, the settings of an effect written from its documentation, the groups of tools
	 * of a task of the executor
	 */
	List<Map<String,Object>> expand(Map<String,Object> aS,Task aT,boolean aDry) throws Exception {
		String aDo = String.valueOf(aS.get("do"));
		switch(aDo) {
			case "@build3d": {
				AssistantPlanner.Part aP = new AssistantPlanner.Part();
				aP.text = (String)aS.get("description");
				aP.action = "build_3d_model";
				List<Map<String,Object>> aL = planner.build3DSteps("Request of the user: "+prompt+"\nTask: "+aP.text, aP, prompt);
				if(aL == null || aL.isEmpty()) {
					return List.of(step("@executor", "task", "build the 3D model: "+aP.text, "groups", new ArrayList<String>(List.of("model3d")), "_action", "build_3d_model"));
				}
				for(Map<String,Object> aX : aL) {
					if("build_3d_model".equals(aX.get("do"))) {
						aX.put("add_to_timeline", aS.get("add_to_timeline"));
						Med aM = (Med)aS.get("_media");
						if(aM != null && aX.get("name") != null) {
							aM.name = String.valueOf(aX.get("name"));
						}
					}
				}
				return aL;
			}
			case "@import": {
				AssistantPlanner.Part aP = new AssistantPlanner.Part();
				aP.text = "import "+aS.get("what")+" from the project "+aS.get("project");
				aP.action = "add_media";
				List<Map<String,Object>> aL = planner.projectImport("Request of the user: "+prompt+"\nTask: "+aP.text, aP);
				if(aL == null || aL.isEmpty()) {
					return List.of(step("@executor", "task", aP.text, "groups", new ArrayList<String>(List.of("files", "medias")), "_action", "add_media"));
				}
				Med aM = (Med)aS.get("_media");
				for(Map<String,Object> aX : aL) {
					if(aM != null && "add_media".equals(aX.get("do")) && aX.get("path") != null) {
						aM.name = new java.io.File(String.valueOf(aX.get("path"))).getName();
					}
				}
				return aL;
			}
			case "@configure":
				return configure(aS);
			case "@executor": {
				if(aS.get("groups") == null) {
					Map<String,Object> aX = new LinkedHashMap<String,Object>(aS);
					aX.put("groups", planner.groupsFor((String)aS.get("task"), prompt));
					return List.of(aX);
				}
				return List.of(aS);
			}
		}
		return List.of(resolve(aS));
	}

	/** The step with its medias named (a 3D model is named when it is built) */
	static Map<String,Object> resolve(Map<String,Object> aS) {
		Map<String,Object> aX = new LinkedHashMap<String,Object>();
		for(Map.Entry<String,Object> aE : aS.entrySet()) {
			Object aV = aE.getValue();
			if(!aE.getKey().startsWith("_")) {
				aX.put(aE.getKey(), aV instanceof Med ? ((Med)aV).name : aV);
			}
		}
		return aX;
	}

	/** The settings of an effect for a change: its section of the documentation, the model writes fx.set(key, value) lines */
	List<Map<String,Object>> configure(Map<String,Object> aS) throws Exception {
		String aName = (String)aS.get("effect");
		StringBuilder aDoc = new StringBuilder();
		for(AssistantDocs.Section aSec : AssistantDocs.sections()) {
			if(aSec.heading != null && aSec.heading.replaceAll("^[^A-Za-z]*", "").startsWith(aName+" ")) {
				aDoc.append("## ").append(aSec.heading).append("\n").append(aSec.text).append("\n");
				break;
			}
		}
		if(aDoc.length() == 0) {
			return List.of();
		}
		String aUser = "# ===== DOCUMENTATION OF THE EFFECT "+aName+" =====\n"+aDoc
				+"\n# fx is the effect "+aName+" of a clip. fx.set(key, value) sets one of its sliders: its key and its scale in the table above."
				+"\n# Request of the user: "+prompt.replace("\n", " ")
				+"\n# Write configure(fx): the sliders to set for: "+aS.get("change");
		Map<String,Object> aI = gen(aUser, "def configure(fx):\n    ", List.of("set"), 120, 0, 0);
		List<Object> aR = planner.brain.batch(List.of(aI));
		if(aR == null) {
			throw new Assistant.StoppedException();
		}
		List<Map<String,Object>> aL = new ArrayList<Map<String,Object>>();
		for(Object aSt : body(aR.get(0))) {
			Map<String,Object> aM = (Map<String,Object>)aSt;
			Object aV = aM.get("value");
			if(!(aV instanceof Map) || !(((Map<String,Object>)aV).get("call") instanceof Map)) {
				continue;
			}
			List<Object> aArgs = (List<Object>)((Map<String,Object>)aV).get("args");
			if(aArgs == null || aArgs.size() < 2) {
				continue;
			}
			Object aK = ((Map<String,Object>)aArgs.get(0)).get("const"), aX = ((Map<String,Object>)aArgs.get(1)).get("const");
			Object aNeg = ((Map<String,Object>)aArgs.get(1)).get("neg");
			if(aX == null && aNeg instanceof Map) {
				Object aC = ((Map<String,Object>)aNeg).get("const");
				aX = aC instanceof Number ? -((Number)aC).doubleValue() : null;
			}
			if(aK instanceof String && aX instanceof Number) {
				aL.add(step("set_value", "key", aK, "value", ""+Math.round(((Number)aX).doubleValue())));
			}
		}
		Assistant.log("CODER: SETTINGS OF THE EFFECT", aName+" for "+aS.get("change")+"\n"+text(aR.get(0))+"\n-> "+aL);
		return aL;
	}
	// ===================================================================================================== grounding

	//The calls and the optional arguments of the code kept that the request does not ask for are removed (on)
	static final boolean GROUND = !"off".equals(System.getProperty("tde.assistantCodeGround"));

	static Map<String,Object> noul(String aState,String aQuestion) {
		Map<String,Object> aD = new LinkedHashMap<String,Object>();
		aD.put("type", "noul");
		aD.put("state", aState);
		aD.put("question", aQuestion);
		return Map.of("decide", aD);
	}

	/** An expression of a trace written back as Python (the questions on the code) */
	static String src(Object aE) {
		if(!(aE instanceof Map)) {
			return "None";
		}
		Map<String,Object> aM = (Map<String,Object>)aE;
		if(aM.containsKey("const")) {
			Object aV = aM.get("const");
			return aV instanceof String ? py((String)aV) : aV instanceof Double && ((Double)aV) == Math.rint((Double)aV) ? ""+((Double)aV).longValue() : String.valueOf(aV);
		}
		if(aM.containsKey("name")) {
			return (String)aM.get("name");
		}
		if(aM.containsKey("attr")) {
			List<Object> aA = (List<Object>)aM.get("attr");
			return src(aA.get(0))+"."+aA.get(1);
		}
		if(aM.containsKey("op")) {
			String aO = switch(String.valueOf(aM.get("op"))) { case "Add" -> "+"; case "Sub" -> "-"; case "Mult" -> "*"; case "Div" -> "/"; default -> "?"; };
			return src(aM.get("l"))+" "+aO+" "+src(aM.get("r"));
		}
		if(aM.containsKey("neg")) {
			return "-"+src(aM.get("neg"));
		}
		if(aM.containsKey("call")) {
			StringBuilder aSB = new StringBuilder(src(aM.get("call"))).append("(");
			int i = 0;
			for(Object aX : (List<Object>)aM.getOrDefault("args", List.of())) {
				aSB.append(i++ > 0 ? ", " : "").append(src(aX));
			}
			for(Map.Entry<String,Object> aX : ((Map<String,Object>)aM.getOrDefault("kw", Map.of())).entrySet()) {
				aSB.append(i++ > 0 ? ", " : "").append(aX.getKey()).append("=").append(src(aX.getValue()));
			}
			return aSB.append(")").toString();
		}
		if(aM.containsKey("list")) {
			return "["+String.join(", ", ((List<Object>)aM.get("list")).stream().map(AssistantCoder::src).toList())+"]";
		}
		return String.valueOf(aM.getOrDefault("src", "?"));
	}

	static Object deepCopy(Object aO) {
		if(aO instanceof Map) {
			Map<String,Object> aM = new LinkedHashMap<String,Object>();
			for(Map.Entry<String,Object> aE : ((Map<String,Object>)aO).entrySet()) {
				aM.put(aE.getKey(), deepCopy(aE.getValue()));
			}
			return aM;
		}
		if(aO instanceof List) {
			List<Object> aL = new ArrayList<Object>();
			for(Object aX : (List<Object>)aO) {
				aL.add(deepCopy(aX));
			}
			return aL;
		}
		return aO;
	}

	/** The function or method a callee of a trace names (a method: the first class that has it) */
	AssistantApi.Fn fnOf(Map<String,Object> aCallee) {
		if(aCallee.get("name") != null) {
			return api.fn(null, (String)aCallee.get("name"));
		}
		if(aCallee.get("attr") instanceof List) {
			String aM = String.valueOf(((List<Object>)aCallee.get("attr")).get(1));
			for(AssistantApi.Fn aF : api.fns.values()) {
				if(aF.cls != null && aF.name.equals(aM)) {
					return aF;
				}
			}
		}
		return null;
	}

	//A method of the code replaced by the one decided from the request from this probability (both orders); off:
	//-Dtde.assistantCodeMethods=off (measured on the bench of the plans: 7 requests gained (3D turns, black and white,
	//spin), 5 lost (delete -> mute, cut -> set_duration, move -> skip_start: chosen as surely as the good ones)
	static final double METHOD_P = 0.6;
	static final boolean METHODS = !"off".equals(System.getProperty("tde.assistantCodeMethods"));

	/**
	 * The functions and methods the code calls, checked against the request by closed choices (both orders, one batch):
	 * for each top-level call, the functions of its part or the methods of its class, with the first sentence of their
	 * documentation; the request only (the model chose mute() for "turn the sound up" in its three codes, animate_3d()
	 * for "turn once around itself"). A choice that differs: the code written again with the method decided, the other
	 * one forbidden (CodeGrammar), its candidates voted. Null: nothing to change
	 */
	Run methodsChecked(Run aWin,Sim aCur,Task aT,List<Task> aTasks,String aUser,String aPrefill) throws Exception {
		if(aT.kept == null || !METHODS) {
			return null;
		}
		List<Object[]> aQs = new ArrayList<Object[]>();
		List<Map<String,Object>> aItems = new ArrayList<Map<String,Object>>();
		//The things of the project a call may act on: its medias and its clips, by their variables
		LinkedHashMap<String,String> aThings = new LinkedHashMap<String,String>();
		for(Med aM : aCur.medias) {
			if(aM.var != null) {
				aThings.put(aM.var, "the media "+aM.name+" ("+aM.kind+") of the library, "+(aM.onTimeline ? "on the time lines" : "NOT on the time lines yet"));
			}
		}
		for(Cl aC : aCur.clips) {
			if(aC.var != null) {
				aThings.put(aC.var, "the clip of "+aC.media.name+" ("+aC.media.kind+") on the line "+aC.line.name+", "+num(aC.start)+"-"+num(aC.end)+" s");
			}
		}
		Set<String> aAsked = new java.util.HashSet<String>();
		for(Object aO : body(aT.kept)) {
			Map<String,Object> aSt = (Map<String,Object>)aO;
			if(!(aSt.get("value") instanceof Map) || ((Map<String,Object>)aSt.get("value")).get("call") == null) {
				continue;
			}
			Map<String,Object> aCallee = (Map<String,Object>)((Map<String,Object>)aSt.get("value")).get("call");
			//The thing the call acts on (a variable of the project), once per variable
			if(aCallee.get("attr") instanceof List && ((List<Object>)aCallee.get("attr")).get(0) instanceof Map) {
				Object aVar = ((Map<String,Object>)((List<Object>)aCallee.get("attr")).get(0)).get("name");
				if(aVar instanceof String && aThings.containsKey(aVar) && aThings.size() > 1 && aAsked.add((String)aVar)) {
					aQs.add(new Object[] {null, aThings, aVar});
					choiceBoth(aItems, "Request of the user: "+prompt, "Which thing of the project does the request of the user speak about here "
							+"(the code used "+aVar+")?", aThings);
				}
			}
			AssistantApi.Fn aF = fnOf(aCallee);
			if(aF == null) {
				continue;
			}
			LinkedHashMap<String,String> aOpts = new LinkedHashMap<String,String>();
			for(AssistantApi.Fn aX : api.fns.values()) {
				boolean aSame = aF.cls != null ? aF.cls.equals(aX.cls) : aX.cls == null && aF.part.equals(aX.part);
				if(aSame && !aX.name.equals("answer") && !aX.name.equals("do_in_interface") && !aX.name.equals("find_file")) {
					aOpts.put(aX.name, aX.summary());
				}
			}
			if(aOpts.size() < 2 || !aOpts.containsKey(aF.name)) {
				continue;
			}
			aQs.add(new Object[] {aF, aOpts});
			choiceBoth(aItems, "Request of the user: "+prompt, "Which "+(aF.cls != null ? "method of a "+aF.cls : "function")
					+" does the request of the user need here (the code called "+aF.name+")?", aOpts);
		}
		if(aItems.isEmpty()) {
			return null;
		}
		List<Object> aR = planner.brain.batch(aItems);
		if(aR == null) {
			throw new Assistant.StoppedException();
		}
		List<String[]> aSwaps = new ArrayList<String[]>();
		List<String[]> aObjSwaps = new ArrayList<String[]>();
		StringBuilder aLog = new StringBuilder();
		for(int i = 0;i < aQs.size();i++) {
			AssistantApi.Fn aF = (AssistantApi.Fn)aQs.get(i)[0];
			LinkedHashMap<String,String> aOpts = (LinkedHashMap<String,String>)aQs.get(i)[1];
			if(aF == null) {
				//The thing acted on
				String aVar = (String)aQs.get(i)[2], aBest = aVar;
				double aBestP = both(aR, 2*i, aVar);
				for(String aK : aOpts.keySet()) {
					double aP = both(aR, 2*i, aK);
					if(aP > aBestP) {
						aBest = aK;
						aBestP = aP;
					}
				}
				boolean aSwap = !aBest.equals(aVar) && aBestP >= METHOD_P;
				aLog.append(String.format(java.util.Locale.ROOT, "%s %s -> %s %.2f (the code's %.2f)\n", aSwap ? "SWAP OBJECT" : "kept object", aVar, aBest, aBestP, both(aR, 2*i, aVar)));
				if(aSwap) {
					aObjSwaps.add(new String[] {aVar, aBest, aOpts.get(aBest)});
				}
				continue;
			}
			String aBest = aF.name;
			double aBestP = both(aR, 2*i, aF.name);
			for(String aK : aOpts.keySet()) {
				double aP = both(aR, 2*i, aK);
				if(aP > aBestP) {
					aBest = aK;
					aBestP = aP;
				}
			}
			boolean aSwap = !aBest.equals(aF.name) && aBestP >= METHOD_P;
			aLog.append(String.format(java.util.Locale.ROOT, "%s %s -> %s %.2f (the code's %.2f)\n", aSwap ? "SWAP" : "kept", aF.key(), aBest, aBestP, both(aR, 2*i, aF.name)));
			if(aSwap) {
				aSwaps.add(new String[] {aF.cls == null ? aF.name : aF.cls+"."+aF.name, aF.cls == null ? aBest : aF.cls+"."+aBest, aF.name});
			}
		}
		Assistant.log("CODER: METHODS CHECKED", text(aT.kept).trim()+"\n"+aLog);
		if(aSwaps.isEmpty() && aObjSwaps.isEmpty()) {
			return null;
		}
		//The code written again: the things and the methods decided, the methods replaced forbidden
		StringBuilder aHint = new StringBuilder();
		for(String[] aS : aObjSwaps) {
			aHint.append("\n# The request speaks about ").append(aS[1]).append(" (").append(aS[2]).append("), not ").append(aS[0]).append(".");
		}
		List<String> aNames = new ArrayList<String>(api.names());
		for(String[] aS : aSwaps) {
			aHint.append("\n# For this request use ").append(aS[1]).append(", not ").append(aS[0]).append(".");
			aNames.remove(aS[2]);
		}
		List<Map<String,Object>> aRep = new ArrayList<Map<String,Object>>();
		for(int k = 0;k < K;k++) {
			aRep.add(gen(aUser+aHint, aPrefill, aNames, 320, k == 0 ? 0 : SAMPLE_T, 300+k));
		}
		List<Object> aR2 = planner.brain.batch(aRep);
		if(aR2 == null) {
			throw new Assistant.StoppedException();
		}
		Object aOldKept = aT.kept;
		String aOldCode = aT.code;
		Run aNew = choose(aCur, aT, aTasks, new ArrayList<Object>(aR2));
		if(aNew == null) {
			aT.kept = aOldKept;
			aT.code = aOldCode;
		}
		return aNew;
	}

	/** The probability of aKey averaged over the answers of a choice asked in both orders */
	static double both(List<Object> aR,int aI,String aKey) {
		return (((Number)((Map<String,Object>)aR.get(aI)).getOrDefault(aKey, 0.0)).doubleValue()
				+((Number)((Map<String,Object>)aR.get(aI+1)).getOrDefault(aKey, 0.0)).doubleValue())/2;
	}

	static LinkedHashMap<String,String> reversed(LinkedHashMap<String,String> aO) {
		List<String> aK = new ArrayList<String>(aO.keySet());
		java.util.Collections.reverse(aK);
		LinkedHashMap<String,String> aR = new LinkedHashMap<String,String>();
		for(String aX : aK) {
			aR.put(aX, aO.get(aX));
		}
		return aR;
	}

	/** A choice in both orders: two items of a batch */
	static void choiceBoth(List<Map<String,Object>> aItems,String aState,String aQuestion,LinkedHashMap<String,String> aOpts) {
		aItems.add(decision(aState, aQuestion, aOpts));
		aItems.add(decision(aState, aQuestion, reversed(aOpts)));
	}

	//An optional argument removed below this probability that the request says it (a yes and its contrary, the argument
	//described with the ways a user says it; measured on 16 labeled arguments: 13 right, all the constant ones at 0.4,
	//against 11 with its name only: "sur la ligne audio" was not A1; a whole line judged alone: 4 / 8, all near 0.5)
	static final double GROUND_ARG_P = 0.4;
	//What an optional argument is, in the questions on the request: the ways a user says it
	static final Map<String,String> WHAT = Map.of(
			"start", "the start time (in seconds, or relative to another clip: after it, during its fade, overlapping it)",
			"line", "the line (by its name V1, V2, A1, or as the audio / sound line, a new line, the top, the bottom, the line of another clip)",
			"seconds", "the duration (in seconds)", "at", "the time (in seconds)",
			"above", "the place of the new line (between two lines, above a line, on top)",
			"below", "the place of the new line (below a line, at the bottom, under the others)");
	//A value of a Literal parameter replaced by the one decided from this probability
	static final double LITERAL_P = 0.5;

	/**
	 * The code kept checked against the request by closed decisions, all in one batch (the small model chooses well
	 * between concrete states, judges badly a line alone: "does the user ask for this line?" removed the place() a
	 * request needed, 0.09):
	 * - each parameter whose values are a Literal of the API (a layout, a setting, a direction, an amount, an axis):
	 *   its value chosen among them, with what the documentation says of each (the code took "2d" for a song);
	 * - each optional argument given (a line, a start): the call with it or without it (the code adds a start at 0, a
	 *   line nobody named);
	 * - each line, when there are several: the code with it or without it (a save, a duration nobody asked).
	 * The code changed is run again on the project: it must still work and differ, else the code kept as it was
	 */
	Run grounded(Run aWin,Sim aCur,Task aT,List<Task> aTasks) throws Exception {
		if(aT.kept == null) {
			return aWin;
		}
		Object aAns = deepCopy(aT.kept);
		List<Object> aBody = body(aAns);
		String aCode = text(aT.kept).trim();
		String aState = "Request of the user: "+prompt+"\nThe code written for it:\n"+aCode;
		List<Object[]> aQs = new ArrayList<Object[]>();
		List<Map<String,Object>> aItems = new ArrayList<Map<String,Object>>();
		List<Map<String,Object>> aCalls = new ArrayList<Map<String,Object>>();
		for(Object aO : aBody) {
			Map<String,Object> aSt = (Map<String,Object>)aO;
			if(("assign".equals(aSt.get("kind")) || "expr".equals(aSt.get("kind"))) && aSt.get("value") instanceof Map
					&& ((Map<String,Object>)aSt.get("value")).get("call") != null) {
				aCalls.add(aSt);
			}
		}
		for(Map<String,Object> aSt : aCalls) {
			Map<String,Object> aCall = (Map<String,Object>)aSt.get("value");
			String aSrc = src(aCall);
			AssistantApi.Fn aF = fnOf((Map<String,Object>)aCall.get("call"));
			Map<String,Object> aKw = (Map<String,Object>)aCall.getOrDefault("kw", Map.of());
			List<Object> aArgs = (List<Object>)aCall.getOrDefault("args", List.of());
			for(int k = 0;aF != null && k < aF.params.size();k++) {
				String[] aP = aF.params.get(k);
				LinkedHashMap<String,String> aOpts = aP.length > 2 && !aP[2].isEmpty() ? api.literalOptions(aF, aP[2]) : null;
				if(aOpts == null || aOpts.size() < 2) {
					continue;
				}
				//Its value in the code (given or the default)
				Object aV = aKw.containsKey(aP[0]) ? aKw.get(aP[0]) : k < aArgs.size() ? aArgs.get(k) : null;
				String aCurV = aV instanceof Map && ((Map<String,Object>)aV).get("const") instanceof String ? (String)((Map<String,Object>)aV).get("const")
						: aV == null && aP[1] != null ? String.valueOf(literal(aP[1])) : null;
				if(aCurV == null) {
					continue;
				}
				//The request only, the value of the code masked (shown, it anchored the choice: 7 / 10 right against 9 / 10)
				Map<String,Object> aMasked = (Map<String,Object>)deepCopy(aCall);
				Map<String,Object> aQm = new LinkedHashMap<String,Object>();
				aQm.put("src", "?");
				if(aKw.containsKey(aP[0]) || k >= aArgs.size()) {
					((Map<String,Object>)aMasked.computeIfAbsent("kw", x -> new LinkedHashMap<String,Object>())).put(aP[0], aQm);
				}
				else {
					((List<Object>)aMasked.get("args")).set(k, aQm);
				}
				String aQuestion = "In "+src(aMasked)+", which "+aP[0]+" does the request of the user mean?";
				aQs.add(new Object[] {"literal", aSt, aCall, aP[0], k, aCurV, aOpts, api.ordered(aP[2])});
				if(api.ordered(aP[2])) {
					//An ordered scale: its expected level (a choice among the levels went to "much" for "a little brighter")
					List<String> aLevels = new ArrayList<String>();
					for(Map.Entry<String,String> aE : aOpts.entrySet()) {
						aLevels.add(aE.getKey()+(aE.getValue().isEmpty() ? "" : ": "+aE.getValue()));
					}
					Map<String,Object> aD = new LinkedHashMap<String,Object>();
					aD.put("type", "score");
					aD.put("state", "Request of the user: "+prompt);
					aD.put("question", aQuestion);
					aD.put("options", aLevels);
					aItems.add(Map.of("decide", aD));
					aItems.add(Map.of("decide", aD));
				}
				else {
					choiceBoth(aItems, "Request of the user: "+prompt, aQuestion, aOpts);
				}
			}
			//The optional arguments given, by keyword or by position (move(V1, 0.0))
			List<String> aGiven = new ArrayList<String>(aKw.keySet());
			for(int k = 0;aF != null && k < aArgs.size() && k < aF.params.size();k++) {
				aGiven.add("#"+k);
			}
			for(String aK0 : aGiven) {
				boolean aPos = aK0.startsWith("#");
				String aK = aPos ? aF.params.get(Integer.parseInt(aK0.substring(1)))[0] : aK0;
				String[] aP = null;
				for(String[] aX : aF == null ? List.<String[]>of() : aF.params) {
					if(aX[0].equals(aK)) {
						aP = aX;
					}
				}
				if(aP == null || aP[1] == null || (aP.length > 2 && api.literal(aP[2]) != null)) {
					continue;
				}
				//Only a constant or a line: a value computed from the clips comes from the request (the start of a clip
				//overlapping another one, 19 s, was judged unsaid: 0.11)
				Map<String,Object> aV = (Map<String,Object>)(aPos ? aArgs.get(Integer.parseInt(aK0.substring(1))) : aKw.get(aK));
				if(aV == null) {
					continue;
				}
				boolean aConst = aV.containsKey("const") || (aV.get("name") != null && String.valueOf(aV.get("name")).matches("[VA][0-9]+"));
				if(!aConst) {
					continue;
				}
				String aWhat = WHAT.getOrDefault(aK, "the "+aK.replace('_', ' '));
				aQs.add(new Object[] {"arg", aSt, aCall, aK0});
				aItems.add(noul("Request of the user: "+prompt, "Does the request of the user say "+aWhat+" (here "+src(aV)+")?"));
				aItems.add(noul("Request of the user: "+prompt, "Is "+aWhat+" ("+src(aV)+") a choice the request of the user does not make?"));
			}
		}
		if(aItems.isEmpty()) {
			return aWin;
		}
		List<Object> aR = planner.brain.batch(aItems);
		if(aR == null) {
			throw new Assistant.StoppedException();
		}
		List<Object> aDropLines = new ArrayList<Object>();
		List<Object[]> aChanges = new ArrayList<Object[]>();
		StringBuilder aLog = new StringBuilder();
		for(int i = 0;i < aQs.size();i++) {
			Object[] aQ = aQs.get(i);
			String aSrcSt = String.valueOf(((Map<String,Object>)aQ[1]).get("src"));
			if("literal".equals(aQ[0])) {
				LinkedHashMap<String,String> aOpts = (LinkedHashMap<String,String>)aQ[6];
				List<String> aKeys = new ArrayList<String>(aOpts.keySet());
				String aBest = null;
				double aBestP = -1;
				if((Boolean)aQ[7]) {
					//The expected level, its probability that of the level rounded
					double aExp = 0;
					for(int k = 0;k < aKeys.size();k++) {
						aExp += k*((Number)((Map<String,Object>)aR.get(2*i)).getOrDefault(""+k, 0.0)).doubleValue();
					}
					int aLv = (int)Math.max(0, Math.min(aKeys.size()-1, Math.round(aExp)));
					aBest = aKeys.get(aLv);
					aBestP = 1;
				}
				else {
					for(String aK : aKeys) {
						double aP = both(aR, 2*i, aK);
						if(aP > aBestP) {
							aBest = aK;
							aBestP = aP;
						}
					}
				}
				boolean aChange = !aBest.equals(aQ[5]) && aBestP >= LITERAL_P;
				aLog.append(String.format(java.util.Locale.ROOT, "%s %s=%s -> %s %.2f in %s\n", aChange ? "CHANGED" : "kept", aQ[3], aQ[5], aBest, aBestP, aSrcSt));
				if(aChange) {
					aChanges.add(new Object[] {aQ[2], aQ[3], aQ[4], aBest});
				}
				continue;
			}
			double aY = ((Number)((Map<String,Object>)aR.get(2*i)).get("1")).doubleValue();
			double aN = ((Number)((Map<String,Object>)aR.get(2*i+1)).get("1")).doubleValue();
			double aP = (aY+1-aN)/2;
			boolean aLine = "line".equals(aQ[0]);
			boolean aDrop = aP < GROUND_ARG_P;
			aLog.append(String.format(java.util.Locale.ROOT, "%s p(said)=%.2f %s%s\n", aDrop ? "REMOVED" : "kept", aP, aLine ? "line " : "argument "+aQ[3]+" of ", aSrcSt));
			if(aDrop) {
				if(aLine) {
					aDropLines.add(aQ[1]);
				}
				else {
					aChanges.add(new Object[] {aQ[2], aQ[3], -1, null});
				}
			}
		}
		Run aBest = aWin;
		if(!aDropLines.isEmpty() || !aChanges.isEmpty()) {
			//The arguments (removed, or their value decided) in the copy, then the lines removed, else the arguments only
			for(Object[] aC : aChanges) {
				Map<String,Object> aCall = (Map<String,Object>)aC[0];
				Map<String,Object> aKw = (Map<String,Object>)aCall.computeIfAbsent("kw", x -> new LinkedHashMap<String,Object>());
				String aName = (String)aC[1];
				if(aC[3] == null) {
					if(aName.startsWith("#")) {
						Map<String,Object> aNone = new LinkedHashMap<String,Object>();
						aNone.put("const", null);
						((List<Object>)aCall.get("args")).set(Integer.parseInt(aName.substring(1)), aNone);
					}
					else {
						aKw.remove(aName);
					}
					continue;
				}
				List<Object> aArgs = (List<Object>)aCall.getOrDefault("args", new ArrayList<Object>());
				int aIdx = (Integer)aC[2];
				Map<String,Object> aConst = new LinkedHashMap<String,Object>();
				aConst.put("const", aC[3]);
				if(!aKw.containsKey(aName) && aIdx >= 0 && aIdx < aArgs.size()) {
					aArgs.set(aIdx, aConst);
				}
				else {
					aKw.put(aName, aConst);
				}
			}
			for(int aPass = 0;aPass < 2 && aBest == aWin;aPass++) {
				if(aPass == 0 && aDropLines.isEmpty()) {
					continue;
				}
				if(aPass == 1 && aChanges.isEmpty()) {
					break;
				}
				Object aTry = deepCopy(aAns);
				if(aPass == 0) {
					List<Object> aB = body(aTry);
					List<Object> aOrig = body(aAns);
					for(int k = aOrig.size()-1;k >= 0;k--) {
						if(aDropLines.contains(aOrig.get(k))) {
							aB.remove(k);
						}
					}
				}
				Run aRun = simulate(aCur, aT, aTasks, aTry);
				if(aRun.error == null && !aRun.lines().equals(aWin.lines())) {
					aBest = aRun;
					aT.kept = aTry;
					aT.code = aCode+"\n# (checked against the request: "+(aPass == 0 ? "lines and arguments" : "arguments")+" changed)";
				}
			}
		}
		Assistant.log("CODER: GROUNDING", aCode+"\n"+aLog+(aBest == aWin ? "-> unchanged" : "-> "+String.join(" ; ", aBest.lines())));
		return aBest;
	}

	// ===================================================================================================== the application

	//New codes written for the rest of a task after a call that failed on the application
	static final int CONTINUATIONS = 1;

	/**
	 * The request done on the application: planned as code (planAll()), then each task run again on the project of the
	 * application, each call made by its gestures and checked (perform()); a call that fails: the model writes the rest
	 * from the project of now (CONTINUATIONS), else the task is reported not done. Always true (the request handled)
	 */
	boolean run(String aPrompt) throws Exception {
		prompt = aPrompt;
		api = AssistantApi.get();
		long aT0 = System.currentTimeMillis();
		g.status(g.tde.gui.lngs.get("Assistant.Planning"));
		List<Task> aTasks = planAll(simOf(planner.world));
		Assistant.log("CODER: PLAN", "Request: "+aPrompt+"\n"+planText(aTasks)+"("+(System.currentTimeMillis()-aT0)+" ms)");
		List<AssistantPlanner.Part> aParts = new ArrayList<AssistantPlanner.Part>();
		for(Task aT : aTasks) {
			aParts.add(part(aT.text, aT.question ? "question" : "other"));
		}
		planner.parts = aParts;
		planner.toCheck.clear();
		if(aParts.size() > 1) {
			planner.labels(aParts);
			planner.showTasks(aParts, null);
		}
		List<String> aDone = new ArrayList<String>();
		for(int i = 0;i < aTasks.size();i++) {
			if(g.stopRequested) {
				return true;
			}
			Task aT = aTasks.get(i);
			AssistantPlanner.Part aP = aParts.get(i);
			if(aParts.size() > 1) {
				planner.showTasks(aParts, aP);
			}
			String aWhy = execute(aT, aTasks, aP, aDone);
			if(aP.question != null) {
				return planner.askUser(aParts, aP);
			}
			aP.status = aWhy == null ? AssistantPlanner.DONE : AssistantPlanner.NOT_DONE;
			if(aWhy != null) {
				aP.reasonKey = "failed";
				aP.reasonText = aWhy;
			}
		}
		if(!g.stopRequested) {
			planner.check(aPrompt);
			if(aParts.size() > 1) {
				planner.showTasks(aParts, null);
			}
			planner.report(aParts);
		}
		planner.remember(aDone, null);
		Assistant.log("CODER: END", (System.currentTimeMillis()-aT0)+" ms");
		return true;
	}

	static AssistantPlanner.Part part(String aText,String aAction) {
		AssistantPlanner.Part aP = new AssistantPlanner.Part();
		aP.text = aText;
		aP.action = aAction;
		aP.probs = new LinkedHashMap<String,Double>(Map.of(aAction, 1.0));
		return aP;
	}

	/** A task made on the application; null: done, else why not */
	String execute(Task aT,List<Task> aTasks,AssistantPlanner.Part aP,List<String> aDone) throws Exception {
		if(aT.question) {
			planner.answer(aP, prompt);
			return null;
		}
		if(aT.kept == null) {
			//No code worked: the executor does it
			aP.action = "other";
			return planner.byExecutor(aP, prompt, null) ? null : (aP.reasonText == null || aP.reasonText.isEmpty() ? "not done" : aP.reasonText);
		}
		Object aCode = aT.kept;
		for(int aTry = 0;;aTry++) {
			Sim aNow = simOf(planner.world);
			Run aR = new Run(aNow, true);
			aR.task = aT;
			for(int k = 0;k < aT.inputs.size();k++) {
				aR.vars.put(aT.params.get(k), rebind(aTasks.get(aT.inputs.get(k)).result, aNow));
			}
			try {
				List<Object> aBody = body(aCode);
				execBody(aR, aBody);
				aT.result = aR.ret;
				aDone.addAll(aR.done);
				aP.results.append(String.join("\n", aR.done)).append("\n");
				return null;
			}
			catch(CodeError e) {
				aDone.addAll(aR.done);
				aP.results.append(String.join("\n", aR.done)).append("\n");
				if(aR.asking != null) {
					aP.question = aR.asking.question;
					return null;
				}
				Assistant.log("CODER: CALL FAILED ON THE APPLICATION", aT.text+"\nline "+e.line+": "+e.getMessage());
				if(aTry >= CONTINUATIONS || g.stopRequested) {
					return e.getMessage();
				}
				aCode = continuation(aT, aTasks, text(aCode), e);
				if(aCode == null) {
					return e.getMessage();
				}
			}
		}
	}

	/** The code that finishes a task after a call that failed, written from the project of now (K candidates, the vote) */
	Object continuation(Task aT,List<Task> aTasks,String aCode,CodeError aE) throws Exception {
		Sim aNow = simOf(planner.world);
		String aRepair = "\n# The code written for it:\n"+indent(aCode)+"\n# Its calls before line "+aE.line+" were made on the application; line "
				+aE.line+" failed: "+aE.getMessage()+"\n# Write the code that finishes it from THE PROJECT NOW (what was made stays made).";
		boolean aWhole = "whole".equals(MODE);
		String aUser = (aWhole ? wholePrompt(aNow) : taskPrompt(aNow, aTasks, aT, null))+aRepair;
		String aPrefill = aWhole ? "def main():\n    " : defOf(aT);
		List<Map<String,Object>> aItems = new ArrayList<Map<String,Object>>();
		for(int k = 0;k < K;k++) {
			aItems.add(gen(aUser, aPrefill, api.names(), 320, k == 0 ? 0 : SAMPLE_T, 200+k));
		}
		List<Object> aR = planner.brain.batch(aItems);
		if(aR == null) {
			throw new Assistant.StoppedException();
		}
		Task aCopy = new Task();
		aCopy.index = aT.index;
		aCopy.text = aT.text;
		aCopy.inputs.addAll(aT.inputs);
		aCopy.params.addAll(aT.params);
		Run aWin = choose(aNow, aCopy, aTasks, new ArrayList<Object>(aR));
		return aWin == null ? null : aCopy.kept;
	}

	/** A thing of an earlier project (the result of an earlier task) in the project of now: by its name, line and start */
	static Object rebind(Object aV,Sim aNow) {
		if(aV instanceof Med) {
			Med aM = aNow.media(((Med)aV).name);
			return aM != null ? aM : aV;
		}
		if(aV instanceof Ln) {
			Ln aL = aNow.line(((Ln)aV).name);
			return aL != null ? aL : aV;
		}
		if(aV instanceof Cl) {
			Cl aC = (Cl)aV, aBest = null;
			for(Cl aX : aNow.clips) {
				if(aX.media.name.equals(aC.media.name) && aX.line.name.equals(aC.line.name)
						&& (aBest == null || Math.abs(aX.start-aC.start) < Math.abs(aBest.start-aC.start))) {
					aBest = aX;
				}
			}
			return aBest != null ? aBest : aV;
		}
		return aV;
	}

	/**
	 * The steps of a call made on the application (real run only): its gestures (doStep()), a task of the executor, an
	 * answer; then the project read again must be the project simulated after the call (differences()), the values the
	 * simulation did not know taken from it (sync())
	 */
	void perform(Run aR,int aFrom,int aLine,String aCall) throws Exception {
		if(!aR.real || aFrom >= aR.steps.size()) {
			return;
		}
		Sim aBefore = simOf(planner.world);
		int aDone0 = aR.done.size();
		for(int i = aFrom;i < aR.steps.size();i++) {
			for(Map<String,Object> aX : expand(aR.steps.get(i), aR.task, false)) {
				if(g.stopRequested) {
					throw new Assistant.StoppedException();
				}
				String aDo = String.valueOf(aX.get("do"));
				if("@executor".equals(aDo)) {
					AssistantPlanner.Part aP = part((String)aX.get("task"), aX.get("_action") == null ? "other" : (String)aX.get("_action"));
					planner.parts = new ArrayList<AssistantPlanner.Part>(List.of(aP));
					boolean aOk = planner.byExecutor(aP, prompt, null);
					aR.done.add("executor: "+aP.text+(aOk ? "" : " (not done)"));
					if(aP.question != null) {
						aR.asking = aP;
						throw new CodeError("a question to the user", aLine);
					}
					if(!aOk) {
						throw new CodeError("the interface task \""+aP.text+"\" was not done"+(aP.reasonText == null || aP.reasonText.isEmpty() ? "" : ": "+aP.reasonText), aLine);
					}
					continue;
				}
				if("@answer".equals(aDo)) {
					planner.answer(part((String)aX.get("question"), "question"), prompt);
					continue;
				}
				Map<String,Object> aStep = resolve(aX);
				String aRes = g.doStep(aStep);
				if(aRes == null) {
					if(g.stopRequested) {
						throw new Assistant.StoppedException();
					}
					throw new CodeError("the gesture "+stepLines(aStep).get(0)+" failed: "+(g.lastError == null ? "?" : g.lastError), aLine);
				}
				aR.done.add(AssistantGUI.describe(aStep)+": "+aRes);
				if(("set_value".equals(aStep.get("do")) || "simulate".equals(aStep.get("do"))) && aR.sim.current != null) {
					String aProc = aR.sim.current.effects.isEmpty() ? null : aR.sim.current.effects.get(aR.sim.current.effects.size()-1);
					if(aProc != null) {
						planner.toCheck.add(new String[] {aR.sim.current.media.name, aProc, prompt});
					}
				}
			}
		}
		//The history and the panels follow the gestures
		Thread.sleep(400);
		Sim aAfter = simOf(planner.world);
		String aWrong = differences(aR.sim, aAfter);
		Assistant.log("CODER: CALL MADE", aCall+" (line "+aLine+")\n"+String.join("\n", aR.done.subList(aDone0, aR.done.size()))+"\nCHECK: "+(aWrong == null ? "the project is as expected" : aWrong));
		if(aWrong != null) {
			throw new CodeError("after "+aCall+": "+aWrong, aLine);
		}
		sync(aR.sim, aAfter);
	}

	/** The project of the application against the project simulated: what is not as expected, null when all is */
	static String differences(Sim aS,Sim aReal) {
		List<String> aW = new ArrayList<String>();
		if(aS.project != null) {
			String aP = aReal.project == null ? "" : aReal.project.replaceAll("(?i)\\.3De$", "");
			if(!aP.equalsIgnoreCase(aS.project) && !new java.io.File(aS.project).getName().replaceAll("(?i)\\.3De$", "").equalsIgnoreCase(aP)) {
				aW.add("the project is "+(aReal.project == null ? "not saved" : aReal.project)+", not "+aS.project);
			}
		}
		if(aReal.medias.size() < aS.medias.size()) {
			aW.add("the library holds "+aReal.medias.size()+" medias, "+aS.medias.size()+" expected");
		}
		for(boolean aAudio : new boolean[] {false, true}) {
			if(aReal.stack(aAudio).size() != aS.stack(aAudio).size()) {
				aW.add(aReal.stack(aAudio).size()+" "+(aAudio ? "sound" : "video")+" lines, "+aS.stack(aAudio).size()+" expected");
			}
		}
		Set<Cl> aUsed = java.util.Collections.newSetFromMap(new IdentityHashMap<Cl,Boolean>());
		int aN = 0;
		for(Cl aC : aS.clips) {
			if(aC.media.name.startsWith("(")) {
				aN++;
				continue;
			}
			Cl aM = match(aC, aReal, aUsed);
			if(aM == null) {
				aW.add("no clip of "+aC.media.name+(aC.lineGuessed ? "" : " on "+aC.line.name));
				continue;
			}
			aUsed.add(aM);
			if(!Double.isNaN(aC.start) && Math.abs(aM.start-aC.start) > 0.06) {
				aW.add("the clip of "+aC.media.name+" starts at "+num(aM.start)+" s, "+num(aC.start)+" expected");
			}
			if(!Double.isNaN(aC.end) && !Double.isNaN(aC.start) && Math.abs(aM.end-aC.end) > 0.06) {
				aW.add("the clip of "+aC.media.name+" ends at "+num(aM.end)+" s, "+num(aC.end)+" expected");
			}
			if(Math.abs(aM.fadeIn-aC.fadeIn) > 0.06) {
				aW.add("the clip of "+aC.media.name+" has a fade in of "+num(aM.fadeIn)+" s, "+num(aC.fadeIn)+" expected");
			}
			if(Math.abs(aM.fadeOut-aC.fadeOut) > 0.06) {
				aW.add("the clip of "+aC.media.name+" has a fade out of "+num(aM.fadeOut)+" s, "+num(aC.fadeOut)+" expected");
			}
			for(String aE : aC.effects) {
				if(!aM.effects.contains(aE)) {
					aW.add("the clip of "+aC.media.name+" has no effect "+aE);
				}
			}
		}
		if(aReal.clips.size() < aS.clips.size()) {
			aW.add(aReal.clips.size()+" clips on the time lines, "+aS.clips.size()+" expected");
		}
		else if(aReal.clips.size() > aS.clips.size() && aN == 0) {
			aW.add(aReal.clips.size()+" clips on the time lines, "+aS.clips.size()+" expected");
		}
		return aW.isEmpty() ? null : String.join("; ", aW);
	}

	/** The clip of the project aReal that is the simulated one aC: its media, its line (unless chosen by the application), the nearest start */
	static Cl match(Cl aC,Sim aReal,Set<Cl> aUsed) {
		Cl aBest = null;
		for(Cl aX : aReal.clips) {
			if(aUsed.contains(aX) || !aX.media.name.equals(aC.media.name) || (!aC.lineGuessed && !aX.line.name.equals(aC.line.name))) {
				continue;
			}
			double aD = Double.isNaN(aC.start) ? 0 : Math.abs(aX.start-aC.start);
			if(aBest == null || aD < (Double.isNaN(aC.start) ? 0 : Math.abs(aBest.start-aC.start))) {
				aBest = aX;
			}
		}
		return aBest;
	}

	/** What the simulation did not know taken from the project of the application: times, lines chosen, names of new medias */
	static void sync(Sim aS,Sim aReal) {
		Set<String> aKnown = new java.util.HashSet<String>();
		for(Med aM : aS.medias) {
			aKnown.add(aM.name);
		}
		List<Med> aNew = new ArrayList<Med>();
		for(Med aM : aReal.medias) {
			if(!aKnown.contains(aM.name)) {
				aNew.add(aM);
			}
		}
		for(Med aM : aS.medias) {
			if(aM.name.startsWith("(") && !aNew.isEmpty()) {
				Med aR = aNew.remove(0);
				aM.name = aR.name;
				aM.kind = aR.kind;
			}
		}
		if(aReal.lines.size() == aS.lines.size()) {
			for(int i = 0;i < aS.lines.size();i++) {
				aS.lines.get(i).name = aReal.lines.get(i).name;
			}
		}
		Set<Cl> aUsed = java.util.Collections.newSetFromMap(new IdentityHashMap<Cl,Boolean>());
		for(Cl aC : aS.clips) {
			Cl aM = match(aC, aReal, aUsed);
			if(aM == null) {
				continue;
			}
			aUsed.add(aM);
			aC.start = aM.start;
			aC.end = aM.end;
			aC.fadeIn = aM.fadeIn;
			aC.fadeOut = aM.fadeOut;
			if(aC.lineGuessed) {
				Ln aL = aS.line(aM.line.name);
				if(aL != null) {
					aC.line = aL;
					aC.lineGuessed = false;
				}
			}
		}
	}
}
