package dev.skyattribute.data;

import java.util.ArrayList;
import java.util.List;

/**
 * Alle Fusions-Rezepte, in beide Richtungen abfragbar. Speichersparend als gepackte int-Arrays:
 * je Eintrag (Menge << 20) | (x << 10) | y, Indizes < 1024.
 */
public final class Recipes {
	/** Ein Rezept: {@code a} + {@code b} ergibt {@code amount} mal {@code result}. */
	public record Recipe(int result, int amount, int a, int b) {}

	/** Eine Verwendung: zusammen mit {@code partner} ergibt es {@code amount} mal {@code result}. */
	public record Use(int result, int amount, int partner) {}

	private final int[][] byResult; // je Ergebnis: (Menge, a, b)
	private final int[][] byInput;  // je Eingabe: (Menge, Ergebnis, Partner)
	private final int total;

	Recipes(int[][] byResult) {
		this.byResult = byResult;
		int n = byResult.length;
		int[] counts = new int[n];
		int t = 0;
		for (int[] list : byResult) {
			for (int p : list) {
				int a = (p >>> 10) & 1023, b = p & 1023;
				counts[a]++;
				if (b != a) counts[b]++;
				t++;
			}
		}
		total = t;
		byInput = new int[n][];
		for (int i = 0; i < n; i++) byInput[i] = new int[counts[i]];
		int[] fill = new int[n];
		for (int r = 0; r < n; r++) {
			for (int p : byResult[r]) {
				int amt = p >>> 20, a = (p >>> 10) & 1023, b = p & 1023;
				byInput[a][fill[a]++] = (amt << 20) | (r << 10) | b;
				if (b != a) byInput[b][fill[b]++] = (amt << 20) | (r << 10) | a;
			}
		}
	}

	static int pack(int amount, int x, int y) {
		return (amount << 20) | (x << 10) | y;
	}

	/** Zahl aller Rezepte (Eingabe-Paare). */
	public int size() {
		return total;
	}

	/** Woraus entsteht {@code result}? */
	public List<Recipe> producing(int result) {
		int[] l = byResult[result];
		List<Recipe> out = new ArrayList<>(l.length);
		for (int p : l) out.add(new Recipe(result, p >>> 20, (p >>> 10) & 1023, p & 1023));
		return out;
	}

	public int producingCount(int result) {
		return byResult[result].length;
	}

	/** Wozu taugt {@code input}? (jede Fusion, in der es vorkommt) */
	public List<Use> usesOf(int input) {
		int[] l = byInput[input];
		List<Use> out = new ArrayList<>(l.length);
		for (int p : l) out.add(new Use((p >>> 10) & 1023, p >>> 20, p & 1023));
		return out;
	}

	public int usesCount(int input) {
		return byInput[input].length;
	}
}
