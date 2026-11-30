package dev.skyattribute.planner;

import dev.skyattribute.data.Rarity;
import dev.skyattribute.data.Shard;
import dev.skyattribute.data.ShardData;
import dev.skyattribute.data.StatAlias;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;

/**
 * Ein Ziel im Plan. Arten:
 * ATTRIBUTE: ein Shard auf Level N. STAT: alle Shards, die einen Stat geben, auf Level N (einzelne abwählbar).
 * AMOUNT: N Stück eines Shards besitzen. GROUP: alle Shards eines Skills ("skill:Hunting") oder einer Seltenheit
 * ("rarity:LEGENDARY") auf Level N. Veränderlich (der Plan bearbeitet seine Ziele).
 */
public final class Goal {
	public enum Type {
		ATTRIBUTE, STAT, AMOUNT, GROUP
	}

	public final String id;
	public final Type type;
	/** Shard-ID (ATTRIBUTE, AMOUNT), Stat-Name (STAT) oder Gruppe "skill:X" / "rarity:X" (GROUP). */
	public final String key;
	/** Ziel-Level (ATTRIBUTE, STAT, GROUP), 1..10. */
	public int level = 10;
	/** Stückzahl (AMOUNT). */
	public int amount;
	/** Abgewählte Shards (STAT, GROUP). */
	public final Set<String> excluded = new TreeSet<>();
	public boolean paused;
	/** Auf dem HUD angeheftet (neue Ziele: an). Das HUD rechnet nur mit angehefteten Zielen. */
	public boolean onHud = true;

	public Goal(String id, Type type, String key) {
		this.id = id == null ? UUID.randomUUID().toString().substring(0, 8) : id;
		this.type = type;
		this.key = key;
	}

	public static Goal attribute(String shardId, int level) {
		Goal g = new Goal(null, Type.ATTRIBUTE, shardId);
		g.level = clamp(level);
		return g;
	}

	public static Goal stat(String stat, int level) {
		Goal g = new Goal(null, Type.STAT, stat);
		g.level = clamp(level);
		return g;
	}

	public static Goal amount(String shardId, int amount) {
		Goal g = new Goal(null, Type.AMOUNT, shardId);
		g.amount = Math.max(1, amount);
		return g;
	}

	public static Goal group(String group, int level) {
		Goal g = new Goal(null, Type.GROUP, group);
		g.level = clamp(level);
		return g;
	}

	static int clamp(int level) {
		return Math.max(1, Math.min(10, level));
	}

	/** Alle Shards, die zu diesem Ziel gehören (ohne abgewählte), in fester Reihenfolge. */
	public List<Shard> shards(ShardData d) {
		List<Shard> out = new ArrayList<>();
		switch (type) {
			case ATTRIBUTE, AMOUNT -> {
				Shard s = d.byId(key);
				if (s != null) out.add(s);
			}
			case STAT -> {
				String canonical = StatAlias.canonical(key);
				for (Shard s : d.withStat(canonical)) if (!excluded.contains(s.id())) out.add(s);
			}
			case GROUP -> {
				String[] kv = key.split(":", 2);
				for (Shard s : d.all()) {
					if (excluded.contains(s.id())) continue;
					boolean match = kv.length == 2 && switch (kv[0]) {
						case "skill" -> kv[1].equalsIgnoreCase(s.skill());
						case "rarity" -> s.rarity().name().equalsIgnoreCase(kv[1]);
						default -> false;
					};
					if (match) out.add(s);
				}
			}
		}
		return out;
	}

	/** Alle möglichen Shards (auch abgewählte), für die Auswahl. */
	public List<Shard> candidates(ShardData d) {
		Set<String> keep = new TreeSet<>(excluded);
		excluded.clear();
		List<Shard> all = shards(d);
		excluded.addAll(keep);
		return all;
	}

	/** Kurzer Name für Karten und Listen. */
	public String label(ShardData d) {
		return switch (type) {
			case ATTRIBUTE -> {
				Shard s = d.byId(key);
				yield (s != null ? s.attributeName() + " (" + s.name() + ")" : key) + " to level " + level;
			}
			case AMOUNT -> {
				Shard s = d.byId(key);
				yield amount + " × " + (s != null ? s.name() : key);
			}
			case STAT -> (level == 10 ? "Max " : "") + displayStat(key) + (level == 10 ? "" : " to level " + level);
			case GROUP -> {
				String[] kv = key.split(":", 2);
				String what = kv.length == 2 && kv[0].equals("rarity") ? rarityLabel(kv[1]) : (kv.length == 2 ? kv[1] : key);
				yield "All " + what + " attributes" + (level == 10 ? "" : " to level " + level);
			}
		};
	}

	/** "Hunting Fortune" wird für Spieler als "Hunter Fortune" gezeigt. */
	static String displayStat(String stat) {
		return stat.equalsIgnoreCase("hunting fortune") ? "Hunter Fortune" : stat;
	}

	private static String rarityLabel(String r) {
		try {
			return Rarity.valueOf(r.toUpperCase(Locale.ROOT)).label();
		} catch (IllegalArgumentException e) {
			return r;
		}
	}

	public Goal copy() {
		Goal g = new Goal(null, type, key);
		g.level = level;
		g.amount = amount;
		g.excluded.addAll(excluded);
		g.paused = paused;
		g.onHud = onHud;
		return g;
	}
}
