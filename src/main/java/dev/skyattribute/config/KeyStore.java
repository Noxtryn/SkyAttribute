package dev.skyattribute.config;

import dev.skyattribute.SkyAttribute;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

/**
 * Der eigene API-Schlüssel des Spielers ("Own key"). Liegt NUR in einer eigenen Datei {@code config/skyattribute/api-key.txt}:
 * nie in settings.json, Logs, Berichten, Lern-Dateien oder im Plan-Code. Fehler beim Lesen/Schreiben werden ohne den
 * Schlüssel geloggt. Anzeige nur verdeckt ({@link #masked}).
 */
public final class KeyStore {
	private static final String FILE = "api-key.txt";
	private static String cached;
	private static boolean loaded;

	private KeyStore() {}

	static Path file() {
		return ModPaths.root().resolve(FILE);
	}

	/** Schlüssel oder "" (keiner). */
	public static synchronized String get() {
		if (!loaded) {
			loaded = true;
			cached = "";
			try {
				Path f = file();
				if (Files.isRegularFile(f)) cached = Files.readString(f, StandardCharsets.UTF_8).trim();
			} catch (IOException e) {
				SkyAttribute.LOG.warn("api key file unreadable ({})", e.getClass().getSimpleName());
			}
		}
		return cached;
	}

	public static boolean has() {
		return !get().isEmpty();
	}

	/** Setzen; leer = Datei löschen. */
	public static synchronized void set(String key) {
		String k = key == null ? "" : key.trim();
		cached = k;
		loaded = true;
		try {
			Path f = file();
			if (k.isEmpty()) {
				Files.deleteIfExists(f);
				return;
			}
			ModPaths.ensure(f.getParent());
			Path tmp = f.resolveSibling(FILE + ".tmp");
			Files.writeString(tmp, k, StandardCharsets.UTF_8);
			Files.move(tmp, f, StandardCopyOption.REPLACE_EXISTING);
		} catch (IOException e) {
			SkyAttribute.LOG.warn("api key could not be saved ({})", e.getClass().getSimpleName());
		}
	}

	/** "••••abcd" oder "" – nie mehr als die letzten vier Zeichen. */
	public static String masked() {
		String k = get();
		if (k.isEmpty()) return "";
		return "••••" + (k.length() > 8 ? k.substring(k.length() - 4) : "");
	}

	/** Tests und Selbsttest: neu laden. */
	public static synchronized void reload() {
		loaded = false;
	}
}
