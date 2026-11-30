# SkyAttribute Cloud einrichten (für dich als Betreiber)

> **Seit 30.11.2026 liegt der Dienst in einem eigenen Ordner: `../SkyGlass-Cloud`** (neben SkyAttribute; README.md dort). Wo hier
> `cloud/` steht, ist dieser Ordner gemeint. Der Worker heißt weiter `skyattribute-cloud`, die Adresse bleibt.

Jeder Befehl steht in einer eigenen Zeile zum Kopieren (PowerShell oder Terminal). `<name>` ist dein Cloudflare-Name, `<adresse>` die
Adresse aus Schritt 6. Hintergrund, Kosten und Bedingungen: docs/CLOUD.md. Stand der Anbieter-Angaben: 29.11.2026. Der Dienst läuft
auf dem kostenlosen **Groq-Konto (Free)** mit den Tagesgrenzen **20 / 40 / 500** (Entscheidungen des Besitzers vom 29.11.2026,
docs/ENTSCHEIDUNGEN.md Nr. 63 und 97; warum: Abschnitt „Tagesgrenzen“).

## Seit 30.11.2026: Claude für SkyAttribute und SkyForge

Wunsch des Besitzers: „alles auf mein Claude API Key nun für alle“. Der Dienst fragt jetzt **Claude Sonnet 5.5** (über Anthropics
offizielles SDK, `cloud/src/claude.js`), für **beide Mods** (SkyAttribute ohne Angabe, SkyForge mit `"app":"skyforge"` und eigener
Anleitung `cloud/src/prompt-skyforge.json`). Tagesgrenzen **50 / 100 / 2000** (je Installation, je Internet-Adresse, alle zusammen).
Der Claude-Schlüssel liegt **nur** als Geheimnis im Dienst, nie in einer Mod (die Jars sind öffentlich).

Einmal umstellen (im Ordner `cloud`, jede Zeile einzeln):

    npm install

    npx wrangler secret put ANTHROPIC_KEY

(fragt nach dem Schlüssel; einfügen, Enter)

    npx wrangler deploy

    node tools/admin.mjs provider claude

    node tools/admin.mjs limits 50 100 2000

    node tools/admin.mjs probe

Geklappt, wenn die Probe „Step 1 works: valid plan“ zeigt. Zurück zu Groq: `node tools/admin.mjs provider groq`.
Kosten (Stand 30.11.2026): Sonnet 5.5 kostet 2 $ je Million Eingabe- und 10 $ je Million Ausgabe-Token; eine Frage etwa 0,2–0,8 Cent.
In der Anthropic-Konsole (Settings › Limits) lässt sich ein Monatslimit für Ausgaben setzen.

### Dazu: freier Chat für SkyGlass AI (`/v1/chat`)

Derselbe Dienst beantwortet seit 30.11.2026 auch freie Fragen über SkyBlock für **SkyGlass AI** (`cloud/src/chat.js`): Claude mit
**Websuche** (höchstens 3 Suchen je Frage), eigene Grenze **20 je Spieler und Tag** (dazu 40 je Adresse, 1000 für alle), getrennt von
den 50 Plan-Fragen. Kosten: etwa 1 Cent je Suche plus 1–3 Cent für die Antwort, also höchstens etwa 1000 × 5 Cent = 50 $ am Tag, wenn
alle Grenzen voll ausgeschöpft werden. Er ist mit dem `npx wrangler deploy` oben schon dabei; einmal prüfen:

    node tools/admin.mjs status

Geklappt, wenn eine Zeile „Chat: ON, 20 per installation …“ erscheint. Ändern ohne Ausrollen: `node tools/admin.mjs chat 20 40 1000`
(Grenzen), `node tools/admin.mjs chat off` (nur den Chat aus), `node tools/admin.mjs chat searches 0` (ohne Websuche, billiger).

## Einrichten

