# SkyAttribute – Arbeitsanweisung für Claude

Zu Beginn jeder Sitzung lesen und am Ende jeder Phase aktualisieren (Abschnitt „Aktueller Stand“ und `docs/PHASES.md`).

## Ziel der Mod

Shard-Allrounder für Hypixel SkyBlock, vor allem für Ironman. Shards = Attribute Shards aus dem Hunting-System
(Hunting Box, Attribute Menu, Fusion Machine).

- **Dashboard** statt Config-GUI, aufgebaut wie eine Website: Seitenleiste links (Kategorien), Hauptfenster Mitte,
  Assistent rechts, oben Profil-Wechsler, Suche, Zahnrad. Mehrere Themes, hochwertiges Design.
- **Shard-Wissen**: Textur, Seltenheit, Kategorie, Familie, Attribut und Wert je Level, Fundort, Fusion.
- **Planer**: Ziel (Stat/Attribut, z. B. Hunter Fortune max) → nötige Shards, Fundorte, Fusion-Baum, ohne Bazaar.
- **HUD**: Fortschritt der fehlenden Shards für die gewählten Ziele, jeweils auf der passenden Insel.
- **Bestand**: alle eigenen Shards und was man damit machen kann.
- **Profile**: gespeicherte Ziel-Sets zum Wechseln. Bestandsdaten getrennt je SkyBlock-Profil.
- Später: Fusion-Helfer an der Fusion Machine, Titel bei Erfolgen, Hunter-Werkzeuge.

## Arbeitsweise in Phasen

- Etwa 12 Phasen. Jede Phase kommt als eigener Prompt vom Nutzer; geschrieben vom **Planer-Claude** (der zweite Claude,
  der mit dem Nutzer SkyGlass baut und SkyAttribute plant).
- Nur bauen, was in der aktuellen Phase steht. Späteren Phasen nicht vorgreifen, aber das Fundament passend legen.
- Fehlt Wissen zu 26.2, Hypixel oder zum Plan: Block **„Frage an den Planer-Claude“** schreiben. Der Nutzer bringt die
  Antwort. Weiterarbeiten, wenn der nächste Schritt nicht davon abhängt.
- Jede Phase endet mit einem **Phasenbericht** als ein Block zum Kopieren:
  gebaut (Dateien/Pakete) · Versionen · Abweichungen vom Prompt + Grund · nicht getestet · offene Fragen.
- Ehrlich sagen, was gebaut, getestet und nicht getestet ist.
- **Seit Phase 8 testet Claude selbst**: `gradlew runAutotest` startet den Entwicklungs-Client (Offline-Konto, Ordner
  `run/`, frische Testwelt), fährt den Selbsttest ab und beendet das Spiel. Danach `run/config/skyattribute/selftest/<Zeit>/`
  lesen (report.txt) und die Bilder ansehen (`java tools/ContactSheet.java <ordner>`; Assistent-Spalte vorher/nachher:
  `java tools/BeforeAfter.java <neu> <alt>`). Schleife bis sauber. Nie mit dem
  Konto des Nutzers, nie auf Hypixel, seine laufende Instanz nie anfassen.
- **Seit Phase 2: nicht nach Tests oder Screenshots fragen**, auch nicht am Phasenende. Stattdessen `docs/TESTEN.md`
  führen (eine abhakbare Liste nach Phase, wächst mit). Der Nutzer testet später gesammelt.
- **Abgesichert bauen**, weil nichts getestet ist: Fehler in Zeichnen/Tick/Tasten abfangen, einmal loggen, den Teil
  abschalten (`util/Guard`). Annahmen im Code und im Phasenbericht markieren und an den Minecraft-Quellen prüfen.
- **Installieren** in Prism „Nebula(1)“ nur, wenn der eigene Test sauber ist, Minecraft dort geschlossen ist und der
  Phasen-Prompt es sagt. Es liegt immer nur eine `skyattribute-*.jar` im mods-Ordner.
- Dump-Runde macht der Nutzer später in einem Zug; was Dumps braucht, wartet (bis zum Lexikon nicht nötig).
- Am Phasenende nur den Phasenbericht schicken.
- **Kein Commit, kein Push**, ohne dass der Nutzer es sagt.
- Antworten auf Deutsch, kurz und klar.

## Technik

- Minecraft **26.2**, Fabric, reine Client-Mod, **Java 25**. Mod-ID `skyattribute`, Paket `dev.skyattribute`, Lizenz MIT.
- **Seit 4.12.2026 auch Minecraft 26.3** (Wunsch des Nutzers): `gradlew build -Pmc=26.3` baut `skyattribute-<version>+mc26.3.jar`
  aus denselben Quellen. `src/main` ist die 26.2-Fassung; was in 26.3 anders ist, steht mit Marken im Code (`// #mc26.2` am
  Zeilenende, `//#mc26.3 <code>`, Blöcke - erklärt in `build.gradle`) und möglichst nur in `util/Mc` (Maustasten über
  `Mc.button(e)` - nie `e.button()` direkt; Links über `Mc.openUri`; Tasten mit `InputConstants.KEY_…`, kein GLFW mehr).
  Die Mixins sind mit SkyGlass' `tools/dev/mixin_audit.py --dir …` gegen 26.3 geprüft. **26.3 wurde nie gestartet** - der
  Selbsttest (`runAutotest`) läuft bisher nur für 26.2.
