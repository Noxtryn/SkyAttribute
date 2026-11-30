"""
Baut die Shard-Daten für SkyAttribute aus data-src/ (NEU-REPO und SkyShards, beide MIT).

Aufruf (aus dem Projektordner):   python -I tools/build_data.py
Schreibt nach src/main/resources/assets/skyattribute/data/:
  shards.json.gz   alle Shards (Index = Position), Effekte, Fundorte, Fusion-Eigenschaften, Level-Tabellen
  recipes.bin.gz   alle Rezepte als Indizes (Format siehe write_recipes)
  LICENSE-*.txt    Lizenztexte der Quellen
Bricht mit klarer Meldung ab, wenn eine Quelle ihr Format ändert.

Die Quelldateien sind fremde Daten: sie werden nur als JSON gelesen, nichts daraus wird ausgeführt.
"""
import gzip
import json
import os
import re
import struct
import sys
from collections import Counter, OrderedDict

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
SRC = os.path.join(ROOT, "data-src")
TOOLS = os.path.join(ROOT, "tools")
OUT = os.path.join(ROOT, "src", "main", "resources", "assets", "skyattribute", "data")

FORMAT_VERSION = 1
SOURCES = {
    "neu": {"name": "NotEnoughUpdates-REPO", "licence": "MIT", "url": "https://github.com/NotEnoughUpdates/NotEnoughUpdates-REPO",
            "commit": "7c85c1bc8a925a0cbbae5a9d6417cc15a3518b69", "date": "2026-11-28"},
    "skyshards": {"name": "SkyShards", "licence": "MIT", "url": "https://github.com/Campionnn/SkyShards",
                  "commit": "37d4c92f36b57a8daf6924a00b8aeadc6b1d2150", "date": "2026-11-03"},
}
RARITIES = ["COMMON", "UNCOMMON", "RARE", "EPIC", "LEGENDARY"]
CATEGORIES = ["FOREST", "WATER", "COMBAT"]
# Nötiges Hunting-Level zum Syphon (vom Planer vorgegeben)
SYPHON = {"COMMON": 0, "UNCOMMON": 5, "RARE": 10, "EPIC": 15, "LEGENDARY": 20}
# Erwartete Summe bis Level 10 (vom Planer vorgegeben, wird gegen die Quelle geprüft)
LEVEL_SUM = {"COMMON": 96, "UNCOMMON": 64, "RARE": 48, "EPIC": 32, "LEGENDARY": 24}

PUA = re.compile("[-]")
STAT_ICON = re.compile("[-☀-➿←-⇿✀-➿■-◿⬀-⯿]")


class FormatError(Exception):
    pass


def fail(msg):
    raise FormatError(msg)


def load(*parts):
    path = os.path.join(SRC, *parts)
    if not os.path.isfile(path):
        fail("Quelle fehlt: data-src/" + "/".join(parts))
    with open(path, encoding="utf-8") as f:
        return json.load(f)


def need(obj, key, typ, where):
    if not isinstance(obj, dict) or key not in obj:
        fail(f"{where}: Feld '{key}' fehlt (Format der Quelle geändert?)")
    v = obj[key]
    if typ is not None and not isinstance(v, typ):
        fail(f"{where}: Feld '{key}' hat Typ {type(v).__name__}, erwartet {typ}")
    return v


def clean(s):
    return PUA.sub("", s or "").strip()


# ---------------------------------------------------------------- Effekte

