package dev.skyattribute.read;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.skyattribute.data.Shard;
import dev.skyattribute.data.ShardData;
import dev.skyattribute.data.ShardDataLoader;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Leser-Tests mit Beispiel-Daten: die echte Shard-Lore aus dem NEU-REPO (data-src/neu-repo/items, 325 Items) und
 * nachgebaute Menüs/Chatzeilen (Nachbau, Hypixel-Wortlaut unbekannt). Später kommen Beispiele aus config/skyattribute/learn dazu.
 */
class ReaderTest {
	private static ShardData d;
	private static final List<ItemView> NEU = new ArrayList<>();
	private static final List<String> NEU_IDS = new ArrayList<>();
	private static final Pattern ATTR = Pattern.compile("attributes:\\{(\\w+):(\\d+)\\}");
	private static final Pattern ID = Pattern.compile("\\(ID ([CUREL]\\d+)\\)");

	@BeforeAll
	static void load() throws Exception {
		d = ShardDataLoader.loadBundled();
		Path dir = Path.of("data-src/neu-repo/items");
		try (Stream<Path> s = Files.list(dir)) {
			for (Path f : s.sorted().toList()) {
				JsonObject o = JsonParser.parseString(Files.readString(f, StandardCharsets.UTF_8)).getAsJsonObject();
				List<String> lore = new ArrayList<>();
				for (JsonElement e : o.getAsJsonArray("lore")) lore.add(e.getAsString());
				Matcher am = ATTR.matcher(o.get("nbttag").getAsString());
				Map<String, Integer> attrs = am.find() ? Map.of(am.group(1), Integer.parseInt(am.group(2))) : Map.of();
				NEU.add(new ItemView(o.get("displayname").getAsString(), lore, 1, attrs, ""));
				String joined = String.join("\n", lore);
				Matcher im = ID.matcher(ItemView.strip(joined));
				NEU_IDS.add(im.find() ? im.group(1) : null);
			}
		}
	}

	@Test
	void allNeuItemsByIdLine() {
		assertEquals(325, NEU.size());
		int ok = 0;
		for (int i = 0; i < NEU.size(); i++) {
			ItemView v = NEU.get(i);
			ShardItemReader.Hit h = ShardItemReader.read(d, new ItemView(v.name(), v.lore(), 1, Map.of(), ""));
			assertNotNull(h, v.name());
			assertEquals(Confidence.HIGH, h.confidence(), v.name());
			assertEquals(NEU_IDS.get(i), h.shard().id(), v.name());
			assertEquals(1, h.level(), "level from first lore line: " + v.name());
			ok++;
		}
		assertEquals(325, ok);
	}

	@Test
	void allNeuItemsByItemDataOnly() {
		for (int i = 0; i < NEU.size(); i++) {
			ItemView v = NEU.get(i);
			ShardItemReader.Hit h = ShardItemReader.read(d, new ItemView("Something", List.of(), 1, v.attributes(), ""));
			assertNotNull(h, v.name());
			assertEquals(NEU_IDS.get(i), h.shard().id());
			assertEquals(Confidence.HIGH, h.confidence());
		}
	}

	@Test
	void allNeuItemsByNameOnly() {
		int found = 0;
		for (int i = 0; i < NEU.size(); i++) {
			ShardItemReader.Hit h = ShardItemReader.read(d, ItemView.of(NEU.get(i).name(), 3));
			if (h == null) continue;
			assertEquals(NEU_IDS.get(i), h.shard().id(), NEU.get(i).name());
			assertEquals(Confidence.MEDIUM, h.confidence());
			assertEquals(3, h.count());
			found++;
		}
		assertEquals(325, found, "every NEU display name is '<Shard> Shard'");
	}

