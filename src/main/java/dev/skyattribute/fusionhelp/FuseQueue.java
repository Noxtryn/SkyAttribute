package dev.skyattribute.fusionhelp;

import dev.skyattribute.data.Shard;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.function.ToIntFunction;

/**
 * Die Warteschlange des Fusion-Helfers: alle Fuse-Schritte des aktiven Plans in Reihenfolge, je Schritt "done of total",
 * was jetzt geht und was fehlt. Aktuell ist der Schritt, dessen Paar im Menü gewählt ist, sonst der erste, für den die
 * Zutaten da sind, sonst der erste, dem etwas fehlt. Ohne Minecraft, unveränderlich.
 */
public final class FuseQueue {
	public enum State {READY, MISSING, TARGET_REACHED}

	public record Missing(Shard shard, int amount) {}

	/**
	 * Ein Schritt in der Schlange. {@code done} = in dieser Runde gezählt, {@code remaining} = laut Plan (abzüglich noch nicht
	 * eingerechneter Fusionen), {@code canNow} = so viele Fusionen gehen mit dem Bestand jetzt.
	 */
	public record Entry(FuseStep step, int done, int remaining, int canNow, List<Missing> missing, State state, boolean selected) {
		public int total() {
			return done + remaining;
		}

		/** Zustand in einem Wort (bzw. "Missing 40 Verdant"). */
		public String status() {
			return switch (state) {
				case READY -> "Ready";
				case TARGET_REACHED -> "Target reached";
				case MISSING -> missing.isEmpty() ? "Missing" : "Missing " + missing.get(0).amount() + " " + missing.get(0).shard().name();
			};
		}

		/** Alle Zutaten für den Rest des Schritts da? (Dann kommt einmal der Hinweis "You can fuse …".) */
		public boolean allThere() {
			return remaining > 0 && canNow >= remaining;
		}
	}

	private final List<Entry> plan, finished;
	private final Entry current;
	private final boolean planDone, otherSelected;

	private FuseQueue(List<Entry> plan, List<Entry> finished, Entry current, boolean planDone, boolean otherSelected) {
		this.plan = List.copyOf(plan);
		this.finished = List.copyOf(finished);
		this.current = current;
		this.planDone = planDone;
		this.otherSelected = otherSelected;
	}

	public static final FuseQueue EMPTY = new FuseQueue(List.of(), List.of(), null, false, false);

	/** Noch nötige Fusionen eines Plan-Schritts, abzüglich der Ausbeute, die der Plan noch nicht kennt. */
	static int remaining(FuseStep s, Pending pending) {
		int left = s.fusions() * s.outPer() - pending.outputs(s.key());
		return left <= 0 ? 0 : (left + s.outPer() - 1) / s.outPer();
	}

	/** So viele Fusionen erlaubt der Bestand. */
	static int available(FuseStep s, ToIntFunction<String> stock) {
		if (s.same()) return stock.applyAsInt(s.a().id()) / Math.max(1, s.aPer() + s.bPer());
		return Math.min(stock.applyAsInt(s.a().id()) / Math.max(1, s.aPer()), stock.applyAsInt(s.b().id()) / Math.max(1, s.bPer()));
	}

	static List<Missing> missing(FuseStep s, int fusions, ToIntFunction<String> stock) {
		List<Missing> out = new ArrayList<>();
		for (Map.Entry<String, Integer> e : s.need(fusions).entrySet()) {
			int miss = e.getValue() - stock.applyAsInt(e.getKey());
			if (miss > 0) out.add(new Missing(e.getKey().equals(s.a().id()) ? s.a() : s.b(), miss));
		}
		out.sort((x, y) -> Integer.compare(y.amount(), x.amount()));
		return out;
	}

	static Entry entry(FuseStep s, int done, int remaining, ToIntFunction<String> stock, boolean selected) {
		int canNow = remaining == 0 ? 0 : Math.min(remaining, available(s, stock));
		List<Missing> miss = remaining == 0 ? List.of() : missing(s, remaining, stock);
		State st = remaining == 0 ? State.TARGET_REACHED : canNow > 0 ? State.READY : State.MISSING;
		return new Entry(s, done, remaining, canNow, miss, st, selected);
	}

