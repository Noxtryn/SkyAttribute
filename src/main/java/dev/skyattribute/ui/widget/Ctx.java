package dev.skyattribute.ui.widget;

import dev.skyattribute.ui.Canvas;
import dev.skyattribute.ui.Motion;
import dev.skyattribute.ui.Rect;
import dev.skyattribute.ui.overlay.Overlays;

/** Zustand eines Screens, den alle Bausteine teilen: Zeichenfläche, Bewegung, Maus, Fokus, Ebenen. */
public final class Ctx {
	public final Motion motion = new Motion();
	public final Overlays overlays = new Overlays();

	/** Zeichenfläche des aktuellen Frames. */
	public Canvas c;
	/** Maus in Entwurfs-Einheiten, auf dem Bildschirm (ohne Scroll). */
	public double mouseX = -1, mouseY = -1;

	public Widget hover;
	public Widget pressed;
	public Widget focus;
	/** Sichtbarer Bereich in Inhalts-Koordinaten (vom Scroll-Bereich gesetzt), null = alles. */
	public Rect view;
	/** Scroll-Versatz des Bausteins, der gerade gedrückt wurde (für Ziehen). */
	public double captureDy;
	/** Scroll-Versatz beim Zeichnen (Maus in Inhalts-Koordinaten = mouseY + contentDy). */
	public double contentDy;

	/** Maus in den Koordinaten des gerade gezeichneten Inhalts. */
	public double mx() {
		return mouseX;
	}

	public double my() {
		return mouseY + contentDy;
	}

	private Widget hoverForTooltip;
	private float hoverTime;

	/** Ein Baustein nimmt das Drücken an: er bekommt Ziehen und Loslassen. */
	public void capture(Widget w) {
		pressed = w;
	}

	public void focus(Widget w) {
		if (focus == w) return;
		Widget old = focus;
		focus = w;
		if (old != null) old.focusChanged(this, false);
		if (w != null) w.focusChanged(this, true);
	}

	/** Einmal pro Frame nach dem Hit-Test: Tooltip-Verzögerung mitzählen. */
	public void tickHover() {
		if (hover != hoverForTooltip) {
			hoverForTooltip = hover;
			hoverTime = 0;
		} else {
			hoverTime += motion.dt();
		}
	}

	/** Tooltip des Bausteins unter der Maus, wenn lange genug darauf. */
	public String tooltip() {
		if (hoverForTooltip == null || pressed != null || hoverTime < 0.45f) return null;
		return hoverForTooltip.tooltip;
	}
}
