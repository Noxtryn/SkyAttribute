package dev.skyattribute.assistant;

import dev.skyattribute.data.Source;

import java.util.List;
import java.util.Set;

/**
 * 40 freie Sätze für den Modell-Vergleich (Phase 9): deutsch und englisch, mit Tippfehlern, Umgangssprache und mehreren
 * Wünschen in einem Satz. Jeder Satz nennt, was die Mod daraus machen soll (bei mehreren Wünschen alle).
 */
final class FreeSentences {
	/** Erwartung an eine verstandene Absicht (null = egal). {@code intents}: erlaubte Absichten (erste = gemeint). */
	record Expect(Set<Nlu.Intent> intents, String shard, String stat, Integer number, Integer level, Playbook.Pursuit pursuit, String boss,
			boolean noBoss, String topic, Boolean enable, Source.Activity activity, String group) {
		static Expect of(Nlu.Intent i) {
			return new Expect(Set.of(i), null, null, null, null, null, null, false, null, null, null, null);
		}

		Expect alt(Nlu.Intent i) {
			java.util.Set<Nlu.Intent> s = new java.util.LinkedHashSet<>(intents);
			s.add(i);
			return new Expect(Set.copyOf(s), shard, stat, number, level, pursuit, boss, noBoss, topic, enable, activity, group);
		}

		Expect shard(String v) {
			return new Expect(intents, v, stat, number, level, pursuit, boss, noBoss, topic, enable, activity, group);
		}

		Expect stat(String v) {
			return new Expect(intents, shard, v, number, level, pursuit, boss, noBoss, topic, enable, activity, group);
		}

		Expect number(int v) {
			return new Expect(intents, shard, stat, v, level, pursuit, boss, noBoss, topic, enable, activity, group);
		}

		Expect level(int v) {
			return new Expect(intents, shard, stat, number, v, pursuit, boss, noBoss, topic, enable, activity, group);
		}

		Expect pursuit(Playbook.Pursuit v, String b) {
			return new Expect(intents, shard, stat, number, level, v, b, v == Playbook.Pursuit.SLAYER && b == null, topic, enable, activity, group);
		}

		Expect topic(String v) {
			return new Expect(intents, shard, stat, number, level, pursuit, boss, noBoss, v, enable, activity, group);
		}

		Expect off(Source.Activity a) {
			return new Expect(intents, shard, stat, number, level, pursuit, boss, noBoss, topic, false, a, group);
		}

		Expect group(String g) {
			return new Expect(intents, shard, stat, number, level, pursuit, boss, noBoss, topic, enable, activity, g);
		}

		boolean matches(Nlu.Parsed p) {
			if (!intents.contains(p.intent())) return false;
			if (shard != null && p.shards().stream().noneMatch(s -> s.name().equals(shard))) return false;
			if (stat != null && !stat.equalsIgnoreCase(p.stat())) return false;
			if (number != null && !number.equals(p.number())) return false;
			if (level != null && !level.equals(p.level())) return false;
			if (pursuit != null && pursuit != p.pursuit()) return false;
			if (boss != null && !boss.equals(p.boss())) return false;
			if (noBoss && p.boss() != null) return false;
			if (topic != null && !topic.equals(p.topic())) return false;
			if (enable != null && enable != p.enable()) return false;
			if (activity != null && activity != p.activity()) return false;
			return group == null || group.equals(p.group());
		}
	}

	record Case(String text, List<Expect> expect) {}

	private static Case c(String t, Expect... e) {
		return new Case(t, List.of(e));
	}

	private static Expect e(Nlu.Intent i) {
		return Expect.of(i);
	}

