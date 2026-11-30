package dev.skyattribute.ui.widget;

import dev.skyattribute.ui.Icon;
import dev.skyattribute.ui.Palette;
import dev.skyattribute.ui.Rect;
import dev.skyattribute.ui.Typo;
import dev.skyattribute.ui.Ui;

import java.util.function.IntConsumer;

/** Kleiner Zähler: [−] Wert [+]. */
public class Stepper extends Widget {
	private final int min, max;
	public int value;
	private final IntConsumer onChange;
	private String text = "";
	private int textW;
	private int downSide; // -1 minus, 1 plus

	public Stepper(int min, int max, int value, IntConsumer onChange) {
		this.min = min;
		this.max = max;
		this.value = value;
		this.onChange = onChange;
	}

	@Override
	public int preferredWidth() {
		return 76;
	}

	@Override
	public int preferredHeight() {
		return Ui.CONTROL_H;
	}

	@Override
	protected void layout() {
		text = String.valueOf(value);
		textW = Typo.width(text, Typo.Role.BODY);
	}

	@Override
	public boolean interactive() {
		return true;
	}

	private Rect minus() {
		return b.left(b.h());
	}

	private Rect plus() {
		return b.rightPart(b.h());
	}

	@Override
	public boolean mouseDown(Ctx x, double mx, double my, int button) {
		if (!enabled || button != 0) return false;
		downSide = minus().contains(mx, my) ? -1 : plus().contains(mx, my) ? 1 : 0;
		if (downSide == 0) return false;
		x.capture(this);
		int nv = Math.max(min, Math.min(max, value + downSide));
		if (nv != value) {
			value = nv;
			layout();
			if (onChange != null) onChange.accept(nv);
		}
		return true;
	}

	@Override
	public void mouseUp(Ctx x, double mx, double my, int button) {
		downSide = 0;
	}

	@Override
	public void render(Ctx x) {
		x.c.pushAlpha(enabledAlpha());
		x.c.round(b, Ui.R_CONTROL, Palette.control());
		boolean hot = hovered(x);
		Rect m = minus(), p = plus();
		boolean hm = hot && (m.contains(x.mx(), x.my()) || forced == Forced.HOVER);
		boolean hp = hot && p.contains(x.mx(), x.my());
		if (hm) x.c.round(m.inset(2), Ui.R_CONTROL - 2, Palette.hover());
		if (hp) x.c.round(p.inset(2), Ui.R_CONTROL - 2, Palette.hover());
		x.c.vline(m.right(), b.y() + 4, b.h() - 8, Palette.line());
		x.c.vline(p.x(), b.y() + 4, b.h() - 8, Palette.line());
		x.c.icon(Icon.MINUS, m, value > min ? Palette.text1() : Palette.text3());
		x.c.icon(Icon.PLUS, p, value < max ? Palette.text1() : Palette.text3());
		x.c.text(text, b.x() + (b.w() - textW) / 2, b.y() + (b.h() - Typo.capHeight(Typo.Role.BODY)) / 2, Typo.Role.BODY, Palette.text1());
		x.c.popAlpha();
	}
}
