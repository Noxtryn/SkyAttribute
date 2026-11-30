package dev.skyattribute.config;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.skyattribute.SkyAttribute;
import dev.skyattribute.planner.PlanProfile;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.stream.Stream;

/**
 * Plan-Profile in config/skyattribute/plans/: je Profil eine Datei (Version + Migration in {@link PlanProfile}),
 * dazu index.json mit dem aktiven Profil und der Reihenfolge. Der Bestand gehört nicht dazu.
 */
public final class PlanStore {
	private static final List<PlanProfile> PROFILES = new ArrayList<>();
	private static PlanProfile active;
	private static int revision;
	private static boolean loaded;

	private PlanStore() {}

	private static Path dir() {
		return ModPaths.root().resolve("plans");
	}

	private static void ensureLoaded() {
		if (loaded) return;
		loaded = true;
		String activeName = null;
		try {
			Path idx = dir().resolve("index.json");
			List<String> order = new ArrayList<>();
			if (Files.isRegularFile(idx)) {
				JsonObject o = JsonParser.parseString(Files.readString(idx, StandardCharsets.UTF_8)).getAsJsonObject();
				if (o.has("active")) activeName = o.get("active").getAsString();
				if (o.get("order") instanceof JsonArray a) for (JsonElement e : a) order.add(e.getAsString());
			}
			if (Files.isDirectory(dir())) {
				List<Path> files;
				try (Stream<Path> s = Files.list(dir())) {
					files = s.filter(p -> p.getFileName().toString().endsWith(".json") && !p.getFileName().toString().equals("index.json")).sorted().toList();
				}
				for (Path f : files) {
					try {
						PROFILES.add(PlanProfile.fromJson(Files.readString(f, StandardCharsets.UTF_8)));
					} catch (Exception e) {
						SkyAttribute.LOG.warn("plan file unreadable, skipped: " + f.getFileName(), e);
						Files.move(f, f.resolveSibling(f.getFileName() + ".broken"), StandardCopyOption.REPLACE_EXISTING);
					}
				}
				PROFILES.sort((a, b) -> Integer.compare(pos(order, a.name), pos(order, b.name)));
			}
		} catch (Exception e) {
			SkyAttribute.LOG.warn("plans could not be read", e);
		}
		if (PROFILES.isEmpty()) {
			PlanProfile p = new PlanProfile("Main goals");
			PROFILES.add(p);
			save(p);
		}
		active = find(activeName);
		if (active == null) active = PROFILES.get(0);
		saveIndex();
	}

	private static int pos(List<String> order, String name) {
		int i = order.indexOf(name);
		return i < 0 ? Integer.MAX_VALUE : i;
	}

	public static PlanProfile active() {
		ensureLoaded();
		return active;
	}

	public static List<PlanProfile> all() {
		ensureLoaded();
		return List.copyOf(PROFILES);
	}

	/** Zählt jede Änderung (Ziele, Schalter, Profile). */
	public static int revision() {
		return revision;
	}

	private static PlanProfile find(String name) {
		if (name == null) return null;
		for (PlanProfile p : PROFILES) if (p.name.equals(name)) return p;
		return null;
	}

	/** Freier Name (hängt " 2", " 3" … an). */
	public static String freeName(String base) {
		ensureLoaded();
		String n = base;
		for (int i = 2; find(n) != null; i++) n = base + " " + i;
		return n;
	}

	public static void switchTo(PlanProfile p) {
		ensureLoaded();
		active = p;
		changed(null);
	}

	public static PlanProfile create(String name) {
		ensureLoaded();
		PlanProfile p = new PlanProfile(freeName(name.isBlank() ? "Plan" : name.trim()));
		PROFILES.add(p);
		active = p;
		changed(p);
		return p;
	}

	public static PlanProfile duplicate(PlanProfile src) {
		ensureLoaded();
		PlanProfile p = src.copy(freeName(src.name + " copy"));
		PROFILES.add(PROFILES.indexOf(src) + 1, p);
		active = p;
		changed(p);
		return p;
	}

