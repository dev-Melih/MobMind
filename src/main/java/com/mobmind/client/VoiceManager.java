package com.mobmind.client;

import com.mobmind.client.voice.MicCapture;
import com.mobmind.client.voice.SherpaEngine;
import com.mobmind.client.voice.SherpaLocal;
import com.mobmind.ai.OpenAiClient;
import com.mobmind.config.MobMindConfig;
import com.mobmind.net.MobPackets;
import com.mobmind.util.MobMindExecutor;
import com.mobmind.voice.LocalVoice;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.AABB;

import java.nio.file.Path;
import java.util.Comparator;
import java.util.List;

/**
 * 语音输入流程：按键开关麦克风 → 录音 → STT → 发送给目标生物。
 */
public final class VoiceManager {
	public enum State { IDLE, RECORDING, TRANSCRIBING }

	private static final MicCapture capture = new MicCapture();
	private static State state = State.IDLE;

	static {
		capture.setPreferredMixerName(MobMindConfig.get().micMixerName);
	}
	private static String statusMessage = "";
	private static long statusExpire = 0;

	private VoiceManager() {}

	public static void updateMicDevice(String mixerName) {
		capture.setPreferredMixerName(mixerName);
	}

	public static State state() {
		return state;
	}

	public static String statusMessage() {
		if (System.currentTimeMillis() > statusExpire) return "";
		return statusMessage;
	}

	private static void status(String msg, long millis) {
		statusMessage = msg;
		statusExpire = System.currentTimeMillis() + millis;
	}

	private static boolean holdStarted = false;

	/** Fork pt-BR: mob escolhido quando a gravação começou (não muda se ele andar ou você virar a câmera). */
	private static Mob lockedTarget = null;
	/** Último mob com quem o jogador falou (preferido quando a mira não aponta para ninguém). */
	private static Mob lastPartner = null;
	private static long lastPartnerMs = 0;
	/** Mob que está pensando na resposta, e desde quando (para o aviso "pensando..." no canto da tela). */
	private static Mob thinkingMob = null;
	private static long thinkingSinceMs = 0;

	/** Nome do mob que está ouvindo agora (para o HUD), ou "" */
	public static String targetName() {
		Mob t = state == State.RECORDING || state == State.TRANSCRIBING ? lockedTarget : null;
		return t == null ? "" : t.getDisplayName().getString();
	}

	/** Aviso "Aldeão está pensando... 12s" enquanto a resposta não chega (até 90 s), ou "" */
	public static String thinkingStatus() {
		if (thinkingMob == null) return "";
		long sec = (System.currentTimeMillis() - thinkingSinceMs) / 1000;
		if (sec > 90 || !thinkingMob.isAlive()) {
			thinkingMob = null;
			return "";
		}
		return Component.translatable("status.mobmind.thinking", thinkingMob.getDisplayName().getString(), sec).getString();
	}

	/** Chamado quando chega a resposta de um mob: some o aviso "pensando...". */
	public static void onReply(int entityId) {
		if (thinkingMob != null && thinkingMob.getId() == entityId) thinkingMob = null;
	}

	/** Chamado quando o jogador manda texto pela tela de conversa (também mostra "pensando..."). */
	public static void onTextSent(Mob mob) {
		markThinking(mob);
	}

	private static void markThinking(Mob mob) {
		thinkingMob = mob;
		thinkingSinceMs = System.currentTimeMillis();
		lastPartner = mob;
		lastPartnerMs = thinkingSinceMs;
	}

	public static void toggle(Minecraft mc) {
		if (mc.player == null || mc.level == null) return;
		switch (state) {
				case IDLE -> start(mc);
				case RECORDING -> stopAndSend(mc);
				case TRANSCRIBING -> status(Component.translatable("status.mobmind.transcribing").getString(), 2000);
			}
	}