**1. Node.js installieren** (LTS, https://nodejs.org).

    node --version

Geklappt, wenn eine Version ab v20 erscheint.

**2. Groq-Konto (Free, gratis) und Schlüssel.** Der Dienst läuft auf dem kostenlosen Konto; ein Zahlungsmittel brauchst du nicht.
- Auf https://console.groq.com anmelden.
- Unter API Keys einen Schlüssel anlegen und kopieren. **Geklappt, wenn** unter Settings › Limits bei `openai/gpt-oss-20b`
  **8K Token pro Minute** steht (das ist Free).
- Ein Ausgabenlimit gibt es auf Free nicht, und es wird nichts abgerechnet. Dafür sind die Grenzen hart: 30 Anfragen je Minute und
  1.000 am Tag, 8.000 Token je Minute und 200.000 am Tag, für alle Spieler zusammen (Abschnitt „Groq-Grenzen“ unten). Mit dem
  Zwischenspeicher zählt eine Frage nur etwa 180 Token; dann begrenzen die Anfragen, nicht die Token. Jede weitere Frage beantworten in
  der Mod still die Regeln. Darum stehen die Tagesgrenzen des Dienstes auf 20 / 40 / 500.
- Brauchst du später mehr Fragen: Developer (Abschnitt „Groq-Grenzen“, „Wie man Developer wird“) und die Tagesgrenzen anheben
  (Abschnitt „Tagesgrenzen“).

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

Geklappt, wenn „Service: ON“ und die Grenzen 20 / 40 / 500 erscheinen („Limits/day: 20 per installation, 40 per internet address,
500 for everyone“). Zeigt `status` andere Zahlen, steht dort ein früher gespeicherter Wert (er geht vor `wrangler.toml`):
`node tools/admin.mjs limits 20 40 500`.

**9. Den Anbieter prüfen** (wenige Testfragen; auf Free kostenlos, aber sie nehmen Token vom Tagesvorrat; zählt nicht zu den Tagesfragen):

    node tools/admin.mjs probe

Geklappt bei „Verdict: … Step 1 works“. Sonst steht dort, was der Anbieter sagt und was zu tun ist (siehe Fehlercodes unten).
Die Probe nennt die Stufe des Kontos („Account: Groq Free (8000 tokens per minute), the plan this service is meant for …“ mit Groqs
Grenzen 30 RPM, 1.000 RPD, 8K TPM und 200K TPD, oder „Developer (250000 tokens per minute)“; die Stufe liest sie aus den Token je Minute,
die Groq in der Antwort meldet). Sie zeigt, wie viel eine Frage zählt („Cache: 2304 of 2438 prompt tokens (95 %) …“), und rechnet auf
Free daraus, wie viele Fragen Groq je Minute und Tag trägt und was zuerst begrenzt („A question counts about 180 tokens …, so for all
players together about 30 questions per minute and 1,000 per day: Groq's requests per minute and per day set the limit, not the
tokens“). Dazu die Empfehlung „Recommended daily limits: 20 / 40 / 500“; greift der Zwischenspeicher nicht, eine kleinere Summe (kalt
etwa 80 am Tag) und der Hinweis, die Probe zu wiederholen. Sagt Groq „rate“, wartet sie die genannte Zeit (höchstens 20 s je Schritt, 45 s zusammen) und fragt einmal
neu; die Zahlen der ersten Ablehnung bleiben stehen („Limit …, Used …, this question asked for …“). Die Probe dauert dann länger.
Mit `probe all` fragt sie zusätzlich die anderen Formate (strict, json) und zeigt je Format die Token: so siehst du, was jedes Format
kostet (Abschnitt „Groq-Grenzen“ unten). Scheitert ein Plan mit `json_validate_failed`, nennt sie den Grund: ein fertiges JSON (oder
wenig Text) passte nicht zum Schema (dann `schema loose`), oder die Antwort wurde an der Höchstlänge abgeschnitten (dann `max-tokens`).

**10. Von außen prüfen** (zurück ins Projekt; zehn Fragen: 10 der 1.000 Anfragen am Tag, mit Zwischenspeicher höchstens etwa 4.000 der
200.000 Token):

    cd ..

    .\gradlew cloudCheck -PcloudUrl=<adresse>

Geklappt bei „Hit rate: 10 of 10“ (8 oder 9 sind bei einem Modell noch in Ordnung) und „Counting: … ok“. Bericht unter
`build/cloud-check/`. Den Grenz-Test gibt es mit `-PcloudLimits=true`: Nach den zehn Sätzen fragt er noch zehnmal bis zur Grenze je
Installation (20); die 21. Frage muss abgelehnt werden („Limit per installation: ok - 10 more answered, then refused (429)“). So ein Lauf
braucht 20 der 40 Fragen deiner Internet-Adresse; nach zwei solchen Läufen am selben Tag vorher `node tools/admin.mjs counters clear`.

`cloudCheck` zählt, was ein Spieler bekommt: Lässt der Dienst bei „ich hab 40 newts und will hunter fortune maxen“ das Werkzeug `set_stock` weg
(gpt-oss-20b tut das oft), setzt die Mod es selbst dazu (docs/ASSISTANT.md). Die Zeile sagt dann „[the mod adds [set_stock], the service left it
out]“, und die Trefferquote zählt es mit.

**11. Mod mit eingebauter Adresse bauen:**

    .\gradlew build -PcloudUrl=<adresse>

Geklappt, wenn die Adresse in der Jar steht:

    tar -xOf build/libs/skyattribute-<version>.jar assets/skyattribute/cloud.properties

Die Adresse steht in keiner Datei des Projekts; ein normales `.\gradlew build` baut wieder ohne.

## Nach einer Änderung am Dienst: neu ausrollen und prüfen

Ab 1.0.0-rc.4 nennt `/v1/status` das Modell (Feld `model`); erst nach dem Ausrollen zeigt der Kopf des Assistenten „Online · GPT-OSS 20B“
(vorher nur „Online“). Prüfen nach dem Ausrollen: `Invoke-RestMethod "https://<adresse>/v1/status?mod=1.0.0"` zeigt `model`.

In dieser Reihenfolge, im Projekt-Ordner. Die Geheimnisse (PROVIDER_KEY, ADMIN_KEY) und deine Einstellungen (Grenzen, Modell)
bleiben beim Ausrollen erhalten.

    cd cloud

    npm test

    npx wrangler deploy

    node tools/admin.mjs probe

Nur wenn die Probe „Step 1 works“ meldet, weiter:

    node tools/admin.mjs counters clear

    cd ..

    .\gradlew cloudCheck -PcloudUrl=<adresse>

Danach, wenn du messen willst, eine Stichprobe am echten Dienst (auf Free höchstens 34 Sätze, etwa 100.000 der 200.000 Token am Tag; den
ganzen Lauf mit 147 Sätzen gibt es nur mit Developer; Abschnitt „Messen am echten Dienst“ unten):

    .\gradlew cloudBench -PbenchLimit=34

`counters clear` ist nur nötig, wenn frühere Prüfläufe die Tagesgrenzen verbraucht haben (Meldung „limit“ in cloudCheck). Die
Messung zählt nicht zu den Tagesgrenzen.

Gespeicherte Einstellungen gehen vor `wrangler.toml`. Hast du schon einmal `limits …` gesetzt, gilt ein neuer Standard erst nach
`node tools/admin.mjs limits 20 40 500` (oder `settings reset`, das setzt alle Einstellungen zurück). Die Grenzen 20 / 40 / 500 sind seit
dem 29.11.2026 im Dienst gespeichert (`status` zeigt sie); dafür ist kein neues Ausrollen nötig.

## Betreiben (ohne neues Ausrollen, im Ordner cloud)

Diagnose: wenige Testfragen an den Anbieter. Du siehst HTTP-Status und die ersten 300 Zeichen seiner Meldung, nie den Schlüssel;
der Dienst speichert und protokolliert davon nichts, und es zählt nicht zu den Tagesfragen:

    node tools/admin.mjs probe

Dasselbe, dazu die Formate loose und json zum Vergleichen der Token (etwa 0,002 $):

    node tools/admin.mjs probe all

Dienst aus (Wartung, Budget), die Mod antwortet still mit den Regeln:

    node tools/admin.mjs off "Wartung bis 18 Uhr"

Wieder an:

    node tools/admin.mjs on

Kurze Mitteilung an alle (jeder Spieler sieht sie einmal; leer = keine):

    node tools/admin.mjs message "Neu: Fusion-Helfer"

Grenzen pro Tag ändern (je Installation, je Internet-Adresse, alle zusammen; Standard 20 / 40 / 500; was Groq trägt, rechnet die Probe
aus):

    node tools/admin.mjs limits 20 40 500

Mindestversion der Mod (ältere hören auf, der Assistent sagt es einmal):

    node tools/admin.mjs min-version 0.13.0

Anderer Anbieter mit allen passenden Einstellungen (Adresse, Modell, Parameter, Schlüssel; siehe „Anbieter wechseln“):

    node tools/admin.mjs provider mistral

    node tools/admin.mjs provider groq

Anderes Modell beim selben Anbieter:

    node tools/admin.mjs model llama-3.1-8b-instant

Format der Antwort (Standard `loose` seit 1.0.0-rc.5: Schema ohne strict; `strict` scheiterte bei Groq mit `json_validate_failed`, weil
gpt-oss-20b Pflichtfelder weglässt; `json`: nur JSON). `status` zeigt „Provider: groq“, solange die Einstellung der Groq-Voreinstellung
entspricht (sonst „custom“):

    node tools/admin.mjs schema loose

Höchstlänge der Antwort in Token (Standard 800; nach der Messung mit `cloudBench`: größte gemessene Länge × 1,5, mindestens 800;
auch mehr, wenn die Probe „finish length“ zeigt). Gespeicherte Werte gehen vor `wrangler.toml`, zurück mit `settings reset`:

    node tools/admin.mjs max-tokens 1200

Tageszähler leeren (alle Grenzen beginnen von vorn, die Einstellungen bleiben):

    node tools/admin.mjs counters clear

Alle Einstellungen zurück auf die Werte aus wrangler.toml (die Zähler bleiben):

    node tools/admin.mjs settings reset

Nach jedem Befehl zeigt die Ausgabe den neuen Stand („Service: ON/OFF“, Grenzen, Modell, Format, Fragen heute).

## Fehlercodes

Bei einem Fehler nennt der Dienst der Mod einen kurzen Text und Code, z. B. `"error":"provider error 403","code":"denied"`.
cloudCheck zeigt beides; die Meldung des Anbieters selbst sieht nur der Admin mit `probe`.

| Code | Anbieter | Bedeutung | Was tun |
|---|---|---|---|
| `key` | 401 | Schlüssel abgelehnt | `npx wrangler secret put PROVIDER_KEY`, dann `probe` |
| `denied` | 403 | Zugriff verweigert: Schutz vor der API (Text „error code: 1010“ oder Seite „Access denied“) oder Rechte im Konto | Meldung in `probe` lesen (docs/CLOUD.md, Abschnitt 403) |
| `model` | 404, 403 `model_permission_blocked_*` | Modell unbekannt oder im Konto gesperrt | Name prüfen, Modell-Grenzen in der Groq-Konsole |
| `format` | 400, 413, 422 | Anfrage abgelehnt (Parameter, Schema) | `probe` zeigt, welches Format geht; `schema loose` |
| `plan` | 200 oder 400 (`json_validate_failed`) | Antwort des Modells war kein gültiger Plan, meist an der Höchstlänge abgeschnitten: das Denken zählt dazu | `probe` und `cloudBench` zeigen, wie weit das Modell war; dann `max-tokens` nach der Messung setzen (Abschnitt „Groq-Grenzen“) |
| `rate` | 429 | Grenze deines Groq-Kontos (Anfragen oder Token je Minute/Tag) | Der Dienst wartet selbst höchstens 4 s und fragt einmal neu; erst danach kommt `rate` bei der Mod an. Auf Free (30 Anfragen je Minute für alle Spieler zusammen; bei kaltem Zwischenspeicher nur 2–3 Fragen) kommt es vor, wenn viele in derselben Minute fragen: dann antworten die Regeln. Häufig? Abschnitt „Groq-Grenzen“ unten |
| `busy` | 498, 5xx | Anbieter überlastet oder gestört | später noch einmal |
| `timeout` | – | keine Antwort in 7 s | später noch einmal |
| `unreachable` | – | Anbieter nicht erreichbar | Adresse prüfen (`status`) |

Die Mod bekommt bei `rate` und `busy` ein 503, sonst ein 502. In beiden Fällen antworten die Regeln mit dem kurzen Grund „Modell
nicht bereit, einfache Antwort“.

Was zählt: Bei `key`, `denied`, `model`, `format`, `rate`, `busy` und `unreachable` hat der Anbieter nicht geantwortet; die Frage
zählt nicht zu den Tagesgrenzen (der Dienst gibt sie zurück). Bei `plan`, `answer` und `timeout` zählt sie, weil das Modell
wahrscheinlich gerechnet hat und der Anbieter es berechnet.

## Anbieter wechseln (z. B. wenn die Probe „Access denied“ zeigt)

Vorbereitet ist Mistral. Der Groq-Schlüssel bleibt dabei liegen; zurück geht es mit einem Befehl.

1. **Mistral-Konto:** https://console.mistral.ai. Ohne Zahlungsart gibt es dort keinen API-Zugang (laut Doku braucht ein Schlüssel
   eine aktivierte Abrechnung). Abrechnung aktivieren, unter API Keys einen Schlüssel anlegen.
