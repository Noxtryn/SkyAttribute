package dev.skyattribute.ui;

import com.mojang.blaze3d.platform.Window;
import dev.skyattribute.config.Settings;

/**
 * Eigene Größe des Dashboards, unabhängig von der GUI-Skalierung von Minecraft.
 * Eine Entwurfs-Einheit = {@link #s} ganze Bildschirmpixel. {@code s} ist die größte Stufe, bei der die Mindestgröße
 * (640 x 380 plus Rand) noch ins Fenster passt; Klein/Groß verschiebt sie um eins. So sieht das Dashboard bei GUI-Skalierung
 * 2, 3 und 4 gleich aus und Text bleibt scharf (ganze Pixel pro Schriftpixel).
 *
 * @param s        Bildschirmpixel pro Entwurfs-Einheit (>= 1)
 * @param guiScale GUI-Skalierung von Minecraft
 * @param designW  Fensterbreite in Entwurfs-Einheiten
 * @param designH  Fensterhöhe in Entwurfs-Einheiten
 * @param dash     Rechteck des Dashboards in Entwurfs-Einheiten (mittig)
 */
public record UiScale(int s, int guiScale, int designW, int designH, Rect dash) {

	/** Selbsttest: das Dashboard in der Mindestgröße (640 x 380) zeigen, egal wie groß das Fenster ist. */
	public static volatile boolean forceMin;

	public static UiScale compute(Window win) {
		int physW = Math.max(1, win.getWidth());
		int physH = Math.max(1, win.getHeight());
		int gui = Math.max(1, win.getGuiScale());
		int fit = Math.max(1, Math.min(physW / (Ui.MIN_W + 2 * Ui.MARGIN), physH / (Ui.MIN_H + 2 * Ui.MARGIN)));
		int s = switch (Settings.get().size) {
			case Settings.SIZE_SMALL -> Math.max(1, fit - 1);
			// Groß nur, wenn danach noch ein brauchbares Dashboard (etwa 480 x 300) passt
			case Settings.SIZE_LARGE -> (physW / (fit + 1) >= 480 + 2 * Ui.MARGIN && physH / (fit + 1) >= 300 + 2 * Ui.MARGIN) ? fit + 1 : fit;
			default -> fit;
		};
		int dw = physW / s, dh = physH / s;
		int w = Math.min(Ui.MAX_W, dw - 2 * Ui.MARGIN);
		int h = Math.min(Ui.MAX_H, dh - 2 * Ui.MARGIN);
		if (w < Ui.MIN_W) w = Math.min(Ui.MIN_W, dw - 8); // sehr kleines Fenster: Rand opfern
		if (h < Ui.MIN_H) h = Math.min(Ui.MIN_H, dh - 8);
		if (forceMin) {
			w = Math.min(Ui.MIN_W, dw - 8);
			h = Math.min(Ui.MIN_H, dh - 8);
		}
		w = Math.max(1, w);
		h = Math.max(1, h);
		Rect dash = new Rect((dw - w) / 2, (dh - h) / 2, w, h);
		return new UiScale(s, gui, dw, dh, dash);
	}

	/** Faktor von Entwurfs-Einheiten zu GUI-Koordinaten (für die Pose). */
	public float poseScale() {
		return (float) s / guiScale;
	}

	/** GUI-Koordinate (wie Minecraft sie liefert) in Entwurfs-Einheiten. */
	public double toDesign(double gui) {
		return gui * guiScale / s;
	}
}
