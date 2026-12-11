package dev.skyattribute.gui.fusion;

import dev.skyattribute.config.StockStore;
import dev.skyattribute.data.Shard;
import dev.skyattribute.data.ShardData;
import dev.skyattribute.data.ShardDb;
import dev.skyattribute.fusion.FusionCalculator;
import dev.skyattribute.fusionhelp.FuseQueue;
import dev.skyattribute.fusionhelp.FusionMenu;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.ContainerScreen;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemLore;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * NACHBAU der Fusion Machine für den eigenen Test ({@code /skyattribute demo fusion}, nur Einzelspieler). Eigener Entwurf
 * (Aufbau in {@link FusionMenu.Demo}), NICHT das echte Hypixel-Menü; der Titel trägt "[DEMO rebuild]". Klicks verändern
 * nur den Nachbau; "Confirm Fusion" verbucht eine Fusion wie das Spiel (Verbrauch, Ergebnis) über {@link FusionHelper#fused}.
 */
public final class FusionDemo {
	private static final int CONTAINER_ID = 96;
	private static SimpleContainer box;
	private static Shard first, second, chosen;
	private static boolean results, mismatch, doubleNext;
	private static int fusions;

	private FusionDemo() {}

	/** Bildschirm des Nachbaus: Klicks gehen an den Nachbau statt an einen Server. */
	public static final class Screen extends ContainerScreen {
		Screen(ChestMenu menu, Inventory inv, Component title) {
			super(menu, inv, title);
		}

		@Override
		protected void slotClicked(Slot slot, int slotId, int button, ContainerInput input) { // #mc<26.4
		//#mc26.4 protected void slotClicked(net.minecraft.client.gui.components.inventory.SlotWidget widget, int slotId, int button, ContainerInput input) {
			//#mc26.4 Slot slot = widget == null ? null : widget.slot();
			// Doppelklick (PICKUP_ALL) zählt nicht als zweiter Klick
			if (slot != null && !(slot.container instanceof Inventory) && input != ContainerInput.PICKUP_ALL) click(slot.index);
		}
	}

	/** Öffnet den Nachbau. {@code mismatchVariant}: zeigt für das erste Ergebnis eine andere Menge als die Daten (Test des "?"). */
	public static String open(boolean mismatchVariant) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null) return "join a single player world first";
		if (!mc.hasSingleplayerServer()) return "demo menus only work in single player";
		if (ShardDb.get() == null) return "shard data not loaded yet";
		box = new SimpleContainer(54);
		first = second = chosen = null;
		results = false;
		mismatch = mismatchVariant;
		rebuild();
		ChestMenu menu = new ChestMenu(MenuType.GENERIC_9x6, CONTAINER_ID, mc.player.getInventory(), box, 6);
		mc.gui.setScreen(new Screen(menu, mc.player.getInventory(), Component.literal(FusionMenu.Demo.TITLE + FusionMenu.Demo.MARK)));
		return null;
	}

	/** Selbsttest: die nächste Fusion ergibt doppelt so viel (wie mit Pure Reptile). */
	public static void doubleNext() {
		doubleNext = true;
	}

	public static int fusions() {
		return fusions;
	}

	/** Selbsttest: Paar wählen (und Ergebnisse zeigen), ohne Klickfolge. */
	public static void select(Shard a, Shard b, boolean showResults) {
		first = a;
		second = b;
		chosen = null;
		results = showResults;
		rebuild();
	}

	/**
	 * Selbsttest: ein Menü mit dem Titel der echten Maschine, aber unbekanntem Aufbau (ohne Nachbau-Kennung). Der Helfer muss es
	 * erkennen, darf aber nichts markieren, nichts aufhalten und nicht klicken.
	 */
	public static String openUnknown(Shard a, Shard b) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null || !mc.hasSingleplayerServer()) return "single player only";
		SimpleContainer c = new SimpleContainer(54);
		c.setItem(11, shard(a, 1, "Selected"));
		c.setItem(15, shard(b, 1, "Click to select"));
		c.setItem(31, named(Items.ANVIL, "Fuse", "Unknown layout (self-test)"));
		ChestMenu menu = new ChestMenu(MenuType.GENERIC_9x6, CONTAINER_ID + 1, mc.player.getInventory(), c, 6);
		mc.gui.setScreen(new ContainerScreen(menu, mc.player.getInventory(), Component.literal("Fusion Machine")));
		return null;
	}

	static void click(int slot) {
		ShardData d = ShardDb.get();
		if (d == null || box == null) return;
		ItemStack st = box.getItem(slot);
		if (slot >= FusionMenu.Demo.CHOICES_FROM && slot <= FusionMenu.Demo.CHOICES_TO) {
			Shard s = shardOf(d, st);
			if (s == null) return;
			if (first == null) first = s;
			else if (second == null) second = s;
		} else if (slot == FusionMenu.Demo.FIRST) {
			first = second = chosen = null;
			results = false;
		} else if (slot == FusionMenu.Demo.SECOND) {
			second = chosen = null;
			results = false;
		} else if (slot == FusionMenu.Demo.SHOW && first != null && second != null) {
			results = true;
		} else if (slot >= FusionMenu.Demo.R1 && slot < FusionMenu.Demo.R1 + 3 && results) {
			Shard s = shardOf(d, st);
			if (s != null) chosen = s;
		} else if (slot == FusionMenu.Demo.CONFIRM && chosen != null) {
			confirm(d);
		}
		rebuild();
	}

	private static void confirm(ShardData d) {
		StockStore stock = StockStore.get();
		int needA = first.equals(second) ? first.fuseAmount() + second.fuseAmount() : first.fuseAmount();
		if (stock.count(first.id()) < needA || stock.count(second.id()) < (first.equals(second) ? needA : second.fuseAmount())) return;
		int amount = 0;
		for (FusionCalculator.Outcome o : FusionCalculator.combine(d, first, second)) if (o.result().equals(chosen)) amount = o.amount();
		if (amount <= 0) return;
		int out = doubleNext ? amount * 2 : amount;
		doubleNext = false;
		fusions++;
		FusionHelper.fused(first, second, chosen, out);
	}

	private static Shard shardOf(ShardData d, ItemStack st) {
		if (st == null || st.isEmpty()) return null;
		var h = dev.skyattribute.read.ShardItemReader.read(d, dev.skyattribute.read.GameReader.view(st));
		return h == null ? null : h.shard();
	}

	/** Inhalt neu setzen (nach jedem Klick). */
	static void rebuild() {
		ShardData d = ShardDb.get();
		if (d == null || box == null) return;
		box.clearContent();
		for (int i = 0; i < 54; i++) box.setItem(i, named(Items.STAINED_GLASS_PANE.black(), " "));
		box.setItem(FusionMenu.Demo.INFO, named(Items.ANVIL, "Fusion Machine", "Rebuild for testing, not the real menu.",
				"Pick two shards below, show results, choose one, confirm."));
		box.setItem(FusionMenu.Demo.FIRST, first == null ? named(Items.STAINED_GLASS_PANE.gray(), FusionMenu.Demo.FIRST_EMPTY, "Click a shard below")
				: shard(first, first.fuseAmount(), FusionMenu.Demo.SELECTED + " (first) · click to remove"));
		box.setItem(FusionMenu.Demo.SECOND, second == null ? named(Items.STAINED_GLASS_PANE.gray(), FusionMenu.Demo.SECOND_EMPTY, "Click a shard below")
				: shard(second, second.fuseAmount(), FusionMenu.Demo.SELECTED + " (second) · click to remove"));
		if (first != null && second != null && !results) {
			box.setItem(FusionMenu.Demo.SHOW, named(Items.ARROW, FusionMenu.Demo.SHOW_NAME, "Click to see what this pair makes"));
		}
		if (results) {
			List<FusionCalculator.Outcome> outs = FusionCalculator.combine(d, first, second);
			for (int i = 0; i < Math.min(3, outs.size()); i++) {
				FusionCalculator.Outcome o = outs.get(i);
				int shown = mismatch && i == 0 ? o.amount() + 1 : o.amount();
				List<String> lore = new ArrayList<>();
				lore.add(FusionMenu.Demo.RESULT);
				lore.add("Gives " + shown + " shard" + (shown == 1 ? "" : "s"));
				lore.add(o.result().equals(chosen) ? FusionMenu.Demo.CHOSEN : "Click to choose");
				box.setItem(FusionMenu.Demo.R1 + i, shard(o.result(), 1, lore.toArray(String[]::new)));
			}
			if (outs.isEmpty()) box.setItem(FusionMenu.Demo.R1, named(Items.BARRIER, "No result", "These two do not fuse"));
		}
		box.setItem(FusionMenu.Demo.CONFIRM, chosen != null ? named(Items.DYED_TERRACOTTA.lime(), FusionMenu.Demo.CONFIRM_NAME, "Click to fuse")
				: named(Items.DYED_TERRACOTTA.gray(), FusionMenu.Demo.CONFIRM_NAME, "Choose a result first"));
		StockStore stock = StockStore.get();
		List<Shard> pick = picks(d);
		choiceKey = key(pick);
		int slot = FusionMenu.Demo.CHOICES_FROM;
		for (Shard s : pick) {
			if (slot > FusionMenu.Demo.CHOICES_TO) break;
			box.setItem(slot++, shard(s, 1, "Owned: " + stock.count(s.id()), "Click to select"));
		}
	}

	private static String choiceKey = "";

	/** Eigene Shards zur Wahl (höchstens neun): erst die des Plans (aktueller Schritt zuerst), dann der Rest des Bestands. */
	private static List<Shard> picks(ShardData d) {
		Set<Shard> pick = new LinkedHashSet<>();
		FuseQueue q = FusionHelper.queue;
		if (q.current() != null) {
			pick.add(q.current().step().a());
			pick.add(q.current().step().b());
		}
		for (FuseQueue.Entry e : q.plan()) {
			pick.add(e.step().a());
			pick.add(e.step().b());
		}
		StockStore stock = StockStore.get();
		List<Shard> rest = new ArrayList<>(d.all());
		rest.sort((x, y) -> Integer.compare(stock.count(y.id()), stock.count(x.id())));
		for (Shard s : rest) if (stock.count(s.id()) > 0) pick.add(s);
		List<Shard> out = new ArrayList<>(pick);
		return out.size() > 9 ? out.subList(0, 9) : out;
	}

	private static String key(List<Shard> l) {
		StringBuilder sb = new StringBuilder();
		for (Shard s : l) sb.append(s.id()).append(',');
		return sb.toString();
	}

	/** Nach neuer Warteschlange: neu bauen, wenn die Wahl-Liste anders wäre (nicht in jedem Tick, sonst flackert es). */
	static void sync() {
		ShardData d = ShardDb.get();
		if (d == null || box == null) return;
		if (!key(picks(d)).equals(choiceKey)) rebuild();
	}

	private static ItemStack shard(Shard s, int count, String... lines) {
		ItemStack st = new ItemStack(Items.PRISMARINE_SHARD, Math.max(1, Math.min(64, count)));
		st.set(DataComponents.CUSTOM_NAME, Component.literal(s.name() + " Shard"));
		List<Component> lore = new ArrayList<>();
		lore.add(Component.literal(s.attributeName() + " I"));
		for (String l : lines) lore.add(Component.literal(l));
		lore.add(Component.literal(s.rarity().name() + " " + s.category().name() + " SHARD (ID " + s.id() + ")"));
		st.set(DataComponents.LORE, new ItemLore(lore));
		return st;
	}

	private static ItemStack named(Item item, String name, String... lore) {
		ItemStack st = new ItemStack(item);
		st.set(DataComponents.CUSTOM_NAME, Component.literal(name));
		if (lore.length > 0) st.set(DataComponents.LORE, new ItemLore(java.util.Arrays.stream(lore).map(l -> (Component) Component.literal(l)).toList()));
		return st;
	}
}
