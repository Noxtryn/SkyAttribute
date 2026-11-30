package dev.skyattribute.ui;

import dev.skyattribute.config.Settings;

/**
 * Ein Theme tauscht nur die Farbrollen. Bausteine nennen nie eine feste Farbe, nur Rollen aus {@link Palette}.
 *
 * @param window      Grundfläche des Dashboards
 * @param side        Seitenleiste und Assistent-Spalte
 * @param surface     Karte
 * @param raised      erhöhte Fläche (Menü, Dialog, Tooltip)
 * @param control     Hintergrund von Bedienelementen
 * @param hover       Überlagerung bei Hover
 * @param pressed     Überlagerung beim Drücken
 * @param line        Trennlinie / Haarlinie
 * @param text1       Text (Titel, Inhalt)
 * @param text2       Nebentext
 * @param text3       Platzhalter, Fußnoten, aus
 * @param shadow      Schattenfarbe (Alpha = Stärke der innersten Lage; 0 = kein Schatten)
 * @param scrim       Abdunklung hinter Dialogen
 * @param backdrop    Abdunklung hinter dem Dashboard
 * @param knob        Knopf von Schalter und Slider
 */
public record Theme(
		String id, String label, boolean dark,
		int window, int side, int surface, int raised, int control, int hover, int pressed, int line,
		int text1, int text2, int text3,
		int shadow, int scrim, int backdrop, int knob,
		int success, int warning, int danger, int info,
		int common, int uncommon, int rare, int epic, int legendary,
		int forest, int water, int combat) {

	/** Standard: dunkles, leicht bläuliches Glas, halbtransparente Karten, weiche Schatten. */
	public static final Theme GLASS = new Theme(Settings.THEME_GLASS, "Glass", true,
			0xE01A1F27, 0x60121620, 0x14FFFFFF, 0xF2262C36, 0x1AFFFFFF, 0x0FFFFFFF, 0x1AFFFFFF, 0x17FFFFFF,
			0xFFFFFFFF, 0xFFA3A9B4, 0xFF6A707B,
			0x30000000, 0x8C000000, 0x66000000, 0xFFFFFFFF,
			0xFF30D158, 0xFFFF9F0A, 0xFFFF453A, 0xFF0A84FF,
			0xFFE6E6E6, 0xFF55E36B, 0xFF5B8CFF, 0xFFC56BFF, 0xFFFFB13B,
			0xFF4CC26A, 0xFF3BA7F0, 0xFFF0524F);

	/** Fast schwarz, dichte Flächen, Haarlinien statt Schatten, sehr ruhig. */
	public static final Theme MIDNIGHT = new Theme(Settings.THEME_MIDNIGHT, "Midnight", true,
			0xFA0A0B0E, 0xFF0D0F13, 0xFF121419, 0xFF191C22, 0xFF1B1E25, 0x0CFFFFFF, 0x16FFFFFF, 0x1CFFFFFF,
			0xFFEDEEF0, 0xFF8C9099, 0xFF565A63,
			0x00000000, 0xA0000000, 0x99000000, 0xFFE8E9EC,
			0xFF2FBF55, 0xFFF0950C, 0xFFF0473D, 0xFF2E86F0,
			0xFFD9D9D9, 0xFF4CCB60, 0xFF5482F0, 0xFFB863F0, 0xFFF0A534,
			0xFF45B160, 0xFF3698DC, 0xFFDC4B48);

	/** Hell: weiße Karten, dunkle Schrift, leichte Schatten. */
	public static final Theme DAYLIGHT = new Theme(Settings.THEME_DAYLIGHT, "Daylight", false,
			// control vorher 0xFFE9EDF2: kaum vom Fenster (EEF1F5) und der Seitenspalte (E6EAF0) zu unterscheiden (Selbsttest Lauf 3)
			0xF5EEF1F5, 0xFFE6EAF0, 0xFFFFFFFF, 0xFFFFFFFF, 0xFFD8DDE5, 0x0A000000, 0x14000000, 0x1F000000,
			0xFF1B1F26, 0xFF5A616E, 0xFF939AA6,
			0x1C000000, 0x66000000, 0x4D000000, 0xFFFFFFFF,
			0xFF1E9E45, 0xFFD27A00, 0xFFD9332B, 0xFF0A6FD8,
			0xFF6E7380, 0xFF1F9C3A, 0xFF2F5FD9, 0xFF8A3FC4, 0xFFC27800,
			0xFF2E8F4A, 0xFF1F7DC2, 0xFFC93A37);

	/** The same theme with another window and side column (SkyGlass's glass density and tint, {@link SkyGlassLook}). */
	public Theme withGlass(int window, int side) {
		return new Theme(id, label, dark, window, side, surface, raised, control, hover, pressed, line, text1, text2, text3, shadow, scrim,
				backdrop, knob, success, warning, danger, info, common, uncommon, rare, epic, legendary, forest, water, combat);
	}

	public static final Theme[] ALL = {GLASS, MIDNIGHT, DAYLIGHT};

	public static Theme byId(String id) {
		for (Theme t : ALL) if (t.id.equals(id)) return t;
		return GLASS;
	}
}
