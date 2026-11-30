package dev.skyattribute.gui.page;

import dev.skyattribute.config.PlanStore;
import dev.skyattribute.config.Settings;
import dev.skyattribute.data.ShardDb;
import dev.skyattribute.gui.hud.HudCard;
import dev.skyattribute.gui.hud.HudEditScreen;
import dev.skyattribute.gui.hud.HudRenderer;
import dev.skyattribute.gui.hud.HudState;
import dev.skyattribute.hud.HudBuilder;
import dev.skyattribute.planner.Goal;
import dev.skyattribute.ui.Icon;
import dev.skyattribute.ui.Palette;
import dev.skyattribute.ui.Rect;
import dev.skyattribute.ui.Typo;
import dev.skyattribute.ui.Ui;
import dev.skyattribute.ui.widget.Button;
import dev.skyattribute.ui.widget.Card;
import dev.skyattribute.ui.widget.Ctx;
import dev.skyattribute.ui.widget.Label;
import dev.skyattribute.ui.widget.Panel;
import dev.skyattribute.ui.widget.Segmented;
import dev.skyattribute.ui.widget.SettingRow;
import dev.skyattribute.ui.widget.Slider;
import dev.skyattribute.ui.widget.Stepper;
import dev.skyattribute.ui.widget.Toggle;
import dev.skyattribute.ui.widget.Widget;
import net.minecraft.client.Minecraft;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;

/**
 * Seite "HUD": Vorschau der Karte (echte Zeilen, sonst Beispiel), Verschieben im Spiel-Bild (Bearbeiten-Modus), Größe,
 * Deckkraft, Dichte, Zahl der Zeilen, was gezeigt wird, Sichtbarkeit bei Menüs, Titel und Ton. Jede Änderung gilt sofort.
 */
public final class HudPage extends Page {
	private final List<Card> cards = new ArrayList<>();
	private final List<List<Widget>> cardRows = new ArrayList<>();
	private final Preview preview = new Preview();
	private int seenSettings = -1, seenPlan = -1;

	public HudPage(Ctx ctx) {
		super(ctx);
		build();
	}

	@Override
	public String subtitle() {
		return "Progress on the island you are on";
	}

	private Card card(String title) {
		Card c = add(new Card(title));
		cards.add(c);
		cardRows.add(new ArrayList<>());
		return c;
	}

	private void row(Card c, Widget w) {
		c.add(w);
		cardRows.get(cards.indexOf(c)).add(w);
	}

	private static Toggle toggle(boolean v, Consumer<Boolean> set) {
		return new Toggle(v, b -> {
			set.accept(b);
			Settings.changed();
		});
	}

