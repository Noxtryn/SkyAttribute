# Assistent mit lokalem Sprachmodell (Phase 9)

## Für Spieler: Anleitung

Der Assistent rechts im Dashboard versteht ohne Zusatz feste Sätze („max hunter fortune“, „ich will slayer machen“).
Mit einem kleinen Sprachmodell auf dem eigenen PC versteht er freie Sätze, Umgangssprache, Tippfehler und mehrere Wünsche
auf einmal („ich hab 40 newts und will hunter fortune maxen“). Nichts verlässt den Rechner, es kostet nichts.

1. **Ollama installieren**: von ollama.com (Windows-Installer) oder im Terminal `winget install Ollama.Ollama`.
   Ollama läuft danach leise im Hintergrund (Symbol im Infobereich) und rechnet nur, wenn man etwas fragt.
2. **Modell laden** (einmal, etwa 3,4 GB): im Terminal `ollama pull qwen3.5:4b`.
3. Im Spiel: Dashboard (Taste K) › Zahnrad › **Assistant** › Mode **Local model** › **Test**. „Ready“ = fertig.

Standard ist der Modus **Auto**: Ist Ollama mit dem Modell bereit (Prüfung im Hintergrund beim Öffnen des Dashboards),
antwortet das Modell, sonst still die Regeln. Ohne Ollama oder ohne Modell antwortet der bisherige Assistent (Abzeichen „Local“). Nach jeder Antwort zeigt ein kleines
Abzeichen, wer geantwortet hat: **Model** (das Modell hat verstanden und formuliert) oder **Local** (die Regeln).

Einstellungen (Settings › Assistant):
- **Unload after**: Das Modell gibt den Grafikspeicher nach der Antwort wieder frei (Now / 30 s / 2 min / 10 min).
- **CPU only**: rechnet auf dem Prozessor, ohne Grafikspeicher. Auf dem Test-Laptop zu langsam (über 20 s, dann
  antworten die Regeln), und das Spiel ruckelt dabei (einzelne Frames bis 70 ms). Eher für starke Prozessoren.
- **Let the model think** / **Show thinking**: denkende Modelle denken länger nach; sonst steht nur „Thought for 3 s“.
- **Address** / **Model**: anderer Server oder anderes Modell. Adressen außerhalb dieses PCs erst nach einer Warnung.

Was das Modell sieht: den Satz, die Werkzeug-Liste, die offene Seite, die Namen der aktiven Ziele und eine Kurzfassung
des Profils (Profilname, Hunting-Level, Slayer-Level, Hunter Fortune). Sonst nichts.

## Wie es gebaut ist

- `assistant.llm.LlmClient` / `HttpLlmClient`: Ollama nativ (`/api/chat`: `format` = JSON-Schema, `think`, `keep_alive`,
  `options.num_gpu = 0` für „CPU only“) oder OpenAI-kompatibel (`/v1/chat/completions`: `response_format` = json_schema,
  Server-Sent Events). AUTO wählt Ollama, wenn `/api/version` antwortet. Grund für nativ: Ollamas OpenAI-Adresse kennt laut
  Doku weder `keep_alive` noch `num_gpu`. Streaming, Frist (Standard 20 s), Abbruch über „Stop“.
- `assistant.ModelAssistant`: Schritt 1 verstehen (JSON mit bis zu drei Werkzeug-Aufrufen oder einer Rückfrage, erzwungen
  über `ModelPlan.schema()`), Prüfung gegen `Tools.ALL` (`ModelPlan.parse`), Namen löst die Mod auf (`Nlu.findShard/Stat/Island`),
  Ausführung über `LocalAssistant.handle` (Tabellen, Chips, Knöpfe, Vorschau mit Apply). Schritt 2: ein bis drei Sätze,
  gestreamt. Rückfall auf die Regeln bei: kein Server, Modell fehlt, Frist, unlesbares JSON, unbekanntes Werkzeug, fehlende
  Angabe, unbekannter Name.
