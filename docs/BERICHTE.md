# Phasenberichte (lange Runde ab 29.11.2026)

Jeder Bericht wird hier angehängt, sobald die Phase gebaut und geprüft ist. Ältere Berichte stehen im Chat und in docs/PHASES.md.

## Nachtrag zu Phase 11 (Fusion-Helfer, Sprache, Anbieter-Schicht)

- **Modell-Läufe (qwen3.5:4b, RTX 5060 8 GB):**
  - 42 Gesprächssätze: 41/42 richtig (98 %); Smalltalk vom Modell beantwortet in 8 von 8 Fällen.
  - 147 Sätze: 98 % nur mit Modell (144/147), wie vor den Änderungen; mit Rückfall 98 %.
  - Schritt 1: Median 0,6 s, p90 1,0 s, Kaltstart 4,8 s, ganze Antwort 1,5 s, 3,1 GB Grafikspeicher.
  - Einziger Fehler: „ok max hunter fortune“ las das Modell als Pause. Behoben: nach ok/hallo/danke bekommt das Modell nur den
    Rest des Satzes.
- **Selbsttest-Wiederholung** (Lauf 20261129-001658, 0.13.0-Build): 114/114 Stationen, Guard ohne Fehler, alle Fusion- und
  Sprach-Stationen ok. Die 7 falschen Prüfungen lagen alle in der neuen Cloud-Reihe, mit einer gemeinsamen Ursache: Der
  Zustand von Ollama galt noch für die alte Adresse. Der Fehler ist im Produkt behoben (Zustand gehört zu Adresse und Modell);
  das Ergebnis steht im Bericht zu Phase 13.
- **Echtes Fusion-Menü:** Zwei von vier Zuständen liegen im learn-Ordner („Fusion Box“, „Shard Fusion“). Zweite Zutat gewählt,
  Ergebnisse und Bestätigen fehlen noch. Das Layout wird erst mit allen Zuständen eingebaut („lieber keine Markierung als eine
  falsche“).
- **Installation:** Minecraft in Nebula ging um ~00:30 zu. Statt Zwischenständen kommt am Ende der geprüfte 1.0.0-rc.1 hinein
  (genau eine Jar).
- **learn/chat-1ad97252.txt** (fremder Spielername): gelöscht am 29.11. um ~00:30; sonst enthält keine Lern-Datei Spieler-Chat.

## Phase 13 – KI ohne Einrichtung (0.13.0)

**Was der Spieler sieht**
- **Erste Frage ohne lokales Modell:** eine Karte in seiner Sprache. Sie sagt, was gesendet wird (Satz und kurzer Kontext), was nie
  gesendet wird (Spielername, UUID, Server, Inventar) und dass es auch ohne geht. Knöpfe: „Erlauben“, „Nein, lokal bleiben“,
  „Datenschutz (PRIVACY.md)“. Die Frage wartet auf die Wahl; die Wahl wird gemerkt und ist änderbar.
- **Settings › Assistant:** oben der Schalter „Online model“ mit einer Zeile Zustand („Ready · 40 questions left today“, „Daily limit
  reached“, „Offline“, „Paused by the service“, „Update SkyAttribute to use it“, ohne Adresse in der Jar: „Not available in
  this build“). Darunter Datenschutz und Sprache. Unter „Advanced“ (zugeklappt) liegen Modus, Ollama, eigener Schlüssel und
  Modell-Optionen.
- **Abzeichen an der Antwort:** Model (local), Model (cloud) oder Local rules.
- **Screenshots:** siehe Endbericht (letzter Selbsttest: Station „Cloud: consent card …“ und „Settings: Assistant (online model
  on top)“).

**Mod-Seite**
- Adresse nur aus dem Build (`gradlew build -PcloudUrl=…`); für Entwickler `-Dskyattribute.cloudUrl=…`.
- Vor der Einwilligung gibt es keine Verbindung. Danach einmal je Sitzung den Zustand, dann je Frage genau ein Aufruf.
- Dienst aus: still die Regeln. Mod zu alt: der Assistent sagt es einmal. Mitteilung: einmal je Text.
- Frist 8 s, danach antworten die Regeln, und 2 Minuten lang wird nicht mehr gefragt („Offline“).

**Was der Dienst prüft und speichert**
- **Prüft:**
  - Festes Format (`v`, `install` 32 Hex-Zeichen, `text` ≤ 300 Zeichen, `context` ≤ 600, `mod` x.y.z; sonst nichts).
  - An/aus und Mindestversion (426).
  - Grenzen je Installation, je Internet-Adresse (IPv6 je /64) und für alle zusammen (429). Gezählt wird nur, wenn alles frei ist.
  - Antwort nur als Plan mit höchstens drei Aufrufen, ≤ 1.500 Zeichen, `say` ≤ 300; das Modell höchstens 600 Token.
  - Frist beim Anbieter 7 s (504).
  - Anbieter-429 → 503 „busy“, kein Tageslimit des Spielers.
- **Speichert:**
  - Nur Tageszähler je Installation, je Adress-Hash (SHA-256 mit dem Zufallswert des Tages) und gesamt, dazu die Schalter des
    Betreibers.
  - Zufallswert und Zähler werden nach dem Tag gelöscht.
  - Keine Fragen, keine Antworten, keine Adressen, keine Protokolle (geprüft im Test).
- **Schalter ohne Ausrollen:** `node tools/admin.mjs off|on|message|limits|min-version|model|reset` (nur mit Admin-Schlüssel).
- **Tests:** 15 Tests (`npm test`) zu Format, Grenze je Installation, je Adresse, Tagesdeckel, Dienst aus, Mod zu alt, kaputte und
  langsame Antwort, Schalter, keine Protokolle. Dazu der lokale Lauf mit dem Admin-Werkzeug und `cloudCheck` gegen den lokalen
  Lauf: 10/10, Zählung ok, Grenze je Installation ok.

**Kosten (Groq openai/gpt-oss-20b, Stand 28./29.11.2026)**
- Je Frage ≈ 0,00026 $.
- Am Tagesdeckel 1.000 Fragen ≈ 0,26 $ pro Tag, ≈ 8 $ pro Monat.
- Cloudflare: der kostenlose Plan reicht.
- Ein `cloudCheck` kostet ≈ 0,01 $.

**Nur mit einem echten Dienst prüfbar**
- Ausrollen bei Cloudflare: Durable Object mit SQLite, Secrets, abgeschaltete Protokolle, CF-Connecting-IP.
- Groq: nimmt es das Schema und `reasoning_effort` so an?
- Echte Zeiten und Kosten.
- Spend Limit bei Groq.
- `cloudCheck` gegen die echte Adresse.

**docs/CLOUD-SETUP.md** (voller Inhalt):

### SkyAttribute Cloud einrichten (für dich als Betreiber)

Jeder Befehl steht in einer eigenen Zeile zum Kopieren (PowerShell oder Terminal). `<name>` ist dein Cloudflare-Name, `<adresse>` die
Adresse aus Schritt 6. Hintergrund, Kosten und Bedingungen: docs/CLOUD.md. Stand der Anbieter-Angaben: 29.11.2026.

#### Einrichten

