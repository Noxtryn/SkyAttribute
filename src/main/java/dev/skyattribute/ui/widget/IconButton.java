package dev.skyattribute.ui.widget;

import dev.skyattribute.ui.Argb;
import dev.skyattribute.ui.Icon;
import dev.skyattribute.ui.Palette;
import dev.skyattribute.ui.Ui;

/** Quadratischer Knopf nur mit Symbol (Name als Tooltip). {@link #active} markiert ihn mit dem Akzent. */
public class IconButton extends Pressable {
	public Icon icon;
	public boolean active;

	public IconButton(Icon icon, String tooltip) {
		this.icon = icon;
		this.tooltip = tooltip;
	}

	@Override
	public int preferredWidth() {
		return Ui.CONTROL_H;
	}

	@Override
	public int preferredHeight() {
		return Ui.CONTROL_H;
	}

	@Override
	public void render(Ctx x) {
		float hot = hoverT(x);
		x.c.pushAlpha(enabledAlpha());
		if (active) x.c.round(b, Ui.R_CONTROL, Palette.accentSoft());
		else if (hot > 0) x.c.round(b, Ui.R_CONTROL, Argb.fade(Palette.hover(), hot * 1.6f));
		if (pressed(x)) x.c.round(b, Ui.R_CONTROL, Palette.pressed());
		int col = active ? Palette.accentText() : Argb.mix(Palette.text2(), Palette.text1(), hot);
		x.c.icon(icon, b, col);
		x.c.popAlpha();
	}
}
