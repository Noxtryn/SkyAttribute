package dev.skyattribute.read;

import dev.skyattribute.SkyAttribute;
import dev.skyattribute.config.GameStore;
import dev.skyattribute.config.Settings;
import dev.skyattribute.data.ShardData;
import dev.skyattribute.data.ShardDb;
import dev.skyattribute.dump.TextFormat;
import dev.skyattribute.hunt.TrapReader;
import dev.skyattribute.mixin.PlayerTabOverlayAccessor;
import dev.skyattribute.util.Guard;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.scores.DisplaySlot;
import net.minecraft.world.scores.Objective;
import net.minecraft.world.scores.PlayerScoreEntry;
import net.minecraft.world.scores.PlayerTeam;
import net.minecraft.world.scores.Scoreboard;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;

/**
 * Liest, was das Spiel zeigt: offene Menüs (nur wenn sich ihr Inhalt ändert), das Inventar (alle Sekunde, nur bei
 * Änderung), Chatzeilen und Tab-Liste/Scoreboard (alle 2 s). Klickt nie, blättert nie, schickt nichts. Je ItemStack wird
 * die gelesene Form gemerkt. Fehler: Guard schaltet den Leser ab, das Spiel läuft weiter.
 */
public final class GameReader {
	private static final String GUARD = "reader";
	private static final Map<ItemStack, ItemView> VIEWS = new WeakHashMap<>();
	private static final Map<ItemStack, ShardItemReader.Hit> HITS = new WeakHashMap<>();
	private static final Object NO_HIT = new Object();
	private static final Map<ItemStack, Object> HIT_CACHE = new WeakHashMap<>();
	private static long menuSig, invSig;
	private static int menuStable = -1, ticks;
	private static AbstractContainerScreen<?> watched;
	private static boolean menuRead;
	/** Letztes gelesenes Menü (für Selbsttest und Profile-Seite). */
	public static volatile MenuReader.Result lastMenu;
	public static volatile String lastMenuTitle = "";
	public static volatile InfoReader.Info lastInfo;
	private static final Set<String> TAB_LEARNED = new HashSet<>();
	private static long skyblockSince;

	private GameReader() {}

	public static void register() {
		ScreenEvents.AFTER_INIT.register((mc, screen, w, h) -> {
			if (screen instanceof AbstractContainerScreen<?> cs) {
				watched = cs;
				menuSig = 0;
				menuStable = -1;
				menuRead = false;
				ScreenEvents.remove(screen).register(s -> {
					if (watched == s) watched = null;
				});
			}
		});
		ClientReceiveMessageEvents.GAME.register((message, overlay) -> {
			if (!overlay) Guard.run(GUARD + "-chat", () -> onGameMessage(message));
		});
		// Truhen haben keinen eigenen Titel: die zuletzt angeklickte Position merken (nur lesen, nichts verändern)
		net.fabricmc.fabric.api.event.player.UseBlockCallback.EVENT.register((player, level, hand, hit) -> {
			if (level.isClientSide() && hit != null) {
				lastBlock = hit.getBlockPos().immutable();
				lastBlockAt = System.currentTimeMillis();
			}
			return net.minecraft.world.InteractionResult.PASS;
		});
	}

	private static net.minecraft.core.BlockPos lastBlock;
	private static long lastBlockAt;

	/** Aus dem Client-Tick. */
	public static void tick(Minecraft mc) {
		Guard.run(GUARD, () -> {
			ShardData d = ShardDb.get();
			if (d == null || mc.player == null) return;
			ticks++;
			TrapWatch.tick(mc);
			if (watched != null && mc.gui.screen() == watched) watchMenu(mc, d, watched);
			if (ticks % 20 == 0 && !(mc.gui.screen() instanceof AbstractContainerScreen<?>)) inventory(mc, d);
			// Box-Zeilen ohne Inventar-Verlust sind neu (BoxSends); solange ein Menü offen ist, wartet die Entscheidung
			if (ticks % 5 == 0) HuntApplier.poll(mc.gui.screen() instanceof AbstractContainerScreen<?>);
			if (ticks % 40 == 5) info(mc);
		});
	}