- Fabric Loader 0.20.1, Fabric API 0.161.0+26.2, Loom 1.19-SNAPSHOT (Plugin `net.fabricmc.fabric-loom`), Gradle 9.8.2 (Wrapper).
- 26.2 ist **nicht obfuskiert**: keine `mappings`-Zeile, `implementation` statt `modImplementation`, Mojang-Namen,
  kein remapJar. Alte Anleitungen (Yarn, `DrawContext`) stimmen nicht.
- APIs im Zweifel in den **Minecraft-Quellen** nachsehen statt raten (seit Phase 3, Vineflower erlaubt): `gradlew genSources`
  erzeugt `.gradle/loom-cache/minecraftMaven/net/minecraft/minecraft-merged-*/26.2/*-sources.jar`; einzelne Dateien mit
  `unzip` nach `build/mcsrc/` holen. `javap` bleibt für schnelle Signaturen.
- GUI: `extractRenderState(GuiGraphicsExtractor, …)` sammelt Elemente; **viele kleine Elemente sind teuer**.
  Layout nur in `init()` / bei Inhaltswechsel berechnen, nicht pro Frame.
- Am Bytecode geprüft: ein eigenes `GuiElementRenderState` (Pipeline `RenderPipelines.GUI`, `addVertexWith2DPose` +
  `setColor`, 4 Vertices pro Quad) ist EIN Element; `addGuiElement` legt neue Elemente über alles, was sie überlappen.
  `nextStratum()` = neue oberste Ebene. Scissor wird mit der Pose umgerechnet und verschachtelt geschnitten. `EditBox`
  ohne Rahmen zeichnet ihren Text genau bei (x, y). In der Welt zeichnet `Screen.extractBackground` nur einen Verlauf;
  Unschärfe nur über `extractBlurredBackground` (einmal pro Frame). `Window.getWidth()` = Framebuffer-Breite.
- Wichtige 26.2-Namen (geprüft): Screen öffnen `mc.gui.setScreen(s)`, aktueller Screen `mc.gui.screen()`,
  HUD-Teile `mc.gui.hud` (`getChat()`, `getTabList()`), Tasten `KeyMappingHelper.registerKeyMapping`,
  `KeyMapping.Category.register(Identifier)` (Lang-Key `key.category.<ns>.<path>`), Eingaben als `KeyEvent` /
  `MouseButtonEvent`, `Identifier` statt `ResourceLocation`.
- **Kein `new ItemStack(...)` in statischen Feldern** („Components not bound yet“).
- Ein Source Set, `"environment": "client"`, ein Client-Einstiegspunkt (`dev.skyattribute.SkyAttribute`).
- Mixins nur in `dev.skyattribute.mixin` und nur, wenn es kein Fabric-Event gibt.
- Alle Dateien unter `config/skyattribute/` (`ModPaths`). Einstellungen: `settings.json` (`Settings`, tolerant
  gegenüber alten/kaputten Dateien, Versionsfeld `configVersion`, aktuell 2). Ändern: Feld setzen, dann
  `Settings.changed()` (speichert, erhöht `revision`; offene Screens legen sich neu an, die Palette wird neu berechnet).
- Bauen: `gradlew build --offline` (alles im Cache) → `build/libs/skyattribute-<version>.jar`. Der Build führt die
  JUnit-Tests der Shard-Daten aus (`src/test`, JUnit 5.12.2).
- Logo: Original `art/logo.png` (nicht in der Jar). `java tools/MakeLogo.java` erzeugt `assets/skyattribute/icon.png`
  (256, Mod-Icon) und `textures/gui/logo_64.png` / `logo_128.png` (runde Ecken eingebacken, `.mcmeta` mit blur);
  gezeichnet über `ui.Logo` (ein GUI-Element, Textur lädt beim ersten Zeichnen).
- Shard-Daten erneuern: `python -I tools/build_data.py` (liest `data-src/`, schreibt `assets/skyattribute/data/`).
  Quelldaten sind fremde Daten: nur als JSON lesen, Python immer mit `-I`. Siehe `docs/DATA.md`.

## Regeln

- Eigener Code. Nichts aus anderen Mods kopieren, keine Mod-Jars dekompilieren. Feature-Listen ansehen ist ok.
- Daten nur aus Quellen mit Bündel-Lizenz (MIT, Apache-2.0, CC0), Lizenztext daneben. Hypixel-Wiki (CC BY-NC-SA):
  keine Texte übernehmen; Fakten (Namen, Zahlen) sind frei.
- Hypixel-Regeln: anzeigen und rechnen. Nicht selbst klicken, keine Pakete verändern, nichts automatisieren.
  Fusion-Helfer-Umfang entscheidet der Nutzer in dessen Phase. Vorher nichts bauen, was klickt.
- Ironman: nie voraussetzen, dass man im Bazaar/AH kauft.
- FPS zuerst: nichts pro Frame berechnen, was man zwischenspeichern kann.
- Keine Chatzeilen der Mod, außer als Antwort auf eigene Befehle/Tasten (z. B. Dump-Dateiname).
- Keine privaten Daten in Dateien (Pfade mit Benutzernamen, E-Mail, Schlüssel). Dumps nennen nur den Dateinamen.
- Nichts herunterladen, ohne zu fragen.

