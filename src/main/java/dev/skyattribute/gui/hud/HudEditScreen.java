package dev.skyattribute.gui.hud;

import dev.skyattribute.config.Settings;
import dev.skyattribute.data.ShardDb;
import dev.skyattribute.hud.HudBuilder;
import dev.skyattribute.hud.HudPlacement;
import dev.skyattribute.ui.Argb;
import dev.skyattribute.ui.Canvas;
import dev.skyattribute.ui.Palette;
import dev.skyattribute.ui.Rect;
import dev.skyattribute.ui.Typo;
import dev.skyattribute.ui.widget.Ctx;
import dev.skyattribute.util.Guard;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import com.mojang.blaze3d.platform.InputConstants;

/**
 * Bearbeiten-Modus: die HUD-Karte direkt im Spiel-Bild verschieben (ziehen). Beim Loslassen wird die Position als Anker
 * plus Anteil gespeichert. Esc/Enter beendet, R setzt zurück (links, mittlere Höhe). Pausiert das Spiel nicht.
 */
public final class HudEditScreen extends Screen {
	private final Screen parent;
	private final Ctx ctx = new Ctx();
	private final HudCard card = new HudCard();
	private int laid = -1;
	private boolean dragging;
	private double grabX, grabY;
	private int dragX, dragY;

	public HudEditScreen(Screen parent) {
		super(Component.literal("Move HUD"));
		this.parent = parent;
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}

	@Override
	public void onClose() {
		minecraft.gui.setScreen(parent);
	}

	private int unit() {
		return HudRenderer.unit(minecraft);
	}

	/** GUI-Koordinate → Entwurfs-Einheit des HUD. */
	private double toUnit(double gui) {
		return gui * minecraft.getWindow().getGuiScale() / unit();
	}

	private HudBuilder.View shown() {
		HudBuilder.View v = HudState.view();
		return v.empty() && HudState.hunt().empty() ? HudCard.sample(ShardDb.get()) : v;
	}

	/** Beispielzeilen für Fallen und Sitzung, solange die Karte nur ein Beispiel zeigt. */
	private dev.skyattribute.hunt.HuntHud shownHunt() {
		return HudState.view().empty() && HudState.hunt().empty() ? HudCard.sampleHunt() : HudState.hunt();
	}

	@Override
	public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
		g.fill(0, 0, width, height, 0x22000000); // leicht abgedunkelt: man sieht, dass man bearbeitet
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
		if (!Guard.run(HudState.GUARD, () -> draw(g))) onClose();
	}

	private void draw(GuiGraphicsExtractor g) {
		if (laid != HudState.revision() + Settings.revision() * 31) {
			card.layout(shown(), HudState.options(), ShardDb.get(), shownHunt());
			laid = HudState.revision() + Settings.revision() * 31;
		}
		int s = unit();
		int sw = minecraft.getWindow().getWidth() / s, sh = minecraft.getWindow().getHeight() / s;
		int[] p = dragging ? new int[] {dragX, dragY} : HudPlacement.position(HudRenderer.placement(), sw, sh, card.width(), card.height());
		g.pose().pushMatrix();
		Canvas c = new Canvas(g, s);
		try {
			g.pose().scale(s / (float) minecraft.getWindow().getGuiScale(), s / (float) minecraft.getWindow().getGuiScale());
			ctx.c = c;
			ctx.motion.frame();
			card.render(ctx, p[0], p[1], Settings.get().hudOpacity, System.currentTimeMillis());
			Rect r = new Rect(p[0] - 2, p[1] - 2, card.width() + 4, card.height() + 4);
			c.outline(r, 5, 1, Argb.fade(Palette.accent(), dragging ? 1f : 0.7f));
			String hint = "Drag the HUD  ·  Esc to finish  ·  R to reset";
			int hw = Typo.width(hint, Typo.Role.BODY);
			c.round((sw - hw) / 2f - 8, 8, hw + 16, 16, 4, Argb.fade(Palette.window() | 0xFF000000, 0.85f));
			c.text(hint, (sw - hw) / 2, 13, Typo.Role.BODY, Palette.text1());
			c.flush();
		} catch (RuntimeException e) {
			c.unwind();
			throw e;
		} finally {
			g.pose().popMatrix();
		}
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent e, boolean doubleClick) {
		if (dev.skyattribute.util.Mc.button(e) != 0) return false;
		int s = unit();
		int sw = minecraft.getWindow().getWidth() / s, sh = minecraft.getWindow().getHeight() / s;
		int[] p = HudPlacement.position(HudRenderer.placement(), sw, sh, card.width(), card.height());
		double mx = toUnit(e.x()), my = toUnit(e.y());
		if (mx >= p[0] && mx <= p[0] + card.width() && my >= p[1] && my <= p[1] + card.height()) {
			dragging = true;
			grabX = mx - p[0];
			grabY = my - p[1];
			dragX = p[0];
			dragY = p[1];
			return true;
		}
		return false;
	}

	@Override
	public boolean mouseDragged(MouseButtonEvent e, double dx, double dy) {
		if (!dragging) return false;
		dragX = (int) Math.round(toUnit(e.x()) - grabX);
		dragY = (int) Math.round(toUnit(e.y()) - grabY);
		return true;
	}

	@Override
	public boolean mouseReleased(MouseButtonEvent e) {
		if (!dragging) return false;
		dragging = false;
		int s = unit();
		int sw = minecraft.getWindow().getWidth() / s, sh = minecraft.getWindow().getHeight() / s;
		save(HudPlacement.fromPixels(dragX, dragY, sw, sh, card.width(), card.height()));
		return true;
	}

	@Override
	public boolean keyPressed(KeyEvent e) {
		if (e.key() == InputConstants.KEY_R) {
			save(new HudPlacement.Placement(Settings.ANCHOR_START, Settings.ANCHOR_CENTER, 0.008, 0));
			return true;
		}
		if (e.key() == InputConstants.KEY_RETURN || e.key() == InputConstants.KEY_NUMPADENTER) {
			onClose();
			return true;
		}
		return super.keyPressed(e);
	}

	private static void save(HudPlacement.Placement p) {
		Settings s = Settings.get();
		s.hudAnchorX = p.ax();
		s.hudAnchorY = p.ay();
		s.hudFx = p.fx();
		s.hudFy = p.fy();
		Settings.changed();
	}
}
