package dev.skyattribute.guide;

/** Ein Punkt in der Welt (ohne Minecraft-Klassen, für Tests). */
public record Pos(double x, double y, double z) {
	public double dist(Pos o) {
		return Math.sqrt(dist2(o));
	}

	public double dist2(Pos o) {
		double dx = x - o.x, dy = y - o.y, dz = z - o.z;
		return dx * dx + dy * dy + dz * dz;
	}
}
