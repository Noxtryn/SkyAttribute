package dev.skyattribute.read;

import dev.skyattribute.data.ShardData;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Liest ein offenes Menü (Titel + Slots). Erkennt die Art am Titel (Annahmen, mehrere Muster) und sammelt Shards,
 * Attribut-Level, Slayer- und Skill-Level. Ohne Minecraft, getestet.
 */
public final class MenuReader {
	public enum Kind {
		HUNTING_BOX("Hunting Box"), ATTRIBUTE_MENU("Attribute Menu"), SLAYER("Slayer menu"), SKILLS("Skill menu"), STATS("Stats menu"),
		OTHER("Other menu");

		public final String label;

		Kind(String label) {
			this.label = label;
		}
	}

	/** Annahmen zu den Menütiteln. Reihenfolge zählt (Attribute vor Hunting, weil beide "Hunting" enthalten können). */
	private static final List<Map.Entry<Pattern, Kind>> TITLES = List.of(
			// "Attribute Menu Milestones" (erreichbar über David's Cloak) ist ein anderes Menü (echte Daten, Phase 10)
			Map.entry(Pattern.compile("(?i)\\battribute(s| menu)\\b(?!.*\\bmilestones?\\b)"), Kind.ATTRIBUTE_MENU),
			Map.entry(Pattern.compile("(?i)\\bhunting box\\b"), Kind.HUNTING_BOX),
			Map.entry(Pattern.compile("(?i)\\bshard box\\b"), Kind.HUNTING_BOX),
			Map.entry(Pattern.compile("(?i)\\bstats & equipment\\b|\\byour (?:skyblock )?stats\\b"), Kind.STATS),
			// "Slayer" vorne (Maddox' Menü); Reise-Menüs wie "Wolf Slayer & Fishing Outpost (…)" nicht (echte Daten, Phase 11)
			Map.entry(Pattern.compile("(?i)^slayers?\\b(?!.*(?:outpost|&|warp))"), Kind.SLAYER),
			Map.entry(Pattern.compile("(?i)\\b(your skills|skills?)\\b"), Kind.SKILLS));
	private static final Pattern PAGE_TITLE = Pattern.compile("\\((\\d{1,2})\\s*/\\s*(\\d{1,2})\\)");
	private static final Pattern PAGE_WORD = Pattern.compile("(?i)\\bpage\\s+(\\d{1,2})(?:\\s*(?:/|of)\\s*(\\d{1,2}))?");
	private static final Pattern NEXT = Pattern.compile("(?i)^(next page|next|→|>>)$");
	private static final Pattern PREV = Pattern.compile("(?i)^(previous page|prev|back|←|<<)$");
	private static final Pattern ENABLED = Pattern.compile("(?i)\\b(click to disable|status:\\s*enabled|currently enabled|enabled|active)\\b");
	private static final Pattern DISABLED = Pattern.compile("(?i)\\b(click to enable|status:\\s*disabled|currently disabled|disabled|inactive)\\b");
	private static final Pattern FOUND = Pattern.compile("(?i)^attributes found:\\s*(\\d+)\\s*/\\s*(\\d+)");
	private static final Pattern MAXED_TOTAL = Pattern.compile("(?i)^attributes maxed:\\s*(\\d+)\\s*/\\s*(\\d+)");
	private static final Pattern BOX_KINDS = Pattern.compile("(?i)^shards:\\s*([\\d,]+)$");
	/** Stats-Menü: Zeile " Hunter Fortune 145" (ohne Doppelpunkt; Ausrüstung schreibt "Hunting Fortune: +26"). Annahme. */
	private static final Pattern STAT_HF = Pattern.compile("(?i)^\\s*hunt(?:er|ing) fortune\\s+([\\d,.]+)$");
	/** Irgendein Menü: "Hunter Fortune 145" / "Hunter Fortune: 145" (ohne "+": "+26" ist ein Bonus der Ausrüstung). */
	private static final Pattern ANY_HF = Pattern.compile("(?i)^\\s*(?:[^\\p{L}\\d\\s+]\\s*)?hunt(?:er|ing) fortune\\s*:?\\s*([\\d,]+(?:\\.\\d+)?)\\s*$");
	private static final Pattern LVL = Pattern.compile("(?i)\\b(?:lvl|level)\\s*:?\\s*(\\d{1,2}|[IVX]{1,4})\\b");
	private static final Pattern SKILL_NAME = Pattern.compile("(?i)^(Hunting|Combat|Mining|Farming|Foraging|Fishing|Enchanting|Alchemy|Taming|Carpentry|Runecrafting|Social)\\s+(\\d{1,2}|[IVXL]{1,6})$");
	/** Slayer-Bosse: Name im Menü → Schlüssel. */
	public static final Map<String, String> SLAYER_NAMES = new LinkedHashMap<>();

