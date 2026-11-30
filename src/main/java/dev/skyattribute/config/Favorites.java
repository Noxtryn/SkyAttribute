package dev.skyattribute.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.skyattribute.SkyAttribute;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Set;

/**
 * Favoriten-Shards (Shard-IDs) in config/skyattribute/favorites.json, getrennt von den Einstellungen.
 * Tolerant: fehlende oder kaputte Datei = keine Favoriten (kaputte wird als favorites.broken.json gesichert).
 */
public final class Favorites {
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	private static Set<String> ids;
	private static int revision;

	private Favorites() {}

	private static Path file() {
		return ModPaths.root().resolve("favorites.json");
	}

	/** Vergisst die Favoriten im Speicher (Sandbox des Selbsttests). */
	public static void reset() {
		ids = null;
		revision++;
	}

	private static Set<String> ids() {
		if (ids == null) load();
		return ids;
	}

	public static Set<String> all() {
		return Collections.unmodifiableSet(ids());
	}

	public static boolean contains(String id) {
		return ids().contains(id);
	}

	/** Zählt jede Änderung (Übersicht filtert neu, wenn "nur Favoriten" an ist). */
	public static int revision() {
		return revision;
	}

	public static void toggle(String id) {
		if (!ids().remove(id)) ids().add(id);
		revision++;
		save();
	}

	private static void load() {
		ids = new LinkedHashSet<>();
		Path f = file();
		if (!Files.isRegularFile(f)) return;
		try {
			JsonElement el = JsonParser.parseString(Files.readString(f, StandardCharsets.UTF_8));
			if (el.isJsonObject() && el.getAsJsonObject().get("shards") instanceof JsonArray arr) {
				for (JsonElement e : arr) if (e.isJsonPrimitive()) ids.add(e.getAsString());
			}
		} catch (Exception e) {
			SkyAttribute.LOG.warn("favorites.json unreadable, starting empty", e);
			try {
				Files.move(f, f.resolveSibling("favorites.broken.json"), StandardCopyOption.REPLACE_EXISTING);
			} catch (IOException ignored) {
			}
		}
	}

	private static void save() {
		try {
			ModPaths.ensure(ModPaths.root());
			JsonObject o = new JsonObject();
			o.addProperty("version", 1);
			JsonArray arr = new JsonArray();
			for (String id : ids) arr.add(id);
			o.add("shards", arr);
			Path tmp = file().resolveSibling("favorites.json.tmp");
			Files.writeString(tmp, GSON.toJson(o), StandardCharsets.UTF_8);
			Files.move(tmp, file(), StandardCopyOption.REPLACE_EXISTING);
		} catch (IOException e) {
			SkyAttribute.LOG.warn("favorites.json could not be saved", e);
		}
	}
}
