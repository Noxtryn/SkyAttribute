package dev.skyattribute.gui.page;

import dev.skyattribute.config.GameStore;
import dev.skyattribute.config.StockStore;
import dev.skyattribute.gui.Nav;
import dev.skyattribute.gui.hud.HudState;
import dev.skyattribute.hunt.HuntSession;
import dev.skyattribute.hunt.HuntText;
import dev.skyattribute.hunt.Milestones;
import dev.skyattribute.hunt.Trap;
import dev.skyattribute.hunt.TrapBook;
import dev.skyattribute.read.ReadApplier;
import dev.skyattribute.ui.Icon;
import dev.skyattribute.ui.Argb;
import dev.skyattribute.ui.Palette;
import dev.skyattribute.ui.Rect;
import dev.skyattribute.ui.Ui;
import dev.skyattribute.ui.widget.Button;
import dev.skyattribute.ui.widget.Card;
import dev.skyattribute.ui.widget.Ctx;
import dev.skyattribute.ui.widget.Label;
import dev.skyattribute.ui.widget.ListRow;
import dev.skyattribute.ui.widget.ProgressBar;
import dev.skyattribute.ui.widget.Widget;
import dev.skyattribute.ui.Typo;
import net.minecraft.client.Minecraft;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Seite "Profile": was die Mod über das SkyBlock-Profil gelesen hat (Tab-Liste, Scoreboard, Menüs) und der Sync-Stand je
 * Quelle. Nur Anzeige; der Knopf "Open Hunting Box" schickt den Befehl einmal je Klick (wie selbst getippt).
 */
public final class ProfilePage extends Page {
	/** Annahme: Hypixel-Befehl für die Hunting Box (nicht geprüft). */
	public static final String HUNTING_BOX_COMMAND = "huntingbox";
	private static final String[] SKILLS = {"hunting", "combat", "mining", "farming", "foraging", "fishing", "enchanting", "alchemy", "taming"};
	private static final String[][] BOSSES = {{"zombie", "Revenant (Zombie)"}, {"spider", "Tarantula (Spider)"}, {"wolf", "Sven (Wolf)"},
			{"enderman", "Voidgloom (Enderman)"}, {"blaze", "Inferno (Blaze)"}, {"vampire", "Riftstalker (Vampire)"}};

	private final List<Card> cards = new ArrayList<>();
	private final List<List<Widget>> rows = new ArrayList<>();
	private int seenGame = -1, seenStock = -1, seenStockGlobal = -1, seenTraps = -1, seenSession = -1, seenCloak = -1;
	private long lastRebuild;

	public ProfilePage(Ctx ctx, Nav nav) {
		super(ctx);
		rebuild();
	}

	@Override
	public String subtitle() {
		String p = GameStore.profile();
		return p == null ? "SkyBlock profile not detected yet" : "SkyBlock profile " + p;
	}

	private Card card(String title) {
		Card c = add(new Card(title));
		cards.add(c);
		rows.add(new ArrayList<>());
		return c;
	}

	private <T extends Widget> T row(Card c, T w) {
		c.add(w);
		rows.get(cards.indexOf(c)).add(w);
		return w;
	}

	private static String val(int v) {
		return v < 0 ? "not read yet" : String.valueOf(v);
	}

