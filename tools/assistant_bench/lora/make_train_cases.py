#!/usr/bin/env python3
"""
The requests of the training bench (cases_train.json): the decisions the LoRA adapter of the decisions learns, made by
the real benches on these requests (run_real_bench.sh <model> train), never measured (make_dataset.py: split "train").
- Their own projects (projects.json: studio, album) and files of the disk (make_world.py: ~/Clips, ~/Photos...), so that
  the held-out bench (cases_heldout.json: demo, trip) stays a test of other words AND other things.
- Many uses (project, medias, lines, clips, fades, cuts, effects and their settings, speed, sound, 3D) x the 6 languages,
  each with the plan expected (the syntax of cases.json, read by truth.py to label the decisions).
    python3 make_train_cases.py [--out ../cases_train.json] [--seed 7]
A request equal to one of the plans or held-out benches is left out.
"""
import argparse
import json
import os
import random

HERE = os.path.dirname(os.path.abspath(__file__))
BENCH = os.path.abspath(os.path.join(HERE, ".."))
LNGS = ["EN", "FR", "DE", "ES", "IT", "PT"]

# The things of the projects, as the users name them (by language)
NAMES = {
	"Sea_sunset.mp4": {"EN": "the sunset video", "FR": "la vidéo du coucher de soleil", "DE": "das Sonnenuntergangsvideo", "ES": "el vídeo del atardecer", "IT": "il video del tramonto", "PT": "o vídeo do pôr do sol"},
	"Statue": {"EN": "the statue", "FR": "la statue", "DE": "die Statue", "ES": "la estatua", "IT": "la statua", "PT": "a estátua"},
	"Music.mp3": {"EN": "the music", "FR": "la musique", "DE": "die Musik", "ES": "la música", "IT": "la musica", "PT": "a música"},
	"Color": {"EN": "the color background", "FR": "le fond de couleur", "DE": "den Farbhintergrund", "ES": "el fondo de color", "IT": "lo sfondo colorato", "PT": "o fundo de cor"},
	"Mountain.jpg": {"EN": "the mountain photo", "FR": "la photo de la montagne", "DE": "das Bergfoto", "ES": "la foto de la montaña", "IT": "la foto della montagna", "PT": "a foto da montanha"},
	"Lake.jpg": {"EN": "the lake photo", "FR": "la photo du lac", "DE": "das Seefoto", "ES": "la foto del lago", "IT": "la foto del lago", "PT": "a foto do lago"},
	"Forest.mp4": {"EN": "the forest video", "FR": "la vidéo de la forêt", "DE": "das Waldvideo", "ES": "el vídeo del bosque", "IT": "il video della foresta", "PT": "o vídeo da floresta"},
	"Voice.wav": {"EN": "the voice", "FR": "la voix", "DE": "die Stimme", "ES": "la voz", "IT": "la voce", "PT": "a voz"},
	"Coaster_SBS.mp4": {"EN": "the roller coaster video", "FR": "la vidéo des montagnes russes", "DE": "das Achterbahnvideo", "ES": "el vídeo de la montaña rusa", "IT": "il video delle montagne russe", "PT": "o vídeo da montanha-russa"},
}
# The projects: their clips (media -> line) and their medias of the library only
PROJECTS = {
	"studio": {"clips": {"Color": "V1", "Sea_sunset.mp4": "V2", "Statue": "V3", "Music.mp3": "A1"},
			   "library": ["Coaster_SBS.mp4", "Mountain.jpg", "Voice.wav"], "lines": ["V1", "V2", "V3", "A1"]},
	"album": {"clips": {"Mountain.jpg": "V1", "Lake.jpg": "V1", "Forest.mp4": "V2", "Voice.wav": "A1"},
			  "library": ["Sea_sunset.mp4", "Music.mp3", "Statue"], "lines": ["V1", "V2", "A1"]},
}
VIDEO_CLIPS = {"studio": ["Sea_sunset.mp4"], "album": ["Mountain.jpg", "Lake.jpg", "Forest.mp4"]}
SOUND_CLIPS = {"studio": ["Music.mp3"], "album": ["Voice.wav"]}
TWO_D = {"Sea_sunset.mp4", "Mountain.jpg", "Lake.jpg"}

