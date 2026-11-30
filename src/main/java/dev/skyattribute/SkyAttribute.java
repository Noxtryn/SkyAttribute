package dev.skyattribute;

import dev.skyattribute.command.SkyAttributeCommands;
import dev.skyattribute.config.Settings;
import dev.skyattribute.data.ShardDb;
import dev.skyattribute.dump.ContainerDump;
import dev.skyattribute.gui.DashboardPage;
import dev.skyattribute.gui.DashboardScreen;
import dev.skyattribute.input.SkyAttributeKeys;
import dev.skyattribute.ui.Palette;
import dev.skyattribute.util.Guard;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Einziger Einstiegspunkt der Mod (Client). */
public final class SkyAttribute implements ClientModInitializer {
	public static final String MOD_ID = "skyattribute";
	public static final Logger LOG = LoggerFactory.getLogger("SkyAttribute");

	/** Von Befehlen gesetzt: öffnet im nächsten Tick, wenn der Chat zu ist. */
	private static boolean openNextTick;
	private static DashboardPage openPage;
	private static String openArg;
	private static String openAsk;
	private static final java.util.List<Runnable> NEXT_TICK = new java.util.ArrayList<>();

	/** Im nächsten Tick ausführen (z. B. nach einem Befehl, wenn der Chat zu ist). */
	public static void nextTick(Runnable r) {
		synchronized (NEXT_TICK) {
			NEXT_TICK.add(r);
		}
	}

	@Override
	public void onInitializeClient() {
		long initStart = System.nanoTime(); // Einfluss auf den Spielstart (Endphase): steht im Log
		Settings.load();
		// Shard-Daten werden NICHT hier geladen, sondern beim ersten Bedarf im Hintergrund (ShardDb.request)
		ShardDb.logger(LOG::info, t -> LOG.error("SkyAttribute: shard data failed to load", t));
		dev.skyattribute.fusion.FusionService.logger(t -> LOG.error("SkyAttribute: fusion calculation failed", t));
		Palette.rebuild();
		Settings.onChange(Palette::rebuild);
		SkyAttributeKeys.register();
		SkyAttributeCommands.register();
		ContainerDump.register();
		dev.skyattribute.record.Recorder.register();
		dev.skyattribute.read.GameReader.register();
		dev.skyattribute.read.ReadToast.register();
		dev.skyattribute.gui.hud.HudRenderer.register();
		dev.skyattribute.gui.fusion.FusionHelper.register();

		ClientTickEvents.END_CLIENT_TICK.register(mc -> Guard.run("tick", () -> {
			if (openNextTick) {
				openNextTick = false;
				if (!Guard.disabled(DashboardScreen.GUARD)) {
					DashboardScreen s = new DashboardScreen(openPage, openArg);
					if (openAsk != null) s.ask(openAsk);
					openAsk = null;
					mc.gui.setScreen(s);
				}
			}
			java.util.List<Runnable> run;
			synchronized (NEXT_TICK) {
				run = new java.util.ArrayList<>(NEXT_TICK);
				NEXT_TICK.clear();
			}
			for (Runnable r : run) Guard.run("next-tick", r);
			SkyAttributeKeys.tick(mc);
			dev.skyattribute.gui.SelfTest.tick(mc);
			AutoTest.tick(mc);
			dev.skyattribute.read.GameReader.tick(mc);
			dev.skyattribute.gui.hud.HudState.tick(mc);
			dev.skyattribute.gui.guide.GuideRuntime.tick(mc);
			dev.skyattribute.gui.fusion.FusionHelper.tick(mc);
		}));
		LOG.info("SkyAttribute: client init {} ms", (System.nanoTime() - initStart) / 1_000_000);
	}

	/** Öffnet das Dashboard im nächsten Tick und stellt dem Assistenten die Frage (Befehl /skyattribute ask). */
	public static void requestAsk(String text) {
		openAsk = text;
		requestOpen(null, null);
	}

	/** Öffnet das Dashboard im nächsten Tick ({@code page} null = Startseite nach Einstellung). */
	public static void requestOpen(DashboardPage page) {
		requestOpen(page, null);
	}

	/** Wie {@link #requestOpen(DashboardPage)}, mit Argument (z. B. Shard-ID). */
	public static void requestOpen(DashboardPage page, String arg) {
		openArg = arg;
		openPage = page;
		openNextTick = true;
	}

	public static void openDashboard(Minecraft mc, DashboardPage page) {
		if (Guard.disabled(DashboardScreen.GUARD)) return;
		mc.gui.setScreen(new DashboardScreen(page));
	}
}
