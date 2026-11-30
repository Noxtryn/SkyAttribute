package dev.skyattribute.hunt;

import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Phase 15: die Fallen-Zeilen, wie das Spiel sie schreibt. Echt (learn-Ordner der Nebula-Instanz, 29.11.2026): die HUNT-Zeile von 10:29 und
 * das Tab-Widget "Shard Traps" ("Trap 1: Empty", um 06:03 fünf Zeilen, um 10:31 eine). Laut Wiki (Seite "Huntraps", nur die Fakten):
 * "[Click here to collect them.]", die Aufheben-Zeile und die Platzier-Form "(#/5 traps placed)".
 */
class HuntLinesTest {
	private static final long T0 = 1_700_000_000_000L;
	private static final long MIN = 60_000L;

	/** Wörtlich aus chat-d881ba0e.txt (29.11.2026 10:29), mit den Farbcodes des Spiels. */
	private static final String HUNT_REAL = "§6HUNT §e- §a4 §eof your §6Hunting Traps §ecaught something!";
	private static final String PICKUP = "You also picked up the trap and it got sent to your Hunting Toolkit!";

	// ------------------------------------------------------------------ Zeilen

	@Test
	void theRealHuntLineNamesHowManyAreFull() {
		assertEquals(4, TrapReader.hunt(HUNT_REAL));
		assertEquals(4, TrapReader.hunt("HUNT - 4 of your Hunting Traps caught something! [Click here to collect them.]"), "with the click text in one line");
		assertEquals(1, TrapReader.hunt("HUNT - 1 of your Hunting Traps caught something!"));
		assertEquals(1, TrapReader.hunt("HUNT - Your Hunting Trap caught something!"), "without a number: one");
		assertEquals(-1, TrapReader.hunt("You placed a Trap near a Shard location! (1/5 Hunting Traps placed)"));
		assertEquals(-1, TrapReader.hunt("Hunting Traps can be placed near the spawn location of a Shard"));
		assertFalse(TrapReader.looksLikeTrapLine(HUNT_REAL), "understood: no learn file any more");
	}

	@Test
	void collectHintAndPickupLine() {
		assertTrue(TrapReader.collectHint("[Click here to collect them.]"));
		assertTrue(TrapReader.collectHint("§e[Click here to collect them.]"));
		assertTrue(TrapReader.pickedUp(PICKUP));
		assertTrue(TrapReader.pickedUp("§aYou also picked up the trap and it got sent to your Hunting Toolkit!"));
		assertFalse(TrapReader.pickedUp("You picked up a Salmon Shard!"));
		assertFalse(TrapReader.looksLikeTrapLine(PICKUP));
		assertFalse(TrapReader.looksLikeTrapLine("[Click here to collect them.]"));
		assertTrue(TrapReader.looksLikeTrapLine("Your Hunting Trap broke!"), "something new about traps is still learned");
	}

	@Test
	void bothPlacementForms() {
		assertEquals(new TrapReader.Placed(1, 5), TrapReader.placed("§aYou placed a Trap near a Shard location! §8(§b1§7/§b5 §7Hunting Traps placed§8)"));
		assertEquals(new TrapReader.Placed(2, 5), TrapReader.placed("You placed a Trap near a Shard location! (2/5 traps placed)"), "wiki form");
	}

	@Test
	void theRealTabWidget() {
		// tab-38911f5e.txt (06:03): fünf Zeilen
		TrapReader.TabBlock five = TrapReader.tab(List.of("Shard Traps:", "Trap 1: Empty", "Trap 2: Empty", "Trap 3: Empty", "Trap 4: Empty", "Trap 5: Empty"));
		assertTrue(five.found());
		assertEquals(5, five.traps().size());
		for (TrapReader.TabTrap t : five.traps()) {
			assertTrue(t.empty(), t.toString());
			assertFalse(t.full());
			assertEquals("", t.info());
		}
		assertEquals(List.of(1, 2, 3, 4, 5), five.traps().stream().map(TrapReader.TabTrap::number).toList());
		assertFalse(five.fullList());
		// tab-e958ccf2.txt (10:31): eine Zeile, mit den Kästchen des Widgets
		TrapReader.TabBlock one = TrapReader.tab(List.of("§3§lShard Traps:", " §7Trap 1: §cEmpty", "", "Salts:"));
		assertEquals(1, one.traps().size());
		assertTrue(one.traps().get(0).empty());
		// ein Wortlaut, den wir nicht kennen: weder voll noch leer, der Text bleibt sichtbar
		TrapReader.TabTrap other = TrapReader.tab(List.of("Shard Traps:", "Trap 2: Salmon")).traps().get(0);
		assertFalse(other.full());
		assertFalse(other.empty());
		assertEquals("Salmon", other.info());
	}

	// ------------------------------------------------------------------ Buch

	private static TrapBook placedOnGalatea(int n) {
		TrapBook b = new TrapBook();
		for (int i = 1; i <= n; i++) b.placed(new TrapReader.Placed(i, 5), "Galatea", true, i, 64, 0, T0 + i * MIN);
		return b;
	}

	@Test
	void huntWithAsManyTrapsMarksAllFull() {
		TrapBook b = placedOnGalatea(2);
		assertTrue(b.hunt(2, T0 + 10 * MIN));
		assertEquals(Map.of(1, Trap.State.FULL, 2, Trap.State.FULL), b.states());
		assertEquals(2, b.fullCount());
		assertEquals(2, b.summary("Galatea", T0 + 11 * MIN).full());
		assertNotNull(b.guideTarget("Galatea", 0, 64, 0), "both known: the guide can lead");
	}

