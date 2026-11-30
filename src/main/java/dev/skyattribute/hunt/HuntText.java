package dev.skyattribute.hunt;

import dev.skyattribute.hud.HudBuilder;

import java.util.Locale;

/**
 * Die Texte der Jäger-Werkzeuge an einer Stelle (HUD-Zeile, Profil-Blöcke, Nächste Schritte): kurz, und nur, was das Spiel
 * gesagt hat. Ohne Minecraft, getestet ({@code HuntTest}). Der Assistent hat seine Sätze in {@code assistant.Texts}.
 */
public final class HuntText {
	private HuntText() {}

	/** "just now", "45 s", "12 min", "2 h 05 min" (aus einer Dauer in Millisekunden). */
	public static String age(long millis) {
		long s = Math.max(0, millis) / 1000;
		return s < 10 ? "just now" : HudBuilder.time(s);
	}

	/** "12 min ago" bzw. "just now". */
	public static String ago(long millis) {
		String a = age(millis);
		return a.equals("just now") ? a : a + " ago";
	}

	/**
	 * Die eine Zeile im HUD: "Traps 3/5 · 2 full" (voll laut Spiel), sonst die Restzeit, die das Spiel genannt hat ("· #2 5m 10s"),
	 * sonst nur "· placed 12 min ago" (die älteste nicht volle Falle). Leer, wenn es hier keine Falle gibt.
	 */
	public static String trapLine(TrapBook.Summary s, long now) {
		if (s == null || !s.any()) return "";
		String base = "Traps " + s.placed() + (s.max() > 0 ? "/" + s.max() : "");
		if (s.full() > 0) return base + " · " + s.full() + " full";
		if (s.timed() != null) return base + " · #" + s.timed().number + " " + TrapReader.time(s.timed().info);
		if (s.oldestPlacedAt() > 0) return base + " · placed " + ago(now - s.oldestPlacedAt());
		return base;
	}

	/** Nächster Schritt nach der HUNT-Zeile, wenn das Spiel keine Nummern nennt: "Collect 4 full traps". */
	public static String collectStep(int n) {
		return n == 1 ? "Collect 1 full trap" : "Collect " + n + " full traps";
	}

	/** Wie man einsammelt (Wiki: ein Klick auf die HUNT-Zeile holt die Shards); die Mod klickt nie selbst. */
	public static final String COLLECT_HINT = "Click the HUNT line in chat to collect them – SkyAttribute never clicks it for you.";

	/** Der nächste Schritt für eine volle Falle: "Empty trap #2" (ohne Nummer: "Empty the full trap"). */
	public static String emptyStep(Trap t) {
		return t.number > 0 ? "Empty trap #" + t.number : "Empty the full trap";
	}

	/** Nächster Schritt mit Ort: "Empty trap #2 (Galatea)". */
	public static String emptyStepAt(Trap t) {
		return emptyStep(t) + (t.island.isEmpty() ? "" : " (" + t.island + ")");
	}

	/** Zustand einer Falle für die Liste: "full", "5m 10s left" (nur, wenn das Spiel es vor kurzem genannt hat), "placed 12 min ago", "placed". */
	public static String trapState(Trap t, long now) {
		if (t.full()) return "full";
		if (!t.info.isEmpty() && TrapReader.time(t.info) != null && now - t.infoAt < 120_000) return t.info + " left";
		return t.placedAt > 0 ? "placed " + ago(now - t.placedAt) : "placed";
	}

	/** Eine Zeile der Fallen-Liste: "#2 · full" / "#1 · 5m 10s left" / "#3 · placed 12 min ago". */
	public static String trapRow(Trap t, long now) {
		return (t.number > 0 ? "#" + t.number : "Trap") + " · " + trapState(t, now);
	}

	/** Die Insel einer Falle: Name oder "island unknown". */
	public static String island(Trap t) {
		return t.island.isEmpty() ? "island unknown" : t.island;
	}

	/** Die Sitzungszeile im ausführlichen HUD: "Session 142 shards · 3 h 05 min · 46/h". Leer ohne Fang. */
	public static String sessionLine(HuntSession.Part p) {
		if (p == null || p.count() <= 0) return "";
		StringBuilder b = new StringBuilder("Session ").append(p.count()).append(p.count() == 1 ? " shard" : " shards");
		if (p.activeMillis() >= 60_000) b.append(" · ").append(HudBuilder.time(p.activeMillis() / 1000));
		if (p.measured()) b.append(" · ").append(HudBuilder.rate(p.perHour()));
		return b.toString();
	}

	/** Shards pro Stunde als Zahl: "46/h" oder "—", solange zu wenig gemessen ist. */
	public static String rateText(HuntSession.Part p) {
		return p != null && p.measured() ? HudBuilder.rate(p.perHour()) : "—";
	}

	/** "88.9 %" (so wie das Spiel es nennt) oder "Max". */
	public static String percent(Milestones.Row r) {
		if (r.max()) return "Max";
		return String.format(Locale.ROOT, "%.1f %%", r.percent());
	}
}
