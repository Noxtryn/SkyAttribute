package dev.skyattribute.record;

import dev.skyattribute.SkyAttribute;
import dev.skyattribute.config.ModPaths;
import dev.skyattribute.config.Settings;
import dev.skyattribute.dump.TextFormat;
import dev.skyattribute.util.Guard;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;

/**
 * /skyattribute record: schreibt Server-Nachrichten (Chat-Zeilen des Systems, Action Bar), Titel/Untertitel und die Titel
 * geöffneter Menüs roh mit Uhrzeit nach config/skyattribute/records/. Nur lesen, nichts verändern. Chat anderer Spieler
 * (signierte Nachrichten) wird bewusst NICHT mitgeschrieben. Ein roter Punkt oben rechts zeigt, dass er läuft.
 */
public final class Recorder {
	private static final String GUARD = "record";
	private static final DateTimeFormatter STAMP = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss");
	private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm:ss.SSS");
	private static BufferedWriter out;
	private static Path file;
	private static int lines;

	private Recorder() {}

	public static void register() {
		ClientReceiveMessageEvents.GAME.register((message, overlay) -> write(overlay ? "actionbar" : "chat", message));
		ScreenEvents.AFTER_INIT.register((mc, screen, w, h) -> {
			if (out != null && screen instanceof AbstractContainerScreen<?>) write("menu", screen.getTitle());
		});
		HudElementRegistry.addLast(Identifier.fromNamespaceAndPath(SkyAttribute.MOD_ID, "record_dot"), (g, delta) -> {
			if (out == null) return;
			Guard.run(GUARD + "-hud", () -> {
				int w = g.guiWidth();
				// kleiner roter Punkt (5×5, Ecken weg) oben rechts
				g.fill(w - 9, 4, w - 4, 9, 0xE0E04040);
				g.fill(w - 9, 4, w - 8, 5, 0);
			});
		});
	}

	public static boolean running() {
		return out != null;
	}

	/** Schaltet um. Gibt den Dateinamen zurück (für die Chatzeile als Antwort auf den Befehl). */
	public static String toggle() throws IOException {
		if (out != null) {
			String name = file.getFileName().toString();
			out.write("# stopped " + LocalTime.now().format(TIME) + ", " + lines + " lines\n");
			out.close();
			out = null;
			return name;
		}
		Path dir = ModPaths.ensure(ModPaths.realRoot().resolve("records"));
		file = dir.resolve("record-" + LocalDateTime.now().format(STAMP) + ".txt");
		out = Files.newBufferedWriter(file, StandardCharsets.UTF_8);
		lines = 0;
		out.write("# SkyAttribute record (" + SkyAttribute.MOD_ID + ")\n");
		out.write("# lines: time [kind] text / fmt (§ codes) / json (full component incl. hover)\n");
		out.write("# kinds: chat (server/system lines), actionbar, title, subtitle, menu (container title)\n\n");
		out.flush();
		return file.getFileName().toString();
	}

	/** Aus dem Hud-Mixin (Titel). */
	public static void title(String kind, Component c) {
		if (out != null) write(kind, c);
	}

	private static void write(String kind, Component c) {
		if (out == null || c == null) return;
		Guard.run(GUARD, () -> {
			try {
				StringBuilder sb = new StringBuilder();
				String t = LocalTime.now().format(TIME);
				sb.append(t).append(" [").append(kind).append("] text: ").append(TextFormat.visible(c.getString())).append('\n');
				sb.append("    fmt: ").append(TextFormat.visible(TextFormat.legacy(c))).append('\n');
				var conn = Minecraft.getInstance().getConnection();
				if (Settings.get().dumpJson && conn != null) sb.append("    json: ").append(TextFormat.json(c, conn.registryAccess())).append('\n');
				out.write(sb.toString());
				out.flush();
				lines++;
			} catch (IOException e) {
				throw new RuntimeException(e);
			}
		});
	}
}
