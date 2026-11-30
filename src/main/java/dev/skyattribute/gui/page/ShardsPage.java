package dev.skyattribute.gui.page;

import dev.skyattribute.config.Favorites;
import dev.skyattribute.data.Category;
import dev.skyattribute.data.Effect;
import dev.skyattribute.data.Rarity;
import dev.skyattribute.data.Shard;
import dev.skyattribute.data.ShardData;
import dev.skyattribute.data.ShardDb;
import dev.skyattribute.data.ShardQuery;
import dev.skyattribute.data.Source;
import dev.skyattribute.gui.Nav;
import dev.skyattribute.ui.Icon;
import dev.skyattribute.ui.Palette;
import dev.skyattribute.ui.Rect;
import dev.skyattribute.ui.Typo;
import dev.skyattribute.ui.Ui;
import dev.skyattribute.ui.widget.Button;
import dev.skyattribute.ui.widget.Chip;
import dev.skyattribute.ui.widget.Ctx;
import dev.skyattribute.ui.widget.Dropdown;
import dev.skyattribute.ui.widget.EmptyState;
import dev.skyattribute.ui.widget.IconButton;
import dev.skyattribute.ui.widget.Label;
import dev.skyattribute.ui.widget.ListRow;
import dev.skyattribute.ui.widget.Tabs;
import dev.skyattribute.ui.widget.TextField;
import dev.skyattribute.ui.widget.Widget;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Die Seite "Shards": das Wiki in der Mod. Tabs "All shards" (Raster/Liste mit Suche, Filtern, Sortierung),
 * "By stat" und "Abilities". Suche/Filter/Sortierung laufen nur bei Änderung ({@link ShardQuery}), nie im Frame.
 * Zustand (Suche, Filter, Ansicht) bleibt erhalten, solange das Dashboard offen ist; den Scroll-Stand merkt der Verlauf.
 */
public final class ShardsPage extends Page {
	private static final String[] TABS = {"All shards", "By stat", "Abilities"};
	private final Nav nav;
	private final Tabs tabs;
	private int tab;

	// "All shards"
	private final ShardQuery query = new ShardQuery();
	private final TextField search = TextField.search("Name, attribute, stat, family or ID");
	private final Dropdown sort;
	private final IconButton gridBtn = new IconButton(Icon.GRID, "Cards");
	private final IconButton listBtn = new IconButton(Icon.LIST, "Dense list");
	private final Button filtersBtn = new Button("Filters", Button.Style.PLAIN);
	private final Button clearBtn = new Button("Clear all", Button.Style.PLAIN);
	private final Label counter = new Label("", Typo.Role.MUTED);
	private final ShardGrid grid;
	private boolean listView;
	private boolean filtersOpen;
	private final List<FilterGroup> groups = new ArrayList<>();
	private final List<Chip> activeChips = new ArrayList<>();
	private List<Shard> results = List.of();
	private int favRevision = -1;

	// "By stat"
	private String stat;
	private final Button allStats = new Button("All stats", Button.Style.PLAIN).icon(Icon.CHEVRON_LEFT);
	private final Button planStat = new Button("Plan this stat", Button.Style.TINTED).icon(Icon.TARGET);
	private final List<Widget> statRows = new ArrayList<>();
	private final Label statHint = new Label("", Typo.Role.MUTED).wrap();

	// "Abilities"
	private final TextField abilitySearch = TextField.search("Search abilities");
	private final List<Widget> abilityRows = new ArrayList<>();

	// Lade-/Fehler-Zustand und Leer-Zustand
	private EmptyState stateView;
	private ShardDb.State shownState;
	private final Button clearAll = new Button("Clear search and filters", Button.Style.TINTED);
	private final EmptyState noMatch = new EmptyState(Icon.SEARCH, "No shard matches",
			"Try fewer words or remove a filter.", clearAll);

	private record FilterGroup(String title, List<Chip> chips) {}

