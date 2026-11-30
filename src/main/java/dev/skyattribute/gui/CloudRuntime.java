package dev.skyattribute.gui;

import dev.skyattribute.SkyAttribute;
import dev.skyattribute.assistant.Lang;
import dev.skyattribute.assistant.Texts;
import dev.skyattribute.assistant.llm.CloudClient;
import dev.skyattribute.assistant.llm.LlmClient;
import dev.skyattribute.config.CloudConfig;
import dev.skyattribute.config.InstallId;
import dev.skyattribute.config.Settings;
import net.fabricmc.loader.api.FabricLoader;

import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Zustand der SkyAttribute Cloud für diese Sitzung: an/aus beim Dienst, Mod zu alt, Tagesgrenze, Rest für heute, Netz weg.
 * Nur mit Einwilligung ("Online model" an) spricht die Mod mit dem Dienst: einmal beim ersten Öffnen des Dashboards den Zustand,
 * danach nur die Fragen selbst (je Frage ein Aufruf). Vorher gibt es keine Verbindung. Der Dienst steuert die Mod so ohne neue
 * Version: aus = still die Regeln, zu alt = ein Hinweis (einmal), Mitteilung = ein Hinweis (einmal je Text).
 */
public final class CloudRuntime {
	public static final String ASK = "ask", ON = "on", OFF = "off";
	/** Nach "nicht erreichbar" so lange nicht mehr fragen (die Regeln antworten sofort). */
	static final long OFFLINE_MILLIS = 120_000;

	private static final ExecutorService EXEC = Executors.newSingleThreadExecutor(r -> {
		Thread t = new Thread(r, "SkyAttribute cloud status");
		t.setDaemon(true);
		return t;
	});
	private static volatile boolean fetched, fetching;
	private static volatile boolean off, outdated;
	private static volatile String offMessage = "", minVersion = "";
	private static volatile LocalDate limitDay;
	private static volatile int left = -1;
	private static volatile long offlineUntil;
	private static volatile int revision;
	private static volatile String message = "";
	/** Kennung des Modells laut Dienst ("openai/gpt-oss-20b"); leer, bis der Zustand gelesen ist (oder bei einem älteren Dienst). */
	private static volatile String model = "";
	private static String modVersion;

	private CloudRuntime() {}

	public static boolean available() {
		return CloudConfig.available();
	}

	public static String choice() {
		return Settings.get().onlineModel;
	}

	public static boolean allowed() {
		return available() && ON.equals(choice());
	}

	/** Darf die nächste Frage an die Cloud? (an, erlaubt, nicht abgeschaltet, nicht zu alt, Grenze frei, Netz da) */
	public static boolean usable() {
		return allowed() && !off && !outdated && !limitToday() && System.currentTimeMillis() >= offlineUntil;
	}

	private static boolean limitToday() {
		LocalDate d = limitDay;
		return d != null && d.equals(LocalDate.now(ZoneOffset.UTC));
	}

	/** Zählt jede Änderung (Einstellungen und Assistent bauen dann neu). */
	public static int revision() {
		return revision;
	}

	static String modVersion() {
		String v = modVersion;
		if (v == null) {
			v = FabricLoader.getInstance().getModContainer(SkyAttribute.MOD_ID).map(m -> m.getMetadata().getVersion().getFriendlyString()).orElse("0.0.0");
			modVersion = v = numeric(v);
		}
		return v;
	}

	/** "1.0.0-rc.1" oder "0.13.0+build" → "1.0.0" / "0.13.0" (der Dienst vergleicht x.y.z); sonst "0.0.0". */
	public static String numeric(String v) {
		java.util.regex.Matcher m = java.util.regex.Pattern.compile("^(\\d{1,3}\\.\\d{1,3}\\.\\d{1,3})").matcher(v == null ? "" : v.trim());
		return m.find() ? m.group(1) : "0.0.0";
	}

	static CloudClient client() {
		return new CloudClient(CloudConfig.url(), InstallId.get(), modVersion(), LISTENER);
	}

	/** Was die Antworten des Dienstes verraten. */
	static final CloudClient.Listener LISTENER = new CloudClient.Listener() {
		@Override
		public void left(int n) {
			left = n;
			if (n > 0 && limitToday()) limitDay = null;
			offlineUntil = 0;
			revision++;
		}

		@Override
		public void limit() {
			left = 0;
			limitDay = LocalDate.now(ZoneOffset.UTC);
			revision++;
		}

		@Override
		public void off(String msg) {
			off = true;
			offMessage = msg == null ? "" : msg;
			revision++;
		}

		@Override
		public void outdated(String min) {
			outdated = true;
			minVersion = min == null ? "" : min;
			revision++;
		}

		@Override
		public void unreachable() {
			offlineUntil = System.currentTimeMillis() + OFFLINE_MILLIS;
			revision++;
		}
	};

	/** Beim ersten Öffnen des Dashboards: einmal den Zustand abfragen (nur mit Einwilligung, im eigenen Thread, Frist 4 s). */
	public static void fetchOnce() {
		if (fetched) return;
		refresh();
	}

