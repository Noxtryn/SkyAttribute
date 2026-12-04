package dev.skyattribute.mixin;

import dev.skyattribute.gui.guide.GuideRender;
import dev.skyattribute.util.MixinMarker;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Linien und Umrisse der Führung: Gizmos dürfen nur entstehen, solange Minecraft sie sammelt (Minecraft#runTick legt den Sammler um
 * GameRenderer#render; LevelRenderer#submitFeatures zeichnet sie im selben Bild). Kein Fabric-Event liegt in diesem Fenster
 * (die Extraktions-Events kommen davor). Nur zeichnen, nichts verändern.
 */
@Mixin(GameRenderer.class)
public abstract class GameRendererMixin implements MixinMarker {
	@Inject(method = "render", at = @At("HEAD"))
	// without the method's own arguments: 26.3 took them away (render() has none there), and the guide needs none
	private void skyattribute$guide(CallbackInfo ci) {
		GuideRender.emit();
	}
}
