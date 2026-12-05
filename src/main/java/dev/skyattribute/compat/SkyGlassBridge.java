package dev.skyattribute.compat;

import dev.skyattribute.config.ModPaths;
import dev.skyattribute.gui.DashboardPage;
import dev.skyattribute.gui.DashboardScreen;
import java.util.function.Function;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.gui.screens.Screen;

/**
 * The bridge to SkyGlass (AI Tools, 30.11.2026): SkyGlass finds this class through the entrypoint "skyglass" in fabric.mod.json and
 * knows nothing else of SkyAttribute. Only Java types cross it, so neither mod needs the other to build or run:
 * <ul>
 * <li>a {@link Screen} (the screen to go back to): returns the dashboard (Home) that returns there when closed</li>
 * <li>"name" / "version": the mod's name and version</li>
 * <li>"chats": the folder of the saved chats (format "skyglass-chat", {@code chat.ChatLog})</li>
 * <li>"context": a few lines for SkyGlass AI (AI 5): the active shard goals - never names or the inventory</li>
 * <li>SkyAttribute as a tool of SkyGlass AI ({@link dev.skyattribute.assistant.ToolTalk}, {@link dev.skyattribute.gui.AiBridge},
 * 30.11.2026): "ask" = true (it can be asked), "ask-begin" (a new question), "ask:&lt;one sentence&gt;" = a
 * {@code CompletableFuture} of a map with "text" (the rules' answer) and "proposed" (a change that waits, "" when none) - worked out
 * off the client thread -, "ask-pending" (that change in words), "ask-apply" / "ask-undo" (the player's click in SkyGlass - never the
 * model) = what was done. Called on the client thread.</li>
 * <li>5.12.2026, SkyGlass's shard list beside the Hunting Box: a map {"screen": the screen to go back to (may be missing), "ask": a
 * question, "shard": a shard's name} returns the dashboard on that shard's page that asks its AI the question as soon as it is open;
 * "shard-needs" = every shard with level, count and how many to the next level and to level 10 ({@link ShardNeedsExport}), null while
 * the shard data loads; "token:&lt;32 hex&gt;" = SkyGlass's sign-in at the service, sent along with SkyAttribute's questions ("token:"
 * takes it back).</li>
 * </ul>
 * Anything else returns null.
 */
public final class SkyGlassBridge implements Function<Object, Object> {
	@Override
	public Object apply(Object in) {
		if (in instanceof Screen parent) return new DashboardScreen(DashboardPage.HOME).parent(parent);
		if (in instanceof java.util.Map<?, ?> m) return open(m);
		if (!(in instanceof String s)) return null;
		if (s.startsWith("ask:")) return dev.skyattribute.gui.AiBridge.ask(s.substring(4));
		if (s.startsWith("token:")) { // 5.12.2026: SkyGlass's sign-in for the service ("" = none): no guest's questions then
			dev.skyattribute.assistant.llm.CloudClient.bearer(s.substring(6));
			return Boolean.TRUE;
		}
		return switch (s) {
			case "ask" -> {
				dev.skyattribute.gui.AiBridge.ready();
				yield Boolean.TRUE;
			}
			case "ask-begin" -> {
				dev.skyattribute.gui.AiBridge.begin();
				yield Boolean.TRUE;
			}
			case "ask-pending" -> dev.skyattribute.gui.AiBridge.pending();
			case "ask-apply" -> dev.skyattribute.gui.AiBridge.apply();
			case "ask-undo" -> dev.skyattribute.gui.AiBridge.undo();
			case "name" -> "SkyAttribute";
			case "version" -> FabricLoader.getInstance().getModContainer("skyattribute").map(c -> c.getMetadata().getVersion().getFriendlyString()).orElse("");
			case "chats" -> ModPaths.root().resolve("chats").toString();
			case "context" -> context();
			case "shard-needs" -> ShardNeedsExport.list();
			case "settings" -> SettingsExport.list();
			case "settings-saved" -> {
				SettingsExport.saved();
				yield Boolean.TRUE;
			}
			default -> null;
		};
	}

	/** The dashboard on the shard's page (Home without one) with the question waiting for its AI. */
	static Screen open(java.util.Map<?, ?> m) {
		Screen parent = m.get("screen") instanceof Screen p ? p : null;
		String ask = m.get("ask") instanceof String a && !a.isBlank() ? a.strip() : null;
		String shard = m.get("shard") instanceof String n && !n.isBlank() ? n.strip() : null;
		String target = shard;
		var data = dev.skyattribute.data.ShardDb.get();
		if (data != null && shard != null) { // the id when the data is there; else the page finds the name once it has loaded
			var s = dev.skyattribute.read.ShardItemReader.byName(data, shard);
			if (s != null) target = s.id();
		}
		DashboardScreen screen = target != null ? new DashboardScreen(DashboardPage.SHARD, target) : new DashboardScreen(DashboardPage.HOME);
		screen.parent(parent);
		if (ask != null) screen.ask(ask);
		return screen;
	}

	/** At most about 600 characters; empty when no goal is set or the shard data is not loaded yet. */
	static String context() {
		try {
			var data = dev.skyattribute.data.ShardDb.get();
			if (data == null) return "";
			java.util.List<String> goals = new java.util.ArrayList<>();
			for (var g : dev.skyattribute.config.PlanStore.active().activeGoals()) goals.add(g.label(data));
			if (goals.isEmpty()) return "";
			String s = "SkyAttribute (attribute shards): goals " + String.join(", ", goals) + ".";
			return s.length() > 600 ? s.substring(0, 599) + "…" : s;
		} catch (RuntimeException e) {
			return "";
		}
	}
}
