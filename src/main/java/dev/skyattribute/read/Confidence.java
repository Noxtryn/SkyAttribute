package dev.skyattribute.read;

/**
 * Wie sicher ein Leser ist. HIGH: am bekannten Format erkannt (NEU-Lore, Item-Daten). MEDIUM: Name oder Muster passt,
 * das Hypixel-Format ist aber nicht bestätigt (wird gespeichert, Herkunft sichtbar). LOW: geraten, wird nur gelernt.
 */
public enum Confidence {
	HIGH, MEDIUM, LOW;

	public boolean atLeast(Confidence c) {
		return ordinal() <= c.ordinal();
	}

	public static Confidence min(Confidence a, Confidence b) {
		return a.ordinal() >= b.ordinal() ? a : b;
	}
}
