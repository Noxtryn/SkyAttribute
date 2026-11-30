package dev.skyattribute.hunt;

import dev.skyattribute.data.Region;
import dev.skyattribute.data.ShardData;

/** Die Insel einer Falle: die oberste Region des Ortes ("Torrhus Canyon" → "Galatea"). Ohne Minecraft. */
public final class Islands {
	private Islands() {}

	/**
	 * Name der obersten Region zu dem, was Tab-Liste oder Scoreboard als Ort nennen. Ein Ort, den die Daten nicht kennen, bleibt
	 * wie er ist; null oder leer ergibt "" (unbekannt).
	 */
	public static String top(ShardData d, String area) {
		if (area == null || area.isBlank()) return "";
		String a = area.strip();
		if (d == null) return a;
		Region r = Region.detect(d.regions(), a, a);
		if (r == null) return a;
		return r.parent() == null ? r.name() : r.parent();
	}
}
