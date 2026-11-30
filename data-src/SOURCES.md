# Quellen der Shard-Daten

Rohdateien, unverändert heruntergeladen am 2026-11-28. Nur als JSON gelesen (tools/build_data.py), nichts davon ausgeführt.

## NotEnoughUpdates-REPO (MIT, Lizenz: `neu-repo/LICENSE`)

- Adresse: https://github.com/NotEnoughUpdates/NotEnoughUpdates-REPO
- Branch master, Commit `7c85c1bc8a925a0cbbae5a9d6417cc15a3518b69` (2026-11-28T14:52:13Z)
- `constants/attribute_shards.json` → `neu-repo/attribute_shards.json`
- `items/<internalName>.json` für alle 325 Shards → `neu-repo/items/`

## SkyShards (MIT, Lizenz: `skyshards/LICENSE`, "Copyright (c) 2026 Campion")

- Adresse: https://github.com/Campionnn/SkyShards
- Branch master, Commit `37d4c92f36b57a8daf6924a00b8aeadc6b1d2150` (2026-11-03T00:10:55Z)
- `public/fusion-properties.json` → `skyshards/fusion-properties.json`
- `public/fusion-data.json` → `skyshards/fusion-data.json`
- `src/desc.json` → `skyshards/desc.json`
- `public/rates.json` → `skyshards/rates.json`

Hinweis: Die Fusion-Daten von SkyShards werden dort aus einer Seite des Hypixel-Wikis erzeugt (Wiki: CC BY-NC-SA 3.0).
Die Herkunft ist deshalb nicht ganz geklärt; der Nutzer hat entschieden, sie mit MIT-Lizenz und Quellenangabe zu bündeln.
Siehe docs/DATA.md.

## Erneuern

Commits oben anpassen, Dateien neu laden (gleiche Pfade), dann `python -I tools/build_data.py` ausführen.

## SkyHanni-REPO (MIT, Lizenz: `skyhanni-repo/LICENSE`, "Copyright (c) 2022 hannibal2") – seit Phase 12

- Adresse: https://github.com/SkyHanniStudios/SkyHanni-REPO
- Branch main, Commit `ba72c4f` (2026-11-27T07:52:21Z), heruntergeladen am 2026-11-29 (Freigabe des Nutzers in Phase 12)
- `constants/island_graphs/<INSEL>.json` (19 Inseln) → `skyhanni-repo/island_graphs/`
- Daraus: `python -I tools/build_places.py` → `assets/skyattribute/data/places.json.gz` (benannte Orte mit Koordinaten)
