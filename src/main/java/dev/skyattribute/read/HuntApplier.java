package dev.skyattribute.read;

import dev.skyattribute.config.GameStore;
import dev.skyattribute.config.StockStore;
import dev.skyattribute.hunt.BoxSends;
import dev.skyattribute.data.ShardData;
import dev.skyattribute.hunt.Milestones;
import dev.skyattribute.hunt.Trap;
import dev.skyattribute.hunt.TrapBook;
import dev.skyattribute.hunt.TrapReader;

import java.util.List;
import java.util.Locale;

/**
 * Bringt, was die Leser über Fallen und Milestones gesehen haben, in den Speicher des SkyBlock-Profils
 * ({@code GameStore.State.traps} / {@code .milestones}) und schreibt Unbekanntes in den learn-Ordner. Ohne erkanntes Profil wird
 * nichts gespeichert (wie bei allen Lesern). Liest nur, klickt nie.
 */
public final class HuntApplier {
	public static final String TOOLKIT = "Hunting Toolkit", CLOAK = "David's Cloak";

	private HuntApplier() {}

	/**
	 * Lern-Dateien gibt es nur von einem echten Server. Im Einzelspieler (Nachbau, Testwelt, Selbsttest) wären sie erfunden und
	 * würden später als Hypixel-Wortlaut gelesen.
	 */
	static boolean learning() {
		net.minecraft.client.Minecraft mc = net.minecraft.client.Minecraft.getInstance();
		return mc.getCurrentServer() != null && !mc.hasSingleplayerServer();
	}

	private static TrapBook book() {
		return GameStore.state().traps;
	}

	private static void saved(TrapBook b, int before) {
		if (b.savedRevision() != before) GameStore.changed();
	}

	/**
	 * Die Platzier-Zeile aus dem Chat: eine neue Falle an der Stelle des Spielers. Gibt sie zurück (mit {@code id}) oder null, solange
	 * das Profil nicht erkannt ist.
	 */
	public static Trap placed(TrapReader.Placed p, String island, boolean hasPos, int x, int y, int z) {
		if (!ReadApplier.ready()) return null;
		TrapBook b = book();
		int before = b.savedRevision();
		Trap t = b.placed(p, island, hasPos, x, y, z, System.currentTimeMillis());
		saved(b, before);
		return t;
	}

	/** Die Stelle des Objekts der Falle ist gefunden. */
	public static void position(long id, int x, int y, int z) {
		if (!ReadApplier.ready()) return;
		TrapBook b = book();
		int before = b.savedRevision();
		b.setPosition(id, x, y, z);
		saved(b, before);
	}

	// ------------------------------------------------------------------ HUNT-Zeile, Einsammeln, Box-Zeilen (Phase 15)

	private static final BoxSends BOX = new BoxSends();

	/** "HUNT - N of your Hunting Traps caught something!": N Fallen sind voll (Titel, HUD, nächster Schritt). */
	public static void hunt(int n) {
		if (!ReadApplier.ready()) return;
		TrapBook b = book();
		int before = b.savedRevision();
		b.hunt(n, System.currentTimeMillis());
		saved(b, before);
	}

	/** "You also picked up the trap …": eine Falle eingesammelt; die Box-Zeile davor war ein Fang aus einer Falle. */
	public static void pickedUp() {
		if (!ReadApplier.ready()) return;
		long now = System.currentTimeMillis();
		TrapBook b = book();
		int before = b.savedRevision();
		b.pickedUp(now);
		saved(b, before);
		apply(BOX.pickedUp(now));
	}

	/** "You sent N <Shard> to your Hunting Box.": Umzug oder neu entscheidet das Inventar ({@link BoxSends}). */
	public static void sent(String shardId, int amount) {
		if (!ReadApplier.ready()) return;
		apply(BOX.sent(shardId, amount, System.currentTimeMillis()));
	}

	/** Eine Fangzeile wurde gezählt (dieselbe Box-Zeile kurz danach zählt nicht doppelt). */
	public static void caught(String shardId, int amount) {
		BOX.caught(shardId, amount, System.currentTimeMillis());
	}

	/** Das Inventar hat {@code amount} dieser Shards verloren. */
	public static void inventoryRemoved(String shardId, int amount) {
		apply(BOX.inventoryRemoved(shardId, amount, System.currentTimeMillis()));
	}

	/** Jeden fünften Tick: wartende Box-Zeilen entscheiden ({@code menuOpen}: das Inventar wird gerade nicht gelesen). */
	public static void poll(boolean menuOpen) {
		apply(BOX.poll(System.currentTimeMillis(), menuOpen));
	}

	/** Für den Selbsttest: wartet noch eine Box-Zeile? */
	public static boolean boxWaiting() {
		return BOX.waiting();
	}

