package dev.skyattribute.chat;

import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** The shared chat format: round trip, title from the first question, caps, safe ids, the folder (newest first, foreign files skipped). */
class ChatLogTest {
	@TempDir
	Path dir;

	@Test
	void roundTrip() {
		ChatLog c = ChatLog.start("skyattribute", 1_764_513_012_000L);
		c.user("  what can I\n forge now? ", 1_764_513_013_000L);
		c.assistant("Mithril Drill is ready.", 1_764_513_014_000L, "cloud", List.of("SHARD_X"));
		ChatLog back = ChatLog.fromJson(JsonParser.parseString(c.toJson().toString()).getAsJsonObject());
		assertNotNull(back);
		assertEquals(c.id(), back.id());
		assertEquals("skyattribute", back.mod());
		assertEquals("what can I forge now?", back.title());
		assertEquals(2, back.messages().size());
		assertTrue(back.messages().get(0).user());
		assertNull(back.messages().get(0).via());
		assertEquals("cloud", back.messages().get(1).via());
		assertEquals(List.of("SHARD_X"), back.messages().get(1).items());
		assertEquals(1_764_513_014_000L, back.updated());
		assertTrue(c.id().startsWith("20251130-"), c.id());
	}

	@Test
	void capsAndIds() {
		ChatLog c = ChatLog.start("skyattribute", 0);
		c.user("x".repeat(200), 1);
		assertTrue(c.title().length() <= ChatLog.MAX_TITLE);
		for (int i = 0; i < ChatLog.MAX_MESSAGES + 5; i++) c.assistant("a" + i, 2 + i, "rules", null);
		assertEquals(ChatLog.MAX_MESSAGES, c.messages().size());
		assertEquals("a5", c.messages().get(0).text());
		assertFalse(ChatLog.validId("../secret"));
		assertFalse(ChatLog.validId("a.json"));
		assertFalse(ChatLog.validId(""));
		assertThrows(IllegalArgumentException.class, () -> new ChatLog("..", "x", 0));
		assertNull(ChatLog.fromJson(JsonParser.parseString("{\"format\":\"other\",\"version\":1,\"id\":\"a\"}").getAsJsonObject()));
		assertNull(ChatLog.fromJson(JsonParser.parseString("{\"format\":\"skyglass-chat\",\"version\":1,\"id\":\"../x\"}").getAsJsonObject()));
	}

	@Test
	void unknownFieldsAreIgnored() {
		ChatLog c = ChatLog.fromJson(JsonParser.parseString("""
				{"format":"skyglass-chat","version":2,"id":"abc","mod":"skyglass","created":5,"updated":9,"pinned":true,
				 "messages":[{"role":"assistant","text":"hi","at":9,"images":["a.png"]},{"role":"weird","text":"q","at":6},3]}""").getAsJsonObject());
		assertNotNull(c);
		assertEquals(2, c.messages().size());
		assertEquals("user", c.messages().get(1).role());
		assertEquals(9, c.updated());
	}

	@Test
	void store() throws Exception {
		ChatStore s = new ChatStore(dir.resolve("chats"));
		assertNull(s.latest());
		ChatLog a = new ChatLog("a", "skyforge", 10);
		a.user("first", 20);
		ChatLog b = new ChatLog("b", "skyforge", 11);
		b.user("second", 30);
		s.save(a);
		s.save(b);
		Files.writeString(s.dir().resolve("notes.json"), "{\"hello\":1}", StandardCharsets.UTF_8);
		Files.writeString(s.dir().resolve("broken.json"), "{", StandardCharsets.UTF_8);
		assertEquals(List.of("b", "a"), s.list().stream().map(ChatLog::id).toList());
		a.assistant("answer", 40, "rules", null);
		s.save(a);
		assertEquals("a", s.latest().id());
		assertEquals(2, s.load("a").messages().size());
		assertNull(s.load("../a"));
		assertTrue(Files.exists(s.dir().resolve("notes.json")));
		assertFalse(Files.exists(s.dir().resolve("a.json.tmp")));
	}
}
