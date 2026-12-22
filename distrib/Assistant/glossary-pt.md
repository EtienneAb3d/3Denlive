# Glossário (português)

As palavras da edição de vídeo que um utilizador pode escrever, e o que significam no 3Denlive.
- Lido pelo assistente IA (grafo de conhecimento): o sentido das palavras de um pedido, e as definições das respostas da ajuda.
- Uma linha = um significado dos seus termos. Um termo com vários significados tem várias linhas: o significado habitual primeiro, depois os outros.
- Contexto: as palavras que tornam esse significado mais provável quando estão no pedido.
- Graph: a coisa da aplicação que é esse significado (um controlo, uma definição, um efeito, uma ação), ou uma noção `concept:<id>`; `concept:<id> > <coisa>` = a noção é feita por essa coisa. A coluna chama-se "Graph" em todas as línguas.
- Editável: uma linha adicionada ou alterada é lida no pedido seguinte.

## Projeto e ficheiros

| Termos | Significado | Contexto | Graph | Definição |
|---|---|---|---|---|
| projeto, ficheiro de projeto, arquivo de projeto, ficheiro .3De | o projeto |  | `concept:project` | O ficheiro .3De que contém o trabalho: os seus médias, as linhas do tempo com clipes e efeitos, as suas montagens. Guardado, aberto, empacotado em zip. |
| novo projeto, criar um projeto, começar um projeto | um novo projeto |  | `fn:new_project` | Um projeto vazio: Guardar dá-lhe o nome e a pasta (por omissão uma pasta nova com esse nome). |
| guardar, salvar, gravar, guardar o projeto | guardar o projeto | projeto, ficheiro, alterações | `control:SaveProject` | Escreve o ficheiro do projeto. Da primeira vez, a janela de gravação pede o nome e a pasta. |
| gravar o ecrã, gravar a tela, gravação de ecrã, gravar a aplicação | gravar o ecrã | ecrã, tela, aplicação, janela | `concept:screen_recording` | Filma a janela principal do 3Denlive num vídeo (botão de cópia da barra principal, Ctrl+Shift+R). Não grava som: o 3Denlive não grava microfone. |
| guardar como, salvar como, guardar com outro nome, guardar uma cópia | guardar com outro nome |  | `fn:save_project_as` | Guarda o projeto com outro nome ou noutra pasta; os médias fora da sua pasta podem ser copiados com ele. |
| abrir, abrir um projeto, reabrir | abrir um projeto | projeto, ficheiro, arquivo, .3De | `control:OpenProject` | Abre um projeto: a janela dos projetos encontrados (os mais recentes primeiro), ou um ficheiro .3De escolhido. |
| empacotar, empacotar o projeto, arquivar o projeto | empacotar o projeto |  | `concept:pack_project` | Põe o projeto e todos os seus ficheiros (médias, mapas de profundidade, renderizações de montagens, fontes) num zip, para o mover ou enviar. |
| pasta do projeto, reunir os ficheiros, juntar os arquivos | a pasta do projeto |  | `concept:project_folder` | A pasta do ficheiro .3De. Os médias ficam melhor dentro dela: o 3Denlive propõe copiar para lá um ficheiro importado, e mover ou copiar os ficheiros de fora quando a pasta muda. |
| importar, importar um ficheiro, adicionar um ficheiro, carregar um ficheiro, importar um arquivo | importar um ficheiro | ficheiro, arquivo, vídeo, foto, som, pasta, disco | `action:add_media` | Adiciona um ficheiro do disco (vídeo, foto, som, cena 3D) à lista de médias, com a sua disposição estéreo; ainda não está nas linhas do tempo. |
| desfazer, anular a última alteração, voltar atrás | desfazer a última alteração | alteração, última, erro | `action:undo` | Botão Desfazer à direita de Renderizar (Ctrl+Z, Cmd+Z no macOS): o projeto como estava antes da última alteração; Refazer devolve-a. |
| refazer | refazer o que foi desfeito |  | `fn:redo` | Botão Refazer (Shift+Ctrl+Z): devolve a alteração desfeita. |
| proxy, cópia de trabalho, clipe proxy | uma cópia de trabalho |  | `concept:proxy` | Uma cópia mais leve de um vídeo (resolução de trabalho, 15 imagens por segundo) que o 3Denlive faz sozinho na pasta WorkCache para o monitor; a renderização lê o original. |
| definições, preferências, configurações, opções | as definições da aplicação | aplicação, idioma, resolução, modelo | `concept:settings` | O botão das definições da barra principal: idioma, resoluções de trabalho e de renderização, SDR / HDR, o modelo IA do assistente, as imagens preparadas antecipadamente. |
| demo, demos, projeto de demonstração, projeto de exemplo | as demos |  | `concept:demos` | O primeiro botão da barra principal mostra a página das demos do site; os seus botões Projeto descarregam um projeto de demonstração e abrem-no. |

## Biblioteca e médias

| Termos | Significado | Contexto | Graph | Definição |
|---|---|---|---|---|
| biblioteca, lista de médias, lista de mídias, compartimento | a lista de médias |  | `concept:media_list` | A lista no canto superior esquerdo da janela: todos os médias do projeto (ficheiros, clipes de cor, formas, modelos 3D, renderizações de montagens). Um média ali não está na montagem enquanto não tiver um clipe numa linha. |
| média, mídia, fonte, material bruto, filmagem | um média |  | `concept:media` | Uma coisa da lista de médias: um vídeo, uma foto, um som, um clipe de cor, um clipe de formas, um modelo 3D, uma cena 3D. Os seus clipes são as suas colocações nas linhas do tempo. |
| vídeo, filme, ficheiro de vídeo, arquivo de vídeo, gravação | um vídeo |  | `kind:video` | Um ficheiro de vídeo da lista de médias (mp4, mov, mkv, webm...), 2D ou estéreo, com o seu som. |
| foto, fotografia, imagem fixa | uma foto |  | `kind:image` | Um ficheiro de imagem fixa da lista de médias (jpg, png, webp, heic, avif...), 2D, ou estéreo (MPO, JPS, lado a lado, um ficheiro por olho). |
| imagem | a imagem mostrada |  | `concept:picture` | O que um clipe mostra num instante, ou a imagem inteira da montagem no monitor; não necessariamente uma foto. |
| som, áudio, música, canção, voz, banda sonora, trilha sonora, ficheiro de áudio | um som |  | `kind:sound` | Um ficheiro de som da lista de médias (wav, mp3, m4a...), posto numa linha de áudio; um vídeo traz também o seu próprio som. |
| clipe de cor, cor sólida, cor lisa, fundo liso | um clipe de cor |  | `kind:color background` | Um média feito no 3Denlive (botão paleta da lista de médias): uma cor lisa, uma textura de duas cores ou uma imagem repetida, que enche o quadro. |
| fundo, fundo de cor, plano de fundo | um fundo por baixo das imagens | cor, preto, branco, azul, vermelho, verde, adiciona, põe | `action:add_background` | Um clipe de cor na linha de vídeo mais baixa V1, por baixo de todos os outros clipes, tão longo como a montagem; uma nova linha é adicionada por baixo quando V1 tem clipes. |
| ao fundo, no fundo, fundo | ao fundo, atrás (profundidade) | ecrã, tela, profundidade, atrás, longe, relevo, 3D | `concept:at_the_back` | Mais longe do espectador na profundidade 3D: atrás do plano do ecrã (StereoAligner), ou um objeto 3D afastado. |
| modelo 3D, objeto 3D, texto 3D, título 3D, logótipo 3D, logo 3D | um modelo 3D |  | `kind:3D model` | Um média feito no modelador 3D do 3Denlive (botão cubo da lista de médias): formas, textos extrudidos, objetos da biblioteca, com texturas; visto em relevo, pode girar. |
| formas, desenho, formas vetoriais, seta, retângulo, círculo, elipse | um clipe de formas |  | `kind:shapes` | Um média de formas vetoriais e textos desenhados no 3Denlive (botão formas da lista de médias), cada uma com uma profundidade; editado no editor de formas ou no monitor. |
| miniatura, tira de imagens | uma miniatura |  | `concept:thumbnail` | A pequena imagem de um média nas listas, e a tira de imagens desenhada nos clipes das linhas do tempo. |
| propriedades, metadados, painel do média, renomear um média | o painel de um média |  | `concept:media_panel` | Um clique num média da lista mostra o seu painel: largura, rotação, nome, os seus clipes nas montagens, os médias que usa, os seus metadados (EXIF, codecs). |