def parse_effects(tokens, where):
    """description-Tokens von SkyShards -> (Klartext, [Effekt])."""
    plain = []
    effects = []
    pending = []  # Text vor dem aktuellen Bereich
    cur = None
    after = []  # Tokens nach dem aktuellen Bereich

    def close():
        if cur is None:
            return
        stat, cond = None, []
        i = 0
        while i < len(after):
            t = after[i]
            txt = t.get("t", "")
            # Ein echter Stat hat ein Symbol davor (private Unicode-Zone oder z. B. ☯); sonst ist es nur farbiger Text
            if stat is None and txt.strip() and t.get("c", "gray") != "gray" and STAT_ICON.match(txt.lstrip()):
                color = t.get("c")
                parts = [txt]
                # mehrteilige Namen ("Pressure" + "Resistance"): folgende Stücke in derselben Farbe gehören dazu
                j = i + 1
                while j < len(after):
                    nt = after[j]
                    if nt.get("c") == color and nt.get("t", "").strip():
                        parts.append(nt["t"])
                        j += 1
                    elif not nt.get("t", "").strip() and j + 1 < len(after) and after[j + 1].get("c") == color and after[j + 1].get("t", "").strip():
                        parts.append(" ")
                        j += 1
                    else:
                        break
                # Symbole vor dem Stat-Namen weg
                stat = re.sub(r"\s+", " ", re.sub(r"^[^\w(]+", "", clean("".join(parts)))).rstrip(".").strip()
                i = j
                continue
            if stat is not None:
                cond.append(txt)
            i += 1
        condition = re.sub(r"\s+", " ", clean("".join(cond))).rstrip(".").strip()
        condition = re.sub(r"^(and|,)\s*$", "", condition).strip()
        # "Your Black Holes gain 1–10% Hunting Fortune": gilt für etwas anderes als den Spieler -> Satz (TEXT)
        if stat and re.match(r"^\s*Your\s", cur.get("_prefix", "")):
            stat = None
        cur.pop("_prefix", None)
        cur["stat"] = stat or ""
        cur["condition"] = condition
        cur["kind"] = "STAT" if stat else "TEXT"
        effects.append(cur)

    for t in tokens:
        if not isinstance(t, dict):
            fail(f"{where}: description-Token ist kein Objekt")
        if "range" in t:
            close()
            r = t["range"]
            if not (isinstance(r, list) and len(r) == 2):
                fail(f"{where}: range hat falsches Format")
            unit = t.get("unit", "")
            cur = {"l1": r[0], "l10": r[1], "unit": {"": "FLAT", "%": "PERCENT", "s": "SECONDS"}.get(unit)}
            cur["_prefix"] = clean("".join(pending))
            pending = []
            if cur["unit"] is None:
                fail(f"{where}: unbekannte Einheit '{unit}'")
            after = []
            plain.append(f"{fmt(r[0])}–{fmt(r[1])}{unit}")
        else:
            txt = t.get("t", "")
            plain.append(txt)
            pending.append(txt)
            if cur is not None:
                after.append(t)
    close()
    return clean(re.sub(r"\s+", " ", "".join(plain))), effects


def fmt(x):
    return str(int(x)) if float(x).is_integer() else str(x)


# ---------------------------------------------------------------- Fundorte

KIND_RULES = [  # (Regex auf die Zeile, Art) – erste passende gewinnt
    (r"^Fusing ", "FUSION"),
    (r"^Place Hunting Traps in ", "TRAP"),
    (r"^Charm ", "CHARM"),
    (r"^Catch with ", "HUNT"),
    (r"^Catch an? .* with a Critter Capsule", "HUNT"),
    (r"^Captured using ", "HUNT"),
    (r"^Hunted in ", "HUNT"),
    (r"^Floor Drop in ", "HUNT"),
    (r"^Play Hide and Seek ", "HUNT"),
    (r"^Caught by Fishing in ", "FISHING"),
    (r"^Caught using the Star Bait", "FISHING"),
    (r"^Found in .*Tree Gifts", "TREE_GIFT"),
    (r"^Lather Honeycomb on ", "TREE_GIFT"),
    (r"^Found in Honeyhives", "OTHER"),
    (r"^Purchased ", "SHOP"),
    (r"^Crafted using ", "CRAFTING"),
    (r"^Unlocked from .* Collection", "CRAFTING"),
    (r"^Obtained from (Master )?Catacombs", "DUNGEON"),
    (r"^Obtained from Kuudra", "BOSS"),
    (r"^Obtained from (the )?Inferno Demonlord", "BOSS"),
    (r"^Obtained from Arachne", "BOSS"),
    (r"^Dropped by ", "BOSS"),
    (r"^Obtained from Pandas", "HUNT"),
    (r"^Obtained by Tuning ", "OTHER"),
    (r"^Has a chance to drop when analyzing", "OTHER"),
]


