#!/usr/bin/env python3
"""Writes tools/assistant_bench/tutos/tutos.json: the tutorials of the AI assistant as chains of cases (each "after" the case
whose montage it continues), grouped like the demos of 3denlive.com/demos, with their titles in the 6 languages."""
import json, sys

V = "Les 50 ans de la station du Corbier en Savoie.mp4"
VP = "~/Videos/" + V
G = []   # groups
C = []   # cases


def group(gid, lng, subject, level, titles, intro):
	G.append({"id": gid, "lng": lng, "subject": subject, "level": level, "title": titles, "intro": intro, "cases": []})


LANGS = ["FR", "EN", "DE", "ES", "IT", "PT"]


def case(cid, after, request, expect, titles, project=None, conf=None):
	"""A case; its language (and the language of the interface of its video) taken in turn in LANGS, so that a series is
	not in one language: request = its text in that language (titles + the request written in the language of the group)"""
	g = G[-1]
	aAll = dict(titles)
	aAll[g["lng"].lower()] = request
	aLng = LANGS[(len(G)-1+len(g["cases"])) % len(LANGS)]
	if aLng.lower() not in aAll:
		aLng = g["lng"]
	c = {"id": cid, "group": g["id"], "cat": g["subject"], "lng": aLng, "request": aAll[aLng.lower()], "expect": expect,
		 "titles": {k: v for k, v in aAll.items() if k != aLng.lower()}}
	if conf:
		c["conf"] = conf
	if after:
		c["after"] = after
	else:
		c["project"] = project or "empty"
	g["cases"].append(cid)
	C.append(c)


# ---------------------------------------------------------------- 1. The first montage, step by step (main tutorial)
group("first", "FR", "edit", 1,
	{"en": "Your first montage, step by step", "fr": "Votre premier montage, pas à pas", "de": "Ihre erste Montage, Schritt für Schritt",
	 "es": "Su primer montaje, paso a paso", "it": "Il vostro primo montaggio, passo dopo passo", "pt": "A sua primeira montagem, passo a passo"},
	{"en": "A project, a 2D video with its fades, converted to stereo 3D, a 3D title that turns at its end, a black background under everything.",
	 "fr": "Un projet, une vidéo 2D avec ses fondus, convertie en 3D stéréo, un titre 3D qui tourne à la fin, un fond noir sous l'ensemble.",
	 "de": "Ein Projekt, ein 2D-Video mit Blenden, in Stereo-3D umgewandelt, ein 3D-Titel, der sich am Ende dreht, ein schwarzer Hintergrund unter allem.",
	 "es": "Un proyecto, un vídeo 2D con sus fundidos, convertido a 3D estéreo, un título 3D que gira al final y un fondo negro debajo de todo.",
	 "it": "Un progetto, un video 2D con le sue dissolvenze, convertito in 3D stereo, un titolo 3D che gira alla fine, uno sfondo nero sotto tutto.",
	 "pt": "Um projeto, um vídeo 2D com os seus fundidos, convertido em 3D estéreo, um título 3D que gira no fim e um fundo preto por baixo de tudo."})
case("f1", None, "Crée un nouveau projet Montagne", ["save_project_as name=Montagne"],
	{"en": "Create a new project Montagne", "de": "Erstelle ein neues Projekt Montagne", "es": "Crea un nuevo proyecto Montagne",
	 "it": "Crea un nuovo progetto Montagne", "pt": "Cria um novo projeto Montagne"})
case("f2", "f1", "Ajoute la vidéo " + VP + " dans la timeline",
	["add_media layout=2d path=" + VP, "add_to_timeline name=" + V],
	{"en": "Add the video " + VP + " to the time line", "de": "Füge das Video " + VP + " in die Zeitleiste ein",
	 "es": "Añade el vídeo " + VP + " a la línea de tiempo", "it": "Aggiungi il video " + VP + " nella timeline",
	 "pt": "Adiciona o vídeo " + VP + " na timeline"})
case("f3", "f2", "Ajoute un fondu d'entrée et un fondu de sortie d'une seconde à la vidéo",
	["select_clip name=" + V + " line=V1", "type key=ClipFadeIn text=00:00:01:00", "select_clip name=" + V + " line=V1", "type key=ClipFadeOut text=00:00:01:00"],
	{"en": "Add a one-second fade-in and fade-out to the video", "de": "Füge dem Video eine Ein- und Ausblendung von einer Sekunde hinzu",
	 "es": "Añade al vídeo un fundido de entrada y de salida de un segundo", "it": "Aggiungi al video una dissolvenza in entrata e in uscita di un secondo",
	 "pt": "Adiciona ao vídeo um fundido de entrada e de saída de um segundo"})
case("f4", "f3", "Convertis la vidéo en 3D stéréo", ["add_processor name=Depthmap clip=" + V],
	{"en": "Convert the video to stereo 3D", "de": "Wandle das Video in Stereo-3D um", "es": "Convierte el vídeo a 3D estéreo",
	 "it": "Converti il video in 3D stereo", "pt": "Converte o vídeo em 3D estéreo"})
case("f5", "f4", "Crée un titre 3D « Le Corbier » et ajoute-le dans la timeline juste après la vidéo",
	["build_3d_model name=* add_to_timeline=true", "object shape=text text=Le Corbier", "..."],
	{"en": "Create a 3D title “Le Corbier” and add it to the time line right after the video",
	 "de": "Erstelle einen 3D-Titel „Le Corbier“ und füge ihn direkt nach dem Video in die Zeitleiste ein",
	 "es": "Crea un título 3D «Le Corbier» y añádelo a la línea de tiempo justo después del vídeo",
	 "it": "Crea un titolo 3D «Le Corbier» e aggiungilo nella timeline subito dopo il video",
	 "pt": "Cria um título 3D «Le Corbier» e adiciona-o na timeline logo a seguir ao vídeo"})
