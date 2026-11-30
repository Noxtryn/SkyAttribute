package dev.skyattribute.gui.page;

import dev.skyattribute.config.PlanStore;
import dev.skyattribute.config.PlaystyleStore;
import dev.skyattribute.config.StockStore;
import dev.skyattribute.data.ShardData;
import dev.skyattribute.data.ShardDb;
import dev.skyattribute.fusion.CostTable;
import dev.skyattribute.fusion.FusionService;
import dev.skyattribute.fusion.Plan;
import dev.skyattribute.gui.Nav;
import dev.skyattribute.gui.PlanCache;
import dev.skyattribute.planner.Actions;
import dev.skyattribute.planner.Goal;
import dev.skyattribute.planner.PlanProfile;
import dev.skyattribute.planner.PlanResult;
import dev.skyattribute.planner.Templates;
import dev.skyattribute.ui.Argb;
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
import dev.skyattribute.ui.widget.IconButton;
import dev.skyattribute.ui.widget.Label;
import dev.skyattribute.ui.widget.Panel;
import dev.skyattribute.ui.widget.ProgressBar;
import dev.skyattribute.ui.widget.SettingRow;
import dev.skyattribute.ui.widget.ShardIcon;
import dev.skyattribute.ui.widget.Tabs;
import dev.skyattribute.ui.widget.TextField;
import dev.skyattribute.ui.widget.Toggle;
import dev.skyattribute.ui.widget.Widget;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Seite "Planner": links die Ziele als Karten mit Fortschritt und "Add goal"; rechts die Tabs Overview, Gather, Fuse,
 * Syphon. Gerechnet wird im Hintergrund ({@link PlanCache}), neu nur bei Änderungen. Alle Zeiten sind Schätzungen.
 */
public final class PlannerPage extends Page {
	private static final String[] TABS = {"Overview", "Gather", "Fuse", "Syphon"};
	private final Nav nav;
	private final Tabs tabs;
	private int tab;
	private final Button addGoal = new Button("Add goal", Button.Style.FILLED).icon(Icon.PLUS);
	private final List<GoalCard> goalCards = new ArrayList<>();
	private final List<Widget> right = new ArrayList<>();
	private int seenVersion = -1, seenRevision = -1;
	private ShardDb.State shownState;
	private Rect leftCol = Rect.ZERO, rightCol = Rect.ZERO;

	public PlannerPage(Ctx ctx, Nav nav) {
		super(ctx);
		this.nav = nav;
		tabs = new Tabs(TABS, 0, i -> {
			tab = i;
			rebuild();
		});
		addGoal.onClick(this::openAddGoal);
		rebuild();
	}

	@Override
	public String subtitle() {
		return PlanStore.active().name;
	}

	private void openAddGoal() {
		ShardData d = ShardDb.get();
		if (d == null) return;
		ctx.overlays.open(new AddGoalDialog(d, PlannerPage::addGoalToActive));
	}

	/** Ziel ins aktive Profil (auch von anderen Seiten benutzt). */
	public static void addGoalToActive(Goal g) {
		PlanStore.active().goals.add(g);
		PlanStore.changed();
	}

	// ------------------------------------------------------------------ Aufbau

	private void rebuild() {
		children.clear();
		goalCards.clear();
		right.clear();
		shownState = ShardDb.state();
		seenRevision = PlanStore.revision();
		seenVersion = PlanCache.version();
		ShardData d = ShardDb.get();
		if (d == null) {
			add(new EmptyState(Icon.TARGET, shownState == ShardDb.State.FAILED ? "Shard data could not be loaded" : "Loading shard data", "One moment…", null));
			requestLayout();
			return;
		}
		PlanProfile p = PlanStore.active();
		PlanResult r = PlanCache.result();
		if (p.goals.isEmpty()) {
			EmptyState es = new EmptyState(Icon.TARGET, "Pick a goal", "Say what you want to reach. SkyAttribute works out the shards, where to get them and what to fuse.",
					null);
			add(es);
			for (Templates.Template t : Templates.starters(d)) {
				Button b = new Button(t.name(), Button.Style.TINTED);
				b.onClick(() -> addGoalToActive(t.make().get()));
				right.add(add(b));
			}
			add(addGoal);
			requestLayout();
			return;
		}
		for (Goal g : p.goals) goalCards.add(add(new GoalCard(g, r)));
		add(addGoal);
		add(tabs);
		if (r == null) {
			right.add(add(new EmptyState(Icon.TARGET, "Calculating…", "Working out your plan.", null)));
		} else {
			switch (tab) {
				case 0 -> overview(d, p, r);
				case 1 -> gather(r);
				case 2 -> fuse(r);
				default -> syphon(d, r);
			}
		}
		requestLayout();
	}

