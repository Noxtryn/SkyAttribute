package dev.skyattribute.gui.page;

import dev.skyattribute.ui.Argb;
import dev.skyattribute.ui.Icon;
import dev.skyattribute.ui.Palette;
import dev.skyattribute.ui.Rect;
import dev.skyattribute.ui.Typo;
import dev.skyattribute.ui.Ui;
import dev.skyattribute.ui.widget.Ctx;
import dev.skyattribute.ui.widget.Pressable;

/**
 * A dashboard tile (redesign R3): the app icon and a short name on top, one big value, one line below, optionally a thin progress bar.
 * The whole tile is a button to the page behind it. Built anew only when the data changes; drawing is a card, two shapes and three
 * texts.
 */
public final class Tile extends Pressable {
	public static final int H = 76;
	private static final int APP = 16;

	private final Icon icon;
	private final int tint;
	private final String title;
	/** The page behind the tile: its app icon from the sheet (redesign R5), or null. */
	private dev.skyattribute.gui.DashboardPage page;
	private String value = "", caption = "", shownCaption = "";
	private int valueColor;
	private float progress = -1;

	public Tile(Icon icon, int tintRgb, String title) {
		this.icon = icon;
		this.tint = 0xFF000000 | tintRgb;
		this.title = title;
	}

	public Tile(dev.skyattribute.gui.DashboardPage page, String title) {
		this(page.icon, page.tint, title);
		this.page = page;
	}

	public Tile value(String v) {
		value = v == null ? "" : v;
		return this;
	}

	/** The big value in a status colour (0 = normal text). */
	public Tile valueColor(int argb) {
		valueColor = argb;
		return this;
	}

	public Tile caption(String c) {
		caption = c == null ? "" : c;
		return this;
	}

	/** 0..1, or below 0 for none. */
	public Tile progress(float p) {
		progress = p;
		return this;
	}

	@Override
	protected void layout() {
		shownCaption = Typo.fit(caption, b.w() - 2 * Ui.S12, Typo.Role.MUTED);
	}

	@Override
	public void render(Ctx x) {
		float hot = hoverT(x);
		x.c.card(b, Palette.surface());
		if (hot > 0) x.c.round(b, Ui.R_CARD, Argb.fade(Palette.hover(), hot * 1.5f));
		int px = b.x() + Ui.S12, py = b.y() + Ui.S12;
		if (page != null) {
			dev.skyattribute.gui.AppIcons.draw(x.c, page, px - 1, py - 1, APP + 2);
		} else {
			x.c.round(px, py, APP, APP, 5, tint);
			x.c.icon(icon, px + (APP - Ui.ICON) / 2f, py + (APP - Ui.ICON) / 2f, 1, 0xFFFFFFFF);
		}
		x.c.text(title, px + APP + Ui.S8, py + (APP - Typo.capHeight(Typo.Role.MUTED)) / 2, Typo.Role.MUTED, Palette.text2());
		int vy = py + APP + Ui.S8;
		x.c.text(value, px, vy, Typo.Role.TITLE, valueColor != 0 ? valueColor : Palette.text1());
		int cy = vy + Typo.lineHeight(Typo.Role.TITLE) + 3;
		x.c.text(shownCaption, px, cy, Typo.Role.MUTED, Palette.text2());
		if (progress >= 0) {
			int bw = b.w() - 2 * Ui.S12, by = b.bottom() - Ui.S8 - 3;
			x.c.round(px, by, bw, 3, 1.5f, Palette.control());
			float f = Math.max(0, Math.min(1, progress));
			if (f > 0) x.c.round(px, by, Math.max(3, bw * f), 3, 1.5f, Palette.accent());
		}
	}
}
