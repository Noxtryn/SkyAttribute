# Shard-Daten

Alles Spätere (Lexikon, Fusion-Rechner, Planer, HUD) liest nur aus diesen Daten (`dev.skyattribute.data`).

## Quellen

| Quelle | Lizenz | Dateien | Stand |
|---|---|---|---|
| [NotEnoughUpdates-REPO](https://github.com/NotEnoughUpdates/NotEnoughUpdates-REPO) | MIT (Moulberry) | `constants/attribute_shards.json`, `items/<internalName>.json` (325) | Commit `7c85c1b`, 2026-11-28 |
| [SkyShards](https://github.com/Campionnn/SkyShards) | MIT (Campion) | `public/fusion-properties.json`, `public/fusion-data.json`, `src/desc.json`, `public/rates.json` | Commit `37d4c92`, 2026-11-03 |

Rohdateien liegen unverändert unter `data-src/` (mit `LICENSE` je Quelle und `data-src/SOURCES.md`).
In der Jar liegen neben den Daten `LICENSE-NEU-REPO.txt` und `LICENSE-SkyShards.txt`; About nennt beide Quellen.

**Herkunft der Fusionsdaten nicht ganz geklärt:** SkyShards erzeugt seine Fusionsliste aus einer Seite des
Hypixel-Wikis (CC BY-NC-SA 3.0). Der Nutzer hat entschieden, die Daten trotzdem mit MIT-Lizenz und sichtbarer
Quellenangabe zu bündeln. Texte aus dem Wiki übernimmt SkyAttribute nicht selbst.

**Einziger Netzwerkzugriff:** Die Kopf-Skins der Shards lädt Minecraft selbst von Mojangs Textur-Server
(`textures.minecraft.net`), wenn ein Shard-Symbol das erste Mal gezeichnet wird. SkyAttribute lädt sonst nichts.

## Erneuern (z. B. nach einem Spiel-Update)

1. Neue Commits der beiden Repos in `data-src/SOURCES.md` und in `tools/build_data.py` (`SOURCES`) eintragen.
2. Die Dateien von dort unter denselben Pfaden nach `data-src/` laden (siehe SOURCES.md).
3. `python -I tools/build_data.py` ausführen. Es prüft das Format jeder Quelle und bricht mit klarer Meldung ab,
   wenn sich etwas geändert hat. Bericht: `build/data-report.txt` (Stats, Fundorte ohne Insel, Warnungen).
4. `gradlew build` – die Tests prüfen die Daten (Zahl der Shards im Test anpassen, wenn neue dazukommen).

## Format in der Jar (`assets/skyattribute/data/`)

- `shards.json.gz`: `format` (1), `generated` (Datum), `sources` (Name, Lizenz, Adresse, Commit, Datum), `levels`
  (Shards je Level und Seltenheit), `syphon` (Hunting-Level), `shards` (Liste; Position = Index).
- `recipes.bin.gz`: `"SKAR"` | u16 Version | u16 Zahl Shards | u32 Zahl Rezepte | je Ergebnis-Index: u32 k, dann k mal
  (u8 Menge, u16 Eingabe A, u16 Eingabe B). Rezepte verweisen nur auf Indizes.

## Felder je Shard

| Feld | Quelle | Bedeutung |
|---|---|---|
| `id` | NEU `shardId` | Hauptschlüssel (C1, U8, R6, E63, L29) |
| `name`, `bazaar`, `internal` | NEU | Anzeigename, Bazaar-ID, Item-ID |
| `attrKey` | NEU-Item, NBT `attributes:{key:1}` | Attribut-Schlüssel (`nature_elemental`) |
| `attrName` | NEU `abilityName` | Attribut-Name |
| `rarity`, `category` | NEU (`alignment`), mit SkyShards abgeglichen | Seltenheit, Kategorie |
| `families` | NEU ∪ SkyShards | Familien (24 Abweichungen, siehe unten) |
| `skill` | SkyShards `fusion-data.shards[].type` | Hunting, Combat, Global, Fishing, … |
| `texture` | NEU-Item `nbttag` | `SKULL` (Skin-Base64 + SkullOwner-UUID) oder `ITEM` (Item-Modell) |
| `wiki` | NEU-Item `info` | Wiki-Adresse |
| `fuseAmount`, `fusionObtainable`, `chameleon`, `idResult`, `chameleonResults`, `input1`, `input2`, `recipeType` | SkyShards `fusion-properties.json` | Fusion-Eigenschaften (Ergebnisse als Index) |
| `consumed` | NEU `unconsumable_attributes` | false nur für Chameleon |
| `effectText`, `effects` | SkyShards `desc.json` | Effekt als Text und strukturiert |
| `sources` | SkyShards `desc.json` `how_to_hunt` | Fundorte strukturiert |
| `rate` | SkyShards `rates.json` | geschätzte Fangrate der Seite (Einheit unklar, nur Anzeige) |

## Effekte

Jeder Bereich `{min–max}` in der Beschreibung wird ein Effekt. **STAT** (150 Effekte, 49 verschiedene Stats): nach dem
Bereich folgt ein farbiges Wort mit Stat-Symbol davor (z. B. ` Hunting Fortune`); mehrteilige Namen in derselben
Farbe werden zusammengefügt, Bedingung = Rest des Satzes bis zum nächsten Bereich ("towards COMMON Attributes",
"while on Foraging Islands"). **TEXT** (177 Effekte): kein Stat-Symbol, oder der Satz beginnt mit "Your …" (gilt für
Pet, Black Hole, Attribute usw.); dann Stat = Attribut-Name, Bedingung = ganzer Satz. Die Seiten zeigen den Satz.
Handkorrekturen in `tools/overrides.json` (R7, E63, E66, L10, L22, R77, U91), jeweils mit Grund.
Hinweis: Der Stat heißt in den Daten "Hunting Fortune" (nicht "Hunter Fortune").

## Fundorte

Stichwort-Tabelle in `tools/build_data.py` (`KIND_RULES`) bestimmt die Art: HUNT (Lasso, Pocket Black Hole,
Fishing Net, Critter Capsule, Atominizer, "Hunted in", Floor Drop), TRAP, FISHING, CHARM, BOSS (Kuudra, Slayer,
Arachne, Dragons …), SHOP, TREE_GIFT (auch Honeycomb), CRAFTING (auch Collection-Freischaltung), DUNGEON, FUSION, OTHER.
Ort/Tier → Insel aus `tools/locations.json`; zusätzliche Fundorte von Hand in `tools/overrides.json` (`sources`).

## Inseln (seit Phase 4)

`tools/locations.json` ordnet Orte, Tiere (exakter Name; `match: suffix/prefix` für Varianten wie "Exalted Harpy"),
NPCs (Shops), Bäume (Tree Gifts, Honeycomb) und Zeilen-Regeln einer Insel zu. Jeder Eintrag hat eine Herkunft
`origin`: **game line** (steht so in der Zeile), **planner** (vom Planer aus der Insel-Erkennung von SkyGlass
bestätigt), **wiki fact** (Fakt aus hypixelskyblock.minecraft.wiki nachgeschlagen, mit Adresse; es werden keine
Texte übernommen) oder **assumed** (Annahme). Nur `assumed` gilt als unsicher und erscheint in der Mod mit "?".
Fundorte ohne Insel erben die Insel eines anderen Fundorts desselben Shards, wenn es genau eine gibt (assumed).
Pseudo-Insel **Anywhere**: kein fester Ort (Bits Shop, Chocolate Shop, Crafting/Collections, Meeres-Kreaturen in jedem
Wasser, Slayer-Bosse). Eigene Inseln laut Planer: Torrhus Canyon, Lotus Atoll, Backwater Bayou, Critter Safari.

Stand: 459 von 460 Fundorten (ohne Fusion) haben eine Insel (99,8 %): wiki fact 157, planner 115, game line 45,
assumed 142. Alle 245 direkt erhältlichen Shards haben mindestens eine Insel. Offen: "Catch with Lasso" bei XYZ (E34).

## Aktivitäten, Bedingungen, Regionen (seit Phase 5)

- `activity` je Fundort (für den Playstyle): DUNGEON (Catacombs, Dungeon-Gegner), KUUDRA, SLAYER (Slayer-Bosse,
  Sycophant), DIANA (Mythological, Bedingung "only while Diana is mayor"), RIFT, FISHING (Angel-Fundorte,
  Meeres-Kreaturen); sonst keine. Quelle: `group` in `tools/locations.json` bzw. Art/Insel.
- Slayer-Zeile "Tier IV/V Slayer Bosses …" wird in fünf Fundorte aufgeteilt (Revenant → Hub, Tarantula → Spider's
  Den, Sven → The Park, Voidgloom → The End, Inferno → Crimson Isle; Riftstalker ausgenommen).
- `regions` (oben in shards.json): Name, Elterninsel, Stichwörter. Erkennung im Spiel: "Area:"-Zeile der Tab-Liste oder
  Ortszeile im Scoreboard enthält ein Stichwort; Torrhus Canyon ("torrhus") und Critter Safari ("safari") gewinnen vor
  Galatea (`data.Region.detect`). Genaue Namen klären die Dumps.
- `syphonable` (früher `consumed`): NEU `unconsumable_attributes` = kann nicht gesyphont werden (nur Chameleon).
  ANNAHME: Bei der Fusion wird jeder Shard verbraucht, Chameleon eine Einheit je Fusion.

Stand: 464 von 464 Fundorten mit Insel (planner 230, wiki fact 154, game line 45, assumed 35).

## Annahmen und Ungeprüftes

- **Effekt-Wert je Level = Level × Wert auf Level 1** (Scaling LINEAR). Passt zu allen Bereichen der Quelle
  (Level 10 = 10 × Level 1), wird später am Attribute Menu geprüft. Ausnahmen E66 und L10 (Wert sinkt mit dem Level):
  zwischen Level 1 und 10 linear angenommen.
- **Inseln mit origin `assumed`** (142 Fundorte) sind Annahmen: vor allem Gegner aus Spielwissen (Crimson Isle, The End,
  Garden-Pests, Diana-Gegner → Hub, Kuudra), Tomb Floodway → Galatea, geerbte Inseln (15) und Anywhere für Slayer,
  Star Bait, Atominizer. Liste offener Fundorte: `build/data-report.txt`.
- Bei "Catch with …" und "Hunted in …" ist das Tier als der gleichnamige Shard angenommen.
- Familien: NEU und SkyShards weichen bei 24 Shards ab (vor allem "Elusive" nur bei NEU, "Serpent"/"Scaled"/
  "Amphibian" nur bei SkyShards). Gespeichert wird die Vereinigung.
- Syphon-Level je Seltenheit (0/5/10/15/20) stammt vom Planer, nicht aus einer Quelle.
- 7 Shards haben keinen Kopf, sondern ein Item-Modell (z. B. `minecraft:sea_lantern`); sie werden als Item gezeichnet.
- `rate` (SkyShards) hat keine dokumentierte Einheit; nicht für Rechnungen verwenden.
- **Hunter Fortune** (Planer-Antwort, Annahme) gilt nur für Shards aus Hunting, Fallen (Traps), Netz und Charm – nicht
  für Shops, Crafting, Tree Gifts, Boss-/Slayer-/Dungeon-/Kuudra-Beute (`Planner.huntFortuneApplies`).
- **Pure Reptile** (Planer-Antwort, Annahme): Chance = Effekt-Wert aus den Daten (2 % je Level) × mein Level im Bestand;
  gilt für Fusionen mit Reptil-Zutat (auch Chameleon). Im Plan als Erwartungswert (`Planner.pureReptileChance`).

## Profil lesen (Phase 8): Annahmen der Leser

Keine Dumps vorhanden: alle Hypixel-Formate außer der NEU-Lore sind Annahmen. Jeder Leser probiert mehrere Muster und
sagt, wie sicher er ist (HIGH/MEDIUM/LOW). Gespeichert wird ab MEDIUM; Unverstandenes geht einmal je Format nach
`config/skyattribute/learn/` (ohne Spielernamen, höchstens 200 Dateien à 16 KB). Code: `dev.skyattribute.read`.

- **Shard-Item** (`ShardItemReader`): 1. letzte Lore-Zeile „RARE FOREST SHARD (ID R34)“ (Format laut NEU-REPO, HIGH);
  2. Item-Daten `attributes: {schlüssel: level}` oben oder unter `ExtraAttributes` (HIGH); 3. Name „<Shard> Shard“
  (MEDIUM); 4. erste Lore-Zeile „<Attribut> <römisches Level>“ (MEDIUM). Level aus Item-Daten, sonst aus Zeile 1.
- **Anzahl**: Lore-Zeile „Owned/Amount/You have/Stored/Quantity/Count: N“ > Name „64x …“ / „… x64“ / „… (64)“ > Stapelgröße.
- **Menütitel**: „Attribute(s)/Attribute Menu“, „Hunting Box“/„Shard Box“, „Slayer“, „Skills/Your Skills“. Seite aus
  „(2/7)“ im Titel oder aus „Next Page“ mit „Page 3“.
- **Attribute Menu an/aus**: „Click to disable“ = an, „Click to enable“ = aus, sonst „Enabled/Disabled/Active“.
- **Slayer-Menü**: Bossname (Revenant/Tarantula/Sven/Voidgloom/Inferno/Riftstalker oder Zombie …) + „LVL n“/„Level n“.
- **Skill-Menü**: Item-Name „Hunting XXV“ oder „Hunting 25“.
- **Chat** (alle MEDIUM, Wortlaut unbekannt): gefangen („caught/captured/trapped/netted/charmed/lassoed … <Shard> Shard“,
  „+3 <Shard> Shards“, „<Shard> Shard x2“), fusioniert („fused … into <Shard> Shard“, „FUSION! …“), gesyphont
  („syphoned … <Shard> Shard … level N“). Andere Zeilen mit shard/syphon/fusion → learn. **Spieler-Chat** (Gilde, Party,
  Offiziere, Co-op, Privat, Allgemein mit Level oder Rang, `ChatReader.PLAYER_CHAT`) wird nie gelesen und nie gelernt
  (seit 0.11.0; vorher landete eine Gildenchat-Zeile mit Shard-Wort im learn-Ordner).
- **Tab-Liste/Scoreboard**: „Profile: <Name>“, „Area:/Island: <Insel>“, Scoreboard-Zeile mit ⏣, „SB Level/SkyBlock Level“,
  „<Skill> <Level>“ (nicht vor „Fortune/Wisdom/Speed“), „Hunter/Hunting Fortune: N“, „<Boss> … LVL N“.
- **Bestand**: Hunting-Box-Anzahl ohne Inventar; Shards als Item im Inventar zählen dazu. Ein Hunting-Box-Durchgang
  zählt Seiten 15 Minuten lang zusammen. Nicht gesehene Shards werden nicht auf 0 gesetzt.
- **Profil**: Ohne erkanntes Profil wird nichts geschrieben. Der alte Bestand „default“ geht einmal an das erste erkannte Profil.
- **Befehl „Open Hunting Box“**: `/huntingbox` (nicht geprüft).

## Erste echte Hypixel-Daten (learn-Ordner, Phase 10)

Aus 35 Lern-Dateien (Sitzung am 2026-11-28, 0.8.0) bestätigt bzw. nachgeschärft:
- **Hunting Box**: Titel "Hunting Box" (bei einer Seite ohne Seitenzahl). Item-Name = Shard-Name ohne "Shard" ("Verdant"),
  Lore: Familie, Beschreibung, "<Attribut> <römisches Level> (<Skill>)", Effekt, "Owned: 6 Shards", "Attribute Maxed!",
  ID-Zeile "COMMON WATER SHARD (ID C11)". Kopf-Item "Hunting Box" mit "Shards: N". Bestätigt: Anzahl über "Owned:",
  Erkennung über die ID-Zeile. Neu: Level aus der Attribut-Zeile bzw. "Attribute Maxed!" (= 10).
- **Attribute Menu**: Titel "(1/12) Attribute Menu" (12 Seiten). Item-Name "<Attribut> <römisch>" (gesperrt ohne Zahl), Lore
  "Source: Phanpyre Shard (C4)", "Rarity: COMMON", "Enabled: Yes/No", "Attribute Level: 8" bzw. "10 (MAX!)", gesperrt
  "Syphon 1 shard to unlock!". Kopf-Item "Attributes Found: x/324", "Attributes Maxed: y/324". Vorher las der Leser 0
  Attribute (Format unbekannt), jetzt alle; gesperrt = bekanntes Level 0. Erreichbar über die Truhe oben in der Hunting Box
  (laut Wiki kein Befehl).
- **Tab-Liste**: Widgets "Area: …", "Profile: … ♲", "SB Level: [N] …", "Skills: … Hunting N: x%", "Stats: …" – passt zu
  den Mustern; Profil, SkyBlock-Level und alle 12 Skills wurden gelesen. Die eine Tab-Lerndatei entstand direkt nach dem
  Betreten (Liste noch leer); jetzt erst nach 60 s ohne Profil. Sie enthielt Namen anderer Spieler: Lern-Dateien entfernen
  jetzt auch Namen hinter "[Level]"/Rang.
- **Chat**: 8 Fänge gezählt (z. B. Stingray) – das Fang-Muster passt.
- **Stats-Menü** "Stats & Equipment": Zeilen " Mining Fortune N" (ohne Doppelpunkt). Hunter Fortune stand in den 30
  gelesenen Slots nicht; Muster " Hunter Fortune N" ist Annahme. Ausrüstung schreibt "Hunting Fortune: +N" (zählt nicht).
- Werkzeuge (Lasso, Netz) erwähnen "Forest/Water Shards": gelten nicht mehr als unklare Shards (füllten den learn-Ordner).
- **Annahme bleibt**: Shards als Item im Inventar zählt die Hunting Box nicht mit (laut Wiki schickt man sie per Rechtsklick hinein).
- **Nachtrag (93 Dateien, später am selben Tag)**: Hunting Box auch mit Seiten („(1/2) Hunting Box“); das Kopf-Item sagt
  „Click to swap to the Attribute Menu!“ (so erreicht man das Attribute Menu). „Mass Syphon“ (aus der Box) listet
  „Shards to Syphon: - 2x <Name> Shard … and N more…“; danach kommt im Chat „You used Syphon on N Shards!“ ohne Namen:
  keine Bestandsänderung aus dieser Zeile, die Box wird danach ohnehin neu gelesen. Ebenso ohne Bestand: „You placed a
  Trap near a Shard location! (x/5 Hunting Traps placed)“, NPC-Sätze, „<Name> Shard Recipe“ (kein Lern-Fall mehr).
- „Attribute Menu Milestones“ (über David's Cloak) ist kein Attribute Menu (wurde vorher so erkannt, ohne Folgen).
- „Stats & Equipment“ zeigt Hunter Fortune in der Übersicht nicht (Miscellaneous nennt nur „Tracking“): Hunter Fortune
  kommt weiter aus der Tab-Liste oder von Hand; das Menü schreibt keine Lern-Dateien mehr.
- NPC-Läden (Miria's Shop, Agatha's Shop) verkaufen Shards: zählen nie zum Bestand. Fremde Menüs mit Shard-Items
  (Läden, Hunting Toolkit, Ender Chest …) merkt die Mod nur noch einmal je Titel. Offen: Shard-Items in Ender Chest oder
  Rucksäcken zählen nicht zum Bestand.

## Gemessene Rate (Phase 10)

`hud.RateMeter`: Shards pro Stunde je Shard aus Chat-Fängen, nur während man sammelt: die Uhr läuft von Fang zu Fang
desselben Shards, Lücken über 15 min und ein Regionswechsel zählen nicht, der erste Fang eines Abschnitts startet nur die
Uhr. Gilt als gemessen ab 3 Shards und 2 min aktiver Zeit. Gespeichert je SkyBlock-Profil (skyblock/<profil>.json "rates"),
im Planer als "measured" (vor der Schätzung, nach einer eigenen Rate von Hand), auf zwei Stellen gerundet.

## Lager, Hunter Fortune, Fusion Machine (Phase 11)

- **Lager** (`read.StorageKey`): "Ender Chest (2/9)" = Seite 2, Titel mit "Backpack" und Zahl = Rucksack-Slot (ANNAHME:
  "Jumbo Backpack (Slot #3)"), "Personal Vault", Truhen ("Chest", "Large Chest", "Barrel") nur mit der zuletzt angeklickten
  Position (große Truhe: Nachbar-Hälfte wird vergessen). Inhalt je Lager ersetzt (auch "jetzt leer"); Shard-Items zählen
  zum Bestand, Herkunft "Ender Chest page 2". Nur diese Titel: Läden und alles andere zählen nie.
- **Hunter Fortune**: aus jedem Menü (Item-Name oder Lore "Hunter Fortune 145" / "Hunter Fortune: 145", ohne "+") und aus
  dem Tab-Widget; Herkunft und Zeit in skyblock/<profil>.json. Ungelesen rechnet der Planer nur mit den Attributen und sagt das.
- **Fusion Machine**: Menü noch unbekannt. Titel mit "fusion"/"fuse" gelten als Maschine; der Leser schätzt den Zustand
  ("selected", "result", "Confirm/Fuse"), gilt aber nie als sicher. Jede neue Form landet mit allen Slots im learn-Ordner
  (fusion-*.txt). Abweichungen zwischen Maschine und Daten (Ergebnis, Menge, Verbrauch) landen als fusiondata-*.txt.
- **Fusion im Chat**: Wortlaut weiter Annahme ("fused … into …"); erkannte Fusionen verbuchen Verbrauch und Ergebnis.
- **Echtes Menü** (learn-Ordner, 28.11.2026 23:41–23:42, mit 0.11.0; nur Namen und Slot-Nummern übernommen):
  - "Fusion Box" (6 Reihen, erste Zutat wählen): 4 Info-Item "Fusion Box" (Lore endet mit "Shards: N"); Shards in 10–16,
    19–25, 28–34, 37–43, Lore mit "Hunting Box: N" (Anzahl in der Box), "Required to fuse: N", "<RARITY> <ART> SHARD (ID C11)",
    "Click to fuse N!"; unten 46 Search, 49 Close, 50 Sort, 51 Smart Fusions, 52 Mass Syphon.
  - "Shard Fusion" (erste Zutat gewählt): 10 erste Zutat, 11 "Combine Shards", 12 "Second Shard" (Platzhalter), 14–16
    "Result Fusion" (Platzhalter für 1–3 Ergebnisse); Kandidaten 28–34, 37–43 mit "Click to select!", 27 "Previous Page",
    35 "Next Page", 48 "Go Back", 49 Close, 50 Sort.
  - Fehlt noch: zweite Zutat gewählt, Ergebnisse sichtbar, Bestätigen. Der Leser hält beide Formen für ungeprüft (nur Text).
  - Nebenbei: "Hunting Box: N" im Lore ist die Anzahl je Shard (möglicher Bestand-Leser), "Required to fuse: N" die Menge je
    Fusion (Abgleich mit den Daten).


## Führung (Phase 12): Orte, Mob-Namen, gelernte Stellen

- **Orte:** `data/places.json.gz` aus den Insel-Karten des SkyHanni-REPO (`tools/build_places.py`): benannte Punkte mit den Tags
  area, small_area, npc, poi, grind_mobs, warp und Mob-Tags (z. B. "hideonleaf"), höchstens 24 Punkte je Ort. Zuordnung zu einem
  Shard über Ort, NPC und Mob seiner Fundorte auf der Insel, sonst über den Shard-Namen. Ergebnis: 89 von 229 Shards mit
  Insel-Fundort haben eine Stelle aus den Karten, 140 nicht (Fundort ohne Ortsnamen oder Name nicht in der Karte).
- **Mob-Namen:** vom Namensschild (Rüstungsständer über dem Mob): "[Lv1] … Phanpyre 200/200❤" → "Phanpyre"; Haustiere
  ("[Lv100] Golden Dragon", ohne ❤) zählen nicht. Mob → Shard aus `Source.mob` (auch "A or B") und dem Shard-Namen; Mehrzahl-s
  wird ignoriert. ANNAHME: Auf Hypixel trägt jeder Jagd-Mob ein solches Schild (bei Critters ohne Lebenspunkte prüfen).
- **Gelernte Stellen:** je Shard und Insel höchstens 5, nahe Punkte (12 Blöcke) zusammengefasst; gespeichert je SkyBlock-Profil in
  `guide/<profil>.json`, nur Koordinaten und Zähler.

## Jäger-Werkzeuge (Phase 14): Fallen, Milestones, Fänge

*(Stand Phase 14. Phase 15 ersetzt das Tab-Widget (Punkt 1), das Einsammeln (Punkt 5) und die Box-Zeile: Abschnitt „Fallen-Zeilen (Phase 15)“ unten.)*

**Echt gesehen** (learn-Ordner der Nebula-Instanz, 28.11.2026):

- **Chat, Falle platziert:** `You placed a Trap near a Shard location! (1/5 Hunting Traps placed)`, mit Farben
  `§aYou placed a Trap near a Shard location! §8(§b1§7/§b5 §7Hunting Traps placed§8)`. Die Zahlen: so viele liegen jetzt / so viele dürfen liegen.
- **Hunting Toolkit** (Titel `Hunting Toolkit`): eine **platzierte** Falle ist das Item „Large Huntrap“ mit der Lore `Huntrap #1`,
  Leerzeile, `Click on your tool to put it back in` / `your toolkit!`, Leerzeile, `Right-click to remove from toolkit!` (Slots 20 und 21
  waren #1 und #2). Eine **freie** Falle ist ebenfalls „Large Huntrap“, Item-ID `RETIA_ROBUSTA` (im Widget-Menü steht `RETIA_BASICA`),
  Lore `Hunting Tool`, `Ability: Retentio RIGHT CLICK`, …, `RARE TRAP` (Slots 23 und 24). Im selben Menü: Sharpened Huntaxe - Dominus,
  Small Pocket Black Hole, Entangler Lasso, Basic Fishing Net.
- **David's Cloak** (Titel `David's Cloak`): sieben Items in den Slots 19 bis 25, je „<Name> Milestones“: Attribute Menu, Attribute
  Stacks, Combat Hunts, Fishing Hunts, Forest Hunts, Trap Hunts, Salt Hunts. Lore: Beschreibung, dann entweder `Progress to Milestone
  XXVII: 88.9%` und in der nächsten Zeile `2,666/3k`, oder `Max level reached!`, zuletzt `Click to view!`. Gesehen: Attribute Menu,
  Combat, Fishing, Forest = Max; Attribute Stacks → XXVII, 2,666/3k (88.9 %); Trap Hunts → XXVI, 75/80 (93.8 %); Salt Hunts → XXIX,
  456/475 (96 %). Das Untermenü „Attribute Menu Milestones“ listet die Stufen mit ihren Belohnungen (nicht gelesen).
- **Tab-Widget:** Im Menü „Widgets on <Insel>“ gibt es „✔ Shard Traps Widget – Shows your active Shard Traps.“ (an/aus). **Was das Widget
  in der Tab-Liste schreibt, wurde nicht gesehen.**
- **Chat, Hunting Box:** `You sent a Salmon Shard to your Hunting Box.` und `You sent 2 Piranha Shards to your Hunting Box.`
  Die Mod zählt sie **nicht** als Fang (unklar, ob sie zu einer Fangzeile noch dazukommen; sonst würde doppelt gezählt).

**Nicht gesehen, als Annahme gebaut** (im Code in `hunt/TrapReader`, `hunt/TrapBook` markiert; jeder unklare Fall geht in den learn-Ordner):

1. **Tab-Widget „Shard Traps“.** Kopfzeile `Shard Traps` (auch `(2/5)` oder `:`), darunter eine Zeile je Falle (`#1: 5m 10s`,
   `Trap #2 - Full!`) oder nur `Full Traps: #1, #3` (so liest SkyGlass). Der Block endet bei einer Leerzeile, einem anderen Widget
   („Salts:“) oder einer Spielerzeile. „Voll“ gilt **nur** bei den Wörtern *full* oder *ready to collect/pick up/empty/claim* (nicht
   „not full“, „almost full“). Eine Restzeit wird nur gezeigt, wenn der Tab sie schreibt (`5m 10s`, `1h 5m`, `04:30`). Der ganze
   Block geht einmal je Form in den learn-Ordner (`tab-…`).
2. **Eine volle Falle im Toolkit:** dieselben Wörter; „leer“ wie bei SkyGlass (`Empty`, `Status: Empty`, `Caught: Nothing`). Jede
   Zeile einer platzierten Falle über den bekannten Schluss hinaus geht in den learn-Ordner (`menu-…`), damit der echte Wortlaut
   ankommt. Das Toolkit stuft **nie** eine als voll gemeldete Falle zurück, außer es sagt ausdrücklich „leer“.
3. **Nummern.** Platziert die Falle per Chat, bekommt sie die kleinste freie Nummer (geschätzt, `numberKnown=false`). Toolkit und Tab
   nennen die echte Nummer; die älteste geschätzte Falle bekommt sie (Stelle und Zeit bleiben). Das Toolkit ist verbindlich für „welche
   Nummern liegen“: was dort nicht steht, ist eingesammelt.
4. **„(k/5)“ im Chat** zählt die liegenden Fallen. Kennt das Buch mehr, sind die überzähligen eingesammelt (volle zuerst, dann die ältesten).
5. **Eingesammelt** wird nirgends aus dem Chat gelesen (keine Zeile gesehen): nur über Toolkit oder Tab (Zeile je Falle ohne diese
   Falle, auf derselben Insel) oder über „(k/5)“. Unbekannte Chatzeilen mit „Trap“/„Huntrap“ gehen in den learn-Ordner (nie
   Spieler-Chat, nie NPC).
6. **Insel einer Falle** = oberste Region zum Ort bei Tab und Scoreboard („Torrhus Canyon“ → „Galatea“). Eine Falle, die nur das Toolkit
   kennt, hat keine Insel; sie steht auf der Seite „Profile“ und in „Next steps“, aber in keinem HUD, bis der Tab sie auf einer Insel
   nennt. Der Tab entfernt nie eine Falle auf einer anderen oder unbekannten Insel.
7. **Stelle** = Block des Spielers beim Eintreffen der Chatzeile. Erscheint binnen vier Sekunden im Umkreis von sechs Blöcken ein neues
   Objekt (Rüstungsständer, Display; kein Spieler, Item, Geschoss, Mob), gilt dessen Stelle (`read/TrapWatch`); was gefunden wurde
   (oder dass nichts kam), steht einmal je Objektart im learn-Ordner (`trap-object-…`). Annahme: die Falle ist ein Objekt.
8. **David's Cloak**: die Zeilenform oben. Kein Eintrag mit „Milestones“ im Namen, der keine der beiden Formen hat, wird gelesen;
   sein Text geht in den learn-Ordner. **Keine Vorhersage** („dein Plan bringt Attribute Stacks auf XXVII“): wie das Spiel „Attribute
   Stacks“ zählt, ist nicht belegt (Entscheidung 48).
9. **Fänge für „Shards pro Stunde“:** die Fangzeilen des SkyHanni-REPO (MIT, auch in SkyGlass gelesen), hier nicht selbst gesehen:
   `CAPTURE! You caught a X and gained a Y Shard!` (auch `… as a reward he gave you 2x Y Shard!`), `CHARM! You charmed the X and
   received 2 Y Shards!`, `LOOT SHARE! You received a Y Shard for assisting …!` / `… from …!`, `You caught x2 Y Shards!`, und die Menge
   hinter dem Namen (`CATCH! You caught a Piranha Shard x2!`). Vorher las die Mod bei „CAPTURE!“ den falschen Namen und bei „x2“ nur 1.

## Fallen-Zeilen (Phase 15)

**Echt gesehen** (learn-Ordner der Nebula-Instanz, 29.11.2026):

- **HUNT-Zeile** (10:29): `HUNT - 4 of your Hunting Traps caught something!`, mit Farben `§6HUNT §e- §a4 §eof your §6Hunting Traps §ecaught something!`.
  Sie nennt nur, **wie viele** Fallen etwas gefangen haben, nicht welche.
- **Tab-Widget „Shard Traps“**: Kopf `Shard Traps:`, darunter je Falle `Trap 1: Empty` (Nummer ohne „#“). Um 06:03 fünf Zeilen (`Trap 1: Empty` …
  `Trap 5: Empty`), um 10:31 (zwei Minuten nach der HUNT-Zeile mit 4) nur `Trap 1: Empty`. **Lesart (Annahme, passt zu beiden):** eine Zeile je
  gestellter Falle; `Empty` = gestellt, noch nichts gefangen. Wie eine volle Falle dort heißt, ist **nicht gesehen**; ein solcher Text lässt den
  Zustand, wie er ist (er setzt nichts zurück) und geht einmal je Form in den learn-Ordner.
- **Box-Zeilen** (03:14): `You sent a Salmon Shard to your Hunting Box.` und `You sent 2 Piranha Shards to your Hunting Box.` Sie sagen nur: n
  Shards sind jetzt in der Box.

**Laut Wiki** (Seite „Huntraps“, Abschnitte „Game Message“ und Werte; nur Fakten, kein Text übernommen; nicht selbst gesehen):

- Zur HUNT-Zeile gehört `[Click here to collect them.]`; ein Klick darauf holt die Shards. **Die Mod klickt sie nie** (auch nicht die
  HUNT-Zeile); sie sagt nur, dass der Klick einsammelt.
- Nach der Zeile mit dem erhaltenen Shard: `You also picked up the trap and it got sent to your Hunting Toolkit!` = eine Falle eingesammelt.
- Platzieren auch in der Form `(#/5 traps placed)` (gesehen: `(1/5 Hunting Traps placed)`); beide werden gelesen.
- Fangzeit je Seltenheit: Common 8–12 h, Uncommon 10–15 h, Rare 12–18 h, Epic 14–21 h, Legendary 16–24 h. Huntrap-Stufen verkürzen sie um
  10 / 20 / 35 / 50 %. Höchstens 5 Fallen. **Die Mod baut daraus keine Restzeit:** welcher Shard in eine Falle geht, ist Zufall.

**Regeln** (im Code in `hunt/TrapReader`, `hunt/TrapBook`, `hunt/BoxSends`, `read/HuntApplier`):

1. **HUNT-Zeile, N voll.** Liegen höchstens N Fallen, sind sie alle voll (fehlen welche im Buch, kommen sie ohne Insel dazu: das Spiel sagt, dass
   es sie gibt; höchstens so viele wie erlaubt). Liegen mehr, bleibt es bei der Zahl (`TrapBook.huntCount`), ohne einzelne Fallen zu raten.
   Die Zahl zählt auf einer Insel, wenn alle Fallen mit bekannter Insel dort liegen („Traps 5/5 · 4 full“). Nächster Schritt dann „Collect 4 full
   traps“ mit dem Hinweis, dass ein Klick auf die HUNT-Zeile einsammelt. Titel „TRAP FULL“ beim Eintreffen (Einstellung wie bisher).
2. **Aufheben-Zeile:** eine Falle ist eingesammelt. Welche, sagt sie nicht: eine volle (die älteste), sonst die älteste liegende. Die HUNT-Zahl
   sinkt um eins. Toolkit und Tab berichtigen später, welche wirklich fehlt.
3. **Tab:** `Trap N: Empty` setzt diese Falle auf „gestellt“ (nicht voll) und nimmt sie aus der HUNT-Zahl; ein Text, den wir nicht kennen,
   lässt den Zustand (eine volle Falle bleibt voll). Volle Wörter (*full*, *ready to collect* …) setzen weiter „voll“. Eine Zeile je Falle gilt
   wie bisher als vollständig für die Insel, auf der man ist.
4. **Box-Zeile:** Verschwinden im selben Moment n dieser Shards aus dem Inventar, ist es ein **Umzug** (die Box bekommt sie, das Gesamt bleibt
   gleich); sonst sind sie **neu** (Box und „Shards pro Stunde“). Das Inventar liest die Mod jede Sekunde; eine Box-Zeile wartet bis 2,5 s
   darauf, solange ein Menü offen ist länger (danach noch 1,5 s). Kommt kurz davor oder danach die Aufheben-Zeile, war es ein **Fang aus einer
   Falle** (zählt zusätzlich als „From traps“ in der Sitzung). Eine Fangzeile desselben Shards (CAPTURE! …) bis 3 s davor gilt als derselbe Fang
   und zählt nicht doppelt (**Annahme**, nicht gesehen). Box-Zeilen sind verstanden (HIGH) und gehen nicht mehr in den learn-Ordner.
5. **„Trap Hunts“:** Fänge aus Fallen zählt nur die Sitzung („From traps“ auf der Seite Profile). Der Milestone „Trap Hunts“ kommt weiter nur aus
   David's Cloak (keine Vorhersage, Entscheidung 48).
6. Die HUNT-Zeile, `[Click here …]` und die Aufheben-Zeile gehen nicht mehr in den learn-Ordner; der Tab-Block nur noch, wenn eine Zeile etwas
   anderes als `Empty` sagt (so kommt der Wortlaut einer vollen Falle an).