	// ------------------------------------------------------------------ Items

	public static ItemView view(ItemStack s) {
		if (s == null || s.isEmpty()) return null;
		ItemView v = VIEWS.get(s);
		if (v != null && v.count() == s.getCount()) return v;
		List<String> lore = new ArrayList<>();
		ItemLore l = s.get(DataComponents.LORE);
		if (l != null) for (Component c : l.lines()) lore.add(c.getString());
		Map<String, Integer> attrs = new HashMap<>();
		String id = "";
		CustomData cd = s.get(DataComponents.CUSTOM_DATA);
		if (cd != null && !cd.isEmpty()) {
			CompoundTag t = cd.copyTag();
			CompoundTag ex = t.getCompoundOrEmpty("ExtraAttributes");
			CompoundTag a = t.getCompound("attributes").orElse(ex.getCompoundOrEmpty("attributes"));
			for (String k : a.keySet()) {
				Tag x = a.get(k);
				if (x != null) x.asInt().ifPresent(i -> attrs.put(k, i));
			}
			id = t.getStringOr("id", ex.getStringOr("id", ""));
		}
		v = new ItemView(s.getHoverName().getString(), lore, s.getCount(), attrs, id);
		VIEWS.put(s, v);
		return v;
	}

	static ShardItemReader.Hit hit(ShardData d, ItemStack s) {
		Object c = HIT_CACHE.get(s);
		if (c == NO_HIT) return null;
		if (c instanceof ShardItemReader.Hit h && h.count() == s.getCount()) return h;
		ItemView v = view(s);
		ShardItemReader.Hit h = v == null ? null : ShardItemReader.read(d, v);
		HIT_CACHE.put(s, h == null ? NO_HIT : h);
		return h;
	}

	// ------------------------------------------------------------------ Menüs

	private static void watchMenu(Minecraft mc, ShardData d, AbstractContainerScreen<?> s) {
		long sig = s.getTitle().getString().hashCode();
		List<ItemStack> stacks = new ArrayList<>();
		for (Slot slot : s.getMenu().slots) {
			if (slot.container instanceof Inventory) continue;
			ItemStack st = slot.getItem();
			stacks.add(st);
			sig = sig * 31 + System.identityHashCode(st) * 7L + st.getCount();
		}
		if (sig != menuSig) {
			menuSig = sig;
			menuStable = 0;
			return;
		}
		if (menuStable < 0 || ++menuStable != 3) return; // 3 Ticks unverändert, dann einmal lesen
		String title = s.getTitle().getString();
		MenuReader.Kind kind = MenuReader.classify(title);
		List<ItemView> views = new ArrayList<>();
		boolean shardLike = false;
		for (ItemStack st : stacks) {
			ItemView v = view(st);
			views.add(v);
			if (v != null && (v.text().toUpperCase(java.util.Locale.ROOT).contains("SHARD (ID")
					|| v.lore().stream().anyMatch(l -> ShardItemReader.SOURCE_LINE.matcher(l).find()))) shardLike = true;
		}
		// Hunter Fortune steht vielleicht in irgendeinem Menü: tolerant lesen, Herkunft = Menütitel
		if (kind != MenuReader.Kind.STATS) ReadApplier.applyHunterFortune(MenuReader.hunterFortune(views), title);
		// Lager (Ender Chest, Rucksäcke, Truhen): Shard-Items zählen zum Bestand, auch "jetzt leer"
		StorageKey.Key sk = StorageKey.of(title);
		if (sk != null) storage(d, sk, stacks);
		// Hunting Toolkit (Fallen) und David's Cloak (Milestones): eigene Leser, danach nichts mehr für dieses Menü
		if (kind == MenuReader.Kind.OTHER && HuntApplier.menu(title, views)) return;
		if (kind == MenuReader.Kind.OTHER && !shardLike) return;
		if (kind == MenuReader.Kind.STATS && !ReadApplier.ready()) return;
		MenuReader.Result r = MenuReader.read(d, title, views);
		lastMenu = r;
		lastMenuTitle = title;
		menuRead = true;
		String note = ReadApplier.applyMenu(r);
		if (note != null) ReadToast.show(note);
		else if (!ReadApplier.ready() && kind != MenuReader.Kind.OTHER) ReadToast.show(kind.label + " seen, profile not known yet");
		// die Fusion Machine lernt der Fusion-Helfer selbst (jeden Zustand einmal, alle Slots)
		if ((r.unclear() || kind == MenuReader.Kind.OTHER) && sk == null && !dev.skyattribute.fusionhelp.FusionMenu.isFusionTitle(title)) {
			learnMenu(mc, d, title, views, r);
		}
	}

