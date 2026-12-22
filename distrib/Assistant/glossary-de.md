# Glossar (Deutsch)

Die Wörter des Videoschnitts, die ein Benutzer schreiben kann, und was sie in 3Denlive bedeuten.
- Vom KI-Assistenten gelesen (Wissensgraph): die Bedeutung der Wörter einer Anfrage und die Definitionen der Antworten der Hilfe.
- Eine Zeile = eine Bedeutung ihrer Begriffe. Ein Begriff mit mehreren Bedeutungen hat mehrere Zeilen: die übliche Bedeutung zuerst, dann die anderen.
- Kontext: die Wörter, die diese Bedeutung wahrscheinlicher machen, wenn sie in der Anfrage stehen.
- Graph: das Ding der Anwendung, das diese Bedeutung ist (ein Bedienelement, eine Einstellung, ein Effekt, eine Aktion), oder ein Begriff `concept:<id>`; `concept:<id> > <Ding>` = der Begriff wird von diesem Ding ausgeführt. Die Spalte heißt in allen Sprachen "Graph".
- Bearbeitbar: eine hinzugefügte oder geänderte Zeile wird bei der nächsten Anfrage gelesen.

## Projekt und Dateien

| Begriffe | Bedeutung | Kontext | Graph | Definition |
|---|---|---|---|---|
| Projekt, Projektdatei, .3De-Datei | das Projekt |  | `concept:project` | Die .3De-Datei mit der Arbeit: ihre Medien, ihre Zeitleisten mit Clips und Effekten, ihre Montagen. Gespeichert, geöffnet, als Zip gepackt. |
| neues Projekt, Projekt erstellen, Projekt anlegen | ein neues Projekt |  | `fn:new_project` | Ein leeres Projekt: Speichern gibt ihm seinen Namen und seinen Ordner (standardmäßig ein neuer Ordner dieses Namens). |
| speichern, Projekt speichern, sichern | das Projekt speichern |  | `control:SaveProject` | Schreibt die Projektdatei. Beim ersten Mal fragt das Speicherfenster Namen und Ordner. |
| Bildschirm aufnehmen, Bildschirmaufnahme, Anwendung aufnehmen | den Bildschirm aufnehmen | Bildschirm, Anwendung, Fenster | `concept:screen_recording` | Filmt das Hauptfenster von 3Denlive in ein Video (Kopierknopf der Hauptleiste, Strg+Umschalt+R). Keine Tonaufnahme: 3Denlive nimmt kein Mikrofon auf. |
| speichern unter, unter anderem Namen speichern, Kopie speichern | unter anderem Namen speichern |  | `fn:save_project_as` | Speichert das Projekt unter anderem Namen oder in einem anderen Ordner; die Medien außerhalb seines Ordners können mitkopiert werden. |
| öffnen, Projekt öffnen, wieder öffnen | ein Projekt öffnen | Projekt, Datei, .3De | `control:OpenProject` | Öffnet ein Projekt: das Fenster der gefundenen Projekte (die neuesten zuerst) oder eine gewählte .3De-Datei. |
| packen, Projekt packen, Projekt archivieren, Projekt zippen | das Projekt packen |  | `concept:pack_project` | Legt das Projekt und alle seine Dateien (Medien, Tiefenkarten, Montage-Renderings, Schriften) in ein Zip, um es zu verschieben oder zu senden. |
| Projektordner, Dateien sammeln, Dateien zusammenführen | der Projektordner |  | `concept:project_folder` | Der Ordner der .3De-Datei. Die Medien liegen am besten darin: 3Denlive schlägt vor, eine importierte Datei dorthin zu kopieren und die äußeren Dateien zu verschieben oder zu kopieren, wenn der Ordner wechselt. |
| importieren, Datei importieren, Datei hinzufügen, Datei laden | eine Datei importieren | Datei, Video, Foto, Ton, Ordner, Festplatte | `action:add_media` | Fügt eine Datei der Festplatte (Video, Foto, Ton, 3D-Szene) der Medienliste hinzu, mit ihrer Stereoanordnung; sie ist noch nicht auf den Zeitleisten. |
| rückgängig, rückgängig machen, letzte Änderung zurücknehmen | die letzte Änderung rückgängig machen | Änderung, letzte, Fehler | `action:undo` | Knopf Rückgängig rechts von Rendern (Strg+Z, Cmd+Z auf macOS): das Projekt wie vor der letzten Änderung; Wiederholen stellt sie wieder her. |
| wiederholen, wiederherstellen | das Rückgängige wiederherstellen |  | `fn:redo` | Knopf Wiederholen (Umschalt+Strg+Z): stellt die zurückgenommene Änderung wieder her. |
| Proxy, Arbeitskopie, Proxy-Clip | eine Arbeitskopie |  | `concept:proxy` | Eine leichtere Kopie eines Videos (Arbeitsauflösung, 15 Bilder pro Sekunde), die 3Denlive selbst im Ordner WorkCache für den Monitor macht; das Rendern liest das Original. |
| Einstellungen, Voreinstellungen, Optionen | die Einstellungen der Anwendung | Anwendung, Sprache, Auflösung, Modell | `concept:settings` | Der Einstellungsknopf der Hauptleiste: Sprache, Arbeits- und Renderauflösung, SDR / HDR, das KI-Modell des Assistenten, die vorbereiteten Bilder. |
| Demo, Demos, Demoprojekt, Beispielprojekt | die Demos |  | `concept:demos` | Der erste Knopf der Hauptleiste zeigt die Demoseite der Website; ihre Projekt-Knöpfe laden ein Demoprojekt herunter und öffnen es. |

## Mediathek und Medien

| Begriffe | Bedeutung | Kontext | Graph | Definition |
|---|---|---|---|---|
| Mediathek, Medienliste, Projektablage, Ablage | die Medienliste |  | `concept:media_list` | Die Liste oben links im Fenster: alle Medien des Projekts (Dateien, Farbclips, Formen, 3D-Modelle, Renderings von Montagen). Ein Medium dort ist nicht in der Montage, solange es keinen Clip auf einer Spur hat. |
| Medium, Medien, Quelle, Rohmaterial, Footage | ein Medium |  | `concept:media` | Ein Ding der Medienliste: ein Video, ein Foto, ein Ton, ein Farbclip, ein Formenclip, ein 3D-Modell, eine 3D-Szene. Seine Clips sind seine Platzierungen auf den Zeitleisten. |
| Video, Film, Videodatei, Aufnahme | ein Video |  | `kind:video` | Eine Videodatei der Medienliste (mp4, mov, mkv, webm...), 2D oder stereo, mit ihrem Ton. |
| Foto, Bild, Standbild, Fotografie | ein Foto |  | `kind:image` | Eine Standbilddatei der Medienliste (jpg, png, webp, heic, avif...), 2D oder stereo (MPO, JPS, nebeneinander, eine Datei pro Auge). |
| Bild | das gezeigte Bild |  | `concept:picture` | Was ein Clip zu einem Zeitpunkt zeigt, oder das ganze Bild der Montage im Monitor; nicht unbedingt ein Foto. |
| Ton, Audio, Musik, Lied, Stimme, Soundtrack, Audiodatei | ein Ton |  | `kind:sound` | Eine Tondatei der Medienliste (wav, mp3, m4a...), auf eine Audiospur gelegt; ein Video trägt auch seinen eigenen Ton. |
| Farbclip, Farbfläche, einfarbiger Hintergrund, Volltonfarbe | ein Farbclip |  | `kind:color background` | Ein in 3Denlive gemachtes Medium (Palettenknopf der Medienliste): eine Farbe, eine Textur aus zwei Farben oder ein wiederholtes Bild, das den Rahmen füllt. |
| Hintergrund, Hintergrundfarbe | ein Hintergrund unter den Bildern | Farbe, schwarz, weiß, blau, rot, grün, hinzufügen | `action:add_background` | Ein Farbclip auf der untersten Videospur V1, unter allen anderen Clips, so lang wie die Montage; eine neue Spur wird darunter hinzugefügt, wenn V1 Clips enthält. |
| 3D-Modell, 3D-Objekt, 3D-Text, 3D-Titel, 3D-Logo | ein 3D-Modell |  | `kind:3D model` | Ein im 3D-Modellierer von 3Denlive gemachtes Medium (Würfelknopf der Medienliste): Formen, extrudierte Texte, Objekte der Bibliothek, mit Texturen; räumlich gesehen, kann es sich drehen. |
| Formen, Zeichnung, Vektorformen, Pfeil, Rechteck, Kreis, Ellipse | ein Formenclip |  | `kind:shapes` | Ein Medium aus Vektorformen und Texten, in 3Denlive gezeichnet (Formenknopf der Medienliste), jede mit einer Tiefe; im Formeneditor oder auf dem Monitor bearbeitet. |
| Miniatur, Vorschaubild, Filmstreifen | ein Vorschaubild |  | `concept:thumbnail` | Das kleine Bild eines Mediums in den Listen, und der Bildstreifen auf den Clips der Zeitleisten. |
| Eigenschaften, Metadaten, Medienpanel, Medium umbenennen | das Panel eines Mediums |  | `concept:media_panel` | Ein Klick auf ein Medium der Liste zeigt sein Panel: Breite, Drehung, Name, seine Clips in den Montagen, die verwendeten Medien, seine Metadaten (EXIF, Codecs). |

