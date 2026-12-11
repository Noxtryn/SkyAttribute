package dev.skyattribute.gui.hud;

import dev.skyattribute.config.GameStore;
import dev.skyattribute.config.PlanStore;
import dev.skyattribute.config.PlaystyleStore;
import dev.skyattribute.config.Settings;
import dev.skyattribute.config.StockStore;
import dev.skyattribute.data.Region;
import dev.skyattribute.data.ShardData;
import dev.skyattribute.data.ShardDb;
import dev.skyattribute.fusion.CostTable;
import dev.skyattribute.fusion.FusionService;
import dev.skyattribute.fusion.Stock;
import dev.skyattribute.gui.PlanCache;
import dev.skyattribute.hud.HudBuilder;
import dev.skyattribute.hud.HudOptions;
import dev.skyattribute.hud.RateMeter;
import dev.skyattribute.hud.RegionTracker;
import dev.skyattribute.hunt.HuntHud;
import dev.skyattribute.hunt.HuntSession;
import dev.skyattribute.hunt.HuntText;
import dev.skyattribute.hunt.Islands;
import dev.skyattribute.hunt.Trap;
import dev.skyattribute.hunt.TrapBook;
import dev.skyattribute.planner.Goal;
import dev.skyattribute.planner.PlanProfile;
import dev.skyattribute.planner.PlanResult;
import dev.skyattribute.planner.Planner;
import dev.skyattribute.read.ReadApplier;
import dev.skyattribute.util.Guard;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvents;

import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Zustand des HUD (Client-Tick, 20-mal pro Sekunde, nie pro Frame): stabile Region, gemessene Raten (je SkyBlock-Profil
 * gespeichert), Plan der angehefteten Ziele, die fertige Ansicht. Die Ansicht wird nur neu gebaut, wenn sich Daten ändern,
 * die Restzeit höchstens einmal pro Sekunde. Fehler schalten über Guard nur das HUD ab.
 */
public final class HudState {
	public static final String GUARD = "hud";
	private static final ExecutorService EXEC = Executors.newSingleThreadExecutor(r -> {
		Thread t = new Thread(r, "SkyAttribute HUD plan");
		t.setDaemon(true);
		return t;
	});
	private static final RegionTracker REGION = new RegionTracker();
	private static final RateMeter RATES = new RateMeter();
	private static final Map<String, Long> DONE_AT = new HashMap<>();
	private static final Map<String, Long> GLINT = new HashMap<>();
	private static final Map<String, Integer> LAST_HAVE = new HashMap<>();
	private static Map<String, Double> lastGoalProgress = Map.of();
	private static String ratesProfile = "\u0000";
	private static int savedRatesRevision = -1;
	private static String demoRegion;
	private static boolean demo;
	private static HudBuilder.View view = HudBuilder.View.EMPTY;
	private static String key = "";
	private static int revision;
	private static String lastRegionDone;
	// Plan nur der angehefteten Ziele (wenn nicht alle angeheftet sind)
	private static CompletableFuture<PlanResult> pinnedPending;
	private static PlanResult pinnedResult;
	private static Stock pinnedStock = Stock.EMPTY, pinnedPendingStock;
	private static String pinnedKey = "", pinnedPendingKey = "";
	// Jäger-Werkzeuge: die Sitzung (nur im Speicher), die Zeilen in der Karte, welche Fallen schon voll waren (für den Titel)
	private static final HuntSession SESSION = new HuntSession();
	private static HuntHud hunt = HuntHud.EMPTY;
	private static String huntKey = "";
	private static Set<Long> fullSeen = Set.of();
	private static String fullProfile;
	// Titel in der Mitte
	private static volatile String title, subtitle;
	private static volatile long titleAt;

	private HudState() {}

	static {
		ReadApplier.onTrapCaught = n -> SESSION.trapCaught(n);
		ReadApplier.onCaught = (id, n) -> {
			String r = REGION.region();
			if (r != null || demo) RATES.caught(id, n, System.currentTimeMillis());
			SESSION.caught(islandName(ShardDb.get()), n, System.currentTimeMillis());
			dev.skyattribute.gui.guide.GuideRuntime.caught(id);
		};
	}

	/** Region nach Name (für "Region" in Tab-Liste/Scoreboard), null = unbekannt. */
	static String regionName(ShardData d, String island) {
		if (island == null) return null;
		Region r = Region.detect(d.regions(), island, island);
		return r == null ? null : r.name();
	}

