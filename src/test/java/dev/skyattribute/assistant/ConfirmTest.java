package dev.skyattribute.assistant;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import org.junit.jupiter.api.Test;

/** Typed yes / no / undo for a waiting change (rc.6). */
class ConfirmTest {
	@Test
	void yesNoUndo() {
		for (String s : new String[] {"yes", "Ja", "ja!", "mach das", "Mach es.", "apply", "übernehmen", "jo", "do it"}) assertEquals(Confirm.Kind.YES, Confirm.of(s, true), s);
		for (String s : new String[] {"no", "Nein", "nein.", "abbrechen", "cancel", "lass es", "nope"}) assertEquals(Confirm.Kind.NO, Confirm.of(s, true), s);
		for (String s : new String[] {"undo", "Rückgängig", "rueckgaengig", "mach das rückgängig", "zurück"}) assertEquals(Confirm.Kind.UNDO, Confirm.of(s, false), s);
	}

	@Test
	void okIsYesOnlyWhileAChangeWaits() {
		assertEquals(Confirm.Kind.YES, Confirm.of("ok", true));
		assertEquals(Confirm.Kind.YES, Confirm.of("passt", true));
		assertNull(Confirm.of("ok", false), "otherwise a thank-you, the assistant answers it");
		assertNull(Confirm.of("passt", false));
	}

	@Test
	void questionsAreNotConfirmations() {
		assertNull(Confirm.of("yes I want max hunter fortune", true));
		assertNull(Confirm.of("ja aber was kostet das", true));
		assertNull(Confirm.of("what should I do now", true));
		assertNull(Confirm.of("", true));
		assertNull(Confirm.of(null, true));
	}
}