## Zeitleisten, Spuren und Clips

| Begriffe | Bedeutung | Kontext | Graph | Definition |
|---|---|---|---|---|
| Zeitleiste, Zeitleisten, Timeline, Zeitachse | die Zeitleisten |  | `concept:timeline` | Der untere Teil des Fensters: die Spuren V1, V2... (Bilder) und A1, A2... (Töne) mit ihren Clips entlang der Zeit; was sie zeigen, ist die Montage. |
| Spur, Ebene, Zeile, Linie | eine Spur der Zeitleisten |  | `concept:line` | Eine Spur der Zeitleisten: V1, V2... tragen Bilder (V1 unten, eine höhere Spur wird über die unteren gezeichnet), A1, A2... tragen Töne. |
| Spur, Tonspur, Audiospur | eine Tonspur einer Datei | Sprache, Datei, Stream, Mehrspur | `concept:audio_stream` | Einer der Tonstreams einer Datei (eine Sprache, eine Spur eines Remixes): mit dem Effekt TrackMixer gewählt, einem Clip einer Datei mit mehreren Streams von selbst hinzugefügt. |
| Videospur, Bildspur | eine Videospur |  | `concept:video_line` | Eine Bildspur V1, V2...: die höheren Spuren werden über die unteren gezeichnet (V1 unten); ein Videoclip dort trägt auch seinen Ton. |
| Audiospur, Tonspur | eine Audiospur |  | `concept:audio_line` | Eine Tonspur A1, A2... unter den Videospuren: nur Tondateien; alle Spuren werden gemischt. |
| Spur hinzufügen, neue Spur, Zeile hinzufügen, weitere Spur | eine Spur hinzufügen |  | `fn:new_line` | Die Knöpfe zum Hinzufügen einer Spur: eine neue Spur direkt über der ausgewählten Spur ihrer Art (sonst oben); die Spuren werden neu benannt. |
| Clip, Einstellung, Ausschnitt | ein Clip |  | `concept:clip` | Eine Platzierung eines Mediums auf einer Spur der Zeitleisten: Anfang, Ende, der gezeigte Teil des Mediums, seine Blenden und Effekte. Ein Medium kann mehrere Clips haben. |
| Szene, Sequenz | eine Szene |  | `concept:scene` | Ein Teil eines Films: ein oder mehrere aufeinanderfolgende Clips. |
| Abspielkopf, Zeitcursor, Positionsmarke, Cursor | der Zeitcursor |  | `concept:time_cursor` | Die rosa Zeitmarke auf dem Lineal der Zeitleisten und des Monitors: das gezeigte Bild, die Zeit eines Schnitts, eines Schlüsselbilds. |
| Lineal, Zeitlineal | das Lineal |  | `concept:ruler` | Die Zeitskala über den Spuren und unter dem Monitor; ein Klick dort versetzt den Zeitcursor. |
| Anfang, Beginn, Startzeit, Start, beginnt bei | der Anfang des Clips auf seiner Spur |  | `control:ClipStartTime` | Feld Start des Clip-Panels: die Zeit, zu der der Clip auf seiner Spur beginnt; eine Änderung verschiebt den Clip, nicht seinen Inhalt. |
| Anfang, Beginn | der Anfang der Montage | Montage, Film, Projekt, Wiedergabe | `concept:montage_start` | Zeit 0 der Montage: der Knopf mit zwei schwarzen Pfeilen links der Uhr setzt den Zeitcursor dorthin. |
| Endzeit, endet bei, Out-Punkt, Endpunkt | das Ende des Clips auf seiner Spur |  | `control:ClipEndTime` | Feld Ende des Clip-Panels: die Zeit, zu der der Clip auf seiner Spur endet; ein früheres Ende kürzt den Clip. |
| Dauer, Länge, dauert | die Dauer des Clips |  | `control:ClipDuration` | Feld Dauer des Clip-Panels: wie lange der Clip auf seiner Spur dauert; sein Ende folgt. |
| Versatz, Verschiebung, In-Punkt, Medienanfang überspringen | der Teil des Mediums, den der Clip zeigt |  | `control:ClipShift` | Feld Versatz des Clip-Panels: wo im Medium der Clip beginnt (übersprungene Sekunden); der Clip bleibt auf seiner Spur und zeigt einen anderen Teil des Mediums. |
| verknüpfte Clips, Zwillingsclips, Gruppe, gruppierte Clips | verknüpfte Clips |  | `concept:linked_clips` | Clips, die sich zusammen bewegen (die zwei Ansichten eines Stereomediums aus zwei Dateien, ein Tiefenkarten-Clip); Trennen im Clip-Panel löst sie. Mehrere mit Umschalt gewählte Clips bewegen sich zusammen. |
| Zone, Zeitbereich, Bereich, ausgewählter Bereich | ein Zeitbereich |  | `concept:time_range` | Ein Teil der Zeit, mit dem Bereichswerkzeug gewählt (Uhrsymbol, oder Umschalt + Ziehen auf dem Lineal): die Wiedergabe endet an seinem Ende, das Rendern kann nur ihn rendern, der Videokameraknopf macht einen Clip daraus. |
| Einrasten, magnetisch, Magnetismus | das Einrasten |  | `concept:snap` | Ein gezogener Clip haftet an den Rändern der anderen Clips und am Zeitcursor, wenn er in ihre Nähe kommt. |
| Spur ausblenden, Spur deaktivieren, Spur sperren | eine Spur deaktivieren |  | `concept:line_active` | Das Kästchen im Kopf einer Spur schaltet ihre Bilder und ihren Ton ab; das Tonsymbol wählt ihren Ton (linkes Video, rechtes Video, stumm). 3Denlive hat keine Spursperre. |
| Lücke, Leerraum, Loch | eine Lücke zwischen Clips |  | `concept:gap` | Eine Zeit ohne Clip auf einer Spur: die Spuren darunter scheinen durch, schwarz wenn keine. Löschen eines Clips lässt eine Lücke; 3Denlive hat kein Ripple-Löschen: die Clips danach wählen (Werkzeug der Zeitleisten) und verschieben. |
| Marker, Markierung, Führungslinie | ein Marker |  | `concept:markers` | 3Denlive hat keine Marker: ein Zeitbereich, die Schlüssel eines Effekts oder der Zeitcursor markieren eine Zeit. |
| duplizieren, Clip kopieren, kopieren und einfügen | einen Clip duplizieren |  | `concept:duplicate` | Knopf Auf die Spur darüber duplizieren im Clip-Panel: derselbe Clip auf der Spur darüber, zur gleichen Zeit (Ton aus); ein Medium kann auch erneut aus der Medienliste auf die Spuren gelegt werden. |

## Schneiden, kürzen, verschieben, löschen

