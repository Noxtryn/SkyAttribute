package dev.skyattribute.data;

import java.util.List;

/**
 * Ein Attribute Shard. Unveränderlich. {@link #index} ist die Position in {@link ShardData#all()}, Rezepte verweisen darauf.
 *
 * @param index            Position (0..n-1)
 * @param id               Shard-ID, Hauptschlüssel ("C1", "L29")
 * @param name             Anzeigename ("Grove")
 * @param bazaarId         Bazaar-ID ("SHARD_GROVE")
 * @param internalId       Item-ID ("ATTRIBUTE_SHARD_NATURE_ELEMENTAL;1")
 * @param attributeKey     Attribut-Schlüssel ("nature_elemental"), kann null sein
 * @param attributeName    Attribut-Name ("Nature Elemental")
 * @param families         Familien (NEU und SkyShards vereinigt)
 * @param skill            Skill laut SkyShards ("Hunting", "Combat", "Global", ...), kann null sein
 * @param texture          Kopf-Skin oder Item-Modell
 * @param wikiUrl          Wiki-Adresse oder null
 * @param fuseAmount       wie viele bei einer Fusion verbraucht werden
 * @param syphonable       false, wenn man den Shard nicht aus der Hunting Box syphonen kann (Chameleon; NEU
 *                         "unconsumable_attributes"). ANNAHME: bei der Fusion wird jeder Shard verbraucht, auch Chameleon.
 * @param fusionObtainable per Fusion erhältlich
 * @param chameleonCapable kann mit Chameleon verwendet werden
 * @param idResult         Index des ID-Ergebnisses oder -1
 * @param chameleonResults Indizes der Chameleon-Ergebnisse
 * @param input1           Eingabe-Regel 1 der Quelle ("Common&Forest"), "" = keine
 * @param input2           Eingabe-Regel 2 der Quelle ("Uncommon+"), "" = keine
 * @param effectText       Effekt als Klartext (Level 1–10 als Bereich)
 * @param effects          strukturierte Effekte
 * @param sources          Fundorte
 * @param rate             geschätzte Fangrate laut SkyShards (Einheit der Quelle unklar) oder null
 */
public record Shard(int index, String id, String name, String bazaarId, String internalId, String attributeKey,
		String attributeName, Rarity rarity, Category category, List<String> families, String skill, Texture texture,
		String wikiUrl, int fuseAmount, boolean syphonable, boolean fusionObtainable, boolean chameleonCapable, int idResult,
		int[] chameleonResults, String input1, String input2, String effectText, List<Effect> effects, List<Source> sources,
		Double rate) {

	/** Textur: Spielerkopf mit Skin (Base64 wie im Spiel) oder ein Item-Modell. */
	public record Texture(Kind kind, String value, String skullId, String model) {
		public enum Kind {
			SKULL, ITEM
		}
	}

	/** Nur per Fusion erhältlich (alle Fundorte sind Fusionen). */
	public boolean fusionOnly() {
		if (sources.isEmpty()) return fusionObtainable;
		for (Source s : sources) if (s.kind() != Source.Kind.FUSION) return false;
		return true;
	}

	/** Inseln, auf denen es den Shard gibt (ohne Doppelte, Reihenfolge der Fundorte). */
	public List<String> islands() {
		return sources.stream().filter(Source::hasIsland).map(Source::island).distinct().toList();
	}

	@Override
	public String toString() {
		return id + " " + name;
	}

	@Override
	public boolean equals(Object o) {
		return o instanceof Shard s && s.index == index && s.id.equals(id);
	}

	@Override
	public int hashCode() {
		return index;
	}
}
