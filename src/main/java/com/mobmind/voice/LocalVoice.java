package com.mobmind.voice;

import com.mobmind.config.MobMindConfig;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import java.util.Random;
import java.util.stream.Stream;

/**
 * 本地语音引擎（sherpa-onnx）的路径解析与模型探测。
 * 服务端与客户端共用：不涉及任何客户端类。
 */
public final class LocalVoice {
	private static final String STT_EXE = "sherpa-onnx-offline.exe";
	private static final String TTS_EXE = "sherpa-onnx-offline-tts.exe";

	private static volatile Path cachedSttExe;
	private static volatile Path cachedTtsExe;
	private static volatile String cachedEngineDir;

	private LocalVoice() {}

	// ---------- 可执行文件定位 ----------

	private static Path findExe(String dir, String name) {
		if (dir == null || dir.isBlank()) return null;
		Path root = Path.of(dir);
		Path direct = root.resolve(name);
		if (Files.isRegularFile(direct)) return direct;
		Path inBin = root.resolve("bin").resolve(name);
		if (Files.isRegularFile(inBin)) return inBin;
		// 在子目录中搜索（最多两层），适配解压后多套一层目录的情况
		try (Stream<Path> s = Files.walk(root, 3)) {
			return s.filter(p -> p.getFileName() != null && p.getFileName().toString().equalsIgnoreCase(name))
					.findFirst().orElse(null);
		} catch (IOException e) {
			return null;
		}
	}

	private static synchronized void resolveExes(MobMindConfig cfg) {
		if (!cfg.voiceEngineDir.equals(cachedEngineDir)) {
			cachedEngineDir = cfg.voiceEngineDir;
			cachedSttExe = findExe(cfg.voiceEngineDir, STT_EXE);
			cachedTtsExe = findExe(cfg.voiceEngineDir, TTS_EXE);
		}
	}

	public static Path sttExe(MobMindConfig cfg) {
		resolveExes(cfg);
		return cachedSttExe;
	}

	public static Path ttsExe(MobMindConfig cfg) {
		resolveExes(cfg);
		return cachedTtsExe;
	}

	// ---------- STT 模型 ----------

	/** SenseVoice 模型文件：优先 int8 量化版 */
	public static Path senseVoiceModel(MobMindConfig cfg) {
		if (cfg.sttModelDir.isBlank()) return null;
		Path dir = Path.of(cfg.sttModelDir);
		Path int8 = dir.resolve("model.int8.onnx");
		if (Files.isRegularFile(int8)) return int8;
		Path full = dir.resolve("model.onnx");
		if (Files.isRegularFile(full)) return full;
		return null;
	}

	public static Path senseVoiceTokens(MobMindConfig cfg) {
		if (cfg.sttModelDir.isBlank()) return null;
		Path p = Path.of(cfg.sttModelDir).resolve("tokens.txt");
		return Files.isRegularFile(p) ? p : null;
	}

	// ---------- Fork pt-BR: Whisper (entende português) ----------

	/**
	 * Tipo do modelo de reconhecimento na pasta: "transducer" (Parakeet), "whisper", "sensevoice" ou null.
	 * Whisper (pasta sherpa-onnx-whisper-*): arquivos *-encoder.onnx, *-decoder.onnx e *-tokens.txt.
	 */
	public static String sttKind(MobMindConfig cfg) {
		// Parakeet (NeMo transducer): encoder + decoder + joiner + tokens.txt. Bem mais rápido que o Whisper no processador.
		if (transducerJoiner(cfg) != null && whisperEncoder(cfg) != null && whisperDecoder(cfg) != null
				&& whisperTokens(cfg) != null) return "transducer";
		if (whisperEncoder(cfg) != null && whisperDecoder(cfg) != null && whisperTokens(cfg) != null) return "whisper";
		if (senseVoiceModel(cfg) != null && senseVoiceTokens(cfg) != null) return "sensevoice";
		return null;
	}

	/** joiner do transducer (Parakeet): joiner.int8.onnx */
	public static Path transducerJoiner(MobMindConfig cfg) {
		return findModelFile(cfg.sttModelDir, "joiner");
	}

