package dev.skyattribute.assistant.llm;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.ConnectException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpConnectTimeoutException;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * HTTP-Umsetzung für zwei Protokolle:
 * <ul>
 * <li><b>Ollama</b> (nativ, /api/chat): strukturierte Ausgabe über {@code format} (JSON-Schema), {@code think},
 * {@code keep_alive} (Entladen nach N Sekunden), {@code options.num_gpu = 0} (nur CPU). Laut Ollama-Doku kann die
 * OpenAI-kompatible Adresse von Ollama weder keep_alive noch num_gpu, deshalb nativ, wenn der Server Ollama ist.</li>
 * <li><b>OpenAI-kompatibel</b> (/v1/chat/completions, z. B. LM Studio, llama.cpp): {@code response_format} mit
 * JSON-Schema, Streaming über Server-Sent Events. Entladen und "nur CPU" gibt es dort nicht.</li>
 * </ul>
 * Bei AUTO entscheidet GET /api/version (antwortet = Ollama). Nur HTTP/1.1, Verbindungsaufbau höchstens 2 s.
 */
public final class HttpLlmClient implements LlmClient {
	private static final ScheduledExecutorService WATCHDOG = Executors.newSingleThreadScheduledExecutor(r -> {
		Thread t = new Thread(r, "SkyAttribute model watchdog");
		t.setDaemon(true);
		return t;
	});

	/**
	 * Eigener Schlüssel bei einem OpenAI-kompatiblen Anbieter ("Own key"): Adresse inklusive Versionspfad (z. B.
	 * https://api.groq.com/openai/v1), ohne Streaming (strukturierte Ausgabe geht bei manchen Anbietern nur so), Schlüssel nur
	 * im Header. {@code reasoning}: Wert für reasoning_effort ("" = weglassen). toString zeigt den Schlüssel nie.
	 */
	/**
	 * Name dieser Mod gegenüber dem Anbieter. Ein Schutz vor manchen APIs (Cloudflare, Fehler 1010) weist Anfragen ohne oder mit
	 * dem Standard-Namen einer Bibliothek ab; Cloudflare rät API-Programmen zu einem eigenen Namen.
	 */
	public static final String USER_AGENT = "SkyAttribute-Mod/1.0";

	public record Remote(String apiKey, String reasoning) {
		@Override
		public String toString() {
			return "Remote[key=***, reasoning=" + reasoning + "]";
		}
	}

	private final Config cfg;
	private final HttpClient http;
	private final Remote remote;
	private volatile Boolean ollama; // null = noch nicht geprüft

	public HttpLlmClient(Config cfg) {
		this(cfg, null);
	}

