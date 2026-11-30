# SkyAttribute Cloud – Einrichtung, Kosten, Bedingungen

> **Seit 30.11.2026 liegt der Dienst in einem eigenen Ordner: `../SkyGlass-Cloud`** (neben SkyAttribute; README.md dort). Wo hier
> `cloud/` steht, ist dieser Ordner gemeint. Der Worker heißt weiter `skyattribute-cloud`, die Adresse bleibt.

Stand der Angaben: **2026-11-28**; „Anfrage an Groq“, „403“ und „Grenzen des Groq-Kontos“: **2026-11-29**. Jede Zahl stammt
von der genannten offiziellen Seite, an diesem Tag gelesen. Preise und
Bedingungen ändern sich; vor dem Einrichten bitte dort nachsehen. Das hier ist keine Rechtsberatung.

## Was der Dienst ist

Ein kleiner Vermittler (Ordner `cloud/`, Cloudflare Worker), den du selbst betreibst. Spieler ohne Ollama und ohne eigenen
Schlüssel bekommen so trotzdem das Sprachmodell für Schritt 1 (Satz verstehen → Plan als JSON).

- Die Mod schickt **nur**: `{"v":1, "install":"<32 Hex-Zeichen, zufällig>", "text":"<Satz, höchstens 300 Zeichen>",
  "context":"<kurzer Kontext, höchstens 600 Zeichen>"}`. Der Kontext enthält offene Seite, Namen der Ziele, Hunting-,
  Slayer-Level und Hunter Fortune. **Nie** Spielername, UUID, Server, Inventar, Lern-Dateien oder einen Schlüssel.
- Der Dienst nimmt nur genau dieses Format an (`cloud/src/validate.js`). Anleitung und Werkzeug-Liste liegen beim Dienst
  (`cloud/src/prompt.json`, erzeugt aus der Mod). Zurück geht nur ein Plan-Objekt (`calls` als Liste, höchstens drei).
  Als allgemeiner Gratis-Chat taugt er so nicht.
- `GET /v1/status` nennt seit 1.0.0-rc.4 auch das Modell (`"model":"openai/gpt-oss-20b"`, aus `MODEL` in `wrangler.toml` bzw. der
  gespeicherten Einstellung). Die Mod zeigt daraus im Kopf des Assistenten „Online · GPT-OSS 20B“; ein älterer Dienst schickt das Feld nicht,
  dann steht dort nur „Online“. Das Feld zählt nichts und fragt keinen Anbieter (Dienst-Test „status names the model …“).
- Seit 0.13.0 schickt die Mod auch ihre Version (`"mod":"0.13.0"`). Die Adresse ist beim Bauen fest in der Jar
  (`gradlew build -PcloudUrl=…`), es gibt kein Feld dafür; die Spieler willigen einmal in einer Karte ein.
- Grenzen pro Tag (UTC) je Installation, je Internet-Adresse und insgesamt (Standard 20, 40, 500, passend zu Groq Free mit Zwischenspeicher; ohne Ausrollen änderbar mit
  `tools/admin.mjs`). Ist eine Grenze erreicht, antwortet der Dienst mit 429; in der Mod antworten die Regeln mit dem kurzen Grund
  „Tageslimit erreicht, einfache Antwort“. Dienst aus: 503 „off“ (still die Regeln). Mod zu alt: 426 (einmal ein Hinweis).
- Lehnt der Anbieter eine Frage ab, ohne zu antworten (Schlüssel, Sperre, Modell, Format, Grenze seines Kontos, Störung, nicht
  erreichbar), zählt sie nicht: der Dienst gibt sie zurück. Es zählen ein Plan, eine kaputte Antwort und eine Frist, denn da hat
  das Modell wahrscheinlich gerechnet. Gezählt wird trotzdem vorab, damit viele gleichzeitige Fragen die Grenze nicht überholen.
  Sagt der Anbieter „rate“ (429) und nennt eine Wartezeit bis 4 Sekunden, wartet der Dienst so lange und fragt **einmal** neu
  (die Frage zählt dabei nur einmal); bei Tagesgrenze, längerer Wartezeit oder zu großer Anfrage gibt er gleich auf.
