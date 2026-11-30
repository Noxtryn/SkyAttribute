package dev.skyattribute.gui.page;

import dev.skyattribute.config.PlaystyleStore;
import dev.skyattribute.config.StockStore;
import dev.skyattribute.data.Shard;
import dev.skyattribute.data.ShardData;
import dev.skyattribute.data.ShardDb;
import dev.skyattribute.fusion.CostTable;
import dev.skyattribute.fusion.FusionCalculator;
import dev.skyattribute.fusion.FusionService;
import dev.skyattribute.fusion.Plan;
import dev.skyattribute.fusion.Playstyle;
import dev.skyattribute.gui.DashboardPage;
import dev.skyattribute.gui.Nav;
import dev.skyattribute.ui.Icon;
import dev.skyattribute.ui.Palette;
import dev.skyattribute.ui.Rect;
import dev.skyattribute.ui.Typo;
import dev.skyattribute.ui.Ui;
import dev.skyattribute.ui.overlay.InputDialog;
import dev.skyattribute.ui.overlay.MenuOverlay;
import dev.skyattribute.ui.widget.Button;
import dev.skyattribute.ui.widget.Card;
import dev.skyattribute.ui.widget.Ctx;
import dev.skyattribute.ui.widget.EmptyState;
import dev.skyattribute.ui.widget.Label;
import dev.skyattribute.ui.widget.Segmented;
import dev.skyattribute.ui.widget.ShardIcon;
import dev.skyattribute.ui.widget.Stepper;
import dev.skyattribute.ui.widget.Tabs;
import dev.skyattribute.ui.widget.TextField;
import dev.skyattribute.ui.widget.Widget;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

/**
 * Seite "Fusion". Tab "Path": Ziel + Menge (oder "to level N") -> Zusammenfassung, Baum, Sammel-Liste, Schritte, Reste.
 * Tab "Combine": zwei Shards -> was die Maschine daraus macht. Gerechnet wird im Hintergrund ({@link FusionService});
 * die Seite zeigt so lange "Calculating". Alles ist eine Schätzung ohne Bazaar.
 */
public final class FusionPage extends Page {
	private final Nav nav;
	private final Tabs tabs;
	private int tab;

	// ---- Path
	private final ShardPicker target;
	private final Segmented mode;
	private final TextField amountField = new TextField("Amount").maxLength(6);
	private final Stepper levelStepper;
	private final Label targetInfo = new Label("", Typo.Role.MUTED).wrap();
	private int amount = 1, toLevel = 10;
	private boolean levelMode;
	private final Map<Integer, FusionCalculator.Pin> pins = new HashMap<>();

	private String planKey = "";
	private CompletableFuture<Plan> pending;
	private String pendingKey = "";
	private Plan plan;
	private CostTable usedTable;
	private boolean calculating;

	private final Card summary = new Card("Summary");
	private final Label summaryText = new Label("", Typo.Role.BODY).wrap();
	private final Label estimate = new Label("Estimates only: rates are shards per hour where the data has them, else a default per rarity. Values can be far off.",
			Typo.Role.MUTED).wrap();
	private final Card treeCard = new Card("Path");
	private final PlanTree tree;
	private final Card collectCard = new Card("Collect");
	private final List<Widget> collectRows = new ArrayList<>();
	private final Card stepsCard = new Card("Fusion steps (bottom up)");
	private final List<Widget> stepRows = new ArrayList<>();
	private final Card leftCard = new Card("Left over");
	private final Label leftText = new Label("", Typo.Role.BODY).wrap();
	private final EmptyState noTarget = new EmptyState(Icon.FUSION, "Choose a shard",
			"Pick the shard you want and how many. SkyAttribute finds the cheapest way without the Bazaar.", null);
	private final EmptyState loading = new EmptyState(Icon.FUSION, "Calculating…", "Working out the cheapest paths for all shards.", null);
	private EmptyState unreachable;
	private final Button playstyleBtn = new Button("Open playstyle", Button.Style.TINTED);
	private final Button addGoal = new Button("Add as goal", Button.Style.TINTED).icon(Icon.TARGET);

