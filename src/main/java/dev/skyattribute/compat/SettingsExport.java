package dev.skyattribute.compat;

import dev.skyattribute.config.Settings;
import dev.skyattribute.gui.CloudRuntime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * SkyAttribute's settings for SkyGlass (redesign R2, 30.11.2026): SkyGlass asks {@link SkyGlassBridge} for "settings" and shows these
 * entries in AI Tools › SkyAttribute in its own style; after every change it calls "settings-saved" and SkyAttribute saves. Only Java types
 * cross: per entry a map with id, page, group, label, hint, kind (toggle, slider, choice, button), min/max/step, options, get, set, run.
 * Choices go as the option's text. The look (theme, accent, effects) is not here: with SkyGlass it comes from SkyGlass itself.
 */
public final class SettingsExport {
	private SettingsExport() {}

	/** The live settings, each entry with its default value ("default"; SkyGlass and the search use it for "Reset"). */
	public static List<Map<String, Object>> list() {
		List<Map<String, Object>> out = list(Settings.get());
		Map<String, Object> defaults = new java.util.HashMap<>();
		for (Map<String, Object> d : list(new Settings())) defaults.put((String) d.get("id"), ((Supplier<?>) d.get("get")).get());
		for (Map<String, Object> e : out) {
			Object d = defaults.get(e.get("id"));
			if (d != null) e.put("default", d);
		}
		return out;
	}

