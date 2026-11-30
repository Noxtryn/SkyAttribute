package dev.skyattribute.planner;

import dev.skyattribute.data.Effect;
import dev.skyattribute.data.Rarity;
import dev.skyattribute.data.Shard;
import dev.skyattribute.data.ShardData;
import dev.skyattribute.data.StatAlias;
import dev.skyattribute.fusion.CostTable;
import dev.skyattribute.fusion.FusionCalculator;
import dev.skyattribute.fusion.Plan;
import dev.skyattribute.fusion.Stock;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * Der Ziel-Planer: macht aus den Zielen eines Profils einen vollständigen Plan (ohne Bazaar). Ohne Minecraft, deterministisch.
 * Schritte: Bedarf je Attribut zusammenführen (höchstes Level zählt, nichts doppelt) -> Bestand und Level abziehen ->
 * ein gemeinsamer Weg über den Fusion-Rechner (geteilter Bestand, geteilte Reste) -> Syphon-Liste, Fortschritt,
 * Stat-Summen, Next steps. Diese Funktionen kann später auch der Assistent aufrufen.
 */
public final class Planner {
	private Planner() {}

	/** Stat der Verstärker (Hunter Fortune). */
	public static final String HUNT_STAT = "Hunting Fortune";
	private static final Pattern RARITY_WORD = Pattern.compile("\\b(COMMON|UNCOMMON|RARE|EPIC|LEGENDARY)\\b");

	// ------------------------------------------------------------------ Bedarf

	/** Bedarf je Shard-Index: höchstes Level, größte Stückzahl, beteiligte Ziele. */
	static final class Need {
		final Shard shard;
		int level;
		int amount;
		final List<String> goals = new ArrayList<>();

		Need(Shard shard) {
			this.shard = shard;
		}
	}

	static Map<Integer, Need> merge(ShardData d, List<Goal> goals) {
		Map<Integer, Need> out = new LinkedHashMap<>();
		for (Goal g : goals) {
			if (g.paused) continue;
			for (Shard s : g.shards(d)) {
				Need n = out.computeIfAbsent(s.index(), k -> new Need(s));
				if (g.type == Goal.Type.AMOUNT) n.amount = Math.max(n.amount, g.amount);
				else n.level = Math.max(n.level, g.level);
				if (!n.goals.contains(g.id)) n.goals.add(g.id);
			}
		}
		return out;
	}

	/** Shards, die für Level {@code from} -> {@code to} noch zu syphonen sind. */
	public static int shardsBetween(ShardData d, Rarity r, int from, int to) {
		return Math.max(0, d.shardsForLevel(r, to) - d.shardsForLevel(r, from));
	}

	// ------------------------------------------------------------------ Rechnung