	private Card card(String title) {
		Card c = new Card(title);
		right.add(add(c));
		return c;
	}

	private void overview(ShardData d, PlanProfile p, PlanResult r) {
		Card sum = card("Summary");
		boolean rough = dev.skyattribute.planner.Planner.roughShare(r.plan, PlannerPage::rateKnown) > 0.5;
		String text = String.format(Locale.ROOT, "Collect %s shards and do %s fusions, %s of gathering. %s",
				Fmt.thousands(r.plan.totalCollect), Fmt.thousands(r.plan.totalFusions), (rough ? "~" : "about ") + hours(r.hours),
				r.plan.reachable() ? "" : r.plan.unreachable.size() + " shard(s) are not reachable with your playstyle.");
		sum.add(new Label(text, Typo.Role.BODY).wrap());
		ProgressBar bar = sum.add(new ProgressBar((float) r.totalProgress));
		bar.tooltip = Math.round(r.totalProgress * 100) + " % of the effort done";
		sum.add(new Label(Math.round(r.totalProgress * 100) + " % done, measured by effort."
				+ (rough ? " Times with ~ are rough and sharpen as you play (measured rates replace the estimates)." : " Times use your measured rates."),
				Typo.Role.MUTED).wrap());
		for (String w : r.warnings) sum.add(new Label(w, Typo.Role.MUTED).color(Palette.theme().warning()).wrap());
		for (Plan.Node n : r.plan.unreachable) {
			sum.add(new Label(n.shard.name() + ": not reachable (" + String.join(", ", n.reasons) + ")", Typo.Role.MUTED).color(Palette.theme().danger()).wrap());
		}
		for (PlanResult.StatSummary s : r.stats) {
			StringBuilder sb = new StringBuilder(s.stat() + ": +" + Fmt.num(s.nowUnconditional()) + " now, +" + Fmt.num(s.targetUnconditional()) + " at goal");
			s.conditional().forEach((k, v) -> sb.append("; ").append(k).append(": +").append(Fmt.num(v[0])).append(" → +").append(Fmt.num(v[1])));
			sum.add(new Label(sb.toString(), Typo.Role.MUTED).wrap());
		}

		if (!r.plan.collect.isEmpty()) {
			Card reg = card("Gathering by region");
			Map<String, Double> hours = new LinkedHashMap<>();
			double max = 0;
			Map<String, Double> roughHours = new LinkedHashMap<>();
			for (Plan.Collect c : r.plan.collect) {
				hours.merge(c.region(), c.hours(), Double::sum);
				if (!rateKnown(c.shard().id())) roughHours.merge(c.region(), c.hours(), Double::sum);
			}
			for (double h : hours.values()) max = Math.max(max, h);
			for (Map.Entry<String, Double> e : hours.entrySet()) {
				boolean regionRough = roughHours.getOrDefault(e.getKey(), 0.0) > e.getValue() / 2;
				reg.add(new Label(e.getKey() + "  ·  " + (regionRough ? "~" : "") + hours(e.getValue()), Typo.Role.BODY));
				ProgressBar pb = reg.add(new ProgressBar((float) (max <= 0 ? 0 : e.getValue() / max), Palette.Status.INFO::color));
				pb.tooltip = hours(e.getValue()) + (regionRough ? " (rough estimate, sharpens as you play)" : " (from your measured rates)");
			}
		}

		Card next = card("Next steps");
		int i = 1;
		for (PlanResult.NextStep s : r.nextSteps) {
			Icon ic = switch (s.kind()) {
				case SYPHON -> Icon.CHECK;
				case FUSE -> Icon.FUSION;
				case BOOSTER -> Icon.STAR;
				case SUGGEST -> Icon.SPARK;
				case GATHER -> Icon.PIN;
			};
			next.add(new NextRow(i++, ic, s.title(), s.detail()));
			if (s.kind() == PlanResult.StepKind.SUGGEST) {
				Button b = new Button("Add Max Hunter Fortune", Button.Style.TINTED);
				b.onClick(() -> addGoalToActive(Goal.stat("Hunting Fortune", 10)));
				next.add(b);
			}
		}
		if (r.nextSteps.isEmpty()) next.add(new Label("Nothing left to do. Well done!", Typo.Role.MUTED));

		Card set = card("Plan settings (estimates)");
		TextField hf = new TextField("0").maxLength(5);
		hf.value(String.valueOf(p.hunterFortune));
		hf.onSubmit(v -> {
			p.hunterFortune = parse(v);
			p.switchesFromGame = false;
			PlanStore.changed();
		});
		set.add(new SettingRow("Hunter Fortune", hunterFortuneNote(p) + " Enter to save", fixed(hf, 60)));
		double prc = dev.skyattribute.planner.Planner.pureReptileChance(d, StockStore.get());
		set.add(new SettingRow("Pure Reptile", "From your Crocodile level in My Shards (2 % per level, assumed). Only for fusions with reptile shards",
				new Label(prc <= 0 ? "off" : Fmt.num(prc * 100) + " %", Typo.Role.MUTED)));
		TextField hl = new TextField("0").maxLength(3);
		hl.value(String.valueOf(p.huntingLevel));
		hl.onSubmit(v -> {
			p.huntingLevel = parse(v);
			p.switchesFromGame = false;
			PlanStore.changed();
		});
		set.add(new SettingRow("My Hunting level", "For syphon limits (Rare 10, Epic 15, Legendary 20). Enter to save", fixed(hl, 60)));
	}