	private static void storage(ShardData d, StorageKey.Key sk, List<ItemStack> stacks) {
		StorageKey.Key key = sk;
		List<String> drop = new ArrayList<>();
		if (sk.needsPos()) {
			// Truhe: nur mit frisch angeklickter Position (sonst wüssten wir nicht, welche); große Truhe = Nachbar-Hälfte vergessen
			if (lastBlock == null || System.currentTimeMillis() - lastBlockAt > 3000) return;
			key = StorageKey.chest(lastBlock.getX(), lastBlock.getY(), lastBlock.getZ());
			for (net.minecraft.core.Direction dir : net.minecraft.core.Direction.values()) {
				net.minecraft.core.BlockPos n = lastBlock.relative(dir);
				drop.add(StorageKey.chest(n.getX(), n.getY(), n.getZ()).id());
			}
		}
		List<ShardItemReader.Hit> hits = new ArrayList<>();
		for (ItemStack st : stacks) {
			ShardItemReader.Hit h = hit(d, st);
			if (h != null) hits.add(new ShardItemReader.Hit(h.shard(), h.level(), st.getCount(), h.countFrom(), h.confidence(), h.how(),
					h.levelKnown(), h.enabled()));
		}
		String note = ReadApplier.applyContainer(key.id(), key.label(), hits, drop);
		if (note != null) ReadToast.show(note);
	}

	/** Für den Fusion-Helfer: ein Menü mit allen Slots in den learn-Ordner (je {@code key} einmal). */
	public static void learnAll(String kind, String key, String title, String reader, List<ItemView> views) {
		StringBuilder sb = new StringBuilder();
		sb.append("title: ").append(title).append('\n').append("reader: ").append(reader).append("\n\n");
		for (int i = 0; i < views.size(); i++) {
			ItemView v = views.get(i);
			if (v == null) continue;
			sb.append("slot ").append(i).append(": ").append(v.name()).append("  (stack ").append(v.count()).append(")\n");
			for (String l : v.lore()) sb.append("    | ").append(l).append('\n');
			if (!v.itemId().isEmpty()) sb.append("    id: ").append(v.itemId()).append('\n');
		}
		Learn.write(kind, key, sb.toString(), names(Minecraft.getInstance()));
	}

	/** Für den Fusion-Helfer: eine Notiz (z. B. Abweichung von den Daten) in den learn-Ordner (je {@code key} einmal). */
	public static void learnNote(String kind, String key, String text) {
		Learn.write(kind, key, text, names(Minecraft.getInstance()));
	}

	private static void learnMenu(Minecraft mc, ShardData d, String title, List<ItemView> views, MenuReader.Result r) {
		StringBuilder key = new StringBuilder(r.kind().name()).append('|').append(title.replaceAll("\\d+", "#"));
		StringBuilder sb = new StringBuilder();
		sb.append("title: ").append(title).append('\n');
		sb.append("reader: kind=").append(r.kind()).append(" shards=").append(r.shards().size()).append(" page=").append(r.page()).append('/')
				.append(r.pages()).append(" confidence=").append(r.confidence()).append(" notes=").append(r.notes()).append("\n\n");
		int i = 0, written = 0;
		for (ItemView v : views) {
			if (v != null && written < 30) {
				sb.append("slot ").append(i).append(": ").append(v.name()).append("  (stack ").append(v.count()).append(")\n");
				for (String l : v.lore()) sb.append("    | ").append(l).append('\n');
				if (!v.attributes().isEmpty()) sb.append("    attributes: ").append(v.attributes()).append('\n');
				if (!v.itemId().isEmpty()) sb.append("    id: ").append(v.itemId()).append('\n');
				key.append('|').append(v.name().replaceAll("\\d+", "#").length() > 0 ? v.lore().size() : 0);
				written++;
			}
			i++;
		}
		// fremde Menüs mit Shard-Items (Läden, Toolkit, Ender Chest …) nur einmal je Titel merken, nicht bei jedem neuen Inhalt
		String k = r.kind() == MenuReader.Kind.OTHER ? "OTHER|" + title.replaceAll("\\d+", "#") : key.toString();
		Learn.write("menu", k, sb.toString(), names(mc));
	}

