# Entscheidungen ohne den Nutzer (änderbar)

Wo eine Entscheidung offen war, ist die vorsichtigere Möglichkeit gewählt. Jede Zeile: was, warum, wo zu ändern.

## Lange Runde (Nachtrag 11, Phase 13, Phase 12, Endphase), 29.11.2026

1. **Kein Git-Sicherungspunkt.** Das Projekt ist kein Git-Repository; ein `git init` wäre eine Änderung am Projekt, die der
   Nutzer nicht verlangt hat. Sicherung: die Jars je Version in `build/libs/` und die Berichte. Ändern: `git init` und ein erster
   Commit, wenn gewünscht.
2. **Cloud: vor der Einwilligung keine Verbindung**, auch keine Zustandsabfrage (die verrät schon die Internet-Adresse). Der Zustand
   kommt nach "Erlauben" und dann einmal je Sitzung. Ändern: `CloudRuntime.refresh()` (Bedingung `allowed()`).
3. **Auto-Reihenfolge: lokal → eigener Schlüssel → Cloud → Regeln.** Wer selbst einen Schlüssel einträgt, will ihn nutzen; das
   schont das Budget des Betreibers. Ändern: `ModelRuntime.route()`.
4. **Cloud-Frist 8 s**, danach 2 Minuten keine Cloud-Fragen ("Offline"). Ändern: `ModelRuntime.CLOUD_TIMEOUT_SECONDS`,
   `CloudRuntime.OFFLINE_MILLIS`.
5. **Grenze je Internet-Adresse 80/Tag** (doppelt so hoch wie je Installation: Familien und Schulen teilen sich eine Adresse).
   Ändern ohne Ausrollen: `node tools/admin.mjs limits 40 80 400`. **Seit 29.11.2026 gelten 10 / 20 / 70 (Nr. 64), danach 20 / 40 / 500 (Nr. 97).**
6. **Anbieter-429 ist "busy" (503), kein Tageslimit des Spielers.** Sonst stünde bei jedem Spieler "Tageslimit erreicht", wenn nur
   das Konto des Betreibers kurz gebremst ist.
7. **Modell bekommt nach "ok/hallo/danke" nur den Rest des Satzes** ("ok max hunter fortune" wurde sonst als Pause gelesen).
8. **Echtes Fusion-Layout nicht eingebaut.** Im learn-Ordner liegen nur zwei von vier Zuständen ("Fusion Box", "Shard Fusion");
   zweite Zutat gewählt, Ergebnisse und Bestätigen fehlen. "Lieber keine Markierung als eine falsche": dort bleibt es bei Text.
9. **Taste "Guide" ist J** (in Minecraft frei). Ändern in den Steuerungs-Einstellungen.
10. **Wer die Mod schon hatte, behält den Expert mode** (Einstellungs-Datei vor Version 5) und sieht den ersten Start nicht;
    nur neue Nutzer starten im Einfach-Modus. Ändern: `Settings.migrate`.
11. **Fachbegriffe** (Syphon, Fuse) erklärt Home im Einfach-Modus immer mit einem Satz unter der Handlung, nicht nur beim
    allerersten Mal (das wäre ein weiterer gespeicherter Zustand; die Zeile ist kurz).
12. **"Wofür ist das"-Zeile:** im Einfach-Modus statt des Untertitels der Seite, im Expert mode nur, wo die Seite keinen hat.
13. **Mod-Menu-Eintrag** (nach Freigabe des Planers gebaut): Mod Menu 20.0.3 nur zum Bauen (`compileOnly files("libs/...")`,
    SHA-1 geprüft), Klasse `compat.ModMenuEntry` öffnet das Dashboard und führt beim Schließen zur Mod-Liste zurück. Nur der
    Einstiegspunkt "modmenu" lädt sie; ohne Mod Menu läuft die Mod (Test `ModMenuEntryTest`, Selbsttest ohne Mod Menu).
14. **Selbsttest nur im Einzelspieler.** Er schickt Test-Befehle (/tp, /fill, /summon); auf einem Server darf das nie passieren.
15. **Nachgestellter Mob im Selbsttest ist ein Schwein mit Namensschild.** Die Testwelt ist friedlich; feindliche Mobs würden
    verschwinden. Für die Erkennung zählt nur das Schild über einem lebenden Wesen.
16. **Daten nicht neu gebaut.** SkyShards ist unverändert; der eine neue Commit im NEU-REPO enthält keine Shard-Dateien.
17. **Dauerlauf weggelassen** auf Wunsch des Nutzers ("lasse test weg"). Zwei Anläufe mit 10 Minuten scheiterten an Test-Werkzeug
    (Start-Eigenschaft fehlte; feste 10-Minuten-Grenze des Autotests), beides ist behoben. Nachholen:
    `gradlew runSoak -PsoakMinutes=30` (Bericht `run/config/skyattribute/selftest/soak-<Zeit>.txt`).
18. **Wegsuche in Schritten zu 16 Knoten**, damit das Zeit-Budget je Tick hält (60 Knoten brauchten kalt bis 7,9 ms).

## Nachtrag Cloud-Diagnose, 29.11.2026

19. **Format `strict` als Standard**, nach der Groq-Doku für gpt-oss-20b: die Antwort hält das Schema sicher. Optionale Felder
    sind dafür nullbar, optionale Auswahllisten `anyOf` (Liste oder null; zu enum mit null sagt die Doku nichts). Ändern ohne
    Ausrollen: `node tools/admin.mjs schema loose|json`; Standard in `wrangler.toml` (`SCHEMA_MODE`).
20. **`maxItems` ist aus dem Schema genommen; der Dienst kürzt auf drei Aufrufe**, statt die ganze Antwort zu verwerfen. Ob Groq
    `maxItems` kennt, steht nirgends.
21. **`MAX_TOKENS` 800 statt 600**, weil strict jedes Feld schreibt (leere als null). Ändern: `node tools/admin.mjs max-tokens <n>`.
22. **Fehler 498 und 5xx beim Anbieter sind wie 429 vorübergehend (503 an die Mod)**, mit eigenem Code (`busy` bzw. `rate`). Für
    die Spieler ändert sich nichts (die Regeln antworten); der Betreiber sieht, ob sein Konto gebremst ist oder Groq gestört.
