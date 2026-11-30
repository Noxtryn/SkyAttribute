package dev.skyattribute.assistant;

import dev.skyattribute.data.ShardData;
import dev.skyattribute.data.ShardDataLoader;
import dev.skyattribute.hunt.HuntSession;
import dev.skyattribute.hunt.Milestones;
import dev.skyattribute.hunt.Trap;
import dev.skyattribute.hunt.TrapBook;
import dev.skyattribute.hunt.TrapReader;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Phase 14: der Assistent beantwortet "sind meine Fallen voll", "wie weit bin ich bei den Milestones" und "wie viele Shards pro Stunde" aus den
 * gelesenen Werten (Deutsch und Englisch), nennt ohne Werte das Menü, das man öffnen muss, und erfindet nichts. Die Regeln, nicht das Modell.
 */
class HuntAssistantTest {
	private static final long NOW = 1_700_000_000_000L, MIN = 60_000L;
	private static ShardData data;
	private static Nlu nlu;

	@BeforeAll
	static void load() throws IOException {
		data = ShardDataLoader.loadBundled();
		nlu = new Nlu(data);
	}

	private static Nlu.Intent intent(String text) {
		return nlu.parse(text).intent();
	}

	@Test
	void trapQuestionsAreRecognised() {
		for (String q : new String[] {"sind meine fallen voll", "Sind meine Fallen voll?", "wie viele fallen sind voll", "are my traps full",
				"how many traps are placed", "traps", "fallen", "trap status", "wo sind meine fallen", "which traps are ready"}) {
			assertEquals(Nlu.Intent.TRAPS, intent(q), q);
		}
	}

	@Test
	void milestoneQuestionsAreRecognised() {
		for (String q : new String[] {"wie weit bin ich bei den milestones", "how far am i with the milestones", "milestones", "meine meilensteine",
				"show my milestones", "wie weit ist david's cloak"}) {
			assertEquals(Nlu.Intent.MILESTONES, intent(q), q);
		}
	}

	@Test
	void rateQuestionsAreRecognised() {
		for (String q : new String[] {"wie viele shards pro stunde", "wie viele shards pro stunde mache ich", "how many shards per hour", "shards per hour"}) {
			assertEquals(Nlu.Intent.HUNT_RATE, intent(q), q);
		}
	}

	@Test
	void otherSentencesKeepTheirMeaning() {
		// Playstyle und Tätigkeiten bleiben, was sie waren
		for (String q : new String[] {"no traps", "keine fallen", "i want to do traps", "ohne fallen", "i dont do traps"}) {
			assertNotEquals(Nlu.Intent.TRAPS, intent(q), q);
		}
		// eine Zahl pro Stunde für einen Shard ist weiter kein Fang-Satz der Sitzung
		for (String q : new String[] {"how do i get newt", "i have 40 newt", "max hunter fortune", "how long for hunter fortune", "whats next", "help"}) {
			assertFalse(intent(q) == Nlu.Intent.TRAPS || intent(q) == Nlu.Intent.MILESTONES || intent(q) == Nlu.Intent.HUNT_RATE, q);
		}
	}

	// ------------------------------------------------------------------ Antworten

	private static World.Hunt huntWithData() {
		TrapBook b = new TrapBook();
		b.placed(new TrapReader.Placed(1, 5), "Galatea", true, 10, 64, 20, NOW - 30 * MIN);
		b.placed(new TrapReader.Placed(2, 5), "Galatea", true, 14, 64, 22, NOW - 20 * MIN);
		b.placed(new TrapReader.Placed(3, 5), "Galatea", true, 18, 64, 25, NOW - 10 * MIN);
		b.tab(TrapReader.tab(List.of("Full Traps: #2")), "Galatea", NOW - 5 * MIN);
		List<Milestones.Row> rows = List.of(new Milestones.Row("Attribute Menu", true, 0, 0, 0, 100),
				new Milestones.Row("Attribute Stacks", false, 27, 2666, 3000, 88.9), new Milestones.Row("Trap Hunts", false, 26, 75, 80, 93.8));
		HuntSession s = new HuntSession();
		for (int i = 0; i <= 10; i++) s.caught("Galatea", 1, NOW - 60 * MIN + i * MIN);
		Map<String, HuntSession.Part> isl = new LinkedHashMap<>(s.islands());
		return new World.Hunt(true, "Galatea", b.active(), b.max(), NOW - 8 * MIN, NOW - 5 * MIN, rows, NOW - 2 * 60 * MIN, s.total(), isl, NOW);
	}

	private static String ask(String q, World.Hunt h) {
		MemoryWorld w = new MemoryWorld(data);
		w.hunt = h;
		return new LocalAssistant().respond(q, List.of(), w, Assistant.PageContext.NONE).plainText();
	}

	@Test
	void trapsFromReadValuesEnglish() {
		String a = ask("are my traps full", huntWithData());
		assertTrue(a.contains("3 of 5"), a);
		assertTrue(a.contains("1 of them full"), a);
		assertTrue(a.contains("#2"), a);
		assertTrue(a.contains("Galatea"), a);
		assertTrue(a.contains("full"), a);
		assertTrue(a.contains("press J"), a);
		assertFalse(a.contains("%s"), a);
	}

	@Test
	void trapsFromReadValuesGerman() {
		String a = ask("sind meine fallen voll", huntWithData());
		assertTrue(a.contains("3 von 5"), a);
		assertTrue(a.contains("voll"), a);
		assertTrue(a.contains("Galatea"), a);
		assertTrue(a.contains("Taste J"), a);
	}

