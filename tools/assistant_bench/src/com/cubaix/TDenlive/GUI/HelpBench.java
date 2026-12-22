package com.cubaix.TDenlive.GUI;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

import com.cubaix.TDenlive.ai.Assistant;

/**
 * Bench of the help of the AI assistant (tools/assistant_bench, run by run_help_bench.sh): each request for help of
 * help_cases.json (questions on the use of the application, 6 languages) planned by the real state machine
 * (AssistantPlanner.plan(): ONE question, rewritten in English), then its documentation found two ways: the sections
 * the knowledge graph links to its words (AssistantGraph.retrieve(), the base shared with the facts of the actions) and
 * the topics chosen by decisions (docsFor(), cut at ANSWER_DOC_MAX as in the answers); a section expected among them;
 * then the answer written with each (answerText()), checked by the words it must say.
 * Arguments: <model id> <help_cases.json> <projects.json> <report.json> [filter: ids or languages, comma separated]
 */
public class HelpBench {
	static final Map<String,String> LANGUAGES = Map.of("EN", "English", "FR", "French", "DE", "German", "ES", "Spanish",
			"IT", "Italian", "PT", "Portuguese");

	@SuppressWarnings("unchecked")
	public static void main(String[] aArgs) throws Exception {
		String aModelId = aArgs[0];
		Map<String,Object> aCases = (Map<String,Object>)AssistantBench.json(aArgs[1]);
		Map<String,Object> aProjects = (Map<String,Object>)AssistantBench.json(aArgs[2]);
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
		List<AssistantDocs.Section> aAll = AssistantDocs.sections();
		Map<String,AssistantDocs.Section> aById = new HashMap<String,AssistantDocs.Section>();
		for(AssistantDocs.Section aS : aAll) {
			aById.put(aS.id, aS);
		}
		int aN = 0, aRouted = 0, aGraphDocs = 0, aDecideDocs = 0, aGraphAns = 0, aDecideAns = 0, aDo = 0, aDoOk = 0;
		long aGraphMs = 0, aDecideMs = 0;
		StringBuilder aJ = new StringBuilder("{\"model\": \"").append(aModelId).append("\", \"results\": [\n");
		try {
			for(Object aCO : (List<Object>)aCases.get("cases")) {
				Map<String,Object> aC = (Map<String,Object>)aCO;
				String aId = (String)aC.get("id"), aLng = (String)aC.get("lng"), aReq = (String)aC.get("request");
				if(aFilter != null && !aFilter.contains(","+aId.toLowerCase()+",") && !aFilter.contains(","+aLng.toLowerCase()+",")) {
					continue;
				}
				AssistantPlanner.World aW = AssistantBench.world((Map<String,Object>)aProjects.get(aC.get("project")));
				AssistantPlanner aP = new AssistantPlanner(aBrain, aW);
				List<AssistantPlanner.Part> aParts = aP.plan(aReq);
				boolean aIsHelp = aParts != null && aParts.size() == 1 && "question".equals(aParts.get(0).action);
				//A request to do something written as a question: never taken for help
				if(Boolean.TRUE.equals(aC.get("do"))) {
					aDo++;
					aDoOk += aIsHelp ? 0 : 1;
					System.out.println(String.format("  %s [%s] %s: %s", aId, aLng, aReq, aIsHelp ? "TAKEN FOR HELP" : "ok, to do: "
							+aParts.stream().map(p -> p.action).toList()));
					continue;
				}
				aN++;
				aRouted += aIsHelp ? 1 : 0;
				String aTask = aIsHelp ? aParts.get(0).text : (String)aC.get("en");
				long aT0 = System.currentTimeMillis();
				List<String> aG = AssistantGraph.get().retrieve(aTask, aReq, aW, AssistantPlanner.HELP_DOC_MAX, AssistantPlanner.HELP_SECTIONS);
				aGraphMs += System.currentTimeMillis()-aT0;
				aT0 = System.currentTimeMillis();
				List<String> aD = aP.docsFor(aTask+" (from the request: "+aReq+")");
				aDecideMs += System.currentTimeMillis()-aT0;
				//The sections of the topics chosen that an answer sees (its documentation is cut at ANSWER_DOC_MAX)
				List<String> aDSeen = new ArrayList<String>();
				int aChars = 0;
				for(String aS : aD) {
					aChars += aById.containsKey(aS) ? aById.get(aS).text.length()+30 : 0;
					if(aChars <= AssistantPlanner.ANSWER_DOC_MAX) {
						aDSeen.add(aS);
					}
				}
				List<Object> aExp = (List<Object>)aC.get("sections");
				boolean aGOk = hit(aG, aExp, aById), aDOk = hit(aDSeen, aExp, aById);
				aGraphDocs += aGOk ? 1 : 0;
				aDecideDocs += aDOk ? 1 : 0;
				String aLanguage = LANGUAGES.getOrDefault(aLng, "English");
				String aAG = aP.answerText(aReq, aG, aLanguage), aAD = aP.answerText(aReq, aD, aLanguage);
				List<Object> aWords = (List<Object>)aC.get("answer");
				boolean aGA = says(aAG, aWords), aDA = says(aAD, aWords);
				aGraphAns += aGA ? 1 : 0;
				aDecideAns += aDA ? 1 : 0;
				System.out.println(String.format("  %s [%s] %s%s\n     graph:  docs %s answer %s %s\n     decide: docs %s answer %s %s",
						aId, aLng, aReq, aIsHelp ? "" : "  (NOT ROUTED AS HELP: "+(aParts == null ? "-" : aParts.stream().map(p -> p.action).toList())+")",
						aGOk ? "ok" : "MISS", aGA ? "ok" : "MISS", names(aG, aById), aDOk ? "ok" : "MISS", aDA ? "ok" : "MISS", names(aDSeen, aById)));
				System.out.println("     graph answer:  "+(aAG == null ? "" : aAG.replace('\n', ' ')));
				System.out.println("     decide answer: "+(aAD == null ? "" : aAD.replace('\n', ' ')));
				aJ.append(aN > 1 ? ",\n" : "").append("{\"id\": ").append(Assistant.toJson(aId)).append(", \"routed\": ").append(aIsHelp)
						.append(", \"task\": ").append(Assistant.toJson(aTask))
						.append(", \"graphDocs\": ").append(aGOk).append(", \"graphAnswer\": ").append(aGA).append(", \"graphSections\": ").append(Assistant.toJson(names(aG, aById)))
						.append(", \"decideDocs\": ").append(aDOk).append(", \"decideAnswer\": ").append(aDA).append(", \"decideSections\": ").append(Assistant.toJson(names(aDSeen, aById)))
						.append(", \"graphText\": ").append(Assistant.toJson(aAG == null ? "" : aAG))
						.append(", \"decideText\": ").append(Assistant.toJson(aAD == null ? "" : aAD)).append("}");
			}
		}
		finally {
			aA.close();
		}
		aJ.append("\n]}\n");
		Files.writeString(aReport.toPath(), aJ, StandardCharsets.UTF_8);
		System.out.println(String.format("=== %s requests to do written as questions, not taken for help: %d / %d", aModelId, aDoOk, aDo));
		System.out.println(String.format("=== %s help: routed as help %d / %d; documentation with an expected section: graph %d / %d (%d ms a question), "
				+"decisions %d / %d (%d ms); answers saying it: graph %d / %d, decisions %d / %d", aModelId, aRouted, aN, aGraphDocs, aN,
				aN == 0 ? 0 : aGraphMs/aN, aDecideDocs, aN, aN == 0 ? 0 : aDecideMs/aN, aGraphAns, aN, aDecideAns, aN));
		System.out.println("Report: "+aReport);
		System.exit(0);
	}

