package dev.skyattribute.fusionhelp;

import dev.skyattribute.data.Shard;
import dev.skyattribute.data.ShardData;
import dev.skyattribute.data.ShardDataLoader;
import dev.skyattribute.fusion.CostTable;
import dev.skyattribute.fusion.FusionCalculator;
import dev.skyattribute.fusion.Plan;
import dev.skyattribute.fusion.Playstyle;
import dev.skyattribute.fusion.Stock;
import dev.skyattribute.read.ItemView;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

/** Fusion-Helfer ohne Minecraft: Reihenfolge, fehlende Zutaten, Zähler, Sperre, Fortsetzen, doppelte Ausbeute, Abgleich. */
class FusionHelpTest {
	private static ShardData d;
	private static FusionCalculator calc;
	private static Shard a, b, r, x;

	@BeforeAll
	static void load() throws IOException {
		d = ShardDataLoader.loadBundled();
		calc = new FusionCalculator(CostTable.compute(d, new Playstyle()));
		a = d.byName("Verdant");
		b = d.byName("Coralot");
		r = d.byName("Newt");
		x = d.byName("Salamander");
	}

	private static FuseStep step(int fusions) {
		return new FuseStep(FuseStep.key(a, b, r), a, 5, b, 2, r, 2, fusions);
	}

	private static Map<String, Integer> stock(Object... kv) {
		Map<String, Integer> m = new HashMap<>();
		for (int i = 0; i < kv.length; i += 2) m.put(((Shard) kv[i]).id(), (Integer) kv[i + 1]);
		return m;
	}

	private static FuseQueue queue(FuseTracker t, List<FuseStep> steps, long planRev, Map<String, Integer> st, Shard sa, Shard sb) {
		return t.queue(steps, planRev, id -> st.getOrDefault(id, 0), d::byId, sa, sb, 1000);
	}

	@Test
	void stepsComeInFusionOrderAndKeysIgnoreTheOrderOfThePair() {
		// ein Ziel mit geschachtelten Fusionen suchen: ein Schritt verbraucht das Ergebnis eines anderen
		Plan nested = null;
		for (Shard s : d.all()) {
			Plan p = calc.plan(s, 8, Stock.EMPTY, Map.of());
			Set<Shard> results = new HashSet<>();
			for (Plan.Step st : p.steps) results.add(st.result());
			if (p.steps.size() >= 2 && p.steps.stream().anyMatch(st -> results.contains(st.a()) || results.contains(st.b()))) {
				nested = p;
				break;
			}
		}
		assertNotNull(nested, "the data has nested fusions");
		List<FuseStep> q = FuseStep.fromPlan(nested);
		for (int i = 0; i < q.size(); i++) {
			for (int j = i + 1; j < q.size(); j++) {
				FuseStep later = q.get(j);
				assertFalse(q.get(i).a().equals(later.result()) || q.get(i).b().equals(later.result()),
						"an ingredient is made before it is used: " + q.get(i).label() + " needs " + later.label());
			}
		}
		assertEquals(FuseStep.key(a, b, r), FuseStep.key(b, a, r));
		assertEquals("5 Verdant + 2 Coralot → 2 Newt", step(4).label());
	}

	@Test
	void missingIngredientsSayWhatAndHowMuch() {
		FuseTracker t = new FuseTracker(new FuseProgress());
		FuseQueue q = queue(t, List.of(step(4)), 0, stock(a, 8, b, 10), null, null);
		FuseQueue.Entry e = q.current();
		assertEquals(FuseQueue.State.READY, e.state(), "one fusion is possible");
		assertEquals(1, e.canNow());
		assertEquals("Ready", e.status());
		q = queue(t, List.of(step(4)), 0, stock(a, 3, b, 10), null, null);
		e = q.current();
		assertEquals(FuseQueue.State.MISSING, e.state());
		assertEquals("Missing 17 Verdant", e.status(), "20 needed for four fusions, 3 there");
		// A + A: beide Seiten aus demselben Stapel
		FuseStep same = new FuseStep(FuseStep.key(a, a, r), a, 5, a, 5, r, 1, 2);
		FuseQueue.Entry twice = queue(t, List.of(same), 0, stock(a, 14), null, null).current();
		assertEquals(1, twice.canNow(), "10 per fusion");
		assertEquals(6, twice.missing().get(0).amount(), "20 for both fusions, 14 there");
	}

