package dev.skyattribute.assistant;

import dev.skyattribute.data.Rarity;
import dev.skyattribute.data.Shard;
import dev.skyattribute.data.ShardData;
import dev.skyattribute.data.ShardQuery;
import dev.skyattribute.data.Source;
import dev.skyattribute.data.StatAlias;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Text -> Absicht mit Angaben (Shard, Stat, Zahl, Level, Aktivität, Insel, Profilname). Regelbasiert, lokal, kein
 * Sprachmodell. Ohne Minecraft.
 */
final class Nlu {
	enum Intent {
		HELP, GOAL_STAT, GOAL_ATTRIBUTE, GOAL_AMOUNT, GOAL_GROUP, HOW_GET, WHERE, STAT_GIVERS, COMBINE, WHAT_IS, NOW, NEXT, DURATION, WHY,
		SET_STOCK, SET_LEVEL, SET_HUNTER_FORTUNE, SET_HUNTING_LEVEL, PLAYSTYLE, PAUSE_GOAL, RESUME_GOAL, DELETE_GOAL, PROFILE_CREATE, PROFILE_SWITCH,
		PROFILE_RENAME, ACTIVITY_PLAN, PROFILE_INFO, STOCK_INFO, MISSING_FOR, SEARCH, GREETING, THANKS, ACK, SMALLTALK, UNKNOWN,
		/** Phase 14: gelesene Fallen, Milestones aus David's Cloak, Shards pro Stunde dieser Sitzung (nur Regeln, nie das Modell). */
		TRAPS, MILESTONES, HUNT_RATE
	}

	/** Gruß, Dank, "ok", "wer bist du": Absicht; {@code rest} = was nach einem Gruß vorne noch kommt ("hallo wo finde ich newt"). */
	record Small(Intent intent, String rest) {}

	/** Kleinigkeiten erkennen (Text schon normalisiert). Null = keine. */
	static Small small(String t) {
		if (t.isEmpty()) return null;
		if (Lexicon.ABOUT.contains(t)) return new Small(Intent.HELP, "");
		if (Lexicon.THANKS.contains(t)) return new Small(Intent.THANKS, "");
		if (Lexicon.ACK.contains(t)) return new Small(Intent.ACK, "");
		if (Lexicon.GREET.contains(t)) return new Small(Intent.GREETING, "");
		String padded = " " + t + " ";
		int words = t.split(" ").length;
		for (String s : Lexicon.SMALLTALK) {
			// Wörter wie "witz" nur in kurzen Sätzen (sonst würde "haha ok max hunter fortune" verschluckt)
			if (padded.contains(" " + s + " ") && (s.contains(" ") || words <= 6)) return new Small(Intent.SMALLTALK, "");
		}
		// Gruß vorne ("hey wie viele newt habe ich"): längsten Gruß abschneiden, Rest normal verstehen
		String best = null;
		for (String g : Lexicon.GREET) if (t.startsWith(g + " ") && (best == null || g.length() > best.length())) best = g;
		if (best == null) return null;
		String rest = t.substring(best.length()).trim();
		Small inner = small(rest);
		if (inner != null && inner.rest().isEmpty() && inner.intent() != Intent.ACK) return inner; // "hallo wer bist du"
		return new Small(Intent.GREETING, rest);
	}

	/** Ergebnis: Absicht und Angaben. {@code ambiguous}: Kandidaten, wenn ein Name auf mehrere Shards passt. */
	record Parsed(Intent intent, List<Shard> shards, List<String> ambiguous, String stat, Integer number, Integer level, Source.Activity activity,
			String island, boolean enable, String name, String group, String text, Playbook.Pursuit pursuit, String boss, String topic) {
		Parsed(Intent intent, List<Shard> shards, List<String> ambiguous, String stat, Integer number, Integer level, Source.Activity activity,
				String island, boolean enable, String name, String group, String text) {
			this(intent, shards, ambiguous, stat, number, level, activity, island, enable, name, group, text, null, null, null);
		}

		Parsed withIntent(Intent i, List<Shard> s) {
			return new Parsed(i, s, ambiguous, stat, number, level, activity, island, enable, name, group, text, pursuit, boss, topic);
		}

		Shard shard() {
			return shards.isEmpty() ? null : shards.get(0);
		}
	}

