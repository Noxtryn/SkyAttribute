# Changelog

## Next

- **Also builds for Minecraft 26.4** (`gradlew build -Pmc=26.4`), from the same code as 26.2 and 26.3: what is called differently there is in `src/mc26.4/rules.txt`, the few other
  places carry a mark (`#mc26.4`, `#mc<26.4`; the marks are explained in `build.gradle`). Everything is as before, the fusion helper's key still clicks exactly the slot it shows. Tested without the game.

## 1.0.0-rc.14 (2026-11-30) - knows much more

- **SkyGlass AI can ask SkyAttribute** (inside SkyGlass): when you ask SkyGlass AI about shards, hunting or fusion, Claude asks
  SkyAttribute one sentence and gets its answer back - where a shard is found, the fusion path of a goal from what you own, which
  shards give a stat. A goal is only proposed there; you apply it in SkyGlass with "Apply in SkyAttribute" (and can undo it). The
  model can neither apply nor undo. The answer is worked out off the game's thread, like in the assistant panel.
- **No daily limit, a smarter AI:** the limit of questions a day is gone; free questions are answered by Claude Opus 5.5, which thinks
  them through (an answer can take up to about three minutes).
- **Asks the web for everything else:** a question that is no command for SkyAttribute - any item, any part of SkyBlock, also with typos
  ("wie bekomm ich terminatr") - goes to the same AI as SkyGlass AI: Claude searches the web thoroughly, reads the wiki pages and
  knows every SkyBlock item from Hypixel's own list. No more "I cannot help"; the sources stand under the answer.

## 1.0.0-rc.13 (2026-11-30) – settings: search, changed, reset

- Search settings: one search field at the top of the settings finds every setting of every tab by its name, its note, its page
  or its group ("hud", "title", "claude" …). The results are the real controls - they act at once, so you see the effect right away.
- "Changed": shows only what differs from the start. Each changed setting has a ↺ button back to the start, and "Reset all"
  (with a question first) puts every one of them back. Your plans and data are never touched.
- For SkyGlass: every setting it shows now also tells its start value, so SkyGlass can offer the same reset.

## 1.0.0-rc.12 (2026-11-30) – real app icons

- Every page has a real app icon now, drawn in SkyGlass's style (a rounded square with a colour gradient, a white symbol with a
  soft shadow and a fine gloss) - in the sidebar and on the home tiles. They are drawn in 1024 x 1024 (docs/brand/app-icons/) and
  come in two sharp sizes, so they stay crisp at every GUI scale.
- The logo comes in a third, larger size for high GUI scales, and the mod icon in the mod list is 512 x 512 now.

## 1.0.0-rc.11 (2026-11-30) – a modern chat

- Your chats: the clock at the top of the assistant lists your saved chats (title or first question, how long ago); one click opens
  one, and new messages go on in it.
- Wide chat: the corners button lets the chat take the whole room of the page, in a readable middle column; once more and the
  page is back.
- Every answer shows its time underneath, and a small copy button next to it copies the whole answer.

## 1.0.0-rc.10 (2026-11-30) – a real dashboard

- Home is a dashboard now: a row of tiles - Plan (how far, how many goals), Next (how many steps, the first), My Shards (kinds and total) and Traps (full ones). Every tile opens its page; below them the cards as before.
- The sidebar is grouped like SkyGlass's settings (Overview · Shards · Plan · More): every page has its own app icon, a coloured square with a white
  symbol; with labels shown, the group names stand above, narrow there is a thin line between the groups.
- The plan button at the top shows your own skin's face in a round frame (like SkyGlass).
- Settings changed in SkyGlass are saved once you stop moving a slider (not on every step).

## 1.0.0-rc.9 (2026-11-30) – one look with SkyGlass

- With SkyGlass installed, SkyAttribute takes its look from SkyGlass: accent colour, glass density and tint, and the effects level
  (Off / Minimal / Full). Change them in SkyGlass and SkyAttribute follows within a quarter of a second - dashboard and HUD card. The own
  look settings are hidden then (the page says where they are now).
- SkyAttribute's settings can be shown and changed inside SkyGlass (AI Tools › SkyAttribute), in SkyGlass's style; changes are saved at once.
  (The SkyGlass side comes with the next SkyGlass build.)
- Without SkyGlass nothing changes.

## 1.0.0-rc.8 (2026-11-30) – only Claude

- Everyone uses Claude now: the choice between a model on your PC, your own key and online is gone. One switch "Claude" (on = you
  allow the online questions); off or without the service, the rules answer as before. Old settings are moved to Claude by themselves.