2. **Training ausschalten:** in der Admin-Konsole unter Privacy. Für die API gibt es einen eigenen Schalter; welche Voreinstellung
   er hat, sagt die Doku nicht klar.
3. **Grenzen ansehen:** Admin-Konsole › API › Limits (Mistral nennt keine festen Zahlen öffentlich).
4. **Schlüssel ablegen** (einmal, im Ordner cloud; Schlüssel einfügen, Enter):

       npx wrangler secret put MISTRAL_KEY

5. **Wechseln** (setzt Adresse, Modell `ministral-8b-2512`, `max_tokens` statt `max_completion_tokens`, kein `reasoning_effort`,
   Schlüssel aus `MISTRAL_KEY`):

       node tools/admin.mjs provider mistral

6. **Prüfen:**

       node tools/admin.mjs probe

   Geklappt bei „Step 1 works“. Lehnt Mistral das strict-Schema ab, steht in der Probe, ob `loose` oder `json` geht
   (`node tools/admin.mjs schema loose`). Danach `cloudCheck` wie oben.

Zurück zu Groq:

    node tools/admin.mjs provider groq

## Tagesgrenzen (20 / 40 / 500) und Tagesdeckel anheben

Auf Free begrenzt Groq **30 Anfragen je Minute und 1.000 am Tag**, dazu 8.000 Token je Minute und 200.000 am Tag (Abschnitt
„Groq-Grenzen“). Die Probe vom 29.11.2026 misst **95 % aus dem Zwischenspeicher** (2.304 von 2.438 Token): Eine Frage zählt damit nur
etwa 180 Token, die 200.000 reichen für über 1.000 Fragen, und es begrenzen die Anfragen, nicht die Token. Die Grenzen des Dienstes
(Besitzer, 29.11.2026): **je Installation 20, je Internet-Adresse 40, alle zusammen 500 am Tag** (UTC). 500 lässt die Hälfte von Groqs
1.000 Anfragen frei: Kalt (nach rund 2 Stunden ohne Frage) zählt die erste Frage wieder voll, etwa 2.500 Token, und Prüfläufe nehmen vom
selben Vorrat. Über Groqs Grenzen antworten die Regeln. Die Werte stehen als Standard in `wrangler.toml` und sind im Dienst gespeichert;
ohne neues Ausrollen ändern:

    node tools/admin.mjs limits 20 40 500

