package dev.skyattribute.hunt;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Phase 15: "You sent 2 Piranha Shards to your Hunting Box." (echt) sagt nur, dass n Shards jetzt in der Box sind. Umzug, wenn das Inventar sie
 * im selben Moment verliert; sonst neu; mit der Aufheben-Zeile ein Fang aus einer Falle; eine Fangzeile kurz davor ist derselbe Fang.
 */
class BoxSendsTest {
	private static final long T = 1_700_000_000_000L;
	private static final String PIRANHA = "piranha", SALMON = "salmon";

	private static BoxSends.Decision one(List<BoxSends.Decision> ds) {
		assertEquals(1, ds.size(), ds.toString());
		return ds.get(0);
	}

	@Test
	void inventoryLostThemFirstIsAMove() {
		BoxSends b = new BoxSends();
		assertTrue(b.inventoryRemoved(PIRANHA, 2, T).isEmpty());
		BoxSends.Decision d = one(b.sent(PIRANHA, 2, T + 300));
		assertEquals(new BoxSends.Decision(PIRANHA, 2, BoxSends.Verdict.MOVE), d);
		assertTrue(b.poll(T + 10_000, false).isEmpty(), "nothing waits any more");
	}

	@Test
	void inventoryLosesThemRightAfterIsAMoveToo() {
		BoxSends b = new BoxSends();
		assertTrue(b.sent(SALMON, 1, T).isEmpty(), "waits for the inventory");
		assertTrue(b.poll(T + 900, false).isEmpty());
		assertEquals(BoxSends.Verdict.MOVE, one(b.inventoryRemoved(SALMON, 1, T + 1000)).verdict());
	}

	@Test
	void noInventoryLossMeansNew() {
		BoxSends b = new BoxSends();
		b.sent(SALMON, 1, T);
		assertTrue(b.poll(T + BoxSends.WINDOW, false).isEmpty());
		assertEquals(new BoxSends.Decision(SALMON, 1, BoxSends.Verdict.NEW), one(b.poll(T + BoxSends.WINDOW + 1, false)));
		// ein anderer Shard verlor im Inventar: zählt nicht
		BoxSends c = new BoxSends();
		c.inventoryRemoved(PIRANHA, 3, T);
		c.sent(SALMON, 1, T + 100);
		assertEquals(BoxSends.Verdict.NEW, one(c.poll(T + 100 + BoxSends.WINDOW + 1, false)).verdict());
		// ein alter Verlust (vor mehr als dem Fenster) auch nicht
		BoxSends e = new BoxSends();
		e.inventoryRemoved(SALMON, 1, T);
		e.sent(SALMON, 1, T + BoxSends.WINDOW + 500);
		assertEquals(BoxSends.Verdict.NEW, one(e.poll(T + 2 * BoxSends.WINDOW + 1000, false)).verdict());
	}

	@Test
	void pickupLineMakesItATrapCatch() {
		BoxSends b = new BoxSends();
		b.sent(SALMON, 1, T);
		assertEquals(new BoxSends.Decision(SALMON, 1, BoxSends.Verdict.TRAP), one(b.pickedUp(T + 50)));
		// umgekehrte Reihenfolge
		BoxSends c = new BoxSends();
		assertTrue(c.pickedUp(T).isEmpty());
		assertEquals(BoxSends.Verdict.TRAP, one(c.sent(PIRANHA, 2, T + 40)).verdict());
		// eine Aufheben-Zeile ohne Box-Zeile in der Nähe macht nichts
		BoxSends e = new BoxSends();
		e.pickedUp(T);
		e.sent(SALMON, 1, T + BoxSends.WINDOW + 1);
		assertEquals(BoxSends.Verdict.NEW, one(e.poll(T + 2 * BoxSends.WINDOW + 10, false)).verdict());
	}

	@Test
	void aCaptureLineJustBeforeIsTheSameCatch() {
		BoxSends b = new BoxSends();
		b.caught(SALMON, 1, T);
		assertTrue(b.sent(SALMON, 1, T + 200).isEmpty());
		assertTrue(b.poll(T + 10_000, false).isEmpty(), "not counted twice");
	}

	@Test
	void anOpenMenuHoldsTheDecision() {
		BoxSends b = new BoxSends();
		b.sent(PIRANHA, 2, T);
		assertTrue(b.poll(T + 20_000, true).isEmpty(), "the inventory is not read while a menu is open");
		// Menü zu: das Inventar bekommt noch etwas Zeit und meldet den Verlust
		assertTrue(b.poll(T + 21_000, false).isEmpty());
		assertEquals(BoxSends.Verdict.MOVE, one(b.inventoryRemoved(PIRANHA, 2, T + 21_500)).verdict());
		// ohne Verlust nach dem Schließen: neu
		BoxSends c = new BoxSends();
		c.sent(PIRANHA, 2, T);
		c.poll(T + 20_000, true);
		assertTrue(c.poll(T + 20_010, false).isEmpty(), "menu closed: the inventory gets a moment");
		assertTrue(c.poll(T + 20_010 + BoxSends.AFTER_MENU, false).isEmpty());
		assertEquals(BoxSends.Verdict.NEW, one(c.poll(T + 20_010 + BoxSends.AFTER_MENU + 1, false)).verdict());
	}
}
