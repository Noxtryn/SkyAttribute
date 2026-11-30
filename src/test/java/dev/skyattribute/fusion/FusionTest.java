package dev.skyattribute.fusion;

import dev.skyattribute.data.Shard;
import dev.skyattribute.data.ShardData;
import dev.skyattribute.data.ShardDataLoader;
import dev.skyattribute.data.Source;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Fusion-Rechner: Wege sind stimmig, billig, deterministisch; Bestand und Ausschlüsse wirken. */
class FusionTest {
	private static ShardData data;
	private static CostTable table;
	private static FusionCalculator calc;

	@BeforeAll
	static void load() throws IOException {
		data = ShardDataLoader.loadBundled();
		CostTable.compute(data, new Playstyle()); // warm
		long t = System.nanoTime();
		table = CostTable.compute(data, new Playstyle());
		long ms = (System.nanoTime() - t) / 1_000_000;
		calc = new FusionCalculator(table);
		// tiefster Weg für die Zeitmessung
		Shard deepest = null;
		int best = -1;
		for (Shard s : data.all()) {
			Plan p = calc.plan(s, 1, Stock.EMPTY, Map.of());
			int d = depth(p.root);
			if (d > best) {
				best = d;
				deepest = s;
			}
		}
		long t2 = System.nanoTime();
		Plan deep = calc.plan(deepest, 64, Stock.EMPTY, Map.of());
		long ms2 = (System.nanoTime() - t2) / 1_000;
		System.out.println("[SkyAttribute fusion] cost table " + ms + " ms; deepest path " + deepest + " depth " + best
				+ ", 64 x in " + ms2 + " µs (" + deep.totalFusions + " fusions, " + deep.totalCollect + " collected)");
		System.out.println("--- simple ---\n" + calc.plan(data.byName("Salamander"), 1, Stock.EMPTY, Map.of()).describe());
		System.out.println("--- deep ---\n" + deep.describe());
		// Beispiel "nicht erreichbar": eine Aktivität abwählen, ersten Shard finden, der dann fehlt
		outer:
		for (Source.Activity a : Source.Activity.values()) {
			if (a == Source.Activity.NONE) continue;
			Playstyle ps = new Playstyle();
			ps.excludedActivities.add(a);
			FusionCalculator fc = new FusionCalculator(CostTable.compute(data, ps));
			for (Shard s : data.all()) {
				if (!fc.table().reachable(s.index())) {
					System.out.println("--- unreachable (without " + a.label + ") ---\n" + fc.plan(s, 1, Stock.EMPTY, Map.of()).describe());
					break outer;
				}
			}
		}
	}

	private static int depth(Plan.Node n) {
		int d = 0;
		for (Plan.Node c : n.children) d = Math.max(d, depth(c));
		return d + 1;
	}

	/** Prüft einen Knoten rekursiv: Mengen gehen auf, keine Vorstufe ist ein Vorfahr. */
	private static void checkNode(Plan.Node n, Deque<Shard> ancestors) {
		assertFalse(ancestors.contains(n.shard), "shard " + n.shard + " appears in its own path");
		assertTrue(n.fromStock + n.fromLeftover <= n.need);
		switch (n.method) {
			case STOCK -> assertEquals(0, n.rest());
			case DIRECT -> assertEquals(n.rest(), n.collect);
			case FUSION -> {
				int produced = n.fusions * n.amountPerFusion;
				assertTrue(produced >= n.rest(), "enough produced");
				assertTrue(produced - n.rest() < n.amountPerFusion, "no extra fusion");
				assertEquals(produced - n.rest(), n.leftover);
				assertEquals(n.fusions * n.a.fuseAmount(), n.consumeA);
				assertEquals(n.fusions * n.b.fuseAmount(), n.consumeB);
				if (n.a == n.b) {
					assertEquals(1, n.children.size());
					assertEquals(n.consumeA + n.consumeB, n.children.get(0).need);
				} else {
					assertEquals(2, n.children.size());
					assertEquals(n.consumeA, n.children.get(0).need);
					assertEquals(n.consumeB, n.children.get(1).need);
				}
			}
			case UNREACHABLE -> assertFalse(n.reasons.isEmpty());
		}
		ancestors.push(n.shard);
		for (Plan.Node c : n.children) checkNode(c, ancestors);
		ancestors.pop();
	}

	@Test
	void everyPathIsConsistent() {
		for (Shard s : data.all()) {
			for (int amount : new int[] {1, 7}) {
				Plan p = calc.plan(s, amount, Stock.EMPTY, Map.of());
				assertNotNull(p.root);
				checkNode(p.root, new ArrayDeque<>());
				// Bilanz: Steps erzeugen genau, was verbraucht wird, plus Reste
				int fus = p.steps.stream().mapToInt(Plan.Step::fusions).sum();
				assertEquals(fus, p.totalFusions);
			}
		}
	}

