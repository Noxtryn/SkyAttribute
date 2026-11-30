package dev.skyattribute.ui;

/**
 * Maße des Design-Systems in Entwurfs-Einheiten. Alle Bausteine benutzen nur diese Werte.
 * Eine Entwurfs-Einheit = eine ganze Zahl Bildschirmpixel (siehe {@link UiScale}), dadurch bleibt Text scharf.
 */
public final class Ui {
	private Ui() {}

	// Abstände
	public static final int S4 = 4, S8 = 8, S12 = 12, S16 = 16, S24 = 24;
	/** Abstand zwischen Karten. */
	public static final int GAP = S12;
	/** Innenabstand von Karten und Spalten. */
	public static final int PAD = S16;
	/** Rand um das Dashboard. */
	public static final int MARGIN = S24;

	// Höhen
	public static final int ROW_H = 24;
	public static final int CONTROL_H = 20;
	public static final int HEADER_H = 40;
	public static final int CARD_HEAD_H = 28;

	// Radien
	public static final int R_WINDOW = 12;
	public static final int R_CARD = 10;
	public static final int R_CONTROL = 6;
	public static final int R_SMALL = 4;

	// Spalten
	public static final int SIDEBAR_W = 44;
	public static final int SIDEBAR_W_EXPANDED = 150;
	public static final int ASSIST_W = 200;
	/** Mindestbreite des Hauptfensters, bevor Assistent bzw. Seitenleiste einklappen. */
	public static final int MAIN_MIN_W = 340;

	// Dashboard-Größe (wächst mit dem Fenster zwischen Minimum und Maximum)
	public static final int MIN_W = 640, MIN_H = 380;
	public static final int MAX_W = 960, MAX_H = 560;

	// Schalter
	public static final int SWITCH_W = 26, SWITCH_H = 14;
	public static final int ICON = 9;
	// Chat (Assistent-Spalte, Phase 16)
	/** Rundes Eingabefeld der KI. */
	public static final int CHAT_INPUT_H = 22;
	/** Kleines KI-Symbol links an einer Antwort. */
	public static final int AVATAR = 12;
	/** Radius und Innenabstand der Sprechblasen. */
	public static final int BUBBLE_R = 8, BUBBLE_PAD = 7;
	/** Kopf der Assistent-Spalte (Symbol, Name, Statuszeile). */
	public static final int CHAT_HEAD_H = 40;
	/** Knöpfe und Shard-Chips als Pillen in den Antworten. */
	public static final int PILL_H = 18;
}