	/** Rate gemessen oder von Hand gesetzt? (Sonst ist die Zeit grob.) */
	static boolean rateKnown(String id) {
		var ps = PlaystyleStore.get();
		return ps.measuredRates.containsKey(id) || ps.customRates.containsKey(id);
	}

	/** Woher Hunter Fortune kommt: gelesen (wo, wann), von Hand, oder nur aus den Attributen. */
	static String hunterFortuneNote(PlanProfile p) {
		var s = dev.skyattribute.config.GameStore.state();
		if (!p.switchesFromGame) return "Set by hand. Plus your Hunter Fortune attributes. Changes time only.";
		if (s.hunterFortune >= 0 && s.hunterFortuneTime > 0) {
			return "Read from " + s.hunterFortuneSource + ", " + ProfilePage.ago(s.hunterFortuneTime) + ". Changes time only.";
		}
		return "Not read yet: the planner uses only what your attributes give (marked as estimate). Changes time only.";
	}

	private void gather(PlanResult r) {
		if (r.plan.collect.isEmpty()) {
			right.add(add(new EmptyState(Icon.PIN, "Nothing to gather", "Everything comes from your stock or fusions.", null)));
			return;
		}
		String region = null;
		Card c = null;
		for (Plan.Collect col : r.plan.collect) {
			if (!col.region().equals(region)) {
				region = col.region();
				c = card(region);
			}
			c.add(new GatherRow(col));
		}
	}

	private void fuse(PlanResult r) {
		if (r.plan.steps.isEmpty()) {
			right.add(add(new EmptyState(Icon.FUSION, "No fusions needed", "Your goals need no fusions right now.", null)));
			return;
		}
		Card c = card("Fusion steps, bottom up");
		c.add(new Label("Do them in this order. \"Done\" takes the shards from your stock and adds the result.", Typo.Role.MUTED).wrap());
		for (Plan.Step s : r.plan.steps) c.add(new FuseRow(s));
	}

	private void syphon(ShardData d, PlanResult r) {
		if (r.syphon.isEmpty()) {
			right.add(add(new EmptyState(Icon.CHECK, "Nothing to syphon yet", "Once you have enough shards, they show up here.", null)));
			return;
		}
		Card c = card("You can syphon now");
		for (PlanResult.Syphon s : r.syphon) c.add(new SyphonRow(d, s));
	}

	private static Widget fixed(Widget w, int width) {
		return new Panel() {
			{
				add(w);
			}

			@Override
			public int preferredWidth() {
				return width;
			}

			@Override
			public int preferredHeight() {
				return Ui.CONTROL_H;
			}

			@Override
			protected void layout() {
				w.bounds(b);
			}
		};
	}

