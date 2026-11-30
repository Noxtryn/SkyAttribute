package dev.skyattribute.assistant;

import com.google.gson.JsonParser;
import dev.skyattribute.assistant.llm.CloudClient;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/** 30.11.2026: a question that is no SkyAttribute command goes to the free chat; its answer and sources become a reply. */
class FreeChatTest {
	@Test
	void bodyForTheChat() {
		CloudClient c = new CloudClient("https://cloud.test", "b".repeat(32), "1.0.0", null);
		var o = JsonParser.parseString(c.freeBody("wie bekomm ich hyperon", "Goals: none.")).getAsJsonObject();
		assertEquals("skyattribute", o.get("app").getAsString());
		assertEquals("wie bekomm ich hyperon", o.getAsJsonArray("messages").get(0).getAsJsonObject().get("text").getAsString());
	}

	@Test
	void replyWithParagraphsAndSources() throws Exception {
		CloudClient.FreeAnswer a = CloudClient.parseFree(200, "{\"text\":\"Aus F7.\\n\\nMit Wither Blades.\\nTODOS:\\n- F7 laufen\",\"sources\":[{\"title\":\"Wiki\",\"url\":\"https://wiki.hypixel.net/Hyperion\"}]}");
		Reply r = ModelAssistant.freeReply(a.text(), CloudClient.hosts(a.sources()), Lang.DE);
		String all = r.plainText();
		assertTrue(all.startsWith("Aus F7."), all);
		assertTrue(all.contains("Zu tun:"), all);
		assertTrue(all.contains("- F7 laufen"), all);
		assertTrue(all.contains("Quellen: wiki.hypixel.net"), all);
		assertTrue(r.understood());
	}
}
