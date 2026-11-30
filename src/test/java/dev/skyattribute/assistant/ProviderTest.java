package dev.skyattribute.assistant;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import dev.skyattribute.assistant.llm.CloudClient;
import dev.skyattribute.assistant.llm.ConsentGate;
import dev.skyattribute.assistant.llm.HttpLlmClient;
import dev.skyattribute.assistant.llm.LlmClient;
import dev.skyattribute.config.KeyStore;
import dev.skyattribute.config.ModPaths;
import dev.skyattribute.config.Settings;
import dev.skyattribute.data.ShardData;
import dev.skyattribute.data.ShardDataLoader;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.io.InputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Anbieter-Schicht: eigener Schlüssel (OpenAI-kompatibel, ohne Streaming), SkyAttribute Cloud und Einwilligung, gegen einen
 * Test-Server mit aufgezeichneten bzw. nachgebauten Antworten (src/test/resources/llm). Dazu: Grenze erreicht, kaputte
 * Antwort, Schlüssel abgelehnt, und der Schlüssel steht in keiner Datei außer seiner eigenen.
 */
class ProviderTest {
	private static final String KEY = "sk-test-DO-NOT-LEAK-7f3a9c";
	private static ShardData data;
	private HttpServer server;
	private final List<String> bodies = new CopyOnWriteArrayList<>();
	private final List<String> auth = new CopyOnWriteArrayList<>();
	private final List<String> agents = new CopyOnWriteArrayList<>();
	private volatile int status = 200;
	private volatile String answer = "llm/openai-remote-plan.json";

	@BeforeAll
	static void load() throws IOException {
		data = ShardDataLoader.loadBundled();
	}

	@BeforeEach
	void start() throws IOException {
		server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
		server.createContext("/v1/chat/completions", this::reply);
		server.createContext("/v1/plan", this::reply);
		server.createContext("/v1/health", ex -> send(ex, 200, "{\"ok\":true,\"model\":\"openai/gpt-oss-20b\"}"));
		server.start();
	}

	@AfterEach
	void stop() {
		server.stop(0);
		ModPaths.override(null);
		KeyStore.reload();
		Lang.setting = Lang.AUTO;
	}

