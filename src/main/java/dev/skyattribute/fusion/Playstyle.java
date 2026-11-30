package dev.skyattribute.fusion;

import dev.skyattribute.data.Shard;
import dev.skyattribute.data.Source;

import java.util.EnumSet;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

/**
 * Was ich spiele: Aktivitäten und Inseln, die ich nicht mache, fallen als Quelle weg; je Shard ausschließen oder eine
 * eigene Rate (Shards pro Stunde) setzen. Bazaar kommt nie vor. Veränderlich; {@link #key()} ändert sich mit jeder Änderung
 * (damit die Aufwand-Tabelle weiß, wann sie neu rechnen muss).
 */
public final class Playstyle {
	public final Set<Source.Activity> excludedActivities = EnumSet.noneOf(Source.Activity.class);
	public final Set<String> excludedIslands = new TreeSet<>();
	public final Set<String> excludedShards = new TreeSet<>();
	public final Map<String, Double> customRates = new HashMap<>();
	/** Gemessene Raten (Shards pro Stunde, aus dem HUD). Nicht in playstyle.json; je SkyBlock-Profil im GameStore gespeichert. */
	public final Map<String, Double> measuredRates = new HashMap<>();

	/** Darf ich diese Quelle nutzen? (Fusion zählt hier nicht als Quelle.) */
	public boolean allows(Source s) {
		if (s.kind() == Source.Kind.FUSION) return false;
		if (s.activity() != null && excludedActivities.contains(s.activity())) return false;
		if (s.island() != null && excludedIslands.contains(s.island())) return false;
		return true;
	}

	/** Kann ich den Shard direkt sammeln (ohne Fusion)? */
	public boolean directAllowed(Shard s) {
		if (excludedShards.contains(s.id())) return false;
		for (Source src : s.sources()) if (allows(src)) return true;
		return false;
	}

	/** Schlüssel für den Cache der Aufwand-Tabelle. */
	public String key() {
		return excludedActivities + "|" + excludedIslands + "|" + excludedShards + "|" + new java.util.TreeMap<>(customRates) + "|"
				+ new java.util.TreeMap<>(measuredRates);
	}

	public Playstyle copy() {
		Playstyle p = new Playstyle();
		p.excludedActivities.addAll(excludedActivities);
		p.excludedIslands.addAll(excludedIslands);
		p.excludedShards.addAll(excludedShards);
		p.customRates.putAll(customRates);
		p.measuredRates.putAll(measuredRates);
		return p;
	}
}