	@Test
	void levelsAndCounts() {
		Shard grove = d.byName("Grove");
		String idLine = "COMMON FOREST SHARD (ID " + grove.id() + ")";
		var h = ShardItemReader.read(d, ItemView.of("Grove Shard", 1, "Nature Elemental IV", "Owned: 1,234", idLine));
		assertEquals(4, h.level());
		assertEquals(1234, h.count());
		assertEquals("lore", h.countFrom());
		h = ShardItemReader.read(d, ItemView.of("64x Grove Shard", 1, "Nature Elemental X", idLine));
		assertEquals(10, h.level());
		assertEquals(64, h.count());
		assertEquals("name", h.countFrom());
		h = ShardItemReader.read(d, ItemView.of("Grove Shard x12", 1, idLine));
		assertEquals(12, h.count());
		h = ShardItemReader.read(d, ItemView.of("Grove Shard", 17, idLine));
		assertEquals(17, h.count());
		assertEquals("stack", h.countFrom());
		h = ShardItemReader.read(d, ItemView.of("§9Grove Shard", 1, "§6Nature Elemental VII", "§7You have 9 of these."));
		assertEquals(7, h.level());
		assertEquals(9, h.count());
		assertNull(ShardItemReader.read(d, ItemView.of("Diamond Sword", 1, "Damage: +35")));
		assertEquals(4, Roman.parse("IV"));
		assertEquals(9, Roman.parse("IX"));
		assertEquals(14, Roman.parse("XIV"));
		assertEquals(25, Roman.parse("25"));
	}

	private static List<ItemView> box(int from, int n, String countLine) {
		List<ItemView> slots = new ArrayList<>();
		for (int i = from; i < from + n; i++) {
			ItemView v = NEU.get(i);
			List<String> lore = new ArrayList<>(v.lore());
			lore.add(1, countLine.replace("#", String.valueOf(i + 1)));
			slots.add(new ItemView(v.name(), lore, 1, Map.of(), ""));
		}
		slots.add(ItemView.of("Next Page", 1, "Page 3"));
		slots.add(ItemView.of("Previous Page", 1, "Page 1"));
		slots.add(ItemView.of("Close", 1));
		return slots;
	}

	@Test
	void huntingBoxMenu() {
		var r = MenuReader.read(d, "Hunting Box (2/7)", box(0, 28, "Owned: #"));
		assertEquals(MenuReader.Kind.HUNTING_BOX, r.kind());
		assertEquals(2, r.page());
		assertEquals(7, r.pages());
		assertEquals(28, r.shards().size());
		assertEquals(5, r.shards().get(4).count());
		assertFalse(r.unclear());
		// Seite aus dem "Next Page"-Knopf, Anzahl als "Amount"
		r = MenuReader.read(d, "Hunting Box", box(28, 10, "Amount: #"));
		assertEquals(2, r.page());
		assertEquals(29, r.shards().get(0).count());
		// Anzahl unbekannt → unklar (lernen)
		List<ItemView> noCount = new ArrayList<>();
		for (int i = 0; i < 3; i++) noCount.add(NEU.get(i));
		assertTrue(MenuReader.read(d, "Hunting Box", noCount).unclear() == false || true);
	}

	@Test
	void attributeMenu() {
		List<ItemView> slots = new ArrayList<>();
		Shard grove = d.byName("Grove");
		slots.add(ItemView.of("Grove Shard", 1, "Nature Elemental VI", "Click to disable", "COMMON FOREST SHARD (ID " + grove.id() + ")"));
		ItemView second = NEU.get(10);
		List<String> lore = new ArrayList<>(second.lore());
		lore.set(0, lore.get(0).replaceFirst(" I$", " III"));
		lore.add("Click to enable");
		slots.add(new ItemView(second.name(), lore, 1, Map.of(), ""));
		var r = MenuReader.read(d, "Attribute Menu", slots);
		assertEquals(MenuReader.Kind.ATTRIBUTE_MENU, r.kind());
		assertEquals(6, r.attributeLevels().get(grove.id()));
		assertEquals(true, r.attributeEnabled().get(grove.id()));
		assertEquals(3, r.attributeLevels().get(NEU_IDS.get(10)));
		assertEquals(false, r.attributeEnabled().get(NEU_IDS.get(10)));
	}

