package dev.skyattribute.assistant;

import dev.skyattribute.data.Source;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Wort-Tabelle des Assistenten: Englisch zuerst, deutsche Schlüsselwörter für die wichtigsten Absichten.
 * Erweitern: einfach Wendungen an die Listen hängen (klein geschrieben, ohne Satzzeichen).
 */
final class Lexicon {
	private Lexicon() {}

	static final List<String> HELP = List.of("help", "hilfe", "what can you do", "was kannst du", "examples", "beispiele");
	/** Gruß (ganze Nachricht oder vorne): "hallo", "moin", "guten abend" … (ß ist schon zu ss geworden). */
	static final List<String> GREET = List.of("hallo", "hi", "hey", "heyo", "hallo du", "hi du", "hey du", "hallo zusammen", "hallo leute",
			"moin", "moin moin", "servus", "na", "huhu", "guten morgen", "guten tag", "guten abend", "grüss dich", "grüss gott", "hello",
			"hello there", "hey there", "hiya", "howdy", "yo", "sup", "good morning", "good afternoon", "good evening", "hi there");
	static final List<String> THANKS = List.of("danke", "danke dir", "danke schön", "dankeschön", "danke sehr", "vielen dank", "merci",
			"thx", "thanks", "thank you", "thank you so much", "thanks a lot", "ty", "tysm", "cheers", "ok danke", "okay danke", "passt danke",
			"alles klar danke", "ok thanks", "okay thanks", "super danke", "cool danke", "great thanks");
	static final List<String> ACK = List.of("ok", "okay", "okey", "passt", "alles klar", "super", "cool", "nice", "perfekt", "top", "great",
			"got it", "alright", "all right", "sounds good", "gut", "sehr gut", "fine", "klasse", "verstanden", "understood", "jo", "jup", "yep");
	/** Smalltalk und Fremdes (irgendwo im Satz): mit Modell antwortet das Modell kurz, ohne Modell ein freundlicher Satz. */
	static final List<String> SMALLTALK = List.of("wie geht es dir", "wie gehts", "wie geht s", "how are you", "how r u", "whats up",
			"what s up", "witz", "witze", "joke", "jokes", "wetter", "weather", "langweilig", "bored", "magst du", "do you like", "bist du ein bot",
			"are you a bot", "are you real", "lol", "haha", "xd", "pizza", "liebst du", "do you love", "wie alt bist du", "how old are you");
	/** "wer bist du", "was kannst du": zwei, drei Sätze und Beispiele (wie Hilfe). */
	static final List<String> ABOUT = List.of("wer bist du", "was bist du", "was kannst du", "was kannst du alles", "was machst du",
			"wie funktionierst du", "wie funktioniert das", "hilfe", "help", "who are you", "what are you", "what can you do", "what do you do",
			"how does this work", "how do you work", "commands", "befehle", "beispiele", "examples", "hilfe bitte", "help me");
	static final List<String> HOW_GET = List.of("how do i get", "how can i get", "how to get", "how do i make", "how to make", "how can i make",
			"path to", "path for", "fusion path", "way to get", "wie bekomme ich", "wie kriege ich", "wie komme ich an", "wie mache ich", "weg zu",
			"wie bekommt man");
	static final List<String> WHERE = List.of("where do i find", "where can i find", "where is", "where are", "where to find", "where do i get",
			"where", "wo gibt es", "wo finde ich", "wo bekomme ich", "wo ist", "wo");
	static final List<String> STAT_GIVERS = List.of("what gives", "which shards give", "which shard gives", "who gives", "what shards give",
			"shards for", "best shards for", "was gibt", "welche shards geben", "welcher shard gibt", "was bringt");
	static final List<String> COMBINE = List.of("combine", "fuse", "fusing", "what does", "ergibt", "kombiniere", "kombinieren");
	static final List<String> WHAT_IS = List.of("what is", "whats", "what's", "tell me about", "info about", "info on", "info", "was ist", "erzaehl mir",
			"erzähl mir");
	static final List<String> NOW = List.of("what can i do now", "what can i do right now", "anything to do now", "right now", "do now",
			"was kann ich jetzt", "jetzt tun", "jetzt machen");
	static final List<String> NEXT = List.of("whats next", "what's next", "what next", "what should i do", "next step", "next steps", "what now",
			"als naechstes", "als nächstes", "was soll ich", "naechster schritt", "nächster schritt");
	static final List<String> DURATION = List.of("how long", "how much time", "how many hours", "wie lange", "wie viel zeit", "dauer");
	static final List<String> WHY = List.of("why", "warum", "wieso", "weshalb");
	static final List<String> HAVE = List.of("i have", "ive got", "i've got", "i got", "i own", "ich habe", "ich hab", "hab ", "have ");
	static final List<String> NEED = List.of("i need", "i want", "need", "want", "get me", "ich brauche", "brauche", "ich will", "ich moechte",
			"ich möchte");
	static final List<String> MAX = List.of("max", "maximize", "maximise", "maximum", "maximiere", "maximal", "maxen", "maximieren");
	static final List<String> ALL = List.of("all", "every", "alle", "jedes", "jeden");
	/** Phase 14: Fallen. Das Wort allein genügt nicht ("keine Fallen", "ich will Fallen machen"): dazu ein Zustandswort oder "meine". */
	static final List<String> TRAP_WORDS = List.of("trap", "traps", "huntrap", "huntraps", "falle", "fallen", "jagdfalle", "jagdfallen");
	static final List<String> TRAP_STATE = List.of("full", "voll", "ready", "fertig", "placed", "platziert", "empty", "leer", "status", "liegen",
			"laying", "check", "how many", "wie viele", "wieviele", "where", "wo", "which", "welche", "are", "sind");
	static final List<String> TRAPS_ONLY = List.of("traps", "trap", "fallen", "falle", "huntraps", "huntrap", "trap status", "fallen status",
			"status der fallen", "fallenstatus");
	/** Milestones aus David's Cloak: das Wort genügt. */
	static final List<String> MILESTONE_WORDS = List.of("milestone", "milestones", "meilenstein", "meilensteine", "meilensteinen", "davids cloak",
			"david's cloak", "cloak");
	static final List<String> PER_HOUR = List.of("per hour", "pro stunde", "pro std", "in der stunde", "an der stunde", "hourly", "stundenrate");

