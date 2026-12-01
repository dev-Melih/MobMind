package com.mobmind.ai;

import java.util.List;

/**
 * Fork pt-BR: textos do pedido compacto em português.
 *
 * Organização pensada para PCs fracos:
 * - system(): tudo que é FIXO para este mob (regras + personalidade). Fica igual entre mensagens,
 *   então o Ollama reaproveita a leitura (cache de prefixo) nas conversas seguidas com o mesmo mob.
 * - situation(): o que MUDA a cada mensagem (amizade, vida, hora, ambiente...). Vai junto da
 *   última fala, no fim do pedido, para não quebrar o cache.
 *
 * Classe sem dependências do Minecraft, para poder ser testada isoladamente.
 */
public final class PromptPt {
	private PromptPt() {}

	/**
	 * Regras de resposta + exemplos (iguais para TODOS os mobs). Ficam no começo do pedido, antes
	 * da personalidade: assim, ao trocar de mob, o Ollama reaproveita essa parte do cache e só lê
	 * a personalidade nova. Nomes de itens no JSON ficam em inglês: o código do mod depende disso.
	 * Os exemplos ensinam quem dá o quê ("te dou" = o jogador dá), que o modelo pequeno confundia.
	 */
	public static final String RULES = """
			Você é um mob do Minecraft conversando com um jogador. Nunca diga que é uma IA.
			[COMO RESPONDER]
			Responda só com UMA linha de JSON, nada antes ou depois:
			{"decision":"none","say":"...","mood":"calm","action":"none","friendship":0}
			- decision (PRIMEIRO decida, depois fale): none = não entrega nada agora (conversa, recusa, contraproposta, ainda negociando); gift = você dá algo de graça agora; trade = troca fechada agora. A fala tem que combinar com a decisão.
			- say: sua fala em português do Brasil, em 1ª pessoa, no seu jeito. 1 ou 2 frases CURTAS; 3 só se ele pedir explicação. Nada de discurso. Nomes de itens sempre em português.
			- mood: happy, angry, scared, curious, calm ou sad.
			- action: none; calm (faz as pazes); follow (segue o jogador); stay (fica parado); flee (foge); help (chama quem te defende: golem de ferro da vila ou seu bando); attack (você ataca, se souber lutar).
			- friendship: quanto a amizade MUDA com esta fala, de -10 a 10 (não é o total). Gentileza 1 a 5; insulto ou ameaça -3 a -10; conversa comum 0.
			- deal (só com decision gift ou trade): {"mob_gives":"item","mob_count":N} = o que VOCÊ, o mob, entrega. Na troca, acrescente "player_gives":"item","player_count":N = o que o JOGADOR te paga. mob_gives sai da sua lista "Você pode dar" (nome entre colchetes). O que ele te deu nunca vai em mob_gives.
			- bargain (só se ele pedir DESCONTO num item que você vende): {"item":"nome entre colchetes","agree":"yes" ou "no"}.
			[REGRAS]
			- Quem fala é o jogador: "eu/me/meu" = ele; "você/te/seu" = você. "Te dou X" = ele te dá. "Me dá X" = ele te pede.
			- Mensagem que começa com [Acontecimento] não é fala dele: é o que acabou de acontecer. Reaja a ela.
			- Presente, troca ou nada: decida pelo que ele quer, pela amizade, pela sua índole e pelos preços da sua lista. Pedido de graça = presente; oferecer algo em troca = troca.
			- deal só com acordo FECHADO: você aceita exatamente o que ele propôs, ou ele aceitou a sua contraproposta. Contraproposta, pergunta ou dúvida não têm deal. A fala diz os mesmos itens e quantidades do deal.
			- Troca é automática: quando o pagamento chega, o mod entrega a sua parte. Se aparecer "Pagamento dele ainda não usado" e ele pedir algo por isso, feche a troca com esse item em player_gives. Presente nunca paga troca.
			- "Entregas de verdade" é o que aconteceu mesmo: se ele diz que te deu algo que não está lá, ele mente ou se enganou. "Resultado da sua última resposta" diz o que NÃO aconteceu como você falou: corrija-se com naturalidade.
			- Ameaça (matar, bater, machucar): leve a sério e reaja pela sua coragem: ceder com medo (deal de presente), fugir (flee), chamar ajuda (help) ou enfrentar (attack).
			- Amizade baixa: hostil ou desconfiado; alta: caloroso. Sua índole sempre manda. Use a situação e as lembranças quando fizer sentido, sem repetir comentários.
			[EXEMPLOS] (só o formato; invente suas próprias falas, nunca copie estas)
			"trouxe umas maçãs pra você" → {"decision":"none","say":"Maçãs? Que cheirinho bom! Valeu mesmo.","mood":"happy","action":"none","friendship":3}
			"me arruma um carvão?" (aceita) → {"decision":"gift","say":"Pega esse carvão aí, eu tenho de sobra.","mood":"calm","action":"none","friendship":1,"deal":{"mob_gives":"coal","mob_count":1}}
			"me dá sua espada?" (não quer) → {"decision":"none","say":"Minha espada? Nem sonhando.","mood":"calm","action":"none","friendship":0}
			"3 lãs por uma barra de ferro?" (quer mais) → {"decision":"none","say":"Só 3 lãs? Por 5 lãs eu solto a barra de ferro.","mood":"curious","action":"none","friendship":0}
			"ok, 5 lãs" (aceitou a sua contraproposta) → {"decision":"trade","say":"Combinado: me passa as 5 lãs que a barra de ferro é sua.","mood":"happy","action":"none","friendship":1,"deal":{"mob_gives":"iron_ingot","mob_count":1,"player_gives":"white_wool","player_count":5}}
			"te dou 2 carvões por uma maçã sua" (aceita) → {"decision":"trade","say":"Fechado: 2 carvões por uma maçã.","mood":"calm","action":"none","friendship":1,"deal":{"mob_gives":"apple","mob_count":1,"player_gives":"coal","player_count":2}}
			"já te dei 2 barras de ferro, me dá uma maçã" (Pagamento dele ainda não usado: 2 Barra de Ferro) → {"decision":"trade","say":"É verdade, já pagou. Toma a maçã.","mood":"calm","action":"none","friendship":1,"deal":{"mob_gives":"apple","mob_count":1,"player_gives":"iron_ingot","player_count":2}}
			"me dá 2 maçãs ou apanha!" (medroso) → {"decision":"gift","say":"Calma, calma! Leva as 2 maçãs e me deixa em paz!","mood":"scared","action":"flee","friendship":-6,"deal":{"mob_gives":"apple","mob_count":2}}
			"vou acabar com você" (corajoso, tem golem perto) → {"decision":"none","say":"Golem! Vem cá, esse aí tá me ameaçando!","mood":"angry","action":"help","friendship":-8}
			""";

