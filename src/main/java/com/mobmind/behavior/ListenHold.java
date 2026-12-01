package com.mobmind.behavior;

import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Fork pt-BR: segura o mob parado, olhando para o jogador, durante a conversa:
 * enquanto o jogador grava a fala, enquanto a IA pensa e por alguns segundos depois da resposta.
 *
 * Funciona para mobs com "goals" (zumbi, lobo...) e com "cérebro" (aldeão, piglin), porque o
 * MobMixin pula o passo de IA inteiro do mob enquanto ele está segurado.
 * Solta sozinho quando o tempo acaba, quando o jogador se afasta muito, morre,
 * ou quando o mob apanha ou está brigando com alguém.
 */
public final class ListenHold {
	private ListenHold() {}

	/** Distância máxima (blocos) para continuar segurando. */
	private static final double MAX_DISTANCE = 32.0;
	/** Gravação: o jogador tem até 30 s para falar. */
	public static final long WHILE_RECORDING_MS = 30_000;
	/** Pensando: limite de segurança caso a IA nunca responda. */
	public static final long WHILE_THINKING_MS = 90_000;

	private record Hold(UUID playerId, long untilMs) {}

	private static final Map<UUID, Hold> HOLDS = new ConcurrentHashMap<>();

	public static void hold(Mob mob, Player player, long millis) {
		if (mob == null || player == null) return;
		HOLDS.put(mob.getUUID(), new Hold(player.getUUID(), System.currentTimeMillis() + millis));
	}

	/** Depois da resposta: tempo para ler/ouvir a fala (6 s + ~60 ms por letra, até 20 s). */
	public static void afterReply(Mob mob, Player player, String say) {
		int len = say == null ? 0 : say.length();
		hold(mob, player, Math.min(20_000, 6_000 + 60L * len));
	}

	public static void release(Mob mob) {
		if (mob != null) HOLDS.remove(mob.getUUID());
	}

	public static boolean isHeld(Mob mob) {
		return HOLDS.containsKey(mob.getUUID());
	}

	/** Jogador que está segurando este mob, ou null se o mob está livre. */
	public static Player holder(Mob mob) {
		Hold h = HOLDS.get(mob.getUUID());
		if (h == null) return null;
		if (System.currentTimeMillis() > h.untilMs() || !mob.isAlive()) {
			HOLDS.remove(mob.getUUID());
			return null;
		}
		Player p = mob.level().getPlayerByUUID(h.playerId());
		// Apanhou agora, está brigando, ou o jogador sumiu/afastou: solta para o mob reagir normalmente
		if (p == null || !p.isAlive() || p.distanceTo(mob) > MAX_DISTANCE
				|| mob.hurtTime > 0 || mob.getTarget() != null) {
			HOLDS.remove(mob.getUUID());
			return null;
		}
		return p;
	}

	public static void clear() {
		HOLDS.clear();
	}
}
