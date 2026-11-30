package dev.skyattribute.data;

/**
 * Ein Effekt eines Shards.
 *
 * @param stat      Stat-Name (z. B. "Hunting Fortune"); bei {@link Kind#TEXT} der Attribut-Name
 * @param level1    Wert auf Level 1
 * @param level10   Wert auf Level 10
 * @param unit      flach, Prozent oder Sekunden
 * @param condition Bedingung ("towards COMMON Attributes", "on Foraging Islands"); bei TEXT der ganze Satz; "" = keine
 * @param kind      STAT = Stat sauber erkannt, TEXT = Effekt ist ein Satz ohne markierten Stat
 * @param scaling   LINEAR = Level x Wert auf Level 1 (ANNAHME, wird später am Attribute Menu geprüft),
 *                  INTERPOLATED = Wert ändert sich anders (z. B. sinkt), zwischen Level 1 und 10 linear angenommen
 */
public record Effect(String stat, double level1, double level10, Unit unit, String condition, Kind kind, Scaling scaling) {

	public enum Unit {
		FLAT, PERCENT, SECONDS;

		public String suffix() {
			return switch (this) {
				case FLAT -> "";
				case PERCENT -> "%";
				case SECONDS -> "s";
			};
		}
	}

	public enum Kind {
		STAT, TEXT
	}

	public enum Scaling {
		LINEAR, INTERPOLATED
	}

	/**
	 * Wert auf {@code level} (1..10). ANNAHME für LINEAR: Level x Wert auf Level 1. Ungeprüft im Spiel.
	 */
	public double valueAt(int level) {
		int l = Math.max(1, Math.min(10, level));
		if (scaling == Scaling.LINEAR) return level1 * l;
		return level1 + (level10 - level1) * (l - 1) / 9.0;
	}
}