| Begriffe | Bedeutung | Kontext | Graph | Definition |
|---|---|---|---|---|
| schneiden, teilen, trennen, zerschneiden, aufteilen, durchschneiden | einen Clip an einer Zeit teilen |  | `control:CutAtPos` | Knopf An Position schneiden des Clip-Panels (oder das Schneidewerkzeug der Zeitleisten für alle gewählten Clips): der Clip wird am Zeitcursor zu zwei Clips, beide bleiben auf der Spur. |
| kürzen, trimmen, abschneiden, verkürzen, schneiden | einen Clip an einem Ende kürzen | ersten, letzten, Anfang, Ende, kürzer, nur, behalten, begrenzen | `concept:trim > action:clip_time` | Der Clip bleibt ein Clip, kürzer: sein Ende früher (Ende, Dauer), oder sein Anfang später im Medium (Versatz); "die ersten 2 Sekunden abschneiden", "nur 10 Sekunden behalten". |
| Schnitt, harter Schnitt | ein Schnitt zwischen zwei Einstellungen | zwischen, Einstellungen, Übergang, ohne, abrupt | `concept:hard_cut` | Zwei Clips nacheinander ohne Übergang: das Bild wechselt sofort. In 3Denlive: der zweite Clip beginnt, wo der erste endet, ohne Blenden. |
| verschieben, bewegen, versetzen, Clip verschieben | einen Clip in der Zeit oder auf eine andere Spur verschieben |  | `action:move_clip` | Ändert den Platz eines Clips: seinen Anfang auf seiner Spur (Feld Start, oder Ziehen), oder seine Spur (Knöpfe auf die Spur darüber / darunter). Inhalt und Länge bleiben. |
| verschieben, platzieren, positionieren, bewegen | das Bild im Rahmen verschieben | !Ecke, Rahmen, kleiner | `proc:Placer` | Der Effekt Placer: verschiebt und skaliert das Bild eines Clips im Rahmen (Bild im Bild), die Spuren darunter sind darum herum zu sehen. |
| verschieben, bewegen, heranholen | ein 3D-Objekt bewegen | Zuschauer, näher, vorne, Kamera | `concept:move_3d > action:edit_3d` | Ein 3D-Objekt, in seiner Szene durch die Schlüssel seines Effekts 3D-Objekte bewegt (nach vorne / hinten zum Zuschauer, Größe, Drehung), nicht der Platz seines Clips. |
| nach oben, Spur darüber, eine Spur höher | den Clip auf die Spur darüber legen |  | `control:MoveClipUp` | Knopf Auf die Spur darüber im Clip-Panel: der Clip geht auf die Spur darüber, zur gleichen Zeit. |
| nach unten, Spur darunter, eine Spur tiefer | den Clip auf die Spur darunter legen |  | `control:MoveClipDown` | Knopf Auf die Spur darunter im Clip-Panel: der Clip geht auf die Spur darunter, zur gleichen Zeit. |
| löschen, entfernen, herausnehmen, wegnehmen, Clip löschen | einen Clip löschen |  | `action:delete_clip` | Knopf Clip löschen im Clip-Panel (oder Entf auf den Zeitleisten): der Clip verlässt seine Spur, mit seinen verknüpften Clips; sein Medium bleibt in der Medienliste. |
| entfernen, löschen, wegnehmen | einen Effekt entfernen | @effect, Effekt, Filter, Korrektur | `concept:remove_effect` | Der Papierkorb im Titel eines Effekts im Panel der Prozessoren des Clips entfernt ihn; sein Kästchen schaltet ihn nur aus. |
| wegradieren, Objekt entfernen, Person entfernen, wegretuschieren, ausradieren | ein Objekt aus dem Bild entfernen | Objekt, Person, Leute, Auto, Kabel, Schild | `concept:eraser > control:AddAI` | Das Werkzeug Radierer der KI-Generatoren: die Objekte durch Klicks abgrenzen, von SAM 2.1 im Video verfolgt, dann von einem Modell gefüllt (oder transparent gemacht). |
| Ripple-Löschen, Lücke schließen | löschen und die Lücke schließen |  | `concept:ripple` | Nicht in 3Denlive: ein gelöschter Clip lässt eine Lücke. Um sie zu schließen: das Werkzeug, das die Clips nach dem Zeitcursor wählt, dann alle verschieben. |

## Blenden und Übergänge

| Begriffe | Bedeutung | Kontext | Graph | Definition |
|---|---|---|---|---|
| Blende, Abblende, Fade | eine Blende eines Clips |  | `concept:fade > action:fade` | Ein Clip, der allmählich erscheint oder verschwindet: Einblendung am Anfang, Ausblendung am Ende (Felder des Clip-Panels, in Sekunden), Bild und Ton zusammen. |
| Einblenden, Einblendung, Aufblenden, Aufblende, Fade-in, erscheint allmählich | eine Einblendung |  | `control:ClipFadeIn` | Feld Einblenden des Clip-Panels: Sekunden, in denen der Clip an seinem Anfang erscheint, aus dem, was darunter ist (schwarz, wenn nichts). |
| Einblendung, Texteinblendung, Bauchbinde | ein eingeblendeter Text | Text, Titel, Schrift, Name, Untertitel, Schriftzug | `concept:title` | Ein Text über den Bildern: ein Formenclip mit einem Text (Formenknopf der Medienliste) auf einer höheren Spur, oder ein 3D-Text (3D-Modellierer). |
| Ausblenden, Ausblendung, Abblenden, Fade-out, verschwindet allmählich, Schwarzblende | eine Ausblendung |  | `control:ClipFadeOut` | Feld Ausblenden des Clip-Panels: Sekunden, in denen der Clip an seinem Ende verschwindet; ohne etwas darunter, eine Schwarzblende. |
| ausblenden, verbergen | verbergen | Spur, Effekt, Fenster, Linie, Panel | `concept:hide` | Etwas nicht mehr zeigen: eine Spur deaktivieren (ihr Kästchen), einen Effekt ausschalten (sein Kästchen), ein Panel einklappen. |
| Überblendung, überblenden, Kreuzblende, weiche Blende | eine Überblendung zweier Clips |  | `concept:cross_fade > action:fade` | Ein Clip geht in den nächsten über: der nächste, auf einer Spur darüber, beginnt vor dem Ende des anderen (eine Überlappung) mit einer Einblendung so lang wie die Überlappung (der andere kann ausblenden). |
| Überlappung, überlappen, Überschneidung | eine Überlappung zweier Clips |  | `concept:overlap` | Zwei Clips auf zwei Spuren, die eine Weile gleichzeitig laufen: der Anfang des oberen liegt vor dem Ende des unteren; mit einer Einblendung des oberen, eine Überblendung. |
| Übergang, Transition | ein Übergang zwischen zwei Clips |  | `concept:transition > action:fade` | In 3Denlive entstehen Übergänge durch die Blenden überlappender Clips (Überblendung) oder durch den Effekt Transparency und seine Luma-Masken (Wischblenden). |
| Wischblende, Luma-Blende, Deckkraft, Transparenz, transparent | eine Wischblende oder die Deckkraft eines Clips |  | `proc:Transparency` | Der Effekt Transparency: die Deckkraft eines Clips, eine Luma-Maske, die ihn ein- oder auswischt (Ordner lumas), oder ein Masken-Medium (Werkzeug KI-Maske); mit Schlüsseln in der Zeit. |
| Tonblende, Audioblende | eine Blende des Tons |  | `concept:audio_fade > action:fade` | Die Blenden eines Clips wirken auch auf seinen Ton; ein Ton auf einer Audiospur hat seine eigene Ein- / Ausblendung in seinem Clip-Panel. |

## Schlüsselbilder und Animation

| Begriffe | Bedeutung | Kontext | Graph | Definition |
|---|---|---|---|---|
| Schlüsselbild, Schlüsselbilder, Keyframe, Schlüssel | ein Schlüsselbild |  | `control:KeyAdd` | Ein Wert der Einstellungen eines Effekts zu einer Zeit (die K-Zeile jedes Effekts, der Knopf + fügt eines am Zeitcursor hinzu); zwischen zwei Schlüsseln ändern sich die Werte allmählich. |
| Animation, animieren | eine Animation |  | `concept:animation` | Eine Änderung in der Zeit: die Schlüssel eines Effekts (ein Zoom, eine Bewegung, eine Farbe), die Drehung oder Bewegung eines 3D-Objekts über seinen Clip, das Drehen eines 3D-Modells. |
| Interpolation, interpolieren | die Werte zwischen zwei Schlüsseln | Schlüssel, zwischen | `concept:interpolation` | Zwischen zwei Schlüsseln gehen die Werte linear von einem zum anderen; vor dem ersten und nach dem letzten Schlüssel bleiben sie. |
| Ken Burns, Ken-Burns-Effekt, langsamer Zoom, Schwenk über ein Foto | ein langsamer Zoom und Schwenk auf einem Bild |  | `proc:Placer` | Der Effekt Placer mit zwei Schlüsseln: Anfangsgröße und -platz, Endgröße und -platz; das Bild bewegt sich und wächst allmählich dazwischen. |

## Effekte und Komposition