	public static Map<String, String> parents(ShardData d) {
		Map<String, String> m = new HashMap<>();
		for (Region r : d.regions()) if (r.parent() != null) m.put(r.name(), r.parent());
		return m;
	}

	public static HudOptions options() {
		Settings s = Settings.get();
		// Einfach-Modus: oben die nächste Handlung, darunter höchstens drei Zeilen, kompakt
		if (!s.expertMode) return new HudOptions(false, Math.min(3, s.hudRows), false, false, false, s.hudShowNext, false);
		return new HudOptions(s.hudDetailed, s.hudRows, s.hudShowRate, s.hudShowTime, s.hudShowPlace, s.hudShowNext, s.hudShowActions);
	}

	/** Aus dem Client-Tick. */
	public static void tick(Minecraft mc) {
		Guard.run(GUARD, () -> update(mc));
	}

	private static void update(Minecraft mc) {
		ShardData d = ShardDb.get();
		if (d == null || mc.player == null) return;
		long now = System.currentTimeMillis();
		String region = demo ? demoRegion : REGION.update(regionName(d, GameStore.island()), now);
		RATES.region(region, now);
		ratesForProfile(now);
		PlanCache.poll();
		PlanProfile p = PlanStore.active();
		PlanResult r;
		Stock planStock;
		if (HudBuilder.allPinned(p)) {
			r = PlanCache.result();
			planStock = PlanCache.resultStock();
		} else {
			pinnedPlan(d, p);
			r = pinnedResult;
			planStock = pinnedStock;
		}
		lastResult = r;
		lastStock = planStock;
		updateHunt(d, region, now);
		HudOptions o = options();
		long second = o.detailed() && o.showTime() ? now / 1000 : 0;
		int expiring = 0;
		for (long t : DONE_AT.values()) if (now - t > HudBuilder.DONE_SHOW_MILLIS) expiring++;
		String k = System.identityHashCode(r) + "|" + StockStore.globalRevision() + ":" + StockStore.get().revision() + "|" + region + "|"
				+ Settings.revision() + "|" + RATES.revision() + "|" + second + "|" + expiring + "|" + DONE_AT.size();
		if (k.equals(key)) return;
		key = k;
		HudBuilder.View v = HudBuilder.build(r, parents(d), region, planStock, StockStore.get(), RATES::rate, o, DONE_AT, now, view);
		for (String id : v.newlyDone()) DONE_AT.put(id, now);
		DONE_AT.keySet().removeIf(id -> now - DONE_AT.get(id) > HudBuilder.DONE_SHOW_MILLIS + 60_000);
		for (HudBuilder.Row row : v.rows()) {
			Integer prev = LAST_HAVE.put(row.shardId(), row.have());
			if (prev != null && row.have() > prev) GLINT.put(row.shardId(), now);
		}
		// Titel: Region fertig (nur beim Übergang in derselben Region) und Ziel erreicht
		if (v.regionDone() && region != null && !region.equals(lastRegionDone) && !view.regionDone() && Objects.equals(view.region(), region)) {
			title("REGION DONE", region);
		}
		lastRegionDone = v.regionDone() ? region : null;
		if (r != null) {
			for (Goal g : p.goals) {
				Double before = lastGoalProgress.get(g.id), after = r.goalProgress.get(g.id);
				if (before != null && after != null && before < 0.999 && after >= 0.999 && g.onHud) title("GOAL DONE", g.label(d));
			}
			lastGoalProgress = new HashMap<>(r.goalProgress);
		}
		view = v;
		revision++;
	}

	/** Oberste Region des Spielers (Name der Insel für Fallen und Sitzung); "" = unbekannt. */
	public static String islandName(ShardData d) {
		return demo ? Islands.top(d, demoRegion) : Islands.top(d, GameStore.island());
	}