23. **Die Probe vergleicht mit und ohne User-Agent** (eine kurze Frage mehr, weit unter 0,001 $). So ist die Ursache belegt statt
    vermutet. Sie zählt nicht zu den Tagesfragen; auslösen kann sie nur der Admin.
24. **Grenz-Test in cloudCheck nur mit `-PcloudLimits=true`.** Zwei Läufe hatten die Grenze je Adresse (80) für den ganzen Tag
    verbraucht.
25. **cloudCheck wartet bei `rate` einmal 25 s** und fragt neu, damit die Trefferquote das Modell misst und nicht die
    Minuten-Grenze des Kontos; die Wartezeiten stehen im Bericht.
26. **`reset` heißt jetzt `settings reset`; `counters clear` ist neu.** `reset` allein tut nichts und erklärt beides. Der Dienst
    nimmt die alte Form `{"reset": true}` weiter an.
27. **Auch die Mod nennt sich beim eigenen Schlüssel** (`SkyAttribute-Mod/1.0`): derselbe Schutz vor der Groq-API kann Javas
    Standard-Namen abweisen. Zum Dienst (workers.dev) bleibt Javas Standard, weil er dort angenommen wird (cloudCheck kam durch).
28. **Schlüssel ohne Leerzeichen und Zeilenumbruch**: der Dienst schneidet sie vor dem Senden ab (beim Einfügen in
    `wrangler secret put` möglich).

## Antworten des Planers zur Cloud-Diagnose, 29.11.2026

29. **Zurückgeben statt erst danach zählen.** Gezählt wird weiter vor dem Aufruf. Sonst überholen viele gleichzeitige Fragen die
    Grenze; ein Test schickt sechs Fragen gleichzeitig bei Grenze 3. Ohne Antwort des Anbieters gibt der Dienst die Frage zurück.
    - Mehr Codes als genannt: auch `rate`, `busy` und `unreachable`. Auch da kann der Spieler nichts dafür, und es kostet nichts.
    - Weiter gezählt werden `plan`, `answer` und `timeout`, denn da hat das Modell wahrscheinlich gerechnet. Sonst wäre der
      Tagesdeckel bei einem langsamen Anbieter keine Kostengrenze mehr.
    - Ändern: `NOT_CHARGED` in `cloud/src/provider.js`.
30. **Keine Pause des Dienstes nach Ablehnungen.** Eine kurze Sperre nach einem 403 hätte den Anbieter geschont. Ein einzelner Satz,
    den ein Schutz sperrt, hätte dann aber alle anderen Spieler ausgesperrt.
31. **Tagesdeckel 400** in `wrangler.toml`, als Standard in `store.js` und im lokalen Lauf. Gespeicherte Werte gehen vor; ein
    Konto mit alten Werten setzt ihn mit `limits 40 80 400`.
32. **Mistral mit festem Modell `ministral-8b-2512`** statt `ministral-8b-latest`, damit sich das Modell nicht still ändert.
    - Eigenes Geheimnis `MISTRAL_KEY`: der Groq-Schlüssel bleibt beim Hin- und Herwechseln liegen.
    - `max_tokens` statt `max_completion_tokens`, kein `reasoning_effort`.
    - Format zuerst strict; die Probe testet loose und json mit.
33. **Die Anbieter-Einstellungen stehen an einer Stelle** (`PRESETS` in `cloud/src/provider.js`); das Admin-Werkzeug liest sie
    von dort. Der Dienst nimmt einen Schlüssel nur aus `PROVIDER_KEY` oder `MISTRAL_KEY`, nie aus `ADMIN_KEY`.

## Antworten des Planers zur Anfragegröße bei Groq, 29.11.2026

34. **Die Anleitung wird nach Messung gekürzt, nicht nach Gefühl.** Der erste Schnitt (4.837 Zeichen, Auswahlregeln gestrichen) fiel
    auf 90 %, der zweite (4.478) auf 86 % (qwen3.5:4b, 147 Sätze, vorher 98 %). Gewählt ist die kleinste von elf gemessenen Fassungen,
    die 144 von 147 hält: 6.969 Zeichen (−25 %). Alles darunter kostet 1–12 Sätze (Tabelle in docs/ASSISTANT.md).
    - Das Ziel „unter 1.500 Token je Frage“ ist so **nicht erreicht**: etwa 2.640 am Eingang bei strict, etwa 2.100 bei json
      (vorher 3.335, von Groq gemeldet). Darunter verliert die Anleitung Treffer, und mit dem Zwischenspeicher zählt der feste Anfang
      ohnehin nicht gegen die Minuten-Grenze.
    - Die Zahlen gelten für das kleine lokale Modell; das Cloud-Modell könnte mit weniger auskommen. Messbar nur am echten Dienst.
35. **Keine Vorauswahl der Werkzeuge je Frage.** Sie ließe sich nicht sicher machen (freie Sätze, bis zu drei Wünsche, Deutsch und
    Englisch), und eine wechselnde Liste bricht den Zwischenspeicher: bei Groq zählt nur ein gleicher Anfang nicht gegen die Grenze
    und kostet die Hälfte. Eine feste, längere Liste ist so billiger als eine kürzere, die wechselt.
36. **Warten bei „rate“: höchstens 4 Sekunden, einmal, nur bei 429.** Nicht bei 413 (die Anfrage ist allein zu groß), bei einer
    Tagesgrenze, bei längerer Zeitangabe und wenn von den 7 Sekunden Frist (die Mod gibt nach 8 auf) weniger als 1,5 s für die neue
    Frage bleiben. Ohne Zeitangabe 1,5 s; auf die Angabe kommen 250 ms, weil Groq rundet und sich die Grenze laufend auffüllt.
    Kein Zufallszuschlag. Ändern: `RATE_WAIT_*` und `RETRY_MIN_MS` in `cloud/src/provider.js`.
