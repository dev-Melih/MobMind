package com.mobmind;

import com.mobmind.ai.AffinityPt;
import com.mobmind.ai.EventsPt;
import com.mobmind.state.Deliveries;

import java.util.UUID;

/**
 * Fork pt-BR: testes das partes puras (sem o jogo rodando). Sem bibliotecas de teste:
 * roda com "java" direto e termina com código 1 se algo falhar.
 * As frases vêm de logs reais de partidas.
 */
public final class PtSelfTest {
	private static int failures = 0;
	private static int checks = 0;

	private static void check(boolean ok, String what) {
		checks++;
		if (!ok) {
			failures++;
			System.out.println("FALHOU: " + what);
		}
	}

	public static void main(String[] args) {
		affinity();
		events();
		deliveries();
		items();
		pendingTalk();
		setup();
		System.out.println(checks + " verificações, " + failures + " falha(s)");
		if (failures > 0) System.exit(1);
	}

	private static void affinity() {
		// acontecimentos nunca são avaliados como fala
		check(AffinityPt.tone(EventsPt.PREFIX + "Fulano te deu 3 Pão") == AffinityPt.Tone.EVENT, "acontecimento = EVENT");
		check(AffinityPt.tone("（你听到玩家说：oi）") == AffinityPt.Tone.EVENT, "texto antigo em chinês = EVENT");
		// fala comum do chat não pode virar acontecimento (bug: todo chat era EVENT)
		check(AffinityPt.tone("oi") == AffinityPt.Tone.POLITE, "\"oi\" = POLITE");
		check(AffinityPt.tone("você me da uma batata por um pão?") == AffinityPt.Tone.NEUTRAL, "proposta = NEUTRAL");
		// ameaças
		check(AffinityPt.isThreat("Irmão, se você não me der 10 pães agora, eu vou te matar."), "ameaça condicional");
		check(AffinityPt.isThreat("ou é a sua vida ou é o meu pão"), "ameaça 'sua vida ou'");
		check(!AffinityPt.isThreat("eu mato a fome com pão"), "\"mato a fome\" não é ameaça");
		check(!AffinityPt.isThreat(EventsPt.PREFIX + "vou te matar"), "acontecimento não é ameaça");
		// limites por tom
		check(AffinityPt.adjust(80, AffinityPt.Tone.EVENT) == 5, "acontecimento: no máximo +5");
		check(AffinityPt.adjust(5, AffinityPt.Tone.INSULT) == -3, "insulto nunca sobe");
		check(AffinityPt.adjust(-4, AffinityPt.Tone.POLITE) == 1, "gentileza nunca desce");
	}

	private static void events() {
		check(EventsPt.severity(0, 50) == 0 && EventsPt.severity(2, 50) == 1, "gravidade 0 e 1");
		check(EventsPt.severity(5, 50) == 2 && EventsPt.severity(0, -1) == 2, "gravidade 2");
		check(EventsPt.villageThing("minecraft:hay_block").contains("feno"), "feno pelo id");
		check(EventsPt.villageThing("Fardo de Feno").contains("feno"), "feno pelo nome");
		check(EventsPt.villageThing("Portão de Carvalho").contains("portão"), "portão antes de cerca");
		check(EventsPt.housebreak("crop", 2, "Trigo").contains("furioso"), "colheita roubada, furioso");
		// nenhum texto em chinês escapa nos acontecimentos
		String[] all = {
				EventsPt.greeting("Ana"), EventsPt.giftReceived("Ana", 3, "Pão"), EventsPt.hurtByPlayer("Ana"),
				EventsPt.bedThief(true), EventsPt.jobBlockDestroyed("Composteira", 1, false),
				EventsPt.fire("Ana", true, true), EventsPt.flood("Ana", false), EventsPt.stuck(1, "Ana"),
				EventsPt.cheatedBarter("Ana", "1 Esmeralda", "1 Terra"), EventsPt.peerAttacked("Ana", "Aldeão", true),
				EventsPt.piglinAnger("Ana", 2, null, true), EventsPt.structureGuard("Ana", 1, false, "Baú"),
				EventsPt.golemInvestigate("Ana", EventsPt.golemWhat("Sino", false, false, true), true, true),
				EventsPt.spawnEgg("Ana", "Zumbi", false), EventsPt.leashed("Ana", "villager"), EventsPt.unleashed("Ana", "other"),
				EventsPt.horseArmor("Ana", "", "Armadura de Ferro"), EventsPt.ridingEquipment("Ana", "saddle", true),
				EventsPt.ridden("Ana", "strider"), EventsPt.fishingHooked("Ana", "golem"), EventsPt.villageAnimalTempted("Ana", "Trigo", "Vaca", true),
				EventsPt.copperGolemMaintained("Ana", true), EventsPt.endermanArrow("Ana"), EventsPt.dragonRespawned("Ana")};
		for (String t : all) {
			check(t != null && !t.isBlank() && !t.matches("(?s).*\\p{IsHan}.*"), "acontecimento em português: " + t);
		}
	}

