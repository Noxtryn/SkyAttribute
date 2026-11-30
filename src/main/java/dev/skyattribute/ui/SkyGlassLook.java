package dev.skyattribute.ui;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;

/**
 * The look from SkyGlass (redesign R2, 30.11.2026): when SkyGlass is installed, accent, glass density, tint and effects come from its
 * settings and follow them at once. Read by reflection from {@code dev.skyglass.api.Look} (static methods), so SkyAttribute needs SkyGlass
 * neither to build nor to run; without it the own settings count as before.
 * <p>
 * Per frame only {@link #poll()}: at most every 250 ms one call of {@code version()}; on a new number the palette is built anew.
 */
public final class SkyGlassLook {
	private SkyGlassLook() {}

	private static final MethodHandle VERSION, ACCENT, TINT, OPACITY, FX;
	private static int seen = Integer.MIN_VALUE;
	/** SkyGlass's effects as of the last change (read in {@link #poll()}, not per call: {@link Motion#level()} runs often). */
	private static int fx = -1;
	private static long nextCheck;

	static {
		MethodHandle v = null, a = null, t = null, o = null, f = null;
		try {
			Class<?> c = Class.forName("dev.skyglass.api.Look");
			MethodHandles.Lookup l = MethodHandles.publicLookup();
			v = l.findStatic(c, "version", MethodType.methodType(int.class));
			a = l.findStatic(c, "accent", MethodType.methodType(int.class));
			t = optional(l, c, "tint", int.class);
			o = optional(l, c, "opacity", float.class);
			f = optional(l, c, "fx", int.class);
		} catch (Throwable e) {
			v = null;
		}
		VERSION = v;
		ACCENT = v == null ? null : a;
		TINT = v == null ? null : t;
		OPACITY = v == null ? null : o;
		FX = v == null ? null : f;
	}

	private static MethodHandle optional(MethodHandles.Lookup l, Class<?> c, String name, Class<?> type) {
		try {
			return l.findStatic(c, name, MethodType.methodType(type));
		} catch (Throwable e) {
			return null;
		}
	}

	/** Is SkyGlass there with its look? */
	public static boolean present() {
		return VERSION != null;
	}

	/** Call once per frame (dashboard, HUD): when SkyGlass's look changed, the colours follow. Cheap: one check every 250 ms. */
	public static void poll() {
		if (VERSION == null) return;
		long now = System.currentTimeMillis();
		if (now < nextCheck) return;
		nextCheck = now + 250;
		int v = call(VERSION, 0);
		if (v != seen) {
			seen = v;
			fx = FX == null ? -1 : call(FX, -1);
			Palette.rebuild();
		}
	}

	/** SkyGlass's accent (RGB), or -1. */
	static int accent() {
		if (ACCENT == null) return -1;
		try {
			return ((int) ACCENT.invokeExact()) & 0xFFFFFF;
		} catch (Throwable e) {
			return -1;
		}
	}

	/** SkyGlass's glass tint (ARGB), or 0. */
	static int tint() {
		return TINT == null ? 0 : call(TINT, 0);
	}

	/** SkyGlass's glass density 0..1, or -1. */
	static float opacity() {
		if (OPACITY == null) return -1;
		try {
			return Math.max(0f, Math.min(1f, (float) OPACITY.invokeExact()));
		} catch (Throwable e) {
			return -1;
		}
	}

	/** SkyGlass's effects: 0 off, 1 minimal, 2 full; -1 when unknown. */
	static int fx() {
		return fx;
	}

	private static int call(MethodHandle h, int fallback) {
		try {
			return (int) h.invokeExact();
		} catch (Throwable e) {
			return fallback;
		}
	}

	/**
	 * The glass theme in SkyGlass's density and tint: the window and the side column get SkyGlass's tint mixed in and their alpha from
	 * its opacity; everything else stays Glass.
	 */
	static Theme glass(Theme base) {
		float o = opacity();
		int tint = tint();
		if (o < 0 && tint == 0) return base;
		int windowA = o < 0 ? (base.window() >>> 24) : Math.round(120 + o * 125);
		int sideA = o < 0 ? (base.side() >>> 24) : Math.round(48 + o * 80);
		int window = tint == 0 ? base.window() : Argb.mix(base.window(), 0xFF000000 | tint, 0.35f);
		int side = tint == 0 ? base.side() : Argb.mix(base.side(), 0xFF000000 | tint, 0.25f);
		return base.withGlass(Argb.of(windowA, window), Argb.of(sideA, side));
	}
}