	/**
	 * Fork pt-BR: apertar o botão de agachar (Shift, ou a tecla configurada) durante a gravação
	 * cancela o áudio sem enviar. Chamado a cada tick do cliente.
	 */
	public static void checkCancel(Minecraft mc) {
		if (state != State.RECORDING || mc.options == null) return;
		if (!mc.options.keyShift.isDown()) return;
		capture.stop(); // descarta o áudio
		state = State.IDLE;
		holdStarted = false;
		sendListen(lockedTarget, false);
		lockedTarget = null;
		status(Component.translatable("status.mobmind.recording_cancelled").getString(), 2000);
		com.mobmind.MobMindMod.LOGGER.info("[MobMind][voz] gravação cancelada pelo jogador");
	}

	// ---------- Fork pt-BR: digitando no chat também segura o mob ----------

	/** Mob segurado enquanto o jogador digita (chat ou tela de conversa aberta), e quando avisamos o servidor. */
	private static Mob typingTarget = null;
	private static long typingSentMs = 0;
	private static final long TYPING_REFRESH_MS = 20_000;

	/**
	 * Chamado a cada tick do cliente: abriu o chat (ou a tela de conversa) olhando para um mob ou logo
	 * depois de falar com ele → o mob fica parado enquanto o jogador digita; fechou → solta (o servidor
	 * não solta se a IA já estiver pensando na mensagem enviada).
	 */
	public static void checkTyping(Minecraft mc) {
		net.minecraft.client.gui.screens.Screen screen = mc.gui.screen();
		boolean typing = mc.player != null
				&& (screen instanceof net.minecraft.client.gui.screens.ChatScreen
				|| screen instanceof com.mobmind.client.gui.TalkScreen);
		long now = System.currentTimeMillis();
		if (typing) {
			if (typingTarget == null) {
				if (state != State.IDLE) return; // a gravação de voz já segura o mob
				Mob target = pickTarget(mc);
				if (target == null) return;
				typingTarget = target;
				typingSentMs = now;
				sendListen(target, true);
			} else if (now - typingSentMs > TYPING_REFRESH_MS) {
				typingSentMs = now; // mensagem longa: renova antes de o servidor soltar
				sendListen(typingTarget, true);
			}
		} else if (typingTarget != null) {
			sendListen(typingTarget, false);
			typingTarget = null;
		}
	}

	/** 按住说话：按住时开始录音，只在 IDLE 状态触发 */
	public static void holdStart(Minecraft mc) {
		if (holdStarted) return;
		holdStarted = true;
		if (state == State.IDLE) start(mc);
	}

	/** 松开结束录音 */
	public static void holdStop(Minecraft mc) {
		if (!holdStarted) return;
		holdStarted = false;
		if (state == State.RECORDING) stopAndSend(mc);
	}

	private static void start(Minecraft mc) {
		MobMindConfig cfg = MobMindConfig.get();
		if (!cfg.voiceEnabled) {
			chat(mc, "§7" + Component.translatable("status.mobmind.voice_disabled").getString());
			return;
		}
		if (!LocalVoice.isSttReady(cfg) && !cfg.isApiReady()) {
			chat(mc, "§7" + Component.translatable("status.mobmind.stt_not_configured").getString());
			return;
		}
		// Fork pt-BR: escolhe o mob AGORA e trava; ele fica parado ouvindo enquanto você fala
		Mob target = pickTarget(mc);
		if (target == null) {
			status(Component.translatable("status.mobmind.no_target").getString(), 2500);
			return;
		}
		try {
			capture.start();
			state = State.RECORDING;
			lockedTarget = target;
			sendListen(target, true);
		} catch (Exception e) {
			chat(mc, "§c" + Component.translatable("status.mobmind.mic_error", e.getMessage()).getString());
		}
	}