- **Was die Mod dem Plan ergänzt (29.11.2026):** Das Modell lässt bei „ich hab 40 newts und will hunter fortune maxen“ oft `set_stock` weg (in
  jedem `cloudCheck`). Nennt ein Satz ausdrücklich „ich hab N <Shard>“ (auch „ich habe“, „ich besitze“, „i have“, „i got“, „i own“; eine Aussage, ohne
  Fragezeichen, und „do i have …“ zählt nicht) und fehlt `set_stock` für diesen Shard im Plan, setzt die Mod den Aufruf selbst vorne dazu
  (`ModelAssistant.complete`, getestet in `ModelStockTest`). Nur bei einer Zahl direkt hinter dem Verb und einem eindeutig erkannten Shard; bei einer
  Rückfrage des Modells, einem unklaren Namen oder wenn `set_stock` (oder `set_level` über 10, das die Mod als Menge liest) schon da ist, bleibt der Plan.
  Die Anleitung und die Werkzeuge des Modells ändern sich dadurch nicht (`cloud/src/prompt.json` bleibt gleich), und die Änderung braucht weiter
  „Apply“. `modelBench` und `cloudBench` (über `understand`) und `cloudCheck` (`toolsFor`) zählen den ergänzten Plan, denn so bekommt ihn der
  Spieler; `cloudCheck` schreibt dazu „[the mod adds [set_stock], the service left it out]“. Die Trefferquoten in dieser Datei (98 % u. a.) sind
  vor dieser Ergänzung gemessen und nicht erneuert.
- Leistung: Netzwerk nur nach dem Abschicken einer Eingabe (und beim Öffnen von Settings › Assistant / Knopf Test). Keine
  Hinweise über das Modell. Eigener Thread. Live-Text höchstens etwa 8-mal pro Sekunde neu gesetzt.
- Tests ohne Modell: `ModelAssistantTest` (Ersatz-Client mit aufgezeichneten Antworten), `HttpLlmClientTest` (Test-Server spielt
  aufgenommene Ollama-Antworten ab). Modell-Vergleich: `gradlew modelBench -Pmodels=a,b,c` → `build/model-bench/`.
  Zusätze: `<modell>+samples` (nur die zehn ganzen Beispiel-Antworten), `<modell>+conv` (die 42 Gesprächssätze durch die ganze
  Kette, Rate und Smalltalk vom Modell), `rules+conv` (dieselben nur mit den Regeln, ohne Netz, ganze Antworten).
  `-PbenchPrompt=<datei>`: die Anleitung für Schritt 1 (fertiger Text samt Werkzeug-Liste) aus einer Datei statt aus dem
  Quelltext, um Kürzungen zu messen, ohne den Quelltext zu ändern. `summary.md` nennt die Größe der benutzten Anleitung.
- Schritt 2 bekommt die Daten ohne Shard-IDs, die Regel „Apply nur bei wartender Änderung“ und die Sprache aus den Wörtern
  des Satzes (`ModelAssistant.language`); verschriebene Namen im Text korrigiert die Mod aus den Daten (`fixNames`).

## Modell-Vergleich (Phase 9)

147 Sätze: 52 aus Phase 7, 55 aus Phase 8, 40 neue freie (Deutsch/Englisch, Tippfehler, Umgangssprache, mehrere Wünsche).
Gezählt wird Schritt 1: richtige Absicht mit den richtigen Namen und Zahlen. Laptop mit RTX 5060 (8 GB), Ollama 0.40.19,
alle Modelle Q4_K_M, kein Denken.

| Modell | Treffer allein | Phase 7 | Phase 8 | 40 frei | mit Rückfall | Schritt 1 Median / p90 | Kaltstart | ganze Antwort | Speicher (GPU) |
|---|---|---|---|---|---|---|---|---|---|
| Regeln (lokal) | 88 % | 100 % | 100 % | 58 % | – | < 1 ms | – | – | – |
| **qwen3.5:4b** | **98 %** | 96 % | 100 % | 98 % | **99 %** | 0,5 / 0,7 s | 5,3 s | 1,4 s | 3,1 GB (3,1 GB) |
| nemotron-3-nano:4b | 60 % | 54 % | 67 % | 58 % | 69 % | 0,7 / 1,0 s | über 60 s | 1,0 s | 2,8 GB (2,8 GB) |
| granite4.2:3b | 7 % | 10 % | 4 % | 10 % | 12 % | 0,4 / 0,6 s | 5,6 s | 0,5 s | 2,5 GB (2,5 GB) |

