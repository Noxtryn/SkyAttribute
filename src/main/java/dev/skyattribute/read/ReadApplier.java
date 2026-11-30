package dev.skyattribute.read;

import dev.skyattribute.config.GameStore;
import dev.skyattribute.config.PlanStore;
import dev.skyattribute.config.StockStore;
import dev.skyattribute.planner.PlanProfile;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Überträgt Leser-Ergebnisse in die Speicher. Solange das SkyBlock-Profil unbekannt ist, wird nichts geschrieben.
 * Gespeichert werden nur Treffer mit mindestens MEDIUM. Gibt einen kurzen Hinweistext zurück (oder null).
 */
public final class ReadApplier {
	public static final String HUNTING_BOX = "Hunting Box", ATTRIBUTE_MENU = "Attribute Menu", INVENTORY = "Inventory", CHAT = "Chat",
			SLAYER = "Slayer menu", SKILLS = "Skill menu", TAB = "Tab list", STATS = "Stats menu", STORAGE = "Storage";
	/** Nach so langer Pause zählen gesehene Hunting-Box-Seiten nicht mehr als ein Durchgang. */
	private static final long PAGE_WINDOW = 15 * 60_000L;

	/** Gefangene Shards melden (Shard-ID, Anzahl) – das HUD misst damit die Rate. */
	public static volatile java.util.function.BiConsumer<String, Integer> onCaught = (id, n) -> {};
	/** Ein Fang aus einer Falle ({@code n} Shards): zählt in der Sitzung als "from traps" (gesetzt von der HUD-Logik). */
	public static volatile java.util.function.IntConsumer onTrapCaught = n -> {};
	/**
	 * Fusion laut Chat (Ergebnis, Menge). Der Fusion-Helfer verbucht sie samt Verbrauch und gibt true zurück; sonst zählt
	 * nur das Ergebnis dazu (wie bisher).
	 */
	public static volatile java.util.function.BiPredicate<dev.skyattribute.data.Shard, Integer> onFused = (s, n) -> false;

	private ReadApplier() {}

	public static boolean ready() {
		return GameStore.profile() != null;
	}

	public static String applyMenu(MenuReader.Result r) {
		if (!ready()) return null;
		long now = System.currentTimeMillis();
		StockStore st = StockStore.get();
		switch (r.kind()) {
			case HUNTING_BOX -> {
				int n = 0, kinds = 0;
				for (ShardItemReader.Hit h : r.shards()) {
					if (!h.confidence().atLeast(Confidence.MEDIUM) || h.count() <= 0) continue;
					st.setBoxCount(h.shard().id(), h.count(), HUNTING_BOX);
					n += h.count();
					kinds++;
				}
				st.saveNow();
				GameStore.Sync s = GameStore.sync(HUNTING_BOX);
				if (now - s.pagesSince > PAGE_WINDOW) {
					s.pages.clear();
					s.pagesSince = now;
				}
				if (r.page() > 0) s.pages.add(r.page());
				if (r.pages() > 0) s.totalPages = r.pages();
				s.time = now;
				s.detail = kinds + " kinds" + (r.page() > 0 ? ", page " + r.page() + (r.pages() > 0 ? "/" + r.pages() : "") : "");
				GameStore.changed();
				return "Hunting Box read: " + n + " shards" + (r.page() > 0 && r.pages() > 1 ? " (page " + r.page() + "/" + r.pages() + ")" : "");
			}
			case ATTRIBUTE_MENU -> {
				int n = 0;
				for (var e : r.attributeLevels().entrySet()) {
					if (st.level(e.getKey()) != e.getValue()) st.setLevel(e.getKey(), e.getValue(), ATTRIBUTE_MENU);
					n++;
				}
				GameStore.State gs = GameStore.state();
				gs.attributeEnabled.putAll(r.attributeEnabled());
				if (r.totals().containsKey("found")) gs.attributesFound = r.totals().get("found");
				if (r.totals().containsKey("maxed")) gs.attributesMaxed = r.totals().get("maxed");
				if (r.totals().containsKey("total")) gs.attributesTotal = r.totals().get("total");
				GameStore.Sync s = GameStore.sync(ATTRIBUTE_MENU);
				if (now - s.pagesSince > PAGE_WINDOW) {
					s.pages.clear();
					s.pagesSince = now;
				}
				if (r.page() > 0) s.pages.add(r.page());
				if (r.pages() > 0) s.totalPages = r.pages();
				s.time = now;
				s.detail = n + " attributes" + (r.page() > 0 ? ", page " + r.page() + (r.pages() > 0 ? "/" + r.pages() : "") : "");
				GameStore.changed();
				fillPlanner();
				return "Attribute Menu read: " + n + " attributes" + (r.page() > 0 && r.pages() > 1 ? " (page " + r.page() + "/" + r.pages() + ")" : "");
			}
			case STATS -> {
				Integer hf = r.totals().get("hunterFortune");
				if (hf == null) return null;
				GameStore.state().hunterFortune = hf;
				GameStore.state().hunterFortuneSource = STATS;
				GameStore.state().hunterFortuneTime = now;
				GameStore.Sync s = GameStore.sync(STATS);
				s.time = now;
				s.detail = "Hunter Fortune " + hf;
				GameStore.changed();
				fillPlanner();
				return "Hunter Fortune read: " + hf;
			}
			case SLAYER -> {
				if (r.slayer().isEmpty()) return null;
				GameStore.state().slayer.putAll(r.slayer());
				GameStore.Sync s = GameStore.sync(SLAYER);
				s.time = now;
				s.detail = r.slayer().size() + " bosses";
				GameStore.changed();
				return "Slayer levels read";
			}
			case SKILLS -> {
				if (r.skills().isEmpty()) return null;
				GameStore.state().skills.putAll(r.skills());
				GameStore.Sync s = GameStore.sync(SKILLS);
				s.time = now;
				s.detail = r.skills().size() + " skills";
				GameStore.changed();
				fillPlanner();
				return "Skill levels read";
			}
			default -> {
				return null;
			}
		}
	}

