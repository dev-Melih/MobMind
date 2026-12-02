package com.mobmind.client.setup;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mobmind.MobMindMod;
import com.mobmind.client.voice.SherpaLocal;
import com.mobmind.client.voice.TtsPlayer;
import com.mobmind.config.MobMindConfig;
import com.mobmind.voice.LocalVoice;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.util.Util;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.lang.management.ManagementFactory;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.stream.Stream;

/**
 * Fork pt-BR: assistente de instalação dentro do jogo.
 * Confere Ollama, modelo, vozes, placa de vídeo e RAM, e resolve com um clique (baixa, instala, liga).
 * Tudo roda em threads próprias; a tela só lê o estado. Fechar a tela não interrompe um download.
 */
public final class SetupAssistant {
	private SetupAssistant() {}

	public static final String RECOMMENDED_MODEL = "gemma3:4b";
	public static final String LOCAL_ENDPOINT = "http://127.0.0.1:11434/v1";
	private static final String OLLAMA = "http://127.0.0.1:11434";
	private static final String OLLAMA_SITE = "https://ollama.com/download/windows";
	private static final String OLLAMA_SETUP = "https://ollama.com/download/OllamaSetup.exe";
	private static final String IGPU_VAR = "OLLAMA_IGPU_ENABLE";
	private static final String ASR = "https://github.com/k2-fsa/sherpa-onnx/releases/download/asr-models/";
	private static final String TTS = "https://github.com/k2-fsa/sherpa-onnx/releases/download/tts-models/";

	/** Pacotes de voz (os mesmos do instalar-voz-pt.bat). */
	public record VoicePack(String dir, String url, String label) {}
	public static final List<VoicePack> VOICE_PACKS = List.of(
			new VoicePack("sherpa-onnx-nemo-parakeet-tdt-0.6b-v3-int8", ASR + "sherpa-onnx-nemo-parakeet-tdt-0.6b-v3-int8.tar.bz2", "reconhecimento de voz"),
			new VoicePack("vits-piper-pt_BR-faber-medium", TTS + "vits-piper-pt_BR-faber-medium.tar.bz2", "voz faber"),
			new VoicePack("vits-piper-pt_BR-cadu-medium", TTS + "vits-piper-pt_BR-cadu-medium.tar.bz2", "voz cadu"),
			new VoicePack("vits-piper-pt_BR-jeff-medium", TTS + "vits-piper-pt_BR-jeff-medium.tar.bz2", "voz jeff"),
			new VoicePack("vits-piper-pt_BR-miro-high", TTS + "vits-piper-pt_BR-miro-high.tar.bz2", "voz miro"),
			new VoicePack("vits-piper-pt_BR-dii-high", TTS + "vits-piper-pt_BR-dii-high.tar.bz2", "voz dii"));

	// ---------------- estado lido pela tela ----------------

	public enum Status { CHECKING, OK, WARN, MISSING, WORKING, INFO }

	/** Um botão que a tela mostra ao lado de uma etapa. */
	public record Action(String label, Runnable run, boolean enabled) {}

	public static final class Step {
		public final String title;
		private volatile Status status = Status.CHECKING;
		private volatile String detail = "Verificando...";
		private volatile double progress = -1;
		/** Até quando a verificação automática não sobrescreve (para o erro ficar visível). */
		private volatile long holdUntil;

		Step(String title) { this.title = title; }

		public Status status() { return status; }
		public String detail() { return detail; }
		/** 0..1, ou negativo se não há barra. */
		public double progress() { return progress; }

		void set(Status s, String d) {
			status = s; detail = d; progress = -1; VERSION.incrementAndGet();
		}

		void working(String d, double p) {
			status = Status.WORKING; detail = d; progress = p; VERSION.incrementAndGet();
		}
	}

	public static final Step OLLAMA_STEP = new Step("Ollama (programa da IA)");
	public static final Step MODEL = new Step("Modelo de IA");
	public static final Step VOICES = new Step("Voz (ouvir e falar)");
	public static final Step GPU = new Step("Placa de vídeo");
	public static final Step MEMORY = new Step("Memória RAM");
	public static final Step TEST = new Step("Teste final");
	public static final List<Step> STEPS = List.of(OLLAMA_STEP, MODEL, VOICES, GPU, MEMORY, TEST);

