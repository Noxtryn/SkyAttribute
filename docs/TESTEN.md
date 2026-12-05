# Testliste

Seit Phase 8 testet Claude selbst: `gradlew runAutotest` startet den Entwicklungs-Client (Offline-Konto, Ordner `run/`,
frische flache Testwelt), fährt `/skyattribute selftest` ab (66 Stationen, 9 Themes × Größen, Screenshots, Frame-Zeiten,
Prüfungen der Leser) und beendet das Spiel. Bericht und Bilder: `run/config/skyattribute/selftest/<Zeit>/`.
Kontaktbögen zum Ansehen: `java tools/ContactSheet.java <ordner>`. Unit-Tests laufen bei jedem Build.

Abgehakt = belegt durch Selbsttest (S), Screenshot (B) oder Unit-Test (U). Was nur auf Hypixel oder nur mit der Hand
geht, steht unten in den zwei Restlisten.

## Belegt (Stand Phase 8, Lauf 7)

Fundament und Start
- [x] Spiel startet mit der Mod ohne Absturz, Mixins greifen (PlayerTabOverlayAccessor, FontAccessor, HudTitleMixin) (S)
- [x] `/skyattribute`, `/skya` und Unterbefehle sind registriert (S: Befehlsbaum)
- [x] `settings.json`, Profile, Bestand, Playstyle werden geschrieben und gelesen; die Sandbox lässt echte Dateien unverändert (S: Prüfsummen)
- [x] Shard-Daten laden im Hintergrund (325 Shards, 131 312 Rezepte, ca. 100–220 ms) (S)
- [x] Alle 73 angefragten Kopf-Skins laden; im Titelbild (ohne Item-Komponenten) Kacheln statt Absturz (S, B)
- [x] Keine fehlenden Zeichen in der Schrift (alle Nicht-ASCII-Zeichen aus Oberfläche und Daten geprüft) (S)

Design-System und Rahmen
- [x] Glass, Midnight, Daylight × Small, Normal, Large: Home, Shards, Planner ohne Überlappung, Farben stimmen (B, 27 Bilder)
- [x] Kopfzeile, Seitenleiste (mit „Profile“), Assistent-Spalte, Zurück-Knopf, Suchfeld, Profil-Menü (B)
- [x] Einstellungen: alle vier Tabs; eigene Akzentfarbe zeigt „#40C8E0“ vollständig (B, Fehler aus Lauf 3 behoben)
- [x] Galerie: Bausteine in allen Zuständen (B)
- [x] Menüs und Dialoge: Profil-Menü, „Add goal“, Text-Dialog (Text vollständig, Cursor am Ende) (B)
- [x] Frame-Zeit: eigene Zeichenarbeit im Mittel 0,2–1,7 ms pro Frame, höchstens 7,7 ms beim ersten Frame von Fusion (S)

Lexikon, Fusion, Planer, My Shards, Home
- [x] Shards: Raster, Liste, Suche „fortune“ (43 Treffer), Filter, By stat, „Hunting Fortune“, Abilities (B)
- [x] Shard-Seite mit wenigen Paaren (Rabbit Cat) und vielen (Grove), gescrollt; Knöpfe liegen nicht mehr auf der Familien-Zeile (B, Fehler aus Lauf 3 behoben)
- [x] Fusion: Path 64 Basilisk (Baum, Zusammenfassung), Combine (B); optimale Wege und Rezeptverbrauch (U)
- [x] Planner mit „Max Hunter Fortune“: Overview, Gather, Fuse, Syphon (B); Rechnung, Done-Aktionen, Pure Reptile, Hunter Fortune je Quelle (U)
- [x] My Shards zeigt Herkunft und Alter („from Hunting Box, just now“) und aktualisiert sich bei Änderungen (B, Fehler aus Lauf 3 behoben)
- [x] Home mit und ohne Plan, Recent changes, On this island (B)

Assistent
- [x] Antworten mit Text, Tabelle (Spalten nach Inhalt), Chips, Knöpfen, Vorschau + Apply (B); Apply/Undo, nie Änderung bei Unverstandenem (U)
- [x] Tätigkeiten („ich will slayer machen“ → Boss-Auswahl mit Slayer-Level, „slayer zombie“, „best shards for mining“ …) (U: 53 Sätze, B)
- [x] Profil- und Bestandsfragen („wie viele newt habe ich“, „meine slayer level“, „was fehlt mir noch für hunter fortune“) (U, B)
- [x] Keine Sackgasse: „minign“ → „Did you mean: Mining attributes, Mining Fortune …“ (U, B)
- [x] Plan-Code hin und zurück, kaputter Code abgelehnt (U)

Profil lesen (mit Nachbau-Menüs, klar als „[DEMO rebuild]“ markiert)
- [x] Alle 325 NEU-Shard-Items werden erkannt: über die ID-Zeile, nur über Item-Daten, nur über den Namen (U)
- [x] Nachbau Hunting Box: 28 Shards, Seite 1/3, Anzahlen landen im Bestand (S: Prüfung)
- [x] Nachbau Attribute Menu: 21 Level, an/aus (S: Prüfung)
- [x] Nachbau Slayer-Menü: 6 Bosse mit Level (S: Prüfung)
- [x] Shard als Item im Inventar zählt dazu (5 Newt) (S: Prüfung)
- [x] Chatzeile „You caught a Newt Shard!“ zählt einen dazu (S: Prüfung; Wortlaut ist eine Annahme)
- [x] Profil erkannt → Bestand „default“ gehört diesem Profil (S: Sandbox-Profil „Demo“)
- [x] Seite „Profile“ mit Profil, Shards, Slayer-Level, Sync-Stand (B)
- [x] Hinweis im Spiel „Hunting Box read: … shards“ oben rechts (B)

