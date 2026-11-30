package dev.skyattribute.ui.widget;

import com.google.common.collect.ImmutableMultimap;
import com.mojang.authlib.GameProfile;
import com.mojang.authlib.properties.Property;
import com.mojang.authlib.properties.PropertyMap;
import dev.skyattribute.data.Shard;
import dev.skyattribute.ui.Argb;
import dev.skyattribute.ui.Icon;
import dev.skyattribute.ui.Palette;
import dev.skyattribute.ui.Rect;
import dev.skyattribute.ui.Typo;
import dev.skyattribute.util.Guard;
import net.minecraft.client.Minecraft;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ResolvableProfile;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

/**
 * Zeichnet einen Shard mit seiner Textur in jeder Größe: Spielerkopf mit Skin (oder Item-Modell).
 * Der ItemStack wird erst beim ersten Zeichnen gebaut und je Shard gemerkt (nie in statischen Feldern beim Start:
 * "Components not bound yet"). Solange die Skin lädt oder fehlt: Kachel in der Farbe der Seltenheit.
 * Die Skin lädt Minecraft selbst von Mojangs Textur-Server (einziger Netzwerkzugriff, siehe docs/DATA.md).
 */
public class ShardIcon extends Widget {
	private static final String GUARD = "shard-icons";
	/** Je Shard-Index: fertiger Stack und Ladezustand der Skin. Wird erst zur Laufzeit gefüllt. */
	private static final Map<Integer, Entry> CACHE = new HashMap<>();

	private record Entry(ItemStack stack, CompletableFuture<?> skin) {
		boolean ready() {
			return stack != null && (skin == null || (skin.isDone() && !skin.isCompletedExceptionally() && present()));
		}

		private boolean present() {
			Object v = skin.getNow(null);
			return !(v instanceof java.util.Optional<?> o) || o.isPresent();
		}
	}

	public Shard shard;

	/** Für den Selbsttest: {angefragt, fertig, fehlgeschlagen}. */
	public static int[] stats() {
		int ready = 0, failed = 0;
		for (Entry e : CACHE.values()) {
			if (e.ready()) ready++;
			else if (e.stack == null || (e.skin != null && e.skin.isDone())) failed++;
		}
		return new int[] {CACHE.size(), ready, failed};
	}

	public ShardIcon(Shard shard) {
		this.shard = shard;
		if (shard != null) tooltip = shard.name();
	}

	@Override
	public int preferredWidth() {
		return 16;
	}

	@Override
	public int preferredHeight() {
		return 16;
	}

	@Override
	public boolean interactive() {
		return tooltip != null;
	}

	@Override
	public void render(Ctx x) {
		draw(x, shard, b);
	}

	/** Shard-Symbol in {@code r} (quadratisch empfohlen). Auch ohne Widget nutzbar (Listen, Zeilen). */
	public static void draw(Ctx x, Shard shard, Rect r) {
		if (shard == null || r.empty()) return;
		int size = Math.min(r.w(), r.h());
		float px = r.x() + (r.w() - size) / 2f, py = r.y() + (r.h() - size) / 2f;
		Entry e = Guard.disabled(GUARD) ? null : entry(shard);
		if (e != null && e.ready()) {
			try {
				x.c.item(e.stack(), px, py, size);
				return;
			} catch (Throwable t) {
				Guard.fail(GUARD, t);
			}
		}
		placeholder(x, shard, px, py, size);
	}

	/** Kachel in der Farbe der Seltenheit mit Buchstabe (lädt noch / fehlt). */
	private static void placeholder(Ctx x, Shard shard, float px, float py, int size) {
		int c = rarityColor(shard);
		x.c.round(px, py, size, size, Math.max(2, size / 5f), Argb.fade(c, 0.28f));
		x.c.outline(px, py, size, size, Math.max(2, size / 5f), x.c.hair(), Argb.fade(c, 0.6f));
		if (size >= 14) {
			String l = String.valueOf(shard.rarity().letter);
			int w = Typo.width(l, Typo.Role.BODY);
			x.c.text(l, Math.round(px + (size - w) / 2f), Math.round(py + (size - 7) / 2f), Typo.Role.BODY, c);
		} else {
			x.c.icon(Icon.SHARD, px + (size - 9) / 2f, py + (size - 9) / 2f, 1, c);
		}
	}

	public static int rarityColor(Shard s) {
		return switch (s.rarity()) {
			case COMMON -> Palette.Rarity.COMMON.color();
			case UNCOMMON -> Palette.Rarity.UNCOMMON.color();
			case RARE -> Palette.Rarity.RARE.color();
			case EPIC -> Palette.Rarity.EPIC.color();
			case LEGENDARY -> Palette.Rarity.LEGENDARY.color();
		};
	}

	private static Entry entry(Shard s) {
		Entry e = CACHE.get(s.index());
		if (e != null) return e;
		// Im Titelbild sind die Item-Komponenten noch nicht gebunden ("Components not bound yet"): dann nur die Kachel
		// zeichnen und später erneut versuchen, statt die Köpfe für die ganze Sitzung abzuschalten (Selbsttest, Lauf 2).
		if (!componentsReady()) return new Entry(null, null);
		try {
			e = build(s);
		} catch (Throwable t) {
			Guard.fail(GUARD, t);
			e = new Entry(null, null);
		}
		CACHE.put(s.index(), e);
		return e;
	}

	private static boolean componentsReady() {
		try {
			Items.PLAYER_HEAD.components();
			return true;
		} catch (RuntimeException e) {
			return false;
		}
	}

	private static Entry build(Shard s) {
		Shard.Texture t = s.texture();
		if (t.kind() == Shard.Texture.Kind.ITEM) {
			Identifier id = Identifier.tryParse(t.model());
			Item item = id != null ? BuiltInRegistries.ITEM.getValue(id) : Items.AIR;
			if (item == null || item == Items.AIR) return new Entry(null, null);
			return new Entry(new ItemStack(item), null);
		}
		UUID uuid = UUID.fromString(t.skullId());
		PropertyMap props = new PropertyMap(ImmutableMultimap.of("textures", new Property("textures", t.value())));
		GameProfile gp = new GameProfile(uuid, "SkyAttrShard", props);
		ResolvableProfile profile = ResolvableProfile.createResolved(gp);
		ItemStack stack = new ItemStack(Items.PLAYER_HEAD);
		stack.set(DataComponents.PROFILE, profile);
		// Annahme (am Quelltext geprüft): der Kopf-Renderer nutzt denselben Cache; fertig = Skin geladen
		CompletableFuture<?> skin = Minecraft.getInstance().playerSkinRenderCache().lookup(profile);
		return new Entry(stack, skin);
	}
}
