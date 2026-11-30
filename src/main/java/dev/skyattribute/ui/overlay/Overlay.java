package dev.skyattribute.ui.overlay;

import dev.skyattribute.ui.Rect;
import dev.skyattribute.ui.widget.Ctx;
import dev.skyattribute.ui.widget.Panel;

/** Etwas in der obersten Ebene (Menü, Dialog). Wird zuletzt gezeichnet und bekommt Eingaben zuerst. */
public abstract class Overlay extends Panel {
	Runnable onClose;
	/** Schlüssel für die Abdunklung (eigene Feder, getrennt vom Einblenden). */
	final Object scrimKey = new Object();

	/** Modal: dunkelt alles dahinter ab und lässt keine Klicks durch. */
	public boolean modal() {
		return false;
	}

	/** Lage bestimmen; {@code screen} = ganzes Fenster, {@code dash} = Dashboard (Entwurfs-Einheiten). */
	public abstract void place(Rect screen, Rect dash);

	/** Einblend-Wert 0..1 (Feder). */
	protected float openT(Ctx x) {
		return x.motion.spring(this, 1f);
	}

	/** Enter in einem Dialog usw. */
	public boolean confirmKey(Ctx x) {
		return false;
	}
}