	// ------------------------------------------------------------------ Inventar

	private static void inventory(Minecraft mc, ShardData d) {
		Inventory inv = mc.player.getInventory();
		long sig = 0;
		for (int i = 0; i < inv.getContainerSize(); i++) {
			ItemStack st = inv.getItem(i);
			sig = sig * 31 + System.identityHashCode(st) * 7L + st.getCount();
		}
		if (sig == invSig) return;
		invSig = sig;
		List<ShardItemReader.Hit> hits = new ArrayList<>();
		for (int i = 0; i < inv.getContainerSize(); i++) {
			ShardItemReader.Hit h = hit(d, inv.getItem(i));
			if (h != null) hits.add(h);
		}
		ReadApplier.applyInventory(hits);
	}

	// ------------------------------------------------------------------ Chat

	public static void onGameMessage(Component message) {
		ShardData d = ShardDb.get();
		if (d == null) return;
		String text = message.getString();
		TrapReader.Placed placed = TrapReader.placed(text);
		if (placed != null) {
			trapPlaced(Minecraft.getInstance(), d, placed);
			return;
		}
		// "HUNT - 4 of your Hunting Traps caught something!" (echt): so viele Fallen sind voll. Die Mod klickt die Zeile nie.
		int hunt = TrapReader.hunt(text);
		if (hunt >= 0) {
			HuntApplier.hunt(hunt);
			return;
		}
		if (TrapReader.collectHint(text)) return;
		// "You also picked up the trap …" (Wiki): eine Falle eingesammelt; die Zeile davor nannte den Shard
		if (TrapReader.pickedUp(text)) {
			HuntApplier.pickedUp();
			return;
		}
		if (TrapReader.looksLikeTrapLine(text)) {
			Minecraft mc = Minecraft.getInstance();
			HuntApplier.learnChat(d, text, TextFormat.visible(TextFormat.legacy(message)), names(mc));
		}
		ChatReader.Event e = ChatReader.parse(d, text);
		if (e.kind() == ChatReader.Kind.SENT) HuntApplier.sent(e.shard().id(), e.amount());
		else if (e.kind() != ChatReader.Kind.NONE) ReadApplier.applyChat(e);
		else if (e.unclear()) {
			Minecraft mc = Minecraft.getInstance();
			Learn.write("chat", ChatReader.formatKey(d, text), "text: " + TextFormat.visible(text) + "\nfmt:  " + TextFormat.visible(TextFormat.legacy(message)) + "\n",
					names(mc));
		}
	}

	/** "You placed a Trap …": die Falle ins Buch, an der Stelle des Spielers; danach sucht {@link TrapWatch} ihr Objekt. */
	private static void trapPlaced(Minecraft mc, ShardData d, TrapReader.Placed p) {
		String island = dev.skyattribute.hunt.Islands.top(d, GameStore.island());
		boolean pos = mc.player != null;
		net.minecraft.core.BlockPos bp = pos ? mc.player.blockPosition() : net.minecraft.core.BlockPos.ZERO;
		dev.skyattribute.hunt.Trap t = HuntApplier.placed(p, island, pos, bp.getX(), bp.getY(), bp.getZ());
		if (t != null && pos) TrapWatch.start(mc, t.id);
	}

	// ------------------------------------------------------------------ Tab-Liste und Scoreboard