- Standard: **qwen3.5:4b**. Die anderen beiden sind gelöscht.
- Vorsicht bei den Zahlen: Die Regeln im Prompt wurden nach einem ersten Lauf an den Fehlern von qwen3.5:4b geschärft, auf
  denselben Sätzen. Die anderen Modelle bekamen dieselben Regeln, aber keine eigene Anpassung.
- granite4.2:3b nahm meist falsche Argument-Namen („value“, „what“ statt „key“, „level“); nemotron-3-nano:4b lief beim
  ersten Satz in die Frist und verwechselte oft Werkzeuge.
- „Ganze Antwort“ = Schritt 1 + 2, warm. Nach dem Schliff am Antwort-Schritt (Daten ohne IDs, Apply-Regel) 1,2–2,7 s.

## Anleitung kürzen (Nachtrag Cloud, 29.11.2026)

Die Anleitung für Schritt 1 geht mit jeder Frage an das Modell; bei Groq rechnet sie gegen die Token je Minute (docs/CLOUD-SETUP.md,
„Groq-Grenzen“). Ziel war eine deutlich kleinere Anfrage bei gleicher Trefferquote. Gemessen mit `gradlew modelBench` (qwen3.5:4b,
dieselben 147 Sätze wie oben, Anleitung aus einer Datei mit `-PbenchPrompt`), jede Fassung einzeln:

| Fassung | Anleitung (Zeichen) | Treffer allein | Phase 7 | Phase 8 | 40 frei | mit Rückfall |
|---|---|---|---|---|---|---|
| **vorher** | 9.310 | **98 % (144/147)** | 96 % | 100 % | 98 % | 98 % |
| erster Schnitt (Auswahlregeln gestrichen, kurze Beschreibungen, 17 Beispiele) | 4.837 | 90 % (132) | 87 % | 95 % | 88 % | 89 % |
| zweiter Schnitt (alle Beschreibungen gestrichen, Regeln zusammengelegt, 9 Beispiele) | 4.478 | 86 % (126) | 92 % | 76 % | 90 % | 90 % |
| nur die Werkzeug-Zeilen gekürzt (keine [Angaben] je Parameter) | 8.123 | 95 % (140) | 94 % | 98 % | 93 % | 95 % |
| dazu 13 statt 22 Beispiele | 6.866 | 96 % (141) | 94 % | 100 % | 93 % | 96 % |
| **dazu Stat-Beispiele in den Zeilen (gewählt)** | **6.969** | **98 % (144/147)** | 96 % | 100 % | 98 % | 98 % |
| nur 8 statt 13 Beispiele | 6.330 | 94 % (138) | 90 % | 96 % | 95 % | 96 % |
| 8 Beispiele und knappere Regeln | 5.925 | 95 % (140) | 94 % | 98 % | 93 % | 96 % |
| 13 Beispiele und knappere Regeln | 6.564 | 96 % (141) | 96 % | 96 % | 95 % | 97 % |
| gewählt, bei 12 Werkzeugen ohne Beschreibung | 6.539 | 97 % (143) | 94 % | 100 % | 98 % | 98 % |
| dasselbe, die drei profile_*-Zeilen mit Beschreibung | 6.637 | 97 % (142) | 96 % | 96 % | 98 % | 98 % |

- **Gewählt:** 6.969 Zeichen (−25 %), 144 von 147 wie vorher. Die Gesprächssätze (`qwen3.5:4b+conv`, 42 Sätze): 40 richtig,
  vorher 41. Der zusätzliche Fehler: „ich will max hunter fortune please“ wird zu `pause_goal` (derselbe Fehler hatte vorher schon
  „ok max hunter fortune“).
