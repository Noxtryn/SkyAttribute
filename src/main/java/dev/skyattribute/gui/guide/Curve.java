package dev.skyattribute.gui.guide;

// Übernommen aus SkyGlass (dev.skyglass.nav.Curve, MIT, gleicher Autor; Freigabe Phase 12). Kurve unverändert bis auf das Paket.

import java.util.ArrayList;
import java.util.List;
import net.minecraft.world.phys.Vec3;

/**
 * Turns the corner points of a path into a smooth curve: a centripetal Catmull-Rom spline through them, sampled every quarter block, so
 * the line bends through corners instead of kinking; and a cubic Bezier that leads from where you stand into the curve, tangent to it, so
 * the line starts at your feet and swings into the route.
 */
final class Curve {
	private Curve() {
	}

	static final double STEP = 0.25;

	static List<Vec3> spline(List<Vec3> pts) {
		List<Vec3> out = new ArrayList<>();
		if (pts.size() < 2) {
			out.addAll(pts);
			return out;
		}
		for (int i = 0; i < pts.size() - 1; i++) {
			Vec3 p0 = pts.get(Math.max(0, i - 1)), p1 = pts.get(i), p2 = pts.get(i + 1), p3 = pts.get(Math.min(pts.size() - 1, i + 2));
			double len = p1.distanceTo(p2);
			int n = Math.max(1, (int) Math.ceil(len / STEP));
			for (int k = 0; k < n; k++) out.add(centripetal(p0, p1, p2, p3, k / (double) n));
		}
		out.add(pts.get(pts.size() - 1));
		return out;
	}

	/** Centripetal Catmull-Rom (alpha 0.5): no loops or overshoot at sharp corners. */
	private static Vec3 centripetal(Vec3 p0, Vec3 p1, Vec3 p2, Vec3 p3, double u) {
		double t0 = 0;
		double t1 = t0 + Math.sqrt(Math.max(1e-4, p0.distanceTo(p1)));
		double t2 = t1 + Math.sqrt(Math.max(1e-4, p1.distanceTo(p2)));
		double t3 = t2 + Math.sqrt(Math.max(1e-4, p2.distanceTo(p3)));
		double t = t1 + (t2 - t1) * u;
		Vec3 a1 = lerp(p0, p1, (t - t0) / (t1 - t0));
		Vec3 a2 = lerp(p1, p2, (t - t1) / (t2 - t1));
		Vec3 a3 = lerp(p2, p3, (t - t2) / (t3 - t2));
		Vec3 b1 = lerp(a1, a2, (t - t0) / (t2 - t0));
		Vec3 b2 = lerp(a2, a3, (t - t1) / (t3 - t1));
		return lerp(b1, b2, (t - t1) / (t2 - t1));
	}

	private static Vec3 lerp(Vec3 a, Vec3 b, double t) {
		return new Vec3(a.x + (b.x - a.x) * t, a.y + (b.y - a.y) * t, a.z + (b.z - a.z) * t);
	}

	/** A cubic Bezier from {@code from} (leaving in {@code dir}) to {@code to} (arriving along {@code tangent}). */
	static List<Vec3> leadIn(Vec3 from, Vec3 dir, Vec3 to, Vec3 tangent) {
		double d = from.distanceTo(to);
		Vec3 c1 = from.add(dir.scale(d * 0.4));
		Vec3 c2 = to.subtract(tangent.scale(d * 0.4));
		int n = Math.max(2, (int) Math.ceil(d / STEP));
		List<Vec3> out = new ArrayList<>(n + 1);
		for (int i = 0; i <= n; i++) {
			double t = i / (double) n, u = 1 - t;
			out.add(from.scale(u * u * u).add(c1.scale(3 * u * u * t)).add(c2.scale(3 * u * t * t)).add(to.scale(t * t * t)));
		}
		return out;
	}
}
