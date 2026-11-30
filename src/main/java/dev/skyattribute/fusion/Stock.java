package dev.skyattribute.fusion;

import java.util.Map;
import java.util.TreeMap;

/**
 * Bestand: wie viele Shards ich habe (Hunting Box) und auf welchem Level das Attribut ist. Heute von Hand gepflegt,
 * später füllt die Hunting Box ihn automatisch; der Rechner sieht nur diese Schnittstelle.
 */
public interface Stock {
	/** Anzahl dieses Shards (Shard-ID), 0 wenn keiner. */
	int count(String shardId);

	/** Attribut-Level (0..10), 0 wenn nicht gesyphont. */
	int level(String shardId);

	Stock EMPTY = new Stock() {
		@Override
		public int count(String shardId) {
			return 0;
		}

		@Override
		public int level(String shardId) {
			return 0;
		}
	};

	/** Einfacher veränderlicher Bestand (für Tests und die Eingabe von Hand). */
	final class Simple implements MutableStock {
		public final Map<String, Integer> counts = new TreeMap<>();
		public final Map<String, Integer> levels = new TreeMap<>();

		@Override
		public int count(String shardId) {
			return counts.getOrDefault(shardId, 0);
		}

		@Override
		public int level(String shardId) {
			return levels.getOrDefault(shardId, 0);
		}

		@Override
		public void setCount(String id, int count) {
			set(id, count);
		}

		@Override
		public void setLevel(String id, int level) {
			levelTo(id, level);
		}

		public Simple copy() {
			Simple s = new Simple();
			s.counts.putAll(counts);
			s.levels.putAll(levels);
			return s;
		}

		public Simple set(String id, int count) {
			if (count <= 0) counts.remove(id);
			else counts.put(id, count);
			return this;
		}

		public Simple levelTo(String id, int level) {
			if (level <= 0) levels.remove(id);
			else levels.put(id, Math.min(10, level));
			return this;
		}
	}
}
