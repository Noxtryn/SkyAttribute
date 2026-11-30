package dev.skyattribute.assistant;

import dev.skyattribute.data.Shard;
import dev.skyattribute.data.ShardData;
import dev.skyattribute.data.ShardDataLoader;
import dev.skyattribute.planner.Goal;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/** Phase 8: Tätigkeiten ("ich will slayer machen"), Profil-/Bestandsfragen, "Did you mean" statt Sackgasse. */
class ActivityTest {
	private static ShardData data;
	private static Nlu nlu;

	record Case(String text, Nlu.Intent intent, Playbook.Pursuit pursuit, String boss, String topic) {}

	private static Case a(String t, Playbook.Pursuit p) {
		return new Case(t, Nlu.Intent.ACTIVITY_PLAN, p, null, null);
	}

	private static Case s(String t, String boss) {
		return new Case(t, Nlu.Intent.ACTIVITY_PLAN, Playbook.Pursuit.SLAYER, boss, null);
	}

	private static Case p(String t, String topic) {
		return new Case(t, Nlu.Intent.PROFILE_INFO, null, null, topic);
	}

	private static Case i(String t, Nlu.Intent intent) {
		return new Case(t, intent, null, null, null);
	}

	static final List<Case> CASES = List.of(
			// Tätigkeiten: "ich will X machen", "was brauche ich für X", "X build" (EN/DE)
			s("ich will slayer machen", null),
			s("i want to do slayers", null),
			s("slayer build", null),
			s("i want to do zombie slayer", "zombie"),
			s("ich will revenant slayer machen", "zombie"),
			s("best shards for voidgloom", "enderman"),
			s("tarantula slayer setup", "spider"),
			s("was brauche ich für sven", "wolf"),
			s("blaze slayer", "blaze"),
			s("vampire slayer build", "vampire"),
			a("best shards for mining", Playbook.Pursuit.MINING),
			a("ich will mining machen", Playbook.Pursuit.MINING),
			a("mining build", Playbook.Pursuit.MINING),
			a("was brauche ich zum minen", Playbook.Pursuit.MINING),
			a("was brauche ich zum angeln", Playbook.Pursuit.FISHING),
			a("fishing setup", Playbook.Pursuit.FISHING),
			a("i want to go fishing", Playbook.Pursuit.FISHING),
			a("farming build", Playbook.Pursuit.FARMING),
			a("ich will farmen", Playbook.Pursuit.FARMING),
			a("best attributes for the garden", Playbook.Pursuit.FARMING),
			a("foraging", Playbook.Pursuit.FORAGING),
			a("was brauche ich fürs holzfällen", Playbook.Pursuit.FORAGING),
			a("i want to do hunting", Playbook.Pursuit.HUNTING),
			a("ich will jagen", Playbook.Pursuit.HUNTING),
			a("combat build", Playbook.Pursuit.COMBAT),
			a("ich will kämpfen", Playbook.Pursuit.COMBAT),
			a("i want to do dungeons", Playbook.Pursuit.DUNGEONS),
			a("ich will dungeons machen", Playbook.Pursuit.DUNGEONS),
			a("catacombs setup", Playbook.Pursuit.DUNGEONS),
			a("mf build", Playbook.Pursuit.MAGIC_FIND),
			a("was brauche ich für loot", Playbook.Pursuit.MAGIC_FIND),
			// Profil- und Bestandsfragen
			p("what is my hunting level", "hunting"),
			p("wie hoch ist mein hunting level", "hunting"),
			p("meine slayer level", "slayer"),
			p("my slayer levels", "slayer"),
			p("what is my skyblock level", "skyblock"),
			p("how much hunter fortune do i have", "hunter_fortune"),
			p("my profile", "profile"),
			p("my skills", "skills"),
			p("what is my mining level", "mining"),
			i("wie viele newt habe ich", Nlu.Intent.STOCK_INFO),
			i("how many newt do i have", Nlu.Intent.STOCK_INFO),
			i("do i have grove", Nlu.Intent.STOCK_INFO),
			i("hab ich salamander", Nlu.Intent.STOCK_INFO),
			i("was fehlt mir noch für hunter fortune", Nlu.Intent.MISSING_FOR),
			i("what am i missing for magic find", Nlu.Intent.MISSING_FOR),
			i("what do i still need for hunter fortune", Nlu.Intent.MISSING_FOR),
			// alte Bedeutungen bleiben
			i("no dungeons", Nlu.Intent.PLAYSTYLE),
			i("keine slayer", Nlu.Intent.PLAYSTYLE),
			i("i do slayers", Nlu.Intent.PLAYSTYLE),
			i("max magic find", Nlu.Intent.GOAL_STAT),
			i("what gives magic find", Nlu.Intent.STAT_GIVERS),
			i("all hunting attributes", Nlu.Intent.GOAL_GROUP),
			i("my hunting level is 23", Nlu.Intent.SET_HUNTING_LEVEL),
			i("max farming fortune", Nlu.Intent.GOAL_STAT));

