package com.cubaix.TDenlive.GUI;

import java.io.File;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.cubaix.TDenlive.ai.Assistant;

/**
 * Bench of the EXECUTOR alone (AssistantExecutor) on a simulated application: the real model, its tools given by groups
 * (as the orchestrator would), the results of the steps scripted by the case. It measures the protocol (a valid line at
 * each turn, no report), the choice of the tools, the recovery after a failed step, the questions and the answers.
 * Usage (run_bench.sh): ExecBench <model> exec_cases.json report.json [filter]
 */
@SuppressWarnings("unchecked")
public class ExecBench {
	public static void main(String[] aArgs) throws Exception {
		String aModelId = aArgs[0];
		Map<String,Object> aFile = (Map<String,Object>)AssistantBench.json(aArgs[1]);
		String aFilter = aArgs.length > 3 ? ","+aArgs[3].toLowerCase()+"," : null;
		String aTdeDir = System.getProperty("user.home")+File.separator+"3Denlive";
		Assistant.Choice aChoice = Assistant.choose(aTdeDir, aModelId);
		if(aChoice == null || aChoice.model == null) {
			System.err.println("No model "+aModelId);
			System.exit(1);
		}
		Assistant aA = new Assistant(aTdeDir, aChoice, null);
		AssistantPlanner.Brain aBrain = new AssistantPlanner.Brain() {
			public java.util.LinkedHashMap<String,Double> decide(String aType,String aState,String aQuestion,Object aOptions,String aImage) throws Exception {
				return aA.decide(aType, aState, aQuestion, aOptions, aImage);
			}
			public String chat(String aSystem,List<String[]> aMessages,List<String> aImages,int aMaxTokens,List<String> aSteps) throws Exception {
				return aA.chat(aSystem, aMessages, aImages, aMaxTokens, aSteps);
			}
			public String exec(String aSystem,String aUser,List<String> aImages,List<String> aTools,List<String> aHeads) throws Exception {
				return aA.chatExec(aSystem, aUser, aImages, AssistantExecutor.MAX_TOKENS, aTools, aHeads);
			}
		};
		//The project of the case: its state text (LIBRARY / TIME LINES blocks) read as the application's World
		String[] aCur = {""};
		AssistantPlanner aPlanner = new AssistantPlanner(aBrain, new AssistantPlanner.World() {
			public String projectName() {
				java.util.regex.Matcher aM = java.util.regex.Pattern.compile("(?m)^PROJECT: (.*)$").matcher(aCur[0]);
				return aM.find() && !aM.group(1).startsWith("new") ? aM.group(1).trim() : null;
			}
			public List<AssistantPlanner.Ent> medias() {
				List<AssistantPlanner.Ent> aL = new ArrayList<AssistantPlanner.Ent>();
				java.util.regex.Matcher aM = java.util.regex.Pattern.compile("(?m)^- (.+?) \\((.+)\\)( \\[not on the time lines\\])?$").matcher(aCur[0]);
				while(aM.find()) {
					AssistantPlanner.Ent aE = new AssistantPlanner.Ent(aM.group(1));
					aE.kind = aM.group(2);
					aE.used = aM.group(3) == null;
					aL.add(aE);
				}
				return aL;
			}
			public List<AssistantPlanner.Ent> clips() {
				List<AssistantPlanner.Ent> aL = new ArrayList<AssistantPlanner.Ent>();
				java.util.regex.Matcher aLine = java.util.regex.Pattern.compile("(?m)^([VA]\\d+):(.*)$").matcher(aCur[0]);
				while(aLine.find()) {
					java.util.regex.Matcher aM = java.util.regex.Pattern.compile("(.+?) \\((.*?), ([\\d.]+)-([\\d.]+) s(?:, ([^;]*?))?\\);\\s*").matcher(aLine.group(2).trim()+" ");
					while(aM.find()) {
						AssistantPlanner.Ent aE = new AssistantPlanner.Ent(aM.group(1).trim());
						aE.kind = aM.group(2);
						aE.line = aLine.group(1);
						aE.audio = aE.line.startsWith("A");
						aE.index = Integer.parseInt(aE.line.substring(1))-1;
						aE.start = Double.parseDouble(aM.group(3));
						aE.end = Double.parseDouble(aM.group(4));
						aE.extra = aM.group(5) == null ? "" : aM.group(5);
						aL.add(aE);
					}
				}
				return aL;
			}
			public List<AssistantPlanner.Ent> lines() {
				List<AssistantPlanner.Ent> aL = new ArrayList<AssistantPlanner.Ent>();
				java.util.regex.Matcher aM = java.util.regex.Pattern.compile("(?m)^([VA]\\d+):").matcher(aCur[0]);
				while(aM.find()) {
					AssistantPlanner.Ent aE = new AssistantPlanner.Ent(aM.group(1));
					aE.audio = aE.name.startsWith("A");
					aE.index = Integer.parseInt(aE.name.substring(1))-1;
					aL.add(0, aE);
				}
				return aL;
			}
			public java.util.LinkedHashMap<String,String> projects() { return new java.util.LinkedHashMap<String,String>(); }
			public boolean isPlace(String aPath) { return aPath.startsWith("Demos/"); }
		});
		int aN = 0, aOk = 0;
		long aT0 = System.currentTimeMillis();
		int aTurns = 0;
		try {
			for(Object aCO : (List<Object>)aFile.get("cases")) {
				Map<String,Object> aC = (Map<String,Object>)aCO;
				String aId = (String)aC.get("id");
				if(aFilter != null && !aFilter.contains(","+aId.toLowerCase()+",")) {
					continue;
				}
				aCur[0] = (String)aC.get("state");
				List<String> aGroups = new ArrayList<String>();
				for(Object aG : (List<Object>)aC.get("groups")) {
					aGroups.add(aG.toString());
				}
				List<AssistantCards.Card> aCards = AssistantCards.cardsOf(aGroups);
				List<Map<String,Object>> aScript = (List<Map<String,Object>>)(Object)(aC.get("script") == null ? List.of() : aC.get("script"));
				List<String> aCalled = new ArrayList<String>();
				AssistantExecutor.Env aEnv = new AssistantExecutor.Env() {
					final Map<Object,Integer> used = new LinkedHashMap<Object,Integer>();
					public String state() {
						return (String)aC.get("state");
					}
					public String controls() {
						return null;
					}
					public String run(Map<String,Object> aStep) throws Exception {
						String aTool = String.valueOf(aStep.get("do"));
						String aFull = aTool+" "+aStep.toString().toLowerCase();
						aCalled.add(aFull);
						for(Map<String,Object> aR : aScript) {
							if(!aTool.equals(aR.get("tool"))) {
								continue;
							}
							String aMatch = (String)aR.get("match");
							if(aMatch != null && !aFull.contains(aMatch.toLowerCase())) {
								continue;
							}
							if(aR.get("fail") != null) {
								throw new AssistantExecutor.StepFailed((String)aR.get("fail"));
							}
							return (String)aR.get("result");
						}
						return "done";
					}
					public List<String> takeImages() {
						return new ArrayList<String>();
					}
					public boolean stopped() {
						return false;
					}
					public String language() {
						return "French";
					}
				};
				long aS0 = System.currentTimeMillis();
				//As the orchestrator runs it: the missing detail, the executor, the control, a second attempt
				boolean aReadOnly = aGroups.stream().allMatch(x -> x.equals("files") || x.equals("look"));
				//The steps done before for the task (the code's: not done again)
				Map<Map<String,Object>,String> aPrior = new LinkedHashMap<Map<String,Object>,String>();
				if(aC.get("prior") != null) {
					for(Object aPO : (List<Object>)aC.get("prior")) {
						Map<String,Object> aPm = (Map<String,Object>)aPO;
						aPrior.put(AssistantGUI.stepLine((String)aPm.get("step")), (String)aPm.get("result"));
					}
				}
				AssistantPlanner.Outcome aR = aPlanner.controlled((String)aC.get("task"), aCards, aReadOnly, Boolean.TRUE.equals(aC.get("other")), false, null, aPrior, aEnv);
				aTurns += aR.attempts;
				Map<String,Object> aExp = (Map<String,Object>)aC.get("expect");
				StringBuilder aSeq = new StringBuilder();
				for(String aCall : aCalled) {
					aSeq.append(aSeq.length() > 0 ? " " : "").append(aCall.split("\\s+")[0]);
				}
				String aEnd = aR.question != null ? "ASK" : aR.answer != null ? "ANSWER" : aR.done ? "DONE" : "FAIL";
				//The expected end may be several ("ASK|DONE": both are reasonable)
				boolean aPass = java.util.Arrays.asList(((String)aExp.get("end")).split("\\|")).contains(aEnd);
				if(aPass && aExp.get("pattern") != null) {
					aPass = aSeq.toString().matches((String)aExp.get("pattern"));
				}
				List<String> aMiss = new ArrayList<String>();
				if(aPass && aExp.get("args") != null) {
					for(Object aAO : (List<Object>)aExp.get("args")) {
						Map<String,Object> aArg = (Map<String,Object>)aAO;
						boolean aFound = false;
						for(String aCall : aCalled) {
							aFound |= aCall.startsWith((String)aArg.get("tool")+" ") && aCall.contains(((String)aArg.get("contains")).toLowerCase());
						}
						if(!aFound) {
							aPass = false;
							aMiss.add(aArg.get("tool")+" "+aArg.get("contains"));
						}
					}
				}
				aN++;
				aOk += aPass ? 1 : 0;
				System.out.println((aPass ? "  ok " : "  XX ")+aId+" "+aC.get("task")+String.format(" (%.1f s, %d attempt(s))", (System.currentTimeMillis()-aS0)/1000.0, aR.attempts));
				if(!aPass) {
					System.out.println("       expected: end "+aExp.get("end")+(aExp.get("pattern") != null ? ", tools /"+aExp.get("pattern")+"/" : "")+(aMiss.isEmpty() ? "" : ", missing "+aMiss));
					System.out.println("       got:      end "+aEnd+(aR.question != null ? " ("+aR.question+")" : aR.answer != null ? " ("+aR.answer+")" : aR.reasonKey != null ? " ("+aR.reasonKey+" "+aR.reasonText+")" : "")+", tools "+aSeq);
					for(String aCall : aCalled) {
						System.out.println("                 "+aCall);
					}
				}
			}
		}
		finally {
			aA.close();
		}
		System.out.println(String.format("=== %s executor: %d / %d cases right; %.1f s a case, %.1f attempts a case",
				aModelId, aOk, aN, aN == 0 ? 0 : (System.currentTimeMillis()-aT0)/1000.0/aN, aN == 0 ? 0 : (double)aTurns/aN));
		System.exit(0);
	}
}
