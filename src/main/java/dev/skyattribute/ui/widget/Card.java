package dev.skyattribute.ui.widget;

import dev.skyattribute.ui.Palette;
import dev.skyattribute.ui.Rect;
import dev.skyattribute.ui.Typo;
import dev.skyattribute.ui.Ui;

/**
 * Karte mit Kopf (Titel, optional Abzeichen rechts). Fläche, Schatten und Rundung sind ein Aufruf im selben Batch.
 * Kinder legt der Besitzer in {@link #body()} an.
 */
public class Card extends Panel {
	private final String title;
	private Badge badge;
	private String shownTitle = "";

	public Card(String title) {
		this.title = title;
	}

	public String title() {
		return title;
	}

	public Card badge(Badge b) {
		badge = b;
		return this;
	}

	/** Innenfläche unter dem Kopf. */
	public Rect body() {
		int top = title == null ? Ui.PAD : Ui.CARD_HEAD_H + Ui.S4;
		return new Rect(b.x() + Ui.PAD, b.y() + top, Math.max(0, b.w() - 2 * Ui.PAD), Math.max(0, b.h() - top - Ui.PAD));
	}

	/** Höhe der Karte für eine Innenhöhe. */
	public int heightFor(int bodyH) {
		return (title == null ? Ui.PAD : Ui.CARD_HEAD_H + Ui.S4) + bodyH + Ui.PAD;
	}

	@Override
	protected void layout() {
		int badgeW = badge != null ? badge.preferredWidth() + Ui.S8 : 0;
		shownTitle = title == null ? "" : Typo.fit(title, b.w() - 2 * Ui.PAD - badgeW, Typo.Role.HEADING);
		if (badge != null) {
			int bw = badge.preferredWidth();
			badge.bounds(new Rect(b.right() - Ui.PAD - bw, b.y() + Ui.S12 + 1, bw, Badge.H));
		}
	}

	@Override
	public void render(Ctx x) {
		x.c.card(b, Palette.surface());
		if (title != null) x.c.text(shownTitle, b.x() + Ui.PAD, b.y() + Ui.S12 + 3, Typo.Role.HEADING, Palette.text1());
		if (badge != null) badge.render(x);
		renderChildren(x);
	}
}
