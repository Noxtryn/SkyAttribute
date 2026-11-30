package dev.skyattribute.assistant;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Was das Modell in Schritt 1 liefern darf: bis zu drei Werkzeug-Aufrufe, eine Rückfrage, die Sprache. Das JSON-Schema
 * erzwingt die Form beim Modell; {@link #parse} prüft trotzdem alles gegen {@link Tools#ALL} (Werkzeug bekannt,
 * Pflichtangaben vorhanden, Zahlen sind Zahlen). Ohne Minecraft.
 */
record ModelPlan(List<Call> calls, String question, String lang, String say) {
	ModelPlan(List<Call> calls, String question, String lang) {
		this(calls, question, lang, "");
	}

	/** Ein Aufruf: Werkzeugname und Angaben (als Text; Namen löst später die Mod auf). */
	record Call(String tool, Map<String, String> args) {
		String arg(String k) {
			String v = args.get(k);
			return v == null || v.isBlank() ? null : v.trim();
		}

		Integer intArg(String k) {
			String v = arg(k);
			if (v == null) return null;
			try {
				return (int) Math.round(Double.parseDouble(v.replace(",", "")));
			} catch (NumberFormatException e) {
				return null;
			}
		}
	}

	/** Antwort des Modells passt nicht (kaputtes JSON, unbekanntes Werkzeug, fehlende Angaben). */
	static final class Invalid extends Exception {
		Invalid(String m) {
			super(m);
		}
	}

	static final int MAX_CALLS = 3;
	static final List<String> ACTIVITIES = List.of("SLAYER", "MINING", "FARMING", "FORAGING", "FISHING", "HUNTING", "COMBAT", "DUNGEONS", "MAGIC_FIND");
	static final List<String> BOSSES = List.of("zombie", "spider", "wolf", "enderman", "blaze", "vampire");
	/** Angaben, die das Modell setzen darf (flach, damit kleine Modelle sie sicher treffen). */
	static final List<String> ARG_NAMES = List.of("shard", "a", "b", "stat", "type", "key", "level", "amount", "count", "name", "value", "what",
			"enabled", "paused", "goal", "activity", "boss", "focus", "query");

	/** Das JSON-Schema für die strukturierte Ausgabe. */
	static String schema() {
		JsonObject item = new JsonObject();
		item.addProperty("type", "object");
		JsonObject props = new JsonObject();
		JsonObject tool = new JsonObject();
		tool.addProperty("type", "string");
		JsonArray names = new JsonArray();
		for (Tools.Tool t : Tools.ALL) names.add(t.name());
		tool.add("enum", names);
		props.add("tool", tool);
		for (String a : ARG_NAMES) {
			JsonObject p = new JsonObject();
			switch (a) {
				case "level", "amount", "count", "value" -> p.addProperty("type", "integer");
				case "enabled", "paused" -> p.addProperty("type", "boolean");
				case "type" -> enumOf(p, List.of("ATTRIBUTE", "STAT", "AMOUNT", "GROUP"));
				case "activity" -> enumOf(p, ACTIVITIES);
				case "boss" -> enumOf(p, BOSSES);
				case "focus" -> enumOf(p, List.of("next", "now", "duration"));
				default -> p.addProperty("type", "string");
			}
			props.add(a, p);
		}
		item.add("properties", props);
		JsonArray req = new JsonArray();
		req.add("tool");
		item.add("required", req);
		item.addProperty("additionalProperties", false);

		JsonObject calls = new JsonObject();
		calls.addProperty("type", "array");
		calls.add("items", item);
		calls.addProperty("maxItems", MAX_CALLS);
		JsonObject root = new JsonObject();
		root.addProperty("type", "object");
		JsonObject rp = new JsonObject();
		rp.add("calls", calls);
		JsonObject q = new JsonObject();
		q.addProperty("type", "string");
		rp.add("question", q);
		JsonObject say = new JsonObject();
		say.addProperty("type", "string");
		rp.add("say", say);
		JsonObject lang = new JsonObject();
		enumOf(lang, List.of("en", "de"));
		rp.add("lang", lang);
		root.add("properties", rp);
		JsonArray rr = new JsonArray();
		rr.add("calls");
		rr.add("question");
		rr.add("say");
		rr.add("lang");
		root.add("required", rr);
		root.addProperty("additionalProperties", false);
		return root.toString();
	}

	private static void enumOf(JsonObject p, List<String> values) {
		p.addProperty("type", "string");
		JsonArray a = new JsonArray();
		values.forEach(a::add);
		p.add("enum", a);
	}

	/** Liest und prüft die Antwort. Wirft {@link Invalid} bei allem, was nicht passt. */
	static ModelPlan parse(String content) throws Invalid {
		if (content == null || content.isBlank()) throw new Invalid("empty answer");
		String json = content.trim();
		// manche Modelle setzen trotz Schema einen Code-Block drum herum
		if (json.startsWith("```")) {
			int a = json.indexOf('{'), b = json.lastIndexOf('}');
			if (a >= 0 && b > a) json = json.substring(a, b + 1);
		}
		JsonObject o;
		try {
			o = JsonParser.parseString(json).getAsJsonObject();
		} catch (RuntimeException e) {
			throw new Invalid("not JSON: " + e.getMessage());
		}
		List<Call> calls = new ArrayList<>();
		if (o.get("calls") instanceof JsonArray arr) {
			for (JsonElement e : arr) {
				if (!(e instanceof JsonObject c)) throw new Invalid("call is not an object");
				if (!c.has("tool") || !c.get("tool").isJsonPrimitive()) throw new Invalid("call without tool");
				String name = c.get("tool").getAsString().trim().toLowerCase(Locale.ROOT);
				Tools.Tool t = Tools.find(name);
				if (t == null) throw new Invalid("unknown tool: " + name);
				Map<String, String> args = new LinkedHashMap<>();
				// Angaben flach oder (falls ein Modell das macht) unter "args"
				JsonObject src = c.get("args") instanceof JsonObject inner ? inner : c;
				for (Map.Entry<String, JsonElement> a : src.entrySet()) {
					if (a.getKey().equals("tool") || a.getValue().isJsonNull()) continue;
					if (!a.getValue().isJsonPrimitive()) continue;
					String v = a.getValue().getAsString().trim();
					if (!v.isEmpty()) args.put(a.getKey(), v);
				}
				for (Tools.Param p : t.params()) {
					if (p.required() && !args.containsKey(p.name())) throw new Invalid(name + " needs " + p.name());
					if (args.containsKey(p.name()) && p.type().equals("int")) {
						try {
							Double.parseDouble(args.get(p.name()).replace(",", ""));
						} catch (NumberFormatException ex) {
							throw new Invalid(name + "." + p.name() + " is not a number");
						}
					}
				}
				calls.add(new Call(name, args));
				if (calls.size() > MAX_CALLS) throw new Invalid("more than " + MAX_CALLS + " calls");
			}
		} else if (o.has("calls")) {
			throw new Invalid("calls is not a list");
		}
		String q = o.has("question") && o.get("question").isJsonPrimitive() ? o.get("question").getAsString().trim() : "";
		String lang = o.has("lang") && o.get("lang").isJsonPrimitive() ? o.get("lang").getAsString().trim().toLowerCase(Locale.ROOT) : "";
		if (!lang.equals("de")) lang = "en";
		String say = o.has("say") && o.get("say").isJsonPrimitive() ? o.get("say").getAsString().trim() : "";
		return new ModelPlan(List.copyOf(calls), q, lang, say);
	}
}
