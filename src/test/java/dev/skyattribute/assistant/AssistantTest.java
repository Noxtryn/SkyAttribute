package dev.skyattribute.assistant;

import dev.skyattribute.data.ShardData;
import dev.skyattribute.data.ShardDataLoader;
import dev.skyattribute.data.Source;
import dev.skyattribute.planner.Goal;
import dev.skyattribute.planner.PlanCode;
import dev.skyattribute.planner.PlanProfile;
import dev.skyattribute.planner.Templates;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Lokaler Assistent: Absichten, Tippfehler, Rückfrage, Apply/Undo, nichts ändern bei Unverstandenem, Plan-Code. */
class AssistantTest {
	private static ShardData data;
	private static Nlu nlu;

	@BeforeAll
	static void load() throws IOException {
		data = ShardDataLoader.loadBundled();
		nlu = new Nlu(data);
		// Beispiele für den Bericht
		MemoryWorld w = new MemoryWorld(data);
		LocalAssistant a = new LocalAssistant();
		w.addGoal(Goal.stat("Hunting Fortune", 10));
		for (String q : new String[] {"max hunter fortune", "basilisk to 10", "i need 64 glacite walker", "how do i get hideonleef", "wo gibt es newt",
				"what gives magic find", "grove + salamander", "i have 40 newt", "what's next?", "no dungeons", "how do i get phan", "make me a sandwich"}) {
			System.out.println(">>> " + q + "\n" + a.respond(q, List.of(), w, Assistant.PageContext.NONE).plainText());
		}
	}

	/** Satz, erwartete Absicht, erwarteter Shard (Name oder null), Stat, Zahl, Level. */
	record Case(String text, Nlu.Intent intent, String shard, String stat, Integer number, Integer level) {}

	private static Case c(String t, Nlu.Intent i, String shard, String stat, Integer n, Integer l) {
		return new Case(t, i, shard, stat, n, l);
	}

