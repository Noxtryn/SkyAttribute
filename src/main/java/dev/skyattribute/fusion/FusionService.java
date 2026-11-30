package dev.skyattribute.fusion;

import dev.skyattribute.data.Shard;
import dev.skyattribute.data.ShardData;

import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;

/**
 * Rechnet im Hintergrund (ein Thread): die Aufwand-Tabelle einmal je Playstyle (gemerkt, bis sich Playstyle oder Raten
 * ändern) und einzelne Wege. Nie im Zeichnen, nie im Hauptthread. Ohne Minecraft.
 */
public final class FusionService {
	private static final ExecutorService EXEC = Executors.newSingleThreadExecutor(r -> {
		Thread t = new Thread(r, "SkyAttribute fusion");
		t.setDaemon(true);
		return t;
	});
	private static volatile CostTable table;
	private static volatile CompletableFuture<CostTable> pending;
	private static volatile String pendingKey;
	private static volatile Consumer<Throwable> logError = t -> {};

	private FusionService() {}

	public static void logger(Consumer<Throwable> err) {
		logError = err;
	}

	/** Fertige Tabelle für diesen Playstyle, oder null (dann wird sie gerade gerechnet). */
	public static synchronized CostTable table(ShardData data, Playstyle p) {
		String key = p.key();
		CostTable t = table;
		if (t != null && t.data() == data && t.key().equals(key)) return t;
		if (pending == null || !key.equals(pendingKey)) {
			Playstyle snapshot = p.copy();
			pendingKey = key;
			pending = CompletableFuture.supplyAsync(() -> CostTable.compute(data, snapshot), EXEC);
			pending.whenComplete((res, err) -> {
				if (err != null) logError.accept(err);
				else synchronized (FusionService.class) {
					if (key.equals(pendingKey)) table = res;
				}
			});
		}
		return null;
	}

	/** Weg im Hintergrund rechnen. */
	public static CompletableFuture<Plan> plan(CostTable t, Shard target, int amount, Stock stock, Map<Integer, FusionCalculator.Pin> pins) {
		Map<Integer, FusionCalculator.Pin> pinCopy = Map.copyOf(pins);
		return CompletableFuture.supplyAsync(() -> new FusionCalculator(t).plan(target, amount, stock, pinCopy), EXEC);
	}
}
