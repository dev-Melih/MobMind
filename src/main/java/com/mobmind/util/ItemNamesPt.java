package com.mobmind.util;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Fork pt-BR: nomes de itens em português.
 *
 * O mod precisa dos nomes em inglês por dentro (trocas, JSON), e a IA às vezes copiava isso na fala
 * ("um emerald"). Aqui: (1) o nome em português de cada item, pela tradução do próprio jogo,
 * para mostrar à IA; (2) uma rede de segurança que troca nomes de item em inglês que escaparem na
 * fala pelo nome em português ("dois breads" → "dois pães").
 */
public final class ItemNamesPt {
	private ItemNamesPt() {}

	private static volatile Map<String, String> enToPt;

	/** Nome em português do item com este id ("minecraft:bread" → "Pão"). */
	public static String ptName(String id) {
		try {
			Item item = BuiltInRegistries.ITEM.getValue(Identifier.parse(id));
			if (item != null && item != Items.AIR) return new ItemStack(item).getHoverName().getString();
		} catch (Exception ignored) {}
		String p = id.contains(":") ? id.substring(id.indexOf(':') + 1) : id;
		return p.replace('_', ' ');
	}

	/** "Pão ×6" */
	public static String withCount(ItemStack stack) {
		return stack.getHoverName().getString() + " ×" + stack.getCount();
	}

	/** Troca nomes de item em inglês que aparecerem na fala pelo nome em português. */
	public static String localize(String say) {
		if (say == null || say.isEmpty()) return say;
		return localize(say, table());
	}

	private static Map<String, String> table() {
		Map<String, String> t = enToPt;
		if (t != null) return t;
		Map<String, String> m = new HashMap<>();
		try {
			for (Identifier key : BuiltInRegistries.ITEM.keySet()) {
				if (!"minecraft".equals(key.getNamespace())) continue;
				Item item = BuiltInRegistries.ITEM.getValue(key);
				if (item == null || item == Items.AIR) continue;
				String en = key.getPath().replace('_', ' ');
				String pt = new ItemStack(item).getHoverName().getString();
				if (pt.isBlank() || pt.equalsIgnoreCase(en)) continue;
				m.put(en, pt);
			}
			// formas curtas que a IA usa: "iron" = barra de ferro etc.
			for (String metal : new String[]{"iron", "gold", "copper", "netherite"}) {
				String pt = m.get(metal + " ingot");
				if (pt != null) m.putIfAbsent(metal, pt);
			}
		} catch (Exception ignored) {}
		enToPt = m;
		return m;
	}

	private static final Pattern WORD = Pattern.compile("\\p{L}+");

	/** Parte pura (testável sem o jogo): tabela inglês (minúsculo, com espaços) → português. */
	public static String localize(String say, Map<String, String> table) {
		if (table.isEmpty()) return say;
		List<int[]> words = new ArrayList<>();
		Matcher m = WORD.matcher(say);
		while (m.find()) words.add(new int[]{m.start(), m.end()});
		StringBuilder out = new StringBuilder();
		int last = 0;
		for (int i = 0; i < words.size(); i++) {
			boolean done = false;
			for (int n = Math.min(4, words.size() - i); n >= 1 && !done; n--) {
				// só junta palavras separadas por um espaço simples
				boolean contiguous = true;
				for (int k = i; k < i + n - 1; k++) {
					if (!say.substring(words.get(k)[1], words.get(k + 1)[0]).equals(" ")) { contiguous = false; break; }
				}
				if (!contiguous) continue;
				int start = words.get(i)[0], end = words.get(i + n - 1)[1];
				String phrase = say.substring(start, end);
				String key = phrase.toLowerCase(java.util.Locale.ROOT);
				String pt = table.get(key);
				boolean plural = false;
				if (pt == null && key.endsWith("es")) { pt = table.get(key.substring(0, key.length() - 2)); plural = pt != null; }
				if (pt == null && key.endsWith("s")) { pt = table.get(key.substring(0, key.length() - 1)); plural = pt != null; }
				if (pt == null) continue;
				if (plural) pt = pluralize(pt);
				pt = Character.isUpperCase(phrase.charAt(0))
						? Character.toUpperCase(pt.charAt(0)) + pt.substring(1)
						: Character.toLowerCase(pt.charAt(0)) + pt.substring(1);
				// concordância simples: "um esmeralda" → "uma esmeralda" (nome feminino terminado em -a)
				String before = say.substring(last, start);
				String head = pt.contains(" ") ? pt.substring(0, pt.indexOf(' ')) : pt;
				if (!plural && head.toLowerCase(java.util.Locale.ROOT).endsWith("a")) {
					before = before.replaceAll("(?i)\\b(u)m(\\s+)$", "$1ma$2");
				}
				out.append(before).append(pt);
				last = end;
				i += n - 1;
				done = true;
			}
		}
		out.append(say.substring(last));
		return out.toString();
	}

	/** Plural simples em português, na primeira palavra ("Barra de ferro" → "Barras de ferro"). */
	static String pluralize(String pt) {
		int sp = pt.indexOf(' ');
		String head = sp < 0 ? pt : pt.substring(0, sp);
		String tail = sp < 0 ? "" : pt.substring(sp);
		String h = head.toLowerCase(java.util.Locale.ROOT);
		String p;
		if (h.equals("pão")) p = head.substring(0, head.length() - 2) + "ães";
		else if (h.endsWith("ão")) p = head.substring(0, head.length() - 2) + "ões";
		else if (h.endsWith("l")) p = head.substring(0, head.length() - 1) + "is";
		else if (h.endsWith("m")) p = head.substring(0, head.length() - 1) + "ns";
		else if (h.endsWith("r") || h.endsWith("z")) p = head + "es";
		else if (h.endsWith("s") || h.endsWith("x")) p = head;
		else p = head + "s";
		return p + tail;
	}
}