## Phase 9 – Assistent mit lokalem Modell (belegt)

- [x] Ohne Modell (Ollama läuft, Modell fehlt): Antwort in 0,0–0,1 s von den Regeln, Abzeichen „Local“, Hinweis zum Grund (S, B)
- [x] Settings › Assistant: Mode, Status („Model missing“ / „Ready“), Test, Adresse, Modell, Unload after, CPU only, Denken (B)
- [x] Aufgezeichnete Antworten: gültiges JSON, kaputtes JSON, unbekanntes Werkzeug, fehlende Angabe, Zeitüberschreitung, Abbruch, Denken (U)
- [x] HTTP gegen aufgenommene Ollama-Antworten: NDJSON, Gedankengang getrennt, OpenAI-SSE, Frist, Abbruch, Entladen, kein Server (U)
- [x] Modell-Vergleich: 147 Sätze gegen drei Modelle, Standard qwen3.5:4b (98 % allein, 99 % mit Rückfall) (Bench)
- [x] Antwort-Sätze: Sprache aus den Wörtern, „Apply“ nur bei wartender Änderung, Namen aus den Daten korrigiert (U, Bench)
- [x] Im Spiel: Antwort über die GPU kalt und warm, CPU only, Regeln; Frame-Zeit während der Antwort (S)

## Phase 10 – HUD (belegt in der Testwelt, Nachbau-Region per /skyattribute demo region)

- [x] Ohne angeheftete Ziele zeigt das HUD nichts (S)
- [x] Galatea mit fünf Zeilen, kompakt: Kopf (Region, Plan-%), Icon, Name, have/need, Balken, "+2 more", Fuse/Syphon-Zeilen (S, B)
- [x] Ausführlich: Art und Ort links (ohne den doppelten Shard-Namen), gemessene Rate und Restzeit rechts (S, B)
- [x] Zuwachs über eine Chatzeile: Zahl zählt hoch, Balken gleitet, Glanz bei Effects „Full“ (S, B)
- [x] Fertige Zeile mit Haken, geht nach 4 s weg; „REGION DONE“ / „GOAL DONE“ in der Mitte (S, B, U)
- [x] Bearbeiten-Modus: Karte im Spiel-Bild ziehen, Hinweis oben, Position als Anker + Anteil (B, U)
- [x] Glass, Midnight, Daylight lesbar (B); Zeichenzeit im Mittel unter 0,2 ms (S)
- [x] Seite „HUD“: Vorschau (live/Beispiel), alle Einstellungen, Zeichenzeit (B)
- [x] Logik: Region/Anheften, fertige Zeilen, Next, Rate mit Pausen, Bestand, Region halten, Position (U, 10 Tests)

## Phase 11 – Fusion-Helfer (belegt am Nachbau, /skyattribute demo fusion)

- [x] Warteschlange aus den Fuse-Schritten des Plans in Fusions-Reihenfolge, "done of total", fehlende Zutat mit Menge (U)
- [x] Zähler je Schritt, Sperre am Ziel trotz Rest, Shift lässt einen Klick durch, Fortsetzen nach Unterbrechung (U)
- [x] Doppelte Ausbeute (Pure Reptile) erreicht das Ziel früher; Abweichung von den Daten wird erkannt (U)
- [x] Nachbau in jedem Zustand: leer, erste Zutat, beide, Ergebnisse, Bestätigen; der richtige Slot ist markiert, der Rest dunkler (S, B)
- [x] Hilfstaste: ein Klick je Druck, Halten löst nichts weiter aus; nie auf ein gesperrtes Ziel (S)
- [x] Falsches Ergebnis aufgehalten mit Hinweis am Slot, Shift lässt durch (S, B)
- [x] Bestätigen zählt: Verbrauch und Ergebnis im Bestand, Schritt "1 of 3" (S)
- [x] "PLAN FUSED" nach dem letzten Schritt; gesperrtes Ziel mit Rest an Shards (S, B)
- [x] Fehlende Zutat: "Missing N …", nichts markiert (S, B)
- [x] Nachbau mit anderer Menge: "?" im Panel, Notiz im learn-Ordner (S)
- [x] Unbekanntes Menü mit dem Titel der Maschine: erkannt, nur Text, keine Markierung, Taste und Klicks unberührt (S)
- [x] Settings › Fusion: alle Schalter (B)
- [x] Ender Chest-Seite mit Shard-Items zählt zum Bestand, Herkunft "Ender Chest page 2" (S)
- [x] Hunter Fortune aus beliebigem Menü (ohne "+"), Lager-Titel, Läden zählen nicht (U)
- [x] Assistent: Modus Auto (Prüfung beim Öffnen des Dashboards, still zurück auf die Regeln), Satz aus der Vorlage (S, U)
- [x] Sprache: 42 Gesprächssätze (Grüße, Dank, ok, Hilfe, Smalltalk, gemischt) mit richtiger Art und Sprache; Sprache bleibt im Gespräch; Einstellung und Knöpfe halten sie (U)
- [x] Alle Texte des Assistenten in beiden Sprachen, gleiche Platzhalter (U)
- [x] Eigener Schlüssel gegen nachgebaute OpenAI-Antworten: Antwort, Schlüssel nur im Header, 401/429/kaputt mit kurzem Grund (U)
- [x] Cloud: nur Satz, Kontext und zufällige Kennung; Grenze erreicht = Regeln mit Grund; ohne Einwilligung keine Anfrage (U)
- [x] Schlüssel steht in keiner Datei außer api-key.txt (U); Cloud-Dienst: Prüf-Regeln (node --test)
- [x] Spieler-Chat (Gilde, Party, Co-op, Privat, Allgemein) ändert nie den Bestand und landet nie im learn-Ordner (U)
- [x] „Was kommt als nächstes?“ auf Deutsch: die Schritte des Planers deutsch („Newt auf Level 7 syphonen“), die Oberfläche
  bleibt englisch (U)
