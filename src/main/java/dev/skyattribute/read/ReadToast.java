package dev.skyattribute.read;

import dev.skyattribute.SkyAttribute;
import dev.skyattribute.config.Settings;
import dev.skyattribute.util.Guard;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;

/** Kleiner Hinweis oben rechts im Spiel, wenn ein Menü gelesen wurde (3 s, abschaltbar in Settings › General). */
public final class ReadToast {
	private static final long SHOW_NANOS = 3_000_000_000L;
	private static volatile String text;
	private static volatile long since;

	private ReadToast() {}

	public static void show(String t) {
		if (!Settings.get().readToasts) return;
		text = t;
		since = System.nanoTime();
	}

	/** Hinweis mit eigener Einstellung (z. B. "You can fuse 12 × Newt"): unabhängig von "Notice when a menu is read". */
	public static void hint(String t) {
		text = t;
		since = System.nanoTime();
	}

	/** Zuletzt gezeigter Text (Selbsttest). */
	public static String last() {
		return text;
	}

	public static void register() {
		HudElementRegistry.addLast(Identifier.fromNamespaceAndPath(SkyAttribute.MOD_ID, "read_toast"), (g, delta) -> {
			String t = text;
			if (t == null) return;
			long age = System.nanoTime() - since;
			if (age > SHOW_NANOS) {
				text = null;
				return;
			}
			Guard.run("read-toast", () -> {
				var font = Minecraft.getInstance().font;
				float a = age > SHOW_NANOS - 400_000_000L ? (SHOW_NANOS - age) / 400_000_000f : 1f;
				int alpha = Math.max(8, (int) (a * 255));
				int w = font.width(t) + 10;
				int x = g.guiWidth() - w - 4, y = 14;
				g.fill(x, y, x + w, y + 14, (Math.min(alpha, 200) << 24) | 0x101820);
				g.fill(x, y, x + 2, y + 14, (alpha << 24) | 0x40C8E0);
				g.text(font, t, x + 6, y + 3, (alpha << 24) | 0xFFFFFF, false);
			});
		});
	}
}
