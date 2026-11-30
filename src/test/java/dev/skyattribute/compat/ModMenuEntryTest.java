package dev.skyattribute.compat;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Die Mod läuft ohne Mod Menu: Nur {@link ModMenuEntry} kennt Mod Menu, und nur Mod Menu lädt ihn (Einstiegspunkt "modmenu").
 * Kein anderer Code verweist auf die Klasse oder auf com.terraformersmc.
 */
class ModMenuEntryTest {
	@Test
	void onlyTheEntryKnowsModMenu() throws IOException {
		List<String> offenders = new ArrayList<>();
		try (Stream<Path> files = Files.walk(Path.of("src", "main", "java"))) {
			for (Path f : files.filter(p -> p.toString().endsWith(".java")).toList()) {
				if (f.getFileName().toString().equals("ModMenuEntry.java")) continue;
				String src = Files.readString(f, StandardCharsets.UTF_8);
				if (src.contains("com.terraformersmc") || src.contains("ModMenuEntry")) offenders.add(f.toString());
			}
		}
		assertEquals(List.of(), offenders, "only compat/ModMenuEntry may touch Mod Menu");
	}

	@Test
	void modMenuFindsTheEntryButItIsNotRequired() throws IOException {
		try (var in = ModMenuEntryTest.class.getResourceAsStream("/fabric.mod.json")) {
			assertNotNull(in);
			JsonObject o = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
			assertEquals("dev.skyattribute.compat.ModMenuEntry", o.getAsJsonObject("entrypoints").getAsJsonArray("modmenu").get(0).getAsString());
			assertFalse(o.getAsJsonObject("depends").has("modmenu"), "Mod Menu must not be required");
		}
	}
}