| Begriffe | Bedeutung | Kontext | Graph | Definition |
|---|---|---|---|---|
| Effekt, Filter, Prozessor, Videoeffekt | ein Effekt eines Clips |  | `concept:effect > action:processor` | Ein einem Clip hinzugefügter Prozessor (das + über den Prozessoren des Clips): Farben, Bild, Komposition, Stereo, Ton; er wirkt nur auf diesen Clip, mit seinen Einstellungen und Schlüsseln. |
| Effektstapel, Effekte des Clips, Prozessoren des Clips | die Effekte eines Clips |  | `concept:effect_stack` | Das rechte Panel zeigt die Prozessoren des gewählten Clips in ihrer Reihenfolge: jeder arbeitet auf dem Bild, das ihm der darüber gibt. |
| Komposition, Compositing, Überlagerung, überlagern, übereinanderlegen | Bilder über andere legen |  | `concept:composition` | Ein Clip auf einer höheren Spur wird über die unteren gezeichnet; Placer macht ihn kleiner, Transparency oder Chromakey lassen die unteren Spuren durchscheinen. |
| Bild im Bild, PiP, skalieren, verkleinern, Größe ändern | ein kleineres Bild im Rahmen |  | `proc:Placer` | Der Effekt Placer: Größe und Platz des Bildes eines Clips im Rahmen, mit Schlüsseln; die Spuren darunter sind darum herum zu sehen. |
| Zoom, zoomen, hineinzoomen, Bild vergrößern | das Bild eines Clips vergrößern |  | `proc:Placer` | Placer mit einer Größe über 100 %: das Bild des Clips größer, seine Ränder außerhalb des Rahmens; mit Schlüsseln, ein Zoom in der Zeit. |
| Zoom, zoomen | der Zoom des Monitors | Monitor, Vorschau, Anzeige, einpassen | `concept:monitor_zoom` | Die Zoomknöpfe rechts vom Player ändern nur, wie der Monitor die Montage zeigt, nicht die Montage. |
| Zoom, zoomen, vergrößern | ein 3D-Objekt heranholen | 3D, Logo, Objekt, Modell, Kamera | `concept:zoom_3d > action:edit_3d` | Ein 3D-Objekt herangeholt (vorwärts seines Effekts 3D-Objekte) oder vergrößert (sein Maßstab), mit Schlüsseln über seinen Clip. |
| zuschneiden, beschneiden, Ränder abschneiden, Bild drehen, begradigen, Horizont ausrichten, neigen | das Bild zuschneiden oder begradigen |  | `proc:Cropper` | Der Effekt Cropper: schneidet die Ränder des Bildes ab (links, rechts, oben, unten), dreht es um einen beliebigen Winkel, schert es. |
| Video drehen, Foto drehen, hochkant, auf dem Kopf, seitlich | ein Medium um 90 Grad drehen |  | `concept:rotate_media` | Die Drehung eines Mediums (sein Panel in der Medienliste, um 90 Grad) für ein seitlich gefilmtes Foto oder Video; seine Clips folgen. Ein anderer Winkel: Cropper. |
| Greenscreen, Bluescreen, Chroma-Key, Chromakey, Farbstanze, freistellen | einen grünen Hintergrund entfernen |  | `proc:Chromakey` | Der Effekt Chromakey: die Pixel einer Farbe (grün, blau) werden transparent, die Spuren darunter scheinen durch; Despill entfernt dann den Grünstich der Ränder. |
| grüner Hintergrund, blauer Hintergrund | einen grünen Hintergrund entfernen | !entfernen, freistellen, transparent, gefilmt, ausstanzen | `proc:Chromakey` | Der Effekt Chromakey: die Pixel der Hintergrundfarbe werden transparent, die Spuren darunter scheinen durch. |
| eingelassen, eingelegt, Intarsie | ein in ein anderes eingelassenes 3D-Objekt | Brett, Holz, 3D, Metall, Stein, Marmor, Sockel | `concept:inlay_3d` | In einem 3D-Modell ein in ein anderes versenktes Objekt (ein Text in einem Brett): ihre Positionen und Dicken im 3D-Modellierer. |
| Despill, grüner Farbsaum, Grünstich der Ränder | den Grünstich nach einem Chroma-Key entfernen |  | `concept:despill > action:processor` | Der Effekt Despill, nach Chromakey: entfernt das grüne (oder blaue) Licht, das der Hintergrund auf den Rändern des Motivs hinterlassen hat. |
| Maske, Matte, Rotoskopie, freistellen, Objekt ausschneiden, Motiv isolieren | eine Maske von Objekten |  | `concept:mask > control:AddAI` | Das Werkzeug Maske der KI-Generatoren: Objekte durch Klicks abgegrenzt und von SAM 2.1 verfolgt, zu einem Maskenvideo gemacht; vom Effekt Transparency eines Clips genutzt. |
| Rahmen, Rand, Bilderrahmen, Zierrahmen | ein Zierrahmen um das Bild | um, herum, Rand, dekorativ | `proc:Framing` | Der Effekt Framing: ein Rahmen (ein Bild des Ordners frames), über die Ränder des Clips gezeichnet. |
| Rahmen, Bildrahmen, aus dem Bild, im Bild | der Rahmen des Ausgabebildes | aus, außerhalb, Rand, Ränder | `concept:output_frame` | Das Rechteck des Bildes, das die Montage macht: was hinausgeht, ist nicht zu sehen; ein Objekt vor dem Bildschirm, vom Rand abgeschnitten, stört in 3D. |
| verpixeln, pixeln, Mosaik, Gesicht unkenntlich machen, Gesicht verbergen, zensieren, anonymisieren, Kennzeichen verpixeln | ein Gesicht oder ein Kennzeichen verbergen |  | `proc:Pixelize` | Der Effekt Pixelize: große Farbblöcke über einer Zone des Bildes (ein Gesicht, ein Kennzeichen), mit Schlüsseln, um ihr zu folgen. |
| entrauschen, glätten, Glättung, weichzeichnen, Rauschen reduzieren, Haut glätten, Unschärfe, unscharf machen | das Bild glätten, weniger Rauschen |  | `proc:Smoothing` | Der Effekt Smoothing: glättet flache Zonen und Haut, entfernt Rauschen, erhält die Kanten (geführter Filter). |
| Unschärfe, unscharf machen | ein Gesicht unkenntlich machen | Gesicht, Kennzeichen, verbergen, anonym | `proc:Pixelize` | Der Effekt Pixelize über der zu verbergenden Zone, mit Schlüsseln, um ihr zu folgen. |
| schärfen, Schärfe, schärfer, unscharf, verschwommen, mehr Details | das Bild schärfer machen |  | `proc:Sharpen` | Der Effekt Sharpen: schärfere Details (Unscharfmaskierung); für ein leicht unscharfes Bild. |
| Korn, Filmkorn, Körnung, Korn hinzufügen, Filmlook | Filmkorn hinzufügen |  | `proc:Grain` | Der Effekt Grain: fügt ein bewegtes Korn wie beim Film hinzu. |
| Korn, Körnung | weniger Korn, weniger Rauschen | weniger, entfernen, reduzieren, ohne, zu | `proc:Smoothing` | Der Effekt Smoothing entfernt Rauschen und Korn eines Bildes. |
| Vignette, Vignettierung, dunkle Ecken, Ränder abdunkeln | die Ränder des Bildes abdunkeln |  | `proc:Vignette` | Der Effekt Vignette: die Ecken und Ränder des Bildes dunkler. |
| Objektivverzeichnung, Objektivkorrektur, Fischauge, tonnenförmige Verzeichnung, GoPro-Verzerrung | die Verzeichnung eines Objektivs korrigieren |  | `concept:lens_correction > action:processor` | Der Effekt LensCorrection: begradigt die gekrümmten Linien eines Weitwinkelobjektivs (Fischauge, Actioncams). |
| Skript, BeanShell | ein Skript-Effekt |  | `concept:scripter` | Der Effekt Scripter führt ein BeanShell-Skript des Benutzers auf den Bildern eines Clips aus. |

## Farben und Licht

