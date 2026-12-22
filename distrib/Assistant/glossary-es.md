# Glosario (español)

Las palabras de la edición de vídeo que un usuario puede escribir, y lo que significan en 3Denlive.
- Leído por el asistente IA (grafo de conocimiento): el sentido de las palabras de una petición, y las definiciones de las respuestas de la ayuda.
- Una fila = un significado de sus términos. Un término de varios significados tiene varias filas: el significado habitual primero, luego los otros.
- Contexto: las palabras que hacen más probable ese significado cuando están en la petición.
- Graph: la cosa de la aplicación que es ese significado (un control, un ajuste, un efecto, una acción), o una noción `concept:<id>`; `concept:<id> > <cosa>` = la noción la hace esa cosa. La columna se llama "Graph" en todos los idiomas.
- Editable: una fila añadida o cambiada se lee en la petición siguiente.

## Proyecto y archivos

| Términos | Significado | Contexto | Graph | Definición |
|---|---|---|---|---|
| proyecto, archivo de proyecto, archivo .3De | el proyecto |  | `concept:project` | El archivo .3De que contiene el trabajo: sus medios, sus líneas de tiempo, sus clips y efectos, sus montajes. Se guarda, se abre, se empaqueta en zip. |
| nuevo proyecto, crear un proyecto, empezar un proyecto | un nuevo proyecto |  | `fn:new_project` | Un proyecto vacío: Guardar le da su nombre y su carpeta (por defecto una carpeta nueva con ese nombre). |
| guardar, guardar el proyecto, salvar | guardar el proyecto |  | `control:SaveProject` | Escribe el archivo del proyecto. La primera vez, la ventana de guardado pide su nombre y su carpeta. |
| grabar la pantalla, grabación de pantalla, grabar la aplicación | grabar la pantalla | pantalla, aplicación, ventana | `concept:screen_recording` | Filma la ventana principal de 3Denlive en un vídeo (botón de copia de la barra principal, Ctrl+Mayús+R). No graba sonido: 3Denlive no graba micrófono. |
| guardar como, guardar con otro nombre, guardar una copia | guardar con otro nombre |  | `fn:save_project_as` | Guarda el proyecto con otro nombre o en otra carpeta; los medios fuera de su carpeta pueden copiarse con él. |
| abrir, abrir un proyecto, reabrir | abrir un proyecto | proyecto, archivo, .3De | `control:OpenProject` | Abre un proyecto: la ventana de los proyectos encontrados (los más recientes primero), o un archivo .3De elegido. |
| empaquetar, empaquetar el proyecto, archivar el proyecto | empaquetar el proyecto |  | `concept:pack_project` | Pone el proyecto y todos sus archivos (medios, mapas de profundidad, renders de montajes, fuentes) en un zip, para moverlo o enviarlo. |
| carpeta del proyecto, reunir los archivos, recopilar los archivos | la carpeta del proyecto |  | `concept:project_folder` | La carpeta del archivo .3De. Los medios están mejor dentro: 3Denlive propone copiar allí un archivo importado, y mover o copiar los archivos de fuera cuando la carpeta cambia. |
| importar, importar un archivo, añadir un archivo, cargar un archivo | importar un archivo | archivo, vídeo, foto, sonido, carpeta, disco | `action:add_media` | Añade un archivo del disco (vídeo, foto, sonido, escena 3D) a la lista de medios, con su disposición estéreo; todavía no está en las líneas de tiempo. |
| deshacer, deshacer el último cambio, volver atrás | deshacer el último cambio | cambio, último, error | `action:undo` | Botón Deshacer a la derecha de Renderizar (Ctrl+Z, Cmd+Z en macOS): el proyecto como estaba antes del último cambio; Rehacer lo devuelve. |
| rehacer | rehacer lo deshecho |  | `fn:redo` | Botón Rehacer (Mayús+Ctrl+Z): devuelve el cambio deshecho. |
| proxy, copia de trabajo, clip proxy | una copia de trabajo |  | `concept:proxy` | Una copia más ligera de un vídeo (resolución de trabajo, 15 imágenes por segundo) que 3Denlive hace sola en la carpeta WorkCache para el monitor; el render lee el original. |
| ajustes, preferencias, configuración, opciones | los ajustes de la aplicación | aplicación, idioma, resolución, modelo | `concept:settings` | El botón de ajustes de la barra principal: idioma, resoluciones de trabajo y de render, SDR / HDR, el modelo IA del asistente, las imágenes preparadas de antemano. |
| demo, demos, proyecto de demostración, proyecto de ejemplo | las demos |  | `concept:demos` | El primer botón de la barra principal muestra la página de demos del sitio; sus botones Proyecto descargan un proyecto de demostración y lo abren. |

## Biblioteca y medios

| Términos | Significado | Contexto | Graph | Definición |
|---|---|---|---|---|
| biblioteca, lista de medios, contenedor, mediateca | la lista de medios |  | `concept:media_list` | La lista arriba a la izquierda de la ventana: todos los medios del proyecto (archivos, clips de color, formas, modelos 3D, renders de montajes). Un medio allí no está en el montaje mientras no tenga un clip en una línea. |
| medio, fuente, metraje, brutos, material | un medio |  | `concept:media` | Una cosa de la lista de medios: un vídeo, una foto, un sonido, un clip de color, un clip de formas, un modelo 3D, una escena 3D. Sus clips son sus colocaciones en las líneas de tiempo. |
| vídeo, video, película, archivo de vídeo, grabación | un vídeo |  | `kind:video` | Un archivo de vídeo de la lista de medios (mp4, mov, mkv, webm...), 2D o estéreo, con su sonido. |
| foto, fotografía, imagen fija | una foto |  | `kind:image` | Un archivo de imagen fija de la lista de medios (jpg, png, webp, heic, avif...), 2D, o estéreo (MPO, JPS, lado a lado, un archivo por ojo). |
| imagen | la imagen mostrada |  | `concept:picture` | Lo que muestra un clip en un instante, o la imagen entera del montaje en el monitor; no necesariamente una foto. |
| sonido, audio, música, canción, voz, banda sonora, archivo de audio | un sonido |  | `kind:sound` | Un archivo de sonido de la lista de medios (wav, mp3, m4a...), puesto en una línea de audio; un vídeo lleva también su propio sonido. |
| clip de color, color sólido, fondo liso, color plano | un clip de color |  | `kind:color background` | Un medio hecho en 3Denlive (botón paleta de la lista de medios): un color liso, una textura de dos colores o una imagen repetida, que llena el cuadro. |
| fondo, fondo de color | un fondo bajo las imágenes | color, negro, blanco, azul, rojo, verde, añade, pon | `action:add_background` | Un clip de color en la línea de vídeo más baja V1, debajo de todos los demás clips, tan largo como el montaje; se añade una línea nueva debajo cuando V1 tiene clips. |
| al fondo, fondo | al fondo, detrás (profundidad) | pantalla, profundidad, detrás, lejos, relieve, 3D | `concept:at_the_back` | Más lejos del espectador en la profundidad 3D: detrás del plano de la pantalla (StereoAligner), o un objeto 3D alejado. |
| modelo 3D, objeto 3D, texto 3D, título 3D, logo 3D | un modelo 3D |  | `kind:3D model` | Un medio hecho en el modelador 3D de 3Denlive (botón cubo de la lista de medios): formas, textos extruidos, objetos de la biblioteca, con texturas; visto en relieve, puede girar. |
| formas, dibujo, formas vectoriales, flecha, rectángulo, círculo, elipse | un clip de formas |  | `kind:shapes` | Un medio de formas vectoriales y textos dibujados en 3Denlive (botón formas de la lista de medios), cada una con una profundidad; editado en el editor de formas o en el monitor. |
| miniatura, tira de imágenes | una miniatura |  | `concept:thumbnail` | La pequeña imagen de un medio en las listas, y la tira de imágenes dibujada en los clips de las líneas de tiempo. |
| propiedades, metadatos, panel del medio, renombrar un medio | el panel de un medio |  | `concept:media_panel` | Un clic en un medio de la lista muestra su panel: ancho, rotación, nombre, sus clips en los montajes, los medios que usa, sus metadatos (EXIF, códecs). |

