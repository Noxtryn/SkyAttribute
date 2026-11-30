package dev.skyattribute.gui.page;

import dev.skyattribute.data.ShardData;
import dev.skyattribute.planner.Goal;
import dev.skyattribute.planner.Templates;
import dev.skyattribute.ui.Palette;
import dev.skyattribute.ui.Rect;
import dev.skyattribute.ui.Typo;
import dev.skyattribute.ui.Ui;
import dev.skyattribute.ui.overlay.Overlay;
import dev.skyattribute.ui.widget.Button;
import dev.skyattribute.ui.widget.Ctx;
import dev.skyattribute.ui.widget.Label;
import dev.skyattribute.ui.widget.Segmented;
import dev.skyattribute.ui.widget.Stepper;
import dev.skyattribute.ui.widget.TextField;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/** Ziel hinzufügen: Attribut (Shard + Level), Stat (+ Level), Menge (Shard + Stück) oder Vorlage. Modal. */
final class AddGoalDialog extends Overlay {
	private static final int W = 340;
	private final ShardData data;
	private final Consumer<Goal> onAdd;
	private final Label title = new Label("Add goal", Typo.Role.HEADING);
	private final Segmented type;
	private final ShardPicker shard;
	private final ChoicePicker stat, template;
	private final Stepper level = new Stepper(1, 10, 10, v -> {});
	private final TextField amount = new TextField("How many").maxLength(6);
	private final Label hint = new Label("", Typo.Role.MUTED).wrap();
	private final Button cancel = new Button("Cancel", Button.Style.PLAIN);
	private final Button ok = new Button("Add", Button.Style.FILLED);
	private final List<Templates.Template> templates;
	private int kind;
	private Ctx ctx;
	private Rect dash = Rect.ZERO, screen = Rect.ZERO;

	AddGoalDialog(ShardData data, Consumer<Goal> onAdd) {
		this.data = data;
		this.onAdd = onAdd;
		templates = Templates.all(data);
		type = new Segmented(new String[] {"Attribute", "Stat", "Amount", "Template"}, 0, i -> {
			kind = i;
			rebuild();
		});
		shard = new ShardPicker("Search a shard", s -> updateHint(), this::relayout);
		List<String> stats = new ArrayList<>();
		for (String s : data.statIndex().keySet()) stats.add(s.equalsIgnoreCase("Hunting Fortune") ? "Hunter Fortune" : s);
		stat = new ChoicePicker("Search a stat", stats, 6, s -> updateHint(), this::relayout);
		List<String> names = new ArrayList<>();
		for (Templates.Template t : templates) names.add(t.name());
		template = new ChoicePicker("Search a template", names, 7, s -> updateHint(), this::relayout);
		amount.value("64");
		cancel.onClick(() -> close());
		ok.onClick(this::submit);
		rebuild();
	}

	private void rebuild() {
		children.clear();
		add(title);
		add(type);
		switch (kind) {
			case 0 -> {
				add(shard);
				add(level);
			}
			case 1 -> {
				add(stat);
				add(level);
			}
			case 2 -> {
				add(shard);
				add(amount);
			}
			default -> add(template);
		}
		add(hint);
		add(cancel);
		add(ok);
		updateHint();
		relayout();
	}

	private void updateHint() {
		String h = switch (kind) {
			case 0 -> shard.selected == null ? "Choose a shard and the level you want." : shard.selected.attributeName() + " (" + shard.selected.name() + ")";
			case 1 -> stat.selected == null ? "Every shard that gives this stat is added; you can untick single shards later." : "All shards with " + stat.selected;
			case 2 -> shard.selected == null ? "Own a number of a shard, e.g. for fusions." : "Keep this many " + shard.selected.name();
			default -> template.selected == null ? "Ready-made goals." : template.selected;
		};
		hint.text(h);
		ok.enabled = switch (kind) {
			case 0, 2 -> shard.selected != null;
			case 1 -> stat.selected != null;
			default -> template.selected != null;
		};
	}

	private void submit() {
		Goal g = switch (kind) {
			case 0 -> shard.selected == null ? null : Goal.attribute(shard.selected.id(), level.value);
			case 1 -> stat.selected == null ? null : Goal.stat(stat.selected.equals("Hunter Fortune") ? "Hunting Fortune" : stat.selected, level.value);
			case 2 -> {
				int n;
				try {
					n = Integer.parseInt(amount.value().trim());
				} catch (NumberFormatException e) {
					n = 0;
				}
				yield shard.selected == null || n <= 0 ? null : Goal.amount(shard.selected.id(), n);
			}
			default -> templates.stream().filter(t -> t.name().equals(template.selected)).findFirst().map(t -> t.make().get()).orElse(null);
		};
		if (g == null) return;
		close();
		onAdd.accept(g);
	}

