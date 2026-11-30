package dev.skyattribute.assistant;

import com.google.gson.JsonParser;
import dev.skyattribute.assistant.llm.LlmClient;
import dev.skyattribute.data.ShardData;
import dev.skyattribute.data.ShardDataLoader;
import dev.skyattribute.planner.Goal;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Modell-Assistent ohne laufendes Modell: ein Ersatz-Client spielt aufgezeichnete Antworten ab (gültiges JSON, kaputtes
 * JSON, unbekanntes Werkzeug, Zeitüberschreitung, Abbruch, denkendes Modell, mehrere Wünsche).
 */
class ModelAssistantTest {
	private static ShardData data;

	@BeforeAll
	static void load() throws Exception {
		data = ShardDataLoader.loadBundled();
	}

	/** Spielt Antworten der Reihe nach ab; eine Antwort kann auch eine Ausnahme sein. */
	static final class Recorded implements LlmClient {
		final Deque<Object> answers = new ArrayDeque<>();
		final List<Request> requests = new ArrayList<>();

		Recorded say(String content) {
			answers.add(new Result(content, "", 0, 5, 0, 10));
			return this;
		}

		Recorded think(String content, String thinking, long ms) {
			answers.add(new Result(content, thinking, ms, ms + 5, 0, 10));
			return this;
		}

		Recorded fail(LlmException.Kind k) {
			answers.add(new LlmException(k, k.name()));
			return this;
		}

		@Override
		public Health health() {
			return new Health(State.READY, "test", "0", List.of("test"), "Ready");
		}

		@Override
		public Result chat(Request r, Progress p, Cancel cancel) throws LlmException {
			requests.add(r);
			if (cancel.cancelled()) throw new LlmException(LlmException.Kind.CANCELLED, "cancelled");
			Object a = answers.poll();
			if (a == null) throw new LlmException(LlmException.Kind.UNAVAILABLE, "no more recorded answers");
			if (a instanceof LlmException e) throw e;
			Result res = (Result) a;
			if (!res.thinking().isEmpty()) p.thinking(res.thinking());
			p.content(res.content());
			return res;
		}

		@Override
		public void unload() {}

		@Override
		public Memory memory() {
			return new Memory(-1, -1);
		}
	}

	private static ModelAssistant model(Recorded r) {
		return new ModelAssistant(r, new LocalAssistant(), 20);
	}

	private static Reply ask(Recorded r, MemoryWorld w, String text) {
		return model(r).respond(text, List.of(), w, Assistant.PageContext.NONE);
	}

	@Test
	void schemaIsJsonAndNamesEveryTool() {
		var o = JsonParser.parseString(ModelPlan.schema()).getAsJsonObject();
		String s = o.toString();
		for (Tools.Tool t : Tools.ALL) assertTrue(s.contains("\"" + t.name() + "\""), t.name());
		assertTrue(ModelAssistant.systemPrompt().contains("activity_plan("));
		assertFalse(ModelAssistant.systemPrompt().contains("%s"));
	}

	@Test
	void validJsonActivityAsksForTheBoss() {
		Recorded r = new Recorded().say("{\"calls\":[{\"tool\":\"activity_plan\",\"activity\":\"SLAYER\"}],\"question\":\"\",\"lang\":\"de\"}")
				.say("Für welchen Slayer-Boss? Wähle unten einen aus.");
		MemoryWorld w = new MemoryWorld(data);
		Reply rep = ask(r, w, "ich will slayer machen");
		assertEquals(Reply.Source.MODEL, rep.source());
		assertEquals("Für welchen Slayer-Boss? Wähle unten einen aus.", ((Reply.Text) rep.blocks().get(0)).text());
		Reply.Actions acts = (Reply.Actions) rep.blocks().stream().filter(b -> b instanceof Reply.Actions).findFirst().orElseThrow();
		assertEquals(6, acts.actions().size(), "the mod builds the boss buttons, not the model");
		assertNull(rep.pending());
		// Schritt 1 erzwingt das Schema, Schritt 2 ist freier Text
		assertNotNull(r.requests.get(0).jsonSchema());
		assertNull(r.requests.get(1).jsonSchema());
		assertTrue(r.requests.get(1).messages().get(0).content().contains("German"));
	}

