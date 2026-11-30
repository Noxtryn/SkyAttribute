package dev.skyattribute.assistant;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Anzeigenamen der Modelle im Kopf des Assistenten (Phase 16). */
class ModelNamesTest {
	@Test
	void theThreeNamesFromThePrompt() {
		assertEquals("GPT-OSS 20B", ModelNames.display("openai/gpt-oss-20b"));
		assertEquals("Qwen 3.5 4B", ModelNames.display("qwen3.5:4b"));
		assertEquals("Ministral 8B", ModelNames.display("ministral-8b-2512"));
	}

	@Test
	void otherKnownFamilies() {
		assertEquals("GPT-OSS 20B", ModelNames.display("gpt-oss:20b"));
		assertEquals("GPT-OSS 120B", ModelNames.display("openai/gpt-oss-120b"));
		assertEquals("Qwen 3 0.6B", ModelNames.display("qwen3:0.6b"));
		assertEquals("Llama 3.1 8B", ModelNames.display("llama-3.1-8b-instant"));
		assertEquals("Llama 3.2 3B", ModelNames.display("llama3.2:3b"));
		assertEquals("Gemma 3 4B", ModelNames.display("gemma3:4b"));
		assertEquals("Mistral Small", ModelNames.display("mistral-small-2506"), "a date is no version");
		assertEquals("Mistral Small", ModelNames.display("mistral-small-latest"));
		assertEquals("DeepSeek R1 8B", ModelNames.display("deepseek-r1:8b"));
		assertEquals("Qwen 3.5 4B", ModelNames.display("  Qwen3.5:4B "));
		assertEquals("Qwen", ModelNames.display("qwen"));
	}

	@Test
	void claudeSinceRc6() {
		assertEquals("Claude Sonnet 5.5", ModelNames.display("claude-sonnet-5-5"));
		assertEquals("Claude Haiku 4.5", ModelNames.display("claude-haiku-4-5"));
		assertEquals("Claude Opus 5", ModelNames.display("claude-opus-5"));
	}

	@Test
	void unknownIdsStayAsTheyAre() {
		assertEquals("my-model", ModelNames.display("my-model"));
		assertEquals("phi4-mini", ModelNames.display("phi4-mini"), "an unknown suffix: rather exact than pretty");
		assertEquals("qwen2.5:7b-q4_K_M", ModelNames.display("qwen2.5:7b-q4_K_M"));
		assertEquals("", ModelNames.display(""));
		assertEquals("", ModelNames.display(null));
	}
}