- [ ] Hinweis am Slot nie über dem Panel (höchstens so breit wie das Menü, sonst zweizeilig) und nie über dem großen Titel
  „PLAN FUSED“ (Code; im Selbsttest-Bild nicht zu sehen, weil der Hinweis vor der Aufnahme verblasst: Hand)
- [x] Assistent: Hinweis-Zeilen brechen an der Lücke um (nicht „– j / etzt möglich“); der Verlauf bleibt unten, wenn sich
  Hinweise oder Vorschläge nach der Antwort ändern; Bilder der Modell-Stationen zeigen die ganze Antwort (Selbsttest läuft
  nach einer Wartezeit 0,4 s nach) (S, nach dem nächsten Selbsttest)

## Phase 12 – Führung, Mob-Markierung, Einfach-Modus

- [x] Ziele je Insel, „genug“ beendet die Markierung, Stellen lernen und zusammenfassen, nächste Stelle, Mob vor Ort, Fallen zum
  Ort, andere Insel, ehrlicher Text, festgehaltener Shard, Mob-Namen am Schild (U, GuideTest)
- [x] Einstellungs-Dateien aller früheren Versionen laden; alte Nutzer behalten den Expert mode (U)
- [x] Nachgestellter Mob mit Schild hinter einer Glaswand: Umriss, Weg zu Fuß um die Wand, Teleport-Weg; genug → keine Markierung (S)
- [x] Einfach-Modus: erster Start, Home mit einer Handlung in allen Themes, HUD mit nächster Handlung (≤3 Zeilen), kurze
  Einstellungen (S)
- [x] GUI-Skalierung 2 (Home, Planner, Settings), Größen Small/Large (S); Skalierung 4 braucht ein größeres Fenster (Hand)
- [ ] Dauerlauf mit HUD und Führung: Speicher und Frame-Zeit wachsen nicht (gradlew runSoak)

## Phase 13 – KI ohne Einrichtung (0.13.0)

- [x] Dienst: Format, Grenze je Installation, je Adresse (IPv6 je /64), Tagesdeckel, Dienst aus, Mod zu alt, kaputte/langsame
  Antwort des Anbieters, Schalter nur mit Admin-Schlüssel, nichts von Fragen/Adressen im Speicher, keine Konsolen-Ausgabe (cloud: npm test)
- [x] Lokaler Lauf des Dienstes (node dev/local.mjs) mit tools/admin.mjs: aus/an, Mitteilung, Grenzen, Mindestversion, reset
- [x] gradlew cloudCheck gegen den lokalen Lauf: 10/10, Zählung, Grenze je Installation
- [x] Mod: nur v/install/text/context/mod gesendet, genau ein Aufruf je Frage, aus = still, zu alt = gemeldet, langsam = Regeln nach
  der Frist, Zustand mit Rest, ohne Einwilligung keine Kennung (U)
- [x] Einwilligungs-Karte beim ersten Mal (vorher keine Verbindung), „Erlauben“ → Model (cloud), „Nein, lokal bleiben“ → Regeln (S)
- [x] Settings › Assistant: „Online model“ oben mit Zustand („Ready · 40 questions left today“), Advanced zugeklappt (S)
- [x] Dienst aus / zu alt (einmal) / Netz langsam („Offline“ nach 8,0 s) / Tageslimit in der Mod (S)
- [ ] Jar ohne Adresse: Schalter gesperrt, „Not available in this build“ (Hand)

## Nachtrag Endphase – Mod Menu

- [x] Mod läuft ohne Mod Menu: nur `compat.ModMenuEntry` kennt Mod Menu, Einstiegspunkt "modmenu", keine Abhängigkeit (U, S)
- [ ] Mod Menu (Nebula hat 20.0.3): Knopf bei SkyAttribute öffnet das Dashboard; Esc führt zurück zur Mod-Liste (Hand)

## Nachtrag Cloud-Diagnose (29.11.2026)

- [x] Dienst-Tests (`npm test`, 26): jeder Fehler des Anbieters wird zum richtigen Code; die Mod sieht nie dessen Meldung (U)
- [x] Probe nur mit Admin-Schlüssel; zählt, speichert und protokolliert nichts; ohne Schlüssel und Testsatz; höchstens 300 Zeichen (U)
- [x] Anfrage nach Groq-Doku: `max_completion_tokens`, `strict`, Schema umgebaut, User-Agent; Format umschaltbar ohne Ausrollen (U)
- [x] `counters clear` und `settings reset` getrennt; `reset` allein erklärt beides (U, lokaler Lauf)
- [x] Probe im lokalen Lauf gegen nachgestellte Fehler: 403 ohne User-Agent, Sperrseite 1020, Modell gesperrt, Format, Schlüssel
- [x] `wrangler deploy --dry-run`: das Bündel baut (nichts ausgerollt)
- [x] cloudCheck-Fehlertext: „SkyAttribute Cloud HTTP 502: provider error 403 (denied)“ (U, ProviderTest)
- [x] Abgelehnte Fragen zählen nicht (key, denied, model, format, rate, busy, unreachable), beantwortete und Fristen schon; nie
      unter null, nicht über den Tag hinweg; sechs gleichzeitige Fragen bei Grenze 3 ergeben genau drei Aufrufe (U)
