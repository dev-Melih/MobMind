package com.mobmind.util;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Fork pt-BR: descreve o mundo em português, em poucas linhas curtas, para o mob comentar a situação
 * ("está escurecendo", "tem zumbi perto", "você está ferido") em vez de responder no vácuo.
 *
 * Entra só na última mensagem do pedido (a parte que muda a cada fala), então não atrapalha o cache.
 * Fica em ~50–80 tokens. A parte de texto (fases do dia, nomes) é pura e testável sem o jogo.
 */
public final class WorldSensePt {
	private WorldSensePt() {}

	/** Raio (blocos) em volta do jogador para procurar monstros. */
	private static final double DANGER_RADIUS = 16.0;

	public static String describe(Mob mob, ServerPlayer player) {
		StringBuilder sb = new StringBuilder();
		Level level = mob.level();
		try {
			long clock = level.getOverworldClockTime();
			boolean overworld = level.dimension() == Level.OVERWORLD;
			sb.append("- ");
			if (overworld) {
				sb.append("Hora: ").append(timePhase(clock % 24000L)).append(", dia ").append(clock / 24000L + 1).append(". ");
				sb.append("Tempo: ").append(weather(level, mob.blockPosition())).append(". ");
			}
			sb.append("Lugar: ").append(place(level, mob)).append(".\n");
		} catch (Exception ignored) {}

		try {
			sb.append("- Estado do jogador: ").append(playerState(player)).append(".\n");
		} catch (Exception ignored) {}

		try {
			String danger = dangers(mob, player);
			if (!danger.isEmpty() && isNews(mob.getUUID(), danger)) {
				sb.append("- Monstros perto do jogador: ").append(danger).append(".\n");
			}
		} catch (Exception ignored) {}

		try {
			String self = selfState(mob);
			if (!self.isEmpty()) sb.append("- Você: ").append(self).append(".\n");
		} catch (Exception ignored) {}
		return sb.toString();
	}

	// ---------- novidade (evita o mob repetir o mesmo aviso a cada fala) ----------

	private record Seen(String what, long ms) {}
	private static final java.util.Map<java.util.UUID, Seen> LAST_DANGER = new java.util.concurrent.ConcurrentHashMap<>();
	/** Depois deste tempo o mesmo perigo pode ser lembrado de novo. */
	private static final long REPEAT_AFTER_MS = 90_000;

	/** O perigo é novidade para este mob (mudou, ou faz tempo que não falamos dele)? */
	private static boolean isNews(java.util.UUID mob, String what) {
		long now = System.currentTimeMillis();
		Seen last = LAST_DANGER.get(mob);
		if (last != null && last.what().equals(what) && now - last.ms() < REPEAT_AFTER_MS) return false;
		LAST_DANGER.put(mob, new Seen(what, now));
		return true;
	}

	// ---------- partes ----------

	private static String weather(Level level, BlockPos pos) {
		if (!level.isRaining()) return "limpo";
		boolean snow = false;
		try {
			snow = level.getBiome(pos).value().coldEnoughToSnow(pos, level.getSeaLevel());
		} catch (Exception ignored) {}
		if (level.isThundering()) return snow ? "nevasca com trovões" : "tempestade";
		return snow ? "nevando" : "chuva";
	}

	private static String place(Level level, Mob mob) {
		String dim;
		if (level.dimension() == Level.NETHER) dim = "Nether";
		else if (level.dimension() == Level.END) dim = "End";
		else dim = null;
		String biome = "";
		try {
			biome = level.getBiome(mob.blockPosition()).unwrapKey()
					.map(k -> biomeName(k.identifier().getPath())).orElse("");
		} catch (Exception ignored) {}
		StringBuilder sb = new StringBuilder(biome.isEmpty() ? "desconhecido" : biome);
		if (dim != null && !biome.toLowerCase().contains(dim.toLowerCase())) sb.append(" (").append(dim).append(')');
		try {
			BlockPos pos = mob.blockPosition();
			if (dim == null && !level.canSeeSky(pos) && pos.getY() < level.getSeaLevel() - 8) {
				sb.append(", no subterrâneo");
			}
		} catch (Exception ignored) {}
		return sb.toString();
	}

