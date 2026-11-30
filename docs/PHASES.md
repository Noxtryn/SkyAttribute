# Phasen

| Phase | Inhalt | Stand |
|------:|--------|-------|
| 1 | Fundament: Projekt, Dashboard-Rahmen, Befehle/Taste, Dump-Werkzeug, Einstellungen | gebaut, Build ok, nicht im Spiel getestet |
| 2 | Design-System, Bausteine, Rahmen, Einstellungen, Galerie | gebaut (v0.2.0), Build ok, nicht im Spiel getestet |
| 3 | Shard-Daten: Bau-Skript, Datenmodell, Laden, Tests, ShardIcon | gebaut (v0.3.0), Build + Tests ok, nicht im Spiel getestet |
| 4 | Lexikon: Seite Shards, Shard-Seite, Navigation, Favoriten, Inseln nachgetragen | gebaut (v0.4.0), Build + Tests ok, nicht im Spiel getestet |
| 5 | Fusion-Rechner: Aufwand, Weg, Bestand von Hand, Playstyle, Seite Fusion | gebaut (v0.5.0), Build + Tests ok, nicht im Spiel getestet |
| 6 | Ziel-Planer, Plan-Profile, My Shards, Home echt | gebaut (v0.6.0), Build + Tests ok, nicht im Spiel getestet |
| 7 | Assistent (Regeln, offline), Werkzeuge mit Changeset/Apply/Undo | gebaut (v0.7.0), Build + Tests ok |
| 7.5 | Selbsttest im Spiel, Mitschnitt | gebaut (v0.7.1) |
| 8 | Selbst testen (runAutotest), Profil lesen, Tätigkeiten | gebaut (v0.8.0), eigener Test sauber |
| 9 | Assistent mit lokalem Sprachmodell (Ollama), Modell-Vergleich | gebaut (v0.9.0), Vergleich + eigener Test |
| 10 | HUD: fehlende Shards der Ziele auf der Insel, gemessene Rate | gebaut (v0.10.0), eigener Test |
| 11 | Fusion-Helfer an der Fusion Machine, Antworten zu Phase 9/10 | gebaut (v0.11.0), eigener Test |
| 12 | folgt per Prompt vom Planer-Claude | offen |

Testliste für alle Phasen: `docs/TESTEN.md`.

## Phase 1 – Fundament (Version 0.1.0)

Gebaut:
- Gradle-Projekt (Wrapper 9.8.2, Loom 1.19-SNAPSHOT, MC 26.2, Loader 0.20.1, Fabric API 0.161.0+26.2, Java 25).
- `/skyattribute` und `/skya` öffnen das Dashboard (im nächsten Tick, damit der Chat es nicht wieder schließt).
- Taste K (Kategorie „SkyAttribute“ in den Steuerungen) öffnet das Dashboard.
- Dashboard-Rahmen mit Platzhaltern (in Phase 2 ersetzt).
- Menü-Dump (seit Phase 2 Strg+Shift+A) → `config/skyattribute/dumps/menu-<titel>-<zeit>.txt`.
- `/skyattribute dump` → `config/skyattribute/dumps/world-<scoreboardtitel>-<zeit>.txt`
  (Sidebar-Zeilen mit Teams, alle Objectives, Tab-Kopf/-Fuß, alle Tab-Einträge; zusätzlich: ob der Server `/skya` kennt).
- `config/skyattribute/settings.json` (tolerant, versioniert).

## Phase 2 – Design-System und Rahmen (Version 0.2.0)

Gebaut:
- `ui`: Maße (4/8/12/16/24, Zeile 24, Radius 10, Abstand 12, Innenabstand 16), Farbrollen, Themes Glass (Standard),
  Midnight, Daylight; Akzent Türkis #40C8E0, acht Farbfelder, eigene Hex-Farbe; Rollen für Status, Seltenheit
  (Common–Legendary) und Kategorie (Forest, Water, Combat).
- Zeichnen: alle Flächen eines Abschnitts in EINEM GUI-Element (`ShapeBatch`); runde Ecken zeilenweise in
  Bildschirmpixeln mit weicher Kante; Schatten als Ringe nur außerhalb der Fläche. 30 eigene 9×9-Symbole, tönbar.
- Eigene Größe (`UiScale`): ganze Bildschirmpixel pro Einheit, größte Stufe, bei der 640×380 + Rand passt;
  Klein/Normal/Groß ±1; wächst bis 960×560; unabhängig von der GUI-Skalierung. Text nur über `Typo`.
- Bewegung: zeitbasierte, kritisch gedämpfte Feder; Effects Off/Minimal/Full.
- Bausteine, Rahmen (Kopfzeile, Seitenleiste, Hauptfenster mit Seitenwechsel, Assistent), Einstellungen
  (Appearance/General/About), Home mit vier Beispiel-Karten, Galerie `/skyattribute ui`.