	static final List<Case> CASES = List.of(
			c("yo was geht, ich will heute bissl slayer grinden", e(Nlu.Intent.ACTIVITY_PLAN).pursuit(Playbook.Pursuit.SLAYER, null)),
			c("ich hab 40 newts und will hunter fortune maxen", e(Nlu.Intent.SET_STOCK).shard("Newt").number(40),
					e(Nlu.Intent.GOAL_STAT).stat("Hunting Fortune")),
			c("how do i even get a basilisk lol", e(Nlu.Intent.HOW_GET).alt(Nlu.Intent.WHERE).shard("Basilisk")),
			c("wo find ich glacit walker", e(Nlu.Intent.WHERE).alt(Nlu.Intent.HOW_GET).shard("Glacite Walker")),
			c("zeig mir was magic find gibt", e(Nlu.Intent.STAT_GIVERS).stat("Magic Find")),
			c("mach mir nen plan für mining", e(Nlu.Intent.ACTIVITY_PLAN).pursuit(Playbook.Pursuit.MINING, null)),
			c("i got like 12 salamanders and my newt is lvl 4", e(Nlu.Intent.SET_STOCK).shard("Salamander").number(12),
					e(Nlu.Intent.SET_LEVEL).shard("Newt").level(4)),
			c("what should i grind next", e(Nlu.Intent.NEXT).alt(Nlu.Intent.NOW)),
			c("wie lang dauert mein plan noch", e(Nlu.Intent.DURATION)),
			c("kann ich grove und salamander fusen?", e(Nlu.Intent.COMBINE).shard("Grove")),
			c("i dont do dungeons or kuudra", e(Nlu.Intent.PLAYSTYLE).off(Source.Activity.DUNGEON), e(Nlu.Intent.PLAYSTYLE).off(Source.Activity.KUUDRA)),
			c("bin hunting level 23", e(Nlu.Intent.SET_HUNTING_LEVEL).number(23)),
			c("meine hunter fortune ist 145", e(Nlu.Intent.SET_HUNTER_FORTUNE).number(145)),
			c("was ist eigentlich lizzard king", e(Nlu.Intent.WHAT_IS).shard("Lizard King")),
			c("best stuff for zombie slayer pls", e(Nlu.Intent.ACTIVITY_PLAN).pursuit(Playbook.Pursuit.SLAYER, "zombie")),
			c("spinnen slayer build?", e(Nlu.Intent.ACTIVITY_PLAN).pursuit(Playbook.Pursuit.SLAYER, "spider")),
			c("i wanna go fishing what do i need", e(Nlu.Intent.ACTIVITY_PLAN).pursuit(Playbook.Pursuit.FISHING, null)),
			c("how many shards of newt do i have rn", e(Nlu.Intent.STOCK_INFO).shard("Newt")),
			c("was fehlt mir noch damit hunter fortune max ist", e(Nlu.Intent.MISSING_FOR).stat("Hunting Fortune")),
			c("whats my slayer lvl", e(Nlu.Intent.PROFILE_INFO).topic("slayer")),
			c("add megalit to level 10 and also leviathan", e(Nlu.Intent.GOAL_ATTRIBUTE).shard("Megalith").level(10),
					e(Nlu.Intent.GOAL_ATTRIBUTE).shard("Leviathan")),
			c("i need 64 glacite walker for a fusion", e(Nlu.Intent.GOAL_AMOUNT).shard("Glacite Walker").number(64)),
			c("pausier das hunter fortune ziel", e(Nlu.Intent.PAUSE_GOAL).stat("Hunting Fortune")),
			c("lösch das ziel magic find", e(Nlu.Intent.DELETE_GOAL).stat("Magic Find")),
			c("mach ein neues profil namens Dungeons", e(Nlu.Intent.PROFILE_CREATE)),
			c("why cant i get primordal", e(Nlu.Intent.WHY).shard("Primordial")),
			c("farming fortune maxen bitte", e(Nlu.Intent.GOAL_STAT).stat("Farming Fortune")),
			c("tell me everything about the hideonleef shard", e(Nlu.Intent.WHAT_IS).shard("Hideonleaf")),
			c("ich will ender slayer machen, was brauch ich", e(Nlu.Intent.ACTIVITY_PLAN).pursuit(Playbook.Pursuit.SLAYER, "enderman")),
			c("where do i farm salmon shards", e(Nlu.Intent.WHERE).alt(Nlu.Intent.HOW_GET).shard("Salmon")),
			c("whats the fastest way to get 10 basilisk", e(Nlu.Intent.HOW_GET).alt(Nlu.Intent.GOAL_AMOUNT).shard("Basilisk")),
			c("kann ich jetzt gerade was machen", e(Nlu.Intent.NOW)),
			c("all legendary attributes to max", e(Nlu.Intent.GOAL_GROUP).group("rarity:LEGENDARY")),
			c("set my grove to 30 and fly to 12", e(Nlu.Intent.SET_STOCK).shard("Grove").number(30), e(Nlu.Intent.SET_STOCK).shard("Fly").number(12)),
			c("ich spiel kein rift", e(Nlu.Intent.PLAYSTYLE).off(Source.Activity.RIFT)),
			c("which shards boost sea creature chance", e(Nlu.Intent.STAT_GIVERS).stat("Sea Creature Chance")),
			c("i want to max my magic find and do dungeons", e(Nlu.Intent.GOAL_STAT).stat("Magic Find"),
					e(Nlu.Intent.ACTIVITY_PLAN).pursuit(Playbook.Pursuit.DUNGEONS, null)),
			c("erzähl mir nen witz", e(Nlu.Intent.UNKNOWN)),
			c("wie viele grove hab ich und wo krieg ich mehr", e(Nlu.Intent.STOCK_INFO).shard("Grove"),
					e(Nlu.Intent.WHERE).alt(Nlu.Intent.HOW_GET).shard("Grove")),
			c("show me what to do for blaze slayer", e(Nlu.Intent.ACTIVITY_PLAN).pursuit(Playbook.Pursuit.SLAYER, "blaze")));

	private FreeSentences() {}
}
