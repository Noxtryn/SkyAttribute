# SkyAttribute – Datenschutz / Privacy

## Deutsch

Der Assistent funktioniert ohne Internet: mit den lokalen Regeln oder mit deinem eigenen Ollama. Nur wenn du das Online-Modell erlaubst, schickt SkyAttribute Fragen an die SkyAttribute Cloud.

**Was gesendet wird** (nur mit Erlaubnis):
- dein Satz an den Assistenten (höchstens 300 Zeichen), je Frage einmal
- ein kurzer Kontext: offene Seite, Namen deiner Ziele, Skill- und Slayer-Level, Hunter Fortune (höchstens 600 Zeichen)
- eine zufällige Kennung dieser Installation (nicht mit dir oder deinem Konto verknüpft) und die Mod-Version
- einmal beim ersten Öffnen des Dashboards: eine Abfrage des Zustands (Kennung und Mod-Version, ohne Satz)

**Nie gesendet:** Spielername, UUID, Server, Inventar, Lern-Dateien, Schlüssel.

**Wohin:** an die SkyAttribute Cloud, einen kleinen Dienst des Mod-Autors bei Cloudflare. Er gibt deinen Satz und den Kontext an einen Anbieter eines Sprachmodells weiter (Standard seit 30.11.2026: Anthropic mit dem Modell Claude; früher Groq) und schickt nur einen Plan zurück. Der Anbieter sieht den Dienst, nicht deine Internet-Adresse; Cloudflare sieht sie wie bei jeder Website.

**Was gespeichert wird:** nur Tageszähler, wie viele Fragen eine Installation und eine Internet-Adresse heute gestellt haben. Die Adresse steht dort nur als Hash mit einem täglich wechselnden Zufallswert; Zufallswert und Zähler werden nach dem Tag (UTC) gelöscht. Keine Fragen, keine Antworten, keine Protokolle.

**Abschalten:** In der Karte „Nein, lokal bleiben“ wählen oder unter Settings › Assistant den Schalter „Online model“ ausschalten. Dann gibt es keine Verbindung mehr zum Dienst, und die lokalen Regeln (oder dein Ollama) antworten.

## English

The assistant works without the internet: with the local rules or with your own Ollama. Only if you allow the online model does SkyAttribute send questions to SkyAttribute Cloud.

**What is sent** (only with your permission):
- your sentence to the assistant (at most 300 characters), once per question
- a short context: open page, names of your goals, skill and slayer levels, Hunter Fortune (at most 600 characters)
- a random ID of this installation (not linked to you or your account) and the mod version
- once when you first open the dashboard: a status request (ID and mod version, no sentence)

**Never sent:** player name, UUID, server, inventory, learn files, keys.

**Where to:** to SkyAttribute Cloud, a small service run by the mod author on Cloudflare. It passes your sentence and the context to a language model provider (default since 30 Nov 2026: Anthropic with the Claude model; before: Groq) and only sends a plan back. The provider sees the service, not your internet address; Cloudflare sees it like with any website.

**What is stored:** only daily counters of how many questions an installation and an internet address asked today. The address is stored only as a hash with a random value that changes every day; the random value and the counters are deleted after the day (UTC). No questions, no answers, no logs.

**Turn it off:** choose "No, stay local" in the card, or switch off "Online model" in Settings › Assistant. Then there is no connection to the service at all, and the local rules (or your Ollama) answer.
