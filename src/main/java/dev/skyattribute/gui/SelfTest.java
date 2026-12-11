package dev.skyattribute.gui;

import com.mojang.blaze3d.platform.NativeImage;
import dev.skyattribute.SkyAttribute;
import dev.skyattribute.command.SkyAttributeCommands;
import dev.skyattribute.config.Favorites;
import dev.skyattribute.config.ModPaths;
import dev.skyattribute.config.PlanStore;
import dev.skyattribute.config.PlaystyleStore;
import dev.skyattribute.config.Settings;
import dev.skyattribute.config.StockStore;
import dev.skyattribute.data.Effect;
import dev.skyattribute.data.Shard;
import dev.skyattribute.data.ShardData;
import dev.skyattribute.data.ShardDb;
import dev.skyattribute.data.Source;
import dev.skyattribute.dump.WorldDump;
import dev.skyattribute.gui.page.Page;
import dev.skyattribute.mixin.FontAccessor;
import dev.skyattribute.mixin.PlayerTabOverlayAccessor;
import dev.skyattribute.planner.Templates;
import dev.skyattribute.ui.overlay.InputDialog;
import dev.skyattribute.ui.widget.Button;
import dev.skyattribute.ui.widget.IconButton;
import dev.skyattribute.ui.widget.Panel;
import dev.skyattribute.ui.widget.ScrollArea;
import dev.skyattribute.ui.widget.ShardIcon;
import dev.skyattribute.ui.widget.Tabs;
import dev.skyattribute.ui.widget.TextField;
import dev.skyattribute.ui.widget.Widget;
import dev.skyattribute.util.Guard;
import dev.skyattribute.util.MixinMarker;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.SharedConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.util.Util;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.stream.Stream;

/**
 * /skyattribute selftest: fährt eine feste Tour durch das eigene Dashboard, misst die Frame-Zeit, macht Screenshots und
 * schreibt einen Bericht nach config/skyattribute/selftest/&lt;Zeit&gt;/. Arbeitet in einer Sandbox (alle Speicher in einem
 * eigenen Ordner, echte Dateien bleiben unberührt und werden danach per Prüfsumme verglichen). Klickt nur im eigenen
 * Dashboard, fasst nichts im Spiel an. Esc bricht ab.
 */
public final class SelfTest {
	private static final DateTimeFormatter STAMP = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss");
	private static final int MIN_FRAMES = 25;
	private static final long AFTER_WAIT_NANOS = 400_000_000L;
	private boolean waited;
	private long readyAt;
	private static final long MIN_NANOS = 700_000_000L, TIMEOUT_NANOS = 75_000_000_000L, DATA_TIMEOUT = 60_000_000_000L;
	/** Zeichen, die die Oberfläche selbst benutzt (zusätzlich zu allen Zeichen aus den Shard-Daten). */
	private static final String UI_CHARS = "…×→←↑↓✕•·–—°✓★⋯äöüÄÖÜß%#+−";

	private static SelfTest current;

	/** {@code dashboard}: braucht das offene Dashboard; {@code check}: Prüfung nach dem Warten (null = keine; "ok …" / "FAIL …"). */
	private record Station(String name, Consumer<DashboardScreen> action, BooleanSupplier ready, long minNanos, boolean dashboard,
			java.util.function.Supplier<String> check) {}

	private static final class Result {
		final String name;
		int frames;
		double sumInterval, maxInterval, sumBuild, maxBuild;
		String shot = "-", note = "";
		int hudFrames;
		double sumHud, maxHud;
		/** Zeichenzeit der Assistent-Spalte (Phase 16), Teil von build. */
		int aiFrames;
		double sumAi, maxAi;
		int guardBefore;

		Result(String name) {
			this.name = name;
		}
	}

	private enum Phase {WAIT_DATA, ACTION, SETTLE, DONE}

	private final Path dir;
	private final List<Station> stations = new ArrayList<>();
	private final List<Result> results = new ArrayList<>();
	private final Map<String, String> realHashes;
	private final Settings realSettings;
	private final long started = System.nanoTime();
	private final AtomicInteger shotsPending = LAST_SHOTS;
	private Phase phase = Phase.WAIT_DATA;
	private int index = -1;
	private long phaseStart = System.nanoTime(), lastFrame;
	private Result cur;
	private String abort;
	private int guardStart;
	private long dataWaitMillis = -1;
	private int checksOk, checksFailed;

	private SelfTest(Path dir) {
		this.dir = dir;
		this.realHashes = hashRealFiles();
		this.realSettings = Settings.get();
		this.guardStart = Guard.failures().size();
	}

	public static boolean running() {
		return current != null;
	}

	private static final AtomicInteger LAST_SHOTS = new AtomicInteger();

	/** Keine Screenshots mehr im Schreiben (Autotest beendet erst danach). */
	public static boolean idle() {
		return LAST_SHOTS.get() == 0;
	}

	/** Startet den Test (Befehl). Gibt eine Fehlermeldung zurück oder null. */
	public static String start() {
		if (current != null) return "already running";
		// nur im Einzelspieler: der Rundgang ändert Einstellungen und schickt Test-Befehle (/tp, /fill, /summon) – nie an einen Server
		if (Minecraft.getInstance().getCurrentServer() != null || !Minecraft.getInstance().hasSingleplayerServer()) {
			return "only in a single player world";
		}
		if (Guard.disabled(DashboardScreen.GUARD)) return "the dashboard is switched off after an error (see log)";
		try {
			Path dir = ModPaths.ensure(ModPaths.realRoot().resolve("selftest").resolve(LocalDateTime.now().format(STAMP)));
			SelfTest t = new SelfTest(dir);
			t.enterSandbox();
			current = t;
			ShardDb.request();
			SkyAttribute.requestOpen(DashboardPage.HOME);
			return null;
		} catch (Exception e) {
			SkyAttribute.LOG.error("SkyAttribute: self-test could not start", e);
			return "could not start (see log)";
		}
	}

	/** Esc im Dashboard. */
	static void cancel() {
		if (current != null && current.abort == null) current.abort = "cancelled with Esc at station " + (current.index + 1);
	}

	// ------------------------------------------------------------------ Sandbox

	private void enterSandbox() throws IOException {
		Path sandbox = ModPaths.ensure(dir.resolve("sandbox"));
		Settings copy = realSettings.copy();
		ModPaths.override(sandbox);
		resetStores();
		copy.theme = Settings.THEME_GLASS;
		copy.size = Settings.SIZE_NORMAL;
		copy.assistantOpen = true;
		copy.assistantMode = Settings.ASSIST_RULES;
		copy.sidebarExpanded = false;
		Settings.swap(copy);
		AssistantPanel.resetSession();
	}

	private void exitSandbox() {
		ModPaths.override(null);
		resetStores();
		Settings.swap(realSettings);
		AssistantPanel.resetSession();
		// Sandbox-Dateien wieder löschen (nur der Ordner dieses Tests)
		try (Stream<Path> s = Files.walk(dir.resolve("sandbox"))) {
			s.sorted(java.util.Comparator.reverseOrder()).forEach(p -> {
				try {
					Files.deleteIfExists(p);
				} catch (IOException ignored) {
				}
			});
		} catch (IOException ignored) {
		}
	}

	private static void resetStores() {
		dev.skyattribute.read.GameReader.resetSession();
		dev.skyattribute.gui.hud.HudState.reset();
		dev.skyattribute.gui.fusion.FusionHelper.reset();
		PlanStore.reset();
		StockStore.reset();
		PlaystyleStore.reset();
		Favorites.reset();
	}

	/** Prüfsummen der echten Dateien (ohne Dumps, Mitschnitte, Selbsttests). */
	private static Map<String, String> hashRealFiles() {
		Map<String, String> out = new TreeMap<>();
		Path root = ModPaths.realRoot();
		if (!Files.isDirectory(root)) return out;
		try (Stream<Path> s = Files.walk(root)) {
			for (Path p : s.filter(Files::isRegularFile).toList()) {
				String rel = root.relativize(p).toString().replace('\\', '/');
				if (rel.startsWith("dumps/") || rel.startsWith("records/") || rel.startsWith("selftest/")) continue;
				MessageDigest md = MessageDigest.getInstance("SHA-256");
				out.put(rel, HexFormat.of().formatHex(md.digest(Files.readAllBytes(p))).substring(0, 16));
			}
		} catch (Exception e) {
			out.put("(error)", e.toString());
		}
		return out;
	}

	// ------------------------------------------------------------------ Tour

	private void buildTour(ShardData d) {
		// der Rundgang prüft den Expert mode (alle Seiten); den Einfach-Modus prüfen eigene Stationen am Ende
		Settings.get().expertMode = true;
		Settings.get().onboarded = true;
		Settings.changed();
		Shard grove = d.byName("Grove");
		Shard basilisk = d.byName("Basilisk");
		Shard few = null;
		int fewest = Integer.MAX_VALUE;
		for (Shard s : d.all()) {
			int n = d.recipes().producingCount(s.index()) + d.recipes().usesCount(s.index());
			if (n > 0 && n < fewest) {
				fewest = n;
				few = s;
			}
		}
		Shard fewShard = few;
		BooleanSupplier always = () -> true;
		BooleanSupplier plan = () -> !PlanCache.calculating();
		BooleanSupplier assistant = () -> !AssistantPanel.busy();

		add("Home (empty plan)", s -> s.root().open(DashboardPage.HOME, null), plan);
		add("Shards / All (grid)", s -> s.root().open(DashboardPage.SHARDS, null), always);
		add("Shards / All (list)", s -> pressIcon(s, "Dense list"), always);
		add("Shards / search \"fortune\"", s -> first(page(s), TextField.class).value("fortune"), always);
		add("Shards / filters open, one chip", s -> {
			first(page(s), TextField.class).value("");
			page(s).selfTest("filters");
		}, always);
		add("Shards / By stat", s -> first(page(s), Tabs.class).select(1), always);
		add("Shards / By stat: Hunting Fortune", s -> page(s).selfTest("stat:Hunting Fortune"), always);
		add("Shards / Abilities", s -> first(page(s), Tabs.class).select(2), always);
		if (fewShard != null) add("Shard page, few pairs (" + fewShard.name() + ")", s -> s.root().open(DashboardPage.SHARD, fewShard.id()), always);
		if (grove != null) {
			add("Shard page, many pairs (Grove)", s -> s.root().open(DashboardPage.SHARD, grove.id()), always);
			add("Shard page Grove, scrolled down", s -> s.root().scrollPage(100_000f), always);
		}
		if (basilisk != null) {
			add("Fusion / Path 64 Basilisk", s -> {
				s.root().open(DashboardPage.FUSION, basilisk.id());
				page(s).selfTest("amount:64");
			}, always, 1_500_000_000L);
		}
		add("Fusion / Combine", s -> first(page(s), Tabs.class).select(1), always);
		add("Planner / Overview (Max Hunter Fortune)", s -> {
			PlanStore.active().goals.add(Templates.all(d).get(0).make().get());
			PlanStore.changed();
			s.root().open(DashboardPage.PLANNER, null);
		}, plan, 1_500_000_000L);
		String[] ptabs = {"Gather", "Fuse", "Syphon"};
		for (int i = 0; i < ptabs.length; i++) {
			int ti = i + 1;
			add("Planner / " + ptabs[i], s -> first(page(s), Tabs.class).select(ti), plan);
		}
		add("Home (with plan)", s -> s.root().open(DashboardPage.HOME, null), plan);
		add("My Shards", s -> s.root().open(DashboardPage.MY_SHARDS, null), always);
		String[] stabs = {"Appearance", "General", "Playstyle", "Assistant", "About"};
		for (int i = 0; i < stabs.length; i++) {
			int ti = i;
			add("Settings / " + stabs[i], s -> {
				if (s.root().current() != DashboardPage.SETTINGS) s.root().open(DashboardPage.SETTINGS, null);
				first(page(s), Tabs.class).select(ti);
			}, always);
		}
		add("Gallery", s -> s.root().open(DashboardPage.GALLERY, null), always);
		String[] asks = {"max hunter fortune", "how do i get grove", "wo gibt es newt"};
		for (String q : asks) {
			add("Assistant: \"" + q + "\"", s -> {
				if (s.root().current() != DashboardPage.HOME) s.root().open(DashboardPage.HOME, null);
				s.root().ask(q);
			}, assistant, 1_000_000_000L);
		}
		add("Menu: profile", s -> {
			s.root().open(DashboardPage.PLANNER, null);
			first(s.root(), ProfileButton.class).press(s.ctx());
		}, always);
		add("Dialog: Add goal", s -> {
			s.ctx().overlays.closeAll();
			Button b = button(page(s), "Add goal");
			if (b != null) b.press(s.ctx());
			else note("button \"Add goal\" not found");
		}, always);
		add("Dialog: text input", s -> {
			s.ctx().overlays.closeAll();
			s.ctx().overlays.open(new InputDialog("New plan profile", "A profile holds goals, pinned recipes and plan settings.", "Self-test", v -> {}));
		}, always);

		if (Minecraft.getInstance().player != null) readerStations(d);

		// Themes × Größen: die wichtigsten Stationen
		String[] themes = {Settings.THEME_GLASS, Settings.THEME_MIDNIGHT, Settings.THEME_DAYLIGHT};
		String[] sizes = {Settings.SIZE_SMALL, Settings.SIZE_NORMAL, Settings.SIZE_LARGE};
		for (String th : themes) {
			for (String sz : sizes) {
				if (th.equals(Settings.THEME_GLASS) && sz.equals(Settings.SIZE_NORMAL)) continue;
				String tag = " [" + th + ", " + sz + "]";
				add("Home" + tag, s -> {
					s.ctx().overlays.closeAll();
					Settings st = Settings.get();
					st.theme = th;
					st.size = sz;
					Settings.changed();
					s.root().open(DashboardPage.HOME, null);
				}, plan);
				add("Shards grid" + tag, s -> s.root().open(DashboardPage.SHARDS, null), always);
				add("Planner overview" + tag, s -> s.root().open(DashboardPage.PLANNER, null), plan);
			}
		}
	}

