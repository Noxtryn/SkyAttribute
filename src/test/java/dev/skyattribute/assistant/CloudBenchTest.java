package dev.skyattribute.assistant;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import dev.skyattribute.assistant.llm.LlmClient;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.PrintStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.IntFunction;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Der Mess-Befehl für den echten Dienst ({@link CloudBench}) gegen einen Test-Server, der die Messfrage des Dienstes
 * (POST /v1/admin/ask) nachstellt: was gesendet wird (nur Satz, Kontext, Höchstlänge, Admin-Schlüssel), Zahlen und Fehler lesen,
 * Warten nach den Rate-Kopfzeilen, Abbruch bei Free-Größe und nach fünf Fehlern in Folge, der Bericht ohne Adresse und Schlüssel.
 */
class CloudBenchTest {
	private static final String KEY = "admin-key-DO-NOT-LEAK-0123456789abcdef";
	private static final String EMPTY_PLAN = "{\"calls\":[],\"question\":\"\",\"say\":\"\",\"lang\":\"en\"}";

	@TempDir
	Path tmp;
	private HttpServer server;
	private final List<String> bodies = new CopyOnWriteArrayList<>();
	private final List<String> auth = new CopyOnWriteArrayList<>();
	private volatile int status = 200;
	/** Antwort des Dienstes auf die n-te Frage (0, 1, …). */
	private volatile IntFunction<String> answer = n -> ok(0, 250000, 240000, 2400, 2304, 60, null);

	@BeforeEach
	void start() throws IOException {
		server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
		server.createContext("/v1/admin/ask", this::reply);
		server.start();
	}

	@AfterEach
	void stop() {
		server.stop(0);
	}

