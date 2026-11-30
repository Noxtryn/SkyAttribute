package dev.skyattribute.ui.overlay;

import dev.skyattribute.ui.Palette;
import dev.skyattribute.ui.Rect;
import dev.skyattribute.ui.Typo;
import dev.skyattribute.ui.Ui;
import dev.skyattribute.ui.widget.Button;
import dev.skyattribute.ui.widget.Ctx;
import dev.skyattribute.ui.widget.Label;
import dev.skyattribute.ui.widget.TextField;

import java.util.function.Consumer;

/** Kleiner modaler Dialog mit einem Textfeld (z. B. eine Zahl). Enter = OK, Esc = Abbrechen. */
public class InputDialog extends Overlay {
	private static final int W = 260;
	private final Label title;
	private final Label hint;
	private final TextField field;
	private final Button cancel = new Button("Cancel", Button.Style.PLAIN);
	private final Button ok = new Button("Save", Button.Style.FILLED);
	private final Consumer<String> onOk;
	private Ctx ctx;
	private boolean focused;

	public InputDialog(String title, String hint, String value, Consumer<String> onOk) {
		this.onOk = onOk;
		this.title = add(new Label(title, Typo.Role.HEADING));
		this.hint = add(new Label(hint, Typo.Role.MUTED).wrap());
		this.field = add(new TextField(""));
		field.value(value == null ? "" : value);
		field.onSubmit(v -> submit());
		add(cancel);
		add(ok);
		cancel.onClick(() -> {
			ctx.focus(null);
			ctx.overlays.close(this);
		});
		ok.onClick(this::submit);
	}

	/** Längere Eingaben erlauben (z. B. Plan-Code). */
	public InputDialog maxLength(int n) {
		field.maxLength(n);
		return this;
	}

	public InputDialog okLabel(String l) {
		ok.label(l);
		return this;
	}

	private void submit() {
		if (ctx != null) {
			ctx.focus(null);
			ctx.overlays.close(this);
		}
		onOk.accept(field.value().trim());
	}

	@Override
	public boolean modal() {
		return true;
	}

	@Override
	public boolean confirmKey(Ctx x) {
		ctx = x;
		submit();
		return true;
	}

	@Override
	public boolean key(Ctx x, net.minecraft.client.input.KeyEvent e) {
		return field.key(x, e);
	}

	@Override
	public void place(Rect screen, Rect dash) {
		int w = Math.min(W, dash.w() - 2 * Ui.PAD);
		int iw = w - 2 * Ui.PAD;
		int hh = hint.heightFor(iw);
		int h = Ui.PAD + Typo.lineHeight(Typo.Role.HEADING) + Ui.S8 + hh + Ui.S12 + Ui.CONTROL_H + Ui.S16 + Ui.CONTROL_H + Ui.PAD;
		b = new Rect(dash.x() + (dash.w() - w) / 2, dash.y() + (dash.h() - h) / 2, w, h);
		int y = b.y() + Ui.PAD;
		title.bounds(new Rect(b.x() + Ui.PAD, y, iw, Typo.lineHeight(Typo.Role.HEADING)));
		y += Typo.lineHeight(Typo.Role.HEADING) + Ui.S8;
		hint.bounds(new Rect(b.x() + Ui.PAD, y, iw, hh));
		y += hh + Ui.S12;
		field.bounds(new Rect(b.x() + Ui.PAD, y, iw, Ui.CONTROL_H));
		int by = b.bottom() - Ui.PAD - Ui.CONTROL_H;
		ok.bounds(new Rect(b.right() - Ui.PAD - 70, by, 70, Ui.CONTROL_H));
		cancel.bounds(new Rect(ok.bounds().x() - Ui.S8 - 70, by, 70, Ui.CONTROL_H));
	}

	@Override
	public boolean mouseDown(Ctx x, double mx, double my, int button) {
		ctx = x;
		return super.mouseDown(x, mx, my, button);
	}

	@Override
	public void render(Ctx x) {
		ctx = x;
		if (!focused) {
			focused = true;
			x.focus(field); // gleich lostippen
		}
		float t = openT(x);
		x.c.pushAlpha(t);
		x.c.shadow(b.x(), b.y(), b.w(), b.h(), Ui.R_CARD, 16, 6, Math.max(Palette.theme().shadow(), 0x40000000));
		x.c.round(b, Ui.R_CARD, Palette.raised());
		x.c.outline(b, Ui.R_CARD, x.c.hair(), Palette.line());
		renderChildren(x);
		x.c.popAlpha();
	}
}
