#!/usr/bin/env python3
"""The pages of the tutorial videos of the AI assistant (AI-Assistant-Tutos/), per language of the application, laid out as
https://3denlive.com/demos/en.php: the main page <lng>.php (index.php in French: introduction, contents), one page per
series of tutos/tutos.json <lng>_01.php, <lng>_02.php... (a step by step tutorial, video after video, that builds or
enriches a montage; a series continuing the montage of another one links to it), <lng>_help.php (the questions,
help_cases.json) and <lng>_improve.php (every case whose result is not the one expected, with the plan expected / done;
only when there is one). Each page ends with Previous / Contents / Next in that order; its flags link to the same page in
the other languages; its logo to the site in its language (https://3denlive.com/<lng>.php, https://3denlive.com/ in
French). Every page also as .html (links to the .html pages). Each video shown by the stereo player of the application
(its preview image first). The pages of an older structure are removed.

	tools/assistant_bench/tutos/make_pages.py [results folder (default log/tutos)] [output (default AI-Assistant-Tutos)]

The results: <folder>/tutos and <folder>/help (results.jsonl and <case>.mp4 of run_real_bench.sh <model> tutos|help with
REAL_TUTO / REAL_OUT). Each video is encoded again for the web (H.264, +faststart) into <output>/videos/<key>.mp4 with its
preview <key>.preview.jpg, only when missing or older than the recording.
"""
import html, json, os, re, shutil, subprocess, sys

HERE = os.path.dirname(os.path.abspath(__file__))
BENCH = os.path.dirname(HERE)
ROOT = os.path.dirname(os.path.dirname(BENCH))
sys.path.insert(0, HERE)
from catalog import CASES  # noqa: E402  (the titles of the help questions)

LNGS = ["fr", "en", "de", "es", "it", "pt"]
BENCHES = [("tutos", os.path.join("tutos", "tutos.json"), ""), ("help", "help_cases.json", "help:")]
TUTOS = json.load(open(os.path.join(os.path.dirname(os.path.dirname(os.path.abspath(__file__))), "tutos", "tutos.json"), encoding="utf-8"))
TCASES = {c["id"]: c for c in TUTOS["cases"]}
GROUPS = TUTOS["groups"]