	@BeforeAll
	static void load() throws IOException {
		data = ShardDataLoader.loadBundled();
		nlu = new Nlu(data);
		// Beispiele für den Bericht
		MemoryWorld w = new MemoryWorld(data);
		w.game = new World.Game("Mango", 212, Map.of("hunting", 23, "mining", 41), Map.of("zombie", 7, "spider", 5), 145);
		w.stock.counts.put(data.byName("Newt").id(), 40);
		w.stock.levels.put(data.byName("Newt").id(), 3);
		LocalAssistant as = new LocalAssistant();
		for (String q : new String[] {"ich will slayer machen", "slayer zombie", "best shards for mining", "was brauche ich zum angeln", "farming build",
				"what is my hunting level", "meine slayer level", "wie viele newt habe ich", "was fehlt mir noch für hunter fortune", "hunter fortunee shard",
				"ich will dungeons machen", "xyzzy"}) {
			System.out.println(">>> " + q + "\n" + as.respond(q, List.of(), w, Assistant.PageContext.NONE).plainText());
		}
	}

	@Test
	void fortyMoreSentences() {
		assertTrue(CASES.size() >= 40, "at least 40 new sentences");
		StringBuilder bad = new StringBuilder();
		for (Case k : CASES) {
			Nlu.Parsed r = nlu.parse(k.text());
			boolean ok = r.intent() == k.intent() && (k.pursuit() == null || k.pursuit() == r.pursuit())
					&& (k.boss() == null || k.boss().equals(r.boss())) && (k.topic() == null || k.topic().equals(r.topic()));
			if (k.intent() == Nlu.Intent.ACTIVITY_PLAN && k.boss() == null && k.pursuit() == Playbook.Pursuit.SLAYER && r.boss() != null) ok = false;
			if (!ok) bad.append("\n  \"").append(k.text()).append("\" -> ").append(r.intent()).append(" pursuit=").append(r.pursuit()).append(" boss=")
					.append(r.boss()).append(" topic=").append(r.topic());
		}
		assertEquals("", bad.toString(), "misunderstood:" + bad);
	}

	@Test
	void slayerAsksForTheBossWithChips() {
		MemoryWorld w = new MemoryWorld(data);
		w.game = new World.Game("Mango", -1, Map.of(), Map.of("zombie", 7), -1);
		Reply r = new LocalAssistant().respond("ich will slayer machen", List.of(), w, Assistant.PageContext.NONE);
		assertEquals("ASK", r.intent());
		Reply.Actions acts = (Reply.Actions) r.blocks().stream().filter(b -> b instanceof Reply.Actions).findFirst().orElseThrow();
		assertEquals(6, acts.actions().size());
		assertEquals("Zombie (LVL 7)", acts.actions().get(0).label());
		assertEquals("slayer zombie", acts.actions().get(0).arg());
		assertNull(r.pending(), "asking changes nothing");
	}

