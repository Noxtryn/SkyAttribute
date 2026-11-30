package dev.skyattribute.guide;

import java.util.List;

/**
 * Wohin die Führung geht. Reihenfolge:
 * <ol>
 * <li>ein sichtbarer Ziel-Mob in der Nähe (der nächste; bei festgehaltenem Shard nur seiner) – nicht für Fallen, Angeln, Läden;</li>
 * <li>sonst die nächste bekannte Stelle: gelernt oder aus den Karten;</li>
 * <li>sonst, wenn der Shard auf einer anderen Insel liegt: "geh nach …";</li>
 * <li>sonst ehrlich: keine Stelle bekannt, der Ort als Text.</li>
 * </ol>
 * Bei mehreren fehlenden Shards gewinnt der nächste.
 */
public final class Chooser {
	private Chooser() {}

	/** TRAP: eine volle Falle (Phase 14; {@code target} ist dann null, {@code label} der Name der Falle). */
	public enum Kind {MOB, SPOT, PLACE, OTHER_ISLAND, TEXT, TRAP, NONE}

	/** Ein Mob in der Nähe, den die Erkennung einem Shard zugeordnet hat. */
	public record SeenMob(int entityId, String shardId, Pos pos) {}

	/** Ergebnis: Art, Shard, Ziel (null bei Text), Beschriftung, Insel und Entity (nur bei MOB, sonst -1). */
	public record Choice(Kind kind, GuideTarget target, Pos pos, String label, String island, int entityId) {
		public static final Choice NONE = new Choice(Kind.NONE, null, null, "", null, -1);
	}

	/**
	 * @param here     Ziele auf dieser Insel (Targets.forRegion)
	 * @param elsewhere alle fehlenden Ziele (für "geh nach …", wenn hier keines ist)
	 * @param pinned   festgehaltener Shard (ID) oder null
	 */
	public static Choice choose(List<GuideTarget> here, List<GuideTarget> elsewhere, String island, Pos me, List<SeenMob> mobs, Spots spots,
			Places places, String pinned) {
		List<GuideTarget> cands = pinned == null ? here : here.stream().filter(t -> t.shard().id().equals(pinned)).toList();
		// 1) sichtbarer Ziel-Mob
		SeenMob bestMob = null;
		GuideTarget bestMobTarget = null;
		double bd = Double.MAX_VALUE;
		for (SeenMob m : mobs) {
			for (GuideTarget t : cands) {
				if (t.toPlace() || !t.shard().id().equals(m.shardId())) continue;
				double d = me.dist2(m.pos());
				if (d < bd) {
					bd = d;
					bestMob = m;
					bestMobTarget = t;
				}
			}
		}
		if (bestMob != null) return new Choice(Kind.MOB, bestMobTarget, bestMob.pos(), bestMobTarget.shard().name(), island, bestMob.entityId());
		// 2) nächste bekannte Stelle
		Choice best = null;
		double bs = Double.MAX_VALUE;
		for (GuideTarget t : cands) {
			for (Spots.Spot s : spots.of(t.shard().id(), island)) {
				double d = me.dist2(s.pos());
				if (d < bs) {
					bs = d;
					best = new Choice(Kind.SPOT, t, s.pos(), t.shard().name() + " (seen here)", island, -1);
				}
			}
			for (Places.Place p : places.forShard(t.shard(), island)) {
				for (Pos q : p.pts()) {
					double d = me.dist2(q);
					if (d < bs) {
						bs = d;
						best = new Choice(Kind.PLACE, t, q, t.shard().name() + " · " + p.name(), island, -1);
					}
				}
			}
		}
		if (best != null) return best;
		// 3) andere Insel
		if (here.isEmpty() || pinned != null && cands.isEmpty()) {
			for (GuideTarget t : elsewhere) {
				if (pinned != null && !t.shard().id().equals(pinned)) continue;
				if (t.region() != null && !t.region().equalsIgnoreCase(island)) {
					return new Choice(Kind.OTHER_ISLAND, t, null, "Go to " + t.region() + " for " + t.shard().name(), t.region(), -1);
				}
			}
		}
		// 4) ehrlich: keine Stelle bekannt
		if (!cands.isEmpty()) {
			GuideTarget t = cands.get(0);
			String where = t.place() == null || t.place().isBlank() ? (t.kind() == null ? "" : t.kind()) : t.place();
			return new Choice(Kind.TEXT, t, null, "No known spot for " + t.shard().name() + (where.isBlank() ? "" : ": " + where), island, -1);
		}
		return Choice.NONE;
	}
}
