package dev.skyattribute.mixin;

import net.minecraft.client.gui.components.PlayerTabOverlay;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Kopf- und Fußzeile der Tab-Liste sind privat und haben kein Fabric-Event; nur lesen. */
@Mixin(PlayerTabOverlay.class)
public interface PlayerTabOverlayAccessor {
	@Accessor("header")
	Component skyattribute$getHeader();

	@Accessor("footer")
	Component skyattribute$getFooter();
}
