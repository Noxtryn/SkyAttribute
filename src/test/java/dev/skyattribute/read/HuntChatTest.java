package dev.skyattribute.read;

import dev.skyattribute.data.ShardData;
import dev.skyattribute.data.ShardDataLoader;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Phase 14: die Fangzeilen, die "Shards pro Stunde" zählt. Die Texte stammen aus dem SkyHanni-REPO (MIT, SkyGlass liest dieselben) und
 * sind hier nicht selbst gesehen; die Zeile "You sent … to your Hunting Box." und die Fallen-Zeile stehen im learn-Ordner (echt).
 */
class HuntChatTest {
	private static ShardData d;

	@BeforeAll
	static void load() throws Exception {
		d = ShardDataLoader.loadBundled();
	}

	private static void caught(String line, String shard, int amount) {
		ChatReader.Event e = ChatReader.parse(d, line);
		assertEquals(ChatReader.Kind.CAUGHT, e.kind(), line);
		assertEquals(shard, e.shard().name(), line);
		assertEquals(amount, e.amount(), line);
	}

	@Test
	void captureLines() {
		caught("CAPTURE! You caught a Birries and gained a Birries Shard!", "Birries", 1);
		caught("CAPTURE! You found a Birries and as a reward he gave you 2x Birries Shard!", "Birries", 2);
		caught("§a§lCAPTURE! §fYou caught a Birries and gained a Birries Shard!", "Birries", 1); // mit Farbcodes
	}

	@Test
	void charmAndLootShare() {
		caught("CHARM! You charmed the Birries and received 3 Birries Shards!", "Birries", 3);
		caught("LOOT SHARE! You received a Birries Shard for assisting Someone!", "Birries", 1);
		caught("LOOT SHARE! You received 2x Birries Shards from Someone!", "Birries", 2);
	}

	@Test
	void caughtLines() {
		caught("You caught x2 Birries Shards!", "Birries", 2);
		caught("You caught a Birries Shard!", "Birries", 1);
		caught("CATCH! You caught a Piranha Shard x2!", "Piranha", 2);
		caught("CATCH! You caught a Piranha Shard!", "Piranha", 1);
	}

	@Test
	void hunterBoxLinesAreUnderstood() {
		// echt gesehen (29.11.2026 03:14), seit Phase 15 verstanden (HIGH): n Shards sind jetzt in der Box; ob Fang oder Umzug, entscheidet
		// das Inventar (hunt.BoxSends), nicht der Leser
		ChatReader.Event sent = ChatReader.parse(d, "§7You sent a §aSalmon Shard §7to your §aHunting Box§7.");
		assertEquals(ChatReader.Kind.SENT, sent.kind());
		assertEquals("Salmon", sent.shard().name());
		assertEquals(1, sent.amount());
		assertEquals(Confidence.HIGH, sent.confidence());
		assertFalse(sent.unclear());
		ChatReader.Event many = ChatReader.parse(d, "§7You sent §a2 §9Piranha Shards §7to your §aHunting Box§7.");
		assertEquals(ChatReader.Kind.SENT, many.kind());
		assertEquals("Piranha", many.shard().name());
		assertEquals(2, many.amount());
		// echt gesehen: die Platzier-Zeile ist bekannt und ändert nichts
		ChatReader.Event trap = ChatReader.parse(d, "You placed a Trap near a Shard location! (1/5 Hunting Traps placed)");
		assertEquals(ChatReader.Kind.NONE, trap.kind());
		assertFalse(trap.unclear());
	}

	@Test
	void otherPlayersNeverCount() {
		assertEquals(ChatReader.Kind.NONE, ChatReader.parse(d, "[123] Someone: CAPTURE! You caught a Birries and gained a Birries Shard!").kind());
		assertEquals(ChatReader.Kind.NONE, ChatReader.parse(d, "Party > [MVP+] Someone: You caught x2 Birries Shards!").kind());
	}
}