	static final List<Case> CASES = List.of(
			// Ziele
			c("max hunter fortune", Nlu.Intent.GOAL_STAT, null, "Hunting Fortune", null, null),
			c("Max Magic Find please", Nlu.Intent.GOAL_STAT, null, "Magic Find", null, null),
			c("maximiere magic find", Nlu.Intent.GOAL_STAT, null, "Magic Find", null, null),
			c("i want strength to level 5", Nlu.Intent.GOAL_STAT, null, "Strength", null, 5),
			c("basilisk to 10", Nlu.Intent.GOAL_ATTRIBUTE, "Basilisk", null, null, 10),
			c("megalith auf 8", Nlu.Intent.GOAL_ATTRIBUTE, "Megalith", null, null, 8),
			c("max newt", Nlu.Intent.GOAL_ATTRIBUTE, "Newt", null, null, null),
			c("i need basilisk level 7", Nlu.Intent.GOAL_ATTRIBUTE, "Basilisk", null, null, 7),
			c("i need 64 glacite walker", Nlu.Intent.GOAL_AMOUNT, "Glacite Walker", null, 64, null),
			c("ich brauche 20 newt", Nlu.Intent.GOAL_AMOUNT, "Newt", null, 20, null),
			c("all legendary attributes", Nlu.Intent.GOAL_GROUP, null, null, null, null),
			c("alle epic attribute", Nlu.Intent.GOAL_GROUP, null, null, null, null),
			c("all hunting attributes", Nlu.Intent.GOAL_GROUP, null, null, null, null),
			// Fragen
			c("how do i get basilisk", Nlu.Intent.HOW_GET, "Basilisk", null, null, null),
			c("how do i get glacite walkr", Nlu.Intent.HOW_GET, "Glacite Walker", null, null, null),
			c("how can I get hideonleef?", Nlu.Intent.HOW_GET, "Hideonleaf", null, null, null),
			c("wie bekomme ich salamander", Nlu.Intent.HOW_GET, "Salamander", null, null, null),
			c("where is tadgang", Nlu.Intent.WHERE, "Tadgang", null, null, null),
			c("where do i find verdant", Nlu.Intent.WHERE, "Verdant", null, null, null),
			c("wo gibt es newt", Nlu.Intent.WHERE, "Newt", null, null, null),
			c("what gives hunter fortune", Nlu.Intent.STAT_GIVERS, null, "Hunting Fortune", null, null),
			c("which shards give magic find", Nlu.Intent.STAT_GIVERS, null, "Magic Find", null, null),
			c("was gibt strength", Nlu.Intent.STAT_GIVERS, null, "Strength", null, null),
			c("grove + salamander", Nlu.Intent.COMBINE, "Grove", null, null, null),
			c("what does newt and coralot make", Nlu.Intent.COMBINE, "Newt", null, null, null),
			c("what is megalith", Nlu.Intent.WHAT_IS, "Megalith", null, null, null),
			c("was ist chameleon", Nlu.Intent.WHAT_IS, "Chameleon", null, null, null),
			c("lizard king", Nlu.Intent.WHAT_IS, "Lizard King", null, null, null),
			c("what can i do now", Nlu.Intent.NOW, null, null, null, null),
			c("was kann ich jetzt tun", Nlu.Intent.NOW, null, null, null, null),
			c("what's next?", Nlu.Intent.NEXT, null, null, null, null),
			c("was soll ich als nächstes machen", Nlu.Intent.NEXT, null, null, null, null),
			c("how long will my plan take", Nlu.Intent.DURATION, null, null, null, null),
			c("wie lange dauert mein plan", Nlu.Intent.DURATION, null, null, null, null),
			c("why is primordial not reachable", Nlu.Intent.WHY, "Primordial", null, null, null),
			// Eintragen
			c("i have 40 newt", Nlu.Intent.SET_STOCK, "Newt", null, 40, null),
			c("ich habe 12 grove", Nlu.Intent.SET_STOCK, "Grove", null, 12, null),
			c("newt level 5", Nlu.Intent.SET_LEVEL, "Newt", null, null, 5),
			c("my megalith is level 3", Nlu.Intent.SET_LEVEL, "Megalith", null, null, 3),
			c("hunter fortune 250", Nlu.Intent.SET_HUNTER_FORTUNE, null, "Hunting Fortune", 250, null),
			c("my hunter fortune is 120", Nlu.Intent.SET_HUNTER_FORTUNE, null, "Hunting Fortune", 120, null),
			c("hunting level 32", Nlu.Intent.SET_HUNTING_LEVEL, null, null, null, 32),
			c("no dungeons", Nlu.Intent.PLAYSTYLE, null, null, null, null),
			c("keine kuudra", Nlu.Intent.PLAYSTYLE, null, null, null, null),
			c("i do slayers", Nlu.Intent.PLAYSTYLE, null, null, null, null),
			// Verwalten
			c("pause max hunter fortune", Nlu.Intent.PAUSE_GOAL, null, "Hunting Fortune", null, null),
			c("delete basilisk goal", Nlu.Intent.DELETE_GOAL, "Basilisk", null, null, null),
			c("new profile Dungeons", Nlu.Intent.PROFILE_CREATE, null, null, null, null),
			c("switch to profile Main goals", Nlu.Intent.PROFILE_SWITCH, null, null, null, null),
			c("rename profile to Hunter", Nlu.Intent.PROFILE_RENAME, null, null, null, null),
			c("help", Nlu.Intent.HELP, null, null, null, null),
			c("make me a sandwich", Nlu.Intent.UNKNOWN, null, null, null, null));

	@Test
	void sentencesGiveTheRightIntent() {
		assertTrue(CASES.size() >= 40);
		StringBuilder bad = new StringBuilder();
		for (Case k : CASES) {
			Nlu.Parsed p = nlu.parse(k.text());
			String got = p.intent() + " shard=" + (p.shard() == null ? null : p.shard().name()) + " stat=" + p.stat() + " n=" + p.number() + " l=" + p.level();
			boolean ok = p.intent() == k.intent()
					&& (k.shard() == null || (p.shard() != null && p.shard().name().equals(k.shard())))
					&& (k.stat() == null || k.stat().equalsIgnoreCase(p.stat()))
					&& (k.number() == null || k.number().equals(p.number()))
					&& (k.level() == null || k.level().equals(p.level()));
			if (!ok) bad.append("\n  \"").append(k.text()).append("\" -> ").append(got);
		}
		assertEquals("", bad.toString(), "misunderstood:" + bad);
	}

	@Test
	void entitiesOfSpecialSentences() {
		Nlu.Parsed p = nlu.parse("no dungeons");
		assertEquals(Source.Activity.DUNGEON, p.activity());
		assertFalse(p.enable());
		assertTrue(nlu.parse("i do slayers").enable());
		assertEquals("rarity:LEGENDARY", nlu.parse("all legendary attributes").group());
		assertEquals("Dungeons", nlu.parse("new profile Dungeons").name());
		Nlu.Parsed comb = nlu.parse("grove + salamander");
		assertEquals(2, comb.shards().size());
		assertEquals("Salamander", comb.shards().get(1).name());
	}

