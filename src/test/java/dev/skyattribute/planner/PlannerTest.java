package dev.skyattribute.planner;

import dev.skyattribute.data.Shard;
import dev.skyattribute.data.ShardData;
import dev.skyattribute.data.ShardDataLoader;
import dev.skyattribute.fusion.CostTable;
import dev.skyattribute.fusion.Plan;
import dev.skyattribute.fusion.Playstyle;
import dev.skyattribute.fusion.Stock;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Ziel-Planer: Bedarf, Stat-Ziele, Bestand, gemeinsamer Weg, Done-Aktionen, Fortschritt, Profile, Rechenzeit. */
class PlannerTest {
	private static ShardData data;
	private static CostTable table;

	@BeforeAll
	static void load() throws IOException {
		data = ShardDataLoader.loadBundled();
		table = CostTable.compute(data, new Playstyle());
		// Bericht: Max Hunter Fortune und Rechenzeit eines großen Plans
		PlanProfile hf = new PlanProfile("Hunter");
		hf.goals.add(Goal.stat("Hunter Fortune", 10));
		PlanResult r = Planner.compute(data, table, hf, Stock.EMPTY);
		System.out.println("--- Max Hunter Fortune ---\n" + Planner.describe(data, hf, r) + "computed in " + r.millis + " ms");
		PlanProfile big = new PlanProfile("Legendary");
		big.goals.add(Goal.group("rarity:LEGENDARY", 10));
		Planner.compute(data, table, big, Stock.EMPTY); // warm
		long t = System.nanoTime();
		PlanResult rb = Planner.compute(data, table, big, Stock.EMPTY);
		System.out.println("[SkyAttribute planner] All Legendary attributes: " + rb.requirements.size() + " shards, "
				+ rb.plan.totalCollect + " collected, " + rb.plan.totalFusions + " fusions in " + (System.nanoTime() - t) / 1_000_000 + " ms");
	}

	private static PlanResult.Requirement req(PlanResult r, String name) {
		return r.requirements.stream().filter(q -> q.shard().name().equals(name)).findFirst().orElse(null);
	}

	@Test
	void twoGoalsSameAttributeTakeHigherLevel() {
		PlanProfile p = new PlanProfile("t");
		p.goals.add(Goal.attribute("C1", 5));
		p.goals.add(Goal.attribute("C1", 8));
		PlanResult r = Planner.compute(data, table, p, Stock.EMPTY);
		assertEquals(1, r.requirements.size());
		assertEquals(8, r.requirements.get(0).targetLevel());
		assertEquals(data.shardsForLevel(data.byId("C1").rarity(), 8), r.requirements.get(0).need());
	}

	@Test
	void hunterFortuneStatGoal() {
		PlanProfile p = new PlanProfile("t");
		p.goals.add(Goal.stat("Hunter Fortune", 10));
		Stock.Simple st = new Stock.Simple().set("C35", 10); // 10 Newt im Bestand
		PlanResult r = Planner.compute(data, table, p, st);
		assertEquals(96 - 10, req(r, "Newt").need());
		assertEquals(64, req(r, "Salamander").need());
		assertEquals(48, req(r, "Lizard King").need());
		assertEquals(24, req(r, "Megalith").need());
		assertEquals(32, req(r, "Leviathan").need());
		assertEquals(5, r.requirements.size());
		assertEquals(1, r.stats.size());
		assertEquals(10, r.stats.get(0).targetUnconditional(), 1e-9, "Megalith: +10 at level 10, unconditional");
		assertEquals(4, r.stats.get(0).conditional().size(), "four karma conditions, summed separately");
	}

	@Test
	void stockAndLevelLowerNeedAndPathIsConsistent() {
		PlanProfile p = new PlanProfile("t");
		p.goals.add(Goal.attribute("L29", 10));
		p.goals.add(Goal.attribute("U8", 10));
		PlanResult base = Planner.compute(data, table, p, Stock.EMPTY);
		Stock.Simple st = new Stock.Simple().set("L29", 5).levelTo("L29", 3).set("U8", 20);
		PlanResult r = Planner.compute(data, table, p, st);
		assertEquals(24 - data.shardsForLevel(data.byId("L29").rarity(), 3) - 5, req(r, "Megalith").need());
		assertEquals(64 - 20, req(r, "Salamander").need());
		assertTrue(r.plan.totalCollect < base.plan.totalCollect);
		// gemeinsamer Weg: jeder Baum stimmt, Reste werden nicht doppelt gezählt (Summe der Reste <= Summe der Überschüsse)
		int spare = 0;
		for (Plan.Node root : r.plan.roots) spare += sumLeftover(root);
		int left = r.plan.leftovers.values().stream().mapToInt(Integer::intValue).sum();
		assertTrue(left <= spare, "left over " + left + " <= produced spare " + spare);
	}

