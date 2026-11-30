package dev.skyattribute.ui.widget;

import dev.skyattribute.ui.Palette;
import dev.skyattribute.ui.Rect;

import java.util.function.IntConsumer;

/** Farbfelder (Kreise). {@link #selectedRgb} ist die gewählte Farbe; passt keine, ist kein Feld markiert. */
public class Swatches extends Widget {
	private static final int D = 14, GAP = 6;
	private final int[] colors;
	private final String[] names;
	public int selectedRgb;
	private final IntConsumer onPick;

	public Swatches(int[] colors, String[] names, int selectedRgb, IntConsumer onPick) {
		this.colors = colors;
		this.names = names;
		this.selectedRgb = selectedRgb;
		this.onPick = onPick;
	}

	@Override
	public int preferredWidth() {
		return colors.length * (D + GAP) - GAP + 4;
	}

	@Override
	public int preferredHeight() {
		return D + 4;
	}

	@Override
	public boolean interactive() {
		return true;
	}

	private Rect cell(int i) {
		return new Rect(b.x() + 2 + i * (D + GAP), b.y() + (b.h() - D) / 2, D, D);
	}

	private int indexAt(double mx, double my) {
		for (int i = 0; i < colors.length; i++) if (cell(i).inset(-2).contains(mx, my)) return i;
		return -1;
	}

	@Override
	public Widget hit(double mx, double my) {
		Widget w = super.hit(mx, my);
		int i = w != null ? indexAt(mx, my) : -1;
		tooltip = i >= 0 && names != null ? names[i] : null;
		return w;
	}

	@Override
	public boolean mouseDown(Ctx x, double mx, double my, int button) {
		int i = indexAt(mx, my);
		if (button != 0 || i < 0 || !enabled) return false;
		selectedRgb = colors[i];
		if (onPick != null) onPick.accept(colors[i]);
		x.capture(this);
		return true;
	}

	@Override
	public void render(Ctx x) {
		int hoverI = x.hover == this ? indexAt(x.mx(), x.my()) : -1;
		for (int i = 0; i < colors.length; i++) {
			Rect r = cell(i);
			boolean sel = (colors[i] & 0xFFFFFF) == (selectedRgb & 0xFFFFFF);
			if (sel) x.c.outline(r.x() - 3, r.y() - 3, r.w() + 6, r.h() + 6, (D + 6) / 2f, 1.5f, Palette.text1());
			else if (i == hoverI) x.c.outline(r.x() - 3, r.y() - 3, r.w() + 6, r.h() + 6, (D + 6) / 2f, 1, Palette.text3());
			x.c.round(r, D / 2f, 0xFF000000 | colors[i]);
		}
	}
}
