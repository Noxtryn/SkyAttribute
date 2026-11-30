package dev.skyattribute.gui;

/** Navigation im Dashboard mit Verlauf (Zurück: Knopf, Maus-Zurück-Taste, Alt+Links). */
public interface Nav {
	/** Öffnet eine Seite; {@code arg} z. B. die Shard-ID für die Shard-Seite. Die aktuelle Seite kommt in den Verlauf. */
	void open(DashboardPage page, String arg);

	/** Eine Seite zurück. False, wenn der Verlauf leer ist. */
	boolean back();

	default void openShard(String id) {
		open(DashboardPage.SHARD, id);
	}
}
