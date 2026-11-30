"""Bekannte Orte für die Führung (Phase 12): aus den Insel-Karten des SkyHanni-REPO (MIT, data-src/skyhanni-repo) die
benannten Punkte (Gebiete, kleine Gebiete, NPCs, Sehenswertes, Mob-Gebiete, Tags wie "hideonleaf") mit Koordinaten.
Schreibt src/main/resources/assets/skyattribute/data/places.json.gz und druckt, für wie viele Shards eine Stelle bekannt ist.

Aufruf (Python immer mit -I, die Quelldaten sind fremde Daten und werden nur als JSON gelesen):
    python -I tools/build_places.py
"""
import gzip
import json
import os
import re

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
SRC = os.path.join(ROOT, "data-src", "skyhanni-repo", "island_graphs")
OUT = os.path.join(ROOT, "src", "main", "resources", "assets", "skyattribute", "data", "places.json.gz")
SHARDS = os.path.join(ROOT, "src", "main", "resources", "assets", "skyattribute", "data", "shards.json.gz")

# Dateiname -> Inselname wie in der Tab-Liste (so stehen die Inseln in unseren Fundort-Daten)
ISLANDS = {
    "BACKWATER_BAYOU": "Backwater Bayou", "CRIMSON_ISLE": "Crimson Isle", "CRYSTAL_HOLLOWS": "Crystal Hollows",
    "DEEP_CAVERNS": "Deep Caverns", "DUNGEON_HUB": "Dungeon Hub", "DWARVEN_MINES": "Dwarven Mines", "GALATEA": "Galatea",
    "GLACITE_TUNNELS": "Dwarven Mines", "GOLD_MINES": "Gold Mine", "HUB": "Hub", "LOTUS_ATOLL": "Lotus Atoll",
    "SAFARI": "Critter Safari", "SPIDER_DEN": "Spider's Den", "THE_END": "The End", "THE_FARMING_ISLANDS": "The Farming Islands",
    "THE_PARK": "The Park", "THE_RIFT": "The Rift", "TORRHUS_CANYON": "Torrhus Canyon", "WINTER": "Jerry's Workshop",
}
KEEP = {"area", "small_area", "npc", "poi", "grind_mobs", "warp", "mine_area"}
SKIP_NAMES = {"no_area", "coming soon", ""}


def norm(s):
    return re.sub(r"[^a-z0-9]+", " ", (s or "").lower().replace("'s", "s")).strip()


def main():
    places = {}  # island -> name -> {"tags": set, "pts": set}
    tagged = {}  # island -> tag -> pts (z. B. "hideonleaf": Stellen eines Mobs)
    for f in sorted(os.listdir(SRC)):
        if not f.endswith(".json"):
            continue
        island = ISLANDS.get(f[:-5])
        if island is None:
            continue
        with open(os.path.join(SRC, f), encoding="utf-8") as fh:
            graph = json.load(fh)
        for node in graph.values():
            try:
                x, y, z = (round(float(v)) for v in node["Position"].split(":"))
            except (KeyError, ValueError):
                continue
            tags = set(node.get("Tags") or [])
            name = (node.get("Name") or "").strip()
            for t in tags - KEEP - {"fairy_soul", "hoppity", "dev", "jump_pad", "tree_protection_order"}:
                tagged.setdefault(island, {}).setdefault(t, set()).add((x, y, z))
            if name.lower() in SKIP_NAMES or not (tags & KEEP):
                continue
            p = places.setdefault(island, {}).setdefault(name, {"tags": set(), "pts": set()})
            p["tags"] |= tags & KEEP
            p["pts"].add((x, y, z))
    out = {"source": "SkyHanni-REPO constants/island_graphs (MIT, data-src/skyhanni-repo/LICENSE)", "islands": {}}
    for island in sorted(places):
        entries = []
        for name in sorted(places[island]):
            p = places[island][name]
            pts = sorted(p["pts"])[:24]  # wenige Punkte je Ort reichen für "der nächste"
            entries.append({"name": name, "tags": sorted(p["tags"]), "pts": [list(v) for v in pts]})
        mobs = [{"name": t, "tags": ["mob_tag"], "pts": [list(v) for v in sorted(tagged[island][t])[:40]]}
                for t in sorted(tagged.get(island, {}))]
        out["islands"][island] = entries + mobs
    os.makedirs(os.path.dirname(OUT), exist_ok=True)
    with gzip.open(OUT, "wt", encoding="utf-8") as fh:
        json.dump(out, fh, separators=(",", ":"))

    # Abdeckung: für welche Shards ist eine Stelle aus den Karten bekannt? (Ort, NPC, Mob-Gebiet oder Mob-Tag auf der Insel)
    with gzip.open(SHARDS, "rt", encoding="utf-8") as fh:
        shards = json.load(fh)["shards"]
    known, unknown, place_kinds = [], [], {"HUNT", "TRAP", "FISHING", "CHARM", "SHOP", "TREE_GIFT", "BOSS"}
    for s in shards:
        hit = False
        relevant = [src for src in s.get("sources", []) if src.get("kind") in place_kinds and src.get("island")]
        for src in relevant:
            names = {norm(n): n for n in [e["name"] for e in out["islands"].get(src["island"], [])]}
            cand = [src.get("location"), src.get("npc"), src.get("mob"), s["name"]]
            for c in cand:
                for part in re.split(r",| or ", c or ""):
                    n = norm(part)
                    if n and (n in names or n.replace(" ", "") in names or any(n == k or (len(n) > 5 and n in k) for k in names)):
                        hit = True
        if not relevant:
            continue
        (known if hit else unknown).append(s["name"])
    print(f"islands {len(out['islands'])}, places {sum(len(v) for v in out['islands'].values())}")
    print(f"shards with a place source: {len(known) + len(unknown)}; known spot from the maps: {len(known)}; none: {len(unknown)}")
    print("none (first 30):", ", ".join(sorted(unknown)[:30]))


if __name__ == "__main__":
    main()