	/** Umzug: die Box bekommt sie, das Inventar hat sie schon verloren (Gesamt gleich). Neu: Box und Sitzung; aus einer Falle zusätzlich "from traps". */
	private static void apply(List<BoxSends.Decision> ds) {
		if (ds.isEmpty() || !ReadApplier.ready()) return;
		for (BoxSends.Decision d : ds) {
			StockStore.get().addRead(d.shardId(), d.amount(), ReadApplier.CHAT);
			if (d.verdict() != BoxSends.Verdict.MOVE) ReadApplier.onCaught.accept(d.shardId(), d.amount());
			if (d.verdict() == BoxSends.Verdict.TRAP) ReadApplier.onTrapCaught.accept(d.amount());
			GameStore.Sync s = GameStore.sync(ReadApplier.CHAT);
			s.time = System.currentTimeMillis();
			s.detail = (d.verdict() == BoxSends.Verdict.MOVE ? "moved " : "caught ") + d.amount();
		}
		GameStore.changed();
	}

	/** Eine Chatzeile über Fallen, die wir nicht verstehen: einmal je Format in den learn-Ordner (nie Spieler-Chat). */
	public static void learnChat(ShardData d, String text, String formatted, java.util.Collection<String> names) {
		if (!learning()) return;
		String t = ItemView.strip(text);
		if (ChatReader.PLAYER_CHAT.matcher(t).find() || t.regionMatches(true, 0, "[NPC]", 0, 5)) return;
		Learn.write("chat", "trap|" + ChatReader.formatKey(d, text), "text: " + text + "\nfmt:  " + formatted + "\n", names);
	}

	/** Toolkit und David's Cloak. Gibt true zurück, wenn das Menü eines davon war (dann liest der Rest des Lesers es nicht noch einmal). */
	public static boolean menu(String title, List<ItemView> views) {
		String t = ItemView.strip(title == null ? "" : title);
		if (t.toLowerCase(Locale.ROOT).contains("hunting toolkit")) {
			toolkit(t, views);
			return true;
		}
		if (Milestones.isCloakTitle(t)) {
			cloak(t, views);
			return true;
		}
		return false;
	}

	private static void toolkit(String title, List<ItemView> views) {
		TrapReader.Toolkit tk = TrapReader.toolkit(views);
		if (!tk.extra().isEmpty() && learning()) {
			// der Wortlaut einer vollen/leeren Falle (oder von etwas Neuem): einmal je Wortlaut
			GameReader.learnAll("menu", "toolkit-extra|" + shape(tk.extra()), title, "toolkit traps=" + tk.placed().keySet() + " extra=" + tk.extra(), views);
		}
		if (!ReadApplier.ready()) {
			ReadToast.show("Toolkit seen, profile not known yet");
			return;
		}
		TrapBook b = book();
		int before = b.savedRevision();
		b.toolkit(tk, System.currentTimeMillis());
		saved(b, before);
		GameStore.Sync s = GameStore.sync(TOOLKIT);
		s.time = System.currentTimeMillis();
		s.detail = tk.placed().size() + " placed, " + tk.trapItems() + " traps";
		GameStore.changed();
		ReadToast.show("Toolkit read: " + tk.placed().size() + " trap" + (tk.placed().size() == 1 ? "" : "s") + " placed");
	}

	private static void cloak(String title, List<ItemView> views) {
		Milestones.Reading r = Milestones.read(views);
		if ((!r.unknown().isEmpty() || r.rows().isEmpty()) && learning()) {
			GameReader.learnAll("menu", "cloak-unknown|" + shape(r.unknown()) + "|" + r.rows().size(), title, "cloak rows=" + r.rows().size() + " unknown="
					+ r.unknown().size(), views);
		}
		if (!ReadApplier.ready()) {
			ReadToast.show("David's Cloak seen, profile not known yet");
			return;
		}
		if (r.rows().isEmpty()) return;
		GameStore.State st = GameStore.state();
		st.milestones.apply(r.rows(), System.currentTimeMillis());
		GameStore.Sync s = GameStore.sync(CLOAK);
		s.time = System.currentTimeMillis();
		s.detail = r.rows().size() + " milestones";
		GameStore.changed();
		ReadToast.show("David's Cloak read: " + r.rows().size() + " milestones");
	}

	/** Das Tab-Widget "Shard Traps" (alle 2 s), falls es da ist. {@code island}: oberste Region des Spielers. */
	public static void tab(List<String> tabLines, String island, java.util.function.Supplier<java.util.Collection<String>> names) {
		TrapReader.TabBlock b = TrapReader.tab(tabLines);
		if (!b.found()) return;
		boolean known = !b.traps().isEmpty() && b.traps().stream().allMatch(TrapReader.TabTrap::empty);
		if (learning() && !known) Learn.write("tab", "shard-traps|" + shape(b.raw()), "shard traps block (" + b.raw().size() + " lines):\n" + String.join("\n", b.raw())
				+ "\n\nparsed: traps=" + b.traps() + " fullList=" + b.fullList() + " count=" + b.count() + "/" + b.max() + "\n", names.get());
		if (!ReadApplier.ready()) return;
		TrapBook book = book();
		int before = book.savedRevision();
		book.tab(b, island == null ? "" : island, System.currentTimeMillis());
		saved(book, before);
	}

	/** Zeilenform für Lern-Schlüssel: Zahlen weg, damit jede Form nur einmal gemerkt wird. */
	private static String shape(List<String> lines) {
		return String.join("|", lines).replaceAll("\\d+", "#").toLowerCase(Locale.ROOT);
	}
}
