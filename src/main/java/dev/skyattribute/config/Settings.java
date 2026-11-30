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
import java.util.ArrayList;
import java.util.List;

/**
 * Einstellungen in config/skyattribute/settings.json.
 * Jedes Feld wird einzeln und typgeprüft gelesen: fehlende Felder (ältere Dateien) bekommen den Standardwert,
 * unbekannte werden ignoriert, ungültige Werte fallen auf den Standard zurück, eine kaputte Datei wird als
 * settings.broken.json gesichert.
 */
public final class Settings {
	/** Version 1 = Phase 1, Version 2 = Phase 2 (Design-Einstellungen). */
	public static final int CURRENT_VERSION = 5;

	public static final String THEME_GLASS = "glass", THEME_MIDNIGHT = "midnight", THEME_DAYLIGHT = "daylight";
	public static final String SIZE_SMALL = "small", SIZE_NORMAL = "normal", SIZE_LARGE = "large";
	public static final String FX_OFF = "off", FX_MINIMAL = "minimal", FX_FULL = "full";
	public static final String BACKDROP_DIM = "dim", BACKDROP_BLUR = "blur";
	public static final int DEFAULT_ACCENT = 0x40C8E0;
	public static final String ASSIST_AUTO = "auto", ASSIST_RULES = "rules", ASSIST_MODEL = "model";
	public static final String PROTOCOL_AUTO = "auto", PROTOCOL_OLLAMA = "ollama", PROTOCOL_OPENAI = "openai";
	/** Standard-Modell (Ergebnis des Vergleichs in Phase 9). */
	public static final String DEFAULT_MODEL = "qwen3.5:4b";
	public static final String DEFAULT_MODEL_URL = "http://localhost:11434";

	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
	private static Settings instance = new Settings();
	private static final List<Runnable> LISTENERS = new ArrayList<>();
	/** Zählt jede Änderung; offene Screens bauen ihr Layout neu, wenn sich die Zahl ändert. */
	private static int revision;

	// --- Felder mit Standardwerten ---
	public int configVersion = CURRENT_VERSION;
	/** Zuletzt geöffnete Dashboard-Seite (Name aus DashboardPage). */
	public String lastPage = "HOME";
	/** Beim Öffnen auf der letzten Seite starten (sonst Home). */
	public boolean rememberLastPage = true;
	/** Texte in Dumps zusätzlich als JSON-Komponente schreiben. */
	public boolean dumpJson = true;

	// Appearance (Phase 2)
	public String theme = THEME_GLASS;
	/** Akzentfarbe als RGB (ohne Alpha). */
	public int accent = DEFAULT_ACCENT;
	public String size = SIZE_NORMAL;
	public String effects = FX_MINIMAL;
	/** Seitenleiste mit Namen (ausgeklappt) statt nur Symbolen. */
	public boolean sidebarExpanded = false;
	/** Assistent-Spalte offen (wenn Platz ist). */
	public boolean assistantOpen = true;
	/** The chat as wide as the dashboard (redesign R4); the page is hidden meanwhile. */
	public boolean assistantWide = false;
	/** Hinter dem Dashboard: abdunkeln oder Unschärfe. */
	public String backdrop = BACKDROP_BLUR;
	/** Kleiner Hinweis im Spiel, wenn ein Menü gelesen wurde. */
	public boolean readToasts = true;