	/** The entries bound to {@code s} (the live settings, or fresh ones for the defaults). */
	static List<Map<String, Object>> list(Settings s) {
		List<Map<String, Object>> out = new ArrayList<>();

		String page = "General";
		out.add(toggle("expertMode", page, "Dashboard", "Expert mode", "Every page and every setting in the dashboard", () -> s.expertMode, v -> s.expertMode = v));
		out.add(toggle("rememberLastPage", page, "Dashboard", "Remember last page", "Open the dashboard where you left it", () -> s.rememberLastPage,
				v -> s.rememberLastPage = v));
		out.add(choice("size", page, "Dashboard", "Size", "Scales the whole dashboard in whole screen pixels", new String[] {"Small", "Normal", "Large"},
				new String[] {Settings.SIZE_SMALL, Settings.SIZE_NORMAL, Settings.SIZE_LARGE}, () -> s.size, v -> s.size = v));
		out.add(toggle("sidebarExpanded", page, "Dashboard", "Sidebar labels", "Page names next to the icons", () -> s.sidebarExpanded,
				v -> s.sidebarExpanded = v));
		out.add(toggle("assistantOpen", page, "Dashboard", "Assistant column", "The chat on the right of the dashboard", () -> s.assistantOpen,
				v -> s.assistantOpen = v));
		out.add(choice("backdrop", page, "Dashboard", "Background", "Behind the dashboard", new String[] {"Dim", "Blur"},
				new String[] {Settings.BACKDROP_DIM, Settings.BACKDROP_BLUR}, () -> s.backdrop, v -> s.backdrop = v));
		out.add(toggle("readToasts", page, "Reading", "Notice when a menu is read", "Small text top right", () -> s.readToasts, v -> s.readToasts = v));

		page = "Fusion";
		out.add(toggle("fusionPanel", page, "In the fusion menu", "Helper panel", "Next fusion, progress and what is missing, next to the menu",
				() -> s.fusionPanel, v -> s.fusionPanel = v));
		out.add(toggle("fusionMarks", page, "In the fusion menu", "Mark the next slot", "Only when the menu is recognised for sure", () -> s.fusionMarks,
				v -> s.fusionMarks = v));
		out.add(toggle("fusionGuardResult", page, "In the fusion menu", "Hold back wrong results", "Shift-click goes through", () -> s.fusionGuardResult,
				v -> s.fusionGuardResult = v));
		out.add(toggle("fusionLockTarget", page, "In the fusion menu", "Lock at the target", "Shift-click lets one through", () -> s.fusionLockTarget,
				v -> s.fusionLockTarget = v));
		out.add(toggle("fusionTitles", page, "Notices", "Titles", "STEP DONE small, PLAN FUSED big", () -> s.fusionTitles, v -> s.fusionTitles = v));
		out.add(toggle("fusionHint", page, "Notices", "Ready notice", "\"You can fuse 12 × Newt\", once per step", () -> s.fusionHint, v -> s.fusionHint = v));

		page = "HUD";
		out.add(toggle("hudEnabled", page, "Card", "HUD", "Shown in SkyBlock when your pinned goals need something", () -> s.hudEnabled, v -> s.hudEnabled = v));
		out.add(choice("hudSize", page, "Card", "Size", null, new String[] {"Small", "Normal", "Large"},
				new String[] {Settings.SIZE_SMALL, Settings.SIZE_NORMAL, Settings.SIZE_LARGE}, () -> s.hudSize, v -> s.hudSize = v));
		out.add(slider("hudOpacity", page, "Card", "Opacity", "Background of the card", 0.2, 1, 0.05, () -> s.hudOpacity, v -> s.hudOpacity = v));
		out.add(choice("hudDensity", page, "Card", "Density", "Detailed adds place, rate and time left", new String[] {"Compact", "Detailed"},
				new String[] {"compact", "detailed"}, () -> s.hudDetailed ? "detailed" : "compact", v -> s.hudDetailed = "detailed".equals(v)));
		out.add(slider("hudRows", page, "Card", "Rows", "More become \"+3 more\"", 1, 10, 1, () -> (double) s.hudRows, v -> s.hudRows = (int) Math.round(v)));
		out.add(toggle("hudShowRate", page, "What it shows", "Rate", "Shards per hour", () -> s.hudShowRate, v -> s.hudShowRate = v));
		out.add(toggle("hudShowTime", page, "What it shows", "Time left", null, () -> s.hudShowTime, v -> s.hudShowTime = v));
		out.add(toggle("hudShowPlace", page, "What it shows", "Kind and place", "e.g. Trap · Murkwater Depths", () -> s.hudShowPlace, v -> s.hudShowPlace = v));
		out.add(toggle("hudShowNext", page, "What it shows", "Next", "Where to go when nothing is left here", () -> s.hudShowNext, v -> s.hudShowNext = v));
		out.add(toggle("hudShowActions", page, "What it shows", "Fuse and syphon", "A line when you can do it right now", () -> s.hudShowActions,
				v -> s.hudShowActions = v));
		out.add(toggle("hudTraps", page, "What it shows", "Traps", "On the island where your traps lie", () -> s.hudTraps, v -> s.hudTraps = v));
		out.add(toggle("hudSession", page, "What it shows", "Session", "Shards caught this session (detailed only)", () -> s.hudSession, v -> s.hudSession = v));
		out.add(toggle("hudInMenus", page, "When", "In menus", "Chat always keeps it", () -> s.hudInMenus, v -> s.hudInMenus = v));
		out.add(toggle("hudTitles", page, "When", "Titles", "\"REGION DONE\" and \"GOAL DONE\"", () -> s.hudTitles, v -> s.hudTitles = v));
		out.add(toggle("hudSound", page, "When", "Sound", "A quiet chime with the titles", () -> s.hudSound, v -> s.hudSound = v));
		out.add(choice("trapTitle", page, "When", "Trap title", "\"TRAP FULL\". Auto = on, unless SkyGlass has its own", new String[] {"Auto", "On", "Off"},
				new String[] {Settings.TRAP_TITLE_AUTO, Settings.TRAP_TITLE_ON, Settings.TRAP_TITLE_OFF}, () -> s.trapTitle, v -> s.trapTitle = v));

		page = "Guide";
		out.add(choice("guideMode", page, "Way to shards", "Way", "Walk: on the ground. Teleport: through free space (AOTE)", new String[] {"Walk", "Teleport"},
				new String[] {Settings.GUIDE_WALK, Settings.GUIDE_TELEPORT}, () -> s.guideMode, v -> s.guideMode = v));
		out.add(toggle("guideMarks", page, "Way to shards", "Mark target mobs", "Only visible ones, only while the shard is missing", () -> s.guideMarks,
				v -> s.guideMarks = v));
		out.add(toggle("guideLine", page, "Way to shards", "Line in the game", "Otherwise only an arrow and the distance", () -> s.guideLine, v -> s.guideLine = v));
		out.add(toggle("guideTraps", page, "Way to shards", "Traps on the way", null, () -> s.guideTraps, v -> s.guideTraps = v));

		page = "Assistant";
		out.add(toggle("claude", page, "Claude", "Claude", "Answers what the rules do not understand (online, after your consent)",
				() -> CloudRuntime.available() && CloudRuntime.ON.equals(s.onlineModel), v -> {
					s.onlineModel = v ? CloudRuntime.ON : CloudRuntime.OFF;
					if (v) CloudRuntime.refresh();
				}));
		out.add(toggle("modelText", page, "Claude", "Claude writes the answer text", "Off: a fixed template (faster, invents nothing)",
				() -> s.modelText, v -> s.modelText = v));
		out.add(choice("assistantLang", page, "Claude", "Language", "Auto answers in the language you write", new String[] {"Auto", "Deutsch", "English"},
				new String[] {"auto", "de", "en"}, () -> s.assistantLang, v -> s.assistantLang = v));
		return out;
	}