T = {
	"title": {"fr": "Tutoriels de l'assistant IA", "en": "AI assistant tutorials", "de": "Tutorials des KI-Assistenten",
			  "es": "Tutoriales del asistente de IA", "it": "Tutorial dell'assistente IA", "pt": "Tutoriais do assistente de IA"},
	"intro": {
		"fr": "Chaque vidéo montre une demande tapée dans le champ de l'assistant IA (en bas à droite de la fenêtre), puis l'assistant qui fait le travail dans l'application avec son propre curseur violet. À la fin, l'utilisateur lit le résultat. Le modèle utilisé est %s, le meilleur de nos tests.",
		"en": "Each video shows a request typed into the field of the AI assistant (bottom right of the window), then the assistant doing the work in the application with its own violet cursor. At the end, the user plays the result. The model used is %s, the best of our tests.",
		"de": "Jedes Video zeigt eine Anfrage, die in das Feld des KI-Assistenten (unten rechts im Fenster) getippt wird, dann den Assistenten, der die Arbeit in der Anwendung mit seinem eigenen violetten Mauszeiger erledigt. Am Ende spielt der Benutzer das Ergebnis ab. Verwendetes Modell: %s, das beste unserer Tests.",
		"es": "Cada vídeo muestra una petición escrita en el campo del asistente de IA (abajo a la derecha de la ventana) y luego al asistente haciendo el trabajo en la aplicación con su propio cursor violeta. Al final, el usuario reproduce el resultado. El modelo usado es %s, el mejor de nuestras pruebas.",
		"it": "Ogni video mostra una richiesta digitata nel campo dell'assistente IA (in basso a destra della finestra), poi l'assistente che fa il lavoro nell'applicazione con il proprio cursore viola. Alla fine, l'utente riproduce il risultato. Il modello usato è %s, il migliore dei nostri test.",
		"pt": "Cada vídeo mostra um pedido escrito no campo do assistente de IA (em baixo à direita da janela) e depois o assistente a fazer o trabalho na aplicação com o seu próprio cursor violeta. No fim, o utilizador reproduz o resultado. O modelo usado é %s, o melhor dos nossos testes."},
	"questions": {
		"fr": "Les vidéos marquées ? sont des questions : l'assistant répond à partir de la documentation, sans rien changer.",
		"en": "The videos marked ? are questions: the assistant answers from the documentation, without changing anything.",
		"de": "Die mit ? markierten Videos sind Fragen: Der Assistent antwortet aus der Dokumentation, ohne etwas zu ändern.",
		"es": "Los vídeos marcados con ? son preguntas: el asistente responde a partir de la documentación, sin cambiar nada.",
		"it": "I video segnati con ? sono domande: l'assistente risponde dalla documentazione, senza cambiare nulla.",
		"pt": "Os vídeos marcados com ? são perguntas: o assistente responde a partir da documentação, sem mudar nada."},
	"contents": {"fr": "Sommaire", "en": "Contents", "de": "Inhalt", "es": "Índice", "it": "Indice", "pt": "Índice"},
	"steps": {"fr": "Chaque partie est un tutoriel pas à pas : ses vidéos, dans l'ordre, construisent ou enrichissent un montage, une demande à l'assistant après l'autre.",
			  "en": "Each part is a step by step tutorial: its videos, in their order, build or enrich a montage, one request to the assistant after the other.",
			  "de": "Jeder Teil ist ein Schritt-für-Schritt-Tutorial: Seine Videos bauen der Reihe nach eine Montage auf oder erweitern sie, eine Anfrage an den Assistenten nach der anderen.",
			  "es": "Cada parte es un tutorial paso a paso: sus vídeos, en orden, construyen o enriquecen un montaje, una petición al asistente tras otra.",
			  "it": "Ogni parte è un tutorial passo dopo passo: i suoi video, nell'ordine, costruiscono o arricchiscono un montaggio, una richiesta all'assistente dopo l'altra.",
			  "pt": "Cada parte é um tutorial passo a passo: os seus vídeos, por ordem, constroem ou enriquecem uma montagem, um pedido ao assistente após o outro."},
	"continues": {"fr": "Reprend le montage de", "en": "Continues the montage of", "de": "Setzt die Montage fort von", "es": "Continúa el montaje de", "it": "Riprende il montaggio di", "pt": "Retoma a montagem de"},
	"startsFrom": {"fr": "Repart du montage après l'étape :", "en": "Starts again from the montage after the step:", "de": "Beginnt wieder mit der Montage nach dem Schritt:", "es": "Parte de nuevo del montaje tras el paso:", "it": "Riparte dal montaggio dopo il passo:", "pt": "Recomeça da montagem após o passo:"},
	"questionsTitle": {"fr": "Questions à l'assistant", "en": "Questions to the assistant", "de": "Fragen an den Assistenten", "es": "Preguntas al asistente", "it": "Domande all'assistente", "pt": "Perguntas ao assistente"},
	"video": {"fr": "Vidéo MP4", "en": "MP4 video", "de": "MP4-Video", "es": "Vídeo MP4", "it": "Video MP4", "pt": "Vídeo MP4"},
	"improve": {"fr": "À améliorer", "en": "To improve", "de": "Zu verbessern", "es": "Por mejorar", "it": "Da migliorare", "pt": "A melhorar"},
	"improveIntro": {
		"fr": "Dans ces cas, l'assistant n'a pas donné le résultat attendu. Ils sont montrés tels quels : ils servent à l'améliorer.",
		"en": "In these cases, the assistant did not give the expected result. They are shown as they are: they are used to improve it.",
		"de": "In diesen Fällen hat der Assistent nicht das erwartete Ergebnis geliefert. Sie werden so gezeigt, wie sie sind: Sie dienen dazu, ihn zu verbessern.",
		"es": "En estos casos, el asistente no dio el resultado esperado. Se muestran tal cual: sirven para mejorarlo.",
		"it": "In questi casi, l'assistente non ha dato il risultato atteso. Sono mostrati così come sono: servono a migliorarlo.",
		"pt": "Nestes casos, o assistente não deu o resultado esperado. São mostrados tal como estão: servem para o melhorar."},
	"expected": {"fr": "Attendu", "en": "Expected", "de": "Erwartet", "es": "Esperado", "it": "Atteso", "pt": "Esperado"},
	"done": {"fr": "Fait", "en": "Done", "de": "Getan", "es": "Hecho", "it": "Fatto", "pt": "Feito"},
	"more": {"fr": "Voir d'autres vidéos", "en": "See more videos", "de": "Weitere Videos ansehen", "es": "Ver más vídeos", "it": "Vedi altri video", "pt": "Ver mais vídeos"},
	"prev": {"fr": "Précédent", "en": "Previous", "de": "Zurück", "es": "Anterior", "it": "Precedente", "pt": "Anterior"},
	"next": {"fr": "Suivant", "en": "Next", "de": "Weiter", "es": "Siguiente", "it": "Successivo", "pt": "Seguinte"},
	"back": {"fr": "Retour à la page principale", "en": "Back to the main page", "de": "Zurück zur Hauptseite", "es": "Volver a la página principal", "it": "Torna alla pagina principale", "pt": "Voltar à página principal"},
	"seeImprove": {"fr": "Voir les cas à améliorer", "en": "See the cases to improve", "de": "Die zu verbessernden Fälle ansehen", "es": "Ver los casos por mejorar", "it": "Vedi i casi da migliorare", "pt": "Ver os casos a melhorar"},
	"videos": {"fr": "vidéos", "en": "videos", "de": "Videos", "es": "vídeos", "it": "video", "pt": "vídeos"},
}
LEVELS = {
	1: {"fr": "Débutant", "en": "Beginner", "de": "Einsteiger", "es": "Principiante", "it": "Principiante", "pt": "Iniciante"},
	2: {"fr": "Intermédiaire", "en": "Intermediate", "de": "Fortgeschritten", "es": "Intermedio", "it": "Intermedio", "pt": "Intermédio"},
	3: {"fr": "Avancé", "en": "Advanced", "de": "Experte", "es": "Avanzado", "it": "Avanzato", "pt": "Avançado"},
}
SUBJECT_NAMES = {
	"project": {"fr": "Projets et fichiers", "en": "Projects and files", "de": "Projekte und Dateien", "es": "Proyectos y archivos", "it": "Progetti e file", "pt": "Projetos e ficheiros"},
	"media": {"fr": "Médias et lignes de temps", "en": "Media and time lines", "de": "Medien und Zeitleisten", "es": "Medios y líneas de tiempo", "it": "Media e timeline", "pt": "Media e linhas de tempo"},
	"edit": {"fr": "Montage", "en": "Editing", "de": "Schnitt", "es": "Edición", "it": "Montaggio", "pt": "Montagem"},
	"image": {"fr": "Image et couleurs", "en": "Image and colors", "de": "Bild und Farben", "es": "Imagen y colores", "it": "Immagine e colori", "pt": "Imagem e cores"},
	"sound": {"fr": "Son", "en": "Sound", "de": "Ton", "es": "Sonido", "it": "Suono", "pt": "Som"},
	"stereo": {"fr": "Stéréo et relief", "en": "Stereo and depth", "de": "Stereo und Tiefe", "es": "Estéreo y relieve", "it": "Stereo e profondità", "pt": "Estéreo e relevo"},
	"3d": {"fr": "Objets 3D", "en": "3D objects", "de": "3D-Objekte", "es": "Objetos 3D", "it": "Oggetti 3D", "pt": "Objetos 3D"},
	"ai": {"fr": "IA générative", "en": "Generative AI", "de": "Generative KI", "es": "IA generativa", "it": "IA generativa", "pt": "IA generativa"},
}
LANG_NAMES = {  # the language of a video, said in the language of the page
	"fr": {"fr": "français", "en": "anglais", "de": "allemand", "es": "espagnol", "it": "italien", "pt": "portugais"},
	"en": {"fr": "French", "en": "English", "de": "German", "es": "Spanish", "it": "Italian", "pt": "Portuguese"},
	"de": {"fr": "Französisch", "en": "Englisch", "de": "Deutsch", "es": "Spanisch", "it": "Italienisch", "pt": "Portugiesisch"},
	"es": {"fr": "francés", "en": "inglés", "de": "alemán", "es": "español", "it": "italiano", "pt": "portugués"},
	"it": {"fr": "francese", "en": "inglese", "de": "tedesco", "es": "spagnolo", "it": "italiano", "pt": "portoghese"},
	"pt": {"fr": "francês", "en": "inglês", "de": "alemão", "es": "espanhol", "it": "italiano", "pt": "português"},
}
MODEL = "Qwen3-VL-4B-Instruct Q8_0"

