package com.mobmind.ai;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Fork pt-BR: entende propostas de troca escritas/faladas em português.
 *
 * Modelos pequenos (1B–3B) confundem os campos "bargain" e "barter" do JSON. Em vez de depender
 * deles para os itens, o código lê a frase do jogador ("troco um diamante meu por 15 ferros seus"),
 * e a IA só decide se aceita. Classe sem dependências do Minecraft (testável isoladamente):
 * devolve IDs de registro ("minecraft:diamond").
 */
public final class PtTrade {
	private PtTrade() {}

	public record Item(String id, int count) {}

	/** gives = o que o jogador entrega; takes = o que o mob devolve */
	public record Proposal(List<Item> gives, List<Item> takes) {
		/** Inverte quem dá e quem recebe (frase ambígua: "30 pães por um diamante") */
		public Proposal swapped() {
			return new Proposal(takes, gives);
		}
	}

	// ---------- nomes de itens em português → ID ----------

	private static final Map<String, String> ALIASES = new LinkedHashMap<>();

	private static void a(String id, String... names) {
		for (String n : names) ALIASES.put(norm(n), "minecraft:" + id);
	}

	static {
		a("diamond", "diamante");
		a("emerald", "esmeralda");
		a("iron_ingot", "ferro", "barra de ferro", "lingote de ferro");
		a("gold_ingot", "ouro", "barra de ouro", "lingote de ouro");
		a("gold_nugget", "pepita de ouro");
		a("iron_nugget", "pepita de ferro");
		a("copper_ingot", "cobre", "barra de cobre", "lingote de cobre");
		a("netherite_ingot", "netherita", "barra de netherita", "lingote de netherita");
		a("coal", "carvao");
		a("charcoal", "carvao vegetal");
		a("redstone", "redstone", "po de redstone");
		a("lapis_lazuli", "lapis", "lapis lazuli", "lapis-lazuli");
		a("quartz", "quartzo");
		a("amethyst_shard", "ametista");
		a("bread", "pao", "paes");
		a("apple", "maca");
		a("golden_apple", "maca dourada", "maca de ouro");
		a("carrot", "cenoura");
		a("golden_carrot", "cenoura dourada");
		a("potato", "batata");
		a("baked_potato", "batata assada");
		a("wheat", "trigo");
		a("wheat_seeds", "semente", "semente de trigo");
		a("beetroot", "beterraba");
		a("melon_slice", "melancia", "fatia de melancia");
		a("pumpkin", "abobora");
		a("cake", "bolo");
		a("cookie", "biscoito", "cookie");
		a("cod", "peixe", "bacalhau");
		a("salmon", "salmao");
		a("beef", "carne", "carne crua");
		a("cooked_beef", "bife", "carne assada", "carne cozida");
		a("chicken", "frango", "frango cru");
		a("cooked_chicken", "frango assado");
		a("porkchop", "carne de porco", "costeleta");
		a("cooked_porkchop", "costeleta assada", "carne de porco assada");
		a("mutton", "carneiro");
		a("rotten_flesh", "carne podre");
		a("bone", "osso");
		a("bone_meal", "farinha de osso");
		a("arrow", "flecha");
		a("gunpowder", "polvora");
		a("ender_pearl", "perola", "perola do ender", "perola de ender");
		a("ender_eye", "olho do ender", "olho de ender");
		a("string", "fio", "linha de aranha");
		a("spider_eye", "olho de aranha");
		a("leather", "couro");
		// "pena" sozinho conflita com "vale a pena"
		a("feather", "pena de galinha");
		// "la" sozinho conflita com "lá" (advérbio, sem acento depois da normalização)
		a("white_wool", "la branca", "bloco de la", "novelo de la");
		a("book", "livro");
		a("paper", "papel");
		a("sugar_cane", "cana", "cana de acucar");
		a("sugar", "acucar");
		a("egg", "ovo");
		a("milk_bucket", "leite", "balde de leite");
		a("bucket", "balde");
		a("water_bucket", "balde de agua");
		a("oak_log", "madeira", "tronco");
		a("oak_planks", "tabua");
		a("stick", "graveto", "vareta");
		a("cobblestone", "pedra", "pedregulho");
		a("sand", "areia");
		a("glass", "vidro");
		a("torch", "tocha");
		a("slime_ball", "slime", "bola de slime", "gosma");
		a("blaze_rod", "vara de blaze", "bastao de blaze");
		a("blaze_powder", "po de blaze");
		a("ghast_tear", "lagrima de ghast");
		a("honey_bottle", "mel", "garrafa de mel");
		a("glass_bottle", "garrafa", "frasco");
		a("experience_bottle", "frasco de experiencia", "garrafa de experiencia");
		a("saddle", "sela");
		a("name_tag", "etiqueta", "etiqueta de nome");
		a("totem_of_undying", "totem", "totem da imortalidade");
		a("shield", "escudo");
		a("bow", "arco");
		a("crossbow", "besta");
		a("iron_sword", "espada de ferro");
		a("diamond_sword", "espada de diamante");
		a("stone_sword", "espada de pedra");
		a("iron_pickaxe", "picareta de ferro");
		a("diamond_pickaxe", "picareta de diamante");
		a("iron_axe", "machado de ferro");
		a("diamond_axe", "machado de diamante");
		a("iron_shovel", "pa de ferro");
		a("iron_helmet", "capacete de ferro");
		a("iron_chestplate", "peitoral de ferro");
		a("iron_leggings", "calca de ferro", "calcas de ferro");
		a("iron_boots", "bota de ferro", "botas de ferro");
		a("diamond_helmet", "capacete de diamante");
		a("diamond_chestplate", "peitoral de diamante");
		a("fishing_rod", "vara de pescar");
		a("flint", "pederneira", "silex");
		a("flint_and_steel", "isqueiro");
		a("clay_ball", "argila");
		a("brick", "tijolo");
		a("snowball", "bola de neve");
		a("ink_sac", "bolsa de tinta");
		a("nether_wart", "fungo do nether", "verruga do nether");

		// --- Camada 1: nomes em inglês de todos os itens acima ---
		// O reconhecimento detecta o idioma sozinho e às vezes escreve a palavra em inglês.
		for (String id : new java.util.LinkedHashSet<>(ALIASES.values())) {
			String en = id.replace("minecraft:", "").replace('_', ' ');
			ALIASES.putIfAbsent(norm(en), id);
		}
		en("iron_ingot", "iron");
		en("gold_ingot", "gold");
		en("copper_ingot", "copper");
		en("netherite_ingot", "netherite");
		en("ender_pearl", "pearl");
		en("cooked_beef", "steak");
		en("white_wool", "wool");
		en("lapis_lazuli", "lapis");
		en("melon_slice", "melon");

		// --- Camada 3: erros de transcrição conhecidos que não se parecem com a palavra ---
		// (a camada 2, tolerância a erros pequenos, está em findItems)
		misheard("bread", "punch", "punches", "pains");
	}

