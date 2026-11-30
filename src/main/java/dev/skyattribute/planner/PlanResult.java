package dev.skyattribute.planner;

import dev.skyattribute.data.Effect;
import dev.skyattribute.data.Shard;
import dev.skyattribute.fusion.Plan;

import java.util.List;
import java.util.Map;

/** Ergebnis des Planers für ein Profil. Unveränderlich gedacht. */
public final class PlanResult {
	/** Bedarf je Attribut (über alle Ziele zusammengeführt). */
	public record Requirement(Shard shard, int currentLevel, int targetLevel, int keepAmount, int have, int need, List<String> goalIds) {}

	/** Syphon, das jetzt schon geht: Level von {@code from} auf {@code to}, verbraucht {@code shards}. */
	public record Syphon(Shard shard, int from, int to, int shards, boolean huntingLevelOk) {}

	/** Ein Eintrag der Stat-Summe: Shard, Effekt, Wert jetzt und auf dem Ziel-Level. */
	public record StatPart(Shard shard, Effect effect, double now, double target) {}

	/** Summe eines Stat-Ziels: ohne Bedingung und je Bedingung getrennt. */
	public record StatSummary(String goalId, String stat, double nowUnconditional, double targetUnconditional,
			Map<String, double[]> conditional, List<StatPart> parts) {}

	public enum StepKind {
		SYPHON, FUSE, BOOSTER, SUGGEST, GATHER
	}

	/**
	 * Ein Schritt der empfohlenen Reihenfolge. {@code title}/{@code detail} sind die englischen Texte der Oberfläche; {@code args}
	 * die Bausteine je Art, damit der Assistent den Schritt in der Gesprächssprache sagen kann (SYPHON: Shard, Level, Anzahl,
	 * "low" bei zu kleinem Hunting-Level; FUSE: Anzahl, Shard, A, B oder ""; BOOSTER: Attribut, Shard; SUGGEST: Plus).
	 */
	public record NextStep(StepKind kind, String title, String detail, Shard shard, String region, double hours, List<String> args) {
		public NextStep(StepKind kind, String title, String detail, Shard shard, String region, double hours) {
			this(kind, title, detail, shard, region, hours, List.of());
		}
	}

	public final List<Requirement> requirements;
	public final Plan plan;
	public final List<Syphon> syphon;
	public final List<String> warnings;
	public final Map<String, Double> goalProgress;
	public final double totalProgress;
	public final List<StatSummary> stats;
	public final List<NextStep> nextSteps;
	/** Geschätzte Sammelzeit mit Hunter Fortune (Stunden). */
	public final double hours;
	public final long millis;

	PlanResult(List<Requirement> requirements, Plan plan, List<Syphon> syphon, List<String> warnings, Map<String, Double> goalProgress,
			double totalProgress, List<StatSummary> stats, List<NextStep> nextSteps, double hours, long millis) {
		this.requirements = List.copyOf(requirements);
		this.plan = plan;
		this.syphon = List.copyOf(syphon);
		this.warnings = List.copyOf(warnings);
		this.goalProgress = Map.copyOf(goalProgress);
		this.totalProgress = totalProgress;
		this.stats = List.copyOf(stats);
		this.nextSteps = List.copyOf(nextSteps);
		this.hours = hours;
		this.millis = millis;
	}

	public boolean empty() {
		return requirements.isEmpty();
	}
}
