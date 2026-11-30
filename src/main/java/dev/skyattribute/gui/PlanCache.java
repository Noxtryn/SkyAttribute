package dev.skyattribute.gui;

import dev.skyattribute.SkyAttribute;
import dev.skyattribute.config.PlanStore;
import dev.skyattribute.config.PlaystyleStore;
import dev.skyattribute.config.StockStore;
import dev.skyattribute.data.ShardData;
import dev.skyattribute.data.ShardDb;
import dev.skyattribute.fusion.CostTable;
import dev.skyattribute.fusion.FusionService;
import dev.skyattribute.planner.PlanProfile;
import dev.skyattribute.planner.PlanResult;
import dev.skyattribute.planner.Planner;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Das Ergebnis des aktiven Plans, für alle Seiten (Planner, Home, My Shards). Neu gerechnet wird nur, wenn sich Ziele,
 * Bestand, Playstyle oder Schalter ändern, und immer im Hintergrund. {@link #poll} im Zeichnen aufrufen ist billig
 * (vergleicht nur Zähler).
 */
public final class PlanCache {
	private static final ExecutorService EXEC = Executors.newSingleThreadExecutor(r -> {
		Thread t = new Thread(r, "SkyAttribute planner");
		t.setDaemon(true);
		return t;
	});
	private static PlanResult result;
	private static dev.skyattribute.fusion.Stock resultStock = dev.skyattribute.fusion.Stock.EMPTY, pendingStock;
	private static String resultKey = "";
	private static CompletableFuture<PlanResult> pending;
	private static String pendingKey = "";
	private static int version;
	private static long resultRevision = -1, pendingRevision = -1;

	private PlanCache() {}

	/** Aktuelles Ergebnis (kann veraltet sein, solange neu gerechnet wird) oder null. */
	public static PlanResult result() {
		return result;
	}

	/** Der Bestand, mit dem {@link #result()} gerechnet wurde (für "have / need" im HUD). */
	public static dev.skyattribute.fusion.Stock resultStock() {
		return resultStock;
	}

	/** Bestand-Stand (Profil und Änderungszähler), mit dem {@link #result()} gerechnet wurde. */
	public static long resultRevision() {
		return resultRevision;
	}

	/** Bestand-Stand jetzt (gleiche Zählweise wie {@link #resultRevision()}). */
	public static long stockRevision() {
		return ((long) StockStore.globalRevision() << 32) | (StockStore.get().revision() & 0xffffffffL);
	}

	/** Zählt jedes neue Ergebnis (Seiten bauen neu, wenn sich die Zahl ändert). */
	public static int version() {
		return version;
	}

	/** Wird gerade gerechnet (oder fehlt die Aufwand-Tabelle noch)? */
	public static boolean calculating() {
		return pending != null || (result == null && ShardDb.get() != null);
	}

	/** Prüft Änderungen und startet die Rechnung im Hintergrund. Gibt true zurück, wenn ein neues Ergebnis da ist. */
	public static boolean poll() {
		ShardData d = ShardDb.get();
		if (d == null) return false;
		if (pending != null && pending.isDone()) {
			try {
				PlanResult r = pending.getNow(null);
				if (r != null) {
					result = r;
					resultStock = pendingStock;
					resultRevision = pendingRevision;
					resultKey = pendingKey;
					version++;
				}
			} catch (Exception e) {
				SkyAttribute.LOG.error("SkyAttribute: plan calculation failed", e);
				resultKey = pendingKey; // nicht endlos neu versuchen
			}
			pending = null;
			return true;
		}
		String key = PlanStore.revision() + "|" + PlanStore.active().name + "|" + StockStore.globalRevision() + ":" + StockStore.get().revision() + "|" + PlaystyleStore.get().key();
		if (key.equals(resultKey) || pending != null) return false;
		CostTable t = FusionService.table(d, PlaystyleStore.get());
		if (t == null) return false;
		PlanProfile snapshot = PlanProfile.fromJson(PlanStore.active().toJson());
		var stock = StockStore.get().snapshot();
		pendingStock = stock;
		pendingRevision = stockRevision();
		pendingKey = key;
		pending = CompletableFuture.supplyAsync(() -> Planner.compute(d, t, snapshot, stock), EXEC);
		return false;
	}
}
