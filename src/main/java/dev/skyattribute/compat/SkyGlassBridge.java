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
 * </ul>
 * Anything else returns null.
 */
public final class SkyGlassBridge implements Function<Object, Object> {
	@Override
	public Object apply(Object in) {
		if (in instanceof Screen parent) return new DashboardScreen(DashboardPage.HOME).parent(parent);
		if (!(in instanceof String s)) return null;
		return switch (s) {
			case "name" -> "SkyAttribute";
			case "version" -> FabricLoader.getInstance().getModContainer("skyattribute").map(c -> c.getMetadata().getVersion().getFriendlyString()).orElse("");
			case "chats" -> ModPaths.root().resolve("chats").toString();
			case "context" -> context();
			case "settings" -> SettingsExport.list();
			case "settings-saved" -> {
				SettingsExport.saved();
				yield Boolean.TRUE;
			}
			default -> null;
		};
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