- Esc schließt (erst Menü/Dialog), Strg+F ins Suchfeld, K schließt wieder.
- Dump-Taste jetzt Strg+Shift+A (SkyGlass nutzt Strg+Shift+D). Absicherung mit `Guard`.

Nicht getestet: alles im Spiel (nur kompiliert).

## Phase 3 – Shard-Daten (Version 0.3.0)

Gebaut:
- `data-src/`: Rohdaten von NEU-REPO und SkyShards (beide MIT) mit LICENSE und SOURCES.md (Commit, Datum).
- `tools/build_data.py` (+ `tools/locations.json`, `tools/overrides.json`): baut `assets/skyattribute/data/`
  (`shards.json.gz`, `recipes.bin.gz`, Lizenztexte), prüft das Format, Bericht in `build/data-report.txt`.
- `dev.skyattribute.data` (ohne Minecraft): `Shard`, `Effect`, `Source`, `Rarity`, `Category`, `Recipes` (beide
  Richtungen), `ShardData` (Indizes nach ID/Name/Bazaar, Stat-, Familien-, Insel-Index, Suche), `ShardDataLoader`,
  `ShardDb` (lädt beim ersten Bedarf im Hintergrund).
- JUnit-Tests (`src/test`), laufen bei `gradlew build`.
- `ShardIcon` (Kopf mit Skin oder Item, Kachel solange die Skin lädt), Galerie-Reihe, Lade-Zustand in der Kopfzeile,
  About mit Quellen und Datum. Vineflower geladen, Minecraft-Quellen über `genSources` lesbar.
- Doku: `docs/DATA.md`.

Nicht getestet: alles im Spiel. Die Datentests laufen bei jedem Build.

## Phase 4 – Lexikon (Version 0.4.0)

Gebaut:
- Inseln: `tools/locations.json` mit Herkunft je Eintrag (game line / planner / wiki fact / assumed), NPCs, Bäume,
  Zeilen-Regeln, Pseudo-Insel Anywhere, Erben innerhalb eines Shards. 459 von 460 Fundorten mit Insel.
- `data.ShardQuery` (Suche mit Alias, Filter, Sortierung, Stat-Ansicht, Fähigkeiten) und `data.StatAlias`, mit Tests.
- Seite „Shards“ (`gui.page.ShardsPage`, `ShardGrid`, `ShardRow`): Raster/Liste, Suche, Filter-Abzeichen, Sortierung,
  Zähler, Leer-Zustand, Tabs All shards / By stat / Abilities.
- Shard-Seite (`gui.page.ShardPage`, `PairList`): Kopf, Attribut mit Level-Regler, Levelling, How to get, Made from,
  Used in, Properties, Open wiki, Add to plan (soon).
- Navigation mit Verlauf (`gui.Nav`, Zurück-Knopf, Maus-Zurück, Alt+Links), Kopfzeilen-Suche (`gui.SearchResults`),
  Befehl `/skyattribute shard <name>`, Favoriten (`config.Favorites`, favorites.json).

Nicht getestet: alles im Spiel. Datentests und Abfrage-Tests laufen bei jedem Build.

## Phase 5 – Fusion-Rechner (Version 0.5.0)

Gebaut:
- Daten: Planer-Inseln (origin planner), Diana-Bedingung, Slayer-Bosse je Insel (aufgeteilte Zeile), XYZ (assumed),
  Aktivität je Fundort (Dungeon, Kuudra, Slayer, Diana, Rift, Fishing), Regionen mit Erkennungs-Regel (`data.Region`),
  `syphonable` statt `consumed` (Chameleon wird bei der Fusion verbraucht, Annahme).
- `dev.skyattribute.fusion` (ohne Minecraft): `Playstyle`, `Stock`, `CostTable` (Aufwand aller Shards, Knuth/Dijkstra,
  keine Kreise), `FusionCalculator` (Baum, Bestand, Reste, festgehaltene Rezepte, Alternativen, Gründe, Combine),
  `Plan`, `FusionService` (Hintergrund). Tests `FusionTest`.
- `config.PlaystyleStore` (playstyle.json), `config.StockStore` (stock/default.json).
- Seite „Fusion“ (`FusionPage`, `PlanTree`, `ShardPicker`), Settings-Tab „Playstyle“, Knopf „Fusion path“,
  `ui.overlay.InputDialog`.

Nicht getestet: alles im Spiel. Datentests, Abfrage-Tests und Fusion-Tests laufen bei jedem Build.

## Phase 6 – Ziel-Planer (Version 0.6.0)

