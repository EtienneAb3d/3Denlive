# Vocabulary of the user in the 6 languages

- Everyday words of a request -> what they are in the application.
- Read by the knowledge graph of the assistant (`AssistantGraph`): each row = one concept, its words in each language.
- Column "Graph" = the thing of the application: `control:<help key>`, `setting:<key>+` (more) / `-` (less) / `0`
  (to its end: none, no color, no sound), `proc:<processor>`, `value:<Literal>.<value>` of `api.py`, `fn:<function>` of `api.py`,
  `kind:<kind of media>`, `action:<action of the planner>` (an action with several buttons: the words of a move are
  not the button "Move to above timeline"), `amount:`, `number:`, `times:`, `unit:`.
- Words separated by commas; one word or a short phrase each; no article needed.
- Add a word: on the row of its concept, in its language. Add a concept: a row with its "Graph".
- The names of the controls and processors in the 6 languages come from the language files: not repeated here.

## Words of the user for the kinds of medias

| Means | Graph | EN | FR | DE | ES | IT | PT |
| --- | --- | --- | --- | --- | --- | --- | --- |
| a video | kind:video | video, film, movie, footage | vidéo, film, séquence | Video, Film | vídeo, película | video, filmato | vídeo, filme |
| a photo | kind:image | photo, still image | photo | Foto | foto | foto | foto, fotografia |
| a sound | kind:sound | sound, music, voice, song, audio | musique, voix, chanson, bande son | Ton, Musik, Stimme, Lied, Audio | sonido, música, voz, canción | suono, musica, voce, canzone | som, música, voz, canção |
| a 3D model | kind:3D model | 3D object, 3D model, 3D text, 3D title, 3D clip | objet 3D, modèle 3D, texte 3D, titre 3D, clip 3D | 3D-Objekt, 3D-Modell, 3D-Text, 3D-Titel, 3D-Clip | objeto 3D, modelo 3D, texto 3D, título 3D, clip 3D | oggetto 3D, modello 3D, testo 3D, titolo 3D, clip 3D | objeto 3D, modelo 3D, texto 3D, título 3D, clipe 3D |
| a plain color | kind:color background | color, colour, color clip, plain background | couleur, fond uni | Farbe, Farbfläche | color, fondo liso | colore, sfondo pieno | cor, fundo liso |
| shapes | kind:shapes | shapes, drawing | formes, dessin | Formen, Zeichnung | formas, dibujo | forme, disegno | formas, desenho |

## Words of the user for how much a change is

- Nothing said = "clearly" (the usual change).

| Means | Graph | EN | FR | DE | ES | IT | PT |
| --- | --- | --- | --- | --- | --- | --- | --- |
| a little | amount:a little | a little, slightly, a bit, somewhat | un peu, légèrement, un brin, un poil | ein bisschen, ein wenig, etwas, leicht | un poco, un poquito, ligeramente | un po, leggermente, un pochino | um pouco, um pouquinho, ligeiramente, levemente |
| much | amount:much | much, a lot, very, strongly | beaucoup, très, nettement, fortement | viel, sehr, stark, deutlich | mucho, muy | molto, tanto, parecchio | muito |

## Numbers and multipliers in words

