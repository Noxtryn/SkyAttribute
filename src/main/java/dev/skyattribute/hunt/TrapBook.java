package dev.skyattribute.hunt;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/**
 * Die Fallen eines SkyBlock-Profils: Insel, Stelle, Zeit, Zustand (platziert / voll / eingesammelt). Gefüttert von drei Quellen:
 * der Chatzeile beim Platzieren, dem Hunting Toolkit (sagt genau, welche Nummern liegen) und dem Tab-Widget "Shard Traps".
 * Ohne Minecraft, getestet ({@code HuntTest}).
 * <p>
 * <b>Regeln</b> (Annahmen, wo das Spiel nichts sagt): Beim Platzieren bekommt die Falle die kleinste freie Nummer (geschätzt, bis
 * Toolkit oder Tab die echte Nummer nennen). Nennt die Chatzeile "(k/5)" und das Buch kennt mehr als k, sind die überzähligen
 * eingesammelt (volle zuerst, dann die ältesten). Das Toolkit ist verbindlich: was dort nicht als platziert steht, ist eingesammelt.
 * Der Tab nennt volle Fallen (und Restzeiten); er ist nur dann vollständig, wenn er je Falle eine Zeile schreibt. Eine Falle auf einer
 * anderen oder unbekannten Insel entfernt der Tab nie. Nichts wird erfunden: kein Timer, keine Füllstände.
 * <p>
 * <b>HUNT-Zeile</b> (Phase 15): "HUNT - 4 of your Hunting Traps caught something!" nennt nur die Zahl. Liegen höchstens so viele Fallen, sind
 * sie alle voll (fehlen welche im Buch, kommen sie ohne Insel dazu); liegen mehr, bleibt es bei der Zahl ({@link #huntCount}), ohne einzelne
 * Fallen zu raten. "You also picked up the trap …" sammelt eine ein (eine volle, sonst die älteste; die Zeile sagt nicht, welche) und zählt die
 * Zahl herunter. Ein Text, den wir nicht kennen, setzt eine volle Falle nicht zurück; nur ein ausdrückliches "leer".
 * <p>
 * Alle Methoden sind synchronisiert; Rückgaben sind Kopien. Geschrieben wird nur vom Client-Thread.
 */
public final class TrapBook {
	/** So viele eingesammelte Fallen bleiben in der Liste (nur für die Anzeige "gerade eingesammelt"). */
	static final int KEEP_COLLECTED = 6;

	private final List<Trap> traps = new ArrayList<>();
	private int max;
	private long nextId = 1;
	/** Wann das Toolkit (gespeichert) und die Tab-Liste (nur im Speicher) zuletzt gelesen wurden. */
	private long toolkitAt, tabAt;
	private int revision, savedRevision;
	/** Hat {@link #resolve} gerade eine Falle angelegt oder umnummeriert? */
	private boolean resolveChanged;
	/** Zahl aus der letzten HUNT-Zeile (minus eingesammelte) und wann sie kam (0 = nie). */
	private int huntFull;
	private long huntAt;

	/** Zählt jede Änderung (auch Zeittexte); die Ansicht baut sich dann neu. */
	public synchronized int revision() {
		return revision;
	}

	/** Zählt nur Änderungen, die gespeichert werden sollen (Zustand, Nummer, Stelle, Zeit). */
	public synchronized int savedRevision() {
		return savedRevision;
	}

	public synchronized int max() {
		return max;
	}

	public synchronized long toolkitAt() {
		return toolkitAt;
	}

	public synchronized long tabAt() {
		return tabAt;
	}

	/** Wann die letzte HUNT-Zeile kam (0 = nie). */
	public synchronized long huntAt() {
		return huntAt;
	}

	/**
	 * Volle Fallen laut HUNT-Zeile, die noch nicht eingesammelt sind; höchstens so viele, wie liegen und seitdem nicht ausdrücklich leer
	 * waren.
	 */
	public synchronized int huntCount() {
		if (huntFull <= 0) return 0;
		int act = 0, emptied = 0;
		for (Trap t : traps) {
			if (!t.active()) continue;
			act++;
			if (t.emptyAt > huntAt) emptied++;
		}
		return Math.max(0, Math.min(huntFull, act - emptied));
	}

