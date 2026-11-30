package dev.skyattribute.data;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.TreeSet;

/**
 * Suche, Filter und Sortierung über die Shards. Ohne Minecraft, getestet. Veränderlich (ein Objekt je Übersicht);
 * {@link #run} nur bei Änderung aufrufen, nie im Frame.
 */
public final class ShardQuery {
	public enum Sort {
		ID("ID"), NAME("Name"), RARITY("Rarity");

		public final String label;

		Sort(String label) {
			this.label = label;
		}
	}

	public enum Availability {
		ANY, FUSION_ONLY, DIRECT
	}

	public String text = "";
	public final Set<Rarity> rarities = EnumSet.noneOf(Rarity.class);
	public final Set<Category> categories = EnumSet.noneOf(Category.class);
	public final Set<String> skills = new TreeSet<>();
	public final Set<String> families = new TreeSet<>();
	public final Set<Source.Kind> sourceKinds = EnumSet.noneOf(Source.Kind.class);
	public final Set<String> islands = new TreeSet<>();
	public Availability availability = Availability.ANY;
	public boolean favoritesOnly;
	public Sort sort = Sort.ID;

	/** Gibt es einen aktiven Filter (Suche zählt nicht)? */
	public boolean hasFilters() {
		return !rarities.isEmpty() || !categories.isEmpty() || !skills.isEmpty() || !families.isEmpty() || !sourceKinds.isEmpty()
				|| !islands.isEmpty() || availability != Availability.ANY || favoritesOnly;
	}

	public void clearFilters() {
		rarities.clear();
		categories.clear();
		skills.clear();
		families.clear();
		sourceKinds.clear();
		islands.clear();
		availability = Availability.ANY;
		favoritesOnly = false;
	}

	/** Führt Suche, Filter und Sortierung aus. {@code favorites}: Shard-IDs (darf leer sein). */
	public List<Shard> run(ShardData data, Set<String> favorites) {
		List<Shard> base = search(data, text);
		List<Shard> out = new ArrayList<>(base.size());
		for (Shard s : base) if (matches(s, favorites)) out.add(s);
		boolean searching = text != null && !text.isBlank();
		// Bei einer Suche bleibt die Treffer-Reihenfolge (beste zuerst), solange nach ID sortiert wird
		if (!(searching && sort == Sort.ID)) out.sort(comparator(sort));
		return out;
	}

	/** Suche mit Alias: alle Wörter müssen vorkommen; eine reine ID ("R6") findet genau diesen Shard. */
	public static List<Shard> search(ShardData data, String query) {
		if (query == null || query.isBlank()) return data.all();
		String q = query.trim();
		if (q.matches("(?i)[curel]\\d{1,3}")) {
			Shard s = data.byId(q.toUpperCase(Locale.ROOT));
			if (s != null) return List.of(s);
		}
		return data.search(StatAlias.normalize(q));
	}

	public boolean matches(Shard s, Set<String> favorites) {
		if (!rarities.isEmpty() && !rarities.contains(s.rarity())) return false;
		if (!categories.isEmpty() && !categories.contains(s.category())) return false;
		if (!skills.isEmpty() && (s.skill() == null || !skills.contains(s.skill()))) return false;
		if (!families.isEmpty()) {
			boolean any = false;
			for (String f : s.families()) if (families.contains(f)) any = true;
			if (!any) return false;
		}
		if (!sourceKinds.isEmpty()) {
			boolean any = false;
			for (Source src : s.sources()) if (sourceKinds.contains(src.kind())) any = true;
			if (!any) return false;
		}
		if (!islands.isEmpty()) {
			boolean any = false;
			for (String i : s.islands()) if (islands.contains(i)) any = true;
			if (!any) return false;
		}
		if (availability == Availability.FUSION_ONLY && !s.fusionOnly()) return false;
		if (availability == Availability.DIRECT && s.fusionOnly()) return false;
		if (favoritesOnly && (favorites == null || !favorites.contains(s.id()))) return false;
		return true;
	}

	public static Comparator<Shard> comparator(Sort sort) {
		Comparator<Shard> byId = Comparator.comparingInt((Shard s) -> s.rarity().ordinal()).thenComparingInt(ShardQuery::idNumber);
		return switch (sort) {
			case ID -> byId;
			case NAME -> Comparator.comparing(Shard::name, String.CASE_INSENSITIVE_ORDER);
			case RARITY -> Comparator.comparingInt((Shard s) -> -s.rarity().ordinal()).thenComparing(byId);
		};
	}

	/** Zahl hinter dem Buchstaben der ID ("R12" -> 12). */
	public static int idNumber(Shard s) {
		try {
			return Integer.parseInt(s.id().substring(1));
		} catch (NumberFormatException e) {
			return 0;
		}
	}

	// ------------------------------------------------------------------ Werte für Filter-Abzeichen

	public static List<String> allSkills(ShardData d) {
		Set<String> s = new TreeSet<>();
		for (Shard x : d.all()) if (x.skill() != null) s.add(x.skill());
		return List.copyOf(s);
	}

	public static List<String> allFamilies(ShardData d) {
		return List.copyOf(d.familyIndex().keySet());
	}

	public static List<String> allIslands(ShardData d) {
		Set<String> s = new LinkedHashSet<>(new TreeSet<>(d.islandIndex().keySet()));
		return List.copyOf(s);
	}

	// ------------------------------------------------------------------ Stat-Ansicht und Fähigkeiten

	/** Ein Shard mit seinem Effekt für einen Stat. */
	public record StatEntry(Shard shard, Effect effect) {}

	/** Shards zu einem Stat (Alias erlaubt), sortiert nach dem Wert auf Level 10 (größter zuerst). */
	public static List<StatEntry> byStat(ShardData d, String stat) {
		String want = StatAlias.canonical(stat);
		List<StatEntry> out = new ArrayList<>();
		for (Shard s : d.all()) {
			for (Effect e : s.effects()) {
				if (e.kind() == Effect.Kind.STAT && e.stat().equalsIgnoreCase(want)) out.add(new StatEntry(s, e));
			}
		}
		out.sort(Comparator.comparingDouble((StatEntry e) -> -e.effect().level10()).thenComparing(e -> e.shard(), comparator(Sort.ID)));
		return out;
	}

	/** Shards, deren Fähigkeit kein Stat ist (Satz-Effekte), gefiltert nach {@code text}. */
	public static List<Shard> abilities(ShardData d, String text) {
		String q = text == null ? "" : text.trim().toLowerCase(Locale.ROOT);
		List<Shard> out = new ArrayList<>();
		for (Shard s : d.all()) {
			boolean textEffect = s.effects().isEmpty() || s.effects().stream().anyMatch(e -> e.kind() == Effect.Kind.TEXT);
			if (!textEffect) continue;
			if (!q.isEmpty()) {
				String hay = (s.name() + " " + s.attributeName() + " " + s.effectText()).toLowerCase(Locale.ROOT);
				boolean all = true;
				for (String w : q.split("\\s+")) if (!hay.contains(w)) all = false;
				if (!all) continue;
			}
			out.add(s);
		}
		out.sort(Comparator.comparing(Shard::attributeName, String.CASE_INSENSITIVE_ORDER));
		return out;
	}
}
