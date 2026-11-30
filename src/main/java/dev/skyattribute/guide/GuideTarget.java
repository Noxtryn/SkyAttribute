package dev.skyattribute.guide;

import dev.skyattribute.data.Shard;

/**
 * Ein Shard, der mir in dieser Region noch fehlt: wie viele, wie man ihn bekommt ("Hunting", "Trap", "Fishing", "Shop" …), wo
 * (Ort aus den Daten, z. B. "Murkwater Depths") und auf welcher Insel.
 */
public record GuideTarget(Shard shard, int missing, String kind, String place, String region) {
	/** Fallen, Angeln, Läden, Baum-Geschenke: der Weg geht zum Ort, nicht zu einem Mob. */
	public boolean toPlace() {
		String k = kind == null ? "" : kind.toLowerCase(java.util.Locale.ROOT);
		return k.contains("trap") || k.contains("fish") || k.contains("shop") || k.contains("npc") || k.contains("gift");
	}
}
