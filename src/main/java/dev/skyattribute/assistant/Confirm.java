package dev.skyattribute.assistant;

import java.util.Locale;
import java.util.Set;

/**
 * Typed answers to a proposed change (since rc.6, like SkyForge): "yes / ja / mach das / apply" takes the last change that waits for
 * Apply, "no / nein / abbrechen" drops it, "undo / rückgängig" undoes the last applied one. Only these short sentences, whole - "ok" and
 * "passt" count as yes only while a change waits (otherwise they stay a thank-you). No Minecraft, tested.
 */
public final class Confirm {
	private Confirm() {}

	public enum Kind {YES, NO, UNDO}

	private static final Set<String> YES = Set.of("yes", "y", "yep", "yeah", "sure", "apply", "do it", "go", "go ahead", "ja", "jo", "jep", "jap",
			"mach", "mach das", "mach es", "machs", "mach's", "übernehmen", "uebernehmen", "übernimm", "anwenden", "los");
	/** Yes only while a change waits (otherwise a thank-you or an "okay"). */
	private static final Set<String> SOFT_YES = Set.of("ok", "okay", "okey", "passt", "gut", "alles klar", "klar", "fine", "good");
	private static final Set<String> NO = Set.of("no", "n", "nope", "nah", "cancel", "don't", "dont", "nein", "nee", "nö", "abbrechen", "lass",
			"lass es", "lieber nicht", "nicht");
	private static final Set<String> UNDO = Set.of("undo", "undo that", "undo it", "revert", "rückgängig", "rueckgaengig", "mach das rückgängig",
			"mach es rückgängig", "mach rückgängig", "zurück", "zuruck", "zurücknehmen");

	/** What a typed sentence means for a waiting change; null when it is something else. {@code waiting}: a change waits for Apply. */
	public static Kind of(String text, boolean waiting) {
		if (text == null) return null;
		String t = text.toLowerCase(Locale.ROOT).replaceAll("[!.?,]+", " ").replaceAll("\\s+", " ").strip();
		if (t.isEmpty()) return null;
		if (UNDO.contains(t)) return Kind.UNDO;
		if (YES.contains(t) || waiting && SOFT_YES.contains(t)) return Kind.YES;
		if (NO.contains(t)) return Kind.NO;
		return null;
	}
}
