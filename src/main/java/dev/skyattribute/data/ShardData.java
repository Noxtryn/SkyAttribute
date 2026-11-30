package dev.skyattribute.data;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;

/**
 * Alle Shard-Daten, unveränderlich nach dem Laden. Alles Spätere (Lexikon, Fusion, Planer, HUD) liest nur von hier.
 */
public final class ShardData {
	/** Herkunft einer Quelle (Name, Lizenz, Commit, Datum). */
	public record SourceInfo(String key, String name, String licence, String url, String commit, String date) {}

	private final int format;
	private final String generated;
	private final List<SourceInfo> sources;
	private final List<Shard> shards;
	private final Map<Rarity, int[]> levels;
	private final Recipes recipes;
	private final Map<String, Shard> byId = new HashMap<>();
	private final Map<String, Shard> byName = new HashMap<>();
	private final Map<String, Shard> byBazaar = new HashMap<>();
	private final Map<String, List<Shard>> byStat;
	private final Map<String, List<Shard>> byFamily;
	private final Map<String, List<Shard>> byIsland;
	private final String[] searchText; // je Shard: alles Durchsuchbare in Kleinbuchstaben

	private final List<Region> regions;

	ShardData(int format, String generated, List<SourceInfo> sources, List<Shard> shards, Map<Rarity, int[]> levels, Recipes recipes,
			List<Region> regions) {
		this.regions = List.copyOf(regions);
		this.format = format;
		this.generated = generated;
		this.sources = List.copyOf(sources);
		this.shards = List.copyOf(shards);
		this.levels = Collections.unmodifiableMap(new EnumMap<>(levels));
		this.recipes = recipes;
		Map<String, List<Shard>> stat = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
		Map<String, List<Shard>> fam = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
		Map<String, List<Shard>> isl = new LinkedHashMap<>();
		searchText = new String[shards.size()];
		for (Shard s : shards) {
			byId.put(s.id(), s);
			byName.put(s.name().toLowerCase(Locale.ROOT), s);
			byBazaar.put(s.bazaarId(), s);
			StringBuilder sb = new StringBuilder();
			sb.append(s.id()).append(' ').append(s.name()).append(' ').append(s.attributeName()).append(' ');
			if (s.attributeKey() != null) sb.append(s.attributeKey().replace('_', ' ')).append(' ');
			for (Effect e : s.effects()) {
				if (e.kind() == Effect.Kind.STAT) add(stat, e.stat(), s);
				sb.append(e.stat()).append(' ');
			}
			for (String f : s.families()) {
				add(fam, f, s);
				sb.append(f).append(' ');
			}
			for (String i : s.islands()) add(isl, i, s);
			searchText[s.index()] = sb.toString().toLowerCase(Locale.ROOT);
		}
		byStat = freeze(stat);
		byFamily = freeze(fam);
		byIsland = freeze(isl);
	}

	private static void add(Map<String, List<Shard>> m, String key, Shard s) {
		List<Shard> l = m.computeIfAbsent(key, k -> new ArrayList<>());
		if (!l.contains(s)) l.add(s);
	}

	private static Map<String, List<Shard>> freeze(Map<String, List<Shard>> m) {
		Map<String, List<Shard>> out = m instanceof TreeMap ? new TreeMap<>(String.CASE_INSENSITIVE_ORDER) : new LinkedHashMap<>();
		m.forEach((k, v) -> out.put(k, List.copyOf(v)));
		return Collections.unmodifiableMap(out);
	}

	public int format() {
		return format;
	}

	/** Datum, an dem die Daten gebaut wurden (ISO). */
	public String generated() {
		return generated;
	}

	public List<SourceInfo> sources() {
		return sources;
	}

	public List<Shard> all() {
		return shards;
	}

	public int size() {
		return shards.size();
	}

	public Shard get(int index) {
		return index >= 0 && index < shards.size() ? shards.get(index) : null;
	}

	/** Nach Shard-ID ("C1"). */
	public Shard byId(String id) {
		return byId.get(id);
	}

	/** Nach Name, ohne Groß/klein ("grove"). */
	public Shard byName(String name) {
		return name == null ? null : byName.get(name.toLowerCase(Locale.ROOT));
	}

	public Shard byBazaarId(String bazaarId) {
		return byBazaar.get(bazaarId);
	}

	/** Shards zum Ausgeben bis Level 10, je Level. */
	public int[] levelTable(Rarity r) {
		return levels.get(r).clone();
	}

	/** Shards bis Level {@code level} insgesamt. */
	public int shardsForLevel(Rarity r, int level) {
		int[] t = levels.get(r);
		int sum = 0;
		for (int i = 0; i < Math.min(level, t.length); i++) sum += t[i];
		return sum;
	}

	public Recipes recipes() {
		return recipes;
	}

	/** Regionen (Inseln) mit Erkennungs-Regel; siehe {@link Region#detect}. */
	public List<Region> regions() {
		return regions;
	}

	/** Stat -> alle Shards, die ihn geben (nur sauber erkannte Stats). Sortiert nach Stat-Name. */
	public Map<String, List<Shard>> statIndex() {
		return byStat;
	}

	public List<Shard> withStat(String stat) {
		return byStat.getOrDefault(stat, List.of());
	}

	public Map<String, List<Shard>> familyIndex() {
		return byFamily;
	}

	/** Insel -> Shards, die dort (laut Fundorten) zu finden sind. */
	public Map<String, List<Shard>> islandIndex() {
		return byIsland;
	}

	/**
	 * Suche nach Name, Attribut, Stat, Familie oder ID. Alle Wörter müssen vorkommen.
	 * Reihenfolge: Name gleich, Name beginnt so, ID gleich, sonst Treffer im Text; danach nach ID-Reihenfolge.
	 */
	public List<Shard> search(String query) {
		if (query == null || query.isBlank()) return shards;
		String q = query.trim().toLowerCase(Locale.ROOT);
		String[] words = q.split("\\s+");
		List<Shard> hits = new ArrayList<>();
		for (Shard s : shards) {
			String t = searchText[s.index()];
			boolean all = true;
			for (String w : words) {
				if (!t.contains(w)) {
					all = false;
					break;
				}
			}
			if (all) hits.add(s);
		}
		hits.sort((a, b) -> Integer.compare(rank(a, q), rank(b, q)));
		return hits;
	}

	private static int rank(Shard s, String q) {
		String n = s.name().toLowerCase(Locale.ROOT);
		if (n.equals(q)) return 0;
		if (s.id().equalsIgnoreCase(q)) return 1;
		if (n.startsWith(q)) return 2;
		if (s.attributeName().toLowerCase(Locale.ROOT).startsWith(q)) return 3;
		return 4;
	}
}
