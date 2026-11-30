package dev.skyattribute.assistant;

import dev.skyattribute.assistant.llm.HttpLlmClient;
import dev.skyattribute.assistant.llm.LlmClient;
import dev.skyattribute.data.ShardData;
import dev.skyattribute.data.ShardDataLoader;
import dev.skyattribute.planner.Goal;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Modell-Vergleich (nur auf Anfrage: {@code gradlew modelBench -Pmodels=a,b,c}, braucht ein laufendes Ollama).
 * Alle Testsätze der Phasen 7 und 8 und die 40 freien Sätze gegen jedes Modell: Trefferquote (nur Modell, und Modell mit
 * Rückfall auf die Regeln), Zeit bis zur Antwort (Schritt 1, warm; Laden kalt; ganze Antwort mit Schritt 2) und Speicher.
 * Ergebnis: build/model-bench/summary.md und je Modell eine Datei mit jedem Satz. "+think" hinter dem Namen: mit Denken.
 */
public final class ModelBench {
	record Item(String set, String text, List<FreeSentences.Expect> expect) {}

	record Score(int ok, int total) {
		String pct() {
			return total == 0 ? "-" : String.format(Locale.ROOT, "%.0f %% (%d/%d)", 100.0 * ok / total, ok, total);
		}
	}

	static List<Item> items() {
		List<Item> out = new ArrayList<>();
		for (AssistantTest.Case k : AssistantTest.CASES) {
			FreeSentences.Expect e = FreeSentences.Expect.of(k.intent());
			if (k.intent() == Nlu.Intent.HOW_GET) e = e.alt(Nlu.Intent.WHERE);
			if (k.intent() == Nlu.Intent.WHERE) e = e.alt(Nlu.Intent.HOW_GET);
			if (k.shard() != null) e = e.shard(k.shard());
			if (k.stat() != null) e = e.stat(k.stat());
			if (k.number() != null) e = e.number(k.number());
			if (k.level() != null) e = e.level(k.level());
			out.add(new Item("phase 7", k.text(), List.of(e)));
		}
		for (ActivityTest.Case k : ActivityTest.CASES) {
			FreeSentences.Expect e = FreeSentences.Expect.of(k.intent());
			if (k.pursuit() != null) e = e.pursuit(k.pursuit(), k.boss());
			if (k.topic() != null) e = e.topic(k.topic());
			out.add(new Item("phase 8", k.text(), List.of(e)));
		}
		for (FreeSentences.Case k : FreeSentences.CASES) out.add(new Item("free", k.text(), k.expect()));
		return out;
	}

	/** Passen die verstandenen Absichten zu allen Erwartungen? */
	static boolean correct(Item it, List<Nlu.Parsed> got) {
		if (it.expect().size() == 1) {
			Nlu.Intent want = it.expect().get(0).intents().iterator().next();
			if (want == Nlu.Intent.UNKNOWN) return got.isEmpty() || got.stream().allMatch(p -> p.intent() == Nlu.Intent.HELP);
			if (want == Nlu.Intent.HELP) return got.isEmpty() || got.stream().anyMatch(p -> p.intent() == Nlu.Intent.HELP);
		}
		List<Nlu.Parsed> left = new ArrayList<>(got);
		for (FreeSentences.Expect e : it.expect()) {
			Nlu.Parsed hit = null;
			for (Nlu.Parsed p : left) if (e.matches(p)) {
				hit = p;
				break;
			}
			if (hit == null) return false;
			left.remove(hit);
		}
		return true;
	}

	/** Urteil über einen Satz: richtig nur mit dem Modell, und richtig mit Rückfall auf die Regeln (wie in der Mod). */
	record Verdict(boolean good, boolean combined) {}

	/** Ein Satz, beurteilt: Rückfall auf die Regeln bei unbrauchbarer Antwort, Fehler, mehr als 20 s oder keinem Werkzeug ohne Rückfrage. */
	static Verdict judge(Item it, ModelAssistant.Understanding u, long ms, ShardData d, LocalAssistant local) {
		boolean good = u.error() == null && correct(it, u.parsed());
		boolean useLocal = u.error() != null || ms > 20_000 || (u.parsed().isEmpty() && (u.plan() == null || u.plan().question().isBlank()));
		List<Nlu.Parsed> eff = u.parsed();
		if (useLocal) {
			Nlu.Parsed p = local.nluFor(d).parse(it.text());
			eff = p.intent() == Nlu.Intent.UNKNOWN ? List.of() : List.of(p);
		}
		return new Verdict(good, correct(it, eff));
	}

