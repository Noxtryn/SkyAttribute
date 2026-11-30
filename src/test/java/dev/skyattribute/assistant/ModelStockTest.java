package dev.skyattribute.assistant;

import dev.skyattribute.data.ShardData;
import dev.skyattribute.data.ShardDataLoader;
import dev.skyattribute.planner.Goal;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Das Modell vergisst bei "ich hab 40 newts und will hunter fortune maxen" oft set_stock (in jedem cloudCheck). Nennt ein Satz ausdrücklich
 * "ich hab N &lt;Shard&gt;" und fehlt set_stock im Plan des Modells, setzt die Mod es selbst dazu ({@code ModelAssistant.complete}); ohne
 * Satz-Aussage, bei Fragen, bei unklaren Namen und wenn das Modell es hat, bleibt der Plan, wie er ist. Dazu: {@code cloudCheck} zählt, was ein
 * Spieler bekäme.
 */
class ModelStockTest {
	private static ShardData data;
	private static Nlu nlu;

	private static final String ADD_GOAL = "{\"tool\":\"add_goal\",\"type\":\"STAT\",\"key\":\"hunter fortune\",\"level\":10}";

	@BeforeAll
	static void load() throws Exception {
		data = ShardDataLoader.loadBundled();
		nlu = new Nlu(data);
	}

	private static String json(String... calls) {
		return "{\"calls\":[" + String.join(",", calls) + "],\"question\":\"\",\"say\":\"\",\"lang\":\"de\"}";
	}

	private static ModelPlan plan(String... calls) throws Exception {
		return ModelPlan.parse(json(calls));
	}

	private static List<String> tools(ModelPlan p) {
		return p.calls().stream().map(ModelPlan.Call::tool).toList();
	}

	// ------------------------------------------------------------------ die Ergänzung

	@Test
	void theModelForgotSetStockSoTheModAddsItInFront() throws Exception {
		ModelPlan before = plan(ADD_GOAL);
		ModelPlan after = ModelAssistant.complete(before, "ich hab 40 newts und will hunter fortune maxen", nlu);
		assertEquals(List.of("set_stock", "add_goal"), tools(after), "vorne, damit die Menge schon gilt, wenn das Ziel geplant wird");
		assertEquals("Newt", after.calls().get(0).arg("shard"));
		assertEquals(40, after.calls().get(0).intArg("count"));
		assertEquals(List.of("add_goal"), tools(before), "der Plan des Modells selbst bleibt unverändert");
	}

	@Test
	void nothingIsAddedWhenTheModelHasIt() throws Exception {
		ModelPlan p = plan("{\"tool\":\"set_stock\",\"shard\":\"newts\",\"count\":40}", ADD_GOAL);
		assertSame(p, ModelAssistant.complete(p, "ich hab 40 newts und will hunter fortune maxen", nlu));
		// auch set_level über 10 gilt als Menge (toParsed liest es so: "fly to 12")
		ModelPlan big = plan("{\"tool\":\"set_level\",\"shard\":\"fly\",\"level\":12}");
		assertSame(big, ModelAssistant.complete(big, "i have 12 fly", nlu));
	}

	@Test
	void englishStatementsWorkToo() throws Exception {
		ModelPlan a = ModelAssistant.complete(plan(ADD_GOAL), "i have 12 salamanders and want max hunter fortune", nlu);
		assertEquals(List.of("set_stock", "add_goal"), tools(a));
		assertEquals("Salamander", a.calls().get(0).arg("shard"));
		assertEquals(12, a.calls().get(0).intArg("count"));
		// "i got like 12 salamanders and my newt is lvl 4": das Modell hat set_level, die Menge fehlt
		ModelPlan b = ModelAssistant.complete(plan("{\"tool\":\"set_level\",\"shard\":\"newt\",\"level\":4}"), "i got like 12 salamanders and my newt is lvl 4", nlu);
		assertEquals(List.of("set_stock", "set_level"), tools(b));
		assertEquals("Salamander", b.calls().get(0).arg("shard"));
		ModelPlan c = ModelAssistant.complete(plan(ADD_GOAL), "ich habe 12 grove und will hunter fortune maxen", nlu);
		assertEquals("Grove", c.calls().get(0).arg("shard"));
	}

	@Test
	void aDifferentShardIsStillAddedButTheCoveredOneIsNot() throws Exception {
		ModelPlan p = plan("{\"tool\":\"set_stock\",\"shard\":\"grove\",\"count\":30}");
		ModelPlan after = ModelAssistant.complete(p, "i have 30 grove and i have 12 fly", nlu);
		assertEquals(List.of("set_stock", "set_stock"), tools(after));
		assertEquals("Fly", after.calls().get(0).arg("shard"));
		assertEquals("grove", after.calls().get(1).arg("shard"), "the model's own call stays as it wrote it");
		assertEquals(1, after.calls().stream().filter(x -> "grove".equalsIgnoreCase(x.arg("shard"))).count(), "Grove is not doubled");
	}

	@Test
	void questionsAndOtherSentencesStayAsTheyAre() throws Exception {
		ModelPlan stockInfo = plan("{\"tool\":\"stock_info\",\"shard\":\"newt\"}");
		for (String q : new String[] {"do i have 40 newts?", "do i have 40 newts", "habe ich 40 newts?", "wie viele newt habe ich", "how many newt do i have",
				"can i have 40 newts"}) {
			assertSame(stockInfo, ModelAssistant.complete(stockInfo, q, nlu), q);
		}
		// kein Shard hinter der Zahl, ein unbekannter Name, eine Zeitangabe
		ModelPlan goal = plan(ADD_GOAL);
		for (String q : new String[] {"i have 40 minutes and want hunter fortune", "ich hab 3 level in hunting", "i have 5 foo bar and want max hunter fortune",
				"ich hab zeit und will hunter fortune", "max hunter fortune"}) {
			assertSame(goal, ModelAssistant.complete(goal, q, nlu), q);
		}
	}