## Líneas de tiempo, líneas y clips

| Términos | Significado | Contexto | Graph | Definición |
|---|---|---|---|---|
| línea de tiempo, líneas de tiempo, timeline | las líneas de tiempo |  | `concept:timeline` | La parte de abajo de la ventana: las líneas V1, V2... (imágenes) y A1, A2... (sonidos) con sus clips a lo largo del tiempo; lo que muestran es el montaje. |
| pista, línea, capa | una línea de las líneas de tiempo |  | `concept:line` | Una línea de las líneas de tiempo: V1, V2... llevan imágenes (V1 abajo, una línea más alta se dibuja encima de las más bajas), A1, A2... llevan sonidos. |
| pista, pista de audio | una pista de audio de un archivo | idioma, archivo, flujo, multipista | `concept:audio_stream` | Uno de los flujos de sonido de un archivo (un idioma, una pista de un remix): elegido con el efecto TrackMixer, añadido solo al clip de un archivo de varios flujos. |
| pista de vídeo, línea de vídeo | una línea de vídeo |  | `concept:video_line` | Una línea de imágenes V1, V2...: las líneas más altas se dibujan encima de las más bajas (V1 abajo); un clip de vídeo allí lleva también su sonido. |
| pista de audio, línea de audio, pista de sonido | una línea de audio |  | `concept:audio_line` | Una línea de sonidos A1, A2... bajo las líneas de vídeo: solo archivos de sonido; todas las líneas se mezclan. |
| añadir una pista, nueva pista, añadir una línea, nueva línea, otra pista | añadir una línea |  | `fn:new_line` | Los botones de añadir línea de las líneas de tiempo: una línea nueva justo encima de la línea seleccionada de su tipo (si no, arriba); las líneas se renombran. |
| clip, plano, toma | un clip |  | `concept:clip` | Una colocación de un medio en una línea de las líneas de tiempo: su inicio, su fin, la parte del medio que muestra, sus fundidos y sus efectos. Un medio puede tener varios clips. |
| escena, secuencia | una escena |  | `concept:scene` | Una parte de una película: uno o varios clips que se siguen. |
| cabezal, cabezal de reproducción, cursor, cursor de tiempo | el cursor de tiempo |  | `concept:time_cursor` | La marca rosa del tiempo en la regla de las líneas de tiempo y del monitor: la imagen mostrada, el tiempo donde se corta un clip, se añade una clave. |
| regla, regla de tiempo | la regla |  | `concept:ruler` | La escala del tiempo encima de las líneas y bajo el monitor; un clic allí mueve el cursor de tiempo. |
| inicio, comienzo, tiempo de inicio, empieza en | el inicio del clip en su línea |  | `control:ClipStartTime` | Campo Inicio del panel del clip: el tiempo donde el clip empieza en su línea; cambiarlo mueve el clip, no su contenido. |
| inicio, comienzo | el inicio del montaje | montaje, película, proyecto, reproducción | `concept:montage_start` | El tiempo 0 del montaje: el botón de dos flechas negras a la izquierda del reloj pone allí el cursor de tiempo. |
| tiempo final, termina en, punto de salida | el fin del clip en su línea |  | `control:ClipEndTime` | Campo Fin del panel del clip: el tiempo donde el clip termina en su línea; un fin más temprano acorta el clip. |
| duración, longitud, dura | la duración del clip |  | `control:ClipDuration` | Campo Duración del panel del clip: cuánto dura el clip en su línea; su fin sigue. |
| desplazamiento, desfase, punto de entrada, saltar el inicio del medio | la parte del medio que muestra el clip |  | `control:ClipShift` | Campo Desplazamiento del panel del clip: dónde en su medio empieza el clip (segundos saltados); el clip queda en su sitio y muestra otra parte del medio. |
| clips vinculados, clips gemelos, grupo, clips agrupados | clips vinculados |  | `concept:linked_clips` | Clips que se mueven juntos (las dos vistas de un medio estéreo de dos archivos, un clip de mapa de profundidad); Desvincular en el panel del clip los separa. Varios clips seleccionados con Mayús se mueven juntos. |
| zona, rango de tiempo, intervalo de tiempo, rango seleccionado | un rango de tiempo |  | `concept:time_range` | Una parte del tiempo elegida con la herramienta de rango (icono reloj, o Mayús + arrastrar en la regla): la reproducción se para en su fin, el render puede renderizar solo él, el botón cámara de vídeo hace un clip de él. |
| ajuste, imán, magnetismo, magnético | el ajuste magnético |  | `concept:snap` | Un clip arrastrado se pega a los bordes de los otros clips y al cursor de tiempo cuando se acerca. |
| ocultar una pista, desactivar una pista, desactivar una línea, bloquear una pista | desactivar una línea |  | `concept:line_active` | La casilla de la cabeza de una línea apaga sus imágenes y su sonido; el icono de sonido elige su sonido (vídeo izquierdo, vídeo derecho, mudo). 3Denlive no tiene bloqueo de líneas. |
| hueco, espacio vacío, vacío | un hueco entre clips |  | `concept:gap` | Un tiempo sin clip en una línea: se ven las líneas de abajo, negro si no hay. Borrar un clip deja un hueco; 3Denlive no tiene borrado con desplazamiento: seleccionar los clips de después (herramienta de las líneas de tiempo) y moverlos. |
| marcador, guía, marca | un marcador |  | `concept:markers` | 3Denlive no tiene marcadores: un rango de tiempo, las claves de un efecto o el cursor de tiempo marcan un tiempo. |
| duplicar, copiar un clip, copiar y pegar | duplicar un clip |  | `concept:duplicate` | Botón Duplicar en la línea de arriba del panel del clip: el mismo clip en la línea de arriba, al mismo tiempo (su sonido apagado); un medio puede también volver a ponerse en las líneas desde la lista de medios. |

## Cortar, acortar, mover, borrar

