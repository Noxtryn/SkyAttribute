package dev.skyattribute.assistant;

import dev.skyattribute.data.Shard;
import dev.skyattribute.data.ShardData;
import dev.skyattribute.data.Source;
import dev.skyattribute.fusion.FusionCalculator;
import dev.skyattribute.fusion.Plan;
import dev.skyattribute.planner.Goal;
import dev.skyattribute.planner.PlanProfile;
import dev.skyattribute.planner.PlanResult;
import dev.skyattribute.planner.Planner;
import dev.skyattribute.planner.Templates;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import static dev.skyattribute.assistant.Reply.Action;
import static dev.skyattribute.assistant.Reply.Action.Kind;
import static dev.skyattribute.assistant.Texts.t;

/**
 * Lokaler Assistent: versteht Ziele, Fragen und Einträge über Regeln ({@link Nlu}), rechnet mit dem Planer über die
 * {@link Tools} und schlägt Änderungen nur als Vorschau vor ("Apply"). Kein Sprachmodell, kein Netzwerk. Antwortet in der
 * Sprache des Spielers ({@link Lang}, Texte in {@link Texts}); Grüße, Dank und Kleinigkeiten beantwortet er freundlich.
 * Ohne Minecraft.
 */
public final class LocalAssistant implements Assistant {
	/** Modus "Local rules" (dann sagt er bei Unverstandenem, dass er nur feste Sätze kennt); von der Oberfläche gesetzt. */
	public static volatile boolean rulesMode = false;

	private Nlu nlu;
	private ShardData nluFor;

	private Nlu nlu(ShardData d) {
		if (nlu == null || nluFor != d) {
			nlu = new Nlu(d);
			nluFor = d;
		}
		return nlu;
	}

	@Override
	public Reply respond(String text, List<Turn> history, World w, PageContext page) {
		Lang lang = Assistant.language(text, history, page);
		return Texts.in(lang, () -> {
			ShardData d = w.data();
			Nlu.Parsed p = nlu(d).parse(text == null ? "" : text);
			// "this" auf der Shard-Seite: aktueller Shard, wenn kein Name genannt ist
			if (p.shards().isEmpty() && p.ambiguous().isEmpty() && page != null && page.shardId() != null && refersToThis(p.text())) {
				Shard cur = d.byId(page.shardId());
				if (cur != null) p = p.withIntent(intentForThis(p), List.of(cur));
			}
			return handle(w, p);
		});
	}

	/** Nlu für das Modell (Namen auflösen). */
	Nlu nluFor(ShardData d) {
		return nlu(d);
	}

	/**
	 * Antwort zu einer schon verstandenen Absicht – auch für den Modell-Assistenten, der so Tabellen, Chips und Knöpfe bekommt.
	 * Sprache: die des Threads ({@link Texts#in}).
	 */
	Reply handle(World w, Nlu.Parsed p) {
		ShardData d = w.data();
		if (!p.ambiguous().isEmpty() && p.shards().isEmpty() && p.intent() != Nlu.Intent.UNKNOWN) return ask(d, p);
		try {
			return switch (p.intent()) {
				case HELP -> help();
				case GREETING -> greeting(p.text());
				case THANKS -> new Reply.Builder("THANKS").text(t("thanks")).build();
				case ACK -> new Reply.Builder("ACK").text(t("ack")).build();
				case SMALLTALK -> friendly();
				case GOAL_STAT -> goalStat(w, p);
				case GOAL_ATTRIBUTE -> goalAttribute(w, p);
				case GOAL_AMOUNT -> goalAmount(w, p);
				case GOAL_GROUP -> goalGroup(w, p);
				case HOW_GET -> howGet(w, p);
				case WHERE -> where(p);
				case STAT_GIVERS -> statGivers(w, p);
				case COMBINE -> combine(w, p);
				case WHAT_IS -> whatIs(p);
				case NOW -> now(w);
				case NEXT -> next(w);
				case DURATION -> duration(w);
				case WHY -> why(w, p);
				case SET_STOCK -> setStock(w, p);
				case SET_LEVEL -> setLevel(w, p);
				case SET_HUNTER_FORTUNE -> setSwitch(w, "hunter_fortune", p.number(), t("label.hf"));
				case SET_HUNTING_LEVEL -> setSwitch(w, "hunting_level", p.level() != null ? p.level() : p.number(), t("label.huntingLevel"));
				case PLAYSTYLE -> playstyle(w, p);
				case PAUSE_GOAL, RESUME_GOAL, DELETE_GOAL -> manageGoal(w, p);
				case PROFILE_CREATE, PROFILE_SWITCH, PROFILE_RENAME -> profile(w, p);
				case ACTIVITY_PLAN -> activityPlan(w, p);
				case PROFILE_INFO -> profileInfo(w, p);
				case TRAPS -> traps(w);
				case MILESTONES -> milestones(w);
				case HUNT_RATE -> huntRate(w);
				case STOCK_INFO -> stockInfo(w, p);
				case MISSING_FOR -> missingFor(w, p);
				case SEARCH -> search(w, p.name() == null ? p.text() : p.name());
				case UNKNOWN -> didYouMean(w.data(), p.text());
			};
		} catch (RuntimeException e) {
			return new Reply.Builder("ERROR").notUnderstood().text(t("err.generic")).muted(e.getMessage() == null ? e.toString() : e.getMessage()).build();
		}
	}

	private static boolean refersToThis(String t) {
		String n = Nlu.normalize(t);
		return n.contains("this") || n.contains("dieses") || n.contains("diesen") || n.contains("den hier") || n.endsWith(" it") || n.startsWith("add to plan")
				|| n.startsWith("how do i get") || n.startsWith("where");
	}

	private static Nlu.Intent intentForThis(Nlu.Parsed p) {
		String n = Nlu.normalize(p.text());
		if (n.startsWith("add to plan") || n.contains("add this")) return Nlu.Intent.GOAL_ATTRIBUTE;
		return p.intent() == Nlu.Intent.UNKNOWN ? Nlu.Intent.HOW_GET : p.intent();
	}

	// ------------------------------------------------------------------ Gruß, Hilfe, Unverstandenes

