package dev.skyattribute.config;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/** Adresse der Cloud: aus der Jar (beim Bauen), nur für Entwickler über eine Start-Eigenschaft; nur https (oder dieser PC). */
class CloudConfigTest {
	@AfterEach
	void clear() {
		System.clearProperty(CloudConfig.DEV_PROPERTY);
	}

	@Test
	void onlyHttpsOrThisComputer() {
		assertEquals("https://skyattribute-cloud.example.workers.dev", CloudConfig.clean(" https://skyattribute-cloud.example.workers.dev/ "));
		assertEquals("http://127.0.0.1:8787", CloudConfig.clean("http://127.0.0.1:8787"));
		assertEquals("", CloudConfig.clean("http://plain.example.com"), "no plain http to the internet");
		assertEquals("", CloudConfig.clean("ftp://x"));
		assertEquals("", CloudConfig.clean(null));
	}

	@Test
	void developersCanPointToATestService() {
		String built = CloudConfig.builtIn();
		System.setProperty(CloudConfig.DEV_PROPERTY, "http://127.0.0.1:8799/");
		assertEquals("http://127.0.0.1:8799", CloudConfig.url());
		assertTrue(CloudConfig.available());
		assertTrue(CloudConfig.devOverride());
		System.clearProperty(CloudConfig.DEV_PROPERTY);
		assertEquals(built, CloudConfig.url(), "without the property: the address from the build");
		assertFalse(CloudConfig.devOverride());
	}
}
