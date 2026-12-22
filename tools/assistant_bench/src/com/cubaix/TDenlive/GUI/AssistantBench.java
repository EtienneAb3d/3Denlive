package com.cubaix.TDenlive.GUI;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import com.cubaix.TDenlive.ai.Assistant;
import com.cubaix.TDenlive.model3d.Gltf;

/**
 * Regression bench of the AI assistant (tools/assistant_bench, run by run_bench.sh): every request of cases.json
 * planned by the real state machine (AssistantPlanner.dryRun(), the model of the application: 2B or 4B) on a project
 * of projects.json, nothing done; the steps planned compared with the steps expected.
 * Arguments: <model id: 2B | 4B> <cases.json> <projects.json> <report.json> [filter: ids, categories or languages,
 * comma separated]
 */
public class AssistantBench {

	public static void main(String[] aArgs) throws Exception {
		String aModelId = aArgs[0];
		Map<String,Object> aCasesF = (Map<String,Object>)json(aArgs[1]);
		Map<String,Object> aProjects = (Map<String,Object>)json(aArgs[2]);
		File aReport = new File(aArgs[3]);
		String aFilter = aArgs.length > 4 ? ","+aArgs[4].toLowerCase()+"," : null;
		String aTdeDir = System.getProperty("user.home")+File.separator+"3Denlive";
		System.setProperty("tde.assistantBenchModels", "on");
		Assistant.Choice aChoice = Assistant.choose(aTdeDir, aModelId);
		if(aChoice == null || aChoice.model == null) {
			System.err.println("No model "+aModelId+" here: "+(aChoice == null ? "?" : aChoice.reason));
			System.exit(1);
		}
		Assistant aA = new Assistant(aTdeDir, aChoice, null);
		AssistantPlanner.Brain aBrain = new AssistantPlanner.Brain() {
			public LinkedHashMap<String,Double> decide(String aType,String aState,String aQuestion,Object aOptions,String aImage) throws Exception {
				return aA.decide(aType, aState, aQuestion, aOptions, aImage);
			}
			public String chat(String aSystem,List<String[]> aMessages,List<String> aImages,int aMaxTokens,List<String> aSteps) throws Exception {
				return aA.chat(aSystem, aMessages, aImages, aMaxTokens, aSteps);
			}
			public String exec(String aSystem,String aUser,List<String> aImages,List<String> aTools,List<String> aHeads) throws Exception {
				return aA.chatExec(aSystem, aUser, aImages, AssistantExecutor.MAX_TOKENS, aTools, aHeads);
			}
			public List<Object> batch(List<Map<String,Object>> aItems) throws Exception {
				return aA.batch(aItems);
			}
		};
		int aN = 0, aOk = 0, aActOk = 0;
		Map<String,int[]> aByCat = new TreeMap<String,int[]>();
		Map<String,int[]> aByLng = new TreeMap<String,int[]>();
		StringBuilder aJ = new StringBuilder("{\"model\": \"").append(aModelId).append("\", \"results\": [\n");
		long aT0 = System.currentTimeMillis();
		try {
			for(Object aCO : (List<Object>)aCasesF.get("cases")) {
				Map<String,Object> aC = (Map<String,Object>)aCO;
				String aId = (String)aC.get("id"), aCat = (String)aC.get("cat"), aLng = (String)aC.get("lng");
				if(aFilter != null && !aFilter.contains(","+aId.toLowerCase()+",") && !aFilter.contains(","+aCat.toLowerCase()+",")
						&& !aFilter.contains(","+aLng.toLowerCase()+",")) {
					continue;
				}
				AssistantPlanner aP = new AssistantPlanner(aBrain, world((Map<String,Object>)aProjects.get(aC.get("project"))));
				List<String> aExp = new ArrayList<String>();
				for(Object aE : (List<Object>)aC.get("expect")) {
					aExp.add(aE.toString());
				}
				long aT = System.currentTimeMillis();
				List<String> aGot;
				try {
					aGot = AssistantCoder.on() ? new AssistantCoder(aP).dryRun((String)aC.get("request")) : aP.dryRun((String)aC.get("request"));
				}
				catch(Throwable t) {
					aGot = List.of("ERROR "+t);
				}
				long aMS = System.currentTimeMillis()-aT;
				boolean aPass = match(normalized(aGot), 0, normalized(aExp), 0);
				boolean aActs = match(actions(normalized(aGot)), 0, actions(normalized(aExp)), 0);
				aN++;
				aOk += aPass ? 1 : 0;
				aActOk += aActs ? 1 : 0;
				count(aByCat, aCat, aPass);
				count(aByLng, aLng, aPass);
				System.out.println((aPass ? "  ok " : aActs ? "  ~~ " : "  XX ")+aId+" ["+aLng+"] "+aC.get("request")+String.format(" (%.1f s)", aMS/1000.0));
				if(!aPass) {
					System.out.println("       expected: "+String.join(" | ", aExp));
					System.out.println("       planned:  "+String.join(" | ", aGot));
				}
				aJ.append(aN > 1 ? ",\n" : "").append("{\"id\": \"").append(aId).append("\", \"pass\": ").append(aPass)
					.append(", \"actions\": ").append(aActs).append(", \"ms\": ").append(aMS).append(", \"planned\": [");
				for(int i = 0;i < aGot.size();i++) {
					aJ.append(i > 0 ? ", " : "").append(AssistantGUI.json(aGot.get(i)));
				}
				aJ.append("]}");
			}
		}
		catch(Throwable t) {
			aA.close();
			throw t;
		}
		//The verifications of a part: the project before, the changes after
		int aVN = 0, aVOk = 0;
		try {
			for(Object aVO : aCasesF.get("verify") == null ? List.of() : (List<Object>)aCasesF.get("verify")) {
				Map<String,Object> aV = (Map<String,Object>)aVO;
				String aId = (String)aV.get("id");
				if(aFilter != null && !aFilter.contains(","+aId.toLowerCase()+",") && !aFilter.contains(",verify,")
						&& !aFilter.contains(","+aV.get("lng").toString().toLowerCase()+",")) {
					continue;
				}
				Map<String,Object> aBefore = (Map<String,Object>)aProjects.get(aV.get("project"));
				Map<String,Object> aAfter = new LinkedHashMap<String,Object>(aBefore);
				aAfter.putAll((Map<String,Object>)aV.get("after"));
				AssistantPlanner aPB = new AssistantPlanner(aBrain, world(aBefore));
				AssistantPlanner aPA = new AssistantPlanner(aBrain, world(aAfter));
				double aP = aPB.verify((String)aV.get("action"), (String)aV.get("task"), (String)aV.get("request"), aPB.shortState(), aPA.shortState());
				boolean aExp = Boolean.TRUE.equals(aV.get("expect"));
				boolean aPass = aP < 0 ? false : (aP >= 0.5) == aExp;
				aVN++;
				aVOk += aPass ? 1 : 0;
				System.out.println((aPass ? "  ok " : "  XX ")+aId+" ["+aV.get("lng")+"] "+aV.get("task")+String.format(java.util.Locale.ROOT, ": p=%.2f, expected %s", aP, aExp ? "the task" : "not the task"));
			}
		}
		finally {
			aA.close();
		}
		if(aVN > 0) {
			System.out.println(String.format("=== %s verifications: %d / %d right", aModelId, aVOk, aVN));
		}
		aJ.append("\n]}\n");
		Files.writeString(aReport.toPath(), aJ.toString(), StandardCharsets.UTF_8);
		System.out.println();
		System.out.println(String.format("=== %s: %d / %d requests exact (%.0f %%), actions right in %d / %d; %.1f s per request",
				aModelId, aOk, aN, 100.0*aOk/Math.max(1, aN), aActOk, aN, (System.currentTimeMillis()-aT0)/1000.0/Math.max(1, aN)));
		System.out.println("By category: "+summary(aByCat));
		System.out.println("By language: "+summary(aByLng));
		System.out.println("Report: "+aReport.getAbsolutePath());
	}

