# Glossario (italiano)

Le parole del montaggio video che un utente può scrivere, e cosa significano in 3Denlive.
- Letto dall'assistente IA (grafo della conoscenza): il senso delle parole di una richiesta, e le definizioni delle risposte dell'aiuto.
- Una riga = un significato dei suoi termini. Un termine con più significati ha più righe: il significato abituale prima, poi gli altri.
- Contesto: le parole che rendono quel significato più probabile quando sono nella richiesta.
- Graph: la cosa dell'applicazione che è quel significato (un controllo, un'impostazione, un effetto, un'azione), o una nozione `concept:<id>`; `concept:<id> > <cosa>` = la nozione è fatta da quella cosa. La colonna si chiama "Graph" in tutte le lingue.
- Modificabile: una riga aggiunta o cambiata è letta alla richiesta seguente.

## Progetto e file

| Termini | Significato | Contesto | Graph | Definizione |
|---|---|---|---|---|
| progetto, file di progetto, file .3De | il progetto |  | `concept:project` | Il file .3De che contiene il lavoro: i suoi media, le linee temporali con clip ed effetti, i suoi montaggi. Salvato, aperto, impacchettato in zip. |
| nuovo progetto, creare un progetto, iniziare un progetto | un nuovo progetto |  | `fn:new_project` | Un progetto vuoto: Salva gli dà il nome e la cartella (per default una nuova cartella con quel nome). |
| salvare, salva, salvare il progetto | salvare il progetto |  | `control:SaveProject` | Scrive il file del progetto. La prima volta, la finestra di salvataggio chiede nome e cartella. |
| registrare lo schermo, registrazione dello schermo, registrare l'applicazione | registrare lo schermo | schermo, applicazione, finestra | `concept:screen_recording` | Filma la finestra principale di 3Denlive in un video (pulsante di copia della barra principale, Ctrl+Maiusc+R). Non registra il suono: 3Denlive non registra il microfono. |
| salva con nome, salvare con un altro nome, salvare una copia | salvare con un altro nome |  | `fn:save_project_as` | Salva il progetto con un altro nome o in un'altra cartella; i media fuori dalla sua cartella possono essere copiati con esso. |
| aprire, aprire un progetto, riaprire | aprire un progetto | progetto, file, .3De | `control:OpenProject` | Apre un progetto: la finestra dei progetti trovati (i più recenti prima), o un file .3De scelto. |
| impacchettare, impacchettare il progetto, archiviare il progetto | impacchettare il progetto |  | `concept:pack_project` | Mette il progetto e tutti i suoi file (media, mappe di profondità, render dei montaggi, font) in uno zip, per spostarlo o inviarlo. |
| cartella del progetto, raccogliere i file, riunire i file | la cartella del progetto |  | `concept:project_folder` | La cartella del file .3De. I media stanno meglio dentro: 3Denlive propone di copiarvi un file importato, e di spostare o copiare i file esterni quando la cartella cambia. |
| importare, importare un file, aggiungere un file, caricare un file | importare un file | file, video, foto, suono, cartella, disco | `action:add_media` | Aggiunge un file del disco (video, foto, suono, scena 3D) all'elenco dei media, con la sua disposizione stereo; non è ancora sulle linee temporali. |
| annullare, annulla, annullare l'ultima modifica, tornare indietro | annullare l'ultima modifica | modifica, ultima, errore | `action:undo` | Pulsante Annulla a destra di Render (Ctrl+Z, Cmd+Z su macOS): il progetto com'era prima dell'ultima modifica; Ripeti la ripristina. |
| annullare, annulla | annullare una finestra o un calcolo | calcolo, render, finestra, scaricamento, generazione | `concept:cancel` | Il pulsante Annulla di una finestra o di un avanzamento: chiude la finestra senza cambiare nulla, o ferma il calcolo in corso. |
| ripetere, ripristinare, rifare | ripetere ciò che è stato annullato |  | `fn:redo` | Pulsante Ripeti (Maiusc+Ctrl+Z): ripristina la modifica annullata. |
| proxy, copia di lavoro, clip proxy | una copia di lavoro |  | `concept:proxy` | Una copia più leggera di un video (risoluzione di lavoro, 15 immagini al secondo) che 3Denlive fa da sé nella cartella WorkCache per il monitor; il render legge l'originale. |
| impostazioni, preferenze, opzioni | le impostazioni dell'applicazione | applicazione, lingua, risoluzione, modello | `concept:settings` | Il pulsante delle impostazioni della barra principale: lingua, risoluzioni di lavoro e di render, SDR / HDR, il modello IA dell'assistente, le immagini preparate in anticipo. |
| demo, progetto dimostrativo, progetto di esempio | le demo |  | `concept:demos` | Il primo pulsante della barra principale mostra la pagina delle demo del sito; i suoi pulsanti Progetto scaricano un progetto dimostrativo e lo aprono. |

## Libreria e media