	/** Beispiele als Fragen in der Sprache des Gesprächs (Nlu versteht beide). */
	private static final String[] EXAMPLES_EN = {"max hunter fortune", "i want to do slayers", "best shards for mining", "basilisk to 10",
			"how do i get hideonleaf", "what gives magic find", "how many newt do i have", "what's next?", "no dungeons"};
	private static final String[] EXAMPLES_DE = {"max hunter fortune", "ich will slayer machen", "wo gibt es newt", "basilisk auf 10",
			"wie bekomme ich hideonleaf", "was gibt magic find", "wie viele newt habe ich", "was kommt als nächstes?", "keine dungeons"};

	/** Die ersten {@code n} Beispiele der aktuellen Sprache als Knöpfe. */
	static Action[] examples(int n) {
		String[] ex = Texts.lang() == Lang.DE ? EXAMPLES_DE : EXAMPLES_EN;
		List<Action> acts = new ArrayList<>();
		for (int i = 0; i < Math.min(n, ex.length); i++) acts.add(new Action(ex[i], Kind.ASK, ex[i]));
		return acts.toArray(Action[]::new);
	}

	/** Kurzer Gruß, ein Satz, was er kann, drei Vorschläge. */
	private static Reply greeting(String text) {
		String n = Nlu.normalize(text == null ? "" : text);
		String key = n.contains("morgen") || n.contains("morning") ? "greet.morning" : n.contains("abend") || n.contains("evening") ? "greet.evening"
				: n.startsWith("moin") ? "greet.moin" : "greet.hi";
		return new Reply.Builder("GREETING").text(t(key)).actions(examples(3)).build();
	}

	private static Reply help() {
		Reply.Builder b = new Reply.Builder("HELP").text(t("help.text")).muted(t("help.try"));
		b.actions(examples(9));
		return b.build();
	}

	/** Für den Modell-Assistenten: Hilfe mit Beispielen. */
	static Reply helpReply() {
		return help();
	}

	/** Für den Modell-Assistenten: Rückfrage bei mehrdeutigem Namen. */
	static Reply askReply(ShardData d, Nlu.Parsed p) {
		return ask(d, p);
	}

	/**
	 * Nie eine Sackgasse: über alles suchen (Shards, Stats, Fähigkeiten, Tätigkeiten) und die nächsten Treffer anbieten. Ohne
	 * Treffer ein freundlicher Satz und Beispiele (im Modus "Local rules" mit dem ehrlichen Hinweis, dass er nur feste Sätze kennt).
	 */
	private Reply didYouMean(ShardData d, String text) {
		List<String[]> sug = nlu(d).suggestions(text);
		if (sug.isEmpty()) return friendly();
		Reply.Builder b = new Reply.Builder("UNKNOWN").notUnderstood();
		b.text(t("dym.title"));
		List<Action> acts = new ArrayList<>();
		for (String[] s : sug) acts.add(new Action(s[0], Kind.ASK, s[1]));
		b.actions(acts.toArray(Action[]::new));
		b.muted(t("dym.help"));
		return b.build();
	}

	/** Freundlicher Satz statt "nicht verstanden", dann Vorschläge. */
	static Reply friendly() {
		Reply.Builder b = new Reply.Builder("UNKNOWN").notUnderstood().text(t("unknown.friendly"));
		b.actions(examples(3));
		if (rulesMode) b.muted(t("unknown.rules"));
		return b.build();
	}

	/** Mehrdeutiger Name: Treffer anbieten (Klick stellt die Frage mit dem richtigen Namen neu). */
	private static Reply ask(ShardData d, Nlu.Parsed p) {
		Reply.Builder b = new Reply.Builder("ASK").text(t("ask.which"));
		List<Action> acts = new ArrayList<>();
		String lower = Nlu.normalize(p.text());
		for (String id : p.ambiguous()) {
			Shard s = d.byId(id);
			if (s == null) continue;
			acts.add(new Action(s.name(), Kind.ASK, replaceGuess(lower, s.name())));
			if (acts.size() >= 6) break;
		}
		b.chips(p.ambiguous().stream().limit(6).toList());
		b.actions(acts.toArray(Action[]::new));
		return b.build();
	}

	/** Ersetzt das unklare Wort durch den gewählten Namen (einfach: hängt den Namen an, wenn nichts passt). */
	private static String replaceGuess(String text, String name) {
		String[] words = text.split(" ");
		String first = name.toLowerCase(Locale.ROOT).split(" ")[0];
		for (int i = 0; i < words.length; i++) {
			if (words[i].length() >= 3 && first.startsWith(words[i].substring(0, Math.min(3, words[i].length())))) {
				words[i] = name.toLowerCase(Locale.ROOT);
				return String.join(" ", words);
			}
		}
		return text + " " + name.toLowerCase(Locale.ROOT);
	}

	private static Reply needShard(String intent) {
		return new Reply.Builder(intent).notUnderstood().text(t("need.which")).muted(t("need.typos")).build();
	}

	// ------------------------------------------------------------------ Tätigkeiten und Profil

	private static final String[] SLAYER_ASK = {"zombie", "spider", "wolf", "enderman", "blaze", "vampire"};

	private static String bossName(String key) {
		Playbook.Boss b = Playbook.boss(key);
		return b == null ? key : b.label();
	}

	private static Reply activityPlan(World w, Nlu.Parsed p) {
		ShardData d = w.data();
		Playbook.Pursuit pu = p.pursuit();
		World.Game g = w.game();
		if (pu == Playbook.Pursuit.SLAYER && p.boss() == null) {
			Reply.Builder b = new Reply.Builder("ASK").text(t("slayer.which"));
			List<Action> acts = new ArrayList<>();
			for (String k : SLAYER_ASK) {
				Integer lv = g.slayer().get(k);
				String label = k.substring(0, 1).toUpperCase(Locale.ROOT) + k.substring(1) + (lv != null ? " (LVL " + lv + ")" : "");
				acts.add(new Action(label, Kind.ASK, "slayer " + k));
			}
			b.actions(acts.toArray(Action[]::new));
			return b.build();
		}
		Playbook.Boss boss = p.boss() == null ? null : Playbook.boss(p.boss());
		List<Playbook.Pick> picks = Playbook.picks(d, w.table(), w.stock(), pu, boss);
		String title = boss != null ? "Slayer: " + boss.label() : pu.label;
		Reply.Builder b = new Reply.Builder("ACTIVITY_PLAN");
		if (picks.isEmpty()) return b.text(t("activity.none", title)).build();
		long maxed = picks.stream().filter(Playbook.Pick::maxed).count();
		long started = picks.stream().filter(x -> x.level() > 0 && !x.maxed()).count();
		b.text(t("activity.title", title, picks.size()));
		if (boss != null) {
			Integer lv = g.slayer().get(boss.key());
			if (lv != null) b.muted(t("activity.slayerLevel", boss.label(), lv));
		}
		List<List<String>> rows = new ArrayList<>();
		List<Playbook.Pick> top = picks.subList(0, Math.min(8, picks.size()));
		for (Playbook.Pick x : top) {
			rows.add(List.of(x.shard().name(), x.why(), x.maxed() ? "10 ✓" : x.level() > 0 ? String.valueOf(x.level()) : "–",
					x.maxed() ? t("done") : hours(x.hours())));
		}
		b.table(List.of(t("col.shard"), t("col.for"), t("col.lvl"), t("col.effort")), rows);
		b.muted(t("activity.have", maxed, picks.size(), started > 0 ? t("activity.started", started) : ""));
		b.chips(top.stream().map(x -> x.shard().id()).toList());
		List<Reply.ToolCall> calls = new ArrayList<>();
		for (Playbook.Pick x : top) {
			if (x.maxed() || calls.size() >= 5) continue;
			calls.add(Tools.call("add_goal", "type", "ATTRIBUTE", "key", x.shard().id(), "level", "10"));
		}
		if (!calls.isEmpty()) b.change(t("change.addGoals", calls.size()), calls.toArray(Reply.ToolCall[]::new));
		b.actions(new Action(t("btn.planner"), Kind.OPEN_PLANNER, null));
		return b.build();
	}