	@Test
	void readyStepComesBeforeAStepThatMissesSomething() {
		FuseStep first = step(2);
		FuseStep second = new FuseStep(FuseStep.key(x, r, b), x, 4, r, 2, b, 1, 3);
		FuseTracker t = new FuseTracker(new FuseProgress());
		FuseQueue q = queue(t, List.of(first, second), 0, stock(a, 0, b, 0, x, 20, r, 10), null, null);
		assertEquals(second.key(), q.current().step().key(), "the first step misses Verdant, the second can go");
		assertEquals(1, q.next(5).size());
		// gewähltes Paar gewinnt, auch wenn ihm etwas fehlt
		q = queue(t, List.of(first, second), 0, stock(x, 20, r, 10), b, a);
		assertEquals(first.key(), q.current().step().key());
		assertTrue(q.current().selected());
		q = queue(t, List.of(first, second), 0, stock(x, 20, r, 10), x, a);
		assertTrue(q.otherSelected(), "a pair that is not in the plan");
	}

	@Test
	void counterLocksConfirmAtTheTargetAndShiftLetsOneClickThrough() {
		FuseTracker t = new FuseTracker(new FuseProgress());
		List<FuseStep> plan = List.of(step(2));
		Map<String, Integer> st = stock(a, 50, b, 50);
		List<FuseTracker.Event> ev = t.fused(plan.get(0), 2, 1, plan, id -> st.getOrDefault(id, 0), d::byId, 1000);
		assertTrue(ev.isEmpty());
		FuseQueue q = queue(t, plan, 0, st, a, b);
		assertEquals(1, q.current().done());
		assertEquals(2, q.current().total(), "1 of 2");
		assertFalse(q.locked());
		ev = t.fused(plan.get(0), 2, 2, plan, id -> st.getOrDefault(id, 0), d::byId, 1001);
		assertEquals(FuseTracker.Kind.STEP_DONE, ev.get(0).kind());
		assertEquals(FuseTracker.Kind.PLAN_FUSED, ev.get(ev.size() - 1).kind());
		q = queue(t, plan, 0, st, a, b);
		assertEquals(FuseQueue.State.TARGET_REACHED, q.current().state(), "shards are left, but the target is reached");
		assertTrue(q.locked());
		assertEquals("Target reached", q.current().status());
		assertEquals(ClickGate.Verdict.BLOCK_TARGET, ClickGate.confirm(q, false, true));
		assertEquals(ClickGate.Verdict.ALLOW, ClickGate.confirm(q, true, true), "Shift lets this click through");
		assertEquals(ClickGate.Verdict.BLOCK_TARGET, ClickGate.confirm(q, false, true), "and only this one");
		assertEquals(ClickGate.Verdict.ALLOW, ClickGate.confirm(q, false, false), "lock switched off");
		// neuer Plan ohne den Schritt: bleibt als "fertig" erkennbar
		q = queue(t, List.of(), 5, st, a, b);
		assertTrue(q.locked());
		assertTrue(q.planDone());
	}

	@Test
	void wrongResultIsHeldUnlessShift() {
		FuseTracker t = new FuseTracker(new FuseProgress());
		FuseQueue q = queue(t, List.of(step(3)), 0, stock(a, 50, b, 50), a, b);
		assertEquals(ClickGate.Verdict.BLOCK_WRONG_RESULT, ClickGate.result(q, x, false, true));
		assertEquals(ClickGate.Verdict.ALLOW, ClickGate.result(q, x, true, true));
		assertEquals(ClickGate.Verdict.ALLOW, ClickGate.result(q, r, false, true));
		assertEquals(ClickGate.Verdict.ALLOW, ClickGate.result(q, x, false, false), "guard switched off");
		// anderes Paar gewählt: kein Schritt, kein Aufhalten
		q = queue(t, List.of(step(3)), 0, stock(a, 50, b, 50), x, a);
		assertEquals(ClickGate.Verdict.ALLOW, ClickGate.result(q, b, false, true));
	}

