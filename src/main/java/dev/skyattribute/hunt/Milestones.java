package dev.skyattribute.hunt;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.skyattribute.read.ItemView;
import dev.skyattribute.read.Roman;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Die Milestones aus David's Cloak, wie das Spiel sie zeigt (je Profil, mit Lesezeit). Es sind die Milestones des Spiels, keine
 * eigenen: Name, nächste Stufe, Fortschritt ("2,666/3k") oder "Max level reached!". Ohne Minecraft, getestet ({@code HuntTest}).
 * <p>
 * <b>Echt gesehen</b> (learn-Ordner, 28.11.2026): sieben Einträge in den Slots 19 bis 25 des Menüs "David's Cloak", je ein Item
 * "&lt;Name&gt; Milestones" mit Lore-Zeilen "Progress to Milestone XXVII: 88.9%" und "2,666/3k" oder "Max level reached!".
 * Bewusst <b>keine Vorhersage</b> ("dein Plan bringt Attribute Stacks auf XXVII"): wie das Spiel "Attribute Stacks" zählt, ist an den
 * echten Daten nicht belegt (siehe docs/ENTSCHEIDUNGEN.md).
 */
public final class Milestones {
	/** Die sieben Milestones des Spiels in der Reihenfolge des Menüs. */
	public static final List<String> KNOWN = List.of("Attribute Menu", "Attribute Stacks", "Combat Hunts", "Fishing Hunts", "Forest Hunts",
			"Trap Hunts", "Salt Hunts");

	/**
	 * Ein Milestone. {@code max}: höchste Stufe erreicht (dann sind {@code next}, {@code current}, {@code target} 0).
	 * {@code next}: die Stufe, auf die der Fortschritt zielt (XXVII = 27). {@code percent}: wie das Spiel ihn schreibt (88.9).
	 */
	public record Row(String name, boolean max, int next, long current, long target, double percent) {
		public boolean hasProgress() {
			return !max && target > 0;
		}
	}

	private static final Pattern PROGRESS = Pattern.compile("(?i)^progress to milestone\\s+([IVXLC]+|\\d+)\\s*:\\s*([\\d.,]+)\\s*%");
	private static final Pattern COUNT = Pattern.compile("^([\\d.,]+\\s*[kKmM]?)\\s*/\\s*([\\d.,]+\\s*[kKmM]?)$");
	private static final Pattern MAXED = Pattern.compile("(?i)^max level reached!?$");
	private static final Pattern SUFFIX = Pattern.compile("(?i) Milestones$");

	private final Map<String, Row> rows = new LinkedHashMap<>();
	private long readAt;
	private int revision;

	public synchronized int revision() {
		return revision;
	}

	/** Wann David's Cloak zuletzt gelesen wurde (0 = nie). */
	public synchronized long readAt() {
		return readAt;
	}

	public synchronized boolean known() {
		return !rows.isEmpty();
	}

	public synchronized Row row(String name) {
		return rows.get(key(name));
	}

	/** Die gelesenen Zeilen: zuerst die bekannten sieben in Menü-Reihenfolge (nur gelesene), danach unbekannte neue. */
	public synchronized List<Row> rows() {
		List<Row> out = new ArrayList<>();
		for (String k : KNOWN) {
			Row r = rows.get(key(k));
			if (r != null) out.add(r);
		}
		for (Row r : rows.values()) if (!KNOWN.contains(r.name())) out.add(r);
		return out;
	}

	/** Ersetzt die Zeilen, die im Menü stehen (andere bleiben); true bei Änderung. */
	public synchronized boolean apply(List<Row> read, long now) {
		boolean ch = readAt == 0 || now - readAt > 60_000;
		for (Row r : read) {
			Row old = rows.put(key(r.name()), r);
			if (!r.equals(old)) ch = true;
		}
		readAt = now;
		if (ch) revision++;
		return ch;
	}

	public synchronized void clear() {
		rows.clear();
		readAt = 0;
		revision++;
	}

	private static String key(String name) {
		return name.toLowerCase(Locale.ROOT);
	}

	// ------------------------------------------------------------------ lesen

	/** Das Ergebnis eines Menüs: gelesene Zeilen und Texte von Einträgen, die wir nicht verstehen (für den learn-Ordner). */
	public record Reading(List<Row> rows, List<String> unknown) {}

	public static boolean isCloakTitle(String title) {
		if (title == null) return false;
		String t = ItemView.strip(title).replace('’', '\'').toLowerCase(Locale.ROOT);
		return t.equals("david's cloak") || t.startsWith("david's cloak ["); // der Nachbau hängt " [DEMO rebuild]" an
	}