	private static Reply profileInfo(World w, Nlu.Parsed p) {
		World.Game g = w.game();
		Reply.Builder b = new Reply.Builder("PROFILE_INFO");
		if (!g.known()) return b.text(t("profile.unknown")).muted(t("profile.syncHint")).build();
		String topic = p.topic() == null ? "profile" : p.topic();
		switch (topic) {
			case "slayer" -> {
				if (g.slayer().isEmpty()) return b.text(t("slayer.notRead")).build();
				List<List<String>> rows = new ArrayList<>();
				for (String k : SLAYER_ASK) {
					Integer lv = g.slayer().get(k);
					rows.add(List.of(bossName(k), lv == null ? t("notRead") : "LVL " + lv));
				}
				return b.text(t("slayer.levels")).table(List.of(t("col.boss"), t("col.level")), rows).build();
			}
			case "hunter_fortune" -> {
				return b.text(g.hunterFortune() < 0 ? t("hf.notRead") : t("hf.value", g.hunterFortune())).build();
			}
			case "skyblock" -> {
				return b.text(g.skyblockLevel() < 0 ? t("sb.notRead") : t("sb.value", g.skyblockLevel())).build();
			}
			case "skills" -> {
				if (g.skills().isEmpty()) return b.text(t("skills.notRead")).build();
				List<List<String>> rows = new ArrayList<>();
				g.skills().forEach((k, v) -> rows.add(List.of(k.substring(0, 1).toUpperCase(Locale.ROOT) + k.substring(1), String.valueOf(v))));
				return b.text(t("skills.levels")).table(List.of(t("col.skill"), t("col.level")), rows).build();
			}
			case "profile" -> {
				List<List<String>> rows = new ArrayList<>();
				rows.add(List.of(t("row.profile"), g.profile() == null ? t("unknown") : g.profile()));
				rows.add(List.of(t("row.sbLevel"), g.skyblockLevel() < 0 ? t("notRead") : String.valueOf(g.skyblockLevel())));
				rows.add(List.of("Hunting", g.skills().containsKey("hunting") ? String.valueOf(g.skills().get("hunting")) : t("notRead")));
				rows.add(List.of(t("label.hf"), g.hunterFortune() < 0 ? t("notRead") : String.valueOf(g.hunterFortune())));
				return b.text(t("profile.what")).table(List.of("", t("col.value")), rows).build();
			}
			default -> {
				Integer lv = g.skills().get(topic);
				String n = topic.substring(0, 1).toUpperCase(Locale.ROOT) + topic.substring(1);
				return b.text(lv == null ? t("skill.notRead", n) : t("skill.value", n, lv)).build();
			}
		}
	}

	// ------------------------------------------------------------------ Jäger-Werkzeuge (Phase 14): nur gelesene Werte

	private static Reply traps(World w) {
		World.Hunt h = w.hunt();
		Reply.Builder b = new Reply.Builder("TRAPS");
		if (!h.known() || h.traps().isEmpty() && h.toolkitAt() == 0 && h.tabAt() == 0) return b.text(t("traps.unknown")).muted(t("traps.hint")).build();
		if (h.traps().isEmpty()) return b.text(t("traps.none")).muted(t("traps.hint")).build();
		long known = h.traps().stream().filter(dev.skyattribute.hunt.Trap::full).count();
		int full = h.fullCount();
		String of = h.maxTraps() > 0 ? t("traps.ofMax", h.traps().size(), h.maxTraps()) : String.valueOf(h.traps().size());
		b.text(full > 0 ? t("traps.someFull", of, full) : t("traps.noneFull", of));
		List<List<String>> rows = new ArrayList<>();
		for (dev.skyattribute.hunt.Trap x : h.traps()) {
			String state = x.full() ? t("traps.full") : dev.skyattribute.hunt.HuntText.trapState(x, h.now());
			rows.add(List.of(x.number > 0 ? "#" + x.number : "?", x.island.isEmpty() ? t("traps.islandUnknown") : x.island, state));
		}
		b.table(List.of(t("col.trap"), t("col.island"), t("col.state")), rows);
		StringBuilder src = new StringBuilder(t("traps.read"));
		src.append(' ').append(h.toolkitAt() > 0 ? t("traps.toolkitAgo", dev.skyattribute.hunt.HuntText.ago(h.now() - h.toolkitAt())) : t("traps.toolkitNever"));
		if (h.tabAt() > 0) src.append(", ").append(t("traps.tabAgo", dev.skyattribute.hunt.HuntText.ago(h.now() - h.tabAt())));
		b.muted(src.toString());
		if (full > known) b.muted(t("traps.huntCount", full));
		if (full > 0) b.muted(t("traps.collect"));
		if (known > 0) b.muted(t("traps.guide"));
		return b.build();
	}

