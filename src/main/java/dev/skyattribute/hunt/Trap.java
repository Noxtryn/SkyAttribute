package dev.skyattribute.hunt;

/**
 * Eine Falle (Huntrap) mit dem, was die Mod über sie weiß: Nummer, Insel, Stelle, wann platziert, Zustand und was das Spiel
 * dazu sagt. Ohne Minecraft. Nichts hier ist erfunden: Felder, die das Spiel nicht nennt, bleiben leer (0, "", keine Stelle).
 */
public final class Trap {
	/** Platziert, voll (laut Spiel) oder eingesammelt (bleibt kurz in der Liste, zählt aber nirgends mit). */
	public enum State {PLACED, FULL, COLLECTED}

	/** Eigene fortlaufende Kennung (bleibt, auch wenn die Nummer später aus dem Spiel korrigiert wird). */
	public long id;
	/** Nummer aus dem Spiel ("Huntrap #2"); 0 = unbekannt. */
	public int number;
	/** true: die Nummer stammt aus dem Spiel (Toolkit/Tab); false: beim Platzieren geschätzt (kleinste freie Nummer). */
	public boolean numberKnown;
	/** Insel (oberste Region), auf der sie liegt; leer = unbekannt. */
	public String island = "";
	public boolean hasPos;
	public int x, y, z;
	/** Platziert um (Millisekunden); 0 = unbekannt (z. B. nur im Toolkit gesehen). */
	public long placedAt;
	public State state = State.PLACED;
	/** Wann der Zustand zuletzt gelesen oder geändert wurde. */
	public long stateAt;
	/** Was das Spiel dazu sagt (Tab-Liste/Toolkit), z. B. "5m 10s" oder "Full"; leer = nichts. */
	public String info = "";
	public long infoAt;
	/** Wann das Spiel zuletzt ausdrücklich "leer" gesagt hat (Tab "Trap 1: Empty", Toolkit); 0 = nie. */
	public long emptyAt;

	public boolean active() {
		return state != State.COLLECTED;
	}

	public boolean full() {
		return state == State.FULL;
	}

	/** Abstand (Blöcke) zur Stelle; -1 ohne Stelle. */
	public double distanceTo(double px, double py, double pz) {
		if (!hasPos) return -1;
		double dx = x + 0.5 - px, dy = y - py, dz = z + 0.5 - pz;
		return Math.sqrt(dx * dx + dy * dy + dz * dz);
	}

	Trap copy() {
		Trap t = new Trap();
		t.id = id;
		t.number = number;
		t.numberKnown = numberKnown;
		t.island = island;
		t.hasPos = hasPos;
		t.x = x;
		t.y = y;
		t.z = z;
		t.placedAt = placedAt;
		t.state = state;
		t.stateAt = stateAt;
		t.info = info;
		t.infoAt = infoAt;
		t.emptyAt = emptyAt;
		return t;
	}

	@Override
	public String toString() {
		return "Trap#" + number + (numberKnown ? "" : "?") + " " + state + (island.isEmpty() ? "" : " @" + island)
				+ (hasPos ? " (" + x + "," + y + "," + z + ")" : "") + (info.isEmpty() ? "" : " [" + info + "]");
	}
}
