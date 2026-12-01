package com.mobmind.behavior;

import com.mobmind.MobMindMod;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Fork pt-BR: segura o mob parado, olhando para o jogador, durante a conversa.
 *
 * Três momentos, do mais forte para o mais fraco:
 * - {@link Reason#THINKING}: a IA está pensando na resposta;
 * - {@link Reason#LISTENING}: o jogador está gravando a voz ou digitando (chat aberto);
 * - {@link Reason#CONVERSATION}: depois da resposta, tempo de ler/ouvir e de o jogador responder.
 * Um momento mais fraco não apaga um mais forte (fechar o chat não solta o mob que está pensando).
 *
 * Funciona para mobs com "goals" (zumbi, lobo...) e com "cérebro" (aldeão, piglin), porque o
 * MobMixin pula o passo de IA inteiro do mob enquanto ele está segurado.
 * Solta sozinho quando o tempo acaba, quando o jogador se afasta, morre, ou quando o mob apanha
 * ou está brigando com alguém. Início e fim (com o motivo) ficam no log.
 */
public final class ListenHold {
	private ListenHold() {}

	public enum Reason {
		CONVERSATION("conversa", 12.0),
		LISTENING("ouvindo", 32.0),
		THINKING("pensando", 32.0);

		final String label;
		/** Distância máxima (blocos) para continuar segurando. */
		final double maxDistance;

		Reason(String label, double maxDistance) {
			this.label = label;
			this.maxDistance = maxDistance;
		}
	}

	/** Gravando ou digitando: o cliente renova a cada 20 s enquanto o chat estiver aberto. */
	public static final long WHILE_RECORDING_MS = 30_000;
	/** Pensando: limite de segurança caso a IA nunca responda. */
	public static final long WHILE_THINKING_MS = 90_000;
	/** Depois de ler/ouvir a resposta: tempo para o jogador responder. */
	public static final long REPLY_WINDOW_MS = 25_000;

	private record Hold(UUID playerId, long untilMs, Reason reason) {}

	private static final Map<UUID, Hold> HOLDS = new ConcurrentHashMap<>();

	public static void hold(Mob mob, Player player, long millis, Reason reason) {
		if (mob == null || player == null) return;
		long until = System.currentTimeMillis() + millis;
		Hold current = active(mob);
		if (current != null && current.playerId().equals(player.getUUID())
				&& current.reason().ordinal() > reason.ordinal()) {
			// já está num momento mais forte (ex.: pensando): só estende o tempo
			if (until > current.untilMs()) HOLDS.put(mob.getUUID(), new Hold(current.playerId(), until, current.reason()));
			return;
		}
		HOLDS.put(mob.getUUID(), new Hold(player.getUUID(), until, reason));
		if (current == null || current.reason() != reason) {
			MobMindMod.LOGGER.info("[MobMind] {} parado ({}, até {} s)", mob.getType().getDescription().getString(),
					reason.label, millis / 1000);
		}
	}

	/** Depois da resposta: tempo para ler/ouvir a fala (6 s + ~60 ms por letra, até 20 s) e para responder. */
	public static void afterReply(Mob mob, Player player, String say) {
		int len = say == null ? 0 : say.length();
		long reading = Math.min(20_000, 6_000 + 60L * len);
		HOLDS.remove(mob.getUUID()); // a resposta chegou: deixa de "pensar"
		hold(mob, player, reading + REPLY_WINDOW_MS, Reason.CONVERSATION);
	}

	/** Solta o mob (ex.: ele decidiu seguir, fugir ou atacar). */
	public static void release(Mob mob, String why) {
		if (mob != null && HOLDS.remove(mob.getUUID()) != null) {
			MobMindMod.LOGGER.info("[MobMind] {} solto: {}", mob.getType().getDescription().getString(), why);
		}
	}

	/** Solta só se o motivo atual for este (fechar o chat não solta quem está pensando). */
	public static void release(Mob mob, Reason onlyIf, String why) {
		Hold h = mob == null ? null : HOLDS.get(mob.getUUID());
		if (h != null && h.reason() == onlyIf) release(mob, why);
	}

	public static boolean isHeld(Mob mob) {
		return HOLDS.containsKey(mob.getUUID());
	}

	private static Hold active(Mob mob) {
		Hold h = HOLDS.get(mob.getUUID());
		return h != null && System.currentTimeMillis() <= h.untilMs() ? h : null;
	}

	/** Jogador que está segurando este mob, ou null se o mob está livre. Chamado a cada tick do mob. */
	public static Player holder(Mob mob) {
		Hold h = HOLDS.get(mob.getUUID());
		if (h == null) return null;
		if (System.currentTimeMillis() > h.untilMs()) {
			release(mob, "acabou o tempo (" + h.reason().label + ")");
			return null;
		}
		if (!mob.isAlive()) {
			HOLDS.remove(mob.getUUID());
			return null;
		}
		Player p = mob.level().getPlayerByUUID(h.playerId());
		if (p == null || !p.isAlive()) {
			release(mob, "o jogador saiu");
			return null;
		}
		if (p.distanceTo(mob) > h.reason().maxDistance) {
			release(mob, "o jogador se afastou");
			return null;
		}
		// Apanhou agora ou está brigando: solta para o mob reagir normalmente
		if (mob.hurtTime > 0) {
			release(mob, "apanhou");
			return null;
		}
		if (mob.getTarget() != null) {
			release(mob, "está atacando " + mob.getTarget().getType().getDescription().getString());
			return null;
		}
		return p;
	}

	public static void clear() {
		HOLDS.clear();
	}
}