## Paketübersicht

- `dev.skyattribute` – Einstiegspunkt `SkyAttribute`
- `.config` – `ModPaths`, `Settings`, `Favorites` (favorites.json), `PlaystyleStore` (playstyle.json),
  `StockStore` (stock/<profil>.json je SkyBlock-Profil, Herkunft/Zeit je Wert, Inventar extra; letzte Änderungen),
  `GameStore` (skyblock/<profil>.json: Level, Slayer, Hunter Fortune, Sync-Stand),
  `PlanStore` (plans/<name>.json + index.json, aktives Profil, Import, Snapshot)
- `.command` – `/skyattribute`, Alias `/skya`, `dump`, `ui` (Galerie), `shard <name>`, `ask <text>`, `selftest` (Tour, Bericht, Sandbox), `record` (Mitschnitt),
  `demo huntingbox|attributemenu|slayer` (Nachbau, nur Einzelspieler)
- `.input` – Taste K (öffnet das Dashboard, schließt es auch wieder)
- `.util` – `Guard` (Fehler abfangen, einmal loggen, Teil abschalten)
- `.ui` – Design-System: `Ui` (Maße), `Theme` (Rollen; Glass/Midnight/Daylight), `Palette` (aktuelle Rollen + Akzent,
  Status/Seltenheit/Kategorie), `Argb`, `Motion` (Federn, Effects-Stufe), `Icon` (eigene 9×9-Symbole), `Typo` (einzige
  Text-Stelle), `Canvas` + `ShapeBatch` (Flächen gebündelt als ein Element, Text danach), `UiScale` (eigene Größe), `Rect`
- `.ui.widget` – Bausteine: `Widget`, `Ctx`, `Panel`, `ScrollArea`, `Button`, `IconButton`, `Toggle`, `Segmented`,
  `Dropdown`, `Slider`, `Stepper`, `TextField`, `Card`, `ListRow`, `SettingRow`, `Badge`, `ProgressBar`, `Tabs`, `Label`,
  `EmptyState`, `Swatches`, `VirtualList`, `Chip` (Filter-Abzeichen), `ShardIcon` (Shard als Kopf/Item, Kachel solange die Skin lädt),
  `Link` (Textverweis), `TableCard` (Tabelle als Karte, Zellen umbrechen, ab vier Spalten Liste); `Button.pill()`, `TextField.pill()` für den Chat
- `.ui.overlay` – oberste Ebene: `Overlays` (Stapel, Hinweis, Tooltip), `MenuOverlay`, `DialogOverlay`
- `.gui` – `ModelRuntime` (Modell-Client nach Einstellungen, Zustand prüfen, Test), `DashboardScreen` (Skalierung, Eingaben, Absicherung), `DashboardRoot` (Rahmen, Verlauf), `Nav`
  (open/back/openShard), `Sidebar`, `AssistantPanel` (Chat „SkyAttribute AI“, Phase 16: Kopf mit Weg · Modell, Tipps, Blasen, Einlaufen, Einwilligung
  als Nachricht; Testhaken für den Selbsttest), `ProfileButton`, `PageHost`, `SearchResults`, `DashboardPage`
- `.gui.page` – `Page` (Basis), `HomePage`, `ShardsPage` (+ `ShardGrid`, `ShardRow`), `ShardPage` (+ `PairList`),
  `SettingsPage`, `GalleryPage`, `ComingSoonPage`, `Fmt` (Zahlen/Regeln)
- `.data` – Shard-Daten ohne Minecraft-Import: `Shard`, `Effect`, `Source`, `Rarity`, `Category`, `Recipes`,
  `ShardData` (Indizes, Suche), `ShardDataLoader`, `ShardDb` (Hintergrund-Laden beim ersten Bedarf), `ShardQuery`
  (Suche/Filter/Sortierung, getestet), `StatAlias` ("Hunter Fortune" = "Hunting Fortune"). Doku: `docs/DATA.md`
- `.fusion` – Fusion-Rechner ohne Minecraft: `Playstyle`, `Stock`, `CostTable`, `FusionCalculator`, `Plan`,
  `FusionService` (Hintergrund-Thread). Getestet (`FusionTest`).
- `.planner` – Ziel-Planer ohne Minecraft: `Goal`, `PlanProfile`, `Templates`, `Planner` (compute, statOptions,
  speedFactor, describe), `PlanResult`, `Actions` (fuseDone, syphonDone). Getestet (`PlannerTest`). Diese Funktionen
  nutzt später der Assistent.
- `.hud` – HUD-Logik ohne Minecraft (getestet, `HudTest`): `HudBuilder` (Zeilen aus Plan der angehefteten Ziele, Region,
  Bestand, Raten; fertige Zeilen, Next, Fuse/Syphon), `HudOptions`, `RateMeter` (gemessene Rate, Pausen zählen nicht),
  `RegionTracker` (1,5 s Halt beim Wechsel), `HudPlacement` (Anker + Anteil des Bildschirms).
