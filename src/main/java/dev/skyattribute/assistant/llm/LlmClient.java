package dev.skyattribute.assistant.llm;

import java.util.List;
import java.util.function.Consumer;

/**
 * Verbindung zu einem lokalen Sprachmodell (Ollama oder ein anderer OpenAI-kompatibler Server). Ohne Minecraft.
 * Alle Aufrufe blockieren und gehören in einen eigenen Thread; {@link Cancel} bricht ab, die Frist beendet hart.
 */
public interface LlmClient {
	/** Eine Nachricht im Gespräch. */
	record Msg(String role, String content) {
		public static Msg system(String c) {
			return new Msg("system", c);
		}

		public static Msg user(String c) {
			return new Msg("user", c);
		}

		public static Msg assistant(String c) {
			return new Msg("assistant", c);
		}
	}

	/**
	 * Eine Anfrage. {@code jsonSchema}: strukturierte Ausgabe erzwingen (null = freier Text). {@code maxTokens}: Grenze der
	 * Antwortlänge. {@code deadlineNanos}: absolute Frist (System.nanoTime()). {@code followUp}: gleich kommt noch eine
	 * Anfrage (Modell bis dahin geladen lassen, auch wenn "sofort entladen" eingestellt ist).
	 */
	/**
	 * Eine Anfrage. {@code userText}/{@code context}: der Satz des Spielers und der kurze Kontext einzeln – für Anbieter, die
	 * nur das bekommen (SkyAttribute Cloud: Werkzeug-Liste und Anleitung liegen dort).
	 */
	record Request(List<Msg> messages, String jsonSchema, int maxTokens, long deadlineNanos, boolean followUp, String userText, String context) {
		public Request(List<Msg> messages, String jsonSchema, int maxTokens, long deadlineNanos, boolean followUp) {
			this(messages, jsonSchema, maxTokens, deadlineNanos, followUp, "", "");
		}

		public Request(List<Msg> messages, String jsonSchema, int maxTokens, long deadlineNanos) {
			this(messages, jsonSchema, maxTokens, deadlineNanos, false, "", "");
		}
	}

	/** Weg für das Abzeichen: "local" (dieser PC) oder "cloud" (eigener Schlüssel, SkyAttribute Cloud). */
	default String via() {
		return "local";
	}

	/** Kann der Anbieter freien Text (Schritt 2)? Die SkyAttribute Cloud nimmt nur Schritt 1 an. */
	default boolean canWriteText() {
		return true;
	}

	/** Fortschritt während des Streamens (aus dem Arbeits-Thread). */
	interface Progress {
		Progress NONE = new Progress() {};

		/** Neuer Text der Antwort (gesamter Text bisher). */
		default void content(String soFar) {}

		/** Das Modell denkt (gesamter Denk-Text bisher). */
		default void thinking(String soFar) {}
	}

	/** Ergebnis: Antwort-Text, Denk-Text (falls das Modell ihn ausgibt), Zeiten in ms. */
	record Result(String content, String thinking, long thinkMillis, long totalMillis, long loadMillis, int tokens) {}

	/** Zustand des Servers und des Modells. */
	enum State {
		/** Kein Server unter der Adresse (Ollama nicht installiert oder nicht gestartet). */
		NOT_FOUND,
		/** Server läuft, das Modell ist nicht geladen/vorhanden. */
		MODEL_MISSING,
		READY,
		ERROR
	}

	record Health(State state, String server, String version, List<String> models, String message) {}

	/** Arbeitsspeicher des geladenen Modells (Bytes; -1 = unbekannt). */
	record Memory(long total, long vram) {}

	Health health();

	Result chat(Request r, Progress p, Cancel cancel) throws LlmException;

	/** Modell sofort aus dem Speicher nehmen (nur Ollama; sonst nichts). */
	void unload();

	Memory memory();

	/** Abbruch von außen (Knopf "Stop"). */
	final class Cancel {
		private volatile boolean cancelled;
		private volatile Runnable hook;

		public void cancel() {
			cancelled = true;
			Runnable h = hook;
			if (h != null) h.run();
		}

		public boolean cancelled() {
			return cancelled;
		}

		/** Wird beim Abbruch ausgeführt (z. B. Verbindung schließen). */
		public void onCancel(Runnable r) {
			hook = r;
			if (cancelled && r != null) r.run();
		}
	}

	/** Fehlerarten, damit der Assistent passend zurückfällt. */
	final class LlmException extends Exception {
		/**
		 * LIMIT = Tagesgrenze erreicht, AUTH = Schlüssel fehlt/falsch, CONSENT = Einwilligung fehlt (nichts gesendet), OFF = Dienst
		 * vom Betreiber abgeschaltet (still die Regeln), OUTDATED = Mod zu alt für den Dienst.
		 */
		public enum Kind {UNAVAILABLE, TIMEOUT, CANCELLED, BAD_RESPONSE, HTTP, LIMIT, AUTH, CONSENT, OFF, OUTDATED}

		public final Kind kind;

		public LlmException(Kind kind, String message) {
			super(message);
			this.kind = kind;
		}

		public LlmException(Kind kind, String message, Throwable cause) {
			super(message, cause);
			this.kind = kind;
		}
	}

	/** Für die Einstellungen: was zur Verbindung gehört. */
	record Config(String url, String model, Protocol protocol, int keepAliveSeconds, boolean cpuOnly, boolean think, int numCtx) {
		public enum Protocol {AUTO, OLLAMA, OPENAI}
	}

	static Consumer<String> ignore() {
		return s -> {};
	}
}
