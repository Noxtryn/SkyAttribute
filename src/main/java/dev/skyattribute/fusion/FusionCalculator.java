package dev.skyattribute.fusion;

import dev.skyattribute.data.Recipes;
import dev.skyattribute.data.Shard;
import dev.skyattribute.data.ShardData;
import dev.skyattribute.data.Source;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/**
 * Der Fusion-Rechner: bester Weg zu einem Ziel mit Menge, ohne Bazaar. Rechnet mit einer {@link CostTable}
 * (Aufwand aller Shards) und baut daraus den Baum. Ohne Minecraft, deterministisch.
 *
 * Regeln: Bestand und Reste werden auf jeder Ebene zuerst abgezogen (erst Bestand, dann Reste früherer Fusionen);
 * nur ganze Fusionen (aufrunden); ein Shard kommt nie in seinem eigenen Weg als Vorstufe vor; festgehaltene Rezepte
 * ({@code pins}) gelten, solange sie keinen Kreis bilden.
 */
public final class FusionCalculator {
	/** Festgehaltene Wahl je Shard-Index: Rezept (a, b, Menge) oder direkt sammeln. */
	public record Pin(boolean direct, int a, int b, int amount) {
		public static Pin collectDirectly() {
			return new Pin(true, -1, -1, 0);
		}

		public static Pin recipe(int a, int b, int amount) {
			return new Pin(false, Math.min(a, b), Math.max(a, b), amount);
		}
	}

	/** Eine Möglichkeit für einen Knoten (für "Other recipes"). */
	public record Option(boolean direct, int a, int b, int amount, double cost) {}

	private static final int MAX_DEPTH = 40;

	private final CostTable table;
	private final ShardData data;

	public FusionCalculator(CostTable table) {
		this.table = table;
		this.data = table.data();
	}

	public CostTable table() {
		return table;
	}

	// ------------------------------------------------------------------ Baum

	/** Ein Ziel. */
	public record Target(Shard shard, int amount) {}

	/** Chance auf doppeltes Ergebnis bei Reptil-Fusionen (Pure Reptile), 0..1. Erwartungswert, SCHÄTZUNG. */
	private double reptileChance;
	/** Faktor auf die Fangrate je Shard (z. B. Hunter Fortune); ändert die Zeit, nicht die Mengen. SCHÄTZUNG. */
	private java.util.function.ToDoubleBiFunction<Shard, Source> speed = (s, src) -> 1.0;

	public FusionCalculator reptileChance(double p) {
		reptileChance = Math.max(0, Math.min(1, p));
		return this;
	}

	/** Faktor auf die Fangrate je Shard und gewählter Quelle (z. B. Hunter Fortune nur für bestimmte Quellen). */
	public FusionCalculator speed(java.util.function.ToDoubleBiFunction<Shard, Source> f) {
		speed = f == null ? (s, src) -> 1.0 : f;
		return this;
	}

	public Plan plan(Shard target, int amount, Stock stock, Map<Integer, Pin> pins) {
		return plan(List.of(new Target(target, Math.max(1, amount))), stock, pins);
	}

	/** Mehrere Ziele mit gemeinsamem Bestand und gemeinsamen Resten (in der gegebenen Reihenfolge). */
	public Plan plan(List<Target> targets, Stock stock, Map<Integer, Pin> pins) {
		long t = System.nanoTime();
		Ctx c = new Ctx(stock, pins == null ? Map.of() : pins);
		List<Plan.Node> roots = new ArrayList<>();
		for (Target tg : targets) if (tg.amount() > 0) roots.add(node(c, tg.shard(), tg.amount(), new LinkedHashSet<>(), 0));
		// Sammel-Liste zusammenfassen (Shard-Reihenfolge fest: nach erstem Auftreten)
		List<Plan.Collect> collect = new ArrayList<>();
		for (Map.Entry<Shard, Integer> e : c.collect.entrySet()) {
			Shard s = e.getKey();
			int n = e.getValue();
			Source src = bestSource(s);
			double hours = n / (CostTable.rate(s, table.playstyle()) * Math.max(0.01, speed.applyAsDouble(s, src)));
			collect.add(new Plan.Collect(s, n, hours, src != null && src.island() != null ? src.island() : "Unknown",
					src != null ? src.kind().label : "?", src != null ? place(src) : null));
		}
		collect.sort(Comparator.comparing(Plan.Collect::region).thenComparing(x -> x.shard().index()));
		Map<Shard, Integer> left = new LinkedHashMap<>();
		for (Map.Entry<Integer, Integer> e : new TreeMap<>(c.leftover).entrySet()) {
			if (e.getValue() > 0) left.put(data.get(e.getKey()), e.getValue());
		}
		return new Plan(roots, collect, c.steps, left, c.unreachable, (System.nanoTime() - t) / 1_000_000);
	}

	private static final class Ctx {
		final Map<Integer, Integer> stockLeft = new HashMap<>();
		final Map<Integer, Integer> leftover = new HashMap<>();
		final Map<Shard, Integer> collect = new LinkedHashMap<>();
		final List<Plan.Step> steps = new ArrayList<>();
		final List<Plan.Node> unreachable = new ArrayList<>();
		final Stock stock;
		final Map<Integer, Pin> pins;