	private static int sumLeftover(Plan.Node n) {
		int s = n.leftover;
		for (Plan.Node c : n.children) s += sumLeftover(c);
		return s;
	}

	@Test
	void doneActionsUpdateStockAndProgress() {
		PlanProfile p = new PlanProfile("t");
		p.goals.add(Goal.attribute("U8", 10)); // Salamander
		Stock.Simple st = new Stock.Simple();
		PlanResult r0 = Planner.compute(data, table, p, st);
		double before = r0.totalProgress;
		// Alles sammeln, was der Plan sagt, dann die Fusionen der Reihe nach "Done"
		for (Plan.Collect c : r0.plan.collect) st.set(c.shard().id(), st.count(c.shard().id()) + c.amount());
		for (Plan.Step s : r0.plan.steps) assertTrue(Actions.fuseDone(st, s), "fuse " + s);
		assertTrue(st.count("U8") >= 64);
		PlanResult r1 = Planner.compute(data, table, p, st);
		assertTrue(r1.totalProgress > before);
		assertEquals(1, r1.syphon.size());
		PlanResult.Syphon sy = r1.syphon.get(0);
		assertEquals(10, sy.to());
		assertTrue(Actions.syphonDone(st, data, sy.shard(), sy.to()));
		assertEquals(10, st.level("U8"));
		PlanResult r2 = Planner.compute(data, table, p, st);
		assertEquals(1.0, r2.totalProgress, 1e-9);
		assertEquals(0, r2.plan.totalCollect);
		// Done ohne genug Bestand ändert nichts
		assertFalse(Actions.syphonDone(new Stock.Simple(), data, data.byId("C1"), 3));
	}

	@Test
	void profilesSaveLoadCopyAndOldFiles() {
		PlanProfile p = new PlanProfile("Main");
		p.goals.add(Goal.stat("Hunting Fortune", 10));
		p.goals.get(0).excluded.add("C35");
		p.goals.add(Goal.amount("C1", 12));
		p.goals.get(1).paused = true;
		p.pins.put("C1", new PlanProfile.PinSpec(false, "C2", "U3", 1));
		p.hunterFortune = 150;
		p.pureReptile = true;
		p.huntingLevel = 12;
		PlanProfile back = PlanProfile.fromJson(p.toJson());
		assertEquals(p.toJson(), back.toJson());
		PlanProfile copy = p.copy("Copy");
		assertEquals("Copy", copy.name);
		assertEquals(2, copy.goals.size());
		assertFalse(copy.goals.get(0).id.equals(p.goals.get(0).id), "copied goals get new ids");
		// alte Datei: ohne Version, Schalter oben, ohne pins/paused
		PlanProfile old = PlanProfile.fromJson("{\"name\":\"Old\",\"goals\":[{\"type\":\"ATTRIBUTE\",\"key\":\"L29\",\"level\":7}],\"hunterFortune\":50}");
		assertEquals("Old", old.name);
		assertEquals(7, old.goals.get(0).level);
		assertEquals(50, old.hunterFortune);
		assertTrue(old.pins.isEmpty());
		assertFalse(old.goals.get(0).paused);
	}

	@Test
	void templatesAndStatOptions() {
		assertTrue(Templates.all(data).stream().anyMatch(t -> t.name().equals("Max Hunter Fortune")));
		assertTrue(Templates.all(data).stream().anyMatch(t -> t.name().equals("All Legendary attributes")));
		var opts = Planner.statOptions(data, table, "hunter fortune", 10, Stock.EMPTY);
		assertEquals(5, opts.size());
		for (int i = 1; i < opts.size(); i++) assertTrue(opts.get(i - 1).valuePerHour() >= opts.get(i).valuePerHour());
		Shard pr = Planner.pureReptile(data);
		assertNotNull(pr, "Pure Reptile attribute in data");
		PlanProfile hf = new PlanProfile("x");
		hf.hunterFortune = 100;
		Shard newt = data.byId("C35");
		var trap = newt.sources().stream().filter(s -> s.kind() == dev.skyattribute.data.Source.Kind.TRAP).findFirst().orElse(null);
		if (trap != null) assertEquals(2.0, Planner.speedFactor(data, hf, Stock.EMPTY, newt, trap), 1e-9, "HF counts for traps");
		var shop = data.all().stream().flatMap(s -> s.sources().stream()).filter(s -> s.kind() == dev.skyattribute.data.Source.Kind.SHOP).findFirst().get();
		assertEquals(1.0, Planner.speedFactor(data, hf, Stock.EMPTY, newt, shop), 1e-9, "HF does not count for shops");
		assertEquals(0.0, Planner.pureReptileChance(data, Stock.EMPTY), 1e-9);
		assertEquals(0.10, Planner.pureReptileChance(data, new Stock.Simple().levelTo(pr.id(), 5)), 1e-9, "2 % per level");
		Map<String, Double> unused = Map.of();
		assertTrue(unused.isEmpty());
	}
}
