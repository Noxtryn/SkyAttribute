package dev.skyattribute.gui.page;

import dev.skyattribute.config.GameStore;
import dev.skyattribute.config.PlanStore;
import dev.skyattribute.config.StockStore;
import dev.skyattribute.data.Shard;
import dev.skyattribute.data.ShardData;
import dev.skyattribute.data.ShardDb;
import dev.skyattribute.fusion.Plan;
import dev.skyattribute.gui.DashboardPage;
import dev.skyattribute.gui.Nav;
import dev.skyattribute.gui.PlanCache;
import dev.skyattribute.gui.hud.HudState;
import dev.skyattribute.hunt.HuntText;
import dev.skyattribute.hunt.Trap;
import dev.skyattribute.planner.Goal;
import dev.skyattribute.planner.PlanProfile;
import dev.skyattribute.planner.PlanResult;
import dev.skyattribute.planner.Templates;
import dev.skyattribute.ui.Icon;
import dev.skyattribute.ui.Palette;
import dev.skyattribute.ui.Rect;
import dev.skyattribute.ui.Typo;
import dev.skyattribute.ui.Ui;
import dev.skyattribute.ui.widget.Button;
import dev.skyattribute.ui.widget.Card;
import dev.skyattribute.ui.widget.Ctx;
import dev.skyattribute.ui.widget.Dropdown;
import dev.skyattribute.ui.widget.EmptyState;
import dev.skyattribute.ui.widget.Label;
import dev.skyattribute.ui.widget.ListRow;
import dev.skyattribute.ui.widget.ProgressBar;
import dev.skyattribute.ui.widget.Widget;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Home: Fortschritt des aktiven Plans, die ersten drei nächsten Schritte, zuletzt Eingetragenes und "On this island"
 * (Region bis zur HUD-Phase von Hand gewählt). Ohne Ziele: Einstieg "Pick a goal" mit drei Vorlagen.
 */
public final class HomePage extends Page {
	private final Nav nav;
	private final List<Card> cards = new ArrayList<>();
	private final List<List<Widget>> cardRows = new ArrayList<>();
	private EmptyState empty;
	private final List<Button> starters = new ArrayList<>();
	private int seenVersion = -1, seenPlan = -1, seenStock = -1, seenTraps = -1;
	private ShardDb.State shownState;
	/** Gewählte Region für "On this island" (nur im Speicher, bis das HUD die Insel erkennt). */
	private static String region;

	public HomePage(Ctx ctx, Nav nav) {
		super(ctx);
		this.nav = nav;
		rebuild();
	}

	@Override
	public String subtitle() {
		return "Plan \"" + PlanStore.active().name + "\"";
	}

	private Card card(String title) {
		Card c = add(new Card(title));
		cards.add(c);
		cardRows.add(new ArrayList<>());
		return c;
	}

	private <T extends Widget> T row(Card c, T w) {
		c.add(w);
		cardRows.get(cards.indexOf(c)).add(w);
		return w;
	}

	private final List<Tile> tiles = new ArrayList<>();

	private Tile tile(DashboardPage page, String title) {
		Tile t = add(new Tile(page, title));
		t.onClick(() -> nav.open(page, null));
		tiles.add(t);
		return t;
	}

