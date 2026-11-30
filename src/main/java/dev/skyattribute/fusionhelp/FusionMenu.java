package dev.skyattribute.fusionhelp;

import dev.skyattribute.data.Shard;
import dev.skyattribute.data.ShardData;
import dev.skyattribute.read.ItemView;
import dev.skyattribute.read.ShardItemReader;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Leser für das Menü der Fusion Machine (auch über Kyshas Abiphone-Kontakt). Das echte Menü ist noch unbekannt: Der Leser
 * erkennt es tolerant am Titel und schätzt den Zustand, gilt dann aber nie als "sicher" – Markierungen, Schutz und
 * Hilfstaste bleiben aus, nur das Panel zeigt den nächsten Schritt als Text. Sicher erkannt wird bisher nur der eigene
 * Nachbau ({@code /skyattribute demo fusion}, Aufbau in {@link Demo}). Kommt das echte Menü in den learn-Ordner, bekommt es
 * hier ein eigenes, geprüftes Layout. Ohne Minecraft.
 */
public final class FusionMenu {
	public enum State {EMPTY, FIRST, BOTH, RESULTS, CONFIRM, UNKNOWN}

	/** Ein Shard in einem Slot. */
	public record SlotShard(int slot, Shard shard, int count) {}

	/** Ein angebotenes Ergebnis: Slot, Shard, Menge je Fusion (0 = nicht lesbar). */
	public record Result(int slot, Shard shard, int amount, boolean chosen) {}

	/**
	 * Was der Leser sieht. {@code secure} = Layout geprüft (nur dann markiert und schützt der Helfer). {@code choices} = Shards,
	 * die man als Zutat wählen kann. {@code showSlot} = Knopf zu den Ergebnissen, {@code confirmSlot} = Bestätigen (aktiv),
	 * -1 = nicht da. {@code learnKey} = Form dieses Zustands (für den learn-Ordner, je Form einmal).
	 */
	public record View(boolean fusion, boolean secure, State state, SlotShard first, SlotShard second, List<SlotShard> choices,
			List<Result> results, int showSlot, int confirmSlot, String layout, List<String> notes, String learnKey) {
		public static final View NONE = new View(false, false, State.UNKNOWN, null, null, List.of(), List.of(), -1, -1, "", List.of(), "");

		public Result chosenResult() {
			for (Result r : results) if (r.chosen()) return r;
			return null;
		}

		public Result resultAt(int slot) {
			for (Result r : results) if (r.slot() == slot) return r;
			return null;
		}

		public SlotShard choiceOf(Shard s) {
			for (SlotShard c : choices) if (c.shard().equals(s)) return c;
			return null;
		}
	}

	/**
	 * NACHBAU-Layout (eigener Entwurf, nicht das echte Menü): Kasten 6 Reihen; Slot 19/21 erste/zweite Zutat, 23 "Show Results",
	 * 24–26 Ergebnisse, 40 "Confirm Fusion", unterste Reihe 45–53 eigene Shards zur Wahl.
	 */
	public static final class Demo {
		public static final String TITLE = "Fusion Machine";
		public static final String MARK = " [DEMO rebuild]";
		public static final int INFO = 4, FIRST = 19, SECOND = 21, SHOW = 23, R1 = 24, CONFIRM = 40, CHOICES_FROM = 45, CHOICES_TO = 53;
		public static final String FIRST_EMPTY = "First Shard", SECOND_EMPTY = "Second Shard", SHOW_NAME = "Show Results";
		public static final String CONFIRM_NAME = "Confirm Fusion", SELECTED = "Selected", CHOSEN = "Chosen", RESULT = "Fusion result";

		private Demo() {}
	}

	private static final Pattern TITLE = Pattern.compile("(?i)\\bfusion\\b|\\bfuse\\b|\\bfusing\\b");
	private static final Pattern GIVES = Pattern.compile("(?i)\\b(?:gives|yields|makes|result:?)\\s*(\\d{1,3})\\b|^(\\d{1,3})\\s*x\\b");
	private static final Pattern CONFIRM = Pattern.compile("(?i)^(confirm|fuse|combine|start fusion)\\b.*");

	private FusionMenu() {}

	/** Titel einer Fusion Machine? (tolerant: "Fusion Machine", "Shard Fusion", "Confirm Fusion" …) */
	public static boolean isFusionTitle(String title) {
		String t = ItemView.strip(title == null ? "" : title);
		return TITLE.matcher(t).find();
	}

	/**
	 * @param slots Items der Kasten-Slots (ohne Spieler-Inventar), Index = Slot-Nummer, null = leer
	 */
	public static View read(ShardData d, String title, List<ItemView> slots) {
		String t = ItemView.strip(title == null ? "" : title);
		if (!isFusionTitle(t)) return View.NONE;
		if (t.endsWith(Demo.MARK.trim()) && t.startsWith(Demo.TITLE)) return demo(d, t, slots);
		return tolerant(d, t, slots);
	}

	private static ItemView at(List<ItemView> slots, int i) {
		return i >= 0 && i < slots.size() ? slots.get(i) : null;
	}

