# MobMind Changelog

## [fork pt-BR] Assistente de instalação dentro do jogo

### Novo
- **Assistente** (abre sozinho ao entrar num mundo enquanto faltar algo essencial; também pelo botão
  "Assistente" nas configurações e pelo comando `/mobmind assistente`). Confere e resolve com um clique:
  - **Ollama**: rodando? Se estiver fechado, "Abrir"; se não estiver instalado, baixa e abre o instalador.
  - **Modelo**: aponta o mod para a IA local e baixa o `gemma3:4b` pelo próprio Ollama, com barra de progresso.
  - **Voz**: baixa e extrai os 6 pacotes (reconhecimento Parakeet + 5 vozes Piper) em `~/MobMind-voz`,
    só os que faltam (tar do Windows; se falhar, 7-Zip ou WinRAR).
  - **Placa de vídeo**: detecta Radeon/Vega integrada e liga/desliga `OLLAMA_IGPU_ENABLE`, reiniciando o
    Ollama; mostra quanto do modelo ficou na placa.
  - **RAM**: avisa abaixo de 12 GB.
  - **Teste final**: mede o tempo de uma resposta da IA e toca uma frase com a voz.
- Fechar a tela não interrompe os downloads; "Cancelar tarefa" interrompe. "Abrir ao entrar: não" desliga
  a abertura automática (`setupAssistantAutoOpen`).

## [fork pt-BR] Falas seguidas: uma resposta só; trocas concluídas à vista

### Corrigido
- **Falas seguidas recebiam respostas separadas**: se o jogador fala de novo até 20 s depois do
  início do pedido, o pedido é cancelado e refeito com todas as falas juntas (o começo fixo continua
  no cache). Depois de 20 s a fala nova espera e vai no pedido seguinte. No máximo 2 refeitos
  seguidos (quem fala sem parar não adia a resposta para sempre).
- **Troca concluída era combinada de novo** (o modelo via a negociação no histórico): a situação
  mostra "Trocas JÁ concluídas (não refaça)" por alguns minutos. O mod não bloqueia repetir a troca:
  a recusa apareceria só no chat, com o aldeão dizendo "fechado", o que não parece natural.
- O presente que o mob joga para o jogador nunca é aceito de volta como "presente" do jogador.

## [fork pt-BR] Uma conversa por vez; IA aquecida ao entrar

### Corrigido
- **Falas seguidas viravam respostas atrasadas**: cada fala dita antes de o mob responder virava um
  pedido separado na fila, montado sem as respostas pendentes; cada resposta chegava respondendo à
  fala anterior (no teste: depois de a troca de 8 batatas ser concluída, chegou a resposta à fala
  velha e combinou outra troca de 5). Agora (`PendingTalk`) há uma conversa por vez por mob e
  jogador: o que for dito no meio fica guardado e vai num pedido só, já com a resposta anterior.
- **Primeira fala lenta (~90 s)**: ao entrar no mundo com o jogo em português, o mod "aquece" a IA
  local (carrega o modelo e lê as regras uma vez, no máximo a cada 20 min).

## [fork pt-BR] Decide antes de falar; pagamento não usado à vista; aldeão não "luta"

### Corrigido
- **Decisão antes da fala**: a resposta começa com `decision` (none, gift ou trade), obrigatória,
  e o acordo tem que bater com ela (senão não vale, com nota para a próxima fala). No teste o
  modelo dizia "não posso te dar nada de graça" e dava um trigo, ou agradecia um presente e tentava
  "devolver" as esmeraldas.
- **Pagamento não usado à vista**: "- Pagamento dele ainda não usado: 3 Esmeralda" na situação, com
  exemplo de troca fechada usando o que o jogador já entregou (antes ele cobrava de novo).
- **Aldeão e mercador ambulante não lutam**: o mod original os tratava como "neutros"; depois de
  apanhar eles miravam no jogador sem poder atacar, não fugiam e soltavam a conversa
  ("Aldeão solto: está atacando Jogador"). Agora fogem, como os outros mobs pacíficos.

## [fork pt-BR] Todos os acontecimentos em português; cochichos dos aldeões

### Adicionado
- Os 24 acontecimentos que faltavam ganharam texto em português (`EventsPt`): golem de cobre, troca
  e fúria dos piglins, guardas de estrutura (mansão, cabana da bruxa, naufrágio, ruínas), golem de
  ferro investigando estragos, dragão (cristal e renascimento), enderman com flecha, ovo gerador,
  laço (prender e soltar), armadura de cavalo, sela, montaria, animais da vila (laço e isca),
  lhamas do mercador (laço, montaria, devolução, vara de pescar), gato da bruxa e vara de pescar.
  Agora nenhum acontecimento chega à IA em chinês no jogo em português.
- Cochichos dos aldeões sobre o jogador ("...alguém... ...fica de olho nele...") em português.

## [fork pt-BR] Mob parado na conversa, quem dá o quê, respostas mais curtas

### Corrigido
- **Mob parado durante a conversa** (`ListenHold` com motivos): pensando > ouvindo/digitando >
  conversa. Novo: chat (ou tela de conversa) aberto olhando para o mob — ou logo depois de falar
  com ele — segura o mob enquanto você digita (renovado a cada 20 s); depois da resposta ele espera
  mais 25 s pela sua réplica (solta se você se afastar mais de 12 blocos). Fechar o chat não solta
  quem já está pensando. Início e fim de cada "parado" ficam no log com o motivo.
- **Quem dá o quê**: os campos do acordo agora dizem quem entrega (`mob_gives`/`mob_count` e
  `player_gives`/`player_count`); com `give`/`get` o modelo invertia a troca. A fala do jogador
  chega marcada: "Fala do JOGADOR ("eu" = ele, "você" = você, o mob)". Exemplo novo com o jogador
  oferecendo.
- **Respostas mais curtas e rápidas**: "1 ou 2 frases CURTAS; 3 só se ele pedir explicação"
  (o mob estava fazendo discursos de 100–150 palavras, 15–25 s só para escrever).
- **Menos releitura**: resumos de conversas antigas só depois de 90 s sem conversa (antes 20 s), e
  as lembranças ficam "congeladas" durante a conversa (entram na próxima). Antes, uma lembrança
  nova no meio da conversa fazia a IA reler tudo (+20–30 s por resposta).

## [fork pt-BR] Etapa 3: regras para a IA mais curtas e limpeza do código antigo

### Mudado
- **Regras reescritas** (≈20% menores, mais rápidas de ler): campos, regras e exemplos separados;
  exemplos com itens que raramente aparecem (carvão, lã, maçã) e o aviso "nunca copie estas falas",
  porque o modelo copiava exemplos ("Joga os dois pães que a batata é sua").
- **Amizade**: o formato da resposta só aceita de -10 a 10 e a regra diz que é a MUDANÇA, não o
  total (o modelo escrevia 45, 80, 88).
- **Lista do que o mob pode dar, com preços**: "Pão [bread] (vende 6 por 1 Esmeralda)" e
  "Você compra: 20 Trigo [wheat] por 1 Esmeralda" — referência de valor para presentes e trocas.
  Antes a lista de vendas só aparecia se a fala tivesse palavras de comércio.
- **Pechincha** (`bargain`) compara pelo item, não pelo nome: com o jogo em português o nome da
  oferta é "Pão" e a IA manda "bread", então o desconto nunca era aplicado.

### Removido
- Código de palavras-chave que adivinhava trocas e presentes pela fala (propostas "X por Y",
  pedido de presente, oferta do jogador, "fechado"/"não", contraproposta): substituído pelo campo
  `deal` + TradeService. Ficam em `PtTrade` só os nomes de itens, quantidades, nome do jogador,
  promessas e pedido de desconto.

