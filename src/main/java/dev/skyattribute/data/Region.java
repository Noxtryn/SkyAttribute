package dev.skyattribute.data;

import java.util.List;
import java.util.Locale;

/**
 * Eine Region (Insel) mit Erkennungs-Regel: Die "Area:"-Zeile der Tab-Liste oder die Ortszeile im Scoreboard enthält
 * eines der Stichwörter (ohne Groß/klein). Regionen mit {@link #parent} (Torrhus Canyon, Critter Safari) gewinnen vor
 * ihrer Elterninsel (Galatea). Die genauen Namen im Spiel klären später die Dumps.
 */
public record Region(String name, String parent, List<String> match) {

	public boolean matches(String text) {
		if (text == null || text.isBlank()) return false;
		String t = text.toLowerCase(Locale.ROOT);
		for (String m : match) if (t.contains(m)) return true;
		return false;
	}

	/** Region für die Tab-Zeile "Area:" und/oder die Scoreboard-Ortszeile; die genauere (mit parent) gewinnt. Null = unbekannt. */
	public static Region detect(List<Region> regions, String areaLine, String scoreboardLocation) {
		Region best = null;
		for (Region r : regions) {
			if (!r.matches(areaLine) && !r.matches(scoreboardLocation)) continue;
			if (best == null || (best.parent == null && r.parent != null)) best = r;
		}
		return best;
	}
}
