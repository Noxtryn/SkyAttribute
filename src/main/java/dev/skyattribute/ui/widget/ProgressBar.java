package dev.skyattribute.ui.widget;

import dev.skyattribute.ui.Argb;
import dev.skyattribute.ui.Motion;
import dev.skyattribute.ui.Palette;

import java.util.function.IntSupplier;

/** Fortschrittsbalken (Pille). Füllung gleitet (Feder); bei Effects "Full" ein leichter Glanz. */
public class ProgressBar extends Widget {
	public static final int H = 6;
	public float value;
	private final IntSupplier color;

	public ProgressBar(float value) {
		this(value, Palette::accent);
	}

	public ProgressBar(float value, IntSupplier color) {
		this.value = value;
		this.color = color;
	}

	@Override
	public int preferredHeight() {
		return H;
	}

	@Override
	public void render(Ctx x) {
		float v = x.motion.spring(this, Math.max(0, Math.min(1, value)));
		x.c.round(b, b.h() / 2f, Argb.mix(Palette.control(), Palette.text3(), 0.25f));
		float fw = b.w() * v;
		if (fw < 0.5f) return;
		int c = color.getAsInt() | 0xFF000000;
		x.c.round(b.x(), b.y(), Math.max(fw, b.h()), b.h(), b.h() / 2f, c);
		if (Motion.full() && fw > 12) {
			// Glanz: ein heller Streifen wandert durch die Füllung
			float t = (System.nanoTime() % 2_400_000_000L) / 2_400_000_000f;
			float band = 14;
			float bx = b.x() - band + (fw + band) * t;
			float x0 = Math.max(b.x() + 2, bx), x1 = Math.min(b.x() + fw - 2, bx + band);
			if (x1 > x0) x.c.rect(x0, b.y() + 1, x1 - x0, b.h() - 2, 0x30FFFFFF);
		}
	}
}
