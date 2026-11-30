package dev.skyattribute.hunt;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.skyattribute.read.ItemView;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Jäger-Werkzeuge ohne Minecraft: Fallen (Chatzeile, Toolkit, Tab-Widget, Buch), Milestones (David's Cloak), Sitzung (Shards pro
 * Stunde) und ihre Texte. Die Formate stammen aus dem learn-Ordner (echt gesehen, 28.11.2026); das Tab-Widget "Shard Traps" und
 * eine volle Falle im Toolkit wurden noch nicht gesehen, dafür stehen hier mehrere angenommene Schreibweisen.
 */
class HuntTest {
	private static final long T0 = 1_700_000_000_000L;
	private static final long MIN = 60_000L;

	// ------------------------------------------------------------------ echte Items

	private static ItemView item(String name, String id, String... lore) {
		return new ItemView(name, List.of(lore), 1, Map.of(), id);
	}

	/** Eine platzierte Falle im Toolkit, genau wie im learn-Ordner (Slot 20/21). */
	private static ItemView placedTrap(int n) {
		return item("Large Huntrap", "", "Huntrap #" + n, "", "Click on your tool to put it back in", "your toolkit!", "", "Right-click to remove from toolkit!");
	}

	/** Eine freie Falle im Toolkit (Slot 23/24). */
	private static ItemView freeTrap() {
		return item("Large Huntrap", "RETIA_ROBUSTA", "Hunting Tool", "", "Ability: Retentio RIGHT CLICK", "Hunting Traps can be placed near",
				"the spawn location of a Shard", "creature, with time it will eventually", "catch it.", "", "Ability: Robusta",
				"Reduces the time to capture by 20%.", "", "In robore, fiducia.", "", "RARE TRAP", "", "Left-click to use your tool!",
				"Right-click to remove from toolkit!");
	}

	private static List<ItemView> realToolkit() {
		List<ItemView> v = new ArrayList<>();
		v.add(item("Sharpened Huntaxe - Dominus", "SILVA_DOMINUS", "Hunting Tool", "", "Damage: +10", "", "Left-click to use your tool!"));
		v.add(item("Small Pocket Black Hole", "SMALL_POCKET_BLACK_HOLE", "Hunting Tool", "", "Ability: Black Hole RIGHT CLICK"));
		v.add(item("Entangler Lasso", "", "Click on your tool to put it back in", "your toolkit!", "", "Right-click to remove from toolkit!"));
		v.add(item("Basic Fishing Net", "", "Click on your tool to put it back in", "your toolkit!"));
		v.add(placedTrap(1));
		v.add(placedTrap(2));
		v.add(freeTrap());
		v.add(freeTrap());
		v.add(null); // leerer Slot
		return v;
	}

	// ------------------------------------------------------------------ Chat

	@Test
	void placedLineReal() {
		TrapReader.Placed p = TrapReader.placed("You placed a Trap near a Shard location! (1/5 Hunting Traps placed)");
		assertNotNull(p);
		assertEquals(1, p.count());
		assertEquals(5, p.max());
		// mit Farbcodes, wie im Chat (§-Codes werden entfernt)
		p = TrapReader.placed("§aYou placed a Trap near a Shard location! §8(§b3§7/§b5 §7Hunting Traps placed§8)");
		assertNotNull(p);
		assertEquals(3, p.count());
		assertEquals(5, p.max());
	}

	@Test
	void placedLineWithoutCountAndOthers() {
		TrapReader.Placed p = TrapReader.placed("You placed a Trap near a Shard location!");
		assertNotNull(p);
		assertEquals(0, p.count());
		assertNull(TrapReader.placed("You placed a Lasso"));
		assertNull(TrapReader.placed(""));
		assertNull(TrapReader.placed(null));
	}

	@Test
	void unknownTrapLinesAreLearned() {
		assertTrue(TrapReader.looksLikeTrapLine("Your Huntrap #2 is full!"));
		assertTrue(TrapReader.looksLikeTrapLine("TRAP! You collected a Salmon Shard from your trap."));
		assertFalse(TrapReader.looksLikeTrapLine("You placed a Trap near a Shard location! (1/5 Hunting Traps placed)"));
		assertFalse(TrapReader.looksLikeTrapLine("Trapper: go away")); // anderes Wort
		assertFalse(TrapReader.looksLikeTrapLine("You sent a Salmon Shard to your Hunting Box."));
	}

