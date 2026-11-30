package dev.skyattribute.gui.page;

import dev.skyattribute.gui.DashboardPage;
import dev.skyattribute.ui.widget.Ctx;
import dev.skyattribute.ui.widget.EmptyState;

/** Platzhalter für Seiten, deren Inhalt in späteren Phasen kommt. */
public final class ComingSoonPage extends Page {
	private final DashboardPage page;
	private final EmptyState empty;

	public ComingSoonPage(Ctx ctx, DashboardPage page) {
		super(ctx);
		this.page = page;
		empty = add(new EmptyState(page.icon, page.label + " is on its way", text(page), null));
	}

	private static String text(DashboardPage p) {
		return switch (p) {
			case SHARDS -> "Every attribute shard with rarity, family, attribute, where to find it and how to fuse it.";
			case MY_SHARDS -> "Your shards per SkyBlock profile, and what you can do with them.";
			case PLANNER -> "Pick a goal and see the shards you need, where they live and the fusion tree. No Bazaar needed.";
			case FUSION -> "Fusion recipes and help at the Fusion Machine.";
			case HUD -> "Shards you still need for your goals, shown on the island where you find them.";
			case TOOLS -> "Small helpers for hunters.";
			default -> "Coming in a later phase.";
		};
	}

	@Override
	public String subtitle() {
		return "Coming soon";
	}

	@Override
	protected void layout() {
		empty.bounds(b);
		contentHeight = 0; // füllt genau das Hauptfenster
	}
}
