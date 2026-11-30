package dev.skyattribute.gui.page;

import dev.skyattribute.data.Shard;
import dev.skyattribute.data.ShardData;
import dev.skyattribute.data.ShardDb;
import dev.skyattribute.data.ShardQuery;
import dev.skyattribute.ui.Argb;
import dev.skyattribute.ui.Palette;
import dev.skyattribute.ui.Rect;
import dev.skyattribute.ui.Typo;
import dev.skyattribute.ui.Ui;
import dev.skyattribute.ui.widget.Ctx;
import dev.skyattribute.ui.widget.Panel;
import dev.skyattribute.ui.widget.ShardIcon;
import dev.skyattribute.ui.widget.TextField;
import dev.skyattribute.ui.widget.Widget;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * Shard wählen: zeigt den gewählten Shard (Icon, Name); darunter ein Suchfeld, beim Tippen bis zu 6 Treffer mit Icon.
 * Höhe hängt von der Trefferzahl ab ({@link #height}); der Besitzer legt neu an, wenn {@code onResize} kommt.
 */
final class ShardPicker extends Panel {
	private static final int MAX = 6, ROW = 22;
	private final TextField field;
	private final Consumer<Shard> onPick;
	private final Runnable onResize;
	private final List<Shard> hits = new ArrayList<>();
	private final Hits list = new Hits();
	Shard selected;

	ShardPicker(String placeholder, Consumer<Shard> onPick, Runnable onResize) {
		this.onPick = onPick;
		this.onResize = onResize;
		field = add(TextField.search(placeholder));
		add(list);
		field.onChange(this::search);
		field.onSubmit(t -> {
			if (!hits.isEmpty()) pick(hits.get(0));
		});
	}

	private void search(String text) {
		hits.clear();
		ShardData d = ShardDb.get();
		if (d != null && text != null && !text.isBlank()) {
			List<Shard> all = ShardQuery.search(d, text);
			for (int i = 0; i < Math.min(MAX, all.size()); i++) hits.add(all.get(i));
		}
		onResize.run();
	}

	private void pick(Shard s) {
		selected = s;
		field.value("");
		hits.clear();
		onPick.accept(s);
		onResize.run();
	}

	int height() {
		return Ui.CONTROL_H + (hits.isEmpty() ? 0 : 4 + hits.size() * ROW);
	}

	@Override
	protected void layout() {
		field.bounds(new Rect(b.x(), b.y(), b.w(), Ui.CONTROL_H));
		list.bounds(new Rect(b.x(), b.y() + Ui.CONTROL_H + 4, b.w(), hits.size() * ROW));
	}

	/** Trefferliste unter dem Feld. */
	private final class Hits extends Widget {
		private int pressed = -1;

		@Override
		public boolean interactive() {
			return !hits.isEmpty();
		}

		private int indexAt(double my) {
			int i = (int) Math.floor((my - b.y()) / ROW);
			return i >= 0 && i < hits.size() ? i : -1;
		}

		@Override
		public boolean mouseDown(Ctx x, double mx, double my, int button) {
			pressed = indexAt(my);
			if (pressed < 0) return false;
			x.capture(this);
			return true;
		}

		@Override
		public void mouseUp(Ctx x, double mx, double my, int button) {
			int i = indexAt(my);
			if (i >= 0 && i == pressed) pick(hits.get(i));
			pressed = -1;
		}

		@Override
		public void render(Ctx x) {
			if (hits.isEmpty()) return;
			x.c.round(b.x(), b.y() - 2, b.w(), b.h() + 4, Ui.R_CONTROL, Palette.raised());
			x.c.outline(b.x(), b.y() - 2, b.w(), b.h() + 4, Ui.R_CONTROL, x.c.hair(), Palette.line());
			int hover = x.hover == this ? indexAt(x.my()) : -1;
			for (int i = 0; i < hits.size(); i++) {
				Rect r = new Rect(b.x() + 2, b.y() + i * ROW, b.w() - 4, ROW);
				if (i == hover || (hover < 0 && i == 0)) x.c.round(r, Ui.R_SMALL, i == hover ? Palette.hover() : Argb.fade(Palette.accentSoft(), 0.7f));
			}
			for (int i = 0; i < hits.size(); i++) ShardIcon.draw(x, hits.get(i), new Rect(b.x() + 6, b.y() + i * ROW + 3, 16, 16));
			for (int i = 0; i < hits.size(); i++) {
				Shard s = hits.get(i);
				int ty = b.y() + i * ROW + (ROW - 7) / 2;
				x.c.text(s.name(), b.x() + 28, ty, Typo.Role.BODY, Palette.text1());
				x.c.text(s.id(), b.right() - 8 - Typo.width(s.id(), Typo.Role.MUTED), ty, Typo.Role.MUTED, ShardIcon.rarityColor(s));
			}
		}
	}
}