	private void rebuild() {
		children.clear();
		cards.clear();
		rows.clear();
		seenGame = GameStore.revision();
		seenStock = StockStore.get().revision();
		seenStockGlobal = StockStore.globalRevision();
		seenTraps = GameStore.state().traps.revision();
		seenSession = HudState.session().revision();
		seenCloak = GameStore.state().milestones.revision();
		lastRebuild = System.currentTimeMillis();
		GameStore.State s = GameStore.state();
		StockStore st = StockStore.get();

		Card prof = card("SkyBlock profile");
		if (GameStore.profile() == null) {
			row(prof, new Label("Not detected yet. Join SkyBlock on Hypixel; the profile is read from the tab list. Until then nothing is "
					+ "overwritten.", Typo.Role.MUTED).wrap());
		}
		row(prof, new ListRow(Icon.HOME, Palette::accent, "Profile", GameStore.profile() == null ? "unknown" : GameStore.profile()));
		row(prof, new ListRow(Icon.PIN, Palette::accent, "Island", GameStore.island() == null ? "unknown" : GameStore.island()));
		row(prof, new ListRow(Icon.STAR, Palette::accent, "SkyBlock level", val(s.skyblockLevel)));
		row(prof, new ListRow(Icon.TARGET, Palette::accent, "Hunter Fortune", s.hunterFortune < 0 ? "not read yet (planner uses your attributes)"
				: s.hunterFortune + (s.hunterFortuneTime > 0 ? " (" + s.hunterFortuneSource + ", " + ago(s.hunterFortuneTime) + ")" : "")));
		row(prof, new ListRow(Icon.SHARD, Palette::accent, "Shards", st.total() + " (" + st.kinds() + " kinds)"));
		row(prof, new ListRow(Icon.CHECK, Palette::accent, "Maxed attributes", s.attributesMaxed >= 0 && s.attributesTotal > 0
				? s.attributesMaxed + " of " + s.attributesTotal + " (Attribute Menu)" : String.valueOf(st.maxed())));
		if (s.attributesFound >= 0 && s.attributesTotal > 0) {
			row(prof, new ListRow(Icon.SHARD, Palette::accent, "Attributes found", s.attributesFound + " of " + s.attributesTotal));
		}

		traps(s);
		milestones(s);

		Card skills = card("Skill levels");
		for (String k : SKILLS) {
			Integer v = s.skills.get(k);
			row(skills, new ListRow(Icon.CHEVRON_RIGHT, Palette::accent, cap(k), v == null ? "not read yet" : String.valueOf(v)));
		}

		Card slayer = card("Slayer levels");
		for (String[] b : BOSSES) {
			Integer v = s.slayer.get(b[0]);
			row(slayer, new ListRow(Icon.CHEVRON_RIGHT, Palette::accent, b[1], v == null ? "not read yet" : "LVL " + v));
		}

		session();

		Card sync = card("Sync");
		row(sync, new Label("Open these menus in the game now and then; the mod only reads what you look at.", Typo.Role.MUTED).wrap());
		syncRow(sync, ReadApplier.HUNTING_BOX, "open it once");
		syncRow(sync, ReadApplier.ATTRIBUTE_MENU, "open it from the Hunting Box (chest at the top)");
		syncRow(sync, ReadApplier.INVENTORY, "carry a shard item");
		syncRow(sync, ReadApplier.TAB, "join SkyBlock");
		syncRow(sync, ReadApplier.CHAT, "catch, fuse or syphon a shard");
		syncRow(sync, ReadApplier.STORAGE, "open your Ender Chest, a backpack or a chest");
		syncRow(sync, ReadApplier.SLAYER, "open the Slayer menu");
		syncRow(sync, ReadApplier.SKILLS, "open the Skill menu");
		syncRow(sync, dev.skyattribute.read.HuntApplier.TOOLKIT, "open the Hunting Toolkit (your traps)");
		syncRow(sync, dev.skyattribute.read.HuntApplier.CLOAK, "open David's Cloak (your milestones)");
		Button open = row(sync, new Button("Open Hunting Box", Button.Style.TINTED).icon(Icon.BOX));
		open.tooltip = "Sends /" + HUNTING_BOX_COMMAND + " once (like typing it)";
		open.onClick(() -> {
			Minecraft mc = Minecraft.getInstance();
			if (mc.player == null || mc.getConnection() == null) {
				ctx.overlays.toast("Join a server first", Icon.INFO, Palette.Status.INFO);
				return;
			}
			mc.getConnection().sendCommand(HUNTING_BOX_COMMAND);
		});
		requestLayout();
	}