	/** Leser in der Testwelt: Profil (Sandbox), Inventar, Chatzeile, die drei nachgebauten Menüs, danach Profile/My Shards. */
	private void readerStations(ShardData d) {
		Minecraft mc = Minecraft.getInstance();
		Shard newt = d.byName("Newt");
		List<Shard> all = d.all();
		BooleanSupplier always = () -> true;
		check("Reader: profile 'Demo' (sandbox), Profile page", s -> {
			dev.skyattribute.config.GameStore.setProfile("Demo");
			s.root().open(DashboardPage.PROFILE, null);
		}, always, true, () -> "Demo".equals(dev.skyattribute.config.GameStore.profile()) && StockStore.get().profile().equals("Demo")
				? "ok profile Demo, stock switched" : "FAIL profile=" + dev.skyattribute.config.GameStore.profile() + " stock=" + StockStore.get().profile());
		check("Reader: 5 Newt as item in the inventory", s -> {
			mc.player.getInventory().setItem(20, dev.skyattribute.read.DemoMenus.shard(newt, 0, null, 5));
			s.root().open(DashboardPage.MY_SHARDS, null);
		}, () -> StockStore.get().inventoryCount(newt.id()) > 0, true,
				() -> StockStore.get().inventoryCount(newt.id()) == 5 ? "ok inventory Newt = 5" : "FAIL inventory Newt = " + StockStore.get().inventoryCount(newt.id()));
		int[] before = new int[1];
		check("Reader: chat line 'You caught a Newt Shard!'", s -> {
			before[0] = StockStore.get().count(newt.id());
			dev.skyattribute.read.GameReader.onGameMessage(Component.literal("You caught a Newt Shard!"));
		}, always, true, () -> StockStore.get().count(newt.id()) == before[0] + 1 ? "ok Newt " + before[0] + " -> " + (before[0] + 1)
				: "FAIL Newt " + before[0] + " -> " + StockStore.get().count(newt.id()));
		check("Demo menu: Hunting Box (rebuild)", s -> {
			dev.skyattribute.read.GameReader.lastMenu = null;
			noteIfError(dev.skyattribute.read.DemoMenus.open("huntingbox"));
		}, () -> dev.skyattribute.read.GameReader.lastMenu != null, false, () -> {
			var r = dev.skyattribute.read.GameReader.lastMenu;
			if (r == null) return "FAIL menu not read";
			Shard first = all.get(0);
			boolean ok = r.kind() == dev.skyattribute.read.MenuReader.Kind.HUNTING_BOX && r.shards().size() == 28 && r.page() == 1 && r.pages() == 3
					&& StockStore.get().count(first.id()) == 1 && StockStore.get().count(all.get(3).id()) == 6;
			return (ok ? "ok " : "FAIL ") + r.kind() + " shards=" + r.shards().size() + " page=" + r.page() + "/" + r.pages() + " total=" + r.shardCount()
					+ " confidence=" + r.confidence() + " unclear=" + r.unclear();
		});
		check("Demo menu: Attribute Menu (rebuild)", s -> {
			dev.skyattribute.read.GameReader.lastMenu = null;
			noteIfError(dev.skyattribute.read.DemoMenus.open("attributemenu"));
		}, () -> dev.skyattribute.read.GameReader.lastMenu != null, false, () -> {
			var r = dev.skyattribute.read.GameReader.lastMenu;
			if (r == null) return "FAIL menu not read";
			Shard first = all.get(1);
			boolean ok = r.kind() == dev.skyattribute.read.MenuReader.Kind.ATTRIBUTE_MENU && r.attributeLevels().size() == 21
					&& StockStore.get().level(first.id()) == 1 && Boolean.FALSE.equals(r.attributeEnabled().get(first.id()))
					&& StockStore.get().level(all.get(6).id()) == 2;
			return (ok ? "ok " : "FAIL ") + r.kind() + " levels=" + r.attributeLevels().size() + " enabled=" + r.attributeEnabled().size();
		});
		check("Demo menu: Slayer (rebuild)", s -> {
			dev.skyattribute.read.GameReader.lastMenu = null;
			noteIfError(dev.skyattribute.read.DemoMenus.open("slayer"));
		}, () -> dev.skyattribute.read.GameReader.lastMenu != null, false, () -> {
			var r = dev.skyattribute.read.GameReader.lastMenu;
			var sl = dev.skyattribute.config.GameStore.state().slayer;
			boolean ok = r != null && sl.size() == 6 && Integer.valueOf(7).equals(sl.get("zombie"));
			return (ok ? "ok " : "FAIL ") + "slayer=" + sl;
		});
		check("Profile page after reading", s -> mc.gui.setScreen(new DashboardScreen(DashboardPage.PROFILE)),
				() -> mc.gui.screen() instanceof DashboardScreen, false, () -> mc.gui.screen() instanceof DashboardScreen ? "ok dashboard reopened" : "FAIL no dashboard");
		add("My Shards after reading", s -> s.root().open(DashboardPage.MY_SHARDS, null), always);
		for (String q : new String[] {"ich will slayer machen", "slayer zombie", "wie viele newt habe ich", "minign"}) {
			add("Assistant: \"" + q + "\"", s -> {
				if (s.root().current() != DashboardPage.PROFILE) s.root().open(DashboardPage.PROFILE, null);
				s.root().ask(q);
			}, () -> !AssistantPanel.busy(), 1_000_000_000L);
		}
		modelStations();
		languageAndProviderStations();
		hudStations();
		storageStation();
		fusionStations();
		guideStations();
		huntStations();
		simpleStations();
		scaleStations();
	}

	/** Endphase: GUI-Skalierung 2 und 4 (3 ist der ganze Rundgang) und die Größen Small/Large, je Home, Planner, HUD. */
	private void scaleStations() {
		Minecraft mc = Minecraft.getInstance();
		int before = mc.options.guiScale().get();
		int[] window = {mc.getWindow().getWidth(), mc.getWindow().getHeight()};
		long[] since = {0};
		int[] scales = {2, 4};
		for (int sc : scales) {
			for (DashboardPage p : new DashboardPage[] {DashboardPage.HOME, DashboardPage.PLANNER, DashboardPage.SETTINGS}) {
				check("Scale " + sc + ": " + p.label, s -> {
					since[0] = System.nanoTime();
					if (sc == 4) biggerForScale4(mc);
					mc.options.guiScale().set(sc);
					mc.resizeGui();
					mc.gui.setScreen(new DashboardScreen(p));
				}, () -> mc.gui.screen() instanceof DashboardScreen && (Math.round(mc.getWindow().getGuiScale()) == sc
						|| System.nanoTime() - since[0] > 4_000_000_000L), false, () -> {
					int got = Math.round(mc.getWindow().getGuiScale());
					if (!Guard.failures().isEmpty()) return "FAIL guard: " + Guard.failures();
					return (got == sc ? "ok" : "FAIL") + " gui scale " + got + " (window " + mc.getWindow().getWidth() + "x" + mc.getWindow().getHeight() + ")";
				});
			}
		}
		for (String size : new String[] {Settings.SIZE_SMALL, Settings.SIZE_LARGE}) {
			check("Size " + size + ": Home", s -> {
				mc.getWindow().setWindowed(window[0], window[1]);
				mc.options.guiScale().set(before);
				mc.resizeGui();
				Settings.get().size = size;
				Settings.changed();
				mc.gui.setScreen(new DashboardScreen(DashboardPage.HOME));
			}, () -> mc.gui.screen() instanceof DashboardScreen, false, () -> Guard.failures().isEmpty() ? "ok" : "FAIL guard");
		}
		check("Size normal again", s -> {
			Settings.get().size = Settings.SIZE_NORMAL;
			Settings.changed();
			mc.gui.setScreen(new DashboardScreen(DashboardPage.HOME));
		}, () -> mc.gui.screen() instanceof DashboardScreen, false, () -> "ok");
	}

