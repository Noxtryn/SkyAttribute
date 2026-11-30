package dev.skyattribute.ui;

import dev.skyattribute.config.Settings;

/**
 * Die aktuell gültigen Farbrollen: Theme plus Akzent. Wird bei jeder Einstellungsänderung neu berechnet
 * (nicht pro Frame). Bausteine lesen nur von hier.
 */
public final class Palette {
	private Palette() {}

	/** Die acht Akzent-Farbfelder (RGB). Türkis ist Standard. */
	public static final int[] ACCENTS = {0x40C8E0, 0x0A84FF, 0x5E5CE6, 0xBF5AF2, 0xFF375F, 0xFF9F0A, 0xFFD60A, 0x30D158};
	public static final String[] ACCENT_NAMES = {"Turquoise", "Blue", "Indigo", "Purple", "Pink", "Orange", "Yellow", "Green"};

	private static Theme theme = Theme.GLASS;
	private static int accent = 0xFF000000 | Settings.DEFAULT_ACCENT;
	private static int accentHover, accentSoft, accentText, onAccent, focusRing;

	static {
		derive();
	}

	public static void rebuild() {
		Settings s = Settings.get();
		theme = Theme.byId(s.theme);
		accent = 0xFF000000 | (s.accent & 0xFFFFFF);
		// with SkyGlass: its glass and its accent (redesign R2); the own settings are hidden then
		if (SkyGlassLook.present()) {
			theme = SkyGlassLook.glass(Theme.GLASS);
			int a = SkyGlassLook.accent();
			if (a >= 0) accent = 0xFF000000 | a;
		}
		derive();
	}

	private static void derive() {
		accentHover = Argb.shade(accent, theme.dark() ? 0.12f : -0.10f);
		accentSoft = Argb.of(theme.dark() ? 0x33 : 0x26, accent);
		// Akzent als Textfarbe: auf hellem Theme etwas dunkler, damit lesbar
		accentText = theme.dark() ? Argb.shade(accent, 0.15f) : Argb.shade(accent, -0.35f);
		onAccent = Argb.luminance(accent) > 0.6f ? 0xFF101216 : 0xFFFFFFFF;
		focusRing = Argb.of(0xA0, accent);
	}

	public static Theme theme() {
		return theme;
	}

	public static int accent() {
		return accent;
	}

	public static int accentHover() {
		return accentHover;
	}

	/** Akzent als zarte Fläche (Auswahl, getönte Knöpfe). */
	public static int accentSoft() {
		return accentSoft;
	}

	/** Akzent als Text auf Flächen. */
	public static int accentText() {
		return accentText;
	}

	/** Text auf Akzent-Fläche. */
	public static int onAccent() {
		return onAccent;
	}

	public static int focusRing() {
		return focusRing;
	}

	// Kurzformen für häufige Rollen
	public static int window() { return theme.window(); }
	public static int side() { return theme.side(); }
	public static int surface() { return theme.surface(); }
	public static int raised() { return theme.raised(); }
	public static int control() { return theme.control(); }
	public static int hover() { return theme.hover(); }
	public static int pressed() { return theme.pressed(); }
	public static int line() { return theme.line(); }
	public static int text1() { return theme.text1(); }
	public static int text2() { return theme.text2(); }
	public static int text3() { return theme.text3(); }
	public static int knob() { return theme.knob(); }

	/** Statusfarben. */
	public enum Status {
		NEUTRAL, INFO, SUCCESS, WARNING, DANGER, ACCENT;

		public int color() {
			return switch (this) {
				case NEUTRAL -> theme.text2();
				case INFO -> theme.info();
				case SUCCESS -> theme.success();
				case WARNING -> theme.warning();
				case DANGER -> theme.danger();
				case ACCENT -> accent;
			};
		}
	}

	/** Seltenheit der Shards (Farbe kommt aus dem Theme). */
	public enum Rarity {
		COMMON("Common"), UNCOMMON("Uncommon"), RARE("Rare"), EPIC("Epic"), LEGENDARY("Legendary");

		public final String label;

		Rarity(String label) {
			this.label = label;
		}

		public int color() {
			return switch (this) {
				case COMMON -> theme.common();
				case UNCOMMON -> theme.uncommon();
				case RARE -> theme.rare();
				case EPIC -> theme.epic();
				case LEGENDARY -> theme.legendary();
			};
		}
	}

	/** Shard-Kategorien. */
	public enum Category {
		FOREST("Forest"), WATER("Water"), COMBAT("Combat");

		public final String label;

		Category(String label) {
			this.label = label;
		}

		public int color() {
			return switch (this) {
				case FOREST -> theme.forest();
				case WATER -> theme.water();
				case COMBAT -> theme.combat();
			};
		}
	}
}