	@Test
	void theHuntLineCountIsInTheAnswer() {
		// fünf liegen, die HUNT-Zeile sagt "4 caught something": die Zahl zählt, Nummern werden nicht geraten; der Klick-Hinweis steht dabei
		TrapBook b = new TrapBook();
		for (int i = 1; i <= 5; i++) b.placed(new TrapReader.Placed(i, 5), "Galatea", true, i, 64, 0, NOW - (40 - i) * MIN);
		b.hunt(4, NOW - MIN);
		World.Hunt h = new World.Hunt(true, "Galatea", b.active(), b.max(), 0, NOW - 2 * MIN, List.of(), 0, HuntSession.Part.ZERO, Map.of(), NOW,
				b.huntCount());
		String en = ask("are my traps full", h);
		assertTrue(en.contains("4 of them full"), en);
		assertTrue(en.contains("HUNT line"), en);
		assertTrue(en.contains("never clicks"), en);
		assertFalse(en.contains("press J"), "no single full trap known, no guide: " + en);
		String de = ask("sind meine fallen voll", h);
		assertTrue(de.contains("HUNT-Zeile"), de);
		assertTrue(de.contains("klickt sie nie"), de);
	}

	@Test
	void trapsWithoutValuesSayWhichMenuToOpen() {
		String a = ask("are my traps full", World.Hunt.NONE);
		assertTrue(a.contains("Hunting Toolkit"), a);
		assertTrue(a.toLowerCase().contains("not read"), a);
		String de = ask("sind meine fallen voll", World.Hunt.NONE);
		assertTrue(de.contains("Hunting Toolkit"), de);
		assertTrue(de.contains("nicht gelesen"), de);
		// Profil bekannt, aber nichts platziert gesehen: keine Falle erfinden
		World.Hunt empty = new World.Hunt(true, "Galatea", List.of(), 0, NOW, 0, List.of(), 0, HuntSession.Part.ZERO, Map.of(), NOW);
		assertTrue(ask("are my traps full", empty).contains("No trap is placed"));
	}

	@Test
	void milestonesFromReadValues() {
		String a = ask("how far am i with the milestones", huntWithData());
		assertTrue(a.contains("Attribute Stacks"), a);
		assertTrue(a.contains("XXVII"), a);
		assertTrue(a.contains("2,666 / 3,000"), a);
		assertTrue(a.contains("88.9"), a);
		assertTrue(a.contains("Max"), a);
		assertTrue(a.contains("2 h 00 min ago"), a);
		assertTrue(a.contains("I do not predict"), a);
		String de = ask("wie weit bin ich bei den milestones", huntWithData());
		assertTrue(de.contains("David's Cloak"), de);
		assertTrue(de.contains("2,666 / 3,000"), de);
		assertTrue(de.contains("gelesen"), de);
	}

	@Test
	void milestonesWithoutValues() {
		String a = ask("how far am i with my milestones", World.Hunt.NONE);
		assertTrue(a.contains("David's Cloak"), a);
		assertTrue(a.contains("not read"), a);
		String de = ask("wie weit bin ich bei den milestones", World.Hunt.NONE);
		assertTrue(de.contains("David's Cloak"), de);
		assertTrue(de.contains("nicht gelesen"), de);
	}

	@Test
	void rateFromSession() {
		String a = ask("how many shards per hour", huntWithData());
		assertTrue(a.contains("11 shards"), a);
		assertTrue(a.contains("10 min"), a);
		assertTrue(a.contains("60/h"), a);
		String de = ask("wie viele shards pro stunde", huntWithData());
		assertTrue(de.contains("11 Shards"), de);
		assertTrue(de.contains("60/h"), de);
		assertTrue(de.contains("aktiver Jagd"), de);
	}

	@Test
	void rateWithoutCatchesOrNotMeasured() {
		String none = ask("how many shards per hour do i get", World.Hunt.NONE);
		assertTrue(none.contains("No catch this session"), none);
		HuntSession s = new HuntSession();
		s.caught("Galatea", 1, NOW);
		s.caught("Galatea", 1, NOW + 20_000);
		World.Hunt h = new World.Hunt(true, "Galatea", List.of(), 0, 0, 0, List.of(), 0, s.total(), s.islands(), NOW + 30_000);
		String few = ask("how many shards per hour do i get", h);
		assertTrue(few.contains("2 shards so far"), few);
		assertFalse(few.contains("/h"), few); // keine Rate erfunden, solange zu wenig gemessen ist
		String fewDe = ask("wie viele shards pro stunde", h);
		assertTrue(fewDe.contains("bisher 2 Shards"), fewDe);
	}

	@Test
	void trapRowsNeverClaimAFullStateTheGameDidNotSay() {
		TrapBook b = new TrapBook();
		b.placed(new TrapReader.Placed(1, 5), "Galatea", true, 0, 64, 0, NOW - 3 * MIN);
		World.Hunt h = new World.Hunt(true, "Galatea", b.active(), b.max(), 0, 0, List.of(), 0, HuntSession.Part.ZERO, Map.of(), NOW);
		String a = ask("are my traps full", h);
		assertTrue(a.contains("none is full yet"), a);
		for (Trap t : h.traps()) assertFalse(t.full());
		assertTrue(a.contains("placed 3 min ago"), a);
	}
}