37. **(Aufgehoben durch 41: wieder 800.) Antwort-Höchstlänge 600 statt 800.** Mit strict schreibt das Modell jedes Feld: ein Aufruf etwa 100–130 Token, drei etwa
    250–330, dazu wenige Denk-Token. Ob Groq die Höchstlänge beim Eingang mitrechnet, steht in keiner Doku (die Seiten nennen es
    nicht); die Probe zeigt es jetzt. Ändern ohne Ausrollen: `node tools/admin.mjs max-tokens …`. Gespeicherte Werte gehen vor
    (`settings reset`).
38. **Die Probe prüft den Zwischenspeicher selbst:** zweite gleiche Frage (Zeile „Cache“), Minuten-Budget aus den Kopfzeilen
    `x-ratelimit-*`, bei einer Ablehnung die Zahlen (Limit, Used, Requested). Das kostet eine Frage mehr (etwa 0,0003 $). Sie wartet bei
    „rate“ selbst (höchstens 20 s je Schritt, 45 s zusammen). `probe all` fragt zusätzlich loose und json.
39. **Kein Flex-Schalter, kein Wechsel des Formats.** Flex (`service_tier: "flex"`, zehnfache Grenzen, nur Developer) ist in
    docs/CLOUD-SETUP.md beschrieben, aber nicht eingebaut. Das Format bleibt strict; der Planer sagte, auf die Probe zu warten.
40. **Eine Zeile aus der abgebrochenen Antwort entfernt.** In `SkyAttribute.java` stand seit 02:45 der Aufruf
    `dev.skyattribute.util.modulea.run();`. Die Klasse gab es nirgends im Projekt, und der Build brach daran ab. Ich habe die Zeile
    gestrichen und die Klasse nicht angelegt; was sie tun sollte, weiß ich nicht. Der Planer hat es bestätigt: kein Prompt verlangt so
    etwas, die Zeile bleibt draußen.

## Antworten des Planers: Developer-Stufe, Messung am echten Dienst, 29.11.2026

41. **Antwort-Höchstlänge wieder 800** (Standard in `wrangler.toml`, `store.js`, lokalem Lauf; hebt Entscheidung 37 auf). Das Modell
    denkt vor der Antwort, das Denken zählt zur Länge, und die Groq-Seite „Reasoning“ nennt 1.024 als Standard und warnt, das könne
    zu knapp sein (am 29.11. selbst gelesen). Der eine „400 plan“ kam schon bei 800. **Nach der Messung:** größte gemessene Länge ×
    1,5, mindestens 800. Setzen: `node tools/admin.mjs max-tokens <zahl>`; gespeicherte Werte gehen vor, zurück mit `settings reset`.
    Bei Developer kostet eine höhere Grenze nichts.
42. **Stufe: Developer; Free ist nur noch eine Warnung** (aufgehoben durch Nr. 63: die Stufe ist Free). Die erste Tabelle der rate-limits-Seite ist der Reiter **Free**
    (30 Anfragen/min, 1.000/Tag, 8.000 Token/min, 200.000/Tag), nicht Developer. Ich habe am 29.11. beide Reiter im Browser gelesen:
    Developer hat 1.000 Anfragen/min, 500.000/Tag, 250.000 Token/min und keine Token-Grenze am Tag. **Meine frühere Aussage („Developer
    hat 8.000, die Seiten widersprechen sich“) war falsch:** ein Unter-Agent hatte die Tabelle mit dem Satz „base limits for the
    Developer plan“ der Seite für Developer gehalten, ich habe das nicht nachgesehen. Berichtigt in CLOUD-SETUP.md, CLOUD.md,
    BERICHTE.md. Der Tagesdeckel 40 / 80 / 400 bleibt und ist jetzt eine reine Kostengrenze. Kein Flex.
43. **Die Probe liest die Stufe aus `x-ratelimit-limit-tokens`** (die Kopfzeile nennt immer die Token je Minute) und sagt sie im
    Klartext, nur bei Groq: unter 50.000 „Free plan size – upgrade to Developer under Settings › Billing“, sonst „Developer“.
44. **Messen über eine Messfrage des Dienstes und in Java.** `POST /v1/admin/ask` (nur mit Admin-Schlüssel) fragt wie ein Spieler
    (Anleitung, Schema, Prüfung des Plans, Warten bei „rate“), zählt nichts, speichert nichts und nimmt nur Satz, Kontext und
    Höchstlänge (höchstens 4.000; Frist 30 s, Warten bis 20 s). `gradlew cloudBench` stellt damit die 147 Sätze von `modelBench` einzeln
    und beurteilt die Antworten mit demselben Code wie das lokale Modell (`ModelBench.judge`, Namen auflösen). Das ist der einzige Weg,
    der „derselbe Weg wie ein Spieler“ ist und zugleich die Absicht prüft. Adresse und Schlüssel stehen in keinem Bericht.
45. **Bei „400 plan“ zeigen Probe und Messung, wie weit das Modell war** (Groqs Feld `failed_generation`): die Probe nur die Zahl der
    Zeichen (nie Modelltext), die Messung dazu Anfang und Ende (nur Testsätze der Mod, nur für den Admin).
46. **Kleine Zugabe, nicht verlangt:** Das gesperrte Ausgabenlimit (400 `blocked_api_access`) sagt die Probe im Klartext
    („Your monthly spend limit at Groq is reached …“), weil CLOUD-SETUP.md jetzt zum Ausgabenlimit rät. Der Code beim Dienst bleibt
    `format`.
47. **Eine Anleitung für lokal und Cloud.** Nur wenn gpt-oss-20b deutlich schlechter trifft als qwen3.5:4b (unter 95 %), wird die
    gemeinsame Anleitung verbessert und an beiden gemessen. Keine zweite Fassung.

## Phase 14: Jäger-Werkzeuge (ohne Rückfrage entschieden, 29.11.2026)