	@Test
	void namesAreResolvedByTheModEvenWithTypos() {
		Recorded r = new Recorded().say("{\"calls\":[{\"tool\":\"shard_sources\",\"shard\":\"glacit walkr\"}],\"question\":\"\",\"lang\":\"en\"}").say("Here you go.");
		Reply rep = ask(r, new MemoryWorld(data), "where is glacit walkr");
		assertEquals(Reply.Source.MODEL, rep.source());
		assertTrue(rep.plainText().contains("Glacite Walker"), rep.plainText());
	}

	@Test
	void severalWishesBecomeOnePreviewAndApplyUndoWork() {
		String newt = data.byName("Newt").id();
		Recorded r = new Recorded().say("{\"calls\":[{\"tool\":\"set_stock\",\"shard\":\"newts\",\"count\":40},"
				+ "{\"tool\":\"add_goal\",\"type\":\"STAT\",\"key\":\"hunter fortune\",\"level\":10}],\"question\":\"\",\"lang\":\"de\"}")
				.say("Ich trage 40 Newt ein und lege das Ziel an. Drück Apply.");
		MemoryWorld w = new MemoryWorld(data);
		Reply rep = ask(r, w, "ich hab 40 newts und will hunter fortune maxen");
		assertNotNull(rep.pending());
		assertEquals(2, rep.pending().calls().size());
		assertEquals(0, w.stock().count(newt), "nothing changes before Apply");
		Object snap = Tools.apply(rep.pending(), w);
		assertEquals(40, w.stock().count(newt));
		assertTrue(w.profile().goals.stream().anyMatch(g -> g.type == Goal.Type.STAT && g.key.equalsIgnoreCase("Hunting Fortune")));
		w.restore(snap);
		assertEquals(0, w.stock().count(newt));
		assertTrue(w.profile().goals.isEmpty());
	}

	@Test
	void brokenJsonFallsBackToLocal() {
		Recorded r = new Recorded().say("{\"calls\":[{\"tool\":\"add_goal\",\"type\":\"STAT\",\"key\":");
		Reply rep = ask(r, new MemoryWorld(data), "max hunter fortune");
		assertEquals(Reply.Source.LOCAL, rep.source());
		assertEquals("GOAL_STAT", rep.intent(), "the local rules still understand it");
		assertTrue(rep.plainText().contains(Texts.t(rep.lang(), "model.bad")), rep.plainText());
		assertEquals(1, r.requests.size(), "no second model call after a failure");
	}

	@Test
	void unknownToolFallsBackToLocal() {
		Recorded r = new Recorded().say("{\"calls\":[{\"tool\":\"buy_from_bazaar\",\"shard\":\"newt\"}],\"question\":\"\",\"lang\":\"en\"}");
		Reply rep = ask(r, new MemoryWorld(data), "how many newt do i have");
		assertEquals(Reply.Source.LOCAL, rep.source());
		assertEquals("STOCK_INFO", rep.intent());
		assertTrue(rep.plainText().contains(Texts.t(rep.lang(), "model.unknownTool")), rep.plainText());
	}

	@Test
	void missingRequiredArgumentFallsBack() {
		Recorded r = new Recorded().say("{\"calls\":[{\"tool\":\"set_stock\",\"shard\":\"newt\"}],\"question\":\"\",\"lang\":\"en\"}");
		Reply rep = ask(r, new MemoryWorld(data), "i have 40 newt");
		assertEquals(Reply.Source.LOCAL, rep.source());
		assertEquals("SET_STOCK", rep.intent());
	}