	private static void en(String id, String... names) {
		for (String n : names) ALIASES.putIfAbsent(norm(n), "minecraft:" + id);
	}

	/** Erros de reconhecimento observados em testes reais (ex.: "pães" → "punches") */
	private static void misheard(String id, String... heard) {
		for (String n : heard) ALIASES.putIfAbsent(norm(n), "minecraft:" + id);
	}

	/** minúsculas, sem acentos, espaços simples */
	static String norm(String s) {
		String n = Normalizer.normalize(s.toLowerCase(Locale.ROOT), Normalizer.Form.NFD)
				.replaceAll("\\p{M}", "");
		return n.replaceAll("[^a-z0-9 \\-]", " ").replaceAll("\\s+", " ").trim();
	}

	// ---------- quantidades ----------

	private static final Map<String, Integer> NUMBERS = Map.ofEntries(
			Map.entry("um", 1), Map.entry("uma", 1), Map.entry("dois", 2), Map.entry("duas", 2),
			Map.entry("tres", 3), Map.entry("quatro", 4), Map.entry("cinco", 5), Map.entry("seis", 6),
			Map.entry("sete", 7), Map.entry("oito", 8), Map.entry("nove", 9), Map.entry("dez", 10),
			Map.entry("onze", 11), Map.entry("doze", 12), Map.entry("treze", 13), Map.entry("catorze", 14),
			Map.entry("quatorze", 14), Map.entry("quinze", 15), Map.entry("dezesseis", 16),
			Map.entry("dezessete", 17), Map.entry("dezoito", 18), Map.entry("dezenove", 19),
			Map.entry("vinte", 20), Map.entry("trinta", 30), Map.entry("quarenta", 40),
			Map.entry("cinquenta", 50), Map.entry("sessenta", 60), Map.entry("meia", 6),
			Map.entry("duzia", 12), Map.entry("pack", 64), Map.entry("status", 64), Map.entry("pacote", 64));

