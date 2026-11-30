# Übergabe: SkyAttribute auf zwei Seiten

## Aufbau

Reine Client-Mod für Fabric, Minecraft 26.2, Java 25. Ein Einstiegspunkt (`dev.skyattribute.SkyAttribute`) registriert
Befehle, Tasten, den Tick und die Bildschirm-Ereignisse. Alles, was zeichnet oder tickt, läuft über `util.Guard`: Ein Fehler
schaltet nur seinen Teil bis zum Neustart ab.

**Ohne Minecraft (getestet mit JUnit):**
- `data`: Shard-Daten aus der Jar, mit Suche und Indizes.
- `fusion`: Fusion-Rechner und Kosten.
- `planner`: Ziele zu Plan, nächste Schritte.
- `hud`: Zeilen des HUD, Raten, Region.
- `fusionhelp`: Warteschlange und Schutzregeln der Fusion.
- `guide`: Ziele je Insel, Mob-Namen, gelernte Stellen, Karten-Orte, Zielwahl.
- `assistant`: Regeln, Sprache, Werkzeuge, Modell-Ablauf.
- `assistant.llm`: Ollama, eigener Schlüssel, Cloud, Einwilligung.
- `read`: Leser für Menüs, Chat und Tab.

**Mit Minecraft:**
- `gui`: Dashboard (Seiten in `gui.page`), Assistenten-Spalte, `ModelRuntime` und `CloudRuntime` (Weg zum Modell).
- `gui.hud`: HUD-Karte.
- `gui.fusion`: Panel am Fusion-Menü.
- `gui.guide`: Führung, also Wegsuche (aus SkyGlass), Mob-Erkennung und Zeichnen über `mixin.GameRendererMixin`.
- `ui`: Design-System. Ein Element je Fläche, Text über `Typo`.
- `config`: alle Dateien unter `config/skyattribute/`. Schreiben erst temporär, dann umbenennen. Kaputte Dateien werden
  beiseitegelegt.

**Dienst `cloud/`:** Cloudflare Worker mit Durable Object.
- `worker.js` regelt den Ablauf, `store.js` hält die Tageszähler und Schalter, `validate.js` das feste Format.
- `dev/local.mjs` startet einen lokalen Lauf ohne Konto, `tools/admin.mjs` stellt die Schalter um.

## Bauen und testen

- Bauen: `gradlew build --offline`. Das ergibt `build/libs/skyattribute-<version>.jar` (ohne Cloud-Adresse) und führt alle
  Unit-Tests aus.
- Mit Cloud-Adresse bauen: `gradlew build -PcloudUrl=https://…`. Die Adresse landet nur in der Jar.
- Selbsttest: `gradlew runAutotest`. Er startet die Testinstanz (Ordner `run/`, Offline-Konto, frische Welt), fährt alle Stationen ab
  und beendet das Spiel.
  - Bericht und Bilder: `run/config/skyattribute/selftest/<Zeit>/`.
  - Übersicht der Bilder: `java tools/ContactSheet.java <ordner>`.
- Modell-Vergleich (braucht Ollama): `gradlew modelBench -Pmodels=qwen3.5:4b`, dazu `+conv` und `rules+conv`.
- Dienst: in `cloud` der Befehl `npm test`; lokal laufen lassen mit `node dev/local.mjs`; von außen prüfen mit
  `gradlew cloudCheck -PcloudUrl=…`.
- Daten erneuern:
  - Shard-Daten: `python -I tools/build_data.py`.
  - Orte: `python -I tools/build_places.py`.
  - Quellen stehen in `data-src/SOURCES.md`.

## Veröffentlichen (nicht geschehen; das entscheidet der Nutzer)

1. Version in `gradle.properties` setzen und `gradlew build -PcloudUrl=<adresse>` laufen lassen, falls die Cloud mit soll.
2. Jar, README, CHANGELOG und Bilder hochladen. Texte: `docs/MODRINTH.md`, `docs/RELEASE.md`.
3. Vorher den Dienst nach `docs/CLOUD-SETUP.md` einrichten und `cloudCheck` laufen lassen.

## Offen

Siehe `docs/ABSCHLUSS.md` (Tabelle mit Zustand je Punkt) und `docs/ENTSCHEIDUNGEN.md`. Die wichtigsten Punkte:
- Echtes Layout des Fusion-Menüs: Es fehlen drei Zustände im learn-Ordner.
- Alles in „Nur auf Hypixel prüfbar“.
- Der echte Cloud-Dienst.
- Mod-Menu-Eintrag: gebaut (`compat.ModMenuEntry`, Mod Menu nur zum Bauen aus `libs/`); den Knopf in Mod Menu selbst von Hand prüfen.