case("f6", "f5", "Fais tourner le titre 3D sur lui-même pendant toute la durée de son clip", ["edit_3d_clip clip=* rotate=360 axis=y"],
	{"en": "Make the 3D title turn around itself during its whole clip", "de": "Lass den 3D-Titel sich während seines ganzen Clips um sich selbst drehen",
	 "es": "Haz que el título 3D gire sobre sí mismo durante todo su clip", "it": "Fai girare il titolo 3D su sé stesso per tutta la durata della sua clip",
	 "pt": "Faz o título 3D girar sobre si mesmo durante todo o seu clip"})
case("f7", "f6", "Ajoute un fond noir sous tout le montage", ["add_background color=Black"],
	{"en": "Add a black background under the whole montage", "de": "Füge unter der ganzen Montage einen schwarzen Hintergrund hinzu",
	 "es": "Añade un fondo negro debajo de todo el montaje", "it": "Aggiungi uno sfondo nero sotto tutto il montaggio",
	 "pt": "Adiciona um fundo preto por baixo de toda a montagem"})

# ---------------------------------------------------------------- 2. Image filters on the video (from the montage with fades)
group("filters", "EN", "image", 1,
	{"en": "Image filters", "fr": "Filtres d'image", "de": "Bildfilter", "es": "Filtros de imagen", "it": "Filtri immagine", "pt": "Filtros de imagem"},
	{"en": "The video of the first montage, converted to 3D, retouched: the bright red of the sweater adapted for the anaglyph, light, contrast, vignette, film grain.",
	 "fr": "La vidéo du premier montage, convertie en 3D, retouchée : le rouge vif du pull adapté pour l'anaglyphe, lumière, contraste, vignettage, grain de film.",
	 "de": "Das in 3D umgewandelte Video der ersten Montage bearbeitet: das kräftige Rot des Pullovers für den Anaglyphen angepasst, Helligkeit, Kontrast, Vignette, Filmkorn.",
	 "es": "El vídeo del primer montaje, convertido a 3D, retocado: el rojo vivo del jersey adaptado para el anaglifo, luz, contraste, viñeta, grano de película.",
	 "it": "Il video del primo montaggio, convertito in 3D, ritoccato: il rosso vivo del maglione adattato per l'anaglifo, luce, contrasto, vignettatura, grana di pellicola.",
	 "pt": "O vídeo da primeira montagem, convertido em 3D, retocado: o vermelho vivo da camisola adaptado para o anáglifo, luz, contraste, vinheta, grão de filme."})
case("i0", "f4", "Adapt the reds of the sweater to brown for the anaglyph", ["add_processor name=ColorAdapter clip=" + V, "select key=AdaptRedPreset item=Brown"],
	{"fr": "Adapte les rouges du pull en marron pour l'anaglyphe", "de": "Passe die Rottöne des Pullovers für den Anaglyphen in Braun an",
	 "es": "Adapta los rojos del jersey a marrón para el anaglifo", "it": "Adatta i rossi del maglione al marrone per l'anaglifo",
	 "pt": "Adapta os vermelhos da camisola para castanho para o anáglifo"})
case("i1", "i0", "Make the video a bit brighter", ["add_processor name=BrightnessContrast clip=" + V, "set_value key=Brightness value=500..1500"],
	{"fr": "Rends la vidéo un peu plus lumineuse", "de": "Mach das Video etwas heller", "es": "Haz el vídeo un poco más luminoso",
	 "it": "Rendi il video un po' più luminoso", "pt": "Torna o vídeo um pouco mais luminoso"})
case("i2", "i1", "Give the video more contrast", ["...", "set_value key=Contrast value=300..1200"],
	{"fr": "Donne plus de contraste à la vidéo", "de": "Gib dem Video mehr Kontrast", "es": "Dale más contraste al vídeo",
	 "it": "Dai più contrasto al video", "pt": "Dá mais contraste ao vídeo"})
case("i3", "i2", "Add a vignette to the video", ["add_processor name=Vignette clip=" + V],
	{"fr": "Ajoute un vignettage à la vidéo", "de": "Füge dem Video eine Vignette hinzu", "es": "Añade una viñeta al vídeo",
	 "it": "Aggiungi una vignettatura al video", "pt": "Adiciona uma vinheta ao vídeo"})
case("i4", "i3", "Add a strong, well visible film grain to the video", ["add_processor name=Grain clip=" + V, "set_value key=Grain_strength value=40..100"],
	{"fr": "Ajoute un grain de film fort et bien visible à la vidéo", "de": "Füge dem Video ein starkes, gut sichtbares Filmkorn hinzu",
	 "es": "Añade al vídeo un grano de película fuerte y bien visible", "it": "Aggiungi al video una grana di pellicola forte e ben visibile",
	 "pt": "Adiciona ao vídeo um grão de filme forte e bem visível"})

# ---------------------------------------------------------------- 3. A photo: colors, sharpness, 2D -> 3D (Demo2Ddepthmap)
group("photo", "ES", "image", 1,
	{"en": "A photo: colors and 2D to 3D", "fr": "Une photo : couleurs et 2D vers 3D", "de": "Ein Foto: Farben und 2D zu 3D",
	 "es": "Una foto: colores y 2D a 3D", "it": "Una foto: colori e 2D in 3D", "pt": "Uma foto: cores e 2D para 3D"},
	{"en": "The snowboarder photo of the demos: warmer colors, less saturation for the anaglyph, sharper, then converted to stereo 3D.",
	 "fr": "La photo du snowboardeur des démos : couleurs plus chaudes, moins saturées pour l'anaglyphe, plus nette, puis convertie en 3D stéréo.",
	 "de": "Das Snowboarder-Foto der Demos: wärmere Farben, weniger Sättigung für den Anaglyphen, schärfer, dann in Stereo-3D umgewandelt.",
	 "es": "La foto del snowboarder de las demos: colores más cálidos, menos saturación para el anaglifo, más nítida y luego convertida a 3D estéreo.",
	 "it": "La foto dello snowboarder delle demo: colori più caldi, meno saturazione per l'anaglifo, più nitida, poi convertita in 3D stereo.",
	 "pt": "A foto do snowboarder das demos: cores mais quentes, menos saturação para o anáglifo, mais nítida, depois convertida em 3D estéreo."})
