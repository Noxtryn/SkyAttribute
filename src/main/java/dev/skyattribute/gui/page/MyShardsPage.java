package dev.skyattribute.gui.page;

import dev.skyattribute.config.PlanStore;
import dev.skyattribute.config.StockStore;
import dev.skyattribute.data.Shard;
import dev.skyattribute.data.ShardData;
import dev.skyattribute.data.ShardDb;
import dev.skyattribute.data.ShardQuery;
import dev.skyattribute.gui.Nav;
import dev.skyattribute.planner.Goal;
import dev.skyattribute.ui.Icon;
import dev.skyattribute.ui.Palette;
import dev.skyattribute.ui.Rect;
import dev.skyattribute.ui.Typo;
import dev.skyattribute.ui.Ui;
import dev.skyattribute.ui.overlay.InputDialog;
import dev.skyattribute.ui.widget.Chip;
import dev.skyattribute.ui.widget.Ctx;
import dev.skyattribute.ui.widget.EmptyState;
import dev.skyattribute.ui.widget.IconButton;
import dev.skyattribute.ui.widget.Label;
import dev.skyattribute.ui.widget.Panel;
import dev.skyattribute.ui.widget.Pressable;
import dev.skyattribute.ui.widget.ShardIcon;
import dev.skyattribute.ui.widget.Stepper;
import dev.skyattribute.ui.widget.TextField;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * "My Shards": alle Shards mit Anzahl und Attribut-Level, vorerst von Hand (später füllt die Hunting Box die Zahlen).
 * Suche, Filter "in my plan" und "owned". Bestand gehört zum SkyBlock-Profil ("default"), nicht zum Plan.
 */
public final class MyShardsPage extends Page {
	private final Nav nav;
	private final TextField search = TextField.search("Search your shards");
	private final Chip inPlan = new Chip("In my plan");
	private final Chip owned = new Chip("Owned");
	private final Label info = new Label("", Typo.Role.MUTED).wrap();
	private final List<Row> rows = new ArrayList<>();
	private ShardDb.State shownState;
	private int seenPlan = -1;

	public MyShardsPage(Ctx ctx, Nav nav) {
		super(ctx);
		this.nav = nav;
		search.onChange(t -> refresh());
		inPlan.onClick(() -> {
			inPlan.selected = !inPlan.selected;
			refresh();
		});
		owned.onClick(() -> {
			owned.selected = !owned.selected;
			refresh();
		});
		refresh();
	}

	@Override
	public String subtitle() {
		String p = StockStore.get().profile();
		return (StockStore.DEFAULT_PROFILE.equals(p) ? "SkyBlock profile not detected yet" : "Profile " + p) + " · read from the game, changes here are corrections";
	}

	private void refresh() {
		children.clear();
		rows.clear();
		shownState = ShardDb.state();
		seenPlan = PlanStore.revision();
		seenStock = StockStore.get().revision();
		seenStockGlobal = StockStore.globalRevision();
		ShardData d = ShardDb.get();
		if (d == null) {
			add(new EmptyState(Icon.BOX, "Loading shard data", "One moment…", null));
			requestLayout();
			return;
		}
		add(search);
		add(inPlan);
		add(owned);
		add(info);
		Set<String> plan = new HashSet<>();
		for (Goal g : PlanStore.active().activeGoals()) for (Shard s : g.shards(d)) plan.add(s.id());
		StockStore st = StockStore.get();
		int total = 0;
		for (Shard s : ShardQuery.search(d, search.value())) {
			if (inPlan.selected && !plan.contains(s.id())) continue;
			if (owned.selected && st.count(s.id()) <= 0 && st.level(s.id()) <= 0) continue;
			rows.add(add(new Row(s, plan.contains(s.id()))));
		}
		for (Shard s : d.all()) if (st.count(s.id()) > 0) total++;
		info.text(rows.size() + " shards shown · you own " + total + ". Tap the number to type it; the level is the attribute level (0–10).");
		requestLayout();
	}

	@Override
	protected void layout() {
		if (ShardDb.get() == null) {
			for (var w : children) w.bounds(b);
			contentHeight = 0;
			return;
		}
		int x = b.x(), y = b.y(), w = b.w();
		int sw = Math.max(120, w - inPlan.preferredWidth() - owned.preferredWidth() - 2 * Ui.S8);
		search.bounds(new Rect(x, y, sw, Ui.CONTROL_H));
		inPlan.bounds(new Rect(x + sw + Ui.S8, y + 2, inPlan.preferredWidth(), Chip.H));
		owned.bounds(new Rect(inPlan.bounds().right() + Ui.S8, y + 2, owned.preferredWidth(), Chip.H));
		y += Ui.CONTROL_H + Ui.S8;
		int ih = info.heightFor(w);
		info.bounds(new Rect(x, y, w, ih));
		y += ih + Ui.S8;
		for (Row r : rows) {
			r.bounds(new Rect(x - Ui.S4, y, w + Ui.S8, Row.H));
			y += Row.H;
		}
		contentHeight = y - b.y();
	}

	private int seenStock = -1, seenStockGlobal = -1;

