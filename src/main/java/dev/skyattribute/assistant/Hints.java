package dev.skyattribute.assistant;

import dev.skyattribute.fusion.Plan;
import dev.skyattribute.planner.PlanResult;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * Hinweise von sich aus, oben im Panel: was ich jetzt syphonen oder fusionieren kann, welcher Verstärker Zeit sparen würde,
 * welche Ziele mit meinem Playstyle nicht erreichbar sind. Höchstens drei; weggeklickte ({@code dismissed}) bleiben weg.
 * Nur bei Änderung des Plans neu berechnen. Ohne Minecraft.
 */
public final class Hints {
	/** Ein Hinweis: Schlüssel (zum Wegklicken), Text, optionale Frage für den Knopf. */
	public record Hint(String key, String text, String ask) {}

	private Hints() {}

	public static List<Hint> compute(PlanResult r, Set<String> dismissed) {
		List<Hint> out = new ArrayList<>();
		if (r == null || r.empty()) return out;
		for (PlanResult.NextStep s : r.nextSteps) {
			if (s.kind() == PlanResult.StepKind.SYPHON || s.kind() == PlanResult.StepKind.FUSE) {
				add(out, dismissed, new Hint("now:" + s.title(), Texts.t("hint.now", StepTexts.title(s)), Texts.t("ask.now")));
			}
		}
		for (PlanResult.NextStep s : r.nextSteps) {
			if (s.kind() == PlanResult.StepKind.SUGGEST) add(out, dismissed, new Hint("boost:" + s.title(), StepTexts.detail(s), "max hunter fortune"));
		}
		for (Plan.Node n : r.plan.unreachable) {
			add(out, dismissed, new Hint("unreach:" + n.shard.id(), Texts.t("how.unreachable", n.shard.name()),
					Texts.t("ask.why", n.shard.name().toLowerCase(java.util.Locale.ROOT))));
		}
		return out.size() > 3 ? List.copyOf(out.subList(0, 3)) : out;
	}

	private static void add(List<Hint> out, Set<String> dismissed, Hint h) {
		if (dismissed.contains(h.key()) || out.stream().anyMatch(x -> x.key().equals(h.key()))) return;
		out.add(h);
	}
}