	// ------------------------------------------------------------------ Textzeilen

	@Test
	void moodWordsAreStrict() {
		assertEquals(TrapReader.Mood.FULL, TrapReader.mood("Full!"));
		assertEquals(TrapReader.Mood.FULL, TrapReader.mood("Status: Full"));
		assertEquals(TrapReader.Mood.FULL, TrapReader.mood("Ready to collect"));
		assertEquals(TrapReader.Mood.OTHER, TrapReader.mood("Not full"));
		assertEquals(TrapReader.Mood.OTHER, TrapReader.mood("Almost full"));
		assertEquals(TrapReader.Mood.EMPTY, TrapReader.mood("Status: Empty"));
		assertEquals(TrapReader.Mood.EMPTY, TrapReader.mood("Caught: Nothing"));
		assertEquals(TrapReader.Mood.TIME, TrapReader.mood("5m 10s"));
		assertEquals(TrapReader.Mood.TIME, TrapReader.mood("Time left: 1h 5m"));
		assertEquals(TrapReader.Mood.OTHER, TrapReader.mood("Right-click to remove from toolkit!"));
	}

	@Test
	void timeIsQuotedAsWritten() {
		assertEquals("5m 10s", TrapReader.time("5m 10s"));
		assertEquals("1h 5m", TrapReader.time("Time left: 1h 5m"));
		assertEquals("04:30", TrapReader.time("ready in 04:30"));
		assertNull(TrapReader.time("Salmon Shard"));
		assertNull(TrapReader.time(null));
	}

	// ------------------------------------------------------------------ Toolkit

	@Test
	void toolkitReal() {
		TrapReader.Toolkit tk = TrapReader.toolkit(realToolkit());
		assertEquals(4, tk.trapItems()); // 2 platziert + 2 frei
		assertEquals(List.of(1, 2), new ArrayList<>(tk.placed().keySet()));
		assertFalse(tk.placed().get(1).full());
		assertTrue(tk.unknown().isEmpty(), () -> "unbekannte Zeilen: " + tk.unknown());
	}

	@Test
	void toolkitFullTrapWords() {
		List<ItemView> v = new ArrayList<>();
		v.add(item("Large Huntrap", "", "Huntrap #1", "Status: Full", "", "Click on your tool to put it back in", "your toolkit!"));
		v.add(item("Large Huntrap", "", "Huntrap #2 (Ready to collect)", "", "Right-click to remove from toolkit!"));
		v.add(item("Large Huntrap", "", "Huntrap #3", "Time left: 4m 20s"));
		v.add(item("Large Huntrap", "", "Huntrap #4", "Status: Empty"));
		TrapReader.Toolkit tk = TrapReader.toolkit(v);
		assertTrue(tk.placed().get(1).full());
		assertTrue(tk.placed().get(2).full());
		assertFalse(tk.placed().get(3).full());
		assertEquals("4m 20s", tk.placed().get(3).info());
		assertTrue(tk.placed().get(4).empty());
		assertFalse(tk.placed().get(4).full());
		assertTrue(tk.unknown().isEmpty());
	}

	@Test
	void toolkitUnknownLoreIsPassedOn() {
		List<ItemView> v = List.of(item("Large Huntrap", "", "Huntrap #1", "Shards inside: 14", "Click on your tool to put it back in"));
		TrapReader.Toolkit tk = TrapReader.toolkit(v);
		assertFalse(tk.placed().get(1).full()); // nichts erfunden
		assertEquals(List.of("Shards inside: 14"), tk.unknown());
	}

	@Test
	void toolkitWithoutTraps() {
		TrapReader.Toolkit tk = TrapReader.toolkit(List.of(item("Entangler Lasso", ""), item("Basic Fishing Net", "")));
		assertEquals(0, tk.trapItems());
		assertTrue(tk.placed().isEmpty());
	}

	// ------------------------------------------------------------------ Tab-Widget

	private static List<String> tabWith(String... block) {
		List<String> l = new ArrayList<>();
		l.add("§8[§f61§8] §bSomeone §7♲");
		l.add("Area: Galatea");
		l.addAll(List.of(block));
		l.add("");
		l.add("Salts:");
		l.add(" Candycomb: 4d 21h 5m");
		return l;
	}

	@Test
	void tabNoBlock() {
		assertFalse(TrapReader.tab(tabWith()).found());
		assertFalse(TrapReader.tab(List.of("Area: Galatea", "Profile: Pear ♲")).found());
	}