CSS = """
.from{margin:6px 0 10px 0;padding:6px 10px;background:#f3eaf4;border-left:4px solid #792c7d;font-size:0.95em}
.n{display:inline-block;min-width:1.6em;margin-right:6px;padding:1px 6px;border-radius:10px;background:#792c7d;color:#fff;text-align:center;font-weight:bold}
.lvh{font-size:0.6em;font-weight:normal;color:#792c7d;margin-left:8px}
a.bad{font-size:0.8em;color:#b00;margin-left:8px}

@font-face { font-family: Roboto; src: url(Roboto-Regular.ttf); }
body { font-family: Roboto, Arial, sans-serif; color: #00328d; margin: 0; padding: 16px; }
h1 { border: #00328d solid 3px; text-align: center; padding: 6px; }
h2 { text-align: center; width: 100%; background-color: #792c7d; color: white; padding: 4px 0; margin-top: 48px; }
h3 { text-align: center; border-bottom: 2px solid #792c7d; color: #792c7d; margin: 36px auto 18px; width: 60%; }
#Lngs { display: block; position: fixed; top: 20px; left: 20px; }
#Lngs img { border: 2px solid white; padding: 5px; width: 48px; }
#Lngs img.on { border: 2px solid #7e2785; }
#MainPanel { margin: auto; width: 80%; }
#Logo { font-size: 72px; }
#Logo img { width: 110px; vertical-align: middle; }
.intro { max-width: 900px; margin: 0 auto 10px; text-align: center; line-height: 1.5; }
.toc { max-width: 900px; margin: 18px auto; columns: 2; text-align: left; }
.toc a { color: #00328d; text-decoration: none; }
.toc .lvl { font-weight: bold; color: #792c7d; break-after: avoid; }
.toc div { margin: 2px 0; }
.tuto { margin-bottom: 36px; }
.tuto .t { text-align: center; font-weight: bold; }
.tuto .t .q { color: white; background: #792c7d; border-radius: 10px; padding: 0 7px; margin-right: 6px; }
.tuto .l { text-align: center; font-size: 14px; margin: 4px 0 8px; }
.tuto .l a { color: #00328d; }
.tuto .why { text-align: center; font-size: 12px; color: #888; margin-top: 6px; font-family: monospace; }
.nav { text-align: center; margin: 18px 0 30px; }
.nsbutton { background-color: #00328d; border: none; color: white; padding: 7px 20px; text-align: center; text-decoration: none; display: inline-block; font-size: 16px; min-width: 250px; margin: 1px; border-radius: 5px; cursor: pointer; }
.nsbutton:hover { background-color: #792c7d; }
.tuto .t .lv { font-weight: normal; font-size: 13px; color: #792c7d; border: 1px solid #792c7d; border-radius: 10px; padding: 0 7px; margin-left: 6px; }
.aspect-ratio-flex { width: 100%; display: flex; align-items: center; justify-content: center; }
.player { width: 70%; }
@media (max-width: 900px) { #MainPanel { width: 100%; } #Lngs { position: static; } .player { width: 100%; } .toc { columns: 1; } }
"""