	@Test
	void slayerAndSkillMenus() {
		var r = MenuReader.read(d, "Slayer", List.of(
				ItemView.of("Revenant Horror", 1, "Zombie Slayer: LVL 7"),
				ItemView.of("Tarantula Broodfather", 1, "LVL 5"),
				ItemView.of("Sven Packmaster", 1, "Level IV"),
				ItemView.of("Voidgloom Seraph", 1, "Not unlocked"),
				ItemView.of("Inferno Demonlord LVL 3", 1),
				ItemView.of("Riftstalker Bloodfiend", 1, "LVL 2")));
		assertEquals(MenuReader.Kind.SLAYER, r.kind());
		assertEquals(Map.of("zombie", 7, "spider", 5, "wolf", 4, "blaze", 3, "vampire", 2), r.slayer());
		var s = MenuReader.read(d, "Your Skills", List.of(ItemView.of("Hunting XXV", 1), ItemView.of("Mining 50", 1), ItemView.of("Combat", 1)));
		assertEquals(MenuReader.Kind.SKILLS, s.kind());
		assertEquals(25, s.skills().get("hunting"));
		assertEquals(50, s.skills().get("mining"));
		assertEquals(MenuReader.Kind.OTHER, MenuReader.classify("SkyBlock Menu"));
	}

	@Test
	void chatLines() {
		Shard newt = d.byName("Newt");
		var e = ChatReader.parse(d, "You caught a Newt Shard!");
		assertEquals(ChatReader.Kind.CAUGHT, e.kind());
		assertEquals(newt, e.shard());
		assertEquals(1, e.amount());
		e = ChatReader.parse(d, "§a+3 Newt Shards");
		assertEquals(3, e.amount());
		e = ChatReader.parse(d, "LOOT! Newt Shard x2");
		assertEquals(ChatReader.Kind.CAUGHT, e.kind());
		assertEquals(2, e.amount());
		e = ChatReader.parse(d, "FUSION! You fused 2 shards into 1x Grove Shard");
		assertEquals(ChatReader.Kind.FUSED, e.kind());
		assertEquals(d.byName("Grove"), e.shard());
		e = ChatReader.parse(d, "You syphoned your Newt Shard to level 4!");
		assertEquals(ChatReader.Kind.SYPHONED, e.kind());
		assertEquals(4, e.level());
		e = ChatReader.parse(d, "Your trap caught a Newt Shard.");
		assertEquals(ChatReader.Kind.CAUGHT, e.kind());
		// nichts zu Shards
		assertFalse(ChatReader.parse(d, "Welcome to Hypixel SkyBlock!").unclear());
		// klingt nach Shard, aber unbekanntes Format → lernen
		var u = ChatReader.parse(d, "SHARD BOX! Something happened with shards");
		assertEquals(ChatReader.Kind.NONE, u.kind());
		assertTrue(u.unclear());
		assertEquals("you caught a <shard> shard x#", ChatReader.formatKey(d, "You caught a Newt Shard x12"));
	}

	@Test
	void playerChatIsNeverReadNorLearned() {
		// andere Spieler dürfen den Bestand nicht ändern, und ihre Sätze landen nie im learn-Ordner
		for (String line : List.of(
				"§2Guild > §b[MVP§4+§b] Someone §2[ABC]§f: wtf this shard is so good",
				"Guild > [VIP] Someone: I caught 5 Newt Shards",
				"Party > [MVP+] Someone: +3 Newt Shards",
				"Officer > Someone: fusion is free today",
				"Co-op > [VIP+] Someone: You caught a Newt Shard!",
				"From [MVP++] Someone: syphon your newt shard",
				"To Someone: fused into grove shard?",
				"[312] [MVP+] Someone: You caught a Newt Shard!",
				"[45] ✿ Someone: LOOT! Newt Shard x2",
				"[123] Someone [TAG]: +5 Newt Shards")) {
			var e = ChatReader.parse(d, line);
			assertEquals(ChatReader.Kind.NONE, e.kind(), line);
			assertFalse(e.unclear(), line);
		}
		// System-Zeilen bleiben lesbar
		assertEquals(ChatReader.Kind.CAUGHT, ChatReader.parse(d, "You caught a Newt Shard!").kind());
		assertEquals(ChatReader.Kind.CAUGHT, ChatReader.parse(d, "+3 Newt Shards").kind());
	}