	@Test
	void tabOneLinePerTrap() {
		TrapReader.TabBlock b = TrapReader.tab(tabWith("Shard Traps:", " #1: 5m 10s", " #2: Full!", " #3: 12m"));
		assertTrue(b.found());
		assertFalse(b.fullList());
		assertEquals(3, b.traps().size());
		assertEquals("5m 10s", b.traps().get(0).info());
		assertFalse(b.traps().get(0).full());
		assertTrue(b.traps().get(1).full());
		assertEquals("12m", b.traps().get(2).info());
	}

	@Test
	void tabWithCountAndWidgetMarkers() {
		TrapReader.TabBlock b = TrapReader.tab(tabWith("§a§lShard Traps §7(2/5)§r:", "⬛ Trap #1 - Ready to collect", "⬛ Trap #2 - 3m 4s"));
		assertTrue(b.found());
		assertEquals(2, b.count());
		assertEquals(5, b.max());
		assertEquals(2, b.traps().size());
		assertTrue(b.traps().get(0).full());
		assertEquals("3m 4s", b.traps().get(1).info());
	}

	@Test
	void tabFullListOnly() {
		TrapReader.TabBlock b = TrapReader.tab(tabWith("Full Traps: #1, #3"));
		assertTrue(b.found());
		assertTrue(b.fullList());
		assertEquals(List.of(1, 3), b.traps().stream().map(TrapReader.TabTrap::number).toList());
		assertTrue(b.traps().stream().allMatch(TrapReader.TabTrap::full));
	}

	@Test
	void tabBlockEndsAtNextWidgetAndPlayers() {
		List<String> l = List.of("Shard Traps:", " #1: Full", "Salts:", " #9: 3m", "[281] Someone");
		TrapReader.TabBlock b = TrapReader.tab(l);
		assertEquals(1, b.traps().size());
		assertEquals(List.of("#1: Full"), b.raw());
	}

	@Test
	void tabNoneWord() {
		TrapReader.TabBlock b = TrapReader.tab(List.of("Shard Traps:", " None", "", "Salts:"));
		assertTrue(b.found());
		assertEquals(0, b.count());
		assertTrue(b.traps().isEmpty());
	}

	// ------------------------------------------------------------------ Buch

	private static TrapReader.Placed p(int n) {
		return new TrapReader.Placed(n, 5);
	}

	@Test
	void bookPlaceTwoGetsNumbers() {
		TrapBook b = new TrapBook();
		Trap a = b.placed(p(1), "Galatea", true, 10, 64, 20, T0);
		Trap c = b.placed(p(2), "Galatea", true, 14, 64, 22, T0 + MIN);
		assertEquals(1, a.number);
		assertEquals(2, c.number);
		assertEquals(5, b.max());
		assertEquals(Map.of(1, Trap.State.PLACED, 2, Trap.State.PLACED), b.states());
		assertTrue(a.hasPos);
		assertEquals(10, a.x);
		assertFalse(a.numberKnown);
	}

	@Test
	void bookPositionOfObjectReplacesPlayerPosition() {
		TrapBook b = new TrapBook();
		Trap a = b.placed(p(1), "Galatea", true, 10, 64, 20, T0);
		assertTrue(b.setPosition(a.id, 12, 63, 21));
		assertFalse(b.setPosition(a.id, 12, 63, 21)); // schon so
		Trap now = b.find(a.id);
		assertEquals(12, now.x);
		assertEquals(63, now.y);
	}

	@Test
	void bookCountFromChatDropsStaleTraps() {
		TrapBook b = new TrapBook();
		b.placed(p(1), "Galatea", true, 0, 64, 0, T0);
		b.placed(p(2), "Galatea", true, 5, 64, 0, T0 + MIN);
		b.tab(TrapReader.tab(List.of("Full Traps: #1")), "Galatea", T0 + 2 * MIN); // #1 voll
		assertEquals(Trap.State.FULL, b.states().get(1));
		// #1 wurde eingesammelt (die Mod hat es nicht gesehen): "(2/5)" nach dem Platzieren heißt zwei liegen, nicht drei
		Trap n = b.placed(p(2), "Galatea", true, 9, 64, 0, T0 + 3 * MIN);
		assertEquals(3, n.number); // 1 und 2 waren noch belegt
		assertEquals(Map.of(2, Trap.State.PLACED, 3, Trap.State.PLACED), b.states()); // die volle (#1) ist weg
	}