	private static Reply milestones(World w) {
		World.Hunt h = w.hunt();
		Reply.Builder b = new Reply.Builder("MILESTONES");
		if (!h.known() || h.milestones().isEmpty()) return b.text(t("milestones.unknown")).muted(t("milestones.hint")).build();
		List<List<String>> rows = new ArrayList<>();
		for (dev.skyattribute.hunt.Milestones.Row r : h.milestones()) {
			if (r.max()) rows.add(List.of(r.name(), "—", t("milestones.max")));
			else rows.add(List.of(r.name(), dev.skyattribute.hunt.Milestones.roman(r.next()),
					dev.skyattribute.hunt.Milestones.progressText(r) + " (" + dev.skyattribute.hunt.HuntText.percent(r) + ")"));
		}
		b.text(t("milestones.read", dev.skyattribute.hunt.HuntText.ago(h.now() - h.milestonesAt())));
		b.table(List.of(t("col.milestone"), t("col.next"), t("col.progress")), rows);
		b.muted(t("milestones.hint"));
		return b.build();
	}

	private static Reply huntRate(World w) {
		World.Hunt h = w.hunt();
		Reply.Builder b = new Reply.Builder("HUNT_RATE");
		dev.skyattribute.hunt.HuntSession.Part p = h.session();
		if (p.count() <= 0) return b.text(t("rate.none")).muted(t("rate.hint")).build();
		String time = p.activeMillis() >= 60_000 ? dev.skyattribute.hud.HudBuilder.time(p.activeMillis() / 1000) : t("time.underMin");
		if (p.measured()) b.text(t("rate.value", p.count(), time, dev.skyattribute.hunt.HuntText.rateText(p)));
		else b.text(t("rate.measuring", p.count(), dev.skyattribute.hunt.HuntSession.MIN_COUNT, dev.skyattribute.hunt.HuntSession.MIN_ACTIVE_MILLIS / 60_000));
		if (h.islands().size() > 1 || p.measured()) {
			List<List<String>> rows = new ArrayList<>();
			for (var e : h.islands().entrySet()) rows.add(List.of(e.getKey(), String.valueOf(e.getValue().count()), dev.skyattribute.hunt.HuntText.rateText(e.getValue())));
			b.table(List.of(t("col.island"), t("col.shards"), t("col.perHour")), rows);
		}
		b.muted(t("rate.hint"));
		return b.build();
	}

	private static Reply stockInfo(World w, Nlu.Parsed p) {
		Shard s = p.shard();
		if (s == null) return needShard("STOCK_INFO");
		int c = w.stock().count(s.id()), lv = w.stock().level(s.id());
		Reply.Builder b = new Reply.Builder("STOCK_INFO");
		b.text(t("stock.have", c, s.name(), lv > 0 ? t("stock.level", lv) : t("stock.locked")));
		int need = Planner.shardsBetween(w.data(), s.rarity(), lv, 10) - c;
		if (lv < 10) b.muted(need > 0 ? t("stock.more", need) : t("stock.enough"));
		b.chips(List.of(s.id()));
		b.actions(new Action(t("btn.path"), Kind.OPEN_PATH, s.id()));
		return b.build();
	}

	private static Reply missingFor(World w, Nlu.Parsed p) {
		ShardData d = w.data();
		String stat = p.stat();
		String display = stat.equalsIgnoreCase("Hunting Fortune") ? "Hunter Fortune" : stat;
		List<Planner.StatOption> opts = Planner.statOptions(d, w.table(), stat, 10, w.stock());
		Reply.Builder b = new Reply.Builder("MISSING_FOR");
		double now = 0, max = 0, nowAll = 0, maxAll = 0;
		List<List<String>> rows = new ArrayList<>();
		for (Planner.StatOption o : opts) {
			int cur = w.stock().level(o.shard().id());
			double vNow = cur > 0 ? o.effect().valueAt(cur) : 0;
			if (o.condition().isEmpty()) {
				now += vNow;
				max += o.value();
			}
			nowAll += vNow;
			maxAll += o.value();
			if (cur >= 10) continue;
			rows.add(List.of(o.shard().name(), cur > 0 ? "Lvl " + cur : "–", "+" + num(o.value() - vNow) + o.effect().unit().suffix(),
					o.condition().isEmpty() ? t("always") : o.condition(), hours(o.hours())));
		}
		b.text(t("missing.head", display, num(nowAll), num(maxAll), opts.size(), maxAll > max ? t("missing.part", num(now), num(max)) : "."));
		if (rows.isEmpty()) return b.muted(t("missing.none")).build();
		b.table(List.of(t("col.shard"), t("col.now"), t("col.missing"), t("col.when"), t("col.effort")), rows.subList(0, Math.min(8, rows.size())));
		b.chips(opts.stream().filter(o -> w.stock().level(o.shard().id()) < 10).map(o -> o.shard().id()).distinct().limit(8).toList());
		b.change(t("change.addGoal", t("goal.max", display)), Tools.call("add_goal", "type", "STAT", "key", stat, "level", "10"));
		return b.build();
	}

	/** Suche (vom Modell über search_shards): Treffer als Chips. */
	private static Reply search(World w, String query) {
		List<Shard> hits = dev.skyattribute.data.ShardQuery.search(w.data(), query);
		Reply.Builder b = new Reply.Builder("SEARCH");
		if (hits.isEmpty()) return b.text(t("search.none", query)).build();
		b.text(hits.size() == 1 ? t("search.one", query) : t("search.many", hits.size(), query, hits.size() > 12 ? t("search.first12") : ":"));
		b.chips(hits.stream().limit(12).map(Shard::id).toList());
		return b.build();
	}

	// ------------------------------------------------------------------ Ziele

	private static String goalLabel(String display, int level) {
		return level == 10 ? t("goal.max", display) : t("goal.statLevel", display, level);
	}

	private static Reply goalStat(World w, Nlu.Parsed p) {
		ShardData d = w.data();
		int level = p.level() != null ? clampLevel(p.level()) : 10;
		String stat = p.stat();
		String display = stat.equalsIgnoreCase("Hunting Fortune") ? "Hunter Fortune" : stat;
		List<Planner.StatOption> opts = Planner.statOptions(d, w.table(), stat, level, w.stock());
		Reply.Builder b = new Reply.Builder("GOAL_STAT");
		b.text(t("goal.stat", goalLabel(display, level), opts.size()));
		List<List<String>> rows = new ArrayList<>();
		for (Planner.StatOption o : opts) {
			rows.add(List.of(o.shard().name(), "+" + num(o.value()) + o.effect().unit().suffix(), o.condition().isEmpty() ? t("always") : o.condition()));
		}
		b.table(List.of(t("col.shard"), t("col.lvN", level), t("col.when")), rows);
		b.chips(opts.stream().map(o -> o.shard().id()).distinct().toList());
		b.change(t("change.addGoal", goalLabel(display, level)), Tools.call("add_goal", "type", "STAT", "key", stat, "level", String.valueOf(level)));
		b.actions(new Action(t("btn.planner"), Kind.OPEN_PLANNER, null), new Action(t("btn.hud"), Kind.PIN_HUD, stat));
		return b.build();
	}

