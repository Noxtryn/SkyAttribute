package dev.skyattribute;

import dev.skyattribute.gui.SelfTest;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.Difficulty;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;

/**
 * Nur mit -Dskyattribute.autotest=true (Gradle-Lauf "runAutotest", Entwicklungs-Client, Offline-Konto, Ordner run/):
 * öffnet bzw. erstellt die flache Testwelt "skyattribute-test" (Kreativ, friedlich), fährt dort den Selbsttest ab und
 * beendet danach das Spiel. Im normalen Spiel passiert hier nichts.
 */
final class AutoTest {
	static final boolean ON = Boolean.getBoolean("skyattribute.autotest");
	private static final String WORLD = "skyattribute-test";
	/** Feste Grenze: 10 Minuten für den Rundgang, beim Dauerlauf zusätzlich seine Minuten (sonst endet er vor seinem Bericht). */
	private static long hardLimitNanos() {
		return (10L + Math.max(0, dev.skyattribute.gui.Soak.minutes())) * 60 * 1_000_000_000L;
	}
	private enum Phase {TITLE, LOADING, IN_WORLD, TESTING, SOAK, STOPPING}
	private static Phase phase = Phase.TITLE;
	private static int ticks;
	private static long startNanos = System.nanoTime();

	private AutoTest() {}

	static void tick(Minecraft mc) {
		if (!ON || phase == Phase.STOPPING) return;
		if (System.nanoTime() - startNanos > hardLimitNanos()) {
			SkyAttribute.LOG.error("SkyAttribute autotest: hard time limit reached");
			stop(mc);
			return;
		}
		ticks++;
		switch (phase) {
			case TITLE -> {
				if (!(mc.gui.screen() instanceof TitleScreen) || ticks < 40) return;
				phase = Phase.LOADING;
				ticks = 0;
				// Minecrafts Tutorial-Hinweis ("Move with W, A, S and D") stört die Bilder
				mc.options.tutorialStep = net.minecraft.client.tutorial.TutorialSteps.NONE;
				// Testfenster ohne Fokus: sonst öffnet Minecraft beim Schließen des Dashboards das Spielmenü (und das HUD ist verdeckt)
				mc.options.pauseOnLostFocus = false;
				// ohne Eingaben gilt das Testfenster nach einer Weile als "AFK" und läuft nur mit 30 FPS: Messwerte wären falsch
				mc.options.inactivityFpsLimit().set(net.minecraft.client.InactivityFpsLimit.MINIMIZED);
				mc.getTutorial().setStep(net.minecraft.client.tutorial.TutorialSteps.NONE);
				try {
					if (mc.getLevelSource().levelExists(WORLD)) {
						mc.createWorldOpenFlows().openWorld(WORLD, () -> mc.gui.setScreen(new TitleScreen()));
					} else {
						LevelSettings ls = new LevelSettings("SkyAttribute test", GameType.CREATIVE,
								new LevelSettings.DifficultySettings(Difficulty.PEACEFUL, false, false), true, WorldDataConfiguration.DEFAULT);
						mc.createWorldOpenFlows().createFreshLevel(WORLD, ls, new WorldOptions(20261128L, false, false),
								WorldPresets::createTestWorldDimensions, new TitleScreen());
					}
				} catch (RuntimeException e) {
					SkyAttribute.LOG.error("SkyAttribute autotest: could not open the test world", e);
					stop(mc);
				}
			}
			case LOADING -> {
				if (mc.player != null && mc.level != null && mc.gui.screen() == null) {
					phase = Phase.IN_WORLD;
					ticks = 0;
				} else if (ticks > 20 * 120) {
					SkyAttribute.LOG.error("SkyAttribute autotest: test world did not load, screen: "
							+ (mc.gui.screen() == null ? "none" : mc.gui.screen().getClass().getName()));
					stop(mc);
				}
			}
			case IN_WORLD -> {
				if (ticks < 60) return; // 3 s in der Welt (Chunks, Skins)
				if (dev.skyattribute.gui.Soak.wanted()) { // Dauerlauf statt Rundgang (gradlew runSoak)
					phase = Phase.SOAK;
					return;
				}
				phase = Phase.TESTING;
				String err = SelfTest.start();
				if (err != null) {
					SkyAttribute.LOG.error("SkyAttribute autotest: self-test did not start: " + err);
					stop(mc);
				}
			}
			case TESTING -> {
				if (!SelfTest.running() && SelfTest.idle()) stop(mc);
			}
			case SOAK -> {
				dev.skyattribute.gui.Soak.tick(mc);
				if (dev.skyattribute.gui.Soak.done()) stop(mc);
			}
			default -> {}
		}
	}

	private static void stop(Minecraft mc) {
		phase = Phase.STOPPING;
		SkyAttribute.LOG.info("SkyAttribute autotest: done, leaving the world and stopping the game");
		try {
			if (mc.level != null) mc.disconnectFromWorld(Component.literal("SkyAttribute autotest done"));
		} catch (RuntimeException e) {
			SkyAttribute.LOG.warn("SkyAttribute autotest: disconnect failed", e);
		}
		mc.stop();
	}
}