	private static final Pattern LEVEL_NUM = Pattern.compile("\\b(?:level|lvl|lv|stufe|to|auf|bis)\\s*(\\d{1,2})\\b");
	private static final Pattern NUM = Pattern.compile("\\b(\\d{1,6})\\b");

	private final ShardData data;
	private final List<Fuzzy.Entry> shardNames = new ArrayList<>();
	private final List<Fuzzy.Entry> statNames = new ArrayList<>();
	private final List<Fuzzy.Entry> islandNames = new ArrayList<>();

	Nlu(ShardData d) {
		this.data = d;
		for (Shard s : d.all()) {
			shardNames.add(new Fuzzy.Entry(s.name().toLowerCase(Locale.ROOT), s.id()));
			String attr = s.attributeName().toLowerCase(Locale.ROOT);
			if (!attr.equals(s.name().toLowerCase(Locale.ROOT))) shardNames.add(new Fuzzy.Entry(attr, s.id()));
		}
		for (String stat : d.statIndex().keySet()) statNames.add(new Fuzzy.Entry(stat.toLowerCase(Locale.ROOT), stat));
		for (Map.Entry<String, String> a : StatAlias.all().entrySet()) {
			String canonical = d.statIndex().keySet().stream().filter(k -> k.equalsIgnoreCase(a.getValue())).findFirst().orElse(null);
			if (canonical != null && a.getKey().length() > 3) statNames.add(new Fuzzy.Entry(a.getKey(), canonical));
		}
		for (String isl : ShardQuery.allIslands(d)) islandNames.add(new Fuzzy.Entry(isl.toLowerCase(Locale.ROOT), isl));
	}

	static String normalize(String s) {
		String t = s.toLowerCase(Locale.ROOT).replace('’', '\'').replace("ß", "ss");
		t = t.replaceAll("[?!.,;:\"()\\[\\]]", " ");
		t = t.replace("+", " + ");
		return t.replaceAll("\\s+", " ").trim();
	}

	private static boolean has(String t, List<String> phrases) {
		String padded = " " + t + " ";
		for (String p : phrases) if (padded.contains(" " + p.trim() + " ") || (p.endsWith(" ") && padded.contains(" " + p))) return true;
		return false;
	}

	private static boolean startsWithAny(String t, List<String> phrases) {
		for (String p : phrases) if (t.startsWith(p.trim() + " ") || t.equals(p.trim())) return true;
		return false;
	}