COLORS = {
	"Green": {"EN": "green", "FR": "vert", "DE": "grün", "ES": "verde", "IT": "verde", "PT": "verde"},
	"Yellow": {"EN": "yellow", "FR": "jaune", "DE": "gelb", "ES": "amarillo", "IT": "giallo", "PT": "amarelo"},
	"Gray": {"EN": "gray", "FR": "gris", "DE": "grau", "ES": "gris", "IT": "grigio", "PT": "cinzento"},
	"Orange": {"EN": "orange", "FR": "orange", "DE": "orange", "ES": "naranja", "IT": "arancione", "PT": "laranja"},
	"Purple": {"EN": "purple", "FR": "violet", "DE": "lila", "ES": "morado", "IT": "viola", "PT": "roxo"},
	"Black": {"EN": "black", "FR": "noir", "DE": "schwarz", "ES": "negro", "IT": "nero", "PT": "preto"},
	"White": {"EN": "white", "FR": "blanc", "DE": "weiß", "ES": "blanco", "IT": "bianco", "PT": "branco"},
	"Blue": {"EN": "blue", "FR": "bleu", "DE": "blau", "ES": "azul", "IT": "blu", "PT": "azul"},
}
# German adjective after "einen" (masculine accusative): einen grünen Hintergrund
DE_ACC = {"Green": "grünen", "Yellow": "gelben", "Gray": "grauen", "Orange": "orangen", "Purple": "lila", "Black": "schwarzen", "White": "weißen", "Blue": "blauen"}


# Article contractions after the names are put in the sentences ("de le" = "du"...)
CONTRACT = {
	"FR": [(" de le ", " du "), (" à le ", " au "), (" de les ", " des "), (" à les ", " aux ")],
	"DE": [(" von das ", " vom "), (" von den ", " vom "), (" von die ", " von der "), (" zu das ", " zum "), (" zu den ", " zum "), (" zu die ", " zur ")],
	"ES": [(" a el ", " al "), (" de el ", " del ")],
	"IT": [(" di il ", " del "), (" a il ", " al "), (" su il ", " sul "), (" di la ", " della "), (" a la ", " alla "), (" su la ", " sulla "),
		   (" di lo ", " dello "), (" a lo ", " allo "), (" su lo ", " sullo "), (" di le ", " delle "), (" a le ", " alle "), (" su le ", " sulle ")],
	"PT": [(" de o ", " do "), (" de a ", " da "), (" em o ", " no "), (" em a ", " na "), (" a o ", " ao "), (" a a ", " à "), (" de os ", " dos "), (" de as ", " das ")],
}


def clock(s):
	return "00:00:%02d:00" % s


def pick(aL, aRnd):
	return aL[aRnd.randrange(len(aL))]