	public static PlanResult compute(ShardData d, CostTable table, PlanProfile p, Stock stock) {
		long t0 = System.nanoTime();
		Map<Integer, Need> needs = merge(d, p.goals);
		List<PlanResult.Requirement> reqs = new ArrayList<>();
		List<FusionCalculator.Target> targets = new ArrayList<>();
		for (Need n : needs.values()) {
			Shard s = n.shard;
			int cur = stock.level(s.id());
			int levelShards = n.level > cur ? shardsBetween(d, s.rarity(), cur, n.level) : 0;
			int total = levelShards + n.amount;
			int have = stock.count(s.id());
			reqs.add(new PlanResult.Requirement(s, cur, Math.max(cur, n.level), n.amount, have, Math.max(0, total - have), List.copyOf(n.goals)));
			if (total > 0) targets.add(new FusionCalculator.Target(s, total));
		}
		FusionCalculator calc = new FusionCalculator(table)
				.reptileChance(pureReptileChance(d, stock))
				.speed((s, src) -> speedFactor(d, p, stock, s, src));
		Plan plan = calc.plan(targets, stock, p.pins(d));

		// Syphon, das jetzt geht
		List<PlanResult.Syphon> syphon = new ArrayList<>();
		List<String> warnings = new ArrayList<>();
		for (Need n : needs.values()) {
			Shard s = n.shard;
			int cur = stock.level(s.id()), have = stock.count(s.id());
			if (n.level > cur) {
				int to = cur;
				while (to < n.level && shardsBetween(d, s.rarity(), cur, to + 1) <= have) to++;
				boolean ok = p.huntingLevel <= 0 || p.huntingLevel >= s.rarity().syphonLevel; // 0 = nicht eingetragen
				if (to > cur) syphon.add(new PlanResult.Syphon(s, cur, to, shardsBetween(d, s.rarity(), cur, to), ok));
				if (!ok) {
					warnings.add("Hunting level " + p.huntingLevel + " is too low to syphon " + s.rarity().label() + " shards like " + s.name()
							+ " (needs " + s.rarity().syphonLevel + ").");
				}
			}
		}
		// Doppelte Warnungen je Seltenheit zusammenfassen
		warnings = dedupeByRarity(warnings);
		if (p.huntingLevel <= 0 && needs.values().stream().anyMatch(n -> n.level > 0 && n.shard.rarity().syphonLevel > 0)) {
			warnings.add(0, "Enter your Hunting level in the plan settings to check which rarities you can syphon.");
		}

		// Fortschritt nach Aufwand
		Map<String, Double> progress = new LinkedHashMap<>();
		double allDone = 0, allTotal = 0;
		for (Goal g : p.goals) {
			double done = 0, total = 0;
			for (Shard s : g.shards(d)) {
				double w = weight(table, s);
				int cur = stock.level(s.id()), have = stock.count(s.id());
				if (g.type == Goal.Type.AMOUNT) {
					total += g.amount * w;
					done += Math.min(g.amount, have) * w;
				} else {
					int full = d.shardsForLevel(s.rarity(), g.level);
					total += full * w;
					done += Math.min(full, d.shardsForLevel(s.rarity(), Math.min(cur, g.level)) + have) * w;
				}
			}
			progress.put(g.id, total <= 0 ? 1.0 : Math.min(1.0, done / total));
			if (!g.paused) {
				allDone += done;
				allTotal += total;
			}
		}
		double totalProgress = allTotal <= 0 ? 1.0 : Math.min(1.0, allDone / allTotal);

		List<PlanResult.StatSummary> stats = new ArrayList<>();
		for (Goal g : p.goals) if (g.type == Goal.Type.STAT) stats.add(statSummary(d, g, stock));

		List<PlanResult.NextStep> next = nextSteps(d, table, p, plan, syphon, needs);
		return new PlanResult(reqs, plan, syphon, warnings, progress, totalProgress, stats, next, plan.hours, (System.nanoTime() - t0) / 1_000_000);
	}

	private static List<String> dedupeByRarity(List<String> w) {
		Map<String, String> byKey = new LinkedHashMap<>();
		for (String s : w) {
			String key = s.replaceAll(" like .*", "");
			byKey.putIfAbsent(key, s);
		}
		return new ArrayList<>(byKey.values());
	}

	/** Aufwand je Shard (Stunden) als Gewicht für den Fortschritt; nicht erreichbar -> Standard der Seltenheit. */
	static double weight(CostTable t, Shard s) {
		double c = t.cost(s.index());
		return Double.isFinite(c) && c > 0 ? c : 1.0 / CostTable.defaultRate(s.rarity());
	}

	/**
	 * Faktor auf die Fangrate: 1 + (Hunter Fortune von Hand + Karma für die Seltenheit) / 100. Karma = Hunting-Fortune-Attribute
	 * mit Bedingung "towards &lt;RARITY&gt; Attributes" auf ihrem aktuellen Level. SCHÄTZUNG (ändert die Zeit, nicht die Mengen).
	 */
	public static double speedFactor(ShardData d, PlanProfile p, Stock stock, Shard target, dev.skyattribute.data.Source src) {
		if (!huntFortuneApplies(src)) return 1.0;
		double hf = p.hunterFortune;
		for (Shard s : d.withStat(HUNT_STAT)) {
			int lvl = stock.level(s.id());
			if (lvl <= 0) continue;
			for (Effect e : s.effects()) {
				if (!e.stat().equalsIgnoreCase(HUNT_STAT)) continue;
				var m = RARITY_WORD.matcher(e.condition());
				if (m.find() && m.group(1).equals(target.rarity().name())) hf += e.valueAt(lvl);
			}
		}
		return 1 + hf / 100.0;
	}

