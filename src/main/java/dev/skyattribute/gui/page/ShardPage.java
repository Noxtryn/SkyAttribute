package dev.skyattribute.gui.page;

import dev.skyattribute.config.Favorites;
import dev.skyattribute.data.Effect;
import dev.skyattribute.data.Recipes;
import dev.skyattribute.data.Shard;
import dev.skyattribute.data.ShardData;
import dev.skyattribute.data.ShardDb;
import dev.skyattribute.data.ShardQuery;
import dev.skyattribute.data.Source;
import dev.skyattribute.gui.Nav;
import dev.skyattribute.ui.Argb;
import dev.skyattribute.ui.Icon;
import dev.skyattribute.ui.Palette;
import dev.skyattribute.ui.Rect;
import dev.skyattribute.ui.Typo;
import dev.skyattribute.ui.Ui;
import dev.skyattribute.ui.widget.Badge;
import dev.skyattribute.ui.widget.Button;
import dev.skyattribute.ui.widget.Card;
import dev.skyattribute.ui.widget.Ctx;
import dev.skyattribute.ui.widget.EmptyState;
import dev.skyattribute.ui.widget.IconButton;
import dev.skyattribute.ui.widget.Label;
import dev.skyattribute.ui.widget.ListRow;
import dev.skyattribute.ui.widget.ScrollArea;
import dev.skyattribute.ui.widget.ShardIcon;
import dev.skyattribute.ui.widget.Slider;
import dev.skyattribute.ui.widget.TextField;
import dev.skyattribute.ui.widget.Widget;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ConfirmLinkScreen;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * Alles über einen Shard auf einer Seite: Kopf, Attribut mit Level-Regler, Leveln, Fundorte, "Made from", "Used in",
 * Eigenschaften. Texte entstehen aus unseren Daten. Jeder genannte Shard ist anklickbar.
 * Viele Shards haben tausende Paare: zuerst die Regel, darunter eine durchsuchbare Liste, die nur Sichtbares zeichnet.
 */
public final class ShardPage extends Page {
	private static final int MAX_W = 700, LIST_H = 198;
	private final Nav nav;
	private String requested;
	private Shard shard;
	private ShardDb.State shownState;
	private EmptyState stateView;

	// Kopf
	private final IconButton star = new IconButton(Icon.STAR_OUTLINE, "Favourite");
	private final Button wiki = new Button("Open wiki", Button.Style.TINTED).icon(Icon.EXTERNAL);
	private final Button plan = new Button("Add to plan", Button.Style.PLAIN).icon(Icon.TARGET);
	private final Button fusionPath = new Button("Fusion path", Button.Style.PLAIN).icon(Icon.FUSION);
	// Mein Fortschritt (Bestand von Hand, später aus der Hunting Box)
	private Card progressCard;
	private IconButton countMinus, countPlus;
	private dev.skyattribute.ui.widget.Pressable countValue;
	private dev.skyattribute.ui.widget.Stepper levelStep;
	private final List<Badge> headBadges = new ArrayList<>();
	private String familiesText = "";
	private Rect head = Rect.ZERO;

	// Attribut
	private Card attrCard;
	private Label effectText;
	private Slider level;
	private int levelValue = 10;
	private final List<String[]> effectLines = new ArrayList<>(); // Stat, Wert, Bedingung

	// Leveln
	private Card levelCard;

	// How to get
	private Card getCard;
	private final List<Widget> sourceRows = new ArrayList<>();

	// Made from / Used in
	private Card madeCard, usedCard;
	private Label madeRule, usedInfo;
	private final TextField madeFilter = TextField.search("Filter pairs by shard");
	private final TextField usedFilter = TextField.search("Filter by shard");
	private PairList madeList, usedList;
	private ScrollArea madeScroll, usedScroll;
	private final List<Widget> usedHeadRows = new ArrayList<>();

	// Eigenschaften
	private Card propCard;

