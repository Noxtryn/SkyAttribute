package dev.skyattribute.ui.widget;

import dev.skyattribute.ui.Argb;
import dev.skyattribute.ui.Palette;
import dev.skyattribute.ui.Typo;

/** Textverweis in Akzent-Schrift mit feiner Unterstreichung (bei Hover kräftiger), z. B. "Datenschutz" in der Einwilligung. */
public class Link extends Pressable {
	private final String text;
	private final int textW;

	public Link(String text) {
		this.text = text;
		this.textW = Typo.width(text, Typo.Role.BODY);
	}

	public String text() {
		return text;
	}

	@Override
	public int preferredWidth() {
		return textW + 2;
	}

	@Override
	public int preferredHeight() {
		return Typo.lineHeight(Typo.Role.BODY) + 4;
	}

	@Override
	public void render(Ctx x) {
		float hot = hoverT(x);
		int col = Argb.mix(Palette.accentText(), Palette.text1(), hot * 0.25f);
		int ty = b.y() + (b.h() - Typo.capHeight(Typo.Role.BODY)) / 2;
		x.c.text(text, b.x() + 1, ty, Typo.Role.BODY, col);
		x.c.hline(b.x() + 1, ty + Typo.capHeight(Typo.Role.BODY) + 1, textW - 1, Argb.fade(col, 0.35f + 0.65f * hot));
	}
}