	private void reply(HttpExchange ex) throws IOException {
		bodies.add(new String(ex.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
		String a = ex.getRequestHeaders().getFirst("Authorization");
		auth.add(a == null ? "" : a);
		String ua = ex.getRequestHeaders().getFirst("User-Agent");
		agents.add(ua == null ? "" : ua);
		String body;
		if (status == 200) {
			try (InputStream in = getClass().getClassLoader().getResourceAsStream(answer)) {
				body = answer.endsWith("broken") ? "{\"choices\":[{\"message\":{\"content\":\"{\\\"calls\\\":[{\\\"tool\\\"" : new String(in.readAllBytes(), StandardCharsets.UTF_8);
			}
		} else if (errorBody != null) body = errorBody;
		else body = status == 429 ? "{\"error\":\"limit\",\"scope\":\"install\"}" : "{\"error\":\"invalid api key " + KEY + "\"}";
		if (delayMillis > 0) {
			try {
				Thread.sleep(delayMillis);
			} catch (InterruptedException e) {
				Thread.currentThread().interrupt();
			}
		}
		send(ex, status, body);
	}

	private volatile String errorBody;
	private volatile long delayMillis;
	private static final String ID = "0123456789abcdef0123456789abcdef";

	/** Merkt, was der Cloud-Client über den Dienst erfährt. */
	private static final class Events implements CloudClient.Listener {
		final List<String> seen = new CopyOnWriteArrayList<>();

		@Override
		public void left(int left) {
			seen.add("left " + left);
		}

		@Override
		public void limit() {
			seen.add("limit");
		}

		@Override
		public void off(String message) {
			seen.add("off " + message);
		}

		@Override
		public void outdated(String minVersion) {
			seen.add("outdated " + minVersion);
		}

		@Override
		public void unreachable() {
			seen.add("unreachable");
		}
	}

	private CloudClient cloud(Events e) {
		return new CloudClient(url(), ID, "0.13.0", e);
	}

	private static void send(HttpExchange ex, int code, String body) throws IOException {
		byte[] b = body.getBytes(StandardCharsets.UTF_8);
		ex.getResponseHeaders().add("Content-Type", "application/json");
		ex.sendResponseHeaders(code, b.length);
		ex.getResponseBody().write(b);
		ex.close();
	}

	private String url() {
		return "http://127.0.0.1:" + server.getAddress().getPort();
	}

	private HttpLlmClient ownKey() {
		return new HttpLlmClient(new LlmClient.Config(url() + "/v1", "openai/gpt-oss-20b", LlmClient.Config.Protocol.OPENAI, 0, false, false, 0),
				new HttpLlmClient.Remote(KEY, "low"));
	}

	private static Reply ask(LlmClient c, String text) {
		return new ModelAssistant(c, new LocalAssistant(), 10).options(false, false).respond(text, List.of(), new MemoryWorld(data),
				Assistant.PageContext.NONE);
	}

	@Test
	void ownKeyAnswersAndTheKeyOnlyTravelsInTheHeader() {
		Reply r = ask(ownKey(), "max hunter fortune please");
		assertEquals(Reply.Source.MODEL, r.source());
		assertEquals("cloud", r.via(), "the badge says Model (cloud)");
		assertEquals("GOAL_STAT", r.intent());
		assertEquals(List.of("Bearer " + KEY), auth);
		assertEquals(List.of(HttpLlmClient.USER_AGENT), agents, "the mod names itself (a protection in front of some APIs refuses library defaults)");
		JsonObject sent = JsonParser.parseString(bodies.get(0)).getAsJsonObject();
		assertFalse(sent.get("stream").getAsBoolean(), "structured output without streaming (Groq needs that)");
		assertEquals("low", sent.get("reasoning_effort").getAsString());
		assertEquals("json_schema", sent.getAsJsonObject("response_format").get("type").getAsString());
		assertFalse(bodies.get(0).contains(KEY), "never in the body");
	}

	@Test
	void keyRejectedLimitAndBrokenAnswerFallBackWithAShortReason() {
		status = 401;
		Reply r = ask(ownKey(), "max hunter fortune please");
		assertEquals(Reply.Source.LOCAL, r.source());
		assertTrue(r.plainText().contains(Texts.t(r.lang(), "model.key")), r.plainText());
		assertFalse(r.plainText().contains(KEY));
		status = 429;
		r = ask(ownKey(), "max hunter fortune please");
		assertTrue(r.plainText().contains(Texts.t(r.lang(), "model.limit")), r.plainText());
		status = 200;
		answer = "llm/broken";
		r = ask(ownKey(), "max hunter fortune please");
		assertEquals(Reply.Source.LOCAL, r.source());
		assertTrue(r.plainText().contains(Texts.t(r.lang(), "model.bad")), r.plainText());
		assertEquals("GOAL_STAT", r.intent(), "the rules still understand it");
	}

	@Test
	void cloudGetsOnlyTheSentenceTheContextAndARandomId() {
		answer = "llm/cloud-plan.json";
		CloudClient cloud = cloud(new Events());
		Reply r = ask(cloud, "wo finde ich glacite walker");
		assertEquals(Reply.Source.MODEL, r.source());
		assertEquals("cloud", r.via());
		assertEquals("WHERE", r.intent());
		assertEquals(Lang.DE, r.lang());
		assertEquals(1, bodies.size(), "exactly one call per question (the sentence above the table comes from the mod)");
		JsonObject sent = JsonParser.parseString(bodies.get(0)).getAsJsonObject();
		assertEquals(Set.of("v", "install", "text", "context", "mod"), sent.keySet(), "nothing else leaves the PC");
		assertEquals("0.13.0", sent.get("mod").getAsString());
		assertEquals("wo finde ich glacite walker", sent.get("text").getAsString());
		assertTrue(sent.get("context").getAsString().length() <= CloudClient.MAX_CONTEXT);
		assertFalse(bodies.get(0).contains("SkyAttrTest") || bodies.get(0).contains("uuid"), "no player name, no UUID");
		assertTrue(auth.get(0).isEmpty(), "no key goes to the cloud");
		// lange Sätze werden gekürzt
		bodies.clear();
		ask(cloud, "x".repeat(500));
		assertEquals(CloudClient.MAX_TEXT, JsonParser.parseString(bodies.get(0)).getAsJsonObject().get("text").getAsString().length());
	}

	@Test
	void cloudLimitReachedMeansTheRulesAnswerWithAReason() {
		status = 429;
		Events e = new Events();
		Reply r = ask(cloud(e), "how many newt do i have");
		assertEquals(Reply.Source.LOCAL, r.source());
		assertEquals("STOCK_INFO", r.intent());
		assertTrue(r.plainText().contains(Texts.t(Lang.EN, "model.limit")), r.plainText());
		assertTrue(e.seen.contains("limit"), e.seen.toString());
	}

	@Test
	void serviceSwitchedOffMeansQuietRules() {
		status = 503;
		errorBody = "{\"error\":\"off\",\"message\":\"Wartung bis 18 Uhr\"}";
		Events e = new Events();
		Reply r = ask(cloud(e), "max hunter fortune please");
		assertEquals(Reply.Source.LOCAL, r.source());
		assertEquals("GOAL_STAT", r.intent());
		assertFalse(r.plainText().contains("simple answer") || r.plainText().contains("einfache Antwort"), "no error line at every answer: " + r.plainText());
		assertEquals(List.of("off Wartung bis 18 Uhr"), e.seen);
		// "busy" (Grenze beim Anbieter) ist kein Abschalten
		errorBody = "{\"error\":\"busy\",\"scope\":\"provider\"}";
		Events busy = new Events();
		ask(cloud(busy), "max hunter fortune please");
		assertFalse(busy.seen.stream().anyMatch(s -> s.startsWith("off")), busy.seen.toString());
		errorBody = "{\"error\":\"provider error 429\",\"code\":\"rate\",\"scope\":\"provider\",\"left\":5}";
		Events rate = new Events();
		ask(cloud(rate), "max hunter fortune please");
		assertFalse(rate.seen.stream().anyMatch(s -> s.startsWith("off")), rate.seen.toString());
	}

	/** cloudCheck und der Test-Knopf zeigen, was der Dienst sagt ("provider error 403 (denied)"), nicht nur "HTTP 502". */
	@Test
	void cloudErrorsCarryTheServiceTextAndCode() {
		CloudClient c = cloud(new Events());
		status = 502;
		errorBody = "{\"error\":\"provider error 403\",\"code\":\"denied\",\"left\":5}";
		LlmClient.LlmException ex = assertThrows(LlmClient.LlmException.class, () -> c.chat(planRequest("hi"), LlmClient.Progress.NONE, new LlmClient.Cancel()));
		assertEquals(LlmClient.LlmException.Kind.HTTP, ex.kind);
		assertEquals("SkyAttribute Cloud HTTP 502: provider error 403 (denied)", ex.getMessage());
		status = 503;
		errorBody = "{\"error\":\"provider error 429\",\"code\":\"rate\",\"scope\":\"provider\",\"left\":5}";
		ex = assertThrows(LlmClient.LlmException.class, () -> c.chat(planRequest("hi"), LlmClient.Progress.NONE, new LlmClient.Cancel()));
		assertEquals(LlmClient.LlmException.Kind.UNAVAILABLE, ex.kind);
		assertEquals("SkyAttribute Cloud busy: provider error 429 (rate)", ex.getMessage());
		status = 504;
		errorBody = "{\"error\":\"provider timeout\",\"code\":\"timeout\",\"left\":5}";
		ex = assertThrows(LlmClient.LlmException.class, () -> c.chat(planRequest("hi"), LlmClient.Progress.NONE, new LlmClient.Cancel()));
		assertEquals("model too slow: provider timeout", ex.getMessage(), "the code is already in the text");
		// fremde Zeichen und lange Texte kommen nicht in die Texte der Mod
		status = 502;
		errorBody = "{\"error\":\"<b>" + "x".repeat(200) + "</b>\",\"code\":\"weird\\nline\"}";
		ex = assertThrows(LlmClient.LlmException.class, () -> c.chat(planRequest("hi"), LlmClient.Progress.NONE, new LlmClient.Cancel()));
		assertTrue(ex.getMessage().length() < 140, ex.getMessage());
		assertFalse(ex.getMessage().contains("<") || ex.getMessage().contains("\n"), ex.getMessage());
		// ohne lesbaren Rumpf bleibt es beim Status
		errorBody = "upstream broke";
		ex = assertThrows(LlmClient.LlmException.class, () -> c.chat(planRequest("hi"), LlmClient.Progress.NONE, new LlmClient.Cancel()));
		assertEquals("SkyAttribute Cloud HTTP 502", ex.getMessage());
	}

	private static LlmClient.Request planRequest(String text) {
		return new LlmClient.Request(List.of(LlmClient.Msg.user(text)), ModelPlan.schema(), 320, System.nanoTime() + 5_000_000_000L, true, text,
				"Context:\n- open page: home");
	}

	@Test
	void tooOldModIsQuietAndReported() {
		status = 426;
		errorBody = "{\"error\":\"update\",\"minVersion\":\"0.14.0\"}";
		Events e = new Events();
		Reply r = ask(cloud(e), "wie viele newt habe ich");
		assertEquals(Reply.Source.LOCAL, r.source());
		assertFalse(r.plainText().contains("einfache Antwort"), r.plainText());
		assertEquals(List.of("outdated 0.14.0"), e.seen);
	}

	@Test
	void slowServiceMeansRulesWithinTheDeadline() {
		delayMillis = 4000;
		Events e = new Events();
		long t0 = System.nanoTime();
		Reply r = new ModelAssistant(cloud(e), new LocalAssistant(), 1).options(false, false).respond("max hunter fortune please", List.of(),
				new MemoryWorld(data), Assistant.PageContext.NONE);
		long ms = (System.nanoTime() - t0) / 1_000_000;
		assertEquals(Reply.Source.LOCAL, r.source());
		assertTrue(ms < 2500, "rules after the deadline, not after the service: " + ms + " ms");
		assertTrue(r.plainText().contains(Texts.t(Lang.EN, "model.slow")), r.plainText());
		assertTrue(e.seen.contains("unreachable"), "pause before asking again: " + e.seen);
	}

	@Test
	void statusTellsTheModWhatIsLeftAndCountsNothing() throws Exception {
		server.createContext("/v1/status", ex -> {
			bodies.add("status " + ex.getRequestURI().getQuery());
			send(ex, 200, "{\"ok\":true,\"enabled\":true,\"minVersion\":\"\",\"update\":false,\"message\":\"Neu: Fusion-Helfer\",\"limit\":40,\"left\":28,\"blocked\":null,"
					+ "\"model\":\"openai/gpt-oss-20b\"}");
		});
		Events e = new Events();
		CloudClient c = cloud(e);
		CloudClient.Status s = c.status(true);
		assertTrue(s.enabled());
		assertEquals(28, s.left());
		assertEquals("Neu: Fusion-Helfer", s.message());
		assertEquals("openai/gpt-oss-20b", s.model(), "the header names the model (Phase 16)");
		assertEquals("GPT-OSS 20B", ModelNames.display(s.model()));
		assertEquals("", CloudClient.Status.parse("{\"ok\":true,\"enabled\":true}").model(), "an older service sends no model");
		assertEquals(List.of("left 28"), e.seen);
		assertFalse(c.statusUri(false).contains("install="), "without consent no id");
		assertTrue(c.statusUri(true).contains("install=" + ID));
		assertTrue(bodies.getFirst().contains("mod=0.13.0"));
		assertEquals(LlmClient.State.READY, c.health().state());
	}

	@Test
	void withoutConsentNothingIsSent() {
		LlmClient gated = new ConsentGate(cloud(new Events()), () -> false);
		Reply r = ask(gated, "how many newt do i have");
		assertEquals(Reply.Source.LOCAL, r.source());
		assertTrue(r.plainText().contains(Texts.t(Lang.EN, "model.consent")), r.plainText());
		assertEquals(LlmClient.State.ERROR, gated.health().state());
		assertTrue(bodies.isEmpty(), "no request, not even a health check");
		LlmClient keyGated = new ConsentGate(ownKey(), () -> false);
		ask(keyGated, "max hunter fortune please");
		assertTrue(bodies.isEmpty() && auth.isEmpty());
	}

	@Test
	void theKeyIsInNoFileButItsOwn(@TempDir Path dir) throws IOException {
		ModPaths.override(dir);
		KeyStore.reload();
		KeyStore.set(KEY);
		Settings.get().keyUrl = url() + "/v1";
		Settings.get().consentKey = url() + "/v1";
		Settings.save();
		// ein Fehler, dessen Text den Schlüssel spiegelt, und ein Lern-Eintrag
		status = 500;
		Reply r = ask(ownKey(), "max hunter fortune please");
		assertFalse(r.plainText().contains(KEY));
		// was in Berichte und Lern-Dateien gehen könnte: die Antwort samt Fehlergrund
		Files.writeString(dir.resolve("report.txt"), r.plainText() + System.lineSeparator() + r.thought(), StandardCharsets.UTF_8);
		assertFalse(ownKey().toString().contains(KEY));
		assertFalse(new HttpLlmClient.Remote(KEY, "low").toString().contains(KEY));
		assertEquals("••••9c", KeyStore.masked().substring(0, 4) + KeyStore.masked().substring(KeyStore.masked().length() - 2));
		List<String> holders = new ArrayList<>();
		try (Stream<Path> files = Files.walk(dir)) {
			for (Path f : files.filter(Files::isRegularFile).toList()) {
				if (Files.readString(f, StandardCharsets.UTF_8).contains(KEY)) holders.add(dir.relativize(f).toString());
			}
		}
		assertEquals(List.of("api-key.txt"), holders);
	}
}