| Términos | Significado | Contexto | Graph | Definición |
|---|---|---|---|---|
| cortar, dividir, partir, trocear, cortar en dos | cortar un clip en dos en un tiempo |  | `control:CutAtPos` | Botón Cortar en la posición del panel del clip (o la herramienta de corte de las líneas de tiempo para todos los clips seleccionados): el clip se vuelve dos clips en el cursor de tiempo, los dos quedan en la línea. |
| acortar, cortar, reducir | acortar un clip por un extremo | primeros, últimos, inicio, final, corto, dejar, solo, limitar, quitar | `concept:trim > action:clip_time` | El clip sigue siendo un solo clip, más corto: su fin antes (Fin, Duración), o su inicio más adelante en su medio (Desplazamiento); "cortar los 2 primeros segundos", "dejar solo 10 segundos". |
| cortar, cortar el sonido, quitar el sonido | cortar el sonido | sonido, volumen, audio | `setting:Gain0` | El sonido del clip a 0 (efecto Volume, Gain 0), o la casilla de sonido del clip en su panel; la imagen queda. |
| corte, corte seco, corte directo | un corte entre dos planos | entre, planos, transición, sin, brusco | `concept:hard_cut` | Dos clips uno tras otro sin transición: la imagen cambia de golpe. En 3Denlive: el segundo clip empieza donde termina el primero, sin fundidos. |
| mover, desplazar, poner en otro sitio | mover un clip en el tiempo o a otra línea |  | `action:move_clip` | Cambia el lugar de un clip: su inicio en su línea (campo Inicio, o arrastrar), o su línea (botones Mover a la línea de arriba / abajo). Su contenido y su longitud quedan. |
| mover, colocar, posicionar, desplazar | mover la imagen dentro del cuadro | !esquina, cuadro, pequeña | `proc:Placer` | El efecto Placer: mueve y redimensiona la imagen de un clip dentro del cuadro (imagen en imagen), las líneas de abajo se ven alrededor. |
| mover, desplazar, acercar | mover un objeto 3D | espectador, cerca, adelante, cámara | `concept:move_3d > action:edit_3d` | Un objeto 3D movido en su escena por las claves de su efecto Objetos 3D (adelante / atrás hacia el espectador, su tamaño, su giro), no el lugar de su clip. |
| subir, línea de arriba, pista superior | subir el clip a la línea de arriba | línea, pista, arriba, V1, V2, V3 | `control:MoveClipUp` | Botón Mover a la línea de arriba del panel del clip: el clip va a la línea de arriba, al mismo tiempo. |
| subir, subir el volumen, más alto, subir el sonido | subir el volumen | sonido, volumen, música, voz, audio | `setting:Gain+` | El sonido del clip más fuerte: efecto Volume, Gain por encima de 100 %. |
| bajar, línea de abajo, pista inferior | bajar el clip a la línea de abajo | línea, pista, abajo, V1, V2 | `control:MoveClipDown` | Botón Mover a la línea de abajo del panel del clip: el clip va a la línea de abajo, al mismo tiempo. |
| bajar, bajar el volumen, más bajo, bajar el sonido | bajar el volumen | sonido, volumen, música, voz, audio | `setting:Gain-` | El sonido del clip más bajo: efecto Volume, Gain por debajo de 100 %. |
| bajar, bajar el brillo, bajar la luz | oscurecer | brillo, luz, imagen, oscura, clara | `setting:Brightness-` | La imagen más oscura: efecto BrightnessContrast, Brightness por debajo de 0. |
| borrar, eliminar, quitar, suprimir, borrar el clip | borrar un clip |  | `action:delete_clip` | Botón Borrar el clip del panel del clip (o Supr en las líneas de tiempo): el clip deja su línea, con sus clips vinculados; su medio queda en la lista de medios. |
| quitar, eliminar, borrar | quitar un efecto | @effect, efecto, filtro, corrección | `concept:remove_effect` | La papelera del título de un efecto en el panel de los procesadores del clip lo quita; su casilla solo lo desactiva. |
| borrar un objeto, eliminar un objeto, borrar una persona, quitar un objeto | borrar un objeto de la imagen | objeto, persona, gente, coche, cable, cartel | `concept:eraser > control:AddAI` | La herramienta Borrador de los generadores IA: delimitar los objetos con clics, seguidos por SAM 2.1 a lo largo del vídeo, luego rellenados por un modelo (o hechos transparentes). |
| borrado con desplazamiento, cerrar el hueco | borrar y cerrar el hueco |  | `concept:ripple` | No en 3Denlive: un clip borrado deja un hueco. Para cerrarlo: la herramienta que selecciona los clips después del cursor de tiempo, luego moverlos todos. |

## Fundidos y transiciones

| Términos | Significado | Contexto | Graph | Definición |
|---|---|---|---|---|
| fundido, fade | un fundido de un clip |  | `concept:fade > action:fade` | Un clip que aparece o desaparece poco a poco: su fundido de entrada al inicio, su fundido de salida al final (campos del panel del clip, en segundos), imagen y sonido juntos. |
| fundido de entrada, fundido de apertura, fundido desde negro, aparición gradual, aparece poco a poco, fade in | un fundido de entrada |  | `control:ClipFadeIn` | Campo Fundido de entrada del panel del clip: segundos durante los que el clip aparece a su inicio, desde lo que hay debajo (negro si no hay nada). |
| fundido de salida, fundido de cierre, fundido a negro, desaparición gradual, desaparece poco a poco, fade out | un fundido de salida |  | `control:ClipFadeOut` | Campo Fundido de salida del panel del clip: segundos durante los que el clip desaparece a su final; sin nada debajo, un fundido a negro. |
| fundido encadenado, encadenado, fundido cruzado, disolvencia, transición cruzada | un fundido encadenado entre dos clips |  | `concept:cross_fade > action:fade` | Un clip se transforma en el siguiente: el siguiente, en una línea de arriba, empieza antes del fin del otro (un solapamiento) con un fundido de entrada tan largo como el solapamiento (el otro puede tener fundido de salida). |
| solapamiento, solapar, superposición, superponerse | un solapamiento de dos clips |  | `concept:overlap` | Dos clips en dos líneas que suenan a la vez un momento: el inicio del de arriba está antes del fin del de abajo; con un fundido de entrada del de arriba, un fundido encadenado. |
| transición | una transición entre dos clips |  | `concept:transition > action:fade` | En 3Denlive las transiciones se hacen con los fundidos de clips que se solapan (fundido encadenado), o con el efecto Transparency y sus máscaras luma (cortinillas). |
| cortinilla, barrido, opacidad, transparencia, transparente | una cortinilla o la opacidad de un clip |  | `proc:Transparency` | El efecto Transparency: la opacidad de un clip, una máscara luma que lo hace aparecer o desaparecer en cortinilla (carpeta lumas), o un medio máscara (herramienta Máscara IA); con claves en el tiempo. |
| fundido de audio, fundido del sonido, fundido de la música | un fundido del sonido |  | `concept:audio_fade > action:fade` | Los fundidos de un clip actúan también sobre su sonido; un sonido en una línea de audio tiene su propio fundido de entrada / salida en su panel de clip. |

## Fotogramas clave y animación

| Términos | Significado | Contexto | Graph | Definición |
|---|---|---|---|---|
| fotograma clave, fotogramas clave, clave, keyframe | un fotograma clave |  | `control:KeyAdd` | Un valor de los ajustes de un efecto en un tiempo (la fila K de cada efecto, el botón + añade uno en el cursor de tiempo); entre dos claves los valores cambian poco a poco. |
| animación, animar | una animación |  | `concept:animation` | Un cambio a lo largo del tiempo: las claves de un efecto (un zoom, un movimiento, un color), el giro o el movimiento de un objeto 3D sobre su clip, la rotación continua de un modelo 3D. |
| interpolación, interpolar | los valores entre dos claves | clave, claves, entre | `concept:interpolation` | Entre dos claves los valores van linealmente de una a otra; antes de la primera clave y después de la última se quedan. |
| Ken Burns, efecto Ken Burns, zoom lento, paneo sobre una foto | un zoom y paneo lentos sobre una imagen |  | `proc:Placer` | El efecto Placer con dos claves: un tamaño y lugar de inicio, un tamaño y lugar de fin; la imagen se mueve y crece poco a poco entre ellas. |

## Efectos y composición

