package dev.skyattribute.read;

import java.util.Locale;

/** Römische Zahlen (I … C) und arabische Ziffern lesen. */
public final class Roman {
	private Roman() {}

	/** "IV" → 4, "12" → 12, sonst -1. */
	public static int parse(String s) {
		if (s == null || s.isEmpty()) return -1;
		if (s.chars().allMatch(Character::isDigit)) {
			try {
				return Integer.parseInt(s);
			} catch (NumberFormatException e) {
				return -1;
			}
		}
		String u = s.toUpperCase(Locale.ROOT);
		if (!u.matches("[IVXLC]+")) return -1;
		int total = 0, prev = 0;
		for (int i = u.length() - 1; i >= 0; i--) {
			int v = switch (u.charAt(i)) {
				case 'I' -> 1;
				case 'V' -> 5;
				case 'X' -> 10;
				case 'L' -> 50;
				default -> 100;
			};
			total += v < prev ? -v : v;
			prev = Math.max(prev, v);
		}
		return total;
	}
}