		Ctx(Stock stock, Map<Integer, Pin> pins) {
			this.stock = stock == null ? Stock.EMPTY : stock;
			this.pins = pins;
		}

		int takeStock(Shard s, int want) {
			int have = stockLeft.computeIfAbsent(s.index(), k -> Math.max(0, stock.count(s.id())));
			int take = Math.min(have, want);
			stockLeft.put(s.index(), have - take);
			return take;
		}

		int takeLeftover(Shard s, int want) {
			int have = leftover.getOrDefault(s.index(), 0);
			int take = Math.min(have, want);
			if (take > 0) leftover.put(s.index(), have - take);
			return take;
		}
	}

	private Plan.Node node(Ctx c, Shard s, int need, Set<Integer> ancestors, int depth) {
		Plan.Node n = new Plan.Node(s, need, depth);
		n.fromStock = c.takeStock(s, need);
		n.fromLeftover = c.takeLeftover(s, need - n.fromStock);
		int rest = n.rest();
		if (rest <= 0) {
			n.method = Plan.Method.STOCK;
			return n;
		}
		Option opt = depth >= MAX_DEPTH ? null : choose(c, s, ancestors);
		if (opt == null) {
			if (table.directCost(s.index()) < Double.POSITIVE_INFINITY) opt = new Option(true, -1, -1, 0, table.directCost(s.index()));
		}
		if (opt == null) {
			n.method = Plan.Method.UNREACHABLE;
			n.reasons = reasons(s);
			c.unreachable.add(n);
			return n;
		}
		if (opt.direct()) {
			n.method = Plan.Method.DIRECT;
			n.collect = rest;
			c.collect.merge(s, rest, Integer::sum);
			return n;
		}
		Pin pin = c.pins.get(s.index());
		n.pinned = pin != null && !pin.direct() && pin.a() == opt.a() && pin.b() == opt.b() && pin.amount() == opt.amount();
		n.method = Plan.Method.FUSION;
		n.a = data.get(opt.a());
		n.b = data.get(opt.b());
		n.amountPerFusion = opt.amount();
		// Pure Reptile: bei Reptil-Ergebnissen im Mittel (1 + p) mal so viel (Erwartungswert, Schätzung)
		// ANNAHME (Wiki laut Planer): Pure Reptile greift bei Fusionen mit Reptil-Zutaten (auch Chameleon)
		boolean reptile = reptileChance > 0 && (n.a.families().contains("Reptile") || n.b.families().contains("Reptile"));
		double eff = opt.amount() * (reptile ? 1 + reptileChance : 1);
		n.fusions = !reptile ? (rest + opt.amount() - 1) / opt.amount() : (int) Math.ceil(rest / eff - 1e-9);
		n.consumeA = n.fusions * n.a.fuseAmount();
		n.consumeB = n.fusions * n.b.fuseAmount();
		int produced = !reptile ? n.fusions * opt.amount() : Math.max(rest, (int) Math.floor(n.fusions * eff));
		n.leftover = produced - rest;
		ancestors.add(s.index());
		if (n.a == n.b) {
			n.children.add(node(c, n.a, n.consumeA + n.consumeB, ancestors, depth + 1));
		} else {
			n.children.add(node(c, n.a, n.consumeA, ancestors, depth + 1));
			n.children.add(node(c, n.b, n.consumeB, ancestors, depth + 1));
		}
		ancestors.remove(s.index());
		c.steps.add(new Plan.Step(n.fusions, n.a, n.consumeA, n.b, n.consumeB, s, produced, opt.amount()));
		if (n.leftover > 0) c.leftover.merge(s.index(), n.leftover, Integer::sum);
		return n;
	}

	/** Wahl für einen Knoten: festgehalten > Tabelle > beste Alternative ohne Kreis > direkt. Null = direkt/keins. */
	private Option choose(Ctx c, Shard s, Set<Integer> ancestors) {
		int i = s.index();
		Pin pin = c.pins.get(i);
		if (pin != null) {
			if (pin.direct() && table.directCost(i) < Double.POSITIVE_INFINITY) return new Option(true, -1, -1, 0, table.directCost(i));
			if (!pin.direct() && valid(pin.a(), pin.b(), i, ancestors)) {
				return new Option(false, pin.a(), pin.b(), pin.amount(), table.recipeCost(pin.a(), pin.b(), pin.amount()));
			}
		}
		int m = table.method(i);
		if (m == CostTable.DIRECT) return new Option(true, -1, -1, 0, table.directCost(i));
		if (m == CostTable.UNREACHABLE) return null;
		if (valid(table.recipeA(i), table.recipeB(i), i, ancestors)) {
			return new Option(false, table.recipeA(i), table.recipeB(i), table.recipeAmount(i), table.cost(i));
		}
		for (Option o : options(s, 50)) {
			if (o.direct()) return o;
			if (valid(o.a(), o.b(), i, ancestors)) return o;
		}
		return null;
	}