## Linhas do tempo, linhas e clipes

| Termos | Significado | Contexto | Graph | Definição |
|---|---|---|---|---|
| linha do tempo, linhas do tempo, timeline | as linhas do tempo |  | `concept:timeline` | A parte de baixo da janela: as linhas V1, V2... (imagens) e A1, A2... (sons) com os seus clipes ao longo do tempo; o que mostram é a montagem. |
| faixa, pista, linha, camada | uma linha das linhas do tempo |  | `concept:line` | Uma linha das linhas do tempo: V1, V2... levam imagens (V1 em baixo, uma linha mais alta é desenhada por cima das mais baixas), A1, A2... levam sons. |
| faixa, faixa de áudio, pista | uma faixa de áudio de um ficheiro | idioma, ficheiro, fluxo, multipista | `concept:audio_stream` | Um dos fluxos de som de um ficheiro (um idioma, uma faixa de um remix): escolhido com o efeito TrackMixer, adicionado sozinho ao clipe de um ficheiro com vários fluxos. |
| faixa de vídeo, linha de vídeo | uma linha de vídeo |  | `concept:video_line` | Uma linha de imagens V1, V2...: as linhas mais altas são desenhadas por cima das mais baixas (V1 em baixo); um clipe de vídeo ali traz também o seu som. |
| faixa de áudio, linha de áudio, faixa de som | uma linha de áudio |  | `concept:audio_line` | Uma linha de sons A1, A2... por baixo das linhas de vídeo: só ficheiros de som; todas as linhas são misturadas. |
| adicionar uma faixa, nova faixa, adicionar uma linha, nova linha, outra faixa | adicionar uma linha |  | `fn:new_line` | Os botões de adicionar linha das linhas do tempo: uma linha nova logo acima da linha selecionada do seu tipo (senão no topo); as linhas são renomeadas. |
| clipe, clip, plano, tomada | um clipe |  | `concept:clip` | Uma colocação de um média numa linha das linhas do tempo: início, fim, a parte do média que mostra, os seus fades e efeitos. Um média pode ter vários clipes. |
| cena, sequência | uma cena |  | `concept:scene` | Uma parte de um filme: um ou vários clipes que se seguem. |
| cabeça de leitura, cursor, cursor de tempo, agulha | o cursor de tempo |  | `concept:time_cursor` | A marca rosa do tempo na régua das linhas do tempo e do monitor: a imagem mostrada, o tempo onde um clipe é cortado, uma chave adicionada. |
| régua, régua de tempo | a régua |  | `concept:ruler` | A escala do tempo por cima das linhas e por baixo do monitor; um clique ali move o cursor de tempo. |
| início, começo, tempo de início, começa em | o início do clipe na sua linha |  | `control:ClipStartTime` | Campo Início do painel do clipe: o tempo onde o clipe começa na sua linha; mudá-lo move o clipe, não o conteúdo. |
| início, começo | o início da montagem | montagem, filme, projeto, reprodução | `concept:montage_start` | O tempo 0 da montagem: o botão de duas setas pretas à esquerda do relógio põe ali o cursor de tempo. |
| tempo de fim, termina em, ponto de saída | o fim do clipe na sua linha |  | `control:ClipEndTime` | Campo Fim do painel do clipe: o tempo onde o clipe termina na sua linha; um fim mais cedo encurta o clipe. |
| duração, comprimento, dura | a duração do clipe |  | `control:ClipDuration` | Campo Duração do painel do clipe: quanto tempo o clipe dura na sua linha; o seu fim segue. |
| deslocamento, desfasamento, ponto de entrada, saltar o início do média | a parte do média que o clipe mostra |  | `control:ClipShift` | Campo Deslocamento do painel do clipe: onde no seu média o clipe começa (segundos saltados); o clipe fica no lugar e mostra outra parte do média. |
| clipes ligados, clipes gémeos, grupo, clipes agrupados | clipes ligados |  | `concept:linked_clips` | Clipes que se movem juntos (as duas vistas de um média estéreo de dois ficheiros, um clipe de mapa de profundidade); Desligar no painel do clipe separa-os. Vários clipes selecionados com Shift movem-se juntos. |
| zona, intervalo de tempo, intervalo selecionado | um intervalo de tempo |  | `concept:time_range` | Uma parte do tempo escolhida com a ferramenta de intervalo (ícone relógio, ou Shift + arrastar na régua): a reprodução para no seu fim, a renderização pode renderizar só ele, o botão câmara de vídeo faz dele um clipe. |
| encaixe, magnético, íman | o encaixe |  | `concept:snap` | Um clipe arrastado cola-se às bordas dos outros clipes e ao cursor de tempo quando se aproxima. |
| ocultar uma faixa, desativar uma faixa, desativar uma linha, bloquear uma faixa | desativar uma linha |  | `concept:line_active` | A caixa da cabeça de uma linha desliga as suas imagens e o seu som; o ícone de som escolhe o seu som (vídeo esquerdo, vídeo direito, mudo). O 3Denlive não tem bloqueio de linhas. |
| buraco, espaço vazio, vazio, lacuna | um buraco entre clipes |  | `concept:gap` | Um tempo sem clipe numa linha: veem-se as linhas de baixo, preto se não houver. Apagar um clipe deixa um buraco; o 3Denlive não tem apagar com deslocamento: selecionar os clipes depois (ferramenta das linhas do tempo) e movê-los. |
| marcador, guia, marca | um marcador |  | `concept:markers` | O 3Denlive não tem marcadores: um intervalo de tempo, as chaves de um efeito ou o cursor de tempo marcam um tempo. |
| duplicar, copiar um clipe, copiar e colar | duplicar um clipe |  | `concept:duplicate` | Botão Duplicar na linha de cima do painel do clipe: o mesmo clipe na linha de cima, ao mesmo tempo (som desligado); um média pode também ser posto de novo nas linhas a partir da lista de médias. |

## Cortar, encurtar, mover, apagar

