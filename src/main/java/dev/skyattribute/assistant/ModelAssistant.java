package dev.skyattribute.assistant;

import dev.skyattribute.assistant.llm.LlmClient;
import dev.skyattribute.assistant.llm.LlmClient.LlmException;
import dev.skyattribute.data.Rarity;
import dev.skyattribute.data.Shard;
import dev.skyattribute.data.ShardData;
import dev.skyattribute.data.ShardQuery;
import dev.skyattribute.data.Source;
import dev.skyattribute.planner.Goal;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Assistent mit lokalem Sprachmodell (Ollama oder OpenAI-kompatibel). Das Modell rechnet nie selbst:
 * <ol>
 * <li><b>Verstehen</b>: Satz + Werkzeug-Liste + kurzer Kontext → festes JSON (bis zu drei Werkzeug-Aufrufe oder eine
 * Rückfrage), erzwungen über die strukturierte Ausgabe. Die Mod prüft es gegen {@link Tools#ALL} und löst Shard-,
 * Stat- und Inselnamen selbst auf (unscharf, wie der lokale Assistent).</li>
 * <li>Die Mod führt die Aufrufe über die Bausteine des lokalen Assistenten aus: Zahlen, Tabellen, Chips und Knöpfe
 * kommen aus den Ergebnissen. Änderungen brauchen weiter "Apply".</li>
 * <li><b>Antworten</b>: Das Modell schreibt ein bis drei Sätze zu den Ergebnissen, in der Sprache des Spielers (gestreamt).</li>
 * </ol>
 * Fehlt das Modell, dauert es zu lange, liefert es Unsinn oder ein unbekanntes Werkzeug, antwortet der lokale Assistent
 * (Abzeichen "Local"). Ohne Minecraft.
 */
public final class ModelAssistant implements Assistant {
	/** Fortschritt für das Panel (aus dem Arbeits-Thread). */
	public interface Listener {
		Listener NONE = new Listener() {};

		/** Kurzer Zustand: "Reading…", "Thinking 3 s…", "Writing…". */
		default void status(String s) {}

		/** Gestreamter Antwort-Text (gesamter Text bisher). */
		default void text(String soFar) {}
	}

	private final LlmClient client;
	private final LocalAssistant local;
	private final long timeoutNanos;
	/** Rückfall ohne Hinweis (Modus "Auto": wer ohne Modell spielt, soll nicht an jeder Antwort lesen, dass es fehlt). */
	private volatile boolean quiet;
	/** Schritt 2: das Modell schreibt den Satz über der Tabelle (sonst die feste Vorlage der Mod, schneller, erfindet nichts). */
	private volatile boolean modelText = true;

	public ModelAssistant(LlmClient client, LocalAssistant local, int timeoutSeconds) {
		this.client = client;
		this.local = local;
		this.timeoutNanos = Math.max(1, timeoutSeconds) * 1_000_000_000L;
	}

	public LlmClient client() {
		return client;
	}

	@Override
	public Reply respond(String text, List<Turn> history, World w, PageContext page) {
		return respond(text, history, w, page, Listener.NONE, new LlmClient.Cancel());
	}

	public Reply respond(String text, List<Turn> history, World w, PageContext page, Listener l, LlmClient.Cancel cancel) {
		Lang lang = Assistant.language(text, history, page);
		// Rückfälle antworten in derselben Sprache (die Regeln sehen sonst nur den Satz)
		PageContext pc = (page == null ? PageContext.NONE : page).keep(lang);
		Reply r = Texts.in(lang, () -> respondIn(text, history, w, pc, l, cancel, lang));
		return r.source() == Reply.Source.MODEL ? r.via(client.via()) : r;
	}

	private Reply respondIn(String text, List<Turn> history, World w, PageContext page, Listener l, LlmClient.Cancel cancel, Lang lang) {
		ShardData d = w.data();
		Nlu nlu = local.nluFor(d);
		// Gruß, Dank, "ok", "wer bist du": sofort von den Regeln (mit und ohne Modell gleich, kein Warten)
		Nlu.Small small = Nlu.small(Nlu.normalize(text == null ? "" : text));
		if (small != null && small.rest().isEmpty() && small.intent() != Nlu.Intent.SMALLTALK) return local.handle(w, nlu.parse(text));
		// "ok max hunter fortune", "hallo, wo finde ich newt": das Modell bekommt nur den Rest (Lauf 0.13: "ok …" las es als Pause)
		if (small != null && !small.rest().isEmpty() && (small.intent() == Nlu.Intent.ACK || small.intent() == Nlu.Intent.GREETING
				|| small.intent() == Nlu.Intent.THANKS)) text = small.rest();
		// Fallen, Milestones, Shards pro Stunde (Phase 14): gelesene Werte, nichts zum Verstehen für das Modell – gleich von den Regeln
		// (die Anleitung und die Werkzeuge des Modells bleiben, wie sie sind)
		Nlu.Parsed hunt = nlu.parse(text == null ? "" : text);
		if (hunt.intent() == Nlu.Intent.TRAPS || hunt.intent() == Nlu.Intent.MILESTONES || hunt.intent() == Nlu.Intent.HUNT_RATE) {
			return local.handle(w, hunt);
		}
		StringBuilder thought = new StringBuilder();
		long thoughtMs = 0;
		// ---- Schritt 1: verstehen
		ModelPlan plan;
		l.status("Reading…");
		try {
			LlmClient.Result r = client.chat(new LlmClient.Request(understandMessages(text, history, w, page), ModelPlan.schema(), 320,
					System.nanoTime() + timeoutNanos, true, text, context(history, w, page)), thinkingProgress(l), cancel);
			thoughtMs += r.thinkMillis();
			if (!r.thinking().isEmpty()) thought.append(r.thinking());
			plan = complete(ModelPlan.parse(r.content()), text, nlu);
		} catch (LlmException e) {
			if (e.kind == LlmException.Kind.CANCELLED) return stopped();
			return fallback(text, history, w, page, reason(e));
		} catch (ModelPlan.Invalid e) {
			Reply free = free(text, history, w, page, l, cancel, lang);
			if (free != null) return free;
			return fallback(text, history, w, page, e.getMessage() != null && e.getMessage().startsWith("unknown tool") ? Texts.t("model.unknownTool")
					: Texts.t("model.bad"));
		}
		if (cancel.cancelled()) return stopped();
		if (plan.calls().isEmpty()) {
			// no command for SkyAttribute (30.11.2026): a free question - the chat of SkyGlass answers it with web search and every item,
			// instead of a question back or "I cannot"; small talk stays short
			if (plan.say().isBlank()) {
				Reply free = free(text, history, w, page, l, cancel, lang);
				if (free != null) return free;
			}
			if (!plan.question().isBlank()) {
				Reply q = new Reply.Builder("MODEL_QUESTION").text(plan.question()).build();
				return q.with(Reply.Source.MODEL, thought.toString(), thoughtMs, q.blocks());
			}
			// Smalltalk: kurz antworten (höchstens zwei Sätze) und zurück zum Thema, mit Vorschlägen
			if (!plan.say().isBlank()) {
				Reply s = new Reply.Builder("SMALLTALK").text(twoSentences(plan.say())).muted(Texts.t("back.toShards"))
						.actions(LocalAssistant.examples(3)).build();
				return s.with(Reply.Source.MODEL, thought.toString(), thoughtMs, s.blocks());
			}
			// nichts für die Mod: der lokale Assistent (freundlich, mit Vorschlägen) ist hier besser als jede Ausrede
			return fallback(text, history, w, page, null);
		}
		// ---- Ausführen über die Bausteine des lokalen Assistenten
		List<Reply> parts = new ArrayList<>();
		for (ModelPlan.Call c : plan.calls()) {
			Nlu.Parsed p;
			try {
				p = toParsed(c, nlu, w, text);
			} catch (ModelPlan.Invalid e) {
				return fallback(text, history, w, page, Texts.t("model.unknownTool"));
			}
			parts.add(local.handle(w, p));
		}
		Reply merged = merge(parts);
		if (cancel.cancelled()) return stopped();
		// Standard: der Satz über der Tabelle kommt aus der Vorlage des Werkzeugs (die Bausteine des lokalen Assistenten)
		if (!modelText || !client.canWriteText()) return merged.with(Reply.Source.MODEL, thought.toString(), thoughtMs, merged.blocks());
		// ---- Schritt 2: ein bis drei Sätze dazu
		l.status("Writing…");
		String sentences = null;
		String note = null;
		try {
			Set<String> names = names(d, merged.plainText(false));
			LlmClient.Result r2 = client.chat(new LlmClient.Request(answerMessages(text, merged, lang), null, 200,
					System.nanoTime() + timeoutNanos), new LlmClient.Progress() {
				@Override
				public void content(String soFar) {
					l.text(fixNames(clean(soFar), names));
				}

				@Override
				public void thinking(String soFar) {
					l.status("Thinking…");
				}
			}, cancel);
			thoughtMs += r2.thinkMillis();
			if (!r2.thinking().isEmpty()) thought.append(thought.isEmpty() ? "" : "\n\n").append(r2.thinking());
			sentences = fixNames(clean(r2.content()), names);
		} catch (LlmException e) {
			if (e.kind == LlmException.Kind.CANCELLED) return stopped();
			note = e.kind == LlmException.Kind.TIMEOUT ? Texts.t("model.textLate") : null;
		}
		List<Reply.Block> blocks = new ArrayList<>();
		if (sentences != null && !sentences.isBlank()) blocks.add(new Reply.Text(sentences, false));
		if (note != null) blocks.add(new Reply.Text(note, true));
		blocks.addAll(merged.blocks());
		return merged.with(Reply.Source.MODEL, thought.toString(), thoughtMs, blocks);
	}

	/** Schritt 1 allein (für den Modell-Vergleich): Plan, verstandene Absichten, Antwortzeit, Fehler. */
	record Understanding(ModelPlan plan, List<Nlu.Parsed> parsed, LlmClient.Result result, String error) {}

	Understanding understand(String text, World w, PageContext page) {
		Nlu nlu = local.nluFor(w.data());
		LlmClient.Result r = null;
		try {
			// Satz und Kontext einzeln dazu: die SkyAttribute Cloud bekommt nur das (wie bei einer Frage im Spiel, respond oben)
			r = client.chat(new LlmClient.Request(understandMessages(text, List.of(), w, page), ModelPlan.schema(), 320,
					System.nanoTime() + timeoutNanos, false, text, context(List.of(), w, page)), LlmClient.Progress.NONE, new LlmClient.Cancel());
			ModelPlan plan = complete(ModelPlan.parse(r.content()), text, nlu);
			List<Nlu.Parsed> ps = new ArrayList<>();
			for (ModelPlan.Call c : plan.calls()) ps.add(toParsed(c, nlu, w, text));
			return new Understanding(plan, ps, r, null);
		} catch (LlmException e) {
			return new Understanding(null, List.of(), r, e.kind + ": " + e.getMessage());
		} catch (ModelPlan.Invalid e) {
			return new Understanding(null, List.of(), r, "invalid: " + e.getMessage());
		}
	}

	// ------------------------------------------------------------------ Rückfall und Abbruch

	/** Einstellungen je Anfrage (Modus "Auto" = still zurückfallen; Satz vom Modell oder aus der Vorlage). */
	public ModelAssistant options(boolean quiet, boolean modelText) {
		this.quiet = quiet;
		this.modelText = modelText;
		return this;
	}

	/**
	 * A free question to the online chat (the owner, 30.11.2026: "er soll viel mehr wissen ... und nicht sagen er kann mir nicht helfen"):
	 * only with SkyAttribute's cloud (Claude), else null and the old answer stays.
	 */
	private Reply free(String text, List<Turn> history, World w, PageContext page, Listener l, LlmClient.Cancel cancel, Lang lang) {
		if (!(client instanceof dev.skyattribute.assistant.llm.CloudClient cc)) return null;
		try {
			l.status(lang == Lang.DE ? "Suche im Internet…" : "Searching the web…");
			// 5.12.2026 (the owner: never assume buying): the online chat answers as for Ironman - its rule then leaves out Bazaar and AH
			dev.skyattribute.assistant.llm.CloudClient.FreeAnswer a = cc.freeChat(text, context(history, w, page)
					+ " Asked in SkyAttribute (attribute shards). Answer as for an Ironman profile (no Bazaar, no Auction House, no trading):"
					+ " how to catch, fuse or earn it.", cancel);
			Reply r = freeReply(a.text(), dev.skyattribute.assistant.llm.CloudClient.hosts(a.sources()), lang);
			return r.with(Reply.Source.MODEL, null, 0, r.blocks());
		} catch (LlmException e) {
			return null;
		}
	}

	/** The free answer as a reply: its paragraphs (a "TODOS:" block as plain points), the hosts of its sources. Pure (tests). */
	static Reply freeReply(String answer, String hosts, Lang lang) {
		Reply.Builder b = new Reply.Builder("FREE_CHAT");
		StringBuilder para = new StringBuilder();
		for (String line : (answer == null ? "" : answer).split("\n")) {
			String s = line.strip();
			if (s.replace("*", "").equalsIgnoreCase("TODOS:")) s = lang == Lang.DE ? "Zu tun:" : "To do:";
			if (s.isEmpty()) {
				if (!para.isEmpty()) b.text(para.toString().strip());
				para.setLength(0);
				continue;
			}
			para.append(s).append('\n');
		}
		if (!para.isEmpty()) b.text(para.toString().strip());
		if (hosts != null && !hosts.isBlank()) b.muted((lang == Lang.DE ? "Quellen: " : "Sources: ") + hosts);
		return b.build();
	}

	private Reply fallback(String text, List<Turn> history, World w, PageContext page, String why) {
		Reply r = local.respond(text, history, w, page);
		if (why == null || quiet) return r;
		List<Reply.Block> blocks = new ArrayList<>(r.blocks());
		blocks.add(new Reply.Text(why, true));
		return r.with(Reply.Source.LOCAL, null, 0, blocks);
	}

	/**
	 * Grund klein unter der Antwort, in der Sprache des Gesprächs ("Modell nicht bereit, einfache Antwort"). Dienst vom Betreiber
	 * aus oder Mod zu alt: kein Grund an jeder Antwort (still die Regeln; "zu alt" sagt der Assistent einmal für sich).
	 */
	private String reason(LlmException e) {
		return switch (e.kind) {
			case OFF, OUTDATED -> null;
			case UNAVAILABLE -> e.getMessage() != null && e.getMessage().contains("not found") ? Texts.t("model.missing") : Texts.t("model.notReady");
			case TIMEOUT -> Texts.t("model.slow");
			case BAD_RESPONSE -> Texts.t("model.bad");
			case HTTP -> Texts.t("model.notReady");
			case LIMIT -> Texts.t("model.limit");
			case AUTH -> Texts.t("model.key");
			case CONSENT -> Texts.t("model.consent");
			case CANCELLED -> Texts.t("model.stopped");
		};
	}

	private static Reply stopped() {
		Reply r = new Reply.Builder("STOPPED").notUnderstood().muted(Texts.t("model.stopped")).build();
		return r.with(Reply.Source.MODEL, null, 0, r.blocks());
	}

	/** Höchstens zwei Sätze (Smalltalk), ohne Markdown, nicht zu lang. */
	static String twoSentences(String s) {
		String c = clean(s);
		java.util.regex.Matcher m = java.util.regex.Pattern.compile("[.!?…](\\s|$)").matcher(c);
		int ends = 0, cut = -1;
		while (m.find()) {
			if (++ends == 2) {
				cut = m.end();
				break;
			}
		}
		if (cut > 0) c = c.substring(0, cut).trim();
		return c.length() > 240 ? c.substring(0, 237).trim() + "…" : c;
	}

	/** Kurzer Kontext für Anbieter, die nur Satz und Kontext bekommen (Cloud): offene Seite, aktive Ziele, letzte Frage. */
	String context(List<Turn> history, World w, PageContext page) {
		List<LlmClient.Msg> m = understandMessages("", history, w, page);
		String u = m.get(m.size() - 1).content();
		int i = u.lastIndexOf("Player message:");
		String ctx = i >= 0 ? u.substring(0, i).trim() : u.trim();
		return ctx.length() > 600 ? ctx.substring(0, 600) : ctx;
	}

	private static LlmClient.Progress thinkingProgress(Listener l) {
		long t0 = System.nanoTime();
		return new LlmClient.Progress() {
			@Override
			public void thinking(String soFar) {
				l.status("Thinking " + (System.nanoTime() - t0) / 1_000_000_000L + " s…");
			}
		};
	}

	/** Mehrere Antworten zu einer: Blöcke hintereinander, Änderungen zu einer Vorschau. */
	static Reply merge(List<Reply> parts) {
		if (parts.size() == 1) return parts.get(0);
		List<Reply.Block> blocks = new ArrayList<>();
		List<Reply.ToolCall> calls = new ArrayList<>();
		List<String> desc = new ArrayList<>();
		boolean understood = true;
		StringBuilder intent = new StringBuilder();
		for (Reply r : parts) {
			blocks.addAll(r.blocks());
			understood &= r.understood();
			intent.append(intent.isEmpty() ? "" : "+").append(r.intent());
			if (r.pending() != null) {
				calls.addAll(r.pending().calls());
				desc.add(r.pending().description());
			}
		}
		Reply.Changeset cs = calls.isEmpty() ? null : new Reply.Changeset(String.join("; ", desc), List.copyOf(calls));
		return new Reply(intent.toString(), understood, List.copyOf(blocks), cs);
	}

	/** Modell-Text aufräumen: kein Markdown, keine Überschriften, höchstens ~500 Zeichen. */
	static String clean(String s) {
		if (s == null) return "";
		String t = s.replace("**", "").replace("__", "").replaceAll("(?m)^#+\\s*", "").replaceAll("(?m)^\\s*[-*•]\\s+", "")
				.replaceAll("\\s+", " ").trim();
		if (t.length() > 500) {
			int cut = t.lastIndexOf(". ", 500);
			t = cut > 100 ? t.substring(0, cut + 1) : t.substring(0, 500) + "…";
		}
		return t;
	}

	// ------------------------------------------------------------------ was das Modell oft vergisst: set_stock

	/**
	 * "ich hab 40 newts und will hunter fortune maxen": das Modell liefert oft nur add_goal und lässt set_stock weg (in jedem cloudCheck). Nennt ein
	 * Satz ausdrücklich "ich hab N <Shard>" (eine Aussage, keine Frage) und fehlt set_stock für diesen Shard im Plan, setzt die Mod den Aufruf
	 * selbst dazu, und zwar vorne, damit die Menge schon gilt, wenn das Ziel geplant wird. Es zählt nur eine Zahl direkt hinter dem Verb, vor
	 * einem eindeutig erkannten Shard; bei einer Rückfrage des Modells, einem Fragezeichen oder einem unklaren Namen bleibt der Plan, wie er ist.
	 * Anleitung und Werkzeuge des Modells ändern sich dadurch nicht, und die Änderung braucht weiter "Apply".
	 */
	static ModelPlan complete(ModelPlan plan, String text, Nlu nlu) {
		if (!plan.question().isBlank()) return plan;
		List<ModelPlan.Call> add = impliedStock(plan, text, nlu);
		if (add.isEmpty()) return plan;
		List<ModelPlan.Call> calls = new ArrayList<>(add);
		calls.addAll(plan.calls());
		return new ModelPlan(calls, plan.question(), plan.lang(), plan.say());
	}

	/** Das Verb mit einer Zahl dahinter: "ich hab 40 newts", "i have 12 salamanders", "i got like 12 …"; "do i have 40 …" ist eine Frage und zählt nicht. */
	private static final Pattern HAVE_N = Pattern.compile("(?<!\\bdo )(?<!\\bdoes )(?<!\\bdid )(?<!\\bcan )(?<!\\bcould )"
			+ "\\b(?:(?:ich\\s+)?(?:hab|habe|besitze)|i\\s+(?:have|got|own)|i'?ve(?:\\s+got)?)\\s+"
			+ "(?:(?:so|jetzt|gerade|grad|noch|schon|ca|etwa|ungefähr|ungefaehr|about|around|like|roughly|now|currently|only|just)\\s+){0,2}"
			+ "(\\d{1,6})\\s+((?:[\\p{L}'-]+\\s+){0,3}[\\p{L}'-]+)");
	/** Wörter, bei denen der Shard-Name aufhört ("40 newts UND will …"). */
	private static final Set<String> NAME_END = Set.of("und", "and", "aber", "but", "will", "want", "wants", "möchte", "moechte", "brauche", "need", "needs",
			"for", "für", "fuer", "to", "zu", "my", "mein", "meine", "meinen", "habe", "hab", "have", "got", "ich", "i", "also", "auch", "dazu", "plus", "oder",
			"or", "with", "mit", "damit", "weil", "because", "so", "dann", "then", "now", "jetzt", "noch", "schon", "gerade", "grad", "aktuell", "currently",
			"already", "yet", "lol", "btw", "pls", "please", "bitte", "ob", "wie", "how", "what", "wo", "where");
	/** Was nach "ich hab 3 …" kein Shard ist. */
	private static final Set<String> NOT_A_SHARD = Set.of("level", "levels", "lvl", "lv", "minuten", "minute", "minutes", "min", "stunden", "stunde", "hours",
			"hour", "tage", "tag", "days", "day", "coins", "coin", "punkte", "points", "fragen", "questions", "ideen", "ideas", "zeit", "time", "kills", "mobs",
			"shards", "shard");

	/** Die set_stock-Aufrufe, die der Satz verlangt und der Plan nicht hat (höchstens drei; leer, wenn nichts fehlt). */
	static List<ModelPlan.Call> impliedStock(ModelPlan plan, String text, Nlu nlu) {
		if (text == null || text.indexOf('?') >= 0) return List.of();
		List<ModelPlan.Call> out = new ArrayList<>();
		Set<String> seen = new HashSet<>();
		Matcher m = HAVE_N.matcher(Nlu.normalize(text));
		int from = 0;
		// nach der Zahl weitersuchen, nicht nach dem ganzen Namen: "i have 30 grove and i have 12 fly" hat zwei Aussagen
		while (out.size() < ModelPlan.MAX_CALLS && m.find(from)) {
			from = m.end(1);
			int n;
			try {
				n = Integer.parseInt(m.group(1));
			} catch (NumberFormatException e) {
				continue;
			}
			Shard s = stockShard(nlu, m.group(2));
			if (s == null || !seen.add(s.id()) || stockCovered(plan, nlu, s)) continue;
			Map<String, String> args = new LinkedHashMap<>();
			args.put("shard", s.name());
			args.put("count", String.valueOf(n));
			out.add(new ModelPlan.Call("set_stock", args));
		}
		return out;
	}

	/** Der Shard direkt hinter der Zahl: der Name bis zum ersten Stoppwort (höchstens vier Wörter), eindeutig oder gar nicht (nichts raten). */
	private static Shard stockShard(Nlu nlu, String span) {
		List<String> words = new ArrayList<>();
		for (String w : span.trim().split("\\s+")) {
			if (NAME_END.contains(w)) break;
			words.add(w);
		}
		if (words.isEmpty() || NOT_A_SHARD.contains(words.get(0))) return null;
		for (int k = words.size(); k >= 1; k--) {
			Nlu.NameHit h = nlu.findShard(String.join(" ", words.subList(0, k)));
			if (h.shard() != null) return h.shard();
			if (!h.ambiguous().isEmpty()) return null;
		}
		return null;
	}

	/** Hat der Plan die Menge dieses Shards schon (set_stock, oder set_level über 10, das {@code toParsed} als Menge liest)? */
	private static boolean stockCovered(ModelPlan plan, Nlu nlu, Shard s) {
		for (ModelPlan.Call c : plan.calls()) {
			Integer lv = c.intArg("level");
			boolean stock = c.tool().equals("set_stock") || c.tool().equals("set_level") && lv != null && lv > 10;
			if (!stock) continue;
			Nlu.NameHit h = nlu.findShard(c.arg("shard"));
			if (h.shard() != null && h.shard().id().equals(s.id())) return true;
		}
		return false;
	}

	// ------------------------------------------------------------------ Werkzeug-Aufruf → verstandene Absicht

	private static Nlu.Parsed parsed(Nlu.Intent i, List<Shard> shards, List<String> amb, String stat, Integer number, Integer level,
			Source.Activity activity, String island, boolean enable, String name, String group, String text, Playbook.Pursuit pursuit, String boss,
			String topic) {
		return new Nlu.Parsed(i, shards, amb, stat, number, level, activity, island, enable, name, group, text, pursuit, boss, topic);
	}

	private static Nlu.Parsed simple(Nlu.Intent i, String text) {
		return parsed(i, List.of(), List.of(), null, null, null, null, null, true, null, null, text, null, null, null);
	}

	/** Ein Shard-Name aus dem Modell: unscharf aufgelöst; mehrdeutig → Rückfrage, unbekannt → ungültig. */
	private static Nlu.NameHit shard(Nlu nlu, String name) throws ModelPlan.Invalid {
		Nlu.NameHit h = nlu.findShard(name);
		if (h.shard() == null && h.ambiguous().isEmpty()) throw new ModelPlan.Invalid("unknown shard \"" + name + "\"");
		return h;
	}

	private static Nlu.Parsed withShard(Nlu.Intent i, Nlu.NameHit h, Integer number, Integer level, String text) {
		return parsed(i, h.shard() == null ? List.of() : List.of(h.shard()), h.ambiguous(), null, number, level, null, null, true, null, null, text,
				null, null, null);
	}

	private static String stat(Nlu nlu, String name) throws ModelPlan.Invalid {
		String s = nlu.findStat(name);
		if (s == null) throw new ModelPlan.Invalid("unknown stat \"" + name + "\"");
		return s;
	}

	static Nlu.Parsed toParsed(ModelPlan.Call c, Nlu nlu, World w, String text) throws ModelPlan.Invalid {
		ShardData d = w.data();
		Integer level = c.intArg("level");
		if (level != null && (level < 1 || level > 10)) level = Math.max(0, Math.min(10, level));
		switch (c.tool()) {
			case "search_shards":
				return parsed(Nlu.Intent.SEARCH, List.of(), List.of(), null, null, null, null, null, true, c.arg("query"), null, text, null, null, null);
			case "shard_info":
				return withShard(Nlu.Intent.WHAT_IS, shard(nlu, c.arg("shard")), null, null, text);
			case "shard_sources":
				return withShard(Nlu.Intent.WHERE, shard(nlu, c.arg("shard")), null, null, text);
			case "fusion_path":
				return withShard(Nlu.Intent.HOW_GET, shard(nlu, c.arg("shard")), c.intArg("amount"), null, text);
			case "why_unreachable":
				return withShard(Nlu.Intent.WHY, shard(nlu, c.arg("shard")), null, null, text);
			case "stock_info":
				return withShard(Nlu.Intent.STOCK_INFO, shard(nlu, c.arg("shard")), null, null, text);
			case "stat_givers":
				return parsed(Nlu.Intent.STAT_GIVERS, List.of(), List.of(), stat(nlu, c.arg("stat")), null, level, null, null, true, null, null, text,
						null, null, null);
			case "stat_missing":
				return parsed(Nlu.Intent.MISSING_FOR, List.of(), List.of(), stat(nlu, c.arg("stat")), null, null, null, null, true, null, null, text,
						null, null, null);
			case "combine": {
				Nlu.NameHit a = shard(nlu, c.arg("a")), b = shard(nlu, c.arg("b"));
				if (a.shard() == null) return withShard(Nlu.Intent.COMBINE, a, null, null, text);
				if (b.shard() == null) return withShard(Nlu.Intent.COMBINE, b, null, null, text);
				return parsed(Nlu.Intent.COMBINE, List.of(a.shard(), b.shard()), List.of(), null, null, null, null, null, true, null, null, text, null,
						null, null);
			}
			case "plan_compute": {
				String f = c.arg("focus") == null ? "next" : c.arg("focus").toLowerCase(Locale.ROOT);
				return simple(f.equals("now") ? Nlu.Intent.NOW : f.equals("duration") ? Nlu.Intent.DURATION : Nlu.Intent.NEXT, text);
			}
			case "activity_plan": {
				Playbook.Pursuit pu;
				try {
					pu = Playbook.Pursuit.valueOf(c.arg("activity").toUpperCase(Locale.ROOT).replace(' ', '_'));
				} catch (RuntimeException e) {
					throw new ModelPlan.Invalid("unknown activity " + c.arg("activity"));
				}
				String boss = c.arg("boss") == null ? null : c.arg("boss").toLowerCase(Locale.ROOT);
				if (boss != null && Playbook.boss(boss) == null) boss = Playbook.BOSS_WORDS.get(boss);
				if (pu != Playbook.Pursuit.SLAYER) boss = null;
				return parsed(Nlu.Intent.ACTIVITY_PLAN, List.of(), List.of(), null, null, null, null, null, true, null, null, text, pu, boss, null);
			}
			case "profile_info":
				return parsed(Nlu.Intent.PROFILE_INFO, List.of(), List.of(), null, null, null, null, null, true, null, null, text, null, null,
						topic(c.arg("what")));
			case "help":
				return simple(Nlu.Intent.HELP, text);
			case "add_goal": {
				String type = c.arg("type").toUpperCase(Locale.ROOT), key = c.arg("key");
				int lv = level == null || level < 1 ? 10 : level;
				// Die Mod korrigiert offensichtliche Verwechslungen: Stat als ATTRIBUTE, Gruppe als ATTRIBUTE, Shard als STAT
				if (!type.equals("GROUP") && nlu.findShard(key).shard() == null) {
					if (nlu.findStat(key) != null && !type.equals("AMOUNT")) type = "STAT";
					else if (isGroup(d, key)) type = "GROUP";
				}
				if (type.equals("STAT") && nlu.findStat(key) == null && nlu.findShard(key).shard() != null) type = "ATTRIBUTE";
				switch (type) {
					case "STAT":
						return parsed(Nlu.Intent.GOAL_STAT, List.of(), List.of(), stat(nlu, key), null, lv, null, null, true, null, null, text, null,
								null, null);
					case "ATTRIBUTE":
						return withShard(Nlu.Intent.GOAL_ATTRIBUTE, shard(nlu, key), null, lv, text);
					case "AMOUNT": {
						Integer amount = c.intArg("amount");
						if (amount == null || amount < 1) throw new ModelPlan.Invalid("AMOUNT goal without amount");
						return withShard(Nlu.Intent.GOAL_AMOUNT, shard(nlu, key), amount, null, text);
					}
					case "GROUP":
						return parsed(Nlu.Intent.GOAL_GROUP, List.of(), List.of(), null, null, lv, null, null, true, null, group(d, key), text, null, null,
								null);
					default:
						throw new ModelPlan.Invalid("unknown goal type " + type);
				}
			}
			case "set_stock": {
				Integer n = c.intArg("count");
				if (n == null || n < 0) throw new ModelPlan.Invalid("count missing");
				return withShard(Nlu.Intent.SET_STOCK, shard(nlu, c.arg("shard")), n, null, text);
			}
			case "set_level": {
				Integer lv = c.intArg("level");
				if (lv == null) throw new ModelPlan.Invalid("level missing");
				// "fly to 12" ist eine Anzahl, kein Level (Level gehen nur bis 10)
				if (lv > 10) return withShard(Nlu.Intent.SET_STOCK, shard(nlu, c.arg("shard")), lv, null, text);
				return withShard(Nlu.Intent.SET_LEVEL, shard(nlu, c.arg("shard")), null, Math.max(0, Math.min(10, lv)), text);
			}
			case "set_switch": {
				String n = c.arg("name").toLowerCase(Locale.ROOT).replace(' ', '_');
				Integer v = c.intArg("value");
				if (v == null || v < 0) throw new ModelPlan.Invalid("value missing");
				if (n.contains("fortune")) return parsed(Nlu.Intent.SET_HUNTER_FORTUNE, List.of(), List.of(), "Hunting Fortune", v, null, null, null,
						true, null, null, text, null, null, null);
				if (n.contains("level")) return parsed(Nlu.Intent.SET_HUNTING_LEVEL, List.of(), List.of(), null, v, v, null, null, true, null, null,
						text, null, null, null);
				throw new ModelPlan.Invalid("unknown switch " + n);
			}
			case "set_playstyle": {
				String what = c.arg("what");
				boolean on = Boolean.parseBoolean(c.arg("enabled"));
				Source.Activity a = Lexicon.ACTIVITY.get(what.toLowerCase(Locale.ROOT).trim());
				if (a == null) {
					for (var e : Lexicon.ACTIVITY.entrySet()) if (what.toLowerCase(Locale.ROOT).contains(e.getKey())) a = e.getValue();
				}
				String island = a == null ? nlu.findIsland(what) : null;
				if (a == null && island == null) throw new ModelPlan.Invalid("unknown activity or island " + what);
				return parsed(Nlu.Intent.PLAYSTYLE, List.of(), List.of(), null, null, null, a, island, on, null, null, text, null, null, null);
			}
			case "pause_goal", "delete_goal": {
				Nlu.Intent i = c.tool().equals("delete_goal") ? Nlu.Intent.DELETE_GOAL
						: c.arg("paused") == null || Boolean.parseBoolean(c.arg("paused")) ? Nlu.Intent.PAUSE_GOAL : Nlu.Intent.RESUME_GOAL;
				return goalRef(i, c.arg("goal"), nlu, w, text);
			}
			case "profile_create":
				return parsed(Nlu.Intent.PROFILE_CREATE, List.of(), List.of(), null, null, null, null, null, true, c.arg("name"), null, text, null, null, null);
			case "profile_switch":
				return parsed(Nlu.Intent.PROFILE_SWITCH, List.of(), List.of(), null, null, null, null, null, true, c.arg("name"), null, text, null, null, null);
			case "profile_rename":
				return parsed(Nlu.Intent.PROFILE_RENAME, List.of(), List.of(), null, null, null, null, null, true, c.arg("name"), null, text, null, null, null);
			default:
				throw new ModelPlan.Invalid("tool not usable here: " + c.tool());
		}
	}

	/** Welches Ziel meint der Spieler? Erst die vorhandenen Ziele (Stat, Shard, Gruppe), dann Namen allgemein. */
	private static Nlu.Parsed goalRef(Nlu.Intent i, String goal, Nlu nlu, World w, String text) throws ModelPlan.Invalid {
		String st = nlu.findStat(goal);
		Nlu.NameHit sh = nlu.findShard(goal);
		for (Goal g : w.profile().goals) {
			boolean hit = switch (g.type) {
				case STAT -> st != null && g.key.equalsIgnoreCase(st);
				case ATTRIBUTE, AMOUNT -> sh.shard() != null && g.key.equals(sh.shard().id());
				case GROUP -> g.label(w.data()).toLowerCase(Locale.ROOT).contains(goal.toLowerCase(Locale.ROOT));
			};
			if (!hit) continue;
			return switch (g.type) {
				case STAT -> parsed(i, List.of(), List.of(), st, null, null, null, null, true, null, null, text, null, null, null);
				case ATTRIBUTE, AMOUNT -> parsed(i, List.of(sh.shard()), List.of(), null, null, null, null, null, true, null, null, text, null, null, null);
				case GROUP -> parsed(i, List.of(), List.of(), null, null, null, null, null, true, null, g.key, text, null, null, null);
			};
		}
		if (st != null) return parsed(i, List.of(), List.of(), st, null, null, null, null, true, null, null, text, null, null, null);
		if (sh.shard() != null) return parsed(i, List.of(sh.shard()), List.of(), null, null, null, null, null, true, null, null, text, null, null, null);
		throw new ModelPlan.Invalid("no goal matches \"" + goal + "\"");
	}

	static boolean isGroup(ShardData d, String key) {
		try {
			group(d, key);
			return true;
		} catch (ModelPlan.Invalid e) {
			return false;
		}
	}

	/** "legendary", "rarity:LEGENDARY", "hunting", "skill:Hunting" → Gruppen-Schlüssel. */
	static String group(ShardData d, String key) throws ModelPlan.Invalid {
		String k = key.trim();
		String v = k.contains(":") ? k.substring(k.indexOf(':') + 1).trim() : k;
		v = v.replaceAll("(?i)^(all|alle)\\s+", "").replaceAll("(?i)\\s*(attributes?|attribute|shards?)$", "").trim();
		for (Rarity r : Rarity.values()) if (r.name().equalsIgnoreCase(v) || r.label().equalsIgnoreCase(v)) return "rarity:" + r.name();
		for (String s : ShardQuery.allSkills(d)) if (s.equalsIgnoreCase(v)) return "skill:" + s;
		throw new ModelPlan.Invalid("unknown group " + key);
	}

	static String topic(String what) {
		if (what == null || what.isBlank()) return "profile";
		String t = what.toLowerCase(Locale.ROOT).replace('_', ' ').trim();
		if (t.contains("slayer")) return "slayer";
		if (t.contains("fortune")) return "hunter_fortune";
		if (t.contains("skyblock") || t.equals("sb") || t.contains("sb level")) return "skyblock";
		if (t.startsWith("skill")) return "skills";
		if (t.contains("profile") || t.contains("profil")) return "profile";
		for (String sk : List.of("hunting", "combat", "mining", "farming", "foraging", "fishing", "enchanting", "alchemy", "taming")) {
			if (t.contains(sk)) return sk;
		}
		return "profile";
	}

	// ------------------------------------------------------------------ Prompts

	/**
	 * Anleitung für Schritt 1. Sie geht mit jeder Frage an das Modell (bei Groq zählt sie gegen die Token je Minute), darum so kurz,
	 * wie die Trefferquote es erlaubt. Gemessen mit qwen3.5:4b auf 147 Sätzen (docs/ASSISTANT.md, "Anleitung kürzen", 29.11.2026):
	 * vorher 9.310 Zeichen und 98 % (144/147), jetzt 6.969 Zeichen und 98 % (144/147). Gekürzt wurde bei den Werkzeug-Zeilen (keine
	 * [Angaben] je Parameter, kürzere Beschreibungen) und bei den Beispielen (13 statt 22). Weiter gekürzt fiel die Quote:
	 * 8 statt 13 Beispiele 94 %, knappere Regeln 96 %, nur Auswahlregeln ohne Beschreibungen 86 %, Regeln zusammengestrichen 90 %.
	 * Nicht streichen: die Regeln je Werkzeug ("wann welches"), die Stat-Beispiele in stat_givers/add_goal ("max magic find" wurde sonst
	 * ein Attribut-Ziel) und die Beispiele mit der vollen Antwort. Nach jeder Änderung: gradlew modelBench und gradlew cloudPrompt.
	 */
	static final String SYSTEM = """
			You turn a Hypixel SkyBlock player's message into tool calls for the SkyAttribute mod (attribute shards, hunting, fusion, goals, the player's own profile).
			Answer ONLY with JSON: {"calls":[{"tool":"<name>", <arguments>}], "question":"", "say":"", "lang":"en" or "de"}.
			General rules:
			- Each separate wish gets its own call (at most 3). Usually it is 1 call.
			- Write shard, stat and island names exactly as the player wrote them, even unknown words; the mod corrects typos and checks names.
			- Small talk or anything not about the mod (jokes, weather, how are you, questions about you): no calls; put a friendly reply of at most two short sentences in the player's language into "say" that invites them back to shards, goals or their plan.
			- If something essential is missing (e.g. which shard), answer with no calls and one short "question" in the player's language.
			- lang is the language of the player's message (de for German, else en).
			How to choose:
			- "max <stat>", "maximize <stat>" -> add_goal type STAT. "Hunter Fortune" is a stat.
			- "<shard> to N", "<shard> auf N", "max <shard>" -> add_goal type ATTRIBUTE with that level (max = 10).
			- "I need N <shard>", "ich brauche N <shard>" -> add_goal type AMOUNT (not fusion_path).
			- "all <rarity> attributes" -> add_goal type GROUP key "rarity:<RARITY>"; "all <skill> attributes" -> GROUP key "skill:<Skill>".
			- "how do I get/make <shard>", "fastest way to <shard>" -> fusion_path. "where is/find <shard>", "wo gibt es <shard>" -> shard_sources.
			- Only a shard name, or "what is <shard>" -> shard_info. "<a> + <b>", "<a> and <b> fuse" -> combine.
			- Statements set values: "I have N <shard>", "ich habe N <shard>" -> set_stock; "my <shard> is level N" -> set_level; "my hunter fortune is N", "hunter fortune N" -> set_switch hunter_fortune; "I am hunting level N" -> set_switch hunting_level.
			- Questions only read values, never set them: "what is my ... level", "wie hoch ist mein ..." -> profile_info; "how many <shard> do I have" -> stock_info; "what am I missing for <stat>" -> stat_missing.
			- "I want to do X", "ich will X machen", "X build", "what do I need for X" -> activity_plan. "I do X" / "I don't do X" / "no X" / "kein X" -> set_playstyle (enabled true/false).
			- Activities: SLAYER, MINING (gemstones, minen), FARMING (garden, crops, pests, farmen), FORAGING (trees, wood, Holz, Bäume), FISHING (angeln), HUNTING (jagen, lasso, traps), COMBAT (kämpfen, fighting), DUNGEONS (catacombs), MAGIC_FIND (loot, drops, mf).
			- Slayer bosses: zombie (Revenant), spider (Tarantula, Spinne), wolf (Sven), enderman (Voidgloom, eman, ender), blaze (Inferno), vampire (Riftstalker). Leave "boss" out if the player did not name one.
			- "what can I do right now" -> plan_compute focus now; "what's next" -> focus next; "how long" -> focus duration.
			- Goals: pause/resume -> pause_goal (paused true/false); delete/remove -> delete_goal; "goal" is what the goal is about.
			- Plan profiles: "new/create profile N" -> profile_create; "switch to/use profile N" -> profile_switch; "rename profile to N" -> profile_rename.
			Tools (? = optional):
			%s
			Examples:
			"i want max mining fortune" -> {"calls":[{"tool":"add_goal","type":"STAT","key":"Mining Fortune","level":10}],"question":"","say":"","lang":"en"}
			"chill auf 6" -> {"calls":[{"tool":"add_goal","type":"ATTRIBUTE","key":"chill","level":6}],"question":"","say":"","lang":"de"}
			"i need 32 verdant" -> {"calls":[{"tool":"add_goal","type":"AMOUNT","key":"verdant","amount":32}],"question":"","say":"","lang":"en"}
			"all rare attributes please" -> {"calls":[{"tool":"add_goal","type":"GROUP","key":"rarity:RARE","level":10}],"question":"","say":"","lang":"en"}
			"how do i make 5 lizard king" -> {"calls":[{"tool":"fusion_path","shard":"lizard king","amount":5}],"question":"","say":"","lang":"en"}
			"cod + mist" -> {"calls":[{"tool":"combine","a":"cod","b":"mist"}],"question":"","say":"","lang":"en"}
			"ich habe 7 chill und mein fly ist level 3" -> {"calls":[{"tool":"set_stock","shard":"chill","count":7},{"tool":"set_level","shard":"fly","level":3}],"question":"","say":"","lang":"de"}
			"what's my mining level" -> {"calls":[{"tool":"profile_info","what":"mining"}],"question":"","say":"","lang":"en"}
			"i want to grind trees" -> {"calls":[{"tool":"activity_plan","activity":"FORAGING"}],"question":"","say":"","lang":"en"}
			"ich will sven machen" -> {"calls":[{"tool":"activity_plan","activity":"SLAYER","boss":"wolf"}],"question":"","say":"","lang":"de"}
			"no rift for me" -> {"calls":[{"tool":"set_playstyle","what":"rift","enabled":false}],"question":"","say":"","lang":"en"}
			"add an attribute goal" -> {"calls":[],"question":"Which shard, and to which level?","say":"","lang":"en"}
			"tell me a joke" -> {"calls":[],"question":"","say":"Jokes are not my thing, I only know shards. Want me to plan your next fusion?","lang":"en"}
			""";

	static String toolList() {
		StringBuilder sb = new StringBuilder();
		for (Tools.Tool t : Tools.ALL) {
			sb.append("- ").append(t.name()).append('(');
			for (int i = 0; i < t.params().size(); i++) {
				Tools.Param p = t.params().get(i);
				sb.append(i == 0 ? "" : ", ").append(p.name()).append(p.required() ? "" : "?");
				if (!p.type().equals("string")) sb.append(": ").append(p.type());
			}
			sb.append(')');
			if (!t.description().isEmpty()) sb.append(": ").append(t.description());
			for (Tools.Param p : t.params()) {
				if (!p.description().isEmpty()) sb.append(" [").append(p.name()).append(": ").append(p.description()).append(']');
			}
			sb.append('\n');
		}
		return sb.toString();
	}

	private static String systemPrompt;

	static synchronized String systemPrompt() {
		if (systemPrompt == null) systemPrompt = SYSTEM.formatted(toolList().trim());
		return systemPrompt;
	}

	/** Nur für den Vergleich (ModelBench, {@code -PbenchPrompt=<datei>}): eine andere Anleitung, ohne den Quelltext zu ändern. */
	static synchronized void overrideSystemPrompt(String text) {
		systemPrompt = text;
	}

	static List<LlmClient.Msg> understandMessages(String text, List<Turn> history, World w, PageContext page) {
		ShardData d = w.data();
		StringBuilder ctx = new StringBuilder("Context:\n");
		if (page != null && page.page() != null && !page.page().isEmpty()) {
			Shard s = page.shardId() == null ? null : d.byId(page.shardId());
			ctx.append("- open page: ").append(page.page().toLowerCase(Locale.ROOT)).append(s != null ? " (shard " + s.name() + ")" : "").append('\n');
		}
		List<String> goals = new ArrayList<>();
		for (Goal g : w.profile().goals) goals.add(g.label(d) + (g.paused ? " (paused)" : ""));
		ctx.append("- active goals: ").append(goals.isEmpty() ? "none" : String.join("; ", goals)).append('\n');
		World.Game g = w.game();
		if (g.known()) {
			StringBuilder pr = new StringBuilder();
			if (g.skills().containsKey("hunting")) pr.append("Hunting ").append(g.skills().get("hunting")).append(", ");
			if (!g.slayer().isEmpty()) pr.append("slayer ").append(g.slayer()).append(", ");
			if (g.hunterFortune() >= 0) pr.append("Hunter Fortune ").append(g.hunterFortune()).append(", ");
			ctx.append("- player: ").append(pr.toString().replaceAll(", $", "")).append('\n');
		}
		if (history != null && !history.isEmpty()) {
			for (Turn t : history.subList(Math.max(0, history.size() - 2), history.size())) {
				String first = t.reply() == null ? "" : t.reply().plainText().split("\n", 2)[0];
				ctx.append("- earlier: player \"").append(t.user()).append("\" -> app: ").append(first.length() > 120 ? first.substring(0, 120) : first)
						.append('\n');
			}
		}
		return List.of(LlmClient.Msg.system(systemPrompt()), LlmClient.Msg.user(ctx + "Player message: " + text));
	}

	static final String ANSWER = """
			You are the assistant inside the SkyAttribute mod for Hypixel SkyBlock (attribute shards). Reply to the player in %s with 1 to 3 \
			short, friendly sentences. Use only facts from DATA; never invent numbers, names, results or steps. Write shard, attribute, stat, \
			island, mob and boss names exactly as DATA writes them (English, never translated, same spelling). Do not add tips, places or \
			menus that DATA does not mention. The app shows tables and buttons under your text, so do not list everything. %s Plain text \
			only: no markdown, no lists.""";

	/** Was der Text zu "Apply" sagen darf: nur bei einer wartenden Änderung (sonst erfindet das Modell gern einen Apply-Knopf). */
	static String applyRule(Reply merged) {
		if (merged.pending() != null) {
			return "A change is waiting: \"" + merged.pending().description() + "\". Say that it happens only when the player presses Apply.";
		}
		boolean choice = merged.blocks().stream().anyMatch(b -> b instanceof Reply.Actions a
				&& a.actions().stream().anyMatch(x -> x.kind() == Reply.Action.Kind.ASK));
		if (choice) {
			return "DATA asks the player to choose; ask that briefly and name the options exactly like the buttons in DATA (English). Nothing "
					+ "changes yet and there is no Apply button, so never mention Apply.";
		}
		return "Nothing is changed here and there is no Apply button, so never mention Apply.";
	}

	static List<LlmClient.Msg> answerMessages(String text, Reply merged, Lang lang) {
		// ohne die Shard-IDs der Chips: das Modell hielt "C4, U11" für Bedingungen
		String data = merged.plainText(false);
		if (data.length() > 1800) data = data.substring(0, 1800) + "\n…";
		return List.of(LlmClient.Msg.system(ANSWER.formatted(lang == Lang.DE ? "German" : "English", applyRule(merged))),
				LlmClient.Msg.user("Player message: " + text + "\nDATA:\n" + data));
	}

	private static final java.util.regex.Pattern NAME_WORD = java.util.regex.Pattern.compile("\\p{L}{5,}");

	/** Wörter der Shard- und Insel-Namen, die in DATA vorkommen (nur die kann der Text meinen). */
	static Set<String> names(ShardData d, String data) {
		String low = data.toLowerCase(Locale.ROOT);
		Set<String> out = new java.util.HashSet<>();
		List<String> all = new ArrayList<>();
		for (Shard s : d.all()) all.add(s.name());
		for (var r : d.regions()) all.add(r.name());
		for (String n : all) {
			if (!low.contains(n.toLowerCase(Locale.ROOT))) continue;
			var m = NAME_WORD.matcher(n);
			while (m.find()) out.add(m.group());
		}
		return out;
	}

	/**
	 * Fast richtig geschriebene Namen geraderücken ("Phantyre" → "Phanpyre"): ein Wort ab 5 Buchstaben, das einem Namens-Wort aus
	 * DATA bis auf einen Buchstaben (ab 8 Buchstaben: zwei) gleicht und keinem anderen genauso nah ist.
	 */
	static String fixNames(String text, Set<String> names) {
		if (names.isEmpty() || text.isEmpty()) return text;
		var m = NAME_WORD.matcher(text);
		StringBuilder sb = new StringBuilder();
		while (m.find()) {
			String w = m.group(), fix = w;
			// nur Wörter mit großem Anfang (Namen), damit "relevant" nicht zu "Revenant" wird
			if (!names.contains(w) && Character.isUpperCase(w.charAt(0))) {
				String lw = w.toLowerCase(Locale.ROOT), best = null;
				int bestD = Integer.MAX_VALUE;
				boolean tie = false, exact = false;
				for (String n : names) {
					// gleich oder Mehrzahl ("Salamanders")
					if (n.equalsIgnoreCase(w) || lw.startsWith(n.toLowerCase(Locale.ROOT))) {
						exact = true;
						break;
					}
					if (Math.abs(n.length() - w.length()) > 1) continue;
					int dist = Fuzzy.distance(lw, n.toLowerCase(Locale.ROOT));
					if (dist < bestD) {
						bestD = dist;
						best = n;
						tie = false;
					} else if (dist == bestD) tie = true;
				}
				if (!exact && best != null && !tie && bestD <= (w.length() >= 8 ? 2 : 1)) fix = best;
			}
			m.appendReplacement(sb, java.util.regex.Matcher.quoteReplacement(fix));
		}
		m.appendTail(sb);
		return sb.toString();
	}

	// nur eindeutige Wörter (nicht "was", "will", "die", "den", "find": gibt es auch im Englischen oder in Namen wie "Spider's Den")
	private static final Set<String> DE = Set.of("ich", "du", "mir", "mich", "mein", "meine", "meinen", "noch", "ist", "und", "nicht", "kann",
			"habe", "hab", "bitte", "fehlt", "damit", "welche", "welcher", "welches", "zeig", "zeige", "gib", "machen", "brauche", "brauch", "für",
			"mit", "bekomme", "finde", "alle", "nen", "einen", "eine", "der", "das", "dem", "von", "zum", "zur", "gibt", "soll", "sind", "wieviel",
			"wie", "wo", "auf", "maximiere", "maxen", "fusen", "erzähl", "viele", "jetzt", "möchte", "wann", "warum");
	private static final Set<String> EN = Set.of("i", "my", "me", "what", "whats", "how", "where", "the", "is", "and", "can", "want", "wanna",
			"need", "please", "pls", "show", "give", "do", "to", "of", "for", "with", "get", "all", "much", "many", "got", "like", "tell", "which",
			"it", "you", "are", "have", "now", "make", "stuff", "best", "go", "joke");

	/** Sprache der Antwort: eindeutige Wörter der Nachricht zählen; bei Gleichstand gilt, was das Modell erkannt hat. */
	static String language(String text, String modelLang) {
		int de = 0, en = 0;
		for (String t : text.toLowerCase(Locale.ROOT).split("[^\\p{L}]+")) {
			if (DE.contains(t)) de++;
			if (EN.contains(t)) en++;
		}
		if (de > en) return "de";
		if (en > de) return "en";
		return "de".equals(modelLang) ? "de" : "en";
	}
}
