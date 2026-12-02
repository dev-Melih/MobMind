package com.mobmind.ai;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mobmind.MobMindMod;
import com.mobmind.config.MobMindConfig;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.UUID;

/**
 * OpenAI 兼容 API 客户端：聊天补全、语音识别（STT）、语音合成（TTS）。
 * 所有方法均为阻塞式，必须在异步线程中调用。
 */
public final class OpenAiClient {
	private static final HttpClient CLIENT = HttpClient.newBuilder()
			.connectTimeout(Duration.ofSeconds(15))
			.build();
	private static final Duration TIMEOUT = Duration.ofSeconds(180); // 本地大模型首次加载慢，延长到3分钟

	private OpenAiClient() {}

	public record ChatMessage(String role, String content) {}

	/** Chat completion, returns assistant text */
	public static String chat(MobMindConfig cfg, List<ChatMessage> messages) throws IOException, InterruptedException {
		return chat(cfg, messages, false);
	}

	/**
	 * @param compactPt fork pt-BR: formato de resposta sem "barter" (a troca é lida da fala do jogador),
	 *                  o que poupa ~10 tokens gerados por resposta e evita trocas inventadas pelo modelo
	 */
	public static String chat(MobMindConfig cfg, List<ChatMessage> messages, boolean compactPt) throws IOException, InterruptedException {
		// 本地 Ollama 端点：使用原生 /api/chat，而非 OpenAI 兼容端点 /v1/chat/completions。
		// 原因：Ollama 0.32.x 的 OpenAI 兼容端点不识别 think:false 参数，导致思考模型(qwen3.5等)
		// 继续在 reasoning 字段思考耗尽 max_tokens，content 为空（"空白未响应"主因）。
		// 原生 /api/chat 端点完整支持 think、keep_alive、options 参数。
		if (cfg.isLocalEndpoint()) {
			return chatOllamaNative(cfg, messages, compactPt);
		}
		return chatOpenAi(cfg, messages);
	}

