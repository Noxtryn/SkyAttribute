package dev.skyattribute.gui.guide;

import dev.skyattribute.config.Settings;
import dev.skyattribute.ui.Palette;
import dev.skyattribute.util.Guard;
import net.minecraft.client.Minecraft;
import net.minecraft.gizmos.GizmoStyle;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.gizmos.TextGizmo;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/**
 * Zeichnet die Führung in die Welt (einmal je Bild, über GameRendererMixin, solange Minecraft Gizmos sammelt): den Umriss
 * markierter Mobs in der Akzentfarbe (mit Tiefe, also nicht durch Wände), den Weg als Linie bis 96 Blöcke voraus, und am Ziel
 * Name und Entfernung. Gerechnet wird hier nichts Neues; der Weg liegt fertig in {@link GuideRuntime}.
 */
public final class GuideRender {
	static final double AHEAD = 96;
	private static long lastNanos, maxNanos;

	private GuideRender() {}

	public static void emit() {
		dev.skyattribute.gui.Soak.frame();
		Guard.run(GuideRuntime.GUARD, GuideRender::draw);
	}

	public static long lastNanos() {
		return lastNanos;
	}

	public static long maxNanos() {
		return maxNanos;
	}

	public static void resetStats() {
		maxNanos = 0;
	}

	private static void draw() {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null || mc.level == null) return;
		long t0 = System.nanoTime();
		Settings st = Settings.get();
		int accent = 0xFF000000 | (Palette.accent() & 0xFFFFFF);
		float pt = mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
		if (st.guideMarks && !GuideRuntime.marked().isEmpty()) {
			for (var en : GuideRuntime.marked().int2ObjectEntrySet()) {
				Entity e = mc.level.getEntity(en.getIntKey());
				if (e == null || !e.isAlive()) continue;
				AABB box = e.getBoundingBox().move(Mth.lerp(pt, e.xo, e.getX()) - e.getX(), Mth.lerp(pt, e.yo, e.getY()) - e.getY(),
						Mth.lerp(pt, e.zo, e.getZ()) - e.getZ());
				Gizmos.cuboid(box.inflate(0.06), GizmoStyle.stroke(accent, 3f)); // mit Tiefe: nicht durch Wände
			}
		}
		if (GuideRuntime.on()) {
			List<Vec3> path = GuideRuntime.path();
			Vec3 me = mc.player.getPosition(pt);
			if (st.guideLine && path.size() >= 2) {
				int start = 0;
				double bd = Double.MAX_VALUE;
				for (int i = 0; i < path.size(); i += 4) {
					double d = path.get(i).distanceToSqr(me);
					if (d < bd) {
						bd = d;
						start = i;
					}
				}
				double walked = 0;
				for (int k = start; k + 1 < path.size() && walked < AHEAD; k++) {
					Vec3 a = path.get(k), b = path.get(k + 1);
					Gizmos.line(a.add(0, 0.1, 0), b.add(0, 0.1, 0), accent, 5f);
					walked += a.distanceTo(b);
				}
			}
			Vec3 t = GuideRuntime.targetPos(mc);
			if (t != null) {
				var c = GuideRuntime.choice();
				String name = c.target() == null ? c.label() : c.target().shard().name();
				Gizmos.billboardText(name + " (" + Math.round(me.distanceTo(t)) + "m)", t.add(0, 2.2, 0),
						TextGizmo.Style.forColorAndCentered(accent).withScale(0.6f)).setAlwaysOnTop();
			}
		}
		lastNanos = System.nanoTime() - t0;
		maxNanos = Math.max(maxNanos, lastNanos);
	}
}
