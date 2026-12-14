package com.cubaix.TDenlive.GUI;

import java.io.File;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import com.cubaix.TDenlive.res.Lngs;

/**
 * The knowledge graph of the application for the AI assistant: what the words of a request are in the application,
 * before the closed decisions of the planner (AssistantPlanner) are asked. Built by the code from the sources of the
 * application, never by a model (the ideas of semantica, github.com/semantica-agi/semantica, MIT: a typed graph with
 * the labels of each node in several languages as SKOS prefLabel / altLabel, the mentions of a text linked to its
 * nodes, the graph followed from them to what they mean, rules that derive facts; its code, 437 000 lines of Python
 * with pandas, scipy, rdflib... and word overlap / English regular expressions for the linking, is not used):
 * - the actions of the planner (ACTIONS) and the functions, parameters and values of the API (api.py);
 * - the processors (PROCESSORS, the effects of the API) and their settings (SETTINGS), their directions (more / less /
 *   to the end);
 * - the controls the planner uses (CONTROLS): the action each one does and where it is on the screen;
 * - the names of the processors, of their settings and of the controls in the 6 languages (res/lngs/*.xml);
 * - the everyday words of the user in the 6 languages (distrib/Assistant/vocabulary.md): kinds of medias, amounts,
 *   numbers, turns and speeds, changes of a clip, settings, motions of a 3D object;
 * - the project (at each request): its medias by name and by kind, their clips and lines.
 * qualify() links the words of a text to the nodes (labels of the languages of the text and English, all their words
 * found in a window, plural and stem variants, the longest mention kept), derives the quantities (a number or a
 * multiplier with a unit: "two turns" = 720 degrees, "twice as fast" = 200 %), and gives the facts as short lines for
 * the decisions (facts()) and as English glosses for the split of the request (glosses()).
 */
class AssistantGraph {
	static final String[] LNGS = {"EN", "FR", "DE", "ES", "IT", "PT"};
	static final String VOCABULARY = "vocabulary.md";

	/** A thing of the application, or a word of the user (kind:, amount:, number:, times:, unit:) */
	static class Node {
		final String id, type;
		//Its name in English (said in the facts)
		String name;
		String text = "";
		final Map<String,String> props = new LinkedHashMap<String,String>();
		final List<Label> labels = new ArrayList<Label>();
		final Set<String> sources = new LinkedHashSet<String>();

		Node(String aId,String aType,String aName) {
			id = aId;
			type = aType;
			name = aName;
		}
	}

	/** A name of a node in a language (its words, with their weights) */
	static class Label {
		Node node;
		String lng, text, source;
		String[] toks;
		double[] w;
		double total;
		//Strength of the source (the vocabulary of the user above the names of the interface)
		double factor;
	}

	record Edge(String s,String p,String o) {}

	final Map<String,Node> nodes = new LinkedHashMap<String,Node>();
	final List<Edge> edges = new ArrayList<Edge>();
	final List<Label> labels = new ArrayList<Label>();
	final Map<String,Integer> df = new HashMap<String,Integer>();

	// ------------------------------------------------------------------ the words

	//Articles, prepositions, conjunctions of the 6 languages: not needed in a text for a label to match (the particles
	//in / out / up / down / on / off and the negations are kept: "fade in" is not "fade out", "no sound" is not "sound")
	static final Set<String> FILLERS = words("the", "a", "an", "of", "to", "at", "by", "for", "and", "or", "it", "its", "with",
			"le", "la", "les", "l", "un", "une", "des", "de", "du", "d", "au", "aux", "et", "ou", "der", "die", "das", "den", "dem",
			"ein", "eine", "einen", "und", "oder", "el", "los", "las", "del", "al", "y", "o", "lo", "gli", "i", "di", "della", "e",
			"os", "as", "do", "da", "dos", "das", "um", "uma", "s", "una", "uno",
			//"like" ("like a wheel" = "wheel")
			"like", "comme", "wie", "como", "come");

	//Words of a question or of a sentence that name nothing (interrogatives, "comment" was read as "commence à" = the start of
	//a clip by the stems): never matched to a name
	static final Set<String> FUNCTION_WORDS = words("how", "what", "why", "where", "when", "which", "comment", "pourquoi",
			"quand", "quoi", "quel", "quelle", "quels", "ou", "wie", "was", "warum", "wann", "wo", "welche", "como", "que", "por",
			"porque", "cuando", "donde", "cual", "come", "che", "cosa", "perche", "quando", "dove", "quale", "onde", "qual");

	//Frequent words of each language: the languages of a text (the labels of another language are not tried: "dos" is two
	//in Spanish and "of the" in Portuguese)
	static final Map<String,Set<String>> LANGUAGE_WORDS = Map.of(
			"EN", words("the", "a", "an", "of", "to", "in", "on", "at", "and", "it", "its", "with", "make", "add", "put", "this", "is", "clip", "video", "from", "into"),
			"FR", words("le", "la", "les", "l", "un", "une", "des", "de", "du", "d", "au", "aux", "et", "sur", "dans", "pour", "avec", "mets", "rends", "fais", "ajoute", "plus", "est", "en"),
			"DE", words("der", "die", "das", "den", "dem", "ein", "eine", "einen", "und", "mit", "auf", "im", "am", "zu", "mach", "füge", "fuge", "hinzu", "ist", "es", "von"),
			"ES", words("el", "la", "los", "las", "un", "una", "del", "al", "y", "en", "con", "por", "para", "pon", "haz", "añade", "anade", "más", "mas", "es"),
			"IT", words("il", "lo", "la", "i", "gli", "le", "un", "una", "di", "del", "della", "e", "con", "per", "nel", "nella", "metti", "aggiungi", "fai", "più", "piu"),
			"PT", words("o", "a", "os", "as", "um", "uma", "do", "da", "dos", "das", "no", "na", "e", "com", "para", "em", "põe", "poe", "adiciona", "faz", "mais", "cria"));

	static Set<String> words(String... aWords) {
		return Set.copyOf(new HashSet<String>(List.of(aWords)));
	}

	/** A word of a text: its folded form and its place in the text */
	record Tok(String t,int from,int to) {}

	/** The words of a text: lower case, without accents, "ß" = "ss", cut at anything but letters and digits */
	static List<Tok> tokens(String aText) {
		List<Tok> aL = new ArrayList<Tok>();
		StringBuilder aB = new StringBuilder();
		int aStart = -1;
		for(int i = 0;i <= aText.length();i++) {
			String aF = i < aText.length() ? fold(aText.charAt(i)) : "";
			if(!aF.isEmpty()) {
				if(aStart < 0) {
					aStart = i;
				}
				aB.append(aF);
				continue;
			}
			if(aStart >= 0) {
				aL.add(new Tok(aB.toString(), aStart, i));
				aB.setLength(0);
				aStart = -1;
			}
		}
		return aL;
	}

	static String fold(char aC) {
		if(aC == 'ß') {
			return "ss";
		}
		String aS = Normalizer.normalize(String.valueOf(aC), Normalizer.Form.NFD).replaceAll("\\p{M}", "").toLowerCase(Locale.ROOT);
		return aS.matches("[a-z0-9]+") ? aS : "";
	}

	/**
	 * A word of the text is the word of a label: the same, its plural, or the same stem (couper / coupe, taglia / tagliare,
	 * silence / silent; aStem false: the names of the project, exact)
	 */
	static boolean same(String aText,String aLabel,boolean aStem,boolean aEnglish) {
		if(aText.equals(aLabel)) {
			return true;
		}
		//An English comparative or verb of an adjective is another word ("light" wood is not "lighter", nor "lighten")
		String aShort = aText.length() < aLabel.length() ? aText : aLabel, aLong = aShort == aText ? aLabel : aText;
		if(aEnglish && (aLong.equals(aShort+"er") || aLong.equals(aShort+"r") || aLong.equals(aShort+"est") || aLong.equals(aShort+"st")
				|| aLong.equals(aShort+"en") || aLong.equals(aShort+"n"))) {
			return false;
		}
		//An English noun of a quality is the setting, not its direction ("the brightness" is not "brighten", "brighter": the
		//stems gave "diminish the brightness" the direction "brighter")
		if(aEnglish && aText.endsWith("ness") != aLabel.endsWith("ness")) {
			return false;
		}
		if(aLabel.length() >= 3 && aText.length() > aLabel.length() && aText.length() <= aLabel.length()+2 && aText.startsWith(aLabel)) {
			String aEnd = aText.substring(aLabel.length());
			if(aEnd.equals("s") || aEnd.equals("es") || aEnd.equals("e") || aEnd.equals("n") || aEnd.equals("en")) {
				return true;
			}
		}
		if(aStem && aText.length() >= 5 && aLabel.length() >= 5) {
			int aP = 0;
			while(aP < aText.length() && aP < aLabel.length() && aText.charAt(aP) == aLabel.charAt(aP)) {
				aP++;
			}
			if(aP >= Math.max(5, (int)Math.ceil(0.75*Math.min(aText.length(), aLabel.length())))) {
				return true;
			}
		}
		//The head of a German compound ("Strandvideo" = a video)
		return aLabel.length() >= 5 && aText.length() >= aLabel.length()+3 && aText.endsWith(aLabel);
	}

	/** The language of a text (EN, FR...) when one only is the most likely, else null */
	static String languageOf(String aText) {
		Set<String> aL = languagesOf(tokens(aText));
		return aL.size() == 1 ? aL.iterator().next() : null;
	}

