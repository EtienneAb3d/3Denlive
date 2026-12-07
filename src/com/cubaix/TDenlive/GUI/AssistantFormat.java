package com.cubaix.TDenlive.GUI;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The formats of the data the model reads, chosen to cost few tokens (measured with the tokenizer of Qwen3-VL, the
 * listing of the controls of the window of the medias + the main window, 11964 characters):
 * <ul>
 * <li>the controls of the windows as TSV (one row per control, tabs between the columns, the columns named once in a header
 * line): 3411 tokens as the lines `c1 button "" icon=x key=K help="..."`, 2684 as TSV, 1654 as TSV without the help of the
 * controls that have a key and with the icon and text duplicates of one button merged (a JSON object per control: 3691);</li>
 * <li>the XML of a project / of a media as `name{ key=value key=value }` (2542 tokens for a 5 KB project, 1419 compact).</li>
 * </ul>
 * Pure functions on text (no SWT): measured and tested by the benches.
 */
public final class AssistantFormat {
	private AssistantFormat() {}

	/** Columns of the listing of the controls */
	public static final String CONTROLS_HEADER = "id\tkind\ttext\tkey\tstate\thelp   (key: click key=...; combo state: selected [items])";

	//The help of a control of the main window, cut (when another window is open they are rarely used)
	static final int MAIN_HELP_MAX = 40;

	static final Pattern LINE = Pattern.compile("^([cw]\\d+) (\\w+)(?: \"([^\"]*)\")?(.*)$");
	static final Pattern ATTR = Pattern.compile(" (\\w+)=(\"[^\"]*\"|\\[[^\\]]*\\]|\\S+)| (disabled|readonly)");

	/** A control of the listing */
	static final class Row {
		String id, kind, text = "", key = "", icon = "", help = "", en = "", label = "", value = null, selected = null, items = null;
		String min = null, max = null, checked = null, flags = "";
	}

	static String unquote(String aS) {
		return aS.length() >= 2 && aS.startsWith("\"") && aS.endsWith("\"") ? aS.substring(1, aS.length()-1) : aS;
	}

	static Row parse(String aLine) {
		Matcher aM = LINE.matcher(aLine);
		if(!aM.matches()) {
			return null;
		}
		Row aR = new Row();
		aR.id = aM.group(1);
		aR.kind = aM.group(2);
		aR.text = aM.group(3) == null ? "" : aM.group(3);
		Matcher aA = ATTR.matcher(aM.group(4));
		while(aA.find()) {
			if(aA.group(3) != null) {
				aR.flags += (aR.flags.isEmpty() ? "" : " ")+aA.group(3);
				continue;
			}
			String aV = unquote(aA.group(2));
			switch(aA.group(1)) {
			case "icon": aR.icon = aV; break;
			case "key": aR.key = aV; break;
			case "help": aR.help = aV; break;
			case "en": aR.en = aV; break;
			case "label": aR.label = aV; break;
			case "value": aR.value = aV; break;
			case "selected": aR.selected = aV; break;
			case "items": aR.items = aV; break;
			case "min": aR.min = aV; break;
			case "max": aR.max = aV; break;
			case "checked": aR.checked = aV; break;
			default: break;
			}
		}
		return aR;
	}

	/** The items of `["a", "b"]` as a|b */
	static String itemsOf(String aItems) {
		if(aItems == null) {
			return "";
		}
		String aT = aItems.trim();
		if(aT.startsWith("[") && aT.endsWith("]")) {
			aT = aT.substring(1, aT.length()-1);
		}
		List<String> aL = new ArrayList<String>();
		Matcher aM = Pattern.compile("\"([^\"]*)\"|(…)").matcher(aT);
		while(aM.find()) {
			aL.add(aM.group(1) != null ? aM.group(1) : "…");
		}
		return String.join("|", aL);
	}

