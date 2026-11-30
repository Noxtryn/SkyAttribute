package dev.skyattribute.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.skyattribute.SkyAttribute;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.TreeMap;
import java.util.TreeSet;

/**
 * Was die Mod über das SkyBlock-Profil weiß (aus Tab-Liste, Scoreboard und Menüs gelesen), je Profil in
 * config/skyattribute/skyblock/&lt;profil&gt;.json: SkyBlock-Level, Skill-Level, Slayer-Level, Hunter Fortune, welche
 * Attribute an sind, und der Sync-Stand je Quelle (wann zuletzt gelesen, welche Seiten der Hunting Box).
 * Das Profil selbst und die Insel gelten nur für die laufende Sitzung.
 */
public final class GameStore {
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	private static String profile;
	private static String island;
	private static State state;
	private static int revision;
	private static volatile boolean inSkyBlock;

	/** Scoreboard-Titel enthält "SKYBLOCK" (laufende Sitzung). */
	public static boolean inSkyBlock() {
		return inSkyBlock;
	}

	public static void inSkyBlock(boolean v) {
		inSkyBlock = v;
	}

	/** Sync-Stand einer Quelle. */
	public static final class Sync {
		public long time;
		public String detail = "";
		public TreeSet<Integer> pages = new TreeSet<>();
		public int totalPages;
		public long pagesSince;
	}

	public static final class State {
		public int skyblockLevel = -1;
		public int hunterFortune = -1;
		/** Woher Hunter Fortune stammt ("Tab list", Menütitel) und wann gelesen. */
		public String hunterFortuneSource = "";
		public long hunterFortuneTime;
		/** Aus dem Attribute Menu: gefunden / maximiert / insgesamt (-1 = nicht gelesen). */
		public int attributesFound = -1, attributesMaxed = -1, attributesTotal = -1;
		public final Map<String, Integer> skills = new TreeMap<>();
		public final Map<String, Integer> slayer = new LinkedHashMap<>();
		public final Map<String, Boolean> attributeEnabled = new TreeMap<>();
		public final Map<String, Sync> sync = new TreeMap<>();
		/** Gemessene Raten je Shard: {gezählte Shards, aktive Millisekunden}. */
		public final Map<String, long[]> rates = new TreeMap<>();
		/** Fallen (Phase 14) und die Milestones aus David's Cloak; beide je Profil. */
		public dev.skyattribute.hunt.TrapBook traps = new dev.skyattribute.hunt.TrapBook();
		public dev.skyattribute.hunt.Milestones milestones = new dev.skyattribute.hunt.Milestones();
	}

	private GameStore() {}

	public static int revision() {
		return revision;
	}

	/** Erkanntes SkyBlock-Profil oder null (dann wird nichts überschrieben). */
	public static String profile() {
		return profile;
	}

	public static String island() {
		return island;
	}

	public static State state() {
		if (state == null) state = load(profile);
		return state;
	}

	/** Vergisst alles im Speicher (Sandbox des Selbsttests). */
	public static void reset() {
		profile = null;
		island = null;
		state = null;
		revision++;
	}

	/** Profil gelesen: Daten dieses Profils laden, Bestand wechseln. */
	public static void setProfile(String name) {
		if (name == null || name.equals(profile)) return;
		profile = name;
		state = load(name);
		StockStore.switchProfile(name);
		revision++;
		SkyAttribute.LOG.info("SkyAttribute: SkyBlock profile detected");
	}

	public static void setIsland(String name) {
		if (name == null || name.equals(island)) return;
		island = name;
		revision++;
	}

	public static Sync sync(String source) {
		return state().sync.computeIfAbsent(source, k -> new Sync());
	}

	/** Nach Änderungen an {@link #state()} aufrufen: zählt hoch und speichert (nur mit bekanntem Profil). */
	public static void changed() {
		revision++;
		if (profile != null) save();
	}

	private static Path file(String p) {
		String safe = (p == null ? "unknown" : p).replaceAll("[^A-Za-z0-9_-]", "_");
		return ModPaths.root().resolve("skyblock").resolve(safe + ".json");
	}