	// ---- Combine
	private final ShardPicker combineA, combineB;
	private final List<Widget> combineRows = new ArrayList<>();
	private final Label combineInfo = new Label("", Typo.Role.MUTED).wrap();

	private ShardDb.State shownState;
	private int seenPlaystyle = -1, seenStock = -1;

	public FusionPage(Ctx ctx, Nav nav) {
		super(ctx);
		this.nav = nav;
		tabs = new Tabs(new String[] {"Path", "Combine"}, 0, i -> {
			ctx.focus(null);
			tab = i;
			rebuild();
		});
		target = new ShardPicker("Search the shard you want", s -> {
			pins.clear();
			syncLevel();
			rebuild();
		}, this::requestLayout);
		mode = new Segmented(new String[] {"Amount", "To level"}, 0, i -> {
			levelMode = i == 1;
			rebuild();
		});
		amountField.value("1");
		amountField.onChange(t -> {
			try {
				int v = Integer.parseInt(t.trim());
				if (v > 0 && v <= 99999) amount = v;
			} catch (NumberFormatException ignored) {
			}
		});
		levelStepper = new Stepper(1, 10, toLevel, v -> {
			toLevel = v;
			updateTargetInfo();
		});
		tree = new PlanTree(this::nodeMenu, this::requestLayout);
		playstyleBtn.onClick(() -> nav.open(DashboardPage.SETTINGS, "playstyle"));
		addGoal.tooltip = "Add this to your plan (amount, or level in \"To level\" mode)";
		addGoal.onClick(() -> {
			Shard s = target.selected;
			if (s == null) return;
			PlannerPage.addGoalToActive(levelMode ? dev.skyattribute.planner.Goal.attribute(s.id(), toLevel)
					: dev.skyattribute.planner.Goal.amount(s.id(), amount));
			ctx.overlays.toast("Added to \"" + dev.skyattribute.config.PlanStore.active().name + "\"", Icon.CHECK, Palette.Status.SUCCESS);
		});
		combineA = new ShardPicker("First shard", s -> rebuildCombine(), this::requestLayout);
		combineB = new ShardPicker("Second shard", s -> rebuildCombine(), this::requestLayout);
		rebuild();
	}

	@Override
	public String subtitle() {
		return "Cheapest path without the Bazaar";
	}

	/** Argument: Shard-ID (vom Knopf "Fusion path" der Shard-Seite). */
	@Override
	public boolean selfTest(String step) {
		if (step.startsWith("amount:")) {
			amountField.value(step.substring(7));
			return true;
		}
		return false;
	}

	@Override
	public void open(String arg) {
		ShardData d = ShardDb.get();
		if (arg != null && d != null && d.byId(arg) != null) {
			target.selected = d.byId(arg);
			tab = 0;
			tabs.selected = 0;
			pins.clear();
			syncLevel();
		}
		rebuild();
	}

	private void syncLevel() {
		if (target.selected == null) return;
		int have = StockStore.get().level(target.selected.id());
		if (toLevel <= have) toLevel = Math.min(10, have + 1);
		levelStepper.value = toLevel;
	}

	/** Menge für das Ziel: direkt oder aus der Level-Tabelle (Level jetzt -> Ziel-Level). */
	private int wantedAmount(ShardData d) {
		if (!levelMode || target.selected == null) return amount;
		Shard s = target.selected;
		int have = StockStore.get().level(s.id());
		return Math.max(0, d.shardsForLevel(s.rarity(), toLevel) - d.shardsForLevel(s.rarity(), have));
	}

	private void updateTargetInfo() {
		ShardData d = ShardDb.get();
		Shard s = target.selected;
		if (d == null || s == null) {
			targetInfo.text("");
			return;
		}
		int have = StockStore.get().count(s.id()), lvl = StockStore.get().level(s.id());
		String txt = s.name() + " · " + s.rarity().label() + " · you have " + have + " (attribute level " + lvl + ")";
		if (levelMode) txt += " · level " + lvl + " → " + toLevel + " needs " + wantedAmount(d) + " shards";
		targetInfo.text(txt + ". Set what you have with ⋯ in the path.");
	}