	private static Reply goalAttribute(World w, Nlu.Parsed p) {
		Shard s = p.shard();
		if (s == null) return needShard("GOAL_ATTRIBUTE");
		int level = p.level() != null ? clampLevel(p.level()) : 10;
		ShardData d = w.data();
		int cur = w.stock().level(s.id());
		int need = Math.max(0, Planner.shardsBetween(d, s.rarity(), cur, level) - w.stock().count(s.id()));
		Reply.Builder b = new Reply.Builder("GOAL_ATTRIBUTE");
		b.text(t("goal.attr", s.attributeName(), s.name(), level, need, s.name(), cur > 0 ? t("goal.attrNow", cur) : ""));
		if (need > 0) summarizePath(b, w, s, need);
		b.chips(List.of(s.id()));
		b.change(t("change.addGoal", t("goal.statLevel", s.attributeName(), level)),
				Tools.call("add_goal", "type", "ATTRIBUTE", "key", s.id(), "level", String.valueOf(level)));
		b.actions(new Action(t("btn.path"), Kind.OPEN_PATH, s.id()), new Action(t("btn.planner"), Kind.OPEN_PLANNER, null));
		return b.build();
	}

	private static Reply goalAmount(World w, Nlu.Parsed p) {
		Shard s = p.shard();
		if (s == null) return needShard("GOAL_AMOUNT");
		int n = Math.max(1, p.number());
		Reply.Builder b = new Reply.Builder("GOAL_AMOUNT");
		b.text(t("goal.amount", n, s.name(), w.stock().count(s.id())));
		summarizePath(b, w, s, n);
		b.chips(List.of(s.id()));
		b.change(t("change.addGoalAmount", n, s.name()), Tools.call("add_goal", "type", "AMOUNT", "key", s.id(), "amount", String.valueOf(n)));
		b.actions(new Action(t("btn.path"), Kind.OPEN_PATH, s.id()));
		return b.build();
	}

	private static Reply goalGroup(World w, Nlu.Parsed p) {
		Goal g = Goal.group(p.group(), p.level() != null ? clampLevel(p.level()) : 10);
		List<Shard> shards = g.shards(w.data());
		Reply.Builder b = new Reply.Builder("GOAL_GROUP");
		b.text(t("goal.group", g.label(w.data()), shards.size()));
		b.change(t("change.addGoal", g.label(w.data())), Tools.call("add_goal", "type", "GROUP", "key", p.group(), "level", String.valueOf(g.level)));
		b.actions(new Action(t("btn.planner"), Kind.OPEN_PLANNER, null));
		return b.build();
	}

	/** Kurzfassung eines Weges in die Antwort. */
	private static void summarizePath(Reply.Builder b, World w, Shard s, int amount) {
		Plan plan = Tools.fusionPath(w, s, amount);
		if (!plan.reachable()) {
			b.muted(t("path.unreachable", String.join(", ", plan.unreachable.get(0).reasons)));
			return;
		}
		b.muted(t("path.summary", plan.totalCollect, plan.totalFusions, hours(plan.hours)));
		List<List<String>> rows = new ArrayList<>();
		for (Plan.Collect c : plan.collect) {
			rows.add(List.of(c.amount() + " × " + c.shard().name(), c.region(), c.kind()));
			if (rows.size() >= 5) break;
		}
		b.table(List.of(t("col.collect"), t("col.where"), t("col.how")), rows);
	}

	// ------------------------------------------------------------------ Fragen

	/**
	 * "How do I get X?" (5.12.2026, the owner: smarter - never assume buying, always say what you can do, show the fusion). In this order:
	 * where you stand (count, level, what the next level and level 10 still need - or that you can syphon now), what your stock already
	 * fuses into X, where to catch it, the fusions that make it (the ones your stock allows first, then the cheapest your playstyle
	 * reaches) and the cheapest way to what the next level needs. Never the Bazaar or the Auction House. No time: the rates in the data
	 * have no clear unit (docs/DATA.md).
	 */
	private static Reply howGet(World w, Nlu.Parsed p) {
		Shard s = p.shard();
		if (s == null) return needShard("HOW_GET");
		ShardData d = w.data();
		int have = Math.max(0, w.stock().count(s.id())), lv = Math.max(0, Math.min(10, w.stock().level(s.id())));
		int toNext = lv < 10 ? Math.max(0, Planner.shardsBetween(d, s.rarity(), lv, lv + 1) - have) : 0;
		int toMax = Math.max(0, Planner.shardsBetween(d, s.rarity(), lv, 10) - have);
		Reply.Builder b = new Reply.Builder("HOW_GET");
		// 1. where you stand
		if (!s.syphonable()) b.text(t("how.plain", s.name(), have));
		else if (lv >= 10) b.text(t("how.maxed", s.name()));
		else if (have == 0 && lv == 0) b.text(t("how.new", s.name(), toMax));
		else if (toNext == 0) {
			b.text(t("how.ready", s.name(), have, lv + 1));
			if (toMax > 0) b.muted(t("stock.more", toMax));
		} else b.text(t("how.status", s.name(), have, lv, lv + 1, toNext, toMax));
		// 2. the fusions that make it: what your stock allows now, then the cheapest
		List<Recipe> recipes = recipes(w, s, 4);
		if (!recipes.isEmpty() && recipes.get(0).now() > 0) {
			Recipe r = recipes.get(0);
			String uses = r.a() == r.b() ? r.now() * (r.a().fuseAmount() + r.b().fuseAmount()) + " " + r.a().name()
					: r.now() * r.a().fuseAmount() + " " + r.a().name() + " + " + r.now() * r.b().fuseAmount() + " " + r.b().name();
			b.muted(t("how.now", r.now() * r.gives() + " × " + s.name(), uses));
		}
		// 3. catching it
		boolean direct = s.sources().stream().anyMatch(x -> x.kind() != Source.Kind.FUSION);
		if (direct) {
			b.text(t("how.catch"));
			sources(b, s, 4);
		}
		if (recipes.isEmpty()) {
			if (!direct) b.muted(t("where.fusionOnly", s.name()));
			else b.muted(t("how.noRecipe", s.name()));
		} else {
			b.text(t("how.recipes", s.name()));
			List<List<String>> rows = new ArrayList<>();
			for (Recipe r : recipes) {
				String in = r.a() == r.b() ? 2 * r.a().fuseAmount() + " " + r.a().name()
						: r.a().fuseAmount() + " " + r.a().name() + " + " + r.b().fuseAmount() + " " + r.b().name();
				rows.add(List.of(in, r.gives() + " ×", r.now() > 0 ? r.now() + "×" : "–"));
			}
			b.table(List.of(t("col.recipe"), t("col.gives"), t("col.now")), rows);
		}
		// 4. the cheapest way to what the next level needs (or the number asked for)
		if (p.number() != null) path(b, w, s, Math.max(1, p.number()));
		else if (!s.syphonable()) path(b, w, s, 1);
		else if (lv < 10 && toNext > 0) path(b, w, s, toNext); // maxed, or enough for the next level: no path
		b.muted(t("how.ironman"));
		b.chips(List.of(s.id()));
		if (s.syphonable() && lv < 10) b.actions(new Action(t("btn.path"), Kind.OPEN_PATH, s.id()), new Action(t("btn.addGoal"), Kind.ASK, t("ask.to10", Nlu.normalize(s.name()))));
		else b.actions(new Action(t("btn.path"), Kind.OPEN_PATH, s.id()));
		return b.build();
	}

