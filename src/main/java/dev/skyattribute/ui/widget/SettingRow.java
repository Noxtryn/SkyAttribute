package dev.skyattribute.ui.widget;

import dev.skyattribute.ui.Palette;
import dev.skyattribute.ui.Rect;
import dev.skyattribute.ui.Typo;
import dev.skyattribute.ui.Ui;

/** Einstellungs-Zeile: Titel (und Nebentext) links, Bedienelement rechts. Trennlinie oben, außer bei der ersten. */
public class SettingRow extends Panel {
	private final String title;
	private final String hint;
	private final Widget control;
	private String shownTitle = "", shownHint = "";
	public boolean divider = true;

	public SettingRow(String title, String hint, Widget control) {
		this.title = title;
		this.hint = hint;
		this.control = control != null ? add(control) : null;
	}

	public static int height(String hint) {
		return hint != null ? 36 : 30;
	}

	public int height() {
		return height(hint);
	}

	@Override
	protected void layout() {
		int cw = 0;
		if (control != null) {
			cw = Math.min(control.preferredWidth(), b.w() / 2);
			int ch = control.preferredHeight();
			control.bounds(new Rect(b.right() - cw, b.y() + (b.h() - ch) / 2, cw, ch));
		}
		int avail = b.w() - cw - Ui.S16;
		shownTitle = Typo.fit(title, avail, Typo.Role.BODY);
		shownHint = hint == null ? "" : Typo.fit(hint, avail, Typo.Role.MUTED);
	}

	@Override
	public void render(Ctx x) {
		if (divider) x.c.hline(b.x(), b.y(), b.w(), Palette.line());
		if (hint == null) {
			x.c.text(shownTitle, b.x(), b.y() + (b.h() - Typo.capHeight(Typo.Role.BODY)) / 2, Typo.Role.BODY, Palette.text1());
		} else {
			int top = b.y() + (b.h() - 7 - 4 - 7) / 2;
			x.c.text(shownTitle, b.x(), top, Typo.Role.BODY, Palette.text1());
			x.c.text(shownHint, b.x(), top + 11, Typo.Role.MUTED, Palette.text2());
		}
		renderChildren(x);
	}
}