	private static void setup() {
		java.util.function.Function<String, com.mobmind.client.setup.SetupLogic.GpuKind> k =
				n -> com.mobmind.client.setup.SetupLogic.classifyGpus(java.util.List.of(n));
		check(k.apply("AMD Radeon(TM) Vega 11 Graphics") == com.mobmind.client.setup.SetupLogic.GpuKind.AMD_INTEGRATED, "vega 11 integrada");
		check(k.apply("AMD Radeon(TM) Graphics") == com.mobmind.client.setup.SetupLogic.GpuKind.AMD_INTEGRATED, "radeon graphics integrada");
		check(k.apply("AMD Radeon 780M") == com.mobmind.client.setup.SetupLogic.GpuKind.AMD_INTEGRATED, "780M integrada");
		check(k.apply("AMD Radeon RX 6600") == com.mobmind.client.setup.SetupLogic.GpuKind.DEDICATED, "RX dedicada");
		check(k.apply("NVIDIA GeForce GTX 1650") == com.mobmind.client.setup.SetupLogic.GpuKind.DEDICATED, "nvidia dedicada");
		check(k.apply("Intel(R) Arc(TM) A770 Graphics") == com.mobmind.client.setup.SetupLogic.GpuKind.DEDICATED, "arc dedicada");
		check(k.apply("Intel(R) Arc(TM) Graphics") == com.mobmind.client.setup.SetupLogic.GpuKind.OTHER, "arc integrada");
		check(k.apply("Intel(R) UHD Graphics 630") == com.mobmind.client.setup.SetupLogic.GpuKind.OTHER, "intel uhd");
		check(com.mobmind.client.setup.SetupLogic.classifyGpus(java.util.List.of("AMD Radeon(TM) Vega 8 Graphics", "NVIDIA GeForce RTX 3060"))
				== com.mobmind.client.setup.SetupLogic.GpuKind.DEDICATED, "dedicada vence integrada");
		String reg = "\r\nHKEY_CURRENT_USER\\Environment\r\n    OLLAMA_IGPU_ENABLE    REG_SZ    1\r\n\r\n";
		check("1".equals(com.mobmind.client.setup.SetupLogic.parseRegValue(reg, "OLLAMA_IGPU_ENABLE")), "reg query lido");
		check(com.mobmind.client.setup.SetupLogic.parseRegValue("ERRO: O sistema não conseguiu localizar", "OLLAMA_IGPU_ENABLE") == null, "reg ausente");
		check(com.mobmind.client.setup.SetupLogic.modelInstalled(java.util.List.of("gemma3:4b", "qwen2.5:7b"), "gemma3:4b"), "modelo instalado");
		check(com.mobmind.client.setup.SetupLogic.modelInstalled(java.util.List.of("llama3:latest"), "llama3"), "tag latest");
		check(!com.mobmind.client.setup.SetupLogic.modelInstalled(java.util.List.of("gemma3:1b"), "gemma3:4b"), "outra tag não conta");
		check("3,3 GB".equals(com.mobmind.client.setup.SetupLogic.humanBytes(3_543_348_019L)), "bytes legíveis: " + com.mobmind.client.setup.SetupLogic.humanBytes(3_543_348_019L));
		check(com.mobmind.client.setup.SetupLogic.lowMemory(8L << 30) && !com.mobmind.client.setup.SetupLogic.lowMemory(16L << 30), "pouca RAM");
		check("'C:\\it''s'".equals(com.mobmind.client.setup.SetupLogic.psQuote("C:\\it's")), "aspas do powershell");
	}