	static Object json(String aPath) throws Exception {
		return Gltf.Json.parse(Files.readString(new File(aPath).toPath(), StandardCharsets.UTF_8));
	}

	static void count(Map<String,int[]> aM,String aK,boolean aPass) {
		int[] aC = aM.computeIfAbsent(aK, k -> new int[2]);
		aC[0] += aPass ? 1 : 0;
		aC[1]++;
	}

	static String summary(Map<String,int[]> aM) {
		StringBuilder aSB = new StringBuilder();
		for(Map.Entry<String,int[]> aE : aM.entrySet()) {
			aSB.append(aSB.length() > 0 ? ", " : "").append(aE.getKey()).append(" ").append(aE.getValue()[0]).append("/").append(aE.getValue()[1]);
		}
		return aSB.toString();
	}

	/** A project of projects.json as the planner sees it */
	static AssistantPlanner.World world(Map<String,Object> aP) {
		return new AssistantPlanner.World() {
			public String projectName() {
				return aP.get("name") == null ? null : aP.get("name").toString();
			}

			public List<AssistantPlanner.Ent> medias() {
				List<AssistantPlanner.Ent> aL = new ArrayList<AssistantPlanner.Ent>();
				for(Object aO : (List<Object>)aP.get("medias")) {
					Map<String,Object> aM = (Map<String,Object>)aO;
					AssistantPlanner.Ent aE = new AssistantPlanner.Ent(aM.get("name").toString());
					aE.kind = aM.get("kind").toString();
					for(Object aC : (List<Object>)aP.get("clips")) {
						aE.used |= aE.name.equals(((Map<String,Object>)aC).get("name"));
					}
					aL.add(aE);
				}
				return aL;
			}

			public List<AssistantPlanner.Ent> clips() {
				List<AssistantPlanner.Ent> aL = new ArrayList<AssistantPlanner.Ent>();
				List<AssistantPlanner.Ent> aLines = lines();
				for(Object aO : (List<Object>)aP.get("clips")) {
					Map<String,Object> aC = (Map<String,Object>)aO;
					AssistantPlanner.Ent aE = new AssistantPlanner.Ent(aC.get("name").toString());
					for(AssistantPlanner.Ent aM : medias()) {
						if(aM.name.equals(aE.name)) {
							aE.kind = aM.kind;
						}
					}
					aE.line = aC.get("line").toString();
					for(AssistantPlanner.Ent aTL : aLines) {
						if(aTL.name.equals(aE.line)) {
							aE.audio = aTL.audio;
							aE.index = aTL.index;
						}
					}
					aE.start = ((Number)aC.get("start")).doubleValue();
					aE.end = ((Number)aC.get("end")).doubleValue();
					if(aC.get("extra") != null) {
						aE.extra = aC.get("extra").toString();
					}
					aL.add(aE);
				}
				return aL;
			}

			public List<AssistantPlanner.Ent> lines() {
				List<AssistantPlanner.Ent> aL = new ArrayList<AssistantPlanner.Ent>();
				int[] aIdx = new int[2];
				for(Object aO : (List<Object>)aP.get("lines")) {
					AssistantPlanner.Ent aE = new AssistantPlanner.Ent(aO.toString());
					aE.audio = aE.name.startsWith("A");
					aE.index = aIdx[aE.audio ? 1 : 0]++;
					for(Object aC : (List<Object>)aP.get("clips")) {
						aE.used |= aE.name.equals(((Map<String,Object>)aC).get("line"));
					}
					aL.add(aE);
				}
				return aL;
			}

			//(the folders of the demos of the application, "Demos/Remix")
			public boolean isPlace(String aPath) {
				return aPath.startsWith("Demos/");
			}

			public LinkedHashMap<String,String> projects() {
				LinkedHashMap<String,String> aL = new LinkedHashMap<String,String>();
				for(Map.Entry<String,Object> aE : ((Map<String,Object>)aP.get("projects")).entrySet()) {
					aL.put(aE.getKey(), aE.getValue().toString());
				}
				return aL;
			}
		};
	}

