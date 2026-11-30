package dev.skyattribute.assistant;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.skyattribute.assistant.llm.LlmClient;
import dev.skyattribute.data.ShardData;
import dev.skyattribute.data.ShardDataLoader;

import java.io.IOException;
import java.io.PrintStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Misst die ausgerollte SkyAttribute Cloud mit denselben 147 Sätzen wie {@code modelBench}: {@code gradlew cloudBench
 * [-PbenchLimit=N]}. Nur für den Besitzer des Dienstes (Adresse und Admin-Schlüssel stehen in {@code ~/.skyattribute-cloud/admin.json},
 * von {@code node tools/admin.mjs setup}). Jeder Satz geht einzeln über {@code POST /v1/admin/ask} durch denselben Weg wie die Frage
 * eines Spielers (Anleitung, Schema, Prüfung des Plans, Warten bei "rate", die Namen löst dann die Mod auf), zählt aber nicht zu den
 * Tagesgrenzen. Die Höchstlänge der Antwort ist beim Messen 2.000 Token, damit nichts abgeschnitten wird und die echte größte Länge
 * sichtbar ist. Gespeichert werden nur die Testsätze der Mod und die Antworten dazu, nie etwas aus dem Spielerbetrieb; der Bericht
 * nennt weder Adresse noch Schlüssel. Bericht: build/cloud-bench/summary.md und je Modell eine Datei mit jedem Satz.
 */
public final class CloudBench {
	/** Groq openai/gpt-oss-20b, Preise der Modellseite am 29.11.2026: Dollar je Token rein, rein aus dem Cache, raus. */
	static final double PRICE_IN = 0.075e-6, PRICE_CACHED = 0.037e-6, PRICE_OUT = 0.30e-6;
	/** Höchstlänge der Antwort nur beim Messen (der Dienst nimmt sonst seine eigene Einstellung). */
	static final int MAX_TOKENS = 2000;
	/** Unter so vielen Token je Minute hat ein Groq-Konto Free-Größe (Developer: 250.000). */
	static final int FREE_SIZE_TPM = 50_000;
	/** Groq Free: Token am Tag, und was eine Frage ungefähr kostet (docs/CLOUD-SETUP.md, "Groq-Grenzen"). */
	static final long FREE_DAY_TOKENS = 200_000, TOKENS_PER_QUESTION = 2_900;
	/** Auf Free darf die Messung höchstens so viel vom Tagesvorrat nehmen (der Rest ist für Spieler und die Probe). */
	static final double FREE_BENCH_SHARE = 0.5;
	static final int MAX_ERRORS_IN_A_ROW = 5;
	/** Grobe Schätzung für die Dauer vor dem Start. */
	static final double SECONDS_PER_QUESTION = 3.0;
	/** Zum Vergleich (docs/ASSISTANT.md, 29.11.2026): lokales Modell, dieselben Sätze, dieselbe Anleitung. */
	static final String LOCAL_REFERENCE = "qwen3.5:4b (local) 98 % (144/147), the rules alone 88 % (129/147); see docs/ASSISTANT.md";

	private CloudBench() {}

	/** Warten (der Test gibt eine Funktion, die nur die Zeit merkt). */
	interface Sleeper {
		void sleep(long millis) throws InterruptedException;
	}

	/** Adresse und Admin-Schlüssel des Besitzers; nur im Benutzerordner, nie im Projekt. */
	record Admin(String url, String key) {
		static Admin load() throws IOException {
			String file = System.getenv("SKYATTRIBUTE_ADMIN_FILE");
			Path p = file != null && !file.isBlank() ? Path.of(file) : Path.of(System.getProperty("user.home"), ".skyattribute-cloud", "admin.json");
			JsonObject o = JsonParser.parseString(Files.readString(p, StandardCharsets.UTF_8)).getAsJsonObject();
			String url = o.get("url").getAsString().replaceAll("/+$", "");
			String key = o.get("key").getAsString();
			if (url.isEmpty() || key.isEmpty()) throw new IOException("empty address or key");
			return new Admin(url, key);
		}
	}

