package dev.skyattribute.gui;

import dev.skyattribute.config.Settings;
import dev.skyattribute.ui.Argb;
import dev.skyattribute.ui.Icon;
import dev.skyattribute.ui.Palette;
import dev.skyattribute.ui.Rect;
import dev.skyattribute.ui.Typo;
import dev.skyattribute.ui.Ui;
import dev.skyattribute.ui.widget.Ctx;
import dev.skyattribute.ui.widget.IconButton;
import dev.skyattribute.ui.widget.Panel;
import dev.skyattribute.ui.widget.Pressable;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/** Seitenleiste: schmal nur Symbole (Name als Tooltip) oder ausgeklappt mit Namen. Aktive Seite mit gleitender Markierung. */
final class Sidebar extends Panel {
	private static final int ITEM_H = 30, ITEM_GAP = 4;
	private final List<NavItem> items = new ArrayList<>();
	private final IconButton toggle;
	private DashboardPage active;
	private boolean expanded;
	private final Object indicatorKey = new Object();

	Sidebar(Consumer<DashboardPage> onSelect) {
		boolean expert = Settings.get().expertMode;
		for (DashboardPage p : DashboardPage.values()) {
			if (!p.inSidebar) continue;
			// Einfach-Modus: nur das Nötige (der Rest liegt hinter "Expert mode")
			if (!expert && p != DashboardPage.HOME && p != DashboardPage.SHARDS && p != DashboardPage.MY_SHARDS) continue;
			NavItem n = add(new NavItem(p, p.label, p.icon));
			n.onClick(() -> onSelect.accept(p));
			items.add(n);
		}
		if (!expert) {
			NavItem a = add(new NavItem(null, "Assistant", Icon.SPARK));
			a.onClick(() -> {
				Settings.get().assistantOpen = !Settings.get().assistantOpen;
				Settings.changed();
			});
			items.add(a);
		}
		toggle = add(new IconButton(Icon.PANEL_LEFT, "Show labels"));
		toggle.onClick(() -> {
			Settings.get().sidebarExpanded = !Settings.get().sidebarExpanded;
			Settings.changed();
		});
	}

	void active(DashboardPage p) {
		active = p;
	}

	void expanded(boolean e) {
		expanded = e;
	}

	@Override
	protected void layout() {
		int y = b.y() + Ui.S12;
		for (NavItem n : items) {
			n.tooltip = expanded ? null : n.label;
			n.bounds(new Rect(b.x() + 6, y, b.w() - 12, ITEM_H));
			y += ITEM_H + ITEM_GAP;
		}
		toggle.tooltip = expanded ? "Hide labels" : "Show labels";
		toggle.bounds(new Rect(b.x() + (expanded ? 12 : (b.w() - Ui.CONTROL_H) / 2), b.bottom() - Ui.S12 - Ui.CONTROL_H, Ui.CONTROL_H, Ui.CONTROL_H));
		// Wenn das Fenster sehr niedrig ist, Einträge unter dem Knopf ausblenden
		for (NavItem n : items) n.visible = n.bounds().bottom() <= toggle.bounds().y() - 4;
	}

	@Override
	public void render(Ctx x) {
		x.c.rect(b, Palette.side());
		x.c.vline(b.right() - x.c.hair(), b.y(), b.h(), Palette.line());
		// gleitende Markierung der aktiven Seite
		NavItem act = null;
		for (NavItem n : items) if (n.page != null && n.page == active && n.visible) act = n;
		if (act != null) {
			float y = x.motion.spring(indicatorKey, act.bounds().y());
			Rect r = act.bounds();
			x.c.round(r.x(), y, r.w(), r.h(), Ui.R_CONTROL + 1, Palette.accentSoft());
			x.c.round(r.x(), y + 7, 2, r.h() - 14, 1, Palette.accent());
		}
		renderChildren(x);
	}

	/** Ein Eintrag der Seitenleiste. */
	private final class NavItem extends Pressable {
		final DashboardPage page;
		final String label;
		final Icon icon;
		private String shown = "";

		NavItem(DashboardPage page, String label, Icon icon) {
			this.page = page;
			this.label = label;
			this.icon = icon;
		}

		@Override
		protected void layout() {
			shown = Typo.fit(label, b.w() - 36, Typo.Role.BODY);
		}

		@Override
		public void render(Ctx x) {
			boolean isActive = page != null ? page == active : Settings.get().assistantOpen;
			float hot = hoverT(x);
			if (!isActive && hot > 0) x.c.round(b, Ui.R_CONTROL + 1, Argb.fade(Palette.hover(), hot * 1.5f));
			int col = isActive ? Palette.accentText() : Argb.mix(Palette.text2(), Palette.text1(), hot);
			float iconX = expanded ? b.x() + 10 : b.x() + (b.w() - Ui.ICON) / 2f;
			x.c.icon(icon, iconX, b.y() + (b.h() - Ui.ICON) / 2f, 1, col);
			if (expanded) {
				float t = x.motion.spring(this, 1f);
				x.c.pushAlpha(t);
				x.c.text(shown, b.x() + 10 + Ui.ICON + Ui.S8, b.y() + (b.h() - Typo.capHeight(Typo.Role.BODY)) / 2, Typo.Role.BODY,
						isActive ? Palette.text1() : col);
				x.c.popAlpha();
			} else {
				x.motion.snap(this, 0f);
			}
		}
	}
}