	/** Zeilen der Jäger-Werkzeuge neu bauen, wenn sich etwas ändert (Buch, Sitzung, Insel, Einstellungen, volle Minute). */
	private static void updateHunt(ShardData d, String region, long now) {
		String island = islandName(d);
		TrapBook book = GameStore.state().traps;
		String k = book.revision() + "|" + SESSION.revision() + "|" + island + "|" + Settings.revision() + "|" + now / 60_000 + "|" + GameStore.profile() + "|"
				+ region;
		if (k.equals(huntKey)) return;
		huntKey = k;
		Settings s = Settings.get();
		TrapBook.Summary sum = island.isEmpty() ? null : book.summary(island, now);
		String head = region != null ? region : island.isEmpty() ? null : island;
		HuntHud h = HuntHud.build(head, sum, SESSION.total(), s.hudTraps, s.hudSession && options().detailed(), now);
		if (!h.equals(hunt)) {
			hunt = h;
			revision++;
		}
		trapTitle(book);
	}

	/** "TRAP FULL", wenn das Spiel meldet, dass eine Falle voll ist (nur der Übergang; beim Laden des Profils nie). */
	private static void trapTitle(TrapBook book) {
		// die HUNT-Zeile (das Spiel nennt die Zahl): "TRAP FULL" mit "Collect 2 full traps"; beim Laden des Profils nie
		long ha = book.huntAt();
		boolean huntTitle = false;
		if (ha != huntSeen) {
			boolean first = !Objects.equals(GameStore.profile(), fullProfile);
			huntSeen = ha;
			int n = book.huntCount();
			if (!first && ha > 0 && n > 0 && trapTitleOn()) {
				title("TRAP FULL", HuntText.collectStep(n));
				huntTitle = true;
			}
		}
		Set<Long> nowFull = new HashSet<>();
		Trap fresh = null;
		for (Trap t : book.active()) {
			if (!t.full()) continue;
			nowFull.add(t.id);
			if (fresh == null && !fullSeen.contains(t.id)) fresh = t;
		}
		boolean baseline = !Objects.equals(GameStore.profile(), fullProfile);
		fullProfile = GameStore.profile();
		fullSeen = nowFull;
		if (!baseline && !huntTitle && fresh != null && trapTitleOn()) title("TRAP FULL", HuntText.emptyStepAt(fresh));
	}

	/** Zeit der zuletzt gesehenen HUNT-Zeile (Titel nur beim Übergang). */
	private static long huntSeen = -1;

	/** Titel "TRAP FULL": an, aus, oder "auto" = an, außer SkyGlass ist geladen (das zeigt ihn schon). */
	public static boolean trapTitleOn() {
		return switch (Settings.get().trapTitle) {
			case Settings.TRAP_TITLE_ON -> true;
			case Settings.TRAP_TITLE_OFF -> false;
			default -> !net.fabricmc.loader.api.FabricLoader.getInstance().isModLoaded("skyglass");
		};
	}

	/** Plan der angehefteten Ziele im Hintergrund (nur wenn nicht alle Ziele angeheftet sind). */
	private static void pinnedPlan(ShardData d, PlanProfile p) {
		if (pinnedPending != null && pinnedPending.isDone()) {
			try {
				pinnedResult = pinnedPending.getNow(null);
				pinnedStock = pinnedPendingStock;
				pinnedKey = pinnedPendingKey;
			} catch (Exception e) {
				Guard.note(GUARD, e);
				pinnedKey = pinnedPendingKey;
			}
			pinnedPending = null;
		}
		String k = PlanStore.revision() + "|" + p.name + "|" + StockStore.globalRevision() + ":" + StockStore.get().revision() + "|"
				+ PlaystyleStore.get().key();
		if (k.equals(pinnedKey) || pinnedPending != null) return;
		CostTable t = FusionService.table(d, PlaystyleStore.get());
		if (t == null) return;
		PlanProfile pinned = dev.skyattribute.hud.HudBuilder.pinned(p);
		Stock stock = StockStore.get().snapshot();
		pinnedPendingStock = stock;
		pinnedPendingKey = k;
		pinnedPending = CompletableFuture.supplyAsync(() -> Planner.compute(d, t, pinned, stock), EXEC);
	}

	/** Gemessene Raten: beim Profilwechsel laden, bei Änderung speichern und an den Planer geben (gerundet, damit er nicht dauernd neu rechnet). */
	private static void ratesForProfile(long now) {
		String prof = GameStore.profile();
		if (!Objects.equals(prof, ratesProfile)) {
			ratesProfile = prof;
			Map<String, RateMeter.Stat> saved = new LinkedHashMap<>();
			GameStore.state().rates.forEach((k, v) -> saved.put(k, new RateMeter.Stat((int) v[0], v[1])));
			RATES.load(saved);
			savedRatesRevision = RATES.revision();
			PlaystyleStore.measured(rounded(RATES.measured()));
			return;
		}
		if (RATES.revision() != savedRatesRevision) {
			savedRatesRevision = RATES.revision();
			if (prof != null) {
				GameStore.state().rates.clear();
				RATES.totals().forEach((k, v) -> GameStore.state().rates.put(k, new long[] {v.count(), v.activeMillis()}));
				GameStore.changed();
			}
			PlaystyleStore.measured(rounded(RATES.measured()));
		}
	}