| Begriffe | Bedeutung | Kontext | Graph | Definition |
|---|---|---|---|---|
| Farbkorrektur, Color Grading, Farbabstimmung, Farben korrigieren | die Farbkorrektur |  | `concept:color_correction > action:processor` | Farben und Licht eines Clips mit seinen Effekten ändern: BrightnessContrast, HueSaturation, ColorTemperature, ColorBalance, Vibrance, Curves. |
| Helligkeit, Belichtung, Licht | die Helligkeit |  | `setting:Brightness` | Einstellung Brightness des Effekts BrightnessContrast: 0 unverändert, darüber heller, darunter dunkler. |
| Licht, Beleuchtung, Lampe | das Licht einer 3D-Szene | 3D, Objekt, Modell, Lampe, Szene, Schatten | `concept:lamp` | Die Lampe eines 3D-Modells (Abschnitt Lampe des Modellierers und der Schlüssel seiner Clips): an die Kamera gebunden oder in der Szene platziert. |
| heller, aufhellen, mehr Licht | heller |  | `setting:Brightness+` | BrightnessContrast, Brightness über 0: das Bild heller. |
| dunkler, abdunkeln, weniger Licht, zu hell | dunkler |  | `setting:Brightness-` | BrightnessContrast, Brightness unter 0: das Bild dunkler. |
| hell, helles, heller, blass | eine helle Farbe eines Materials | !Holz, Farbe, Brett, Textur, Material, grau, blau, grün, Eiche | `concept:light_color` | Ein heller Ton einer Farbe oder eines Materials (helles Holz, hellblau): die Textur oder Farbe eines Objekts, nicht die Helligkeit des Bildes. |
| dunkel, dunkles, dunkler | eine dunkle Farbe eines Materials | !Holz, Farbe, Brett, Textur, Material, grau, blau, grün, Nussbaum | `concept:dark_color` | Ein dunkler Ton einer Farbe oder eines Materials (dunkles Holz, dunkelblau): die Textur oder Farbe eines Objekts. |
| Kontrast | der Kontrast |  | `setting:Contrast` | Einstellung Contrast des Effekts BrightnessContrast: mehr Kontrast = dunklere Schatten und hellere Lichter. |
| mehr Kontrast, kontrastreicher, knackiger | mehr Kontrast |  | `setting:Contrast+` | BrightnessContrast, Contrast über 1. |
| weniger Kontrast, flacher, kontrastärmer | weniger Kontrast |  | `setting:Contrast-` | BrightnessContrast, Contrast unter 1. |
| Gamma, Helligkeit der Mitteltöne | das Gamma |  | `proc:BrightnessContrast` | Einstellung Gamma des Effekts BrightnessContrast: hellt die Mitteltöne auf oder dunkelt sie ab, Schwarz und Weiß bleiben. |
| Sättigung, Farbintensität | die Sättigung |  | `setting:Saturation` | Einstellung Saturation des Effekts HueSaturation: die Stärke der Farben; 0 = schwarzweiß. |
| gesättigter, farbiger, kräftigere Farben, lebhaftere Farben | gesättigter |  | `setting:Saturation+` | HueSaturation, Saturation über 1: kräftigere Farben. |
| weniger gesättigt, entsättigen, blasser, matter, ausgewaschen | weniger gesättigt |  | `setting:Saturation-` | HueSaturation, Saturation unter 1: blassere Farben. |
| schwarzweiß, schwarz-weiß, Schwarzweiß, monochrom, Graustufen, ohne Farbe | schwarzweiß |  | `setting:Saturation0` | HueSaturation, Saturation 0: das Bild in Grautönen. |
| Farbton, Farben verschieben, Farben ändern, nur eine Farbe | der Farbton |  | `proc:HueSaturation` | Der Effekt HueSaturation: dreht die Farbtöne (Hue), Sättigung und Helligkeit, aller Farben oder eines Farbbereichs. |
| Weißabgleich, Farbtemperatur, Temperatur | der Weißabgleich |  | `proc:ColorTemperature` | Der Effekt ColorTemperature: Temperature in Kelvin, 6500 unverändert, darunter kühler (blauer), darüber wärmer (oranger). |
| wärmer, warm, oranger, gelber, golden | wärmere Farben |  | `setting:ColorTemperature_kelvin+` | ColorTemperature, Temperature über 6500 K: oranger. |
| kühler, kälter, kalt, blauer, bläulich, eisig | kühlere Farben |  | `setting:ColorTemperature_kelvin-` | ColorTemperature, Temperature unter 6500 K: blauer. |
| Farbbalance, Farbstich, Tönung, Schatten, Mitteltöne, Lichter, Grünstich, Magentastich | die Farben der Schatten, Mitteltöne und Lichter |  | `proc:ColorBalance` | Der Effekt ColorBalance: verschiebt die Farben der Schatten, Mitteltöne und Lichter getrennt (ein Farbstich entfernt, ein Look). |
| Dynamik, Vibrance, lebendigere Farben, mehr Leben | die Dynamik |  | `proc:Vibrance` | Der Effekt Vibrance: verstärkt die matten Farben mehr als die kräftigen, die Hauttöne bleiben. |
| Kurven, Gradationskurve, Look, Voreinstellung, Vintage, Retro, alter Film, Negativ, Crossentwicklung | Gradationskurven und Looks |  | `proc:Curves` | Der Effekt Curves: Voreinstellungen (Vintage, Negativ, Crossentwicklung, stärkerer Kontrast...) oder 3 Punkte einer Kurve. 3Denlive liest keine LUT-Datei. |
| Histogramm, Waveform, Wellenform, Vektorskop, RGB-Parade, Pegelanzeige, Spektrum | eine Analyse des Bildes oder des Tons |  | `concept:scopes > action:processor` | Die Effekte des Ordners Monitor: sie ändern nichts, sie zeigen eine Analyse des Bildes (Histogram, Waveform, Vectorscope, HdrCurve) oder des Tons (AudioMeter, Spectrum) an ihrem Platz unter den Effekten des Clips. |
| kolorieren, Kolorierung, Schwarzweißfoto einfärben, altes Foto kolorieren | ein Schwarzweißfoto kolorieren |  | `concept:colorize > control:AddAI` | Das Werkzeug Kolorierung der KI-Generatoren (DDColor): gibt einem Schwarzweißfoto Farben, sein Licht bleibt. |

## Ton

| Begriffe | Bedeutung | Kontext | Graph | Definition |
|---|---|---|---|---|
| Lautstärke, Pegel, Tonpegel, Gain | die Lautstärke |  | `setting:Gain` | Einstellung Gain des Effekts Volume: 100 % unverändert, darüber lauter, 0 stumm. |
| lauter, Lautstärke erhöhen, aufdrehen, Ton lauter | lauter |  | `setting:Gain+` | Volume, Gain über 100 %. |
| leiser, Lautstärke verringern, Ton leiser, runterdrehen | leiser |  | `setting:Gain-` | Volume, Gain unter 100 %. |
| stumm, stummschalten, ohne Ton, Ton aus, Ton entfernen | stummschalten |  | `setting:Gain0` | Volume, Gain 0 (oder das Tonkästchen des Clip-Panels): der Clip ohne Ton, sein Bild bleibt. |
| Balance, Panorama, Panning, links und rechts | die Balance links / rechts |  | `proc:Volume` | Einstellung Balance des Effekts Volume: der Ton mehr links oder rechts. |
| normalisieren, Normalisierung, Lautheit, Loudness, LUFS, gleicher Pegel | die Lautheit normalisieren |  | `proc:Loudness` | Der Effekt Loudness: misst die Lautheit des Clips (EBU R128) und bringt sie auf einen Zielpegel, damit die Clips gleich klingen. |
| Equalizer, EQ, Bass, Bässe, Höhen, Mitten, mehr Bass | der Equalizer |  | `proc:Equalizer` | Der Effekt Equalizer: mehr oder weniger Bässe, Mitten und Höhen. |
| De-Esser, Zischlaute, scharfe S-Laute | die S-Laute der Stimmen mildern |  | `concept:deesser > action:processor` | Der Effekt DeEsser: mildert die zischenden S- und Sch-Laute einer Stimme. |
| Mehrspur, Tonspuren der Datei, Audiosprache, Sprachspur | die Tonspuren einer Datei |  | `concept:track_mixer > action:processor` | Der Effekt TrackMixer: ein Regler pro Tonspur der Datei (Sprachen, Spuren eines Remixes), 0 bis 400 %. |
| Spuren trennen, Stem-Trennung, Stems, Stimme isolieren, Gesang entfernen, Karaoke, Remix, instrumental | Instrumente und Stimme trennen |  | `concept:remix > control:AddAI` | Das Werkzeug Remix der KI-Generatoren (Demucs): trennt Schlagzeug, Bass, Stimme und den Rest eines Tons in Spuren, angehört und als Mehrspurdatei gespeichert. |
| Synchronisation, synchronisieren, übersetzte Stimme, Voice-over in einer anderen Sprache | eine in eine andere Sprache übersetzte Stimme |  | `concept:dubbing > control:AddAI` | Das Werkzeug Synchronisation der KI-Generatoren: erkennt die Sprache, übersetzt sie, spricht sie mit einer Stimme (nativ, oder die Stimme jedes Sprechers), als Ton für eine Audiospur. |
| Musik generieren, KI-Musik, Musik komponieren, Hintergrundmusik | eine Musik generieren |  | `concept:music_ai > control:AddAI` | Das Werkzeug Musik der KI-Generatoren (MusicGen): eine Musik aus einer Beschreibung, einige Sekunden, dann verlängert. |
| Soundeffekt, Soundeffekte, Geräusch, Geräusche, Foley | ein Soundeffekt |  | `concept:sfx_ai > control:AddAI` | Das Werkzeug Soundeffekte der KI-Generatoren (Woosh): ein Ton (ein Aufprall, ein Tier, eine Maschine, eine Atmosphäre) aus einer Beschreibung und einer Dauer. |
| Wellenform, Schallwelle | die Wellenform eines Tons | Clip, Ton, Audio, Spur | `concept:waveform` | Die Zeichnung des Tons unter dem Bildstreifen eines Clips und auf den Clips der Audiospuren. |

## Geschwindigkeit und Zeit

