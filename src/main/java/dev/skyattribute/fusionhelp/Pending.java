package dev.skyattribute.fusionhelp;

import java.util.ArrayList;
import java.util.List;

/**
 * Fusionen, die der Plan noch nicht kennt: Der Plan rechnet im Hintergrund mit einem Bestand-Stand. Bis ein Plan mit dem
 * Stand nach der Fusion da ist, zieht die Warteschlange diese Fusionen (und ihre Ausbeute) selbst ab. So sperrt der Helfer
 * am Ziel sofort und nicht erst nach der neuen Rechnung.
 */
public final class Pending {
	private record P(String key, int fusions, int outputs, long revision) {}

	private final List<P> list = new ArrayList<>();

	/** Eine Fusion: Schritt, Ausbeute (auch doppelt), Bestand-Stand danach. */
	public void add(String key, int fusions, int outputs, long revisionAfter) {
		list.add(new P(key, fusions, outputs, revisionAfter));
	}

	/** Alles vergessen, was der Plan mit Stand {@code planRevision} schon enthält. */
	public void dropUpTo(long planRevision) {
		list.removeIf(p -> p.revision <= planRevision);
	}

	public int fusions(String key) {
		int n = 0;
		for (P p : list) if (p.key.equals(key)) n += p.fusions;
		return n;
	}

	public int outputs(String key) {
		int n = 0;
		for (P p : list) if (p.key.equals(key)) n += p.outputs;
		return n;
	}

	public boolean isEmpty() {
		return list.isEmpty();
	}

	public void clear() {
		list.clear();
	}
}