	/** The languages of a text: those whose frequent words it holds the most (all when none) */
	static Set<String> languagesOf(List<Tok> aToks) {
		Map<String,Integer> aN = new HashMap<String,Integer>();
		int aMax = 0;
		for(String aL : LNGS) {
			int aC = 0;
			for(Tok aT : aToks) {
				if(LANGUAGE_WORDS.get(aL).contains(aT.t)) {
					aC++;
				}
			}
			aN.put(aL, aC);
			aMax = Math.max(aMax, aC);
		}
		Set<String> aS = new LinkedHashSet<String>();
		for(String aL : LNGS) {
			if(aMax == 0 || aN.get(aL) == aMax) {
				aS.add(aL);
			}
		}
		return aS;
	}

	// ------------------------------------------------------------------ the graph

	Node node(String aId,String aType,String aName) {
		Node aN = nodes.get(aId);
		if(aN == null) {
			aN = new Node(aId, aType, aName);
			nodes.put(aId, aN);
		}
		return aN;
	}

	void edge(String aS,String aP,String aO) {
		Edge aE = new Edge(aS, aP, aO);
		if(!edges.contains(aE)) {
			edges.add(aE);
		}
	}

	List<Node> out(Node aN,String aP) {
		List<Node> aL = new ArrayList<Node>();
		for(Edge aE : edges) {
			if(aE.s().equals(aN.id) && (aP == null || aE.p().equals(aP)) && nodes.containsKey(aE.o())) {
				aL.add(nodes.get(aE.o()));
			}
		}
		return aL;
	}

	/** A name of the node in a language: its words (fillers out, unless it has nothing else) */
	void label(Node aN,String aLng,String aText,String aSource,double aFactor) {
		if(aText == null) {
			return;
		}
		String aClean = aText.replaceAll("%[A-Z]+%", " ").replaceAll("&[a-z]+;", " ").trim();
		List<Tok> aToks = tokens(aClean);
		List<String> aKeep = new ArrayList<String>();
		for(Tok aT : aToks) {
			if(!FILLERS.contains(aT.t)) {
				aKeep.add(aT.t);
			}
		}
		if(aKeep.isEmpty()) {
			for(Tok aT : aToks) {
				aKeep.add(aT.t);
			}
		}
		//Short generic words of the interface ("Fin", "Ende") are not names: only the curated vocabulary may have them
		if(aKeep.isEmpty() || aKeep.size() > 6 || (aKeep.size() == 1 && aKeep.get(0).length() < 6 && aFactor < 1)) {
			return;
		}
		for(Label aL : aN.labels) {
			if(aL.lng.equals(aLng) && String.join(" ", aL.toks).equals(String.join(" ", aKeep))) {
				return;
			}
		}
		Label aL = new Label();
		aL.node = aN;
		aL.lng = aLng;
		aL.text = aClean;
		aL.source = aSource;
		aL.factor = aFactor;
		aL.toks = aKeep.toArray(new String[0]);
		aN.labels.add(aL);
		aN.sources.add(aSource);
		labels.add(aL);
	}

	/** The phrases of a description ("brightness, darker / brighter, contrast"), each of at most aMax words, as labels */
	void phrases(Node aN,String aText,String aSource,double aFactor,int aMax) {
		if(aText == null) {
			return;
		}
		for(String aP : aText.split("\\s*(?:[,;:()]|\\s/\\s|\\bor\\b|\\s-\\s|->|=)\\s*")) {
			List<Tok> aT = tokens(aP);
			long aContent = aT.stream().filter(t -> !FILLERS.contains(t.t)).count();
			if(aContent >= 1 && aContent <= aMax) {
				label(aN, "EN", aP, aSource, aFactor);
			}
		}
	}

	/** A name of the interface in the 6 languages (its parts "Vitesse (ralenti / accéléré)" = 3 labels) */
	void lngLabels(Node aN,String aKey,double aFactor) {
		for(String aLng : LNGS) {
			String aT = Lngs.text(aLng, aKey);
			if(aT == null) {
				continue;
			}
			if("EN".equals(aLng) && aN.name == null) {
				aN.name = aT;
			}
			label(aN, aLng, aT, "lngs:"+aKey, aFactor);
			if(aT.matches(".*[(/].*")) {
				for(String aP : aT.split("\\s*[()/]\\s*")) {
					label(aN, aLng, aP, "lngs:"+aKey, aFactor);
				}
			}
		}
	}

	/**
	 * The controls the planner uses: help key, its name in the language files (also its labels), the action that uses it
	 * (its steps in AssistantPlanner.steps()), where it is on the screen, and for a button without label key the language key
	 * of the text it shows (its name only, not a label: "AI" would be the "ai" of "j'ai")
	 */
	static final String[][] CONTROLS = {
			{"ClipFadeIn", "TimeController.FadeIn", "fade", "the clip panel"},
			{"ClipFadeOut", "TimeController.FadeOut", "fade", "the clip panel"},
			{"ClipStartTime", "TimeController.StartTime", "move_clip", "the clip panel"},
			{"ClipShift", "TimeController.ShiftTime", "clip_time", "the clip panel"},
			{"ClipDuration", "TimeController.Duration", "clip_time", "the clip panel"},
			{"ClipEndTime", "TimeController.EndTime", "clip_time", "the clip panel"},
			{"CutAtPos", "TimeController.CutAtPos", "cut_clip", "the clip panel"},
			{"TrashClip", "TimeController.TrashClip", "delete_clip", "the clip panel"},
			{"MoveClipUp", "TimeController.MoveClipUp", "move_clip", "the clip panel"},
			{"MoveClipDown", "TimeController.MoveClipDown", "move_clip", "the clip panel"},
			{"SaveProject", null, "save_project", "the main toolbar"},
			{"OpenProject", null, "open_project", "the main toolbar"},
			{"Render", null, "render", "the main toolbar"},
			//The palette button and the "AI" text button of the header of the media list (MediaListControlGUI)
			{"AddColor", null, "add_color_clip", "the header of the media list"},
			{"AddAI", null, "ai_generate", "the header of the media list", "AI.Button"},
			//The K row of every processor: its key frames
			{"KeyAdd", null, "processor", "the K row of each effect"}};

	/** The functions and methods of api.py -> the action of the planner that does them */
	static final Map<String,String> FN_ACTIONS = Map.ofEntries(
			Map.entry("new_project", "save_project"), Map.entry("save_project", "save_project"), Map.entry("save_project_as", "save_project"),
			Map.entry("open_project", "open_project"), Map.entry("undo", "undo"), Map.entry("redo", "undo"),
			Map.entry("import_file", "add_media"), Map.entry("import_from_project", "add_media"),
			Map.entry("new_color_clip", "add_color_clip"), Map.entry("new_3d_model", "build_3d_model"),
			Map.entry("Media.place", "add_to_timeline"), Map.entry("Media.spin", "edit_3d"), Map.entry("Media.edit_in_modeler", "edit_3d"),
			Map.entry("add_background", "add_background"), Map.entry("Clip.move", "move_clip"),
			Map.entry("Clip.set_duration", "clip_time"), Map.entry("Clip.set_end", "clip_time"), Map.entry("Clip.skip_start", "clip_time"),
			Map.entry("Clip.fade_in", "fade"), Map.entry("Clip.fade_out", "fade"), Map.entry("Clip.cut", "cut_clip"),
			Map.entry("Clip.delete", "delete_clip"), Map.entry("Clip.adjust", "processor"), Map.entry("Clip.black_and_white", "processor"),
			Map.entry("Clip.mute", "processor"), Map.entry("Clip.set_speed", "processor"), Map.entry("Clip.convert_to_3d", "processor"),
			Map.entry("Clip.add_effect", "processor"), Map.entry("Clip.animate_3d", "edit_3d"), Map.entry("Clip.rotate_3d", "edit_3d"),
			Map.entry("Effect.configure", "processor"), Map.entry("answer", "question"), Map.entry("find_file", "find_files"),
			Map.entry("do_in_interface", "other"), Map.entry("new_line", "add_to_timeline"));

	/** The processor some functions of the API use ("black_and_white" = HueSaturation) */
	static final Map<String,String> FN_PROCESSORS = Map.of("Clip.black_and_white", "HueSaturation", "Clip.mute", "Volume",
			"Clip.set_speed", "Speed", "Clip.convert_to_3d", "Depthmap", "Clip.adjust", "BrightnessContrast");

	static AssistantGraph loaded = null;
	static String loadedStamp = null;

	/** The graph of the application (built again when api.py or vocabulary.md change) */
	static synchronized AssistantGraph get() {
		File aD = AssistantDocs.dir();
		//Every file of the documentation (its sections are nodes too)
		StringBuilder aSt = new StringBuilder();
		File[] aFs = aD.listFiles();
		if(aFs != null) {
			java.util.Arrays.sort(aFs);
			for(File aF : aFs) {
				if(aF.getName().endsWith(".md") || aF.getName().equals(AssistantApi.FILE)) {
					aSt.append(aF.getName()).append(aF.lastModified()).append(':').append(aF.length()).append(';');
				}
			}
		}
		String aStamp = aSt.toString();
		if(loaded == null || !aStamp.equals(loadedStamp)) {
			try {
				loaded = build();
			}
			catch(Throwable t) {
				t.printStackTrace(System.err);
				loaded = new AssistantGraph();
			}
			loadedStamp = aStamp;
		}
		return loaded;
	}