## [fork pt-BR] Etapa 2: trocas e presentes conferidos pelo mod, com livro de entregas

### Mudado
- **TradeService**: a IA decide (campo `deal`); o mod confere e SEMPRE avisa quando não acontece
  (chat para o jogador + "Resultado da sua última resposta" na próxima fala do mob):
  item existe e o mob tem; a fala cita os itens; troca só de conversa com o jogador; valor justo;
  presente não paga troca; intervalo entre presentes.
- **Valor dos itens** (`ItemValues`): preço da lista de vendas do próprio mob, senão uma tabela
  (esmeralda = 1), senão a raridade. Troca recusada se o mob der muito mais do que recebe
  (tolerância: 1,5× para estranhos, 2,5× amigos, 4× melhores amigos). Presente limitado pelo valor
  (≈2 pães para estranhos, 1 esmeralda para amigos, 3 para melhores amigos; com medo, cede até 1,5).
- **Pagamento pelo livro de entregas** (`Deliveries`): o que o jogador entregou e não foi usado é
  crédito. A troca se completa quando há crédito, inclusive o que foi entregue ANTES de combinar
  (pagamento adiantado). Um caminho só para completar trocas (antes eram três cópias), sem a
  contagem do inventário do mob.
- **Troca por mob e jogador** (antes, por mob: um segundo jogador apagava a troca do primeiro).
- Com troca em aberto, o jogador ainda pode dar outros presentes, e o mob ainda pode dar presentes
  que não sejam da troca.
- Item diferente do combinado não é mais "golpe" (só a poção errada é).
- A regra "se o jogador já te pagou, entregue o combinado" saiu do pedido: a entrega é automática.
  A linha da troca mostra quanto já foi pago.

## [fork pt-BR] Etapa 1: cada conversa carrega o próprio texto; acontecimentos em português

### Corrigido
- **Chat digitado = voz**: no jogo em português, a mensagem no chat vai para o mob mais próximo pelo
  mesmo caminho da voz (antes ia embrulhada num texto em chinês, contava como "acontecimento", a
  amizade não avaliava insulto/gentileza e nome/promessas não eram guardados).
- **Fala trocada no meio**: o texto de cada pedido ficava num mapa global por mob e jogador; um
  acontecimento no meio (ex.: jogar itens enquanto o mob pensa) trocava a fala, e a resposta era
  casada com o texto errado. Agora cada pedido é uma "rodada" (`Turn`) que viaja até a resposta.
- **Histórico sujo**: acontecimentos chegavam à IA em chinês e eram gravados no histórico; o modelo
  respondia copiando exemplos ("Joga os dois pães que a batata é sua") e isso também ficava gravado.
  Ao entrar com o jogo em português, mensagens em chinês e as respostas a elas saem do histórico.
- Troca concluída vira aviso no chat ("Troca concluída com Aldeão: ..."), sem pedir fala à IA.
- Troca só nasce de conversa com o jogador; resposta a acontecimento pode no máximo dar presente.

### Adicionado
- `EventsPt`: 45 acontecimentos em português (ataque, socorro, presentes, comida, equipamento,
  cama, casa, posto de trabalho, vandalismo, sino, baú, plantação, animais, fogo, alagamento,
  cumprimento, provocação no criativo...). Vão para a IA e para o histórico como
  "[Acontecimento] ...". Acontecimento ainda sem texto em português (piglin, dragão, lhama,
  cavalo, gato da bruxa, golem de cobre, ovo gerador...) não vai para a IA no jogo em português.
- Testes sem bibliotecas: `src/test/java/com/mobmind/PtSelfTest.java` (tom da fala, ameaças,
  acontecimentos sem chinês, registro de entregas).

## [fork pt-BR] Fala e troca combinam; o mob sabe o que recebeu de verdade

### Corrigido
- Contraproposta não vira troca: o `deal` só vale com acordo FECHADO (o mob aceitou o que o jogador
  propôs, ou o jogador aceitou a contraproposta). Novo exemplo no pedido.
- O acordo só é registrado se a fala cita os itens dele (antes: a fala dizia "dois pães e uma cenoura"
  e o mod registrava outra coisa).
- Troca nova não apaga a anterior em silêncio: aviso "Troca anterior cancelada" no chat; repetir a
  mesma troca não gera aviso duplicado.

### Adicionado
- **Entregas de verdade**: a cada fala o mob recebe o que de fato recebeu e deu nos últimos 5 minutos
  ("ele te deu nada; você deu 1 Cenoura"). Se o jogador mente ("te dei os pães"), o mob percebe.

## [fork pt-BR] A IA decide presentes e trocas; ameaças têm consequência

### Mudado
- **Presente ou troca: quem decide é a IA**, não mais palavras-chave na fala. A resposta ganhou o campo
  `deal`: `{"give":"bread","give_count":10}` (presente) ou com `"get":"emerald","get_count":1` (troca).
  O mod só confere se o item existe e se o mob pode dá-lo (lista "Você pode dar" no pedido: presentes
  típicos, inventário e lista de vendas). Corrige "me dá 20 pães nesse diamante" virar presente de 4 pães
  e "me vende 10 pães a uma esmeralda" ser aceito sem criar a troca.
- Troca combinada e ainda não paga aparece no pedido, para o mob não esquecer nem refazer o acordo.
- Presente decidido pela IA: até 16 itens (antes 4–6), com o mesmo intervalo de 3 minutos.

### Adicionado
- **Ameaças**: ação `help` — aldeões chamam os golens de ferro da vila (até 4); outros mobs chamam o
  bando do mesmo tipo. A IA escolhe como reagir pela coragem e índole: ceder com medo (presente e
  foge), fugir, chamar ajuda ou atacar. Aldeão que "ataca" chama o golem (antes não acontecia nada).
- Ameaça fica na memória do mob ("Ele me ameaçou de morte") e corre pela vila (fama −).

## [fork pt-BR] Itens em português na fala e uma voz para cada mob

### Adicionado
- **5 vozes Piper pt-BR**: faber, cadu, jeff, miro (masculinas) e dii (feminina). Com o jogo em português,
  cada mob usa uma delas (fixa por mob) e uma velocidade de fala própria. O instalador baixa todas
  (~60 MB cada). Desligar: `ttsMultiVoicePt: false`; tirar uma voz: `ttsSkipVoices`.
  Medido no PC alvo: 0,6–1 s por frase (o Piper atual leva 0,6 s).
- Suporte ao Kokoro em português (`setLang("pt-br")`, vozes pf_dora/pm_alex/pm_santa) para PCs mais fortes.
  Não é o padrão: no PC alvo levou ~5,3 s por frase (versão int8: ~10,6 s), contra 0,6 s do Piper.

### Corrigido
- Nomes de item em inglês na fala ("um emerald"): o pedido mostra os itens em português (tradução do
  próprio jogo) e uma rede de segurança troca o que escapar ("dois breads" → "dois pães",
  "um emerald" → "uma esmeralda"). O inglês fica só entre colchetes, para o campo de desconto.

## [fork pt-BR] Fala pode ser mais longa quando precisa

### Mudado
- Limite duro da fala subiu de 180 para 450 caracteres (cabe 4–5 frases). O prompt pede 1–2 frases
  normalmente e até 4 quando o jogador faz pergunta longa ou pede explicação.

## [fork pt-BR] Reputação na vila e resumo de conversas antigas