- [x] Tagesdeckel 400 als Standard (wrangler.toml, store.js, lokaler Lauf)
- [x] `provider mistral` / `provider groq`: Adresse, Modell, `max_tokens`, eigener Schlüssel `MISTRAL_KEY`; Mistrals Fehlerformen
      (422 `detail`, 400 `object: error`) werden gelesen (U, lokaler Lauf)

## Nachtrag Cloud: kleinere Anfrage, Warten bei „rate“ (29.11.2026)

- [x] modelBench mit der neuen Anleitung (6.969 statt 9.310 Zeichen): 98 % (144/147) wie vorher; Gesprächssätze 40 von 42 (vorher 41) (S)
- [x] Dienst-Tests (34): bei „rate“ mit Wartezeit einmal warten und neu fragen, die Frage zählt einmal; gar nicht warten bei Tagesgrenze,
      zu langer Wartezeit, zu großer Anfrage (413) und zu knapper Frist; nach dem zweiten Misserfolg wird die Frage zurückgegeben (U)
- [x] Probe: zweite gleiche Frage (Zwischenspeicher), Minuten-Budget, Zahlen der Ablehnung (Limit, Used, Requested); wartet höchstens
      20 s je Schritt und 45 s zusammen; `probe all` fragt auch loose und json (U, lokaler Lauf)
- [x] Wartezeit, Zahlen und Tagesgrenze werden aus Kopfzeile und Meldung gelesen, ohne Text des Anbieters weiterzugeben (U)
- [ ] Nach dem Ausrollen (`npm test`, `npx wrangler deploy`): `node tools/admin.mjs probe` → „Cache: … %“ und „A question counts about …
      tokens“; wird eine Frage abgelehnt: „At the door the provider counted …“ (Höchstlänge der Antwort mit oder ohne)
- [ ] `node tools/admin.mjs probe all`: Token je Format (strict, loose, json) vergleichen; dann entscheiden, ob `schema json` reicht
- [ ] cloudCheck: Trefferquote bleibt (9 oder 10 von 10) mit der kürzeren Anleitung
- [ ] Zehn Fragen kurz hintereinander (cloudCheck): kaum noch „rate“; sonst zeigt die Probe, ob der Zwischenspeicher greift
- [ ] Nebula: nichts installiert; die Jar hat die kürzere Anleitung auch für lokale Modelle (nach Freigabe ausprobieren)

## Nachtrag Cloud: Developer-Stufe, Messung am echten Dienst (29.11.2026)

- [x] Dienst-Tests (41): Messfrage `/v1/admin/ask` nur mit Schlüssel, zählt und speichert nichts, eigene Höchstlänge (höchstens 4.000),
      Plan mit Token, Abbruchgrund, Stufe und Minuten-Budget; Fehler mit Art; abgeschnittener Plan mit Länge; Warten bis 20 s (U)
- [x] Stufe aus `x-ratelimit-limit-tokens`: unter 50.000 Free, sonst Developer, nur bei Groq; die Probe nennt sie, bei „400 plan“ auch
      die Zeichenzahl vor dem Abbruch, nie den Text (U)
- [x] Unit-Tests der Mod (163), darunter `CloudBenchTest` (12): was gesendet wird (nur Satz, Kontext, Höchstlänge, Admin-Schlüssel),
      Warten nach den Rate-Kopfzeilen, Abbruch bei Free-Größe und nach fünf Fehlern, Bericht ohne Adresse und Schlüssel (U)
- [x] `gradlew cloudBench -PbenchLimit=6` gegen den lokalen Dienst mit dem lokalen Modell (nicht Groq): Weg Dienst → Anbieter → Mod
      → Bericht, Fehlerzeilen mit Art, Denk-Token, Kosten (S, lokaler Lauf)
- [ ] Besitzer: das Groq-Konto bleibt **Free** (kein Upgrade, ENTSCHEIDUNGEN.md Nr. 63); unter Settings › Limits steht bei `openai/gpt-oss-20b` 8K Token/min
- [x] Kein Ausgabenlimit nötig (gibt es auf Free nicht)
- [ ] `npm test`, `npx wrangler deploy`, `node tools/admin.mjs limits 20 40 500` (schon gesetzt, 29.11.2026), `node tools/admin.mjs probe`: Zeile „Account: Groq Free
      (8000 tokens per minute), the plan this service is meant for …“
- [ ] `node tools/admin.mjs probe all`: Token je Format (strict, loose, json); „Cache: … %“
- [ ] `.\gradlew cloudCheck -PcloudUrl=<adresse> -PcloudLimits=true`: 9 oder 10 von 10, „Counting … ok“, „Limit per installation: ok“ (nach zwei Läufen am Tag
      braucht es `counters clear`: Grenze je Adresse 40)
- [ ] `.\gradlew cloudBench -PbenchLimit=34` (auf Free die Stichprobe; den ganzen Lauf gibt es nur mit Developer): Trefferquote Cloud gegen lokal (98 %),
      größte Länge, Vorschlag für `max-tokens`, Zahl der „plan“-Fehler
- [ ] `node tools/admin.mjs max-tokens <vorschlag>` gesetzt; danach noch ein Lauf: keine „plan“-Fehler mehr
- [x] Auf Free (Sollzustand): die Probe nennt „Groq Free … the plan this service is meant for“; `cloudBench` mit mehr als 34 Sätzen bricht nach der ersten
      Antwort ab und nennt `-PbenchLimit=34`, kleinere Läufe gehen (U, CloudBenchTest)