| Términos | Significado | Contexto | Graph | Definición |
|---|---|---|---|---|
| efecto, filtro, procesador, efecto de vídeo | un efecto de un clip |  | `concept:effect > action:processor` | Un procesador añadido a un clip (el + encima de los procesadores del clip): colores, imagen, composición, estéreo, sonido; actúa solo sobre ese clip, con sus ajustes y claves. |
| pila de efectos, efectos del clip, procesadores del clip | los efectos de un clip |  | `concept:effect_stack` | El panel de la derecha muestra los procesadores del clip seleccionado en su orden: cada uno trabaja sobre la imagen que le da el de arriba. |
| composición, superposición, superponer, sobreimpresión | poner imágenes encima de otras |  | `concept:composition` | Un clip en una línea más alta se dibuja encima de las más bajas; Placer lo hace más pequeño, Transparency o Chromakey dejan ver las líneas de abajo. |
| imagen en imagen, PiP, redimensionar, escalar, achicar | una imagen más pequeña colocada en el cuadro |  | `proc:Placer` | El efecto Placer: tamaño y lugar de la imagen de un clip en el cuadro, con claves; las líneas de abajo se ven alrededor. |
| zoom, hacer zoom, ampliar la imagen, agrandar | ampliar la imagen de un clip |  | `proc:Placer` | Placer con un tamaño por encima de 100 %: la imagen del clip más grande, sus bordes fuera del cuadro; con claves, un zoom en el tiempo. |
| zoom | el zoom del monitor | monitor, vista previa, ajustar, pantalla | `concept:monitor_zoom` | Los botones de zoom a la derecha del reproductor cambian solo cómo el monitor muestra el montaje, no el montaje. |
| zoom, agrandar | acercar un objeto 3D | 3D, logo, objeto, modelo, cámara | `concept:zoom_3d > action:edit_3d` | Un objeto 3D acercado (adelante de su efecto Objetos 3D) o agrandado (su escala), con claves sobre su clip. |
| recortar, encuadrar, recortar los bordes, cortar los bordes, girar la imagen, enderezar, nivelar el horizonte, inclinar | recortar o enderezar la imagen |  | `proc:Cropper` | El efecto Cropper: corta los bordes de la imagen (izquierda, derecha, arriba, abajo), la gira cualquier ángulo, la inclina. |
| recortar | acortar un clip | inicio, final, duración, primeros, últimos, clip | `concept:trim > action:clip_time` | El clip sigue siendo un solo clip, más corto: su fin antes (Fin, Duración), o su inicio más adelante en su medio (Desplazamiento). |
| girar el vídeo, girar la foto, rotar la foto, al revés, de lado | girar un medio 90 grados |  | `concept:rotate_media` | La rotación de un medio (su panel en la lista de medios, de 90 en 90 grados) para una foto o un vídeo grabado de lado; sus clips siguen. Otro ángulo: Cropper. |
| pantalla verde, croma, chroma key, cromakey, clave de color | quitar un fondo verde |  | `proc:Chromakey` | El efecto Chromakey: los píxeles de un color (verde, azul) se vuelven transparentes, se ven las líneas de abajo; Despill quita luego el tono verde de los bordes. |
| fondo verde, fondo azul | quitar un fondo verde | !quitar, eliminar, transparente, recortar, grabado, quita, elimina | `proc:Chromakey` | El efecto Chromakey: los píxeles del color del fondo se vuelven transparentes, se ven las líneas de abajo. |
| incrustado, incrustar | un objeto 3D incrustado en otro | tabla, madera, 3D, metal, piedra, mármol, base | `concept:inlay_3d` | En un modelo 3D, un objeto hundido en otro (un texto en una tabla): sus posiciones y grosores en el modelador 3D. |
| despill, derrame verde, reflejo verde, borde verde | quitar el tono verde tras un croma |  | `concept:despill > action:processor` | El efecto Despill, después de Chromakey: quita la luz verde (o azul) que el fondo dejó en los bordes del sujeto. |
| máscara, mate, rotoscopia, recortar un objeto, aislar un sujeto | una máscara de objetos |  | `concept:mask > control:AddAI` | La herramienta Máscara de los generadores IA: objetos delimitados con clics y seguidos por SAM 2.1, hechos un vídeo máscara; usado por el efecto Transparency de un clip. |
| marco, borde, marco decorativo | un marco decorativo alrededor de la imagen | alrededor, borde, decorativo | `proc:Framing` | El efecto Framing: un marco (una imagen de la carpeta frames) dibujado sobre los bordes del clip. |
| cuadro, fuera de cuadro, en el cuadro, encuadre | el cuadro de la imagen final | fuera, sale, entra, borde, bordes | `concept:output_frame` | El rectángulo de la imagen que hace el montaje: lo que sale de él no se ve; un objeto delante de la pantalla cortado por su borde molesta en 3D. |
| pixelar, pixelear, mosaico, difuminar una cara, ocultar una cara, censurar, anonimizar, pixelar una matrícula | ocultar una cara o una matrícula |  | `proc:Pixelize` | El efecto Pixelize: grandes bloques de color sobre una zona de la imagen (una cara, una matrícula), con claves para seguirla. |
| eliminar ruido, reducir ruido, suavizar, suavizado, piel suave, desenfoque, difuminar | suavizar la imagen, menos ruido |  | `proc:Smoothing` | El efecto Smoothing: suaviza las zonas planas y la piel, quita el ruido, conserva los bordes (filtro guiado). |
| desenfoque, difuminar | difuminar una cara para ocultarla | cara, matrícula, ocultar, censurar, anónimo | `proc:Pixelize` | El efecto Pixelize sobre la zona a ocultar, con claves para seguirla. |
| enfocar, nitidez, más nítido, borroso, desenfocado, más detalle | hacer la imagen más nítida |  | `proc:Sharpen` | El efecto Sharpen: detalles más nítidos (máscara de enfoque); para una imagen un poco borrosa. |
| grano, grano de película, añadir grano, aspecto de cine | añadir grano de película |  | `proc:Grain` | El efecto Grain: añade un grano que se mueve como en la película. |
| grano | menos grano, menos ruido | menos, quitar, reducir, sin, demasiado | `proc:Smoothing` | El efecto Smoothing quita el ruido y el grano de una imagen. |
| viñeta, viñeteado, esquinas oscuras, oscurecer los bordes | oscurecer los bordes de la imagen |  | `proc:Vignette` | El efecto Vignette: las esquinas y los bordes de la imagen más oscuros. |
| distorsión de la lente, corrección de lente, ojo de pez, distorsión de barril, distorsión GoPro | corregir la distorsión de una lente |  | `concept:lens_correction > action:processor` | El efecto LensCorrection: endereza las líneas curvadas de una lente gran angular (ojo de pez, cámaras de acción). |
| script, guion, BeanShell | un efecto de script |  | `concept:scripter` | El efecto Scripter ejecuta un script BeanShell del usuario sobre las imágenes de un clip. |

## Colores y luz