### Adicionado
- **Reputação na vila** (`behavior/VillageReputation`): o que você faz com um aldeão ou golem de ferro
  se espalha para os vizinhos num raio de 48 blocos. Eles recebem ~30% da mudança de amizade e uma
  lembrança ("Ouvi dizer que ele atacou o Bento"). Vale para troca honesta (+), presente (+),
  promessa cumprida (+), ataque (−), estrago na vila (−) e tentativa de enganar (−).
  A mesma notícia só se espalha uma vez por minuto (bater várias vezes seguidas conta uma vez).
  Na conversa, o mob sabe a sua **fama na vila** (média da amizade dos vizinhos).
- **Resumo das conversas antigas** (`ai/ConversationSummarizer`): quando o histórico enche, o trecho
  que sai vira uma frase de lembrança ("Conversamos: ele contou que mora perto do rio"). O resumo só
  roda com a IA livre (ninguém falando há 20 s) e é cancelado se você começar a falar. Até 3 resumos
  por mob; memória por mob/jogador passou de 8 para 10 lembranças.

- **Presente por conta própria só para amigos** (amizade ≥ 50). Pedidos ("me dá um pão") continuam
  valendo com qualquer amizade, se o mob aceitar. Modelos pequenos davam presente à toa.
- Comparação de modelos no PC alvo (prompt real, 9 situações, jogo aberto, GPU Vega 11):
  gemma3:4b continua o padrão (mais coerente, ~25 s); qwen3:4b é ~3× mais rápido (~9 s) mas
  distribui presentes à toa e confunde quem dá o quê; qwen3.5:4b foi mais lento e incoerente.

### Removido
- Intervalo mínimo de 40 s entre comentários automáticos: deixava o mob calado em reações importantes
  (ex.: apanhar logo depois de outro mob comentar algo). A sua fala continua cancelando comentários em andamento.

## [fork pt-BR] Varredura: desempenho do servidor, fila da IA e relação com os mobs

### Desempenho
- **Busca de blocos pela paleta das seções** (`util/BlockScan`): TNT, fogo, plantação alagada, feno e
  plantações maduras. Seções sem o bloco procurado são puladas sem ler nada. Antes, só a busca de TNT
  lia ~17 mil blocos por mob a cada segundo; a de fogo, ~9 mil blocos por aldeão a cada 2 s, com busca
  de nome (texto) por bloco.
- **Tarefas periódicas escalonadas**: os contadores começam defasados, para várias varreduras não
  rodarem no mesmo tick.
- **A sua fala interrompe comentário automático**: se outro mob estiver usando a IA para um comentário
  espontâneo, ele é cancelado quando você começa a gravar.
- **Intervalo mínimo entre comentários automáticos** (`autoEventMinGapSeconds`, padrão 40 s, somando todos os mobs).
- Log "TntFear.tick called" (1 linha por segundo) removido.

### Relação com os mobs
- O mob **lembra o seu nome** ("meu nome é Lucas", "pode me chamar de Lu") e passa a te chamar por ele.
- **Promessas**: "vou te trazer 10 trigos" vira lembrança; ao entregar o item, o mob registra que você
  cumpriu e a amizade sobe +5.
- **Sem repetir o mesmo aviso**: monstros por perto só entram no pedido quando mudam ou depois de 90 s.

### Corrigido
- "2 packs de pão" entregava **1 pão**: agora "packs", "pacotes", "stacks", "dúzias" (plural),
  "meia dúzia" e "vinte e cinco" são entendidos (até 9 packs).
- Recompensa maior que um pack é entregue em montes de 64.
- Com o inventário quase cheio, a recompensa inteira caía no chão além da parte que coube (itens duplicados).
- O medo de TNT quase nunca rodava (o intervalo era checado em dois relógios que não se alinham).

## [fork pt-BR] gemma3:4b e GPU integrada

### Mudado
- Modelo recomendado passa a ser **gemma3:4b** (português muito mais coerente que o qwen2.5:3b no teste
  com 9 situações reais do mod). Com a GPU integrada ligada (`OLLAMA_IGPU_ENABLE=1`), fica 100% na GPU (2,7 GB).
- Situação mais enxuta: vida do mob só quando ferido, modo só quando criativo, monstros só quando há,
  lista de vendas só quando o assunto é comércio, sem repetir o item na mão. Menos tokens relidos por fala.

### Corrigido
- Modelos sem modo de pensamento que recusam o campo `think` (gemma3, llama) recebem o pedido de novo sem ele.
- Linha "Jogador:" duplicada na situação virou "Estado do jogador:".

## [fork pt-BR] Diálogo mais geral: exemplos, quem dá o quê, prompt mais enxuto

### Mudado
- **Exemplos no prompt** (oferecer presente, pedir presente, recusar, trocar, ofensa, seguir) e uma
  regra de perspectiva ("te dou X" = o jogador dá; "me dá X" = o jogador pede). Ensina o modelo
  pequeno em situações gerais, não só nos casos que o mod reconhece.
- **Regras antes da personalidade**: são iguais para todos os mobs, então ao trocar de mob o Ollama
  reaproveita essa parte do cache e só lê a personalidade nova.
- **Sem o campo "barter" no pt**: a troca já é lida da fala do jogador; o modelo deixa de inventar trocas
  e gera ~10 tokens a menos por resposta (~1,5 s no processador).

### Corrigido
- "Quero te dar umas esmeraldas" era lido como PEDIDO de esmeraldas e o mob tentava dar uma.
  Agora o mod reconhece que o jogador está oferecendo, avisa a IA e impede o mob de "devolver" presente.
- "Te dou X se você me der Y" passa a ser lido como troca.
- "Você me dá 10 pães por uma esmeralda?" (no começo da frase) voltou a ser lido como troca.

## [fork pt-BR] Pedir presente funciona

### Corrigido
- Pedir um item de presente ("me dá 5 pães", "pode me dar uma maçã?") e o mob aceitar ("tá bom",
  "pode ser", "fechado") agora entrega o item. Antes só entregava se o mob dissesse "toma" ou marcasse
  a ação de presente, e o modelo pequeno quase nunca fazia isso.
- O pedido vale para a resposta seguinte também ("então você vai me dar o pão?" → "fechado"),
  mantendo a quantidade pedida antes.
- Diminutivos reconhecidos nos itens ("pãezinhos", "ossinhos", "maçãzinhas").
- A "troca" que o modelo às vezes inventa sozinho não bloqueia mais o presente.

## [fork pt-BR] Conversa mais confortável: mob parado, mira de longe, presentes

### Adicionado
- **O mob fica parado olhando para você** enquanto você grava, enquanto a IA pensa e por alguns
  segundos depois da resposta (tempo de ler/ouvir). Solta sozinho se ele apanhar, entrar em briga,
  se você se afastar mais de 32 blocos, ou se a resposta for seguir, fugir ou atacar.
- **Alvo travado no começo da gravação**: o mob escolhido não muda se ele andar ou se você virar a câmera.
  O canto da tela mostra com quem você está falando ("● Gravando ... → Aldeão").
- **Mirar de longe**: olhar para um mob escolhe ele a até 24 blocos (dobro do raio de conversa),
  com linha de visão. Sem mira, vale o último mob com quem você falou (por 2 min) e depois o mais próximo.
- **Aviso "Aldeão está pensando... 12s"** no canto da tela até a resposta chegar.
- **Mob dá o que diz que vai dar**: se a fala diz "toma, dois pães", ele joga 2 pães de verdade
  (item da lista de presentes dele ou do inventário, com limite de quantidade; 1 presente a cada 3 min).
  Aviso no chat: "Aldeão te deu: Pão ×2".
- **Aviso ao receber presente**: "Aldeão recebeu: Pão ×3" no chat, na hora.
- Frases em português para "me segue", "fica aqui / para de me seguir" e "olha o que eu construí".