	private void rebuild() {
		children.clear();
		cards.clear();
		cardRows.clear();
		starters.clear();
		tiles.clear();
		empty = null;
		shownState = ShardDb.state();
		seenVersion = PlanCache.version();
		seenPlan = PlanStore.revision();
		seenStock = StockStore.get().revision();
		seenTraps = GameStore.state().traps.savedRevision();
		ShardData d = ShardDb.get();
		if (d == null) {
			empty = add(new EmptyState(Icon.HOME, "Loading shard data", "One moment…", null));
			requestLayout();
			return;
		}
		PlanProfile p = PlanStore.active();
		dev.skyattribute.config.Settings st = dev.skyattribute.config.Settings.get();
		if (!st.expertMode && !st.onboarded) {
			onboarding(d, p);
			requestLayout();
			return;
		}
		if (!st.expertMode && !p.goals.isEmpty()) {
			simple(d, p);
			requestLayout();
			return;
		}
		if (p.goals.isEmpty() && fullCount() > 0) {
			// noch kein Ziel, aber das Spiel sagt, dass eine Falle voll ist: das ist der nächste Schritt
			Card next = card("Next steps");
			trapRows(next);
			row(next, new Label("No goal yet. Pick one in the Planner to see what to catch.", Typo.Role.MUTED).wrap());
			Button open = row(next, new Button("Open the Planner", Button.Style.PLAIN));
			open.onClick(() -> nav.open(DashboardPage.PLANNER, null));
			requestLayout();
			return;
		}
		if (p.goals.isEmpty()) {
			empty = add(new EmptyState(Icon.TARGET, "Pick a goal", "Start with one of these, or open the Planner for more.", null));
			for (Templates.Template t : Templates.starters(d)) {
				Button b = add(new Button(t.name(), Button.Style.TINTED));
				b.onClick(() -> {
					PlannerPage.addGoalToActive(t.make().get());
					nav.open(DashboardPage.PLANNER, null);
				});
				starters.add(b);
			}
			Button open = add(new Button("Open the Planner", Button.Style.PLAIN));
			open.onClick(() -> nav.open(DashboardPage.PLANNER, null));
			starters.add(open);
			requestLayout();
			return;
		}
		PlanResult r = PlanCache.result();

		// the tiles: everything important at a glance (redesign R3)
		int active = 0;
		for (Goal g : p.goals) if (!g.paused) active++;
		Tile plan = tile(DashboardPage.PLANNER, "Plan").caption(active + " goal" + (active == 1 ? "" : "s") + (p.goals.size() > active ? " · " + (p.goals.size() - active) + " paused" : ""));
		if (r == null) plan.value("…");
		else plan.value(Math.round(r.totalProgress * 100) + " %").progress((float) r.totalProgress);
		PlanResult.NextStep first = r == null || r.nextSteps.isEmpty() ? null : r.nextSteps.get(0);
		tile(first != null && first.kind() == PlanResult.StepKind.FUSE ? DashboardPage.FUSION : DashboardPage.PLANNER, "Next")
				.value(r == null ? "…" : r.nextSteps.isEmpty() ? "Done" : String.valueOf(r.nextSteps.size())).caption(first == null ? "Nothing left to do" : first.title());
		StockStore stock = StockStore.get();
		tile(DashboardPage.MY_SHARDS, "My Shards").value(String.valueOf(stock.kinds())).caption(stock.total() + " shards in all");
		int full = fullCount();
		Tile traps = tile(DashboardPage.HUD, "Traps").value(full > 0 ? full + " full" : "OK").caption(full > 0 ? "Empty them" : "No full trap");
		if (full > 0) traps.valueColor(Palette.theme().warning());

		Card goals = card("Goal progress");
		for (Goal g : p.goals) {
			double pr = r == null ? 0 : r.goalProgress.getOrDefault(g.id, 0.0);
			row(goals, new Label(g.label(d) + "  ·  " + Math.round(pr * 100) + " %" + (g.paused ? " · paused" : ""), Typo.Role.BODY));
			row(goals, new ProgressBar((float) pr));
		}
		if (r != null) row(goals, new Label("Whole plan: " + Math.round(r.totalProgress * 100) + " % (by effort)", Typo.Role.MUTED));

		Card next = card("Next steps");
		trapRows(next);
		if (r == null) row(next, new Label("Calculating…", Typo.Role.MUTED));
		else {
			int i = 0;
			for (PlanResult.NextStep s : r.nextSteps) {
				if (i++ >= 3) break;
				ListRow lr = row(next, new ListRow(Icon.CHEVRON_RIGHT, Palette::accent, s.title(), null).chevron());
				lr.tooltip = s.detail();
				lr.onClick(() -> nav.open(DashboardPage.PLANNER, null));
			}
			if (r.nextSteps.isEmpty()) row(next, new Label("Nothing left to do.", Typo.Role.MUTED));
		}

		Card recent = card("Recent changes");
		List<StockStore.Change> ch = StockStore.get().recent();
		if (ch.isEmpty()) row(recent, new Label("Nothing entered yet. Use My Shards or the Planner to record shards.", Typo.Role.MUTED).wrap());
		for (int i = 0; i < Math.min(5, ch.size()); i++) {
			StockStore.Change c = ch.get(i);
			Shard s = d.byId(c.shardId());
			String what = (s != null ? s.name() : c.shardId()) + (c.level() ? " level " : ": ") + c.from() + " → " + c.to();
			ListRow lr = row(recent, new ListRow(c.level() ? Icon.STAR : Icon.BOX, Palette::accent, what, ago(c.time())));
			lr.onClick(() -> nav.openShard(c.shardId()));
		}

		Card island = card("On this island");
		Set<String> regions = new LinkedHashSet<>();
		if (r != null) for (Plan.Collect c : r.plan.collect) regions.add(c.region());
		if (regions.isEmpty()) {
			row(island, new Label("Nothing to gather for your plan.", Typo.Role.MUTED).wrap());
		} else {
			List<String> list = new ArrayList<>(regions);
			if (region == null || !regions.contains(region)) region = list.get(0);
			Dropdown dd = row(island, new Dropdown(list.toArray(String[]::new), list.indexOf(region), i -> {
				region = list.get(i);
				rebuild();
			}).icon(Icon.PIN));
			dd.tooltip = "Choose where you are (automatic in a later version)";
			for (Plan.Collect c : r.plan.collect) {
				if (!c.region().equals(region)) continue;
				ListRow lr = row(island, new ListRow(Icon.SHARD, () -> dev.skyattribute.ui.widget.ShardIcon.rarityColor(c.shard()),
						c.shard().name(), c.amount() + " to collect"));
				lr.onClick(() -> nav.openShard(c.shard().id()));
			}
		}
		requestLayout();
	}

