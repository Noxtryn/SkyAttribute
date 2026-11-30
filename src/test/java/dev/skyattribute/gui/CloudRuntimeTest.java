package dev.skyattribute.gui;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/** Die Mod-Version für den Dienst: immer x.y.z (sonst gälte "1.0.0-rc.1" als "0.0.0" und damit als zu alt). */
class CloudRuntimeTest {
	@Test
	void versionForTheService() {
		assertEquals("1.0.0", CloudRuntime.numeric("1.0.0-rc.1"));
		assertEquals("0.13.0", CloudRuntime.numeric("0.13.0+build.5"));
		assertEquals("0.13.0", CloudRuntime.numeric("0.13.0"));
		assertEquals("0.0.0", CloudRuntime.numeric("dev"));
		assertEquals("0.0.0", CloudRuntime.numeric(null));
	}
}
