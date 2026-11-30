package dev.skyattribute.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.skyattribute.SkyAttribute;
import dev.skyattribute.data.Source;
import dev.skyattribute.fusion.Playstyle;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Map;

/** Playstyle in config/skyattribute/playstyle.json (tolerant gegenüber alten/kaputten Dateien). */
public final class PlaystyleStore {
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	private static Playstyle current;
	private static int revision;

	private PlaystyleStore() {}

	public static Playstyle get() {
		if (current == null) load();
		return current;
	}

	public static int revision() {
		return revision;
	}

	/** Vergisst den Playstyle im Speicher (Sandbox des Selbsttests). */
	public static void reset() {
		current = null;
		revision++;
	}

	/** Stellt einen Playstyle wieder her ("Undo"). */
	public static void restore(Playstyle p) {
		Playstyle cur = get();
		cur.excludedActivities.clear();
		cur.excludedActivities.addAll(p.excludedActivities);
		cur.excludedIslands.clear();
		cur.excludedIslands.addAll(p.excludedIslands);
		cur.excludedShards.clear();
		cur.excludedShards.addAll(p.excludedShards);
		cur.customRates.clear();
		cur.customRates.putAll(p.customRates);
		changed();
	}

	/** Gemessene Raten setzen (nicht gespeichert hier; zählt hoch, damit Aufwand und Plan neu rechnen). */
	public static void measured(java.util.Map<String, Double> rates) {
		Playstyle p = get();
		if (p.measuredRates.equals(rates)) return;
		p.measuredRates.clear();
		p.measuredRates.putAll(rates);
		revision++;
	}

	/** Nach jeder Änderung am Playstyle aufrufen: speichert und zählt hoch. */
	public static void changed() {
		revision++;
		save();
	}

	private static Path file() {
		return ModPaths.root().resolve("playstyle.json");
	}

	private static void load() {
		current = new Playstyle();
		Path f = file();
		if (!Files.isRegularFile(f)) return;
		try {
			JsonObject o = JsonParser.parseString(Files.readString(f, StandardCharsets.UTF_8)).getAsJsonObject();
			if (o.get("excludedActivities") instanceof JsonArray a) {
				for (JsonElement e : a) {
					try {
						current.excludedActivities.add(Source.Activity.valueOf(e.getAsString()));
					} catch (IllegalArgumentException ignored) {
					}
				}
			}
			if (o.get("excludedIslands") instanceof JsonArray a) for (JsonElement e : a) current.excludedIslands.add(e.getAsString());
			if (o.get("excludedShards") instanceof JsonArray a) for (JsonElement e : a) current.excludedShards.add(e.getAsString());
			if (o.get("customRates") instanceof JsonObject r) {
				for (Map.Entry<String, JsonElement> e : r.entrySet()) {
					double v = e.getValue().getAsDouble();
					if (v > 0) current.customRates.put(e.getKey(), v);
				}
			}
		} catch (Exception e) {
			SkyAttribute.LOG.warn("playstyle.json unreadable, using defaults", e);
			try {
				Files.move(f, f.resolveSibling("playstyle.broken.json"), StandardCopyOption.REPLACE_EXISTING);
			} catch (IOException ignored) {
			}
		}
	}

	private static void save() {
		try {
			ModPaths.ensure(ModPaths.root());
			JsonObject o = new JsonObject();
			o.addProperty("version", 1);
			JsonArray act = new JsonArray();
			current.excludedActivities.forEach(a -> act.add(a.name()));
			o.add("excludedActivities", act);
			JsonArray isl = new JsonArray();
			current.excludedIslands.forEach(isl::add);
			o.add("excludedIslands", isl);
			JsonArray sh = new JsonArray();
			current.excludedShards.forEach(sh::add);
			o.add("excludedShards", sh);
			JsonObject rates = new JsonObject();
			new java.util.TreeMap<>(current.customRates).forEach(rates::addProperty);
			o.add("customRates", rates);
			Path tmp = file().resolveSibling("playstyle.json.tmp");
			Files.writeString(tmp, GSON.toJson(o), StandardCharsets.UTF_8);
			Files.move(tmp, file(), StandardCopyOption.REPLACE_EXISTING);
		} catch (IOException e) {
			SkyAttribute.LOG.warn("playstyle.json could not be saved", e);
		}
	}
}