	/** Die Einträge von David's Cloak lesen. */
	public static Reading read(List<ItemView> views) {
		List<Row> rows = new ArrayList<>();
		List<String> unknown = new ArrayList<>();
		for (ItemView v : views) {
			if (v == null || !SUFFIX.matcher(v.name()).find()) continue;
			String name = SUFFIX.matcher(v.name()).replaceFirst("").trim();
			if (name.isEmpty()) continue;
			boolean max = false;
			int next = 0;
			long cur = 0, target = 0;
			double pct = 0;
			boolean progress = false;
			for (String l : v.lore()) {
				Matcher p = PROGRESS.matcher(l);
				if (p.find()) {
					next = Math.max(0, Roman.parse(p.group(1).toUpperCase(Locale.ROOT)));
					pct = number(p.group(2));
					progress = true;
					continue;
				}
				Matcher c = COUNT.matcher(l);
				if (c.find()) {
					cur = (long) count(c.group(1));
					target = (long) count(c.group(2));
					continue;
				}
				if (MAXED.matcher(l).find()) max = true;
			}
			if (max) rows.add(new Row(name, true, 0, 0, 0, 100));
			else if (progress && target > 0) rows.add(new Row(name, false, next, cur, target, pct));
			else unknown.add(v.text());
		}
		return new Reading(rows, unknown);
	}

	/** "2,666" → 2666; "3k" → 3000; "1.5k" → 1500; "1.2m" → 1200000. */
	static double count(String s) {
		String t = s.trim().toLowerCase(Locale.ROOT);
		double mult = 1;
		if (t.endsWith("k")) {
			mult = 1_000;
			t = t.substring(0, t.length() - 1);
		} else if (t.endsWith("m")) {
			mult = 1_000_000;
			t = t.substring(0, t.length() - 1);
		}
		return number(t.trim()) * mult;
	}

	private static double number(String s) {
		try {
			return Double.parseDouble(s.replace(",", ""));
		} catch (NumberFormatException e) {
			return 0;
		}
	}

	// ------------------------------------------------------------------ Anzeige

	/** "2,666 / 3,000" bzw. "Max". */
	public static String progressText(Row r) {
		if (r.max()) return "Max";
		if (!r.hasProgress()) return "?";
		return String.format(Locale.ROOT, "%,d / %,d", r.current(), r.target());
	}

	/** Römisch ("XXVII") für die nächste Stufe; 0 = leer. */
	public static String roman(int n) {
		if (n <= 0 || n > 399) return "";
		int[] v = {100, 90, 50, 40, 10, 9, 5, 4, 1};
		String[] s = {"C", "XC", "L", "XL", "X", "IX", "V", "IV", "I"};
		StringBuilder b = new StringBuilder();
		for (int i = 0; i < v.length; i++) while (n >= v[i]) {
			b.append(s[i]);
			n -= v[i];
		}
		return b.toString();
	}

	// ------------------------------------------------------------------ JSON

	public synchronized JsonObject toJson() {
		JsonObject o = new JsonObject();
		o.addProperty("readAt", readAt);
		JsonArray a = new JsonArray();
		for (Row r : rows.values()) {
			JsonObject x = new JsonObject();
			x.addProperty("name", r.name());
			x.addProperty("max", r.max());
			x.addProperty("next", r.next());
			x.addProperty("cur", r.current());
			x.addProperty("target", r.target());
			x.addProperty("pct", r.percent());
			a.add(x);
		}
		o.add("rows", a);
		return o;
	}

	public static Milestones fromJson(JsonObject o) {
		Milestones m = new Milestones();
		if (o == null) return m;
		try {
			m.readAt = o.has("readAt") ? o.get("readAt").getAsLong() : 0;
			if (o.get("rows") instanceof JsonArray a) {
				for (JsonElement e : a) {
					try {
						if (!(e instanceof JsonObject x) || !x.has("name")) continue;
						Row r = new Row(x.get("name").getAsString(), x.has("max") && x.get("max").getAsBoolean(), x.has("next") ? x.get("next").getAsInt() : 0,
								x.has("cur") ? x.get("cur").getAsLong() : 0, x.has("target") ? x.get("target").getAsLong() : 0,
								x.has("pct") ? x.get("pct").getAsDouble() : 0);
						m.rows.put(key(r.name()), r);
					} catch (RuntimeException ignored) {
						// ein kaputter Eintrag: überspringen
					}
				}
			}
		} catch (RuntimeException ignored) {
			// kaputte Datei: so viel wie gelesen ist
		}
		return m;
	}
}