	private static final AtomicInteger VERSION = new AtomicInteger();
	private static final AtomicBoolean REFRESHING = new AtomicBoolean();
	/** Etapa ocupada por uma tarefa longa (download, instalação...). Só uma por vez. */
	private static final AtomicReference<Step> JOB = new AtomicReference<>();
	private static volatile boolean cancel;
	private static volatile boolean checkedOnce;

	// fatos coletados na última verificação
	private static volatile boolean ollamaRunning;
	private static volatile Path ollamaApp;
	private static volatile List<String> models = List.of();
	private static volatile List<String> missingPacks = List.of();
	private static volatile SetupLogic.GpuKind gpuKind;
	private static volatile List<String> gpuNames;
	private static volatile String igpuValue;
	private static volatile boolean igpuKnown;

	private static final HttpClient HTTP = HttpClient.newBuilder()
			.connectTimeout(Duration.ofSeconds(3))
			.followRedirects(HttpClient.Redirect.NORMAL)
			.build();

	public static int version() { return VERSION.get(); }
	public static boolean busy() { return JOB.get() != null; }
	public static boolean checkedOnce() { return checkedOnce; }

	public static void cancelJob() {
		if (busy()) cancel = true;
	}

	/** Tudo o essencial pronto: IA respondendo (local ou online) e, no Windows, voz instalada. */
	public static boolean essentialsReady() {
		boolean ai = MODEL.status() == Status.OK;
		boolean voice = VOICES.status() == Status.OK || VOICES.status() == Status.INFO;
		return ai && voice;
	}

	static boolean isWindows() {
		return System.getProperty("os.name", "").toLowerCase(Locale.ROOT).contains("win");
	}

	private static boolean remoteApi(MobMindConfig cfg) {
		return !cfg.isLocalEndpoint() && cfg.apiKey != null && !cfg.apiKey.isBlank();
	}

	// ---------------- verificação ----------------

	/** Confere tudo de novo em segundo plano (ignora se já está conferindo). */
	public static void refresh() {
		refresh(null);
	}

	/** Igual a {@link #refresh()}, e roda {@code after} quando terminar (na thread da verificação). */
	public static void refresh(Runnable after) {
		if (!REFRESHING.compareAndSet(false, true)) return;
		thread("MobMind-Assistente-verifica", () -> {
			try {
				refreshNow();
			} finally {
				REFRESHING.set(false);
			}
			if (after != null) after.run();
		});
	}

	/** Confere tudo na thread atual (bloqueia alguns segundos). */
	public static void refreshNow() {
		safe(OLLAMA_STEP, SetupAssistant::checkOllama);
		safe(MODEL, SetupAssistant::checkModel);
		safe(VOICES, SetupAssistant::checkVoices);
		safe(GPU, SetupAssistant::checkGpu);
		safe(MEMORY, SetupAssistant::checkMemory);
		if (JOB.get() != TEST && (TEST.status() == Status.CHECKING)) {
			TEST.set(Status.INFO, "Quando tudo acima estiver ok, clique em Testar.");
		}
		checkedOnce = true;
		VERSION.incrementAndGet();
	}

	private static void safe(Step step, Job check) {
		if (JOB.get() == step) return; // a tarefa em andamento é quem escreve nessa etapa
		if (System.currentTimeMillis() < step.holdUntil) return; // mostrando um erro ou um cancelamento
		try {
			check.run();
		} catch (Exception e) {
			step.set(Status.WARN, "Não consegui verificar: " + e.getMessage());
		}
	}

	private static void checkOllama() {
		MobMindConfig cfg = MobMindConfig.get();
		String v = ollamaVersion();
		ollamaRunning = v != null;
		ollamaApp = findOllamaApp();
		if (ollamaRunning) {
			OLLAMA_STEP.set(Status.OK, "Rodando (versão " + v + ").");
		} else if (remoteApi(cfg)) {
			OLLAMA_STEP.set(Status.INFO, "Não precisa: você configurou uma IA online.");
		} else if (ollamaApp != null) {
			OLLAMA_STEP.set(Status.MISSING, "Instalado, mas fechado. Clique em Abrir.");
		} else {
			OLLAMA_STEP.set(Status.MISSING, isWindows()
					? "Não instalado. É ele que roda a IA no seu PC (download ~1 GB)."
					: "Não encontrado. Instale pelo site ollama.com e abra.");
		}
	}