	static AssistantGraph build() {
		AssistantGraph aG = new AssistantGraph();
		aG.addActions();
		aG.addProcessors();
		aG.addApi(AssistantApi.get());
		aG.addControls();
		aG.addColors();
		aG.addVocabulary(AssistantDocs.read(VOCABULARY));
		//The units of the user: what they set
		for(String aU : List.of("unit:faster", "unit:slower", "unit:speed", "unit:slow motion")) {
			aG.edge(aU, "of", "proc:Speed");
		}
		aG.edge("unit:turn", "of", "fn:Clip.rotate_3d");
		aG.weigh();
		aG.addSections(AssistantDocs.sections());
		return aG;
	}

	void addActions() {
		for(Map.Entry<String,String> aE : AssistantPlanner.ACTIONS.entrySet()) {
			Node aN = node("action:"+aE.getKey(), "action", aE.getKey());
			aN.text = aE.getValue();
			aN.sources.add("AssistantPlanner.ACTIONS");
			//Its name only: the phrases of its description ("overlapping its end" of move_clip) were said of tasks that put a
			//media on the time lines
			label(aN, "EN", aE.getKey().replace('_', ' '), "action", 0.7);
		}
	}

	void addProcessors() {
		for(Map.Entry<String,String> aE : AssistantPlanner.PROCESSORS.entrySet()) {
			Node aN = node("proc:"+aE.getKey(), "processor", aE.getKey());
			aN.text = aE.getValue();
			aN.sources.add("AssistantPlanner.PROCESSORS");
			edge(aN.id, "does", "action:processor");
			label(aN, "EN", aE.getKey().replaceAll("([a-z])([A-Z])", "$1 $2"), "processor", 0.9);
			phrases(aN, aE.getValue(), "processor", 0.8, 3);
			lngLabels(aN, "Processor."+aE.getKey(), 0.9);
		}
		for(Map.Entry<String,List<AssistantPlanner.Setting>> aE : AssistantPlanner.SETTINGS.entrySet()) {
			Node aP = node("proc:"+aE.getKey(), "processor", aE.getKey());
			edge(aP.id, "does", "action:processor");
			for(AssistantPlanner.Setting aS : aE.getValue()) {
				Node aN = node("setting:"+aS.key, "setting", null);
				aN.props.put("processor", aE.getKey());
				aN.props.put("neutral", fmt(aS.neutral));
				aN.props.put("min", fmt(aS.min));
				aN.props.put("max", fmt(aS.max));
				aN.sources.add("AssistantPlanner.SETTINGS");
				edge(aN.id, "of", aP.id);
				//Its slider: "BrightnessContrast.Brightness", a ParamProcessor "Vibrance.intensity" (key Vibrance_intensity)
				String aLk = aE.getKey()+"."+(aS.key.contains("_") ? aS.key.substring(aS.key.indexOf('_')+1) : aS.key);
				lngLabels(aN, aLk, 0.9);
				if(aN.name == null) {
					aN.name = aS.key;
				}
				Node aMore = node("setting:"+aS.key+"+", "direction", aS.more.split(",")[0].trim());
				Node aLess = node("setting:"+aS.key+"-", "direction", aS.less.split(",")[0].trim());
				Node aNone = node("setting:"+aS.key+"0", "end", null);
				aMore.props.put("value", "more");
				aLess.props.put("value", "less");
				aNone.props.put("value", fmt(aS.sign > 0 ? aS.min : aS.max));
				for(Node aD : List.of(aMore, aLess, aNone)) {
					aD.sources.add("AssistantPlanner.SETTINGS");
					edge(aD.id, "of", aN.id);
				}
				phrases(aMore, aS.more, "setting", 1, 3);
				phrases(aLess, aS.less, "setting", 1, 3);
			}
		}
	}

	void addApi(AssistantApi aApi) {
		if(aApi == null) {
			return;
		}
		for(AssistantApi.Fn aF : aApi.fns.values()) {
			Node aN = node("fn:"+aF.key(), "function", aF.key());
			aN.text = aF.summary();
			aN.sources.add("api.py");
			String aA = FN_ACTIONS.get(aF.key());
			if(aA != null) {
				edge(aN.id, "does", "action:"+aA);
			}
			String aP = FN_PROCESSORS.get(aF.key());
			if(aP != null) {
				edge(aN.id, "uses", "proc:"+aP);
			}
			label(aN, "EN", aF.name.replace('_', ' '), "api", 0.8);
			//The words of the user quoted in its docstring ("turn all the time"), not its values
			Matcher aM = Pattern.compile("\"([^\"]{3,40})\"").matcher(aF.doc);
			while(aM.find()) {
				String aQ = aM.group(1);
				if(!aQ.matches(".*[#=(].*") && tokens(aQ).size() >= 2) {
					label(aN, "EN", aQ.replaceAll("\\b[A-Z]\\b", " "), "api", 0.8);
				}
			}
			for(String[] aPar : aF.params) {
				String aType = aPar[2] == null ? "" : aPar[2].trim();
				LinkedHashMap<String,String> aOpts = aType.isEmpty() ? null : aApi.literalOptions(aF, aType);
				if(aOpts == null) {
					continue;
				}
				for(Map.Entry<String,String> aO : aOpts.entrySet()) {
					Node aV = node("value:"+aType+"."+aO.getKey(), "value", aO.getKey());
					aV.props.put("type", aType);
					aV.sources.add("api.py");
					if(aV.text.isEmpty()) {
						aV.text = aO.getValue();
					}
					edge(aV.id, "of", aN.id);
					if("EffectName".equals(aType)) {
						edge(aV.id, "is", "proc:"+aO.getKey());
						Node aProc = node("proc:"+aO.getKey(), "processor", aO.getKey());
						edge(aProc.id, "does", "action:processor");
						if(aProc.text.isEmpty()) {
							aProc.text = aO.getValue();
						}
						label(aProc, "EN", aO.getKey().replaceAll("([a-z])([A-Z])", "$1 $2"), "api", 0.9);
						phrases(aProc, aO.getValue(), "api", 0.8, 3);
						lngLabels(aProc, "Processor."+aO.getKey(), 0.9);
					}
					else {
						label(aV, "EN", aO.getKey(), "api", 0.8);
						phrases(aV, aO.getValue(), "api", 0.9, 4);
					}
				}
			}
		}
	}

	void addControls() {
		for(String[] aC : CONTROLS) {
			Node aN = node("control:"+aC[0], "control", null);
			aN.sources.add("AssistantGraph.CONTROLS");
			edge(aN.id, "does", "action:"+aC[2]);
			if(aC[1] != null) {
				lngLabels(aN, aC[1], 0.9);
			}
			aN.props.put("place", aC[3]);
			if(aC.length > 4 && Lngs.text("EN", aC[4]) != null) {
				aN.name = "\""+Lngs.text("EN", aC[4])+"\"";
			}
			//Its help text: its description only (its first words, "Add to the media list a video...", were names of nothing)
			String aTipEn = Lngs.text("EN", "Tip."+aC[0]);
			if(aTipEn != null) {
				aN.text = aTipEn;
			}
			if(aN.name == null) {
				String aTip = Lngs.text("EN", "Tip."+aC[0]);
				aN.name = aTip == null ? aC[0] : "\""+aTip.split("[(:.]")[0].trim()+"\"";
			}
		}
	}

	/**
	 * The colors of the palette of the color clips (AppColorDialog.PALETTE), named in the 6 languages (Dialog.Color_<name>):
	 * the color a task names, chosen by the code (AssistantPlanner.colorNamed()); no fact (a "bluer" image is not a color clip)
	 */
	void addColors() {
		for(String[] aC : AppColorDialog.PALETTE) {
			Node aN = node("color:"+aC[0], "color", aC[0]);
			aN.sources.add("AppColorDialog.PALETTE");
			label(aN, "EN", aC[0], "palette", 1.0);
			lngLabels(aN, "Dialog.Color_"+aC[0].replace(" ", ""), 1.0);
		}
	}

	/** The rows of the tables of vocabulary.md: | Means | Graph | EN | FR | DE | ES | IT | PT | */
	void addVocabulary(String aText) {
		if(aText == null) {
			return;
		}
		String[] aCols = null;
		for(String aLine : aText.split("\n")) {
			if(!aLine.startsWith("|")) {
				aCols = null;
				continue;
			}
			String[] aCells = aLine.substring(1).split("\\|");
			for(int i = 0;i < aCells.length;i++) {
				aCells[i] = aCells[i].trim();
			}
			if(aCols == null) {
				aCols = aCells;
				continue;
			}
			if(aCells.length < 3 || aCells[1].startsWith("---") || !aCols[1].equalsIgnoreCase("Graph")) {
				continue;
			}
			String aId = aCells[1].replace("`", "");
			String aType = aId.contains(":") ? aId.substring(0, aId.indexOf(':')) : "word";
			Node aN = nodes.get(aId);
			if(aN == null) {
				aN = node(aId, aType, aCells[0]);
			}
			//Its meaning in the words of the user (fade in, brighter, a somersault)
			aN.props.put("means", aCells[0]);
			aN.sources.add(VOCABULARY);
			for(int i = 2;i < aCells.length && i < aCols.length;i++) {
				String aLng = aCols[i].toUpperCase();
				if("EN".equals(aLng) && !aCells[i].isEmpty()) {
					//Its first English word: the gloss of its words in the other languages, for the split
					aN.props.put("en", aCells[i].split(",")[0].trim());
				}
				for(String aW : aCells[i].split(",")) {
					label(aN, aLng, aW.trim(), VOCABULARY, 1.2);
				}
			}
		}
	}

