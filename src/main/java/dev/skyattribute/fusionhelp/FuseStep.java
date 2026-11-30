package dev.skyattribute.fusionhelp;

import dev.skyattribute.data.Shard;
import dev.skyattribute.fusion.Plan;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Ein Fusion-Schritt des Plans für den Helfer: je Fusion {@code aPer} A + {@code bPer} B → {@code outPer} Ergebnis;
 * {@code fusions} Fusionen sind laut Plan noch nötig. Der Schlüssel hängt nicht von der Reihenfolge von A und B ab.
 */
public record FuseStep(String key, Shard a, int aPer, Shard b, int bPer, Shard result, int outPer, int fusions) {

	public static String key(Shard a, Shard b, Shard result) {
		String x = a.id(), y = b.id();
		return result.id() + "<" + (x.compareTo(y) <= 0 ? x + "+" + y : y + "+" + x);
	}

	/** A + A (zweimal derselbe Shard). */
	public boolean same() {
		return a.equals(b);
	}

	/** Verbrauch für {@code n} Fusionen je Shard-ID. */
	public Map<String, Integer> need(int n) {
		Map<String, Integer> m = new LinkedHashMap<>();
		m.merge(a.id(), aPer * n, Integer::sum);
		m.merge(b.id(), bPer * n, Integer::sum);
		return m;
	}

	/** "5 Verdant + 2 Coralot → 2 Newt". */
	public String label() {
		return aPer + " " + a.name() + " + " + bPer + " " + b.name() + " → " + outPer + " " + result.name();
	}

	/** Gehört diese Auswahl (zwei Zutaten, Reihenfolge egal) zu diesem Schritt? */
	public boolean pair(Shard x, Shard y) {
		return x != null && y != null && ((x.equals(a) && y.equals(b)) || (x.equals(b) && y.equals(a)));
	}

	/** Schritte aus dem Plan in Fusions-Reihenfolge (Zutaten vor Ergebnis); gleiche Schritte zusammengefasst. */
	public static List<FuseStep> fromPlan(Plan plan) {
		if (plan == null) return List.of();
		Map<String, FuseStep> m = new LinkedHashMap<>();
		for (Plan.Step s : plan.steps) {
			if (s.fusions() <= 0) continue;
			String k = key(s.a(), s.b(), s.result());
			int aPer = Math.max(1, s.consumeA() / s.fusions()), bPer = Math.max(1, s.consumeB() / s.fusions());
			FuseStep old = m.get(k);
			int f = s.fusions() + (old == null ? 0 : old.fusions());
			m.put(k, new FuseStep(k, s.a(), aPer, s.b(), bPer, s.result(), Math.max(1, s.perFusion()), f));
		}
		return new ArrayList<>(m.values());
	}
}
