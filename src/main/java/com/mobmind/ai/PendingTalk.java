package com.mobmind.ai;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Fork pt-BR: uma conversa por vez entre um mob e um jogador.
 *
 * Se o jogador fala de novo antes de o mob responder, a nova fala não vira um segundo pedido na
 * fila: ela fica guardada e, quando a resposta atual chega, tudo o que foi dito no meio vai num
 * pedido só, já com a resposta anterior no histórico. Antes, cada fala virava um pedido separado
 * montado sem as respostas ainda pendentes; com 3 falas seguidas, cada resposta chegava atrasada,
 * respondendo à fala anterior (no teste: a troca de 5 batatas foi combinada depois de a de 8 já ter
 * sido concluída).
 *
 * Sem dependências do Minecraft (testável isoladamente).
 */
public final class PendingTalk {
	private PendingTalk() {}

	/** Pedido "em andamento" mais velho que isto é considerado perdido (falha não avisada). */
	static final long STALE_MS = 150_000;

	private static final class State {
		final long sinceMs;
		final StringBuilder pending = new StringBuilder();

		State(long sinceMs) {
			this.sinceMs = sinceMs;
		}
	}

	private static final Map<String, State> IN_FLIGHT = new ConcurrentHashMap<>();

	private static String key(UUID mob, UUID player) {
		return mob + ":" + player;
	}

	/**
	 * Tenta começar um pedido. Se já há um em andamento para este mob e jogador, guarda a fala
	 * para depois e retorna false.
	 */
	public static synchronized boolean startOrQueue(UUID mob, UUID player, String text) {
		long now = System.currentTimeMillis();
		State s = IN_FLIGHT.get(key(mob, player));
		if (s != null && now - s.sinceMs < STALE_MS) {
			if (s.pending.length() > 0) s.pending.append('\n');
			s.pending.append(text);
			return false;
		}
		IN_FLIGHT.put(key(mob, player), new State(now));
		return true;
	}

	/**
	 * O pedido terminou (com resposta ou erro). Retorna o que o jogador disse enquanto isso
	 * (null se nada); quem chama deve enviar isso como uma nova fala.
	 */
	public static synchronized String finish(UUID mob, UUID player) {
		State s = IN_FLIGHT.remove(key(mob, player));
		if (s == null || s.pending.length() == 0) return null;
		return s.pending.toString();
	}

	public static boolean busy(UUID mob, UUID player) {
		State s = IN_FLIGHT.get(key(mob, player));
		return s != null && System.currentTimeMillis() - s.sinceMs < STALE_MS;
	}

	public static void clear() {
		IN_FLIGHT.clear();
	}
}