Gebaut:
- `dev.skyattribute.planner` (ohne Minecraft): `Goal` (ATTRIBUTE, STAT, AMOUNT, GROUP), `PlanProfile` (Ziele, Pins,
  Schalter; JSON mit Version/Migration), `Templates`, `Planner` (Bedarf zusammenführen, gemeinsamer Weg, Syphon, Fortschritt
  nach Aufwand, Stat-Summen, Next steps, Hunter-Fortune-Faktor), `PlanResult`, `Actions` (Done). Tests `PlannerTest`.
- Fusion: mehrere Ziele mit geteiltem Bestand/Resten, Pure Reptile als Erwartungswert, Zeit-Faktor; Optimalität per Test
  belegt (Verbrauch je Seite ≥ Ergebnis-Menge bei allen Rezepten).
- `fusion.MutableStock`; `config.StockStore` merkt die letzten Änderungen; `config.PlanStore` (plans/, index.json).
- `gui.PlanCache` (Hintergrund), Seiten Planner (`PlannerPage`, `AddGoalDialog`, `StatGoalDialog`, `ChoicePicker`),
  My Shards (`MyShardsPage`), Home echt, Profil-Knopf echt, Verknüpfungen (Add to plan, Plan this stat, Add as goal).

Nicht getestet: alles im Spiel. 32 Tests laufen bei jedem Build.

## Phase 7 – Assistent (Version 0.7.0)

Gebaut:
- `dev.skyattribute.assistant` (ohne Minecraft): `Assistant` (Schnittstelle für eine spätere KI), `LocalAssistant`
  (Regeln, kein Netzwerk), `Nlu` + `Lexicon` (Absichten, Entitäten, EN/DE), `Fuzzy` (Tippfehler), `Tools` (Werkzeuge mit
  Name/Parametern/Beschreibung; Änderungen nur über Changeset + Apply, Undo per Momentaufnahme), `World`, `Reply`
  (Blöcke), `Hints` (höchstens drei). Tests `AssistantTest` (52 Sätze EN/DE, Tippfehler, Mehrdeutigkeit, Apply/Undo,
  Plan-Code).
- `planner.PlanCode` (SKA1: + Base64url(Deflate(JSON))), Profil-Menü „Copy plan code“ / „Import plan code…“.
- `gui.AssistantPanel` echt (Verlauf, Blöcke, Vorschau/Apply/Undo, Hinweise, Vorschläge, Hintergrund), `gui.LiveWorld`,
  Befehl `/skyattribute ask <text>`, Seitenkontext aus `DashboardRoot`.
- Speicher: Snapshot/Restore in `PlanStore`, `StockStore`, `PlaystyleStore`; „Recent changes“ gespeichert (30).
- Pure Reptile aus Daten × Level, Hunter Fortune nur für passende Quellen, Menüs/Dialoge scrollen.

Nicht getestet: alles im Spiel. Tests laufen bei jedem Build.

## Zwischenschritt 7.5 – Selbsttest und Mitschnitt (Version 0.7.1)

Gebaut:
- `gui.SelfTest` (Befehl `selftest`): feste Tour durch das Dashboard, alle Themes × Größen für Home/Shards/Planner,
  Screenshots, Frame-Zeit (Abstand der Frames und eigene Zeichenzeit), Guard-Fehler, Ladezeit, Kopf-Skins, fehlende
  Zeichen, Mixins, Server-Befehlsbaum, Welt-Dump am Ende. Sandbox: `ModPaths.override` + `reset()` der Speicher +
  `Settings.swap`; echte Dateien per Prüfsumme verglichen. Ablage `config/skyattribute/selftest/<Zeit>/`.
- `record.Recorder` (Befehl `record`): Systemzeilen, Action Bar, Titel/Untertitel (Mixin `HudTitleMixin`), Menütitel,
  roter Punkt (HUD-Element). Chat anderer Spieler wird nicht mitgeschrieben.
- Mixins `FontAccessor` (nur lesen), `HudTitleMixin` (nur mitlesen), Kennzeichen `util.MixinMarker`.
- Planer-Entscheidungen: „Show on HUD“ heftet ein Ziel an, neue Ziele sind angeheftet, HUD-Liste je Region automatisch
  (kommt in der HUD-Phase). Assistent-Verlauf nur für die Sitzung.

## Phase 8 – Selbst testen, Profil lesen, Tätigkeiten (Version 0.8.0)

Gebaut:
- Eigener Testlauf `gradlew runAutotest` (Loom-Run „autotest“, Offline-Konto, Ordner `run/`): frische flache Testwelt,
  Selbsttest mit 66 Stationen, Bericht, Screenshots, Spiel beendet sich. `tools/ContactSheet.java` für Kontaktbögen.
