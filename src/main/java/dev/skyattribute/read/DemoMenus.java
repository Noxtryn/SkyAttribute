package dev.skyattribute.read;

import dev.skyattribute.config.GameStore;
import dev.skyattribute.data.Shard;
import dev.skyattribute.data.ShardData;
import dev.skyattribute.data.ShardDb;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.ContainerScreen;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.ItemLore;

import java.util.ArrayList;
import java.util.List;

/**
 * NACHBAU von Hypixel-Menüs für den Entwicklungs-Client (/skyattribute demo …): Hunting Box, Attribute Menu, Slayer.
 * Wortlaut und Aufbau sind Annahmen (NEU-Lore + geratene Zeilen), NICHT das echte Hypixel-Menü. Nur im Einzelspieler,
 * nur zum Prüfen der Leser. Die Menüs liegen nur auf dem Client; Klicks darin sind wirkungslos.
 */
public final class DemoMenus {
	public static final String MARK = " [DEMO rebuild]";
	/** Eigene Fenster-ID, die der Server nie vergibt (Klicks gehen ins Leere). */
	private static final int CONTAINER_ID = 97;

	private DemoMenus() {}

	public static List<String> kinds() {
		return List.of("huntingbox", "attributemenu", "slayer", "fusion", "fusion-mismatch", "traps", "cloak");
	}