case("c1", None, "Crea el proyecto Surf y añade la foto ~/Photos/Surf.jpg a la línea de tiempo",
	["save_project_as name=Surf", "add_media layout=2d path=~/Photos/Surf.jpg", "add_to_timeline name=Surf.jpg"],
	{"en": "Create the project Surf and add the photo ~/Photos/Surf.jpg to the time line", "fr": "Crée le projet Surf et ajoute la photo ~/Photos/Surf.jpg dans la timeline",
	 "de": "Erstelle das Projekt Surf und füge das Foto ~/Photos/Surf.jpg in die Zeitleiste ein", "it": "Crea il progetto Surf e aggiungi la foto ~/Photos/Surf.jpg nella timeline",
	 "pt": "Cria o projeto Surf e adiciona a foto ~/Photos/Surf.jpg na timeline"}, conf={"outRatioName": "1M"})
case("c2", "c1", "Haz los colores de la foto más cálidos", ["add_processor name=ColorTemperature clip=Surf.jpg", "set_value key=ColorTemperature_kelvin value=3500..6000"],
	{"en": "Make the colors of the photo warmer", "fr": "Rends les couleurs de la photo plus chaudes", "de": "Mach die Farben des Fotos wärmer",
	 "it": "Rendi più caldi i colori della foto", "pt": "Torna as cores da foto mais quentes"})
case("c3", "c2", "Baja un poco la saturación de la foto, para que los colores vivos molesten menos en anaglifo", ["add_processor name=HueSaturation clip=Surf.jpg", "set_value key=Saturation value=-600..-100"],
	{"en": "Lower the saturation of the photo a little, so that the bright colors disturb less in anaglyph",
	 "fr": "Baisse un peu la saturation de la photo, pour que les couleurs vives gênent moins en anaglyphe",
	 "de": "Senke die Sättigung des Fotos ein wenig, damit die kräftigen Farben im Anaglyphen weniger stören",
	 "it": "Abbassa un po' la saturazione della foto, perché i colori vivi disturbino meno in anaglifo",
	 "pt": "Baixa um pouco a saturação da foto, para que as cores vivas incomodem menos em anáglifo"})
case("c4", "c3", "Haz la foto más nítida", ["add_processor name=Sharpen clip=Surf.jpg", "set_value key=Sharpen_amount value=110..400"],
	{"en": "Make the photo sharper", "fr": "Rends la photo plus nette", "de": "Mach das Foto schärfer", "it": "Rendi la foto più nitida", "pt": "Torna a foto mais nítida"})
case("c5", "c4", "Convierte la foto a 3D", ["add_processor name=Depthmap clip=Surf.jpg"],
	{"en": "Convert the photo to 3D", "fr": "Convertis la photo en 3D", "de": "Wandle das Foto in 3D um", "it": "Converti la foto in 3D", "pt": "Converte a foto em 3D"})

# ---------------------------------------------------------------- 4. Sound (on the first montage)
group("sound", "DE", "sound", 1,
	{"en": "Music and sound", "fr": "Musique et son", "de": "Musik und Ton", "es": "Música y sonido", "it": "Musica e suono", "pt": "Música e som"},
	{"en": "A music under the first montage: shortened to its length, quieter, a fade-out at its end, the sound of the video muted.",
	 "fr": "Une musique sous le premier montage : raccourcie à sa durée, moins forte, un fondu de sortie à la fin, le son de la vidéo coupé.",
	 "de": "Eine Musik unter der ersten Montage: auf ihre Länge gekürzt, leiser, am Ende ausgeblendet, der Ton des Videos stumm.",
	 "es": "Una música bajo el primer montaje: acortada a su duración, más baja, un fundido de salida al final, el sonido del vídeo silenciado.",
	 "it": "Una musica sotto il primo montaggio: accorciata alla sua durata, più bassa, una dissolvenza in uscita alla fine, il suono del video muto.",
	 "pt": "Uma música por baixo da primeira montagem: encurtada à sua duração, mais baixa, um fundido de saída no fim, o som do vídeo cortado."})
case("s1", "f7", "Füge die Musik ~/Music/Inspired.mp3 auf der Audiospur hinzu",
	["add_media layout=sound path=~/Music/Inspired.mp3", "select_line line=A1", "add_to_timeline name=Inspired.mp3"],
	{"en": "Add the music ~/Music/Inspired.mp3 on the audio line", "fr": "Ajoute la musique ~/Music/Inspired.mp3 sur la ligne audio",
	 "es": "Añade la música ~/Music/Inspired.mp3 en la pista de audio", "it": "Aggiungi la musica ~/Music/Inspired.mp3 sulla traccia audio",
	 "pt": "Adiciona a música ~/Music/Inspired.mp3 na linha de áudio"})
case("s1b", "s1", "Kürze die Musik auf 17 Sekunden", ["select_clip name=Inspired.mp3 line=A1", "type key=ClipDuration|ClipEndTime text=00:00:17:00"],
	{"en": "Shorten the music to 17 seconds", "fr": "Raccourcis la musique à 17 secondes", "es": "Acorta la música a 17 segundos",
	 "it": "Accorcia la musica a 17 secondi", "pt": "Encurta a música para 17 segundos"})