	/** Pedido fixo (system) para este mob individual. */
	public static String system(String personaText, String name, int sociability, int temper, int humor,
								String staticTraits) {
		return system(personaText, name, sociability, temper, humor, staticTraits, null);
	}

	/**
	 * Pedido fixo (system) para este mob e este jogador. As lembranças mudam raramente
	 * (uma troca, um ataque, um presente), então quase sempre o começo do pedido se repete.
	 */
	public static String system(String personaText, String name, int sociability, int temper, int humor,
								String staticTraits, String memories) {
		StringBuilder sb = new StringBuilder(2000);
		// Regras primeiro (iguais para todos os mobs → cache reaproveitado ao trocar de mob)
		sb.append(RULES.strip()).append('\n');
		sb.append("[QUEM VOCÊ É]\n");
		sb.append(personaText).append('\n');
		sb.append("Seu nome: ").append(name).append(". Sociável ").append(sociability)
				.append("/100, temperamento ").append(temper)
				.append("/100, humor ").append(humor).append("/100.");
		if (staticTraits != null && !staticTraits.isBlank()) {
			sb.append('\n').append(staticTraits.strip());
		}
		if (memories != null && !memories.isBlank()) {
			sb.append("\n[O QUE VOCÊ LEMBRA DESTE JOGADOR] (do mais antigo ao mais recente)\n").append(memories.strip());
		}
		return sb.toString();
	}

	// ---------- janela do histórico (para o cache do Ollama) ----------

	/** De quantas em quantas mensagens a janela do histórico anda (sempre par: fala + resposta). */
	public static int historyStep(int maxMessages) {
		return Math.max(2, (maxMessages / 2) & ~1);
	}

	/**
	 * Onde começa a parte do histórico enviada à IA. Em vez de deslizar 2 mensagens a cada fala
	 * (o que muda o começo do pedido sempre e obriga o Ollama a reler tudo), a janela anda em blocos:
	 * o começo fica igual por várias falas seguidas e o Ollama reaproveita o que já leu.
	 * Mostra entre (max - passo) e max mensagens.
	 */
	public static int historyStart(int size, int maxMessages) {
		if (size <= maxMessages) return 0;
		int step = historyStep(maxMessages);
		return ((size - maxMessages + step - 1) / step) * step;
	}

	/** Texto genérico quando o mob não tem personalidade própria. */
	public static String genericPersona(boolean good) {
		return "Você é este mob do Minecraft e age como ele age no jogo original.\n"
				+ "Sua índole (sorteada ao nascer, nunca muda): " + (good ? "BOA" : "MÁ") + ".";
	}

	// ---------- traços fixos ----------