	/** Volle Fallen insgesamt: einzeln bekannte oder die Zahl der HUNT-Zeile, was größer ist. */
	public synchronized int fullCount() {
		int f = 0;
		for (Trap t : traps) if (t.full()) f++;
		return Math.max(f, huntCount());
	}

	/** Liegen alle Fallen mit bekannter Insel auf {@code island}? (Dann gilt die Zahl der HUNT-Zeile dort.) */
	private boolean allOn(String island) {
		boolean any = false;
		for (Trap t : traps) {
			if (!t.active() || t.island.isEmpty()) continue;
			if (!same(t.island, island)) return false;
			any = true;
		}
		return any;
	}

	/** Kopien aller Einträge (auch eingesammelte), in der Reihenfolge des Anlegens. */
	public synchronized List<Trap> all() {
		List<Trap> out = new ArrayList<>();
		for (Trap t : traps) out.add(t.copy());
		return out;
	}

	/** Kopien der platzierten und vollen Fallen, nach Nummer (unbekannte zuletzt). */
	public synchronized List<Trap> active() {
		return active(null);
	}

	/** Wie {@link #active()}, nur auf dieser Insel (ohne Beachtung der Schreibweise); {@code null} = überall. */
	public synchronized List<Trap> active(String island) {
		List<Trap> out = new ArrayList<>();
		for (Trap t : traps) if (t.active() && (island == null || same(t.island, island))) out.add(t.copy());
		out.sort(Comparator.comparingInt((Trap t) -> t.number == 0 ? Integer.MAX_VALUE : t.number).thenComparingLong(t -> t.id));
		return out;
	}

	public synchronized boolean any() {
		for (Trap t : traps) if (t.active()) return true;
		return false;
	}

	/** Inseln, auf denen es Fallen gibt (Reihenfolge der ersten Falle; "" = Insel unbekannt). */
	public synchronized Set<String> islands() {
		Set<String> s = new LinkedHashSet<>();
		for (Trap t : traps) if (t.active()) s.add(t.island);
		return s;
	}

	/**
	 * Zahlen für eine Insel (oder alle bei {@code null}). {@code nextFull}: die volle Falle mit der kleinsten Nummer;
	 * {@code oldestPlacedAt}: Platzierzeit der ältesten nicht vollen Falle (0 = unbekannt); {@code timed}: eine nicht volle Falle, deren
	 * Restzeit das Spiel in den letzten zwei Minuten genannt hat.
	 */
	public record Summary(int placed, int full, int max, Trap nextFull, long oldestPlacedAt, Trap timed) {
		public boolean any() {
			return placed > 0;
		}
	}

	public synchronized Summary summary(String island, long now) {
		int placed = 0, full = 0;
		Trap nextFull = null, timed = null;
		long oldest = 0;
		for (Trap t : active(island)) {
			placed++;
			if (t.full()) {
				full++;
				if (nextFull == null) nextFull = t;
			} else {
				if (t.placedAt > 0 && (oldest == 0 || t.placedAt < oldest)) oldest = t.placedAt;
				if (timed == null && !t.info.isEmpty() && TrapReader.time(t.info) != null && now - t.infoAt < 120_000) timed = t;
			}
		}
		// die Zahl der HUNT-Zeile gilt hier, wenn alle Fallen mit bekannter Insel hier liegen
		int hunt = huntCount();
		if (hunt > full && island != null && allOn(island)) full = Math.min(hunt, placed);
		return new Summary(placed, full, max, nextFull, oldest, timed);
	}

	/** Die volle Falle (kleinste Nummer) auf dieser Insel oder null. */
	public synchronized Trap nextFull(String island) {
		for (Trap t : active(island)) if (t.full()) return t;
		return null;
	}

