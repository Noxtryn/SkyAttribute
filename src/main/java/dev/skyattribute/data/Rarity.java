package dev.skyattribute.data;

/** Seltenheit eines Shards mit Level-Tabelle und Syphon-Level. Ohne Minecraft-Abhängigkeit. */
public enum Rarity {
	COMMON('C', 0), UNCOMMON('U', 5), RARE('R', 10), EPIC('E', 15), LEGENDARY('L', 20);

	/** Buchstabe der Shard-ID (C1, U8, R6, E63, L29). */
	public final char letter;
	/** Nötiges Hunting-Level, um diese Seltenheit aus der Hunting Box zu syphonen (Vorgabe des Planers). */
	public final int syphonLevel;

	Rarity(char letter, int syphonLevel) {
		this.letter = letter;
		this.syphonLevel = syphonLevel;
	}

	public String label() {
		return name().charAt(0) + name().substring(1).toLowerCase();
	}
}