### Mudado
- Entregar itens ficou mais fácil: antes era preciso estar a 1,5 bloco do mob; agora até 4 blocos
  (o item precisa cair a até 2 blocos dele).
- Distância máxima aceita pelo servidor para uma fala subiu de 22 para 28 blocos.

## [fork pt-BR] Mobs mais espertos: memória, afinidade, contexto do mundo e cache

### Adicionado
- **Memória de longo prazo**: cada mob lembra o que aconteceu com cada jogador (trocas, presentes
  dados e recebidos, ataques, vandalismo, tentativas de enganar), com data relativa ("ontem", "há 3 dias").
  Até 8 lembranças por mob/jogador, salvas em `mobmind.json` (chave `memories`).
- **Contexto do mundo em português**: fase do dia (avisa quando está escurecendo), dia do jogo, tempo
  (chuva, neve, tempestade), bioma, vida/fome/armadura do jogador, item na mão, monstros num raio de
  16 blocos e o estado do próprio mob (na água, pegando fogo, montado).
- Log `[MobMind][cache]` com uma impressão digital de cada mensagem do pedido, e o log `[perf]` agora
  mostra quantos tokens vieram do cache do Ollama.

### Mudado
- **Afinidade conferida pelo mod**: gentileza nunca baixa a amizade, ofensa ou ameaça sempre baixa,
  conversa normal (negociar, perguntar) varia no máximo de -1 a +3.
- **Histórico em blocos**: a janela de conversa enviada à IA anda de 4 em 4 mensagens em vez de 2 em 2,
  então o começo do pedido se repete e o Ollama reaproveita o que já leu (cerca de metade das falas
  deixa de reler o histórico).

## [fork pt-BR] Cancelar gravação e reconhecimento de itens mais robusto

### Adicionado
- **Shift (agachar) cancela a gravação** em andamento, sem enviar. O HUD mostra "V envia, Shift cancela".
- Reconhecimento de itens em três camadas, para todos os itens (substitui o remendo só do pão):
  1. nomes em inglês de todos os itens ("diamonds", "iron sword"), porque o reconhecimento às vezes troca de idioma no meio da frase;
  2. tolerância a erros pequenos ("esmeraudas", "diamantis"), só depois de uma quantidade e nunca para palavras comuns;
  3. lista separada de erros conhecidos que não se parecem com a palavra ("punches" → pão).

## [fork pt-BR] Terceiro teste: trocas confiáveis

### Corrigido
- **Recompensa entregue antes do pagamento** (defeito do original): se o mob já tinha o item combinado (ex.: diamante de uma troca anterior), a troca era concluída na hora. Agora o mod anota quanto o mob já tinha ao fechar o acordo e só conta o que chegar depois.
- **Contraproposta tratada como aceite**: "Claro, mas pensei em 3 esmeraldas por 25 pães" não fecha mais a troca. "mas/que tal/em vez" seguido de outra oferta = contraproposta; "fechado"/"combinado" continuam valendo; "não me engane" não é recusa.
- **Pechinchas inventadas**: em português, a pechincha de preço (`bargain`) só é aplicada se o jogador pediu desconto.
- **Proposta esquecida**: o mob aceitava ("combinado") numa fala seguinte, sem proposta, e nada acontecia. Agora a última proposta fica valendo por 3 minutos.
- **"te dou X e você me dá (em troca) Y"** e "em troca" sem "de" passam a ser entendidos; "quero te dar" conta como oferta, não pedido.
- **"pães" ouvido como "punches"/"pains"** pelo reconhecimento: tratado como pão.
- **Frases ambíguas** ("30 pães por um diamante"): se o jogador não tem o que daria, mas tem o outro lado, a proposta é invertida.

### Alterado
- A IA recebe a proposta já entendida ("ele te dá 1 diamond; você daria 30 bread") na situação atual, para o modelo pequeno saber exatamente o que está aceitando.

## [fork pt-BR] Segundo teste: trocas, fila e reconhecimento rápido

### Adicionado
- **Parakeet TDT v3** (NeMo transducer) como reconhecimento de voz: entende português, detecta o idioma sozinho e é muito mais rápido que o Whisper no processador. Suporte no JNI e no executável; a detecção automática prefere o Parakeet e troca sozinha quando a pasta atual está dentro das pastas padrão. O instalador agora baixa o Parakeet.
- Log `[MobMind][voz]` com o texto transcrito, o tempo e a duração do áudio; log do que o jogador falou para cada mob.
- **Formato de resposta obrigatório** (JSON schema no Ollama): `say` nunca vazio; `bargain`/`barter` opcionais (resposta mais curta = mais rápida).

### Corrigido
- "um diamante por 20 pães" virava "Lã Branca + Diamante": "lá" sem acento era lido como "lã". Aliases ambíguos removidos (lã, pena, linha, tinta) e propostas com o mesmo item dos dois lados são descartadas.
- Eventos automáticos ocupavam a IA no meio da conversa (falas esperavam 6–12 s): com IA local, ficam quietos por `autoEventQuietSeconds` (45 s) depois de o jogador falar.
- `instalar-voz-pt.bat` tinha um trecho duplicado (edição anterior); reescrito limpo.

### Alterado
- Mensagem de troca combinada só diz o que você dá e recebe (sem a instrução da tecla Q).

## [fork pt-BR] Correções do primeiro teste

### Corrigido
- **Voz não funcionava no runClient**: a biblioteca nativa do sherpa-onnx (`sherpa-onnx-native-lib-win-x64`) só entrava no .jar final (`include`), não no classpath de desenvolvimento → "no sherpa-onnx-jni in java.library.path". Adicionado como `runtimeOnly`.
- **Troca aceita mas não acontecia**: o modelo pequeno respondia "1 diamante por 15 ferros" como `bargain` (pechincha de preço) em vez de `barter`, e o acordo nunca era criado. Agora, em português, os itens da troca vêm da **frase do jogador** (`PtTrade`: entende "troco X por Y", "me dá Y por X", "X meu por Y seus", quantidades por extenso, plurais) e a IA só decide se aceita.
- Instruções de troca mais claras no pedido (pechincha ≠ troca; dizer "fechado"/"combinado" ao aceitar).

### Alterado
- Troca combinada em português: aviso direto no chat (o que jogar, a até 2 blocos, e o que recebe) em vez de outra chamada à IA para o mob "confirmar" (economiza 15–20 s).

## [fork pt-BR] Voz em português

### Adicionado
- **Reconhecimento Whisper** (entende português), na biblioteca embutida e no executável. Detecta sozinho a pasta `sherpa-onnx-whisper-*`, prefere os arquivos `int8` e usa o idioma do jogo (pt_br → "pt"); `sttLanguage` diferente de "zh" tem prioridade.
- **Filtro de alucinações do Whisper**: descarta "Legendas pela comunidade Amara.org", "Obrigado por assistir" etc. e remove anotações como [Música].
- **Variação de voz por mob** (`ttsVaryPerMob`): com modelos Piper (uma voz só), cada mob fala numa velocidade levemente diferente e estável.
- Guia `docs/VOZ-PT.md` com links e passo a passo.
- **Configuração automática da voz**: ao iniciar e ao entrar num mundo, o mod procura modelos em `~/MobMind-voz` e `<jogo>/mobmind-voz` e preenche as pastas sozinho (só se estiverem vazias ou inválidas).
- **`instalar-voz-pt.bat`**: baixa e extrai Whisper base + Piper pt-BR em `~/MobMind-voz` usando curl/tar do Windows; pula o que já existe e refaz o que estiver incompleto.