	private static void stopAndSend(Minecraft mc) {
		byte[] wav = capture.stop();
		state = State.IDLE;
		Mob locked = lockedTarget;
		if (wav == null) {
			sendListen(locked, false);
			lockedTarget = null;
			status(Component.translatable("status.mobmind.no_sound").getString(), 2000);
			return;
		}
		// Usa o mob travado no começo da gravação, se ainda estiver por perto; senão procura de novo
		Mob target = locked != null && locked.isAlive() && mc.player != null
				&& locked.distanceTo(mc.player) <= MobMindConfig.get().interactRadius * 2 + 8
				? locked : pickTarget(mc);
		if (target == null) {
			lockedTarget = null;
			status(Component.translatable("status.mobmind.no_target").getString(), 2500);
			return;
		}
		state = State.TRANSCRIBING;
		status(Component.translatable("status.mobmind.transcribing").getString(), 15000);
		MobMindExecutor.runAsync(() -> {
			try {
				long t0 = System.currentTimeMillis();
				String text = transcribe(wav);
				// Fork pt-BR: registra o que foi entendido e quanto tempo levou
				double audioSec = Math.max(0, wav.length - 44) / 32000.0;
				com.mobmind.MobMindMod.LOGGER.info("[MobMind][voz] transcrição {}ms ({} s de áudio, modelo {}): \"{}\"",
						System.currentTimeMillis() - t0, String.format(java.util.Locale.ROOT, "%.1f", audioSec),
						LocalVoice.sttKind(MobMindConfig.get()), text);
				mc.execute(() -> {
					state = State.IDLE;
					lockedTarget = null;
					if (text.isBlank()) {
						sendListen(target, false);
						status(Component.translatable("status.mobmind.not_clear").getString(), 2500);
						return;
					}
					ClientDialogue.recordPlayerSpeech(text);
					ClientPlayNetworking.send(new MobPackets.SpeakPayload(target.getId(), text));
					markThinking(target);
				});
			} catch (Exception e) {
				mc.execute(() -> {
					state = State.IDLE;
					lockedTarget = null;
					sendListen(target, false);
					status(Component.translatable("status.mobmind.stt_error", e.getMessage()).getString(), 4000);
				});
			}
		});
	}

	/** 优先 JNI 常驻引擎，其次 exe 进程调用，最后云端 API */
	private static String transcribe(byte[] wav) throws Exception {
		MobMindConfig cfg = MobMindConfig.get();
		// 1) JNI 常驻（无进程/模型加载开销）
		if (LocalVoice.isSttReady(cfg) && SherpaLocal.isSttAvailable(cfg)) {
			String text = SherpaLocal.transcribe(cfg, wavToFloat(wav));
			if (text != null) return text;
		}
		// 2) exe 进程调用（só se o executável existir; a biblioteca embutida não precisa dele）
		if (LocalVoice.isSttExeReady(cfg)) {
			Path tmp = SherpaEngine.tempDir().resolve("stt-" + java.util.UUID.randomUUID() + ".wav");
			try {
				java.nio.file.Files.write(tmp, wav);
				return SherpaEngine.transcribe(cfg, tmp);
			} finally {
				java.nio.file.Files.deleteIfExists(tmp);
			}
		}
		// 3) 云端 API
		return OpenAiClient.transcribe(cfg, wav);
	}

	/** WAV 字节（44字节头 + 16bit PCM）转浮点采样 */
	private static float[] wavToFloat(byte[] wav) {
		int offset = Math.min(44, wav.length);
		int n = (wav.length - offset) / 2;
		float[] out = new float[n];
		for (int i = 0; i < n; i++) {
			int lo = wav[offset + i * 2] & 0xFF;
			int hi = wav[offset + i * 2 + 1];
			short s = (short) ((hi << 8) | lo);
			out[i] = s / 32768f;
		}
		return out;
	}

	/** Avisa o servidor para segurar (ou soltar) o mob enquanto o jogador grava. */
	private static void sendListen(Mob mob, boolean listening) {
		if (mob == null) return;
		try {
			ClientPlayNetworking.send(new MobPackets.ListenPayload(mob.getId(), listening));
		} catch (Exception ignored) {
			// servidor sem o mod: só não segura o mob
		}
	}

