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
	private static final int ITEM_H = 28, ITEM_GAP = 2, HEAD_H = 18, DIVIDER_H = 9, APP = 18;
	private final List<NavItem> items = new ArrayList<>();
	private final IconButton toggle;
	private DashboardPage active;
	private boolean expanded;
	private final Object indicatorKey = new Object();
	/** Group headings (expanded) or dividers (narrow), worked out in layout: y and text. */
	private final List<Object[]> heads = new ArrayList<>();

	Sidebar(Consumer<DashboardPage> onSelect) {
		boolean expert = Settings.get().expertMode;
		for (DashboardPage p : DashboardPage.values()) {
			if (!p.inSidebar) continue;
			// Einfach-Modus: nur das Nötige (der Rest liegt hinter "Expert mode")
			if (!expert && p != DashboardPage.HOME && p != DashboardPage.SHARDS && p != DashboardPage.MY_SHARDS) continue;
			NavItem n = add(new NavItem(p, p.label, p.icon, p.group, p.tint));
			n.onClick(() -> onSelect.accept(p));
			items.add(n);
		}
		if (!expert) {
			NavItem a = add(new NavItem(null, "Assistant", Icon.SPARK, "Overview", 0xBF5AF2));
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
		int y = b.y() + Ui.S8;
		heads.clear();
		String group = null;
		for (NavItem n : items) {
			if (n.group != null && !n.group.equals(group)) {
				// a new group: its name (expanded) or a thin divider (narrow), like SkyGlass's settings
				if (expanded) {
					heads.add(new Object[] {y + (group == null ? 2 : 6), n.group.toUpperCase(java.util.Locale.ROOT)});
					y += HEAD_H + (group == null ? 0 : 4);
				} else if (group != null) {
					heads.add(new Object[] {y + DIVIDER_H / 2, null});
					y += DIVIDER_H;
				}
				group = n.group;
			}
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
		for (Object[] h : heads) {
			int hy = (int) h[0];
			if (h[1] == null) x.c.hline(b.x() + 12, hy, b.w() - 24, Palette.line());
			else x.c.text((String) h[1], b.x() + 12, hy + 3, Typo.Role.MUTED, Palette.text3());
		}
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
		final String group;
		final int tint;
		private String shown = "";

		NavItem(DashboardPage page, String label, Icon icon, String group, int tint) {
			this.page = page;
			this.label = label;
			this.icon = icon;
			this.group = group;
			this.tint = 0xFF000000 | tint;
		}

		@Override
		protected void layout() {
			shown = Typo.fit(label, b.w() - 6 - APP - Ui.S8 - 6, Typo.Role.BODY);
		}

		@Override
		public void render(Ctx x) {
			boolean isActive = page != null ? page == active : Settings.get().assistantOpen;
			float hot = hoverT(x);
			if (!isActive && hot > 0) x.c.round(b, Ui.R_CONTROL + 1, Argb.fade(Palette.hover(), hot * 1.5f));
			int col = isActive ? Palette.accentText() : Argb.mix(Palette.text2(), Palette.text1(), hot);
			// the app icon: a coloured squircle with the white symbol (redesign R3, like SkyGlass's settings)
			float ax = expanded ? b.x() + 6 : b.x() + (b.w() - APP) / 2f, ay = b.y() + (b.h() - APP) / 2f;
			if (page != null && AppIcons.index(page) >= 0) {
				AppIcons.draw(x.c, page, Math.round(ax) - 1, Math.round(ay) - 1, APP + 2);
			} else {
				x.c.round(ax, ay, APP, APP, 5, tint);
				x.c.icon(icon, ax + (APP - Ui.ICON) / 2f, ay + (APP - Ui.ICON) / 2f, 1, 0xFFFFFFFF);
			}
			if (expanded) {
				float t = x.motion.spring(this, 1f);
				x.c.pushAlpha(t);
				x.c.text(shown, (int) (ax + APP + Ui.S8), b.y() + (b.h() - Typo.capHeight(Typo.Role.BODY)) / 2, Typo.Role.BODY,
						isActive ? Palette.text1() : col);
				x.c.popAlpha();
			} else {
				x.motion.snap(this, 0f);
			}
		}
	}
}
