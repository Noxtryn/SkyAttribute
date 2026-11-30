package dev.skyattribute.read;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Welche Menüs Lager sind, deren Shard-Items zum Bestand zählen (Phase 11): Ender Chest (je Seite), Rucksäcke (je Slot),
 * Personal Vault, Truhen (je Position, die liefert der Aufrufer). Läden und alle anderen Menüs zählen nicht: nur diese
 * Titel (Liste statt Ausschluss). Rucksäcke: "<Name> Backpack (Slot #n)" (bestätigt vom Planer; das Wort Backpack muss im Titel stehen, "Forge Process (Slot #1)" zählt nicht). Ohne Minecraft.
 */
public final class StorageKey {
	/** {@code id} = Schlüssel des Lagers, {@code label} = Anzeige ("Ender Chest page 2"), {@code needsPos} = Truhe (Position nötig). */
	public record Key(String id, String label, boolean needsPos) {}

	private static final Pattern ENDER = Pattern.compile("(?i)^ender chest(?:\\s*\\(\\s*(\\d{1,2})\\s*/\\s*(\\d{1,2})\\s*\\))?$");
	private static final Pattern BACKPACK = Pattern.compile("(?i)^(?:[a-z]+\\s+)?backpack\\b.*?(\\d{1,2})\\D*$");
	private static final Pattern VAULT = Pattern.compile("(?i)^personal vault$");
	private static final Pattern CHEST = Pattern.compile("(?i)^(?:large |trapped |large trapped )?chest$|^barrel$");

	private StorageKey() {}

	/** Lager zu diesem Titel oder null. */
	public static Key of(String title) {
		String t = ItemView.strip(title == null ? "" : title);
		Matcher m = ENDER.matcher(t);
		if (m.matches()) {
			String page = m.group(1) == null ? "1" : m.group(1);
			return new Key("ender:" + page, m.group(1) == null ? "Ender Chest" : "Ender Chest page " + page, false);
		}
		m = BACKPACK.matcher(t);
		if (m.matches()) return new Key("backpack:" + m.group(1), "Backpack slot " + m.group(1), false);
		if (VAULT.matcher(t).matches()) return new Key("vault", "Personal Vault", false);
		if (CHEST.matcher(t).matches()) return new Key("chest", "Chest", true);
		return null;
	}

	/** Truhe an einer Position (Schlüssel und Anzeige). */
	public static Key chest(int x, int y, int z) {
		return new Key("chest:" + x + "," + y + "," + z, "Chest at " + x + ", " + y + ", " + z, false);
	}
}
