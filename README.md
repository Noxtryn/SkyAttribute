# SkyAttribute

An attribute-shard companion for **Hypixel SkyBlock** – made for Ironman players, useful for everyone. Fabric, Minecraft 26.2,
client-side only.

SkyAttribute tells you what you need for a goal, where to get it, and brings you there: a line to the mobs you need, those
mobs outlined, a small HUD with what is left, and a helper at the Fusion Machine. It never uses the Bazaar or the Auction House
in its plans.

> **Comes inside [SkyGlass](https://github.com/Noxtryn/SkyGlass)** (since 30.11.2026, under Settings › AI Tools): one jar, with its own
> window, pictures and settings. This jar on its own works as well.

## What it does

- **Dashboard (K):** every attribute shard – what it gives at each level, where it is found, how it fuses.
- **Planner:** pick a goal ("max Hunter Fortune", "Newt to 10", "all Hunting attributes") and get the shards to collect, the
  places, and the fusion steps.
- **Guide (J):** a line in the world to the shards your plan still needs, walking or teleport ways; the mobs you need get an
  outline in your accent colour – only mobs you can see, only while you still need the shard.
- **HUD:** what to catch on this island, how many, roughly how long.
- **My Shards:** reads your Hunting Box, Attribute Menu, storage and the catch messages – per SkyBlock profile.
- **Hunter tools:** your Huntraps (where, full, the way to them), the David's Cloak milestones and shards per hour -- read from the game, nothing is clicked for you.
- **Fusion helper:** a panel next to the Fusion Machine with the next step and a guard against the wrong result.
- **SkyAttribute AI (English and German):** a chat in the right column – "I want to do slayers", "where do I find Glacite
  Walker", "max hunter fortune". The header shows who answers ("Online · GPT-OSS 20B", "Local · Qwen 3.5 4B" or
  "Offline · simple answers").
- **Simple mode** for new players (three steps, one next action), **Expert mode** for everything.

## Screenshots

| | |
|---|---|
| ![Home in simple mode](docs/images/home-simple.png) | ![Guide with a marked mob](docs/images/guide.png) |
| ![First start](docs/images/first-start.png) | ![Planner](docs/images/planner.png) |
| ![Fusion helper](docs/images/fusion.png) | ![Assistant consent](docs/images/assistant.png) |

## Install

1. Install [Fabric Loader](https://fabricmc.net/) 0.20.1+ for Minecraft 26.2 and the Fabric API.
2. Put `skyattribute-<version>.jar` into your `mods` folder (only one SkyAttribute jar).
3. Start the game, press **K**.

Requires Java 25.

## The assistant and AI

The assistant always works – with built-in rules, offline. It can also understand free sentences with a language model, in
this order:

1. **Your own Ollama** on your PC (Settings › Assistant › Advanced; `ollama pull qwen3.5:4b`).
2. **Your own key** for an OpenAI-compatible provider (Groq, Mistral, Gemini presets).
3. **Online model** (SkyAttribute Cloud): nothing to install. You are asked once; you can say no.

The header of the chat says which one answers right now and, for the online model, how many questions are left today. Without a
model the built-in rules answer ("simple answer" under the reply). The text of every answer – sentences, tables, buttons – comes
from the mod; the model only understands what you mean.

## Privacy, short

Nothing leaves your PC unless you allow the online model. Then only your sentence and a short context (open page, goal
names, skill and slayer levels) are sent – never your player name, UUID, server or inventory. The service stores only daily
counters. Full text: [PRIVACY.md](PRIVACY.md). Every connection the mod can make: [docs/NETWORK.md](docs/NETWORK.md).

## Fair play

SkyAttribute only shows and calculates. It never clicks by itself, never repeats a click, never moves or aims, and marks only
mobs you can see. The one helper key at the Fusion Machine makes exactly one normal click per key press. Details:
[docs/HYPIXEL-REGELN.md](docs/HYPIXEL-REGELN.md).

## FAQ

- **Does it use the Bazaar?** No. Plans only use catching, fusing and syphoning.
- **The HUD is empty.** Pin a goal in the Planner (or pick one at the first start) and go to an island where you collect for it.
- **The guide says "No known spot".** Not every shard has a mapped place yet; once you caught it somewhere, the mod
  remembers the spot.
- **The assistant answers simply.** No model is available; allow the online model or install Ollama.
- **Does it work outside Hypixel?** It does not break anything; reading menus and the HUD need SkyBlock.

## Licence

MIT. Bundled data from NotEnoughUpdates-REPO, SkyShards and SkyHanni-REPO (all MIT) – see [THIRD_PARTY.md](THIRD_PARTY.md).
