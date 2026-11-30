package dev.skyattribute.gui.page;

import dev.skyattribute.data.Recipes;
import dev.skyattribute.data.Shard;
import dev.skyattribute.data.ShardData;
import dev.skyattribute.ui.Argb;
import dev.skyattribute.ui.Palette;
import dev.skyattribute.ui.Rect;
import dev.skyattribute.ui.Typo;
import dev.skyattribute.ui.Ui;
import dev.skyattribute.ui.widget.Ctx;
import dev.skyattribute.ui.widget.ShardIcon;
import dev.skyattribute.ui.widget.Widget;

import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;

/**
 * Lange Liste von Fusions-Paaren (oft tausende). Gefiltert wird nur bei Eingabe ins Suchfeld (int-Arrays, keine Objekte
 * je Zeile), gezeichnet werden nur sichtbare Zeilen. Klick links öffnet den linken Shard, rechts den rechten.
 * Modus MADE_FROM: "A ×n + B ×m → ×k". Modus USED_IN: "with B → C ×k".
 */
final class PairList extends Widget {
	enum Mode {
		MADE_FROM, USED_IN
	}

	static final int ROW = 22;
	private final Mode mode;
	private final Consumer<String> openShard;
	private ShardData data;
	// je Zeile: a, b (MADE_FROM) bzw. Partner, Ergebnis (USED_IN), Menge
	private int[] all1 = new int[0], all2 = new int[0], allAmt = new int[0];
	private int[] idx = new int[0]; // gefilterte Positionen
	private int pressed = -1, pressedSide;
	/** Gekürzte Texte je Zeile, erst beim ersten Zeichnen berechnet; bei neuer Breite verworfen. */
	private String[] cacheL = new String[0], cacheR = new String[0];

	PairList(Mode mode, Consumer<String> openShard) {
		this.mode = mode;
		this.openShard = openShard;
	}

	void setMadeFrom(ShardData d, List<Recipes.Recipe> list) {
		data = d;
		int n = list.size();
		all1 = new int[n];
		all2 = new int[n];
		allAmt = new int[n];
		for (int i = 0; i < n; i++) {
			Recipes.Recipe r = list.get(i);
			all1[i] = r.a();
			all2[i] = r.b();
			allAmt[i] = r.amount();
		}
		layout();
		filter("");
	}

	void setUsedIn(ShardData d, List<Recipes.Use> list) {
		data = d;
		int n = list.size();
		all1 = new int[n];
		all2 = new int[n];
		allAmt = new int[n];
		for (int i = 0; i < n; i++) {
			Recipes.Use u = list.get(i);
			all1[i] = u.partner();
			all2[i] = u.result();
			allAmt[i] = u.amount();
		}
		layout();
		filter("");
	}

	@Override
	protected void layout() {
		cacheL = new String[all1.length];
		cacheR = new String[all1.length];
	}

	int total() {
		return all1.length;
	}

	int shown() {
		return idx.length;
	}

	/** Filter nach Namen/IDs (alle Wörter müssen in einer der beiden Seiten vorkommen). */
	void filter(String text) {
		String q = text == null ? "" : text.trim().toLowerCase(Locale.ROOT);
		if (q.isEmpty()) {
			idx = new int[all1.length];
			for (int i = 0; i < idx.length; i++) idx[i] = i;
			return;
		}
		String[] words = q.split("\\s+");
		int[] tmp = new int[all1.length];
		int n = 0;
		for (int i = 0; i < all1.length; i++) {
			String hay = (key(all1[i]) + " " + key(all2[i]));
			boolean ok = true;
			for (String w : words) if (!hay.contains(w)) ok = false;
			if (ok) tmp[n++] = i;
		}
		idx = java.util.Arrays.copyOf(tmp, n);
	}

	private String key(int shard) {
		Shard s = data.get(shard);
		return s == null ? "" : (s.name() + " " + s.id()).toLowerCase(Locale.ROOT);
	}

	int heightFor() {
		return idx.length * ROW;
	}

	@Override
	public boolean interactive() {
		return true;
	}

	private int indexAt(double my) {
		int i = (int) Math.floor((my - b.y()) / ROW);
		return i >= 0 && i < idx.length ? i : -1;
	}

	private int sideAt(double mx) {
		return mx < b.x() + b.w() / 2.0 ? 0 : 1;
	}

	@Override
	public boolean mouseDown(Ctx x, double mx, double my, int button) {
		if (button != 0) return false;
		pressed = indexAt(my);
		pressedSide = sideAt(mx);
		if (pressed < 0) return false;
		x.capture(this);
		return true;
	}

	@Override
	public void mouseUp(Ctx x, double mx, double my, int button) {
		int i = indexAt(my);
		if (i >= 0 && i == pressed && sideAt(mx) == pressedSide && b.contains(mx, my)) {
			int row = idx[i];
			int shard = pressedSide == 0 ? all1[row] : all2[row];
			Shard s = data.get(shard);
			if (s != null) openShard.accept(s.id());
		}
		pressed = -1;
	}

	@Override
	public void render(Ctx x) {
		if (data == null || idx.length == 0) return;
		Rect view = x.view != null ? x.view : b;
		int first = Math.max(0, (view.y() - b.y()) / ROW);
		int last = Math.min(idx.length - 1, (view.bottom() - b.y()) / ROW);
		int hover = x.hover == this ? indexAt(x.my()) : -1;
		int hoverSide = hover >= 0 ? sideAt(x.mx()) : -1;
		int half = b.w() / 2;
		for (int i = first; i <= last; i++) {
			if (i == hover) {
				Rect h = new Rect(b.x() + (hoverSide == 0 ? 0 : half), b.y() + i * ROW, half, ROW);
				x.c.round(h, Ui.R_SMALL, Argb.fade(Palette.hover(), 1.5f));
			}
		}
		for (int i = first; i <= last; i++) {
			int row = idx[i];
			int y = b.y() + i * ROW;
			ShardIcon.draw(x, data.get(all1[row]), new Rect(b.x() + 4, y + 3, 16, 16));
			ShardIcon.draw(x, data.get(all2[row]), new Rect(b.x() + half + 4, y + 3, 16, 16));
		}
		for (int i = first; i <= last; i++) {
			int row = idx[i];
			int ty = b.y() + i * ROW + (ROW - 7) / 2;
			Shard a = data.get(all1[row]), c = data.get(all2[row]);
			String left, right;
			if (mode == Mode.MADE_FROM) {
				left = a.name() + " ×" + a.fuseAmount();
				right = c.name() + " ×" + c.fuseAmount();
				x.c.text("+", b.x() + half - 8, ty, Typo.Role.MUTED, Palette.text3());
			} else {
				left = "with " + a.name();
				right = c.name();
			}
			String amt = (mode == Mode.MADE_FROM ? "→ ×" : "×") + allAmt[row];
			int aw = 7 * amt.length(); // grob, nur fürs Kürzen
			if (cacheL[row] == null) {
				cacheL[row] = Typo.fit(left, half - 34, Typo.Role.BODY);
				cacheR[row] = Typo.fit(right, half - 34 - aw, Typo.Role.BODY);
			}
			x.c.text(cacheL[row], b.x() + 24, ty, Typo.Role.BODY, Palette.text1());
			x.c.text(cacheR[row], b.x() + half + 24, ty, Typo.Role.BODY, Palette.text1());
			aw = Typo.width(amt, Typo.Role.MUTED);
			x.c.text(amt, b.right() - 6 - aw, ty, Typo.Role.MUTED, Palette.accentText());
		}
	}
}