| Begriffe | Bedeutung | Kontext | Graph | Definition |
|---|---|---|---|---|
| Geschwindigkeit, Abspielgeschwindigkeit, Tempo des Clips | die Geschwindigkeit eines Clips |  | `proc:Speed` | Der Effekt Speed: 10 bis 800 %, mit Schlüsseln (eine Geschwindigkeitsrampe); der Clip wird länger, wenn er langsamer wird, sein Ton folgt (oder behält seine Tonhöhe). |
| Zeitlupe, verlangsamt, verlangsamen | die Zeitlupe |  | `unit:slow motion` | Speed unter 100 % (50 % standardmäßig): der Clip langsamer und länger. |
| Zeitraffer, beschleunigen, schneller abspielen, Hyperlapse | der Zeitraffer |  | `unit:faster` | Speed über 100 %: der Clip schneller und kürzer. |
| beschleunigen, schneller | ein 3D-Objekt, das sich schneller dreht | 3D, Logo, Objekt, Drehung, dreht, Modell | `concept:spin_faster > action:edit_3d` | Das Drehen eines 3D-Modells (Grad pro Sekunde seines Modellierers) oder die Drehung seines Clips schneller gemacht. |
| Geschwindigkeitsrampe, Zeitverzerrung, variable Geschwindigkeit, Time Remapping | eine Geschwindigkeit, die sich im Clip ändert |  | `concept:speed_ramp > proc:Speed` | Der Effekt Speed mit mehreren Schlüsseln: die Geschwindigkeit geht im Clip von einem Wert zum anderen. |
| Tonhöhe beibehalten, Mickymausstimme, Tonhöhe | die Tonhöhe beibehalten |  | `concept:keep_pitch > proc:Speed` | Option Tonhöhe beibehalten des Effekts Speed: die Stimme behält ihre Höhe, wenn der Clip schneller oder langsamer läuft. |
| rückwärts, rückwärts abspielen, umkehren | einen Clip rückwärts abspielen |  | `concept:reverse` | Nicht in 3Denlive: ein Clip läuft immer vorwärts. Ein umgekehrtes Video muss vor dem Import gemacht werden. |
| Standbild, Freeze Frame, Bild einfrieren, eingefrorenes Bild | ein eingefrorenes Bild |  | `concept:freeze_frame` | Keine eigene Funktion: der Kameraknopf des Monitors fügt das Bild am Zeitcursor als Foto zur Medienliste hinzu, dann auf eine Spur legen, so lange wie gewünscht. |
| Timecode, Uhr, Zeitcode | die Uhr der Zeit |  | `concept:timecode` | Die Uhr des Players: Stunden:Minuten:Sekunden:Hundertstel des Zeitcursors, eingeben, um zu einer Zeit zu gehen. |
| Bildrate, fps, Bilder pro Sekunde, Bildfrequenz | die Bildrate |  | `concept:frame_rate` | Bilder pro Sekunde eines Videos (24, 25, 30, 60); das Rendern hat seine eigene; die Arbeitskopien des Monitors haben 15. |
| Einzelbild, Frame, Bild | ein Bild eines Videos | nächstes, vorheriges, pro, Sekunde, erstes, letztes | `concept:frame` | Ein Bild eines Videos: ein Video zeigt 24, 25, 30... Bilder pro Sekunde. Die Pfeile des Players gehen ein Bild weiter. |

## Texte, Titel und Untertitel

| Begriffe | Bedeutung | Kontext | Graph | Definition |
|---|---|---|---|---|
| Titel, Text, Texttafel, Zwischentitel, Schrift im Bild | ein Text über den Bildern |  | `concept:title` | Ein Text über den Bildern: ein Formenclip mit einem Text (Formenknopf der Medienliste) auf einer höheren Spur, mit seiner Tiefe; oder ein 3D-Text (3D-Modellierer). |
| Titel, Name der Spur | der Name einer Spur | Spur, V1, V2, A1, umbenennen | `concept:line_name` | Der Titel einer Spur der Zeitleisten (ihr Kopf): leer = ihr Name nach Position, V1, A1... |
| Untertitel, Untertitelung, SRT, VTT, Untertiteldatei | Untertitel |  | `proc:Subtitles` | Der Effekt Subtitles: die Texte einer .srt- / .vtt-Datei zu ihren Zeiten über dem Clip gezeigt, ihr Stil wie ein Text bearbeitet. |
| transkribieren, Transkription, automatische Untertitel, Spracherkennung, Untertitel generieren, Untertitel übersetzen | Untertitel aus der Sprache |  | `concept:transcription > control:AddAI` | Das Werkzeug Untertitel der KI-Generatoren: erkennt die Sprache eines Videos oder Tons und schreibt .srt-Dateien, in ihrer Sprache und in andere übersetzt. |
| Schriftart, Schrift, Typografie, Font | die Schriftart eines Textes |  | `concept:font` | Die Schriftart eines Textes eines Formenclips, von Untertiteln oder eines 3D-Textes; die verwendeten Schriften gehen mit dem Projekt (Ordner Fonts). |
| zeichnen, Zeichenwerkzeuge, Formeneditor, beschriften, Pfeil auf dem Bild | Formen über das Bild zeichnen |  | `concept:shapes_editor` | Der Formeneditor (ein Formenclip, oder auf dem Monitor, wenn sein Clip gewählt ist): Rechtecke, Ellipsen, Pfeile, Texte, jede mit ihrer Tiefe, mit Schlüsseln in der Zeit. |

## Stereoskopie (3D-Raumbild)

| Begriffe | Bedeutung | Kontext | Graph | Definition |
|---|---|---|---|---|
| Stereoskopie, stereoskopisch, Stereo-3D, Stereo | die Stereoskopie |  | `concept:stereoscopy` | Zwei Ansichten, eine pro Auge, von zwei leicht entfernten Orten aufgenommen: das Gehirn sieht die Tiefe. 3Denlive schneidet solche Paare und macht sie aus 2D. |
| Parallaxe, Disparität, horizontaler Versatz der Ansichten | die Parallaxe |  | `concept:parallax > proc:StereoAligner` | Der horizontale Abstand zwischen der Lage eines Punktes in der linken und der rechten Ansicht: null auf der Bildschirmebene, in eine Richtung davor, in die andere dahinter. |
| Bildschirmebene, Scheinfenster, Konvergenz, Nullparallaxe, Stereofenster | die Bildschirmebene |  | `proc:StereoAligner` | Die Tiefe, die auf dem Bildschirm selbst gesehen wird: StereoAligner verschiebt sie (Einstellung P); was näher ist, kommt aus dem Bildschirm, was weiter ist, geht dahinter. |
| vor dem Bildschirm, hinter dem Bildschirm, aus dem Bildschirm, herausragen, in den Bildschirm | vor oder hinter dem Bildschirm |  | `proc:StereoAligner` | Wo ein Bild in der Tiefe gesehen wird: StereoAligner verschiebt das ganze Bild vor oder hinter die Bildschirmebene. |
| aus dem Bildschirm, herausragen | ein 3D-Objekt, das aus dem Bildschirm kommt | 3D, Logo, Objekt, Modell, Titel | `concept:move_3d > action:edit_3d` | Ein 3D-Objekt nach vorne geholt (vorwärts seines Effekts 3D-Objekte): es kommt aus dem Bildschirm zum Zuschauer. |
| nach vorne, nach vorn, zum Zuschauer, auf den Zuschauer zu, kommt näher | ein 3D-Objekt, das zum Zuschauer kommt | !3D, Logo, Objekt, Modell, Titel, Statue, Drehung | `concept:forward_3d > action:edit_3d` | Ein 3D-Objekt während seines Clips zum Zuschauer geholt (vorwärts seines Effekts 3D-Objekte, mit Schlüsseln), auf Wunsch wieder an seinen Platz; auf Wunsch ohne die Bildränder zu berühren. |
| Ansichten ausrichten, Ausrichtung, Höhenfehler, vertikaler Versatz, Drehung zwischen den Ansichten, automatisch ausrichten | die zwei Ansichten ausrichten |  | `concept:alignment > proc:StereoAligner` | StereoAligner auf jedem Clip: entfernt den vertikalen Versatz, die Drehung und den Größenunterschied zwischen linker und rechter Ansicht (Knopf automatische Ausrichtung). |
| nebeneinander, Side-by-Side, SBS, parallel, Parallelblick, Half SBS, Full SBS | Ansichten nebeneinander |  | `value:Layout.parallel` | Eine Stereodatei mit der linken Ansicht in der linken Hälfte und der rechten in der rechten (parallel); Half SBS = jede Ansicht auf halbe Breite gestaucht. |
| Kreuzblick, gekreuzte Ansichten, Kreuzblickverfahren | gekreuzte Ansichten |  | `value:Layout.crossed` | Eine Stereodatei nebeneinander mit der rechten Ansicht links (mit gekreuzten Augen zu sehen). |
| Anaglyphe, Anaglyph, Rot-Cyan, rot cyan, Rot-Cyan-Brille, 3D-Brille | ein Anaglyph |  | `value:Layout.anaglyph` | Ein Bild, bei dem jede Ansicht nur einige Farben behält (rot für das linke Auge, cyan für das rechte), mit farbiger Brille gesehen; so importiert, oder vom Monitor und vom Rendern gemacht (Modi RC, Dubois...). |
| Anzeigemodus, Ansichtsmodus, als Anaglyphe ansehen, Zeilenverschachtelung, 3D-TV-Modus | wie der Monitor die 3D zeigt |  | `concept:display_mode` | Der Modus des Monitors und des Vollbildplayers: Anaglyphe (RC, Dubois...), nebeneinander, verschachtelte Zeilen oder Spalten, ein Auge; das Rendern wählt seine Formate getrennt. |
| eine Datei pro Auge, zwei Dateien, linke und rechte Datei | eine Datei pro Auge |  | `value:Layout.left_right` | Ein Stereomedium aus zwei Dateien, die linke Ansicht in der einen, die rechte in der anderen. |
| übereinander, Over-Under, Top-Bottom, oben-unten | Ansichten übereinander |  | `concept:over_under` | Eine Stereodatei mit einer Ansicht über der anderen: keine Importanordnung von 3Denlive (nebeneinander, gekreuzt, eine Datei pro Auge, Anaglyphe, MPO, JPS). |
| MPO, JPS, Stereofoto, 3D-Foto | eine Stereofoto-Datei |  | `concept:stereo_photo` | MPO (zwei Bilder in einer Datei, von 3D-Kameras) und JPS (ein JPEG aus zwei Ansichten): mit ihrer eigenen Anordnung importiert. |
| linkes Auge, rechtes Auge, linke Ansicht, rechte Ansicht, beide Ansichten, Ansichten | die Ansichten der Augen |  | `concept:views` | Die zwei Bilder eines Stereobildes; 2D-Quellen haben eine Ansicht, die Umwandlung in 3D macht die andere. |
| Stereobasis, Augenabstand, Kameraabstand, Basisbreite | der Abstand der zwei Augen |  | `concept:stereo_base` | Der Abstand der zwei Kameras eines Stereopaares: größer = mehr Tiefe. 3D-Modelle: ihre Tiefeneinstellung; 3D-Szenen: der Regler B. |
| Tiefe, mehr Tiefe, weniger Tiefe, stärkeres 3D, mehr 3D, flacheres 3D | die Stärke der Tiefe |  | `concept:depth_amount` | Wie stark die Tiefe ist: ein 2D-Bild durch Depthmap umgewandelt (seine Einstellung D), ein Stereopaar durch DepthmapStereo, ein 3D-Modell durch seine Tiefeneinstellung. |
| Geisterbilder, Ghosting, Übersprechen, Doppelbilder | die Geisterbilder eines Anaglyphen |  | `concept:ghosting > action:processor` | Jedes Auge sieht durch die Brille etwas von der anderen Ansicht: der Effekt ColorAdapter verringert es für die Anaglyphen. |
| Scheinfensterverletzung, Randverletzung, schwebendes Fenster, vom Rand abgeschnitten | ein Objekt vor dem Bildschirm, vom Rand abgeschnitten |  | `concept:window_violation` | Ein Objekt vor dem Bildschirm, vom Bildrand abgeschnitten, stört die Augen: die Bildschirmebene nach vorne verschieben (StereoAligner), damit es an den Rändern dahinter liegt. |
| Augenbelastung, Sehkomfort, Kopfschmerzen, Tiefenbudget, zu viel 3D | der Komfort der 3D |  | `concept:comfort` | Zu viel Parallaxe, ein vertikaler Versatz der Ansichten oder vom Rand abgeschnittene Objekte ermüden die Augen: weniger Tiefe, ausgerichtete Ansichten, die Bildschirmebene verschoben. |

