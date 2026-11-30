package dev.skyattribute.hud;

/**
 * Position der HUD-Karte als Anker (je Achse Anfang/Mitte/Ende) plus Abstand als Anteil der Bildschirmgröße. So bleibt sie
 * bei jeder GUI-Skalierung und Fenstergröße an derselben Stelle und immer ganz im Bild. Ohne Minecraft, getestet.
 */
public final class HudPlacement {
	public static final String START = "start", CENTER = "center", END = "end";

	/** Anker und Abstand (Anteil der Breite/Höhe; bei "center" vom Mittelpunkt aus, bei "end" vom rechten/unteren Rand). */
	public record Placement(String ax, String ay, double fx, double fy) {}

	private HudPlacement() {}

	/** Linke obere Ecke der Karte (w × h) auf einem Bildschirm (sw × sh), immer ganz im Bild. */
	public static int[] position(Placement p, int sw, int sh, int w, int h) {
		int x = axis(p.ax(), p.fx(), sw, w);
		int y = axis(p.ay(), p.fy(), sh, h);
		x = Math.max(0, Math.min(Math.max(0, sw - w), x));
		y = Math.max(0, Math.min(Math.max(0, sh - h), y));
		return new int[] {x, y};
	}

	private static int axis(String anchor, double f, int size, int len) {
		int off = (int) Math.round(f * size);
		return switch (anchor) {
			case CENTER -> (size - len) / 2 + off;
			case END -> size - len - off;
			default -> off;
		};
	}

	/** Nach dem Ziehen: nächster Anker (Drittel, in dem die Kartenmitte liegt) und Abstand als Anteil. */
	public static Placement fromPixels(int x, int y, int sw, int sh, int w, int h) {
		x = Math.max(0, Math.min(Math.max(0, sw - w), x));
		y = Math.max(0, Math.min(Math.max(0, sh - h), y));
		String ax = anchorFor(x + w / 2.0, sw), ay = anchorFor(y + h / 2.0, sh);
		return new Placement(ax, ay, fraction(ax, x, sw, w), fraction(ay, y, sh, h));
	}

	private static String anchorFor(double center, int size) {
		if (center < size / 3.0) return START;
		if (center > size * 2 / 3.0) return END;
		return CENTER;
	}

	private static double fraction(String anchor, int pos, int size, int len) {
		if (size <= 0) return 0;
		return switch (anchor) {
			case CENTER -> (pos - (size - len) / 2.0) / size;
			case END -> (size - len - pos) / (double) size;
			default -> pos / (double) size;
		};
	}
}