### Alterado
- A biblioteca embutida não exige mais os executáveis do sherpa-onnx: basta a pasta do modelo. O executável vira alternativa opcional.
- Reticências viram vírgula normal (não a vírgula chinesa) em texto não chinês, antes da síntese.

## [fork pt-BR] Otimização 2 — pedido compacto em português

### Adicionado
- **Modo português**: jogadores com o jogo em português (pt_br/pt_pt) recebem um pedido próprio, curto, em português; os mobs respondem em pt-BR (nomes de itens no JSON continuam em inglês, como o código exige).
- **50 personalidades compactas** em `personas_pt.json` (~120 tokens cada, contra ~870 do original em chinês). Só a descrição da índole sorteada vai para a IA.
- **Ordem amiga do cache**: regras e personalidade (fixas) primeiro; situação atual (amizade, vida, hora, ambiente, rancores, ofertas) junto da última fala. Em conversas seguidas com o mesmo mob, o Ollama reaproveita a leitura do começo.
- **Modo JSON do Ollama** (`ollamaJsonMode`, padrão ligado): força JSON válido, essencial para modelos de 1B–3B.
- Tradução da interface (`pt_br.json`) e humor do HUD em português.
- Rancores (gravados em chinês pelo original) traduzidos no pedido em português.

### Corrigido
- Jogo em português (ou qualquer idioma que não seja chinês/inglês) caía no modo **chinês**; agora usa inglês, ou o modo português.
- Detecção de idioma pelo título "…Settings" quebraria com a tradução; agora verifica se o texto tem caracteres chineses.
- Falas em português eram tratadas como inglês e o mod pedia "responda em inglês".

## [fork pt-BR] Otimização 1 — fila com prioridade e limites

### Alterado
- **Fila com prioridade**: falas do jogador (voz/chat) esperam na fila (até `playerWaitSeconds`) e têm preferência; eventos automáticos só rodam se houver vaga livre e ninguém esperando, senão são descartados em silêncio (antes: até 3 chamadas em paralelo e "IA ocupada" para o jogador).
- **Pedidos simultâneos**: `maxParallelRequests` (0 = automático: 1 para IA local, 3 para nuvem).
- **Respostas no chat**: `chatResponders` (0 = automático: 1 mob para IA local, 3 para nuvem; antes sempre até 3).
- **Histórico enviado à IA**: `historyMessages` = 8 (antes 40 mensagens fixas).
- **Contexto do Ollama**: `ollamaContextSize` = 4096 (antes 8192 fixo); `ollamaKeepAlive` configurável.
- **maxTokens** padrão 300 (antes 2048).
- **Eventos automáticos sem IA**: `autoEventsUseAi` = false desliga as reações automáticas para PCs fracos.

### Adicionado
- Linha `[MobMind][perf]` no log a cada resposta do Ollama: tempo de carregamento, tokens lidos e gerados e velocidade de cada etapa.

## 1.2.5

### Added
- **Village Pet Protection**: Cats, wolves, and parrots are now recognized as village pets. Leashing them or luring them away with food (cod/salmon for cats, bones/meat for wolves, seeds for parrots) triggers nearby villagers to confront the player in a more worried, protective tone. If the pet is tamed and its owner is a nearby villager, the owner will personally run over to stop you.
- **Village Granary Chests**: When villagers have excess crops (wheat, carrots, potatoes, beetroots) and no existing chest nearby, they will automatically place a village chest on stable natural ground. These chests come with a proper loot table (`mobmind:chests/village_granary`) containing bread, wheat, seeds, vegetables, hay blocks, and farm tools. The chest appears unopened to Jade/WTHIT ("里面会是什么？") for the first 3 seconds before villagers start depositing items into it.
- **House Fire Panic**: If a villager detects fire or lava within 10 blocks (excluding campfires/soul campfires) OR catches fire themselves, they will panic and run toward the nearest player screaming for help to put out the fire. Villagers distinguish between regular fire and lava, and burn victims additionally cry "I'm on fire!" Creative-mode players also trigger the alert. Detection range expanded to 32 blocks, added debug logging, and removed the `isPlayerPlaced` filter on fire blocks (fire is fire regardless of origin).
- **Bone Meal Crop Fertilizing Thanks**: When a player uses bone meal on village crops (any crops, regardless of who planted them), nearby farmer villagers will thank the player for helping the crops grow faster (+1 friendship, 60-second cooldown). Works on wheat, carrots, potatoes, beetroots, and any block with an AGE growth property.
- **Crop Flood Protection**: If water flows onto village farmland (water directly above farmland blocks, washing away crops), nearby villagers will detect it and angrily run over to the player yelling at them to block the water immediately before all crops are destroyed. Farmers are especially furious. -2 friendship, 30-second cooldown per player. Excludes player-created farmland. Nether/End excluded.
- **Village Bell Destruction Response**: Breaking the village bell now properly triggers nearby villagers to react with extreme anger. The bell is treated as the most important village structure (raid alarm/meeting point), so villagers are far more upset about it than other vandalism. Uses `anyNearby=true` + fallback villager search (same as container/job block detection) so villagers always respond, with a dedicated `scoldVillageBellDestroyer` response and stronger friendship penalty. Grudge lasts 20 minutes.
- **Expanded Livestock Tempt Items**: Added support for rabbits (carrots/golden carrots/dandelions), mooshrooms (wheat), donkeys, mules (golden apples/golden carrots/sugar/wheat/apples), camels (cactus), cats, wolves, and parrots to the livestock luring detection system.
- **Raw Potato Storage**: When villagers are at full health and store potatoes in chests, they now store raw potatoes (POTATO) instead of baked potatoes (BAKED_POTATO), which is more realistic for a granary.

### Changed
- **Hay Bale Placement Rules**: Hay bales now only stack on whitelisted natural ground: grass blocks, dirt paths, sand, red sand, gravel, stone, cobblestone, and mossy cobblestone. They will never be placed on dirt, farmland, or in the middle of crop fields. The vertical stacking check now scans all the way down through existing hay bales to ensure the very bottom of a hay pillar is not on a container.
- **Container Tops Always Clear**: Hay bales can never be placed on top of any container block (chests, barrels, shulker boxes, etc.). Container tops will always remain air blocks.
- **Crafting Table Job Block**: Crafting tables are now recognized as villager job blocks. Using or breaking a crafting table near a villager will trigger them to come over and ask what you're doing with their tools, the same as other workstations.
- **Villager Crop Storage**: Carrots, potatoes, and beetroots are now also stored in village chests when harvested (not just wheat).

### Fixed
- **Hay Bales on Chests**: Fixed hay bales being placed directly on top of chests and blocking access. New `isBlockAboveContainer` check ensures no hay pillar can be built on a container surface.
- **Hay Bales on Farmland/Dirt**: Fixed hay bales being placed on dirt blocks and farmland, disrupting crop fields. Restricted to natural ground whitelist and added `isInFarmland` exclusion zone.
- **Villager No Response to Workbenches**: Fixed crafting tables not being recognized as job blocks, causing villagers to ignore players using them. Added `CraftingTableBlock` to the `isJobBlock` check.
- **Villager-Killed Animal Drops**: Animals killed by villagers no longer drop any items or experience (matching the behavior where villagers hunt for food and consume it directly).

## 1.2.4

