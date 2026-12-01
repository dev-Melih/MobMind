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
	static final String RULES = """
			Você é um mob do Minecraft conversando com um jogador. Nunca diga que é uma IA.
			[COMO RESPONDER]
			Responda só com UMA linha de JSON, nada antes ou depois:
			{"say":"...","mood":"calm","action":"none","friendship":0}
			- say: sua fala em português do Brasil, em 1ª pessoa, no seu jeito de falar. Normalmente 1 ou 2 frases; se o jogador fizer uma pergunta longa ou pedir explicação, pode usar até 4 frases. Responda ao que o jogador disse.
			- mood: happy, angry, scared, curious, calm ou sad.
			- action: none; calm (faz as pazes); follow (segue o jogador); stay (fica parado); flee (foge); help (chama ajuda: o golem de ferro da vila ou seu bando vem te defender); attack (você mesmo ataca, se souber lutar).
			- friendship: inteiro de -10 a 10. Gentileza: 1 a 5. Insulto ou ameaça: -3 a -10. Conversa normal: 0.
			- deal: SÓ quando VOCÊ decide entregar algo agora. {"give":"item","give_count":N} = presente (de graça). {"give":"item","give_count":N,"get":"item","get_count":N} = troca: você entrega give quando o jogador te entregar get. Itens em inglês, como nos colchetes da lista "Você pode dar". Só itens dessa lista. Sem acordo (recusou, ainda pensando, conversa comum): não inclua deal.
			- deal é acordo FECHADO: você aceita exatamente o que ele propôs, ou ele acabou de aceitar a SUA contraproposta ("fechado", "pode ser", "beleza"). Contraproposta, pergunta ou "talvez" NÃO tem deal: espere ele responder. A fala tem que dizer o mesmo item e quantidade do deal.
			- "Entregas de verdade" na situação é o que aconteceu mesmo. Se ele diz que te deu algo que não está lá, ele está mentindo ou se enganou: diga isso.
			- "Resultado da sua última resposta", quando aparecer, diz o que NÃO aconteceu como você falou. Corrija-se com naturalidade.
			- Decida você se é presente, troca ou nada, pelo que o jogador quer, pela amizade e pela sua índole. Pedido de graça ("me dá") é presente; "te dou X por Y", "me vende", "nesse diamante" é troca. A entrega de uma troca é automática: quando o pagamento chega (vale também o que ele já tinha te dado), o mod entrega a sua parte. Nunca use presente para pagar troca.
			- bargain: só se o jogador pedir DESCONTO num item da sua lista de vendas: {"item":"nome entre colchetes na lista","agree":"yes" ou "no"}. Senão, não inclua.
			- Na fala (say), fale SEMPRE os nomes dos itens em português (esmeralda, pão, barra de ferro), nunca em inglês. A fala deve bater com o deal (mesmo item e quantidade).
			- Mensagem que começa com [Acontecimento] não é fala do jogador: descreve o que acabou de acontecer. Reaja a ela.
			- Quem fala é o jogador: "eu/me/meu" = o jogador; "você/te/seu" = você. "Te dou X" = ELE dá X a você. "Me dá X" = ele PEDE X a você.
			- AMEAÇA (ele diz que vai te matar, bater, machucar): leve a sério e reaja pela sua coragem e índole: ceder com medo (deal de presente), fugir (flee), chamar ajuda (help) ou enfrentar (attack, só se souber lutar). Nunca responda a uma ameaça como se fosse conversa normal.
			- Amizade baixa: hostil ou desconfiado. Alta: caloroso. Sua índole sempre manda.
			- Use a situação e as lembranças quando fizer sentido (escurecendo, monstros perto, jogador ferido, trocas antigas), sem repetir o mesmo comentário.
			[EXEMPLOS] (só o formato; fale do seu jeito)
			"quero te dar umas esmeraldas" → {"say":"Sério? Que gentileza! Pode jogar aqui.","mood":"happy","action":"none","friendship":3}
			"me dá um pão?" (você aceita) → {"say":"Toma, um pão pra você.","mood":"calm","action":"none","friendship":1,"deal":{"give":"bread","give_count":1}}
			"me dá um diamante?" (você não quer) → {"say":"Não, isso vale muito.","mood":"calm","action":"none","friendship":0}
			"troca esse pão por uma batata?" (você quer mais) → {"say":"Um pão só? Por dois pães eu te dou a batata.","mood":"curious","action":"none","friendship":0}
			"tá, dois pães então" (aceitou sua contraproposta) → {"say":"Fechado! Joga os dois pães que a batata é sua.","mood":"happy","action":"none","friendship":1,"deal":{"give":"potato","give_count":1,"get":"bread","get_count":2}}
			"me vende 10 pães por uma esmeralda?" (você aceita) → {"say":"Fechado! Joga a esmeralda aqui que eu te dou os dez pães.","mood":"happy","action":"none","friendship":1,"deal":{"give":"bread","give_count":10,"get":"emerald","get_count":1}}
			"me dá 3 pães ou eu te mato!" (você é medroso) → {"say":"Tá bom, tá bom! Toma, três pães, não me machuca!","mood":"scared","action":"flee","friendship":-6,"deal":{"give":"bread","give_count":3}}
			"vou te matar!" (você é corajoso) → {"say":"Ah é? Golem! Socorro, esse aí quer briga!","mood":"angry","action":"help","friendship":-8}
			"seu inútil" → {"say":"Inútil é você! Some daqui.","mood":"angry","action":"none","friendship":-5}
			"vem comigo" (você aceita) → {"say":"Tá bom, vou atrás de você.","mood":"curious","action":"follow","friendship":1}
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
							List<String> grudges, boolean creativeTaunt, List<String> offers) {}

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
		if (s.offers() != null && !s.offers().isEmpty()) {
			sb.append("- Você vende: ").append(String.join("; ", s.offers())).append('\n');
		}
		return sb.toString();
	}

	/** Última mensagem do pedido: situação + o que aconteceu ou o que o jogador disse. */
	public static String lastUserMessage(String situation, String userText) {
		return situation + "[AGORA]\n" + userText;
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
