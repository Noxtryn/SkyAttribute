package dev.skyattribute.ui.widget;

import dev.skyattribute.ui.Argb;
import dev.skyattribute.ui.Palette;
import dev.skyattribute.ui.Typo;
import dev.skyattribute.ui.Ui;

import java.util.function.IntConsumer;

/** Tabs mit gleitender Unterstreichung im Akzent. */
public class Tabs extends Widget {
	public static final int H = 24;
	private final String[] labels;
	private final int[] widths, xs;
	public int selected;
	private final IntConsumer onChange;

	public Tabs(String[] labels, int selected, IntConsumer onChange) {
		this.labels = labels;
		this.widths = new int[labels.length];
		this.xs = new int[labels.length];
		this.selected = selected;
		this.onChange = onChange;
	}

	@Override
	public int preferredHeight() {
		return H;
	}

	@Override
	protected void layout() {
		int x = b.x();
		for (int i = 0; i < labels.length; i++) {
			widths[i] = Typo.width(labels[i], Typo.Role.BODY);
			xs[i] = x;
			x += widths[i] + Ui.S24;
		}
	}

	/** Wie ein Klick auf Tab {@code i} (Selbsttest). */
	public void select(int i) {
		if (i < 0 || i >= labels.length || i == selected) return;
		selected = i;
		if (onChange != null) onChange.accept(i);
	}

	@Override
	public boolean interactive() {
		return true;
	}

	private int indexAt(double mx) {
		for (int i = 0; i < labels.length; i++) {
			if (mx >= xs[i] - Ui.S8 && mx < xs[i] + widths[i] + Ui.S8 + 4) return i;
		}
		return -1;
	}

	@Override
	public boolean mouseDown(Ctx x, double mx, double my, int button) {
		if (button != 0) return false;
		int i = indexAt(mx);
		if (i < 0) return false;
		x.capture(this);
		if (i != selected) {
			selected = i;
			if (onChange != null) onChange.accept(i);
		}
		return true;
	}

	@Override
	public void render(Ctx x) {
		int hoverI = x.hover == this ? indexAt(x.mx()) : (forced == Forced.HOVER ? (selected + 1) % labels.length : -1);
		x.c.hline(b.x(), b.bottom() - x.c.hair(), b.w(), Palette.line());
		for (int i = 0; i < labels.length; i++) {
			int col = i == selected ? Palette.text1() : (i == hoverI ? Argb.mix(Palette.text2(), Palette.text1(), 0.6f) : Palette.text2());
			x.c.text(labels[i], xs[i], b.y() + (b.h() - Typo.capHeight(Typo.Role.BODY)) / 2 - 1, Typo.Role.BODY, col);
		}
		float ix = x.motion.spring(xs, xs[selected]);
		float iw = x.motion.spring(widths, widths[selected]);
		x.c.round(ix, b.bottom() - 2, iw, 2, 1, Palette.accent());
	}
}
