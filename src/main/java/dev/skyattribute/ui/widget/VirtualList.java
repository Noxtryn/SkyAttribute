package dev.skyattribute.ui.widget;

import dev.skyattribute.ui.Argb;
import dev.skyattribute.ui.Palette;
import dev.skyattribute.ui.Rect;
import dev.skyattribute.ui.Ui;

/**
 * Lange Liste mit fester Zeilenhöhe: zeichnet nur die sichtbaren Zeilen (für das Lexikon mit ~325 Shards).
 * Gehört in einen {@link ScrollArea}; Höhe = count * rowH.
 */
public class VirtualList extends Widget {
	public interface RowPainter {
		void paint(Ctx x, int index, Rect row, boolean hovered);
	}

	public interface RowClick {
		void click(int index);
	}

	private int count;
	private final int rowH;
	private final RowPainter painter;
	private RowClick onClick;
	private int pressedIndex = -1;

	public VirtualList(int count, int rowH, RowPainter painter) {
		this.count = count;
		this.rowH = rowH;
		this.painter = painter;
	}

	public VirtualList onClick(RowClick c) {
		onClick = c;
		return this;
	}

	public void count(int n) {
		count = n;
	}

	public int heightFor() {
		return count * rowH;
	}

	@Override
	public boolean interactive() {
		return true;
	}

	private int indexAt(double my) {
		int i = (int) Math.floor((my - b.y()) / rowH);
		return i >= 0 && i < count ? i : -1;
	}

	@Override
	public boolean mouseDown(Ctx x, double mx, double my, int button) {
		if (button != 0 || onClick == null) return false;
		pressedIndex = indexAt(my);
		if (pressedIndex < 0) return false;
		x.capture(this);
		return true;
	}

	@Override
	public void mouseUp(Ctx x, double mx, double my, int button) {
		int i = indexAt(my);
		if (i >= 0 && i == pressedIndex && b.contains(mx, my) && onClick != null) onClick.click(i);
		pressedIndex = -1;
	}

	@Override
	public void render(Ctx x) {
		Rect view = x.view != null ? x.view : b;
		int first = Math.max(0, (view.y() - b.y()) / rowH);
		int last = Math.min(count - 1, (view.bottom() - b.y()) / rowH);
		int hoverI = x.hover == this ? indexAt(x.my()) : -1;
		for (int i = first; i <= last; i++) {
			Rect row = new Rect(b.x(), b.y() + i * rowH, b.w(), rowH);
			if (i == hoverI && onClick != null) x.c.round(row, Ui.R_CONTROL, Argb.fade(Palette.hover(), 1.5f));
			painter.paint(x, i, row, i == hoverI);
		}
	}
}
