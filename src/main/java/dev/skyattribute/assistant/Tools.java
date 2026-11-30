package dev.skyattribute.assistant;

import dev.skyattribute.data.Shard;
import dev.skyattribute.data.ShardData;
import dev.skyattribute.data.ShardQuery;
import dev.skyattribute.data.Source;
import dev.skyattribute.fusion.FusionCalculator;
import dev.skyattribute.fusion.Plan;
import dev.skyattribute.planner.Goal;
import dev.skyattribute.planner.PlanResult;
import dev.skyattribute.planner.Planner;

import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Die Werkzeuge des Assistenten: Name, Parameter, Beschreibung. Abfragen laufen sofort; Werkzeuge mit {@code changes}
 * ändern Plan, Bestand oder Einstellungen und laufen nur nach "Apply". Dieselbe Liste kann später eine echte KI benutzen.
 */
public final class Tools {
	/** Ein Parameter: Name, Typ, Beschreibung, Pflicht. */
	public record Param(String name, String type, String description, boolean required) {}

	public record Tool(String name, String description, List<Param> params, boolean changes) {}

	private static Param p(String name, String type, String desc) {
		return new Param(name, type, desc, true);
	}

	private static Param opt(String name, String type, String desc) {
		return new Param(name, type, desc, false);
	}

	public static final List<Tool> ALL = List.of(
			// Abfragen. Zeilen so kurz wie die Trefferquote es erlaubt: die Liste steht in jeder Anfrage an das Modell (Token kosten Zeit, beim
			// Anbieter Geld und zählen gegen die Token je Minute). Wann welches Werkzeug dran ist, steht in den Regeln der Anleitung
			// (ModelAssistant.SYSTEM); hier Name, Angaben und ein paar Wörter dazu. Mit weniger fiel die Quote (X9/X10 im Vergleich: 1 bis 2 Sätze weniger).
			// Messung (docs/ASSISTANT.md, "Anleitung kürzen"): ohne die Stat-Beispiele ("e.g. Hunter Fortune, Magic Find") fiel qwen3.5:4b um 3 Sätze.
			new Tool("search_shards", "find shards by name, attribute, stat, family or ID", List.of(p("query", "string", "")), false),
			new Tool("shard_info", "what a shard is: rarity, category, attribute, effect", List.of(p("shard", "string", "")), false),
			new Tool("shard_sources", "where to find or catch a shard", List.of(p("shard", "string", "")), false),
			new Tool("fusion_path", "how to get or make a shard (cheapest way, collect and fuse)", List.of(p("shard", "string", ""), opt("amount", "int", "")), false),
			new Tool("stat_givers", "which shards give a stat (e.g. Hunter Fortune, Magic Find, Strength), best first",
					List.of(p("stat", "string", ""), opt("level", "int", "")), false),
			new Tool("stat_missing", "what is still missing for a stat (e.g. Hunter Fortune), per shard", List.of(p("stat", "string", "")), false),
			new Tool("combine", "what the Fusion Machine makes from two shards", List.of(p("a", "string", ""), p("b", "string", "")), false),
			new Tool("plan_compute", "my plan: next steps, what I can do now, how long", List.of(opt("focus", "next|now|duration", "")), false),
			new Tool("why_unreachable", "why a shard cannot be reached with my playstyle", List.of(p("shard", "string", "")), false),
			new Tool("activity_plan", "best attributes for an activity: \"I want to do X\", \"X build\", \"what do I need for X\" (boss only for SLAYER)",
					List.of(p("activity", "SLAYER|MINING|FARMING|FORAGING|FISHING|HUNTING|COMBAT|DUNGEONS|MAGIC_FIND", ""),
							opt("boss", "zombie|spider|wolf|enderman|blaze|vampire", "")), false),
			new Tool("profile_info", "what the mod has read about my profile: levels, slayer, Hunter Fortune",
					List.of(opt("what", "profile|skyblock|hunting|skills|slayer|hunter_fortune|<skill name>", "")), false),
			new Tool("stock_info", "how many of a shard I have and its level", List.of(p("shard", "string", "")), false),
			new Tool("help", "what the assistant can do", List.of(), false),
			// Änderungen (nur nach Apply)
			new Tool("add_goal", "add a goal to the plan; key = shard (ATTRIBUTE, AMOUNT), stat such as Hunter Fortune or Magic Find (STAT), skill:<Skill> or rarity:<RARITY> (GROUP)",
					List.of(p("type", "ATTRIBUTE|STAT|AMOUNT|GROUP", ""), p("key", "string", ""), opt("level", "int", ""), opt("amount", "int", "")), true),
			new Tool("set_stock", "record how many of a shard I have", List.of(p("shard", "string", ""), p("count", "int", "")), true),
			new Tool("set_level", "record the attribute level of a shard", List.of(p("shard", "string", ""), p("level", "int", "")), true),
			new Tool("set_switch", "set my Hunter Fortune or Hunting level", List.of(p("name", "hunter_fortune|hunting_level", ""), p("value", "int", "")), true),
			new Tool("set_playstyle", "turn an activity or island on or off as a source (\"no dungeons\" = false)",
					List.of(p("what", "dungeons|kuudra|slayer|diana|rift|fishing or an island name", ""), p("enabled", "bool", "")), true),
			new Tool("pause_goal", "pause (default) or resume a goal", List.of(p("goal", "string", ""), opt("paused", "bool", "")), true),
			new Tool("delete_goal", "delete a goal", List.of(p("goal", "string", "")), true),
			new Tool("profile_create", "create a plan profile and switch to it", List.of(p("name", "string", "")), true),
			new Tool("profile_switch", "switch to a plan profile", List.of(p("name", "string", "")), true),
			new Tool("profile_rename", "rename the active plan profile", List.of(p("name", "string", "")), true));