	public ShardPage(Ctx ctx, Nav nav) {
		super(ctx);
		this.nav = nav;
		star.onClick(() -> {
			if (shard == null) return;
			Favorites.toggle(shard.id());
			updateStar();
		});
		wiki.onClick(this::openWiki);
		fusionPath.onClick(() -> {
			if (shard != null) nav.open(dev.skyattribute.gui.DashboardPage.FUSION, shard.id());
		});
		plan.tooltip = "Add this attribute as a goal to your plan";
		plan.onClick(() -> {
			if (shard == null) return;
			Shard s = shard;
			ctx.overlays.open(new dev.skyattribute.ui.overlay.InputDialog("Add " + s.attributeName() + " to your plan", "Target level, 1 to 10",
					"10", v -> {
						int lvl;
						try {
							lvl = Math.max(1, Math.min(10, Integer.parseInt(v.trim())));
						} catch (NumberFormatException e) {
							lvl = 10;
						}
						PlannerPage.addGoalToActive(dev.skyattribute.planner.Goal.attribute(s.id(), lvl));
						ctx.overlays.toast(s.attributeName() + " added to \"" + dev.skyattribute.config.PlanStore.active().name + "\"", Icon.CHECK,
								Palette.Status.SUCCESS);
					}));
		});
		madeFilter.onChange(t -> {
			if (madeList != null) {
				madeList.filter(t);
				requestLayout();
			}
		});
		usedFilter.onChange(t -> {
			if (usedList != null) {
				usedList.filter(t);
				requestLayout();
			}
		});
	}

	@Override
	public void open(String arg) {
		requested = arg;
		rebuild();
	}

	@Override
	public String title() {
		return shard != null ? shard.name() : "Shard";
	}

	@Override
	public String subtitle() {
		return shard != null ? shard.id() + " · " + shard.rarity().label() + " " + shard.category().label() : null;
	}

	private void openWiki() {
		if (shard == null || shard.wikiUrl() == null) return;
		Minecraft mc = Minecraft.getInstance();
		// Minecrafts eigene Rückfrage zum Öffnen von Links; danach zurück ins Dashboard
		ConfirmLinkScreen.confirmLinkNow(mc.gui.screen(), shard.wikiUrl(), true); // #mc26.2
		//#mc26.3 ConfirmLinkScreen.confirmLinkNow(mc.gui.screen(), java.net.URI.create(shard.wikiUrl()), true);
	}

	private void updateStar() {
		boolean fav = shard != null && Favorites.contains(shard.id());
		star.icon = fav ? Icon.STAR : Icon.STAR_OUTLINE;
		star.active = fav;
		star.tooltip = fav ? "Remove from favourites" : "Add to favourites";
	}

	// ------------------------------------------------------------------ Aufbau