def load_results(aDir):
	"""key -> {result, lng, request, video, question, bench, id}"""
	aOut = {}
	for aBench, aFile, aPrefix in BENCHES:
		aCases = {c["id"]: c for c in json.load(open(os.path.join(BENCH, aFile), encoding="utf-8"))["cases"]}
		aRes = os.path.join(aDir, aBench, "results.jsonl")
		if not os.path.exists(aRes):
			continue
		aLast = {}
		for l in open(aRes, encoding="utf-8"):
			if l.strip():
				x = json.loads(l)
				aLast[x["id"]] = x
		for aId, x in aLast.items():
			aVideo = os.path.join(aDir, aBench, aId + ".mp4")
			if aId not in aCases or not os.path.exists(aVideo) or os.path.getsize(aVideo) < 10000:
				continue
			c = aCases[aId]
			aOut[aPrefix + aId] = {"result": x, "lng": c["lng"].lower(), "request": c["request"], "video": aVideo,
								   "question": aBench == "help" and not c.get("do"), "bench": aBench, "id": aId}
	return aOut


def encode(aSrc, aDst, aPreview):
	"""The video for the web and its preview image (only when missing or older than the recording)"""
	if not os.path.exists(aDst) or os.path.getmtime(aDst) < os.path.getmtime(aSrc):
		subprocess.run(["ffmpeg", "-hide_banner", "-loglevel", "error", "-y", "-i", aSrc, "-c:v", "libx264", "-preset", "medium",
						"-crf", "27", "-pix_fmt", "yuv420p", "-c:a", "aac", "-b:a", "128k", "-movflags", "+faststart", aDst], check=True)
	if not os.path.exists(aPreview) or os.path.getmtime(aPreview) < os.path.getmtime(aDst):
		aDur = float(subprocess.run(["ffprobe", "-v", "error", "-show_entries", "format=duration", "-of", "csv=p=0", aDst],
									capture_output=True, text=True).stdout.strip() or 1)
		subprocess.run(["ffmpeg", "-hide_banner", "-loglevel", "error", "-y", "-ss", "%.2f" % (aDur * 0.7), "-i", aDst,
						"-frames:v", "1", "-q:v", "3", aPreview], check=True)


