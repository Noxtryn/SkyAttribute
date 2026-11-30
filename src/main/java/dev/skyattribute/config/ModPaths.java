package dev.skyattribute.config;

import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/** Alle Dateien der Mod liegen unter config/skyattribute/. */
public final class ModPaths {
	private static volatile Path override;

	private ModPaths() {}

	/** Echter Ordner, auch während der Sandbox des Selbsttests. */
	public static Path realRoot() {
		return FabricLoader.getInstance().getConfigDir().resolve("skyattribute");
	}

	public static Path root() {
		Path o = override;
		return o != null ? o : realRoot();
	}

	/** Selbsttest: alle Speicher schreiben in {@code dir} statt in den echten Ordner ({@code null} = zurück). */
	public static void override(Path dir) {
		override = dir;
	}

	public static Path dumps() {
		return realRoot().resolve("dumps");
	}

	public static Path ensure(Path dir) throws IOException {
		Files.createDirectories(dir);
		return dir;
	}
}