| Termos | Significado | Contexto | Graph | Definição |
|---|---|---|---|---|
| cortar, dividir, partir, cortar em dois | cortar um clipe em dois num tempo |  | `control:CutAtPos` | Botão Cortar na posição do painel do clipe (ou a ferramenta de corte das linhas do tempo para todos os clipes selecionados): o clipe torna-se dois clipes no cursor de tempo, os dois ficam na linha. |
| encurtar, aparar, cortar, reduzir | encurtar um clipe por uma ponta | primeiros, últimos, início, fim, curto, deixar, só, limitar, tirar | `concept:trim > action:clip_time` | O clipe continua um só clipe, mais curto: o seu fim mais cedo (Fim, Duração), ou o seu início mais adiante no média (Deslocamento); "cortar os 2 primeiros segundos", "deixar só 10 segundos". |
| cortar, cortar o som, tirar o som | cortar o som | som, volume, áudio | `setting:Gain0` | O som do clipe a 0 (efeito Volume, Gain 0), ou a caixa de som do clipe no seu painel; a imagem fica. |
| corte, corte seco, corte direto | um corte entre dois planos | entre, planos, transição, sem, brusco | `concept:hard_cut` | Dois clipes um depois do outro sem transição: a imagem muda de uma vez. No 3Denlive: o segundo clipe começa onde o primeiro acaba, sem fades. |
| mover, deslocar, pôr noutro sítio | mover um clipe no tempo ou para outra linha |  | `action:move_clip` | Muda o lugar de um clipe: o seu início na sua linha (campo Início, ou arrastar), ou a sua linha (botões Mover para a linha de cima / de baixo). O conteúdo e a duração ficam. |
| mover, colocar, posicionar, deslocar | mover a imagem dentro do quadro | !canto, quadro, pequena | `proc:Placer` | O efeito Placer: move e redimensiona a imagem de um clipe dentro do quadro (imagem na imagem), as linhas de baixo veem-se à volta. |
| mover, deslocar, aproximar | mover um objeto 3D | espectador, perto, frente, câmara | `concept:move_3d > action:edit_3d` | Um objeto 3D movido na sua cena pelas chaves do seu efeito Objetos 3D (para a frente / trás em direção ao espectador, tamanho, rotação), não o lugar do seu clipe. |
| subir, linha de cima, faixa superior | subir o clipe para a linha de cima | linha, faixa, cima, V1, V2, V3 | `control:MoveClipUp` | Botão Mover para a linha de cima do painel do clipe: o clipe vai para a linha de cima, ao mesmo tempo. |
| subir, aumentar o volume, mais alto, subir o som | aumentar o volume | som, volume, música, voz, áudio | `setting:Gain+` | O som do clipe mais forte: efeito Volume, Gain acima de 100 %. |
| descer, baixar, linha de baixo, faixa inferior | descer o clipe para a linha de baixo | linha, faixa, baixo, V1, V2 | `control:MoveClipDown` | Botão Mover para a linha de baixo do painel do clipe: o clipe vai para a linha de baixo, ao mesmo tempo. |
| baixar, baixar o volume, mais baixo, baixar o som | baixar o volume | som, volume, música, voz, áudio | `setting:Gain-` | O som do clipe mais baixo: efeito Volume, Gain abaixo de 100 %. |
| baixar, baixar o brilho, baixar a luz | escurecer | brilho, luz, imagem, escura, clara | `setting:Brightness-` | A imagem mais escura: efeito BrightnessContrast, Brightness abaixo de 0. |
| apagar, eliminar, remover, tirar, excluir, apagar o clipe | apagar um clipe |  | `action:delete_clip` | Botão Apagar o clipe do painel do clipe (ou Delete nas linhas do tempo): o clipe sai da sua linha, com os seus clipes ligados; o seu média fica na lista de médias. |
| tirar, remover, eliminar | tirar um efeito | @effect, efeito, filtro, correção | `concept:remove_effect` | O caixote do título de um efeito no painel dos processadores do clipe remove-o; a sua caixa só o desativa. |
| apagar um objeto, remover um objeto, apagar uma pessoa, borracha | apagar um objeto da imagem | objeto, pessoa, gente, carro, fio, placa | `concept:eraser > control:AddAI` | A ferramenta Borracha dos geradores IA: delimitar os objetos com cliques, seguidos pelo SAM 2.1 ao longo do vídeo, depois preenchidos por um modelo (ou tornados transparentes). |
| apagar com deslocamento, fechar o buraco | apagar e fechar o buraco |  | `concept:ripple` | Não no 3Denlive: um clipe apagado deixa um buraco. Para o fechar: a ferramenta que seleciona os clipes depois do cursor de tempo, depois movê-los todos. |

## Fades e transições

| Termos | Significado | Contexto | Graph | Definição |
|---|---|---|---|---|
| fade, fundido, desvanecimento | um fade de um clipe |  | `concept:fade > action:fade` | Um clipe que aparece ou desaparece gradualmente: o seu fade in no início, o seu fade out no fim (campos do painel do clipe, em segundos), imagem e som juntos. |
| fade in, fundido de entrada, fade de entrada, aparecimento gradual, aparece aos poucos, fundido do preto | um fade in |  | `control:ClipFadeIn` | Campo Fade in do painel do clipe: segundos durante os quais o clipe aparece no seu início, a partir do que está por baixo (preto se não houver nada). |
| fade out, fundido de saída, fade de saída, fundido para preto, desaparecimento gradual, desaparece aos poucos | um fade out |  | `control:ClipFadeOut` | Campo Fade out do painel do clipe: segundos durante os quais o clipe desaparece no seu fim; sem nada por baixo, um fade para preto. |
| fusão, fundido encadeado, transição cruzada, dissolvência, crossfade | uma fusão entre dois clipes |  | `concept:cross_fade > action:fade` | Um clipe transforma-se no seguinte: o seguinte, numa linha de cima, começa antes do fim do outro (uma sobreposição) com um fade in tão longo como a sobreposição (o outro pode ter fade out). |
| sobreposição, sobrepor, sobreposto | uma sobreposição de dois clipes |  | `concept:overlap` | Dois clipes em duas linhas que passam ao mesmo tempo um momento: o início do de cima está antes do fim do de baixo; com um fade in do de cima, uma fusão. |
| transição | uma transição entre dois clipes |  | `concept:transition > action:fade` | No 3Denlive as transições fazem-se com os fades de clipes sobrepostos (fusão), ou com o efeito Transparency e as suas máscaras luma (cortinas). |
| cortina, wipe, opacidade, transparência, transparente | uma cortina ou a opacidade de um clipe |  | `proc:Transparency` | O efeito Transparency: a opacidade de um clipe, uma máscara luma que o faz aparecer ou desaparecer em cortina (pasta lumas), ou um média máscara (ferramenta Máscara IA); com chaves no tempo. |
| fade de áudio, fade do som, fade da música | um fade do som |  | `concept:audio_fade > action:fade` | Os fades de um clipe atuam também no seu som; um som numa linha de áudio tem o seu próprio fade in / fade out no seu painel de clipe. |

## Quadros-chave e animação

| Termos | Significado | Contexto | Graph | Definição |
|---|---|---|---|---|
| quadro-chave, quadros-chave, chave, keyframe | um quadro-chave |  | `control:KeyAdd` | Um valor das definições de um efeito num tempo (a linha K de cada efeito, o botão + adiciona um no cursor de tempo); entre duas chaves os valores mudam gradualmente. |
| animação, animar | uma animação |  | `concept:animation` | Uma mudança ao longo do tempo: as chaves de um efeito (um zoom, um movimento, uma cor), o giro ou o movimento de um objeto 3D no seu clipe, a rotação contínua de um modelo 3D. |
| interpolação, interpolar | os valores entre duas chaves | chave, chaves, entre | `concept:interpolation` | Entre duas chaves os valores vão linearmente de uma para a outra; antes da primeira chave e depois da última ficam. |
| Ken Burns, efeito Ken Burns, zoom lento, panorâmica sobre uma foto | um zoom e panorâmica lentos numa imagem |  | `proc:Placer` | O efeito Placer com duas chaves: um tamanho e lugar de início, um tamanho e lugar de fim; a imagem move-se e cresce gradualmente entre elas. |

## Efeitos e composição