	// Assistent mit lokalem Modell (Phase 9)
	/**
	 * "auto" = Modell, wenn Ollama mit dem Modell bereit ist (Prüfung im Hintergrund beim Öffnen des Dashboards), sonst still die
	 * Regeln; "rules" = nur die Regeln; "model" = immer das Modell, Regeln als Rückfall mit Hinweis.
	 */
	public String assistantMode = ASSIST_AUTO;
	/** Das Modell schreibt den Satz über der Tabelle (sonst eine feste Vorlage der Mod: schneller, erfindet nichts). */
	public boolean modelText = false;
	/** Sprache des Assistenten: "auto" (nach dem Satz, im Zweifel Deutsch), "de", "en". Die Oberfläche bleibt englisch. */
	public String assistantLang = "auto";
	public String modelUrl = DEFAULT_MODEL_URL;
	public String modelName = DEFAULT_MODEL;
	public String modelProtocol = PROTOCOL_AUTO;
	/** Sekunden bis das Modell nach einer Antwort entladen wird (0 = sofort). */
	public int modelKeepAlive = 30;
	public boolean modelCpuOnly = false;
	/** Gedankengang denkender Modelle einblenden (sonst nur "Thought for 3 s"). */
	public boolean modelShowThinking = false;
	/** Denken erlauben (langsamer). */
	public boolean modelThink = false;
	public int modelTimeout = 20;
	/** Adresse außerhalb dieses Rechners, die der Spieler nach der Warnung bestätigt hat. */
	public String modelRemoteOk = "";
	public static final String SOURCE_LOCAL = "local", SOURCE_KEY = "key", SOURCE_CLOUD = "cloud";
	/** Woher das Modell im Modus "Model" kommt: Ollama auf diesem PC, eigener Schlüssel, SkyAttribute Cloud. */
	public String modelSource = SOURCE_CLOUD;
	/** Eigener Schlüssel: Voreinstellung, Adresse (mit Versionspfad), Modell, reasoning_effort ("" = weglassen). Der Schlüssel selbst liegt nur in api-key.txt. */
	public String keyPreset = "groq", keyUrl = "https://api.groq.com/openai/v1", keyModel = "openai/gpt-oss-20b", keyReasoning = "low";
	/** Einwilligung für den eigenen Schlüssel: genau diese Adresse (eine neue Adresse braucht eine neue Einwilligung). */
	public String consentKey = "";
	/**
	 * SkyAttribute Cloud (Phase 13, Adresse fest in der Jar): "ask" = beim ersten Mal fragen (Karte im Assistenten), "on" =
	 * erlaubt, "off" = nein, lokal bleiben. Vorher und bei "off" gibt es keine Verbindung zum Dienst.
	 */
	public String onlineModel = "ask";
	/** Schon einmal gesagt: "Mod zu alt" (für diese Mindestversion) und die Mitteilung des Dienstes (Prüfwert des Textes). */
	public String cloudOutdatedSaid = "", cloudMessageSaid = "";

	// Führung und Einfach-Modus (Phase 12)
	public static final String GUIDE_WALK = "walk", GUIDE_TELEPORT = "teleport";
	/** Weg am Boden ("walk": Stufen, Sprünge, Leitern) oder durch freien Raum ("teleport": für AOTE und Ähnliches). */
	public String guideMode = GUIDE_WALK;
	/** Ziel-Mobs mit Umriss markieren (nur sichtbare, nur solange der Shard fehlt). */
	public boolean guideMarks = true;
	/** Weg als Linie im Spiel zeigen (sonst nur Pfeil und Entfernung im HUD). */
	public boolean guideLine = true;
	/** Zeit für die Wegsuche je Tick in Millisekunden (1–6). */
	public int guideBudgetMs = 2;
	/** Expert mode: alle Seiten und Einstellungen. Aus (Standard für neue Nutzer) = Einfach-Modus. */
	public boolean expertMode = false;
	/** Erster Start (drei Schritte) erledigt. */
	public boolean onboarded = false;

	// Jäger-Werkzeuge (Phase 14)
	/** Zeile "Traps 3/5 · 2 full" im HUD (nur auf der Insel, auf der Fallen liegen). */
	public boolean hudTraps = true;
	/** Zeile "Session 142 shards · 46/h" im ausführlichen HUD. */
	public boolean hudSession = true;
	/** Titel "TRAP FULL", wenn das Spiel meldet, dass eine Falle voll ist: "auto" (an, außer SkyGlass ist geladen), "on", "off". */
	public String trapTitle = TRAP_TITLE_AUTO;
	/** Die Führung (J) führt zur nächsten vollen Falle, wenn es eine gibt. */
	public boolean guideTraps = true;
	public static final String TRAP_TITLE_AUTO = "auto", TRAP_TITLE_ON = "on", TRAP_TITLE_OFF = "off";

	// HUD (Phase 10)
	public static final String ANCHOR_START = "start", ANCHOR_CENTER = "center", ANCHOR_END = "end";
	public boolean hudEnabled = true;
	public String hudSize = SIZE_NORMAL;
	/** Deckkraft des Hintergrunds (0.2–1). */
	public double hudOpacity = 0.85;
	public boolean hudDetailed = false;
	public int hudRows = 5;
	public boolean hudShowRate = true, hudShowTime = true, hudShowPlace = true, hudShowNext = true, hudShowActions = true;
	/** Auch bei offenen Menüs zeigen (Chat zählt nicht als Menü). */
	public boolean hudInMenus = false;
	/** Kurzer Titel "REGION DONE" / "GOAL DONE"; Ton dazu. */
	public boolean hudTitles = true, hudSound = false;
	/** Position: Anker (start/center/end je Achse) plus Abstand als Anteil des Bildschirms. Standard: links, mittlere Höhe. */
	public String hudAnchorX = ANCHOR_START, hudAnchorY = ANCHOR_CENTER;
	public double hudFx = 0.008, hudFy = 0;