## Tiefe und Umwandlung in 3D

| Begriffe | Bedeutung | Kontext | Graph | Definition |
|---|---|---|---|---|
| in 3D umwandeln, 2D zu 3D, 2D-3D-Konvertierung, räumlich machen, Tiefe geben, Raumbild | ein 2D-Bild in 3D umwandeln |  | `proc:Depthmap` | Der Effekt Depthmap: eine Tiefenkarte des 2D-Clips (von Depth Anything V2 berechnet) verschiebt seine Pixel, um die zweite Ansicht zu machen; D = die Stärke der Tiefe. |
| 3D machen | ein 2D-Bild in 3D umwandeln | !Foto, Video, Bild, 2D, Film, flach | `proc:Depthmap` | Ein 2D-Foto oder -Video 3D machen ist der Effekt Depthmap (ein 3D-Objekt oder -Text wird im 3D-Modellierer gemacht). |
| Tiefenkarte, Tiefenbild, Z-Karte | eine Tiefenkarte |  | `concept:depth_map > proc:Depthmap` | Ein graues Bild, in dem Weiß nah und Schwarz fern ist, eines pro Ansicht; von Depth Anything V2 neben der Mediendatei berechnet (_3eDepthMap), oder ein Medium des Benutzers. |
| Tiefe eines Stereovideos ändern, 3D eines Stereopaares anpassen, mehr Tiefe für ein 3D-Video | die Tiefe eines Stereopaares ändern |  | `concept:depth_stereo > action:processor` | Der Effekt DepthmapStereo: aus den Tiefenkarten beider Ansichten macht er ein Stereopaar mit mehr oder weniger Tiefe neu; färbt auch einen Anaglyphen neu ein. |
| neu einfärben, Anaglyphe neu einfärben, Farben eines Anaglyphen | die Farben eines Anaglyphen zurückgeben |  | `concept:recolorize > action:processor` | Option Neu einfärben von DepthmapStereo: jede Ansicht eines importierten Anaglyphen erhält die fehlenden Farben aus der anderen Ansicht. |
| Löcher, Verdeckung, Lochfüllung, Löcher füllen, Inpainting, gestreckte Ränder | die Löcher einer 3D-Umwandlung | 3D, Umwandlung, Tiefe, Ränder, Objekt, KI, Interpolation | `concept:hole_filling > action:processor` | Die Teile hinter nahen Objekten, die die zweite Ansicht zeigen muss, die die Quelle aber nie sah: durch Interpolation gefüllt, oder durch ein KI-Modell (Knopf Lochfüllung von Depthmap / DepthmapStereo). |
| 3D-Szene, Punktwolke, Gaussian Splatting, Gauß-Splats, Kamera im Foto bewegen, neuer Blickwinkel | eine aus einem Foto gemachte 3D-Szene |  | `concept:scene3d > action:processor` | Das Werkzeug 3D-Szene der KI-Generatoren (Flash3D, Depth Pro, Tiefenkarte) und der Effekt Scene3D: ein Foto oder Video in eine Szene verwandelt, gesehen von einer beweglichen Stereokamera. |

## 3D-Modelle

| Begriffe | Bedeutung | Kontext | Graph | Definition |
|---|---|---|---|---|
| 3D-Objekt erstellen, 3D-Modell machen, modellieren | ein 3D-Modell erstellen |  | `fn:new_3d_model` | Der Würfelknopf der Medienliste öffnet den 3D-Modellierer: Formen (Würfel, Kugel, Zylinder, Kegel, Torus, Pyramide, Ebene, Rohr), extrudierte Texte, Objekte der Bibliothek, Texturen; Speichern fügt das Modell der Medienliste hinzu. |
| 3D-Modellierer, Modellierer, 3D-Modell bearbeiten, Modellierer öffnen | der 3D-Modellierer |  | `fn:Media.edit_in_modeler` | Das Fenster der 3D-Modelle: Objektbaum, Position / Drehung / Maßstab, Text, Textur, Gruppe, Kamera, Lampe, Drehen; der Stift eines 3D-Modells in der Medienliste öffnet es wieder. |
| Extrusion, extrudieren, Dicke des Textes, dicker Text | die Dicke eines 3D-Textes |  | `concept:extrusion` | Ein 3D-Text sind seine in die Tiefe gezogenen Buchstaben: seine Dicke im Modellierer (eine Textzeile ist 1 hoch). |
| Textur, Material, Oberfläche, Finish | die Textur eines 3D-Objekts |  | `concept:texture` | Das Aussehen der Oberfläche eines 3D-Objekts: eine Farbe, eine Textur der Bibliothek (Hölzer, Metalle, Steine...), ein Bild oder ein Video; pro Objekt oder pro Fläche (Textur... des Modellierers). |
| Textur | die Textur eines Farbclips | Hintergrund, Farbclip, Kacheln, Muster | `concept:texture_background` | Ein Farbclip kann eine wiederholte Textur der Bibliothek (Kacheln) oder ein Bild der Festplatte sein. |
| Drehteller, ständig drehen, sich dauernd drehen, endlos drehen, Dauerrotation | ein 3D-Modell, das sich ständig dreht |  | `fn:Media.spin` | Das Drehen eines 3D-Modells (Grad pro Sekunde, in seinem Modellierer): es dreht sich um seine senkrechte Achse, solange seine Clips dauern. |
| 3D-Kamera, Kamera des Modells, Blickwinkel, Standpunkt, Orbit | die Kamera eines 3D-Modells |  | `concept:camera_3d` | Die Ansicht eines 3D-Modells (Ziel, Winkel, Abstand) in seinem Modellierer, und pro Schlüssel im Effekt 3D-Objekte seiner Clips: frei, oder auf einer Achse. |
| Bibliothek der 3D-Objekte, fertige 3D-Objekte, Objektkatalog | die Bibliothek der 3D-Objekte |  | `concept:object_library` | Im Modellierer, Form hinzufügen > Objekte: 542 fertige Objekte (Möbel, Tiere, Fahrzeuge, Pflanzen...) für ein Modell. |
| gruppieren, Objekte gruppieren, Gruppierung aufheben | 3D-Objekte gruppieren | Objekte, 3D, Modellierer, Modell | `concept:group_3d` | Im Modellierer bewegen, drehen und skalieren sich gruppierte Objekte zusammen; Gruppierung aufheben trennt sie. |

## KI-Werkzeuge