def norm_line(line):
    s = clean(line)
    s = re.sub(r"^-\s*", "", s).strip()
    return s


def parse_source(line, shard_name, table):
    raw = norm_line(line)
    kind = None
    for rx, k in KIND_RULES:
        if re.search(rx, raw):
            kind = k
            break
    if kind is None:
        kind = "OTHER"
    src = {"kind": kind, "raw": raw}
    text = re.sub(r"\.\s*$", "", raw)
    text = re.sub(r"\s*\((Guaranteed Drop)\)\.?$", "", text)
    m = None
    loc = None
    mob = None
    if kind == "TRAP":
        m = re.match(r"Place Hunting Traps in (.+?)\.?(?:\s*\((.+?)\))?\.?$", raw)
        if m:
            loc = m.group(1).strip().rstrip(".")
            if m.group(2):
                src["note"] = m.group(2)
    elif kind == "CHARM":
        mob = re.sub(r"\s*\(.*$", "", text[len("Charm "):]).strip()
        if "Guaranteed Drop" in raw:
            src["note"] = "Guaranteed Drop"
    elif kind == "HUNT":
        if raw.startswith("Catch with "):
            src["tool"] = re.sub(r"^(a |an )", "", text[len("Catch with "):]).strip()
            mob = shard_name  # Annahme: man fängt das gleichnamige Tier
        elif "Critter Capsule" in raw:
            m = re.match(r"Catch an? (.+?) with a Critter Capsule in (?:the )?(.+)$", text)
            if m:
                mob, loc = m.group(1), m.group(2)
                src["tool"] = "Critter Capsule"
        elif raw.startswith("Captured using "):
            src["tool"] = re.sub(r"^(a |an )", "", text[len("Captured using "):])
        elif raw.startswith("Hunted in "):
            loc = re.sub(r"^the ", "", text[len("Hunted in "):])
            mob = shard_name
        elif raw.startswith("Floor Drop in "):
            loc = re.sub(r"^the ", "", text[len("Floor Drop in "):])
        elif raw.startswith("Obtained from Pandas"):
            mob = "Panda"
            loc = re.sub(r"^.* in (the )?", "", text)
        elif raw.startswith("Play Hide and Seek"):
            m = re.match(r"Play Hide and Seek with (.+?) in (?:the )?(.+)$", text)
            if m:
                mob, loc = m.group(1), m.group(2)
    elif kind == "FISHING":
        m = re.match(r"Caught by Fishing in (?:the )?(.+)$", text)
        if m:
            loc = m.group(1)
    elif kind == "TREE_GIFT":
        m = re.match(r"Found in (.+?) Tree Gifts", text) or re.match(r"Lather Honeycomb on (.+?) Trees?", text)
        if m:
            src["tree"] = m.group(1)
    elif kind == "SHOP":
        m = re.match(r"Purchased (?:in|from) (?:the )?(.+?)(?:'s)? Shop", text)
        if m:
            src["npc"] = m.group(1)
    elif kind == "DUNGEON":
        loc = "Catacombs"
        src["detail"] = re.sub(r"^Obtained from ", "", text)
    elif kind == "BOSS":
        mob = re.sub(r"^(Obtained from|Dropped by) (the )?", "", text)
        mob = re.sub(r" on The End$", "", mob)
        if text.endswith("on The End"):
            loc = "The End"
    if mob:
        mob = mob.strip().rstrip(".").strip()
    if loc:
        src["location"] = loc
    if mob:
        src["mob"] = mob
    # Insel bestimmen (erste Regel gewinnt): Ort, Tier (auch "A, B, or C"), NPC, Baum, Zeilen-Regel; sonst offen.
    # origin "assumed" = unsicher (in der Mod mit "?"), alles andere gilt als geprüft (Zeile, Planer, Wiki-Fakt).
    places, mobs = table["places"], table["mobs"]
    hit = None
    if loc and loc in places:
        hit = (places[loc], "place")
    if hit is None and mob:
        for alt in re.split(r",\s*(?:or\s+)?|\s+or\s+", mob):
            alt = alt.strip()
            for k, v in mobs.items():
                how_match = v.get("match", "exact")
                if alt == k or (how_match == "suffix" and alt.endswith(" " + k)) or (how_match == "prefix" and alt.startswith(k + " ")):
                    hit = (v, "mob")
                    break
            if hit:
                break
    if hit is None and src.get("npc") in table.get("npcs", {}):
        hit = (table["npcs"][src["npc"]], "npc")
    if hit is None and src.get("tree") in table.get("trees", {}):
        hit = (table["trees"][src["tree"]], "tree")
    if hit is None:
        for rule in table.get("lines", []):
            if re.search(rule["match"], raw):
                hit = (rule, "line")
                break
    if hit:
        entry, how = hit
        src["island"] = entry["island"]
        src["islandFrom"] = how
        src["islandOrigin"] = entry.get("origin", "assumed")
        src["islandVerified"] = entry.get("origin", "assumed") != "assumed"
        if entry.get("condition"):
            src["condition"] = entry["condition"]
        if entry.get("group"):
            src["activity"] = entry["group"].upper()
    # Aktivität (für den Playstyle), falls die Tabelle keine nennt
    if "activity" not in src:
        isl = src.get("island")
        if kind == "DUNGEON" or isl == "Catacombs":
            src["activity"] = "DUNGEON"
        elif isl == "Kuudra":
            src["activity"] = "KUUDRA"
        elif isl == "The Rift":
            src["activity"] = "RIFT"
        elif kind == "FISHING":
            src["activity"] = "FISHING"
        elif kind == "BOSS" and "Slayer" in raw:
            src["activity"] = "SLAYER"
    # Eine Zeile für mehrere Gegner auf verschiedenen Inseln (z. B. Slayer-Bosse): aufteilen
    if hit and hit[0].get("split"):
        out = []
        for part in hit[0]["split"]:
            s2 = dict(src)
            s2["mob"] = part["mob"]
            s2["island"] = part["island"]
            out.append(s2)
        return out
    return [src]