	// ------------------------------------------------------------------ Aufbau

	private void rebuild() {
		children.clear();
		shownState = ShardDb.state();
		ShardData d = ShardDb.get();
		if (d == null) {
			boolean failed = shownState == ShardDb.State.FAILED;
			add(new EmptyState(failed ? Icon.ERROR : Icon.FUSION, failed ? "Shard data could not be loaded" : "Loading shard data",
					failed ? "Error: " + ShardDb.error() : "One moment…", null));
			requestLayout();
			return;
		}
		add(tabs);
		if (tab == 1) {
			add(combineA);
			add(combineB);
			add(combineInfo);
			for (Widget w : combineRows) add(w);
			requestLayout();
			return;
		}
		add(target);
		add(mode);
		add(levelMode ? levelStepper : amountField);
		add(targetInfo);
		if (target.selected != null) add(addGoal);
		updateTargetInfo();
		if (target.selected == null) {
			add(noTarget);
		} else if (calculating || plan == null) {
			add(loading);
		} else if (!plan.reachable()) {
			List<String> reasons = new ArrayList<>();
			for (Plan.Node n : plan.unreachable) reasons.add(n.shard.name() + ": " + String.join(", ", n.reasons));
			unreachable = new EmptyState(Icon.WARNING, "Not reachable with your playstyle",
					"Excluded sources: " + String.join("; ", reasons) + ".", null);
			add(unreachable);
			add(playstyleBtn);
		} else {
			add(summary);
			summary.clear();
			summary.add(summaryText);
			summary.add(estimate);
			add(treeCard);
			treeCard.clear();
			treeCard.add(tree);
			add(collectCard);
			collectCard.clear();
			for (Widget w : collectRows) collectCard.add(w);
			add(stepsCard);
			stepsCard.clear();
			for (Widget w : stepRows) stepsCard.add(w);
			if (!plan.leftovers.isEmpty()) {
				add(leftCard);
				leftCard.clear();
				leftCard.add(leftText);
			}
		}
		requestLayout();
	}

	/** Neuer Plan da: Inhalte der Karten neu (nur bei Änderung). */
	private void showPlan(Plan p) {
		plan = p;
		calculating = false;
		tree.set(p);
		summaryText.text(String.format(Locale.ROOT, "%s × %s: collect %s shards, %s fusions, about %s.",
				Fmt.thousands(p.amount), p.target == null ? "" : p.target.name(), Fmt.thousands(p.totalCollect), Fmt.thousands(p.totalFusions), hours(p.hours)));
		collectRows.clear();
		String region = null;
		for (Plan.Collect c : p.collect) {
			if (!c.region().equals(region)) {
				region = c.region();
				collectRows.add(new Label(region.toUpperCase(Locale.ROOT), Typo.Role.MUTED));
			}
			ShardRow r = new ShardRow(c.shard(), Fmt.thousands(c.amount()) + " × " + c.shard().name(),
					c.kind() + (c.place() != null ? " · " + c.place() : ""), "~" + hours(c.hours()));
			r.onClick(() -> nav.openShard(c.shard().id()));
			collectRows.add(r);
		}
		stepRows.clear();
		for (Plan.Step s : p.steps) {
			ShardRow r = new ShardRow(s.result(), s.toString(), null, null);
			r.onClick(() -> nav.openShard(s.result().id()));
			stepRows.add(r);
		}
		StringBuilder left = new StringBuilder();
		p.leftovers.forEach((k, v) -> left.append(v).append(" × ").append(k.name()).append("   "));
		leftText.text(left.toString().trim());
		rebuild();
	}

	private static String hours(double h) {
		if (h < 1.0 / 60) return "under a minute";
		if (h < 1) return Math.round(h * 60) + " min";
		return String.format(Locale.ROOT, "%.1f h", h);
	}

	// ------------------------------------------------------------------ Knoten-Menü

