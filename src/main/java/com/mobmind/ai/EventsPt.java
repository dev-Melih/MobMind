package com.mobmind.ai;

import java.util.Locale;

/**
 * Fork pt-BR: textos dos acontecimentos (o que o mob viu ou sofreu) em português.
 *
 * O mod original descreve cada acontecimento em chinês ou inglês; para o jogo em português
 * isso chegava à IA em chinês, ia para o histórico e confundia o modelo. Aqui fica um texto
 * curto por acontecimento: o fato + como reagir. Vai para a IA e para o histórico como
 * "[Acontecimento] ...". Acontecimento sem texto aqui não é enviado à IA no jogo em português.
 *
 * Sem dependências do Minecraft, para poder ser testada isoladamente.
 */
public final class EventsPt {
	private EventsPt() {}

	/** Prefixo das linhas de acontecimento no pedido e no histórico. */
	public static final String PREFIX = "[Acontecimento] ";

	/** 0 = primeira vez, 1 = reincidente, 2 = furioso (mesmas faixas do mod original). */
	public static int severity(int offenses, int friendship) {
		if (offenses >= 5 || friendship < 0) return 2;
		if (offenses >= 2) return 1;
		return 0;
	}

	private static String pick(int level, String calm, String stern, String furious) {
		return level >= 2 ? furious : level == 1 ? stern : calm;
	}

	// ---------- conversa e convívio ----------

	public static String greeting(String player) {
		return player + " está passando perto de você. Cumprimente primeiro, do seu jeito.";
	}

	public static String crowdOpinion(String player, String seen) {
		return player + " está mostrando a todos o que construiu. Você olha e vê: " + seen + ". Comente do seu jeito.";
	}

	public static String nitwitGossip(String player) {
		return player + " está conversando com o bobo da vila. Para você é perda de tempo: ele não trabalha, "
				+ "não negocia e mal entende as coisas. Diga ao jogador, numa frase curta, para deixar o bobo pra lá.";
	}

	public static String blockingPath(String player, String relation) {
		return "Você quer passar, mas " + player + " está no seu caminho (" + relation + "). "
				+ "Peça para ele sair da frente, do seu jeito e curto.";
	}

	public static String creativeTaunt(String player) {
		return player + " está no modo criativo e você não consegue feri-lo. Provoque-o a voltar ao sobrevivência e lutar de verdade.";
	}

	public static String tempt(String player, String item) {
		return player + " está segurando " + item + " e isso te atrai: você quer chegar perto e ir atrás. Reaja numa frase curta.";
	}

	// ---------- presentes, comida e trocas ----------

	public static String giftReceived(String player, int count, String item) {
		return player + " te deu de presente " + count + " " + item + " e você aceitou. Reaja do seu jeito.";
	}

	public static String foodFed(String player, String food) {
		return player + " te deu " + food + " para comer e você está se sentindo bem melhor. Reaja do seu jeito.";
	}

	public static String foodStored(String player, int count, String food) {
		return player + " te deu " + count + " " + food + " e você guardou para comer quando estiver ferido. Agradeça rápido, do seu jeito.";
	}

	public static String foodRequest(String player, int healthPct) {
		return "Você está ferido (vida em " + healthPct + "%). Você queria que " + player
				+ " te desse algo de comer. Peça do seu jeito: manha, reclamação ou pedido direto.";
	}

	public static String spontaneousGift(String player, String gift, String relation) {
		return "Você achou " + gift + " e decidiu dar de presente a " + player + " (" + relation + "). "
				+ "Entregue com uma frase curta e simpática.";
	}

	public static String equipmentGiven(String player, String item, String kind) {
		return switch (kind) {
			case "weapon" -> player + " te deu " + item + " e agora está na sua mão: dá para usar contra inimigos. Reaja ao presente.";
			case "shield" -> player + " te deu " + item + " e você segura na outra mão: serve para bloquear ataques. Reaja ao presente.";
			default -> player + " te deu " + item + " e você já vestiu. Reaja ao presente.";
		};
	}

	public static String ammoGiven(String player, int count, String item) {
		return player + " te deu " + count + " " + item + " para usar no arco ou na besta. Reaja ao presente.";
	}

	public static String totemGiven(String player, int count, String item) {
		return player + " te deu " + count + " " + item + ": ele te salva da morte uma vez. Agradeça do seu jeito.";
	}

	public static String cheatedBarter(String player, String expected, String actual) {
		return "Você combinou uma troca com " + player + ": esperava " + expected + ", mas ele te jogou " + actual
				+ ". Ele tentou te enganar! Você está furioso.";
	}

	// ---------- ataques e perigo ----------

	public static String hurtByPlayer(String player) {
		return player + " te atacou de repente. Você está ferido, mas vivo. Reaja do seu jeito: raiva, medo ou cobrando explicação.";
	}

	public static String peerAttacked(String player, String victim, boolean killed) {
		return killed
				? player + " acabou de MATAR um " + victim + ", alguém da sua espécie. Você está chocado e furioso com ele. Grite de dor e raiva."
				: player + " está atacando um " + victim + ", alguém da sua espécie (ainda vivo). Sua opinião sobre ele piorou. Avise os seus ou grite com ele.";
	}

