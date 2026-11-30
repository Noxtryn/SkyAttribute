package dev.skyattribute.ui.widget;

import dev.skyattribute.ui.Argb;
import dev.skyattribute.ui.Palette;
import dev.skyattribute.ui.Ui;

import java.util.function.Consumer;

/** Schalter (Pille mit Knopf, Feder). Die Lage ist die Größe des Schalters selbst. */
public class Toggle extends Pressable {
	public boolean on;
	private Consumer<Boolean> onChange;

	public Toggle(boolean on, Consumer<Boolean> onChange) {
		this.on = on;
		this.onChange = onChange;
	}

	@Override
	public int preferredWidth() {
		return Ui.SWITCH_W;
	}

	@Override
	public int preferredHeight() {
		return Ui.SWITCH_H;
	}

	@Override
	protected void click(Ctx x) {
		on = !on;
		if (onChange != null) onChange.accept(on);
	}

	@Override
	public void render(Ctx x) {
		float t = x.motion.spring(this, on ? 1f : 0f);
		float hot = hoverT(x);
		x.c.pushAlpha(enabledAlpha());
		int off = Argb.mix(Palette.control(), Palette.text3(), 0.35f + 0.15f * hot);
		int track = Argb.mix(off, Palette.accent(), t);
		x.c.round(b, b.h() / 2f, track);
		int k = b.h() - 4;
		float kx = b.x() + 2 + (b.w() - 4 - k) * t;
		x.c.round(kx, b.y() + 2.5f, k, k, k / 2f, 0x30000000);
		x.c.round(kx, b.y() + 2, k, k, k / 2f, Palette.knob());
		if (focused(x) && forced == Forced.FOCUSED) x.c.outline(b.x() - 2, b.y() - 2, b.w() + 4, b.h() + 4, b.h() / 2f + 2, 1, Palette.focusRing());
		x.c.popAlpha();
	}
}
