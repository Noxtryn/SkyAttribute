package dev.skyattribute.ui;

import dev.skyattribute.config.Settings;

import java.util.IdentityHashMap;
import java.util.Map;

/**
 * Bewegung eines Screens: Federn und weiche Übergänge, nach Schlüssel (meist der Baustein selbst, kein Objekt pro Frame).
 * Zeitbasiert: gleich bei 30 und 240 FPS. Effects "off" lässt alles springen.
 */
public final class Motion {
	public enum Level {
		OFF, MINIMAL, FULL
	}

	private final Map<Object, Spring> springs = new IdentityHashMap<>();
	private final Map<Object, float[]> fades = new IdentityHashMap<>();
	private long last = System.nanoTime();
	private float dt = 1 / 60f;
	private boolean animating;

	public static Level level() {
		int fx = SkyGlassLook.fx(); // with SkyGlass its "Effects" count (redesign R2)
		if (fx >= 0) return fx == 0 ? Level.OFF : fx >= 2 ? Level.FULL : Level.MINIMAL;
		return switch (Settings.get().effects) {
			case Settings.FX_OFF -> Level.OFF;
			case Settings.FX_FULL -> Level.FULL;
			default -> Level.MINIMAL;
		};
	}

	public static boolean off() {
		return level() == Level.OFF;
	}

	public static boolean full() {
		return level() == Level.FULL;
	}

	/** Einmal pro Frame aufrufen. */
	public void frame() {
		long now = System.nanoTime();
		dt = Math.min(0.1f, Math.max(0f, (now - last) / 1_000_000_000f));
		last = now;
		animating = false;
	}

	public float dt() {
		return dt;
	}

	/** Lief in diesem Frame noch etwas? */
	public boolean animating() {
		return animating;
	}

	/** Feder von {@code key} Richtung {@code target}; beim ersten Mal startet sie dort. */
	public float spring(Object key, float target) {
		Spring s = springs.get(key);
		if (s == null) {
			s = new Spring(target);
			springs.put(key, s);
		}
		s.target(target);
		float v = off() ? s.snapToTarget() : s.update(dt);
		if (!s.settled()) animating = true;
		return v;
	}

	/** Feder sofort auf {@code value} setzen (z. B. Startpunkt einer Einblendung). */
	public void snap(Object key, float value) {
		Spring s = springs.get(key);
		if (s == null) springs.put(key, new Spring(value));
		else s.snap(value);
	}

	/** Weicher Übergang 0..1 Richtung an/aus ({@code speed} pro Sekunde; Hover etwa 10). */
	public float fade(Object key, boolean on, float speed) {
		float[] v = fades.get(key);
		if (v == null) {
			v = new float[] {on ? 1f : 0f};
			fades.put(key, v);
			return v[0];
		}
		float t = on ? 1f : 0f;
		if (off()) v[0] = t;
		else if (v[0] != t) {
			v[0] = on ? Math.min(1f, v[0] + dt * speed) : Math.max(0f, v[0] - dt * speed);
			animating = true;
		}
		return v[0];
	}

	/** Alles vergessen (z. B. nach Neuaufbau eines Seiteninhalts). */
	public void clear() {
		springs.clear();
		fades.clear();
	}

	/** Kritisch gedämpfte Feder (kein Überschwingen, etwa 0,3 s). */
	public static final class Spring {
		private static final float K = 180f, D = 2f * (float) Math.sqrt(K);
		private float value, velocity, target;

		Spring(float start) {
			value = target = start;
		}

		void target(float t) {
			target = t;
		}

		void snap(float v) {
			value = target = v;
			velocity = 0;
		}

		float snapToTarget() {
			snap(target);
			return value;
		}

		boolean settled() {
			return value == target && velocity == 0;
		}

		float update(float dt) {
			if (settled()) return value;
			float left = dt;
			while (left > 0) { // feste kleine Schritte: stabil auch bei langsamen Frames
				float h = Math.min(left, 1 / 240f);
				velocity += (K * (target - value) - D * velocity) * h;
				value += velocity * h;
				left -= h;
			}
			if (Math.abs(target - value) < 0.001f && Math.abs(velocity) < 0.01f) snap(target);
			return value;
		}
	}
}