	private static String playerState(ServerPlayer player) {
		StringBuilder sb = new StringBuilder();
		float hp = player.getHealth(), max = Math.max(1f, player.getMaxHealth());
		sb.append("vida ").append(Math.round(hp)).append('/').append(Math.round(max));
		if (hp / max <= 0.4f) sb.append(" (ferido)");
		int food = player.getFoodData().getFoodLevel();
		if (food <= 6) sb.append(", com fome");
		sb.append(", ").append(armorLabel(player.getArmorValue()));
		ItemStack hand = player.getMainHandItem();
		if (!hand.isEmpty()) {
			sb.append(", na mão: ").append(hand.getHoverName().getString());
			if (hand.getCount() > 1) sb.append(" ×").append(hand.getCount());
		} else {
			sb.append(", mãos vazias");
		}
		if (player.isCreative()) sb.append(", modo criativo");
		return sb.toString();
	}

	private static String dangers(Mob self, ServerPlayer player) {
		List<Mob> list = player.level().getEntitiesOfClass(Mob.class,
				player.getBoundingBox().inflate(DANGER_RADIUS),
				m -> m != self && m.isAlive() && m instanceof Enemy);
		Map<String, Integer> counts = new LinkedHashMap<>();
		for (Mob m : list) {
			String path = EntityType.getKey(m.getType()).getPath();
			counts.merge(hostileName(path, m.getType().getDescription().getString()), 1, Integer::sum);
		}
		StringBuilder sb = new StringBuilder();
		int shown = 0;
		for (var e : counts.entrySet()) {
			if (shown++ >= 4) { sb.append(", outros"); break; }
			if (sb.length() > 0) sb.append(", ");
			sb.append(e.getKey()).append(" ×").append(e.getValue());
		}
		return sb.toString();
	}

	private static String selfState(Mob mob) {
		StringBuilder sb = new StringBuilder();
		if (mob.isOnFire()) add(sb, "pegando fogo");
		if (mob.isUnderWater()) add(sb, "debaixo d'água");
		else if (mob.isInWater()) add(sb, "na água");
		if (mob.getVehicle() != null) add(sb, "montado em " + mob.getVehicle().getType().getDescription().getString());
		if (mob.isBaby()) add(sb, "é filhote");
		return sb.toString();
	}

	private static void add(StringBuilder sb, String s) {
		if (sb.length() > 0) sb.append(", ");
		sb.append(s);
	}

	// ---------- texto puro (testável) ----------

	/** Fase do dia a partir do relógio (0–23999). Anoitecer avisa que monstros vão aparecer. */
	public static String timePhase(long t) {
		t = ((t % 24000) + 24000) % 24000;
		if (t < 1000) return "amanhecendo";
		if (t < 6000) return "manhã";
		if (t < 7000) return "meio-dia";
		if (t < 11000) return "tarde";
		if (t < 13000) return "fim de tarde, escurecendo (logo aparecem monstros)";
		if (t < 18000) return "noite (monstros andam por aí)";
		if (t < 19000) return "meia-noite (monstros andam por aí)";
		if (t < 23000) return "madrugada (monstros andam por aí)";
		return "amanhecendo";
	}

	public static String armorLabel(int armor) {
		if (armor <= 0) return "sem armadura";
		if (armor < 8) return "armadura leve";
		if (armor < 15) return "armadura média";
		return "bem armado";
	}

