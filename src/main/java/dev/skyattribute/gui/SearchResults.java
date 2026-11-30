package dev.skyattribute.gui;

import dev.skyattribute.data.Shard;
import dev.skyattribute.ui.Palette;
import dev.skyattribute.ui.Rect;
import dev.skyattribute.ui.Typo;
import dev.skyattribute.ui.Ui;
import dev.skyattribute.ui.overlay.Overlay;
import dev.skyattribute.ui.widget.Ctx;
import dev.skyattribute.ui.widget.ShardIcon;
import dev.skyattribute.ui.widget.Widget;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/** Treffer der Kopfzeilen-Suche unter dem Suchfeld: Icon, Name, ID, Attribut. Enter öffnet den ersten. */
final class SearchResults extends Overlay {
	private static final int ROW = 22, MAX = 8, W = 280;
	private final Rect anchor;
	private final Consumer<String> openShard;
	private final List<Shard> hits = new ArrayList<>();
	private final List<String[]> texts = new ArrayList<>(); // Name, ID, Attribut (gekürzt)
	private int total;
	private int pressed = -1;
	private Rect screen = Rect.ZERO;

	SearchResults(Rect anchor, Consumer<String> openShard) {
		this.anchor = anchor;
		this.openShard = openShard;
	}

	/** Neue Treffer (nur bei Texteingabe, nicht pro Frame). */
	void set(List<Shard> all, String query) {
		hits.clear();
		texts.clear();
		total = all.size();
		for (int i = 0; i < Math.min(MAX, all.size()); i++) hits.add(all.get(i));
		layoutRows();
	}

	private int height() {
		int rows = Math.max(1, hits.size());
		return 8 + rows * ROW + (total > hits.size() ? 16 : 0);
	}

	@Override
	public void place(Rect screen, Rect dash) {
		this.screen = screen;
		layoutRows();
	}

	private void layoutRows() {
		int w = Math.max(anchor.w(), W);
		int x = Math.max(screen.x() + 4, anchor.right() - w);
		b = new Rect(x, anchor.bottom() + 4, w, height());
		texts.clear();
		int nameW = w - 16 - 16 - 8 - 40;
		for (Shard s : hits) {
			String name = Typo.fit(s.name(), nameW / 2 + 20, Typo.Role.BODY);
			String attr = Typo.fit(s.attributeName(), nameW - Typo.width(name, Typo.Role.BODY) - 8, Typo.Role.MUTED);
			texts.add(new String[] {name, s.id(), attr});
		}
	}

	@Override
	public boolean confirmKey(Ctx x) {
		if (hits.isEmpty()) return true;
		x.overlays.close(this);
		openShard.accept(hits.get(0).id());
		return true;
	}

	@Override
	public boolean interactive() {
		return true;
	}

	@Override
	public Widget hit(double mx, double my) {
		return b.contains(mx, my) ? this : null;
	}

	private int indexAt(double my) {
		int i = (int) Math.floor((my - b.y() - 4) / ROW);
		return i >= 0 && i < hits.size() ? i : -1;
	}

	@Override
	public boolean mouseDown(Ctx x, double mx, double my, int button) {
		pressed = indexAt(my);
		x.capture(this);
		return true;
	}

	@Override
	public void mouseUp(Ctx x, double mx, double my, int button) {
		int i = indexAt(my);
		if (i >= 0 && i == pressed) {
			x.overlays.close(this);
			openShard.accept(hits.get(i).id());
		}
		pressed = -1;
	}

	@Override
	public void render(Ctx x) {
		float t = openT(x);
		x.c.pushAlpha(t);
		x.c.shadow(b.x(), b.y(), b.w(), b.h(), Ui.R_CONTROL + 2, 10, 4, Math.max(Palette.theme().shadow(), 0x30000000));
		x.c.round(b, Ui.R_CONTROL + 2, Palette.raised());
		x.c.outline(b, Ui.R_CONTROL + 2, x.c.hair(), Palette.line());
		if (hits.isEmpty()) {
			x.c.text("No shard matches", b.x() + Ui.S12, b.y() + 4 + (ROW - 7) / 2, Typo.Role.MUTED, Palette.text2());
		}
		int hover = x.hover == this ? indexAt(x.mouseY) : -1;
		for (int i = 0; i < hits.size(); i++) {
			Rect row = new Rect(b.x() + 4, b.y() + 4 + i * ROW, b.w() - 8, ROW);
			if (i == hover) x.c.round(row, Ui.R_SMALL, Palette.hover());
			else if (i == 0 && hover < 0) x.c.round(row, Ui.R_SMALL, Palette.accentSoft()); // Enter öffnet diesen
		}
		// Symbole nach den Flächen, Text zuletzt
		for (int i = 0; i < hits.size(); i++) {
			ShardIcon.draw(x, hits.get(i), new Rect(b.x() + 8, b.y() + 4 + i * ROW + 3, 16, 16));
		}
		for (int i = 0; i < hits.size(); i++) {
			String[] t3 = texts.get(i);
			int ty = b.y() + 4 + i * ROW + (ROW - 7) / 2;
			int tx = b.x() + 8 + 16 + 8;
			x.c.text(t3[0], tx, ty, Typo.Role.BODY, Palette.text1());
			int nw = Typo.width(t3[0], Typo.Role.BODY);
			x.c.text(t3[2], tx + nw + 8, ty, Typo.Role.MUTED, Palette.text2());
			int iw = Typo.width(t3[1], Typo.Role.MUTED);
			x.c.text(t3[1], b.right() - 8 - iw, ty, Typo.Role.MUTED, ShardIcon.rarityColor(hits.get(i)));
		}
		if (total > hits.size()) {
			x.c.text((total - hits.size()) + " more – open the Shards page", b.x() + Ui.S12, b.bottom() - 13, Typo.Role.MUTED, Palette.text3());
		}
		x.c.popAlpha();
	}
}