- `dev.skyattribute.read`: `ShardItemReader`, `MenuReader`, `ChatReader`, `InfoReader` (ohne Minecraft, `ReaderTest` mit
  allen 325 NEU-Items), `ReadApplier`, `GameReader` (Menüs bei Änderung, Inventar, Chat, Tab/Scoreboard), `Learn`,
  `ReadToast`, `DemoMenus` (`/skyattribute demo huntingbox|attributemenu|slayer`, Nachbau, nur Einzelspieler).
- `config.GameStore` (skyblock/<profil>.json), `StockStore` je SkyBlock-Profil mit Herkunft/Zeit je Wert und Inventar.
- Seite „Profile“, My Shards mit Herkunft/Alter, Planner-Schalter aus dem Profil (`PlanProfile.switchesFromGame`),
  Einstellung „Notice when a menu is read“.
- Assistent: `Playbook` (Tätigkeiten, Slayer-Bosse), Absichten ACTIVITY_PLAN, PROFILE_INFO, STOCK_INFO, MISSING_FOR,
  „Did you mean“ statt Sackgasse, Werkzeuge activity_plan, profile_info, stock_info. `ActivityTest` (53 Sätze).
- Fehler aus den eigenen Läufen behoben: Köpfe im Titelbild (Guard schaltete sie ab), Knöpfe auf der Familien-Zeile,
  Textfelder zeigten nur das Ende, My Shards aktualisierte nicht, Daylight-Bedienelemente kaum sichtbar, Tabellen im
  Assistenten schnitten Namen ab, Tutorial-Hinweis in den Bildern, Esc-Abbruch im Autotest.

Getestet: 7 Läufe im Entwicklungs-Client (siehe TESTEN.md). Nicht getestet: alles, was nur Hypixel zeigt.

## Phase 9 – Assistent mit lokalem Sprachmodell (Version 0.9.0)

Gebaut:
- `assistant.llm`: `LlmClient` (Schnittstelle, Abbruch, Fehlerarten, Zustand, Speicher), `HttpLlmClient` (Ollama nativ
  `/api/chat` mit JSON-Schema, `think`, `keep_alive`, `num_gpu = 0` für „CPU only“; sonst OpenAI-kompatibel mit
  `json_schema`; Streaming, Frist, Abbruch, Entladen, Speicher über `/api/ps`).
- `assistant.ModelPlan` (Schema aus `Tools.ALL`, Prüfung, höchstens drei Aufrufe) und `assistant.ModelAssistant`:
  Schritt 1 verstehen → die Mod prüft und löst Namen auf → die Bausteine des lokalen Assistenten bauen Tabellen, Chips,
  Knöpfe und die Vorschau mit Apply; Schritt 2 ein bis drei Sätze (Sprache aus den Wörtern des Satzes, „Apply“ nur bei
  wartender Änderung, verschriebene Namen korrigiert die Mod aus den Daten). Rückfall auf die Regeln mit Grund.
- Neue Werkzeuge `stat_givers`, `stat_missing`, `help`; Korrekturen auf Mod-Seite (Stat statt Shard, Gruppen, Level über 10
  = Anzahl, Ziel-Namen).
- GUI: `gui.ModelRuntime`, Assistent mit Abzeichen Model/Local, Stop-Knopf, Live-Text, „Thought for N s“; Settings ›
  Assistant (Mode, Status, Test, Adresse mit Warnung, Modell, Unload after, CPU only, Denken, Anleitung).
- Modell-Vergleich `gradlew modelBench` (147 Sätze: Phase 7, Phase 8, 40 freie), Aufnahme `gradlew recordFixtures`;
  Tests `ModelAssistantTest`, `HttpLlmClientTest` (aufgenommene Antworten), `FreeSentences`.
- Standard: `qwen3.5:4b` (Vergleich und Anleitung: `docs/ASSISTANT.md`).

Getestet: Vergleich mit drei Modellen, Selbsttest-Stationen (GPU kalt/warm, CPU only, Regeln). Nicht getestet: echter
OpenAI-kompatibler Server (nur aufgenommene SSE-Antworten), AMD/Intel-Grafik, Grafikkarten mit weniger als 4 GB.

## Phase 10 – HUD (Version 0.10.0)

Gebaut:
- `dev.skyattribute.hud` (ohne Minecraft, `HudTest`): `HudBuilder` (Zeilen der angehefteten Ziele für die Insel, fertige
  Zeilen, Next, Fuse/Syphon), `HudOptions`, `RateMeter` (Rate nur während man sammelt), `RegionTracker` (1,5 s Halt),
  `HudPlacement` (Anker + Anteil).
- `gui.hud`: `HudState` (Client-Tick, Ansicht nur bei Änderung), `HudCard` (kompakt/ausführlich, ein Hintergrund-Element),
  `HudRenderer` (HudElementRegistry, Sichtbarkeit, Zeitmessung), `HudEditScreen` (Ziehen im Spiel-Bild); Seite `HudPage`.