	private void nodeMenu(Plan.Node n, Rect anchor) {
		Shard s = n.shard;
		Playstyle ps = PlaystyleStore.get();
		List<MenuOverlay.Item> items = new ArrayList<>();
		items.add(MenuOverlay.Item.of("Other recipes…", Icon.FUSION, false, () -> recipesMenu(n, anchor)));
		items.add(MenuOverlay.Item.of("I have… (now " + StockStore.get().count(s.id()) + ")", Icon.BOX, false, () ->
				ctx.overlays.open(new InputDialog("How many " + s.name() + " do you have?", "Shards in your Hunting Box. Used first on every level.",
						String.valueOf(StockStore.get().count(s.id())), v -> {
							StockStore.get().setCount(s.id(), parse(v, 0));
						}))));
		items.add(MenuOverlay.Item.of("My rate… (" + Fmt.num(CostTable.rate(s, ps)) + "/h)", Icon.SLIDERS, false, () ->
				ctx.overlays.open(new InputDialog("Your rate for " + s.name(), "Shards per hour when you collect it yourself. Empty or 0 = default.",
						ps.customRates.containsKey(s.id()) ? Fmt.num(ps.customRates.get(s.id())) : "", v -> {
							double r = parseD(v);
							if (r > 0) ps.customRates.put(s.id(), r);
							else ps.customRates.remove(s.id());
							PlaystyleStore.changed();
						}))));
		boolean excluded = ps.excludedShards.contains(s.id());
		items.add(MenuOverlay.Item.of(excluded ? "Collect this shard again" : "Don't collect this shard", Icon.CROSS, false, () -> {
			if (!ps.excludedShards.remove(s.id())) ps.excludedShards.add(s.id());
			PlaystyleStore.changed();
		}));
		items.add(MenuOverlay.Item.separator());
		items.add(MenuOverlay.Item.of("Open shard page", Icon.CHEVRON_RIGHT, false, () -> nav.openShard(s.id())));
		ctx.overlays.open(new MenuOverlay(anchor, items, null));
	}

	private void recipesMenu(Plan.Node n, Rect anchor) {
		if (usedTable == null) return;
		ShardData d = ShardDb.get();
		FusionCalculator calc = new FusionCalculator(usedTable);
		List<MenuOverlay.Item> items = new ArrayList<>();
		int i = n.shard.index();
		for (FusionCalculator.Option o : calc.options(n.shard, 8)) {
			boolean current = o.direct() ? n.method == Plan.Method.DIRECT
					: n.method == Plan.Method.FUSION && Math.min(n.a.index(), n.b.index()) == o.a() && Math.max(n.a.index(), n.b.index()) == o.b()
							&& n.amountPerFusion == o.amount();
			String label = o.direct() ? "Collect directly" : d.get(o.a()).name() + " + " + d.get(o.b()).name() + " → ×" + o.amount();
			label += "  ~" + hours(o.cost()) + "/shard";
			items.add(MenuOverlay.Item.of(label, null, current, () -> {
				pins.put(i, o.direct() ? FusionCalculator.Pin.collectDirectly() : FusionCalculator.Pin.recipe(o.a(), o.b(), o.amount()));
				planKey = "";
			}));
		}
		if (pins.containsKey(i)) {
			items.add(MenuOverlay.Item.separator());
			items.add(MenuOverlay.Item.action("Back to the cheapest", Icon.STAR, () -> {
				pins.remove(i);
				planKey = "";
			}));
		}
		ctx.overlays.open(new MenuOverlay(anchor, items, null));
	}

	private static int parse(String v, int def) {
		try {
			return Math.max(0, Integer.parseInt(v.trim()));
		} catch (NumberFormatException e) {
			return def;
		}
	}

	private static double parseD(String v) {
		try {
			return Double.parseDouble(v.trim().replace(',', '.'));
		} catch (NumberFormatException e) {
			return 0;
		}
	}

	// ------------------------------------------------------------------ Combine