## Nachtrag Cloud auf Groq Free, Grenzen 10 / 20 / 70 (29.11.2026)

- [x] Dienst-Tests (41) mit den neuen Standardwerten grün (die Tests setzen ihre eigenen Grenzen) (U)
- [x] Unit-Tests der Mod (220), darunter `CloudBenchTest` (13): der ganze Lauf auf Free bricht mit Hinweis `-PbenchLimit=34` ab, eine Stichprobe
      von 20 Sätzen läuft und nennt ihren Verbrauch (U)
- [x] `node dev/local.mjs` (aufgezeichnete Antworten, kein Netz) und `gradlew cloudCheck -PcloudUrl=http://127.0.0.1:8787 -PcloudLimits=true`: Grenze je
      Installation 10, 10 von 10, „Counting: left 10 -> 0 … ok“, „Limit per installation: ok – 0 more answered, then refused (429)“ (S, lokaler Lauf)
- [ ] ~~Nach dem Ausrollen: `node tools/admin.mjs status` zeigt 10 / 20 / 70; nach 10 Fragen einer Installation antwortet die Mod mit den Regeln~~
      ersetzt durch „Nachtrag Tagesgrenzen 20 / 40 / 500“ (unten)

## Phase 14 – Jäger-Werkzeuge (1.0.0-rc.2)

- [x] Fallen: Chatzeile (echt, mit und ohne Farben), Toolkit (echte platzierte und freie Falle, volle/leere/unbekannte Wörter), Tab-Widget
  in vier Schreibweisen, Buch: Nummern, „(k/5)“, Toolkit verbindlich, Tab nur auf der eigenen Insel, nie von „voll“ zurück ohne „leer“,
  Speichern/Laden (U, HuntTest)
- [x] Milestones aus David's Cloak (die sieben echten Einträge, „3k“, „Max level reached!“, unbekannte Form → learn), Speichern (U)
- [x] Shards pro Stunde: erster Fang startet nur die Uhr, Pause über 15 min und Inselwechsel zählen nicht, je Insel, Reset (U)
- [x] Fangzeilen CAPTURE!, CHARM!, LOOT SHARE, „caught x2“, „… x2“ hinten; „You sent … to your Hunting Box“ zählt nicht (U, HuntChatTest)
- [x] Assistent: „sind meine Fallen voll“, „wie weit bin ich bei den Milestones“, „wie viele Shards pro Stunde“ und englisch aus gelesenen
  Werten; ohne Werte nennt er das Menü; „keine Fallen“ bleibt ein Playstyle (U, HuntAssistantTest)
- [x] Nachbau `/skyattribute demo traps` (echte Chatzeile, Tab-Block im angenommenen Wortlaut, Toolkit im echten Format) und `demo cloak`
  (sieben Einträge im echten Format) werden von den echten Lesern gelesen (S)
- [x] HUD: Zeile „Traps 2/5 · 1 full“ auf der Insel mit Fallen (ausführlich und im Einfach-Modus), Sitzungszeile nur ausführlich und im
  Expert mode; mittlere Zeichenzeit unter 0,2 ms (S)
- [x] Titel „TRAP FULL“ nur beim Übergang auf „voll“, nie beim Laden des Profils; Schalter auto/on/off (S)
- [x] Profile: Blöcke „Traps“, „Milestones“ (sieben Zeilen mit Balken), „Shards per hour“ mit „Reset“, in allen drei Themes (S)
- [x] Führung (J) zur nächsten vollen Falle mit Stelle; ohne Stelle ehrlicher Text; Schalter „Lead to full traps“ aus → wieder Shards (S)
- [x] Einfach-Modus: Home und HUD-Kopfzeile nennen die volle Falle als nächsten Schritt; HUD ohne Sitzungszeile (S)
- [ ] Keine Datei im learn-Ordner für die Platzier-Zeile (bekannt), für Fangzeilen (jetzt bekannt) und für Toolkit/Cloak ohne Neues (Hand)

## Nur auf Hypixel prüfbar