	/** Palavras que podem ficar entre o número e o item ("15 barras de ferro", "um pack de pão") */
	private static final Pattern FILLER = Pattern.compile("^(de|do|da|dos|das|e|meu|meus|minha|minhas|seu|seus|sua|suas|teu|teus|tua|tuas)$");

	// ---------- frase → proposta ----------

	/** "te dou X e você me dá (em troca) Y": esquerda = jogador dá, direita = jogador recebe */
	private static final Pattern SPLIT_GIVE_GET = Pattern.compile("\\s(?:(?:e|se)\\s(?:voce\\s|vc\\s|tu\\s)?|(?:voce|vc|tu)\\s)me\\s(?:da|de|der|dar|daria|manda|mandar|passa|passar|devolve)\\s(?:em troca\\s(?:de\\s|do\\s|da\\s|dos\\s|das\\s)?)?");
	private static final Pattern SPLIT = Pattern.compile("\\s(?:por|pelo|pela|pelos|pelas|em troca de|em troca do|em troca da|em troca dos|em troca das|em troca)\\s");
	private static final Pattern PLAYER_OWN = Pattern.compile("\\b(meu|meus|minha|minhas)\\b");
	private static final Pattern MOB_OWN = Pattern.compile("\\b(seu|seus|sua|suas|teu|teus|tua|tuas)\\b");
	/** Na parte da esquerda, indica que é o jogador quem RECEBE ("me dá 15 ferros por um diamante") */
	/** Na parte da esquerda, indica que é o jogador quem DÁ ("quero te dar um diamante", "te dou") */
	private static final Pattern GIVES = Pattern.compile("\\b(te dou|te dar|te dei|dou|dar|darei|daria|ofereco|te passo|troco|trocar|trocaria|tenho)\\b");
	private static final Pattern WANTS = Pattern.compile("\\b(me da|me de|me dar|me dá|me vende|me venda|me vender|quero|queria|preciso|compro|comprar|consigo)\\b");