def title(aKey, aInfo, aLng):
	if aInfo["lng"] == aLng:
		return aInfo["request"]
	aTitles = TCASES[aKey]["titles"] if aKey in TCASES else CASES.get(aKey, (None, None, {}))[2]
	return aTitles.get(aLng, aInfo["request"])


def pageName(aLng, aPart, aExt):
	"""The file of a page: the main page <lng>.<ext> (index.<ext> in French, as the pages of the site), a series <lng>_NN.<ext>,
	the questions <lng>_help.<ext>, the cases to improve <lng>_improve.<ext>"""
	if not aPart:
		return ("index" if aLng == "fr" else aLng) + "." + aExt
	return "%s_%s.%s" % (aLng, aPart, aExt)


def siteHome(aLng):
	"""The main page of the site in that language (the logo, as www/demos/<lng>.php)"""
	return "https://3denlive.com/" if aLng == "fr" else "https://3denlive.com/%s.php" % aLng


def head(aLng, aSubtitle, aPart, aExt):
	"""Start of a page: its language bar (the same page in the other languages), the logo (the site in that language), the title"""
	aT = T["title"][aLng] + (" - " + aSubtitle if aSubtitle else "")
	s = ['<!DOCTYPE html>\n<html lang="%s">\n<head>\n<meta charset="UTF-8">\n' % aLng,
		 '<meta name="viewport" content="width=device-width, initial-scale=1">\n',
		 '<title>3Denlive - %s</title>\n<link rel="icon" type="image/png" href="3Denlive.png" />\n' % html.escape(aT),
		 '<script>var $lng = "%s";</script>\n<style>%s</style>\n</head>\n<body>\n' % (aLng, CSS), '<div id="Lngs">\n']
	for l in LNGS:
		s.append('<a href="%s"><img src="%s.png" alt="%s"%s/></a><br/>\n' % (pageName(l, aPart, aExt), l.upper(), l.upper(), ' class="on"' if l == aLng else ""))
	s.append('</div>\n<div id="MainPanel">\n')
	s.append('<div id="Logo"><a href="%s"><img src="3Denlive.png"/></a><span style="vertical-align:middle"> <b>3D</b><span style="color:#792c7d;">enlive</span></span></div>\n' % siteHome(aLng))
	s.append("<h1>%s</h1>\n" % html.escape(aT))
	return s