	private void rebuildCombine() {
		combineRows.clear();
		ShardData d = ShardDb.get();
		Shard a = combineA.selected, b = combineB.selected;
		if (d == null || a == null || b == null) {
			combineInfo.text("Choose two shards to see what the Fusion Machine makes from them.");
		} else {
			List<FusionCalculator.Outcome> out = FusionCalculator.combine(d, a, b);
			if (out.isEmpty()) combineInfo.text(a.name() + " and " + b.name() + " do not fuse into anything.");
			else combineInfo.text(a.name() + " (" + a.fuseAmount() + ") + " + b.name() + " (" + b.fuseAmount() + ") can make " + out.size()
					+ (out.size() == 1 ? " result" : " results") + ". The machine lets you choose.");
			for (FusionCalculator.Outcome o : out) {
				ShardRow r = new ShardRow(o.result(), o.amount() + " × " + o.result().name(),
						"uses " + o.consumeA() + " " + a.name() + " + " + o.consumeB() + " " + b.name(), o.result().rarity().label());
				r.onClick(() -> nav.openShard(o.result().id()));
				combineRows.add(r);
			}
		}
		rebuild();
	}

	// ------------------------------------------------------------------ Layout

	@Override
	protected void layout() {
		int x = b.x(), w = Math.min(b.w(), 720), y = b.y();
		if (ShardDb.get() == null) {
			for (Widget c : children) c.bounds(b);
			contentHeight = 0;
			return;
		}
		tabs.bounds(new Rect(x, y, w, Tabs.H));
		y += Tabs.H + Ui.GAP;
		if (tab == 1) {
			int half = (w - Ui.GAP) / 2;
			combineA.bounds(new Rect(x, y, half, combineA.height()));
			combineB.bounds(new Rect(x + half + Ui.GAP, y, w - half - Ui.GAP, combineB.height()));
			y += Math.max(combineA.height(), combineB.height()) + Ui.S8;
			int ih = combineInfo.heightFor(w);
			combineInfo.bounds(new Rect(x, y, w, ih));
			y += ih + Ui.S8;
			for (Widget r : combineRows) {
				r.bounds(new Rect(x - Ui.S4, y, w + Ui.S8, ShardRow.H));
				y += ShardRow.H;
			}
			contentHeight = y - b.y();
			return;
		}
		// Ziel-Zeile
		int pickW = Math.max(160, w - 160 - 100 - 2 * Ui.S8);
		target.bounds(new Rect(x, y, pickW, target.height()));
		mode.bounds(new Rect(x + pickW + Ui.S8, y, 160, Ui.CONTROL_H));
		Widget qty = levelMode ? levelStepper : amountField;
		qty.bounds(new Rect(x + pickW + Ui.S8 + 160 + Ui.S8, y, Math.min(100, w - pickW - 168 - Ui.S8), Ui.CONTROL_H));
		y += Math.max(Ui.CONTROL_H, target.height()) + Ui.S8;
		int ti = targetInfo.heightFor(w - 22);
		int agw = addGoal.preferredWidth();
		ti = targetInfo.heightFor(w - 22 - agw - Ui.S8);
		targetInfo.bounds(new Rect(x + 22, y, w - 22 - agw - Ui.S8, ti));
		addGoal.bounds(new Rect(x + w - agw, y - 2, agw, Ui.CONTROL_H));
		ti = Math.max(ti, Ui.CONTROL_H - 2);
		y += ti + Ui.GAP;

		if (target.selected == null) {
			noTarget.bounds(new Rect(x, y, w, 200));
			y += 200;
		} else if (calculating || plan == null) {
			loading.bounds(new Rect(x, y, w, 160));
			y += 160;
		} else if (!plan.reachable()) {
			unreachable.bounds(new Rect(x, y, w, 200));
			y += 200;
			int bw = playstyleBtn.preferredWidth();
			playstyleBtn.bounds(new Rect(x + (w - bw) / 2, y, bw, Ui.CONTROL_H));
			y += Ui.CONTROL_H;
		} else {
			int inner = w - 2 * Ui.PAD;
			int sh = summaryText.heightFor(inner), eh = estimate.heightFor(inner);
			summary.bounds(new Rect(x, y, w, summary.heightFor(sh + Ui.S4 + eh)));
			summaryText.bounds(new Rect(summary.body().x(), summary.body().y(), inner, sh));
			estimate.bounds(new Rect(summary.body().x(), summary.body().y() + sh + Ui.S4, inner, eh));
			y += summary.bounds().h() + Ui.GAP;

			treeCard.bounds(new Rect(x, y, w, treeCard.heightFor(tree.height())));
			tree.bounds(new Rect(treeCard.body().x() - Ui.S4, treeCard.body().y(), inner + Ui.S8, tree.height()));
			y += treeCard.bounds().h() + Ui.GAP;

			y = listCard(collectCard, collectRows, x, y, w) + Ui.GAP;
			y = listCard(stepsCard, stepRows, x, y, w) + Ui.GAP;
			if (!plan.leftovers.isEmpty()) {
				int lh = leftText.heightFor(inner);
				leftCard.bounds(new Rect(x, y, w, leftCard.heightFor(lh)));
				leftText.bounds(new Rect(leftCard.body().x(), leftCard.body().y(), inner, lh));
				y += leftCard.bounds().h();
			}
		}
		contentHeight = y - b.y();
	}