48. **Keine Vorhersage der Milestones.** Der Auftrag erlaubte „Dein Plan bringt Attribute Stacks auf XXVII“ nur, wenn die Zählung an echten
    Daten belegt ist. Prüfung an den echten Dateien der Nebula-Instanz: David's Cloak nannte um 21:17 Attribute Stacks mit 2.666 (Ziel 3k).
    Die Summe der in Attribute-Level gesteckten Shards (Level-Tabelle der Daten, Level aus dem Attribute Menu) ist beim Stand der
    letzten Level-Änderung (29.11. 03:32) 2.495 – also kleiner als 2.666 vom Vortag, obwohl Level nur steigen; die Summe der Level ist
    647. Das Spiel zählt „Attribute Stacks“ also anders (oder mit etwas dazu, das die Mod nicht liest). Es bleibt der Wert des Spiels,
    ohne eigene Zahl. Nur Spielwerte, kein Titel für Milestones.
49. **Fallen-Nummer geschätzt, bis das Spiel sie nennt.** Das Spiel nummeriert „Huntrap #N“; welche Nummer eine neue Falle bekommt, ist nicht
    gesehen. Die Mod nimmt die kleinste freie (`numberKnown=false`), Toolkit oder Tab geben die echte Nummer an die älteste geschätzte
    Falle (Stelle und Zeit bleiben), sonst legen sie neue an. Fehlt der Mod ein Eintrag, hat sie eine Falle mehr oder weniger im Buch,
    bis das Toolkit sie berichtigt (siehe 50).
50. **Das Toolkit ist verbindlich für „welche Nummern liegen“ und stuft nie zurück.** Was dort fehlt, ist eingesammelt. „Voll“ aus dem Tab
    bleibt, auch wenn die Lore einer platzierten Falle kein Wort dafür hat (das echte Toolkit nennt es nicht: gesehen nur „Huntrap #N“ ohne
    Zustandszeile); nur ein ausdrückliches „leer“ stuft zurück. Sonst würde jedes Öffnen des Toolkits eine volle Falle auf „platziert“ setzen.
51. **Tab-Block: zwei Schreibweisen unterschieden.** Eine Zeile je Falle ist vollständig (was auf der eigenen Insel fehlt, ist eingesammelt);
    „Full Traps: #1, #3“ nennt nur die vollen (ein Fehlen heißt nur „nicht mehr voll“). Beide sind Annahmen (die Gestalt des Widgets ist nicht
    gesehen); darum geht der Block jedes Mal als Form in den learn-Ordner und wird nie weiter ausgelegt als nötig.
52. **Insel einer Falle = oberste Region** („Torrhus Canyon“ → „Galatea“; `hunt.Islands`). Nur das Toolkit kennt die Insel nicht. Solche Fallen
    stehen auf der Seite Profile und in „Next steps“, aber in keinem HUD, bis der Tab sie einer Insel zuordnet. Das HUD zeigt die Zeile
    „nur auf der Insel mit Fallen“, wie verlangt.
53. **Stelle der Falle:** Block des Spielers, ersetzt durch das Objekt, das binnen vier Sekunden im Umkreis von sechs Blöcken neu auftaucht.
    Annahme: die Falle ist ein Objekt (Rüstungsständer/Display). Das Spiel hat das nicht bestätigt; die Datei `trap-object-…` im learn-Ordner
    sagt es nach dem ersten Platzieren. Fremde Fallen von Spielern, die dicht neben dir stehen, könnten die Stelle verfälschen (selten).
54. **Titel „TRAP FULL“:** Einstellung `trapTitle` = auto/on/off, Standard auto = an, außer SkyGlass ist geladen (`FabricLoader.isModLoaded`).
    Nur der Übergang auf „voll“ löst ihn aus; beim Laden eines Profils nie (Grundzustand). Unter „When“ auf der Seite HUD.
55. **Fangzeilen ergänzt, „You sent … to your Hunting Box“ nicht gezählt.** „Shards pro Stunde“ zählt, was der Chat-Leser schon als Fang
    meldet. Der las bei „CAPTURE! You caught a X and gained a Y Shard!“ den falschen Namen und bei „… Shard x2!“ nur 1: die Zeilen des
    SkyHanni-REPO (MIT, wie in SkyGlass) sind jetzt Regeln, mit Test, als „nicht selbst gesehen“ markiert. Die zwei echt gesehenen Zeilen
    „You sent … to your Hunting Box“ zählen nicht: kämen sie zu einer Fangzeile dazu, würde doppelt gezählt (Bestand und Rate). Hypixel-
    Punkt in TESTEN.md.
56. **Der Modell-Prompt und die Werkzeugliste bleiben unverändert.** Neue Absichten (TRAPS, MILESTONES, HUNT_RATE) erkennen die Regeln und
    antworten vor dem Modell (`ModelAssistant.respondIn`); sonst wären die 98 % (qwen3.5:4b) und die Cloud-Anleitung ungültig. Sie
    brauchen kein Verstehen, nur gelesene Werte. „keine Fallen“ und „ich will Fallen machen“ bleiben Playstyle und Tätigkeit.
57. **Sitzung nur im Speicher.** „Diese Sitzung“ heißt seit dem Spielstart oder „Reset“; nichts wird gespeichert (wie `RateMeter` zählt die
    Uhr von Fang zu Fang, Pause über 15 min und Inselwechsel zählen nicht, der erste Fang startet nur die Uhr; Rate ab 3 Fängen und 2 min).
58. **Führung: eine volle Falle auf der Insel geht vor den Shards,** solange kein Shard festgehalten ist („Show the way“ gewinnt); Schalter
    „Lead to full traps“ unter Settings › General › Guide. Ohne bekannte Stelle sagt die Führung das ehrlich („Trap #2 is full, position
    not known“).
59. **Demo `traps` und `cloak` setzen im Einzelspieler das Profil „Demo“, die Insel „Galatea“ und das HUD,** damit die echten Leser
    arbeiten können (wie der Selbsttest). Der Tab-Block der Demo steht im angenommenen Wortlaut; das Toolkit und David's Cloak im
    echten Format aus dem learn-Ordner.
60. **HUD:** die Fallenzeile steht auch im Einfach-Modus (eine Zeile, nur auf der Insel mit Fallen); die Sitzungszeile nur im Expert mode mit
    ausführlicher Dichte, wie verlangt. Die Fallenzeile ist die eine Zeile; der nächste Schritt (volle Falle) steht in der obersten Zeile
    des Einfach-Modus und in „Next steps“ auf Home, nicht als zweite Zeile im Fuß.
