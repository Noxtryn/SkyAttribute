package dev.skyattribute.hud;

import dev.skyattribute.data.Region;
import dev.skyattribute.data.ShardData;
import dev.skyattribute.data.ShardDataLoader;
import dev.skyattribute.fusion.CostTable;
import dev.skyattribute.fusion.Playstyle;
import dev.skyattribute.fusion.Stock;
import dev.skyattribute.planner.Goal;
import dev.skyattribute.planner.PlanProfile;
import dev.skyattribute.planner.PlanResult;
import dev.skyattribute.planner.Planner;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/**
 * HUD-Logik ohne Minecraft: Filter nach Region und angehefteten Zielen, fertige Zeilen, Wahl von "Next", Rate und Restzeit
 * (auch mit Pausen), Bestand ändert die Zeilen, Halten der Region beim Wechsel.
 */
class HudTest {
	private static ShardData d;
	private static CostTable table;
	private static final Map<String, String> PARENTS = new HashMap<>();
	private static String glacite, hideonleaf;

	@BeforeAll
	static void load() throws Exception {
		d = ShardDataLoader.loadBundled();
		table = CostTable.compute(d, new Playstyle());
		for (Region r : d.regions()) if (r.parent() != null) PARENTS.put(r.name(), r.parent());
		glacite = d.byName("Glacite Walker").id();
		hideonleaf = d.byName("Hideonleaf").id();
	}

	/** Das Beispiel aus dem Auftrag: 640 Glacite Walker und 160 Hideonleaf. */
	private static PlanProfile example() {
		PlanProfile p = new PlanProfile("HUD test");
		p.goals.add(Goal.amount(glacite, 640));
		p.goals.add(Goal.amount(hideonleaf, 160));
		return p;
	}

	private static Stock.Simple stock(Object... kv) {
		Stock.Simple s = new Stock.Simple();
		for (int i = 0; i + 1 < kv.length; i += 2) s.counts.put((String) kv[i], (Integer) kv[i + 1]);
		return s;
	}

	private static HudBuilder.View view(PlanResult r, String region, Stock plan, Stock live, Map<String, Long> doneAt, long now) {
		return HudBuilder.build(r, PARENTS, region, plan, live, id -> -1, HudOptions.DEFAULT, doneAt, now);
	}

	@Test
	void rowsBelongToTheIslandYouAreOn() {
		PlanResult r = Planner.compute(d, table, example(), Stock.EMPTY);
		var mines = view(r, "Dwarven Mines", Stock.EMPTY, Stock.EMPTY, Map.of(), 0);
		assertEquals(List.of("Glacite Walker"), mines.rows().stream().map(HudBuilder.Row::name).toList());
		assertEquals(640, mines.rows().get(0).need());
		assertEquals(0, mines.rows().get(0).have());
		assertNull(mines.next(), "something to do here: no Next line");
		var galatea = view(r, "Galatea", Stock.EMPTY, Stock.EMPTY, Map.of(), 0);
		assertEquals(List.of("Hideonleaf"), galatea.rows().stream().map(HudBuilder.Row::name).toList());
		assertEquals(160, galatea.rows().get(0).need());
		assertFalse(galatea.rows().get(0).place().isEmpty(), "kind and place for the detailed view");
		// Torrhus Canyon liegt auf Galatea
		var torrhus = view(r, "Torrhus Canyon", Stock.EMPTY, Stock.EMPTY, Map.of(), 0);
		assertEquals(1, torrhus.rows().size());
		// Hub: hier nichts → nur, wohin es als Nächstes geht
		var hub = view(r, "Hub", Stock.EMPTY, Stock.EMPTY, Map.of(), 0);
		assertTrue(hub.rows().isEmpty());
		assertNotNull(hub.next());
		assertTrue(hub.next().contains("Glacite Walker") || hub.next().contains("Hideonleaf"), hub.next());
		// unbekannte Region: nur der Fuß
		var unknown = view(r, null, Stock.EMPTY, Stock.EMPTY, Map.of(), 0);
		assertTrue(unknown.rows().isEmpty());
		assertNotNull(unknown.next());
	}

	@Test
	void onlyPinnedGoalsCount() {
		PlanProfile p = example();
		p.goals.get(1).onHud = false; // Hideonleaf nicht angeheftet
		assertFalse(HudBuilder.allPinned(p));
		PlanProfile pinned = HudBuilder.pinned(p);
		assertEquals(1, pinned.goals.size());
		assertEquals(p.goals.get(0).id, pinned.goals.get(0).id, "ids stay");
		PlanResult r = Planner.compute(d, table, pinned, Stock.EMPTY);
		assertTrue(view(r, "Galatea", Stock.EMPTY, Stock.EMPTY, Map.of(), 0).rows().isEmpty());
		assertEquals(1, view(r, "Dwarven Mines", Stock.EMPTY, Stock.EMPTY, Map.of(), 0).rows().size());
		// pausierte Ziele zählen auch nicht
		p.goals.get(1).onHud = true;
		p.goals.get(0).paused = true;
		assertEquals(List.of(hideonleaf), HudBuilder.pinned(p).goals.stream().map(g -> g.key).toList());
	}

