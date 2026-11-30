package dev.skyattribute.gui.page;

import dev.skyattribute.ui.widget.Ctx;
import dev.skyattribute.ui.widget.Panel;

/**
 * Eine Seite im Hauptfenster. Sie bekommt in {@link #bounds} ihre Breite (und die sichtbare Höhe), legt in
 * {@link #layout} ihre Bausteine an und meldet mit {@link #contentHeight} ihre Gesamthöhe. Ist sie höher als das
 * Hauptfenster, scrollt der Rahmen weich. Seiten benutzen nur Bausteine aus {@code dev.skyattribute.ui}.
 */
public abstract class Page extends Panel {
	protected final Ctx ctx;
	protected int contentHeight;
	private boolean layoutRequested;

	protected Page(Ctx ctx) {
		this.ctx = ctx;
	}

	public int contentHeight() {
		return contentHeight;
	}

	/** Untertitel unter dem Seitentitel in der Kopfzeile (null = keiner). */
	public String subtitle() {
		return null;
	}

	/** Aufruf, wenn die Seite gezeigt wird (z. B. Scroll zurücksetzen). */
	public void shown() {}

	/** Argument der Navigation (z. B. Shard-ID); Standard: ignoriert. */
	public void open(String arg) {}

	/** Selbsttest-Schritt, den nur die Seite kennt (z. B. "stat:Hunting Fortune"). false = unbekannt. */
	public boolean selfTest(String step) {
		return false;
	}

	/** Titel in der Kopfzeile (null = Name der Seite). */
	public String title() {
		return null;
	}

	/** Inhalt hat sich geändert: der Rahmen legt die Seite im nächsten Frame neu an (auch die Scroll-Höhe). */
	protected void requestLayout() {
		layoutRequested = true;
	}

	public boolean takeLayoutRequest() {
		boolean r = layoutRequested;
		layoutRequested = false;
		return r;
	}
}
