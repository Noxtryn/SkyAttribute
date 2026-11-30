package dev.skyattribute.hud;

import dev.skyattribute.fusion.Plan;
import dev.skyattribute.fusion.Stock;
import dev.skyattribute.planner.Goal;
import dev.skyattribute.planner.PlanProfile;
import dev.skyattribute.planner.PlanResult;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.ToDoubleFunction;

/**
 * Baut die Zeilen des HUD (ohne Minecraft, getestet): aus dem Plan der angehefteten Ziele, der Region, dem Bestand und den
 * gemessenen Raten. Zeilen = Shards, die man hier sammeln muss (Reihenfolge wie im Planer), fertige Zeilen bleiben
 * {@link #DONE_SHOW_MILLIS} sichtbar. Fuß: wohin es als Nächstes geht, und was man jetzt fusionieren/syphonen kann.
 */
public final class HudBuilder {
	/** So lange bleibt eine fertige Zeile mit Haken stehen. */
	public static final long DONE_SHOW_MILLIS = 4000;
	/** Shards ohne feste Insel ("Anywhere") passen überall. */
	public static final String ANYWHERE = "Anywhere";

	/** Eine Zeile: have / need, Fortschritt, Art und Ort, Rate (Shards pro Stunde; gemessen oder geschätzt), Restzeit. */
	public record Row(String shardId, String name, int have, int need, double progress, String place, double rate, boolean measured,
			long secondsLeft, boolean done) {}

	/**
	 * Was das HUD zeigt. {@code region} = stabile Region (null = unbekannt), {@code planPercent} = Fortschritt des Plans,
	 * {@code more} = weitere Zeilen, {@code next} = "Dwarven Mines · 640 Glacite Walker" oder null, {@code actions} =
	 * "Fuse 12 × Leatherback" usw., {@code regionDone} = hier ist alles gesammelt.
	 */
	public record View(String region, int planPercent, List<Row> rows, int more, String next, List<String> actions, boolean regionDone,
			List<String> newlyDone) {
		public static final View EMPTY = new View(null, 0, List.of(), 0, null, List.of(), false, List.of());

		public boolean empty() {
			return rows.isEmpty() && next == null && actions.isEmpty();
		}
	}

	private HudBuilder() {}

	/** Nur angeheftete, nicht pausierte Ziele (Kopie; IDs bleiben). */
	public static PlanProfile pinned(PlanProfile p) {
		PlanProfile c = PlanProfile.fromJson(p.toJson());
		c.goals.removeIf(g -> !g.onHud || g.paused);
		return c;
	}

	/** Sind alle aktiven Ziele angeheftet? (Dann reicht das normale Plan-Ergebnis.) */
	public static boolean allPinned(PlanProfile p) {
		for (Goal g : p.goals) if (!g.paused && !g.onHud) return false;
		return true;
	}

	/** Gehört eine Sammel-Region zur aktuellen? Gleiche Insel (auch Eltern-/Kind-Region) oder "Anywhere". */
	static boolean here(String collectRegion, String region, Map<String, String> parentOf) {
		if (region == null || collectRegion == null) return false;
		if (collectRegion.equalsIgnoreCase(ANYWHERE)) return true;
		String a = top(collectRegion, parentOf), b = top(region, parentOf);
		return a.equalsIgnoreCase(b);
	}

	private static String top(String r, Map<String, String> parentOf) {
		String p = parentOf.get(r);
		return p == null ? r : p;
	}

	/**
	 * @param result     Plan der angehefteten Ziele (null = keiner)
	 * @param planStock  Bestand, mit dem der Plan gerechnet wurde
	 * @param live       Bestand jetzt (läuft über den Chat-Leser mit)
	 * @param measured   gemessene Rate je Shard-ID (Shards pro Stunde, &lt;= 0 = nicht gemessen)
	 * @param doneAt     wann eine Zeile fertig wurde (vom Aufrufer gemerkt; neue stehen in {@link View#newlyDone})
	 */
	public static View build(PlanResult result, Map<String, String> parentOf, String region, Stock planStock, Stock live,
			ToDoubleFunction<String> measured, HudOptions o, Map<String, Long> doneAt, long now) {
		return build(result, parentOf, region, planStock, live, measured, o, doneAt, now, View.EMPTY);
	}