	static String hours(double h) {
		if (h < 1.0 / 60) return "under a minute";
		if (h < 1) return Math.round(h * 60) + " min";
		return String.format(Locale.ROOT, "%.1f h", h);
	}

	private static int parse(String v) {
		try {
			return Math.max(0, Integer.parseInt(v.trim()));
		} catch (NumberFormatException e) {
			return 0;
		}
	}

	private static double parseD(String v) {
		try {
			return Double.parseDouble(v.trim().replace(',', '.'));
		} catch (NumberFormatException e) {
			return 0;
		}
	}

	// ------------------------------------------------------------------ Layout

	@Override
	protected void layout() {
		ShardData d = ShardDb.get();
		if (d == null) {
			for (Widget w : children) w.bounds(b);
			contentHeight = 0;
			return;
		}
		boolean two = b.w() >= 560;
		int lw = two ? Math.min(240, b.w() / 3) : b.w();
		leftCol = new Rect(b.x(), b.y(), lw, 0);
		int rx = two ? b.x() + lw + Ui.GAP : b.x();
		int rw = two ? b.w() - lw - Ui.GAP : b.w();

		if (PlanStore.active().goals.isEmpty()) {
			EmptyState es = (EmptyState) children.get(0);
			es.bounds(new Rect(b.x(), b.y(), b.w(), 200));
			int y = b.y() + 200;
			for (Widget bt : right) {
				int w = bt.preferredWidth();
				bt.bounds(new Rect(b.x() + (b.w() - w) / 2, y, w, Ui.CONTROL_H));
				y += Ui.CONTROL_H + Ui.S8;
			}
			int w = addGoal.preferredWidth();
			addGoal.bounds(new Rect(b.x() + (b.w() - w) / 2, y + Ui.S8, w, Ui.CONTROL_H));
			contentHeight = y + Ui.S8 + Ui.CONTROL_H - b.y();
			return;
		}

		int ly = b.y();
		for (GoalCard gc : goalCards) {
			gc.bounds(new Rect(b.x(), ly, lw, GoalCard.H));
			ly += GoalCard.H + Ui.S8;
		}
		addGoal.bounds(new Rect(b.x(), ly, lw, Ui.CONTROL_H));
		ly += Ui.CONTROL_H + Ui.GAP;

		int ry = two ? b.y() : ly;
		tabs.bounds(new Rect(rx, ry, rw, Tabs.H));
		ry += Tabs.H + Ui.GAP;
		rightCol = new Rect(rx, ry, rw, 0);
		for (Widget w : right) {
			if (w instanceof Card c) {
				int inner = rw - 2 * Ui.PAD;
				int h = 0;
				for (Widget k : c.children()) h += rowHeight(k, inner) + Ui.S4;
				c.bounds(new Rect(rx, ry, rw, c.heightFor(Math.max(0, h - Ui.S4))));
				Rect body = c.body();
				int cy = body.y();
				for (Widget k : c.children()) {
					int kh = rowHeight(k, inner);
					if (k instanceof Button bt) {
						int bw = bt.preferredWidth();
						k.bounds(new Rect(body.x(), cy, bw, kh));
					} else if (k instanceof GatherRow || k instanceof FuseRow || k instanceof SyphonRow || k instanceof NextRow) {
						k.bounds(new Rect(body.x() - Ui.S4, cy, body.w() + Ui.S8, kh));
					} else {
						k.bounds(new Rect(body.x(), cy, body.w(), kh));
					}
					cy += kh + Ui.S4;
				}
				ry += c.bounds().h() + Ui.GAP;
			} else {
				w.bounds(new Rect(rx, ry, rw, 180));
				ry += 180 + Ui.GAP;
			}
		}
		contentHeight = Math.max(ly, ry) - b.y();
	}

	private static int rowHeight(Widget k, int w) {
		if (k instanceof Label l) return l.heightFor(w);
		if (k instanceof ProgressBar) return ProgressBar.H + 2;
		if (k instanceof SettingRow sr) return sr.height();
		if (k instanceof NextRow) return NextRow.H;
		if (k instanceof GatherRow || k instanceof FuseRow || k instanceof SyphonRow) return 28;
		return Ui.CONTROL_H;
	}