	public static Path whisperEncoder(MobMindConfig cfg) {
		return findModelFile(cfg.sttModelDir, "encoder");
	}

	public static Path whisperDecoder(MobMindConfig cfg) {
		return findModelFile(cfg.sttModelDir, "decoder");
	}

	/** tokens do Whisper: "tiny-tokens.txt", "base-tokens.txt"... (ou tokens.txt se houver encoder/decoder) */
	public static Path whisperTokens(MobMindConfig cfg) {
		if (cfg.sttModelDir == null || cfg.sttModelDir.isBlank()) return null;
		Path dir = Path.of(cfg.sttModelDir);
		if (!Files.isDirectory(dir)) return null;
		try (Stream<Path> s = Files.list(dir)) {
			return s.filter(p -> p.getFileName().toString().toLowerCase(Locale.ROOT).endsWith("tokens.txt"))
					.sorted()
					.findFirst().orElse(null);
		} catch (IOException e) {
			return null;
		}
	}

	/** Procura "*<part>*.onnx" na pasta, preferindo a versão int8 (menor e mais rápida no processador). */
	private static Path findModelFile(String dirStr, String part) {
		if (dirStr == null || dirStr.isBlank()) return null;
		Path dir = Path.of(dirStr);
		if (!Files.isDirectory(dir)) return null;
		try (Stream<Path> s = Files.list(dir)) {
			java.util.List<Path> found = s.filter(p -> {
				String n = p.getFileName().toString().toLowerCase(Locale.ROOT);
				return n.endsWith(".onnx") && n.contains(part);
			}).sorted().toList();
			for (Path p : found) {
				if (p.getFileName().toString().toLowerCase(Locale.ROOT).contains("int8")) return p;
			}
			return found.isEmpty() ? null : found.get(0);
		} catch (IOException e) {
			return null;
		}
	}

	/** Idioma do jogo informado pelo cliente (ex.: "pt_br"); usado para escolher o idioma do Whisper. */
	private static volatile String clientLanguage;

	public static void setClientLanguage(String languageCode) {
		clientLanguage = languageCode;
	}

	/** Jogo em português (pt_br / pt_pt)? */
	public static boolean isPortugueseClient() {
		String l = clientLanguage;
		return l != null && l.toLowerCase(Locale.ROOT).startsWith("pt");
	}

	/**
	 * Fork pt-BR: vozes Piper pt_BR instaladas ao lado do modelo configurado (pastas vits-piper-pt_BR-*),
	 * em ordem alfabética. Vazio se o recurso estiver desligado ou se o modelo configurado não for Piper pt_BR.
	 */
	public static java.util.List<Path> ptPiperVoices(MobMindConfig cfg) {
		if (!cfg.ttsMultiVoicePt || !isPortugueseClient() || !"vits".equals(ttsType(cfg))) return java.util.List.of();
		Path current = Path.of(cfg.ttsModelDir);
		Path root = current.getParent();
		if (root == null || !Files.isDirectory(root)) return java.util.List.of();
		java.util.Set<String> skip = new java.util.HashSet<>();
		for (String x : (cfg.ttsSkipVoices == null ? "" : cfg.ttsSkipVoices).split(",")) {
			if (!x.isBlank()) skip.add(x.trim().toLowerCase(Locale.ROOT));
		}
		java.util.List<Path> out = new java.util.ArrayList<>();
		try (Stream<Path> s = Files.list(root)) {
			for (Path d : s.filter(Files::isDirectory).sorted().toList()) {
				String n = d.getFileName().toString().toLowerCase(Locale.ROOT);
				if (!n.startsWith("vits-piper-pt_br-")) continue;
				String voice = n.substring("vits-piper-pt_br-".length());
				boolean skipped = false;
				for (String k : skip) if (voice.startsWith(k)) { skipped = true; break; }
				if (skipped) continue;
				if (firstOnnx(d) != null && Files.isRegularFile(d.resolve("tokens.txt"))) out.add(d);
			}
		} catch (IOException ignored) {}
		return out;
	}

	/** Fork pt-BR: vozes do Kokoro em português do Brasil (pf_dora, pm_alex, pm_santa). */
	public static final int[] KOKORO_PT_VOICES = {42, 43, 44};