def tail(s):
	s.append('</div>\n<script src="stereoplayer.js"></script>\n</body>\n</html>\n')
	return "".join(s)


def groupOf(aCaseId):
	for g in GROUPS:
		if aCaseId in g["cases"]:
			return g
	return None


class Site:
	"""The pages of one language: their order (main page, the series, the questions, the cases to improve) for the
	buttons Previous / Next, and where each case is shown"""

	def __init__(self, aRes):
		self.res = aRes
		self.groups = [g for g in GROUPS if any(c in aRes for c in g["cases"])]
		self.part = {}  # group id -> "01"...
		for n, g in enumerate(self.groups, 1):
			self.part[g["id"]] = "%02d" % n
		self.help = [k for k in aRes if aRes[k]["bench"] == "help"]
		self.bad = [k for k in aRes if not aRes[k]["result"].get("pass")]
		self.order = [""] + [self.part[g["id"]] for g in self.groups] + (["help"] if self.help else []) + (["improve"] if self.bad else [])

	def caseLink(self, aLng, aCase, aExt):
		g = groupOf(aCase)
		return "%s#%s" % (pageName(aLng, self.part[g["id"]], aExt), aCase) if g and g["id"] in self.part else "#"

	def partTitle(self, aLng, aPart):
		if not aPart:
			return T["contents"][aLng]
		if aPart == "help":
			return T["questionsTitle"][aLng]
		if aPart == "improve":
			return T["improve"][aLng]
		g = self.groups[int(aPart) - 1]
		return "%d. %s" % (int(aPart), g["title"][aLng])

	def nav(self, aLng, aPart, aExt):
		"""The buttons at the bottom of a page: Previous, the contents, Next"""
		i = self.order.index(aPart)
		s = '<div class="nav">'
		if i > 0:
			p = self.order[i - 1]
			s += '<a class="nsbutton" href="%s">&#8592; %s<br/><small>%s</small></a> ' % (pageName(aLng, p, aExt), T["prev"][aLng], html.escape(self.partTitle(aLng, p)))
		if aPart:
			s += '<a class="nsbutton" href="%s">%s</a> ' % (pageName(aLng, "", aExt), T["contents"][aLng])
		if i + 1 < len(self.order):
			n = self.order[i + 1]
			s += '<a class="nsbutton" href="%s">%s &#8594;<br/><small>%s</small></a>' % (pageName(aLng, n, aExt), T["next"][aLng], html.escape(self.partTitle(aLng, n)))
		return s + "</div>\n"

	def item(self, aKey, aLng, aExt, aWhy=False, aNum=None):
		aInfo = self.res[aKey]
		aT = html.escape(title(aKey, aInfo, aLng))
		aLang = LANG_NAMES[aLng][aInfo["lng"]]
		aQ = '<span class="q">?</span>' if aInfo["question"] else ""
		aN = '<span class="n">%d</span>' % aNum if aNum else ""
		aId = aKey.replace(":", "_")
		aSrc = "videos/%s.mp4" % aId
		s = '<div class="tuto" id="%s">\n' % aId
		aOk = aInfo["result"].get("pass") or aInfo["question"] and aInfo["result"].get("pass") is None and not aInfo["result"].get("error")
		aBad = "" if aOk else ' <a class="bad" href="%s#%s">%s</a>' % (pageName(aLng, "improve", aExt), aId, T["improve"][aLng])
		s += '<div class="t">%s%s%s (%s)%s</div>\n' % (aN, aQ, aT, html.escape(aLang), aBad if not aWhy else "")
		s += '<div class="l"><a href="%s">%s</a></div>\n' % (aSrc, T["video"][aLng])
		s += '<center class="aspect-ratio-flex"><div class="player"><div class="stereo-player" data-src="%s" data-layout="mono"></div></div></center>\n' % aSrc
		if aWhy:
			r = aInfo["result"]
			if r.get("mode") == "plans":
				s += '<div class="why">%s: %s<br/>%s: %s</div>\n' % (T["expected"][aLng], html.escape(" | ".join(r.get("expected", []))),
																	T["done"][aLng], html.escape(" | ".join(r.get("done", [])) or "-"))
		return s + "</div>\n"

	def mainPage(self, aLng, aExt):
		"""The introduction and the contents: a link per series, the questions, the cases to improve"""
		s = head(aLng, None, "", aExt)
		s.append('<div class="intro">%s</div>\n' % html.escape(T["intro"][aLng] % MODEL))
		s.append('<div class="intro">%s</div>\n' % html.escape(T["steps"][aLng]))
		s.append('<div class="toc"><div class="lvl">%s</div>\n' % T["contents"][aLng])
		for g in self.groups:
			p = self.part[g["id"]]
			s.append('<div>%d. <a href="%s">%s</a> <span class="lvh">%s</span> (%d %s)</div>\n' % (int(p), pageName(aLng, p, aExt), html.escape(g["title"][aLng]),
					 LEVELS[g["level"]][aLng], sum(1 for c in g["cases"] if c in self.res), T["videos"][aLng]))
		if self.help:
			s.append('<div><a href="%s">%s</a> (%d)</div>\n' % (pageName(aLng, "help", aExt), T["questionsTitle"][aLng], len(self.help)))
		if self.bad:
			s.append('<div><a href="%s">%s</a> (%d)</div>\n' % (pageName(aLng, "improve", aExt), T["improve"][aLng], len(self.bad)))
		s.append("</div>\n")
		s.append(self.nav(aLng, "", aExt))
		return tail(s)

	def seriesPage(self, aLng, g, aExt):
		"""One series: a step by step tutorial, its videos in their order"""
		p = self.part[g["id"]]
		s = head(aLng, "%d. %s" % (int(p), g["title"][aLng]), p, aExt)
		s.append('<h2 id="%s">%d. %s <span class="lvh">%s</span></h2>\n' % (g["id"], int(p), html.escape(g["title"][aLng]), LEVELS[g["level"]][aLng]))
		s.append('<div class="intro">%s</div>\n' % html.escape(g["intro"][aLng]))
		aFirst = TCASES[g["cases"][0]].get("after")
		aFrom = groupOf(aFirst) if aFirst else None
		if aFrom and aFrom is not g:
			aStep = title(aFirst, self.res[aFirst], aLng) if aFirst in self.res else aFirst
			s.append('<div class="from">%s <a href="%s">%s</a> : %s</div>\n' % (T["continues"][aLng], self.caseLink(aLng, aFirst, aExt), html.escape(aFrom["title"][aLng]), html.escape(aStep)))
		aNum = 0
		for c in g["cases"]:
			if c in self.res:
				aNum += 1
				aAfter = TCASES[c].get("after")
				if aNum > 1 and aAfter and groupOf(aAfter) is not g:
					s.append('<div class="from">%s <a href="%s">%s</a></div>\n' % (T["startsFrom"][aLng], self.caseLink(aLng, aAfter, aExt),
							 html.escape(title(aAfter, self.res[aAfter], aLng) if aAfter in self.res else aAfter)))
				s.append(self.item(c, aLng, aExt, aNum=aNum))
		s.append(self.nav(aLng, p, aExt))
		return tail(s)

	def helpPage(self, aLng, aExt):
		"""The questions asked to the assistant on the first montage, and the requests asked as questions"""
		s = head(aLng, T["questionsTitle"][aLng], "help", aExt)
		s.append('<div class="intro">%s</div>\n' % html.escape(T["questions"][aLng]))
		for k in sorted(self.help, key=lambda k: (not self.res[k]["question"], k)):
			s.append(self.item(k, aLng, aExt))
		s.append(self.nav(aLng, "help", aExt))
		return tail(s)

	def improvePage(self, aLng, aExt):
		"""All the cases to improve, with the plan expected and done"""
		s = head(aLng, T["improve"][aLng], "improve", aExt)
		s.append('<div class="intro">%s</div>\n' % html.escape(T["improveIntro"][aLng]))
		for g in self.groups:
			aB = [c for c in g["cases"] if c in self.bad]
			if aB:
				s.append('<h2><a href="%s" style="color:white">%s</a></h2>\n' % (pageName(aLng, self.part[g["id"]], aExt), html.escape(self.partTitle(aLng, self.part[g["id"]]))))
				for c in aB:
					s.append(self.item(c, aLng, aExt, True))
		aB = sorted(k for k in self.bad if self.res[k]["bench"] == "help")
		if aB:
			s.append('<h2>%s</h2>\n' % T["questionsTitle"][aLng])
			for k in aB:
				s.append(self.item(k, aLng, aExt, True))
		s.append(self.nav(aLng, "improve", aExt))
		return tail(s)

	def pages(self, aLng, aExt):
		"""file name -> content of every page of a language"""
		aOut = {pageName(aLng, "", aExt): self.mainPage(aLng, aExt)}
		for g in self.groups:
			aOut[pageName(aLng, self.part[g["id"]], aExt)] = self.seriesPage(aLng, g, aExt)
		if self.help:
			aOut[pageName(aLng, "help", aExt)] = self.helpPage(aLng, aExt)
		if self.bad:
			aOut[pageName(aLng, "improve", aExt)] = self.improvePage(aLng, aExt)
		return aOut