- Anheften: `Goal.onHud` (neue Ziele an), „Show on HUD“/„Hide from HUD“ im Planer, Knopf „Show on HUD“ im Assistenten.
- Gemessene Rate je Shard, je SkyBlock-Profil gespeichert; im Planer „(measured)“, eine eigene Rate von Hand gewinnt.
- Titel „REGION DONE“/„GOAL DONE“ (abschaltbar), leiser Ton nach Einstellung; keine Chatzeilen.
- `/skyattribute demo region <name>` (Einzelspieler).
- Learn-Ordner der Nebula-Instanz gelesen: Leser für Attribute Menu (vorher 0 Attribute), Hunting Box (Level), Stats-Menü
  und Tab-Widgets nachgeschärft; Lern-Dateien ohne Namen anderer Spieler; Seite „Profile“ zeigt Attribute Found/Maxed.
- Selbsttest: HUD-Stationen (leer, fünf Zeilen, ausführlich, Zuwachs, fertige Zeile, Region fertig, Bearbeiten, drei
  Themes, Seite HUD) mit Zeichenzeit je Station.

Getestet: eigener Test im Entwicklungs-Client (siehe TESTEN.md). Nicht getestet: echte Inseln, echte Chat-Fänge, SkyGlass
daneben (nur auf Hypixel).

## Phase 11 – Fusion-Helfer (Version 0.11.0)

Gebaut:
- `dev.skyattribute.fusionhelp` (ohne Minecraft, `FusionHelpTest`, 12 Tests): `FuseStep` (Schritt aus `Plan.steps`, neu mit
  `perFusion`), `FuseQueue` (Reihenfolge, "done of total", fehlende Zutaten, aktueller Schritt nach Auswahl/Bestand, Sperre,
  falsches Ergebnis), `FuseProgress` + `Pending` (Zähler, Fortsetzen, noch nicht eingerechnete Fusionen), `FuseTracker`
  (Schritt/Plan fertig, Hinweis einmal je Schritt), `ClickGate` (Schutz, Shift, Taste), `FusionMenu` (Leser: tolerant,
  sicher nur für geprüfte Layouts, bisher der Nachbau; lernt jede Form), `FusionCheck` (Abgleich mit den Daten).
- `config.FusionStore` (fusion/<profil>.json, je Plan-Profil), `gui.PlanCache` mit Bestand-Stand der Rechnung.
- `gui.fusion`: `FusionHelper` (Bildschirm-Ereignisse, Menü lesen, Klicks aufhalten, Hilfstaste = ein `slotClicked` je
  Druck, Mitzählen aus Chat oder Nachbau, Titel), `FusionOverlay` (Panel, Markierung, Hinweis am Slot, Titel; ein
  Hintergrund-Element), `FusionDemo` (`/skyattribute demo fusion`, `fusion-mismatch`). Mixin `ContainerScreenAccessor`.
- Taste "Fusion Machine: click the marked slot" (Standard Leertaste), Settings › Fusion.
- Antworten Phase 9: Modus Auto (Standard, Prüfung beim Öffnen des Dashboards, still zurück auf die Regeln), Advanced mit CPU
  only (60 s), Satz aus der Vorlage, Schalter "Model writes the answer text" (aus). Einstellungen configVersion 3.
- Antworten Phase 10: Hunter Fortune tolerant aus jedem Menü/Tab-Widget mit Herkunft; grobe Zeiten mit "~" (Planer, HUD);
  Lager (Ender Chest, Rucksäcke, Truhen mit Position) zählen zum Bestand (`read.StorageKey`, `StockStore` Behälter).

Nachträge zum Assistenten (im Lauf der Phase):
- Sprache: `assistant.Lang` (Erkennung, Gesprächssprache, im Zweifel Deutsch), `assistant.Texts` (alle Sätze zweisprachig),
  Einstellung „Assistant language“; Absichten GREETING, THANKS, ACK, SMALLTALK; Smalltalk mit Modell über `say`;
  `ConversationTest` (42 Sätze).
- Anbieter-Schicht: Own key (`HttpLlmClient.Remote`, ohne Streaming), SkyAttribute Cloud (`CloudClient`), Einwilligung
  (`ConsentGate`), `config.KeyStore` (api-key.txt), `config.InstallId`; Weg-Wahl in `gui.ModelRuntime`; Dienst im Ordner
  `cloud/` (Cloudflare Worker + Durable Object), `gradlew cloudPrompt`, docs/CLOUD.md; `ProviderTest`.

