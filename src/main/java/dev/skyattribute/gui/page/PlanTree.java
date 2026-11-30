package dev.skyattribute.gui.page;

import dev.skyattribute.fusion.Plan;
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
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.BiConsumer;

/**
 * Der Weg als einklappbare, eingerückte Liste (kein frei gezeichneter Graph). Zeilen werden nur bei Änderung
 * (neuer Plan, Auf-/Zuklappen) flach gemacht und gekürzt; gezeichnet werden nur sichtbare Zeilen.
 * Klick auf die Zeile klappt auf/zu, Klick auf "⋯" rechts öffnet das Knoten-Menü.
 */
final class PlanTree extends Widget {
	static final int ROW = 24, INDENT = 14;
	private record Row(Plan.Node node, String path, String main, String sub, String right) {}

	private Plan plan;
	private final Set<String> collapsed = new HashSet<>();
	private final List<Row> rows = new ArrayList<>();
	private final BiConsumer<Plan.Node, Rect> onMenu;
	private final Runnable onResize;
	private int pressed = -1;
	private boolean pressedMenu;

	PlanTree(BiConsumer<Plan.Node, Rect> onMenu, Runnable onResize) {
		this.onMenu = onMenu;
		this.onResize = onResize;
	}

	void set(Plan p) {
		plan = p;
		flatten();
	}

	int height() {
		return rows.size() * ROW;
	}

	private void flatten() {
		rows.clear();
		if (plan != null) add(plan.root, plan.root.shard.id());
		texts();
	}

	private void add(Plan.Node n, String path) {
		rows.add(new Row(n, path, null, null, null));
		if (collapsed.contains(path)) return;
		int i = 0;
		for (Plan.Node c : n.children) add(c, path + "/" + (i++) + c.shard.id());
	}

	@Override
	protected void layout() {
		texts();
	}

	/** Texte je Zeile, gekürzt auf die aktuelle Breite (nur bei Änderung). */
	private void texts() {
		for (int i = 0; i < rows.size(); i++) {
			Row r = rows.get(i);
			Plan.Node n = r.node;
			int x0 = n.depth * INDENT + 14 + 22;
			String main = Fmt.thousands(n.need) + " × " + n.shard.name();
			String sub = switch (n.method) {
				case STOCK -> "from stock";
				case DIRECT -> "collect " + Fmt.thousands(n.collect);
				case FUSION -> Fmt.thousands(n.fusions) + (n.fusions == 1 ? " fusion" : " fusions") + (n.leftover > 0 ? ", " + n.leftover + " spare" : "")
						+ (n.pinned ? " · pinned" : "");
				case UNREACHABLE -> "not reachable: " + String.join(", ", n.reasons);
			};
			String right = (n.fromStock > 0 ? "have " + n.fromStock : "") + (n.fromLeftover > 0 ? (n.fromStock > 0 ? " · " : "") + "spare " + n.fromLeftover : "");
			int avail = Math.max(40, b.w() - x0 - 30 - Typo.width(right, Typo.Role.MUTED));
			String m = Typo.fit(main, avail * 3 / 5, Typo.Role.BODY);
			String s = Typo.fit(sub, avail - Typo.width(m, Typo.Role.BODY) - Ui.S8, Typo.Role.MUTED);
			rows.set(i, new Row(n, r.path, m, s, right));
		}
	}

	@Override
	public boolean interactive() {
		return !rows.isEmpty();
	}

	private int indexAt(double my) {
		int i = (int) Math.floor((my - b.y()) / ROW);
		return i >= 0 && i < rows.size() ? i : -1;
	}

	private boolean onMenuButton(double mx) {
		return mx >= b.right() - 22;
	}

	@Override
	public boolean mouseDown(Ctx x, double mx, double my, int button) {
		pressed = indexAt(my);
		if (pressed < 0 || button != 0) return false;
		pressedMenu = onMenuButton(mx);
		x.capture(this);
		return true;
	}

	@Override
	public void mouseUp(Ctx x, double mx, double my, int button) {
		int i = indexAt(my);
		if (i >= 0 && i == pressed) {
			Row r = rows.get(i);
			if (pressedMenu && onMenuButton(mx)) {
				onMenu.accept(r.node, new Rect(b.right() - 22, b.y() + i * ROW, 22, ROW));
			} else if (!r.node.children.isEmpty()) {
				if (!collapsed.remove(r.path)) collapsed.add(r.path);
				flatten();
				onResize.run();
			}
		}
		pressed = -1;
	}

	@Override
	public void render(Ctx x) {
		if (rows.isEmpty()) return;
		Rect view = x.view != null ? x.view : b;
		int first = Math.max(0, (view.y() - b.y()) / ROW);
		int last = Math.min(rows.size() - 1, (view.bottom() - b.y()) / ROW);
		int hover = x.hover == this ? indexAt(x.my()) : -1;
		boolean hoverMenu = hover >= 0 && onMenuButton(x.mx());
		for (int i = first; i <= last; i++) {
			Row r = rows.get(i);
			int y = b.y() + i * ROW;
			if (i == hover) x.c.round(b.x(), y, b.w(), ROW, Ui.R_SMALL, Argb.fade(Palette.hover(), 1.2f));
			int x0 = b.x() + r.node.depth * INDENT;
			// Führungslinie zur Elternzeile
			if (r.node.depth > 0) x.c.vline(x0 - INDENT / 2f, y, ROW / 2f + 1, Palette.line());
			if (!r.node.children.isEmpty()) {
				boolean open = !collapsed.contains(r.path);
				x.c.icon(open ? Icon.CHEVRON_DOWN : Icon.CHEVRON_RIGHT, x0, y + (ROW - 9) / 2f, 1, Palette.text2());
			}
			int col = switch (r.node.method) {
				case STOCK -> Palette.Status.SUCCESS.color();
				case UNREACHABLE -> Palette.Status.DANGER.color();
				default -> Palette.text3();
			};
			x.c.round(b.right() - 30, y + ROW / 2f - 2, 4, 4, 2, col);
			int menuCol = i == hover && hoverMenu ? Palette.text1() : Palette.text3();
			x.c.icon(Icon.SLIDERS, b.right() - 16, y + (ROW - 9) / 2f, 1, menuCol);
		}
		for (int i = first; i <= last; i++) {
			Row r = rows.get(i);
			ShardIcon.draw(x, r.node.shard, new Rect(b.x() + r.node.depth * INDENT + 14, b.y() + i * ROW + 4, 16, 16));
		}
		for (int i = first; i <= last; i++) {
			Row r = rows.get(i);
			int ty = b.y() + i * ROW + (ROW - 7) / 2;
			int tx = b.x() + r.node.depth * INDENT + 14 + 22;
			x.c.text(r.main, tx, ty, Typo.Role.BODY, Palette.text1());
			int subCol = r.node.method == Plan.Method.UNREACHABLE ? Palette.Status.DANGER.color() : Palette.text2();
			x.c.text(r.sub, tx + Typo.width(r.main, Typo.Role.BODY) + Ui.S8, ty, Typo.Role.MUTED, subCol);
			if (!r.right.isEmpty()) {
				x.c.text(r.right, b.right() - 36 - Typo.width(r.right, Typo.Role.MUTED), ty, Typo.Role.MUTED, Palette.Status.SUCCESS.color());
			}
		}
	}
}