	@Test
	void interruptedStepGoesOnWhereItStopped() {
		FuseProgress saved = new FuseProgress();
		FuseTracker t = new FuseTracker(saved);
		List<FuseStep> plan = List.of(step(12));
		Map<String, Integer> st = stock(a, 500, b, 500);
		for (int i = 0; i < 5; i++) t.fused(plan.get(0), 2, i + 1, plan, id -> st.getOrDefault(id, 0), d::byId, 1000 + i);
		// später: Plan mit dem neuen Bestand (7 übrig), Fortschritt aus der Datei
		FuseTracker later = new FuseTracker(saved.copy());
		FuseQueue q = queue(later, List.of(step(7)), 99, st, null, null);
		assertEquals(5, q.current().done());
		assertEquals(12, q.current().total(), "5 of 12, like before the break");
	}

	@Test
	void pendingFusionsCountUntilThePlanKnowsThem() {
		FuseTracker t = new FuseTracker(new FuseProgress());
		List<FuseStep> plan = List.of(step(3));
		Map<String, Integer> st = stock(a, 50, b, 50);
		t.fused(plan.get(0), 2, 7, plan, id -> st.getOrDefault(id, 0), d::byId, 1000);
		assertEquals(2, queue(t, plan, 6, st, null, null).current().remaining(), "plan from before the fusion");
		assertEquals(3, queue(t, plan, 7, st, null, null).current().remaining(), "this plan already knows it (its 3 is the new truth)");
	}

	@Test
	void doubleOutputReachesTheTargetEarlier() {
		FuseTracker t = new FuseTracker(new FuseProgress());
		List<FuseStep> plan = List.of(step(3));
		Map<String, Integer> st = stock(a, 50, b, 50);
		List<FuseTracker.Event> ev = t.fused(plan.get(0), 4, 1, plan, id -> st.getOrDefault(id, 0), d::byId, 1000);
		assertTrue(ev.isEmpty());
		assertEquals(1, queue(t, plan, 0, st, null, null).current().remaining(), "6 needed, 4 made (Pure Reptile doubled)");
		ev = t.fused(plan.get(0), 2, 2, plan, id -> st.getOrDefault(id, 0), d::byId, 1001);
		assertEquals(FuseTracker.Kind.STEP_DONE, ev.get(0).kind());
		assertEquals(2, t.progress().done(plan.get(0).key()), "two fusions instead of three");
	}

	@Test
	void finishedStepStartsAgainWhenANewGoalNeedsIt() {
		FuseTracker t = new FuseTracker(new FuseProgress());
		List<FuseStep> plan = List.of(step(1));
		Map<String, Integer> st = stock(a, 50, b, 50);
		t.fused(plan.get(0), 2, 1, plan, id -> st.getOrDefault(id, 0), d::byId, 1000);
		assertTrue(t.progress().get(plan.get(0).key()).reached);
		FuseQueue q = queue(t, List.of(step(4)), 2, st, null, null);
		assertEquals(0, q.current().done(), "new round");
		assertEquals(4, q.current().total());
	}

	@Test
	void readyHintOnlyOncePerStep() {
		FuseTracker t = new FuseTracker(new FuseProgress());
		FuseQueue q = queue(t, List.of(step(2)), 0, stock(a, 10, b, 4), null, null);
		assertEquals(List.of("You can fuse 2 × Newt"), t.readyHints(q, 1000));
		assertTrue(t.readyHints(q, 1001).isEmpty());
		assertTrue(t.readyHints(queue(t, List.of(step(3)), 0, stock(a, 10, b, 4), null, null), 1002).isEmpty(), "not all there");
	}

