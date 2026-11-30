package dev.skyattribute.ui.widget;

import dev.skyattribute.ui.Argb;
import dev.skyattribute.ui.Icon;
import dev.skyattribute.ui.Palette;
import dev.skyattribute.ui.Rect;
import dev.skyattribute.ui.Typo;
import dev.skyattribute.ui.Ui;

import java.util.function.IntSupplier;

/** Zeile: Symbol (getönte Kachel), Titel, Wert rechts, Pfeil. Klickbar, wenn {@link #onClick} gesetzt ist. */
public class ListRow extends Pressable {
	private final Icon icon;
	private final IntSupplier iconColor;
	private final String title;
	private String value;
	private Badge badge;
	private boolean chevron;
	private String shownTitle = "", shownValue = "";
	private int valueW;

	public ListRow(Icon icon, IntSupplier iconColor, String title, String value) {
		this.icon = icon;
		this.iconColor = iconColor;
		this.title = title;
		this.value = value;
	}

	public ListRow chevron() {
		chevron = true;
		return this;
	}

	public ListRow badge(Badge b) {
		badge = b;
		return this;
	}

	public void value(String v) {
		value = v;
		layout();
	}

	@Override
	public int preferredHeight() {
		return Ui.ROW_H;
	}

	@Override
	public boolean interactive() {
		return onClick != null || tooltip != null;
	}

	@Override
	protected void layout() {
		int left = b.x() + Ui.S4 + (icon != null ? 16 + Ui.S8 : 0);
		int right = b.right() - Ui.S4 - (chevron ? Ui.ICON + Ui.S4 : 0);
		int badgeW = badge != null ? badge.preferredWidth() : 0;
		if (badge != null) {
			badge.bounds(new Rect(right - badgeW, b.y() + (b.h() - Badge.H) / 2, badgeW, Badge.H));
			right -= badgeW + Ui.S8;
		}
		int avail = Math.max(0, right - left);
		shownValue = value == null ? "" : Typo.fit(value, avail / 2, Typo.Role.MUTED);
		valueW = Typo.width(shownValue, Typo.Role.MUTED);
		shownTitle = Typo.fit(title, avail - valueW - (valueW > 0 ? Ui.S8 : 0), Typo.Role.BODY);
	}

	@Override
	public void render(Ctx x) {
		float hot = onClick != null ? hoverT(x) : 0;
		if (hot > 0) x.c.round(b, Ui.R_CONTROL, Argb.fade(Palette.hover(), hot * 1.5f));
		if (onClick != null && pressed(x)) x.c.round(b, Ui.R_CONTROL, Palette.pressed());
		int tx = b.x() + Ui.S4;
		int ty = b.y() + (b.h() - Typo.capHeight(Typo.Role.BODY)) / 2;
		if (icon != null) {
			int c = iconColor.getAsInt() | 0xFF000000;
			Rect tile = new Rect(tx, b.y() + (b.h() - 16) / 2, 16, 16);
			x.c.round(tile, Ui.R_SMALL, Argb.fade(c, 0.20f));
			x.c.icon(icon, tile.x() + 3.5f, tile.y() + 3.5f, 1, c);
			tx += 16 + Ui.S8;
		}
		x.c.text(shownTitle, tx, ty, Typo.Role.BODY, Palette.text1());
		int right = b.right() - Ui.S4;
		if (chevron) {
			right -= Ui.ICON;
			x.c.icon(Icon.CHEVRON_RIGHT, right, b.y() + (b.h() - Ui.ICON) / 2f, 1, Palette.text3());
			right -= Ui.S4;
		}
		if (badge != null) {
			badge.render(x);
			right = badge.bounds().x() - Ui.S8;
		}
		if (valueW > 0) x.c.text(shownValue, right - valueW, ty, Typo.Role.MUTED, Palette.text2());
	}
}