	/** Arquivo do modelo Kokoro: model.onnx (normal) ou model.int8.onnx (versão leve). */
	public static Path kokoroModel(Path dir) {
		Path normal = dir.resolve("model.onnx");
		if (Files.isRegularFile(normal)) return normal;
		Path int8 = dir.resolve("model.int8.onnx");
		return Files.isRegularFile(int8) ? int8 : normal;
	}

	/**
	 * Idioma para o Whisper: sttLanguage da configuração se o usuário mudou do padrão ("zh");
	 * senão o idioma do jogo (pt_br → "pt"); senão vazio = Whisper detecta sozinho.
	 */
	public static String whisperLanguage(MobMindConfig cfg) {
		String configured = cfg.sttLanguage == null ? "" : cfg.sttLanguage.trim().toLowerCase(Locale.ROOT);
		if (!configured.isEmpty() && !configured.equals("zh") && !configured.equals("auto")) return configured;
		String lang = clientLanguage;
		if (lang != null && lang.length() >= 2) {
			String two = lang.substring(0, 2).toLowerCase(Locale.ROOT);
			if (!two.equals("zh")) return two;
		}
		return configured.equals("zh") ? "zh" : "";
	}

	// ---------- Fork pt-BR: detecção automática das pastas de modelo ----------

	/** Pastas onde o mod procura modelos: ~/MobMind-voz e <pasta do jogo>/mobmind-voz. */
	public static java.util.List<Path> defaultModelRoots(Path gameDir) {
		java.util.List<Path> roots = new java.util.ArrayList<>();
		String home = System.getProperty("user.home");
		if (home != null && !home.isBlank()) roots.add(Path.of(home, "MobMind-voz"));
		if (gameDir != null) roots.add(gameDir.resolve("mobmind-voz"));
		return roots;
	}

	/**
	 * Preenche sttModelDir / ttsModelDir sozinho quando estão vazios ou apontam para uma pasta inválida.
	 * Nunca troca uma configuração que já funciona.
	 * Reconhecimento: prefere Parakeet, depois whisper-base, tiny, small (ignora modelos ".en", só inglês).
	 * Voz: prefere Piper pt_BR; senão qualquer modelo válido.
	 * @return true se mudou algo (chamar save())
	 */
	public static boolean autoDetectModels(MobMindConfig cfg, java.util.List<Path> roots) {
		boolean changed = false;
		// Pasta configurada dentro das pastas padrão = gerenciada pelo mod: pode trocar por um modelo melhor
		// (ex.: Whisper → Parakeet depois de rodar o instalador). Pasta escolhida à mão fora delas nunca é trocada.
		boolean sttManaged = isInside(cfg.sttModelDir, roots);
		if (sttKind(cfg) == null || sttManaged) {
			Path found = bestModelDir(roots, true, cfg);
			if (found != null && !found.toString().equals(cfg.sttModelDir)) {
				cfg.sttModelDir = found.toString();
				changed = true;
			}
		}
		if (ttsType(cfg) == null) {
			Path found = bestModelDir(roots, false, cfg);
			if (found != null && !found.toString().equals(cfg.ttsModelDir)) {
				cfg.ttsModelDir = found.toString();
				changed = true;
			}
		}
		return changed;
	}

	private static boolean isInside(String dir, java.util.List<Path> roots) {
		if (dir == null || dir.isBlank()) return false;
		try {
			Path p = Path.of(dir).toAbsolutePath().normalize();
			for (Path r : roots) {
				if (r != null && p.startsWith(r.toAbsolutePath().normalize())) return true;
			}
		} catch (Exception ignored) {}
		return false;
	}