- `.gui.hud` – `HudState` (Client-Tick: Region, Raten je Profil, Ansicht nur bei Änderung), `HudCard` (Karte zeichnen; im
  Spiel, im Bearbeiten-Modus, als Vorschau), `HudRenderer` (HUD-Element, Sichtbarkeit, Zeitmessung), `HudEditScreen`
  (Ziehen im Spiel-Bild). Seite `gui.page.HudPage`. Test im Einzelspieler: `/skyattribute demo region <name>`.
- `.assistant.llm` – lokales Sprachmodell: `LlmClient` (Schnittstelle, Cancel, Fehlerarten), `HttpLlmClient` (Ollama nativ
  /api/chat mit format/think/keep_alive/num_gpu, sonst OpenAI-kompatibel /v1/chat/completions mit json_schema; Streaming,
  Frist, Abbruch). Netzwerk nur nach einer Eingabe, Test-Knopf oder beim Öffnen von Settings › Assistant.
- `.assistant` – `ModelAssistant` (Schritt 1 JSON-Plan → `ModelPlan` prüft gegen `Tools.ALL`, `complete` setzt ein vergessenes `set_stock` dazu, Namen löst `Nlu` auf, Ausführung über
  `LocalAssistant.handle`; Schritt 2 ein bis drei Sätze: Daten ohne Shard-IDs, „Apply“ nur bei wartender Änderung,
  Sprache aus den Wörtern (`language`), Namen geradegerückt (`fixNames`); Rückfall auf die Regeln). Standard-Modell
  `qwen3.5:4b` (`Settings.DEFAULT_MODEL`). Vergleich `gradlew modelBench -Pmodels=…` (Zusatz `+samples`: nur die zehn
  Beispiel-Antworten; `+conv`: die Gesprächssätze; `rules+conv`: dieselben nur mit Regeln, ohne GPU; `-PbenchPrompt=<datei>`: die
  Anleitung aus einer Datei, zum Messen von Kürzungen; Messreihe in docs/ASSISTANT.md, „Anleitung kürzen“), Test-Daten
  `gradlew recordFixtures`. Anleitung und Vergleich: docs/ASSISTANT.md.
- `.assistant` – Sprache: `Lang` (de/en, Gesprächssprache, im Zweifel Deutsch), `Texts` (ALLE Sätze des Assistenten
  zweisprachig an einer Stelle; neue Sätze nur dort; weitere Formulierungen mit `alt`, reihum nur mit `vary(true)` der Oberfläche, Tests sehen
  die erste), `ModelNames` (Anzeigename aus der Modell-Kennung, Kopf des Chats). `assistant.llm`: `CloudClient` (SkyAttribute Cloud), `ConsentGate`
  (ohne Einwilligung nichts senden), `HttpLlmClient.Remote` (eigener Schlüssel). Schlüssel nur in `config.KeyStore`
  (api-key.txt), nie in Logs/Berichten/Lern-Dateien. Dienst: Ordner `cloud/` (Anfrage an den Anbieter und Fehlercodes in
  `cloud/src/provider.js`, Diagnose `node tools/admin.mjs probe [all]`, nennt auch die Stufe des Groq-Kontos und auf Free, was Groq nach
  der Messung trägt, mit Empfehlung der Tagesgrenzen; Standard 20 / 40 / 500), docs/CLOUD.md,
  docs/CLOUD-SETUP.md. Messung am echten Dienst: `gradlew cloudBench [-PbenchLimit=N]` (`CloudBench` im Test-Quelltext, über die
  Messfrage `POST /v1/admin/ask`, zählt nichts, Bericht `build/cloud-bench/`; nur der Besitzer, Schlüssel aus
  `~/.skyattribute-cloud/admin.json`).
- `.assistant` – Assistent ohne Minecraft: `Assistant` (Schnittstelle), `LocalAssistant` (Regeln, offline), `Nlu`,
  `Lexicon` (EN/DE), `Fuzzy`, `Tools` (Werkzeuge; Änderungen nur per Changeset + Apply, Undo), `World`, `Reply`, `Hints`.
  Getestet (`AssistantTest`). In der GUI: `gui.AssistantPanel`, `gui.LiveWorld`; Befehl `ask`.
- `.dump` – `ContainerDump` (Strg+Shift+A; D benutzt SkyGlass), `WorldDump` (Scoreboard/Tab), `DumpFile`, `TextFormat`
- `.record` – `Recorder` (Mitschnitt nach records/)
- `.read` – Profil lesen: `ShardItemReader`, `MenuReader`, `ChatReader`, `InfoReader` (ohne Minecraft, getestet),
  `ReadApplier` (in die Speicher, nur mit erkanntem Profil), `GameReader` (Menüs/Inventar/Chat/Tab/Lager), `StorageKey`
  (Ender Chest, Rucksäcke, Truhen zählen zum Bestand; Läden nie), `Learn`
  (config/skyattribute/learn), `ReadToast`, `DemoMenus` (Nachbau). Annahmen: docs/DATA.md. **Zu Beginn jeder Phase den
  learn-Ordner der Nebula-Instanz lesen und die Muster nachschärfen.**
