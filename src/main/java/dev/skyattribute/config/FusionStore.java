package dev.skyattribute.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.skyattribute.SkyAttribute;
import dev.skyattribute.fusionhelp.FuseProgress;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;

/**
 * Fortschritt des Fusion-Helfers je SkyBlock-Profil ({@code fusion/<profil>.json}), darin je Plan-Profil die gezählten
 * Schritte. Tolerant gegenüber kaputten Dateien (werden als .broken beiseitegelegt). Einträge ohne Zählung seit 30 Tagen
 * fallen weg.
 */
public final class FusionStore {
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	private static final long MAX_AGE = 30L * 24 * 3600 * 1000;
	private static final Map<String, FuseProgress> PLANS = new HashMap<>();
	private static final Map<String, Integer> SAVED = new HashMap<>();
	private static String loadedFor = "\u0000";

	private FusionStore() {}

	/** Fortschritt für dieses Plan-Profil im aktuellen SkyBlock-Profil (ohne erkanntes Profil: nur im Speicher). */
	public static synchronized FuseProgress get(String plan) {
		String prof = GameStore.profile();
		if (!Objects.equals(prof, loadedFor)) load(prof);
		return PLANS.computeIfAbsent(plan == null ? "" : plan, k -> new FuseProgress());
	}

	/** Speichern, wenn sich etwas geändert hat (aus dem Tick, billig). */
	public static synchronized void saveIfChanged() {
		if (GameStore.profile() == null || !Objects.equals(GameStore.profile(), loadedFor)) return;
		boolean changed = false;
		for (Map.Entry<String, FuseProgress> e : PLANS.entrySet()) {
			if (!Objects.equals(SAVED.get(e.getKey()), e.getValue().revision)) changed = true;
		}
		if (!changed) return;
		save();
	}

	/** Selbsttest/Sandbox: alles vergessen. */
	public static synchronized void reset() {
		PLANS.clear();
		SAVED.clear();
		loadedFor = "\u0000";
	}

	private static Path file(String p) {
		String safe = (p == null ? "unknown" : p).replaceAll("[^A-Za-z0-9_-]", "_");
		return ModPaths.root().resolve("fusion").resolve(safe + ".json");
	}

	private static void load(String prof) {
		PLANS.clear();
		SAVED.clear();
		loadedFor = prof;
		if (prof == null) return;
		Path f = file(prof);
		if (!Files.isRegularFile(f)) return;
		try {
			JsonObject o = JsonParser.parseString(Files.readString(f, StandardCharsets.UTF_8)).getAsJsonObject();
			JsonObject plans = o.has("plans") && o.get("plans").isJsonObject() ? o.getAsJsonObject("plans") : new JsonObject();
			long now = System.currentTimeMillis();
			for (Map.Entry<String, JsonElement> pe : plans.entrySet()) {
				if (!pe.getValue().isJsonObject()) continue;
				FuseProgress p = new FuseProgress();
				for (Map.Entry<String, JsonElement> se : pe.getValue().getAsJsonObject().entrySet()) {
					if (!se.getValue().isJsonObject()) continue;
					JsonObject x = se.getValue().getAsJsonObject();
					FuseProgress.Rec r = new FuseProgress.Rec();
					r.a = str(x, "a");
					r.b = str(x, "b");
					r.result = str(x, "result");
					r.aPer = num(x, "aPer");
					r.bPer = num(x, "bPer");
					r.outPer = num(x, "outPer");
					r.done = Math.max(0, num(x, "done"));
					r.reached = x.has("reached") && x.get("reached").getAsBoolean();
					r.hinted = x.has("hinted") && x.get("hinted").getAsBoolean();
					r.updated = x.has("updated") ? x.get("updated").getAsLong() : now;
					if (!r.a.isEmpty() && !r.b.isEmpty() && !r.result.isEmpty()) p.steps.put(se.getKey(), r);
				}
				p.prune(now, MAX_AGE);
				PLANS.put(pe.getKey(), p);
				SAVED.put(pe.getKey(), p.revision);
			}
		} catch (Exception e) {
			SkyAttribute.LOG.warn("fusion progress file unreadable, starting empty", e);
			try {
				Files.move(f, f.resolveSibling(f.getFileName() + ".broken"), StandardCopyOption.REPLACE_EXISTING);
			} catch (IOException ignored) {
			}
		}
	}

	private static void save() {
		try {
			Path f = file(loadedFor);
			ModPaths.ensure(f.getParent());
			JsonObject plans = new JsonObject();
			for (Map.Entry<String, FuseProgress> pe : PLANS.entrySet()) {
				JsonObject steps = new JsonObject();
				pe.getValue().steps.forEach((k, r) -> {
					JsonObject x = new JsonObject();
					x.addProperty("a", r.a);
					x.addProperty("b", r.b);
					x.addProperty("result", r.result);
					x.addProperty("aPer", r.aPer);
					x.addProperty("bPer", r.bPer);
					x.addProperty("outPer", r.outPer);
					x.addProperty("done", r.done);
					x.addProperty("reached", r.reached);
					x.addProperty("hinted", r.hinted);
					x.addProperty("updated", r.updated);
					steps.add(k, x);
				});
				plans.add(pe.getKey(), steps);
				SAVED.put(pe.getKey(), pe.getValue().revision);
			}
			JsonObject o = new JsonObject();
			o.addProperty("version", 1);
			o.add("plans", plans);
			Path tmp = f.resolveSibling(f.getFileName() + ".tmp");
			Files.writeString(tmp, GSON.toJson(o), StandardCharsets.UTF_8);
			Files.move(tmp, f, StandardCopyOption.REPLACE_EXISTING);
		} catch (IOException e) {
			SkyAttribute.LOG.warn("fusion progress could not be saved", e);
		}
	}

	private static String str(JsonObject o, String k) {
		return o.has(k) && o.get(k).isJsonPrimitive() ? o.get(k).getAsString() : "";
	}

	private static int num(JsonObject o, String k) {
		try {
			return o.has(k) ? o.get(k).getAsInt() : 0;
		} catch (Exception e) {
			return 0;
		}
	}
}