	/** A fusion that makes the shard: the two inputs, how many one fusion gives, how many fusions your stock allows now. */
	record Recipe(Shard a, Shard b, int gives, int now) {
	}

	/**
	 * The fusions that make {@code s}, at most {@code max}: first those your stock allows now (the most made first), then the cheapest
	 * your playstyle reaches (the calculator's order). The same pair of inputs once.
	 */
	static List<Recipe> recipes(World w, Shard s, int max) {
		ShardData d = w.data();
		List<Recipe> now = new ArrayList<>();
		java.util.Set<Long> seen = new java.util.HashSet<>();
		for (dev.skyattribute.data.Recipes.Recipe r : d.recipes().producing(s.index())) {
			if (r.a() == s.index() || r.b() == s.index()) continue;
			Shard a = d.get(Math.min(r.a(), r.b())), c = d.get(Math.max(r.a(), r.b()));
			int k = fusionsNow(w.stock(), a, c);
			if (k > 0 && seen.add(((long) a.index() << 32) | ((long) c.index() << 12) | r.amount())) now.add(new Recipe(a, c, r.amount(), k));
		}
		now.sort(java.util.Comparator.comparingInt((Recipe r) -> -r.now() * r.gives()).thenComparingInt(r -> r.a().index()).thenComparingInt(r -> r.b().index()));
		List<Recipe> out = new ArrayList<>(now.subList(0, Math.min(max, now.size())));
		for (FusionCalculator.Option o : new FusionCalculator(w.table()).options(s, max + out.size() + 1)) {
			if (out.size() >= max) break;
			if (o.direct() || !seen.add(((long) o.a() << 32) | ((long) o.b() << 12) | o.amount())) continue;
			out.add(new Recipe(d.get(o.a()), d.get(o.b()), o.amount(), 0));
		}
		return out;
	}

	/** How many times the stock fuses {@code a} and {@code b} now (each fusion takes each one's fuse amount; the same shard twice). */
	static int fusionsNow(dev.skyattribute.fusion.Stock st, Shard a, Shard b) {
		int fa = Math.max(1, a.fuseAmount()), fb = Math.max(1, b.fuseAmount());
		if (a == b) return Math.max(0, st.count(a.id())) / (fa + fb);
		return Math.min(Math.max(0, st.count(a.id())) / fa, Math.max(0, st.count(b.id())) / fb);
	}

	/** The cheapest way to {@code n} of the shard: in one line, then the fusions and what to catch where and how (at most four each). */
	private static void path(Reply.Builder b, World w, Shard s, int n) {
		Plan plan = Tools.fusionPath(w, s, n);
		if (!plan.reachable()) {
			b.muted(t("how.unreachable", s.name()));
			b.muted(t("how.missing", String.join(", ", plan.unreachable.get(0).reasons)));
			return;
		}
		if (plan.root.method == Plan.Method.STOCK) {
			b.muted(t("how.pathStock", n, s.name()));
			return;
		}
		if (plan.root.method == Plan.Method.DIRECT) {
			b.muted(t("how.pathDirect", n, s.name()));
			return;
		}
		b.text(t("how.pathFusion", n, s.name(), plan.totalCollect, plan.totalFusions));
		List<List<String>> steps = new ArrayList<>();
		for (Plan.Step st : plan.steps) {
			steps.add(List.of(st.toString()));
			if (steps.size() >= 4) break;
		}
		b.table(List.of(t("col.fusions")), steps);
		List<List<String>> col = new ArrayList<>();
		for (Plan.Collect c : plan.collect) {
			col.add(List.of(c.amount() + " × " + c.shard().name(), c.region(), c.kind() + (c.place() != null ? " · " + c.place() : "")));
			if (col.size() >= 4) break;
		}
		b.table(List.of(t("col.collect"), t("col.where"), t("col.how")), col);
	}

	private static void sources(Reply.Builder b, Shard s) {
		sources(b, s, Integer.MAX_VALUE);
	}

	/** Where and how to catch it, at most {@code max} rows (5.12.2026: four in "how do I get", the fusions come after them). */
	private static void sources(Reply.Builder b, Shard s, int max) {
		List<List<String>> rows = new ArrayList<>();
		for (Source src : s.sources()) {
			if (src.kind() == Source.Kind.FUSION) continue;
			if (rows.size() >= max) break;
			String where = (src.island() == null ? "?" : src.island() + (src.islandVerified() ? "" : "?"))
					+ (src.location() != null ? ", " + src.location() : "");
			String how = src.kind().label + (src.tool() != null ? " (" + src.tool() + ")" : "") + (src.mob() != null && !src.mob().equals(s.name()) ? " " + src.mob() : "")
					+ (src.npc() != null ? " " + src.npc() : "") + (src.condition() != null ? " – " + src.condition() : "");
			rows.add(List.of(where, how));
		}
		if (rows.isEmpty()) b.muted(t("src.onlyFusion"));
		b.table(List.of(t("col.where"), t("col.how")), rows);
	}