	static String show(List<Nlu.Parsed> ps) {
		if (ps.isEmpty()) return "(no call)";
		List<String> s = new ArrayList<>();
		for (Nlu.Parsed p : ps) {
			StringBuilder b = new StringBuilder(p.intent().name());
			if (!p.shards().isEmpty()) b.append(" shard=").append(p.shards().stream().map(x -> x.name()).toList());
			if (!p.ambiguous().isEmpty()) b.append(" ambiguous=").append(p.ambiguous());
			if (p.stat() != null) b.append(" stat=").append(p.stat());
			if (p.number() != null) b.append(" n=").append(p.number());
			if (p.level() != null) b.append(" l=").append(p.level());
			if (p.pursuit() != null) b.append(" pursuit=").append(p.pursuit());
			if (p.boss() != null) b.append(" boss=").append(p.boss());
			if (p.topic() != null) b.append(" topic=").append(p.topic());
			if (p.activity() != null) b.append(" activity=").append(p.activity()).append(p.enable() ? " on" : " off");
			if (p.group() != null) b.append(" group=").append(p.group());
			s.add(b.toString());
		}
		return String.join(" + ", s);
	}

	static MemoryWorld world(ShardData d) {
		MemoryWorld w = new MemoryWorld(d);
		w.addGoal(Goal.stat("Hunting Fortune", 10));
		w.addGoal(Goal.stat("Magic Find", 10));
		w.game = new World.Game("Mango", 212, Map.of("hunting", 23, "combat", 30), Map.of("zombie", 7, "spider", 5), 145);
		w.stock.counts.put(d.byName("Newt").id(), 40);
		w.stock.levels.put(d.byName("Newt").id(), 3);
		w.stock.counts.put(d.byName("Grove").id(), 12);
		return w;
	}

	static final String[] SAMPLES = {"ich will slayer machen", "ich hab 40 newts und will hunter fortune maxen", "best stuff for zombie slayer pls",
			"wo find ich glacit walker", "i wanna go fishing what do i need", "was fehlt mir noch damit hunter fortune max ist",
			"i got like 12 salamanders and my newt is lvl 4", "whats my slayer lvl", "kann ich grove und salamander fusen?", "erzähl mir nen witz"};