	private static int listCard(Card card, List<Widget> rows, int x, int y, int w) {
		int h = 0;
		for (Widget r : rows) h += r instanceof Label ? 16 : ShardRow.H;
		card.bounds(new Rect(x, y, w, card.heightFor(h)));
		Rect cb = card.body();
		int cy = cb.y();
		for (Widget r : rows) {
			if (r instanceof Label l) {
				l.bounds(new Rect(cb.x(), cy + 4, cb.w(), 9));
				cy += 16;
			} else {
				r.bounds(new Rect(cb.x() - Ui.S4, cy, cb.w() + Ui.S8, ShardRow.H));
				cy += ShardRow.H;
			}
		}
		return card.bounds().bottom();
	}

	// ------------------------------------------------------------------ Zeichnen

	@Override
	public void render(Ctx x) {
		if (ShardDb.state() != shownState) rebuild();
		ShardData d = ShardDb.get();
		if (d != null) tick(d);
		renderChildren(x);
		// Ziel-Icon neben dem Suchfeld (wenn gewählt): klein in der Info-Zeile
		if (tab == 0 && target.selected != null && d != null) {
			Rect ti = targetInfo.bounds();
			if (!ti.empty()) ShardIcon.draw(x, target.selected, new Rect(ti.x() - 22, ti.y() - 4, 16, 16));
		}
	}

	/** Prüft, ob neu gerechnet werden muss (Ziel, Menge, Bestand, Playstyle, festgehaltene Rezepte); startet im Hintergrund. */
	private void tick(ShardData d) {
		if (seenPlaystyle != PlaystyleStore.revision() || seenStock != StockStore.get().revision()) {
			seenPlaystyle = PlaystyleStore.revision();
			seenStock = StockStore.get().revision();
			planKey = "";
			updateTargetInfo();
			if (tab == 1) rebuildCombine();
		}
		if (tab != 0 || target.selected == null) return;
		int want = wantedAmount(d);
		Playstyle ps = PlaystyleStore.get();
		String key = target.selected.id() + "|" + want + "|" + ps.key() + "|" + StockStore.get().revision() + "|" + pins;
		if (pending != null && pending.isDone() && key.equals(pendingKey)) {
			Plan p = pending.getNow(null);
			pending = null;
			if (p != null) {
				planKey = key;
				showPlan(p);
			}
			return;
		}
		if (key.equals(planKey) || (pending != null && key.equals(pendingKey))) return;
		CostTable t = FusionService.table(d, ps);
		if (t == null) {
			if (!calculating) {
				calculating = true;
				rebuild();
			}
			return;
		}
		usedTable = t;
		if (want <= 0) {
			// Ziel-Level schon erreicht
			calculating = false;
			planKey = key;
			plan = null;
			targetInfo.text(target.selected.name() + " is already at level " + StockStore.get().level(target.selected.id()) + ".");
			rebuild();
			return;
		}
		pendingKey = key;
		pending = FusionService.plan(t, target.selected, want, StockStore.get().snapshot(), pins);
		if (!calculating) {
			calculating = true;
			rebuild();
		}
	}

	@Override
	public void shown() {
		if (ShardDb.state() != shownState) rebuild();
	}
}