	/**
	 * The lines without the selections that change nothing: a select_clip of the clip a select_clip just before selected,
	 * with only changes of that clip between them (its fields, its sliders), applied to the lines planned and expected
	 */
	static List<String> normalized(List<String> aL) {
		List<String> aR = new ArrayList<String>();
		String aLast = null;
		for(String aS : aL) {
			String aT = aS.trim();
			if(aT.startsWith("select_clip ")) {
				if(aT.equals(aLast)) {
					continue;
				}
				aLast = aT;
			}
			else if(!(aT.startsWith("type ") || aT.startsWith("set_value ") || aT.startsWith("click key=Clip"))) {
				aLast = null;
			}
			aR.add(aS);
		}
		return aR;
	}

	/** Only the action of each line ("executor" and "answer" kept, "..." kept) */
	static List<String> actions(List<String> aL) {
		List<String> aR = new ArrayList<String>();
		for(String aS : aL) {
			String aT = aS.trim();
			aR.add(aT.startsWith("executor") ? "executor" : aT.startsWith("answer") ? "answer" : aT.equals("...") ? "..." : aT.split("\\s+")[0]);
		}
		return aR;
	}

	/** The planned lines from aI match the expected lines from aJ ("..." = any lines) */
	static boolean match(List<String> aGot,int aI,List<String> aExp,int aJ) {
		if(aJ == aExp.size()) {
			return aI == aGot.size();
		}
		String aE = aExp.get(aJ).trim();
		if(aE.equals("...")) {
			for(int k = aI;k <= aGot.size();k++) {
				if(match(aGot, k, aExp, aJ+1)) {
					return true;
				}
			}
			return false;
		}
		return aI < aGot.size() && line(aGot.get(aI), aE) && match(aGot, aI+1, aExp, aJ+1);
	}