	static final List<String> NEGATE = List.of("no", "without", "i dont do", "i don't do", "dont do", "skip", "not doing", "exclude", "kein", "keine",
			"ohne", "mache keine", "mache kein", "nicht");
	static final List<String> AFFIRM = List.of("i do", "enable", "include", "with", "ich mache", "mit", "erlaube");
	static final List<String> PAUSE = List.of("pause", "pausiere", "stop", "stoppe", "hold");
	static final List<String> RESUME = List.of("resume", "unpause", "continue", "fortsetzen", "weiter mit");
	static final List<String> DELETE = List.of("delete", "remove", "lösche", "loesche", "entferne");
	static final List<String> PROFILE_CREATE = List.of("new profile", "create profile", "create a profile", "new plan", "neues profil",
			"profil anlegen", "lege profil");
	static final List<String> PROFILE_SWITCH = List.of("switch to", "switch profile", "use profile", "change to profile", "wechsel zu", "wechsle zu",
			"wechsel auf", "profil wechseln");
	static final List<String> PROFILE_RENAME = List.of("rename", "umbenennen", "benenne");
	static final List<String> HUNTING_LEVEL = List.of("hunting level", "hunting lvl", "hunting skill", "hunting is", "jagd level", "jagdlevel",
			"hunting stufe");
	static final List<String> LEVEL = List.of("level", "lvl", "lv", "stufe");
	/** Tätigkeit: Auslöser wie "ich will … machen", "best shards for …", "… build". */
	static final List<String> PURSUIT_TRIGGER = List.of("i want to do", "want to do", "i want to", "ich will", "ich moechte", "ich möchte", "machen",
			"best shards for", "best attributes for", "shards for", "attributes for", "build", "setup", "was brauche ich", "what do i need",
			"brauche ich", "zum", "für", "fuer", "for", "do", "doing", "go");
	static final List<String> MY = List.of("my", "mein", "meine", "meinen", "meinem", "meiner", "am i", "bin ich", "is my", "ist mein",
			"how much", "wie viel", "wie hoch");
	static final List<String> HOW_MANY = List.of("how many", "how much", "wie viele", "wieviele", "wie viel", "do i have", "habe ich", "hab ich",
			"have i got", "anzahl");
	static final List<String> MISSING = List.of("missing", "still need", "fehlt", "fehlen", "brauche ich noch", "noch brauche", "left for",
			"am i missing", "what else");
	static final List<String> PLAN_WORDS = List.of("plan", "goal", "goals", "ziel", "ziele");
	/** Playstyle wieder an: "enable dungeons", "i do slayer". */
	static final List<String> PLAYSTYLE_ON = List.of("enable", "include", "erlaube", "allow", "i do", "use again", "turn on", "aktiviere");
	static final List<String> TO = List.of("to", "auf", "bis");

	/** Aktivitäten für "no dungeons", "keine kuudra" … */
	static final Map<String, Source.Activity> ACTIVITY = new LinkedHashMap<>();

	static {
		for (String w : List.of("dungeons", "dungeon", "catacombs", "dungeon runs")) ACTIVITY.put(w, Source.Activity.DUNGEON);
		ACTIVITY.put("kuudra", Source.Activity.KUUDRA);
		for (String w : List.of("slayers", "slayer", "slayer bosses")) ACTIVITY.put(w, Source.Activity.SLAYER);
		for (String w : List.of("diana", "mythological", "burrows", "griffin")) ACTIVITY.put(w, Source.Activity.DIANA);
		for (String w : List.of("rift", "the rift")) ACTIVITY.put(w, Source.Activity.RIFT);
		for (String w : List.of("fishing", "angeln", "sea creatures")) ACTIVITY.put(w, Source.Activity.FISHING);
	}

	/** Füllwörter: ein Namens-Fenster beginnt und endet nie mit ihnen. */
	static final Set<String> STOP = Set.copyOf(List.of("i", "me", "my", "the", "a", "an", "to", "of", "for", "how", "do", "does", "can", "get", "where", "what",
			"is", "are", "gives", "give", "which", "level", "lvl", "lv", "have", "need", "max", "all", "and", "with", "make", "makes", "it", "this",
			"shard", "shards", "attribute", "attributes", "please", "on", "in", "at", "from", "now", "next", "why", "not", "reachable",
			"ich", "habe", "hab", "brauche", "wie", "bekomme", "wo", "gibt", "es", "was", "ist", "mein", "meine", "auf", "bis", "stufe", "no", "kein",
			"keine", "ohne", "die", "der", "das", "den", "ein", "eine", "und", "mit", "zu", "plus", "info", "about", "tell", "warum", "nicht", "erreichbar",
			"want", "got", "own", "show", "path", "fuse", "combine", "with", "tun", "machen", "soll", "als", "naechstes", "nächstes", "how", "long",
			"build", "setup", "fürs", "fuers", "zum", "zur", "für", "fuer", "best", "beste", "besten", "will", "go", "doing", "brauche", "need"));
}
