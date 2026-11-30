package dev.skyattribute.assistant;

import dev.skyattribute.data.ShardData;
import dev.skyattribute.data.ShardDataLoader;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.*;

/** Gespräch: Grüße, Dank, Hilfe, Smalltalk, gemischte Sprache; Antwort-Sprache stimmt und bleibt im Gespräch. */
class ConversationTest {
	private static ShardData data;

	@BeforeAll
	static void load() throws IOException {
		data = ShardDataLoader.loadBundled();
	}

	@AfterEach
	void reset() {
		Lang.setting = Lang.AUTO;
		LocalAssistant.rulesMode = false;
	}

	private static String kind(Reply r) {
		return r.intent().equals("UNKNOWN") || r.intent().equals("SMALLTALK") ? "SMALLTALK" : r.intent().equals("ASK") ? "ACTIVITY_PLAN" : r.intent();
	}

	@Test
	void everySentenceGetsTheRightKindAndLanguage() {
		LocalAssistant a = new LocalAssistant();
		List<String> wrong = new ArrayList<>();
		for (ConversationCases.Case c : ConversationCases.CASES) {
			Reply r = a.respond(c.text(), List.of(), new MemoryWorld(data), Assistant.PageContext.NONE);
			if (!kind(r).equals(c.kind()) || r.lang() != c.lang()) wrong.add(c.text() + " -> " + r.intent() + "/" + r.lang());
		}
		assertTrue(ConversationCases.CASES.size() >= 30);
		assertTrue(wrong.isEmpty(), String.join("\n", wrong));
	}

	@Test
	void greetingIsShortAndOffersThreeSuggestions() {
		Reply r = new LocalAssistant().respond("guten abend", List.of(), new MemoryWorld(data), Assistant.PageContext.NONE);
		assertTrue(r.plainText().startsWith("Guten Abend!"), r.plainText());
		long buttons = r.blocks().stream().filter(b -> b instanceof Reply.Actions).mapToLong(b -> ((Reply.Actions) b).actions().size()).sum();
		assertEquals(3, buttons);
		Reply e = new LocalAssistant().respond("hello", List.of(), new MemoryWorld(data), Assistant.PageContext.NONE);
		assertTrue(e.plainText().startsWith("Hi!"), e.plainText());
	}

	@Test
	void noMoreSimpleLocalHelperSentenceUnlessRulesMode() {
		Reply r = new LocalAssistant().respond("qwxz plorb zzz", List.of(), new MemoryWorld(data), Assistant.PageContext.NONE);
		assertFalse(r.plainText().contains("not a language model"), r.plainText());
		assertFalse(r.plainText().contains("kein Sprachmodell"), r.plainText());
		LocalAssistant.rulesMode = true;
		Reply rules = new LocalAssistant().respond("magst du pizza", List.of(), new MemoryWorld(data), Assistant.PageContext.NONE);
		assertTrue(rules.plainText().contains(Texts.t(Lang.DE, "unknown.rules")), "rules mode says honestly what it is");
	}

	@Test
	void languageStaysInTheConversation() {
		LocalAssistant a = new LocalAssistant();
		MemoryWorld w = new MemoryWorld(data);
		List<Assistant.Turn> h = new ArrayList<>();
		String[][] talk = {{"hallo", "DE"}, {"max hunter fortune", "DE"}, {"thanks", "DE"}, {"show me where to find newt please", "EN"},
				{"ok", "EN"}, {"newt", "EN"}, {"wo gibt es grove", "DE"}};
		for (String[] s : talk) {
			Reply r = a.respond(s[0], h, w, Assistant.PageContext.NONE);
			assertEquals(Lang.valueOf(s[1]), r.lang(), "\"" + s[0] + "\" after " + h.size() + " turns");
			h.add(new Assistant.Turn(s[0], r));
		}
	}

	@Test
	void settingAndButtonsFixTheLanguage() {
		LocalAssistant a = new LocalAssistant();
		Lang.setting = Lang.ENGLISH;
		assertEquals(Lang.EN, a.respond("hallo", List.of(), new MemoryWorld(data), Assistant.PageContext.NONE).lang());
		Lang.setting = Lang.GERMAN;
		Reply de = a.respond("where can i find glacite walker", List.of(), new MemoryWorld(data), Assistant.PageContext.NONE);
		assertEquals(Lang.DE, de.lang());
		assertTrue(de.plainText().startsWith("Wo es Glacite Walker gibt:"), de.plainText());
		Lang.setting = Lang.AUTO;
		// Knopf mit englischer Frage in einem deutschen Gespräch: bleibt Deutsch
		Reply kept = a.respond("how do i get grove", List.of(), new MemoryWorld(data), Assistant.PageContext.NONE.keep(Lang.DE));
		assertEquals(Lang.DE, kept.lang());
	}

	@Test
	void everythingTheAssistantSaysExistsInBothLanguages() {
		Pattern ph = Pattern.compile("%s");
		for (String k : Texts.keys()) {
			String[] v = Texts.raw(k);
			assertFalse(v[0].isBlank() || v[1].isBlank(), k);
			assertEquals(count(ph.matcher(v[0])), count(ph.matcher(v[1])), "same placeholders in both languages: " + k);
		}
	}

	@Test
	void planStepsFollowTheConversationLanguage() {
		LocalAssistant a = new LocalAssistant();
		MemoryWorld w = ModelBench.world(data);
		Reply de = a.respond("was kommt als nächstes?", List.of(), w, Assistant.PageContext.NONE);
		String t = de.plainText();
		assertEquals(Lang.DE, de.lang(), t);
		assertFalse(t.contains(" to level ") || t.contains("Uses ") || t.contains("It makes") || t.contains("Gather on"), t);
		assertTrue(t.contains("syphonen") || t.contains("leveln") || t.contains("fusionieren") || t.contains("Sammeln"), t);
		Reply en = a.respond("what's next?", List.of(), w, Assistant.PageContext.NONE);
		assertEquals(Lang.EN, en.lang(), en.plainText());
		assertTrue(en.plainText().contains(" to level ") || en.plainText().contains(" first") || en.plainText().contains("Gather on"), en.plainText());
		for (dev.skyattribute.planner.PlanResult.NextStep s : Tools.planResult(w).nextSteps) {
			// die Oberfläche bleibt englisch: der Text des Planers ist derselbe wie der englische des Assistenten
			assertEquals(s.title(), Texts.in(Lang.EN, () -> StepTexts.title(s)));
			assertEquals(s.detail() == null ? "" : s.detail(), Texts.in(Lang.EN, () -> StepTexts.detail(s)));
		}
	}

	private static int count(Matcher m) {
		int n = 0;
		while (m.find()) n++;
		return n;
	}
}
