package dev.skyattribute.gui;

import dev.skyattribute.SkyAttribute;
import dev.skyattribute.ui.Argb;
import dev.skyattribute.ui.Canvas;
import dev.skyattribute.ui.Palette;
import dev.skyattribute.util.Guard;
import net.minecraft.resources.Identifier;

/**
 * The app icons of the pages (redesign R5, 30.11.2026): drawn in tools/icons/apps.html in SkyGlass's style (squircle, gradient, white
 * symbol), rendered by tools/icons/render-apps.mjs into two sheets of 8 columns - 64 px and 128 px cells; the smallest that is at least
 * as big as the icon on screen is used (linear filtering, so nothing flickers). Masters in 1024 x 1024 under docs/brand/app-icons/.
 * Should drawing fail, the coloured square with the white symbol shows as before.
 */
public final class AppIcons {
	private static final Identifier SMALL = Identifier.fromNamespaceAndPath(SkyAttribute.MOD_ID, "textures/gui/apps_64.png");
	private static final Identifier LARGE = Identifier.fromNamespaceAndPath(SkyAttribute.MOD_ID, "textures/gui/apps_128.png");
	private static final String GUARD = "app-icons";

	private AppIcons() {}

	/** The cell in the sheet (order of tools/icons/apps.html). */
	static int index(DashboardPage p) {
		return switch (p) {
			case HOME -> 0;
			case SHARDS -> 1;
			case MY_SHARDS -> 2;
			case PLANNER -> 3;
			case FUSION -> 4;
			case PROFILE -> 5;
			case HUD -> 6;
			case TOOLS -> 7;
			case SETTINGS -> 8;
			default -> -1;
		};
	}

	/** The page's app icon, {@code size} units square. */
	public static void draw(Canvas c, DashboardPage p, int x, int y, int size) {
		int i = index(p);
		if (i >= 0 && !Guard.disabled(GUARD)) {
			try {
				boolean large = size * c.pixelScale() > 64;
				int cell = large ? 128 : 64;
				c.sprite(large ? LARGE : SMALL, 8 * cell, 2 * cell, (i % 8) * cell, (i / 8) * cell, cell, x, y, size);
				return;
			} catch (Throwable t) {
				Guard.fail(GUARD, t);
			}
		}
		c.round(x, y, size, size, size * 0.28f, 0xFF000000 | p.tint);
		c.icon(p.icon, x + (size - dev.skyattribute.ui.Ui.ICON) / 2f, y + (size - dev.skyattribute.ui.Ui.ICON) / 2f, 1, 0xFFFFFFFF);
	}
}