	private static Path bestModelDir(java.util.List<Path> roots, boolean stt, MobMindConfig cfg) {
		Path best = null;
		int bestScore = Integer.MAX_VALUE;
		// Cópia só para testar pastas: a configuração real não é tocada durante a busca
		MobMindConfig probe = new MobMindConfig();
		for (Path root : roots) {
			if (root == null || !Files.isDirectory(root)) continue;
			java.util.List<Path> dirs;
			try (Stream<Path> s = Files.list(root)) {
				dirs = s.filter(Files::isDirectory).sorted().toList();
			} catch (IOException e) {
				continue;
			}
			for (Path d : dirs) {
				String n = d.getFileName().toString().toLowerCase(Locale.ROOT);
				int score;
				if (stt) {
					if (n.endsWith(".en")) continue; // só inglês
					probe.sttModelDir = d.toString();
					String kind = sttKind(probe);
					if (kind == null) continue;
					score = kind.equals("transducer") ? -1   // Parakeet: o mais rápido
							: !kind.equals("whisper") ? 50
							: n.contains("whisper-base") ? 0
							: n.contains("whisper-tiny") ? 1
							: n.contains("whisper-small") ? 2 : 10;
				} else {
					probe.ttsModelDir = d.toString();
					if (ttsType(probe) == null) continue;
					score = n.contains("pt_br") ? 0 : n.contains("pt_") ? 5 : 20;
				}
				if (score < bestScore) {
					bestScore = score;
					best = d;
				}
			}
		}
		return best;
	}

	/** Modelo de reconhecimento pronto (basta para a biblioteca embutida; não precisa do .exe). */
	public static boolean isSttReady(MobMindConfig cfg) {
		return sttKind(cfg) != null;
	}

	/** Modelo + executável sherpa-onnx-offline.exe (caminho alternativo por processo). */
	public static boolean isSttExeReady(MobMindConfig cfg) {
		return sttExe(cfg) != null && sttKind(cfg) != null;
	}

	// ---------- TTS 模型 ----------

	/** 模型类型："kokoro" / "vits" / null（未识别） */
	public static String ttsType(MobMindConfig cfg) {
		if (cfg.ttsModelDir.isBlank()) return null;
		Path dir = Path.of(cfg.ttsModelDir);
		if (!Files.isDirectory(dir)) return null;
		if (Files.isRegularFile(dir.resolve("voices.bin"))) return "kokoro";
		if (firstOnnx(dir) != null && Files.isRegularFile(dir.resolve("tokens.txt"))) return "vits";
		return null;
	}

