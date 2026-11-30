package dev.skyattribute.assistant;

import dev.skyattribute.data.Shard;
import dev.skyattribute.data.ShardData;

/** Kleine Hilfe: Shard über den Attribut-Namen (genau, ohne Groß/klein). */
final class ShardItemNames {
	private ShardItemNames() {}

	static Shard attr(ShardData d, String name) {
		for (Shard s : d.all()) if (s.attributeName().equalsIgnoreCase(name)) return s;
		return null;
	}
}
