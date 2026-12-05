package dev.skyattribute.assistant;

import dev.skyattribute.data.Recipes;
import dev.skyattribute.data.Shard;
import dev.skyattribute.data.ShardData;
import dev.skyattribute.data.ShardDataLoader;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.util.List;
import java.util.Locale;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * "Wie bekomme ich diesen Shard: X?" (5.12.2026, the question SkyGlass's shard list asks): the shard is found, the answer says where you
 * stand (what the next level and level 10 still need), what your stock already fuses into it, the fusions that make it and never buying.
 */
class HowGetTest {
	private static ShardData data;

	@BeforeAll
	static void load() throws IOException {
		data = ShardDataLoader.loadBundled();
	}

	@BeforeEach
	void auto() {
		Lang.setting = Lang.AUTO;
	}

	private static String ask(MemoryWorld w, String q) {
		Reply r = new LocalAssistant().respond(q, List.of(), w, Assistant.PageContext.NONE);
		assertEquals("HOW_GET", r.intent(), r.plainText());
		return r.plainText();
	}

	@Test
	void theQuestionOfTheShardListFindsTheShard() {
		Nlu nlu = new Nlu(data);
		for (String name : new String[] {"Grove", "Glacite Walker", "Newt"}) {
			Nlu.Parsed p = nlu.parse("Wie bekomme ich diesen Shard: " + name + "?");
			assertEquals(Nlu.Intent.HOW_GET, p.intent(), name);
			assertNotNull(p.shard(), name);
			assertEquals(name, p.shard().name());
		}
	}

	@Test
	void saysWhatTheNextLevelAndLevelTenStillNeed() {
		MemoryWorld w = new MemoryWorld(data);
		Shard grove = data.byName("Grove"); // common: 1, 3, 5, 6, 7, 8, 10, 14, 18, 24
		w.stock().setCount(grove.id(), 2);
		w.stock().setLevel(grove.id(), 2);
		String a = ask(w, "Wie bekomme ich diesen Shard: Grove?");
		assertTrue(a.contains("Für Level 3 fehlen 3"), a); // 5 - 2
		assertTrue(a.contains("bis Level 10 insgesamt 90"), a); // 92 - 2
		assertTrue(a.contains("Ironman"), a);
		assertFalse(a.toLowerCase(Locale.ROOT).contains("kauf"), a);
	}

	@Test
	void enoughForTheNextLevelSaysSyphon() {
		MemoryWorld w = new MemoryWorld(data);
		Shard grove = data.byName("Grove");
		w.stock().setCount(grove.id(), 5);
		w.stock().setLevel(grove.id(), 2);
		String a = ask(w, "wie bekomme ich grove");
		assertTrue(a.contains("genug für Level 3"), a);
		w.stock().setLevel(grove.id(), 10);
		assertTrue(ask(w, "wie bekomme ich grove").contains("schon auf Level 10"));
	}

	@Test
	void showsTheFusionsAndWhatTheStockAllowsNow() {
		MemoryWorld w = new MemoryWorld(data);
		Shard grove = data.byName("Grove");
		Recipes.Recipe r = null;
		for (Recipes.Recipe x : data.recipes().producing(grove.index())) {
			if (x.a() != grove.index() && x.b() != grove.index() && x.a() != x.b()) {
				r = x;
				break;
			}
		}
		assertNotNull(r, "a fusion makes Grove");
		Shard a = data.get(r.a()), b = data.get(r.b());
		w.stock().setCount(a.id(), 2 * a.fuseAmount());
		w.stock().setCount(b.id(), 2 * b.fuseAmount());
		assertEquals(2, LocalAssistant.fusionsNow(w.stock(), a, b));
		String ans = ask(w, "how do i get grove");
		assertTrue(ans.contains("Fusions that make Grove"), ans);
		assertTrue(ans.contains("Right now your stock fuses into " + 2 * r.amount() + " × Grove"), ans);
		List<LocalAssistant.Recipe> list = LocalAssistant.recipes(w, grove, 4);
		assertEquals(2, list.get(0).now(), "what the stock allows comes first");
		assertTrue(list.size() <= 4);
	}

	@Test
	void aShardYouNeverHadSaysWhatUnlocksIt() {
		MemoryWorld w = new MemoryWorld(data);
		String a = ask(w, "how do i get glacite walker");
		assertTrue(a.startsWith("You have no Glacite Walker yet"), a);
		assertFalse(a.toLowerCase(Locale.ROOT).contains("buy"), a);
	}
}