case("s2", "s1b", "Mach die Musik etwas leiser", ["add_processor name=Volume clip=Inspired.mp3", "set_value key=Gain value=2000..9000"],
	{"en": "Make the music a bit quieter", "fr": "Baisse un peu la musique", "es": "Baja un poco la música", "it": "Abbassa un po' la musica", "pt": "Baixa um pouco a música"})
case("s3", "s2", "Blende die Musik am Ende über 2 Sekunden aus", ["select_clip name=Inspired.mp3 line=A1", "type key=ClipFadeOut text=00:00:02:00"],
	{"en": "Fade the music out over 2 seconds at its end", "fr": "Fais disparaître la musique en fondu sur 2 secondes à la fin",
	 "es": "Haz un fundido de salida de 2 segundos al final de la música", "it": "Dissolvenza in uscita di 2 secondi alla fine della musica",
	 "pt": "Faz um fundido de saída de 2 segundos no fim da música"})
case("s4", "s3", "Schalte den Ton des Videos stumm", ["add_processor name=Volume clip=" + V, "set_value key=Gain value=0..0"],
	{"en": "Mute the sound of the video", "fr": "Coupe le son de la vidéo", "es": "Silencia el sonido del vídeo", "it": "Togli l'audio del video", "pt": "Corta o som do vídeo"})

# ---------------------------------------------------------------- 5. Stereo photos (DemoTransparency, DemoCrop, DemoTutoKeyframes)
group("stereo", "IT", "stereo", 2,
	{"en": "Stereo photos", "fr": "Photos stéréo", "de": "Stereofotos", "es": "Fotos estéreo", "it": "Foto stereo", "pt": "Fotos estéreo"},
	{"en": "A stereo pair of two files, cropped and pushed behind the screen, then a crossed photo and an MPO after it.",
	 "fr": "Une paire stéréo de deux fichiers, recadrée et reculée derrière l'écran, puis une photo croisée et un MPO à la suite.",
	 "de": "Ein Stereopaar aus zwei Dateien, beschnitten und hinter den Bildschirm geschoben, dann ein gekreuztes Foto und ein MPO danach.",
	 "es": "Un par estéreo de dos archivos, recortado y llevado detrás de la pantalla, luego una foto cruzada y un MPO a continuación.",
	 "it": "Una coppia stereo di due file, ritagliata e spinta dietro lo schermo, poi una foto incrociata e un MPO di seguito.",
	 "pt": "Um par estéreo de dois ficheiros, recortado e empurrado para trás do ecrã, depois uma foto cruzada e um MPO a seguir."})
case("p1", None, "Crea il progetto Gnomo e aggiungi le due foto ~/Photos/LEFT.JPG e ~/Photos/RIGHT.JPG, una per occhio",
	["save_project_as name=Gnomo", "add_media layout=left_right path=~/Photos/LEFT.JPG right=~/Photos/RIGHT.JPG"],
	{"en": "Create the project Gnomo and add the two photos ~/Photos/LEFT.JPG and ~/Photos/RIGHT.JPG, one per eye",
	 "fr": "Crée le projet Gnomo et ajoute les deux photos ~/Photos/LEFT.JPG et ~/Photos/RIGHT.JPG, une par œil",
	 "de": "Erstelle das Projekt Gnomo und füge die zwei Fotos ~/Photos/LEFT.JPG und ~/Photos/RIGHT.JPG hinzu, eins pro Auge",
	 "es": "Crea el proyecto Gnomo y añade las dos fotos ~/Photos/LEFT.JPG y ~/Photos/RIGHT.JPG, una por ojo",
	 "pt": "Cria o projeto Gnomo e adiciona as duas fotos ~/Photos/LEFT.JPG e ~/Photos/RIGHT.JPG, uma por olho"}, conf={"outRatioName": "1M"})
case("p2", "p1", "Metti la foto stereo nella timeline", ["add_to_timeline name=LEFT.JPG / RIGHT.JPG|LEFT.JPG"],
	{"en": "Put the stereo photo on the time line", "fr": "Mets la photo stéréo dans la timeline", "de": "Lege das Stereofoto in die Zeitleiste",
	 "es": "Pon la foto estéreo en la línea de tiempo", "pt": "Põe a foto estéreo na timeline"})
case("p3", "p2", "Ritaglia i bordi della foto", ["add_processor name=Cropper clip=*", "set_value key=CropLeftL value=200..1500", "set_value key=CropLeftR value=200..1500",
	"set_value key=CropRightL value=8500..9800", "set_value key=CropRightR value=8500..9800", "set_value key=CropTop value=8500..9800", "set_value key=CropBottom value=200..1500"],
	{"en": "Crop the edges of the photo", "fr": "Recadre les bords de la photo", "de": "Beschneide die Ränder des Fotos",
	 "es": "Recorta los bordes de la foto", "pt": "Recorta as margens da foto"})
case("p4", "p3", "La foto esce troppo dallo schermo, arretra il piano dello schermo", ["select_clip name=LEFT.JPG / RIGHT.JPG line=*", "set_value key=AlignX value=-3000..-1"],
	{"en": "The photo comes out of the screen too much, push the screen plane back", "fr": "La photo sort trop de l'écran, recule le plan de l'écran",
	 "de": "Das Foto kommt zu weit aus dem Bildschirm, schiebe die Bildschirmebene zurück",
	 "es": "La foto sale demasiado de la pantalla, retrasa el plano de la pantalla", "pt": "A foto sai demasiado do ecrã, recua o plano do ecrã"})
case("p5", "p4", "Aggiungi la foto incrociata ~/Photos/ClownX.jpg dopo la foto dello gnomo",
	["add_media layout=crossed path=~/Photos/ClownX.jpg", "...", "add_to_timeline name=ClownX.jpg", "..."],
	{"en": "Add the crossed photo ~/Photos/ClownX.jpg after the gnome photo", "fr": "Ajoute la photo croisée ~/Photos/ClownX.jpg après la photo du gnome",
	 "de": "Füge das gekreuzte Foto ~/Photos/ClownX.jpg nach dem Gnomfoto hinzu", "es": "Añade la foto cruzada ~/Photos/ClownX.jpg después de la foto del gnomo",
	 "pt": "Adiciona a foto cruzada ~/Photos/ClownX.jpg depois da foto do gnomo"})