	/** Block "Traps": was die Mod über deine Fallen gelesen hat (Chatzeile, Toolkit, Tab-Liste). Nichts davon ist ein eigener Timer. */
	private void traps(GameStore.State s) {
		Card c = card("Traps");
		TrapBook book = s.traps;
		long now = System.currentTimeMillis();
		List<Trap> act = book.active();
		if (act.isEmpty()) {
			row(c, new Label("No trap seen yet. Place one with the Hunting Toolkit, or open the Toolkit once; the mod reads the chat line, the Toolkit "
					+ "and the tab list (widget \"Shard Traps\").", Typo.Role.MUTED).wrap());
		} else {
			long known = act.stream().filter(Trap::full).count();
			int full = book.fullCount();
			row(c, new Label(act.size() + (book.max() > 0 ? " of " + book.max() : "") + " placed" + (full > 0 ? " · " + full + " full" : "")
					+ " (as the game says)", Typo.Role.BODY).wrap());
			if (full > known) {
				row(c, new Label("The HUNT line said " + full + (full == 1 ? " trap" : " traps") + " caught something; it names no numbers. "
						+ HuntText.COLLECT_HINT, Typo.Role.MUTED).wrap());
			} else if (full > 0) {
				row(c, new Label(HuntText.COLLECT_HINT, Typo.Role.MUTED).wrap());
			}
			for (Trap t : act) {
				ListRow r = row(c, new ListRow(t.full() ? Icon.CHECK : Icon.PIN, t.full() ? Palette::accent : Palette::text3,
						(t.number > 0 ? "Trap #" + t.number : "Trap") + " · " + HuntText.island(t), HuntText.trapState(t, now)));
				r.tooltip = t.hasPos ? "Position noted when you placed it (" + t.x + ", " + t.y + ", " + t.z + ")" : "No position known";
			}
			if (act.stream().anyMatch(Trap::full)) {
				Button way = row(c, new Button("Show the way (J)", Button.Style.TINTED).icon(Icon.PIN));
				way.tooltip = "Turns the guide on; it leads to the next full trap on this island. The mod only shows the way.";
				way.onClick(() -> {
					if (!dev.skyattribute.gui.guide.GuideRuntime.on()) dev.skyattribute.gui.guide.GuideRuntime.toggle();
					Minecraft.getInstance().gui.setScreen(null);
				});
			}
		}
		StringBuilder src = new StringBuilder("Read: ");
		src.append(book.toolkitAt() > 0 ? "Toolkit " + ago(book.toolkitAt()) : "Toolkit never");
		src.append(book.tabAt() > 0 ? " · tab list " + ago(book.tabAt()) : " · tab list: no \"Shard Traps\" block seen");
		row(c, new Label(src.toString(), Typo.Role.MUTED).wrap());
	}

	/** Block "Milestones": die sieben Milestones aus David's Cloak, so wie das Spiel sie zeigt (keine eigenen, keine Vorhersage). */
	private void milestones(GameStore.State s) {
		Card c = card("Milestones");
		Milestones m = s.milestones;
		long at = m.readAt();
		String hint = at > 0 ? "Read " + ago(at) + ". Open David's Cloak to update." : "Not read yet. Open David's Cloak to read them.";
		row(c, new Label(hint, Typo.Role.MUTED).wrap());
		for (String name : Milestones.KNOWN) {
			MilestoneRow w = row(c, new MilestoneRow(name, m.row(name)));
			w.tooltip = w.extra.isEmpty() ? hint : w.extra + " · " + hint;
		}
		for (Milestones.Row r : m.rows()) {
			if (Milestones.KNOWN.contains(r.name())) continue;
			MilestoneRow w = row(c, new MilestoneRow(r.name(), r)); // ein neuer Milestone des Spiels: auch zeigen
			w.tooltip = w.extra.isEmpty() ? hint : w.extra + " · " + hint;
		}
	}

	/** Block "Shards per hour": die Jagd dieser Sitzung, gesamt und je Insel; "Reset" beginnt neu. */
	private void session() {
		Card c = card("Shards per hour");
		HuntSession se = HudState.session();
		HuntSession.Part p = se.total();
		row(c, new ListRow(Icon.SHARD, Palette::accent, "Caught this session", p.count() + (p.count() == 1 ? " shard" : " shards")));
		if (se.trapCount() > 0) row(c, new ListRow(Icon.CHECK, Palette::accent, "From traps", se.trapCount() + (se.trapCount() == 1 ? " shard" : " shards")));
		row(c, new ListRow(Icon.CHEVRON_RIGHT, Palette::accent, "Active time",
				p.activeMillis() >= 1000 ? dev.skyattribute.hud.HudBuilder.time(p.activeMillis() / 1000) : "—"));
		row(c, new ListRow(Icon.TARGET, Palette::accent, "Per hour", p.measured() ? HuntText.rateText(p) : p.count() == 0 ? "—" : "measuring ("
				+ HuntSession.MIN_COUNT + " catches over " + HuntSession.MIN_ACTIVE_MILLIS / 60_000 + " min)"));
		for (var e : se.islands().entrySet()) {
			HuntSession.Part q = e.getValue();
			row(c, new ListRow(Icon.PIN, Palette::text3, e.getKey(), q.count() + (q.count() == 1 ? " shard" : " shards")
					+ (q.measured() ? " · " + HuntText.rateText(q) : "")));
		}
		row(c, new Label("Counted from the catches the chat reader sees. A pause over 15 minutes and a change of island do not count.",
				Typo.Role.MUTED).wrap());
		Button reset = row(c, new Button("Reset", Button.Style.PLAIN));
		reset.tooltip = "Start a new session (nothing else is touched)";
		reset.onClick(() -> {
			HudState.session().reset();
			ctx.overlays.toast("Session reset", Icon.INFO, Palette.Status.INFO);
			rebuild();
		});
	}