	private static volatile long dueAt;

	/**
	 * After every change from SkyGlass (also every step of a slider): save once things are still for 300 ms, on the game thread
	 * (SkyGlass's settings app is open meanwhile, so nothing of the mod has to follow faster).
	 */
	public static void saved() {
		boolean waiting = dueAt != 0;
		dueAt = System.currentTimeMillis() + 300;
		if (waiting) return;
		Thread t = new Thread(() -> {
			try {
				long wait;
				while ((wait = dueAt - System.currentTimeMillis()) > 0) Thread.sleep(wait);
			} catch (InterruptedException e) {
				Thread.currentThread().interrupt();
			}
			dueAt = 0;
			net.minecraft.client.Minecraft.getInstance().execute(Settings::changed);
		}, "settings-save");
		t.setDaemon(true);
		t.start();
	}

	// ------------------------------------------------------------------ entries

	private static Map<String, Object> base(String id, String page, String group, String label, String hint, String kind) {
		Map<String, Object> m = new LinkedHashMap<>();
		m.put("id", id);
		m.put("page", page);
		m.put("group", group);
		m.put("label", label);
		if (hint != null) m.put("hint", hint);
		m.put("kind", kind);
		return m;
	}

	private static Map<String, Object> toggle(String id, String page, String group, String label, String hint, Supplier<Boolean> get, Consumer<Boolean> set) {
		Map<String, Object> m = base(id, page, group, label, hint, "toggle");
		m.put("get", (Supplier<Object>) get::get);
		m.put("set", (Consumer<Object>) v -> set.accept(Boolean.TRUE.equals(v)));
		return m;
	}

	/** A choice: SkyGlass sees the texts, SkyAttribute stores the matching value. */
	private static Map<String, Object> choice(String id, String page, String group, String label, String hint, String[] texts, String[] values,
			Supplier<String> get, Consumer<String> set) {
		Map<String, Object> m = base(id, page, group, label, hint, "choice");
		m.put("options", List.of(texts));
		m.put("get", (Supplier<Object>) () -> {
			String v = get.get();
			for (int i = 0; i < values.length; i++) if (values[i].equals(v)) return texts[i];
			return texts[0];
		});
		m.put("set", (Consumer<Object>) v -> {
			for (int i = 0; i < texts.length; i++) if (texts[i].equals(String.valueOf(v))) set.accept(values[i]);
		});
		return m;
	}

	private static Map<String, Object> slider(String id, String page, String group, String label, String hint, double min, double max, double step,
			Supplier<Double> get, Consumer<Double> set) {
		Map<String, Object> m = base(id, page, group, label, hint, "slider");
		m.put("min", min);
		m.put("max", max);
		m.put("step", step);
		m.put("get", (Supplier<Object>) get::get);
		m.put("set", (Consumer<Object>) v -> {
			if (v instanceof Number n) set.accept(Math.max(min, Math.min(max, n.doubleValue())));
		});
		return m;
	}
}
