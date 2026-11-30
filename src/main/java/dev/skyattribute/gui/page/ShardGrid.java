package dev.skyattribute.gui.page;

import dev.skyattribute.config.Favorites;
import dev.skyattribute.data.Shard;
import dev.skyattribute.ui.Argb;
import dev.skyattribute.ui.Icon;
import dev.skyattribute.ui.Palette;
import dev.skyattribute.ui.Rect;
import dev.skyattribute.ui.Typo;
import dev.skyattribute.ui.Ui;
import dev.skyattribute.ui.widget.Ctx;
import dev.skyattribute.ui.widget.ShardIcon;
import dev.skyattribute.ui.widget.Widget;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * Raster aus Shard-Karten oder dichte Liste. Zeichnet nur sichtbare Einträge (je Frame höchstens eine Bildschirmhöhe),
 * Texte werden nur im Layout gekürzt. Reihenfolge: erst alle Flächen, dann alle Köpfe, dann alle Texte (wenige Elemente).
 */
final class ShardGrid extends Widget {
	static final int CARD_MIN_W = 150, CARD_H = 52, ROW_H = 24;
	private List<Shard> items = List.of();
	private boolean list;
	private final Consumer<Shard> onOpen;
	private int cols = 1, cellW, cellH;
	private final List<String[]> texts = new ArrayList<>(); // je Eintrag: Name, Attribut, ID
	private int pressed = -1;

	ShardGrid(Consumer<Shard> onOpen) {
		this.onOpen = onOpen;
	}

	void set(List<Shard> items, boolean list) {
		this.items = items;
		this.list = list;
		layout();
	}

	/** Höhe für eine Breite (vor dem Setzen der Lage). */
	int heightFor(int w) {
		if (list) return items.size() * ROW_H;
		int c = Math.max(1, (w + Ui.GAP) / (CARD_MIN_W + Ui.GAP));
		int rows = (items.size() + c - 1) / c;
		return rows == 0 ? 0 : rows * CARD_H + (rows - 1) * Ui.GAP;
	}

	@Override
	protected void layout() {
		if (list) {
			cols = 1;
			cellW = b.w();
			cellH = ROW_H;
		} else {
			cols = Math.max(1, (b.w() + Ui.GAP) / (CARD_MIN_W + Ui.GAP));
			cellW = (b.w() - (cols - 1) * Ui.GAP) / cols;
			cellH = CARD_H;
		}
		texts.clear();
		int nameW = list ? Math.max(40, (cellW - 16 - 8 - 40 - 90) / 2) : cellW - 44 - 40;
		int attrW = list ? Math.max(40, cellW - 16 - 8 - 40 - 90 - nameW - Ui.S8) : cellW - 44 - Ui.S8;
		for (Shard s : items) {
			texts.add(new String[] {Typo.fit(s.name(), nameW, list ? Typo.Role.BODY : Typo.Role.HEADING),
					Typo.fit(s.attributeName(), attrW, Typo.Role.MUTED), s.id()});
		}
	}

	private Rect cell(int i) {
		int r = i / cols, c = i % cols;
		int gap = list ? 0 : Ui.GAP;
		return new Rect(b.x() + c * (cellW + gap), b.y() + r * (cellH + gap), cellW, cellH);
	}

	private int indexAt(double mx, double my) {
		int gap = list ? 0 : Ui.GAP;
		int r = (int) Math.floor((my - b.y()) / (cellH + gap));
		int c = (int) Math.floor((mx - b.x()) / (cellW + gap));
		if (r < 0 || c < 0 || c >= cols) return -1;
		int i = r * cols + c;
		if (i >= items.size() || !cell(i).contains(mx, my)) return -1;
		return i;
	}

	@Override
	public boolean interactive() {
		return true;
	}

	@Override
	public Widget hit(double mx, double my) {
		Widget w = super.hit(mx, my);
		if (w == null) return null;
		int i = indexAt(mx, my);
		tooltip = null;
		return i >= 0 ? this : null;
	}