	private static State load(String p) {
		State s = new State();
		if (p == null) return s;
		Path f = file(p);
		if (!Files.isRegularFile(f)) return s;
		try {
			JsonObject o = JsonParser.parseString(Files.readString(f, StandardCharsets.UTF_8)).getAsJsonObject();
			if (o.has("skyblockLevel")) s.skyblockLevel = o.get("skyblockLevel").getAsInt();
			if (o.has("hunterFortune")) s.hunterFortune = o.get("hunterFortune").getAsInt();
			if (o.has("hunterFortuneSource")) s.hunterFortuneSource = o.get("hunterFortuneSource").getAsString();
			if (o.has("hunterFortuneTime")) s.hunterFortuneTime = o.get("hunterFortuneTime").getAsLong();
			if (o.has("attributesFound")) s.attributesFound = o.get("attributesFound").getAsInt();
			if (o.has("attributesMaxed")) s.attributesMaxed = o.get("attributesMaxed").getAsInt();
			if (o.has("attributesTotal")) s.attributesTotal = o.get("attributesTotal").getAsInt();
			if (o.get("skills") instanceof JsonObject m) for (var e : m.entrySet()) s.skills.put(e.getKey(), e.getValue().getAsInt());
			if (o.get("slayer") instanceof JsonObject m) for (var e : m.entrySet()) s.slayer.put(e.getKey(), e.getValue().getAsInt());
			if (o.get("attributeEnabled") instanceof JsonObject m) {
				for (var e : m.entrySet()) s.attributeEnabled.put(e.getKey(), e.getValue().getAsBoolean());
			}
			if (o.get("traps") instanceof JsonObject t) s.traps = dev.skyattribute.hunt.TrapBook.fromJson(t);
			if (o.get("milestones") instanceof JsonObject t) s.milestones = dev.skyattribute.hunt.Milestones.fromJson(t);
			if (o.get("rates") instanceof JsonObject m) {
				for (var e : m.entrySet()) {
					if (e.getValue() instanceof com.google.gson.JsonArray a && a.size() == 2) {
						s.rates.put(e.getKey(), new long[] {a.get(0).getAsLong(), a.get(1).getAsLong()});
					}
				}
			}
			if (o.get("sync") instanceof JsonObject m) {
				for (Map.Entry<String, JsonElement> e : m.entrySet()) {
					if (!(e.getValue() instanceof JsonObject v)) continue;
					Sync y = new Sync();
					y.time = v.has("time") ? v.get("time").getAsLong() : 0;
					y.detail = v.has("detail") ? v.get("detail").getAsString() : "";
					y.totalPages = v.has("totalPages") ? v.get("totalPages").getAsInt() : 0;
					y.pagesSince = v.has("pagesSince") ? v.get("pagesSince").getAsLong() : 0;
					if (v.get("pages") instanceof com.google.gson.JsonArray a) for (JsonElement x : a) y.pages.add(x.getAsInt());
					s.sync.put(e.getKey(), y);
				}
			}
		} catch (Exception e) {
			SkyAttribute.LOG.warn("skyblock profile file unreadable, starting empty", e);
			try {
				Files.move(f, f.resolveSibling(f.getFileName() + ".broken"), StandardCopyOption.REPLACE_EXISTING);
			} catch (IOException ignored) {
			}
		}
		return s;
	}

	private static void save() {
		try {
			Path f = file(profile);
			ModPaths.ensure(f.getParent());
			State s = state();
			JsonObject o = new JsonObject();
			o.addProperty("version", 1);
			o.addProperty("skyblockLevel", s.skyblockLevel);
			o.addProperty("hunterFortune", s.hunterFortune);
			o.addProperty("hunterFortuneSource", s.hunterFortuneSource);
			o.addProperty("hunterFortuneTime", s.hunterFortuneTime);
			o.addProperty("attributesFound", s.attributesFound);
			o.addProperty("attributesMaxed", s.attributesMaxed);
			o.addProperty("attributesTotal", s.attributesTotal);
			JsonObject sk = new JsonObject();
			s.skills.forEach(sk::addProperty);
			o.add("skills", sk);
			JsonObject sl = new JsonObject();
			s.slayer.forEach(sl::addProperty);
			o.add("slayer", sl);
			JsonObject en = new JsonObject();
			s.attributeEnabled.forEach(en::addProperty);
			o.add("attributeEnabled", en);
			JsonObject ra = new JsonObject();
			s.rates.forEach((k, v) -> {
				com.google.gson.JsonArray a = new com.google.gson.JsonArray();
				a.add(v[0]);
				a.add(v[1]);
				ra.add(k, a);
			});
			o.add("rates", ra);
			o.add("traps", s.traps.toJson());
			o.add("milestones", s.milestones.toJson());
			JsonObject sy = new JsonObject();
			s.sync.forEach((k, v) -> {
				JsonObject x = new JsonObject();
				x.addProperty("time", v.time);
				x.addProperty("detail", v.detail);
				x.addProperty("totalPages", v.totalPages);
				x.addProperty("pagesSince", v.pagesSince);
				com.google.gson.JsonArray a = new com.google.gson.JsonArray();
				v.pages.forEach(a::add);
				x.add("pages", a);
				sy.add(k, x);
			});
			o.add("sync", sy);
			Path tmp = f.resolveSibling(f.getFileName() + ".tmp");
			Files.writeString(tmp, GSON.toJson(o), StandardCharsets.UTF_8);
			Files.move(tmp, f, StandardCopyOption.REPLACE_EXISTING);
		} catch (IOException e) {
			SkyAttribute.LOG.warn("skyblock profile could not be saved", e);
		}
	}
}