	/** One of the expected sections ("file.md#start of the anchor"; "file.md#" any of the file) among aIds */
	static boolean hit(List<String> aIds,List<Object> aExp,Map<String,AssistantDocs.Section> aById) {
		for(String aId : aIds) {
			AssistantDocs.Section aS = aById.get(aId);
			if(aS == null) {
				continue;
			}
			String aSlug = aS.heading.toLowerCase().replaceAll("[^a-z0-9 -]", "").replace(' ', '-');
			for(Object aE : aExp) {
				String[] aFA = aE.toString().split("#", -1);
				if(aS.file.equals(aFA[0]) && aSlug.startsWith(aFA[1])) {
					return true;
				}
			}
		}
		return false;
	}

	/** The answer says one of the expected words */
	static boolean says(String aText,List<Object> aWords) {
		if(aText == null) {
			return false;
		}
		for(Object aW : aWords) {
			if(Pattern.compile(aW.toString(), Pattern.DOTALL).matcher(aText).find()) {
				return true;
			}
		}
		return false;
	}

	static String names(List<String> aIds,Map<String,AssistantDocs.Section> aById) {
		List<String> aL = new ArrayList<String>();
		for(String aId : aIds) {
			AssistantDocs.Section aS = aById.get(aId);
			if(aS != null) {
				aL.add(aS.file.replace(".md", "")+": "+aS.heading.substring(0, Math.min(40, aS.heading.length())));
			}
		}
		return String.join(" | ", aL);
	}
}