	public ShardsPage(Ctx ctx, Nav nav) {
		super(ctx);
		this.nav = nav;
		grid = new ShardGrid(s -> nav.openShard(s.id()));
		tabs = new Tabs(TABS, 0, i -> {
			ctx.focus(null);
			tab = i;
			rebuild();
		});
		String[] sorts = new String[ShardQuery.Sort.values().length];
		for (int i = 0; i < sorts.length; i++) sorts[i] = "Sort: " + ShardQuery.Sort.values()[i].label;
		sort = new Dropdown(sorts, 0, i -> {
			query.sort = ShardQuery.Sort.values()[i];
			refresh();
		});
		search.onChange(s -> {
			query.text = s;
			refresh();
		});
		abilitySearch.onChange(s -> rebuild());
		gridBtn.onClick(() -> setList(false));
		listBtn.onClick(() -> setList(true));
		gridBtn.active = true;
		filtersBtn.onClick(() -> {
			filtersOpen = !filtersOpen;
			rebuild();
		});
		clearAll.onClick(() -> {
			search.value("");
			query.text = "";
			query.clearFilters();
			for (FilterGroup g : groups) for (Chip c : g.chips) c.selected = false;
			refresh();
		});
		clearBtn.onClick(() -> {
			query.clearFilters();
			for (FilterGroup g : groups) for (Chip c : g.chips) c.selected = false;
			refresh();
		});
		planStat.onClick(() -> {
			if (stat == null) return;
			PlannerPage.addGoalToActive(dev.skyattribute.planner.Goal.stat(stat, 10));
			ctx.overlays.toast("\"Max " + (stat.equalsIgnoreCase("Hunting Fortune") ? "Hunter Fortune" : stat) + "\" added to your plan", Icon.CHECK,
					Palette.Status.SUCCESS);
		});
		allStats.onClick(() -> {
			stat = null;
			rebuild();
		});
		rebuild();
	}

	@Override
	public String subtitle() {
		ShardData d = ShardDb.get();
		return d == null ? null : d.size() + " attribute shards";
	}

	private void setList(boolean l) {
		listView = l;
		gridBtn.active = !l;
		listBtn.active = l;
		grid.set(results, listView);
		requestLayout();
	}

	// ------------------------------------------------------------------ Aufbau (nur bei Änderung)

	/** Inhalt neu zusammenstellen (Tab, Daten, Filterpanel). */
	private void rebuild() {
		children.clear();
		ShardData d = ShardDb.get();
		shownState = ShardDb.state();
		if (d == null) {
			boolean failed = shownState == ShardDb.State.FAILED;
			stateView = new EmptyState(failed ? Icon.ERROR : Icon.SHARD, failed ? "Shard data could not be loaded" : "Loading shard data",
					failed ? "Error: " + ShardDb.error() + ". The rest of SkyAttribute keeps working." : "This takes a moment the first time.", null);
			add(stateView);
			requestLayout();
			return;
		}
		add(tabs);
		if (groups.isEmpty()) buildFilterGroups(d);
		switch (tab) {
			case 0 -> {
				add(search);
				add(sort);
				add(gridBtn);
				add(listBtn);
				add(filtersBtn);
				if (filtersOpen) for (FilterGroup g : groups) for (Chip c : g.chips) add(c);
				refreshActiveChips();
				for (Chip c : activeChips) add(c);
				if (query.hasFilters()) add(clearBtn);
				add(counter);
				add(grid);
				add(noMatch);
				runQuery(d);
			}
			case 1 -> buildStats(d);
			default -> buildAbilities(d);
		}
		requestLayout();
	}

	/** Suche/Filter/Sortierung neu ausführen (nur bei Änderung). */
	private void refresh() {
		ShardData d = ShardDb.get();
		if (d == null || tab != 0) return;
		boolean hadChips = !activeChips.isEmpty() || children.contains(clearBtn);
		runQuery(d);
		if (hadChips || query.hasFilters() || !activeChips.isEmpty()) rebuild();
		else requestLayout();
	}

	private void runQuery(ShardData d) {
		results = query.run(d, Favorites.all());
		favRevision = Favorites.revision();
		grid.set(results, listView);
		counter.text(Fmt.thousands(results.size()) + " of " + d.size());
		int n = activeFilterCount();
		filtersBtn.label(n > 0 ? "Filters (" + n + ")" : (filtersOpen ? "Hide filters" : "Filters"));
		noMatch.visible = results.isEmpty();
	}