Korrekturen am Ende: Hinweis am Slot weicht Panel und großem Titel aus (Selbsttest-Bilder 73/77 zeigten Überlappung);
Planer-Schritte in Assistenten-Antworten in der Gesprächssprache (`NextStep.args`, `assistant.StepTexts`); Hinweis-Zeilen
brechen an Lücken um; Chat-Verlauf bleibt unten; Selbsttest läuft nach Wartezeiten 0,4 s nach (Bilder zeigen die ganze
Antwort); Spieler-Chat wird nie gelesen/gelernt (`ChatReader.PLAYER_CHAT`);
`gradlew modelBench -Pmodels=rules+conv` (Gesprächssätze nur mit Regeln, ganze Antworten).
Echtes Menü: "Fusion Box" und "Shard Fusion" liegen seit 23:41 im learn-Ordner (zwei Zustände, docs/DATA.md); Einbau steht aus.

Getestet: eigener Test im Entwicklungs-Client, nur am Nachbau. Nicht getestet: das echte Fusion-Menü (lag noch nicht im
learn-Ordner), Chat-Zeilen echter Fusionen, Lager-Titel auf Hypixel.

## Phase 13 – KI ohne Einrichtung (Version 0.13.0)

(Phase 12 kam nicht an; gebaut auf dem Stand von Phase 11.)
Gebaut:
- Dienst `cloud/`: `validate.js` (+ Mod-Version, kurze Antwort), `store.js` (SQLite: Tageszähler je Installation, je
  Adress-Hash mit täglichem Zufallswert, gesamt; Schalter des Betreibers), `limits.js`, `worker.js` (status/plan/admin, Frist,
  kein Logging), `index.js` (Cloudflare + Durable Object), `dev/local.mjs` (lokaler Lauf), `dev/fake-provider.mjs`,
  `dev/recorded.json`, `dev/check-sentences.json`, `tools/admin.mjs`; Tests `test/*.test.mjs` (15).
- Mod: `config.CloudConfig` (Adresse aus der Jar, Gradle `-PcloudUrl`, Entwickler `-Dskyattribute.cloudUrl`), `gui.CloudRuntime`
  (Zustand, Rest, aus, zu alt, Backoff, einmalige Hinweise, PRIVACY-Text), `CloudClient` neu (status, 503/426/429, Listener),
  Einwilligungs-Karte im Assistenten, Settings › Assistant neu („Online model“ oben, Advanced zugeklappt), Settings configVersion 4
  (`onlineModel` ask/on/off), Cloud-Frist 8 s, `gradlew cloudCheck`, PRIVACY.md (in der Jar), docs/CLOUD-SETUP.md.
- Abweichung: vor der Einwilligung keine Verbindung (auch kein Zustand); Auto: lokal → eigener Schlüssel → Cloud → Regeln.

## Phase 12 – Wege, Mob-Markierung, Einfach-Modus (in 0.13.0/1.0.0-rc.1)

Gebaut:
- `guide` (ohne Minecraft, `GuideTest` 8 Tests): `Targets`, `MobIndex`, `Spots`, `Places`, `Chooser`, `Pos`, `GuideTarget`;
  `config.GuideStore`; `tools/build_places.py` + `data/places.json.gz` (SkyHanni-REPO, MIT).
- `gui.guide`: `GuideRuntime` (Taste J, 4×/s Schilder, Sichtprüfung, Markierung, Stellen lernen, Ziel, Wegsuche mit Budget),
  `GuideRender` (Gizmos, `mixin.GameRendererMixin`), `Pathfinder`/`Curve`/`Sight` aus SkyGlass.
- HUD: oberste Zeile mit Pfeil und Entfernung bzw. nächster Handlung; im Einfach-Modus höchstens drei Zeilen.
- Einfach-Modus: `Settings.expertMode`/`onboarded` (configVersion 5; alte Nutzer behalten den Expert mode), erster Start in
  drei Schritten, Home mit einer Handlung und „Show the way“, Seitenleiste Home/Shards/My Shards/Assistant,
  `DashboardPage.purpose`, Settings-Seite mit zehn Schaltern, „Show the way“ im Planer.
- Selbsttest: Führungs-Stationen (nachgestellter Mob mit Schild, Walk/Teleport, „genug“), Einfach-Modus in allen Themes,
  GUI-Skalierung 2/4, Größen; Selbsttest nur im Einzelspieler. Dauerlauf `gradlew runSoak`.

## Endphase (1.0.0-rc.1)

ABSCHLUSS.md, ENTSCHEIDUNGEN.md, BERICHTE.md, NETWORK.md, HYPIXEL-REGELN.md, THIRD_PARTY.md, UEBERGABE.md, README.md,
CHANGELOG.md, MODRINTH.md, RELEASE.md; Migrationstest aller Einstellungs-Dateien; Start-Zeit im Log.

## Nachtrag Cloud-Diagnose (29.11.2026)

