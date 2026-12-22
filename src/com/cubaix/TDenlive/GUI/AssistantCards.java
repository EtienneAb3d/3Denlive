package com.cubaix.TDenlive.GUI;

import java.io.File;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The tool cards of the executor (distrib/Assistant/tool-cards.md, editable): for each tool its groups, the one line
 * the executor reads (tool, parameters, what it does, an example), what usually comes after, and whether it needs the
 * controls of the windows or a screenshot. The orchestrator (AssistantPlanner) chooses the groups of a task; the
 * executor gets the cards of those groups only, and its grammar only allows their tools.
 */
public class AssistantCards {
	public static final String FILE = "tool-cards.md";

	/** A card */
	public static class Card {
		public String id;
		public String tool;
		public String line = "";
		public String after = null;
		//What the tool does by itself, in order (windows it opens and closes, questions it answers, what is left open): the
		//executor does not repeat it (Done of the import window, the OK of a message) and knows what to wait for
		public String flow = null;
		//A conditional continuation: the two states of what the task asks, and the step that follows in the first
		public String then = null;
		public String when = null;
		public String only = null;
		//Other names the application accepts for a parameter: alias -> parameter (select_clip takes clip= as name=)
		public final Map<String,String> aliases = new LinkedHashMap<String,String>();
		public final Set<String> groups = new LinkedHashSet<String>();
		public boolean controls = false;
		public boolean see = false;
	}

	//The file read, kept while it does not change
	static volatile long loadedStamp = -1;
	static volatile long loadedSize = -1;
	static LinkedHashMap<String,String> groups = new LinkedHashMap<String,String>();
	static List<Card> cards = new ArrayList<Card>();
	//How the application is organized (section "The application" of the file): read by every executor turn
	static String world = "";
	static final String WORLD_TITLE = "The application";

	static synchronized void load() {
		File aF = new File(AssistantDocs.dir(), FILE);
		if(aF.isFile() && aF.lastModified() == loadedStamp && aF.length() == loadedSize) {
			return;
		}
		LinkedHashMap<String,String> aGroups = new LinkedHashMap<String,String>();
		List<Card> aCards = new ArrayList<Card>();
		StringBuilder aWorld = new StringBuilder();
		String aText = AssistantDocs.read(FILE);
		if(aText != null) {
			Card aCur = null;
			boolean aInGroups = false, aInWorld = false;
			for(String aL : aText.split("\n")) {
				if(aL.startsWith("## ")) {
					String aId = aL.substring(3).trim();
					aInGroups = aId.equalsIgnoreCase("Groups");
					aInWorld = aId.equalsIgnoreCase(WORLD_TITLE);
					aCur = null;
					if(!aInGroups && !aInWorld) {
						aCur = new Card();
						aCur.id = aId;
						aCur.tool = aId;
						aCards.add(aCur);
					}
					continue;
				}
				if(aInWorld) {
					if(aL.startsWith("- ")) {
						aWorld.append(aL).append("\n");
					}
					continue;
				}
				if(!aL.startsWith("- ") || aL.indexOf(':') < 0) {
					continue;
				}
				String aKey = aL.substring(2, aL.indexOf(':')).trim();
				String aValue = aL.substring(aL.indexOf(':')+1).trim();
				if(aInGroups) {
					aGroups.put(aKey, aValue);
				}
				else if(aCur != null) {
					switch(aKey) {
					case "group":
						for(String aG : aValue.split(",")) {
							if(!aG.trim().isEmpty()) {
								aCur.groups.add(aG.trim());
							}
						}
						break;
					case "tool": aCur.tool = aValue; break;
					case "card": aCur.line = aValue; break;
					case "after": aCur.after = aValue; break;
					case "flow": aCur.flow = aValue; break;
					case "then": aCur.then = aValue; break;
					case "when": aCur.when = aValue; break;
					case "only": aCur.only = aValue; break;
					case "alias":
						for(String aA : aValue.split(",")) {
							String[] aKV = aA.trim().split("=");
							if(aKV.length == 2) {
								aCur.aliases.put(aKV[0].trim(), aKV[1].trim());
							}
						}
						break;
					case "controls": aCur.controls = aValue.equalsIgnoreCase("yes"); break;
					case "see": aCur.see = aValue.equalsIgnoreCase("yes"); break;
					default: break;
					}
				}
			}
		}
		groups = aGroups;
		cards = aCards;
		world = aWorld.toString();
		loadedStamp = aF.lastModified();
		loadedSize = aF.length();
	}

	/** How the application is organized (library, time lines, clips, lines): the first part of what the executor reads */
	public static synchronized String world() {
		load();
		return world;
	}

	/** The groups: id -> what they hold (for the choice of the orchestrator) */
	public static synchronized LinkedHashMap<String,String> groups() {
		load();
		return new LinkedHashMap<String,String>(groups);
	}