	// Fusion-Helfer (Phase 11)
	/** Panel neben dem Menü der Fusion Machine. */
	public boolean fusionPanel = true;
	/** Nächsten Slot markieren, den Rest abdunkeln (nur bei sicher erkanntem Menü). */
	public boolean fusionMarks = true;
	/** Klick auf ein Ergebnis, das nicht zum Schritt gehört, aufhalten (Shift lässt durch). */
	public boolean fusionGuardResult = true;
	/** "Bestätigen" sperren, sobald der Schritt sein Ziel erreicht hat (Shift lässt einen Klick durch). */
	public boolean fusionLockTarget = true;
	/** Hilfstaste: genau ein Klick auf den markierten Slot je Tastendruck. */
	public boolean fusionKey = true;
	/** Titel "STEP DONE" / "PLAN FUSED". */
	public boolean fusionTitles = true;
	/** Hinweis "You can fuse 12 × Newt", einmal je Schritt. */
	public boolean fusionHint = true;

	public static Settings get() {
		return instance;
	}

	/** Wird nach jeder Änderung über {@link #changed()} aufgerufen (z. B. Theme live wechseln). */
	public static void onChange(Runnable r) {
		LISTENERS.add(r);
	}

	public static int revision() {
		return revision;
	}

	/** Speichern und Zuhörer benachrichtigen. */
	public static void changed() {
		revision++;
		save();
		for (Runnable r : LISTENERS) {
			try {
				r.run();
			} catch (Throwable t) {
				SkyAttribute.LOG.warn("settings listener failed", t);
			}
		}
	}

	/** Tauscht die Einstellungen im Speicher, ohne zu speichern (Sandbox des Selbsttests). */
	public static void swap(Settings s) {
		instance = s;
		revision++;
		for (Runnable r : LISTENERS) {
			try {
				r.run();
			} catch (Throwable t) {
				SkyAttribute.LOG.warn("settings listener failed", t);
			}
		}
	}

	/** Tiefe Kopie (über JSON). */
	public Settings copy() {
		return GSON.fromJson(GSON.toJson(this), Settings.class);
	}

	private static Path file() {
		return ModPaths.root().resolve("settings.json");
	}

	public static void load() {
		Path f = file();
		Settings s = new Settings();
		if (Files.isRegularFile(f)) {
			try {
				JsonElement el = JsonParser.parseString(Files.readString(f, StandardCharsets.UTF_8));
				if (el != null && el.isJsonObject()) {
					read(s, el.getAsJsonObject());
				} else {
					backupBroken(f);
				}
			} catch (Exception e) {
				SkyAttribute.LOG.warn("settings.json unreadable, using defaults", e);
				backupBroken(f);
			}
		}
		migrate(s);
		instance = s;
		save();
	}