	Parsed parse(String input) {
		String t0 = normalize(input);
		Small small = small(t0);
		if (small != null && small.rest().isEmpty()) {
			return new Parsed(small.intent(), List.of(), List.of(), null, null, null, null, null, true, null, null, input == null ? "" : input);
		}
		String t = small != null ? small.rest() : t0;
		List<String> tokens = t.isEmpty() ? List.of() : Arrays.asList(t.split(" "));
		boolean[] skip = new boolean[tokens.size()];

		// Zahlen und Level
		Integer level = null;
		Matcher lm = LEVEL_NUM.matcher(t);
		if (lm.find()) level = Integer.parseInt(lm.group(1));
		Integer number = null;
		Matcher nm = NUM.matcher(t);
		while (nm.find()) {
			int v = Integer.parseInt(nm.group(1));
			if (level != null && v == level && number == null && lm.start(1) == nm.start(1)) continue; // die Level-Zahl
			if (number == null) number = v;
		}

		// Stats zuerst (sie belegen ihre Wörter), dann Inseln, dann Shards
		String stat = null;
		List<Fuzzy.Match> sm = Fuzzy.find(tokens, skip, statNames, Lexicon.STOP, false);
		for (Fuzzy.Match m : sm) {
			if (m.score() < 0.85) continue;
			stat = m.value();
			for (int k = m.start(); k < m.end(); k++) skip[k] = true;
			break;
		}
		if (stat == null && has(t, List.of("hf"))) stat = "Hunting Fortune";
		// Hunting-Level ist kein Stat
		boolean huntingLevel = has(t, Lexicon.HUNTING_LEVEL);
		if (huntingLevel) {
			stat = null;
			for (int k = 0; k < tokens.size(); k++) if (tokens.get(k).equals("hunting") || tokens.get(k).equals("jagd")) skip[k] = true;
		}
		// Tätigkeit (Playbook) und Slayer-Boss, nur auf Wörtern, die kein Stat belegt hat ("farming fortune" ist ein Stat)
		Playbook.Pursuit pursuit = null;
		String boss = null;
		String free = freeText(tokens, skip);
		for (Map.Entry<String, Playbook.Pursuit> e : Playbook.WORDS.entrySet()) {
			if ((" " + free + " ").contains(" " + e.getKey() + " ")) {
				pursuit = e.getValue();
				break;
			}
		}
		for (Map.Entry<String, String> e : Playbook.BOSS_WORDS.entrySet()) {
			if ((" " + free + " ").contains(" " + e.getKey() + " ")) {
				boss = e.getValue();
				break;
			}
		}
		if (boss != null && pursuit == null && has(t, Lexicon.PURSUIT_TRIGGER)) pursuit = Playbook.Pursuit.SLAYER;
		if (boss != null && pursuit == Playbook.Pursuit.SLAYER) {
			for (int k = 0; k < tokens.size(); k++) if (Playbook.BOSS_WORDS.containsKey(tokens.get(k))) skip[k] = true;
		}
		// Wörter der Tätigkeit nicht als Shard- oder Inselnamen lesen ("foraging" ≠ Forager, "garden"/"catacombs" sind Tätigkeiten),
		// außer der ganze Satz ist genau ein Shard-Name
		if (pursuit != null && data.byName(t) == null && ShardItemNames.attr(data, t) == null) {
			for (Map.Entry<String, Playbook.Pursuit> e : Playbook.WORDS.entrySet()) {
				if (e.getValue() != pursuit || !(" " + free + " ").contains(" " + e.getKey() + " ")) continue;
				for (String part : e.getKey().split(" ")) {
					int k = tokens.indexOf(part);
					if (k >= 0) skip[k] = true;
				}
			}
		}
		String island = null;
		for (Fuzzy.Match m : Fuzzy.find(tokens, skip, islandNames, Lexicon.STOP, false)) {
			if (m.score() < 0.85) continue;
			island = m.value();
			for (int k = m.start(); k < m.end(); k++) skip[k] = true;
			break;
		}
		// Aktivität
		Source.Activity activity = null;
		for (Map.Entry<String, Source.Activity> e : Lexicon.ACTIVITY.entrySet()) {
			if ((" " + t + " ").contains(" " + e.getKey() + " ")) {
				activity = e.getValue();
				for (int k = 0; k < tokens.size(); k++) if (e.getKey().contains(tokens.get(k))) skip[k] = true;
				break;
			}
		}
		// Seltenheit / Skill für Gruppen-Ziele
		String group = null;
		for (Rarity r : Rarity.values()) {
			int i = tokens.indexOf(r.name().toLowerCase(Locale.ROOT));
			if (i >= 0) {
				group = "rarity:" + r.name();
				skip[i] = true;
			}
		}
		for (String skill : ShardQuery.allSkills(data)) {
			int i = tokens.indexOf(skill.toLowerCase(Locale.ROOT));
			if (i >= 0 && group == null && has(t, Lexicon.ALL)) {
				group = "skill:" + skill;
				skip[i] = true;
			}
		}
		// Shards
		List<Shard> shards = new ArrayList<>();
		List<String> ambiguous = new ArrayList<>();
		for (Fuzzy.Match m : Fuzzy.find(tokens, skip, shardNames, Lexicon.STOP, true)) {
			Shard s = data.byId(m.value());
			if (m.ambiguous() || m.score() < 0.72) {
				if (ambiguous.isEmpty()) {
					ambiguous.add(m.value());
					for (String a : m.alternatives()) if (!ambiguous.contains(a)) ambiguous.add(a);
				}
				continue;
			}
			if (s != null && !shards.contains(s)) shards.add(s);
		}

		// Profilname: Rest nach dem Schlüsselwort, in der Schreibweise der Eingabe
		String name = profileName(input);

		String topic = topic(t);
		Intent intent = intent(t, shards, ambiguous, stat, number, level, activity, island, group, huntingLevel, pursuit, topic);
		boolean enable = !has(t, Lexicon.NEGATE);
		if (intent == Intent.RESUME_GOAL) enable = true;
		return new Parsed(intent, shards, ambiguous, stat, number, level, activity, island, enable, name, group, input.trim(), pursuit, boss, topic);
	}

	private static final Pattern NAME = Pattern.compile("(?i)(?:called|named|name it|to|zu|auf|in|profile|profil|plan)\\s+\"?([^\"]+?)\"?\\s*$");

