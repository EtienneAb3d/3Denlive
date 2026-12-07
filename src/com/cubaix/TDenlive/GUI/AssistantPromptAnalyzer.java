package com.cubaix.TDenlive.GUI;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import com.cubaix.TDenlive.GUI.AssistantPlanner.Ent;

/**
 * Module 1 of the orchestrator, the PROMPT ANALYZER. It reads the task and finds, among what the project holds, what
 * the task is about, and states where each thing is: a media only in the library (not yet in the montage), a clip on
 * a line of the time lines, the line named by the task = the DESTINATION. Closed decisions and code only (never a
 * generation): its facts are what the planner and the executor must not guess. The first stage, the cut of the whole
 * request into tasks, is AssistantPlanner.plan() (the same analysis at the level of the request).
 */
class AssistantPromptAnalyzer {
	final AssistantPlanner p;
	//A line named in a text: V2, A1
	static final Pattern LINE_NAMED = Pattern.compile("(?i)(?<![\\w.])([VA])\\s?(\\d{1,2})(?![\\w.])");

	AssistantPromptAnalyzer(AssistantPlanner aP) {
		p = aP;
	}

	/**
	 * Adds to the dossier what the task names and where it is. Called again with something missing: the thing
	 * is chosen again knowing what was missing.
	 */
	void analyze(AssistantDossier aD) throws Exception {
		aD.facts.clear();
		List<Ent> aMedias = p.world.medias();
		List<Ent> aClips = p.world.clips();
		//A folder or a project of the disk named by the task: what it speaks about is there, not in the media list. The choice among
		//the medias, a closed choice with a bias on the order of its options (0.73 then 0.08 for the same media, NONE never taken),
		//gave "import the main video clip from project Demos/Remix" the media "Jasmine clip.mp4" (the word clip): the executor then
		//read the project of now and added that media again. No fact is written instead: "the files are on the disk" sent the executor to
		//find_files (search the disk) instead of reading the project named
		String aTaskText = aD.task.replaceAll("\\(the user asked:.*$", "");
		boolean aPlace = p.placeNamed(aTaskText);
		//1) the media (or clip) the task speaks about
		Ent aThing = null;
		if(!aMedias.isEmpty() && !aPlace) {
			LinkedHashMap<String,String> aOpts = new LinkedHashMap<String,String>();
			for(Ent aM : aMedias) {
				aOpts.put(aM.name, aM.kind);
			}
			aOpts.put("NONE", "no media or clip of the project: the task speaks of something else (a file of the disk, a new thing, the project...)");
			String aCtx = "Task: "+aD.task+(aD.missing.isEmpty() ? "" : "\nMissing: "+String.join("; ", aD.missing));
			String aName = p.best(aCtx, "Which media or clip of the project does the task speak about?", aOpts);
			for(Ent aM : aMedias) {
				if(aM.name.equals(aName)) {
					aThing = aM;
				}
			}
		}
		if(aThing != null) {
			StringBuilder aOn = new StringBuilder();
			for(Ent aC : aClips) {
				if(aC.name.equals(aThing.name)) {
					aOn.append(aOn.length() > 0 ? "; " : "").append(String.format(java.util.Locale.ROOT, "on the line %s (%.1f-%.1f s)", aC.line, aC.start, aC.end));
				}
			}
			aD.facts.add(aOn.length() == 0
				? "- \""+aThing.name+"\" ("+aThing.kind+") is only in the LIBRARY: it has NO clip on the time lines yet."
				: "- \""+aThing.name+"\" ("+aThing.kind+") is a CLIP of the time lines, "+aOn+".");
		}
		//2) the line named by the task: the destination
		Matcher aM = LINE_NAMED.matcher(aD.task.replaceAll("\\(the user asked:.*$", ""));
		java.util.LinkedHashSet<String> aNamed = new java.util.LinkedHashSet<String>();
		while(aM.find()) {
			aNamed.add(aM.group(1).toUpperCase()+aM.group(2));
		}
		List<Ent> aLines = p.world.lines();
		//"between V1 and V2": a line that does not exist yet, the two named are its neighbors, not the destination
		Matcher aBetween = Pattern.compile("(?i)\\bbetween\\s+([VA])\\s?(\\d{1,2})\\s+and\\s+([VA])\\s?(\\d{1,2})\\b").matcher(aD.task);
		if(aBetween.find()) {
			String aLow = aBetween.group(1).toUpperCase()+aBetween.group(2), aHigh = aBetween.group(3).toUpperCase()+aBetween.group(4);
			aD.facts.add("- the task asks for a NEW line BETWEEN "+aLow+" and "+aHigh+": it does not exist yet; "+aLow+" and "+aHigh
				+" are its neighbors, NOT the destination.");
			aNamed.remove(aLow);
			aNamed.remove(aHigh);
		}
		for(String aL : aNamed) {
			boolean aExists = aLines.stream().anyMatch(l -> l.name.equals(aL));
			aD.facts.add("- the task names the line "+aL+": it is the DESTINATION (where the thing must go), not where it is now"
				+(aExists ? "" : "; it does not exist yet (add_line first)")+".");
		}
		//3) a file of the disk named by the task
		//(not a media of the project that has the extension of a file in its name)
		boolean aLibraryName = false;
		for(Ent aLib : aMedias) {
			aLibraryName |= aTaskText.toLowerCase().contains(aLib.name.toLowerCase());
		}
		if(!aLibraryName && p.fileNamed(aTaskText)) {
			aD.facts.add("- the task names a file of the disk: it is not in the library until add_media.");
		}
		Assistant_log(aD);
	}

	static void Assistant_log(AssistantDossier aD) {
		com.cubaix.TDenlive.ai.Assistant.log("PROMPT ANALYZER", aD.task+" -> "+aD.facts);
	}
}
