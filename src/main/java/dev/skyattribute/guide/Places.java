package dev.skyattribute.guide;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.skyattribute.data.Shard;
import dev.skyattribute.data.Source;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.zip.GZIPInputStream;

/**
 * Bekannte Orte aus den Insel-Karten des SkyHanni-REPO (MIT; tools/build_places.py → data/places.json.gz): Gebiete, NPCs,
 * Sehenswertes, Mob-Gebiete, mit Koordinaten. {@link #forShard} ordnet einen Shard seinen Orten zu (Ort, NPC, Mob oder Name aus
 * den Fundort-Daten); dieselbe Regel zählt tools/build_places.py für den Bericht.
 */
public final class Places {
	public record Place(String island, String name, List<String> tags, List<Pos> pts) {}

	private final Map<String, List<Place>> byIsland = new HashMap<>();

	public Places(Map<String, List<Place>> islands) {
		byIsland.putAll(islands);
	}

	public static Places load() {
		try (InputStream in = Places.class.getResourceAsStream("/assets/skyattribute/data/places.json.gz")) {
			if (in == null) return new Places(Map.of());
			JsonObject root = JsonParser.parseReader(new InputStreamReader(new GZIPInputStream(in), StandardCharsets.UTF_8)).getAsJsonObject();
			Map<String, List<Place>> map = new HashMap<>();
			for (Map.Entry<String, JsonElement> e : root.getAsJsonObject("islands").entrySet()) {
				List<Place> list = new ArrayList<>();
				for (JsonElement pe : e.getValue().getAsJsonArray()) {
					JsonObject o = pe.getAsJsonObject();
					List<String> tags = new ArrayList<>();
					for (JsonElement t : o.getAsJsonArray("tags")) tags.add(t.getAsString());
					List<Pos> pts = new ArrayList<>();
					for (JsonElement p : o.getAsJsonArray("pts")) {
						JsonArray a = p.getAsJsonArray();
						pts.add(new Pos(a.get(0).getAsDouble(), a.get(1).getAsDouble(), a.get(2).getAsDouble()));
					}
					list.add(new Place(e.getKey(), o.get("name").getAsString(), tags, pts));
				}
				map.put(e.getKey(), list);
			}
			return new Places(map);
		} catch (Exception e) {
			return new Places(Map.of());
		}
	}

	public List<Place> on(String island) {
		return byIsland.getOrDefault(island, List.of());
	}

	public int islands() {
		return byIsland.size();
	}

	/** Orte eines Shards auf einer Insel: Ort, NPC oder Mob seiner Fundorte dort, sonst sein Name (Mob-Gebiet, Mob-Tag). */
	public List<Place> forShard(Shard s, String island) {
		List<Place> out = new ArrayList<>();
		List<Place> here = on(island);
		if (here.isEmpty()) return out;
		List<String> wanted = new ArrayList<>();
		for (Source src : s.sources()) {
			if (src.island() != null && !src.island().equalsIgnoreCase(island)) continue;
			for (String c : new String[] {src.location(), src.npc(), src.mob()}) {
				if (c == null) continue;
				for (String part : c.split(",| or ")) if (!norm(part).isEmpty()) wanted.add(norm(part));
			}
		}
		wanted.add(norm(s.name()));
		for (Place p : here) {
			String n = norm(p.name());
			for (String w : wanted) {
				if (n.equals(w) || n.equals(w.replace(" ", "")) || (w.length() > 5 && n.contains(w))) {
					out.add(p);
					break;
				}
			}
		}
		return out;
	}

	static String norm(String s) {
		return s == null ? "" : s.toLowerCase(Locale.ROOT).replace("'s", "s").replaceAll("[^a-z0-9]+", " ").trim();
	}
}