| Termos | Significado | Contexto | Graph | Definição |
|---|---|---|---|---|
| efeito, filtro, processador, efeito de vídeo | um efeito de um clipe |  | `concept:effect > action:processor` | Um processador adicionado a um clipe (o + por cima dos processadores do clipe): cores, imagem, composição, estéreo, som; atua só nesse clipe, com as suas definições e chaves. |
| pilha de efeitos, efeitos do clipe, processadores do clipe | os efeitos de um clipe |  | `concept:effect_stack` | O painel da direita mostra os processadores do clipe selecionado pela sua ordem: cada um trabalha sobre a imagem que lhe dá o de cima. |
| composição, sobreposição, sobrepor, sobreimpressão | pôr imagens por cima de outras |  | `concept:composition` | Um clipe numa linha mais alta é desenhado por cima das mais baixas; Placer torna-o mais pequeno, Transparency ou Chromakey deixam ver as linhas de baixo. |
| imagem na imagem, PiP, redimensionar, escalar, encolher | uma imagem mais pequena colocada no quadro |  | `proc:Placer` | O efeito Placer: tamanho e lugar da imagem de um clipe no quadro, com chaves; as linhas de baixo veem-se à volta. |
| zoom, fazer zoom, ampliar a imagem, aumentar | ampliar a imagem de um clipe |  | `proc:Placer` | Placer com um tamanho acima de 100 %: a imagem do clipe maior, as bordas fora do quadro; com chaves, um zoom no tempo. |
| zoom | o zoom do monitor | monitor, pré-visualização, ajustar, visualização | `concept:monitor_zoom` | Os botões de zoom à direita do leitor mudam só como o monitor mostra a montagem, não a montagem. |
| zoom, aumentar | aproximar um objeto 3D | 3D, logo, objeto, modelo, câmara | `concept:zoom_3d > action:edit_3d` | Um objeto 3D aproximado (frente do seu efeito Objetos 3D) ou aumentado (a sua escala), com chaves no seu clipe. |
| recortar, enquadrar, cortar as bordas, aparar as bordas, rodar a imagem, endireitar, nivelar o horizonte, inclinar | recortar ou endireitar a imagem |  | `proc:Cropper` | O efeito Cropper: corta as bordas da imagem (esquerda, direita, cima, baixo), roda-a de qualquer ângulo, inclina-a. |
| recortar | encurtar um clipe | início, fim, duração, primeiros, últimos, clipe | `concept:trim > action:clip_time` | O clipe continua um só clipe, mais curto: o seu fim mais cedo (Fim, Duração), ou o seu início mais adiante no média (Deslocamento). |
| rodar o vídeo, rodar a foto, girar a foto, de pernas para o ar, de lado | rodar um média 90 graus |  | `concept:rotate_media` | A rotação de um média (o seu painel na lista de médias, de 90 em 90 graus) para uma foto ou um vídeo filmado de lado; os seus clipes seguem. Outro ângulo: Cropper. |
| tela verde, ecrã verde, chroma key, croma, recorte por cor | remover um fundo verde |  | `proc:Chromakey` | O efeito Chromakey: os pixels de uma cor (verde, azul) tornam-se transparentes, veem-se as linhas de baixo; Despill remove depois o tom verde das bordas. |
| fundo verde, fundo azul | remover um fundo verde | !remover, tirar, transparente, recortar, filmado, remove, tira | `proc:Chromakey` | O efeito Chromakey: os pixels da cor do fundo tornam-se transparentes, veem-se as linhas de baixo. |
| incrustado, incrustar, embutido | um objeto 3D incrustado noutro | prancha, madeira, 3D, metal, pedra, mármore, base | `concept:inlay_3d` | Num modelo 3D, um objeto enterrado noutro (um texto numa prancha): as suas posições e espessuras no modelador 3D. |
| despill, reflexo verde, contorno verde | remover o tom verde após um chroma key |  | `concept:despill > action:processor` | O efeito Despill, depois de Chromakey: remove a luz verde (ou azul) que o fundo deixou nas bordas do sujeito. |
| máscara, mate, rotoscopia, recortar um objeto, isolar um sujeito | uma máscara de objetos |  | `concept:mask > control:AddAI` | A ferramenta Máscara dos geradores IA: objetos delimitados com cliques e seguidos pelo SAM 2.1, feitos num vídeo máscara; usado pelo efeito Transparency de um clipe. |
| moldura, borda, moldura decorativa | uma moldura decorativa à volta da imagem | volta, borda, decorativa | `proc:Framing` | O efeito Framing: uma moldura (uma imagem da pasta frames) desenhada sobre as bordas do clipe. |
| quadro, fora de quadro, no quadro, enquadramento | o quadro da imagem final | fora, sai, entra, borda, bordas | `concept:output_frame` | O retângulo da imagem que a montagem faz: o que sai dele não se vê; um objeto à frente do ecrã cortado pela borda incomoda em 3D. |
| pixelizar, pixelar, mosaico, desfocar um rosto, esconder um rosto, censurar, anonimizar, desfocar uma matrícula | esconder um rosto ou uma matrícula |  | `proc:Pixelize` | O efeito Pixelize: grandes blocos de cor sobre uma zona da imagem (um rosto, uma matrícula), com chaves para a seguir. |
| reduzir ruído, remover ruído, suavizar, suavização, pele lisa, desfoque, desfocar | suavizar a imagem, menos ruído |  | `proc:Smoothing` | O efeito Smoothing: suaviza as zonas planas e a pele, remove o ruído, mantém os contornos (filtro guiado). |
| desfoque, desfocar | desfocar um rosto para o esconder | rosto, matrícula, esconder, censurar, anónimo | `proc:Pixelize` | O efeito Pixelize sobre a zona a esconder, com chaves para a seguir. |
| nitidez, mais nítido, focar, desfocado, tremido, mais detalhe | tornar a imagem mais nítida |  | `proc:Sharpen` | O efeito Sharpen: detalhes mais nítidos (máscara de nitidez); para uma imagem um pouco desfocada. |
| grão, granulação, grão de filme, adicionar grão, aspeto de película | adicionar grão de filme |  | `proc:Grain` | O efeito Grain: adiciona um grão que se mexe como na película. |
| grão | menos grão, menos ruído | menos, remover, reduzir, sem, demasiado | `proc:Smoothing` | O efeito Smoothing remove o ruído e o grão de uma imagem. |
| vinheta, vinhetagem, cantos escuros, escurecer as bordas | escurecer as bordas da imagem |  | `proc:Vignette` | O efeito Vignette: os cantos e as bordas da imagem mais escuros. |
| distorção da lente, correção de lente, olho de peixe, distorção em barril, distorção GoPro | corrigir a distorção de uma lente |  | `concept:lens_correction > action:processor` | O efeito LensCorrection: endireita as linhas curvas de uma lente grande angular (olho de peixe, câmaras de ação). |
| script, BeanShell | um efeito de script |  | `concept:scripter` | O efeito Scripter executa um script BeanShell do utilizador sobre as imagens de um clipe. |

## Cores e luz