	private int activeFilterCount() {
		return query.rarities.size() + query.categories.size() + query.skills.size() + query.families.size() + query.sourceKinds.size()
				+ query.islands.size() + (query.availability != ShardQuery.Availability.ANY ? 1 : 0) + (query.favoritesOnly ? 1 : 0);
	}

	private void buildFilterGroups(ShardData d) {
		groups.clear();
		List<Chip> rar = new ArrayList<>();
		for (Rarity r : Rarity.values()) {
			Chip c = new Chip(r.label()).dot(() -> rarityColor(r));
			c.onClick(() -> toggle(query.rarities, r, c));
			c.selected = query.rarities.contains(r);
			rar.add(c);
		}
		groups.add(new FilterGroup("Rarity", rar));
		List<Chip> cat = new ArrayList<>();
		for (Category k : Category.values()) {
			Chip c = new Chip(k.label()).dot(() -> categoryColor(k));
			c.onClick(() -> toggle(query.categories, k, c));
			cat.add(c);
		}
		groups.add(new FilterGroup("Category", cat));
		groups.add(new FilterGroup("Skill", stringChips(ShardQuery.allSkills(d), query.skills)));
		List<Chip> kinds = new ArrayList<>();
		for (Source.Kind k : Source.Kind.values()) {
			if (k == Source.Kind.FUSION) continue;
			Chip c = new Chip(k.label);
			c.onClick(() -> toggle(query.sourceKinds, k, c));
			kinds.add(c);
		}
		groups.add(new FilterGroup("How to get", kinds));
		groups.add(new FilterGroup("Island", stringChips(ShardQuery.allIslands(d), query.islands)));
		List<Chip> more = new ArrayList<>();
		Chip direct = new Chip("Obtainable directly");
		Chip fusion = new Chip("Fusion only");
		direct.onClick(() -> {
			query.availability = query.availability == ShardQuery.Availability.DIRECT ? ShardQuery.Availability.ANY : ShardQuery.Availability.DIRECT;
			direct.selected = query.availability == ShardQuery.Availability.DIRECT;
			fusion.selected = false;
			refresh();
		});
		fusion.onClick(() -> {
			query.availability = query.availability == ShardQuery.Availability.FUSION_ONLY ? ShardQuery.Availability.ANY : ShardQuery.Availability.FUSION_ONLY;
			fusion.selected = query.availability == ShardQuery.Availability.FUSION_ONLY;
			direct.selected = false;
			refresh();
		});
		Chip fav = new Chip("Favourites").dot(() -> Palette.Rarity.LEGENDARY.color());
		fav.onClick(() -> {
			query.favoritesOnly = !query.favoritesOnly;
			fav.selected = query.favoritesOnly;
			refresh();
		});
		more.add(direct);
		more.add(fusion);
		more.add(fav);
		groups.add(new FilterGroup("Show", more));
		groups.add(new FilterGroup("Family", stringChips(ShardQuery.allFamilies(d), query.families)));
	}

	private List<Chip> stringChips(List<String> values, Set<String> target) {
		List<Chip> out = new ArrayList<>();
		for (String v : values) {
			Chip c = new Chip(v);
			c.onClick(() -> toggle(target, v, c));
			c.selected = target.contains(v);
			out.add(c);
		}
		return out;
	}

	private <T> void toggle(Set<T> set, T v, Chip c) {
		if (!set.remove(v)) set.add(v);
		c.selected = set.contains(v);
		refresh();
	}

	/** Aktive Filter als Abzeichen mit ✕ (Klick entfernt den Filter). */
	private void refreshActiveChips() {
		activeChips.clear();
		for (FilterGroup g : groups) {
			for (Chip c : g.chips) {
				if (!c.selected) continue;
				Chip a = new Chip(c.label());
				a.removable = true;
				a.selected = true;
				a.onClick(c::press); // wie ein Klick auf den Filter-Chip: Filter aus
				activeChips.add(a);
			}
		}
	}