	/** The weight of each word: rarer in the labels = more telling */
	void weigh() {
		for(Node aN : nodes.values()) {
			Set<String> aSeen = new HashSet<String>();
			for(Label aL : aN.labels) {
				for(String aT : aL.toks) {
					if(aSeen.add(aT)) {
						df.merge(aT, 1, Integer::sum);
					}
				}
			}
		}
		double aN = Math.max(1, nodes.size());
		for(Label aL : labels) {
			aL.w = new double[aL.toks.length];
			aL.total = 0;
			for(int i = 0;i < aL.toks.length;i++) {
				aL.w[i] = Math.log(1+aN/df.getOrDefault(aL.toks[i], 1));
				aL.total += aL.w[i];
			}
		}
	}

	static String fmt(double aV) {
		return aV == Math.rint(aV) ? ""+(long)aV : String.format(Locale.ROOT, "%.2f", aV);
	}

	// ------------------------------------------------------------------ the qualification of a text

	/** Words of a text that name a node */
	static class Mention {
		int a, b;
		//The places of its words in the text, the end of its last word (characters)
		int[] at;
		int end;
		String surface;
		Label label;
		double score;
		//The project: the medias / clips this mention points to (a kind, a name)
		List<AssistantPlanner.Ent> ents = new ArrayList<AssistantPlanner.Ent>();
		//Used by a quantity (a number with its unit)
		boolean used = false;
		//Of the request (else of the task)
		boolean ofRequest = false;
		//A kind whose media is also named in the same text ("the beach video"): the name says it
		boolean namedToo = false;
		//A word of a request of several tasks, not in any of them: said so
		boolean inRequest = false;
	}

	/** What a text means for the application: its mentions, the quantities derived, the actions they point to */
	static class Qualification {
		final List<Mention> mentions = new ArrayList<Mention>();
		final List<String> facts = new ArrayList<String>();
		final List<String> glosses = new ArrayList<String>();
		final LinkedHashMap<String,Double> actions = new LinkedHashMap<String,Double>();
		//The values derived (a number with its unit): {value, where it comes from, "degrees" | "speed"} ("rotate ... twice" = 720 degrees)
		final List<Object[]> quantities = new ArrayList<Object[]>();
		Set<String> lngs;

		/** The facts as lines for a decision ("" none) */
		String text() {
			if(facts.isEmpty()) {
				return "";
			}
			return "Words of the request, in the application:\n- "+String.join("\n- ", facts);
		}
	}

	//The project as nodes of the moment: its medias, by their names (tokens of their file names)
	static final Set<String> NAME_NOISE = Set.of("mp4", "mov", "mkv", "webm", "avi", "jpg", "jpeg", "png", "wav", "mp3", "m4a",
			"ply", "sbs", "3de", "clip", "video", "image", "the");

	/**
	 * The words of the names of the medias in other languages: word|LNG -> its words there ("beach|FR" -> "plage"), given
	 * by the model (AssistantPlanner.glossMedias()), kept for the session; labels of the medias in those languages
	 */
	static final Map<String,Set<String>> NAME_GLOSS = new java.util.concurrent.ConcurrentHashMap<String,Set<String>>();

	/** The words of a name of a media that name it ("Beach.mp4" -> beach, "Ski_SBS.mp4" -> ski): folded, no extension */
	static Set<String> nameWords(String aName) {
		Set<String> aWords = new LinkedHashSet<String>();
		for(Tok aT : tokens(aName.replaceAll("([a-z])([A-Z])", "$1 $2").replaceAll("([A-Za-z])(\\d)", "$1 $2"))) {
			if(aT.t.length() >= 3 && !NAME_NOISE.contains(aT.t) && !FILLERS.contains(aT.t) && !FUNCTION_WORDS.contains(aT.t)
					&& !aT.t.matches("\\d+")) {
				aWords.add(aT.t);
			}
		}
		return aWords;
	}

	/** The mentions of the text aText (its languages and English) of the graph and of the project aWorld (null: none) */
	List<Mention> link(String aText,AssistantPlanner.World aWorld,Set<String> aLngs) throws Exception {
		List<Tok> aToks = tokens(aText);
		List<Label> aAll = new ArrayList<Label>(labels);
		if(aWorld != null) {
			Map<String,Node> aMediaNodes = new LinkedHashMap<String,Node>();
			for(AssistantPlanner.Ent aM : aWorld.medias()) {
				Node aN = aMediaNodes.computeIfAbsent(aM.name, n -> new Node("media:"+n, "media", n));
				aN.props.put("kind", aM.kind);
				//Its words, then the same words in the languages of the text and in English (the name in English, the
				//request in French: "la plage" = Beach.mp4)
				Map<String,String> aWords = new LinkedHashMap<String,String>();
				for(String aW : nameWords(aM.name)) {
					aWords.putIfAbsent(aW, "*");
				}
				for(String aW : new ArrayList<String>(aWords.keySet())) {
					for(String aLng : LNGS) {
						Set<String> aG = NAME_GLOSS.get(aW+"|"+aLng);
						if(aG != null && (aLng.equals("EN") || aLngs.contains(aLng))) {
							for(String aT : aG) {
								aWords.putIfAbsent(aT, aLng);
							}
						}
					}
				}
				for(Map.Entry<String,String> aE : aWords.entrySet()) {
					String aW = aE.getKey();
					Label aL = new Label();
					aL.node = aN;
					aL.lng = aE.getValue();
					aL.text = aW;
					aL.source = aE.getValue().equals("*") ? "project" : "project-translated";
					aL.factor = 1;
					aL.toks = new String[] {aW};
					aL.w = new double[] {2};
					aL.total = 2;
					aAll.add(aL);
				}
			}
		}
		List<Mention> aFound = new ArrayList<Mention>();
		for(Label aL : aAll) {
			if(!"*".equals(aL.lng) && !"EN".equals(aL.lng) && !aLngs.contains(aL.lng)) {
				continue;
			}
			Mention aM = match(aL, aToks);
			//The translation of a word of the name of a media is a common word: a name written by the user is not it
			//("Cria o projeto Praia": the project, not the beach)
			if(aM != null && "project-translated".equals(aL.source)) {
				for(int i = 0;i < aM.at.length;i++) {
					if(!commonWord(aText, aToks, aM.at[i], aLngs.contains("DE"))) {
						aM = null;
						break;
					}
				}
			}
			if(aM != null) {
				//Its words as written ("Blende ... aus")
				StringBuilder aS = new StringBuilder();
				for(int i = 0;i < aM.at.length;i++) {
					if(i > 0) {
						//Words between them that are only fillers are written too ("Fondu d'entrée", not "Fondu ... entrée")
						boolean aFill = true;
						for(int q = aM.at[i-1]+1;q < aM.at[i];q++) {
							aFill &= FILLERS.contains(aToks.get(q).t);
						}
						aS.append(aFill ? aText.substring(aToks.get(aM.at[i-1]).to, aToks.get(aM.at[i]).from) : " ... ");
					}
					aS.append(aText, aToks.get(aM.at[i]).from, aToks.get(aM.at[i]).to);
				}
				aM.surface = aS.toString();
				aM.end = aToks.get(aM.at[aM.at.length-1]).to;
				aFound.add(aM);
			}
		}
		//The longest, strongest mention of a place of the text wins ("coupe le son" = mute, not cut)
		aFound.sort((x, y) -> {
			int c = Integer.compare(y.b-y.a, x.b-x.a);
			return c != 0 ? c : Double.compare(y.score, x.score);
		});
		//Two mentions overlap when they share a word: the words between the words of a mention are free ("add a white
		//background": "add ... background" took "white", the color was lost; "Blende das Seebild aus": the media too)
		List<Mention> aKept = new ArrayList<Mention>();
		Set<Integer> aTaken = new HashSet<Integer>();
		for(Mention aM : aFound) {
			boolean aOver = false;
			for(int aW : aM.at) {
				if(aTaken.contains(aW)) {
					aOver = true;
					break;
				}
			}
			if(!aOver) {
				for(int aW : aM.at) {
					aTaken.add(aW);
				}
			}
			if(!aOver) {
				aKept.add(aM);
			}
		}
		//The project things of the mentions: a media by its name, the medias of a kind
		if(aWorld != null) {
			List<AssistantPlanner.Ent> aMedias = aWorld.medias();
			List<AssistantPlanner.Ent> aClips = aWorld.clips();
			for(Mention aM : aKept) {
				Node aN = aM.label.node;
				if(aN.type.equals("media")) {
					for(AssistantPlanner.Ent aE : aMedias) {
						if(aE.name.equals(aN.name)) {
							aM.ents.add(aE);
						}
					}
				}
				else if(aN.type.equals("kind")) {
					String aKind = aN.id.substring(5);
					for(AssistantPlanner.Ent aE : aMedias) {
						if(aE.kind.startsWith(aKind)) {
							aM.ents.add(aE);
						}
					}
				}
				//Their clips, for the facts
				List<AssistantPlanner.Ent> aWithClips = new ArrayList<AssistantPlanner.Ent>();
				for(AssistantPlanner.Ent aE : aM.ents) {
					aWithClips.add(aE);
					for(AssistantPlanner.Ent aC : aClips) {
						if(aC.name.equals(aE.name)) {
							aWithClips.add(aC);
						}
					}
				}
				aM.ents = aWithClips;
			}
		}
		for(Mention aK : aKept) {
			if(aK.label.node.type.equals("kind")) {
				String aKind = aK.label.node.id.substring(5);
				aK.namedToo = aKept.stream().anyMatch(m -> m.label.node.type.equals("media") && m.label.node.props.getOrDefault("kind", "").startsWith(aKind));
			}
		}
		aKept.sort((x, y) -> Integer.compare(x.a, y.a));
		return aKept;
	}

