package dev.skyattribute.read;

import java.util.List;
import java.util.Map;

/**
 * Ein Item so, wie die Leser es sehen (ohne Minecraft): Name und Lore als reiner Text (ohne §-Codes), Stapelgröße,
 * Attribut-Schlüssel mit Level aus den Item-Daten und die SkyBlock-ID aus den Item-Daten (falls vorhanden).
 */
public record ItemView(String name, List<String> lore, int count, Map<String, Integer> attributes, String itemId) {
	public ItemView {
		name = name == null ? "" : strip(name);
		lore = lore == null ? List.of() : lore.stream().map(ItemView::strip).toList();
		attributes = attributes == null ? Map.of() : Map.copyOf(attributes);
		itemId = itemId == null ? "" : itemId;
	}

	public static ItemView of(String name, int count, String... lore) {
		return new ItemView(name, List.of(lore), count, Map.of(), "");
	}

	/** §-Codes entfernen, Leerzeichen glätten. */
	public static String strip(String s) {
		return s.replaceAll("§.", "").replace(' ', ' ').replaceAll("\\s+", " ").trim();
	}

	public boolean empty() {
		return name.isEmpty() && lore.isEmpty();
	}

	/** Alles als ein Text (für Lern-Dateien und Suche). */
	public String text() {
		StringBuilder sb = new StringBuilder(name);
		for (String l : lore) sb.append('\n').append(l);
		return sb.toString();
	}
}
