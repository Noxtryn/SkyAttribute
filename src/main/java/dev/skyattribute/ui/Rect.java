package dev.skyattribute.ui;

/** Rechteck in Entwurfs-Einheiten (siehe {@link UiScale}). */
public record Rect(int x, int y, int w, int h) {
	public static final Rect ZERO = new Rect(0, 0, 0, 0);

	public int right() {
		return x + w;
	}

	public int bottom() {
		return y + h;
	}

	public int cx() {
		return x + w / 2;
	}

	public int cy() {
		return y + h / 2;
	}

	public boolean empty() {
		return w <= 0 || h <= 0;
	}

	public boolean contains(double px, double py) {
		return px >= x && py >= y && px < x + w && py < y + h;
	}

	public Rect inset(int d) {
		return new Rect(x + d, y + d, Math.max(0, w - 2 * d), Math.max(0, h - 2 * d));
	}

	public Rect inset(int dx, int dy) {
		return new Rect(x + dx, y + dy, Math.max(0, w - 2 * dx), Math.max(0, h - 2 * dy));
	}

	public Rect withX(int nx) {
		return new Rect(nx, y, w, h);
	}

	public Rect withY(int ny) {
		return new Rect(x, ny, w, h);
	}

	public Rect withW(int nw) {
		return new Rect(x, y, Math.max(0, nw), h);
	}

	public Rect withH(int nh) {
		return new Rect(x, y, w, Math.max(0, nh));
	}

	/** Linkes Stück der Breite {@code nw}. */
	public Rect left(int nw) {
		return new Rect(x, y, Math.min(w, Math.max(0, nw)), h);
	}

	/** Rechtes Stück der Breite {@code nw}. */
	public Rect rightPart(int nw) {
		int ww = Math.min(w, Math.max(0, nw));
		return new Rect(right() - ww, y, ww, h);
	}

	public Rect top(int nh) {
		return new Rect(x, y, w, Math.min(h, Math.max(0, nh)));
	}

	public Rect offset(int dx, int dy) {
		return new Rect(x + dx, y + dy, w, h);
	}

	/** Mittig in diesem Rechteck ein Stück der Größe {@code cw} x {@code ch}. */
	public Rect center(int cw, int ch) {
		return new Rect(x + (w - cw) / 2, y + (h - ch) / 2, cw, ch);
	}

	public boolean intersects(Rect o) {
		return o.x < right() && o.right() > x && o.y < bottom() && o.bottom() > y;
	}
}
