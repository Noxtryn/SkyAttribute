package dev.skyattribute.assistant;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Anzeigename eines Modells aus seiner Kennung, für den Kopf des Assistenten: "openai/gpt-oss-20b" → "GPT-OSS 20B",
 * "qwen3.5:4b" → "Qwen 3.5 4B", "ministral-8b-2512" → "Ministral 8B". Nur bekannte Familien werden umgeschrieben; eine
 * unbekannte Kennung bleibt, wie sie ist (lieber genau als hübsch). Ohne Minecraft.
 */
public final class ModelNames {
	private ModelNames() {}

	/** Familien, längste zuerst (sonst fängt "mistral" auch "mistral-small"). Kennung klein, Anzeige wie der Hersteller schreibt. */
	private static final String[][] FAMILIES = {
			{"mistral-small", "Mistral Small"}, {"mistral-medium", "Mistral Medium"}, {"mistral-large", "Mistral Large"},
			{"mistral-nemo", "Mistral Nemo"}, {"ministral", "Ministral"}, {"mistral", "Mistral"}, {"gpt-oss", "GPT-OSS"},
			{"qwen", "Qwen"}, {"llama", "Llama"}, {"gemma", "Gemma"}, {"phi", "Phi"}, {"deepseek-r1", "DeepSeek R1"},
			{"granite", "Granite"}, {"kimi-k2", "Kimi K2"}};

	/**
	 * Rest hinter der Familie: optional eine Version direkt oder nach einem Trenner ("3.5", "-3.1"), optional die Größe nach einem
	 * Trenner ("-20b", ":4b", "-0.6b"), danach nur noch Anhänge ohne Bedeutung für die Anzeige (Datum "-2512", "latest", "instruct" …).
	 */
	private static final Pattern REST = Pattern.compile("[-_ ]?(\\d{1,2}(?:\\.\\d+)*)?(?:[-:_ ]+(\\d+(?:\\.\\d+)?)b)?"
			+ "((?:[-:_ ](?:\\d{4}|latest|instruct|instant|it|chat|preview))*)");

	private static final Pattern CLAUDE = Pattern.compile("claude-(opus|sonnet|haiku|fable|mythos)-([0-9]{1,2})(?:-([0-9]{1,2}))?");

	/** Anzeigename; leer bei leerer Kennung, die Kennung selbst, wenn sie keiner bekannten Familie folgt. */
	public static String display(String id) {
		if (id == null || id.isBlank()) return "";
		String raw = id.trim();
		String s = raw.toLowerCase(Locale.ROOT);
		int slash = s.lastIndexOf('/');
		if (slash >= 0) s = s.substring(slash + 1);
		// Claude (seit rc.6, der Dienst fragt Claude): "claude-sonnet-5-5" -> "Claude Sonnet 5.5", "claude-haiku-4-5" -> "Claude Haiku 4.5"
		Matcher c = CLAUDE.matcher(s);
		if (c.matches()) {
			String fam = c.group(1);
			return "Claude " + Character.toUpperCase(fam.charAt(0)) + fam.substring(1) + " " + c.group(2) + (c.group(3) != null ? "." + c.group(3) : "");
		}
		for (String[] f : FAMILIES) {
			if (!s.startsWith(f[0])) continue;
			Matcher m = REST.matcher(s.substring(f[0].length()));
			if (!m.matches()) return raw;
			StringBuilder out = new StringBuilder(f[1]);
			if (m.group(1) != null) out.append(' ').append(m.group(1));
			if (m.group(2) != null) out.append(' ').append(m.group(2)).append('B');
			return out.toString();
		}
		return raw;
	}
}