	/**
	 * Lê uma proposta de troca. Retorna null se a frase não tiver "X por Y" com itens reconhecidos dos dois lados.
	 */
	public static Proposal parse(String text) {
		if (text == null || text.isBlank()) return null;
		// Só a frase que contém a proposta (ignora "to tentando trocar esses diamantes." antes dela)
		String t = null;
		Matcher m = null;
		boolean giveGet = false;
		String[] sentences = text.split("[.!?;\n]+");
		for (int i = sentences.length - 1; i >= 0 && t == null; i--) {
			String cand = " " + norm(sentences[i]) + " ";
			Matcher gm = SPLIT_GIVE_GET.matcher(cand);
			// "você me dá 10 pães por..." no começo da frase não é "te dou X e você me dá Y": sem item à esquerda, ignora
			if (gm.find() && !findItems(cand.substring(0, gm.start())).isEmpty()) {
				t = cand;
				m = gm;
				giveGet = true;
				break;
			}
			Matcher cm = SPLIT.matcher(cand);
			if (cm.find()) {
				t = cand;
				m = cm;
			}
		}
		if (t == null) return null;
		String left = t.substring(0, m.start());
		String right = t.substring(m.end());
		List<Item> leftItems = findItems(left);
		List<Item> rightItems = findItems(right);
		if (leftItems.isEmpty() || rightItems.isEmpty()) return null;

		boolean leftIsPlayerGives = true;
		if (!giveGet) {
			boolean leftMine = PLAYER_OWN.matcher(left).find();
			boolean leftYours = MOB_OWN.matcher(left).find();
			boolean rightMine = PLAYER_OWN.matcher(right).find();
			boolean rightYours = MOB_OWN.matcher(right).find();
			if (leftYours && !leftMine) leftIsPlayerGives = false;
			else if (rightMine && !rightYours) leftIsPlayerGives = false;
			else if (!leftMine && !GIVES.matcher(left).find() && WANTS.matcher(left).find()) leftIsPlayerGives = false;
		}

		Proposal prop = leftIsPlayerGives ? new Proposal(leftItems, rightItems) : new Proposal(rightItems, leftItems);
		// Sanidade: o mesmo item dos dois lados é quase sempre transcrição errada ("diamante por ... diamante")
		for (Item g : prop.gives()) {
			for (Item k : prop.takes()) {
				if (g.id().equals(k.id())) return null;
			}
		}
		if (prop.gives().size() > 4 || prop.takes().size() > 4) return null;
		return prop;
	}

	// ---------- fala do mob → presente ----------

	/** O mob entregando algo agora: "toma", "aqui está", "pode ficar", "um presente pra você". */
	private static final Pattern OFFER = Pattern.compile(
			"\\b(toma|tome|toma ai|aqui esta|aqui estao|aqui tem|aqui vai|pode ficar|fica com|fique com|te dou|te dei|vou te dar|"
					+ "te trouxe|de presente|um presente|presentinho|leva isso|leva esse|leva essa|pega isso|pega esse|pega essa|pegue)\\b");
	/** Condição ou recusa na mesma frase: não é entrega ("te dou se você...", "não vou te dar"). */
	private static final Pattern NOT_NOW = Pattern.compile("\\b(se|nao|nunca|jamais|quando|depois|talvez|primeiro)\\b");

	/**
	 * Item que o mob diz estar entregando na própria fala, ou null.
	 * Ex.: "Toma, dois pães quentinhos pra você!" → 2 bread. "Pode ficar com essa maçã" → 1 apple.
	 * Frases condicionais ou negativas não contam.
	 */
	public static Item offeredItem(String say) {
		if (say == null || say.isBlank()) return null;
		for (String sentence : say.split("[.!?;\n]+")) {
			String n = " " + norm(sentence) + " ";
			if (!OFFER.matcher(n).find() || NOT_NOW.matcher(n).find()) continue;
			List<Item> items = findItems(sentence);
			if (!items.isEmpty()) return items.get(0);
		}
		return null;
	}

	/** O mob disse que está dando algo, mesmo sem dizer o quê ("toma, um presente pra você")? */
	public static boolean offersSomething(String say) {
		if (say == null || say.isBlank()) return false;
		for (String sentence : say.split("[.!?;\n]+")) {
			String n = " " + norm(sentence) + " ";
			if (OFFER.matcher(n).find() && !NOT_NOW.matcher(n).find()) return true;
		}
		return false;
	}

	/** Texto curto da proposta para a IA: "ele te dá 1 diamond; você daria 30 bread" */
	public static String describe(Proposal p) {
		return "ele te dá " + list(p.gives()) + "; você daria " + list(p.takes());
	}

	private static String list(List<Item> items) {
		StringBuilder sb = new StringBuilder();
		for (int i = 0; i < items.size(); i++) {
			if (i > 0) sb.append(" + ");
			Item it = items.get(i);
			sb.append(it.count()).append(' ').append(it.id().replace("minecraft:", "").replace('_', ' '));
		}
		return sb.toString();
	}