- `.fusionhelp` – Fusion-Helfer ohne Minecraft (getestet, `FusionHelpTest`): `FuseStep`, `FuseQueue`, `FuseProgress`, `Pending`,
  `FuseTracker`, `ClickGate`, `FusionMenu` (Leser; sicher nur für geprüfte Layouts, bisher nur der Nachbau), `FusionCheck`.
- `.gui.fusion` – `FusionHelper` (Bildschirm-Ereignisse, Schutz, Hilfstaste = genau ein `slotClicked` je Druck, Mitzählen),
  `FusionOverlay` (Panel, Markierung, Titel), `FusionDemo` (`/skyattribute demo fusion`). Speicher `config.FusionStore`.
  **Grenze (Nutzer): Die Mod klickt nie von selbst und wiederholt keinen Klick; Halten der Taste löst nichts weiter aus.**
- `.guide` – Führung ohne Minecraft (getestet, `GuideTest`): `Targets` (fehlende Shards je Insel), `MobIndex` (Schild → Mob →
  Shard), `Spots` (gelernte Stellen, zusammengefasst), `Places` (Orte aus den SkyHanni-Karten, data/places.json.gz,
  `tools/build_places.py`), `Chooser` (Mob → Stelle → andere Insel → ehrlicher Text). Speicher `config.GuideStore` (guide/<profil>.json).
- `.gui.guide` – `GuideRuntime` (4×/s Mobs am Schild, nur sichtbare markieren, Ziel wählen, Wegsuche mit Budget je Tick),
  `GuideRender` (Gizmos über `mixin.GameRendererMixin`), `Pathfinder`/`Curve`/`Sight` aus SkyGlass (MIT, gleicher Autor). Taste J.
- `.hunt` – Phase 15 dazu: `TrapReader.hunt/collectHint/pickedUp` (echte HUNT-Zeile „N of your Hunting Traps caught something!“, Klick-Zeile,
  Aufheben-Zeile), Tab „Trap N: Empty“, `TrapBook.hunt/pickedUp/huntCount/fullCount` (die Zahl der HUNT-Zeile, ohne zu raten, welche),
  `BoxSends` (Box-Zeile „You sent …“: Umzug, neu oder aus einer Falle; getestet `HuntLinesTest`, `BoxSendsTest`). Nichts klickt, auch nicht die HUNT-Zeile.
- `.hunt` – Jäger-Werkzeuge (Phase 14), ohne Minecraft, getestet (`HuntTest`, `HuntAssistantTest`, `HuntChatTest`): `Trap`, `TrapReader` (Chatzeile
  "You placed a Trap …", Toolkit "Huntrap #N", Tab-Widget "Shard Traps"; nur eindeutige Wörter für voll/leer), `TrapBook` (Nummern geschätzt bis das
  Spiel sie nennt, "(k/5)", Toolkit verbindlich und stuft nie von voll zurück, Tab nur auf der eigenen Insel, JSON; je Profil in
  `GameStore.State.traps`), `Milestones` (David's Cloak, je Profil in `.milestones`; **keine Vorhersage**), `HuntSession` (Shards pro Stunde dieser
  Sitzung, nur im Speicher, Pause 15 min und Inselwechsel zählen nicht), `HuntHud`/`HuntText` (Zeilen für die BESTEHENDE HUD-Karte), `Islands`
  (oberste Region). In `read`: `HuntApplier` (Speicher, learn-Ordner), `TrapWatch` (Objekt der Falle in 6 Blöcken). Anbindung: `GameReader`
  (Chat, Menü "Hunting Toolkit"/"David's Cloak", Tab-Block), `HudState.hunt()/session()` (Zeile, Titel "TRAP FULL"), `GuideRuntime.trapChoice`
  (`Chooser.Kind.TRAP`), `ProfilePage` (Blöcke Traps/Milestones/Shards per hour), `HomePage` (nächster Schritt), Assistent (`TRAPS`, `MILESTONES`,
  `HUNT_RATE`, nur Regeln, vor dem Modell; Modell-Prompt unverändert). **Keine neue Karte, keine neue Seite, nichts klickt.**
- Einfach-Modus (Phase 12): `Settings.expertMode` (neu: aus), `onboarded`; Home (`HomePage.simple`, erster Start in 3 Schritten),
  Seitenleiste, `DashboardPage.purpose` ("Wofür ist das"), Settings-Seite mit ≤10 Schaltern, HUD oben nächste Handlung.
- `gui.Soak` – Dauerlauf (`gradlew runSoak [-PsoakMinutes=30]`), Bericht selftest/soak-<Zeit>.txt.
- `.compat` – `ModMenuEntry` (Mod Menu öffnet das Dashboard; nur über Einstiegspunkt "modmenu", Mod Menu nur zum Bauen aus
  `libs/modmenu-20.0.3.jar`; sonst kennt keine Klasse Mod Menu, Test `ModMenuEntryTest`).
- `.mixin` – `PlayerTabOverlayAccessor` (Tab-Kopf/-Fuß lesen), `FontAccessor` (Zeichen prüfen), `HudTitleMixin` (Titel mitlesen),
  `ContainerScreenAccessor` (Lage des Menüs, normaler Slot-Klick für die Hilfstaste)

## Neue Seite bauen

