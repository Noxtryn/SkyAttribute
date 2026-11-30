package dev.skyattribute.assistant;

import dev.skyattribute.data.Effect;
import dev.skyattribute.data.Shard;
import dev.skyattribute.data.ShardData;
import dev.skyattribute.fusion.CostTable;
import dev.skyattribute.fusion.Stock;
import dev.skyattribute.planner.Planner;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Tätigkeiten ("ich will slayer machen", "mining build") und was dafür zählt: passende Stats, Skills der Shards und
 * Stichwörter in Effekt, Bedingung und Attribut-Name. Bei Slayer zusätzlich der Boss (Mob-Typ, z. B. Undead für Zombie).
 * Ergebnis: alle passenden Attribute, sortiert nach Relevanz und Aufwand bis Level 10. Ohne Minecraft.
 */
public final class Playbook {
	public enum Pursuit {
		SLAYER("Slayer", Set.of("Combat"), Set.of("Damage", "Strength", "Health", "Defense", "True Defense", "Combat Wisdom", "Vitality", "Life Recovery",
				"Health Regen", "Attack Speed"), List.of("slayer", "boss", "miniboss")),
		MINING("Mining", Set.of("Mining"), Set.of("Mining Speed", "Mining Fortune", "Ore Fortune", "Block Fortune", "Gemstone Fortune", "Gemstone Spread",
				"Mining Spread", "Pristine", "Mining Wisdom", "Pickaxe Cooldown"), List.of("mining islands", "mines of divan", "gemstone", "glacite",
				"mithril", "pickaxe", "dwarven", "crystal")),
		FARMING("Farming", Set.of("Farming"), Set.of("Farming Fortune", "Crop Speed", "Farming Wisdom", "Bonus Pest Chance", "Pest Cooldown",
				"Compost Speed", "Greenhouse Speed"), List.of("garden", "pest", "crop", "visitor")),
		FORAGING("Foraging", Set.of("Foraging"), Set.of("Foraging Fortune", "Foraging Wisdom", "Fig Fortune", "Mangrove Fortune", "Axe Cooldown",
				"Timber", "Chop", "Sweep"), List.of("foraging islands", "tree", "honey", "galatea", "fig", "mangrove", "axe")),
		FISHING("Fishing", Set.of("Fishing"), Set.of("Fishing Speed", "Sea Creature Chance", "Double Hook Chance", "Treasure Chance", "Trophy Chance",
				"Fishing Wisdom"), List.of("fishing islands", "aquatic", "bait", "sea creature", "treasure", "fishing")),
		HUNTING("Hunting", Set.of("Hunting"), Set.of("Hunting Fortune", "Hunting Wisdom", "Tracking", "Charm Chance"),
				List.of("lasso", "trap", "hunter", "shard", "charm", "hunting box")),
		COMBAT("Combat", Set.of("Combat"), Set.of("Damage", "Strength", "Health", "Defense", "True Defense", "Speed", "Attack Speed", "Combat Wisdom",
				"Intelligence", "Health Regen", "Vitality", "Life Recovery"), List.of("combat islands", "mobs", "melee")),
		DUNGEONS("Dungeons", Set.of(), Set.of("Intelligence", "Health", "Defense", "Damage", "Strength"), List.of("dungeon", "catacombs", "wither",
				"essence", "blessing", "prince", "skeletal", "unliving")),
		MAGIC_FIND("Magic Find", Set.of(), Set.of("Magic Find"), List.of("magic find", "rare drop", "drop chance", "loot"));

		public final String label;
		final Set<String> skills, stats;
		final List<String> keywords;

		Pursuit(String label, Set<String> skills, Set<String> stats, List<String> keywords) {
			this.label = label;
			this.skills = skills;
			this.stats = stats;
			this.keywords = keywords;
		}
	}

	/** Slayer-Bosse: Schlüssel → Name, Mob-Typ-Wörter (Bedingungen "against Undead mobs"), Stichwörter. */
	public record Boss(String key, String label, List<String> words) {}

	public static final List<Boss> BOSSES = List.of(
			new Boss("zombie", "Revenant Horror (Zombie)", List.of("undead", "zombie", "revenant")),
			new Boss("spider", "Tarantula Broodfather (Spider)", List.of("arthropod", "spider", "tarantula")),
			new Boss("wolf", "Sven Packmaster (Wolf)", List.of("animal", "wolf", "sven")),
			new Boss("enderman", "Voidgloom Seraph (Enderman)", List.of("ender", "enderman", "voidgloom", "the end")),
			new Boss("blaze", "Inferno Demonlord (Blaze)", List.of("infernal", "blaze", "inferno", "crimson")),
			new Boss("vampire", "Riftstalker Bloodfiend (Vampire)", List.of("vampire", "rift", "bloodfiend")));

	public static Boss boss(String key) {
		for (Boss b : BOSSES) if (b.key.equals(key)) return b;
		return null;
	}

	/** Ein passendes Attribut: Shard, warum (Stat/Bedingung), Relevanz, Stunden bis Level 10, aktuelles Level. */
	public record Pick(Shard shard, String why, int relevance, double hours, int level) {
		public boolean maxed() {
			return level >= 10;
		}
	}