	/** Itens de um trecho, cada um com a quantidade escrita logo antes (padrão 1). */
	static List<Item> findItems(String part) {
		String p = " " + undiminish(norm(part)) + " ";
		List<String> keys = new ArrayList<>(ALIASES.keySet());
		keys.sort(Comparator.comparingInt(String::length).reversed()); // "maca dourada" antes de "maca"
		boolean[] used = new boolean[p.length()];
		record Hit(int pos, String id, int count) {}
		List<Hit> hits = new ArrayList<>();
		for (String key : keys) {
			// plural: "ferros", "diamantes", "barras de ferro", "macas douradas"
			String[] words = key.split(" ");
			StringBuilder rx = new StringBuilder("(?<=\\s)");
			for (int i = 0; i < words.length; i++) {
				if (i > 0) rx.append(' ');
				String w = words[i];
				if (w.endsWith("ao") && w.length() > 2) {
					// carvao/carvoes, pao/paes, botao/botoes
					rx.append(Pattern.quote(w.substring(0, w.length() - 2))).append("(?:ao|aos|oes|aes)");
				} else {
					rx.append(Pattern.quote(w)).append("(?:s|es)?");
				}
			}
			rx.append("(?=\\s)");
			Matcher mm = Pattern.compile(rx.toString()).matcher(p);
			while (mm.find()) {
				boolean free = true;
				for (int i = mm.start(); i < mm.end(); i++) if (used[i]) { free = false; break; }
				if (!free) continue;
				for (int i = mm.start(); i < mm.end(); i++) used[i] = true;
				hits.add(new Hit(mm.start(), ALIASES.get(key), countBefore(p, mm.start())));
			}
		}
		// --- Camada 2: tolerância a erros pequenos de transcrição ("diamantis", "esmeraudas") ---
		// Só para palavras de 4+ letras que vêm logo depois de uma quantidade ("3 esmeraudas"),
		// e nunca para palavras comuns do português.
		Matcher wm = Pattern.compile("(?<=\\s)[a-z]{4,}(?=\\s)").matcher(p);
		while (wm.find()) {
			boolean free = true;
			for (int i = wm.start(); i < wm.end(); i++) if (used[i]) { free = false; break; }
			if (!free) continue;
			String w = wm.group();
			if (COMMON_WORDS.contains(w) || !hasQuantityBefore(p, wm.start())) continue;
			String id = fuzzyItem(w);
			if (id == null) continue;
			for (int i = wm.start(); i < wm.end(); i++) used[i] = true;
			hits.add(new Hit(wm.start(), id, countBefore(p, wm.start())));
		}
		hits.sort(Comparator.comparingInt(Hit::pos));
		List<Item> out = new ArrayList<>();
		for (Hit h : hits) out.add(new Item(h.id(), Math.max(1, Math.min(64 * 9, h.count())))); // até 9 packs
		return out;
	}

	/** Diminutivos → palavra normal, só para achar itens: "paezinhos" → "paes", "ossinho" → "osso", "macazinha" → "maca". */
	static String undiminish(String t) {
		t = t.replaceAll("\\b([a-z]{2,}?)zinh([oa])s\\b", "$1s");
		t = t.replaceAll("\\b([a-z]{2,}?)zinh[oa]\\b", "$1");
		t = t.replaceAll("\\b([a-z]{3,}?)inh([oa])(s?)\\b", "$1$2$3");
		return t;
	}

	// ---------- pedido de presente do jogador ----------

	/** Jogador pedindo algo de graça: "me dá 5 pães", "pode me dar um pão?", "queria uma maçã". */
	private static final Pattern REQUEST = Pattern.compile(
			"\\b(me da|me de|me dar|me daria|me dava|me arruma|me arranja|me empresta|me passa|me manda|me ve|me presenteia|"
					+ "pode me dar|tem como me dar|consegue me dar|quero|queria|preciso de|precisava de|preciso|precisava)\\b");

