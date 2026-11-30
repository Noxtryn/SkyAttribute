package dev.skyattribute.planner;

import dev.skyattribute.data.Rarity;
import dev.skyattribute.data.ShardData;
import dev.skyattribute.data.ShardQuery;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

/** Vorlagen für Ziele: "Max Hunter Fortune", "Max Magic Find", "Max &lt;Stat&gt;", "All &lt;Skill&gt; attributes", "All &lt;Rarity&gt; attributes". */
public final class Templates {
	public record Template(String name, Supplier<Goal> make) {}

	private Templates() {}

	public static List<Template> all(ShardData d) {
		List<Template> out = new ArrayList<>();
		out.add(new Template("Max Hunter Fortune", () -> Goal.stat("Hunting Fortune", 10)));
		out.add(new Template("Max Magic Find", () -> Goal.stat("Magic Find", 10)));
		for (String stat : d.statIndex().keySet()) {
			if (stat.equalsIgnoreCase("Hunting Fortune") || stat.equalsIgnoreCase("Magic Find")) continue;
			out.add(new Template("Max " + stat, () -> Goal.stat(stat, 10)));
		}
		for (String skill : ShardQuery.allSkills(d)) out.add(new Template("All " + skill + " attributes", () -> Goal.group("skill:" + skill, 10)));
		for (Rarity r : Rarity.values()) out.add(new Template("All " + r.label() + " attributes", () -> Goal.group("rarity:" + r.name(), 10)));
		return out;
	}

	/** Die drei Vorlagen für den Einstieg auf Home. */
	public static List<Template> starters(ShardData d) {
		List<Template> all = all(d);
		return List.of(all.get(0), all.get(1), all.stream().filter(t -> t.name().equals("All Hunting attributes")).findFirst().orElse(all.get(2)));
	}
}