	// ------------------------------------------------------------------ Einfach-Modus (Phase 12)

	/** Erster Start in drei Schritten: Ziel wählen, Bestand zeigen, dem HUD folgen. */
	private static int step = 1;

	private void onboarding(ShardData d, PlanProfile p) {
		if (step == 1 && !p.goals.isEmpty()) step = 2;
		Card c = card("Getting started · step " + step + " of 3");
		switch (step) {
			case 1 -> {
				row(c, new Label("What do you want to reach?", Typo.Role.HEADING));
				row(c, new Label("Pick one goal. You can add more later, or just tell the assistant what you want.", Typo.Role.MUTED).wrap());
				for (Templates.Template t : Templates.starters(d)) {
					Button b = row(c, new Button(t.name(), Button.Style.TINTED));
					b.onClick(() -> {
						PlannerPage.addGoalToActive(t.make().get());
						step = 2;
						rebuild();
					});
				}
				Button ask = row(c, new Button("Ask the assistant instead", Button.Style.PLAIN).icon(Icon.SPARK));
				ask.onClick(() -> {
					dev.skyattribute.config.Settings.get().assistantOpen = true;
					dev.skyattribute.config.Settings.changed();
					step = 2;
				});
			}
			case 2 -> {
				row(c, new Label("Show me what you have", Typo.Role.HEADING));
				row(c, new Label("Open your Hunting Box in the game. The mod reads your shards by itself – nothing to type.", Typo.Role.MUTED).wrap());
				Button open = row(c, new Button("Open Hunting Box", Button.Style.FILLED).icon(Icon.BOX));
				open.onClick(() -> {
					net.minecraft.client.Minecraft mc = net.minecraft.client.Minecraft.getInstance();
					step = 3;
					if (mc.player == null || mc.getConnection() == null) {
						ctx.overlays.toast("Join SkyBlock first, then open it there", Icon.INFO, Palette.Status.INFO);
						rebuild();
						return;
					}
					mc.getConnection().sendCommand(ProfilePage.HUNTING_BOX_COMMAND);
				});
				Button skip = row(c, new Button("Later", Button.Style.PLAIN));
				skip.onClick(() -> {
					step = 3;
					rebuild();
				});
			}
			default -> {
				row(c, new Label("Done – follow the HUD", Typo.Role.HEADING));
				row(c, new Label("In the game a small card shows what to catch next and how many. Press J to see the way to it. "
						+ "Press K to come back here.", Typo.Role.MUTED).wrap());
				Button done = row(c, new Button("Let's go", Button.Style.FILLED));
				done.onClick(() -> {
					dev.skyattribute.config.Settings.get().onboarded = true;
					dev.skyattribute.config.Settings.changed();
					step = 1;
				});
			}
		}
	}