	private void rebuild() {
		children.clear();
		shownState = ShardDb.state();
		ShardData d = ShardDb.get();
		if (d == null) {
			boolean failed = shownState == ShardDb.State.FAILED;
			stateView = add(new EmptyState(failed ? Icon.ERROR : Icon.SHARD, failed ? "Shard data could not be loaded" : "Loading shard data",
					failed ? "Error: " + ShardDb.error() : "One moment…", null));
			shard = null;
			requestLayout();
			return;
		}
		shard = resolve(d, requested);
		if (shard == null) {
			stateView = add(new EmptyState(Icon.SEARCH, "Shard not found", "No shard matches \"" + requested + "\".",
					null));
			requestLayout();
			return;
		}
		Shard s = shard;
		updateStar();
		add(star);
		wiki.enabled = s.wikiUrl() != null;
		add(wiki);
		add(fusionPath);
		add(plan);
		dev.skyattribute.config.StockStore st = dev.skyattribute.config.StockStore.get();
		progressCard = add(new Card("My progress"));
		countMinus = progressCard.add(new IconButton(Icon.MINUS, "One less"));
		countPlus = progressCard.add(new IconButton(Icon.PLUS, "One more"));
		countMinus.onClick(() -> st.addCount(s.id(), -1));
		countPlus.onClick(() -> st.addCount(s.id(), 1));
		countValue = progressCard.add(new dev.skyattribute.ui.widget.Pressable() {
			@Override
			public void render(Ctx x) {
				String t = String.valueOf(st.count(s.id()));
				if (hoverT(x) > 0) x.c.round(b, Ui.R_SMALL, Palette.hover());
				x.c.text(t, b.x() + (b.w() - Typo.width(t, Typo.Role.BODY)) / 2, b.y() + (b.h() - 7) / 2, Typo.Role.BODY, Palette.text1());
			}
		});
		countValue.tooltip = "Type the amount";
		countValue.onClick(() -> ctx.overlays.open(new dev.skyattribute.ui.overlay.InputDialog("How many " + s.name() + "?", "Shards in your Hunting Box",
				String.valueOf(st.count(s.id())), v -> {
					try {
						st.setCount(s.id(), Math.max(0, Integer.parseInt(v.trim())));
					} catch (NumberFormatException ignored) {
					}
				})));
		levelStep = progressCard.add(new dev.skyattribute.ui.widget.Stepper(0, 10, st.level(s.id()), v -> st.setLevel(s.id(), v)));
		headBadges.clear();
		headBadges.add(new Badge(s.id(), () -> ShardIcon.rarityColor(s)).solid());
		headBadges.add(new Badge(s.rarity().label(), () -> ShardIcon.rarityColor(s)));
		headBadges.add(new Badge(s.category().label(), () -> Palette.Category.values()[s.category().ordinal()].color()));
		if (s.skill() != null) headBadges.add(Badge.status(s.skill(), Palette.Status.NEUTRAL));
		familiesText = s.families().isEmpty() ? "No family" : (s.families().size() == 1 ? "Family: " : "Families: ") + String.join(", ", s.families());

		// Attribut
		attrCard = add(new Card(s.attributeName()));
		effectText = attrCard.add(new Label(s.effectText(), Typo.Role.BODY).wrap());
		level = attrCard.add(new Slider(1, 10, 1, levelValue, v -> {
			levelValue = (int) Math.round(v);
			updateEffectLines();
		}));
		updateEffectLines();

		levelCard = add(new Card("Levelling"));

		// How to get
		getCard = add(new Card("How to get"));
		sourceRows.clear();
		Map<Source.Kind, List<Source>> byKind = new EnumMap<>(Source.Kind.class);
		for (Source src : s.sources()) if (src.kind() != Source.Kind.FUSION) byKind.computeIfAbsent(src.kind(), k -> new ArrayList<>()).add(src);
		for (Map.Entry<Source.Kind, List<Source>> e : byKind.entrySet()) {
			sourceRows.add(getCard.add(new Label(e.getKey().label.toUpperCase(), Typo.Role.MUTED)));
			for (Source src : e.getValue()) sourceRows.add(getCard.add(new SourceRow(src)));
		}
		if (byKind.isEmpty()) {
			sourceRows.add(getCard.add(new Label(s.fusionObtainable() ? "Only by fusion. See \"Made from\" below." : "No known source.", Typo.Role.MUTED).wrap()));
		} else if (s.fusionObtainable()) {
			sourceRows.add(getCard.add(new Label("Also by fusion, see \"Made from\".", Typo.Role.MUTED)));
		}

		// Made from
		madeCard = add(new Card("Made from"));
		List<Recipes.Recipe> made = d.recipes().producing(s.index());
		String rule = ruleText(s);
		madeRule = madeCard.add(new Label((rule.isEmpty() ? "" : "Rule: " + rule + ". ")
				+ (made.isEmpty() ? "No fusion makes this shard." : Fmt.plural(made.size(), "pair", "pairs") + " of shards make it.")
				+ " Each side uses its shard's fuse amount; the arrow shows how many you get.", Typo.Role.MUTED).wrap());
		madeList = new PairList(PairList.Mode.MADE_FROM, nav::openShard);
		madeList.setMadeFrom(d, made);
		madeFilter.value("");
		if (!made.isEmpty()) {
			madeCard.add(madeFilter);
			madeScroll = madeCard.add(new ScrollArea(madeList));
		} else madeScroll = null;

		// Used in
		usedCard = add(new Card("Used in"));
		usedHeadRows.clear();
		Shard idRes = d.get(s.idResult());
		if (idRes != null) usedHeadRows.add(usedCard.add(row(idRes, "ID result", "fuse with the same ID line")));
		for (int c : s.chameleonResults()) {
			Shard cs = d.get(c);
			if (cs != null) usedHeadRows.add(usedCard.add(row(cs, "Chameleon result", null)));
		}
		List<Recipes.Use> uses = d.recipes().usesOf(s.index());
		usedInfo = usedCard.add(new Label(uses.isEmpty() ? "Not used as an ingredient in any fusion."
				: "Ingredient in " + Fmt.plural(uses.size(), "fusion", "fusions") + ". Left: partner, right: result.", Typo.Role.MUTED).wrap());
		usedList = new PairList(PairList.Mode.USED_IN, nav::openShard);
		usedList.setUsedIn(d, uses);
		usedFilter.value("");
		if (!uses.isEmpty()) {
			usedCard.add(usedFilter);
			usedScroll = usedCard.add(new ScrollArea(usedList));
		} else usedScroll = null;

		// Eigenschaften
		propCard = add(new Card("Properties"));
		propCard.add(prop(s.fusionObtainable(), "Obtainable by fusion"));
		propCard.add(prop(s.chameleonCapable(), "Works with Chameleon"));
		propCard.add(prop(true, "Used up when fused: " + s.fuseAmount() + " per fusion (assumed for Chameleon)"));
		propCard.add(prop(s.syphonable(), s.syphonable() ? "Can be syphoned from the Hunting Box" : "Cannot be syphoned"));
		propCard.add(prop(true, "Syphon needs Hunting level " + s.rarity().syphonLevel));
		requestLayout();
	}

