package dev.skyattribute.data;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Sichert die gebündelten Shard-Daten ab (laufen bei gradlew build, ohne Minecraft). */
class ShardDataTest {
	private static ShardData data;
	private static long loadMs;

	@BeforeAll
	static void load() throws IOException {
		long c = System.nanoTime();
		ShardDataLoader.loadBundled(); // kalt: mit Klassenladen
		long coldMs = (System.nanoTime() - c) / 1_000_000;
		long t = System.nanoTime();
		data = ShardDataLoader.loadBundled();
		loadMs = (System.nanoTime() - t) / 1_000_000;
		long size = 0;
		for (String p : new String[] {ShardDataLoader.SHARDS, ShardDataLoader.RECIPES}) {
			try (InputStream in = ShardDataLoader.class.getResourceAsStream(p)) {
				size += in.readAllBytes().length;
			}
		}
		System.out.println("[SkyAttribute data] shards=" + data.size() + " recipes=" + data.recipes().size()
				+ " stats=" + data.statIndex().size() + " load cold=" + coldMs + "ms warm=" + loadMs + "ms size=" + size + " bytes");
	}

	@Test
	void idsAreUnique() {
		Set<String> ids = new HashSet<>(), names = new HashSet<>(), bazaar = new HashSet<>();
		for (Shard s : data.all()) {
			assertTrue(ids.add(s.id()), "duplicate id " + s.id());
			assertTrue(names.add(s.name()), "duplicate name " + s.name());
			assertTrue(bazaar.add(s.bazaarId()), "duplicate bazaar id " + s.bazaarId());
			assertEquals(s.rarity().letter, s.id().charAt(0), "id letter matches rarity: " + s);
		}
		assertEquals(325, data.size(), "expected 325 shards (update test after a game update)");
	}

	@Test
	void everyRarityHasShards() {
		for (Rarity r : Rarity.values()) {
			assertTrue(data.all().stream().anyMatch(s -> s.rarity() == r), "no shard of " + r);
		}
	}

	@Test
	void recipesPointToExistingShards() {
		Recipes rec = data.recipes();
		assertTrue(rec.size() > 100_000, "recipes: " + rec.size());
		int n = data.size();
		for (int r = 0; r < n; r++) {
			for (Recipes.Recipe x : rec.producing(r)) {
				assertTrue(x.a() >= 0 && x.a() < n && x.b() >= 0 && x.b() < n);
				assertTrue(x.amount() >= 1);
			}
		}
		for (Shard s : data.all()) {
			if (s.idResult() != -1) assertNotNull(data.get(s.idResult()), "idResult of " + s);
			for (int c : s.chameleonResults()) assertNotNull(data.get(c), "chameleon result of " + s);
		}
	}

	@Test
	void bothDirectionsAgree() {
		Shard grove = data.byId("C1");
		int producing = 0;
		for (int r = 0; r < data.size(); r++) {
			for (Recipes.Recipe x : data.recipes().producing(r)) if (x.a() == grove.index() || x.b() == grove.index()) producing++;
		}
		assertEquals(producing, data.recipes().usesCount(grove.index()));
	}

	@Test
	void everyShardHasTextureEffectAndSource() {
		for (Shard s : data.all()) {
			Shard.Texture t = s.texture();
			assertNotNull(t, "texture " + s);
			if (t.kind() == Shard.Texture.Kind.SKULL) {
				assertTrue(t.value() != null && t.value().length() > 50, "skin " + s);
				assertNotNull(t.skullId(), "skull id " + s);
			} else {
				assertNotNull(t.model(), "item model " + s);
			}
			assertFalse(s.effectText().isBlank(), "effect text " + s);
			assertTrue(!s.sources().isEmpty() || s.fusionOnly(), "source or fusion-only " + s);
		}
	}

	@Test
	void levelSums() {
		assertEquals(96, data.shardsForLevel(Rarity.COMMON, 10));
		assertEquals(64, data.shardsForLevel(Rarity.UNCOMMON, 10));
		assertEquals(48, data.shardsForLevel(Rarity.RARE, 10));
		assertEquals(32, data.shardsForLevel(Rarity.EPIC, 10));
		assertEquals(24, data.shardsForLevel(Rarity.LEGENDARY, 10));
		assertEquals(10, data.levelTable(Rarity.RARE).length);
	}

	@Test
	void knownFacts() {
		Shard cham = data.byName("Chameleon");
		assertEquals("L4", cham.id());
		assertEquals(1, cham.fuseAmount());
		assertFalse(cham.syphonable(), "Chameleon cannot be syphoned (NEU unconsumable_attributes)");

		Shard grove = data.byName("Grove");
		assertEquals("C1", grove.id());
		assertTrue(grove.families().contains("Elemental"));
		assertEquals(2, grove.fuseAmount());

		Shard gw = data.byName("Glacite Walker");
		assertEquals("R6", gw.id());
		assertEquals(Category.COMBAT, gw.category());

		// Hunter Fortune heißt in den Daten "Hunting Fortune"
		List<String> givers = data.withStat("Hunting Fortune").stream().map(Shard::id).toList();
		for (String id : new String[] {"C35", "U8", "R8", "L29"}) assertTrue(givers.contains(id), id + " gives Hunting Fortune: " + givers);
		assertEquals("Newt", data.byId("C35").name());
		assertEquals("Salamander", data.byId("U8").name());
		assertEquals("Lizard King", data.byId("R8").name());
		assertEquals("Megalith", data.byId("L29").name());
	}

	@Test
	void effectAssumption() {
		// ANNAHME (ungeprüft): Wert je Level = Level x Wert auf Level 1
		Effect e = data.byId("L29").effects().get(0);
		assertEquals("Hunting Fortune", e.stat());
		assertEquals(1, e.level1(), 1e-9);
		assertEquals(10, e.level10(), 1e-9);
		assertEquals(5, e.valueAt(5), 1e-9);
		for (Shard s : data.all()) {
			for (Effect x : s.effects()) {
				if (x.scaling() == Effect.Scaling.LINEAR) assertEquals(x.level1() * 10, x.level10(), 1e-6, "linear " + s);
			}
		}
	}

	@Test
	void searchFindsByNameStatAndFamily() {
		assertEquals("Grove", data.search("grove").get(0).name());
		assertTrue(data.search("hunting fortune").stream().anyMatch(s -> s.id().equals("L29")));
		assertTrue(data.search("elemental").stream().anyMatch(s -> s.id().equals("C1")));
		assertEquals("R6", data.search("R6").get(0).id());
		assertEquals(data.size(), data.search("").size());
	}

	@Test
	void sourcesAndIslands() {
		Shard grove = data.byId("C1");
		assertTrue(grove.fusionOnly(), "Grove only by fusion");
		long withIsland = data.all().stream().flatMap(s -> s.sources().stream()).filter(Source::hasIsland).count();
		assertTrue(withIsland > 100, "sources with island: " + withIsland);
		assertTrue(data.islandIndex().containsKey("Galatea"));
	}

	@Test
	void loadsQuickly() {
		assertTrue(loadMs < 3000, "load took " + loadMs + " ms");
	}
}
