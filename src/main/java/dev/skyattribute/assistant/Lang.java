package dev.skyattribute.assistant;

import java.util.Locale;
import java.util.Set;

/**
 * Sprache des Assistenten: Deutsch oder Englisch. Entschieden wird nach eindeutigen Wörtern des Satzes; im Zweifel bleibt
 * die bisherige Sprache des Gesprächs, ohne Gespräch Deutsch ("hi", "ok", ein Shard-Name). Von Deutsch zu Englisch erst bei
 * klarem Englisch (mindestens zwei englische Wörter mehr als deutsche). Einstellung "Assistant language": auto/de/en.
 * Shard-, Stat- und Insel-Namen bleiben englisch; sie zählen nicht. Ohne Minecraft.
 */
public enum Lang {
	EN, DE;

	public static final String AUTO = "auto", GERMAN = "de", ENGLISH = "en";
	/** Einstellung (von der Oberfläche gesetzt; Tests setzen sie selbst). */
	public static volatile String setting = AUTO;

	// nur eindeutige Wörter: nicht "was", "will", "die", "den", "find", "hi", "hey", "ok", "super", "cool" (gibt es in beiden)
	private static final Set<String> DE_WORDS = words("ich", "du", "dir", "dich", "mir", "mich", "mein", "meine", "meinen", "meiner", "meinem",
			"dein", "deine", "noch", "ist", "und", "nicht", "kann", "kannst", "habe", "hab", "hast", "bitte", "fehlt", "damit", "welche",
			"welcher", "welches", "zeig", "zeige", "gib", "machen", "mache", "brauche", "brauch", "für", "fürs", "mit", "bekomme", "finde",
			"alle", "nen", "einen", "eine", "einer", "der", "das", "dem", "von", "zum", "zur", "gibt", "soll", "sind", "wieviel", "wieviele",
			"wie", "wo", "auf", "maximiere", "maxen", "fusen", "erzähl", "erzähle", "viele", "jetzt", "möchte", "wann", "warum", "wieso",
			"hallo", "moin", "servus", "danke", "dankeschön", "passt", "guten", "gute", "morgen", "abend", "wer", "bist", "ja", "nein", "nee",
			"genau", "klar", "alles", "oder", "aber", "auch", "schon", "mal", "gerne", "gern", "toll", "schön", "geht", "gehts", "heute",
			"kein", "keine", "sehr", "viel", "im", "ein", "hilfe", "funktioniert", "witz", "wetter", "nächstes", "naechstes", "lange",
			"dauert", "zeit", "schnell", "besten", "beste", "kriege", "krieg", "wofür", "vielen", "kommt");
	private static final Set<String> EN_WORDS = words("i", "my", "me", "what", "whats", "how", "where", "the", "is", "and", "can", "want",
			"wanna", "need", "please", "pls", "show", "give", "do", "to", "of", "for", "with", "get", "all", "much", "many", "got", "like",
			"tell", "which", "it", "you", "are", "have", "now", "make", "stuff", "best", "go", "joke", "hello", "thanks", "thank", "who", "your",
			"this", "that", "there", "some", "any", "would", "could", "should", "help", "good", "morning", "evening", "yes", "sure", "great",
			"awesome", "weather", "next", "long", "time", "does", "work", "from", "about", "doing", "anything", "be", "a", "when", "why",
			"fast", "quick");

	private static Set<String> words(String... w) {
		return Set.copyOf(new java.util.HashSet<>(java.util.Arrays.asList(w)));
	}

	/** Zahl der deutschen und der englischen Wörter eines Satzes. */
	static int[] score(String text) {
		int de = 0, en = 0;
		for (String t : (text == null ? "" : text).toLowerCase(Locale.ROOT).split("[^\\p{L}]+")) {
			if (t.isEmpty()) continue;
			if (DE_WORDS.contains(t)) de++;
			if (EN_WORDS.contains(t)) en++;
		}
		return new int[] {de, en};
	}

	/**
	 * Sprache für diese Eingabe.
	 *
	 * @param set   Einstellung ("auto", "de", "en")
	 * @param prev  Sprache des Gesprächs bisher (null = neues Gespräch)
	 * @param text  die Eingabe
	 */
	public static Lang resolve(String set, Lang prev, String text) {
		if (GERMAN.equals(set)) return DE;
		if (ENGLISH.equals(set)) return EN;
		int[] s = score(text);
		int de = s[0], en = s[1];
		if (de > 0 && de >= en) return DE;
		if (en > de) {
			if (prev != DE) return EN;
			return en - de >= 2 ? EN : DE; // nach Deutsch nur bei klarem Englisch wechseln
		}
		return prev != null ? prev : DE;
	}

	/** Mit der aktuellen Einstellung. */
	public static Lang resolve(Lang prev, String text) {
		return resolve(setting, prev, text);
	}
}