- Gespeichert werden nur Tageszähler in einem Durable Object (SQLite): je Installation (zufällige Kennung), je Adresse (nur ein
  Hash mit einem täglich wechselnden Zufallswert) und insgesamt; Zufallswert und Zähler werden nach dem Tag gelöscht.
  Keine Fragen. Kein `console.log` der Anfragen; die Protokolle sind in `wrangler.toml` ausgeschaltet. Achtung: Bei neuen
  Workers sind sie sonst **an** („`true` for all new Workers“,
  https://developers.cloudflare.com/workers/observability/logs/workers-logs/).

## Konten

1. **Cloudflare** (kostenlos): https://dash.cloudflare.com/sign-up
2. **Modell-Anbieter**, empfohlen **Groq** (https://console.groq.com). Alternative **Mistral** (https://console.mistral.ai,
   nur mit Pay-as-you-go). Gemini ist für diesen Dienst nicht geeignet (siehe Bedingungen).

## Einrichtung Schritt für Schritt

Siehe **docs/CLOUD-SETUP.md** (eine Seite, jeder Befehl einzeln, nach jedem Schritt die Prüfung).

## Kosten (ungefähr)

**Hosting (Cloudflare):**
- Workers Free: 100.000 Anfragen pro Tag, 10 ms CPU je Anfrage, 50 Unteranfragen.
  https://developers.cloudflare.com/workers/platform/limits/
- Durable Objects auf dem Free-Plan (nur SQLite): pro Tag 100.000 Anfragen, 100.000 geschriebene Zeilen, 5 GB gesamt.
  Je Anfrage schreibt der Dienst etwa eine Zeile. https://developers.cloudflare.com/durable-objects/platform/pricing/
- Workers Paid, falls nötig: ab 5 $ im Monat. https://developers.cloudflare.com/workers/platform/pricing/
- → Für die Grenze von 500 Fragen pro Tag (Groq Free) reicht der kostenlose Plan bei Weitem.

**Modell:** Je Anfrage gehen die Anleitung (seit dem 29.11.2026 6.969 Zeichen, vorher 9.310; `gradlew cloudPrompt`), das Schema
(1.799 Zeichen bei strict) und Kontext und Satz (bis 900 Zeichen, meist etwa 100) hinein. Für den alten Stand meldete Groq am
29.11.2026 beim Eingang 3.335 Token; für den jetzigen sind es nach den Zeichen etwa 2.640 (Format json: etwa 2.100). Heraus
kommen bei strict etwa 100 (ein Aufruf) bis 330 Token (drei Aufrufe), weil das Modell jedes Feld schreibt (leere als `null`), dazu
wenige Denk-Token (`reasoning_effort: low`); ohne strict etwa 30–40 für einen Aufruf. Groq speichert die gleiche Anleitung von
selbst zwischen (Prompt Caching): diese Token kosten die Hälfte und zählen nicht zu den Grenzen des Kontos
(https://console.groq.com/docs/prompt-caching, https://console.groq.com/docs/rate-limits). Ob das bei dir greift, zeigt `probe`: am
29.11.2026 kamen 95 % aus dem Zwischenspeicher (2.304 von 2.438 Token), eine Frage zählte damit nur etwa 180 Token.
Wie viele Fragen pro Minute das ergibt und welche Stufe nötig ist: docs/CLOUD-SETUP.md, „Groq-Grenzen“. **Auf Groq Free (gewählt, 29.11.2026)
kostet der Dienst nichts**; die Tabelle gilt für ein bezahltes Konto (Developer) oder einen anderen Anbieter.

| Anbieter / Modell | Preis je 1 Mio. Token (ein / aus) | je Anfrage (geschätzt) | bei 400/Tag | Quelle |
|---|---|---|---|---|
| Groq `openai/gpt-oss-20b` | 0,075 $ (aus dem Cache 0,037 $) / 0,30 $ | ≈ 0,0002–0,0003 $ | ≈ 0,08–0,12 $/Tag, ≈ 2,40–3,60 $/Monat | https://console.groq.com/docs/model/openai/gpt-oss-20b |
| Mistral `ministral-8b-2512` (Ministral 3 8B) | 0,15 $ / 0,15 $ | ≈ 0,00042 $ | ≈ 0,17 $/Tag, ≈ 5 $/Monat | https://docs.mistral.ai/inference/pricing |

Bei 100 Anfragen pro Tag ist es ein Viertel. Die tägliche Gesamtgrenze deckelt die Kosten.

## Anfrage an Groq (nachgelesen am 29.11.2026)

So fragt der Dienst (`cloud/src/provider.js`), jeweils nach der Doku:

- **`max_completion_tokens`** statt `max_tokens`; `max_tokens` steht dort als „Deprecated in favor of max_completion_tokens“.
  https://console.groq.com/docs/api-reference
- **`response_format` `json_schema`, Standard ohne strict („loose“, seit 1.0.0-rc.5).** Mit `strict: true` (für `openai/gpt-oss-20b`
  freigegeben) steht jedes Feld in `required`, optionale Felder sind als Typ mit `null` geschrieben (`"type": ["string", "null"]`),
  jedes Objekt hat `additionalProperties: false`. Am echten Dienst scheiterte das mit 400 `json_validate_failed`: das Modell lässt
  Pflichtfelder weg, und Groq prüft dann streng. Mit loose („best effort“) lief `cloudCheck` 10 von 10; die Mod prüft jeden Plan selbst
  (`ModelPlan`) und antwortet sonst mit den Regeln. Umschalten ohne Ausrollen: `node tools/admin.mjs schema strict|loose|json`.
  https://console.groq.com/docs/structured-outputs
- Nicht in der Doku: ob `maxItems` gilt und wie eine Auswahlliste (`enum`) mit `null` aussehen soll. Der Dienst lässt `maxItems`
  weg (er kürzt selbst auf drei Aufrufe) und schreibt optionale Auswahllisten als `anyOf` (Liste oder `null`; `anyOf` steht in
  der Liste der unterstützten Teile). Ob Groq das annimmt, zeigt `node tools/admin.mjs probe`; sonst `schema loose`.
- **`reasoning_effort`** `low` (für gpt-oss `low`/`medium`/`high`). Modellname `openai/gpt-oss-20b` stimmt.
- **User-Agent** `SkyAttribute-Cloud/1.0` (siehe 403).
- Felder, die strict mit `null` füllt, nimmt der Dienst vor der Antwort an die Mod heraus: die Mod sieht denselben Plan wie vorher.

## 403 vom Anbieter: was es sein kann

Beim ersten Ausrollen (29.11.2026) kam jede Anfrage nach 0,1 s mit 403 zurück. Die Anfrage hatte keinen User-Agent. Laut Doku
und Berichten gibt es drei Arten von 403; welche es ist, zeigt die Antwort, und die zeigt `node tools/admin.mjs probe`
(mit und ohne User-Agent):

| Antwort | Ursache | Abhilfe | Beleg |
|---|---|---|---|
| Text `error code: 1010` | Ein Schutz (Cloudflare) vor der API prüft die „Signatur“ der Anfrage, u. a. den User-Agent. Er antwortet vor der Schlüssel-Prüfung, ein richtiger Schlüssel schließt es also nicht aus. | eigener User-Agent; Cloudflare rät API-Programmen dazu (z. B. `my-app/1.0`) | Cloudflare-Doku zu 1010: https://developers.cloudflare.com/support/troubleshooting/http-status-codes/cloudflare-1xxx-errors/error-1010 · Bericht im Groq-Forum (Python urllib ohne eigenen User-Agent → 1010): https://community.groq.com/t/cloudflare-blocking-urllib-request-without-user-agent/860 |
| Seite „Access denied“ (Cloudflare, z. B. 1020) | Der Schutz sperrt Netz oder Region des Aufrufers. Berichte gibt es für Server bei fly.io und Azure, nicht für Cloudflare Workers | User-Agent hilft nicht; Groq-Support mit der cf-ray aus der Probe fragen, oder anderer Weg / Anbieter | https://community.groq.com/t/ip-address-range-blocked-by-cloudflare/728 · https://community.groq.com/t/groq-api-calls-from-azure-web-app-return-403-forbidden/1243 |
| JSON mit `"type": "permissions_error"` und `model_permission_blocked_org` / `_project` | Modell im Konto gesperrt (Organisation oder Projekt). Es kann trotzdem in der Modell-Liste stehen | console.groq.com › Settings › Organization bzw. Projects › Limits | https://console.groq.com/docs/model-permissions |

Ob Cloudflare Workers von sich aus einen User-Agent senden, sagt die Doku nicht. Ein Bericht zu Miniflare sagt: echte Workers
senden keinen (https://github.com/cloudflare/miniflare/issues/139). Die Groq-Seite zu Fehlern nennt 403 nur allgemein
(„permission restrictions“, https://console.groq.com/docs/errors). Die Forenbeiträge waren nur als Titel und Auszug lesbar
(das Forum leitet inzwischen um); das ist ein dünner Beleg. Dass es bei uns der User-Agent war, ist **nicht belegt**, bis die
Probe den Unterschied zeigt.

**Ergebnis (29.11.2026, Probe des Besitzers):** Das 403 war **`model_permission_blocked_org`**: das Modell war in der Groq-Organisation
gesperrt (dritte Zeile der Tabelle), **nicht** der User-Agent. Danach antwortete Groq (Probe „200 ok“); freigeben lässt sich ein Modell
unter console.groq.com › Settings › Organization › Limits. Der eigene User-Agent bleibt (schadet nicht, Cloudflare rät dazu).

## Grenzen des Groq-Kontos

Gelesen am 29.11.2026, https://console.groq.com/docs/rate-limits (zwei Reiter, zuerst steht Free; die Developer-Tabelle erscheint erst nach
einem Klick). Die echten Grenzen deines Kontos stehen unter https://console.groq.com/settings/limits.

| `openai/gpt-oss-20b` | Anfragen/min | Anfragen/Tag | Token/min | Token/Tag |
|---|---|---|---|---|
| Free (kein Zahlungsmittel) | 30 | 1.000 | 8.000 | 200.000 |
| Developer (Zahlungsmittel hinterlegt) | 1.000 | 500.000 | 250.000 | keine Grenze |

- Zwischengespeicherte Token zählen nicht gegen die Grenzen (gleiche Seite). Über der Grenze antwortet Groq mit 429; der Dienst
  wartet bei kurzer Zeitangabe einmal (höchstens 4 s), sonst sagt er der Mod `rate` (503), und die Mod antwortet mit den Regeln.
- **Am 29.11.2026 lief das Konto auf Free:** Groq lehnte eine Plan-Frage mit 429 ab („service tier on_demand“, 8.000 Token je Minute,
  3.335 für diese Anfrage). Das sind die Free-Zahlen. Ein früherer Stand dieser Datei hielt die erste Tabelle der Seite irrtümlich für
  die Developer-Zahlen.
- **Entscheidung (Besitzer, 29.11.2026): Free, gratis.** Der Dienst bleibt auf dem Free-Konto. Kein Zahlungsmittel, keine Kosten, kein
  Ausgabenlimit.
- **Tagesgrenzen 20 / 40 / 500** (je Installation / je Internet-Adresse / alle zusammen; Besitzer, 29.11.2026, vorher 10 / 20 / 70). Die
  Probe misst 95 % aus dem Zwischenspeicher (2.304 von 2.438 Token), eine Frage zählt damit nur etwa 180 Token. Dann begrenzen auf Free
  die Anfragen, nicht die Token: ≈ 30 Fragen je Minute und 1.000 am Tag für alle Spieler zusammen. 500 lässt die Hälfte frei; kalt (nach
  rund 2 Stunden ohne Frage) zählt die erste Frage wieder voll (≈ 2.500 Token, dann ≈ 2–3 Fragen je Minute). Über Groqs Grenzen antworten
  die Regeln. Die Werte sind im Dienst gespeichert (`node tools/admin.mjs limits 20 40 500`) und stehen als Standard in `wrangler.toml`;
  die Probe rechnet aus ihrer Messung, was Groq trägt, und nennt die Empfehlung.
- **Developer** (Zahlungsmittel hinterlegen, gilt sofort, Abrechnung nach Verbrauch; Spend Limits, Flex und Batch gibt es erst ab Developer)
  wäre der Weg, wenn später mehr Fragen nötig sind: ≈ 86 Fragen je Minute auch ohne Zwischenspeicher bei ≈ 2.900 Token je Frage, keine
  Token-Grenze am Tag; dann begrenzt nur der Tagesdeckel des Dienstes (z. B. 40 / 80 / 1.000) die Kosten. Die Probe nennt die Stufe, aus der
  Kopfzeile `x-ratelimit-limit-tokens` („Groq Free (8000 tokens per minute) …“ oder „Developer“).
- Rechnung, Tabellen, Schritte und was die Probe zeigt: docs/CLOUD-SETUP.md, „Groq-Grenzen“. Die Messung am echten Dienst:
  `gradlew cloudBench`.

## Mistral als zweiter Anbieter (nachgelesen am 29.11.2026)

Vorbereitet für den Fall, dass Groq den Dienst sperrt (Wechsel: docs/CLOUD-SETUP.md, „Anbieter wechseln“). Was die Doku sagt:

- **Adresse und Schlüssel:** `https://api.mistral.ai/v1/chat/completions`, Schlüssel als `Authorization: Bearer …`.
  https://docs.mistral.ai/api/endpoint/chat
- **Höchstlänge heißt `max_tokens`.** `max_completion_tokens` gibt es bei Mistral nicht, und unbekannte Felder lehnt die API ab
  (422, „Extra inputs are not permitted“; die Beschreibung der Anfrage erlaubt keine weiteren Felder).
  https://docs.mistral.ai/openapi.yaml
- **`reasoning_effort`** steht in der Beschreibung, für Ministral aber nicht beschrieben: der Dienst sendet es dort nicht.
- **Strukturierte Ausgabe:** `response_format` `json_schema` mit `name`, `schema`, `strict` hat dieselbe Form wie bei Groq, und laut
  Doku können es alle aktuellen Modelle außer codestral-mamba.
  - Was `strict` dort genau bewirkt, steht nicht da, ebenso wenig null-Felder, `anyOf` oder `maxItems`.
  - Ob das strict-Schema angenommen wird, zeigt erst die Probe. Sonst `schema loose` oder `schema json` (`json_object` gibt es,
    ohne Schema-Garantie).
  - https://docs.mistral.ai/capabilities/structured-output/custom_structured_output/
- **Modell `ministral-8b-2512`** (Ministral 3 8B, auf das auch `ministral-8b-latest` zeigt), 0,15 $ je Mio. Token rein und raus.
  Fest statt „latest“, damit sich das Modell nicht still ändert.
  https://docs.mistral.ai/models/model-cards/ministral-3-8b-25-12 · https://docs.mistral.ai/inference/pricing
- **Kosten je Frage** ≈ 2.500 × 0,15 $ + 300 × 0,15 $ je Mio. ≈ 0,00042 $. Einen Cache-Rabatt nennt Mistral nicht. Bei 400 Fragen
  am Tag sind das ≈ 0,17 $ pro Tag, ≈ 5 $ pro Monat.
- **Konto:** Der kostenlose Modus hat laut Doku keinen API-Zugang; Schlüssel brauchen eine aktivierte Abrechnung. Grenzen nennt
  Mistral nicht öffentlich; dein Konto zeigt sie unter Admin › API › Limits.
  https://docs.mistral.ai/admin/billing-usage/usage-limits
- **Training:** Für die API gibt es einen eigenen Schalter in der Admin-Konsole unter Privacy. Die Voreinstellung steht auf der
  Hilfe-Seite nicht klar: beim Einrichten ausschalten.
  https://help.mistral.ai/en/articles/455207-can-i-opt-out-of-my-input-or-output-data-being-used-for-training
- **Fehler:** Prüffehler kommen als 422 mit `{"detail":[…]}`, Schemafehler als 400 mit `{"object":"error","message",…}`. Der
  Dienst liest beide und macht daraus die Codes wie bei Groq.
- Berichte, dass Mistral Anfragen aus Cloudflare Workers oder ohne User-Agent sperrt, gibt es keine.

## Dürfen die Bedingungen das? (Weiterreichen an fremde Nutzer)

Frage: Darf der Schlüssel des Mod-Autors eine kostenlose Funktion für Spieler der Mod antreiben?

| Anbieter | Ergebnis | Wichtige Stellen | Quelle |
|---|---|---|---|
| **Groq** | **erlaubt mit Bedingungen** | §3.1: Dienste über eigene Anwendungen „to End Users“. §3.2: du haftest für deine Nutzer und darfst den Zugang zum Konto nicht „resell or lease“. §6.3(c): kein Weiterverkauf oder Unterlizenzieren ohne Zustimmung. §6.3: sind Minderjährige wahrscheinlich, bist du „solely responsible“ für die Einhaltung der Gesetze. §2: Kontoinhaber ab 18. Stand 22.06.2026. | https://console.groq.com/docs/legal/services-agreement |
| **Mistral** | **erlaubt mit Bedingungen** | §2.1: Lizenz „non-sublicensable (except to its End Users)“. §1.4/§2.2: du haftest für End User und gibst ihnen gleichwertige Regeln. §2.2(c): Minderjährige nur mit rechtlich ausreichender Einwilligung, keine Daten von Kindern unter 13. §2.2(h): keine API-Schlüssel weitergeben. API nur mit Pay-as-you-go. Stand 25.09.2026. | https://legal.mistral.ai/terms/commercial-terms-of-service |
| Google Gemini | **für dieses Publikum nicht erlaubt** (Lesart) | Ab 18; keine API-Clients, die sich an Minderjährige richten oder wahrscheinlich von ihnen genutzt werden. In EWR, Schweiz und UK nur bezahlte Dienste. Kostenlose Stufe: Eingaben werden zur Verbesserung genutzt. Stand 23.03.2026. | https://aistudio.google.com/docs/terms |
| OpenRouter | unklar | §5.1 erwähnt „your customers“; §7(4) verbietet „reselling API access to Models“. Ob ein kostenloser, enger Vermittler darunter fällt, sagen die Bedingungen nicht. | https://openrouter.ai/terms |
| Cerebras | erlaubt mit Bedingungen | Zugang für End User über eigene Integration erlaubt; kein Weiterverkauf. Keine dauerhafte kostenlose Stufe (einmalig 5 $). | https://www.cerebras.ai/terms-of-service |

**Cloudflare selbst:** §2.2.1(j) verbietet „a virtual private network or other similar proxy services“. Ein Vermittler mit
festem Format zu einem festen Modell ist kein VPN; „similar proxy services“ ist aber nicht genauer erklärt. Das Risiko ist
gering, aber nicht völlig geklärt. https://www.cloudflare.com/terms/

**Daten beim Anbieter:** Groq nutzt Ein- und Ausgaben nicht zum Training (§4.2 der Services Agreement). Mistral nutzt
API-Daten nicht zum Training (§4.2, außer bei Opt-in, Labs- und Preview-Modellen).

**Empfehlung:** Groq mit hinterlegter Zahlungsart, Modell `openai/gpt-oss-20b`. Minderjährige Spieler sind wahrscheinlich.
Die Einwilligung in der Mod sagt klar, was gesendet wird. Die Verantwortung für die Einhaltung bleibt beim Betreiber.

## Eigener Schlüssel (für Spieler)

Voreinstellungen in der Mod (Settings › Assistant › Own key), aus denselben Quellen:

| Anbieter | Adresse | Modell | Hinweis |
|---|---|---|---|
| Groq | `https://api.groq.com/openai/v1` | `openai/gpt-oss-20b` | strukturierte Ausgabe nur ohne Streaming (macht die Mod so); `reasoning_effort: low` |
| Mistral | `https://api.mistral.ai/v1` | `ministral-8b-latest` | Pay-as-you-go nötig |
| Gemini | `https://generativelanguage.googleapis.com/v1beta/openai` | `gemini-2.5-flash-lite` | kostenlose Stufe vorhanden, Eingaben werden dort zur Verbesserung genutzt; ab 18 |

Der Schlüssel liegt nur in `config/skyattribute/api-key.txt` und ist im Feld verdeckt. Die Mod nennt sich dabei mit dem
User-Agent `SkyAttribute-Mod/1.0` (siehe 403).

## Nicht getestet

Der Dienst läuft (29.11.2026) auf Groq Free mit dem Format loose; `cloudCheck` gegen den echten Dienst: 10 von 10 (Planer). Das 403 beim
ersten Ausrollen war ein im Konto gesperrtes Modell (siehe oben). Getestet sind die Prüf-Regeln (`cloud/test`, ohne Netz), die Probe gegen
nachgestellte Fehler des Anbieters und die Mod-Seite gegen nachgebaute Antworten (`ProviderTest`). Die Änderungen von 1.0.0-rc.4 und rc.5
(Feld `model` im Status, loose als Standard, Grund bei `json_validate_failed`) wirken erst nach dem nächsten Ausrollen. Mistral und Gemini
sind mit echtem Schlüssel nicht geprüft.