	private static Reply where(Nlu.Parsed p) {
		Shard s = p.shard();
		if (s == null) return needShard("WHERE");
		boolean direct = s.sources().stream().anyMatch(x -> x.kind() != Source.Kind.FUSION);
		Reply.Builder b = new Reply.Builder("WHERE");
		if (!direct) {
			b.text(t("where.fusionOnly", s.name()));
		} else {
			b.text(t("where.title", s.name()));
			sources(b, s);
			if (s.fusionObtainable()) b.muted(t("where.alsoFused"));
		}
		b.chips(List.of(s.id()));
		b.actions(new Action(t("btn.path"), Kind.OPEN_PATH, s.id()));
		return b.build();
	}

	private static Reply statGivers(World w, Nlu.Parsed p) {
		String stat = p.stat();
		int level = p.level() != null ? clampLevel(p.level()) : 10;
		List<Planner.StatOption> opts = Planner.statOptions(w.data(), w.table(), stat, level, w.stock());
		String display = stat.equalsIgnoreCase("Hunting Fortune") ? "Hunter Fortune" : stat;
		Reply.Builder b = new Reply.Builder("STAT_GIVERS").text(t("givers.title", opts.size(), display));
		List<List<String>> rows = new ArrayList<>();
		for (Planner.StatOption o : opts) {
			rows.add(List.of(o.shard().name(), "+" + num(o.value()) + o.effect().unit().suffix(), o.condition().isEmpty() ? t("always") : o.condition()));
		}
		b.table(List.of(t("col.shard"), t("col.levelN", level), t("col.when")), rows);
		b.chips(opts.stream().map(o -> o.shard().id()).distinct().toList());
		b.actions(new Action(t("btn.addMax", display), Kind.ASK, "max " + display.toLowerCase(Locale.ROOT)));
		return b.build();
	}

	private static Reply combine(World w, Nlu.Parsed p) {
		if (p.shards().size() < 2) return needShard("COMBINE");
		Shard a = p.shards().get(0), c = p.shards().get(1);
		List<FusionCalculator.Outcome> out = FusionCalculator.combine(w.data(), a, c);
		Reply.Builder b = new Reply.Builder("COMBINE");
		if (out.isEmpty()) b.text(t("combine.none", a.name(), c.name()));
		else {
			b.text(t("combine.title", a.name(), a.fuseAmount(), c.name(), c.fuseAmount()));
			List<List<String>> rows = new ArrayList<>();
			for (FusionCalculator.Outcome o : out) rows.add(List.of(o.amount() + " × " + o.result().name(), o.result().rarity().label()));
			b.table(List.of(t("col.result"), t("col.rarity")), rows);
			b.chips(out.stream().map(o -> o.result().id()).toList());
		}
		return b.build();
	}

	private static Reply whatIs(Nlu.Parsed p) {
		Shard s = p.shard();
		if (s == null) return needShard("WHAT_IS");
		Reply.Builder b = new Reply.Builder("WHAT_IS");
		b.text(t("whatis.head", s.name(), s.id(), s.rarity().label(), s.category().label()));
		b.text(s.attributeName() + ": " + s.effectText());
		if (!s.families().isEmpty()) b.muted(t("whatis.families", String.join(", ", s.families()), s.skill() != null ? " · Skill: " + s.skill() : ""));
		b.chips(List.of(s.id()));
		b.actions(new Action(t("btn.openShard"), Kind.OPEN_SHARD, s.id()),
				new Action(t("btn.howGet"), Kind.ASK, t("ask.howGet", s.name().toLowerCase(Locale.ROOT))));
		return b.build();
	}

	private static Reply now(World w) {
		PlanResult r = Tools.planResult(w);
		Reply.Builder b = new Reply.Builder("NOW");
		List<PlanResult.NextStep> now = r.nextSteps.stream()
				.filter(s -> s.kind() == PlanResult.StepKind.SYPHON || s.kind() == PlanResult.StepKind.FUSE).toList();
		if (r.empty()) return b.text(t("plan.noGoals")).build();
		if (now.isEmpty()) {
			b.text(t("now.nothing"));
			r.nextSteps.stream().filter(s -> s.kind() == PlanResult.StepKind.GATHER).findFirst()
					.ifPresent(s -> b.muted(t("now.next", StepTexts.title(s), StepTexts.detail(s))));
		} else {
			b.text(t("now.title"));
			List<List<String>> rows = new ArrayList<>();
			for (PlanResult.NextStep s : now) rows.add(List.of(StepTexts.title(s)));
			b.table(List.of(t("col.now")), rows);
		}
		b.actions(new Action(t("btn.planner"), Kind.OPEN_PLANNER, null));
		return b.build();
	}

	private static Reply next(World w) {
		PlanResult r = Tools.planResult(w);
		Reply.Builder b = new Reply.Builder("NEXT");
		if (r.empty()) return b.text(t("plan.noGoals")).build();
		if (r.nextSteps.isEmpty()) return b.text(t("next.done")).build();
		b.text(t("next.title"));
		List<List<String>> rows = new ArrayList<>();
		int i = 1;
		for (PlanResult.NextStep s : r.nextSteps) {
			rows.add(List.of(i++ + ". " + StepTexts.title(s), StepTexts.detail(s)));
			if (rows.size() >= 4) break;
		}
		b.table(List.of(t("col.step"), t("col.detail")), rows);
		b.progress(t("progress.plan"), r.totalProgress);
		b.actions(new Action(t("btn.planner"), Kind.OPEN_PLANNER, null));
		return b.build();
	}

	private static Reply duration(World w) {
		PlanResult r = Tools.planResult(w);
		Reply.Builder b = new Reply.Builder("DURATION");
		if (r.empty()) return b.text(t("plan.noGoalsShort")).build();
		b.text(t("duration", hours(r.hours), r.plan.totalCollect, r.plan.totalFusions));
		b.progress(t("progress.plan"), r.totalProgress);
		return b.build();
	}

	private static Reply why(World w, Nlu.Parsed p) {
		Shard s = p.shard();
		if (s == null) return needShard("WHY");
		Reply.Builder b = new Reply.Builder("WHY");
		if (w.table().reachable(s.index())) {
			b.text(t("why.ok", s.name()));
		} else {
			@SuppressWarnings("unchecked")
			List<String> reasons = (List<String>) Tools.query(Tools.call("why_unreachable", "shard", s.id()), w);
			b.text(t("why.not", s.name(), String.join(", ", reasons)));
			b.muted(t("why.hint"));
		}
		b.chips(List.of(s.id()));
		return b.build();
	}