### Added
- **Nitwit Villager Gossip**: When a player talks to a village nitwit, nearby non-nitwit villagers (within 16 blocks) will now interject and advise the player not to bother with him—exasperated, pitying, or dismissive in their own style. Up to 2 villagers chime in per conversation with a 30-second cooldown per nitwit to prevent spam.
- **Villager Whisper Gossip**: When a player wanders inside a village structure, two nearby villagers (within 16 blocks, 4+ blocks away from the player) will occasionally whisper to each other about the player. The player only catches faint fragments ("...that guy again..." / "...he's a good one...") as a grey system message—no dialogue popup, barely audible. Fragments are chosen based on friendship level and active grudges. 15% trigger chance per 30-second check, 90-second cooldown per player.
- **Farmer Crop-Planting Gratitude**: When a player plants crops (wheat, carrots, potatoes, etc.) inside a village structure, a nearby farmer villager will come over and thank them for helping with the farm work (+2 friendship). 120-second cooldown per player.
- **Tempt Item Reaction**: When a player holds an item that attracts a supported mob (e.g. red mushroom for zombie horses, warped fungus for striders), the mob will react—drawn to the item, sniffing the air, wanting to follow. Checked every 2 seconds, 30-second cooldown per mob.
- **Player Skin Gender Recognition**: Mobs now detect the player's skin model (slim/Alex = female, classic/Steve = male) via the GameProfile textures property, and address the player accordingly. Female players may be called "姐姐/小姐/美女/姑娘" (or "sister/lady/miss/pretty lady" in English mode); male players may be called "哥哥/先生/帅哥/小伙子" (or "brother/sir/mister/handsome"). Result is cached per player.
- **Unleash Reaction**: When a mob's lead is removed—by right-clicking the mob, breaking the fence post, or the lead snapping from distance—the mob reacts with relief at being free again. Iron Golems regain their dignity, villagers smooth their clothes and grumble or thank the player, Happy Ghasts hum with joy and rise up. +3 friendship recovery. Checked every 1 second, 8-second cooldown per mob.
- **Livestock Luring/Leashing Confrontation**: When a player holds a tempt item (wheat for cows/sheep, carrots for pigs, seeds for chickens, etc.) to lure passive animals away from a village, or puts a lead on them, nearby villagers will notice and confront the player—asking what they're doing and accusing them of trying to steal village livestock. 30-second cooldown per player.
- **Village Iron Golem Guard**: When a player breaks blocks or opens containers inside a village structure, nearby Iron Golems (within 16 blocks) will now walk over with heavy footsteps to investigate/warn the player. Repeated offenses (5+) or low friendship will provoke the golem into attacking. Iron Golems use context-aware prompts depending on what was broken (container/job block/village property).
- **Spawn Egg Reaction**: Using any spawn egg on a supported mob triggers a reaction. Same-type eggs (e.g. villager egg on a villager) make the mob suspicious about being duplicated ("Are you trying to replace me? Make an army?"); different-type eggs (e.g. cow egg on a villager) make the mob confused about what the player is trying to summon and why they used it on them.
- **Local Ollama Support**: Native `/api/chat` endpoint support for running the mod fully offline with any local Ollama model. No external API key required.
- **Village Property Protection**: Villagers guard hay bales (food reserves), dirt paths, cauldrons, and all village public property. Breaking these triggers scolding with context-aware prompts.
- **Job Block Guard**: Breaking villager workstations (composter, blast furnace, smoker, cartography table, grindstone, stonecutter, loom, brewing stand, lectern, fletching table, smithing table, barrel) triggers villager complaints about losing their job.
- **Job Block Use Reaction**: Right-clicking/using a villager's workstation (composter, cartography table, etc.) triggers the villager to come over and ask what you're doing with their tools.
- **Leash Reaction**: Leashing supported mobs (iron golems, villagers, animals, happy ghasts) triggers angry protests. Only mobs that can actually be leashed in vanilla trigger the reaction. Iron golems and villagers are provoked; iron golems may attack. Happy ghasts feel degraded being tethered to the ground.
- **Fishing Rod Hook**: Hooking supported mobs with a fishing rod triggers reactions. Iron golems/hostile mobs attack; villagers protest; others complain based on friendship.
- **Riding Equipment Reactions**: Saddling skeleton horses, zombie horses, or striders triggers AI responses. Horse armor gives gratitude. Warped fungus attracts striders with excitement. Zombie horses require taming; skeleton horses and striders do not.
- **Riding Reaction**: Mounting skeleton horses, zombie horses, or striders triggers AI responses. Skeleton horses feel a strange sense of purpose carrying the living; zombie horses groan with acceptance; striders shiver and click.
- **Village Livestock Protection**: Killing cows, pigs, sheep, chickens, horses, etc. near a village triggers nearby villagers to scream in horror and anger. Shearing village sheep without permission also triggers complaints.
- **Farmland Trample Reaction**: Jumping on farmland triggers nearby farmers to react. Trampling crops destroys them and causes the farmer to rush over furiously demanding compensation.
- **Grudge Memory System**: Mobs now remember grudges for 10 minutes. Even after attack targets are cleared by vanilla AI, the system prompt informs the mob about recent wrongs (attacks, house breaking, theft, leashing, etc.), keeping them angry and cold toward the offender.
- **Nitwit Villager Persona**: Village nitwits speak slowly with simple words, sometimes get confused or say silly things. Other villagers may tell visitors not to bother talking to them, but they're kind-hearted despite being dim.
- **Baby Mob Persona**: Baby mobs speak in a childlike way—short sentences, lots of emotion, easily excited or scared. They look up to adults and may call the player "big person."
- **Nether Structure Guards**: Ruined portals and nether fortresses are now guarded by zombified piglins and piglins.
- **Dungeon/Temple Guards**: Dungeons, desert pyramids, jungle temples, and trial chambers are guarded by nearby monsters when blocks are broken or containers looted.
- **Village Scold Prompts**: New context-aware prompts for village vandalism — hay bales are called out as "winter food supply," other blocks as "village public property."
- **Mod Menu Integration**: Config button added to the Mods list via Mod Menu entrypoint (optional dependency, `suggests: modmenu:*`).

### Changed
- **All Log Messages Now English**: All 86 LOGGER.info/warn/error calls across 18 source files have been translated from Chinese to English. Log output is now fully English for consistency.
- **Conversation Memory Doubled**: Memory limit increased from 20 to 40 messages (20 rounds of dialogue), so mobs remember more context.
- **Scold Cooldown Reduced**: Reduced from 5 minutes to 30 seconds so repeated block breaking continuously triggers villager complaints.
- **Structure Guard Range Expanded**: Guards (witches, vindicators, evokers, drowned, etc.) now detect block breaking within 16 blocks instead of 6, fixing cases where witch hut/woodland mansion guards never triggered.
- **Village Guard Range Expanded**: Villagers within 16 blocks can sense block breaking in village structures (up from 8).
- **Cauldron Detection**: All cauldron types (water, lava, powder snow) are now recognized as village public property.
- **Farmer-Only Crop Protection**: Only villagers with the Farmer profession react to crop breaking and farmland trampling. Other villagers no longer falsely complain about crops.
- **Livestock Kill Prompts**: Villagers now emphasize that killed animals are ones they raised and let roam free ("we raise them ourselves and let them roam free around the village"), making the scolding feel more personal.

