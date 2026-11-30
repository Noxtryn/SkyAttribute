package dev.skyattribute.read;

import dev.skyattribute.data.Shard;
import dev.skyattribute.data.ShardData;

import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Erkennt einen Shard in einem Item. Kandidaten in dieser Reihenfolge:
 * <ol>
 * <li>ID-Zeile der Lore "RARE FOREST SHARD (ID R34)" (Format laut NEU-REPO) → HIGH</li>
 * <li>Attribut-Schlüssel in den Item-Daten (attributes: {animal_fortune: 1}) → HIGH</li>
 * <li>Name "Wild Hog Shard" (auch mit Anzahl davor/dahinter) → MEDIUM</li>
 * <li>erste Lore-Zeile "Animal Fortune IV" (Attribut-Name + Level) → MEDIUM</li>
 * </ol>
 * Level: Item-Daten, sonst römische Zahl in der ersten Lore-Zeile. Anzahl: mehrere Muster (Lore, Name, Stapelgröße);
 * woher sie kommt, steht in {@link Hit#countFrom}.
 */
public final class ShardItemReader {
	/** Format laut NEU-REPO; tolerant gegenüber Leerzeichen und Groß/klein. */
	static final Pattern ID_LINE = Pattern.compile("(?i)\\b(COMMON|UNCOMMON|RARE|EPIC|LEGENDARY)\\b.*?\\bSHARD\\b\\s*\\(\\s*ID\\s*([CUREL]\\d{1,3})\\s*\\)");
	private static final Pattern NAME_SHARD = Pattern.compile(
			"(?i)^(?:([\\d,]+)\\s*x\\s+)?(.+?)\\s+shards?(?:\\s*(?:x\\s*([\\d,]+)|\\(([\\d,]+)\\)))?$");
	private static final Pattern ATTR_LEVEL = Pattern.compile("^(.+?)\\s+([IVXL]{1,4}|\\d{1,2})$");
	/** Anzahl in der Lore (Annahmen; mehrere Wörter, weil das Hypixel-Format unbekannt ist). */
	private static final List<Pattern> LORE_COUNT = List.of(
			Pattern.compile("(?i)^(?:owned|amount|you have|stored|in box|quantity|count|shards owned|total|have)\\s*:?\\s*x?([\\d,]+)\\b"),
			Pattern.compile("(?i)\\byou (?:have|own)\\s+x?([\\d,]+)\\b"));

	/**
	 * Treffer: Shard, Level, Anzahl (0 = unbekannt), woher die Anzahl kommt, Sicherheit, wie erkannt. {@code levelKnown}: das
	 * Level steht wirklich da (auch 0 = noch gesperrt); {@code enabled}: an/aus im Attribute Menu (null = unbekannt).
	 */
	public record Hit(Shard shard, int level, int count, String countFrom, Confidence confidence, String how, boolean levelKnown, Boolean enabled) {
		public Hit(Shard shard, int level, int count, String countFrom, Confidence confidence, String how) {
			this(shard, level, count, countFrom, confidence, how, level > 0, null);
		}
	}

	/** Attribute Menu (Hypixel, learn-Ordner 2026-11-28): "Source: Grove Shard (C1)". */
	static final Pattern SOURCE_LINE = Pattern.compile("(?i)^source:\\s*(.+?)\\s+shard\\s*\\(\\s*([CUREL]\\d{1,3})\\s*\\)");
	/** "Attribute Level: 8" bzw. "Attribute Level: 10 (MAX!)". */
	private static final Pattern LEVEL_LINE = Pattern.compile("(?i)^attribute level:\\s*(\\d{1,2})");
	/** Gesperrt: "Syphon 1 shard to unlock!". */
	private static final Pattern LOCKED_LINE = Pattern.compile("(?i)^syphon \\d+ shards? to unlock");
	/** Hunting Box: "Attribute Maxed!". */
	private static final Pattern MAXED_LINE = Pattern.compile("(?i)^attribute maxed!?$");
	/** "Enabled: Yes" / "Enabled: No". */
	private static final Pattern ENABLED_LINE = Pattern.compile("(?i)^enabled:\\s*(yes|no)\\b");
	/** Attribut-Zeile: "Nocturnal Animal VIII" (Name im Attribute Menu) oder "Forest Fishing X (Fishing)" (Hunting Box). */
	private static final Pattern ATTR_ANY = Pattern.compile("^(.+?)\\s+([IVX]{1,4}|10|[1-9])(?:\\s*\\(([A-Za-z]+)\\))?$");

	private static final Map<ShardData, Map<String, Shard>> KEYS = new java.util.WeakHashMap<>();
	private static final Map<ShardData, Map<String, Shard>> ATTRS = new java.util.WeakHashMap<>();

	private ShardItemReader() {}

	public static Hit read(ShardData d, ItemView v) {
		if (v == null || v.empty()) return null;
		Shard s = null;
		Confidence conf = Confidence.LOW;
		String how = "";
		// 1. ID-Zeile (von hinten suchen: steht als letzte Zeile)
		for (int i = v.lore().size() - 1; i >= 0 && s == null; i--) {
			Matcher m = ID_LINE.matcher(v.lore().get(i));
			if (m.find()) {
				Shard x = d.byId(m.group(2).toUpperCase(Locale.ROOT));
				if (x != null) {
					s = x;
					conf = Confidence.HIGH;
					how = "id line";
				}
			}
		}
		// 1b. Attribute Menu: "Source: Grove Shard (C1)"
		for (int i = 0; i < v.lore().size() && s == null; i++) {
			Matcher m = SOURCE_LINE.matcher(v.lore().get(i));
			if (m.find()) {
				Shard x = d.byId(m.group(2).toUpperCase(Locale.ROOT));
				if (x != null) {
					s = x;
					conf = Confidence.HIGH;
					how = "source line";
				}
			}
		}
		// 2. Item-Daten
		int dataLevel = 0;
		for (var e : v.attributes().entrySet()) {
			Shard x = byAttributeKey(d, e.getKey());
			if (x == null) continue;
			if (s == null) {
				s = x;
				conf = Confidence.HIGH;
				how = "item data";
			}
			if (x == s) dataLevel = e.getValue();
		}
		// 3. Name
		int nameCount = 0;
		Matcher nm = NAME_SHARD.matcher(v.name());
		if (nm.matches()) {
			Shard x = byName(d, nm.group(2));
			String c = nm.group(1) != null ? nm.group(1) : nm.group(3) != null ? nm.group(3) : nm.group(4);
			if (c != null) nameCount = num(c);
			if (s == null && x != null) {
				s = x;
				conf = Confidence.MEDIUM;
				how = "name";
			}
		}
		// 4. erste Lore-Zeile = Attribut + Level
		int loreLevel = 0;
		if (!v.lore().isEmpty()) {
			Matcher am = ATTR_LEVEL.matcher(v.lore().get(0));
			if (am.matches()) {
				Shard x = byAttributeName(d, am.group(1));
				int lv = Roman.parse(am.group(2));
				if (x != null && (s == null || x == s) && lv >= 1 && lv <= 10) {
					loreLevel = lv;
					if (s == null) {
						s = x;
						conf = Confidence.MEDIUM;
						how = "attribute line";
					}
				}
			}
		}
		// Hunting Box ohne ID-Zeile: Name = Shard-Name ("Verdant") und eine "Owned:"-Zeile
		if (s == null && d.byName(v.name()) != null && v.lore().stream().anyMatch(l -> l.toLowerCase(Locale.ROOT).startsWith("owned:"))) {
			s = d.byName(v.name());
			conf = Confidence.MEDIUM;
			how = "box name";
		}
		if (s == null) return null;
		int level = dataLevel > 0 ? dataLevel : loreLevel;
		boolean levelKnown = level > 0;
		Boolean enabled = null;
		boolean locked = false, maxed = false;
		int lineLevel = -1, attrLevel = -1;
		Matcher nameAttr = ATTR_ANY.matcher(v.name());
		if (nameAttr.matches() && nameAttr.group(1).equalsIgnoreCase(s.attributeName())) attrLevel = Roman.parse(nameAttr.group(2));
		for (String line : v.lore()) {
			Matcher m;
			if ((m = LEVEL_LINE.matcher(line)).find()) lineLevel = Integer.parseInt(m.group(1));
			else if (LOCKED_LINE.matcher(line).find()) locked = true;
			else if (MAXED_LINE.matcher(line).find()) maxed = true;
			else if ((m = ENABLED_LINE.matcher(line)).find()) enabled = m.group(1).equalsIgnoreCase("yes");
			else if (attrLevel < 0 && (m = ATTR_ANY.matcher(line)).matches() && m.group(1).equalsIgnoreCase(s.attributeName())) {
				attrLevel = Roman.parse(m.group(2));
			}
		}
		if (dataLevel <= 0) {
			if (lineLevel >= 0) {
				level = lineLevel;
				levelKnown = true;
			} else if (maxed) {
				level = 10;
				levelKnown = true;
			} else if (attrLevel >= 1 && attrLevel <= 10) {
				level = attrLevel;
				levelKnown = true;
			} else if (locked) {
				level = 0;
				levelKnown = true;
			}
		}
		// Anzahl: Lore > Name > Stapelgröße
		int count = 0;
		String from = "";
		for (String line : v.lore()) {
			for (Pattern p : LORE_COUNT) {
				Matcher m = p.matcher(line);
				if (m.find()) {
					count = num(m.group(1));
					from = "lore";
					break;
				}
			}
			if (count > 0) break;
		}
		if (count == 0 && nameCount > 0) {
			count = nameCount;
			from = "name";
		}
		if (count == 0 && v.count() > 0) {
			count = v.count();
			from = "stack";
		}
		return new Hit(s, Math.min(10, level), count, from, conf, how, levelKnown, enabled);
	}

	static int num(String s) {
		try {
			return Integer.parseInt(s.replace(",", "").replace(".", ""));
		} catch (NumberFormatException e) {
			return 0;
		}
	}

	private static synchronized Map<String, Shard> index(Map<ShardData, Map<String, Shard>> cache, ShardData d, boolean key) {
		return cache.computeIfAbsent(d, x -> {
			Map<String, Shard> m = new HashMap<>();
			for (Shard s : x.all()) m.put((key ? s.attributeKey() : s.attributeName()).toLowerCase(Locale.ROOT), s);
			return m;
		});
	}

	public static Shard byAttributeKey(ShardData d, String key) {
		return key == null ? null : index(KEYS, d, true).get(key.toLowerCase(Locale.ROOT));
	}

	public static Shard byAttributeName(ShardData d, String name) {
		return name == null ? null : index(ATTRS, d, false).get(name.trim().toLowerCase(Locale.ROOT));
	}

	/** Shard-Name, tolerant: "Wild Hog", "a Wild Hog", "Rare Newt" (Wörter vorne werden nacheinander weggelassen). */
	public static Shard byName(ShardData d, String name) {
		String n = name.trim();
		while (!n.isEmpty()) {
			Shard s = d.byName(n);
			if (s != null) return s;
			int sp = n.indexOf(' ');
			if (sp < 0) break;
			n = n.substring(sp + 1);
		}
		return null;
	}
}
