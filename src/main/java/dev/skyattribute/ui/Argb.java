package dev.skyattribute.ui;

/** Kleine Farbrechnungen (ARGB als int). */
public final class Argb {
	private Argb() {}

	public static int a(int c) {
		return c >>> 24;
	}

	public static int rgb(int c) {
		return c & 0xFFFFFF;
	}

	public static int of(int alpha, int rgb) {
		return (Math.max(0, Math.min(255, alpha)) << 24) | (rgb & 0xFFFFFF);
	}

	/** Alpha mit {@code f} (0..1) multiplizieren. */
	public static int fade(int c, float f) {
		if (f >= 1f) return c;
		if (f <= 0f) return c & 0xFFFFFF;
		return (Math.round(a(c) * f) << 24) | (c & 0xFFFFFF);
	}

	/** Lineare Mischung von a nach b (alle vier Kanäle). */
	public static int mix(int a, int b, float t) {
		if (t <= 0) return a;
		if (t >= 1) return b;
		int aa = a >>> 24, ar = (a >> 16) & 255, ag = (a >> 8) & 255, ab = a & 255;
		int ba = b >>> 24, br = (b >> 16) & 255, bg = (b >> 8) & 255, bb = b & 255;
		return (Math.round(aa + (ba - aa) * t) << 24) | (Math.round(ar + (br - ar) * t) << 16)
				| (Math.round(ag + (bg - ag) * t) << 8) | Math.round(ab + (bb - ab) * t);
	}

	/** Heller ({@code f} > 0) oder dunkler ({@code f} < 0), Alpha bleibt. */
	public static int shade(int c, float f) {
		int target = f >= 0 ? (c & 0xFF000000) | 0xFFFFFF : c & 0xFF000000;
		return mix(c, target, Math.abs(f));
	}

	/** Relative Helligkeit 0..1 (für Textfarbe auf Akzent). */
	public static float luminance(int c) {
		float r = ((c >> 16) & 255) / 255f, g = ((c >> 8) & 255) / 255f, b = (c & 255) / 255f;
		return 0.2126f * r + 0.7152f * g + 0.0722f * b;
	}

	/** "#RRGGBB" bzw. "RRGGBB" lesen, -1 wenn ungültig. */
	public static int parseHex(String s) {
		if (s == null) return -1;
		String t = s.trim();
		if (t.startsWith("#")) t = t.substring(1);
		if (t.length() != 6) return -1;
		try {
			return Integer.parseInt(t, 16);
		} catch (NumberFormatException e) {
			return -1;
		}
	}

	public static String hex(int rgb) {
		return String.format("#%06X", rgb & 0xFFFFFF);
	}
}
