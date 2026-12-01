package com.mobmind.ai;

import com.mobmind.MobMindMod;
import com.mobmind.config.MobMindConfig;
import com.mobmind.state.MobMemory;
import com.mobmind.state.MobMindState;
import com.mobmind.util.MobMindExecutor;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ConcurrentLinkedQueue;

/**
 * Fork pt-BR: resumo das conversas antigas.
 *
 * Quando o histórico enche, as falas mais antigas saem do pedido. Em vez de sumirem, elas entram
 * numa fila; quando a IA está livre (ninguém falando há 90 s), um pedido curto resume o trecho em
 * uma frase, que vira lembrança: "Conversamos: ele contou que mora numa casa de madeira perto do rio".
 *
 * O resumo é um evento automático: se o jogador começar a falar, ele é cancelado e tenta de novo depois.
 */
public final class ConversationSummarizer {
	private ConversationSummarizer() {}

	public static final String PREFIX = "Conversamos: ";
	/** Só resume se o jogador está calado há este tempo (não disputa a IA com a conversa). */
	/**
	 * Só resume depois de 90 s sem ninguém conversar: o resumo vira lembrança, que fica no começo do
	 * pedido; resumir no meio da conversa obrigava a IA a reler tudo (de ~250 para ~1000 palavras, +30 s).
	 */
	private static final long IDLE_MS = 90_000;
	private static final int MAX_QUEUE = 20;

	private record Job(UUID mob, UUID player, String mobName, List<MobMindState.ConversationEntry> lines, long day, int tries) {}

	private static final ConcurrentLinkedQueue<Job> QUEUE = new ConcurrentLinkedQueue<>();
	private static volatile boolean running = false;

	/** Guarda um trecho que saiu do histórico. Ignora trechos só de eventos automáticos. */
	public static void enqueue(UUID mob, UUID player, String mobName, List<MobMindState.ConversationEntry> removed, long day) {
		if (removed == null || removed.isEmpty() || !MobMindState.isPlayerPortuguese(player)) return;
		boolean hasPlayerSpeech = false;
		for (MobMindState.ConversationEntry e : removed) {
			if ("user".equals(e.role()) && !isEvent(e.content())) { hasPlayerSpeech = true; break; }
		}
		if (!hasPlayerSpeech) return;
		if (QUEUE.size() >= MAX_QUEUE) QUEUE.poll();
		QUEUE.add(new Job(mob, player, mobName, new ArrayList<>(removed), day, 0));
	}

	private static boolean isEvent(String s) {
		String t = s == null ? "" : s.strip();
		return t.startsWith("(") || t.startsWith("（");
	}

	/** Chamado de tempos em tempos pelo servidor. Roda no máximo um resumo por vez. */
	public static void tick() {
		if (running || QUEUE.isEmpty()) return;
		MobMindConfig cfg = MobMindConfig.get();
		if (!cfg.isApiReady() || !cfg.isLocalEndpoint()) return;
		if (MobAiService.msSinceAnyPlayerTalk() < IDLE_MS) return;
		if (!MobMindExecutor.tryAcquireApiSlot()) return;
		Job job = QUEUE.poll();
		if (job == null) {
			MobMindExecutor.releaseApiSlot();
			return;
		}
		running = true;
		MobMindExecutor.runAsync(() -> {
			try {
				OpenAiClient.AUTO_EVENT.set(true);
				String summary = OpenAiClient.summarize(cfg, buildPrompt(job));
				summary = clean(summary);
				if (summary != null) {
					MobMemory.add(job.mob(), job.player(), PREFIX + summary, job.day());
					MobMindMod.LOGGER.info("[MobMind] Resumo de conversa guardado ({}): {}", job.mobName(), summary);
				}
			} catch (Exception e) {
				// cancelado (o jogador começou a falar) ou falhou: tenta de novo mais tarde, até 3 vezes
				if (job.tries() < 2) {
					QUEUE.add(new Job(job.mob(), job.player(), job.mobName(), job.lines(), job.day(), job.tries() + 1));
				}
				MobMindMod.LOGGER.info("[MobMind] Resumo adiado: {}", e.getMessage());
			} finally {
				OpenAiClient.AUTO_EVENT.set(false);
				MobMindExecutor.releaseApiSlot();
				running = false;
			}
		});
	}

	static String buildPrompt(Job job) {
		StringBuilder sb = new StringBuilder();
		sb.append("Abaixo há um trecho de conversa entre um jogador de Minecraft e ").append(job.mobName())
				.append(". Resuma em UMA frase curta (até 110 caracteres), em português, do ponto de vista de ")
				.append(job.mobName()).append(", só o que vale lembrar depois (pedidos, promessas, o que o jogador ")
				.append("contou de si, combinados). Fale do jogador como \"ele\". Sem aspas, sem explicação.\n\n");
		for (MobMindState.ConversationEntry e : job.lines()) {
			if (isEvent(e.content())) continue;
			sb.append("user".equals(e.role()) ? "Jogador: " : job.mobName() + ": ")
					.append(e.content().replace('\n', ' ')).append('\n');
		}
		return sb.toString();
	}

	/** Limpa a frase do modelo; null se vier vazia ou inútil. */
	static String clean(String s) {
		if (s == null) return null;
		String t = s.strip().replaceAll("^[\"'“”\\-• ]+|[\"'“”]+$", "").replaceAll("\\s+", " ");
		if (t.toLowerCase().startsWith("resumo:")) t = t.substring(7).strip();
		if (t.length() < 8) return null;
		if (t.length() > 160) t = t.substring(0, 157) + "...";
		return t;
	}
}
