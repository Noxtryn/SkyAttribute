package dev.skyattribute.assistant;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Unscharfe Suche von Namen (Shards, Attribute, Stats, Inseln) in einem Satz mit Tippfehlern. Vergleicht Wortfenster
 * (1–3 Wörter) mit jedem Namen über die Editierdistanz; nicht überlappende beste Treffer werden gewählt.
 * Gleich gute Treffer für dasselbe Fenster = mehrdeutig (dann fragt der Assistent nach).
 */
final class Fuzzy {
	/** Ein Kandidat: Name (klein) und was er bedeutet (z. B. Shard-ID oder Stat). */
	record Entry(String name, String value) {}

	/** Ein Treffer: Wortbereich [start, end), Wert, Ähnlichkeit, gleich gute Alternativen. */
	record Match(int start, int end, String value, double score, List<String> alternatives) {
		boolean ambiguous() {
			return !alternatives.isEmpty();
		}
	}

	private Fuzzy() {}

	static int distance(String a, String b) {
		int n = a.length(), m = b.length();
		int[] prev = new int[m + 1], cur = new int[m + 1], prev2 = new int[m + 1];
		for (int j = 0; j <= m; j++) prev[j] = j;
		for (int i = 1; i <= n; i++) {
			cur[0] = i;
			for (int j = 1; j <= m; j++) {
				int cost = a.charAt(i - 1) == b.charAt(j - 1) ? 0 : 1;
				int v = Math.min(Math.min(cur[j - 1] + 1, prev[j] + 1), prev[j - 1] + cost);
				// Vertauschung zweier Buchstaben zählt als ein Fehler
				if (i > 1 && j > 1 && a.charAt(i - 1) == b.charAt(j - 2) && a.charAt(i - 2) == b.charAt(j - 1)) v = Math.min(v, prev2[j - 2] + 1);
				cur[j] = v;
			}
			int[] t = prev2;
			prev2 = prev;
			prev = cur;
			cur = t;
		}
		return prev[m];
	}

	static double similarity(String a, String b) {
		if (a.equals(b)) return 1;
		int max = Math.max(a.length(), b.length());
		return max == 0 ? 0 : 1 - (double) distance(a, b) / max;
	}

	/** Mindest-Ähnlichkeit je nach Länge: kurze Namen nur exakt, lange dürfen mehr Fehler haben. */
	static double threshold(int len) {
		if (len <= 3) return 1.0;
		if (len <= 5) return 0.79;
		if (len <= 8) return 0.74;
		return 0.72;
	}

	/**
	 * Findet nicht überlappende Treffer in {@code tokens}. {@code skip[i]}: Wort i ist schon vergeben (z. B. von einem Stat).
	 * {@code stop}: Füllwörter, mit denen ein Fenster nicht beginnen oder enden darf.
	 */
	static List<Match> find(List<String> tokens, boolean[] skip, List<Entry> entries, java.util.Set<String> stop, boolean allowPrefix) {
		List<Match> raw = new ArrayList<>();
		int n = tokens.size();
		for (int len = 3; len >= 1; len--) {
			for (int s = 0; s + len <= n; s++) {
				boolean bad = false;
				for (int k = s; k < s + len; k++) if (skip[k] || tokens.get(k).matches("\\d+")) bad = true;
				if (bad || stop.contains(tokens.get(s)) || stop.contains(tokens.get(s + len - 1))) continue;
				String w = String.join(" ", tokens.subList(s, s + len));
				// beste Werte für dieses Fenster
				double best = 0;
				List<String> bestVals = new ArrayList<>();
				for (Entry e : entries) {
					double sc = similarity(w, e.name);
					if (sc < threshold(e.name.length())) {
						// Präfix: "phan" -> Phanpyre, Phanflare (nur einzelne Wörter, mindestens 4 Buchstaben)
						if (allowPrefix && len == 1 && w.length() >= 4 && e.name.startsWith(w) && e.name.length() > w.length()) sc = 0.7;
						else continue;
					}
					if (sc > best + 1e-9) {
						best = sc;
						bestVals.clear();
						bestVals.add(e.value);
					} else if (Math.abs(sc - best) <= 1e-9 && !bestVals.contains(e.value)) {
						bestVals.add(e.value);
					}
				}
				if (best > 0) raw.add(new Match(s, s + len, bestVals.get(0), best, List.copyOf(bestVals.subList(1, bestVals.size()))));
			}
		}
		// beste zuerst, bei Gleichstand längere Fenster
		raw.sort(Comparator.comparingDouble((Match m) -> -m.score()).thenComparingInt(m -> -(m.end() - m.start())).thenComparingInt(Match::start));
		List<Match> out = new ArrayList<>();
		boolean[] used = new boolean[n];
		for (Match m : raw) {
			boolean free = true;
			for (int k = m.start(); k < m.end(); k++) if (used[k]) free = false;
			if (!free) continue;
			for (int k = m.start(); k < m.end(); k++) used[k] = true;
			out.add(m);
		}
		out.sort(Comparator.comparingInt(Match::start));
		return out;
	}
}
