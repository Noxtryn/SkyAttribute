package dev.skyattribute.gui;

import dev.skyattribute.ui.Icon;

/** Seiten des Dashboards. Die ersten acht stehen in der Seitenleiste; Settings (Zahnrad) und Gallery (/skyattribute ui) nicht. */
public enum DashboardPage {
	HOME("Home", Icon.HOME, true, "Your next step and how far you are"),
	SHARDS("Shards", Icon.SHARD, true, "Every attribute shard: what it gives and where to get it"),
	MY_SHARDS("My Shards", Icon.BOX, true, "The shards you own and what you can do with them"),
	PROFILE("Profile", Icon.STAR, true, "What the mod read about your SkyBlock profile"),
	PLANNER("Planner", Icon.TARGET, true, "Your goals and the whole plan to reach them"),
	FUSION("Fusion", Icon.FUSION, true, "The fusions your plan needs, step by step"),
	HUD("HUD", Icon.HUD, true, "The small card in the game: what it shows and where"),
	TOOLS("Tools", Icon.TOOLS, true, "Extra helpers"),
	SETTINGS("Settings", Icon.GEAR, false, "Look, assistant, keys and more"),
	/** Einzelner Shard (Argument: Shard-ID); in der Seitenleiste ist dann "Shards" markiert. */
	SHARD("Shard", Icon.SHARD, false, "One shard in detail"),
	GALLERY("Gallery", Icon.GRID, false, "Every building block of the interface");

	public final String label;
	public final Icon icon;
	public final boolean inSidebar;
	/** "Wofür ist das": eine Zeile unter dem Titel (Einfach-Modus immer, sonst wenn die Seite keinen eigenen Untertitel hat). */
	public final String purpose;

	DashboardPage(String label, Icon icon, boolean inSidebar, String purpose) {
		this.label = label;
		this.icon = icon;
		this.inSidebar = inSidebar;
		this.purpose = purpose;
	}

	public static DashboardPage byName(String name) {
		for (DashboardPage p : values()) {
			if (p.name().equals(name)) return p;
		}
		return HOME;
	}
}
