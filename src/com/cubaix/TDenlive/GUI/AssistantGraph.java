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
		//A label of a glossary (glossary-<lng>.md): the words that make its meaning the more probable (folded), the place of
		//its meaning among the meanings of the same words in its file (0 = the usual one)
		Set<String> cues = Set.of();
		int rank = 0;
		//A label of a glossary for a notion that does nothing in the application (a clip, the frame rate, a light wood):
		//its mention gives no fact and no action (only a definition for the help), but it still takes its words, so that
		//another meaning of the same words is not said ("bois clair" is not "brighter")
		boolean helpOnly;
		//A meaning read only when one of its context words is in the text (Context starting with "!": "fond vert" is the
		//green screen to remove only with "enlever", "supprimer"...; "ajoute un fond vert" stays a background and its color)
		boolean needsCue;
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

	//The French "son" right before a word is "his / its" ("pendant son clip", "baisse son volume"), never the sound, which
	//is said with a determiner ("le son", "du son", "piste son") or alone at the end ("une vidéo sans son"); the Spanish "son"
	//is "are" ("los colores son apagados"): the kind sound was found in both and given as a fact
	static final Set<String> SOUND_DETERMINERS = words("le", "du", "au", "un", "ce", "cet", "mon", "ton", "notre", "votre", "leur",
			"leurs", "les", "des", "aux", "ces", "piste", "pistes");
	/** A word of a text that names nothing: an interrogative, the possessive "son" */
	//Words between a sound and its owner ("the sound of the video", "le son de la vidéo", "der Ton des Videos"...)
	static final Set<String> OF_WORDS = Set.of("of", "the", "this", "that", "de", "du", "la", "le", "l", "des", "der", "dem",
			"von", "vom", "del", "della", "dello", "dell", "di", "el", "il", "lo", "do", "da", "dos", "das", "o", "a", "cette", "ce");

	static boolean namesNothing(List<Tok> aToks,int q) {
		String aT = aToks.get(q).t;
		if(FUNCTION_WORDS.contains(aT)) {
			return true;
		}
		if(aT.equals("son") && q+1 < aToks.size() && aToks.get(q+1).from()-aToks.get(q).to() <= 1) {
			return q == 0 || !SOUND_DETERMINERS.contains(aToks.get(q-1).t);
		}
		return false;
	}

	//Frequent words of each language: the languages of a text (the labels of another language are not tried: "dos" is two
	//in Spanish and "of the" in Portuguese)
	static final Map<String,Set<String>> LANGUAGE_WORDS = Map.of(
			//(the words of a question too: "Was bedeutet Parallaxe?" had none of them, its answer was given in English)
			"EN", words("the", "a", "an", "of", "to", "in", "on", "at", "and", "it", "its", "with", "make", "add", "put", "this", "is", "from", "into", "as", "than", "for", "by", "left", "right", "top", "bottom",
					"what", "how", "does", "mean", "means", "can", "i", "my", "why", "where", "which", "are", "should", "would"),
			"FR", words("le", "la", "les", "l", "un", "une", "des", "de", "du", "d", "au", "aux", "et", "sur", "dans", "pour", "avec", "mets", "rends", "fais", "ajoute", "plus", "est", "en",
					"comment", "pourquoi", "quoi", "signifie", "veut", "dire", "je", "mon", "ma", "mes", "ce", "qu", "puis", "peux", "faut",
					"gauche", "droite", "haut", "bas", "coin"),
			"DE", words("der", "die", "das", "den", "dem", "ein", "eine", "einen", "und", "mit", "auf", "im", "am", "zu", "mach", "füge", "fuge", "hinzu", "ist", "es", "von",
					"was", "wie", "warum", "wo", "bedeutet", "heisst", "ich", "kann", "man", "mein", "meine", "nicht", "bitte", "welche", "wozu",
					"links", "rechts", "oben", "unten", "ecke", "lass", "lege", "kannst", "machen", "mache", "losche", "setze", "schneide"),
			"ES", words("el", "la", "los", "las", "un", "una", "del", "de", "al", "y", "en", "con", "por", "para", "pon", "haz", "añade", "anade", "más", "mas", "es",
					"puedo", "hago", "pongo", "quiero", "donde", "cual", "esto", "hacer", "significa",
					"izquierda", "derecha", "arriba", "abajo", "esquina", "ponlo", "ponla"),
			"IT", words("il", "lo", "la", "i", "gli", "le", "un", "una", "di", "del", "della", "e", "con", "per", "nel", "nella", "metti", "aggiungi", "fai", "più", "piu",
					"cosa", "come", "perche", "dove", "posso", "faccio", "metto", "voglio", "vuol", "questo", "significa",
					"nell", "nello", "alla", "al", "sul", "sulla", "dal", "dalla", "sinistra", "destra", "alto", "basso", "angolo", "mettilo", "mettila", "rendi"),
			"PT", words("o", "a", "os", "as", "um", "uma", "do", "da", "dos", "das", "no", "na", "e", "com", "para", "em", "põe", "poe", "adiciona", "faz", "mais", "cria",
					"onde", "posso", "faco", "ponho", "quero", "isso", "voce", "nao", "significa",
					"esquerda", "direita", "cima", "baixo", "canto", "coloca", "torna"));

	//The words of the sound itself (folded), last word of a mention whose sound another thing owns
	static final Set<String> SOUND_WORDS = Set.of("sound", "audio", "son", "som", "ton", "sonido", "suono");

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
		//The ligatures ("œil" was read "il")
		if(aC == 'œ' || aC == 'Œ') {
			return "oe";
		}
		if(aC == 'æ' || aC == 'Æ') {
			return "ae";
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

	/**
	 * The same for the expression of a glossary, read as written: its words or their inflections only (English: -s, -es,
	 * -d, -ed, -ing; the other languages: endings of at most 3 letters on both sides, the conjugations of a verb; the head
	 * of a compound in German only): "colors" is not "colorize", "Bilder" not "Bilderrahmen", "remplace" not "place"
	 */
	//The endings of the conjugations and plurals of French, German, Spanish, Italian and Portuguese ("enlève" / "enlever",
	//"togli" / "togliere"), not of derived words ("modèle" is not "modeleur")
	static final Set<String> INFLECTIONS = Set.of("", "a", "e", "i", "o", "s", "x", "n", "r", "t", "z", "as", "es", "os", "is", "er",
			"ez", "ar", "ir", "en", "an", "on", "ns", "et", "te", "ta", "to", "ai", "ei", "ent", "are", "ere", "ire", "ate", "ete", "ite",
			"ado", "ido", "ada", "ida", "ons", "ais", "ait", "iez", "ano", "ono", "ati", "iti", "st", "ste", "ten");
	//The ends of the verbs in -ar / -are after the root a noun shares ("colore|ar" / "colore|s", "color|are" / "color|i")
	static final Set<String> PLURAL_NOT_VERB = Set.of("ar", "ear", "are");
	static boolean sameStrict(String aText,String aLabel,boolean aEnglish,boolean aGerman) {
		if(aText.equals(aLabel)) {
			return true;
		}
		if(!same(aText, aLabel, true, aEnglish)) {
			return false;
		}
		int aP = 0;
		while(aP < aText.length() && aP < aLabel.length() && aText.charAt(aP) == aLabel.charAt(aP)) {
			aP++;
		}
		String aRt = aText.substring(aP), aRl = aLabel.substring(aP);
		if(aEnglish) {
			Set<String> aInfl = Set.of("", "s", "es", "d", "ed", "ing", "e");
			return aP >= 3 && aInfl.contains(aRt) && aInfl.contains(aRl);
		}
		//A plural of a noun is not a form of the verb of the same root: "colores" (the colors) is not "colorear", "colori" not
		//"colorare", "les coupes" not "couper" (the facts said "colorize by AI" for "desatura un poco los colores"). Only
		//against the verbs in -ar / -are / -er, whose imperatives never end so ("corta", "taglia", "coupe"); the imperatives
		//of the other verbs do ("agrandis", "réduis", "aggiungi"), and the second person of a verb ("tu coupes") is rare in
		//a request
		if(!aGerman && ((aRt.equals("s") || aRt.equals("es")) && PLURAL_NOT_VERB.contains(aRl) || aRt.equals("s") && aRl.equals("r") && aP > 0 && aText.charAt(aP-1) == 'e'
				|| aRt.equals("i") && aRl.equals("are"))) {
			return false;
		}
		if(aP >= Math.min(aText.length(), aLabel.length())-1 && aP >= 3 && INFLECTIONS.contains(aRt) && INFLECTIONS.contains(aRl)) {
			return true;
		}
		return aGerman && aText.endsWith(aLabel) && aLabel.length() >= 5;
	}

	/**
	 * The language of a text (EN, FR...) when one only is the most likely, else null; a tie of the frequent words is
	 * decided by the letters only one language of the tie writes (ß ä ö ü: German, ñ ¿ ¡: Spanish, ã õ: Portuguese...)
	 */
	static String languageOf(String aText) {
		Set<String> aL = languagesOf(aText);
		if(aL.size() > 1 && aText != null) {
			Set<String> aBy = new LinkedHashSet<String>();
			for(Map.Entry<String,String> aE : LETTERS.entrySet()) {
				if(aL.contains(aE.getKey()) && aText.toLowerCase(Locale.ROOT).chars().anyMatch(c -> aE.getValue().indexOf(c) >= 0)) {
					aBy.add(aE.getKey());
				}
			}
			if(aBy.size() == 1) {
				return aBy.iterator().next();
			}
		}
		return aL.size() == 1 ? aL.iterator().next() : null;
	}
	//The letters of a language that the others of the 6 seldom write
	static final Map<String,String> LETTERS = Map.of("DE", "ßäöü", "ES", "ñ¿¡", "PT", "ãõ", "FR", "èêëîïôûùœ", "IT", "ìò");

	/** The languages of a text: those whose frequent words it holds the most (all when none) */
	/**
	 * The languages of a text by its words, without its paths of files and its quoted texts: the words of a name are not
	 * the language of the user ("Add the video ~/Videos/Les 50 ans de la station du Corbier en Savoie.mp4 to the time line"
	 * read as French)
	 */
	static Set<String> languagesOf(String aText) {
		if(aText == null) {
			return languagesOf(new ArrayList<Tok>());
		}
		String aT = aText.replaceAll("(~|/|[A-Za-z]:\\\\)[^\\s\"]*(\\s+[^\\s\"]*)*?\\.[A-Za-z0-9]{2,4}\\b", " ")
				.replaceAll("[\"«“][^\"»”]*[\"»”]", " ");
		return languagesOf(tokens(aT));
	}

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
		for(String aLng : GLOSSARIES ? LNGS : new String[0]) {
			aG.addGlossary(aLng, AssistantDocs.read(glossaryFile(aLng)));
		}
		//The units of the user: what they set
		for(String aU : List.of("unit:faster", "unit:slower", "unit:speed", "unit:slow motion")) {
			aG.edge(aU, "of", "proc:Speed");
		}
		aG.edge("unit:turn", "of", "fn:Clip.rotate_3d");
		for(Label aL : aG.labels) {
			aL.helpOnly = GLOSSARY.equals(aL.source) && "concept".equals(aL.node.type) && aG.actionOf(aL.node) == null;
		}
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
				//An effect the planner does not set (proc:ColorAdapter, proc:Framing): a processor all the same, done by the
				//action processor (typed "proc" before, without action: "adapt the reds for the anaglyph" gave no fact)
				aN = aType.equals("proc") ? node(aId, "processor", aId.substring(5)) : node(aId, aType, aCells[0]);
				if(aType.equals("proc")) {
					edge(aN.id, "does", "action:processor");
				}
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

	/** The glossary of a language: distrib/Assistant/glossary-<lng>.md */
	static String glossaryFile(String aLng) {
		return "glossary-"+aLng.toLowerCase(Locale.ROOT)+".md";
	}

	/**
	 * The rows of the tables of a glossary (glossary-<lng>.md): | Terms | Meaning | Context | Graph | Definition |, the 4th
	 * column named "Graph". Each row = one meaning of its terms in that language: its terms become labels of the node of
	 * the Graph column (a thing of the application, or a concept "concept:<id>", "concept:<id> > <node>" = the concept is
	 * done by that node, e.g. an action), with the context words that make that meaning the more probable and its rank
	 * among the meanings of the same term in the file (0 = the usual one); the definition and the meaning are kept on the
	 * node per language (def.<LNG>, meaning.<LNG>; the English ones "def" and the name of a concept)
	 */
	void addGlossary(String aLng,String aText) {
		if(aText == null) {
			return;
		}
		String[] aCols = null;
		Map<String,Integer> aSeen = new HashMap<String,Integer>();
		for(String aLine : aText.split("\n")) {
			if(!aLine.startsWith("|")) {
				aCols = null;
				continue;
			}
			String[] aCells = aLine.substring(1).split("\\|", -1);
			for(int i = 0;i < aCells.length;i++) {
				aCells[i] = aCells[i].trim();
			}
			if(aCols == null) {
				aCols = aCells;
				continue;
			}
			if(aCells.length < 5 || aCells[0].startsWith("---") || aCols.length < 5 || !aCols[3].equalsIgnoreCase("Graph")) {
				continue;
			}
			String aGraph = aCells[3].replace("`", "").trim();
			if(aGraph.isEmpty()) {
				continue;
			}
			String aTarget = null;
			int aGt = aGraph.indexOf('>');
			if(aGt > 0) {
				aTarget = aGraph.substring(aGt+1).trim();
				aGraph = aGraph.substring(0, aGt).trim();
			}
			Node aN = nodes.get(aGraph);
			if(aN == null) {
				if(!aGraph.startsWith("concept:")) {
					//A thing of the application that does not exist (a typo, a key renamed): said, the row left out
					System.err.println("Assistant glossary "+glossaryFile(aLng)+": unknown node "+aGraph+" ("+aCells[0]+")");
					continue;
				}
				aN = node(aGraph, "concept", aCells[1]);
			}
			if(aTarget != null && !aTarget.isEmpty()) {
				if(nodes.containsKey(aTarget)) {
					edge(aN.id, "is", aTarget);
				}
				else {
					System.err.println("Assistant glossary "+glossaryFile(aLng)+": unknown node "+aTarget+" ("+aCells[0]+")");
				}
			}
			aN.sources.add(glossaryFile(aLng));
			aN.props.putIfAbsent("meaning."+aLng, aCells[1]);
			aN.props.putIfAbsent("def."+aLng, aCells[4]);
			if("EN".equals(aLng)) {
				aN.props.putIfAbsent("def", aCells[4]);
				aN.props.putIfAbsent("meaning", aCells[1]);
				if("concept".equals(aN.type)) {
					aN.name = aCells[1];
				}
			}
			Set<String> aCues = new HashSet<String>();
			boolean aNeeds = aCells[2].startsWith("!");
			for(String aC : aCells[2].replaceFirst("^!", "").split(",")) {
				if(aC.trim().startsWith("@")) {
					//A kind of thing named in the text ("@effect": a mention of an effect or of one of its settings)
					aCues.add(aC.trim().toLowerCase(Locale.ROOT));
					continue;
				}
				for(Tok aT : tokens(aC)) {
					if(!FILLERS.contains(aT.t) && aT.t.length() > 1) {
						aCues.add(aT.t);
					}
				}
			}
			for(String aW : aCells[0].split(",")) {
				String aTerm = aW.trim();
				if(aTerm.isEmpty()) {
					continue;
				}
				String aKey = String.join(" ", tokens(aTerm).stream().map(Tok::t).toList());
				int aRank = aSeen.getOrDefault(aKey, 0);
				aSeen.put(aKey, aRank+1);
				int aBefore = aN.labels.size();
				label(aN, aLng, aTerm, GLOSSARY, 1.1);
				if(aN.labels.size() > aBefore) {
					Label aL = aN.labels.get(aN.labels.size()-1);
					aL.cues = aCues;
					aL.rank = aRank;
					aL.needsCue = aNeeds;
				}
			}
		}
	}
	static final String GLOSSARY = "glossary";
	//The kinds of things a context "@<kind>" of a glossary stands for
	static final Map<String,Set<String>> CUE_TYPES = Map.of(
			"effect", Set.of("processor", "setting", "direction", "end"),
			"thing", Set.of("media", "kind"));
	//The glossaries of the user's words read (-Dtde.assistantGlossary=off: the vocabulary alone, to measure them)
	static final boolean GLOSSARIES = !"off".equals(System.getProperty("tde.assistantGlossary", "on"));
	//The score a context word of a meaning adds to its mention (at most CUE_MAX of them), and what each meaning after
	//the usual one loses
	static final double CUE_W = 1.5, RANK_W = 0.4;
	static final int CUE_MAX = 3;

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
		//Its words as read (the key of the meaning the model chose for them, SENSES)
		String key;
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
		//The sound of this other mention ("the video's audio")
		Mention soundOf = null;
		//A mention ending with a word of sound that another one owns ("Coupe le son de la vidéo": "couper le son" =
		//mute, the video owns the sound): the thing whose sound it is, its facts unchanged (AssistantPlanner.soundOwnerClip())
		Mention soundOwner = null;
		//A word of a request of several tasks, not in any of them: said so
		boolean inRequest = false;
		//The other meanings of the same words (glossaries), less probable here
		List<Mention> others = new ArrayList<Mention>();
		//Its meaning chosen by the model among those of its words (SENSES)
		boolean chosen = false;
		//The context words that chose its meaning, and their places in the text
		List<String> cuesFound = new ArrayList<String>();
		Set<Integer> cueAt = new HashSet<Integer>();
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
				//The texts it shows (a shapes clip, a 3D model: "le texte Bienvenue" = the shapes clip holding it)
				try {
					String aDesc = aM.kind.startsWith("shapes") ? aWorld.shapesOf(aM.name) : null;
					if(aM.kind.startsWith("3D model") && aWorld.modelObjects(aM.name) != null) {
						StringBuilder aSB = new StringBuilder();
						for(String[] aO : aWorld.modelObjects(aM.name)) {
							aSB.append(aO[1]).append(" ");
						}
						aDesc = aSB.toString();
					}
					if(aDesc != null) {
						java.util.regex.Matcher aQ = java.util.regex.Pattern.compile("[\"«“]([^\"»”]+)[\"»”]").matcher(aDesc);
						while(aQ.find()) {
							for(String aW : nameWords(aQ.group(1))) {
								aWords.putIfAbsent(aW, aM.kind.startsWith("shapes") ? "shape-text" : "*");
							}
						}
					}
				}
				catch(Throwable t) {
					t.printStackTrace(System.err);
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
					aL.lng = aE.getValue().equals("shape-text") ? "*" : aE.getValue();
					aL.text = aW;
					aL.source = aE.getValue().equals("*") ? "project" : aE.getValue().equals("shape-text") ? "shape-text" : "project-translated";
					aL.factor = 1;
					aL.toks = new String[] {aW};
					aL.w = new double[] {2};
					aL.total = 2;
					aAll.add(aL);
				}
			}
		}
		//The words of a path or of a file name ("~/Bilder/rotcyan.png", "Demos/Remix", "Forest.mp4") are names, not words
		//of the glossaries
		Set<Integer> aInPath = new HashSet<Integer>();
		java.util.regex.Matcher aPm = java.util.regex.Pattern.compile("\\S*[/\\\\]\\S*|\\S+\\.[A-Za-z0-9]{2,4}\\b").matcher(aText);
		while(aPm.find()) {
			for(int q = 0;q < aToks.size();q++) {
				if(aToks.get(q).from >= aPm.start() && aToks.get(q).to <= aPm.end()) {
					aInPath.add(q);
				}
			}
		}
		List<Mention> aFound = new ArrayList<Mention>();
		for(Label aL : aAll) {
			if(!"*".equals(aL.lng) && !"EN".equals(aL.lng) && !aLngs.contains(aL.lng)) {
				continue;
			}
			Mention aM = match(aL, aToks);
			if(aM != null && GLOSSARY.equals(aL.source) && java.util.Arrays.stream(aM.at).anyMatch(aInPath::contains)) {
				continue;
			}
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
				aM.key = senseKey(aToks, aM.at);
				aM.end = aToks.get(aM.at[aM.at.length-1]).to;
				aFound.add(aM);
			}
		}
		//The meanings of a glossary: the context words of the text that make each one the more probable (a word of the
		//mention itself does not count), the usual meaning first ("fondu" alone = a fade in; "fondu enchaîné" = a cross-fade)
		for(Mention aM : aFound) {
			Label aL = aM.label;
			if(aL.cues.isEmpty() && aL.rank == 0) {
				continue;
			}
			Set<Integer> aOwn = new HashSet<Integer>();
			for(int aAt : aM.at) {
				aOwn.add(aAt);
			}
			int aHits = 0;
			for(String aC : aL.cues) {
				if(aC.startsWith("@")) {
					Set<String> aTypes = CUE_TYPES.getOrDefault(aC.substring(1), Set.of(aC.substring(1)));
					for(Mention aO : aFound) {
						if(aHits < CUE_MAX && aO != aM && aTypes.contains(aO.label.node.type)
								&& java.util.Arrays.stream(aO.at).noneMatch(aOwn::contains)) {
							aHits++;
							aM.cuesFound.add(aO.surface);
							break;
						}
					}
					continue;
				}
				for(int q = 0;q < aToks.size() && aHits < CUE_MAX;q++) {
					if(!aOwn.contains(q) && same(aToks.get(q).t, aC, true, "EN".equals(aL.lng))) {
						aHits++;
						aM.cuesFound.add(aToks.get(q).t);
						aM.cueAt.add(q);
						break;
					}
				}
			}
			aM.score += CUE_W*aHits-RANK_W*aL.rank;
		}
		aFound.removeIf(m -> m.label.needsCue && m.cuesFound.isEmpty());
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
			else {
				//The same words with another meaning: kept as an other meaning of the mention that won
				for(Mention aK : aKept) {
					if(java.util.Arrays.equals(aK.at, aM.at) && aK.label.node != aM.label.node
							&& aK.others.stream().noneMatch(o -> o.label.node == aM.label.node)) {
						aK.others.add(aM);
					}
				}
			}
		}
		//A meaning that holds only with its context words makes them part of its expression ("enlève le fond vert" =
		//remove the green screen, Chromakey): a mention made only of those words is not a thing of its own ("enlève" is
		//not the deletion of a clip there)
		List<Mention> aCueOnly = new ArrayList<Mention>();
		for(Mention aK : aKept) {
			if(!aK.label.needsCue) {
				continue;
			}
			for(Mention aO : aKept) {
				if(aO != aK && java.util.Arrays.stream(aO.at).allMatch(aK.cueAt::contains)) {
					aCueOnly.add(aO);
				}
			}
		}
		aKept.removeAll(aCueOnly);
		//The meanings the model chose for the words of the request (AssistantPlanner.senses(), with the screen): the chosen
		//meaning wins, "none" (a name, a text to write) drops the mention
		Map<String,SenseChoice> aSenses = SENSES.get();
		if(!aSenses.isEmpty()) {
			List<Mention> aNone = new ArrayList<Mention>();
			for(int i = 0;i < aKept.size();i++) {
				Mention aK = aKept.get(i);
				SenseChoice aSC = aK.key == null ? null : aSenses.get(aK.key);
				if(aSC == null) {
					continue;
				}
				String aC = aSC.chosen();
				if(aC != null && aC.isEmpty()) {
					aNone.add(aK);
					continue;
				}
				if(aC != null && !aC.equals(aK.label.node.id)) {
					for(Mention aO : aK.others) {
						if(aO.label.node.id.equals(aC)) {
							aO.others = new ArrayList<Mention>(aK.others);
							aO.others.remove(aO);
							aO.others.add(0, aK);
							aO.chosen = true;
							aK.others = new ArrayList<Mention>();
							aKept.set(i, aO);
							aK = aO;
							break;
						}
					}
				}
				//The meanings the model rules out for these words: not said as other meanings
				aK.others.removeIf(o -> aSC.drop().contains(o.label.node.id));
			}
			aKept.removeAll(aNone);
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
		//The sound OF another thing ("the video's audio", "le son de la vidéo", "der Ton des Videos"): the sound of
		//that thing, not a media of sound (the music was muted for "mute the video's audio")
		for(Mention aK : aKept) {
			boolean aEndsWithSound = SOUND_WORDS.contains(aToks.get(aK.b).t);
			if(!aK.label.node.id.equals("kind:sound") && !aEndsWithSound) {
				continue;
			}
			for(Mention aO : aKept) {
				if(aO == aK || aO.ents.isEmpty() || !(aO.label.node.type.equals("media") || aO.label.node.type.equals("kind"))
						|| aO.label.node.id.equals("kind:sound")) {
					continue;
				}
				boolean aOwned = false;
				//(a and b: the first and the last word of a mention)
				if(aO.b < aK.a && aK.a-aO.b == 2 && aToks.get(aO.b+1).t.equals("s")) {
					aOwned = true;
				}
				else if(aK.b < aO.a && aO.a-aK.b-1 >= 1 && aO.a-aK.b-1 <= 3) {
					aOwned = true;
					for(int q = aK.b+1;q < aO.a;q++) {
						aOwned &= OF_WORDS.contains(aToks.get(q).t);
					}
				}
				if(aOwned && !aK.label.node.id.equals("kind:sound")) {
					aK.soundOwner = aO;
					break;
				}
				if(aOwned) {
					aK.soundOf = aO;
					aK.ents = new ArrayList<AssistantPlanner.Ent>(aO.ents);
					aK.namedToo = false;
					break;
				}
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

	static boolean sameAs(String aText,String aLabel,boolean aStem,boolean aEnglish,boolean aGlossary,boolean aGerman) {
		return aGlossary ? sameStrict(aText, aLabel, aEnglish, aGerman) : same(aText, aLabel, aStem, aEnglish);
	}

	/** The separable prefixes of the German verbs: "Blende die Musik ... aus" = ausblenden */
	static final String[] SEPARABLE = {"zurück", "hinzu", "heraus", "herein", "weg", "ein", "aus", "auf", "ab", "an", "zu", "um", "vor", "nach", "mit", "dazu"};

	/**
	 * A German label made of a separable prefix and a verb ("Einblenden"), found on a word without that prefix (the verb
	 * alone, "Blende", as the head of the compound): only when the prefix stands as a word further in the sentence ("Blende
	 * ... aus" is ausblenden, never einblenden: "Blende die Musik am Ende über 2 Sekunden aus" was read as a fade in, s3 of
	 * the tutorials)
	 */
	static boolean separableOk(String aLabel,List<Tok> aToks,int aAt) {
		String aL = aLabel.toLowerCase();
		String aW = aToks.get(aAt).t.toLowerCase();
		for(String aP : SEPARABLE) {
			if(aL.startsWith(aP) && aL.length() > aP.length()+3 && !aW.startsWith(aP)) {
				for(int q = aAt+1;q < aToks.size();q++) {
					String aT = aToks.get(q).t;
					if(aT.equals(".") || aT.equals("!") || aT.equals("?") || aT.equals(";")) {
						break;
					}
					if(aT.equalsIgnoreCase(aP)) {
						return true;
					}
				}
				return false;
			}
		}
		return true;
	}

	static Mention match(Label aL,List<Tok> aToks) {
		int aK = aL.toks.length;
		int aSpan = aK+3;
		Mention aBest = null;
		boolean aGloss = GLOSSARY.equals(aL.source), aDe = "DE".equals(aL.lng);
		for(int p = 0;p < aToks.size();p++) {
			boolean aStem = !"*".equals(aL.lng), aEn = "EN".equals(aL.lng);
			if(namesNothing(aToks, p)) {
				continue;
			}
			if(!sameAs(aToks.get(p).t, aL.toks[0], aStem, aEn, aGloss, aDe) && (aK == 1 || !sameAs(aToks.get(p).t, aL.toks[aK-1], aStem, aEn, aGloss, aDe))) {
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
						if(q >= 0 && q < aToks.size() && !aUsed.contains(q) && !namesNothing(aToks, q) && sameAs(aToks.get(q).t, aL.toks[i], aStem, aEn, aGloss, aDe)) {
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
			//An expression of a glossary is read as written: its words together, one other word between them at most
			//("video track" is not "the video ... to the track")
			boolean aAllWords = true;
			for(boolean aW : aMatched) {
				aAllWords &= aW;
			}
			if(aGloss && (!aAllWords || aB-aA > aK)) {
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
				aOtherInside |= !aUsed.contains(q) && aToks.get(q).t.length() > 2 && !FILLERS.contains(aToks.get(q).t) && !namesNothing(aToks, q);
			}
			if(aMissingInside && aOtherInside) {
				continue;
			}
			if(aDe && aK == 1 && !separableOk(aL.toks[0], aToks, aA)) {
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
			Set<String> aTL = languagesOf(aTask);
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
				Set<String> aRL = new HashSet<String>(languagesOf(aRequest));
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
			Set<String> aLngs = languagesOf(aRequest);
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
		Set<String> aLngs = languagesOf(aRequest);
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
		//The task already says it in English (by another thing of the same name): nothing lost ("Füge dem Video eine
		//Einblendung und Ausblendung ... hinzu" split "add a fade-in and fade-out effect of 1 second": "effect" replaced by
		//"fade in", the fade out lost for the three 2B of the tutorials, f3)
		String aTaskW = " "+String.join(" ", tokens(aTask).stream().map(Tok::t).toList())+" ";
		String aEnW = " "+String.join(" ", tokens(aEn).stream().map(Tok::t).toList())+" ";
		if(aTaskW.replace('-', ' ').contains(aEnW.replace('-', ' '))) {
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
		Set<String> aLngs = languagesOf(aRequest);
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

	/**
	 * The thing a mention names, said for the model, with its definition (glossaries, in English) and, when the same words
	 * have other meanings, the most probable one said so and the others named (null: nothing to say)
	 */
	String fact(Mention aM) {
		Node aN = aM.label.node;
		String aF = factBase(aM);
		String aDef = aN.props.get("def");
		if("concept".equals(aN.type)) {
			String aAct = actionOf(aN);
			if(aAct == null) {
				//A notion that does nothing: no fact (its definition is for the help)
				return null;
			}
			aF = aN.name+(aDef != null ? ": "+aDef : "")+" -> action "+aAct;
		}
		else if(aF != null && aDef != null && DEFINED_TYPES.contains(aN.type)) {
			aF += ". Means: "+aDef;
		}
		if(aF == null) {
			return null;
		}
		List<String> aO = new ArrayList<String>();
		for(Mention aX : aM.others) {
			Node aXN = aX.label.node;
			if("concept".equals(aXN.type) && actionOf(aXN) == null) {
				//A notion of the help only: not a meaning the task could act on
				continue;
			}
			aO.add(aXN.props.getOrDefault("meaning", aXN.name));
		}
		if(!aO.isEmpty()) {
			aF += " (the most probable meaning here"+(aM.chosen ? ", by the request and the screen" : aM.cuesFound.isEmpty() ? "" : ", by \""+String.join("\", \"", aM.cuesFound)+"\"")
					+"; other meaning"+(aO.size() > 1 ? "s" : "")+" of these words: "+String.join("; ", aO)+")";
		}
		return aF;
	}
	//The kinds of things whose definition is said with their fact (a media, a kind, an amount, a number: never)
	static final Set<String> DEFINED_TYPES = Set.of("control", "direction", "end", "setting", "processor", "value", "function", "action", "unit", "word");

	/**
	 * The definitions of the words of aText in the language aLng (glossary-<lng>.md), for an answer of the help: each term
	 * with its meanings, the most probable one here first ("" none)
	 */
	String definitions(String aText,String aLng,AssistantPlanner.World aWorld) throws Exception {
		if(aText == null || aLng == null) {
			return "";
		}
		Set<String> aLngs = new HashSet<String>(languagesOf(aText));
		aLngs.add(aLng);
		StringBuilder aB = new StringBuilder();
		Set<String> aSaid = new HashSet<String>();
		for(Mention aM : link(aText, aWorld, aLngs)) {
			List<Mention> aAll = new ArrayList<Mention>();
			aAll.add(aM);
			aAll.addAll(aM.others);
			List<String> aLines = new ArrayList<String>();
			for(Mention aX : aAll) {
				Node aN = aX.label.node;
				String aDef = aN.props.get("def."+aLng);
				if(aDef == null || !aSaid.add(aN.id)) {
					continue;
				}
				aLines.add(aN.props.getOrDefault("meaning."+aLng, aN.name)+": "+aDef);
			}
			if(aLines.isEmpty()) {
				continue;
			}
			aB.append("- \"").append(aM.surface).append("\"");
			if(aLines.size() == 1) {
				aB.append(" = ").append(aLines.get(0)).append("\n");
			}
			else {
				aB.append(", several meanings, the first the most probable here:\n");
				for(String aL : aLines) {
					aB.append("  - ").append(aL).append("\n");
				}
			}
		}
		return aB.toString();
	}

	/** The thing a mention names, said for the model (null: nothing to say) */
	String factBase(Mention aM) {
		Node aN = aM.label.node;
		String aAct = actionOf(aN);
		String aTo = aAct == null ? "" : " -> action "+aAct;
		String aMeans = aN.props.get("means");
		switch(aN.type) {
			case "media": {
				return "the media "+describe(aM.ents);
			}
			case "kind": {
				if(aM.soundOf != null) {
					return "the sound OF "+describe(aM.ents)+" (not another sound)";
				}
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

	/**
	 * The meanings of the words of a request not in English, in English, for its split (one line each: "fondu en entrée" =
	 * a fade in of a clip; "plage" = the media Beach.mp4): the split translated "fondu en entrée" as "a dissolve
	 * transition" and "plage" as "range", and its tasks then lost the clip (t05 of Qwen3-VL-4B Q8_0); "" none
	 */
	//The meaning the model chose for some words of the request being planned (their words -> the id of their node; ""
	//= none: a name, a text to write); set by AssistantPlanner.senses(), for the thread of the request
	static final ThreadLocal<Map<String,SenseChoice>> SENSES = ThreadLocal.withInitial(HashMap::new);
	/** The meaning chosen for words (null: the meaning of the graph kept, "": none) and the meanings left out for them */
	record SenseChoice(String chosen,Set<String> drop) {}

	static String senseKey(List<Tok> aToks,int[] aAt) {
		List<String> aW = new ArrayList<String>();
		for(int aI : aAt) {
			aW.add(aToks.get(aI).t);
		}
		return String.join(" ", aW);
	}

	/** Words of a request with several meanings in the application: their words, their surface, their meanings */
	record Ambiguity(String key,String surface,String current,LinkedHashMap<String,String> meanings,Set<String> cued) {}

	/**
	 * The words of aRequest (its languages and English) that have several meanings (glossaries, vocabulary, interface),
	 * outside a text in quotes (a text to write): each with its meanings (node id -> what it means, for a choice)
	 */
	List<Ambiguity> ambiguities(String aRequest,AssistantPlanner.World aWorld) throws Exception {
		List<Ambiguity> aL = new ArrayList<Ambiguity>();
		if(aRequest == null) {
			return aL;
		}
		Set<String> aLngs = new HashSet<String>(languagesOf(aRequest));
		aLngs.add("EN");
		//The texts in quotes: written as they are
		List<int[]> aQuoted = new ArrayList<int[]>();
		java.util.regex.Matcher aQm = java.util.regex.Pattern.compile("\"[^\"]*\"|«[^»]*»|“[^”]*”").matcher(aRequest);
		while(aQm.find()) {
			aQuoted.add(new int[] {aQm.start(), aQm.end()});
		}
		Set<String> aSeen = new HashSet<String>();
		List<Tok> aToks = tokens(aRequest);
		for(Mention aM : link(aRequest, aWorld, aLngs)) {
			if(aM.others.isEmpty() || aM.key == null || !aSeen.add(aM.key)) {
				continue;
			}
			boolean aIn = false;
			int aFrom = aToks.get(aM.at[0]).from;
			for(int[] aQ : aQuoted) {
				aIn |= aFrom >= aQ[0] && aM.end <= aQ[1];
			}
			if(aIn) {
				continue;
			}
			//One meaning per action it leads to (a fade in by its field or by its function is one meaning; a cut, a trim and
			//a mute are three); asked only when one of them acts and they lead to different actions
			LinkedHashMap<String,String> aMeanings = new LinkedHashMap<String,String>();
			Set<String> aCued = new HashSet<String>();
			Set<String> aActs = new HashSet<String>();
			boolean aActing = false;
			List<Mention> aAll = new ArrayList<Mention>();
			aAll.add(aM);
			aAll.addAll(aM.others);
			for(Mention aO : aAll) {
				Node aN = aO.label.node;
				String aAct = actionOf(aN);
				aActing |= aAct != null;
				if(aActs.add(aAct != null ? aAct : "-"+aN.id)) {
					aMeanings.putIfAbsent(aN.id, meaningText(aN));
				}
				if(!aO.cuesFound.isEmpty()) {
					aCued.add(aN.id);
				}
			}
			if(aActing && aMeanings.size() > 1) {
				aL.add(new Ambiguity(aM.key, aM.surface, aM.label.node.id, aMeanings, aCued));
			}
		}
		return aL;
	}

	/** What a control of the interface does (its help key), in English; null: not a control of the graph */
	String controlMeaning(String aKey) {
		Node aN = nodes.get("control:"+aKey);
		if(aN == null) {
			aN = nodes.get("setting:"+aKey);
		}
		if(aN == null) {
			return null;
		}
		String aM = aN.props.get("means");
		return aM != null ? aM : aN.props.getOrDefault("meaning", aN.name);
	}

	/** What a thing of the graph means, short, in English, for a choice among the meanings of a word */
	String meaningText(Node aN) {
		String aM = aN.type.equals("media") ? "the media "+aN.name : aN.props.getOrDefault("meaning", aN.name);
		String aDef = aN.props.get("def");
		if(aDef != null) {
			String aFirst = aDef.split("(?<=[.;:])\\s", 2)[0];
			if(aFirst.length() > 150) {
				aFirst = aFirst.substring(0, 150)+"...";
			}
			aM += " ("+aFirst+")";
		}
		return aM;
	}

	String meaningsForSplit(String aRequest,AssistantPlanner.World aWorld) throws Exception {
		Set<String> aLngs = languagesOf(aRequest);
		if(aLngs.contains("EN") || aLngs.size() >= LNGS.length) {
			return "";
		}
		List<String> aL = new ArrayList<String>();
		Set<String> aSaid = new HashSet<String>();
		for(Mention aM : link(aRequest, aWorld, aLngs)) {
			Node aN = aM.label.node;
			if("EN".equals(aM.label.lng) || !aSaid.add(aN.id)) {
				continue;
			}
			//A name of the interface only as written ("fond vert" = Chromakey; "Place" is not the effect Placer)
			if(aM.label.source != null && aM.label.source.startsWith("lngs")
					&& !tokens(aM.surface).stream().map(Tok::t).toList().equals(List.of(aM.label.toks))) {
				continue;
			}
			String aW = null;
			if(aN.type.equals("media")) {
				aW = "the media "+aN.name;
			}
			else if(aN.type.equals("concept")) {
				aW = aN.name;
			}
			else if(aN.type.equals("function")) {
				//A function named by many words (the shapes of the modeler): its meaning, not its first English word ("cubo"
				//was said "sphere"), and only for an expression (a noun alone, "sfera", is translated by the split itself)
				if(aM.at.length < 2) {
					continue;
				}
				aW = aN.props.getOrDefault("meaning", gloss(aM));
			}
			else if(acts(aN) || aN.type.equals("color")) {
				aW = gloss(aM);
				if(aW == null) {
					aW = aN.props.getOrDefault("meaning", aN.name);
				}
			}
			if(aW != null && !tokens(aW).stream().map(Tok::t).toList().equals(tokens(aM.surface).stream().map(Tok::t).toList())) {
				aL.add("\""+aM.surface+"\" = "+aW);
			}
		}
		return String.join("; ", aL);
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
			case "concept" -> aN.name;
			case "color" -> aN.name;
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
		Set<String> aTaskIds = new HashSet<String>(), aTaskUses = new HashSet<String>();
		for(Mention aM : aQ.mentions) {
			if(!aM.ofRequest) {
				aTaskIds.add(aM.label.node.id);
				String aU = useOf(aM.label.node);
				if(aU != null) {
					aTaskUses.add(aU);
				}
			}
		}
		for(Mention aM : aQ.mentions) {
			//The words of the request itself count half when the task gives them in English, and not at all when the English
			//of the task says nothing of them: "Como mudo a ordem das linhas da timeline?" ("mudo" = I change, read "mute"),
			//rewritten "How do I change the order of lines in a timeline?": the section of the Volume came before the
			//section of the lines, the 2B answered about the sound (q14 of the help bench on 2.0.173)
			if(aM.ofRequest && aTask != null && !aTaskIds.contains(aM.label.node.id)) {
				String aU = useOf(aM.label.node);
				if(aU == null || !aTaskUses.contains(aU)) {
					continue;
				}
			}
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
