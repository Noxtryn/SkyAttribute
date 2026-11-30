package dev.skyattribute.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.skyattribute.SkyAttribute;
import dev.skyattribute.guide.Spots;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Gelernte Stellen der Führung je SkyBlock-Profil: guide/&lt;profil&gt;.json (Shard-ID → Stellen mit Insel, Punkt, Gewicht, Zeit).
 * Nur Koordinaten und Zähler, keine Namen. Schreiben erst temporär, dann umbenennen; kaputte Datei wird beiseitegelegt.
 */
public final class GuideStore {
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	private static String loadedFor;
	private static Spots spots = new Spots();
	private static int savedRevision;

	private GuideStore() {}

	/** Stellen des aktuellen Profils (ohne erkanntes Profil: nur im Speicher). */
	public static synchronized Spots get() {
		String p = GameStore.profile();
		if (p == null) p = "";
		if (!p.equals(loadedFor)) {
			loadedFor = p;
			spots = p.isEmpty() ? new Spots() : read(file(p));
			savedRevision = spots.revision();
		}
		return spots;
	}

	/** Speichern, wenn sich etwas geändert hat (höchstens einmal je Aufruf; der Aufrufer ruft selten). */
	public static synchronized void saveIfChanged() {
		if (loadedFor == null || loadedFor.isEmpty() || spots.revision() == savedRevision) return;
		savedRevision = spots.revision();
		write(file(loadedFor), spots);
	}

	static Path file(String profile) {
		return ModPaths.root().resolve("guide").resolve(profile.replaceAll("[^A-Za-z0-9_-]", "_") + ".json");
	}

	static Spots read(Path f) {
		Spots s = new Spots();
		if (!Files.exists(f)) return s;
		try {
			JsonObject o = JsonParser.parseString(Files.readString(f, StandardCharsets.UTF_8)).getAsJsonObject();
			JsonObject by = o.getAsJsonObject("spots");
			if (by == null) return s;
			for (Map.Entry<String, JsonElement> e : by.entrySet()) {
				List<Spots.Spot> list = new ArrayList<>();
				for (JsonElement x : e.getValue().getAsJsonArray()) {
					JsonObject p = x.getAsJsonObject();
					list.add(new Spots.Spot(p.get("island").getAsString(), p.get("x").getAsDouble(), p.get("y").getAsDouble(), p.get("z").getAsDouble(),
							p.has("weight") ? p.get("weight").getAsInt() : 1, p.has("seen") ? p.get("seen").getAsLong() : 0));
				}
				s.put(e.getKey(), list);
			}
		} catch (Exception ex) {
			try {
				Files.move(f, f.resolveSibling(f.getFileName() + ".broken"), StandardCopyOption.REPLACE_EXISTING);
			} catch (Exception ignored) {
				// bleibt liegen; beim nächsten Speichern überschrieben
			}
			SkyAttribute.LOG.warn("SkyAttribute: guide spots unreadable, starting empty");
		}
		return s;
	}

	static void write(Path f, Spots s) {
		try {
			ModPaths.ensure(f.getParent());
			JsonObject o = new JsonObject();
			o.addProperty("version", 1);
			JsonObject by = new JsonObject();
			s.all().forEach((id, list) -> {
				JsonArray a = new JsonArray();
				for (Spots.Spot p : list) {
					JsonObject x = new JsonObject();
					x.addProperty("island", p.island());
					x.addProperty("x", Math.round(p.x() * 10) / 10.0);
					x.addProperty("y", Math.round(p.y() * 10) / 10.0);
					x.addProperty("z", Math.round(p.z() * 10) / 10.0);
					x.addProperty("weight", p.weight());
					x.addProperty("seen", p.seen());
					a.add(x);
				}
				by.add(id, a);
			});
			o.add("spots", by);
			Path tmp = f.resolveSibling(f.getFileName() + ".tmp");
			Files.writeString(tmp, GSON.toJson(o), StandardCharsets.UTF_8);
			Files.move(tmp, f, StandardCopyOption.REPLACE_EXISTING);
		} catch (Exception e) {
			SkyAttribute.LOG.warn("SkyAttribute: could not save guide spots ({})", e.getClass().getSimpleName());
		}
	}
}