	/** Zustand neu abfragen (Schalter eben eingeschaltet, Einstellungen geöffnet). */
	public static void refresh() {
		if (fetching || !allowed() || Settings.ASSIST_RULES.equals(Settings.get().assistantMode)) return;
		fetched = true;
		fetching = true;
		revision++;
		CloudClient c = client();
		EXEC.submit(() -> {
			try {
				CloudClient.Status s = c.status(true);
				off = !s.enabled();
				offMessage = s.message();
				outdated = s.update();
				minVersion = s.minVersion();
				message = s.enabled() ? s.message() : "";
				if (!s.model().isBlank()) model = s.model().trim();
				if (s.left() >= 0) left = s.left();
				if ("install".equals(s.blocked()) || "ip".equals(s.blocked()) || "global".equals(s.blocked())) limitDay = LocalDate.now(ZoneOffset.UTC);
				else if (s.left() > 0) limitDay = null;
				offlineUntil = 0;
			} catch (LlmClient.LlmException e) {
				// nicht erreichbar: der Listener hat die Pause schon gesetzt; die Regeln antworten
			} catch (Throwable t) {
				SkyAttribute.LOG.warn("SkyAttribute: cloud status failed ({})", t.getClass().getSimpleName());
			} finally {
				fetching = false;
				revision++;
			}
		});
	}

	public static boolean fetching() {
		return fetching;
	}

	/** Eine Zeile Zustand für Settings › Assistant (englisch wie die Oberfläche). */
	public static String stateLine() {
		if (!available()) return "Not available in this build";
		Settings s = Settings.get();
		if (OFF.equals(s.onlineModel)) return "Off · answers come from the local rules";
		if (ASK.equals(s.onlineModel)) return "Asks once before the first question";
		if (Settings.ASSIST_RULES.equals(s.assistantMode)) return "Not used: Advanced › Mode is \"Rules only\"";
		if (fetching && left < 0) return "Checking…";
		if (outdated) return "Update SkyAttribute to use it" + (minVersion.isEmpty() ? "" : " (needs " + minVersion + ")");
		if (off) return "Paused by the service" + (offMessage.isEmpty() ? "" : " · " + offMessage);
		if (limitToday()) return "Daily limit reached";
		if (System.currentTimeMillis() < offlineUntil) return "Offline";
		if (left >= 0) return "Ready · " + left + (left == 1 ? " question" : " questions") + " left today";
		return "Ready";
	}

	/** Farbe zur Zeile: true = alles gut. */
	public static boolean stateGood() {
		return usable() && !fetching;
	}

	/**
	 * Hinweise, die der Assistent genau einmal sagt (in der Gesprächssprache): Mod zu alt (einmal je Mindestversion) und die
	 * Mitteilung des Dienstes (einmal je Text). Gemerkt in den Einstellungen.
	 */
	public static List<String> takeNotes(Lang lang) {
		List<String> out = new ArrayList<>();
		if (!allowed()) return out;
		Settings s = Settings.get();
		boolean changed = false;
		if (outdated && !minVersion.equals(s.cloudOutdatedSaid)) {
			out.add(Texts.t(lang, "cloud.outdated"));
			s.cloudOutdatedSaid = minVersion;
			changed = true;
		}
		String m = off ? offMessage : message;
		String key = m == null || m.isBlank() ? "" : Integer.toHexString(m.hashCode());
		if (!key.isEmpty() && !key.equals(s.cloudMessageSaid)) {
			out.add(Texts.t(lang, "cloud.message", m.replaceAll("§.", "").trim()));
			s.cloudMessageSaid = key;
			changed = true;
		}
		if (changed) Settings.changed();
		return out;
	}

	private static volatile String privacyFile;

	/**
	 * Datenschutz-Hinweis aus PRIVACY.md (liegt in der Jar), der Abschnitt in der Sprache des Gesprächs, ohne Markdown. Fehlt
	 * die Datei, steht dort die Kurzfassung der Karte.
	 */
	public static String privacy(Lang lang) {
		String all = privacyFile;
		if (all == null) {
			try (var in = CloudRuntime.class.getResourceAsStream("/assets/skyattribute/PRIVACY.md")) {
				all = in == null ? "" : new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
			} catch (Exception e) {
				all = "";
			}
			privacyFile = all;
		}
		String head = lang == Lang.DE ? "## Deutsch" : "## English";
		int i = all.indexOf(head);
		if (i < 0) {
			return Texts.t(lang, "consent.sent") + "\n" + Texts.t(lang, "consent.never") + "\n" + Texts.t(lang, "consent.without");
		}
		int end = all.indexOf("\n## ", i + head.length());
		String part = all.substring(i + head.length(), end < 0 ? all.length() : end);
		StringBuilder out = new StringBuilder();
		for (String line : part.strip().split("\r?\n")) {
			String l = line.replace("**", "").replace("`", "").strip();
			if (l.startsWith("- ")) l = "· " + l.substring(2);
			if (l.isEmpty()) {
				if (!out.isEmpty() && out.charAt(out.length() - 1) != '\n') out.append('\n');
				continue;
			}
			if (!out.isEmpty() && out.charAt(out.length() - 1) != '\n') out.append(l.startsWith("· ") ? "\n" : " ");
			out.append(l);
		}
		return out.toString().strip();
	}

	/** Für den Selbsttest: Sitzung vergessen (als wäre das Spiel neu gestartet). */
	public static void resetSession() {
		fetched = false;
		off = false;
		outdated = false;
		offMessage = "";
		minVersion = "";
		message = "";
		model = "";
		limitDay = null;
		left = -1;
		offlineUntil = 0;
		revision++;
	}

	public static int left() {
		return left;
	}

	/** Kennung des Modells laut Dienst; leer, solange unbekannt. */
	public static String model() {
		return model;
	}

}