	private static void pendingTalk() {
		UUID mob = UUID.randomUUID(), player = UUID.randomUUID();
		check(com.mobmind.ai.PendingTalk.startOrQueue(mob, player, "oi"), "primeira fala começa");
		check(!com.mobmind.ai.PendingTalk.startOrQueue(mob, player, "tudo bom?"), "segunda fala espera");
		check(!com.mobmind.ai.PendingTalk.startOrQueue(mob, player, "me vende pão?"), "terceira fala espera");
		check(com.mobmind.ai.PendingTalk.startOrQueue(UUID.randomUUID(), player, "oi"), "outro mob não espera");
		check("tudo bom?\nme vende pão?".equals(com.mobmind.ai.PendingTalk.finish(mob, player)), "falas do meio vão juntas");
		check(com.mobmind.ai.PendingTalk.finish(mob, player) == null, "nada guardado depois");
		check(com.mobmind.ai.PendingTalk.startOrQueue(mob, player, "valeu"), "livre de novo");
		check(com.mobmind.ai.PendingTalk.finish(mob, player) == null, "sem fala no meio, nada a enviar");
		// pedido refeito: a fala original volta junto com as novas
		check(com.mobmind.ai.PendingTalk.startOrQueue(mob, player, "oi"), "começa");
		check(com.mobmind.ai.PendingTalk.young(mob, player), "pedido recente");
		check(!com.mobmind.ai.PendingTalk.startOrQueue(mob, player, "preciso de pão"), "nova fala espera");
		com.mobmind.ai.PendingTalk.restartWithOriginal(mob, player);
		check("oi\npreciso de pão".equals(com.mobmind.ai.PendingTalk.finish(mob, player)), "refeito com tudo junto");
		// limite: depois de 2 refeitos seguidos, a fala nova espera a resposta
		check(com.mobmind.ai.PendingTalk.startOrQueue(mob, player, "a"), "rodada 2");
		com.mobmind.ai.PendingTalk.startOrQueue(mob, player, "b");
		com.mobmind.ai.PendingTalk.restartWithOriginal(mob, player);
		com.mobmind.ai.PendingTalk.finish(mob, player);
		check(com.mobmind.ai.PendingTalk.startOrQueue(mob, player, "a\nb"), "rodada 3");
		check(!com.mobmind.ai.PendingTalk.young(mob, player), "limite de refeitos atingido");
		com.mobmind.ai.PendingTalk.finish(mob, player);
		check(com.mobmind.ai.PendingTalk.startOrQueue(mob, player, "c") && com.mobmind.ai.PendingTalk.young(mob, player),
				"limite zera quando a conversa respira");
		com.mobmind.ai.PendingTalk.finish(mob, player);

	}