**1. Node.js installieren** (LTS, https://nodejs.org).

    node --version

Geklappt, wenn eine Version ab v20 erscheint.

**2. Groq-Konto, Schlüssel, Budget.** Auf https://console.groq.com anmelden, unter Settings › Billing eine Zahlungsart hinterlegen,
unter API Keys einen Schlüssel anlegen und kopieren. **Budget begrenzen:** Settings › Billing › Limits › „Add Limit“, Monatsbetrag
in USD eintragen (z. B. 10). Geklappt, wenn das Limit dort steht. Groq zählt mit 10–15 Minuten Verzug und sperrt den Schlüssel beim
Erreichen bis zum Monatsersten; dann antworten in der Mod still die Regeln.

**3. Cloudflare-Konto** anlegen (kostenlos): https://dash.cloudflare.com/sign-up. Geklappt, wenn du im Dashboard bist.

**4. In den Dienst-Ordner wechseln** (im Projekt):

    cd cloud

**5. Tests des Dienstes** (ohne Konto, ohne Netz):

    npm test

Geklappt bei `ℹ fail 0`.

**6. Bei Cloudflare anmelden und ausrollen** (npx lädt Wrangler beim ersten Mal herunter):

    npx wrangler login

    npx wrangler deploy

Geklappt, wenn am Ende eine Adresse wie `https://skyattribute-cloud.<name>.workers.dev` steht. Das ist `<adresse>`.

**7. Den Groq-Schlüssel als Geheimnis ablegen** (Schlüssel einfügen, Enter):

    npx wrangler secret put PROVIDER_KEY

Geklappt bei „Success! Uploaded secret PROVIDER_KEY“. Der Schlüssel steht danach nur verschlüsselt bei Cloudflare.

**8. Deine Schalter einrichten** (neuer Admin-Schlüssel, liegt nur in deinem Benutzerordner `~/.skyattribute-cloud/`):

    node tools/admin.mjs setup <adresse>

    node tools/admin.mjs status

Geklappt, wenn „Service: ON“ und die Grenzen 40 / 80 / 1000 erscheinen.

**9. Von außen prüfen** (zurück ins Projekt; kostet etwa 0,01 $, verbraucht etwa 40 der 1000 Tagesfragen):

    cd ..

    .\gradlew cloudCheck -PcloudUrl=<adresse>

Geklappt bei „Hit rate: 10 of 10“ (8 oder 9 sind bei einem Modell noch in Ordnung), „Counting: … ok“ und „Limit per
installation: ok“. Bericht unter `build/cloud-check/`.

**10. Mod mit eingebauter Adresse bauen:**

    .\gradlew build -PcloudUrl=<adresse>

Geklappt, wenn die Adresse in der Jar steht:

    tar -xOf build/libs/skyattribute-0.13.0.jar assets/skyattribute/cloud.properties

Die Adresse steht in keiner Datei des Projekts; ein normales `.\gradlew build` baut wieder ohne.

#### Betreiben (ohne neues Ausrollen, im Ordner cloud)

Dienst aus (Wartung, Budget), die Mod antwortet still mit den Regeln:

    node tools/admin.mjs off "Wartung bis 18 Uhr"

Wieder an:

    node tools/admin.mjs on

Kurze Mitteilung an alle (jeder Spieler sieht sie einmal; leer = keine):

    node tools/admin.mjs message "Neu: Fusion-Helfer"

Grenzen pro Tag ändern (je Installation, je Internet-Adresse, alle zusammen = deine Kostengrenze):

    node tools/admin.mjs limits 40 80 1000

Mindestversion der Mod (ältere hören auf, der Assistent sagt es einmal):

    node tools/admin.mjs min-version 0.13.0

Anderes Modell beim selben Anbieter:

    node tools/admin.mjs model llama-3.1-8b-instant

Alles zurück auf die Werte aus wrangler.toml:

    node tools/admin.mjs reset

Nach jedem Befehl zeigt die Ausgabe den neuen Stand („Service: ON/OFF“, Grenzen, Fragen heute).

#### Ganz abschalten

    npx wrangler delete

Danach antwortet unter `<adresse>` nichts mehr; die Mod geht nach wenigen Sekunden auf die Regeln und fragt 2 Minuten lang nicht
mehr nach. Den Groq-Schlüssel unter API Keys löschen.

#### Testdienst prüfen, ohne neu zu bauen

In Prism bei der Instanz unter Einstellungen › Java › JVM-Argumente:

    -Dskyattribute.cloudUrl=<adresse-des-testdienstes>

Lokal ohne Konto (gleicher Code, aufgezeichnete Antworten), im Ordner cloud:

    node dev/local.mjs

#### Kosten (Stand 29.11.2026, Quellen in docs/CLOUD.md)

- Je Frage ≈ 0,00026 $ (Groq openai/gpt-oss-20b: ≈ 2.480 Token rein, ≈ 160–260 raus).
- Am Tagesdeckel 1000 Fragen: ≈ 0,26 $ pro Tag, ≈ 8 $ pro Monat, wenn er jeden Tag voll wird.
- Cloudflare: der kostenlose Plan reicht (100.000 Anfragen und 100.000 geschriebene Zeilen pro Tag; je Frage etwa 3 Zeilen).


## Phase 12 – Wege, Mob-Markierung, Einfach-Modus (in 1.0.0-rc.1)

**Gebaut**
- **Führung (Taste J):**
  - Weg als Linie im Spiel mit Pfeil und Entfernung im HUD.
  - Arten „Walking“ (Stufen, Sprünge, Leitern) und „Teleport“ (kürzester Weg durch freien Raum).
  - Wegsuche mit festem Zeit-Budget je Tick (Standard 2 ms, in Schritten zu 16 Knoten); neu geplant, wenn man den Weg verlässt
    oder das Ziel wandert.
  - Pathfinder, Curve und Sight aus SkyGlass übernommen (MIT, gleicher Autor).
- **Wo die Mobs sind:**
  - Ziele der Insel aus dem Plan der angehefteten Ziele.
  - Mobs am Namensschild vier Mal pro Sekunde erkennen; die Zuordnung Schild-Text → Mob → Shard wird gemerkt.
  - Umriss in der Akzentfarbe nur für sichtbare Mobs (Sichtlinie, mit Tiefe gezeichnet) und nur, solange der Shard fehlt.
  - Bekannte Orte aus den SkyHanni-Karten: für **89 von 229** Shards mit Insel-Fundort ist eine Stelle bekannt, für **140 nicht**.
  - Gelernte Stellen je Profil (Fang und gesehener Ziel-Mob, zusammengefasst).
  - Sonst ehrlich: „No known spot for … : <Ort>“. Andere Insel: „Go to <Insel> for <Shard>“.
- **Bedienung:** Taste J, „Show the way“ auf Home (Einfach-Modus) und bei jedem Sammel-Eintrag im Planer; der festgehaltene Shard
  wird bevorzugt, sonst der nächste.
- **Einfach-Modus** (Standard für neue Nutzer, „Expert mode“ zeigt alles):
  - Erster Start in drei Schritten.
  - Home mit einer Handlung („Go to Dwarven Mines and catch 640 Glacite Walker“), „Show the way“, Fortschritt und was danach kommt.
  - Seitenleiste: Home, Shards, My Shards, Assistant.
  - „Wofür ist das“-Zeile; Fuse und Syphon werden in einem Satz erklärt.
  - Einstellungen: eine Seite mit zehn Schaltern.
  - HUD: oben die nächste Handlung, höchstens drei Zeilen.

**Abweichungen** (Gründe in ENTSCHEIDUNGEN.md):
- Fachbegriffe erklärt Home immer, nicht nur beim allerersten Mal.
- Wer die Mod schon hatte, behält den Expert mode.
- Die Taste ist J.

## Endbericht der langen Runde (1.0.0-rc.1, 29.11.2026)

**Gebaut und gerichtet, je Phase**
- **Nachtrag 11:**
  - Modell-Läufe und Selbsttest-Wiederholung erledigt.
  - Behoben:
    - Spieler-Chat wird nie gelesen.
    - Hinweise weichen Panel und Titel aus.
    - Hinweis-Zeilen brechen an Lücken um.
    - Chat-Verlauf bleibt unten.
    - Planer-Schritte sind zweisprachig.
    - Das Modell bekommt nach „ok/hallo“ nur den Rest des Satzes.
    - Der Ollama-Zustand gilt nur für seine Adresse.
  - Lern-Datei mit fremdem Namen gelöscht.
  - Echtes Fusion-Layout: noch nicht (2 von 4 Zuständen).
- **Phase 13:** Dienst mit Zustand, Grenzen (Installation, Adresse, Tag), Admin-Schaltern, lokalem Lauf und `cloudCheck`.
  Mod mit fester Adresse, Einwilligungs-Karte, Schalter „Online model“, Fristen, Rückfällen; PRIVACY.md, CLOUD-SETUP.md.
- **Phase 12:** Führung (Weg, Markierung, Orte, gelernte Stellen) und Einfach-Modus.
- **Endphase:**
  - Neue Doku: ABSCHLUSS.md, ENTSCHEIDUNGEN.md, NETWORK.md, HYPIXEL-REGELN.md, THIRD_PARTY.md, UEBERGABE.md,
    VOR-DER-VEROEFFENTLICHUNG.md, README.md, CHANGELOG.md, MODRINTH.md, RELEASE.md.
  - Migrationstest für alle alten Einstellungs-Dateien.
  - Start-Zeit wird gemessen. Dauerlauf als `runSoak`. Dabei behoben: Die Laufkonfiguration übernahm `autotest=true` nicht,
    und die feste 10-Minuten-Grenze des Autotests beendete den Dauerlauf vor seinem Bericht.
  - Selbsttest nur noch im Einzelspieler.
  - Versionsnummer „-rc.1“ für die Cloud richtig auf x.y.z gekürzt.
  - Leer-Zustand „No shard matches“ hat einen Knopf.

**Tests und Messungen**
- **Unit-Tests:** 148/148 grün (darunter `GuideTest` 8, `SettingsMigrationTest` 6, `ProviderTest` 10, `ConversationTest`,
  `FusionHelpTest`).
- **Dienst:** 15/15 grün (`npm test`), lokaler Lauf mit dem Admin-Werkzeug, `cloudCheck` gegen den lokalen Lauf: 10/10, Zählung
  ok, Grenze je Installation ok.
- **Selbsttest, letzter Lauf `20261129-010232` (1.0.0-rc.1):** 134/134 Stationen, 73 Prüfungen ok, 0 falsch, Guard: keine Fehler,
  Sandbox unverändert, 127 s.
  - Dashboard (103 Stationen): Frame-Mittel 8,47 ms bei 120-FPS-Grenze, schlechtestes Stations-Mittel 10,6 ms; UI-Arbeit je
    Bild im Mittel 0,30 ms.
  - Zeichenzeit HUD 0,08–0,16 ms, Fusion-Panel 0,04–0,10 ms, Führung 0,04–0,08 ms (Spitzen beim ersten Bild bis 2,6 ms).
  - Führung: 1 Mob markiert. Weg zu Fuß nach 47 ms, Teleport-Weg nach 1 ms; Wegsuche höchstens 0,97 ms je Tick (Budget 2 ms);
    Erkennung höchstens 1,4 ms je Durchgang (4×/s).
  - GUI-Skalierung 2 und 3 geprüft. 4 lässt Minecraft bei 1600×900 nicht zu (dann gilt 3). Größen Small, Normal und Large geprüft.
  - Ollama lief beim letzten Lauf nicht: Die Modell-Stationen antworteten sofort mit den Regeln (Fall „ohne Ollama“). Mit
    Ollama (Läufe 1–3): erste Frage 8,2–9,7 s.
- **Modell-Vergleich (qwen3.5:4b):** 147 Sätze 98 % nur mit Modell; 42 Gesprächssätze 41/42 (98 %), Smalltalk 8/8.
- **Spielstart:** Die Mod braucht 150 ms („client init 150 ms“).
- **Daten:** Quellen am 29.11. geprüft, unverändert. Orte: 89 von 229 Shards mit Stelle aus den Karten.
- **Installiert:** 1.0.0-rc.1 in Nebula(1), zuletzt um 01:23 (letzter Build, nur Test-Werkzeug geändert); 0.11.0 entfernt; genau eine Jar, Prüfsumme gleich dem Build.
- **Dauerlauf:** weggelassen auf Wunsch des Nutzers (Test-Werkzeug dafür ist gerichtet; nachholen mit `gradlew runSoak`).

**Bilder (letzter Lauf, run/config/skyattribute/selftest/20261129-010232/)**
- 58.png Einwilligungs-Karte · 60.png Settings › Assistant (Online model oben)
- 93.png Weg mit markiertem Mob · 97.png Home im Einfach-Modus · 96.png erster Start
- 82.png Fusion-Panel mit Markierung · 14.png Planner
- Kopien für das README in docs/images/.

**Die drei Listen für dich**
- Auf Hypixel prüfen (15 Punkte, ~15 Minuten): docs/ABSCHLUSS.md, Abschnitt „Nur auf Hypixel prüfbar“.
- Cloud einrichten (eine Seite, jeder Befehl einzeln): docs/CLOUD-SETUP.md (voller Text oben im Bericht zu Phase 13).
- Vor der Veröffentlichung entscheiden: docs/VOR-DER-VEROEFFENTLICHUNG.md.

**Entscheidungen ohne dich:** 18, alle in docs/ENTSCHEIDUNGEN.md.

**Abschlussbericht an den Planer-Claude:** docs/ABSCHLUSSBERICHT.md (gleicher Text wie im Chat).

## Nachtrag Cloud-Diagnose (29.11.2026)

**Befund:** Groq antwortete auf jede Anfrage des Dienstes nach 0,1 s mit 403. Laut Doku und Berichten hat ein 403 dort drei
mögliche Quellen (docs/CLOUD.md, Abschnitt „403“):
1. Cloudflare-Schutz vor der API, Text „error code: 1010“. Er prüft die Signatur der Anfrage, auch den User-Agent, und antwortet
   vor der Schlüssel-Prüfung. Im Groq-Forum gibt es einen Bericht: Python urllib ohne eigenen User-Agent bekam 1010.
2. Cloudflare-Seite „Access denied“: eine Sperre nach Netz oder Region (Berichte für fly.io, Azure). Ein User-Agent hilft dann
   nicht.
3. Groq-JSON `permissions_error` mit `model_permission_blocked_org` oder `_project` (dokumentiert). Das Modell ist dann im Konto
   gesperrt, kann aber trotzdem in der Modell-Liste stehen.

Workers senden laut einem Miniflare-Bericht von sich aus keinen User-Agent. Der Verdacht passt damit zu (1), ist aber nicht
belegt. Die Probe zeigt den Unterschied direkt.

**Gebaut**
- Dienst `cloud/`:
  - `src/provider.js` (neu): User-Agent `SkyAttribute-Cloud/1.0`, Schlüssel ohne Leerzeichen, Anfrage nach Groq-Doku, Fehlercodes,
    Meldung ohne Schlüssel lesen, Probe.
  - `worker.js`: an die Mod geht `{"error":"provider error 403","code":"denied","left":…}`. Neue Admin-Pfade `/v1/admin/probe`,
    `/counters-clear` und `/settings-reset`.
  - `store.js`, `limits.js`: neue Einstellung `schemaMode` und `clearCounters()`.
  - `validate.js`: null-Felder fallen weg; mehr als drei Aufrufe werden gekürzt statt verworfen.
  - `tools/admin.mjs`: `probe`, `counters clear`, `settings reset` (statt `reset`), `schema`, `max-tokens`.
  - `wrangler.toml`: `SCHEMA_MODE = "strict"`, `MAX_TOKENS = "800"`.
  - Tests: 26 statt 15.
- Mod:
  - `CloudClient`: Fehlertext und Code des Dienstes stehen jetzt in der Meldung.
  - `CloudCheck`: zeigt Text und Code bei jedem Fehler, fasst die Fehler zusammen und verweist auf `probe`. Bei `rate` wartet er
    einmal 25 s; der Grenz-Test läuft nur mit `-PcloudLimits=true`.
  - `HttpLlmClient`: User-Agent `SkyAttribute-Mod/1.0` beim eigenen Schlüssel.
  - 151 Unit-Tests.

**Anfrage nach Groq-Doku:**
- `max_completion_tokens` statt `max_tokens` (veraltet).
- `json_schema` mit `strict: true`: für gpt-oss-20b freigegeben, Schema garantiert. Dafür sind alle Felder required, optionale
  nullbar und `additionalProperties` ist false.
- Ohne strict kann eine Antwort mit 400 am Schema scheitern.
- Nicht dokumentiert sind `maxItems` und enum mit null. `maxItems` ist deshalb weg, optionale Auswahllisten stehen als `anyOf`. Die
  Probe testet bei einem Formatfehler `loose` und `json` gleich mit.
- `reasoning_effort: low` und der Modellname stimmen.

**Grenzen und Kosten (Groq):**
- Preise je Mio. Token: 0,075 $ ein (0,037 $ aus dem Cache), 0,30 $ aus. Geschätzt kostet eine Frage 0,0002–0,0003 $; die echten
  Token zeigt die Probe.
- Grundgrenzen für gpt-oss-20b: 30/min, 1.000/Tag, 8.000 Token/min, 200.000 Token/Tag. Cache-Token zählen nicht.
- Geschätzt reicht das für ≈ 400 Fragen am Tag.

**Reihenfolge für den Betreiber:** im Ordner `cloud` erst `npm test`, dann `npx wrangler deploy` und `node tools/admin.mjs probe`.
Nur bei „Step 1 works“ weiter: `node tools/admin.mjs counters clear` (nur wenn frühere Läufe die Tagesgrenzen verbraucht haben),
dann im Projekt `.\gradlew cloudCheck -PcloudUrl=<adresse>`. Danach die Grenzen zurück auf `limits 40 80 1000`.

**Getestet:**
- 26 Dienst-Tests ohne Netz.
- Probe und neue Befehle im lokalen Lauf gegen nachgestellte Fehler.
- `wrangler deploy --dry-run`: das Bündel baut.
- 151 Unit-Tests der Mod.

**Nicht getestet:**
- Nichts gegen Groq oder den echten Dienst (kein Schlüssel, kein Ausrollen).
- Ob der User-Agent das 403 behebt und ob Groq strict annimmt, zeigt erst die Probe.
- Kein Selbsttest im Spiel.
- Nebula unverändert.

## Nachtrag: Antworten des Planers zur Cloud-Diagnose (29.11.2026)

**1. Abgelehnte Fragen zählen nicht.**
- Gezählt wird weiter vor dem Aufruf, damit gleichzeitige Fragen die Grenze nicht überholen.
- Ohne Antwort des Anbieters gibt der Dienst die Frage zurück: `key`, `denied`, `model`, `format`, dazu `rate`, `busy` und
  `unreachable`.
- Es zählen `plan`, `answer` und `timeout`, weil das Modell dort wahrscheinlich gerechnet hat.
- Das Zurückgeben gilt nur am selben Tag (UTC) und nie unter null. Eine Installation ohne gezählte Frage erscheint nicht in den
  Zahlen.
- cloudCheck zählt genauso („N given back“).
- Tests:
  - jeder Code einzeln;
  - Tageswechsel während des Aufrufs;
  - sechs gleichzeitige Fragen bei Grenze 3 ergeben genau drei Aufrufe.

**2. Mistral als ein Befehl:** `node tools/admin.mjs provider mistral`, zurück mit `provider groq`.
- Der Befehl setzt Adresse, Modell `ministral-8b-2512`, `max_tokens` und Format strict. `reasoning_effort` fällt weg.
- Der Schlüssel kommt aus dem eigenen Geheimnis `MISTRAL_KEY`.
- Nach der Doku:
  - Mistral kennt `max_completion_tokens` nicht und lehnt unbekannte Felder mit 422 ab.
  - `json_schema` mit `name`, `schema`, `strict` hat dieselbe Form wie bei Groq.
  - Was strict dort bewirkt und wie null-Felder, `anyOf` und `maxItems` gehen, steht nicht da. Die Probe testet strict, loose
    und json.
  - API nur mit aktivierter Abrechnung. Training-Schalter in der Konsole (Voreinstellung unklar, beim Einrichten ausschalten).
- Der Dienst liest jetzt auch Mistrals Fehlerformen.

**3. Tagesdeckel 400** (Standard). CLOUD-SETUP.md sagt, wo die echten Grenzen stehen (console.groq.com/settings/limits) und wie
man den Deckel aus den Token der Probe ausrechnet und anhebt. Kosten am Deckel: ≈ 0,08–0,12 $ pro Tag, ≈ 2,40–3,60 $ pro Monat.

**Getestet:**
- 31 Dienst-Tests.
- Lokaler Lauf: `provider mistral`/`groq` und Probe gegen ein Mistral-ähnliches Verhalten.
- `wrangler deploy --dry-run`.
- Unit-Tests der Mod.

**Nicht getestet:** Mistral und Groq echt.

**Hinweis:** Gespeicherte Grenzen gehen vor `wrangler.toml`. Nach dem Ausrollen `limits 40 80 400` setzen.

## Nachtrag: kleinere Anfrage, Warten bei „rate“, Stufen und Grenzen (29.11.2026)

**Anlass:** Groq nimmt das Modell an (Probe 200 ok). Zwei Befunde: Ein Satz kam als „provider error 400 (plan)“ zurück, und
Probe-Schritt 4 bekam 429: Stufe on_demand, 8.000 Token je Minute, 3.335 Token für eine Plan-Anfrage, also etwa zwei Fragen je
Minute für alle Spieler.

**Gebaut:**
- **Anleitung 9.310 → 6.969 Zeichen (−25 %), Trefferquote gleich.** `ModelAssistant.SYSTEM`, `Tools.ALL`, `cloud/src/prompt.json`.
  Gemessen mit `gradlew modelBench` (qwen3.5:4b, 147 Sätze), elf Fassungen, Tabelle in docs/ASSISTANT.md („Anleitung kürzen“):
  - vorher 98 % (144/147), jetzt 98 % (144/147);
  - die ersten beiden Schnitte waren zu hart: 90 % (4.837 Zeichen) und 86 % (4.478);
  - Gesprächssätze: 40 von 42 (vorher 41); der Fehler „max hunter fortune“ → `pause_goal` war vorher schon einmal da.
  - Neu im Bench: `-PbenchPrompt=<datei>` (Anleitung aus einer Datei), `summary.md` nennt ihre Größe.
- **Token am Eingang** (nach Zeichen hochgerechnet von Groqs 3.335 für den alten Stand): strict ≈ 2.640 (−21 %), json ≈ 2.100
  (−37 %). **Das Ziel „unter 1.500“ ist nicht erreicht**; darunter fällt die Quote (siehe oben). Warum es trotzdem reichen kann:
  Token aus dem Zwischenspeicher zählen laut Groq-Doku nicht gegen die Minuten-Grenze (Schätzung ≈ 26 Fragen je Minute, wenn er greift,
  ≈ 2–3, wenn nicht).
- **Dienst:** bei „rate“ (429) mit Wartezeit bis 4 s wartet er (Kopfzeile `retry-after` oder „try again in …“, plus 250 ms) und fragt
  **einmal** neu; die Frage zählt einmal. Kein Warten bei Tagesgrenze, 413, längerer Zeit oder knapper Frist; ohne Zeitangabe 1,5 s.
  Danach `rate` wie bisher (Frage zurückgegeben, Mod antwortet mit den Regeln). `cloud/src/worker.js`, `provider.js`.
- **Antwort-Höchstlänge 600** statt 800 (`wrangler.toml`, `store.js`). *Später am selben Tag wieder auf 800 gestellt, siehe den Nachtrag unten.*
- **Probe:** zweite gleiche Frage (Zwischenspeicher, Zeile „Cache“), Minuten-Budget aus den Kopfzeilen, Zahlen der Ablehnung
  („Limit …, Used …, this question asked for …“), rechnet „A question counts about … tokens, so about … questions per minute“ und
  sagt, ob Groq die Höchstlänge der Antwort beim Eingang mitrechnet; wartet bei „rate“ selbst; `probe all` vergleicht strict, loose
  und json.
- **docs/CLOUD-SETUP.md, „Groq-Grenzen“:** welche Stufe, Grenzen je Stufe mit Quelle und Datum, Fragen pro Minute, was der Dienst bei
  „rate“ tut, was dann hilft. Dazu CLOUD.md, ASSISTANT.md, TESTEN.md, ENTSCHEIDUNGEN.md (34–40).

**Versionen:** unverändert (Mod 1.0.0-rc.1, Dienst-Anleitung neu erzeugt).

**Abweichungen vom Prompt und Gründe:**
- „Unter 1.500 Token“ nicht erreicht (Grund: Trefferquote, siehe oben).
- „Nur die zur Frage passenden Werkzeuge mitschicken“ nicht gebaut: nicht sicher möglich und bricht den Zwischenspeicher
  (Entscheidung 35).
- ~~Die Stufen der Groq-Doku konnte ich nur teilweise lesen: die Free-Spalte der Grenzen-Tabelle kam nicht an, und die rate-limits-Seite
  (8.000 Token je Minute) widerspricht der models-Seite (250.000).~~ **Falsch, berichtigt im nächsten Nachtrag:** Die erste Tabelle der
  Seite ist der Reiter Free (8.000), die Developer-Tabelle (250.000) erscheint erst nach einem Klick; die Seiten widersprechen sich nicht.
- Ob Groq die Höchstlänge der Antwort beim Eingang mitrechnet, steht in keiner Doku; die Probe zeigt es.
- In `SkyAttribute.java` stand der Aufruf `dev.skyattribute.util.modulea.run();` (seit 02:45, aus der abgebrochenen Antwort; die Klasse
  gab es nicht, der Build brach ab). Ich habe die Zeile entfernt und die Klasse nicht angelegt (Entscheidung 40).

**Nicht getestet:** alles am echten Dienst (kein Schlüssel, nichts ausgerollt): ob der Zwischenspeicher greift, die echten Token, ob
das Warten reicht, die Trefferquote des Cloud-Modells mit der kürzeren Anleitung, „400 plan“ (auf deine nächste Probe-Ausgabe warten).
Nichts in Nebula installiert.

**Getestet:** 151 Unit-Tests, 34 Dienst-Tests (`npm test`), lokaler Lauf der Probe gegen nachgestellte Grenzen, elf Bench-Läufe.

**Offene Fragen an den Planer-Claude:**
1. Flex (zehnfache Grenzen, nur Developer, Feld `service_tier`) bauen, falls die Probe 0 % Zwischenspeicher zeigt?
2. Das Cloud-Modell am echten Dienst mit allen 147 Sätzen messen (kostet etwa 0,05 $ und 147 Fragen des Tagesdeckels), damit eine
   kürzere Anleitung nur für die Cloud möglich wird?

## Nachtrag: Developer-Stufe, Messung am echten Dienst (29.11.2026)

**Anlass:** Der Planer hat die Groq-Seite gelesen: Die Tabelle, die ich als Developer eingetragen hatte (8.000 Token je Minute), ist
der Reiter **Free**. Das Konto lief auf Free; der Besitzer stellt auf Developer um. Dazu die Aufgaben 1 bis 5.

**Berichtigung zuerst:** Ich hatte geschrieben, die rate-limits-Seite sei die Developer-Tabelle und widerspreche der models-Seite.
Das war falsch. Ein Unter-Agent hatte den Satz „base limits for the Developer plan“ über der Tabelle für bare Münze genommen, und ich
habe nicht selbst nachgesehen. Jetzt habe ich beide Reiter im Browser gelesen (29.11.2026): Free 30 Anfragen/min, 1.000/Tag,
8.000 Token/min, 200.000/Tag; Developer 1.000/min, 500.000/Tag, 250.000 Token/min, keine Token-Grenze am Tag. Das deckt sich mit dem
Planer.

**Gebaut:**
- **Doku richtiggestellt:** docs/CLOUD-SETUP.md (Schritt 2: Upgrade auf Developer, Geklappt-Prüfung „250K“ unter Settings › Limits, erst
  danach das Ausgabenlimit; Abschnitt „Groq-Grenzen“ mit der Tabelle Free / Developer, Quelle und Datum; Fragen pro Minute für beide
  Stufen, Free nur als Warnung; Tagesdeckel 40 / 80 / 400 als reine Kostengrenze; Kosten), docs/CLOUD.md, ASSISTANT.md, TESTEN.md,
  ENTSCHEIDUNGEN.md (41–47). „Die Seiten widersprechen sich“ ist gestrichen.
- **Probe nennt die Stufe** (`cloud/src/provider.js` `tierOf`, `tools/admin.mjs`): aus `x-ratelimit-limit-tokens`, nur bei Groq; unter
  50.000 „Free plan size – upgrade to Developer under Settings › Billing“, sonst „Developer“. Bei „400 plan“ zeigt sie, wie viele
  Zeichen das Modell geschrieben hatte (nie den Text), und was zu tun ist (Höchstlänge oder Schema). Das gesperrte Ausgabenlimit (400
  `blocked_api_access`) sagt sie im Klartext.
- **Messfrage `POST /v1/admin/ask`** (`cloud/src/worker.js`, nur mit Admin-Schlüssel): wie die Frage eines Spielers (gemeinsame
  Funktion `askProvider`: Anleitung, Schema, Prüfung, Warten bei „rate“), aber ohne Zählen und Grenzen, mit eigener Höchstlänge
  (höchstens 4.000), Frist 30 s und Warten bis 20 s. Zurück gehen Plan, Token ein/aus Cache/aus, Denk-Token, Abbruchgrund, Zeit,
  Minuten-Budget, Stufe und bei Fehlern Art, Meldung und wie weit das Modell war. Nichts wird gespeichert.
- **`gradlew cloudBench [-PbenchLimit=N]`** (`CloudBench.java`, Test-Quelltext): die 147 Sätze von `modelBench` einzeln über die
  Messfrage; die Mod prüft und löst die Namen wie im Spiel auf und beurteilt mit demselben Code wie der lokale Bench
  (`ModelBench.judge`, neu herausgezogen). Höchstlänge beim Messen 2.000; am Anfang Zahl der Fragen, geschätzte Kosten (≈ 0,05 $) und
  Dauer (≈ 8 min); wartet nach den Rate-Kopfzeilen; bricht ab bei Free-Größe nach der ersten Antwort, Tagesgrenze, abgelehntem
  Schlüssel und nach fünf Fehlern in Folge. Bericht `build/cloud-bench/summary.md` (Treffer insgesamt und je Satzgruppe, mit und
  ohne Rückfall, Zeit, Token, Denk-Token, Abbruchgründe, Kosten, größte Länge, Vorschlag für `max-tokens`) und eine Datei mit jedem
  Satz. Nur die Testsätze der Mod; weder Adresse noch Schlüssel stehen im Bericht.
- **Antwort-Höchstlänge wieder 800** (war kurz 600). Nach der Messung: größte gemessene Länge × 1,5, mindestens 800 (`max-tokens`).

**Versionen:** unverändert (Mod 1.0.0-rc.1).

**Abweichungen vom Prompt und Gründe:**
- Der Standard 600 aus dem vorigen Nachtrag ist zurückgenommen (Planer: das Denken zählt zur Länge).
- Dazu kleine Zugaben, die nicht verlangt waren: die Klartext-Meldung bei gesperrtem Ausgabenlimit (Entscheidung 46) und
  `ModelAssistant.understand` schickt jetzt Satz und Kontext einzeln mit (nötig, damit der Mess-Weg wie ein Spieler fragt).
- Keine Konten, nichts ausgerollt, keine Schlüssel, **keine Anfragen an Groq** (nur die Doku-Seiten gelesen). Kein Flex, keine zweite
  Anleitung.
- `modulea`: Entscheidung 40 vom Planer bestätigt.

**Getestet:** 41 Dienst-Tests (`npm test`), 163 Unit-Tests der Mod (darunter 12 für `cloudBench`), Probe im lokalen Lauf,
`gradlew cloudBench -PbenchLimit=6` gegen den lokalen Dienst mit dem lokalen Modell (Weg und Bericht; die Trefferzahlen dort sind
wertlos, weil Ollamas OpenAI-Weg das Denken nicht abschaltet).

**Nicht getestet:** alles am echten Dienst: ob Groq `blocked_api_access` und `failed_generation` so liefert, wie die Doku sagt, ob das
Modell bei Developer ohne „rate“ durchläuft, die echte größte Länge, die Trefferquote von gpt-oss-20b, die Kosten je Frage.

**Offene Fragen an den Planer-Claude:** keine. Als Nächstes: der Besitzer stellt auf Developer um, rollt aus (`npm test`,
`npx wrangler deploy`), schickt `probe`, `probe all`, `cloudCheck` und `cloudBench`; ich werte aus und setze den Standard für
`max-tokens`.

## Phase 14 – Jäger-Werkzeuge und Milestones (1.0.0-rc.2, 29.11.2026)

**Gebaut** (alles in der bestehenden HUD-Karte, der Führung, der Seite „Profile“, „Next steps“ und dem Assistenten; keine neue Karte, keine
neue Seite, keine eigenen Titel für Milestones; nichts klickt, zielt, geht, wirft, platziert oder sammelt ein)
- **Fallen** (Paket `hunt`, ohne Minecraft, getestet): `TrapReader` (Chatzeile, Toolkit, Tab-Widget „Shard Traps“), `TrapBook` (je Profil: Insel,
  Stelle, Zeit, Nummer, Zustand platziert/voll/eingesammelt, JSON), `Trap`, `Islands`. Quellen: die echte Chatzeile „You placed a Trap near a Shard
  location! (1/5 Hunting Traps placed)“ (Stelle = Spieler, dann das neue Objekt in 6 Blöcken Nähe, `read/TrapWatch`), das Hunting Toolkit
  („Huntrap #N“, verbindlich für die Nummern) und der Tab-Block (Wortlaut angenommen). Unbekannte Zeilen und der ganze Tab-Block gehen in den
  learn-Ordner; es gibt keinen erfundenen Timer: voll oder Restzeit nur, wenn das Spiel es schreibt, sonst „placed 12 min ago“.
- **Milestones** (`hunt/Milestones`): David's Cloak im echten Format (sieben Einträge, „2,666/3k“, „Max level reached!“), je Profil mit Lesezeit.
  Seite Profile: sieben Zeilen mit nächster Stufe, Balken und „2,666 / 3,000“ oder „Max“, „Read … ago. Open David's Cloak to update.“
  **Keine Vorhersage** (Entscheidung 48: an den echten Daten nicht belegt).
- **Shards pro Stunde** (`hunt/HuntSession`): aus den Fängen, die der Chat-Leser zählt; Menge, aktive Zeit, pro Stunde, je Insel; im ausführlichen HUD
  eine Zeile; Seite Profile: Block mit „Reset“. Dafür kennt der Chat-Leser jetzt die echten Fangzeilen (CAPTURE!, CHARM!, LOOT SHARE, „caught x2“, „… x2“).
- **HUD:** eine Zeile „Traps 3/5 · 2 full“ nur auf der Insel mit Fallen (auch im Einfach-Modus); im Einfach-Modus nennt die oberste Zeile die volle
  Falle („Empty trap #2“). Titel „TRAP FULL“ nur beim Übergang auf „voll“ (Einstellung auto/on/off, auto = aus, wenn SkyGlass geladen ist).
- **Nächster Schritt:** Home („Next steps“ und Einfach-Modus, auch ohne Ziele) nennt die volle Falle; Führung (J) führt zur nächsten vollen Falle
  der Insel (Schalter „Lead to full traps“); ohne bekannte Stelle sagt sie das ehrlich.
- **Assistent:** „sind meine Fallen voll“, „wie weit bin ich bei den Milestones“, „wie viele Shards pro Stunde“ (und englisch) aus den gelesenen
  Werten; ohne Werte nennt er das Menü. Nur Regeln, vor dem Modell; Modell-Prompt und Werkzeuge unverändert.
- **Nachbau:** `/skyattribute demo traps` (echte Chatzeile, Tab-Block im angenommenen Wortlaut, Toolkit im echten Format) und `demo cloak`.
- **Einstellungen:** `hudTraps`, `hudSession`, `trapTitle`, `guideTraps` (Seiten HUD und Settings › General › Guide).

**Geprüft**
- Unit-Tests: **219** grün (davon 56 neu: `HuntTest` 39, `HuntAssistantTest` 12, `HuntChatTest` 5).
- Selbsttest in der Testwelt (`gradlew runAutotest`, Lauf 20261129-052836): **90 Prüfungen ok, 0 Fehler**, 151 Stationen; neu 15 Stationen „Hunt: …“ und zwei im Einfach-Modus
  (Nachbau Toolkit und Cloak, HUD-Zeile mit mittlerer Zeichenzeit unter 0,2 ms, Titel, Sitzung mit Reset, Profile in allen drei Themes, Führung
  zur vollen Falle, Einfach-Modus).
- Installiert in Nebula(1): **ja**, am 29.11. um 06:01, nachdem der Nutzer Minecraft geschlossen hatte (vorher lief es dort seit 04:59 und blieb unberührt). rc.1 entfernt, genau eine `skyattribute-*.jar` (`skyattribute-1.0.0-rc.2.jar`, Prüfsumme gleich dem Build: 28b9067d…), ohne Cloud-Adresse.

**Nicht geprüft** (nur auf Hypixel; Punkte in TESTEN.md)
- Der Inhalt des Tab-Widgets „Shard Traps“ und eine volle Falle im Toolkit wurden nie gesehen: beide Leser arbeiten mit angenommenen Wörtern und
  schreiben den echten Wortlaut in den learn-Ordner. Bis dahin kann „TRAP FULL“ ausbleiben, ohne dass etwas kaputt ist.
- Wie ein Einsammeln im Chat aussieht, ob die neue Falle die kleinste freie Nummer bekommt, ob der Tab alle oder nur die Fallen der Insel nennt.
- Ob die Fangzeilen wörtlich so lauten (SkyHanni-REPO) und ob „You sent … to your Hunting Box“ zusätzlich zu einer Fangzeile kommt.
- Ob die Falle ein Objekt in der Welt ist (Stelle).

**Abweichungen vom Prompt** (Gründe in ENTSCHEIDUNGEN.md 48–62)
- Chat-Leser erweitert um die echten Fangzeilen (nicht verlangt, aber ohne sie zählt „Shards pro Stunde“ auf echten Zeilen falsch oder gar nicht).
- Keine Vorhersage bei den Milestones; Zahl und Grund in Entscheidung 48.
- Eine Falle, die nur das Toolkit kennt, hat keine Insel und erscheint in keinem HUD (nur auf Profile und in „Next steps“).
- Die Fallenzeile steht auch im Einfach-Modus; die Sitzungszeile nur im Expert mode mit ausführlicher Dichte.

**Offene Fragen an den Planer**
1. Was schreibt das Tab-Widget „Shard Traps“ (eine Zeile je Falle oder nur die vollen)? Reicht es, den learn-Ordner nach einer Runde mit einer vollen Falle zu lesen?
2. Soll „You sent … to your Hunting Box“ als Fang zählen, wenn sich zeigt, dass es keine zweite Zeile zu einer Fangzeile ist?
3. Darf die Mod nach dem Einsammeln auf das Toolkit oder den Tab warten, oder gibt es eine Chatzeile dafür (die Mod hat keine gesehen)?

## Nachtrag: Cloud auf Groq Free, Grenzen 10 / 20 / 70 (29.11.2026)

Auf Auftrag des Nutzers („Ja, umstellen“) sind die Entscheidungen 63 und 64 des Besitzers umgesetzt. **Das Groq-Konto ist Free** (gratis;
Entscheidung 63 hebt die Developer-Entscheidung 42 auf), die **Tagesgrenzen** stehen auf **10 / 20 / 70** (je Installation / je Internet-Adresse /
alle zusammen). 70 ist die Tagesgrenze von Free (etwa 70 Fragen, 200.000 Token).

**Geändert**
- Standardwerte: `cloud/wrangler.toml`, `cloud/src/store.js`, `cloud/dev/local.mjs` (lokaler Lauf), Beispiel in `cloud/tools/admin.mjs`.
- Probe (`admin.mjs`): auf Free nennt sie die Stufe als gewollt („Account: Groq Free …, the plan this service is meant for“; etwa 2–3 Fragen je Minute
  und 70 am Tag) und rät nicht mehr zum Upgrade.
- `gradlew cloudBench`: auf Free-Größe bricht er nur noch ab, wenn der Lauf mehr als die Hälfte der 200.000 Token am Tag nähme (mehr als 34 Fragen);
  die Meldung nennt `-PbenchLimit=34`. Kleinere Läufe gehen und sagen, wie viel vom Tag sie brauchen.
- `gradlew cloudCheck`: bei der Grenze 10 je Installation bleibt nach den zehn Sätzen nichts übrig; der Grenz-Test fragt dann eine elfte, die abgelehnt
  werden muss (vorher „nicht versucht“).
- Doku: `docs/CLOUD-SETUP.md` (Schritt 2 ohne Upgrade und Ausgabenlimit, „Welche Stufe? Free“, „Tagesgrenzen (10 / 20 / 70) und Tagesdeckel
  anheben“, Kosten, Messen auf Free), `docs/CLOUD.md`; Entscheidungen (Nr. 63, 64 umgesetzt, neu Nr. 72), Testliste, Abschluss und
  VOR-DER-VEROEFFENTLICHUNG nachgezogen.

**Geprüft**
- Dienst: `npm test` 41 von 41 grün (die Tests setzen ihre eigenen Grenzen; die neuen Standardwerte ändern sie nicht).
- Unit-Tests: 220 grün; `CloudBenchTest` hat 13 Tests, neu der ganze Lauf auf Free mit Hinweis `-PbenchLimit=34` und eine Stichprobe von 20 Sätzen.
- Lokaler Lauf `node dev/local.mjs` (aufgezeichnete Antworten, kein Netz) mit den neuen Standardwerten und
  `gradlew cloudCheck -PcloudUrl=http://127.0.0.1:8787 -PcloudLimits=true`: „limit per installation 10“, 10 von 10 Treffer, „Counting: left 10 -> 0 after
  10 questions, 10 counted: ok“, „Limit per installation: ok – 0 more answered, then refused (429)“. Den lokalen Dienst habe ich danach beendet.

**Nicht gemacht** (Besitzer; braucht Konto und Schlüssel): neu ausrollen (`npx wrangler deploy`), beim ausgerollten Dienst
`node tools/admin.mjs limits 10 20 70`, falls früher `limits` gesetzt wurde (gespeicherte Werte gehen vor `wrangler.toml`), `probe`, `cloudCheck`, eine
Stichprobe `cloudBench -PbenchLimit=34`. Keine Anfrage an Groq, kein Ausrollen, kein Schlüssel.

## Nachtrag: Die Mod ergänzt ein vergessenes set_stock (29.11.2026)

Auftrag des Planers: Der Satz „ich hab 40 newts und will hunter fortune maxen“ verfehlte in jedem `cloudCheck` das `set_stock`. **Jetzt** setzt die Mod
es selbst dazu, wenn ein Satz „ich hab N <Shard>“ sagt und der Plan des Modells es nicht hat (`ModelAssistant.complete`, Entscheidung 73).

**Gebaut**
- `ModelAssistant.complete` / `impliedStock`: Verb mit Zahl dahinter (ich hab/habe/besitze, i have/got/own/’ve), der Name bis zum ersten Stoppwort, eindeutig
  erkannt (`Nlu.findShard`); der Aufruf steht vorne. Kein Fragezeichen, keine Frage („do i have …“), keine Rückfrage des Modells, kein Fund bei Zeitangaben
  („40 minutes“) oder unbekannten Namen. Aufgerufen nach dem Lesen des Plans in `respondIn` und in `understand` (damit messen `modelBench` und `cloudBench`
  denselben Plan wie ein Spieler).
- `cloudCheck` (Testquelltext): `CloudCheck.toolsFor` zählt, was ein Spieler bekäme, und zeigt „[the mod adds [set_stock], the service left it out]“ samt Hinweiszeile.
- Anleitung, Werkzeugliste und Cloud-Anleitung (`prompt.json`) bleiben unverändert.

**Geprüft:** `ModelStockTest` (11 Tests: Ergänzung vorne, nichts doppelt, englisch, zwei Aussagen, Fragen und Zeitangaben bleiben, Rückfrage bleibt, ganzer Weg mit
Vorschau, Apply und Undo, `understand`, `cloudCheck.toolsFor`); alle 231 Unit-Tests grün. Kein Selbsttest-Lauf, keine Messung am Modell (kein Ollama, kein Groq).

**Nicht geprüft / offen**
- `cloudCheck` gegen den echten Dienst (Besitzer): soll bei dem Satz 10 von 10 zeigen, mit dem Hinweis, dass `set_stock` von der Mod kommt.
- Die Trefferquoten in docs/ASSISTANT.md sind vor der Ergänzung gemessen.
- Die installierte rc.2-Jar in Nebula(1) hat die Ergänzung noch nicht (Quelltext geändert, Jar nicht neu gebaut, nichts installiert); sie kommt mit dem nächsten Bau (rc.3).

## Phase 16 – Der Assistent als eingebaute KI, modern (1.0.0-rc.4, 29.11.2026)

**Gebaut**
- `gui.AssistantPanel` neu als Chat „SkyAttribute AI“: Kopf (Symbol, Name, Statuszeile mit Punkt grün/blau/grau, Fragen für heute, „Neuer Chat“),
  „3 Tipps“ zum Aufklappen, Verlauf mit Blasen (Frage rechts, Antwort links mit KI-Symbol; Teile: Text, Karte, Chips, Knöpfe, Balken, Vorschau),
  drei pulsierende Punkte, Senden wird Stopp, Einlaufen Wort für Wort (Stand im Eintrag, Klick oder Enter zeigt alles), Begrüßung mit drei
  Vorschlägen, Einwilligung als erste Nachricht, rundes Eingabefeld in der Sprache des Gesprächs.
- `ui`: Chat-Maße in `Ui`, `Typo.wrapLines`, Symbole `NEW_CHAT`, `ARROW_UP`, `CHEVRON_UP`, `Button.pill()`, `TextField.pill()/insetRight()/placeholder()`,
  neu `widget.Link` und `widget.TableCard` (umbrechende Zellen, ab vier Spalten Liste), `UiScale.forceMin` (nur Selbsttest).
- `assistant`: `ModelNames` (Anzeigenamen), neue Sätze in `Texts` (`ai.*`, `consent.ask/on/local/link`, `sug.max`, `ask.max`), Abwechslung
  (`Texts.alt`, `Texts.vary`, 31 Fälle, reihum), `Lexicon.MAX` mit „maxen“, „maximieren“. `CloudClient.Status.model`, `CloudRuntime.model()`.
- Dienst: `/v1/status` nennt das Modell (`cloud/src/store.js`), Dienst-Test.
- Selbsttest: 24 Chat-Stationen (Ersatz-Dienst mit Modellname und Anhalten, Ersatz für Ollama), Zeichenzeit der Spalte als Spalte „ai“ im
  Bericht, je Station „before NN“ und „col=“; echte GUI-Stufe 4 (Fenster 1600 × 960), auch in den alten Stationen „Scale 4“.
- `tools/BeforeAfter.java` (Vorher-/Nachher-Bilder), Tests `ModelNamesTest` (3), `TextsVariantTest` (5), `ProviderTest` erweitert.

**Versionen:** 1.0.0-rc.4; Minecraft 26.2, Fabric Loader 0.20.1, Fabric API 0.161.0+26.2, Java 25 (unverändert). Jar
`skyattribute-1.0.0-rc.4.jar`, gebaut mit der Adresse des Dienstes (`-PcloudUrl=<adresse>`, Adresse aus dem Prompt, steht in keiner Datei des Projekts), SHA-256
`4c17828bb8cbfc83885cb2988440067192ba568110f69f38f802283942d50f8f`.

**Geprüft:** 239 Unit-Tests, 42 Dienst-Tests. Selbsttest Lauf 20261129-110157 (mod 1.0.0-rc.4): 175 von 175 Stationen, 114 Prüfungen ok,
0 Fehler, Guard leer, Sandbox unverändert. Zeichenzeit der Spalte im Mittel 0,113 ms je Frame (alle 133 Stationen mit Spalte), 0,12 ms in den
23 Chat-Stationen; einzelne Frames bis 10,6 ms nur beim Eintreffen der ersten Antwort (Neuaufbau, erstes Laden). Vorher-/Nachher: 23 Paare in
`run/config/skyattribute/selftest/20261129-110157/before-after/` (Übersicht sheet-1 bis sheet-4), alt = Lauf 20261129-052836.

**Abweichungen vom Prompt (Grund)**
- „8 Fragen heute“ steht nur da, wo es passt; neben „Online · GPT-OSS 20B“ steht „8 heute“ (ganzer Satz im Tooltip): 200 Einheiten Breite
  reichen nicht für beides (Entscheidung 75).
- Der Einklappen-Knopf der Spalte entfällt (der Schalter oben rechts bleibt), das X heißt jetzt „Neuer Chat“ (76).
- Die Einwilligung kommt beim ersten Satz, nicht schon beim Öffnen (vorher geht nichts hinaus) (77).
- Vorschläge mit Verlauf nur auf Shard-Seite und Planner (78); Tabellen ab vier Spalten als Liste (79).
- Die alten Stationen „Scale 4“ geändert: sie liefen bei 1600 × 900 still mit Stufe 3 (84).
- In den Regeln neu „maxen“, „maximieren“ (deutsche Vorschläge); Anleitung, Werkzeuge und Schema des Modells unverändert.

**Nicht getestet**
- Echter Dienst: Feld `model` (erst nach dem Ausrollen; bis dahin zeigt der Kopf nur „Online“). Echtes Ollama (nur Ersatz für Version und
  Modell-Liste), Hypixel.
- Mit der Hand: Klick und Enter zum Überspringen, Pfeil hoch, Stopp, Tooltips (Liste in TESTEN.md).
- Installiert am 29.11.2026 um 11:12 in Nebula(1), nachdem Minecraft dort geschlossen war: einzige skyattribute-Jar, Prüfsumme gleich dem
  Build. Die rc.3 des Planers (mit Cloud-Adresse, sonst ohne Kopie) liegt in `build/libs/replaced/skyattribute-1.0.0-rc.3-nebula.jar`.

**Offen**
- Phase 15 (Fallen-Zeilen, loose als Standard, cloudCheck ab 8 von 10): ihr Prompt ist in dieser Sitzung nie angekommen.
- Ausrollen des Dienstes (Besitzer), dann `cloudCheck` gegen den echten Dienst.

## Phase 15 – Fallen-Zeilen, Cloud-Feinschliff, Satz zu Minderjährigen (1.0.0-rc.5, 29.11.2026)

Der erste Prompt zu Phase 15 kam in dieser Sitzung nie an; gebaut ist der Teil, den der Planer neu geschickt hat (auf Stand rc.4). Zu Beginn den
learn-Ordner der Nebula-Instanz gelesen: neu waren die echte HUNT-Zeile (10:29) und zwei echte Tab-Blöcke „Shard Traps“ („Trap 1: Empty“, 06:03
und 10:31), dazu die Box-Zeilen von 03:14.

**Gebaut**
- `hunt.TrapReader`: HUNT-Zeile (Zahl voller Fallen), `[Click here to collect them.]`, Aufheben-Zeile (Wiki), beide Platzier-Formen, Tab-Zeilen
  „Trap N: Empty“ (Nummer ohne „#“, ausdrücklich leer).
- `hunt.TrapBook`: `hunt` (gleich viele oder weniger Fallen: alle voll, fehlende ohne Insel dazu; mehr: nur die Zahl), `pickedUp` (eine volle,
  sonst die älteste; Zahl −1), `huntCount`/`fullCount`, Zahl im HUD der Insel, unbekannter Tab-Text lässt „voll“, „Empty“ setzt zurück; JSON.
- `hunt.BoxSends` (neu): Box-Zeile = Umzug (Inventar verliert sie im selben Moment) oder neu; mit Aufheben-Zeile ein Fang aus einer Falle; eine
  Fangzeile desselben Shards kurz davor = derselbe Fang; wartet, solange ein Menü offen ist. `read.ChatReader` erkennt die Box-Zeile (HIGH),
  `read.ReadApplier` meldet Inventar-Verluste, `read.HuntApplier` wendet die Entscheidungen an (Bestand, Sitzung, „From traps“).
- Anzeige: HUD-Schritt „Collect N full traps“, Titel „TRAP FULL“ bei der HUNT-Zeile, Home (nächster Schritt mit Klick-Hinweis), Profil
  (Klick-Hinweis, „From traps“), Assistent (Zahl der HUNT-Zeile, Klick-Hinweis; Modell-Anleitung unverändert). Die Mod klickt nie.
- `/skyattribute demo traps` mit den echten Zeilen (drei Fallen, Tab, HUNT 2, Klick-Zeile, Box-Zeile, Aufheben).
- Dienst: loose als Standard (`wrangler.toml`, Groq-Voreinstellung, Rückfallwert), `status` wieder „Provider: groq“; Probe nennt den Grund bei
  `json_validate_failed` (`validateFailReason`: fertiges JSON oder kurz = Schema, lang = Höchstlänge; nur Länge und ja/nein, nie Text).
- cloudCheck: „Result: ok“ und Exit-Code 0 ab 8 von 10 (`CloudCheck.passed`), keine feste Preiszeile mehr (Fragen des Tages, Modell laut Dienst).
- Minderjährige: Groqs Bedingungen am Original gelesen (Services Agreement „Last Modified: June 22, 2026“, Privacy Policy 12.11.2025, Acceptable
  Use Policy 15.10.2025) und einen Satz vorgeschlagen (Entscheidung 96, VOR-DER-VEROEFFENTLICHUNG.md Punkt 3); nicht eingebaut.
- Tests: `HuntLinesTest` (10), `BoxSendsTest` (6), `CloudCheckTest` (1), `HuntAssistantTest` (+1), `HuntChatTest` (Box-Zeile jetzt verstanden),
  Dienst: Groq-Voreinstellung und Grund bei `json_validate_failed` (+1), Standard loose in den Dienst-Tests.
- Doku: DATA (Abschnitt „Fallen-Zeilen (Phase 15)“ mit Wiki-Fakten: Fangzeit je Seltenheit, Huntrap-Stufen, höchstens 5 Fallen; keine
  Restzeit), TESTEN, ENTSCHEIDUNGEN 86–96, CLOUD (loose, 403 = `model_permission_blocked_org`), CLOUD-SETUP, VOR-DER-VEROEFFENTLICHUNG,
  CHANGELOG, PHASES, CLAUDE.md.

**Versionen:** 1.0.0-rc.5; Minecraft 26.2, Fabric Loader 0.20.1, Fabric API 0.161.0+26.2, Java 25 (unverändert). Jar mit der Adresse des
Dienstes gebaut, SHA-256 `76746ce07af008dcce7d3f7458c8e4cafc856073bd1144bb1766cb358372a87f`.

**Geprüft:** 258 Unit-Tests, 43 Dienst-Tests. Selbsttest Lauf 20261129-114114 (mod 1.0.0-rc.5): 176 von 176 Stationen, 115 Prüfungen ok,
0 Fehler, Guard leer, Sandbox unverändert (neue Station „collect a full trap“, die Fallen-Stationen mit den echten Zeilen).

**Abweichungen vom Prompt (Grund)**
- „Trap Hunts“ zählt nur in der Sitzung („From traps“), nicht im Milestone: keine Vorhersage (Entscheidung 48, 91).
- Die HUNT-Zahl macht einzelne Fallen nur dann „voll“, wenn höchstens so viele liegen; sonst bleibt es bei der Zahl (die Zeile nennt keine
  Nummern; Entscheidung 86).
- Den Satz zu Minderjährigen nur vorgeschlagen, nicht eingebaut (der Besitzer bestätigt den Wortlaut).

**Nicht geprüft**
- Auf Hypixel: die HUNT-Zeile im echten Ablauf, der Klick darauf (selbst), die Aufheben-Zeile (nur Wiki), wie eine volle Falle im Tab heißt,
  ob eine Box-Zeile zu einer Fangzeile dazukommt (Annahme: Fangzeile bis 3 s davor = derselbe Fang).
- Der Dienst mit loose-Standard und neuer Probe (erst nach dem Ausrollen; bis dahin gilt die gespeicherte Einstellung des Besitzers).
- Installiert am 29.11.2026 um 11:59 in Nebula(1), nachdem Minecraft dort geschlossen war: einzige skyattribute-Jar, Prüfsumme gleich dem
  Build; rc.4 liegt in `build/libs/replaced/skyattribute-1.0.0-rc.4-nebula.jar`.

## Nachtrag: Tagesgrenzen 20 / 40 / 500 (29.11.2026)

**Anlass:** „Nachtrag zu Phase 17“ des Planers. Der Besitzer hat die Grenzen im Dienst gespeichert (`limits 20 40 500`, `status` bestätigt).
Grund: Die Probe misst 95 % aus dem Zwischenspeicher (2.304 von 2.438 Token), eine Frage zählt nur etwa 180 Token; auf Groq Free begrenzen
damit 30 Anfragen je Minute und 1.000 am Tag, nicht mehr die Token. Der Prompt zu Phase 17 selbst kam in dieser Sitzung nie an (zuletzt
kam der zu Phase 15 ein zweites Mal); der Nachtrag hängt nicht davon ab.

**Gebaut**
- `cloud/wrangler.toml`: `LIMIT_PER_INSTALL` 20, `LIMIT_PER_IP` 40, `LIMIT_PER_DAY` 500, Kommentar mit dem Grund. Dazu der Rückfall in
  `cloud/src/store.js` und der Standard des lokalen Laufs (`cloud/dev/local.mjs`).
- `cloud/tools/admin.mjs`, `verdict()` auf Free: rät nicht mehr fest „10 / 20 / 70 or lower“. Es nennt Groqs Grenzen (30 RPM, 1.000 RPD,
  8K TPM, 200K TPD) und rechnet aus der Messung (Anteil aus dem Zwischenspeicher, Token je Frage), wie viele Fragen Groq je Minute und Tag
  trägt und was zuerst begrenzt. Dann die Empfehlung 20 / 40 / 500 (Standard aus `store.js`, gleich `wrangler.toml`); trägt die Messung
  weniger als 500 am Tag (kalter Zwischenspeicher), eine kleinere Summe mit dem Rat, die Probe zu wiederholen. Rechnung in
  `cloud/src/provider.js` (`GROQ_FREE`, `freeCapacity`, `freeLimits`), wie `validateFailReason` nur für das Werkzeug.
- Tests: Dienst-Test „standard daily limits 20 / 40 / 500 …“ (`wrangler.toml` und `store.js` gleich) und „Groq Free: questions per minute and
  day …“ (warm, kalt, gemischt, Rundung). `CloudCheck` erwartete keine festen Grenzen (es liest sie aus dem Status); nur Kommentare in
  `CloudCheck.java` und `build.gradle` (Grenz-Test: jetzt zehn Fragen mehr, dann eine Ablehnung).
- Doku: CLOUD-SETUP (Kopf, Schritt 2, Prüfschritte 8–10, „Nach einer Änderung“, Betreiben, Fehlercode `rate`, „Tagesgrenzen“, „Groq-Grenzen“
  mit gemessener Zeile, Kosten), CLOUD, ABSCHLUSS, CHANGELOG (rc.5: neue Grenzen; rc.4: „70 questions a day“ ersetzt), ASSISTANT,
  ENTSCHEIDUNGEN (Nr. 97, Nr. 64 ersetzt), VOR-DER-VEROEFFENTLICHUNG, TESTEN. README und MODRINTH nennen keine Zahl: nichts zu ändern.
- Nebenbei: Kopf von `admin.mjs` nannte noch strict als Standard-Format; berichtigt (loose seit rc.5).

**Geprüft:** 45 Dienst-Tests; 258 Unit-Tests; `probe` gegen den echten Dienst-Code mit Ersatz-Anbieter und Groq-Adresse (nur 127.0.0.1, kein
Netz): warm „30 questions per minute and 1,000 per day … not the tokens“, „Recommended daily limits: 20 / 40 / 500“, kalt „3 … 81 per day“,
„20 / 40 / 80“; `node dev/local.mjs` und `gradlew cloudCheck -PcloudUrl=http://127.0.0.1:8787 -PcloudLimits=true`: Grenze je Installation 20,
10 von 10, „Limit per installation: ok - 10 more answered, then refused (429)“, „Result: ok“.

**Nicht geprüft:** `probe` am echten Dienst mit den neuen Zeilen (Besitzer); keine neue Jar (die Mod kennt die Grenzen nicht, sie liest sie
aus dem Status).

**Offen:** `cloudBench` rechnet auf Free weiter ohne Zwischenspeicher (bricht über 34 Sätzen ab, „etwa 426.000 Token“); mit 95 % aus dem
Zwischenspeicher passte der ganze Lauf (147 Sätze, etwa 30.000–40.000 Token, 147 der 1.000 Anfragen). Nicht geändert, weil nicht im Nachtrag.
`dev/local.mjs` nimmt ohne `--schema` noch strict, der Dienst loose.