- Was die Quote trägt: die Auswahlregeln je Werkzeug, die Stat-Beispiele („e.g. Hunter Fortune, Magic Find“; ohne sie wurde „max magic
  find“ ein Attribut-Ziel und „was gibt strength“ eine Shard-Suche), die Beispiele mit der vollen Antwort und etwa 13 Beispiele.
- Was nicht mehr geht: unter etwa 6.500 Zeichen fällt die Quote um 1–4 Sätze, bei 4.500 Zeichen um 8–12.
  Einzelne Sätze kippen schon bei kleinen Änderungen (±1–2 Sätze); weniger als 2 Sätze Unterschied sind kein Beweis.
- Die Zahlen gelten für das kleine lokale Modell. Das Cloud-Modell (`gpt-oss-20b`) ist stärker und könnte mit weniger auskommen;
  das lässt sich nur am echten Dienst messen (cloudCheck zeigt nur zehn Sätze).
- **Cloud-Modell neben qwen** (`gradlew cloudBench`, dieselben 147 Sätze, dieselbe Anleitung, am echten Dienst; Abschnitt „Messen am echten
  Dienst“ in docs/CLOUD-SETUP.md). Der Bericht liegt in `build/cloud-bench/summary.md`; die Zeile kommt hierher, sobald der Besitzer
  gemessen hat:

  | Modell | Treffer allein | Phase 7 | Phase 8 | 40 frei | mit Rückfall | Schritt 1 Median / p90 | Token ein (Cache) / aus | Kosten |
  |---|---|---|---|---|---|---|---|---|
  | qwen3.5:4b (lokal, 6.969 Zeichen) | 98 % (144/147) | 96 % | 100 % | 98 % | 98 % | 1,1 s / 1,6 s | – | 0 |
  | openai/gpt-oss-20b (Cloud, Groq) | noch nicht gemessen | | | | | | | |

  Es bleibt **eine** Anleitung für lokal und Cloud (zwei Fassungen hießen doppelte Pflege für Bruchteile eines Cents je Frage). Trifft
  das Cloud-Modell deutlich schlechter als das lokale (unter 95 %), wird die gemeinsame Anleitung verbessert und an beiden Modellen
  gemessen, nicht eine zweite geschrieben.
- Zur Anfrage an Groq (Token, Fragen pro Minute) siehe docs/CLOUD-SETUP.md. Eine Vorauswahl der Werkzeuge je Frage ist nicht gebaut:
  freie Sätze mit mehreren Wünschen lassen sich nicht sicher eingrenzen, und eine wechselnde Liste bricht den Zwischenspeicher bei Groq
  (nur ein fester Anfang zählt dort nicht gegen die Grenze und kostet die Hälfte).

## Änderungen Phase 11

- Modus **Auto** (Standard, Einstellungen von "Local model" werden einmal auf Auto umgestellt): Modell nur, wenn die
  Hintergrund-Prüfung "bereit" ergab; sonst die Regeln ohne Hinweis an jeder Antwort. "Local model" bleibt mit Hinweisen.
- Der Satz über der Tabelle kommt standardmäßig aus der Vorlage des Werkzeugs (schneller, erfindet nichts). Schalter
  "Model writes the answer text" unter Advanced (aus).
- **CPU only** unter Advanced, Frist 60 s, mit dem Hinweis, dass es auf Laptops ruckelt.

## Sprache, Grüße, Smalltalk (Nachtrag Phase 11)

- **Sprache:** Der Assistent antwortet auf Deutsch oder Englisch, wie du schreibst (`assistant.Lang`). Im Zweifel Deutsch
  („hi“, „ok“, ein Shard-Name). Die Sprache bleibt im Gespräch; zu Englisch wechselt er erst bei klarem Englisch.
  Einstellung „Assistant language“: Auto, Deutsch, English. Knöpfe und Vorschläge behalten die Sprache.