	static String row(Row aR,boolean aMain) {
		StringBuilder aState = new StringBuilder();
		if(aR.checked != null) {
			aState.append("true".equals(aR.checked) ? "on" : "off");
		}
		if(aR.value != null) {
			aState.append(aState.length() > 0 ? " " : "").append(aR.value);
			if(aR.min != null && aR.max != null) {
				aState.append(" [").append(aR.min).append("..").append(aR.max).append("]");
			}
		}
		if(aR.selected != null) {
			aState.append(aState.length() > 0 ? " " : "").append(aR.selected);
		}
		if(aR.items != null) {
			aState.append(aState.length() > 0 ? " " : "").append("[").append(itemsOf(aR.items)).append("]");
		}
		if(!aR.flags.isEmpty()) {
			aState.append(aState.length() > 0 ? " " : "").append(aR.flags);
		}
		//The help in English when the interface is not (the model reads English best)
		String aHelp = !aR.en.isEmpty() ? aR.en : aR.help;
		String aText = !aR.text.isEmpty() ? aR.text : aR.label;
		if(aHelp.equalsIgnoreCase(aText)) {
			aHelp = "";
		}
		//Main window (listed after the open ones): the key is the handle of a button (click key=...), its help is not needed
		if(aMain && !aR.key.isEmpty()) {
			aHelp = "";
		}
		else if(aMain && aHelp.length() > MAIN_HELP_MAX) {
			aHelp = aHelp.substring(0, MAIN_HELP_MAX-1)+"…";
		}
		String aKey = !aR.key.isEmpty() ? aR.key : aR.icon;
		String aOut = String.join("\t", aR.id, aR.kind, aText, aKey, aState.toString(), aHelp);
		//Empty columns at the end are not written
		int aEnd = aOut.length();
		while(aEnd > 0 && aOut.charAt(aEnd-1) == '\t') {
			aEnd--;
		}
		return aOut.substring(0, aEnd);
	}

	/**
	 * The listing of the controls of the driver (AssistantDriver.snapshot()) as TSV. A control that is the icon of a button
	 * whose text follows (same help key and help: the two labels of one button) is listed once.
	 */
	public static String controls(String aListing) {
		if(aListing == null || aListing.isBlank()) {
			return aListing;
		}
		String[] aLines = aListing.split("\n");
		StringBuilder aSB = new StringBuilder(CONTROLS_HEADER).append("\n");
		boolean aMain = false;
		for(int i = 0;i < aLines.length;i++) {
			String aL = aLines[i];
			if(aL.startsWith("# Window")) {
				aMain = aL.contains("(main window)");
				aSB.append(aL.replace("# Window ", "# ")).append("\n");
				continue;
			}
			Row aR = parse(aL);
			if(aR == null) {
				if(aL.startsWith("   text \"") && aL.endsWith("\"")) {
					aSB.append("\tlabel\t").append(aL.substring(9, aL.length()-1)).append("\n");
				}
				else if(!aL.isBlank() && !(aMain && aL.startsWith("    "))) {
					//(the items of the trees and tables of the main window, the library of the processors: 70 lines, not listed)
					aSB.append(aL).append("\n");
				}
				continue;
			}
			if(i+1 < aLines.length) {
				Row aNext = parse(aLines[i+1]);
				if(aNext != null && !aR.key.isEmpty() && aR.key.equals(aNext.key) && aR.help.equals(aNext.help)
						&& (aR.text.isEmpty() || aNext.text.isEmpty()) && aR.kind.equals(aNext.kind)) {
					//The second one is listed: with the text when the first one has none, else the first (it has the text)
					if(aR.text.isEmpty()) {
						continue;
					}
					aSB.append(row(aR, aMain)).append("\n");
					i++;
					continue;
				}
			}
			aSB.append(row(aR, aMain)).append("\n");
		}
		return aSB.toString().trim();
	}

	/** aText cut to at most aMax characters, at the end of a line */
	public static String cutLines(String aText,int aMax) {
		if(aText == null || aText.length() <= aMax) {
			return aText;
		}
		int aEnd = aText.lastIndexOf('\n', aMax);
		return aText.substring(0, aEnd > aMax/2 ? aEnd : aMax)+"\n…";
	}

	/**
	 * The XML of the project (a media, a clip) as `name{ key=value ... }`: the closing tags and the angle brackets cost
	 * about half of the tokens of the file
	 */
	public static String xml(String aXml) {
		if(aXml == null) {
			return null;
		}
		String aT = aXml;
		//Leaves: <key>value</key> -> key=value (an empty one is dropped)
		Matcher aM = Pattern.compile("<(\\w+)>([^<]*)</\\1>").matcher(aT);
		StringBuilder aSB = new StringBuilder();
		while(aM.find()) {
			String aV = aM.group(2).trim();
			aM.appendReplacement(aSB, Matcher.quoteReplacement(aV.isEmpty() ? "" : aM.group(1)+"="+aV+" "));
		}
		aM.appendTail(aSB);
		aT = aSB.toString();
		//One space between the leaves (the file has a line per tag), a line per element
		aT = aT.replaceAll("\\s+", " ");
		aT = aT.replaceAll("<(\\w+)>", "\n$1{ ").replaceAll("</\\w+>", " }\n");
		aT = aT.replaceAll("[ \\t]+", " ").replaceAll("( ?\\n ?)+", "\n");
		return aT.trim();
	}
}
