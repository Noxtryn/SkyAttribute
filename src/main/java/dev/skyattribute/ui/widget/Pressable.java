package dev.skyattribute.ui.widget;

/** Baustein, der auf einen Klick reagiert (Drücken und Loslassen über ihm). */
public abstract class Pressable extends Widget {
	protected Runnable onClick;

	public Pressable onClick(Runnable r) {
		onClick = r;
		return this;
	}

	@Override
	public boolean interactive() {
		return true;
	}

	@Override
	public boolean mouseDown(Ctx x, double mx, double my, int button) {
		if (!enabled || button != 0) return false;
		x.capture(this);
		if (focusable()) x.focus(this);
		return true;
	}

	@Override
	public void mouseUp(Ctx x, double mx, double my, int button) {
		if (enabled && b.contains(mx, my)) click(x);
	}

	/** Wie ein Klick (Selbsttest; nur im eigenen Dashboard). */
	public void press(Ctx x) {
		if (enabled) click(x);
	}

	protected void click(Ctx x) {
		if (onClick != null) onClick.run();
	}
}
