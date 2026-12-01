package com.mobmind.behavior;

import com.mobmind.MobMindMod;
import com.mobmind.persona.PersonaRegistry;
import com.mobmind.persona.PersonalityGenerator;
import com.mobmind.state.MobMemory;
import com.mobmind.state.MobMindState;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.animal.golem.IronGolem;
import net.minecraft.world.entity.npc.villager.AbstractVillager;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Fork pt-BR: reputação na vila.
 *
 * O que você faz com um aldeão "corre de boca em boca": os vizinhos (aldeões e golens de ferro
 * num raio de 48 blocos) ganham uma parte da mudança de amizade e uma lembrança do tipo
 * "Ouvi dizer que ele atacou o Bento". Assim, ajudar um aldeão melhora um pouco a sua fama com
 * todos, e atacar um piora com todos.
 */
public final class VillageReputation {
	private VillageReputation() {}

	private static final double RADIUS = 48.0;
	/** Fração da mudança de amizade que chega aos vizinhos. */
	private static final double SHARE = 0.3;
	/** A mesma notícia (mesmo mob, mesmo jogador, mesmo assunto) só se espalha uma vez por minuto. */
	private static final long SAME_NEWS_COOLDOWN_MS = 60_000;
	private static final Map<String, Long> LAST_NEWS = new ConcurrentHashMap<>();

	/** Mobs que fazem parte da "vila" e trocam fofoca. */
	public static boolean isVillageMob(Mob mob) {
		return mob instanceof AbstractVillager || mob instanceof IronGolem;
	}

	/**
	 * Espalha uma notícia sobre o jogador a partir deste mob.
	 * @param delta mudança de amizade que o próprio mob teve (os vizinhos recebem ~30%)
	 * @param what  o que aconteceu, em 3ª pessoa, ex.: "atacou", "deu um presente para"
	 */
	public static void spread(Mob source, UUID playerId, int delta, String what) {
		if (source == null || playerId == null || !isVillageMob(source) || source.level().isClientSide()) return;
		String key = source.getUUID() + ":" + playerId + ":" + what;
		long now = System.currentTimeMillis();
		Long last = LAST_NEWS.get(key);
		if (last != null && now - last < SAME_NEWS_COOLDOWN_MS) return;
		LAST_NEWS.put(key, now);

		int share = (int) Math.round(delta * SHARE);
		if (share == 0) share = Integer.signum(delta);
		String name = PersonalityGenerator.generateEnglishName(source.getUUID());
		String fact = "Ouvi dizer que ele " + what + " " + name;
		long day = MobMindState.gameDay(source);
		List<Mob> neighbors = source.level().getEntitiesOfClass(Mob.class,
				source.getBoundingBox().inflate(RADIUS),
				m -> m != source && m.isAlive() && isVillageMob(m) && PersonaRegistry.supports(m));
		for (Mob n : neighbors) {
			MobMindState.adjustFriendship(n, playerId, share);
			MobMemory.add(n.getUUID(), playerId, fact, day);
		}
		if (!neighbors.isEmpty()) {
			MobMindMod.LOGGER.info("[MobMind] Fofoca na vila: \"{}\" chegou a {} vizinhos (amizade {})",
					fact, neighbors.size(), share);
		}
	}

	/**
	 * Fama do jogador entre os OUTROS mobs da vila em volta deste: média da amizade deles.
	 * Retorna null se não há vizinhos (fora de vila).
	 */
	public static String fame(Mob mob, UUID playerId) {
		if (!isVillageMob(mob)) return null;
		List<Mob> neighbors = mob.level().getEntitiesOfClass(Mob.class, mob.getBoundingBox().inflate(RADIUS),
				m -> m != mob && m.isAlive() && isVillageMob(m) && PersonaRegistry.supports(m));
		if (neighbors.size() < 2) return null;
		int sum = 0;
		for (Mob n : neighbors) sum += MobMindState.friendship(n, playerId);
		int avg = sum / neighbors.size();
		String label = avg >= 60 ? "muito querido" : avg >= 45 ? "bem visto" : avg >= 25 ? "neutro"
				: avg >= 10 ? "mal visto" : "odiado";
		return label + " (média " + avg + "/100 entre " + neighbors.size() + " vizinhos)";
	}
}
