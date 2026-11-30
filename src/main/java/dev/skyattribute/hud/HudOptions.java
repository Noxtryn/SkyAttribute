package dev.skyattribute.hud;

/**
 * Was das HUD zeigt (aus den Einstellungen, ohne Minecraft): Dichte, Zahl der Zeilen und die abschaltbaren Teile.
 *
 * @param detailed    ausführlich (Art und Ort, Rate, Restzeit) statt kompakt (eine Zeile je Shard)
 * @param maxRows     höchstens so viele Shard-Zeilen, der Rest als "+3 more"
 * @param showRate    gemessene/geschätzte Rate (nur ausführlich)
 * @param showTime    Restzeit (nur ausführlich)
 * @param showPlace   Art und Ort, z. B. "Trap · Murkwater Depths" (nur ausführlich)
 * @param showNext    Fuß "Next: …", wenn hier nichts mehr fehlt
 * @param showActions Fuß-Zeilen "Fuse …" / "Syphon …", wenn das jetzt geht
 */
public record HudOptions(boolean detailed, int maxRows, boolean showRate, boolean showTime, boolean showPlace, boolean showNext, boolean showActions) {
	public static final HudOptions DEFAULT = new HudOptions(false, 5, true, true, true, true, true);

	public HudOptions {
		maxRows = Math.max(1, Math.min(10, maxRows));
	}
}