	private static String profileName(String input) {
		Matcher m = NAME.matcher(input.trim());
		if (m.find()) {
			String n = m.group(1).trim();
			n = n.replaceFirst("(?i)^(profile|profil|plan)\\s+", "");
			return n.isEmpty() ? null : n;
		}
		return null;
	}

	/** Für das Modell: ein Shard-Name, unscharf aufgelöst. {@code shard} = eindeutiger Treffer, sonst Kandidaten (IDs). */
	record NameHit(Shard shard, List<String> ambiguous) {}

	NameHit findShard(String name) {
		if (name == null || name.isBlank()) return new NameHit(null, List.of());
		String n = name.trim();
		Shard s = data.byId(n.toUpperCase(Locale.ROOT));
		if (s == null) s = data.byName(n);
		if (s == null && n.toLowerCase(Locale.ROOT).endsWith(" shard")) s = data.byName(n.substring(0, n.length() - 6).trim());
		if (s != null) return new NameHit(s, List.of());
		String t = normalize(n);
		List<String> tokens = t.isEmpty() ? List.of() : Arrays.asList(t.split(" "));
		boolean[] skip = new boolean[tokens.size()];
		List<String> amb = new ArrayList<>();
		for (Fuzzy.Match m : Fuzzy.find(tokens, skip, shardNames, Lexicon.STOP, true)) {
			if (m.ambiguous() || m.score() < 0.72) {
				if (amb.isEmpty()) {
					amb.add(m.value());
					for (String a : m.alternatives()) if (!amb.contains(a)) amb.add(a);
				}
				continue;
			}
			Shard x = data.byId(m.value());
			if (x != null) return new NameHit(x, List.of());
		}
		return new NameHit(null, amb);
	}

	/** Für das Modell: Stat-Name (auch Alias wie "Hunter Fortune", Tippfehler) → Name wie in den Daten, sonst null. */
	String findStat(String name) {
		if (name == null || name.isBlank()) return null;
		String t = normalize(name);
		if (t.equals("hf")) return "Hunting Fortune";
		for (String k : data.statIndex().keySet()) if (k.equalsIgnoreCase(name.trim())) return k;
		List<String> tokens = Arrays.asList(t.split(" "));
		for (Fuzzy.Match m : Fuzzy.find(tokens, new boolean[tokens.size()], statNames, Lexicon.STOP, false)) {
			if (m.score() >= 0.8) return m.value();
		}
		return null;
	}

	/** Für das Modell: Inselname (unscharf) → Name wie in den Daten, sonst null. */
	String findIsland(String name) {
		if (name == null || name.isBlank()) return null;
		String t = normalize(name);
		List<String> tokens = Arrays.asList(t.split(" "));
		for (Fuzzy.Match m : Fuzzy.find(tokens, new boolean[tokens.size()], islandNames, Lexicon.STOP, false)) {
			if (m.score() >= 0.8) return m.value();
		}
		return null;
	}

	/**
	 * "Did you mean": die nächsten Treffer über Shards (auch Attribut-/Fähigkeits-Namen), Stats und Tätigkeiten, mit einer
	 * Frage, die der Assistent versteht. Höchstens vier, beste zuerst.
	 */
	List<String[]> suggestions(String input) {
		String t = normalize(input);
		List<String> words = new ArrayList<>();
		for (String w : t.split(" ")) if (w.length() >= 3 && !Lexicon.STOP.contains(w)) words.add(w);
		record Cand(double score, String label, String ask) {}
		List<Cand> c = new ArrayList<>();
		for (String w : words) {
			for (Fuzzy.Entry e : shardNames) {
				double s = best(w, e.name());
				if (s >= 0.6) {
					Shard sh = data.byId(e.value());
					c.add(new Cand(s, sh.name() + (e.name().equalsIgnoreCase(sh.name()) ? "" : " (" + sh.attributeName() + ")"),
							"what is " + sh.name().toLowerCase(Locale.ROOT)));
				}
			}
			for (Fuzzy.Entry e : statNames) {
				double s = best(w, e.name());
				if (s >= 0.6) c.add(new Cand(s + 0.01, e.value(), "what gives " + e.value().toLowerCase(Locale.ROOT)));
			}
			for (Map.Entry<String, Playbook.Pursuit> e : Playbook.WORDS.entrySet()) {
				double s = best(w, e.getKey());
				if (s >= 0.6) c.add(new Cand(s + 0.02, e.getValue().label + " attributes", "best shards for " + e.getValue().label.toLowerCase(Locale.ROOT)));
			}
		}
		c.sort(java.util.Comparator.comparingDouble((Cand x) -> -x.score()));
		List<String[]> out = new ArrayList<>();
		java.util.Set<String> seen = new java.util.HashSet<>();
		for (Cand x : c) {
			if (!seen.add(x.ask())) continue;
			out.add(new String[] {x.label(), x.ask()});
			if (out.size() >= 4) break;
		}
		return out;
	}

