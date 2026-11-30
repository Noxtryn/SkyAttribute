package dev.skyattribute.command;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import dev.skyattribute.SkyAttribute;
import dev.skyattribute.data.Shard;
import dev.skyattribute.data.ShardData;
import dev.skyattribute.data.ShardDb;
import dev.skyattribute.data.ShardQuery;
import dev.skyattribute.dump.WorldDump;
import dev.skyattribute.gui.DashboardPage;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.minecraft.network.chat.Component;

import java.util.List;
import java.util.Locale;

import static net.fabricmc.fabric.api.client.command.v2.ClientCommands.argument;
import static net.fabricmc.fabric.api.client.command.v2.ClientCommands.literal;

/**
 * /skyattribute und der Alias /skya: Dashboard, ui (Galerie), dump, shard &lt;name&gt;, ask &lt;text&gt;.
 * Ob der Server selbst einen Befehl "skya" kennt, schreibt /skyattribute dump in die Datei.
 */
public final class SkyAttributeCommands {
	public static final String MAIN = "skyattribute";
	public static final String ALIAS = "skya";

	private SkyAttributeCommands() {}

	public static void register() {
		ClientCommandRegistrationCallback.EVENT.register((dispatcher, registryAccess) -> {
			register(dispatcher, MAIN);
			register(dispatcher, ALIAS);
		});
	}

	/** Vorschläge: Shard-Namen (Daten werden beim ersten Tippen im Hintergrund geladen). */
	private static final SuggestionProvider<FabricClientCommandSource> SHARD_NAMES = (ctx, builder) -> {
		ShardData d = ShardDb.get();
		if (d != null) {
			String typed = builder.getRemaining().toLowerCase(Locale.ROOT);
			for (Shard s : d.all()) {
				if (s.name().toLowerCase(Locale.ROOT).startsWith(typed) || s.id().toLowerCase(Locale.ROOT).startsWith(typed)) {
					builder.suggest(s.name());
				}
			}
		}
		return builder.buildFuture();
	};

	private static void register(CommandDispatcher<FabricClientCommandSource> d, String name) {
		d.register(literal(name)
				.executes(ctx -> {
					SkyAttribute.requestOpen(null);
					return 1;
				})
				.then(literal("ui").executes(ctx -> {
					SkyAttribute.requestOpen(DashboardPage.GALLERY);
					return 1;
				}))
				.then(literal("shard").executes(ctx -> {
					SkyAttribute.requestOpen(DashboardPage.SHARDS);
					return 1;
				}).then(argument("name", StringArgumentType.greedyString()).suggests(SHARD_NAMES).executes(ctx -> {
					String q = StringArgumentType.getString(ctx, "name");
					ShardData data = ShardDb.get();
					String target = q;
					if (data != null) {
						List<Shard> hits = ShardQuery.search(data, q);
						if (hits.isEmpty()) {
							ctx.getSource().sendError(Component.literal("SkyAttribute: no shard matches \"" + q + "\""));
							return 0;
						}
						Shard exact = data.byName(q);
						target = (exact != null ? exact : hits.get(0)).id();
					}
					// Daten noch nicht geladen: die Shard-Seite löst den Namen auf, sobald sie da sind
					SkyAttribute.requestOpen(DashboardPage.SHARD, target);
					return 1;
				})))
				.then(literal("ask").executes(ctx -> {
					SkyAttribute.requestAsk(null);
					return 1;
				}).then(argument("text", StringArgumentType.greedyString()).executes(ctx -> {
					SkyAttribute.requestAsk(StringArgumentType.getString(ctx, "text"));
					return 1;
				})))
				.then(literal("demo").then(literal("region").then(argument("name", StringArgumentType.greedyString()).executes(ctx -> {
					String regionName = StringArgumentType.getString(ctx, "name").trim();
					var mc = net.minecraft.client.Minecraft.getInstance();
					if (!mc.hasSingleplayerServer()) {
						ctx.getSource().sendError(Component.literal("SkyAttribute demo: only in single player"));
						return 0;
					}
					boolean off = regionName.equalsIgnoreCase("off");
					dev.skyattribute.gui.hud.HudState.demo(off ? null : regionName);
					ctx.getSource().sendFeedback(Component.literal("SkyAttribute demo region: " + (off ? "off" : regionName)));
					return 1;
				}))).then(argument("menu", StringArgumentType.word())
						.suggests((c, sb) -> {
							dev.skyattribute.read.DemoMenus.kinds().forEach(sb::suggest);
							return sb.buildFuture();
						})
						.executes(ctx -> {
							String kind = StringArgumentType.getString(ctx, "menu");
							var src = ctx.getSource();
							SkyAttribute.nextTick(() -> {
								String err = dev.skyattribute.read.DemoMenus.open(kind);
								if (err != null) src.sendError(Component.literal("SkyAttribute demo: " + err));
							});
							return 1;
						})))
				.then(literal("selftest").executes(ctx -> {
					String err = dev.skyattribute.gui.SelfTest.start();
					if (err != null) {
						ctx.getSource().sendError(Component.literal("SkyAttribute self-test: " + err));
						return 0;
					}
					return 1;
				}))
				.then(literal("record").executes(ctx -> {
					try {
						boolean was = dev.skyattribute.record.Recorder.running();
						String f = dev.skyattribute.record.Recorder.toggle();
						ctx.getSource().sendFeedback(Component.literal("SkyAttribute record " + (was ? "stopped: " : "started: ") + f));
						return 1;
					} catch (Exception e) {
						dev.skyattribute.SkyAttribute.LOG.warn("SkyAttribute: record failed", e);
						ctx.getSource().sendError(Component.literal("SkyAttribute record failed (see log)"));
						return 0;
					}
				}))
				.then(literal("dump").executes(ctx -> {
					FabricClientCommandSource src = ctx.getSource();
					try {
						String fileName = WorldDump.write(src.getClient());
						src.sendFeedback(Component.literal("SkyAttribute: " + fileName));
					} catch (Throwable e) {
						SkyAttribute.LOG.warn("Dump fehlgeschlagen", e);
						src.sendError(Component.literal("SkyAttribute: Dump fehlgeschlagen (siehe Log)"));
					}
					return 1;
				})));
	}
}
