package com.mobmind.client.voice;

import com.k2fsa.sherpa.onnx.FeatureConfig;
import com.k2fsa.sherpa.onnx.GeneratedAudio;
import com.k2fsa.sherpa.onnx.OfflineModelConfig;
import com.k2fsa.sherpa.onnx.OfflineRecognizer;
import com.k2fsa.sherpa.onnx.OfflineRecognizerConfig;
import com.k2fsa.sherpa.onnx.OfflineSenseVoiceModelConfig;
import com.k2fsa.sherpa.onnx.OfflineStream;
import com.k2fsa.sherpa.onnx.OfflineTts;
import com.k2fsa.sherpa.onnx.OfflineTtsConfig;
import com.k2fsa.sherpa.onnx.OfflineTtsKokoroModelConfig;
import com.k2fsa.sherpa.onnx.OfflineTtsModelConfig;
import com.k2fsa.sherpa.onnx.OfflineTtsVitsModelConfig;
import com.k2fsa.sherpa.onnx.OfflineTransducerModelConfig;
import com.k2fsa.sherpa.onnx.OfflineWhisperModelConfig;
import com.mobmind.MobMindMod;
import com.mobmind.config.MobMindConfig;
import com.mobmind.voice.LocalVoice;

import java.nio.file.Path;

/**
 * JNI 常驻本地语音引擎：模型只在首次使用时加载一次，之后每次识别/合成都是纯推理，
 * 没有进程启动与模型加载开销，延迟最低。
 * 加载失败时返回 null，由上层回退到 exe 进程调用或云端 API。
 */
public final class SherpaLocal {
	private static volatile OfflineRecognizer recognizer;
	private static volatile OfflineTts tts;
	private static volatile boolean sttInitFailed;
	private static volatile boolean ttsInitFailed;
	private static volatile String loadedSttKey;
	private static volatile String loadedTtsKey;

	private SherpaLocal() {}

	// ---------- STT ----------

	public static boolean isSttAvailable(MobMindConfig cfg) {
		if (!LocalVoice.isSttReady(cfg)) return false;
		return recognizer(cfg) != null;
	}

	/** 识别 16kHz 单声道浮点采样，返回文本 */
	public static String transcribe(MobMindConfig cfg, float[] samples) {
		OfflineRecognizer r = recognizer(cfg);
		if (r == null) return null;
		synchronized (r) {
			OfflineStream stream = r.createStream();
			try {
				stream.acceptWaveform(samples, 16000);
				r.decode(stream);
				String text = r.getResult(stream).getText();
				return LocalVoice.sanitizeTranscript(text);
			} catch (Throwable t) {
				MobMindMod.LOGGER.warn("[MobMind] JNI recognition failed: {}", t.getMessage());
				return null;
			}
		}
	}

