package dev.skyattribute.dump;

import com.mojang.authlib.GameProfile;
import com.mojang.authlib.properties.Property;
import dev.skyattribute.SkyAttribute;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenKeyboardEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.item.component.ResolvableProfile;
import com.mojang.blaze3d.platform.InputConstants;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.WeakHashMap;

/** Strg+Shift+A in jedem Container-Menü (auch im eigenen Inventar): schreibt alle Slots in eine Datei. */
public final class ContainerDump {
	/** Damit ein Screen nach Größenänderung (erneutes init) nicht zweimal angemeldet wird. */
	private static final Set<Screen> HOOKED = Collections.newSetFromMap(new WeakHashMap<>());

	private ContainerDump() {}

	public static void register() {
		ScreenEvents.AFTER_INIT.register((mc, screen, w, h) -> {
			if (screen instanceof AbstractContainerScreen<?> && HOOKED.add(screen)) {
				ScreenKeyboardEvents.allowKeyPress(screen).register(ContainerDump::onKey);
			}
		});
	}

	private static boolean onKey(Screen screen, KeyEvent key) {
		// Strg+Shift+A (nicht D: das benutzt SkyGlass in derselben Instanz)
		if (key.key() != InputConstants.KEY_A || !key.hasControlDown() || !key.hasShiftDown()) {
			return true;
		}
		Minecraft mc = Minecraft.getInstance();
		try {
			String fileName = dump(mc, (AbstractContainerScreen<?>) screen);
			mc.gui.hud.getChat().addClientSystemMessage(Component.literal("SkyAttribute: " + fileName));
		} catch (Throwable e) {
			SkyAttribute.LOG.warn("Menü-Dump fehlgeschlagen", e);
			mc.gui.hud.getChat().addClientSystemMessage(Component.literal("SkyAttribute: Dump fehlgeschlagen (siehe Log)"));
		}
		return false; // Taste verbraucht
	}

	private static String dump(Minecraft mc, AbstractContainerScreen<?> screen) throws Exception {
		var registries = mc.getConnection() != null ? mc.getConnection().registryAccess() : null;
		DumpFile out = new DumpFile("menu", registries);
		AbstractContainerMenu menu = screen.getMenu();

		out.component("", "title", screen.getTitle());
		out.line("screen: " + screen.getClass().getSimpleName());
		out.line("menu: " + menu.getClass().getSimpleName() + " (containerId " + menu.containerId + ")");
		out.line("slots: " + menu.slots.size());

		List<Integer> empty = new ArrayList<>();
		for (Slot slot : menu.slots) {
			if (slot.getItem().isEmpty()) {
				empty.add(slot.index);
			}
		}
		out.line("empty slots: " + ranges(empty));
		out.blank();

		for (Slot slot : menu.slots) {
			ItemStack stack = slot.getItem();
			if (stack.isEmpty()) continue;
			String where = slot.container instanceof Inventory ? "player" : "menu";
			out.line("== slot " + slot.index + " (" + where + " " + slot.getContainerSlot() + ")");
			item(out, stack);
			out.blank();
		}
		return out.write("menu", screen.getTitle().getString());
	}

	static void item(DumpFile out, ItemStack stack) {
		String in = "  ";
		out.line(in + "item: " + BuiltInRegistries.ITEM.getKey(stack.getItem()) + " x" + stack.getCount());
		out.component(in, "name", stack.getHoverName());

		ItemLore lore = stack.get(DataComponents.LORE);
		if (lore != null && !lore.lines().isEmpty()) {
			out.line(in + "lore (" + lore.lines().size() + " lines):");
			int i = 0;
			for (Component line : lore.lines()) {
				out.component(in + "  ", String.format("%02d", i++), line);
			}
		}

		CustomData custom = stack.get(DataComponents.CUSTOM_DATA);
		if (custom != null && !custom.isEmpty()) {
			out.line(in + "custom_data: " + TextFormat.visible(custom.copyTag().toString()));
		}

		ResolvableProfile profile = stack.get(DataComponents.PROFILE);
		if (profile != null) {
			GameProfile gp = profile.partialProfile();
			out.line(in + "profile: name=" + profile.name().orElse("-") + " id=" + (gp != null ? gp.id() : "-"));
			if (gp != null) {
				for (Property p : gp.properties().get("textures")) {
					out.line(in + "  textures: " + p.value());
					out.line(in + "  textures decoded: " + TextFormat.visible(decode(p.value())));
				}
			}
		}

		DataComponentPatch patch = stack.getComponentsPatch();
		if (!patch.isEmpty()) {
			List<String> keys = new ArrayList<>();
			// #mc26.2
			for (Map.Entry<DataComponentType<?>, Optional<?>> e : patch.entrySet()) {
				var id = BuiltInRegistries.DATA_COMPONENT_TYPE.getKey(e.getKey());
				keys.add((e.getValue().isPresent() ? "" : "!") + id);
			}
			// #end
			//#mc26.3 keys.add(patch.toString()); // 26.3 no longer lists a patch's entries: its own text names them
			out.line(in + "components: " + String.join(", ", keys));
		}
	}

	private static String decode(String b64) {
		try {
			return new String(Base64.getDecoder().decode(b64), StandardCharsets.UTF_8);
		} catch (IllegalArgumentException e) {
			return "<not base64>";
		}
	}

	/** 0,1,2,5,7,8 -> "0-2, 5, 7-8" */
	private static String ranges(List<Integer> list) {
		if (list.isEmpty()) return "-";
		StringBuilder sb = new StringBuilder();
		int start = list.get(0), prev = start;
		for (int i = 1; i <= list.size(); i++) {
			int cur = i < list.size() ? list.get(i) : Integer.MIN_VALUE;
			if (cur != prev + 1) {
				if (!sb.isEmpty()) sb.append(", ");
				sb.append(start == prev ? String.valueOf(start) : start + "-" + prev);
				start = cur;
			}
			prev = cur;
		}
		return sb.toString();
	}
}