	@Test
	void bookToolkitRenumbersOurGuess() {
		TrapBook b = new TrapBook();
		Trap a = b.placed(p(1), "Galatea", true, 10, 64, 20, T0);
		assertEquals(1, a.number);
		TrapReader.Toolkit tk = new TrapReader.Toolkit(Map.of(2, new TrapReader.Seen(2, false, false, "")), 3, List.of());
		assertTrue(b.toolkit(tk, T0 + MIN));
		assertEquals(Map.of(2, Trap.State.PLACED), b.states()); // keine Doppelung: unsere Falle heißt jetzt #2
		Trap t = b.find(a.id);
		assertEquals(2, t.number);
		assertTrue(t.numberKnown);
		assertTrue(t.hasPos);
		assertEquals("Galatea", t.island);
	}

	@Test
	void bookToolkitIsAuthoritative() {
		TrapBook b = new TrapBook();
		b.placed(p(1), "Galatea", true, 0, 64, 0, T0);
		b.placed(p(2), "Galatea", true, 0, 64, 5, T0);
		b.placed(p(3), "Galatea", true, 0, 64, 9, T0);
		TrapReader.Toolkit tk = TrapReader.toolkit(realToolkit()); // #1 und #2 liegen
		b.toolkit(tk, T0 + MIN);
		assertEquals(Map.of(1, Trap.State.PLACED, 2, Trap.State.PLACED), b.states()); // #3 eingesammelt
		// Toolkit allein erzeugt Fallen ohne Insel und Stelle
		TrapBook fresh = new TrapBook();
		fresh.toolkit(tk, T0);
		List<Trap> act = fresh.active();
		assertEquals(2, act.size());
		assertEquals("", act.get(0).island);
		assertFalse(act.get(0).hasPos);
		assertEquals(0, act.get(0).placedAt);
		assertEquals(0, fresh.active("Galatea").size()); // ohne Insel erscheinen sie auf keiner Insel
	}

	@Test
	void bookToolkitNeverDowngradesFullFromTab() {
		TrapBook b = new TrapBook();
		b.placed(p(1), "Galatea", true, 0, 64, 0, T0);
		b.placed(p(2), "Galatea", true, 0, 64, 5, T0);
		b.tab(TrapReader.tab(List.of("Full Traps: #2")), "Galatea", T0 + MIN);
		b.toolkit(TrapReader.toolkit(realToolkit()), T0 + 2 * MIN); // die echte platzierte Falle hat kein Wort für "voll"
		assertEquals(Map.of(1, Trap.State.PLACED, 2, Trap.State.FULL), b.states());
		// ausdrücklich "leer" stuft zurück
		List<ItemView> empty = List.of(item("Large Huntrap", "", "Huntrap #1", "Status: Empty"), item("Large Huntrap", "", "Huntrap #2", "Status: Empty"));
		b.toolkit(TrapReader.toolkit(empty), T0 + 3 * MIN);
		assertEquals(Map.of(1, Trap.State.PLACED, 2, Trap.State.PLACED), b.states());
		// und ein Wort für "voll" im Toolkit stuft hoch
		b.toolkit(TrapReader.toolkit(List.of(item("Large Huntrap", "", "Huntrap #1", "Status: Full"), item("Large Huntrap", "", "Huntrap #2"))),
				T0 + 4 * MIN);
		assertEquals(Map.of(1, Trap.State.FULL, 2, Trap.State.PLACED), b.states());
	}

	@Test
	void bookTabPerTrapLines() {
		TrapBook b = new TrapBook();
		b.placed(p(1), "Galatea", true, 0, 64, 0, T0);
		b.placed(p(2), "Galatea", true, 0, 64, 5, T0);
		b.placed(p(3), "Galatea", true, 0, 64, 9, T0);
		assertTrue(b.tab(TrapReader.tab(List.of("Shard Traps:", " #1: 5m 10s", " #2: Full!", " #3: 12m")), "Galatea", T0 + MIN));
		assertEquals(Map.of(1, Trap.State.PLACED, 2, Trap.State.FULL, 3, Trap.State.PLACED), b.states());
		assertEquals("5m 10s", b.find(b.active().get(0).id).info);
		assertEquals(3, b.active("Galatea").stream().filter(t -> t.numberKnown).count()); // die Nummern sind jetzt aus dem Spiel
		// gleiche Zeilen, nur andere Zeit: nichts zum Speichern, aber die Ansicht ändert sich
		int saved = b.savedRevision(), shown = b.revision();
		assertFalse(b.tab(TrapReader.tab(List.of("Shard Traps:", " #1: 5m 8s", " #2: Full!", " #3: 12m")), "Galatea", T0 + MIN + 2000));
		assertEquals(saved, b.savedRevision());
		assertTrue(b.revision() > shown);
		// #1 fehlt, die Zeile je Falle ist vollständig: eingesammelt
		assertTrue(b.tab(TrapReader.tab(List.of("Shard Traps:", " #2: Full!", " #3: 12m")), "Galatea", T0 + 2 * MIN));
		assertEquals(Map.of(2, Trap.State.FULL, 3, Trap.State.PLACED), b.states());
	}