	static {
		SLAYER_NAMES.put("revenant", "zombie");
		SLAYER_NAMES.put("zombie", "zombie");
		SLAYER_NAMES.put("tarantula", "spider");
		SLAYER_NAMES.put("spider", "spider");
		SLAYER_NAMES.put("sven", "wolf");
		SLAYER_NAMES.put("wolf", "wolf");
		SLAYER_NAMES.put("voidgloom", "enderman");
		SLAYER_NAMES.put("enderman", "enderman");
		SLAYER_NAMES.put("inferno", "blaze");
		SLAYER_NAMES.put("blaze", "blaze");
		SLAYER_NAMES.put("riftstalker", "vampire");
		SLAYER_NAMES.put("vampire", "vampire");
	}

	/**
	 * {@code totals}: Zahlen aus dem Kopf-Item ("found", "maxed", "total" im Attribute Menu, "kinds" in der Hunting Box) und
	 * "hunterFortune" aus dem Stats-Menü.
	 */
	public record Result(Kind kind, List<ShardItemReader.Hit> shards, int page, int pages, Map<String, Integer> attributeLevels,
			Map<String, Boolean> attributeEnabled, Map<String, Integer> slayer, Map<String, Integer> skills, Confidence confidence,
			List<String> notes, boolean unclear, Map<String, Integer> totals) {
		public int shardCount() {
			return shards.stream().mapToInt(ShardItemReader.Hit::count).sum();
		}
	}

	private MenuReader() {}

	/** Hunter Fortune aus einem beliebigen Menü (Name oder Lore eines Items), -1 = nicht da. Tolerant; die Herkunft merkt der Aufrufer. */
	public static int hunterFortune(List<ItemView> items) {
		for (ItemView v : items) {
			if (v == null) continue;
			Matcher m = ANY_HF.matcher(v.name());
			if (m.matches()) return (int) Math.round(Double.parseDouble(m.group(1).replace(",", "")));
			for (String l : v.lore()) {
				m = ANY_HF.matcher(l);
				if (m.matches()) return (int) Math.round(Double.parseDouble(m.group(1).replace(",", "")));
			}
		}
		return -1;
	}

	public static Kind classify(String title) {
		String t = ItemView.strip(title == null ? "" : title);
		for (Map.Entry<Pattern, Kind> e : TITLES) if (e.getKey().matcher(t).find()) return e.getValue();
		return Kind.OTHER;
	}