- Alles, was der Assistent sagt, steht zweisprachig an einer Stelle (`assistant.Texts`): feste Sätze, Vorlagen über den
  Tabellen, Spalten, Rückfragen, „Meinst du“, Vorschau mit Apply, Fehler, Knöpfe, Vorschläge. Shard-, Stat- und
  Insel-Namen bleiben englisch, die Oberfläche des Dashboards auch.
- **Gruß, Dank, „ok“, „wer bist du“/„hilfe“** beantworten die Regeln sofort, mit und ohne Modell (kurzer Gruß, ein Satz,
  drei Vorschläge). **Smalltalk** („erzähl mir nen witz“, „how are you“): mit Modell höchstens zwei Sätze vom Modell
  (Feld `say`), dann zurück zum Thema mit Vorschlägen; ohne Modell ein freundlicher Satz und Vorschläge.
- Der Satz „I am a simple local helper, not a language model“ ist weg. Nur im Modus „Local rules“ steht bei Unverstandenem
  „Lokale Regeln: Ich verstehe feste Sätze, kein Sprachmodell.“ Hat ein Modell nicht geantwortet, steht der Grund klein
  darunter („Modell nicht bereit, einfache Antwort“, „Tageslimit erreicht …“, „Senden noch nicht erlaubt …“).

## Wege zum Modell (Nachtrag Phase 11)

Der Assistent bekommt weiter nur „Text hinein, JSON heraus“. Drei Wege (`gui.ModelRuntime`):

1. **Local**: Ollama auf diesem PC (wie bisher).
2. **Own key**: OpenAI-kompatibler Anbieter mit eigenem Schlüssel. Voreinstellungen: Groq `openai/gpt-oss-20b`, Mistral
   `ministral-8b-latest`, Gemini `gemini-2.5-flash-lite` (Quellen in docs/CLOUD.md). Der Schlüssel liegt nur in
   `config/skyattribute/api-key.txt`, im Feld verdeckt, nie in Logs, Berichten, Lern-Dateien oder im Plan-Code.
3. **SkyAttribute Cloud**: Vermittler des Autors (Ordner `cloud/`, docs/CLOUD.md). Versteckt, bis eine Adresse eingetragen
   ist (Settings › Assistant › Advanced). Grenzen je Installation (zufällige Kennung) und pro Tag.

Außerhalb dieses PCs erst nach einer Einwilligung („Allow sending“): Was gesendet wird (der Satz und ein kurzer Kontext:
offene Seite, Namen der Ziele, Skill- und Slayer-Level), wohin, und dass alles auch ohne geht. Nie Spielername, UUID,
Server, Inventar oder Lern-Dateien. Modus **Auto**: Local, wenn bereit; sonst Own key oder Cloud, wenn eingerichtet und
eingewilligt; sonst die Regeln. Das Abzeichen an der Antwort zeigt den Weg: „Model (local)“, „Model (cloud)“, „Local rules“.

## Phase 16: SkyAttribute AI als Chat (1.0.0-rc.4, 29.11.2026)

- **Kopf:** Symbol der Mod, „SkyAttribute AI“, darunter Punkt und Weg · Modell: grün „Online · GPT-OSS 20B“ (Cloud oder eigener Schlüssel),
  blau „Lokal · Qwen 3.5 4B“ (Ollama), grau „Offline · einfache Antworten“ (Regeln). Rechts klein die Fragen für heute, wenn die Cloud sie
  meldet („9 Fragen heute“; passt das nicht neben den Modellnamen: „9 heute“, der ganze Satz im Tooltip). Der Name der Cloud kommt aus
  `GET /v1/status` (Feld `model`, neu im Dienst), der Anzeigename aus `ModelNames.display` (bekannte Familien; unbekannte Kennungen bleiben, wie
  sie sind). Oben rechts „Neuer Chat“; das Einklappen macht der Schalter oben rechts im Dashboard.