	private static Shard resolve(ShardData d, String arg) {
		if (arg == null) return null;
		Shard s = d.byId(arg.toUpperCase());
		if (s == null) s = d.byName(arg);
		if (s == null) {
			List<Shard> hits = ShardQuery.search(d, arg);
			s = hits.isEmpty() ? null : hits.get(0);
		}
		return s;
	}

	private static String ruleText(Shard s) {
		String a = Fmt.rule(s.input1()), b = Fmt.rule(s.input2());
		if (a.isEmpty() && b.isEmpty()) return "";
		if (a.isEmpty()) return "any shard with " + b;
		if (b.isEmpty()) return a + " with any shard";
		return a + " with " + b;
	}

	private ShardRow row(Shard target, String title, String sub) {
		ShardRow r = new ShardRow(target, target.name(), title + (sub != null ? " · " + sub : ""), null);
		r.onClick(() -> nav.openShard(target.id()));
		return r;
	}

	private ListRow prop(boolean yes, String text) {
		return new ListRow(yes ? Icon.CHECK : Icon.CROSS, yes ? Palette.Status.SUCCESS::color : Palette.Status.NEUTRAL::color, text, null);
	}

	private void updateEffectLines() {
		effectLines.clear();
		if (shard == null) return;
		for (Effect e : shard.effects()) {
			boolean approx = levelValue != 1 && levelValue != 10; // Level 1 und 10 stehen so in den Daten
			String cond = e.kind() == Effect.Kind.TEXT ? "" : e.condition();
			effectLines.add(new String[] {e.kind() == Effect.Kind.STAT ? e.stat() : "Value", Fmt.value(e, levelValue, approx), cond});
		}
	}

	// ------------------------------------------------------------------ Layout