61. **Lern-Dateien der neuen Leser nur von einem echten Server** (`HuntApplier.learning()`: verbunden und nicht Einzelspieler). Die
    Demo und der Selbsttest füttern die Leser mit einem Tab-Block im angenommenen Wortlaut; als Datei im learn-Ordner würde das später
    als Hypixel-Wortlaut gelesen. Der erste Selbsttest-Lauf hatte genau das getan (drei Dateien, vom Sandbox-Vergleich als „neu“
    gemeldet); ich habe sie gelöscht und die Schreibstellen gesperrt. Gilt für Chat, Toolkit, Cloak, Tab-Block und `trap-object-…`.
62. **Version 1.0.0-rc.2.**

## Entscheidungen des Besitzers vor der Veröffentlichung (über den Planer bestätigt, 29.11.2026)

Diese neun stammen nicht von mir, sondern vom Besitzer („Nachtrag zu Phase 15“). Sie beantworten die Fragen in
docs/VOR-DER-VEROEFFENTLICHUNG.md (dort steht zu jedem Punkt die Entscheidung). **Es wird nichts veröffentlicht, bis der Besitzer es
ausdrücklich sagt.** Hier steht, was sie für Code und Doku bedeuten. Umgesetzt (29.11.2026, auf Auftrag des Nutzers): Nr. 63 und 64 in Doku,
Standardwerten und Werkzeugen (siehe Nr. 72); Nr. 67 und 68 galten schon; Nr. 65, 66 und 69 bis 71 sind Vorgaben für die nächsten Schritte.

63. **Das Online-Modell wird mitgeliefert: über die SkyAttribute Cloud auf Groq Free (gratis).** Über der Tagesgrenze antworten die Regeln (so
    arbeitet die Mod seit Phase 13: „Tageslimit erreicht, einfache Antwort“). **Das hebt Entscheidung 42 auf** („Stufe: Developer; Free ist nur
    noch eine Warnung“): Die Stufe ist Free, also 30 Anfragen/min, 8.000 Token/min und 200.000 Token am Tag (docs/CLOUD-SETUP.md, „Groq-Grenzen“).
    Für alle Spieler zusammen sind das etwa 2–3 Fragen je Minute und etwa 70 am Tag; jede weitere beantworten die Regeln. **Umgesetzt (29.11.2026, Auftrag des Nutzers „Ja, umstellen“):**
    - docs/CLOUD-SETUP.md (Schritt 2 ohne Upgrade und ohne Ausgabenlimit, „Welche Stufe? Free“, „Tagesgrenzen (10 / 20 / 70) und Tagesdeckel
      anheben“, Kosten, Messen auf Free) und docs/CLOUD.md auf Free umgestellt; Developer steht nur noch als Weg zu mehr Fragen da;
    - die Probe sagt auf Free „Account: Groq Free (…), the plan this service is meant for …“ und rät nicht mehr zum Upgrade (Entscheidung 43
      gilt sonst weiter: die Stufe kommt aus `x-ratelimit-limit-tokens`);
    - `gradlew cloudBench` bricht auf Free-Größe nur noch ab, wenn der Lauf mehr als die Hälfte der 200.000 Token am Tag nähme (mehr als 34
      Fragen); die Meldung nennt `-PbenchLimit=34`. Eine Stichprobe bis dahin geht (Nr. 72).
64. **Kein Budget nötig; Grenzen 10 / 20 / 70.** Je Installation 10, je Adresse 20, gesamt 70 am Tag (Reihenfolge wie bei
    `node tools/admin.mjs limits`). 70 ist die Tagesgrenze von Groq Free (etwa 70 Fragen ohne Cache, 200.000 Token; CLOUD-SETUP.md). Ein
    Ausgabenlimit gibt es auf Free nicht, und es braucht keins. Das ersetzt 40 / 80 / 400 (Entscheidungen 5 und 42). **Umgesetzt
    (29.11.2026):** Standardwerte 10 / 20 / 70 in `cloud/wrangler.toml` (`LIMIT_PER_INSTALL`, `LIMIT_PER_IP`, `LIMIT_PER_DAY`),
    `cloud/src/store.js` und `cloud/dev/local.mjs`; die Texte mit den alten Zahlen sind nachgezogen. *Noch zu tun (Besitzer, braucht Konto und
    Schlüssel):* den ausgerollten Dienst neu ausrollen (`npx wrangler deploy`) und, falls früher `limits` gesetzt wurde,
    `node tools/admin.mjs limits 10 20 70` (gespeicherte Werte gehen vor `wrangler.toml`); `status` zeigt den Stand. **Ersetzt durch Nr. 97
    (20 / 40 / 500).**
65. **Minderjährige Spieler: ja, ein Satz in der Einwilligung.** Zuerst Groqs Bedingungen lesen (am Original, mit Datum), dann einen Satz für die
    Einwilligung vorschlagen; den Wortlaut bestätigt der Besitzer. Der Planer rechnet das zu Phase 15. *Noch zu tun:* der Vorschlag.
66. **Autor Noxtryn, Repository Noxtryn/skyattribute.** `fabric.mod.json` hat bisher den Autor „SkyAttribute“ und keine Links. Autor und Links
    (Quellcode, Fehlermeldungen) kommen hinein, sobald das Repository existiert; bis dahin bleibt die Datei, wie sie ist. *Noch zu tun:* danach
    prüfen, wo der Autor sonst steht (LICENSE, THIRD_PARTY.md, README, docs/MODRINTH.md).
67. **Mod Menu: erledigt** (Entscheidung 13). Offen bleibt nur die Probe von Hand (docs/TESTEN.md, „Mod Menu“).
68. **Die Fusionsliste von SkyShards bleibt gebündelt, mit Quellenangabe** (THIRD_PARTY.md: SkyShards, MIT; die Liste geht dort auf eine
    Wiki-Seite unter CC BY-NC-SA zurück, und das steht ehrlich da). Das bestätigt die frühere Entscheidung des Nutzers.
69. **Nicht auf das echte Fusion-Layout warten.** Das Panel zeigt im echten Menü vorerst Text (Entscheidung 8 bleibt: „lieber keine
    Markierung als eine falsche“). Die Veröffentlichung hängt nicht an der echten Fusion.
