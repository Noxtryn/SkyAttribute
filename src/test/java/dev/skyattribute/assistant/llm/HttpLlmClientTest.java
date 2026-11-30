package dev.skyattribute.assistant.llm;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import static org.junit.jupiter.api.Assertions.*;

/**
 * HTTP-Client gegen einen Test-Server, der aufgezeichnete Antworten abspielt (src/test/resources/llm/, aufgenommen von
 * Ollama 0.40.19): Ollama-NDJSON mit JSON-Schema, mit Gedankengang, OpenAI-SSE; dazu Zeitüberschreitung, Abbruch und
 * "nichts unter der Adresse".
 */
class HttpLlmClientTest {
	private HttpServer server;
	private final List<String> bodies = new CopyOnWriteArrayList<>();
	private volatile String chatResource = "llm/ollama-plan.ndjson";
	private volatile long lineDelayMs;

	@BeforeEach
	void start() throws IOException {
		server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
		server.createContext("/api/version", ex -> send(ex, 200, "{\"version\":\"0.40.19\"}"));
		server.createContext("/api/tags", ex -> send(ex, 200, "{\"models\":[{\"name\":\"qwen3.5:4b\",\"size\":3400000000}]}"));
		server.createContext("/api/ps", ex -> send(ex, 200,
				"{\"models\":[{\"name\":\"qwen3.5:4b\",\"model\":\"qwen3.5:4b\",\"size\":4100000000,\"size_vram\":4100000000}]}"));
		server.createContext("/api/generate", ex -> {
			bodies.add(new String(ex.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
			send(ex, 200, "{\"done\":true}");
		});
		server.createContext("/api/chat", this::stream);
		server.createContext("/v1/chat/completions", this::stream);
		server.start();
	}

	@AfterEach
	void stop() {
		server.stop(0);
	}

	private String url() {
		return "http://127.0.0.1:" + server.getAddress().getPort();
	}

	private static void send(HttpExchange ex, int code, String body) throws IOException {
		byte[] b = body.getBytes(StandardCharsets.UTF_8);
		ex.sendResponseHeaders(code, b.length);
		try (OutputStream o = ex.getResponseBody()) {
			o.write(b);
		}
	}

	private void stream(HttpExchange ex) throws IOException {
		bodies.add(new String(ex.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
		String data;
		try (InputStream in = getClass().getClassLoader().getResourceAsStream(chatResource)) {
			data = new String(in.readAllBytes(), StandardCharsets.UTF_8);
		}
		ex.sendResponseHeaders(200, 0);
		try (OutputStream o = ex.getResponseBody()) {
			for (String line : data.split("\n")) {
				o.write((line + "\n").getBytes(StandardCharsets.UTF_8));
				o.flush();
				if (lineDelayMs > 0) {
					try {
						Thread.sleep(lineDelayMs);
					} catch (InterruptedException e) {
						return;
					}
				}
			}
		} catch (IOException ignored) {
			// Client hat abgebrochen
		}
	}

	private HttpLlmClient client(LlmClient.Config.Protocol p, boolean cpu, boolean think, int keep) {
		return new HttpLlmClient(new LlmClient.Config(url(), "qwen3.5:4b", p, keep, cpu, think, 4096));
	}

	private static LlmClient.Request req(String schema, long ms) {
		return new LlmClient.Request(List.of(LlmClient.Msg.user("hi")), schema, 100, System.nanoTime() + ms * 1_000_000L);
	}

	@Test
	void healthFindsOllamaAndTheModel() {
		LlmClient.Health h = client(LlmClient.Config.Protocol.AUTO, false, false, 30).health();
		assertEquals(LlmClient.State.READY, h.state());
		assertEquals("Ollama", h.server());
		assertEquals("0.40.19", h.version());
		LlmClient.Health miss = new HttpLlmClient(new LlmClient.Config(url(), "gemma4:e4b", LlmClient.Config.Protocol.AUTO, 30, false, false, 0)).health();
		assertEquals(LlmClient.State.MODEL_MISSING, miss.state());
		LlmClient.Memory m = client(LlmClient.Config.Protocol.AUTO, false, false, 30).memory();
		assertEquals(4_100_000_000L, m.vram());
	}

	@Test
	void ollamaNativeStreamsTheRecordedPlan() throws Exception {
		HttpLlmClient c = client(LlmClient.Config.Protocol.AUTO, true, false, 0);
		StringBuilder seen = new StringBuilder();
		LlmClient.Result r = c.chat(req("{\"type\":\"object\"}", 5000), new LlmClient.Progress() {
			@Override
			public void content(String soFar) {
				seen.setLength(0);
				seen.append(soFar);
			}
		}, new LlmClient.Cancel());
		JsonObject plan = JsonParser.parseString(r.content()).getAsJsonObject();
		assertTrue(plan.has("calls"), r.content());
		assertEquals(r.content(), seen.toString().trim());
		JsonObject sent = JsonParser.parseString(bodies.get(0)).getAsJsonObject();
		assertTrue(sent.has("format"), "JSON schema goes to Ollama's format field");
		assertFalse(sent.get("think").getAsBoolean());
		assertEquals("0", sent.get("keep_alive").getAsString());
		assertEquals(0, sent.getAsJsonObject("options").get("num_gpu").getAsInt(), "CPU only");
		assertEquals(0, sent.getAsJsonObject("options").get("temperature").getAsInt());
	}

	@Test
	void followUpKeepsTheModelLoadedBetweenTheTwoSteps() throws Exception {
		HttpLlmClient c = client(LlmClient.Config.Protocol.OLLAMA, false, false, 0);
		c.chat(new LlmClient.Request(List.of(LlmClient.Msg.user("hi")), null, 50, System.nanoTime() + 5_000_000_000L, true), LlmClient.Progress.NONE,
				new LlmClient.Cancel());
		assertEquals("30s", JsonParser.parseString(bodies.get(0)).getAsJsonObject().get("keep_alive").getAsString());
	}

	@Test
	void thinkingIsSeparatedAndTimed() throws Exception {
		chatResource = "llm/ollama-think.ndjson";
		lineDelayMs = 5;
		LlmClient.Result r = client(LlmClient.Config.Protocol.OLLAMA, false, true, 30).chat(req(null, 5000), LlmClient.Progress.NONE, new LlmClient.Cancel());
		assertFalse(r.thinking().isEmpty(), "thinking text kept aside");
		assertFalse(r.content().contains(r.thinking().substring(0, Math.min(20, r.thinking().length()))));
		assertTrue(r.thinkMillis() > 0);
		assertTrue(JsonParser.parseString(bodies.get(0)).getAsJsonObject().get("think").getAsBoolean());
	}

	@Test
	void openAiCompatibleStreamsServerSentEvents() throws Exception {
		chatResource = "llm/openai-plan.sse";
		HttpLlmClient c = client(LlmClient.Config.Protocol.OPENAI, false, false, 30);
		LlmClient.Result r = c.chat(req("{\"type\":\"object\"}", 5000), LlmClient.Progress.NONE, new LlmClient.Cancel());
		assertTrue(JsonParser.parseString(r.content()).getAsJsonObject().has("calls"), r.content());
		JsonObject sent = JsonParser.parseString(bodies.get(0)).getAsJsonObject();
		assertEquals("json_schema", sent.getAsJsonObject("response_format").get("type").getAsString());
		assertEquals("none", sent.get("reasoning_effort").getAsString());
		assertFalse(sent.has("keep_alive"));
	}

	@Test
	void deadlineEndsASlowAnswer() {
		lineDelayMs = 400;
		HttpLlmClient c = client(LlmClient.Config.Protocol.OLLAMA, false, false, 30);
		long t0 = System.nanoTime();
		LlmClient.LlmException e = assertThrows(LlmClient.LlmException.class, () -> c.chat(req(null, 600), LlmClient.Progress.NONE, new LlmClient.Cancel()));
		assertEquals(LlmClient.LlmException.Kind.TIMEOUT, e.kind);
		assertTrue((System.nanoTime() - t0) / 1_000_000 < 3000, "stops near the deadline");
	}

	@Test
	void cancelStopsTheStream() {
		lineDelayMs = 300;
		HttpLlmClient c = client(LlmClient.Config.Protocol.OLLAMA, false, false, 30);
		LlmClient.Cancel cancel = new LlmClient.Cancel();
		LlmClient.LlmException e = assertThrows(LlmClient.LlmException.class, () -> c.chat(req(null, 20_000), new LlmClient.Progress() {
			@Override
			public void content(String soFar) {
				cancel.cancel();
			}
		}, cancel));
		assertEquals(LlmClient.LlmException.Kind.CANCELLED, e.kind);
	}

	@Test
	void unloadSendsKeepAliveZero() {
		client(LlmClient.Config.Protocol.OLLAMA, false, false, 30).unload();
		JsonObject sent = JsonParser.parseString(bodies.get(0)).getAsJsonObject();
		assertEquals(0, sent.get("keep_alive").getAsInt());
	}

	@Test
	void nothingAtTheAddress() throws Exception {
		int port;
		try (ServerSocket s = new ServerSocket(0)) {
			port = s.getLocalPort();
		}
		HttpLlmClient c = new HttpLlmClient(new LlmClient.Config("http://127.0.0.1:" + port, "x", LlmClient.Config.Protocol.AUTO, 30, false, false, 0));
		assertEquals(LlmClient.State.NOT_FOUND, c.health().state());
		LlmClient.LlmException e = assertThrows(LlmClient.LlmException.class, () -> c.chat(req(null, 3000), LlmClient.Progress.NONE, new LlmClient.Cancel()));
		assertEquals(LlmClient.LlmException.Kind.UNAVAILABLE, e.kind);
	}

	@Test
	void onlyLocalAddressesCountAsLocal() {
		assertTrue(HttpLlmClient.isLocal("http://localhost:11434"));
		assertTrue(HttpLlmClient.isLocal("http://127.0.0.1:1234/v1"));
		assertFalse(HttpLlmClient.isLocal("http://192.168.0.5:11434"));
		assertFalse(HttpLlmClient.isLocal("https://api.example.com"));
		assertFalse(HttpLlmClient.isLocal("not a url"));
	}
}
