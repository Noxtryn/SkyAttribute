package dev.skyattribute.ui.widget;

import dev.skyattribute.ui.Argb;
import dev.skyattribute.ui.Palette;
import dev.skyattribute.ui.Ui;
import net.minecraft.client.input.KeyEvent;
import com.mojang.blaze3d.platform.InputConstants;

import java.util.function.DoubleConsumer;

/** Slider für stufenlose Werte; ziehen, klicken oder (mit Fokus) Pfeiltasten. */
public class Slider extends Widget {
	private final double min, max, step;
	public double value;
	private final DoubleConsumer onChange;

	public Slider(double min, double max, double step, double value, DoubleConsumer onChange) {
		this.min = min;
		this.max = max;
		this.step = step;
		this.value = value;
		this.onChange = onChange;
	}

	@Override
	public int preferredHeight() {
		return Ui.CONTROL_H;
	}

	@Override
	public boolean interactive() {
		return true;
	}

	@Override
	public boolean focusable() {
		return true;
	}

	private void set(double v) {
		double s = step > 0 ? Math.round((v - min) / step) * step + min : v;
		s = Math.max(min, Math.min(max, s));
		if (s != value) {
			value = s;
			if (onChange != null) onChange.accept(s);
		}
	}

	private void setFromMouse(double mx) {
		double t = (mx - b.x() - 6) / Math.max(1, b.w() - 12);
		set(min + Math.max(0, Math.min(1, t)) * (max - min));
	}

	@Override
	public boolean mouseDown(Ctx x, double mx, double my, int button) {
		if (!enabled || button != 0) return false;
		x.capture(this);
		x.focus(this);
		setFromMouse(mx);
		return true;
	}

	@Override
	public void mouseDrag(Ctx x, double mx, double my) {
		setFromMouse(mx);
	}

	@Override
	public boolean key(Ctx x, KeyEvent e) {
		double st = step > 0 ? step : (max - min) / 20;
		if (e.key() == InputConstants.KEY_LEFT || e.key() == InputConstants.KEY_DOWN) {
			set(value - st);
			return true;
		}
		if (e.key() == InputConstants.KEY_RIGHT || e.key() == InputConstants.KEY_UP) {
			set(value + st);
			return true;
		}
		return false;
	}

	@Override
	public void render(Ctx x) {
		float t = (float) ((value - min) / Math.max(1e-9, max - min));
		float shownT = x.motion.spring(this, t);
		float hot = hoverT(x);
		x.c.pushAlpha(enabledAlpha());
		float cy = b.y() + b.h() / 2f;
		float x0 = b.x() + 6, w = b.w() - 12;
		x.c.round(x0, cy - 2, w, 4, 2, Argb.mix(Palette.control(), Palette.text3(), 0.4f));
		float fx = x0 + w * shownT;
		if (fx - x0 >= 1) x.c.round(x0, cy - 2, fx - x0, 4, 2, Palette.accent());
		float k = 12 + hot;
		if (focused(x)) x.c.round(fx - k / 2 - 3, cy - k / 2 - 3, k + 6, k + 6, k / 2 + 3, Argb.fade(Palette.accent(), 0.25f));
		x.c.round(fx - k / 2, cy - k / 2 + 1, k, k, k / 2, 0x40000000);
		x.c.round(fx - k / 2, cy - k / 2, k, k, k / 2, Palette.knob());
		x.c.popAlpha();
	}
}
