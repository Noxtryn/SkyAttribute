package dev.skyattribute.assistant;

import java.util.List;

/**
 * Gespräch (Nachtrag Phase 11): Grüße, Dank, "ok", Hilfe, Smalltalk und gemischte Sprache, je mit erwarteter Art und
 * Antwort-Sprache. Benutzt von {@link ConversationTest} (Regeln) und {@link ModelBench} (mit Modell).
 */
final class ConversationCases {
	/** {@code kind}: GREETING, THANKS, ACK, HELP, SMALLTALK oder eine Absicht der Regeln (z. B. WHERE). */
	record Case(String text, String kind, Lang lang) {}

	static final List<Case> CASES = List.of(
			// Grüße
			new Case("hallo", "GREETING", Lang.DE),
			new Case("hi", "GREETING", Lang.DE),
			new Case("hey", "GREETING", Lang.DE),
			new Case("moin", "GREETING", Lang.DE),
			new Case("guten abend", "GREETING", Lang.DE),
			new Case("servus", "GREETING", Lang.DE),
			new Case("guten morgen!", "GREETING", Lang.DE),
			new Case("hallo zusammen", "GREETING", Lang.DE),
			new Case("hello", "GREETING", Lang.EN),
			new Case("good morning", "GREETING", Lang.EN),
			new Case("hey there", "GREETING", Lang.EN),
			new Case("good evening", "GREETING", Lang.EN),
			// Dank und "ok"
			new Case("danke", "THANKS", Lang.DE),
			new Case("vielen dank!", "THANKS", Lang.DE),
			new Case("dankeschön", "THANKS", Lang.DE),
			new Case("thanks", "THANKS", Lang.EN),
			new Case("thank you", "THANKS", Lang.EN),
			new Case("ok", "ACK", Lang.DE),
			new Case("passt", "ACK", Lang.DE),
			new Case("alles klar", "ACK", Lang.DE),
			new Case("got it", "ACK", Lang.EN),
			// Hilfe, wer bist du
			new Case("wer bist du?", "HELP", Lang.DE),
			new Case("was kannst du", "HELP", Lang.DE),
			new Case("hilfe", "HELP", Lang.DE),
			new Case("who are you", "HELP", Lang.EN),
			new Case("what can you do?", "HELP", Lang.EN),
			new Case("help", "HELP", Lang.EN),
			// Smalltalk und Fremdes
			new Case("erzähl mir nen witz", "SMALLTALK", Lang.DE),
			new Case("wie geht es dir?", "SMALLTALK", Lang.DE),
			new Case("wie ist das wetter bei dir", "SMALLTALK", Lang.DE),
			new Case("magst du pizza", "SMALLTALK", Lang.DE),
			new Case("tell me a joke", "SMALLTALK", Lang.EN),
			new Case("how are you?", "SMALLTALK", Lang.EN),
			new Case("what's the weather like", "SMALLTALK", Lang.EN),
			new Case("do you like minecraft", "SMALLTALK", Lang.EN),
			// gemischt: Gruß vorne, Englisch/Deutsch durcheinander
			new Case("hallo, wo finde ich newt?", "WHERE", Lang.DE),
			new Case("hey how many newt do i have", "STOCK_INFO", Lang.EN),
			new Case("hi, ich will slayer machen", "ACTIVITY_PLAN", Lang.DE),
			new Case("danke, und was kommt als nächstes?", "NEXT", Lang.DE),
			new Case("ich will max hunter fortune please", "GOAL_STAT", Lang.DE),
			new Case("moin, where can i find glacite walker", "WHERE", Lang.EN),
			new Case("ok max hunter fortune", "GOAL_STAT", Lang.DE));

	private ConversationCases() {}
}