	/** All the words of the label in the text, within a window (each word of the label at its nearest place) */
	/**
	 * The word aIndex of aText is written as a common word: not in a path or a file name, and in lower case unless it
	 * starts the text or the text is German (its nouns take a capital); a capital elsewhere = a name ("Praia")
	 */
	static boolean commonWord(String aText,List<Tok> aToks,int aIndex,boolean aGerman) {
		Tok aT = aToks.get(aIndex);
		char aBefore = aT.from() > 0 ? aText.charAt(aT.from()-1) : ' ';
		char aAfter = aT.to() < aText.length() ? aText.charAt(aT.to()) : ' ';
		if("/\\_.~-".indexOf(aBefore) >= 0 || "/\\_.~-".indexOf(aAfter) >= 0) {
			return false;
		}
		String aW = aText.substring(aT.from(), aT.to());
		return aIndex == 0 || aGerman || aW.equals(aW.toLowerCase());
	}

	static Mention match(Label aL,List<Tok> aToks) {
		int aK = aL.toks.length;
		int aSpan = aK+3;
		Mention aBest = null;
		for(int p = 0;p < aToks.size();p++) {
			boolean aStem = !"*".equals(aL.lng), aEn = "EN".equals(aL.lng);
			if(FUNCTION_WORDS.contains(aToks.get(p).t)) {
				continue;
			}
			if(!same(aToks.get(p).t, aL.toks[0], aStem, aEn) && (aK == 1 || !same(aToks.get(p).t, aL.toks[aK-1], aStem, aEn))) {
				continue;
			}
			double aGot = 0;
			int aA = Integer.MAX_VALUE, aB = -1;
			Set<Integer> aUsed = new HashSet<Integer>();
			//The words of the label matched, by their place in the label
			int aFirstIn = aK, aLastIn = -1;
			boolean[] aMatched = new boolean[aK];
			for(int i = 0;i < aK;i++) {
				int aAt = -1;
				for(int d = 0;d <= aSpan && aAt < 0;d++) {
					for(int q : new int[] {p+d, p-d}) {
						if(q >= 0 && q < aToks.size() && !aUsed.contains(q) && !FUNCTION_WORDS.contains(aToks.get(q).t) && same(aToks.get(q).t, aL.toks[i], aStem, aEn)) {
							aAt = q;
							break;
						}
					}
				}
				if(aAt >= 0) {
					aUsed.add(aAt);
					aGot += aL.w[i];
					aA = Math.min(aA, aAt);
					aB = Math.max(aB, aAt);
					aMatched[i] = true;
					aFirstIn = Math.min(aFirstIn, i);
					aLastIn = Math.max(aLastIn, i);
				}
			}
			double aCover = aGot/aL.total;
			if(aCover < (aK <= 2 ? 0.999 : 0.66) || aB-aA > aSpan) {
				continue;
			}
			//A word of the label missing inside the mention, another word of the text at its place: not this label ("on
			//the same line" is not "on a new line", "on the time lines" neither: the fact "a NEW line" was given to "Mets
			//la plage sur la même ligne que la couleur"); a word missing at an end of the label, or nothing in its place,
			//still matches ("below all the others" for "above / below all others", "V1 et V2" for "between V1 and V2")
			boolean aMissingInside = false;
			for(int i = aFirstIn+1;i < aLastIn;i++) {
				aMissingInside |= !aMatched[i];
			}
			boolean aOtherInside = false;
			for(int q = aA+1;q < aB;q++) {
				//(a particle in its place does not count: "back in the screen plane" is "the screen plane further back")
				aOtherInside |= !aUsed.contains(q) && aToks.get(q).t.length() > 2 && !FILLERS.contains(aToks.get(q).t) && !FUNCTION_WORDS.contains(aToks.get(q).t);
			}
			if(aMissingInside && aOtherInside) {
				continue;
			}
			double aScore = aGot*aL.factor;
			if(aBest == null || aScore > aBest.score) {
				aBest = new Mention();
				aBest.a = aA;
				aBest.b = aB;
				aBest.label = aL;
				aBest.score = aScore;
				aBest.at = aUsed.stream().mapToInt(Integer::intValue).sorted().toArray();
			}
		}
		return aBest;
	}

	/** The qualification of a task (in English) and of the request it comes from (aRequest: null = the task is the request) */
	Qualification qualify(String aTask,String aRequest,AssistantPlanner.World aWorld) throws Exception {
		return qualify(aTask, aRequest, aWorld, null);
	}

	/**
	 * The same, the mentions of the request whose things are in aCovered left out (a request of several tasks: the things
	 * the English tasks name; only the words the split did not translate into any task are given, said "in the request")
	 */
	Qualification qualify(String aTask,String aRequest,AssistantPlanner.World aWorld,Set<String> aCovered) throws Exception {
		Qualification aQ = new Qualification();
		List<Mention> aMs = new ArrayList<Mention>();
		if(aTask != null) {
			//A task left in the language of the user (the 2B gave "¿Cómo hago una cámara lenta?" back untranslated: no section
			//found) is read with the labels of its language too
			Set<String> aTL = languagesOf(tokens(aTask));
			Set<String> aWith = new HashSet<String>(Set.of("EN"));
			if(aTL.size() < LNGS.length && !aTL.contains("EN")) {
				aWith.addAll(aTL);
			}
			aMs.addAll(link(aTask, aWorld, aWith));
			//A word the split copied from the request into the English task is a word of the user: read in the languages of
			//the request too ("Rendi la spiaggia più fredda, più blu" split into "make the spiaggia colder" / "... bluer":
			//"spiaggia" linked to nothing, the media of the request left out for a request of several tasks, the effect put
			//on the color background, e09 of Gemma 4 E4B); only a mention all of whose words are words of the request,
			//on words no mention of the task holds
			if(aRequest != null && !aRequest.equals(aTask)) {
				Set<String> aRL = new HashSet<String>(languagesOf(tokens(aRequest)));
				aRL.removeAll(aWith);
				if(!aRL.isEmpty() && aRL.size() < LNGS.length) {
					Set<String> aReqWords = new HashSet<String>();
					for(Tok aT : tokens(aRequest)) {
						aReqWords.add(aT.t());
					}
					List<Tok> aTaskToks = tokens(aTask);
					Set<Integer> aHeld = new HashSet<Integer>();
					for(Mention aM : aMs) {
						for(int aAt : aM.at) {
							aHeld.add(aAt);
						}
					}
					for(Mention aM : link(aTask, aWorld, aRL)) {
						if(aM.label == null || !aRL.contains(aM.label.lng)) {
							continue;
						}
						boolean aOk = true;
						for(int aAt : aM.at) {
							if(aHeld.contains(aAt)) {
								aOk = false;
								break;
							}
						}
						if(aOk) {
							for(Tok aT : tokens(aM.surface)) {
								if(!aReqWords.contains(aT.t())) {
									aOk = false;
									break;
								}
							}
						}
						//A common word, as the user writes it (commonWord(): the name of a project "Praia" = beach in
						//Portuguese, x09; "Lac" of ~/Videos/Lac_SBS.mp4 = the lake, m02)
						for(int i = 0;aOk && i < aM.at.length;i++) {
							aOk = commonWord(aTask, aTaskToks, aM.at[i], aRL.contains("DE"));
						}
						if(aOk) {
							aMs.add(aM);
						}
					}
				}
			}
		}
		if(aRequest != null && !aRequest.equals(aTask)) {
			Set<String> aLngs = languagesOf(tokens(aRequest));
			aQ.lngs = aLngs;
			//The uses the tasks name (useOf()): a word of the request for one of them is covered too, whatever its node
			//("Déplace" = the button MoveClipUp, the task "move the clip to the beginning of V2" = the function move: the same
			//action; given to the task "replace the dark wooden board..." as "maybe of this task", it took move_clip 0.98, x13)
			Set<String> aUses = new HashSet<String>();
			if(aCovered != null) {
				for(String aId : aCovered) {
					Node aN = nodes.get(aId);
					String aU = aN == null || !acts(aN) ? null : useOf(aN);
					if(aU != null && !aU.equals("processor")) {
						aUses.add(aU);
					}
				}
			}
			for(Mention aM : link(aRequest, aWorld, aLngs)) {
				if(aCovered != null && (aCovered.contains(aM.label.node.id) || aM.label.node.type.equals("media") || aM.label.node.type.equals("kind")
						|| (acts(aM.label.node) && aUses.contains(useOf(aM.label.node))))) {
					continue;
				}
				aM.ofRequest = true;
				aM.inRequest = aCovered != null;
				aMs.add(aM);
			}
		}
		facts(aQ, aMs);
		return aQ;
	}

