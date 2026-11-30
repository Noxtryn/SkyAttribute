package dev.skyattribute.fusionhelp;

import dev.skyattribute.data.Shard;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import java.util.function.ToIntFunction;

/**
 * Zählt mit: eine erkannte Fusion erhöht den Zähler ihres Schritts, merkt sie bis zur nächsten Plan-Rechnung vor und meldet
 * "Schritt fertig" bzw. "Plan fertig". Der Hinweis "You can fuse …" kommt einmal je Schritt. Ohne Minecraft.
 */
public final class FuseTracker {
	public enum Kind {STEP_DONE, PLAN_FUSED}

	public record Event(Kind kind, FuseStep step) {}

	private final FuseProgress progress;
	private final Pending pending = new Pending();

	public FuseTracker(FuseProgress progress) {
		this.progress = progress;
	}

	public FuseProgress progress() {
		return progress;
	}

	public Pending pending() {
		return pending;
	}

	/**
	 * Warteschlange zum aktuellen Plan. {@code planRevision} = Bestand-Stand, mit dem der Plan gerechnet wurde. Wird ein
	 * fertiger Schritt wieder gebraucht (neues Ziel), beginnt er eine neue Runde.
	 */
	public FuseQueue queue(List<FuseStep> steps, long planRevision, ToIntFunction<String> stock, Function<String, Shard> byId, Shard selA,
			Shard selB, long now) {
		pending.dropUpTo(planRevision);
		for (FuseStep s : steps) {
			FuseProgress.Rec r = progress.get(s.key());
			if (r != null && r.reached && FuseQueue.remaining(s, pending) > 0) {
				r.done = 0;
				r.reached = false;
				r.hinted = false;
				r.updated = now;
				progress.revision++;
			}
		}
		return FuseQueue.build(steps, progress, pending, stock, byId, selA, selB);
	}

	/**
	 * Eine Fusion des Schritts {@code step} ist passiert. {@code outputs} = Ausbeute laut Spiel (bei Pure Reptile auch
	 * doppelt), {@code revisionAfter} = Bestand-Stand nach dem Verbuchen, {@code stockAfter} = Bestand danach.
	 */
	public List<Event> fused(FuseStep step, int outputs, long revisionAfter, List<FuseStep> steps, ToIntFunction<String> stockAfter,
			Function<String, Shard> byId, long now) {
		boolean planOpenBefore = FuseQueue.build(steps, progress, pending, stockAfter, byId, null, null).plan().stream()
				.anyMatch(e -> e.remaining() > 0);
		FuseProgress.Rec r = progress.of(step, now);
		r.done++;
		r.updated = now;
		progress.revision++;
		pending.add(step.key(), 1, Math.max(0, outputs), revisionAfter);
		List<Event> ev = new ArrayList<>();
		FuseQueue q = FuseQueue.build(steps, progress, pending, stockAfter, byId, null, null);
		FuseQueue.Entry e = q.find(step.key());
		if ((e == null || e.remaining() == 0) && !r.reached) {
			r.reached = true;
			ev.add(new Event(Kind.STEP_DONE, step));
		}
		if (planOpenBefore && q.planDone()) ev.add(new Event(Kind.PLAN_FUSED, step));
		return ev;
	}

	/** Hinweise "You can fuse 12 × Newt" für Schritte, deren Zutaten jetzt alle da sind (einmal je Schritt). */
	public List<String> readyHints(FuseQueue q, long now) {
		List<String> out = new ArrayList<>();
		for (FuseQueue.Entry e : q.plan()) {
			if (!e.allThere()) continue;
			FuseProgress.Rec r = progress.of(e.step(), now);
			if (r.hinted) continue;
			r.hinted = true;
			progress.revision++;
			out.add("You can fuse " + e.remaining() + " × " + e.step().result().name());
		}
		return out;
	}
}
