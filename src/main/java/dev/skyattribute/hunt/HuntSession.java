package dev.skyattribute.hunt;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

/**
 * Die Jagd dieser Sitzung: wie viele Shards gefangen (alle Arten zusammen), wie lange aktiv gejagt und wie viele pro Stunde,
 * gesamt und je Insel. Gezählt wird, was der Chat-Leser als Fang meldet ({@code ReadApplier.onCaught}). Wie bei
 * {@link dev.skyattribute.hud.RateMeter}: die Uhr läuft von Fang zu Fang; Lücken über {@link #PAUSE_MILLIS} und ein
 * Inselwechsel zählen nicht; der erste Fang eines Abschnitts startet nur die Uhr (er zählt in {@link Part#count}, aber nicht in
 * die Rate). Ohne Minecraft, getestet ({@code HuntTest}). Nur im Speicher: eine neue Sitzung beginnt mit dem Spielstart oder
 * "Reset".
 */
public final class HuntSession {
	/** Länger ohne Fang = Pause (zählt nicht); wie beim RateMeter. */
	public static final long PAUSE_MILLIS = dev.skyattribute.hud.RateMeter.PAUSE_MILLIS;
	public static final int MIN_COUNT = dev.skyattribute.hud.RateMeter.MIN_COUNT;
	public static final long MIN_ACTIVE_MILLIS = dev.skyattribute.hud.RateMeter.MIN_ACTIVE_MILLIS;

	/**
	 * Zahlen für einen Teil der Sitzung. {@code count}: alle gefangenen Shards; {@code counted}: die davon, die in der Rate stehen
	 * (nicht der erste Fang eines Abschnitts); {@code activeMillis}: aktive Zeit.
	 */
	public record Part(int count, int counted, long activeMillis) {
		public static final Part ZERO = new Part(0, 0, 0);

		/** Shards pro Stunde (0, solange nichts gemessen). */
		public double perHour() {
			return activeMillis <= 0 ? 0 : counted * 3_600_000.0 / activeMillis;
		}

		/** Genug gemessen, um die Rate zu zeigen. */
		public boolean measured() {
			return counted >= MIN_COUNT && activeMillis >= MIN_ACTIVE_MILLIS;
		}
	}

	private int count, counted;
	private long active, startedAt;
	private final Map<String, int[]> islandCount = new LinkedHashMap<>();
	private final Map<String, long[]> islandActive = new LinkedHashMap<>();
	private long lastAt;
	private String lastIsland;
	private int revision;
	/** Davon aus Fallen (Box-Zeile mit "You also picked up the trap …"). */
	private int trapCount;

	/** {@code amount} der gezählten Shards kamen aus einer Falle (sie stehen schon in {@link #caught}). */
	public synchronized void trapCaught(int amount) {
		trapCount += Math.max(1, amount);
		revision++;
	}

	/** Shards aus Fallen in dieser Sitzung. */
	public synchronized int trapCount() {
		return trapCount;
	}

	/** Ein Fang ({@code amount} Shards) auf {@code island} (null/leer = unbekannt) zur Zeit {@code now}. */
	public synchronized void caught(String island, int amount, long now) {
		int n = Math.max(1, amount);
		String isl = island == null || island.isBlank() ? "Unknown area" : island;
		if (count == 0) startedAt = now;
		count += n;
		int[] c = islandCount.computeIfAbsent(isl, k -> new int[2]);
		c[0] += n;
		if (lastAt > 0 && now >= lastAt && now - lastAt <= PAUSE_MILLIS && Objects.equals(lastIsland, isl)) {
			long d = now - lastAt;
			active += d;
			counted += n;
			c[1] += n;
			islandActive.computeIfAbsent(isl, k -> new long[1])[0] += d;
		}
		lastAt = now;
		lastIsland = isl;
		revision++;
	}

	public synchronized Part total() {
		return new Part(count, counted, active);
	}

	/** Je Insel, in der Reihenfolge des ersten Fangs. */
	public synchronized Map<String, Part> islands() {
		Map<String, Part> m = new LinkedHashMap<>();
		for (var e : islandCount.entrySet()) {
			long[] a = islandActive.get(e.getKey());
			m.put(e.getKey(), new Part(e.getValue()[0], e.getValue()[1], a == null ? 0 : a[0]));
		}
		return m;
	}

	/** Beginn der Sitzung (erster Fang); 0 = noch kein Fang. */
	public synchronized long startedAt() {
		return startedAt;
	}

	public synchronized boolean empty() {
		return count == 0;
	}

	public synchronized void reset() {
		count = counted = 0;
		trapCount = 0;
		active = startedAt = lastAt = 0;
		lastIsland = null;
		islandCount.clear();
		islandActive.clear();
		revision++;
	}

	public synchronized int revision() {
		return revision;
	}
}
