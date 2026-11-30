package dev.skyattribute.assistant;

import dev.skyattribute.planner.PlanResult;

import java.util.List;

import static dev.skyattribute.assistant.Texts.t;

/**
 * Nächste Schritte des Planers in der Gesprächssprache. Die Oberfläche (Planner, Home, HUD) zeigt weiter die englischen Texte des
 * Planers; der Assistent baut sie aus den Bausteinen ({@link PlanResult.NextStep#args()}) neu. Fehlen Bausteine, bleibt der Text
 * des Planers.
 */
final class StepTexts {
	private StepTexts() {}

	static String title(PlanResult.NextStep s) {
		List<String> a = s.args();
		return switch (s.kind()) {
			case SYPHON -> a.size() >= 2 ? t("step.syphon", a.get(0), a.get(1)) : s.title();
			case FUSE -> a.size() >= 2 ? t("step.fuse", a.get(0), a.get(1)) : s.title();
			case BOOSTER -> a.size() >= 2 ? t("step.booster", a.get(0), a.get(1)) : s.title();
			case SUGGEST -> t("step.suggest");
			case GATHER -> s.region() != null ? t("step.gather", s.region()) : s.title();
		};
	}

	static String detail(PlanResult.NextStep s) {
		List<String> a = s.args();
		return switch (s.kind()) {
			case SYPHON -> a.size() >= 4 ? t("step.syphon.detail", a.get(2)) + (a.get(3).isEmpty() ? "" : t("step.syphon.low")) : nz(s.detail());
			case FUSE -> a.size() >= 4 ? (a.get(3).isEmpty() ? t("step.fuse.have1", a.get(2)) : t("step.fuse.have2", a.get(2), a.get(3))) : nz(s.detail());
			case BOOSTER -> t("step.booster.detail");
			case SUGGEST -> a.isEmpty() ? nz(s.detail()) : t("step.suggest.detail", a.get(0), LocalAssistant.hours(s.hours()));
			case GATHER -> nz(s.detail()); // "12 × Newt, 3 × Grove": nur Zahlen und Namen
		};
	}

	private static String nz(String s) {
		return s == null ? "" : s;
	}
}