	private static OfflineRecognizer recognizer(MobMindConfig cfg) {
		String kind = LocalVoice.sttKind(cfg);
		String key = cfg.sttModelDir + "|" + cfg.voiceThreads + "|" + kind + "|" + LocalVoice.whisperLanguage(cfg);
		if (recognizer != null && key.equals(loadedSttKey)) return recognizer;
		if (sttInitFailed && key.equals(loadedSttKey)) return null;
		synchronized (SherpaLocal.class) {
			if (recognizer != null && key.equals(loadedSttKey)) return recognizer;
			try {
				OfflineModelConfig modelCfg;
				if ("transducer".equals(kind)) {
					// Fork pt-BR: Parakeet TDT v3 (NeMo transducer), detecta o idioma sozinho
					OfflineTransducerModelConfig transducer = OfflineTransducerModelConfig.builder()
							.setEncoder(LocalVoice.whisperEncoder(cfg).toString())
							.setDecoder(LocalVoice.whisperDecoder(cfg).toString())
							.setJoiner(LocalVoice.transducerJoiner(cfg).toString())
							.build();
					modelCfg = OfflineModelConfig.builder()
							.setTransducer(transducer)
							.setTokens(LocalVoice.whisperTokens(cfg).toString())
							.setModelType("nemo_transducer")
							.setNumThreads(Math.max(1, cfg.voiceThreads))
							.setDebug(false)
							.build();
				} else if ("whisper".equals(kind)) {
					// Fork pt-BR: Whisper multilíngue (entende português)
					Path enc = LocalVoice.whisperEncoder(cfg);
					Path dec = LocalVoice.whisperDecoder(cfg);
					Path tokens = LocalVoice.whisperTokens(cfg);
					if (enc == null || dec == null || tokens == null) return null;
					OfflineWhisperModelConfig whisper = OfflineWhisperModelConfig.builder()
							.setEncoder(enc.toString())
							.setDecoder(dec.toString())
							.setLanguage(LocalVoice.whisperLanguage(cfg))
							.setTask("transcribe")
							.build();
					modelCfg = OfflineModelConfig.builder()
							.setWhisper(whisper)
							.setTokens(tokens.toString())
							.setNumThreads(Math.max(1, cfg.voiceThreads))
							.setDebug(false)
							.build();
				} else {
					Path model = LocalVoice.senseVoiceModel(cfg);
					Path tokens = LocalVoice.senseVoiceTokens(cfg);
					if (model == null || tokens == null) return null;

					OfflineSenseVoiceModelConfig senseVoice = OfflineSenseVoiceModelConfig.builder()
							.setModel(model.toString())
							.setLanguage(cfg.sttLanguage == null || cfg.sttLanguage.isBlank() ? "auto" : cfg.sttLanguage)
							.setInverseTextNormalization(true)
							.build();
					modelCfg = OfflineModelConfig.builder()
							.setSenseVoice(senseVoice)
							.setTokens(tokens.toString())
							.setNumThreads(Math.max(1, cfg.voiceThreads))
							.setDebug(false)
							.build();
				}
				FeatureConfig feats = FeatureConfig.builder()
						.setSampleRate(16000)
						.setFeatureDim(80)
						.build();
				OfflineRecognizerConfig rc = OfflineRecognizerConfig.builder()
						.setOfflineModelConfig(modelCfg)
						.setFeatureConfig(feats)
						.setDecodingMethod("greedy_search")
						.build();

				long t0 = System.currentTimeMillis();
				OfflineRecognizer r = new OfflineRecognizer(rc);
				recognizer = r;
				loadedSttKey = key;
				sttInitFailed = false;
				MobMindMod.LOGGER.info("[MobMind] STT model ({}, lang='{}') resident loaded ({}ms)",
						kind, LocalVoice.whisperLanguage(cfg), System.currentTimeMillis() - t0);
				return r;
			} catch (Throwable t) {
				sttInitFailed = true;
				loadedSttKey = key;
				MobMindMod.LOGGER.warn("[MobMind] JNI STT initialization failed: {}", t.getMessage());
				return null;
			}
		}
	}

	// ---------- TTS ----------

	public static boolean isTtsAvailable(MobMindConfig cfg) {
		if (!LocalVoice.isTtsReady(cfg)) return false;
		return tts(cfg) != null;
	}

	/** 合成语音，返回 GeneratedAudio（采样 + 采样率），失败返回 null */
	public static GeneratedAudio synth(MobMindConfig cfg, int voiceId, String text) {
		return synth(cfg, voiceId, text, (float) cfg.ttsSpeed);
	}

	/** Fork pt-BR: síntese com velocidade escolhida (variação por mob em modelos de uma voz) */
	public static GeneratedAudio synth(MobMindConfig cfg, int voiceId, String text, float speed) {
		// Fork pt-BR: várias vozes Piper pt_BR → cada mob usa uma (escolhida pelo voiceId, fixa)
		java.util.List<Path> voices = LocalVoice.ptPiperVoices(cfg);
		if (voices.size() > 1) {
			Path dir = voices.get(Math.floorMod(voiceId, voices.size()));
			OfflineTts multi = piperVoice(cfg, dir);
			if (multi != null) {
				synchronized (multi) {
					try {
						return multi.generate(text, 0, speed);
					} catch (Throwable t) {
						MobMindMod.LOGGER.warn("[MobMind] JNI synthesis failed ({}): {}", dir.getFileName(), t.getMessage());
					}
				}
			}
		}
		OfflineTts engine = tts(cfg);
		if (engine == null) return null;
		int count = Math.max(1, LocalVoice.voiceCount(cfg));
		int sid = Math.floorMod(voiceId, count);
		synchronized (engine) {
			try {
				return engine.generate(text, sid, speed);
			} catch (Throwable t) {
				MobMindMod.LOGGER.warn("[MobMind] JNI synthesis failed: {}", t.getMessage());
				return null;
			}
		}
	}

