package dev.skyattribute.assistant.llm;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.net.ConnectException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpConnectTimeoutException;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

/**
 * SkyAttribute Cloud: ein kleiner Vermittler-Dienst des Mod-Autors (Ordner {@code cloud/}). Die Mod schickt nur den Satz
 * (höchstens 300 Zeichen), den kurzen Kontext (höchstens 600), eine zufällige Kennung der Installation und die Mod-Version –
 * keinen Schlüssel, keinen Spielernamen, keine UUID, keinen Server, kein Inventar. Anleitung und Werkzeug-Liste liegen beim
 * Dienst; er nimmt nur Schritt 1 an (das JSON des Plans), freien Text schreibt er nicht. Je Frage genau ein Aufruf.
 * <p>Antworten des Dienstes: 200 Plan + Rest für heute, 429 Grenze, 503 "off" (vom Betreiber aus) oder Anbieter belegt, 426 Mod zu
 * alt, 502/504 Anbieter lehnt ab oder ist zu langsam. Bei Fehlern nennt der Dienst einen kurzen Text und Code ("provider error 403",
 * "denied"); beides steht in der Fehlermeldung (cloudCheck und der Test-Knopf zeigen es).
 * Der {@link Listener} erfährt davon (Rest, aus, zu alt, nicht erreichbar), damit die Mod den Weg ohne weitere Aufrufe wählt.
 * Die Adresse erscheint in keinem Text (Fehler nennen nur "SkyAttribute Cloud").
 */
public final class CloudClient implements LlmClient {
	public static final int MAX_TEXT = 300, MAX_CONTEXT = 600;

	/** Was die Antworten über den Dienst verraten. Alle Methoden kommen aus dem Hintergrund-Thread. */
	public interface Listener {
		void left(int left);

		void limit();

		void off(String message);

		void outdated(String minVersion);

		/** Netz weg oder Dienst antwortet nicht: eine Weile nicht mehr fragen. */
		void unreachable();

		Listener NONE = new Listener() {
			@Override
			public void left(int left) {}

			@Override
			public void limit() {}

			@Override
			public void off(String message) {}

			@Override
			public void outdated(String minVersion) {}

			@Override
			public void unreachable() {}
		};
	}

	/**
	 * Zustand des Dienstes ({@code left} = -1, wenn ohne Kennung gefragt). {@code model}: Kennung des Modells beim Anbieter
	 * ("openai/gpt-oss-20b"), für den Kopf des Assistenten; leer bei einem älteren Dienst.
	 */
	public record Status(boolean enabled, boolean update, String minVersion, String message, int limit, int left, String blocked, String model) {
		public static Status parse(String json) {
			JsonObject o = JsonParser.parseString(json).getAsJsonObject();
			return new Status(bool(o, "enabled", true), bool(o, "update", false), str(o, "minVersion"), str(o, "message"), num(o, "limit", -1),
					num(o, "left", -1), str(o, "blocked"), str(o, "model"));
		}
	}

	private final String url;
	private final String installId;
	private final String modVersion;
	private final Listener listener;
	private final HttpClient http;