| Termos | Significado | Contexto | Graph | Definição |
|---|---|---|---|---|
| correção de cor, gradação de cor, etalonagem, corrigir as cores | a correção de cor |  | `concept:color_correction > action:processor` | Mudar as cores e a luz de um clipe com os seus efeitos: BrightnessContrast, HueSaturation, ColorTemperature, ColorBalance, Vibrance, Curves. |
| brilho, luminosidade, exposição, luz | o brilho |  | `setting:Brightness` | Definição Brightness do efeito BrightnessContrast: 0 sem alteração, acima mais claro, abaixo mais escuro. |
| luz, iluminação, lâmpada | a luz de uma cena 3D | 3D, objeto, modelo, lâmpada, cena, sombra | `concept:lamp` | A lâmpada de um modelo 3D (secção Lâmpada do modelador, e das chaves dos seus clipes): ligada à câmara, ou colocada na cena. |
| mais claro, mais clara, mais brilhante, clarear, mais luminoso, mais luz | mais claro |  | `setting:Brightness+` | BrightnessContrast, Brightness acima de 0: a imagem mais clara. |
| mais escuro, mais escura, escurecer, menos luz, demasiado claro | mais escuro |  | `setting:Brightness-` | BrightnessContrast, Brightness abaixo de 0: a imagem mais escura. |
| claro, clara, pálido | uma cor clara de um material | !madeira, cor, prancha, textura, material, cinzento, azul, verde, carvalho, pinho | `concept:light_color` | Um tom claro de uma cor ou de um material (madeira clara, azul claro): a textura ou a cor de um objeto, não o brilho da imagem. |
| escuro, escura | uma cor escura de um material | !madeira, cor, prancha, textura, material, cinzento, azul, verde, nogueira | `concept:dark_color` | Um tom escuro de uma cor ou de um material (madeira escura, azul escuro): a textura ou a cor de um objeto. |
| contraste | o contraste |  | `setting:Contrast` | Definição Contrast do efeito BrightnessContrast: mais contraste = escuros mais escuros e claros mais claros. |
| mais contraste, mais contrastado | mais contraste |  | `setting:Contrast+` | BrightnessContrast, Contrast acima de 1. |
| menos contraste, mais plano | menos contraste |  | `setting:Contrast-` | BrightnessContrast, Contrast abaixo de 1. |
| gama, brilho dos meios-tons | o gama |  | `proc:BrightnessContrast` | Definição Gamma do efeito BrightnessContrast: clareia ou escurece os meios-tons, o preto e o branco mantêm-se. |
| saturação, intensidade da cor | a saturação |  | `setting:Saturation` | Definição Saturation do efeito HueSaturation: a força das cores; 0 = preto e branco. |
| mais saturado, mais saturada, mais colorido, cores mais vivas, cores vivas | mais saturado |  | `setting:Saturation+` | HueSaturation, Saturation acima de 1: cores mais fortes. |
| menos saturado, dessaturar, cores apagadas, desbotado | menos saturado |  | `setting:Saturation-` | HueSaturation, Saturation abaixo de 1: cores mais pálidas. |
| preto e branco, monocromático, escala de cinzentos, escala de cinza, sem cor | preto e branco |  | `setting:Saturation0` | HueSaturation, Saturation 0: a imagem em tons de cinzento. |
| matiz, tom, deslocar as cores, mudar as cores, uma só cor | o matiz das cores |  | `proc:HueSaturation` | O efeito HueSaturation: roda os matizes (Hue), a saturação e o brilho, de todas as cores ou de uma gama de cores. |
| balanço de brancos, temperatura de cor, temperatura | o balanço de brancos |  | `proc:ColorTemperature` | O efeito ColorTemperature: Temperature em kelvin, 6500 sem alteração, abaixo mais frio (mais azul), acima mais quente (mais laranja). |
| mais quente, quente, mais laranja, mais amarelo, dourado | cores mais quentes |  | `setting:ColorTemperature_kelvin+` | ColorTemperature, Temperature acima de 6500 K: mais laranja. |
| mais frio, mais fria, frio, mais azul, azulado, gélido | cores mais frias |  | `setting:ColorTemperature_kelvin-` | ColorTemperature, Temperature abaixo de 6500 K: mais azul. |
| balanço de cor, dominante, dominante de cor, tinta, sombras, meios-tons, realces, tom verde, tom magenta | as cores das sombras, meios-tons e realces |  | `proc:ColorBalance` | O efeito ColorBalance: desloca as cores das sombras, dos meios-tons e dos realces separadamente (uma dominante removida, um look). |
| vibração, vivacidade, cores mais vivas, mais vida | a vibração |  | `proc:Vibrance` | O efeito Vibrance: reforça as cores apagadas mais do que as fortes, os tons de pele mantidos. |
| curvas, curva de tons, look, predefinição, vintage, retro, filme antigo, negativo, processo cruzado | curvas de tons e looks |  | `proc:Curves` | O efeito Curves: predefinições (vintage, negativo, processo cruzado, contraste mais forte...) ou 3 pontos de uma curva de tons. O 3Denlive não lê ficheiros LUT. |
| histograma, forma de onda, vectorscópio, parada RGB, medidor de áudio, espectro | uma análise da imagem ou do som |  | `concept:scopes > action:processor` | Os efeitos da pasta Monitor: não mudam nada, mostram uma análise da imagem (Histogram, Waveform, Vectorscope, HdrCurve) ou do som (AudioMeter, Spectrum) no seu lugar entre os efeitos do clipe. |
| colorir, colorizar, colorização, dar cor a uma foto a preto e branco | colorizar uma foto a preto e branco |  | `concept:colorize > control:AddAI` | A ferramenta Colorização dos geradores IA (DDColor): dá cores a uma foto a preto e branco, a sua luz mantida. |

## Som

| Termos | Significado | Contexto | Graph | Definição |
|---|---|---|---|---|
| volume, ganho, nível de som | o volume |  | `setting:Gain` | Definição Gain do efeito Volume: 100 % sem alteração, acima mais alto, 0 mudo. |
| mais alto, mais forte, aumentar o volume, subir o volume | mais alto |  | `setting:Gain+` | Volume, Gain acima de 100 %. |
| mais baixo, mais suave, baixar o volume, reduzir o volume | mais baixo |  | `setting:Gain-` | Volume, Gain abaixo de 100 %. |
| silenciar, mudo, sem som, tirar o som, silêncio | silenciar |  | `setting:Gain0` | Volume, Gain 0 (ou a caixa de som do painel do clipe): o clipe sem som, a imagem mantida. |
| balanço, panorâmica, panning, esquerda e direita | o balanço esquerda / direita |  | `proc:Volume` | Definição Balance do efeito Volume: o som mais à esquerda ou à direita. |
| normalizar, normalização, loudness, sonoridade, LUFS, mesmo nível | normalizar a sonoridade |  | `proc:Loudness` | O efeito Loudness: mede a sonoridade do clipe (EBU R128) e leva-a a um nível alvo, para que os clipes soem iguais. |
| equalizador, equalização, EQ, graves, agudos, médios, mais graves | o equalizador |  | `proc:Equalizer` | O efeito Equalizer: mais ou menos graves, médios e agudos. |
| de-esser, sibilância, sibilantes | suavizar os s das vozes |  | `concept:deesser > action:processor` | O efeito DeEsser: suaviza os s sibilantes de uma voz. |
| multipista, faixas de áudio do ficheiro, idioma do áudio, faixa de idioma | as faixas de áudio de um ficheiro |  | `concept:track_mixer > action:processor` | O efeito TrackMixer: um cursor por faixa de áudio do ficheiro (idiomas, faixas de um remix), de 0 a 400 %. |
| separar as faixas, separação de faixas, stems, isolar a voz, remover a voz, karaoke, remix, instrumental | separar os instrumentos e a voz |  | `concept:remix > control:AddAI` | A ferramenta Remix dos geradores IA (Demucs): separa bateria, baixo, voz e o resto de um som em faixas, ouvidas e guardadas como ficheiro multipista. |
| dobragem, dublagem, dobrar, voz traduzida, narração noutra língua | uma voz traduzida noutra língua |  | `concept:dubbing > control:AddAI` | A ferramenta Dobragem dos geradores IA: reconhece a fala, traduz, diz com uma voz (nativa, ou a voz de cada pessoa), como um som para uma linha de áudio. |
| gerar uma música, música IA, compor uma música, música de fundo | gerar uma música |  | `concept:music_ai > control:AddAI` | A ferramenta Música dos geradores IA (MusicGen): uma música a partir de uma descrição, de alguns segundos, depois alongada. |
| efeito sonoro, efeitos sonoros, ruído de, sonoplastia | um efeito sonoro |  | `concept:sfx_ai > control:AddAI` | A ferramenta Efeitos sonoros dos geradores IA (Woosh): um som (um impacto, um animal, uma máquina, um ambiente) a partir de uma descrição e de uma duração. |
| forma de onda, onda sonora | a forma de onda de um som | clipe, som, áudio, linha | `concept:waveform` | O desenho do som por baixo da tira de imagens de um clipe e nos clipes das linhas de áudio. |

## Velocidade e tempo