	/**
	 * Wohin die Führung bei einer vollen Falle geht: die nächste volle Falle mit bekannter Stelle auf dieser Insel, sonst eine volle
	 * ohne Stelle (die Führung sagt dann ehrlich, dass sie die Stelle nicht kennt); null, wenn hier keine voll ist.
	 */
	public synchronized Trap guideTarget(String island, double px, double py, double pz) {
		Trap best = null, noPos = null;
		double bd = Double.MAX_VALUE;
		for (Trap t : active(island)) {
			if (!t.full()) continue;
			if (!t.hasPos) {
				if (noPos == null) noPos = t;
				continue;
			}
			double d = t.distanceTo(px, py, pz);
			if (d < bd) {
				bd = d;
				best = t;
			}
		}
		return best != null ? best : noPos;
	}

	/** Alle vollen Fallen (Kopien), nach Insel und Nummer; {@code firstIsland} zuerst (die Insel, auf der man gerade ist). */
	public synchronized List<Trap> fullTraps(String firstIsland) {
		List<Trap> out = new ArrayList<>();
		for (Trap t : active()) if (t.full()) out.add(t);
		out.sort(Comparator.comparingInt((Trap t) -> same(t.island, firstIsland == null ? "" : firstIsland) ? 0 : 1));
		return out;
	}

	public synchronized Trap find(long id) {
		for (Trap t : traps) if (t.id == id) return t.copy();
		return null;
	}

	// ------------------------------------------------------------------ Quellen

	/**
	 * Chatzeile "You placed a Trap …": eine neue Falle an der Stelle des Spielers (oder ohne Stelle). Gibt die neue Falle zurück
	 * (mit {@code id}, damit die gefundene Stelle des Objekts später nachgetragen werden kann).
	 */
	public synchronized Trap placed(TrapReader.Placed p, String island, boolean hasPos, int x, int y, int z, long now) {
		if (p != null && p.max() > 0) max = p.max();
		Trap t = new Trap();
		t.id = nextId++;
		t.number = lowestFree();
		t.island = island == null ? "" : island;
		t.hasPos = hasPos;
		t.x = x;
		t.y = y;
		t.z = z;
		t.placedAt = now;
		t.stateAt = now;
		traps.add(t);
		if (p != null && p.count() > 0) dropStale(p.count(), t, now);
		prune();
		saved();
		return t.copy();
	}

	/** Das Objekt der Falle ist gefunden (neu aufgetaucht, nah am Spieler): seine Stelle ersetzt die des Spielers. */
	public synchronized boolean setPosition(long id, int x, int y, int z) {
		for (Trap t : traps) {
			if (t.id != id) continue;
			if (t.hasPos && t.x == x && t.y == y && t.z == z) return false;
			t.hasPos = true;
			t.x = x;
			t.y = y;
			t.z = z;
			saved();
			return true;
		}
		return false;
	}

	/**
	 * Das Hunting Toolkit gelesen: verbindlich für "welche Nummern liegen". Fallen, die nur im Toolkit zu sehen sind, haben keine
	 * Insel (wir wissen nicht, wo sie liegen). Gibt true zurück, wenn sich etwas geändert hat, das gespeichert werden soll.
	 */
	public synchronized boolean toolkit(TrapReader.Toolkit tk, long now) {
		boolean ch = toolkitAt == 0 || now - toolkitAt > 60_000;
		toolkitAt = now;
		boolean liveCh = false;
		for (TrapReader.Seen s : tk.placed().values()) {
			resolveChanged = false;
			Trap t = resolve(s.number(), "", now);
			ch |= resolveChanged;
			String before = t.info;
			// das Toolkit kennt für "voll" vielleicht kein eigenes Wort (nicht gesehen): was der Tab als voll gemeldet hat, bleibt voll,
			// außer die Falle sagt ausdrücklich "leer"
			Trap.State to = s.full() ? Trap.State.FULL : s.empty() ? Trap.State.PLACED : t.state;
			if (s.empty()) t.emptyAt = now;
			String info = s.empty() ? "" : s.info().isEmpty() ? before : s.info();
			if (update(t, to, info, now)) ch = true;
			else if (!before.equals(t.info)) liveCh = true;
		}
		for (Trap t : traps) {
			if (t.active() && !tk.placed().containsKey(t.number)) {
				t.state = Trap.State.COLLECTED;
				t.stateAt = now;
				ch = true;
			}
		}
		prune();
		if (ch) saved();
		else if (liveCh) live();
		return ch;
	}

