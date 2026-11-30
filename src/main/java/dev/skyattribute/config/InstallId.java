package dev.skyattribute.config;

import dev.skyattribute.SkyAttribute;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.SecureRandom;
import java.util.HexFormat;

/**
 * Zufällige Kennung dieser Installation für die Grenzen der SkyAttribute Cloud ({@code config/skyattribute/install-id.txt}).
 * Enthält nichts über den Spieler (kein Name, keine UUID); wird nur an die Cloud geschickt, und nur nach Einwilligung.
 */
public final class InstallId {
	private static String id;

	private InstallId() {}

	public static synchronized String get() {
		if (id != null) return id;
		Path f = ModPaths.root().resolve("install-id.txt");
		try {
			if (Files.isRegularFile(f)) {
				String s = Files.readString(f, StandardCharsets.UTF_8).trim();
				if (s.matches("[0-9a-f]{32}")) return id = s;
			}
			byte[] b = new byte[16];
			new SecureRandom().nextBytes(b);
			id = HexFormat.of().formatHex(b);
			ModPaths.ensure(f.getParent());
			Files.writeString(f, id, StandardCharsets.UTF_8);
		} catch (IOException e) {
			SkyAttribute.LOG.warn("install id could not be saved ({})", e.getClass().getSimpleName());
			if (id == null) id = "0".repeat(32);
		}
		return id;
	}
}