| Termos | Significado | Contexto | Graph | Definição |
|---|---|---|---|---|
| velocidade, velocidade de reprodução, velocidade do clipe | a velocidade de um clipe |  | `proc:Speed` | O efeito Speed: de 10 a 800 %, com chaves (uma rampa de velocidade); o clipe fica mais longo quando abranda, o seu som segue (ou mantém o tom). |
| câmara lenta, câmera lenta, em câmara lenta, abrandar, desacelerar | a câmara lenta |  | `unit:slow motion` | Speed abaixo de 100 % (50 % por omissão): o clipe mais lento e mais longo. |
| câmara rápida, acelerar, acelerado, time-lapse, hyperlapse | a câmara rápida |  | `unit:faster` | Speed acima de 100 %: o clipe mais rápido e mais curto. |
| acelerar, mais rápido | um objeto 3D que gira mais rápido | 3D, logo, objeto, volta, rotação, gira, modelo | `concept:spin_faster > action:edit_3d` | A rotação contínua de um modelo 3D (graus por segundo do seu modelador) ou a volta do seu clipe mais rápidas. |
| rampa de velocidade, remapeamento de tempo, velocidade variável | uma velocidade que muda ao longo do clipe |  | `concept:speed_ramp > proc:Speed` | O efeito Speed com várias chaves: a velocidade passa de um valor para o outro ao longo do clipe. |
| manter o tom, voz de esquilo, tom do som | manter o tom do som |  | `concept:keep_pitch > proc:Speed` | Opção Manter o tom do som do efeito Speed: a voz mantém a sua altura quando o clipe vai mais rápido ou mais lento. |
| ao contrário, reproduzir para trás, inverter, marcha-atrás | reproduzir um clipe ao contrário |  | `concept:reverse` | Não no 3Denlive: um clipe reproduz-se sempre para a frente. Um vídeo invertido deve ser feito antes de o importar. |
| congelar imagem, imagem congelada, imagem parada, congelar o quadro | uma imagem congelada |  | `concept:freeze_frame` | Não é uma função própria: o botão máquina fotográfica do monitor adiciona a imagem do cursor de tempo à lista de médias como uma foto, depois posta numa linha o tempo que se quiser. |
| código de tempo, timecode, relógio | o relógio do tempo |  | `concept:timecode` | O relógio do leitor: horas:minutos:segundos:centésimos do cursor de tempo, para escrever e ir a um tempo. |
| quadros por segundo, fps, taxa de quadros, cadência | a taxa de quadros |  | `concept:frame_rate` | Imagens por segundo de um vídeo (24, 25, 30, 60); a renderização tem a sua; as cópias de trabalho do monitor estão a 15. |
| quadro, fotograma, frame, imagem | uma imagem de um vídeo | seguinte, anterior, por, segundo, primeiro, último | `concept:frame` | Uma imagem de um vídeo: um vídeo mostra 24, 25, 30... quadros por segundo. As setas do leitor avançam um quadro. |

## Textos, títulos e legendas

| Termos | Significado | Contexto | Graph | Definição |
|---|---|---|---|---|
| título, texto, letreiro, cartela, intertítulo, oráculo, texto no ecrã | um texto sobre as imagens |  | `concept:title` | Um texto por cima das imagens: um clipe de formas com um texto (botão formas da lista de médias) numa linha mais alta, com a sua profundidade; ou um texto 3D (modelador 3D). |
| título, nome da linha, nome da faixa | o nome de uma linha | linha, faixa, V1, V2, A1, renomear | `concept:line_name` | O título de uma linha das linhas do tempo (a sua cabeça): vazio = o nome por posição, V1, A1... |
| legendas, legenda, legendagem, SRT, VTT, ficheiro de legendas | legendas |  | `proc:Subtitles` | O efeito Subtitles: os textos de um ficheiro .srt / .vtt mostrados nos seus tempos sobre o clipe, o seu estilo editado como um texto. |
| transcrever, transcrição, legendas automáticas, reconhecimento de voz, gerar legendas, traduzir as legendas | legendas feitas a partir da fala |  | `concept:transcription > control:AddAI` | A ferramenta Legendas dos geradores IA: reconhece a fala de um vídeo ou de um som e escreve ficheiros .srt, na sua língua e traduzidos noutras. |
| fonte, tipo de letra, tipografia | a fonte de um texto |  | `concept:font` | A fonte de um texto de um clipe de formas, de legendas ou de um texto 3D; as fontes usadas vão com o projeto (pasta Fonts). |
| desenhar, ferramentas de desenho, editor de formas, anotar, seta sobre a imagem | desenhar formas sobre a imagem |  | `concept:shapes_editor` | O editor de formas (um clipe de formas, ou no monitor quando o seu clipe está selecionado): retângulos, elipses, setas, textos, cada um com a sua profundidade, com chaves no tempo. |

## Estereoscopia (relevo 3D)

| Termos | Significado | Contexto | Graph | Definição |
|---|---|---|---|---|
| estereoscopia, estereoscópico, 3D estéreo, estéreo | a estereoscopia |  | `concept:stereoscopy` | Duas vistas, uma para cada olho, tiradas de dois sítios um pouco afastados: o cérebro vê o relevo. O 3Denlive edita esses pares e fá-los a partir do 2D. |
| paralaxe, disparidade, desvio horizontal entre as vistas | a paralaxe |  | `concept:parallax > proc:StereoAligner` | A distância horizontal entre o lugar de um ponto na vista esquerda e na direita: nula no plano do ecrã, num sentido à frente, no outro atrás. |
| plano do ecrã, plano da tela, convergência, paralaxe zero, janela estéreo | o plano do ecrã |  | `proc:StereoAligner` | A profundidade vista no próprio ecrã: StereoAligner move-o (definição P); o que está mais perto sai do ecrã, o que está mais longe vai para trás. |
| à frente do ecrã, atrás do ecrã, sair do ecrã, à frente da tela, atrás da tela, sair da tela | à frente ou atrás do ecrã |  | `proc:StereoAligner` | Onde uma imagem é vista em profundidade: StereoAligner move toda a imagem para a frente ou para trás do plano do ecrã. |
| sair do ecrã, sair da tela | um objeto 3D que sai do ecrã | 3D, logo, objeto, modelo, título | `concept:move_3d > action:edit_3d` | Um objeto 3D trazido para a frente (frente do seu efeito Objetos 3D): sai do ecrã em direção ao espectador. |
| para a frente, para frente, em direção ao espectador, se aproxima do espectador, vem para a frente | um objeto 3D que vem para o espectador | !3D, logo, objeto, modelo, título, estátua, giro, rotação | `concept:forward_3d > action:edit_3d` | Um objeto 3D trazido para o espectador durante o seu clipe (frente do seu efeito Objetos 3D, com chaves), depois de volta ao seu lugar se pedido; sem tocar nas bordas da imagem se pedido. |
| alinhar as vistas, alinhamento, desalinhamento vertical, desvio vertical, rotação entre as vistas, alinhamento automático | alinhar as duas vistas |  | `concept:alignment > proc:StereoAligner` | StereoAligner em cada clipe: remove o desvio vertical, a rotação e a diferença de tamanho entre as vistas esquerda e direita (botão de alinhamento automático). |
| lado a lado, SBS, paralelo, visão paralela, meio SBS, SBS completo | vistas lado a lado |  | `value:Layout.parallel` | Um ficheiro estéreo com a vista esquerda na metade esquerda e a direita na metade direita (paralelo); meio SBS = cada vista comprimida a metade da largura. |
| vistas cruzadas, visão cruzada, vista cruzada | vistas cruzadas |  | `value:Layout.crossed` | Um ficheiro estéreo lado a lado com a vista direita à esquerda (para ver cruzando os olhos). |
| anáglifo, vermelho ciano, vermelho-ciano, óculos vermelho ciano, óculos 3D | um anáglifo |  | `value:Layout.anaglyph` | Uma imagem onde cada vista só guarda algumas cores (vermelho para o olho esquerdo, ciano para o direito), vista com óculos coloridos; importada assim, ou feita pelo monitor e pela renderização (modos RC, Dubois...). |
| modo de visualização, modo de ecrã, ver em anáglifo, visualização entrelaçada, modo TV 3D | como o monitor mostra o 3D |  | `concept:display_mode` | O modo do monitor e do leitor em ecrã inteiro: anáglifo (RC, Dubois...), lado a lado, linhas ou colunas entrelaçadas, um olho; a renderização escolhe os seus formatos à parte. |
| um ficheiro por olho, dois ficheiros, ficheiros esquerdo e direito | um ficheiro por olho |  | `value:Layout.left_right` | Um média estéreo de dois ficheiros, a vista esquerda num e a direita no outro. |
| em cima-em baixo, cima-baixo, top-bottom, over-under | vistas uma por cima da outra |  | `concept:over_under` | Um ficheiro estéreo com uma vista por cima da outra: não é uma disposição de importação do 3Denlive (lado a lado, cruzado, um ficheiro por olho, anáglifo, MPO, JPS). |
| MPO, JPS, foto estéreo, foto 3D | um ficheiro de foto estéreo |  | `concept:stereo_photo` | MPO (duas imagens num ficheiro, de câmaras 3D) e JPS (um JPEG de duas vistas): importados com a sua própria disposição. |
| olho esquerdo, olho direito, vista esquerda, vista direita, as duas vistas, vistas | as vistas dos olhos |  | `concept:views` | As duas imagens de uma imagem estéreo; as fontes 2D têm uma vista, a conversão para 3D faz a outra. |
| base estéreo, distância interaxial, separação dos olhos, separação das câmaras | a distância entre os dois olhos |  | `concept:stereo_base` | A distância entre as duas câmaras de um par estéreo: maior = mais relevo. Modelos 3D: a sua definição de profundidade; cenas 3D: o cursor B. |
| profundidade, mais relevo, menos relevo, 3D mais forte, mais 3D | a quantidade de relevo |  | `concept:depth_amount` | A força do relevo: uma imagem 2D convertida pelo Depthmap (a sua definição D), um par estéreo pelo DepthmapStereo, um modelo 3D pela sua definição de profundidade. |
| imagens fantasma, fantasmas, diafonia, ghosting, imagens duplas | as imagens fantasma de um anáglifo |  | `concept:ghosting > action:processor` | Cada olho vê um pouco da outra vista através dos óculos: o efeito ColorAdapter reduz isso para os anáglifos. |
| violação de janela, violação de borda, janela flutuante, cortado pela borda | um objeto à frente do ecrã cortado pela borda |  | `concept:window_violation` | Um objeto fora do ecrã cortado pela borda do quadro cansa os olhos: avançar o plano do ecrã (StereoAligner) para que fique atrás do ecrã nas bordas. |
| fadiga visual, conforto visual, dor de cabeça, orçamento de profundidade, demasiado 3D | o conforto do 3D |  | `concept:comfort` | Demasiada paralaxe, um desvio vertical entre as vistas ou objetos cortados pelas bordas cansam os olhos: menos relevo, vistas alinhadas, o plano do ecrã movido. |

