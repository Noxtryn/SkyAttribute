package dev.skyattribute.guide;

import dev.skyattribute.data.Region;
import dev.skyattribute.data.Shard;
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
 * Führung ohne Minecraft: Ziele je Region, "genug" beendet die Markierung, Stellen lernen und zusammenfassen, Wahl der nächsten
 * Stelle, Wahl zwischen Mob und Ort, andere Insel, ehrlicher Text, Mob-Namen am Schild, Orte aus den Karten.
 */
class GuideTest {
	private static ShardData d;
	private static CostTable table;
	private static final Map<String, String> PARENTS = new HashMap<>();
	private static Shard glacite, hideonleaf;
	private static Places places;

	@BeforeAll
	static void load() throws Exception {
		d = ShardDataLoader.loadBundled();
		table = CostTable.compute(d, new Playstyle());
		for (Region r : d.regions()) if (r.parent() != null) PARENTS.put(r.name(), r.parent());
		glacite = d.byName("Glacite Walker");
		hideonleaf = d.byName("Hideonleaf");
		places = Places.load();
	}

	private static PlanResult plan() {
		PlanProfile p = new PlanProfile("guide test");
		p.goals.add(Goal.amount(glacite.id(), 640));
		p.goals.add(Goal.amount(hideonleaf.id(), 160));
		return Planner.compute(d, table, p, Stock.EMPTY);
	}

	private static Stock.Simple stock(String id, int n) {
		Stock.Simple s = new Stock.Simple();
		s.counts.put(id, n);
		return s;
	}

	@Test
	void targetsAreWhatIsMissingOnThisIsland() {
		PlanResult r = plan();
		List<GuideTarget> mines = Targets.forRegion(r, PARENTS, "Dwarven Mines", Stock.EMPTY, Stock.EMPTY);
		assertEquals(List.of("Glacite Walker"), mines.stream().map(t -> t.shard().name()).toList());
		assertEquals(640, mines.get(0).missing());
		assertEquals(List.of("Hideonleaf"), Targets.forRegion(r, PARENTS, "Galatea", Stock.EMPTY, Stock.EMPTY).stream().map(t -> t.shard().name()).toList());
		// 600 gesammelt: 40 fehlen noch
		assertEquals(40, Targets.forRegion(r, PARENTS, "Dwarven Mines", Stock.EMPTY, stock(glacite.id(), 600)).get(0).missing());
	}

	@Test
	void enoughEndsTheMarking() {
		PlanResult r = plan();
		assertTrue(Targets.forRegion(r, PARENTS, "Dwarven Mines", Stock.EMPTY, stock(glacite.id(), 640)).isEmpty(), "enough: no target, no marking");
		Chooser.Choice c = Chooser.choose(List.of(), List.of(), "Dwarven Mines", new Pos(0, 100, 0),
				List.of(new Chooser.SeenMob(7, glacite.id(), new Pos(5, 100, 5))), new Spots(), places, null);
		assertNotEquals(Chooser.Kind.MOB, c.kind(), "a Glacite Walker in sight is no longer a target");
	}

	@Test
	void spotsAreLearnedMergedAndCapped() {
		Spots s = new Spots();
		s.learn("R6", "Dwarven Mines", new Pos(10, 100, 10), 1);
		s.learn("R6", "Dwarven Mines", new Pos(14, 100, 10), 2); // nah: dieselbe Stelle
		assertEquals(1, s.of("R6", "Dwarven Mines").size());
		assertEquals(2, s.of("R6", "Dwarven Mines").get(0).weight());
		assertEquals(12, s.of("R6", "Dwarven Mines").get(0).x(), 0.01, "middle of both");
		for (int i = 0; i < 10; i++) s.learn("R6", "Dwarven Mines", new Pos(100 + i * 50, 100, 0), 10 + i);
		assertEquals(Spots.MAX, s.of("R6", "Dwarven Mines").size(), "a few spots, not every catch");
		assertTrue(s.of("R6", "Dwarven Mines").stream().anyMatch(x -> x.weight() == 2), "the strong spot stays");
		assertTrue(s.of("R6", "Galatea").isEmpty(), "per island");
	}

