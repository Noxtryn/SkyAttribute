package dev.skyattribute.dump;

import dev.skyattribute.config.ModPaths;
import dev.skyattribute.config.Settings;
import net.minecraft.core.HolderLookup;
import net.minecraft.network.chat.Component;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

/** Baut eine Dump-Textdatei auf und schreibt sie nach config/skyattribute/dumps. */
final class DumpFile {
	private static final DateTimeFormatter STAMP = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss");
	private static final DateTimeFormatter HUMAN = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

	private final StringBuilder sb = new StringBuilder(8192);
	private final HolderLookup.Provider registries;
	private final boolean withJson;
	private final LocalDateTime now = LocalDateTime.now();

	DumpFile(String kind, HolderLookup.Provider registries) {
		this.registries = registries;
		this.withJson = Settings.get().dumpJson;
		sb.append("# SkyAttribute dump: ").append(kind).append('\n');
		sb.append("# time: ").append(HUMAN.format(now)).append('\n');
		sb.append("# legend: 'text' = plain, 'fmt' = with § codes, other special chars as {U+XXXX}, 'json' = full component\n\n");
	}

	DumpFile line(String s) {
		sb.append(s).append('\n');
		return this;
	}

	DumpFile blank() {
		sb.append('\n');
		return this;
	}

	/** Schreibt eine Komponente in drei Formen: Klartext, mit §-Codes, als JSON. */
	DumpFile component(String indent, String label, Component c) {
		if (c == null) {
			sb.append(indent).append(label).append(": <null>\n");
			return this;
		}
		sb.append(indent).append(label).append(" text: ").append(TextFormat.visible(c.getString())).append('\n');
		sb.append(indent).append(label).append(" fmt : ").append(TextFormat.visible(TextFormat.legacy(c))).append('\n');
		if (withJson) {
			String json = TextFormat.json(c, registries);
			if (json != null) {
				sb.append(indent).append(label).append(" json: ").append(TextFormat.visible(json)).append('\n');
			}
		}
		return this;
	}

	/** Schreibt die Datei und gibt nur den Dateinamen zurück (kein Pfad, keine Benutzernamen). */
	String write(String prefix, String name) throws IOException {
		Path dir = ModPaths.ensure(ModPaths.dumps());
		String base = prefix + "-" + TextFormat.fileSafe(name, 40) + "-" + STAMP.format(now);
		Path f = dir.resolve(base + ".txt");
		for (int i = 2; Files.exists(f); i++) {
			f = dir.resolve(base + "-" + i + ".txt");
		}
		Files.writeString(f, sb.toString(), StandardCharsets.UTF_8);
		return f.getFileName().toString();
	}
}