	public static String hurtByOther(String attacker, String helper) {
		return "Você está sendo atacado por " + attacker + "! Peça socorro a " + helper
				+ " com clareza; pode estar em pânico, bravo ou fingindo coragem.";
	}

	public static String chased(String attacker, String helper) {
		return attacker + " está te perseguindo! Peça a " + helper + " que venha te proteger.";
	}

	public static String allyDefends(String attacker, String player) {
		return "Você vê " + attacker + " atacando " + player + ", de quem você gosta. Grite com o atacante, tente impedir ou zombe dele.";
	}

	public static String potion(String player, String effect, boolean harmful) {
		return harmful
				? player + " jogou " + effect + " em você e você está se sentindo mal. Reclame ou fique bravo."
				: player + " jogou " + effect + " em você. Reaja: curiosidade, alívio ou desconfiança.";
	}

	public static String stuck(int type, String helper) {
		String what = switch (type) {
			case 1 -> "Você caiu num buraco fundo e não consegue sair!";
			case 2 -> "Você vive batendo em paredes e não acha o caminho.";
			default -> "Você está entalado e não consegue se mexer!";
		};
		return what + " Chame " + helper + " para te ajudar, do seu jeito.";
	}

	public static String tntPlea(String player, int x, int y, int z) {
		return "Tem TNT na sua casa (perto de " + x + ", " + y + ", " + z + ")! Você está apavorado. Implore a "
				+ player + " que tire de lá rápido.";
	}

	public static String fire(String player, boolean lava, boolean selfBurning) {
		return "FOGO! Tem " + (lava ? "lava" : "fogo") + " perto da sua casa" + (selfBurning ? " e você também está pegando fogo" : "")
				+ "! Em pânico, corra até " + player + " gritando para ele apagar AGORA, antes que tudo queime. Um grito curto.";
	}

	public static String flood(String player, boolean farmer) {
		return "ÁGUA! A água está alagando a plantação" + (farmer ? " (você é o fazendeiro)" : "")
				+ "! Corra até " + player + " gritando para ele fechar a água agora. Uma frase curta, brava ou desesperada.";
	}

	// ---------- golens e cura ----------

	public static String ironGolemRepaired(String player, int healed) {
		return player + " te consertou com uma barra de ferro (+" + healed + " de vida). Agradeça com sua voz grave; "
				+ "pode oferecer uma papoula ou reafirmar que protege a vila.";
	}

	public static String cureStarted(String player) {
		return player + " está te curando com poção de fraqueza e maçã dourada; logo você volta a ser aldeão. "
				+ "Fale com gratidão, como quem escapou de uma desgraça.";
	}

	// ---------- casa, cama e trabalho do aldeão ----------

	public static String bedThief(boolean willKick) {
		return willKick
				? "O jogador está dormindo na SUA cama! Mande ele sair agora, senão você tira ele à força."
				: "O jogador está dormindo na sua cama. Reclame um pouco; hoje você não vai brigar por isso.";
	}

	public static String bedKickResolved(boolean kicked) {
		return kicked
				? "Ele não saiu, então você tirou ele da cama e deitou de volta. Solte uma frase dura."
				: "Ele não saiu; você aguentou e foi dormir em outro canto. Resmungue algo.";
	}

	public static String sleepDisturbed() {
		return "Você dormia e o jogador subiu e pulou em cima de você! Reclame meio dormindo e irritado, mande ele sair de cima.";
	}

	/** kind: crop, container, house ou outro. */
	public static String housebreak(String kind, int level, String block) {
		return switch (kind) {
			case "crop" -> pick(level,
					"O jogador colheu " + block + " da SUA plantação! Pergunte, bravo, o que ele pensa que está fazendo.",
					"O jogador colheu de novo " + block + " da sua plantação! Dê uma bronca séria: não se pega o que os outros plantaram.",
					"O jogador vive roubando sua plantação: agora levou " + block + "! Você está furioso; ameace denunciá-lo.");
			case "container" -> pick(level,
					"O jogador quebrou " + block + " perto da sua casa! Vá até ele, chateado, e mande parar.",
					"O jogador quebrou " + block + " seu, e não é a primeira vez. Dê uma bronca com aviso.",
					"O jogador destruiu " + block + " na sua casa, de novo! Você está furioso: ameace e mande ele sair já.");
			case "house" -> pick(level,
					"O jogador quebrou " + block + " da sua casa! Surpreso e bravo, pergunte o que ele está fazendo.",
					"O jogador quebrou " + block + " da sua casa de novo! Mande parar e exija que conserte ou vá embora.",
					"O jogador está DESTRUINDO sua casa (quebrou " + block + ")! Você está possesso: ameace e expulse ele.");
			default -> "O jogador quebrou alguma coisa perto da sua casa. Vá ver e peça para ele tomar cuidado.";
		};
	}