	@Override
	public void render(Ctx x) {
		// auch bei Änderungen am Bestand (Lesen aus dem Spiel, Profilwechsel); vorher blieb "you own 0" stehen (Selbsttest Lauf 3)
		if (ShardDb.state() != shownState || PlanStore.revision() != seenPlan || StockStore.get().revision() != seenStock
				|| StockStore.globalRevision() != seenStockGlobal) {
			refresh();
		}
		renderChildren(x);
	}

	@Override
	public void shown() {
		refresh();
	}

	private static String describe(StockStore st, StockStore.Origin co, StockStore.Origin lo) {
		String c = co == null ? "count: not set" : "count: " + (co.manual() ? "corrected by hand" : co.source()) + (co.time() > 0 ? ", " + ProfilePage.ago(co.time()) : "");
		String l = lo == null ? "level: not set" : "level: " + (lo.manual() ? "corrected by hand" : lo.source()) + (lo.time() > 0 ? ", " + ProfilePage.ago(lo.time()) : "");
		return c + " · " + l;
	}

	/** Eine Zeile: Kopf, Name, ID, im Plan; Anzahl mit − / + (Klick auf die Zahl zum Tippen) und Level-Stepper. */
	private final class Row extends Panel {
		static final int H = 28;
		private final Shard s;
		private final boolean planned;
		private final IconButton minus = new IconButton(Icon.MINUS, "One less");
		private final IconButton plus = new IconButton(Icon.PLUS, "One more");
		private final Pressable countBtn;
		private final Stepper level;
		private String name = "", origin = "";
		private boolean manual;

		Row(Shard s, boolean planned) {
			this.s = s;
			this.planned = planned;
			StockStore st = StockStore.get();
			add(minus);
			add(plus);
			minus.onClick(() -> st.addCount(s.id(), -1));
			plus.onClick(() -> st.addCount(s.id(), 1));
			countBtn = add(new Pressable() {
				@Override
				public void render(Ctx x) {
					String t = String.valueOf(st.count(s.id()));
					if (hoverT(x) > 0) x.c.round(b, Ui.R_SMALL, Palette.hover());
					x.c.text(t, b.x() + (b.w() - Typo.width(t, Typo.Role.BODY)) / 2, b.y() + (b.h() - 7) / 2, Typo.Role.BODY, Palette.text1());
				}
			});
			countBtn.tooltip = "Type the amount";
			countBtn.onClick(() -> ctx.overlays.open(new InputDialog("How many " + s.name() + "?", "Shards in your Hunting Box",
					String.valueOf(st.count(s.id())), v -> {
						try {
							st.setCount(s.id(), Math.max(0, Integer.parseInt(v.trim())));
						} catch (NumberFormatException ignored) {
						}
					})));
			level = add(new Stepper(0, 10, st.level(s.id()), v -> st.setLevel(s.id(), v)));
			level.tooltip = "Attribute level";
		}

		@Override
		protected void layout() {
			int r = b.right() - 4;
			level.bounds(new Rect(r - 76, b.y() + 4, 76, Ui.CONTROL_H));
			r = level.bounds().x() - Ui.S12;
			plus.bounds(new Rect(r - Ui.CONTROL_H, b.y() + 4, Ui.CONTROL_H, Ui.CONTROL_H));
			countBtn.bounds(new Rect(plus.bounds().x() - 40, b.y() + 4, 40, Ui.CONTROL_H));
			minus.bounds(new Rect(countBtn.bounds().x() - Ui.CONTROL_H, b.y() + 4, Ui.CONTROL_H, Ui.CONTROL_H));
			int avail = minus.bounds().x() - b.x() - 36;
			name = Typo.fit(s.name() + "  " + s.id() + (planned ? "  · in plan" : ""), avail, Typo.Role.BODY);
			StockStore st = StockStore.get();
			StockStore.Origin co = st.countOrigin(s.id()), lo = st.levelOrigin(s.id());
			StockStore.Origin o = co == null ? lo : lo == null ? co : (co.time() >= lo.time() ? co : lo);
			manual = o != null && o.manual();
			String t = o == null ? "" : (o.manual() ? "corrected by hand" : "from " + o.source()) + (o.time() > 0 ? ", " + ProfilePage.ago(o.time()) : "");
			if (st.inventoryCount(s.id()) > 0) t += (t.isEmpty() ? "" : " · ") + st.inventoryCount(s.id()) + " in inventory";
			origin = Typo.fit(t, avail, Typo.Role.MUTED);
			tooltip = describe(st, co, lo);
		}

		@Override
		public void render(Ctx x) {
			ShardIcon.draw(x, s, new Rect(b.x() + 4, b.y() + 6, 16, 16));
			if (origin.isEmpty()) {
				x.c.text(name, b.x() + 28, b.y() + 10, Typo.Role.BODY, planned ? Palette.accentText() : Palette.text1());
			} else {
				x.c.text(name, b.x() + 28, b.y() + 5, Typo.Role.BODY, planned ? Palette.accentText() : Palette.text1());
				x.c.text(origin, b.x() + 28, b.y() + 16, Typo.Role.MUTED, manual ? Palette.theme().warning() : Palette.text3());
			}
			renderChildren(x);
		}
	}
}