	// ------------------------------------------------------------------ Zeichnen

	@Override
	public void render(Ctx x) {
		boolean fresh = PlanCache.poll();
		if (ShardDb.state() != shownState || PlanStore.revision() != seenRevision || PlanCache.version() != seenVersion || fresh) rebuild();
		renderChildren(x);
	}

	@Override
	public void shown() {
		rebuild();
	}

	// ------------------------------------------------------------------ Zeilen und Karten

	/** Ziel als Karte: Name, Fortschritt, Menü (Level, Shards wählen, pausieren, hoch/runter, löschen). */
	private final class GoalCard extends Panel {
		static final int H = 54;
		private final Goal goal;
		private final IconButton menu = new IconButton(Icon.SLIDERS, "Goal options");
		private final ProgressBar bar;
		private String label = "", pct = "";

		GoalCard(Goal goal, PlanResult r) {
			this.goal = goal;
			double p = r == null ? 0 : r.goalProgress.getOrDefault(goal.id, 0.0);
			bar = add(new ProgressBar((float) p));
			pct = Math.round(p * 100) + " %" + (goal.paused ? " · paused" : "") + (goal.onHud && !goal.paused ? " · on HUD" : "");
			add(menu);
			menu.onClick(this::openMenu);
		}

		@Override
		protected void layout() {
			ShardData d = ShardDb.get();
			label = d == null ? "" : Typo.fit(goal.label(d), b.w() - 2 * Ui.S12 - Ui.CONTROL_H, Typo.Role.BODY);
			menu.bounds(new Rect(b.right() - Ui.S8 - Ui.CONTROL_H, b.y() + 6, Ui.CONTROL_H, Ui.CONTROL_H));
			bar.bounds(new Rect(b.x() + Ui.S12, b.bottom() - 14, b.w() - 2 * Ui.S12, ProgressBar.H));
		}

		private void openMenu() {
			PlanProfile p = PlanStore.active();
			ShardData d = ShardDb.get();
			List<MenuOverlay.Item> items = new ArrayList<>();
			if (goal.type == Goal.Type.AMOUNT) {
				items.add(MenuOverlay.Item.of("Change amount…", Icon.SLIDERS, false, () -> ctx.overlays.open(new InputDialog("Amount", "How many to own",
						String.valueOf(goal.amount), v -> {
							goal.amount = Math.max(1, parse(v));
							PlanStore.changed();
						}))));
			} else {
				items.add(MenuOverlay.Item.of("Change level… (" + goal.level + ")", Icon.SLIDERS, false, () -> ctx.overlays.open(new InputDialog("Target level",
						"1 to 10", String.valueOf(goal.level), v -> {
							goal.level = Math.max(1, Math.min(10, parse(v)));
							PlanStore.changed();
						}))));
			}
			if ((goal.type == Goal.Type.STAT || goal.type == Goal.Type.GROUP) && d != null) {
				items.add(MenuOverlay.Item.of("Choose shards…", Icon.SHARD, false, () -> {
					CostTable t = FusionService.table(d, PlaystyleStore.get());
					if (t == null) {
						ctx.overlays.toast("Still calculating, try again in a moment", Icon.INFO, Palette.Status.INFO);
						return;
					}
					ctx.overlays.open(new StatGoalDialog(d, t, goal, StockStore.get().snapshot(), PlanStore::changed));
				}));
			}
			if (goal.type == Goal.Type.ATTRIBUTE || goal.type == Goal.Type.AMOUNT) {
				items.add(MenuOverlay.Item.of("Open shard page", Icon.CHEVRON_RIGHT, false, () -> nav.openShard(goal.key)));
			}
			items.add(MenuOverlay.Item.of(goal.onHud ? "Hide from HUD" : "Show on HUD", Icon.PIN, goal.onHud, () -> {
				goal.onHud = !goal.onHud;
				PlanStore.changed();
				ctx.overlays.toast(goal.onHud ? "Shown on the HUD" : "Hidden from the HUD", Icon.CHECK, Palette.Status.SUCCESS);
			}));
			items.add(MenuOverlay.Item.of(goal.paused ? "Resume" : "Pause", Icon.CHECK, false, () -> {
				goal.paused = !goal.paused;
				PlanStore.changed();
			}));
			int i = p.goals.indexOf(goal);
			if (i > 0) items.add(MenuOverlay.Item.of("Move up", Icon.CHEVRON_LEFT, false, () -> {
				p.goals.remove(goal);
				p.goals.add(i - 1, goal);
				PlanStore.changed();
			}));
			if (i < p.goals.size() - 1) items.add(MenuOverlay.Item.of("Move down", Icon.CHEVRON_DOWN, false, () -> {
				p.goals.remove(goal);
				p.goals.add(i + 1, goal);
				PlanStore.changed();
			}));
			items.add(MenuOverlay.Item.separator());
			items.add(MenuOverlay.Item.action("Delete goal", Icon.CROSS, () -> {
				p.goals.remove(goal);
				PlanStore.changed();
			}));
			ctx.overlays.open(new MenuOverlay(menu.bounds(), items, null));
		}

