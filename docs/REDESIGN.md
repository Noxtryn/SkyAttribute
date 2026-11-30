# Redesign SkyForge + SkyAttribute (ab 30.11.2026)

> Kopie aus SkyForge/docs/REDESIGN.md (dort gepflegt).

Wunsch des Besitzers (30.11.2026, wörtlich): „passe skyforge und skyattribute komplett an und gestallte beide mods gleich und
übersichtlicher anderen ordnung des dashboard mache im selben stil wie skyglasss nur nun als richtiges dashboard und füge coole config
gui feature hinzu und mache das design auch gleich und wird automatisch verändert wenn ich die skyglass config bearbeite jede einstellung
für die mods sollen in skyglass gemacht werden auch design und automatisch implementiert werden mache das chat system übersichtlicher und
alles viel moderner außerdem erstelle dafür 1024x1024 pixel hoch auflösende icons und hochauflösende texturen und entferne die ki
settings für den user mit local alle nutzen jetzt den claude“

Diese Datei gilt für **beide** Mods (SkyAttribute hat eine Kopie mit Verweis hierher). Jede Runde wird in beiden Mods gleich gebaut.

## Leitlinien

- **Ein Aussehen für drei Mods:** dieselben Bausteine (`ui/`), derselbe Rahmen (Seitenleiste mit App-Icons, Kopfzeile mit Profil-Kreis),
  dieselben Farben wie SkyGlass. Ist SkyGlass installiert, kommen Akzent, Glasdichte, Effekte und Rundung **aus SkyGlass** und ändern
  sich sofort mit, wenn man dort etwas verstellt.
- **Einstellungen in SkyGlass:** Ist SkyGlass da, stehen alle Einstellungen der Mods in SkyGlass (AI Tools › SkyAttribute/SkyForge),
  im Stil von SkyGlass; das Zahnrad im Mod-Dashboard springt dorthin. Ohne SkyGlass behalten die Mods ihre eigene Einstellungsseite.
- **Nur Claude:** keine Wahl zwischen lokalem Modell, eigenem Schlüssel und Online. Ein Schalter „Claude“ (Einwilligung) – aus oder
  ohne Dienst antworten die Regeln.
- **Richtiges Dashboard:** Start ist eine Übersicht aus Kacheln (Widgets) mit dem Wichtigsten auf einen Blick, jede Kachel führt
  zur Seite dahinter. Weniger Seiten, klar gruppiert.
- **FPS zuerst:** Formen gebündelt (`ShapeBatch`), keine Arbeit pro Bild, die man cachen kann; Effekte nur bei „Voll“.

## Runden

| Runde | Inhalt | Stand |
|---|---|---|
| R1 | Nur noch Claude: lokale KI und eigener Schlüssel raus (Einstellungen, Weg, alte Configs werden auf Claude gesetzt) | ✔ 30.11. |
| R2 | Brücke zu SkyGlass: Aussehen live aus SkyGlass (`dev.skyglass.api.Look` per Reflection), Einstellungen als Fabric-Entrypoint `skyglass:settings` (SkyGlass-Seite baut die Haupt-Sitzung) | offen (Abstimmung) |
| R3 | Dashboard neu: Seitenleiste in Gruppen mit App-Icons wie SkyGlass, Profil-Kreis oben, Start = Kacheln (SkyForge: Forge-Slots, Heute, Ziele, Material; SkyAttribute: Jagd, Fusion, Ziele, Shards) | offen |
| R4 | Chat modern: Chat-Liste links (gespeicherte Chats), große Eingabe unten, Vorschlags-Chips, Blasen mit Zeit, Kopieren, Zitat | offen |
| R5 | Icons und Texturen: App-Icons und Logos als 1024 × 1024 Master (`tools/icons/icons.html` + Renderer), daraus scharfe Texturen fürs Spiel | offen |
| R6 | Config-Extras: Suche über alle Einstellungen, Vorschau beim Verstellen, Zurücksetzen je Eintrag (in SkyGlass bzw. eigener Seite) | offen |
