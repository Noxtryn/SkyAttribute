package dev.skyattribute.hud;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Misst je Shard, wie viele man pro Stunde bekommt – nur während man dort sammelt. Die Uhr läuft von Fang zu Fang desselben
 * Shards; Lücken über {@link #PAUSE_MILLIS} (Pause, AFK) und ein Regionswechsel zählen nicht. Der erste Fang eines Abschnitts
 * startet nur die Uhr. Ohne Minecraft, getestet. Die Summen ({@link Stat}) werden je SkyBlock-Profil gespeichert.
 */
public final class RateMeter {
	/** Länger ohne Fang = Pause (zählt nicht). */
	public static final long PAUSE_MILLIS = 15 * 60_000L;
	/** Ab so vielen gezählten Shards und so viel aktiver Zeit gilt die Rate als gemessen. */
	public static final int MIN_COUNT = 3;
	public static final long MIN_ACTIVE_MILLIS = 2 * 60_000L;

	/** Gezählte Shards und aktive Zeit. */
	public record Stat(int count, long activeMillis) {
		public double perHour() {
			return activeMillis <= 0 ? 0 : count * 3_600_000.0 / activeMillis;
		}

		public boolean measured() {
			return count >= MIN_COUNT && activeMillis >= MIN_ACTIVE_MILLIS;
		}
	}

	private final Map<String, Stat> totals = new LinkedHashMap<>();
	private final Map<String, Long> last = new HashMap<>();
	private String region;
	private int revision;

	/** Region gewechselt: laufende Abschnitte enden (die Zeit dazwischen zählt nicht). */
	public void region(String r, long now) {
		if (r == null ? region != null : !r.equals(region)) {
			region = r;
			last.clear();
		}
	}

	/** Ein Fang ({@code amount} Shards) zur Zeit {@code now}. */
	public void caught(String shardId, int amount, long now) {
		Long l = last.get(shardId);
		if (l != null && now >= l && now - l <= PAUSE_MILLIS) {
			Stat s = totals.getOrDefault(shardId, new Stat(0, 0));
			totals.put(shardId, new Stat(s.count + Math.max(1, amount), s.activeMillis + (now - l)));
			revision++;
		}
		last.put(shardId, now);
	}

	/** Gemessene Rate (Shards pro Stunde) oder -1, solange zu wenig gemessen ist. */
	public double rate(String shardId) {
		Stat s = totals.get(shardId);
		return s != null && s.measured() ? s.perHour() : -1;
	}

	public Stat stat(String shardId) {
		return totals.get(shardId);
	}

	/** Alle gemessenen Raten (Shards pro Stunde). */
	public Map<String, Double> measured() {
		Map<String, Double> m = new LinkedHashMap<>();
		totals.forEach((k, v) -> {
			if (v.measured()) m.put(k, v.perHour());
		});
		return m;
	}

	public Map<String, Stat> totals() {
		return Map.copyOf(totals);
	}

	/** Gespeicherte Summen laden (ersetzt alles). */
	public void load(Map<String, Stat> saved) {
		totals.clear();
		totals.putAll(saved);
		last.clear();
		revision++;
	}

	/** Zählt jede Änderung an den Summen. */
	public int revision() {
		return revision;
	}
}
