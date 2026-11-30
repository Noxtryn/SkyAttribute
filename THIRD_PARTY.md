# Third-party parts in SkyAttribute

SkyAttribute itself is MIT licensed (see `LICENSE`). It bundles data and a little code from these projects. Each licence text
ships next to the data in the jar (`assets/skyattribute/data/LICENSE-*.txt`).

| What | From | Licence | Where in the mod |
|---|---|---|---|
| Shard list, items, attribute texts | [NotEnoughUpdates-REPO](https://github.com/NotEnoughUpdates/NotEnoughUpdates-REPO), commit `7c85c1b` | MIT, © 2020 Moulberry | `data/shards.json.gz` |
| Fusion properties and recipes, descriptions, rates | [SkyShards](https://github.com/Campionnn/SkyShards), commit `37d4c92` | MIT, © 2026 Campion | `data/shards.json.gz`, `data/recipes.bin.gz` |
| Named places with coordinates (island maps) | [SkyHanni-REPO](https://github.com/SkyHanniStudios/SkyHanni-REPO), commit `ba72c4f` | MIT, © 2022 hannibal2 | `data/places.json.gz` |
| Path search, curve and line-of-sight code | SkyGlass (`dev.skyglass.nav`: Pathfinder, Curve, Sight) | MIT, same author as SkyAttribute | `dev.skyattribute.gui.guide` |

**Open origin, said honestly:** SkyShards builds its fusion list from a page of the Hypixel SkyBlock Wiki, whose texts are
CC BY-NC-SA 3.0. Only facts (names, numbers, which shards fuse into which) are used, no wiki texts; whether that list counts
as a derived work of the wiki is not fully settled. The mod author decided to bundle it with the MIT licence and this note.

Minecraft, Fabric Loader and Fabric API are not bundled (they are dependencies at runtime). [Mod Menu](https://github.com/TerraformersMC/ModMenu)
(MIT) is used only to compile the optional Mod Menu entry (`libs/modmenu-20.0.3.jar`); it is not bundled and not required.
