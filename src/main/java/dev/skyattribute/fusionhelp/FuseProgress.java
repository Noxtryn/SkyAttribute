package dev.skyattribute.fusionhelp;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Was der Helfer je Schritt gezählt hat. Wird je SkyBlock-Profil und Plan gespeichert ({@code config.FusionStore}), damit
 * ein unterbrochener Schritt später an derselben Stelle weitergeht. Die Zutaten stehen mit drin, damit ein fertiger
 * Schritt auch dann noch "Target reached" zeigt, wenn der Plan ihn nicht mehr enthält.
 */
public final class FuseProgress {
	/** Ein Schritt. */
	public static final class Rec {
		public String a = "", b = "", result = "";
		public int aPer, bPer, outPer;
		/** Gezählte Fusionen dieser Runde. */
		public int done;
		/** Ziel erreicht (dann sperrt der Helfer "Bestätigen"). */
		public boolean reached;
		/** Hinweis "You can fuse …" schon gezeigt. */
		public boolean hinted;
		public long updated;

		public Rec copy() {
			Rec r = new Rec();
			r.a = a;
			r.b = b;
			r.result = result;
			r.aPer = aPer;
			r.bPer = bPer;
			r.outPer = outPer;
			r.done = done;
			r.reached = reached;
			r.hinted = hinted;
			r.updated = updated;
			return r;
		}
	}

	public final Map<String, Rec> steps = new LinkedHashMap<>();
	/** Zählt jede Änderung (Speichern nur bei Änderung). */
	public int revision;

	public Rec get(String key) {
		return steps.get(key);
	}

	public int done(String key) {
		Rec r = steps.get(key);
		return r == null ? 0 : r.done;
	}

	/** Eintrag holen oder anlegen; die Zutaten werden aus dem Schritt übernommen. */
	public Rec of(FuseStep s, long now) {
		Rec r = steps.computeIfAbsent(s.key(), k -> new Rec());
		r.a = s.a().id();
		r.b = s.b().id();
		r.result = s.result().id();
		r.aPer = s.aPer();
		r.bPer = s.bPer();
		r.outPer = s.outPer();
		if (r.updated == 0) r.updated = now;
		return r;
	}

	/** Alte Einträge vergessen (nichts mehr gezählt seit {@code maxAge}). */
	public void prune(long now, long maxAge) {
		if (steps.values().removeIf(r -> now - r.updated > maxAge)) revision++;
	}

	public FuseProgress copy() {
		FuseProgress p = new FuseProgress();
		steps.forEach((k, v) -> p.steps.put(k, v.copy()));
		p.revision = revision;
		return p;
	}
}