Klasse in `gui.page`, erbt von `Page`. Im Konstruktor Bausteine mit `add(...)` anlegen, in `layout()` mit `bounds(Rect)`
platzieren (Maße nur aus `Ui`, Farben nur aus `Palette`, Text nur über Bausteine/`Typo`) und `contentHeight` setzen; der
Rahmen scrollt selbst. In `DashboardPage` eintragen und in `DashboardRoot.create` erzeugen. Lange Listen: `VirtualList`
in einem `ScrollArea` (oder ein eigenes virtuelles Widget wie `ShardGrid`/`PairList`). Menüs, Dialoge, Hinweise über
`ctx.overlays`. Inhalt geändert: `requestLayout()`. Navigation über `Nav` (Seite mit Argument öffnen, zurück).
Seiten mit Shard-Daten zeigen Lade-/Fehler-Zustand, solange `ShardDb.get()` null ist, und bauen neu, wenn sich
`ShardDb.state()` ändert.

## Aktueller Stand

1.0.0-rc.15 (5.12.2026, im SkyGlass-Workspace, Wunsch des Besitzers): „Wie bekomme ich X?“ antwortet klüger (`LocalAssistant.howGet`, auch im Cloud-Weg, denn das Modell wählt dort nur das Werkzeug): Stand (Anzahl, Level, was bis zum nächsten Level und bis 10 fehlt, „genug – syphonen“), was der Bestand jetzt schon fusioniert (`recipes`, `fusionsNow`), Fangorte (höchstens 4), Fusionen mit Spalte „Jetzt“, günstigster Weg zur nächsten Stufe, „ohne Bazaar/AH/Handel“; der Online-Chat (`free`) bekommt „Answer as for an Ironman profile“. Brücke: eine Map {screen, ask, shard} öffnet das Dashboard auf der Shard-Seite und stellt die Frage; „shard-needs“ (`compat.ShardNeedsExport`) gibt jeden Shard mit Level, Anzahl, bis zum nächsten Level und bis 10 (für SkyGlass' Liste neben der Hunting Box). Tests `HowGetTest`; mit Cloud-Adresse für 26.2 und 26.3 gebaut und in SkyGlass' `libs/nested` gelegt. Selbsttest nicht gefahren (kein Minecraft gestartet). Dazu (Schutz gegen das Leersaugen der Credits): Brücke „token:<32 hex>“ = SkyGlass' Anmeldung, `CloudClient.bearer` schickt sie bei `/v1/plan` und `/v1/chat` als „Authorization: Bearer“ mit (kein Gast für das Gäste-Budget des Dienstes).

1.0.0-rc.6 (30.11.2026, gebaut im SkyGlass-Workspace, Wunsch des Besitzers: neue Funktionen aus SkyForge auch hier): getipptes
„ja/yes/mach das“ übernimmt die wartende Änderung, „nein/no/abbrechen“ verwirft sie (`Entry.dropped`, Text „Not applied.“), „rückgängig/
undo“ macht die letzte rückgängig – `assistant.Confirm` (getestet, `ConfirmTest`), `AssistantPanel.confirm`, vier neue Texte. Mit
derselben Cloud-Adresse wie rc.5 gebaut (aus der installierten Jar gelesen), in Nebula und Nebula(1) installiert. Selbsttest nicht
gefahren (kein Minecraft gestartet). Dazu (Besitzer, 30.11.2026: „alles auf mein Claude API Key nun für alle“): der Dienst fragt
Claude Sonnet 5.5 über das Anthropic-SDK (`cloud/src/claude.js`, Preset `claude`, Geheimnis `ANTHROPIC_KEY`, `npm install` im Ordner
cloud), für SkyAttribute und SkyForge (`"app":"skyforge"`, `cloud/src/prompt-skyforge.json` aus SkyForges `CloudPromptTest`),
Grenzen 50/100/2000; `ModelNames` kennt Claude; PRIVACY.md nennt Anthropic. 51 Dienst-Tests grün (`claude.test.mjs` neu). Ausrollen:
Besitzer (docs/CLOUD-SETUP.md, „Seit 30.11.2026“).
rc.7 (SkyGlass AI 2 + 4): Chats gespeichert (`chat.ChatLog`/`chat.ChatStore`, Format „skyglass-chat“ v1, in allen drei Mods gleich
halten; `gui.ChatHistory`); der Dienst hat `/v1/chat` für SkyGlass (`cloud/src/chat.js`: Claude mit Websuche web_search_20260209,
pause_turn, Quellen aus Zitaten; eigene Zähler „chat-“, Grenzen 20/40/1000, `node tools/admin.mjs chat …`). 59 Dienst-Tests grün.

Nachtrag Tagesgrenzen 20 / 40 / 500 (29.11.2026, Planer „Nachtrag zu Phase 17“; der Prompt zu Phase 17 selbst kam hier nie an): Der Besitzer hat die Grenzen im Dienst gespeichert (Probe: 95 % aus dem Zwischenspeicher, etwa 180 Token je Frage; auf Groq Free begrenzen 30 Anfragen je Minute und 1.000 am Tag). Nachgezogen: `cloud/wrangler.toml`, `store.js`, `dev/local.mjs`, `admin.mjs` (`verdict()` rechnet aus der Messung, nennt Groqs Grenzen, empfiehlt 20 / 40 / 500, kalt weniger; `freeCapacity`/`freeLimits` in `provider.js`), Doku, Entscheidung 97. 45 Dienst-Tests, 258 Unit-Tests, cloudCheck lokal mit Grenz-Test ok. Keine neue Jar (in Nebula(1) liegt weiter rc.5).

1.0.0-rc.5 = Phase 15 „Fallen-Zeilen, Cloud-Feinschliff, Satz zu Minderjährigen“ (29.11.2026, neu auf Stand rc.4) gebaut und geprüft (258 Unit-Tests, 43 Dienst-Tests; Selbsttest Lauf 20261129-114114: 176/176 Stationen, 115 Prüfungen, 0 Fehler, Guard leer, Sandbox unverändert); Jar mit Cloud-Adresse gebaut (SHA-256 76746ce0…) und am 29.11.2026 um 11:59 in Nebula(1) installiert (einzige Jar, Prüfsumme gleich dem Build; rc.4 und rc.3 liegen in `build/libs/replaced/`). Neu: echte HUNT-Zeile (Zahl voller Fallen, kein Raten), Tab „Trap N: Empty“, Aufheben-Zeile, Box-Zeilen (Umzug oder neu nach Inventar; Fang aus einer Falle → „From traps“), Klick-Hinweis (die Mod klickt nie), Demo mit echten Zeilen; Dienst: loose als Standard, Probe nennt den Grund bei `json_validate_failed`, cloudCheck ok ab 8 von 10 ohne Preis; Groqs Bedingungen gelesen und ein Satz zu Minderjährigen vorgeschlagen (Besitzer bestätigt, nicht eingebaut). Entscheidungen 86–96, Bericht in docs/BERICHTE.md. Dienst neu ausrollen: Besitzer.

1.0.0-rc.4 = Phase 16 „Der Assistent als eingebaute KI – modern“ (29.11.2026) gebaut und geprüft (239 Unit-Tests, 42 Dienst-Tests; Selbsttest Lauf 20261129-110157: 175/175 Stationen, 114 Prüfungen, 0 Fehler, Guard leer, Sandbox unverändert); Jar mit Cloud-Adresse gebaut (SHA-256 4c17828b…) und am 29.11.2026 um 11:12 in Nebula(1) installiert (einzige Jar, Prüfsumme gleich dem Build; die rc.3 des Planers liegt in `build/libs/replaced/`). Neu: die Assistent-Spalte als Chat „SkyAttribute AI“ (Kopf mit Weg · Modell und Fragen für heute, Blasen, drei Punkte, Einlaufen, Karten, Pillen, Begrüßung, „3 Tipps“, Einwilligung als erste Nachricht, rundes Feld in der Gesprächssprache), abwechslungsreiche Sätze der Mod (31 Fälle, reihum), der Dienst nennt das Modell (`/v1/status`, Feld `model`; ausrollen: Besitzer). Entscheidungen 74–85, Bericht in docs/BERICHTE.md. Vorher-/Nachher-Bilder: `java tools/BeforeAfter.java <neu> <alt>`. **Phase 15** (Fallen-Zeilen, loose als Standard, cloudCheck ab 8 von 10) ist offen: ihr Prompt kam in dieser Sitzung nie an. Davor rc.3 (Planer): set_stock-Ergänzung, Groq Free, mit Cloud-Adresse gebaut und in Nebula(1) installiert.

1.0.0-rc.2 = Phase 14 „Jäger-Werkzeuge und Milestones“ (29.11.2026) gebaut und geprüft (219 Unit-Tests; Selbsttest Lauf 20261129-052836: 151/151 Stationen, 90 Prüfungen, 0 Fehler, Sandbox unverändert), am 29.11.2026 um 06:01 in Nebula(1) installiert (rc.1 entfernt, einzige Jar, Prüfsumme gleich dem Build, ohne Cloud-Adresse). Neu: Fallen (Chatzeile, Hunting Toolkit, Tab-Widget "Shard Traps"; Insel, Stelle, Zeit, platziert/voll/eingesammelt, je Profil), Milestones aus David's Cloak (die des Spiels, **keine Vorhersage**, Entscheidung 48), Shards pro Stunde (Sitzung, je Insel, Reset), eine Zeile in der bestehenden HUD-Karte, Titel "TRAP FULL" (auto/on/off), volle Falle als nächster Schritt (Home, Einfach-Modus, Führung J), Blöcke auf Profile, Assistent (Regeln, Modell-Prompt unverändert), `/skyattribute demo traps|cloak`; der Chat-Leser kennt die echten Fangzeilen (CAPTURE!, CHARM!, LOOT SHARE, "x2"). **Nicht gesehen** (Annahmen, Hypixel-Punkte in TESTEN.md): was das Tab-Widget "Shard Traps" schreibt, eine volle Falle im Toolkit, das Einsammeln im Chat, ob "You sent … to your Hunting Box" zu einer Fangzeile dazukommt. Neue Lern-Dateien gibt es nur von einem echten Server (Entscheidung 61). Entscheidungen 48–62 in docs/ENTSCHEIDUNGEN.md, Bericht in docs/BERICHTE.md, Formate und Annahmen in docs/DATA.md. **Cloud auf Groq Free** (Besitzer, 29.11.2026; Entscheidungen 63–64, 72): Standardgrenzen 10 / 20 / 70 in Dienst und lokalem Lauf, docs/CLOUD-SETUP.md und docs/CLOUD.md auf Free umgeschrieben (Developer nur als Weg zu mehr), Probe, `cloudBench` (auf Free eine Stichprobe bis 34 Fragen) und `cloudCheck` angepasst; 220 Unit-Tests und 41 Dienst-Tests grün, `cloudCheck` lokal ok; der ausgerollte Dienst muss neu ausgerollt werden (Besitzer). **Danach** (Planer, 29.11.2026): `ModelAssistant.complete` setzt ein vom Modell vergessenes `set_stock` dazu, wenn ein Satz „ich hab N <Shard>“ sagt (Entscheidung 73, `ModelStockTest`; `cloudCheck` zählt den ergänzten Plan; 231 Unit-Tests); steckt noch nicht in der in Nebula(1) installierten rc.2-Jar (nicht neu gebaut). Davor (unverändert): 1.0.0-rc.1 gebaut, geprüft (Selbsttest 134/134 ohne Fehler, Lauf 20261129-010232) und am 29.11.2026 um 01:23 in Nebula(1)
installiert (einzige Jar, ohne Cloud-Adresse). Danach Nachtrag Cloud-Diagnose (151 Unit-Tests, 31 Dienst-Tests): Groq lehnte
am ausgerollten Dienst alles mit 403 ab; neu sind User-Agent, Fehlercodes, `node tools/admin.mjs probe`, `counters clear`,
`settings reset`, strict-Schema nach Groq-Doku (docs/CLOUD.md), Zurückgeben abgelehnter Fragen, Tagesdeckel 400 und der
Wechsel zu Mistral (`provider mistral`). Ausgerollt (Groq nimmt das Modell an; Probe „200 ok“), dann zwei Befunde: Plan-Fragen scheitern an 8.000 Token je Minute
(3.335 je Anfrage) und eine an „400 plan“. Darauf Nachtrag Cloud „kleinere Anfrage“: Anleitung 9.310 → 6.969 Zeichen bei gleicher
Quote (qwen3.5:4b 98 %, 144/147; elf Bench-Läufe, `-PbenchPrompt`), der Dienst wartet bei „rate“ höchstens 4 s und fragt einmal neu,
die Probe zeigt Zwischenspeicher, Minuten-Budget und die Zahlen der Ablehnung (`probe all`: alle Formate). Das Ziel „unter 1.500
Token“ ist nicht erreicht (≈ 2.640 strict, ≈ 2.100 json). Dann Nachtrag Cloud „Developer-Stufe, Messung am echten Dienst“ (163
Unit-Tests, 41 Dienst-Tests): Die 8.000 Token je Minute sind der Reiter **Free**, das Konto lief auf Free; der Besitzer wollte auf
Developer (250.000 Token je Minute, keine Token-Grenze am Tag), entschied dann aber für Free (Entscheidung 63), Doku berichtigt (CLOUD-SETUP.md „Groq-Grenzen“), Probe nennt die
Stufe. Neu: Messfrage `POST /v1/admin/ask` im Dienst und `gradlew cloudBench` (`CloudBench`, 147 Sätze am echten Dienst, Bericht
`build/cloud-bench/`). Antwort-Höchstlänge wieder 800 (nach der Messung: größte Länge × 1,5, mindestens 800); Entscheidungen 34–47 in
docs/ENTSCHEIDUNGEN.md. Es wartet auf den Besitzer (Konto bleibt Free, kein Upgrade): `npm test`, `npx wrangler deploy`, ggf. `limits 10 20 70`, `probe`, `probe all`,
cloudCheck und eine Stichprobe `cloudBench -PbenchLimit=34`; dann werte ich aus und setze `max-tokens`. Der Java-Stand dieser Nachträge steckt in rc.2 (in Nebula(1) installiert, ohne Cloud-Adresse). Lange Runde: Nachtrag 11, Phase 13 (KI ohne Einrichtung), Phase 12 (Führung,
Mob-Markierung, Einfach-Modus), Endphase. Berichte: docs/BERICHTE.md; Entscheidungen ohne Nutzer: docs/ENTSCHEIDUNGEN.md;
Zustand je Punkt: docs/ABSCHLUSS.md; Übergabe: docs/UEBERGABE.md. Offen: echtes Fusion-Layout (2 von 4 Zuständen im
learn-Ordner), echter Cloud-Dienst, Hypixel-Prüfliste (ABSCHLUSS.md),
Dauerlauf (weggelassen; `gradlew runSoak -PsoakMinutes=30`). Testliste: `docs/TESTEN.md`.

**Cloud-Dienst seit 30.11.2026 in eigenem Ordner `../SkyGlass-Cloud`** (Wunsch des Besitzers; früher `SkyAttribute/cloud`): ein Dienst für
SkyGlass, SkyAttribute und SkyForge, Worker-Name und Adresse unverändert (`skyattribute-cloud`). Ältere Stellen mit `cloud/` meinen diesen Ordner.