	public static void main(String[] args) throws Exception {
		String url = System.getProperty("bench.url", "http://localhost:11434");
		// -PbenchPrompt=<datei>: die Anleitung für Schritt 1 aus einer Datei (fertiger Text samt Werkzeug-Liste), um Kürzungen zu messen
		String promptFile = System.getProperty("bench.prompt", "").trim();
		if (!promptFile.isEmpty()) ModelAssistant.overrideSystemPrompt(Files.readString(Path.of(promptFile), StandardCharsets.UTF_8));
		String promptNote = (promptFile.isEmpty() ? "built-in" : "file " + Path.of(promptFile).getFileName()) + ", " + ModelAssistant.systemPrompt().length() + " characters";
		System.out.println("prompt: " + promptNote);
		ShardData d = ShardDataLoader.loadBundled();
		LocalAssistant local = new LocalAssistant();
		List<Item> items = items();
		Path out = Path.of("build", "model-bench");
		Files.createDirectories(out);
		StringBuilder summary = new StringBuilder("# Model comparison (SkyAttribute phase 9)\n\n");
		summary.append("Sentences: ").append(items.size()).append(" (phase 7: ").append(AssistantTest.CASES.size()).append(", phase 8: ")
				.append(ActivityTest.CASES.size()).append(", free: ").append(FreeSentences.CASES.size()).append(")\n");
		summary.append("Step-1 prompt: ").append(promptNote).append("\n\n");
		summary.append("| model | all (model only) | phase 7 | phase 8 | 40 free | all incl. fallback | step 1 median / p90 | cold load | full answer median | memory (GPU) |\n");
		summary.append("|---|---|---|---|---|---|---|---|---|---|\n");

		// Regeln allein als Vergleich
		int[] rok = new int[4], rtot = new int[4];
		for (Item it : items) {
			Nlu.Parsed p = local.nluFor(d).parse(it.text());
			List<Nlu.Parsed> got = p.intent() == Nlu.Intent.UNKNOWN ? List.of() : List.of(p);
			boolean ok = correct(it, got);
			int s = setIndex(it);
			rtot[s]++;
			rtot[3]++;
			if (ok) {
				rok[s]++;
				rok[3]++;
			}
		}
		summary.append("| local rules | ").append(new Score(rok[3], rtot[3]).pct()).append(" | ").append(new Score(rok[0], rtot[0]).pct()).append(" | ")
				.append(new Score(rok[1], rtot[1]).pct()).append(" | ").append(new Score(rok[2], rtot[2]).pct()).append(" | – | < 1 ms | – | – | – |\n");

		boolean anyFull = false;
		for (String arg : args) {
			// "<modell>+samples": nur die ganzen Antworten der Beispiel-Sätze (nach Änderungen am Antwort-Schritt)
			// "<modell>+conv": nur die Gesprächssätze (Grüße, Dank, Hilfe, Smalltalk, gemischte Sprache) durch die ganze Kette
			boolean conv = arg.endsWith("+conv");
			String a1 = conv ? arg.substring(0, arg.length() - 5) : arg;
			if (conv && a1.equals("rules")) {
				// "rules+conv": die Gesprächssätze nur mit den Regeln (ohne Modell und ohne Netz), ganze Antworten
				MemoryWorld w = world(d);
				conversation(arg, t -> local.respond(t, List.of(), w, Assistant.PageContext.NONE), out);
				continue;
			}
			boolean samplesOnly = a1.endsWith("+samples");
			String a2 = samplesOnly ? a1.substring(0, a1.length() - 8) : a1;
			boolean think = a2.endsWith("+think");
			String model = think ? a2.substring(0, a2.length() - 6) : a2;
			LlmClient.Config cfg = new LlmClient.Config(url, model, LlmClient.Config.Protocol.OLLAMA, 600, false, think, 4096);
			HttpLlmClient client = new HttpLlmClient(cfg);
			LlmClient.Health h = client.health();
			if (h.state() != LlmClient.State.READY) {
				System.out.println("skip " + arg + ": " + h.message());
				continue;
			}
			// andere Modelle entladen, dieses kalt starten
			for (String m : h.models()) new HttpLlmClient(new LlmClient.Config(url, m, LlmClient.Config.Protocol.OLLAMA, 0, false, false, 4096)).unload();
			Thread.sleep(1500);
			ModelAssistant ma = new ModelAssistant(client, local, 60);
			MemoryWorld w = world(d);
			if (conv) {
				conversation(arg, t -> ma.options(false, false).respond(t, List.of(), w, Assistant.PageContext.NONE), out);
				client.unload();
				continue;
			}
			int[] ok = new int[4], tot = new int[4];
			int comb = 0;
			List<Long> times = new ArrayList<>();
			long cold = -1;
			StringBuilder detail = new StringBuilder("# " + arg + "\n\n");
			for (Item it : samplesOnly ? List.<Item>of() : items) {
				long t0 = System.nanoTime();
				ModelAssistant.Understanding u = ma.understand(it.text(), w, Assistant.PageContext.NONE);
				long ms = (System.nanoTime() - t0) / 1_000_000;
				if (cold < 0) cold = u.result() != null ? u.result().loadMillis() : ms;
				else times.add(ms);
				Verdict verdict = judge(it, u, ms, d, local);
				boolean good = verdict.good(), goodComb = verdict.combined();
				int s = setIndex(it);
				tot[s]++;
				tot[3]++;
				if (good) {
					ok[s]++;
					ok[3]++;
				}
				if (goodComb) comb++;
				detail.append(good ? "OK   " : "MISS ").append(String.format(Locale.ROOT, "%6d ms  ", ms)).append('[').append(it.set()).append("] ")
						.append(it.text()).append("\n        got: ").append(u.error() != null ? "ERROR " + u.error() : show(u.parsed()))
						.append(u.plan() != null && !u.plan().question().isBlank() ? "  question: " + u.plan().question() : "").append('\n');
				if (!good) detail.append("        raw: ").append(u.result() == null ? "-" : u.result().content().replace('\n', ' ')).append('\n');
				System.out.print(good ? "." : "x");
			}
			System.out.println();
			LlmClient.Memory mem = client.memory();
			// ganze Antworten (Schritt 1 + 2) für die Beispiel-Sätze
			List<Long> full = new ArrayList<>();
			StringBuilder samples = new StringBuilder("\n## Full answers\n\n");
			for (String q : SAMPLES) {
				long t0 = System.nanoTime();
				Reply r = ma.respond(q, List.of(), w, Assistant.PageContext.NONE);
				long ms = (System.nanoTime() - t0) / 1_000_000;
				full.add(ms);
				samples.append(">>> ").append(q).append("   [").append(r.source()).append(", ").append(ms).append(" ms")
						.append(r.thoughtMillis() > 0 ? ", thought " + r.thoughtMillis() + " ms" : "").append("]\n").append(r.plainText()).append('\n');
			}
			Collections.sort(times);
			Collections.sort(full);
			if (samplesOnly) {
				Files.writeString(out.resolve(arg.replaceAll("[^A-Za-z0-9._+-]", "_") + ".txt"), "# " + arg + "\n" + samples, StandardCharsets.UTF_8);
				client.unload();
				System.out.println(arg + " done");
				continue;
			}
			anyFull = true;
			String memText = mem.total() <= 0 ? "?" : String.format(Locale.ROOT, "%.1f GB (%.1f GB)", mem.total() / 1e9, Math.max(0, mem.vram()) / 1e9);
			summary.append("| ").append(arg).append(" | ").append(new Score(ok[3], tot[3]).pct()).append(" | ").append(new Score(ok[0], tot[0]).pct())
					.append(" | ").append(new Score(ok[1], tot[1]).pct()).append(" | ").append(new Score(ok[2], tot[2]).pct()).append(" | ")
					.append(new Score(comb, tot[3]).pct()).append(" | ").append(sec(pct(times, 50))).append(" / ").append(sec(pct(times, 90)))
					.append(" | ").append(sec(cold)).append(" | ").append(sec(pct(full, 50))).append(" | ").append(memText).append(" |\n");
			Files.writeString(out.resolve(arg.replaceAll("[^A-Za-z0-9._+-]", "_") + ".txt"), detail + samples.toString(), StandardCharsets.UTF_8);
			client.unload();
			System.out.println(arg + " done");
		}
		if (anyFull) {
			Files.writeString(out.resolve("summary.md"), summary.toString(), StandardCharsets.UTF_8);
			System.out.println(summary);
		}
	}