	private void close() {
		if (ctx != null) {
			ctx.focus(null);
			ctx.overlays.close(this);
		}
	}

	@Override
	public boolean modal() {
		return true;
	}

	@Override
	public boolean confirmKey(Ctx x) {
		ctx = x;
		if (ok.enabled) submit();
		return true;
	}

	@Override
	public boolean key(Ctx x, net.minecraft.client.input.KeyEvent e) {
		return x.focus != null && x.focus.key(x, e);
	}

	@Override
	public void place(Rect screen, Rect dash) {
		this.screen = screen;
		this.dash = dash;
		relayout();
	}

	private void relayout() {
		int w = Math.min(W, Math.max(200, dash.w() - 2 * Ui.PAD));
		int iw = w - 2 * Ui.PAD;
		int pickH = switch (kind) {
			case 0, 2 -> shard.height();
			case 1 -> stat.height();
			default -> template.height();
		};
		int hh = hint.heightFor(iw);
		int h = Ui.PAD + 12 + Ui.S8 + Ui.CONTROL_H + Ui.S12 + Math.max(pickH, 7 * 18 + 24) + Ui.S8 + (kind == 3 ? 0 : Ui.CONTROL_H + Ui.S8) + hh
				+ Ui.S16 + Ui.CONTROL_H + Ui.PAD;
		b = new Rect(dash.x() + (dash.w() - w) / 2, dash.y() + Math.max(8, (dash.h() - h) / 2), w, h);
		int x = b.x() + Ui.PAD, y = b.y() + Ui.PAD;
		title.bounds(new Rect(x, y, iw, 9));
		y += 12 + Ui.S8;
		type.bounds(new Rect(x, y, iw, Ui.CONTROL_H));
		y += Ui.CONTROL_H + Ui.S12;
		int listTop = y;
		switch (kind) {
			case 0 -> shard.bounds(new Rect(x, y, iw, shard.height()));
			case 1 -> stat.bounds(new Rect(x, y, iw, stat.height()));
			case 2 -> shard.bounds(new Rect(x, y, iw, shard.height()));
			default -> template.bounds(new Rect(x, y, iw, template.height()));
		}
		y = listTop + Math.max(pickH, 7 * 18 + 24) + Ui.S8;
		if (kind == 0 || kind == 1) level.bounds(new Rect(x + 60, y, 90, Ui.CONTROL_H));
		if (kind == 2) amount.bounds(new Rect(x + 60, y, 90, Ui.CONTROL_H));
		if (kind != 3) y += Ui.CONTROL_H + Ui.S8;
		hint.bounds(new Rect(x, y, iw, hh));
		int by = b.bottom() - Ui.PAD - Ui.CONTROL_H;
		ok.bounds(new Rect(b.right() - Ui.PAD - 70, by, 70, Ui.CONTROL_H));
		cancel.bounds(new Rect(ok.bounds().x() - Ui.S8 - 70, by, 70, Ui.CONTROL_H));
	}

	@Override
	public boolean mouseDown(Ctx x, double mx, double my, int button) {
		ctx = x;
		return super.mouseDown(x, mx, my, button);
	}

	@Override
	public void render(Ctx x) {
		ctx = x;
		float t = openT(x);
		x.c.pushAlpha(t);
		x.c.shadow(b.x(), b.y(), b.w(), b.h(), Ui.R_CARD, 16, 6, Math.max(Palette.theme().shadow(), 0x40000000));
		x.c.round(b, Ui.R_CARD, Palette.raised());
		x.c.outline(b, Ui.R_CARD, x.c.hair(), Palette.line());
		if (kind == 0 || kind == 1) x.c.text("Level", b.x() + Ui.PAD, level.bounds().y() + 6, Typo.Role.BODY, Palette.text2());
		if (kind == 2) x.c.text("Amount", b.x() + Ui.PAD, amount.bounds().y() + 6, Typo.Role.BODY, Palette.text2());
		renderChildren(x);
		x.c.popAlpha();
	}
}
