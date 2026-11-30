package dev.skyattribute.hunt;

/**
 * Was die Jäger-Werkzeuge in die bestehende HUD-Karte schreiben: die Zeile mit den Fallen dieser Insel, die Zeile der Sitzung (nur
 * im ausführlichen HUD) und der nächste Schritt für eine volle Falle. Keine eigene Karte. Ohne Minecraft, getestet
 * ({@code HuntTest}).
 *
 * @param region     Name der Region für die Kopfzeile, wenn der Plan nichts zu zeigen hat (sonst null)
 * @param traps      "Traps 3/5 · 2 full" oder leer
 * @param trapsFull  mindestens eine Falle hier ist voll (laut Spiel)
 * @param session    "Session 142 shards · 46/h" oder leer
 * @param step       "Empty trap #2" oder leer (nächster Schritt für eine volle Falle hier)
 */
public record HuntHud(String region, String traps, boolean trapsFull, String session, String step) {
	public static final HuntHud EMPTY = new HuntHud(null, "", false, "", "");

	public boolean empty() {
		return traps.isEmpty() && session.isEmpty();
	}

	/**
	 * @param summary     Fallen auf der Insel des Spielers (null = keine)
	 * @param part        die Sitzung (null = keine)
	 * @param showTraps   Einstellung "Fallen im HUD"
	 * @param showSession Einstellung "Sitzung im HUD" und ausführliches HUD
	 */
	public static HuntHud build(String region, TrapBook.Summary summary, HuntSession.Part part, boolean showTraps, boolean showSession, long now) {
		String traps = showTraps ? HuntText.trapLine(summary, now) : "";
		boolean full = showTraps && summary != null && summary.full() > 0;
		// eine bekannte volle Falle: "Empty trap #2"; nur die Zahl der HUNT-Zeile: "Collect 2 full traps"
		String step = !showTraps || summary == null ? "" : summary.nextFull() != null ? HuntText.emptyStep(summary.nextFull())
				: summary.full() > 0 ? HuntText.collectStep(summary.full()) : "";
		String session = showSession ? HuntText.sessionLine(part) : "";
		return new HuntHud(region, traps, full, session, step);
	}
}