	/**
	 * @param steps    Fuse-Schritte des aktiven Plans ({@link FuseStep#fromPlan})
	 * @param progress gezählte Fusionen je Schritt
	 * @param pending  Fusionen, die der Plan noch nicht kennt
	 * @param stock    Bestand jetzt
	 * @param byId     Shard nach ID (für fertige Schritte, die der Plan nicht mehr enthält)
	 * @param selA     im Menü gewählte erste Zutat (oder null)
	 * @param selB     zweite Zutat (oder null)
	 */
	public static FuseQueue build(List<FuseStep> steps, FuseProgress progress, Pending pending, ToIntFunction<String> stock,
			Function<String, Shard> byId, Shard selA, Shard selB) {
		List<Entry> plan = new ArrayList<>();
		Set<String> inPlan = new HashSet<>();
		for (FuseStep s : steps) {
			plan.add(entry(s, progress.done(s.key()), remaining(s, pending), stock, s.pair(selA, selB)));
			inPlan.add(s.key());
		}
		List<Entry> finished = new ArrayList<>();
		for (Map.Entry<String, FuseProgress.Rec> e : progress.steps.entrySet()) {
			FuseProgress.Rec r = e.getValue();
			if (inPlan.contains(e.getKey()) || r.done <= 0) continue;
			Shard a = byId.apply(r.a), b = byId.apply(r.b), res = byId.apply(r.result);
			if (a == null || b == null || res == null) continue;
			FuseStep s = new FuseStep(e.getKey(), a, Math.max(1, r.aPer), b, Math.max(1, r.bPer), res, Math.max(1, r.outPer), 0);
			finished.add(new Entry(s, r.done, 0, 0, List.of(), State.TARGET_REACHED, s.pair(selA, selB)));
		}
		Entry current = null;
		for (Entry e : plan) if (current == null && e.selected()) current = e;
		for (Entry e : finished) if (current == null && e.selected()) current = e;
		boolean otherSelected = current == null && selA != null && selB != null;
		for (Entry e : plan) if (current == null && e.state() == State.READY) current = e;
		for (Entry e : plan) if (current == null && e.state() == State.MISSING) current = e;
		boolean open = plan.stream().anyMatch(e -> e.remaining() > 0);
		boolean planDone = !open && (!finished.isEmpty() || plan.stream().anyMatch(e -> e.done() > 0));
		return new FuseQueue(plan, finished, current, planDone, otherSelected);
	}

	/** Der Schritt, um den es jetzt geht (oder null: nichts zu fusionieren). */
	public Entry current() {
		return current;
	}

	public List<Entry> plan() {
		return plan;
	}

	public List<Entry> finished() {
		return finished;
	}

	/** Alle Fuse-Schritte des Plans erledigt (und mindestens einer davon hier gezählt). */
	public boolean planDone() {
		return planDone;
	}

	/** Im Menü ist ein Paar gewählt, das zu keinem Schritt gehört. */
	public boolean otherSelected() {
		return otherSelected;
	}

	/** Die nächsten offenen Schritte nach dem aktuellen. */
	public List<Entry> next(int max) {
		List<Entry> out = new ArrayList<>();
		for (Entry e : plan) {
			if (out.size() >= max) break;
			if (e != current && e.remaining() > 0) out.add(e);
		}
		return out;
	}

	public Entry find(String key) {
		for (Entry e : plan) if (e.step().key().equals(key)) return e;
		for (Entry e : finished) if (e.step().key().equals(key)) return e;
		return null;
	}

	/** "Bestätigen" sperren: das gewählte Paar hat sein Ziel erreicht. */
	public boolean locked() {
		return current != null && current.selected() && current.state() == State.TARGET_REACHED;
	}

	/** Gehört ein Ergebnis nicht zum gewählten Schritt? (Dann hält der Helfer den Klick auf.) */
	public boolean wrongResult(Shard clicked) {
		return current != null && current.selected() && clicked != null && !clicked.equals(current.step().result());
	}
}
