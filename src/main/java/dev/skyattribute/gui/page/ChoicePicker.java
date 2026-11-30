package dev.skyattribute.gui.page;

import dev.skyattribute.ui.Palette;
import dev.skyattribute.ui.Rect;
import dev.skyattribute.ui.Typo;
import dev.skyattribute.ui.Ui;
import dev.skyattribute.ui.widget.Ctx;
import dev.skyattribute.ui.widget.Panel;
import dev.skyattribute.ui.widget.TextField;
import dev.skyattribute.ui.widget.Widget;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;

/** Auswahl aus vielen Texten (Stats, Vorlagen): Suchfeld, darunter bis zu {@code max} Treffer; Enter nimmt den ersten. */
final class ChoicePicker extends Panel {
	private static final int ROW = 18;
	private final List<String> all;
	private final int max;
	private final TextField field;
	private final List<String> hits = new ArrayList<>();
	private final Consumer<String> onPick;
	private final Runnable onResize;
	String selected;
	private final Widget list = new Widget() {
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
			int hover = x.hover == this ? indexAt(x.my()) : -1;
			for (int i = 0; i < hits.size(); i++) {
				Rect r = new Rect(b.x(), b.y() + i * ROW, b.w(), ROW);
				boolean sel = hits.get(i).equals(selected);
				if (i == hover) x.c.round(r, Ui.R_SMALL, Palette.hover());
				else if (sel) x.c.round(r, Ui.R_SMALL, Palette.accentSoft());
				x.c.text(Typo.fit(hits.get(i), b.w() - 12, Typo.Role.BODY), r.x() + 6, r.y() + (ROW - 7) / 2, Typo.Role.BODY,
						sel ? Palette.accentText() : Palette.text1());
			}
		}
	};

	ChoicePicker(String placeholder, List<String> all, int max, Consumer<String> onPick, Runnable onResize) {
		this.all = all;
		this.max = max;
		this.onPick = onPick;
		this.onResize = onResize;
		field = add(TextField.search(placeholder));
		add(list);
		field.onChange(this::filter);
		field.onSubmit(t -> {
			if (!hits.isEmpty()) pick(hits.get(0));
		});
		filter("");
	}

	private void filter(String t) {
		hits.clear();
		String q = t == null ? "" : t.trim().toLowerCase(Locale.ROOT);
		for (String s : all) {
			if (q.isEmpty() || s.toLowerCase(Locale.ROOT).contains(q)) hits.add(s);
			if (hits.size() >= max) break;
		}
		onResize.run();
	}

	private void pick(String s) {
		selected = s;
		onPick.accept(s);
	}

	int height() {
		return Ui.CONTROL_H + 4 + hits.size() * ROW;
	}

	@Override
	protected void layout() {
		field.bounds(new Rect(b.x(), b.y(), b.w(), Ui.CONTROL_H));
		list.bounds(new Rect(b.x(), b.y() + Ui.CONTROL_H + 4, b.w(), hits.size() * ROW));
	}
}
