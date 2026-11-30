package dev.skyattribute.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.skyattribute.SkyAttribute;
import dev.skyattribute.fusion.Stock;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * Bestand je SkyBlock-Profil in config/skyattribute/stock/&lt;profil&gt;.json. Bis das Profil erkannt ist, heißt es "default";
 * das erste erkannte Profil übernimmt diesen Bestand (Datei wird umbenannt). Jeder Wert merkt Herkunft und Zeit
 * (Hunting Box, Attribute Menu, Inventory, Chat, Manual = Korrektur von Hand). Shards im Inventar zählen extra dazu
 * (Annahme: die Hunting Box zählt sie nicht mit).
 */
public final class StockStore implements dev.skyattribute.fusion.MutableStock {
	public static final String DEFAULT_PROFILE = "default";
	public static final String MANUAL = "Manual";
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	private static StockStore current;
	private static int globalRevision;

	/** Herkunft eines Werts. */
	public record Origin(String source, long time) {
		public boolean manual() {
			return MANUAL.equals(source);
		}
	}

	private final String profile;
	private final Map<String, Integer> counts = new TreeMap<>();
	private final Map<String, Integer> levels = new TreeMap<>();
	private final Map<String, Integer> inventory = new TreeMap<>();
	private final Map<String, Origin> countOrigin = new HashMap<>();
	private final Map<String, Origin> levelOrigin = new HashMap<>();
	private long inventoryTime;
	/** Shards als Item in Lagern (Ender Chest, Rucksäcke, Truhen): je Lager beim Öffnen ersetzt (Phase 11). */
	public record Container(String label, long time, Map<String, Integer> counts) {}

	private final Map<String, Container> containers = new TreeMap<>();
	private int revision;

	private StockStore(String profile) {
		this.profile = profile;
		load();
	}

	public static StockStore get() {
		if (current == null) current = new StockStore(DEFAULT_PROFILE);
		return current;
	}

	/** Vergisst den Bestand im Speicher (Sandbox des Selbsttests). */
	public static void reset() {
		current = null;
		globalRevision++;
	}

	/** Zählt auch Profilwechsel (für Caches, die mehrere Bestände sehen). */
	public static int globalRevision() {
		return globalRevision;
	}

	/**
	 * SkyBlock-Profil erkannt: auf dessen Bestand wechseln. Gibt es noch keine Datei für das Profil, aber den alten Bestand
	 * "default", gehört dieser dem Profil (einmalig, die Datei wird umbenannt).
	 */
	public static void switchProfile(String name) {
		if (name == null || name.isBlank()) return;
		StockStore cur = get();
		if (cur.profile.equals(name)) return;
		Path target = fileFor(name), def = fileFor(DEFAULT_PROFILE);
		if (!Files.exists(target) && Files.isRegularFile(def)) {
			try {
				ModPaths.ensure(target.getParent());
				Files.move(def, target);
				SkyAttribute.LOG.info("SkyAttribute: stock 'default' now belongs to the detected SkyBlock profile");
			} catch (IOException e) {
				SkyAttribute.LOG.warn("SkyAttribute: could not move default stock", e);
			}
		}
		current = new StockStore(name);
		globalRevision++;
	}

	public String profile() {
		return profile;
	}

	public int revision() {
		return revision;
	}

	/** Anzahl = Hunting Box (bzw. von Hand) + Inventar. */
	@Override
	public int count(String shardId) {
		return counts.getOrDefault(shardId, 0) + inventory.getOrDefault(shardId, 0) + containerCount(shardId);
	}

	/** Anzahl in allen Lagern zusammen. */
	public int containerCount(String shardId) {
		int n = 0;
		for (Container c : containers.values()) n += c.counts().getOrDefault(shardId, 0);
		return n;
	}

	public Map<String, Container> containers() {
		return java.util.Collections.unmodifiableMap(containers);
	}