| Begriffe | Bedeutung | Kontext | Graph | Definition |
|---|---|---|---|---|
| KI-Generator, KI-Werkzeuge, mit KI generieren, künstliche Intelligenz | die KI-Generatoren |  | `control:AddAI` | Der KI-Knopf der Medienliste: Video, Kolorierung, Maske, Radierer, 3D-Szene, Musik, Soundeffekte, Remix, Untertitel, Synchronisation; die Modelle laufen auf dem Computer. |
| Video generieren, KI-Video, Text zu Video, Video aus einer Beschreibung, Video mit KI erstellen | ein Video generieren |  | `concept:text_to_video > control:AddAI` | Das Werkzeug Video der KI-Generatoren (Wan 2.2): ein Video von 1 bis 5 s aus einer Beschreibung, wahlweise von einem Bild ausgehend; braucht eine NVIDIA-GPU oder Apple Silicon. |
| Foto animieren, Foto zum Leben erwecken, Bild zu Video, Foto zu Video | ein Foto mit KI animieren |  | `concept:image_to_video > control:AddAI` | Das Werkzeug Video der KI-Generatoren mit einem Referenzbild: das Video beginnt mit diesem Bild, die Beschreibung sagt, was sich bewegt. |
| Prompt, Beschreibung, Eingabe | die Beschreibung für einen Generator |  | `concept:prompt` | Was der Benutzer einem KI-Generator schreibt; für das Video schreibt ein LLM sie in einen englischen Prompt um (rechts gezeigt, bearbeitbar). |
| Assistent, KI-Assistent, Chat, Chatbot | der KI-Assistent |  | `concept:assistant` | Das Feld unten rechts im Fenster: eine Anfrage in Worten, vom Assistenten in der Oberfläche ausgeführt, oder eine Frage aus der Dokumentation beantwortet. |

## Monitor und Wiedergabe

| Begriffe | Bedeutung | Kontext | Graph | Definition |
|---|---|---|---|---|
| Monitor, Vorschau, Vorschaufenster, Programmmonitor | der Monitor |  | `concept:monitor` | Das Bild in der Mitte des Fensters: die Montage (oder das gewählte Medium) am Zeitcursor, im gewählten 3D-Modus (Anaglyphe, nebeneinander...). |
| abspielen, Wiedergabe, Pause, Stopp, Montage abspielen | die Montage abspielen |  | `concept:playback` | Die Knöpfe unter dem Monitor: Abspielen, Pause, Stopp (zurück zum Start) oder hier stoppen, Schritte von einem Bild oder einigen Sekunden. |
| Vollbild, Vollbildmodus | der Vollbildplayer |  | `concept:full_screen` | Der Vollbildknopf des Monitors: die Montage auf dem ganzen Bildschirm (oder einem zweiten Bildschirm, einem 3D-Fernseher) in ihrem 3D-Modus. |
| Schnappschuss, Standbild, Bild exportieren, Bild speichern, Einzelbild aufnehmen | ein Standbild der Montage |  | `concept:snapshot` | Der Kameraknopf des Monitors: das Bild am Zeitcursor in Renderqualität, der Medienliste hinzugefügt (beide Ansichten nebeneinander, oder der Anaglyph des Monitors). |
| Screenshot, Bildschirmfoto, Bildschirm kopieren, Fenster kopieren | eine Kopie des Bildschirms |  | `concept:screen_copy` | Der Kopierknopf der Hauptleiste: der Monitor, das Fenster oder der Bildschirm in die Zwischenablage kopiert (Strg+Umschalt+C). |
| Vorschauqualität, Arbeitsauflösung, Vorschauauflösung, Monitorqualität | die Auflösung des Monitors |  | `concept:work_resolution` | Die Auflösung, mit der der Monitor rechnet (DVD 576 Zeilen standardmäßig), in den Einstellungen oder am Monitor gesetzt; das Rendern hat seine eigene. |

## Rendern, Formate, Montagen

| Begriffe | Bedeutung | Kontext | Graph | Definition |
|---|---|---|---|---|
| rendern, Rendern, exportieren, Video exportieren, Video rendern, Video erstellen, fertiges Video | die Montage in eine Videodatei rendern |  | `control:Render` | Der Knopf Rendern der Hauptleiste: die Montage in Renderqualität zu einem Video berechnet (Formate parallel, gekreuzt, Anaglyphen, ein Auge...), mit einer Webseite zum Abspielen. |
| Anaglyphe, Anaglyph, nebeneinander, parallel, gekreuzt, gekreuzte Ansichten, ein Auge, linkes Auge, rechtes Auge, Dubois | ein 3D-Format des Renderns | !rendern, exportieren, Export, Videodatei, Ausgabe | `concept:render_format > control:Render` | Die Formate des Renderns, per Kästchen seines Fensters gewählt, alle in einem Durchgang: _P parallel (nebeneinander), _X gekreuzt, _A und _Dubois Anaglyphen, _Left und _Right ein Auge. |
| exportieren, Bild exportieren, Foto exportieren | ein Standbild | !Bild, Foto, Standbild | `concept:snapshot` | Ein Bild exportieren ist der Kameraknopf des Monitors (ein Standbild der Montage am Zeitcursor), nicht das Rendern eines Videos. |
| Ausgabeformat, Videoformat, Container, mp4, Dateiformat, Format des Videos | das Format der gerenderten Datei |  | `concept:output_format` | Das Rendern schreibt MP4 (H.264, oder H.265 für HDR) oder eine Bildfolge; die 3D-Anordnungen werden per Kästchen gewählt (_P parallel, _X gekreuzt, _A und _Dubois Anaglyphen, _Left, _Right). |
| Codec, H.264, H.265, HEVC, Encoder, Kompression, Bitrate, Videoqualität | wie das Video kodiert wird |  | `concept:codec` | Das Rendern kodiert mit H.264 (H.265 für HDR); seine "Videoqualität" setzt die Kompression; die Anaglyphen können ihre Farben in voller Auflösung behalten (4:4:4). |
| Auflösung, Größe des Videos, 1080p, 720p, 4K, Full HD, HD | die Größe der Bilder |  | `concept:resolution` | Die Zeilenzahl der Bilder: die Renderqualität (Rendern) und die Arbeitsauflösung (Monitor) werden getrennt gesetzt; 576 (DVD) standardmäßig für den Monitor. |
| Seitenverhältnis, 16:9, 4:3, 9:16, Hochformat, Querformat, vertikales Video | das Verhältnis des Bildes |  | `concept:aspect_ratio` | Das Verhältnis Breite / Höhe der Ausgabe; eine Montage im Hochformat wird in den Ausgabe-Einstellungen gewählt; ein Medium wird über die Drehungen seines Panels gedreht. |
| Bildsequenz, Bildfolge, PNG-Sequenz, Einzelbilder | ein Rendern als Bilder |  | `concept:image_sequence` | Das Rendern kann statt eines Videos ein Bild pro Frame schreiben (ohne Ton). |
| Webseite, HTML-Player, Stereo-Player, Seite zum Ansehen | die Seite eines Renderns |  | `concept:html_player` | Jedes gerenderte Video bekommt eine Seite .html daneben, die es in allen 3D-Modi im Browser abspielt. |
| Auswahl rendern, Teil rendern, Teil exportieren, Bereich rendern, Video der gewählten Clips | einen Teil der Montage rendern |  | `concept:range_clip` | Der Videokameraknopf des Monitors: der Zeitbereich (oder die gewählten Clips allein) als Clip gerendert und der Medienliste hinzugefügt; das Renderfenster kann auch nur den Zeitbereich rendern. |
| Montage, Sequenz, verschachtelte Sequenz, Untermontage, zusammengesetzter Clip | eine Montage des Projekts |  | `concept:montage` | Ein Projekt enthält mehrere Montagen (die Liste unter der Medienliste): jede ihre eigenen Zeitleisten; eine gerenderte Montage kann als Clip in eine andere gelegt werden (verschachtelt). |

## HDR

| Begriffe | Bedeutung | Kontext | Graph | Definition |
|---|---|---|---|---|
| HDR, hoher Dynamikumfang, HLG, PQ, HDR10, Dolby Vision | ein hoher Dynamikumfang |  | `concept:hdr` | Bilder, deren Licht über das Weiß eines normalen Bildschirms geht (HLG-, PQ- / HDR10-Videos, HEIC- / AVIF-Fotos mit Gain Map); in HDR gelesen, berechnet (Gleitkomma) und gerendert, wenn die Modi auf HDR stehen. |
| SDR, Standarddynamikumfang, normaler Bildschirm | ein gewöhnlicher Lichtumfang |  | `concept:sdr` | Das Licht eines normalen Bildschirms, höchstens Weiß; eine HDR-Quelle wird durch die Standard-Sigmoide (oder den Effekt HDR-Kompression) dorthin gebracht. |
| Tone Mapping, HDR-Kompression, HDR in SDR umwandeln, Lichter zu hell | der Effekt HDR-Kompression |  | `concept:tone_mapping > action:processor` | Der Effekt HDR-Kompression im Ordner Farben: eine Sigmoide (Kontrast, Mitte, Weiß), die das Licht eines HDR-Clips auf eine SDR-Ausgabe bringt. |