	@Test
	void bookTabNeverRemovesOtherIslandsTraps() {
		TrapBook b = new TrapBook();
		b.placed(p(1), "Galatea", true, 0, 64, 0, T0);
		b.placed(p(2), "Hub", true, 0, 64, 5, T0);
		b.tab(TrapReader.tab(List.of("Shard Traps:", " #1: 3m")), "Galatea", T0 + MIN);
		assertEquals(Map.of(1, Trap.State.PLACED, 2, Trap.State.PLACED), b.states());
		// unbekannte Insel (nur im Toolkit gesehen): auch nicht
		TrapBook c = new TrapBook();
		c.toolkit(TrapReader.toolkit(realToolkit()), T0);
		c.tab(TrapReader.tab(List.of("Shard Traps:", " #1: 3m")), "Galatea", T0 + MIN);
		assertEquals(2, c.states().size());
		// #1 bekam durch den Tab die Insel
		assertEquals("Galatea", c.active("Galatea").get(0).island);
	}

	@Test
	void bookTabFullListOnlyDowngrades() {
		TrapBook b = new TrapBook();
		for (int i = 1; i <= 3; i++) b.placed(p(i), "Galatea", true, i, 64, 0, T0);
		b.tab(TrapReader.tab(List.of("Full Traps: #1, #3")), "Galatea", T0 + MIN);
		assertEquals(Map.of(1, Trap.State.FULL, 2, Trap.State.PLACED, 3, Trap.State.FULL), b.states());
		b.tab(TrapReader.tab(List.of("Full Traps: #3")), "Galatea", T0 + 2 * MIN); // #1 nicht mehr voll (z. B. eingesammelt)
		assertEquals(Map.of(1, Trap.State.PLACED, 2, Trap.State.PLACED, 3, Trap.State.FULL), b.states());
		assertEquals(3, b.states().size()); // nichts verschwindet durch eine Liste voller Fallen
	}

	@Test
	void bookCollectedAreKeptOnlyBriefly() {
		TrapBook b = new TrapBook();
		for (int i = 0; i < 20; i++) {
			b.placed(new TrapReader.Placed(1, 5), "Galatea", false, 0, 0, 0, T0 + i * MIN); // "(1/5)": die vorige ist immer eingesammelt
		}
		assertEquals(1, b.active().size());
		assertTrue(b.all().size() <= 1 + TrapBook.KEEP_COLLECTED);
	}

	@Test
	void bookSummaryAndTexts() {
		TrapBook b = new TrapBook();
		b.placed(p(1), "Galatea", true, 0, 64, 0, T0);
		b.placed(p(2), "Galatea", true, 0, 64, 5, T0 + 3 * MIN);
		b.placed(p(3), "Galatea", true, 0, 64, 9, T0 + 6 * MIN);
		long now = T0 + 12 * MIN;
		TrapBook.Summary s = b.summary("Galatea", now);
		assertEquals(3, s.placed());
		assertEquals(0, s.full());
		assertEquals("Traps 3/5 · placed 12 min ago", HuntText.trapLine(s, now)); // die älteste, kein erfundener Timer
		b.tab(TrapReader.tab(List.of("Full Traps: #2")), "Galatea", now);
		s = b.summary("Galatea", now);
		assertEquals("Traps 3/5 · 1 full", HuntText.trapLine(s, now));
		assertEquals(2, s.nextFull().number);
		assertEquals("Empty trap #2", HuntText.emptyStep(s.nextFull()));
		assertEquals("Empty trap #2 (Galatea)", HuntText.emptyStepAt(s.nextFull()));
		assertEquals("", HuntText.trapLine(b.summary("Hub", now), now)); // keine Falle auf der Insel: keine Zeile
		// Restzeit, die das Spiel genannt hat
		TrapBook c = new TrapBook();
		c.placed(p(1), "Galatea", true, 0, 64, 0, T0);
		c.tab(TrapReader.tab(List.of("Shard Traps:", " #1: 5m 10s")), "Galatea", T0 + MIN);
		assertEquals("Traps 1/5 · #1 5m 10s", HuntText.trapLine(c.summary("Galatea", T0 + MIN + 5000), T0 + MIN + 5000));
		// zu alt: wieder nur "placed"
		assertTrue(HuntText.trapLine(c.summary("Galatea", T0 + 10 * MIN), T0 + 10 * MIN).startsWith("Traps 1/5 · placed"));
	}

