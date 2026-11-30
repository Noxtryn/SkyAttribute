package dev.skyattribute.data;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Andere Namen für Stats, wie Spieler sie sagen. Suche und später der Planer verstehen beide.
 * Schlüssel und Werte in Kleinbuchstaben; Wert = Name in den Daten.
 */
public final class StatAlias {
	private static final Map<String, String> ALIASES = new LinkedHashMap<>();

	static {
		ALIASES.put("hunter fortune", "hunting fortune");
		ALIASES.put("hunt fortune", "hunting fortune");
		ALIASES.put("hunter wisdom", "hunting wisdom");
		ALIASES.put("mf", "magic find");
		ALIASES.put("cd", "crit damage");
		ALIASES.put("critical damage", "crit damage");
		ALIASES.put("int", "intelligence");
		ALIASES.put("str", "strength");
		ALIASES.put("def", "defense");
		ALIASES.put("hp", "health");
		ALIASES.put("scc", "sea creature chance");
		ALIASES.put("ff", "farming fortune");
		ALIASES.put("mining fort", "mining fortune");
	}

	private StatAlias() {}

	/** Ersetzt bekannte andere Namen im Suchtext durch die Namen der Daten. */
	public static String normalize(String query) {
		String q = " " + query.toLowerCase(Locale.ROOT).trim().replaceAll("\\s+", " ") + " ";
		for (Map.Entry<String, String> e : ALIASES.entrySet()) {
			q = q.replace(" " + e.getKey() + " ", " " + e.getValue() + " ");
		}
		return q.trim();
	}

	/** Name in den Daten für einen Stat-Namen oder Alias (oder der Name selbst). */
	public static String canonical(String stat) {
		String n = stat.toLowerCase(Locale.ROOT).trim();
		return ALIASES.getOrDefault(n, n);
	}

	public static Map<String, String> all() {
		return java.util.Collections.unmodifiableMap(ALIASES);
	}
}
