package dev.skyattribute.ui.widget;

import dev.skyattribute.ui.Argb;
import dev.skyattribute.ui.Icon;
import dev.skyattribute.ui.Palette;
import dev.skyattribute.ui.Typo;
import dev.skyattribute.ui.Ui;

/** Knopf in vier Arten: gefüllt (Akzent), getönt, schlicht, rot. Optional mit Symbol links. */
public class Button extends Pressable {
	public enum Style {
		FILLED, TINTED, PLAIN, DANGER
	}

	private String label;
	private Style style;
	private Icon icon;
	private String shown = "";
	private int labelW;
	private boolean pill;

	public Button(String label, Style style) {
		this.label = label;
		this.style = style;
	}

	public Button icon(Icon i) {
		icon = i;
		return this;
	}

	/** Runde Enden (Pille), z. B. in den Antworten der KI. */
	public Button pill() {
		pill = true;
		return this;
	}

	public String label() {
		return label;
	}

	public void label(String l) {
		label = l;
		layout();
	}

	@Override
	public int preferredWidth() {
		return Typo.width(label, Typo.Role.BODY) + 2 * Ui.S12 + (icon != null ? Ui.ICON + Ui.S4 + 2 : 0);
	}

	@Override
	public int preferredHeight() {
		return Ui.CONTROL_H;
	}

	@Override
	protected void layout() {
		int avail = b.w() - 2 * Ui.S8 - (icon != null ? Ui.ICON + Ui.S4 : 0);
		shown = Typo.fit(label, avail, Typo.Role.BODY);
		labelW = Typo.width(shown, Typo.Role.BODY);
	}

	@Override
	public void render(Ctx x) {
		float hot = hoverT(x);
		boolean down = pressed(x);
		int fill, text;
		switch (style) {
			case FILLED -> {
				fill = Argb.mix(Palette.accent(), Palette.accentHover(), hot);
				text = Palette.onAccent();
			}
			case TINTED -> {
				fill = Argb.mix(Palette.accentSoft(), Argb.fade(Palette.accent(), 0.32f), hot);
				text = Palette.accentText();
			}
			case DANGER -> {
				int red = Palette.theme().danger();
				fill = Argb.mix(red, Argb.shade(red, 0.12f), hot);
				text = 0xFFFFFFFF;
			}
			default -> {
				fill = Argb.mix(Palette.control(), Argb.mix(Palette.control(), Palette.text1(), 0.10f), hot);
				text = Palette.text1();
			}
		}
		if (down) fill = Argb.shade(fill, Palette.theme().dark() ? -0.15f : -0.08f);
		x.c.pushAlpha(enabledAlpha());
		x.c.round(b, pill ? b.h() / 2f : Ui.R_CONTROL, fill);
		if (focused(x) && forced == Forced.FOCUSED) x.c.outline(b.x() - 2, b.y() - 2, b.w() + 4, b.h() + 4, Ui.R_CONTROL + 2, 1, Palette.focusRing());
		int contentW = labelW + (icon != null ? Ui.ICON + (labelW > 0 ? Ui.S4 : 0) : 0);
		int cx = b.x() + (b.w() - contentW) / 2;
		if (icon != null) {
			x.c.icon(icon, cx, b.y() + (b.h() - Ui.ICON) / 2f, 1, text);
			cx += Ui.ICON + Ui.S4;
		}
		x.c.text(shown, cx, b.y() + (b.h() - Typo.capHeight(Typo.Role.BODY)) / 2, Typo.Role.BODY, text);
		x.c.popAlpha();
	}
}
