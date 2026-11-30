package dev.skyattribute.assistant;

import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Schreibt Anleitung (Schritt 1) und JSON-Schema der Mod in den Cloud-Dienst ({@code gradlew cloudPrompt} →
 * ../SkyGlass-Cloud/src/prompt.json, seit 30.11.2026 eigener Ordner), damit Mod und Dienst dasselbe Format sprechen. Nach Änderungen an Werkzeugen oder Prompt neu
 * erzeugen und den Dienst neu ausrollen.
 */
public final class CloudPrompt {
	private CloudPrompt() {}

	public static void main(String[] args) throws Exception {
		String sys = ModelAssistant.systemPrompt();
		JsonObject o = new JsonObject();
		o.addProperty("version", 1);
		o.addProperty("system", sys);
		o.add("schema", JsonParser.parseString(ModelPlan.schema()));
		// -PpromptOut=<datei>: woanders hin schreiben (zum Messen, ohne den Dienst zu ändern)
		String other = System.getProperty("skyattribute.promptOut", "").trim();
		Path out = other.isEmpty() ? Path.of("..", "SkyGlass-Cloud", "src", "prompt.json") : Path.of(other);
		Files.createDirectories(out.getParent());
		Files.writeString(out, new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create().toJson(o) + System.lineSeparator(),
				StandardCharsets.UTF_8);
		System.out.println("wrote " + out + ": system prompt " + sys.length() + " characters (about " + sys.length() / 4 + " tokens), schema "
				+ ModelPlan.schema().length() + " characters");
	}
}