	/**
	 * A task of the split corrected by the words of the user: the English task names a thing that acts (a control, a
	 * setting, a function: something with an action) that the request does not say in its language, and the request says
	 * one that no task names: the translation of the model took one for the other ("Ausblendung" = fade out, translated
	 * "fade-in"; "Guarda o projeto" = save, translated "open the project"; "Rendi ... più fredda" = make it cooler,
	 * translated "render"). The word of the task is replaced by the English of the word of the user. Only for a request
	 * of ONE task not in English (its words are then checked by the labels of its own language; with several tasks, the
	 * word of the user may be of a task the split left out: "Cria o projeto Praia com fundo azul e guarda" made the
	 * background "save"), only when the pair is unique (one such thing in the task, one in the request). Null: nothing to
	 * correct
	 */
	String corrected(String aTask,String aRequest,AssistantPlanner.World aWorld) throws Exception {
		if(aTask == null || aRequest == null) {
			return null;
		}
		Set<String> aLngs = languagesOf(tokens(aRequest));
		if(aLngs.isEmpty() || aLngs.contains("EN")) {
			return null;
		}
		List<Mention> aTM = link(aTask, aWorld, Set.of("EN"));
		List<Mention> aRM = link(aRequest, aWorld, aLngs);
		Set<String> aTIds = new HashSet<String>(), aRIds = new HashSet<String>();
		for(Mention aM : aTM) {
			aTIds.add(aM.label.node.id);
		}
		for(Mention aM : aRM) {
			aRIds.add(aM.label.node.id);
		}
		Map<String,Mention> aT = new LinkedHashMap<String,Mention>(), aR = new LinkedHashMap<String,Mention>();
		for(Mention aM : aTM) {
			if(acts(aM.label.node) && !aRIds.contains(aM.label.node.id)) {
				aT.putIfAbsent(aM.label.node.id, aM);
			}
		}
		for(Mention aM : aRM) {
			if(acts(aM.label.node) && !aTIds.contains(aM.label.node.id) && !"EN".equals(aM.label.lng)) {
				aR.putIfAbsent(aM.label.node.id, aM);
			}
		}
		if(aT.size() != 1 || aR.size() != 1) {
			return null;
		}
		Mention aWrong = aT.values().iterator().next(), aRight = aR.values().iterator().next();
		//The same action by two kinds of things = two names of one thing ("open the project" = the function open_project,
		//"Öffne" = the button OpenProject; "volume" = the setting, "leiser" = its direction): not a wrong translation.
		//The same action by the same kind of thing = rivals (fade in / fade out, brighter / darker): corrected
		if(actionOf(aWrong.label.node).equals(actionOf(aRight.label.node)) && !aWrong.label.node.type.equals(aRight.label.node.type)) {
			return null;
		}
		String aEn = gloss(aRight);
		if(aEn == null || aWrong.at == null || aWrong.at.length == 0) {
			return null;
		}
		//Its first word (the places are word indexes) to the end of its last word
		return aTask.substring(0, tokens(aTask).get(aWrong.at[0]).from)+aEn+aTask.substring(aWrong.end);
	}

	/** A thing that does something in the application (an action reached from it): not a media, a kind, a quantity */
	boolean acts(Node aN) {
		return switch(aN.type) {
			case "media", "kind", "amount", "number", "times", "unit", "section", "file" -> false;
			default -> actionOf(aN) != null;
		};
	}

	/**
	 * The request with the English words of its words not in English right after them, for its split ("Fondu d'entrée
	 * [fade in] d'une seconde"): given as a list after the request, they made the split cut "sur la plage" into a task of
	 * its own; null: nothing to add (English, or no word known)
	 */
	String annotated(String aRequest,AssistantPlanner.World aWorld) throws Exception {
		Set<String> aLngs = languagesOf(tokens(aRequest));
		if(aLngs.contains("EN")) {
			return null;
		}
		List<Mention> aMs = link(aRequest, aWorld, aLngs);
		List<int[]> aAt = new ArrayList<int[]>();
		List<String> aG = new ArrayList<String>();
		for(Mention aM : aMs) {
			String aGl = gloss(aM);
			if(aGl == null || "EN".equals(aM.label.lng) || tokens(aGl).stream().map(Tok::t).toList().equals(tokens(aM.surface).stream().map(Tok::t).toList())) {
				continue;
			}
			aAt.add(new int[] {aM.end, aG.size()});
			aG.add(aGl);
		}
		if(aG.isEmpty()) {
			return null;
		}
		aAt.sort((x, y) -> Integer.compare(y[0], x[0]));
		StringBuilder aB = new StringBuilder(aRequest);
		for(int[] aX : aAt) {
			aB.insert(aX[0], " ["+aG.get(aX[1])+"]");
		}
		return aB.toString();
	}

	/** The facts of the mentions, a thing said once (the task first), the quantities derived first */
	void facts(Qualification aQ,List<Mention> aMs) {
		Set<String> aSaid = new HashSet<String>();
		//Quantities: a number or a multiplier next to a unit (in the same text)
		for(Mention aN : aMs) {
			String aT = aN.label.node.type;
			if(!aT.equals("number") && !aT.equals("times")) {
				continue;
			}
			double aV = Double.parseDouble(aN.label.node.id.substring(aN.label.node.id.indexOf(':')+1));
			for(Mention aU : aMs) {
				if(aU.ofRequest != aN.ofRequest || !aU.label.node.type.equals("unit") || Math.abs(aU.a-aN.b) > 3 && Math.abs(aN.a-aU.b) > 3) {
					continue;
				}
				String aUnit = aU.label.node.id.substring(5);
				Double aValue = switch(aUnit) {
					case "turn" -> aV*360;
					case "faster", "speed" -> (double)Math.round(aV*100);
					case "slower" -> (double)Math.round(100/aV);
					default -> null;
				};
				if(aValue == null) {
					continue;
				}
				String aWhat = aUnit.equals("turn") ? fmt(aValue)+" degrees (rotate_3d degrees="+fmt(aValue)+")" : "speed "+fmt(aValue)+" % (Speed)";
				if(aWhat == null) {
					continue;
				}
				String aSurf = aN.a < aU.a ? aN.surface+" ... "+aU.surface : aU.surface+" ... "+aN.surface;
				aQ.actions.merge(aUnit.equals("turn") ? "edit_3d" : "processor", aN.score+aU.score, Double::sum);
				if(aSaid.add("q:"+aWhat)) {
					aQ.quantities.add(new Object[] {aValue, aSurf+" = "+aWhat.replaceAll(" \\(.*", ""), aUnit.equals("turn") ? "degrees" : "speed"});
					aQ.facts.add("\""+aSurf+"\" = "+aWhat);
					aQ.glosses.add("\""+aSurf+"\" = "+aWhat.replaceAll(" \\(.*", ""));
				}
				aN.used = aU.used = true;
				break;
			}
		}
		boolean aSetting = false, aAmount = false;
		for(Mention aM : aMs) {
			aSetting |= aM.label.node.type.equals("direction");
			aAmount |= aM.label.node.type.equals("amount");
		}
		for(Mention aM : aMs) {
			Node aN = aM.label.node;
			if(aM.used || !aSaid.add(aN.id)) {
				continue;
			}
			String aF = fact(aM);
			if(aF != null) {
				aQ.facts.add("\""+aM.surface+"\""+(aM.inRequest ? " (in the request, maybe of this task)" : "")+" = "+aF);
				String aG = gloss(aM);
				if(aG != null && aM.ofRequest) {
					aQ.glosses.add("\""+aM.surface+"\" = "+aG);
				}
			}
			String aAct = actionOf(aN);
			if(aAct != null) {
				aQ.actions.merge(aAct, aM.score, Double::sum);
			}
			aQ.mentions.add(aM);
		}
		if(aSetting && !aAmount) {
			aQ.facts.add("how much: not said = \"clearly\" (the usual change)");
		}
		while(aQ.facts.size() > 8) {
			aQ.facts.remove(aQ.facts.size()-1);
		}
	}

	/**
	 * The use a node is for, finer than its action: an effect by its processor (every effect is the action processor: "mais
	 * vivo" of the request is not covered by a task "warmer"); the creation of a project apart from a save, as
	 * AssistantPlanner.onceKey() ("guarda" of "Cria o projeto Praia com fundo azul e guarda" is not covered by the task
	 * "create a project named Praia"); "processor" alone: an effect not said; null: no action
	 */
	String useOf(Node aN) {
		String aA = actionOf(aN);
		if("processor".equals(aA)) {
			List<Node> aCur = List.of(aN);
			for(int aD = 0;aD < 3 && !aCur.isEmpty();aD++) {
				List<Node> aNext = new ArrayList<Node>();
				for(Node aX : aCur) {
					if(aX.props.containsKey("processor")) {
						return "proc:"+aX.props.get("processor");
					}
					if(aX.id.startsWith("proc:")) {
						return aX.id;
					}
					aNext.addAll(out(aX, "of"));
				}
				aCur = aNext;
			}
			return aA;
		}
		if("save_project".equals(aA) && aN.id.equals("fn:new_project")) {
			return "new_project";
		}
		return aA;
	}

	/** The action a node is for: along does / of / is / uses, at most 4 steps */
	String actionOf(Node aN) {
		List<Node> aCur = List.of(aN);
		for(int aD = 0;aD < 4 && !aCur.isEmpty();aD++) {
			List<Node> aNext = new ArrayList<Node>();
			for(Node aX : aCur) {
				if(aX.type.equals("action")) {
					return aX.name;
				}
				aNext.addAll(out(aX, null));
			}
			aCur = aNext;
		}
		return null;
	}

