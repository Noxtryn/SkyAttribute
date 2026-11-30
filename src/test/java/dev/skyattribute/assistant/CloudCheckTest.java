package dev.skyattribute.assistant;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Phase 15: cloudCheck gilt ab 8 von 10 Sätzen als bestanden (Exit-Code 0, "Result: ok"); was das Modell verfehlt, beantworten die Regeln. */
class CloudCheckTest {
	@Test
	void eightOfTenIsOk() {
		assertTrue(CloudCheck.passed(10, 10));
		assertTrue(CloudCheck.passed(9, 10));
		assertTrue(CloudCheck.passed(8, 10));
		assertFalse(CloudCheck.passed(7, 10));
		assertTrue(CloudCheck.passed(4, 5));
		assertFalse(CloudCheck.passed(3, 5));
		assertFalse(CloudCheck.passed(0, 0), "no sentences, no result");
	}
}