	/**
	 * Ein Lager gelesen: Inhalt ersetzen. {@code drop} = Schlüssel, die dasselbe Lager meinen (z. B. die andere Hälfte einer
	 * großen Truhe). Gibt true zurück, wenn sich der Bestand geändert hat.
	 */
	public boolean setContainer(String key, String label, Map<String, Integer> c, java.util.Collection<String> drop) {
		long now = System.currentTimeMillis();
		boolean changed = false;
		for (String k : drop) if (!k.equals(key) && containers.remove(k) != null) changed = true;
		Container old = containers.get(key);
		Map<String, Integer> clean = new TreeMap<>();
		c.forEach((k, v) -> {
			if (v != null && v > 0) clean.put(k, v);
		});
		if (old != null && old.counts().equals(clean)) {
			containers.put(key, new Container(label, now, old.counts()));
			if (changed) revision++;
			save();
			return changed;
		}
		java.util.Set<String> ids = new java.util.HashSet<>(clean.keySet());
		if (old != null) ids.addAll(old.counts().keySet());
		java.util.Map<String, Integer> before = new java.util.HashMap<>();
		for (String id : ids) before.put(id, count(id));
		if (clean.isEmpty()) containers.remove(key);
		else containers.put(key, new Container(label, now, clean));
		for (String id : ids) remember(id, false, before.get(id), count(id));
		if (old == null && clean.isEmpty() && !changed) return false;
		revision++;
		save();
		return true;
	}

	public int inventoryCount(String shardId) {
		return inventory.getOrDefault(shardId, 0);
	}

	/** Das gelesene Inventar (Kopie: Shard-ID → Anzahl). */
	public Map<String, Integer> inventorySnapshot() {
		return new java.util.HashMap<>(inventory);
	}

	@Override
	public int level(String shardId) {
		return levels.getOrDefault(shardId, 0);
	}

	public Origin countOrigin(String id) {
		if (inventory.containsKey(id) && !counts.containsKey(id)) return new Origin("Inventory", inventoryTime);
		if (!counts.containsKey(id)) {
			// nur in Lagern: das Lager mit den meisten ("Ender Chest page 2")
			Container best = null;
			for (Container c : containers.values()) {
				int n = c.counts().getOrDefault(id, 0);
				if (n > 0 && (best == null || n > best.counts().getOrDefault(id, 0))) best = c;
			}
			if (best != null) return new Origin(best.label(), best.time());
		}
		return countOrigin.get(id);
	}

	public Origin levelOrigin(String id) {
		return levelOrigin.get(id);
	}

	/** Zahl der Shard-Sorten mit Anzahl &gt; 0 bzw. Level 10. */
	public int kinds() {
		java.util.Set<String> s = new java.util.HashSet<>(counts.keySet());
		s.addAll(inventory.keySet());
		for (Container c : containers.values()) s.addAll(c.counts().keySet());
		return s.size();
	}

	public int total() {
		int t = 0;
		for (int v : counts.values()) t += v;
		for (int v : inventory.values()) t += v;
		for (Container c : containers.values()) for (int v : c.counts().values()) t += v;
		return t;
	}

	public int maxed() {
		return (int) levels.values().stream().filter(v -> v >= 10).count();
	}

	/** Eine Änderung für "Recent changes" (die letzten 30, in der Datei gespeichert). */
	public record Change(long time, String shardId, boolean level, int from, int to) {}

	private final ArrayDeque<Change> recent = new ArrayDeque<>();

	public List<Change> recent() {
		return List.copyOf(recent);
	}

	private void remember(String id, boolean level, int from, int to) {
		if (from == to) return;
		recent.addFirst(new Change(System.currentTimeMillis(), id, level, from, to));
		while (recent.size() > 30) recent.removeLast();
	}

	/** Von Hand (Korrektur). */
	@Override
	public void setCount(String id, int n) {
		setCount(id, n, MANUAL);
	}

	/** Gelesen (Quelle z. B. "Hunting Box") oder von Hand ({@link #MANUAL}). {@code n} ist die Gesamtzahl. */
	public void setCount(String id, int n, String source) {
		int before = count(id);
		int base = Math.max(0, n - inventory.getOrDefault(id, 0) - containerCount(id));
		remember(id, false, before, Math.max(0, n));
		if (base <= 0) counts.remove(id);
		else counts.put(id, base);
		countOrigin.put(id, new Origin(source, System.currentTimeMillis()));
		revision++;
		save();
	}