### Fixed
- **Villager Profession Detection on MC 26.2**: Fixed `VillagerData.getProfession()` no longer existing in MC 26.2 — replaced with `profession()` (returns `Holder<VillagerProfession>`) and `ResourceKey.identifier().getPath()` comparison. Farmer-only crop protection and Nitwit/Baby persona detection work again.
- **Trade Pricing (Friendship)**: Fixed friendship-based trade pricing not working. Mixin now injects at HEAD of `Villager.setTradingPlayer()`. Small price adjustments that round to 0 now apply at least 1 item change. Friendship < 20 → +30% price; friendship ≥ 80 → -25% price.
- **Structure ID Detection**: Replaced reflection-based `getResourceKey` with direct `Registry.getKey()` API call, fixing village structure detection that silently failed in MC 26.2.
- **Player-Placed Blocks**: All blocks placed by the player (hay bales, torches, doors, crops, etc.) no longer trigger villager guards. A placement tracking system records player-placed positions and excludes them from village protection.
- **Composter Detection**: Added Block ID fallback (`composter`) for farmer workstation detection in MC 26.2.
- **Natural Loot Structure Filter**: Chests and blocks in ruined portals, dungeons, desert pyramids, jungle temples, igloos, pillager outposts, ancient cities, trial chambers, end cities, bastions, nether fortresses, nether fossils, and mineshafts no longer trigger false villager guards (when not overlapping with a village).
- **Scold Only Triggers Once**: Fixed issue where breaking job blocks or crops only triggered once due to 5-minute cooldown.
- **Bed Guard in Unclaimed Villages**: Beds inside village structures within 16 blocks of a villager are now protected even when villagers don't have HOME memory yet.
- **Leash on Non-Leashable Mobs**: Leash reaction no longer triggers for mobs that can't be leashed in vanilla (e.g., villagers, iron golems). Only `canBeLeashed()` mobs trigger the reaction.
- **False House Block Triggers**: Removed generic "house block" detection that caused villagers to falsely claim player-placed doors, raw stone, and other non-village blocks as their property. Only village-related blocks (containers, crops, job blocks, village property) now trigger protection.
- **Village Property Protection Expanded**: Fixed village bells, fences, torches, campfires, wells, walls, sandstone, cobblestone, and gravel not triggering villager protection when broken. These blocks now have context-specific scold prompts (e.g. bell = "our warning alarm", fence = "keeps animals safe", torch = "lights our streets", well water = "our water source"). Player-placed versions of these blocks (including water from buckets) are correctly excluded.
- **Bed Protection Fixed**: Fixed village beds not triggering protection when broken (BedBlock added to village property). Also fixed player-placed beds being falsely identified as villager beds in the bed guard fallback logic—`isPlayerPlaced` check added to the village-structure fallback in BedGuard.
- **Trader Llama Fishing Rod Reaction**: When a player hooks a wandering trader's llama with a fishing rod, the trader now confronts the player—angry about their llama being hurt, threatening to raise prices or refuse trade. -5 friendship (affects trade pricing). 8-second cooldown.
- **Witch's Cat Fishing Rod Reaction**: When a player hooks a cat near a witch, the witch reacts furiously—screaming curses, threatening, and attacking with potions. -5 friendship, witch is provoked for ~17 seconds.
- **Wandering Trader Bargaining Fixed**: Fixed wandering trader not reading its current trade offers during bargaining. The offers injection in the AI prompt now uses the `Merchant` interface (covers both `Villager` and `WanderingTrader`) instead of `AbstractVillager`. The `applyBargain` and `extractBargainFromText` methods also accept `Merchant`. Additionally, the `AbstractVillagerMixin` now applies friendship-based trade pricing to wandering traders when opening their trade screen (previously only `Villager` was covered by `VillagerTradeMixin`).
- **Job Block Protection Broken by markPlayerPlaced**: Fixed job blocks (cartography table, composter, etc.) not triggering villager protection when broken. The `markPlayerPlaced` call in `UseBlockCallback` was incorrectly marking positions for ALL item types (tools, food, etc.), not just `BlockItem` and buckets. Now only `BlockItem` and bucket placements mark positions as player-placed.
- **Saddle Removal Reaction**: When a player removes a saddle from a supported mob (skeleton horse, zombie horse, strider), the mob now reacts—expressing relief at being unburdened, stretching, or feeling lighter. Detected via periodic saddle state check (1 second interval), 8-second cooldown per mob.
- **Horse Armor Change Reaction**: When a player adds, removes, or swaps horse armor on a supported mob, the mob reacts—standing taller when armored, feeling lighter when unburdened, or commenting on the swap. Detected via `Mob.getBodyArmorItem()` check, 3-second cooldown.
- **Unleash Detection Fixed**: Fixed unleash events not being detected when a mob is untied from a fence and immediately re-leashed by a player within 1 second. The detection now tracks the leash HOLDER (not just leashed state), triggering the unleash reaction when the holder changes from a fence knot to a player.
- **Player Farm Exclusion**: Fixed farmer thanking players for planting crops in player-created farmland. Hoe usage on dirt is now tracked via `markPlayerPlaced`, and `onPlayerPlantCrop` checks `isPlayerPlaced(pos.below())` to exclude player-hoed farmland. Only naturally generated village farmland triggers the farmer's gratitude.
- **Crop Trampling Exclusion**: Fixed villagers scolding players for trampling their own player-hoed farmland and player-planted crops. `onFarmlandTrampled` now checks `isPlayerPlaced` for both the farmland position and the crop position above it.

## 1.2.0

### Added
- **Persistent Conversation Memory**: Mob conversations are saved to the world file and persist across restarts.
- **Weapon Gifting**: Give melee weapons, bows, crossbows to mobs by sneaking + right-click or dropping nearby. Mobs equip and use them against threats.
- **Shield Gifting**: Mobs can equip shields in off-hand and block incoming attacks.
- **Arrow Ammunition**: Give arrows (including spectral/tipped) to ranged mobs; special arrows used first, regular arrows as fallback.
- **Iron Ingot Golem Repair**: Right-click iron golems with iron ingots to repair them and get friendly reactions.
- **Path Blocking Reminder**: Mobs politely ask players to move after standing in their path for 2+ seconds.
- **Friend Selector Tool**: Craft with 2 sticks + 1 cobblestone; select/deselect priority friends, which Ctrl+Z recall will prioritize.
- **Death Item Recovery**: Friendly mobs with inventory pick up player death drops and return them on respawn.
- **Copper Golem Persona**: Loyal/Independent mechanical personality variants.

### Changed
- Conversation memory window increased from 4 to 20 messages.
- Weapon pickup range expanded to 8 blocks; non-provoked mobs can also pick up weapons.
- Shield block triggers at 66% HP, instantly on hit, and tracks threats for up to 3–5 seconds.
- Recall (`/dismiss`) only affects mobs the player has actually talked to.
- Friend Selector appears in the Tools & Utilities creative tab.

### Fixed
- Mobs properly retaliate when hit; separate retaliation from chat cooldown.
- Skeletons/strays/bogged/wither skeletons keep vanilla infinite-arrow AI unless given a player weapon.
- Enderman no longer enters permanent anger from gifted weapons; only provokes when attacked or defending allies.
- Enderman teleports away with an echoing taunt when hit by arrows.
- Non-sneak right-click no longer consumes weapons/armor/shields/arrows.
- Bow/crossbow mobs properly shoot from distance and fall back to melee when out of ammo.
- Fixed `NullPointerException: Item id not set` crash on MC 26.2 for custom items/recipes.
- Path-block reminder now targets the blocking player correctly instead of falling back to the first remembered player.
- Memory file migration: old `.mobmind_memory` JSON files are automatically imported into the new NBT-based persistent storage on first world load.
- Reduced duplicate chat messages when mobs are hit while already retaliating.
- VillagerMixin no longer crashes when negotiating prices with wandering traders.

## 1.1.2

