package dev.skyattribute.planner;

import dev.skyattribute.data.Shard;
import dev.skyattribute.data.ShardData;
import dev.skyattribute.fusion.MutableStock;
import dev.skyattribute.fusion.Plan;

/** "Done"-Knöpfe: tragen eine erledigte Fusion bzw. ein Syphon in den Bestand ein. Ohne Minecraft. */
public final class Actions {
	private Actions() {}

	/**
	 * Fusion erledigt: Verbrauch beider Seiten abziehen, Ergebnis hinzufügen. False (nichts geändert), wenn der Bestand
	 * nicht reicht. ANNAHME: A + A verbraucht beide Seiten (2 × fuse amount).
	 */
	public static boolean fuseDone(MutableStock st, Plan.Step step) {
		Shard a = step.a(), b = step.b();
		if (a == b) {
			int need = step.consumeA() + step.consumeB();
			if (st.count(a.id()) < need) return false;
			st.addCount(a.id(), -need);
		} else {
			if (st.count(a.id()) < step.consumeA() || st.count(b.id()) < step.consumeB()) return false;
			st.addCount(a.id(), -step.consumeA());
			st.addCount(b.id(), -step.consumeB());
		}
		st.addCount(step.result().id(), step.produced());
		return true;
	}

	/** Syphon erledigt: Level auf {@code to} heben und die Shards abziehen. False, wenn der Bestand nicht reicht. */
	public static boolean syphonDone(MutableStock st, ShardData d, Shard s, int to) {
		int cur = st.level(s.id());
		if (to <= cur) return false;
		int use = Planner.shardsBetween(d, s.rarity(), cur, to);
		if (st.count(s.id()) < use) return false;
		st.addCount(s.id(), -use);
		st.setLevel(s.id(), to);
		return true;
	}
}