	public static String jobBlockDestroyed(String block, int level, boolean own) {
		if (own) {
			return pick(level,
					"O jogador quebrou seu " + block + ", seu posto de trabalho! Pergunte, bravo, e exija que conserte ou pague.",
					"O jogador destruiu seu " + block + " de novo! Você precisa dele para trabalhar. Dê uma bronca séria.",
					"O jogador DESTRUIU seu " + block + ": você perdeu seu trabalho por causa dele! Está furioso; ameace.");
		}
		return pick(level,
				"O jogador quebrou um " + block + ", o posto de trabalho de outro aldeão! Pergunte, bravo, o que ele está fazendo.",
				"O jogador destruiu um " + block + " de um vizinho seu. Dê uma bronca séria: não se quebra o trabalho dos outros.",
				"O jogador DESTRUIU o " + block + " de um vizinho, que perdeu o trabalho! Furioso, ameace chamar o golem de ferro.");
	}

	public static String jobBlockUsed(String player, String block, boolean own) {
		return own
				? player + " está mexendo no seu " + block + ", seu posto de trabalho! Pergunte o que ele está fazendo e peça para não mexer. Se forem amigos, sem tanta raiva."
				: player + " está mexendo num " + block + " de outro aldeão. Diga que não deve mexer nas coisas de trabalho dos outros.";
	}

	/** O que é a peça da vila, a partir do nome (id ou nome em português/inglês). */
	public static String villageThing(String blockName) {
		String b = blockName == null ? "" : blockName.toLowerCase(Locale.ROOT);
		if (b.contains("hay") || b.contains("feno")) return "um fardo de feno, a comida da vila para o inverno";
		if (b.contains("bell") || b.contains("sino")) return "o sino da vila, que avisa todo mundo do perigo";
		if (b.contains("gate") || b.contains("portão") || b.contains("portao")) return "o portão do cercado dos animais";
		if (b.contains("fence") || b.contains("cerca")) return "a cerca da vila, que segura os animais";
		if (b.contains("campfire") || b.contains("fogueira")) return "a fogueira da vila, onde todos cozinham";
		if (b.contains("torch") || b.contains("tocha")) return "uma tocha que ilumina a vila à noite";
		if (b.contains("cauldron") || b.contains("caldeir")) return "o caldeirão que todos usam";
		if (b.contains("water") || b.contains("água") || b.contains("agua")) return "a água do poço da vila";
		if (b.contains("path") || b.contains("gravel") || b.contains("caminho") || b.contains("cascalho")) return "o caminho da vila";
		if (b.contains("wall") || b.contains("muro")) return "o muro que protege as casas";
		if (b.contains("bed") || b.contains("cama")) return "a cama de um aldeão";
		return blockName + " da vila";
	}

	public static String villageVandal(String blockName, int level) {
		String thing = villageThing(blockName);
		return pick(level,
				"O jogador quebrou " + thing + "! Pergunte, bravo, o que ele está fazendo e mande não estragar a vila.",
				"O jogador quebrou de novo " + thing + "! É da vila; dê uma bronca e mande parar.",
				"O jogador está DESTRUINDO a vila (quebrou " + thing + ")! Furioso, ameace chamar o golem de ferro e mande ele sumir.");
	}

	public static String bellDestroyed(String player, boolean furious) {
		return furious
				? player + " DESTRUIU o sino da vila, o único alarme contra ataques! Você está possesso: grite, chame o golem de ferro e mande ele sair da vila já."
				: player + " quebrou o sino da vila, o alarme contra ataques! Chocado e furioso, corra até ele exigindo explicação.";
	}

	public static String containerSnooper(String container, int level) {
		return pick(level,
				"O jogador abriu seu " + container + " sem pedir! Vá até ele, surpreso e chateado, e pergunte o que ele procura.",
				"O jogador está mexendo de novo no seu " + container + "! Dê uma bronca: são suas coisas.",
				"O jogador vive fuçando seu " + container + " para roubar! Furioso, mande ele tirar a mão e sair já.");
	}

	// ---------- fazenda e animais ----------

	public static String farmlandTrampled(String player, boolean hadCrop) {
		return hadCrop
				? player + " pulou na sua plantação e PISOTEOU suas plantas! Furioso, corra até ele e exija que pague o prejuízo."
				: player + " está pulando na sua terra arada. Mande ele sair, isso estraga o solo.";
	}

	public static String plantedCrop(String player) {
		return player + " plantou na fazenda da vila! Você é fazendeiro e ficou tocado com a ajuda. Agradeça numa frase curta.";
	}

	public static String boneMeal(String player) {
		return player + " usou farinha de osso nas plantações da vila e elas cresceram mais rápido. Agradeça numa frase curta.";
	}

	public static String livestockKilled(String player, String animal) {
		return player + " MATOU um " + animal + " criado pela vila! Horrorizado e furioso, grite com ele e mande ele sair da vila.";
	}

	public static String sheepSheared(String player) {
		return player + " tosquiou uma ovelha da vila sem pedir! A lã é da vila; dê uma bronca e diga que devia ter pedido.";
	}
}