	/**
	 * Das Tab-Widget "Shard Traps" gelesen (alle 2 s). {@code island}: wo der Spieler gerade ist ("" = unbekannt). Gibt true zurück,
	 * wenn sich etwas geändert hat, das gespeichert werden soll (ein neuer Zeittext allein zählt nicht).
	 */
	public synchronized boolean tab(TrapReader.TabBlock b, String island, long now) {
		if (b == null || !b.found()) return false;
		String here = island == null ? "" : island;
		tabAt = now;
		boolean ch = false, liveCh = false;
		if (b.max() > 0 && b.max() != max) {
			max = b.max();
			ch = true;
		}
		Set<Integer> listed = new LinkedHashSet<>();
		for (TrapReader.TabTrap e : b.traps()) {
			listed.add(e.number());
			resolveChanged = false;
			Trap t = resolve(e.number(), here, now);
			ch |= resolveChanged;
			if (t.island.isEmpty() && !here.isEmpty()) {
				t.island = here;
				ch = true;
			}
			String before = t.info;
			// voll setzt voll, "leer" setzt zurück; ein Text, den wir nicht kennen, lässt den Zustand (die HUNT-Zeile kann ihn gesetzt haben)
			Trap.State to = e.full() ? Trap.State.FULL : e.empty() ? Trap.State.PLACED : t.state;
			if (e.empty()) t.emptyAt = now;
			if (update(t, to, e.info(), now)) ch = true;
			else if (!before.equals(t.info)) liveCh = true;
		}
		if (b.fullList()) {
			// "Full Traps: …": wer hier liegt und nicht genannt ist, ist nicht (mehr) voll
			for (Trap t : traps) {
				if (t.state == Trap.State.FULL && !listed.contains(t.number) && same(t.island, here)) {
					t.state = Trap.State.PLACED;
					t.stateAt = now;
					t.info = "";
					ch = true;
				}
			}
		} else if (!b.traps().isEmpty() || b.count() == 0) {
			// eine Zeile je Falle (oder "keine"): wer auf dieser Insel liegt und fehlt, ist eingesammelt
			for (Trap t : traps) {
				if (t.active() && !listed.contains(t.number) && same(t.island, here)) {
					t.state = Trap.State.COLLECTED;
					t.stateAt = now;
					ch = true;
				}
			}
		}
		prune();
		if (ch) saved();
		else if (liveCh) live();
		return ch;
	}

	/**
	 * "HUNT - N of your Hunting Traps caught something!": N Fallen sind voll. Liegen höchstens N, sind alle voll (fehlende kommen ohne Insel
	 * dazu: das Spiel sagt, dass es sie gibt); liegen mehr, bleibt nur die Zahl. Gibt true zurück (immer eine Änderung).
	 */
	public synchronized boolean hunt(int n, long now) {
		huntFull = Math.max(0, n);
		huntAt = now;
		List<Trap> act = new ArrayList<>();
		for (Trap t : traps) if (t.active()) act.add(t);
		if (n > 0 && act.size() <= n) {
			for (Trap t : act) update(t, Trap.State.FULL, t.info, now);
			int cap = max > 0 ? Math.min(n, max) : n;
			for (int i = act.size(); i < cap; i++) {
				Trap t = new Trap();
				t.id = nextId++;
				t.number = lowestFree();
				t.state = Trap.State.FULL;
				t.stateAt = now;
				traps.add(t);
			}
		}
		prune();
		saved();
		return true;
	}

	/**
	 * "You also picked up the trap …": eine Falle ist eingesammelt. Welche, sagt die Zeile nicht: eine volle (die älteste), sonst die älteste
	 * liegende. Die Zahl der HUNT-Zeile sinkt um eins. Gibt die eingesammelte Falle zurück (Kopie) oder null.
	 */
	public synchronized Trap pickedUp(long now) {
		Trap pick = null;
		for (Trap t : traps) if (t.active() && t.full() && (pick == null || older(t, pick))) pick = t;
		if (pick == null) for (Trap t : traps) if (t.active() && (pick == null || older(t, pick))) pick = t;
		if (huntFull > 0) huntFull--;
		if (pick != null) {
			pick.state = Trap.State.COLLECTED;
			pick.stateAt = now;
		}
		prune();
		saved();
		return pick == null ? null : pick.copy();
	}