	/** Wert aus der Hunting Box: Anzahl in der Box (ohne Inventar). */
	public void setBoxCount(String id, int boxCount, String source) {
		int before = count(id);
		if (boxCount <= 0) counts.remove(id);
		else counts.put(id, boxCount);
		remember(id, false, before, count(id));
		countOrigin.put(id, new Origin(source, System.currentTimeMillis()));
		revision++;
	}

	/** Gefangen/fusioniert laut Chat: dazuzählen. */
	public void addRead(String id, int delta, String source) {
		int before = count(id);
		counts.merge(id, delta, Integer::sum);
		if (counts.get(id) <= 0) counts.remove(id);
		remember(id, false, before, count(id));
		countOrigin.put(id, new Origin(source, System.currentTimeMillis()));
		revision++;
		save();
	}

	/** Inventar komplett ersetzen (nur Shards als Item). Gibt true zurück, wenn sich etwas geändert hat. */
	public boolean setInventory(Map<String, Integer> inv) {
		if (inventory.equals(inv)) return false;
		inventory.clear();
		inventory.putAll(inv);
		inventoryTime = System.currentTimeMillis();
		revision++;
		save();
		return true;
	}

	@Override
	public void setLevel(String id, int level) {
		setLevel(id, level, MANUAL);
	}

	public void setLevel(String id, int level, String source) {
		int l = Math.max(0, Math.min(10, level));
		remember(id, true, level(id), l);
		if (l <= 0) levels.remove(id);
		else levels.put(id, l);
		levelOrigin.put(id, new Origin(source, System.currentTimeMillis()));
		revision++;
		save();
	}

	/** Viele gelesene Werte auf einmal: erst ändern, dann einmal speichern. */
	public void saveNow() {
		revision++;
		save();
	}

	/** Stellt eine Momentaufnahme wieder her ("Undo"). */
	public void restore(Stock snap) {
		if (!(snap instanceof dev.skyattribute.fusion.Stock.Simple s)) return;
		counts.clear();
		levels.clear();
		for (var e : s.counts.entrySet()) {
			int base = e.getValue() - inventory.getOrDefault(e.getKey(), 0) - containerCount(e.getKey());
			if (base > 0) counts.put(e.getKey(), base);
		}
		levels.putAll(s.levels);
		revision++;
		save();
	}

	/** Momentaufnahme für den Rechner (läuft im Hintergrund, darf sich nicht unter ihm ändern). Enthält das Inventar. */
	public Stock snapshot() {
		Stock.Simple s = new Stock.Simple();
		java.util.Set<String> ids = new java.util.HashSet<>(counts.keySet());
		ids.addAll(inventory.keySet());
		for (Container c : containers.values()) ids.addAll(c.counts().keySet());
		for (String id : ids) s.counts.put(id, count(id));
		s.levels.putAll(levels);
		return s;
	}

	private static Path fileFor(String profile) {
		String safe = profile.replaceAll("[^A-Za-z0-9_-]", "_");
		return ModPaths.root().resolve("stock").resolve(safe + ".json");
	}

	private Path file() {
		return fileFor(profile);
	}

	private static Origin origin(JsonObject v, String key) {
		if (!v.has(key + "Source")) return null;
		return new Origin(v.get(key + "Source").getAsString(), v.has(key + "Time") ? v.get(key + "Time").getAsLong() : 0);
	}