	private void buildStats(ShardData d) {
		statRows.clear();
		if (stat == null) {
			statHint.text("Every stat a shard can give, with the number of shards. Choose one to compare them.");
			add(statHint);
			for (Map.Entry<String, List<Shard>> e : d.statIndex().entrySet()) {
				String name = e.getKey();
				ListRow r = new ListRow(Icon.STAR, Palette::accent, name, Fmt.plural(e.getValue().size(), "shard", "shards")).chevron();
				r.onClick(() -> {
					stat = name;
					rebuild();
				});
				statRows.add(add(r));
			}
		} else {
			add(allStats);
			add(planStat);
			statHint.text(stat + ": sorted by the value at level 10. Values per level are an assumption (~).");
			add(statHint);
			for (ShardQuery.StatEntry e : ShardQuery.byStat(d, stat)) {
				Effect ef = e.effect();
				String cond = ef.condition().isEmpty() ? e.shard().attributeName() : ef.condition();
				ShardRow r = new ShardRow(e.shard(), e.shard().name(), cond, Fmt.value(ef, 10, ef.scaling() == Effect.Scaling.INTERPOLATED) + " at 10");
				r.onClick(() -> nav.openShard(e.shard().id()));
				statRows.add(add(r));
			}
		}
	}

	private void buildAbilities(ShardData d) {
		abilityRows.clear();
		add(abilitySearch);
		statHint.text("Abilities that are not a plain stat: what each shard does, in one line.");
		add(statHint);
		for (Shard s : ShardQuery.abilities(d, abilitySearch.value())) {
			ShardRow r = new ShardRow(s, s.attributeName(), s.effectText(), null);
			r.onClick(() -> nav.openShard(s.id()));
			abilityRows.add(add(r));
		}
		if (abilityRows.isEmpty()) add(noMatch);
		noMatch.visible = abilityRows.isEmpty();
	}

	// ------------------------------------------------------------------ Layout

	@Override
	protected void layout() {
		int x = b.x(), w = b.w();
		int y = b.y();
		if (ShardDb.get() == null) {
			if (stateView != null) stateView.bounds(b);
			contentHeight = 0;
			return;
		}
		tabs.bounds(new Rect(x, y, w, Tabs.H));
		y += Tabs.H + Ui.GAP;
		switch (tab) {
			case 0 -> y = layoutAll(x, y, w);
			case 1 -> y = layoutList(x, y, w, statRows, stat != null ? allStats : null);
			default -> {
				abilitySearch.bounds(new Rect(x, y, Math.min(w, 320), Ui.CONTROL_H));
				y += Ui.CONTROL_H + Ui.S8;
				y = layoutList(x, y, w, abilityRows, null);
				if (abilityRows.isEmpty()) {
					noMatch.bounds(new Rect(x, y, w, 180));
					y += 180;
				}
			}
		}
		contentHeight = y - b.y();
	}

	private int layoutAll(int x, int y, int w) {
		int bw = Ui.CONTROL_H;
		int fw = Math.max(70, filtersBtn.preferredWidth());
		int sw = 110;
		int searchW = Math.max(100, w - sw - 2 * bw - fw - 4 * Ui.S8);
		search.bounds(new Rect(x, y, searchW, Ui.CONTROL_H));
		int cx = x + searchW + Ui.S8;
		sort.bounds(new Rect(cx, y, sw, Ui.CONTROL_H));
		cx += sw + Ui.S8;
		gridBtn.bounds(new Rect(cx, y, bw, bw));
		listBtn.bounds(new Rect(cx + bw + 2, y, bw, bw));
		cx += 2 * bw + 2 + Ui.S8;
		filtersBtn.bounds(new Rect(cx, y, Math.min(fw, x + w - cx), Ui.CONTROL_H));
		y += Ui.CONTROL_H + Ui.S8;

		if (filtersOpen) {
			for (FilterGroup g : groups) {
				y = flow(g.chips, x + 78, y, w - 78) + Ui.S4;
			}
			y += Ui.S4;
		}
		// aktive Filter + Zähler
		int rowY = y;
		int chipEnd = flowRow(activeChips, x, rowY, w - 140);
		if (query.hasFilters()) {
			int cw = clearBtn.preferredWidth();
			clearBtn.bounds(new Rect(Math.min(chipEnd, x + w - 140 - cw), rowY - 2, cw, Ui.CONTROL_H));
		}
		int cw = Typo.width("000 of 000", Typo.Role.MUTED) + 4;
		counter.bounds(new Rect(x + w - cw, rowY + 4, cw, 9));
		int chipsH = activeChips.isEmpty() ? Ui.CONTROL_H : lastFlowHeight;
		y = rowY + Math.max(Ui.CONTROL_H, chipsH) + Ui.S8;

		int gh = grid.heightFor(w);
		grid.bounds(new Rect(x, y, w, gh));
		if (results.isEmpty()) {
			noMatch.bounds(new Rect(x, y, w, 180));
			gh = 180;
		}
		return y + gh;
	}