	private void build() {
		children.clear();
		cards.clear();
		cardRows.clear();
		seenSettings = Settings.revision();
		seenPlan = PlanStore.revision();
		Settings s = Settings.get();
		add(preview);

		Card place = card("Position and look");
		Button move = new Button("Move on screen", Button.Style.FILLED).icon(Icon.PIN);
		move.tooltip = "Drag the card directly in the game view";
		move.onClick(() -> {
			Minecraft mc = Minecraft.getInstance();
			if (mc.level == null) {
				ctx.overlays.toast("Join a world to move the HUD", Icon.INFO, Palette.Status.INFO);
				return;
			}
			mc.gui.setScreen(new HudEditScreen(mc.gui.screen()));
		});
		Button reset = new Button("Reset", Button.Style.PLAIN);
		reset.tooltip = "Left side, middle height";
		reset.onClick(() -> {
			s.hudAnchorX = Settings.ANCHOR_START;
			s.hudAnchorY = Settings.ANCHOR_CENTER;
			s.hudFx = 0.008;
			s.hudFy = 0;
			Settings.changed();
		});
		row(place, new SettingRow("Position", where(), new Pair(reset, move)));
		row(place, new SettingRow("HUD", "Shown in SkyBlock when your pinned goals need something", toggle(s.hudEnabled, v -> s.hudEnabled = v)));
		String[] sizes = {Settings.SIZE_SMALL, Settings.SIZE_NORMAL, Settings.SIZE_LARGE};
		row(place, new SettingRow("Size", "Whole pixels, sharp at every GUI scale", new Segmented(new String[] {"Small", "Normal", "Large"},
				indexOf(sizes, s.hudSize), i -> {
					s.hudSize = sizes[i];
					Settings.changed();
				})));
		row(place, new SettingRow("Opacity", "Background of the card", new Fixed(new Slider(0.2, 1, 0.05, s.hudOpacity, v -> {
			s.hudOpacity = v;
			Settings.changed();
		}), 140)));
		row(place, new SettingRow("Density", "Detailed adds place, rate and time left", new Segmented(new String[] {"Compact", "Detailed"},
				s.hudDetailed ? 1 : 0, i -> {
					s.hudDetailed = i == 1;
					Settings.changed();
				})));
		row(place, new SettingRow("Rows", "More become \"+3 more\"", new Stepper(1, 10, s.hudRows, v -> {
			s.hudRows = v;
			Settings.changed();
		})));

		Card show = card("What it shows");
		row(show, new SettingRow("Rate", "Shards per hour, measured while you collect", toggle(s.hudShowRate, v -> s.hudShowRate = v)));
		row(show, new SettingRow("Time left", "Updates once per second", toggle(s.hudShowTime, v -> s.hudShowTime = v)));
		row(show, new SettingRow("Kind and place", "e.g. Trap · Murkwater Depths", toggle(s.hudShowPlace, v -> s.hudShowPlace = v)));
		row(show, new SettingRow("Next", "Where to go when nothing is left here", toggle(s.hudShowNext, v -> s.hudShowNext = v)));
		row(show, new SettingRow("Fuse and syphon", "A line when you can do it right now", toggle(s.hudShowActions, v -> s.hudShowActions = v)));
		row(show, new SettingRow("Traps", "\"Traps 3/5 · 2 full\" on the island where your traps lie", toggle(s.hudTraps, v -> s.hudTraps = v)));
		row(show, new SettingRow("Session", "Shards caught this session, time and per hour (detailed density only)", toggle(s.hudSession, v -> s.hudSession = v)));

		Card when = card("When");
		row(when, new SettingRow("In menus", "Chat always keeps it; other menus only with this", toggle(s.hudInMenus, v -> s.hudInMenus = v)));
		row(when, new SettingRow("Titles", "\"REGION DONE\" and \"GOAL DONE\" in the middle", toggle(s.hudTitles, v -> s.hudTitles = v)));
		row(when, new SettingRow("Sound", "A quiet chime with the titles", toggle(s.hudSound, v -> s.hudSound = v)));
		String[] trapTitles = {Settings.TRAP_TITLE_AUTO, Settings.TRAP_TITLE_ON, Settings.TRAP_TITLE_OFF};
		row(when, new SettingRow("Trap title", "\"TRAP FULL\" when the game says a trap is full. Auto = on, unless SkyGlass is installed (it has its own)",
				new Segmented(new String[] {"Auto", "On", "Off"}, indexOf(trapTitles, s.trapTitle), i -> {
							s.trapTitle = trapTitles[i];
							Settings.changed();
						})));
		long pinned = PlanStore.active().goals.stream().filter(g -> g.onHud && !g.paused).count();
		long all = PlanStore.active().goals.stream().filter(g -> !g.paused).count();
		row(when, new Label("Pinned goals: " + pinned + " of " + all + ". Pin or unpin them in the Planner (goal menu ⋯ › Show on HUD)."
				+ " Test it in single player with /skyattribute demo region Galatea.", Typo.Role.MUTED).wrap());
		requestLayout();
	}

	private static String where() {
		Settings s = Settings.get();
		String x = switch (s.hudAnchorX) {
			case Settings.ANCHOR_CENTER -> "center";
			case Settings.ANCHOR_END -> "right";
			default -> "left";
		};
		String y = switch (s.hudAnchorY) {
			case Settings.ANCHOR_START -> "top";
			case Settings.ANCHOR_END -> "bottom";
			default -> "middle";
		};
		return "Anchored " + y + " " + x + " (keeps its place at every GUI scale)";
	}

	private static int indexOf(String[] a, String v) {
		for (int i = 0; i < a.length; i++) if (a[i].equals(v)) return i;
		return 1;
	}

