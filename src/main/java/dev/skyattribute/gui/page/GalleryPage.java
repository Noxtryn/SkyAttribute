package dev.skyattribute.gui.page;

import dev.skyattribute.config.Settings;
import dev.skyattribute.data.Shard;
import dev.skyattribute.data.ShardData;
import dev.skyattribute.data.ShardDb;
import dev.skyattribute.gui.DashboardPage;
import dev.skyattribute.ui.Icon;
import dev.skyattribute.ui.Palette;
import dev.skyattribute.ui.Rect;
import dev.skyattribute.ui.Theme;
import dev.skyattribute.ui.Typo;
import dev.skyattribute.ui.Ui;
import dev.skyattribute.ui.overlay.DialogOverlay;
import dev.skyattribute.ui.overlay.MenuOverlay;
import dev.skyattribute.ui.overlay.Overlays;
import dev.skyattribute.ui.widget.Badge;
import dev.skyattribute.ui.widget.Button;
import dev.skyattribute.ui.widget.Card;
import dev.skyattribute.ui.widget.Ctx;
import dev.skyattribute.ui.widget.Dropdown;
import dev.skyattribute.ui.widget.EmptyState;
import dev.skyattribute.ui.widget.IconButton;
import dev.skyattribute.ui.widget.Label;
import dev.skyattribute.ui.widget.ListRow;
import dev.skyattribute.ui.widget.ProgressBar;
import dev.skyattribute.ui.widget.ScrollArea;
import dev.skyattribute.ui.widget.ShardIcon;
import dev.skyattribute.ui.widget.Segmented;
import dev.skyattribute.ui.widget.Slider;
import dev.skyattribute.ui.widget.Stepper;
import dev.skyattribute.ui.widget.Tabs;
import dev.skyattribute.ui.widget.TextField;
import dev.skyattribute.ui.widget.Toggle;
import dev.skyattribute.ui.widget.VirtualList;
import dev.skyattribute.ui.widget.Widget;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

/**
 * Galerie (/skyattribute ui): jeder Baustein in jedem Zustand, für Screenshots und spätere Prüfungen.
 * Zustände wie Hover oder Gedrückt werden über {@link Widget#forced} dauerhaft gezeigt.
 */
public final class GalleryPage extends Page {
	/** Ein Beispiel mit Beschriftung darunter. */
	private record Item(String caption, Widget widget, int w, int h) {}

	private record Section(String title, Card card, List<Item> items, List<Label> captions) {}

	private final List<Section> sections = new ArrayList<>();
	private final Segmented themeSwitch;

	public GalleryPage(Ctx ctx, Consumer<DashboardPage> navigate) {
		super(ctx);
		String[] names = new String[Theme.ALL.length];
		int sel = 0;
		for (int i = 0; i < Theme.ALL.length; i++) {
			names[i] = Theme.ALL[i].label();
			if (Theme.ALL[i].id().equals(Settings.get().theme)) sel = i;
		}
		themeSwitch = add(new Segmented(names, sel, i -> {
			Settings.get().theme = Theme.ALL[i].id();
			Settings.changed();
		}));
		buildSections();
	}

	@Override
	public String subtitle() {
		return "Every building block in every state";
	}

	private Section section(String title) {
		Card c = add(new Card(title));
		Section s = new Section(title, c, new ArrayList<>(), new ArrayList<>());
		sections.add(s);
		return s;
	}

	private void item(Section s, String caption, Widget w, int width, int height) {
		s.card.add(w);
		Label l = s.card.add(new Label(caption, Typo.Role.MUTED));
		s.items.add(new Item(caption, w, width, height));
		s.captions.add(l);
	}

	private static <T extends Widget> T forced(T w, Widget.Forced f) {
		w.forced = f;
		return w;
	}

	private static <T extends Widget> T disabled(T w) {
		w.enabled = false;
		return w;
	}