`node tools/admin.mjs status` zeigt danach den neuen Stand. Was Groq bei der aktuellen Messung trägt, rechnet die Probe aus
(„Recommended daily limits: …“, Schritt 9). Über einer Grenze antwortet die Mod still mit den Regeln („Tageslimit erreicht, einfache
Antwort“). Über den Grenzen deines Groq-Kontos antwortet Groq mit 429 (Code `rate`); diese Fragen zählen nicht. Kosten: auf Free keine.

**Tagesdeckel anheben** lohnt erst mit einem Developer-Konto: Dort hat Groq keine Token-Grenze am Tag (und 500.000 Anfragen), und der
Deckel des Dienstes ist nur noch die Grenze für die Kosten (höchstens Deckel × 0,0003 $ pro Tag; bei 1.000 Fragen etwa 0,30 $, etwa 9 $ im
Monat, wenn er jeden Tag voll wird; mit Zwischenspeicher weniger), zum Beispiel:

    node tools/admin.mjs limits 40 80 1000

Auf Free brächte ein Deckel über 1.000 nichts: Darüber antwortet Groq mit 429, und die Mod zeigt dann die Regeln.

## Groq-Grenzen: welche Stufe, wie viele Fragen pro Minute

Gelesen am 29.11.2026 auf den Seiten von Groq: https://console.groq.com/docs/rate-limits (zwei Reiter, „Free Plan Limits“ und „Developer
Plan Limits“; zuerst steht Free, die Developer-Tabelle erscheint erst nach einem Klick), https://console.groq.com/docs/billing-faqs,
https://console.groq.com/docs/spend-limits und https://console.groq.com/docs/reasoning. Keine dieser Seiten nennt ein „zuletzt
geändert“. Was dein Konto wirklich darf, steht unter https://console.groq.com/settings/limits.