	@Test
	void typosAndAmbiguity() {
		assertEquals("Glacite Walker", nlu.parse("glacite walkr").shard().name());
		assertEquals("Hideonleaf", nlu.parse("hideonleef").shard().name());
		assertEquals("Salamander", nlu.parse("salamandr").shard().name());
		Nlu.Parsed amb = nlu.parse("how do i get phan");
		assertTrue(amb.shards().isEmpty());
		assertTrue(amb.ambiguous().size() >= 2, "ambiguous candidates: " + amb.ambiguous());
		Reply r = new LocalAssistant().respond("how do i get phan", List.of(), new MemoryWorld(data), Assistant.PageContext.NONE);
		assertEquals("ASK", r.intent());
		assertNull(r.pending());
	}

	@Test
	void applyAndUndo() {
		MemoryWorld w = new MemoryWorld(data);
		LocalAssistant a = new LocalAssistant();
		Reply r = a.respond("max hunter fortune", List.of(), w, Assistant.PageContext.NONE);
		assertNotNull(r.pending());
		assertTrue(w.profile().goals.isEmpty(), "nothing changes before Apply");
		Object undo = Tools.apply(r.pending(), w);
		assertEquals(1, w.profile().goals.size());
		Goal g = w.profile().goals.get(0);
		Goal template = Templates.all(data).stream().filter(t -> t.name().equals("Max Hunter Fortune")).findFirst().orElseThrow().make().get();
		assertEquals(template.type, g.type);
		assertEquals(template.key, g.key);
		assertEquals(template.level, g.level);
		w.restore(undo);
		assertTrue(w.profile().goals.isEmpty(), "undo restores the old state");

		Reply st = a.respond("i have 40 newt", List.of(), w, Assistant.PageContext.NONE);
		Object u2 = Tools.apply(st.pending(), w);
		assertEquals(40, w.stock().count("C35"));
		w.restore(u2);
		assertEquals(0, w.stock().count("C35"));
	}

	@Test
	void unknownInputNeverChanges() {
		MemoryWorld w = new MemoryWorld(data);
		LocalAssistant a = new LocalAssistant();
		String before = w.profile().toJson();
		for (String q : new String[] {"make me a sandwich", "asdfgh", "", "what is", "how do i get", "i have", "123", "please do something"}) {
			Reply r = a.respond(q, List.of(), w, Assistant.PageContext.NONE);
			assertNull(r.pending(), "no change for \"" + q + "\"");
		}
		assertEquals(before, w.profile().toJson());
		assertEquals(0, w.stock.counts.size());
	}

	@Test
	void planCodeRoundTrip() throws Exception {
		PlanProfile p = new PlanProfile("Hunter");
		p.goals.add(Goal.stat("Hunting Fortune", 10));
		p.goals.add(Goal.amount("C1", 12));
		p.hunterFortune = 200;
		p.pins.put("C1", new PlanProfile.PinSpec(false, "C2", "U3", 1));
		String code = PlanCode.encode(p);
		assertTrue(code.startsWith("SKA1:"));
		PlanProfile back = PlanCode.decode(code);
		assertEquals(p.toJson(), back.toJson());
		assertThrows(PlanCode.BadCode.class, () -> PlanCode.decode("hello"));
		assertThrows(PlanCode.BadCode.class, () -> PlanCode.decode("SKA1:!!!"));
		assertThrows(PlanCode.BadCode.class, () -> PlanCode.decode(code.substring(0, code.length() / 2)));
		assertThrows(PlanCode.BadCode.class, () -> PlanCode.decode("SKA9:" + code.substring(5)));
	}

	@Test
	void hintsAtMostThree() {
		MemoryWorld w = new MemoryWorld(data);
		w.addGoal(Goal.attribute("U8", 10));
		w.stock.set("U8", 64);
		var r = Tools.planResult(w);
		var h = Hints.compute(r, java.util.Set.of());
		assertTrue(h.size() <= 3 && !h.isEmpty(), "hints: " + h);
		assertTrue(Hints.compute(r, java.util.Set.of(h.get(0).key())).stream().noneMatch(x -> x.key().equals(h.get(0).key())));
	}
}