	@Test
	void stockMovesTheRowAndFinishedRowsGoAway() {
		PlanResult r = Planner.compute(d, table, example(), Stock.EMPTY);
		var part = view(r, "Dwarven Mines", Stock.EMPTY, stock(glacite, 100), Map.of(), 0);
		assertEquals(100, part.rows().get(0).have());
		assertEquals(100 / 640.0, part.rows().get(0).progress(), 1e-9);
		assertFalse(part.regionDone());
		// fertig: Haken, als neu fertig gemeldet, Region fertig, Next zeigt Galatea
		var done = view(r, "Dwarven Mines", Stock.EMPTY, stock(glacite, 640), new HashMap<>(), 10_000);
		assertTrue(done.rows().get(0).done());
		assertEquals(List.of(glacite), done.newlyDone());
		assertTrue(done.regionDone());
		assertEquals("Galatea · 160 Hideonleaf", done.next());
		// kurz danach noch sichtbar, nach DONE_SHOW_MILLIS weg
		Map<String, Long> at = Map.of(glacite, 10_000L);
		assertEquals(1, view(r, "Dwarven Mines", Stock.EMPTY, stock(glacite, 640), at, 12_000).rows().size());
		assertTrue(view(r, "Dwarven Mines", Stock.EMPTY, stock(glacite, 640), at, 10_000 + HudBuilder.DONE_SHOW_MILLIS + 1).rows().isEmpty());
		// neu gerechneter Plan mit dem neuen Bestand: need bleibt gleich (Bestand + Rest)
		PlanResult r2 = Planner.compute(d, table, example(), stock(glacite, 100));
		var again = view(r2, "Dwarven Mines", stock(glacite, 100), stock(glacite, 100), Map.of(), 0);
		assertEquals(640, again.rows().get(0).need());
		assertEquals(100, again.rows().get(0).have());
	}

	@Test
	void finishedShardStaysVisibleAfterThePlanDropsIt() {
		PlanResult r = Planner.compute(d, table, example(), Stock.EMPTY);
		var before = view(r, "Dwarven Mines", Stock.EMPTY, stock(glacite, 600), Map.of(), 0);
		assertFalse(before.rows().get(0).done());
		// genug gesammelt → der neu gerechnete Plan sammelt hier nichts mehr
		Stock now = stock(glacite, 640);
		PlanResult after = Planner.compute(d, table, example(), now);
		Map<String, Long> doneAt = new HashMap<>();
		var v = HudBuilder.build(after, PARENTS, "Dwarven Mines", now, now, id -> -1, HudOptions.DEFAULT, doneAt, 1000, before);
		assertEquals(1, v.rows().size(), "the finished row stays with a check mark");
		assertTrue(v.rows().get(0).done());
		assertEquals(640, v.rows().get(0).have());
		assertEquals(List.of(glacite), v.newlyDone());
		assertTrue(v.regionDone(), "region done even though the plan has nothing here any more");
		doneAt.put(glacite, 1000L);
		var later = HudBuilder.build(after, PARENTS, "Dwarven Mines", now, now, id -> -1, HudOptions.DEFAULT, doneAt, 1000 + HudBuilder.DONE_SHOW_MILLIS + 1, v);
		assertTrue(later.rows().isEmpty());
		assertNotNull(later.next(), "then only where to go next");
		// ein Ziel gelöscht (nicht gesammelt): keine Haken-Zeile
		var gone = HudBuilder.build(after, PARENTS, "Dwarven Mines", Stock.EMPTY, Stock.EMPTY, id -> -1, HudOptions.DEFAULT, new HashMap<>(), 0, before);
		assertTrue(gone.rows().stream().noneMatch(HudBuilder.Row::done));
	}

	@Test
	void maxRowsAndMore() {
		PlanProfile p = new PlanProfile("hf");
		p.goals.add(Goal.stat("Hunter Fortune", 10));
		PlanResult r = Planner.compute(d, table, p, Stock.EMPTY);
		var all = HudBuilder.build(r, PARENTS, "Galatea", Stock.EMPTY, Stock.EMPTY, id -> -1, new HudOptions(false, 10, true, true, true, true, true),
				Map.of(), 0);
		assertTrue(all.rows().size() >= 3, "Galatea has several things to gather for Hunter Fortune: " + all.rows());
		var two = HudBuilder.build(r, PARENTS, "Galatea", Stock.EMPTY, Stock.EMPTY, id -> -1, new HudOptions(false, 2, true, true, true, true, true),
				Map.of(), 0);
		assertEquals(2, two.rows().size());
		assertEquals(all.rows().size() - 2, two.more());
		assertEquals(all.rows().subList(0, 2), two.rows(), "order like the planner's gather list");
	}

