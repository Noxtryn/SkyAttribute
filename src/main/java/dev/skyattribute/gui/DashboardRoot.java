package dev.skyattribute.gui;

import dev.skyattribute.config.Settings;
import dev.skyattribute.data.ShardDb;
import dev.skyattribute.gui.page.ComingSoonPage;
import dev.skyattribute.gui.page.GalleryPage;
import dev.skyattribute.gui.page.HomePage;
import dev.skyattribute.gui.page.Page;
import dev.skyattribute.gui.page.SettingsPage;
import dev.skyattribute.ui.Argb;
import dev.skyattribute.ui.Icon;
import dev.skyattribute.ui.Motion;
import dev.skyattribute.ui.Palette;
import dev.skyattribute.ui.Rect;
import dev.skyattribute.ui.Typo;
import dev.skyattribute.ui.Ui;
import dev.skyattribute.ui.widget.Badge;
import dev.skyattribute.ui.widget.Ctx;
import dev.skyattribute.ui.widget.Widget;
import dev.skyattribute.ui.widget.IconButton;
import dev.skyattribute.ui.widget.Panel;
import dev.skyattribute.ui.widget.TextField;

import java.util.EnumMap;
import java.util.Map;

/**
 * Der Rahmen des Dashboards: Kopfzeile (Logo, Seitentitel, Suche, Profil, Assistent, Zahnrad), Seitenleiste, Hauptfenster,
 * Assistent. Wird es schmal, klappt zuerst der Assistent ein, dann die ausgeklappte Seitenleiste.
 */
final class DashboardRoot extends Panel implements Nav {
	private final Ctx ctx;
	private final Sidebar sidebar;
	private final AssistantPanel assistant;
	private final PageHost host = new PageHost();
	private final TextField search;
	private final ProfileButton profile;
	private final IconButton assistToggle;
	private final IconButton gear;
	private final DataStatus dataStatus;
	private final Map<DashboardPage, Page> pages = new EnumMap<>(DashboardPage.class);

	private DashboardPage current = DashboardPage.HOME;
	private String currentArg;
	private final IconButton backButton;
	/** Verlauf: Seite, Argument, Scroll-Stand. */
	private record Entry(DashboardPage page, String arg, float scroll) {}
	private final java.util.ArrayDeque<Entry> history = new java.util.ArrayDeque<>();
	private SearchResults searchResults;
	private Rect dash = Rect.ZERO, header = Rect.ZERO;
	private int sideW;
	private boolean wordmark;
	private String shownTitle = "", shownSubtitle = "", shownTitleSource = "";
	private int titleX;

	DashboardRoot(Ctx ctx) {
		this.ctx = ctx;
		sidebar = add(new Sidebar(this::select));
		assistant = add(new AssistantPanel(ctx, this, this::pageContext));
		add(host);
		search = add(TextField.search("Search shards…"));
		search.onChange(this::searchChanged);
		search.onSubmit(s -> {
			if (searchResults != null && ctx.overlays.top() == searchResults) searchResults.confirmKey(ctx);
		});
		backButton = add(new IconButton(Icon.CHEVRON_LEFT, "Back (Alt+Left)"));
		backButton.onClick(this::back);
		profile = add(new ProfileButton());
		assistToggle = add(new IconButton(Icon.PANEL_RIGHT, "Assistant"));
		assistToggle.onClick(this::toggleAssistant);
		dataStatus = add(new DataStatus());
		ShardDb.request(); // Shard-Daten im Hintergrund laden, sobald das Dashboard das erste Mal aufgeht
		gear = add(new IconButton(Icon.GEAR, "Settings"));
		gear.onClick(() -> select(current == DashboardPage.SETTINGS ? DashboardPage.HOME : DashboardPage.SETTINGS));
	}

	/** Wo der Nutzer gerade ist (für den Assistenten). */
	dev.skyattribute.assistant.Assistant.PageContext pageContext() {
		return new dev.skyattribute.assistant.Assistant.PageContext(current.name(), current == DashboardPage.SHARD ? currentArg : null);
	}