	/** Shards als Item im Inventar (komplett ersetzt). */
	public static void applyInventory(List<ShardItemReader.Hit> hits) {
		if (!ready()) return;
		Map<String, Integer> inv = new HashMap<>();
		for (ShardItemReader.Hit h : hits) {
			if (h.confidence().atLeast(Confidence.MEDIUM)) inv.merge(h.shard().id(), Math.max(1, h.count()), Integer::sum);
		}
		StockStore stock = StockStore.get();
		Map<String, Integer> before = stock.inventorySnapshot();
		if (stock.setInventory(inv)) {
			// was das Inventar verloren hat: eine Box-Zeile dazu ist ein Umzug, kein Fang (BoxSends)
			for (var e : before.entrySet()) {
				int now = inv.getOrDefault(e.getKey(), 0);
				if (now < e.getValue()) HuntApplier.inventoryRemoved(e.getKey(), e.getValue() - now);
			}
			GameStore.Sync s = GameStore.sync(INVENTORY);
			s.time = System.currentTimeMillis();
			s.detail = inv.values().stream().mapToInt(Integer::intValue).sum() + " shards as items";
			GameStore.changed();
		}
	}

	/**
	 * Ein Lager (Ender Chest-Seite, Rucksack, Truhe) gelesen: seine Shard-Items ersetzen den alten Inhalt dieses Lagers.
	 * Gibt einen Hinweis zurück, wenn sich etwas geändert hat.
	 */
	public static String applyContainer(String key, String label, List<ShardItemReader.Hit> hits, java.util.Collection<String> drop) {
		if (!ready()) return null;
		Map<String, Integer> c = new HashMap<>();
		for (ShardItemReader.Hit h : hits) {
			if (h.confidence().atLeast(Confidence.MEDIUM)) c.merge(h.shard().id(), Math.max(1, h.count()), Integer::sum);
		}
		if (!StockStore.get().setContainer(key, label, c, drop)) return null;
		int total = c.values().stream().mapToInt(Integer::intValue).sum();
		GameStore.Sync s = GameStore.sync(STORAGE);
		s.time = System.currentTimeMillis();
		s.detail = label;
		GameStore.changed();
		return total == 0 ? null : label + " read: " + total + " shard" + (total == 1 ? "" : "s");
	}