		@Override
		public void render(Ctx x) {
			x.c.pushAlpha(goal.paused ? 0.55f : 1f);
			x.c.card(b, Palette.surface());
			x.c.text(label, b.x() + Ui.S12, b.y() + 12, Typo.Role.BODY, Palette.text1());
			x.c.text(pct, b.x() + Ui.S12, b.y() + 26, Typo.Role.MUTED, Palette.text2());
			renderChildren(x);
			x.c.popAlpha();
		}
	}

	/** Schritt der empfohlenen Reihenfolge. */
	private static final class NextRow extends Widget {
		static final int H = 30;
		private final int n;
		private final Icon icon;
		private final String title, detail;
		private String t1 = "", t2 = "";

		NextRow(int n, Icon icon, String title, String detail) {
			this.n = n;
			this.icon = icon;
			this.title = title;
			this.detail = detail == null ? "" : detail;
		}

		@Override
		protected void layout() {
			t1 = Typo.fit(n + ". " + title, b.w() - 26, Typo.Role.BODY);
			t2 = Typo.fit(detail, b.w() - 26, Typo.Role.MUTED);
		}

		@Override
		public void render(Ctx x) {
			x.c.round(b.x() + 4, b.y() + 4, 16, 16, Ui.R_SMALL, Palette.accentSoft());
			x.c.icon(icon, b.x() + 7.5f, b.y() + 7.5f, 1, Palette.accentText());
			x.c.text(t1, b.x() + 26, b.y() + 4, Typo.Role.BODY, Palette.text1());
			x.c.text(t2, b.x() + 26, b.y() + 16, Typo.Role.MUTED, Palette.text2());
		}
	}

	/** Sammel-Zeile: Shard, Menge, have, Art und Ort; − und + tragen den Bestand ein. */
	private final class GatherRow extends Panel {
		private final Plan.Collect col;
		private final IconButton minus = new IconButton(Icon.MINUS, "One less in stock");
		private final IconButton plus = new IconButton(Icon.PLUS, "One more in stock (I caught one)");
		private final IconButton way = new IconButton(Icon.PIN, "Show the way (in the game: line, arrow and marked mobs)");
		private String line1 = "", line2 = "";

		GatherRow(Plan.Collect col) {
			this.col = col;
			add(minus);
			add(plus);
			add(way);
			way.onClick(() -> {
				dev.skyattribute.gui.guide.GuideRuntime.showTheWay(col.shard().id());
				ctx.overlays.toast("Way to " + col.shard().name() + " on (key J turns it off)", Icon.PIN, Palette.Status.INFO);
			});
			minus.onClick(() -> StockStore.get().addCount(col.shard().id(), -1));
			plus.onClick(() -> StockStore.get().addCount(col.shard().id(), 1));
		}