| Términos | Significado | Contexto | Graph | Definición |
|---|---|---|---|---|
| corrección de color, etalonaje, gradación de color, etalonar | la corrección de color |  | `concept:color_correction > action:processor` | Cambiar los colores y la luz de un clip con sus efectos: BrightnessContrast, HueSaturation, ColorTemperature, ColorBalance, Vibrance, Curves. |
| brillo, luminosidad, exposición, luz | el brillo |  | `setting:Brightness` | Ajuste Brightness del efecto BrightnessContrast: 0 sin cambio, por encima más claro, por debajo más oscuro. |
| luz, iluminación, lámpara | la luz de una escena 3D | 3D, objeto, modelo, lámpara, escena, sombra | `concept:lamp` | La lámpara de un modelo 3D (sección Lámpara del modelador, y de las claves de sus clips): unida a la cámara, o colocada en la escena. |
| más brillante, más luminoso, aclarar, más claro, más clara, más luz | más claro |  | `setting:Brightness+` | BrightnessContrast, Brightness por encima de 0: la imagen más clara. |
| más oscuro, más oscura, oscurecer, menos luz, demasiado claro | más oscuro |  | `setting:Brightness-` | BrightnessContrast, Brightness por debajo de 0: la imagen más oscura. |
| claro, clara, pálido | un color claro de un material | !madera, color, tabla, textura, material, gris, azul, verde, roble, pino | `concept:light_color` | Un tono claro de un color o de un material (madera clara, azul claro): la textura o el color de un objeto, no el brillo de la imagen. |
| oscuro, oscura | un color oscuro de un material | !madera, color, tabla, textura, material, gris, azul, verde, nogal | `concept:dark_color` | Un tono oscuro de un color o de un material (madera oscura, azul oscuro): la textura o el color de un objeto. |
| contraste | el contraste |  | `setting:Contrast` | Ajuste Contrast del efecto BrightnessContrast: más contraste = oscuros más oscuros y claros más claros. |
| más contraste, más contrastado | más contraste |  | `setting:Contrast+` | BrightnessContrast, Contrast por encima de 1. |
| menos contraste, más plano | menos contraste |  | `setting:Contrast-` | BrightnessContrast, Contrast por debajo de 1. |
| gamma, brillo de los medios tonos | la gamma |  | `proc:BrightnessContrast` | Ajuste Gamma del efecto BrightnessContrast: aclara u oscurece los tonos medios, el negro y el blanco se conservan. |
| saturación, intensidad del color | la saturación |  | `setting:Saturation` | Ajuste Saturation del efecto HueSaturation: la fuerza de los colores; 0 = blanco y negro. |
| más saturado, más saturada, más colorido, colores más vivos, colores vivos | más saturado |  | `setting:Saturation+` | HueSaturation, Saturation por encima de 1: colores más fuertes. |
| menos saturado, desaturar, colores apagados, deslavado | menos saturado |  | `setting:Saturation-` | HueSaturation, Saturation por debajo de 1: colores más pálidos. |
| blanco y negro, monocromo, escala de grises, sin color | blanco y negro |  | `setting:Saturation0` | HueSaturation, Saturation 0: la imagen en tonos de gris. |
| tono, matiz, desplazar los colores, cambiar los colores, un solo color | el tono de los colores |  | `proc:HueSaturation` | El efecto HueSaturation: gira los tonos (Hue), la saturación y el brillo, de todos los colores o de un rango de colores. |
| balance de blancos, temperatura de color, temperatura | el balance de blancos |  | `proc:ColorTemperature` | El efecto ColorTemperature: Temperature en kelvin, 6500 sin cambio, por debajo más frío (más azul), por encima más cálido (más naranja). |
| más cálido, más cálida, cálido, más naranja, más amarillo, dorado | colores más cálidos |  | `setting:ColorTemperature_kelvin+` | ColorTemperature, Temperature por encima de 6500 K: más naranja. |
| más frío, más fría, frío, más azul, azulado, gélido | colores más fríos |  | `setting:ColorTemperature_kelvin-` | ColorTemperature, Temperature por debajo de 6500 K: más azul. |
| balance de color, dominante, dominante de color, tinte, sombras, medios tonos, luces, tinte verde, tinte magenta | los colores de sombras, medios tonos y luces |  | `proc:ColorBalance` | El efecto ColorBalance: desplaza los colores de las sombras, los medios tonos y las luces por separado (una dominante quitada, un look). |
| intensidad, vibración, colores más vivos, más vida | la intensidad |  | `proc:Vibrance` | El efecto Vibrance: refuerza los colores apagados más que los fuertes, los tonos de piel conservados. |
| curvas, curva de tonos, look, preajuste, vintage, retro, película antigua, negativo, proceso cruzado | curvas de tonos y looks |  | `proc:Curves` | El efecto Curves: preajustes (vintage, negativo, proceso cruzado, contraste más fuerte...) o 3 puntos de una curva de tonos. 3Denlive no lee archivos LUT. |
| histograma, forma de onda, vectorscopio, desfile RGB, vúmetro, espectro | un análisis de la imagen o del sonido |  | `concept:scopes > action:processor` | Los efectos de la carpeta Monitor: no cambian nada, muestran un análisis de la imagen (Histogram, Waveform, Vectorscope, HdrCurve) o del sonido (AudioMeter, Spectrum) en su lugar entre los efectos del clip. |
| colorear, colorizar, colorización, dar color a una foto en blanco y negro | colorear una foto en blanco y negro |  | `concept:colorize > control:AddAI` | La herramienta Colorización de los generadores IA (DDColor): da colores a una foto en blanco y negro, su luz se conserva. |

## Sonido

| Términos | Significado | Contexto | Graph | Definición |
|---|---|---|---|---|
| volumen, ganancia, nivel de sonido | el volumen |  | `setting:Gain` | Ajuste Gain del efecto Volume: 100 % sin cambio, por encima más alto, 0 mudo. |
| más alto, más fuerte, subir el volumen, aumentar el volumen | más alto |  | `setting:Gain+` | Volume, Gain por encima de 100 %. |
| más bajo, más suave, bajar el volumen, reducir el volumen | más bajo |  | `setting:Gain-` | Volume, Gain por debajo de 100 %. |
| silenciar, mudo, sin sonido, quitar el sonido, silencio | silenciar |  | `setting:Gain0` | Volume, Gain 0 (o la casilla de sonido del panel del clip): el clip sin sonido, su imagen se conserva. |
| balance, paneo, panorámica, izquierda y derecha | el balance izquierda / derecha |  | `proc:Volume` | Ajuste Balance del efecto Volume: el sonido más a la izquierda o a la derecha. |
| normalizar, normalización, sonoridad, loudness, LUFS, mismo nivel | normalizar la sonoridad |  | `proc:Loudness` | El efecto Loudness: mide la sonoridad del clip (EBU R128) y la lleva a un nivel objetivo, para que los clips suenen igual. |
| ecualizador, ecualización, EQ, graves, agudos, medios, más graves | el ecualizador |  | `proc:Equalizer` | El efecto Equalizer: más o menos graves, medios y agudos. |
| de-esser, sibilancia, eses silbantes | suavizar las eses de las voces |  | `concept:deesser > action:processor` | El efecto DeEsser: suaviza las eses silbantes de una voz. |
| multipista, pistas de audio del archivo, idioma del audio, pista de idioma | las pistas de audio de un archivo |  | `concept:track_mixer > action:processor` | El efecto TrackMixer: un deslizador por pista de audio del archivo (idiomas, pistas de un remix), de 0 a 400 %. |
| separar las pistas, separación de pistas, stems, aislar la voz, quitar la voz, karaoke, remix, instrumental | separar los instrumentos y la voz |  | `concept:remix > control:AddAI` | La herramienta Remix de los generadores IA (Demucs): separa batería, bajo, voz y el resto de un sonido en pistas, escuchadas y guardadas como archivo multipista. |
| doblaje, doblar, voz traducida, voz en off en otro idioma | una voz traducida a otro idioma |  | `concept:dubbing > control:AddAI` | La herramienta Doblaje de los generadores IA: reconoce el habla, la traduce, la dice con una voz (nativa, o la voz de cada hablante), como un sonido para una línea de audio. |
| generar una música, música IA, componer una música, música de fondo | generar una música |  | `concept:music_ai > control:AddAI` | La herramienta Música de los generadores IA (MusicGen): una música a partir de una descripción, de unos segundos, luego alargada. |
| efecto de sonido, efectos de sonido, efecto sonoro, ruido de, foley | un efecto de sonido |  | `concept:sfx_ai > control:AddAI` | La herramienta Efectos de sonido de los generadores IA (Woosh): un sonido (un golpe, un animal, una máquina, un ambiente) a partir de una descripción y una duración. |
| forma de onda, onda sonora | la forma de onda de un sonido | clip, sonido, audio, línea | `concept:waveform` | El dibujo del sonido bajo la tira de imágenes de un clip y en los clips de las líneas de audio. |

## Velocidad y tiempo

