package com.cubaix.TDenlive.GUI;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import com.cubaix.TDenlive.ai.Assistant;

/**
 * Module 2 of the orchestrator, the DOCUMENTATION ANALYZER. It goes down the hierarchy of distrib/Assistant/ by closed
 * decisions, from the most general to the most specific, as a person looks something up: the topic of README.md the
 * task is about, in it the section that explains it, then the next ones while the task needs more, then, among the
 * sections the ones read point to, the one still needed. It knows what the prompt analyzer found (facts) and what is
 * still missing, so that it can be called again for it: it then reads other sections.
 */
class AssistantDocAnalyzer {
	final AssistantPlanner p;
	static final int SECTIONS = 3;
	static final int SECTION_MAX = 1600;
	static final int TOTAL_MAX = 3800;
	static final Pattern SECTION_REF = Pattern.compile("\\(section (S\\d+)\\)");

	AssistantDocAnalyzer(AssistantPlanner aP) {
		p = aP;
	}

	/** Reads the sections the task needs and adds them (the ones already read are not read again). Nothing needed: no change. */
	void consult(AssistantDossier aD) throws Exception {
		//Off by default for the executor (measured, 4B 4 bits, 19 cases: 12 with the sections, 13 without, 3.4 s more a case: the
		//cards and the facts are enough for it; more text distracted it); -Dtde.assistantKnowledge=on reads them
		if(!"on".equals(System.getProperty("tde.assistantKnowledge"))) {
			return;
		}
		List<AssistantDocs.Section> aAll = AssistantDocs.sections();
		List<AssistantDocs.Topic> aTopics = AssistantDocs.topics(aAll);
		if(aTopics.isEmpty()) {
			return;
		}
		Map<String,AssistantDocs.Section> aById = new LinkedHashMap<String,AssistantDocs.Section>();
		for(AssistantDocs.Section aS : aAll) {
			aById.put(aS.id, aS);
		}
		String aState = "Task: "+aD.task+(aD.facts.isEmpty() ? "" : "\nFacts:\n"+aD.factsText())
			+(aD.missing.isEmpty() ? "" : "\nMissing: "+String.join("; ", aD.missing));
		//1) the topic
		LinkedHashMap<String,String> aOpts = new LinkedHashMap<String,String>();
		for(AssistantDocs.Topic aT : aTopics) {
			aOpts.put(aT.id, aT.name.replaceAll("\\*", ""));
		}
		String aTopicId = p.best(aState, "Which kind of thing is the task about?", aOpts);
		AssistantDocs.Topic aTopic = aTopics.stream().filter(t -> t.id.equals(aTopicId)).findFirst().orElse(null);
		if(aTopic == null) {
			return;
		}
		//2) the sections of the topic not read yet: the one that explains it, then the next ones while they are needed
		LinkedHashMap<String,String> aSecs = new LinkedHashMap<String,String>();
		for(String aId : aTopic.sections) {
			AssistantDocs.Section aS = aById.get(aId);
			if(aS != null && !"Introduction".equals(aS.heading) && !aD.sections.contains(aId)) {
				aSecs.put(aId, aS.heading);
			}
		}
		List<String> aNew = new ArrayList<String>();
		while(!aSecs.isEmpty() && aNew.size() < SECTIONS) {
			if(!aNew.isEmpty() || !aD.sections.isEmpty()) {
				String aS2 = aState+"\nExplanations already read: "+headings(aD.sections, aNew, aById);
				Map<String,Double> aY = p.brain.decide("noul", aS2, "Does the task still need an explanation of another part of that topic?", null, null);
				Map<String,Double> aN = p.brain.decide("noul", aS2, "Are the explanations already read enough for the task?", null, null);
				if(aY == null || aN == null || (aY.get("1")+1-aN.get("1"))/2 < 0.5) {
					break;
				}
			}
			String aId = p.best(aState, "Which explanation does the task need?", aSecs);
			aNew.add(aId);
			aSecs.remove(aId);
		}
		//3) the sections the ones read point to: one more, or none
		LinkedHashMap<String,String> aLinked = new LinkedHashMap<String,String>();
		List<String> aReadNow = new ArrayList<String>(aD.sections);
		aReadNow.addAll(aNew);
		for(String aId : aNew) {
			Matcher aM = SECTION_REF.matcher(aById.get(aId).text);
			while(aM.find()) {
				AssistantDocs.Section aT = aById.get(aM.group(1));
				if(aT != null && !aReadNow.contains(aT.id) && !"Introduction".equals(aT.heading)) {
					aLinked.putIfAbsent(aT.id, aT.title+" > "+aT.heading);
				}
			}
		}
		if(!aLinked.isEmpty()) {
			LinkedHashMap<String,String> aL = new LinkedHashMap<String,String>(aLinked);
			aL.put("NONE", "none: what was read is enough");
			String aId = p.best(aState+"\nExplanations already read: "+headings(aD.sections, aNew, aById), "Which linked explanation does the task still need?", aL);
			if(!"NONE".equals(aId)) {
				aNew.add(aId);
			}
		}
		aD.sections.addAll(aNew);
		StringBuilder aOut = new StringBuilder();
		for(String aId : aD.sections) {
			AssistantDocs.Section aS = aById.get(aId);
			String aT = aS.text.replaceAll("\\(section S\\d+\\)", "").replaceAll("\\(General part of this file[^)]*\\)", "").trim();
			if(aT.length() > SECTION_MAX) {
				aT = aT.substring(0, SECTION_MAX)+"…";
			}
			if(aOut.length()+aT.length() > TOTAL_MAX) {
				break;
			}
			aOut.append(aT).append("\n");
		}
		aD.knowledge = aOut.length() == 0 ? null : aOut.toString();
		Assistant.log("DOCUMENTATION ANALYZER", aD.task+" -> topic "+aTopic.name.replaceAll("\\*", "")+"; sections "+headings(aD.sections, List.of(), aById)+" ("+aOut.length()+" characters)");
	}

	static String headings(List<String> aIds,List<String> aMore,Map<String,AssistantDocs.Section> aById) {
		StringBuilder aSB = new StringBuilder();
		List<String> aAll = new ArrayList<String>(aIds);
		aAll.addAll(aMore);
		for(String aId : aAll) {
			aSB.append(aSB.length() > 0 ? "; " : "").append(aById.get(aId).heading);
		}
		return aSB.toString();
	}
}