Groq lehnte am ausgerollten Dienst jede Anfrage mit 403 ab. Dienst: `cloud/src/provider.js` (User-Agent, Anfrage nach Groq-Doku
mit `max_completion_tokens` und `strict`, Fehlercodes `key/denied/model/format/plan/rate/busy`, Probe), Admin
`probe`, `counters clear`, `settings reset`, `schema`, `max-tokens`; 26 Dienst-Tests. Mod: Fehlertext des Dienstes in
`CloudClient` und cloudCheck, Grenz-Test nur auf Wunsch, User-Agent beim eigenen Schlüssel. Hintergrund: docs/CLOUD.md.
Antworten des Planers: abgelehnte Fragen zählen nicht (Zurückgeben im Dienst), Tagesdeckel 400, Wechsel zu Mistral als ein Befehl
(`node tools/admin.mjs provider mistral`, eigenes Geheimnis `MISTRAL_KEY`); 31 Dienst-Tests.

## Nachtrag Cloud: kleinere Anfrage, Warten bei „rate“ (29.11.2026)

Groq lehnte eine Plan-Frage mit 429 ab (8.000 Token je Minute, 3.335 für die Anfrage). Anleitung von 9.310 auf 6.969 Zeichen
(−25 %) bei gleicher Trefferquote (qwen3.5:4b, 147 Sätze: 98 %, 144/147); elf Bench-Läufe, neu `modelBench -PbenchPrompt=<datei>`
(docs/ASSISTANT.md, „Anleitung kürzen“). Dienst: bei „rate“ mit Wartezeit bis 4 s einmal warten und neu fragen
(`cloud/src/worker.js`, `provider.js`: `rateWait`), Antwort-Höchstlänge 600 statt 800 (am selben Tag wieder 800), die Probe zeigt Zwischenspeicher (zweite
gleiche Frage), Minuten-Budget und die Zahlen der Ablehnung, `probe all` vergleicht die Formate. docs/CLOUD-SETUP.md,
„Groq-Grenzen“: Stufen, Grenzen mit Quelle und Datum, Fragen pro Minute. 34 Dienst-Tests, 151 Unit-Tests.

## Nachtrag Cloud: Developer-Stufe, Messung am echten Dienst (29.11.2026)

Der Planer hat gesehen, dass die Tabelle mit 8.000 Token je Minute der Reiter Free ist; das Konto lief auf Free (Berichtigung:
BERICHTE.md). Doku richtiggestellt (Free / Developer mit Quelle und Datum, Schritt 2 „Upgrade auf Developer“, Fragen pro Minute,
Tagesdeckel als Kostengrenze). Probe nennt die Stufe aus `x-ratelimit-limit-tokens`. Neu: Messfrage `POST /v1/admin/ask` im Dienst
(zählt nichts, eigene Höchstlänge) und `gradlew cloudBench` (`CloudBench`): die 147 Sätze am echten Dienst, Bericht in
`build/cloud-bench/`. Höchstlänge wieder 800; nach der Messung größte Länge × 1,5, mindestens 800. 41 Dienst-Tests, 163 Unit-Tests.

## Phase 14 – Jäger-Werkzeuge und Milestones (Version 1.0.0-rc.2)