	@Test
	void bookRowTexts() {
		TrapBook b = new TrapBook();
		b.placed(p(1), "Galatea", true, 0, 64, 0, T0);
		b.tab(TrapReader.tab(List.of("Full Traps: #1")), "Galatea", T0 + MIN);
		assertEquals("#1 · full", HuntText.trapRow(b.active().get(0), T0 + MIN));
		TrapBook c = new TrapBook();
		c.toolkit(TrapReader.toolkit(realToolkit()), T0);
		assertEquals("#1 · placed", HuntText.trapRow(c.active().get(0), T0));
		assertEquals("island unknown", HuntText.island(c.active().get(0)));
	}

	@Test
	void bookJsonRoundTrip() {
		TrapBook b = new TrapBook();
		b.placed(p(1), "Galatea", true, 10, 64, 20, T0);
		b.placed(p(2), "Galatea", false, 0, 0, 0, T0 + MIN);
		b.tab(TrapReader.tab(List.of("Shard Traps:", " #1: 5m 10s", " #2: Full")), "Galatea", T0 + 2 * MIN);
		JsonObject o = JsonParser.parseString(b.toJson().toString()).getAsJsonObject();
		TrapBook c = TrapBook.fromJson(o);
		assertEquals(b.states(), c.states());
		assertEquals(5, c.max());
		Trap t = c.active().get(0);
		assertEquals(10, t.x);
		assertTrue(t.hasPos);
		assertEquals("5m 10s", t.info);
		assertFalse(c.active().get(1).hasPos);
		// neue Falle bekommt eine neue Kennung
		long id = c.placed(p(3), "Galatea", false, 0, 0, 0, T0 + 3 * MIN).id;
		assertTrue(id > 2);
	}

	@Test
	void bookJsonToleratesGarbage() {
		assertFalse(TrapBook.fromJson(null).any());
		assertFalse(TrapBook.fromJson(JsonParser.parseString("{}").getAsJsonObject()).any());
		TrapBook b = TrapBook.fromJson(JsonParser.parseString(
				"{\"max\":\"x\",\"traps\":[1,{\"n\":2,\"state\":\"WEIRD\"},{\"n\":3,\"pos\":[1,2],\"state\":\"FULL\"}]}").getAsJsonObject());
		assertNotNull(b); // kaputtes Feld "max": so viel wie gelesen ist, kein Absturz
		TrapBook c = TrapBook.fromJson(JsonParser.parseString("{\"traps\":[1,{\"n\":2,\"state\":\"WEIRD\"},{\"n\":3,\"pos\":[1,2],\"state\":\"FULL\"}]}")
				.getAsJsonObject());
		assertEquals(Map.of(2, Trap.State.PLACED, 3, Trap.State.FULL), c.states());
		assertFalse(c.active().get(1).hasPos);
	}

	// ------------------------------------------------------------------ Milestones (David's Cloak, echt)

