package dev.skyattribute.fusion;

/** Bestand, den man ändern kann (Eintragen von Hand, "Done" im Planer). */
public interface MutableStock extends Stock {
	void setCount(String shardId, int count);

	void setLevel(String shardId, int level);

	default void addCount(String shardId, int delta) {
		setCount(shardId, Math.max(0, count(shardId) + delta));
	}
}