	private void buildSections() {
		// Knöpfe: vier Arten x vier Zustände
		Section buttons = section("Buttons");
		Button.Style[] styles = Button.Style.values();
		String[] styleNames = {"Filled", "Tinted", "Plain", "Danger"};
		for (int i = 0; i < styles.length; i++) {
			item(buttons, styleNames[i], new Button(styleNames[i], styles[i]), 76, Ui.CONTROL_H);
			item(buttons, "hover", forced(new Button(styleNames[i], styles[i]), Widget.Forced.HOVER), 76, Ui.CONTROL_H);
			item(buttons, "pressed", forced(new Button(styleNames[i], styles[i]), Widget.Forced.PRESSED), 76, Ui.CONTROL_H);
			item(buttons, "disabled", disabled(new Button(styleNames[i], styles[i])), 76, Ui.CONTROL_H);
		}
		item(buttons, "with icon", new Button("New profile", Button.Style.TINTED).icon(Icon.PLUS), 110, Ui.CONTROL_H);
		item(buttons, "focused", forced(new Button("Focused", Button.Style.PLAIN), Widget.Forced.FOCUSED), 76, Ui.CONTROL_H);

		Section icons = section("Icon buttons and symbols");
		item(icons, "normal", new IconButton(Icon.GEAR, "Settings"), Ui.CONTROL_H, Ui.CONTROL_H);
		item(icons, "hover", forced(new IconButton(Icon.SEARCH, "Search"), Widget.Forced.HOVER), Ui.CONTROL_H, Ui.CONTROL_H);
		IconButton act = new IconButton(Icon.PANEL_RIGHT, "Active");
		act.active = true;
		item(icons, "active", act, Ui.CONTROL_H, Ui.CONTROL_H);
		item(icons, "disabled", disabled(new IconButton(Icon.TOOLS, "Disabled")), Ui.CONTROL_H, Ui.CONTROL_H);
		Icon[] all = {Icon.HOME, Icon.SHARD, Icon.BOX, Icon.TARGET, Icon.FUSION, Icon.HUD, Icon.TOOLS, Icon.GEAR, Icon.SEARCH, Icon.CHECK,
				Icon.CROSS, Icon.INFO, Icon.WARNING, Icon.ERROR, Icon.CHEVRON_RIGHT, Icon.CHEVRON_LEFT, Icon.CHEVRON_DOWN, Icon.PLUS,
				Icon.MINUS, Icon.USER, Icon.CHAT, Icon.SPARK, Icon.PANEL_LEFT, Icon.PANEL_RIGHT, Icon.PALETTE, Icon.SLIDERS, Icon.GRID,
				Icon.PIN, Icon.STAR, Icon.SEND};
		item(icons, all.length + " symbols, tintable", new Painted((x, r) -> {
			for (int i = 0; i < all.length; i++) {
				int col = i % 3 == 0 ? Palette.accent() : (i % 3 == 1 ? Palette.text1() : Palette.text2());
				x.c.icon(all[i], r.x() + i * 14, r.y() + (r.h() - 9) / 2f, 1, col);
			}
		}), all.length * 14, Ui.CONTROL_H);

		Section switches = section("Switches, segments, dropdown");
		item(switches, "off", new Toggle(false, v -> {}), Ui.SWITCH_W, Ui.SWITCH_H);
		item(switches, "on", new Toggle(true, v -> {}), Ui.SWITCH_W, Ui.SWITCH_H);
		item(switches, "hover", forced(new Toggle(false, v -> {}), Widget.Forced.HOVER), Ui.SWITCH_W, Ui.SWITCH_H);
		item(switches, "disabled", disabled(new Toggle(true, v -> {})), Ui.SWITCH_W, Ui.SWITCH_H);
		item(switches, "segments", new Segmented(new String[] {"Day", "Week", "All"}, 0, i -> {}), 150, Ui.CONTROL_H);
		item(switches, "hover", forced(new Segmented(new String[] {"Off", "Minimal", "Full"}, 1, i -> {}), Widget.Forced.HOVER), 170, Ui.CONTROL_H);
		item(switches, "disabled", disabled(new Segmented(new String[] {"A", "B"}, 1, i -> {})), 90, Ui.CONTROL_H);
		item(switches, "dropdown", new Dropdown(new String[] {"Rarity", "Name", "Island", "Family"}, 0, i -> {}), 110, Ui.CONTROL_H);
		item(switches, "hover", forced(new Dropdown(new String[] {"Name"}, 0, i -> {}), Widget.Forced.HOVER), 110, Ui.CONTROL_H);
		item(switches, "disabled", disabled(new Dropdown(new String[] {"Island"}, 0, i -> {})), 110, Ui.CONTROL_H);
		List<MenuOverlay.Item> menuItems = List.of(
				MenuOverlay.Item.of("Rarity", null, true, null), MenuOverlay.Item.of("Name", null, false, null),
				MenuOverlay.Item.of("Island", Icon.PIN, false, null), MenuOverlay.Item.separator(),
				MenuOverlay.Item.action("New profile", Icon.PLUS, null));
		MenuOverlay[] menu = new MenuOverlay[1];
		item(switches, "open menu", new Painted((x, r) -> {
			if (menu[0] != null) menu[0].render(x);
		}, r -> menu[0] = MenuOverlay.preview(r, menuItems, 1)), 130, 110);

		Section values = section("Slider, stepper, progress");
		item(values, "slider", new Slider(0, 100, 1, 30, v -> {}), 150, Ui.CONTROL_H);
		item(values, "focused", forced(new Slider(0, 1, 0, 0.7, v -> {}), Widget.Forced.FOCUSED), 150, Ui.CONTROL_H);
		item(values, "disabled", disabled(new Slider(0, 1, 0, 0.5, v -> {})), 150, Ui.CONTROL_H);
		item(values, "stepper", new Stepper(0, 10, 3, v -> {}), 76, Ui.CONTROL_H);
		item(values, "at minimum", new Stepper(0, 10, 0, v -> {}), 76, Ui.CONTROL_H);
		item(values, "disabled", disabled(new Stepper(0, 10, 5, v -> {})), 76, Ui.CONTROL_H);
		item(values, "0 %", new ProgressBar(0f), 120, ProgressBar.H);
		item(values, "40 %", new ProgressBar(0.4f), 120, ProgressBar.H);
		item(values, "100 %", new ProgressBar(1f, () -> Palette.Status.SUCCESS.color()), 120, ProgressBar.H);
		item(values, "legendary", new ProgressBar(0.75f, Palette.Rarity.LEGENDARY::color), 120, ProgressBar.H);

		Section fields = section("Text fields");
		item(fields, "empty", new TextField("Shard name"), 140, Ui.CONTROL_H);
		TextField filled = new TextField("Shard name");
		filled.value("Mossling");
		item(fields, "filled", filled, 140, Ui.CONTROL_H);
		TextField foc = new TextField("Shard name");
		foc.value("Focused field");
		item(fields, "focused (look)", forced(foc, Widget.Forced.FOCUSED), 140, Ui.CONTROL_H);
		item(fields, "disabled", disabled(new TextField("Disabled")), 140, Ui.CONTROL_H);
		item(fields, "search", TextField.search("Search shards…"), 160, Ui.CONTROL_H);
		TextField sf = TextField.search("Search shards…");
		sf.value("forest");
		item(fields, "search, filled", sf, 160, Ui.CONTROL_H);

		Section badges = section("Badges");
		for (Palette.Status st : Palette.Status.values()) {
			String n = st.name().charAt(0) + st.name().substring(1).toLowerCase();
			Badge bd = Badge.status(n, st);
			item(badges, "status", bd, bd.preferredWidth(), Badge.H);
		}
		Badge solid = Badge.status("New", Palette.Status.ACCENT).solid();
		item(badges, "solid", solid, solid.preferredWidth(), Badge.H);
		for (Palette.Rarity r : Palette.Rarity.values()) {
			Badge bd = Badge.rarity(r);
			item(badges, "rarity", bd, bd.preferredWidth(), Badge.H);
		}
		for (Palette.Category c : Palette.Category.values()) {
			Badge bd = Badge.category(c);
			item(badges, "category", bd, bd.preferredWidth(), Badge.H);
		}

		Section rows = section("Rows, tabs, card");
		item(rows, "row", new ListRow(Icon.TARGET, Palette::accent, "Hunter Fortune", "31 / 50").chevron().onClick(() -> {}), 220, Ui.ROW_H);
		ListRow hovered = new ListRow(Icon.FUSION, Palette.Status.SUCCESS::color, "Fuse rare shards", "2 ready").chevron();
		hovered.onClick(() -> {});
		item(rows, "row, hover", forced(hovered, Widget.Forced.HOVER), 220, Ui.ROW_H);
		item(rows, "row with badge", new ListRow(Icon.SHARD, Palette.Rarity.EPIC::color, "Stormwing", "x1").badge(Badge.rarity(Palette.Rarity.EPIC)), 220, Ui.ROW_H);
		item(rows, "tabs", new Tabs(new String[] {"Overview", "Families", "Islands"}, 0, i -> {}), 220, Tabs.H);
		Card sample = new Card("Card title").badge(Badge.status("Example", Palette.Status.NEUTRAL));
		Label body = sample.add(new Label("A card groups related things. One element, rounded, with a soft shadow.", Typo.Role.MUTED).wrap());
		item(rows, "card with header", new Painted((x, r) -> sample.render(x), r -> {
			sample.bounds(r);
			body.bounds(sample.body());
		}), 220, 84);

		Section top = section("Tooltip, hint, dialog");
		item(top, "tooltip", new Painted((x, r) -> Overlays.drawTooltip(x, new Rect(r.x(), r.y(), r.w(), 18), "Hunter Fortune")), 100, 18);
		item(top, "hint", new Painted((x, r) -> Overlays.drawToast(x, r, "Saved", Icon.CHECK, Palette.Status.SUCCESS)), 80, 24);
		DialogOverlay[] dialog = new DialogOverlay[1];
		item(top, "dialog", new Painted((x, r) -> {
			if (dialog[0] != null) dialog[0].render(x);
		}, r -> dialog[0] = DialogOverlay.preview(r, "Delete profile?", "This removes the goal set. Your shards stay.", "Delete", true)), 250, 104);
		Button showToast = new Button("Show hint", Button.Style.PLAIN);
		showToast.onClick(() -> ctx.overlays.toast("This is a short hint", Icon.INFO, Palette.Status.INFO));
		item(top, "live", showToast, 90, Ui.CONTROL_H);
		Button openDialog = new Button("Open dialog", Button.Style.FILLED);
		openDialog.onClick(() -> ctx.overlays.open(new DialogOverlay("Reset settings?", "All settings go back to their defaults.", "Reset", false,
				() -> ctx.overlays.toast("Nothing was reset (gallery)", Icon.INFO, Palette.Status.INFO))));
		item(top, "live", openDialog, 100, Ui.CONTROL_H);
		Button dangerDialog = new Button("Danger dialog", Button.Style.DANGER);
		dangerDialog.onClick(() -> ctx.overlays.open(new DialogOverlay("Delete profile?", "This cannot be undone.", "Delete", true, null)));
		item(top, "live", dangerDialog, 100, Ui.CONTROL_H);

		Section shardsSec = section("Shard icons (from the bundled data)");
		item(shardsSec, "ten shards, two of each rarity", new Painted((x, r) -> {
			ShardData d = ShardDb.get();
			if (d == null) {
				x.c.text(ShardDb.state() == ShardDb.State.FAILED ? "Shard data could not be loaded" : "Loading shard data…",
						r.x(), r.y() + (r.h() - 7) / 2, Typo.Role.MUTED, Palette.text2());
				return;
			}
			int i = 0;
			for (dev.skyattribute.data.Rarity rr : dev.skyattribute.data.Rarity.values()) {
				int n = 0;
				for (Shard s : d.all()) {
					if (s.rarity() != rr) continue;
					ShardIcon.draw(x, s, new Rect(r.x() + i * 30, r.y(), 24, 24));
					i++;
					if (++n == 2) break;
				}
			}
		}), 10 * 30, 24);
		item(shardsSec, "16 / 24 / 32 / 48", new Painted((x, r) -> {
			ShardData d = ShardDb.get();
			Shard s = d != null ? d.byId("L29") : null;
			if (s == null) return;
			int px = r.x();
			for (int size : new int[] {16, 24, 32, 48}) {
				ShardIcon.draw(x, s, new Rect(px, r.bottom() - size, size, size));
				px += size + 8;
			}
		}), 16 + 24 + 32 + 48 + 24, 48);

		Section empty = section("Empty state");
		EmptyState es = new EmptyState(Icon.BOX, "No shards yet", "Open your Hunting Box once so SkyAttribute can read it.",
				new Button("Learn more", Button.Style.TINTED));
		item(empty, "empty state", es, 300, 170);

		Section list = section("Smooth scroll list (325 rows, only visible rows drawn)");
		Palette.Rarity[] rar = Palette.Rarity.values();
		VirtualList vl = new VirtualList(325, Ui.ROW_H, (x, i, r, hot) -> {
			Palette.Rarity rr = rar[i % rar.length];
			x.c.round(r.x() + 4, r.y() + 4, 16, 16, Ui.R_SMALL, (rr.color() & 0x00FFFFFF) | 0x33000000);
			x.c.icon(Icon.SHARD, r.x() + 7.5f, r.y() + 8, 1, rr.color());
			x.c.text("Shard #" + (i + 1), r.x() + 28, r.y() + (r.h() - 7) / 2, Typo.Role.BODY, Palette.text1());
			x.c.text(rr.label, r.right() - 8 - Typo.width(rr.label, Typo.Role.MUTED), r.y() + (r.h() - 7) / 2, Typo.Role.MUTED, rr.color());
		});
		vl.onClick(i -> ctx.overlays.toast("Row " + (i + 1), Icon.INFO, Palette.Status.INFO));
		ScrollArea inner = new ScrollArea(vl);
		item(list, "scroll with the wheel or drag the bar", new Nested(inner, vl), 300, 160);
	}