	@Test
	void aQuestionOfTheModelStaysAsItIs() throws Exception {
		ModelPlan ask = ModelPlan.parse("{\"calls\":[],\"question\":\"Which Newt do you mean?\",\"say\":\"\",\"lang\":\"en\"}");
		assertSame(ask, ModelAssistant.complete(ask, "i have 40 newts", nlu));
	}

	@Test
	void anEmptyPlanForAStatementBecomesTheStatement() throws Exception {
		ModelPlan smalltalk = ModelPlan.parse("{\"calls\":[],\"question\":\"\",\"say\":\"Nice!\",\"lang\":\"en\"}");
		ModelPlan after = ModelAssistant.complete(smalltalk, "i have 40 newts", nlu);
		assertEquals(List.of("set_stock"), tools(after));
	}

	@Test
	void impliedStockListsOnlyWhatIsMissing() throws Exception {
		assertTrue(ModelAssistant.impliedStock(plan(ADD_GOAL), "max hunter fortune", nlu).isEmpty());
		assertTrue(ModelAssistant.impliedStock(plan(ADD_GOAL), null, nlu).isEmpty());
		assertEquals(1, ModelAssistant.impliedStock(plan(ADD_GOAL), "ich hab 40 newts und will hunter fortune maxen", nlu).size());
	}

	// ------------------------------------------------------------------ durch den Assistenten

	private static ModelAssistant model(ModelAssistantTest.Recorded r) {
		return new ModelAssistant(r, new LocalAssistant(), 20);
	}

	@Test
	void theWholeWayGivesOnePreviewWithBothAndApplyUndoWork() {
		String newt = data.byName("Newt").id();
		// das Modell liefert nur add_goal (wie in jedem cloudCheck); der zweite Satz ist Schritt 2
		ModelAssistantTest.Recorded r = new ModelAssistantTest.Recorded()
				.say("{\"calls\":[" + ADD_GOAL + "],\"question\":\"\",\"say\":\"\",\"lang\":\"de\"}").say("Ich trage 40 Newt ein und lege das Ziel an. Drück Apply.");
		MemoryWorld w = new MemoryWorld(data);
		Reply rep = model(r).respond("ich hab 40 newts und will hunter fortune maxen", List.of(), w, Assistant.PageContext.NONE);
		assertEquals(Reply.Source.MODEL, rep.source());
		assertNotNull(rep.pending());
		assertEquals(2, rep.pending().calls().size());
		assertEquals("set_stock", rep.pending().calls().get(0).tool());
		assertEquals(newt, rep.pending().calls().get(0).args().get("shard"));
		assertEquals("40", rep.pending().calls().get(0).args().get("count"));
		assertEquals(0, w.stock().count(newt), "nothing changes before Apply");
		Object snap = Tools.apply(rep.pending(), w);
		assertEquals(40, w.stock().count(newt));
		assertTrue(w.profile().goals.stream().anyMatch(g -> g.type == Goal.Type.STAT && g.key.equalsIgnoreCase("Hunting Fortune")));
		w.restore(snap);
		assertEquals(0, w.stock().count(newt));
		assertTrue(w.profile().goals.isEmpty());
	}

	@Test
	void theBenchAndCloudBenchSeeTheCompletedPlanToo() {
		ModelAssistantTest.Recorded r = new ModelAssistantTest.Recorded()
				.say("{\"calls\":[" + ADD_GOAL + "],\"question\":\"\",\"say\":\"\",\"lang\":\"de\"}");
		ModelAssistant.Understanding u = model(r).understand("ich hab 40 newts und will hunter fortune maxen", new MemoryWorld(data), Assistant.PageContext.NONE);
		assertEquals(null, u.error());
		assertEquals(List.of("set_stock", "add_goal"), tools(u.plan()));
		assertEquals(Nlu.Intent.SET_STOCK, u.parsed().get(0).intent());
		assertEquals(40, u.parsed().get(0).number());
		assertEquals("Newt", u.parsed().get(0).shard().name());
	}

	// ------------------------------------------------------------------ cloudCheck

	@Test
	void cloudCheckCountsWhatAPlayerGets() {
		// der Dienst liefert nur add_goal: der Spieler bekommt set_stock von der Mod, und cloudCheck sagt, dass es von der Mod kommt
		CloudCheck.PlanTools t = CloudCheck.toolsFor(json(ADD_GOAL), "ich hab 40 newts und will hunter fortune maxen", nlu);
		assertEquals(Set.of("add_goal", "set_stock"), t.got());
		assertEquals(Set.of("set_stock"), t.added());
		// der Dienst hat beides: nichts kommt von der Mod
		CloudCheck.PlanTools both = CloudCheck.toolsFor(json("{\"tool\":\"set_stock\",\"shard\":\"newt\",\"count\":40}", ADD_GOAL),
				"ich hab 40 newts und will hunter fortune maxen", nlu);
		assertEquals(Set.of("add_goal", "set_stock"), both.got());
		assertTrue(both.added().isEmpty());
		// andere Sätze der Prüfliste bleiben, wie der Dienst sie liefert
		CloudCheck.PlanTools other = CloudCheck.toolsFor(json("{\"tool\":\"stock_info\",\"shard\":\"newt\"}"), "wie viele newt habe ich", nlu);
		assertEquals(Set.of("stock_info"), other.got());
		assertTrue(other.added().isEmpty());
		CloudCheck.PlanTools joke = CloudCheck.toolsFor(json(), "tell me a joke", nlu);
		assertTrue(joke.got().isEmpty());
	}
}
