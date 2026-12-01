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

	// ---------- golens, piglins, guardas e chefes ----------

	public static String copperGolemMaintained(String player, boolean waxed) {
		return player + (waxed ? " passou cera em você para não oxidar" : " tirou a sua ferrugem")
				+ " e você está se sentindo ótimo. Agradeça em frases curtas e mecânicas (pode falar de tarefas, botões ou ferrugem).";
	}

	public static String piglinBarter(String player) {
		return "Você aceitou a barra de ouro de " + player + " e deu o item da troca. Comente a troca do seu jeito.";
	}

	/** type: 1 = minerando ouro, 2 = mexendo no baú, outro = roubando. */
	public static String piglinAnger(String player, int type, String target, boolean brute) {
		String what = switch (type) {
			case 1 -> "minerando " + (target != null ? target : "o ouro") + " do SEU bastião";
			case 2 -> "saqueando " + (target != null ? target : "o baú") + " do bastião";
			default -> "roubando o bastião";
		};
		return player + " está " + what + "! " + (brute
				? "Você é um Piglin Bruto, o guarda mais feroz: urre e parta para cima com o machado."
				: "É o SEU ouro! Bufe, grunha, grite com o ladrão e ataque.");
	}

	/** guardType: 1 mansão, 2 cabana da bruxa, 3 naufrágio/ruína, 4 ruínas do Nether, outro masmorra/templo. */
	public static String structureGuard(String player, int guardType, boolean breaking, String target) {
		String place = switch (guardType) {
			case 1 -> "Mansão da Floresta";
			case 2 -> "cabana";
			case 3 -> "naufrágio";
			case 4 -> "ruína do Nether";
			default -> "masmorra";
		};
		return "O intruso " + player + " está " + (breaking ? "quebrando " : "saqueando ") + target
				+ " na SUA " + place + "! Você é o guarda daqui: urre e ataque o ladrão.";
	}

	/** O golem de ferro vê o jogador estragando a vila. */
	public static String golemInvestigate(String player, String what, boolean attack, boolean again) {
		if (attack) {
			return player + " vive " + what + "! Chega: você é o protetor da vila. Dê um aviso final grave e ataque.";
		}
		return player + (again ? " está de novo " : " está ") + what
				+ "! Você é o golem de ferro da vila: " + (again ? "dê um aviso sério, com voz grave." : "vá ver e mande parar, com voz grave.");
	}

	public static String golemWhat(String target, boolean container, boolean job, boolean villageProp) {
		if (container) return "mexendo num " + target + " da vila";
		if (job) return "quebrando um " + target + " (posto de trabalho de um aldeão)";
		if (villageProp) return "destruindo " + target + " da vila";
		return "quebrando " + target + " na vila";
	}

	public static String endCrystalAttacked(String player) {
		return player + " está destruindo o Cristal do End que te cura! Dor e fúria: urre ou ameace para ele parar.";
	}

	public static String dragonRespawned(String player) {
		return "Você acabou de renascer pelos Cristais do End. " + player + " está por perto. Anuncie a sua volta ou ameace.";
	}

	public static String endermanArrow(String player) {
		return player + " te acertou uma flecha e você se teleportou para escapar. Zombe da mira dele com voz estranha e entrecortada. Curto.";
	}

	// ---------- ovo gerador, laço, montaria ----------

	public static String spawnEgg(String player, String eggMob, boolean sameType) {
		return sameType
				? player + " está segurando um ovo gerador de " + eggMob + ", da sua espécie. Reaja: surpresa, desconfiança, curiosidade ou arrepio."
				: player + " está segurando um ovo gerador de " + eggMob + ". Reaja: confuso, curioso ou ofendido (ele acha que você é outra coisa?).";
	}

	/** kind: golem, villager, happy_ghast ou outro. */
	public static String leashed(String player, String kind) {
		return switch (kind) {
			case "golem" -> player + " está tentando te amarrar com um laço, a você, o golem de ferro! É um insulto: urre, afaste o laço e avise para nunca mais fazer isso.";
			case "villager" -> player + " está tentando te amarrar com um laço como se fosse um bicho! Proteste alto, mande soltar e ameace chamar o golem de ferro.";
			case "happy_ghast" -> player + " está te prendendo num laço. Você flutua livre pelo céu; ficar amarrado parece errado. Reclame do seu jeito gentil.";
			default -> player + " te prendeu num laço. Você não gosta de ficar amarrado: se gosta dele, aguenta reclamando; se não, mostre irritação.";
		};
	}

	public static String unleashed(String player, String kind) {
		return switch (kind) {
			case "golem" -> player + " tirou o laço de você. A humilhação acabou: resmungue com dignidade ou avise para não repetir.";
			case "villager" -> player + " te soltou do laço. Que alívio! Reclame da humilhação ou agradeça, conforme a amizade.";
			case "happy_ghast" -> player + " tirou o seu laço e você pode flutuar livre de novo. Mostre alegria.";
			default -> player + " tirou o seu laço e você está livre. Reaja: alívio ou agradecimento.";
		};
	}

	public static String horseArmor(String player, String oldArmor, String newArmor) {
		if (oldArmor.isEmpty()) return player + " te colocou " + newArmor + ". Você se sente protegido, talvez um pouco pesado. Reaja.";
		if (newArmor.isEmpty()) return player + " tirou a sua " + oldArmor + ". Você ficou mais leve, mas exposto. Reaja.";
		return player + " trocou a sua armadura: " + oldArmor + " por " + newArmor + ". Reaja.";
	}

	public static String saddleRemoved(String player) {
		return player + " tirou a sua sela. Você se sente mais leve e livre. Reaja.";
	}

	/** itemType: saddle, armor ou fungo distorcido. */
	public static String ridingEquipment(String player, String itemType, boolean tamed) {
		return switch (itemType) {
			case "saddle" -> player + " te colocou uma sela: agora pode te montar. " + (tamed
					? "Você confia nele: mostre que está pronto para a aventura."
					: "Reaja: animado, orgulhoso ou conformado.");
			case "armor" -> player + " te colocou uma armadura de cavalo. Você se sente protegido e cuidado. Agradeça do seu jeito.";
			default -> player + " está te atraindo com fungo distorcido, a sua comida favorita! Mostre animação e fome.";
		};
	}

	/** entity: skeleton_horse, zombie_horse, strider ou outro. */
	public static String ridden(String player, String entity) {
		return switch (entity) {
			case "skeleton_horse" -> player + " montou em você, um cavalo esqueleto. Reaja: bufo chacoalhando os ossos, aceitação silenciosa ou estranhamento.";
			case "zombie_horse" -> player + " montou em você, um cavalo zumbi. Reaja: gemido de aceitação ou surpresa por um vivo te montar.";
			case "strider" -> player + " montou em você, um lavagante. Reaja: um tremor (você gosta de calor), um estalo feliz ou leve estranhamento.";
			default -> player + " montou em você. Diga como se sente carregando ele.";
		};
	}

	// ---------- animais da vila, lhamas do mercador e gato da bruxa ----------

	public static String villageAnimalLeashed(String player, String animal, boolean pet) {
		return pet
				? player + " está amarrando o SEU " + animal + " de estimação com um laço! Proteste e mande soltar."
				: player + " está amarrando um " + animal + " da vila com um laço. Pergunte o que ele pensa que vai fazer com o animal.";
	}

	public static String villageAnimalTempted(String player, String item, String animal, boolean pet) {
		return pet
				? player + " está atraindo o SEU " + animal + " de estimação com " + item + "! Mande ele parar de levar o seu bicho."
				: player + " está atraindo um " + animal + " da vila com " + item + ". Desconfie: pergunte se ele quer levar o animal.";
	}

	public static String traderLlamaLeashed(String player) {
		return player + " amarrou uma das SUAS lhamas de carga com um laço! Exija que devolva, ameaçando com cuspe de lhama.";
	}

	public static String traderLlamaRidden(String player) {
		return player + " subiu e está MONTANDO uma das suas lhamas de carga! Mande descer agora: ela carrega a sua mercadoria.";
	}

	public static String traderLlamaReturned(String player) {
		return player + " trouxe de volta a sua lhama de carga. Agradeça do seu jeito de mercador (pode oferecer um desconto de brincadeira).";
	}

	public static String traderLlamaHooked(String player) {
		return player + " fisgou a sua lhama com uma vara de pescar e ela está berrando de dor! Mande parar já.";
	}

	public static String witchCatLeashed(String player) {
		return player + " amarrou o SEU gato preto, o seu familiar! Ameace com uma maldição até ele soltar.";
	}

	public static String witchCatHooked(String player) {
		return player + " fisgou o seu amado gato preto com uma vara de pescar! Grite uma maldição e prepare uma poção.";
	}

	/** kind: golem, villager, hostile ou outro. */
	public static String fishingHooked(String player, String kind) {
		return switch (kind) {
			case "golem" -> player + " te fisgou com uma vara de pescar como se fosse um peixe! Para um golem de ferro é um insulto: urre e avise que vai reagir.";
			case "villager" -> player + " te fisgou com uma vara de pescar e está puxando a linha! Dói e é muito grosseiro: grite e ameace chamar o golem.";
			case "hostile" -> player + " te fisgou com uma vara de pescar! Furioso, urre ou sibile e ataque.";
			default -> player + " te fisgou com uma vara de pescar! Dói: reclame, ou estranhe se gostar dele.";
		};
	}
}
