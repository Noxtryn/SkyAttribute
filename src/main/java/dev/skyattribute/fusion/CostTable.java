package dev.skyattribute.fusion;

import dev.skyattribute.data.Rarity;
import dev.skyattribute.data.Recipes;
import dev.skyattribute.data.Shard;
import dev.skyattribute.data.ShardData;

import java.util.Arrays;
import java.util.PriorityQueue;

/**
 * Aufwand je Shard in Stunden (geschätzt), für alle Shards auf einmal. Aufwand = kleinerer Wert aus "direkt sammeln"
 * und dem billigsten Rezept: (Verbrauch A × Aufwand A + Verbrauch B × Aufwand B) / Ergebnis-Menge.
 *
 * Verfahren (Knuth-Erweiterung von Dijkstra): Shards werden in Reihenfolge ihres Aufwands "fertig"; ein Rezept zählt nur,
 * wenn beide Zutaten schon fertig sind. Dadurch zeigen die gewählten Rezepte nie im Kreis, und jeder Weg ist endlich.
 * Rezepte, die ihr eigenes Ergebnis verbrauchen, zählen nie. Gleiche Eingabe ergibt immer dieselbe Tabelle
 * (Gleichstand: kleinerer Index zuerst).
 * Optimal, weil bei jedem Rezept der Verbrauch je Seite (fuse amount) mindestens so groß ist wie die Ergebnis-Menge:
 * dann ist ein Ergebnis nie billiger als eine seiner Zutaten (geprüft im Test über alle 131 312 Rezepte).
 */
public final class CostTable {
	public static final int DIRECT = -1, UNREACHABLE = -2;

	/** Standard-Fangrate (Shards pro Stunde) je Seltenheit, wenn die Daten keine nennen. ANNAHME. */
	public static double defaultRate(Rarity r) {
		return switch (r) {
			case COMMON -> 60;
			case UNCOMMON -> 30;
			case RARE -> 12;
			case EPIC -> 5;
			case LEGENDARY -> 2;
		};
	}

	private final ShardData data;
	private final Playstyle playstyle;
	private final String key;
	final double[] cost;
	final double[] direct;
	/** Gewähltes Rezept: Zutat A, Zutat B, Menge; oder method DIRECT / UNREACHABLE. */
	final int[] method, inA, inB, amount;
	private final long millis;

	private CostTable(ShardData data, Playstyle playstyle) {
		this.data = data;
		this.playstyle = playstyle.copy();
		this.key = playstyle.key();
		int n = data.size();
		cost = new double[n];
		direct = new double[n];
		method = new int[n];
		inA = new int[n];
		inB = new int[n];
		amount = new int[n];
		long t = System.nanoTime();
		compute();
		millis = (System.nanoTime() - t) / 1_000_000;
	}

	public static CostTable compute(ShardData data, Playstyle playstyle) {
		return new CostTable(data, playstyle);
	}

	/** Shards pro Stunde beim direkten Sammeln (eigene Rate > Daten > Standard). ANNAHME: die Rate der Daten ist pro Stunde. */
	public static double rate(Shard s, Playstyle p) {
		Double custom = p.customRates.get(s.id());
		if (custom != null && custom > 0) return custom; // eigene Rate von Hand geht vor
		Double measured = p.measuredRates.get(s.id());
		if (measured != null && measured > 0) return measured; // im Spiel gemessen (HUD)
		if (s.rate() != null && s.rate() > 0) return s.rate();
		return defaultRate(s.rarity());
	}

	private void compute() {
		int n = data.size();
		Arrays.fill(cost, Double.POSITIVE_INFINITY);
		Arrays.fill(method, UNREACHABLE);
		boolean[] done = new boolean[n];
		PriorityQueue<double[]> pq = new PriorityQueue<>((x, y) -> x[0] != y[0] ? Double.compare(x[0], y[0]) : Double.compare(x[1], y[1]));
		for (Shard s : data.all()) {
			int i = s.index();
			if (playstyle.directAllowed(s)) {
				direct[i] = 1.0 / rate(s, playstyle);
				cost[i] = direct[i];
				method[i] = DIRECT;
				pq.add(new double[] {cost[i], i});
			} else {
				direct[i] = Double.POSITIVE_INFINITY;
			}
		}
		Recipes rec = data.recipes();
		while (!pq.isEmpty()) {
			double[] top = pq.poll();
			int u = (int) top[1];
			if (done[u] || top[0] > cost[u]) continue;
			done[u] = true;
			for (Recipes.Use use : rec.usesOf(u)) {
				int r = use.result(), p = use.partner();
				if (done[r] || r == u || r == p || !done[p]) continue;
				double c = recipeCost(u, p, use.amount());
				// Gleichstand: das bisher gewählte bleibt (Reihenfolge ist fest -> gleiche Eingabe, gleicher Weg)
				if (c < cost[r] - 1e-12) {
					cost[r] = c;
					method[r] = 0;
					inA[r] = Math.min(u, p);
					inB[r] = Math.max(u, p);
					amount[r] = use.amount();
					pq.add(new double[] {c, r});
				}
			}
		}
	}

	/** Aufwand eines Rezepts mit den aktuellen Werten der Tabelle. */
	public double recipeCost(int a, int b, int amt) {
		Shard sa = data.get(a), sb = data.get(b);
		return (sa.fuseAmount() * cost[a] + sb.fuseAmount() * cost[b]) / Math.max(1, amt);
	}

	public ShardData data() {
		return data;
	}

	public Playstyle playstyle() {
		return playstyle;
	}

	/** Schlüssel des Playstyles, mit dem gerechnet wurde. */
	public String key() {
		return key;
	}

	/** Rechenzeit in ms. */
	public long millis() {
		return millis;
	}

	/** Aufwand in Stunden je Shard (unendlich = nicht erreichbar). */
	public double cost(int shard) {
		return cost[shard];
	}

	public double directCost(int shard) {
		return direct[shard];
	}

	public boolean reachable(int shard) {
		return method[shard] != UNREACHABLE;
	}

	/** DIRECT, UNREACHABLE oder 0 (Fusion, dann {@link #recipeA}/{@link #recipeB}/{@link #recipeAmount}). */
	public int method(int shard) {
		return method[shard];
	}

	public int recipeA(int shard) {
		return inA[shard];
	}

	public int recipeB(int shard) {
		return inB[shard];
	}

	public int recipeAmount(int shard) {
		return amount[shard];
	}
}