### Added
- **Persistent Conversation Memory**: Mob conversations are now saved to the world file. Mobs remember what you talked about even after you restart the game or leave the area.
- **Weapon Gifting**: Players can now give melee weapons, bows, and crossbows to mobs by sneaking + right-clicking them or dropping the item nearby. The mob equips it in its main hand and uses it to attack nearby enemies. Bows and crossbows require ammunition to fire.
- **Shield Gifting**: Players can now give shields to mobs by sneaking + right-clicking them or dropping the item nearby. The mob equips it in its off hand and uses it to block incoming attacks.
- **Arrow Ammunition**: Players can give arrows (including spectral arrows and tipped/potion arrows) to mobs by sneaking + right-clicking or dropping them nearby. Mobs with bows or crossbows will consume this ammunition when firing at enemies. Special arrows (spectral and tipped) are used first, with regular arrows used as fallback once special arrows are depleted.
- **Iron Ingot Golem Repair**: Players can now right-click iron golems with iron ingots to repair them (heals 25 HP per ingot). After being repaired, the golem plays a thankful reaction including particle effects and a friendly message.
- **Path Blocking Reminder**: When a player stands directly in a mob's path for more than 2 seconds, the mob will politely ask the player to move out of the way (with 8-second cooldown per mob). Works for all mobs with personality support.

### Changed
- **Conversation History Limit**: Increased the conversation memory window from 2 rounds (4 messages) to 10 rounds (20 messages).
- **Weapon Pickup Range**: Expanded weapon pickup range from 4 blocks to 8 blocks and relaxed friendship requirements so that any non-provoked mob can pick up dropped weapons.
- **Weapon Attack Target Selection**: Fixed a bug where mobs with weapons would automatically attack nearby players and other mobs. Now weapon-wielding mobs only attack monsters that are actively threatening the player or other friendly mobs, and will never attack players, same-species mobs, or other weapon/shield-wielding allies. Different species of hostile mobs can still fight each other (vanilla behavior preserved). Skeletons with bows retain their original ranged attack AI and will not switch to melee attacks.
- **Shield Block Improvement**: Mobs holding shields now instantly raise their shield when hit from the front, completely blocking the incoming attack. They continue to block while enemies are nearby, health is low, or they are being attacked.
- **AI Hand Description Fix**: Fixed a bug where the AI would incorrectly say the player is holding "air" when the player's hand item is consumed during an interaction (e.g., giving a weapon or armor). The AI now correctly recognizes the player's hand as empty in these cases.
- **Death Item Recovery**: When a player dies, nearby friendly mobs (with friendship level >= 40) will pick up the player's death drops and store them in their inventory. When the player respawns, the friendly mobs will return the items to the player by dropping them at the player's location. This feature only applies to mobs that have an inventory (e.g., villagers, piglins).
- **Copper Golem AI Persona**: Rewrote the copper golem persona with a new personality system: 70% Loyal type (follows commands, protects owner, organizes items) and 30% Independent type (uses own judgment, can refuse dangerous orders with suggestions). Both types maintain mechanical life traits — calm, polite, fact-based, not fully human.

### Fixed
- **Mob Retaliation on Hit**: Mobs now properly fight back when attacked. The retaliation logic was previously throttled by a 20-second cooldown shared with chat reactions, causing mobs to stand still while being hit. Now every hit instantly provokes the mob and locks the attacker as the target.
- **Skeleton Infinite Arrows**: Naturally spawned skeletons, strays, bogged, and wither skeletons now retain their original infinite-arrow ranged AI. A new tracking system distinguishes between player-given weapons (which use custom attack goals) and naturally spawned weapons (which keep vanilla AI with infinite ammo).
- **Friendly Mob Retaliation**: Good-aligned mobs no longer just stand there when hit. While they won't start fights on their own, they now properly provoke and fight back when attacked, with a 5-minute retaliation window.
- **Friendly Mob Help Defense**: Weapon/shield-equipped allies now always help defend the player when monsters attack. Other friendly mobs also have improved assist probability based on friendship and temper.
- **Shield Block Retaliation**: Mobs with shields now get provoked even when the shield blocks 100% of the damage. The hurt reaction moved to the HEAD of hurtServer, ensuring the retaliation trigger fires before damage is negated by blocking.
- **Bow/Crossbow Ranged Attack**: Mobs given bows or crossbows (zombies, villagers, etc.) now properly shoot arrows from a distance instead of trying to melee. The vanilla MeleeAttackGoal is suppressed when the mob holds a player-given ranged weapon with ammunition, and resumes when ammo runs out (mob switches back to melee).
- **Non-Sneak Item Consumption**: Fixed a bug where holding weapons, armor, shields, or arrows and right-clicking mobs without sneaking could cause items to disappear. Now equipment items require sneaking to give; non-sneak right-clicks with these items do nothing (items stay in hand), while food can still be fed without sneaking.
- **Enderman Permanent Anger**: Fixed a bug where giving an enderman any weapon caused it to enter permanent anger state and attack everything in sight. Neutral mobs (endermen, zombified piglins, polar bears, etc.) now never actively seek out targets on their own — they only attack when provoked or when protecting the player/friendly mobs, matching vanilla behavior.
- **Enderman Arrow Teleport Taunt**: Endermen now say an eerie, echoing taunt line when hit by an arrow and teleporting away to dodge, mocking the archer's aim or boasting about their teleportation.
- **Arrow Ammo Fallback**: Ranged weapon mobs no longer stop shooting after special arrows run out. After consuming all tipped/potion arrows and spectral arrows, they automatically fall back to infinite regular arrows like vanilla skeletons.
- **Shield Block Logic**: Shield-wielding mobs now raise their shields more reliably: block triggers at 66% HP (instead of 50%), instantly raises shield when hit, blocks when hostile mobs or projectiles are nearby, and faces threats while blocking for up to 3 seconds.
- **Item Pickup Logic**: Fixed mobs not picking up dropped weapons, armor, shields, or other equipment. Unified pickup thresholds and organized priority: arrows → totems of undying → weapons/shields/armor → food → other items.

## 1.1.1

### Added
- **Creative Mode Taunt Toggle**: New on/off switch in the MobMind settings screen (Ctrl+K). Disables hostile mobs taunting Creative-mode players to switch to Survival.
- **Group Gossip Network**: Mobs now spread rumors within their own kind. Hitting a villager may lower friendship with nearby villagers; attacking a skeleton can make nearby skeletons dislike you.
- **TNT Fear**: Mobs and villagers actively flee placed or primed TNT. Villagers near TNT will plead with nearby players to remove it.
- **Zombie Villager Curing Behavior**: After applying Weakness + Golden Apple, curing zombie villagers roll a loyalty outcome while transforming:
  - 60% loyal — helps you fight nearby hostile mobs.
  - 30% neutral — stops attacking you.
  - 10% hostile — still attacks you.
- **Gift Acceptance**: Passive/neutral mobs (e.g. villagers) can now accept gifts before reaching full friendship.

### Changed
- **Full English Localization**: Mobs now receive English system prompts, context descriptions, and TTS voice mapping when the game language is English.
- **Creative Taunt Conditions**: Mobs only taunt about Creative mode when the player is actually in Creative mode.
- **Settings UI Layout**: Adjusted button spacing so the new Creative Mode Taunt toggle no longer overlaps the Save/Cancel buttons.

### Fixed
- **Bargain Master Achievement**: No longer triggers on regular barter trades (e.g. witches); it only unlocks after successfully haggling a villager's price down.
- **Boss Calm Persistence**: Calmed Ender Dragons and Withers no longer continue attacking; also fixed a server crash caused by an oversized AABB during boss scanning.
- **Witch Barter Potions**: Trading with witches now correctly gives potions with effects instead of empty bottles.
- **Friendly Mob Despawn**: Mobs that have become friends with a player now keep their persistence across world reloads.
- **Tamed Wolf Aggression**: Tamed wolves no longer attack mobs that are friendly/calmed toward their owner.