- Start of the big redesign (both mods alike, in SkyGlass's style): plan in docs/REDESIGN.md.

## 1.0.0-rc.7 (2026-11-30)

- Every assistant chat is saved (`config/skyattribute/chats/`, one file per chat, the format SkyGlass and SkyForge share), so it
  survives a restart: the last chat comes back if it is from the last 24 hours. "New chat" starts a new file; the old one stays.
  Saved are your questions, the answers as text and the shard chips - not the buttons.
- SkyAttribute also comes inside SkyGlass (AI Tools) and opens from there; SkyGlass AI shows your SkyAttribute chats (read only).
- The SkyAttribute Cloud also answers free SkyBlock questions for SkyGlass AI (Claude with web search, its own limit of 20 a day per
  player, apart from the 50 assistant questions). Nothing changes for SkyAttribute itself.

## 1.0.0-rc.6 (2026-11-30)

### The online model is Claude now
- The SkyAttribute Cloud asks **Claude Sonnet 5.5** (the owner's choice, 30.11.2026) instead of Groq; the head of the chat shows
  "Online · Claude Sonnet 5.5". Daily limits 50 per installation, 100 per internet address, 2000 in all – shared with SkyForge, which
  uses the same service with its own instructions. Privacy text updated (Anthropic instead of Groq).
- The service needs to be deployed once by the owner (docs/CLOUD-SETUP.md, "Seit 30.11.2026").
- Faster answers: Claude answers without long thinking (the mod waits at most 8 s). The probe now times three steps (a short
  question, the plan without and with schema, the plan as players get it) and says which one fails. It found the cause: Anthropic
  refuses the plan schema as "too complex", so Claude now gets the JSON format from the instructions only (the mod checks every plan).

### Typed yes, no and undo (like SkyForge)
- When the assistant proposes a change, type **"ja" / "yes" / "mach das" / "übernehmen"** to apply it, **"nein" / "no" /
  "abbrechen"** to turn it down (its Apply button goes away, it says "Not applied."), and **"rückgängig" / "undo"** to undo the last
  applied change. "ok" and "passt" count as yes only while a change waits; otherwise they stay a thank-you.
- Only these short answers, whole – a sentence like "ja aber was kostet das" is still a question.

## 1.0.0-rc.5 (2026-11-29)

### Traps, as the game writes them (0.15)
- **HUNT line:** "HUNT - 4 of your Hunting Traps caught something!" now counts as 4 full traps – on the HUD ("Traps 5/5 · 4 full"), as
  "TRAP FULL", as the next step ("Collect 4 full traps") and on the Profile page. The line names no trap numbers, so the mod does not guess
  which ones; it reminds you that clicking that line in chat collects them. **The mod never clicks it.**
- **Tab widget "Shard Traps":** the real lines ("Trap 1: Empty") are read. A text the mod does not know no longer resets a full trap.
- **Collecting:** "You also picked up the trap …" counts one trap as collected.
- **Hunting Box lines:** "You sent 2 Piranha Shards to your Hunting Box." – when the same shards leave your inventory at that moment it is a
  move (your total stays the same); otherwise they are new, and with the pickup line they count as caught from a trap ("From traps" on the
  Profile page).
- Placing reads both "(1/5 Hunting Traps placed)" and "(1/5 traps placed)". `/skyattribute demo traps` shows all of this with the real lines.

### SkyAttribute Cloud (service, needs a new deployment)
- The answer format is "loose" by default (the strict format failed at Groq); the operator status shows "Provider: groq" again.
- `cloudCheck` passes at 8 of 10 sentences and no longer prints a fixed Groq price. The probe says whether a refused plan broke the schema or
  hit the length cap.
- Daily limits are now 20 online questions per player, 40 per internet address and 500 in total (set in the service on 2026-11-29, no new
  deployment needed). Most of each request now comes from Groq's cache, so a question counts only about 180 tokens, and Groq's free plan
  limits by requests (30 a minute, 1,000 a day). The probe works out from its own measurement what Groq carries and recommends the limits.

## 1.0.0-rc.4 (2026-11-29)

### SkyAttribute AI (0.16)
- The assistant column is now a chat: your question on the right, the answer on the left with a small AI icon.
- **Header:** the mod's icon, "SkyAttribute AI" and a status line with a dot – green "Online · GPT-OSS 20B", blue
  "Local · Qwen 3.5 4B" or grey "Offline · simple answers" – and how many online questions are left today. The online model's
  name comes from SkyAttribute Cloud (needs the updated service).
- While an answer is worked out: three pulsing dots, and the send button becomes stop. Answers type in word by word, fast; a
  click or Enter shows everything at once (Effects "Off": no typing, "Full": a soft fade on top).
- Tables and lists sit in a calm card and wrap instead of cutting words off ("Hunting (Pocket…" is gone). Shard chips and
  buttons (Apply, Undo, Open path) are round pills. The newest answer stays in view.
- Empty chat: a greeting and three suggestions. The assistant's own tips are one line ("3 tips") that folds open – nothing covers
  the conversation any more.
- The online model asks once, as its first message: only your sentence and a short context are sent, never your name or UUID.
  "Turn online on" or "Local only", and a privacy link. Never cut off, even on the smallest dashboard.
- Round input field; placeholder and suggestions in the language of the conversation ("Frag die KI…" / "Ask the AI…"). Enter
  sends, the up arrow brings back your last question. The rest of the dashboard stays English.
- The mod's sentences vary now (several phrasings per case, English and German). They still come from the mod – no second model
  call, so each question stays one request to the online model.
- Only a rules answer gets a small "simple answer" under it; the old "Model (cloud)" badge on every answer is gone.

## 1.0.0-rc.3 (2026-11-29)

- SkyAttribute Cloud runs on Groq's free plan: 10 online questions per player and day (20 per address, 70 in total), then the
  rules answer.
- "I have 40 newts and want max hunter fortune": when the online model forgets the "set stock" part, the mod adds it itself (it
  still waits for Apply).

## 1.0.0-rc.2 (2026-11-29)

### Hunter tools (0.14)
- **Traps:** the mod reads your Huntraps from the chat line, the Hunting Toolkit and the tab list ("Shard Traps"): where, since when, full.
  One line on the HUD on the island where they lie ("Traps 3/5 · 2 full"), a full trap is your next step on Home and in the simple mode,
  and **J** leads you to it. "TRAP FULL" as a title (off by default if SkyGlass is installed). Nothing is clicked, aimed or collected for you.
- **Milestones:** the seven David's Cloak milestones as the game shows them (next level, bar, "2,666 / 3,000" or "Max") on the Profile page.
- **Shards per hour:** this session's catches, active time and rate, per island, on the Profile page ("Reset") and in the detailed HUD.
- **Assistant:** "are my traps full", "how far am I with the milestones", "how many shards per hour" (English and German).
- The chat reader knows the game's capture lines (CAPTURE!, CHARM!, LOOT SHARE, "x2") and no longer reads the wrong name on them.
- `/skyattribute demo traps` and `/skyattribute demo cloak` (single player) show the readers with the real menu formats.

## 1.0.0-rc.1 (2026-11-29)

First release candidate. Everything below, checked in a development client; Hypixel-only parts are listed in `docs/ABSCHLUSS.md`.

### Guide (0.12)
- Press **J** to see the way to the shards your plan still needs: a line in the world, arrow and distance on the HUD.
- Walking ways (steps, jumps over gaps, ladders) or teleport ways (shortest line through open space).
- The mobs you need get an outline in your accent colour – only mobs you can see, only while you still need the shard.
- Known places from the SkyHanni island maps, and spots the mod learns where you caught a shard.
- "Show the way" on Home and on every gathering row in the Planner.

### Simple mode (0.12)
- New players start with a three-step start, a Home that shows one next action, a short sidebar and one settings page.
- "Expert mode" shows every page and setting as before; players who had the mod keep it on.

### AI without setup (0.13)
- The assistant can use SkyAttribute Cloud: no Ollama, no key. One consent card, one switch ("Online model").
- Only your sentence and a short context are sent; never your name, UUID, server or inventory (`PRIVACY.md`).
- The service can be paused, rate-limited and set to a minimum version without a new mod release.

### Fusion helper (0.11)
- Panel next to the Fusion Machine, next step, counts, target lock, wrong-result guard, one click per key press.
- The real menu layout is enabled once all its states are verified.

### Earlier
- 0.10 HUD · 0.9 local language model (Ollama) · 0.8 self-test, reading the profile · 0.7 assistant · 0.6 goal planner ·
  0.5 fusion calculator · 0.4 shard lexicon · 0.3 shard data · 0.2 design system · 0.1 foundation.

### Mod Menu
- The SkyAttribute entry in Mod Menu opens the dashboard; closing it returns to the mod list. Mod Menu stays optional.

### Fixes in this round
- Player chat (guild, party, private) is never read or learned.
- The assistant's plan steps follow the conversation language.
- Notices in the fusion panel no longer overlap the panel or the title.