**Welche Stufe? Free** (Entscheidung des Besitzers, 29.11.2026). Der Dienst läuft auf dem kostenlosen Konto: Die 8.000 Token je Minute aus
der 429-Antwort vom 29.11.2026 sind die Zahl der Free-Stufe, und dabei bleibt es. Für alle Spieler zusammen heißt das mit dem
Zwischenspeicher (gemessen 95 %) etwa 30 Fragen je Minute und 1.000 am Tag, kalt 2–3 je Minute; jede weitere beantworten die Regeln.
Developer wäre der Weg zu mehr (unten).

| openai/gpt-oss-20b | Anfragen/min | Anfragen/Tag | Token/min | Token/Tag |
|---|---|---|---|---|
| **Free** (kein Zahlungsmittel) | 30 | 1.000 | 8.000 | 200.000 |
| **Developer** (Zahlungsmittel hinterlegt) | 1.000 | 500.000 | 250.000 | keine Grenze |

Quelle: die rate-limits-Seite, Reiter Free und Reiter Developer, 29.11.2026. Die Seite nennt die Zahlen eine Übersicht mit möglichen
Ausnahmen; manche Konten haben dazu getrennte Grenzen für eingehende und ausgehende Token (ITPM, OTPM). Beides zeigt die Seite
Settings › Limits deines Kontos.

**Wie man Developer wird** (nur wenn du später mehr Fragen brauchst; billing-faqs): Zahlungsmittel hinterlegen (Karte, US-Bankkonto oder SEPA). Es gilt sofort; abgerechnet
wird nach Verbrauch, monatlich im Nachhinein. Spend Limits (das Ausgabenlimit), Flex und Batch gibt es erst ab Developer. Ein
erreichtes Ausgabenlimit sperrt den Schlüssel bis zum Monatsersten mit 400 `blocked_api_access` (spend-limits-Seite); die Probe sagt
es dann im Klartext. Danach die Tagesgrenzen anheben (Abschnitt „Tagesgrenzen“) und das Ausgabenlimit setzen: Settings › Billing › Limits
› „Add Limit“, Monatsbetrag in USD.

**Flex** (Feld `service_tier: "flex"`, zehnfache Grenzen, nur ab Developer) ist hier nicht nötig und im Dienst nicht eingebaut:
Developer hat schon das 31-Fache der Token je Minute von Free.

**Fragen pro Minute** (Schätzung nach den Zeichen der Anfrage, die echten Token zeigt `probe`; „ohne Cache“: die ganze Anfrage
zählt, „mit Cache“: die Anleitung kommt aus dem Zwischenspeicher und zählt nicht; Token je Frage = Eingang, der nicht aus dem Cache
kommt, plus Antwort ≈ 250 bei strict, ≈ 100 bei json; loose, der Standard seit 1.0.0-rc.5, liegt nahe bei json, weil das Modell nur die
nötigen Felder schreibt):