70. **Plattform: Modrinth und GitHub** (Texte in docs/MODRINTH.md und docs/RELEASE.md).
71. **Reihenfolge der Versionen: erst spielt der Besitzer rc.3 selbst auf Hypixel, danach kommt 1.0.0.** Gebaut ist 1.0.0-rc.2 (in Nebula(1)
    installiert); rc.3 ist die nächste Testversion. Bis zu 1.0.0 wird nichts veröffentlicht.

72. **Umsetzung von Nr. 63 und 64 (Auftrag „Ja, umstellen“, 29.11.2026), mit drei Zugaben, die der Wortlaut des Auftrags nicht nannte.** Gefragt war
    „Cloud-Doku und Standardgrenzen“. Weil Nr. 63 die Werkzeuge als „noch einzuarbeiten“ nannte, habe ich auch die angepasst, die auf Free
    sonst falsche oder nutzlose Hinweise gäben: (a) die **Probe** nennt Free als gewollten Zustand, statt zum Upgrade zu raten; (b) **`cloudBench`**
    bricht auf Free nicht mehr jeden Lauf ab, sondern nur einen, der mehr als die Hälfte der 200.000 Token am Tag nähme (mehr als 34 Fragen;
    die andere Hälfte bleibt für Spieler, Probe und `cloudCheck`): Eine Stichprobe mit `-PbenchLimit=34` kostet etwa 98.600 Token und zeigt die
    Trefferquote von gpt-oss-20b, auf die Entscheidung 47 wartet; (c) **`cloudCheck`**: Bei der Grenze 10 je Installation bleibt nach den zehn
    Sätzen nichts übrig, der Grenz-Test fragt dann eine elfte, die abgelehnt werden muss (vorher „nicht versucht“). Ändern:
    `CloudBench.FREE_BENCH_SHARE` (Anteil des Tagesvorrats für die Messung).

## Zugabe zur Cloud-Prüfung (Auftrag des Planers, 29.11.2026)

73. **Fehlendes `set_stock` ergänzt die Mod selbst.** Der Satz „ich hab 40 newts und will hunter fortune maxen“ verfehlte in jedem `cloudCheck` das
    `set_stock`: gpt-oss-20b liefert nur `add_goal`. Statt die Anleitung zu ändern (Nr. 47: eine Anleitung für lokal und Cloud; die gemessenen
    98 % würden ungültig), setzt `ModelAssistant.complete` den Aufruf nach dem Lesen des Plans dazu, wenn der Satz „ich hab/habe/besitze N <Shard>“
    oder „i have/got/own N <shard>“ sagt. Bedingungen: eine Aussage (kein Fragezeichen; „do i have …“ zählt nicht), die Zahl direkt hinter dem
    Verb, der Name bis zum ersten Stoppwort wird eindeutig erkannt (bei Unklarem wird nichts geraten), im Plan fehlt `set_stock` (oder `set_level`
    über 10, das die Mod als Menge liest) für diesen Shard, und das Modell hat keine Rückfrage gestellt. Der neue Aufruf steht vorne (die Menge
    gilt, wenn das Ziel geplant wird), höchstens drei; die Änderung braucht weiter „Apply“. **Folgen:** (a) `understand` ergänzt ebenfalls, also
    messen `modelBench` und `cloudBench` den Plan, den ein Spieler bekommt; (b) `cloudCheck` tut dasselbe und zeigt, was von der Mod kommt, statt den
    Dienst für etwas zu tadeln, das die Mod ausgleicht; (c) die älteren Trefferquoten (98 %) sind vor dieser Ergänzung gemessen und nicht erneuert
    (hier gibt es kein Ollama und keinen Groq-Lauf). Ändern: `ModelAssistant.HAVE_N`, `NAME_END`, `NOT_A_SHARD`.

## Phase 16: Der Assistent als Chat (29.11.2026)

74. **Modellname im Kopf aus dem Status des Dienstes.** `GET /v1/status` bekommt das Feld `model` (Kennung beim Anbieter); die Mod macht daraus
    den Anzeigenamen (`ModelNames.display`): bekannte Familien werden umgeschrieben („openai/gpt-oss-20b“ → „GPT-OSS 20B“, „qwen3.5:4b“ →
    „Qwen 3.5 4B“, „ministral-8b-2512“ → „Ministral 8B“), ein Datum und Anhänge wie „latest“ oder „instant“ fallen weg; unbekannte Kennungen
    bleiben, wie sie sind (lieber genau als hübsch). Der eigene Schlüssel zeigt ebenfalls grün „Online · <Modell>“ (er geht ins Netz). Bis der
    neue Dienst ausgerollt ist, steht bei der Cloud nur „Online“.
75. **„8 Fragen heute“ wird bei Platzmangel „8 heute“.** Die Spalte ist 200 Einheiten breit; „Online · GPT-OSS 20B“ und „8 Fragen heute“ passen
    in der Minecraft-Schrift nicht nebeneinander. Der Modellname hat Vorrang (dem Besitzer am wichtigsten); der Zähler nimmt die lange Form, wo
    sie passt, sonst „8 heute“, mit dem ganzen Satz im Tooltip. Eine breitere Spalte hätte alle Seiten verschoben („nur die Assistent-Spalte
    ändert sich“).
76. **Kopf ohne Einklappen-Knopf, „Neuer Chat“ statt X.** Den Assistenten blendet weiter der Schalter oben rechts im Dashboard ein und aus. In der
    Spalte bleibt ein Knopf, „Neuer Chat“ (Sprechblase mit Plus), der den Verlauf leert. Nichts verdeckt Name oder Statuszeile; der Selbsttest
    prüft das in jeder Chat-Station (`headerClear`).
77. **Einwilligung beim ersten Satz, als erste Nachricht der KI.** Nicht schon beim Öffnen: Die Frage wartet, die KI antwortet zuerst mit der
    Einwilligung („Online einschalten“, „Nur lokal“, „Datenschutz“); vorher geht nichts hinaus (wie in Phase 13). Nach der Wahl eine kleine Zeile
    in der Mitte. Der Satz nennt, was hinausgeht (Satz und kurzer Kontext, nie Name oder UUID); die Einzelheiten stehen im Datenschutz-Dialog.