	/** The thing a mention names, said for the model (null: nothing to say) */
	String fact(Mention aM) {
		Node aN = aM.label.node;
		String aAct = actionOf(aN);
		String aTo = aAct == null ? "" : " -> action "+aAct;
		String aMeans = aN.props.get("means");
		switch(aN.type) {
			case "media": {
				return "the media "+describe(aM.ents);
			}
			case "kind": {
				if(aM.ents.isEmpty() || aM.namedToo) {
					return null;
				}
				return "a "+aN.id.substring(5)+": "+describe(aM.ents);
			}
			case "control": {
				String aPlace = aN.props.getOrDefault("place", "the main toolbar");
				String aWhere = aN.name.startsWith("\"") ? "the button "+aN.name+" of "+aPlace : "\""+aN.name+"\" of "+aPlace;
				return (aMeans != null ? aMeans+": " : "")+aWhere+" (key "+aN.id.substring(8)+")"+aTo;
			}
			case "direction": {
				Node aS = out(aN, "of").get(0);
				return (aMeans != null ? aMeans : aN.name)+": "+aN.props.get("value")+" "+aS.name+" (setting "+aS.id.substring(8)
						+" of the effect "+aS.props.get("processor")+")"+aTo;
			}
			case "end": {
				Node aS = out(aN, "of").get(0);
				return (aMeans != null ? aMeans+": " : "")+aS.name+" (setting "+aS.id.substring(8)+" of the effect "
						+aS.props.get("processor")+") to its end, value "+aN.props.get("value")+aTo;
			}
			case "setting": {
				return "the setting "+aN.name+" ("+aN.id.substring(8)+") of the effect "+aN.props.get("processor")+aTo;
			}
			case "processor": {
				return "the effect "+aN.name+(aN.text.isEmpty() ? "" : " ("+aN.text+")")+aTo;
			}
			case "value": {
				//The function it is a value of, with what it does ("a somersault": the axis of a turn of the clip)
				List<Node> aFns = out(aN, "of");
				String aFn = aFns.isEmpty() ? "" : " of "+aFns.get(0).name+"() = "+aFns.get(0).text;
				return (aMeans != null ? aMeans+": " : "")+aN.props.get("type")+" \""+aN.name+"\""
						+(aN.text.isEmpty() ? "" : " ("+aN.text+")")+aFn+aTo;
			}
			case "function": {
				return (aMeans != null ? aMeans+": " : "")+aN.name+"() ("+aN.text+")"+aTo;
			}
			case "action": {
				return "action "+aN.name+" ("+aN.text+")";
			}
			case "amount": {
				return "how much: \""+aN.id.substring(7)+"\"";
			}
			case "unit": {
				return switch(aN.id.substring(5)) {
					case "faster" -> "faster: speed above 100 % (Speed)";
					case "slower" -> "slower: speed below 100 % (Speed)";
					case "slow motion" -> "slow motion: speed 50 % (Speed)";
					default -> null;
				};
			}
			default:
				return null;
		}
	}

	/** The English words of a mention for the split of the request ("Einblendung" = fade in), null: none */
	String gloss(Mention aM) {
		Node aN = aM.label.node;
		if(aN.type.equals("kind") || aN.type.equals("media")) {
			//The names of the things: translated by the model
			return null;
		}
		//The first English word of the user for it (vocabulary.md: "black and white", not its explanation)
		if(aN.props.containsKey("en")) {
			return aN.props.get("en");
		}
		String aMeans = aN.props.get("means");
		return switch(aN.type) {
			case "control", "direction", "end", "value", "function" -> aMeans != null ? aMeans : aN.name;
			case "processor" -> aN.name;
			case "amount" -> aN.id.substring(7);
			case "unit" -> aN.id.substring(5);
			default -> null;
		};
	}

	static String describe(List<AssistantPlanner.Ent> aEnts) {
		List<String> aL = new ArrayList<String>();
		AssistantPlanner.Ent aMedia = null;
		List<String> aOn = new ArrayList<String>();
		for(AssistantPlanner.Ent aE : aEnts) {
			if(aE.line == null) {
				if(aMedia != null) {
					aL.add(one(aMedia, aOn));
				}
				aMedia = aE;
				aOn = new ArrayList<String>();
			}
			else {
				aOn.add(String.format(Locale.ROOT, "%s %.1f-%.1f s", aE.line, aE.start, aE.end));
			}
		}
		if(aMedia != null) {
			aL.add(one(aMedia, aOn));
		}
		if(aL.size() > 3) {
			return String.join("; ", aL.subList(0, 3))+"; ...";
		}
		return String.join("; ", aL);
	}

	static String one(AssistantPlanner.Ent aM,List<String> aOn) {
		return aM.name+" ("+aM.kind+(aOn.isEmpty() ? ", only in the library" : ", clip on "+String.join(", ", aOn))+")";
	}

	// ------------------------------------------------------------------ the documentation: the base of the help and of the actions

	/**
	 * A section of the documentation (distrib/Assistant/*.md) as a node of the graph: the things it describes (help keys,
	 * processors, settings, gestures written in it), its words. The same linking of the words of a request gives the
	 * facts of a task (facts()) and the sections to read to answer it or to do it (retrieve()): the help and the actions
	 * share one base, from the general (the Quick Start, the introduction of a file) to the specific (a setting).
	 */
	static class Doc {
		String id, file, heading;
		int len;
		final Map<String,Integer> tf = new HashMap<String,Integer>();
		final Set<String> heads = new HashSet<String>();
		final Set<String> describes = new LinkedHashSet<String>();
	}

	final List<Doc> docs = new ArrayList<Doc>();
	final Map<String,Integer> docDf = new HashMap<String,Integer>();
	//How many sections describe each node (a node written everywhere, select_clip, tells little)
	final Map<String,Integer> describedBy = new HashMap<String,Integer>();
	double docAvg = 1;

	/** The gestures of the assistant written in the documentation -> the action of the planner they do */
	static final Map<String,String> GESTURE_ACTIONS = Map.ofEntries(Map.entry("add_processor", "processor"),
			Map.entry("edit_3d_clip", "edit_3d"), Map.entry("edit_3d_model", "edit_3d"), Map.entry("save_project_as", "save_project"),
			Map.entry("redo", "undo"), Map.entry("add_line", "add_to_timeline"), Map.entry("select_line", "add_to_timeline"),
			Map.entry("set_value", "processor"));

	//Words of a question that say nothing of its subject
	static final Set<String> QUESTION_WORDS = Set.of("how", "what", "why", "where", "when", "which", "who", "do", "does", "did",
			"i", "you", "can", "could", "my", "me", "is", "are", "be", "this", "that", "explain", "please", "there", "in", "on", "use",
			"with", "3denlive", "application", "software",
			//Verbs of any request ("make", "add" were in the headings of many sections)
			"make", "add", "get", "put", "set", "change", "have", "want", "need", "see", "give", "mean", "means", "for");

	void addSections(List<AssistantDocs.Section> aAll) {
		Pattern aTick = Pattern.compile("`([^`]+)`");
		Pattern aCamel = Pattern.compile("\\b([A-Z][a-z]+(?:[A-Z][a-z0-9]+)+)\\b");
		long aTotal = 0;
		for(AssistantDocs.Section aS : aAll) {
			//The vocabulary is read by the graph, not an answer: its tables in 6 languages matched every request
			if(aS.file.equals(VOCABULARY)) {
				continue;
			}
			Doc aD = new Doc();
			aD.id = aS.id;
			aD.file = aS.file;
			aD.heading = aS.heading;
			Node aN = node("section:"+aS.id, "section", aS.file+" | "+aS.heading);
			aN.props.put("file", aS.file);
			aN.sources.add(aS.file);
			edge(aN.id, "part_of", "file:"+aS.file);
			node("file:"+aS.file, "file", aS.file);
			//What it describes: the help keys, processors, settings, gestures written in it
			Set<String> aFound = new LinkedHashSet<String>();
			Matcher aM = aTick.matcher(aS.text);
			while(aM.find()) {
				for(String aW : aM.group(1).split("[\\s=<>|,]+")) {
					aFound.add(aW);
				}
			}
			aM = aCamel.matcher(aS.text+" "+aS.heading);
			while(aM.find()) {
				aFound.add(aM.group(1));
			}
			for(String aW : aFound) {
				for(String aPre : new String[] {"control:", "setting:", "proc:", "action:", "fn:"}) {
					if(nodes.containsKey(aPre+aW)) {
						aD.describes.add(aPre+aW);
					}
				}
				if(GESTURE_ACTIONS.containsKey(aW)) {
					aD.describes.add("action:"+GESTURE_ACTIONS.get(aW));
				}
			}
			for(String aT : aD.describes) {
				edge(aN.id, "describes", aT);
				describedBy.merge(aT, 1, Integer::sum);
			}
			//Its words, the words of its heading apart (they say what it holds)
			for(Tok aT : tokens(aS.text)) {
				aD.tf.merge(aT.t, 1, Integer::sum);
				aD.len++;
			}
			//The introduction of a file is its general part: its heading = the title of the file ("Quick Start: the basic
			//concepts and actions to begin" for "how do I start?", which found the start time of a clip)
			String aHead = "Introduction".equals(aS.heading) && aS.title != null ? aS.title : aS.heading;
			for(Tok aT : tokens(aHead+" "+aS.file.replace(".md", "").replace('-', ' '))) {
				aD.heads.add(aT.t);
			}
			for(String aT : aD.tf.keySet()) {
				docDf.merge(aT, 1, Integer::sum);
			}
			aTotal += aD.len;
			docs.add(aD);
		}
		docAvg = docs.isEmpty() ? 1 : Math.max(1, aTotal/(double)docs.size());
	}