	/** Was der Dienst zu einer Frage meldet (POST /v1/admin/ask); -1 = unbekannt. */
	record Metrics(boolean ok, String code, int providerStatus, int prompt, int cached, int completion, int reasoning, String finish, long ms, long waitedMs,
			long minuteLimit, long minuteLeft, String tier, String model, String mode, int maxTokens, String message, String providerCode, String limitKind,
			int failedChars, String failedText, int rawChars, String raw) {
		static Metrics parse(JsonObject o) {
			JsonObject t = o.has("tokens") && o.get("tokens").isJsonObject() ? o.getAsJsonObject("tokens") : new JsonObject();
			JsonObject m = o.has("minute") && o.get("minute").isJsonObject() ? o.getAsJsonObject("minute") : new JsonObject();
			return new Metrics(bool(o, "ok"), str(o, "code"), (int) num(o, "providerStatus"), (int) num(t, "prompt"), (int) num(t, "cached"), (int) num(t, "completion"),
					(int) num(t, "reasoning"), str(o, "finish"), Math.max(0, num(o, "ms")), Math.max(0, num(o, "waitedMs")), num(m, "limit"), num(m, "left"), str(o, "tier"),
					str(o, "model"), str(o, "mode"), (int) num(o, "maxTokens"), str(o, "message"), str(o, "providerCode"), str(o, "limitKind"), (int) num(o, "failedChars"),
					str(o, "failedText"), (int) num(o, "rawChars"), str(o, "raw"));
		}

		/** Preis dieser Frage in Dollar (Token aus dem Zwischenspeicher zum halben Preis; Denk-Token stecken in "completion"). */
		double cost() {
			if (prompt < 0) return 0;
			int c = Math.max(0, cached);
			return (prompt - c) * PRICE_IN + c * PRICE_CACHED + Math.max(0, completion) * PRICE_OUT;
		}
	}

	private static boolean bool(JsonObject o, String k) {
		return o.has(k) && o.get(k).isJsonPrimitive() && o.get(k).getAsBoolean();
	}

	private static String str(JsonObject o, String k) {
		return o.has(k) && o.get(k).isJsonPrimitive() ? o.get(k).getAsString() : "";
	}

	private static long num(JsonObject o, String k) {
		try {
			return o.has(k) && o.get(k).isJsonPrimitive() ? (long) o.get(k).getAsDouble() : -1;
		} catch (RuntimeException e) {
			return -1;
		}
	}

	/**
	 * Der Weg zum Dienst: wie {@code CloudClient}, nur über die Messfrage des Besitzers. Merkt sich die Zahlen der letzten Frage
	 * ({@link #last}); bei einer Ablehnung wirft er eine {@link LlmClient.LlmException} mit dem kurzen Code des Dienstes.
	 */
	static final class BenchClient implements LlmClient {
		private final HttpClient http = HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1).connectTimeout(Duration.ofSeconds(5)).build();
		private final Admin admin;
		private final int maxTokens;
		volatile Metrics last;

		BenchClient(Admin admin, int maxTokens) {
			this.admin = admin;
			this.maxTokens = maxTokens;
		}

		@Override
		public String via() {
			return "cloud";
		}

		@Override
		public boolean canWriteText() {
			return false;
		}

		@Override
		public Health health() {
			return new Health(State.READY, "SkyAttribute Cloud", "", List.of(), "Ready");
		}

		@Override
		public Result chat(Request r, Progress p, Cancel cancel) throws LlmException {
			last = null;
			JsonObject body = new JsonObject();
			body.addProperty("text", r.userText());
			body.addProperty("context", r.context());
			body.addProperty("maxTokens", maxTokens);
			HttpResponse<String> resp;
			try {
				resp = http.send(HttpRequest.newBuilder(URI.create(admin.url() + "/v1/admin/ask")).timeout(Duration.ofSeconds(60))
						.header("Authorization", "Bearer " + admin.key()).header("Content-Type", "application/json")
						.POST(HttpRequest.BodyPublishers.ofString(body.toString(), StandardCharsets.UTF_8)).build(), HttpResponse.BodyHandlers.ofString());
			} catch (InterruptedException e) {
				Thread.currentThread().interrupt();
				throw new LlmException(LlmException.Kind.CANCELLED, "interrupted");
			} catch (java.net.http.HttpTimeoutException e) {
				throw new LlmException(LlmException.Kind.TIMEOUT, "the service did not answer within 60 s");
			} catch (Exception e) {
				throw new LlmException(LlmException.Kind.UNAVAILABLE, "the service is not reachable");
			}
			if (resp.statusCode() == 404) {
				throw new LlmException(LlmException.Kind.AUTH, "the service refuses the admin key or is older than this tool (HTTP 404): node tools/admin.mjs setup <address>, "
						+ "and npx wrangler deploy");
			}
			JsonObject o = null;
			try {
				JsonElement e = JsonParser.parseString(resp.body() == null ? "" : resp.body());
				if (e.isJsonObject()) o = e.getAsJsonObject();
			} catch (RuntimeException e) {
				o = null;
			}
			if (resp.statusCode() != 200 || o == null) throw new LlmException(LlmException.Kind.HTTP, "the service answered HTTP " + resp.statusCode() + (o != null && o.has("error") ? " (" + str(o, "error") + ")" : ""));
			Metrics m = Metrics.parse(o);
			last = m;
			if (!m.ok()) {
				// "provider error 400 (plan)": wie die Mod ihn aus dem Dienst bekäme, dazu der Grund (json_validate_failed, TPD, …)
				String why = !m.providerCode().isEmpty() ? m.providerCode() : m.limitKind();
				throw new LlmException(LlmException.Kind.HTTP, "provider error " + (m.providerStatus() > 0 ? m.providerStatus() + " " : "") + "(" + m.code() + ")"
						+ (why.isEmpty() ? "" : " " + why));
			}
			return new Result(str(o, "content").trim(), "", 0, m.ms(), 0, Math.max(0, m.completion()));
		}