	@Override
	public boolean mouseDown(Ctx x, double mx, double my, int button) {
		if (button != 0) return false;
		pressed = indexAt(mx, my);
		if (pressed < 0) return false;
		x.capture(this);
		return true;
	}

	@Override
	public void mouseUp(Ctx x, double mx, double my, int button) {
		int i = indexAt(mx, my);
		if (i >= 0 && i == pressed) onOpen.accept(items.get(i));
		pressed = -1;
	}

	@Override
	public void render(Ctx x) {
		if (items.isEmpty()) return;
		Rect view = x.view != null ? x.view : b;
		int gap = list ? 0 : Ui.GAP;
		int firstRow = Math.max(0, (view.y() - b.y()) / (cellH + gap));
		int lastRow = Math.max(0, (view.bottom() - b.y()) / (cellH + gap));
		int first = firstRow * cols, last = Math.min(items.size() - 1, (lastRow + 1) * cols - 1);
		if (first > last) return;
		int hover = x.hover == this ? indexAt(x.mx(), x.my()) : -1;

		// 1) Flächen
		for (int i = first; i <= last; i++) {
			Rect r = cell(i);
			Shard s = items.get(i);
			int rc = ShardIcon.rarityColor(s);
			if (list) {
				if (i == hover) x.c.round(r, Ui.R_CONTROL, Argb.fade(Palette.hover(), 1.5f));
				else if (i % 2 == 1) x.c.rect(r, Argb.fade(Palette.hover(), 0.5f));
			} else {
				x.c.card(r, i == hover ? Argb.mix(Palette.surface(), Palette.text1(), 0.06f) : Palette.surface());
				x.c.round(r.x(), r.y() + 10, 3, r.h() - 20, 1.5f, rc);
				Rect idr = idRect(r, s);
				x.c.round(idr, idr.h() / 2f, Argb.fade(rc, 0.18f));
			}
			if (Favorites.contains(s.id())) {
				x.c.icon(Icon.STAR, list ? r.right() - 12 : r.right() - 12, list ? r.y() + (r.h() - 9) / 2f : r.bottom() - 15, 1, Palette.Rarity.LEGENDARY.color());
			}
		}
		// 2) Köpfe
		for (int i = first; i <= last; i++) {
			Rect r = cell(i);
			if (list) ShardIcon.draw(x, items.get(i), new Rect(r.x() + 4, r.y() + 4, 16, 16));
			else ShardIcon.draw(x, items.get(i), new Rect(r.x() + 12, r.y() + (r.h() - 24) / 2, 24, 24));
		}
		// 3) Texte
		for (int i = first; i <= last; i++) {
			Rect r = cell(i);
			Shard s = items.get(i);
			String[] t = texts.get(i);
			int rc = ShardIcon.rarityColor(s);
			if (list) {
				int ty = r.y() + (r.h() - 7) / 2;
				x.c.text(t[2], r.x() + 26, ty, Typo.Role.MUTED, rc);
				int nx = r.x() + 26 + 40;
				x.c.text(t[0], nx, ty, Typo.Role.BODY, Palette.text1());
				x.c.text(t[1], nx + Typo.width(t[0], Typo.Role.BODY) + Ui.S8, ty, Typo.Role.MUTED, Palette.text2());
				String right = s.category().label() + " · " + s.rarity().label();
				x.c.text(right, r.right() - 22 - Typo.width(right, Typo.Role.MUTED), ty, Typo.Role.MUTED, Palette.text3());
			} else {
				x.c.text(t[0], r.x() + 44, r.y() + 13, Typo.Role.HEADING, Palette.text1());
				x.c.text(t[1], r.x() + 44, r.y() + 30, Typo.Role.MUTED, Palette.text2());
				Rect idr = idRect(r, s);
				x.c.text(t[2], idr.x() + 5, idr.y() + 3, Typo.Role.BODY, Palette.theme().dark() ? rc : Argb.shade(rc, -0.3f));
			}
		}
	}

	private static Rect idRect(Rect card, Shard s) {
		int w = Typo.width(s.id(), Typo.Role.BODY) + 10;
		return new Rect(card.right() - 10 - w, card.y() + 9, w, 13);
	}
}