Gebaut:
- `hunt` (ohne Minecraft, `HuntTest` 39 Tests, `HuntAssistantTest` 12, `HuntChatTest` 5): `Trap`, `TrapReader` (Chatzeile, Toolkit, Tab-Widget),
  `TrapBook` (Nummern, „(k/5)“, Toolkit verbindlich, Tab, JSON), `Milestones` (David's Cloak), `HuntSession` (Shards pro Stunde, je Insel),
  `HuntHud`/`HuntText` (Zeilen), `Islands`.
- `read`: `HuntApplier` (Speicher je Profil, learn-Ordner), `TrapWatch` (Objekt der Falle in sechs Blöcken Nähe), `GameReader` (Chat, Menü
  „Hunting Toolkit“/„David's Cloak“, Tab-Block), `DemoMenus` (`demo traps`, `demo cloak`); `ChatReader`: echte Fangzeilen (CAPTURE!, CHARM!, LOOT
  SHARE, „caught x2“, „… x2“).
- `config`: `GameStore` (Fallen und Milestones je Profil), `Settings` (`hudTraps`, `hudSession`, `trapTitle`, `guideTraps`).
- HUD: eine Zeile „Traps 2/5 · 1 full“ und im ausführlichen HUD eine Sitzungszeile in der bestehenden Karte; Titel „TRAP FULL“; im Einfach-Modus
  nennt die oberste Zeile die volle Falle. Home: „Next steps“ und der Einfach-Modus nennen sie. Führung (J) zur vollen Falle. Seite Profile:
  Blöcke „Traps“, „Milestones“ (sieben Zeilen mit Balken), „Shards per hour“ mit „Reset“.
- Assistent: `TRAPS`, `MILESTONES`, `HUNT_RATE` (Regeln, Deutsch und Englisch, vor dem Modell).
- Selbsttest: 15 Stationen „Hunt: …“ und zwei im Einfach-Modus (151 Stationen, 90 Prüfungen).
Nicht gebaut (laut Auftrag): nichts, das klickt, zielt, geht, wirft, platziert oder einsammelt; kein Lasso-Helfer, kein Black-Hole-Timer, keine
Salts, keine eigenen Titel für Milestones, keine neue Karte, keine neue Seite.

## Nachtrag Cloud auf Groq Free, Grenzen 10 / 20 / 70 (29.11.2026)

Entscheidungen des Besitzers (ENTSCHEIDUNGEN.md Nr. 63, 64) umgesetzt: Standardwerte 10 / 20 / 70 (`wrangler.toml`, `store.js`, `dev/local.mjs`),
CLOUD-SETUP.md und CLOUD.md auf Free, Probe nennt Free als gewollt, `cloudBench` auf Free als Stichprobe bis 34 Fragen, `cloudCheck` mit
dem Grenz-Test bei Grenze 10. 41 Dienst-Tests, 220 Unit-Tests; `cloudCheck` lokal ok. Offen beim Besitzer: neu ausrollen, ggf. `limits 10 20 70`.

## Nachtrag set_stock (29.11.2026)

`ModelAssistant.complete`: Nennt ein Satz „ich hab N <Shard>“ und fehlt `set_stock` im Plan des Modells, setzt die Mod es selbst dazu (Entscheidung 73); `cloudCheck`
zählt den ergänzten Plan und sagt, was von der Mod kommt. `ModelStockTest` (11), 231 Unit-Tests. Noch nicht in der installierten Jar.

## Phase 16 – Der Assistent als eingebaute KI (1.0.0-rc.4, 29.11.2026)

Die Assistent-Spalte als Chat „SkyAttribute AI“: Kopf mit Symbol, Name, Statuszeile (Weg · Modell, Punkt grün/blau/grau, Fragen für heute),
Blasen (Frage rechts, Antwort links mit KI-Symbol), drei Punkte beim Rechnen, Senden wird Stopp, Einlaufen Wort für Wort, Tabellen als Karte mit
umbrechenden Zeilen, Pillen, Begrüßung mit drei Vorschlägen, „3 Tipps“ zum Aufklappen, Einwilligung als erste Nachricht, rundes Eingabefeld in der
Sprache des Gesprächs. Abwechslungsreiche Sätze der Mod (31 Fälle). Dienst: Feld `model` in `/v1/status`. Entscheidungen 74–85. 239
Unit-Tests, 42 Dienst-Tests; Selbsttest Lauf 20261129-110157: 175 Stationen, 114 Prüfungen ok, 0 Fehler. Am 29.11.2026 um 11:12 in Nebula(1) installiert (einzige Jar, Prüfsumme gleich dem Build).

## Phase 15 – Fallen-Zeilen, Cloud-Feinschliff, Minderjährige (1.0.0-rc.5, 29.11.2026)

Echte Fallen-Zeilen: HUNT-Zeile (Zahl voller Fallen, kein Raten), Tab „Trap N: Empty“, Aufheben-Zeile (Wiki), Box-Zeilen (Umzug oder neu nach
Inventar, Fang aus einer Falle als „From traps“), Klick-Hinweis (die Mod klickt nie), Demo mit den echten Zeilen. Dienst: loose als Standard,
Grund bei `json_validate_failed`, cloudCheck ok ab 8 von 10 ohne Preis. Groqs Bedingungen gelesen (29.11.2026), Satz zu Minderjährigen
vorgeschlagen. Entscheidungen 86–96. 258 Unit-Tests, 43 Dienst-Tests; Selbsttest Lauf 20261129-114114: 176 Stationen, 115 Prüfungen ok, 0 Fehler.
Am 29.11.2026 um 11:59 in Nebula(1) installiert (einzige Jar, Prüfsumme gleich dem Build).

## Nachtrag Tagesgrenzen 20 / 40 / 500 (29.11.2026)

Planer „Nachtrag zu Phase 17“ (der Prompt zu Phase 17 kam hier nie an). Der Besitzer hat 20 / 40 / 500 im Dienst gespeichert; Grund: 95 % aus
dem Zwischenspeicher, etwa 180 Token je Frage, auf Groq Free begrenzen 30 Anfragen je Minute und 1.000 am Tag. Nachgezogen: `wrangler.toml`,
`store.js`, `dev/local.mjs`; die Probe rechnet auf Free aus der Messung, was Groq trägt, nennt Groqs Grenzen und empfiehlt 20 / 40 / 500 (kalt
weniger). Doku, Entscheidung 97. 45 Dienst-Tests, 258 Unit-Tests, cloudCheck lokal mit Grenz-Test ok. Keine neue Jar.