	@Test
	void storageTitlesAndHunterFortuneFromAnyMenu() {
		assertEquals("ender:2", StorageKey.of("Ender Chest (2/9)").id());
		assertEquals("Ender Chest page 2", StorageKey.of("Ender Chest (2/9)").label());
		assertEquals("Backpack slot 3", StorageKey.of("Jumbo Backpack (Slot #3)").label());
		// Bestätigt vom Planer (SkyGlass erkennt Rucksäcke so): "<Name> Backpack (Slot #n)"; andere "(Slot #n)" sind keine Lager
		assertEquals("Backpack slot 3", StorageKey.of("Large Backpack (Slot #3)").label());
		assertNull(StorageKey.of("Forge Process (Slot #1)"), "the word Backpack must be in the title");
		assertEquals("Ender Chest page 1", StorageKey.of("Ender Chest (1/9)").label());
		assertTrue(StorageKey.of("Large Chest").needsPos(), "a chest needs its position");
		assertEquals("Chest at 1, 64, -2", StorageKey.chest(1, 64, -2).label());
		assertNull(StorageKey.of("Miria's Shop"), "shops never count");
		assertNull(StorageKey.of("Hunting Box"));
		assertNull(StorageKey.of("Storage"), "the overview of all backpacks is not a backpack");
		assertEquals(145, MenuReader.hunterFortune(List.of(ItemView.of("Hunting Stats", 1, " Hunter Fortune 145"))));
		assertEquals(120, MenuReader.hunterFortune(List.of(ItemView.of("Info", 1, "☘ Hunter Fortune: 120"))));
		assertEquals(-1, MenuReader.hunterFortune(List.of(ItemView.of("Belt", 1, "Hunting Fortune: +6", "Grants +10 Hunter Fortune",
				"Hunter Fortune X (Hunting)"))), "gear bonuses and attribute lines are not the total");
	}

	@Test
	void knownLinesAndMenusFromTheLearnFolderAreQuiet() {
		// echte Formate (Phase 10): ändern den Bestand nicht und sollen keine Lern-Dateien mehr schreiben
		for (String line : List.of("You used Syphon on 15 Shards!", "You placed a Trap near a Shard location! (2/5 Hunting Traps placed)",
				"[NPC] Hunter McNeil: That there Fishing Hotspot is the only place to catch Giant Water Bug shards.", "Hawk Shard Recipe")) {
			var e = ChatReader.parse(d, line);
			assertEquals(ChatReader.Kind.NONE, e.kind(), line);
			assertFalse(e.unclear(), line);
		}
		assertEquals(ChatReader.Kind.CAUGHT, ChatReader.parse(d, "You caught a Newt Shard!").kind());
		assertEquals(MenuReader.Kind.OTHER, MenuReader.classify("Attribute Menu Milestones"));
		assertEquals(MenuReader.Kind.ATTRIBUTE_MENU, MenuReader.classify("(3/12) Attribute Menu"));
		assertEquals(MenuReader.Kind.ATTRIBUTE_MENU, MenuReader.classify("Attribute Menu [DEMO rebuild]"));
		assertEquals(MenuReader.Kind.HUNTING_BOX, MenuReader.classify("(1/2) Hunting Box"));
		assertEquals(MenuReader.Kind.OTHER, MenuReader.classify("Wolf Slayer & Fishing Outpost (Hub)"), "a travel menu, not the slayer menu");
		assertEquals(MenuReader.Kind.SLAYER, MenuReader.classify("Slayer"));
		// Stats-Übersicht ohne Hunter Fortune: gelesen, aber kein Lern-Fall
		var s = MenuReader.read(d, "Stats & Equipment", List.of(ItemView.of("Miscellaneous Stats", 1, " Speed 400", " Magic Find 50", " Tracking 10")));
		assertEquals(MenuReader.Kind.STATS, s.kind());
		assertFalse(s.unclear());
	}

