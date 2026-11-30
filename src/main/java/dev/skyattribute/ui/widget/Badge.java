package dev.skyattribute.ui.widget;

import dev.skyattribute.ui.Argb;
import dev.skyattribute.ui.Palette;
import dev.skyattribute.ui.Typo;

import java.util.function.IntSupplier;

/** Kleines Abzeichen (Pille): Status, Seltenheit, Kategorie, "Example". Farbe wird live aus dem Theme gelesen. */
public class Badge extends Widget {
	public static final int H = 13;
	private final String text;
	private final IntSupplier color;
	private final int textW;
	private boolean solid;

	public Badge(String text, IntSupplier color) {
		this.text = text;
		this.color = color;
		this.textW = Typo.width(text, Typo.Role.BODY);
	}

	public static Badge status(String text, Palette.Status s) {
		return new Badge(text, s::color);
	}

	public static Badge rarity(Palette.Rarity r) {
		return new Badge(r.label, r::color);
	}

	public static Badge category(Palette.Category c) {
		return new Badge(c.label, c::color);
	}

	/** Gefüllt statt getönt. */
	public Badge solid() {
		solid = true;
		return this;
	}

	@Override
	public int preferredWidth() {
		return textW + 10;
	}

	@Override
	public int preferredHeight() {
		return H;
	}

	@Override
	public void render(Ctx x) {
		int c = color.getAsInt() | 0xFF000000;
		int bg, fg;
		if (solid) {
			bg = c;
			fg = Argb.luminance(c) > 0.6f ? 0xFF101216 : 0xFFFFFFFF;
		} else {
			bg = Argb.fade(c, Palette.theme().dark() ? 0.18f : 0.14f);
			fg = Palette.theme().dark() ? c : Argb.shade(c, -0.25f);
		}
		x.c.round(b, b.h() / 2f, bg);
		x.c.text(text, b.x() + (b.w() - textW) / 2, b.y() + (b.h() - Typo.capHeight(Typo.Role.BODY)) / 2, Typo.Role.BODY, fg);
	}
}
