package dev.skyattribute.data;

/** Kategorie (in den Quellen "alignment"): Forest, Water, Combat. */
public enum Category {
	FOREST, WATER, COMBAT;

	public String label() {
		return name().charAt(0) + name().substring(1).toLowerCase();
	}
}