	@Test
	void huntWithMoreTrapsKeepsOnlyTheNumber() {
		TrapBook b = placedOnGalatea(5);
		b.hunt(4, T0 + 10 * MIN);
		assertTrue(b.states().values().stream().allMatch(s -> s == Trap.State.PLACED), "which four, the line does not say");
		assertEquals(4, b.huntCount());
		assertEquals(4, b.fullCount());
		TrapBook.Summary s = b.summary("Galatea", T0 + 11 * MIN);
		assertEquals(5, s.placed());
		assertEquals(4, s.full());
		assertNull(s.nextFull());
		assertEquals("Traps 5/5 · 4 full", HuntText.trapLine(s, T0 + 11 * MIN));
		assertEquals("Collect 4 full traps", HuntHud.build(null, s, null, true, false, T0).step());
		assertNull(b.guideTarget("Galatea", 0, 64, 0), "no guessing which trap");
		assertEquals(0, b.summary("Dwarven Mines", T0).full(), "the number belongs to the island where the traps are");
	}

	@Test
	void huntWithoutKnownTrapsAddsThemWithoutIsland() {
		TrapBook b = new TrapBook();
		b.hunt(3, T0);
		assertEquals(3, b.active().size());
		assertTrue(b.active().stream().allMatch(t -> t.full() && t.island.isEmpty() && !t.numberKnown));
		// das Tab-Widget nennt sie später auf ihrer Insel
		b.tab(TrapReader.tab(List.of("Shard Traps:", "Trap 1: Collect", "Trap 2: Collect", "Trap 3: Collect")), "Galatea", T0 + MIN);
		assertTrue(b.active().stream().allMatch(t -> "Galatea".equals(t.island) && t.numberKnown && t.full()), "unknown text keeps full: " + b);
	}

	@Test
	void pickupCollectsAFullOneAndCountsDown() {
		TrapBook b = placedOnGalatea(3);
		b.hunt(2, T0 + 10 * MIN);
		Trap first = b.pickedUp(T0 + 11 * MIN);
		assertEquals(1, first.number, "no full one known: the oldest");
		assertEquals(1, b.huntCount());
		assertEquals(2, b.active().size());
		// sind alle voll bekannt, wird eine volle eingesammelt
		TrapBook c = placedOnGalatea(2);
		c.hunt(2, T0 + 10 * MIN);
		c.placed(new TrapReader.Placed(3, 5), "Galatea", true, 3, 64, 0, T0 + 12 * MIN);
		Trap got = c.pickedUp(T0 + 13 * MIN);
		assertTrue(got.number == 1 || got.number == 2, "a full one, not the new empty #3: " + got);
		assertEquals(1, c.huntCount());
		assertTrue(c.active().stream().anyMatch(t -> t.number == 3 && !t.full()));
	}

	@Test
	void onlyAnExplicitEmptyUndoesFull() {
		TrapBook b = placedOnGalatea(2);
		b.hunt(2, T0 + 10 * MIN);
		// ein Text, den wir nicht kennen ("Salmon"): bleibt voll
		b.tab(TrapReader.tab(List.of("Shard Traps:", "Trap 1: Salmon", "Trap 2: Salmon")), "Galatea", T0 + 11 * MIN);
		assertEquals(Map.of(1, Trap.State.FULL, 2, Trap.State.FULL), b.states());
		// "Empty" (echt): nicht voll, und die Zahl der HUNT-Zeile gilt für diese Falle nicht mehr
		b.tab(TrapReader.tab(List.of("Shard Traps:", "Trap 1: Empty", "Trap 2: Salmon")), "Galatea", T0 + 12 * MIN);
		assertEquals(Map.of(1, Trap.State.PLACED, 2, Trap.State.FULL), b.states());
		assertEquals(1, b.huntCount());
		assertEquals(1, b.fullCount());
	}

	@Test
	void huntSurvivesSavingAndLoading() {
		TrapBook b = placedOnGalatea(5);
		b.hunt(4, T0 + 10 * MIN);
		b.tab(TrapReader.tab(List.of("Shard Traps:", "Trap 5: Empty", "Trap 1: Salmon", "Trap 2: Salmon", "Trap 3: Salmon", "Trap 4: Salmon")), "Galatea",
				T0 + 11 * MIN);
		TrapBook c = TrapBook.fromJson(JsonParser.parseString(b.toJson().toString()).getAsJsonObject());
		assertEquals(b.huntAt(), c.huntAt());
		assertEquals(4, c.huntCount());
		assertEquals(b.states(), c.states());
		TrapBook old = TrapBook.fromJson(JsonParser.parseString("{\"max\":5,\"traps\":[]}").getAsJsonObject());
		assertEquals(0, old.huntCount(), "a file from rc.4 has no HUNT line");
	}

	@Test
	void sessionCountsTrapCatchesApart() {
		HuntSession s = new HuntSession();
		s.caught("Galatea", 2, T0);
		s.trapCaught(2);
		assertEquals(2, s.total().count());
		assertEquals(2, s.trapCount());
		s.reset();
		assertEquals(0, s.trapCount());
		assertEquals("Collect 1 full trap", HuntText.collectStep(1));
	}
}