# The PHP version of a page for the web server: ip.php loaded first (as the demos pages of the site, www/demos/en.php:
# the tutorials folder beside demos/), the links between the pages to their .php
PHP_HEAD = """<?php
$host=$_SERVER['HTTP_HOST'];
if($host !== "localhost"){
	require_once("../ip.php");
}
?>
"""


PAGE_RE = re.compile(r"^(index|fr|en|de|es|it|pt)(_[a-z0-9]+)?\.(html|php)$")


def main():
	aDir = sys.argv[1] if len(sys.argv) > 1 else os.path.join(ROOT, "log", "tutos")
	aOut = sys.argv[2] if len(sys.argv) > 2 else os.path.join(ROOT, "AI-Assistant-Tutos")
	os.makedirs(os.path.join(aOut, "videos"), exist_ok=True)
	aRes = load_results(aDir)
	for k, v in aRes.items():
		aBase = os.path.join(aOut, "videos", k.replace(":", "_"))
		encode(v["video"], aBase + ".mp4", aBase + ".preview.jpg")
	aRes2 = os.path.join(ROOT, "src", "com", "cubaix", "TDenlive", "res")
	shutil.copy(os.path.join(aRes2, "html", "stereoplayer.js"), os.path.join(aOut, "stereoplayer.js"))
	for l in LNGS:
		shutil.copy(os.path.join(aRes2, "imgs", l.upper() + ".png"), os.path.join(aOut, l.upper() + ".png"))
	shutil.copy(os.path.join(aRes2, "imgs", "icons", "3Denlive300.png"), os.path.join(aOut, "3Denlive.png"))
	aFont = os.path.join(aRes2, "fonts", "Roboto-Regular.ttf")
	if os.path.exists(aFont):
		shutil.copy(aFont, os.path.join(aOut, "Roboto-Regular.ttf"))
	aSite = Site(aRes)
	aWritten = set()
	for l in LNGS:
		for aExt in ("html", "php"):
			for aName, aHtml in aSite.pages(l, aExt).items():
				with open(os.path.join(aOut, aName), "w", encoding="utf-8") as f:
					f.write((PHP_HEAD if aExt == "php" else "") + aHtml)
				aWritten.add(aName)
	for aName in os.listdir(aOut):  # the pages of an older structure
		if PAGE_RE.match(aName) and aName not in aWritten:
			os.remove(os.path.join(aOut, aName))
	aPass = sum(1 for v in aRes.values() if v["result"].get("pass"))
	print("%d videos (%d as expected, %d to improve), %d pages -> %s" % (len(aRes), aPass, len(aRes) - aPass, len(aWritten), aOut))


if __name__ == "__main__":
	main()