	@Test
	void aVisibleMobBeatsAKnownSpotAndTheNearestWins() {
		PlanResult r = plan();
		List<GuideTarget> here = Targets.forRegion(r, PARENTS, "Dwarven Mines", Stock.EMPTY, Stock.EMPTY);
		Spots spots = new Spots();
		spots.learn(glacite.id(), "Dwarven Mines", new Pos(3, 100, 0), 1);
		Pos me = new Pos(0, 100, 0);
		var far = new Chooser.SeenMob(1, glacite.id(), new Pos(40, 100, 0));
		var near = new Chooser.SeenMob(2, glacite.id(), new Pos(20, 100, 0));
		Chooser.Choice c = Chooser.choose(here, List.of(), "Dwarven Mines", me, List.of(far, near), spots, places, null);
		assertEquals(Chooser.Kind.MOB, c.kind());
		assertEquals(2, c.entityId());
		Chooser.Choice noMob = Chooser.choose(here, List.of(), "Dwarven Mines", me, List.of(), spots, places, null);
		assertEquals(Chooser.Kind.SPOT, noMob.kind(), "learned spot when no mob is in sight");
		assertEquals(3, noMob.pos().x(), 0.01);
	}

	@Test
	void mapsWhenNothingWasLearnedOtherIslandAndHonestText() {
		PlanResult r = plan();
		List<GuideTarget> here = Targets.forRegion(r, PARENTS, "Dwarven Mines", Stock.EMPTY, Stock.EMPTY);
		Chooser.Choice c = Chooser.choose(here, List.of(), "Dwarven Mines", new Pos(0, 100, 0), List.of(), new Spots(), places, null);
		assertTrue(c.kind() == Chooser.Kind.PLACE || c.kind() == Chooser.Kind.TEXT, c.toString());
		if (c.kind() == Chooser.Kind.TEXT) assertTrue(c.label().startsWith("No known spot for Glacite Walker"), c.label());
		// nichts hier zu tun: geh dorthin, wo noch etwas fehlt
		Chooser.Choice away = Chooser.choose(List.of(), Targets.all(r, Stock.EMPTY, Stock.EMPTY), "Hub", new Pos(0, 70, 0), List.of(), new Spots(), places, null);
		assertEquals(Chooser.Kind.OTHER_ISLAND, away.kind());
		assertTrue(away.label().startsWith("Go to "), away.label());
		// ehrlich ohne Karten und ohne Stellen
		Chooser.Choice text = Chooser.choose(here, List.of(), "Dwarven Mines", new Pos(0, 100, 0), List.of(), new Spots(), new Places(Map.of()), null);
		assertEquals(Chooser.Kind.TEXT, text.kind());
		assertNull(text.pos());
	}

	@Test
	void trapsAndShopsGoToThePlaceNotToAMob() {
		GuideTarget trap = new GuideTarget(glacite, 5, "Trap", "Somewhere", "Dwarven Mines");
		assertTrue(trap.toPlace());
		Chooser.Choice c = Chooser.choose(List.of(trap), List.of(), "Dwarven Mines", new Pos(0, 100, 0),
				List.of(new Chooser.SeenMob(9, glacite.id(), new Pos(2, 100, 2))), new Spots(), new Places(Map.of()), null);
		assertNotEquals(Chooser.Kind.MOB, c.kind());
	}

	@Test
	void pinnedShardIsKept() {
		GuideTarget a = new GuideTarget(glacite, 5, "Hunting", null, "Dwarven Mines");
		GuideTarget b = new GuideTarget(hideonleaf, 5, "Hunting", null, "Dwarven Mines");
		var mobs = List.of(new Chooser.SeenMob(1, glacite.id(), new Pos(2, 0, 0)), new Chooser.SeenMob(2, hideonleaf.id(), new Pos(30, 0, 0)));
		assertEquals(1, Chooser.choose(List.of(a, b), List.of(), "x", new Pos(0, 0, 0), mobs, new Spots(), new Places(Map.of()), null).entityId());
		assertEquals(2, Chooser.choose(List.of(a, b), List.of(), "x", new Pos(0, 0, 0), mobs, new Spots(), new Places(Map.of()), hideonleaf.id()).entityId());
	}

	@Test
	void mobNamesFromTagsAndData() {
		assertEquals("Phanpyre", MobIndex.mobName("[Lv1] 🍃10♥ Phanpyre 200/200❤"));
		assertEquals("Mountain Goat", MobIndex.mobName("Mountain Goat 5M/5M❤"));
		assertEquals("", MobIndex.mobName("[Lv100] Golden Dragon"), "a pet, not a mob");
		MobIndex idx = new MobIndex(d);
		assertEquals(glacite, idx.shardOf("Glacite Walker"));
		assertEquals(glacite, idx.shardOf("glacite walkers"));
		assertNull(idx.shardOf("Zzz Unknown"));
		assertTrue(places.islands() >= 15, "maps for most islands");
	}
}
