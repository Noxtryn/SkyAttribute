package dev.skyattribute.util;

import dev.skyattribute.SkyAttribute;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Absicherung, weil vieles ungetestet ist: Ein Fehler in einem Teil (Zeichnen, Tick, Taste) wird abgefangen,
 * einmal ins Log geschrieben und der Teil wird bis zum Neustart abgeschaltet. Das Spiel läuft weiter.
 */
public final class Guard {
	private static final Set<String> DISABLED = ConcurrentHashMap.newKeySet();
	/** Abgefangene Fehler in Reihenfolge (Teil: Fehler), für den Selbsttest. */
	private static final java.util.List<String> FAILURES = java.util.Collections.synchronizedList(new java.util.ArrayList<>());

	public static java.util.List<String> failures() {
		synchronized (FAILURES) {
			return java.util.List.copyOf(FAILURES);
		}
	}

	/** Fehler nur vermerken (ohne abzuschalten), z. B. wenn ein Teil selbst weiterläuft. */
	public static void note(String part, Throwable t) {
		FAILURES.add(part + ": " + describe(t));
	}

	private static String describe(Throwable t) {
		StackTraceElement[] st = t.getStackTrace();
		String where = "";
		for (StackTraceElement e : st) {
			if (e.getClassName().startsWith("dev.skyattribute")) {
				where = " at " + e.getClassName().substring(e.getClassName().lastIndexOf('.') + 1) + "." + e.getMethodName() + ":" + e.getLineNumber();
				break;
			}
		}
		return t.getClass().getSimpleName() + (t.getMessage() != null ? " (" + t.getMessage() + ")" : "") + where;
	}

	private Guard() {}

	public static boolean disabled(String part) {
		return DISABLED.contains(part);
	}

	/** Führt {@code r} aus, solange {@code part} nicht abgeschaltet ist. Gibt false zurück, wenn es fehlschlug oder aus ist. */
	public static boolean run(String part, Runnable r) {
		if (DISABLED.contains(part)) return false;
		try {
			r.run();
			return true;
		} catch (Throwable t) {
			fail(part, t);
			return false;
		}
	}

	/** Schaltet {@code part} ab und loggt den Fehler genau einmal. */
	public static void fail(String part, Throwable t) {
		if (t instanceof VirtualMachineError vm && !(t instanceof StackOverflowError)) throw vm;
		if (DISABLED.add(part)) {
			FAILURES.add(part + ": " + describe(t));
			SkyAttribute.LOG.error("SkyAttribute: '{}' failed and is switched off until restart", part, t);
		}
	}
}
