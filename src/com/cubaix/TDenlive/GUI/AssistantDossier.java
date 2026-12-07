package com.cubaix.TDenlive.GUI;

import java.util.ArrayList;
import java.util.List;

/**
 * The file of ONE task, filled by the three modules the orchestrator calls in turn (AssistantPlanner.prepare()):
 * the prompt analyzer (the things of the project the task names, where they are, the destination), the documentation
 * analyzer (the sections that explain how), the planner (the steps, in order). The executor gets what they found.
 */
public class AssistantDossier {
	/** The task, as given to the executor */
	public final String task;
	/** FACTS: where the things the task names are (library / time lines), the line named = destination... one per line */
	public final List<String> facts = new ArrayList<String>();
	/** What is missing, found by a module (a value, a name) or by the check of the plan: said to the next module */
	public final List<String> missing = new ArrayList<String>();
	/** The sections read (ids), and their text */
	public final List<String> sections = new ArrayList<String>();
	public String knowledge = null;
	/** The plan: one step per line, "tool key=value ..." */
	public final List<String> plan = new ArrayList<String>();
	/** The modules called, in order (logged) */
	public final List<String> calls = new ArrayList<String>();

	public AssistantDossier(String aTask) {
		task = aTask;
	}

	/** The facts as the executor reads them (empty: ""), one per line */
	public String factsText() {
		return String.join("\n", facts);
	}

	/** The plan as the executor reads it, numbered (empty: "") */
	public String planText() {
		StringBuilder aSB = new StringBuilder();
		for(int i = 0;i < plan.size();i++) {
			aSB.append(i+1).append(". ").append(plan.get(i)).append("\n");
		}
		return aSB.toString().trim();
	}
}