	/** One planned line against one expected line */
	static boolean line(String aGot,String aExp) {
		if(aExp.equals("answer")) {
			return aGot.startsWith("answer");
		}
		if(aExp.startsWith("executor")) {
			//"executor" = any task given to the executor; "executor[files,medias]" = its groups of tools hold those
			if(!aGot.startsWith("executor")) {
				return false;
			}
			if(aExp.startsWith("executor[")) {
				String aGroups = aGot.contains("]") ? aGot.substring(aGot.indexOf('[')+1, aGot.indexOf(']')) : "";
				List<String> aHave = java.util.Arrays.asList(aGroups.split(","));
				for(String aG : aExp.substring(aExp.indexOf('[')+1, aExp.indexOf(']')).split(",")) {
					if(!aHave.contains(aG.trim())) {
						return false;
					}
				}
			}
			return true;
		}
		Map<String,String> aG = fields(aGot), aX = fields(aExp);
		if(!aG.get("do").equals(aX.get("do"))) {
			return false;
		}
		for(Map.Entry<String,String> aE : aX.entrySet()) {
			String aV = aG.get(aE.getKey());
			if(aV == null || !value(aV, aE.getValue())) {
				return false;
			}
		}
		return true;
	}

	/** "do k=v k=v" (a value runs up to the next " key=") */
	static Map<String,String> fields(String aS) {
		Map<String,String> aM = new LinkedHashMap<String,String>();
		String aT = aS.trim();
		int aSp = aT.indexOf(' ');
		aM.put("do", aSp < 0 ? aT : aT.substring(0, aSp));
		if(aSp < 0) {
			return aM;
		}
		java.util.regex.Matcher aK = java.util.regex.Pattern.compile("(?:^|\\s)([A-Za-z_][A-Za-z0-9_]*)=").matcher(aT);
		List<int[]> aPos = new ArrayList<int[]>();
		while(aK.find()) {
			aPos.add(new int[] {aK.start(1), aK.end()});
		}
		for(int i = 0;i < aPos.size();i++) {
			int aEnd = i+1 < aPos.size() ? aPos.get(i+1)[0] : aT.length();
			aM.put(aT.substring(aPos.get(i)[0], aPos.get(i)[1]-1), aT.substring(aPos.get(i)[1], aEnd).trim());
		}
		return aM;
	}

	/** A value against its expectation: "*", "a|b", "x..y", a number, a text (without case) */
	static boolean value(String aGot,String aExp) {
		if(aExp.equals("*")) {
			return true;
		}
		for(String aAlt : aExp.split("\\|")) {
			String aA = aAlt.trim();
			java.util.regex.Matcher aR = java.util.regex.Pattern.compile("(-?[0-9.]+)\\.\\.(-?[0-9.]+)").matcher(aA);
			try {
				if(aR.matches()) {
					double aV = Double.parseDouble(aGot);
					if(aV >= Double.parseDouble(aR.group(1)) && aV <= Double.parseDouble(aR.group(2))) {
						return true;
					}
					continue;
				}
				if(Math.abs(Double.parseDouble(aGot)-Double.parseDouble(aA)) < 1e-6) {
					return true;
				}
			}
			catch(NumberFormatException e) {
			}
			if(aGot.equalsIgnoreCase(aA)) {
				return true;
			}
		}
		return false;
	}
}