	/** Älter: früher platziert (unbekannte Zeit zählt als alt), sonst kleinere Kennung. */
	private static boolean older(Trap a, Trap b) {
		return a.placedAt != b.placedAt ? a.placedAt < b.placedAt : a.id < b.id;
	}

	/** Alles vergessen (Selbsttest, Nachbau). */
	public synchronized void clear() {
		traps.clear();
		max = 0;
		toolkitAt = tabAt = 0;
		huntFull = 0;
		huntAt = 0;
		saved();
	}

	// ------------------------------------------------------------------ innen

	private static boolean same(String a, String b) {
		return !a.isEmpty() && a.equalsIgnoreCase(b);
	}

	private static boolean sameOrUnknown(String a, String b) {
		return a.isEmpty() || b.isEmpty() || a.equalsIgnoreCase(b);
	}

	private void saved() {
		revision++;
		savedRevision++;
	}

	private void live() {
		revision++;
	}

	private int lowestFree() {
		for (int n = 1; ; n++) {
			boolean used = false;
			for (Trap t : traps) if (t.active() && t.number == n) used = true;
			if (!used) return n;
		}
	}

	/** Die Falle mit dieser Nummer; sonst eine selbst geschätzte (älteste) umnummerieren; sonst neu anlegen. */
	private Trap resolve(int number, String island, long now) {
		for (Trap t : traps) {
			if (t.active() && t.number == number) {
				if (!t.numberKnown) {
					t.numberKnown = true;
					resolveChanged = true;
				}
				return t;
			}
		}
		Trap guess = null;
		for (Trap t : traps) {
			if (!t.active() || t.numberKnown || !sameOrUnknown(t.island, island)) continue;
			if (guess == null || t.placedAt < guess.placedAt) guess = t;
		}
		resolveChanged = true;
		if (guess != null) {
			guess.number = number;
			guess.numberKnown = true;
			return guess;
		}
		Trap t = new Trap();
		t.id = nextId++;
		t.number = number;
		t.numberKnown = true;
		t.island = island == null ? "" : island;
		t.stateAt = now;
		traps.add(t);
		return t;
	}

	/** Zustand und Text setzen; true, wenn sich der Zustand geändert hat (ein neuer Text allein ist nur "live"). */
	private static boolean update(Trap t, Trap.State to, String info, long now) {
		boolean stateCh = false;
		if (t.state != to) {
			t.state = to;
			t.stateAt = now;
			stateCh = true;
		}
		String text = info == null ? "" : info;
		if (!text.equals(t.info) || !text.isEmpty()) {
			t.info = text;
			t.infoAt = now;
		}
		return stateCh;
	}

	/** Das Spiel zählt {@code count} liegende Fallen: überzählige im Buch sind eingesammelt (volle zuerst, dann die ältesten). */
	private void dropStale(int count, Trap keep, long now) {
		while (true) {
			List<Trap> act = new ArrayList<>();
			for (Trap t : traps) if (t.active()) act.add(t);
			if (act.size() <= count) return;
			Trap drop = null;
			for (Trap t : act) {
				if (t == keep) continue;
				if (drop == null || rank(t) < rank(drop) || (rank(t) == rank(drop) && t.placedAt < drop.placedAt)) drop = t;
			}
			if (drop == null) return;
			drop.state = Trap.State.COLLECTED;
			drop.stateAt = now;
		}
	}

	private static int rank(Trap t) {
		return t.full() ? 0 : 1;
	}

	/** Eingesammelte Fallen: nur die letzten {@link #KEEP_COLLECTED} bleiben. */
	private void prune() {
		List<Trap> gone = new ArrayList<>();
		for (Trap t : traps) if (!t.active()) gone.add(t);
		if (gone.size() <= KEEP_COLLECTED) return;
		gone.sort(Comparator.comparingLong((Trap t) -> t.stateAt));
		for (int i = 0; i < gone.size() - KEEP_COLLECTED; i++) traps.remove(gone.get(i));
	}

	// ------------------------------------------------------------------ JSON