| Means | Graph | EN | FR | DE | ES | IT | PT |
| --- | --- | --- | --- | --- | --- | --- | --- |
| 2 | number:2 | two | deux | zwei | dos | due | dois, duas |
| 3 | number:3 | three | trois | drei | tres | tre | três |
| 4 | number:4 | four | quatre | vier | cuatro | quattro | quatro |
| 5 | number:5 | five | cinq | fünf | cinco | cinque | cinco |
| 6 | number:6 | six | six | sechs | seis | sei | seis |
| 7 | number:7 | seven | sept | sieben | siete | sette | sete |
| 8 | number:8 | eight | huit | acht | ocho | otto | oito |
| 9 | number:9 | nine | neuf | neun | nueve | nove | nove |
| 10 | number:10 | ten | dix | zehn | diez | dieci | dez |
| 12 | number:12 | twelve | douze | zwölf | doce | dodici | doze |
| 15 | number:15 | fifteen | quinze | fünfzehn | quince | quindici | quinze |
| 20 | number:20 | twenty | vingt | zwanzig | veinte | venti | vinte |
| 30 | number:30 | thirty | trente | dreißig | treinta | trenta | trinta |
| 45 | number:45 | forty-five | quarante-cinq | fünfundvierzig | cuarenta y cinco | quarantacinque | quarenta e cinco |
| 50 | number:50 | fifty | cinquante | fünfzig | cincuenta | cinquanta | cinquenta |
| 60 | number:60 | sixty | soixante | sechzig | sesenta | sessanta | sessenta |
| 90 | number:90 | ninety | quatre-vingt-dix | neunzig | noventa | novanta | noventa |
| x 2 | times:2 | twice, double, two times | double, deux fois | doppelt, zweimal | doble, dos veces | doppio, due volte | dobro, duas vezes |
| x 3 | times:3 | three times, triple | triple, trois fois | dreimal, dreifach | triple, tres veces | triplo, tre volte | triplo, três vezes |
| x 0.5 | times:0.5 | half | moitié, demi | halb, Hälfte | mitad | metà | metade |

## Words of the user for turns and speed

- A number or a multiplier before them gives the value: "two turns" = 720 degrees, "twice as fast" = speed 200 %,
  "half speed" = 50 %, "three times slower" = 33 %.

| Means | Graph | EN | FR | DE | ES | IT | PT |
| --- | --- | --- | --- | --- | --- | --- | --- |
| a turn = 360 degrees | unit:turn | turn, rotate, rotation, revolution | tour, tourner, tourne, rotation | Drehung, Umdrehung, drehen, dreht | vuelta, giro, girar, gira, rotación | giro, girare, gira, rotazione | volta, giro, girar, gira, rotação |
| faster | unit:faster | fast, faster, quicker, accelerated, speed up | vite, rapide, accéléré, accélérer | schnell, schneller, beschleunigen | rápido, deprisa, acelerado, acelerar | veloce, rapido, accelerato, accelerare | rápido, depressa, acelerado, acelerar |
| slower | unit:slower | slow, slower, slowed down, slow down | lent, lentement, ralentir | langsam, langsamer, verlangsamen | lento, despacio, ralentizar | lento, lentamente, rallentare | lento, devagar, abrandar |
| the speed | unit:speed | speed, pace | vitesse | Geschwindigkeit, Tempo | velocidad | velocità | velocidade |
| slow motion = 50 % | unit:slow motion | slow motion, slow-mo | ralenti | Zeitlupe | cámara lenta | rallentatore, al rallentatore | câmera lenta |

## Words of the user for the changes of a clip

| Means | Graph | EN | FR | DE | ES | IT | PT |
| --- | --- | --- | --- | --- | --- | --- | --- |
| fade in | control:ClipFadeIn | fade in, fade-in, appears gradually | fondu d'entrée, fondu d'ouverture, fondu au début, apparition | Einblendung, einblenden | fundido de entrada, aparición gradual | dissolvenza in entrata, dissolvenza iniziale, comparsa | fade in, fundido de entrada, aparecimento gradual |
| fade out | control:ClipFadeOut | fade out, fade-out, disappears gradually | fondu de sortie, fondu de fermeture, fondu à la fin, disparition | Ausblendung, ausblenden | fundido de salida, desaparición gradual | dissolvenza in uscita, dissolvenza finale, scomparsa | fade out, fundido de saída, desaparecimento gradual |
| cut in two at a time | control:CutAtPos | cut, split, cut in two | couper, coupe, scinder, scinde, couper en deux | schneiden, schneide, teilen, zerschneiden, zerschneide | cortar, corta, dividir, divide, partir | tagliare, taglia, dividere, dividi | cortar, corta, dividir, divide, partir |
| delete a clip | control:TrashClip | delete, remove the clip, take the clip out | supprimer, supprime, enlever le clip, enlève le clip, retirer le clip, retire le clip | löschen, lösche, Clip entfernen, entferne den Clip | eliminar, elimina, borrar, borra, quitar el clip, quita el clip | eliminare, elimina, cancellare, cancella, togliere la clip, togli la clip | eliminar, elimina, apagar, apaga, remover o clipe, remove o clipe |
| its length | control:ClipDuration | duration, length, shorten, lasts | durée, raccourcir, raccourcis, dure | Dauer, Länge, kürzen, kürze | duración, acortar, acorta, dura | durata, accorciare, accorcia, dura | duração, encurtar, encurta, dura |
| where it starts | control:ClipStartTime | start time, at the beginning | début, au début, heure de début | Anfang, am Anfang, Startzeit | inicio, al principio | inizio, all'inizio | início, no início |
| key frames of a setting | control:KeyAdd | key frame, keyframe | image clé, images clés, clé d'animation | Keyframe, Schlüsselbild | fotograma clave, keyframe | fotogramma chiave, keyframe | quadro-chave, keyframe |
| move it to another line or time | action:move_clip | move, same line | déplacer, déplace, même ligne | verschieben, verschiebe, gleiche Spur | mover, mueve, misma pista | spostare, sposta, stessa traccia | mover, move, mesma faixa |