	/** Öffnet den Nachbau. Gibt eine Fehlermeldung zurück oder null. */
	public static String open(String kind) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null) return "join a single player world first";
		if (!mc.hasSingleplayerServer()) return "demo menus only work in single player";
		ShardData d = ShardDb.get();
		if (d == null) return "shard data not loaded yet";
		if (kind.equals("fusion") || kind.equals("fusion-mismatch")) return dev.skyattribute.gui.fusion.FusionDemo.open(kind.equals("fusion-mismatch"));
		SimpleContainer c = new SimpleContainer(54);
		String title;
		switch (kind) {
			case "huntingbox" -> {
				title = "Hunting Box (1/3)";
				List<Shard> all = d.all();
				for (int i = 0; i < 28; i++) {
					Shard s = all.get(i * 3);
					c.setItem(10 + (i / 7) * 9 + i % 7, shard(s, 0, "Owned: " + (i * 5 + 1), 1));
				}
				c.setItem(53, named(Items.ARROW, "Next Page", "Page 2"));
				c.setItem(49, named(Items.BARRIER, "Close"));
			}
			case "attributemenu" -> {
				title = "Attribute Menu";
				List<Shard> all = d.all();
				for (int i = 0; i < 21; i++) {
					Shard s = all.get(i * 5 + 1);
					int lv = 1 + i % 10;
					c.setItem(10 + (i / 7) * 9 + i % 7, shard(s, lv, i % 4 == 0 ? "Click to enable" : "Click to disable", 1));
				}
				c.setItem(49, named(Items.BARRIER, "Close"));
			}
			case "traps" -> {
				// Toolkit im echten Format (learn-Ordner 28.11.2026): zwei platzierte Fallen, zwei freie, dazu andere Werkzeuge
				title = "Hunting Toolkit";
				prepareTraps(mc);
				c.setItem(11, tool("Sharpened Huntaxe - Dominus", "SILVA_DOMINUS", "Hunting Tool", "", "Damage: +10", "", "Left-click to use your tool!",
						"Right-click to remove from toolkit!"));
				c.setItem(12, tool("Small Pocket Black Hole", "SMALL_POCKET_BLACK_HOLE", "Hunting Tool", "", "Ability: Black Hole RIGHT CLICK", "",
						"Left-click to use your tool!", "Right-click to remove from toolkit!"));
				c.setItem(14, tool("Entangler Lasso", null, "Click on your tool to put it back in", "your toolkit!", "", "Right-click to remove from toolkit!"));
				c.setItem(15, tool("Basic Fishing Net", null, "Click on your tool to put it back in", "your toolkit!", "", "Right-click to remove from toolkit!"));
				// Falle #1 ist schon eingesammelt (prepareTraps): im Toolkit liegen #2 und #3
				for (int n = 2; n <= 3; n++) {
					c.setItem(18 + n, tool("Large Huntrap", null, "Huntrap #" + n, "", "Click on your tool to put it back in", "your toolkit!", "",
							"Right-click to remove from toolkit!"));
				}
				for (int slot : new int[] {23, 24}) {
					c.setItem(slot, tool("Large Huntrap", "RETIA_ROBUSTA", "Hunting Tool", "", "Ability: Retentio RIGHT CLICK", "Hunting Traps can be placed near",
							"the spawn location of a Shard", "creature, with time it will eventually", "catch it.", "", "Ability: Robusta",
							"Reduces the time to capture by 20%.", "", "In robore, fiducia.", "", "RARE TRAP", "", "Left-click to use your tool!",
							"Right-click to remove from toolkit!"));
				}
			}
			case "cloak" -> {
				// David's Cloak im echten Format (learn-Ordner 28.11.2026): sieben Milestones in den Slots 19 bis 25
				title = "David's Cloak";
				if (GameStore.profile() == null) GameStore.setProfile("Demo");
				String max = "Max level reached!";
				c.setItem(19, tool("Attribute Menu Milestones", null, "Unlocking new unique Attributes in", "your Attribute Menu will grant", "Sweep, ☯ Hunting Wisdom, and ☯",
						"Foraging Wisdom to your David's", "Cloak as well as upgrade its rarity!", "", max, "", "Click to view!"));
				c.setItem(20, tool("Attribute Stacks Milestones", null, "Syphoning Shards and gaining", "Attribute levels will grant Hunting",
						"Fortune, to your David's Cloak.", "", "Progress to Milestone XXVII: 88.9%", "2,666/3k", "", "Click to view!"));
				c.setItem(21, tool("Combat Hunts Milestones", null, "Hunting Combat Creatures will grant", "Strength, to your David's Cloak.", "", max, "",
						"Click to view!"));
				c.setItem(22, tool("Fishing Hunts Milestones", null, "Hunting Water Creatures will grant", "Health, to your David's Cloak.", "", max, "",
						"Click to view!"));
				c.setItem(23, tool("Forest Hunts Milestones", null, "Hunting Forest Creatures will grant", "Foraging Fortune, to your David's", "Cloak.", "", max,
						"", "Click to view!"));
				c.setItem(24, tool("Trap Hunts Milestones", null, "Obtaining a Shard from a Trap will", "reward you with Hunting Exp.", "",
						"Progress to Milestone XXVI: 93.8%", "75/80", "", "Click to view!"));
				c.setItem(25, tool("Salt Hunts Milestones", "LUSHLILAC", "Obtaining a Shard from a Salt will", "reward you with Hunting Exp.", "",
						"Progress to Milestone XXIX: 96%", "456/475", "", "Click to view!"));
			}
			case "slayer" -> {
				title = "Slayer";
				String[][] bosses = {{"Revenant Horror", "7"}, {"Tarantula Broodfather", "5"}, {"Sven Packmaster", "6"},
						{"Voidgloom Seraph", "4"}, {"Inferno Demonlord", "2"}, {"Riftstalker Bloodfiend", "1"}};
				for (int i = 0; i < bosses.length; i++) c.setItem(10 + i, named(Items.ROTTEN_FLESH, bosses[i][0], "LVL " + bosses[i][1]));
			}
			default -> {
				return "unknown demo: " + kind + " (" + String.join(", ", kinds()) + ")";
			}
		}
		ChestMenu menu = new ChestMenu(MenuType.GENERIC_9x6, CONTAINER_ID, mc.player.getInventory(), c, 6);
		mc.gui.setScreen(new ContainerScreen(menu, mc.player.getInventory(), Component.literal(title + MARK)));
		return null;
	}

	/**
	 * Vorbereitung für "demo traps": Profil und Insel setzen, das HUD wie in SkyBlock zeigen und über die echten Wege: drei Fallen platzieren
	 * (Chatzeile aus dem learn-Ordner), das Tab-Widget "Shard Traps" im echten Wortlaut ("Trap 1: Empty", 29.11.2026), die echte HUD-Zeile
	 * "HUNT - 2 of your Hunting Traps caught something!" und das Einsammeln einer Falle: die echte Box-Zeile "You sent a Salmon Shard to your
	 * Hunting Box." und die Aufheben-Zeile aus dem Wiki. Danach: zwei Fallen, eine voll (Zahl der HUNT-Zeile). Nur im Einzelspieler.
	 */
	private static void prepareTraps(Minecraft mc) {
		if (GameStore.profile() == null) GameStore.setProfile("Demo");
		GameStore.setIsland("Galatea");
		dev.skyattribute.gui.hud.HudState.demo("Galatea");
		GameStore.state().traps.clear();
		for (int n = 1; n <= 3; n++) {
			GameReader.onGameMessage(Component.literal("§aYou placed a Trap near a Shard location! §8(§b" + n + "§7/§b5 §7Hunting Traps placed§8)"));
		}
		HuntApplier.tab(List.of("Shard Traps:", "Trap 1: Empty", "Trap 2: Empty", "Trap 3: Empty"), "Galatea", () -> java.util.Set.of());
		GameReader.onGameMessage(Component.literal("§6HUNT §e- §a2 §eof your §6Hunting Traps §ecaught something!"));
		GameReader.onGameMessage(Component.literal("§e[Click here to collect them.]"));
		GameReader.onGameMessage(Component.literal("§7You sent a §aSalmon Shard §7to your §aHunting Box§7."));
		GameReader.onGameMessage(Component.literal("§aYou also picked up the trap and it got sent to your Hunting Toolkit!"));
	}

	/** Werkzeug-Item mit optionaler SkyBlock-ID (wie im Toolkit). */
	private static ItemStack tool(String name, String id, String... lore) {
		ItemStack st = named(Items.IRON_AXE, name, lore);
		if (id != null) {
			CompoundTag t = new CompoundTag();
			t.putString("id", id);
			st.set(DataComponents.CUSTOM_DATA, CustomData.of(t));
		}
		return st;
	}

	/** Shard als Item wie in der NEU-Lore: erste Zeile Attribut + Level, letzte Zeile die ID-Zeile. */
	public static ItemStack shard(Shard s, int level, String extraLine, int count) {
		ItemStack st = new ItemStack(Items.PRISMARINE_SHARD, Math.max(1, count));
		st.set(DataComponents.CUSTOM_NAME, Component.literal(s.name() + " Shard"));
		List<Component> lore = new ArrayList<>();
		lore.add(Component.literal(s.attributeName() + " " + roman(Math.max(1, level))));
		lore.add(Component.literal(s.effectText()));
		lore.add(Component.literal(""));
		if (extraLine != null) lore.add(Component.literal(extraLine));
		lore.add(Component.literal(s.rarity().name() + " " + s.category().name() + " SHARD (ID " + s.id() + ")"));
		st.set(DataComponents.LORE, new ItemLore(lore));
		if (level > 0) {
			CompoundTag t = new CompoundTag();
			CompoundTag a = new CompoundTag();
			a.putInt(s.attributeKey(), level);
			t.put("attributes", a);
			st.set(DataComponents.CUSTOM_DATA, CustomData.of(t));
		}
		return st;
	}

	private static ItemStack named(net.minecraft.world.item.Item item, String name, String... lore) {
		ItemStack st = new ItemStack(item);
		st.set(DataComponents.CUSTOM_NAME, Component.literal(name));
		if (lore.length > 0) st.set(DataComponents.LORE, new ItemLore(java.util.Arrays.stream(lore).map(l -> (Component) Component.literal(l)).toList()));
		return st;
	}

	static String roman(int n) {
		String[] r = {"", "I", "II", "III", "IV", "V", "VI", "VII", "VIII", "IX", "X"};
		return n >= 0 && n <= 10 ? r[n] : String.valueOf(n);
	}
}