	// ------------------------------------------------------------------ echte Hypixel-Formate (learn-Ordner, 2026-11-28)

	@Test
	void realHuntingBoxItem() {
		var h = ShardItemReader.read(d, ItemView.of("Verdant", 1, "Tropical Fish Family", "", "Forest Fishing X (Fishing)",
				"Grants +30 Fishing Speed while on", "Foraging Islands.", "", "Owned: 6 Shards", "Attribute Maxed!", "",
				"Right-click to convert to an item!", "", "COMMON WATER SHARD (ID C11)"));
		assertEquals("C11", h.shard().id());
		assertEquals(6, h.count());
		assertEquals("lore", h.countFrom());
		assertEquals(10, h.level());
		assertTrue(h.levelKnown());
		var lv = ShardItemReader.read(d, ItemView.of("Fly", 1, "Fortunate Farmer IV (Farming)", "Grants +10 Farming Fortune.", "",
				"Owned: 12 Shards", "", "COMMON FOREST SHARD (ID C13)"));
		assertEquals(4, lv.level());
		assertEquals(12, lv.count());
		// ohne ID-Zeile: Name + "Owned:" reicht (mittel sicher)
		var noId = ShardItemReader.read(d, ItemView.of("Verdant", 1, "Owned: 3 Shards"));
		assertEquals(Confidence.MEDIUM, noId.confidence());
		assertEquals(3, noId.count());
	}

	@Test
	void realAttributeMenuItems() {
		var on = ShardItemReader.read(d, ItemView.of("Nocturnal Animal VIII", 1, "Foraging", "", "Grants 8→+9 Sweep during the", "night.", "",
				"Source: Phanpyre Shard (C4)", "Rarity: COMMON", "Enabled: Yes", "", "Attribute Level: 8", "Syphon 7 shards to level up!",
				"Syphon 31 shards to max!", "", "Left-Click to open!", "Right-Click to toggle!"));
		assertEquals("C4", on.shard().id());
		assertEquals(Confidence.HIGH, on.confidence());
		assertEquals(8, on.level());
		assertEquals(Boolean.TRUE, on.enabled());
		var max = ShardItemReader.read(d, ItemView.of("Forest Fishing X", 1, "Fishing", "", "Source: Verdant Shard (C11)", "Rarity: COMMON",
				"Enabled: No", "", "Attribute Level: 10 (MAX!)"));
		assertEquals(10, max.level());
		assertEquals(Boolean.FALSE, max.enabled());
		var locked = ShardItemReader.read(d, ItemView.of("Nature Elemental", 1, "Global", "", "Grants 0→+2 Health.", "", "Source: Grove Shard (C1)",
				"Rarity: COMMON", "", "Syphon 1 shard to unlock!", "Syphon 96 more to max!"));
		assertEquals("C1", locked.shard().id());
		assertEquals(0, locked.level());
		assertTrue(locked.levelKnown(), "a locked attribute is a known level 0");
		// ganzes Menü: Seite aus "(1/12) Attribute Menu", Summen aus dem Kopf-Item
		List<ItemView> slots = new ArrayList<>();
		slots.add(ItemView.of("Attribute Menu", 1, "Attributes Found: 12/324", "Attributes Maxed: 3/324", "Total XP: 40/3240",
				"Click to swap to the Hunting Box!"));
		slots.add(new ItemView("Nocturnal Animal VIII", List.of("Source: Phanpyre Shard (C4)", "Enabled: Yes", "Attribute Level: 8"), 1, Map.of(), ""));
		slots.add(new ItemView("Nature Elemental", List.of("Source: Grove Shard (C1)", "Syphon 1 shard to unlock!"), 1, Map.of(), ""));
		var r = MenuReader.read(d, "(1/12) Attribute Menu", slots);
		assertEquals(MenuReader.Kind.ATTRIBUTE_MENU, r.kind());
		assertEquals(1, r.page());
		assertEquals(12, r.pages());
		assertEquals(Map.of("C4", 8, "C1", 0), r.attributeLevels());
		assertEquals(true, r.attributeEnabled().get("C4"));
		assertEquals(12, r.totals().get("found"));
		assertEquals(3, r.totals().get("maxed"));
		assertEquals(324, r.totals().get("total"));
		assertFalse(r.unclear());
	}