	private static void checkModel() throws Exception {
		MobMindConfig cfg = MobMindConfig.get();
		if (remoteApi(cfg)) {
			MODEL.set(Status.OK, "IA online: " + cfg.chatModel + ".");
			return;
		}
		if (!ollamaRunning) {
			MODEL.set(Status.MISSING, "Abra o Ollama primeiro.");
			return;
		}
		List<String> list = listModels();
		models = list;
		boolean changed = false;
		if (!cfg.isLocalEndpoint()) {
			cfg.apiEndpoint = LOCAL_ENDPOINT;
			cfg.apiKey = "";
			changed = true;
		}
		if (!SetupLogic.modelInstalled(list, cfg.chatModel)) {
			if (SetupLogic.modelInstalled(list, RECOMMENDED_MODEL)) {
				cfg.chatModel = RECOMMENDED_MODEL;
				changed = true;
			} else if (!list.isEmpty()) {
				cfg.chatModel = list.get(0);
				changed = true;
			}
		}
		if (changed) {
			MobMindConfig.save();
			MobMindMod.LOGGER.info("[MobMind] Assistente: IA local configurada ({})", cfg.chatModel);
		}
		if (SetupLogic.modelInstalled(list, cfg.chatModel)) {
			boolean rec = SetupLogic.modelInstalled(List.of(cfg.chatModel), RECOMMENDED_MODEL);
			MODEL.set(Status.OK, "Usando " + cfg.chatModel + (rec ? "." : " (o recomendado é " + RECOMMENDED_MODEL + ")."));
		} else {
			MODEL.set(Status.MISSING, "Nenhum modelo baixado. Recomendado: " + RECOMMENDED_MODEL + " (3,3 GB).");
		}
	}

	private static void checkVoices() {
		if (!isWindows()) {
			missingPacks = List.of();
			VOICES.set(Status.INFO, "A voz local só funciona no Windows por enquanto. O chat funciona normal.");
			return;
		}
		Path root = voiceRoot();
		List<String> missing = new ArrayList<>();
		for (VoicePack p : VOICE_PACKS) {
			if (!Files.isRegularFile(root.resolve(p.dir()).resolve("tokens.txt"))) missing.add(p.dir());
		}
		missingPacks = List.copyOf(missing);
		MobMindConfig cfg = MobMindConfig.get();
		if (cfg.autoDetectVoiceModels()) MobMindConfig.save();
		boolean stt = LocalVoice.isSttReady(cfg);
		boolean tts = LocalVoice.isTtsReady(cfg);
		if (stt && tts) {
			int extras = (int) missing.stream().filter(d -> d.startsWith("vits-")).count();
			VOICES.set(Status.OK, extras == 0
					? "Reconhecimento e vozes instalados."
					: "Funcionando. Dá para baixar mais " + extras + " voz(es) para os mobs variarem.");
		} else {
			String falta = !stt && !tts ? "reconhecimento e vozes" : !stt ? "reconhecimento de voz" : "vozes dos mobs";
			VOICES.set(Status.MISSING, "Falta: " + falta + " (download ~800 MB, uma vez só).");
		}
	}

	private static void checkGpu() throws Exception {
		if (!isWindows()) {
			GPU.set(Status.INFO, "Ajuste automático só no Windows.");
			return;
		}
		if (gpuNames == null) {
			String out = run(Duration.ofSeconds(20), "powershell", "-NoProfile", "-Command",
					"(Get-CimInstance Win32_VideoController).Name");
			List<String> names = new ArrayList<>();
			for (String l : out.split("\\R")) if (!l.isBlank()) names.add(l.trim());
			gpuNames = List.copyOf(names);
			gpuKind = SetupLogic.classifyGpus(names);
			MobMindMod.LOGGER.info("[MobMind] Assistente: placas {} -> {}", names, gpuKind);
		}
		String name = gpuNames.isEmpty() ? "?" : gpuNames.get(0);
		switch (gpuKind) {
			case DEDICATED -> GPU.set(Status.OK, "Placa dedicada: o Ollama já usa sozinho.");
			case OTHER -> GPU.set(Status.INFO, "Sem placa compatível (" + name + "): a IA usa o processador.");
			case AMD_INTEGRATED -> {
				if (!igpuKnown) {
					igpuValue = SetupLogic.parseRegValue(
							run(Duration.ofSeconds(10), "reg", "query", "HKCU\\Environment", "/v", IGPU_VAR), IGPU_VAR);
					igpuKnown = true;
				}
				String onGpu = ollamaRunning ? gpuShare() : null;
				if ("1".equals(igpuValue)) {
					GPU.set(Status.OK, "Integrada ligada para a IA" + (onGpu != null ? " (" + onGpu + ")." : "."));
				} else {
					GPU.set(Status.WARN, "A IA usa só o processador. Ligar a integrada costuma deixar as respostas mais rápidas.");
				}
			}
		}
	}

