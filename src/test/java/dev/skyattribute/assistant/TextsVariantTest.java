package dev.skyattribute.assistant;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Phase 16: Die Sätze der Mod wechseln ab (mehrere Formulierungen je Fall, beide Sprachen), statt dass ein zweiter Modell-Aufruf sie
 * schreibt. Tests und Benches sehen immer die erste Formulierung (die alte).
 */
class TextsVariantTest {
	private static final Pattern PH = Pattern.compile("%s");

	@AfterEach
	void off() {
		Texts.vary(false);
		Texts.resetTurns();
	}

	private static int count(String s) {
		Matcher m = PH.matcher(s);
		int n = 0;
		while (m.find()) n++;
		return n;
	}

	@Test
	void everyVariantIsCompleteInBothLanguages() {
		assertTrue(Texts.varied().size() >= 25, "enough cases vary: " + Texts.varied().size());
		for (String k : Texts.varied()) {
			String[][] a = Texts.alternatives(k);
			assertNotNull(a, k);
			assertEquals(a[0].length, a[1].length, "same number in both languages: " + k);
			assertTrue(a[0].length >= 2, k);
			String[] base = Texts.raw(k);
			assertEquals(base[0], a[0][0], "the first phrasing is the old one: " + k);
			assertEquals(base[1], a[1][0], k);
			for (int lang = 0; lang < 2; lang++) {
				Set<String> seen = new HashSet<>();
				for (String v : a[lang]) {
					assertFalse(v.isBlank(), k);
					assertEquals(count(base[lang]), count(v), "same placeholders: " + k + " / " + v);
					assertTrue(seen.add(v), "no phrasing twice: " + k + " / " + v);
				}
			}
		}
	}

	@Test
	void offMeansAlwaysTheFirstPhrasing() {
		for (int i = 0; i < 4; i++) assertEquals(Texts.raw("thanks")[1], Texts.t(Lang.DE, "thanks"));
		assertEquals("Wo es Newt gibt:", Texts.t(Lang.DE, "where.title", "Newt"));
	}

	@Test
	void onMeansTurnByTurnInTheConversationLanguage() {
		Texts.vary(true);
		String[][] a = Texts.alternatives("where.title");
		Set<String> de = new HashSet<>();
		for (int i = 0; i < a[1].length; i++) de.add(Texts.t(Lang.DE, "where.title", "Newt"));
		assertEquals(a[1].length, de.size(), "every phrasing comes up once per round: " + de);
		assertTrue(de.contains("Wo es Newt gibt:"));
		assertTrue(de.contains("Hier findest du Newt:"));
		// die nächste Runde fängt wieder vorne an
		assertEquals("Wo es Newt gibt:", Texts.t(Lang.DE, "where.title", "Newt"));
		String en = Texts.t(Lang.EN, "where.title", "Newt");
		assertTrue(en.contains("Newt") && !en.contains("gibt"), en);
	}

	@Test
	void theSuggestionChipsAreUnderstoodInBothLanguages() throws Exception {
		var data = dev.skyattribute.data.ShardDataLoader.loadBundled();
		LocalAssistant a = new LocalAssistant();
		for (String stat : new String[] {"hunter fortune", "magic find"}) {
			for (Lang l : Lang.values()) {
				String ask = Texts.t(l, "ask.max", stat);
				// ein Vorschlag behält die Sprache des Gesprächs (submitKeep), wie im Panel
				Reply r = a.respond(ask, java.util.List.of(), new MemoryWorld(data), Assistant.PageContext.NONE.keep(l));
				assertEquals("GOAL_STAT", r.intent(), ask + " -> " + r.plainText());
				assertEquals(l, r.lang(), ask);
			}
		}
		assertEquals("Hunter Fortune maxen", Texts.t(Lang.DE, "sug.max", "Hunter Fortune"));
		assertEquals("Max Hunter Fortune", Texts.t(Lang.EN, "sug.max", "Hunter Fortune"));
	}

	@Test
	void theRulesAnswerVariesButMeansTheSame() throws Exception {
		var data = dev.skyattribute.data.ShardDataLoader.loadBundled();
		LocalAssistant a = new LocalAssistant();
		MemoryWorld w = new MemoryWorld(data);
		Texts.vary(true);
		Set<String> first = new HashSet<>();
		for (int i = 0; i < 3; i++) {
			Reply r = a.respond("danke", java.util.List.of(), w, Assistant.PageContext.NONE);
			assertEquals("THANKS", r.intent());
			assertEquals(Lang.DE, r.lang());
			first.add(r.plainText().lines().findFirst().orElse(""));
		}
		assertEquals(3, first.size(), "three thanks, three phrasings: " + first);
	}
}