| Termini | Significato | Contesto | Graph | Definizione |
|---|---|---|---|---|
| libreria, elenco dei media, contenitore, raccoglitore | l'elenco dei media |  | `concept:media_list` | L'elenco in alto a sinistra della finestra: tutti i media del progetto (file, clip di colore, forme, modelli 3D, render dei montaggi). Un media lì non è nel montaggio finché non ha una clip su una linea. |
| media, sorgente, girato, materiale | un media |  | `concept:media` | Una cosa dell'elenco dei media: un video, una foto, un suono, una clip di colore, una clip di forme, un modello 3D, una scena 3D. Le sue clip sono i suoi posizionamenti sulle linee temporali. |
| video, filmato, film, file video | un video |  | `kind:video` | Un file video dell'elenco dei media (mp4, mov, mkv, webm...), 2D o stereo, con il suo suono. |
| foto, fotografia, immagine fissa | una foto |  | `kind:image` | Un file di immagine fissa dell'elenco dei media (jpg, png, webp, heic, avif...), 2D, o stereo (MPO, JPS, affiancato, un file per occhio). |
| immagine | l'immagine mostrata |  | `concept:picture` | Ciò che mostra una clip in un istante, o l'immagine intera del montaggio nel monitor; non per forza una foto. |
| suono, audio, musica, canzone, voce, colonna sonora, file audio | un suono |  | `kind:sound` | Un file sonoro dell'elenco dei media (wav, mp3, m4a...), messo su una linea audio; un video porta anche il proprio suono. |
| clip colore, clip di colore, colore pieno, tinta unita, sfondo uniforme | una clip di colore |  | `kind:color background` | Un media fatto in 3Denlive (pulsante tavolozza dell'elenco dei media): un colore pieno, una texture di due colori o un'immagine ripetuta, che riempie il quadro. |
| sfondo, fondo, sfondo colorato | uno sfondo sotto le immagini | colore, nero, bianco, blu, rosso, verde, aggiungi, metti | `action:add_background` | Una clip di colore sulla linea video più bassa V1, sotto tutte le altre clip, lunga quanto il montaggio; si aggiunge una nuova linea sotto quando V1 contiene clip. |
| in fondo, sullo sfondo, fondo | in fondo, dietro (profondità) | schermo, profondità, dietro, lontano, rilievo, 3D | `concept:at_the_back` | Più lontano dallo spettatore nella profondità 3D: dietro il piano dello schermo (StereoAligner), o un oggetto 3D allontanato. |
| modello 3D, oggetto 3D, testo 3D, titolo 3D, logo 3D | un modello 3D |  | `kind:3D model` | Un media fatto nel modellatore 3D di 3Denlive (pulsante cubo dell'elenco dei media): forme, testi estrusi, oggetti della libreria, con texture; visto in rilievo, può ruotare. |
| forme, disegno, forme vettoriali, freccia, rettangolo, cerchio, ellisse | una clip di forme |  | `kind:shapes` | Un media di forme vettoriali e testi disegnati in 3Denlive (pulsante forme dell'elenco dei media), ognuno con una profondità; modificato nell'editor di forme o sul monitor. |
| miniatura, anteprima, striscia di immagini | una miniatura |  | `concept:thumbnail` | La piccola immagine di un media negli elenchi, e la striscia di immagini disegnata sulle clip delle linee temporali. |
| proprietà, metadati, pannello del media, rinominare un media | il pannello di un media |  | `concept:media_panel` | Un clic su un media dell'elenco mostra il suo pannello: larghezza, rotazione, nome, le sue clip nei montaggi, i media che usa, i suoi metadati (EXIF, codec). |

## Linee temporali, linee e clip

| Termini | Significato | Contesto | Graph | Definizione |
|---|---|---|---|---|
| linea temporale, linee temporali, timeline | le linee temporali |  | `concept:timeline` | La parte bassa della finestra: le linee V1, V2... (immagini) e A1, A2... (suoni) con le loro clip lungo il tempo; ciò che mostrano è il montaggio. |
| traccia, linea, livello, strato | una linea delle linee temporali |  | `concept:line` | Una linea delle linee temporali: V1, V2... portano immagini (V1 in basso, una linea più alta è disegnata sopra le più basse), A1, A2... portano suoni. |
| traccia, traccia audio | una traccia audio di un file | lingua, file, flusso, multitraccia | `concept:audio_stream` | Uno dei flussi sonori di un file (una lingua, una traccia di un remix): scelto con l'effetto TrackMixer, aggiunto da solo alla clip di un file con più flussi. |
| traccia video, linea video | una linea video |  | `concept:video_line` | Una linea di immagini V1, V2...: le linee più alte sono disegnate sopra le più basse (V1 in basso); una clip video lì porta anche il suo suono. |
| traccia audio, linea audio | una linea audio |  | `concept:audio_line` | Una linea di suoni A1, A2... sotto le linee video: solo file sonori; tutte le linee sono mixate. |
| aggiungere una traccia, nuova traccia, aggiungere una linea, nuova linea, un'altra traccia | aggiungere una linea |  | `fn:new_line` | I pulsanti di aggiunta linea delle linee temporali: una nuova linea appena sopra la linea selezionata del suo tipo (altrimenti in cima); le linee sono rinominate. |
| clip, inquadratura, ripresa | una clip |  | `concept:clip` | Un posizionamento di un media su una linea delle linee temporali: inizio, fine, la parte del media che mostra, le sue dissolvenze e i suoi effetti. Un media può avere più clip. |
| scena, sequenza | una scena |  | `concept:scene` | Una parte di un film: una o più clip che si susseguono. |
| testina, testina di riproduzione, cursore, cursore del tempo | il cursore del tempo |  | `concept:time_cursor` | Il segno rosa del tempo sul righello delle linee temporali e del monitor: l'immagine mostrata, il tempo dove si taglia una clip, si aggiunge una chiave. |
| righello, righello del tempo | il righello |  | `concept:ruler` | La scala del tempo sopra le linee e sotto il monitor; un clic lì sposta il cursore del tempo. |
| inizio, tempo di inizio, comincia a | l'inizio della clip sulla sua linea |  | `control:ClipStartTime` | Campo Inizio del pannello della clip: il tempo in cui la clip comincia sulla sua linea; cambiarlo sposta la clip, non il contenuto. |
| inizio | l'inizio del montaggio | montaggio, film, progetto, riproduzione | `concept:montage_start` | Il tempo 0 del montaggio: il pulsante con due frecce nere a sinistra dell'orologio vi mette il cursore del tempo. |
| tempo di fine, finisce a, punto di uscita | la fine della clip sulla sua linea |  | `control:ClipEndTime` | Campo Fine del pannello della clip: il tempo in cui la clip finisce sulla sua linea; una fine più presto accorcia la clip. |
| durata, lunghezza, dura | la durata della clip |  | `control:ClipDuration` | Campo Durata del pannello della clip: quanto dura la clip sulla sua linea; la sua fine segue. |
| scostamento, sfasamento, punto di entrata, saltare l'inizio del media | la parte del media che mostra la clip |  | `control:ClipShift` | Campo Scostamento del pannello della clip: dove nel suo media comincia la clip (secondi saltati); la clip resta al suo posto e mostra un'altra parte del media. |
| clip collegate, clip gemelle, gruppo, clip raggruppate | clip collegate |  | `concept:linked_clips` | Clip che si muovono insieme (le due viste di un media stereo di due file, una clip di mappa di profondità); Scollega nel pannello della clip le separa. Più clip selezionate con Maiusc si muovono insieme. |
| zona, intervallo di tempo, intervallo selezionato | un intervallo di tempo |  | `concept:time_range` | Una parte del tempo scelta con lo strumento intervallo (icona orologio, o Maiusc + trascinare sul righello): la riproduzione si ferma alla sua fine, il render può renderizzare solo lui, il pulsante videocamera ne fa una clip. |
| aggancio, magnetico, calamita | l'aggancio |  | `concept:snap` | Una clip trascinata si attacca ai bordi delle altre clip e al cursore del tempo quando si avvicina. |
| nascondere una traccia, disattivare una traccia, disattivare una linea, bloccare una traccia | disattivare una linea |  | `concept:line_active` | La casella della testa di una linea spegne le sue immagini e il suo suono; l'icona del suono sceglie il suo suono (video sinistro, video destro, muto). 3Denlive non ha il blocco delle linee. |
| buco, spazio vuoto, vuoto | un buco tra le clip |  | `concept:gap` | Un tempo senza clip su una linea: si vedono le linee sotto, nero se non ce ne sono. Eliminare una clip lascia un buco; 3Denlive non ha l'eliminazione con scorrimento: selezionare le clip dopo (strumento delle linee temporali) e spostarle. |
| marcatore, marker, guida | un marcatore |  | `concept:markers` | 3Denlive non ha marcatori: un intervallo di tempo, le chiavi di un effetto o il cursore del tempo segnano un tempo. |
| duplicare, copiare una clip, copia e incolla | duplicare una clip |  | `concept:duplicate` | Pulsante Duplica sulla linea sopra del pannello della clip: la stessa clip sulla linea sopra, allo stesso tempo (suono spento); un media può anche essere rimesso sulle linee dall'elenco dei media. |

## Tagliare, accorciare, spostare, eliminare

| Termini | Significato | Contesto | Graph | Definizione |
|---|---|---|---|---|
| tagliare, dividere, spezzare, tagliare in due | tagliare una clip in due a un tempo |  | `control:CutAtPos` | Pulsante Taglia alla posizione del pannello della clip (o lo strumento di taglio delle linee temporali per tutte le clip selezionate): la clip diventa due clip al cursore del tempo, entrambe restano sulla linea. |
| accorciare, rifilare, tagliare, ridurre | accorciare una clip da un'estremità | primi, ultimi, inizio, fine, corta, tenere, solo, limitare, togliere | `concept:trim > action:clip_time` | La clip resta una sola clip, più corta: la sua fine prima (Fine, Durata), o il suo inizio più avanti nel media (Scostamento); "tagliare i primi 2 secondi", "tenere solo 10 secondi". |
| tagliare, togliere l'audio, togliere il suono | togliere il suono | suono, volume, audio | `setting:Gain0` | Il suono della clip a 0 (effetto Volume, Gain 0), o la casella del suono della clip nel suo pannello; l'immagine resta. |
| stacco, stacco netto, taglio netto | uno stacco tra due inquadrature | tra, inquadrature, transizione, senza, brusco | `concept:hard_cut` | Due clip una dopo l'altra senza transizione: l'immagine cambia di colpo. In 3Denlive: la seconda clip comincia dove finisce la prima, senza dissolvenze. |
| spostare, muovere, mettere altrove | spostare una clip nel tempo o su un'altra linea |  | `action:move_clip` | Cambia il posto di una clip: il suo inizio sulla sua linea (campo Inizio, o trascinare), o la sua linea (pulsanti Sposta sulla linea sopra / sotto). Contenuto e lunghezza restano. |
| spostare, collocare, posizionare, muovere | spostare l'immagine nel quadro | !angolo, quadro, piccola | `proc:Placer` | L'effetto Placer: sposta e ridimensiona l'immagine di una clip nel quadro (immagine nell'immagine), le linee sotto si vedono intorno. |
| spostare, muovere, avvicinare | spostare un oggetto 3D | spettatore, vicino, avanti, camera | `concept:move_3d > action:edit_3d` | Un oggetto 3D spostato nella sua scena dalle chiavi del suo effetto Oggetti 3D (avanti / indietro verso lo spettatore, dimensione, rotazione), non il posto della sua clip. |
| alzare, salire, linea sopra, traccia superiore | portare la clip sulla linea sopra | linea, traccia, sopra, V1, V2, V3 | `control:MoveClipUp` | Pulsante Sposta sulla linea sopra del pannello della clip: la clip va sulla linea sopra, allo stesso tempo. |
| alzare, alzare il volume, più forte, alzare l'audio | alzare il volume | suono, volume, musica, voce, audio | `setting:Gain+` | Il suono della clip più forte: effetto Volume, Gain sopra il 100 %. |
| abbassare, scendere, linea sotto, traccia inferiore | portare la clip sulla linea sotto | linea, traccia, sotto, V1, V2 | `control:MoveClipDown` | Pulsante Sposta sulla linea sotto del pannello della clip: la clip va sulla linea sotto, allo stesso tempo. |
| abbassare, abbassare il volume, più basso, abbassare l'audio | abbassare il volume | suono, volume, musica, voce, audio | `setting:Gain-` | Il suono della clip più basso: effetto Volume, Gain sotto il 100 %. |
| abbassare, abbassare la luminosità | scurire | luminosità, luce, immagine, scura, chiara | `setting:Brightness-` | L'immagine più scura: effetto BrightnessContrast, Brightness sotto 0. |
| eliminare, cancellare, rimuovere, togliere, eliminare la clip | eliminare una clip |  | `action:delete_clip` | Pulsante Elimina la clip del pannello della clip (o Canc sulle linee temporali): la clip lascia la sua linea, con le clip collegate; il suo media resta nell'elenco dei media. |
| togliere, rimuovere, eliminare | togliere un effetto | @effect, effetto, filtro, correzione | `concept:remove_effect` | Il cestino del titolo di un effetto nel pannello dei processori della clip lo toglie; la sua casella lo disattiva soltanto. |
| cancellare un oggetto, rimuovere un oggetto, cancellare una persona, gomma | cancellare un oggetto dall'immagine | oggetto, persona, gente, auto, filo, cartello | `concept:eraser > control:AddAI` | Lo strumento Gomma dei generatori IA: delimitare gli oggetti con clic, seguiti da SAM 2.1 lungo il video, poi riempiti da un modello (o resi trasparenti). |
| eliminazione con scorrimento, chiudere il buco | eliminare e chiudere il buco |  | `concept:ripple` | Non in 3Denlive: una clip eliminata lascia un buco. Per chiuderlo: lo strumento che seleziona le clip dopo il cursore del tempo, poi spostarle tutte. |

## Dissolvenze e transizioni

| Termini | Significato | Contesto | Graph | Definizione |
|---|---|---|---|---|
| dissolvenza, fade | una dissolvenza di una clip |  | `concept:fade > action:fade` | Una clip che appare o scompare gradualmente: la dissolvenza in entrata all'inizio, in uscita alla fine (campi del pannello della clip, in secondi), immagine e suono insieme. |
| dissolvenza in entrata, dissolvenza in apertura, dissolvenza dal nero, fade in, appare gradualmente | una dissolvenza in entrata |  | `control:ClipFadeIn` | Campo Dissolvenza in entrata del pannello della clip: i secondi durante i quali la clip appare al suo inizio, da ciò che c'è sotto (nero se non c'è niente). |
| dissolvenza in uscita, dissolvenza in chiusura, dissolvenza al nero, fade out, scompare gradualmente | una dissolvenza in uscita |  | `control:ClipFadeOut` | Campo Dissolvenza in uscita del pannello della clip: i secondi durante i quali la clip scompare alla sua fine; senza niente sotto, una dissolvenza al nero. |
| dissolvenza incrociata, incrociata, dissolvenza incrociata tra clip, transizione incrociata | una dissolvenza incrociata tra due clip |  | `concept:cross_fade > action:fade` | Una clip si trasforma nella successiva: la successiva, su una linea sopra, comincia prima della fine dell'altra (una sovrapposizione) con una dissolvenza in entrata lunga quanto la sovrapposizione (l'altra può avere una dissolvenza in uscita). |
| sovrapposizione, sovrapporre, accavallamento | una sovrapposizione di due clip |  | `concept:overlap` | Due clip su due linee che scorrono insieme per un po': l'inizio di quella sopra è prima della fine di quella sotto; con una dissolvenza in entrata di quella sopra, una dissolvenza incrociata. |
| transizione | una transizione tra due clip |  | `concept:transition > action:fade` | In 3Denlive le transizioni si fanno con le dissolvenze di clip sovrapposte (dissolvenza incrociata), o con l'effetto Transparency e le sue maschere luma (tendine). |
| tendina, wipe, opacità, trasparenza, trasparente | una tendina o l'opacità di una clip |  | `proc:Transparency` | L'effetto Transparency: l'opacità di una clip, una maschera luma che la fa apparire o sparire a tendina (cartella lumas), o un media maschera (strumento Maschera IA); con chiavi nel tempo. |
| dissolvenza audio, dissolvenza del suono, dissolvenza della musica | una dissolvenza del suono |  | `concept:audio_fade > action:fade` | Le dissolvenze di una clip agiscono anche sul suo suono; un suono su una linea audio ha la sua dissolvenza in entrata / uscita nel suo pannello di clip. |

