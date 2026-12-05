package dev.skyattribute.compat;

import dev.skyattribute.data.Shard;
import dev.skyattribute.data.ShardData;
import dev.skyattribute.data.Source;
import dev.skyattribute.fusion.Stock;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * For SkyGlass's list beside the Hunting Box (5.12.2026): every shard of the game with your attribute level, how many you have and how
 * many it still takes to the next level and to level 10 - from this profile's stock and the level table of its rarity. Only plain Java
 * types cross the bridge (one map per shard), so SkyGlass needs none of these classes. No Minecraft here (tested).
 */
public final class ShardNeedsExport {
	private ShardNeedsExport() {
	}

	/** The list for the stock of the SkyBlock profile in use; null while the shard data is still loading. */
	public static List<Map<String, Object>> list() {
		ShardData d = dev.skyattribute.data.ShardDb.get();
		return d == null ? null : list(d, dev.skyattribute.config.StockStore.get());
	}

	/**
	 * One map per shard: name, id, rarity ("EPIC"), level (0-10), owned, next (shards the next level costs), toNext (still missing for
	 * it, 0 = you can syphon now or it is maxed), toMax (still missing for level 10), where (the first way to get it that is no fusion,
	 * "Fusion only" when there is none), syphonable (false: the box cannot level it, e.g. Chameleon).
	 */
	public static List<Map<String, Object>> list(ShardData d, Stock st) {
		List<Map<String, Object>> out = new ArrayList<>(d.size());
		for (Shard s : d.all()) {
			int level = Math.max(0, Math.min(10, st.level(s.id())));
			int owned = Math.max(0, st.count(s.id()));
			int[] t = d.levelTable(s.rarity());
			int next = level < t.length ? t[level] : 0, rest = 0;
			for (int i = level; i < t.length; i++) rest += t[i];
			Map<String, Object> m = new HashMap<>();
			m.put("name", s.name());
			m.put("id", s.id());
			m.put("rarity", s.rarity().name());
			m.put("level", level);
			m.put("owned", owned);
			m.put("next", next);
			m.put("toNext", Math.max(0, next - owned));
			m.put("toMax", Math.max(0, rest - owned));
			m.put("where", where(s));
			m.put("syphonable", s.syphonable());
			out.add(m);
		}
		return out;
	}

	/** "Hunting · Galatea (Murkwater Depths)" - the first source that is no fusion; "Fusion only" when every source is one. */
	static String where(Shard s) {
		for (Source src : s.sources()) {
			if (src.kind() == Source.Kind.FUSION) continue;
			StringBuilder b = new StringBuilder(src.kind().label);
			if (src.hasIsland()) b.append(" · ").append(src.island());
			if (src.location() != null && !src.location().isBlank()) b.append(" (").append(src.location()).append(')');
			else if (src.mob() != null && !src.mob().isBlank() && !src.mob().equalsIgnoreCase(s.name())) b.append(" · ").append(src.mob());
			return b.toString();
		}
		return s.sources().isEmpty() && !s.fusionObtainable() ? "" : "Fusion only";
	}
}
