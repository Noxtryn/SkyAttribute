package dev.skyattribute.fusion;

import dev.skyattribute.data.Shard;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Ergebnis des Rechners für ein Ziel: Baum, Sammel-Liste, Fusion-Schritte, Reste, Zusammenfassung. Unveränderlich gedacht. */
public final class Plan {
	public enum Method {
		STOCK, DIRECT, FUSION, UNREACHABLE
	}

	/** Ein Knoten im Baum. */
	public static final class Node {
		public final Shard shard;
		/** Bedarf an diesem Knoten (vor Abzug des Bestands). */
		public final int need;
		/** Davon aus dem Bestand bzw. aus Resten früherer Fusionen. */
		public int fromStock, fromLeftover;
		public Method method;
		/** Fusion: Zutaten, Menge je Fusion, Zahl der Fusionen, Verbrauch je Seite, Überschuss. */
		public Shard a, b;
		public int amountPerFusion, fusions, consumeA, consumeB, leftover;
		/** Direkt sammeln: so viele. */
		public int collect;
		/** Festgehaltenes Rezept benutzt. */
		public boolean pinned;
		/** Nicht erreichbar: warum (ausgeschlossene Quellen). */
		public List<String> reasons = List.of();
		public final List<Node> children = new ArrayList<>();
		public final int depth;

		Node(Shard shard, int need, int depth) {
			this.shard = shard;
			this.need = need;
			this.depth = depth;
		}

		/** Noch zu beschaffen nach Bestand und Resten. */
		public int rest() {
			return need - fromStock - fromLeftover;
		}
	}

	/** Ein Eintrag der Sammel-Liste. */
	public record Collect(Shard shard, int amount, double hours, String region, String kind, String place) {}

	/**
	 * Ein Fusion-Schritt: {@code fusions} mal {@code consumeA/fusions} A + B -> {@code produced} Ergebnis; {@code perFusion} =
	 * Ergebnis je Fusion laut Daten (ohne Pure Reptile).
	 */
	public record Step(int fusions, Shard a, int consumeA, Shard b, int consumeB, Shard result, int produced, int perFusion) {
		@Override
		public String toString() {
			if (a == b) return fusions + " × : " + (consumeA + consumeB) + " " + a.name() + " → " + produced + " " + result.name();
			return fusions + " × : " + consumeA + " " + a.name() + " + " + consumeB + " " + b.name() + " → " + produced + " " + result.name();
		}
	}

	/** Erstes Ziel (bei mehreren Zielen: das erste); null, wenn es keins gibt. */
	public final Shard target;
	public final int amount;
	public final Node root;
	/** Alle Ziele (je ein Baum), gemeinsamer Bestand und gemeinsame Reste. */
	public final List<Node> roots;
	public final List<Collect> collect;
	public final List<Step> steps;
	/** Shard -> Anzahl, die am Ende übrig bleibt (Überschuss aus Fusionen). */
	public final Map<Shard, Integer> leftovers;
	public final List<Node> unreachable;
	public final int totalCollect, totalFusions;
	public final double hours;
	public final long millis;

	Plan(List<Node> roots, List<Collect> collect, List<Step> steps, Map<Shard, Integer> leftovers, List<Node> unreachable, long millis) {
		this.roots = List.copyOf(roots);
		this.root = roots.isEmpty() ? null : roots.get(0);
		this.target = root == null ? null : root.shard;
		this.amount = root == null ? 0 : root.need;
		this.collect = List.copyOf(collect);
		this.steps = List.copyOf(steps);
		this.leftovers = new LinkedHashMap<>(leftovers);
		this.unreachable = List.copyOf(unreachable);
		int tc = 0, tf = 0;
		double h = 0;
		for (Collect c : collect) {
			tc += c.amount();
			h += c.hours();
		}
		for (Step s : steps) tf += s.fusions();
		this.totalCollect = tc;
		this.totalFusions = tf;
		this.hours = h;
		this.millis = millis;
	}

	public boolean reachable() {
		return unreachable.isEmpty();
	}

	/** Lesbarer Text (für Tests, Bericht und Vergleich). */
	public String describe() {
		StringBuilder sb = new StringBuilder();
		for (Node r : roots) sb.append("Goal: ").append(r.need).append(" × ").append(r.shard.name()).append(" (").append(r.shard.id()).append(")\n");
		if (!reachable()) {
			sb.append("NOT REACHABLE with this playstyle:\n");
			for (Node n : unreachable) sb.append("  ").append(n.shard.name()).append(": ").append(String.join(", ", n.reasons)).append('\n');
			return sb.toString();
		}
		sb.append(String.format(java.util.Locale.ROOT, "Collect %d shards, %d fusions, about %.1f h (estimate)%n", totalCollect, totalFusions, hours));
		for (Node r : roots) tree(sb, r, 0);
		sb.append("Collect:\n");
		for (Collect c : collect) {
			sb.append(String.format(java.util.Locale.ROOT, "  [%s] %d × %s (%s%s) ~%.1f h%n", c.region(), c.amount(), c.shard().name(), c.kind(),
					c.place() == null ? "" : ", " + c.place(), c.hours()));
		}
		sb.append("Steps:\n");
		for (Step s : steps) sb.append("  ").append(s).append('\n');
		if (!leftovers.isEmpty()) {
			sb.append("Left over:");
			leftovers.forEach((k, v) -> sb.append(' ').append(v).append(' ').append(k.name()).append(';'));
			sb.append('\n');
		}
		return sb.toString();
	}

	private static void tree(StringBuilder sb, Node n, int d) {
		sb.append("  ".repeat(d + 1)).append(n.need).append(" × ").append(n.shard.name());
		if (n.fromStock > 0) sb.append(" (have ").append(n.fromStock).append(')');
		if (n.fromLeftover > 0) sb.append(" (left over ").append(n.fromLeftover).append(')');
		switch (n.method) {
			case STOCK -> sb.append(" – from stock");
			case DIRECT -> sb.append(" – collect ").append(n.collect);
			case FUSION -> sb.append(" – ").append(n.fusions).append(" fusions").append(n.leftover > 0 ? ", +" + n.leftover + " spare" : "");
			case UNREACHABLE -> sb.append(" – not reachable");
		}
		sb.append('\n');
		for (Node c : n.children) tree(sb, c, d + 1);
	}
}
