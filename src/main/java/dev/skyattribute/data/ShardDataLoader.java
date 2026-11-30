package dev.skyattribute.data;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.zip.GZIPInputStream;

/**
 * Liest die gebündelten Daten (von tools/build_data.py erzeugt). Reines Java + Gson, kein Minecraft:
 * läuft in Tests ohne Spiel.
 */
public final class ShardDataLoader {
	public static final String DIR = "/assets/skyattribute/data/";
	public static final String SHARDS = DIR + "shards.json.gz";
	public static final String RECIPES = DIR + "recipes.bin.gz";
	public static final int FORMAT = 1;

	private ShardDataLoader() {}

	/** Aus den Ressourcen der Jar (bzw. des Klassenpfads in Tests). */
	public static ShardData loadBundled() throws IOException {
		try (InputStream s = open(SHARDS); InputStream r = open(RECIPES)) {
			return load(s, r);
		}
	}

	private static InputStream open(String path) throws IOException {
		InputStream in = ShardDataLoader.class.getResourceAsStream(path);
		if (in == null) throw new IOException("missing resource " + path);
		return in;
	}

	public static ShardData load(InputStream shardsGz, InputStream recipesGz) throws IOException {
		JsonObject root;
		try (var reader = new InputStreamReader(new GZIPInputStream(shardsGz), StandardCharsets.UTF_8)) {
			root = JsonParser.parseReader(reader).getAsJsonObject();
		}
		int format = root.get("format").getAsInt();
		if (format != FORMAT) throw new IOException("unsupported data format " + format);
		String generated = root.get("generated").getAsString();

		List<ShardData.SourceInfo> infos = new ArrayList<>();
		for (Map.Entry<String, JsonElement> e : root.getAsJsonObject("sources").entrySet()) {
			JsonObject o = e.getValue().getAsJsonObject();
			infos.add(new ShardData.SourceInfo(e.getKey(), str(o, "name"), str(o, "licence"), str(o, "url"), str(o, "commit"), str(o, "date")));
		}

		Map<Rarity, int[]> levels = new EnumMap<>(Rarity.class);
		JsonObject lv = root.getAsJsonObject("levels");
		for (Rarity r : Rarity.values()) {
			JsonArray a = lv.getAsJsonArray(r.name());
			int[] t = new int[a.size()];
			for (int i = 0; i < t.length; i++) t[i] = a.get(i).getAsInt();
			levels.put(r, t);
		}

		JsonArray arr = root.getAsJsonArray("shards");
		List<Shard> shards = new ArrayList<>(arr.size());
		for (int i = 0; i < arr.size(); i++) shards.add(shard(i, arr.get(i).getAsJsonObject()));

		Recipes recipes = recipes(recipesGz, shards.size());
		List<Region> regions = new ArrayList<>();
		if (root.has("regions")) {
			for (JsonElement e : root.getAsJsonArray("regions")) {
				JsonObject o = e.getAsJsonObject();
				List<String> m = new ArrayList<>();
				for (JsonElement k : o.getAsJsonArray("match")) m.add(k.getAsString());
				regions.add(new Region(str(o, "name"), str(o, "parent"), List.copyOf(m)));
			}
		}
		return new ShardData(format, generated, infos, shards, levels, recipes, regions);
	}

	private static Shard shard(int index, JsonObject o) {
		JsonObject t = o.getAsJsonObject("texture");
		Shard.Texture tex = new Shard.Texture(Shard.Texture.Kind.valueOf(str(t, "kind")), str(t, "value"), str(t, "skullId"), str(t, "model"));
		List<Effect> effects = new ArrayList<>();
		for (JsonElement e : o.getAsJsonArray("effects")) {
			JsonObject x = e.getAsJsonObject();
			effects.add(new Effect(str(x, "stat"), x.get("l1").getAsDouble(), x.get("l10").getAsDouble(),
					Effect.Unit.valueOf(str(x, "unit")), orEmpty(str(x, "condition")), Effect.Kind.valueOf(str(x, "kind")),
					Effect.Scaling.valueOf(str(x, "scaling"))));
		}
		List<Source> sources = new ArrayList<>();
		for (JsonElement e : o.getAsJsonArray("sources")) {
			JsonObject x = e.getAsJsonObject();
			sources.add(new Source(Source.Kind.valueOf(str(x, "kind")), str(x, "raw"), str(x, "island"),
					x.has("islandVerified") && x.get("islandVerified").getAsBoolean(), str(x, "location"), str(x, "mob"),
					str(x, "npc"), str(x, "tool"), str(x, "note"),
					x.has("activity") ? Source.Activity.valueOf(str(x, "activity")) : Source.Activity.NONE, str(x, "condition")));
		}
		List<String> fams = new ArrayList<>();
		for (JsonElement e : o.getAsJsonArray("families")) fams.add(e.getAsString());
		JsonArray cr = o.getAsJsonArray("chameleonResults");
		int[] cham = new int[cr.size()];
		for (int i = 0; i < cham.length; i++) cham[i] = cr.get(i).getAsInt();
		JsonElement rate = o.get("rate");
		return new Shard(index, str(o, "id"), str(o, "name"), str(o, "bazaar"), str(o, "internal"), str(o, "attrKey"),
				str(o, "attrName"), Rarity.valueOf(str(o, "rarity")), Category.valueOf(str(o, "category")), List.copyOf(fams),
				str(o, "skill"), tex, str(o, "wiki"), o.get("fuseAmount").getAsInt(), o.get("syphonable").getAsBoolean(),
				o.get("fusionObtainable").getAsBoolean(), o.get("chameleon").getAsBoolean(), o.get("idResult").getAsInt(), cham,
				orEmpty(str(o, "input1")), orEmpty(str(o, "input2")), orEmpty(str(o, "effectText")), List.copyOf(effects),
				List.copyOf(sources), rate == null || rate.isJsonNull() ? null : rate.getAsDouble());
	}

	/** Format siehe tools/build_data.py (write_recipes). */
	private static Recipes recipes(InputStream gz, int n) throws IOException {
		try (DataInputStream in = new DataInputStream(new java.io.BufferedInputStream(new GZIPInputStream(gz), 1 << 16))) {
			byte[] magic = new byte[4];
			in.readFully(magic);
			if (magic[0] != 'S' || magic[1] != 'K' || magic[2] != 'A' || magic[3] != 'R') throw new IOException("bad recipes file");
			int version = in.readUnsignedShort();
			if (version != FORMAT) throw new IOException("unsupported recipes format " + version);
			int count = in.readUnsignedShort();
			if (count != n) throw new IOException("recipes for " + count + " shards, data has " + n);
			in.readInt(); // Gesamtzahl (nur zur Info)
			int[][] byResult = new int[n][];
			for (int r = 0; r < n; r++) {
				int k = in.readInt();
				int[] l = new int[k];
				for (int i = 0; i < k; i++) {
					int amt = in.readUnsignedByte();
					int a = in.readUnsignedShort(), b = in.readUnsignedShort();
					if (a >= n || b >= n) throw new IOException("recipe index out of range");
					l[i] = Recipes.pack(amt, a, b);
				}
				byResult[r] = l;
			}
			return new Recipes(byResult);
		}
	}

	private static String str(JsonObject o, String k) {
		JsonElement e = o.get(k);
		return e == null || e.isJsonNull() ? null : e.getAsString();
	}

	private static String orEmpty(String s) {
		return s == null ? "" : s;
	}
}