	private static final Map<String, String> BIOMES = Map.ofEntries(
			Map.entry("plains", "planícies"), Map.entry("sunflower_plains", "planícies de girassóis"),
			Map.entry("snowy_plains", "planícies nevadas"), Map.entry("ice_spikes", "picos de gelo"),
			Map.entry("forest", "floresta"), Map.entry("flower_forest", "floresta florida"),
			Map.entry("birch_forest", "floresta de bétulas"), Map.entry("old_growth_birch_forest", "floresta antiga de bétulas"),
			Map.entry("dark_forest", "floresta escura"), Map.entry("pale_garden", "jardim pálido"),
			Map.entry("taiga", "taiga"), Map.entry("snowy_taiga", "taiga nevada"),
			Map.entry("old_growth_pine_taiga", "taiga antiga de pinheiros"), Map.entry("old_growth_spruce_taiga", "taiga antiga de abetos"),
			Map.entry("jungle", "selva"), Map.entry("sparse_jungle", "selva esparsa"), Map.entry("bamboo_jungle", "selva de bambu"),
			Map.entry("desert", "deserto"), Map.entry("savanna", "savana"), Map.entry("savanna_plateau", "planalto de savana"),
			Map.entry("windswept_savanna", "savana varrida pelo vento"),
			Map.entry("badlands", "terras áridas"), Map.entry("eroded_badlands", "terras áridas erodidas"),
			Map.entry("wooded_badlands", "terras áridas com árvores"),
			Map.entry("swamp", "pântano"), Map.entry("mangrove_swamp", "manguezal"),
			Map.entry("beach", "praia"), Map.entry("snowy_beach", "praia nevada"), Map.entry("stony_shore", "costa rochosa"),
			Map.entry("river", "rio"), Map.entry("frozen_river", "rio congelado"),
			Map.entry("meadow", "prado"), Map.entry("cherry_grove", "bosque de cerejeiras"), Map.entry("grove", "bosque nevado"),
			Map.entry("snowy_slopes", "encostas nevadas"), Map.entry("jagged_peaks", "picos irregulares"),
			Map.entry("frozen_peaks", "picos congelados"), Map.entry("stony_peaks", "picos rochosos"),
			Map.entry("windswept_hills", "colinas varridas pelo vento"), Map.entry("windswept_forest", "floresta varrida pelo vento"),
			Map.entry("windswept_gravelly_hills", "colinas de cascalho"),
			Map.entry("mushroom_fields", "campos de cogumelos"),
			Map.entry("dripstone_caves", "cavernas de espeleotemas"), Map.entry("lush_caves", "cavernas exuberantes"),
			Map.entry("deep_dark", "escuro profundo"),
			Map.entry("nether_wastes", "ermos do Nether"), Map.entry("crimson_forest", "floresta carmesim (Nether)"),
			Map.entry("warped_forest", "floresta distorcida (Nether)"), Map.entry("soul_sand_valley", "vale de areia das almas (Nether)"),
			Map.entry("basalt_deltas", "deltas de basalto (Nether)"),
			Map.entry("the_end", "ilha principal do End"), Map.entry("end_highlands", "terras altas do End"),
			Map.entry("end_midlands", "terras médias do End"), Map.entry("small_end_islands", "ilhotas do End"),
			Map.entry("end_barrens", "terras estéreis do End"), Map.entry("the_void", "vazio"));

	public static String biomeName(String path) {
		String n = BIOMES.get(path);
		if (n != null) return n;
		if (path.contains("ocean")) {
			String base = "oceano";
			if (path.startsWith("deep_")) base += " profundo";
			if (path.contains("frozen")) base += " congelado";
			else if (path.contains("cold")) base += " frio";
			else if (path.contains("lukewarm")) base += " morno";
			else if (path.contains("warm")) base += " quente";
			return base;
		}
		return path.replace('_', ' ');
	}

	private static final Map<String, String> HOSTILES = Map.ofEntries(
			Map.entry("zombie", "zumbi"), Map.entry("husk", "zumbi do deserto"), Map.entry("drowned", "afogado"),
			Map.entry("zombie_villager", "aldeão zumbi"), Map.entry("skeleton", "esqueleto"),
			Map.entry("stray", "esqueleto errante"), Map.entry("bogged", "esqueleto do pântano"),
			Map.entry("wither_skeleton", "esqueleto wither"), Map.entry("creeper", "creeper"),
			Map.entry("spider", "aranha"), Map.entry("cave_spider", "aranha das cavernas"),
			Map.entry("enderman", "enderman"), Map.entry("witch", "bruxa"), Map.entry("slime", "slime"),
			Map.entry("magma_cube", "cubo de magma"), Map.entry("phantom", "phantom"),
			Map.entry("pillager", "saqueador"), Map.entry("vindicator", "vingador"), Map.entry("evoker", "invocador"),
			Map.entry("ravager", "devastador"), Map.entry("vex", "vex"), Map.entry("illusioner", "ilusionista"),
			Map.entry("blaze", "blaze"), Map.entry("ghast", "ghast"), Map.entry("hoglin", "hoglin"),
			Map.entry("zoglin", "zoglin"), Map.entry("piglin_brute", "piglin bruto"),
			Map.entry("zombified_piglin", "piglin zumbificado"), Map.entry("guardian", "guardião"),
			Map.entry("elder_guardian", "guardião ancião"), Map.entry("silverfish", "traça"),
			Map.entry("endermite", "endermite"), Map.entry("warden", "warden"), Map.entry("breeze", "breeze"),
			Map.entry("shulker", "shulker"), Map.entry("creaking", "rangente"), Map.entry("wither", "wither"),
			Map.entry("ender_dragon", "dragão do End"));

	public static String hostileName(String path, String fallback) {
		String n = HOSTILES.get(path);
		if (n != null) return n;
		return fallback == null || fallback.isBlank() ? path.replace('_', ' ') : fallback;
	}
}
