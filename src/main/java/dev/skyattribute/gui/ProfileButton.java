package dev.skyattribute.gui;

import dev.skyattribute.config.PlanStore;
import dev.skyattribute.planner.PlanProfile;
import dev.skyattribute.ui.Argb;
import dev.skyattribute.ui.Icon;
import dev.skyattribute.ui.Palette;
import dev.skyattribute.ui.Typo;
import dev.skyattribute.ui.Ui;
import dev.skyattribute.ui.overlay.DialogOverlay;
import dev.skyattribute.ui.overlay.InputDialog;
import dev.skyattribute.ui.overlay.MenuOverlay;
import dev.skyattribute.ui.widget.Ctx;
import dev.skyattribute.ui.widget.Pressable;

import java.util.ArrayList;
import java.util.List;

/** Profil-Wechsler in der Kopfzeile: Plan-Profile wechseln, anlegen, umbenennen, kopieren, löschen. */
final class ProfileButton extends Pressable {
	private String shown = "";
	private String shownFor = "";
	private boolean open;

	ProfileButton() {
		tooltip = "Plan profile";
	}

	@Override
	public int preferredWidth() {
		return 112;
	}

	@Override
	protected void layout() {
		shownFor = PlanStore.active().name;
		shown = Typo.fit(shownFor, b.w() - 2 * Ui.S8 - 2 * Ui.ICON - 2 * Ui.S4, Typo.Role.BODY);
	}

	@Override
	protected void click(Ctx x) {
		open = true;
		List<MenuOverlay.Item> items = new ArrayList<>();
		PlanProfile active = PlanStore.active();
		for (PlanProfile p : PlanStore.all()) {
			items.add(MenuOverlay.Item.of(p.name + "  (" + p.goals.size() + (p.goals.size() == 1 ? " goal)" : " goals)"), null, p == active,
					() -> PlanStore.switchTo(p)));
		}
		items.add(MenuOverlay.Item.separator());
		items.add(MenuOverlay.Item.action("New profile…", Icon.PLUS, () -> x.overlays.open(new InputDialog("New plan profile",
				"A profile holds goals, pinned recipes and plan settings. Your shards stay the same.", "", v -> PlanStore.create(v)))));
		items.add(MenuOverlay.Item.of("Rename…", Icon.SLIDERS, false, () -> x.overlays.open(new InputDialog("Rename profile", "New name",
				active.name, v -> PlanStore.rename(active, v)))));
		items.add(MenuOverlay.Item.of("Duplicate", Icon.BOX, false, () -> PlanStore.duplicate(active)));
		if (PlanStore.all().size() > 1) {
			items.add(MenuOverlay.Item.of("Delete…", Icon.CROSS, false, () -> x.overlays.open(new DialogOverlay("Delete \"" + active.name + "\"?",
					"Its goals and pinned recipes are removed. Your shards stay.", "Delete", true, () -> PlanStore.delete(active)))));
		}
		items.add(MenuOverlay.Item.separator());
		items.add(MenuOverlay.Item.of("Copy plan code", Icon.BOX, false, () -> copyCode(x, active)));
		items.add(MenuOverlay.Item.of("Import plan code…", Icon.PLUS, false, () -> importCode(x)));
		x.overlays.open(new MenuOverlay(b, items, () -> open = false));
	}

	/** Plan als Text-Code in die Zwischenablage (Ziele, Pins, Schalter; kein Bestand). */
	private static void copyCode(Ctx x, PlanProfile p) {
		try {
			net.minecraft.client.Minecraft.getInstance().keyboardHandler.setClipboard(dev.skyattribute.planner.PlanCode.encode(p));
			x.overlays.toast("Plan code copied", Icon.CHECK, dev.skyattribute.ui.Palette.Status.SUCCESS);
		} catch (RuntimeException e) {
			dev.skyattribute.SkyAttribute.LOG.warn("SkyAttribute: plan code failed", e);
			x.overlays.toast("Could not copy the plan code", Icon.WARNING, dev.skyattribute.ui.Palette.Status.WARNING);
		}
	}

	/** Code einfügen, prüfen und als NEUES Profil anlegen (nie überschreiben). */
	private static void importCode(Ctx x) {
		String clip = "";
		try {
			clip = net.minecraft.client.Minecraft.getInstance().keyboardHandler.getClipboard();
		} catch (RuntimeException ignored) {
		}
		String pre = clip != null && clip.trim().startsWith(dev.skyattribute.planner.PlanCode.PREFIX) ? clip.trim() : "";
		x.overlays.open(new InputDialog("Import plan code", "Paste a code from \"Copy plan code\". It becomes a new profile; nothing is overwritten.",
				pre, v -> {
					try {
						PlanProfile p = PlanStore.importProfile(dev.skyattribute.planner.PlanCode.decode(v));
						x.overlays.toast("Imported as \"" + p.name + "\"", Icon.CHECK, dev.skyattribute.ui.Palette.Status.SUCCESS);
					} catch (dev.skyattribute.planner.PlanCode.BadCode e) {
						x.overlays.toast("Not a valid plan code: " + e.getMessage(), Icon.WARNING, dev.skyattribute.ui.Palette.Status.WARNING);
					}
				}).maxLength(65536).okLabel("Import"));
	}

	@Override
	public void render(Ctx x) {
		if (!shownFor.equals(PlanStore.active().name)) layout();
		float hot = Math.max(hoverT(x), open ? 1f : 0f);
		x.c.round(b, Ui.R_CONTROL, Argb.mix(Palette.control(), Argb.mix(Palette.control(), Palette.text1(), 0.10f), hot));
		// a round frame with your skin's face (redesign R3, like SkyGlass); the person symbol until the game knows the skin
		int fs = 12, fx = b.x() + 5, fy = b.y() + (b.h() - fs) / 2;
		x.c.round(fx - 1, fy - 1, fs + 2, fs + 2, (fs + 2) / 2f, Palette.accent());
		if (!x.c.face(fx + 1, fy + 1, fs - 2)) x.c.icon(Icon.USER, fx + (fs - Ui.ICON) / 2f, fy + (fs - Ui.ICON) / 2f, 1, Palette.onAccent());
		x.c.text(shown, b.x() + Ui.S8 + Ui.ICON + Ui.S4 + 2, b.y() + (b.h() - Typo.capHeight(Typo.Role.BODY)) / 2, Typo.Role.BODY, Palette.text1());
		x.c.icon(Icon.CHEVRON_DOWN, b.right() - Ui.S8 - Ui.ICON, b.y() + (b.h() - Ui.ICON) / 2f + 1, 1, Palette.text2());
	}
}
