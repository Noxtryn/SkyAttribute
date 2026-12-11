package dev.skyattribute.dump;

import dev.skyattribute.command.SkyAttributeCommands;
import dev.skyattribute.mixin.PlayerTabOverlayAccessor;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.PlayerTabOverlay;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.network.chat.Component;
import net.minecraft.world.scores.DisplaySlot;
import net.minecraft.world.scores.Objective;
import net.minecraft.world.scores.PlayerScoreEntry;
import net.minecraft.world.scores.PlayerTeam;
import net.minecraft.world.scores.Scoreboard;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** /skyattribute dump: Scoreboard (Seitenleiste) und Tab-Liste roh in eine Datei. */
public final class WorldDump {
	private WorldDump() {}

	public static String write(Minecraft mc) throws Exception {
		ClientPacketListener conn = mc.getConnection();
		if (conn == null || mc.level == null) {
			throw new IllegalStateException("nicht in einer Welt");
		}
		DumpFile out = new DumpFile("scoreboard + tab list", conn.registryAccess());
		out.line("dimension: " + mc.level.dimension().identifier());
		// #mc<26.4
		boolean serverHasAlias = conn.getCommands().getRoot().getChild(SkyAttributeCommands.ALIAS) != null;
		out.line("server command /" + SkyAttributeCommands.ALIAS + " known by server: " + (serverHasAlias ? "YES (conflict!)" : "no"));
		// #end
		//#mc26.4 out.line("server commands: not asked, this Minecraft keeps them to itself");
		out.blank();

		scoreboard(out, mc.level.getScoreboard());
		tabList(out, mc, conn);

		String island = sidebarTitle(mc.level.getScoreboard());
		return out.write("world", island);
	}

	private static void scoreboard(DumpFile out, Scoreboard sb) {
		out.line("=== SCOREBOARD");
		Objective side = sb.getDisplayObjective(DisplaySlot.SIDEBAR);
		if (side == null) {
			out.line("no sidebar objective");
		} else {
			out.line("objective: " + side.getName());
			out.component("", "title", side.getDisplayName());
			List<PlayerScoreEntry> entries = new ArrayList<>(sb.listPlayerScores(side));
			entries.removeIf(PlayerScoreEntry::isHidden);
			entries.sort(Comparator.comparingInt(PlayerScoreEntry::value).reversed()
					.thenComparing(PlayerScoreEntry::owner, String.CASE_INSENSITIVE_ORDER));
			out.line("lines: " + entries.size());
			int i = 0;
			for (PlayerScoreEntry e : entries) {
				PlayerTeam team = sb.getPlayersTeam(e.owner());
				Component name = e.display() != null ? e.display() : Component.literal(e.owner());
				Component shown = PlayerTeam.formatNameForTeam(team, name);
				out.line(String.format("-- line %02d  score=%d  owner=%s  team=%s", i++, e.value(),
						TextFormat.visible(e.owner()), team != null ? TextFormat.visible(team.getName()) : "-"));
				out.component("   ", "line", shown);
			}
		}
		out.blank();
		out.line("all objectives:");
		for (Objective o : sb.getObjectives()) {
			StringBuilder slots = new StringBuilder();
			for (DisplaySlot slot : DisplaySlot.values()) {
				if (sb.getDisplayObjective(slot) == o) slots.append(' ').append(slot.getSerializedName());
			}
			out.line("  " + TextFormat.visible(o.getName()) + " [" + slots.toString().trim() + "] "
					+ TextFormat.visible(TextFormat.legacy(o.getDisplayName())));
		}
		out.blank();
	}

	private static void tabList(DumpFile out, Minecraft mc, ClientPacketListener conn) {
		out.line("=== TAB LIST");
		PlayerTabOverlay tab = mc.gui.hud.getTabList();
		PlayerTabOverlayAccessor acc = (PlayerTabOverlayAccessor) tab;
		out.component("", "header", acc.skyattribute$getHeader());
		out.component("", "footer", acc.skyattribute$getFooter());
		out.blank();

		// Eigene Sortierung, angelehnt an die Anzeige: Tab-Reihenfolge, Team, Name.
		List<PlayerInfo> infos = new ArrayList<>(conn.getListedOnlinePlayers());
		infos.sort(Comparator.comparingInt((PlayerInfo p) -> -p.getTabListOrder())
				.thenComparing(p -> p.getTeam() != null ? p.getTeam().getName() : "")
				.thenComparing(p -> p.getProfile().name(), String.CASE_INSENSITIVE_ORDER));
		out.line("entries: " + infos.size());
		int i = 0;
		for (PlayerInfo p : infos) {
			out.line(String.format("-- entry %02d  profile=%s  team=%s  order=%d", i++,
					TextFormat.visible(p.getProfile().name()),
					p.getTeam() != null ? TextFormat.visible(p.getTeam().getName()) : "-",
					p.getTabListOrder()));
			out.component("   ", "shown", tab.getNameForDisplay(p));
		}
	}

	private static String sidebarTitle(Scoreboard sb) {
		Objective side = sb.getDisplayObjective(DisplaySlot.SIDEBAR);
		return side != null ? side.getDisplayName().getString() : "noscoreboard";
	}
}
