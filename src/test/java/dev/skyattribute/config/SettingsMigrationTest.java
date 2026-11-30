package dev.skyattribute.config;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Jede Einstellungs-Datei aus früheren Versionen lädt: Phase 1–2 (ohne Version), configVersion 2 (Design), 3 (Phase 9–11, mit
 * Cloud-Adresse), 4 (Phase 13). Kaputte Dateien werden beiseitegelegt, nicht mit Standardwerten überschrieben ohne Spur.
 */
class SettingsMigrationTest {
	@TempDir
	Path dir;

	@AfterEach
	void reset() {
		ModPaths.override(null);
	}

	private Settings load(String json) throws IOException {
		ModPaths.override(dir);
		Files.writeString(dir.resolve("settings.json"), json, StandardCharsets.UTF_8);
		Settings.load();
		return Settings.get();
	}

	@Test
	void phaseOneFileWithoutVersion() throws IOException {
		Settings s = load("{\"lastPage\":\"SHARDS\",\"rememberLastPage\":true,\"dumpJson\":false}");
		assertEquals("SHARDS", s.lastPage);
		assertEquals(Settings.CURRENT_VERSION, s.configVersion);
		assertTrue(s.expertMode, "people who had the mod keep every page");
		assertTrue(s.onboarded, "and do not see the first start again");
	}

	@Test
	void versionTwoDesign() throws IOException {
		Settings s = load("{\"configVersion\":2,\"theme\":\"midnight\",\"accent\":4247776,\"size\":\"large\",\"assistantMode\":\"model\"}");
		assertEquals("midnight", s.theme);
		assertEquals("large", s.size);
		assertEquals(Settings.ASSIST_AUTO, s.assistantMode, "the old default 'model' became 'auto' (phase 11)");
		assertTrue(s.expertMode);
	}

	@Test
	void versionThreeWithTheOldCloudAddress() throws IOException {
		Settings s = load("{\"configVersion\":3,\"assistantMode\":\"auto\",\"cloudUrl\":\"https://example.workers.dev\",\"consentCloud\":\"https://example.workers.dev\","
				+ "\"modelSource\":\"cloud\",\"keyUrl\":\"https://api.groq.com/openai/v1\",\"consentKey\":\"https://api.groq.com/openai/v1\",\"fusionPanel\":false}");
		assertEquals("ask", s.onlineModel, "the cloud is asked again with the card (the address is built in now)");
		assertEquals("https://api.groq.com/openai/v1", s.consentKey);
		assertFalse(s.fusionPanel);
		assertTrue(s.expertMode);
	}

	@Test
	void versionFourCloudChoiceStays() throws IOException {
		Settings s = load("{\"configVersion\":4,\"onlineModel\":\"off\",\"cloudOutdatedSaid\":\"0.14.0\"}");
		assertEquals("off", s.onlineModel);
		assertEquals("0.14.0", s.cloudOutdatedSaid);
		assertTrue(s.expertMode);
	}

	@Test
	void newPlayersStartSimple() throws IOException {
		ModPaths.override(dir);
		Settings.load();
		Settings s = Settings.get();
		assertFalse(s.expertMode, "simple mode is the default for new players");
		assertFalse(s.onboarded);
		assertEquals("ask", s.onlineModel);
	}

	@Test
	void unknownValuesAndBrokenFiles() throws IOException {
		Settings s = load("{\"configVersion\":5,\"theme\":\"neon\",\"guideMode\":\"fly\",\"guideBudgetMs\":99,\"onlineModel\":\"maybe\"}");
		assertEquals(Settings.THEME_GLASS, s.theme, "unknown theme: default");
		assertEquals(Settings.GUIDE_WALK, s.guideMode);
		assertEquals(6, s.guideBudgetMs, "clamped");
		assertEquals("ask", s.onlineModel);
		Settings b = load("{not json at all");
		assertNotNull(b);
		assertTrue(Files.list(dir).anyMatch(p -> p.getFileName().toString().contains("broken")), "the broken file is kept aside");
	}
}
