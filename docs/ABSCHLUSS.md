# Abschluss: jeder Punkt mit Zustand (Stand 1.0.0-rc.2, 29.11.2026)

Zustand: **erledigt** (gebaut und geprüft, Unit-Test oder Selbsttest), **offen** (noch zu tun, mit Grund), **Hypixel** (nur auf
Hypixel prüfbar), **Dienst** (nur mit dem echten Cloud-Dienst prüfbar), **Nutzer** (Entscheidung oder Handgriff des Nutzers).

| Bereich | Punkt | Zustand |
|---|---|---|
| Daten | Shard-Daten (NEU-REPO, SkyShards), Suche, Lexikon | erledigt; Quellen am 29.11. geprüft, unverändert |
| Daten | Herkunft der SkyShards-Fusionsliste (Wiki, CC BY-NC-SA) | Nutzer hat entschieden; ehrlich in THIRD_PARTY.md |
| Daten | Orte aus SkyHanni-Karten für die Führung | erledigt: 89 von 229 Shards mit Insel-Fundort haben eine Stelle aus den Karten, 140 keine (gelernte Stellen füllen nach) |
| Planer | Ziele, Plan ohne Bazaar, nächste Schritte, Raten | erledigt |
| HUD | Karte, Region, Raten, Titel, Einfach-Modus (nächste Handlung, ≤3 Zeilen) | erledigt; echte Inseln: Hypixel |
| Leser | Hunting Box, Attribute Menu, Slayer, Skills, Tab, Lager, Hunter Fortune | erledigt am Nachbau; echte Menüs: Hypixel |
| Leser | Chatzeile einer echten Fusion | offen: Wortlaut unbekannt, im learn-Ordner nicht aufgetaucht |
| Leser | Spieler-Chat nie lesen, nie lernen | erledigt (Test) |
| Leser | Rucksack-Titel „<Name> Backpack (Slot #n)“, Ender Chest „(1/9)“ | erledigt nach Antwort des Planers (Wort „Backpack“ nötig) |
| Fusion | Helfer, Schutz, Hilfstaste, Zählen, Titel | erledigt am Nachbau |
| Fusion | Echtes Layout („Fusion Box“, „Shard Fusion“, …) | offen: 2 von 4 Zuständen im learn-Ordner; Nutzer klickt eine ganze Fusion durch |
| Assistent | Regeln DE/EN, Sprache bleibt, 42 Gesprächssätze | erledigt (Regeln 42/42, Modell 41/42) |
| Assistent | Lokales Modell (Ollama), 147 Sätze | erledigt: 98 % nur Modell |
| Assistent | Eigener Schlüssel (Groq/Mistral/Gemini) | erledigt gegen nachgebaute Antworten; echte Anbieter: Nutzer (Schlüssel) |
| Cloud | Mod-Seite (Karte, Schalter, Zustand, Fristen, aus, zu alt, Grenze) | erledigt (Unit-Tests, Selbsttest mit Ersatzdienst) |
| Cloud | Dienst (Format, Grenzen 20 / 40 / 500, aus, zu alt, kaputte Antwort, keine Protokolle) | erledigt (45 Tests, lokaler Lauf, cloudCheck lokal mit Grenz-Test bei 20 je Installation) |
| Cloud | Grenzen 20 / 40 / 500 (Probe: 95 % aus dem Zwischenspeicher, ≈ 180 Token je Frage; auf Free begrenzen 30 Anfragen je Minute und 1.000 am Tag) | im Dienst gespeichert (Besitzer, 29.11.2026, `status` bestätigt); die Probe rechnet aus der Messung und empfiehlt sie |
| Cloud | Neu ausrollen (Format loose, Modell im Status), echte Zeiten; Konto Free gewählt: keine Kosten, kein Spend Limit | Dienst / Nutzer (docs/CLOUD-SETUP.md) |
| Führung | Weg (Walk/Teleport), Budget je Tick, neu planen | erledigt in der Testwelt (Weg um eine Glaswand, ≤0,97 ms je Tick); echte Inseln: Hypixel |
| Führung | Mob-Markierung nur sichtbar, „genug“ beendet sie | erledigt (Test, Selbsttest) |
| Führung | Gelernte Stellen je Profil | erledigt (Test); echte Fänge: Hypixel |
| Jäger-Werkzeuge | Fallen (Chat, Toolkit, Tab-Widget), Milestones (David's Cloak), Shards pro Stunde, HUD-Zeile, Titel, Führung, Profile-Blöcke, Assistent | erledigt am Nachbau (Unit-Tests, Selbsttest); das Tab-Widget, eine volle Falle im Toolkit und das Einsammeln sind nicht gesehen: Hypixel |
| Einfach-Modus | Erster Start, Home, Seitenleiste, „Wofür“-Zeile, Einstellungen ≤10, HUD | erledigt (Selbsttest, alle Themes) |
| Einfach-Modus | Leer-Zustände mit Knopf auf jeder Seite | teilweise: Home, Planner, Shards, My Shards haben Text und Knopf; einige Planner-Unterlisten nur Text |
| Oberfläche | Themes, Größen, GUI-Skalierung 2/3/4 | erledigt für 2 und 3 und alle Größen (Selbsttest); 4 braucht ein Fenster ab 1280×960, im 1600×900-Test nicht erreichbar: Hand; sehr kleine Fenster: Hand |
| Netz/Datenschutz | NETWORK.md, keine weiteren Verbindungen, Schlüssel nur in seiner Datei | erledigt |
| Hypixel-Regeln | Liste der Auslöser, nichts klickt von selbst, nur sichtbare Markierung | erledigt (docs/HYPIXEL-REGELN.md) |
| Lizenzen | Texte aller Quellen in der Jar, THIRD_PARTY.md | erledigt |
| Veröffentlichung | README, CHANGELOG, MODRINTH.md, RELEASE.md, Metadaten, 1.0.0-rc.1 | erledigt (nicht veröffentlicht) |
| Veröffentlichung | Mod-Menu-Eintrag | erledigt (compileOnly, ohne Mod Menu getestet); der Knopf in Mod Menu selbst: Hand (Nebula hat Mod Menu 20.0.3) |
| Robustheit | ohne Netz, ohne Ollama, Dienst aus, kaputte Dateien | erledigt (Tests, Selbsttest); andere Server/neben SkyGlass: Hypixel/Hand |
| Leistung | Frame-Zeit je Seite, HUD, Fusion-Panel, Wegsuche, Start (150 ms), Dauerlauf | erledigt (Zahlen im Endbericht); Dauerlauf offen: weggelassen auf Wunsch (Entscheidung 17) |
| Sicherung | Git-Commit je Phase | offen: kein Repository (Entscheidung 1) |

## Nur auf Hypixel prüfbar (Kurzliste in der Reihenfolge beim Spielen, ~15 Minuten)

1. Spiel starten, K: erster Start (Einfach-Modus nur bei neuer Einstellungs-Datei; sonst Expert mode wie bisher).
2. Tab-Liste: Profilname, Insel, Hunter Fortune werden gelesen (Profile-Seite).
3. `/huntingbox` (oder Knopf): Bestand stimmt je Shard; Seiten „x of y“.
4. Attribute Menu über die Truhe in der Hunting Box: Level und an/aus.
5. Einen Shard fangen: Chatzeile zählt; HUD-Zeile steigt; Stelle wird gelernt.
6. Auf der Insel J: Linie zum nächsten Ziel, Ziel-Mob mit Umriss (nicht durch Wände), Pfeil und Meter im HUD.
7. In Settings „Way for: Teleport“: Linie durch die Luft.
8. Planner: „Show the way“ bei einem anderen Shard: Führung wechselt.
9. Inselwechsel: HUD hält kurz, Führung sagt „Go to …“, wenn hier nichts fehlt.
10. Ender Chest und ein Rucksack öffnen: Shards zählen mit Herkunft.
11. Fusion Machine: Panel erscheint; eine ganze Fusion durchklicken (learn-Ordner bekommt alle Zustände).
12. Chatzeile der Fusion im learn-Ordner? (für den Leser)
13. Mass Syphon, danach Hunting Box: Bestand stimmt.
14. Neben SkyGlass: HUD überdeckt nichts; Strg+Shift+A und Strg+Shift+D stören sich nicht.
15. Am Ende `config/skyattribute/learn/` an Claude geben.