	private static void checkMemory() {
		long total = -1;
		if (ManagementFactory.getOperatingSystemMXBean() instanceof com.sun.management.OperatingSystemMXBean os) {
			total = os.getTotalMemorySize();
		}
		if (total <= 0) {
			MEMORY.set(Status.INFO, "Não consegui ler.");
		} else if (SetupLogic.lowMemory(total)) {
			MEMORY.set(Status.WARN, SetupLogic.humanBytes(total) + ": pouca para IA e Minecraft juntos. Feche outros programas.");
		} else {
			MEMORY.set(Status.OK, SetupLogic.humanBytes(total) + ".");
		}
	}

	// ---------------- botões ----------------

	/** Botões de cada etapa, conforme o estado atual. */
	public static List<Action> actionsFor(Step step) {
		boolean free = !busy();
		List<Action> out = new ArrayList<>();
		if (step == OLLAMA_STEP && step.status() == Status.MISSING) {
			if (ollamaApp != null) {
				out.add(new Action("Abrir", () -> job(OLLAMA_STEP, SetupAssistant::openOllamaJob), free));
			} else if (isWindows()) {
				out.add(new Action("Instalar", () -> job(OLLAMA_STEP, SetupAssistant::installOllamaJob), free));
				out.add(new Action("Site", () -> Util.getPlatform().openUri(OLLAMA_SITE), true));
			} else {
				out.add(new Action("Site", () -> Util.getPlatform().openUri("https://ollama.com/download"), true));
			}
		} else if (step == MODEL && ollamaRunning && !remoteApi(MobMindConfig.get())
				&& !SetupLogic.modelInstalled(models, RECOMMENDED_MODEL)) {
			out.add(new Action("Baixar " + RECOMMENDED_MODEL, () -> job(MODEL, SetupAssistant::pullModelJob), free));
		} else if (step == VOICES && isWindows() && !missingPacks.isEmpty() && step.status() != Status.WORKING) {
			out.add(new Action(step.status() == Status.OK ? "Baixar extras" : "Baixar", () -> job(VOICES, SetupAssistant::voicesJob), free));
		} else if (step == GPU && gpuKind == SetupLogic.GpuKind.AMD_INTEGRATED && step.status() != Status.WORKING) {
			boolean on = "1".equals(igpuValue);
			out.add(new Action(on ? "Desligar" : "Ligar", () -> job(GPU, () -> igpuJob(!on)), free));
		} else if (step == TEST && step.status() != Status.WORKING) {
			out.add(new Action("Testar", () -> job(TEST, SetupAssistant::testJob), free));
		}
		return out;
	}

	private interface Job { void run() throws Exception; }

	private static void job(Step step, Job body) {
		if (!JOB.compareAndSet(null, step)) return;
		cancel = false;
		thread("MobMind-Assistente-tarefa", () -> {
			try {
				body.run();
			} catch (CancelledException e) {
				step.set(Status.WARN, "Cancelado.");
				step.holdUntil = System.currentTimeMillis() + 15_000;
			} catch (Exception e) {
				MobMindMod.LOGGER.warn("[MobMind] Assistente: falhou em '{}'", step.title, e);
				step.set(Status.MISSING, "Deu erro: " + e.getMessage());
				step.holdUntil = System.currentTimeMillis() + 30_000;
			} finally {
				JOB.set(null);
				cancel = false;
				if (step.status() == Status.WORKING) step.set(Status.INFO, "Pronto.");
				refresh();
			}
		});
	}

	private static final class CancelledException extends RuntimeException {
		CancelledException() { super("cancelado"); }
	}

	private static void checkCancel() {
		if (cancel) throw new CancelledException();
	}

	// ---------------- tarefas ----------------