	// ------------------------------------------------------------------ Layout

	@Override
	protected void layout() {
		int y = b.y();
		int tw = Math.min(260, b.w());
		themeSwitch.bounds(new Rect(b.x(), y, tw, Ui.CONTROL_H));
		y += Ui.CONTROL_H + Ui.GAP;
		for (Section s : sections) {
			int rowY = 0, rowH = 0;
			int inner = b.w() - 2 * Ui.PAD;
			// erst Höhe bestimmen, dann setzen
			List<int[]> pos = new ArrayList<>();
			int cx = 0;
			for (Item it : s.items) {
				int cellW = Math.max(it.w, Typo.width(it.caption, Typo.Role.MUTED));
				int cellH = it.h + 4 + 9;
				if (cx > 0 && cx + cellW > inner) {
					cx = 0;
					rowY += rowH + Ui.S16;
					rowH = 0;
				}
				pos.add(new int[] {cx, rowY});
				cx += cellW + Ui.S16;
				rowH = Math.max(rowH, cellH);
			}
			int bodyH = rowY + rowH;
			s.card.bounds(new Rect(b.x(), y, b.w(), s.card.heightFor(bodyH)));
			Rect body = s.card.body();
			for (int i = 0; i < s.items.size(); i++) {
				Item it = s.items.get(i);
				int[] p = pos.get(i);
				int ix = body.x() + p[0], iy = body.y() + p[1];
				it.widget.bounds(new Rect(ix, iy, it.w, it.h));
				s.captions.get(i).bounds(new Rect(ix, iy + it.h + 4, Math.max(it.w, Typo.width(it.caption, Typo.Role.MUTED)), 9));
			}
			y += s.card.bounds().h() + Ui.GAP;
		}
		contentHeight = y - b.y() - Ui.GAP;
	}

