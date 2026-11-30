package dev.skyattribute.guide;

import dev.skyattribute.fusion.Plan;
import dev.skyattribute.fusion.Stock;
import dev.skyattribute.planner.PlanResult;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

/**
 * Ziele für die Region: aus dem Plan die Sammel-Posten dieser Insel, die noch fehlen (gleiche Rechnung wie das HUD: nötig = Bestand
 * bei der Rechnung + Menge des Postens, da = Bestand jetzt). Habe ich genug, fällt der Shard heraus – und damit auch seine
 * Markierung.
 */
public final class Targets {
	private Targets() {}

	public static List<GuideTarget> forRegion(PlanResult result, Map<String, String> parentOf, String region, Stock planStock, Stock live) {
		List<GuideTarget> out = new ArrayList<>();
		if (result == null || result.plan == null || result.empty() || region == null) return out;
		for (Plan.Collect c : result.plan.collect) {
			if (!here(c.region(), region, parentOf)) continue;
			String id = c.shard().id();
			int need = Math.max(1, planStock.count(id) + c.amount());
			int have = Math.max(0, live.count(id));
			if (have >= need) continue;
			out.add(new GuideTarget(c.shard(), need - have, c.kind(), c.place(), c.region()));
		}
		out.sort(Comparator.comparingInt(GuideTarget::missing).reversed());
		return out;
	}

	/** Alle Posten, die noch fehlen, egal wo (für "geh nach …"). */
	public static List<GuideTarget> all(PlanResult result, Stock planStock, Stock live) {
		List<GuideTarget> out = new ArrayList<>();
		if (result == null || result.plan == null || result.empty()) return out;
		for (Plan.Collect c : result.plan.collect) {
			String id = c.shard().id();
			int need = Math.max(1, planStock.count(id) + c.amount());
			int have = Math.max(0, live.count(id));
			if (have < need) out.add(new GuideTarget(c.shard(), need - have, c.kind(), c.place(), c.region()));
		}
		return out;
	}

	static boolean here(String collectRegion, String region, Map<String, String> parentOf) {
		if (region == null || collectRegion == null) return false;
		if (collectRegion.equalsIgnoreCase("Anywhere")) return true;
		String a = parentOf.getOrDefault(collectRegion, collectRegion), b = parentOf.getOrDefault(region, region);
		return a.equalsIgnoreCase(b);
	}
}