	/** Frage an den Assistenten (Befehl /skyattribute ask): Spalte öffnen und antworten. */
	void ask(String text) {
		if (!Settings.get().assistantOpen) {
			Settings.get().assistantOpen = true;
			Settings.changed();
		}
		if (text == null || text.isBlank()) ctx.focus(assistant.input());
		else assistant.submit(text);
	}

	/** Aktuelle Seite (Selbsttest). */
	Page currentPage() {
		return pages.get(current);
	}

	/** Seite scrollen (Selbsttest). */
	void scrollPage(float y) {
		host.scroll().scrollTo(y);
	}

	TextField search() {
		return search;
	}

	DashboardPage current() {
		return current;
	}

	private void toggleAssistant() {
		Settings s = Settings.get();
		if (!s.assistantOpen) {
			s.assistantOpen = true;
			Settings.changed();
			if (!assistantFits()) {
				ctx.overlays.toast("Not enough room: make the window wider or the size smaller", Icon.INFO, Palette.Status.WARNING);
			}
		} else {
			s.assistantOpen = false;
			Settings.changed();
		}
	}

	private boolean assistantFits() {
		return dash.w() - Ui.SIDEBAR_W - Ui.ASSIST_W >= Ui.MAIN_MIN_W;
	}

	/** Seitenleiste, Zahnrad: wie {@link #open} ohne Argument. */
	void select(DashboardPage p) {
		open(p, null);
	}

	@Override
	public void open(DashboardPage p, String arg) {
		if (started) {
			history.push(new Entry(current, currentArg, host.scroll().scrollTarget()));
			while (history.size() > 50) history.removeLast();
		}
		show(p, arg, 0f);
	}

	@Override
	public boolean back() {
		Entry e = history.poll();
		if (e == null) return false;
		show(e.page, e.arg, e.scroll);
		return true;
	}

	private boolean started;

	private void show(DashboardPage p, String arg, float scrollY) {
		started = true;
		ctx.overlays.closeAll();
		ctx.focus(null);
		current = p;
		currentArg = arg;
		Page page = pages.computeIfAbsent(p, this::create);
		page.open(arg);
		sidebar.active(p == DashboardPage.SHARD ? DashboardPage.SHARDS : p);
		gear.active = p == DashboardPage.SETTINGS;
		backButton.visible = !history.isEmpty();
		host.show(ctx, p, page, scrollY);
		layoutHeaderTitle();
		if (p != DashboardPage.GALLERY) {
			Settings.get().lastPage = (p == DashboardPage.SHARD ? DashboardPage.SHARDS : p).name();
			Settings.save();
		}
	}

	/** Suche in der Kopzeile: Treffer als Liste darunter, Enter öffnet den ersten. */
	private void searchChanged(String text) {
		dev.skyattribute.data.ShardData d = ShardDb.get();
		if (text == null || text.isBlank() || d == null) {
			if (searchResults != null) ctx.overlays.close(searchResults);
			return;
		}
		java.util.List<dev.skyattribute.data.Shard> hits = dev.skyattribute.data.ShardQuery.search(d, text);
		if (searchResults == null || ctx.overlays.top() != searchResults) {
			searchResults = new SearchResults(search.bounds(), id -> {
				search.value("");
				openShard(id);
			});
			ctx.overlays.open(searchResults);
		}
		searchResults.set(hits, text);
	}

	private Page create(DashboardPage p) {
		return switch (p) {
			case SETTINGS -> new SettingsPage(ctx, this::select);
			case GALLERY -> new GalleryPage(ctx, this::select);
			case SHARDS -> new dev.skyattribute.gui.page.ShardsPage(ctx, this);
			case SHARD -> new dev.skyattribute.gui.page.ShardPage(ctx, this);
			case FUSION -> new dev.skyattribute.gui.page.FusionPage(ctx, this);
			case PLANNER -> new dev.skyattribute.gui.page.PlannerPage(ctx, this);
			case MY_SHARDS -> new dev.skyattribute.gui.page.MyShardsPage(ctx, this);
			case PROFILE -> new dev.skyattribute.gui.page.ProfilePage(ctx, this);
			case HUD -> new dev.skyattribute.gui.page.HudPage(ctx);
			case HOME -> new HomePage(ctx, this);
			default -> new ComingSoonPage(ctx, p);
		};
	}