## Profundidade e conversão para 3D

| Termos | Significado | Contexto | Graph | Definição |
|---|---|---|---|---|
| converter para 3D, conversão 2D para 3D, passar para 3D, dar relevo, pôr em relevo, relevo | converter uma imagem 2D para 3D |  | `proc:Depthmap` | O efeito Depthmap: um mapa de profundidade do clipe 2D (calculado pelo Depth Anything V2) desloca os seus pixels para fazer a segunda vista; D = a quantidade de relevo. |
| pôr em 3D, tornar 3D | converter uma imagem 2D para 3D | !foto, vídeo, imagem, 2D, filme, plana | `proc:Depthmap` | Pôr em 3D uma foto ou um vídeo 2D é o efeito Depthmap (um objeto ou um texto 3D faz-se no modelador 3D). |
| mapa de profundidade, mapa Z, imagem de profundidade | um mapa de profundidade |  | `concept:depth_map > proc:Depthmap` | Uma imagem cinzenta onde o branco está perto e o preto longe, uma por vista; calculada pelo Depth Anything V2 ao lado do ficheiro do média (_3eDepthMap), ou um média do utilizador. |
| mudar a profundidade de um vídeo estéreo, ajustar o 3D de um par estéreo, mais profundidade num vídeo 3D | mudar a profundidade de um par estéreo |  | `concept:depth_stereo > action:processor` | O efeito DepthmapStereo: a partir dos mapas de profundidade das duas vistas, refaz um par estéreo com mais ou menos relevo; também recoloriza um anáglifo. |
| recolorir, recolorizar um anáglifo, cores de um anáglifo | devolver as cores de um anáglifo |  | `concept:recolorize > action:processor` | Opção Recolorir do DepthmapStereo: cada vista de um anáglifo importado recebe as cores que lhe faltam da outra vista. |
| buracos, desoclusão, preenchimento de buracos, preencher os buracos, inpainting, bordas esticadas | os buracos de uma conversão para 3D | 3D, conversão, profundidade, bordas, objeto, IA, interpolação | `concept:hole_filling > action:processor` | As partes atrás dos objetos próximos que a segunda vista deve mostrar mas a fonte nunca viu: preenchidas por interpolação, ou por um modelo IA (botão Preenchimento de buracos do Depthmap / DepthmapStereo). |
| cena 3D, nuvem de pontos, Gaussian splatting, gaussianas, mover a câmara numa foto, novo ponto de vista | uma cena 3D feita a partir de uma foto |  | `concept:scene3d > action:processor` | A ferramenta Cena 3D dos geradores IA (Flash3D, Depth Pro, mapa de profundidade) e o efeito Scene3D: uma foto ou um vídeo transformados numa cena vista por uma câmara estéreo que se pode mover. |

## Modelos 3D

| Termos | Significado | Contexto | Graph | Definição |
|---|---|---|---|---|
| criar um objeto 3D, fazer um modelo 3D, modelar | criar um modelo 3D |  | `fn:new_3d_model` | O botão cubo da lista de médias abre o modelador 3D: formas (cubo, esfera, cilindro, cone, toro, pirâmide, plano, tubo), textos extrudidos, objetos da biblioteca, texturas; Guardar adiciona o modelo à lista de médias. |
| modelador 3D, modelador, editar o modelo 3D, abrir o modelador | o modelador 3D |  | `fn:Media.edit_in_modeler` | A janela dos modelos 3D: árvore dos objetos, Posição / Rotação / Escala, texto, textura, grupo, câmara, lâmpada, rotação contínua; o lápis de um modelo 3D na lista de médias reabre-a. |
| extrusão, extrudir, espessura do texto, texto grosso | a espessura de um texto 3D |  | `concept:extrusion` | Um texto 3D são as suas letras empurradas em profundidade: a sua espessura no modelador (uma linha de texto tem 1 de altura). |
| textura, material, superfície, acabamento | a textura de um objeto 3D |  | `concept:texture` | O aspeto da superfície de um objeto 3D: uma cor, uma textura da biblioteca (madeiras, metais, pedras...), uma imagem ou um vídeo; por objeto ou por face (Textura... do modelador). |
| textura | a textura de um clipe de cor | fundo, clipe de cor, azulejos, padrão | `concept:texture_background` | Um clipe de cor pode ser uma textura da biblioteca repetida (azulejos), ou uma imagem do disco. |
| prato giratório, girar sem parar, girar o tempo todo, rotação contínua, girar continuamente | um modelo 3D que gira o tempo todo |  | `fn:Media.spin` | A rotação contínua de um modelo 3D (graus por segundo, no seu modelador): gira à volta do seu eixo vertical enquanto duram os seus clipes. |
| câmara 3D, câmara do modelo, ponto de vista, ângulo de visão, órbita | a câmara de um modelo 3D |  | `concept:camera_3d` | A vista de um modelo 3D (alvo, ângulo, distância) no seu modelador, e por chave no efeito Objetos 3D dos seus clipes: livre, ou num eixo. |
| biblioteca de objetos 3D, objetos 3D prontos, catálogo de objetos | a biblioteca de objetos 3D |  | `concept:object_library` | No modelador, Adicionar uma forma > objetos: 542 objetos prontos (móveis, animais, veículos, plantas...) para pôr num modelo. |
| agrupar, agrupar os objetos, desagrupar | agrupar objetos 3D | objetos, 3D, modelador, modelo | `concept:group_3d` | No modelador, os objetos agrupados movem-se, rodam e escalam juntos; Desagrupar separa-os. |

## Ferramentas de IA