	private Playbook() {}

	/** Alle passenden Attribute, beste zuerst (Relevanz, dann Aufwand). */
	public static List<Pick> picks(ShardData d, CostTable t, Stock stock, Pursuit p, Boss boss) {
		List<Pick> out = new ArrayList<>();
		for (Shard s : d.all()) {
			int rel = 0;
			String why = null;
			String text = (s.effectText() + " " + s.attributeName()).toLowerCase(Locale.ROOT);
			for (Effect e : s.effects()) {
				String cond = e.condition() == null ? "" : e.condition().toLowerCase(Locale.ROOT);
				boolean statHit = e.kind() == Effect.Kind.STAT && p.stats.stream().anyMatch(x -> x.equalsIgnoreCase(e.stat()));
				if (statHit) {
					int r = cond.isEmpty() ? 4 : 2;
					if (boss != null && boss.words.stream().anyMatch(cond::contains)) r = 6;
					else if (boss != null && !cond.isEmpty() && cond.contains("mobs")) r = 1; // anderer Mob-Typ
					if (r > rel) {
						rel = r;
						why = e.stat() + (cond.isEmpty() ? "" : " " + e.condition());
					}
				}
				if (boss != null && boss.words.stream().anyMatch(cond::contains) && rel < 5) {
					rel = 5;
					why = (e.kind() == Effect.Kind.STAT ? e.stat() + " " : "") + e.condition();
				}
			}
			if (p.skills.contains(s.skill()) && rel < 3) {
				rel = Math.max(rel, 3);
				if (why == null) why = s.attributeName() + " (" + s.skill() + ")";
			}
			// Dungeons/Magic Find: eigene Attribute (Catacombs …, "rare drop") zählen mehr als allgemeine Stats
			int kw = p == Pursuit.DUNGEONS || p == Pursuit.MAGIC_FIND ? 5 : 3;
			for (String k : p.keywords) {
				if (text.contains(k) && rel < kw) {
					rel = kw;
					why = s.attributeName() + (kw > 3 ? "" : "");
				}
			}
			if (boss != null) {
				for (String k : boss.words) {
					if (text.contains(k) && rel < 5) {
						rel = 5;
						why = s.attributeName();
					}
				}
			}
			if (rel <= 0) continue;
			double h = Planner.hoursToLevel(d, t, s, stock, 10);
			out.add(new Pick(s, why == null ? s.attributeName() : why, rel, h, stock.level(s.id())));
		}
		out.sort(Comparator.comparingInt((Pick x) -> -x.relevance()).thenComparingDouble(x -> x.maxed() ? Double.MAX_VALUE : x.hours())
				.thenComparingInt(x -> x.shard().index()));
		return out;
	}

	/** Wörter je Tätigkeit (EN/DE) für das Verstehen. */
	static final Map<String, Pursuit> WORDS = new LinkedHashMap<>();
	/** Boss-Wörter für Slayer. */
	static final Map<String, String> BOSS_WORDS = new LinkedHashMap<>();

	static {
		for (String w : List.of("slayer", "slayers", "slayer bosses", "slayen")) WORDS.put(w, Pursuit.SLAYER);
		for (String w : List.of("mining", "mine", "minen", "bergbau", "abbauen", "mining build")) WORDS.put(w, Pursuit.MINING);
		for (String w : List.of("farming", "farm", "farmen", "landwirtschaft", "garden", "garten", "crops")) WORDS.put(w, Pursuit.FARMING);
		for (String w : List.of("foraging", "forage", "holz", "baeume", "bäume", "holzfaellen", "holzfällen", "trees", "wood")) WORDS.put(w, Pursuit.FORAGING);
		for (String w : List.of("fishing", "fish", "angeln", "fischen")) WORDS.put(w, Pursuit.FISHING);
		for (String w : List.of("hunting", "hunt", "jagen", "jagd", "shard hunting")) WORDS.put(w, Pursuit.HUNTING);
		for (String w : List.of("combat", "kampf", "kaempfen", "kämpfen", "fighting", "fight", "pvm")) WORDS.put(w, Pursuit.COMBAT);
		for (String w : List.of("dungeons", "dungeon", "catacombs", "cata", "dungeon runs")) WORDS.put(w, Pursuit.DUNGEONS);
		for (String w : List.of("magic find", "mf", "loot", "drops")) WORDS.put(w, Pursuit.MAGIC_FIND);
		for (String w : List.of("zombie", "revenant", "rev")) BOSS_WORDS.put(w, "zombie");
		for (String w : List.of("spider", "tarantula", "tara", "spinne")) BOSS_WORDS.put(w, "spider");
		for (String w : List.of("wolf", "sven", "woelfe", "wölfe")) BOSS_WORDS.put(w, "wolf");
		for (String w : List.of("enderman", "voidgloom", "eman", "ender")) BOSS_WORDS.put(w, "enderman");
		for (String w : List.of("blaze", "inferno", "demonlord")) BOSS_WORDS.put(w, "blaze");
		for (String w : List.of("vampire", "vampir", "riftstalker", "bloodfiend")) BOSS_WORDS.put(w, "vampire");
	}
}
