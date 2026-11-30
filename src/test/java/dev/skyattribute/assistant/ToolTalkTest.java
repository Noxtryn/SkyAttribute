package dev.skyattribute.assistant;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.skyattribute.data.ShardData;
import dev.skyattribute.data.ShardDataLoader;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** SkyAttribute as a tool of SkyGlass AI: one sentence in, the rules' answer out; changes are only proposed - the player applies them. */
class ToolTalkTest {
	private static ShardData data;

	@BeforeAll
	static void load() throws java.io.IOException {
		data = ShardDataLoader.loadBundled();
	}

	@Test
	void questionsAreAnsweredInEnglishWithoutButtons() {
		MemoryWorld w = new MemoryWorld(data);
		ToolTalk talk = new ToolTalk();
		talk.begin();
		ToolTalk.Out out = talk.ask("where do I find Glacite Walker", w);
		assertTrue(out.text().contains("Glacite Walker"), out.text());
		assertFalse(out.text().contains("[buttons]") || out.text().contains("[chips]"), out.text());
		assertEquals("", out.proposed());
		ToolTalk.Out path = talk.ask("I want 5 Lizard King", w);
		assertTrue(path.text().contains("Lizard King") && path.text().contains("Collect | Where | How"), "the whole path as a table: " + path.text());
		assertFalse(talk.ask("sing me a song about the moon", w).text().isBlank(), "an odd sentence still gets words (a question back or what is understood)");
		assertTrue(talk.ask("", w).text().contains("SkyAttribute understands"));
	}

	@Test
	void aGoalIsOnlyProposedAndThePlayerAppliesIt() {
		MemoryWorld w = new MemoryWorld(data);
		ToolTalk talk = new ToolTalk();
		talk.begin();
		int before = w.profile().goals.size();
		ToolTalk.Out out = talk.ask("max Hunter Fortune", w);
		assertFalse(out.proposed().isEmpty(), out.text());
		assertTrue(out.text().contains("PROPOSED, NOT DONE: " + out.proposed()) && out.text().contains("Apply in SkyAttribute"), out.text());
		assertEquals(before, w.profile().goals.size(), "nothing changed yet");
		// the model cannot say yes for the player
		for (String s : new String[]{"yes", "apply", "ok", "do it", "undo", "no"}) assertTrue(talk.ask(s, w).text().contains("Only the player"), s);
		assertEquals(before, w.profile().goals.size());

		String done = talk.apply(w);
		assertTrue(done.startsWith("Done: "), done);
		assertTrue(w.profile().goals.size() > before);
		assertEquals("", talk.pending());
		assertEquals("", talk.apply(w), "nothing waits any more");
		assertTrue(talk.undo(w).startsWith("Undone: "));
		assertEquals(before, w.profile().goals.size());
		assertEquals("", talk.undo(w));
	}

	@Test
	void aNewQuestionDropsWhatWasNotApplied() {
		MemoryWorld w = new MemoryWorld(data);
		ToolTalk talk = new ToolTalk();
		talk.begin();
		talk.ask("max Hunter Fortune", w);
		assertFalse(talk.pending().isEmpty());
		talk.begin();
		assertEquals("", talk.pending());
		assertEquals("", talk.apply(w));
	}
}
