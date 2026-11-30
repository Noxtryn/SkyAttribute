package dev.skyattribute.compat;

import com.terraformersmc.modmenu.api.ConfigScreenFactory;
import com.terraformersmc.modmenu.api.ModMenuApi;
import dev.skyattribute.gui.DashboardPage;
import dev.skyattribute.gui.DashboardScreen;

/**
 * Mod Menu: der Knopf bei SkyAttribute öffnet das Dashboard (Home); "Schließen" führt zurück zur Mod-Liste. Geladen nur über den
 * Einstiegspunkt "modmenu" in fabric.mod.json, also nur, wenn Mod Menu installiert ist. Sonst verweist keine Klasse hierher:
 * Die Mod läuft ohne Mod Menu (Test {@code ModMenuEntryTest}). Mod Menu wird nur zum Bauen gebraucht (compileOnly, libs/).
 */
public final class ModMenuEntry implements ModMenuApi {
	@Override
	public ConfigScreenFactory<?> getModConfigScreenFactory() {
		return parent -> new DashboardScreen(DashboardPage.HOME).parent(parent);
	}
}
