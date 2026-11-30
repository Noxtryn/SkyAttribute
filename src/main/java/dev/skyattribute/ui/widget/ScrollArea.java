package dev.skyattribute.ui.widget;

import dev.skyattribute.ui.Argb;
import dev.skyattribute.ui.Palette;
import dev.skyattribute.ui.Rect;
import dev.skyattribute.ui.Ui;

/**
 * Scroll-Bereich mit weichem Scrollen (Feder auf den Versatz). Der Inhalt liegt in Inhalts-Koordinaten
 * (Oberkante = {@link #bounds}.y); gezeichnet werden nur Kinder im sichtbaren Ausschnitt.
 * Schmaler Balken rechts, der beim Scrollen und bei Hover erscheint; man kann ihn ziehen.
 */
public class ScrollArea extends Widget {
	private Widget content;
	private int contentH;
	private float target;
	private float offset;
	private boolean dragging;
	private double dragStartY;
	private float dragStartOffset;
	private float activity; // Sekunden seit dem letzten Scrollen

	public ScrollArea(Widget content) {
		this.content = content;
	}

	public void setContent(Widget content) {
		this.content = content;
	}

	public Widget content() {
		return content;
	}

	/** Gesamthöhe des Inhalts; nach dem Layout des Inhalts setzen. */
	public void contentHeight(int h) {
		contentH = h;
		target = clamp(target);
		offset = clamp(offset);
	}

	public void scrollTo(float y) {
		target = clamp(y);
	}

	/** Aktuelles Scroll-Ziel (zum Merken beim Verlassen einer Seite). */
	public float scrollTarget() {
		return target;
	}

	public void resetScroll() {
		target = offset = 0;
	}

	/** Steht das Ziel am Ende? (Chat: nach neuem Layout unten bleiben, wenn man unten war.) */
	public boolean atEnd() {
		return target >= maxOffset() - 1;
	}

	private float maxOffset() {
		return Math.max(0, contentH - b.h());
	}

	private float clamp(float v) {
		return Math.max(0, Math.min(maxOffset(), v));
	}

	@Override
	public boolean interactive() {
		return true;
	}

	@Override
	public void render(Ctx x) {
		offset = x.motion.spring(this, target);
		activity += x.motion.dt();
		x.c.pushClip(b);
		x.c.pushTranslate(0, -offset);
		Rect oldView = x.view;
		x.view = new Rect(b.x(), (int) Math.floor(b.y() + offset), b.w(), b.h() + 1);
		x.contentDy += offset;
		try {
			content.render(x);
		} finally {
			x.contentDy -= offset;
			x.view = oldView;
			x.c.popTranslate();
			x.c.popClip();
		}
		// Balken
		if (maxOffset() > 0) {
			boolean hot = x.hover == this && barRect(true).contains(x.mx(), x.my());
			float show = x.motion.fade(barKey, dragging || hot || activity < 0.9f || x.hover == this, 6f);
			if (show > 0.01f) {
				Rect bar = barRect(false);
				int col = Argb.fade(dragging || hot ? Palette.text2() : Palette.text3(), show * 0.8f);
				x.c.round(bar, bar.w() / 2f, col);
			}
		}
	}

	private final Object barKey = new Object();

	private Rect barRect(boolean wide) {
		int trackH = b.h() - 8;
		int thumbH = Math.max(18, Math.round(trackH * (b.h() / (float) Math.max(1, contentH))));
		int y = b.y() + 4 + Math.round((trackH - thumbH) * (offset / Math.max(1f, maxOffset())));
		int w = wide ? 10 : 3;
		return new Rect(b.right() - 2 - w, y, w, thumbH);
	}

	@Override
	public Widget hit(double mx, double my) {
		if (!visible || !b.contains(mx, my)) return null;
		if (maxOffset() > 0 && barRect(true).contains(mx, my)) return this;
		Widget h = content.hit(mx, my + offset);
		return h != null ? h : this;
	}

	@Override
	public boolean mouseDown(Ctx x, double mx, double my, int button) {
		if (button == 0 && maxOffset() > 0 && barRect(true).contains(mx, my)) {
			dragging = true;
			dragStartY = my;
			dragStartOffset = target;
			x.capture(this);
			return true;
		}
		x.captureDy += offset;
		if (content.mouseDown(x, mx, my + offset, button)) return true;
		x.captureDy -= offset;
		return false;
	}

	@Override
	public void mouseDrag(Ctx x, double mx, double my) {
		if (!dragging) return;
		int trackH = b.h() - 8;
		float thumbH = Math.max(18, trackH * (b.h() / (float) Math.max(1, contentH)));
		float per = maxOffset() / Math.max(1f, trackH - thumbH);
		target = offset = clamp((float) (dragStartOffset + (my - dragStartY) * per));
		x.motion.snap(this, offset);
		activity = 0;
	}

	@Override
	public void mouseUp(Ctx x, double mx, double my, int button) {
		dragging = false;
	}

	@Override
	public boolean scroll(Ctx x, double mx, double my, double amount) {
		if (content.scroll(x, mx, my + offset, amount)) return true;
		if (maxOffset() <= 0) return false;
		target = clamp(target - (float) amount * Ui.ROW_H * 2);
		activity = 0;
		return true;
	}

	/** Sorgt dafür, dass {@code r} (Inhalts-Koordinaten) sichtbar ist. */
	public void reveal(Rect r) {
		float top = r.y() - b.y();
		if (top < target) target = clamp(top - Ui.S8);
		else if (top + r.h() > target + b.h()) target = clamp(top + r.h() - b.h() + Ui.S8);
	}
}
