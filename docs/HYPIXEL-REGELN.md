# Hypixel-Regeln: was im Spiel etwas auslöst

Grundsatz: Die Mod zeigt und rechnet. Sie klickt nie von selbst, wiederholt keinen Klick, bewegt nicht, zielt nicht und schickt
keine Pakete außer denen, die Minecraft für eine Eingabe des Spielers ohnehin schickt. Geprüft im Code am 29.11.2026.

## Alles, was auf eine Taste oder einen Klick hin im Spiel wirkt

| Auslöser | Was passiert | Grenze im Code |
|---|---|---|
| Hilfstaste Fusion (Standard Leertaste, nur in einem **geprüften** Fusion-Menü) | genau ein normaler Slot-Klick auf den markierten Slot je Tastendruck | `FusionHelper`: ein `slotClicked` je Druck; Wiederholungen (Taste halten) lösen nichts aus; nie auf ein gesperrtes Ziel; im echten Menü erst, wenn sein Layout geprüft ist (bisher nur der Nachbau) |
| Klick auf ein falsches Ergebnis / Bestätigen am Ziel (Fusion-Menü) | der Klick wird **aufgehalten** (nicht ersetzt); Shift-Klick geht durch | `ClickGate`; abschaltbar in Settings › Fusion |
| Knopf „Open Hunting Box“ (Profile, erster Start) | schickt einmal `/huntingbox`, wie selbst getippt | ein Befehl je Klick |
| Taste J „Guide“ | Führung an/aus: nur Linie, Pfeil, Text | `GuideRuntime`: keine Bewegung, kein Zielen |
| Taste K | Dashboard auf/zu | nur Bildschirm |
| Fallen, Milestones, Shards pro Stunde (Phase 14) | die Mod **liest** die Chatzeile, das Hunting Toolkit (nur wenn du es öffnest), David's Cloak (nur wenn du sie öffnest) und den Tab; zeigt Zeilen im HUD, auf Profile und in „Next steps“ | `HuntApplier`, `TrapReader`: kein Klick, kein Befehl; `TrapWatch` liest nur Objekte in der Nähe; die Führung (J) zeigt den Weg zur vollen Falle, mehr nicht |
| Strg+Shift+A | Menü-Dump in eine Datei | nur lesen |
| `/skyattribute …` | Dashboard, Dump, Nachbauten, Selbsttest | Nachbauten und Selbsttest nur im Einzelspieler (Selbsttest schickt dort Test-Befehle) |

## Markierungen

- Mobs: Umriss nur für **sichtbare** Mobs (Sichtlinie vom Auge zur Mitte des Mobs, Blöcke verdecken) und mit Tiefe gezeichnet, also
  nie durch Wände; nur solange der Shard im Plan fehlt; abschaltbar (`GuideRuntime.visible`, `GuideRender`).
- Fusion-Menü: Rahmen und Abdunkeln über Slots, nur Zeichnen.

## Nicht gebaut

Kein Auto-Klicken, kein Halten-und-Wiederholen, keine Makros, kein Bewegen oder Drehen der Kamera, keine Pakete von sich aus,
keine Markierung durch Wände.