	public static Result read(ShardData d, String title, List<ItemView> slots) {
		Kind kind = classify(title);
		String t = ItemView.strip(title == null ? "" : title);
		List<ShardItemReader.Hit> shards = new ArrayList<>();
		Map<String, Integer> levels = new LinkedHashMap<>();
		Map<String, Boolean> enabled = new LinkedHashMap<>();
		Map<String, Integer> slayer = new LinkedHashMap<>();
		Map<String, Integer> skills = new LinkedHashMap<>();
		Map<String, Integer> totals = new LinkedHashMap<>();
		List<String> notes = new ArrayList<>();
		Confidence conf = Confidence.HIGH;
		int unknownShardLike = 0;
		int page = 0, pages = 0;
		Matcher pt = PAGE_TITLE.matcher(t);
		if (pt.find()) {
			page = Integer.parseInt(pt.group(1));
			pages = Integer.parseInt(pt.group(2));
		}
		boolean hasNext = false, hasPrev = false;
		int nextPage = 0;
		for (ItemView v : slots) {
			if (v == null || v.empty()) continue;
			if (NEXT.matcher(v.name()).matches()) {
				hasNext = true;
				for (String l : v.lore()) {
					Matcher m = PAGE_WORD.matcher(l);
					if (m.find()) nextPage = Integer.parseInt(m.group(1));
				}
				continue;
			}
			if (PREV.matcher(v.name()).matches()) {
				hasPrev = true;
				continue;
			}
			// Kopf-Items: Summen
			for (String l : v.lore()) {
				Matcher m;
				if ((m = FOUND.matcher(l)).find()) {
					totals.put("found", Integer.parseInt(m.group(1)));
					totals.put("total", Integer.parseInt(m.group(2)));
				} else if ((m = MAXED_TOTAL.matcher(l)).find()) totals.put("maxed", Integer.parseInt(m.group(1)));
				else if (kind == Kind.HUNTING_BOX && (m = BOX_KINDS.matcher(l)).find()) totals.put("kinds", ShardItemReader.num(m.group(1)));
				else if (kind == Kind.STATS && (m = STAT_HF.matcher(l)).find()) {
					totals.put("hunterFortune", (int) Math.round(Double.parseDouble(m.group(1).replace(",", ""))));
				}
			}
			ShardItemReader.Hit h = ShardItemReader.read(d, v);
			if (h != null) {
				shards.add(h);
				conf = Confidence.min(conf, h.confidence());
				if (h.levelKnown()) levels.put(h.shard().id(), h.level());
				if (h.enabled() != null) enabled.put(h.shard().id(), h.enabled());
				else {
					String all = v.text();
					boolean en = ENABLED.matcher(all).find(), dis = DISABLED.matcher(all).find();
					// "Click to disable" heißt: gerade an
					if (all.toLowerCase(Locale.ROOT).contains("click to enable")) en = false;
					if (en != dis) enabled.put(h.shard().id(), en);
				}
				continue;
			}
			// unklar nur, wenn es wirklich wie ein Shard aussieht (nicht Werkzeuge, die "Forest Shards" erwähnen)
			String up = v.text().toUpperCase(Locale.ROOT);
			if (up.contains("SHARD (ID") || v.lore().stream().anyMatch(l -> ShardItemReader.SOURCE_LINE.matcher(l).find())) unknownShardLike++;
			// Skill-Menü: "Hunting XXV" / "Hunting 25"
			Matcher sk = SKILL_NAME.matcher(v.name());
			if (sk.matches()) {
				int lv = Roman.parse(sk.group(2));
				if (lv >= 0) skills.put(sk.group(1).toLowerCase(Locale.ROOT), lv);
				continue;
			}
			// Slayer-Menü: Bossname im Namen, Level im Namen oder in der Lore
			if (kind == Kind.SLAYER) {
				String n = v.name().toLowerCase(Locale.ROOT);
				for (Map.Entry<String, String> e : SLAYER_NAMES.entrySet()) {
					if (!n.contains(e.getKey())) continue;
					int lv = -1;
					Matcher m = LVL.matcher(v.name());
					if (m.find()) lv = Roman.parse(m.group(1));
					for (int i = 0; lv < 0 && i < v.lore().size(); i++) {
						Matcher ml = LVL.matcher(v.lore().get(i));
						if (ml.find()) lv = Roman.parse(ml.group(1));
					}
					if (lv >= 0 && !slayer.containsKey(e.getValue())) slayer.put(e.getValue(), lv);
					break;
				}
			}
		}
		if (page == 0 && nextPage > 0) page = nextPage - 1;
		if (page == 0 && (hasNext || hasPrev)) notes.add("page number not found");
		if (page == 0 && !hasNext && !hasPrev && kind == Kind.HUNTING_BOX) {
			page = 1;
			if (pages == 0) pages = 1;
		}
		if (unknownShardLike > 0) notes.add(unknownShardLike + " shard-like items not understood");
		// Stats-Menü: die Übersicht zeigt Hunter Fortune nicht (echte Daten, 13 Dateien); kein Lern-Fall mehr, nur lesen, falls da
		if (kind == Kind.STATS) return new Result(kind, shards, page, pages, levels, enabled, slayer, skills,
				totals.containsKey("hunterFortune") ? Confidence.MEDIUM : Confidence.LOW, notes, false, totals);
		boolean unclear = unknownShardLike > 0 || (kind == Kind.HUNTING_BOX && shards.isEmpty())
				|| (kind == Kind.ATTRIBUTE_MENU && shards.isEmpty()) || (kind == Kind.SLAYER && slayer.isEmpty())
				|| shards.stream().anyMatch(h -> h.count() == 0 && kind == Kind.HUNTING_BOX)
				|| conf != Confidence.HIGH;
		if (shards.isEmpty() && slayer.isEmpty() && skills.isEmpty()) conf = Confidence.LOW;
		return new Result(kind, shards, page, pages, levels, enabled, slayer, skills, conf, notes, unclear, totals);
	}
}
