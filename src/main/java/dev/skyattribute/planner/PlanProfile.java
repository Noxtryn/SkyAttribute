package dev.skyattribute.planner;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.skyattribute.data.ShardData;
import dev.skyattribute.fusion.FusionCalculator;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Ein Plan-Profil: Ziele (mit Reihenfolge), festgehaltene Rezepte und die Schalter der Rechnung.
 * Der Bestand gehört NICHT dazu (er bleibt beim SkyBlock-Profil). JSON mit Version und Migration; ohne Minecraft.
 */
public final class PlanProfile {
	public static final int VERSION = 1;

	/** Festgehaltenes Rezept als Shard-IDs (stabil über Daten-Updates). */
	public record PinSpec(boolean direct, String a, String b, int amount) {}

	public String name;
	public final List<Goal> goals = new ArrayList<>();
	public final Map<String, PinSpec> pins = new LinkedHashMap<>();
	/** Hunter Fortune von Hand (je 100 ein zusätzlicher Shard pro Fang). SCHÄTZUNG für die Zeit. */
	public int hunterFortune;
	/** Pure Reptile in der Rechnung (Erwartungswert doppelter Ergebnisse bei Reptil-Fusionen). */
	public boolean pureReptile;
	/** Chance in Prozent (0..100), wenn Pure Reptile an ist. */
	public double pureReptileChance = 10;
	/** Mein Hunting-Level von Hand (für die Syphon-Warnung). */
	public int huntingLevel;
	/** Hunter Fortune und Hunting-Level kommen aus dem gelesenen Profil (bis man sie von Hand ändert). */
	public boolean switchesFromGame = true;

	public PlanProfile(String name) {
		this.name = name;
	}

	public List<Goal> activeGoals() {
		return goals.stream().filter(g -> !g.paused).toList();
	}

	/** Festgehaltene Rezepte als Indizes für den Rechner (unbekannte IDs fallen weg). */
	public Map<Integer, FusionCalculator.Pin> pins(ShardData d) {
		Map<Integer, FusionCalculator.Pin> out = new LinkedHashMap<>();
		for (Map.Entry<String, PinSpec> e : pins.entrySet()) {
			var s = d.byId(e.getKey());
			if (s == null) continue;
			PinSpec p = e.getValue();
			if (p.direct()) out.put(s.index(), FusionCalculator.Pin.collectDirectly());
			else if (d.byId(p.a()) != null && d.byId(p.b()) != null) {
				out.put(s.index(), FusionCalculator.Pin.recipe(d.byId(p.a()).index(), d.byId(p.b()).index(), p.amount()));
			}
		}
		return out;
	}

	public PlanProfile copy(String newName) {
		PlanProfile p = fromJson(toJson());
		p.name = newName;
		// neue Ziel-IDs, damit Kopien unabhängig sind
		List<Goal> g = new ArrayList<>();
		for (Goal x : p.goals) g.add(x.copy());
		p.goals.clear();
		p.goals.addAll(g);
		return p;
	}

	// ------------------------------------------------------------------ JSON

	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

	public String toJson() {
		JsonObject o = new JsonObject();
		o.addProperty("version", VERSION);
		o.addProperty("name", name);
		JsonArray goalsArr = new JsonArray();
		for (Goal g : goals) {
			JsonObject j = new JsonObject();
			j.addProperty("id", g.id);
			j.addProperty("type", g.type.name());
			j.addProperty("key", g.key);
			j.addProperty("level", g.level);
			j.addProperty("amount", g.amount);
			j.addProperty("paused", g.paused);
			j.addProperty("onHud", g.onHud);
			JsonArray ex = new JsonArray();
			g.excluded.forEach(ex::add);
			j.add("excluded", ex);
			goalsArr.add(j);
		}
		o.add("goals", goalsArr);
		JsonObject pinsObj = new JsonObject();
		pins.forEach((k, p) -> {
			JsonObject j = new JsonObject();
			j.addProperty("direct", p.direct());
			if (!p.direct()) {
				j.addProperty("a", p.a());
				j.addProperty("b", p.b());
				j.addProperty("amount", p.amount());
			}
			pinsObj.add(k, j);
		});
		o.add("pins", pinsObj);
		JsonObject sw = new JsonObject();
		sw.addProperty("hunterFortune", hunterFortune);
		sw.addProperty("pureReptile", pureReptile);
		sw.addProperty("pureReptileChance", pureReptileChance);
		sw.addProperty("huntingLevel", huntingLevel);
		sw.addProperty("fromGame", switchesFromGame);
		o.add("switches", sw);
		return GSON.toJson(o);
	}

	/**
	 * Liest ein Profil. Tolerant: fehlende Felder (ältere Dateien) bekommen Standardwerte, unbekannte Ziel-Arten fallen weg.
	 * Migration: Version 0 (ohne "version") hatte die Schalter direkt oben im Objekt.
	 */
	public static PlanProfile fromJson(String json) {
		JsonObject o = JsonParser.parseString(json).getAsJsonObject();
		int version = o.has("version") ? o.get("version").getAsInt() : 0;
		PlanProfile p = new PlanProfile(o.has("name") ? o.get("name").getAsString() : "Plan");
		if (o.get("goals") instanceof JsonArray arr) {
			for (JsonElement e : arr) {
				if (!(e instanceof JsonObject j)) continue;
				Goal.Type type;
				try {
					type = Goal.Type.valueOf(j.get("type").getAsString());
				} catch (Exception ex) {
					continue;
				}
				Goal g = new Goal(j.has("id") ? j.get("id").getAsString() : null, type, j.get("key").getAsString());
				if (j.has("level")) g.level = Goal.clamp(j.get("level").getAsInt());
				if (j.has("amount")) g.amount = Math.max(0, j.get("amount").getAsInt());
				if (j.has("paused")) g.paused = j.get("paused").getAsBoolean();
				if (j.has("onHud")) g.onHud = j.get("onHud").getAsBoolean();
				if (j.get("excluded") instanceof JsonArray ex) for (JsonElement x : ex) g.excluded.add(x.getAsString());
				p.goals.add(g);
			}
		}
		if (o.get("pins") instanceof JsonObject pinsObj) {
			for (Map.Entry<String, JsonElement> e : pinsObj.entrySet()) {
				if (!(e.getValue() instanceof JsonObject j)) continue;
				boolean direct = j.has("direct") && j.get("direct").getAsBoolean();
				p.pins.put(e.getKey(), direct ? new PinSpec(true, null, null, 0)
						: new PinSpec(false, j.get("a").getAsString(), j.get("b").getAsString(), j.has("amount") ? j.get("amount").getAsInt() : 1));
			}
		}
		JsonObject sw = version == 0 ? o : (o.get("switches") instanceof JsonObject s ? s : new JsonObject());
		if (sw.has("hunterFortune")) p.hunterFortune = Math.max(0, sw.get("hunterFortune").getAsInt());
		if (sw.has("pureReptile")) p.pureReptile = sw.get("pureReptile").getAsBoolean();
		if (sw.has("pureReptileChance")) p.pureReptileChance = Math.max(0, Math.min(100, sw.get("pureReptileChance").getAsDouble()));
		if (sw.has("huntingLevel")) p.huntingLevel = Math.max(0, sw.get("huntingLevel").getAsInt());
		if (sw.has("fromGame")) p.switchesFromGame = sw.get("fromGame").getAsBoolean();
		return p;
	}
}
