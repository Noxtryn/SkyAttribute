# Vor der Veröffentlichung: Entscheidungen des Besitzers

Stand 29.11.2026: Der Besitzer hat alle neun Punkte bestätigt (über den Planer, „Nachtrag zu Phase 15“). Die Fragen stehen unverändert da,
darunter jeweils **Entschieden** und was daraus noch zu tun ist. Gründe und Folgen: docs/ENTSCHEIDUNGEN.md, Nr. 63–72.

**Nichts ist veröffentlicht, und es wird nichts veröffentlicht (kein Upload, kein Release, kein Repository, kein Push), bis der Besitzer es
ausdrücklich sagt.** Reihenfolge: erst spielt der Besitzer rc.3 selbst auf Hypixel, danach kommt 1.0.0 (Punkt 9).

1. **Online model mitliefern?** Dann zuerst den Dienst einrichten (docs/CLOUD-SETUP.md), `cloudCheck` laufen lassen und mit
   `gradlew build -PcloudUrl=<adresse>` bauen. Ohne Adresse fehlt der Schalter (Text: „Not available in this build“).
   **Entschieden: ja,** über die SkyAttribute Cloud auf **Groq Free** (gratis). Über der Tagesgrenze antworten die Regeln (so arbeitet die
   Mod schon). Doku und Werkzeuge sind auf Free umgestellt (29.11.2026, ENTSCHEIDUNGEN.md Nr. 63 und 72). *Noch zu tun (Besitzer):* den Dienst
   einrichten bzw. neu ausrollen (docs/CLOUD-SETUP.md), `cloudCheck`, Jar mit Adresse bauen.
2. **Budget und Grenzen:** Spend Limit bei Groq (z. B. 10 $/Monat), Tagesdeckel (Standard 400, passend zu den Grundgrenzen von Groq; anheben: docs/CLOUD-SETUP.md), je Installation 40, je
   Adresse 80.
   **Entschieden: kein Budget nötig; Grenzen 20 / 40 / 500** (je Installation / je Adresse / gesamt am Tag; Besitzer, 29.11.2026, vorher
   10 / 20 / 70). Mit dem Zwischenspeicher (gemessen 95 %) zählt eine Frage nur etwa 180 Token; auf Groq Free begrenzen dann 30 Anfragen je
   Minute und 1.000 am Tag. Die Werte sind im Dienst gespeichert (`status` bestätigt) und stehen als Standard im Code und in
   `cloud/wrangler.toml`. *Noch zu tun (Besitzer):* den ausgerollten Dienst neu ausrollen (Format loose, Modell im Status); die Grenzen
   brauchen das nicht. Ein Ausgabenlimit gibt es auf Free nicht und braucht es nicht.
3. **Minderjährige Spieler:** Groq und Mistral erlauben das Weiterreichen mit Bedingungen. Die Verantwortung bleibt beim
   Betreiber (docs/CLOUD.md). Willst du ein Mindestalter in die Einwilligung schreiben?
   **Entschieden: ja, ein Satz in der Einwilligung.** Zuerst Groqs Bedingungen lesen (am Original, mit Datum), dann einen Satz vorschlagen;
   den Wortlaut bestätigt der Besitzer.
   **Gelesen am 29.11.2026** (am Original): Groq Services Agreement („Last Modified: June 22, 2026“): der Kunde muss mindestens 18 sein
   (Abschnitt 2), darf die Dienste über seine App an End User geben (3.1), und ist die App an Minderjährige gerichtet oder wird sie
   wahrscheinlich von ihnen genutzt, trägt allein er die Verantwortung für die Gesetze dazu und für ihre Daten (6.3); die Präambel nennt die
   Dienste „not for consumer use“. Privacy Policy (gültig ab 12.11.2025): Groq richtet sich nicht an Kinder, keine wissentliche Erhebung
   unter 18. Acceptable Use Policy (gültig ab 15.10.2025): keine Altersregel. Einzelheiten: ENTSCHEIDUNGEN.md Nr. 96.
   **Vorschlag (Phase 15):** am Ende der Einwilligung „Unter 18? Frag vorher deine Eltern – oder wähle „Nur lokal“.“ (englisch: „Under 18?
   Ask a parent first – or choose “Local only”.“). Strenger: „Das Online-Modell ist erst ab 18. Bist du jünger, wähle „Nur lokal“.“
   *Noch zu tun (Besitzer):* Wortlaut bestätigen; dann baut ihn die Mod ein (eine Zeile in `Texts`, `consent.ask`). Keine Rechtsberatung.
4. **Name, Autor, Links:** `fabric.mod.json` hat als Autor „SkyAttribute“ und keine Links (Quellcode, Fehlermeldungen). Trag sie
   ein, sobald es ein öffentliches Repository gibt.
   **Entschieden: Autor Noxtryn, Repository Noxtryn/skyattribute.** Die Links kommen in `fabric.mod.json`, sobald das Repository existiert;
   bis dahin bleibt die Datei, wie sie ist. *Noch zu tun:* danach prüfen, wo der Autor sonst steht (LICENSE, THIRD_PARTY.md, README,
   docs/MODRINTH.md).
5. **Mod Menu:** erledigt (Eintrag gebaut, Mod Menu bleibt optional). Nur noch von Hand prüfen: Knopf in der Mod-Liste.
   **Entschieden: erledigt.**
6. **Lizenz der Fusionsliste:** Sie kommt aus SkyShards (MIT), dort aber aus einer Wiki-Seite (CC BY-NC-SA). Bleibt es bei deiner
   Entscheidung, sie mit Hinweis mitzuliefern?
   **Entschieden: ja, sie bleibt gebündelt, mit Quellenangabe** (wie in THIRD_PARTY.md, wo die Herkunft ehrlich steht).
7. **Echtes Fusion-Layout:** Erst veröffentlichen, wenn eine ganze Fusion im learn-Ordner liegt und die Markierung im echten Menü
   geprüft ist? Sonst zeigt das Panel dort nur Text (das ist sicher, aber weniger hilfreich).
   **Entschieden: nicht warten.** Das Panel zeigt im echten Menü vorerst Text; die Veröffentlichung hängt nicht an der echten Fusion
   (ENTSCHEIDUNGEN.md Nr. 8 bleibt).
8. **Plattform:** Modrinth (Texte in docs/MODRINTH.md), GitHub (docs/RELEASE.md), oder beides.
   **Entschieden: Modrinth und GitHub.**
9. **Version:** 1.0.0-rc.1 als Testversion an einige Spieler, oder gleich 1.0.0?
   **Entschieden: erst rc.3, vom Besitzer selbst auf Hypixel gespielt; danach 1.0.0.** Stand: 1.0.0-rc.2 ist gebaut und in Nebula(1)
   installiert; rc.3 ist die nächste Testversion.