	private static boolean loreHas(ItemView v, String word) {
		if (v == null) return false;
		String w = word.toLowerCase(Locale.ROOT);
		for (String l : v.lore()) if (l.toLowerCase(Locale.ROOT).contains(w)) return true;
		return false;
	}

	private static int amount(ItemView v) {
		for (String l : v.lore()) {
			Matcher m = GIVES.matcher(l);
			if (m.find()) return Integer.parseInt(m.group(1) != null ? m.group(1) : m.group(2));
		}
		return v.count() > 1 ? v.count() : 0;
	}

	/** Der eigene Nachbau: geprüftes Layout. */
	private static View demo(ShardData d, String t, List<ItemView> slots) {
		List<String> notes = new ArrayList<>();
		ItemView f = at(slots, Demo.FIRST), s = at(slots, Demo.SECOND), show = at(slots, Demo.SHOW), conf = at(slots, Demo.CONFIRM);
		boolean shape = f != null && s != null && conf != null && conf.name().equals(Demo.CONFIRM_NAME);
		SlotShard first = null, second = null;
		ShardItemReader.Hit hf = f == null ? null : ShardItemReader.read(d, f), hs = s == null ? null : ShardItemReader.read(d, s);
		if (hf != null && loreHas(f, Demo.SELECTED)) first = new SlotShard(Demo.FIRST, hf.shard(), f.count());
		if (hs != null && loreHas(s, Demo.SELECTED)) second = new SlotShard(Demo.SECOND, hs.shard(), s.count());
		List<SlotShard> choices = new ArrayList<>();
		for (int i = Demo.CHOICES_FROM; i <= Demo.CHOICES_TO; i++) {
			ItemView v = at(slots, i);
			ShardItemReader.Hit h = v == null ? null : ShardItemReader.read(d, v);
			if (h != null) choices.add(new SlotShard(i, h.shard(), h.count()));
		}
		List<Result> results = new ArrayList<>();
		for (int i = Demo.R1; i < Demo.R1 + 3; i++) {
			ItemView v = at(slots, i);
			ShardItemReader.Hit h = v == null ? null : ShardItemReader.read(d, v);
			if (h != null && loreHas(v, Demo.RESULT)) results.add(new Result(i, h.shard(), amount(v), loreHas(v, Demo.CHOSEN)));
		}
		int showSlot = show != null && show.name().equals(Demo.SHOW_NAME) ? Demo.SHOW : -1;
		int confirmSlot = conf != null && conf.name().equals(Demo.CONFIRM_NAME) && loreHas(conf, "click to fuse") ? Demo.CONFIRM : -1;
		State st;
		if (first == null) st = State.EMPTY;
		else if (second == null) st = State.FIRST;
		else if (results.isEmpty()) st = State.BOTH;
		else if (results.stream().noneMatch(Result::chosen)) st = State.RESULTS;
		else st = State.CONFIRM;
		if (!shape) notes.add("demo layout incomplete");
		return new View(true, shape, st, first, second, choices, results, showSlot, confirmSlot, "demo-v1", notes, "FUSION|demo|" + st);
	}

	/**
	 * Unbekanntes (echtes) Menü: Zustand nur geschätzt (Shards mit "selected" in der Lore = gewählt, Lore mit "result" =
	 * Ergebnis, Knopf "Confirm/Fuse" = Bestätigen). Nie sicher.
	 */
	private static View tolerant(ShardData d, String t, List<ItemView> slots) {
		List<SlotShard> selected = new ArrayList<>(), choices = new ArrayList<>();
		List<Result> results = new ArrayList<>();
		int confirm = -1;
		StringBuilder shape = new StringBuilder();
		for (int i = 0; i < slots.size(); i++) {
			ItemView v = slots.get(i);
			if (v == null || v.empty()) continue;
			ShardItemReader.Hit h = ShardItemReader.read(d, v);
			if (h != null) {
				shape.append(i).append('S');
				if (loreHas(v, "result")) results.add(new Result(i, h.shard(), amount(v), loreHas(v, "selected") || loreHas(v, "chosen")));
				else if (loreHas(v, "selected")) selected.add(new SlotShard(i, h.shard(), h.count()));
				else choices.add(new SlotShard(i, h.shard(), h.count()));
			} else {
				shape.append(i).append(':').append(v.name().replaceAll("\\d+", "#")).append(';');
				if (confirm < 0 && CONFIRM.matcher(v.name()).matches()) confirm = i;
			}
		}
		SlotShard first = selected.isEmpty() ? null : selected.get(0), second = selected.size() > 1 ? selected.get(1) : null;
		State st;
		if (!results.isEmpty()) st = results.stream().anyMatch(Result::chosen) ? State.CONFIRM : State.RESULTS;
		else if (second != null) st = State.BOTH;
		else if (first != null) st = State.FIRST;
		else st = State.UNKNOWN;
		List<String> notes = List.of("layout not verified: no markings, no click help");
		String key = "FUSION|" + t.replaceAll("\\d+", "#") + "|" + st + "|" + Integer.toHexString(shape.toString().hashCode());
		return new View(true, false, st, first, second, choices, results, -1, confirm, "unknown", notes, key);
	}
}