	/** Ähnlichkeit eines Worts mit einem Namen: ganzer Name oder eines seiner Wörter, Präfix zählt mit. */
	private static double best(String w, String name) {
		double s = Fuzzy.similarity(w, name);
		for (String part : name.split(" ")) {
			if (part.length() < 3) continue;
			s = Math.max(s, Fuzzy.similarity(w, part) - 0.05);
			if (part.startsWith(w) && w.length() >= 4) s = Math.max(s, 0.7 + 0.2 * w.length() / part.length());
		}
		return s;
	}

	private static String freeText(List<String> tokens, boolean[] skip) {
		StringBuilder sb = new StringBuilder();
		for (int i = 0; i < tokens.size(); i++) if (!skip[i]) sb.append(sb.length() == 0 ? "" : " ").append(tokens.get(i));
		return sb.toString().trim();
	}

	/** Worum geht es bei einer Profil-Frage? (hunting, slayer, skills, skyblock, hunter_fortune, profile, ein Skill) */
	private static String topic(String t) {
		if (has(t, List.of("slayer", "slayers", "slayer level", "slayer levels"))) return "slayer";
		if (has(t, List.of("skyblock level", "sb level", "skyblock lvl"))) return "skyblock";
		if (has(t, List.of("hunter fortune", "hunting fortune", "hf"))) return "hunter_fortune";
		if (has(t, List.of("hunting level", "hunting lvl", "jagd level", "hunting skill", "hunting"))) return "hunting";
		if (has(t, List.of("skills", "skill levels", "skill level", "skill"))) return "skills";
		if (has(t, List.of("profile", "profil", "profilname"))) return "profile";
		for (String sk : List.of("combat", "mining", "farming", "foraging", "fishing", "enchanting", "alchemy", "taming")) {
			if (has(t, List.of(sk + " level", sk + " lvl"))) return sk;
		}
		return null;
	}