| Termos | Significado | Contexto | Graph | Definição |
|---|---|---|---|---|
| gerador IA, ferramentas IA, gerar com IA, inteligência artificial | os geradores IA |  | `control:AddAI` | O botão IA da lista de médias: vídeo, colorização, máscara, borracha, cena 3D, música, efeitos sonoros, remix, legendas, dobragem; os modelos correm no computador. |
| gerar um vídeo, vídeo IA, texto para vídeo, vídeo a partir de uma descrição, criar um vídeo com IA | gerar um vídeo |  | `concept:text_to_video > control:AddAI` | A ferramenta Vídeo dos geradores IA (Wan 2.2): um vídeo de 1 a 5 s a partir de uma descrição, opcionalmente a partir de uma imagem; precisa de uma GPU NVIDIA ou Apple Silicon. |
| animar uma foto, dar vida a uma foto, imagem para vídeo, foto para vídeo | animar uma foto com IA |  | `concept:image_to_video > control:AddAI` | A ferramenta Vídeo dos geradores IA com uma imagem de referência: o vídeo parte dessa imagem e a descrição diz o que se mexe. |
| prompt, descrição, instrução | a descrição dada a um gerador |  | `concept:prompt` | O que o utilizador escreve a um gerador IA; para o vídeo, um LLM reescreve-a num prompt em inglês (mostrado à direita, editável). |
| assistente, assistente IA, chat, chatbot | o assistente IA |  | `concept:assistant` | O campo em baixo à direita da janela: um pedido em palavras, feito pelo assistente na interface, ou uma pergunta respondida a partir da documentação. |

## Monitor e reprodução

| Termos | Significado | Contexto | Graph | Definição |
|---|---|---|---|---|
| monitor, pré-visualização, visualizador, janela de pré-visualização | o monitor |  | `concept:monitor` | A imagem no meio da janela: a montagem (ou o média selecionado) no cursor de tempo, no modo 3D escolhido (anáglifo, lado a lado...). |
| reproduzir, reprodução, pausa, parar, reproduzir a montagem | reproduzir a montagem |  | `concept:playback` | Os botões por baixo do monitor: reproduzir, pausa, parar (volta ao início da reprodução) ou parar aqui, passos de uma imagem ou de alguns segundos. |
| ecrã inteiro, tela cheia | o leitor em ecrã inteiro |  | `concept:full_screen` | O botão de ecrã inteiro do monitor: a montagem reproduzida em todo o ecrã (ou um segundo ecrã, uma TV 3D) no seu modo 3D. |
| instantâneo, imagem fixa, exportar um quadro, guardar a imagem, capturar uma imagem | uma imagem fixa da montagem |  | `concept:snapshot` | O botão máquina fotográfica do monitor: a imagem no cursor de tempo com a qualidade da renderização, adicionada à lista de médias (as duas vistas lado a lado, ou o anáglifo do monitor). |
| captura de ecrã, captura de tela, copiar o ecrã, copiar a janela | uma cópia do ecrã |  | `concept:screen_copy` | O botão de cópia da barra principal: o monitor, a janela ou o ecrã copiado para a área de transferência (Ctrl+Shift+C). |
| qualidade de pré-visualização, resolução de trabalho, resolução da pré-visualização | a resolução do monitor |  | `concept:work_resolution` | A resolução a que o monitor calcula (DVD 576 linhas por omissão), nas definições ou no monitor; a renderização tem a sua. |

## Renderização, formatos, montagens

| Termos | Significado | Contexto | Graph | Definição |
|---|---|---|---|---|
| renderizar, renderização, exportar, exportar o vídeo, renderizar o vídeo, gerar o vídeo, vídeo final | renderizar a montagem num ficheiro de vídeo |  | `control:Render` | O botão Renderizar da barra principal: a montagem calculada com a qualidade da renderização num vídeo (formatos paralelo, cruzado, anáglifos, um olho...), com uma página web para o reproduzir. |
| anáglifo, anáglifos, lado a lado, paralelo, cruzado, vistas cruzadas, um olho, olho esquerdo, olho direito, Dubois | um formato 3D da renderização | !renderizar, renderização, exportar, ficheiro de vídeo, saída | `concept:render_format > control:Render` | Os formatos da renderização, escolhidos por caixas da sua janela, todos feitos numa passagem: _P paralelo (lado a lado), _X cruzado, _A e _Dubois anáglifos, _Left e _Right um olho. |
| exportar, exportar a imagem, exportar uma foto | uma imagem fixa | !imagem, foto, fotograma | `concept:snapshot` | Exportar uma imagem é o botão máquina fotográfica do monitor (uma imagem fixa da montagem no cursor de tempo), não a renderização de um vídeo. |
| formato de saída, formato de vídeo, contentor, mp4, formato de ficheiro | o formato do ficheiro renderizado |  | `concept:output_format` | A renderização escreve MP4 (H.264, ou H.265 em HDR) ou uma sequência de imagens; as disposições 3D escolhem-se por caixas (_P paralelo, _X cruzado, _A e _Dubois anáglifos, _Left, _Right). |
| codec, H.264, H.265, HEVC, codificador, compressão, taxa de bits, qualidade de vídeo | como o vídeo é codificado |  | `concept:codec` | A renderização codifica em H.264 (H.265 em HDR); a sua "Qualidade de vídeo" ajusta a compressão; os anáglifos podem manter as cores em resolução total (4:4:4). |
| resolução, tamanho do vídeo, 1080p, 720p, 4K, full HD, HD | o tamanho das imagens |  | `concept:resolution` | O número de linhas das imagens: a qualidade da renderização (renderização) e a resolução de trabalho (monitor) ajustam-se à parte; 576 (DVD) por omissão para o monitor. |
| proporção, relação de aspeto, formato de imagem, 16:9, 4:3, 9:16, retrato, paisagem, vídeo vertical | a proporção da imagem |  | `concept:aspect_ratio` | A relação largura / altura da saída; uma montagem vertical escolhe-se nas definições da saída; um média roda-se com as rotações do seu painel. |
| sequência de imagens, sequência PNG, imagens uma a uma | uma renderização em imagens |  | `concept:image_sequence` | A renderização pode escrever uma imagem por fotograma em vez de um vídeo (sem som). |
| página web, leitor HTML, leitor estéreo, página para ver | a página feita com uma renderização |  | `concept:html_player` | Cada vídeo renderizado recebe uma página .html ao lado, que o reproduz em todos os modos 3D num navegador. |
| renderizar a seleção, renderizar uma parte, exportar uma parte, renderizar o intervalo, vídeo dos clipes selecionados | renderizar uma parte da montagem |  | `concept:range_clip` | O botão câmara de vídeo do monitor: o intervalo de tempo (ou os clipes selecionados sozinhos) renderizado num clipe adicionado à lista de médias; a janela de renderização pode também renderizar só o intervalo. |
| montagem, sequência, sequência aninhada, submontagem, clipe composto | uma montagem do projeto |  | `concept:montage` | Um projeto contém várias montagens (a lista sob a lista de médias): cada uma as suas linhas do tempo; uma montagem renderizada pode ser posta como clipe noutra (aninhada). |

## HDR

| Termos | Significado | Contexto | Graph | Definição |
|---|---|---|---|---|
| HDR, alto alcance dinâmico, HLG, PQ, HDR10, Dolby Vision | um alto alcance dinâmico |  | `concept:hdr` | Imagens cuja luz ultrapassa o branco de um ecrã normal (vídeos HLG, PQ / HDR10, fotos HEIC / AVIF com gain map); lidas, calculadas (vírgula flutuante) e renderizadas em HDR quando os modos estão em HDR. |
| SDR, alcance dinâmico padrão, ecrã normal | um alcance de luz normal |  | `concept:sdr` | A luz de um ecrã normal, no máximo o branco; uma fonte HDR é levada a ela pela sigmoide por omissão (ou pelo efeito compressão HDR). |
| tone mapping, compressão HDR, converter HDR em SDR, altas luzes demasiado fortes | o efeito compressão HDR |  | `concept:tone_mapping > action:processor` | O efeito Compressão HDR da pasta Cores: uma sigmoide (contraste, meio, branco) que leva a luz de um clipe HDR a uma saída SDR. |