case("p6", "p5", "Aggiungi la foto MPO ~/Photos/20170313-112836_islande__L0-R0.mpo alla fine del montaggio",
	["add_media layout=* path=~/Photos/20170313-112836_islande__L0-R0.mpo", "...", "add_to_timeline name=20170313-112836_islande__L0-R0.mpo", "..."],
	{"en": "Add the MPO photo ~/Photos/20170313-112836_islande__L0-R0.mpo at the end of the montage",
	 "fr": "Ajoute la photo MPO ~/Photos/20170313-112836_islande__L0-R0.mpo à la fin du montage",
	 "de": "Füge das MPO-Foto ~/Photos/20170313-112836_islande__L0-R0.mpo am Ende der Montage hinzu",
	 "es": "Añade la foto MPO ~/Photos/20170313-112836_islande__L0-R0.mpo al final del montaje",
	 "pt": "Adiciona a foto MPO ~/Photos/20170313-112836_islande__L0-R0.mpo no fim da montagem"})

# ---------------------------------------------------------------- 6. True 3D objects (Modeler, ModelerTexture)
group("model3d", "PT", "3d", 2,
	{"en": "True 3D objects", "fr": "Vrais objets 3D", "de": "Echte 3D-Objekte", "es": "Objetos 3D reales", "it": "Veri oggetti 3D", "pt": "Objetos 3D reais"},
	{"en": "As in the Modeler demo: a ski panorama converted to 3D, a 3D logo built in the modeler above it, turning, with textures (one of them a photo) and a music.",
	 "fr": "Comme dans la démo du modeleur : un panorama de ski converti en 3D, un logo 3D construit dans le modeleur par-dessus, qui tourne, avec des textures (dont une photo) et une musique.",
	 "de": "Wie in der Modeler-Demo: ein Skipanorama, darüber ein im Modellierer gebautes 3D-Logo, das sich dreht, mit Textur und Musik.",
	 "es": "Como en la demo del modelador: un panorama de esquí, un logo 3D construido en el modelador encima, que gira, con una textura y una música.",
	 "it": "Come nella demo del modellatore: un panorama sciistico, un logo 3D costruito nel modellatore sopra, che gira, con una texture e una musica.",
	 "pt": "Como na demo do modelador: um panorama de esqui, um logótipo 3D construído no modelador por cima, que gira, com uma textura e uma música."})
case("d1", None, "Cria o projeto Logo e adiciona a foto ~/Photos/20240111_103226.jpg na timeline",
	["save_project_as name=Logo", "add_media layout=2d path=~/Photos/20240111_103226.jpg", "add_to_timeline name=20240111_103226.jpg"],
	{"en": "Create the project Logo and add the photo ~/Photos/20240111_103226.jpg to the time line",
	 "fr": "Crée le projet Logo et ajoute la photo ~/Photos/20240111_103226.jpg dans la timeline",
	 "de": "Erstelle das Projekt Logo und füge das Foto ~/Photos/20240111_103226.jpg in die Zeitleiste ein",
	 "es": "Crea el proyecto Logo y añade la foto ~/Photos/20240111_103226.jpg a la línea de tiempo",
	 "it": "Crea il progetto Logo e aggiungi la foto ~/Photos/20240111_103226.jpg nella timeline"})
case("d1b", "d1", "Converte a foto em 3D estéreo", ["add_processor name=Depthmap clip=20240111_103226.jpg"],
	{"en": "Convert the photo to stereo 3D", "fr": "Convertis la photo en 3D stéréo", "de": "Wandle das Foto in Stereo-3D um",
	 "es": "Convierte la foto a 3D estéreo", "it": "Converti la foto in 3D stereo"})
case("d2", "d1b", "Cria um texto 3D 3Denlive incrustado numa prancha de madeira e põe-no na linha V2, por cima da foto",
	["build_3d_model name=* add_to_timeline=*", "..."],
	{"en": "Create a 3D text 3Denlive inlaid in a wooden board and put it on the line V2, above the photo",
	 "fr": "Crée un texte 3D 3Denlive incrusté dans une planche de bois et mets-le sur la ligne V2, au-dessus de la photo",
	 "de": "Erstelle einen 3D-Text 3Denlive, eingelassen in ein Holzbrett, und lege ihn auf die Spur V2, über das Foto",
	 "es": "Crea un texto 3D 3Denlive incrustado en una tabla de madera y ponlo en la pista V2, encima de la foto",
	 "it": "Crea un testo 3D 3Denlive incastonato in una tavola di legno e mettilo sulla traccia V2, sopra la foto"})
case("d3", "d2", "Faz o logótipo girar continuamente", ["edit_3d_model name=* spin=*"],
	{"en": "Make the logo turn all the time", "fr": "Fais tourner le logo en permanence", "de": "Lass das Logo ständig drehen",
	 "es": "Haz girar el logo sin parar", "it": "Fai girare il logo di continuo"})
case("d4", "d3", "Põe uma textura de alumínio escovado no texto 3D", ["edit_3d_model name=* target=* texture=Brushed aluminum|Brushed aluminium*"],
	{"en": "Put a brushed aluminum texture on the 3D text", "fr": "Mets une texture d'alu brossé sur le texte 3D",
	 "de": "Gib dem 3D-Text eine Textur aus gebürstetem Aluminium", "es": "Pon una textura de aluminio cepillado en el texto 3D",
	 "it": "Metti una texture di alluminio spazzolato sul testo 3D"})