| Términos | Significado | Contexto | Graph | Definición |
|---|---|---|---|---|
| velocidad, velocidad de reproducción, velocidad del clip | la velocidad de un clip |  | `proc:Speed` | El efecto Speed: de 10 a 800 %, con claves (una rampa de velocidad); el clip se alarga cuando va más lento, su sonido sigue (o mantiene su tono). |
| cámara lenta, a cámara lenta, ralentizar, ralentí | la cámara lenta |  | `unit:slow motion` | Speed por debajo de 100 % (50 % por defecto): el clip más lento y más largo. |
| cámara rápida, acelerar, acelerado, time-lapse, hyperlapse | la cámara rápida |  | `unit:faster` | Speed por encima de 100 %: el clip más rápido y más corto. |
| acelerar, más rápido | un objeto 3D que gira más rápido | 3D, logo, objeto, giro, rotación, gira, modelo | `concept:spin_faster > action:edit_3d` | La rotación continua de un modelo 3D (grados por segundo de su modelador) o el giro de su clip más rápidos. |
| rampa de velocidad, remapeo de tiempo, velocidad variable | una velocidad que cambia a lo largo del clip |  | `concept:speed_ramp > proc:Speed` | El efecto Speed con varias claves: la velocidad pasa de un valor a otro a lo largo del clip. |
| mantener el tono, voz de ardilla, tono del sonido | mantener el tono del sonido |  | `concept:keep_pitch > proc:Speed` | Opción Mantener el tono del sonido del efecto Speed: la voz conserva su altura cuando el clip va más rápido o más lento. |
| al revés, reproducir hacia atrás, invertir, marcha atrás | reproducir un clip al revés |  | `concept:reverse` | No en 3Denlive: un clip siempre se reproduce hacia adelante. Un vídeo invertido debe hacerse antes de importarlo. |
| congelar imagen, imagen congelada, fotograma congelado, congelar el fotograma | una imagen congelada |  | `concept:freeze_frame` | No es una función propia: el botón cámara de fotos del monitor añade la imagen del cursor de tiempo a la lista de medios como una foto, luego se pone en una línea el tiempo que se quiera. |
| código de tiempo, timecode, reloj | el reloj del tiempo |  | `concept:timecode` | El reloj del reproductor: horas:minutos:segundos:centésimas del cursor de tiempo, para escribir y ir a un tiempo. |
| fotogramas por segundo, fps, velocidad de fotogramas, cadencia | la cadencia de imágenes |  | `concept:frame_rate` | Imágenes por segundo de un vídeo (24, 25, 30, 60); el render tiene la suya; las copias de trabajo del monitor van a 15. |
| fotograma, cuadro, imagen | una imagen de un vídeo | siguiente, anterior, por, segundo, primer, último | `concept:frame` | Una imagen de un vídeo: un vídeo muestra 24, 25, 30... fotogramas por segundo. Las flechas del reproductor avanzan un fotograma. |

## Textos, títulos y subtítulos

| Términos | Significado | Contexto | Graph | Definición |
|---|---|---|---|---|
| título, texto, rótulo, cartela, intertítulo, faldón, texto en pantalla | un texto sobre las imágenes |  | `concept:title` | Un texto encima de las imágenes: un clip de formas con un texto (botón formas de la lista de medios) en una línea más alta, con su profundidad; o un texto 3D (modelador 3D). |
| título, nombre de la línea, nombre de la pista | el nombre de una línea | línea, pista, V1, V2, A1, renombrar | `concept:line_name` | El título de una línea de las líneas de tiempo (su cabeza): vacío = su nombre por posición, V1, A1... |
| subtítulos, subtítulo, subtitulado, SRT, VTT, archivo de subtítulos | subtítulos |  | `proc:Subtitles` | El efecto Subtitles: los textos de un archivo .srt / .vtt mostrados en sus tiempos sobre el clip, su estilo editado como un texto. |
| transcribir, transcripción, subtítulos automáticos, reconocimiento de voz, generar subtítulos, traducir los subtítulos | subtítulos hechos desde el habla |  | `concept:transcription > control:AddAI` | La herramienta Subtítulos de los generadores IA: reconoce el habla de un vídeo o un sonido y escribe archivos .srt, en su idioma y traducidos a otros. |
| fuente, tipografía, tipo de letra | la fuente de un texto |  | `concept:font` | La fuente de un texto de un clip de formas, de subtítulos o de un texto 3D; las fuentes usadas van con el proyecto (carpeta Fonts). |
| dibujar, herramientas de dibujo, editor de formas, anotar, flecha sobre la imagen | dibujar formas sobre la imagen |  | `concept:shapes_editor` | El editor de formas (un clip de formas, o en el monitor cuando su clip está seleccionado): rectángulos, elipses, flechas, textos, cada uno con su profundidad, con claves en el tiempo. |

## Estereoscopía (relieve 3D)

| Términos | Significado | Contexto | Graph | Definición |
|---|---|---|---|---|
| estereoscopía, estereoscópico, 3D estéreo, estéreo | la estereoscopía |  | `concept:stereoscopy` | Dos vistas, una para cada ojo, tomadas desde dos sitios un poco separados: el cerebro ve el relieve. 3Denlive edita esos pares y los hace a partir de 2D. |
| paralaje, disparidad, desplazamiento horizontal entre las vistas | el paralaje |  | `concept:parallax > proc:StereoAligner` | La separación horizontal entre el lugar de un punto en la vista izquierda y en la derecha: nula en el plano de la pantalla, en un sentido delante, en el otro detrás. |
| plano de la pantalla, convergencia, paralaje cero, ventana estéreo | el plano de la pantalla |  | `proc:StereoAligner` | La profundidad vista en la pantalla misma: StereoAligner lo mueve (ajuste P); lo más cercano sale de la pantalla, lo más lejano pasa detrás. |
| delante de la pantalla, detrás de la pantalla, salir de la pantalla, efecto de salida, dentro de la pantalla | delante o detrás de la pantalla |  | `proc:StereoAligner` | Dónde se ve una imagen en profundidad: StereoAligner mueve toda la imagen delante o detrás del plano de la pantalla. |
| salir de la pantalla | un objeto 3D que sale de la pantalla | 3D, logo, objeto, modelo, título | `concept:move_3d > action:edit_3d` | Un objeto 3D llevado hacia adelante (adelante de su efecto Objetos 3D): sale de la pantalla hacia el espectador. |
| hacia adelante, hacia delante, hacia el espectador, se acerca al espectador | un objeto 3D que viene hacia el espectador | !3D, logo, objeto, modelo, título, estatua, giro, rotación | `concept:forward_3d > action:edit_3d` | Un objeto 3D llevado hacia el espectador durante su clip (adelante de su efecto Objetos 3D, con claves), luego de vuelta a su sitio si se pide; sin tocar los bordes de la imagen si se pide. |
| alinear las vistas, alineación, desalineación vertical, desplazamiento vertical, rotación entre las vistas, alineación automática | alinear las dos vistas |  | `concept:alignment > proc:StereoAligner` | StereoAligner en cada clip: quita la separación vertical, la rotación y la diferencia de tamaño entre las vistas izquierda y derecha (botón de alineación automática). |
| lado a lado, uno al lado del otro, SBS, paralelo, visión paralela, medio SBS, SBS completo | vistas lado a lado |  | `value:Layout.parallel` | Un archivo estéreo con la vista izquierda en la mitad izquierda y la derecha en la mitad derecha (paralelo); medio SBS = cada vista comprimida a la mitad de su ancho. |
| vistas cruzadas, visión cruzada, vista cruzada | vistas cruzadas |  | `value:Layout.crossed` | Un archivo estéreo lado a lado con la vista derecha a la izquierda (para ver cruzando los ojos). |
| anaglifo, rojo cian, rojo-cian, gafas rojo cian, gafas 3D | un anaglifo |  | `value:Layout.anaglyph` | Una imagen donde cada vista guarda solo algunos colores (rojo para el ojo izquierdo, cian para el derecho), vista con gafas de colores; importada tal cual, o hecha por el monitor y el render (modos RC, Dubois...). |
| modo de visualización, modo de pantalla, ver en anaglifo, pantalla entrelazada, modo TV 3D | cómo el monitor muestra el 3D |  | `concept:display_mode` | El modo del monitor y del reproductor a pantalla completa: anaglifo (RC, Dubois...), lado a lado, líneas o columnas entrelazadas, un ojo; el render elige sus formatos aparte. |
| un archivo por ojo, dos archivos, archivos izquierdo y derecho | un archivo por ojo |  | `value:Layout.left_right` | Un medio estéreo de dos archivos, la vista izquierda en uno y la derecha en el otro. |
| arriba-abajo, superior-inferior, over-under, top-bottom | vistas una encima de la otra |  | `concept:over_under` | Un archivo estéreo con una vista encima de la otra: no es una disposición de importación de 3Denlive (lado a lado, cruzado, un archivo por ojo, anaglifo, MPO, JPS). |
| MPO, JPS, foto estéreo, foto 3D | un archivo de foto estéreo |  | `concept:stereo_photo` | MPO (dos imágenes en un archivo, de cámaras 3D) y JPS (un JPEG de dos vistas): importados con su propia disposición. |
| ojo izquierdo, ojo derecho, vista izquierda, vista derecha, las dos vistas, vistas | las vistas de los ojos |  | `concept:views` | Las dos imágenes de una imagen estéreo; las fuentes 2D tienen una vista, la conversión a 3D hace la otra. |
| base estéreo, distancia interaxial, separación de los ojos, separación de las cámaras | la distancia entre los dos ojos |  | `concept:stereo_base` | La distancia entre las dos cámaras de un par estéreo: mayor = más relieve. Modelos 3D: su ajuste de profundidad; escenas 3D: el deslizador B. |
| profundidad, más relieve, menos relieve, 3D más fuerte, más 3D | la cantidad de relieve |  | `concept:depth_amount` | La fuerza del relieve: una imagen 2D convertida por Depthmap (su ajuste D), un par estéreo por DepthmapStereo, un modelo 3D por su ajuste de profundidad. |
| imágenes fantasma, fantasmas, diafonía, ghosting, imágenes dobles | las imágenes fantasma de un anaglifo |  | `concept:ghosting > action:processor` | Cada ojo ve un poco de la otra vista a través de las gafas: el efecto ColorAdapter lo reduce para los anaglifos. |
| violación de ventana, violación de borde, ventana flotante, cortado por el borde | un objeto delante de la pantalla cortado por el borde |  | `concept:window_violation` | Un objeto fuera de la pantalla cortado por el borde del cuadro cansa la vista: adelantar el plano de la pantalla (StereoAligner) para que quede detrás de la pantalla en los bordes. |
| fatiga visual, confort visual, dolor de cabeza, presupuesto de profundidad, demasiado 3D | el confort del 3D |  | `concept:comfort` | Demasiado paralaje, una separación vertical entre las vistas u objetos cortados por los bordes cansan la vista: menos relieve, vistas alineadas, el plano de la pantalla movido. |