	/** Gesprächssätze mit Modell: richtige Art (Gruß, Dank, Hilfe, Smalltalk, Absicht) und Sprache; Smalltalk-Antworten vom Modell gezählt. */
	private static void conversation(String arg, java.util.function.Function<String, Reply> ask, Path out) throws Exception {
		StringBuilder sb = new StringBuilder();
		int ok = 0, model = 0, small = 0;
		List<Long> times = new ArrayList<>();
		for (ConversationCases.Case c : ConversationCases.CASES) {
			long t0 = System.nanoTime();
			Reply r = ask.apply(c.text());
			long ms = (System.nanoTime() - t0) / 1_000_000;
			times.add(ms);
			String kind = r.intent().equals("UNKNOWN") || r.intent().equals("SMALLTALK") ? "SMALLTALK" : r.intent().equals("ASK") ? "ACTIVITY_PLAN" : r.intent();
			boolean good = kind.equals(c.kind()) && r.lang() == c.lang();
			if (good) ok++;
			if (c.kind().equals("SMALLTALK")) {
				small++;
				if (r.intent().equals("SMALLTALK")) model++;
			}
			sb.append(good ? "OK   " : "MISS ").append(String.format(Locale.ROOT, "%6d ms  ", ms)).append(c.text()).append("  -> ").append(r.intent())
					.append('/').append(r.lang()).append('/').append(r.source()).append(System.lineSeparator());
			// ganze Antwort (höchstens sechs Zeilen), damit man Ton und Sprache sieht
			r.plainText().lines().limit(6).forEach(l -> sb.append("        ").append(l).append(System.lineSeparator()));
			System.out.print(good ? "." : "x");
		}
		System.out.println();
		Collections.sort(times);
		String line = String.format(Locale.ROOT, "%s: %d of %d right (%.0f %%), smalltalk answered by the model %d of %d, median %.1f s", arg, ok,
				ConversationCases.CASES.size(), 100.0 * ok / ConversationCases.CASES.size(), model, small, pct(times, 50) / 1000.0);
		String all = "# " + arg + " conversation" + System.lineSeparator() + System.lineSeparator() + line + System.lineSeparator()
				+ System.lineSeparator() + sb;
		Files.writeString(out.resolve(arg.replaceAll("[^A-Za-z0-9._+-]", "_") + ".txt"), all, StandardCharsets.UTF_8);
		System.out.println(line);
	}

	static int setIndex(Item it) {
		return switch (it.set()) {
			case "phase 7" -> 0;
			case "phase 8" -> 1;
			default -> 2;
		};
	}

	static long pct(List<Long> sorted, int p) {
		if (sorted.isEmpty()) return -1;
		return sorted.get(Math.min(sorted.size() - 1, (int) Math.ceil(p / 100.0 * sorted.size()) - 1));
	}

	static String sec(long ms) {
		return ms < 0 ? "-" : String.format(Locale.ROOT, "%.1f s", ms / 1000.0);
	}
}