	private static void openOllamaJob() throws Exception {
		OLLAMA_STEP.working("Abrindo o Ollama...", -1);
		startOllama(null);
		if (!waitOllama(OLLAMA_STEP, 30)) throw new IOException("o Ollama não respondeu em 30 s");
		OLLAMA_STEP.set(Status.OK, "Rodando.");
	}

	private static void installOllamaJob() throws Exception {
		Path tmp = Path.of(System.getProperty("java.io.tmpdir"), "OllamaSetup.exe");
		download(OLLAMA_SETUP, tmp, OLLAMA_STEP, "Baixando o instalador do Ollama");
		OLLAMA_STEP.working("Instalador aberto: siga os passos dele.", -1);
		new ProcessBuilder(tmp.toString()).start();
		// Depois de instalar, o Ollama abre sozinho; espera até 10 min
		if (waitOllama(OLLAMA_STEP, 600)) {
			OLLAMA_STEP.set(Status.OK, "Instalado e rodando.");
		} else {
			OLLAMA_STEP.set(Status.WARN, "Terminou a instalação? Clique em Verificar de novo.");
		}
	}

	private static void pullModelJob() throws Exception {
		MODEL.working("Pedindo " + RECOMMENDED_MODEL + " ao Ollama...", -1);
		JsonObject body = new JsonObject();
		body.addProperty("model", RECOMMENDED_MODEL);
		HttpRequest req = HttpRequest.newBuilder(URI.create(OLLAMA + "/api/pull"))
				.header("Content-Type", "application/json")
				.POST(HttpRequest.BodyPublishers.ofString(body.toString()))
				.build();
		HttpResponse<Stream<String>> resp = HTTP.send(req, HttpResponse.BodyHandlers.ofLines());
		boolean ok = false;
		try (Stream<String> lines = resp.body()) {
			for (String line : (Iterable<String>) lines::iterator) {
				checkCancel();
				if (line.isBlank()) continue;
				JsonObject o = JsonParser.parseString(line).getAsJsonObject();
				if (o.has("error")) throw new IOException(o.get("error").getAsString());
				String status = o.has("status") ? o.get("status").getAsString() : "";
				if ("success".equals(status)) { ok = true; break; }
				long total = o.has("total") ? o.get("total").getAsLong() : 0;
				long done = o.has("completed") ? o.get("completed").getAsLong() : 0;
				if (total > 50L * 1024 * 1024) {
					MODEL.working("Baixando " + RECOMMENDED_MODEL + ": " + SetupLogic.humanBytes(done)
							+ " de " + SetupLogic.humanBytes(total), SetupLogic.fraction(done, total));
				} else if (status.startsWith("verifying") || status.startsWith("writing")) {
					MODEL.working("Conferindo o download...", -1);
				}
			}
		}
		if (!ok) throw new IOException("o download parou no meio (dá para continuar de onde parou)");
		MobMindConfig cfg = MobMindConfig.get();
		cfg.chatModel = RECOMMENDED_MODEL;
		if (!cfg.isLocalEndpoint()) {
			cfg.apiEndpoint = LOCAL_ENDPOINT;
			cfg.apiKey = "";
		}
		MobMindConfig.save();
		MODEL.set(Status.OK, "Usando " + RECOMMENDED_MODEL + ".");
	}

	private static void voicesJob() throws Exception {
		Path root = voiceRoot();
		Files.createDirectories(root);
		List<VoicePack> todo = VOICE_PACKS.stream().filter(p -> missingPacks.contains(p.dir())).toList();
		int i = 0;
		for (VoicePack p : todo) {
			i++;
			String prefix = "(" + i + "/" + todo.size() + ") ";
			Path dir = root.resolve(p.dir());
			if (Files.isDirectory(dir)) deleteTree(dir); // sobrou de uma extração pela metade
			Path archive = root.resolve(p.dir() + ".tar.bz2");
			if (!Files.isRegularFile(archive)) download(p.url(), archive, VOICES, prefix + "Baixando " + p.label());
			VOICES.working(prefix + "Extraindo " + p.label() + "...", -1);
			extract(archive, root);
			if (!Files.isRegularFile(dir.resolve("tokens.txt"))) {
				Files.deleteIfExists(archive); // provavelmente corrompido: baixa de novo na próxima
				throw new IOException("não consegui extrair " + p.label());
			}
			Files.deleteIfExists(archive);
		}
		MobMindConfig cfg = MobMindConfig.get();
		if (cfg.autoDetectVoiceModels()) MobMindConfig.save();
		SherpaLocal.prewarm(cfg);
		VOICES.set(Status.OK, "Reconhecimento e vozes instalados.");
	}