	private int lastFlowHeight;

	/** Abzeichen der Reihe nach, mit Umbruch. Gibt die Unterkante zurück. Vor jeder Gruppe steht ihr Titel (render). */
	private int flow(List<Chip> chips, int x0, int y, int w) {
		int x = x0, rowH = Chip.H + Ui.S4;
		for (Chip c : chips) {
			int cw = c.preferredWidth();
			if (x > x0 && x + cw > x0 + w) {
				x = x0;
				y += rowH;
			}
			c.bounds(new Rect(x, y, cw, Chip.H));
			x += cw + Ui.S4;
		}
		return y + rowH;
	}

	/** Wie {@link #flow}, gibt aber das rechte Ende der letzten Zeile zurück. */
	private int flowRow(List<Chip> chips, int x0, int y, int w) {
		int x = x0, top = y, rowH = Chip.H + Ui.S4;
		for (Chip c : chips) {
			int cw = c.preferredWidth();
			if (x > x0 && x + cw > x0 + w) {
				x = x0;
				y += rowH;
			}
			c.bounds(new Rect(x, y + 2, cw, Chip.H));
			x += cw + Ui.S4;
		}
		lastFlowHeight = y - top + rowH;
		return x + Ui.S4;
	}

	private int layoutList(int x, int y, int w, List<Widget> rows, Widget top) {
		if (top != null) {
			int bw = top.preferredWidth();
			top.bounds(new Rect(x, y, bw, Ui.CONTROL_H));
			if (top == allStats) planStat.bounds(new Rect(x + bw + Ui.S8, y, planStat.preferredWidth(), Ui.CONTROL_H));
			y += Ui.CONTROL_H + Ui.S8;
		}
		statHint.bounds(new Rect(x, y, w, statHint.heightFor(w)));
		y += statHint.heightFor(w) + Ui.S8;
		for (Widget r : rows) {
			int h = r instanceof ShardRow ? ShardRow.H : Ui.ROW_H;
			r.bounds(new Rect(x - Ui.S4, y, w + Ui.S8, h));
			y += h;
		}
		return y;
	}

	// ------------------------------------------------------------------ Zeichnen

	@Override
	public void render(Ctx x) {
		// Daten wurden fertig (oder Fehler): einmal neu aufbauen
		if (ShardDb.state() != shownState) rebuild();
		if (tab == 0 && query.favoritesOnly && favRevision != Favorites.revision()) refresh();
		if (tab == 0 && filtersOpen && ShardDb.get() != null) {
			for (FilterGroup g : groups) {
				if (g.chips.isEmpty()) continue;
				Rect first = g.chips.get(0).bounds();
				x.c.text(g.title, b.x(), first.y() + (Chip.H - 7) / 2, Typo.Role.MUTED, Palette.text2());
			}
		}
		renderChildren(x);
	}

	@Override
	public boolean selfTest(String step) {
		if (step.startsWith("stat:")) {
			tabs.select(1);
			stat = step.substring(5);
			rebuild();
			return true;
		}
		if (step.equals("filters")) {
			filtersOpen = true;
			rebuild();
			if (!groups.isEmpty() && !groups.get(0).chips().isEmpty()) groups.get(0).chips().get(0).press(ctx);
			return true;
		}
		return false;
	}

	@Override
	public void shown() {
		if (ShardDb.state() != shownState) rebuild();
	}

	private static int rarityColor(Rarity r) {
		return Palette.Rarity.values()[r.ordinal()].color();
	}

	private static int categoryColor(Category c) {
		return Palette.Category.values()[c.ordinal()].color();
	}
}