	public HttpLlmClient(Config cfg, Remote remote) {
		this.cfg = cfg;
		this.remote = remote;
		this.http = HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1).connectTimeout(Duration.ofSeconds(remote != null ? 5 : 2)).build();
		if (cfg.protocol() == Config.Protocol.OLLAMA) ollama = true;
		if (cfg.protocol() == Config.Protocol.OPENAI || remote != null) ollama = false;
	}

	@Override
	public String via() {
		return remote != null || !isLocal(cfg.url()) ? "cloud" : "local";
	}

	/** Schlüssel aus einer Meldung tilgen (Fehlertexte des Anbieters könnten ihn spiegeln). */
	String scrub(String s) {
		if (s == null) return "";
		String k = remote == null ? "" : remote.apiKey();
		return k == null || k.isEmpty() ? s : s.replace(k, "***");
	}

	private String remoteBase() {
		String u = cfg.url().trim();
		while (u.endsWith("/")) u = u.substring(0, u.length() - 1);
		return u;
	}

	public Config config() {
		return cfg;
	}

	private String base() {
		String u = cfg.url().trim();
		while (u.endsWith("/")) u = u.substring(0, u.length() - 1);
		if (u.endsWith("/v1")) u = u.substring(0, u.length() - 3);
		return u;
	}

	/** Ist der Server Ollama? (einmal geprüft) */
	public boolean isOllama() {
		Boolean o = ollama;
		if (o != null) return o;
		try {
			HttpResponse<String> r = http.send(get("/api/version", 3), HttpResponse.BodyHandlers.ofString());
			o = r.statusCode() == 200 && r.body().contains("version");
		} catch (Exception e) {
			o = false;
		}
		ollama = o;
		return o;
	}

	private HttpRequest get(String path, int seconds) {
		return HttpRequest.newBuilder(URI.create(base() + path)).timeout(Duration.ofSeconds(seconds)).GET().build();
	}

	// ------------------------------------------------------------------ Zustand

	@Override
	public Health health() {
		if (remote != null) return remoteHealth();
		try {
			HttpResponse<String> v = http.send(get("/api/version", 3), HttpResponse.BodyHandlers.ofString());
			if (v.statusCode() == 200 && v.body().contains("version")) {
				ollama = cfg.protocol() == Config.Protocol.OPENAI ? Boolean.FALSE : Boolean.TRUE;
				String version = JsonParser.parseString(v.body()).getAsJsonObject().get("version").getAsString();
				List<String> models = new ArrayList<>();
				HttpResponse<String> t = http.send(get("/api/tags", 5), HttpResponse.BodyHandlers.ofString());
				if (t.statusCode() == 200) {
					for (JsonElement e : JsonParser.parseString(t.body()).getAsJsonObject().getAsJsonArray("models")) {
						models.add(e.getAsJsonObject().get("name").getAsString());
					}
				}
				boolean has = models.stream().anyMatch(m -> sameModel(m, cfg.model()));
				return new Health(has ? State.READY : State.MODEL_MISSING, "Ollama", version, models,
						has ? "Ready" : "Model " + cfg.model() + " is not installed (ollama pull " + cfg.model() + ")");
			}
		} catch (ConnectException | HttpConnectTimeoutException e) {
			return new Health(State.NOT_FOUND, "", "", List.of(), "Nothing answers at " + base() + " (is Ollama installed and running?)");
		} catch (Exception ignored) {
			// kein Ollama: OpenAI-kompatibel versuchen
		}
		try {
			HttpResponse<String> m = http.send(get("/v1/models", 5), HttpResponse.BodyHandlers.ofString());
			if (m.statusCode() != 200) return new Health(State.ERROR, "", "", List.of(), "Server answered HTTP " + m.statusCode());
			ollama = false;
			List<String> models = new ArrayList<>();
			JsonObject o = JsonParser.parseString(m.body()).getAsJsonObject();
			if (o.get("data") instanceof JsonArray a) for (JsonElement e : a) models.add(e.getAsJsonObject().get("id").getAsString());
			boolean has = models.isEmpty() || models.stream().anyMatch(x -> sameModel(x, cfg.model()));
			return new Health(has ? State.READY : State.MODEL_MISSING, "OpenAI-compatible", "", models, has ? "Ready" : "Model " + cfg.model() + " not offered");
		} catch (ConnectException | HttpConnectTimeoutException e) {
			return new Health(State.NOT_FOUND, "", "", List.of(), "Nothing answers at " + base());
		} catch (Exception e) {
			return new Health(State.ERROR, "", "", List.of(), e.getClass().getSimpleName() + (e.getMessage() != null ? ": " + e.getMessage() : ""));
		}
	}

	/** "qwen3.5:4b" passt auf "qwen3.5:4b", "gemma" auf "gemma:latest". */
	static boolean sameModel(String installed, String wanted) {
		String a = installed.toLowerCase(Locale.ROOT), b = wanted.toLowerCase(Locale.ROOT).trim();
		if (a.equals(b)) return true;
		if (!b.contains(":")) return a.equals(b + ":latest");
		return false;
	}

	/** Eigener Schlüssel: Modell-Liste des Anbieters mit dem Schlüssel abfragen. */
	private Health remoteHealth() {
		String host = URI.create(remoteBase()).getHost();
		try {
			HttpRequest r = HttpRequest.newBuilder(URI.create(remoteBase() + "/models")).timeout(Duration.ofSeconds(8))
					.header("Authorization", "Bearer " + remote.apiKey()).header("User-Agent", USER_AGENT).GET().build();
			HttpResponse<String> m = http.send(r, HttpResponse.BodyHandlers.ofString());
			if (m.statusCode() == 401 || m.statusCode() == 403) return new Health(State.ERROR, host, "", List.of(), "Key rejected (HTTP " + m.statusCode() + ")");
			if (m.statusCode() != 200) return new Health(State.ERROR, host, "", List.of(), "Server answered HTTP " + m.statusCode());
			List<String> models = new ArrayList<>();
			JsonObject o = JsonParser.parseString(m.body()).getAsJsonObject();
			if (o.get("data") instanceof JsonArray a) {
				for (JsonElement e : a) {
					String id = e.getAsJsonObject().get("id").getAsString();
					models.add(id.startsWith("models/") ? id.substring(7) : id);
				}
			}
			boolean has = models.isEmpty() || models.stream().anyMatch(x -> sameModel(x, cfg.model()));
			return new Health(has ? State.READY : State.MODEL_MISSING, host, "", models, has ? "Ready" : "Model " + cfg.model() + " not offered");
		} catch (ConnectException | HttpConnectTimeoutException e) {
			return new Health(State.NOT_FOUND, "", "", List.of(), "Nothing answers at " + host);
		} catch (Exception e) {
			return new Health(State.ERROR, host, "", List.of(), scrub(e.getClass().getSimpleName() + (e.getMessage() != null ? ": " + e.getMessage() : "")));
		}
	}

	@Override
	public Memory memory() {
		if (remote != null || !isOllama()) return new Memory(-1, -1);
		try {
			HttpResponse<String> r = http.send(get("/api/ps", 3), HttpResponse.BodyHandlers.ofString());
			for (JsonElement e : JsonParser.parseString(r.body()).getAsJsonObject().getAsJsonArray("models")) {
				JsonObject m = e.getAsJsonObject();
				if (sameModel(m.get("name").getAsString(), cfg.model())) {
					return new Memory(m.get("size").getAsLong(), m.has("size_vram") ? m.get("size_vram").getAsLong() : -1);
				}
			}
			return new Memory(0, 0);
		} catch (Exception e) {
			return new Memory(-1, -1);
		}
	}

	@Override
	public void unload() {
		if (remote != null || !isOllama()) return;
		try {
			JsonObject o = new JsonObject();
			o.addProperty("model", cfg.model());
			o.addProperty("keep_alive", 0);
			http.send(HttpRequest.newBuilder(URI.create(base() + "/api/generate")).timeout(Duration.ofSeconds(10))
					.header("Content-Type", "application/json").POST(HttpRequest.BodyPublishers.ofString(o.toString())).build(),
					HttpResponse.BodyHandlers.discarding());
		} catch (Exception ignored) {
		}
	}

	// ------------------------------------------------------------------ Anfrage

	@Override
	public Result chat(Request req, Progress p, Cancel cancel) throws LlmException {
		if (remote != null) return remoteChat(req, cancel);
		boolean nat = isOllama();
		String body = nat ? ollamaBody(req) : openAiBody(req);
		String path = nat ? "/api/chat" : "/v1/chat/completions";
		long t0 = System.nanoTime();
		long left = req.deadlineNanos() - t0;
		if (left <= 0) throw new LlmException(LlmException.Kind.TIMEOUT, "no time left");
		HttpRequest hr = HttpRequest.newBuilder(URI.create(base() + path)).timeout(Duration.ofNanos(left))
				.header("Content-Type", "application/json").POST(HttpRequest.BodyPublishers.ofString(body, StandardCharsets.UTF_8)).build();
		AtomicBoolean timedOut = new AtomicBoolean();
		InputStream[] stream = new InputStream[1];
		Runnable close = () -> {
			InputStream s = stream[0];
			if (s != null) {
				try {
					s.close();
				} catch (IOException ignored) {
				}
			}
		};
		cancel.onCancel(close);
		ScheduledFuture<?> dog = WATCHDOG.schedule(() -> {
			timedOut.set(true);
			close.run();
		}, left, TimeUnit.NANOSECONDS);
		StringBuilder content = new StringBuilder(), thinking = new StringBuilder();
		long thinkStart = -1, thinkEnd = -1, load = 0;
		int tokens = 0;
		try {
			HttpResponse<InputStream> resp;
			try {
				resp = http.send(hr, HttpResponse.BodyHandlers.ofInputStream());
			} catch (ConnectException | HttpConnectTimeoutException e) {
				throw new LlmException(LlmException.Kind.UNAVAILABLE, "no server at " + base(), e);
			} catch (java.net.http.HttpTimeoutException e) {
				throw new LlmException(LlmException.Kind.TIMEOUT, "timeout", e);
			} catch (InterruptedException e) {
				Thread.currentThread().interrupt();
				throw new LlmException(LlmException.Kind.CANCELLED, "interrupted", e);
			}
			stream[0] = resp.body();
			if (cancel.cancelled()) close.run();
			if (resp.statusCode() != 200) {
				String err = new String(resp.body().readNBytes(2000), StandardCharsets.UTF_8);
				throw new LlmException(err.contains("not found") ? LlmException.Kind.UNAVAILABLE : LlmException.Kind.HTTP,
						"HTTP " + resp.statusCode() + ": " + err.trim());
			}
			try (BufferedReader r = new BufferedReader(new InputStreamReader(resp.body(), StandardCharsets.UTF_8))) {
				String line;
				while ((line = r.readLine()) != null) {
					if (line.isBlank()) continue;
					String json = line;
					if (!nat) {
						if (!line.startsWith("data:")) continue;
						json = line.substring(5).trim();
						if (json.equals("[DONE]")) break;
					}
					JsonObject o;
					try {
						o = JsonParser.parseString(json).getAsJsonObject();
					} catch (RuntimeException e) {
						throw new LlmException(LlmException.Kind.BAD_RESPONSE, "unreadable stream line", e);
					}
					if (o.has("error")) throw new LlmException(LlmException.Kind.HTTP, o.get("error").toString());
					String c = null, th = null;
					if (nat) {
						if (o.get("message") instanceof JsonObject m) {
							c = str(m, "content");
							th = str(m, "thinking");
						}
						if (o.has("done") && o.get("done").getAsBoolean()) {
							if (o.has("load_duration")) load = o.get("load_duration").getAsLong() / 1_000_000;
							if (o.has("eval_count")) tokens = o.get("eval_count").getAsInt();
						}
					} else if (o.get("choices") instanceof JsonArray ch && !ch.isEmpty()) {
						JsonObject d = ch.get(0).getAsJsonObject().getAsJsonObject("delta");
						if (d != null) {
							c = str(d, "content");
							th = str(d, "reasoning_content");
							if (th == null) th = str(d, "reasoning");
						}
						tokens++;
					}
					long now = System.nanoTime();
					if (th != null && !th.isEmpty()) {
						if (thinkStart < 0) thinkStart = now;
						thinkEnd = now;
						thinking.append(th);
						p.thinking(thinking.toString());
					}
					if (c != null && !c.isEmpty()) {
						content.append(c);
						p.content(content.toString());
					}
				}
			} catch (IOException e) {
				if (cancel.cancelled()) throw new LlmException(LlmException.Kind.CANCELLED, "cancelled");
				if (timedOut.get()) throw new LlmException(LlmException.Kind.TIMEOUT, "timeout");
				throw new LlmException(LlmException.Kind.UNAVAILABLE, "connection lost: " + e.getMessage(), e);
			}
			if (cancel.cancelled()) throw new LlmException(LlmException.Kind.CANCELLED, "cancelled");
			if (timedOut.get()) throw new LlmException(LlmException.Kind.TIMEOUT, "timeout");
		} catch (IOException e) {
			if (cancel.cancelled()) throw new LlmException(LlmException.Kind.CANCELLED, "cancelled");
			if (timedOut.get()) throw new LlmException(LlmException.Kind.TIMEOUT, "timeout");
			throw new LlmException(LlmException.Kind.UNAVAILABLE, e.getClass().getSimpleName() + ": " + e.getMessage(), e);
		} finally {
			dog.cancel(false);
			cancel.onCancel(null);
		}
		// Denkende Modelle, die den Gedankengang in den Text schreiben: <think>…</think> abtrennen
		String text = content.toString();
		int open = text.indexOf("<think>"), end = text.indexOf("</think>");
		if (open >= 0 && end > open) {
			thinking.append(text, open + 7, end);
			text = (text.substring(0, open) + text.substring(end + 8)).trim();
			if (thinkStart < 0) thinkStart = t0;
		}
		long total = (System.nanoTime() - t0) / 1_000_000;
		long thinkMs = thinkStart < 0 ? 0 : Math.max(1, (thinkEnd - thinkStart) / 1_000_000);
		return new Result(text.trim(), thinking.toString().trim(), thinkMs, total, load, tokens);
	}

	/** Eigener Schlüssel: eine Anfrage ohne Streaming; 401/403 = Schlüssel, 429 = Grenze. */
	private Result remoteChat(Request req, Cancel cancel) throws LlmException {
		long t0 = System.nanoTime();
		long left = req.deadlineNanos() - t0;
		if (left <= 0) throw new LlmException(LlmException.Kind.TIMEOUT, "no time left");
		HttpRequest hr = HttpRequest.newBuilder(URI.create(remoteBase() + "/chat/completions")).timeout(Duration.ofNanos(left))
				.header("Content-Type", "application/json").header("Authorization", "Bearer " + remote.apiKey()).header("User-Agent", USER_AGENT)
				.POST(HttpRequest.BodyPublishers.ofString(remoteBody(req), StandardCharsets.UTF_8)).build();
		java.util.concurrent.CompletableFuture<HttpResponse<String>> f = http.sendAsync(hr, HttpResponse.BodyHandlers.ofString());
		cancel.onCancel(() -> f.cancel(true));
		HttpResponse<String> resp;
		try {
			resp = f.get(left, TimeUnit.NANOSECONDS);
		} catch (java.util.concurrent.TimeoutException e) {
			f.cancel(true);
			throw new LlmException(LlmException.Kind.TIMEOUT, "timeout");
		} catch (java.util.concurrent.CancellationException e) {
			throw new LlmException(LlmException.Kind.CANCELLED, "cancelled");
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
			throw new LlmException(LlmException.Kind.CANCELLED, "interrupted");
		} catch (java.util.concurrent.ExecutionException e) {
			Throwable c = e.getCause();
			if (c instanceof ConnectException || c instanceof HttpConnectTimeoutException) {
				throw new LlmException(LlmException.Kind.UNAVAILABLE, "no server at " + URI.create(remoteBase()).getHost());
			}
			if (c instanceof java.net.http.HttpTimeoutException) throw new LlmException(LlmException.Kind.TIMEOUT, "timeout");
			throw new LlmException(LlmException.Kind.UNAVAILABLE, scrub(c == null ? "error" : c.getClass().getSimpleName() + ": " + c.getMessage()));
		} finally {
			cancel.onCancel(null);
		}
		if (cancel.cancelled()) throw new LlmException(LlmException.Kind.CANCELLED, "cancelled");
		int sc = resp.statusCode();
		if (sc == 401 || sc == 403) throw new LlmException(LlmException.Kind.AUTH, "HTTP " + sc);
		if (sc == 429) throw new LlmException(LlmException.Kind.LIMIT, "HTTP 429");
		String body = resp.body() == null ? "" : resp.body();
		if (sc != 200) throw new LlmException(LlmException.Kind.HTTP, "HTTP " + sc + ": " + scrub(body.length() > 300 ? body.substring(0, 300) : body));
		JsonObject o;
		try {
			o = JsonParser.parseString(body).getAsJsonObject();
		} catch (RuntimeException e) {
			throw new LlmException(LlmException.Kind.BAD_RESPONSE, "unreadable answer");
		}
		String content = null, thinking = "";
		if (o.get("choices") instanceof JsonArray ch && !ch.isEmpty() && ch.get(0).getAsJsonObject().get("message") instanceof JsonObject m) {
			content = str(m, "content");
			String th = str(m, "reasoning_content");
			if (th == null) th = str(m, "reasoning");
			if (th != null) thinking = th;
		}
		if (content == null) throw new LlmException(LlmException.Kind.BAD_RESPONSE, "no content");
		int tokens = 0;
		if (o.get("usage") instanceof JsonObject u && u.has("completion_tokens")) tokens = u.get("completion_tokens").getAsInt();
		long total = (System.nanoTime() - t0) / 1_000_000;
		return new Result(content.trim(), thinking.trim(), 0, total, 0, tokens);
	}

	/** Anfrage für einen Anbieter mit eigenem Schlüssel: json_schema ohne "strict" (geht breiter), Denken nach Voreinstellung. */
	public String remoteBody(Request req) {
		JsonObject o = new JsonObject();
		o.addProperty("model", cfg.model());
		o.add("messages", messages(req));
		o.addProperty("stream", false);
		o.addProperty("temperature", 0);
		// Denk-Modelle zählen ihre Gedanken mit: genug Luft lassen
		o.addProperty("max_tokens", Math.max(req.maxTokens(), 1024));
		if (remote.reasoning() != null && !remote.reasoning().isEmpty()) o.addProperty("reasoning_effort", remote.reasoning());
		if (req.jsonSchema() != null) {
			JsonObject rf = new JsonObject();
			rf.addProperty("type", "json_schema");
			JsonObject js = new JsonObject();
			js.addProperty("name", "skyattribute_plan");
			js.add("schema", JsonParser.parseString(req.jsonSchema()));
			rf.add("json_schema", js);
			o.add("response_format", rf);
		}
		return o.toString();
	}

	private static String str(JsonObject o, String k) {
		JsonElement e = o.get(k);
		return e == null || e.isJsonNull() ? null : e.getAsString();
	}

	private JsonArray messages(Request req) {
		JsonArray a = new JsonArray();
		for (Msg m : req.messages()) {
			JsonObject o = new JsonObject();
			o.addProperty("role", m.role());
			o.addProperty("content", m.content());
			a.add(o);
		}
		return a;
	}

	public String ollamaBody(Request req) {
		JsonObject o = new JsonObject();
		o.addProperty("model", cfg.model());
		o.add("messages", messages(req));
		o.addProperty("stream", true);
		if (req.jsonSchema() != null) o.add("format", JsonParser.parseString(req.jsonSchema()));
		o.addProperty("think", cfg.think());
		int keep = req.followUp() ? Math.max(30, cfg.keepAliveSeconds()) : cfg.keepAliveSeconds();
		o.addProperty("keep_alive", keep <= 0 ? "0" : keep + "s");
		JsonObject opt = new JsonObject();
		opt.addProperty("temperature", 0);
		opt.addProperty("num_predict", req.maxTokens());
		if (cfg.numCtx() > 0) opt.addProperty("num_ctx", cfg.numCtx());
		if (cfg.cpuOnly()) opt.addProperty("num_gpu", 0);
		o.add("options", opt);
		return o.toString();
	}

	public String openAiBody(Request req) {
		JsonObject o = new JsonObject();
		o.addProperty("model", cfg.model());
		o.add("messages", messages(req));
		o.addProperty("stream", true);
		o.addProperty("temperature", 0);
		o.addProperty("max_tokens", req.maxTokens());
		if (!cfg.think()) o.addProperty("reasoning_effort", "none");
		if (req.jsonSchema() != null) {
			JsonObject rf = new JsonObject();
			rf.addProperty("type", "json_schema");
			JsonObject js = new JsonObject();
			js.addProperty("name", "skyattribute_plan");
			js.addProperty("strict", true);
			js.add("schema", JsonParser.parseString(req.jsonSchema()));
			rf.add("json_schema", js);
			o.add("response_format", rf);
		}
		return o.toString();
	}

	/** Nur localhost (und 127.0.0.1 / ::1) gilt als "bleibt auf dem Rechner". */
	public static boolean isLocal(String url) {
		try {
			String h = URI.create(url.trim()).getHost();
			if (h == null) return false;
			h = h.toLowerCase(Locale.ROOT);
			return h.equals("localhost") || h.equals("127.0.0.1") || h.equals("[::1]") || h.equals("::1") || h.endsWith(".localhost");
		} catch (RuntimeException e) {
			return false;
		}
	}
}