	/**
	 * Eine Milestone-Zeile: oben der Name und rechts die nächste Stufe ("→ XXVII", "Max" oder "not read yet"), darunter der Balken und
	 * rechts davon "2,666 / 3,000". Die Prozent des Spiels stehen im Tooltip.
	 */
	private static final class MilestoneRow extends Widget {
		static final int H = 30;
		private final String name, level, progress;
		private final float frac;
		private final boolean max, known;
		private String shownTitle = "", shownLevel = "", shownProgress = "";
		private int levelW, progressW;

		MilestoneRow(String name, Milestones.Row r) {
			this.name = name;
			this.known = r != null;
			this.max = r != null && r.max();
			this.level = r == null ? "not read yet" : r.max() ? "Max" : r.next() > 0 ? "→ " + Milestones.roman(r.next()) : "";
			this.progress = r == null || r.max() ? "" : Milestones.progressText(r);
			this.frac = r == null ? 0 : r.max() ? 1 : (float) Math.max(0, Math.min(1, r.hasProgress() ? r.current() / (double) r.target() : r.percent() / 100));
			if (r != null && !r.max()) this.extra = HuntText.percent(r);
		}

		/** Die Prozent des Spiels ("88.9 %"), für den Tooltip der Seite. */
		String extra = "";

		@Override
		public int preferredHeight() {
			return H;
		}

		@Override
		public boolean interactive() {
			return tooltip != null;
		}

		@Override
		protected void layout() {
			int avail = Math.max(0, b.w() - 2 * Ui.S4);
			shownLevel = Typo.fit(level, avail / 3, Typo.Role.MUTED);
			levelW = Typo.width(shownLevel, Typo.Role.MUTED);
			shownTitle = Typo.fit(name, avail - levelW - Ui.S8, Typo.Role.BODY);
			shownProgress = Typo.fit(progress, avail / 2, Typo.Role.MUTED);
			progressW = Typo.width(shownProgress, Typo.Role.MUTED);
		}

		@Override
		public void render(Ctx x) {
			int tx = b.x() + Ui.S4;
			x.c.text(shownTitle, tx, b.y() + 1, Typo.Role.BODY, known ? Palette.text1() : Palette.text3());
			x.c.text(shownLevel, b.right() - Ui.S4 - levelW, b.y() + 2, Typo.Role.MUTED, max ? Palette.Status.SUCCESS.color() : Palette.text2());
			int bw = b.w() - 2 * Ui.S4 - (progressW > 0 ? progressW + Ui.S8 : 0), by = b.y() + 19;
			x.c.round(tx, by, bw, ProgressBar.H, ProgressBar.H / 2f, Argb.mix(Palette.control(), Palette.text3(), 0.25f));
			if (frac > 0) {
				x.c.round(tx, by, Math.max(ProgressBar.H, bw * frac), ProgressBar.H, ProgressBar.H / 2f,
						(max ? Palette.Status.SUCCESS.color() : Palette.accent()) | 0xFF000000);
			}
			if (progressW > 0) x.c.text(shownProgress, b.right() - Ui.S4 - progressW, by - 2, Typo.Role.MUTED, Palette.text2());
		}
	}