case("d4b", "d4", "Põe a foto 20240111_103226.jpg como textura na prancha do logótipo", ["edit_3d_model name=* target=* texture=20240111_103226.jpg"],
	{"en": "Put the photo 20240111_103226.jpg as the texture of the board of the logo", "fr": "Mets la photo 20240111_103226.jpg comme texture sur la planche du logo",
	 "de": "Lege das Foto 20240111_103226.jpg als Textur auf das Brett des Logos", "es": "Pon la foto 20240111_103226.jpg como textura en la tabla del logo",
	 "it": "Metti la foto 20240111_103226.jpg come texture sulla tavola del logo"})
case("d5", "d4b", "Adiciona a música ~/Music/Ouroboros.mp3 na timeline", ["add_media layout=sound path=~/Music/Ouroboros.mp3", "...", "add_to_timeline name=Ouroboros.mp3"],
	{"en": "Add the music ~/Music/Ouroboros.mp3 to the time line", "fr": "Ajoute la musique ~/Music/Ouroboros.mp3 dans la timeline",
	 "de": "Füge die Musik ~/Music/Ouroboros.mp3 in die Zeitleiste ein", "es": "Añade la música ~/Music/Ouroboros.mp3 a la línea de tiempo",
	 "it": "Aggiungi la musica ~/Music/Ouroboros.mp3 nella timeline"})

# ---------------------------------------------------------------- 6b. Textured animated 3D objects (ModelerTexture, DemoLogo)
LAC = "Lac miroir alpin_2.mp4"
group("textured", "FR", "3d", 2,
	{"en": "Textured animated 3D objects", "fr": "Objets 3D texturés et animés", "de": "Texturierte, animierte 3D-Objekte",
	 "es": "Objetos 3D texturizados y animados", "it": "Oggetti 3D con texture e animati", "pt": "Objetos 3D texturizados e animados"},
	{"en": "As in the ModelerTexture demo: a 3D cube above the 3D panorama, a video of the media list as its texture, turning all the time, then a somersault.",
	 "fr": "Comme dans la démo ModeleurTexture : un cube 3D au-dessus du panorama en 3D, une vidéo de la bibliothèque comme texture, qui tourne en permanence, puis un salto.",
	 "de": "Wie in der Demo ModeleurTexture: ein 3D-Würfel über dem 3D-Panorama, ein Video der Medienliste als Textur, der sich ständig dreht, dann ein Salto.",
	 "es": "Como en la demo ModeleurTexture: un cubo 3D encima del panorama en 3D, un vídeo de la biblioteca como textura, que gira sin parar, y luego un salto mortal.",
	 "it": "Come nella demo ModeleurTexture: un cubo 3D sopra il panorama in 3D, un video della libreria come texture, che gira di continuo, poi una capriola.",
	 "pt": "Como na demo ModeleurTexture: um cubo 3D por cima do panorama em 3D, um vídeo da biblioteca como textura, a girar sem parar, depois um salto mortal."})
case("t1", "d1b", "Crée un cube 3D et mets-le sur la ligne V2, au-dessus de la photo", ["build_3d_model name=* add_to_timeline=*", "..."],
	{"en": "Create a 3D cube and put it on the line V2, above the photo", "de": "Erstelle einen 3D-Würfel und lege ihn auf die Spur V2, über das Foto",
	 "es": "Crea un cubo 3D y ponlo en la pista V2, encima de la foto", "it": "Crea un cubo 3D e mettilo sulla traccia V2, sopra la foto",
	 "pt": "Cria um cubo 3D e põe-no na linha V2, por cima da foto"})
case("t2", "t1", "Ajoute la vidéo ~/Videos/" + LAC + " à la bibliothèque", ["add_media layout=2d path=~/Videos/" + LAC],
	{"en": "Add the video ~/Videos/" + LAC + " to the media list", "de": "Füge das Video ~/Videos/" + LAC + " der Medienliste hinzu",
	 "es": "Añade el vídeo ~/Videos/" + LAC + " a la biblioteca", "it": "Aggiungi il video ~/Videos/" + LAC + " alla libreria",
	 "pt": "Adiciona o vídeo ~/Videos/" + LAC + " à biblioteca"})
case("t3", "t2", "Mets la vidéo du lac comme texture sur le cube", ["edit_3d_model name=* target=* texture=" + LAC],
	{"en": "Put the video of the lake as the texture of the cube", "de": "Lege das Video des Sees als Textur auf den Würfel",
	 "es": "Pon el vídeo del lago como textura del cubo", "it": "Metti il video del lago come texture del cubo",
	 "pt": "Põe o vídeo do lago como textura do cubo"})
case("t4", "t3", "Fais tourner le cube en permanence", ["edit_3d_model name=* spin=*"],
	{"en": "Make the cube turn all the time", "de": "Lass den Würfel ständig drehen", "es": "Haz girar el cubo sin parar",
	 "it": "Fai girare il cubo di continuo", "pt": "Faz o cubo girar sem parar"})
case("t5", "t4", "Fais faire un salto au cube pendant son clip", ["edit_3d_clip clip=* rotate=360 axis=x"],
	{"en": "Make the cube do a somersault during its clip", "de": "Lass den Würfel während seines Clips einen Salto machen",
	 "es": "Haz que el cubo dé un salto mortal durante su clip", "it": "Fai fare una capriola al cubo durante la sua clip",
	 "pt": "Faz o cubo dar um salto mortal durante o seu clip"})

