package dev.skyattribute.ui.overlay;

import dev.skyattribute.ui.Icon;
import dev.skyattribute.ui.Palette;
import dev.skyattribute.ui.Rect;
import dev.skyattribute.ui.Typo;
import dev.skyattribute.ui.Ui;
import dev.skyattribute.ui.widget.Ctx;
import dev.skyattribute.ui.widget.Widget;

import java.util.List;

/** Aufklapp-Menü unter (oder über) einem Anker: Einträge mit Häkchen/Symbol, Trennlinien. */
public class MenuOverlay extends Overlay {
	private static final int ITEM_H = 20, SEP_H = 9, PAD = 4;

	/** Ein Eintrag; {@code label == null} = Trennlinie. */
	public record Item(String label, Icon icon, boolean checked, boolean accent, Runnable action) {
		public static Item of(String label, Icon icon, boolean checked, Runnable action) {
			return new Item(label, icon, checked, false, action);
		}

		/** Eintrag in Akzentfarbe (z. B. "New profile"). */
		public static Item action(String label, Icon icon, Runnable action) {
			return new Item(label, icon, false, true, action);
		}

		public static Item separator() {
			return new Item(null, null, false, false, null);
		}
	}

	private final Rect anchor;
	private final List<Item> items;
	private final String[] shown;
	private int pressedIndex = -1;
	/** Lange Menüs: Höhe auf das Fenster begrenzt, Inhalt scrollt (Mausrad). */
	private int contentH, scroll;
	private boolean preview;
	private int previewHover = -1;

	public MenuOverlay(Rect anchor, List<Item> items, Runnable onClose) {
		this.anchor = anchor;
		this.items = items;
		this.shown = new String[items.size()];
		this.onClose = onClose;
	}

	/** Für die Galerie: fest an {@code r}, ohne Einblenden, Eintrag {@code hover} hervorgehoben. */
	public static MenuOverlay preview(Rect r, List<Item> items, int hover) {
		MenuOverlay m = new MenuOverlay(r, items, null);
		m.preview = true;
		m.previewHover = hover;
		m.b = new Rect(r.x(), r.y(), Math.max(r.w(), m.naturalWidth()), m.naturalHeight());
		m.layoutItems();
		return m;
	}

	private int naturalWidth() {
		int w = 0;
		for (Item i : items) if (i.label != null) w = Math.max(w, Typo.width(i.label, Typo.Role.BODY));
		return w + 2 * Ui.S8 + Ui.ICON + Ui.S8 + 8;
	}

	private int naturalHeight() {
		int h = 2 * PAD;
		for (Item i : items) h += i.label == null ? SEP_H : ITEM_H;
		return h;
	}

	@Override
	public void place(Rect screen, Rect dash) {
		if (preview) return;
		int w = Math.max(anchor.w(), naturalWidth());
		contentH = naturalHeight();
		int h = Math.min(contentH, Math.max(ITEM_H * 3, screen.h() - 16));
		int x = anchor.x();
		if (x + w > screen.right() - 4) x = anchor.right() - w;
		x = Math.max(screen.x() + 4, x);
		int y = anchor.bottom() + 4;
		if (y + h > screen.bottom() - 4) y = Math.max(screen.y() + 4, Math.min(anchor.y() - 4 - h, screen.bottom() - 4 - h));
		scroll = 0;
		b = new Rect(x, y, w, h);
		layoutItems();
	}

	private void layoutItems() {
		int avail = b.w() - 2 * Ui.S8 - Ui.ICON - Ui.S8;
		for (int i = 0; i < items.size(); i++) {
			Item it = items.get(i);
			shown[i] = it.label == null ? null : Typo.fit(it.label, avail, Typo.Role.BODY);
		}
	}

	@Override
	public boolean scroll(Ctx x, double mx, double my, double amount) {
		int max = Math.max(0, contentH - b.h());
		scroll = Math.max(0, Math.min(max, scroll - (int) Math.round(amount * ITEM_H)));
		return true;
	}

	private int indexAt(double my) {
		my += scroll;
		int y = b.y() + PAD;
		for (int i = 0; i < items.size(); i++) {
			int h = items.get(i).label == null ? SEP_H : ITEM_H;
			if (my >= y && my < y + h) return items.get(i).label == null ? -1 : i;
			y += h;
		}
		return -1;
	}

	@Override
	public boolean interactive() {
		return true;
	}

	@Override
	public Widget hit(double mx, double my) {
		return b.contains(mx, my) ? this : null;
	}

	@Override
	public boolean mouseDown(Ctx x, double mx, double my, int button) {
		pressedIndex = indexAt(my);
		x.capture(this);
		return true;
	}

	@Override
	public void mouseUp(Ctx x, double mx, double my, int button) {
		int i = indexAt(my);
		if (i >= 0 && i == pressedIndex && b.contains(mx, my)) {
			Item it = items.get(i);
			x.overlays.close(this);
			if (it.action != null) it.action.run();
		}
		pressedIndex = -1;
	}

	@Override
	public void render(Ctx x) {
		float t = preview ? 1f : openT(x);
		x.c.pushAlpha(t);
		float dy = (1 - t) * -4;
		if (!preview) x.c.pushTranslate(0, dy);
		x.c.shadow(b.x(), b.y(), b.w(), b.h(), Ui.R_CONTROL + 2, 10, 4, Math.max(Palette.theme().shadow(), 0x30000000));
		x.c.round(b, Ui.R_CONTROL + 2, Palette.raised());
		x.c.outline(b, Ui.R_CONTROL + 2, x.c.hair(), Palette.line());
		int hoverI = preview ? previewHover : (x.hover == this ? indexAt(x.mouseY) : -1);
		boolean clipped = contentH > b.h();
		if (clipped) {
			x.c.pushClip(b);
			x.c.pushTranslate(0, -scroll);
		}
		int y = b.y() + PAD;
		for (int i = 0; i < items.size(); i++) {
			Item it = items.get(i);
			if (it.label == null) {
				x.c.hline(b.x() + Ui.S8, y + SEP_H / 2f, b.w() - 2 * Ui.S8, Palette.line());
				y += SEP_H;
				continue;
			}
			Rect row = new Rect(b.x() + PAD, y, b.w() - 2 * PAD, ITEM_H);
			boolean hot = i == hoverI;
			if (hot) x.c.round(row, Ui.R_SMALL, Palette.accent());
			int fg = hot ? Palette.onAccent() : (it.accent ? Palette.accentText() : Palette.text1());
			int ix = row.x() + Ui.S4;
			Icon ic = it.checked ? Icon.CHECK : it.icon;
			if (ic != null) x.c.icon(ic, ix, row.y() + (ITEM_H - Ui.ICON) / 2f, 1, hot ? fg : (it.checked ? Palette.accentText() : fg));
			x.c.text(shown[i], ix + Ui.ICON + Ui.S8, row.y() + (ITEM_H - Typo.capHeight(Typo.Role.BODY)) / 2, Typo.Role.BODY, fg);
			y += ITEM_H;
		}
		if (clipped) {
			x.c.popTranslate();
			x.c.popClip();
			// Hinweis, dass es weitergeht
			int max = contentH - b.h();
			if (scroll < max) x.c.icon(dev.skyattribute.ui.Icon.CHEVRON_DOWN, b.right() - 14, b.bottom() - 11, 1, Palette.text3());
		}
		if (!preview) x.c.popTranslate();
		x.c.popAlpha();
	}
}