	private static void read(Settings s, JsonObject o) {
		s.configVersion = getInt(o, "configVersion", 0);
		s.lastPage = getString(o, "lastPage", s.lastPage);
		s.rememberLastPage = getBool(o, "rememberLastPage", s.rememberLastPage);
		s.dumpJson = getBool(o, "dumpJson", s.dumpJson);
		s.theme = oneOf(getString(o, "theme", s.theme), s.theme, THEME_GLASS, THEME_MIDNIGHT, THEME_DAYLIGHT);
		s.accent = getInt(o, "accent", s.accent) & 0xFFFFFF;
		s.size = oneOf(getString(o, "size", s.size), s.size, SIZE_SMALL, SIZE_NORMAL, SIZE_LARGE);
		s.effects = oneOf(getString(o, "effects", s.effects), s.effects, FX_OFF, FX_MINIMAL, FX_FULL);
		s.sidebarExpanded = getBool(o, "sidebarExpanded", s.sidebarExpanded);
		s.assistantOpen = getBool(o, "assistantOpen", s.assistantOpen);
		s.assistantWide = getBool(o, "assistantWide", s.assistantWide);
		s.readToasts = getBool(o, "readToasts", s.readToasts);
		s.assistantMode = ASSIST_AUTO; // seit 30.11.2026 keine Wahl mehr: Claude, wenn erlaubt, sonst die Regeln
		s.modelText = getBool(o, "modelText", s.modelText);
		s.assistantLang = oneOf(getString(o, "assistantLang", s.assistantLang), s.assistantLang, "auto", "de", "en");
		s.modelUrl = getString(o, "modelUrl", s.modelUrl);
		s.modelName = getString(o, "modelName", s.modelName);
		s.modelProtocol = oneOf(getString(o, "modelProtocol", s.modelProtocol), s.modelProtocol, PROTOCOL_AUTO, PROTOCOL_OLLAMA, PROTOCOL_OPENAI);
		s.modelKeepAlive = Math.max(0, Math.min(3600, getInt(o, "modelKeepAlive", s.modelKeepAlive)));
		s.modelCpuOnly = getBool(o, "modelCpuOnly", s.modelCpuOnly);
		s.modelShowThinking = getBool(o, "modelShowThinking", s.modelShowThinking);
		s.modelThink = getBool(o, "modelThink", s.modelThink);
		s.modelTimeout = Math.max(5, Math.min(120, getInt(o, "modelTimeout", s.modelTimeout)));
		s.modelRemoteOk = getString(o, "modelRemoteOk", s.modelRemoteOk);
		s.modelSource = SOURCE_CLOUD; // seit 30.11.2026 nur Claude
		s.keyPreset = getString(o, "keyPreset", s.keyPreset);
		s.keyUrl = getString(o, "keyUrl", s.keyUrl);
		s.keyModel = getString(o, "keyModel", s.keyModel);
		s.keyReasoning = getString(o, "keyReasoning", s.keyReasoning);
		s.consentKey = getString(o, "consentKey", s.consentKey);
		s.onlineModel = oneOf(getString(o, "onlineModel", s.onlineModel), s.onlineModel, "ask", "on", "off");
		s.cloudOutdatedSaid = getString(o, "cloudOutdatedSaid", s.cloudOutdatedSaid);
		s.cloudMessageSaid = getString(o, "cloudMessageSaid", s.cloudMessageSaid);
		s.hudEnabled = getBool(o, "hudEnabled", s.hudEnabled);
		s.hudSize = oneOf(getString(o, "hudSize", s.hudSize), s.hudSize, SIZE_SMALL, SIZE_NORMAL, SIZE_LARGE);
		s.hudOpacity = Math.max(0.2, Math.min(1, getDouble(o, "hudOpacity", s.hudOpacity)));
		s.hudDetailed = getBool(o, "hudDetailed", s.hudDetailed);
		s.hudRows = Math.max(1, Math.min(10, getInt(o, "hudRows", s.hudRows)));
		s.hudShowRate = getBool(o, "hudShowRate", s.hudShowRate);
		s.hudShowTime = getBool(o, "hudShowTime", s.hudShowTime);
		s.hudShowPlace = getBool(o, "hudShowPlace", s.hudShowPlace);
		s.hudShowNext = getBool(o, "hudShowNext", s.hudShowNext);
		s.hudShowActions = getBool(o, "hudShowActions", s.hudShowActions);
		s.hudInMenus = getBool(o, "hudInMenus", s.hudInMenus);
		s.hudTitles = getBool(o, "hudTitles", s.hudTitles);
		s.hudSound = getBool(o, "hudSound", s.hudSound);
		s.hudAnchorX = oneOf(getString(o, "hudAnchorX", s.hudAnchorX), s.hudAnchorX, ANCHOR_START, ANCHOR_CENTER, ANCHOR_END);
		s.hudAnchorY = oneOf(getString(o, "hudAnchorY", s.hudAnchorY), s.hudAnchorY, ANCHOR_START, ANCHOR_CENTER, ANCHOR_END);
		s.hudFx = Math.max(-1, Math.min(1, getDouble(o, "hudFx", s.hudFx)));
		s.hudFy = Math.max(-1, Math.min(1, getDouble(o, "hudFy", s.hudFy)));
		s.backdrop = oneOf(getString(o, "backdrop", s.backdrop), s.backdrop, BACKDROP_DIM, BACKDROP_BLUR);
		s.fusionPanel = getBool(o, "fusionPanel", s.fusionPanel);
		s.fusionMarks = getBool(o, "fusionMarks", s.fusionMarks);
		s.fusionGuardResult = getBool(o, "fusionGuardResult", s.fusionGuardResult);
		s.fusionLockTarget = getBool(o, "fusionLockTarget", s.fusionLockTarget);
		s.fusionKey = getBool(o, "fusionKey", s.fusionKey);
		s.fusionTitles = getBool(o, "fusionTitles", s.fusionTitles);
		s.fusionHint = getBool(o, "fusionHint", s.fusionHint);
		s.guideMode = oneOf(getString(o, "guideMode", s.guideMode), s.guideMode, GUIDE_WALK, GUIDE_TELEPORT);
		s.guideMarks = getBool(o, "guideMarks", s.guideMarks);
		s.guideLine = getBool(o, "guideLine", s.guideLine);
		s.guideBudgetMs = Math.max(1, Math.min(6, getInt(o, "guideBudgetMs", s.guideBudgetMs)));
		s.expertMode = getBool(o, "expertMode", s.expertMode);
		s.onboarded = getBool(o, "onboarded", s.onboarded);
		s.hudTraps = getBool(o, "hudTraps", s.hudTraps);
		s.hudSession = getBool(o, "hudSession", s.hudSession);
		s.trapTitle = oneOf(getString(o, "trapTitle", s.trapTitle), s.trapTitle, TRAP_TITLE_AUTO, TRAP_TITLE_ON, TRAP_TITLE_OFF);
		s.guideTraps = getBool(o, "guideTraps", s.guideTraps);
	}

