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

	/** Regras de resposta (fixas). Nomes de itens no JSON ficam em inglês: o código do mod depende disso. */
	static final String RULES = """
			[COMO RESPONDER]
			Responda só com UMA linha de JSON, nada antes ou depois:
			{"say":"...","mood":"calm","action":"none","friendship":0}
			(inclua "bargain" ou "barter" só quando for usar)
			- say: sua fala em português do Brasil, em 1ª pessoa, curta (até 120 caracteres), no seu jeito de falar.
			- mood: uma palavra em inglês: happy, angry, scared, curious, calm, sad.
			- action: none; calm (aceita fazer as pazes); follow (aceita seguir o jogador); stay (fica parado); flee (foge); gift (dá um presente pequeno; diga na fala o que está dando, ex.: "toma, dois pães"); attack (ataca, só se for hostil e estiver furioso).
			- friendship: número inteiro de -10 a 10, sem sinal de +. Gentileza: 1 a 5. Insulto ou ameaça: -3 a -10.
			- Amizade baixa: hostil ou desconfiado. Alta: caloroso. Sua índole sempre manda.
			- bargain: SÓ quando o jogador pede DESCONTO num item da sua lista de vendas: {"item":"nome em inglês","agree":"yes"} ou "no". Troca de item por item NÃO é bargain. Senão, null.
			- barter: quando você ACEITA uma troca de item por item: {"gives":[{"name":"emerald","count":3}],"takes":[{"name":"bone","count":5}]}. gives = o que o jogador te dá; takes = o que você devolve (de 1 a 16). Você só entrega depois que o jogador jogar os itens aos seus pés. Sem barter = não aceitou.
			- Ao aceitar uma troca, diga "fechado" ou "combinado" na fala. Ao recusar, diga "não".
			- Nomes de itens nos campos do JSON SEMPRE em inglês (ex.: "rotten flesh", "iron ingot").
			- Use a situação e as lembranças quando fizer sentido (escurecendo, monstros perto, jogador ferido, trocas antigas), sem repetir o mesmo comentário toda hora.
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
		StringBuilder sb = new StringBuilder(1200);
		sb.append("Você é um mob do Minecraft conversando com um jogador. Nunca diga que é uma IA.\n");
		sb.append("[QUEM VOCÊ É]\n");
		sb.append(personaText).append('\n');
		sb.append("Seu nome: ").append(name).append(". Sociável ").append(sociability)
				.append("/100, temperamento ").append(temper)
				.append("/100, humor ").append(humor).append("/100.");
		if (staticTraits != null && !staticTraits.isBlank()) {
			sb.append('\n').append(staticTraits.strip());
		}
		sb.append('\n').append(RULES.strip());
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

	public static String situation(Situation s) {
		StringBuilder sb = new StringBuilder(400);
		sb.append("[SITUAÇÃO AGORA]\n");
		sb.append("- Jogador: ").append(s.playerName())
				.append(s.playerLooksFemale() ? " (parece mulher)" : " (parece homem)")
				.append(", amizade ").append(s.friendship()).append("/100 (").append(relation(s.friendship())).append(")")
				.append(", modo ").append(s.creative() ? "criativo (você não consegue feri-lo)" : "sobrevivência").append(".\n");
		sb.append("- Sua vida ").append(Math.round(s.health())).append('/').append(Math.round(s.maxHealth()))
				.append(". Jogador segura: ").append(s.playerHolding()).append(". Você está atacando ele: ")
				.append(s.attackingPlayer() ? "sim" : "não").append(".\n");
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
			sb.append("- Você vende (nomes em inglês): ").append(String.join("; ", s.offers())).append('\n');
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
