ABSCHLUSSBERICHT SKYATTRIBUTE – lange Runde (Nachtrag 11, Phase 13, Phase 12, Endphase) · 1.0.0-rc.1 · 29.11.2026

STATUS
- 1.0.0-rc.1 gebaut und am 29.11. um 01:23 in Nebula(1) installiert. 0.11.0 ist entfernt; es liegt genau eine Jar dort, ihre
  Prüfsumme ist gleich dem Build. Keine Cloud-Adresse eingebaut (wie verlangt).
- Kein Git-Sicherungspunkt: Das Projekt ist kein Repository (Entscheidung 1). Kein Push, nichts ausgerollt, keine Konten.
- Ausführlich: docs/BERICHTE.md. Zustand je Punkt: docs/ABSCHLUSS.md. Entscheidungen: docs/ENTSCHEIDUNGEN.md.

VERSIONEN
MC 26.2 · Fabric Loader 0.20.1 · Fabric API 0.161.0+26.2 · Loom 1.19-SNAPSHOT · Gradle 9.8.2 · Java 25 · JUnit 5.12.2 · Node 24.21
(Dienst-Tests) · Ollama + qwen3.5:4b

GEBAUT, JE PHASE
- Nachtrag 11:
  · Modell-Läufe: 42 Gesprächssätze 41/42 (98 %), Smalltalk 8/8 vom Modell; 147 Sätze 98 % nur mit Modell (unverändert).
  · Fehler „ok max hunter fortune“ (als Pause gelesen) behoben: Das Modell bekommt nach ok/hallo/danke nur den Rest des Satzes.
  · Spieler-Chat (Gilde, Party, Co-op, Privat, Allgemein) wird nie gelesen und nie gelernt. Vorher konnte ein anderer Spieler
    mit „I caught 5 Newt Shards“ den Bestand ändern.
  · learn/chat-1ad97252.txt mit fremdem Spielernamen gelöscht.
  · Assistent: Planer-Schritte zweisprachig, Hinweis-Zeilen brechen an Lücken um, Verlauf bleibt unten.
  · Fusion: Hinweis am Slot weicht Panel und Titel aus.
  · Ollama-Zustand gilt nur für seine Adresse.
  · Rucksack-Titel nach deiner Antwort getestet: „Large Backpack (Slot #3)“ ja, „Forge Process (Slot #1)“ nein,
    „Ender Chest (1/9)“ = Seite 1.
  · Echtes Fusion-Layout NICHT eingebaut: Im learn-Ordner liegen nur „Fusion Box“ und „Shard Fusion“ (2 von 4 Zuständen).
- Phase 13 – KI ohne Einrichtung:
  · Mod:
    - Adresse nur beim Bauen (gradlew build -PcloudUrl=…), Entwickler: -Dskyattribute.cloudUrl.
    - Einwilligungs-Karte in der Sprache der Frage (Erlauben / Nein, lokal bleiben / Datenschutz).
    - Settings › Assistant: oben „Online model“ mit Zustandszeile, Advanced zugeklappt.
    - Auto: lokal → eigener Schlüssel → Cloud → Regeln.
    - Je Frage genau ein Aufruf. Frist 8 s, danach antworten die Regeln, 2 Minuten „Offline“.
    - Dienst aus: still die Regeln. Mod zu alt: einmal gesagt. Mitteilung: einmal je Text.
  · Dienst cloud/:
    - Zustand (Rest, an/aus, Mindestversion, Mitteilung).
    - Grenzen je Installation 40, je Internet-Adresse 80 (Hash mit täglichem Zufallswert, IPv6 je /64) und pro Tag 1000.
    - Antwort ≤ 600 Token / 1.500 Zeichen. Modell und Anbieter umstellbar.
    - Admin-Schalter ohne Ausrollen (tools/admin.mjs). Keine Protokolle.
  · Werkzeug und Doku: lokaler Lauf (dev/local.mjs), gradlew cloudCheck, PRIVACY.md (DE/EN, in der Jar), docs/CLOUD-SETUP.md.
- Phase 12 – Wege, Mob-Markierung, Einfach-Modus:
  · Führung (Taste J):
    - Linie mit Pfeil und Entfernung, „Walking“ und „Teleport“.
    - Wegsuche mit festem Budget je Tick; neu planen beim Verlassen des Wegs.
    - Pathfinder, Curve, Sight aus SkyGlass (MIT).
  · Mobs am Namensschild, 4×/s. Umriss in Akzentfarbe nur für sichtbare Mobs und nur, solange der Shard fehlt.
  · Orte aus den SkyHanni-Karten (MIT, Download freigegeben): für 89 von 229 Shards mit Insel-Fundort eine Stelle, für 140 keine.
  · Gelernte Stellen je Profil. Sonst ehrlich „No known spot for …“ bzw. „Go to <Insel>“.
  · „Show the way“ auf Home und im Planer; festgehaltener Shard, sonst der nächste.
  · Einfach-Modus (Standard neu, „Expert mode“ zeigt alles; wer die Mod hatte, behält Expert):
    - Erster Start in 3 Schritten.
    - Home mit einer Handlung („Go to Dwarven Mines and catch 640 Glacite Walker“).
    - Seitenleiste Home / Shards / My Shards / Assistant.
    - „Wofür ist das“-Zeile.
    - Einstellungen: eine Seite mit 10 Schaltern.
    - HUD: nächste Handlung + höchstens 3 Zeilen.
- Endphase:
  · Doku: ABSCHLUSS, ENTSCHEIDUNGEN, BERICHTE, NETWORK (jede Verbindung, im Code geprüft), HYPIXEL-REGELN, THIRD_PARTY
    (alle Lizenzen + offene SkyShards-Herkunft), UEBERGABE, VOR-DER-VEROEFFENTLICHUNG, README (EN, 6 Bilder in docs/images),
    CHANGELOG, MODRINTH, RELEASE.
  · Migrationstest aller Einstellungs-Dateien. Er fand einen Fehler: Phase-1-Dateien wären im Einfach-Modus gelandet. Behoben.
  · Selbsttest nur noch im Einzelspieler (er schickt Test-Befehle).
  · Versionsnummer „-rc.1“ wird für die Cloud auf x.y.z gekürzt (sonst „zu alt“).
  · Leer-Zustand „No shard matches“ mit Knopf. Start-Zeit im Log.
  · Datenquellen geprüft: unverändert.

TESTS UND MESSUNGEN
- Unit-Tests 148/148. Dienst 15/15. cloudCheck gegen den lokalen Lauf: 10/10, Zählung ok, Grenze je Installation ok.
- Selbsttest, letzter Lauf 20261129-010232: 134/134 Stationen, 73 Prüfungen ok, 0 falsch, Guard ohne Fehler, Sandbox unverändert.
  · Dashboard: Frame-Mittel 8,47 ms (120 FPS); UI-Arbeit 0,30 ms je Bild.
  · Zeichnen: HUD 0,08–0,16 ms, Fusion-Panel 0,04–0,10 ms, Führung 0,04–0,08 ms (erstes Bild bis 2,6 ms).
  · Führung: Weg zu Fuß um eine Glaswand nach 47 ms, Teleport nach 1 ms. Wegsuche ≤ 0,97 ms je Tick (Budget 2 ms).
    Erkennung ≤ 1,4 ms je Durchgang.
  · Cloud gegen Ersatzdienst:
    - Karte erscheint, vorher keine Verbindung. Erlauben → Model (cloud), ein Aufruf.
    - Zustand „Ready · 40 questions left today“.
    - Dienst aus: still. Zu alt: einmal gesagt. Langsames Netz: Regeln nach 8,0 s, dann „Offline“.
    - Tageslimit: mit Grund. „Lokal bleiben“: kein Aufruf.
  · GUI-Skalierung 2 und 3, Größen Small, Normal, Large geprüft.
  · Ollama lief im letzten Lauf nicht. Die Modell-Stationen antworteten sofort mit den Regeln (Fall „ohne Ollama“). Mit Ollama
    (Läufe davor): erste Frage 8–10 s.
- Spielstart: Die Mod braucht 150–280 ms.
- Dauerlauf: weggelassen auf Wunsch des Nutzers. Das Werkzeug ist gerichtet; nachholen mit gradlew runSoak -PsoakMinutes=30.

SCREENSHOTS (run/config/skyattribute/selftest/20261129-010232/)
- 58.png Einwilligungs-Karte · 60.png Settings › Assistant
- 93.png Weg mit markiertem Mob · 97.png Home im Einfach-Modus · 96.png erster Start
- 82.png Fusion-Panel · 14.png Planner

KOSTEN CLOUD (Groq openai/gpt-oss-20b, Stand 28./29.11.)
- Je Frage ≈ 0,00026 $. Am Deckel 1000/Tag ≈ 0,26 $/Tag ≈ 8 $/Monat.
- Cloudflare Free reicht. cloudCheck ≈ 0,01 $.

ABSCHLUSS.md KURZ
- erledigt:
  · Daten, Lexikon, Planer, HUD, Leser (am Nachbau)
  · Fusion-Helfer (am Nachbau)
  · Assistent DE/EN, lokales Modell, eigener Schlüssel (gegen Aufzeichnungen)
  · Cloud Mod-Seite und Dienst (lokal)
  · Führung und Einfach-Modus (Testwelt)
  · Netzwerk/Datenschutz, Hypixel-Regeln, Lizenzen, Veröffentlichungs-Texte, Migration
- offen:
  · echtes Fusion-Layout (2/4 Zustände)
  · Chatzeile einer echten Fusion (Wortlaut unbekannt)
  · Mod-Menu-Eintrag (Download nicht freigegeben)
  · Dauerlauf
  · GUI-Skalierung 4 (Fenster zu klein), sehr kleine Fenster
  · Leer-Zustände einiger Planner-Unterlisten nur Text
- nur Hypixel: echte Menüs, Chat, Inseln, Führung auf echten Inseln, neben SkyGlass
- nur echter Dienst: Ausrollen, Groq-Schema, echte Zeiten und Kosten, Spend Limit

ENTSCHEIDUNGEN OHNE NUTZER (je mit Grund in docs/ENTSCHEIDUNGEN.md)
1. Kein Git-Commit (kein Repository).
2. Cloud: vor der Einwilligung keine Verbindung, auch kein Zustand.
3. Auto: lokal → eigener Schlüssel → Cloud → Regeln.
4. Cloud-Frist 8 s, dann 2 min „Offline“.
5. Grenze je Adresse 80/Tag.
6. Anbieter-429 = „busy“ (503), kein Tageslimit des Spielers.
7. Modell bekommt nach ok/hallo/danke nur den Rest.
8. Echtes Fusion-Layout nicht eingebaut (Zustände fehlen).
9. Taste Guide = J.
10. Alte Nutzer behalten Expert mode.
11. Fuse/Syphon erklärt Home immer.
12. „Wofür“-Zeile im Einfach-Modus statt Untertitel.
13. Kein Mod-Menu-Eintrag (Download nicht freigegeben).
14. Selbsttest nur im Einzelspieler.
15. Test-Mob = Schwein mit Schild (Testwelt friedlich).
16. Daten nicht neu gebaut (Quellen unverändert).
17. Dauerlauf weggelassen (Wunsch).
18. Wegsuche in Schritten zu 16 Knoten (Budget hält).

LISTE 1 – AUF HYPIXEL PRÜFEN (~15 Minuten, in Spielreihenfolge)
1. K: Dashboard. Mit alter Einstellungs-Datei: Expert mode wie bisher.
2. Profile-Seite: Profilname, Insel, Hunter Fortune gelesen.
3. /huntingbox: Bestand je Shard, Seiten „x of y“.
4. Attribute Menu (Truhe in der Hunting Box): Level und an/aus.
5. Einen Shard fangen: Chat zählt, HUD steigt, Stelle wird gelernt.
6. Taste J auf der Insel: Linie, Ziel-Mob mit Umriss (nicht durch Wände), Pfeil und Meter im HUD.
7. Settings „Way for: Teleport“: Linie durch die Luft.
8. Planner „Show the way“ bei einem anderen Shard.
9. Inselwechsel: HUD hält kurz; „Go to …“, wenn hier nichts fehlt.
10. Ender Chest und ein Rucksack: Shards zählen mit Herkunft.
11. Fusion Machine: Panel; eine GANZE Fusion durchklicken (alle Zustände in den learn-Ordner).
12. Chatzeile der Fusion im learn-Ordner?
13. Mass Syphon, danach Hunting Box: Bestand stimmt.
14. Neben SkyGlass: nichts überdeckt; Strg+Shift+A und Strg+Shift+D getrennt.
15. learn-Ordner an Claude geben.

LISTE 2 – CLOUD EINRICHTEN (voll: docs/CLOUD-SETUP.md; jeder Schritt mit Prüfung)
1. Node.js LTS installieren
       node --version
   ok, wenn ≥ v20.
2. Groq: Zahlungsart, API-Key anlegen. Budget: Settings › Billing › Limits › Add Limit (z. B. 10 $/Monat).
3. Cloudflare-Konto (kostenlos).
4. Tests des Dienstes:
       cd cloud
       npm test
   ok, wenn „fail 0“.
5. Ausrollen:
       npx wrangler login
       npx wrangler deploy
   ok, wenn eine Adresse https://skyattribute-cloud.<name>.workers.dev erscheint.
6. Groq-Schlüssel ablegen:
       npx wrangler secret put PROVIDER_KEY
   ok bei „Success“.
7. Admin-Schlüssel:
       node tools/admin.mjs setup <adresse>
       node tools/admin.mjs status
   ok bei „Service: ON“.
8. Von außen prüfen (≈ 0,01 $):
       cd ..
       .\gradlew cloudCheck -PcloudUrl=<adresse>
   ok bei „Hit rate: 10 of 10“ und „Limit … ok“.
9. Mod mit Adresse bauen:
       .\gradlew build -PcloudUrl=<adresse>
10. Betrieb, jeweils im Ordner cloud:
       node tools/admin.mjs off "Text"
       node tools/admin.mjs on
       node tools/admin.mjs message "Text"
       node tools/admin.mjs limits 40 80 1000
       node tools/admin.mjs min-version x.y.z
       node tools/admin.mjs model <name>
       node tools/admin.mjs reset
    Ganz abschalten:
       npx wrangler delete

LISTE 3 – VOR DER VERÖFFENTLICHUNG ENTSCHEIDEN (docs/VOR-DER-VEROEFFENTLICHUNG.md)
1. Online model mitliefern? (Dienst einrichten, mit -PcloudUrl bauen)
2. Budget und Grenzen (Spend Limit, Deckel 1000, 40 je Installation, 80 je Adresse)
3. Minderjährige: Mindestalter in die Einwilligung?
4. Autor und Links in fabric.mod.json (öffentliches Repository?)
5. Mod-Menu-Bibliothek: Download freigeben?
6. SkyShards-Fusionsliste (Wiki-Herkunft) weiter mitliefern?
7. Erst veröffentlichen, wenn das echte Fusion-Layout geprüft ist?
8. Modrinth, GitHub oder beides?
9. rc.1 als Testversion oder gleich 1.0.0?

NICHT GETESTET
- Alles auf Hypixel (Liste 1).
- Der echte Cloud-Dienst und echte Anbieter mit Schlüssel.
- Markierung im echten Fusion-Menü.
- Dauerlauf.
- GUI-Skalierung 4.
- Den Hinweis am Slot (Fusion) sieht man im Selbsttest-Bild nicht mehr: Er verblasst vor der Aufnahme. Hand.

FRAGEN AN DEN PLANER-CLAUDE
1. Echtes Fusion-Layout: Sobald eine ganze Fusion im learn-Ordner liegt, baue ich es ein (Nachtrag). Passt das so?
2. Wortlaut der Chatzeile einer echten Fusion weiter unbekannt. Kommt sie mit Liste 1, Punkt 12?
3. Mod Menu: Download der Bibliothek (nur zum Bauen) freigeben?
4. Dauerlauf (30 min) vor der Veröffentlichung nachholen?