- **Verlauf:** Frage als Blase rechts (Akzent-Ton), Antwort links mit kleinem KI-Symbol. Während gerechnet wird drei pulsierende Punkte; beim
  Modell wird Senden zu Stopp. Danach läuft die Antwort Wort für Wort ein: Full etwa 60 Wörter/s (höchstens 1,1 s) mit weichem Einblenden,
  Minimal etwa 120 Wörter/s (höchstens 0,45 s), Off sofort. Klick auf die Antwort oder Enter im leeren Feld zeigt alles. Die Blase hat von
  Anfang an ihre volle Größe. Tabellen als ruhige Karte, Zellen brechen um; ab vier Spalten wird jede Zeile ein Listeneintrag („Titel“, darunter
  „Kopf: Wert · …“). Shard-Chips und Knöpfe als Pillen. Die neueste Antwort bleibt im Blick: passt sie mit ihrer Frage, ganz unten, sonst
  steht die Frage oben.
- **Kennzeichen:** kein Abzeichen je Antwort mehr. Unter einer Antwort der Regeln klein „einfache Antwort“ (nicht, wenn der Satz den Grund
  schon nennt); bei einem denkenden Modell „3 s nachgedacht“.
- **Leer:** Symbol, „Hi, ich bin SkyAttribute AI. Frag mich nach Shards, Zielen oder Fusionen.“ und drei Vorschläge (Home: „Hunter Fortune
  maxen“, „Magic Find maxen“, „Was kommt als Nächstes?“; Shard-Seite und Planner passend). Mit Verlauf eine Zeile Vorschläge nur auf der
  Shard-Seite und im Planner.
- **Tipps:** die Hinweise von sich aus als eine Zeile „3 Tipps“, die aufklappt (Klick fragt nach, ✕ blendet aus). Nichts liegt über dem Verlauf.
- **Einwilligung:** beim ersten Satz ohne lokales Modell die erste Nachricht der KI: was hinausgeht (nur der Satz mit kurzem Kontext, nie Name
  oder UUID), Pillen „Online einschalten“ und „Nur lokal“, Verweis „Datenschutz“ (Dialog mit PRIVACY.md). Die Frage wartet, vorher geht nichts
  hinaus; danach eine kleine Zeile in der Mitte („Online-Modell erlaubt.“). Auch bei 640 × 380 ganz sichtbar (Selbsttest).
- **Eingabe:** rundes Feld mit rundem Senden-Knopf; Platzhalter „Frag die KI…“ / „Ask the AI…“ in der Sprache des Gesprächs; Enter sendet,
  Pfeil hoch holt die letzte Frage. Der Rest des Dashboards bleibt englisch.
- **Antworttext:** kommt weiter von der Mod. Ein zweiter Modell-Aufruf würde Groq Free halbieren (1.000 → 500 Fragen am Tag, kalt 80 → 40); die Cloud schreibt
  keinen Text (`CloudClient.canWriteText()` ist false), lokal bleibt „Model writes the text“ aus. Dafür wechseln die Sätze der Mod ab: 31 Fälle
  mit zwei bis drei Formulierungen je Sprache, reihum (`Texts.alt`, eingeschaltet von der Oberfläche mit `Texts.vary(true)`); die erste ist die
  alte, Tests und Benches sehen nur sie (`TextsVariantTest`).
- **Unverändert:** Anleitung, Werkzeuge und Schema des Modells (`cloud/src/prompt.json` gleich), also gilt `cloudCheck` 10 von 10 weiter. Neu in
  den Regeln sind nur die Wörter „maxen“ und „maximieren“ (für die deutschen Vorschläge).
- **Leistung:** Aufbau, Umbruch und Maße nur bei Änderungen (Verlauf, Sprache, Breite); die Bausteine eines Eintrags bleiben erhalten. Pro
  Frame nur Zeichnen, die Punkte und der Stand des Einlaufens (eine Teilzeile, nur wenn sich die Wortzahl ändert). Gemessen im Selbsttest
  (Spalte „ai“ im Bericht, Lauf 20261129-110157): im Mittel 0,12 ms je Frame über die Chat-Stationen, höchstens 0,19 ms
  im Mittel einer Station; einzelne Frames bis etwa 9 ms nur im Frame, in dem eine Antwort ankommt (Neuaufbau und Umbruch).
