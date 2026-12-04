package dev.skyattribute.input;

import dev.skyattribute.SkyAttribute;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;
import com.mojang.blaze3d.platform.InputConstants;

/** Taste zum Öffnen des Dashboards (Standard K, änderbar unter Optionen > Steuerung). */
public final class SkyAttributeKeys {
	private static KeyMapping openDashboard, fusionClick, guide;

	private SkyAttributeKeys() {}

	public static void register() {
		KeyMapping.Category category = KeyMapping.Category.register(
				Identifier.fromNamespaceAndPath(SkyAttribute.MOD_ID, "main"));
		openDashboard = KeyMappingHelper.registerKeyMapping(
				new KeyMapping("key.skyattribute.open_dashboard", InputConstants.KEY_K, category));
		// Hilfstaste an der Fusion Machine: wirkt nur in deren Menü (dort fängt der Helfer sie ab), im Spiel nichts
		fusionClick = KeyMappingHelper.registerKeyMapping(
				new KeyMapping("key.skyattribute.fusion_click", InputConstants.KEY_SPACE, category));
		// Führung an/aus (Phase 12): nur zeigen, nie bewegen oder klicken
		guide = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.skyattribute.guide", InputConstants.KEY_J, category));
	}

	public static KeyMapping fusionKey() {
		return fusionClick;
	}

	public static KeyMapping openKey() {
		return openDashboard;
	}

	public static void tick(Minecraft mc) {
		while (fusionClick.consumeClick()) {
			// im Spiel ohne Wirkung (Leertaste = Springen); nur leeren
		}
		while (guide.consumeClick()) {
			if (mc.gui.screen() == null) dev.skyattribute.gui.guide.GuideRuntime.toggle();
		}
		while (openDashboard.consumeClick()) {
			if (mc.gui.screen() == null) {
				SkyAttribute.openDashboard(mc, null);
			}
		}
	}
}
