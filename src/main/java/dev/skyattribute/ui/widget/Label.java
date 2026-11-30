package dev.skyattribute.ui.widget;

import dev.skyattribute.ui.Typo;
import net.minecraft.util.FormattedCharSequence;

import java.util.List;

/** Text in einer Schriftrolle; einzeilig (gekürzt) oder umbrochen. Umbruch nur im Layout. */
public class Label extends Widget {
	private String text;
	private final Typo.Role role;
	private Integer color;
	private boolean wrap;
	private boolean center;
	private String shown = "";
	private int shownW;
	private List<FormattedCharSequence> lines = List.of();

	public Label(String text, Typo.Role role) {
		this.text = text;
		this.role = role;
	}

	public Label wrap() {
		wrap = true;
		return this;
	}

	public Label center() {
		center = true;
		return this;
	}

	public Label color(int argb) {
		color = argb;
		return this;
	}

	public void text(String t) {
		text = t;
		layout();
	}

	/** Höhe für eine Breite (zum Stapeln im Layout). */
	public int heightFor(int w) {
		if (!wrap) return Typo.lineHeight(role);
		return Math.max(1, Typo.wrap(text, w, role).size()) * (Typo.lineHeight(role) + 2) - 2;
	}

	@Override
	public int preferredWidth() {
		return Typo.width(text, role);
	}

	@Override
	protected void layout() {
		if (wrap) lines = Typo.wrap(text, b.w(), role);
		else {
			shown = Typo.fit(text, b.w(), role);
			shownW = Typo.width(shown, role);
		}
	}

	@Override
	public void render(Ctx x) {
		int col = color != null ? color : role.color();
		if (!wrap) {
			int tx = center ? b.x() + (b.w() - shownW) / 2 : b.x();
			x.c.text(shown, tx, b.y(), role, col);
			return;
		}
		int y = b.y();
		int lh = Typo.lineHeight(role) + 2;
		for (FormattedCharSequence l : lines) {
			if (y > b.bottom()) break;
			int tx = center ? b.x() + (b.w() - Typo.width(l, role)) / 2 : b.x();
			x.c.text(l, tx, y, role, col);
			y += lh;
		}
	}
}
