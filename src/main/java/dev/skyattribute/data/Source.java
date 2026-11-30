package dev.skyattribute.data;

/**
 * Ein Fundort, aus einer "how to hunt"-Zeile gelesen (Stichwort-Tabelle in tools/build_data.py, Korrekturen in
 * tools/overrides.json, Ort/Tier -> Insel in tools/locations.json).
 *
 * @param kind           Art (Jagen, Falle, ...)
 * @param raw            Originalzeile
 * @param island         Insel (Name wie in der Tab-Liste) oder null, wenn offen
 * @param islandVerified Insel steht so in der Zeile bzw. ist geprüft; false = aus der Tabelle angenommen
 * @param location       Ort innerhalb der Insel (z. B. "Murkwater Depths") oder null
 * @param mob            Tier/Gegner oder null
 * @param npc            Händler (Shop) oder null
 * @param tool           Werkzeug (Lasso, Pocket Black Hole, Fishing Net, Critter Capsule) oder null
 * @param note           Zusatz ("Underwater", "Guaranteed Drop") oder null
 * @param activity       Aktivität für den Playstyle (Dungeon, Kuudra, Slayer, Diana, Rift, Fishing) oder NONE
 * @param condition      Bedingung ("only while Diana is mayor") oder null
 */
public record Source(Kind kind, String raw, String island, boolean islandVerified, String location, String mob, String npc,
		String tool, String note, Activity activity, String condition) {

	/** Aktivitäten, die man im Playstyle abwählen kann. */
	public enum Activity {
		NONE("Other"), DUNGEON("Dungeons"), KUUDRA("Kuudra"), SLAYER("Slayer"), DIANA("Diana"), RIFT("The Rift"), FISHING("Fishing");

		public final String label;

		Activity(String label) {
			this.label = label;
		}
	}

	public enum Kind {
		HUNT("Hunting"), TRAP("Trap"), FISHING("Fishing"), CHARM("Charm"), BOSS("Boss or Slayer"), SHOP("Shop"),
		TREE_GIFT("Tree Gift"), CRAFTING("Crafting"), DUNGEON("Dungeon"), FUSION("Fusion"), OTHER("Other");

		public final String label;

		Kind(String label) {
			this.label = label;
		}
	}

	public boolean hasIsland() {
		return island != null && !island.isEmpty();
	}
}
