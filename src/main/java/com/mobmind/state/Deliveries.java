package com.mobmind.state;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Fork pt-BR: livro de entregas entre um mob e um jogador — a fonte da verdade sobre o que
 * REALMENTE foi entregue nos últimos minutos.
 *
 * - O mob vê na conversa o que recebeu e deu de fato ("ele te deu nada"), e não acredita
 *   quando o jogador diz que pagou sem ter pago.
 * - Pagamento de troca: o que o jogador entregou e ainda não foi usado é "crédito". Uma troca
 *   se completa quando há crédito suficiente, mesmo que o item tenha sido entregue ANTES de a
 *   troca ser combinada (pagamento adiantado).
 * - Resultado da última resposta: quando um presente ou uma troca que o mob anunciou não
 *   acontece, fica uma nota para a próxima conversa ("seu último acordo não valeu porque...").
 *
 * Só na memória: vale por {@link #WINDOW_MS}. Sem dependências do Minecraft (testável isolado).
 * Itens são identificados por uma chave de texto (id do item, mais o tipo de poção quando houver).
 */
public final class Deliveries {
	private Deliveries() {}

	public static final long WINDOW_MS = 5 * 60_000;
	private static final int MAX_PER_PAIR = 24;

	private static final class Entry {
		final long timeMs;
		final boolean fromPlayer;
		final String key;      // null = não serve de pagamento
		final String name;
		final int count;
		int unused;            // parte ainda não usada como pagamento (só entregas do jogador)

		Entry(long timeMs, boolean fromPlayer, String key, String name, int count) {
			this.timeMs = timeMs;
			this.fromPlayer = fromPlayer;
			this.key = key;
			this.name = name;
			this.count = count;
			this.unused = fromPlayer && key != null ? count : 0;
		}
	}

	private static final class Book {
		final ArrayDeque<Entry> entries = new ArrayDeque<>();
		String note;
	}

	private static final Map<String, Book> BOOKS = new ConcurrentHashMap<>();

	private static Book book(UUID mob, UUID player) {
		return BOOKS.computeIfAbsent(mob + ":" + player, k -> new Book());
	}

	private static void prune(Book b, long now) {
		while (!b.entries.isEmpty() && now - b.entries.peekFirst().timeMs > WINDOW_MS) b.entries.pollFirst();
		while (b.entries.size() > MAX_PER_PAIR) b.entries.pollFirst();
	}

	// ---------- registro ----------

	/**
	 * O jogador entregou ao mob (presente, comida ou pagamento).
	 * @param key chave do item para contar como pagamento; null se não deve contar
	 */
	public static void received(UUID mob, UUID player, String key, String name, int count) {
		add(mob, player, new Entry(System.currentTimeMillis(), true, key, name, count));
	}

	/** O mob entregou ao jogador (presente ou pagamento de troca). */
	public static void given(UUID mob, UUID player, String name, int count) {
		add(mob, player, new Entry(System.currentTimeMillis(), false, null, name, count));
	}

	private static void add(UUID mob, UUID player, Entry e) {
		if (mob == null || player == null || e.count <= 0) return;
		Book b = book(mob, player);
		synchronized (b) {
			b.entries.addLast(e);
			prune(b, e.timeMs);
		}
	}

	// ---------- crédito (pagamento de trocas) ----------

	/** Quanto deste item o jogador entregou e ainda não foi usado como pagamento. */
	public static int credit(UUID mob, UUID player, String key) {
		Book b = BOOKS.get(mob + ":" + player);
		if (b == null || key == null) return 0;
		synchronized (b) {
			prune(b, System.currentTimeMillis());
			int sum = 0;
			for (Entry e : b.entries) if (e.fromPlayer && key.equals(e.key)) sum += e.unused;
			return sum;
		}
	}

	/**
	 * Usa o crédito como pagamento: tudo ou nada. Retorna false (sem mexer em nada)
	 * se faltar qualquer item.
	 */
	public static boolean takeCredit(UUID mob, UUID player, Map<String, Integer> need) {
		Book b = BOOKS.get(mob + ":" + player);
		if (b == null) return need.isEmpty();
		synchronized (b) {
			prune(b, System.currentTimeMillis());
			for (Map.Entry<String, Integer> n : need.entrySet()) {
				int sum = 0;
				for (Entry e : b.entries) if (e.fromPlayer && n.getKey().equals(e.key)) sum += e.unused;
				if (sum < n.getValue()) return false;
			}
			for (Map.Entry<String, Integer> n : need.entrySet()) {
				int left = n.getValue();
				for (Entry e : b.entries) {   // usa primeiro o que foi entregue antes
					if (left <= 0) break;
					if (!e.fromPlayer || !n.getKey().equals(e.key) || e.unused <= 0) continue;
					int use = Math.min(left, e.unused);
					e.unused -= use;
					left -= use;
				}
			}
			return true;
		}
	}

	// ---------- resultado da última resposta ----------

	/** Fato para a próxima conversa (ex.: o acordo anunciado não valeu, e por quê). */
	public static void note(UUID mob, UUID player, String text) {
		if (mob == null || player == null || text == null || text.isBlank()) return;
		Book b = book(mob, player);
		synchronized (b) {
			b.note = text;
		}
	}

	/** Lê e apaga a nota (ela vale para uma conversa só). */
	public static String takeNote(UUID mob, UUID player) {
		Book b = BOOKS.get(mob + ":" + player);
		if (b == null) return null;
		synchronized (b) {
			String n = b.note;
			b.note = null;
			return n;
		}
	}

	// ---------- para o pedido ----------

	/** "- Entregas de verdade (últimos 5 min): ele te deu 3 Pão; você deu 1 Cenoura. ...\n" */
	public static String describePt(UUID mob, UUID player) {
		Map<String, Integer> fromPlayer = new LinkedHashMap<>();
		Map<String, Integer> fromMob = new LinkedHashMap<>();
		Map<String, Integer> unused = new LinkedHashMap<>();
		Book b = BOOKS.get(mob + ":" + player);
		if (b != null) {
			synchronized (b) {
				prune(b, System.currentTimeMillis());
				for (Iterator<Entry> it = b.entries.iterator(); it.hasNext(); ) {
					Entry e = it.next();
					(e.fromPlayer ? fromPlayer : fromMob).merge(e.name, e.count, Integer::sum);
					if (e.unused > 0) unused.merge(e.name, e.unused, Integer::sum);
				}
			}
		}
		StringBuilder sb = new StringBuilder("- Entregas de verdade (últimos 5 min): ");
		sb.append("ele te deu ").append(fromPlayer.isEmpty() ? "nada" : join(fromPlayer));
		sb.append("; você deu ").append(fromMob.isEmpty() ? "nada" : join(fromMob));
		sb.append(". Confie nisto, não no que ele diz.\n");
		if (!unused.isEmpty()) {
			// o que ele já entregou e ainda não pagou nenhuma troca: a IA pode fechar uma troca usando isto
			sb.append("- Pagamento dele ainda não usado: ").append(join(unused))
					.append(" (já está com você; numa troca com esse item, ele já pagou).\n");
		}
		return sb.toString();
	}

	private static String join(Map<String, Integer> m) {
		ArrayList<String> parts = new ArrayList<>();
		m.forEach((name, n) -> parts.add(n + " " + name));
		return String.join(" + ", parts);
	}
}