	private Tools() {}

	/** Shard über ID oder Namen (Werkzeuge nehmen beides). */
	static Shard shard(ShardData d, String idOrName) {
		if (idOrName == null) return null;
		Shard s = d.byId(idOrName.trim().toUpperCase(Locale.ROOT));
		return s != null ? s : d.byName(idOrName.trim());
	}

	public static Tool find(String name) {
		for (Tool t : ALL) if (t.name.equals(name)) return t;
		return null;
	}

	public static Reply.ToolCall call(String tool, String... kv) {
		Map<String, String> m = new java.util.LinkedHashMap<>();
		for (int i = 0; i + 1 < kv.length; i += 2) m.put(kv[i], kv[i + 1]);
		return new Reply.ToolCall(tool, m);
	}

	// ------------------------------------------------------------------ Abfragen (Ergebnis-Objekte)

	public static Object query(Reply.ToolCall c, World w) {
		ShardData d = w.data();
		Map<String, String> a = c.args();
		return switch (c.tool()) {
			case "search_shards" -> ShardQuery.search(d, a.get("query"));
			case "shard_info" -> shard(d, a.get("shard"));
			case "shard_sources" -> shard(d, a.get("shard")).sources();
			case "fusion_path" -> new FusionCalculator(w.table()).speed((s, src) -> Planner.speedFactor(d, w.profile(), w.stock(), s, src))
					.plan(shard(d, a.get("shard")), intArg(a, "amount", 1), w.stock(), w.profile().pins(d));
			case "stat_givers", "stat_missing" -> Planner.statOptions(d, w.table(), a.get("stat"), intArg(a, "level", 10), w.stock());
			case "help" -> List.of();
			case "combine" -> FusionCalculator.combine(d, shard(d, a.get("a")), shard(d, a.get("b")));
			case "plan_compute" -> Planner.compute(d, w.table(), w.profile(), w.stock());
			case "why_unreachable" -> new FusionCalculator(w.table()).reasons(shard(d, a.get("shard")));
			case "activity_plan" -> Playbook.picks(d, w.table(), w.stock(), Playbook.Pursuit.valueOf(a.get("activity")),
					a.get("boss") == null ? null : Playbook.boss(a.get("boss")));
			case "profile_info" -> w.game();
			case "stock_info" -> new int[] {w.stock().count(a.get("shard")), w.stock().level(a.get("shard"))};
			default -> throw new IllegalArgumentException("not a query tool: " + c.tool());
		};
	}

