package dev.skyattribute.mixin;

import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.Slot;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

/**
 * Lage des Menüs (für Panel und Markierungen neben/auf den Slots) und der normale Slot-Klick des Menüs (für die Hilfstaste:
 * genau derselbe Weg wie ein Linksklick, einmal je Tastendruck). Kein Fabric-Event liefert das.
 */
@Mixin(AbstractContainerScreen.class)
public interface ContainerScreenAccessor {
	@Accessor("leftPos")
	int skyattribute$leftPos();

	@Accessor("topPos")
	int skyattribute$topPos();

	@Accessor("imageWidth")
	int skyattribute$imageWidth();

	@Accessor("imageHeight")
	int skyattribute$imageHeight();

	@Invoker("slotClicked")
	void skyattribute$slotClicked(Slot slot, int slotId, int button, ContainerInput input); // #mc<26.4
	/* #mc26.4
	void skyattribute$slotClicked(net.minecraft.client.gui.components.inventory.SlotWidget slot, int slotId, int button, ContainerInput input);

	@Accessor("slotGroups")
	java.util.List<net.minecraft.client.gui.components.inventory.SlotGroup> skyattribute$slotGroups();
	#end */
}
