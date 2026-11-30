package dev.skyattribute.gui;

import dev.skyattribute.SkyAttribute;
import dev.skyattribute.gui.page.Page;
import dev.skyattribute.ui.Icon;
import dev.skyattribute.ui.Motion;
import dev.skyattribute.ui.Rect;
import dev.skyattribute.ui.Ui;
import dev.skyattribute.ui.widget.Ctx;
import dev.skyattribute.ui.widget.EmptyState;
import dev.skyattribute.ui.widget.ScrollArea;
import dev.skyattribute.ui.widget.Widget;
import dev.skyattribute.util.Guard;

/**
 * Hauptfenster: zeigt eine Seite in einem Scroll-Bereich, mit weichem Seitenwechsel (Einblenden und kurzes Gleiten).
 * Wirft eine Seite beim Zeichnen einen Fehler, wird nur diese Seite abgeschaltet und ein Leer-Zustand gezeigt.
 */
final class PageHost extends Widget {
	private final ScrollArea scroll = new ScrollArea(null);
	private Page page;
	private DashboardPage id;
	private final Object transitionKey = new Object();
	private EmptyState broken;

	void show(Ctx x, DashboardPage id, Page p, float scrollY) {
		this.id = id;
		this.page = p;
		scroll.setContent(p);
		scroll.resetScroll();
		x.motion.snap(transitionKey, Motion.off() ? 1f : 0f);
		layout();
		p.shown();
		scroll.scrollTo(scrollY);
		x.motion.snap(scroll, scroll.scrollTarget());
	}

	Page page() {
		return page;
	}

	ScrollArea scroll() {
		return scroll;
	}

	private String guardName() {
		return "page:" + id;
	}

	@Override
	protected void layout() {
		scroll.bounds(b);
		if (page == null) return;
		Rect inner = new Rect(b.x() + Ui.PAD, b.y() + Ui.S8, Math.max(0, b.w() - 2 * Ui.PAD), Math.max(0, b.h() - Ui.S8 - Ui.PAD));
		if (Guard.disabled(guardName())) {
			showBroken(inner);
			return;
		}
		try {
			page.bounds(inner);
			scroll.contentHeight(page.contentHeight() + Ui.S8 + Ui.PAD);
		} catch (Throwable t) {
			Guard.fail(guardName(), t);
			showBroken(inner);
		}
	}

	private void showBroken(Rect inner) {
		if (broken == null) {
			broken = new EmptyState(Icon.WARNING, "This page could not be shown",
					"An error was written to the log. The rest of SkyAttribute keeps working.", null);
		}
		broken.bounds(inner);
		scroll.setContent(broken);
		scroll.contentHeight(0);
	}

	@Override
	public void render(Ctx x) {
		if (page == null) return;
		if (page.takeLayoutRequest()) layout();
		float t = x.motion.spring(transitionKey, 1f);
		x.c.pushAlpha(t);
		x.c.pushTranslate(0, (1 - t) * 12);
		int[] mark = x.c.save();
		try {
			scroll.render(x);
		} catch (Throwable e) {
			x.c.restore(mark);
			Guard.fail(guardName(), e);
			SkyAttribute.LOG.debug("page {} switched off", id);
			layout();
		}
		x.c.popTranslate();
		x.c.popAlpha();
	}

	@Override
	public Widget hit(double mx, double my) {
		return scroll.hit(mx, my);
	}

	@Override
	public boolean mouseDown(Ctx x, double mx, double my, int button) {
		return scroll.mouseDown(x, mx, my, button);
	}

	@Override
	public boolean scroll(Ctx x, double mx, double my, double amount) {
		return scroll.scroll(x, mx, my, amount);
	}
}