| Fall | Token je Frage | Free (8.000 je Minute) | Developer (250.000 je Minute) |
|---|---|---|---|
| jetzt, strict, ohne Cache | ≈ 2.900 | ≈ 2–3 | ≈ 86 |
| jetzt, json, ohne Cache | ≈ 2.200 | ≈ 3–4 | ≈ 113 |
| jetzt, strict, mit Cache | ≈ 300 | ≈ 26 | die Grenze von 1.000 Anfragen/min greift zuerst |
| **gemessen 29.11.2026, loose, mit Cache (95 %)** | ≈ 180 | 30: die Grenze von 30 Anfragen/min greift zuerst (nach Token ≈ 44) | die Grenze von 1.000 Anfragen/min greift zuerst |
| zum Vergleich: vor dem 29.11., ohne Cache | ≈ 3.600 | ≈ 2 | ≈ 69 |

**Am Tag:** Free mit Cache (≈ 180 Token je Frage) 1.000 Fragen, die Grenze der Anfragen (nach Token wären es ≈ 1.100); ohne Cache
≈ 70–80 (200.000 Token, je Frage ≈ 2.500–2.900). Developer hat keine Token-Grenze am Tag.

**Mit Free sind Groqs Grenzen der Engpass:** mit Zwischenspeicher 30 Anfragen je Minute und 1.000 am Tag für alle Spieler zusammen. Die
Tagesgrenzen des Dienstes (20 / 40 / 500) lassen die Hälfte des Tages frei, für kalte Fragen und Prüfläufe; jede weitere Frage beantworten
die Regeln. Die Probe sagt die Stufe im Klartext („Groq Free (8000 tokens per minute) …“ oder „Developer (250000 tokens per minute)“, aus
der Kopfzeile `x-ratelimit-limit-tokens`) und rechnet aus der Messung, was Groq trägt (Schritt 9).
**Mit Developer** wären Groqs Grenzen kein Engpass mehr (keine Token-Grenze am Tag); es begrenzte nur der Tagesdeckel des Dienstes, und
der wäre eine reine Kostengrenze (400 Fragen × etwa 0,0003 $ ≈ 0,12 $ am Tag).

**Was gegen die Minuten-Grenze zählt** (rate-limits- und prompt-caching-Seite):
- Token aus dem Zwischenspeicher zählen nicht gegen die Grenzen; sie werden erst nach der Verarbeitung abgezogen. Viele gleichzeitige
  Fragen können die Grenze trotzdem erreichen.
- Ob die Höchstlänge der Antwort (`max-tokens`) beim Eingang mitgerechnet wird, sagt keine Seite. Die Probe zeigt es, wenn Groq eine
  Frage ablehnt: „At the door the provider counted … the prompt plus the answer cap“ oder „the prompt only“.
- Zwischenspeicher (Prompt Caching): gilt für `openai/gpt-oss-20b`; 50 % Rabatt auf diese Eingabe-Token (0,037 $ statt 0,075 $ je
  Million); nur wenn der **Anfang** der Anfrage Zeichen für Zeichen gleich ist; verfällt nach 2 Stunden ohne Nutzung; nicht
  garantiert. Unsere Anleitung steht vor dem Satz des Spielers und ist für alle gleich, passt also. Bei wenigen Fragen am Tag ist
  der Zwischenspeicher oft kalt: dann zählt die ganze Anfrage.

**Die Anfrage** (Zeichen; die Token dazu sind von Groqs Zahl für den alten Stand hochgerechnet: 3.335 Token am 29.11.2026):

| | Anleitung | Schema (strict) | Satz und Kontext | Token am Eingang | Trefferquote (qwen3.5:4b, 147 Sätze) |
|---|---|---|---|---|---|
| vorher | 9.310 | 1.799 | ≈ 75 | 3.335 (von Groq gemeldet) | 98 % (144/147) |
| jetzt, Format strict | 6.969 | 1.799 | ≈ 75 | ≈ 2.640 (−21 %) | 98 % (144/147) |
| jetzt, Format json | 6.969 | – | ≈ 75 | ≈ 2.100 (−37 %) | nicht gemessen |

Auf Free ist jedes gesparte Token ein Stück mehr Frage am Tag, solange der Zwischenspeicher kalt ist (mit ihm begrenzen die Anfragen).
Unter 1.500 Token kommt man so aber nicht, ohne Treffer zu verlieren: eine
Anleitung von etwa 4.500 Zeichen erreichte 86–90 % (docs/ASSISTANT.md, „Anleitung kürzen“).

