package com.cubaix.TDenlive.GUI;

import java.io.File;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The application as a Python API for the AI assistant (distrib/Assistant/api.py, editable): the documentation the
 * coder (AssistantCoder) writes its code against, from the parts of the interface (# ==== part: title ====) down to the
 * functions, the objects and their methods, and the explanation of each parameter (their docstrings). Read again when
 * the file changes.
 * - listing(): every signature, with the first sentence of its docstring (in every prompt of the coder);
 * - partText(): the whole text of a part (its docstrings: the documentation of the parts a task needs);
 * - params(): the parameters of a function or a method in their order (the calls of a code read by AssistantCoder);
 * - names(): the names a code may call (CodeGrammar of assistant_chat.py).
 */
class AssistantApi {
	static final String FILE = "api.py";

	/** A function of a part, or a method of a class */
	static class Fn {
		String part;
		//null: a function; else the class of the method
		String cls;
		String name;
		//The def line, without "self, " and the colon
		String def;
		String doc = "";
		//The parameters: name, default value (null: required), type ("" when none)
		final List<String[]> params = new ArrayList<String[]>();

		String key() {
			return cls == null ? name : cls+"."+name;
		}

		/** The first sentence of the docstring */
		String summary() {
			String aD = doc.replaceAll("\\s+", " ").trim();
			Matcher aM = Pattern.compile("^(.+?[.!?])(\\s|$)").matcher(aD);
			return aM.find() ? aM.group(1) : aD;
		}
	}

	static class Cls {
		String part;
		String name;
		String doc = "";
		final List<String> attrs = new ArrayList<String>();
		final List<Fn> methods = new ArrayList<Fn>();
	}

	static class Part {
		String id;
		String title;
		final List<Fn> fns = new ArrayList<Fn>();
		final List<Cls> classes = new ArrayList<Cls>();
		final List<String> aliases = new ArrayList<String>();
		final StringBuilder text = new StringBuilder();
	}

	final List<Part> parts = new ArrayList<Part>();
	final Map<String,Fn> fns = new LinkedHashMap<String,Fn>();
	final Map<String,Cls> classes = new LinkedHashMap<String,Cls>();

	static AssistantApi loaded = null;
	static long loadedStamp = -1, loadedSize = -1;

	/** The API of distrib/Assistant/api.py (read again when it changes); null when missing */
	static synchronized AssistantApi get() {
		File aF = new File(AssistantDocs.dir(), FILE);
		if(!aF.isFile()) {
			return null;
		}
		if(loaded != null && aF.lastModified() == loadedStamp && aF.length() == loadedSize) {
			return loaded;
		}
		String aT = AssistantDocs.read(FILE);
		if(aT == null) {
			return null;
		}
		loaded = parse(aT);
		loadedStamp = aF.lastModified();
		loadedSize = aF.length();
		return loaded;
	}

	static final Pattern PART = Pattern.compile("^# ==== ([A-Za-z0-9_]+): (.*?) ====\\s*$");
	static final Pattern DEF = Pattern.compile("^(\\s*)def ([A-Za-z_][A-Za-z0-9_]*)\\((.*)\\)\\s*(->\\s*[^:]+)?:\\s*$");
	static final Pattern CLASS = Pattern.compile("^class ([A-Za-z_][A-Za-z0-9_]*)\\s*:\\s*$");
	static final Pattern ATTR = Pattern.compile("^    ([a-z_][A-Za-z0-9_]*)\\s*:\\s*[A-Za-z][A-Za-z0-9_\\[\\], ]*(\\s+#.*)?$");
	static final Pattern ALIAS = Pattern.compile("^([A-Z][A-Za-z0-9_]*)\\s*=\\s*Literal\\[");

	static AssistantApi parse(String aText) {
		AssistantApi aA = new AssistantApi();
		String[] aLines = aText.replace("\r", "").split("\n");
		Part aPart = null;
		Cls aCls = null;
		for(int i = 0;i < aLines.length;i++) {
			String aL = aLines[i];
			Matcher aM = PART.matcher(aL);
			if(aM.matches()) {
				aPart = new Part();
				aPart.id = aM.group(1);
				aPart.title = aM.group(2).trim();
				aA.parts.add(aPart);
				aCls = null;
				continue;
			}
			if(aPart == null) {
				continue;
			}
			aPart.text.append(aL).append("\n");
			aM = CLASS.matcher(aL);
			if(aM.matches()) {
				aCls = new Cls();
				aCls.part = aPart.id;
				aCls.name = aM.group(1);
				int[] aNext = new int[] {i+1};
				aCls.doc = docAt(aLines, aNext, aPart);
				i = aNext[0]-1;
				aPart.classes.add(aCls);
				aA.classes.put(aCls.name, aCls);
				continue;
			}
			aM = DEF.matcher(aL);
			if(aM.matches()) {
				boolean aMethod = !aM.group(1).isEmpty();
				if(!aMethod) {
					aCls = null;
				}
				Fn aF = new Fn();
				aF.part = aPart.id;
				aF.cls = aMethod && aCls != null ? aCls.name : null;
				aF.name = aM.group(2);
				String aArgs = aM.group(3).replaceFirst("^self\\s*,?\\s*", "");
				aF.def = "def "+aF.name+"("+aArgs+")"+(aM.group(4) == null ? "" : " "+aM.group(4).trim());
				for(String aP : splitArgs(aArgs)) {
					String aT = aP.trim();
					if(aT.isEmpty()) {
						continue;
					}
					String aDef = null;
					int aEq = aT.indexOf('=');
					if(aEq > 0) {
						aDef = aT.substring(aEq+1).trim();
						aT = aT.substring(0, aEq).trim();
					}
					int aColon = aT.indexOf(':');
					String aName = (aColon > 0 ? aT.substring(0, aColon) : aT).trim();
					aF.params.add(new String[] {aName, aDef, aColon > 0 ? aT.substring(aColon+1).trim() : ""});
				}
				int[] aNext = new int[] {i+1};
				aF.doc = docAt(aLines, aNext, aPart);
				i = aNext[0]-1;
				if(aF.cls != null) {
					aCls.methods.add(aF);
				}
				else {
					aPart.fns.add(aF);
				}
				aA.fns.put(aF.key(), aF);
				continue;
			}
			if(aCls != null) {
				aM = ATTR.matcher(aL);
				if(aM.matches()) {
					aCls.attrs.add(aL.trim());
					continue;
				}
			}
			aM = ALIAS.matcher(aL);
			if(aM.find()) {
				aCls = null;
				StringBuilder aSB = new StringBuilder(aL.trim());
				while(count(aSB, '[') > count(aSB, ']') && i+1 < aLines.length) {
					i++;
					aPart.text.append(aLines[i]).append("\n");
					aSB.append(" ").append(aLines[i].trim());
				}
				aPart.aliases.add(aSB.toString());
			}
		}
		return aA;
	}

	static int count(CharSequence aS,char aC) {
		int aN = 0;
		for(int i = 0;i < aS.length();i++) {
			aN += aS.charAt(i) == aC ? 1 : 0;
		}
		return aN;
	}

	/** The arguments of a def, cut at the commas outside brackets */
	static List<String> splitArgs(String aArgs) {
		List<String> aL = new ArrayList<String>();
		int aDepth = 0;
		StringBuilder aSB = new StringBuilder();
		for(char aC : aArgs.toCharArray()) {
			if(aC == '[' || aC == '(') {
				aDepth++;
			}
			else if(aC == ']' || aC == ')') {
				aDepth--;
			}
			if(aC == ',' && aDepth == 0) {
				aL.add(aSB.toString());
				aSB.setLength(0);
				continue;
			}
			aSB.append(aC);
		}
		aL.add(aSB.toString());
		return aL;
	}

	/** The docstring starting at the line aI[0] (if any), aI[0] moved after it */
	static String docAt(String[] aLines,int[] aI,Part aPart) {
		if(aI[0] >= aLines.length) {
			return "";
		}
		String aT = aLines[aI[0]].trim();
		if(!aT.startsWith("\"\"\"")) {
			return "";
		}
		StringBuilder aSB = new StringBuilder();
		String aRest = aT.substring(3);
		while(true) {
			aPart.text.append(aLines[aI[0]]).append("\n");
			int aEnd = aRest.indexOf("\"\"\"");
			if(aEnd >= 0) {
				aSB.append(aRest, 0, aEnd);
				aI[0]++;
				break;
			}
			aSB.append(aRest).append(" ");
			aI[0]++;
			if(aI[0] >= aLines.length) {
				break;
			}
			aRest = aLines[aI[0]].trim();
		}
		return aSB.toString().replaceAll("\\s+", " ").trim();
	}

	/** Every signature of the API with the first sentence of its docstring, part by part */
	String listing() {
		StringBuilder aSB = new StringBuilder();
		for(Part aP : parts) {
			aSB.append("# ---- ").append(aP.title).append(" ----\n");
			for(String aA : aP.aliases) {
				aSB.append(aA).append("\n");
			}
			for(Fn aF : aP.fns) {
				aSB.append(aF.def).append("  # ").append(aF.summary()).append("\n");
			}
			for(Cls aC : aP.classes) {
				aSB.append("class ").append(aC.name).append(":  # ").append(firstSentence(aC.doc)).append("\n");
				for(String aAt : aC.attrs) {
					aSB.append("    ").append(aAt).append("\n");
				}
				for(Fn aF : aC.methods) {
					aSB.append("    ").append(aF.def).append("  # ").append(aF.summary()).append("\n");
				}
			}
		}
		return aSB.toString();
	}

	static String firstSentence(String aD) {
		Matcher aM = Pattern.compile("^(.+?[.!?])(\\s|$)").matcher(aD);
		return aM.find() ? aM.group(1) : aD;
	}

	/** The whole text of the parts aIds (their docstrings) */
	String partText(List<String> aIds) {
		StringBuilder aSB = new StringBuilder();
		for(Part aP : parts) {
			if(aIds.contains(aP.id)) {
				aSB.append("# ==== ").append(aP.title).append(" ====\n").append(aP.text.toString().trim()).append("\n\n");
			}
		}
		return aSB.toString();
	}

	/** The parts as the options of a choice: id -> title and the names of their functions */
	LinkedHashMap<String,String> partOptions() {
		LinkedHashMap<String,String> aL = new LinkedHashMap<String,String>();
		for(Part aP : parts) {
			List<String> aN = new ArrayList<String>();
			for(Fn aF : aP.fns) {
				aN.add(aF.name);
			}
			for(Cls aC : aP.classes) {
				for(Fn aF : aC.methods) {
					aN.add(aC.name+"."+aF.name);
				}
			}
			aL.put(aP.id, aP.title+": "+String.join(", ", aN));
		}
		return aL;
	}

	/** A Literal type whose values go from the lowest to the highest ("# ordered" on its line: Amount) */
	boolean ordered(String aType) {
		for(Part aP : parts) {
			for(String aA : aP.aliases) {
				if((aA.startsWith(aType+" ") || aA.startsWith(aType+"=")) && aA.contains("# ordered")) {
					return true;
				}
			}
		}
		return false;
	}

	/** The values of a Literal type of the API (Layout...), null: not one */
	List<String> literal(String aType) {
		for(Part aP : parts) {
			for(String aA : aP.aliases) {
				if(aA.startsWith(aType+" ") || aA.startsWith(aType+"=")) {
					List<String> aL = new ArrayList<String>();
					String aVals = aA.substring(aA.indexOf('['), aA.lastIndexOf(']')+1);
					Matcher aM = Pattern.compile("\"([^\"]+)\"").matcher(aVals);
					while(aM.find()) {
						aL.add(aM.group(1));
					}
					return aL;
				}
			}
		}
		return null;
	}

	/**
	 * The values of a Literal parameter with what the docstring of its function says of each ('"2d" an ordinary photo or
	 * video', '"much" (very, a lot)'): the options of a closed decision
	 */
	LinkedHashMap<String,String> literalOptions(Fn aF,String aType) {
		List<String> aVs = literal(aType);
		if(aVs == null) {
			return null;
		}
		LinkedHashMap<String,String> aO = new LinkedHashMap<String,String>();
		for(String aV : aVs) {
			Matcher aM = Pattern.compile("\""+Pattern.quote(aV)+"\"\\s*([^\"]*)").matcher(aF.doc);
			String aD = aM.find() ? aM.group(1).replaceAll("^[\\s(:=-]+|[\\s),.;]+$", "").replaceAll("[()]", "").trim() : "";
			aO.put(aV, aD.length() > 140 ? aD.substring(0, 140) : aD);
		}
		return aO;
	}

	/** The function aName, or the method aName of the class aCls (null: unknown) */
	Fn fn(String aCls,String aName) {
		return fns.get(aCls == null ? aName : aCls+"."+aName);
	}

	/** The names a code may call: the functions and the methods */
	List<String> names() {
		List<String> aL = new ArrayList<String>();
		for(Fn aF : fns.values()) {
			if(!aL.contains(aF.name)) {
				aL.add(aF.name);
			}
		}
		return aL;
	}
}