	private void syncRow(Card c, String source, String hint) {
		GameStore.Sync y = GameStore.state().sync.get(source);
		String v;
		if (y == null || y.time == 0) v = "never, " + hint;
		else {
			v = ago(y.time);
			if ((source.equals(ReadApplier.HUNTING_BOX) || source.equals(ReadApplier.ATTRIBUTE_MENU)) && y.totalPages > 1) {
				List<Integer> missing = new ArrayList<>();
				for (int p = 1; p <= y.totalPages; p++) if (!y.pages.contains(p)) missing.add(p);
				v += missing.isEmpty() ? ", all " + y.totalPages + " pages" : ", page" + (missing.size() > 1 ? "s " : " ") + join(missing) + " of " + y.totalPages + " missing";
			} else if (!y.detail.isEmpty()) v += ", " + y.detail;
		}
		ListRow r = row(c, new ListRow(y == null || y.time == 0 ? Icon.INFO : Icon.CHECK, y == null || y.time == 0 ? Palette::text3 : Palette::accent,
				source, v));
		r.tooltip = source + ": " + v;
	}

	private static String join(List<Integer> l) {
		StringBuilder sb = new StringBuilder();
		for (int i = 0; i < l.size(); i++) sb.append(i == 0 ? "" : ", ").append(l.get(i));
		return sb.toString();
	}

	static String ago(long t) {
		long s = Math.max(0, (System.currentTimeMillis() - t) / 1000);
		if (s < 60) return "just now";
		if (s < 3600) return (s / 60) + " min ago";
		if (s < 86400) return (s / 3600) + " h ago";
		return (s / 86400) + " d ago";
	}

	private static String cap(String s) {
		return s.substring(0, 1).toUpperCase(Locale.ROOT) + s.substring(1);
	}

	@Override
	protected void layout() {
		int x = b.x(), w = b.w();
		boolean two = w >= 460;
		int colW = two ? (w - Ui.GAP) / 2 : w;
		int[] colY = {b.y(), b.y()};
		for (int i = 0; i < cards.size(); i++) {
			Card c = cards.get(i);
			int col = two ? (colY[0] <= colY[1] ? 0 : 1) : 0;
			int cx = x + col * (colW + Ui.GAP);
			int inner = colW - 2 * Ui.PAD;
			int h = 0;
			for (Widget k : rows.get(i)) h += rowH(k, inner) + Ui.S4;
			c.bounds(new Rect(cx, colY[col], colW, c.heightFor(Math.max(0, h - Ui.S4))));
			Rect body = c.body();
			int cy = body.y();
			for (Widget k : rows.get(i)) {
				int kh = rowH(k, inner);
				if (k instanceof ListRow || k instanceof MilestoneRow) k.bounds(new Rect(body.x() - Ui.S4, cy, body.w() + Ui.S8, kh));
				else if (k instanceof Button bt) k.bounds(new Rect(body.x(), cy, Math.min(body.w(), bt.preferredWidth()), kh));
				else k.bounds(new Rect(body.x(), cy, body.w(), kh));
				cy += kh + Ui.S4;
			}
			colY[col] += c.bounds().h() + Ui.GAP;
		}
		contentHeight = Math.max(colY[0], colY[1]) - b.y() - Ui.GAP;
	}

	private static int rowH(Widget k, int w) {
		if (k instanceof Label l) return l.heightFor(w);
		if (k instanceof ListRow) return Ui.ROW_H;
		if (k instanceof MilestoneRow) return MilestoneRow.H;
		return Ui.CONTROL_H;
	}

	@Override
	public void render(Ctx x) {
		// neu bauen bei Änderung, und einmal pro Minute ("vor 3 min" weiterzählen)
		if (GameStore.revision() != seenGame || StockStore.get().revision() != seenStock || StockStore.globalRevision() != seenStockGlobal
				|| GameStore.state().traps.revision() != seenTraps || HudState.session().revision() != seenSession
				|| GameStore.state().milestones.revision() != seenCloak || System.currentTimeMillis() - lastRebuild > 60_000) {
			rebuild();
		}
		renderChildren(x);
	}

	@Override
	public void shown() {
		rebuild();
	}

	/** Für Tests der Darstellung: alle Werte als Text. */
	public static String describe() {
		GameStore.State s = GameStore.state();
		StringBuilder sb = new StringBuilder();
		sb.append("profile=").append(GameStore.profile()).append(" sb=").append(s.skyblockLevel).append(" hf=").append(s.hunterFortune);
		for (Map.Entry<String, Integer> e : s.skills.entrySet()) sb.append(' ').append(e.getKey()).append('=').append(e.getValue());
		return sb.toString();
	}
}
