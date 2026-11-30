package dev.skyattribute.ui.widget;

import dev.skyattribute.ui.Icon;
import dev.skyattribute.ui.Palette;
import dev.skyattribute.ui.Rect;
import dev.skyattribute.ui.Typo;
import dev.skyattribute.ui.Ui;

/** Leer-Zustand: großes Symbol im Kreis, Titel, kurzer Text, optional ein Knopf. Mittig in seiner Fläche. */
public class EmptyState extends Panel {
	private final Icon icon;
	private final Label title;
	private final Label message;
	private final Button action;
	private int blockY;

	public EmptyState(Icon icon, String title, String message, Button action) {
		this.icon = icon;
		this.title = add(new Label(title, Typo.Role.HEADING).center());
		this.message = add(new Label(message, Typo.Role.MUTED).wrap().center());
		this.action = action != null ? add(action) : null;
	}

	@Override
	protected void layout() {
		int w = Math.min(b.w() - 2 * Ui.PAD, 260);
		int msgH = message.heightFor(w);
		int total = 48 + Ui.S16 + Typo.lineHeight(Typo.Role.HEADING) + Ui.S8 + msgH + (action != null ? Ui.S16 + Ui.CONTROL_H : 0);
		blockY = b.y() + Math.max(0, (b.h() - total) / 2);
		int x = b.x() + (b.w() - w) / 2;
		int y = blockY + 48 + Ui.S16;
		title.bounds(new Rect(x, y, w, Typo.lineHeight(Typo.Role.HEADING)));
		y += Typo.lineHeight(Typo.Role.HEADING) + Ui.S8;
		message.bounds(new Rect(x, y, w, msgH));
		y += msgH + Ui.S16;
		if (action != null) {
			int bw = action.preferredWidth();
			action.bounds(new Rect(b.x() + (b.w() - bw) / 2, y, bw, Ui.CONTROL_H));
		}
	}

	@Override
	public void render(Ctx x) {
		Rect circle = new Rect(b.x() + (b.w() - 48) / 2, blockY, 48, 48);
		x.c.round(circle, 24, Palette.accentSoft());
		x.c.icon(icon, circle.x() + (48 - 27) / 2f, circle.y() + (48 - 27) / 2f, 3, Palette.accentText());
		renderChildren(x);
	}
}