**Was der Dienst tut, wenn Groq „rate“ sagt:** Nennt Groq eine Wartezeit bis 4 Sekunden (Kopfzeile `retry-after` oder „try again in …“
in der Meldung), wartet er so lange plus eine Viertelsekunde und fragt **einmal** neu; die Frage zählt dabei nur einmal. Er wartet
nicht bei einer Tagesgrenze, bei einer Anfrage, die allein zu groß ist (413), bei längerer Wartezeit oder wenn die Frist der Mod
(8 Sekunden) nicht mehr reicht. Dann bekommt die Mod `rate`, die Frage wird zurückgegeben, und der Spieler sieht die Regeln. Auf Free
kommt das vor, wenn mehrere Spieler in derselben Minute fragen.

**Höchstlänge der Antwort und „400 plan“.** gpt-oss-20b denkt, bevor es antwortet, und das Denken zählt zur Höchstlänge
(`max_completion_tokens`). Die Groq-Seite „Reasoning“ nennt 1.024 als Standard und sagt, das könne für anspruchsvolles Denken zu knapp
sein. Wird die Antwort mitten im JSON abgeschnitten, antwortet Groq mit 400 `json_validate_failed` (in der Mod: „provider error 400
(plan)“). Der eine „400 plan“ vom 29.11.2026 kam noch bei 800; eine kleinere Grenze macht ihn wahrscheinlicher. Darum steht der
Standard **wieder auf 800** (kurz stand er auf 600).
- Die Probe zeigt bei so einem Fehler, wie viele Zeichen das Modell schon geschrieben hatte („the model had written … characters“),
  und sagt, ob es an der Länge oder am Schema liegen kann. `gradlew cloudBench` zeigt dazu je Satz die Fehlerart von Groq und, falls
  Groq sie meldet, die Denk-Token.
- **Nach der Messung gilt: größte gemessene Länge × 1,5, mindestens 800.** Den Vorschlag nennt der Bericht (`summary.md`, letzte Zeile).
  Setzen, gilt sofort und ohne neues Ausrollen:

      node tools/admin.mjs max-tokens 1200

  Gespeicherte Werte gehen vor `wrangler.toml`; zurück auf den Wert dort: `node tools/admin.mjs settings reset`. Auf Free kostet eine
  höhere Grenze kein Geld, aber Token: was das Modell schreibt, zählt gegen die 8.000 je Minute und die 200.000 am Tag. Mit Developer
  wird nur bezahlt, was erzeugt wird.

**Wenn es zu oft „rate“ gibt** (in dieser Reihenfolge):
1. `node tools/admin.mjs probe`: Zeile „Account“. Auf Free sind 30 Anfragen je Minute für alle Spieler zusammen die Grenze (bei kaltem
   Zwischenspeicher 2–3 Fragen): das ist kein Fehler. Kommt es oft vor, fragen mehr Spieler, als Free trägt: dann Developer (Abschnitt „Wie man Developer wird“).
2. Zeile „Cache“: bei 0 % ist die Anleitung nicht im Zwischenspeicher; dann hilft `node tools/admin.mjs probe all` und, wenn json
   gleich viele Treffer bringt, `node tools/admin.mjs schema json` (spart die Schema-Token am Eingang und die null-Felder in der Antwort).
3. Die Tagesgrenzen senken (Abschnitt „Tagesgrenzen“) oder auf Developer gehen.

## Messen am echten Dienst: gradlew cloudBench

Nach dem Ausrollen und nach jeder Änderung an Anleitung, Format oder Höchstlänge. Im Projekt-Ordner (nicht in `cloud`):

    .\gradlew cloudBench

Zum Ausprobieren nur die ersten Sätze: `.\gradlew cloudBench -PbenchLimit=10`. **Auf Free** geht der ganze Lauf nicht: 147 Fragen wären
etwa 426.000 Token, mehr als das Doppelte des Tagesvorrats von 200.000. Dort eine Stichprobe, höchstens die Hälfte des Vorrats, also
34 Fragen: `.\gradlew cloudBench -PbenchLimit=34` (etwa 100.000 Token, etwa 3 Fragen je Minute, also gut 10 Minuten). Den ganzen Lauf gibt
es nur mit Developer.

- Adresse und Admin-Schlüssel nimmt er aus `~/.skyattribute-cloud/admin.json` (das schreibt `node tools/admin.mjs setup`);
  `SKYATTRIBUTE_ADMIN_FILE` nennt eine andere Datei. Beides steht in keinem Bericht.
- Er stellt dieselben 147 Sätze wie `modelBench` (52 + 55 + 40) **einzeln** über die Messfrage des Dienstes (`POST /v1/admin/ask`, nur mit
  dem Admin-Schlüssel). Anleitung, Schema, Prüfung des Plans und das Warten bei „rate“ sind dieselben wie bei der Frage eines Spielers;
  die Namen löst danach die Mod auf wie im Spiel. Die Fragen zählen nicht zu den Tagesgrenzen und werden nicht gespeichert.
- Die Höchstlänge ist beim Messen **2.000** Token (der Dienst nimmt sonst seinen eigenen Wert), damit nichts abgeschnitten wird und die
  echte größte Länge zu sehen ist; die Frist ist 30 s statt 7 s.