	private static void migrate(Settings s) {
		// 0/1 -> 2: neue Design-Felder; sie haben schon ihre Standardwerte, nichts umzubauen.
		// 2 -> 3: "model" war bis Phase 10 der Standard; neuer Standard "auto" (Modell nur, wenn Ollama bereit ist).
		if (s.configVersion > 0 && s.configVersion < 3 && ASSIST_MODEL.equals(s.assistantMode)) s.assistantMode = ASSIST_AUTO;
		// 3 -> 4: die Cloud-Adresse ist fest in der Jar (alte Felder cloudUrl/consentCloud werden nicht mehr gelesen); die
		// Einwilligung wird neu gefragt (Karte im Assistenten).
		// 4 -> 5: Einfach-Modus ist Standard für NEUE Nutzer; wer die Mod schon hatte, behält alle Seiten (Expert mode an) und sieht
		// den ersten Start nicht noch einmal.
		if (s.configVersion < 5) { // 0 = Datei ohne Versionsfeld (Phase 1–2): auch ein alter Nutzer
			s.expertMode = true;
			s.onboarded = true;
		}
		s.configVersion = CURRENT_VERSION;
	}

	public static void save() {
		try {
			Path f = file();
			ModPaths.ensure(f.getParent());
			Path tmp = f.resolveSibling("settings.json.tmp");
			Files.writeString(tmp, GSON.toJson(instance), StandardCharsets.UTF_8);
			Files.move(tmp, f, StandardCopyOption.REPLACE_EXISTING);
		} catch (IOException e) {
			SkyAttribute.LOG.warn("settings.json could not be saved", e);
		}
	}

	private static void backupBroken(Path f) {
		try {
			Files.move(f, f.resolveSibling("settings.broken.json"), StandardCopyOption.REPLACE_EXISTING);
		} catch (IOException ignored) {
		}
	}

	private static String oneOf(String v, String def, String... allowed) {
		for (String a : allowed) if (a.equals(v)) return v;
		return def;
	}

	private static int getInt(JsonObject o, String k, int def) {
		JsonElement e = o.get(k);
		try {
			return e != null && e.isJsonPrimitive() && e.getAsJsonPrimitive().isNumber() ? e.getAsInt() : def;
		} catch (Exception ex) {
			return def;
		}
	}

	private static boolean getBool(JsonObject o, String k, boolean def) {
		JsonElement e = o.get(k);
		return e != null && e.isJsonPrimitive() && e.getAsJsonPrimitive().isBoolean() ? e.getAsBoolean() : def;
	}

	private static double getDouble(JsonObject o, String k, double def) {
		JsonElement e = o.get(k);
		try {
			return e != null && e.isJsonPrimitive() && e.getAsJsonPrimitive().isNumber() ? e.getAsDouble() : def;
		} catch (RuntimeException x) {
			return def;
		}
	}

	private static String getString(JsonObject o, String k, String def) {
		JsonElement e = o.get(k);
		return e != null && e.isJsonPrimitive() && e.getAsJsonPrimitive().isString() ? e.getAsString() : def;
	}
}