	// ------------------------------------------------------------------ Eintragen

	private static Reply setStock(World w, Nlu.Parsed p) {
		Shard s = p.shard();
		if (s == null) return needShard("SET_STOCK");
		int n = Math.max(0, p.number());
		return new Reply.Builder("SET_STOCK").text(t("set.stock", n, s.name(), w.stock().count(s.id()))).chips(List.of(s.id()))
				.change(t("change.setTo", s.name(), n), Tools.call("set_stock", "shard", s.id(), "count", String.valueOf(n))).build();
	}

	private static Reply setLevel(World w, Nlu.Parsed p) {
		Shard s = p.shard();
		if (s == null) return needShard("SET_LEVEL");
		int lvl = Math.max(0, Math.min(10, p.level()));
		return new Reply.Builder("SET_LEVEL").text(t("set.level", s.attributeName(), s.name(), lvl, w.stock().level(s.id())))
				.chips(List.of(s.id())).change(t("change.setLevel", s.attributeName(), lvl), Tools.call("set_level", "shard", s.id(), "level", String.valueOf(lvl)))
				.build();
	}

	private static Reply setSwitch(World w, String name, Integer value, String label) {
		if (value == null) return new Reply.Builder("SET_SWITCH").notUnderstood().text(t("switch.which", label.toLowerCase(Locale.ROOT))).build();
		int now = name.equals("hunter_fortune") ? w.profile().hunterFortune : w.profile().huntingLevel;
		return new Reply.Builder("SET_SWITCH").text(t("switch.set", label, value, now, w.profile().name))
				.muted(name.equals("hunter_fortune") ? t("switch.hfNote") : t("switch.hlNote"))
				.change(t("change.setTo", label, value), Tools.call("set_switch", "name", name, "value", String.valueOf(value))).build();
	}

	private static Reply playstyle(World w, Nlu.Parsed p) {
		boolean on = p.enable();
		if (p.activity() != null) {
			Source.Activity a = p.activity();
			return new Reply.Builder("PLAYSTYLE").text(on ? t("play.use", a.label) : t("play.stop", a.label)).muted(t("play.recalc"))
					.change(on ? t("change.include", a.label) : t("change.exclude", a.label),
							Tools.call("set_playstyle", "what", "activity:" + a.name(), "enabled", String.valueOf(on))).build();
		}
		if (p.island() != null) {
			return new Reply.Builder("PLAYSTYLE").text(on ? t("play.use", p.island()) : t("play.stop", p.island()))
					.change(on ? t("change.include", p.island()) : t("change.exclude", p.island()),
							Tools.call("set_playstyle", "what", "island:" + p.island(), "enabled", String.valueOf(on))).build();
		}
		return friendly();
	}

	// ------------------------------------------------------------------ Verwalten

	private static Reply manageGoal(World w, Nlu.Parsed p) {
		ShardData d = w.data();
		PlanProfile prof = w.profile();
		List<Goal> hits = new ArrayList<>();
		for (Goal g : prof.goals) {
			boolean match = switch (g.type) {
				case ATTRIBUTE, AMOUNT -> p.shard() != null && g.key.equals(p.shard().id());
				case STAT -> p.stat() != null && g.key.equalsIgnoreCase(p.stat());
				case GROUP -> p.group() != null && g.key.equalsIgnoreCase(p.group());
			};
			if (match) hits.add(g);
		}
		Reply.Builder b = new Reply.Builder(p.intent().name());
		if (hits.isEmpty()) return b.notUnderstood().text(t("goal.notFound", prof.name)).build();
		Goal g = hits.get(0);
		return switch (p.intent()) {
			case DELETE_GOAL -> b.text(t("goal.delete", g.label(d))).change(t("change.delete", g.label(d)), Tools.call("delete_goal", "goal", g.id)).build();
			case RESUME_GOAL -> b.text(t("goal.resume", g.label(d))).change(t("change.resume", g.label(d)),
					Tools.call("pause_goal", "goal", g.id, "paused", "false")).build();
			default -> b.text(t("goal.pause", g.label(d))).change(t("change.pause", g.label(d)), Tools.call("pause_goal", "goal", g.id, "paused", "true"))
					.build();
		};
	}

	private static Reply profile(World w, Nlu.Parsed p) {
		String name = p.name();
		Reply.Builder b = new Reply.Builder(p.intent().name());
		if (name == null || name.isBlank()) return b.notUnderstood().text(t("prof.name")).build();
		return switch (p.intent()) {
			case PROFILE_CREATE -> b.text(t("prof.create", name)).change(t("change.createProfile", name), Tools.call("profile_create", "name", name)).build();
			case PROFILE_RENAME -> b.text(t("prof.rename", w.profile().name, name)).change(t("change.rename", name), Tools.call("profile_rename", "name", name))
					.build();
			default -> {
				String found = w.profileNames().stream().filter(n -> n.equalsIgnoreCase(name)).findFirst()
						.orElse(w.profileNames().stream().filter(n -> Fuzzy.similarity(n.toLowerCase(Locale.ROOT), name.toLowerCase(Locale.ROOT)) >= 0.75).findFirst()
								.orElse(null));
				if (found == null) yield b.notUnderstood().text(t("prof.none", name, String.join(", ", w.profileNames()))).build();
				yield b.text(t("prof.switch", found)).change(t("change.switchProfile", found), Tools.call("profile_switch", "name", found)).build();
			}
		};
	}

	// ------------------------------------------------------------------ Hilfen

	private static int clampLevel(int l) {
		return Math.max(1, Math.min(10, l));
	}

	static String num(double v) {
		return Math.abs(v - Math.rint(v)) < 1e-9 ? String.valueOf((long) Math.rint(v)) : String.format(Locale.ROOT, "%.2f", v).replaceAll("0+$", "");
	}

	static String hours(double h) {
		if (h < 1.0 / 60) return t("time.underMin");
		if (h < 1) return Math.round(h * 60) + " min";
		return String.format(Locale.ROOT, "%.1f h", h);
	}

	/** Vorlagen für Schnell-Vorschläge (Seite ohne eigenen Bezug). */
	public static List<String> starterSuggestions(ShardData d) {
		List<String> out = new ArrayList<>();
		for (Templates.Template tt : Templates.starters(d)) out.add(tt.name().toLowerCase(Locale.ROOT));
		return out;
	}
}