	/** Grundlage der Optimalität: Verbrauch je Seite >= Ergebnis-Menge bei jedem Rezept. */
	@Test
	void everyRecipeConsumesAtLeastItsResult() {
		java.util.List<String> bad = new java.util.ArrayList<>();
		for (Shard r : data.all()) {
			for (var rec : data.recipes().producing(r.index())) {
				if (data.get(rec.a()).fuseAmount() < rec.amount() || data.get(rec.b()).fuseAmount() < rec.amount()) bad.add(r.id());
			}
		}
		assertTrue(bad.isEmpty(), "recipes where a side uses less than the result amount: " + bad);
	}

	@Test
	void fusionNeverMoreExpensiveThanDirect() {
		for (Shard s : data.all()) {
			int i = s.index();
			if (table.directCost(i) < Double.POSITIVE_INFINITY) assertTrue(table.cost(i) <= table.directCost(i) + 1e-12, s.toString());
		}
	}

	@Test
	void stockReducesNeedOnEveryLevel() {
		// tiefer Weg mit Fusionen: Bestand an einer Zwischenstufe senkt das Sammeln
		Shard target = null;
		Plan base = null;
		for (Shard s : data.all()) {
			Plan p = calc.plan(s, 4, Stock.EMPTY, Map.of());
			if (p.reachable() && p.root.method == Plan.Method.FUSION && p.root.children.get(0).method == Plan.Method.FUSION) {
				target = s;
				base = p;
				break;
			}
		}
		assertNotNull(target, "a two-level fusion path exists");
		Plan.Node mid = base.root.children.get(0);
		Stock.Simple stock = new Stock.Simple().set(mid.shard.id(), mid.need);
		Plan withStock = calc.plan(target, 4, stock, Map.of());
		Plan.Node mid2 = withStock.root.children.get(0);
		assertEquals(mid.need, mid2.fromStock);
		assertEquals(Plan.Method.STOCK, mid2.method);
		assertTrue(withStock.totalCollect < base.totalCollect, "less to collect: " + base.totalCollect + " -> " + withStock.totalCollect);
		// Bestand am Ziel selbst: nichts zu tun
		Plan have = calc.plan(target, 4, new Stock.Simple().set(target.id(), 10), Map.of());
		assertEquals(Plan.Method.STOCK, have.root.method);
		assertEquals(0, have.totalCollect);
	}

	@Test
	void fusionOnlyShardGetsPath() {
		Shard grove = data.byId("C1");
		assertTrue(grove.fusionOnly());
		Plan p = calc.plan(grove, 3, Stock.EMPTY, Map.of());
		assertTrue(p.reachable());
		assertEquals(Plan.Method.FUSION, p.root.method);
	}

	@Test
	void excludedSourcesReportedUnreachable() {
		Playstyle none = new Playstyle();
		for (Shard s : data.all()) for (Source src : s.sources()) if (src.island() != null) none.excludedIslands.add(src.island());
		FusionCalculator c = new FusionCalculator(CostTable.compute(data, none));
		Plan p = c.plan(data.byId("L29"), 1, Stock.EMPTY, Map.of());
		assertFalse(p.reachable());
		assertFalse(p.unreachable.get(0).reasons.isEmpty());
	}

	@Test
	void sameInputSamePath() {
		CostTable t2 = CostTable.compute(data, new Playstyle());
		FusionCalculator c2 = new FusionCalculator(t2);
		for (String id : new String[] {"C1", "L29", "E5", "R6", "U8"}) {
			Shard s = data.byId(id);
			assertEquals(calc.plan(s, 9, Stock.EMPTY, Map.of()).describe(), c2.plan(s, 9, Stock.EMPTY, Map.of()).describe());
		}
	}

	@Test
	void pinnedRecipeIsUsed() {
		Shard grove = data.byId("C1");
		var opts = calc.options(grove, 5);
		FusionCalculator.Option alt = opts.stream().filter(o -> !o.direct()).skip(1).findFirst().orElse(null);
		if (alt == null) return;
		Plan p = calc.plan(grove, 2, Stock.EMPTY, Map.of(grove.index(), FusionCalculator.Pin.recipe(alt.a(), alt.b(), alt.amount())));
		assertTrue(p.root.pinned);
		assertEquals(alt.a(), Math.min(p.root.a.index(), p.root.b.index()));
	}

	@Test
	void combineFindsResults() {
		Shard grove = data.byId("C1");
		var uses = data.recipes().usesOf(grove.index());
		var u = uses.get(0);
		var out = FusionCalculator.combine(data, grove, data.get(u.partner()));
		assertTrue(out.stream().anyMatch(o -> o.result().index() == u.result()));
	}
}