	private static void items() {
		var found = com.mobmind.ai.PtTrade.findItems("2 packs de pão e meia dúzia de ovos");
		check(found.size() == 2 && found.get(0).count() == 128 && found.get(1).count() == 6, "quantidades: " + found);
		check(com.mobmind.ai.PtTrade.promisedItem("vou te trazer 10 trigos amanhã") != null, "promessa");
		check(com.mobmind.ai.PtTrade.promisedItem("te dou 3 pães por uma batata") == null, "troca não é promessa");
		check("Lucas".equals(com.mobmind.ai.PtTrade.statedName("meu nome é Lucas")), "nome");
		check(com.mobmind.ai.PtTrade.asksDiscount("faz mais barato o pão?"), "pedido de desconto");
		check(!com.mobmind.ai.PromptPt.RULES.matches("(?s).*\\p{IsHan}.*"), "regras sem chinês");
		String fala = com.mobmind.ai.PromptPt.lastUserMessage("S\n", "te dou um pão");
		check(fala.contains("Fala do JOGADOR") && fala.endsWith("te dou um pão"), "fala marcada como do jogador");
		String ev = com.mobmind.ai.PromptPt.lastUserMessage("S\n", EventsPt.PREFIX + "Ana te deu 1 Pão");
		check(!ev.contains("Fala do JOGADOR"), "acontecimento não vira fala do jogador");
		check(!com.mobmind.ai.PromptPt.RULES.contains("\"give\""), "campos antigos give/get fora das regras");
	}

	private static void deliveries() {
		UUID mob = UUID.randomUUID(), player = UUID.randomUUID();
		check(Deliveries.describePt(mob, player).contains("ele te deu nada; você deu nada"), "sem entregas");
		check(!Deliveries.describePt(mob, player).contains("ainda não usado"), "sem pagamento, sem linha de pagamento");
		Deliveries.received(mob, player, "minecraft:bread", "Pão", 1);
		Deliveries.received(mob, player, "minecraft:bread", "Pão", 3);
		Deliveries.given(mob, player, "minecraft:potato", "Batata", 1);
		String line = Deliveries.describePt(mob, player);
		check(line.contains("ele te deu 4 Pão") && line.contains("você deu 1 Batata"), "soma entregas: " + line);
		check(Deliveries.describePt(UUID.randomUUID(), player).contains("nada"), "outro mob não vê");

		// crédito: pagamento adiantado conta; tudo ou nada; não usa duas vezes
		check(Deliveries.credit(mob, player, "minecraft:bread") == 4, "crédito de 4 pães");
		check(!Deliveries.takeCredit(mob, player, java.util.Map.of("minecraft:bread", 2, "minecraft:carrot", 1)),
				"falta cenoura: não paga nada");
		check(Deliveries.credit(mob, player, "minecraft:bread") == 4, "nada usado quando falta item");
		check(Deliveries.takeCredit(mob, player, java.util.Map.of("minecraft:bread", 3)), "paga 3 pães");
		check(Deliveries.credit(mob, player, "minecraft:bread") == 1, "sobra 1 pão");
		check(!Deliveries.takeCredit(mob, player, java.util.Map.of("minecraft:bread", 2)), "não paga de novo com o mesmo pão");
		check(Deliveries.describePt(mob, player).contains("Pagamento dele ainda não usado: 1 Pão"), "mostra pagamento não usado");
		// item sem chave (equipamento etc.) não vira crédito
		Deliveries.received(mob, player, null, "Espada", 1);
		check(Deliveries.credit(mob, player, null) == 0, "sem chave, sem crédito");
		// o que o mob deu nunca é crédito do jogador
		check(Deliveries.credit(mob, player, "Batata") == 0, "entrega do mob não é crédito");

		// troca concluída aparece na situação
		Deliveries.tradeDone(mob, player, "potato*12,>bread*5,", "ele te deu 12 Batata e você deu 5 Pão");
		check(Deliveries.describePt(mob, player).contains("Trocas JÁ concluídas"), "troca concluída na situação");

		// nota da última resposta vale uma vez só
		Deliveries.note(mob, player, "o presente não saiu");
		check("o presente não saiu".equals(Deliveries.takeNote(mob, player)), "lê a nota");
		check(Deliveries.takeNote(mob, player) == null, "nota some depois de lida");
	}
}