	/**
	 * Führung (Phase 12) in der Testwelt: ein Schwein mit Namensschild "Glacite Walker" hinter einer Wand mit Lücke (friedlich:
	 * feindliche Mobs verschwinden), Region per Nachbau "Dwarven Mines", Ziel 640 Glacite Walker. Weg zu Fuß und per Teleport,
	 * Markierung, "genug" beendet sie. Gemessen: Wegsuche je Tick, Zeit bis zum Weg, Zeichenzeit.
	 */
	private void guideStations() {
		Minecraft mc = Minecraft.getInstance();
		ShardData d = ShardDb.get();
		String glacite = d.byName("Glacite Walker").id();
		BooleanSupplier settled = () -> !PlanCache.calculating() && dev.skyattribute.gui.hud.HudState.revision() > 0;
		java.util.function.Consumer<String> cmd = c -> {
			// Test-Befehle nur in der eigenen Einzelspieler-Welt
			if (mc.player != null && mc.hasSingleplayerServer() && mc.getCurrentServer() == null) mc.player.connection.sendCommand(c);
		};
		check("Guide: setup (tagged Glacite Walker behind a wall)", s -> {
			mc.gui.setScreen(null);
			PlanStore.active().goals.clear();
			var g = dev.skyattribute.planner.Goal.amount(glacite, 640);
			g.onHud = true;
			PlanStore.active().goals.add(g);
			PlanStore.changed();
			StockStore.get().setCount(glacite, 0, "Self-test");
			dev.skyattribute.gui.hud.HudState.demo("Dwarven Mines");
			dev.skyattribute.gui.guide.GuideRuntime.reset();
			Settings st = Settings.get();
			st.guideMode = Settings.GUIDE_WALK;
			st.guideMarks = true;
			st.guideLine = true;
			Settings.changed();
			// auf den Boden (im Kreativ-Modus kann man schweben; dann hingen Wand, Mob und Schild in der Luft)
			if (mc.player != null) {
				mc.player.getAbilities().flying = false;
				int gx = mc.player.getBlockX(), gz = mc.player.getBlockZ();
				int gy = mc.level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING, gx, gz);
				cmd.accept("tp @s " + gx + " " + gy + " " + gz + " -90 15");
			}
			cmd.accept("fill ~6 ~ ~-6 ~6 ~2 ~3 minecraft:glass"); // durchsichtig: der Mob ist sichtbar, der Weg muss um die Wand herum
			cmd.accept("summon minecraft:pig ~14 ~ ~ {NoAI:1b,Silent:1b,Invulnerable:1b,NoGravity:1b}");
			cmd.accept("summon minecraft:armor_stand ~14 ~1.1 ~ {CustomName:\"Glacite Walker 100/100❤\",CustomNameVisible:1b,Invisible:1b,Marker:1b,NoGravity:1b}");
		}, () -> settled.getAsBoolean() && dev.skyattribute.gui.hud.HudState.planResult() != null, false,
				() -> "ok region Dwarven Mines, goal 640 Glacite Walker");
		check("Guide: marked mob and walking way", s -> dev.skyattribute.gui.guide.GuideRuntime.showTheWay(glacite),
				() -> dev.skyattribute.gui.guide.GuideRuntime.choice().kind() == dev.skyattribute.guide.Chooser.Kind.MOB
						&& dev.skyattribute.gui.guide.GuideRuntime.path().size() >= 2, false, () -> guideCheck("walk"));
		check("Guide: teleport way", s -> {
			Settings.get().guideMode = Settings.GUIDE_TELEPORT;
			Settings.changed();
			dev.skyattribute.gui.guide.GuideRuntime.showTheWay(glacite);
		}, () -> dev.skyattribute.gui.guide.GuideRuntime.path().size() >= 2, false, () -> guideCheck("teleport"));
		check("Guide: enough shards → marking stops", s -> StockStore.get().setCount(glacite, 640, "Self-test"),
				() -> settled.getAsBoolean() && dev.skyattribute.gui.guide.GuideRuntime.marked().isEmpty(), false, () -> {
					var c = dev.skyattribute.gui.guide.GuideRuntime.choice();
					boolean ok = dev.skyattribute.gui.guide.GuideRuntime.marked().isEmpty() && c.kind() != dev.skyattribute.guide.Chooser.Kind.MOB;
					String out = (ok ? "ok no marking, guide says \"" : "FAIL still marked, \"") + dev.skyattribute.gui.guide.GuideRuntime.hudLine(mc) + "\"";
					// aufräumen
					dev.skyattribute.gui.guide.GuideRuntime.reset();
					Settings.get().guideMode = Settings.GUIDE_WALK;
					Settings.changed();
					cmd.accept("kill @e[type=minecraft:pig]");
					cmd.accept("kill @e[type=minecraft:armor_stand]");
					cmd.accept("fill ~6 ~ ~-6 ~6 ~2 ~3 minecraft:air");
					return out;
				});
	}

	private static String guideCheck(String mode) {
		int marked = dev.skyattribute.gui.guide.GuideRuntime.marked().size();
		int pts = dev.skyattribute.gui.guide.GuideRuntime.path().size();
		String m = String.format(java.util.Locale.ROOT, "%s: %d marked, path %d points%s, search max %.2f ms/tick, found after %d ms, draw max %.3f ms, scan max %.3f ms",
				mode, marked, pts, dev.skyattribute.gui.guide.GuideRuntime.partial() ? " (partial)" : "",
				dev.skyattribute.gui.guide.GuideRuntime.searchNanosMax() / 1e6, dev.skyattribute.gui.guide.GuideRuntime.pathFoundMillis(),
				dev.skyattribute.gui.guide.GuideRender.maxNanos() / 1e6, dev.skyattribute.gui.guide.GuideRuntime.scanNanosMax() / 1e6);
		return (marked >= 1 && pts >= 2 ? "ok " : "FAIL ") + m;
	}

	// ------------------------------------------------------------------ Jäger-Werkzeuge (Phase 14)

	private String drawText() {
		if (cur == null || cur.hudFrames == 0) return "no HUD frames";
		return String.format(java.util.Locale.ROOT, "HUD draw mean %.3f ms, max %.3f ms over %d frames", cur.sumHud / cur.hudFrames, cur.maxHud, cur.hudFrames);
	}

	/** Mittlere HUD-Zeichenzeit unter 0,2 ms (die Spitze am Anfang einer Station ist Aufwärmen). */
	private boolean drawOk() {
		return cur != null && cur.hudFrames > 0 && cur.sumHud / cur.hudFrames < 0.2;
	}

	/** Zeichnet jede Seite auch in Theme {@code th} mit: Fallen im HUD, Blöcke auf Profile. */
	private static void setTheme(String th, boolean detailed) {
		Settings st = Settings.get();
		st.theme = th;
		st.hudDetailed = detailed;
		Settings.changed();
	}

	private List<String> cardTitles(DashboardScreen s) {
		List<Widget> all = new ArrayList<>();
		children(page(s), all);
		List<String> out = new ArrayList<>();
		for (Widget w : all) if (w instanceof dev.skyattribute.ui.widget.Card c && c.title() != null) out.add(c.title());
		return out;
	}

	/**
	 * Fallen, Milestones, Shards pro Stunde: Nachbau von Toolkit und David's Cloak im echten Format, die echten Chatzeilen (Platzieren, HUNT,
	 * Box-Zeile; die Aufheben-Zeile aus dem Wiki), der Tab-Block im echten Wortlaut ("Trap 1: Empty"), HUD-Zeile und Titel, Sitzung mit Reset,
	 * Blöcke auf Profile in allen drei Themes, Führung zur vollen Falle, Einsammeln.
	 */
	private void huntStations() {
		Minecraft mc = Minecraft.getInstance();
		BooleanSupplier always = () -> true;
		java.util.function.Supplier<dev.skyattribute.hunt.TrapBook> book = () -> dev.skyattribute.config.GameStore.state().traps;
		check("Hunt: demo traps (real lines: place, tab, HUNT, box, pickup; Toolkit)", s -> {
			mc.gui.setScreen(null);
			Settings st = Settings.get();
			st.expertMode = true;
			st.trapTitle = Settings.TRAP_TITLE_ON;
			st.hudTraps = true;
			st.hudSession = true;
			st.guideTraps = true;
			Settings.changed();
			noteIfError(dev.skyattribute.read.DemoMenus.open("traps"));
		}, () -> book.get().toolkitAt() > 0, false, () -> {
			var b = book.get();
			var a = b.active();
			int fromTraps = dev.skyattribute.gui.hud.HudState.session().trapCount();
			// drei gestellt, HUNT "2 caught something", eine eingesammelt: zwei liegen (#2, #3), eine davon voll (nur die Zahl)
			boolean ok = b.states().equals(Map.of(2, dev.skyattribute.hunt.Trap.State.PLACED, 3, dev.skyattribute.hunt.Trap.State.PLACED)) && b.max() == 5
					&& b.huntCount() == 1 && a.size() == 2 && a.get(0).hasPos && a.get(0).numberKnown && "Galatea".equals(a.get(0).island) && fromTraps >= 1
					&& !dev.skyattribute.read.HuntApplier.boxWaiting();
			return (ok ? "ok " : "FAIL ") + b + ", from traps " + fromTraps;
		});
		check("Hunt: demo cloak (David's Cloak, seven milestones)", s -> {
			mc.gui.setScreen(null);
			noteIfError(dev.skyattribute.read.DemoMenus.open("cloak"));
		}, () -> dev.skyattribute.config.GameStore.state().milestones.readAt() > 0, false, () -> {
			var m = dev.skyattribute.config.GameStore.state().milestones;
			var stacks = m.row("Attribute Stacks");
			boolean ok = m.rows().size() == 7 && stacks != null && stacks.next() == 27 && stacks.current() == 2666 && stacks.target() == 3000
					&& m.row("Attribute Menu").max() && m.row("Salt Hunts").current() == 456;
			return (ok ? "ok " : "FAIL ") + m.rows().size() + " milestones, Attribute Stacks " + (stacks == null ? "-" : dev.skyattribute.hunt.Milestones.progressText(stacks));
		});
		check("Hunt: HUD line \"Traps 2/5 · 1 full\" (detailed, Glass)", s -> {
			mc.gui.setScreen(null);
			dev.skyattribute.gui.hud.HudState.demo("Galatea");
			setTheme(Settings.THEME_GLASS, true);
		}, () -> !dev.skyattribute.gui.hud.HudState.hunt().traps().isEmpty(), false, () -> {
			var h = dev.skyattribute.gui.hud.HudState.hunt();
			boolean ok = "Traps 2/5 · 1 full".equals(h.traps()) && h.trapsFull() && "Collect 1 full trap".equals(h.step()) && drawOk();
			return (ok ? "ok \"" : "FAIL \"") + h.traps() + "\", step \"" + h.step() + "\", " + drawText();
		});
		check("Hunt: HUNT line \"2 caught something\" → title TRAP FULL", s -> dev.skyattribute.read.GameReader.onGameMessage(
				Component.literal("§6HUNT §e- §a2 §eof your §6Hunting Traps §ecaught something!")),
				() -> "TRAP FULL".equals(dev.skyattribute.gui.hud.HudState.title()), false, () -> {
			boolean ok = "TRAP FULL".equals(dev.skyattribute.gui.hud.HudState.title()) && System.currentTimeMillis() - dev.skyattribute.gui.hud.HudState.titleAt() < 2600
					&& "Collect 2 full traps".equals(dev.skyattribute.gui.hud.HudState.subtitle())
					&& "Traps 2/5 · 2 full".equals(dev.skyattribute.gui.hud.HudState.hunt().traps())
					&& book.get().states().values().stream().allMatch(st -> st == dev.skyattribute.hunt.Trap.State.FULL);
			return (ok ? "ok " : "FAIL ") + "title \"" + dev.skyattribute.gui.hud.HudState.title() + "\" / \"" + dev.skyattribute.gui.hud.HudState.subtitle() + "\", line \""
					+ dev.skyattribute.gui.hud.HudState.hunt().traps() + "\", " + drawText();
		});
		check("Hunt: shards per hour (session line, real capture line)", s -> {
			var se = dev.skyattribute.gui.hud.HudState.session();
			se.reset();
			long t0 = System.currentTimeMillis() - 11 * 60_000L; // elf Fänge im Minutentakt, der letzte vor einer Minute; der zwölfte kommt jetzt über den Chat
			for (int i = 0; i <= 10; i++) se.caught("Galatea", 1, t0 + i * 60_000L);
			dev.skyattribute.read.GameReader.onGameMessage(Component.literal("CAPTURE! You caught a Birries and gained a Birries Shard!"));
		}, () -> dev.skyattribute.gui.hud.HudState.hunt().session().startsWith("Session 12"), false, () -> {
			var p = dev.skyattribute.gui.hud.HudState.session().total();
			String line = dev.skyattribute.gui.hud.HudState.hunt().session();
			boolean ok = "Session 12 shards · 11 min · 60/h".equals(line) && p.count() == 12 && p.measured() && drawOk();
			return (ok ? "ok \"" : "FAIL \"") + line + "\", " + drawText();
		});
		check("Hunt: Profile page (Traps, Milestones, Shards per hour)", s -> mc.gui.setScreen(new DashboardScreen(DashboardPage.PROFILE)),
				() -> mc.gui.screen() instanceof DashboardScreen, false, () -> {
					List<String> titles = mc.gui.screen() instanceof DashboardScreen d ? cardTitles(d) : List.of();
					boolean ok = titles.containsAll(List.of("Traps", "Milestones", "Shards per hour")) && Guard.failures().size() == guardStart;
					return (ok ? "ok " : "FAIL ") + titles;
				});
		check("Hunt: Reset button starts a new session", s -> {
			Button b = button(page(s), "Reset");
			if (b != null) b.press(s.ctx());
			else note("button \"Reset\" not found");
		}, always, true, () -> dev.skyattribute.gui.hud.HudState.session().empty() ? "ok session reset, line \"" + dev.skyattribute.gui.hud.HudState.hunt().session() + "\""
				: "FAIL session not reset");
		for (String th : new String[] {Settings.THEME_MIDNIGHT, Settings.THEME_DAYLIGHT}) {
			check("Hunt: Profile page blocks (" + th + ")", s -> {
				// zwei Fänge, damit der Block "Shards per hour" etwas zeigt
				long now = System.currentTimeMillis();
				dev.skyattribute.gui.hud.HudState.session().caught("Galatea", 2, now - 60_000L);
				dev.skyattribute.gui.hud.HudState.session().caught("Galatea", 1, now);
				setTheme(th, true);
				mc.gui.setScreen(new DashboardScreen(DashboardPage.PROFILE));
			}, () -> mc.gui.screen() instanceof DashboardScreen, false, () -> {
				List<String> titles = mc.gui.screen() instanceof DashboardScreen d ? cardTitles(d) : List.of();
				boolean ok = titles.containsAll(List.of("Traps", "Milestones", "Shards per hour"));
				return (ok ? "ok " : "FAIL ") + titles.size() + " cards";
			});
			check("Hunt: HUD card with the trap line (" + th + ", detailed)", s -> {
				mc.gui.setScreen(null);
				dev.skyattribute.gui.hud.HudState.demo("Galatea");
			}, () -> !dev.skyattribute.gui.hud.HudState.hunt().traps().isEmpty(), false, () -> {
				String line = dev.skyattribute.gui.hud.HudState.hunt().traps();
				return (line.startsWith("Traps 2/5") && drawOk() ? "ok \"" : "FAIL \"") + line + "\", " + drawText();
			});
		}
		check("Hunt: HUD edit mode shows the sample lines", s -> {
			setTheme(Settings.THEME_GLASS, true);
			mc.gui.setScreen(new dev.skyattribute.gui.hud.HudEditScreen(null));
		}, () -> mc.gui.screen() instanceof dev.skyattribute.gui.hud.HudEditScreen, false, () -> Guard.failures().size() == guardStart ? "ok edit screen with trap and session lines"
				: "FAIL guard: " + Guard.failures());
		check("Hunt: HUD page (preview with the new lines, settings)", s -> mc.gui.setScreen(new DashboardScreen(DashboardPage.HUD)),
				() -> mc.gui.screen() instanceof DashboardScreen, false, () -> Guard.failures().size() == guardStart ? "ok" : "FAIL guard: " + Guard.failures());
		check("Hunt: guide leads to the full trap", s -> {
			mc.gui.setScreen(null);
			dev.skyattribute.gui.hud.HudState.demo("Galatea");
			if (mc.player != null) {
				int i = 0;
				for (var t : book.get().active()) {
					dev.skyattribute.read.HuntApplier.position(t.id, mc.player.getBlockX() + 12 + 8 * i, mc.player.getBlockY(), mc.player.getBlockZ());
					i++;
				}
			}
			dev.skyattribute.gui.guide.GuideRuntime.reset();
			dev.skyattribute.gui.guide.GuideRuntime.toggle();
		}, () -> dev.skyattribute.gui.guide.GuideRuntime.choice().kind() == dev.skyattribute.guide.Chooser.Kind.TRAP
				&& dev.skyattribute.gui.guide.GuideRuntime.path().size() >= 2, false, () -> {
					String line = dev.skyattribute.gui.guide.GuideRuntime.hudLine(mc);
					boolean ok = line.contains("Trap #2") && line.endsWith(" m") && dev.skyattribute.gui.guide.GuideRuntime.path().size() >= 2;
					String out = (ok ? "ok \"" : "FAIL \"") + line + "\", path " + dev.skyattribute.gui.guide.GuideRuntime.path().size() + " points, draw max "
							+ String.format(java.util.Locale.ROOT, "%.3f ms", dev.skyattribute.gui.guide.GuideRender.maxNanos() / 1e6);
					dev.skyattribute.gui.guide.GuideRuntime.reset();
					return out;
				});
		check("Hunt: guide switch off → shards first again", s -> {
			Settings.get().guideTraps = false;
			Settings.changed();
			dev.skyattribute.gui.guide.GuideRuntime.reset();
			dev.skyattribute.gui.guide.GuideRuntime.toggle();
		}, always, false, () -> {
			boolean ok = dev.skyattribute.gui.guide.GuideRuntime.choice().kind() != dev.skyattribute.guide.Chooser.Kind.TRAP;
			Settings.get().guideTraps = true;
			Settings.changed();
			dev.skyattribute.gui.guide.GuideRuntime.reset();
			return ok ? "ok no trap target with the switch off" : "FAIL still led to the trap";
		});
		int[] fromTraps = {0};
		check("Hunt: collect a full trap (real box line, pickup line)", s -> {
			fromTraps[0] = dev.skyattribute.gui.hud.HudState.session().trapCount();
			dev.skyattribute.read.GameReader.onGameMessage(Component.literal("§7You sent §a2 §9Piranha Shards §7to your §aHunting Box§7."));
			dev.skyattribute.read.GameReader.onGameMessage(Component.literal("§aYou also picked up the trap and it got sent to your Hunting Toolkit!"));
		}, () -> !dev.skyattribute.gui.hud.HudState.hunt().traps().startsWith("Traps 2/5"), false, () -> {
			var b = book.get();
			String line = dev.skyattribute.gui.hud.HudState.hunt().traps();
			int got = dev.skyattribute.gui.hud.HudState.session().trapCount() - fromTraps[0];
			boolean ok = "Traps 1/5 · 1 full".equals(line) && b.active().size() == 1 && b.huntCount() == 1 && got == 2;
			return (ok ? "ok \"" : "FAIL \"") + line + "\", " + b + ", from traps +" + got;
		});
	}

	/** Einfach-Modus (Phase 12): erster Start, Home mit der nächsten Handlung in jedem Theme, HUD, kurze Einstellungen. */
	private void simpleStations() {
		Minecraft mc = Minecraft.getInstance();
		java.util.function.BiConsumer<Boolean, String> mode = (onboarded, theme) -> {
			Settings st = Settings.get();
			st.expertMode = false;
			st.onboarded = onboarded;
			st.theme = theme;
			Settings.changed();
		};
		check("Simple: first start (step 1 of 3)", s -> {
			mode.accept(false, Settings.THEME_GLASS);
			mc.gui.setScreen(new DashboardScreen(DashboardPage.HOME));
		}, () -> mc.gui.screen() instanceof DashboardScreen, false, () -> !Settings.get().onboarded ? "ok first start shown" : "FAIL");
		String[] themes = {Settings.THEME_GLASS, Settings.THEME_MIDNIGHT, Settings.THEME_DAYLIGHT};
		for (String th : themes) {
			check("Simple: Home (" + th + ")", s -> {
				// wieder etwas zu tun: 640 Glacite Walker fehlen
				StockStore.get().setCount(ShardDb.get().byName("Glacite Walker").id(), 0, "Self-test");
				mode.accept(true, th);
				mc.gui.setScreen(new DashboardScreen(DashboardPage.HOME));
			}, () -> mc.gui.screen() instanceof DashboardScreen && !PlanCache.calculating() && PlanCache.result() != null, false, () -> {
				var a = dev.skyattribute.gui.page.HomePage.nextAction(PlanCache.result());
				return a.sentence().isEmpty() ? "FAIL no next action" : "ok \"" + a.sentence() + "\"";
			});
		}
		check("Simple: HUD (next action, at most three rows)", s -> {
			mc.gui.setScreen(null);
			dev.skyattribute.gui.hud.HudState.demo("Dwarven Mines");
		}, () -> !PlanCache.calculating() && dev.skyattribute.gui.hud.HudState.revision() > 0, false,
				() -> dev.skyattribute.gui.hud.HudState.options().maxRows() <= 3 && !dev.skyattribute.gui.hud.HudState.view().empty()
						? "ok " + dev.skyattribute.gui.hud.HudState.view().rows().size() + " rows" : "FAIL rows " + dev.skyattribute.gui.hud.HudState.view().rows().size());
		check("Simple: a full trap is the next step (Home, HUD top line)", s -> {
			mode.accept(true, Settings.THEME_GLASS);
			dev.skyattribute.gui.hud.HudState.demo("Galatea");
			mc.gui.setScreen(new DashboardScreen(DashboardPage.HOME));
		}, () -> mc.gui.screen() instanceof DashboardScreen && !PlanCache.calculating() && PlanCache.result() != null
				&& !dev.skyattribute.gui.hud.HudState.hunt().step().isEmpty(), false, () -> {
					String home = dev.skyattribute.gui.page.HomePage.trapStep(), hud = dev.skyattribute.gui.hud.HudState.hunt().step();
					boolean ok = home.startsWith("Empty trap #") && hud.startsWith("Empty trap #");
					return (ok ? "ok Home \"" : "FAIL Home \"") + home + "\", HUD top line \"" + hud + "\"";
				});
		check("Simple: HUD with the trap line (no session line)", s -> mc.gui.setScreen(null),
				() -> !dev.skyattribute.gui.hud.HudState.hunt().traps().isEmpty(), false, () -> {
					var h = dev.skyattribute.gui.hud.HudState.hunt();
					boolean ok = h.traps().startsWith("Traps 1/5") && h.session().isEmpty() && !dev.skyattribute.gui.hud.HudState.options().detailed() && drawOk();
					return (ok ? "ok \"" : "FAIL \"") + h.traps() + "\", session line \"" + h.session() + "\", " + drawText();
				});
		check("Simple: Settings (one page, at most ten switches)", s -> mc.gui.setScreen(new DashboardScreen(DashboardPage.SETTINGS)),
				() -> mc.gui.screen() instanceof DashboardScreen, false, () -> {
					// zurück in den Expert mode für alles Weitere
					Settings st = Settings.get();
					st.expertMode = true;
					st.onboarded = true;
					st.theme = Settings.THEME_GLASS;
					Settings.changed();
					return "ok simple settings shown";
				});
	}

	/**
	 * Lokales Sprachmodell (Phase 9): Antworten mit Modell auf der Grafikkarte, mit "nur CPU" und dieselbe Frage mit den Regeln.
	 * Die Frame-Zeit der Station ist die Frame-Zeit während der Antwort. Fehlt Ollama, antworten die Regeln (Abzeichen "Local").
	 */
	private void modelStations() {
		record Q(String label, String text, boolean model, boolean cpu) {}
		List<Q> qs = List.of(new Q("Model (GPU)", "ich will slayer machen", true, false),
				new Q("Model (GPU)", "ich hab 40 newts und will hunter fortune maxen", true, false),
				new Q("Model (GPU)", "best stuff for zombie slayer pls", true, false),
				new Q("Model (CPU only, cold)", "best stuff for zombie slayer pls", true, true),
				new Q("Model (CPU only, warm)", "ich will slayer machen", true, true),
				new Q("Rules (baseline)", "best stuff for zombie slayer pls", false, false));
		for (Q q : qs) {
			check(q.label() + ": \"" + q.text() + "\"", s -> {
				Settings st = Settings.get();
				st.assistantMode = q.model() ? Settings.ASSIST_MODEL : Settings.ASSIST_RULES;
				st.modelCpuOnly = q.cpu();
				st.modelKeepAlive = 30;
				Settings.changed();
				if (s.root().current() != DashboardPage.HOME) s.root().open(DashboardPage.HOME, null);
				s.root().ask(q.text());
			}, () -> !AssistantPanel.busy() && !AssistantPanel.lastAnswer().isEmpty(), true, () -> "ok answer: " + AssistantPanel.lastAnswer());
		}
		add("Settings / Assistant (after the answers)", s -> {
			Settings st = Settings.get();
			st.modelCpuOnly = false;
			Settings.changed();
			s.root().open(DashboardPage.SETTINGS, "assistant");
		}, () -> !ModelRuntime.checking(), 1_500_000_000L);
	}

	private void add(String name, Consumer<DashboardScreen> a, BooleanSupplier ready) {
		add(name, a, ready, MIN_NANOS);
	}

	private void add(String name, Consumer<DashboardScreen> a, BooleanSupplier ready, long min) {
		stations.add(new Station(name, a, ready, min, true, null));
	}

	/** Station mit Prüfung; {@code dashboard=false}: läuft auch in einem anderen Bildschirm (Nachbau-Menü). */
	/**
	 * HUD in der Testwelt (Dashboard zu, Nachbau-Region per demo): leer, fünf Zeilen kompakt, ausführlich, Zuwachs über eine
	 * Chatzeile, fertige Zeile, "REGION DONE", Bearbeiten-Modus, jedes Theme, die Seite "HUD". Die Zeichenzeit steht in der
	 * Spalte "hud".
	 */
	private void hudStations() {
		Minecraft mc = Minecraft.getInstance();
		ShardData d = ShardDb.get();
		// fünf Shards, die man auf Galatea sammelt (aus den Daten), als eigene Mengen-Ziele: sicher fünf Zeilen
		List<String> galatea = new ArrayList<>();
		for (Shard sh : d.all()) {
			if (galatea.size() >= 5) break;
			if (sh.sources().stream().anyMatch(src -> "Galatea".equals(src.island()) && src.kind() != dev.skyattribute.data.Source.Kind.FUSION)) {
				galatea.add(sh.id());
			}
		}
		BooleanSupplier settled = () -> !PlanCache.calculating() && dev.skyattribute.gui.hud.HudState.revision() > 0;
		java.util.function.Function<Boolean, Consumer<DashboardScreen>> pinAll = on -> s -> {
			mc.gui.setScreen(null);
			for (var g : PlanStore.active().goals) g.onHud = on;
			PlanStore.changed();
			dev.skyattribute.gui.hud.HudState.demo("Galatea");
		};
		check("HUD: nothing pinned (empty)", pinAll.apply(false), settled, false,
				() -> dev.skyattribute.gui.hud.HudState.view().rows().isEmpty() ? "ok nothing to show" : "FAIL rows shown without pinned goals");
		check("HUD: Galatea, five rows (compact)", s -> {
			pinAll.apply(true).accept(s);
			// eigener, sauberer Zielsatz: nur die fünf Mengen-Ziele (andere Ziele brauchen dieselben Shards in Fusionen)
			PlanStore.active().goals.clear();
			for (String id : galatea) PlanStore.active().goals.add(dev.skyattribute.planner.Goal.amount(id, StockStore.get().count(id) + 40));
			PlanStore.changed();
			Settings st = Settings.get();
			st.hudDetailed = false;
			st.hudRows = 5;
			st.effects = Settings.FX_FULL;
			Settings.changed();
		}, () -> settled.getAsBoolean() && dev.skyattribute.gui.hud.HudState.view().rows().size() >= 5, false,
				() -> hudCheck(r -> r.size() >= 5, "rows"));
		check("HUD: detailed", s -> {
			Settings.get().hudDetailed = true;
			Settings.changed();
		}, settled, false, () -> hudCheck(r -> !r.isEmpty(), "rows"));
		String[] first = new String[1];
		int[] before = new int[1];
		stations.add(new Station("HUD: increase (chat line, bar glides)", s -> {
			var rows = dev.skyattribute.gui.hud.HudState.view().rows();
			if (rows.isEmpty()) return;
			first[0] = rows.get(0).name();
			before[0] = rows.get(0).have();
			dev.skyattribute.read.GameReader.onGameMessage(Component.literal("You caught a " + first[0] + " Shard!"));
		}, settled, 350_000_000L, false, () -> {
			var row = dev.skyattribute.gui.hud.HudState.view().rows().stream().filter(r -> r.name().equals(first[0])).findFirst().orElse(null);
			return row != null && row.have() == before[0] + 1 ? "ok " + first[0] + " " + before[0] + " -> " + row.have() : "FAIL " + (row == null ? "row gone" : row.have());
		}));
		check("HUD: finished row", s -> {
			var rows = dev.skyattribute.gui.hud.HudState.view().rows();
			if (rows.isEmpty()) return;
			var r = rows.get(0);
			first[0] = r.shardId();
			StockStore.get().setCount(r.shardId(), r.need(), "Self-test");
		}, settled, false, () -> dev.skyattribute.gui.hud.HudState.view().rows().stream().anyMatch(r -> r.shardId().equals(first[0]) && r.done())
				? "ok row done with check mark" : "FAIL no done row");
		check("HUD: region done (title)", s -> {
			for (var r : dev.skyattribute.gui.hud.HudState.view().rows()) StockStore.get().setCount(r.shardId(), r.need(), "Self-test");
		}, settled, false, () -> "REGION DONE".equals(dev.skyattribute.gui.hud.HudState.view().regionDone() ? "REGION DONE" : "")
				? "ok region done" + (dev.skyattribute.gui.hud.HudState.view().next() != null ? ", next: " + dev.skyattribute.gui.hud.HudState.view().next() : "")
				: "FAIL region not done");
		check("HUD: edit mode", s -> mc.gui.setScreen(new dev.skyattribute.gui.hud.HudEditScreen(null)),
				() -> mc.gui.screen() instanceof dev.skyattribute.gui.hud.HudEditScreen, false, () -> "ok edit screen open");
		String[] themes = {Settings.THEME_GLASS, Settings.THEME_MIDNIGHT, Settings.THEME_DAYLIGHT};
		for (String th : themes) {
			check("HUD: theme " + th + " (detailed, partly done)", s -> {
				mc.gui.setScreen(null);
				Settings st = Settings.get();
				st.theme = th;
				st.hudDetailed = true;
				Settings.changed();
				// wieder etwas zu tun: die Galatea-Shards wieder zur Hälfte
				for (String id : galatea) StockStore.get().setCount(id, Math.max(0, StockStore.get().count(id) / 2), "Self-test");
			}, () -> settled.getAsBoolean() && !dev.skyattribute.gui.hud.HudState.view().rows().isEmpty(), false, () -> hudCheck(r -> r.size() >= 3, "rows"));
		}
		check("Dashboard: HUD page", s -> {
			Settings st = Settings.get();
			st.theme = Settings.THEME_GLASS;
			st.hudDetailed = false;
			st.effects = Settings.FX_MINIMAL;
			Settings.changed();
			mc.gui.setScreen(new DashboardScreen(DashboardPage.HUD));
		}, () -> mc.gui.screen() instanceof DashboardScreen, false, () -> "ok");
	}

	/**
	 * Fusion-Helfer (Phase 11) am Nachbau der Fusion Machine: jeder Zustand mit Markierung, Hilfstaste (ein Klick je Druck,
	 * Halten ohne Wirkung), falsches Ergebnis aufgehalten, Zähler mit Bestand, doppelte Ausbeute, Ziel-Sperre trotz Rest,
	 * fehlende Zutat, Abgleich mit den Daten ("?"), unbekanntes echtes Menü (nur Text). Zeichenzeit des Panels in Spalte "hud".
	 */
	private void fusionStations() {
		Minecraft mc = Minecraft.getInstance();
		ShardData d = ShardDb.get();
		Shard[] pair = fusionPair(d);
		if (pair == null) {
			note("fusion: no pair with two results in the data");
			return;
		}
		Shard a = pair[0], b = pair[1], r = pair[2];
		int out = 1;
		for (var o : dev.skyattribute.fusion.FusionCalculator.combine(d, a, b)) if (o.result().equals(r)) out = o.amount();
		final int per = out;
		var space = new net.minecraft.client.input.KeyEvent(com.mojang.blaze3d.platform.InputConstants.KEY_SPACE, 0, 0); // #mc<26.4
		//#mc26.4 var space = new net.minecraft.client.input.KeyEvent(com.mojang.blaze3d.platform.InputConstants.KEY_SPACE, 0, 0, false);
		int[] clicks = new int[1];
		int[] stockA = new int[1], stockR = new int[1];
		boolean[] held = new boolean[1], shiftOk = new boolean[1];
		BooleanSupplier planned = () -> !PlanCache.calculating() && dev.skyattribute.gui.fusion.FusionHelper.queue().current() != null;
		java.util.function.Function<dev.skyattribute.fusionhelp.FusionMenu.State, BooleanSupplier> at = st -> () -> planned.getAsBoolean()
				&& dev.skyattribute.gui.fusion.FusionHelper.view().state() == st;
		Runnable press = () -> {
			dev.skyattribute.gui.fusion.FusionHelper.testKey(space);
			dev.skyattribute.gui.fusion.FusionHelper.testKeyRelease();
		};
		check("Fusion: demo menu, first ingredient marked", s -> {
			mc.gui.setScreen(null);
			Settings st = Settings.get();
			st.fusionPanel = st.fusionMarks = st.fusionGuardResult = st.fusionLockTarget = st.fusionKey = st.fusionTitles = true;
			st.theme = Settings.THEME_GLASS;
			Settings.changed();
			var p = PlanStore.active();
			p.goals.clear();
			p.pins.clear();
			p.pins.put(r.id(), new dev.skyattribute.planner.PlanProfile.PinSpec(false, a.id(), b.id(), per));
			p.goals.add(dev.skyattribute.planner.Goal.amount(r.id(), StockStore.get().count(r.id()) + per * 3));
			PlanStore.changed();
			StockStore.get().setCount(a.id(), a.fuseAmount() * 6, "Self-test");
			StockStore.get().setCount(b.id(), b.fuseAmount() * 6, "Self-test");
			noteIfError(dev.skyattribute.gui.fusion.FusionDemo.open(false));
		}, () -> at.apply(dev.skyattribute.fusionhelp.FusionMenu.State.EMPTY).getAsBoolean()
				&& dev.skyattribute.gui.fusion.FusionHelper.queue().current().step().result().equals(r), false, () -> {
			var c = dev.skyattribute.gui.fusion.FusionHelper.view().choiceOf(a);
			return fusionCheck(c != null && dev.skyattribute.gui.fusion.FusionHelper.marked() == c.slot(), "first ingredient marked");
		});
		stations.add(new Station("Fusion: helper key, one click per press (holding adds nothing)", s -> {
			clicks[0] = dev.skyattribute.gui.fusion.FusionHelper.keyClicks();
			dev.skyattribute.gui.fusion.FusionHelper.testKey(space); // Druck
			dev.skyattribute.gui.fusion.FusionHelper.testKey(space); // Wiederholung beim Halten
			dev.skyattribute.gui.fusion.FusionHelper.testKey(space);
			dev.skyattribute.gui.fusion.FusionHelper.testKeyRelease();
		}, at.apply(dev.skyattribute.fusionhelp.FusionMenu.State.FIRST), MIN_NANOS, false, () -> {
			int n = dev.skyattribute.gui.fusion.FusionHelper.keyClicks() - clicks[0];
			var f = dev.skyattribute.gui.fusion.FusionHelper.view().first();
			return n == 1 && f != null && f.shard().equals(a) ? "ok one click for one press, held key ignored; " + fusionState()
					: "FAIL clicks " + n + "; " + fusionState();
		}));
		check("Fusion: second ingredient, show results marked", s -> press.run(), at.apply(dev.skyattribute.fusionhelp.FusionMenu.State.BOTH), false,
				() -> fusionCheck(dev.skyattribute.gui.fusion.FusionHelper.marked() == dev.skyattribute.gui.fusion.FusionHelper.view().showSlot(),
						"show results marked"));
		check("Fusion: results, the right one marked", s -> press.run(), at.apply(dev.skyattribute.fusionhelp.FusionMenu.State.RESULTS), false,
				() -> fusionCheck(markedResult(r), "right result marked"));
		check("Fusion: wrong result held back (Shift lets it through)", s -> {
			var wrong = dev.skyattribute.gui.fusion.FusionHelper.view().results().stream().filter(x -> !x.shard().equals(r)).findFirst().orElse(null);
			double[] c = wrong == null ? null : dev.skyattribute.gui.fusion.FusionHelper.slotCenter(wrong.slot());
			held[0] = c != null && !dev.skyattribute.gui.fusion.FusionHelper.testClick(c[0], c[1], false);
			shiftOk[0] = c != null && dev.skyattribute.gui.fusion.FusionHelper.testClick(c[0], c[1], true);
		}, at.apply(dev.skyattribute.fusionhelp.FusionMenu.State.RESULTS), false,
				() -> held[0] && shiftOk[0] ? "ok held back with a notice, Shift goes through; " + fusionState()
						: "FAIL held " + held[0] + " shift " + shiftOk[0] + "; " + fusionState());
		check("Fusion: result chosen, confirm marked", s -> press.run(), at.apply(dev.skyattribute.fusionhelp.FusionMenu.State.CONFIRM), false,
				() -> fusionCheck(dev.skyattribute.gui.fusion.FusionHelper.marked() == dev.skyattribute.gui.fusion.FusionHelper.view().confirmSlot(),
						"confirm marked"));
		check("Fusion: confirm counts (stock and step)", s -> {
			stockA[0] = StockStore.get().count(a.id());
			stockR[0] = StockStore.get().count(r.id());
			press.run();
		}, () -> planned.getAsBoolean() && dev.skyattribute.gui.fusion.FusionHelper.queue().current().done() == 1, false, () -> {
			int usedA = stockA[0] - StockStore.get().count(a.id()), gotR = StockStore.get().count(r.id()) - stockR[0];
			return usedA == a.fuseAmount() && gotR == per ? "ok 1 fusion: -" + usedA + " " + a.name() + ", +" + gotR + " " + r.name() + "; " + fusionState()
					: "FAIL used " + usedA + " got " + gotR + "; " + fusionState();
		});
		check("Fusion: double output (Pure Reptile) reaches the target early", s -> {
			dev.skyattribute.gui.fusion.FusionDemo.doubleNext();
			press.run();
		}, () -> planned.getAsBoolean() && dev.skyattribute.gui.fusion.FusionHelper.queue().locked(), false,
				() -> dev.skyattribute.gui.fusion.FusionHelper.queue().current().done() == 2
						&& "PLAN FUSED".equals(dev.skyattribute.gui.fusion.FusionHelper.titleText())
						? "ok target after 2 of 3 planned fusions, PLAN FUSED; " + fusionState()
						: "FAIL title " + dev.skyattribute.gui.fusion.FusionHelper.titleText() + "; " + fusionState());
		check("Fusion: target reached, confirm locked (shards left)", s -> {
			double[] c = dev.skyattribute.gui.fusion.FusionHelper.slotCenter(dev.skyattribute.gui.fusion.FusionHelper.view().confirmSlot());
			held[0] = c != null && !dev.skyattribute.gui.fusion.FusionHelper.testClick(c[0], c[1], false);
			shiftOk[0] = c != null && dev.skyattribute.gui.fusion.FusionHelper.testClick(c[0], c[1], true);
		}, () -> planned.getAsBoolean() && dev.skyattribute.gui.fusion.FusionHelper.queue().locked(), false, () -> {
			boolean left = StockStore.get().count(a.id()) >= a.fuseAmount() && StockStore.get().count(b.id()) >= b.fuseAmount();
			boolean keyOff = dev.skyattribute.gui.fusion.FusionHelper.marked() != dev.skyattribute.gui.fusion.FusionHelper.view().confirmSlot();
			return held[0] && shiftOk[0] && left && keyOff ? "ok locked with shards left, Shift lets one through, key never on confirm; " + fusionState()
					: "FAIL held " + held[0] + " shift " + shiftOk[0] + " left " + left + " key " + keyOff + "; " + fusionState();
		});
		check("Fusion: missing ingredient", s -> {
			var p = PlanStore.active();
			p.goals.clear();
			p.goals.add(dev.skyattribute.planner.Goal.amount(r.id(), StockStore.get().count(r.id()) + per * 2));
			PlanStore.changed();
			StockStore.get().setCount(b.id(), 0, "Self-test");
			press.run(); // nach dem Ziel ist "Auswahl zurücknehmen" markiert
		}, () -> planned.getAsBoolean() && dev.skyattribute.gui.fusion.FusionHelper.queue().current().state() == dev.skyattribute.fusionhelp.FuseQueue.State.MISSING
				&& dev.skyattribute.gui.fusion.FusionHelper.view().state() == dev.skyattribute.fusionhelp.FusionMenu.State.EMPTY, false, () -> {
			var e = dev.skyattribute.gui.fusion.FusionHelper.queue().current();
			return e.status().startsWith("Missing") && dev.skyattribute.gui.fusion.FusionHelper.marked() < 0
					? "ok " + e.status() + ", nothing marked; " + fusionState() : "FAIL " + fusionState();
		});
		check("Fusion: machine differs from the data (?)", s -> {
			StockStore.get().setCount(b.id(), b.fuseAmount() * 4, "Self-test");
			noteIfError(dev.skyattribute.gui.fusion.FusionDemo.open(true));
			dev.skyattribute.gui.fusion.FusionDemo.select(a, b, true);
		}, () -> planned.getAsBoolean() && dev.skyattribute.gui.fusion.FusionHelper.view().state() == dev.skyattribute.fusionhelp.FusionMenu.State.RESULTS,
				false, () -> dev.skyattribute.gui.fusion.FusionHelper.mismatchShown() ? "ok ? shown and noted in the learn folder; " + fusionState()
						: "FAIL no mismatch; " + fusionState());
		check("Fusion: unknown real menu, text only", s -> {
			clicks[0] = dev.skyattribute.gui.fusion.FusionHelper.keyClicks();
			noteIfError(dev.skyattribute.gui.fusion.FusionDemo.openUnknown(a, b));
		}, () -> dev.skyattribute.gui.fusion.FusionHelper.view().fusion() && !dev.skyattribute.gui.fusion.FusionHelper.view().secure(), false, () -> {
			press.run();
			double[] c = dev.skyattribute.gui.fusion.FusionHelper.slotCenter(31);
			boolean pass = c == null || dev.skyattribute.gui.fusion.FusionHelper.testClick(c[0], c[1], false);
			return dev.skyattribute.gui.fusion.FusionHelper.marked() < 0 && dev.skyattribute.gui.fusion.FusionHelper.keyClicks() == clicks[0] && pass
					? "ok recognised, nothing marked, key and clicks untouched; " + fusionState() : "FAIL " + fusionState();
		});
		check("Settings: Fusion", s -> mc.gui.setScreen(new DashboardScreen(DashboardPage.SETTINGS, "fusion")),
				() -> mc.gui.screen() instanceof DashboardScreen, false, () -> "ok");
	}

	private static String fusionState() {
		var q = dev.skyattribute.gui.fusion.FusionHelper.queue();
		var v = dev.skyattribute.gui.fusion.FusionHelper.view();
		var e = q.current();
		return "menu " + v.state() + (v.secure() ? "" : " (not verified)") + ", step "
				+ (e == null ? "-" : e.step().label() + ", " + e.done() + " of " + e.total() + ", " + e.status()) + ", marked "
				+ dev.skyattribute.gui.fusion.FusionHelper.marked()
				+ String.format(java.util.Locale.ROOT, ", draw %.3f ms", dev.skyattribute.gui.fusion.FusionHelper.drawNanos() / 1e6);
	}

	private static String fusionCheck(boolean ok, String what) {
		return (ok ? "ok " : "FAIL ") + what + "; " + fusionState();
	}

	private static boolean markedResult(Shard r) {
		var res = dev.skyattribute.gui.fusion.FusionHelper.view().results().stream().filter(x -> x.shard().equals(r)).findFirst().orElse(null);
		return res != null && dev.skyattribute.gui.fusion.FusionHelper.marked() == res.slot();
	}

	/** Paar a + b (verschieden, beide direkt zu sammeln) mit mindestens zwei Ergebnissen; r = ein Ergebnis, das keine der Zutaten ist. */
	private static Shard[] fusionPair(ShardData d) {
		for (Shard a : d.all()) {
			if (a.fusionOnly()) continue;
			java.util.Map<Integer, Integer> uses = new java.util.HashMap<>();
			for (var u : d.recipes().usesOf(a.index())) uses.merge(u.partner(), 1, Integer::sum);
			for (var e : uses.entrySet()) {
				Shard b = d.get(e.getKey());
				if (b == null || b.equals(a) || b.fusionOnly() || e.getValue() < 2) continue;
				var outs = dev.skyattribute.fusion.FusionCalculator.combine(d, a, b);
				if (outs.size() < 2) continue;
				for (var o : outs) if (!o.result().equals(a) && !o.result().equals(b)) return new Shard[] {a, b, o.result()};
			}
		}
		return null;
	}

	/** Lager (Phase 11): Shard-Items einer Ender Chest-Seite zählen zum Bestand, mit Herkunft "Ender Chest page 2". */
	private void storageStation() {
		Minecraft mc = Minecraft.getInstance();
		ShardData d = ShardDb.get();
		Shard s0 = d.all().get(7);
		int[] before = new int[1];
		check("Reader: Ender Chest page with shard items", s -> {
			before[0] = StockStore.get().count(s0.id());
			var c = new net.minecraft.world.SimpleContainer(54);
			c.setItem(3, dev.skyattribute.read.DemoMenus.shard(s0, 0, null, 3));
			c.setItem(4, dev.skyattribute.read.DemoMenus.shard(s0, 0, null, 2));
			var menu = new net.minecraft.world.inventory.ChestMenu(net.minecraft.world.inventory.MenuType.GENERIC_9x6, 95, mc.player.getInventory(), c, 6);
			mc.gui.setScreen(new net.minecraft.client.gui.screens.inventory.ContainerScreen(menu, mc.player.getInventory(),
					Component.literal("Ender Chest (2/9)")));
		}, () -> StockStore.get().containers().containsKey("ender:2"), false, () -> {
			int now = StockStore.get().count(s0.id());
			var o = StockStore.get().countOrigin(s0.id());
			return now - before[0] == 5 ? "ok +" + (now - before[0]) + " " + s0.name() + " from " + (o == null ? "?" : o.source())
					: "FAIL " + before[0] + " -> " + now;
		});
	}

	/**
	 * Zweisprachiger Assistent und Anbieter-Schicht (Nachträge Phase 11): "hallo" und "hello" mit den Regeln, Smalltalk mit dem
	 * lokalen Modell, die Einstellungen der Wege, und der Weg "SkyAttribute Cloud" gegen einen kleinen Ersatz-Dienst auf
	 * 127.0.0.1 (es geht nichts ins Internet). Prüft Sprache, Absicht und das Abzeichen.
	 */
	private void languageAndProviderStations() {
		Minecraft mc = Minecraft.getInstance();
		java.util.function.BiFunction<String, String, Consumer<DashboardScreen>> askIn = (mode, q) -> s -> {
			Settings st = Settings.get();
			st.assistantMode = mode;
			st.assistantLang = "auto";
			st.modelSource = Settings.SOURCE_LOCAL;
			st.modelCpuOnly = false;
			Settings.changed();
			if (s.root().current() != DashboardPage.HOME) s.root().open(DashboardPage.HOME, null);
			s.root().ask(q);
		};
		BooleanSupplier answered = () -> !AssistantPanel.busy() && !AssistantPanel.lastAnswer().isEmpty();
		check("Assistant: \"hallo\" (rules, German)", askIn.apply(Settings.ASSIST_RULES, "hallo"), answered, true,
				() -> AssistantPanel.lastAnswer().contains("GREETING DE") ? "ok " + AssistantPanel.lastAnswer() : "FAIL " + AssistantPanel.lastAnswer());
		// Gesprächsfolge: nach Deutsch ist ein einzelnes "hello" kein klares Englisch (bleibt Deutsch); ein englischer Satz wechselt,
		// danach bleibt "ok" Englisch
		check("Assistant: \"hello\" after German (stays German)", askIn.apply(Settings.ASSIST_RULES, "hello"), answered, true,
				() -> AssistantPanel.lastAnswer().contains("GREETING DE") ? "ok " + AssistantPanel.lastAnswer() : "FAIL " + AssistantPanel.lastAnswer());
		check("Assistant: \"what can you do for me\" (clear English)", askIn.apply(Settings.ASSIST_RULES, "what can you do for me"), answered, true,
				() -> AssistantPanel.lastAnswer().contains("HELP EN") ? "ok " + AssistantPanel.lastAnswer() : "FAIL " + AssistantPanel.lastAnswer());
		check("Assistant: \"ok\" after English (stays English)", askIn.apply(Settings.ASSIST_RULES, "ok"), answered, true,
				() -> AssistantPanel.lastAnswer().contains("ACK EN") ? "ok " + AssistantPanel.lastAnswer() : "FAIL " + AssistantPanel.lastAnswer());
		check("Model (GPU): smalltalk \"erzähl mir nen witz\"", askIn.apply(Settings.ASSIST_MODEL, "erzähl mir nen witz"), answered, true,
				() -> AssistantPanel.lastAnswer().contains(" DE") && (AssistantPanel.lastAnswer().contains("SMALLTALK") || AssistantPanel.lastAnswer().contains("UNKNOWN"))
						? "ok " + AssistantPanel.lastAnswer() : "FAIL " + AssistantPanel.lastAnswer());
		check("Settings: Assistant, own key (no key, nothing sent)", s -> {
			Settings st = Settings.get();
			st.assistantMode = Settings.ASSIST_AUTO;
			st.modelSource = Settings.SOURCE_KEY;
			st.keyPreset = "groq";
			st.keyUrl = "https://api.groq.com/openai/v1";
			st.keyModel = "openai/gpt-oss-20b";
			st.keyReasoning = "low";
			st.consentKey = "";
			Settings.changed();
			s.root().open(DashboardPage.SETTINGS, "assistant");
		}, () -> true, true, () -> {
			// ohne Schlüssel und ohne Einwilligung nimmt Auto nie den Schlüssel-Weg
			var r = ModelRuntime.route();
			return r != ModelRuntime.Route.KEY ? "ok route " + r + ", badge " + ModelRuntime.badge() : "FAIL route " + r;
		});
		cloudStations();
	}

	/**
	 * SkyAttribute Cloud (Phase 13) gegen einen Ersatz-Dienst auf 127.0.0.1 (es geht nichts ins Internet). Adresse über die
	 * Entwickler-Start-Eigenschaft (wie ein Testdienst). Einwilligungs-Karte beim ersten Mal (vorher keine Verbindung),
	 * "Erlauben" → Antwort der Cloud mit genau einem Aufruf, neue Einstellungs-Seite, Dienst aus (still die Regeln), Mod zu alt
	 * (einmal gesagt), Netz langsam (nach Sekunden die Regeln, dann "Offline"), Tageslimit, "Nein, lokal bleiben".
	 */
	private void cloudStations() {
		Relay relay = new Relay();
		BooleanSupplier answered = () -> !AssistantPanel.busy() && !AssistantPanel.lastAnswer().isEmpty();
		Consumer<DashboardScreen> home = s -> {
			if (s.root().current() != DashboardPage.HOME) s.root().open(DashboardPage.HOME, null);
		};
		check("Cloud: setup (relay on 127.0.0.1, no local model)", s -> {
			if (!relay.start()) {
				note("relay stand-in could not start");
				return;
			}
			System.setProperty(dev.skyattribute.config.CloudConfig.DEV_PROPERTY, relay.url());
			CloudRuntime.resetSession();
			AssistantPanel.resetSession();
			Settings st = Settings.get();
			st.assistantMode = Settings.ASSIST_AUTO;
			st.assistantLang = "auto";
			st.onlineModel = CloudRuntime.ASK;
			st.cloudOutdatedSaid = "";
			st.cloudMessageSaid = "";
			st.modelUrl = "http://127.0.0.1:9"; // kein Ollama: das lokale Modell ist nicht bereit
			st.consentKey = "";
			Settings.changed();
			ModelRuntime.check();
			home.accept(s);
		}, () -> !ModelRuntime.checking() && !ModelRuntime.localReady(), true,
				() -> !ModelRuntime.localReady() && CloudRuntime.available() ? "ok cloud address from the start property, no local model" : "FAIL local ready or no cloud");
		check("Cloud: consent card on the first question (no local model)", s -> {
			AssistantPanel.clearLastAnswer();
			s.root().ask("wo finde ich glacite walker");
		}, AssistantPanel::consentOpen, true, () -> AssistantPanel.consentOpen() && relay.plans.get() == 0 && relay.statuses.get() == 0
				? "ok card shown, nothing sent before the choice"
				: "FAIL card " + AssistantPanel.consentOpen() + ", plan calls " + relay.plans.get() + ", status calls " + relay.statuses.get());
		check("Cloud: \"Allow\" → the online model answers", s -> AssistantPanel.testDecide(true), answered, true, () -> {
			String a = AssistantPanel.lastAnswer(), b = relay.lastBody;
			boolean onlyAllowed = keysOnly(b) && b.contains("\"mod\":\"") && !b.contains("SkyAttrTest");
			return a.contains("MODEL(cloud) WHERE DE") && onlyAllowed && relay.plans.get() == 1 && CloudRuntime.ON.equals(Settings.get().onlineModel)
					? "ok " + a + ", one model call; sent only sentence, context, random id and version"
					: "FAIL " + a + ", plan calls " + relay.plans.get() + ", body keys ok " + keysOnly(b);
		});
		check("Settings: Assistant (online model on top)", s -> s.root().open(DashboardPage.SETTINGS, "assistant"),
				() -> !CloudRuntime.fetching() && CloudRuntime.left() >= 0, true,
				() -> CloudRuntime.stateLine().startsWith("Ready · ") && CloudRuntime.stateLine().contains("left today")
						? "ok \"" + CloudRuntime.stateLine() + "\"" : "FAIL \"" + CloudRuntime.stateLine() + "\"");
		int[] plans = {0};
		check("Cloud: service switched off → the rules answer quietly", s -> {
			relay.mode = "off";
			plans[0] = relay.plans.get();
			home.accept(s);
			AssistantPanel.clearLastAnswer();
			s.root().ask("max hunter fortune");
		}, answered, true, () -> {
			String a = AssistantPanel.lastAnswer(), t = AssistantPanel.lastReplyText();
			boolean quiet = !t.contains("simple answer") && !t.contains("einfache Antwort");
			return a.startsWith("LOCAL") && quiet && !ModelRuntime.useModel() && relay.plans.get() == plans[0] + 1
					? "ok " + a + ", no reason line; cloud skipped from now on (\"" + CloudRuntime.stateLine() + "\")"
					: "FAIL " + a + " / " + t.replace('\n', ' ');
		});
		check("Cloud: mod too old → the assistant says it once", s -> {
			relay.mode = "outdated";
			CloudRuntime.resetSession();
			Settings.get().cloudOutdatedSaid = "";
			home.accept(s);
			CloudRuntime.refresh();
		}, () -> !CloudRuntime.fetching() && AssistantPanel.noteCount() > 0, true, () -> {
			int n = AssistantPanel.noteCount("9.9.9") + AssistantPanel.noteCount("zu alt") + AssistantPanel.noteCount("too old");
			boolean onlyOnce = CloudRuntime.takeNotes(dev.skyattribute.assistant.Lang.DE).isEmpty();
			return n == 1 && onlyOnce && "9.9.9".equals(Settings.get().cloudOutdatedSaid) && !ModelRuntime.useModel()
					? "ok said once: \"" + AssistantPanel.lastNote() + "\"" : "FAIL notes " + n + ", again " + !onlyOnce;
		});
		check("Cloud: slow network → the rules answer within seconds", s -> {
			relay.mode = "slow";
			CloudRuntime.resetSession();
			home.accept(s);
			AssistantPanel.clearLastAnswer();
			s.root().ask("max magic find");
		}, answered, true, () -> {
			String a = AssistantPanel.lastAnswer();
			double secs = seconds(a);
			return a.startsWith("LOCAL") && secs <= ModelRuntime.CLOUD_TIMEOUT_SECONDS + 1.5 && "Offline".equals(CloudRuntime.stateLine())
					? "ok " + a + ", then \"Offline\" (no calls for 2 min)" : "FAIL " + a + " / " + CloudRuntime.stateLine();
		});
		check("Cloud: daily limit → the rules answer and say why", s -> {
			relay.mode = "limit";
			CloudRuntime.resetSession();
			home.accept(s);
			AssistantPanel.clearLastAnswer();
			s.root().ask("wie viele newt habe ich");
		}, answered, true, () -> {
			String a = AssistantPanel.lastAnswer(), t = AssistantPanel.lastReplyText();
			return a.startsWith("LOCAL") && (t.contains("Tageslimit") || t.contains("Daily limit")) && "Daily limit reached".equals(CloudRuntime.stateLine())
					? "ok " + a + ", \"" + CloudRuntime.stateLine() + "\"" : "FAIL " + a + " / " + t.replace('\n', ' ') + " / " + CloudRuntime.stateLine();
		});
		check("Cloud: card in English for a new player", s -> {
			relay.mode = "ok";
			CloudRuntime.resetSession();
			AssistantPanel.resetSession();
			Settings.get().onlineModel = CloudRuntime.ASK;
			Settings.changed();
			home.accept(s);
			AssistantPanel.clearLastAnswer();
			s.root().ask("what can i do right now?");
		}, AssistantPanel::consentOpen, true, () -> AssistantPanel.consentOpen() && AssistantPanel.consentLang() == dev.skyattribute.assistant.Lang.EN
				? "ok card in English" : "FAIL card " + AssistantPanel.consentOpen() + " " + AssistantPanel.consentLang());
		check("Cloud: \"No, stay local\" → the rules answer, nothing sent", s -> {
			plans[0] = relay.plans.get();
			AssistantPanel.testDecide(false);
		}, answered, true, () -> {
			String a = AssistantPanel.lastAnswer();
			boolean ok = a.startsWith("LOCAL") && relay.plans.get() == plans[0] && CloudRuntime.OFF.equals(Settings.get().onlineModel) && !ModelRuntime.useModel();
			// aufräumen: Ersatz-Dienst und Entwickler-Adresse weg, Einstellungen zurück
			relay.stop();
			System.clearProperty(dev.skyattribute.config.CloudConfig.DEV_PROPERTY);
			CloudRuntime.resetSession();
			Settings st = Settings.get();
			st.onlineModel = CloudRuntime.ASK;
			st.modelUrl = Settings.DEFAULT_MODEL_URL;
			st.assistantMode = Settings.ASSIST_RULES;
			st.modelSource = Settings.SOURCE_LOCAL;
			Settings.changed();
			ModelRuntime.check();
			return ok ? "ok " + a + ", choice remembered (off), no call" : "FAIL " + a + ", plan calls " + relay.plans.get();
		});
		chatStations();
	}

	// ------------------------------------------------------------------ Phase 16: der Assistent als Chat

	/**
	 * Für den Bericht: "before NN" (Bild desselben Zustands im Lauf 20261129-052836; "-" = dort keins), die Lage der Spalte in
	 * Bildschirm-Pixeln (tools/BeforeAfter.java schneidet sie aus) und die mittlere Zeichenzeit der Spalte in dieser Station.
	 */
	private String shotNote(String before) {
		Minecraft mc = Minecraft.getInstance();
		int s = mc.gui.screen() instanceof DashboardScreen ds ? ds.uiScale().s() : 2;
		return String.format(java.util.Locale.ROOT, "; before %s; col=%s; column %.3f ms", before, AssistantPanel.screenRect(s), aiMean());
	}

	/** Größe des Dashboards in Entwurfs-Einheiten ("640x380"). */
	private static String dashSize() {
		return Minecraft.getInstance().gui.screen() instanceof DashboardScreen ds ? ds.uiScale().dash().w() + "x" + ds.uiScale().dash().h() : "?";
	}

	/**
	 * Phase 16: die Assistent-Spalte als Chat. Leerer Zustand, Tipps (zu und auf), Antwort der Regeln ("Offline · einfache Antworten",
	 * "einfache Antwort"), lange Antwort mit Karte, Einwilligung als erste Nachricht, Denken (drei Punkte, Stopp), Einlaufen (bei der
	 * Hälfte angehalten, Effects Full), fertige Antwort der Cloud (Kopf "Online · GPT-OSS 20B", Fragen heute), Effects Off (sofort),
	 * Kopf mit lokalem Modell ("Lokal · Qwen 3.5 4B"); dann Midnight und Daylight, 640 x 380 und GUI-Stufe 4. Gegen einen Ersatz-Dienst
	 * auf 127.0.0.1 (auch ein Ersatz für Ollama; nichts geht ins Internet).
	 */
	private void chatStations() {
		Minecraft mc = Minecraft.getInstance();
		Relay relay = new Relay();
		BooleanSupplier answered = () -> !AssistantPanel.busy() && !AssistantPanel.lastAnswer().isEmpty() && !AssistantPanel.typing();
		Consumer<DashboardScreen> home = s -> {
			if (s.root().current() != DashboardPage.HOME) s.root().open(DashboardPage.HOME, null);
		};
		java.util.function.Function<String, Consumer<DashboardScreen>> ask = q -> s -> {
			home.accept(s);
			AssistantPanel.clearLastAnswer();
			s.root().ask(q);
		};
		check("AI: empty chat (greeting, three suggestions)", s -> {
			if (!relay.start()) {
				note("relay stand-in could not start");
				return;
			}
			relay.limit = 10;
			System.setProperty(dev.skyattribute.config.CloudConfig.DEV_PROPERTY, relay.url());
			CloudRuntime.resetSession();
			AssistantPanel.resetSession();
			Settings st = Settings.get();
			st.assistantMode = Settings.ASSIST_AUTO;
			st.assistantLang = "auto";
			st.onlineModel = CloudRuntime.ASK;
			st.cloudOutdatedSaid = "";
			st.cloudMessageSaid = "";
			st.modelUrl = "http://127.0.0.1:9"; // kein Ollama
			st.modelName = Settings.DEFAULT_MODEL;
			st.modelSource = Settings.SOURCE_LOCAL;
			st.consentKey = "";
			st.theme = Settings.THEME_GLASS;
			st.effects = Settings.FX_MINIMAL;
			Settings.changed();
			ModelRuntime.check();
			home.accept(s);
		}, () -> !ModelRuntime.checking() && !ModelRuntime.localReady() && AssistantPanel.emptyShown(), true, () -> {
			String h = AssistantPanel.header();
			boolean ok = AssistantPanel.emptyShown() && "Frag die KI…".equals(AssistantPanel.placeholder()) && h.startsWith("Offline · einfache Antworten")
					&& AssistantPanel.headerClear();
			return (ok ? "ok" : "FAIL") + " greeting, placeholder \"" + AssistantPanel.placeholder() + "\", header \"" + h + "\"" + shotNote("01");
		});
		check("AI: tips folded into one line", s -> AssistantPanel.openTips(false), () -> !PlanCache.calculating(), true,
				() -> (AssistantPanel.tipCount() > 0 && !AssistantPanel.tipsOpen() ? "ok " : "FAIL ") + AssistantPanel.tipCount() + " tips, folded"
						+ shotNote("58"));
		check("AI: tips unfolded", s -> AssistantPanel.openTips(true), () -> true, true,
				() -> (AssistantPanel.tipCount() > 0 && AssistantPanel.tipsOpen() ? "ok " : "FAIL ") + AssistantPanel.tipCount() + " tips, open"
						+ shotNote("58"));
		check("AI: rules answer (Offline, \"einfache Antwort\")", s -> {
			AssistantPanel.openTips(false);
			Settings.get().onlineModel = CloudRuntime.OFF;
			Settings.changed();
			ask.apply("hallo").accept(s);
		}, answered, true, () -> {
			String a = AssistantPanel.lastAnswer(), h = AssistantPanel.header(), m = AssistantPanel.lastMarker();
			boolean ok = a.contains("LOCAL GREETING DE") && h.startsWith("Offline · einfache Antworten") && "einfache Antwort".equals(m) && relay.plans.get() == 0;
			return (ok ? "ok " : "FAIL ") + a + ", header \"" + h + "\", marker \"" + m + "\"" + shotNote("51");
		});
		check("AI: long answer with table (rows wrap)", ask.apply("max hunter fortune"), answered, true, () -> {
			String a = AssistantPanel.lastAnswer();
			boolean ok = a.contains("LOCAL GOAL_STAT DE") && AssistantPanel.latestTopVisible();
			return (ok ? "ok " : "FAIL ") + a + ", question in view " + AssistantPanel.latestTopVisible() + shotNote("26");
		});
		check("AI: consent as the first message", s -> {
			AssistantPanel.resetSession();
			Settings.get().onlineModel = CloudRuntime.ASK;
			Settings.changed();
			ask.apply("wo finde ich glacite walker").accept(s);
		}, () -> AssistantPanel.consentOpen() && !AssistantPanel.typing(), true, () -> {
			boolean ok = AssistantPanel.consentOpen() && AssistantPanel.consentFullyVisible() && relay.plans.get() == 0 && relay.statuses.get() == 0;
			return (ok ? "ok" : "FAIL") + " consent in view " + AssistantPanel.consentFullyVisible() + ", nothing sent (plans " + relay.plans.get()
					+ ", status " + relay.statuses.get() + ")" + shotNote("58");
		});
		check("AI: thinking (three dots, send becomes stop)", s -> {
			relay.mode = "hold";
			AssistantPanel.testDecide(true);
		}, () -> AssistantPanel.busy() && relay.plans.get() >= 1 && !CloudRuntime.model().isEmpty(), true, () -> {
			String h = AssistantPanel.header();
			boolean ok = AssistantPanel.busy() && h.startsWith("Online · GPT-OSS 20B") && AssistantPanel.headerClear();
			return (ok ? "ok" : "FAIL") + " thinking, header \"" + h + "\"" + shotNote("-");
		});
		check("AI: answer typing in (held at half, Effects Full)", s -> {
			Settings.get().effects = Settings.FX_FULL;
			Settings.changed();
			AssistantPanel.holdTyping(0.5f);
			relay.release();
		}, () -> AssistantPanel.typing() && AssistantPanel.typingProgress() >= 0.45f, true, () -> {
			float p = AssistantPanel.typingProgress();
			boolean ok = p >= 0.4f && p <= 0.6f && AssistantPanel.lastAnswer().contains("MODEL(cloud) WHERE DE");
			return (ok ? "ok" : "FAIL") + String.format(java.util.Locale.ROOT, " %.0f %% shown, ", p * 100) + AssistantPanel.lastAnswer() + shotNote("59");
		});
		check("AI: online answer done (header, questions today)", s -> AssistantPanel.holdTyping(-1f), () -> !AssistantPanel.typing(), true, () -> {
			String h = AssistantPanel.header();
			boolean ok = h.startsWith("Online · GPT-OSS 20B |") && h.contains("9") && AssistantPanel.headerClear() && AssistantPanel.lastMarker().isEmpty();
			return (ok ? "ok" : "FAIL") + " header \"" + h + "\", marker \"" + AssistantPanel.lastMarker() + "\"" + shotNote("59");
		});
		check("AI: Effects Off shows the answer at once", s -> {
			Settings.get().effects = Settings.FX_OFF;
			Settings.changed();
			ask.apply("zeig mir was du kannst").accept(s);
		}, () -> !AssistantPanel.busy() && !AssistantPanel.lastAnswer().isEmpty(), true, () -> {
			boolean ok = !AssistantPanel.typing() && AssistantPanel.typingProgress() >= 1f && AssistantPanel.lastAnswer().startsWith("MODEL(cloud)");
			return (ok ? "ok" : "FAIL") + " no typing with Effects Off, " + AssistantPanel.lastAnswer() + shotNote("-");
		});
		check("AI: header with a local model (Lokal · Qwen 3.5 4B)", s -> {
			Settings st = Settings.get();
			st.effects = Settings.FX_MINIMAL;
			st.modelUrl = relay.url(); // Ersatz für Ollama: /api/version und /api/tags
			st.modelName = "qwen3.5:4b";
			Settings.changed();
			ModelRuntime.check();
		}, () -> !ModelRuntime.checking() && ModelRuntime.localReady(), true, () -> {
			String h = AssistantPanel.header();
			boolean ok = h.startsWith("Lokal · Qwen 3.5 4B") && AssistantPanel.headerClear();
			return (ok ? "ok" : "FAIL") + " header \"" + h + "\"" + shotNote("-");
		});
		for (String th : new String[] {Settings.THEME_MIDNIGHT, Settings.THEME_DAYLIGHT}) {
			check("AI [" + th + "]: online answer with table", s -> {
				Settings st = Settings.get();
				st.modelUrl = "http://127.0.0.1:9";
				st.theme = th;
				Settings.changed();
				ask.apply("max hunter fortune").accept(s);
			}, answered, true, () -> {
				String a = AssistantPanel.lastAnswer();
				boolean ok = a.contains("MODEL(cloud) GOAL_STAT") && AssistantPanel.latestTopVisible() && AssistantPanel.headerClear();
				return (ok ? "ok " : "FAIL ") + a + ", header \"" + AssistantPanel.header() + "\"" + shotNote("26");
			});
			check("AI [" + th + "]: consent as the first message", s -> {
				AssistantPanel.resetSession();
				Settings.get().onlineModel = CloudRuntime.ASK;
				Settings.changed();
				ask.apply("wo finde ich glacite walker").accept(s);
			}, () -> AssistantPanel.consentOpen() && !AssistantPanel.typing(), true,
					() -> (AssistantPanel.consentFullyVisible() ? "ok" : "FAIL") + " consent in view " + AssistantPanel.consentFullyVisible() + shotNote("58"));
			check("AI [" + th + "]: \"Online einschalten\" → answer", s -> AssistantPanel.testDecide(true), answered, true, () -> {
				String a = AssistantPanel.lastAnswer();
				return (a.contains("MODEL(cloud) WHERE DE") && AssistantPanel.headerClear() ? "ok " : "FAIL ") + a + shotNote("59");
			});
		}
		int[] scaleBefore = {mc.options.guiScale().get()};
		check("AI 640x380: empty chat", s -> {
			Settings.get().theme = Settings.THEME_GLASS;
			Settings.changed();
			AssistantPanel.resetSession();
			dev.skyattribute.ui.UiScale.forceMin = true;
			mc.gui.setScreen(new DashboardScreen(DashboardPage.HOME));
		}, () -> mc.gui.screen() instanceof DashboardScreen && AssistantPanel.emptyShown(), false,
				() -> ("640x380".equals(dashSize()) && AssistantPanel.emptyShown() && AssistantPanel.headerClear() ? "ok " : "FAIL ") + "dashboard " + dashSize()
						+ ", header \"" + AssistantPanel.header() + "\"" + shotNote("-"));
		check("AI 640x380: consent never cut off", s -> {
			Settings.get().onlineModel = CloudRuntime.ASK;
			Settings.changed();
			ask.apply("wo finde ich glacite walker").accept(s);
		}, () -> AssistantPanel.consentOpen() && !AssistantPanel.typing(), true,
				() -> (AssistantPanel.consentFullyVisible() && "640x380".equals(dashSize()) ? "ok" : "FAIL") + " consent in view "
						+ AssistantPanel.consentFullyVisible() + ", dashboard " + dashSize() + shotNote("58"));
		check("AI 640x380: online answer with table", s -> AssistantPanel.testDecide(true), answered, true, () -> {
			String a = AssistantPanel.lastAnswer();
			return (a.contains("MODEL(cloud) WHERE DE") && AssistantPanel.latestTopVisible() && AssistantPanel.headerClear() ? "ok " : "FAIL ") + a
					+ ", question in view " + AssistantPanel.latestTopVisible() + shotNote("59");
		});
		int[] window = {mc.getWindow().getWidth(), mc.getWindow().getHeight()};
		long[] since = {0};
		check("AI scale 4: empty chat", s -> {
			dev.skyattribute.ui.UiScale.forceMin = false;
			AssistantPanel.resetSession();
			since[0] = System.nanoTime();
			biggerForScale4(mc);
			mc.options.guiScale().set(4);
			mc.resizeGui();
			mc.gui.setScreen(new DashboardScreen(DashboardPage.HOME));
		}, () -> mc.gui.screen() instanceof DashboardScreen && AssistantPanel.emptyShown()
				&& (Math.round(mc.getWindow().getGuiScale()) == 4 || System.nanoTime() - since[0] > 4_000_000_000L), false,
				() -> (Math.round(mc.getWindow().getGuiScale()) == 4 && AssistantPanel.emptyShown() && AssistantPanel.headerClear() ? "ok " : "FAIL ") + "gui scale "
						+ Math.round(mc.getWindow().getGuiScale()) + shotNote("01"));
		check("AI scale 4: consent", s -> {
			Settings.get().onlineModel = CloudRuntime.ASK;
			Settings.changed();
			ask.apply("wo finde ich glacite walker").accept(s);
		}, () -> AssistantPanel.consentOpen() && !AssistantPanel.typing(), true,
				() -> (AssistantPanel.consentFullyVisible() ? "ok" : "FAIL") + " consent in view " + AssistantPanel.consentFullyVisible() + shotNote("58"));
		check("AI scale 4: online answer", s -> AssistantPanel.testDecide(true), answered, true, () -> {
			String a = AssistantPanel.lastAnswer(), h = AssistantPanel.header();
			boolean ok = a.contains("MODEL(cloud) WHERE DE") && h.startsWith("Online · GPT-OSS 20B") && AssistantPanel.headerClear();
			return (ok ? "ok " : "FAIL ") + a + ", header \"" + h + "\"" + shotNote("59");
		});
		check("AI: back to normal (scale and settings)", s -> {
			mc.getWindow().setWindowed(window[0], window[1]);
			mc.options.guiScale().set(scaleBefore[0]);
			mc.resizeGui();
			relay.stop();
			System.clearProperty(dev.skyattribute.config.CloudConfig.DEV_PROPERTY);
			CloudRuntime.resetSession();
			AssistantPanel.resetSession();
			Settings st = Settings.get();
			st.onlineModel = CloudRuntime.ASK;
			st.modelUrl = Settings.DEFAULT_MODEL_URL;
			st.modelName = Settings.DEFAULT_MODEL;
			st.assistantMode = Settings.ASSIST_RULES;
			st.modelSource = Settings.SOURCE_LOCAL;
			st.theme = Settings.THEME_GLASS;
			st.effects = Settings.FX_MINIMAL;
			Settings.changed();
			ModelRuntime.check();
			mc.gui.setScreen(new DashboardScreen(DashboardPage.HOME));
		}, () -> mc.gui.screen() instanceof DashboardScreen && mc.getWindow().getHeight() == window[1], false,
				() -> "ok gui scale " + Math.round(mc.getWindow().getGuiScale()) + ", window " + mc.getWindow().getWidth() + "x" + mc.getWindow().getHeight()
						+ ", dashboard " + dashSize());
	}

	/**
	 * GUI-Stufe 4 braucht ein Fenster von mindestens 1280 x 960 Pixeln (Minecraft: Breite/Stufe ≥ 320, Höhe/Stufe ≥ 240). Bei
	 * 1600 x 900 rechnet Minecraft still mit 3; deshalb das Testfenster dafür auf 960 Pixel Höhe stellen (danach zurück).
	 */
	private static void biggerForScale4(Minecraft mc) {
		var w = mc.getWindow();
		if (w.getHeight() < 960 || w.getWidth() < 1280) w.setWindowed(Math.max(1280, w.getWidth()), 960);
	}

	/** Nur die erlaubten Felder im Rumpf an die Cloud: v, install, text, context, mod. */
	private static boolean keysOnly(String body) {
		try {
			return com.google.gson.JsonParser.parseString(body).getAsJsonObject().keySet().equals(java.util.Set.of("v", "install", "text", "context", "mod"));
		} catch (RuntimeException e) {
			return false;
		}
	}

	/** "LOCAL WHERE DE, 8.2 s" → 8.2 */
	private static double seconds(String answer) {
		java.util.regex.Matcher m = java.util.regex.Pattern.compile(", (\\d+(?:\\.\\d+)?) s").matcher(answer);
		return m.find() ? Double.parseDouble(m.group(1)) : 99;
	}

	/** Ersatz für die SkyAttribute Cloud auf 127.0.0.1: /v1/status und /v1/plan, Verhalten nach {@code mode}. */
	private static final class Relay {
		private static final String PLAN_WHERE = "{\"calls\":[{\"tool\":\"shard_sources\",\"shard\":\"glacite walker\"}],\"question\":\"\",\"say\":\"\",\"lang\":\"de\"}";
		private static final String PLAN_HELP = "{\"calls\":[{\"tool\":\"help\"}],\"question\":\"\",\"say\":\"\",\"lang\":\"en\"}";
		private static final String PLAN_HELP_DE = "{\"calls\":[{\"tool\":\"help\"}],\"question\":\"\",\"say\":\"\",\"lang\":\"de\"}";
		private static final String PLAN_GOAL = "{\"calls\":[{\"tool\":\"add_goal\",\"type\":\"STAT\",\"key\":\"hunter fortune\",\"level\":10}],"
				+ "\"question\":\"\",\"say\":\"\",\"lang\":\"de\"}";
		volatile String mode = "ok";
		/** Fragen je Installation und Tag (der Kopf zeigt, was übrig ist). */
		volatile int limit = 40;
		/** "hold": die Antwort wartet, bis {@link #release} sie freigibt (höchstens 6 s, die Mod wartet 8 s). */
		private volatile java.util.concurrent.CountDownLatch gate = new java.util.concurrent.CountDownLatch(1);

		void release() {
			mode = "ok";
			java.util.concurrent.CountDownLatch g = gate;
			gate = new java.util.concurrent.CountDownLatch(1);
			g.countDown();
		}

		/** Plan nach dem Satz (nicht nach dem Kontext: der nennt auch frühere Fragen). */
		private String planFor(String body) {
			String text;
			try {
				text = com.google.gson.JsonParser.parseString(body).getAsJsonObject().get("text").getAsString().toLowerCase(java.util.Locale.ROOT);
			} catch (RuntimeException e) {
				text = body;
			}
			if (text.contains("glacite")) return PLAN_WHERE;
			if (text.contains("hunter fortune")) return PLAN_GOAL;
			return text.contains("kannst") ? PLAN_HELP_DE : PLAN_HELP;
		}
		volatile String lastBody = "";
		final java.util.concurrent.atomic.AtomicInteger plans = new java.util.concurrent.atomic.AtomicInteger();
		final java.util.concurrent.atomic.AtomicInteger statuses = new java.util.concurrent.atomic.AtomicInteger();
		private com.sun.net.httpserver.HttpServer server;

		boolean start() {
			try {
				server = com.sun.net.httpserver.HttpServer.create(new java.net.InetSocketAddress("127.0.0.1", 0), 0);
				server.setExecutor(java.util.concurrent.Executors.newCachedThreadPool(r -> {
					Thread t = new Thread(r, "SkyAttribute self-test relay");
					t.setDaemon(true);
					return t;
				}));
				server.createContext("/v1/status", ex -> {
					statuses.incrementAndGet();
					String q = ex.getRequestURI().getQuery();
					boolean withId = q != null && q.contains("install=");
					String m = mode;
					String left = withId ? ",\"left\":" + Math.max(0, limit - plans.get()) + ",\"blocked\":" + ("limit".equals(m) ? "\"install\"" : "null") : "";
					sendJson(ex, 200, "{\"ok\":true,\"enabled\":" + !"off".equals(m) + ",\"minVersion\":\"" + ("outdated".equals(m) ? "9.9.9" : "")
							+ "\",\"update\":" + "outdated".equals(m) + ",\"message\":\"" + ("off".equals(m) ? "Wartung" : "") + "\",\"limit\":" + limit + left
							+ ",\"model\":\"openai/gpt-oss-20b\"}");
				});
				server.createContext("/v1/plan", ex -> {
					lastBody = new String(ex.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
					plans.incrementAndGet();
					switch (mode) {
						case "off" -> sendJson(ex, 503, "{\"error\":\"off\",\"message\":\"Wartung\"}");
						case "outdated" -> sendJson(ex, 426, "{\"error\":\"update\",\"minVersion\":\"9.9.9\"}");
						case "limit" -> sendJson(ex, 429, "{\"error\":\"limit\",\"scope\":\"install\",\"left\":0}");
						case "slow" -> {
							try {
								Thread.sleep(30_000);
							} catch (InterruptedException e) {
								Thread.currentThread().interrupt();
							}
							ex.close();
						}
						case "hold" -> {
							try {
								gate.await(6, java.util.concurrent.TimeUnit.SECONDS);
							} catch (InterruptedException e) {
								Thread.currentThread().interrupt();
							}
							sendJson(ex, 200, "{\"content\":" + new com.google.gson.JsonPrimitive(planFor(lastBody)) + ",\"left\":" + Math.max(0, limit - plans.get()) + "}");
						}
						default -> sendJson(ex, 200, "{\"content\":" + new com.google.gson.JsonPrimitive(planFor(lastBody))
								+ ",\"left\":" + Math.max(0, limit - plans.get()) + "}");
					}
				});
				// Ersatz für Ollama (Kopf "Lokal · Qwen 3.5 4B"): nur Version und Modell-Liste; eine Frage ginge hier ins Leere
				server.createContext("/api/version", ex -> sendJson(ex, 200, "{\"version\":\"0.12.3\"}"));
				server.createContext("/api/tags", ex -> sendJson(ex, 200, "{\"models\":[{\"name\":\"qwen3.5:4b\"}]}"));
				server.start();
				return true;
			} catch (IOException e) {
				return false;
			}
		}

		String url() {
			return "http://127.0.0.1:" + server.getAddress().getPort();
		}

		void stop() {
			if (server != null) server.stop(0);
		}
	}

	private static void sendJson(com.sun.net.httpserver.HttpExchange ex, int code, String body) throws IOException {
		byte[] b = body.getBytes(StandardCharsets.UTF_8);
		ex.getResponseHeaders().add("Content-Type", "application/json");
		ex.sendResponseHeaders(code, b.length);
		ex.getResponseBody().write(b);
		ex.close();
	}

	private static String hudCheck(java.util.function.Predicate<List<dev.skyattribute.hud.HudBuilder.Row>> ok, String what) {
		var v = dev.skyattribute.gui.hud.HudState.view();
		return (ok.test(v.rows()) ? "ok " : "FAIL ") + v.rows().size() + " " + what + " in " + v.region() + ", plan " + v.planPercent() + " %, draw "
				+ String.format(java.util.Locale.ROOT, "%.3f ms", dev.skyattribute.gui.hud.HudRenderer.lastNanos() / 1e6);
	}

	private void check(String name, Consumer<DashboardScreen> a, BooleanSupplier ready, boolean dashboard, java.util.function.Supplier<String> check) {
		stations.add(new Station(name, a, ready, MIN_NANOS, dashboard, check));
	}

	private void noteIfError(String err) {
		if (err != null) note("demo: " + err);
	}

	private void note(String n) {
		if (cur != null) cur.note += (cur.note.isEmpty() ? "" : "; ") + n;
	}

	// ------------------------------------------------------------------ Widget-Suche (nur eigenes Dashboard)

	private static Page page(DashboardScreen s) {
		return s.root().currentPage();
	}

	private static void children(Widget w, List<Widget> out) {
		out.add(w);
		if (w instanceof Panel p) for (Widget c : p.children()) children(c, out);
		if (w instanceof ScrollArea a && a.content() != null) children(a.content(), out);
	}

	private static <T extends Widget> T first(Widget root, Class<T> type) {
		List<Widget> all = new ArrayList<>();
		children(root, all);
		for (Widget w : all) if (type.isInstance(w)) return type.cast(w);
		throw new IllegalStateException(type.getSimpleName() + " not found");
	}

	private static Button button(Widget root, String label) {
		List<Widget> all = new ArrayList<>();
		children(root, all);
		for (Widget w : all) if (w instanceof Button b && b.label() != null && b.label().contains(label)) return b;
		return null;
	}

	private static void pressIcon(DashboardScreen s, String tooltip) {
		List<Widget> all = new ArrayList<>();
		children(page(s), all);
		for (Widget w : all) {
			if (w instanceof IconButton b && tooltip.equals(b.tooltip)) {
				b.press(s.ctx());
				return;
			}
		}
		throw new IllegalStateException("icon button \"" + tooltip + "\" not found");
	}

	// ------------------------------------------------------------------ Ablauf (Tick + Frames)

	/** Aus dem Client-Tick. */
	public static void tick(Minecraft mc) {
		SelfTest t = current;
		if (t == null) return;
		try {
			t.step(mc);
		} catch (Throwable e) {
			Guard.note("selftest", e);
			SkyAttribute.LOG.error("SkyAttribute: self-test step failed", e);
			if (t.cur != null) t.note("step failed: " + e);
			t.abort = t.abort != null ? t.abort : "step failed: " + e;
			t.finish(mc);
		}
	}

	/** Aus dem HUD: Zeichenzeit der Karte in diesem Frame. Ohne Dashboard zählt das HUD auch die Frames. */
	public static void hudFrame(long nanos) {
		SelfTest t = current;
		if (t == null || t.phase != Phase.SETTLE || t.cur == null) return;
		double ms = nanos / 1e6;
		t.cur.hudFrames++;
		t.cur.sumHud += ms;
		t.cur.maxHud = Math.max(t.cur.maxHud, ms);
	}

	/** Aus der Assistent-Spalte: Dauer ihres Zeichnens in diesem Frame (Teil von build). */
	static void assistantFrame(long nanos) {
		SelfTest t = current;
		if (t == null || t.phase != Phase.SETTLE || t.cur == null) return;
		double ms = nanos / 1e6;
		t.cur.aiFrames++;
		t.cur.sumAi += ms;
		t.cur.maxAi = Math.max(t.cur.maxAi, ms);
	}

	/** Mittlere Zeichenzeit der Assistent-Spalte in dieser Station (ms; -1 ohne Frames). */
	private double aiMean() {
		return cur == null || cur.aiFrames == 0 ? -1 : cur.sumAi / cur.aiFrames;
	}

	/** Aus DashboardScreen: Dauer unseres Zeichnens dieses Frames. */
	static void frame(long buildNanos) {
		SelfTest t = current;
		if (t == null) return;
		long now = System.nanoTime();
		if (t.phase == Phase.SETTLE && t.cur != null && t.lastFrame != 0) {
			double interval = (now - t.lastFrame) / 1e6, build = buildNanos / 1e6;
			Result r = t.cur;
			r.frames++;
			r.sumInterval += interval;
			r.maxInterval = Math.max(r.maxInterval, interval);
			r.sumBuild += build;
			r.maxBuild = Math.max(r.maxBuild, build);
		}
		t.lastFrame = now;
	}

	private void step(Minecraft mc) {
		if (phase == Phase.DONE) return;
		if (abort != null) {
			finish(mc);
			return;
		}
		boolean onScreen = mc.gui.screen() instanceof DashboardScreen;
		long now = System.nanoTime();
		switch (phase) {
			case WAIT_DATA -> {
				if (ShardDb.state() == ShardDb.State.FAILED) {
					abort = "shard data failed to load: " + ShardDb.error();
					return;
				}
				ShardData d = ShardDb.get();
				if (d != null && onScreen) {
					dataWaitMillis = (now - started) / 1_000_000;
					buildTour(d);
					phase = Phase.ACTION;
				} else if (now - started > DATA_TIMEOUT) {
					abort = "timeout waiting for shard data / dashboard";
				}
			}
			case ACTION -> {
				boolean nextNeedsDash = index + 1 < stations.size() && stations.get(index + 1).dashboard;
				if (!onScreen && nextNeedsDash && (index < 0 || stations.get(index).dashboard)) {
					abort = "dashboard was closed (or switched off after an error) at station " + (index + 1);
					return;
				}
				index++;
				if (index >= stations.size()) {
					finish(mc);
					return;
				}
				Station st = stations.get(index);
				cur = new Result(st.name);
				cur.guardBefore = Guard.failures().size();
				results.add(cur);
				try {
					st.action.accept(mc.gui.screen() instanceof DashboardScreen ds ? ds : null);
				} catch (RuntimeException e) {
					note("action failed: " + e.getMessage());
					SkyAttribute.LOG.warn("SkyAttribute: self-test action failed at " + st.name, e);
				}
				phase = Phase.SETTLE;
				phaseStart = now;
				lastFrame = 0;
				waited = false;
				readyAt = 0;
			}
			case SETTLE -> {
				Station st = stations.get(index);
				if (!onScreen && st.dashboard) {
					abort = "dashboard was closed (or switched off after an error) at station " + (index + 1);
					return;
				}
				long el = now - phaseStart;
				boolean minDone = (!st.dashboard || cur.frames >= MIN_FRAMES) && el >= st.minNanos;
				boolean ready = minDone && st.ready.getAsBoolean();
				// hat die Station auf etwas gewartet (Antwort, Rechnung), kurz nachlaufen lassen (Scrollen, Einblenden),
				// damit das Bild zeigt, was man sieht, und nicht den Moment, in dem die Antwort ankommt
				if (minDone && !ready) waited = true;
				if (ready && waited) {
					if (readyAt == 0) readyAt = now;
					if (now - readyAt < AFTER_WAIT_NANOS) ready = false;
				}
				if (!ready && el > TIMEOUT_NANOS) {
					note("timeout (not ready after 75 s)");
					ready = true;
				}
				if (ready) {
					if (st.check != null) {
						String c;
						try {
							c = st.check.get();
						} catch (RuntimeException e) {
							c = "FAIL check threw " + e;
						}
						note("CHECK " + c);
						if (c.startsWith("ok")) checksOk++;
						else checksFailed++;
					}
					shoot(mc, String.format(java.util.Locale.ROOT, "%02d.png", index + 1));
					phase = Phase.ACTION;
				}
			}
			default -> {}
		}
	}

	private void shoot(Minecraft mc, String name) {
		Path f = dir.resolve(name);
		cur.shot = name;
		try {
			var target = mc.gameRenderer.mainRenderTarget();
			int down = target.width > 2200 && target.width % 2 == 0 && target.height % 2 == 0 ? 2 : 1;
			shotsPending.incrementAndGet();
			Screenshot.takeScreenshot(target, down, (NativeImage img) -> Util.ioPool().execute(() -> {
				try (img) {
					img.writeToFile(f.toFile());
				} catch (Exception e) {
					SkyAttribute.LOG.warn("SkyAttribute: self-test screenshot failed", e);
				} finally {
					shotsPending.decrementAndGet();
				}
			}));
		} catch (RuntimeException e) {
			shotsPending.decrementAndGet();
			cur.shot = "failed";
			note("screenshot failed: " + e.getMessage());
		}
	}

	// ------------------------------------------------------------------ Abschluss

	private void finish(Minecraft mc) {
		if (phase == Phase.DONE) return;
		phase = Phase.DONE;
		current = null;
		List<String> lines = new ArrayList<>();
		try {
			report(mc, lines);
		} catch (Throwable e) {
			lines.add("report failed: " + e);
			SkyAttribute.LOG.error("SkyAttribute: self-test report failed", e);
		}
		exitSandbox();
		Map<String, String> after = hashRealFiles();
		lines.add("");
		lines.add("== Sandbox");
		lines.add("real files checked: " + realHashes.size() + ", unchanged: " + (after.equals(realHashes) ? "YES" : "NO"));
		if (!after.equals(realHashes)) {
			for (String k : new TreeSet<>(realHashes.keySet())) if (!realHashes.get(k).equals(after.get(k))) lines.add("  changed/missing: " + k);
			for (String k : after.keySet()) if (!realHashes.containsKey(k)) lines.add("  new: " + k);
		}
		String dump;
		try {
			dump = WorldDump.write(mc);
		} catch (Exception e) {
			dump = "failed: " + e.getMessage();
		}
		lines.add("");
		lines.add("== World dump");
		lines.add("file: " + dump);
		try {
			Files.write(dir.resolve("report.txt"), lines, StandardCharsets.UTF_8);
		} catch (IOException e) {
			SkyAttribute.LOG.error("SkyAttribute: self-test report could not be written", e);
		}
		if (mc.gui.screen() instanceof DashboardScreen) mc.gui.setScreen(null);
		if (mc.gui.hud != null) {
			mc.gui.hud.getChat().addClientSystemMessage(Component.literal("SkyAttribute self-test: " + dir.getFileName()
					+ (abort != null ? " (stopped early)" : "")));
		}
	}

	private void report(Minecraft mc, List<String> l) {
		ShardData d = ShardDb.get();
		var win = mc.getWindow();
		l.add("# SkyAttribute self-test");
		l.add("mod " + FabricLoader.getInstance().getModContainer(SkyAttribute.MOD_ID).map(m -> m.getMetadata().getVersion().getFriendlyString()).orElse("?")
				+ ", minecraft " + SharedConstants.getCurrentVersion().name() + ", java " + Runtime.version());
		l.add("result: " + (abort == null ? "complete" : "STOPPED: " + abort));
		l.add("checks: " + checksOk + " ok, " + checksFailed + " failed");
		l.add("stations: " + results.size() + " of " + stations.size() + ", duration " + (System.nanoTime() - started) / 1_000_000_000L + " s");
		l.add("window " + win.getWidth() + "x" + win.getHeight() + " (framebuffer), gui scale " + win.getGuiScale()
				+ ", fps limit " + mc.options.framerateLimit().get() + ", vsync " + mc.options.enableVsync().get());
		l.add("in world: " + (mc.level != null) + ", server: " + (mc.getCurrentServer() != null ? "multiplayer" : mc.hasSingleplayerServer() ? "singleplayer" : "none"));
		l.add("");
		l.add("== Data");
		l.add("shard data: " + ShardDb.state() + (d != null ? ", " + d.size() + " shards, " + d.recipes().size() + " recipes" : "")
				+ ", load " + ShardDb.loadMillis() + " ms, waited " + dataWaitMillis + " ms after start");
		int[] sk = ShardIcon.stats();
		l.add("head skins: requested " + sk[0] + ", ready " + sk[1] + ", failed/missing " + sk[2]);
		l.add("");
		l.add("== Stations (frame = time between frames, build = our UI work per frame; ms mean / max)");
		l.add(String.format(java.util.Locale.ROOT, "%-3s %-52s %6s %8s %8s %8s %8s %8s %8s %8s %8s  %-7s %s", "#", "station", "frames", "frame", "max", "build",
				"max", "hud", "hudmax", "ai", "aimax", "shot", "notes"));
		for (int i = 0; i < results.size(); i++) {
			Result r = results.get(i);
			int n = Math.max(1, r.frames);
			List<String> f = Guard.failures();
			int end = Math.min(f.size(), i + 1 < results.size() ? results.get(i + 1).guardBefore : f.size());
			String guards = end > r.guardBefore ? " GUARD: " + String.join(" | ", f.subList(r.guardBefore, end)) : "";
			String hud = r.hudFrames == 0 ? String.format(java.util.Locale.ROOT, "%8s %8s", "-", "-")
					: String.format(java.util.Locale.ROOT, "%8.3f %8.3f", r.sumHud / r.hudFrames, r.maxHud);
			String ai = r.aiFrames == 0 ? String.format(java.util.Locale.ROOT, "%8s %8s", "-", "-")
					: String.format(java.util.Locale.ROOT, "%8.3f %8.3f", r.sumAi / r.aiFrames, r.maxAi);
			l.add(String.format(java.util.Locale.ROOT, "%-3d %-52s %6d %8.2f %8.2f %8.3f %8.3f %s %s  %-7s %s%s", i + 1, r.name, Math.max(r.frames,
					r.hudFrames), r.sumInterval / n, r.maxInterval, r.sumBuild / n, r.maxBuild, hud, ai, r.shot, r.note, guards));
		}
		l.add("");
		l.add("== Guard (caught errors since start of the game; parts switched off until restart)");
		List<String> all = Guard.failures();
		if (all.isEmpty()) l.add("none");
		for (int i = 0; i < all.size(); i++) l.add((i < guardStart ? "(before test) " : "") + all.get(i));
		l.add("");
		l.add("== Mixins");
		l.add("PlayerTabOverlayAccessor: " + (mc.gui.hud != null && (Object) mc.gui.hud.getTabList() instanceof PlayerTabOverlayAccessor));
		l.add("FontAccessor: " + ((Object) mc.font instanceof FontAccessor));
		l.add("HudTitleMixin: " + (mc.gui.hud != null && (Object) mc.gui.hud instanceof MixinMarker));
		l.add("");
		l.add("== Commands");
		var conn = mc.getConnection();
		if (conn != null) {
			// #mc<26.4
			var root = conn.getCommands().getRoot();
			l.add("server tree has /" + SkyAttributeCommands.ALIAS + ": " + (root.getChild(SkyAttributeCommands.ALIAS) != null)
					+ ", /skyattribute: " + (root.getChild("skyattribute") != null) + " (note: Fabric may add client commands to this tree)");
			// #end
			//#mc26.4 l.add("not asked, this Minecraft keeps the server's commands to itself");
		} else {
			l.add("no connection");
		}
		l.add("");
		l.add("== Font (characters without a glyph in the default font)");
		l.add(missingGlyphs(mc, d));
		l.add("");
		l.add("screenshots still writing at report time: " + shotsPending.get());
	}

	/** Annahme (am Quelltext von FontSet geprüft): ein fehlendes Zeichen liefert dieselbe GlyphInfo wie ein sicher fehlendes. */
	private static String missingGlyphs(Minecraft mc, ShardData d) {
		try {
			var src = ((FontAccessor) mc.font).skyattribute$provider().glyphs(FontDescription.DEFAULT);
			var missing = src.getGlyph(0x10FFFD).info();
			TreeSet<Integer> cps = new TreeSet<>();
			Consumer<String> addAll = s -> {
				if (s != null) s.codePoints().filter(c -> c > 0x7E).forEach(cps::add);
			};
			addAll.accept(UI_CHARS);
			if (d != null) {
				for (Shard s : d.all()) {
					addAll.accept(s.name());
					addAll.accept(s.attributeName());
					addAll.accept(s.effectText());
					for (Effect e : s.effects()) {
						addAll.accept(e.stat());
						addAll.accept(e.condition());
					}
					for (Source so : s.sources()) {
						addAll.accept(so.island());
						addAll.accept(so.location());
						addAll.accept(so.condition());
					}
				}
			}
			StringBuilder sb = new StringBuilder();
			int bad = 0;
			for (int cp : cps) {
				if (src.getGlyph(cp).info() == missing) {
					bad++;
					sb.append(String.format(java.util.Locale.ROOT, " U+%04X(%s)", cp, new String(Character.toChars(cp))));
				}
			}
			return "checked " + cps.size() + " non-ASCII characters, missing " + bad + (bad > 0 ? ":" + sb : "");
		} catch (Throwable t) {
			return "check failed: " + t;
		}
	}

	// ------------------------------------------------------------------ Anzeige

	/** Kleine Anzeige "Self-test 12/60" oben links (aus DashboardScreen, in GUI-Pixeln). */
	static void overlay(GuiGraphicsExtractor g) {
		SelfTest t = current;
		if (t == null) return;
		String s = t.phase == Phase.WAIT_DATA ? "Self-test: loading data… (Esc stops)"
				: "Self-test " + Math.max(1, t.index + 1) + "/" + t.stations.size() + " (Esc stops)";
		var font = Minecraft.getInstance().font;
		int w = font.width(s) + 8;
		g.fill(2, 2, 2 + w, 15, 0xC0000000);
		g.text(font, s, 6, 5, 0xFFFFFFFF, false);
	}
}