	private void load() {
		Path f = file();
		if (!Files.isRegularFile(f)) return;
		try {
			JsonObject o = JsonParser.parseString(Files.readString(f, StandardCharsets.UTF_8)).getAsJsonObject();
			if (o.get("shards") instanceof JsonObject sh) {
				for (Map.Entry<String, JsonElement> e : sh.entrySet()) {
					if (!(e.getValue() instanceof JsonObject v)) continue;
					String id = e.getKey();
					int c = v.has("count") ? v.get("count").getAsInt() : 0;
					int l = v.has("level") ? v.get("level").getAsInt() : 0;
					int inv = v.has("inventory") ? v.get("inventory").getAsInt() : 0;
					if (c > 0) counts.put(id, c);
					if (l > 0) levels.put(id, Math.min(10, l));
					if (inv > 0) inventory.put(id, inv);
					Origin co = origin(v, "count"), lo = origin(v, "level");
					if (co != null) countOrigin.put(id, co);
					if (lo != null) levelOrigin.put(id, lo);
				}
			}
			if (o.has("inventoryTime")) inventoryTime = o.get("inventoryTime").getAsLong();
			if (o.get("containers") instanceof JsonObject co) {
				for (Map.Entry<String, JsonElement> e : co.entrySet()) {
					if (!(e.getValue() instanceof JsonObject v)) continue;
					Map<String, Integer> m = new TreeMap<>();
					if (v.get("counts") instanceof JsonObject cs) for (Map.Entry<String, JsonElement> x : cs.entrySet()) m.put(x.getKey(), x.getValue().getAsInt());
					if (!m.isEmpty()) containers.put(e.getKey(), new Container(v.has("label") ? v.get("label").getAsString() : e.getKey(),
							v.has("time") ? v.get("time").getAsLong() : 0, m));
				}
			}
			if (o.get("recent") instanceof JsonArray arr) {
				for (JsonElement e : arr) {
					if (!(e instanceof JsonObject r)) continue;
					recent.addLast(new Change(r.get("time").getAsLong(), r.get("shard").getAsString(), r.get("level").getAsBoolean(),
							r.get("from").getAsInt(), r.get("to").getAsInt()));
					if (recent.size() >= 30) break;
				}
			}
		} catch (Exception e) {
			SkyAttribute.LOG.warn("stock file unreadable, starting empty: " + f.getFileName(), e);
			try {
				Files.move(f, f.resolveSibling(f.getFileName() + ".broken"), StandardCopyOption.REPLACE_EXISTING);
			} catch (IOException ignored) {
			}
		}
	}

	private void save() {
		try {
			Path f = file();
			ModPaths.ensure(f.getParent());
			JsonObject o = new JsonObject();
			o.addProperty("version", 2);
			o.addProperty("profile", profile);
			JsonObject sh = new JsonObject();
			java.util.TreeSet<String> ids = new java.util.TreeSet<>(counts.keySet());
			ids.addAll(levels.keySet());
			ids.addAll(inventory.keySet());
			ids.addAll(countOrigin.keySet());
			ids.addAll(levelOrigin.keySet());
			for (String k : ids) {
				JsonObject e = new JsonObject();
				e.addProperty("count", counts.getOrDefault(k, 0));
				e.addProperty("level", levels.getOrDefault(k, 0));
				if (inventory.containsKey(k)) e.addProperty("inventory", inventory.get(k));
				Origin co = countOrigin.get(k), lo = levelOrigin.get(k);
				if (co != null) {
					e.addProperty("countSource", co.source());
					e.addProperty("countTime", co.time());
				}
				if (lo != null) {
					e.addProperty("levelSource", lo.source());
					e.addProperty("levelTime", lo.time());
				}
				sh.add(k, e);
			}
			o.add("shards", sh);
			o.addProperty("inventoryTime", inventoryTime);
			JsonObject co = new JsonObject();
			containers.forEach((k, c) -> {
				JsonObject v = new JsonObject();
				v.addProperty("label", c.label());
				v.addProperty("time", c.time());
				JsonObject cs = new JsonObject();
				c.counts().forEach(cs::addProperty);
				v.add("counts", cs);
				co.add(k, v);
			});
			o.add("containers", co);
			JsonArray rec = new JsonArray();
			for (Change c : recent) {
				JsonObject r = new JsonObject();
				r.addProperty("time", c.time());
				r.addProperty("shard", c.shardId());
				r.addProperty("level", c.level());
				r.addProperty("from", c.from());
				r.addProperty("to", c.to());
				rec.add(r);
			}
			o.add("recent", rec);
			Path tmp = f.resolveSibling(f.getFileName() + ".tmp");
			Files.writeString(tmp, GSON.toJson(o), StandardCharsets.UTF_8);
			Files.move(tmp, f, StandardCopyOption.REPLACE_EXISTING);
		} catch (IOException e) {
			SkyAttribute.LOG.warn("stock file could not be saved", e);
		}
	}
}