		@Override
		protected void layout() {
			plus.bounds(new Rect(b.right() - Ui.CONTROL_H - 2, b.y() + 4, Ui.CONTROL_H, Ui.CONTROL_H));
			minus.bounds(new Rect(plus.bounds().x() - Ui.CONTROL_H - 2, b.y() + 4, Ui.CONTROL_H, Ui.CONTROL_H));
			way.bounds(new Rect(minus.bounds().x() - Ui.CONTROL_H - 6, b.y() + 4, Ui.CONTROL_H, Ui.CONTROL_H));
			int w = way.bounds().x() - b.x() - 30 - Ui.S8;
			line1 = Typo.fit(Fmt.thousands(col.amount()) + " × " + col.shard().name() + "   have " + StockStore.get().count(col.shard().id()), w, Typo.Role.BODY);
			boolean measured = PlaystyleStore.get().measuredRates.containsKey(col.shard().id())
					&& !PlaystyleStore.get().customRates.containsKey(col.shard().id());
			boolean rough = !rateKnown(col.shard().id());
			line2 = Typo.fit(col.kind() + (col.place() != null ? " · " + col.place() : "") + " · " + (rough ? "~" : "") + hours(col.hours())
					+ (measured ? " (measured)" : rough ? " (rough)" : ""),
					w, Typo.Role.MUTED);
		}

		@Override
		public void render(Ctx x) {
			ShardIcon.draw(x, col.shard(), new Rect(b.x() + 4, b.y() + 6, 16, 16));
			x.c.text(line1, b.x() + 28, b.y() + 4, Typo.Role.BODY, Palette.text1());
			x.c.text(line2, b.x() + 28, b.y() + 16, Typo.Role.MUTED, Palette.text2());
			renderChildren(x);
		}
	}

	/** Fusion-Schritt mit "Done". */
	private final class FuseRow extends Panel {
		private final Plan.Step step;
		private final Button done = new Button("Done", Button.Style.TINTED);
		private String line = "";

		FuseRow(Plan.Step step) {
			this.step = step;
			add(done);
			StockStore st = StockStore.get();
			boolean enough = step.a() == step.b() ? st.count(step.a().id()) >= step.consumeA() + step.consumeB()
					: st.count(step.a().id()) >= step.consumeA() && st.count(step.b().id()) >= step.consumeB();
			done.enabled = enough;
			done.tooltip = enough ? "Take the shards from your stock and add the result" : "Not enough shards in your stock yet";
			done.onClick(() -> {
				if (Actions.fuseDone(StockStore.get(), step)) ctx.overlays.toast("Fused " + step.result().name(), Icon.CHECK, Palette.Status.SUCCESS);
			});
		}

		@Override
		protected void layout() {
			done.bounds(new Rect(b.right() - 56, b.y() + 4, 54, Ui.CONTROL_H));
			line = Typo.fit(step.toString(), done.bounds().x() - b.x() - 36, Typo.Role.BODY);
		}

		@Override
		public void render(Ctx x) {
			ShardIcon.draw(x, step.result(), new Rect(b.x() + 4, b.y() + 6, 16, 16));
			x.c.text(line, b.x() + 28, b.y() + 10, Typo.Role.BODY, Palette.text1());
			renderChildren(x);
		}
	}

	/** Syphon mit "Done". */
	private final class SyphonRow extends Panel {
		private final ShardData d;
		private final PlanResult.Syphon s;
		private final Button done = new Button("Done", Button.Style.TINTED);
		private String line = "";

		SyphonRow(ShardData d, PlanResult.Syphon s) {
			this.d = d;
			this.s = s;
			add(done);
			done.tooltip = "Raise the level and take the shards from your stock";
			done.onClick(() -> {
				if (Actions.syphonDone(StockStore.get(), d, s.shard(), s.to())) {
					ctx.overlays.toast(s.shard().attributeName() + " is now level " + s.to(), Icon.CHECK, Palette.Status.SUCCESS);
				}
			});
		}

		@Override
		protected void layout() {
			done.bounds(new Rect(b.right() - 56, b.y() + 4, 54, Ui.CONTROL_H));
			line = Typo.fit(s.shard().attributeName() + ": level " + s.from() + " → " + s.to() + " (uses " + s.shards() + " " + s.shard().name() + ")"
					+ (s.huntingLevelOk() ? "" : " · Hunting level too low"), done.bounds().x() - b.x() - 36, Typo.Role.BODY);
		}

		@Override
		public void render(Ctx x) {
			ShardIcon.draw(x, s.shard(), new Rect(b.x() + 4, b.y() + 6, 16, 16));
			x.c.text(line, b.x() + 28, b.y() + 10, Typo.Role.BODY, s.huntingLevelOk() ? Palette.text1() : Argb.mix(Palette.text1(), Palette.theme().warning(), 0.6f));
			renderChildren(x);
		}
	}
}
