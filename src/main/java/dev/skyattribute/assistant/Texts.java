package dev.skyattribute.assistant;

import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;

/**
 * Alles, was der Assistent sagt, in beiden Sprachen an einer Stelle: feste Sätze der Regeln, Vorlagen über den Tabellen,
 * Spaltenköpfe, Rückfragen, "Did you mean", Vorschau mit Apply, Fehler, Knöpfe und Vorschläge. Shard-, Stat- und
 * Insel-Namen kommen als Werte hinein und bleiben englisch. Die Sprache gilt je Thread ({@link #in}). Ohne Minecraft.
 */
public final class Texts {
	private static final ThreadLocal<Lang> CURRENT = ThreadLocal.withInitial(() -> Lang.EN);
	private static final Map<String, String[]> T = new LinkedHashMap<>();
	/** Weitere Formulierungen: [0] = englisch, [1] = deutsch, jeweils mit der alten an Stelle 0. */
	private static final Map<String, String[][]> ALT = new HashMap<>();
	/** Abwechseln? Die Oberfläche schaltet es ein; Tests und Benches sehen immer die erste Formulierung. */
	private static volatile boolean vary;
	/** Reihum je Schlüssel: dieselbe Frage zweimal bekommt eine andere Formulierung. */
	private static final Map<String, AtomicInteger> TURN = new ConcurrentHashMap<>();

	private static void p(String key, String en, String de) {
		if (T.put(key, new String[] {en, de}) != null) throw new IllegalStateException("duplicate text " + key);
	}

	/** Weitere Formulierungen für einen vorhandenen Satz (gleich viele je Sprache). */
	private static void alt(String key, String[] en, String[] de) {
		String[] base = T.get(key);
		if (base == null) throw new IllegalStateException("no base text for " + key);
		if (en.length != de.length || en.length == 0) throw new IllegalStateException("variants differ for " + key);
		String[][] v = new String[2][en.length + 1];
		v[0][0] = base[0];
		v[1][0] = base[1];
		System.arraycopy(en, 0, v[0], 1, en.length);
		System.arraycopy(de, 0, v[1], 1, de.length);
		if (ALT.put(key, v) != null) throw new IllegalStateException("duplicate variants " + key);
	}