- Am Anfang steht, wie viele Fragen es sind, was es etwa kostet (147 × 0,0003 $ ≈ 0,05 $; auf Free kostet es kein Geld, nimmt aber Token
  vom Tagesvorrat) und wie lange es dauert (etwa 8 Minuten für 147 Fragen).
- Er hält sich an die Kopfzeilen des Anbieters: reicht das Minuten-Budget nicht für die nächste Frage, wartet er. Er bricht mit einem
  Hinweis ab, wenn die erste Antwort Free-Größe zeigt (unter 50.000 Token je Minute) und der Lauf mehr als die Hälfte der 200.000 Token am
  Tag nähme (mehr als 34 Fragen); der Hinweis nennt `-PbenchLimit=34`. Kleinere Läufe gehen und sagen am Anfang, wie viel vom Tag sie
  brauchen. Er bricht außerdem ab bei einer Tagesgrenze des Anbieters, bei einem abgelehnten Admin-Schlüssel und nach fünf Fehlern in Folge.
- Bericht in `build/cloud-bench/`: `summary.md` (Treffer insgesamt und je Satzgruppe, mit und ohne Rückfall auf die Regeln, Zeit,
  Token ein / aus dem Cache / aus, Denk-Token falls Groq sie meldet, Abbruchgründe, Kosten, größte Länge, Vorschlag für `max-tokens`)
  und eine Datei mit jedem Satz (Treffer oder Abweichung, Token, Zeit, bei Fehlern die Meldung von Groq und wie weit das Modell war).
  Zum Vergleich steht dort das lokale Ergebnis (qwen3.5:4b: 98 %).
- Nur die Testsätze der Mod gehen hinaus; aus dem Spielerbetrieb wird nichts gespeichert.

Die Ausgaben von `probe`, `cloudBench` und `cloudCheck` gehen an den Planer.

## Ganz abschalten

    npx wrangler delete

Danach antwortet unter `<adresse>` nichts mehr; die Mod geht nach wenigen Sekunden auf die Regeln und fragt 2 Minuten lang nicht
mehr nach. Den Groq-Schlüssel unter API Keys löschen.

## Testdienst prüfen, ohne neu zu bauen

In Prism bei der Instanz unter Einstellungen › Java › JVM-Argumente:

    -Dskyattribute.cloudUrl=<adresse-des-testdienstes>

Lokal ohne Konto (gleicher Code, aufgezeichnete Antworten), im Ordner cloud:

    node dev/local.mjs

Fehler des Anbieters nachstellen (z. B. 403 ohne User-Agent) und die Probe dagegen laufen lassen; `<schlüssel>` ist ein beliebiger
Text ab 24 Zeichen, die Datei `admin-lokal.json` enthält `{"url":"http://127.0.0.1:8787","key":"<schlüssel>"}`:

    node dev/local.mjs --mode ua --admin-key <schlüssel>

    $env:SKYATTRIBUTE_ADMIN_FILE="admin-lokal.json"; node tools/admin.mjs probe

## Kosten (Stand 29.11.2026, Quellen in docs/CLOUD.md)

- **Auf Groq Free kostet der Dienst nichts:** kein Zahlungsmittel, keine Rechnung, kein Ausgabenlimit. Es gelten die Grenzen von Free
  (30 Anfragen und 8.000 Token je Minute, 1.000 Anfragen und 200.000 Token am Tag; mit Zwischenspeicher etwa 1.000 Fragen am Tag, kalt
  etwa 80; Abschnitt „Groq-Grenzen“ oben). Deine echten Grenzen: https://console.groq.com/settings/limits
- Probe, `cloudCheck` und `cloudBench` nehmen vom selben Tagesvorrat: zehn Fragen sind 10 der 1.000 Anfragen und mit Zwischenspeicher
  etwa 2.000–4.000 Token (kalt etwa 25.000). An Tagen mit vielen Prüfläufen bleiben also weniger Fragen für Spieler.
- Mit einem Developer-Konto (wenn du später mehr Fragen willst): je Frage ≈ 0,0002–0,0003 $ (Groq openai/gpt-oss-20b: ≈ 2.600 Token rein,
  davon die Anleitung aus dem Cache zum halben Preis, wenn er greift; ≈ 100–330 raus; echte Zahlen je Frage zeigt `probe`). Bei 400 Fragen
  am Tag ≈ 0,08–0,12 $ pro Tag, ≈ 2,40–3,60 $ pro Monat, wenn der Deckel jeden Tag voll wird. Grenzen auf Developer (rate-limits-Seite,
  Reiter Developer, 29.11.2026): 250.000 Token und 1.000 Anfragen je Minute, 500.000 Anfragen am Tag, keine Token-Grenze am Tag; das sind
  etwa 86 Fragen je Minute, auch ohne Zwischenspeicher.
- Cloudflare: der kostenlose Plan reicht (100.000 Anfragen und 100.000 geschriebene Zeilen pro Tag; je Frage etwa 3 Zeilen).
