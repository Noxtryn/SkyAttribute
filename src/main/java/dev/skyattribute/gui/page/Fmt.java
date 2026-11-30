package dev.skyattribute.gui.page;

import dev.skyattribute.data.Effect;

import java.util.Locale;

/** Zahlen und Regeln für die Anzeige (nur bei Layout/Änderung aufrufen). */
final class Fmt {
	private Fmt() {}

	static String num(double v) {
		if (Math.abs(v - Math.rint(v)) < 1e-9) return String.valueOf((long) Math.rint(v));
		String s = String.format(Locale.ROOT, "%.2f", v);
		while (s.endsWith("0")) s = s.substring(0, s.length() - 1);
		return s.endsWith(".") ? s.substring(0, s.length() - 1) : s;
	}

	/** "+25", "12.5%", "300s"; {@code approx}: "~" für angenommene Werte. */
	static String value(Effect e, int level, boolean approx) {
		double v = e.valueAt(level);
		String sign = e.unit() == Effect.Unit.SECONDS ? "" : "+";
		return (approx ? "~" : "") + sign + num(v) + e.unit().suffix();
	}

	static String thousands(int n) {
		return String.format(Locale.ROOT, "%,d", n);
	}

	/** Regel der Quelle in Worten: "Common&Forest" -> "Common + Forest", "Uncommon+" -> "Uncommon or higher". */
	static String rule(String r) {
		if (r == null || r.isBlank()) return "";
		String s = r.replace("&", " + ").replace("|", " or ");
		s = s.replaceAll("(Common|Uncommon|Rare|Epic|Legendary)\\+", "$1 or higher");
		return s.replaceAll("\\s+", " ").trim();
	}

	static String plural(int n, String one, String many) {
		return thousands(n) + " " + (n == 1 ? one : many);
	}
}