	/**
	 * The sections of the documentation for a task (in English) and its request: the things their words name (the
	 * mentions of the graph, in the 6 languages, with the things they lead to: a direction -> its setting -> its
	 * processor -> its action) described by a section, plus the words of the task in its text (BM25, its heading counted
	 * thrice); the best ones up to aMaxChars characters, at most aMax; ids of AssistantDocs.sections()
	 */
	List<String> retrieve(String aTask,String aRequest,AssistantPlanner.World aWorld,int aMaxChars,int aMax) throws Exception {
		Map<String,Double> aW = new HashMap<String,Double>();
		Qualification aQ = qualify(aTask, aRequest, aWorld);
		for(Mention aM : aQ.mentions) {
			//The words of the request itself count half when the task gives them in English ("mudo" = I change, read "mute")
			spread(aM.label.node, aM.ofRequest && aTask != null ? aM.score/2 : aM.score, aW, 0);
		}
		for(Object[] aQt : aQ.quantities) {
			aW.merge("degrees".equals(aQt[2]) ? "action:edit_3d" : "proc:Speed", 3.0, Double::sum);
		}
		List<String> aQuery = new ArrayList<String>();
		for(String aText : new String[] {aTask, aRequest}) {
			if(aText == null) {
				continue;
			}
			for(Tok aT : tokens(aText)) {
				boolean aCommon = FUNCTION_WORDS.contains(aT.t);
				for(Set<String> aL : LANGUAGE_WORDS.values()) {
					aCommon |= aL.contains(aT.t);
				}
				if(!aCommon && !FILLERS.contains(aT.t) && !QUESTION_WORDS.contains(aT.t) && !aQuery.contains(aT.t)) {
					aQuery.add(aT.t);
				}
			}
		}
		double aN = docs.size();
		List<Object[]> aScored = new ArrayList<Object[]>();
		for(Doc aD : docs) {
			double aG = 0;
			for(String aT : aD.describes) {
				Double aX = aW.get(aT);
				if(aX != null) {
					aG += aX*Math.log(1+aN/describedBy.getOrDefault(aT, 1));
				}
			}
			//A section that describes many things is about each of them less (the recipe of a placement writes the fields of
			//the fades too)
			aG /= Math.sqrt(Math.max(1, aD.describes.size()/3.0));
			double aL = 0;
			for(String aQt : aQuery) {
				int aF = 0;
				for(Map.Entry<String,Integer> aE : aD.tf.entrySet()) {
					if(same(aE.getKey(), aQt, true, true)) {
						aF += aE.getValue();
					}
				}
				boolean aHead = false;
				for(String aH : aD.heads) {
					aHead |= same(aH, aQt, true, true);
				}
				if(aF == 0 && !aHead) {
					continue;
				}
				double aIdf = Math.log(1+(aN-docDf.getOrDefault(aQt, 0)+0.5)/(docDf.getOrDefault(aQt, 0)+0.5));
				double aTf = aF*(1.2+1)/(aF+1.2*(0.25+0.75*aD.len/docAvg));
				aL += aIdf*(aTf+(aHead ? 2 : 0));
			}
			double aScore = aG+aL;
			if(aScore > 0) {
				aScored.add(new Object[] {aD, aScore});
			}
		}
		aScored.sort((x, y) -> Double.compare((Double)y[1], (Double)x[1]));
		if(Boolean.getBoolean("tde.ragDebug")) {
			System.out.println("query "+aQuery+" nodes "+aW);
			for(int i = 0;i < Math.min(12, aScored.size());i++) {
				Doc aD = (Doc)aScored.get(i)[0];
				System.out.println(String.format("  %.2f %s | %s", (Double)aScored.get(i)[1], aD.file, aD.heading));
			}
		}
		List<String> aIds = new ArrayList<String>();
		int aChars = 0;
		Map<String,AssistantDocs.Section> aById = new HashMap<String,AssistantDocs.Section>();
		for(AssistantDocs.Section aS : AssistantDocs.sections()) {
			aById.put(aS.id, aS);
		}
		double aTop = aScored.isEmpty() ? 0 : (Double)aScored.get(0)[1];
		for(Object[] aX : aScored) {
			Doc aD = (Doc)aX[0];
			AssistantDocs.Section aS = aById.get(aD.id);
			//Far below the best: not about it
			if(aS == null || (Double)aX[1] < aTop*0.25 || aIds.size() >= aMax) {
				continue;
			}
			if(aChars+aS.text.length() > aMaxChars && !aIds.isEmpty()) {
				continue;
			}
			aIds.add(aD.id);
			aChars += aS.text.length();
		}
		return aIds;
	}

	/** The weight of a node named by the words, given on to the things it leads to (halved at each step, 2 steps) */
	void spread(Node aN,double aScore,Map<String,Double> aW,int aDepth) {
		aW.merge(aN.id, aScore, Double::sum);
		if(aDepth == 0) {
			//Down too, one step: what does it (an action named: its button, its processors; "generate music with the AI" =
			//the button AI, whose section lists the tools)
			for(Edge aE : edges) {
				if(aE.o().equals(aN.id) && (aE.p().equals("does") || aE.p().equals("of")) && nodes.containsKey(aE.s())) {
					aW.merge(aE.s(), aScore/2, Double::sum);
				}
			}
		}
		if(aDepth >= 2) {
			return;
		}
		for(Node aO : out(aN, null)) {
			if(!aO.type.equals("section") && !aO.type.equals("file")) {
				spread(aO, aScore/2, aW, aDepth+1);
			}
		}
	}

	// ------------------------------------------------------------------ export

	/** The graph in RDF Turtle with SKOS labels (readable by rdflib, semantica, any RDF tool) */
	String turtle() {
		StringBuilder aB = new StringBuilder();
		aB.append("@prefix tde: <https://3denlive.com/kg#> .\n@prefix skos: <http://www.w3.org/2004/02/skos/core#> .\n")
				.append("@prefix rdfs: <http://www.w3.org/2000/01/rdf-schema#> .\n\n");
		for(Node aN : nodes.values()) {
			aB.append(uri(aN.id)).append(" a tde:").append(cap(aN.type));
			if(aN.name != null) {
				aB.append(" ;\n  skos:prefLabel ").append(lit(aN.name, "en"));
			}
			for(Label aL : aN.labels) {
				aB.append(" ;\n  skos:altLabel ").append(lit(aL.text, aL.lng.toLowerCase()));
			}
			if(!aN.text.isEmpty()) {
				aB.append(" ;\n  rdfs:comment ").append(lit(aN.text, "en"));
			}
			for(Map.Entry<String,String> aP : aN.props.entrySet()) {
				aB.append(" ;\n  tde:").append(aP.getKey()).append(" ").append(lit(aP.getValue(), null));
			}
			for(String aS : aN.sources) {
				aB.append(" ;\n  tde:source ").append(lit(aS, null));
			}
			for(Edge aE : edges) {
				if(aE.s().equals(aN.id)) {
					aB.append(" ;\n  tde:").append(aE.p()).append(" ").append(uri(aE.o()));
				}
			}
			aB.append(" .\n\n");
		}
		return aB.toString();
	}

	static String uri(String aId) {
		return "<https://3denlive.com/kg#"+java.net.URLEncoder.encode(aId, java.nio.charset.StandardCharsets.UTF_8).replace("+", "%20")+">";
	}

	static String cap(String aS) {
		return Character.toUpperCase(aS.charAt(0))+aS.substring(1);
	}

	static String lit(String aS,String aLng) {
		return "\""+aS.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", " ")+"\""+(aLng == null ? "" : "@"+aLng);
	}

	/** The sizes of the graph, for the log */
	String stats() {
		Map<String,Integer> aT = new java.util.TreeMap<String,Integer>();
		for(Node aN : nodes.values()) {
			aT.merge(aN.type, 1, Integer::sum);
		}
		Map<String,Integer> aL = new java.util.TreeMap<String,Integer>();
		for(Label aX : labels) {
			aL.merge(aX.lng, 1, Integer::sum);
		}
		return nodes.size()+" nodes "+aT+", "+edges.size()+" edges, "+labels.size()+" labels "+aL;
	}

	/** AssistantGraph [out.ttl] [text...]: the sizes, the graph in Turtle, the qualification of each text */
	public static void main(String[] aArgs) throws Exception {
		AssistantGraph aG = get();
		System.out.println(aG.stats());
		int i = 0;
		if(aArgs.length > 0 && aArgs[0].endsWith(".ttl")) {
			java.nio.file.Files.writeString(new File(aArgs[0]).toPath(), aG.turtle());
			i = 1;
		}
		for(;i < aArgs.length;i++) {
			//"request|English task"
			String[] aTR = aArgs[i].split("\\|");
			Qualification aQ = aG.qualify(null, aTR[0], null);
			System.out.println("\n> "+aArgs[i]+"  "+aQ.lngs);
			List<String> aR = aG.retrieve(aTR.length > 1 ? aTR[1] : null, aTR[0], null, 7000, 6);
			for(String aId : aR) {
				for(Doc aD : aG.docs) {
					if(aD.id.equals(aId)) {
						System.out.println("  "+aId+" "+aD.file+" | "+aD.heading);
					}
				}
			}
			System.out.println(aQ.text()+"\nglosses: "+aQ.glosses+"\nactions: "+aQ.actions);
		}
	}
}