	@Test
	void dataCheckFindsDifferences() {
		List<FusionCheck.Out> data = List.of(new FusionCheck.Out(r, 2), new FusionCheck.Out(x, 1));
		assertTrue(FusionCheck.compare(a, b, a.fuseAmount(), b.fuseAmount(), data, data).isEmpty());
		List<String> diff = FusionCheck.compare(a, b, a.fuseAmount() + 1, 0, List.of(new FusionCheck.Out(r, 3), new FusionCheck.Out(b, 1)), data);
		assertTrue(diff.contains("consumes " + (a.fuseAmount() + 1) + " Verdant per fusion (data " + a.fuseAmount() + ")"), diff.toString());
		assertTrue(diff.contains("gives 3 Newt (data 2)"), diff.toString());
		assertTrue(diff.contains("shows Coralot (not in data)"), diff.toString());
		assertTrue(diff.contains("data lists Salamander, machine does not show it"), diff.toString());
	}

	@Test
	void onlyTheVerifiedLayoutIsSecure() {
		assertTrue(FusionMenu.isFusionTitle("Fusion Machine"));
		assertTrue(FusionMenu.isFusionTitle("Shard Fusion"));
		assertTrue(FusionMenu.isFusionTitle("Confirm Fusion"));
		assertFalse(FusionMenu.isFusionTitle("Hunting Box"));
		// Nachbau: Zustände
		List<ItemView> slots = new ArrayList<>();
		for (int i = 0; i < 54; i++) slots.add(null);
		slots.set(FusionMenu.Demo.FIRST, shard(a, 5, FusionMenu.Demo.SELECTED));
		slots.set(FusionMenu.Demo.SECOND, ItemView.of(FusionMenu.Demo.SECOND_EMPTY, 1, "Click a shard below"));
		slots.set(FusionMenu.Demo.CONFIRM, ItemView.of(FusionMenu.Demo.CONFIRM_NAME, 1, "Choose a result first"));
		slots.set(FusionMenu.Demo.CHOICES_FROM, shard(b, 1, "Owned: 30"));
		String title = FusionMenu.Demo.TITLE + FusionMenu.Demo.MARK;
		FusionMenu.View v = FusionMenu.read(d, title, slots);
		assertTrue(v.secure());
		assertEquals(FusionMenu.State.FIRST, v.state());
		assertEquals(a, v.first().shard());
		assertEquals(b, v.choiceOf(b).shard());
		slots.set(FusionMenu.Demo.SECOND, shard(b, 2, FusionMenu.Demo.SELECTED));
		slots.set(FusionMenu.Demo.R1, shard(r, 1, FusionMenu.Demo.RESULT, "Gives 2 shards"));
		slots.set(FusionMenu.Demo.R1 + 1, shard(x, 1, FusionMenu.Demo.RESULT, FusionMenu.Demo.CHOSEN, "Gives 1 shard"));
		slots.set(FusionMenu.Demo.CONFIRM, ItemView.of(FusionMenu.Demo.CONFIRM_NAME, 1, "Click to fuse"));
		v = FusionMenu.read(d, title, slots);
		assertEquals(FusionMenu.State.CONFIRM, v.state());
		assertEquals(2, v.results().get(0).amount());
		assertEquals(x, v.chosenResult().shard());
		assertEquals(FusionMenu.Demo.CONFIRM, v.confirmSlot());
		// echtes (unbekanntes) Menü: erkannt, aber nie sicher
		FusionMenu.View real = FusionMenu.read(d, "Fusion Machine", slots);
		assertTrue(real.fusion());
		assertFalse(real.secure());
		assertFalse(real.learnKey().isEmpty());
	}

	private static ItemView shard(Shard s, int count, String... extra) {
		List<String> lore = new ArrayList<>();
		lore.add(s.attributeName() + " I");
		lore.addAll(List.of(extra));
		lore.add(s.rarity().name() + " " + s.category().name() + " SHARD (ID " + s.id() + ")");
		return new ItemView(s.name() + " Shard", lore, count, null, "");
	}
}