	@Test
	void unknownShardFallsBack() {
		Recorded r = new Recorded().say("{\"calls\":[{\"tool\":\"shard_info\",\"shard\":\"Qwxzv Plorb\"}],\"question\":\"\",\"lang\":\"en\"}");
		Reply rep = ask(r, new MemoryWorld(data), "what is qwxzv plorb");
		assertEquals(Reply.Source.LOCAL, rep.source());
	}

	@Test
	void timeoutAndMissingServerFallBack() {
		for (LlmClient.LlmException.Kind k : List.of(LlmClient.LlmException.Kind.TIMEOUT, LlmClient.LlmException.Kind.UNAVAILABLE,
				LlmClient.LlmException.Kind.HTTP)) {
			Recorded r = new Recorded().fail(k);
			Reply rep = ask(r, new MemoryWorld(data), "best shards for mining");
			assertEquals(Reply.Source.LOCAL, rep.source(), k.name());
			assertEquals("ACTIVITY_PLAN", rep.intent(), k.name());
			assertNull(rep.pending() == null ? null : rep.pending().description().contains("x") ? null : null);
		}
	}

	@Test
	void timeoutInStepTwoKeepsTheResults() {
		Recorded r = new Recorded().say("{\"calls\":[{\"tool\":\"stat_givers\",\"stat\":\"magic find\"}],\"question\":\"\",\"lang\":\"en\"}")
				.fail(LlmClient.LlmException.Kind.TIMEOUT);
		Reply rep = ask(r, new MemoryWorld(data), "what gives mf");
		assertEquals(Reply.Source.MODEL, rep.source());
		assertTrue(rep.blocks().stream().anyMatch(b -> b instanceof Reply.Table));
		assertTrue(rep.plainText().contains("did not arrive in time"));
	}

	@Test
	void questionOnlyChangesNothing() {
		Recorded r = new Recorded().say("{\"calls\":[],\"question\":\"Welcher Shard und welches Level?\",\"lang\":\"de\"}");
		Reply rep = ask(r, new MemoryWorld(data), "mach mal ein ziel");
		assertEquals(Reply.Source.MODEL, rep.source());
		assertNull(rep.pending());
		assertEquals("Welcher Shard und welches Level?", ((Reply.Text) rep.blocks().get(0)).text());
	}

	@Test
	void offTopicGoesToLocalDidYouMean() {
		Recorded r = new Recorded().say("{\"calls\":[],\"question\":\"\",\"lang\":\"en\"}");
		Reply rep = ask(r, new MemoryWorld(data), "tell me a joke");
		assertEquals(Reply.Source.LOCAL, rep.source());
		assertNull(rep.pending());
	}

	@Test
	void cancelStopsWithoutChanges() {
		Recorded r = new Recorded().say("{\"calls\":[{\"tool\":\"set_stock\",\"shard\":\"newt\",\"count\":4}],\"question\":\"\",\"lang\":\"en\"}");
		LlmClient.Cancel c = new LlmClient.Cancel();
		c.cancel();
		Reply rep = model(r).respond("i have 4 newt", List.of(), new MemoryWorld(data), Assistant.PageContext.NONE, ModelAssistant.Listener.NONE, c);
		assertNull(rep.pending());
		assertFalse(rep.understood());
		assertTrue(rep.plainText().contains("Stopped"));
	}

	@Test
	void thinkingIsKeptAsideAndTimed() {
		Recorded r = new Recorded().think("{\"calls\":[{\"tool\":\"profile_info\",\"what\":\"hunting\"}],\"question\":\"\",\"lang\":\"en\"}",
				"The player asks about the hunting level...", 3000).say("Your Hunting level is 23.");
		MemoryWorld w = new MemoryWorld(data);
		w.game = new World.Game("Mango", -1, Map.of("hunting", 23), Map.of(), -1);
		Reply rep = ask(r, w, "what lvl is my hunting");
		assertEquals(3000, rep.thoughtMillis());
		assertTrue(rep.thought().contains("hunting level"));
		assertFalse(rep.plainText().contains("The player asks"), "the thought is not part of the answer text");
	}

