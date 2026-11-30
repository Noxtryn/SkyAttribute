package dev.skyattribute.data;

import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;

/**
 * Zugang zu den Shard-Daten für die Mod. Lädt einmal, beim ersten Bedarf, in einem Hintergrund-Thread (nicht beim
 * Mod-Start, nicht im Zeichnen). Danach unveränderlich. Schlägt das Laden fehl, bleibt die Mod benutzbar:
 * {@link #state()} ist dann FAILED und {@link #error()} sagt warum.
 */
public final class ShardDb {
	public enum State {
		NOT_STARTED, LOADING, READY, FAILED
	}

	private static final AtomicReference<State> STATE = new AtomicReference<>(State.NOT_STARTED);
	private static volatile ShardData data;
	private static volatile String error;
	private static volatile long loadMillis = -1;
	/** Optional: Logger der Mod (damit dieses Paket keine Abhängigkeit braucht). */
	private static volatile Consumer<String> log = s -> {};
	private static volatile Consumer<Throwable> logError = t -> {};

	private ShardDb() {}

	public static void logger(Consumer<String> info, Consumer<Throwable> err) {
		log = info;
		logError = err;
	}

	/** Startet das Laden, falls noch nicht geschehen. Kehrt sofort zurück. */
	public static void request() {
		if (!STATE.compareAndSet(State.NOT_STARTED, State.LOADING)) return;
		Thread t = new Thread(ShardDb::loadNow, "SkyAttribute data loader");
		t.setDaemon(true);
		t.start();
	}

	private static void loadNow() {
		long start = System.nanoTime();
		try {
			ShardData d = ShardDataLoader.loadBundled();
			loadMillis = (System.nanoTime() - start) / 1_000_000;
			data = d;
			STATE.set(State.READY);
			log.accept("shard data loaded: " + d.size() + " shards, " + d.recipes().size() + " recipes in " + loadMillis + " ms");
		} catch (Throwable e) {
			error = e.getClass().getSimpleName() + (e.getMessage() != null ? ": " + e.getMessage() : "");
			STATE.set(State.FAILED);
			logError.accept(e);
		}
	}

	public static State state() {
		return STATE.get();
	}

	/** Die Daten, oder null, solange sie nicht geladen sind. Startet das Laden bei Bedarf. */
	public static ShardData get() {
		ShardData d = data;
		if (d == null) request();
		return d;
	}

	public static String error() {
		return error;
	}

	/** Ladezeit in ms, -1 = noch nicht geladen. */
	public static long loadMillis() {
		return loadMillis;
	}
}