78. **Vorschläge: drei in der Begrüßung, mit Verlauf nur auf Shard-Seite und im Planner.** Auf Home gibt es mit Verlauf keine Vorschlagszeile mehr
    (Platz für den Verlauf, auch bei 640 × 380); die Antworten haben eigene Knöpfe. Deutsche Vorschläge heißen „Hunter Fortune maxen“; dafür
    kennen die Regeln jetzt „maxen“ und „maximieren“ (`Lexicon.MAX`). Anleitung, Werkzeuge und Schema des Modells bleiben unverändert.
79. **Tabellen in der Blase: ab vier Spalten eine Liste.** In einer Blase von etwa 150 Einheiten passen bis zu drei Spalten mit umbrechenden
    Zellen. Bei vier und mehr (oder wenn eine Spalte schmaler als 34 Einheiten würde) wird jede Zeile ein Eintrag: erste Zelle als Titel,
    darunter „Kopf: Wert · …“. Gekürzt wird nichts (`ui.widget.TableCard`).
80. **Abwechslung reihum statt zufällig.** 31 Fälle haben zwei bis drei Formulierungen je Sprache (`Texts.alt`). Die Oberfläche nimmt sie reihum
    (dieselbe Frage zweimal bekommt eine andere Formulierung); Tests und Benches sehen immer die erste, die alte. Reihum ist vorhersagbar und
    prüfbar, Zufall nicht. Kein zweiter Modell-Aufruf: Die Cloud schreibt keinen Text, lokal bleibt „Model writes the text“ aus; damit bleiben
    70 Fragen am Tag.
81. **Einlaufen mit fester Größe und schnellen Raten.** Die Blase hat von Anfang an ihre volle Größe (kein Springen, kein Layout pro Frame). Full
    etwa 60 Wörter/s (höchstens 1,1 s) mit Einblenden der Blase und des jeweils neuesten Worts, Minimal etwa 120 Wörter/s (höchstens 0,45 s)
    ohne Einblenden, Off sofort. Karten, Chips und Knöpfe erscheinen der Reihe nach. Klick auf die Antwort, Enter im leeren Feld oder eine neue
    Frage zeigt alles; während des Einlaufens fängt die Nachricht jeden Klick (unsichtbare Knöpfe lösen nichts aus).
82. **„einfache Antwort“ nur unter Antworten der Regeln.** Das Abzeichen je Antwort entfällt; welches Modell antwortet, steht im Kopf. Nennt die
    Antwort den Grund schon („Tageslimit erreicht, einfache Antwort.“), steht die Zeile nicht doppelt da. Ein denkendes Modell zeigt klein
    „3 s nachgedacht“ statt „Thought for 3 s“.
83. **Stopp nur für das Modell.** Senden wird zum Stopp, solange ein Modell rechnet (abbrechbar). Die Regeln sind in Millisekunden fertig und
    zeigen nur kurz die Punkte.
84. **Selbsttest: 640 × 380 über `UiScale.forceMin`, GUI-Stufe 4 mit 960 Pixeln Fensterhöhe.** Minecraft erlaubt Stufe 4 erst ab 1280 × 960
    Pixeln; bei 1600 × 900 rechnete es still mit 3, auch in den alten Stationen „Scale 4“ (sie meldeten „ok gui scale 3“). Der Selbsttest stellt
    das Testfenster dafür kurz auf 1600 × 960, prüft die echte Stufe und stellt es danach zurück. Den Kopf mit lokalem Modell prüft ein Ersatz
    für Ollama im Ersatz-Dienst (`/api/version`, `/api/tags`); nichts geht ins Internet.
85. **Vorher-/Nachher-Bilder aus den Selbsttest-Bildern.** `tools/BeforeAfter.java` schneidet die Spalte aus dem alten Lauf (feste Lage
    1152,128,400,724) und aus dem neuen (Lage steht im Bericht, `col=`) und legt beide nebeneinander. Jede Station nennt im Bericht ihr altes
    Gegenstück (`before NN`; „-“, wenn es den Zustand vorher nicht gab).

## Phase 15: Fallen-Zeilen, Cloud-Feinschliff, Minderjährige (29.11.2026)

86. **HUNT-Zeile: die Zahl statt geratener Fallen.** „HUNT - 4 of your Hunting Traps caught something!“ nennt keine Nummern. Liegen höchstens so
    viele Fallen, sind sicher alle voll; liegen mehr, merkt sich das Buch nur die Zahl (`huntCount`) und rät nicht, welche (die älteste muss nicht
    voll sein: die Fangzeit hängt vom zufälligen Shard ab). HUD, Home, Profil und Assistent zeigen die Zahl; die Führung (J) geht nur zu sicher
    vollen Fallen. Dafür sagt der nächste Schritt „Collect 4 full traps“ mit dem Hinweis, dass ein Klick auf die HUNT-Zeile einsammelt.
87. **Nur „Empty“ setzt eine volle Falle zurück.** Wie eine volle Falle im Tab heißt, ist nicht gesehen. Bisher setzte jede Tab-Zeile ohne
    „full“ die Falle auf „gestellt“, das hätte die HUNT-Zahl alle zwei Sekunden überschrieben. Jetzt: voll setzt voll, „Empty“ setzt gestellt,
    ein unbekannter Text lässt den Zustand (wie schon beim Toolkit, Entscheidung aus Phase 14).
88. **„Trap 1: Empty“ = gestellt, noch nichts gefangen.** Zwei echte Blöcke (fünf Zeilen um 06:03, eine um 10:31 nach dem Einsammeln) passen nur
    dazu, dass das Widget die gestellten Fallen zeigt. Annahme, in DATA.md markiert. Tab-Lern-Dateien nur noch, wenn eine Zeile anders lautet.