# ---------------------------------------------------------------- Bauen

def main():
    neu = load("neu-repo", "attribute_shards.json")
    props = load("skyshards", "fusion-properties.json")
    fdata = load("skyshards", "fusion-data.json")
    desc = load("skyshards", "desc.json")
    rates = load("skyshards", "rates.json")
    table = json.load(open(os.path.join(TOOLS, "locations.json"), encoding="utf-8"))
    overrides = json.load(open(os.path.join(TOOLS, "overrides.json"), encoding="utf-8"))

    levelling = need(neu, "attribute_levelling", dict, "attribute_shards.json")
    for r in RARITIES:
        lv = need(levelling, r, list, "attribute_levelling")
        if len(lv) != 10:
            fail(f"attribute_levelling.{r}: erwartet 10 Level, gefunden {len(lv)}")
        if sum(lv) != LEVEL_SUM[r]:
            fail(f"attribute_levelling.{r}: Summe {sum(lv)} statt {LEVEL_SUM[r]}")
    unconsumable = set(neu.get("unconsumable_attributes", []))
    attrs = need(neu, "attributes", list, "attribute_shards.json")
    recipes_src = need(fdata, "recipes", dict, "fusion-data.json")
    fshards = need(fdata, "shards", dict, "fusion-data.json")

    warnings = []
    missing_stat = []
    shards = []
    index = {}
    name_to_id = {}
    for i, a in enumerate(attrs):
        w = f"attributes[{i}]"
        sid = need(a, "shardId", str, w)
        if sid in index:
            fail(f"doppelte shardId {sid}")
        index[sid] = i
        name_to_id[need(a, "displayName", str, w)] = sid

    for i, a in enumerate(attrs):
        w = f"attributes[{i}]"
        sid = a["shardId"]
        name = a["displayName"]
        rarity = need(a, "rarity", str, w).upper()
        if rarity not in RARITIES:
            fail(f"{sid}: unbekannte Seltenheit {rarity}")
        cat = need(a, "alignment", str, w).upper()
        if cat not in CATEGORIES:
            fail(f"{sid}: unbekannte Kategorie {cat}")
        internal = need(a, "internalName", str, w)
        p = props.get(sid)
        if p is None:
            fail(f"fusion-properties.json: {sid} ({name}) fehlt")
        for key in ("name", "rarity", "category", "family", "input1", "input2", "synthesized", "chameleon",
                    "fuse_amount", "id_result", "chameleon_result"):
            need(p, key, None, f"fusion-properties[{sid}]")
        if p["name"] != name:
            warnings.append(f"{sid}: Name NEU '{name}' / SkyShards '{p['name']}'")
        if p["rarity"].upper() != rarity:
            fail(f"{sid}: Seltenheit NEU {rarity} / SkyShards {p['rarity']}")
        if p["category"].upper() != cat:
            warnings.append(f"{sid}: Kategorie NEU {cat} / SkyShards {p['category']}")
        fam_neu = list(a.get("family") or [])
        if sorted(fam_neu) != sorted(p["family"] or []):
            warnings.append(f"{sid}: Familie NEU {fam_neu} / SkyShards {p['family']} -> beide zusammen")
        # Vereinigung: NEU zuerst, dann was nur SkyShards kennt
        fam_neu = fam_neu + [f for f in (p["family"] or []) if f not in fam_neu]
        fs = fshards.get(sid) or {}
        skill = fs.get("type")
        d = desc.get(sid)
        if d is None:
            fail(f"desc.json: {sid} fehlt")
        text, effects = parse_effects(need(d, "description", list, f"desc[{sid}]"), f"desc[{sid}]")
        if sid in overrides.get("effects", {}):
            effects = [{k: v for k, v in e.items() if not k.startswith("_")} for e in overrides["effects"][sid]]
        for e in effects:
            e.setdefault("scaling", "LINEAR")
            if e["scaling"] == "LINEAR" and abs(e["l10"] - 10 * e["l1"]) > 1e-9:
                warnings.append(f"{sid}: Effekt '{e['stat']}' Level 10 = {e['l10']}, nicht 10 x {e['l1']}")
            if not e["stat"]:
                # Kein farbig markierter Stat: der Effekt ist ein Satz. Stat = Attribut-Name, Bedingung = ganzer Satz.
                e["stat"] = a["abilityName"]
                e["condition"] = text
                e["kind"] = "TEXT"
            if not e["stat"]:
                missing_stat.append(f"{sid} {name}: {text}")
        sources = [src for line in need(d, "how_to_hunt", list, f"desc[{sid}]") for src in parse_source(h_line(line), name, table)]
        for fix in overrides.get("sources", {}).get(sid, []):
            sources.append(fix)
        # Fundorte ohne Insel erben die Insel eines anderen Fundorts desselben Shards, wenn es genau eine gibt
        # (z. B. "Catch with Lasso" bei einem Tier, das aus Tree Gifts kommt). Annahme.
        known = {x["island"] for x in sources if x.get("island") and x["kind"] != "FUSION"}
        if len(known) == 1:
            only = next(iter(known))
            for x in sources:
                if x["kind"] != "FUSION" and not x.get("island"):
                    x.update({"island": only, "islandFrom": "shard", "islandOrigin": "assumed", "islandVerified": False})
        # Textur aus dem NEU-Item
        item_path = os.path.join("neu-repo", "items", internal + ".json")
        item = load(*item_path.split(os.sep))
        nbt = need(item, "nbttag", str, item_path)
        tex = re.search(r'Properties:\{textures:\[0:\{[^}]*?Value:"([A-Za-z0-9+/=]+)"', nbt)
        sig = re.search(r'Properties:\{textures:\[0:\{[^}]*?Signature:"([A-Za-z0-9+/=]+)"', nbt)
        uid = re.search(r'SkullOwner:\{Id:"([0-9a-f-]{36})"', nbt)
        model = re.search(r'ItemModel:"([a-z0-9_:./-]+)"', nbt)
        if tex and uid:
            texture = {"kind": "SKULL", "value": tex.group(1), "skullId": uid.group(1)}
            # Signatur wird nicht gebraucht (SkinManager akzeptiert unsignierte Texturen, warnt nur bei ungültigen) und kostet 175 KB
        elif model and model.group(1) != "minecraft:player_head":
            texture = {"kind": "ITEM", "model": model.group(1)}
        else:
            fail(f"{item_path}: weder Kopf-Textur noch Item-Modell gefunden (Format geändert?)")
        wiki = None
        if item.get("infoType") == "WIKI_URL" and item.get("info"):
            wiki = item["info"][0]
        attr_key = None
        m = re.search(r"attributes:\{([a-z0-9_]+):", nbt)
        if m:
            attr_key = m.group(1)
        else:
            warnings.append(f"{sid}: Attribut-Schlüssel nicht im NBT")
        def ref(nm):
            if nm in name_to_id:
                return index[name_to_id[nm]]
            warnings.append(f"{sid}: Verweis auf unbekannten Shard '{nm}'")
            return -1
        id_result = ref(p["id_result"]) if p["id_result"] else -1
        cham = [ref(n) for n in (p["chameleon_result"] or [])]
        rate = rates.get(sid)
        shards.append(OrderedDict([
            ("id", sid), ("name", name), ("bazaar", need(a, "bazaarName", str, w)), ("internal", internal),
            ("attrKey", attr_key), ("attrName", need(a, "abilityName", str, w)), ("rarity", rarity), ("category", cat),
            ("families", fam_neu), ("skill", skill), ("texture", texture), ("wiki", wiki),
            ("fuseAmount", int(p["fuse_amount"])), ("syphonable", a["bazaarName"] not in unconsumable),
            ("fusionObtainable", bool(p["synthesized"])), ("chameleon", bool(p["chameleon"])),
            ("idResult", id_result), ("chameleonResults", [c for c in cham if c >= 0]),
            ("input1", p["input1"] or ""), ("input2", p["input2"] or ""), ("recipeType", p.get("recipe_type")),
            ("effectText", text), ("effects", effects), ("sources", sources),
            ("rate", rate),
        ]))

    if missing_stat:
        fail("Effekt ohne Stat, bitte in tools/overrides.json ergänzen:\n  " + "\n  ".join(missing_stat))

    # Rezepte
    recipes = []  # (result, amount, a, b)
    for rid, by_amount in recipes_src.items():
        if rid not in index:
            fail(f"fusion-data.recipes: Ergebnis {rid} ist kein bekannter Shard")
        if not isinstance(by_amount, dict):
            fail(f"fusion-data.recipes[{rid}]: kein Objekt")
        for amount, pairs in by_amount.items():
            amt = int(amount)
            for pair in pairs:
                if not (isinstance(pair, list) and len(pair) == 2):
                    fail(f"fusion-data.recipes[{rid}][{amount}]: Paar hat falsches Format")
                x, y = pair
                if x not in index or y not in index:
                    fail(f"fusion-data.recipes[{rid}]: Eingabe {x}/{y} unbekannt")
                recipes.append((index[rid], amt, index[x], index[y]))
    recipes.sort()

    os.makedirs(OUT, exist_ok=True)
    doc = OrderedDict([
        ("format", FORMAT_VERSION), ("generated", today()), ("sources", SOURCES),
        ("levels", {r: levelling[r] for r in RARITIES}), ("syphon", SYPHON),
        ("regions", [{"name": k, "parent": v.get("parent"), "match": v["match"]} for k, v in table.get("regions", {}).items()]),
        ("shards", shards),
    ])
    raw = json.dumps(doc, ensure_ascii=False, separators=(",", ":")).encode("utf-8")
    write_gz(os.path.join(OUT, "shards.json.gz"), raw)
    rec_raw = write_recipes(recipes, len(shards))
    write_gz(os.path.join(OUT, "recipes.bin.gz"), rec_raw)
    for key, folder in (("NEU-REPO", "neu-repo"), ("SkyShards", "skyshards")):
        with open(os.path.join(SRC, folder, "LICENSE"), encoding="utf-8") as f:
            lic = f.read()
        with open(os.path.join(OUT, f"LICENSE-{key}.txt"), "w", encoding="utf-8", newline="\n") as f:
            f.write(lic)

    report(shards, recipes, warnings, raw, rec_raw)