	/** Jogador oferecendo algo de graça ao mob: "quero te dar", "te dou", "toma", "trouxe pra você". */
	private static final Pattern PLAYER_GIVES = Pattern.compile(
			"\\b(te dou|te dar|te dei|vou te dar|quero te dar|queria te dar|posso te dar|te trouxe|trouxe pra voce|"
					+ "trouxe para voce|toma|tome|pode ficar|fica com|fique com|e pra voce|pra te agradecer|de presente pra voce|te presentear|te oferecer)\\b");

	/**
	 * Item que o jogador quer DAR ao mob de presente (sem pedir nada em troca), ou null.
	 * Ex.: "quero te dar umas esmeraldas" → emerald. Trocas ("X por Y") não contam.
	 */
	public static Item playerOffers(String text) {
		if (text == null || text.isBlank() || parse(text) != null) return null;
		for (String sentence : text.split("[.!?;\n]+")) {
			String n = " " + norm(sentence) + " ";
			Matcher m = PLAYER_GIVES.matcher(n);
			if (!m.find()) continue;
			List<Item> items = findItems(n);
			if (!items.isEmpty()) return items.get(0);
		}
		return null;
	}

	/**
	 * Item que o jogador está pedindo de presente (sem dar nada em troca), ou null.
	 * Se a frase é uma troca ("X por Y"), não é pedido de presente: quem cuida é parse().
	 */
	public static Item askedGift(String text) {
		if (text == null || text.isBlank() || parse(text) != null) return null;
		String[] sentences = text.split("[.!?;\n]+");
		for (int i = sentences.length - 1; i >= 0; i--) {
			String n = " " + norm(sentences[i]) + " ";
			if (PLAYER_GIVES.matcher(n).find()) continue; // "quero te dar" é oferta, não pedido
			Matcher m = REQUEST.matcher(n);
			if (!m.find()) continue;
			List<Item> items = findItems(n.substring(m.start()));
			if (!items.isEmpty()) return items.get(0);
		}
		return null;
	}

	// ---------- fatos que o jogador conta: nome e promessas ----------

	private static final Pattern NAME = Pattern.compile(
			"(?iu)\\b(?:meu nome [ée]|me chamo|pode me chamar de|me chama de|meu apelido [ée])\\s+([A-Za-zÀ-ÿ]{2,20})");
	private static final java.util.Set<String> NOT_NAMES = java.util.Set.of(
			"de", "do", "da", "o", "a", "um", "uma", "que", "nao", "não", "isso", "esse", "voce", "você", "seu", "teu");

	/** Nome que o jogador disse ter ("meu nome é Lucas", "pode me chamar de Lu"), ou null. */
	public static String statedName(String text) {
		if (text == null) return null;
		Matcher m = NAME.matcher(text);
		if (!m.find()) return null;
		String n = m.group(1);
		if (NOT_NAMES.contains(n.toLowerCase(java.util.Locale.ROOT))) return null;
		return Character.toUpperCase(n.charAt(0)) + n.substring(1);
	}

	private static final Pattern PROMISE = Pattern.compile(
			"\\b(vou te trazer|vou te dar|te trago|eu trago|vou trazer|prometo|depois te dou|amanha te dou|vou arrumar|vou conseguir)\\b");

	/** Item que o jogador promete trazer/dar depois ("vou te trazer 10 trigos"), ou null. */
	public static Item promisedItem(String text) {
		if (text == null || text.isBlank() || parse(text) != null) return null;
		for (String sentence : text.split("[.!?;\n]+")) {
			String n = " " + norm(sentence) + " ";
			Matcher m = PROMISE.matcher(n);
			if (!m.find()) continue;
			List<Item> items = findItems(n.substring(m.start()));
			if (!items.isEmpty()) return items.get(0);
		}
		return null;
	}

	/** Palavras comuns que nunca devem ser lidas como item, mesmo parecidas ("seja" ~ "sela") */
	private static final java.util.Set<String> COMMON_WORDS = java.util.Set.of(
			"seja", "pode", "para", "pela", "pelo", "mais", "cara", "casa", "vida", "dele", "dela", "isso", "esse",
			"essa", "isto", "tudo", "nada", "onde", "quer", "quero", "sera", "mesmo", "como", "voce", "agora", "entao",
			"aqui", "porque", "tipo", "coisa", "coisas", "comida", "troca", "trocar", "troco", "fome", "amigo", "amiga",
			"vezes", "dias", "horas", "anos", "blocos", "bloco", "itens", "item", "unidades", "unidade", "pacotes",
			"vale", "valem", "custa", "custam", "preco", "barras", "lingotes", "pedacos", "fatias", "baldes");