## Fotogrammi chiave e animazione

| Termini | Significato | Contesto | Graph | Definizione |
|---|---|---|---|---|
| fotogramma chiave, fotogrammi chiave, chiave, keyframe | un fotogramma chiave |  | `control:KeyAdd` | Un valore delle impostazioni di un effetto a un tempo (la riga K di ogni effetto, il pulsante + ne aggiunge uno al cursore del tempo); tra due chiavi i valori cambiano gradualmente. |
| animazione, animare | un'animazione |  | `concept:animation` | Un cambiamento nel tempo: le chiavi di un effetto (uno zoom, uno spostamento, un colore), la rotazione o il movimento di un oggetto 3D sulla sua clip, la rotazione continua di un modello 3D. |
| interpolazione, interpolare | i valori tra due chiavi | chiave, chiavi, tra | `concept:interpolation` | Tra due chiavi i valori vanno linearmente dall'una all'altra; prima della prima chiave e dopo l'ultima restano. |
| Ken Burns, effetto Ken Burns, zoom lento, panoramica su una foto | uno zoom e una panoramica lenti su un'immagine |  | `proc:Placer` | L'effetto Placer con due chiavi: una dimensione e un posto di inizio, una dimensione e un posto di fine; l'immagine si muove e cresce gradualmente tra esse. |

## Effetti e composizione