	/** Home im Einfach-Modus: die nächste Handlung als ein Satz, "Show the way", darunter klein Fortschritt und was danach kommt. */
	private void simple(ShardData d, PlanProfile p) {
		PlanResult r = PlanCache.result();
		Card c = card("Next");
		if (r == null) {
			row(c, new Label("Working out your plan…", Typo.Role.MUTED));
			return;
		}
		NextAction plan = nextAction(r);
		List<Trap> fullNow = fullTraps();
		int fullN = fullCount();
		// eine volle Falle (laut Spiel) geht vor; was der Plan will, kommt danach. Nennt das Spiel nur die Zahl (HUNT-Zeile): "Collect 2 full traps"
		NextAction a = fullN == 0 ? plan : new NextAction(fullNow.isEmpty() ? HuntText.collectStep(fullN) + " – the game says so"
				: HuntText.emptyStepAt(fullNow.get(0)) + " – the game says it is full",
				HuntText.COLLECT_HINT + (fullNow.isEmpty() ? "" : " Or press J on that island; the guide leads you to it."), null,
				plan.sentence().startsWith("All done") ? "" : plan.sentence());
		row(c, new Label(a.sentence(), Typo.Role.HEADING).wrap());
		if (!a.explain().isEmpty()) row(c, new Label(a.explain(), Typo.Role.MUTED).wrap());
		if (!fullNow.isEmpty()) {
			Button trapWay = row(c, new Button("Show the way", Button.Style.FILLED).icon(Icon.PIN));
			trapWay.onClick(() -> {
				if (!dev.skyattribute.gui.guide.GuideRuntime.on()) dev.skyattribute.gui.guide.GuideRuntime.toggle();
				net.minecraft.client.Minecraft.getInstance().gui.setScreen(null);
			});
		}
		if (a.shardId() != null) {
			Button way = row(c, new Button("Show the way", Button.Style.FILLED).icon(Icon.PIN));
			way.onClick(() -> {
				dev.skyattribute.gui.guide.GuideRuntime.showTheWay(a.shardId());
				net.minecraft.client.Minecraft.getInstance().gui.setScreen(null);
			});
		}
		row(c, new Label("Plan " + Math.round(r.totalProgress * 100) + " % done", Typo.Role.MUTED));
		row(c, new ProgressBar((float) r.totalProgress));
		if (!a.after().isEmpty()) row(c, new Label("After that: " + a.after(), Typo.Role.MUTED).wrap());
	}

	/** "Empty trap #2 (Galatea)" für die erste volle Falle, "Collect 2 full traps" bei nur der Zahl (HUNT-Zeile), sonst "". */
	public static String trapStep() {
		List<Trap> f = fullTraps();
		if (!f.isEmpty()) return HuntText.emptyStepAt(f.get(0));
		int n = fullCount();
		return n > 0 ? HuntText.collectStep(n) : "";
	}

	/** Volle Fallen insgesamt: einzeln bekannte oder die Zahl der HUNT-Zeile. */
	private static int fullCount() {
		return GameStore.state().traps.fullCount();
	}

	/** Volle Fallen laut Spiel (die Insel, auf der man ist, zuerst). */
	private static List<Trap> fullTraps() {
		return GameStore.state().traps.fullTraps(HudState.islandName(ShardDb.get()));
	}

	/**
	 * Bis zu drei Zeilen "Empty trap #2 (Galatea) · full" in "Next steps", dazu "Collect 2 full traps", wenn das Spiel nur die Zahl nennt
	 * (HUNT-Zeile); ein Klick öffnet das Profil (dort stehen alle Fallen).
	 */
	private void trapRows(Card c) {
		List<Trap> full = fullTraps();
		int i = 0;
		for (Trap t : full) {
			if (i++ >= 3) break;
			ListRow lr = row(c, new ListRow(Icon.CHECK, Palette::accent, HuntText.emptyStepAt(t), "full").chevron());
			lr.tooltip = "The game says this trap is full. " + HuntText.COLLECT_HINT + " Or press J on that island.";
			lr.onClick(() -> nav.open(DashboardPage.PROFILE, null));
		}
		int more = fullCount() - full.size();
		if (more > 0) {
			ListRow lr = row(c, new ListRow(Icon.CHECK, Palette::accent, HuntText.collectStep(more), "full").chevron());
			lr.tooltip = "The HUNT line in chat says so; it names no trap numbers. " + HuntText.COLLECT_HINT;
			lr.onClick(() -> nav.open(DashboardPage.PROFILE, null));
		}
	}

	/** Satz, kurze Erklärung (Fachbegriff beim ersten Auftreten), Shard für den Weg, und was danach kommt. */
	public record NextAction(String sentence, String explain, String shardId, String after) {}

	public static NextAction nextAction(PlanResult r) {
		// eine Handlung, kein Tipp: was jetzt geht (Syphon, Fuse), sonst Sammeln; Verstärker-Tipps nur im Expert mode
		List<PlanResult.NextStep> steps = r.nextSteps.stream()
				.filter(x -> x.kind() != PlanResult.StepKind.SUGGEST && x.kind() != PlanResult.StepKind.BOOSTER).toList();
		if (steps.isEmpty()) return new NextAction("All done – your goals are reached.", "", null, "");
		PlanResult.NextStep s = steps.get(0);
		String after = steps.size() > 1 ? plain(steps.get(1)) : "";
		return switch (s.kind()) {
			case GATHER -> {
				Plan.Collect big = null;
				for (Plan.Collect c : r.plan.collect) if (c.region().equals(s.region()) && (big == null || c.amount() > big.amount())) big = c;
				String what = big == null ? s.detail() : round(big.amount()) + " " + big.shard().name();
				yield new NextAction("Go to " + s.region() + " and catch " + what, "", big == null ? null : big.shard().id(), after);
			}
			case SYPHON -> new NextAction(plain(s), "Syphon means: use shards you own to raise their attribute level.", null, after);
			case FUSE -> new NextAction(plain(s), "Fuse means: combine two kinds of shards at the Fusion Machine into a new one.", null, after);
			default -> new NextAction(plain(s), "", null, after);
		};
	}