## Words of the user for the project and the lines

| Means | Graph | EN | FR | DE | ES | IT | PT |
| --- | --- | --- | --- | --- | --- | --- | --- |
| create a new project | fn:new_project | new project, create a project | nouveau projet, créer un projet, crée un projet, créer le projet, crée le projet | neues Projekt, Projekt erstellen, Projekt anlegen, erstelle ein Projekt | nuevo proyecto, crear un proyecto, crea un proyecto, crea el proyecto | nuovo progetto, crea un progetto, creare un progetto, crea il progetto | novo projeto, criar um projeto, cria um projeto, cria o projeto, crie o projeto |
| save the project | control:SaveProject | save, save it | enregistrer, enregistre, sauvegarder, sauvegarde | speichern, speichere, sichern | guardar, guarda, salvar | salvare, salva | guardar, guarda, salvar, salva, gravar |
| open a project | control:OpenProject | open, reopen | ouvrir, ouvre, rouvrir | öffnen, öffne | abrir, abre | aprire, apri | abrir, abre |
| render to a video file | control:Render | render, export | exporter, exporte, rendu final | exportieren, exportiere, rendern | exportar, exporta, renderizar | esportare, esporta | exportar, exporta, renderizar |
| generate with an AI (music, sound, video, image, voice) | control:AddAI | artificial intelligence, AI generator, generated by AI | IA, intelligence artificielle | KI, künstliche Intelligenz | IA, inteligencia artificial | IA, intelligenza artificiale | IA, inteligência artificial |
| undo the last change | action:undo | undo, cancel the last change | annuler, annule, défaire | rückgängig | deshacer, deshaz | annullare, annulla | desfazer, desfaz |
| a new line | fn:new_line | new line, new track, another line, extra line | nouvelle ligne, nouvelle piste, autre ligne | neue Spur, neue Zeile, weitere Spur | nueva pista, nueva línea, otra pista | nuova traccia, nuova linea, altra traccia | nova faixa, nova linha, outra faixa |

## Words of the user for the settings of the image and the sound