	private static void igpuJob(boolean enable) throws Exception {
		GPU.working(enable ? "Ligando a placa integrada para a IA..." : "Desligando a placa integrada da IA...", -1);
		String value = enable ? "'1'" : "$null";
		run(Duration.ofSeconds(20), "powershell", "-NoProfile", "-Command",
				"[Environment]::SetEnvironmentVariable('" + IGPU_VAR + "'," + value + ",'User')");
		igpuValue = enable ? "1" : null;
		igpuKnown = true;
		GPU.working("Reiniciando o Ollama para valer...", -1);
		stopOllama();
		Thread.sleep(1500);
		startOllama(enable);
		if (!waitOllama(GPU, 40)) throw new IOException("o Ollama não voltou; abra ele pelo menu Iniciar");
		ollamaRunning = true;
		GPU.set(Status.OK, enable ? "Ligada. Clique em Testar para ver a diferença." : "Desligada: a IA usa só o processador.");
	}

	private static void testJob() throws Exception {
		MobMindConfig cfg = MobMindConfig.get();
		StringBuilder result = new StringBuilder();
		if (cfg.isLocalEndpoint() && ollamaRunning && SetupLogic.modelInstalled(models, cfg.chatModel)) {
			TEST.working("Perguntando à IA (a primeira vez carrega o modelo e demora)...", -1);
			JsonObject body = new JsonObject();
			body.addProperty("model", cfg.chatModel);
			body.addProperty("stream", false);
			body.addProperty("keep_alive", cfg.ollamaKeepAlive);
			com.google.gson.JsonArray msgs = new com.google.gson.JsonArray();
			JsonObject m = new JsonObject();
			m.addProperty("role", "user");
			m.addProperty("content", "Responda só com a palavra: pronto");
			msgs.add(m);
			body.add("messages", msgs);
			JsonObject opts = new JsonObject();
			opts.addProperty("num_predict", 8);
			body.add("options", opts);
			long t0 = System.currentTimeMillis();
			HttpResponse<String> resp = HTTP.send(HttpRequest.newBuilder(URI.create(OLLAMA + "/api/chat"))
					.timeout(Duration.ofMinutes(4))
					.header("Content-Type", "application/json")
					.POST(HttpRequest.BodyPublishers.ofString(body.toString()))
					.build(), HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
			if (resp.statusCode() != 200) throw new IOException("a IA respondeu com erro " + resp.statusCode());
			double s = (System.currentTimeMillis() - t0) / 1000.0;
			result.append(String.format(Locale.ROOT, "IA ok em %.1f s", s).replace('.', ','));
			String share = gpuShare();
			if (share != null) result.append(" (").append(share).append(")");
			result.append(". ");
		} else if (remoteApi(cfg)) {
			result.append("IA online configurada. ");
		} else {
			result.append("IA ainda não está pronta. ");
		}
		checkCancel();
		if (isWindows() && LocalVoice.isTtsReady(cfg) && SherpaLocal.isTtsAvailable(cfg)) {
			TEST.working("Testando a voz...", -1);
			var audio = SherpaLocal.synth(cfg, 0, "Olá! Tudo pronto para a gente conversar.");
			if (audio != null && audio.getSamples().length > 0) {
				TtsPlayer.play(audio.getSamples(), audio.getSampleRate());
				result.append("Voz ok (ouviu?).");
			} else {
				result.append("A voz falhou; veja o log.");
			}
		}
		TEST.set(result.indexOf("ainda não") >= 0 ? Status.WARN : Status.OK, result.toString().trim());
	}

	// ---------------- Ollama ----------------

	private static String ollamaVersion() {
		try {
			HttpResponse<String> r = HTTP.send(HttpRequest.newBuilder(URI.create(OLLAMA + "/api/version"))
					.timeout(Duration.ofSeconds(2)).GET().build(), HttpResponse.BodyHandlers.ofString());
			if (r.statusCode() != 200) return null;
			JsonObject o = JsonParser.parseString(r.body()).getAsJsonObject();
			return o.has("version") ? o.get("version").getAsString() : "?";
		} catch (Exception e) {
			return null;
		}
	}

	private static List<String> listModels() throws Exception {
		HttpResponse<String> r = HTTP.send(HttpRequest.newBuilder(URI.create(OLLAMA + "/api/tags"))
				.timeout(Duration.ofSeconds(5)).GET().build(), HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
		List<String> out = new ArrayList<>();
		JsonObject o = JsonParser.parseString(r.body()).getAsJsonObject();
		if (o.has("models")) {
			for (var e : o.getAsJsonArray("models")) out.add(e.getAsJsonObject().get("name").getAsString());
		}
		return out;
	}

	/** "100% na placa" a partir de /api/ps (só quando o modelo está carregado). */
	private static String gpuShare() {
		try {
			HttpResponse<String> r = HTTP.send(HttpRequest.newBuilder(URI.create(OLLAMA + "/api/ps"))
					.timeout(Duration.ofSeconds(2)).GET().build(), HttpResponse.BodyHandlers.ofString());
			JsonObject o = JsonParser.parseString(r.body()).getAsJsonObject();
			if (!o.has("models") || o.getAsJsonArray("models").isEmpty()) return null;
			JsonObject m = o.getAsJsonArray("models").get(0).getAsJsonObject();
			long size = m.has("size") ? m.get("size").getAsLong() : 0;
			long vram = m.has("size_vram") ? m.get("size_vram").getAsLong() : 0;
			if (size <= 0) return null;
			long pct = Math.round(100.0 * vram / size);
			return pct <= 0 ? "modelo no processador" : pct + "% do modelo na placa";
		} catch (Exception e) {
			return null;
		}
	}

	private static Path findOllamaApp() {
		if (!isWindows()) return null;
		List<Path> candidates = new ArrayList<>();
		String local = System.getenv("LOCALAPPDATA");
		if (local != null) candidates.add(Path.of(local, "Programs", "Ollama", "ollama app.exe"));
		String pf = System.getenv("ProgramFiles");
		if (pf != null) candidates.add(Path.of(pf, "Ollama", "ollama app.exe"));
		for (Path p : candidates) if (Files.isRegularFile(p)) return p;
		return null;
	}

	/**
	 * Abre o Ollama solto do Minecraft (via Start-Process), para ele não fechar junto com o jogo.
	 * @param igpu null = não mexe; true/false = já abre com a variável ligada/desligada (sem esperar o Windows propagar).
	 */
	private static void startOllama(Boolean igpu) throws IOException {
		Path app = findOllamaApp();
		if (app == null) throw new IOException("não achei o Ollama instalado");
		ProcessBuilder pb = new ProcessBuilder("powershell", "-NoProfile", "-Command",
				"Start-Process -FilePath " + SetupLogic.psQuote(app.toString()));
		if (igpu != null) {
			if (igpu) pb.environment().put(IGPU_VAR, "1");
			else pb.environment().remove(IGPU_VAR);
		}
		pb.redirectErrorStream(true).redirectOutput(ProcessBuilder.Redirect.DISCARD).start();
	}

	private static void stopOllama() {
		try {
			run(Duration.ofSeconds(15), "taskkill", "/F", "/IM", "ollama app.exe");
			run(Duration.ofSeconds(15), "taskkill", "/F", "/IM", "ollama.exe");
		} catch (Exception e) {
			MobMindMod.LOGGER.debug("[MobMind] taskkill: {}", e.getMessage());
		}
	}

	private static boolean waitOllama(Step step, int seconds) throws InterruptedException {
		long end = System.currentTimeMillis() + seconds * 1000L;
		while (System.currentTimeMillis() < end) {
			checkCancel();
			if (ollamaVersion() != null) {
				ollamaRunning = true;
				return true;
			}
			Thread.sleep(1000);
		}
		return false;
	}

	// ---------------- arquivos ----------------

	public static Path voiceRoot() {
		return LocalVoice.defaultModelRoots(FabricLoader.getInstance().getGameDir()).get(0);
	}

	private static void download(String url, Path dest, Step step, String label) throws Exception {
		HttpResponse<InputStream> resp = HTTP.send(HttpRequest.newBuilder(URI.create(url)).GET().build(),
				HttpResponse.BodyHandlers.ofInputStream());
		if (resp.statusCode() != 200) {
			resp.body().close();
			throw new IOException("download falhou (HTTP " + resp.statusCode() + ")");
		}
		long total = resp.headers().firstValueAsLong("content-length").orElse(-1);
		Path part = dest.resolveSibling(dest.getFileName() + ".part");
		long done = 0;
		long lastUi = 0;
		try (InputStream in = resp.body(); OutputStream out = Files.newOutputStream(part)) {
			byte[] buf = new byte[1 << 16];
			int n;
			while ((n = in.read(buf)) > 0) {
				if (cancel) throw new CancelledException();
				out.write(buf, 0, n);
				done += n;
				long now = System.currentTimeMillis();
				if (now - lastUi > 250) {
					lastUi = now;
					step.working(label + ": " + SetupLogic.humanBytes(done)
							+ (total > 0 ? " de " + SetupLogic.humanBytes(total) : ""), SetupLogic.fraction(done, total));
				}
			}
		} catch (Exception e) {
			Files.deleteIfExists(part);
			throw e;
		}
		if (total > 0 && done != total) {
			Files.deleteIfExists(part);
			throw new IOException("download incompleto");
		}
		Files.move(part, dest, StandardCopyOption.REPLACE_EXISTING);
	}

	/** Extrai .tar.bz2 com o tar do Windows; se não der, 7-Zip ou WinRAR. */
	private static void extract(Path archive, Path destDir) throws Exception {
		String sysRoot = System.getenv().getOrDefault("SystemRoot", "C:\\Windows");
		Path tar = Path.of(sysRoot, "System32", "tar.exe");
		if (Files.isRegularFile(tar) && exit(Duration.ofMinutes(15), tar.toString(), "-xf", archive.toString(), "-C", destDir.toString()) == 0) {
			return;
		}
		for (String pf : new String[]{System.getenv("ProgramFiles"), System.getenv("ProgramFiles(x86)")}) {
			if (pf == null) continue;
			Path seven = Path.of(pf, "7-Zip", "7z.exe");
			if (Files.isRegularFile(seven)) {
				exit(Duration.ofMinutes(15), seven.toString(), "x", "-y", "-o" + destDir, archive.toString());
				String name = archive.getFileName().toString();
				Path innerTar = destDir.resolve(name.substring(0, name.length() - ".bz2".length()));
				if (Files.isRegularFile(innerTar)) {
					int code = exit(Duration.ofMinutes(15), seven.toString(), "x", "-y", "-o" + destDir, innerTar.toString());
					Files.deleteIfExists(innerTar);
					if (code == 0) return;
				}
			}
			Path rar = Path.of(pf, "WinRAR", "WinRAR.exe");
			if (Files.isRegularFile(rar)
					&& exit(Duration.ofMinutes(15), rar.toString(), "x", "-ibck", "-y", archive.toString(), destDir + "\\") == 0) {
				return;
			}
		}
		throw new IOException("o Windows não conseguiu extrair (.tar.bz2). Instale o 7-Zip e tente de novo");
	}

	private static void deleteTree(Path dir) throws IOException {
		try (Stream<Path> s = Files.walk(dir)) {
			for (Path p : s.sorted(Comparator.reverseOrder()).toList()) Files.deleteIfExists(p);
		}
	}

	// ---------------- processos ----------------

	private static String run(Duration timeout, String... cmd) throws Exception {
		Process p = new ProcessBuilder(cmd).redirectErrorStream(true).start();
		byte[] out;
		try (InputStream in = p.getInputStream()) {
			out = in.readAllBytes();
		}
		if (!p.waitFor(timeout.toMillis(), TimeUnit.MILLISECONDS)) {
			p.destroyForcibly();
			throw new IOException("comando demorou demais: " + cmd[0]);
		}
		return new String(out, java.nio.charset.Charset.defaultCharset());
	}

	private static int exit(Duration timeout, String... cmd) throws Exception {
		Process p = new ProcessBuilder(cmd).redirectErrorStream(true).redirectOutput(ProcessBuilder.Redirect.DISCARD).start();
		long end = System.currentTimeMillis() + timeout.toMillis();
		while (!p.waitFor(500, TimeUnit.MILLISECONDS)) {
			if (cancel || System.currentTimeMillis() > end) {
				p.destroyForcibly();
				if (cancel) throw new CancelledException();
				throw new IOException("demorou demais: " + Path.of(cmd[0]).getFileName());
			}
		}
		return p.exitValue();
	}

	private static void thread(String name, Runnable r) {
		Thread t = new Thread(r, name);
		t.setDaemon(true);
		t.start();
	}
}