	private static List<ItemView> realCloak() {
		List<ItemView> v = new ArrayList<>();
		v.add(item("Attribute Menu Milestones", "", "Unlocking new unique Attributes in", "your Attribute Menu will grant", "Sweep, ☯ Hunting Wisdom, and ☯",
				"Foraging Wisdom to your David's", "Cloak as well as upgrade its rarity!", "", "Max level reached!", "", "Click to view!"));
		v.add(item("Attribute Stacks Milestones", "", "Syphoning Shards and gaining", "Attribute levels will grant Hunting", "Fortune, to your David's Cloak.", "",
				"Progress to Milestone XXVII: 88.9%", "2,666/3k", "", "Click to view!"));
		v.add(item("Combat Hunts Milestones", "", "Hunting Combat Creatures will grant", "Strength, to your David's Cloak.", "", "Max level reached!", "",
				"Click to view!"));
		v.add(item("Fishing Hunts Milestones", "", "Hunting Water Creatures will grant", "Health, to your David's Cloak.", "", "Max level reached!", "",
				"Click to view!"));
		v.add(item("Forest Hunts Milestones", "", "Hunting Forest Creatures will grant", "Foraging Fortune, to your David's", "Cloak.", "",
				"Max level reached!", "", "Click to view!"));
		v.add(item("Trap Hunts Milestones", "", "Obtaining a Shard from a Trap will", "reward you with Hunting Exp.", "", "Progress to Milestone XXVI: 93.8%",
				"75/80", "", "Click to view!"));
		v.add(item("Salt Hunts Milestones", "LUSHLILAC", "Obtaining a Shard from a Salt will", "reward you with Hunting Exp.", "",
				"Progress to Milestone XXIX: 96%", "456/475", "", "Click to view!"));
		v.add(null);
		v.add(item("Sharpened Huntaxe - Dominus", "SILVA_DOMINUS", "Hunting Tool")); // gehört nicht dazu
		return v;
	}

	@Test
	void cloakTitle() {
		assertTrue(Milestones.isCloakTitle("David's Cloak"));
		assertTrue(Milestones.isCloakTitle("David’s Cloak"));
		assertTrue(Milestones.isCloakTitle("§aDavid's Cloak"));
		assertTrue(Milestones.isCloakTitle("David's Cloak [DEMO rebuild]"));
		assertFalse(Milestones.isCloakTitle("Hunting Toolkit"));
		assertFalse(Milestones.isCloakTitle(null));
	}

	@Test
	void cloakReal() {
		Milestones.Reading r = Milestones.read(realCloak());
		assertEquals(7, r.rows().size());
		assertTrue(r.unknown().isEmpty());
		Milestones m = new Milestones();
		assertTrue(m.apply(r.rows(), T0));
		assertEquals(Milestones.KNOWN, m.rows().stream().map(Milestones.Row::name).toList());
		Milestones.Row stacks = m.row("Attribute Stacks");
		assertEquals(27, stacks.next());
		assertEquals(2666, stacks.current());
		assertEquals(3000, stacks.target());
		assertEquals(88.9, stacks.percent(), 0.001);
		assertEquals("2,666 / 3,000", Milestones.progressText(stacks));
		assertEquals("XXVII", Milestones.roman(stacks.next()));
		assertEquals("88.9 %", HuntText.percent(stacks));
		assertTrue(m.row("Attribute Menu").max());
		assertEquals("Max", Milestones.progressText(m.row("attribute menu"))); // ohne Beachtung von Groß/klein
		Milestones.Row trap = m.row("Trap Hunts");
		assertEquals(26, trap.next());
		assertEquals(75, trap.current());
		assertEquals(80, trap.target());
		Milestones.Row salt = m.row("Salt Hunts");
		assertEquals(29, salt.next());
		assertEquals(456, salt.current());
		assertEquals(475, salt.target());
		assertEquals(96, salt.percent(), 0.001);
		assertEquals(T0, m.readAt());
	}

	@Test
	void cloakUnknownLoreIsPassedOn() {
		Milestones.Reading r = Milestones.read(List.of(item("Mystery Hunts Milestones", "", "Something new", "Level 3 of 40")));
		assertTrue(r.rows().isEmpty());
		assertEquals(1, r.unknown().size());
		assertTrue(r.unknown().get(0).contains("Mystery Hunts Milestones"));
	}

	@Test
	void cloakNumbers() {
		assertEquals(3000, Milestones.count("3k"), 0.001);
		assertEquals(1500, Milestones.count("1.5k"), 0.001);
		assertEquals(2666, Milestones.count("2,666"), 0.001);
		assertEquals(1_200_000, Milestones.count("1.2m"), 0.001);
		assertEquals(0, Milestones.count("zzz"), 0.001);
		assertEquals("", Milestones.roman(0));
		assertEquals("XXIX", Milestones.roman(29));
	}