def cases(aRnd):
	"""(lng, project, request, expect, cat) of every use"""
	out = []

	def add(cat, proj, lng, req, exp, setup=None):
		for x, y in CONTRACT.get(lng, []):
			req = req.replace(x, y)
		if lng in ("FR", "IT"):
			#"violet" / "viola" name the palette's Violet as well as its Purple: both right
			exp = [e.replace("color=Purple", "color=Purple|Violet") for e in exp]
		out.append({"cat": cat, "project": proj, "lng": lng, "request": req, "expect": exp, "setup": setup})

	# ---- project
	for lng in LNGS:
		for name, col in [("Montagne", "Green"), ("Concert", "Gray"), ("Voyage2025", "Yellow"), ("Mariage", "Purple")][: 2]:
			c = COLORS[col][lng]
			req = {"EN": "Create a new project %s with a %s background" % (name, c),
				   "FR": "Crée un nouveau projet %s avec un fond %s" % (name, c),
				   "DE": "Erstelle ein neues Projekt %s mit einem %s Hintergrund" % (name, DE_ACC[col]),
				   "ES": "Crea un proyecto nuevo %s con un fondo %s" % (name, c),
				   "IT": "Crea un nuovo progetto %s con uno sfondo %s" % (name, c),
				   "PT": "Cria um novo projeto %s com um fundo %s" % (name, c)}[lng]
			add("project", "empty", lng, req, ["save_project_as name=" + name, "add_background color=" + col])
		for proj in ["Holidays", "Mountain"]:
			req = {"EN": "Open the %s project" % proj, "FR": "Ouvre le projet %s" % proj, "DE": "Öffne bitte das Projekt %s" % proj,
				   "ES": "Abre el proyecto %s, por favor" % proj, "IT": "Apri il progetto %s" % proj, "PT": "Abre o projeto %s" % proj}[lng]
			add("project", "studio", lng, req, ["open_project name=" + proj])
		req = {"EN": "Save my work", "FR": "Sauvegarde mon travail", "DE": "Speichere meine Arbeit", "ES": "Guarda mi trabajo",
			   "IT": "Salva il mio lavoro", "PT": "Grava o meu trabalho"}[lng]
		add("project", "studio", lng, req, ["save_project"])
		req = {"EN": "Save the project as Studio2", "FR": "Enregistre le projet sous le nom Studio2", "DE": "Speichere das Projekt unter dem Namen Studio2",
			   "ES": "Guarda el proyecto con el nombre Studio2", "IT": "Salva il progetto con il nome Studio2", "PT": "Guarda o projeto como Studio2"}[lng]
		add("project", "studio", lng, req, ["save_project_as name=Studio2"])
		req = {"EN": "Cancel what you just did", "FR": "Défais ce que tu viens de faire", "DE": "Mach das Letzte rückgängig", "ES": "Deshaz lo último",
			   "IT": "Annulla l'ultima azione", "PT": "Desfaz a última alteração"}[lng]
		# Something to undo first (the history of a project just opened is empty), as p07 / p08 of the plans
		add("project", "studio", lng, req, ["undo count=1"], ["select_clip name=Sea_sunset.mp4 line=V2", "type key=ClipFadeIn text=00:00:01:00"])

	# ---- medias: files of the disk (make_world.py: the training files)
	FILES = [("2d", "~/Clips/mer.mp4", {"EN": "Import the video %s", "FR": "Importe la vidéo %s", "DE": "Importiere das Video %s", "ES": "Importa el vídeo %s", "IT": "Importa il video %s", "PT": "Importa o vídeo %s"}),
			 ("2d", "~/Photos/chateau.jpg", {"EN": "Add the photo %s to the library", "FR": "Ajoute la photo %s à la bibliothèque", "DE": "Füge das Foto %s zur Bibliothek hinzu", "ES": "Añade la foto %s a la biblioteca", "IT": "Aggiungi la foto %s alla libreria", "PT": "Adiciona a foto %s à biblioteca"}),
			 ("sound", "~/Sons/pluie.mp3", {"EN": "Add the sound %s", "FR": "Ajoute le son %s", "DE": "Füge den Ton %s hinzu", "ES": "Añade el sonido %s", "IT": "Aggiungi il suono %s", "PT": "Adiciona o som %s"}),
			 ("parallel", "~/3D/vallee_SBS.mp4", {"EN": "Import %s, it is a side by side 3D video", "FR": "Importe %s, c'est une vidéo 3D en côte à côte", "DE": "Importiere %s, ein 3D-Video nebeneinander", "ES": "Importa %s, es un vídeo 3D lado a lado", "IT": "Importa %s, è un video 3D affiancato", "PT": "Importa %s, é um vídeo 3D lado a lado"}),
			 ("crossed", "~/3D/pont_X.mp4", {"EN": "Add the crossed view video %s", "FR": "Ajoute la vidéo en vues croisées %s", "DE": "Füge das Video mit gekreuzten Ansichten %s hinzu", "ES": "Añade el vídeo de vistas cruzadas %s", "IT": "Aggiungi il video a viste incrociate %s", "PT": "Adiciona o vídeo de vistas cruzadas %s"}),
			 ("anaglyph", "~/Anaglyphes/tour.png", {"EN": "Import the red cyan anaglyph %s", "FR": "Importe l'anaglyphe rouge cyan %s", "DE": "Importiere das Rot-Cyan-Anaglyphenbild %s", "ES": "Importa el anaglifo rojo cian %s", "IT": "Importa l'anaglifo rosso ciano %s", "PT": "Importa o anáglifo vermelho ciano %s"})]
	for lng in LNGS:
		for lay, path, T in FILES:
			add("media", "studio", lng, T[lng] % path, ["add_media layout=%s path=%s" % (lay, path)])
		req = {"EN": "Add the video ~/Clips/mer.mp4 and put it on the timeline", "FR": "Ajoute la vidéo ~/Clips/mer.mp4 et mets-la dans la timeline",
			   "DE": "Füge das Video ~/Clips/mer.mp4 hinzu und lege es auf die Zeitleiste", "ES": "Añade el vídeo ~/Clips/mer.mp4 y ponlo en la línea de tiempo",
			   "IT": "Aggiungi il video ~/Clips/mer.mp4 e mettilo sulla timeline", "PT": "Adiciona o vídeo ~/Clips/mer.mp4 e põe-no na linha do tempo"}[lng]
		add("media", "empty", lng, req, ["add_media layout=2d path=~/Clips/mer.mp4", "add_to_timeline name=mer.mp4"])
		# library -> time lines
		for m in ["Coaster_SBS.mp4", "Mountain.jpg"]:
			n = NAMES[m][lng]
			req = {"EN": "Put %s on the timeline" % n, "FR": "Mets %s dans la timeline" % n, "DE": "Lege %s auf die Zeitleiste" % n,
				   "ES": "Pon %s en la línea de tiempo" % n, "IT": "Metti %s sulla timeline" % n, "PT": "Põe %s na linha do tempo" % n}[lng]
			add("media", "studio", lng, req, ["add_to_timeline name=" + m])
		n = NAMES["Voice.wav"][lng]
		req = {"EN": "Put %s on the line A1" % n, "FR": "Mets %s sur la ligne A1" % n, "DE": "Lege %s auf die Spur A1" % n,
			   "ES": "Pon %s en la línea A1" % n, "IT": "Metti %s sulla linea A1" % n, "PT": "Põe %s na linha A1" % n}[lng]
		add("media", "studio", lng, req, ["select_line line=A1", "add_to_timeline name=Voice.wav"])
		n = NAMES["Mountain.jpg"][lng]
		req = {"EN": "Add %s on V3" % n, "FR": "Ajoute %s en V3" % n, "DE": "Füge %s auf V3 hinzu" % n,
			   "ES": "Añade %s en V3" % n, "IT": "Aggiungi %s su V3" % n, "PT": "Adiciona %s em V3" % n}[lng]
		add("media", "studio", lng, req, ["select_line line=V3", "add_to_timeline name=Mountain.jpg"])
		col = ["Orange", "Purple", "Yellow", "Gray", "Green", "White"][LNGS.index(lng)]
		c = COLORS[col][lng]
		req = {"EN": "Make a %s color clip" % c, "FR": "Fais un clip de couleur %s" % c, "DE": "Mach einen Farbclip in %s" % c,
			   "ES": "Haz un clip de color %s" % c, "IT": "Fai una clip di colore %s" % c, "PT": "Faz um clipe de cor %s" % c}[lng]
		add("media", "album", lng, req, ["add_color_clip color=" + col])
		req = {"EN": "Put a %s background under everything" % c, "FR": "Mets un fond %s sous tout le reste" % c, "DE": "Leg einen %s Hintergrund unter alles" % DE_ACC[col],
			   "ES": "Pon un fondo %s debajo de todo" % c, "IT": "Metti uno sfondo %s sotto tutto" % c, "PT": "Põe um fundo %s por baixo de tudo" % c}[lng]
		add("media", "album", lng, req, ["add_background color=" + col])

	# ---- clips: delete, cut, fades, start, duration, lines
	for proj, P in PROJECTS.items():
		for lng in LNGS:
			for m, line in P["clips"].items():
				n = NAMES[m][lng]
				if m != "Color":
					req = pick([{"EN": "Delete %s" % n, "FR": "Supprime %s" % n, "DE": "Lösche %s" % n, "ES": "Borra %s" % n, "IT": "Elimina %s" % n, "PT": "Apaga %s" % n},
								{"EN": "Remove the clip of %s" % n.replace("the ", ""), "FR": "Enlève le clip de %s" % n, "DE": "Entferne den Clip von %s" % n,
								 "ES": "Quita el clip de %s" % n, "IT": "Togli la clip di %s" % n, "PT": "Tira o clipe de %s" % n}], aRnd)[lng]
					add("edit", proj, lng, req, ["delete_clip clip=%s line=%s" % (m, line)])
				if m in ("Sea_sunset.mp4", "Forest.mp4", "Music.mp3", "Voice.wav"):
					t = aRnd.choice([3, 4, 6])
					req = pick([{"EN": "Cut %s at %d seconds" % (n, t), "FR": "Coupe %s à %d secondes" % (n, t), "DE": "Schneide %s bei %d Sekunden" % (n, t),
								 "ES": "Corta %s en el segundo %d" % (n, t), "IT": "Taglia %s al secondo %d" % (n, t), "PT": "Corta %s aos %d segundos" % (n, t)},
								{"EN": "Split %s in two at %d s" % (n, t), "FR": "Coupe %s en deux à %d s" % (n, t), "DE": "Teile %s bei %d s in zwei" % (n, t),
								 "ES": "Divide %s en dos a los %d s" % (n, t), "IT": "Dividi %s in due a %d s" % (n, t), "PT": "Divide %s em dois aos %d s" % (n, t)}], aRnd)[lng]
					add("edit", proj, lng, req, ["set_time time=" + clock(t), "select_clip name=%s line=%s" % (m, line), "click key=CutAtPos"])
				if m != "Color":
					t = aRnd.choice([1, 2, 3])
					s = {"EN": ("second" if t == 1 else "seconds"), "FR": ("seconde" if t == 1 else "secondes"), "DE": ("Sekunde" if t == 1 else "Sekunden"),
						 "ES": ("segundo" if t == 1 else "segundos"), "IT": ("secondo" if t == 1 else "secondi"), "PT": ("segundo" if t == 1 else "segundos")}[lng]
					fin = aRnd.random() < 0.5
					if fin:
						req = {"EN": "Add a %d %s fade in to %s" % (t, s, n), "FR": "Ajoute un fondu d'entrée de %d %s à %s" % (t, s, n), "DE": "Blende %s in %d %s ein" % (n, t, s),
							   "ES": "Pon un fundido de entrada de %d %s a %s" % (t, s, n), "IT": "Metti una dissolvenza in entrata di %d %s su %s" % (t, s, n), "PT": "Põe um fade in de %d %s em %s" % (t, s, n)}[lng]
						add("edit", proj, lng, req, ["select_clip name=%s line=%s" % (m, line), "type key=ClipFadeIn text=" + clock(t)])
					else:
						req = {"EN": "Fade out %s over %d %s" % (n, t, s), "FR": "Fais un fondu de sortie de %d %s sur %s" % (t, s, n), "DE": "Blende %s in %d %s aus" % (n, t, s),
							   "ES": "Haz un fundido de salida de %d %s en %s" % (t, s, n), "IT": "Fai una dissolvenza in uscita di %d %s su %s" % (t, s, n), "PT": "Faz um fade out de %d %s em %s" % (t, s, n)}[lng]
						add("edit", proj, lng, req, ["select_clip name=%s line=%s" % (m, line), "type key=ClipFadeOut text=" + clock(t)])
				if m in ("Statue", "Music.mp3", "Forest.mp4", "Voice.wav"):
					t = aRnd.choice([2, 3, 5])
					req = {"EN": ("Make %s start at %d second" if t == 1 else "Make %s start at %d seconds") % (n, t), "FR": "Fais démarrer %s à %d secondes" % (n, t), "DE": "Lass %s bei %d Sekunden beginnen" % (n, t),
						   "ES": "Haz que %s empiece en el segundo %d" % (n, t), "IT": "Fai iniziare %s al secondo %d" % (n, t), "PT": "Faz %s começar aos %d segundos" % (n, t)}[lng]
					add("edit", proj, lng, req, ["select_clip name=%s line=%s" % (m, line), "type key=ClipStartTime text=" + clock(t)])
				if m in ("Sea_sunset.mp4", "Forest.mp4"):
					t = aRnd.choice([5, 6, 8])
					req = {"EN": "Shorten %s to %d seconds" % (n, t), "FR": "Raccourcis %s à %d secondes" % (n, t), "DE": "Kürze %s auf %d Sekunden" % (n, t),
						   "ES": "Acorta %s a %d segundos" % (n, t), "IT": "Accorcia %s a %d secondi" % (n, t), "PT": "Encurta %s para %d segundos" % (n, t)}[lng]
					add("edit", proj, lng, req, ["select_clip name=%s line=%s" % (m, line), "type key=ClipDuration text=" + clock(t)])
			# lines
			if proj == "studio":
				n = NAMES["Statue"][lng]
				req = {"EN": "Move %s down to the line V2" % n, "FR": "Descends %s sur la ligne V2" % n, "DE": "Verschiebe %s auf die Spur V2" % n,
					   "ES": "Baja %s a la línea V2" % n, "IT": "Sposta %s sulla linea V2" % n, "PT": "Move %s para a linha V2" % n}[lng]
				add("edit", proj, lng, req, ["select_clip name=Statue line=V3", "click key=MoveClipDown"])
				n = NAMES["Sea_sunset.mp4"][lng]
				req = {"EN": "Move %s to V3" % n, "FR": "Monte %s en V3" % n, "DE": "Verschiebe %s auf V3" % n,
					   "ES": "Sube %s a V3" % n, "IT": "Sposta %s su V3" % n, "PT": "Sobe %s para V3" % n}[lng]
				add("edit", proj, lng, req, ["select_clip name=Sea_sunset.mp4 line=V2", "click key=MoveClipUp"])
			else:
				n = NAMES["Lake.jpg"][lng]
				req = {"EN": "Move %s to the line V2" % n, "FR": "Déplace %s sur la ligne V2" % n, "DE": "Verschiebe %s auf die Spur V2" % n,
					   "ES": "Mueve %s a la línea V2" % n, "IT": "Sposta %s sulla linea V2" % n, "PT": "Move %s para a linha V2" % n}[lng]
				add("edit", proj, lng, req, ["select_clip name=Lake.jpg line=V1", "click key=MoveClipUp"])

	# ---- effects: (processor, key, range, words by language) on the image clips; speed and volume on sounds and videos
	FX = [
		("BrightnessContrast", "Brightness", "500..1500", {"EN": "Make %s a little brighter", "FR": "Éclaircis un peu %s", "DE": "Mach %s etwas heller", "ES": "Aclara un poco %s", "IT": "Schiarisci un po' %s", "PT": "Clareia um pouco %s"}),
		("BrightnessContrast", "Brightness", "-5000..-2500", {"EN": "Make %s much darker", "FR": "Rends %s beaucoup plus sombre", "DE": "Mach %s viel dunkler", "ES": "Oscurece mucho %s", "IT": "Scurisci molto %s", "PT": "Escurece muito %s"}),
		("BrightnessContrast", "Contrast", "300..1200", {"EN": "Increase the contrast of %s", "FR": "Augmente le contraste de %s", "DE": "Erhöhe den Kontrast von %s", "ES": "Sube el contraste de %s", "IT": "Aumenta il contrasto di %s", "PT": "Aumenta o contraste de %s"}),
		("BrightnessContrast", "Contrast", "-1200..-300", {"EN": "Lower the contrast of %s", "FR": "Baisse le contraste de %s", "DE": "Verringere den Kontrast von %s", "ES": "Baja el contraste de %s", "IT": "Riduci il contrasto di %s", "PT": "Baixa o contraste de %s"}),
		("HueSaturation", "Saturation", "-10000..-9000", {"EN": "Turn %s to black and white", "FR": "Passe %s en noir et blanc", "DE": "Mach %s schwarzweiß", "ES": "Pasa %s a blanco y negro", "IT": "Metti %s in bianco e nero", "PT": "Põe %s a preto e branco"}),
		("HueSaturation", "Saturation", "-1500..-100", {"EN": "Make the colors of %s less saturated", "FR": "Désature un peu les couleurs de %s", "DE": "Mach die Farben von %s weniger gesättigt", "ES": "Desatura un poco los colores de %s", "IT": "Desatura un po' i colori di %s", "PT": "Dessatura um pouco as cores de %s"}),
		("ColorTemperature", "ColorTemperature_kelvin", "3000..6000", {"EN": "Give %s warmer colors", "FR": "Donne des couleurs plus chaudes à %s", "DE": "Mach die Farben von %s wärmer", "ES": "Dale colores más cálidos a %s", "IT": "Dai colori più caldi a %s", "PT": "Dá cores mais quentes a %s"}),
		("ColorTemperature", "ColorTemperature_kelvin", "7000..10000", {"EN": "Make %s look colder", "FR": "Refroidis les couleurs de %s", "DE": "Mach %s kühler", "ES": "Enfría los colores de %s", "IT": "Raffredda i colori di %s", "PT": "Arrefece as cores de %s"}),
		("Sharpen", "Sharpen_amount", "110..400", {"EN": "Sharpen %s", "FR": "Rends %s plus net", "DE": "Schärfe %s nach", "ES": "Haz %s más nítido", "IT": "Aumenta la nitidezza di %s", "PT": "Torna %s mais nítido"}),
		("Vignette", None, None, {"EN": "Add a vignette to %s", "FR": "Ajoute un vignettage à %s", "DE": "Füge eine Vignette zu %s hinzu", "ES": "Añade una viñeta a %s", "IT": "Aggiungi una vignettatura a %s", "PT": "Adiciona uma vinheta a %s"}),
		("Grain", None, None, {"EN": "Add film grain to %s", "FR": "Ajoute du grain argentique à %s", "DE": "Füge Filmkorn zu %s hinzu", "ES": "Añade grano de película a %s", "IT": "Aggiungi la grana della pellicola a %s", "PT": "Adiciona grão de filme a %s"}),
	]
	DEPTH = {"EN": "Convert %s to 3D", "FR": "Transforme %s en 3D", "DE": "Wandle %s in 3D um", "ES": "Pasa %s a 3D", "IT": "Trasforma %s in 3D", "PT": "Transforma %s em 3D"}
	for proj in PROJECTS:
		for lng in LNGS:
			for m in VIDEO_CLIPS[proj]:
				n = NAMES[m][lng]
				for proc, key, rng, T in aRnd.sample(FX, 6 if proj == "studio" else 3):
					exp = ["add_processor name=%s clip=%s" % (proc, m)]
					if key:
						exp.append("set_value key=%s value=%s" % (key, rng))
					add("effect", proj, lng, T[lng] % n, exp)
				if m in TWO_D:
					add("effect", proj, lng, DEPTH[lng] % n, ["add_processor name=Depthmap clip=" + m])
			for m in SOUND_CLIPS[proj]:
				n = NAMES[m][lng]
				for rng, T in [("2000..9000", {"EN": "Make %s quieter", "FR": "Baisse le volume de %s", "DE": "Mach %s leiser", "ES": "Baja el volumen de %s", "IT": "Abbassa il volume di %s", "PT": "Baixa o volume de %s"}),
							   ("12000..20000", {"EN": "Turn %s up", "FR": "Monte le volume de %s", "DE": "Mach %s lauter", "ES": "Sube el volumen de %s", "IT": "Alza il volume di %s", "PT": "Aumenta o volume de %s"}),
							   ("0..0", {"EN": "Mute %s", "FR": "Coupe le son de %s", "DE": "Schalte %s stumm", "ES": "Silencia %s", "IT": "Silenzia %s", "PT": "Silencia %s"})]:
					add("effect", proj, lng, T[lng] % n, ["add_processor name=Volume clip=" + m, "set_value key=Gain value=" + rng])
			m = VIDEO_CLIPS[proj][-1] if proj == "album" else SOUND_CLIPS[proj][0]
			n = NAMES[m][lng]
			for pct, T in [("50", {"EN": "Play %s at half speed", "FR": "Lis %s à mi-vitesse", "DE": "Spiel %s mit halber Geschwindigkeit ab", "ES": "Reproduce %s a media velocidad", "IT": "Riproduci %s a metà velocità", "PT": "Reproduz %s a metade da velocidade"}),
						   ("200", {"EN": "Speed %s up two times", "FR": "Accélère %s deux fois", "DE": "Mach %s doppelt so schnell", "ES": "Acelera %s dos veces", "IT": "Accelera %s due volte", "PT": "Acelera %s duas vezes"})]:
				add("effect", proj, lng, T[lng] % n, ["add_processor name=Speed clip=" + m, "type key=SpeedPercent text=" + pct])

	# ---- 3D: the statue of the studio (turns, spin), new models (empty project)
	for lng in LNGS:
		n = NAMES["Statue"][lng]
		for deg, axis, T in [(360, "y", {"EN": "Make %s turn around itself once during the clip", "FR": "Fais tourner %s une fois sur elle-même pendant le clip", "DE": "Lass %s sich während des Clips einmal um sich selbst drehen",
										   "ES": "Haz que %s gire una vez sobre sí misma durante el clip", "IT": "Fai girare %s una volta su sé stessa durante la clip", "PT": "Faz %s girar uma vez sobre si mesma durante o clipe"}),
							 (720, "y", {"EN": "Make %s do two full turns over its clip", "FR": "Fais faire deux tours complets à %s sur la durée du clip", "DE": "Lass %s während ihres Clips zwei volle Drehungen machen",
										 "ES": "Haz que %s dé dos vueltas completas durante su clip", "IT": "Fai fare due giri completi a %s durante la clip", "PT": "Faz %s dar duas voltas completas durante o clipe"}),
							 (360, "x", {"EN": "Make %s do a somersault during the clip", "FR": "Fais faire un salto à %s pendant le clip", "DE": "Lass %s während des Clips einen Salto machen",
										 "ES": "Haz que %s dé una voltereta durante el clip", "IT": "Fai fare una capriola a %s durante la clip", "PT": "Faz %s dar uma cambalhota durante o clipe"})]:
			add("3d", "studio", lng, T[lng] % n, ["edit_3d_clip clip=Statue rotate=%d axis=%s" % (deg, axis)])
		req = {"EN": "Make %s rotate all the time" % n, "FR": "Fais tourner %s sans arrêt" % n, "DE": "Lass %s die ganze Zeit drehen" % n,
			   "ES": "Haz que %s gire sin parar" % n, "IT": "Fai ruotare %s di continuo" % n, "PT": "Faz %s rodar sem parar" % n}[lng]
		add("3d", "studio", lng, req, ["edit_3d_model name=Statue spin=*"])
		word, col = [("Fin", "Yellow"), ("Bravo", "Green"), ("Ciao", "Orange"), ("Hola", "Purple"), ("Fim", "White"), ("End", "Blue")][LNGS.index(lng)]
		c = COLORS[col][lng]
		req = {"EN": "Make a %s 3D title %s" % (c, word), "FR": "Crée un titre 3D %s en %s" % (word, c), "DE": "Erstelle einen 3D-Titel %s in %s" % (word, c),
			   "ES": "Crea un título 3D %s en %s" % (word, c), "IT": "Crea un titolo 3D %s %s" % (word, c), "PT": "Cria um título 3D %s em %s" % (word, c)}[lng]
		add("3d", "empty", lng, req, ["build_3d_model name=* add_to_timeline=false", "object shape=text text=%s color=%s thickness=*" % (word, col), "..."])
		shape, sc = [("sphere", "Black"), ("cube", "Green"), ("cylinder", "Gray"), ("cone", "Orange"), ("torus", "Purple"), ("pyramid", "Yellow")][LNGS.index(lng)]
		SH = {"sphere": {"EN": "sphere", "FR": "sphère", "DE": "Kugel", "ES": "esfera", "IT": "sfera", "PT": "esfera"},
			  "cube": {"EN": "cube", "FR": "cube", "DE": "Würfel", "ES": "cubo", "IT": "cubo", "PT": "cubo"},
			  "cylinder": {"EN": "cylinder", "FR": "cylindre", "DE": "Zylinder", "ES": "cilindro", "IT": "cilindro", "PT": "cilindro"},
			  "cone": {"EN": "cone", "FR": "cône", "DE": "Kegel", "ES": "cono", "IT": "cono", "PT": "cone"},
			  "torus": {"EN": "torus", "FR": "tore", "DE": "Torus", "ES": "toro", "IT": "toro", "PT": "toro"},
			  "pyramid": {"EN": "pyramid", "FR": "pyramide", "DE": "Pyramide", "ES": "pirámide", "IT": "piramide", "PT": "pirâmide"}}[shape][lng]
		c = COLORS[sc][lng]
		req = {"EN": "Make a black 3D sphere", "FR": "Fais un cube 3D vert", "DE": "Mach einen grauen 3D-Zylinder",
			   "ES": "Haz un cono 3D naranja", "IT": "Fai un toro 3D viola", "PT": "Faz uma pirâmide 3D amarela"}[lng]
		add("3d", "empty", lng, req, ["build_3d_model name=* add_to_timeline=false", "object shape=%s color=%s" % (shape, sc), "..."])

	# ---- several tasks
	for lng in LNGS:
		n = NAMES["Sea_sunset.mp4"][lng]
		req = {"EN": "Make %s brighter and save the project" % n, "FR": "Rends %s plus lumineuse et enregistre le projet" % n, "DE": "Mach %s heller und speichere das Projekt" % n,
			   "ES": "Haz %s más luminoso y guarda el proyecto" % n, "IT": "Rendi %s più luminoso e salva il progetto" % n, "PT": "Torna %s mais luminoso e guarda o projeto" % n}[lng]
		add("multi", "studio", lng, req, ["add_processor name=BrightnessContrast clip=Sea_sunset.mp4", "set_value key=Brightness value=500..2500", "save_project"])
		m = NAMES["Music.mp3"][lng]
		req = {"EN": "Delete the music and add a 2 second fade out to %s" % n, "FR": "Supprime la musique et ajoute un fondu de sortie de 2 secondes à %s" % n,
			   "DE": "Lösche die Musik und blende %s in 2 Sekunden aus" % n, "ES": "Borra la música y pon un fundido de salida de 2 segundos a %s" % n,
			   "IT": "Elimina la musica e metti una dissolvenza in uscita di 2 secondi su %s" % n, "PT": "Apaga a música e põe um fade out de 2 segundos em %s" % n}[lng]
		add("multi", "studio", lng, req, ["delete_clip clip=Music.mp3 line=A1", "select_clip name=Sea_sunset.mp4 line=V2", "type key=ClipFadeOut text=" + clock(2)])
		f = NAMES["Forest.mp4"][lng]
		req = {"EN": "Convert %s to 3D and make %s warmer", "FR": "Passe %s en 3D et réchauffe les couleurs de %s", "DE": "Wandle %s in 3D um und mach %s wärmer",
			   "ES": "Pasa %s a 3D y calienta los colores de %s", "IT": "Trasforma %s in 3D e scalda i colori di %s",
			   "PT": "Transforma %s em 3D e aquece as cores de %s"}[lng] % (NAMES["Lake.jpg"][lng], f)
		add("multi", "album", lng, req, ["add_processor name=Depthmap clip=Lake.jpg", "add_processor name=ColorTemperature clip=Forest.mp4", "set_value key=ColorTemperature_kelvin value=3000..6000"])
		col = ["Gray", "Black", "White", "Blue", "Green", "Orange"][LNGS.index(lng)]
		c = COLORS[col][lng]
		req = {"EN": "Create the project Expo with a %s background and import ~/Photos/chateau.jpg" % c, "FR": "Crée le projet Expo avec un fond %s et importe ~/Photos/chateau.jpg" % c,
			   "DE": "Erstelle das Projekt Expo mit einem %s Hintergrund und importiere ~/Photos/chateau.jpg" % DE_ACC[col], "ES": "Crea el proyecto Expo con un fondo %s e importa ~/Photos/chateau.jpg" % c,
			   "IT": "Crea il progetto Expo con uno sfondo %s e importa ~/Photos/chateau.jpg" % c, "PT": "Cria o projeto Expo com um fundo %s e importa ~/Photos/chateau.jpg" % c}[lng]
		add("multi", "empty", lng, req, ["save_project_as name=Expo", "add_background color=" + col, "add_media layout=2d path=~/Photos/chateau.jpg"])
	return out