	private Intent intent(String t, List<Shard> shards, List<String> ambiguous, String stat, Integer number, Integer level,
			Source.Activity activity, String island, String group, boolean huntingLevel, Playbook.Pursuit pursuit, String topic) {
		boolean anyShard = !shards.isEmpty() || !ambiguous.isEmpty();
		if (t.isEmpty() || has(t, Lexicon.HELP)) return Intent.HELP;

		// Jäger-Werkzeuge (Phase 14): was die Mod über Fallen, Milestones und die Jagd gelesen hat. Nur ohne Shard, Stat und Zahl im Satz;
		// "keine Fallen" bleibt ein Playstyle, "ich will Fallen machen" eine Tätigkeit.
		// Milestone-Wörter sind eindeutig (kein Shard heißt so): sie gelten auch, wenn die Unschärfe-Suche einen Shard dazu rät
		if (has(t, Lexicon.MILESTONE_WORDS)) return Intent.MILESTONES;
		if (!anyShard && stat == null && number == null) {
			if (has(t, Lexicon.PER_HOUR) && has(t, List.of("shard", "shards"))) return Intent.HUNT_RATE;
			boolean negated = has(t, Lexicon.NEGATE) && !has(t, List.of("nicht voll", "not full"));
			if (has(t, Lexicon.TRAP_WORDS) && !negated && (has(t, Lexicon.TRAP_STATE) || has(t, Lexicon.MY) || Lexicon.TRAPS_ONLY.contains(t))) {
				return Intent.TRAPS;
			}
		}

		// Fragen zum eigenen Profil und Bestand
		if (has(t, Lexicon.MISSING) && stat != null) return Intent.MISSING_FOR;
		if (has(t, Lexicon.HOW_MANY) && anyShard && number == null) return Intent.STOCK_INFO;
		if (topic != null && has(t, Lexicon.MY) && number == null && !has(t, Lexicon.MAX) && !has(t, Lexicon.PLAN_WORDS)
				&& !has(t, Lexicon.STAT_GIVERS)) {
			return Intent.PROFILE_INFO;
		}

		// Profile
		if (has(t, Lexicon.PROFILE_CREATE)) return Intent.PROFILE_CREATE;
		if (has(t, Lexicon.PROFILE_RENAME) && (t.contains("profile") || t.contains("profil") || t.contains("plan"))) return Intent.PROFILE_RENAME;
		if (has(t, Lexicon.PROFILE_SWITCH)) return Intent.PROFILE_SWITCH;

		// Fragen
		if (has(t, Lexicon.WHY) && anyShard) return Intent.WHY;
		if (has(t, Lexicon.DURATION)) return Intent.DURATION;
		if (has(t, Lexicon.NOW)) return Intent.NOW;
		if (has(t, Lexicon.NEXT)) return Intent.NEXT;
		if (stat != null && has(t, Lexicon.STAT_GIVERS)) return Intent.STAT_GIVERS;
		if ((t.contains(" + ") || has(t, Lexicon.COMBINE) || (t.contains(" and ") && shards.size() >= 2 && has(t, List.of("make", "ergibt", "makes"))))
				&& shards.size() + ambiguous.size() >= 2) {
			return Intent.COMBINE;
		}
		if (has(t, Lexicon.HOW_GET) && anyShard) return Intent.HOW_GET;
		if (startsWithAny(t, Lexicon.WHERE) && anyShard) return Intent.WHERE;
		if (startsWithAny(t, Lexicon.WHAT_IS) && anyShard) return Intent.WHAT_IS;

		// Verwalten von Zielen
		if (startsWithAny(t, Lexicon.DELETE) && (anyShard || stat != null || group != null)) return Intent.DELETE_GOAL;
		if (startsWithAny(t, Lexicon.RESUME) && (anyShard || stat != null || group != null)) return Intent.RESUME_GOAL;
		if (startsWithAny(t, Lexicon.PAUSE) && (anyShard || stat != null || group != null)) return Intent.PAUSE_GOAL;

		// Eintragen
		if (huntingLevel && number != null || huntingLevel && level != null) return Intent.SET_HUNTING_LEVEL;
		// Playstyle nur mit "no/kein/ohne" bzw. "enable/include/i do": "ich will slayer machen" ist eine Tätigkeit
		if (activity != null && (has(t, Lexicon.NEGATE) || has(t, Lexicon.PLAYSTYLE_ON))) return Intent.PLAYSTYLE;
		if (island != null && (has(t, Lexicon.NEGATE) || has(t, Lexicon.AFFIRM)) && !anyShard) return Intent.PLAYSTYLE;
		// Tätigkeit: "ich will slayer machen", "best shards for mining", "farming build", "fishing"
		if (pursuit != null && !anyShard && stat == null && !huntingLevel && !(group != null && has(t, Lexicon.ALL))) return Intent.ACTIVITY_PLAN;
		if (stat != null && stat.equalsIgnoreCase("Hunting Fortune") && number != null && !has(t, Lexicon.MAX) && level == null) {
			return Intent.SET_HUNTER_FORTUNE;
		}
		if (has(t, Lexicon.HAVE) && number != null && anyShard && level == null) return Intent.SET_STOCK;

		// Ziele
		if (has(t, Lexicon.ALL) && group != null) return Intent.GOAL_GROUP;
		if (stat != null && (has(t, Lexicon.MAX) || has(t, Lexicon.NEED) || level != null)) return Intent.GOAL_STAT;
		if (has(t, Lexicon.NEED) && number != null && anyShard && level == null) return Intent.GOAL_AMOUNT;
		boolean toWord = has(t, Lexicon.TO);
		if (anyShard && level != null && !toWord && !has(t, Lexicon.NEED) && !has(t, Lexicon.MAX) && has(t, Lexicon.LEVEL)) return Intent.SET_LEVEL;
		if (anyShard && (has(t, Lexicon.MAX) || (level != null && (toWord || has(t, Lexicon.NEED))))) return Intent.GOAL_ATTRIBUTE;

		// Nur ein Name: was ist das bzw. was gibt das
		if (stat != null && !anyShard) return Intent.STAT_GIVERS;
		if (anyShard) return number != null && has(t, Lexicon.HAVE) ? Intent.SET_STOCK : Intent.WHAT_IS;
		return Intent.UNKNOWN;
	}
}
