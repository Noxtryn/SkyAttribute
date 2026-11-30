package dev.skyattribute.gui.hud;

import dev.skyattribute.SkyAttribute;
import dev.skyattribute.config.Settings;
import dev.skyattribute.data.ShardDb;
import dev.skyattribute.hud.HudBuilder;
import dev.skyattribute.hud.HudPlacement;
import dev.skyattribute.ui.Argb;
import dev.skyattribute.ui.Canvas;
import dev.skyattribute.ui.Palette;
import dev.skyattribute.ui.Typo;
import dev.skyattribute.ui.widget.Ctx;
import dev.skyattribute.util.Guard;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.resources.Identifier;

/**
 * Zeichnet die HUD-Karte im Spiel. Sichtbar nur in SkyBlock, nur mit etwas zu zeigen, nicht bei ausgeblendeter Oberfläche
 * (F1) und nicht im Debug-Bildschirm (F3); bei offenem Chat ja, bei anderen Menüs nach Einstellung. Eigene ganze
 * Pixel-Stufe (Klein/Normal/Groß), Position als Anker plus Anteil. Fehler schalten über Guard nur das HUD ab.
 */
public final class HudRenderer {
	static final long TITLE_MILLIS = 2600;
	private static final Ctx CTX = new Ctx();
	private static final HudCard CARD = new HudCard();
	private static int laidView = -1, laidSettings = -1;
	private static long topAt;

	/** Führung an: Pfeil, Ziel, Entfernung. Sonst im Einfach-Modus die nächste Handlung aus der ersten offenen Zeile. */
	static String topLine(Minecraft mc, HudBuilder.View v) {
		String g = dev.skyattribute.gui.guide.GuideRuntime.hudLine(mc);
		if (!g.isEmpty()) return g;
		if (Settings.get().expertMode) return "";
		String step = HudState.hunt().step(); // volle Falle hier: das ist der nächste Schritt
		if (!step.isEmpty()) return step;
		for (HudBuilder.Row r : v.rows()) if (!r.done()) return "Catch " + (r.need() - r.have()) + " " + r.name();
		return "";
	}
	private static volatile long lastNanos;

	private HudRenderer() {}

	public static void register() {
		HudElementRegistry.addLast(Identifier.fromNamespaceAndPath(SkyAttribute.MOD_ID, "hud"), (g, delta) -> Guard.run(HudState.GUARD, () -> render(g)));
	}

	/** Bildschirm-Pixel je Entwurfs-Einheit des HUD (ganze Pixel, Text bleibt scharf). */
	public static int unit(Minecraft mc) {
		int gui = Math.max(1, (int) Math.round(mc.getWindow().getGuiScale()));
		return switch (Settings.get().hudSize) {
			case Settings.SIZE_SMALL -> Math.max(1, gui - 2);
			case Settings.SIZE_LARGE -> gui;
			default -> Math.max(1, gui - 1);
		};
	}

	public static HudPlacement.Placement placement() {
		Settings s = Settings.get();
		return new HudPlacement.Placement(s.hudAnchorX, s.hudAnchorY, s.hudFx, s.hudFy);
	}

	static boolean visible(Minecraft mc) {
		Settings s = Settings.get();
		if (!s.hudEnabled || mc.player == null || mc.level == null || mc.gui.hud.isHidden() || mc.debugEntries.isOverlayVisible()) return false;
		Screen sc = mc.gui.screen();
		if (sc instanceof HudEditScreen) return false; // zeichnet die Karte selbst
		if (sc != null && !(sc instanceof ChatScreen) && !s.hudInMenus) return false;
		return HudState.inSkyBlock();
	}

	/** Letzte Zeichenzeit in Nanosekunden (0 = nichts gezeichnet). */
	public static long lastNanos() {
		return lastNanos;
	}

	private static void render(GuiGraphicsExtractor g) {
		dev.skyattribute.ui.SkyGlassLook.poll();
		long t0 = System.nanoTime();
		Minecraft mc = Minecraft.getInstance();
		if (!visible(mc)) {
			lastNanos = 0;
			return;
		}
		long now = System.currentTimeMillis();
		HudBuilder.View v = HudState.view();
		dev.skyattribute.hunt.HuntHud hh = HudState.hunt();
		boolean title = HudState.title() != null && now - HudState.titleAt() < TITLE_MILLIS;
		if (v.empty() && hh.empty() && !title) {
			lastNanos = 0;
			return;
		}
		// oberste Zeile höchstens fünf Mal pro Sekunde neu (Pfeil und Entfernung der Führung, nächste Handlung)
		boolean topChanged = false;
		if (now - topAt > 200) {
			topAt = now;
			topChanged = CARD.top(topLine(mc, v));
		}
		if (topChanged || HudState.revision() != laidView || Settings.revision() != laidSettings) {
			CARD.layout(v, HudState.options(), ShardDb.get(), hh);
			laidView = HudState.revision();
			laidSettings = Settings.revision();
		}
		int s = unit(mc);
		int gui = Math.max(1, (int) Math.round(mc.getWindow().getGuiScale()));
		float pose = s / (float) gui;
		int sw = mc.getWindow().getWidth() / s, sh = mc.getWindow().getHeight() / s;
		g.pose().pushMatrix();
		Canvas c = new Canvas(g, s);
		try {
			g.pose().scale(pose, pose);
			CTX.c = c;
			CTX.motion.frame();
			if (!v.empty() || !hh.empty()) {
				int[] p = HudPlacement.position(placement(), sw, sh, CARD.width(), CARD.height());
				CARD.render(CTX, p[0], p[1], Settings.get().hudOpacity, now);
			}
			if (title) drawTitle(c, sw, sh, now);
			c.flush();
		} catch (RuntimeException e) {
			c.unwind();
			throw e;
		} finally {
			g.pose().popMatrix();
		}
		lastNanos = System.nanoTime() - t0;
		dev.skyattribute.gui.SelfTest.hudFrame(lastNanos);
	}

	/** "REGION DONE" / "GOAL DONE" mit Namen, kurz in der Mitte (blendet ein und aus). */
	private static void drawTitle(Canvas c, int sw, int sh, long now) {
		long age = now - HudState.titleAt();
		float a = age < 250 ? age / 250f : age > TITLE_MILLIS - 500 ? Math.max(0, (TITLE_MILLIS - age) / 500f) : 1;
		String t = HudState.title(), sub = HudState.subtitle() == null ? "" : HudState.subtitle();
		int tw = Typo.width(t, Typo.Role.TITLE), uw = Typo.width(sub, Typo.Role.BODY);
		int y = sh / 3;
		c.pushAlpha(a);
		int bw = Math.max(tw, uw) + 24;
		c.round((sw - bw) / 2f, y - 8, bw, 40, 6, Argb.fade(Palette.window() | 0xFF000000, 0.8f));
		c.text(t, (sw - tw) / 2, y, Typo.Role.TITLE, Palette.Status.SUCCESS.color());
		if (!sub.isEmpty()) c.text(sub, (sw - uw) / 2, y + 20, Typo.Role.BODY, Palette.text1());
		c.popAlpha();
	}
}