	public CloudClient(String url, String installId, String modVersion, Listener listener) {
		String u = url.trim();
		while (u.endsWith("/")) u = u.substring(0, u.length() - 1);
		this.url = u;
		this.installId = installId;
		this.modVersion = modVersion == null || !modVersion.matches("\\d{1,3}\\.\\d{1,3}\\.\\d{1,3}") ? "0.0.0" : modVersion;
		this.listener = listener == null ? Listener.NONE : listener;
		this.http = HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1).connectTimeout(Duration.ofSeconds(3)).build();
	}

	@Override
	public String via() {
		return "cloud";
	}

	@Override
	public boolean canWriteText() {
		return false;
	}

	/** Was die Mod an den Dienst schickt (öffentlich für Tests: genau das und nichts mehr). */
	public String body(Request req) {
		JsonObject o = new JsonObject();
		o.addProperty("v", 1);
		o.addProperty("install", installId);
		o.addProperty("text", cut(req.userText(), MAX_TEXT));
		o.addProperty("context", cut(req.context(), MAX_CONTEXT));
		o.addProperty("mod", modVersion);
		return o.toString();
	}

	private static String cut(String s, int n) {
		String t = s == null ? "" : s.trim();
		return t.length() > n ? t.substring(0, n) : t;
	}

	/** Adresse für den Zustand (öffentlich für Tests): mit Kennung nur, wenn {@code withId}. */
	public String statusUri(boolean withId) {
		return url + "/v1/status?mod=" + modVersion + (withId ? "&install=" + URLEncoder.encode(installId, StandardCharsets.UTF_8) : "");
	}

	/**
	 * Zustand des Dienstes (zählt nichts). Ohne Einwilligung ohne Kennung: dann nur an/aus, Mindestversion und Mitteilung.
	 * Frist 4 s. Wirft {@link LlmException} (UNAVAILABLE/TIMEOUT/HTTP/BAD_RESPONSE).
	 */
	public Status status(boolean withId) throws LlmException {
		HttpResponse<String> r;
		try {
			r = http.send(HttpRequest.newBuilder(URI.create(statusUri(withId))).timeout(Duration.ofSeconds(4)).GET().build(),
					HttpResponse.BodyHandlers.ofString());
		} catch (java.net.http.HttpTimeoutException e) {
			listener.unreachable();
			throw new LlmException(LlmException.Kind.TIMEOUT, "SkyAttribute Cloud too slow");
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
			throw new LlmException(LlmException.Kind.CANCELLED, "interrupted");
		} catch (Exception e) {
			listener.unreachable();
			throw new LlmException(LlmException.Kind.UNAVAILABLE, "SkyAttribute Cloud not reachable");
		}
		if (r.statusCode() != 200) throw new LlmException(LlmException.Kind.HTTP, "SkyAttribute Cloud answered HTTP " + r.statusCode());
		Status s;
		try {
			s = Status.parse(r.body());
		} catch (RuntimeException e) {
			throw new LlmException(LlmException.Kind.BAD_RESPONSE, "unreadable status");
		}
		if (s.update()) listener.outdated(s.minVersion());
		if (!s.enabled()) listener.off(s.message());
		if (withId && s.left() >= 0) listener.left(s.left());
		return s;
	}

	@Override
	public Health health() {
		try {
			Status s = status(false);
			if (!s.enabled()) return new Health(State.ERROR, "SkyAttribute Cloud", "", List.of(), "Paused by the service");
			if (s.update()) return new Health(State.ERROR, "SkyAttribute Cloud", "", List.of(), "Update SkyAttribute to use it");
			return new Health(State.READY, "SkyAttribute Cloud", "", List.of(), "Ready");
		} catch (LlmException e) {
			State st = e.kind == LlmException.Kind.UNAVAILABLE ? State.NOT_FOUND : State.ERROR;
			return new Health(st, "", "", List.of(), e.kind == LlmException.Kind.TIMEOUT ? "SkyAttribute Cloud too slow" : "SkyAttribute Cloud not reachable");
		}
	}

	@Override
	public Result chat(Request req, Progress p, Cancel cancel) throws LlmException {
		if (req.jsonSchema() == null) throw new LlmException(LlmException.Kind.BAD_RESPONSE, "the cloud only plans (step 1)");
		long t0 = System.nanoTime();
		long left = req.deadlineNanos() - t0;
		if (left <= 0) throw new LlmException(LlmException.Kind.TIMEOUT, "no time left");
		HttpRequest hr = HttpRequest.newBuilder(URI.create(url + "/v1/plan")).timeout(Duration.ofNanos(left))
				.header("Content-Type", "application/json").POST(HttpRequest.BodyPublishers.ofString(body(req), StandardCharsets.UTF_8)).build();
		CompletableFuture<HttpResponse<String>> f = http.sendAsync(hr, HttpResponse.BodyHandlers.ofString());
		cancel.onCancel(() -> f.cancel(true));
		HttpResponse<String> resp;
		try {
			resp = f.get(left, TimeUnit.NANOSECONDS);
		} catch (java.util.concurrent.TimeoutException e) {
			f.cancel(true);
			listener.unreachable();
			throw new LlmException(LlmException.Kind.TIMEOUT, "timeout");
		} catch (java.util.concurrent.CancellationException e) {
			throw new LlmException(LlmException.Kind.CANCELLED, "cancelled");
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
			throw new LlmException(LlmException.Kind.CANCELLED, "interrupted");
		} catch (java.util.concurrent.ExecutionException e) {
			Throwable c = e.getCause();
			listener.unreachable();
			if (c instanceof java.net.http.HttpTimeoutException && !(c instanceof HttpConnectTimeoutException)) {
				throw new LlmException(LlmException.Kind.TIMEOUT, "timeout");
			}
			throw new LlmException(LlmException.Kind.UNAVAILABLE, c instanceof ConnectException || c instanceof HttpConnectTimeoutException
					? "SkyAttribute Cloud not reachable" : "SkyAttribute Cloud not reachable (" + (c == null ? "?" : c.getClass().getSimpleName()) + ")");
		} finally {
			cancel.onCancel(null);
		}
		if (cancel.cancelled()) throw new LlmException(LlmException.Kind.CANCELLED, "cancelled");
		String body = resp.body() == null ? "" : resp.body();
		JsonObject o = null;
		try {
			JsonElement e = JsonParser.parseString(body);
			if (e.isJsonObject()) o = e.getAsJsonObject();
		} catch (RuntimeException e) {
			o = null;
		}
		int code = resp.statusCode();
		if (o != null && o.has("left") && o.get("left").isJsonPrimitive()) listener.left(num(o, "left", -1));
		switch (code) {
			case 200 -> {}
			case 429 -> {
				listener.limit();
				throw new LlmException(LlmException.Kind.LIMIT, "daily limit");
			}
			case 426 -> {
				listener.outdated(o == null ? "" : str(o, "minVersion"));
				throw new LlmException(LlmException.Kind.OUTDATED, "mod too old for the cloud");
			}
			case 503 -> {
				if (o != null && "off".equals(str(o, "error"))) {
					listener.off(str(o, "message"));
					throw new LlmException(LlmException.Kind.OFF, "switched off by the service");
				}
				throw new LlmException(LlmException.Kind.UNAVAILABLE, "SkyAttribute Cloud busy" + detail(o));
			}
			case 504 -> throw new LlmException(LlmException.Kind.TIMEOUT, "model too slow" + detail(o));
			default -> throw new LlmException(LlmException.Kind.HTTP, "SkyAttribute Cloud HTTP " + code + detail(o));
		}
		String content = o != null && o.has("content") && o.get("content").isJsonPrimitive() ? o.get("content").getAsString() : null;
		if (content == null) throw new LlmException(LlmException.Kind.BAD_RESPONSE, "no content");
		return new Result(content.trim(), "", 0, (System.nanoTime() - t0) / 1_000_000, 0, 0);
	}

	/**
	 * Kurzer Grund aus der Antwort des Dienstes: ": provider error 403 (denied)". Nur Buchstaben, Ziffern und wenige Zeichen,
	 * höchstens 60 je Teil, damit nichts Fremdes in Texte der Mod gelangt.
	 */
	static String detail(JsonObject o) {
		if (o == null) return "";
		String error = clean(str(o, "error")), code = clean(str(o, "code"));
		String d = error.isEmpty() ? code : code.isEmpty() || error.contains(code) ? error : error + " (" + code + ")";
		return d.isEmpty() ? "" : ": " + d;
	}

	private static String clean(String s) {
		String t = s == null ? "" : s.replaceAll("[^A-Za-z0-9 ._:/()-]", "").trim();
		return t.length() > 60 ? t.substring(0, 60) : t;
	}

	private static boolean bool(JsonObject o, String k, boolean d) {
		try {
			return o.has(k) && o.get(k).isJsonPrimitive() ? o.get(k).getAsBoolean() : d;
		} catch (RuntimeException e) {
			return d;
		}
	}

	private static int num(JsonObject o, String k, int d) {
		try {
			return o.has(k) && o.get(k).isJsonPrimitive() ? o.get(k).getAsInt() : d;
		} catch (RuntimeException e) {
			return d;
		}
	}

	private static String str(JsonObject o, String k) {
		try {
			return o.has(k) && o.get(k).isJsonPrimitive() ? o.get(k).getAsString() : "";
		} catch (RuntimeException e) {
			return "";
		}
	}

	@Override
	public void unload() {}

	@Override
	public Memory memory() {
		return new Memory(-1, -1);
	}
}
