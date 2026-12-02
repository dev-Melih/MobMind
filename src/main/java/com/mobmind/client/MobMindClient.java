package com.mobmind.client;

import com.mobmind.MobMindMod;
import com.mobmind.client.gui.ConfigScreen;
import com.mobmind.client.setup.SetupAssistant;
import com.mobmind.client.voice.SherpaEngine;
import com.mobmind.client.voice.SherpaLocal;
import com.mobmind.client.voice.TtsPlayer;
import com.mobmind.ai.OpenAiClient;
import com.mobmind.config.MobMindConfig;
import com.mobmind.net.MobPackets;
import com.mobmind.util.MobMindExecutor;
import com.mobmind.voice.LocalVoice;
import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;
import org.lwjgl.glfw.GLFW;

public class MobMindClient implements ClientModInitializer {
	private static KeyMapping micKey;
	private static KeyMapping configKey;
	private static boolean prevConfigDown;
	private static boolean prevRecallDown;
	private static boolean prevDismissDown;
	/** Fork pt-BR: abrir o assistente assim que não houver outra tela (entrada no mundo ou comando). */
	private static volatile boolean openSetupPending;

	@Override
	public void onInitializeClient() {
		micKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(
				"key.mobmind.mic", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_V, KeyMapping.Category.MISC));
		configKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(
				"key.mobmind.config", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_K, KeyMapping.Category.MISC));
		// 强制重置为 K，避免旧 options.txt 缓存成 1
		configKey.setKey(InputConstants.Type.KEYSYM.getOrCreate(GLFW.GLFW_KEY_K));

		HudElementRegistry.addLast(Identifier.fromNamespaceAndPath(MobMindMod.MOD_ID, "status"), new MobMindHud());

		ClientPlayNetworking.registerGlobalReceiver(MobPackets.ReplyPayload.ID, (payload, context) -> {
			context.client().execute(() -> {
				VoiceManager.onReply(payload.entityId());
				ClientDialogue.recordReply(payload.mobName(), payload.text(), payload.mood(),
						payload.action(), payload.friendship());
				// 生物语音合成（仅对自己触发的对话播放）
				MobMindConfig cfg = MobMindConfig.get();
				Minecraft mc = context.client();
				if (cfg.ttsEnabled && mc.player != null
						&& mc.player.getGameProfile().name().equals(payload.speakerName())) {
					playVoice(cfg, payload);
				}
			});
		});

		ClientTickEvents.END_CLIENT_TICK.register(mc -> {
			boolean ctrl = InputConstants.isKeyDown(mc.getWindow(), GLFW.GLFW_KEY_LEFT_CONTROL)
					|| InputConstants.isKeyDown(mc.getWindow(), GLFW.GLFW_KEY_RIGHT_CONTROL);
			// Ctrl+K 打开设置（安装了模组菜单时失效，改用模组菜单齿轮图标）
			boolean kDown = InputConstants.isKeyDown(mc.getWindow(), GLFW.GLFW_KEY_K);
			if (kDown && ctrl && !prevConfigDown && mc.player != null
					&& !net.fabricmc.loader.api.FabricLoader.getInstance().isModLoaded("modmenu")) {
				mc.setScreenAndShow(new ConfigScreen(null));
			}
			prevConfigDown = kDown;
			// Ctrl+Z 召唤所有友好生物到身边
			boolean zDown = InputConstants.isKeyDown(mc.getWindow(), GLFW.GLFW_KEY_Z);
			if (zDown && ctrl && !prevRecallDown && mc.player != null) {
				ClientPlayNetworking.send(new MobPackets.RecallFriendsPayload());
			}
			prevRecallDown = zDown;
			// Ctrl+X 送回召唤来的友好生物
			boolean xDown = InputConstants.isKeyDown(mc.getWindow(), GLFW.GLFW_KEY_X);
			if (xDown && ctrl && !prevDismissDown && mc.player != null) {
				ClientPlayNetworking.send(new MobPackets.DismissFriendsPayload());
			}
			prevDismissDown = xDown;
			// Fork pt-BR: assistente de instalação pendente (abre quando o jogo não está em outra tela)
			if (openSetupPending && mc.player != null && mc.gui.screen() == null) {
				openSetupPending = false;
				mc.setScreenAndShow(new com.mobmind.client.gui.SetupScreen(null));
			}
			// Fork pt-BR: agachar (Shift) cancela a gravação em andamento
			VoiceManager.checkCancel(mc);
			// Fork pt-BR: chat aberto olhando para um mob = ele espera parado você digitar
			VoiceManager.checkTyping(mc);
			// Ctrl+V 按住持续录音，松开发送
			if (micKey.isDown() && ctrl) {
				VoiceManager.holdStart(mc);
			} else {
				VoiceManager.holdStop(mc);
			}
			// 单独 V：按一下开始，再按一下结束（切换模式）
			if (!ctrl) {
				while (micKey.consumeClick()) {
					VoiceManager.toggle(mc);
				}
			}
		});

		// Fork pt-BR: /mobmind assistente abre o assistente de instalação
		net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback.EVENT.register((dispatcher, registryAccess) ->
				dispatcher.register(net.fabricmc.fabric.api.client.command.v2.ClientCommands.literal("mobmind")
						.then(net.fabricmc.fabric.api.client.command.v2.ClientCommands.literal("assistente").executes(ctx -> {
							openSetupPending = true;
							return 1;
						}))));

		MobMindMod.LOGGER.info("[MobMind] Client initialized (V=toggle recording Ctrl+V=push-to-talk Ctrl+K=settings Ctrl+Z=summon friend Ctrl+X=send back friend)");

		// 进入世界后后台预热本地语音模型，首次对话零等待
		net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> {
			// Fork pt-BR: o Whisper usa o idioma do jogo; precisa saber antes de pré-carregar
			String langCode = getCurrentLanguageCode();
			LocalVoice.setClientLanguage(langCode);
			// Fork pt-BR: se os modelos foram baixados com o jogo aberto, detecta ao entrar no mundo
			if (MobMindConfig.get().autoDetectVoiceModels()) {
				MobMindConfig.save();
			}
			SherpaLocal.prewarm(MobMindConfig.get());
			// Fork pt-BR: confere a instalação; se faltar algo essencial, abre o assistente uma vez
			if (LocalVoice.isPortugueseClient() && !SetupAssistant.checkedOnce()) {
				SetupAssistant.refresh(() -> {
					if (MobMindConfig.get().setupAssistantAutoOpen && !SetupAssistant.essentialsReady()) {
						openSetupPending = true;
					}
				});
			}
			// 同步客户端语言设置到服务端
			if (langCode != null) {
				sender.sendPacket(new com.mobmind.net.MobPackets.LanguagePayload(langCode));
			}
		});
	}

	/** 获取当前游戏的语言代码（如 "en_us", "zh_cn"） */
	private static String getCurrentLanguageCode() {
		try {
			net.minecraft.client.Minecraft mc = net.minecraft.client.Minecraft.getInstance();
			if (mc != null && mc.getLanguageManager() != null) {
				return mc.getLanguageManager().getSelected();
			}
		} catch (Exception e) {
			MobMindMod.LOGGER.warn("[MobMind] Failed to get language code: {}", e.getMessage());
		}
		return null;
	}

	/** 判断当前游戏界面语言是否为英文 */
	private static boolean isEnglishUi() {
		try {
			String title = net.minecraft.locale.Language.getInstance().getOrDefault("gui.mobmind.config.title", "");
			return com.mobmind.util.LangUtil.isNonChineseText(title);
		} catch (Exception e) {
			return false;
		}
	}

	/** 生物语音播放：JNI 常驻优先，其次 exe，最后云端 API */
	private static void playVoice(MobMindConfig cfg, MobPackets.ReplyPayload payload) {
		String speechText = LocalVoice.cleanSpeechText(payload.text());
		if (speechText.isEmpty()) return;
		boolean english = isEnglishUi();
		// Fork pt-BR: várias vozes Piper → a voz depende do mob (nome fixo por mob), não do número sorteado
		final int voiceId = !LocalVoice.ptPiperVoices(cfg).isEmpty() && payload.mobName() != null
				? payload.mobName().hashCode()
				: LocalVoice.voiceIdForLocale(payload.voiceId(), cfg, english);
		float speed = LocalVoice.speedFor(cfg, payload.mobName());
		MobMindMod.LOGGER.info("[MobMind] TTS preparation: {} voice={} english={} speed={}", speechText, voiceId, english, speed);
		if (LocalVoice.isTtsReady(cfg) && SherpaLocal.isTtsAvailable(cfg)) {
			MobMindExecutor.runAsync(() -> {
				long t0 = System.currentTimeMillis();
				com.k2fsa.sherpa.onnx.GeneratedAudio audio = SherpaLocal.synth(cfg, voiceId, speechText, speed);
				long synthMs = System.currentTimeMillis() - t0;
				MobMindMod.LOGGER.info("[MobMind] Local TTS synthesis {}ms", synthMs);
				if (audio != null && audio.getSamples().length > 0) {
					TtsPlayer.play(audio.getSamples(), audio.getSampleRate());
				}
			});
		} else if (LocalVoice.isTtsExeReady(cfg)) {
			MobMindExecutor.runAsync(() -> {
				try {
					long t0 = System.currentTimeMillis();
					java.nio.file.Path wav = SherpaEngine.synthesize(cfg, voiceId, speechText, speed);
					MobMindMod.LOGGER.info("[MobMind] exe TTS synthesis {}ms", System.currentTimeMillis() - t0);
					if (wav != null) {
						TtsPlayer.play(wav);
					}
				} catch (Exception e) {
					MobMindMod.LOGGER.debug("[MobMind] 本地 TTS 失败: {}", e.getMessage());
				}
			});
		} else if (cfg.isApiReady()) {
			MobMindExecutor.runAsync(() -> {
				try {
					long t0 = System.currentTimeMillis();
					byte[] wav = OpenAiClient.speak(cfg, speechText);
					MobMindMod.LOGGER.info("[MobMind] API TTS synthesis {}ms", System.currentTimeMillis() - t0);
					TtsPlayer.play(wav);
				} catch (Exception e) {
					MobMindMod.LOGGER.debug("[MobMind] TTS 失败: {}", e.getMessage());
				}
			});
		}
	}
}
