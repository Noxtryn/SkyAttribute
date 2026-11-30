package dev.skyattribute.ui.widget;

import dev.skyattribute.ui.Rect;

import java.util.ArrayList;
import java.util.List;

/**
 * Behälter für Bausteine. Unterklassen setzen die Lage der Kinder in {@link #layout}.
 * Zeichnet nur Kinder, die im sichtbaren Bereich liegen (wichtig für lange Listen).
 */
public class Panel extends Widget {
	protected final List<Widget> children = new ArrayList<>();

	public <T extends Widget> T add(T w) {
		children.add(w);
		return w;
	}

	public void clear() {
		children.clear();
	}

	public List<Widget> children() {
		return children;
	}

	@Override
	public void render(Ctx x) {
		renderChildren(x);
	}

	protected void renderChildren(Ctx x) {
		Rect view = x.view;
		for (Widget w : children) {
			if (!w.visible) continue;
			if (view != null && !w.b.intersects(view)) continue;
			w.render(x);
		}
	}

	@Override
	public Widget hit(double mx, double my) {
		if (!visible) return null;
		for (int i = children.size() - 1; i >= 0; i--) {
			Widget h = children.get(i).hit(mx, my);
			if (h != null) return h;
		}
		return super.hit(mx, my);
	}

	@Override
	public boolean mouseDown(Ctx x, double mx, double my, int button) {
		for (int i = children.size() - 1; i >= 0; i--) {
			Widget w = children.get(i);
			if (w.visible && w.b.contains(mx, my) && w.mouseDown(x, mx, my, button)) return true;
		}
		return false;
	}

	@Override
	public boolean scroll(Ctx x, double mx, double my, double amount) {
		for (int i = children.size() - 1; i >= 0; i--) {
			Widget w = children.get(i);
			if (w.visible && w.b.contains(mx, my) && w.scroll(x, mx, my, amount)) return true;
		}
		return false;
	}
}