## Profundidad y conversión a 3D

| Términos | Significado | Contexto | Graph | Definición |
|---|---|---|---|---|
| convertir a 3D, conversión 2D a 3D, pasar a 3D, dar relieve, poner en relieve, relieve | convertir una imagen 2D a 3D |  | `proc:Depthmap` | El efecto Depthmap: un mapa de profundidad del clip 2D (calculado por Depth Anything V2) desplaza sus píxeles para hacer la segunda vista; D = la cantidad de relieve. |
| poner en 3D, hacer 3D | convertir una imagen 2D a 3D | !foto, vídeo, imagen, 2D, película, plana | `proc:Depthmap` | Poner en 3D una foto o un vídeo 2D es el efecto Depthmap (un objeto o un texto 3D se hace en el modelador 3D). |
| mapa de profundidad, mapa Z, imagen de profundidad | un mapa de profundidad |  | `concept:depth_map > proc:Depthmap` | Una imagen gris donde el blanco está cerca y el negro lejos, una por vista; calculada por Depth Anything V2 junto al archivo del medio (_3eDepthMap), o un medio del usuario. |
| cambiar la profundidad de un vídeo estéreo, ajustar el 3D de un par estéreo, más profundidad en un vídeo 3D | cambiar la profundidad de un par estéreo |  | `concept:depth_stereo > action:processor` | El efecto DepthmapStereo: a partir de los mapas de profundidad de las dos vistas, rehace un par estéreo con más o menos relieve; también recolorea un anaglifo. |
| recolorear, recolorear un anaglifo, colores de un anaglifo | devolver los colores de un anaglifo |  | `concept:recolorize > action:processor` | Opción Recolorear de DepthmapStereo: cada vista de un anaglifo importado recibe los colores que le faltan desde la otra vista. |
| huecos, desoclusión, relleno de huecos, rellenar los huecos, inpainting, bordes estirados | los huecos de una conversión a 3D | 3D, conversión, profundidad, bordes, objeto, IA, interpolación | `concept:hole_filling > action:processor` | Las partes detrás de los objetos cercanos que la segunda vista debe mostrar pero la fuente nunca vio: rellenadas por interpolación, o por un modelo IA (botón Relleno de huecos de Depthmap / DepthmapStereo). |
| escena 3D, nube de puntos, Gaussian splatting, gaussianas, mover la cámara en una foto, nuevo punto de vista | una escena 3D hecha desde una foto |  | `concept:scene3d > action:processor` | La herramienta Escena 3D de los generadores IA (Flash3D, Depth Pro, mapa de profundidad) y el efecto Scene3D: una foto o un vídeo convertidos en una escena vista por una cámara estéreo que puede moverse. |

## Modelos 3D

| Términos | Significado | Contexto | Graph | Definición |
|---|---|---|---|---|
| crear un objeto 3D, hacer un modelo 3D, modelar | crear un modelo 3D |  | `fn:new_3d_model` | El botón cubo de la lista de medios abre el modelador 3D: formas (cubo, esfera, cilindro, cono, toro, pirámide, plano, tubo), textos extruidos, objetos de la biblioteca, texturas; Guardar añade el modelo a la lista de medios. |
| modelador 3D, modelador, editar el modelo 3D, abrir el modelador | el modelador 3D |  | `fn:Media.edit_in_modeler` | La ventana de los modelos 3D: árbol de objetos, Posición / Rotación / Escala, texto, textura, grupo, cámara, lámpara, giro continuo; el lápiz de un modelo 3D en la lista de medios la vuelve a abrir. |
| extrusión, extruir, grosor del texto, texto grueso | el grosor de un texto 3D |  | `concept:extrusion` | Un texto 3D son sus letras empujadas en profundidad: su grosor en el modelador (una línea de texto mide 1 de alto). |
| textura, material, superficie, acabado | la textura de un objeto 3D |  | `concept:texture` | El aspecto de la superficie de un objeto 3D: un color, una textura de la biblioteca (maderas, metales, piedras...), una imagen o un vídeo; por objeto o por cara (Textura... del modelador). |
| textura | la textura de un clip de color | fondo, clip de color, baldosas, patrón | `concept:texture_background` | Un clip de color puede ser una textura de la biblioteca repetida (baldosas), o una imagen del disco. |
| plato giratorio, girar sin parar, girar todo el tiempo, rotación continua, girar continuamente | un modelo 3D que gira todo el tiempo |  | `fn:Media.spin` | La rotación continua de un modelo 3D (grados por segundo, en su modelador): gira alrededor de su eje vertical mientras duran sus clips. |
| cámara 3D, cámara del modelo, punto de vista, ángulo de vista, órbita | la cámara de un modelo 3D |  | `concept:camera_3d` | La vista de un modelo 3D (objetivo, ángulo, distancia) en su modelador, y por clave en el efecto Objetos 3D de sus clips: libre, o en un eje. |
| biblioteca de objetos 3D, objetos 3D ya hechos, catálogo de objetos | la biblioteca de objetos 3D |  | `concept:object_library` | En el modelador, Añadir una forma > objetos: 542 objetos ya hechos (muebles, animales, vehículos, plantas...) para poner en un modelo. |
| agrupar, agrupar los objetos, desagrupar | agrupar objetos 3D | objetos, 3D, modelador, modelo | `concept:group_3d` | En el modelador, los objetos agrupados se mueven, giran y escalan juntos; Desagrupar los separa. |

## Herramientas de IA