	private static OfflineTts tts(MobMindConfig cfg) {
		String key = cfg.ttsModelDir + "|" + cfg.voiceThreads + "|" + LocalVoice.isPortugueseClient();
		if (tts != null && key.equals(loadedTtsKey)) return tts;
		if (ttsInitFailed && key.equals(loadedTtsKey)) return null;
		synchronized (SherpaLocal.class) {
			if (tts != null && key.equals(loadedTtsKey)) return tts;
			try {
				String type = LocalVoice.ttsType(cfg);
				if (type == null) return null;
				Path dir = Path.of(cfg.ttsModelDir);

				OfflineTtsModelConfig.Builder modelBuilder = OfflineTtsModelConfig.builder()
						.setNumThreads(Math.max(1, cfg.voiceThreads))
						.setDebug(false);
				if ("kokoro".equals(type)) {
					OfflineTtsKokoroModelConfig.Builder kokoro = OfflineTtsKokoroModelConfig.builder()
							.setModel(LocalVoice.kokoroModel(dir).toString())
							.setVoices(dir.resolve("voices.bin").toString())
							.setTokens(dir.resolve("tokens.txt").toString())
							.setDataDir(dir.resolve("espeak-ng-data").toString());
					String lexicons = LocalVoice.kokoroLexicons(cfg);
					if (lexicons != null) kokoro.setLexicon(lexicons);
					// Fork pt-BR: pronúncia em português do Brasil (espeak pt-br) para as vozes pf_/pm_
					if (LocalVoice.isPortugueseClient()) kokoro.setLang("pt-br");
					Path dict = dir.resolve("dict");
					if (java.nio.file.Files.isDirectory(dict)) kokoro.setDictDir(dict.toString());
					modelBuilder.setKokoro(kokoro.build());
				} else {
					Path onnx = LocalVoice.firstOnnx(dir);
					if (onnx == null) return null;
					OfflineTtsVitsModelConfig.Builder vits = OfflineTtsVitsModelConfig.builder()
							.setModel(onnx.toString())
							.setTokens(dir.resolve("tokens.txt").toString());
					Path dataDir = dir.resolve("espeak-ng-data");
					if (java.nio.file.Files.isDirectory(dataDir)) vits.setDataDir(dataDir.toString());
					Path dictDir = dir.resolve("dict");
					if (java.nio.file.Files.isDirectory(dictDir)) vits.setDictDir(dictDir.toString());
					modelBuilder.setVits(vits.build());
				}

				OfflineTtsConfig tc = OfflineTtsConfig.builder()
						.setModel(modelBuilder.build())
						.build();

				long t0 = System.currentTimeMillis();
				OfflineTts engine = new OfflineTts(tc);
				tts = engine;
				loadedTtsKey = key;
				ttsInitFailed = false;
				MobMindMod.LOGGER.info("[MobMind] TTS model resident loaded ({}ms, {} voices)",
					System.currentTimeMillis() - t0, engine.getNumSpeakers());
				return engine;
			} catch (Throwable t) {
				ttsInitFailed = true;
				loadedTtsKey = key;
				MobMindMod.LOGGER.warn("[MobMind] JNI TTS initialization failed: {}", t.getMessage());
				return null;
			}
		}
	}

	/** Fork pt-BR: vozes Piper extras, carregadas só quando um mob usa (cada uma ~60–110 MB de RAM). */
	private static final java.util.Map<String, OfflineTts> PIPER_VOICES = new java.util.concurrent.ConcurrentHashMap<>();
	private static final java.util.Set<String> PIPER_FAILED = java.util.concurrent.ConcurrentHashMap.newKeySet();

	private static OfflineTts piperVoice(MobMindConfig cfg, Path dir) {
		String key = dir + "|" + cfg.voiceThreads;
		OfflineTts t = PIPER_VOICES.get(key);
		if (t != null || PIPER_FAILED.contains(key)) return t;
		synchronized (PIPER_VOICES) {
			t = PIPER_VOICES.get(key);
			if (t != null) return t;
			try {
				Path onnx = LocalVoice.firstOnnx(dir);
				OfflineTtsVitsModelConfig.Builder vits = OfflineTtsVitsModelConfig.builder()
						.setModel(onnx.toString())
						.setTokens(dir.resolve("tokens.txt").toString());
				Path dataDir = dir.resolve("espeak-ng-data");
				if (java.nio.file.Files.isDirectory(dataDir)) vits.setDataDir(dataDir.toString());
				long t0 = System.currentTimeMillis();
				t = new OfflineTts(OfflineTtsConfig.builder().setModel(OfflineTtsModelConfig.builder()
						.setVits(vits.build()).setNumThreads(Math.max(1, cfg.voiceThreads)).setDebug(false).build()).build());
				PIPER_VOICES.put(key, t);
				MobMindMod.LOGGER.info("[MobMind] Voz {} carregada ({}ms)", dir.getFileName(), System.currentTimeMillis() - t0);
				return t;
			} catch (Throwable e) {
				PIPER_FAILED.add(key);
				MobMindMod.LOGGER.warn("[MobMind] Falha ao carregar a voz {}: {}", dir.getFileName(), e.getMessage());
				return null;
			}
		}
	}

	/** 进入世界后后台预热，让首次对话零等待 */
	public static void prewarm(MobMindConfig cfg) {
		com.mobmind.util.MobMindExecutor.runAsync(() -> {
			if (LocalVoice.isSttReady(cfg)) recognizer(cfg);
			if (LocalVoice.isTtsReady(cfg)) tts(cfg);
		});
	}
}
