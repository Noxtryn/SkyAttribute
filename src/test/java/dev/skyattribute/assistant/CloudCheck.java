package dev.skyattribute.assistant;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.skyattribute.assistant.llm.CloudClient;
import dev.skyattribute.assistant.llm.LlmClient;
import dev.skyattribute.data.ShardDataLoader;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Prüft eine ausgerollte SkyAttribute Cloud von außen, mit demselben Client wie die Mod: {@code gradlew cloudCheck
 * -PcloudUrl=https://… [-PcloudLimits=true]}. Zustand, zehn Testsätze (cloud/dev/check-sentences.json, deutsch und
 * englisch), Trefferquote, Zeit je Antwort, ob gezählt wird, und nur mit {@code -PcloudLimits=true}, ob die Grenze je
 * Installation greift (mit einer frischen, zufälligen Kennung; etwa 30 Fragen mehr). Fehler zeigen den Text und Code des
 * Dienstes ("provider error 403 (denied)"); die Meldung des Anbieters selbst zeigt nur {@code node tools/admin.mjs probe}.
 * Stößt eine Frage an die Minuten-Grenze des Anbieter-Kontos ("rate"), wartet der Lauf einmal 25 s und fragt neu.
 * Vor dem ersten Satz steht, wie viele Fragen des Tages der Lauf braucht (und das Modell laut Dienst); einen Preis nennt er nicht (auf
 * Groq Free ist es gratis, und der Lauf kennt die Stufe des Kontos nicht). Bestanden ab 8 von 10 Sätzen ({@link #passed}): Exit-Code 0
 * und "Result: ok". Bericht nach build/cloud-check/ (ohne die Adresse).
 */
public final class CloudCheck {
	/** Bestanden ab 80 % (8 von 10): ein kleines Modell trifft nicht jeden Satz; was es verfehlt, beantworten die Regeln. */
	static final double PASS_SHARE = 0.8;

	/** Genug Treffer? ({@code hits} von {@code n} Sätzen, ab {@link #PASS_SHARE}) */
	static boolean passed(int hits, int n) {
		return n > 0 && hits >= Math.ceil(n * PASS_SHARE - 1e-9);
	}
	/** Wartezeit, wenn das Anbieter-Konto seine Minuten-Grenze erreicht (Token pro Minute füllen sich in etwa 20 s nach). */
	static final long RATE_WAIT_MS = 25_000;

	public static void main(String[] args) throws Exception {
		String url = args.length > 0 ? args[0].trim() : "";
		boolean limits = args.length >= 2 && "true".equalsIgnoreCase(args[1].trim());
		// "1.0.0-rc.1" → "1.0.0": der Dienst vergleicht x.y.z
		java.util.regex.Matcher vm = java.util.regex.Pattern.compile("^(\\d{1,3}\\.\\d{1,3}\\.\\d{1,3})").matcher(args.length > 2 ? args[2].trim() : "");
		String version = vm.find() ? vm.group(1) : "0.13.0";
		if (url.isEmpty()) {
			System.out.println("Usage: gradlew cloudCheck -PcloudUrl=https://skyattribute-cloud.<your-name>.workers.dev [-PcloudLimits=true]");
			System.exit(2);
		}
		StringBuilder out = new StringBuilder();
		byte[] b = new byte[16];
		new SecureRandom().nextBytes(b);
		String install = HexFormat.of().formatHex(b); // frische Test-Kennung, nicht die eines Spielers
		List<String> events = Collections.synchronizedList(new ArrayList<>());
		CloudClient c = new CloudClient(url, install, version, new CloudClient.Listener() {
			@Override
			public void left(int left) {}

			@Override
			public void limit() {
				events.add("limit");
			}

			@Override
			public void off(String message) {
				events.add("off");
			}

			@Override
			public void outdated(String minVersion) {
				events.add("outdated " + minVersion);
			}

			@Override
			public void unreachable() {
				events.add("unreachable");
			}
		});

		// ---- 1) Zustand
		CloudClient.Status anon, mine;
		try {
			anon = c.status(false);
			mine = c.status(true);
		} catch (LlmClient.LlmException e) {
			say(out, "Status: FAIL - " + e.getMessage() + " (address right? deployed?)");
			finish(out, 1);
			return;
		}
		say(out, "# SkyAttribute Cloud check, mod version " + version + ", " + LocalDateTime.now().withNano(0));
		say(out, String.format(Locale.ROOT, "Status: %s, min version %s, message \"%s\", limit per installation %d, left for this test id %d",
				anon.enabled() ? "ON" : "OFF", anon.minVersion().isEmpty() ? "any" : anon.minVersion(), anon.message(), mine.limit(), mine.left()));
		if (!anon.enabled()) {
			say(out, "The service is switched off (node tools/admin.mjs on). Nothing else to check.");
			finish(out, 1);
			return;
		}
		if (anon.update()) say(out, "Note: this mod version is below the minimum version; the service answers 426 to it.");

		// ---- Kosten vorab
		JsonArray sentences = JsonParser.parseString(Files.readString(Path.of("cloud", "dev", "check-sentences.json"), StandardCharsets.UTF_8))
				.getAsJsonObject().getAsJsonArray("sentences");
		int n = sentences.size();
		// Beim Standard 20 je Installation (seit 29.11.2026) gehen nach den zehn Sätzen noch zehn durch, dann muss eine abgelehnt werden;
		// der Lauf braucht damit 20 der 40 Fragen deiner Internet-Adresse
		boolean tryLimit = limits && mine.left() >= n && mine.limit() <= 100;
		int extra = tryLimit ? mine.left() - n : 0;
		int total = n + extra;
		say(out, String.format(Locale.ROOT, "This run uses %d of today's questions for everyone and for your internet address%s. Model: %s. "
				+ "On Groq Free it costs nothing; a paid plan bills by tokens (node tools/admin.mjs probe shows them).", total,
				tryLimit ? " (" + extra + " to reach the limit per installation, then one that must be refused)" : "",
				anon.model().isBlank() ? "not named (older service)" : anon.model()));

		// ---- 2) zehn Sätze
		int hits = 0, asked = 0, charged = 0, rateWaits = 0, modAdded = 0;
		Nlu nlu = new Nlu(ShardDataLoader.loadBundled());
		List<Long> times = new ArrayList<>();
		Map<String, Integer> errors = new LinkedHashMap<>();
		for (JsonElement el : sentences) {
			JsonObject s = el.getAsJsonObject();
			String text = s.get("text").getAsString();
			Set<String> want = new HashSet<>();
			for (JsonElement t : s.getAsJsonArray("tools")) want.add(t.getAsString());
			boolean smalltalk = s.has("say") && s.get("say").getAsBoolean();
			long t0 = System.nanoTime();
			String line;
			try {
				LlmClient.Result r;
				try {
					asked++;
					r = ask(c, text);
				} catch (LlmClient.LlmException e) {
					if (e.getMessage() == null || !e.getMessage().contains("(rate)")) throw e;
					// Minuten-Grenze des Anbieter-Kontos: einmal warten und neu fragen (die Wartezeit zählt nicht zur Antwortzeit;
					// die abgelehnte Frage zählt beim Dienst nicht)
					rateWaits++;
					Thread.sleep(RATE_WAIT_MS);
					t0 = System.nanoTime();
					asked++;
					r = ask(c, text);
				}
				long ms = (System.nanoTime() - t0) / 1_000_000;
				times.add(ms);
				charged++;
				JsonObject plan = JsonParser.parseString(r.content()).getAsJsonObject();
				// was ein Spieler bekäme: die Werkzeuge des Dienstes plus das, was die Mod selbst dazusetzt (ModelAssistant.complete)
				PlanTools tools = toolsFor(r.content(), text, nlu);
				Set<String> got = tools.got();
				String sayText = plan.has("say") && plan.get("say").isJsonPrimitive() ? plan.get("say").getAsString() : "";
				boolean ok = smalltalk ? got.isEmpty() && !sayText.isBlank() : got.equals(want);
				if (ok) hits++;
				if (!tools.added().isEmpty()) modAdded++;
				line = String.format(Locale.ROOT, "%s %6d ms  %-48s -> %s", ok ? "OK  " : "MISS", ms, text,
						smalltalk ? (got.isEmpty() ? "say \"" + cut(sayText) + "\"" : got.toString()) : got + (ok ? "" : " (expected " + want + ")"))
						+ (tools.added().isEmpty() ? "" : "  [the mod adds " + tools.added() + ", the service left it out]");
			} catch (LlmClient.LlmException e) {
				times.add((System.nanoTime() - t0) / 1_000_000);
				String why = e.kind + ": " + e.getMessage();
				errors.merge(why, 1, Integer::sum);
				if (isCharged(e)) charged++;
				line = "FAIL " + text + " -> " + why;
			} catch (RuntimeException e) {
				charged++; // der Dienst hat einen Plan geliefert, nur nicht lesbar
				errors.merge("unreadable plan", 1, Integer::sum);
				line = "FAIL " + text + " -> unreadable plan";
			}
			say(out, line);
		}
		Collections.sort(times);
		say(out, String.format(Locale.ROOT, "Hit rate: %d of %d (%.0f %%). Time per answer: median %.1f s, slowest %.1f s.", hits, n, 100.0 * hits / n,
				times.isEmpty() ? 0 : times.get(times.size() / 2) / 1000.0, times.isEmpty() ? 0 : times.getLast() / 1000.0));
		if (modAdded > 0) {
			say(out, "Note: for " + modAdded + " sentence(s) the mod itself adds a tool the service left out (set_stock after \"I have N <shard>\"); players get it, "
					+ "so the hit rate counts it.");
		}
		if (rateWaits > 0) {
			say(out, "Provider minute limit: hit " + rateWaits + " time(s), waited " + RATE_WAIT_MS / 1000 + " s each and asked again (players would get the rules then).");
		}
		if (!errors.isEmpty()) {
			for (Map.Entry<String, Integer> e : errors.entrySet()) say(out, "Errors: " + e.getValue() + "x " + e.getKey());
			say(out, "The provider's own message: in the cloud folder run  node tools/admin.mjs probe  (only you see it; the key is never shown).");
		}

		// ---- 3) Grenzen
		boolean limitOk = true;
		try {
			CloudClient.Status after = c.status(true);
			// Es zählt, was der Anbieter beantwortet hat (auch kaputt oder zu spät); ohne seine Antwort gibt der Dienst die Frage zurück
			boolean counted = after.left() == Math.max(0, mine.left() - charged);
			limitOk = counted;
			say(out, "Counting: left " + mine.left() + " -> " + after.left() + " after " + asked + " questions, " + charged + " counted"
					+ (asked > charged ? ", " + (asked - charged) + " given back (the provider refused without an answer)" : "") + ": " + (counted ? "ok" : "FAIL"));
			if (tryLimit) {
				int answered = 0;
				boolean refused = false;
				for (int i = 0; i <= extra && !refused; i++) {
					try {
						c.chat(new LlmClient.Request(List.of(LlmClient.Msg.user("hi")), ModelPlan.schema(), 64, System.nanoTime() + 20_000_000_000L, true, "hi",
								""), LlmClient.Progress.NONE, new LlmClient.Cancel());
						answered++;
					} catch (LlmClient.LlmException e) {
						if (e.kind == LlmClient.LlmException.Kind.LIMIT) refused = true;
						else if (isCharged(e)) answered++; // kaputte oder späte Antwort: zählt; Ablehnung ohne Antwort: zählt nicht
					}
				}
				boolean ok = refused && answered == extra;
				limitOk &= ok;
				say(out, "Limit per installation: " + (ok ? "ok" : "FAIL") + " - " + answered + " more answered, then " + (refused ? "refused (429)" : "NOT refused"));
			} else if (limits) {
				say(out, "Limit per installation: not tried (limit above 100 or fewer than ten left); the counting above shows it counts.");
			} else {
				say(out, "Limit per installation: not tried (it costs " + Math.max(0, mine.left() - n) + " more questions and one that must be refused; with -PcloudLimits=true).");
			}
			say(out, "Limit per internet address and the daily cap: checked by cloud/test (npm test) and the local run; from outside they would use up your budget.");
		} catch (LlmClient.LlmException e) {
			limitOk = false;
			say(out, "Limits: FAIL - " + e.getMessage());
		}
		boolean ok = passed(hits, n) && limitOk;
		say(out, "Result: " + (ok ? "ok" : "FAIL") + " (" + hits + " of " + n + " sentences, ok from " + (int) Math.ceil(n * PASS_SHARE - 1e-9)
				+ (limitOk ? "" : "; a limit check failed") + ")");
		finish(out, ok ? 0 : 1);
	}

	/**
	 * Hat der Dienst diese Frage gezählt? Ja, wenn das Modell gerechnet hat: kaputter Plan, kaputte Antwort, Frist. Nein, wenn der
	 * Anbieter ohne Antwort abgelehnt hat (key, denied, model, format, rate, busy, unreachable) oder die Grenze griff.
	 */
	/** Die Werkzeuge für einen Satz: {@code got} = was ein Spieler bekäme, {@code added} = davon, was die Mod selbst dazusetzt. */
	record PlanTools(Set<String> got, Set<String> added) {}

	static PlanTools toolsFor(String planJson, String text, Nlu nlu) {
		Set<String> got = new LinkedHashSet<>(), added = new LinkedHashSet<>();
		for (JsonElement call : JsonParser.parseString(planJson).getAsJsonObject().getAsJsonArray("calls")) {
			got.add(call.getAsJsonObject().get("tool").getAsString());
		}
		try {
			ModelPlan plan = ModelPlan.parse(planJson);
			for (ModelPlan.Call c : ModelAssistant.complete(plan, text, nlu).calls()) {
				if (got.add(c.tool())) added.add(c.tool());
			}
		} catch (ModelPlan.Invalid e) {
			// ein Plan, den die Mod nicht lesen kann, bleibt, wie der Dienst ihn lieferte (die Mod fiele auf die Regeln zurück)
		}
		return new PlanTools(got, added);
	}

	static boolean isCharged(LlmClient.LlmException e) {
		String m = e.getMessage() == null ? "" : e.getMessage();
		return e.kind == LlmClient.LlmException.Kind.TIMEOUT || m.contains("bad plan") || m.contains("bad provider answer");
	}

	private static LlmClient.Result ask(CloudClient c, String text) throws LlmClient.LlmException {
		return c.chat(new LlmClient.Request(List.of(LlmClient.Msg.user(text)), ModelPlan.schema(), 320, System.nanoTime() + 20_000_000_000L, true, text,
				"Context:\n- open page: home"), LlmClient.Progress.NONE, new LlmClient.Cancel());
	}

	private static String cut(String s) {
		return s.length() > 60 ? s.substring(0, 57) + "..." : s;
	}

	private static void say(StringBuilder out, String line) {
		System.out.println(line);
		out.append(line).append(System.lineSeparator());
	}

	private static void finish(StringBuilder out, int code) throws Exception {
		Path dir = Path.of("build", "cloud-check");
		Files.createDirectories(dir);
		Path f = dir.resolve(LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss")) + ".txt");
		Files.writeString(f, out.toString(), StandardCharsets.UTF_8);
		System.out.println("Report: " + f.toString().replace('\\', '/'));
		System.exit(code);
	}
}
