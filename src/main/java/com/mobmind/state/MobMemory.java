package com.mobmind.state;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Fork pt-BR: memória de longo prazo de cada mob sobre cada jogador.
 *
 * Guarda fatos curtos ("Trocou comigo: me deu Diamante×1, levou Pão×10") que entram no pedido
 * fixo (system) da IA. Diferente do histórico de conversa, não some depois de algumas falas,
 * e diferente das mágoas (grudges), não expira: o mob lembra dias depois.
 * Fatos repetidos não ocupam espaço novo: viram "(3x)". No máximo MAX_PER_PAIR por mob/jogador.
 *
 * Sem dependências do Minecraft (o dia do jogo vem de quem chama), para poder ser testada isolada.
 */
public final class MobMemory {
	private MobMemory() {}

	public static final int MAX_PER_PAIR = 10;
	/** No máximo 3 resumos de conversa por mob/jogador (os mais novos ficam). */
	private static final int MAX_SUMMARIES = 3;

	public record Fact(String text, long day, int times) {}

	private static final Map<UUID, Map<UUID, List<Fact>>> FACTS = new ConcurrentHashMap<>();

	public static void add(UUID mob, UUID player, String text, long day) {
		if (mob == null || player == null || text == null || text.isBlank()) return;
		String t = text.strip();
		List<Fact> list = FACTS.computeIfAbsent(mob, k -> new ConcurrentHashMap<>())
				.computeIfAbsent(player, k -> new ArrayList<>());
		synchronized (list) {
			int times = 1;
			for (int i = 0; i < list.size(); i++) {
				if (list.get(i).text().equalsIgnoreCase(t)) {
					times += list.get(i).times();
					list.remove(i);
					break;
				}
			}
			list.add(new Fact(t, day, times));
			if (t.startsWith("Conversamos: ")) {
				int summaries = 0;
				for (Fact f : list) if (f.text().startsWith("Conversamos: ")) summaries++;
				for (int i = 0; i < list.size() && summaries > MAX_SUMMARIES; i++) {
					if (list.get(i).text().startsWith("Conversamos: ")) { list.remove(i); i--; summaries--; }
				}
			}
			while (list.size() > MAX_PER_PAIR) list.remove(0);
		}
	}

	public static List<Fact> get(UUID mob, UUID player) {
		Map<UUID, List<Fact>> m = FACTS.get(mob);
		if (m == null) return List.of();
		List<Fact> list = m.get(player);
		if (list == null) return List.of();
		synchronized (list) {
			return List.copyOf(list);
		}
	}

	/** Linhas para o prompt: "- (ontem) Me atacou (2x)". Vazio se não há lembranças. */
	public static String describe(UUID mob, UUID player, long today) {
		List<Fact> facts = get(mob, player);
		if (facts.isEmpty()) return "";
		StringBuilder sb = new StringBuilder();
		for (Fact f : facts) {
			sb.append("- (").append(when(today - f.day())).append(") ").append(f.text());
			if (f.times() > 1) sb.append(" (").append(f.times()).append("x)");
			sb.append('\n');
		}
		return sb.toString();
	}

	static String when(long daysAgo) {
		if (daysAgo <= 0) return "hoje";
		if (daysAgo == 1) return "ontem";
		return "há " + daysAgo + " dias";
	}

	// ---------- nome e promessas ----------

	public static final String NAME_PREFIX = "O nome dele é ";

	/** Nome que o jogador disse a este mob (a lembrança mais recente), ou null. */
	public static String knownName(UUID mob, UUID player) {
		List<Fact> facts = get(mob, player);
		for (int i = facts.size() - 1; i >= 0; i--) {
			String t = facts.get(i).text();
			if (t.startsWith(NAME_PREFIX)) return t.substring(NAME_PREFIX.length()).trim();
		}
		return null;
	}

	/** Promessa em aberto: o jogador disse que traria este item (id) a este mob. Não é salva no disco. */
	private static final Map<String, String> PROMISES = new ConcurrentHashMap<>();

	public static void promise(UUID mob, UUID player, String itemId) {
		PROMISES.put(mob + ":" + player, itemId);
	}

	/** Se havia promessa deste item, remove e retorna true (o jogador cumpriu). */
	public static boolean fulfill(UUID mob, UUID player, String itemId) {
		return PROMISES.remove(mob + ":" + player, itemId);
	}

	/** Esquece tudo sobre um mob (ex.: ele morreu). */
	public static void forget(UUID mob) {
		FACTS.remove(mob);
	}

	public static void clear() {
		FACTS.clear();
	}

	// ---------- persistência (dentro de mobmind.json, chave "memories") ----------

	public static JsonObject toJson() {
		JsonObject root = new JsonObject();
		FACTS.forEach((mob, byPlayer) -> {
			JsonObject inner = new JsonObject();
			byPlayer.forEach((player, list) -> {
				JsonArray arr = new JsonArray();
				synchronized (list) {
					for (Fact f : list) {
						JsonObject o = new JsonObject();
						o.addProperty("t", f.text());
						o.addProperty("d", f.day());
						if (f.times() > 1) o.addProperty("n", f.times());
						arr.add(o);
					}
				}
				if (!arr.isEmpty()) inner.add(player.toString(), arr);
			});
			if (!inner.isEmpty()) root.add(mob.toString(), inner);
		});
		return root;
	}

	public static void fromJson(JsonElement el) {
		if (el == null || !el.isJsonObject()) return;
		for (Map.Entry<String, JsonElement> me : el.getAsJsonObject().entrySet()) {
			try {
				UUID mob = UUID.fromString(me.getKey());
				if (!me.getValue().isJsonObject()) continue;
				for (Map.Entry<String, JsonElement> pe : me.getValue().getAsJsonObject().entrySet()) {
					try {
						UUID player = UUID.fromString(pe.getKey());
						List<Fact> list = new ArrayList<>();
						for (JsonElement fe : pe.getValue().getAsJsonArray()) {
							JsonObject o = fe.getAsJsonObject();
							list.add(new Fact(o.get("t").getAsString(), o.get("d").getAsLong(),
									o.has("n") ? o.get("n").getAsInt() : 1));
						}
						while (list.size() > MAX_PER_PAIR) list.remove(0);
						FACTS.computeIfAbsent(mob, k -> new ConcurrentHashMap<>()).put(player, list);
					} catch (Exception ignored) {}
				}
			} catch (IllegalArgumentException ignored) {}
		}
	}
}
