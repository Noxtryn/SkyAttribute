package dev.skyattribute.gui;

import dev.skyattribute.SkyAttribute;
import dev.skyattribute.assistant.LocalAssistant;
import dev.skyattribute.assistant.ModelAssistant;
import dev.skyattribute.assistant.llm.CloudClient;
import dev.skyattribute.assistant.llm.ConsentGate;
import dev.skyattribute.assistant.llm.HttpLlmClient;
import dev.skyattribute.assistant.llm.LlmClient;
import dev.skyattribute.config.InstallId;
import dev.skyattribute.config.KeyStore;
import dev.skyattribute.config.Settings;

import java.net.URI;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;

/**
 * Wählt den Weg zum Modell und hält den Client dazu: Local (Ollama auf diesem PC), Own key (OpenAI-kompatibler Anbieter mit
 * eigenem Schlüssel), SkyAttribute Cloud (Vermittler des Autors, versteckt bis eine Adresse eingetragen ist). Der Assistent
 * merkt davon nichts ("Text hinein, JSON heraus"). Wege außerhalb des PCs nur nach Einwilligung ({@link ConsentGate}).
 * Modus Auto: Local, wenn bereit; sonst Own key oder Cloud, wenn eingerichtet und eingewilligt; sonst die Regeln. Netzwerk
 * nur auf Anfrage (Eingabe, Dashboard öffnen, Einstellungen, Knopf "Test"), in einem eigenen Thread.
 */
public final class ModelRuntime {
	public enum Route {LOCAL, KEY, CLOUD}

	private static final ExecutorService EXEC = Executors.newSingleThreadExecutor(r -> {
		Thread t = new Thread(r, "SkyAttribute model check");
		t.setDaemon(true);
		return t;
	});
	private static ModelAssistant assistant;
	private static LlmClient client;
	private static String key = "";
	private static volatile LlmClient.Health health;
	/** Für welche Adresse und welches Modell {@link #health} gilt (ein Zustand der alten Adresse zählt nicht). */
	private static volatile String healthFor = "";
	private static volatile boolean checking;
	private static volatile int revision;
	private static volatile long checkedAt;

	private ModelRuntime() {}

	static LlmClient.Config localConfig() {
		Settings s = Settings.get();
		LlmClient.Config.Protocol p = switch (s.modelProtocol) {
			case Settings.PROTOCOL_OLLAMA -> LlmClient.Config.Protocol.OLLAMA;
			case Settings.PROTOCOL_OPENAI -> LlmClient.Config.Protocol.OPENAI;
			default -> LlmClient.Config.Protocol.AUTO;
		};
		return new LlmClient.Config(s.modelUrl, s.modelName, p, s.modelKeepAlive, s.modelCpuOnly, s.modelThink, 4096);
	}

	/** Frist je Antwort: "CPU only" ist langsam, dort 60 s; eigener Schlüssel 25 s; Cloud wenige Sekunden, dann die Regeln. */
	static int timeout(Route r) {
		Settings s = Settings.get();
		if (r == Route.LOCAL) return s.modelCpuOnly ? Math.max(60, s.modelTimeout) : s.modelTimeout;
		if (r == Route.CLOUD) return CLOUD_TIMEOUT_SECONDS;
		return Math.max(25, s.modelTimeout);
	}

	/** Cloud: nach so vielen Sekunden antworten die Regeln (Netz weg, Dienst langsam). */
	public static final int CLOUD_TIMEOUT_SECONDS = 8;

	public static boolean keyConsented() {
		Settings s = Settings.get();
		return !s.keyUrl.isBlank() && s.keyUrl.trim().equals(s.consentKey);
	}

	/** Cloud erlaubt ("Online model" an, Adresse in der Jar). */
	public static boolean cloudConsented() {
		return CloudRuntime.allowed();
	}

	static boolean keyReady() {
		Settings s = Settings.get();
		return KeyStore.has() && !s.keyUrl.isBlank() && !s.keyModel.isBlank() && keyConsented();
	}

	/** Läuft Ollama auf diesem PC mit dem Modell? */
	public static boolean localReady() {
		LlmClient.Health h = health;
		Settings s = Settings.get();
		return addressAllowed(s.modelUrl) && h != null && h.state() == LlmClient.State.READY && healthFor.equals(s.modelUrl + "|" + s.modelName);
	}