- [ ] Profilname aus der Tab-Liste („Profile: …“) wird erkannt; Seite „Profile“ zeigt ihn, „My Shards“ zeigt „Profile …“
- [ ] Echte Hunting Box: Titel wird erkannt, Anzahl je Shard stimmt (Stapel, Name oder Lore-Zeile?), Seiten „x of y“ im Sync-Stand
- [ ] Echtes Attribute Menu: Level je Attribut und an/aus stimmen
- [ ] Chat beim Fangen (Lasso/Netz, Falle, Charm), Fusion und Syphon: Bestand ändert sich passend
- [ ] Skill-Level (Hunting) und Hunter Fortune aus Tab-Liste/Stats; Planner übernimmt sie (solange nicht von Hand geändert)
- [ ] Slayer- und Skill-Menü: Level je Boss bzw. Skill
- [ ] Knopf „Open Hunting Box“ öffnet die Box (Befehl `/huntingbox` ist eine Annahme)
- [ ] Insel aus Tab-Liste/Scoreboard (Seite „Profile“ › Island)
- [ ] Nach einer Runde: Ordner `config/skyattribute/learn/` an Claude geben (Formate, die nicht ganz verstanden wurden)
- [ ] Attribute Menu (über die Truhe oben in der Hunting Box): alle 12 Seiten lesen, Level und an/aus stimmen, Sync zeigt fehlende Seiten
- [ ] HUD auf echten Inseln: Region aus „Area:“ (Galatea, Dwarven Mines …), Halt beim Inselwechsel, kein Flackern
- [ ] HUD neben SkyGlass: links mittig überdeckt keine SkyGlass-Karte (Scoreboard rechts, Karten an der Hotbar)
- [ ] Gemessene Rate nach einigen Fängen („36/h*“ im HUD, „(measured)“ im Planer)
- [ ] HUD bei offenem Chat sichtbar, bei anderen Menüs nur mit „In menus“; F1 und F3 blenden es aus
- [ ] `/skyattribute dump`: Zeile „server command /skya known by server“ (auf Hypixel muss dort „no“ stehen)
- [ ] Zusammen mit SkyGlass: Strg+Shift+A (SkyAttribute) und Strg+Shift+D (SkyGlass) stören sich nicht
- [ ] Mass Syphon: danach stimmt der Bestand, sobald die Hunting Box wieder offen war; keine Lern-Datei für die Chatzeile
- [ ] Lern-Ordner nach einer Runde: Läden, Toolkit, Ender Chest, Milestones nur noch einmal je Titel; Stats-Menü gar nicht mehr
- [ ] Fusion Machine (auch über Kyshas Abiphone): Panel erscheint neben dem Menü; learn-Ordner bekommt je Zustand eine Datei
- [ ] Fusion im Chat (Wortlaut unbekannt): Bestand und Schritt zählen mit; sonst korrigiert die Hunting Box beim nächsten Öffnen
- [ ] Hinweis "You can fuse 12 × Newt" kommt einmal, wenn die Zutaten eines Schritts beisammen sind
- [ ] Ender Chest, Rucksäcke, Truhen: Shard-Items zählen zum Bestand (My Shards: "Ender Chest page 2, 3 h ago"); Läden nicht
- [ ] Hunter Fortune in einem Menü oder Tab-Widget: Planner zeigt "Read from …", sonst "Not read yet"
- [ ] Assistent mit eigenem Schlüssel (Groq/Mistral/Gemini): echte Antwort, Abzeichen "Model (cloud)", Test-Knopf
- [ ] SkyAttribute Cloud ausrollen (docs/CLOUD.md), Adresse eintragen, Einwilligung, Grenze erreichen
- [ ] **Falle platzieren:** die Chatzeile erscheint; „Traps 1/5“ im HUD auf dieser Insel (detailed und simple); Seite Profile › Traps zeigt
  Nummer, Insel und „placed … ago“; in `learn/` liegt `trap-object-…` (was neben dir auftauchte, oder „none“)
- [ ] **Falle wird voll:** was zeigt der Tab („Shard Traps“-Widget in „Widgets on <Insel>“ einschalten)? Der Block liegt in `learn/tab-shard-traps-…`;
  Titel „TRAP FULL“ erscheint einmal; HUD „· 1 full“; Home „Next steps“ nennt die Falle; J führt zur Stelle