	public static String applyChat(ChatReader.Event e) {
		if (!ready() || e.kind() == ChatReader.Kind.NONE || e.shard() == null) return null;
		StockStore st = StockStore.get();
		switch (e.kind()) {
			case CAUGHT -> {
				st.addRead(e.shard().id(), e.amount(), CHAT);
				onCaught.accept(e.shard().id(), e.amount());
				HuntApplier.caught(e.shard().id(), e.amount());
			}
			case FUSED -> {
				if (!onFused.test(e.shard(), e.amount())) st.addRead(e.shard().id(), e.amount(), CHAT);
			}
			case SYPHONED -> {
				if (e.level() > 0) st.setLevel(e.shard().id(), e.level(), CHAT);
			}
			default -> {}
		}
		GameStore.Sync s = GameStore.sync(CHAT);
		s.time = System.currentTimeMillis();
		s.detail = e.kind().name().toLowerCase(java.util.Locale.ROOT) + " " + e.shard().name();
		GameStore.changed();
		return null; // keine Einblendung je Chatzeile
	}

	/** Tab-Liste/Scoreboard. Gibt true zurück, wenn sich etwas geändert hat. */
	public static boolean applyInfo(InfoReader.Info i) {
		boolean changed = false;
		if (i.profile() != null && !i.profile().equals(GameStore.profile())) {
			GameStore.setProfile(i.profile());
			changed = true;
		}
		if (i.island() != null && !i.island().equals(GameStore.island())) {
			GameStore.setIsland(i.island());
			changed = true;
		}
		if (!ready()) return changed;
		GameStore.State s = GameStore.state();
		boolean data = false;
		if (i.skyblockLevel() >= 0 && i.skyblockLevel() != s.skyblockLevel) {
			s.skyblockLevel = i.skyblockLevel();
			data = true;
		}
		if (i.hunterFortune() >= 0 && i.hunterFortune() != s.hunterFortune) {
			s.hunterFortune = i.hunterFortune();
			s.hunterFortuneSource = TAB;
			s.hunterFortuneTime = System.currentTimeMillis();
			data = true;
		}
		for (var e : i.skills().entrySet()) if (!e.getValue().equals(s.skills.put(e.getKey(), e.getValue()))) data = true;
		for (var e : i.slayer().entrySet()) if (!e.getValue().equals(s.slayer.put(e.getKey(), e.getValue()))) data = true;
		if (data) {
			GameStore.Sync y = GameStore.sync(TAB);
			y.time = System.currentTimeMillis();
			y.detail = "profile, skills, stats";
			GameStore.changed();
			fillPlanner();
		}
		return changed || data;
	}

	/** Hunter Fortune und Hunting-Level in den Planer (nur Profile, bei denen sie nicht von Hand gesetzt sind). */
	/**
	 * Hunter Fortune aus irgendeinem Menü (tolerant gelesen, {@link MenuReader#hunterFortune}); Herkunft = Menütitel. Nur bei
	 * erkanntem Profil und nur bei neuem Wert.
	 */
	public static void applyHunterFortune(int hf, String source) {
		if (hf < 0 || !ready()) return;
		GameStore.State s = GameStore.state();
		String src = source == null || source.isBlank() ? "Menu" : ItemView.strip(source);
		if (s.hunterFortune == hf && src.equals(s.hunterFortuneSource)) return;
		s.hunterFortune = hf;
		s.hunterFortuneSource = src;
		s.hunterFortuneTime = System.currentTimeMillis();
		GameStore.changed();
		fillPlanner();
		ReadToast.show("Hunter Fortune read: " + hf + " (" + src + ")");
	}

	public static void fillPlanner() {
		GameStore.State s = GameStore.state();
		PlanProfile p = PlanStore.active();
		if (!p.switchesFromGame) return;
		boolean ch = false;
		if (s.hunterFortune >= 0 && p.hunterFortune != s.hunterFortune) {
			p.hunterFortune = s.hunterFortune;
			ch = true;
		}
		Integer hl = s.skills.get("hunting");
		if (hl != null && p.huntingLevel != hl) {
			p.huntingLevel = hl;
			ch = true;
		}
		if (ch) PlanStore.changed();
	}
}