	static {
		// --- allgemein
		p("err.generic", "Something went wrong while working that out. Nothing was changed.", "Dabei ist etwas schiefgegangen. Nichts wurde geändert.");
		p("err.panel", "Something went wrong. Nothing was changed.", "Etwas ist schiefgegangen. Nichts wurde geändert.");
		p("done", "done", "fertig");
		p("always", "always", "immer");
		p("notRead", "not read", "nicht gelesen");
		p("unknown", "unknown", "unbekannt");
		p("time.underMin", "under a minute", "unter einer Minute");
		// --- Spalten
		p("col.shard", "Shard", "Shard");
		p("col.for", "For", "Für");
		p("col.lvl", "Lvl", "Lvl");
		p("col.effort", "Effort", "Aufwand");
		p("col.boss", "Boss", "Boss");
		p("col.level", "Level", "Level");
		p("col.levelN", "Level %s", "Level %s");
		p("col.lvN", "Lv %s", "Lv %s");
		p("col.skill", "Skill", "Skill");
		p("col.value", "Value", "Wert");
		p("col.now", "Now", "Jetzt");
		p("col.missing", "Missing", "Fehlt");
		p("col.when", "When", "Wann");
		p("col.collect", "Collect", "Sammeln");
		p("col.where", "Where", "Wo");
		p("col.how", "How", "Wie");
		p("col.fusions", "Fusions, bottom up", "Fusionen, von unten nach oben");
		p("col.result", "Result", "Ergebnis");
		p("col.rarity", "Rarity", "Seltenheit");
		p("col.step", "Step", "Schritt");
		p("col.detail", "Detail", "Details");
		// --- Knöpfe und ihre Fragen
		p("btn.planner", "Show in planner", "Im Planner zeigen");
		p("btn.hud", "Show on HUD", "Aufs HUD");
		p("btn.path", "Open path", "Weg öffnen");
		p("btn.addGoal", "Add goal", "Ziel hinzufügen");
		p("btn.openShard", "Open shard", "Shard öffnen");
		p("btn.howGet", "How do I get it?", "Wie bekomme ich ihn?");
		p("btn.addMax", "Add Max %s", "Max %s als Ziel");
		p("ask.howGet", "how do i get %s", "wie bekomme ich %s");
		p("ask.to10", "%s to 10", "%s auf 10");
		p("ask.now", "what can i do now", "was kann ich jetzt machen");
		p("ask.next", "what's next", "was kommt als nächstes");
		p("ask.howLong", "how long will my plan take", "wie lange dauert mein plan");
		p("ask.why", "why is %s not reachable", "warum ist %s nicht erreichbar");
		// --- Vorschläge unter dem Eingabefeld
		p("sug.howGet", "How do I get this?", "Wie bekomme ich das?");
		p("sug.addPlan", "Add to plan", "In den Plan");
		p("sug.next", "What's next?", "Was kommt als Nächstes?");
		p("sug.howLong", "How long?", "Wie lange?");
		p("sug.now", "Now?", "Was geht jetzt?");
		// --- Panel
		p("applied", "Applied.", "Übernommen.");
		p("undone", "Undone.", "Rückgängig gemacht.");
		p("dropped", "Not applied.", "Nicht übernommen.");
		p("confirm.kept", "Okay, nothing changed.", "Okay, nichts geändert.");
		p("confirm.noChange", "There is nothing waiting to apply.", "Es wartet nichts aufs Übernehmen.");
		p("confirm.noUndo", "There is nothing to undo.", "Es gibt nichts rückgängig zu machen.");
		p("hint.now", "%s now.", "%s – jetzt möglich.");
		// --- Nächste Schritte des Planers (die Oberfläche zeigt die englischen Texte des Planers; hier beide Sprachen)
		p("step.syphon", "Syphon %s to level %s", "%s auf Level %s syphonen");
		p("step.syphon.detail", "Uses %s shards you already have", "Nutzt %s Shards, die du schon hast");
		p("step.syphon.low", " (your Hunting level is too low)", " (dein Hunting-Level ist zu niedrig)");
		p("step.fuse", "Fuse %s × %s", "%s × %s fusionieren");
		p("step.fuse.have1", "You already have the %s.", "%s hast du schon.");
		p("step.fuse.have2", "You already have the %s and %s.", "%s und %s hast du schon.");
		p("step.booster", "Level %s (%s) first", "Zuerst %s (%s) leveln");
		p("step.booster.detail", "It makes the rest of the plan faster.", "Das macht den Rest des Plans schneller.");
		p("step.suggest", "Consider \"Max Hunter Fortune\"", "Tipp: \"Max Hunter Fortune\"");
		p("step.suggest.detail", "+%s Hunter Fortune could save about %s of gathering (estimate).",
				"+%s Hunter Fortune könnte etwa %s Sammelzeit sparen (Schätzung).");
		p("step.gather", "Gather on %s", "Sammeln: %s");
		// --- Tätigkeiten
		p("slayer.which", "Which slayer boss?", "Welcher Slayer-Boss?");
		p("activity.none", "I found no attributes for %s.", "Für %s habe ich keine Attribute gefunden.");
		p("activity.title", "%s: %s attributes help (stats, mob types, set effects). Best first:",
				"%s: %s Attribute helfen (Werte, Mob-Arten, Set-Effekte). Die besten zuerst:");
		p("activity.slayerLevel", "Your %s slayer: LVL %s (read from the game).", "Dein %s-Slayer: LVL %s (aus dem Spiel gelesen).");
		p("activity.have", "You have %s of %s at level 10%s.", "Du hast %s von %s auf Level 10%s.");
		p("activity.started", ", %s started", ", %s angefangen");
		p("change.addGoals", "Add %s goals (level 10)", "%s Ziele hinzufügen (Level 10)");
		// --- Profil
		p("profile.unknown", "I have not read your SkyBlock profile yet. Join SkyBlock on Hypixel; I read the tab list, and the Hunting Box, "
				+ "Attribute Menu, Slayer and Skill menus when you open them.", "Dein SkyBlock-Profil habe ich noch nicht gelesen. Geh auf Hypixel "
				+ "in SkyBlock; ich lese die Tab-Liste und die Hunting Box, das Attribute Menu, das Slayer- und das Skill-Menü, wenn du sie öffnest.");
		p("profile.syncHint", "The Profile page shows what is synced.", "Die Seite Profile zeigt, was schon gelesen ist.");
		p("slayer.notRead", "I have not read your slayer levels yet. Open the Slayer menu once.",
				"Deine Slayer-Level habe ich noch nicht gelesen. Öffne einmal das Slayer-Menü.");
		p("slayer.levels", "Your slayer levels:", "Deine Slayer-Level:");
		p("hf.notRead", "I have not read your Hunter Fortune yet.", "Deine Hunter Fortune habe ich noch nicht gelesen.");
		p("hf.value", "Your Hunter Fortune: %s.", "Deine Hunter Fortune: %s.");
		p("sb.notRead", "I have not read your SkyBlock level yet.", "Dein SkyBlock-Level habe ich noch nicht gelesen.");
		p("sb.value", "Your SkyBlock level: %s.", "Dein SkyBlock-Level: %s.");
		p("skills.notRead", "I have not read your skill levels yet. Open the Skill menu once.",
				"Deine Skill-Level habe ich noch nicht gelesen. Öffne einmal das Skill-Menü.");
		p("skills.levels", "Your skill levels:", "Deine Skill-Level:");
		p("profile.what", "What I know about your SkyBlock profile:", "Das weiß ich über dein SkyBlock-Profil:");
		p("row.profile", "Profile", "Profil");
		p("row.sbLevel", "SkyBlock level", "SkyBlock-Level");
		p("skill.notRead", "I have not read your %s level yet.", "Dein %s-Level habe ich noch nicht gelesen.");
		p("skill.value", "Your %s level: %s.", "Dein %s-Level: %s.");
		// --- Jäger-Werkzeuge (Phase 14): nur gelesene Werte, nichts erfunden
		p("col.trap", "Trap", "Falle");
		p("col.island", "Island", "Insel");
		p("col.state", "State", "Zustand");
		p("col.milestone", "Milestone", "Milestone");
		p("col.next", "Next", "Nächste");
		p("col.progress", "Progress", "Fortschritt");
		p("col.shards", "Shards", "Shards");
		p("col.perHour", "Per hour", "Pro Stunde");
		p("traps.unknown", "I have not read your traps yet. Place a trap or open the Hunting Toolkit once; I read the chat line, the Toolkit and the tab "
				+ "list (widget \"Shard Traps\").", "Deine Fallen habe ich noch nicht gelesen. Platziere eine Falle oder öffne einmal das Hunting "
				+ "Toolkit; ich lese die Chatzeile, das Toolkit und die Tab-Liste (Widget \"Shard Traps\").");
		p("traps.none", "No trap is placed, as far as I have read.", "Soweit ich gelesen habe, liegt keine Falle.");
		p("traps.hint", "The Profile page shows the traps; the game's own numbers are what I go by.", "Die Seite Profile zeigt die Fallen; ich halte mich "
				+ "an die Angaben des Spiels.");
		p("traps.ofMax", "%s of %s", "%s von %s");
		p("traps.someFull", "%s traps placed, %s of them full (as the game says).", "%s Fallen liegen, %s davon sind voll (laut Spiel).");
		p("traps.noneFull", "%s traps placed, none is full yet (as far as the game has said).", "%s Fallen liegen, noch keine ist voll (soweit das Spiel "
				+ "es gesagt hat).");
		p("traps.full", "full", "voll");
		p("traps.islandUnknown", "island unknown", "Insel unbekannt");
		p("traps.read", "Read:", "Gelesen:");
		p("traps.toolkitAgo", "Toolkit %s", "Toolkit %s");
		p("traps.toolkitNever", "Toolkit never", "Toolkit noch nie");
		p("traps.tabAgo", "tab list %s", "Tab-Liste %s");
		p("traps.guide", "On that island, press J and the guide leads you to the full trap.", "Auf der Insel führt dich die Taste J zur vollen Falle.");
		p("traps.huntCount", "The HUNT line said %s of your traps caught something; it names no trap numbers.",
				"Laut HUNT-Zeile haben %s deiner Fallen etwas gefangen; Nummern nennt sie nicht.");
		p("traps.collect", "Click the HUNT line in chat to collect them; SkyAttribute never clicks it for you.",
				"Klick im Chat auf die HUNT-Zeile, um sie einzusammeln; SkyAttribute klickt sie nie selbst.");
		p("milestones.unknown", "I have not read your milestones yet. Open David's Cloak once.", "Deine Milestones habe ich noch nicht gelesen. Öffne "
				+ "einmal David's Cloak.");
		p("milestones.read", "Your milestones from David's Cloak (read %s):", "Deine Milestones aus David's Cloak (gelesen %s):");
		p("milestones.max", "Max", "Max");
		p("milestones.hint", "Open David's Cloak to update. These are the game's numbers; I do not predict them.", "Öffne David's Cloak, um sie zu "
				+ "aktualisieren. Das sind die Zahlen des Spiels; ich sage sie nicht voraus.");
		p("rate.none", "No catch this session yet. I count the shards the chat reader sees.", "In dieser Sitzung noch kein Fang. Ich zähle die "
				+ "Shards, die der Chat-Leser sieht.");
		p("rate.value", "This session: %s shards in %s of active hunting, %s.", "Diese Sitzung: %s Shards in %s aktiver Jagd, %s.");
		p("rate.measuring", "This session: %s shards so far. The rate needs %s catches over %s minutes of hunting.", "Diese Sitzung: bisher %s Shards. "
				+ "Für die Rate brauche ich %s Fänge in %s Minuten Jagd.");
		p("rate.hint", "Pauses over 15 minutes and a change of island do not count. Reset it on the Profile page.", "Pausen über 15 Minuten und ein "
				+ "Inselwechsel zählen nicht. Zurücksetzen auf der Seite Profile.");
		// --- Bestand
		p("stock.have", "You have %s × %s%s.", "Du hast %s × %s%s.");
		p("stock.level", ", attribute level %s", ", Attribut-Level %s");
		p("stock.locked", ", attribute not unlocked", ", Attribut noch nicht freigeschaltet");
		p("stock.more", "%s more to reach level 10.", "Noch %s bis Level 10.");
		p("stock.enough", "Enough to reach level 10 – syphon them.", "Genug für Level 10 – syphone sie.");
		// --- Was fehlt
		p("missing.head", "%s: +%s now, +%s with all %s at level 10%s", "%s: jetzt +%s, +%s mit allen %s auf Level 10%s");
		p("missing.part", " (+%s → +%s of it always, the rest only in some cases).", " (davon +%s → +%s immer, der Rest nur in manchen Fällen).");
		p("missing.none", "Nothing is missing – all are at level 10.", "Es fehlt nichts – alle sind auf Level 10.");
		// --- Suche, Rückfragen
		p("search.none", "No shard matches \"%s\".", "Kein Shard passt zu \"%s\".");
		p("search.one", "1 shard matches \"%s\":", "1 Shard passt zu \"%s\":");
		p("search.many", "%s shards match \"%s\"%s", "%s Shards passen zu \"%s\"%s");
		p("search.first12", " (first 12):", " (die ersten 12):");
		p("dym.title", "I am not sure what you mean. Did you mean:", "Ich bin nicht sicher, was du meinst. Meinst du:");
		p("dym.help", "Or ask \"help\" for examples.", "Oder frag nach \"hilfe\" für Beispiele.");
		p("ask.which", "Which shard do you mean?", "Welchen Shard meinst du?");
		p("need.which", "Which shard? I could not find a shard name in that.", "Welcher Shard? Ich habe keinen Shard-Namen gefunden.");
		p("need.typos", "Shard names can have small typos, e.g. \"glacite walkr\".", "Kleine Tippfehler im Namen sind okay, z. B. \"glacite walkr\".");
		// --- Gruß, Dank, Hilfe, Smalltalk
		p("greet.hi", "Hi! I help with attribute shards, goals and your plan. For example:",
				"Hallo! Ich helfe dir bei Attribute-Shards, Zielen und deinem Plan. Zum Beispiel:");
		p("greet.morning", "Good morning! I help with attribute shards, goals and your plan. For example:",
				"Guten Morgen! Ich helfe dir bei Attribute-Shards, Zielen und deinem Plan. Zum Beispiel:");
		p("greet.evening", "Good evening! I help with attribute shards, goals and your plan. For example:",
				"Guten Abend! Ich helfe dir bei Attribute-Shards, Zielen und deinem Plan. Zum Beispiel:");
		p("greet.moin", "Moin! I help with attribute shards, goals and your plan. For example:",
				"Moin! Ich helfe dir bei Attribute-Shards, Zielen und deinem Plan. Zum Beispiel:");
		p("thanks", "You're welcome! Just ask if you need anything else.", "Gern! Sag einfach Bescheid, wenn du noch etwas brauchst.");
		p("ack", "All right.", "Alles klar.");
		p("help.text", "I am the SkyAttribute assistant. I set goals for attribute shards, show where shards come from and how to fuse "
				+ "them, and keep your plan up to date. Nothing changes until you press Apply.", "Ich bin der Assistent von SkyAttribute. Ich "
				+ "lege Ziele für Attribute-Shards an, zeige, wo es Shards gibt und wie man sie fusioniert, und halte deinen Plan aktuell. "
				+ "Geändert wird erst, wenn du Apply drückst.");
		p("help.try", "Try one of these:", "Probier zum Beispiel:");
		p("unknown.friendly", "I can't help with that – I know shards, goals and your plan.",
				"Dazu kann ich leider nichts sagen – ich kenne mich mit Shards, Zielen und deinem Plan aus.");
		p("unknown.rules", "Local rules: I understand fixed phrases, no language model.",
				"Lokale Regeln: Ich verstehe feste Sätze, kein Sprachmodell.");
		p("back.toShards", "Back to your shards? For example:", "Zurück zu deinen Shards? Zum Beispiel:");
		// --- Ziele
		p("goal.max", "Max %s", "Max %s");
		p("goal.statLevel", "%s to level %s", "%s auf Level %s");
		p("goal.stat", "Goal: %s – %s shards give it.", "Ziel: %s – %s Shards geben das.");
		p("goal.attr", "%s (%s) to level %s: you need %s more %s%s.", "%s (%s) auf Level %s: du brauchst noch %s %s%s.");
		p("goal.attrNow", " (now level %s)", " (jetzt Level %s)");
		p("goal.amount", "Goal: own %s × %s (you have %s).", "Ziel: %s × %s besitzen (du hast %s).");
		p("goal.group", "Goal: %s – %s shards.", "Ziel: %s – %s Shards.");
		p("change.addGoal", "Add goal \"%s\"", "Ziel \"%s\" hinzufügen");
		p("change.addGoalAmount", "Add goal \"%s × %s\"", "Ziel \"%s × %s\" hinzufügen");
		p("path.unreachable", "Not reachable with your playstyle: %s.", "Mit deinem Playstyle nicht erreichbar: %s.");
		p("path.summary", "Path: collect %s shards, %s fusions, about %s (estimate).", "Weg: %s Shards sammeln, %s Fusionen, etwa %s (Schätzung).");
		// --- Fragen
		p("how.unreachable", "%s is not reachable with your playstyle.", "%s ist mit deinem Playstyle nicht erreichbar.");
		p("how.missing", "Missing: %s.", "Es fehlt: %s.");
		// 5.12.2026 (the owner: smarter, never assume buying, always say what you can do, show the fusion): where you stand first
		p("how.status", "%s: you have %s, attribute level %s. Level %s needs %s more; level 10 needs %s more in all.",
				"%s: Du hast %s, Attribut-Level %s. Für Level %s fehlen %s, bis Level 10 insgesamt %s.");
		p("how.new", "You have no %s yet. One unlocks the attribute; level 10 takes %s.",
				"%s hast du noch nicht. Einer schaltet das Attribut frei, für Level 10 brauchst du %s.");
		p("how.ready", "%s: you have %s – enough for level %s. Syphon them in the Hunting Box.",
				"%s: Du hast %s – genug für Level %s. Syphone sie in der Hunting Box.");
		p("how.maxed", "%s is already at level 10 – you need no more.", "%s ist schon auf Level 10 – du brauchst keinen mehr.");
		p("how.plain", "%s: you have %s.", "%s: Du hast %s.");
		p("how.now", "Right now your stock fuses into %s: %s.", "Aus deinem Bestand geht jetzt schon %s: %s.");
		p("how.catch", "Catch it yourself:", "Selbst fangen:");
		p("how.recipes", "Fusions that make %s (your stock first, then the cheapest):", "Fusionen, die %s ergeben (dein Bestand zuerst, dann die günstigsten):");
		p("how.noRecipe", "No fusion makes %s – only catching it does.", "Keine Fusion ergibt %s – nur selbst fangen.");
		p("how.pathFusion", "Cheapest way to %s × %s: catch %s shards and do %s fusions.", "Günstigster Weg zu %s × %s: %s Shards fangen und %s Fusionen.");
		p("how.pathDirect", "Cheapest way to %s × %s: catch them yourself.", "Günstigster Weg zu %s × %s: selbst fangen.");
		p("how.pathStock", "Your stock already covers %s × %s.", "Dein Bestand reicht schon für %s × %s.");
		p("how.ironman", "No Bazaar, no Auction House, no trading – it all works on Ironman.", "Ohne Bazaar, Auktionshaus und Handel – alles Ironman-tauglich.");
		p("col.recipe", "Recipe", "Rezept");
		p("col.gives", "Gives", "Ergibt");
		p("src.onlyFusion", "Only by fusion.", "Nur durch Fusion.");
		p("where.fusionOnly", "%s is not found anywhere – it only comes from fusion.", "%s findet man nirgends – es gibt ihn nur durch Fusion.");
		p("where.title", "Where to find %s:", "Wo es %s gibt:");
		p("where.alsoFused", "It can also be fused.", "Man kann ihn auch fusionieren.");
		p("givers.title", "%s shards give %s (best value per effort first):", "%s Shards geben %s (bestes Verhältnis zuerst):");
		p("combine.none", "%s and %s do not fuse into anything.", "%s und %s ergeben zusammen nichts.");
		p("combine.title", "%s (%s) + %s (%s) can make:", "%s (%s) + %s (%s) ergeben:");
		p("whatis.head", "%s (%s) – %s %s shard.", "%s (%s) – %s %s-Shard.");
		p("whatis.families", "Families: %s%s", "Familien: %s%s");
		p("plan.noGoals", "Your plan has no goals yet. Tell me one, e.g. \"max hunter fortune\".",
				"Dein Plan hat noch keine Ziele. Nenn mir eins, z. B. \"max hunter fortune\".");
		p("plan.noGoalsShort", "Your plan has no goals yet.", "Dein Plan hat noch keine Ziele.");
		p("now.nothing", "Nothing to syphon or fuse from your stock right now.", "Gerade gibt es nichts zu syphonen oder zu fusionieren.");
		p("now.next", "Next: %s – %s", "Als Nächstes: %s – %s");
		p("now.title", "You can do this right now:", "Das geht jetzt:");
		p("next.done", "Nothing left to do – your goals are done.", "Nichts mehr zu tun – deine Ziele sind erreicht.");
		p("next.title", "Next steps:", "Nächste Schritte:");
		p("progress.plan", "Plan done", "Plan erledigt");
		p("duration", "About %s of gathering: %s shards to collect and %s fusions. This is a rough estimate.",
				"Etwa %s Sammeln: %s Shards und %s Fusionen. Das ist eine grobe Schätzung.");
		p("why.ok", "%s is reachable with your playstyle.", "%s ist mit deinem Playstyle erreichbar.");
		p("why.not", "%s is not reachable because these sources are excluded: %s.", "%s ist nicht erreichbar, weil diese Quellen ausgeschlossen sind: %s.");
		p("why.hint", "Change it in Settings › Playstyle, or tell me e.g. \"i do dungeons\".",
				"Ändern kannst du das unter Settings › Playstyle, oder sag mir z. B. \"ich mache dungeons\".");
		// --- Eintragen
		p("set.stock", "Record %s × %s (now %s).", "%s × %s eintragen (jetzt %s).");
		p("change.setTo", "Set %s to %s", "%s auf %s setzen");
		p("set.level", "Record %s (%s) at level %s (now %s).", "%s (%s) auf Level %s eintragen (jetzt %s).");
		p("change.setLevel", "Set %s to level %s", "%s auf Level %s setzen");
		p("switch.which", "Which value? E.g. \"%s 250\".", "Welcher Wert? Z. B. \"%s 250\".");
		p("switch.set", "Set %s to %s (now %s) in plan \"%s\".", "%s auf %s setzen (jetzt %s) im Plan \"%s\".");
		p("switch.hfNote", "It changes the time estimate, not the amounts.", "Das ändert die Zeitschätzung, nicht die Mengen.");
		p("switch.hlNote", "Used to check which rarities you can syphon.", "Damit prüfe ich, welche Seltenheiten du syphonen kannst.");
		p("label.hf", "Hunter Fortune", "Hunter Fortune");
		p("label.huntingLevel", "Hunting level", "Hunting-Level");
		p("play.use", "Use %s as a source.", "%s als Quelle nutzen.");
		p("play.stop", "Stop using %s as a source.", "%s nicht mehr als Quelle nutzen.");
		p("play.recalc", "Paths and the plan are worked out again afterwards.", "Wege und Plan werden danach neu berechnet.");
		p("change.include", "Include %s", "%s einbeziehen");
		p("change.exclude", "Exclude %s", "%s ausschließen");
		// --- Ziele und Profile verwalten
		p("goal.notFound", "I could not find that goal in plan \"%s\".", "Dieses Ziel finde ich im Plan \"%s\" nicht.");
		p("goal.delete", "Delete goal \"%s\".", "Ziel \"%s\" löschen.");
		p("change.delete", "Delete \"%s\"", "\"%s\" löschen");
		p("goal.resume", "Resume goal \"%s\".", "Ziel \"%s\" fortsetzen.");
		p("change.resume", "Resume \"%s\"", "\"%s\" fortsetzen");
		p("goal.pause", "Pause goal \"%s\".", "Ziel \"%s\" pausieren.");
		p("change.pause", "Pause \"%s\"", "\"%s\" pausieren");
		p("prof.name", "What should the profile be called? E.g. \"new profile Dungeons\".", "Wie soll das Profil heißen? Z. B. \"neues profil Dungeons\".");
		p("prof.create", "Create plan profile \"%s\" and switch to it. Your shards stay the same.",
				"Plan-Profil \"%s\" anlegen und dorthin wechseln. Deine Shards bleiben gleich.");
		p("change.createProfile", "Create profile \"%s\"", "Profil \"%s\" anlegen");
		p("prof.rename", "Rename \"%s\" to \"%s\".", "\"%s\" in \"%s\" umbenennen.");
		p("change.rename", "Rename to \"%s\"", "In \"%s\" umbenennen");
		p("prof.none", "There is no profile \"%s\". Profiles: %s.", "Es gibt kein Profil \"%s\". Profile: %s.");
		p("prof.switch", "Switch to plan profile \"%s\".", "Zum Plan-Profil \"%s\" wechseln.");
		p("change.switchProfile", "Switch to \"%s\"", "Zu \"%s\" wechseln");
		// --- Modell und Anbieter: Gründe klein unter der Antwort
		p("model.notReady", "Model not ready, simple answer.", "Modell nicht bereit, einfache Antwort.");
		p("model.slow", "Model too slow, simple answer.", "Modell zu langsam, einfache Antwort.");
		p("model.missing", "Model not installed, simple answer (Settings › Assistant).", "Modell nicht installiert, einfache Antwort (Settings › Assistant).");
		p("model.bad", "The model's answer did not fit, simple answer.", "Die Antwort des Modells passte nicht, einfache Antwort.");
		p("model.unknownTool", "The model asked for something unknown, simple answer.", "Das Modell wollte etwas Unbekanntes, einfache Antwort.");
		p("model.textLate", "The model's text did not arrive in time; here are the results.", "Der Text des Modells kam nicht rechtzeitig; hier die Ergebnisse.");
		p("model.stopped", "Stopped. Nothing was changed.", "Abgebrochen. Nichts wurde geändert.");
		p("model.limit", "Daily limit reached, simple answer.", "Tageslimit erreicht, einfache Antwort.");
		p("model.consent", "Not allowed to send yet (Settings › Assistant), simple answer.", "Senden noch nicht erlaubt (Settings › Assistant), einfache Antwort.");
		p("model.key", "Key missing or wrong (Settings › Assistant), simple answer.", "Schlüssel fehlt oder ist falsch (Settings › Assistant), einfache Antwort.");
		// --- SkyAttribute Cloud (Phase 13): Einwilligung einmal, Hinweise des Dienstes einmal
		p("consent.title", "Use the online model?", "Online-Modell nutzen?");
		p("consent.body", "No local model is running. SkyAttribute can send your question to SkyAttribute Cloud, which asks a small language model.",
				"Es läuft kein lokales Modell. SkyAttribute kann deine Frage an die SkyAttribute Cloud schicken; die fragt ein kleines Sprachmodell.");
		p("consent.sent", "Sent: your sentence and a short context (open page, goal names, skill and slayer levels).",
				"Gesendet wird: dein Satz und ein kurzer Kontext (offene Seite, Namen der Ziele, Skill- und Slayer-Level).");
		p("consent.never", "Never sent: player name, UUID, server, inventory.", "Nie gesendet: Spielername, UUID, Server, Inventar.");
		p("consent.without", "It also works without: then the local rules answer. You can change it any time in Settings › Assistant.",
				"Es geht auch ohne: dann antworten die lokalen Regeln. Ändern kannst du das jederzeit unter Settings › Assistant.");
		p("consent.allow", "Allow", "Erlauben");
		p("consent.deny", "No, stay local", "Nein, lokal bleiben");
		p("consent.privacy", "Privacy (PRIVACY.md)", "Datenschutz (PRIVACY.md)");
		p("consent.allowed", "Online model allowed.", "Online-Modell erlaubt.");
		p("consent.denied", "OK, everything stays on this PC.", "Alles klar, alles bleibt auf diesem PC.");
		p("cloud.outdated", "Your SkyAttribute version is too old for the online model. Please update; until then the local rules answer.",
				"Deine SkyAttribute-Version ist zu alt für das Online-Modell. Bitte aktualisieren; bis dahin antworten die lokalen Regeln.");
		p("cloud.message", "Message from SkyAttribute Cloud: %s", "Mitteilung der SkyAttribute Cloud: %s");
		// --- Assistent-Spalte als Chat (Phase 16): Kopf, leerer Zustand, Tipps, Eingabe, Einwilligung als Nachricht
		p("ai.online", "Online · %s", "Online · %s");
		p("ai.onlineOnly", "Online", "Online");
		p("ai.local", "Local · %s", "Lokal · %s");
		p("ai.offline", "Offline · simple answers", "Offline · einfache Antworten");
		p("ai.left", "%s questions today", "%s Fragen heute");
		p("ai.left1", "1 question today", "1 Frage heute");
		p("ai.leftShort", "%s today", "%s heute");
		p("ai.leftTip", "Questions the online model can still answer today (SkyAttribute Cloud). After that, the local rules answer.",
				"So viele Fragen beantwortet das Online-Modell heute noch (SkyAttribute Cloud). Danach antworten die lokalen Regeln.");
		p("ai.tip.cloud", "The online model understands free sentences; numbers, tables and buttons come from the mod. Settings › Assistant.",
				"Das Online-Modell versteht freie Sätze; Zahlen, Tabellen und Knöpfe kommen von der Mod. Settings › Assistant.");
		p("ai.tip.local", "A language model on this PC understands free sentences; numbers, tables and buttons come from the mod. Settings › Assistant.",
				"Ein Sprachmodell auf diesem PC versteht freie Sätze; Zahlen, Tabellen und Knöpfe kommen von der Mod. Settings › Assistant.");
		p("ai.tip.rules", "No language model right now: the mod's rules answer fixed phrases. Settings › Assistant.",
				"Gerade kein Sprachmodell: Die Regeln der Mod beantworten feste Sätze. Settings › Assistant.");
		p("ai.newChat", "New chat", "Neuer Chat");
		p("ai.hello", "Hi, I'm SkyAttribute AI. Ask me about shards, goals or fusions.",
				"Hi, ich bin SkyAttribute AI. Frag mich nach Shards, Zielen oder Fusionen.");
		p("ai.placeholder", "Ask the AI…", "Frag die KI…");
		p("ai.tips", "%s tips", "%s Tipps");
		p("ai.tips1", "1 tip", "1 Tipp");
		p("ai.simple", "simple answer", "einfache Antwort");
		p("ai.thought", "thought for %s s", "%s s nachgedacht");
		p("ai.simpleTip", "This answer comes from the mod's rules, not from a language model.",
				"Diese Antwort kommt aus den Regeln der Mod, nicht von einem Sprachmodell.");
		p("ai.send", "Send (Enter)", "Senden (Enter)");
		p("ai.stop", "Stop the answer", "Antwort stoppen");
		p("ai.dismiss", "Dismiss", "Ausblenden");
		p("ai.skip", "Click to show it all", "Klick zeigt alles");
		p("sug.max", "Max %s", "%s maxen");
		p("ask.max", "max %s", "%s maxen");
		p("consent.ask", "I can answer your questions online (SkyAttribute Cloud). Only your sentence and a short context are sent, never your "
				+ "name or UUID. Without it, the local rules answer.", "Ich kann deine Fragen online beantworten (SkyAttribute Cloud). Dabei geht nur "
				+ "dein Satz mit einem kurzen Kontext hinaus, nie dein Name oder deine UUID. Ohne antworten die lokalen Regeln.");
		p("consent.on", "Turn online on", "Online einschalten");
		p("consent.local", "Local only", "Nur lokal");
		p("consent.link", "Privacy", "Datenschutz");
		// --- Abwechslung (Phase 16): weitere Formulierungen je Fall. Die erste bleibt die alte; Tests und Benches sehen nur sie
		// (vary aus), die Oberfläche wechselt reihum (vary an). Gleiche Platzhalter in gleicher Reihenfolge.
		alt("greet.hi", new String[] {"Hey! Shards, goals, fusions – I'm on it. Try for example:",
				"Hello! Ask me about attribute shards, goals or your plan. For example:"}, new String[] {
				"Hey! Shards, Ziele, Fusionen – da bin ich dabei. Probier zum Beispiel:",
				"Hallo! Frag mich nach Attribute-Shards, Zielen oder deinem Plan. Zum Beispiel:"});
		alt("thanks", new String[] {"Gladly! I'm here if you need more.", "Any time – just ask."},
				new String[] {"Gerne doch! Ich bin da, wenn du mehr brauchst.", "Jederzeit – frag einfach."});
		alt("ack", new String[] {"Got it.", "Okay."}, new String[] {"Verstanden.", "Okay."});
		alt("unknown.friendly", new String[] {"That's outside my area – but shards, goals and your plan I know well."},
				new String[] {"Da bin ich raus – aber bei Shards, Zielen und deinem Plan helfe ich gern."});
		alt("help.try", new String[] {"For example:"}, new String[] {"Zum Beispiel:"});
		alt("back.toShards", new String[] {"Shall we get back to shards? For example:"}, new String[] {"Wollen wir zurück zu den Shards? Zum Beispiel:"});
		alt("where.title", new String[] {"You'll find %s here:", "%s turns up here:"}, new String[] {"Hier findest du %s:", "%s gibt es hier:"});
		alt("where.alsoFused", new String[] {"You can also fuse it."}, new String[] {"Fusionieren geht auch."});
		alt("where.fusionOnly", new String[] {"You won't find %s anywhere – it only comes from fusion."},
				new String[] {"%s gibt es nirgends zu finden – nur durch Fusion."});
		alt("how.missing", new String[] {"Still missing: %s."}, new String[] {"Noch fehlt: %s."});
		alt("next.title", new String[] {"Up next:", "Here's what's next:"}, new String[] {"Als Nächstes:", "So geht's weiter:"});
		alt("next.done", new String[] {"All done – your goals are reached."}, new String[] {"Alles erledigt – deine Ziele sind erreicht."});
		alt("now.title", new String[] {"Possible right now:"}, new String[] {"Jetzt schon möglich:"});
		alt("now.nothing", new String[] {"Right now there's nothing to syphon or fuse."},
				new String[] {"Im Moment lässt sich nichts syphonen oder fusionieren."});
		alt("plan.noGoals", new String[] {"No goals in your plan yet. Name one, e.g. \"max hunter fortune\"."},
				new String[] {"Noch keine Ziele im Plan. Sag mir eins, z. B. \"max hunter fortune\"."});
		alt("stock.enough", new String[] {"That's enough for level 10 – go syphon them."}, new String[] {"Das reicht für Level 10 – ab zum Syphonen."});
		alt("stock.more", new String[] {"Level 10 needs %s more."}, new String[] {"Für Level 10 fehlen noch %s."});
		alt("dym.title", new String[] {"Not quite sure what you mean. One of these?"}, new String[] {"Nicht ganz klar, was du meinst. Eins davon?"});
		alt("ask.which", new String[] {"Which shard is it?"}, new String[] {"Welcher Shard ist gemeint?"});
		alt("search.none", new String[] {"I found no shard for \"%s\"."}, new String[] {"Zu \"%s\" finde ich keinen Shard."});
		alt("missing.none", new String[] {"Nothing missing – everything is at level 10."}, new String[] {"Nichts fehlt – alles ist auf Level 10."});
		alt("goal.stat", new String[] {"New goal: %s – %s shards give it."}, new String[] {"Neues Ziel: %s – das geben %s Shards."});
		alt("goal.amount", new String[] {"Goal: %s × %s in stock (you have %s)."}, new String[] {"Ziel: %s × %s im Bestand (du hast %s)."});
		alt("givers.title", new String[] {"%s shards give %s; best value per effort first:"},
				new String[] {"Es gibt %s Shards für %s – bestes Verhältnis zuerst:"});
		alt("why.ok", new String[] {"Good news: %s is reachable with your playstyle."},
				new String[] {"Gute Nachricht: %s ist mit deinem Playstyle erreichbar."});
		alt("combine.none", new String[] {"%s and %s don't make anything together."}, new String[] {"Aus %s und %s wird leider nichts."});
		alt("traps.none", new String[] {"As far as I have read, no trap is out."}, new String[] {"Laut dem, was ich gelesen habe, steht keine Falle."});
		alt("rate.none", new String[] {"Nothing caught this session yet. I count the shards the chat reader sees."},
				new String[] {"Diese Sitzung noch nichts gefangen. Ich zähle die Shards, die der Chat-Leser sieht."});
	}