	/**
	 * ANNAHME (Planer): Hunter Fortune zählt nur für Jagen, Fallen, Netz und Charm; nicht für Shops, Crafting, Tree Gifts
	 * und Beute aus Bossen, Slayern, Dungeons und Kuudra.
	 */
	public static boolean huntFortuneApplies(dev.skyattribute.data.Source src) {
		if (src == null) return false;
		var k = src.kind();
		if (k != dev.skyattribute.data.Source.Kind.HUNT && k != dev.skyattribute.data.Source.Kind.TRAP && k != dev.skyattribute.data.Source.Kind.CHARM) {
			return false;
		}
		var a = src.activity();
		return a != dev.skyattribute.data.Source.Activity.DUNGEON && a != dev.skyattribute.data.Source.Activity.KUUDRA
				&& a != dev.skyattribute.data.Source.Activity.SLAYER;
	}

	/**
	 * Chance auf doppeltes Ergebnis durch Pure Reptile (0..1): Effekt des Attributs aus den Daten auf meinem Level im Bestand.
	 * ANNAHME: 2 % je Level (Daten: 2–20 %), greift bei Fusionen mit Reptil-Zutaten. Level 0 = aus.
	 */
	public static double pureReptileChance(ShardData d, Stock stock) {
		Shard pr = pureReptile(d);
		if (pr == null) return 0;
		int lvl = stock.level(pr.id());
		if (lvl <= 0 || pr.effects().isEmpty()) return 0;
		return Math.max(0, Math.min(1, pr.effects().get(0).valueAt(lvl) / 100.0));
	}

	// ------------------------------------------------------------------ Stat-Ziele

	/** Ein Shard, der einen Stat gibt: Wert auf dem Ziel-Level, Bedingung, Aufwand bis dahin, Wert pro Stunde. */
	public record StatOption(Shard shard, Effect effect, double value, String condition, double hours, double valuePerHour) {}

	/** Alle Shards, die {@code stat} geben (Alias erlaubt), sortiert nach Wert pro Aufwand (bester zuerst). */
	/** Geschätzte Stunden, um {@code s} von seinem Level im Bestand auf {@code level} zu bringen (0 = schon erreicht). */
	public static double hoursToLevel(ShardData d, CostTable t, Shard s, Stock stock, int level) {
		int cur = stock.level(s.id());
		int shards = Math.max(0, shardsBetween(d, s.rarity(), cur, level) - stock.count(s.id()));
		return shards * weight(t, s);
	}

	public static List<StatOption> statOptions(ShardData d, CostTable t, String stat, int level, Stock stock) {
		String want = StatAlias.canonical(stat);
		List<StatOption> out = new ArrayList<>();
		for (Shard s : d.withStat(want)) {
			for (Effect e : s.effects()) {
				if (e.kind() != Effect.Kind.STAT || !e.stat().equalsIgnoreCase(want)) continue;
				int cur = stock.level(s.id());
				int shards = Math.max(0, shardsBetween(d, s.rarity(), cur, level) - stock.count(s.id()));
				double hours = shards * weight(t, s);
				double value = e.valueAt(level);
				out.add(new StatOption(s, e, value, e.condition(), hours, hours <= 0 ? Double.POSITIVE_INFINITY : value / hours));
			}
		}
		out.sort(Comparator.comparingDouble((StatOption o) -> -o.valuePerHour()).thenComparingInt(o -> o.shard().index()));
		return out;
	}

	static PlanResult.StatSummary statSummary(ShardData d, Goal g, Stock stock) {
		String want = StatAlias.canonical(g.key);
		double nowU = 0, targetU = 0;
		Map<String, double[]> cond = new LinkedHashMap<>();
		List<PlanResult.StatPart> parts = new ArrayList<>();
		for (Shard s : g.shards(d)) {
			int cur = stock.level(s.id());
			for (Effect e : s.effects()) {
				if (e.kind() != Effect.Kind.STAT || !e.stat().equalsIgnoreCase(want)) continue;
				double now = cur > 0 ? e.valueAt(cur) : 0, target = e.valueAt(Math.max(cur, g.level));
				parts.add(new PlanResult.StatPart(s, e, now, target));
				if (e.condition().isEmpty()) {
					nowU += now;
					targetU += target;
				} else {
					double[] v = cond.computeIfAbsent(e.condition(), k -> new double[2]);
					v[0] += now;
					v[1] += target;
				}
			}
		}
		return new PlanResult.StatSummary(g.id, Goal.displayStat(g.key), nowU, targetU, cond, parts);
	}