	/** Há uma quantidade (número ou "um", "dez"...) logo antes da posição? */
	private static boolean hasQuantityBefore(String p, int pos) {
		String[] before = p.substring(0, pos).trim().split(" ");
		int i = before.length - 1;
		while (i >= 0 && FILLER.matcher(before[i]).matches()) i--;
		return i >= 0 && (before[i].matches("\\d{1,3}") || NUMBERS.containsKey(before[i]) || UNITS.containsKey(before[i]));
	}

	/** Item de nome de uma palavra mais parecido (distância de edição 1, ou 2 para palavras de 7+ letras) */
	static String fuzzyItem(String w) {
		int maxDist = w.length() >= 7 ? 2 : 1;
		String best = null;
		int bestDist = Integer.MAX_VALUE;
		boolean tie = false;
		for (Map.Entry<String, String> e : ALIASES.entrySet()) {
			String key = e.getKey();
			if (key.contains(" ") || key.length() < 4) continue;
			for (String form : new String[]{key, key + "s", key + "es"}) {
				int d = distance(w, form);
				if (d <= maxDist && d < bestDist) {
					bestDist = d;
					best = e.getValue();
					tie = false;
				} else if (d <= maxDist && d == bestDist && !e.getValue().equals(best)) {
					tie = true;
				}
			}
		}
		return tie ? null : best; // empate entre itens diferentes = ambíguo, não arrisca
	}

	/** Distância de edição (Damerau-Levenshtein restrita) */
	static int distance(String a, String b) {
		if (Math.abs(a.length() - b.length()) > 2) return 99;
		int[][] d = new int[a.length() + 1][b.length() + 1];
		for (int i = 0; i <= a.length(); i++) d[i][0] = i;
		for (int j = 0; j <= b.length(); j++) d[0][j] = j;
		for (int i = 1; i <= a.length(); i++) {
			for (int j = 1; j <= b.length(); j++) {
				int cost = a.charAt(i - 1) == b.charAt(j - 1) ? 0 : 1;
				d[i][j] = Math.min(Math.min(d[i - 1][j] + 1, d[i][j - 1] + 1), d[i - 1][j - 1] + cost);
				if (i > 1 && j > 1 && a.charAt(i - 1) == b.charAt(j - 2) && a.charAt(i - 2) == b.charAt(j - 1)) {
					d[i][j] = Math.min(d[i][j], d[i - 2][j - 2] + 1);
				}
			}
		}
		return d[a.length()][b.length()];
	}

	/** Número logo antes do item, pulando "de", "meu", "seus"... ("15 barras de ferro", "uma duzia de ovos") */
	/** Unidades que multiplicam o número antes: "2 packs" = 128, "meia dúzia" = 6, "3 stacks" = 192. */
	private static final Map<String, Integer> UNITS = Map.ofEntries(
			Map.entry("duzia", 12), Map.entry("duzias", 12), Map.entry("pack", 64), Map.entry("packs", 64),
			Map.entry("pacote", 64), Map.entry("pacotes", 64), Map.entry("status", 64), Map.entry("stack", 64),
			Map.entry("stacks", 64), Map.entry("estaque", 64), Map.entry("estaques", 64));

	private static int countBefore(String p, int pos) {
		String[] before = p.substring(0, pos).trim().split(" ");
		int i = before.length - 1;
		while (i >= 0 && FILLER.matcher(before[i]).matches()) i--;
		if (i < 0) return 1;
		String w = before[i];
		Integer unit = UNITS.get(w);
		if (unit != null) {
			// número antes da unidade: "2 packs", "duas duzias", "meia duzia", "um pack"
			if (i > 0) {
				String q = before[i - 1];
				if (q.equals("meia") || q.equals("meio")) return unit / 2;
				int k = numberWord(before, i - 1);
				if (k > 0) return Math.min(k * unit, 64 * 9);
			}
			return unit;
		}
		int k = numberWord(before, i);
		return k > 0 ? k : 1;
	}

