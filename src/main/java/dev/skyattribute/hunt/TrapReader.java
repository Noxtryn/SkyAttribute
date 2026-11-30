package dev.skyattribute.hunt;

import dev.skyattribute.read.ItemView;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Liest, was das Spiel über Fallen (Huntraps) zeigt: die Chatzeile beim Platzieren, das Hunting Toolkit und das Tab-Widget
 * "Shard Traps". Ohne Minecraft, getestet ({@code HuntTest}).
 * <p>
 * <b>Echt gesehen</b> (learn-Ordner, 29.11.2026): die HUNT-Zeile "HUNT - 4 of your Hunting Traps caught something!" (so viele Fallen sind voll,
 * welche, sagt sie nicht) und das Tab-Widget "Shard Traps" mit je einer Zeile "Trap 1: Empty" je gestellter Falle (Empty = gestellt, noch nichts
 * gefangen; zweimal gesehen: fünf Zeilen, später eine). <b>Laut Wiki</b> (Seite "Huntraps", nur Fakten): "[Click here to collect them.]" zur
 * HUNT-Zeile und nach dem Einsammeln "You also picked up the trap and it got sent to your Hunting Toolkit!"; beim Platzieren auch die Form
 * "(#/5 traps placed)".
 * <p>
 * <b>Echt gesehen</b> (learn-Ordner, 28.11.2026): die Chatzeile "You placed a Trap near a Shard location! (1/5 Hunting Traps placed)",
 * im Toolkit eine platzierte Falle ("Large Huntrap", Lore-Zeile "Huntrap #1", dann "Click on your tool to put it back in your
 * toolkit!") und freie Fallen (Lore "Hunting Tool …", Item-ID RETIA_ROBUSTA). <b>Nicht gesehen</b>: wie eine volle Falle im Toolkit
 * aussieht und was das Tab-Widget schreibt. Dafür gelten nur Wörter, die eindeutig sind ("full", "ready to collect"), und eine
 * tolerante Zeilenform ("#2: 5m 10s", "Trap #2 - Full!", "Full Traps: #1, #3"). Alles andere wird nie als Zustand gedeutet,
 * sondern als Text des Spiels weitergegeben und von {@code GameReader} in den learn-Ordner geschrieben.
 */
public final class TrapReader {
	private TrapReader() {}

	// ------------------------------------------------------------------ Chat

	/** Beim Platzieren: wie viele Fallen jetzt liegen (0 = nicht genannt) und das Maximum (0 = nicht genannt). */
	public record Placed(int count, int max) {}

	private static final Pattern PLACED = Pattern.compile("(?i)^you placed an? (?:hun)?traps?\\b.*?\\(\\s*(\\d+)\\s*/\\s*(\\d+)\\b[^)]*\\)");
	private static final Pattern PLACED_BARE = Pattern.compile("(?i)^you placed an? (?:hun)?traps?\\b");
	private static final Pattern TRAP_WORD = Pattern.compile("(?i)\\b(?:huntraps?|hunting traps?|shard traps?|traps?)\\b");

	/** Die Platzier-Zeile, sonst null. */
	public static Placed placed(String line) {
		String t = ItemView.strip(line == null ? "" : line);
		Matcher m = PLACED.matcher(t);
		if (m.find()) return new Placed(Integer.parseInt(m.group(1)), Integer.parseInt(m.group(2)));
		return PLACED_BARE.matcher(t).find() ? new Placed(0, 0) : null;
	}

	/** Eine Chatzeile über Fallen, die wir (noch) nicht verstehen: sie gehört in den learn-Ordner. */
	public static boolean looksLikeTrapLine(String line) {
		String t = ItemView.strip(line == null ? "" : line);
		return !t.isEmpty() && placed(t) == null && hunt(t) < 0 && !collectHint(t) && !pickedUp(t) && TRAP_WORD.matcher(t).find();
	}

	/** "HUNT - 4 of your Hunting Traps caught something!" (echt, learn-Ordner 29.11.2026): so viele Fallen sind voll. */
	private static final Pattern HUNT = Pattern.compile("(?i)^hunt\\s*[-–:]\\s*(?:(\\d+)\\s+of\\s+)?your\\s+(?:hunting\\s+|shard\\s+)?(?:hun)?traps?"
			+ "\\s+(?:has\\s+|have\\s+)?caught\\s+something\\b");
	/** "[Click here to collect them.]" (Wiki): gehört zur HUNT-Zeile; ein Klick darauf sammelt ein. Die Mod klickt sie nie. */
	private static final Pattern COLLECT_HINT = Pattern.compile("(?i)^\\[?\\s*click\\s+here\\s+to\\s+collect\\s+(?:them|it)\\b.*$");
	/** "You also picked up the trap and it got sent to your Hunting Toolkit!" (Wiki): eine Falle ist eingesammelt. */
	private static final Pattern PICKED_UP = Pattern.compile("(?i)^you\\s+also\\s+picked\\s+up\\s+the\\s+(?:hun)?trap\\b");

	/** Die HUNT-Zeile: wie viele Fallen voll sind (ohne Zahl: 1); sonst -1. */
	public static int hunt(String line) {
		String t = ItemView.strip(line == null ? "" : line);
		Matcher m = HUNT.matcher(t);
		if (!m.find()) return -1;
		return m.group(1) == null ? 1 : Integer.parseInt(m.group(1));
	}

	/** "[Click here to collect them.]" als eigene Zeile: bekannt, ändert nichts. */
	public static boolean collectHint(String line) {
		return COLLECT_HINT.matcher(ItemView.strip(line == null ? "" : line)).find();
	}

	/** "You also picked up the trap …": eine Falle ist eingesammelt (die Zeile davor nennt den gefangenen Shard). */
	public static boolean pickedUp(String line) {
		return PICKED_UP.matcher(ItemView.strip(line == null ? "" : line)).find();
	}

	// ------------------------------------------------------------------ Textzeilen: voll, leer, Restzeit

	public enum Mood {FULL, EMPTY, TIME, OTHER}

	/** Nur eindeutige Wörter: "full" (nicht "not full", "almost full"), "ready to collect/pick up/empty/claim". */
	private static final Pattern FULL = Pattern.compile("(?i)(?<!not )(?<!isn't )(?<!almost )(?<!nearly )\\bfull\\b|\\bready (?:to|for) (?:collect|pick|empty|claim)");
	/** Wie bei SkyGlass (HuntrapGuard): "Empty", "Status: Empty", "Caught: Nothing", "Nothing caught yet". */
	private static final Pattern EMPTY = Pattern.compile("(?i)^(?:empty"
			+ "|(?:status|state|contents?|captured|caught|trapped|holding|shard)\\s*:\\s*(?:empty|nothing|none|no shard)"
			+ "|(?:nothing|no shard) (?:captured|caught|trapped|inside)(?: yet)?)[.!]?$");
	private static final Pattern DURATION = Pattern.compile("(?i)\\b(\\d+)\\s*(d|h|m|s)\\b");
	private static final Pattern CLOCK = Pattern.compile("\\b(\\d{1,2}):(\\d{2})(?::(\\d{2}))?\\b");

	/** Was eine Zeile über den Zustand sagt. */
	public static Mood mood(String text) {
		String t = ItemView.strip(text == null ? "" : text);
		if (t.isEmpty()) return Mood.OTHER;
		if (FULL.matcher(t).find()) return Mood.FULL;
		if (EMPTY.matcher(t).matches()) return Mood.EMPTY;
		return time(t) != null ? Mood.TIME : Mood.OTHER;
	}

	/** Eine Restzeit im Text ("5m 10s", "1h 5m", "04:30"), so geschrieben wie im Spiel; sonst null. */
	public static String time(String text) {
		if (text == null) return null;
		Matcher m = DURATION.matcher(text);
		int start = -1, end = -1;
		while (m.find()) {
			if (start < 0) start = m.start();
			// nur zusammenhängende Teile ("5m 10s"), nicht "5m ... 10s" über viel Text
			if (end >= 0 && m.start() - end > 2) break;
			end = m.end();
		}
		if (start >= 0) return text.substring(start, end).trim();
		Matcher c = CLOCK.matcher(text);
		return c.find() ? c.group().trim() : null;
	}

	// ------------------------------------------------------------------ Toolkit

	/** Eine platzierte Falle im Toolkit. {@code info}: der Text des Spiels dazu (voll/Restzeit), sonst leer. */
	public record Seen(int number, boolean full, boolean empty, String info) {}

	/**
	 * Das Toolkit: die platzierten Fallen (Nummer → Zustand), wie viele Falle-Items es gibt (platziert + frei), Lore-Zeilen
	 * platzierter Fallen, die wir nicht verstehen ({@code unknown}), und alle Zeilen, die über "Huntrap #N" und den bekannten
	 * Schluss hinausgehen ({@code extra}, auch die verstandenen: so landet der Wortlaut einer vollen Falle im learn-Ordner).
	 */
	public record Toolkit(Map<Integer, Seen> placed, int trapItems, List<String> unknown, List<String> extra) {
		public Toolkit(Map<Integer, Seen> placed, int trapItems, List<String> unknown) {
			this(placed, trapItems, unknown, unknown);
		}
	}

	private static final Pattern PLACED_NUMBER = Pattern.compile("(?i)^(?:hun)?trap\\s*#\\s*(\\d+)\\b(.*)$");
	private static final Pattern KNOWN_TAIL = Pattern.compile(
			"(?i)^(?:click on your tool to put it back in(?: your toolkit!?)?|your toolkit!?|right-click to remove from toolkit!?)$");

	/** Ist das Item eine Falle (Name "… Huntrap", ID RETIA_…, oder trägt "Huntrap #N")? */
	public static boolean isTrapItem(ItemView v) {
		if (v == null) return false;
		if (v.name().toLowerCase(Locale.ROOT).contains("huntrap") || v.itemId().startsWith("RETIA_")) return true;
		for (String l : v.lore()) if (PLACED_NUMBER.matcher(l).find()) return true;
		return false;
	}

	/** Die Falle-Items eines Menüs lesen. Freie Fallen (ohne "Huntrap #N") zählen nur als Item, ihre Beschreibung bleibt unberührt. */
	public static Toolkit toolkit(List<ItemView> views) {
		Map<Integer, Seen> placed = new LinkedHashMap<>();
		List<String> unknown = new ArrayList<>(), extra = new ArrayList<>();
		int items = 0;
		for (ItemView v : views) {
			if (!isTrapItem(v)) continue;
			items++;
			int number = 0;
			String numberRest = "";
			for (String l : v.lore()) {
				Matcher m = PLACED_NUMBER.matcher(l);
				if (m.find()) {
					number = Integer.parseInt(m.group(1));
					numberRest = m.group(2);
					break;
				}
			}
			if (number == 0) continue;
			boolean full = false, empty = false;
			String info = "";
			String rest = numberRest.replaceAll("^[\\s:\\-–|()]+|[\\s)]+$", "");
			List<String> others = new ArrayList<>();
			if (!rest.isEmpty()) others.add(rest);
			boolean seenNumber = false;
			for (String l : v.lore()) {
				if (l.isEmpty()) continue;
				if (!seenNumber && PLACED_NUMBER.matcher(l).find()) {
					seenNumber = true;
					continue;
				}
				if (!KNOWN_TAIL.matcher(l).matches()) others.add(l);
			}
			extra.addAll(others);
			for (String l : others) {
				switch (mood(l)) {
					case FULL -> {
						full = true;
						info = l;
					}
					case EMPTY -> empty = true;
					case TIME -> {
						if (info.isEmpty()) info = time(l);
					}
					default -> unknown.add(l);
				}
			}
			placed.put(number, new Seen(number, full && !empty, empty, info));
		}
		return new Toolkit(placed, items, unknown, extra);
	}

	// ------------------------------------------------------------------ Tab-Widget

	/**
	 * Eine Falle im Tab-Widget. {@code empty}: das Spiel sagt ausdrücklich "leer" ("Trap 1: Empty"); {@code info}: Text des Spiels
	 * ("5m 10s", "Full"), sonst leer. Weder voll noch leer = ein Text, den wir nicht kennen (lässt den Zustand, wie er ist).
	 */
	public record TabTrap(int number, boolean full, boolean empty, String info) {}

	/**
	 * Der Block "Shard Traps" der Tab-Liste. {@code fullList}: der Block nennt nur die vollen Fallen ("Full Traps: #1, #3"), dann sagt
	 * ein Fehlen nur "nicht voll". {@code count}/{@code max}: "(2/5)" (-1 = nicht genannt). {@code raw}: die Zeilen des Blocks.
	 */
	public record TabBlock(boolean found, List<TabTrap> traps, boolean fullList, int count, int max, List<String> raw) {
		public static final TabBlock NONE = new TabBlock(false, List.of(), false, -1, -1, List.of());
	}

	private static final Pattern HEADER = Pattern.compile("(?i)^(?:shard\\s+|hunting\\s+|active\\s+)?traps?\\s*(?:\\((.*?)\\))?\\s*(?::\\s*(.*))?$");
	private static final Pattern FULL_LIST = Pattern.compile("(?i)^(?:full|ready)\\s+traps?\\s*:\\s*(.*)$");
	private static final Pattern HEADER_LIKE = Pattern.compile("^[A-Za-z][A-Za-z' ]{1,30}:(?:\\s|$)");
	private static final Pattern HASH = Pattern.compile("#\\s*(\\d+)");
	/** "Trap 1: Empty" (echt, 29.11.2026): Nummer ohne "#", dann der Zustand. */
	private static final Pattern TRAP_N = Pattern.compile("(?i)^(?:hun)?trap\\s*#?\\s*(\\d+)\\s*(?:[:\\-–]\\s*(.*))?$");
	private static final Pattern COUNT = Pattern.compile("(\\d+)\\s*/\\s*(\\d+)");
	private static final Pattern PLAYER_LINE = Pattern.compile("^\\[\\d{1,4}\\]");
	private static final Pattern NONE_WORDS = Pattern.compile("(?i)^(?:none|no traps?(?: placed)?|0)$");
	private static final int BLOCK_MAX = 12;

	/** Aus den Zeilen der Tab-Liste (Kopf, Spielerliste, Fuß) den Block "Shard Traps" lesen; {@link TabBlock#NONE}, wenn es ihn nicht gibt. */
	public static TabBlock tab(List<String> tabLines) {
		List<String> lines = new ArrayList<>();
		for (String raw : tabLines) lines.add(clean(raw));
		List<String> block = new ArrayList<>();
		boolean found = false;
		for (int i = 0; i < lines.size(); i++) {
			String l = lines.get(i);
			if (l.isEmpty()) continue;
			Matcher h = HEADER.matcher(l);
			if (h.find()) {
				found = true;
				if (h.group(1) != null && !h.group(1).isEmpty()) block.add(h.group(1));
				if (h.group(2) != null && !h.group(2).isEmpty()) block.add(h.group(2));
				for (int j = i + 1; j < lines.size() && block.size() < BLOCK_MAX; j++) {
					String n = lines.get(j);
					if (n.isEmpty() || PLAYER_LINE.matcher(n).find()) break;
					boolean trapLine = n.toLowerCase(Locale.ROOT).contains("trap");
					if (!trapLine && HEADER_LIKE.matcher(n).find()) break; // nächstes Widget ("Salts:", "Skills:")
					block.add(n);
				}
				break;
			}
			if (FULL_LIST.matcher(l).find()) { // ohne Kopfzeile: nur die Zeile "Full Traps: #1, #3"
				found = true;
				block.add(l);
			}
		}
		if (!found) return TabBlock.NONE;
		List<TabTrap> traps = new ArrayList<>();
		int fullListLines = 0, perTrapLines = 0, count = -1, max = -1;
		for (String l : block) {
			Matcher fl = FULL_LIST.matcher(l);
			if (fl.find()) {
				fullListLines++;
				Matcher n = HASH.matcher(fl.group(1));
				while (n.find()) traps.add(new TabTrap(Integer.parseInt(n.group(1)), true, false, "Full"));
				continue;
			}
			Matcher tn = TRAP_N.matcher(l);
			if (tn.matches()) {
				String rest = tn.group(2) == null ? "" : tn.group(2).trim();
				Mood md = mood(rest);
				boolean full = md == Mood.FULL;
				String info = full ? rest : md == Mood.TIME ? time(rest) : md == Mood.EMPTY ? "" : rest.length() <= 24 ? rest : "";
				traps.add(new TabTrap(Integer.parseInt(tn.group(1)), full, md == Mood.EMPTY, info));
				perTrapLines++;
				continue;
			}
			List<Integer> numbers = new ArrayList<>();
			Matcher n = HASH.matcher(l);
			while (n.find()) numbers.add(Integer.parseInt(n.group(1)));
			if (numbers.isEmpty()) {
				Matcher c = COUNT.matcher(l);
				if (c.find() && count < 0) {
					count = Integer.parseInt(c.group(1));
					max = Integer.parseInt(c.group(2));
				} else if (NONE_WORDS.matcher(l).matches()) count = 0;
				continue;
			}
			boolean full = mood(l) == Mood.FULL;
			if (numbers.size() >= 2 && full) { // "#1 #3 full": eine Liste voller Fallen
				fullListLines++;
				for (int num : numbers) traps.add(new TabTrap(num, true, false, "Full"));
				continue;
			}
			String rest = HASH.matcher(l).replaceAll(" ").replaceAll("(?i)\\b(?:hun)?traps?\\b", " ")
					.replaceAll("^[\\s:,\\-–|()]+|[\\s,:\\-–|()]+$", " ").trim();
			String t = time(rest);
			boolean empty = !full && mood(rest) == Mood.EMPTY;
			String info = full ? (rest.isEmpty() ? "Full" : rest) : empty ? "" : t != null ? t : rest.length() <= 24 ? rest : "";
			for (int num : numbers) traps.add(new TabTrap(num, full, empty, info));
			perTrapLines++;
		}
		boolean fullList = fullListLines > 0 && perTrapLines == 0;
		return new TabBlock(true, List.copyOf(traps), fullList, count, max, List.copyOf(block));
	}

	/** Zeile glätten: §-Codes, Kästchen/Punkte des Widgets und Leerzeichen am Rand weg. */
	static String clean(String raw) {
		String t = ItemView.strip(raw == null ? "" : raw);
		return t.replaceAll("^[⬛▪■□●•▶►◆◇▸\\-–*\\s]+", "").trim();
	}
}
