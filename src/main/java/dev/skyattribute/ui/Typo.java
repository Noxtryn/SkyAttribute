package dev.skyattribute.ui;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

import java.util.List;

/**
 * Die EINZIGE Stelle, die Text misst und zeichnet (außer dem Minecraft-Textfeld, siehe TextField).
 * Heute Minecraft-Schrift in ganzen Stufen; eine glatte Schrift kann später hier allein dazukommen.
 */
public final class Typo {
	private Typo() {}

	/** Schriftrollen: Titel (2x), Überschrift, Text, Nebentext. */
	public enum Role {
		TITLE(2), HEADING(1), BODY(1), MUTED(1);

		public final int scale;

		Role(int scale) {
			this.scale = scale;
		}

		/** Standardfarbe der Rolle. */
		public int color() {
			return this == MUTED ? Palette.text2() : Palette.text1();
		}
	}

	static Font font() {
		return Minecraft.getInstance().font;
	}

	public static int lineHeight(Role r) {
		return font().lineHeight * r.scale;
	}

	/** Höhe der Großbuchstaben ohne Unterlänge (zum optischen Zentrieren). */
	public static int capHeight(Role r) {
		return 7 * r.scale;
	}

	public static int width(String s, Role r) {
		return s == null || s.isEmpty() ? 0 : font().width(s) * r.scale;
	}

	public static int width(FormattedCharSequence s, Role r) {
		return s == null ? 0 : font().width(s) * r.scale;
	}

	/** Kürzt mit "…", damit der Text in {@code maxW} passt. Beim Layout aufrufen, nicht pro Frame. */
	public static String fit(String s, int maxW, Role r) {
		if (s == null || s.isEmpty() || maxW <= 0) return "";
		if (width(s, r) <= maxW) return s;
		int ell = width("…", r);
		if (ell > maxW) return "";
		return font().plainSubstrByWidth(s, (maxW - ell) / r.scale) + "…";
	}

	/** Zeilenumbruch für Fließtext. Beim Layout aufrufen, nicht pro Frame. */
	public static List<FormattedCharSequence> wrap(String s, int maxW, Role r) {
		return font().split(Component.literal(s == null ? "" : s), Math.max(10, maxW / r.scale));
	}

	/**
	 * Wie {@link #wrap}, aber als einfache Zeichenketten (zum Einblenden Wort für Wort: Teilzeilen lassen sich daraus schneiden).
	 * Beim Layout aufrufen, nicht pro Frame.
	 */
	public static List<String> wrapLines(String s, int maxW, Role r) {
		List<FormattedCharSequence> seqs = wrap(s, maxW, r);
		List<String> out = new java.util.ArrayList<>(seqs.size());
		for (FormattedCharSequence q : seqs) {
			StringBuilder sb = new StringBuilder();
			q.accept((i, style, cp) -> {
				sb.appendCodePoint(cp);
				return true;
			});
			out.add(sb.toString());
		}
		return out;
	}

	/** Zeichnet sofort (nur von {@link Canvas#flush} benutzt, damit Text über den Flächen liegt). */
	static void draw(GuiGraphicsExtractor g, String s, FormattedCharSequence seq, int x, int y, Role r, int argb) {
		if (Argb.a(argb) < 8) return; // fast unsichtbar: Minecraft würde es ohnehin auslassen
		Font f = font();
		if (r.scale == 1) {
			if (seq != null) g.text(f, seq, x, y, argb, false);
			else g.text(f, s, x, y, argb, false);
			return;
		}
		g.pose().pushMatrix();
		g.pose().translate(x, y);
		g.pose().scale(r.scale, r.scale);
		if (seq != null) g.text(f, seq, 0, 0, argb, false);
		else g.text(f, s, 0, 0, argb, false);
		g.pose().popMatrix();
	}
}