	/**
	 * Wie oben, mit der vorigen Ansicht: Ist ein Shard fertig, nimmt der Planer ihn aus der Sammel-Liste. Die Zeile bleibt
	 * dann noch {@link #DONE_SHOW_MILLIS} mit Haken stehen, und "Region fertig" erkennt den Übergang.
	 */
	public static View build(PlanResult result, Map<String, String> parentOf, String region, Stock planStock, Stock live,
			ToDoubleFunction<String> measured, HudOptions o, Map<String, Long> doneAt, long now, View previous) {
		if (result == null || result.plan == null || result.empty()) return View.EMPTY;
		List<Row> open = new ArrayList<>(), done = new ArrayList<>();
		List<String> newlyDone = new ArrayList<>();
		boolean any = false;
		for (Plan.Collect c : result.plan.collect) {
			if (!here(c.region(), region, parentOf)) continue;
			any = true;
			String id = c.shard().id();
			int need = Math.max(1, planStock.count(id) + c.amount());
			int have = Math.max(0, Math.min(need, live.count(id)));
			boolean isDone = have >= need;
			if (isDone) {
				Long t = doneAt.get(id);
				if (t == null) newlyDone.add(id);
				else if (now - t > DONE_SHOW_MILLIS) continue;
			}
			double est = c.hours() > 0 ? c.amount() / c.hours() : 0;
			double m = measured.applyAsDouble(id);
			double rate = m > 0 ? m : est;
			long left = isDone || rate <= 0 ? 0 : Math.round((need - have) / rate * 3600);
			String place = c.kind() == null ? "" : c.kind();
			String where = c.place() == null ? "" : withoutName(c.place(), c.shard().name());
			if (!where.isEmpty()) place = place.isEmpty() ? where : place + " · " + where;
			else if (c.region() != null && !c.region().isBlank()) place = place.isEmpty() ? c.region() : place + " · " + c.region();
			Row row = new Row(id, c.shard().name(), have, need, have / (double) need, place, rate, m > 0, left, isDone);
			(isDone ? done : open).add(row);
		}
		// eben fertig gewordene Zeilen (der Planer hat sie schon weggenommen)
		boolean sameRegion = previous != null && region != null && region.equals(previous.region());
		if (sameRegion) {
			for (Row p : previous.rows()) {
				if (open.stream().anyMatch(r -> r.shardId().equals(p.shardId())) || done.stream().anyMatch(r -> r.shardId().equals(p.shardId()))) continue;
				if (live.count(p.shardId()) < p.need()) continue; // weg aus einem anderen Grund (Ziel gelöscht, Plan geändert)
				Long t = doneAt.get(p.shardId());
				if (t == null) newlyDone.add(p.shardId());
				else if (now - t > DONE_SHOW_MILLIS) continue;
				done.add(new Row(p.shardId(), p.name(), p.need(), p.need(), 1, p.place(), p.rate(), p.measured(), 0, true));
			}
		}
		List<Row> rows = new ArrayList<>(open);
		rows.addAll(done);
		int more = Math.max(0, rows.size() - o.maxRows());
		if (more > 0) rows = new ArrayList<>(rows.subList(0, o.maxRows()));
		boolean hadOpen = sameRegion && previous.rows().stream().anyMatch(r -> !r.done());
		boolean regionDone = open.isEmpty() && (any || hadOpen || (sameRegion && previous.regionDone()));
		String next = o.showNext() && open.isEmpty() ? next(result, parentOf, region) : null;
		List<String> actions = new ArrayList<>();
		if (o.showActions()) {
			for (PlanResult.NextStep s : result.nextSteps) {
				if (actions.size() >= 2) break;
				if (s.kind() == PlanResult.StepKind.SYPHON || s.kind() == PlanResult.StepKind.FUSE) actions.add(shortAction(s.title()));
			}
		}
		return new View(region, (int) Math.round(result.totalProgress * 100), List.copyOf(rows), more, next, List.copyOf(actions), regionDone,
				List.copyOf(newlyDone));
	}

	/** Wohin als Nächstes: die Region mit dem meisten Rest-Aufwand (außer hier), mit ihrem größten Posten. */
	static String next(PlanResult r, Map<String, String> parentOf, String region) {
		Map<String, double[]> hours = new LinkedHashMap<>();
		Map<String, Plan.Collect> biggest = new LinkedHashMap<>();
		for (Plan.Collect c : r.plan.collect) {
			if (c.amount() <= 0 || here(c.region(), region, parentOf)) continue;
			String key = top(c.region(), parentOf);
			hours.computeIfAbsent(key, k -> new double[1])[0] += c.hours();
			Plan.Collect b = biggest.get(key);
			if (b == null || c.amount() > b.amount()) biggest.put(key, c);
		}
		String best = null;
		for (var e : hours.entrySet()) if (best == null || e.getValue()[0] > hours.get(best)[0]) best = e.getKey();
		if (best == null) return null;
		Plan.Collect c = biggest.get(best);
		return best + " · " + c.amount() + " " + c.shard().name();
	}

	/** "Phanpyre, Lasso" → "Lasso": der Shard-Name steht schon in der Zeile (Ort = Fundort, Mob, Werkzeug). */
	static String withoutName(String place, String shardName) {
		List<String> parts = new ArrayList<>();
		for (String p : place.split(",")) {
			String t = p.trim();
			if (!t.isEmpty() && !t.equalsIgnoreCase(shardName)) parts.add(t);
		}
		return String.join(", ", parts);
	}

	/** Kurz für die schmale Karte: "Syphon Leviathan to level 10" → "Syphon Leviathan → 10". */
	static String shortAction(String title) {
		return title.replace(" to level ", " → ");
	}

	/** "1 h 05 min", "12 min", "45 s". */
	public static String time(long seconds) {
		if (seconds <= 0) return "";
		if (seconds < 60) return seconds + " s";
		long m = seconds / 60;
		if (m < 60) return m + " min";
		return String.format(Locale.ROOT, "%d h %02d min", m / 60, m % 60);
	}

	/** "36/h" bzw. "1.2/h". */
	public static String rate(double perHour) {
		if (perHour <= 0) return "";
		return (perHour >= 10 ? String.valueOf(Math.round(perHour)) : String.format(Locale.ROOT, "%.1f", perHour)) + "/h";
	}
}