	@Override
	protected void layout() {
		if (shard == null) {
			if (stateView != null) stateView.bounds(b);
			contentHeight = 0;
			return;
		}
		int w = Math.min(b.w(), MAX_W);
		int x = b.x(), y = b.y();

		// Kopf (ohne Karte: große Fläche oben)
		head = new Rect(x, y, w, 76);
		star.bounds(new Rect(head.right() - Ui.CONTROL_H, y + 4, Ui.CONTROL_H, Ui.CONTROL_H));
		int bx = x + 64;
		int by = y + 32;
		for (Badge bd : headBadges) {
			int bw = bd.preferredWidth();
			bd.bounds(new Rect(bx, by, bw, Badge.H));
			bx += bw + Ui.S4;
		}
		// Knöpfe nebeneinander; reicht der Platz nicht, brechen sie in die nächste Zeile um
		// unter der Familien-Zeile (Text bei y+50, 7 px hoch) mit Abstand; vorher lagen die Knöpfe darauf (Selbsttest, Lauf 3)
		int bxBtn = x + 64, btnY = y + 50 + 7 + Ui.S8;
		for (Widget bt : new Widget[] {wiki, fusionPath, plan}) {
			int bw = Math.max(bt == wiki ? 90 : 0, bt.preferredWidth());
			if (bxBtn > x + 64 && bxBtn + bw > x + w) {
				bxBtn = x + 64;
				btnY += Ui.CONTROL_H + Ui.S4;
			}
			bt.bounds(new Rect(bxBtn, btnY, Math.min(bw, w - 64), Ui.CONTROL_H));
			bxBtn += bw + Ui.S8;
		}
		head = new Rect(x, y, w, btnY + Ui.CONTROL_H - y);
		y += head.h() + Ui.GAP;

		// Mein Fortschritt (Bestand von Hand)
		int ph = Ui.CONTROL_H;
		progressCard.bounds(new Rect(x, y, w, progressCard.heightFor(ph)));
		Rect prb = progressCard.body();
		countMinus.bounds(new Rect(prb.x() + 60, prb.y(), Ui.CONTROL_H, Ui.CONTROL_H));
		countValue.bounds(new Rect(countMinus.bounds().right(), prb.y(), 40, Ui.CONTROL_H));
		countPlus.bounds(new Rect(countValue.bounds().right(), prb.y(), Ui.CONTROL_H, Ui.CONTROL_H));
		levelStep.bounds(new Rect(countPlus.bounds().right() + 70, prb.y(), 76, Ui.CONTROL_H));
		y += progressCard.bounds().h() + Ui.GAP;

		// Attribut
		int inner = w - 2 * Ui.PAD;
		int eh = effectText.heightFor(inner);
		int linesH = effectLines.size() * 14;
		int attrBody = eh + Ui.S12 + Ui.CONTROL_H + Ui.S8 + linesH;
		attrCard.bounds(new Rect(x, y, w, attrCard.heightFor(attrBody)));
		Rect ab = attrCard.body();
		effectText.bounds(new Rect(ab.x(), ab.y(), ab.w(), eh));
		level.bounds(new Rect(ab.x() + 70, ab.y() + eh + Ui.S12, Math.min(220, ab.w() - 70), Ui.CONTROL_H));
		y += attrCard.bounds().h() + Ui.GAP;

		// Leveln: Tabelle mit 11 Spalten (Kopf + 10 Level)
		levelCard.bounds(new Rect(x, y, w, levelCard.heightFor(3 * 14 + Ui.S8 + 12)));
		y += levelCard.bounds().h() + Ui.GAP;

		// How to get
		int gh = 0;
		for (Widget r : sourceRows) gh += rowH(r, inner);
		getCard.bounds(new Rect(x, y, w, getCard.heightFor(gh)));
		Rect gb = getCard.body();
		int gy = gb.y();
		for (Widget r : sourceRows) {
			int h = rowH(r, inner);
			r.bounds(new Rect(gb.x(), gy, gb.w(), h));
			gy += h;
		}
		y += getCard.bounds().h() + Ui.GAP;

		// Made from
		y = layoutPairs(madeCard, madeRule, List.of(), madeFilter, madeScroll, madeList, x, y, w) + Ui.GAP;
		// Used in
		y = layoutPairs(usedCard, usedInfo, usedHeadRows, usedFilter, usedScroll, usedList, x, y, w) + Ui.GAP;

		// Eigenschaften
		List<Widget> props = propCard.children();
		propCard.bounds(new Rect(x, y, w, propCard.heightFor(props.size() * Ui.ROW_H)));
		Rect pb = propCard.body();
		int py = pb.y() - Ui.S4;
		for (Widget r : props) {
			r.bounds(new Rect(pb.x() - Ui.S4, py, pb.w() + Ui.S8, Ui.ROW_H));
			py += Ui.ROW_H;
		}
		y += propCard.bounds().h();
		contentHeight = y - b.y();
	}

	private static int rowH(Widget r, int w) {
		if (r instanceof SourceRow) return SourceRow.H;
		if (r instanceof Label l) return l.heightFor(w) + Ui.S8;
		return Ui.ROW_H;
	}

