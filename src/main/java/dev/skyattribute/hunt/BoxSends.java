package dev.skyattribute.hunt;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/**
 * "You sent 2 Piranha Shards to your Hunting Box." (echt, learn-Ordner 29.11.2026 03:14): n Shards sind jetzt in der Box. Ob Fang oder Umzug,
 * entscheidet das Inventar (Phase 15): verschwinden im selben Moment n dieser Shards aus dem Inventar, ist es ein Umzug (das Gesamt bleibt
 * gleich); sonst sind sie neu dazu. Kommt kurz danach (oder kurz davor) "You also picked up the trap …", war es ein Fang aus einer Falle.
 * Eine Fangzeile desselben Shards kurz davor ("CAPTURE! …") ist derselbe Fang und zählt nicht doppelt (Annahme, nicht gesehen).
 * <p>
 * Das Inventar liest die Mod jede Sekunde, aber nicht, solange ein Menü offen ist; dann wartet die Zeile, bis es wieder gelesen ist. Ohne
 * Minecraft, getestet ({@code BoxSendsTest}). Gibt nur Entscheidungen zurück; was sie im Bestand ändern, macht {@code read.HuntApplier}.
 */
public final class BoxSends {
	/** So lange wartet eine Zeile auf das Inventar (jede Sekunde gelesen) und auf die Aufheben-Zeile. */
	public static final long WINDOW = 2500;
	/** Eine Fangzeile desselben Shards so kurz davor ist derselbe Fang. */
	public static final long SAME_CATCH = 3000;
	/** Nach dem Schließen eines Menüs so lange auf das Inventar warten. */
	static final long AFTER_MENU = 1500;

	/** Umzug aus dem Inventar, neu dazu, neu aus einer Falle. */
	public enum Verdict {MOVE, NEW, TRAP}

	public record Decision(String shardId, int amount, Verdict verdict) {}

	private record Line(String shardId, int amount, long at) {}

	private final List<Line> pending = new ArrayList<>(), removed = new ArrayList<>(), caught = new ArrayList<>();
	private long pickupAt;
	private boolean menu;

	/** Die Zeile "You sent … to your Hunting Box." */
	public synchronized List<Decision> sent(String shardId, int amount, long now) {
		forget(now);
		int n = Math.max(1, amount);
		// derselbe Fang wie eine Fangzeile kurz davor
		for (Iterator<Line> it = caught.iterator(); it.hasNext(); ) {
			Line c = it.next();
			if (c.shardId.equals(shardId) && c.amount >= n) {
				it.remove();
				return List.of();
			}
		}
		// das Inventar hat sie gerade verloren: Umzug
		for (Iterator<Line> it = removed.iterator(); it.hasNext(); ) {
			Line r = it.next();
			if (r.shardId.equals(shardId) && r.amount >= n) {
				it.remove();
				return List.of(new Decision(shardId, n, Verdict.MOVE));
			}
		}
		// die Aufheben-Zeile kam gerade (umgekehrte Reihenfolge)
		if (pickupAt > 0) {
			pickupAt = 0;
			return List.of(new Decision(shardId, n, Verdict.TRAP));
		}
		pending.add(new Line(shardId, n, now));
		return List.of();
	}

	/** Das Inventar hat {@code amount} dieser Shards verloren (aus dem Inventar-Leser). */
	public synchronized List<Decision> inventoryRemoved(String shardId, int amount, long now) {
		forget(now);
		for (Iterator<Line> it = pending.iterator(); it.hasNext(); ) {
			Line p = it.next();
			if (p.shardId.equals(shardId) && p.amount <= amount) {
				it.remove();
				return List.of(new Decision(shardId, p.amount, Verdict.MOVE));
			}
		}
		removed.add(new Line(shardId, amount, now));
		return List.of();
	}

	/** Eine Fangzeile (CAPTURE!, CHARM! …) für diesen Shard wurde gerade gezählt. */
	public synchronized void caught(String shardId, int amount, long now) {
		forget(now);
		caught.add(new Line(shardId, Math.max(1, amount), now));
	}

	/** "You also picked up the trap …": die Zeile davor (der gefangene Shard) war ein Fang aus einer Falle. */
	public synchronized List<Decision> pickedUp(long now) {
		forget(now);
		if (!pending.isEmpty()) {
			Line p = pending.remove(pending.size() - 1);
			return List.of(new Decision(p.shardId, p.amount, Verdict.TRAP));
		}
		pickupAt = now;
		return List.of();
	}

	/**
	 * Jeden Tick: Zeilen, auf die kein Inventar-Verlust kam, sind neu. {@code menuOpen}: ein Menü ist offen, das Inventar wird nicht gelesen;
	 * dann läuft nichts ab, und nach dem Schließen bekommt das Inventar noch {@link #AFTER_MENU}.
	 */
	public synchronized List<Decision> poll(long now, boolean menuOpen) {
		if (menuOpen) {
			menu = true;
			return List.of();
		}
		if (menu) {
			menu = false;
			for (int i = 0; i < pending.size(); i++) {
				Line p = pending.get(i);
				pending.set(i, new Line(p.shardId, p.amount, Math.max(p.at, now - WINDOW + AFTER_MENU)));
			}
		}
		List<Decision> out = new ArrayList<>();
		for (Iterator<Line> it = pending.iterator(); it.hasNext(); ) {
			Line p = it.next();
			if (now - p.at > WINDOW) {
				it.remove();
				out.add(new Decision(p.shardId, p.amount, Verdict.NEW));
			}
		}
		forget(now);
		return out;
	}

	/** Wartet noch eine Zeile? (Selbsttest) */
	public synchronized boolean waiting() {
		return !pending.isEmpty();
	}

	private void forget(long now) {
		removed.removeIf(r -> now - r.at > WINDOW);
		caught.removeIf(c -> now - c.at > SAME_CATCH);
		if (pickupAt > 0 && now - pickupAt > WINDOW) pickupAt = 0;
	}
}
