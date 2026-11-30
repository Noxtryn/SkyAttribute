package dev.skyattribute.gui;

import dev.skyattribute.ui.Icon;

/**
 * The dashboard's pages, in the order of the sidebar. Those with a {@code group} stand in the sidebar under that heading (redesign R3:
 * Overview · Shards · Plan · More, like SkyGlass's settings), each with its app colour; Settings (gear), Shard and Gallery
 * (/skyattribute ui) have none.
 */
public enum DashboardPage {
	HOME("Home", Icon.HOME, "Overview", 0x0A84FF, "Your shards at a glance"),
	SHARDS("Shards", Icon.SHARD, "Shards", 0x5E5CE6, "Every attribute shard: what it gives and where to get it"),
	MY_SHARDS("My Shards", Icon.BOX, "Shards", 0x40C8E0, "The shards you own and what you can do with them"),
	PLANNER("Planner", Icon.TARGET, "Plan", 0xFF9F0A, "Your goals and the whole plan to reach them"),
	FUSION("Fusion", Icon.FUSION, "Plan", 0xBF5AF2, "The fusions your plan needs, step by step"),
	PROFILE("Profile", Icon.STAR, "More", 0xFFD60A, "What the mod read about your SkyBlock profile"),
	HUD("HUD", Icon.HUD, "More", 0x8E8E93, "The small card in the game: what it shows and where"),
	TOOLS("Tools", Icon.TOOLS, "More", 0x30D158, "Extra helpers"),
	SETTINGS("Settings", Icon.GEAR, null, 0x8E8E93, "Look, assistant, keys and more"),
	/** One shard (argument: shard ID); "Shards" is marked in the sidebar then. */
	SHARD("Shard", Icon.SHARD, null, 0x5E5CE6, "One shard in detail"),
	GALLERY("Gallery", Icon.GRID, null, 0x8E8E93, "Every building block of the interface");

	public final String label;
	public final Icon icon;
	public final boolean inSidebar;
	/** The sidebar heading, or null. */
	public final String group;
	/** The app colour (RGB) behind the white symbol. */
	public final int tint;
	/** "Wofür ist das": eine Zeile unter dem Titel (Einfach-Modus immer, sonst wenn die Seite keinen eigenen Untertitel hat). */
	public final String purpose;

	DashboardPage(String label, Icon icon, String group, int tint, String purpose) {
		this.label = label;
		this.icon = icon;
		this.group = group;
		this.inSidebar = group != null;
		this.tint = tint;
		this.purpose = purpose;
	}

	public static DashboardPage byName(String name) {
		for (DashboardPage p : values()) {
			if (p.name().equals(name)) return p;
		}
		return HOME;
	}
}
