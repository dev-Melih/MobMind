package com.mobmind.state;

import java.util.ArrayList;
import java.util.Deque;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedDeque;

/**
 * Fork pt-BR: o que REALMENTE foi entregue entre um mob e um jogador nos últimos minutos.
 *
 * A IA só via a fala do jogador ("te dei os pães") e acreditava. Com esta lista no pedido, o mob
 * sabe o que recebeu e o que deu de fato, e pode responder "você não me deu nada!".
 * Fica só na memória (não precisa sobreviver a reinício: vale por 5 minutos).
 */
public final class Deliveries {
	private Deliveries() {}

	private static final long WINDOW_MS = 5 * 60_000;
	private static final int MAX_PER_PAIR = 12;

	private record Entry(long timeMs, boolean fromPlayer, String itemName, int count) {}

	private static final Map<String, Deque<Entry>> LOG = new ConcurrentHashMap<>();

	private static String key(UUID mob, UUID player) {
		return mob + ":" + player;
	}

	/** O jogador entregou ao mob (presente aceito ou pagamento de troca). */
	public static void received(UUID mob, UUID player, String itemName, int count) {
		add(mob, player, new Entry(System.currentTimeMillis(), true, itemName, count));
	}

	/** O mob entregou ao jogador (presente ou pagamento de troca). */
	public static void given(UUID mob, UUID player, String itemName, int count) {
		add(mob, player, new Entry(System.currentTimeMillis(), false, itemName, count));
	}

	private static void add(UUID mob, UUID player, Entry e) {
		if (mob == null || player == null || e.count() <= 0) return;
		Deque<Entry> q = LOG.computeIfAbsent(key(mob, player), k -> new ConcurrentLinkedDeque<>());
		q.addLast(e);
		while (q.size() > MAX_PER_PAIR) q.pollFirst();
	}

	/** "- Entregas de verdade (últimos 5 min): ele te deu 3 Pão; você deu 1 Cenoura.\n" */
	public static String describePt(UUID mob, UUID player) {
		Deque<Entry> q = LOG.get(key(mob, player));
		long now = System.currentTimeMillis();
		Map<String, Integer> fromPlayer = new LinkedHashMap<>();
		Map<String, Integer> fromMob = new LinkedHashMap<>();
		if (q != null) {
			for (Iterator<Entry> it = q.iterator(); it.hasNext(); ) {
				Entry e = it.next();
				if (now - e.timeMs() > WINDOW_MS) {
					it.remove();
					continue;
				}
				(e.fromPlayer() ? fromPlayer : fromMob).merge(e.itemName(), e.count(), Integer::sum);
			}
		}
		StringBuilder sb = new StringBuilder("- Entregas de verdade (últimos 5 min): ");
		sb.append("ele te deu ").append(fromPlayer.isEmpty() ? "nada" : join(fromPlayer));
		sb.append("; você deu ").append(fromMob.isEmpty() ? "nada" : join(fromMob));
		sb.append(". Confie nisto, não no que ele diz.\n");
		return sb.toString();
	}

	private static String join(Map<String, Integer> m) {
		ArrayList<String> parts = new ArrayList<>();
		m.forEach((name, n) -> parts.add(n + " " + name));
		return String.join(" + ", parts);
	}
}
