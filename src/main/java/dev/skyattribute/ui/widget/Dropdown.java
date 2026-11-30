package dev.skyattribute.ui.widget;

import dev.skyattribute.ui.Argb;
import dev.skyattribute.ui.Icon;
import dev.skyattribute.ui.Palette;
import dev.skyattribute.ui.Typo;
import dev.skyattribute.ui.Ui;
import dev.skyattribute.ui.overlay.MenuOverlay;

import java.util.ArrayList;
import java.util.List;
import java.util.function.IntConsumer;

/** Auswahl-Menü: zeigt die gewählte Option, öffnet ein Menü mit Häkchen in der obersten Ebene. */
public class Dropdown extends Pressable {
	private final String[] options;
	public int selected;
	private final IntConsumer onChange;
	private Icon icon;
	private String shown = "";
	private boolean open;

	public Dropdown(String[] options, int selected, IntConsumer onChange) {
		this.options = options;
		this.selected = selected;
		this.onChange = onChange;
	}

	public Dropdown icon(Icon i) {
		icon = i;
		return this;
	}

	@Override
	public int preferredWidth() {
		int w = 0;
		for (String o : options) w = Math.max(w, Typo.width(o, Typo.Role.BODY));
		return w + 2 * Ui.S8 + Ui.ICON + Ui.S8 + (icon != null ? Ui.ICON + Ui.S4 : 0);
	}

	@Override
	public int preferredHeight() {
		return Ui.CONTROL_H;
	}

	@Override
	protected void layout() {
		int avail = b.w() - 2 * Ui.S8 - Ui.ICON - Ui.S4 - (icon != null ? Ui.ICON + Ui.S4 : 0);
		shown = Typo.fit(options[Math.max(0, Math.min(options.length - 1, selected))], avail, Typo.Role.BODY);
	}

	@Override
	protected void click(Ctx x) {
		List<MenuOverlay.Item> items = new ArrayList<>();
		for (int i = 0; i < options.length; i++) {
			int idx = i;
			items.add(MenuOverlay.Item.of(options[i], null, i == selected, () -> {
				selected = idx;
				layout();
				if (onChange != null) onChange.accept(idx);
			}));
		}
		open = true;
		x.overlays.open(new MenuOverlay(b, items, () -> open = false));
	}

	@Override
	public void render(Ctx x) {
		float hot = Math.max(hoverT(x), open ? 1f : 0f);
		x.c.pushAlpha(enabledAlpha());
		x.c.round(b, Ui.R_CONTROL, Argb.mix(Palette.control(), Argb.mix(Palette.control(), Palette.text1(), 0.10f), hot));
		int tx = b.x() + Ui.S8;
		if (icon != null) {
			x.c.icon(icon, tx, b.y() + (b.h() - Ui.ICON) / 2f, 1, Palette.text2());
			tx += Ui.ICON + Ui.S4;
		}
		x.c.text(shown, tx, b.y() + (b.h() - Typo.capHeight(Typo.Role.BODY)) / 2, Typo.Role.BODY, Palette.text1());
		x.c.icon(Icon.CHEVRON_DOWN, b.right() - Ui.S8 - Ui.ICON, b.y() + (b.h() - Ui.ICON) / 2f + 1, 1, Palette.text2());
		x.c.popAlpha();
	}
}