	/**
	 * Weg für die nächste Antwort, oder null (die Regeln antworten). Auto: lokales Modell, wenn bereit; sonst der eigene
	 * Schlüssel, wenn eingerichtet und erlaubt; sonst die Cloud, wenn erlaubt und nutzbar (an, nicht zu alt, Grenze frei, Netz
	 * da); sonst die Regeln.
	 */
	public static Route route() {
		Settings s = Settings.get();
		if (Settings.ASSIST_RULES.equals(s.assistantMode)) return null;
		if (Settings.ASSIST_MODEL.equals(s.assistantMode)) {
			return switch (s.modelSource) {
				case Settings.SOURCE_KEY -> Route.KEY;
				case Settings.SOURCE_CLOUD -> CloudRuntime.available() ? Route.CLOUD : (addressAllowed(s.modelUrl) ? Route.LOCAL : null);
				default -> addressAllowed(s.modelUrl) ? Route.LOCAL : null;
			};
		}
		if (localReady()) return Route.LOCAL;
		if (keyReady()) return Route.KEY;
		if (CloudRuntime.usable()) return Route.CLOUD;
		return null;
	}

	/**
	 * Soll der Assistent vor dieser Frage einmal um Erlaubnis für die Cloud fragen? Nur wenn es die Cloud in dieser Jar gibt,
	 * noch nicht entschieden ist und sonst kein Modell bereitsteht (lokal oder eigener Schlüssel).
	 */
	public static boolean shouldAskForCloud() {
		Settings s = Settings.get();
		return CloudRuntime.available() && CloudRuntime.ASK.equals(s.onlineModel) && Settings.ASSIST_AUTO.equals(s.assistantMode)
				&& !localReady() && !keyReady();
	}

	/** Modell benutzen? (sonst die Regeln, ohne Hinweis) */
	public static boolean useModel() {
		return route() != null;
	}

	/** Text für das Abzeichen oben im Assistenten. */
	public static String badge() {
		Route r = route();
		return r == null ? "Local rules" : r == Route.LOCAL ? "Model (local)" : "Model (cloud)";
	}

	public static boolean addressAllowed(String url) {
		return HttpLlmClient.isLocal(url) || url.trim().equals(Settings.get().modelRemoteOk);
	}

	private static LlmClient build(Route r) {
		Settings s = Settings.get();
		return switch (r) {
			case LOCAL -> new HttpLlmClient(localConfig());
			case KEY -> new ConsentGate(new HttpLlmClient(new LlmClient.Config(s.keyUrl.trim(), s.keyModel.trim(), LlmClient.Config.Protocol.OPENAI, 0, false,
					false, 0), new HttpLlmClient.Remote(KeyStore.get(), s.keyReasoning.trim())), ModelRuntime::keyConsented);
			case CLOUD -> new ConsentGate(CloudRuntime.client(), ModelRuntime::cloudConsented);
		};
	}

	/** Schlüssel des Clients: Weg und Einstellungen (vom Schlüssel nur ein Prüfwert, nie der Schlüssel selbst). */
	private static String keyFor(Route r) {
		Settings s = Settings.get();
		return switch (r) {
			case LOCAL -> "L|" + localConfig() + "|" + timeout(r);
			case KEY -> "K|" + s.keyUrl + "|" + s.keyModel + "|" + s.keyReasoning + "|" + Integer.toHexString(KeyStore.get().hashCode()) + "|" + timeout(r);
			case CLOUD -> "C|" + dev.skyattribute.config.CloudConfig.url() + "|" + timeout(r);
		};
	}

	static synchronized LlmClient client(Route r) {
		String k = keyFor(r);
		if (client == null || !k.equals(key)) {
			client = build(r);
			assistant = null;
			key = k;
		}
		return client;
	}

	static synchronized ModelAssistant assistant(LocalAssistant local) {
		Route r = route();
		LlmClient c = client(r == null ? Route.LOCAL : r);
		if (assistant == null) assistant = new ModelAssistant(c, local, timeout(r == null ? Route.LOCAL : r));
		// Grund klein unter der Antwort, wenn ein Modell versucht wurde und nicht antwortete (auch im Modus Auto)
		return assistant.options(false, Settings.get().modelText);
	}

	/** Zustand von Ollama auf diesem PC (für Auto und die Einstellungen). */
	public static LlmClient.Health health() {
		return health;
	}

	public static boolean checking() {
		return checking;
	}

	/** Zählt jedes neue Prüfergebnis (Seiten bauen dann neu). */
	public static int revision() {
		return revision;
	}

	/** Ollama auf diesem PC prüfen (im eigenen Thread). */
	public static void check() {
		if (checking) return;
		checking = true;
		HttpLlmClient c = new HttpLlmClient(localConfig());
		String forKey = Settings.get().modelUrl + "|" + Settings.get().modelName;
		EXEC.submit(() -> {
			try {
				health = c.health();
				healthFor = forKey;
			} catch (Throwable t) {
				health = new LlmClient.Health(LlmClient.State.ERROR, "", "", List.of(), t.getClass().getSimpleName());
			} finally {
				checking = false;
				checkedAt = System.currentTimeMillis();
				revision++;
			}
		});
	}

