package dev.skyattribute.ui.widget;

import dev.skyattribute.ui.Rect;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;

/**
 * Grundbaustein. Die Lage ({@link #bounds}) wird nur beim Layout gesetzt (Öffnen, Größenänderung, Inhaltswechsel);
 * {@link #render} zeichnet nur noch. Koordinaten in Entwurfs-Einheiten.
 */
public abstract class Widget {
	/** Für die Galerie: einen Zustand dauerhaft anzeigen. */
	public enum Forced {
		HOVER, PRESSED, FOCUSED
	}

	protected Rect b = Rect.ZERO;
	public boolean visible = true;
	public boolean enabled = true;
	public String tooltip;
	public Forced forced;

	/** Setzt die Lage und baut das innere Layout (Textbreiten usw.) neu. */
	public Widget bounds(Rect r) {
		b = r;
		layout();
		return this;
	}

	public Rect bounds() {
		return b;
	}

	/** Inneres Layout; nur nach Lage- oder Inhaltsänderung. */
	protected void layout() {}

	/** Bevorzugte Breite (für automatisch breite Knöpfe usw.). */
	public int preferredWidth() {
		return b.w();
	}

	public int preferredHeight() {
		return b.h();
	}

	public abstract void render(Ctx x);

	/** Reagiert auf Maus (bekommt Hover, Klicks, Tooltip). */
	public boolean interactive() {
		return false;
	}

	/** Oberster interaktiver Baustein unter dem Punkt. */
	public Widget hit(double mx, double my) {
		return visible && interactive() && b.contains(mx, my) ? this : null;
	}

	public boolean mouseDown(Ctx x, double mx, double my, int button) {
		return false;
	}

	/** Nur an den Baustein, der das Drücken angenommen hat ({@link Ctx#capture}). */
	public void mouseUp(Ctx x, double mx, double my, int button) {}

	public void mouseDrag(Ctx x, double mx, double my) {}

	public boolean scroll(Ctx x, double mx, double my, double amount) {
		return false;
	}

	public boolean key(Ctx x, KeyEvent e) {
		return false;
	}

	public boolean chars(Ctx x, CharacterEvent e) {
		return false;
	}

	public boolean focusable() {
		return false;
	}

	public void focusChanged(Ctx x, boolean focused) {}

	// --- Hilfen für Zustände ---

	protected boolean hovered(Ctx x) {
		return forced == Forced.HOVER || (enabled && x.hover == this);
	}

	protected boolean pressed(Ctx x) {
		return forced == Forced.PRESSED || (enabled && x.pressed == this && x.hover == this);
	}

	protected boolean focused(Ctx x) {
		return forced == Forced.FOCUSED || x.focus == this;
	}

	/** Weicher Hover-Wert 0..1. */
	protected float hoverT(Ctx x) {
		return x.motion.fade(this, hovered(x) || pressed(x), 12f);
	}

	/** Alpha-Faktor für abgeschaltete Bausteine. */
	protected float enabledAlpha() {
		return enabled ? 1f : 0.4f;
	}
}
