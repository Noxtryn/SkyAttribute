package dev.skyattribute.ui.overlay;

import dev.skyattribute.ui.Palette;
import dev.skyattribute.ui.Rect;
import dev.skyattribute.ui.Typo;
import dev.skyattribute.ui.Ui;
import dev.skyattribute.ui.widget.Button;
import dev.skyattribute.ui.widget.Ctx;
import dev.skyattribute.ui.widget.Label;

/** Bestätigungs-Dialog (modal): Titel, Text, "Cancel" und Bestätigen (gefüllt oder rot). Esc = Abbrechen, Enter = Bestätigen. */
public class DialogOverlay extends Overlay {
	private static final int W = 300;
	private final Label title;
	private final Label message;
	private final Button cancel;
	private final Button confirm;
	private final Runnable onConfirm;
	private boolean preview;
	private Ctx ctx;

	public DialogOverlay(String title, String message, String confirmLabel, boolean danger, Runnable onConfirm) {
		this.onConfirm = onConfirm;
		this.title = add(new Label(title, Typo.Role.HEADING));
		this.message = add(new Label(message, Typo.Role.MUTED).wrap());
		this.cancel = add(new Button("Cancel", Button.Style.PLAIN));
		this.confirm = add(new Button(confirmLabel, danger ? Button.Style.DANGER : Button.Style.FILLED));
		cancel.onClick(() -> ctx.overlays.close(this));
		confirm.onClick(this::doConfirm);
	}

	/** Für die Galerie: fest an {@code r.x/r.y}. */
	public static DialogOverlay preview(Rect r, String title, String message, String confirmLabel, boolean danger) {
		DialogOverlay d = new DialogOverlay(title, message, confirmLabel, danger, null);
		d.preview = true;
		d.layoutAt(r.x(), r.y(), Math.min(W, r.w()));
		return d;
	}

	private void doConfirm() {
		if (ctx != null && !preview) ctx.overlays.close(this);
		if (onConfirm != null) onConfirm.run();
	}

	@Override
	public boolean modal() {
		return !preview;
	}

	@Override
	public boolean confirmKey(Ctx x) {
		ctx = x;
		doConfirm();
		return true;
	}

	public int heightFor(int w) {
		return Ui.PAD + Typo.lineHeight(Typo.Role.HEADING) + Ui.S8 + message.heightFor(w - 2 * Ui.PAD) + Ui.S16 + Ui.CONTROL_H + Ui.PAD;
	}

	@Override
	public void place(Rect screen, Rect dash) {
		if (preview) return;
		int w = Math.min(W, dash.w() - 2 * Ui.PAD);
		int h = heightFor(w);
		layoutAt(dash.x() + (dash.w() - w) / 2, dash.y() + (dash.h() - h) / 2, w);
	}

	private void layoutAt(int x, int y, int w) {
		int h = heightFor(w);
		b = new Rect(x, y, w, h);
		int iw = w - 2 * Ui.PAD;
		int cy = y + Ui.PAD;
		title.bounds(new Rect(x + Ui.PAD, cy, iw, Typo.lineHeight(Typo.Role.HEADING)));
		cy += Typo.lineHeight(Typo.Role.HEADING) + Ui.S8;
		int mh = message.heightFor(iw);
		message.bounds(new Rect(x + Ui.PAD, cy, iw, mh));
		int by = b.bottom() - Ui.PAD - Ui.CONTROL_H;
		int cw = Math.max(70, confirm.preferredWidth()), kw = Math.max(70, cancel.preferredWidth());
		confirm.bounds(new Rect(b.right() - Ui.PAD - cw, by, cw, Ui.CONTROL_H));
		cancel.bounds(new Rect(confirm.bounds().x() - Ui.S8 - kw, by, kw, Ui.CONTROL_H));
	}

	@Override
	public boolean mouseDown(Ctx x, double mx, double my, int button) {
		ctx = x;
		return super.mouseDown(x, mx, my, button);
	}

	@Override
	public void render(Ctx x) {
		ctx = x;
		float t = preview ? 1f : openT(x);
		x.c.pushAlpha(t);
		if (!preview) x.c.pushTranslate(0, (1 - t) * 8);
		x.c.shadow(b.x(), b.y(), b.w(), b.h(), Ui.R_CARD, 16, 6, Math.max(Palette.theme().shadow(), 0x40000000));
		x.c.round(b, Ui.R_CARD, Palette.raised());
		x.c.outline(b, Ui.R_CARD, x.c.hair(), Palette.line());
		renderChildren(x);
		if (!preview) x.c.popTranslate();
		x.c.popAlpha();
	}
}