	private Texts() {}

	/** Text in der Sprache des aktuellen Threads. */
	public static String t(String key, Object... args) {
		return t(CURRENT.get(), key, args);
	}

	public static String t(Lang l, String key, Object... args) {
		String[] v = T.get(key);
		if (v == null) throw new IllegalArgumentException("no text for " + key);
		int li = l == Lang.DE ? 1 : 0;
		String pat = v[li];
		if (vary) {
			String[][] a = ALT.get(key);
			if (a != null) pat = a[li][Math.floorMod(TURN.computeIfAbsent(key, k -> new AtomicInteger()).getAndIncrement(), a[li].length)];
		}
		return args.length == 0 ? pat : String.format(Locale.ROOT, pat, args);
	}

	/** Abwechslung an (Oberfläche) oder aus (Tests, Benches). */
	public static void vary(boolean on) {
		vary = on;
	}

	/** Für Tests: Schlüssel mit weiteren Formulierungen. */
	static Set<String> varied() {
		return Collections.unmodifiableSet(ALT.keySet());
	}

	/** Für Tests: alle Formulierungen ([0] englisch, [1] deutsch). */
	static String[][] alternatives(String key) {
		String[][] a = ALT.get(key);
		return a == null ? null : new String[][] {a[0].clone(), a[1].clone()};
	}

	/** Für Tests: wieder bei der ersten Formulierung anfangen. */
	static void resetTurns() {
		TURN.clear();
	}

	public static Lang lang() {
		return CURRENT.get();
	}

	/** {@code s} in Sprache {@code l} ausführen (gilt für diesen Thread). */
	public static <R> R in(Lang l, Supplier<R> s) {
		Lang old = CURRENT.get();
		CURRENT.set(l == null ? Lang.EN : l);
		try {
			return s.get();
		} finally {
			CURRENT.set(old);
		}
	}

	/** Für Tests: alle Schlüssel und Rohtexte. */
	static Set<String> keys() {
		return Collections.unmodifiableSet(T.keySet());
	}

	static String[] raw(String key) {
		return T.get(key).clone();
	}
}