	private static String plain(PlanResult.NextStep s) {
		return s.kind() == PlanResult.StepKind.GATHER ? "catch " + s.detail() + " on " + s.region() : s.title();
	}

	/** Gerundet: 763 → 760, 1234 → 1,200 (genau bis 100). */
	static String round(int n) {
		if (n <= 100) return String.valueOf(n);
		int step = n < 1000 ? 10 : 100;
		return String.format(java.util.Locale.ROOT, "%,d", Math.round(n / (double) step) * step);
	}

	private static String ago(long t) {
		long s = (System.currentTimeMillis() - t) / 1000;
		if (s < 60) return "just now";
		if (s < 3600) return (s / 60) + " min ago";
		return (s / 3600) + " h ago";
	}

	@Override
	protected void layout() {
		int x = b.x(), y = b.y(), w = b.w();
		if (empty != null) {
			empty.bounds(new Rect(x, y, w, starters.isEmpty() ? b.h() : 200));
			y += 200;
			for (Button bt : starters) {
				int bw = Math.max(180, bt.preferredWidth());
				bt.bounds(new Rect(x + (w - bw) / 2, y, bw, Ui.CONTROL_H));
				y += Ui.CONTROL_H + Ui.S8;
			}
			contentHeight = starters.isEmpty() ? 0 : y - b.y();
			return;
		}
		if (!tiles.isEmpty()) {
			int per = w >= 520 ? 4 : 2;
			int tw = (w - (per - 1) * Ui.GAP) / per;
			for (int i = 0; i < tiles.size(); i++) {
				tiles.get(i).bounds(new Rect(x + (i % per) * (tw + Ui.GAP), y + (i / per) * (Tile.H + Ui.GAP), tw, Tile.H));
			}
			y += ((tiles.size() + per - 1) / per) * (Tile.H + Ui.GAP);
		}
		boolean two = w >= 460 && cards.size() > 1;
		int colW = two ? (w - Ui.GAP) / 2 : w;
		int[] colY = {y, y};
		for (int i = 0; i < cards.size(); i++) {
			Card c = cards.get(i);
			int col = two ? (colY[0] <= colY[1] ? 0 : 1) : 0;
			int cx = x + col * (colW + Ui.GAP);
			int inner = colW - 2 * Ui.PAD;
			int h = 0;
			for (Widget k : cardRows.get(i)) h += rowH(k, inner) + Ui.S4;
			c.bounds(new Rect(cx, colY[col], colW, c.heightFor(Math.max(0, h - Ui.S4))));
			Rect body = c.body();
			int cy = body.y();
			for (Widget k : cardRows.get(i)) {
				int kh = rowH(k, inner);
				if (k instanceof ListRow) k.bounds(new Rect(body.x() - Ui.S4, cy, body.w() + Ui.S8, kh));
				else if (k instanceof Dropdown) k.bounds(new Rect(body.x(), cy, Math.min(body.w(), 200), kh));
				else if (k instanceof Button bt) k.bounds(new Rect(body.x(), cy, Math.min(body.w(), Math.max(160, bt.preferredWidth())), Ui.CONTROL_H));
				else k.bounds(new Rect(body.x(), cy, body.w(), kh));
				cy += kh + Ui.S4;
			}
			colY[col] += c.bounds().h() + Ui.GAP;
		}
		contentHeight = Math.max(colY[0], colY[1]) - b.y() - Ui.GAP;
	}

	private static int rowH(Widget k, int w) {
		if (k instanceof Label l) return l.heightFor(w);
		if (k instanceof ProgressBar) return ProgressBar.H + 4;
		if (k instanceof ListRow) return Ui.ROW_H;
		if (k instanceof Button) return Ui.CONTROL_H + 2;
		return Ui.CONTROL_H;
	}

	@Override
	public void render(Ctx x) {
		boolean fresh = PlanCache.poll();
		if (fresh || ShardDb.state() != shownState || PlanCache.version() != seenVersion || PlanStore.revision() != seenPlan
				|| StockStore.get().revision() != seenStock || GameStore.state().traps.savedRevision() != seenTraps) {
			rebuild();
		}
		renderChildren(x);
	}

	@Override
	public void shown() {
		rebuild();
	}
}
