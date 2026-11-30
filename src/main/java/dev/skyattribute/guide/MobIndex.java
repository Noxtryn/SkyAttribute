package dev.skyattribute.guide;

import dev.skyattribute.data.Shard;
import dev.skyattribute.data.ShardData;
import dev.skyattribute.data.Source;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Mob-Name am Namensschild → Shard. Aus den Daten: der Mob jeder Fundort-Zeile ("Howling Spirit or Pack Spirit" zählt doppelt)
 * und der Shard-Name selbst (viele Jagd-Mobs heißen wie ihr Shard). Schreibweisen: ohne Groß/klein, Apostroph, Mehrzahl-s.
 * Einmal gebaut; die Zuordnung je Schild-Text merkt sich der Aufrufer.
 */
public final class MobIndex {
	private final Map<String, Shard> byName = new HashMap<>();

	public MobIndex(ShardData d) {
		for (Shard s : d.all()) {
			put(s.name(), s, false);
			for (Source src : s.sources()) {
				if (src.mob() == null) continue;
				for (String part : src.mob().split(",| or | and ")) put(part, s, true);
			}
		}
	}

	private void put(String name, Shard s, boolean fromSource) {
		String k = norm(name);
		if (k.length() < 3) return;
		// ein Mob, der mehrere Shards gibt, gehört dem, dessen Name er trägt
		Shard old = byName.get(k);
		if (old != null && !fromSource) byName.put(k, s);
		else if (old == null) byName.put(k, s);
		if (k.endsWith("s") && k.length() > 4) byName.putIfAbsent(k.substring(0, k.length() - 1), s);
	}

	/** Shard zum Mob-Namen, oder null. */
	public Shard shardOf(String mobName) {
		if (mobName == null) return null;
		String k = norm(mobName);
		Shard s = byName.get(k);
		if (s == null && k.endsWith("s")) s = byName.get(k.substring(0, k.length() - 1));
		return s;
	}

	public int size() {
		return byName.size();
	}

	static String norm(String s) {
		return s.toLowerCase(Locale.ROOT).replace("'", "").replaceAll("[^a-z0-9]+", " ").trim();
	}

	/**
	 * Der Mob-Name aus dem Text eines Namensschilds: "[Lv1] 🍃10♥ Phanpyre 200/200❤" → "Phanpyre", "Mountain Goat 5M/5M❤" →
	 * "Mountain Goat". Leer für ein Schild ohne Namen und für Haustiere ("[Lv100] Golden Dragon": Level, aber keine Lebenspunkte).
	 */
	public static String mobName(String plain) {
		if (plain == null) return "";
		if (plain.startsWith("[Lv") && plain.indexOf('❤') < 0) return "";
		StringBuilder b = new StringBuilder();
		for (String tok : plain.split(" ")) {
			boolean word = !tok.isEmpty() && !tok.equals("SPARKLING");
			for (int i = 0; word && i < tok.length(); i++) {
				char ch = tok.charAt(i);
				word = Character.isLetter(ch) || ch == '\'' || ch == '-';
			}
			if (word) {
				if (!b.isEmpty()) b.append(' ');
				b.append(tok);
			} else if (!b.isEmpty()) break;
		}
		return b.toString();
	}
}