	@Test
	void cloakApplyAndJson() {
		Milestones m = new Milestones();
		m.apply(Milestones.read(realCloak()).rows(), T0);
		int rev = m.revision();
		// gleiche Werte kurz danach: keine Änderung
		assertFalse(m.apply(Milestones.read(realCloak()).rows(), T0 + 5000));
		assertEquals(rev, m.revision());
		// ein neuer Wert: Änderung
		List<ItemView> v = realCloak();
		v.set(1, item("Attribute Stacks Milestones", "", "Progress to Milestone XXVII: 90.2%", "2,706/3k"));
		assertTrue(m.apply(Milestones.read(v).rows(), T0 + 10_000));
		assertEquals(2706, m.row("Attribute Stacks").current());
		Milestones c = Milestones.fromJson(JsonParser.parseString(m.toJson().toString()).getAsJsonObject());
		assertEquals(m.rows(), c.rows());
		assertEquals(m.readAt(), c.readAt());
		assertFalse(Milestones.fromJson(null).known());
		assertFalse(Milestones.fromJson(JsonParser.parseString("{\"rows\":[3,{\"x\":1}]}").getAsJsonObject()).known());
	}

	// ------------------------------------------------------------------ Sitzung

	@Test
	void sessionFirstCatchOnlyStartsTheClock() {
		HuntSession s = new HuntSession();
		s.caught("Galatea", 1, T0);
		assertEquals(1, s.total().count());
		assertEquals(0, s.total().counted());
		assertEquals(0, s.total().activeMillis());
		assertFalse(s.total().measured());
		assertEquals("Session 1 shard", HuntText.sessionLine(s.total()));
		assertEquals("—", HuntText.rateText(s.total()));
	}

	@Test
	void sessionRate() {
		HuntSession s = new HuntSession();
		for (int i = 0; i <= 5; i++) s.caught("Galatea", 1, T0 + i * MIN); // fünf Minuten, sechs Fänge
		HuntSession.Part p = s.total();
		assertEquals(6, p.count());
		assertEquals(5, p.counted());
		assertEquals(5 * MIN, p.activeMillis());
		assertTrue(p.measured());
		assertEquals(60.0, p.perHour(), 0.001);
		assertEquals("Session 6 shards · 5 min · 60/h", HuntText.sessionLine(p));
		assertEquals("60/h", HuntText.rateText(p));
	}

	@Test
	void sessionPauseAndIslandChangeDoNotCount() {
		HuntSession s = new HuntSession();
		s.caught("Galatea", 1, T0);
		s.caught("Galatea", 1, T0 + MIN);
		s.caught("Galatea", 1, T0 + 40 * MIN); // 39 min Pause: zählt nicht
		s.caught("Hub", 1, T0 + 41 * MIN); // Inselwechsel: zählt nicht
		s.caught("Hub", 2, T0 + 42 * MIN);
		HuntSession.Part p = s.total();
		assertEquals(6, p.count()); // 1 + 1 + 1 (Galatea) und 1 + 2 (Hub)
		assertEquals(3, p.counted()); // 1 (Galatea, +1 min) + 2 (Hub, +1 min)
		assertEquals(2 * MIN, p.activeMillis());
		Map<String, HuntSession.Part> by = s.islands();
		assertEquals(List.of("Galatea", "Hub"), new ArrayList<>(by.keySet()));
		assertEquals(3, by.get("Galatea").count());
		assertEquals(1, by.get("Galatea").counted());
		assertEquals(MIN, by.get("Galatea").activeMillis());
		assertEquals(2, by.get("Hub").counted());
		assertEquals(T0, s.startedAt());
	}

	@Test
	void sessionAmountsAndUnknownIslandAndReset() {
		HuntSession s = new HuntSession();
		s.caught(null, 2, T0);
		s.caught("", 3, T0 + MIN);
		assertEquals(5, s.total().count());
		assertEquals(3, s.total().counted());
		assertEquals(List.of("Unknown area"), new ArrayList<>(s.islands().keySet()));
		int rev = s.revision();
		s.reset();
		assertTrue(s.empty());
		assertEquals(0, s.total().count());
		assertTrue(s.islands().isEmpty());
		assertTrue(s.revision() > rev);
		assertEquals("", HuntText.sessionLine(s.total()));
	}

	@Test
	void ageTexts() {
		assertEquals("just now", HuntText.age(3000));
		assertEquals("45 s", HuntText.age(45_000));
		assertEquals("12 min", HuntText.age(12 * MIN));
		assertEquals("2 h 05 min", HuntText.age(125 * MIN));
		assertEquals("12 min ago", HuntText.ago(12 * MIN));
		assertEquals("just now", HuntText.ago(0));
	}
}