	// ------------------------------------------------------------------ Next steps

	static List<PlanResult.NextStep> nextSteps(ShardData d, CostTable t, PlanProfile p, Plan plan, List<PlanResult.Syphon> syphon,
			Map<Integer, Need> needs) {
		List<PlanResult.NextStep> out = new ArrayList<>();
		// 1) Sofort: syphonen und fusionieren aus dem Bestand
		for (PlanResult.Syphon s : syphon) {
			out.add(new PlanResult.NextStep(PlanResult.StepKind.SYPHON, "Syphon " + s.shard().name() + " to level " + s.to(),
					"Uses " + s.shards() + " shards you already have" + (s.huntingLevelOk() ? "" : " (your Hunting level is too low)"), s.shard(), null, 0,
					List.of(s.shard().name(), String.valueOf(s.to()), String.valueOf(s.shards()), s.huntingLevelOk() ? "" : "low")));
		}
		for (Plan.Node r : plan.roots) fuseNow(r, out);
		// 2) Verstärker: im Plan zuerst; fehlen sie, vorschlagen mit Ersparnis
		List<Shard> boosters = new ArrayList<>(d.withStat(HUNT_STAT));
		Shard pure = pureReptile(d);
		if (pure != null) boosters.add(pure);
		boolean anyInPlan = false;
		boolean onlyBoosters = needs.keySet().stream().allMatch(i -> boosters.stream().anyMatch(b -> b.index() == i));
		for (Shard b : boosters) {
			Need n = needs.get(b.index());
			if (n != null && (n.level > 0 || n.amount > 0)) {
				if (onlyBoosters) {
					anyInPlan = true;
					continue; // der Plan IST der Verstärker: kein "zuerst"
				}
				anyInPlan = true;
				out.add(new PlanResult.NextStep(PlanResult.StepKind.BOOSTER, "Level " + b.attributeName() + " (" + b.name() + ") first",
						"It makes the rest of the plan faster.", b, null, 0, List.of(b.attributeName(), b.name())));
			}
		}
		if (!anyInPlan && plan.hours > 0) {
			double gain = 0;
			for (Shard s : d.withStat(HUNT_STAT)) {
				for (Effect e : s.effects()) if (e.stat().equalsIgnoreCase(HUNT_STAT) && e.condition().isEmpty()) gain += e.valueAt(10);
			}
			double saved = plan.hours * (1 - 1 / (1 + gain / 100.0));
			out.add(new PlanResult.NextStep(PlanResult.StepKind.SUGGEST, "Consider \"Max Hunter Fortune\"",
					String.format(Locale.ROOT, "+%s Hunter Fortune could save about %s of gathering (estimate).", trim(gain), hours(saved)), null, null, saved,
					List.of(trim(gain))));
		}
		// 3) Sammeln, nach Region gebündelt (größter Aufwand zuerst)
		Map<String, double[]> regionHours = new LinkedHashMap<>();
		Map<String, List<String>> regionShards = new LinkedHashMap<>();
		for (Plan.Collect c : plan.collect) {
			regionHours.computeIfAbsent(c.region(), k -> new double[1])[0] += c.hours();
			regionShards.computeIfAbsent(c.region(), k -> new ArrayList<>()).add(c.amount() + " × " + c.shard().name());
		}
		regionHours.entrySet().stream().sorted((a, b) -> Double.compare(b.getValue()[0], a.getValue()[0])).forEach(e ->
				out.add(new PlanResult.NextStep(PlanResult.StepKind.GATHER, "Gather on " + e.getKey(), String.join(", ", regionShards.get(e.getKey())),
						null, e.getKey(), e.getValue()[0])));
		return out;
	}