	private void reply(HttpExchange ex) throws IOException {
		String body = new String(ex.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
		int n = bodies.size();
		bodies.add(body);
		String a = ex.getRequestHeaders().getFirst("Authorization");
		auth.add(a == null ? "" : a);
		byte[] out = (status == 200 ? answer.apply(n) : "{\"error\":\"not found\"}").getBytes(StandardCharsets.UTF_8);
		ex.getResponseHeaders().add("Content-Type", "application/json");
		ex.sendResponseHeaders(status, out.length);
		ex.getResponseBody().write(out);
		ex.close();
	}

	private CloudBench.Admin admin() {
		return new CloudBench.Admin("http://127.0.0.1:" + server.getAddress().getPort(), KEY);
	}

	/** Eine gültige Antwort des Dienstes: leerer Plan, Zahlen, Minuten-Budget; {@code tier} null = ohne Stufe. */
	private static String ok(int n, long limit, long left, int prompt, int cached, int completion, String tier) {
		JsonObject o = new JsonObject();
		o.addProperty("ok", true);
		o.addProperty("code", "ok");
		o.addProperty("providerStatus", 200);
		o.addProperty("content", EMPTY_PLAN);
		o.addProperty("model", "openai/gpt-oss-20b");
		o.addProperty("mode", "strict");
		o.addProperty("maxTokens", 2000);
		o.addProperty("ms", 900 + n);
		o.addProperty("waitedMs", 0);
		o.addProperty("finish", "stop");
		JsonObject t = new JsonObject();
		t.addProperty("prompt", prompt);
		t.addProperty("cached", cached);
		t.addProperty("completion", completion);
		t.addProperty("reasoning", completion / 3);
		o.add("tokens", t);
		JsonObject m = new JsonObject();
		m.addProperty("limit", limit);
		m.addProperty("left", left);
		m.addProperty("reset", "1.5s");
		o.add("minute", m);
		if (tier != null) o.addProperty("tier", tier);
		return o.toString();
	}

	/** Eine abgelehnte Frage: der Plan war nicht gültig (400 json_validate_failed). */
	private static String planError(int failedChars) {
		JsonObject o = new JsonObject();
		o.addProperty("ok", false);
		o.addProperty("code", "plan");
		o.addProperty("providerStatus", 400);
		o.addProperty("providerCode", "json_validate_failed");
		o.addProperty("message", "Failed to generate JSON. Please adjust your prompt.");
		o.addProperty("failedChars", failedChars);
		o.addProperty("failedText", "{\"calls\":[{\"tool\":\"add_goal\" … \"whatever");
		o.addProperty("model", "openai/gpt-oss-20b");
		o.addProperty("mode", "strict");
		o.addProperty("ms", 1500);
		return o.toString();
	}

	private static String text(ByteArrayOutputStream b) {
		return b.toString(StandardCharsets.UTF_8);
	}

	@Test
	void pacingWaitsForTheMinuteBudgetOnlyWhenItIsTooSmall() {
		assertEquals(0, CloudBench.pacingWait(null));
		assertEquals(0, CloudBench.pacingWait(metrics(-1, -1, 2400)), "without the headers nothing is known");
		// reicht: Anleitung 2.400 + Höchstlänge 2.000 = 4.400
		assertEquals(0, CloudBench.pacingWait(metrics(250000, 240000, 2400)));
		assertEquals(0, CloudBench.pacingWait(metrics(250000, 4400, 2400)));
		// 400 Token fehlen bei 250.000 je Minute (4.166,7 je Sekunde): 96 ms + 250 ms Zuschlag
		assertEquals(346, CloudBench.pacingWait(metrics(250000, 4000, 2400)));
		// Free-Größe (8.000 je Minute = 133,3 je Sekunde): 4.400 - 1.000 = 3.400 Token dauern 25,5 s
		assertEquals(25750, CloudBench.pacingWait(metrics(8000, 1000, 2400)));
		assertEquals(60_000, CloudBench.pacingWait(metrics(100, 0, 2400)), "never more than a minute");
	}

	private static CloudBench.Metrics metrics(long limit, long left, int prompt) {
		JsonObject o = new JsonParser().parse(ok(0, limit, left, prompt, 0, 100, null)).getAsJsonObject();
		return CloudBench.Metrics.parse(o);
	}

	@Test
	void theAnswerCapAfterMeasuringIsTheLongestAnswerTimesOnePointFiveButAtLeast800() {
		assertEquals(800, CloudBench.suggestedMaxTokens(0));
		assertEquals(800, CloudBench.suggestedMaxTokens(400));
		assertEquals(800, CloudBench.suggestedMaxTokens(533));
		assertEquals(900, CloudBench.suggestedMaxTokens(600));
		assertEquals(1500, CloudBench.suggestedMaxTokens(1000));
		assertEquals(3000, CloudBench.suggestedMaxTokens(2000));
	}

	@Test
	void costCountsCachedTokensAtHalfPrice() {
		CloudBench.Metrics m = CloudBench.Metrics.parse(JsonParser.parseString(ok(0, 250000, 240000, 2400, 2304, 100, null)).getAsJsonObject());
		// 2.400 rein (2.304 aus dem Cache), 100 raus: 96 x 0,075 + 2.304 x 0,037 + 100 x 0,30 Mikro-Dollar
		assertEquals(96 * 0.075e-6 + 2304 * 0.037e-6 + 100 * 0.30e-6, m.cost(), 1e-12);
		assertEquals(0, CloudBench.Metrics.parse(JsonParser.parseString("{\"ok\":false,\"code\":\"key\"}").getAsJsonObject()).cost(), "no tokens, no cost");
	}

	@Test
	void theClientSendsOnlySentenceContextAndCapWithTheAdminKeyAndReadsTheNumbers() throws Exception {
		CloudBench.BenchClient c = new CloudBench.BenchClient(admin(), 2000);
		LlmClient.Result r = c.chat(new LlmClient.Request(List.of(), null, 320, System.nanoTime() + 5_000_000_000L, false, "wo finde ich glacite walker", "Context:\n- open page: home"),
				LlmClient.Progress.NONE, new LlmClient.Cancel());
		assertEquals(EMPTY_PLAN, r.content());
		assertEquals(List.of("Bearer " + KEY), auth);
		JsonObject sent = JsonParser.parseString(bodies.get(0)).getAsJsonObject();
		assertEquals(List.of("context", "maxTokens", "text"), sent.keySet().stream().sorted().toList(), "nothing else goes to the service");
		assertEquals("wo finde ich glacite walker", sent.get("text").getAsString());
		assertEquals(2000, sent.get("maxTokens").getAsInt());
		CloudBench.Metrics m = c.last;
		assertEquals(2400, m.prompt());
		assertEquals(2304, m.cached());
		assertEquals(60, m.completion());
		assertEquals(20, m.reasoning());
		assertEquals("stop", m.finish());
		assertEquals(250000, m.minuteLimit());
		assertEquals(240000, m.minuteLeft());
	}

	@Test
	void aRefusedPlanShowsItsCodeAndHowFarTheModelGot() throws Exception {
		answer = n -> planError(612);
		CloudBench.BenchClient c = new CloudBench.BenchClient(admin(), 2000);
		LlmClient.LlmException e = assertThrows(LlmClient.LlmException.class, () -> c.chat(new LlmClient.Request(List.of(), null, 320, System.nanoTime() + 5_000_000_000L, false, "hi", ""),
				LlmClient.Progress.NONE, new LlmClient.Cancel()));
		assertEquals("provider error 400 (plan) json_validate_failed", e.getMessage());
		assertEquals(612, c.last.failedChars());
		assertTrue(c.last.failedText().contains("add_goal"));
		// ein Dienst, der die Messfrage nicht kennt oder den Schlüssel ablehnt (404)
		status = 404;
		LlmClient.LlmException gone = assertThrows(LlmClient.LlmException.class, () -> c.chat(new LlmClient.Request(List.of(), null, 320, System.nanoTime() + 5_000_000_000L, false, "hi", ""),
				LlmClient.Progress.NONE, new LlmClient.Cancel()));
		assertEquals(LlmClient.LlmException.Kind.AUTH, gone.kind);
		assertFalse(gone.getMessage().contains(KEY));
	}

	@Test
	void aRunAsksEachSentenceOnceAndWritesAReportWithoutAddressOrKey() throws Exception {
		ByteArrayOutputStream log = new ByteArrayOutputStream();
		List<Long> slept = new ArrayList<>();
		int code = CloudBench.run(admin(), 4, tmp, new PrintStream(log, true, StandardCharsets.UTF_8), slept::add);
		assertEquals(0, code);
		assertEquals(4, bodies.size(), "one call per sentence");
		for (String b : bodies) {
			JsonObject o = JsonParser.parseString(b).getAsJsonObject();
			assertEquals(2000, o.get("maxTokens").getAsInt());
			assertTrue(o.get("context").getAsString().startsWith("Context:"), "the same context line a player would send");
		}
		assertEquals(ModelBench.items().get(0).text(), JsonParser.parseString(bodies.get(0)).getAsJsonObject().get("text").getAsString());
		assertEquals(List.of(), slept, "the budget was big enough, no waiting");
		String start = text(log);
		assertTrue(start.contains("Cloud bench: 4 questions"), start);
		assertTrue(start.contains("Estimated cost about $0.001"), start);
		assertTrue(start.contains("nothing counts towards the daily limits"), start);
		String summary = Files.readString(tmp.resolve("summary.md"), StandardCharsets.UTF_8);
		assertTrue(summary.contains("openai/gpt-oss-20b (cloud)") && summary.contains("Longest answer: 60 tokens"), summary);
		assertTrue(summary.contains("-> node tools/admin.mjs max-tokens 800"), summary);
		assertTrue(summary.contains("qwen3.5:4b (local) 98 % (144/147)"), "the local result for comparison");
		Path details = tmp.resolve("openai_gpt-oss-20b.txt");
		String detail = Files.readString(details, StandardCharsets.UTF_8);
		assertTrue(detail.contains(ModelBench.items().get(0).text()) && detail.contains("tokens 2400 in (2304 from the cache) + 60 out (20 thinking), finish stop"), detail);
		for (String s : List.of(summary, detail, start)) {
			assertFalse(s.contains(KEY) || s.contains("127.0.0.1"), "neither key nor address in anything written or printed");
		}
	}

	@Test
	void theRunWaitsForTheMinuteBudgetBetweenQuestions() throws Exception {
		// nach der ersten Antwort bleiben nur 1.000 von 8.000 Token (kein Free-Alarm: Stufe unbekannt)
		answer = n -> ok(n, 8000, n == 0 ? 1000 : 8000, 2400, 0, 100, null);
		List<Long> slept = new ArrayList<>();
		assertEquals(0, CloudBench.run(admin(), 3, tmp, new PrintStream(new ByteArrayOutputStream()), slept::add));
		assertEquals(List.of(25750L), slept, "once, before the second question");
	}

	@Test
	void aFreeSizeAccountStopsTheWholeRunAfterTheFirstAnswerAndNamesASample() throws Exception {
		answer = n -> ok(n, 8000, 7000, 2400, 2304, 60, "free");
		ByteArrayOutputStream log = new ByteArrayOutputStream();
		int code = CloudBench.run(admin(), 147, tmp, new PrintStream(log, true, StandardCharsets.UTF_8), ms -> fail("no waiting"));
		assertEquals(3, code);
		assertEquals(1, bodies.size(), "only the first question was asked");
		String s = text(log);
		assertTrue(s.contains("Free plan size") && s.contains("more than half of the 200,000") && s.contains("-PbenchLimit=34"), s);
		assertFalse(s.contains("Upgrade to Developer under Settings > Billing"), "Free is the plan, not an error: " + s);
		assertTrue(Files.readString(tmp.resolve("summary.md"), StandardCharsets.UTF_8).contains("ABORTED"));
	}

	@Test
	void aFreeSizeAccountMayRunASmallSample() throws Exception {
		answer = n -> ok(n, 8000, 7000, 2400, 2304, 60, "free");
		ByteArrayOutputStream log = new ByteArrayOutputStream();
		int code = CloudBench.run(admin(), 20, tmp, new PrintStream(log, true, StandardCharsets.UTF_8), ms -> fail("no waiting"));
		assertEquals(0, code);
		assertEquals(20, bodies.size(), "the whole sample was asked");
		String s = text(log);
		assertTrue(s.contains("this sample uses about 58,000 of the 200,000 tokens Free allows per day"), s);
		assertTrue(Files.readString(tmp.resolve("summary.md"), StandardCharsets.UTF_8).contains("account Free plan size"));
	}

	@Test
	void developerSizeIsNamedInTheReportAndTheRunGoesOn() throws Exception {
		answer = n -> ok(n, 250000, 240000, 2400, 2304, 60, "developer");
		assertEquals(0, CloudBench.run(admin(), 3, tmp, new PrintStream(new ByteArrayOutputStream()), ms -> fail("no waiting")));
		assertEquals(3, bodies.size());
		assertTrue(Files.readString(tmp.resolve("summary.md"), StandardCharsets.UTF_8).contains("account Developer (250000 tokens per minute)"));
	}

	@Test
	void fiveErrorsInARowStopTheRunAndTheReportKeepsWhatTheProviderSaid() throws Exception {
		answer = n -> planError(612 + n);
		ByteArrayOutputStream log = new ByteArrayOutputStream();
		int code = CloudBench.run(admin(), 20, tmp, new PrintStream(log, true, StandardCharsets.UTF_8), ms -> {});
		assertEquals(1, code);
		assertEquals(5, bodies.size());
		assertTrue(text(log).contains("Stopped after 5 errors in a row"), text(log));
		String summary = Files.readString(tmp.resolve("summary.md"), StandardCharsets.UTF_8);
		assertTrue(summary.contains("plan json_validate_failed") && summary.contains("ABORTED"), summary);
		String detail = Files.readString(tmp.resolve("openai_gpt-oss-20b.txt"), StandardCharsets.UTF_8);
		assertTrue(detail.contains("the model had written 612 characters when the provider stopped it"), detail);
		// ein Fehler zwischendurch bricht nicht ab
		bodies.clear();
		answer = n -> n % 3 == 1 ? planError(300) : ok(n, 250000, 240000, 2400, 2304, 60, "developer");
		assertEquals(0, CloudBench.run(admin(), 9, tmp, new PrintStream(new ByteArrayOutputStream()), ms -> {}));
		assertEquals(9, bodies.size());
	}

	@Test
	void aRefusedKeyStopsAtOnce() throws Exception {
		status = 404;
		ByteArrayOutputStream log = new ByteArrayOutputStream();
		assertEquals(2, CloudBench.run(admin(), 10, tmp, new PrintStream(log, true, StandardCharsets.UTF_8), ms -> {}));
		assertEquals(1, bodies.size());
		assertFalse(text(log).contains(KEY));
	}

	@Test
	void theLongestAnswerAndThinkingTokensAreInTheSummary() throws Exception {
		answer = n -> ok(n, 250000, 240000, 2400, 2304, n == 2 ? 733 : 60, "developer");
		assertEquals(0, CloudBench.run(admin(), 4, tmp, new PrintStream(new ByteArrayOutputStream()), ms -> {}));
		String summary = Files.readString(tmp.resolve("summary.md"), StandardCharsets.UTF_8);
		assertTrue(summary.contains("Longest answer: 733 tokens") && summary.contains("max(800, 733 x 1.5) = 1100 -> node tools/admin.mjs max-tokens 1100"), summary);
		assertTrue(summary.contains("of them thinking"), summary);
	}
}