	/** Layout des ganzen Rahmens im Dashboard-Rechteck. */
	void place(Rect dash) {
		this.dash = dash;
		bounds(dash);
	}

	@Override
	protected void layout() {
		Settings s = Settings.get();
		Rect d = dash;
		header = new Rect(d.x(), d.y(), d.w(), Ui.HEADER_H);
		int bodyY = header.bottom();
		int bodyH = Math.max(0, d.bottom() - bodyY);

		sideW = s.sidebarExpanded ? Ui.SIDEBAR_W_EXPANDED : Ui.SIDEBAR_W;
		int assistW = s.assistantOpen ? Ui.ASSIST_W : 0;
		if (d.w() - sideW - assistW < Ui.MAIN_MIN_W) assistW = 0; // zuerst Assistent einklappen
		if (d.w() - sideW - assistW < Ui.MAIN_MIN_W) sideW = Ui.SIDEBAR_W; // dann die Seitenleiste
		if (s.assistantOpen && s.assistantWide) assistW = d.w() - sideW; // the wide chat (redesign R4): the page steps aside
		boolean expanded = sideW == Ui.SIDEBAR_W_EXPANDED;

		sidebar.expanded(expanded);
		sidebar.bounds(new Rect(d.x(), bodyY, sideW, bodyH));
		assistant.visible = assistW > 0;
		assistant.bounds(new Rect(d.right() - assistW, bodyY, assistW, bodyH));
		host.bounds(new Rect(d.x() + sideW, bodyY, Math.max(0, d.w() - sideW - assistW), bodyH));
		assistToggle.active = assistW > 0;
		assistToggle.tooltip = assistW > 0 ? "Hide assistant" : "Show assistant";

		// Kopfzeile von rechts nach links
		int cy = header.y() + (header.h() - Ui.CONTROL_H) / 2;
		int x = header.right() - Ui.S12;
		gear.bounds(new Rect(x - Ui.CONTROL_H, cy, Ui.CONTROL_H, Ui.CONTROL_H));
		x = gear.bounds().x() - Ui.S4;
		assistToggle.bounds(new Rect(x - Ui.CONTROL_H, cy, Ui.CONTROL_H, Ui.CONTROL_H));
		x = assistToggle.bounds().x() - Ui.S8;
		int pw = d.w() >= 560 ? profile.preferredWidth() : 84;
		profile.bounds(new Rect(x - pw, cy, pw, Ui.CONTROL_H));
		x = profile.bounds().x() - Ui.S8;
		int sw = Math.max(90, Math.min(200, host.bounds().w() / 3));
		search.bounds(new Rect(x - sw, cy, sw, Ui.CONTROL_H));

		wordmark = expanded;
		titleX = Math.max(d.x() + sideW + Ui.PAD, d.x() + Ui.S12 + 20 + Ui.S12);
		backButton.bounds(new Rect(titleX - 4, cy, Ui.CONTROL_H, Ui.CONTROL_H));
		int stW = dataStatus.preferredWidth();
		dataStatus.bounds(new Rect(search.bounds().x() - Ui.S8 - stW, header.y() + (header.h() - Badge.H) / 2, stW, Badge.H));
		layoutHeaderTitle();
	}

	private int titleStart() {
		return backButton.visible ? backButton.bounds().right() + Ui.S8 : titleX;
	}

	private void layoutHeaderTitle() {
		int right = dataStatus.visible ? dataStatus.bounds().x() : search.bounds().x();
		int tx = titleStart();
		int avail = right - Ui.S16 - tx;
		Page p = pages.get(current);
		String title = p != null && p.title() != null ? p.title() : current.label;
		shownTitle = Typo.fit(title, avail, Typo.Role.TITLE);
		String sub = p != null ? p.subtitle() : null;
		if (sub == null || !Settings.get().expertMode) sub = current.purpose;
		int subX = tx + Typo.width(shownTitle, Typo.Role.TITLE) + Ui.S12;
		shownSubtitle = sub == null ? "" : Typo.fit(sub, right - Ui.S16 - subX, Typo.Role.MUTED);
	}