	/** Beim Öffnen des Dashboards: im Modus Auto/Model den lokalen Zustand im Hintergrund prüfen (höchstens einmal pro Minute). */
	public static void checkSoon() {
		// Cloud: einmal je Sitzung den Zustand (nur mit Einwilligung; sonst keine Verbindung)
		CloudRuntime.fetchOnce();
		Settings s = Settings.get();
		if (Settings.ASSIST_RULES.equals(s.assistantMode) || !addressAllowed(s.modelUrl)) return;
		if (checking || System.currentTimeMillis() - checkedAt < 60_000) return;
		check();
	}

	/** Weg für den Knopf "Test": der gewählte Weg (Modus Model) bzw. der, den Auto gerade nehmen würde, sonst Local. */
	static Route testRoute() {
		Settings s = Settings.get();
		Route r = route();
		if (r != null) return r;
		return switch (s.modelSource) {
			case Settings.SOURCE_KEY -> Route.KEY;
			case Settings.SOURCE_CLOUD -> CloudRuntime.available() ? Route.CLOUD : Route.LOCAL;
			default -> Route.LOCAL;
		};
	}

	/** Knopf "Test": Zustand prüfen und eine winzige Frage stellen; Ergebnis als ein Satz. Ohne Einwilligung geht nichts hinaus. */
	public static void test(Consumer<String> done) {
		if (checking) return;
		checking = true;
		Route route = testRoute();
		LlmClient c = build(route);
		EXEC.submit(() -> {
			String out;
			try {
				LlmClient.Health h = c.health();
				if (route == Route.LOCAL) {
					health = h;
					healthFor = Settings.get().modelUrl + "|" + Settings.get().modelName;
				}
				if (h.state() != LlmClient.State.READY) {
					out = h.message();
				} else if (route == Route.CLOUD) {
					out = "Ready: SkyAttribute Cloud answers" + (h.models().isEmpty() ? "" : " (" + h.models().get(0) + ")");
				} else {
					long t0 = System.nanoTime();
					LlmClient.Result r = c.chat(new LlmClient.Request(List.of(LlmClient.Msg.user("Reply with the single word OK.")), null, 8,
							System.nanoTime() + 60_000_000_000L), LlmClient.Progress.NONE, new LlmClient.Cancel());
					long ms = (System.nanoTime() - t0) / 1_000_000;
					LlmClient.Memory m = c.memory();
					String mem = m.total() <= 0 ? "" : String.format(Locale.ROOT, ", %.1f GB in memory (%s)", m.total() / 1e9,
							m.vram() <= 0 ? "CPU" : m.vram() >= m.total() ? "graphics card" : String.format(Locale.ROOT, "%.0f%% on the graphics card",
									100.0 * m.vram() / m.total()));
					String where = route == Route.LOCAL ? "" : " via " + host(Settings.get().keyUrl);
					out = "Ready" + where + ": answered \"" + r.content().replaceAll("\\s+", " ").trim() + "\" in "
							+ String.format(Locale.ROOT, "%.1f", ms / 1000.0) + " s" + (r.loadMillis() > 100 ? String.format(Locale.ROOT, " (%.1f s loading)",
							r.loadMillis() / 1000.0) : "") + mem;
				}
			} catch (LlmClient.LlmException e) {
				out = switch (e.kind) {
					case UNAVAILABLE -> "Nothing answered: " + e.getMessage();
					case TIMEOUT -> "No answer within 60 s";
					case AUTH -> "The provider rejected the key";
					case LIMIT -> "Limit reached at the provider";
					case CONSENT -> "Not allowed to send yet";
					default -> e.kind + ": " + e.getMessage();
				};
			} catch (Throwable t) {
				SkyAttribute.LOG.warn("SkyAttribute: model test failed ({})", t.getClass().getSimpleName());
				out = "Test failed: " + t.getClass().getSimpleName();
			} finally {
				checking = false;
				revision++;
			}
			done.accept(out);
		});
	}

	public static String host(String url) {
		try {
			String h = URI.create(url.trim()).getHost();
			return h == null ? url : h;
		} catch (RuntimeException e) {
			return url;
		}
	}

	/** Nach einer Antwort: bei "sofort entladen" das lokale Modell aus dem Speicher nehmen (im eigenen Thread). */
	static void afterAnswer() {
		if (Settings.get().modelKeepAlive > 0 || route() != Route.LOCAL) return;
		LlmClient c = client(Route.LOCAL);
		EXEC.submit(c::unload);
	}
}