def main():
	aP = argparse.ArgumentParser()
	aP.add_argument("--out", default=os.path.join(BENCH, "cases_train.json"))
	aP.add_argument("--seed", type=int, default=7)
	aArgs = aP.parse_args()
	aRnd = random.Random(aArgs.seed)
	aSeen = set()
	for f in ("cases.json", "cases_heldout.json"):
		for c in json.load(open(os.path.join(BENCH, f), encoding="utf-8"))["cases"]:
			aSeen.add(c["request"].strip().lower())
	aOut, aN = [], {}
	for c in cases(aRnd):
		k = c["request"].strip().lower()
		if k in aSeen:
			continue
		aSeen.add(k)
		aN[c["lng"]] = aN.get(c["lng"], 0) + 1
		c["id"] = "r%03d" % (len(aOut) + 1)
		aC = {"id": c["id"], "cat": c["cat"], "lng": c["lng"], "project": c["project"], "request": c["request"], "expect": c["expect"]}
		if c.get("setup"):
			aC["setup"] = c["setup"]
		aOut.append(aC)
	with open(aArgs.out, "w", encoding="utf-8") as f:
		f.write('{"cases": [\n' + ",\n".join("  " + json.dumps(c, ensure_ascii=False) for c in aOut) + "\n]}\n")
	cats = {}
	for c in aOut:
		cats[c["cat"]] = cats.get(c["cat"], 0) + 1
	print(len(aOut), "cases", aN, cats)


if __name__ == "__main__":
	main()
