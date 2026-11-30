package dev.skyattribute.guide;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Gelernte Stellen je Shard und Insel: wo ich einen Shard bekommen habe und wo ein Ziel-Mob stand. Nahe Punkte (12 Blöcke) werden
 * zu einer Stelle zusammengefasst (gewichteter Mittelpunkt); je Shard und Insel höchstens {@link #MAX} Stellen, die schwächsten
 * fallen weg. Gespeichert je SkyBlock-Profil (config.GuideStore).
 */
public final class Spots {
	public static final int MAX = 5;
	static final double MERGE = 12;

	/** Eine Stelle: Mittelpunkt, wie oft gesehen, zuletzt gesehen. */
	public record Spot(String island, double x, double y, double z, int weight, long seen) {
		public Pos pos() {
			return new Pos(x, y, z);
		}
	}

	private final Map<String, List<Spot>> byShard = new LinkedHashMap<>();
	private int revision;

	public void learn(String shardId, String island, Pos p, long now) {
		if (shardId == null || island == null || p == null) return;
		List<Spot> list = byShard.computeIfAbsent(shardId, k -> new ArrayList<>());
		for (int i = 0; i < list.size(); i++) {
			Spot s = list.get(i);
			if (!s.island().equals(island) || s.pos().dist(p) > MERGE) continue;
			int w = Math.min(1000, s.weight() + 1);
			// Mittelpunkt wandert langsam zum neuen Punkt (ältere Beobachtungen zählen mehr)
			double f = 1.0 / w;
			list.set(i, new Spot(island, s.x() + (p.x() - s.x()) * f, s.y() + (p.y() - s.y()) * f, s.z() + (p.z() - s.z()) * f, w, now));
			revision++;
			return;
		}
		list.add(new Spot(island, p.x(), p.y(), p.z(), 1, now));
		List<Spot> same = list.stream().filter(s -> s.island().equals(island)).sorted(Comparator.comparingInt(Spot::weight).reversed()
				.thenComparing(Comparator.comparingLong(Spot::seen).reversed())).toList();
		if (same.size() > MAX) list.removeAll(same.subList(MAX, same.size()));
		revision++;
	}

	public List<Spot> of(String shardId, String island) {
		List<Spot> out = new ArrayList<>();
		for (Spot s : byShard.getOrDefault(shardId, List.of())) if (s.island().equals(island)) out.add(s);
		return out;
	}

	public Map<String, List<Spot>> all() {
		return byShard;
	}

	public void put(String shardId, List<Spot> spots) {
		byShard.put(shardId, new ArrayList<>(spots));
	}

	public int revision() {
		return revision;
	}
}