	public static Path firstOnnx(Path dir) {
		try (Stream<Path> s = Files.list(dir)) {
			return s.filter(p -> p.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".onnx"))
					.findFirst().orElse(null);
		} catch (IOException e) {
			return null;
		}
	}

	public static Path ttsFile(MobMindConfig cfg, String name) {
		Path p = Path.of(cfg.ttsModelDir).resolve(name);
		return Files.isRegularFile(p) ? p : null;
	}

	public static Path ttsDir(MobMindConfig cfg, String name) {
		Path p = Path.of(cfg.ttsModelDir).resolve(name);
		return Files.isDirectory(p) ? p : null;
	}

	/** kokoro 词典列表：lexicon.txt 与 lexicon-*.txt，逗号连接（多语言 kokoro 必需） */
	public static String kokoroLexicons(MobMindConfig cfg) {
		if (cfg.ttsModelDir.isBlank()) return null;
		Path dir = Path.of(cfg.ttsModelDir);
		try (Stream<Path> s = Files.list(dir)) {
			String joined = s.filter(p -> {
						String n = p.getFileName().toString().toLowerCase(Locale.ROOT);
						return n.equals("lexicon.txt") || (n.startsWith("lexicon-") && n.endsWith(".txt"));
					})
					.sorted()
					.map(Path::toString)
					.reduce((a, b) -> a + "," + b)
					.orElse(null);
			return joined;
		} catch (IOException e) {
			return null;
		}
	}

	/** Modelo de voz pronto (basta para a biblioteca embutida; não precisa do .exe). */
	public static boolean isTtsReady(MobMindConfig cfg) {
		return ttsType(cfg) != null;
	}

	/** Modelo + executável sherpa-onnx-offline-tts.exe (caminho alternativo por processo). */
	public static boolean isTtsExeReady(MobMindConfig cfg) {
		return ttsExe(cfg) != null && ttsType(cfg) != null;
	}

	/**
	 * Fork pt-BR: modelos Piper têm uma voz só. Para os mobs não soarem todos iguais,
	 * cada mob ganha uma velocidade de fala um pouco diferente (estável, baseada no nome).
	 * Modelos com várias vozes (kokoro, vctk...) não mudam: já usam vozes diferentes.
	 */
	public static float speedFor(MobMindConfig cfg, String mobKey) {
		float base = (float) cfg.ttsSpeed;
		boolean fewVoices = voiceCount(cfg) <= 1 || ("kokoro".equals(ttsType(cfg)) && isPortugueseClient())
				|| !ptPiperVoices(cfg).isEmpty();
		if (!cfg.ttsVaryPerMob || !fewVoices || mobKey == null) return base;
		float[] factors = {0.88f, 0.94f, 1.0f, 1.06f, 1.12f};
		return base * factors[Math.floorMod(mobKey.hashCode(), factors.length)];
	}

	// ---------- 音色分配 ----------

	/** 可用音色数量：配置覆盖 > 按模型类型推断 */
	public static int voiceCount(MobMindConfig cfg) {
		if (cfg.ttsVoiceCount > 0) return cfg.ttsVoiceCount;
		String type = ttsType(cfg);
		if ("kokoro".equals(type)) return 53; // kokoro-multi-lang-v1_0
		if ("vits".equals(type)) {
			String d = cfg.ttsModelDir.toLowerCase(Locale.ROOT);
			if (d.contains("aishell3")) return 174;
			if (d.contains("vctk")) return 109;
			if (d.contains("theresa")) return 800;
			return 1;
		}
		return 1;
	}

	/** 解析音色池配置，如 "45-52,11" */
	private static int[] parsePool(String pool) {
		if (pool == null || pool.isBlank()) return null;
		try {
			java.util.List<Integer> ids = new java.util.ArrayList<>();
			for (String part : pool.split(",")) {
				part = part.trim();
				if (part.contains("-")) {
					String[] ab = part.split("-");
					int a = Integer.parseInt(ab[0].trim()), b = Integer.parseInt(ab[1].trim());
					for (int i = a; i <= b; i++) ids.add(i);
				} else if (!part.isEmpty()) {
					ids.add(Integer.parseInt(part));
				}
			}
			return ids.isEmpty() ? null : ids.stream().mapToInt(Integer::intValue).toArray();
		} catch (NumberFormatException e) {
			return null;
		}
	}

	/** 可随机分配的音色 ID 列表 */
	public static int[] voicePool(MobMindConfig cfg) {
		int[] custom = parsePool(cfg.ttsVoicePool);
		if (custom != null) return custom;
		// kokoro 多语言模型默认只用中文音色（45-52 = zf/zm 系列），避免英文腔读中文
		if ("kokoro".equals(ttsType(cfg)) && cfg.ttsVoiceCount <= 0) {
			return new int[]{45, 46, 47, 48, 49, 50, 51, 52};
		}
		int count = Math.max(1, voiceCount(cfg));
		int[] all = new int[count];
		for (int i = 0; i < count; i++) all[i] = i;
		return all;
	}

	/** 为一只新生物分配音色 ID */
	public static int assignVoiceId(MobMindConfig cfg) {
		if (cfg.forceTtsVoiceId >= 0) return cfg.forceTtsVoiceId;
		int[] pool = voicePool(cfg);
		return pool[new Random().nextInt(pool.length)];
	}

	/**
	 * 根据当前游戏语言调整实际播放音色。
	 * 英文模式下，若使用默认中文池（45-52）且用户未强制/自定义，则映射到英文音色（0-7）。
	 */
	public static int voiceIdForLocale(int voiceId, MobMindConfig cfg, boolean english) {
		// Fork pt-BR: com Kokoro e jogo em português, cada mob usa uma das 3 vozes brasileiras (estável por mob)
		if (isPortugueseClient() && "kokoro".equals(ttsType(cfg))
				&& cfg.forceTtsVoiceId < 0 && (cfg.ttsVoicePool == null || cfg.ttsVoicePool.isBlank())) {
			return KOKORO_PT_VOICES[Math.floorMod(voiceId, KOKORO_PT_VOICES.length)];
		}
		if (!english) return voiceId;
		if (cfg.forceTtsVoiceId >= 0) return voiceId; // 用户强制，不覆盖
		if (cfg.ttsVoicePool != null && !cfg.ttsVoicePool.isBlank()) return voiceId; // 自定义池，不覆盖
		if (voiceId >= 45 && voiceId <= 52) {
			return (voiceId - 45) % 44; // kokoro 英文音色 0-43
		}
		return voiceId;
	}

	/** 清洗 SenseVoice 输出中的富文本标签，如 <|zh|><|HAPPY|> */
	public static String sanitizeTranscript(String text) {
		if (text == null) return "";
		String t = text.replaceAll("<\\|[^|]*\\|>", "").replaceAll("\\s+", " ").trim();
		// Fork pt-BR: anotações do Whisper como [Música], (risos), [BLANK_AUDIO]
		t = t.replaceAll("[\\[(][^\\])]{0,30}[\\])]", " ").replaceAll("\\s+", " ").trim();
		if (isWhisperHallucination(t)) return "";
		return t;
	}

	/**
	 * Frases que o Whisper "inventa" em silêncio ou ruído (vêm de legendas de vídeos do treino).
	 * Se a transcrição for só isso, é descartada (o jogador vê "não entendi, repita").
	 */
	private static final String[] WHISPER_HALLUCINATIONS = {
			"amara.org", "legendas pela comunidade", "legendado por", "legendas por", "inscreva-se",
			"obrigado por assistir", "obrigada por assistir", "não se esqueça de se inscrever",
			"subtitles by", "thanks for watching", "thank you for watching", "please subscribe"
	};

	static boolean isWhisperHallucination(String t) {
		String lower = t.toLowerCase(Locale.ROOT);
		if (lower.isBlank()) return true;
		for (String h : WHISPER_HALLUCINATIONS) {
			if (lower.contains(h)) return true;
		}
		return false;
	}

	/**
	 * TTS 朗读前的文本清洗：去掉情感标签、动作描述等不该读出来的内容。
	 * 如 "[开心]"、"（生气地说）"、"*叹气*"、残留的 JSON 片段。
	 */
	public static String cleanSpeechText(String text) {
		if (text == null) return "";
		String t = text;
		// 残留 JSON 片段防御：只取 say 字段值
		java.util.regex.Matcher m = java.util.regex.Pattern
				.compile("\"say\"\\s*:\\s*\"([^\"]{1,300})\"").matcher(t);
		if (m.find()) t = m.group(1);
		t = t.replaceAll("<\\|[^|]*\\|>", " ");
		// 去掉 *动作* 描述
		t = t.replaceAll("\\*[^*]{1,30}\\*", " ");
		// 去掉括号内的情绪/语气标注，如 [开心]（叹气）（温柔地说）
		t = t.replaceAll("[\\[\\(（【][^\\]\\)）】]{0,12}(?:说|道|笑|叹|气|开心|难过|生气|害怕|惊讶|平静|好奇|缓和|兴奋|温柔|冷冷|哭|笑)[^\\]\\)）】]{0,8}[\\]\\)）】]", " ");
		// 省略号替换为停顿，避免被音素化成怪音
		// Fork pt-BR: vírgula chinesa só em texto chinês; em português/inglês, vírgula normal
		boolean cjk = t.codePoints().anyMatch(c -> c >= 0x4E00 && c <= 0x9FFF);
		t = t.replaceAll("…{1,}|\\.{3,}", cjk ? "，" : ", ");
		// 去掉 TTS 无法处理的符号
		t = t.replaceAll("[~～#@^_|\\\\/<>【】\\[\\]{}「」『』\"'`]", " ");
		t = t.replaceAll("\\s+", " ").trim();
		// 清洗后为空则回退到去掉标签的原文
		if (t.isEmpty()) {
			t = text.replaceAll("<\\|[^|]*\\|>", " ").replaceAll("[\\[\\]（）()【】*]", " ").replaceAll("\\s+", " ").trim();
		}
		// 没有可朗读的文字内容（中文/字母/数字）则放弃朗读
		if (!t.matches(".*[\\u4e00-\\u9fffA-Za-z0-9].*")) return "";
		// 过长文本截断，控制合成耗时
		if (t.length() > 200) t = t.substring(0, 200);
		return t;
	}
}
