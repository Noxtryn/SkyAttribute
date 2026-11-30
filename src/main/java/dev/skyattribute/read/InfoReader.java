package dev.skyattribute.read;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Liest Tab-Liste und Scoreboard: SkyBlock-Profil, Insel, SkyBlock-Level, Skill-Level, Slayer-Level, Hunter Fortune.
 * Annahmen zum Hypixel-Format (Tab-Widgets "Profile: …", "Area: …", "Skills: …", "Stats"), jeweils mehrere Muster.
 */
public final class InfoReader {
	public record Info(String profile, String island, int skyblockLevel, Map<String, Integer> skills, Map<String, Integer> slayer,
			int hunterFortune, Confidence confidence) {
		public boolean empty() {
			return profile == null && island == null && skyblockLevel < 0 && skills.isEmpty() && slayer.isEmpty() && hunterFortune < 0;
		}
	}

	private static final List<Pattern> PROFILE = List.of(
			Pattern.compile("(?i)^\\s*profile:\\s*([A-Za-z]+)"),
			Pattern.compile("(?i)^\\s*profile\\s*-\\s*([A-Za-z]+)"));
	private static final List<Pattern> ISLAND = List.of(
			Pattern.compile("(?i)^\\s*(?:area|island):\\s*(.+?)\\s*$"),
			Pattern.compile("(?i)^\\s*dungeon:\\s*(.+?)\\s*$"));
	/** Scoreboard: Ortszeile beginnt mit ⏣ (oder ф im Rift). */
	private static final Pattern LOCATION = Pattern.compile("^\\s*[⏣ф]\\s*(.+?)\\s*$");
	private static final List<Pattern> SB_LEVEL = List.of(
			Pattern.compile("(?i)\\b(?:sb|skyblock)\\s*level:?\\s*\\[?(\\d{1,3})\\]?"),
			Pattern.compile("(?i)^\\s*level:\\s*(\\d{1,3})\\s*$"));
	private static final Pattern SKILL = Pattern.compile(
			"(?i)\\b(hunting|combat|mining|farming|foraging|fishing|enchanting|alchemy|taming|carpentry|runecrafting|social)\\s+(\\d{1,2}|[IVXL]{1,6})\\b(?!\\s*(?:fortune|wisdom|speed))");
	private static final Pattern SLAYER = Pattern.compile(
			"(?i)\\b(revenant|zombie|tarantula|spider|sven|wolf|voidgloom|enderman|inferno|blaze|riftstalker|vampire)\\b[^:]*?(?:slayer)?\\s*:?\\s*(?:lvl|level)\\s*(\\d{1,2}|[IVX]{1,4})\\b");
	private static final Pattern HF = Pattern.compile("(?i)\\bhunt(?:er|ing) fortune:?\\s*\\+?([\\d,.]+)");

	private InfoReader() {}

	public static Info read(List<String> tab, List<String> scoreboard) {
		String profile = null, island = null;
		int sb = -1, hf = -1;
		Map<String, Integer> skills = new LinkedHashMap<>();
		Map<String, Integer> slayer = new LinkedHashMap<>();
		for (String raw : tab) {
			String l = ItemView.strip(raw);
			if (profile == null) for (Pattern p : PROFILE) {
				Matcher m = p.matcher(l);
				if (m.find()) {
					profile = m.group(1);
					break;
				}
			}
			if (island == null) for (Pattern p : ISLAND) {
				Matcher m = p.matcher(l);
				if (m.find()) {
					island = m.group(1);
					break;
				}
			}
			if (sb < 0) for (Pattern p : SB_LEVEL) {
				Matcher m = p.matcher(l);
				if (m.find()) {
					sb = Integer.parseInt(m.group(1));
					break;
				}
			}
			skillsAndSlayer(l, skills, slayer);
			Matcher h = HF.matcher(l);
			if (hf < 0 && h.find()) hf = (int) Math.round(Double.parseDouble(h.group(1).replace(",", "")));
		}
		for (String raw : scoreboard) {
			String l = ItemView.strip(raw);
			Matcher m = LOCATION.matcher(l);
			if (island == null && m.find()) island = m.group(1);
		}
		Confidence c = profile != null ? Confidence.MEDIUM : Confidence.LOW;
		return new Info(profile, island, sb, skills, slayer, hf, c);
	}

	static void skillsAndSlayer(String l, Map<String, Integer> skills, Map<String, Integer> slayer) {
		Matcher s = SKILL.matcher(l);
		while (s.find()) {
			int lv = Roman.parse(s.group(2));
			if (lv >= 0 && lv <= 60) skills.putIfAbsent(s.group(1).toLowerCase(Locale.ROOT), lv);
		}
		Matcher sl = SLAYER.matcher(l);
		while (sl.find()) {
			int lv = Roman.parse(sl.group(2));
			String key = MenuReader.SLAYER_NAMES.get(sl.group(1).toLowerCase(Locale.ROOT));
			if (lv >= 0 && key != null) slayer.putIfAbsent(key, lv);
		}
	}
}
