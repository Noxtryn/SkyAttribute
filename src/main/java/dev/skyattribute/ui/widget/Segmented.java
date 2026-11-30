package dev.skyattribute.ui.widget;

import dev.skyattribute.ui.Argb;
import dev.skyattribute.ui.Palette;
import dev.skyattribute.ui.Typo;
import dev.skyattribute.ui.Ui;

import java.util.function.IntConsumer;

/** Segmente: zwei bis vier kurze Optionen, die Auswahl gleitet (Feder). */
public class Segmented extends Widget {
	private final String[] options;
	private final String[] shown;
	private final int[] widths;
	public int selected;
	private final IntConsumer onChange;
	private int hoverIndex = -1;

	public Segmented(String[] options, int selected, IntConsumer onChange) {
		this.options = options;
		this.shown = new String[options.length];
		this.widths = new int[options.length];
		this.selected = selected;
		this.onChange = onChange;
	}

	@Override
	public int preferredWidth() {
		int w = 0;
		for (String o : options) w = Math.max(w, Typo.width(o, Typo.Role.BODY));
		return (w + 2 * Ui.S12) * options.length + 4;
	}

	@Override
	public int preferredHeight() {
		return Ui.CONTROL_H;
	}

	@Override
	protected void layout() {
		float segW = (b.w() - 4) / (float) options.length;
		for (int i = 0; i < options.length; i++) {
			shown[i] = Typo.fit(options[i], Math.round(segW) - 6, Typo.Role.BODY);
			widths[i] = Typo.width(shown[i], Typo.Role.BODY);
		}
	}

	@Override
	public boolean interactive() {
		return true;
	}

	private int indexAt(double mx) {
		float segW = (b.w() - 4) / (float) options.length;
		int i = (int) ((mx - b.x() - 2) / segW);
		return Math.max(0, Math.min(options.length - 1, i));
	}

	@Override
	public boolean mouseDown(Ctx x, double mx, double my, int button) {
		if (!enabled || button != 0) return false;
		int i = indexAt(mx);
		if (i != selected) {
			selected = i;
			if (onChange != null) onChange.accept(i);
		}
		x.capture(this);
		return true;
	}

	@Override
	public void render(Ctx x) {
		float segW = (b.w() - 4) / (float) options.length;
		hoverIndex = hovered(x) && x.hover == this ? indexAt(x.mx()) : (forced == Forced.HOVER ? (selected + 1) % options.length : -1);
		float pos = x.motion.spring(this, selected);
		x.c.pushAlpha(enabledAlpha());
		x.c.round(b, Ui.R_CONTROL, Palette.control());
		if (hoverIndex >= 0 && hoverIndex != selected) {
			x.c.round(b.x() + 2 + hoverIndex * segW, b.y() + 2, segW, b.h() - 4, Ui.R_CONTROL - 2, Palette.hover());
		}
		float sx = b.x() + 2 + pos * segW;
		x.c.shadow(sx, b.y() + 2, segW, b.h() - 4, Ui.R_CONTROL - 2, 2, 1, Palette.theme().shadow());
		x.c.round(sx, b.y() + 2, segW, b.h() - 4, Ui.R_CONTROL - 2, Palette.theme().dark() ? Argb.mix(Palette.raised(), 0xFFFFFFFF, 0.08f) : Palette.raised());
		for (int i = 0; i < options.length; i++) {
			int cx = Math.round(b.x() + 2 + i * segW + (segW - widths[i]) / 2f);
			int col = i == selected ? Palette.text1() : Palette.text2();
			x.c.text(shown[i], cx, b.y() + (b.h() - Typo.capHeight(Typo.Role.BODY)) / 2, Typo.Role.BODY, col);
		}
		x.c.popAlpha();
	}
}