	/** Número escrito em before[i]: dígitos, "cinco", ou composto "vinte e cinco". 0 se não for número. */
	private static int numberWord(String[] before, int i) {
		String w = before[i];
		if (w.matches("\\d{1,3}")) return Integer.parseInt(w);
		Integer n = NUMBERS.get(w);
		if (n == null || UNITS.containsKey(w)) return 0;
		// "vinte e cinco": unidade depois de "e" e dezena antes
		if (n < 10 && i >= 2 && before[i - 1].equals("e")) {
			Integer tens = NUMBERS.get(before[i - 2]);
			if (tens != null && tens >= 20 && tens % 10 == 0) return tens + n;
		}
		return n;
	}

	// ---------- a resposta do mob aceita? ----------

	private static final Pattern ACCEPT = Pattern.compile("\\b(pode ser|fechado|combinado|aceito|topo|feito|negocio fechado|ta bom|esta bom|tudo bem|beleza|claro|com certeza|sim|ok|certo|vamos|bora|trato feito|eu troco|troco sim|manda)\\b");
	/** Recusa de verdade ("não me engane" não é recusa) */
	private static final Pattern REFUSE = Pattern.compile("(^\\s*nao\\b|\\b(nem pensar|jamais|nunca|recuso|sem chance|de jeito nenhum|nada feito|esquece|nao (quero|aceito|troco|posso|vou|da|rola|faco|tenho interesse)))");
	/** Aceite explícito, que vale mesmo com "mas" ("fechado, mas não me engane") */
	private static final Pattern FIRM_ACCEPT = Pattern.compile("\\b(fechado|combinado|negocio fechado|trato feito|aceito)\\b");
	/** Começo de uma possível contraproposta */
	private static final Pattern COUNTER = Pattern.compile("\\b(mas|porem|so que|em vez|ao inves|contudo|entretanto|todavia|prefiro|que tal)\\b");

	/** O jogador pediu desconto num item à venda? Só então uma "pechincha" (bargain) é aplicada. */
	private static final Pattern DISCOUNT = Pattern.compile("\\b(desconto|descontinho|mais barato|mais barata|barateia|baratear|abaixa|abaixar|baixa o preco|baixar o preco|pechinch\\w*|menos esmeralda\\w*|preco menor|faz por menos|faz mais barato)\\b");

	public static boolean asksDiscount(String text) {
		return text != null && DISCOUNT.matcher(" " + norm(text) + " ").find();
	}

	/**
	 * A resposta do mob aceita a troca?
	 * - recusa de verdade → não; aceite firme ("fechado", "combinado") → sim;
	 * - "mas"/"que tal" seguido de outra oferta (número ou item) → contraproposta → não;
	 * - senão: sim se a IA marcou a troca ou se a fala tem palavra de aceite.
	 * @param modelSaidYes a IA preencheu barter, ou bargain com agree=yes
	 */
	public static boolean accepted(String say, boolean modelSaidYes) {
		String s = " " + norm(say == null ? "" : say) + " ";
		if (REFUSE.matcher(s).find()) return false;
		if (FIRM_ACCEPT.matcher(s).find()) return true;
		Matcher c = COUNTER.matcher(s);
		while (c.find()) {
			String tail = s.substring(c.end());
			if (tail.matches(".*\\d.*") || !findItems(tail).isEmpty() || hasNumberWord(tail)) return false;
		}
		return modelSaidYes || ACCEPT.matcher(s).find();
	}

	private static boolean hasNumberWord(String t) {
		for (String w : t.trim().split(" ")) {
			if (NUMBERS.containsKey(w) && !w.equals("um") && !w.equals("uma")) return true;
		}
		return false;
	}
}