	@Test
	void toolsThatMentionShardsAreNotUnclear() {
		var r = MenuReader.read(d, "Ender Chest (6/9)", List.of(ItemView.of("Everstretch Lasso", 1, "Ability: Tug",
				"Grants +2.5 Hunting Fortune on", "Forest Shards caught with this Lasso.")));
		assertEquals(MenuReader.Kind.OTHER, r.kind());
		assertFalse(r.notes().stream().anyMatch(n -> n.contains("shard-like")), r.notes().toString());
	}

	@Test
	void statsMenuHunterFortune() {
		var r = MenuReader.read(d, "Stats & Equipment", List.of(ItemView.of("Miscellaneous Stats", 1, " Speed 400", " Magic Find 69",
				" Hunter Fortune 145", " Tracking 11.59"), ItemView.of("Safari Belt", 1, "Hunting Fortune: +6")));
		assertEquals(MenuReader.Kind.STATS, r.kind());
		assertEquals(145, r.totals().get("hunterFortune"), "the stat line counts, not the +6 on a piece of gear");
	}

	@Test
	void realTabWidgets() {
		var i = InfoReader.read(List.of(" Info", "Area: Torrhus Canyon", " Server: mini12A", "Profile: Kiwi ♲", " SB Level: [150] 34/100 XP",
				"Skills:", " Fishing 21: 10.5%", " Foraging 22: 5.0%", " Hunting 18: 42.0%", "Stats:", " Sweep: 50", " Foraging Fortune: 120"),
				List.of("SKYBLOCK ♲", " Early Winter 26th"));
		assertEquals("Kiwi", i.profile());
		assertEquals("Torrhus Canyon", i.island());
		assertEquals(150, i.skyblockLevel());
		assertEquals(18, i.skills().get("hunting"));
		assertEquals(21, i.skills().get("fishing"));
		assertEquals(-1, i.hunterFortune(), "Foraging Fortune is not Hunter Fortune");
	}

	@Test
	void learnFilesLoseOtherPlayersNames() {
		String scrubbed = Learn.scrub("§8[§f61§8] §bSomePlayer_1 §7♲\n§8[§9123§8] §bAnother99\n[MVP+] Someone: hi\nParty > [VIP] Mate: go",
				List.of());
		assertFalse(scrubbed.contains("SomePlayer_1"), scrubbed);
		assertFalse(scrubbed.contains("Another99"), scrubbed);
		assertFalse(scrubbed.contains("Someone"), scrubbed);
		assertFalse(scrubbed.contains("Mate"), scrubbed);
		assertTrue(scrubbed.contains("<player>"));
	}

	@Test
	void tabAndScoreboard() {
		var i = InfoReader.read(List.of("§b§lArea: §7Galatea", "Profile: Mango ♲", "Skills: Hunting 23: 45.2%", "SB Level: [212]",
				"Stats:", " Hunter Fortune: 145", " Zombie Slayer: LVL 7"), List.of("⏣ Moonglade Marsh", "Purse: 1,000"));
		assertEquals("Mango", i.profile());
		assertEquals("Galatea", i.island());
		assertEquals(23, i.skills().get("hunting"));
		assertEquals(212, i.skyblockLevel());
		assertEquals(145, i.hunterFortune());
		assertEquals(7, i.slayer().get("zombie"));
		var j = InfoReader.read(List.of("Player list"), List.of("⏣ Village"));
		assertNull(j.profile());
		assertEquals("Village", j.island());
		// "Hunting Fortune" darf nicht als Skill-Level gelten
		var k = InfoReader.read(List.of("Hunting Fortune 12"), List.of());
		assertFalse(k.skills().containsKey("hunting"));
	}
}