	/** Auf zwei gültige Stellen runden (kleine Schwankungen ändern den Plan nicht). */
	static Map<String, Double> rounded(Map<String, Double> m) {
		Map<String, Double> out = new LinkedHashMap<>();
		m.forEach((k, v) -> {
			if (v <= 0) return;
			double mag = Math.pow(10, Math.floor(Math.log10(v)) - 1);
			out.put(k, Math.round(v / mag) * mag);
		});
		return out;
	}

	/** Titel in der Mitte von außen (z. B. "PLAN FUSED", wenn das Menü schon zu ist). */
	public static void showTitle(String t, String sub) {
		title(t, sub);
	}

	private static void title(String t, String sub) {
		if (!Settings.get().hudTitles) return;
		title = t;
		subtitle = sub;
		titleAt = System.currentTimeMillis();
		if (Settings.get().hudSound) {
			try {
				Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.NOTE_BLOCK_CHIME.value(), 1.3f, 0.35f)); // #mc<26.4
				//#mc26.4 Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.NOTE_BLOCK_CHIME, 1.3f, 0.35f));
			} catch (RuntimeException ignored) {
				// Ton ist nur Zugabe
			}
		}
	}

	// ------------------------------------------------------------------ für Zeichnen, Seite und Selbsttest

	private static volatile PlanResult lastResult;
	private static volatile Stock lastStock = Stock.EMPTY;

	/** Plan der angehefteten Ziele und der Bestand, mit dem er gerechnet wurde (für die Führung). */
	public static PlanResult planResult() {
		return lastResult;
	}

	public static Stock planStock() {
		return lastStock == null ? Stock.EMPTY : lastStock;
	}

	public static HudBuilder.View view() {
		return view;
	}

	/** Die Zeilen der Jäger-Werkzeuge für die Karte (Fallen dieser Insel, Sitzung, nächster Schritt). */
	public static HuntHud hunt() {
		return hunt;
	}

	/** Die Jagd dieser Sitzung (Shards, aktive Zeit, pro Stunde, je Insel). */
	public static HuntSession session() {
		return SESSION;
	}

	public static int revision() {
		return revision;
	}

	public static String region() {
		return demo ? demoRegion : REGION.region();
	}

	/** Im Spiel sichtbar? Nur in SkyBlock (oder im Nachbau-Modus des Einzelspielers). */
	public static boolean inSkyBlock() {
		return demo || GameStore.inSkyBlock();
	}

	static long glintSince(String shardId) {
		Long t = GLINT.get(shardId);
		return t == null ? 0 : t;
	}

	static long doneSince(String shardId) {
		Long t = DONE_AT.get(shardId);
		return t == null ? 0 : t;
	}

	public static String title() {
		return title;
	}

	public static String subtitle() {
		return subtitle;
	}

	public static long titleAt() {
		return titleAt;
	}

	public static RateMeter rates() {
		return RATES;
	}

	/** /skyattribute demo region &lt;name&gt; (Einzelspieler): Region festlegen und das HUD wie in SkyBlock zeigen; null = aus. */
	public static void demo(String region) {
		demo = region != null;
		demoRegion = region;
		REGION.force(region);
		key = "";
		huntKey = "";
	}

	/** Selbsttest: alles vergessen (vor und nach der Sandbox). */
	public static void reset() {
		demo(null);
		DONE_AT.clear();
		GLINT.clear();
		LAST_HAVE.clear();
		lastGoalProgress = Map.of();
		ratesProfile = "\u0000";
		RATES.load(Map.of());
		SESSION.reset();
		hunt = HuntHud.EMPTY;
		huntKey = "";
		fullSeen = Set.of();
		fullProfile = null;
		view = HudBuilder.View.EMPTY;
		key = "";
		pinnedKey = "";
		pinnedResult = null;
		title = null;
		revision++;
	}
}