	public synchronized JsonObject toJson() {
		JsonObject o = new JsonObject();
		o.addProperty("max", max);
		o.addProperty("next", nextId);
		o.addProperty("toolkitAt", toolkitAt);
		if (huntAt > 0) {
			o.addProperty("huntFull", huntFull);
			o.addProperty("huntAt", huntAt);
		}
		JsonArray a = new JsonArray();
		for (Trap t : traps) {
			JsonObject x = new JsonObject();
			x.addProperty("id", t.id);
			x.addProperty("n", t.number);
			x.addProperty("nk", t.numberKnown);
			x.addProperty("island", t.island);
			if (t.hasPos) {
				JsonArray p = new JsonArray();
				p.add(t.x);
				p.add(t.y);
				p.add(t.z);
				x.add("pos", p);
			}
			x.addProperty("placed", t.placedAt);
			x.addProperty("state", t.state.name());
			x.addProperty("at", t.stateAt);
			if (!t.info.isEmpty()) {
				x.addProperty("info", t.info);
				x.addProperty("infoAt", t.infoAt);
			}
			if (t.emptyAt > 0) x.addProperty("emptyAt", t.emptyAt);
			a.add(x);
		}
		o.add("traps", a);
		return o;
	}

	/** Tolerant: fehlende oder kaputte Teile werden übersprungen. */
	public static TrapBook fromJson(JsonObject o) {
		TrapBook b = new TrapBook();
		if (o == null) return b;
		try {
			b.max = o.has("max") ? o.get("max").getAsInt() : 0;
			b.nextId = o.has("next") ? Math.max(1, o.get("next").getAsLong()) : 1;
			b.toolkitAt = o.has("toolkitAt") ? o.get("toolkitAt").getAsLong() : 0;
			b.huntFull = o.has("huntFull") ? Math.max(0, o.get("huntFull").getAsInt()) : 0;
			b.huntAt = o.has("huntAt") ? o.get("huntAt").getAsLong() : 0;
			if (o.get("traps") instanceof JsonArray a) {
				for (JsonElement e : a) {
					try {
						if (!(e instanceof JsonObject x)) continue;
						Trap t = new Trap();
						t.id = x.has("id") ? x.get("id").getAsLong() : b.nextId++;
						t.number = x.has("n") ? x.get("n").getAsInt() : 0;
						t.numberKnown = x.has("nk") && x.get("nk").getAsBoolean();
						t.island = x.has("island") ? x.get("island").getAsString() : "";
						if (x.get("pos") instanceof JsonArray p && p.size() == 3) {
							t.hasPos = true;
							t.x = p.get(0).getAsInt();
							t.y = p.get(1).getAsInt();
							t.z = p.get(2).getAsInt();
						}
						t.placedAt = x.has("placed") ? x.get("placed").getAsLong() : 0;
						try {
							t.state = Trap.State.valueOf(x.get("state").getAsString().toUpperCase(Locale.ROOT));
						} catch (RuntimeException ex) {
							t.state = Trap.State.PLACED;
						}
						t.stateAt = x.has("at") ? x.get("at").getAsLong() : 0;
						t.info = x.has("info") ? x.get("info").getAsString() : "";
						t.infoAt = x.has("infoAt") ? x.get("infoAt").getAsLong() : 0;
						t.emptyAt = x.has("emptyAt") ? x.get("emptyAt").getAsLong() : 0;
						b.traps.add(t);
						b.nextId = Math.max(b.nextId, t.id + 1);
					} catch (RuntimeException ignored) {
						// ein kaputter Eintrag: überspringen
					}
				}
			}
		} catch (RuntimeException ignored) {
			// kaputte Datei: so viel wie gelesen ist
		}
		return b;
	}

	@Override
	public synchronized String toString() {
		return "TrapBook" + traps + (max > 0 ? " max " + max : "") + (huntFull > 0 ? " hunt " + huntFull : "");
	}

	/** Für Tests: "Nummer → Zustand" der aktiven Fallen. */
	public synchronized Map<Integer, Trap.State> states() {
		Map<Integer, Trap.State> m = new TreeMap<>();
		for (Trap t : traps) if (t.active()) m.put(t.number, t.state);
		return m;
	}
}