def h_line(line):
    if not isinstance(line, list):
        fail("how_to_hunt: Zeile ist keine Liste")
    return "".join(t.get("t", "") for t in line)


def write_recipes(recipes, n):
    """
    Format (big endian):  "SKAR" | u16 Version | u16 Zahl Shards | u32 Zahl Rezepte |
    dann je Ergebnis-Shard r = 0..n-1:  u32 Zahl k | k mal ( u8 Menge | u16 Eingabe A | u16 Eingabe B ).
    """
    out = bytearray(b"SKAR")
    out += struct.pack(">HHI", FORMAT_VERSION, n, len(recipes))
    by = [[] for _ in range(n)]
    for r, amt, x, y in recipes:
        by[r].append((amt, x, y))
    for lst in by:
        out += struct.pack(">I", len(lst))
        for amt, x, y in lst:
            out += struct.pack(">BHH", amt, x, y)
    return bytes(out)


def write_gz(path, data):
    with open(path, "wb") as f:
        # mtime=0: gleiche Eingabe ergibt die gleiche Datei
        with gzip.GzipFile(filename="", mode="wb", fileobj=f, mtime=0, compresslevel=9) as g:
            g.write(data)


def today():
    import datetime
    return datetime.date.today().isoformat()


def report(shards, recipes, warnings, raw, rec_raw):
    print(f"Shards: {len(shards)}  " + ", ".join(f"{r}: {sum(1 for s in shards if s['rarity'] == r)}" for r in RARITIES))
    print(f"Rezepte (Eingabe-Paare): {len(recipes)}, Ergebnisse mit Rezept: {len(set(r[0] for r in recipes))}")
    stats = Counter(e["stat"] for s in shards for e in s["effects"])
    print(f"Stats: {len(stats)}")
    srcs = [src for s in shards for src in s["sources"] if src["kind"] != "FUSION"]
    with_island = [x for x in srcs if x.get("island")]
    print(f"Fundorte (ohne Fusion): {len(srcs)}, mit Insel: {len(with_island)}, ohne: {len(srcs) - len(with_island)}")
    only_fusion = [s["id"] for s in shards if s["sources"] and all(x["kind"] == "FUSION" for x in s["sources"])]
    print(f"Nur per Fusion: {len(only_fusion)}")
    print(f"Arten: {dict(Counter(x['kind'] for s in shards for x in s['sources']))}")
    for out in ("shards.json.gz", "recipes.bin.gz"):
        print(f"{out}: {os.path.getsize(os.path.join(OUT, out))} Bytes (roh {len(raw) if out.startswith('shards') else len(rec_raw)})")
    rep = os.path.join(ROOT, "build", "data-report.txt")
    os.makedirs(os.path.dirname(rep), exist_ok=True)
    with open(rep, "w", encoding="utf-8") as f:
        f.write("STATS\n" + "\n".join(f"{c:3d}  {k}" for k, c in sorted(stats.items())) + "\n\n")
        f.write("FUNDORTE OHNE INSEL\n")
        for s in shards:
            for x in s["sources"]:
                if x["kind"] != "FUSION" and not x.get("island"):
                    f.write(f"{s['id']:5s} {s['name']:24s} {x['kind']:9s} {x['raw']}\n")
        f.write("\nWARNUNGEN\n" + "\n".join(warnings) + "\n")
    print(f"Warnungen: {len(warnings)} (Details: build/data-report.txt)")


if __name__ == "__main__":
    sys.stdout.reconfigure(encoding="utf-8")
    sys.stderr.reconfigure(encoding="utf-8")
    try:
        main()
    except FormatError as e:
        print("FEHLER: " + str(e), file=sys.stderr)
        sys.exit(2)