	@Test
	void measuredRateReplacesTheEstimateForTheTimeLeft() {
		PlanResult r = Planner.compute(d, table, example(), Stock.EMPTY);
		var est = view(r, "Dwarven Mines", Stock.EMPTY, stock(glacite, 610), Map.of(), 0).rows().get(0);
		assertFalse(est.measured());
		assertTrue(est.rate() > 0);
		var meas = HudBuilder.build(r, PARENTS, "Dwarven Mines", Stock.EMPTY, stock(glacite, 610), id -> id.equals(glacite) ? 60 : -1,
				HudOptions.DEFAULT, Map.of(), 0).rows().get(0);
		assertTrue(meas.measured());
		assertEquals(60, meas.rate(), 1e-9);
		assertEquals(30 * 60, meas.secondsLeft(), "30 left at 60/h = 30 min");
		assertEquals("30 min", HudBuilder.time(meas.secondsLeft()));
		assertEquals("1 h 05 min", HudBuilder.time(3900));
		assertEquals("60/h", HudBuilder.rate(60));
		assertEquals("2.5/h", HudBuilder.rate(2.5));
	}

	@Test
	void rateMeterCountsOnlyWhileCollecting() {
		RateMeter m = new RateMeter();
		long t = 1_000_000;
		m.region("Dwarven Mines", t);
		m.caught("R6", 1, t); // startet nur die Uhr
		m.caught("R6", 1, t + 120_000);
		m.caught("R6", 1, t + 240_000);
		assertEquals(-1, m.rate("R6"), "too little yet");
		m.caught("R6", 1, t + 360_000);
		assertEquals(30, m.rate("R6"), 1e-9, "3 shards in 6 minutes = 30/h");
		// 40 Minuten Pause: zählt nicht
		m.caught("R6", 1, t + 360_000 + 40 * 60_000);
		assertEquals(30, m.rate("R6"), 1e-9);
		m.caught("R6", 2, t + 360_000 + 40 * 60_000 + 120_000);
		assertEquals(5 * 3_600_000.0 / 480_000, m.rate("R6"), 1e-9, "5 shards in 8 active minutes");
		// Regionswechsel beendet den Abschnitt
		m.region("Hub", t + 10_000_000);
		m.region("Dwarven Mines", t + 10_100_000);
		m.caught("R6", 1, t + 10_200_000);
		assertEquals(5, m.stat("R6").count(), "first catch after a region change only starts the clock");
		assertTrue(m.measured().containsKey("R6"));
	}

	@Test
	void placementStaysOnScreenAtEveryScale() {
		var def = new HudPlacement.Placement(HudPlacement.START, HudPlacement.CENTER, 0.008, 0);
		int[] p = HudPlacement.position(def, 800, 450, 148, 90);
		assertEquals(6, p[0]);
		assertEquals((450 - 90) / 2, p[1], "left, middle height");
		// gleicher Anteil bei anderer Bildschirmgröße (andere GUI-Skalierung)
		int[] q = HudPlacement.position(def, 1600, 900, 148, 90);
		assertEquals((900 - 90) / 2, q[1]);
		// nie außerhalb
		int[] out = HudPlacement.position(new HudPlacement.Placement(HudPlacement.END, HudPlacement.END, -0.5, -0.5), 400, 300, 148, 90);
		assertEquals(400 - 148, out[0]);
		assertEquals(300 - 90, out[1]);
		// Ziehen → Anker nach Drittel und zurück auf dieselbe Stelle
		for (int[] drag : new int[][] {{20, 30}, {330, 200}, {600, 340}}) {
			var pl = HudPlacement.fromPixels(drag[0], drag[1], 800, 450, 148, 90);
			int[] back = HudPlacement.position(pl, 800, 450, 148, 90);
			assertEquals(drag[0], back[0], 1, pl.toString());
			assertEquals(drag[1], back[1], 1, pl.toString());
		}
		assertEquals(HudPlacement.END, HudPlacement.fromPixels(600, 340, 800, 450, 148, 90).ax());
		assertEquals(HudPlacement.CENTER, HudPlacement.fromPixels(330, 200, 800, 450, 148, 90).ay());
	}

	@Test
	void regionIsHeldOnChange() {
		RegionTracker tr = new RegionTracker();
		assertNull(tr.update("Galatea", 0));
		assertEquals("Galatea", tr.update("Galatea", 1600));
		// kurzes Flackern ändert nichts
		assertEquals("Galatea", tr.update("Hub", 2000));
		assertEquals("Galatea", tr.update("Galatea", 2500));
		assertEquals("Galatea", tr.update(null, 3000));
		assertEquals("Galatea", tr.update(null, 4000));
		assertNull(tr.update(null, 4600), "unknown after 1.5 s");
		tr.force("Dwarven Mines");
		assertEquals("Dwarven Mines", tr.region());
	}

	@Test
	void placeLeavesOutTheShardNameItself() {
		assertEquals("Lasso", HudBuilder.withoutName("Phanpyre, Lasso", "Phanpyre"));
		assertEquals("Moonglade Marsh", HudBuilder.withoutName("Moonglade Marsh, Hideonleaf", "Hideonleaf"));
		assertEquals("Murkwater Depths", HudBuilder.withoutName("Murkwater Depths", "Cod"));
		assertEquals("", HudBuilder.withoutName("Glacite Walker", "Glacite Walker"));
	}
}