	/** The cards of the groups aGroups (a card once, in the order of the file) */
	public static synchronized List<Card> cardsOf(Collection<String> aGroups) {
		load();
		List<Card> aL = new ArrayList<Card>();
		for(Card aC : cards) {
			for(String aG : aGroups) {
				if(aC.groups.contains(aG)) {
					aL.add(aC);
					break;
				}
			}
		}
		return aL;
	}

	/** The tools of the cards, once each, in their order */
	public static List<String> toolsOf(List<Card> aCards) {
		Set<String> aS = new LinkedHashSet<String>();
		for(Card aC : aCards) {
			aS.add(aC.tool);
		}
		return new ArrayList<String>(aS);
	}

	/** The cards as the executor reads them: one line each, what comes after added */
	public static String render(List<Card> aCards) {
		StringBuilder aSB = new StringBuilder();
		for(Card aC : aCards) {
			aSB.append("- ").append(aC.line);
			if(aC.after != null && !aC.after.isEmpty()) {
				aSB.append(" Next: ").append(aC.after);
			}
			if(aC.flow != null && !aC.flow.isEmpty()) {
				aSB.append(" Flow: ").append(aC.flow);
			}
			aSB.append("\n");
		}
		return aSB.toString();
	}

	/**
	 * The parameters a tool always needs (<placeholder> values in the first part of its cards, in all of them): a step
	 * without one is refused by the executor, which then knows a value is missing. Cards with alternatives ("or") count
	 * for none.
	 */
	public static List<String> required(String aTool,List<Card> aCards) {
		List<String> aReq = null;
		for(Card aC : aCards) {
			if(!aC.tool.equals(aTool)) {
				continue;
			}
			String aHead = aC.line.contains(" — ") ? aC.line.substring(0, aC.line.indexOf(" — ")) : aC.line;
			List<String> aThis = new ArrayList<String>();
			if(!aHead.contains(" or ")) {
				java.util.regex.Matcher aM = java.util.regex.Pattern.compile("(\\w+)=<[^>]+>").matcher(aHead);
				while(aM.find()) {
					aThis.add(aM.group(1));
				}
			}
			if(aReq == null) {
				aReq = aThis;
			}
			else {
				aReq.retainAll(aThis);
			}
		}
		return aReq == null ? new ArrayList<String>() : aReq;
	}

	/** The required parameters a step lacks (an alias of a parameter counts for it), empty when none */
	public static List<String> missing(Map<String,Object> aStep,List<Card> aCards) {
		String aTool = String.valueOf(aStep.get("do"));
		Map<String,String> aAliases = new LinkedHashMap<String,String>();
		for(Card aC : aCards) {
			if(aC.tool.equals(aTool)) {
				aAliases.putAll(aC.aliases);
			}
		}
		List<String> aNo = new ArrayList<String>();
		for(String aReq : required(aTool, aCards)) {
			Object aV = aStep.get(aReq);
			for(Map.Entry<String,String> aE : aAliases.entrySet()) {
				if((aV == null || String.valueOf(aV).trim().isEmpty()) && aE.getValue().equals(aReq)) {
					aV = aStep.get(aE.getKey());
				}
			}
			if(aV == null || String.valueOf(aV).trim().isEmpty()) {
				aNo.add(aReq);
			}
		}
		//The example of a card copied as a value ("add_media path=<file of the left eye> right=<file of the right eye>": the 2B
		//on d08 of the real benches of 2.0.173, the file chooser opened and left open): not a value
		for(Map.Entry<String,Object> aE : aStep.entrySet()) {
			if(!"do".equals(aE.getKey()) && aE.getValue() instanceof String && ((String)aE.getValue()).matches("(?s).*<[^<>=]+>.*") && !aNo.contains(aE.getKey())) {
				aNo.add(aE.getKey()+" (\""+aE.getValue()+"\" is the example of the card, not a value)");
			}
		}
		return aNo;
	}

	/** One of the cards needs the controls of the windows (the executor clicks and types) */
	public static boolean needsControls(List<Card> aCards) {
		return aCards.stream().anyMatch(c -> c.controls);
	}

	/** One of the cards asks for a screenshot of the window with each turn */
	public static boolean needsImage(List<Card> aCards) {
		return aCards.stream().anyMatch(c -> c.see);
	}

	/** The tools of the application that the cards of the file do not describe (the bench checks them) */
	public static Map<String,Boolean> coverage(Collection<String> aTools) {
		load();
		Set<String> aHave = new LinkedHashSet<String>();
		for(Card aC : cards) {
			aHave.add(aC.tool);
		}
		LinkedHashMap<String,Boolean> aM = new LinkedHashMap<String,Boolean>();
		for(String aT : aTools) {
			aM.put(aT, aHave.contains(aT));
		}
		return aM;
	}
}