	/** Beispiel, das direkt zeichnet (Vorschau von Overlays usw.). {@code onLayout} läuft nur bei Lageänderung. */
	private static final class Painted extends Widget {
		private final BiConsumer<Ctx, Rect> paint;
		private final Consumer<Rect> onLayout;

		Painted(BiConsumer<Ctx, Rect> paint) {
			this(paint, null);
		}

		Painted(BiConsumer<Ctx, Rect> paint, Consumer<Rect> onLayout) {
			this.paint = paint;
			this.onLayout = onLayout;
		}

		@Override
		protected void layout() {
			if (onLayout != null) onLayout.accept(b);
		}

		@Override
		public void render(Ctx x) {
			paint.accept(x, b);
		}
	}

	/** Scroll-Bereich in der Galerie (verschachtelt im Seiten-Scroll). */
	private static final class Nested extends Widget {
		private final ScrollArea area;
		private final VirtualList list;

		Nested(ScrollArea area, VirtualList list) {
			this.area = area;
			this.list = list;
		}

		@Override
		protected void layout() {
			area.bounds(b);
			list.bounds(new Rect(b.x() + 4, b.y() + 4, b.w() - 16, list.heightFor()));
			area.contentHeight(list.heightFor() + 8);
		}

		@Override
		public void render(Ctx x) {
			x.c.round(b, Ui.R_CONTROL + 2, Palette.control());
			area.render(x);
		}

		@Override
		public boolean interactive() {
			return true;
		}

		@Override
		public Widget hit(double mx, double my) {
			return area.hit(mx, my);
		}

		@Override
		public boolean mouseDown(Ctx x, double mx, double my, int button) {
			return area.mouseDown(x, mx, my, button);
		}

		@Override
		public boolean scroll(Ctx x, double mx, double my, double amount) {
			return area.scroll(x, mx, my, amount);
		}
	}
}