	/**
	 * Fork pt-BR: mob para o qual o jogador está olhando, até o dobro do raio de conversa (24 blocos
	 * com o padrão), com linha de visão. A mira do jogo só alcança ~3 blocos, então além disso
	 * escolhemos o mob mais alinhado com a direção da câmera (até ~12°).
	 */
	private static Mob aimedMob(Minecraft mc, double range) {
		var player = mc.player;
		var eye = player.getEyePosition();
		var look = player.getViewVector(1.0F).normalize();
		List<Mob> mobs = mc.level.getEntitiesOfClass(Mob.class, player.getBoundingBox().inflate(range),
				m -> m.isAlive() && com.mobmind.persona.PersonaRegistry.supports(m));
		Mob best = null;
		double bestCos = 0.978; // ~12°
		for (Mob m : mobs) {
			var to = m.getBoundingBox().getCenter().subtract(eye);
			double dist = to.length();
			if (dist > range || dist < 0.01) continue;
			// mobs grandes ou muito perto ganham um pouco mais de tolerância
			double tolerance = Math.min(0.05, m.getBbWidth() / (2.0 * dist) * 0.5);
			double cos = to.normalize().dot(look) + tolerance;
			if (cos > bestCos && player.hasLineOfSight(m)) {
				bestCos = cos;
				best = m;
			}
		}
		return best;
	}

	/** 目标生物：优先准星指向的生物，否则取范围内最近的（仅设定包内的生物可对话） */
	public static Mob pickTarget(Minecraft mc) {
		if (mc.player == null || mc.level == null) return null;
		int radius = MobMindConfig.get().interactRadius;
		// Fork pt-BR: 1) mob na mira (de longe também); 2) último com quem falou, se ainda perto (2 min);
		// 3) o mais próximo dentro do raio
		Mob aimed = aimedMob(mc, radius * 2.0);
		if (aimed != null) return aimed;
		if (lastPartner != null && lastPartner.isAlive() && lastPartner.level() == mc.level
				&& System.currentTimeMillis() - lastPartnerMs < 120_000
				&& lastPartner.distanceTo(mc.player) <= radius) {
			return lastPartner;
		}
		Entity crosshair = mc.crosshairPickEntity;
		if (crosshair instanceof Mob mob && mob.isAlive() && com.mobmind.persona.PersonaRegistry.supports(mob)) {
			if (isEnderDragon(mob)) {
				// 末影龙体型巨大且飞得高，准星指到即可在较大水平范围内对话
				double dx = mob.getX() - mc.player.getX();
				double dz = mob.getZ() - mc.player.getZ();
				if (dx * dx + dz * dz <= 128.0 * 128.0) return mob;
			} else if (mob.distanceTo(mc.player) <= radius + 6) {
				return mob;
			}
		}
		AABB box = mc.player.getBoundingBox().inflate(radius);
		List<Mob> mobs = mc.level.getEntitiesOfClass(Mob.class, box,
				m -> m.isAlive() && com.mobmind.persona.PersonaRegistry.supports(m));
		Mob nearest = mobs.stream().min(Comparator.comparingDouble(m -> m.distanceToSqr(mc.player))).orElse(null);
		if (nearest != null) return nearest;
		// 未找到近处目标时，额外搜索大范围末影龙
		List<Mob> dragons = mc.level.getEntitiesOfClass(Mob.class, mc.player.getBoundingBox().inflate(128.0),
				m -> m.isAlive() && com.mobmind.persona.PersonaRegistry.supports(m) && isEnderDragon(m));
		return dragons.stream().min(Comparator.comparingDouble(m -> m.distanceToSqr(mc.player))).orElse(null);
	}

	private static boolean isEnderDragon(Entity entity) {
		return net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE
				.getKey(entity.getType()).toString().equals("minecraft:ender_dragon");
	}

	public static void chat(Minecraft mc, String msg) {
		if (mc.player != null) mc.player.sendSystemMessage(Component.literal(msg));
	}
}
