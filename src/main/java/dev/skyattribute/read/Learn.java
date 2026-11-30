package dev.skyattribute.read;

import dev.skyattribute.SkyAttribute;
import dev.skyattribute.config.ModPaths;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.HashSet;
import java.util.Set;
import java.util.stream.Stream;

/**
 * Lern-Dateien in config/skyattribute/learn/: Formate, die die Leser nicht ganz verstehen (Menü, Chatzeile, Tab-Liste),
 * je Format genau einmal. Ohne Spielernamen (werden durch &lt;player&gt; ersetzt), gedeckelt: höchstens 200 Dateien,
 * je Datei 16 KB. Claude liest den Ordner zu Beginn jeder Phase und schärft die Muster nach.
 */
public final class Learn {
	private static final int MAX_FILES = 200, MAX_BYTES = 16 * 1024;
	private static final Set<String> SEEN = new HashSet<>();
	private static int files = -1;

	private Learn() {}

	/** {@code key}: Format-Schlüssel (ohne Zahlen); {@code names}: zu entfernende Spielernamen. */
	public static synchronized void write(String kind, String key, String content, Collection<String> names) {
		String id = kind + "-" + Integer.toHexString(key.hashCode());
		if (!SEEN.add(id)) return;
		try {
			Path dir = ModPaths.ensure(ModPaths.realRoot().resolve("learn"));
			if (files < 0) {
				try (Stream<Path> s = Files.list(dir)) {
					files = (int) s.count();
				}
			}
			Path f = dir.resolve(id + ".txt");
			if (Files.exists(f) || files >= MAX_FILES) return;
			String text = scrub(content, names);
			String head = "# SkyAttribute learn file (" + kind + "), " + LocalDateTime.now().withNano(0) + "\n# format key: " + scrub(key, names) + "\n\n";
			byte[] b = (head + text).getBytes(StandardCharsets.UTF_8);
			if (b.length > MAX_BYTES) b = java.util.Arrays.copyOf(b, MAX_BYTES);
			Files.write(f, b);
			files++;
		} catch (IOException e) {
			SkyAttribute.LOG.warn("SkyAttribute: learn file could not be written", e);
		}
	}

	static String scrub(String s, Collection<String> names) {
		String t = s;
		for (String n : names) {
			if (n != null && n.length() >= 3) t = t.replaceAll("(?i)\\b" + java.util.regex.Pattern.quote(n) + "\\b", "<player>");
		}
		// Namen hinter Level/Rang (Tab-Liste "[123] Name", Chat "[MVP+] Name"), auch wenn sie nicht in der Spielerliste stehen
		t = t.replaceAll("(\\[(?:§.)*\\d{1,3}(?:§.)*\\]\\s*(?:§.)*(?:\\[[^\\]]{1,12}\\]\\s*)?(?:§.)*)[A-Za-z0-9_]{3,16}", "$1<player>");
		t = t.replaceAll("(\\[(?:VIP|VIP\\+|MVP|MVP\\+|MVP\\+\\+|YOUTUBE|ADMIN|MOD|HELPER|GM|OWNER)\\]\\s*)[A-Za-z0-9_]{3,16}", "$1<player>");
		t = t.replaceAll("(?m)^((?:Party|Guild|Co-op|Officer|From|To)\\s*>\\s*(?:\\[[^\\]]{1,12}\\]\\s*)?)[A-Za-z0-9_]{3,16}", "$1<player>");
		// UUIDs und Skin-Daten weg
		t = t.replaceAll("[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}", "<uuid>");
		t = t.replaceAll("[A-Za-z0-9+/=]{120,}", "<base64>");
		return t;
	}
}