| Means | Graph | EN | FR | DE | ES | IT | PT |
| --- | --- | --- | --- | --- | --- | --- | --- |
| brighter | setting:Brightness+ | brighter, lighter, lighten, brighten | plus clair, plus lumineux, plus lumineuse, éclaircir | heller, aufhellen | más claro, más luminoso, aclarar | più chiaro, più luminoso, schiarire | mais claro, mais luminoso, clarear |
| darker | setting:Brightness- | darker, darken | plus sombre, plus foncé, assombrir | dunkler, abdunkeln | más oscuro, oscurecer | più scuro, scurire | mais escuro, escurecer |
| more contrast | setting:Contrast+ | more contrast, punchier | plus de contraste, plus contrasté | mehr Kontrast, kontrastreicher | más contraste | più contrasto | mais contraste |
| less contrast | setting:Contrast- | less contrast, flatter | moins de contraste, moins contrasté | weniger Kontrast | menos contraste | meno contrasto | menos contraste |
| more vivid colors | setting:Saturation+ | more vivid, more saturated, more colorful | plus vif, plus vives, plus saturé, plus coloré | kräftiger, satter, bunter | más vivo, más saturado, más colorido | più vivace, più saturo | mais vivo, mais saturado |
| duller colors | setting:Saturation- | duller, less saturated, washed out, faded | plus terne, moins saturé, délavé | blasser, matter, entsättigt | más apagado, menos saturado | più spento, meno saturo | mais apagado, menos saturado |
| no color at all | setting:Saturation0 | black and white, monochrome, grayscale, no color | noir et blanc, sans couleur, niveaux de gris | schwarzweiß, schwarz-weiß, ohne Farbe, Graustufen | blanco y negro, sin color, escala de grises | bianco e nero, senza colore, scala di grigi | preto e branco, sem cor, tons de cinza |
| warmer | setting:ColorTemperature_kelvin+ | warmer, more orange | plus chaud, plus chaude, plus orangé | wärmer | más cálido | più caldo | mais quente |
| cooler | setting:ColorTemperature_kelvin- | cooler, colder, bluer | plus froid, plus froide, plus bleu | kühler, kälter | más frío | più freddo | mais frio |
| sharper | setting:Sharpen_amount+ | sharper, crisper | plus net, plus nette, plus piqué | schärfer | más nítido | più nitido | mais nítido |
| louder | setting:Gain+ | louder, volume up, turn up | plus fort, monte le son, augmente le volume | lauter | más alto, más fuerte, sube el volumen | più forte, alza il volume | mais alto, aumenta o volume |
| quieter | setting:Gain- | quieter, volume down, turn down | moins fort, baisse le son, baisse le volume | leiser | más bajo, baja el volumen | più piano, abbassa il volume | mais baixo, baixa o volume |
| smaller (picture) | setting:PlaceS- | reduce the size, smaller, shrink, make smaller | plus petit, plus petite, réduis la taille, réduire la taille, rapetisse, rétrécis, rétrécir | kleiner, verkleinere, verkleinern | más pequeño, más pequeña, reduce el tamaño, encoge, achica | più piccolo, più piccola, riduci la dimensione, rimpicciolisci, rimpicciolire | menor, mais pequeno, mais pequena, reduz o tamanho, encolhe, diminui o tamanho |
| bigger (picture) | setting:PlaceS+ | bigger, larger, increase the size | plus grand, plus grande, agrandis | größer, vergrößere | más grande, agranda | più grande, ingrandisci | maior, mais grande, aumenta o tamanho |
| no sound at all | setting:Gain0 | mute, silent, no sound | muet, sans son, coupe le son | stumm, ohne Ton, stummschalten | silenciar, sin sonido | muto, senza audio, silenzia | mudo, sem som, silenciar |

## Words of the user for the layout of a file to import

- The layout of `add_media`: one file per eye (`left_right`), side by side (`parallel`), crossed.
- One layout named by these words: chosen by the code for the import.

| Means | Graph | EN | FR | DE | ES | IT | PT |
| --- | --- | --- | --- | --- | --- | --- | --- |
| one file per eye | value:Layout.left_right | one per eye, one file per eye, one video per eye, one photo per eye, one image per eye, a left file and a right file | un par œil, une par œil, un fichier par œil, une vidéo par œil, une photo par œil, une image par œil | eine pro Auge, eins pro Auge, eine Datei pro Auge, ein Video pro Auge, ein Bild pro Auge | uno por ojo, una por ojo, un archivo por ojo, un vídeo por ojo, una imagen por ojo | uno per occhio, una per occhio, un file per occhio, un video per occhio, un'immagine per occhio | um por olho, uma por olho, um arquivo por olho, um vídeo por olho, uma imagem por olho |
| side by side in one file | value:Layout.parallel | side by side, side-by-side, SBS, half SBS, full SBS | côte à côte, côte-à-côte, SBS | nebeneinander, Side-by-Side, SBS | lado a lado, SBS | affiancato, fianco a fianco, SBS | lado a lado, SBS |
| crossed views | value:Layout.crossed | crossed views, crossed view, cross view, cross-eyed, crossed video, crossed photo | vision croisée, vues croisées, vidéo croisée, photo croisée | Kreuzblick, gekreuzte Ansicht, gekreuztes Video | visión cruzada, vídeo cruzado, video cruzado, foto cruzada | visione incrociata, video incrociato, foto incrociata | visão cruzada, vídeo cruzado, foto cruzada |

