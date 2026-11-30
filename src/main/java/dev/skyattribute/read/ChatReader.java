package dev.skyattribute.read;

import dev.skyattribute.data.Shard;
import dev.skyattribute.data.ShardData;

import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Liest Chat-Zeilen über Shards: gefangen, fusioniert, gesyphont. Der Hypixel-Wortlaut ist NICHT bekannt (keine Dumps):
 * alle Muster sind Annahmen, deshalb höchstens MEDIUM. Zeilen mit "shard", "syphon" oder "fusion", die kein Muster trifft,
 * meldet {@link Event#unclear} (zum Lernen).
 */
public final class ChatReader {
	/** SENT: "You sent 2 Piranha Shards to your Hunting Box." (echt, 29.11.2026); ob Fang oder Umzug, entscheidet {@code hunt.BoxSends}. */
	public enum Kind {CAUGHT, FUSED, SYPHONED, SENT, NONE}

	public record Event(Kind kind, Shard shard, int amount, int level, Confidence confidence, boolean unclear, String pattern) {
		static Event none(boolean unclear) {
			return new Event(Kind.NONE, null, 0, 0, Confidence.LOW, unclear, "");
		}
	}

	private record Rule(String name, Kind kind, Pattern p, int amountGroup, int nameGroup, int levelGroup) {}

	/** Annahmen (mehrere Kandidaten je Art). Gruppen: Menge, Name, Level (0 = keine). */
	private static final List<Rule> RULES = List.of(
			// echt gesehen (learn-Ordner 29.11.2026 03:14): "You sent a Salmon Shard to your Hunting Box." / "You sent 2 Piranha Shards to …"
			new Rule("sent to box", Kind.SENT, Pattern.compile("(?i)^you\\s+sent\\s+(?:an?\\s+|(\\d[\\d,]*)\\s+)(.+?)\\s+shards?\\s+to\\s+your\\s+hunting\\s+box\\b"), 1, 2, 0),
			// Fusion zuerst ("fused ... into"), weil die Zeile auch andere Wörter enthalten kann
			new Rule("fused into", Kind.FUSED, Pattern.compile("(?i)\\bfus(?:ed|ion)\\b.*?\\b(?:into|created|made|got|received|result:?)\\s+(?:(\\d+)\\s*x?\\s+)?(?:an?\\s+)?(.+?)\\s+shards?\\b"), 1, 2, 0),
			new Rule("fusion!", Kind.FUSED, Pattern.compile("(?i)^fusion!?\\s+(?:you\\s+\\w+\\s+)?(?:(\\d+)\\s*x?\\s+)?(?:an?\\s+)?(.+?)\\s+shards?\\b"), 1, 2, 0),
			new Rule("syphon level", Kind.SYPHONED, Pattern.compile("(?i)\\bsyphon(?:ed)?\\b.*?\\b(.+?)\\s+shards?\\b.*?\\b(?:level|lvl|to)\\s+(\\d{1,2}|[IVX]{1,4})\\b"), 0, 1, 2),
			new Rule("syphon", Kind.SYPHONED, Pattern.compile("(?i)\\bsyphon(?:ed)?\\s+(?:(\\d+)\\s*x?\\s+)?(?:an?\\s+|your\\s+)?(.+?)\\s+shards?\\b"), 1, 2, 0),
			// Fangzeilen, wie das Spiel sie schreibt (Texte aus dem SkyHanni-REPO, MIT; SkyGlass liest dieselben). Hier nicht selbst gesehen:
			// zuerst, weil die allgemeine Regel "caught" bei "CAPTURE! You caught a X and gained a Y Shard!" den falschen Namen nähme.
			new Rule("capture!", Kind.CAUGHT, Pattern.compile("(?i)^capture!\\s+you\\s+(?:caught|found)\\s+an?\\s+.+?\\s+and\\s+(?:gained|as a reward (?:he|she|they|it) gave you)\\s+(?:an?|(\\d+)x)\\s+(.+?)\\s+shard!?$"), 1, 2, 0),
			new Rule("charm!", Kind.CAUGHT, Pattern.compile("(?i)^charm!\\s+you\\s+charmed\\s+the\\s+.+?\\s+and\\s+received\\s+(\\d+)\\s+(.+?)\\s+shards?!?$"), 1, 2, 0),
			new Rule("loot share", Kind.CAUGHT, Pattern.compile("(?i)^loot\\s+share!?\\s+you\\s+received\\s+(?:an?|(\\d+)x?)\\s+(.+?)\\s+shards?\\s+(?:for assisting .*|from .*?)!?$"), 1, 2, 0),
			new Rule("caught x2 first", Kind.CAUGHT, Pattern.compile("(?i)\\bcaught\\s+x(\\d+)\\s+(.+?)\\s+shards?\\b"), 1, 2, 0),
			new Rule("caught", Kind.CAUGHT, Pattern.compile("(?i)\\b(?:caught|captured|trapped|netted|charmed|lassoed|tamed|obtained|looted|found|received)\\s+(?:(\\d+)\\s*x?\\s+)?(?:an?\\s+)?(.+?)\\s+shards?\\b"), 1, 2, 0),
			new Rule("+n shard", Kind.CAUGHT, Pattern.compile("(?i)^\\+\\s*(\\d+)\\s*x?\\s+(.+?)\\s+shards?\\b"), 1, 2, 0),
			new Rule("shard xN", Kind.CAUGHT, Pattern.compile("(?i)^(?:loot!?\\s+|rare drop!?\\s+)?(.+?)\\s+shards?\\s*x\\s*(\\d+)\\b"), 2, 1, 0));
	private static final Pattern TRAILING_X = Pattern.compile("(?i)^\\s*x\\s*(\\d+)\\b");
	private static final Pattern INTEREST = Pattern.compile("(?i)\\b(shards?|syphon\\w*|fusion|fused)\\b");
	/**
	 * Bekannte Zeilen ohne Bestandsänderung (echte Daten, Phase 10): Mass Syphon ("You used Syphon on 22 Shards!", nennt keine
	 * Shards; danach liest die Mod die Hunting Box neu), Fallen ("You placed a Trap near a Shard location!"), NPC-Sätze,
	 * Rezept-Zeilen ("Hawk Shard Recipe"). Kein Lern-Fall.
	 */
	private static final Pattern KNOWN_OTHER = Pattern.compile(
			"(?i)^(?:you used syphon on [\\d,]+ shards?!?|you placed a trap near a shard location!?.*|\\[npc\\].*|.+\\s+shards?\\s+recipe)$");
	/**
	 * Spieler-Chat (Gilde, Party, Offiziere, Co-op, Privat, Allgemein mit SkyBlock-Level oder Rang): nie lesen, nie lernen. Andere
	 * Spieler dürfen den Bestand nicht ändern, und ihre Namen und Sätze gehören in keine Datei (echter Fall im learn-Ordner).
	 */
	static final Pattern PLAYER_CHAT = Pattern.compile("(?i)^(?:"
			+ "(?:guild|party|officer|co-?op)\\s*>"
			+ "|(?:from|to)\\s+(?:\\[[^\\]]{1,12}\\]\\s*)?\\w{1,16}\\s*:"
			+ "|(?:\\[\\d{1,4}\\]\\s*)?(?:[^\\w\\s\\[]{1,2}\\s*)?\\[[a-z+]{2,12}\\]\\s*\\w{1,16}(?:\\s*\\[[^\\]]{1,8}\\])?\\s*:"
			+ "|\\[\\d{1,4}\\]\\s*(?:[^\\w\\s\\[]{1,2}\\s*)?\\w{1,16}(?:\\s*\\[[^\\]]{1,8}\\])?\\s*:"
			+ ")");

	private ChatReader() {}

	public static Event parse(ShardData d, String line) {
		String t = ItemView.strip(line == null ? "" : line);
		if (t.isEmpty() || !INTEREST.matcher(t).find()) return Event.none(false);
		if (PLAYER_CHAT.matcher(t).find()) return Event.none(false);
		if (KNOWN_OTHER.matcher(t).matches()) return Event.none(false);
		for (Rule r : RULES) {
			Matcher m = r.p.matcher(t);
			if (!m.find()) continue;
			Shard s = ShardItemReader.byName(d, m.group(r.nameGroup));
			if (s == null) continue;
			int amount = r.amountGroup > 0 && m.group(r.amountGroup) != null ? ShardItemReader.num(m.group(r.amountGroup)) : 1;
			// "CATCH! You caught a Piranha Shard x2!": die Menge steht hinter dem Namen
			if (r.kind == Kind.CAUGHT && (r.amountGroup == 0 || m.group(r.amountGroup) == null)) {
				Matcher after = TRAILING_X.matcher(t.substring(m.end()));
				if (after.find()) amount = ShardItemReader.num(after.group(1));
			}
			int level = r.levelGroup > 0 ? Math.max(0, Roman.parse(m.group(r.levelGroup))) : 0;
			// die Box-Zeile ist echt gesehen und verstanden (HIGH); die übrigen Muster sind Annahmen (MEDIUM)
			Confidence conf = r.kind == Kind.SENT ? Confidence.HIGH : Confidence.MEDIUM;
			return new Event(r.kind, s, Math.max(1, amount), Math.min(10, level), conf, false, r.name);
		}
		return Event.none(true);
	}

	/** Für Lern-Dateien: Zahlen und Shard-Namen ersetzen, damit jedes Format nur einmal gemerkt wird. */
	public static String formatKey(ShardData d, String line) {
		String t = ItemView.strip(line).replaceAll("\\d[\\d,.]*", "#");
		if (d != null) {
			for (Shard s : d.all()) {
				if (t.contains(s.name())) t = t.replace(s.name(), "<shard>");
			}
		}
		return t.toLowerCase(Locale.ROOT);
	}
}