# ---------------------------------------------------------------- 6b. Animated 2D shapes (DemoLogo)
group("shapes", "FR", "3d", 2,
	{"en": "Animated 2D shapes", "fr": "Formes 2D animées", "de": "Animierte 2D-Formen",
	 "es": "Formas 2D animadas", "it": "Forme 2D animate", "pt": "Formas 2D animadas"},
	{"en": "As in the DemoLogo demo: a star and a 2D text drawn over the montage, the star crossing the image, the text coming toward the viewer, then changing color.",
	 "fr": "Comme dans la démo DemoLogo : une étoile et un texte 2D dessinés sur le montage, l'étoile qui traverse l'image, le texte qui vient vers le spectateur, puis qui change de couleur.",
	 "de": "Wie in der Demo DemoLogo: ein Stern und ein 2D-Text über der Montage, der Stern durchquert das Bild, der Text kommt auf den Zuschauer zu und wechselt dann die Farbe.",
	 "es": "Como en la demo DemoLogo: una estrella y un texto 2D dibujados sobre el montaje, la estrella que cruza la imagen, el texto que viene hacia el espectador y luego cambia de color.",
	 "it": "Come nella demo DemoLogo: una stella e un testo 2D disegnati sul montaggio, la stella che attraversa l'immagine, il testo che viene verso lo spettatore, poi cambia colore.",
	 "pt": "Como na demo DemoLogo: uma estrela e um texto 2D desenhados sobre a montagem, a estrela que atravessa a imagem, o texto que vem para o espectador e depois muda de cor."})
case("h1", "f7", "Dessine une étoile jaune à gauche de l'image et le texte 2D « Bienvenue » en blanc en haut, sur une nouvelle ligne au-dessus de tout",
	["build_shapes name=* add_to_timeline=false", "...", "add_to_timeline name=*"],
	{"en": "Draw a yellow star on the left of the image and the 2D text \"Bienvenue\" in white at the top, on a new line above everything",
	 "de": "Zeichne einen gelben Stern links im Bild und den 2D-Text „Bienvenue“ in Weiß oben, auf einer neuen Spur über allem",
	 "es": "Dibuja una estrella amarilla a la izquierda de la imagen y el texto 2D «Bienvenue» en blanco arriba, en una nueva pista encima de todo",
	 "it": "Disegna una stella gialla a sinistra dell'immagine e il testo 2D «Bienvenue» in bianco in alto, su una nuova traccia sopra tutto",
	 "pt": "Desenha uma estrela amarela à esquerda da imagem e o texto 2D «Bienvenue» em branco em cima, numa nova linha por cima de tudo"})
case("h2", "h1", "Fais traverser l'image à l'étoile, de gauche à droite, pendant son clip",
	["animate_shapes clip=* shape=* at=start x=0..0.35", "animate_shapes clip=* shape=* at=end x=0.65..1"],
	{"en": "Make the star cross the image, from left to right, during its clip",
	 "de": "Lass den Stern während seines Clips das Bild von links nach rechts durchqueren",
	 "es": "Haz que la estrella cruce la imagen, de izquierda a derecha, durante su clip",
	 "it": "Fai attraversare l'immagine alla stella, da sinistra a destra, durante la sua clip",
	 "pt": "Faz a estrela atravessar a imagem, da esquerda para a direita, durante o seu clip"})
case("h3", "h2", "Fais venir le texte Bienvenue vers le spectateur à la fin du clip",
	["...", "animate_shapes clip=* shape=* at=end depth=-100..-0.1", "..."],
	{"en": "Make the text Bienvenue come toward the viewer at the end of the clip",
	 "de": "Lass den Text Bienvenue am Ende des Clips auf den Zuschauer zukommen",
	 "es": "Haz que el texto Bienvenue venga hacia el espectador al final del clip",
	 "it": "Fai venire il testo Bienvenue verso lo spettatore alla fine della clip",
	 "pt": "Faz o texto Bienvenue vir em direção ao espectador no fim do clip"})
case("h4", "h3", "Fais passer le texte Bienvenue au rouge à la fin du clip",
	["...", "animate_shapes clip=* shape=* at=end color=*", "..."],
	{"en": "Make the text Bienvenue turn red at the end of the clip",
	 "de": "Lass den Text Bienvenue am Ende des Clips rot werden",
	 "es": "Haz que el texto Bienvenue se vuelva rojo al final del clip",
	 "it": "Fai diventare rosso il testo Bienvenue alla fine della clip",
	 "pt": "Faz o texto Bienvenue ficar vermelho no fim do clip"})

# ---------------------------------------------------------------- 7. Animate the elements (TutoKeyframes, DemoLogo)
group("animate", "FR", "3d", 3,
	{"en": "Animate the elements", "fr": "Animer les éléments", "de": "Die Elemente animieren", "es": "Animar los elementos", "it": "Animare gli elementi", "pt": "Animar os elementos"},
	{"en": "Movements in time and in depth on the first montage and on the logo: a somersault, a title coming toward the viewer, a video made smaller in a corner.",
	 "fr": "Des mouvements dans le temps et en profondeur sur le premier montage et sur le logo : un salto, un titre qui vient vers le spectateur, une vidéo réduite dans un coin.",
	 "de": "Bewegungen in der Zeit und in der Tiefe in der ersten Montage und am Logo: ein Salto, ein Titel, der auf den Zuschauer zukommt, ein verkleinertes Video in einer Ecke.",
	 "es": "Movimientos en el tiempo y en profundidad en el primer montaje y en el logo: un salto mortal, un título que viene hacia el espectador, un vídeo reducido en una esquina.",
	 "it": "Movimenti nel tempo e in profondità sul primo montaggio e sul logo: una capriola, un titolo che viene verso lo spettatore, un video rimpicciolito in un angolo.",
	 "pt": "Movimentos no tempo e em profundidade na primeira montagem e no logótipo: um salto mortal, um título que vem para o espectador, um vídeo reduzido num canto."})
case("a1", "d2", "Fais faire un salto au logo pendant son clip", ["edit_3d_clip clip=* rotate=360 axis=x"],
	{"en": "Make the logo do a somersault during its clip", "de": "Lass das Logo während seines Clips einen Salto machen",
	 "es": "Haz que el logo dé un salto mortal durante su clip", "it": "Fai fare una capriola al logo durante la sua clip",
	 "pt": "Faz o logótipo dar um salto mortal durante o seu clip"})