	private static void info(Minecraft mc) {
		var conn = mc.getConnection();
		if (conn == null || mc.level == null) return;
		List<String> tab = new ArrayList<>();
		var overlay = mc.gui.hud.getTabList();
		PlayerTabOverlayAccessor acc = (PlayerTabOverlayAccessor) overlay;
		if (acc.skyattribute$getHeader() != null) tab.addAll(List.of(acc.skyattribute$getHeader().getString().split("\n")));
		List<PlayerInfo> infos = new ArrayList<>(conn.getListedOnlinePlayers());
		infos.sort(Comparator.comparingInt((PlayerInfo p) -> -p.getTabListOrder())
				.thenComparing(p -> p.getTeam() != null ? p.getTeam().getName() : "")
				.thenComparing(p -> p.getProfile().name(), String.CASE_INSENSITIVE_ORDER));
		for (PlayerInfo p : infos) tab.add(overlay.getNameForDisplay(p).getString());
		if (acc.skyattribute$getFooter() != null) tab.addAll(List.of(acc.skyattribute$getFooter().getString().split("\n")));
		List<String> board = scoreboard(mc.level.getScoreboard());
		InfoReader.Info i = InfoReader.read(tab, board);
		lastInfo = i;
		ReadApplier.applyInfo(i);
		// Tab-Widget "Shard Traps" (falls vorhanden): Fallen auf dieser Insel
		ShardData sd = ShardDb.get();
		HuntApplier.tab(tab, dev.skyattribute.hunt.Islands.top(sd, i.island() != null ? i.island() : GameStore.island()), () -> names(mc));
		// SkyBlock erkannt, aber kein Profil gefunden → Tab-Format einmal lernen
		GameStore.inSkyBlock(!board.isEmpty() && board.get(0).toUpperCase(java.util.Locale.ROOT).contains("SKYBLOCK"));
		boolean skyblock = board.stream().anyMatch(l -> l.toUpperCase(java.util.Locale.ROOT).contains("SKYBLOCK"))
				|| tab.stream().anyMatch(l -> l.contains("Area:") || l.contains("Profile"));
		if (skyblock && skyblockSince == 0) skyblockSince = System.nanoTime();
		// erst nach 60 s ohne Profil lernen (gleich nach dem Betreten ist die Tab-Liste noch nicht voll)
		if (skyblock && i.profile() == null && System.nanoTime() - skyblockSince > 60_000_000_000L && TAB_LEARNED.add("tab")) {
			Learn.write("tab", "tab-no-profile", "tab lines:\n" + String.join("\n", tab) + "\n\nscoreboard:\n" + String.join("\n", board), names(mc));
		}
	}

	private static List<String> scoreboard(Scoreboard sb) {
		List<String> out = new ArrayList<>();
		Objective side = sb.getDisplayObjective(DisplaySlot.SIDEBAR);
		if (side == null) return out;
		out.add(side.getDisplayName().getString());
		List<PlayerScoreEntry> entries = new ArrayList<>(sb.listPlayerScores(side));
		entries.removeIf(PlayerScoreEntry::isHidden);
		entries.sort(Comparator.comparingInt(PlayerScoreEntry::value).reversed());
		for (PlayerScoreEntry e : entries) {
			PlayerTeam team = sb.getPlayersTeam(e.owner());
			Component name = e.display() != null ? e.display() : Component.literal(e.owner());
			out.add(PlayerTeam.formatNameForTeam(team, name).getString());
		}
		return out;
	}

	/** Namen, die aus Lern-Dateien raus müssen: eigener Name und alle Spieler der Tab-Liste. */
	static Set<String> names(Minecraft mc) {
		Set<String> n = new HashSet<>();
		if (mc.player != null) n.add(mc.player.getGameProfile().name());
		var conn = mc.getConnection();
		if (conn != null) for (PlayerInfo p : conn.getListedOnlinePlayers()) n.add(p.getProfile().name());
		return n;
	}

	/** Sitzung zurücksetzen (Selbsttest). */
	public static void resetSession() {
		lastMenu = null;
		lastInfo = null;
		menuSig = invSig = 0;
		GameStore.reset();
	}

	static boolean toastsOn() {
		return Settings.get().readToasts;
	}

	static void log(String s) {
		SkyAttribute.LOG.info("SkyAttribute reader: " + s);
	}
}