	public static void rename(PlanProfile p, String name) {
		ensureLoaded();
		if (name == null || name.isBlank() || name.trim().equals(p.name)) return;
		deleteFile(p);
		p.name = freeName(name.trim());
		changed(p);
	}

	/** Löscht ein Profil (das letzte bleibt immer). */
	public static boolean delete(PlanProfile p) {
		ensureLoaded();
		if (PROFILES.size() <= 1) return false;
		PROFILES.remove(p);
		deleteFile(p);
		if (active == p) active = PROFILES.get(0);
		changed(null);
		return true;
	}

	/** Importiertes Profil als NEUES Profil anlegen (nie ein vorhandenes überschreiben) und dorthin wechseln. */
	public static PlanProfile importProfile(PlanProfile p) {
		ensureLoaded();
		p.name = freeName(p.name == null || p.name.isBlank() ? "Imported plan" : p.name.trim());
		PROFILES.add(p);
		active = p;
		changed(p);
		return p;
	}

	/** Alle Profile als JSON und das aktive (für "Undo" des Assistenten). */
	public static Object snapshot() {
		ensureLoaded();
		return new Object[] {PROFILES.stream().map(PlanProfile::toJson).toList(), active.name};
	}

	@SuppressWarnings("unchecked")
	public static void restore(Object snap) {
		ensureLoaded();
		Object[] s = (Object[]) snap;
		List<String> json = (List<String>) s[0];
		for (PlanProfile p : PROFILES) deleteFile(p);
		PROFILES.clear();
		for (String j : json) PROFILES.add(PlanProfile.fromJson(j));
		active = find((String) s[1]);
		if (active == null) active = PROFILES.get(0);
		revision++;
		for (PlanProfile p : PROFILES) save(p);
		saveIndex();
	}

	/** Vergisst alles im Speicher; beim nächsten Zugriff wird neu gelesen (Sandbox des Selbsttests). */
	public static void reset() {
		PROFILES.clear();
		active = null;
		loaded = false;
		revision++;
	}

	/** Nach jeder Änderung an Zielen oder Schaltern des aktiven Profils aufrufen. */
	public static void changed() {
		changed(active());
	}

	private static void changed(PlanProfile p) {
		revision++;
		if (p != null) save(p);
		saveIndex();
	}

	private static String slug(String name) {
		String s = name.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9_-]+", "_").replaceAll("^_|_$", "");
		return s.isEmpty() ? "plan" : s;
	}

	private static Path file(PlanProfile p) {
		return dir().resolve(slug(p.name) + ".json");
	}

	private static void deleteFile(PlanProfile p) {
		try {
			Files.deleteIfExists(file(p));
		} catch (IOException e) {
			SkyAttribute.LOG.warn("plan file could not be deleted", e);
		}
	}

	private static void save(PlanProfile p) {
		try {
			ModPaths.ensure(dir());
			Path f = file(p), tmp = f.resolveSibling(f.getFileName() + ".tmp");
			Files.writeString(tmp, p.toJson(), StandardCharsets.UTF_8);
			Files.move(tmp, f, StandardCopyOption.REPLACE_EXISTING);
		} catch (IOException e) {
			SkyAttribute.LOG.warn("plan could not be saved", e);
		}
	}

	private static void saveIndex() {
		try {
			ModPaths.ensure(dir());
			JsonObject o = new JsonObject();
			o.addProperty("version", 1);
			o.addProperty("active", active == null ? "" : active.name);
			JsonArray order = new JsonArray();
			for (PlanProfile p : PROFILES) order.add(p.name);
			o.add("order", order);
			Files.writeString(dir().resolve("index.json"), o.toString(), StandardCharsets.UTF_8);
		} catch (IOException e) {
			SkyAttribute.LOG.warn("plan index could not be saved", e);
		}
	}
}