- [ ] **Falle einsammeln:** danach verschwindet sie aus HUD und Liste (Toolkit öffnen oder Tab); eine Chatzeile dazu liegt in `learn/chat-…`
- [ ] **Toolkit öffnen:** Nummern stimmen (aus „Huntrap #N“), „Toolkit read: 2 traps placed“; eine volle Falle zeigt ihren Wortlaut in
  `learn/menu-…` (Datei „toolkit-extra“); „leer“ stuft zurück
- [ ] **David's Cloak öffnen:** sieben Zeilen auf Profile › Milestones mit Stufe, Zahlen und Balken; „Max“ grün; Alter „Read … ago“
- [ ] **Fangzeilen:** CAPTURE!, CHARM!, LOOT SHARE, „caught x2“ zählen im Bestand und in „Shards per hour“ (Profile, HUD ausführlich); kommt „You sent …
  to your Hunting Box“ zusätzlich zu einer Fangzeile? (Dann stimmt die Entscheidung, sie nicht zu zählen; sonst melden)
- [ ] Zusammen mit SkyGlass: Titel „TRAP FULL“ im Modus „Auto“ aus (SkyGlass hat „HUNTRAP #n“); mit „On“ beide

## Nur mit dem echten Dienst prüfbar (Phase 13)

- [x] Ausrollen bei Cloudflare (vom Nutzer, 29.11.): Status ON, Zählen und Grenzen greifen, Admin-Schlüssel geht
- [ ] Nach dem neuen Ausrollen `node tools/admin.mjs probe`: Schritt 1 (ohne User-Agent) gegen Schritt 2 zeigt, ob das 403 daran hing
- [ ] Probe Schritt 4 „valid plan“: Groq nimmt das strict-Schema an (sonst zeigt die Probe, ob `loose` oder `json` geht)
- [ ] Groq nimmt reasoning_effort so an; echte Zeiten und Token (Probe); auf Free gibt es kein Spend Limit
- [ ] gradlew cloudCheck -PcloudUrl=<adresse> gegen den echten Dienst; Fehler zeigen „provider error …“ mit Code
- [ ] `counters clear` und `settings reset` gegen den echten Dienst
- [ ] Eigener Schlüssel bei Groq (User-Agent `SkyAttribute-Mod/1.0`): Test-Knopf „Ready“, kein 403
- [ ] Ein abgelehnter Aufruf beim echten Dienst ändert „left“ nicht (z. B. mit falschem Modellnamen kurz probieren)
- [ ] Nur bei Bedarf: Mistral-Schlüssel ablegen, `provider mistral`, `probe` (strict angenommen?), cloudCheck-Trefferquote;
      Training in der Mistral-Konsole aus

## Nur mit der Hand prüfbar (kurz)

- [ ] Taste **K** öffnet und schließt das Dashboard; Esc schließt erst Menü/Dialog, dann das Dashboard
- [ ] Maus-Zurück-Taste und Alt+Links; Strg+F ins Suchfeld; Pfeil hoch im Assistenten
- [ ] Zwischenablage: „Copy plan code“ / „Import plan code…“, Strg+C/V in Feldern
- [ ] „Open wiki“ über Minecrafts Link-Dialog
- [ ] GUI-Skalierung 2 und 4 (der Selbsttest lief mit 3)
- [ ] Assistent mit Modell: „Stop“ während einer Antwort; Ollama beenden → nächste Antwort „Local“ mit Grund
- [ ] Settings › Assistant: Adresse außerhalb dieses PCs → Warnung „Data leaves your computer“, erst nach OK gespeichert
- [ ] HUD-Bearbeiten bei GUI-Skalierung 2 und 4: Karte bleibt im Bild, Position stimmt nach dem Neustart
- [ ] Hilfstaste in Steuerung umbelegen (Leertaste teilt sie sich mit Springen; im Spiel ohne Wirkung)
- [ ] Assistent im Modus Auto ohne Ollama: Antworten von den Regeln ohne Hinweis; mit Ollama: Abzeichen "Model"
- [ ] Settings › Assistant: Schlüsselfeld zeigt Sternchen; "Allow sending" zeigt den Dialog; "Stop sending" nimmt es zurück
- [ ] "hallo", dann englische Frage: Sprache wechselt erst bei klarem Englisch; Vorschläge unter dem Feld in der Gesprächssprache

## Nachtrag set_stock (29.11.2026)

- [x] Die Mod ergänzt ein vergessenes `set_stock` bei „ich hab 40 newts und will hunter fortune maxen“ (und englisch); nichts bei Fragen („do i have …“),
  Zeitangaben, unklaren Namen, Rückfrage des Modells und wenn das Modell es hat; zwei Aussagen in einem Satz; durch den ganzen Assistenten
  (eine Vorschau mit beiden Aufrufen, Apply/Undo), durch `understand` (Bench) und durch `cloudCheck.toolsFor` (U, `ModelStockTest` 11)
- [ ] `.\gradlew cloudCheck -PcloudUrl=<adresse>` gegen den echten Dienst: bei dem Satz steht „[the mod adds [set_stock], the service left it out]“, und
  die Trefferquote liegt bei 10 von 10

## Phase 16 – SkyAttribute AI als Chat (1.0.0-rc.4)

- [x] Leerer Chat: Symbol, Begrüßung, drei Vorschläge in der Sprache des Gesprächs, Platzhalter „Frag die KI…“ (S)
- [x] Kopf ohne Modell: grauer Punkt, „Offline · einfache Antworten“; Antwort der Regeln mit „einfache Antwort“ darunter (S)
- [x] Kopf Cloud: grüner Punkt, „Online · GPT-OSS 20B“ (Name aus dem Status des Ersatz-Dienstes), rechts die Fragen für heute (S)
- [x] Kopf lokal: blauer Punkt, „Lokal · Qwen 3.5 4B“ (Ersatz für Ollama) (S)
- [x] Nichts liegt im Kopf übereinander, in jeder Chat-Station (S, `headerClear`)
- [x] „3 Tipps“ zu und auf (S)
- [x] Einwilligung als erste Nachricht, ganz sichtbar, vorher nichts gesendet; in Glass, Midnight, Daylight, bei 640 × 380 und GUI-Stufe 4 (S)
- [x] Denken: drei Punkte, Senden wird Stopp (S)
- [x] Einlaufen bei der Hälfte angehalten (Full); Effects Off zeigt alles sofort (S)
- [x] Lange Antwort mit Karte: die Frage bleibt oben im Blick, Zeilen brechen um („Hunting (Pocket Black Hole)“ statt „Hunting (Pocket…“) (S)
- [x] Echte GUI-Stufe 4 (Fenster 1600 × 960), auch für die alten Stationen „Scale 4“ (S)
- [x] Vorher-/Nachher-Bilder je Station (`java tools/BeforeAfter.java <neu> <alt>`)
- [x] Modellnamen (U, `ModelNamesTest`), Abwechslung und deutsche Vorschläge (U, `TextsVariantTest`), Status nennt das Modell (U, `ProviderTest`;
  Dienst-Test „status names the model …“)
- [ ] Mit der Hand: Klick auf eine einlaufende Antwort zeigt alles; Enter im leeren Feld ebenso
- [ ] Mit der Hand: Pfeil hoch holt die letzte Frage; Stopp bricht eine Antwort des Modells ab
- [ ] Mit der Hand: Tooltips an Statuszeile, Zähler, „Neuer Chat“
- [ ] Echter Dienst (Besitzer, nach dem Ausrollen): Kopf zeigt „Online · GPT-OSS 20B“ (vorher nur „Online“) und die Fragen für heute
- [ ] Mit echtem Ollama: „Lokal · Qwen 3.5 4B“ und eine Antwort mit Einlaufen

## Phase 15 – Fallen-Zeilen, Cloud-Feinschliff (1.0.0-rc.5)

- [x] HUNT-Zeile (echt, mit Farbcodes) → Zahl; ohne Zahl → 1; `[Click here to collect them.]` und die Aufheben-Zeile erkannt; keine Lern-Datei
  mehr dafür (U, `HuntLinesTest`)
- [x] Tab „Trap 1: Empty“ (echt, fünf Zeilen und eine Zeile) gelesen; unbekannter Text lässt „voll“, nur „Empty“ setzt zurück (U)
- [x] HUNT mit gleich vielen Fallen: alle voll; mit mehr: nur die Zahl („Traps 5/5 · 4 full“, „Collect 4 full traps“), keine Führung zu
  geratenen Fallen; ohne bekannte Fallen: kommen ohne Insel dazu; Aufheben zählt herunter; speichern/laden (U)
- [x] Box-Zeile: Umzug (Inventar verliert sie davor oder danach), neu (kein Verlust), Fang aus einer Falle (Aufheben davor oder danach),
  derselbe Fang wie eine CAPTURE-Zeile, Menü offen wartet (U, `BoxSendsTest`); echte Zeilen gelesen (U, `HuntChatTest`)
- [x] Assistent nennt die HUNT-Zahl und den Klick-Hinweis, deutsch und englisch (U, `HuntAssistantTest`)
- [x] Demo „traps“ mit den echten Zeilen (Platzieren, Tab, HUNT, Klick-Zeile, Box-Zeile, Aufheben), HUD „Traps 2/5 · 1 full“ und „Collect 1 full
  trap“, HUNT „2 caught something“ → „TRAP FULL“ / „Collect 2 full traps“, Einsammeln mit echter Box-Zeile → „Traps 1/5 · 1 full“, „From traps“ (S)
- [x] Dienst: loose ist Standard, Groq-Voreinstellung loose, Grund bei `json_validate_failed` (Dienst-Tests); cloudCheck ok ab 8 von 10 (U)
- [ ] Hypixel: HUNT-Zeile kommt → HUD zeigt „· N full“, Titel „TRAP FULL“, Home „Collect N full traps“
- [ ] Hypixel: Klick auf die HUNT-Zeile (selbst) → je Falle Box-Zeile und Aufheben-Zeile; „From traps“ zählt mit, die HUNT-Zahl sinkt
- [ ] Hypixel: Wie heißt eine volle Falle im Tab-Widget? (Lern-Datei `tab-…` mit einer Zeile, die nicht „Empty“ ist)
- [ ] Hypixel: Shards aus dem Inventar in die Box (Umzug): das Gesamt bleibt gleich, die Sitzung zählt nichts
- [ ] Besitzer: Dienst neu ausrollen, `node tools/admin.mjs status` zeigt „Provider: groq“ und „format loose“; `cloudCheck` endet mit „Result: ok“

## Nachtrag Tagesgrenzen 20 / 40 / 500 (29.11.2026)

- [x] Besitzer: `node tools/admin.mjs limits 20 40 500` im Dienst gespeichert, `status` bestätigt (laut Planer)
- [x] Dienst-Tests (45): `wrangler.toml` und der Rückfall in `store.js` nennen 20 / 40 / 500; `freeCapacity`/`freeLimits`: mit Zwischenspeicher
  (≈ 180 Token je Frage) 30 je Minute und 1.000 am Tag, es begrenzen die Anfragen, Empfehlung 20 / 40 / 500; kalt (≈ 2.484 Token) 3 und 80,
  es begrenzen die Token, Empfehlung 20 / 40 / 80 (U)
- [x] `node tools/admin.mjs probe` gegen den echten Dienst-Code mit Ersatz-Anbieter und Groq-Adresse (nur 127.0.0.1, kein Netz): warm „about 30
  questions per minute and 1,000 per day: Groq's requests per minute and per day set the limit, not the tokens“, „Recommended daily limits:
  20 / 40 / 500“; kalt „about 3 questions per minute and 81 per day“, „20 / 40 / 80“ mit Hinweis, die Probe zu wiederholen (S, lokaler Lauf)
- [x] Unit-Tests der Mod (258); `node dev/local.mjs` (Standard jetzt 20 / 40 / 500) und `gradlew cloudCheck -PcloudUrl=http://127.0.0.1:8787
  -PcloudLimits=true`: „limit per installation 20“, 10 von 10, „Counting: left 20 -> 10 … ok“, „Limit per installation: ok - 10 more answered,
  then refused (429)“, „Result: ok“ (S, lokaler Lauf)
- [ ] Besitzer: `node tools/admin.mjs probe` am echten Dienst nennt Groqs Grenzen (30 RPM, 1.000 RPD, 8K TPM, 200K TPD) und „Recommended daily
  limits: 20 / 40 / 500“
- [ ] Mod mit echtem Dienst: nach 20 Fragen einer Installation antworten die Regeln („Daily limit reached, simple answer“)

## rc.15 (5.12.2026, im SkyGlass-Workspace): „Wie bekomme ich diesen Shard“ und SkyGlass' Shard-Liste

- [x] Unit-Tests: `HowGetTest` (die Frage der Shard-Liste findet den Shard; Stand mit „Für Level N fehlen …, bis Level 10 insgesamt …“;
  „genug für Level …“ und „schon auf Level 10“; Fusionen mit Spalte „Jetzt“ aus dem Bestand zuerst; nie „kaufen“), alle Assistent-Tests grün
- [ ] Hypixel: in SkyGlass' Liste neben der Hunting Box auf eine Zeile klicken → SkyAttribute öffnet auf der Seite des Shards und fragt
  „Wie bekomme ich diesen Shard: …?“; die Antwort zeigt Stand, Fangorte, Fusionen (Jetzt) und den günstigsten Weg, ohne Bazaar/AH
- [ ] Hypixel: Brücke „shard-needs“ – die Liste in SkyGlass zeigt nach dem Durchblättern der Box alle Seiten, auch nach einem Neustart