	@SuppressWarnings("unchecked")
	public static PlanResult planResult(World w) {
		return (PlanResult) query(call("plan_compute"), w);
	}

	@SuppressWarnings("unchecked")
	public static Plan fusionPath(World w, Shard s, int amount) {
		return (Plan) query(call("fusion_path", "shard", s.id(), "amount", String.valueOf(amount)), w);
	}

	// ------------------------------------------------------------------ Änderungen

	/** Führt eine Änderung aus (nach "Apply"). Wirft bei falschen Angaben, ändert dann nichts mehr danach. */
	public static void apply(Reply.ToolCall c, World w) {
		ShardData d = w.data();
		Map<String, String> a = c.args();
		switch (c.tool()) {
			case "add_goal" -> {
				Goal.Type type = Goal.Type.valueOf(a.get("type"));
				Goal g = switch (type) {
					case ATTRIBUTE -> Goal.attribute(requireShard(d, a.get("key")).id(), intArg(a, "level", 10));
					case STAT -> Goal.stat(a.get("key"), intArg(a, "level", 10));
					case AMOUNT -> Goal.amount(requireShard(d, a.get("key")).id(), intArg(a, "amount", 1));
					case GROUP -> Goal.group(a.get("key"), intArg(a, "level", 10));
				};
				w.addGoal(g);
			}
			case "set_stock" -> w.stock().setCount(requireShard(d, a.get("shard")).id(), Math.max(0, intArg(a, "count", 0)));
			case "set_level" -> w.stock().setLevel(requireShard(d, a.get("shard")).id(), Math.max(0, Math.min(10, intArg(a, "level", 0))));
			case "set_switch" -> {
				int v = Math.max(0, intArg(a, "value", 0));
				switch (a.get("name")) {
					case "hunter_fortune" -> w.setHunterFortune(v);
					case "hunting_level" -> w.setHuntingLevel(v);
					default -> throw new IllegalArgumentException("unknown switch " + a.get("name"));
				}
			}
			case "set_playstyle" -> {
				String what = a.get("what");
				boolean on = Boolean.parseBoolean(a.get("enabled"));
				if (what.startsWith("activity:")) w.setActivity(Source.Activity.valueOf(what.substring(9).toUpperCase(Locale.ROOT)), on);
				else if (what.startsWith("island:")) w.setIsland(what.substring(7), on);
				else throw new IllegalArgumentException("unknown playstyle target " + what);
			}
			case "pause_goal" -> w.pauseGoal(a.get("goal"), Boolean.parseBoolean(a.get("paused")));
			case "delete_goal" -> w.deleteGoal(a.get("goal"));
			case "profile_create" -> w.createProfile(a.get("name"));
			case "profile_switch" -> w.switchProfile(a.get("name"));
			case "profile_rename" -> w.renameProfile(a.get("name"));
			default -> throw new IllegalArgumentException("not a change tool: " + c.tool());
		}
	}

	/** Eine ganze Änderung anwenden; gibt die Momentaufnahme für "Undo" zurück. */
	public static Object apply(Reply.Changeset cs, World w) {
		Object snap = w.snapshot();
		try {
			for (Reply.ToolCall c : cs.calls()) apply(c, w);
		} catch (RuntimeException e) {
			w.restore(snap); // halb angewandt -> alles zurück
			throw e;
		}
		return snap;
	}

	private static Shard requireShard(ShardData d, String id) {
		Shard s = id == null ? null : d.byId(id);
		if (s == null) throw new IllegalArgumentException("unknown shard " + id);
		return s;
	}

	static int intArg(Map<String, String> a, String k, int def) {
		String v = a.get(k);
		if (v == null) return def;
		try {
			return Integer.parseInt(v.trim());
		} catch (NumberFormatException e) {
			return def;
		}
	}
}