	/**
	 * Ollama 原生 /api/chat 端点：真正支持 think:false、keep_alive、options 等参数。
	 * 响应格式：{"message":{"role":"assistant","content":"..."},"done":true,"done_reason":"stop"}
	 */
	private static String chatOllamaNative(MobMindConfig cfg, List<ChatMessage> messages, boolean compactPt) throws IOException, InterruptedException {
		JsonObject body = new JsonObject();
		body.addProperty("model", cfg.chatModel);
		body.addProperty("stream", false);
		// 关键：禁用思考模式，否则 qwen3/gemma4 等模型会把 token 全用在 reasoning 上导致 content 为空
		body.addProperty("think", false);
		// Fork pt-BR: força o modelo a gerar JSON válido (ajuda muito modelos pequenos de 1B–3B)
		if (cfg.ollamaJsonMode) {
			// Formato obrigatório (structured output): say/mood/action/friendship sempre presentes,
			// say nunca vazio. Antes, com "json" simples, o modelo às vezes devolvia só "{}".
			body.add("format", replySchema(compactPt));
		}
		// 模型加载后在内存中保持30分钟，避免 Ollama 默认5分钟空闲后卸载导致下次请求冷启动（"时好时坏"主因）
		body.addProperty("keep_alive", cfg.ollamaKeepAlive == null || cfg.ollamaKeepAlive.isBlank() ? "30m" : cfg.ollamaKeepAlive);

		// Ollama 原生 options：比 max_tokens 更底层，num_predict 限制生成长度，num_ctx 上下文窗口
		JsonObject options = new JsonObject();
		options.addProperty("temperature", cfg.temperature);
		options.addProperty("num_predict", cfg.maxTokens);
		// Contexto menor = menos RAM e menos trabalho por pedido (padrão 4096; o original era 8192)
		options.addProperty("num_ctx", Math.max(1024, cfg.ollamaContextSize));
		body.add("options", options);

		JsonArray arr = new JsonArray();
		for (ChatMessage m : messages) {
			JsonObject o = new JsonObject();
			o.addProperty("role", m.role());
			o.addProperty("content", m.content());
			arr.add(o);
		}
		body.add("messages", arr);
		logPrefixFingerprint(messages);

		// 构造原生端点 URL：从归一化端点 http://127.0.0.1:11434/v1 去掉 /v1 得到 http://127.0.0.1:11434
		String base = cfg.normalizedEndpoint();
		String nativeUrl = base;
		if (nativeUrl.endsWith("/v1")) {
			nativeUrl = nativeUrl.substring(0, nativeUrl.length() - 3);
		}
		nativeUrl = nativeUrl + "/api/chat";

		HttpRequest req = HttpRequest.newBuilder()
				.uri(URI.create(nativeUrl))
				.timeout(TIMEOUT)
				.header("Content-Type", "application/json")
				.POST(HttpRequest.BodyPublishers.ofString(body.toString(), StandardCharsets.UTF_8))
				.build();

		long t0 = System.currentTimeMillis();
		HttpResponse<String> resp = sendTracked(req);
		// Fork pt-BR: modelos sem modo de pensamento (gemma3, llama...) podem recusar o campo "think": tenta sem ele
		if (resp.statusCode() / 100 != 2 && resp.body() != null && resp.body().toLowerCase().contains("think")) {
			body.remove("think");
			MobMindMod.LOGGER.info("[MobMind] Modelo {} não aceita \"think\"; repetindo sem esse campo", cfg.chatModel);
			req = HttpRequest.newBuilder()
					.uri(URI.create(nativeUrl))
					.timeout(TIMEOUT)
					.header("Content-Type", "application/json")
					.POST(HttpRequest.BodyPublishers.ofString(body.toString(), StandardCharsets.UTF_8))
					.build();
			resp = CLIENT.send(req, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
		}
		long dt = System.currentTimeMillis() - t0;

		if (resp.statusCode() / 100 != 2) {
			MobMindMod.LOGGER.warn("[MobMind] Ollama native API HTTP {} body: {}", resp.statusCode(), resp.body());
			throw new IOException("Ollama API error HTTP " + resp.statusCode() + ": " + truncate(resp.body()));
		}
		String respBody = resp.body();
		MobMindMod.LOGGER.info("[MobMind] Ollama native response {}ms, body length={}", dt, respBody == null ? 0 : respBody.length());
		if (respBody == null || respBody.isBlank()) {
			throw new IOException("Empty response from Ollama. Check if Ollama is running on localhost:11434");
		}

		JsonObject json;
		try {
			json = JsonParser.parseString(respBody).getAsJsonObject();
		} catch (Exception e) {
			MobMindMod.LOGGER.warn("[MobMind] Failed to parse Ollama JSON, first 500 chars: {}", respBody.length() > 500 ? respBody.substring(0, 500) : respBody);
			throw new IOException("Non-JSON response from Ollama: " + truncate(respBody));
		}

		// Ollama 错误字段 {"error":"..."}
		if (json.has("error")) {
			String errMsg = json.get("error").isJsonObject()
					? (json.get("error").getAsJsonObject().has("message") ? json.get("error").getAsJsonObject().get("message").getAsString() : truncate(respBody))
					: json.get("error").getAsString();
			MobMindMod.LOGGER.warn("[MobMind] Ollama returned error: {}", errMsg);
			throw new IOException("Ollama error: " + errMsg);
		}

		// 原生响应：{"message":{"role":"assistant","content":"..."},"done":true,"done_reason":"stop"}
		if (!json.has("message")) {
			MobMindMod.LOGGER.warn("[MobMind] No message in Ollama response. Keys: {}, body: {}", json.keySet(), truncate(respBody));
			throw new IOException("No message in Ollama response. Response: " + truncate(respBody));
		}
		JsonObject msg = json.getAsJsonObject("message");
		String content = msg.has("content") && !msg.get("content").isJsonNull() ? msg.get("content").getAsString() : "";

		logOllamaMetrics(json, dt);

		// done_reason: "stop"=正常结束, "length"=达到num_predict上限被截断
		String doneReason = json.has("done_reason") && !json.get("done_reason").isJsonNull() ? json.get("done_reason").getAsString() : "";

		if (content.isBlank()) {
			// think:false 生效时不会有 reasoning；如果 content 仍为空且 done_reason=length，
			// 说明旧版 Ollama 不支持 think 参数，模型仍在思考并耗尽 token
			if ("length".equals(doneReason)) {
				MobMindMod.LOGGER.warn("[MobMind] Ollama done_reason=length, content empty. Model may be thinking model not honoring think:false. Body: {}", truncate(respBody));
				throw new IOException("Model hit token limit with empty content. The model '" + cfg.chatModel
						+ "' may be a thinking model (e.g. qwen3.5) whose think:false is not honored by your Ollama version. "
						+ "Try: 1) run 'ollama list' and switch to a non-thinking model like qwen2.5:7b, 2) update Ollama to latest, 3) increase max_tokens in settings (Ctrl+K).");
			}
			MobMindMod.LOGGER.warn("[MobMind] Ollama content empty. Full body: {}", respBody.length() > 2000 ? respBody.substring(0, 2000) + "..." : respBody);
			throw new IOException("Empty content from Ollama. Check model name '" + cfg.chatModel + "' (run 'ollama list' to verify). Response: " + truncate(respBody));
		}

		// 如果 think:false 没完全生效，content 里可能残留 <think>...</think> 标签，需要清理
		content = stripThinkTags(content);

		return content;
	}

	/** Esquema JSON da resposta do mob (Ollama "structured outputs"). bargain/barter são opcionais. */
	private static JsonObject replySchema(boolean compactPt) {
		JsonObject str = new JsonObject();
		str.addProperty("type", "string");
		JsonObject say = new JsonObject();
		say.addProperty("type", "string");
		say.addProperty("minLength", 1);
		// Fork pt-BR: limite duro só contra respostas enormes (o tamanho normal é guiado pelo prompt);
		// 450 caracteres cabem 4–5 frases, o bastante para explicar algo quando o jogador pede
		if (compactPt) say.addProperty("maxLength", 450);
		JsonObject action = new JsonObject();
		action.addProperty("type", "string");
		JsonArray actions = new JsonArray();
		for (String a : new String[]{"none", "calm", "follow", "stay", "flee", "gift", "attack", "help"}) actions.add(a);
		action.add("enum", actions);
		JsonObject friendship = new JsonObject();
		friendship.addProperty("type", "integer");
		if (compactPt) {
			// Fork pt-BR: é a MUDANÇA da amizade; sem limite o modelo escrevia o total (45, 80, 88)
			friendship.addProperty("minimum", -10);
			friendship.addProperty("maximum", 10);
		}
		JsonObject anyObj = new JsonObject();
		JsonArray types = new JsonArray();
		types.add("object");
		types.add("null");
		anyObj.add("type", types);

		JsonObject props = new JsonObject();
		if (compactPt) {
			// Fork pt-BR: decide ANTES de falar (nada, presente ou troca); a fala vem depois, de acordo
			// com a decisão. Sem isso o modelo falava uma coisa e preenchia o acordo com outra.
			JsonObject decision = new JsonObject();
			decision.addProperty("type", "string");
			JsonArray kinds = new JsonArray();
			for (String k : new String[]{"none", "gift", "trade"}) kinds.add(k);
			decision.add("enum", kinds);
			props.add("decision", decision);
		}
		props.add("say", say);
		props.add("mood", str);
		props.add("action", action);
		props.add("friendship", friendship);
		props.add("bargain", anyObj);
		if (!compactPt) props.add("barter", anyObj);
		if (compactPt) {
			// Fork pt-BR: a própria IA diz o que dá e o que pede em troca (sem adivinhar pela fala)
			JsonObject integer = new JsonObject();
			integer.addProperty("type", "integer");
			JsonObject dealProps = new JsonObject();
			// nomes dizem QUEM entrega (com "give/get" o modelo invertia quem dá o quê)
			dealProps.add("mob_gives", str);
			dealProps.add("mob_count", integer);
			dealProps.add("player_gives", str);
			dealProps.add("player_count", integer);
			JsonObject deal = new JsonObject();
			deal.addProperty("type", "object");
			deal.add("properties", dealProps);
			JsonArray dealReq = new JsonArray();
			dealReq.add("mob_gives");
			dealReq.add("mob_count");
			deal.add("required", dealReq);
			deal.addProperty("additionalProperties", false);
			props.add("deal", deal);
		}

		JsonObject schema = new JsonObject();
		schema.addProperty("type", "object");
		schema.add("properties", props);
		JsonArray required = new JsonArray();
		if (compactPt) required.add("decision");
		for (String r : new String[]{"say", "mood", "action", "friendship"}) required.add(r);
		schema.add("required", required);
		if (compactPt) schema.addProperty("additionalProperties", false);
		return schema;
	}

	/**
	 * Registra no log onde o tempo foi gasto, a partir dos campos que o Ollama devolve:
	 * - leitura do pedido (prompt_eval): quantos tokens o modelo leu e a velocidade
	 * - geração (eval): quantos tokens escreveu e a velocidade
	 * - carregamento (load): tempo para carregar o modelo na memória (alto = modelo foi descarregado)
	 * Tokens lidos baixos em pedidos seguidos ao mesmo mob indicam que o cache do Ollama funcionou.
	 */
	private static void logOllamaMetrics(JsonObject json, long totalMs) {
		try {
			long promptTokens = longField(json, "prompt_eval_count");
			long cachedTokens = longField(json, "prompt_eval_cached_count");
			long promptNs = longField(json, "prompt_eval_duration");
			long genTokens = longField(json, "eval_count");
			long genNs = longField(json, "eval_duration");
			long loadNs = longField(json, "load_duration");
			// Ollama recente: prompt_eval_count = pedido inteiro; prompt_eval_cached_count = parte reaproveitada do cache
			long readTokens = Math.max(0, promptTokens - cachedTokens);
			MobMindMod.LOGGER.info("[MobMind][perf] total={}ms | load={}ms | leitura: {} tokens ({} do cache, {} lidos) em {}ms ({} t/s) | geracao: {} tokens em {}ms ({} t/s)",
					totalMs, loadNs / 1_000_000,
					promptTokens, cachedTokens, readTokens, promptNs / 1_000_000, rate(readTokens, promptNs),
					genTokens, genNs / 1_000_000, rate(genTokens, genNs));
		} catch (Exception ignored) {
			// métricas são só informativas
		}
	}

	// ---------- Fork pt-BR: resumo de conversa (texto livre, curto) ----------

	/** Pede ao Ollama um texto curto sem formato JSON (usado para resumir conversas antigas). */
	public static String summarize(MobMindConfig cfg, String prompt) throws IOException, InterruptedException {
		return nativeChat(cfg, null, prompt, 0.3, 80);
	}

	/**
	 * Fork pt-BR: "aquece" a IA local ao entrar no mundo: carrega o modelo na memória e deixa as
	 * regras (o começo fixo de todo pedido) já lidas no cache. Sem isso a primeira fala levava
	 * ~90 s (21 s carregando o modelo + 55 s lendo o pedido inteiro).
	 */
	public static void warmUp(MobMindConfig cfg, String systemPrefix) throws IOException, InterruptedException {
		nativeChat(cfg, systemPrefix, "oi", 0.0, 1);
	}

	/** Pedido simples ao /api/chat do Ollama (sem formato JSON). */
	private static String nativeChat(MobMindConfig cfg, String system, String user, double temperature, int numPredict)
			throws IOException, InterruptedException {
		JsonObject body = new JsonObject();
		body.addProperty("model", cfg.chatModel);
		body.addProperty("stream", false);
		body.addProperty("think", false);
		body.addProperty("keep_alive", cfg.ollamaKeepAlive == null || cfg.ollamaKeepAlive.isBlank() ? "30m" : cfg.ollamaKeepAlive);
		JsonObject options = new JsonObject();
		options.addProperty("temperature", temperature);
		options.addProperty("num_predict", numPredict);
		options.addProperty("num_ctx", Math.max(1024, cfg.ollamaContextSize));
		body.add("options", options);
		JsonArray arr = new JsonArray();
		if (system != null) {
			JsonObject sys = new JsonObject();
			sys.addProperty("role", "system");
			sys.addProperty("content", system);
			arr.add(sys);
		}
		JsonObject msg = new JsonObject();
		msg.addProperty("role", "user");
		msg.addProperty("content", user);
		arr.add(msg);
		body.add("messages", arr);
		String url = cfg.normalizedEndpoint();
		if (url.endsWith("/v1")) url = url.substring(0, url.length() - 3);
		url = url + "/api/chat";
		HttpResponse<String> resp = sendTracked(HttpRequest.newBuilder().uri(URI.create(url)).timeout(TIMEOUT)
				.header("Content-Type", "application/json")
				.POST(HttpRequest.BodyPublishers.ofString(body.toString(), StandardCharsets.UTF_8)).build());
		if (resp.statusCode() / 100 != 2 && resp.body() != null && resp.body().toLowerCase().contains("think")) {
			body.remove("think");
			resp = sendTracked(HttpRequest.newBuilder().uri(URI.create(url)).timeout(TIMEOUT)
					.header("Content-Type", "application/json")
					.POST(HttpRequest.BodyPublishers.ofString(body.toString(), StandardCharsets.UTF_8)).build());
		}
		if (resp.statusCode() / 100 != 2) throw new IOException("HTTP " + resp.statusCode());
		JsonObject json = JsonParser.parseString(resp.body()).getAsJsonObject();
		if (!json.has("message")) return null;
		return stripThinkTags(json.getAsJsonObject("message").get("content").getAsString());
	}

	// ---------- Fork pt-BR: fala do jogador interrompe evento automático ----------

	/** Marca a thread atual como evento automático (comentário espontâneo de um mob). */
	public static final ThreadLocal<Boolean> AUTO_EVENT = ThreadLocal.withInitial(() -> false);
	private static volatile java.util.concurrent.CompletableFuture<HttpResponse<String>> autoInFlight;

	/**
	 * Envia o pedido. Se for evento automático, guarda a referência para poder cancelar:
	 * quando o jogador começa a falar, o comentário automático é abortado (o Ollama para de gerar
	 * quando a conexão cai) e a IA fica livre para a fala do jogador na hora.
	 */
	/** Fork pt-BR: conversa (mob:jogador) do pedido desta thread; permite refazer o pedido com a fala nova. */
	public static final ThreadLocal<String> CONVERSATION = new ThreadLocal<>();
	private static final java.util.Map<String, java.util.concurrent.CompletableFuture<HttpResponse<String>>> CONVERSATION_IN_FLIGHT =
			new java.util.concurrent.ConcurrentHashMap<>();

	/** O pedido foi cancelado para ser refeito junto com uma fala nova do jogador (não é erro). */
	public static final class ConversationRestarted extends IOException {
		public ConversationRestarted() {
			super("pedido refeito com a fala nova do jogador");
		}
	}

	/**
	 * Cancela o pedido em andamento desta conversa (o Ollama para quando a conexão cai).
	 * @return true se havia um pedido em andamento e ele foi cancelado
	 */
	public static boolean cancelConversation(String key) {
		var f = key == null ? null : CONVERSATION_IN_FLIGHT.get(key);
		return f != null && f.cancel(true);
	}

	private static HttpResponse<String> sendTracked(HttpRequest req) throws IOException, InterruptedException {
		String conversation = CONVERSATION.get();
		if (!AUTO_EVENT.get() && conversation != null) {
			var future = CLIENT.sendAsync(req, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
			CONVERSATION_IN_FLIGHT.put(conversation, future);
			try {
				return future.get();
			} catch (java.util.concurrent.CancellationException e) {
				throw new ConversationRestarted();
			} catch (java.util.concurrent.ExecutionException e) {
				Throwable c = e.getCause();
				if (c instanceof IOException io) throw io;
				throw new IOException(c == null ? e.toString() : c.toString(), c);
			} finally {
				CONVERSATION_IN_FLIGHT.remove(conversation, future);
			}
		}
		if (!AUTO_EVENT.get()) {
			return CLIENT.send(req, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
		}
		var future = CLIENT.sendAsync(req, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
		autoInFlight = future;
		try {
			return future.get();
		} catch (java.util.concurrent.CancellationException e) {
			throw new IOException("evento automático cancelado: o jogador começou a falar");
		} catch (java.util.concurrent.ExecutionException e) {
			Throwable c = e.getCause();
			if (c instanceof IOException io) throw io;
			throw new IOException(c == null ? e.toString() : c.toString(), c);
		} finally {
			if (autoInFlight == future) autoInFlight = null;
		}
	}

	/** Cancela o evento automático em andamento, se houver. Retorna true se cancelou algo. */
	public static boolean cancelAutoEvent() {
		var f = autoInFlight;
		if (f != null && !f.isDone()) {
			f.cancel(true);
			MobMindMod.LOGGER.info("[MobMind] Evento automático cancelado para o jogador falar");
			return true;
		}
		return false;
	}

	/**
	 * Uma linha curta por pedido com uma "impressão digital" de cada mensagem (papel, tamanho, hash).
	 * Comparando dois pedidos seguidos dá para ver onde o começo mudou e por que o cache não foi usado.
	 */
	private static void logPrefixFingerprint(List<ChatMessage> messages) {
		StringBuilder sb = new StringBuilder("[MobMind][cache] ");
		for (ChatMessage m : messages) {
			String c = m.content() == null ? "" : m.content();
			sb.append(m.role().charAt(0)).append(c.length()).append('#')
					.append(Integer.toHexString(c.hashCode() & 0xffff)).append(' ');
		}
		MobMindMod.LOGGER.info(sb.toString().trim());
	}

	private static long longField(JsonObject json, String key) {
		return json.has(key) && !json.get(key).isJsonNull() ? json.get(key).getAsLong() : 0L;
	}

	private static String rate(long tokens, long nanos) {
		if (tokens <= 0 || nanos <= 0) return "-";
		return String.format(java.util.Locale.ROOT, "%.1f", tokens / (nanos / 1_000_000_000.0));
	}

	/** 移除思考模型可能残留的 &lt;think&gt;...&lt;/think&gt; 标签内容 */
	private static String stripThinkTags(String content) {
		if (content == null || content.isEmpty()) return content;
		String result = content;
		int start = result.indexOf("<think>");
		while (start >= 0) {
			int end = result.indexOf("</think>", start);
			if (end >= 0) {
				result = result.substring(0, start) + result.substring(end + "</think>".length());
			} else {
				// 未闭合的 think 标签，删到结尾
				result = result.substring(0, start);
				break;
			}
			start = result.indexOf("<think>");
		}
		return result.trim();
	}

	/** OpenAI 兼容端点（云端API，或非Ollama的本地服务） */
	private static String chatOpenAi(MobMindConfig cfg, List<ChatMessage> messages) throws IOException, InterruptedException {
		JsonObject body = new JsonObject();
		body.addProperty("model", cfg.chatModel);
		body.addProperty("temperature", cfg.temperature);
		body.addProperty("max_tokens", cfg.maxTokens);
		// Ollama compatibility: stream=false for complete non-streaming response
		body.addProperty("stream", false);
		// Disable thinking mode for reasoning models (qwen3, gemma4, etc.) so content is not empty
		body.addProperty("think", false);

		JsonArray arr = new JsonArray();
		for (ChatMessage m : messages) {
			JsonObject o = new JsonObject();
			o.addProperty("role", m.role());
			o.addProperty("content", m.content());
			arr.add(o);
		}
		body.add("messages", arr);

		var reqBuilder = HttpRequest.newBuilder()
				.uri(URI.create(cfg.normalizedEndpoint() + "/chat/completions"))
				.timeout(TIMEOUT)
				.header("Content-Type", "application/json");
		// Local endpoints like Ollama don't need API key; skip Auth header when key is blank
		if (cfg.apiKey != null && !cfg.apiKey.isBlank()) {
			reqBuilder.header("Authorization", "Bearer " + cfg.apiKey);
		}
		HttpRequest req = reqBuilder
				.POST(HttpRequest.BodyPublishers.ofString(body.toString(), StandardCharsets.UTF_8))
				.build();

		long t0 = System.currentTimeMillis();
		HttpResponse<String> resp = CLIENT.send(req, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
		long dt = System.currentTimeMillis() - t0;

		if (resp.statusCode() / 100 != 2) {
			MobMindMod.LOGGER.warn("[MobMind] Chat API HTTP {} response body: {}", resp.statusCode(), resp.body());
			throw new IOException("Chat API error HTTP " + resp.statusCode() + ": " + truncate(resp.body()));
		}
		String respBody = resp.body();
		MobMindMod.LOGGER.info("[MobMind] AI response {}ms, full body length={}", dt, respBody == null ? 0 : respBody.length());
		if (respBody == null || respBody.isBlank()) {
			throw new IOException("Empty response body. Check your endpoint URL.");
		}
		JsonObject json;
		try {
			json = JsonParser.parseString(respBody).getAsJsonObject();
		} catch (Exception e) {
			MobMindMod.LOGGER.warn("[MobMind] Failed to parse JSON, raw response first 500 chars: {}", respBody.length() > 500 ? respBody.substring(0, 500) : respBody);
			throw new IOException("Non-JSON response. Response: " + truncate(respBody));
		}
		// Check for error field (Ollama returns {"error":"..."})
		if (json.has("error")) {
			String errMsg;
			var errEl = json.get("error");
			if (errEl.isJsonObject()) {
				errMsg = errEl.getAsJsonObject().has("message") ? errEl.getAsJsonObject().get("message").getAsString() : truncate(respBody);
			} else {
				errMsg = errEl.getAsString();
			}
			MobMindMod.LOGGER.warn("[MobMind] Model returned error: {}", errMsg);
			throw new IOException("Model error: " + errMsg);
		}
		if (!json.has("choices") || json.getAsJsonArray("choices").isEmpty()) {
			MobMindMod.LOGGER.warn("[MobMind] No choices in response. Keys: {}, body: {}", json.keySet(), truncate(respBody));
			throw new IOException("Empty choices. Model may not be loaded or model name is wrong (current: " + cfg.chatModel + "). Response: " + truncate(respBody));
		}
		String content;
		String reasoningContent = null;
		String finishReason = null;
		try {
			var choice0 = json.getAsJsonArray("choices").get(0).getAsJsonObject();
			if (choice0.has("finish_reason") && !choice0.get("finish_reason").isJsonNull()) {
				finishReason = choice0.get("finish_reason").getAsString();
			}
			var msg = choice0.getAsJsonObject("message");
			if (msg == null) {
				MobMindMod.LOGGER.warn("[MobMind] No message in choice. Keys: {}, body: {}", choice0.keySet(), truncate(respBody));
				throw new IOException("No message object in response. Response: " + truncate(respBody));
			}
			// Check reasoning fields: Ollama uses "reasoning", OpenAI uses "reasoning_content"
			if (msg.has("reasoning") && !msg.get("reasoning").isJsonNull()) {
				reasoningContent = msg.get("reasoning").getAsString();
			} else if (msg.has("reasoning_content") && !msg.get("reasoning_content").isJsonNull()) {
				reasoningContent = msg.get("reasoning_content").getAsString();
			}
			if (msg.get("content") == null || msg.get("content").isJsonNull()) {
				if (reasoningContent != null && !reasoningContent.isBlank()) {
					if ("length".equals(finishReason)) {
						throw new IOException("Model used all tokens for thinking and was cut off (finish_reason=length). Increase max_tokens in settings (Ctrl+K). Thinking preview: " + truncate(reasoningContent));
					}
					throw new IOException("Model returned only reasoning content (no reply). Try a non-thinking model.");
				}
				MobMindMod.LOGGER.warn("[MobMind] message.content is null. Message keys: {}", msg.keySet());
				throw new IOException("Message content is null. Response: " + truncate(respBody));
			}
			content = msg.get("content").getAsString();
		} catch (Exception e) {
			if (e instanceof IOException) throw e;
			MobMindMod.LOGGER.warn("[MobMind] Parse error", e);
			throw new IOException("Failed to parse response. Response: " + truncate(respBody), e);
		}
		if (content == null || content.isBlank()) {
			if (reasoningContent != null && !reasoningContent.isBlank()) {
				MobMindMod.LOGGER.warn("[MobMind] Content is empty but got reasoning ({} chars), finish_reason={}", reasoningContent.length(), finishReason);
				if ("length".equals(finishReason)) {
					throw new IOException("Model used all " + cfg.maxTokens + " tokens for thinking and was cut off. Increase max_tokens in settings (Ctrl+K, set to 2048+). Thinking preview: " + truncate(reasoningContent));
				}
				throw new IOException("Model returned only thinking content (no reply). Try a non-thinking model. Reasoning preview: " + truncate(reasoningContent));
			}
			MobMindMod.LOGGER.warn("[MobMind] Content is empty. Full response body: {}", respBody.length() > 2000 ? respBody.substring(0, 2000) + "..." : respBody);
			throw new IOException("Empty content from model. Check model name '" + cfg.chatModel + "'. Response: " + truncate(respBody));
		}
		return content;
	}

	/** 语音转文本（multipart/form-data），返回识别文本 */
	public static String transcribe(MobMindConfig cfg, byte[] wavBytes) throws IOException, InterruptedException {
		String boundary = "----mobmind" + UUID.randomUUID().toString().replace("-", "");
		ByteArrayOutputStream bos = new ByteArrayOutputStream();
		// model 字段
		writePart(bos, boundary, "model", null, cfg.sttModel.getBytes(StandardCharsets.UTF_8), null);
		// language 字段
		if (cfg.sttLanguage != null && !cfg.sttLanguage.isBlank()) {
			writePart(bos, boundary, "language", null, cfg.sttLanguage.getBytes(StandardCharsets.UTF_8), null);
		}
		// file 字段
		writePart(bos, boundary, "file", "voice.wav", wavBytes, "audio/wav");
		bos.write(("--" + boundary + "--\r\n").getBytes(StandardCharsets.UTF_8));

		var reqBuilder = HttpRequest.newBuilder()
				.uri(URI.create(cfg.normalizedEndpoint() + "/audio/transcriptions"))
				.timeout(TIMEOUT)
				.header("Content-Type", "multipart/form-data; boundary=" + boundary);
		if (cfg.apiKey != null && !cfg.apiKey.isBlank()) {
			reqBuilder.header("Authorization", "Bearer " + cfg.apiKey);
		}
		HttpRequest req = reqBuilder
				.POST(HttpRequest.BodyPublishers.ofByteArray(bos.toByteArray()))
				.build();

		HttpResponse<String> resp = CLIENT.send(req, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
		if (resp.statusCode() / 100 != 2) {
			throw new IOException("STT API error HTTP " + resp.statusCode() + ": " + truncate(resp.body()));
		}
		JsonObject json = JsonParser.parseString(resp.body()).getAsJsonObject();
		return json.has("text") ? json.get("text").getAsString().trim() : "";
	}

	/** Text-to-Speech, returns WAV audio bytes */
	public static byte[] speak(MobMindConfig cfg, String text) throws IOException, InterruptedException {
		JsonObject body = new JsonObject();
		body.addProperty("model", cfg.ttsModel);
		body.addProperty("voice", cfg.ttsVoice);
		body.addProperty("input", text);
		body.addProperty("response_format", "wav");

		var reqBuilder = HttpRequest.newBuilder()
				.uri(URI.create(cfg.normalizedEndpoint() + "/audio/speech"))
				.timeout(TIMEOUT)
				.header("Content-Type", "application/json");
		if (cfg.apiKey != null && !cfg.apiKey.isBlank()) {
			reqBuilder.header("Authorization", "Bearer " + cfg.apiKey);
		}
		HttpRequest req = reqBuilder
				.POST(HttpRequest.BodyPublishers.ofString(body.toString(), StandardCharsets.UTF_8))
				.build();

		HttpResponse<byte[]> resp = CLIENT.send(req, HttpResponse.BodyHandlers.ofByteArray());
		if (resp.statusCode() / 100 != 2) {
			String err = new String(resp.body(), StandardCharsets.UTF_8);
			throw new IOException("TTS API error HTTP " + resp.statusCode() + ": " + truncate(err));
		}
		return resp.body();
	}

	private static void writePart(ByteArrayOutputStream bos, String boundary, String name,
								  String filename, byte[] data, String contentType) throws IOException {
		StringBuilder head = new StringBuilder();
		head.append("--").append(boundary).append("\r\n");
		head.append("Content-Disposition: form-data; name=\"").append(name).append("\"");
		if (filename != null) head.append("; filename=\"").append(filename).append("\"");
		head.append("\r\n");
		if (contentType != null) head.append("Content-Type: ").append(contentType).append("\r\n");
		head.append("\r\n");
		bos.write(head.toString().getBytes(StandardCharsets.UTF_8));
		bos.write(data);
		bos.write("\r\n".getBytes(StandardCharsets.UTF_8));
	}

	private static String truncate(String s) {
		return s == null ? "" : s.substring(0, Math.min(200, s.length()));
	}
}