	private static void fuseNow(Plan.Node n, List<PlanResult.NextStep> out) {
		if (n.method == Plan.Method.FUSION) {
			boolean ready = !n.children.isEmpty() && n.children.stream().allMatch(c -> c.method == Plan.Method.STOCK);
			if (ready) {
				out.add(new PlanResult.NextStep(PlanResult.StepKind.FUSE, "Fuse " + n.fusions + " × " + n.shard.name(),
						"You already have the " + n.a.name() + (n.a == n.b ? "" : " and " + n.b.name()) + ".", n.shard, null, 0,
						List.of(String.valueOf(n.fusions), n.shard.name(), n.a.name(), n.a == n.b ? "" : n.b.name())));
			}
			for (Plan.Node c : n.children) fuseNow(c, out);
		}
	}

	/**
	 * Anteil der Sammel-Zeit, der auf geschätzten Raten beruht ({@code known} = Rate gemessen oder von Hand). Über 0.5 gilt die
	 * Zeit als grob ("~", "sharpens as you play").
	 */
	public static double roughShare(dev.skyattribute.fusion.Plan plan, java.util.function.Predicate<String> known) {
		double all = 0, rough = 0;
		for (dev.skyattribute.fusion.Plan.Collect c : plan.collect) {
			all += c.hours();
			if (!known.test(c.shard().id())) rough += c.hours();
		}
		return all <= 0 ? 0 : rough / all;
	}

	/** Der Shard mit dem Attribut "Pure Reptile" (falls in den Daten). */
	public static Shard pureReptile(ShardData d) {
		for (Shard s : d.all()) if ("pure_reptile".equals(s.attributeKey()) || s.attributeName().equalsIgnoreCase("Pure Reptile")) return s;
		return null;
	}

	static String trim(double v) {
		return Math.abs(v - Math.rint(v)) < 1e-9 ? String.valueOf((long) Math.rint(v)) : String.format(Locale.ROOT, "%.1f", v);
	}

	static String hours(double h) {
		if (h < 1.0 / 60) return "under a minute";
		if (h < 1) return Math.round(h * 60) + " min";
		return String.format(Locale.ROOT, "%.1f h", h);
	}

	/** Lesbarer Text des Plans (Bericht, Tests). */
	public static String describe(ShardData d, PlanProfile p, PlanResult r) {
		StringBuilder sb = new StringBuilder();
		sb.append("Plan \"").append(p.name).append("\"\n");
		for (Goal g : p.goals) sb.append("  Goal: ").append(g.label(d)).append(String.format(Locale.ROOT, " – %.0f%%%n", 100 * r.goalProgress.getOrDefault(g.id, 0.0)));
		sb.append("Need:\n");
		for (PlanResult.Requirement q : r.requirements) {
			sb.append(String.format(Locale.ROOT, "  %s (%s): level %d -> %d%s, have %d, need %d%n", q.shard().name(), q.shard().id(), q.currentLevel(),
					q.targetLevel(), q.keepAmount() > 0 ? ", keep " + q.keepAmount() : "", q.have(), q.need()));
		}
		for (PlanResult.StatSummary s : r.stats) {
			sb.append("  ").append(s.stat()).append(": +").append(trim(s.targetUnconditional())).append(" always");
			s.conditional().forEach((k, v) -> sb.append(", +").append(trim(v[1])).append(' ').append(k));
			sb.append('\n');
		}
		sb.append(String.format(Locale.ROOT, "Collect %d shards, %d fusions, about %s (estimate)%n", r.plan.totalCollect, r.plan.totalFusions, hours(r.hours)));
		String region = null;
		for (Plan.Collect c : r.plan.collect) {
			if (!c.region().equals(region)) {
				region = c.region();
				sb.append("  [").append(region).append("]\n");
			}
			sb.append(String.format(Locale.ROOT, "    %d × %s (%s%s) ~%s%n", c.amount(), c.shard().name(), c.kind(), c.place() == null ? "" : ", " + c.place(),
					hours(c.hours())));
		}
		if (!r.plan.reachable()) {
			sb.append("Not reachable:\n");
			for (Plan.Node n : r.plan.unreachable) sb.append("  ").append(n.shard.name()).append(": ").append(String.join(", ", n.reasons)).append('\n');
		}
		sb.append("Next steps:\n");
		int i = 1;
		for (PlanResult.NextStep s : r.nextSteps) sb.append("  ").append(i++).append(". ").append(s.title()).append(" – ").append(s.detail()).append('\n');
		for (String w : r.warnings) sb.append("Warning: ").append(w).append('\n');
		return sb.toString();
	}
}