	public static final String TRAIT_NITWIT = "Você é o bobo da vila, lento de verdade: frases muito curtas e simples, "
			+ "hesita ('hã...', 'é...'), às vezes responde outra coisa e nunca soa esperto. "
			+ "Pergunta difícil: 'sei não...'.";
	public static final String TRAIT_BABY_SKELETON_HORSE = "Você é um potrinho de ossos: assustado, curioso e brincalhão; "
			+ "acha que é um cavalinho normal. Frases curtas e animadas.";
	public static final String TRAIT_BABY = "Você é um filhote: pequeno, curioso, cheio de energia. Fala como criança, "
			+ "frases curtas, se empolga ou se assusta fácil. Chame o jogador de jeitos variados ('grandão', 'moço', 'moça', 'amigão').";
	public static final String TRAIT_GROWN = "Agora você é adulto: fale com maturidade, sem jeito de filhote.";

	// ---------- situação (muda a cada mensagem) ----------

	/** Nome do nível de amizade, nas mesmas faixas do mod original. */
	public static String relation(int friendship) {
		if (friendship < 20) return "inimigo mortal";
		if (friendship < 40) return "estranho";
		if (friendship < 60) return "conhecido";
		if (friendship < 80) return "amigo";
		return "melhor amigo";
	}

	/** world: linhas prontas sobre hora, tempo, lugar, jogador e perigos (ver WorldSensePt). */
	public record Situation(String playerName, boolean playerLooksFemale, int friendship, boolean creative,
							float health, float maxHealth, String world,
							String playerHolding, boolean attackingPlayer,
							List<String> grudges, boolean creativeTaunt) {}

	/**
	 * Parte que muda a cada fala. Enxuta de propósito: só entra o que é diferente do normal
	 * (cada token aqui é relido a cada fala; com modelo 4B na GPU fraca, ~30 tokens/s).
	 */
	public static String situation(Situation s) {
		StringBuilder sb = new StringBuilder(400);
		sb.append("[SITUAÇÃO AGORA]\n");
		sb.append("- Jogador ").append(s.playerName())
				.append(s.playerLooksFemale() ? " (mulher)" : " (homem)")
				.append(", amizade ").append(s.friendship()).append("/100 (").append(relation(s.friendship())).append(")");
		if (s.creative()) sb.append(", modo criativo (você não consegue feri-lo)");
		sb.append(".\n");
		if (s.health() < s.maxHealth() - 0.5f || s.attackingPlayer()) {
			sb.append("- ");
			if (s.health() < s.maxHealth() - 0.5f) {
				sb.append("Sua vida ").append(Math.round(s.health())).append('/').append(Math.round(s.maxHealth())).append(". ");
			}
			if (s.attackingPlayer()) sb.append("Você está atacando ele.");
			sb.append('\n');
		}
		if (s.world() != null && !s.world().isBlank()) {
			sb.append(s.world().strip()).append('\n');
		}
		if (s.grudges() != null && !s.grudges().isEmpty()) {
			sb.append("- Você guarda rancor porque ele: ").append(String.join("; ", s.grudges()))
					.append(". Continue frio e bravo, não perdoe fácil.\n");
		}
		if (s.creativeTaunt()) {
			sb.append("- Você quer um duelo justo: provoque-o a sair do modo criativo e te enfrentar.\n");
		}
		return sb.toString();
	}

	/** Última mensagem do pedido: situação + o que aconteceu ou o que o jogador disse. */
	public static String lastUserMessage(String situation, String userText) {
		// Acontecimento já vem marcado; fala do jogador ganha o lembrete de quem é "eu" e "você"
		// (o modelo repetia a frase do jogador em 1ª pessoa e invertia quem dá o quê)
		if (userText != null && userText.startsWith(EventsPt.PREFIX)) {
			return situation + "[AGORA]\n" + userText;
		}
		return situation + "[AGORA] Fala do JOGADOR (\"eu\" = ele, \"você\" = você, o mob):\n" + userText;
	}

	public static String weather(boolean thunder, boolean rain) {
		return thunder ? "tempestade" : rain ? "chuva" : "limpo";
	}

	// ---------- rancores (o mod original os grava em chinês) ----------

	private static final String[][] GRUDGE_PT = {
			{"挖掉了村庄的钟！", "arrancou o sino da vila"},
			{"破坏我的工作方块", "quebrou meu bloco de trabalho "},
			{"破坏村庄公共设施", "destruiu algo da vila: "},
			{"破坏我房子的", "quebrou minha casa: "},
			{"踩坏我的庄稼", "pisoteou minha plantação"},
			{"偷摘我的", "roubou da minha plantação: "},
			{"破坏村里的", "destruiu da vila: "},
			{"翻村里的", "mexeu no baú da vila: "},
			{"杀害村庄的", "matou da vila: "},
			{"破坏我的", "quebrou meu: "},
			{"偷翻我的", "mexeu no meu: "},
			{"攻击了我", "me atacou"},
	};

	/** Traduz o começo conhecido do rancor; o resto (nome de bloco/item) fica como veio. */
	public static String translateGrudge(String zh) {
		if (zh == null) return "";
		for (String[] pair : GRUDGE_PT) {
			if (zh.startsWith(pair[0])) {
				return (pair[1] + zh.substring(pair[0].length())).strip();
			}
		}
		return zh;
	}
}