	private boolean valid(int a, int b, int self, Set<Integer> ancestors) {
		return a != self && b != self && !ancestors.contains(a) && !ancestors.contains(b) && table.reachable(a) && table.reachable(b);
	}

	/** Die besten Möglichkeiten für einen Shard (direkt und Rezepte), billigste zuerst; erreichbare nur. */
	public List<Option> options(Shard s, int max) {
		List<Option> out = new ArrayList<>();
		int i = s.index();
		if (table.directCost(i) < Double.POSITIVE_INFINITY) out.add(new Option(true, -1, -1, 0, table.directCost(i)));
		for (Recipes.Recipe r : data.recipes().producing(i)) {
			if (r.a() == i || r.b() == i || !table.reachable(r.a()) || !table.reachable(r.b())) continue;
			out.add(new Option(false, Math.min(r.a(), r.b()), Math.max(r.a(), r.b()), r.amount(), table.recipeCost(r.a(), r.b(), r.amount())));
		}
		out.sort(Comparator.comparingDouble(Option::cost).thenComparingInt(Option::a).thenComparingInt(Option::b));
		// doppelte Paare (gleiche Zutaten, gleiche Menge) entfernen
		List<Option> dedup = new ArrayList<>();
		Set<Long> seen = new HashSet<>();
		for (Option o : out) {
			long k = o.direct() ? -1 : ((long) o.a() << 32) | ((long) o.b() << 12) | o.amount();
			if (seen.add(k)) dedup.add(o);
			if (dedup.size() >= max) break;
		}
		return dedup;
	}

	// ------------------------------------------------------------------ Gründe, Quellen

	/** Warum ist ein Shard nicht erreichbar? Ausgeschlossene Quellen (bei Fusion: die der Zutaten, eine Ebene tief). */
	public List<String> reasons(Shard s) {
		Set<String> r = new LinkedHashSet<>();
		ownReasons(s, r);
		if (r.isEmpty() || !hasDirect(s)) {
			// Fusion: Gründe der billigsten unerreichbaren Zutaten (begrenzt)
			int added = 0;
			for (Recipes.Recipe rec : data.recipes().producing(s.index())) {
				for (int in : new int[] {rec.a(), rec.b()}) {
					if (!table.reachable(in) && in != s.index()) {
						Set<String> sub = new LinkedHashSet<>();
						ownReasons(data.get(in), sub);
						r.addAll(sub);
						if (++added > 40) break;
					}
				}
				if (added > 40) break;
			}
			if (r.isEmpty()) r.add("no fusion with reachable shards");
		}
		return List.copyOf(r);
	}

	private void ownReasons(Shard s, Set<String> out) {
		Playstyle p = table.playstyle();
		if (p.excludedShards.contains(s.id())) out.add(s.name() + " excluded by you");
		for (Source src : s.sources()) {
			if (src.kind() == Source.Kind.FUSION) continue;
			if (src.activity() != null && p.excludedActivities.contains(src.activity())) out.add(src.activity().label + " (" + s.name() + ")");
			else if (src.island() != null && p.excludedIslands.contains(src.island())) out.add(src.island() + " (" + s.name() + ")");
		}
	}

	private static boolean hasDirect(Shard s) {
		for (Source src : s.sources()) if (src.kind() != Source.Kind.FUSION) return true;
		return false;
	}

	/** Bevorzugte erlaubte Quelle zum Sammeln (mit Insel, sicher vor angenommen). */
	public Source bestSource(Shard s) {
		Source best = null;
		for (Source src : s.sources()) {
			if (!table.playstyle().allows(src)) continue;
			if (best == null || score(src) > score(best)) best = src;
		}
		return best;
	}

	private static int score(Source s) {
		int v = 0;
		if (s.island() != null) v += 4;
		if (s.islandVerified()) v += 2;
		if (s.island() != null && !s.island().equals("Anywhere")) v += 1;
		return v;
	}

	private static String place(Source s) {
		List<String> p = new ArrayList<>();
		if (s.location() != null) p.add(s.location());
		if (s.mob() != null) p.add(s.mob());
		if (s.npc() != null) p.add(s.npc() + "'s shop");
		if (s.tool() != null) p.add(s.tool());
		if (s.condition() != null) p.add(s.condition());
		return p.isEmpty() ? null : String.join(", ", p);
	}

	// ------------------------------------------------------------------ Combine

	/** Was die Maschine aus zwei Shards macht: alle Ergebnisse mit Menge. */
	public record Outcome(Shard result, int amount, int consumeA, int consumeB) {}

	public static List<Outcome> combine(ShardData data, Shard a, Shard b) {
		List<Outcome> out = new ArrayList<>();
		Set<Long> seen = new HashSet<>();
		for (Recipes.Use u : data.recipes().usesOf(a.index())) {
			if (u.partner() != b.index()) continue;
			long k = ((long) u.result() << 16) | u.amount();
			if (!seen.add(k)) continue;
			out.add(new Outcome(data.get(u.result()), u.amount(), a.fuseAmount(), b.fuseAmount()));
		}
		out.sort(Comparator.comparingInt((Outcome o) -> o.result().index()).thenComparingInt(Outcome::amount));
		return out;
	}
}