	@Override
	protected void layout() {
		int y = b.y();
		int w = Math.min(b.w(), 560);
		preview.bounds(new Rect(b.x(), y, w, preview.height()));
		y += preview.height() + Ui.GAP;
		for (int i = 0; i < cards.size(); i++) {
			Card c = cards.get(i);
			List<Widget> rows = cardRows.get(i);
			int inner = w - 2 * Ui.PAD;
			int bodyH = 0;
			for (Widget r : rows) bodyH += rowHeight(r, inner);
			c.bounds(new Rect(b.x(), y, w, c.heightFor(bodyH)));
			Rect body = c.body();
			int ry = body.y();
			boolean first = true;
			for (Widget r : rows) {
				int h = rowHeight(r, inner);
				r.bounds(new Rect(body.x(), ry, body.w(), h));
				if (r instanceof SettingRow sr) sr.divider = !first;
				first = false;
				ry += h;
			}
			y += c.bounds().h() + Ui.GAP;
		}
		contentHeight = y - b.y() - Ui.GAP;
	}

	private static int rowHeight(Widget r, int w) {
		if (r instanceof SettingRow sr) return sr.height();
		if (r instanceof Label l) return l.heightFor(w) + Ui.S8;
		return Ui.ROW_H;
	}

	@Override
	public void render(Ctx x) {
		if (Settings.revision() != seenSettings || PlanStore.revision() != seenPlan) build();
		renderChildren(x);
	}

	/** Vorschau: die echte Karte, wenn das Spiel etwas zeigt, sonst Beispiel-Zeilen; dazu die Zeichenzeit. */
	private static final class Preview extends Widget {
		private final HudCard card = new HudCard();
		private int laid = -1;
		private boolean sample;

		int height() {
			return Math.max(140, card.height() + 34);
		}

		@Override
		public void render(Ctx x) {
			HudBuilder.View v = HudState.view();
			boolean useSample = v.empty() && HudState.hunt().empty();
			int key = HudState.revision() * 31 + Settings.revision();
			if (key != laid || useSample != sample) {
				card.layout(useSample ? HudCard.sample(ShardDb.get()) : v, HudState.options(), ShardDb.get(),
						useSample ? HudCard.sampleHunt() : HudState.hunt());
				laid = key;
				sample = useSample;
			}
			x.c.round(b, Ui.R_CONTROL, Palette.surface());
			x.c.text(useSample ? "Preview (example rows)" : "Preview (live)", b.x() + Ui.PAD, b.y() + 8, Typo.Role.MUTED, Palette.text2());
			long ns = HudRenderer.lastNanos();
			String t = ns <= 0 ? "not drawn in game right now" : String.format(Locale.ROOT, "in game: %.3f ms per frame", ns / 1e6);
			x.c.text(t, b.right() - Ui.PAD - Typo.width(t, Typo.Role.MUTED), b.y() + 8, Typo.Role.MUTED, Palette.text3());
			card.render(x, b.x() + Ui.PAD, b.y() + 24, Settings.get().hudOpacity, System.currentTimeMillis());
		}
	}

	/** Feste Breite für Regler in einer Einstellungs-Zeile. */
	private static final class Fixed extends Panel {
		private final Widget inner;
		private final int width;

		Fixed(Widget inner, int width) {
			this.inner = add(inner);
			this.width = width;
		}

		@Override
		public int preferredWidth() {
			return width;
		}

		@Override
		public int preferredHeight() {
			return inner.preferredHeight();
		}

		@Override
		protected void layout() {
			inner.bounds(b);
		}
	}

	/** Zwei Knöpfe nebeneinander in einer Einstellungs-Zeile. */
	private static final class Pair extends Panel {
		private final Widget a, c;

		Pair(Widget a, Widget c) {
			this.a = add(a);
			this.c = add(c);
		}

		@Override
		public int preferredWidth() {
			return a.preferredWidth() + Ui.S8 + c.preferredWidth();
		}

		@Override
		public int preferredHeight() {
			return Ui.CONTROL_H;
		}

		@Override
		protected void layout() {
			c.bounds(new Rect(b.right() - c.preferredWidth(), b.y(), c.preferredWidth(), Ui.CONTROL_H));
			a.bounds(new Rect(c.bounds().x() - Ui.S8 - a.preferredWidth(), b.y(), a.preferredWidth(), Ui.CONTROL_H));
		}
	}

	/** Für den Assistenten und den Planer: Ziel anheften (gibt false zurück, wenn es das Ziel noch nicht gibt). */
	public static boolean pin(String goalKey) {
		for (Goal g : PlanStore.active().goals) {
			if (g.key.equalsIgnoreCase(goalKey)) {
				g.onHud = true;
				PlanStore.changed();
				return true;
			}
		}
		return false;
	}
}
