package dev.skyattribute.gui.page;

import dev.skyattribute.data.Shard;
import dev.skyattribute.data.ShardData;
import dev.skyattribute.fusion.CostTable;
import dev.skyattribute.fusion.Stock;
import dev.skyattribute.planner.Goal;
import dev.skyattribute.planner.Planner;
import dev.skyattribute.ui.Palette;
import dev.skyattribute.ui.Rect;
import dev.skyattribute.ui.Typo;
import dev.skyattribute.ui.Ui;
import dev.skyattribute.ui.overlay.Overlay;
import dev.skyattribute.ui.widget.Button;
import dev.skyattribute.ui.widget.Ctx;
import dev.skyattribute.ui.widget.Label;
import dev.skyattribute.ui.widget.Panel;
import dev.skyattribute.ui.widget.ScrollArea;
import dev.skyattribute.ui.widget.ShardIcon;
import dev.skyattribute.ui.widget.Toggle;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Shards eines Stat- oder Gruppen-Ziels wählen: alle Kandidaten mit Wert, Bedingung und Aufwand (Stat-Ziele sortiert nach
 * Wert pro Aufwand), alle angehakt, einzelne abwählbar. Lange Listen scrollen (eigener Scroll-Bereich). Modal.
 */
final class StatGoalDialog extends Overlay {
	private static final int W = 380, ROW = 30;
	private final Goal goal;
	private final Runnable onDone;
	private final Label title;
	private final List<Row> rows = new ArrayList<>();
	private final Panel list = new Panel();
	private final ScrollArea scroll = new ScrollArea(list);
	private final Button done = new Button("Done", Button.Style.FILLED);
	private Ctx ctx;

	StatGoalDialog(ShardData d, CostTable t, Goal goal, Stock stock, Runnable onDone) {
		this.goal = goal;
		this.onDone = onDone;
		title = add(new Label("Shards for " + goal.label(d), Typo.Role.HEADING));
		if (goal.type == Goal.Type.GROUP) {
			for (Shard s : goal.candidates(d)) rows.add(list.add(new Row(s, s.name() + " · " + s.attributeName(), s.rarity().label(), !goal.excluded.contains(s.id()))));
		} else {
			for (Planner.StatOption o : Planner.statOptions(d, t, goal.key, goal.level, stock)) {
				String v = "+" + Fmt.num(o.value()) + o.effect().unit().suffix() + (o.condition().isEmpty() ? "" : " " + o.condition());
				String eff = o.hours() <= 0 ? "done" : "~" + (o.hours() < 1 ? Math.round(o.hours() * 60) + " min" : String.format(Locale.ROOT, "%.1f h", o.hours()))
						+ " left (estimate)";
				rows.add(list.add(new Row(o.shard(), o.shard().name() + "  " + v, eff, !goal.excluded.contains(o.shard().id()))));
			}
		}
		add(scroll);
		add(done);
		done.onClick(this::finish);
	}

	private void finish() {
		goal.excluded.clear();
		for (Row r : rows) if (!r.toggle.on) goal.excluded.add(r.shard.id());
		if (ctx != null) ctx.overlays.close(this);
		onDone.run();
	}

	@Override
	public boolean modal() {
		return true;
	}

	@Override
	public boolean confirmKey(Ctx x) {
		ctx = x;
		finish();
		return true;
	}

	@Override
	public void place(Rect screen, Rect dash) {
		int w = Math.min(W, dash.w() - 2 * Ui.PAD);
		int listH = Math.min(rows.size() * ROW, Math.max(3 * ROW, dash.h() - 120));
		int h = Ui.PAD + 14 + Ui.S8 + listH + Ui.S12 + Ui.CONTROL_H + Ui.PAD;
		b = new Rect(dash.x() + (dash.w() - w) / 2, dash.y() + (dash.h() - h) / 2, w, h);
		title.bounds(new Rect(b.x() + Ui.PAD, b.y() + Ui.PAD, w - 2 * Ui.PAD, 9));
		Rect area = new Rect(b.x() + Ui.PAD - 4, b.y() + Ui.PAD + 14 + Ui.S8, w - 2 * Ui.PAD + 8, listH);
		scroll.bounds(area);
		int y = area.y();
		for (Row r : rows) {
			r.bounds(new Rect(area.x(), y, area.w() - 8, ROW));
			y += ROW;
		}
		list.bounds(new Rect(area.x(), area.y(), area.w(), rows.size() * ROW));
		scroll.contentHeight(rows.size() * ROW);
		done.bounds(new Rect(b.right() - Ui.PAD - 70, b.bottom() - Ui.PAD - Ui.CONTROL_H, 70, Ui.CONTROL_H));
	}

	@Override
	public boolean mouseDown(Ctx x, double mx, double my, int button) {
		ctx = x;
		return super.mouseDown(x, mx, my, button);
	}

	@Override
	public void render(Ctx x) {
		ctx = x;
		x.c.pushAlpha(openT(x));
		x.c.shadow(b.x(), b.y(), b.w(), b.h(), Ui.R_CARD, 16, 6, Math.max(Palette.theme().shadow(), 0x40000000));
		x.c.round(b, Ui.R_CARD, Palette.raised());
		x.c.outline(b, Ui.R_CARD, x.c.hair(), Palette.line());
		renderChildren(x);
		x.c.popAlpha();
	}

	/** Eine Zeile: Kopf, zwei Textzeilen, Schalter. */
	private static final class Row extends Panel {
		final Shard shard;
		final Toggle toggle;
		private final String line1, line2;
		private String s1 = "", s2 = "";

		Row(Shard shard, String line1, String line2, boolean on) {
			this.shard = shard;
			this.line1 = line1;
			this.line2 = line2;
			toggle = add(new Toggle(on, v -> {}));
		}

		@Override
		protected void layout() {
			toggle.bounds(new Rect(b.right() - Ui.SWITCH_W - 4, b.y() + (b.h() - Ui.SWITCH_H) / 2, Ui.SWITCH_W, Ui.SWITCH_H));
			int tw = b.w() - 28 - Ui.SWITCH_W - 12;
			s1 = Typo.fit(line1, tw, Typo.Role.BODY);
			s2 = Typo.fit(line2, tw, Typo.Role.MUTED);
		}

		@Override
		public void render(Ctx x) {
			ShardIcon.draw(x, shard, new Rect(b.x() + 4, b.y() + 7, 16, 16));
			x.c.text(s1, b.x() + 28, b.y() + 5, Typo.Role.BODY, Palette.text1());
			x.c.text(s2, b.x() + 28, b.y() + 17, Typo.Role.MUTED, Palette.text2());
			renderChildren(x);
		}
	}
}