	@Test
	void playbookFindsConditionsAndSortsByRelevance() {
		MemoryWorld w = new MemoryWorld(data);
		List<Playbook.Pick> zombie = Playbook.picks(data, w.table(), w.stock(), Playbook.Pursuit.SLAYER, Playbook.boss("zombie"));
		assertFalse(zombie.isEmpty());
		// das Beste für Zombie-Slayer hat etwas mit Undead zu tun
		assertTrue(zombie.get(0).why().toLowerCase().contains("undead") || zombie.get(0).relevance() >= 5, zombie.get(0).toString());
		assertTrue(zombie.stream().anyMatch(x -> x.why().toLowerCase().contains("undead")));
		List<Playbook.Pick> mining = Playbook.picks(data, w.table(), w.stock(), Playbook.Pursuit.MINING, null);
		assertTrue(mining.stream().anyMatch(x -> x.why().contains("Mining Fortune") || x.why().contains("Mining Speed")));
		assertTrue(mining.stream().noneMatch(x -> x.why().contains("Fishing Speed")));
		for (int k = 1; k < mining.size(); k++) assertTrue(mining.get(k - 1).relevance() >= mining.get(k).relevance());
		List<Playbook.Pick> fishing = Playbook.picks(data, w.table(), w.stock(), Playbook.Pursuit.FISHING, null);
		assertTrue(fishing.stream().anyMatch(x -> x.why().contains("Sea Creature Chance") || x.why().contains("Fishing Speed")));
	}

	@Test
	void activityOffersAddAsGoalsAndApplyWorks() {
		MemoryWorld w = new MemoryWorld(data);
		Reply r = new LocalAssistant().respond("best shards for mining", List.of(), w, Assistant.PageContext.NONE);
		assertEquals("ACTIVITY_PLAN", r.intent());
		assertNotNull(r.pending());
		assertTrue(r.pending().description().matches("Add \\d goals \\(level 10\\)"), r.pending().description());
		Object snap = Tools.apply(r.pending(), w);
		assertEquals(r.pending().calls().size(), w.profile().goals.size());
		assertTrue(w.profile().goals.stream().allMatch(g -> g.type == Goal.Type.ATTRIBUTE && g.level == 10));
		w.restore(snap);
		assertTrue(w.profile().goals.isEmpty());
	}

	@Test
	void profileAndStockAnswersUseReadValues() {
		MemoryWorld w = new MemoryWorld(data);
		LocalAssistant as = new LocalAssistant();
		Reply none = as.respond("what is my hunting level", List.of(), w, Assistant.PageContext.NONE);
		assertTrue(none.plainText().contains("not read"), none.plainText());
		w.game = new World.Game("Mango", 212, Map.of("hunting", 23), Map.of("zombie", 7), 145);
		assertTrue(as.respond("what is my hunting level", List.of(), w, Assistant.PageContext.NONE).plainText().contains("23"));
		assertTrue(as.respond("meine slayer level", List.of(), w, Assistant.PageContext.NONE).plainText().contains("LVL 7"));
		assertTrue(as.respond("how much hunter fortune do i have", List.of(), w, Assistant.PageContext.NONE).plainText().contains("145"));
		Shard newt = data.byName("Newt");
		w.stock.counts.put(newt.id(), 40);
		Reply st = as.respond("wie viele newt habe ich", List.of(), w, Assistant.PageContext.NONE);
		assertTrue(st.plainText().contains("40"), st.plainText());
		assertNull(st.pending());
		Reply miss = as.respond("was fehlt mir noch für hunter fortune", List.of(), w, Assistant.PageContext.NONE);
		assertEquals("MISSING_FOR", miss.intent());
		assertTrue(miss.plainText().contains("Hunter Fortune"));
	}

	@Test
	void neverADeadEnd() {
		MemoryWorld w = new MemoryWorld(data);
		LocalAssistant as = new LocalAssistant();
		for (String q : new String[] {"minign", "blorp", "sea creatur", "zombi stuff", "qwertz"}) {
			Reply r = as.respond(q, List.of(), w, Assistant.PageContext.NONE);
			assertNull(r.pending(), "unknown never changes anything: " + q);
			if (r.understood()) continue; // Tippfehler erkannt: auch gut
			Reply.Actions acts = (Reply.Actions) r.blocks().stream().filter(b -> b instanceof Reply.Actions).findFirst().orElseThrow();
			assertFalse(acts.actions().isEmpty(), q);
		}
		Reply dym = as.respond("minign", List.of(), w, Assistant.PageContext.NONE);
		assertTrue(dym.plainText().contains("Mining"), dym.plainText());
	}

	@Test
	void toolsListHasTheNewTools() {
		for (String n : List.of("activity_plan", "profile_info", "stock_info")) {
			assertNotNull(Tools.find(n), n);
			assertFalse(Tools.find(n).changes());
		}
	}
}