	/** Lade-Zustand der Shard-Daten in der Kopfzeile; verschwindet, sobald sie bereit sind. */
	private final class DataStatus extends Widget {
		private ShardDb.State shown = null;
		private String text = "";
		private int textW;

		@Override
		public int preferredWidth() {
			return Typo.width("Loading shard data", Typo.Role.BODY) + 22;
		}

		@Override
		public boolean interactive() {
			return visible;
		}

		void update() {
			ShardDb.State st = ShardDb.state();
			if (st == shown) return;
			shown = st;
			visible = st != ShardDb.State.READY;
			text = st == ShardDb.State.FAILED ? "Shard data error" : "Loading shard data";
			textW = Typo.width(text, Typo.Role.BODY);
			tooltip = st == ShardDb.State.FAILED ? "Could not load the shard data: " + ShardDb.error() + ". Everything else works." : null;
			layoutHeaderTitle();
		}

		@Override
		public void render(Ctx x) {
			boolean failed = shown == ShardDb.State.FAILED;
			int col = failed ? Palette.theme().danger() : Palette.theme().info();
			x.c.round(b, b.h() / 2f, Argb.fade(col, 0.18f));
			// pulsierender Punkt (bei Effects aus: ruhig)
			float pulse = Motion.off() || failed ? 1f : 0.55f + 0.45f * (float) Math.abs(Math.sin(System.nanoTime() / 3.0e8));
			x.c.round(b.x() + 6, b.y() + b.h() / 2f - 2, 4, 4, 2, Argb.fade(col, pulse));
			x.c.text(text, b.x() + 14, b.y() + (b.h() - Typo.capHeight(Typo.Role.BODY)) / 2, Typo.Role.BODY,
					Palette.theme().dark() ? col : Argb.shade(col, -0.25f));
		}
	}

	/** Titel neu setzen (z. B. wenn die Shard-Seite ihren Shard kennt). */
	void refreshTitle() {
		layoutHeaderTitle();
	}

	@Override
	public void render(Ctx x) {
		dataStatus.update();
		Page cp = pages.get(current);
		if (cp != null && cp.title() != null && !shownTitleSource.equals(cp.title())) {
			shownTitleSource = cp.title();
			layoutHeaderTitle();
		}
		// Fenster: Schatten + Grundfläche in einem Element
		x.c.shadow(dash.x(), dash.y(), dash.w(), dash.h(), Ui.R_WINDOW, 18, 6, Math.max(Palette.theme().shadow(), 0x26000000));
		x.c.round(dash, Ui.R_WINDOW, Palette.window());
		x.c.outline(dash, Ui.R_WINDOW, x.c.hair(), Palette.line());
		x.c.pushClip(dash);
		// Kopfzeile
		x.c.hline(dash.x(), header.bottom() - x.c.hair(), dash.w(), Palette.line());
		Rect tile = new Rect(dash.x() + (wordmark ? Ui.S12 : (sideW - 20) / 2), header.y() + (header.h() - 20) / 2, 20, 20);
		dev.skyattribute.ui.Logo.draw(x.c, tile.x(), tile.y(), tile.w());
		if (wordmark) {
			x.c.text("SkyAttribute", tile.right() + Ui.S8, header.y() + (header.h() - 7) / 2, Typo.Role.HEADING, Palette.text1());
		}
		int ty = header.y() + (header.h() - Typo.capHeight(Typo.Role.TITLE)) / 2;
		int tx = titleStart();
		x.c.text(shownTitle, tx, ty, Typo.Role.TITLE, Palette.text1());
		if (!shownSubtitle.isEmpty()) {
			x.c.text(shownSubtitle, tx + Typo.width(shownTitle, Typo.Role.TITLE) + Ui.S12, ty + Typo.capHeight(Typo.Role.TITLE) - 7,
					Typo.Role.MUTED, Palette.text2());
		}
		renderChildren(x);
		x.c.popClip();
	}
}
