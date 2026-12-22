# Glossaire (français)

Les mots du montage vidéo qu'un utilisateur peut écrire, et ce qu'ils veulent dire dans 3Denlive.
- Lu par l'assistant IA (graphe de connaissance) : le sens des mots d'une demande, et les définitions des réponses de l'aide.
- Une ligne = un sens de ses termes. Un terme de plusieurs sens a plusieurs lignes : le sens courant d'abord, puis les autres.
- Contexte : les mots qui rendent ce sens le plus probable quand ils sont dans la demande.
- Graph : la chose de l'application qu'est ce sens (un contrôle, un réglage, un effet, une action), ou une notion `concept:<id>` ; `concept:<id> > <chose>` = la notion est faite par cette chose. La colonne garde son nom "Graph" dans toutes les langues.
- Modifiable : une ligne ajoutée ou changée est lue à la demande suivante.

## Projet et fichiers

| Termes | Sens | Contexte | Graph | Définition |
|---|---|---|---|---|
| projet, fichier projet, fichier .3De | le projet |  | `concept:project` | Le fichier .3De qui contient le travail : ses médias, ses lignes de temps, leurs clips et effets, ses montages. Enregistré, ouvert, empaqueté en zip. |
| nouveau projet, créer un projet, commencer un projet | un nouveau projet |  | `fn:new_project` | Un projet vide : Enregistrer lui donne son nom et son dossier (par défaut un nouveau dossier de ce nom). |
| enregistrer, sauvegarder, enregistrer le projet | enregistrer le projet | projet, fichier, modifications, sauvegarde | `control:SaveProject` | Écrit le fichier du projet. La première fois, la fenêtre d'enregistrement demande son nom et son dossier. |
| enregistrer, enregistrer l'écran, enregistrement d'écran | filmer l'écran | écran, application, fenêtre, filmer | `concept:screen_recording` | Filme la fenêtre principale de 3Denlive dans une vidéo (bouton de copie de la barre principale, Ctrl+Maj+R). Pas un enregistrement du son : 3Denlive n'enregistre pas de micro. |
| enregistrer sous, sauvegarder sous, enregistrer une copie | enregistrer sous un autre nom |  | `fn:save_project_as` | Enregistre le projet sous un autre nom ou dans un autre dossier ; les médias hors de son dossier peuvent être copiés avec lui. |
| ouvrir, ouvrir un projet, rouvrir | ouvrir un projet | projet, fichier, .3De | `control:OpenProject` | Ouvre un projet : la fenêtre des projets trouvés (les plus récents d'abord), ou un fichier .3De choisi. |
| empaqueter, empaqueter le projet, archiver le projet, zipper le projet | empaqueter le projet |  | `concept:pack_project` | Met le projet et tous ses fichiers (médias, cartes de profondeur, rendus de montages, polices) dans un seul zip, pour le déplacer ou l'envoyer. |
| dossier du projet, rassembler les fichiers, regrouper les fichiers | le dossier du projet |  | `concept:project_folder` | Le dossier du fichier .3De. Les médias y sont de préférence : 3Denlive propose d'y copier un fichier importé, et de déplacer ou copier les fichiers extérieurs quand le dossier change. |
| importer, importer un fichier, ajouter un fichier, charger un fichier | importer un fichier | fichier, vidéo, photo, son, dossier, disque | `action:add_media` | Ajoute un fichier du disque (vidéo, photo, son, scène 3D) à la liste des médias, avec sa disposition stéréo ; il n'est pas encore sur les lignes de temps. |
| annuler, défaire, annuler la dernière modification, revenir en arrière | annuler la dernière modification | modification, dernière, erreur, changement | `action:undo` | Bouton Annuler à droite de Rendu (Ctrl+Z, Cmd+Z sur macOS) : le projet tel qu'il était avant la dernière modification ; Refaire la rétablit. |
| annuler | annuler une fenêtre ou un calcul | calcul, rendu, fenêtre, téléchargement, génération | `concept:cancel` | Le bouton Annuler d'une fenêtre ou d'une progression : ferme la fenêtre sans rien changer, ou arrête le calcul en cours. |
| refaire, rétablir | refaire ce qui a été annulé |  | `fn:redo` | Bouton Refaire (Maj+Ctrl+Z) : rétablit la modification annulée. |
| proxy, copie de travail, clip proxy | une copie de travail |  | `concept:proxy` | Une copie plus légère d'une vidéo (résolution de travail, 15 images par seconde) que 3Denlive fait tout seul dans le dossier WorkCache pour le moniteur ; le rendu lit l'original. |
| réglages, préférences, paramètres, options | les réglages de l'application | application, langue, résolution, modèle | `concept:settings` | Le bouton des réglages de la barre principale : langue, résolutions de travail et de rendu, SDR / HDR, le modèle IA de l'assistant, les images préparées à l'avance. |
| démo, démos, projet de démonstration, projet d'exemple | les démos |  | `concept:demos` | Le premier bouton de la barre principale montre la page des démos du site ; ses boutons Projet téléchargent un projet de démonstration et l'ouvrent. |

## Bibliothèque et médias

| Termes | Sens | Contexte | Graph | Définition |
|---|---|---|---|---|
| bibliothèque, liste des médias, chutier, médiathèque | la liste des médias |  | `concept:media_list` | La liste en haut à gauche de la fenêtre : tous les médias du projet (fichiers, clips de couleur, formes, modèles 3D, rendus de montages). Un média n'y est pas dans le montage tant qu'il n'a pas de clip sur une ligne. |
| média, source, rushes, rush, élément | un média |  | `concept:media` | Une chose de la liste des médias : une vidéo, une photo, un son, un clip de couleur, un clip de formes, un modèle 3D, une scène 3D. Ses clips sont ses placements sur les lignes de temps. |
| vidéo, film, séquence vidéo, fichier vidéo | une vidéo |  | `kind:video` | Un fichier vidéo de la liste des médias (mp4, mov, mkv, webm...), 2D ou stéréo, avec son son. |
| film | le film monté, le montage entier | mon film, final, entier, exporter, rendu, monter | `concept:whole_film` | Le film que l'on monte : tout ce que montrent les lignes de temps du montage, rendu en une vidéo par Rendu. |
| photo, photographie, image fixe, cliché | une photo |  | `kind:image` | Un fichier d'image fixe de la liste des médias (jpg, png, webp, heic, avif...), 2D, ou stéréo (MPO, JPS, côte à côte, un fichier par œil). |
| image | l'image montrée |  | `concept:picture` | Ce que montre un clip à un instant, ou l'image entière du montage dans le moniteur ; pas forcément une photo. |
| son, audio, musique, chanson, voix, bande son, fichier audio | un son |  | `kind:sound` | Un fichier son de la liste des médias (wav, mp3, m4a...), mis sur une ligne audio ; une vidéo porte aussi son propre son. |
| clip couleur, clip de couleur, couleur unie, fond uni, aplat | un clip de couleur |  | `kind:color background` | Un média fait dans 3Denlive (bouton palette de la liste des médias) : une couleur unie, une texture de deux couleurs ou une image répétée, qui remplit le cadre. |
| fond, arrière-plan, fond de couleur | un fond sous les images | couleur, noir, blanc, bleu, rouge, vert, ajoute, mets, crée | `action:add_background` | Un clip de couleur sur la ligne vidéo la plus basse V1, sous tous les autres clips, aussi long que le montage ; une nouvelle ligne est ajoutée en dessous quand V1 contient des clips. |
| au fond, dans le fond, fond | au fond, en arrière (profondeur) | écran, profondeur, derrière, recule, loin, relief, 3D | `concept:at_the_back` | Plus loin du spectateur dans la profondeur 3D : derrière le plan de l'écran (StereoAligner), ou un objet 3D reculé. |
| modèle 3D, objet 3D, texte 3D, titre 3D, logo 3D | un modèle 3D |  | `kind:3D model` | Un média fait dans le modeleur 3D de 3Denlive (bouton cube de la liste des médias) : formes, textes extrudés, objets de la bibliothèque, avec textures ; vu en relief, il peut tourner. |
| formes, dessin, formes vectorielles, flèche, rectangle, cercle, ellipse | un clip de formes |  | `kind:shapes` | Un média de formes vectorielles et de textes dessinés dans 3Denlive (bouton formes de la liste des médias), chacun avec une profondeur ; modifié dans l'éditeur de formes ou sur le moniteur. |
| miniature, bande d'images | une miniature |  | `concept:thumbnail` | La petite image d'un média dans les listes, et la bande d'images dessinée sur les clips des lignes de temps. |
| propriétés, métadonnées, panneau du média, renommer un média | le panneau d'un média |  | `concept:media_panel` | Un clic sur un média de la liste montre son panneau : largeur, rotation, nom, ses clips dans les montages, les médias qu'il utilise, ses métadonnées (EXIF, codecs). |

## Lignes de temps, lignes et clips

| Termes | Sens | Contexte | Graph | Définition |
|---|---|---|---|---|
| timeline, ligne de temps, lignes de temps, chronologie, frise | les lignes de temps |  | `concept:timeline` | Le bas de la fenêtre : les lignes V1, V2... (images) et A1, A2... (sons) avec leurs clips le long du temps ; ce qu'elles montrent est le montage. |
| piste, ligne, calque, couche | une ligne des lignes de temps |  | `concept:line` | Une ligne des lignes de temps : V1, V2... portent des images (V1 en bas, une ligne plus haute est dessinée par-dessus les plus basses), A1, A2... portent des sons. |
| piste, piste audio, piste son | une piste audio d'un fichier | langue, fichier, flux, multipiste, version, doublée | `concept:audio_stream` | Un des flux sonores d'un fichier (une langue, une piste d'un remix) : choisi avec l'effet TrackMixer, ajouté tout seul au clip d'un fichier de plusieurs flux. |
| piste vidéo, ligne vidéo | une ligne vidéo |  | `concept:video_line` | Une ligne d'images V1, V2... : les lignes plus hautes sont dessinées par-dessus les plus basses (V1 en bas) ; un clip vidéo y porte aussi son son. |
| piste audio, ligne audio, piste son, piste sonore | une ligne audio |  | `concept:audio_line` | Une ligne de sons A1, A2... sous les lignes vidéo : seulement des fichiers son ; toutes les lignes sont mixées. |
| ajouter une piste, nouvelle piste, ajouter une ligne, nouvelle ligne, autre piste | ajouter une ligne |  | `fn:new_line` | Les boutons d'ajout de ligne des lignes de temps : une nouvelle ligne juste au-dessus de la ligne sélectionnée de son type (sinon en haut) ; les lignes sont renommées. |
| clip, plan | un clip |  | `concept:clip` | Un placement d'un média sur une ligne des lignes de temps : son début, sa fin, la partie du média qu'il montre, ses fondus et ses effets. Un média peut avoir plusieurs clips. |
| scène, séquence | une scène |  | `concept:scene` | Une partie d'un film : un ou plusieurs clips qui se suivent. |
| tête de lecture, curseur, curseur temporel, position de lecture | le curseur de temps |  | `concept:time_cursor` | La marque rose du temps sur la règle des lignes de temps et du moniteur : l'image montrée, le temps où un clip est coupé, une clé ajoutée. |
| règle, règle temporelle | la règle |  | `concept:ruler` | L'échelle du temps au-dessus des lignes et sous le moniteur ; un clic dessus déplace le curseur de temps. |
| début, temps de début, commencement, commence à | le début du clip sur sa ligne |  | `control:ClipStartTime` | Champ Début du panneau du clip : le temps où le clip commence sur sa ligne ; le changer déplace le clip, pas son contenu. |
| début, commencement | le début du montage | montage, film, projet, lecture, entier | `concept:montage_start` | Le temps 0 du montage : le bouton aux deux flèches noires à gauche de l'horloge y met le curseur de temps. |
| temps de fin, se termine à, finit à, point de sortie | la fin du clip sur sa ligne |  | `control:ClipEndTime` | Champ Fin du panneau du clip : le temps où le clip finit sur sa ligne ; une fin plus tôt raccourcit le clip. |
| durée, longueur, dure | la durée du clip |  | `control:ClipDuration` | Champ Durée du panneau du clip : combien de temps le clip dure sur sa ligne ; sa fin suit. |
| décalage, décalage dans le média, point d'entrée, sauter le début du média | la partie du média que montre le clip |  | `control:ClipShift` | Champ Décalage du panneau du clip : où dans son média le clip commence (secondes sautées) ; le clip reste en place sur sa ligne et montre une autre partie du média. |
| clips liés, clips jumeaux, groupe, clips groupés | des clips liés |  | `concept:linked_clips` | Des clips qui bougent ensemble (les deux vues d'un média stéréo de deux fichiers, un clip de carte de profondeur) ; Délier dans le panneau du clip les sépare. Plusieurs clips sélectionnés avec Maj bougent ensemble. |
| zone, plage de temps, plage horaire, plage sélectionnée, intervalle de temps | une plage de temps |  | `concept:time_range` | Une partie du temps choisie avec l'outil de plage (icône horloge, ou Maj + glisser sur la règle) : la lecture s'arrête à sa fin, le rendu peut ne rendre qu'elle, le bouton caméra vidéo en fait un clip. |
| magnétisme, aimanter, accrocher, aimantation | le magnétisme |  | `concept:snap` | Un clip glissé se colle aux bords des autres clips et au curseur de temps quand il s'en approche. |
| masquer une piste, désactiver une piste, désactiver une ligne, verrouiller une piste | désactiver une ligne |  | `concept:line_active` | La case de la tête d'une ligne coupe ses images et son son ; l'icône de son choisit son son (vidéo gauche, vidéo droite, muet). 3Denlive n'a pas de verrouillage des lignes. |
| trou, vide, espace vide, blanc | un trou entre des clips |  | `concept:gap` | Un temps sans clip sur une ligne : les lignes en dessous se voient, noir s'il n'y en a pas. Supprimer un clip laisse un trou ; 3Denlive n'a pas de suppression avec décalage : sélectionner les clips après lui (outil des lignes de temps) et les déplacer. |
| marqueur, repère, guide | un marqueur |  | `concept:markers` | 3Denlive n'a pas de marqueurs : une plage de temps, les clés d'un effet ou le curseur de temps marquent un temps. |
| dupliquer, copier un clip, copier-coller | dupliquer un clip |  | `concept:duplicate` | Bouton Dupliquer sur la ligne au-dessus du panneau du clip : le même clip sur la ligne au-dessus, au même temps (son son coupé) ; un média peut aussi être remis sur les lignes depuis la liste des médias. |

## Couper, raccourcir, déplacer, supprimer

| Termes | Sens | Contexte | Graph | Définition |
|---|---|---|---|---|
| couper, scinder, diviser, couper en deux, découper, cutter | couper un clip en deux à un temps |  | `control:CutAtPos` | Bouton Couper à la position du panneau du clip (ou l'outil de coupe des lignes de temps pour tous les clips sélectionnés) : le clip devient deux clips au curseur de temps, les deux restent sur la ligne. |
| raccourcir, couper, réduire, écourter | raccourcir un clip par un bout | premières, dernières, début, fin, court, garder, seulement, limiter, enlever | `concept:trim > action:clip_time` | Le clip reste un seul clip, plus court : sa fin plus tôt (Fin, Durée), ou son début plus loin dans son média (Décalage) ; « couper les 2 premières secondes », « ne garder que 10 secondes ». |
| couper, couper le son, coupe le son | couper le son | son, volume, audio | `setting:Gain0` | Le son du clip à 0 (effet Volume, Gain 0), ou la case de son du clip dans son panneau ; l'image reste. |
| coupe, cut, coupe franche, coupe sèche, cut franc | une coupe entre deux plans | entre, plans, transition, sans, brutal, raccord | `concept:hard_cut` | Deux clips l'un après l'autre sans transition : l'image change d'un coup. Dans 3Denlive : le second clip commence où le premier finit, sans fondus. |
| déplacer, bouger, mettre ailleurs, décaler le clip | déplacer un clip dans le temps ou sur une autre ligne |  | `action:move_clip` | Change la place d'un clip : son début sur sa ligne (champ Début, ou glisser), ou sa ligne (boutons Déplacer sur la ligne au-dessus / en dessous). Son contenu et sa longueur restent. |
| déplacer, placer, positionner, bouger | déplacer l'image dans le cadre | !coin, cadre, petite, incrustée | `proc:Placer` | L'effet Placer : déplace et redimensionne l'image d'un clip dans le cadre (image dans l'image), les lignes en dessous se voient autour. |
| déplacer, bouger, amener, rapprocher | déplacer un objet 3D | spectateur, avant, caméra, rapproche, près | `concept:move_3d > action:edit_3d` | Un objet 3D déplacé dans sa scène par les clés de son effet Objets 3D (en avant / en arrière vers le spectateur, sa taille, sa rotation), pas la place de son clip. |
| monter, remonter, ligne au-dessus, piste du dessus, passer au-dessus | monter le clip sur la ligne au-dessus | ligne, piste, au-dessus, V1, V2, V3, calque | `control:MoveClipUp` | Bouton Déplacer sur la ligne au-dessus du panneau du clip : le clip va sur la ligne au-dessus, au même temps. |
| monter, monter le son, augmenter le son, plus fort, augmenter le volume | monter le son | son, volume, musique, voix, audio | `setting:Gain+` | Le son du clip plus fort : effet Volume, Gain au-dessus de 100 %. |
| monter | monter un film (faire le montage) | vidéo, film, montage, séquence | `concept:edit_video` | Faire le montage : placer, couper, enchaîner des clips sur les lignes de temps, puis rendre le film. |
| descendre, ligne en dessous, piste du dessous, passer en dessous | descendre le clip sur la ligne en dessous | ligne, piste, dessous, V1, V2, calque | `control:MoveClipDown` | Bouton Déplacer sur la ligne en dessous du panneau du clip : le clip va sur la ligne en dessous, au même temps. |
| baisser, baisser le son, moins fort, diminuer le volume, baisser le volume | baisser le son | son, volume, musique, voix, audio | `setting:Gain-` | Le son du clip moins fort : effet Volume, Gain sous 100 %. |
| baisser, baisser la lumière, baisser la luminosité | assombrir | lumière, luminosité, image, sombre, clair | `setting:Brightness-` | L'image plus sombre : effet BrightnessContrast, Brightness sous 0. |
| supprimer, enlever, retirer, effacer, ôter, supprimer le clip | supprimer un clip |  | `action:delete_clip` | Bouton Supprimer le clip du panneau du clip (ou Suppr sur les lignes de temps) : le clip quitte sa ligne, avec ses clips liés ; son média reste dans la liste des médias. |
| enlever, supprimer, retirer, ôter | enlever un effet | @effect, effet, filtre, processeur, correction | `concept:remove_effect` | La corbeille du titre d'un effet dans le panneau des processeurs du clip l'enlève ; sa case le désactive seulement. |
| effacer, gommer, effacer un objet, supprimer un objet, effacer une personne | effacer un objet de l'image | objet, personne, gens, voiture, fil, panneau, passant | `concept:eraser > control:AddAI` | L'outil Gomme des générateurs IA : délimiter les objets par des clics, suivis par SAM 2.1 le long de la vidéo, puis remplis par un modèle (ou rendus transparents). |
| suppression avec décalage, supprimer et resserrer, combler le trou, refermer le trou | supprimer et refermer le trou |  | `concept:ripple` | Pas dans 3Denlive : un clip supprimé laisse un trou. Pour le refermer : l'outil qui sélectionne les clips après le curseur de temps, puis les déplacer tous. |

## Fondus et transitions

| Termes | Sens | Contexte | Graph | Définition |
|---|---|---|---|---|
| fondu | un fondu d'un clip |  | `concept:fade > action:fade` | Un clip qui apparaît ou disparaît progressivement : son fondu en entrée au début, son fondu de sortie à la fin (champs du panneau du clip, en secondes), image et son ensemble. |
| fondu en entrée, fondu d'entrée, fondu d'ouverture, ouverture en fondu, fondu au début, apparition en fondu, apparaît progressivement, fondu depuis le noir | un fondu en entrée |  | `control:ClipFadeIn` | Champ Fondu en entrée du panneau du clip : les secondes pendant lesquelles le clip apparaît à son début, depuis ce qui est dessous (noir s'il n'y a rien). |
| fondu en sortie, fondu de sortie, fondu de fermeture, fermeture en fondu, fondu à la fin, disparition en fondu, disparaît progressivement, fondu au noir | un fondu de sortie |  | `control:ClipFadeOut` | Champ Fondu de sortie du panneau du clip : les secondes pendant lesquelles le clip disparaît à sa fin ; sans rien dessous, un fondu au noir. |
| fondu enchaîné, enchaîné, enchaînement en fondu, transition en fondu, fondu croisé | un fondu enchaîné entre deux clips |  | `concept:cross_fade > action:fade` | Un clip se change dans le suivant : le suivant, sur une ligne au-dessus, commence avant la fin de l'autre (un chevauchement) avec un fondu en entrée aussi long que le chevauchement (l'autre peut avoir un fondu de sortie). |
| chevauchement, chevaucher, recouvrement, se superposer | un chevauchement de deux clips |  | `concept:overlap` | Deux clips sur deux lignes qui jouent en même temps un moment : le début du plus haut est avant la fin du plus bas ; avec un fondu en entrée du plus haut, un fondu enchaîné. |
| transition | une transition entre deux clips |  | `concept:transition > action:fade` | Dans 3Denlive les transitions se font avec les fondus de clips qui se chevauchent (fondu enchaîné), ou avec l'effet Transparency et ses masques luma (volets). |
| volet, balayage, transition par volet, opacité, transparence, transparent | un volet ou l'opacité d'un clip |  | `proc:Transparency` | L'effet Transparency : l'opacité d'un clip, un masque luma qui le fait apparaître ou disparaître en volet (dossier lumas), ou un média masque (outil Masque IA) ; avec des clés dans le temps. |
| fondu sonore, fondu du son, fondu audio, fondu de la musique | un fondu du son |  | `concept:audio_fade > action:fade` | Les fondus d'un clip agissent aussi sur son son ; un son sur une ligne audio a son propre fondu en entrée / de sortie dans son panneau de clip. |

## Images clés et animation

| Termes | Sens | Contexte | Graph | Définition |
|---|---|---|---|---|
| image clé, images clés, clé, point clé, keyframe | une image clé |  | `control:KeyAdd` | Une valeur des réglages d'un effet à un temps (la ligne K de chaque effet, le bouton + en ajoute une au curseur de temps) ; entre deux clés les valeurs changent progressivement. |
| animation, animer | une animation |  | `concept:animation` | Un changement dans le temps : les clés d'un effet (un zoom, un déplacement, une couleur), la rotation ou le mouvement d'un objet 3D sur son clip, la rotation continue d'un modèle 3D. |
| interpolation, interpoler | les valeurs entre deux clés | clé, clés, entre | `concept:interpolation` | Entre deux clés les valeurs vont linéairement de l'une à l'autre ; avant la première clé et après la dernière elles restent. |
| Ken Burns, effet Ken Burns, zoom lent, panoramique sur une photo | un zoom et panoramique lents sur une image |  | `proc:Placer` | L'effet Placer avec deux clés : une taille et une place de début, une taille et une place de fin ; l'image bouge et grandit progressivement entre elles. |

## Effets et composition

| Termes | Sens | Contexte | Graph | Définition |
|---|---|---|---|---|
| effet, filtre, processeur, effet vidéo | un effet d'un clip |  | `concept:effect > action:processor` | Un processeur ajouté à un clip (le + au-dessus des processeurs du clip) : couleurs, image, composition, stéréo, son ; il agit sur ce clip seulement, avec ses réglages et ses clés. |
| pile d'effets, effets du clip, processeurs du clip | les effets d'un clip |  | `concept:effect_stack` | Le panneau de droite montre les processeurs du clip sélectionné dans leur ordre : chacun travaille sur l'image que lui donne celui du dessus. |
| composition, compositing, superposition, superposer, surimpression | mettre des images par-dessus d'autres |  | `concept:composition` | Un clip sur une ligne plus haute est dessiné par-dessus les plus basses ; Placer le rend plus petit, Transparency ou Chromakey laissent voir les lignes du dessous. |
| image dans l'image, incrustation d'image, redimensionner, réduire l'image, mettre en petit, vignette incrustée | une image plus petite placée dans le cadre |  | `proc:Placer` | L'effet Placer : taille et place de l'image d'un clip dans le cadre, avec des clés ; les lignes du dessous se voient autour. |
| zoom, zoomer, agrandir l'image, grossir | agrandir l'image d'un clip |  | `proc:Placer` | Placer avec une taille au-dessus de 100 % : l'image du clip plus grande, ses bords hors du cadre ; avec des clés, un zoom dans le temps. |
| zoom, zoomer | le zoom du moniteur | moniteur, aperçu, affichage, ajuster, vue | `concept:monitor_zoom` | Les boutons de zoom à droite du lecteur changent seulement comment le moniteur montre le montage, pas le montage. |
| zoom, zoomer, agrandir | rapprocher un objet 3D | 3D, logo, objet, modèle, caméra | `concept:zoom_3d > action:edit_3d` | Un objet 3D rapproché (avant de son effet Objets 3D) ou agrandi (son échelle), avec des clés sur son clip. |
| recadrer, recadrage, rogner, rogner les bords, couper les bords, tourner l'image, redresser, redresser l'horizon, pencher, incliner | recadrer ou redresser l'image |  | `proc:Cropper` | L'effet Cropper : coupe les bords de l'image (gauche, droite, haut, bas), la tourne de n'importe quel angle, l'incline. |
| rogner | raccourcir un clip | début, fin, durée, secondes, premières, dernières, clip | `concept:trim > action:clip_time` | Le clip reste un seul clip, plus court : sa fin plus tôt (Fin, Durée), ou son début plus loin dans son média (Décalage). |
| tourner la vidéo, tourner la photo, pivoter la photo, faire pivoter, à l'envers, couché, de travers | tourner un média de 90 degrés |  | `concept:rotate_media` | La rotation d'un média (son panneau dans la liste des médias, par 90 degrés) pour une photo ou une vidéo filmée couchée ; ses clips suivent. Un autre angle : Cropper. |
| écran vert, incrustation, incruster, chroma key, chromakey, détourage par couleur | enlever un fond vert |  | `proc:Chromakey` | L'effet Chromakey : les pixels d'une couleur (vert, bleu) deviennent transparents, les lignes du dessous se voient ; Despill enlève ensuite la teinte verte des bords. |
| fond vert, fond bleu | enlever un fond vert | !enlever, supprimer, retirer, détourer, transparent, tourné, incruster, enlève, supprime | `proc:Chromakey` | L'effet Chromakey : les pixels de la couleur du fond deviennent transparents, les lignes du dessous se voient. |
| incrustation, incruster, incrustation de texte | un texte incrusté sur l'image | texte, titre, nom, sous-titre, bandeau | `concept:title` | Un texte par-dessus les images : un clip de formes avec un texte (bouton formes de la liste des médias) sur une ligne plus haute, ou un texte 3D (modeleur 3D). |
| incrusté, incruster, incrustation | un objet 3D incrusté dans un autre | planche, bois, 3D, métal, pierre, marbre, socle, dans | `concept:inlay_3d` | Dans un modèle 3D, un objet enfoncé dans un autre (un texte dans une planche) : ses positions et épaisseurs dans le modeleur 3D. |
| despill, débordement vert, reflet vert, liseré vert | enlever la teinte verte après une incrustation |  | `concept:despill > action:processor` | L'effet Despill, après Chromakey : enlève la lumière verte (ou bleue) que le fond a laissée sur les bords du sujet. |
| masque, cache, rotoscopie, détourage, détourer, isoler un sujet, masque d'objet | un masque d'objets |  | `concept:mask > control:AddAI` | L'outil Masque des générateurs IA : des objets délimités par des clics et suivis par SAM 2.1, faits en une vidéo masque ; utilisée par l'effet Transparency d'un clip. |
| cadre, bordure, encadrement, cadre décoratif | un cadre décoratif autour de l'image | autour, bordure, décoratif, ajoute | `proc:Framing` | L'effet Framing : un cadre (une image du dossier frames) dessiné sur les bords du clip. |
| cadre, hors cadre, dans le cadre, champ | le cadre de l'image finale | hors, sort, entre, dans, bord, bords, dépasse | `concept:output_frame` | Le rectangle de l'image que fait le montage : ce qui en sort ne se voit pas ; un objet devant l'écran coupé par son bord gêne en 3D. |
| pixeliser, pixellisation, mosaïque, flouter un visage, cacher un visage, censurer, anonymiser, flouter une plaque | cacher un visage ou une plaque |  | `proc:Pixelize` | L'effet Pixelize : de gros blocs de couleur sur une zone de l'image (un visage, une plaque d'immatriculation), avec des clés pour la suivre. |
| débruiter, lisser, lissage, adoucir, réduire le bruit, peau lisse, flou, flouter | lisser l'image, moins de bruit |  | `proc:Smoothing` | L'effet Smoothing : lisse les zones plates et la peau, enlève le bruit, garde les contours (filtre guidé). |
| flou, flouter | flouter un visage pour le cacher | visage, plaque, cacher, censurer, anonyme, personnes | `proc:Pixelize` | L'effet Pixelize sur la zone à cacher, avec des clés pour la suivre. |
| netteté, plus net, accentuer, renforcer les détails, image floue, floue, pas net | rendre l'image plus nette |  | `proc:Sharpen` | L'effet Sharpen : des détails plus nets (masque flou) ; pour une image un peu floue. |
| grain, grain de pellicule, grain argentique, ajouter du grain, aspect film | ajouter du grain de film |  | `proc:Grain` | L'effet Grain : ajoute un grain qui bouge comme la pellicule. |
| grain | moins de grain, moins de bruit | moins, enlever, réduire, sans, trop, supprimer | `proc:Smoothing` | L'effet Smoothing enlève le bruit et le grain d'une image. |
| vignettage, vignette, coins sombres, assombrir les bords | assombrir les bords de l'image | coins, bords, sombres, assombrir, effet | `proc:Vignette` | L'effet Vignette : les coins et les bords de l'image plus sombres. |
| distorsion de l'objectif, correction d'objectif, fisheye, distorsion en barillet, déformation GoPro | corriger la distorsion d'un objectif |  | `concept:lens_correction > action:processor` | L'effet LensCorrection : redresse les lignes courbées d'un objectif grand angle (fisheye, caméras d'action). |
| script, BeanShell | un effet de script |  | `concept:scripter` | L'effet Scripter exécute un script BeanShell de l'utilisateur sur les images d'un clip. |

## Couleurs et lumière

| Termes | Sens | Contexte | Graph | Définition |
|---|---|---|---|---|
| étalonnage, étalonner, correction colorimétrique, correction des couleurs, colorimétrie | la correction des couleurs |  | `concept:color_correction > action:processor` | Changer les couleurs et la lumière d'un clip avec ses effets : BrightnessContrast, HueSaturation, ColorTemperature, ColorBalance, Vibrance, Curves. |
| luminosité, exposition, lumière, clarté | la luminosité |  | `setting:Brightness` | Réglage Brightness de l'effet BrightnessContrast : 0 inchangé, au-dessus plus clair, en dessous plus sombre. |
| lumière, éclairage, lampe | la lumière d'une scène 3D | 3D, objet, modèle, lampe, scène, éclaire, ombre | `concept:lamp` | La lampe d'un modèle 3D (section Lampe du modeleur, et des clés de ses clips) : liée à la caméra, ou placée dans la scène. |
| plus lumineux, plus lumineuse, éclaircir, plus clair, plus claire, illuminer, plus de lumière | plus lumineux |  | `setting:Brightness+` | BrightnessContrast, Brightness au-dessus de 0 : l'image plus claire. |
| plus sombre, assombrir, obscurcir, moins lumineux, trop clair, moins de lumière | plus sombre |  | `setting:Brightness-` | BrightnessContrast, Brightness en dessous de 0 : l'image plus sombre. |
| clair, claire, pâle | une couleur claire d'un matériau | !bois, couleur, planche, texture, matière, gris, bleu, vert, chêne, pin | `concept:light_color` | Une teinte claire d'une couleur ou d'un matériau (bois clair, bleu clair) : la texture ou la couleur d'un objet, pas la luminosité de l'image. |
| foncé, foncée | une couleur foncée d'un matériau | !bois, couleur, planche, texture, matière, gris, bleu, vert, noyer | `concept:dark_color` | Une teinte foncée d'une couleur ou d'un matériau (bois foncé, bleu foncé) : la texture ou la couleur d'un objet. |
| contraste | le contraste |  | `setting:Contrast` | Réglage Contrast de l'effet BrightnessContrast : plus de contraste = des noirs plus noirs et des clairs plus clairs. |
| plus de contraste, plus contrasté, plus contrastée, plus de peps | plus de contraste |  | `setting:Contrast+` | BrightnessContrast, Contrast au-dessus de 1. |
| moins de contraste, moins contrasté, plus doux, plus plat | moins de contraste |  | `setting:Contrast-` | BrightnessContrast, Contrast en dessous de 1. |
| gamma, luminosité des tons moyens | le gamma |  | `proc:BrightnessContrast` | Réglage Gamma de l'effet BrightnessContrast : éclaircit ou assombrit les tons moyens, le noir et le blanc gardés. |
| saturation, intensité des couleurs | la saturation |  | `setting:Saturation` | Réglage Saturation de l'effet HueSaturation : la force des couleurs ; 0 = noir et blanc. |
| plus saturé, plus saturée, plus coloré, plus colorée, couleurs plus vives, couleurs plus fortes, couleurs vives | plus saturé |  | `setting:Saturation+` | HueSaturation, Saturation au-dessus de 1 : des couleurs plus fortes. |
| moins saturé, moins saturée, désaturer, couleurs ternes, délavé, couleurs moins vives | moins saturé |  | `setting:Saturation-` | HueSaturation, Saturation en dessous de 1 : des couleurs plus pâles. |
| noir et blanc, noir & blanc, monochrome, niveaux de gris, sans couleur, N&B | noir et blanc |  | `setting:Saturation0` | HueSaturation, Saturation 0 : l'image en nuances de gris. |
| teinte, tonalité, décaler les couleurs, changer les couleurs, une seule couleur | la teinte des couleurs |  | `proc:HueSaturation` | L'effet HueSaturation : tourne les teintes (Hue), la saturation et la luminosité, de toutes les couleurs ou d'une plage de couleurs. |
| balance des blancs, température de couleur, température | la balance des blancs |  | `proc:ColorTemperature` | L'effet ColorTemperature : Temperature en kelvins, 6500 inchangé, en dessous plus froid (plus bleu), au-dessus plus chaud (plus orangé). |
| plus chaud, plus chaude, chaleureux, plus orangé, plus jaune, doré, ambiance coucher de soleil | des couleurs plus chaudes |  | `setting:ColorTemperature_kelvin+` | ColorTemperature, Temperature au-dessus de 6500 K : plus orangé. |
| plus froid, plus froide, froid, plus bleu, plus bleue, bleuté, bleutée, glacial | des couleurs plus froides |  | `setting:ColorTemperature_kelvin-` | ColorTemperature, Temperature en dessous de 6500 K : plus bleu. |
| balance des couleurs, dominante, dominante de couleur, teinte verte, teinte magenta, ombres, tons moyens, hautes lumières | les couleurs des ombres, tons moyens et hautes lumières |  | `proc:ColorBalance` | L'effet ColorBalance : déplace les couleurs des ombres, des tons moyens et des hautes lumières séparément (une dominante enlevée, un look). |
| vibrance, éclat, couleurs plus vivantes, plus de vie | la vibrance |  | `proc:Vibrance` | L'effet Vibrance : renforce les couleurs ternes plus que les fortes, les tons de peau gardés. |
| courbes, courbe de tons, look, préréglage, vintage, rétro, vieux film, négatif, traitement croisé | courbes de tons et looks |  | `proc:Curves` | L'effet Curves : préréglages (vintage, négatif, traitement croisé, contraste plus fort...) ou 3 points d'une courbe de tons. 3Denlive ne lit pas de fichier LUT. |
| histogramme, forme d'onde, vectorscope, parade RVB, oscilloscope, vumètre, spectre | une analyse de l'image ou du son |  | `concept:scopes > action:processor` | Les effets du dossier Moniteur : ils ne changent rien, ils montrent une analyse de l'image (Histogram, Waveform, Vectorscope, HdrCurve) ou du son (AudioMeter, Spectrum) à leur place parmi les effets du clip. |
| coloriser, colorisation, mettre en couleur une photo noir et blanc, coloriser une vieille photo | coloriser une photo noir et blanc |  | `concept:colorize > control:AddAI` | L'outil Colorisation des générateurs IA (DDColor) : donne des couleurs à une photo noir et blanc, sa lumière gardée. |

## Son

| Termes | Sens | Contexte | Graph | Définition |
|---|---|---|---|---|
| volume, gain, niveau sonore, niveau du son | le volume |  | `setting:Gain` | Réglage Gain de l'effet Volume : 100 % inchangé, au-dessus plus fort, 0 muet. |
| plus fort, monter le volume, augmenter le volume, augmenter le son, plus de son | plus fort |  | `setting:Gain+` | Volume, Gain au-dessus de 100 %. |
| moins fort, plus bas, baisser le volume, diminuer le volume, diminuer le son | moins fort |  | `setting:Gain-` | Volume, Gain en dessous de 100 %. |
| muet, couper le son, sans son, silence, rendre muet, enlever le son | couper le son |  | `setting:Gain0` | Volume, Gain 0 (ou la case son du panneau du clip) : le clip sans son, son image gardée. |
| balance, panoramique, panoramique gauche droite | la balance gauche / droite |  | `proc:Volume` | Réglage Balance de l'effet Volume : le son plus à gauche ou à droite. |
| normaliser, normalisation, sonie, loudness, LUFS, même niveau sonore | normaliser le niveau sonore |  | `proc:Loudness` | L'effet Loudness : mesure la sonie du clip (EBU R128) et l'amène à un niveau cible, pour que les clips sonnent pareil. |
| égaliseur, égalisation, EQ, graves, aigus, médiums, plus de graves, moins d'aigus | l'égaliseur |  | `proc:Equalizer` | L'effet Equalizer : plus ou moins de graves, de médiums et d'aigus. |
| de-esser, désesseur, sifflantes, sifflements de la voix | adoucir les s des voix |  | `concept:deesser > action:processor` | L'effet DeEsser : adoucit les s et ch sifflants d'une voix. |
| multipiste, pistes audio du fichier, langue audio, piste de langue | les pistes audio d'un fichier |  | `concept:track_mixer > action:processor` | L'effet TrackMixer : un curseur par piste audio du fichier (langues, pistes d'un remix), de 0 à 400 %. |
| séparer les pistes, séparation des pistes, stems, isoler la voix, enlever la voix, karaoké, remix, instrumental | séparer les instruments et la voix |  | `concept:remix > control:AddAI` | L'outil Remix des générateurs IA (Demucs) : sépare batterie, basse, voix et le reste d'un son en pistes, écoutées et enregistrées en un fichier multipiste. |
| doublage, doubler, voix traduite, voix off dans une autre langue | une voix traduite dans une autre langue |  | `concept:dubbing > control:AddAI` | L'outil Doublage des générateurs IA : reconnaît la parole, la traduit, la dit avec une voix (native, ou la voix de chaque personne), en un son à mettre sur une ligne audio. |
| générer une musique, musique IA, composer une musique, musique de fond | générer une musique |  | `concept:music_ai > control:AddAI` | L'outil Musique des générateurs IA (MusicGen) : une musique à partir d'une description, de quelques secondes, puis rallongée. |
| bruitage, bruitages, effet sonore, effets sonores, bruit de | un effet sonore |  | `concept:sfx_ai > control:AddAI` | L'outil Effets sonores des générateurs IA (Woosh) : un son (un choc, un animal, une machine, une ambiance) à partir d'une description et d'une durée. |
| forme d'onde, onde sonore | la forme d'onde d'un son | clip, son, audio, ligne, barre | `concept:waveform` | Le dessin du son sous la bande d'images d'un clip et sur les clips des lignes audio. |

## Vitesse et temps

| Termes | Sens | Contexte | Graph | Définition |
|---|---|---|---|---|
| vitesse, vitesse de lecture, vitesse du clip | la vitesse d'un clip |  | `proc:Speed` | L'effet Speed : de 10 à 800 %, avec des clés (une rampe de vitesse) ; le clip s'allonge quand il ralentit, son son suit (ou garde sa hauteur). |
| ralenti, au ralenti, ralentir, effet ralenti | le ralenti |  | `unit:slow motion` | Speed en dessous de 100 % (50 % par défaut) : le clip plus lent et plus long. |
| accéléré, en accéléré, accélérer, time-lapse, hyperlapse | l'accéléré |  | `unit:faster` | Speed au-dessus de 100 % : le clip plus rapide et plus court. |
| accélérer, plus vite | un objet 3D qui tourne plus vite | 3D, logo, objet, tour, rotation, tourne, modèle | `concept:spin_faster > action:edit_3d` | La rotation continue d'un modèle 3D (degrés par seconde de son modeleur) ou le tour de son clip rendus plus rapides. |
| rampe de vitesse, variation de vitesse, vitesse variable, remappage temporel | une vitesse qui change le long du clip |  | `concept:speed_ramp > proc:Speed` | L'effet Speed avec plusieurs clés : la vitesse passe d'une valeur à l'autre le long du clip. |
| garder la hauteur du son, voix de canard, voix de chipmunk, hauteur du son | garder la hauteur du son |  | `concept:keep_pitch > proc:Speed` | Option Garder la hauteur du son de l'effet Speed : la voix garde sa hauteur quand le clip va plus vite ou plus lentement. |
| inverser, lecture inversée, à l'envers dans le temps, marche arrière, rembobiner | lire un clip à l'envers |  | `concept:reverse` | Pas dans 3Denlive : un clip se lit toujours en avant. Une vidéo inversée doit être faite avant de l'importer. |
| arrêt sur image, image figée, figer l'image, geler l'image | une image figée |  | `concept:freeze_frame` | Pas une fonction à part : le bouton appareil photo du moniteur ajoute l'image du curseur de temps à la liste des médias comme une photo, à mettre ensuite sur une ligne aussi longtemps que voulu. |
| timecode, horloge, code temporel | l'horloge du temps |  | `concept:timecode` | L'horloge du lecteur : heures:minutes:secondes:centièmes du curseur de temps, à taper pour aller à un temps. |
| cadence, images par seconde, i/s, fps, fréquence d'images | la cadence d'images |  | `concept:frame_rate` | Images par seconde d'une vidéo (24, 25, 30, 60) ; le rendu a la sienne ; les copies de travail du moniteur sont à 15. |
| image | une image d'une vidéo | suivante, précédente, par, seconde, première, dernière, fixe | `concept:frame` | Une image d'une vidéo : une vidéo montre 24, 25, 30... images par seconde. Les flèches du lecteur avancent d'une image. |

## Textes, titres et sous-titres

| Termes | Sens | Contexte | Graph | Définition |
|---|---|---|---|---|
| titre, texte, carton, intertitre, bandeau, texte à l'écran | un texte sur les images |  | `concept:title` | Un texte par-dessus les images : un clip de formes avec un texte (bouton formes de la liste des médias) sur une ligne plus haute, avec sa profondeur ; ou un texte 3D (modeleur 3D). |
| titre, nom de la ligne, nom de la piste | le nom d'une ligne | ligne, piste, V1, V2, A1, renommer | `concept:line_name` | Le titre d'une ligne des lignes de temps (sa tête) : vide = son nom par position, V1, A1... |
| sous-titres, sous-titre, sous-titrage, SRT, VTT, fichier de sous-titres | des sous-titres |  | `proc:Subtitles` | L'effet Subtitles : les textes d'un fichier .srt / .vtt montrés à leurs temps sur le clip, leur style modifié comme un texte. |
| transcrire, transcription, sous-titres automatiques, reconnaissance de la parole, générer des sous-titres, traduire les sous-titres | des sous-titres faits depuis la parole |  | `concept:transcription > control:AddAI` | L'outil Sous-titres des générateurs IA : reconnaît la parole d'une vidéo ou d'un son et écrit des fichiers .srt, dans sa langue et traduits dans d'autres. |
| police, police de caractères, typographie, fonte | la police d'un texte |  | `concept:font` | La police d'un texte d'un clip de formes, de sous-titres ou d'un texte 3D ; les polices utilisées vont avec le projet (dossier Fonts). |
| dessiner, outils de dessin, éditeur de formes, annoter, flèche sur l'image | dessiner des formes sur l'image |  | `concept:shapes_editor` | L'éditeur de formes (un clip de formes, ou sur le moniteur quand son clip est sélectionné) : rectangles, ellipses, flèches, textes, chacun avec sa profondeur, avec des clés dans le temps. |

## Stéréoscopie (relief 3D)

| Termes | Sens | Contexte | Graph | Définition |
|---|---|---|---|---|
| stéréoscopie, stéréoscopique, 3D stéréo, stéréo | la stéréoscopie |  | `concept:stereoscopy` | Deux vues, une pour chaque œil, prises de deux endroits un peu écartés : le cerveau voit le relief. 3Denlive monte de telles paires et en fait à partir de la 2D. |
| parallaxe, disparité, décalage horizontal entre les vues | la parallaxe |  | `concept:parallax > proc:StereoAligner` | L'écart horizontal entre la place d'un point dans la vue gauche et dans la vue droite : nul sur le plan de l'écran, dans un sens devant, dans l'autre derrière. |
| plan de l'écran, plan écran, convergence, parallaxe zéro, fenêtre stéréo | le plan de l'écran |  | `proc:StereoAligner` | La profondeur vue sur l'écran lui-même : StereoAligner le déplace (réglage P) ; ce qui est plus près sort de l'écran, ce qui est plus loin passe derrière. |
| devant l'écran, derrière l'écran, sortir de l'écran, jaillissement, jaillir, dans l'écran | devant ou derrière l'écran |  | `proc:StereoAligner` | Où une image est vue en profondeur : StereoAligner déplace toute l'image devant ou derrière le plan de l'écran. |
| sortir de l'écran, jaillir | un objet 3D qui sort de l'écran | 3D, logo, objet, modèle, titre | `concept:move_3d > action:edit_3d` | Un objet 3D amené vers l'avant (avant de son effet Objets 3D) : il sort de l'écran vers le spectateur. |
| vers l'avant, vers le spectateur, vient devant, s'avance, se rapproche du spectateur | un objet 3D qui vient vers le spectateur | !3D, logo, objet, modèle, titre, statue, tourne, rotation | `concept:forward_3d > action:edit_3d` | Un objet 3D amené vers le spectateur pendant son clip (avant de son effet Objets 3D, par des clés), puis ramené à sa place si demandé ; sans toucher les bords de l'image si demandé. |
| aligner les vues, alignement, disparité verticale, décalage vertical, rotation entre les vues, alignement automatique | aligner les deux vues |  | `concept:alignment > proc:StereoAligner` | StereoAligner sur chaque clip : enlève l'écart vertical, la rotation et la différence de taille entre les vues gauche et droite (bouton d'alignement automatique). |
| côte à côte, côte-à-côte, SBS, parallèle, vision parallèle, demi SBS, SBS complet | des vues côte à côte |  | `value:Layout.parallel` | Un fichier stéréo avec la vue gauche sur la moitié gauche et la vue droite sur la moitié droite (parallèle) ; demi SBS = chaque vue compressée à la moitié de sa largeur. |
| vues croisées, vision croisée, vue croisée, en vision croisée, louchant | des vues croisées |  | `value:Layout.crossed` | Un fichier stéréo côte à côte avec la vue droite à gauche (à voir en croisant les yeux). |
| anaglyphe, rouge cyan, rouge-cyan, lunettes rouge cyan, lunettes 3D | un anaglyphe |  | `value:Layout.anaglyph` | Une image où chaque vue ne garde que certaines couleurs (rouge pour l'œil gauche, cyan pour le droit), vue avec des lunettes colorées ; importée telle quelle, ou faite par le moniteur et le rendu (modes RC, Dubois...). |
| mode de visualisation, mode d'affichage, voir en anaglyphe, affichage entrelacé, mode TV 3D | comment le moniteur montre la 3D |  | `concept:display_mode` | Le mode du moniteur et du lecteur plein écran : anaglyphe (RC, Dubois...), côte à côte, lignes ou colonnes entrelacées, un œil ; le rendu choisit ses formats à part. |
| un fichier par œil, deux fichiers, fichiers gauche et droit, fichier gauche, fichier droit | un fichier par œil |  | `value:Layout.left_right` | Un média stéréo de deux fichiers, la vue gauche dans l'un et la vue droite dans l'autre. |
| dessus-dessous, haut-bas, top-bottom, over-under | des vues l'une au-dessus de l'autre |  | `concept:over_under` | Un fichier stéréo avec une vue au-dessus de l'autre : pas une disposition d'import de 3Denlive (côte à côte, croisé, un fichier par œil, anaglyphe, MPO, JPS). |
| MPO, JPS, photo stéréo, photo 3D | un fichier de photo stéréo |  | `concept:stereo_photo` | MPO (deux images dans un fichier, des appareils 3D) et JPS (un JPEG de deux vues) : importés avec leur propre disposition. |
| œil gauche, œil droit, vue gauche, vue droite, les deux vues, vues | les vues des yeux |  | `concept:views` | Les deux images d'une image stéréo ; les sources 2D ont une vue, la conversion en 3D fait l'autre. |
| base stéréo, entraxe, écartement des yeux, écartement des caméras | la distance entre les deux yeux |  | `concept:stereo_base` | La distance entre les deux caméras d'une paire stéréo : plus grande = plus de relief. Modèles 3D : leur réglage de profondeur ; scènes 3D : le curseur B. |
| profondeur, plus de relief, moins de relief, relief plus fort, plus de 3D, 3D plus plate | la quantité de relief |  | `concept:depth_amount` | La force du relief : une image 2D convertie par Depthmap (son réglage D), une paire stéréo par DepthmapStereo, un modèle 3D par son réglage de profondeur. |
| images fantômes, fantômes, diaphonie, ghosting, images doubles | les images fantômes d'un anaglyphe |  | `concept:ghosting > action:processor` | Chaque œil voit un peu de l'autre vue à travers les lunettes : l'effet ColorAdapter le réduit pour les anaglyphes. |
| violation de fenêtre, violation de bord, fenêtre flottante, coupé par le bord | un objet devant l'écran coupé par le bord |  | `concept:window_violation` | Un objet sorti de l'écran coupé par le bord du cadre fatigue les yeux : avancer le plan de l'écran (StereoAligner) pour qu'il soit derrière l'écran aux bords. |
| fatigue visuelle, confort visuel, mal de tête, budget de profondeur, trop de 3D | le confort de la 3D |  | `concept:comfort` | Trop de parallaxe, un écart vertical entre les vues ou des objets coupés par les bords fatiguent les yeux : moins de relief, des vues alignées, le plan de l'écran déplacé. |

## Profondeur et conversion en 3D

| Termes | Sens | Contexte | Graph | Définition |
|---|---|---|---|---|
| convertir en 3D, conversion 2D-3D, passer en 3D, mettre en relief, donner du relief, relief, conversion en relief | convertir une image 2D en 3D |  | `proc:Depthmap` | L'effet Depthmap : une carte de profondeur du clip 2D (calculée par Depth Anything V2) déplace ses pixels pour faire la seconde vue ; D = la quantité de relief. |
| mettre en 3D, rendre 3D | convertir une image 2D en 3D | !photo, vidéo, image, 2D, film, plate | `proc:Depthmap` | Mettre une photo ou une vidéo 2D en 3D est l'effet Depthmap (un objet ou un texte 3D se fait dans le modeleur 3D). |
| carte de profondeur, carte Z, image de profondeur | une carte de profondeur |  | `concept:depth_map > proc:Depthmap` | Une image grise où le blanc est près et le noir loin, une par vue ; calculée par Depth Anything V2 à côté du fichier du média (_3eDepthMap), ou un média de l'utilisateur. |
| changer la profondeur d'une vidéo stéréo, ajuster la 3D d'une paire stéréo, plus de profondeur sur une vidéo 3D | changer la profondeur d'une paire stéréo |  | `concept:depth_stereo > action:processor` | L'effet DepthmapStereo : à partir des cartes de profondeur des deux vues, refait une paire stéréo avec plus ou moins de relief ; recolorise aussi un anaglyphe. |
| recoloriser, recolorisation, recoloriser un anaglyphe, couleurs d'un anaglyphe | rendre les couleurs d'un anaglyphe |  | `concept:recolorize > action:processor` | Option Recoloriser de DepthmapStereo : chaque vue d'un anaglyphe importé reçoit les couleurs qui lui manquent depuis l'autre vue. |
| trous, désocclusion, bouchage des trous, remplir les trous, remplissage, inpainting, bords étirés | les trous d'une conversion en 3D | 3D, conversion, profondeur, bords, objet, IA, interpolation | `concept:hole_filling > action:processor` | Les parties derrière les objets proches que la seconde vue doit montrer mais que la source n'a jamais vues : remplies par interpolation, ou par un modèle IA (bouton Bouchage des trous de Depthmap / DepthmapStereo). |
| scène 3D, nuage de points, Gaussian splatting, gaussiennes, bouger la caméra dans une photo, nouveau point de vue | une scène 3D faite depuis une photo |  | `concept:scene3d > action:processor` | L'outil Scène 3D des générateurs IA (Flash3D, Depth Pro, carte de profondeur) et l'effet Scene3D : une photo ou une vidéo transformée en une scène vue par une caméra stéréo qui peut bouger. |

## Modèles 3D

| Termes | Sens | Contexte | Graph | Définition |
|---|---|---|---|---|
| créer un objet 3D, faire un modèle 3D, modéliser | créer un modèle 3D |  | `fn:new_3d_model` | Le bouton cube de la liste des médias ouvre le modeleur 3D : formes (cube, sphère, cylindre, cône, tore, pyramide, plan, tube), textes extrudés, objets de la bibliothèque, textures ; Enregistrer ajoute le modèle à la liste des médias. |
| modeleur 3D, modeleur, modifier le modèle 3D, ouvrir le modeleur | le modeleur 3D |  | `fn:Media.edit_in_modeler` | La fenêtre des modèles 3D : arbre des objets, Position / Rotation / Échelle, texte, texture, groupe, caméra, lampe, rotation continue ; le crayon d'un modèle 3D dans la liste des médias la rouvre. |
| extrusion, extruder, épaisseur du texte, texte épais | l'épaisseur d'un texte 3D |  | `concept:extrusion` | Un texte 3D est ses lettres poussées en profondeur : son épaisseur dans le modeleur (une ligne de texte fait 1 de haut). |
| texture, matière, matériau, surface, finition | la texture d'un objet 3D |  | `concept:texture` | L'aspect de la surface d'un objet 3D : une couleur, une texture de la bibliothèque (bois, métaux, pierres...), une image ou une vidéo ; par objet ou par face (Texture... du modeleur). |
| texture | la texture d'un clip de couleur | fond, clip couleur, arrière-plan, carreaux, motif | `concept:texture_background` | Un clip de couleur peut être une texture de la bibliothèque répétée (carreaux), ou une image du disque. |
| plateau tournant, tourner en continu, tourner sans arrêt, tourner tout le temps, rotation continue, tourner sur lui-même en boucle | un modèle 3D qui tourne tout le temps |  | `fn:Media.spin` | La rotation continue d'un modèle 3D (degrés par seconde, dans son modeleur) : il tourne autour de son axe vertical aussi longtemps que durent ses clips. |
| caméra 3D, caméra du modèle, point de vue, angle de vue, orbite | la caméra d'un modèle 3D |  | `concept:camera_3d` | La vue d'un modèle 3D (cible, angle, distance) dans son modeleur, et par clé dans l'effet Objets 3D de ses clips : libre, ou sur un axe. |
| bibliothèque d'objets 3D, objets 3D tout faits, catalogue d'objets | la bibliothèque d'objets 3D |  | `concept:object_library` | Dans le modeleur, Ajouter une forme > objets : 542 objets tout faits (meubles, animaux, véhicules, plantes...) à mettre dans un modèle. |
| grouper, grouper les objets, dégrouper | grouper des objets 3D | objets, 3D, modeleur, modèle | `concept:group_3d` | Dans le modeleur, des objets groupés bougent, tournent et changent de taille ensemble ; Dégrouper les sépare. |

## Outils d'IA

| Termes | Sens | Contexte | Graph | Définition |
|---|---|---|---|---|
| générateur IA, outils IA, générer avec l'IA, intelligence artificielle | les générateurs IA |  | `control:AddAI` | Le bouton IA de la liste des médias : vidéo, colorisation, masque, gomme, scène 3D, musique, effets sonores, remix, sous-titres, doublage ; les modèles tournent sur l'ordinateur. |
| générer une vidéo, vidéo IA, texte vers vidéo, vidéo à partir d'une description, créer une vidéo avec l'IA | générer une vidéo |  | `concept:text_to_video > control:AddAI` | L'outil Vidéo des générateurs IA (Wan 2.2) : une vidéo de 1 à 5 s à partir d'une description, éventuellement partant d'une image ; demande un GPU NVIDIA ou Apple Silicon. |
| animer une photo, donner vie à une photo, image vers vidéo, photo vers vidéo | animer une photo avec l'IA |  | `concept:image_to_video > control:AddAI` | L'outil Vidéo des générateurs IA avec une image de référence : la vidéo part de cette image et la description dit ce qui bouge. |
| prompt, description, consigne | la description donnée à un générateur |  | `concept:prompt` | Ce que l'utilisateur écrit à un générateur IA ; pour la vidéo, un LLM la réécrit en un prompt anglais (montré à droite, modifiable). |
| assistant, assistant IA, discussion, chat, chatbot | l'assistant IA |  | `concept:assistant` | Le champ en bas à droite de la fenêtre : une demande en mots, faite par l'assistant dans l'interface, ou une question répondue depuis la documentation. |

## Moniteur et lecture

| Termes | Sens | Contexte | Graph | Définition |
|---|---|---|---|---|
| moniteur, aperçu, prévisualisation, visionneuse, fenêtre d'aperçu | le moniteur |  | `concept:monitor` | L'image au milieu de la fenêtre : le montage (ou le média sélectionné) au curseur de temps, dans le mode 3D choisi (anaglyphe, côte à côte...). |
| lecture, lire, jouer, pause, stop, lancer la lecture, lire le montage | lire le montage |  | `concept:playback` | Les boutons sous le moniteur : lecture, pause, stop (retour au début de la lecture) ou stop ici, pas d'une image ou de quelques secondes. |
| plein écran | le lecteur plein écran |  | `concept:full_screen` | Le bouton plein écran du moniteur : le montage lu sur tout l'écran (ou un second écran, une TV 3D) dans son mode 3D. |
| instantané, image fixe, exporter une image, enregistrer l'image, capturer une image, capture d'image | une image fixe du montage |  | `concept:snapshot` | Le bouton appareil photo du moniteur : l'image au curseur de temps à la qualité du rendu, ajoutée à la liste des médias (les deux vues côte à côte, ou l'anaglyphe du moniteur). |
| capture d'écran, copie d'écran, copier l'écran, copier la fenêtre | une copie de l'écran |  | `concept:screen_copy` | Le bouton de copie de la barre principale : le moniteur, la fenêtre ou l'écran copié dans le presse-papiers (Ctrl+Maj+C). |
| qualité d'aperçu, résolution de travail, résolution de l'aperçu, qualité du moniteur | la résolution du moniteur |  | `concept:work_resolution` | La résolution à laquelle calcule le moniteur (DVD 576 lignes par défaut), réglée dans les réglages ou le moniteur ; le rendu a la sienne. |

## Rendu, formats, montages

| Termes | Sens | Contexte | Graph | Définition |
|---|---|---|---|---|
| rendu, faire le rendu, exporter, exporter la vidéo, générer la vidéo, vidéo finale | rendre le montage dans un fichier vidéo |  | `control:Render` | Le bouton Rendu de la barre principale : le montage calculé à la qualité du rendu dans une vidéo (formats parallèle, croisé, anaglyphes, un œil...), avec une page web pour la lire. |
| anaglyphe, anaglyphes, côte à côte, parallèle, croisé, vues croisées, un œil, œil gauche, œil droit, Dubois | un format 3D du rendu | !rendu, exporter, export, rendre, fichier vidéo, sortie | `concept:render_format > control:Render` | Les formats du rendu, choisis par des cases de sa fenêtre, tous faits en une passe : _P parallèle (côte à côte), _X croisé, _A et _Dubois anaglyphes, _Left et _Right un œil. |
| exporter, exporter l'image, exporter une photo | une image fixe | !image, photo, cliché, vue | `concept:snapshot` | Exporter une image est le bouton appareil photo du moniteur (une image fixe du montage au curseur de temps), pas le rendu d'une vidéo. |
| format de sortie, format vidéo, conteneur, mp4, format de fichier, format de la vidéo | le format du fichier rendu |  | `concept:output_format` | Le rendu écrit du MP4 (H.264, ou H.265 en HDR) ou une suite d'images ; les dispositions 3D se choisissent par cases à cocher (_P parallèle, _X croisé, _A et _Dubois anaglyphes, _Left, _Right). |
| codec, H.264, H.265, HEVC, encodeur, compression, débit, débit binaire, qualité vidéo | la façon dont la vidéo est codée |  | `concept:codec` | Le rendu code en H.264 (H.265 en HDR) ; sa « Qualité vidéo » règle la compression ; les anaglyphes peuvent garder leurs couleurs en pleine résolution (4:4:4). |
| résolution, taille de la vidéo, 1080p, 720p, 4K, full HD, HD | la taille des images |  | `concept:resolution` | Le nombre de lignes des images : la qualité du rendu (rendu) et la résolution de travail (moniteur) se règlent à part ; 576 (DVD) par défaut pour le moniteur. |
| format d'image, rapport d'aspect, ratio, 16:9, 4:3, 9:16, portrait, paysage, vidéo verticale | le rapport de l'image |  | `concept:aspect_ratio` | Le rapport largeur / hauteur de la sortie ; un montage portrait (vertical) se choisit dans les réglages de la sortie ; un média se tourne par les rotations de son panneau. |
| séquence d'images, suite d'images, séquence PNG, images une par une | un rendu en images |  | `concept:image_sequence` | Le rendu peut écrire une image par trame au lieu d'une vidéo (sans son). |
| page web, lecteur HTML, lecteur stéréo, page pour regarder | la page faite avec un rendu |  | `concept:html_player` | Chaque vidéo rendue reçoit une page .html à côté d'elle, qui la lit dans tous les modes 3D dans un navigateur. |
| rendre la sélection, rendre une partie, exporter une partie, vidéo des clips sélectionnés | rendre une partie du montage |  | `concept:range_clip` | Le bouton caméra du moniteur : la plage de temps (ou les clips sélectionnés seuls) rendue en un clip ajouté à la liste des médias ; la fenêtre de rendu peut aussi ne rendre que la plage de temps. |
| montage, séquence, sous-montage, séquence imbriquée, clip composé | un montage du projet |  | `concept:montage` | Un projet contient plusieurs montages (la liste sous la liste des médias) : chacun ses lignes de temps ; un montage rendu peut être mis comme clip dans un autre (imbriqué). |

## HDR

| Termes | Sens | Contexte | Graph | Définition |
|---|---|---|---|---|
| HDR, grande plage dynamique, HLG, PQ, HDR10, Dolby Vision | une grande plage dynamique |  | `concept:hdr` | Des images dont la lumière dépasse le blanc d'un écran ordinaire (vidéos HLG, PQ / HDR10, photos HEIC / AVIF à gain map) ; lues, calculées (flottants) et rendues en HDR quand les modes sont réglés en HDR. |
| SDR, plage dynamique standard, écran ordinaire | une plage de lumière ordinaire |  | `concept:sdr` | La lumière d'un écran ordinaire, au plus le blanc ; une source HDR y est ramenée par la sigmoïde par défaut (ou l'effet compression HDR). |
| tone mapping, compression HDR, convertir le HDR en SDR, hautes lumières trop fortes | l'effet compression HDR |  | `concept:tone_mapping > action:processor` | L'effet Compression HDR du dossier Couleurs : une sigmoïde (contraste, milieu, blanc) qui ramène la lumière d'un clip HDR à une sortie SDR. |
