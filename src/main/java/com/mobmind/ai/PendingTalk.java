package com.mobmind.ai;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Fork pt-BR: uma conversa por vez entre um mob e um jogador.
 *
 * Se o jogador fala de novo antes de o mob responder, a nova fala não vira um segundo pedido na
 * fila. Se o pedido atual começou há pouco ({@link #MERGE_WINDOW_MS}), ele é cancelado e refeito com
 * todas as falas juntas (uma resposta só, para tudo). Se já está no fim, a fala fica guardada e,
 * quando a resposta chega, vai num pedido só, já com a resposta anterior no histórico. Antes, cada fala virava um pedido separado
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

	/** Fala nova até este tempo depois do início do pedido: o pedido é refeito com tudo junto. */
	public static final long MERGE_WINDOW_MS = 20_000;

	private static final class State {
		final long sinceMs;
		final String text;
		final StringBuilder pending = new StringBuilder();

		State(long sinceMs, String text) {
			this.sinceMs = sinceMs;
			this.text = text;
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
		IN_FLIGHT.put(key(mob, player), new State(now, text));
		return true;
	}

	/**
	 * O pedido terminou (com resposta ou erro). Retorna o que o jogador disse enquanto isso
	 * (null se nada); quem chama deve enviar isso como uma nova fala.
	 */
	public static synchronized String finish(UUID mob, UUID player) {
		State s = IN_FLIGHT.remove(key(mob, player));
		if (s == null || s.pending.length() == 0) {
			RESTARTS.remove(key(mob, player)); // a conversa respirou: zera o limite
			return null;
		}
		return s.pending.toString();
	}

	/**
	 * Quantas vezes seguidas o pedido desta conversa foi refeito. Limite: quem fala sem parar não pode
	 * adiar a resposta para sempre; depois de {@link #MAX_RESTARTS}, a fala nova espera a resposta.
	 */
	public static final int MAX_RESTARTS = 2;
	private static final Map<String, Integer> RESTARTS = new ConcurrentHashMap<>();

	/** O pedido em andamento começou há pouco e ainda pode ser refeito com a fala nova? */
	public static boolean young(UUID mob, UUID player) {
		State s = IN_FLIGHT.get(key(mob, player));
		return s != null && System.currentTimeMillis() - s.sinceMs < MERGE_WINDOW_MS
				&& RESTARTS.getOrDefault(key(mob, player), 0) < MAX_RESTARTS;
	}

	/**
	 * O pedido em andamento foi cancelado para ser refeito: a fala original volta para o começo do
	 * que está guardado, e tudo vai junto no próximo pedido.
	 */
	public static synchronized void restartWithOriginal(UUID mob, UUID player) {
		State s = IN_FLIGHT.get(key(mob, player));
		if (s == null) return;
		RESTARTS.merge(key(mob, player), 1, Integer::sum);
		String rest = s.pending.toString();
		s.pending.setLength(0);
		s.pending.append(s.text);
		if (!rest.isEmpty()) s.pending.append('\n').append(rest);
	}

	public static String conversationKey(UUID mob, UUID player) {
		return key(mob, player);
	}

	public static boolean busy(UUID mob, UUID player) {
		State s = IN_FLIGHT.get(key(mob, player));
		return s != null && System.currentTimeMillis() - s.sinceMs < STALE_MS;
	}

	public static void clear() {
		IN_FLIGHT.clear();
		RESTARTS.clear();
	}
}
