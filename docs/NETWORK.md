# Netzwerk: jede Verbindung, die SkyAttribute aufbauen kann

Geprüft im Code (29.11.2026): Verbindungen gibt es nur in `assistant/llm/HttpLlmClient.java` und
`assistant/llm/CloudClient.java` (java.net.http). Dazu kommen Befehle an den verbundenen Server, je Knopfdruck einen. Sonst gibt
es nirgends `HttpClient`, `URLConnection` oder `Socket`; Links öffnet nur der Knopf „Open wiki“ über Minecrafts Dialog. Den Test-Server im Selbsttest
(`com.sun.net.httpserver`) gibt es nur auf 127.0.0.1 und nur im Einzelspieler.

| # | Wohin | Wann | Was wird gesendet | Abschalten |
|---|---|---|---|---|
| 1 | Ollama auf diesem PC (Standard `http://localhost:11434`) | Öffnen des Dashboards (Zustand, höchstens 1×/min), jede Frage an den Assistenten im Modus Auto/Model, Knopf "Test", Entladen nach der Antwort | Frage, kurzer Kontext (offene Seite, Ziele, Bestand-Auszug), Anleitung | Advanced › Mode "Rules only"; ohne Ollama scheitert die Prüfung still |
| 2 | Eine andere Ollama-/OpenAI-Adresse, die der Spieler selbst einträgt | wie 1 | wie 1 | Adresse auf localhost; außerhalb des PCs erst nach einer Warnung |
| 3 | Anbieter für den eigenen Schlüssel (Groq, Mistral, Gemini oder eigene Adresse) | jede Frage, Knopf "Test" (`/models`) | Frage, Kontext, Anleitung; der Schlüssel nur in der Kopfzeile `Authorization` | Einwilligung zurücknehmen ("Stop sending") oder Schlüssel löschen |
| 4 | SkyAttribute Cloud (Adresse fest in der Jar; ohne Adresse gibt es den Weg nicht) | nur mit Erlaubnis ("Online model" an): einmal je Sitzung `GET /v1/status` beim Öffnen des Dashboards, dann je Frage ein `POST /v1/plan` | Status: Mod-Version und zufällige Installations-ID. Frage: Satz (≤300 Zeichen), Kontext (≤600), ID, Mod-Version. **Nie** Spielername, UUID, Server, Inventar, Lern-Dateien, Schlüssel | Karte "Nein, lokal bleiben" oder Schalter "Online model" aus: dann keine Verbindung |
| 5 | Der verbundene Minecraft-Server | nur auf Knopfdruck: "Open Hunting Box" (Profile, erster Start) schickt einmal `/huntingbox` | den Befehl, wie selbst getippt | Knopf nicht drücken |
| 6 | Hypixel-Wiki im Browser | nur auf Knopfdruck „Open wiki“ (Shard-Seite), über Minecrafts eigenen Link-Dialog (bestätigen) | die Wiki-Adresse des Shards | Knopf nicht drücken |
| 7 | Mojang-Texturserver (über Minecraft selbst) | Shard-Köpfe im Dashboard: Minecraft lädt die Kopf-Texturen wie bei jedem Spielerkopf | nur die Textur-Adresse aus den Shard-Daten | – (Teil von Minecraft) |

Nicht im Netz: Lern-Dateien, Dumps, Mitschnitte, Bestand, Pläne und Einstellungen bleiben unter `config/skyattribute/`.

## Prüfungen

- Spieler-Chat (Gilde, Party, Co-op, Privat, Allgemein) wird nie gelesen und nie gelernt (`ChatReader.PLAYER_CHAT`, Test
  `ReaderTest.playerChatIsNeverReadNorLearned`).
- Lern-Dateien: Namen der Spieler im Tab werden entfernt (`Learn.scrub`). Spieler-Chat landet dort nicht mehr.
- Der Schlüssel steht nur in `config/skyattribute/api-key.txt` (Test `ProviderTest.theKeyIsInNoFileButItsOwn`).
- Was an die Cloud geht, ist genau festgelegt (Test `ProviderTest.cloudGetsOnlyTheSentenceTheContextAndARandomId`, Selbsttest
  „Cloud: Allow“ prüft die Felder).
