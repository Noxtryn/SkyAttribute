package dev.skyattribute.assistant;

import dev.skyattribute.assistant.llm.HttpLlmClient;
import dev.skyattribute.assistant.llm.LlmClient;
import dev.skyattribute.data.ShardData;
import dev.skyattribute.data.ShardDataLoader;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

/**
 * Nimmt echte Antworten eines laufenden Ollama auf und legt sie als Test-Daten ab (src/test/resources/llm/). Nur von Hand:
 * {@code gradlew recordFixtures}. Die Tests spielen die Dateien danach ohne Modell ab.
 */
public final class RecordFixtures {
	public static void main(String[] args) throws Exception {
		String url = "http://localhost:11434", model = args.length > 0 ? args[0] : "qwen3.5:4b";
		ShardData d = ShardDataLoader.loadBundled();
		MemoryWorld w = ModelBench.world(d);
		Path dir = Path.of("src", "test", "resources", "llm");
		Files.createDirectories(dir);
		HttpClient http = HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1).build();
		LlmClient.Request plan = new LlmClient.Request(ModelAssistant.understandMessages("ich will slayer machen", List.of(), w, Assistant.PageContext.NONE),
				ModelPlan.schema(), 320, System.nanoTime() + 120_000_000_000L);
		LlmClient.Request free = new LlmClient.Request(List.of(LlmClient.Msg.user("In one short sentence: what is a Newt shard good for in SkyBlock?")),
				null, 200, System.nanoTime() + 120_000_000_000L);
		HttpLlmClient off = new HttpLlmClient(new LlmClient.Config(url, model, LlmClient.Config.Protocol.OLLAMA, 60, false, false, 4096));
		HttpLlmClient think = new HttpLlmClient(new LlmClient.Config(url, model, LlmClient.Config.Protocol.OLLAMA, 60, false, true, 4096));
		HttpLlmClient openai = new HttpLlmClient(new LlmClient.Config(url, model, LlmClient.Config.Protocol.OPENAI, 60, false, false, 4096));
		record(http, url + "/api/chat", off.ollamaBody(plan), dir.resolve("ollama-plan.ndjson"));
		record(http, url + "/api/chat", think.ollamaBody(free), dir.resolve("ollama-think.ndjson"));
		record(http, url + "/v1/chat/completions", openai.openAiBody(plan), dir.resolve("openai-plan.sse"));
		System.out.println("recorded with " + model + " into " + dir);
	}

	private static void record(HttpClient http, String url, String body, Path out) throws Exception {
		HttpResponse<String> r = http.send(HttpRequest.newBuilder(URI.create(url)).header("Content-Type", "application/json")
				.POST(HttpRequest.BodyPublishers.ofString(body, StandardCharsets.UTF_8)).build(), HttpResponse.BodyHandlers.ofString());
		if (r.statusCode() != 200) throw new IllegalStateException(url + " -> HTTP " + r.statusCode() + ": " + r.body());
		// Leerzeilen der SSE-Antwort weg, Zeilenenden einheitlich
		StringBuilder sb = new StringBuilder();
		for (String line : r.body().split("\r?\n")) if (!line.isBlank()) sb.append(line).append('\n');
		Files.writeString(out, sb.toString(), StandardCharsets.UTF_8);
		System.out.println(out.getFileName() + ": " + sb.toString().split("\n").length + " lines");
	}
}