		@Override
		public void unload() {}

		@Override
		public Memory memory() {
			return new Memory(-1, -1);
		}
	}

	/** Ein Satz mit allem, was dazu gemeldet wurde. */
	record Row(ModelBench.Item item, ModelAssistant.Understanding u, Metrics m, long ms, ModelBench.Verdict verdict) {
		boolean error() {
			return u.error() != null;
		}
	}

	/**
	 * Wie lange vor der nächsten Frage gewartet wird, damit das Minuten-Budget reicht. Grundlage sind die Kopfzeilen der letzten
	 * Antwort (verbleibende Token und Token je Minute): reicht der Rest nicht für die nächste Anfrage (Anleitung plus Höchstlänge, im
	 * ungünstigen Fall rechnet der Anbieter beim Eingang beides), wartet der Lauf, bis sich das Budget aufgefüllt hat. 0 = gleich weiter.
	 */
	static long pacingWait(Metrics last) {
		if (last == null || last.minuteLimit() <= 0 || last.minuteLeft() < 0) return 0;
		long need = Math.max(0, last.prompt()) + MAX_TOKENS;
		if (last.minuteLeft() >= need) return 0;
		double perSecond = last.minuteLimit() / 60.0;
		long ms = (long) Math.ceil((need - last.minuteLeft()) / perSecond * 1000) + 250;
		return Math.min(ms, 60_000);
	}

	/** Höchstlänge der Antwort nach der Messung: größte gemessene Länge × 1,5, mindestens 800 (Vorgabe des Planers). */
	static int suggestedMaxTokens(int longest) {
		return Math.max(800, (int) Math.ceil(Math.max(0, longest) * 1.5));
	}

	public static void main(String[] args) throws Exception {
		int limit = args.length > 0 && !args[0].isBlank() ? Integer.parseInt(args[0].trim()) : Integer.MAX_VALUE;
		Admin admin;
		try {
			admin = Admin.load();
		} catch (IOException | RuntimeException e) {
			System.out.println("No admin address and key found. In the cloud folder run once:  node tools/admin.mjs setup https://skyattribute-cloud.<your-name>.workers.dev");
			System.out.println("(they are kept in ~/.skyattribute-cloud/admin.json; SKYATTRIBUTE_ADMIN_FILE names another file)");
			System.exit(2);
			return;
		}
		System.exit(run(admin, limit, Path.of("build", "cloud-bench"), System.out, Thread::sleep));
	}

	/** Der ganze Lauf; 0 = fertig, 1 = abgebrochen (Fehler), 2 = Schlüssel oder Dienst unbrauchbar, 3 = Konto hat Free-Größe. */
	static int run(Admin admin, int limit, Path outDir, PrintStream out, Sleeper sleeper) throws Exception {
		ShardData d = ShardDataLoader.loadBundled();
		LocalAssistant local = new LocalAssistant();
		List<ModelBench.Item> all = ModelBench.items();
		List<ModelBench.Item> items = all.subList(0, Math.max(0, Math.min(limit, all.size())));
		BenchClient client = new BenchClient(admin, MAX_TOKENS);
		ModelAssistant ma = new ModelAssistant(client, local, 60);
		MemoryWorld w = ModelBench.world(d);
		int n = items.size();
		out.printf(Locale.ROOT, "Cloud bench: %d questions, one at a time, through the real service (admin key; nothing counts towards the daily limits).%n", n);
		out.printf(Locale.ROOT, "Estimated cost about $%.3f (%d x $0.0003), duration about %d minutes. Answer cap while measuring: %d tokens.%n", n * 0.0003, n,
				(int) Math.ceil(n * SECONDS_PER_QUESTION / 60), MAX_TOKENS);
		out.println("Only the repository's test sentences are sent; the report keeps nothing else.");

		List<Row> rows = new ArrayList<>();
		String abort = null;
		int abortCode = 0, errorsInARow = 0;
		boolean tierSeen = false;
		Metrics previous = null;
		for (ModelBench.Item it : items) {
			long wait = pacingWait(previous);
			if (wait > 0) {
				out.printf(Locale.ROOT, "%nwaiting %.1f s for the minute budget (%d of %d tokens left)%n", wait / 1000.0, previous.minuteLeft(), previous.minuteLimit());
				sleeper.sleep(wait);
			}
			long t0 = System.nanoTime();
			ModelAssistant.Understanding u = ma.understand(it.text(), w, Assistant.PageContext.NONE);
			long ms = (System.nanoTime() - t0) / 1_000_000;
			Metrics m = client.last;
			Row row = new Row(it, u, m, ms, ModelBench.judge(it, u, ms, d, local));
			rows.add(row);
			previous = m;
			out.print(row.error() ? "!" : row.verdict().good() ? "." : "x");
			out.flush();
			if (row.error()) errorsInARow++;
			else errorsInARow = 0;
			if (u.error() != null && u.error().startsWith("AUTH")) {
				abort = u.error();
				abortCode = 2;
				break;
			}
			// Free-Größe (Groq: unter 50.000 Token je Minute): der ganze Lauf (147 Fragen) sprengt dort die 200.000 am Tag, eine kleine Stichprobe nicht
			if (!tierSeen && m != null && !m.tier().isEmpty()) {
				tierSeen = true;
				if (m.tier().equals("free")) {
					long need = n * TOKENS_PER_QUESTION, allowed = (long) (FREE_DAY_TOKENS * FREE_BENCH_SHARE);
					if (need > allowed) {
						int sample = (int) (allowed / TOKENS_PER_QUESTION);
						abort = "Stopped: this account runs at Free plan size (" + m.minuteLimit() + " tokens per minute). " + n + " questions of about "
								+ String.format(Locale.ROOT, "%,d", TOKENS_PER_QUESTION) + " tokens would use about " + String.format(Locale.ROOT, "%,d", need)
								+ " tokens, more than half of the " + String.format(Locale.ROOT, "%,d", FREE_DAY_TOKENS) + " that Free allows per day. Measure a sample instead: gradlew cloudBench -PbenchLimit="
								+ sample + " (about " + String.format(Locale.ROOT, "%,d", sample * TOKENS_PER_QUESTION) + " tokens, about 3 questions per minute), or use a Developer account (docs/CLOUD-SETUP.md).";
						abortCode = 3;
						break;
					}
					out.printf(Locale.ROOT, "%nFree plan size (%d tokens per minute): this sample uses about %,d of the %,d tokens Free allows per day.%n", m.minuteLimit(), need,
							FREE_DAY_TOKENS);
				}
			}
			if (m != null && (m.limitKind().equals("TPD") || m.limitKind().equals("RPD"))) {
				abort = "Stopped: the provider's daily limit (" + m.limitKind() + ") is reached.";
				abortCode = 1;
				break;
			}
			if (errorsInARow >= MAX_ERRORS_IN_A_ROW) {
				abort = "Stopped after " + MAX_ERRORS_IN_A_ROW + " errors in a row (last: " + u.error() + ").";
				abortCode = 1;
				break;
			}
		}
		out.println();
		if (abort != null) out.println(abort);
		write(outDir, rows, n, abort, abortCode, out);
		return abortCode;
	}

	// ------------------------------------------------------------------ Bericht

	/** "stop: 140; length: 3" (Art und Anzahl). */
	private static String counts(Map<String, Integer> m) {
		List<String> parts = new ArrayList<>();
		m.forEach((k, v) -> parts.add(k + ": " + v));
		return String.join("; ", parts);
	}

	private static void write(Path outDir, List<Row> rows, int planned, String abort, int abortCode, PrintStream out) throws IOException {
		Files.createDirectories(outDir);
		// Modell, Format und Stufe, wie sie der Dienst meldet (von der ersten Frage mit Zahlen)
		Metrics any = rows.stream().map(Row::m).filter(m -> m != null && !m.model().isEmpty()).findFirst().orElse(null);
		String model = any == null ? "unknown model" : any.model();
		String mode = any == null ? "?" : any.mode();
		String tier = rows.stream().map(Row::m).filter(m -> m != null && !m.tier().isEmpty()).map(Metrics::tier).findFirst().orElse("");
		long tpm = rows.stream().map(Row::m).filter(m -> m != null && m.minuteLimit() > 0).mapToLong(Metrics::minuteLimit).findFirst().orElse(-1);

		int[] ok = new int[4], tot = new int[4];
		int comb = 0, errors = 0, longest = 0, thinkRows = 0;
		long tokIn = 0, tokCached = 0, tokOut = 0, tokThink = 0, waited = 0;
		double cost = 0;
		List<Long> times = new ArrayList<>();
		Map<String, Integer> finishes = new LinkedHashMap<>(), problems = new LinkedHashMap<>();
		StringBuilder detail = new StringBuilder("# " + model + " (SkyAttribute Cloud, format " + mode + ", answer cap " + MAX_TOKENS + " while measuring)\n\n");
		for (Row r : rows) {
			ModelBench.Item it = r.item();
			int s = ModelBench.setIndex(it);
			tot[s]++;
			tot[3]++;
			if (r.verdict().good()) {
				ok[s]++;
				ok[3]++;
			}
			if (r.verdict().combined()) comb++;
			Metrics m = r.m();
			if (m != null) {
				times.add(m.ms());
				waited += m.waitedMs();
				cost += m.cost();
				if (m.prompt() >= 0) {
					tokIn += m.prompt();
					tokCached += Math.max(0, m.cached());
				}
				if (m.completion() >= 0) {
					tokOut += m.completion();
					longest = Math.max(longest, m.completion());
				}
				if (m.reasoning() >= 0) {
					tokThink += m.reasoning();
					thinkRows++;
				}
				if (!m.finish().isEmpty()) finishes.merge(m.finish(), 1, Integer::sum);
			}
			if (r.error()) {
				errors++;
				String key = m == null ? r.u().error() : m.code() + (m.providerCode().isEmpty() ? "" : " " + m.providerCode()) + (m.finish().isEmpty() ? "" : " (finish " + m.finish() + ")");
				problems.merge(key, 1, Integer::sum);
			}
			detail.append(r.error() ? "ERR  " : r.verdict().good() ? "OK   " : "MISS ").append(String.format(Locale.ROOT, "%6d ms  ", r.ms())).append('[').append(it.set()).append("] ")
					.append(it.text()).append("\n        got: ").append(r.error() ? "ERROR " + r.u().error() : ModelBench.show(r.u().parsed()))
					.append(r.u().plan() != null && !r.u().plan().question().isBlank() ? "  question: " + r.u().plan().question() : "").append('\n');
			if (m != null) {
				detail.append("        ").append(m.prompt() >= 0 ? String.format(Locale.ROOT, "tokens %d in (%d from the cache) + %d out%s", m.prompt(), Math.max(0, m.cached()), Math.max(0, m.completion()),
						m.reasoning() >= 0 ? " (" + m.reasoning() + " thinking)" : "") : "tokens: none reported")
						.append(m.finish().isEmpty() ? "" : ", finish " + m.finish()).append(String.format(Locale.ROOT, ", %d ms, $%.5f", m.ms(), m.cost()))
						.append(m.waitedMs() > 0 ? ", waited " + m.waitedMs() + " ms for the provider's limit" : "").append('\n');
				if (!m.ok()) {
					detail.append("        provider: ").append(m.providerStatus() > 0 ? "status " + m.providerStatus() + ", " : "").append(m.code()).append(m.providerCode().isEmpty() ? "" : " " + m.providerCode())
							.append(m.message().isEmpty() ? "" : " - " + m.message()).append('\n');
					if (m.failedChars() >= 0) detail.append("        the model had written ").append(m.failedChars()).append(" characters when the provider stopped it: ").append(m.failedText()).append('\n');
					if (m.rawChars() >= 0) detail.append("        the model's answer: ").append(m.rawChars()).append(" characters, not a valid plan: ").append(m.raw().isEmpty() ? "(empty)" : m.raw()).append('\n');
				}
			}
			if (!r.error() && !r.verdict().good() && r.u().result() != null) detail.append("        raw: ").append(r.u().result().content().replace('\n', ' ')).append('\n');
		}
		Collections.sort(times);

		StringBuilder sum = new StringBuilder("# Cloud bench (SkyAttribute Cloud, ").append(LocalDateTime.now().withNano(0)).append(")\n\n");
		sum.append("Service: model ").append(model).append(", format ").append(mode).append(", answer cap while measuring ").append(MAX_TOKENS).append(" tokens (the service's own setting stays)");
		if (!tier.isEmpty()) sum.append(", account ").append(tier.equals("free") ? "Free plan size" : "Developer").append(" (").append(tpm).append(" tokens per minute)");
		sum.append(".\n");
		sum.append("Sentences asked: ").append(rows.size()).append(" of ").append(planned).append(" (phase 7: ").append(tot[0]).append(", phase 8: ").append(tot[1]).append(", free: ").append(tot[2])
				.append("); errors: ").append(errors).append(abort == null ? "" : "; ABORTED: " + abort).append("\n\n");
		sum.append("| model | all (model only) | phase 7 | phase 8 | free | all incl. fallback | step 1 median / p90 | tokens in (cached) / out, average | longest answer | cost |\n");
		sum.append("|---|---|---|---|---|---|---|---|---|---|\n");
		int asked = Math.max(1, rows.size());
		sum.append("| ").append(model).append(" (cloud) | ").append(new ModelBench.Score(ok[3], tot[3]).pct()).append(" | ").append(new ModelBench.Score(ok[0], tot[0]).pct()).append(" | ")
				.append(new ModelBench.Score(ok[1], tot[1]).pct()).append(" | ").append(new ModelBench.Score(ok[2], tot[2]).pct()).append(" | ").append(new ModelBench.Score(comb, tot[3]).pct())
				.append(" | ").append(ModelBench.sec(ModelBench.pct(times, 50))).append(" / ").append(ModelBench.sec(ModelBench.pct(times, 90))).append(" | ")
				.append(tokIn / asked).append(" (").append(tokCached / asked).append(") / ").append(tokOut / asked).append(" | ").append(longest).append(" tokens | ")
				.append(String.format(Locale.ROOT, "$%.4f", cost)).append(" |\n\n");
		sum.append("Reference, same sentences: ").append(LOCAL_REFERENCE).append(".\n\n");
		sum.append(String.format(Locale.ROOT, "Totals: %,d tokens in (%,d from the cache), %,d out", tokIn, tokCached, tokOut));
		if (thinkRows > 0) sum.append(String.format(Locale.ROOT, " (%,d of them thinking)", tokThink));
		else sum.append(" (the provider reported no thinking tokens)");
		sum.append(String.format(Locale.ROOT, "; cost $%.4f; waited %.1f s for the provider's limit.%n", cost, waited / 1000.0));
		sum.append("Finish reasons: ").append(finishes.isEmpty() ? "none reported" : counts(finishes)).append(".\n");
		sum.append("Errors: ").append(problems.isEmpty() ? "none" : counts(problems)).append(".\n");
		sum.append("**Longest answer: ").append(longest).append(" tokens (thinking included). Suggested answer cap: max(800, ").append(longest).append(" x 1.5) = ").append(suggestedMaxTokens(longest))
				.append(" -> node tools/admin.mjs max-tokens ").append(suggestedMaxTokens(longest)).append("**\n");
		if (abortCode == 0 && errors > 0) sum.append("Note: ").append(errors).append(" sentences ended in an error; their details (provider message, how far the model got) are in the per-sentence file.\n");

		String file = model.replaceAll("[^A-Za-z0-9._+-]", "_") + ".txt";
		Files.writeString(outDir.resolve(file), detail.toString(), StandardCharsets.UTF_8);
		Files.writeString(outDir.resolve("summary.md"), sum.toString(), StandardCharsets.UTF_8);
		out.println();
		out.println(sum);
		out.println("Report: build/cloud-bench/summary.md and build/cloud-bench/" + file);
	}
}