	private int layoutPairs(Card card, Label info, List<Widget> head, TextField filter, ScrollArea scroll, PairList list, int x, int y, int w) {
		int inner = w - 2 * Ui.PAD;
		int ih = info.heightFor(inner);
		int body = head.size() * ShardRow.H + (head.isEmpty() ? 0 : Ui.S8) + ih;
		int listH = scroll == null ? 0 : Math.min(LIST_H, Math.max(PairList.ROW * 3, list.heightFor()));
		if (scroll != null) body += Ui.S8 + Ui.CONTROL_H + Ui.S8 + listH;
		card.bounds(new Rect(x, y, w, card.heightFor(body)));
		Rect cb = card.body();
		int cy = cb.y();
		for (Widget r : head) {
			r.bounds(new Rect(cb.x() - Ui.S4, cy, cb.w() + Ui.S8, ShardRow.H));
			cy += ShardRow.H;
		}
		if (!head.isEmpty()) cy += Ui.S8;
		info.bounds(new Rect(cb.x(), cy, cb.w(), ih));
		cy += ih;
		if (scroll != null) {
			cy += Ui.S8;
			filter.bounds(new Rect(cb.x(), cy, Math.min(cb.w(), 260), Ui.CONTROL_H));
			cy += Ui.CONTROL_H + Ui.S8;
			scroll.bounds(new Rect(cb.x(), cy, cb.w(), listH));
			list.bounds(new Rect(cb.x() + 2, cy + 2, cb.w() - 12, list.heightFor()));
			scroll.contentHeight(list.heightFor() + 4);
		}
		return card.bounds().bottom();
	}

	// ------------------------------------------------------------------ Zeichnen

	@Override
	public void render(Ctx x) {
		if (ShardDb.state() != shownState) rebuild();
		if (shard == null) {
			renderChildren(x);
			return;
		}
		Shard s = shard;
		// Kopf: großes Icon, Name, Familien
		Rect icon = new Rect(head.x(), head.y(), 56, 56);
		x.c.round(icon, Ui.R_CARD, Argb.fade(ShardIcon.rarityColor(s), 0.14f));
		x.c.text(s.name(), head.x() + 64, head.y() + 4, Typo.Role.TITLE, Palette.text1());
		x.c.text(familiesText, head.x() + 64, head.y() + 50, Typo.Role.MUTED, Palette.text2());
		for (Badge bd : headBadges) bd.render(x);

		// Pair-Listen: Hintergrund unter den Scroll-Bereichen
		if (madeScroll != null) x.c.round(madeScroll.bounds(), Ui.R_CONTROL, Palette.control());
		if (usedScroll != null) x.c.round(usedScroll.bounds(), Ui.R_CONTROL, Palette.control());

		renderChildren(x);
		ShardIcon.draw(x, s, icon.inset(8));
		if (progressCard != null) {
			Rect pb = progressCard.body();
			x.c.text("Have", pb.x(), pb.y() + 6, Typo.Role.BODY, Palette.text2());
			x.c.text("Level", countPlus.bounds().right() + 24, pb.y() + 6, Typo.Role.BODY, Palette.text2());
			int need = Math.max(0, ShardDb.get() == null ? 0 : ShardDb.get().shardsForLevel(s.rarity(), 10)
					- ShardDb.get().shardsForLevel(s.rarity(), dev.skyattribute.config.StockStore.get().level(s.id())));
			String hint = need == 0 ? "max level" : need + " more to level 10";
			x.c.text(hint, levelStep.bounds().right() + Ui.S12, pb.y() + 6, Typo.Role.MUTED, Palette.text3());
		}

		// Attribut: Level-Regler-Beschriftung und Werte (nach den Karten, damit es darüber liegt)
		Rect ab = attrCard.body();
		int ly = level.bounds().y();
		x.c.text("Level " + levelValue, ab.x(), ly + 6, Typo.Role.BODY, Palette.text1());
		int vy = ly + Ui.CONTROL_H + Ui.S8;
		for (String[] l : effectLines) {
			x.c.text(l[0], ab.x(), vy, Typo.Role.BODY, Palette.text2());
			int vx = ab.x() + Math.max(110, Typo.width(l[0], Typo.Role.BODY) + Ui.S12);
			x.c.text(l[1], vx, vy, Typo.Role.HEADING, Palette.accentText());
			if (!l[2].isEmpty()) x.c.text(l[2], vx + Typo.width(l[1], Typo.Role.HEADING) + Ui.S8, vy, Typo.Role.MUTED, Palette.text2());
			vy += 14;
		}
		if (!effectLines.isEmpty() && levelValue != 1 && levelValue != 10) {
			x.c.text("~ assumed: level x value at level 1", ab.right() - Typo.width("~ assumed: level x value at level 1", Typo.Role.MUTED),
					ly + 6, Typo.Role.MUTED, Palette.text3());
		}

		// Leveln: Tabelle
		Rect lb = levelCard.body();
		ShardData d = ShardDb.get();
		if (d != null) {
			int[] per = d.levelTable(s.rarity());
			int colW = Math.max(28, (lb.w() - 70) / 10);
			int ty = lb.y();
			x.c.text("Level", lb.x(), ty, Typo.Role.MUTED, Palette.text2());
			x.c.text("Shards", lb.x(), ty + 14, Typo.Role.MUTED, Palette.text2());
			x.c.text("Total", lb.x(), ty + 28, Typo.Role.MUTED, Palette.text2());
			int sum = 0;
			for (int i = 0; i < per.length; i++) {
				sum += per[i];
				int cx = lb.x() + 70 + i * colW;
				x.c.text(String.valueOf(i + 1), cx, ty, Typo.Role.MUTED, Palette.text2());
				x.c.text(String.valueOf(per[i]), cx, ty + 14, Typo.Role.BODY, Palette.text1());
				x.c.text(String.valueOf(sum), cx, ty + 28, Typo.Role.BODY, Palette.accentText());
			}
			x.c.text(sum + " " + s.rarity().label() + " shards to reach level 10 · syphon from Hunting level " + s.rarity().syphonLevel,
					lb.x(), ty + 3 * 14 + Ui.S8, Typo.Role.MUTED, Palette.text2());
		}
	}

