package com.mobmind.persona;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mobmind.MobMindMod;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Mob;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import java.util.Random;
import java.util.UUID;

/**
 * 生物设定注册表：加载 assets/mobmind/personas 下的专属设定文件，
 * 按实体类型提供设定文本，并在首次生成时一次性抽取善/恶倾向（之后固定）。
 * 只有注册了设定的生物才启用 AI；未注册的动物不启用。
 */
public final class PersonaRegistry {
	private PersonaRegistry() {}

	/** 一份生物设定 */
	public record Persona(String key, String entityId, boolean baby, int goodPercent,
						  String goodLabel, String evilLabel, String text) {
		/** 以实体 UUID 为种子抽取一次善恶倾向，写入人格档案（幂等，可重复调用结果一致） */
		public void rollAlignment(Personality p, UUID entityUuid) {
			Random r = new Random(entityUuid.hashCode() * 31L + 13);
			boolean good = r.nextInt(100) < goodPercent;
			p.alignmentGood = good;
			p.alignment = good ? goodLabel : evilLabel;
		}
	}

	private static final Map<String, Persona> BY_ENTITY = new HashMap<>();
	private static final Map<String, Persona> BABY_BY_ENTITY = new HashMap<>();
	/** Personalidades compactas em português (personas_pt.json), por chave */
	private static final Map<String, JsonObject> PT_BY_KEY = new HashMap<>();

	static {
		load();
		loadPortuguese();
	}

	private static void loadPortuguese() {
		try (InputStream in = PersonaRegistry.class.getResourceAsStream("/assets/mobmind/personas_pt.json")) {
			if (in == null) {
				MobMindMod.LOGGER.warn("[MobMind] personas_pt.json not found");
				return;
			}
			JsonObject root = JsonParser.parseString(new String(in.readAllBytes(), StandardCharsets.UTF_8)).getAsJsonObject();
			for (String key : root.keySet()) {
				if (key.startsWith("_") || !root.get(key).isJsonObject()) continue;
				PT_BY_KEY.put(key, root.getAsJsonObject(key));
			}
			MobMindMod.LOGGER.info("[MobMind] Loaded {} Portuguese personas", PT_BY_KEY.size());
		} catch (Exception e) {
			MobMindMod.LOGGER.error("[MobMind] Failed to load Portuguese personas", e);
		}
	}

	private static final String HOSTIL_BOA = "rara: ainda é monstro e perigoso, mas se contém; respeito, presentes, ajuda ou um inimigo em comum podem conquistar você, e você protege os poucos que aceita";
	private static final String HOSTIL_MA = "comum: espalha medo e segue fome, vingança, território ou destruição; pode fingir cooperar, mas não vira bichinho manso sem motivo";
	private static final String NEUTRO_BOA = "troca informações, faz alianças temporárias e aceita respeito, mas mantém instinto, regras e limites";
	private static final String NEUTRO_MA = "põe interesse, território, bando ou instinto em primeiro lugar; pode ameaçar, enganar, roubar ou atacar";

	/**
	 * Texto compacto da personalidade em português, já com a descrição só da índole sorteada.
	 * Retorna null se não houver versão em português (o chamador usa o texto original).
	 */
	public static String portugueseText(Persona spec, boolean good) {
		if (spec == null) return null;
		JsonObject o = PT_BY_KEY.get(spec.key());
		if (o == null) return null;
		boolean neutro = o.has("categoria") && "neutro".equals(o.get("categoria").getAsString());
		String desc;
		if (good) {
			desc = o.has("boa") ? o.get("boa").getAsString() : (neutro ? NEUTRO_BOA : HOSTIL_BOA);
		} else {
			desc = o.has("ma") ? o.get("ma").getAsString() : (neutro ? NEUTRO_MA : HOSTIL_MA);
		}
		return "Você é " + str(o, "sou") + ".\n"
				+ "Personalidade: " + str(o, "jeito") + ".\n"
				+ "Jeito de falar: " + str(o, "fala") + ".\n"
				+ "Sua índole (sorteada ao nascer, nunca muda): " + (good ? "BOA" : "MÁ") + " — " + desc + ".";
	}

	private static String str(JsonObject o, String k) {
		return o.has(k) ? o.get(k).getAsString() : "";
	}

	private static void load() {
		try (InputStream in = PersonaRegistry.class.getResourceAsStream("/assets/mobmind/personas/index.json")) {
			if (in == null) {
				MobMindMod.LOGGER.warn("[MobMind] Mob persona index index.json not found");
				return;
			}
			JsonObject root = JsonParser.parseString(new String(in.readAllBytes(), StandardCharsets.UTF_8)).getAsJsonObject();
			for (String key : root.keySet()) {
				JsonObject o = root.getAsJsonObject(key);
				String entity = o.get("entity").getAsString();
				boolean baby = o.has("baby") && o.get("baby").getAsBoolean();
				Persona p = new Persona(key, entity, baby,
						o.get("goodPercent").getAsInt(),
						o.get("goodLabel").getAsString(),
						o.get("evilLabel").getAsString(),
						readText(key));
				(baby ? BABY_BY_ENTITY : BY_ENTITY).put(entity, p);
			}
			MobMindMod.LOGGER.info("[MobMind] Loaded {} mob-specific personas", BY_ENTITY.size() + BABY_BY_ENTITY.size());
		} catch (Exception e) {
			MobMindMod.LOGGER.error("[MobMind] Failed to load mob personas", e);
		}
	}

	private static String readText(String key) throws Exception {
		try (InputStream in = PersonaRegistry.class.getResourceAsStream("/assets/mobmind/personas/" + key + ".txt")) {
			if (in == null) throw new IllegalStateException("缺少设定文件: " + key + ".txt");
			String s = new String(in.readAllBytes(), StandardCharsets.UTF_8);
			if (s.startsWith("\uFEFF")) s = s.substring(1);
			return s.trim();
		}
	}

	/** 该生物的专属设定；幼年僵尸使用小僵尸设定；无设定返回 null */
	public static Persona forMob(Mob mob) {
		Identifier id = BuiltInRegistries.ENTITY_TYPE.getKey(mob.getType());
		String entityId = id.toString();
		if (mob.isBaby()) {
			Persona baby = BABY_BY_ENTITY.get(entityId);
			if (baby != null) return baby;
		}
		return BY_ENTITY.get(entityId);
	}

	/** 是否启用 AI（只有设定包内的生物启用，普通动物不启用） */
	public static boolean supports(Mob mob) {
		return forMob(mob) != null;
	}

	/** 该实体类型是否有幼年设定（用于判断是否从幼崽长大，需在成年后切换口吻） */
	public static boolean hasBabyPersona(Mob mob) {
		Identifier id = BuiltInRegistries.ENTITY_TYPE.getKey(mob.getType());
		return BABY_BY_ENTITY.containsKey(id.toString());
	}
}
