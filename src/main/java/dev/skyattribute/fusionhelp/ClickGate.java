package dev.skyattribute.fusionhelp;

import dev.skyattribute.data.Shard;

/**
 * Schutz an der Fusion Machine: Ein Klick auf ein Ergebnis, das nicht zum Schritt gehört, und "Bestätigen" nach erreichtem
 * Ziel werden aufgehalten. Shift beim Klick lässt genau diesen Klick durch. Beides abschaltbar. Die Hilfstaste klickt nie
 * auf ein gesperrtes Ziel. Ohne Minecraft.
 */
public final class ClickGate {
	public enum Verdict {ALLOW, BLOCK_WRONG_RESULT, BLOCK_TARGET}

	private ClickGate() {}

	/** Klick auf "Bestätigen". */
	public static Verdict confirm(FuseQueue q, boolean shift, boolean lockEnabled) {
		if (!lockEnabled || !q.locked() || shift) return Verdict.ALLOW;
		return Verdict.BLOCK_TARGET;
	}

	/** Klick auf ein angebotenes Ergebnis. */
	public static Verdict result(FuseQueue q, Shard clicked, boolean shift, boolean guardEnabled) {
		if (!guardEnabled || shift || !q.wrongResult(clicked)) return Verdict.ALLOW;
		return Verdict.BLOCK_WRONG_RESULT;
	}

	/** Darf die Hilfstaste auf diesen markierten Slot klicken? Nie bei gesperrtem Ziel. */
	public static boolean key(FuseQueue q, boolean slotIsConfirm) {
		return !(slotIsConfirm && q.locked());
	}
}