| Termini | Significato | Contesto | Graph | Definizione |
|---|---|---|---|---|
| effetto, filtro, processore, effetto video | un effetto di una clip |  | `concept:effect > action:processor` | Un processore aggiunto a una clip (il + sopra i processori della clip): colori, immagine, composizione, stereo, suono; agisce solo su quella clip, con le sue impostazioni e chiavi. |
| pila di effetti, effetti della clip, processori della clip | gli effetti di una clip |  | `concept:effect_stack` | Il pannello a destra mostra i processori della clip selezionata nel loro ordine: ognuno lavora sull'immagine che gli dà quello sopra. |
| composizione, compositing, sovrapposizione, sovrimpressione | mettere immagini sopra altre |  | `concept:composition` | Una clip su una linea più alta è disegnata sopra le più basse; Placer la rende più piccola, Transparency o Chromakey lasciano vedere le linee sotto. |
| immagine nell'immagine, PiP, ridimensionare, scalare, rimpicciolire | un'immagine più piccola posta nel quadro |  | `proc:Placer` | L'effetto Placer: dimensione e posto dell'immagine di una clip nel quadro, con chiavi; le linee sotto si vedono intorno. |
| zoom, zoomare, ingrandire l'immagine | ingrandire l'immagine di una clip |  | `proc:Placer` | Placer con una dimensione sopra il 100 %: l'immagine della clip più grande, i bordi fuori dal quadro; con chiavi, uno zoom nel tempo. |
| zoom, zoomare | lo zoom del monitor | monitor, anteprima, adattare, visualizzazione | `concept:monitor_zoom` | I pulsanti di zoom a destra del lettore cambiano solo come il monitor mostra il montaggio, non il montaggio. |
| zoom, ingrandire | avvicinare un oggetto 3D | 3D, logo, oggetto, modello, camera | `concept:zoom_3d > action:edit_3d` | Un oggetto 3D avvicinato (avanti del suo effetto Oggetti 3D) o ingrandito (la sua scala), con chiavi sulla sua clip. |
| ritagliare, rifilare i bordi, tagliare i bordi, ruotare l'immagine, raddrizzare, livellare l'orizzonte, inclinare | ritagliare o raddrizzare l'immagine |  | `proc:Cropper` | L'effetto Cropper: taglia i bordi dell'immagine (sinistra, destra, alto, basso), la ruota di qualsiasi angolo, la inclina. |
| ruotare il video, ruotare la foto, girare la foto, capovolto, di lato | ruotare un media di 90 gradi |  | `concept:rotate_media` | La rotazione di un media (il suo pannello nell'elenco dei media, di 90 gradi) per una foto o un video girato di lato; le sue clip seguono. Un altro angolo: Cropper. |
| green screen, schermo verde, chroma key, chiave cromatica, scontornare | togliere uno sfondo verde |  | `proc:Chromakey` | L'effetto Chromakey: i pixel di un colore (verde, blu) diventano trasparenti, si vedono le linee sotto; Despill toglie poi la dominante verde dei bordi. |
| sfondo verde, sfondo blu | togliere uno sfondo verde | !togliere, rimuovere, trasparente, scontornare, girato, togli, rimuovi | `proc:Chromakey` | L'effetto Chromakey: i pixel del colore dello sfondo diventano trasparenti, si vedono le linee sotto. |
| incastonato, incastrato, intarsiato | un oggetto 3D incastonato in un altro | tavola, legno, 3D, metallo, pietra, marmo, base | `concept:inlay_3d` | In un modello 3D, un oggetto affondato in un altro (un testo in una tavola): le sue posizioni e spessori nel modellatore 3D. |
| despill, riflesso verde, alone verde | togliere la dominante verde dopo un chroma key |  | `concept:despill > action:processor` | L'effetto Despill, dopo Chromakey: toglie la luce verde (o blu) che lo sfondo ha lasciato sui bordi del soggetto. |
| maschera, mascherino, rotoscopio, scontornare, isolare un soggetto | una maschera di oggetti |  | `concept:mask > control:AddAI` | Lo strumento Maschera dei generatori IA: oggetti delimitati con clic e seguiti da SAM 2.1, fatti in un video maschera; usato dall'effetto Transparency di una clip. |
| cornice, bordo, cornice decorativa | una cornice decorativa intorno all'immagine | intorno, bordo, decorativa | `proc:Framing` | L'effetto Framing: una cornice (un'immagine della cartella frames) disegnata sui bordi della clip. |
| quadro, fuori quadro, nel quadro, inquadratura | il quadro dell'immagine finale | fuori, esce, entra, bordo, bordi | `concept:output_frame` | Il rettangolo dell'immagine che fa il montaggio: ciò che ne esce non si vede; un oggetto davanti allo schermo tagliato dal bordo disturba in 3D. |
| pixelare, pixellare, mosaico, sfocare un volto, nascondere un volto, censurare, anonimizzare, oscurare una targa | nascondere un volto o una targa |  | `proc:Pixelize` | L'effetto Pixelize: grandi blocchi di colore su una zona dell'immagine (un volto, una targa), con chiavi per seguirla. |
| ridurre il rumore, levigare, ammorbidire, pelle liscia, sfocatura, sfocare | levigare l'immagine, meno rumore |  | `proc:Smoothing` | L'effetto Smoothing: leviga le zone piatte e la pelle, toglie il rumore, conserva i contorni (filtro guidato). |
| sfocatura, sfocare | sfocare un volto per nasconderlo | volto, targa, nascondere, censurare, anonimo | `proc:Pixelize` | L'effetto Pixelize sulla zona da nascondere, con chiavi per seguirla. |
| nitidezza, più nitido, mettere a fuoco, sfocato, non nitido, più dettagli | rendere l'immagine più nitida |  | `proc:Sharpen` | L'effetto Sharpen: dettagli più nitidi (maschera di contrasto); per un'immagine un po' sfocata. |
| grana, grana della pellicola, aggiungere grana, effetto pellicola | aggiungere grana della pellicola |  | `proc:Grain` | L'effetto Grain: aggiunge una grana che si muove come la pellicola. |
| grana | meno grana, meno rumore | meno, togliere, ridurre, senza, troppa | `proc:Smoothing` | L'effetto Smoothing toglie il rumore e la grana di un'immagine. |
| vignettatura, vignetta, angoli scuri, scurire i bordi | scurire i bordi dell'immagine |  | `proc:Vignette` | L'effetto Vignette: gli angoli e i bordi dell'immagine più scuri. |
| distorsione dell'obiettivo, correzione dell'obiettivo, fisheye, distorsione a barilotto, distorsione GoPro | correggere la distorsione di un obiettivo |  | `concept:lens_correction > action:processor` | L'effetto LensCorrection: raddrizza le linee curve di un obiettivo grandangolare (fisheye, action cam). |
| script, BeanShell | un effetto di script |  | `concept:scripter` | L'effetto Scripter esegue uno script BeanShell dell'utente sulle immagini di una clip. |

## Colori e luce

| Termini | Significato | Contesto | Graph | Definizione |
|---|---|---|---|---|
| correzione colore, color grading, gradazione colore, correggere i colori | la correzione colore |  | `concept:color_correction > action:processor` | Cambiare i colori e la luce di una clip con i suoi effetti: BrightnessContrast, HueSaturation, ColorTemperature, ColorBalance, Vibrance, Curves. |
| luminosità, esposizione, luce | la luminosità |  | `setting:Brightness` | Impostazione Brightness dell'effetto BrightnessContrast: 0 invariato, sopra più chiaro, sotto più scuro. |
| luce, illuminazione, lampada | la luce di una scena 3D | 3D, oggetto, modello, lampada, scena, ombra | `concept:lamp` | La lampada di un modello 3D (sezione Lampada del modellatore, e delle chiavi delle sue clip): legata alla camera, o posta nella scena. |
| più luminoso, più luminosa, schiarire, più chiaro, più chiara, più luce | più luminoso |  | `setting:Brightness+` | BrightnessContrast, Brightness sopra 0: l'immagine più chiara. |
| più scuro, più scura, scurire, meno luce, troppo chiaro | più scuro |  | `setting:Brightness-` | BrightnessContrast, Brightness sotto 0: l'immagine più scura. |
| chiaro, chiara, pallido | un colore chiaro di un materiale | !legno, colore, tavola, texture, materiale, grigio, blu, verde, rovere, pino | `concept:light_color` | Una tonalità chiara di un colore o di un materiale (legno chiaro, blu chiaro): la texture o il colore di un oggetto, non la luminosità dell'immagine. |
| scuro, scura | un colore scuro di un materiale | !legno, colore, tavola, texture, materiale, grigio, blu, verde, noce | `concept:dark_color` | Una tonalità scura di un colore o di un materiale (legno scuro, blu scuro): la texture o il colore di un oggetto. |
| contrasto | il contrasto |  | `setting:Contrast` | Impostazione Contrast dell'effetto BrightnessContrast: più contrasto = scuri più scuri e chiari più chiari. |
| più contrasto, più contrastato | più contrasto |  | `setting:Contrast+` | BrightnessContrast, Contrast sopra 1. |
| meno contrasto, più piatto | meno contrasto |  | `setting:Contrast-` | BrightnessContrast, Contrast sotto 1. |
| gamma, luminosità dei mezzitoni | il gamma |  | `proc:BrightnessContrast` | Impostazione Gamma dell'effetto BrightnessContrast: schiarisce o scurisce i mezzitoni, il nero e il bianco restano. |
| saturazione, intensità dei colori | la saturazione |  | `setting:Saturation` | Impostazione Saturation dell'effetto HueSaturation: la forza dei colori; 0 = bianco e nero. |
| più saturo, più satura, più colorato, colori più vivaci, colori vivaci | più saturo |  | `setting:Saturation+` | HueSaturation, Saturation sopra 1: colori più forti. |
| meno saturo, desaturare, colori spenti, slavato | meno saturo |  | `setting:Saturation-` | HueSaturation, Saturation sotto 1: colori più pallidi. |
| bianco e nero, monocromatico, scala di grigi, senza colore | bianco e nero |  | `setting:Saturation0` | HueSaturation, Saturation 0: l'immagine in toni di grigio. |
| tonalità, tinta, spostare i colori, cambiare i colori, un solo colore | la tonalità dei colori |  | `proc:HueSaturation` | L'effetto HueSaturation: ruota le tonalità (Hue), la saturazione e la luminosità, di tutti i colori o di una gamma di colori. |
| bilanciamento del bianco, temperatura colore, temperatura | il bilanciamento del bianco |  | `proc:ColorTemperature` | L'effetto ColorTemperature: Temperature in kelvin, 6500 invariato, sotto più freddo (più blu), sopra più caldo (più arancione). |
| più caldo, più calda, caldo, più arancione, più giallo, dorato | colori più caldi |  | `setting:ColorTemperature_kelvin+` | ColorTemperature, Temperature sopra 6500 K: più arancione. |
| più freddo, più fredda, freddo, più blu, bluastro, gelido | colori più freddi |  | `setting:ColorTemperature_kelvin-` | ColorTemperature, Temperature sotto 6500 K: più blu. |
| bilanciamento colore, dominante, dominante di colore, tinta, ombre, mezzitoni, luci, dominante verde, dominante magenta | i colori di ombre, mezzitoni e luci |  | `proc:ColorBalance` | L'effetto ColorBalance: sposta i colori delle ombre, dei mezzitoni e delle luci separatamente (una dominante tolta, un look). |
| vividezza, vibranza, colori più vivi, più vita | la vividezza |  | `proc:Vibrance` | L'effetto Vibrance: rafforza i colori spenti più di quelli forti, i toni della pelle conservati. |
| curve, curva dei toni, look, preset, vintage, retrò, vecchia pellicola, negativo, cross process | curve dei toni e look |  | `proc:Curves` | L'effetto Curves: preset (vintage, negativo, cross process, contrasto più forte...) o 3 punti di una curva dei toni. 3Denlive non legge file LUT. |
| istogramma, forma d'onda, vettorscopio, parata RGB, vu meter, spettro | un'analisi dell'immagine o del suono |  | `concept:scopes > action:processor` | Gli effetti della cartella Monitor: non cambiano nulla, mostrano un'analisi dell'immagine (Histogram, Waveform, Vectorscope, HdrCurve) o del suono (AudioMeter, Spectrum) al loro posto tra gli effetti della clip. |
| colorizzare, colorazione, colorare una foto in bianco e nero | colorizzare una foto in bianco e nero |  | `concept:colorize > control:AddAI` | Lo strumento Colorazione dei generatori IA (DDColor): dà colori a una foto in bianco e nero, la sua luce conservata. |

## Suono

| Termini | Significato | Contesto | Graph | Definizione |
|---|---|---|---|---|
| volume, guadagno, livello audio | il volume |  | `setting:Gain` | Impostazione Gain dell'effetto Volume: 100 % invariato, sopra più forte, 0 muto. |
| più forte, più alto, alzare il volume, aumentare il volume | più forte |  | `setting:Gain+` | Volume, Gain sopra il 100 %. |
| più basso, più piano, abbassare il volume, ridurre il volume | più basso |  | `setting:Gain-` | Volume, Gain sotto il 100 %. |
| silenziare, muto, senza audio, senza suono, togliere l'audio | silenziare |  | `setting:Gain0` | Volume, Gain 0 (o la casella audio del pannello della clip): la clip senza suono, l'immagine resta. |
| bilanciamento, panning, panoramica, sinistra e destra | il bilanciamento sinistra / destra |  | `proc:Volume` | Impostazione Balance dell'effetto Volume: il suono più a sinistra o a destra. |
| normalizzare, normalizzazione, loudness, sonorità, LUFS, stesso livello | normalizzare la loudness |  | `proc:Loudness` | L'effetto Loudness: misura la loudness della clip (EBU R128) e la porta a un livello obiettivo, perché le clip suonino uguali. |
| equalizzatore, equalizzazione, EQ, bassi, alti, medi, più bassi | l'equalizzatore |  | `proc:Equalizer` | L'effetto Equalizer: più o meno bassi, medi e alti. |
| de-esser, sibilanti, esse sibilanti | ammorbidire le esse delle voci |  | `concept:deesser > action:processor` | L'effetto DeEsser: ammorbidisce le esse sibilanti di una voce. |
| multitraccia, tracce audio del file, lingua dell'audio, traccia della lingua | le tracce audio di un file |  | `concept:track_mixer > action:processor` | L'effetto TrackMixer: un cursore per traccia audio del file (lingue, tracce di un remix), da 0 a 400 %. |
| separare le tracce, separazione delle tracce, stem, isolare la voce, togliere la voce, karaoke, remix, strumentale | separare gli strumenti e la voce |  | `concept:remix > control:AddAI` | Lo strumento Remix dei generatori IA (Demucs): separa batteria, basso, voce e il resto di un suono in tracce, ascoltate e salvate come file multitraccia. |
| doppiaggio, doppiare, voce tradotta, voce fuori campo in un'altra lingua | una voce tradotta in un'altra lingua |  | `concept:dubbing > control:AddAI` | Lo strumento Doppiaggio dei generatori IA: riconosce il parlato, lo traduce, lo dice con una voce (nativa, o la voce di ogni persona), come suono per una linea audio. |
| generare una musica, musica IA, comporre una musica, musica di sottofondo | generare una musica |  | `concept:music_ai > control:AddAI` | Lo strumento Musica dei generatori IA (MusicGen): una musica da una descrizione, di pochi secondi, poi allungata. |
| effetto sonoro, effetti sonori, rumore di, foley | un effetto sonoro |  | `concept:sfx_ai > control:AddAI` | Lo strumento Effetti sonori dei generatori IA (Woosh): un suono (un urto, un animale, una macchina, un ambiente) da una descrizione e una durata. |
| forma d'onda, onda sonora | la forma d'onda di un suono | clip, suono, audio, linea | `concept:waveform` | Il disegno del suono sotto la striscia di immagini di una clip e sulle clip delle linee audio. |

## Velocità e tempo

| Termini | Significato | Contesto | Graph | Definizione |
|---|---|---|---|---|
| velocità, velocità di riproduzione, velocità della clip | la velocità di una clip |  | `proc:Speed` | L'effetto Speed: da 10 a 800 %, con chiavi (una rampa di velocità); la clip si allunga quando rallenta, il suo suono segue (o mantiene l'intonazione). |
| rallentatore, al rallentatore, rallentare, slow motion | il rallentatore |  | `unit:slow motion` | Speed sotto il 100 % (50 % per default): la clip più lenta e più lunga. |
| accelerato, accelerare, time-lapse, hyperlapse, velocizzare | l'accelerato |  | `unit:faster` | Speed sopra il 100 %: la clip più veloce e più corta. |
| accelerare, più veloce | un oggetto 3D che gira più veloce | 3D, logo, oggetto, giro, rotazione, gira, modello | `concept:spin_faster > action:edit_3d` | La rotazione continua di un modello 3D (gradi al secondo del suo modellatore) o il giro della sua clip resi più veloci. |
| rampa di velocità, rimappatura del tempo, velocità variabile | una velocità che cambia lungo la clip |  | `concept:speed_ramp > proc:Speed` | L'effetto Speed con più chiavi: la velocità passa da un valore all'altro lungo la clip. |
| mantenere l'intonazione, voce da scoiattolo, altezza del suono | mantenere l'intonazione del suono |  | `concept:keep_pitch > proc:Speed` | Opzione Mantieni l'intonazione del suono dell'effetto Speed: la voce mantiene la sua altezza quando la clip va più veloce o più lenta. |
| al contrario, riprodurre all'indietro, invertire, retromarcia | riprodurre una clip al contrario |  | `concept:reverse` | Non in 3Denlive: una clip si riproduce sempre in avanti. Un video invertito va fatto prima di importarlo. |
| fermo immagine, immagine congelata, congelare l'immagine | un fermo immagine |  | `concept:freeze_frame` | Non è una funzione a sé: il pulsante macchina fotografica del monitor aggiunge l'immagine del cursore del tempo all'elenco dei media come foto, poi messa su una linea per il tempo voluto. |
| timecode, codice temporale, orologio | l'orologio del tempo |  | `concept:timecode` | L'orologio del lettore: ore:minuti:secondi:centesimi del cursore del tempo, da digitare per andare a un tempo. |
| fotogrammi al secondo, fps, frequenza dei fotogrammi, cadenza | la frequenza dei fotogrammi |  | `concept:frame_rate` | Immagini al secondo di un video (24, 25, 30, 60); il render ha la sua; le copie di lavoro del monitor sono a 15. |
| fotogramma, frame, immagine | un'immagine di un video | successivo, precedente, al, secondo, primo, ultimo | `concept:frame` | Un'immagine di un video: un video mostra 24, 25, 30... fotogrammi al secondo. Le frecce del lettore avanzano di un fotogramma. |

## Testi, titoli e sottotitoli

| Termini | Significato | Contesto | Graph | Definizione |
|---|---|---|---|---|
| titolo, testo, didascalia, cartello, sottopancia, testo a schermo | un testo sulle immagini |  | `concept:title` | Un testo sopra le immagini: una clip di forme con un testo (pulsante forme dell'elenco dei media) su una linea più alta, con la sua profondità; o un testo 3D (modellatore 3D). |
| titolo, nome della linea, nome della traccia | il nome di una linea | linea, traccia, V1, V2, A1, rinominare | `concept:line_name` | Il titolo di una linea delle linee temporali (la sua testa): vuoto = il nome per posizione, V1, A1... |
| sottotitoli, sottotitolo, sottotitolazione, SRT, VTT, file di sottotitoli | sottotitoli |  | `proc:Subtitles` | L'effetto Subtitles: i testi di un file .srt / .vtt mostrati ai loro tempi sulla clip, il loro stile modificato come un testo. |
| trascrivere, trascrizione, sottotitoli automatici, riconoscimento vocale, generare sottotitoli, tradurre i sottotitoli | sottotitoli fatti dal parlato |  | `concept:transcription > control:AddAI` | Lo strumento Sottotitoli dei generatori IA: riconosce il parlato di un video o di un suono e scrive file .srt, nella sua lingua e tradotti in altre. |
| carattere, font, tipografia | il carattere di un testo |  | `concept:font` | Il carattere di un testo di una clip di forme, di sottotitoli o di un testo 3D; i caratteri usati vanno con il progetto (cartella Fonts). |
| disegnare, strumenti di disegno, editor di forme, annotare, freccia sull'immagine | disegnare forme sull'immagine |  | `concept:shapes_editor` | L'editor di forme (una clip di forme, o sul monitor quando la sua clip è selezionata): rettangoli, ellissi, frecce, testi, ognuno con la sua profondità, con chiavi nel tempo. |

## Stereoscopia (rilievo 3D)

| Termini | Significato | Contesto | Graph | Definizione |
|---|---|---|---|---|
| stereoscopia, stereoscopico, 3D stereo, stereo | la stereoscopia |  | `concept:stereoscopy` | Due viste, una per occhio, prese da due punti un po' distanti: il cervello vede il rilievo. 3Denlive monta queste coppie e le crea dal 2D. |
| parallasse, disparità, spostamento orizzontale tra le viste | la parallasse |  | `concept:parallax > proc:StereoAligner` | La distanza orizzontale tra la posizione di un punto nella vista sinistra e nella destra: nulla sul piano dello schermo, in un senso davanti, nell'altro dietro. |
| piano dello schermo, convergenza, parallasse zero, finestra stereo | il piano dello schermo |  | `proc:StereoAligner` | La profondità vista sullo schermo stesso: StereoAligner lo sposta (impostazione P); ciò che è più vicino esce dallo schermo, ciò che è più lontano va dietro. |
| davanti allo schermo, dietro lo schermo, uscire dallo schermo, effetto pop-out, dentro lo schermo | davanti o dietro lo schermo |  | `proc:StereoAligner` | Dove un'immagine è vista in profondità: StereoAligner sposta tutta l'immagine davanti o dietro il piano dello schermo. |
| uscire dallo schermo | un oggetto 3D che esce dallo schermo | 3D, logo, oggetto, modello, titolo | `concept:move_3d > action:edit_3d` | Un oggetto 3D portato in avanti (avanti del suo effetto Oggetti 3D): esce dallo schermo verso lo spettatore. |
| in avanti, verso lo spettatore, si avvicina allo spettatore, viene avanti | un oggetto 3D che viene verso lo spettatore | !3D, logo, oggetto, modello, titolo, statua, giro, rotazione | `concept:forward_3d > action:edit_3d` | Un oggetto 3D portato verso lo spettatore durante la sua clip (avanti del suo effetto Oggetti 3D, con chiavi), poi di nuovo al suo posto se chiesto; senza toccare i bordi dell'immagine se chiesto. |
| allineare le viste, allineamento, disallineamento verticale, spostamento verticale, rotazione tra le viste, allineamento automatico | allineare le due viste |  | `concept:alignment > proc:StereoAligner` | StereoAligner su ogni clip: toglie lo scarto verticale, la rotazione e la differenza di dimensione tra le viste sinistra e destra (pulsante di allineamento automatico). |
| affiancato, fianco a fianco, SBS, parallelo, visione parallela, half SBS, full SBS | viste affiancate |  | `value:Layout.parallel` | Un file stereo con la vista sinistra nella metà sinistra e la destra nella metà destra (parallelo); half SBS = ogni vista compressa a metà larghezza. |
| viste incrociate, visione incrociata, vista incrociata | viste incrociate |  | `value:Layout.crossed` | Un file stereo affiancato con la vista destra a sinistra (da vedere incrociando gli occhi). |
| anaglifo, rosso ciano, rosso-ciano, occhiali rosso ciano, occhiali 3D | un anaglifo |  | `value:Layout.anaglyph` | Un'immagine dove ogni vista tiene solo alcuni colori (rosso per l'occhio sinistro, ciano per il destro), vista con occhiali colorati; importata così, o fatta dal monitor e dal render (modi RC, Dubois...). |
| modalità di visualizzazione, visualizzazione in anaglifo, visualizzazione interlacciata, modalità TV 3D | come il monitor mostra il 3D |  | `concept:display_mode` | La modalità del monitor e del lettore a schermo intero: anaglifo (RC, Dubois...), affiancato, righe o colonne interlacciate, un occhio; il render sceglie i suoi formati a parte. |
| un file per occhio, due file, file sinistro e destro | un file per occhio |  | `value:Layout.left_right` | Un media stereo di due file, la vista sinistra in uno e la destra nell'altro. |
| sopra-sotto, top-bottom, over-under | viste una sopra l'altra |  | `concept:over_under` | Un file stereo con una vista sopra l'altra: non è una disposizione di importazione di 3Denlive (affiancato, incrociato, un file per occhio, anaglifo, MPO, JPS). |
| MPO, JPS, foto stereo, foto 3D | un file di foto stereo |  | `concept:stereo_photo` | MPO (due immagini in un file, dalle fotocamere 3D) e JPS (un JPEG di due viste): importati con la loro disposizione. |
| occhio sinistro, occhio destro, vista sinistra, vista destra, le due viste, viste | le viste degli occhi |  | `concept:views` | Le due immagini di un'immagine stereo; le sorgenti 2D hanno una vista, la conversione in 3D fa l'altra. |
| base stereo, interassiale, distanza tra gli occhi, distanza tra le camere | la distanza tra i due occhi |  | `concept:stereo_base` | La distanza tra le due camere di una coppia stereo: maggiore = più rilievo. Modelli 3D: la loro impostazione di profondità; scene 3D: il cursore B. |
| profondità, più rilievo, meno rilievo, 3D più forte, più 3D | la quantità di rilievo |  | `concept:depth_amount` | La forza del rilievo: un'immagine 2D convertita da Depthmap (la sua impostazione D), una coppia stereo da DepthmapStereo, un modello 3D dalla sua impostazione di profondità. |
| immagini fantasma, fantasmi, diafonia, ghosting, immagini doppie | le immagini fantasma di un anaglifo |  | `concept:ghosting > action:processor` | Ogni occhio vede un po' dell'altra vista attraverso gli occhiali: l'effetto ColorAdapter lo riduce per gli anaglifi. |
| violazione della finestra, violazione del bordo, finestra flottante, tagliato dal bordo | un oggetto davanti allo schermo tagliato dal bordo |  | `concept:window_violation` | Un oggetto fuori dallo schermo tagliato dal bordo del quadro affatica gli occhi: avanzare il piano dello schermo (StereoAligner) perché sia dietro lo schermo ai bordi. |
| affaticamento visivo, comfort visivo, mal di testa, budget di profondità, troppo 3D | il comfort del 3D |  | `concept:comfort` | Troppa parallasse, uno scarto verticale tra le viste o oggetti tagliati dai bordi affaticano gli occhi: meno rilievo, viste allineate, il piano dello schermo spostato. |

## Profondità e conversione in 3D

| Termini | Significato | Contesto | Graph | Definizione |
|---|---|---|---|---|
| convertire in 3D, conversione 2D-3D, passare in 3D, dare rilievo, mettere in rilievo, rilievo | convertire un'immagine 2D in 3D |  | `proc:Depthmap` | L'effetto Depthmap: una mappa di profondità della clip 2D (calcolata da Depth Anything V2) sposta i suoi pixel per fare la seconda vista; D = la quantità di rilievo. |
| mettere in 3D, rendere 3D | convertire un'immagine 2D in 3D | !foto, video, immagine, 2D, film, piatta | `proc:Depthmap` | Mettere in 3D una foto o un video 2D è l'effetto Depthmap (un oggetto o un testo 3D si fa nel modellatore 3D). |
| mappa di profondità, mappa Z, immagine di profondità | una mappa di profondità |  | `concept:depth_map > proc:Depthmap` | Un'immagine grigia dove il bianco è vicino e il nero lontano, una per vista; calcolata da Depth Anything V2 accanto al file del media (_3eDepthMap), o un media dell'utente. |
| cambiare la profondità di un video stereo, regolare il 3D di una coppia stereo, più profondità a un video 3D | cambiare la profondità di una coppia stereo |  | `concept:depth_stereo > action:processor` | L'effetto DepthmapStereo: dalle mappe di profondità delle due viste, rifà una coppia stereo con più o meno rilievo; ricolora anche un anaglifo. |
| ricolorare, ricolorare un anaglifo, colori di un anaglifo | restituire i colori di un anaglifo |  | `concept:recolorize > action:processor` | Opzione Ricolora di DepthmapStereo: ogni vista di un anaglifo importato riceve i colori che le mancano dall'altra vista. |
| buchi, disocclusione, riempimento dei buchi, riempire i buchi, inpainting, bordi stirati | i buchi di una conversione in 3D | 3D, conversione, profondità, bordi, oggetto, IA, interpolazione | `concept:hole_filling > action:processor` | Le parti dietro gli oggetti vicini che la seconda vista deve mostrare ma la sorgente non ha mai visto: riempite per interpolazione, o da un modello IA (pulsante Riempimento dei buchi di Depthmap / DepthmapStereo). |
| scena 3D, nuvola di punti, Gaussian splatting, gaussiane, muovere la camera in una foto, nuovo punto di vista | una scena 3D fatta da una foto |  | `concept:scene3d > action:processor` | Lo strumento Scena 3D dei generatori IA (Flash3D, Depth Pro, mappa di profondità) e l'effetto Scene3D: una foto o un video trasformati in una scena vista da una camera stereo che può muoversi. |

## Modelli 3D

| Termini | Significato | Contesto | Graph | Definizione |
|---|---|---|---|---|
| creare un oggetto 3D, fare un modello 3D, modellare | creare un modello 3D |  | `fn:new_3d_model` | Il pulsante cubo dell'elenco dei media apre il modellatore 3D: forme (cubo, sfera, cilindro, cono, toro, piramide, piano, tubo), testi estrusi, oggetti della libreria, texture; Salva aggiunge il modello all'elenco dei media. |
| modellatore 3D, modellatore, modificare il modello 3D, aprire il modellatore | il modellatore 3D |  | `fn:Media.edit_in_modeler` | La finestra dei modelli 3D: albero degli oggetti, Posizione / Rotazione / Scala, testo, texture, gruppo, camera, lampada, rotazione continua; la matita di un modello 3D nell'elenco dei media la riapre. |
| estrusione, estrudere, spessore del testo, testo spesso | lo spessore di un testo 3D |  | `concept:extrusion` | Un testo 3D sono le sue lettere spinte in profondità: il suo spessore nel modellatore (una riga di testo è alta 1). |
| texture, trama, materiale, superficie, finitura | la texture di un oggetto 3D |  | `concept:texture` | L'aspetto della superficie di un oggetto 3D: un colore, una texture della libreria (legni, metalli, pietre...), un'immagine o un video; per oggetto o per faccia (Texture... del modellatore). |
| texture | la texture di una clip di colore | sfondo, clip colore, piastrelle, motivo | `concept:texture_background` | Una clip di colore può essere una texture della libreria ripetuta (piastrelle), o un'immagine del disco. |
| piatto girevole, ruotare di continuo, girare sempre, rotazione continua, girare senza sosta | un modello 3D che gira sempre |  | `fn:Media.spin` | La rotazione continua di un modello 3D (gradi al secondo, nel suo modellatore): gira intorno al suo asse verticale finché durano le sue clip. |
| camera 3D, camera del modello, punto di vista, angolo di vista, orbita | la camera di un modello 3D |  | `concept:camera_3d` | La vista di un modello 3D (bersaglio, angolo, distanza) nel suo modellatore, e per chiave nell'effetto Oggetti 3D delle sue clip: libera, o su un asse. |
| libreria di oggetti 3D, oggetti 3D pronti, catalogo di oggetti | la libreria di oggetti 3D |  | `concept:object_library` | Nel modellatore, Aggiungi una forma > oggetti: 542 oggetti pronti (mobili, animali, veicoli, piante...) da mettere in un modello. |
| raggruppare, raggruppare gli oggetti, separare | raggruppare oggetti 3D | oggetti, 3D, modellatore, modello | `concept:group_3d` | Nel modellatore, gli oggetti raggruppati si muovono, ruotano e scalano insieme; Separa li divide. |

## Strumenti di IA

| Termini | Significato | Contesto | Graph | Definizione |
|---|---|---|---|---|
| generatore IA, strumenti IA, generare con l'IA, intelligenza artificiale | i generatori IA |  | `control:AddAI` | Il pulsante IA dell'elenco dei media: video, colorazione, maschera, gomma, scena 3D, musica, effetti sonori, remix, sottotitoli, doppiaggio; i modelli girano sul computer. |
| generare un video, video IA, testo in video, video da una descrizione, creare un video con l'IA | generare un video |  | `concept:text_to_video > control:AddAI` | Lo strumento Video dei generatori IA (Wan 2.2): un video da 1 a 5 s da una descrizione, eventualmente partendo da un'immagine; richiede una GPU NVIDIA o Apple Silicon. |
| animare una foto, dare vita a una foto, immagine in video, foto in video | animare una foto con l'IA |  | `concept:image_to_video > control:AddAI` | Lo strumento Video dei generatori IA con un'immagine di riferimento: il video parte da quell'immagine e la descrizione dice cosa si muove. |
| prompt, descrizione, istruzione | la descrizione data a un generatore |  | `concept:prompt` | Ciò che l'utente scrive a un generatore IA; per il video, un LLM la riscrive in un prompt inglese (mostrato a destra, modificabile). |
| assistente, assistente IA, chat, chatbot | l'assistente IA |  | `concept:assistant` | Il campo in basso a destra della finestra: una richiesta a parole, fatta dall'assistente nell'interfaccia, o una domanda risposta dalla documentazione. |

## Monitor e riproduzione

| Termini | Significato | Contesto | Graph | Definizione |
|---|---|---|---|---|
| monitor, anteprima, visualizzatore, finestra di anteprima | il monitor |  | `concept:monitor` | L'immagine al centro della finestra: il montaggio (o il media selezionato) al cursore del tempo, nel modo 3D scelto (anaglifo, affiancato...). |
| riprodurre, riproduzione, pausa, stop, riprodurre il montaggio | riprodurre il montaggio |  | `concept:playback` | I pulsanti sotto il monitor: riproduci, pausa, stop (ritorno all'inizio della riproduzione) o stop qui, passi di un'immagine o di qualche secondo. |
| schermo intero, a tutto schermo | il lettore a schermo intero |  | `concept:full_screen` | Il pulsante schermo intero del monitor: il montaggio riprodotto su tutto lo schermo (o un secondo schermo, una TV 3D) nel suo modo 3D. |
| istantanea, immagine fissa, esportare un fotogramma, salvare l'immagine, catturare un'immagine | un'immagine fissa del montaggio |  | `concept:snapshot` | Il pulsante macchina fotografica del monitor: l'immagine al cursore del tempo con la qualità del render, aggiunta all'elenco dei media (le due viste affiancate, o l'anaglifo del monitor). |
| screenshot, cattura dello schermo, copiare lo schermo, copiare la finestra | una copia dello schermo |  | `concept:screen_copy` | Il pulsante di copia della barra principale: il monitor, la finestra o lo schermo copiato negli appunti (Ctrl+Maiusc+C). |
| qualità dell'anteprima, risoluzione di lavoro, risoluzione dell'anteprima | la risoluzione del monitor |  | `concept:work_resolution` | La risoluzione a cui calcola il monitor (DVD 576 righe per default), nelle impostazioni o nel monitor; il render ha la sua. |

## Render, formati, montaggi

| Termini | Significato | Contesto | Graph | Definizione |
|---|---|---|---|---|
| render, renderizzare, esportare, esportare il video, renderizzare il video, generare il video, video finale | renderizzare il montaggio in un file video |  | `control:Render` | Il pulsante Render della barra principale: il montaggio calcolato con la qualità del render in un video (formati paralleli, incrociati, anaglifi, un occhio...), con una pagina web per riprodurlo. |
| anaglifo, anaglifi, affiancato, parallelo, incrociato, viste incrociate, un occhio, occhio sinistro, occhio destro, Dubois | un formato 3D del render | !render, renderizzare, esportare, file video, uscita | `concept:render_format > control:Render` | I formati del render, scelti con caselle della sua finestra, tutti in un passaggio: _P parallelo (affiancato), _X incrociato, _A e _Dubois anaglifi, _Left e _Right un occhio. |
| esportare, esportare l'immagine, esportare una foto | un'immagine fissa | !immagine, foto, fotogramma | `concept:snapshot` | Esportare un'immagine è il pulsante macchina fotografica del monitor (un'immagine fissa del montaggio al cursore del tempo), non il render di un video. |
| formato di uscita, formato video, contenitore, mp4, formato del file | il formato del file renderizzato |  | `concept:output_format` | Il render scrive MP4 (H.264, o H.265 in HDR) o una sequenza di immagini; le disposizioni 3D si scelgono con caselle (_P parallelo, _X incrociato, _A e _Dubois anaglifi, _Left, _Right). |
| codec, H.264, H.265, HEVC, codificatore, compressione, bitrate, qualità video | come è codificato il video |  | `concept:codec` | Il render codifica in H.264 (H.265 in HDR); la sua "Qualità video" regola la compressione; gli anaglifi possono tenere i colori a piena risoluzione (4:4:4). |
| risoluzione, dimensione del video, 1080p, 720p, 4K, full HD, HD | la dimensione delle immagini |  | `concept:resolution` | Il numero di righe delle immagini: la qualità del render (render) e la risoluzione di lavoro (monitor) si regolano a parte; 576 (DVD) per default per il monitor. |
| rapporto d'aspetto, formato dell'immagine, 16:9, 4:3, 9:16, verticale, orizzontale, video verticale | il rapporto dell'immagine |  | `concept:aspect_ratio` | Il rapporto larghezza / altezza dell'uscita; un montaggio verticale si sceglie nelle impostazioni dell'uscita; un media si ruota con le rotazioni del suo pannello. |
| sequenza di immagini, sequenza PNG, immagini una per una | un render in immagini |  | `concept:image_sequence` | Il render può scrivere un'immagine per fotogramma invece di un video (senza suono). |
| pagina web, lettore HTML, lettore stereo, pagina per guardare | la pagina fatta con un render |  | `concept:html_player` | Ogni video renderizzato riceve una pagina .html accanto, che lo riproduce in tutti i modi 3D in un browser. |
| renderizzare la selezione, renderizzare una parte, esportare una parte, renderizzare l'intervallo, video delle clip selezionate | renderizzare una parte del montaggio |  | `concept:range_clip` | Il pulsante videocamera del monitor: l'intervallo di tempo (o le clip selezionate sole) renderizzato in una clip aggiunta all'elenco dei media; la finestra di render può anche renderizzare solo l'intervallo. |
| montaggio, sequenza, sequenza annidata, sotto-montaggio, clip composta | un montaggio del progetto |  | `concept:montage` | Un progetto contiene più montaggi (l'elenco sotto l'elenco dei media): ognuno le sue linee del tempo; un montaggio renderizzato può essere messo come clip in un altro (annidato). |

## HDR

| Termini | Significato | Contesto | Graph | Definizione |
|---|---|---|---|---|
| HDR, alta gamma dinamica, HLG, PQ, HDR10, Dolby Vision | un'alta gamma dinamica |  | `concept:hdr` | Immagini la cui luce supera il bianco di uno schermo normale (video HLG, PQ / HDR10, foto HEIC / AVIF con gain map); lette, calcolate (virgola mobile) e renderizzate in HDR quando i modi sono in HDR. |
| SDR, gamma dinamica standard, schermo normale | una gamma di luce ordinaria |  | `concept:sdr` | La luce di uno schermo normale, al massimo il bianco; una sorgente HDR vi è riportata dalla sigmoide predefinita (o dall'effetto compressione HDR). |
| tone mapping, compressione HDR, convertire HDR in SDR, luci troppo forti | l'effetto compressione HDR |  | `concept:tone_mapping > action:processor` | L'effetto Compressione HDR della cartella Colori: una sigmoide (contrasto, medio, bianco) che riporta la luce di una clip HDR a un'uscita SDR. |