case("a2", "f7", "Fais venir le titre 3D vers le spectateur au milieu de son clip", ["executor"],
	{"en": "Bring the 3D title toward the viewer in the middle of its clip", "de": "Lass den 3D-Titel in der Mitte seines Clips auf den Zuschauer zukommen",
	 "es": "Haz que el título 3D venga hacia el espectador a mitad de su clip", "it": "Fai venire il titolo 3D verso lo spettatore a metà della sua clip",
	 "pt": "Faz o título 3D vir em direção ao espectador a meio do seu clip"})
case("a3", "f7", "Rends la vidéo plus petite et place-la dans le coin en haut à gauche", ["add_processor name=Placer clip=" + V, "set_value key=PlaceS value=-10000..-1", "...", "set_value key=PlaceX value=-10000..-1", "set_value key=PlaceY value=1..10000"],
	{"en": "Make the video smaller and place it in the top left corner", "de": "Mach das Video kleiner und setze es in die obere linke Ecke",
	 "es": "Haz el vídeo más pequeño y colócalo en la esquina superior izquierda", "it": "Rimpicciolisci il video e mettilo nell'angolo in alto a sinistra",
	 "pt": "Torna o vídeo mais pequeno e coloca-o no canto superior esquerdo"})

# ---------------------------------------------------------------- 8. Stereo framing and blending (DemoFraming, DemoChromaKey, DemoTransparency)
group("framing", "EN", "stereo", 3,
	{"en": "Stereo framing and blending", "fr": "Encadrements et incrustations en stéréo", "de": "Stereo-Rahmen und -Einblendungen",
	 "es": "Marcos e incrustaciones en estéreo", "it": "Cornici e sovrapposizioni stereo", "pt": "Molduras e incrustações em estéreo"},
	{"en": "On the stereo photos: a stereo frame, a girl on a green background blended in front of the gnome, a transition between two photos.",
	 "fr": "Sur les photos stéréo : un cadre en stéréo, une fille sur fond vert incrustée devant le gnome, une transition entre deux photos.",
	 "de": "Auf den Stereofotos: ein Stereorahmen, ein Mädchen vor grünem Hintergrund vor dem Gnom eingeblendet, ein Übergang zwischen zwei Fotos.",
	 "es": "Sobre las fotos estéreo: un marco estéreo, una chica sobre fondo verde incrustada delante del gnomo, una transición entre dos fotos.",
	 "it": "Sulle foto stereo: una cornice stereo, una ragazza su fondo verde sovrapposta davanti allo gnomo, una transizione tra due foto.",
	 "pt": "Nas fotos estéreo: uma moldura estéreo, uma rapariga sobre fundo verde incrustada à frente do gnomo, uma transição entre duas fotos."})
case("k1", "p2", "Add a stereo frame around the photo", ["add_processor name=Framing clip=LEFT.JPG / RIGHT.JPG"],
	{"fr": "Ajoute un cadre stéréo autour de la photo", "de": "Füge einen Stereorahmen um das Foto hinzu", "es": "Añade un marco estéreo alrededor de la foto",
	 "it": "Aggiungi una cornice stereo intorno alla foto", "pt": "Adiciona uma moldura estéreo à volta da foto"})
case("k2", "p2", "Add the photo ~/Photos/GirlJump.jpg on a new line above the gnome and remove its green background",
	["add_media layout=2d path=~/Photos/GirlJump.jpg", "...", "add_to_timeline name=GirlJump.jpg", "add_processor name=Chromakey clip=GirlJump.jpg"],
	{"fr": "Ajoute la photo ~/Photos/GirlJump.jpg sur une nouvelle ligne au-dessus du gnome et retire son fond vert",
	 "de": "Füge das Foto ~/Photos/GirlJump.jpg auf einer neuen Spur über dem Gnom hinzu und entferne seinen grünen Hintergrund",
	 "es": "Añade la foto ~/Photos/GirlJump.jpg en una nueva pista encima del gnomo y quita su fondo verde",
	 "it": "Aggiungi la foto ~/Photos/GirlJump.jpg su una nuova traccia sopra lo gnomo e togli il suo sfondo verde",
	 "pt": "Adiciona a foto ~/Photos/GirlJump.jpg numa nova linha por cima do gnomo e remove o seu fundo verde"})
case("k3", "p5", "Make a cross-fade of one second between the gnome photo and the clown photo", ["select_clip name=ClownX.jpg line=V1", "click key=MoveClipUp", "type key=ClipStartTime text=00:00:04:00", "type key=ClipFadeIn text=00:00:01:00"],
	{"fr": "Fais un fondu enchaîné d'une seconde entre la photo du gnome et celle du clown",
	 "de": "Mach eine Überblendung von einer Sekunde zwischen dem Gnomfoto und dem Clownfoto",
	 "es": "Haz un fundido encadenado de un segundo entre la foto del gnomo y la del payaso",
	 "it": "Fai una dissolvenza incrociata di un secondo tra la foto dello gnomo e quella del clown",
	 "pt": "Faz uma transição cruzada de um segundo entre a foto do gnomo e a do palhaço"})

json.dump({"about": "The tutorials of the AI assistant (tools/assistant_bench/tutos, run_real_bench.sh <model> tutos): groups of cases, each "
		   "case 'after' the case whose montage it continues (its project as that case saved it), else on a world of projects.json "
		   "('project'). Same expectations as cases.json. Titles in the 6 languages; the title in the language of the request is the "
		   "request. Made by tools/assistant_bench/tutos/make_tutos.py.", "groups": G, "cases": C},
		  open(sys.argv[1], "w", encoding="utf-8"), ensure_ascii=False, indent=1)
print(len(G), "groups", len(C), "cases")