## Words of the user for the motions and the depth of a 3D object

| Means | Graph | EN | FR | DE | ES | IT | PT |
| --- | --- | --- | --- | --- | --- | --- | --- |
| a somersault: axis x | value:Axis.x | somersault, salto, flip, head over heels | salto, saut périlleux, culbute | Salto, Überschlag | salto, voltereta | salto, capriola | salto, cambalhota |
| on itself: axis y | value:Axis.y | on itself, on its axis, turntable | sur lui-même, sur elle-même, sur place | um sich selbst | sobre sí mismo | su se stesso | sobre si mesmo |
| like a wheel: axis z | value:Axis.z | like a wheel, like a clock | comme une roue, comme une horloge | wie ein Rad, wie eine Uhr | como una rueda | come una ruota | como uma roda |
| a shape of the 3D modeler | fn:new_3d_model | sphere, cube, cylinder, cone, torus, pyramid, column | sphère, cube, cylindre, cône, tore, pyramide, colonne | Kugel, Würfel, Zylinder, Kegel, Torus, Pyramide, Säule | esfera, cubo, cilindro, cono, toro, pirámide, columna | sfera, cubo, cilindro, cono, toro, piramide, colonna | esfera, cubo, cilindro, cone, toro, pirâmide, coluna |
| a flat 2D shape drawn over the image | action:shapes_2d | 2D shape, flat shape, star, circle, arrow, rectangle, 2D title, 2D text | forme 2D, forme plate, étoile, cercle, flèche, rectangle, titre 2D, texte 2D | 2D-Form, Stern, Kreis, Pfeil, Rechteck, 2D-Titel, 2D-Text | forma 2D, estrella, círculo, flecha, rectángulo, título 2D, texto 2D | forma 2D, stella, cerchio, freccia, rettangolo, titolo 2D, testo 2D | forma 2D, estrela, círculo, seta, retângulo, título 2D, texto 2D |
| turns all the time | fn:Media.spin | all the time, continuously, endlessly, nonstop | tout le temps, en permanence, sans arrêt, en continu | ständig, dauernd, ununterbrochen | todo el tiempo, sin parar | sempre, di continuo, senza sosta | o tempo todo, sem parar |
| the screen plane | proc:StereoAligner | screen plane, behind the screen, in front of the screen | plan de l'écran, derrière l'écran, devant l'écran | Bildschirmebene, hinter dem Bildschirm, vor dem Bildschirm | plano de la pantalla, detrás de la pantalla | piano dello schermo, dietro lo schermo | plano do ecrã, atrás do ecrã |
| crop the edges | proc:Cropper | crop, crop the edges, trim the edges | recadrer, recadre, rogner, rogne | zuschneiden, beschneiden | recortar, recorta | ritagliare, ritaglia | recortar, recorta, aparar |
| adapt the reds of an anaglyph | proc:ColorAdapter | adapt the reds, adapt the colors for the anaglyph, anaglyph filter, reds in brown, reds to brown | adapte les rouges, adapter les rouges, filtre anaglyphe, rouges en marron, rouges en brun | Rottöne anpassen, passe die Rottöne an, Anaglyphenfilter | adapta los rojos, adaptar los rojos, filtro anaglifo | adatta i rossi, adattare i rossi, filtro anaglifo | adapta os vermelhos, adaptar os vermelhos, filtro anáglifo |
| 2D to 3D | proc:Depthmap | convert to 3D, 2D to 3D, relief | convertir en 3D, 2D vers 3D, relief | in 3D umwandeln, 2D zu 3D | convertir a 3D, 2D a 3D, relieve | convertire in 3D, 2D in 3D, rilievo | converter em 3D, 2D para 3D, relevo |
