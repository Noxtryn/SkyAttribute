package dev.skyattribute.ui;

import dev.skyattribute.SkyAttribute;
import dev.skyattribute.util.Guard;
import net.minecraft.resources.Identifier;

/**
 * Das SkyAttribute-Logo im Dashboard. Zwei Fassungen mit eingebackenen runden Ecken (erzeugt von tools/MakeLogo.java aus
 * art/logo.png): 64 px für kleine, 128 px für große Anzeigen. Gewählt wird die kleinste Fassung, die mindestens so groß
 * ist wie die Anzeige in Bildschirmpixeln; mit linearer Filterung (.mcmeta "blur") flimmert dann nichts.
 * Schlägt das Zeichnen fehl, erscheint die bisherige Kachel mit Symbol.
 */
public final class Logo {
	private static final Identifier SMALL = Identifier.fromNamespaceAndPath(SkyAttribute.MOD_ID, "textures/gui/logo_64.png");
	private static final Identifier HUGE = Identifier.fromNamespaceAndPath(SkyAttribute.MOD_ID, "textures/gui/logo_256.png");
	private static final Identifier LARGE = Identifier.fromNamespaceAndPath(SkyAttribute.MOD_ID, "textures/gui/logo_128.png");
	private static final String GUARD = "logo";

	private Logo() {}

	/** Logo in {@code size} x {@code size} Einheiten. */
	public static void draw(Canvas c, int x, int y, int size) {
		if (!Guard.disabled(GUARD)) {
			try {
				int px = size * c.pixelScale();
				if (px > 128) c.image(HUGE, 256, x, y, size);
				else if (px > 64) c.image(LARGE, 128, x, y, size);
				else c.image(SMALL, 64, x, y, size);
				return;
			} catch (Throwable t) {
				Guard.fail(GUARD, t);
			}
		}
		c.round(x, y, size, size, size * 0.24f, Palette.accent());
		c.icon(Icon.SHARD, x + (size - 9) / 2f, y + (size - 9) / 2f, 1, Palette.onAccent());
	}
}