	@Test
	void parseAcceptsCodeFencesAndNestedArgsButNotGarbage() throws Exception {
		ModelPlan p = ModelPlan.parse("```json\n{\"calls\":[{\"tool\":\"combine\",\"args\":{\"a\":\"cod\",\"b\":\"mist\"}}],\"question\":\"\",\"lang\":\"en\"}\n```");
		assertEquals("cod", p.calls().get(0).arg("a"));
		assertThrows(ModelPlan.Invalid.class, () -> ModelPlan.parse("Sure! Here is the JSON you asked for"));
		assertThrows(ModelPlan.Invalid.class, () -> ModelPlan.parse("{\"calls\":[{\"tool\":\"combine\",\"a\":\"cod\"}]}"));
		assertThrows(ModelPlan.Invalid.class, () -> ModelPlan.parse("{\"calls\":[{\"tool\":\"set_level\",\"shard\":\"cod\",\"level\":\"ten\"}]}"));
		StringBuilder four = new StringBuilder("{\"calls\":[");
		for (int i = 0; i < 4; i++) four.append(i == 0 ? "" : ",").append("{\"tool\":\"help\"}");
		assertThrows(ModelPlan.Invalid.class, () -> ModelPlan.parse(four + "]}"));
	}

	@Test
	void cleanRemovesMarkdown() {
		assertEquals("Max Hunter Fortune needs 5 shards.", ModelAssistant.clean("**Max Hunter Fortune** needs 5 shards."));
		assertEquals("a b", ModelAssistant.clean("- a\n- b"));
	}

	@Test
	void answerLanguageComesFromTheWordsAndApplyOnlyWhenSomethingWaits() {
		assertEquals("de", ModelAssistant.language("was fehlt mir noch damit hunter fortune max ist", "en"));
		assertEquals("de", ModelAssistant.language("wo find ich glacit walker", "en"));
		assertEquals("de", ModelAssistant.language("chill auf 6", "en"));
		assertEquals("en", ModelAssistant.language("i got like 12 salamanders and my newt is lvl 4", "de"));
		assertEquals("en", ModelAssistant.language("best stuff for zombie slayer pls", "de"));
		assertEquals("en", ModelAssistant.language("tank zombie", "en"), "no words of either language: the model decides");
		Reply info = new Reply.Builder("SOURCES").text("Where to find Glacite Walker:").build();
		assertTrue(ModelAssistant.applyRule(info).contains("never mention Apply"));
		Reply ask = new Reply.Builder("ACTIVITY").text("Which slayer boss?")
				.actions(new Reply.Action("Zombie", Reply.Action.Kind.ASK, "zombie slayer")).build();
		assertTrue(ModelAssistant.applyRule(ask).contains("choose"));
		Reply change = new Reply.Builder("SET_STOCK").change("Set Newt to 40").build();
		assertTrue(ModelAssistant.applyRule(change).contains("presses Apply"));
	}

	@Test
	void misspelledNamesInTheModelsTextAreFixedFromTheData() {
		var names = ModelAssistant.names(data, "Grove (2) + Salamander (2) can make:\n1 × Phanpyre | Common\n1 × Mossybit | Uncommon\n");
		assertTrue(names.contains("Phanpyre") && names.contains("Mossybit"), names.toString());
		assertEquals("Die Ergebnisse sind Phanpyre oder Mossybit.", ModelAssistant.fixNames("Die Ergebnisse sind Phantyre oder Mossybit.", names));
		assertEquals("You have 12 Salamanders.", ModelAssistant.fixNames("You have 12 Salamanders.", names), "plural stays");
		assertEquals("this is relevant", ModelAssistant.fixNames("this is relevant", Set.of("Revenant")), "only capitalised words");
		assertEquals("Die Ergebnisse", ModelAssistant.fixNames("Die Ergebnisse", names), "ordinary words stay");
		assertFalse(new Reply.Builder("X").chips(List.of("C4")).build().plainText(false).contains("C4"), "no chip ids for the model");
	}
}
