package dev.skyattribute.ui.widget;

import dev.skyattribute.ui.Argb;
import dev.skyattribute.ui.Icon;
import dev.skyattribute.ui.Palette;
import dev.skyattribute.ui.Typo;
import dev.skyattribute.ui.Ui;

import java.util.function.IntSupplier;

/**
 * Filter-Abzeichen zum Anklicken (Pille). Ausgewählt: Akzent-Fläche. {@link #removable}: mit ✕ (aktive Filter).
 * Optional ein Farbpunkt (z. B. Seltenheit).
 */
public class Chip extends Pressable {
	public static final int H = 16;
	private final String label;
	private final int labelW;
	public boolean selected;
	public boolean removable;
	private IntSupplier dot;

	public Chip(String label) {
		this.label = label;
		this.labelW = Typo.width(label, Typo.Role.BODY);
	}

	public Chip dot(IntSupplier color) {
		dot = color;
		return this;
	}

	/** Wie ein Klick (auch wenn der Chip gerade nicht sichtbar ist). */
	public void press() {
		if (onClick != null) onClick.run();
	}

	public String label() {
		return label;
	}

	@Override
	public int preferredWidth() {
		return labelW + 2 * Ui.S8 + (dot != null ? 8 : 0) + (removable ? Ui.ICON + 2 : 0);
	}

	@Override
	public int preferredHeight() {
		return H;
	}

	@Override
	public void render(Ctx x) {
		float hot = hoverT(x);
		int bg = selected ? Palette.accentSoft() : Argb.mix(Palette.control(), Argb.mix(Palette.control(), Palette.text1(), 0.10f), hot);
		x.c.round(b, b.h() / 2f, bg);
		if (selected) x.c.outline(b, b.h() / 2f, x.c.hair(), Argb.fade(Palette.accent(), 0.6f));
		int tx = b.x() + Ui.S8;
		if (dot != null) {
			x.c.round(tx, b.y() + (b.h() - 5) / 2f, 5, 5, 2.5f, dot.getAsInt() | 0xFF000000);
			tx += 8;
		}
		int fg = selected ? Palette.accentText() : Palette.text1();
		x.c.text(label, tx, b.y() + (b.h() - Typo.capHeight(Typo.Role.BODY)) / 2, Typo.Role.BODY, fg);
		if (removable) x.c.icon(Icon.CROSS, tx + labelW + 2, b.y() + (b.h() - Ui.ICON) / 2f, 1, Argb.mix(Palette.text2(), Palette.text1(), hot));
	}
}