	@Override
	public void shown() {
		if (ShardDb.state() != shownState) rebuild();
	}

	/** Ein Fundort: Insel (unsicher mit "?"), Ort, Tier/NPC, Werkzeug; darunter klein die Originalzeile. */
	private static final class SourceRow extends Widget {
		static final int H = 28;
		private final Source src;
		private String line = "", raw = "";

		SourceRow(Source src) {
			this.src = src;
		}

		@Override
		protected void layout() {
			List<String> parts = new ArrayList<>();
			parts.add(src.hasIsland() ? src.island() + (src.islandVerified() ? "" : "?") : "Island unknown");
			if (src.location() != null) parts.add(src.location());
			if (src.mob() != null) parts.add(src.mob());
			if (src.npc() != null) parts.add(src.npc() + "'s shop");
			if (src.tool() != null) parts.add(src.tool());
			if (src.note() != null) parts.add(src.note());
			line = Typo.fit(String.join("  ·  ", parts), b.w() - 20, Typo.Role.BODY);
			raw = Typo.fit(src.raw(), b.w() - 20, Typo.Role.MUTED);
		}

		@Override
		public void render(Ctx x) {
			Icon ic = switch (src.kind()) {
				case TRAP -> Icon.BOX;
				case FISHING -> Icon.FUSION;
				case CHARM -> Icon.SPARK;
				case SHOP -> Icon.USER;
				case TREE_GIFT -> Icon.STAR;
				case CRAFTING -> Icon.TOOLS;
				case DUNGEON, BOSS -> Icon.WARNING;
				default -> Icon.TARGET;
			};
			x.c.icon(ic, b.x(), b.y() + 3, 1, src.hasIsland() ? Palette.accentText() : Palette.text3());
			x.c.text(line, b.x() + 16, b.y() + 3, Typo.Role.BODY, Palette.text1());
			x.c.text(raw, b.x() + 16, b.y() + 15, Typo.Role.MUTED, Palette.text3());
		}
	}
}