| Términos | Significado | Contexto | Graph | Definición |
|---|---|---|---|---|
| generador IA, herramientas IA, generar con IA, inteligencia artificial | los generadores IA |  | `control:AddAI` | El botón IA de la lista de medios: vídeo, colorización, máscara, borrador, escena 3D, música, efectos de sonido, remix, subtítulos, doblaje; los modelos funcionan en el ordenador. |
| generar un vídeo, vídeo IA, texto a vídeo, vídeo a partir de una descripción, crear un vídeo con IA | generar un vídeo |  | `concept:text_to_video > control:AddAI` | La herramienta Vídeo de los generadores IA (Wan 2.2): un vídeo de 1 a 5 s a partir de una descripción, opcionalmente desde una imagen; necesita una GPU NVIDIA o Apple Silicon. |
| animar una foto, dar vida a una foto, imagen a vídeo, foto a vídeo | animar una foto con IA |  | `concept:image_to_video > control:AddAI` | La herramienta Vídeo de los generadores IA con una imagen de referencia: el vídeo parte de esa imagen y la descripción dice qué se mueve. |
| prompt, descripción, indicación | la descripción dada a un generador |  | `concept:prompt` | Lo que el usuario escribe a un generador IA; para el vídeo, un LLM la reescribe en un prompt en inglés (mostrado a la derecha, editable). |
| asistente, asistente IA, chat, chatbot | el asistente IA |  | `concept:assistant` | El campo abajo a la derecha de la ventana: una petición en palabras, hecha por el asistente en la interfaz, o una pregunta respondida desde la documentación. |

## Monitor y reproducción

| Términos | Significado | Contexto | Graph | Definición |
|---|---|---|---|---|
| monitor, vista previa, visor, previsualización | el monitor |  | `concept:monitor` | La imagen en el centro de la ventana: el montaje (o el medio seleccionado) en el cursor de tiempo, en el modo 3D elegido (anaglifo, lado a lado...). |
| reproducir, reproducción, pausa, parar, reproducir el montaje | reproducir el montaje |  | `concept:playback` | Los botones bajo el monitor: reproducir, pausa, parar (vuelta al inicio de la reproducción) o parar aquí, pasos de una imagen o de unos segundos. |
| pantalla completa | el reproductor a pantalla completa |  | `concept:full_screen` | El botón de pantalla completa del monitor: el montaje reproducido en toda la pantalla (o una segunda pantalla, una TV 3D) en su modo 3D. |
| instantánea, imagen fija, exportar un fotograma, guardar la imagen, capturar una imagen | una imagen fija del montaje |  | `concept:snapshot` | El botón cámara de fotos del monitor: la imagen en el cursor de tiempo con la calidad del render, añadida a la lista de medios (las dos vistas lado a lado, o el anaglifo del monitor). |
| captura de pantalla, copiar la pantalla, copiar la ventana | una copia de la pantalla |  | `concept:screen_copy` | El botón de copia de la barra principal: el monitor, la ventana o la pantalla copiada al portapapeles (Ctrl+Mayús+C). |
| calidad de vista previa, resolución de trabajo, resolución de la vista previa | la resolución del monitor |  | `concept:work_resolution` | La resolución a la que calcula el monitor (DVD 576 líneas por defecto), en los ajustes o el monitor; el render tiene la suya. |

## Render, formatos, montajes

| Términos | Significado | Contexto | Graph | Definición |
|---|---|---|---|---|
| renderizar, render, exportar, exportar el vídeo, renderizar el vídeo, generar el vídeo, vídeo final | renderizar el montaje en un archivo de vídeo |  | `control:Render` | El botón Renderizar de la barra principal: el montaje calculado con la calidad del render en un vídeo (formatos paralelo, cruzado, anaglifos, un ojo...), con una página web para verlo. |
| anaglifo, anaglifos, lado a lado, paralelo, cruzado, vistas cruzadas, un ojo, ojo izquierdo, ojo derecho, Dubois | un formato 3D del render | !renderizar, render, exportar, archivo de vídeo, salida | `concept:render_format > control:Render` | Los formatos del render, elegidos con casillas de su ventana, todos en una pasada: _P paralelo (lado a lado), _X cruzado, _A y _Dubois anaglifos, _Left y _Right un ojo. |
| exportar, exportar la imagen, exportar una foto | una imagen fija | !imagen, foto, fotograma | `concept:snapshot` | Exportar una imagen es el botón cámara de fotos del monitor (una imagen fija del montaje en el cursor de tiempo), no el render de un vídeo. |
| formato de salida, formato de vídeo, contenedor, mp4, formato de archivo | el formato del archivo renderizado |  | `concept:output_format` | El render escribe MP4 (H.264, o H.265 en HDR) o una secuencia de imágenes; las disposiciones 3D se eligen con casillas (_P paralelo, _X cruzado, _A y _Dubois anaglifos, _Left, _Right). |
| códec, H.264, H.265, HEVC, codificador, compresión, tasa de bits, calidad de vídeo | cómo se codifica el vídeo |  | `concept:codec` | El render codifica en H.264 (H.265 en HDR); su "Calidad de vídeo" ajusta la compresión; los anaglifos pueden guardar sus colores a resolución completa (4:4:4). |
| resolución, tamaño del vídeo, 1080p, 720p, 4K, full HD, HD | el tamaño de las imágenes |  | `concept:resolution` | El número de líneas de las imágenes: la calidad del render (render) y la resolución de trabajo (monitor) se ajustan aparte; 576 (DVD) por defecto para el monitor. |
| relación de aspecto, formato de imagen, 16:9, 4:3, 9:16, vertical, horizontal, vídeo vertical | la relación de la imagen |  | `concept:aspect_ratio` | La relación ancho / alto de la salida; un montaje vertical se elige en los ajustes de la salida; un medio se gira con las rotaciones de su panel. |
| secuencia de imágenes, secuencia PNG, imágenes una a una | un render en imágenes |  | `concept:image_sequence` | El render puede escribir una imagen por fotograma en lugar de un vídeo (sin sonido). |
| página web, reproductor HTML, reproductor estéreo, página para ver | la página hecha con un render |  | `concept:html_player` | Cada vídeo renderizado recibe una página .html a su lado, que lo reproduce en todos los modos 3D en un navegador. |
| renderizar la selección, renderizar una parte, exportar una parte, renderizar el rango, vídeo de los clips seleccionados | renderizar una parte del montaje |  | `concept:range_clip` | El botón cámara de vídeo del monitor: el rango de tiempo (o los clips seleccionados solos) renderizado en un clip añadido a la lista de medios; la ventana de render puede también renderizar solo el rango. |
| montaje, secuencia, secuencia anidada, submontaje, clip compuesto | un montaje del proyecto |  | `concept:montage` | Un proyecto contiene varios montajes (la lista bajo la lista de medios): cada uno sus líneas de tiempo; un montaje renderizado puede ponerse como clip en otro (anidado). |

## HDR

| Términos | Significado | Contexto | Graph | Definición |
|---|---|---|---|---|
| HDR, alto rango dinámico, HLG, PQ, HDR10, Dolby Vision | un alto rango dinámico |  | `concept:hdr` | Imágenes cuya luz supera el blanco de una pantalla normal (vídeos HLG, PQ / HDR10, fotos HEIC / AVIF con gain map); leídas, calculadas (flotantes) y renderizadas en HDR cuando los modos están en HDR. |
| SDR, rango dinámico estándar, pantalla normal | un rango de luz ordinario |  | `concept:sdr` | La luz de una pantalla normal, como mucho el blanco; una fuente HDR se lleva a ella con la sigmoide por defecto (o el efecto compresión HDR). |
| tone mapping, compresión HDR, convertir HDR a SDR, luces demasiado fuertes | el efecto compresión HDR |  | `concept:tone_mapping > action:processor` | El efecto Compresión HDR de la carpeta Colores: una sigmoide (contraste, medio, blanco) que lleva la luz de un clip HDR a una salida SDR. |
