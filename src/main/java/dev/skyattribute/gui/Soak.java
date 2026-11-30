package dev.skyattribute.gui;

import dev.skyattribute.SkyAttribute;
import dev.skyattribute.config.ModPaths;
import dev.skyattribute.config.PlanStore;
import dev.skyattribute.config.Settings;
import dev.skyattribute.config.StockStore;
import dev.skyattribute.data.ShardData;
import dev.skyattribute.data.ShardDb;
import net.minecraft.client.Minecraft;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Dauerlauf in der Testwelt (gradlew runSoak, Start-Eigenschaft skyattribute.soak=&lt;Minuten&gt;): HUD und Führung laufen, ein Ziel-Mob
 * steht im Bild, der Spieler läuft nicht. Alle 30 s: belegter Speicher und mittlere Frame-Zeit. Am Ende: wächst der Speicher
 * (Mittel der kleinsten Werte, erste gegen letzte fünf Minuten) oder die Frame-Zeit? Bericht unter selftest/soak-&lt;Zeit&gt;.txt.
 * Nur im Einzelspieler (schickt Test-Befehle).
 */
public final class Soak {
	private static int minutes = -1;
	private static long startedAt, lastSample;
	private static boolean running, done;
	private static final List<long[]> SAMPLES = new ArrayList<>(); // {sekunde, heapBytes, frameMeanMicros, frames}
	private static long frameSum, frameCount, lastFrame;

	private Soak() {}

	public static int minutes() {
		if (minutes < 0) {
			try {
				minutes = Integer.parseInt(System.getProperty("skyattribute.soak", "0"));
			} catch (NumberFormatException e) {
				minutes = 0;
			}
		}
		return minutes;
	}

	public static boolean wanted() {
		return minutes() > 0 && !done;
	}

	public static boolean done() {
		return done;
	}

	/** Je Bild (aus GuideRender): Abstand zum letzten Bild. */
	public static void frame() {
		if (!running) return;
		long now = System.nanoTime();
		if (lastFrame > 0) {
			frameSum += now - lastFrame;
			frameCount++;
		}
		lastFrame = now;
	}

	public static void tick(Minecraft mc) {
		if (!wanted() || mc.player == null || !mc.hasSingleplayerServer() || mc.getCurrentServer() != null) return;
		ShardData d = ShardDb.get();
		if (d == null) return; // get() stößt das Laden selbst an
		long now = System.currentTimeMillis();
		if (!running) {
			running = true;
			startedAt = now;
			lastSample = now;
			mc.gui.setScreen(null);
			String glacite = d.byName("Glacite Walker").id();
			PlanStore.active().goals.clear();
			var g = dev.skyattribute.planner.Goal.amount(glacite, 640);
			g.onHud = true;
			PlanStore.active().goals.add(g);
			PlanStore.changed();
			StockStore.get().setCount(glacite, 0, "Soak");
			Settings st = Settings.get();
			st.hudEnabled = true;
			st.guideMarks = true;
			st.guideLine = true;
			Settings.changed();
			dev.skyattribute.gui.hud.HudState.demo("Dwarven Mines");
			mc.player.connection.sendCommand("tp @s ~ ~ ~ -90 15");
			mc.player.connection.sendCommand("summon minecraft:pig ~20 ~ ~4 {NoAI:1b,Silent:1b,Invulnerable:1b}");
			mc.player.connection.sendCommand("summon minecraft:armor_stand ~20 ~1.1 ~4 {CustomName:\"Glacite Walker 100/100❤\",CustomNameVisible:1b,Invisible:1b,Marker:1b,NoGravity:1b}");
			dev.skyattribute.gui.guide.GuideRuntime.showTheWay(glacite);
			SkyAttribute.LOG.info("SkyAttribute soak: {} minutes", minutes());
			return;
		}
		if (now - lastSample >= 30_000) {
			lastSample = now;
			Runtime rt = Runtime.getRuntime();
			long heap = rt.totalMemory() - rt.freeMemory();
			long mean = frameCount == 0 ? 0 : frameSum / frameCount / 1000;
			SAMPLES.add(new long[] {(now - startedAt) / 1000, heap, mean, frameCount});
			frameSum = 0;
			frameCount = 0;
		}
		if (now - startedAt >= minutes() * 60_000L) {
			running = false;
			done = true;
			dev.skyattribute.gui.guide.GuideRuntime.reset();
			write();
		}
	}

	private static void write() {
		List<String> l = new ArrayList<>();
		l.add("# SkyAttribute soak test, " + minutes() + " min, HUD and guide on, one tagged mob in view");
		l.add("second  heap MB  frame mean ms  frames");
		for (long[] s : SAMPLES) l.add(String.format(Locale.ROOT, "%6d  %7.1f  %13.2f  %6d", s[0], s[1] / 1e6, s[2] / 1000.0, s[3]));
		int n = SAMPLES.size(), k = Math.max(1, Math.min(10, n / 3));
		if (n >= 3) {
			double heapFirst = minOf(0, k, 1), heapLast = minOf(n - k, n, 1);
			double frameFirst = avgOf(1, k, 2), frameLast = avgOf(n - k, n, 2); // erstes Muster ohne den Start
			double hg = (heapLast - heapFirst) / Math.max(1, heapFirst), fg = (frameLast - frameFirst) / Math.max(1, frameFirst);
			boolean ok = hg < 0.20 && fg < 0.15;
			l.add(String.format(Locale.ROOT, "heap (smallest of a window): %.1f MB -> %.1f MB (%+.0f %%); frame mean: %.2f ms -> %.2f ms (%+.0f %%)",
					heapFirst / 1e6, heapLast / 1e6, hg * 100, frameFirst / 1000, frameLast / 1000, fg * 100));
			l.add("result: " + (ok ? "ok – nothing grows" : "GROWS – look at the numbers above"));
			l.add(String.format(Locale.ROOT, "guide: search max %.2f ms/tick, draw max %.3f ms, scan max %.3f ms",
					dev.skyattribute.gui.guide.GuideRuntime.searchNanosMax() / 1e6, dev.skyattribute.gui.guide.GuideRender.maxNanos() / 1e6,
					dev.skyattribute.gui.guide.GuideRuntime.scanNanosMax() / 1e6));
		} else l.add("result: too few samples");
		try {
			Path dir = ModPaths.ensure(ModPaths.realRoot().resolve("selftest"));
			Files.writeString(dir.resolve("soak-" + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss")) + ".txt"),
					String.join(System.lineSeparator(), l) + System.lineSeparator(), StandardCharsets.UTF_8);
		} catch (Exception e) {
			SkyAttribute.LOG.warn("SkyAttribute soak: report failed", e);
		}
	}

	private static double minOf(int from, int to, int col) {
		double m = Double.MAX_VALUE;
		for (int i = from; i < to; i++) m = Math.min(m, SAMPLES.get(i)[col]);
		return m;
	}

	private static double avgOf(int from, int to, int col) {
		double s = 0;
		int c = 0;
		for (int i = Math.max(0, from); i < to; i++, c++) s += SAMPLES.get(i)[col];
		return c == 0 ? 0 : s / c;
	}
}
