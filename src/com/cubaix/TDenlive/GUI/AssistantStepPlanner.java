package com.cubaix.TDenlive.GUI;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import com.cubaix.TDenlive.ai.Assistant;

/**
 * Module 3 of the orchestrator, the PLANNER. From the task, the facts of the prompt analyzer, the knowledge of the
 * documentation analyzer and the state of the project, it writes the PLAN: the steps of the tools (the cards of the
 * task), in order, with their values; it does not run them. One step per call of the model under the grammar of the
 * executor (a line STEP <tool> ..., DONE when the plan is complete, ASK when a value is missing), the plan so far
 * given back each time. The code then checks every step against the cards (the required parameters): what is missing
 * goes back to the dossier, so that the orchestrator calls the right module again.
 */
class AssistantStepPlanner {
	final AssistantPlanner p;
	static final int MAX_STEPS = 6;

	AssistantStepPlanner(AssistantPlanner aP) {
		p = aP;
	}

	/** The protocol of the planner (the cards of the task follow) */
	static String system(String aCards,String aLanguage) {
		return "You write the PLAN of ONE task in the video editor 3Denlive: the tool calls that carry it out, in order. You do not run them.\n"
			+"Answer with ONE line and nothing else:\n"
			+"STEP <tool> key=value ...   (the next step of the plan, with the parameters of ONE card below)\n"
			+"DONE   (the plan is complete: it does the whole task)\n"
			+"ASK <what is missing, in "+aLanguage+">   (a value the task does not give and no tool can find)\n"
			+"Rules:\n"
			+"- Only the steps that the task needs, nothing else. A step of the FACTS that is already true is not a step.\n"
			+"- Follow the FACTS: where each thing is now, what the destination is. Follow the KNOWLEDGE for the way.\n"
			+"- A tool whose card says AFTER needs that tool first. Names and values exactly as in the task or the facts.\n"
			+"THE APPLICATION (where things are):\n"+AssistantCards.world()
			+"TOOLS:\n"+aCards;
	}

	/**
	 * Writes the plan of the dossier (replacing the previous one). What is missing (a parameter a card requires, a value
	 * the model asked) is added to aD.missing, as the reasons the orchestrator reads to call another module.
	 */
	void write(AssistantDossier aD,List<AssistantCards.Card> aCards,String aState,String aLanguage) throws Exception {
		aD.plan.clear();
		aD.missing.clear();
		List<String> aTools = AssistantCards.toolsOf(aCards);
		String aSystem = system(AssistantCards.render(aCards), aLanguage);
		List<String> aHeads = List.of("STEP", "DONE", "ASK");
		for(int i = 0;i < MAX_STEPS;i++) {
			StringBuilder aU = new StringBuilder("TASK: ").append(aD.task).append("\n");
			if(!aD.facts.isEmpty()) {
				aU.append("FACTS:\n").append(aD.factsText()).append("\n");
			}
			if(aD.knowledge != null && !aD.knowledge.isBlank()) {
				aU.append("KNOWLEDGE (how the application does it):\n").append(aD.knowledge.trim()).append("\n");
			}
			aU.append("STATE:\n").append(AssistantExecutor.oneLine(aState, AssistantExecutor.STATE_MAX)).append("\n");
			aU.append(aD.plan.isEmpty() ? "PLAN SO FAR: none\n" : "PLAN SO FAR:\n"+aD.planText()+"\n").append("Next line?");
			String aLine = p.brain.exec(aSystem, aU.toString(), null, aTools, aHeads);
			if(aLine == null) {
				throw new Assistant.StoppedException();
			}
			aLine = aLine.trim();
			Assistant.log("PLANNER STEP "+(i+1), aLine);
			if(aLine.startsWith("ASK")) {
				aD.missing.add(AssistantExecutor.text(aLine.substring(3)));
				break;
			}
			if(!aLine.startsWith("STEP ")) {
				break;
			}
			//One step: what follows " -> ", and a DONE / ASK written after it on the same line, is not part of it
			String aOne = aLine.substring(5).split("\\s+(->|=>|→)\\s*")[0].split("\\s{2,}(DONE|ASK|STEP)\\b")[0].replaceAll("\\s+(DONE|ASK)\\b.*$", "").trim();
			Map<String,Object> aStep = AssistantGUI.stepLine(aOne);
			if(aStep == null || !aTools.contains(String.valueOf(aStep.get("do")))) {
				break;
			}
			//The plan lists the TOOLS in order; the values are the executor's, who sees each result (a plan with the values,
			//written without the results, was followed blindly: measured 9 / 19 against 12 / 19 without plan)
			String aDesc = "on".equals(System.getProperty("tde.assistantPlanValues")) ? aOne : String.valueOf(aStep.get("do"));
			if(aD.plan.contains(aDesc)) {
				//The same step again: the plan is complete
				break;
			}
			//Values are checked only when the plan carries them
			List<String> aNo = "on".equals(System.getProperty("tde.assistantPlanValues")) ? AssistantCards.missing(aStep, aCards) : new ArrayList<String>();
			if(!aNo.isEmpty()) {
				aD.missing.add("the step "+aStep.get("do")+" lacks "+String.join(", ", aNo));
			}
			aD.plan.add(aDesc);
		}
		Assistant.log("PLANNER", aD.task+" -> "+aD.plan+(aD.missing.isEmpty() ? "" : " MISSING "+aD.missing));
	}
}