89. **Box-Zeile: Umzug oder neu entscheidet das Inventar** (Antwort des Planers). Fenster 2,5 s, weil das Inventar jede Sekunde gelesen wird und
    Chat und Inventar in beliebiger Reihenfolge ankommen; solange ein Menü offen ist, wartet die Entscheidung (dann wird das Inventar nicht
    gelesen). Eine Fangzeile desselben Shards bis 3 s davor gilt als derselbe Fang (Annahme gegen doppeltes Zählen; nicht gesehen, ob beide
    zusammen kommen).
90. **Aufheben-Zeile: eine volle, sonst die älteste.** Die Zeile nennt keine Nummer; Toolkit und Tab berichtigen. Die HUNT-Zahl sinkt um eins.
91. **„Trap Hunts“ nur in der Sitzung.** Ein Fang aus einer Falle zählt als „From traps“ in „Shards pro Stunde“. Den Milestone „Trap Hunts“
    rechnet die Mod nicht hoch (keine Vorhersage, Entscheidung 48); er kommt nur aus David's Cloak.
92. **Hinweis statt Klick.** Laut Wiki holt ein Klick auf die HUNT-Zeile die Shards. Die Mod sagt das (Home, Profil, Assistent, Tooltip) und
    klickt nie selbst (Hypixel-Regeln, Phase 14).
93. **Cloud: loose ist Standard.** `SCHEMA_MODE` in `wrangler.toml`, die Groq-Voreinstellung (`provider.js`) und der Rückfallwert im Speicher stehen
    auf `loose`. strict scheiterte am echten Dienst mit 400 `json_validate_failed` (gpt-oss-20b lässt Pflichtfelder weg); mit loose lief
    `cloudCheck` 10 von 10. Die Mod prüft jeden Plan selbst (`ModelPlan`). Dadurch zeigt `status` wieder „Provider: groq“ statt „custom“.
94. **cloudCheck: ok ab 8 von 10, ohne Preis.** Ein kleines Modell trifft nicht jeden Satz; was es verfehlt, beantworten die Regeln. Exit-Code 0
    und „Result: ok“ ab 80 % (`CloudCheck.passed`). Die Kostenzeile nannte fest „Groq openai/gpt-oss-20b“; der Lauf kennt die Stufe des Kontos
    nicht (dafür bräuchte er den Admin-Schlüssel). Jetzt nennt er, wie viele Fragen des Tages er braucht, das Modell laut Dienst, und dass Groq
    Free nichts kostet.
95. **Probe: Grund bei json_validate_failed.** Ein ganzes JSON-Objekt (oder wenig Text, unter einem Viertel der Höchstlänge) heißt „passte nicht
    zum Schema“ (bei strict: `schema loose`), langer Text heißt „an der Höchstlänge abgeschnitten“ (`max-tokens`). Weiter geht nur Länge und
    „ganzes Objekt ja/nein“, nie der Text (`validateFailReason`, getestet).
96. **Minderjährige: Vorschlag für die Einwilligung** (Entscheidung 3 des Besitzers; gelesen am 29.11.2026, nur Fakten): Groq Services Agreement
    (console.groq.com/docs/legal/services-agreement, „Last Modified: June 22, 2026“): Präambel „not for consumer use“; Abschnitt 2: der Kunde
    muss mindestens 18 sein; Abschnitt 3.1: er darf die Dienste über seine App an End User geben; Abschnitt 6.3: ist die App an Minderjährige
    gerichtet oder wird sie wahrscheinlich von ihnen genutzt, ist allein der Kunde für die Gesetze zur Nutzung durch Minderjährige und zu ihren
    personenbezogenen Daten verantwortlich. Privacy Policy (groq.com/privacy-policy, gültig ab 12.11.2025): Groqs Dienste richten sich nicht an
    Kinder, keine wissentliche Erhebung unter 18; Daten über die API regelt das Services Agreement. Acceptable Use Policy
    (console.groq.com/docs/legal/ai-policy, gültig ab 15.10.2025): keine Altersregel. **Vorschlag** (Wortlaut bestätigt der Besitzer):
    „Unter 18? Frag vorher deine Eltern – oder wähle „Nur lokal“.“ / „Under 18? Ask a parent first – or choose “Local only”.“ Grund:
    Groq erlaubt Apps, die Minderjährige erreichen, legt die Verantwortung aber ganz auf den Betreiber; der Satz nennt die Grenze, die
    Groq selbst setzt (18), und lässt den Weg ohne Netz offen. Strenger ginge „Das Online-Modell ist erst ab 18. Bist du jünger, wähle „Nur
    lokal“.“ Nicht eingebaut, bis der Besitzer entscheidet; keine Rechtsberatung.
97. **Grenzen 20 / 40 / 500** (Besitzer, 29.11.2026; ersetzt Nr. 64). Die Probe am echten Dienst misst 95 % aus dem Zwischenspeicher (2.304
    von 2.438 Token): eine Frage zählt nur etwa 180 Token. Auf Groq Free begrenzen damit 30 Anfragen je Minute und 1.000 am Tag, nicht mehr
    die Token (8.000 je Minute, 200.000 am Tag). Kalt (nach rund 2 Stunden ohne Frage) zählt die erste Frage wieder voll; über Groqs Grenzen
    antworten die Regeln. Der Besitzer hat die Werte im Dienst gespeichert (`node tools/admin.mjs limits 20 40 500`, `status` bestätigt);
    kein neues Ausrollen nötig, gespeicherte Werte gehen vor `wrangler.toml`. **Nachgezogen (29.11.2026):** Standardwerte in
    `cloud/wrangler.toml` (mit Grund), `cloud/src/store.js` und `cloud/dev/local.mjs`. `node tools/admin.mjs probe` nennt auf Free Groqs
    Grenzen (30 RPM, 1.000 RPD, 8K TPM, 200K TPD), rechnet aus der Messung (Anteil aus dem Zwischenspeicher, Token je Frage), wie viele
    Fragen Groq je Minute und Tag trägt und was zuerst begrenzt, und empfiehlt 20 / 40 / 500. Trägt die Messung weniger als 500 am Tag
    (kalter Zwischenspeicher), empfiehlt sie diese kleinere Summe, auf Zehner abgerundet, und rät, die Probe zu wiederholen (eigene Wahl;
    `freeCapacity`, `freeLimits` in `cloud/src/provider.js`, Dienst-Test).
