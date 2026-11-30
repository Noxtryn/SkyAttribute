package dev.skyattribute.data;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Abfrage-Logik der Shards-Seite (Suche, Alias, Filter, Sortierung). */
class ShardQueryTest {
	private static ShardData data;

	@BeforeAll
	static void load() throws IOException {
		data = ShardDataLoader.loadBundled();
	}

	private static Set<String> ids(List<Shard> l) {
		return Set.copyOf(l.stream().map(Shard::id).toList());
	}

	@Test
	void hunterFortuneAlias() {
		ShardQuery q = new ShardQuery();
		q.text = "hunter fortune";
		Set<String> hits = ids(q.run(data, Set.of()));
		for (String name : new String[] {"Newt", "Salamander", "Lizard King", "Megalith", "Leviathan"}) {
			assertTrue(hits.contains(data.byName(name).id()), name + " in " + hits);
		}
		List<ShardQuery.StatEntry> byStat = ShardQuery.byStat(data, "Hunter Fortune");
		assertEquals(5, byStat.size(), "givers of Hunting Fortune");
	}

	@Test
	void legendaryFilter() {
		ShardQuery q = new ShardQuery();
		q.rarities.add(Rarity.LEGENDARY);
		assertEquals(48, q.run(data, Set.of()).size());
	}

	@Test
	void idFindsExactlyOne() {
		ShardQuery q = new ShardQuery();
		for (String id : new String[] {"C1", "r6", "L29", "U8"}) {
			q.text = id;
			List<Shard> r = q.run(data, Set.of());
			assertEquals(1, r.size(), "search " + id);
			assertEquals(id.toUpperCase(), r.get(0).id());
		}
	}

	@Test
	void wordsNarrowDown() {
		ShardQuery q = new ShardQuery();
		q.text = "fortune";
		int broad = q.run(data, Set.of()).size();
		q.text = "fortune water";
		int narrow = q.run(data, Set.of()).size();
		assertTrue(narrow > 0 && narrow < broad, broad + " -> " + narrow);
	}

	@Test
	void sortingAndFilters() {
		ShardQuery q = new ShardQuery();
		q.sort = ShardQuery.Sort.NAME;
		List<Shard> byName = q.run(data, Set.of());
		for (int i = 1; i < byName.size(); i++) assertTrue(byName.get(i - 1).name().compareToIgnoreCase(byName.get(i).name()) <= 0);
		q.sort = ShardQuery.Sort.ID;
		List<Shard> byId = q.run(data, Set.of());
		assertEquals("C1", byId.get(0).id());
		assertEquals("C2", byId.get(1).id());

		q.availability = ShardQuery.Availability.FUSION_ONLY;
		int fusion = q.run(data, Set.of()).size();
		q.availability = ShardQuery.Availability.DIRECT;
		int direct = q.run(data, Set.of()).size();
		assertEquals(data.size(), fusion + direct);

		q.availability = ShardQuery.Availability.ANY;
		q.favoritesOnly = true;
		assertEquals(2, q.run(data, Set.of("C1", "L29")).size());
		q.clearFilters();
		assertEquals(data.size(), q.run(data, Set.of()).size());
	}

	@Test
	void abilitiesAreTextEffects() {
		List<Shard> all = ShardQuery.abilities(data, "");
		assertTrue(all.size() > 100);
		assertTrue(ShardQuery.abilities(data, "sacks").stream().anyMatch(s -> s.name().equals("Hideonsack")));
	}
}
