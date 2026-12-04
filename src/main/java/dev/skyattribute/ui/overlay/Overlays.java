package dev.skyattribute.ui.overlay;

import dev.skyattribute.ui.Argb;
import dev.skyattribute.ui.Icon;
import dev.skyattribute.ui.Palette;
import dev.skyattribute.ui.Rect;
import dev.skyattribute.ui.Typo;
import dev.skyattribute.ui.Ui;
import dev.skyattribute.ui.widget.Ctx;
import dev.skyattribute.ui.widget.Widget;
import net.minecraft.client.input.KeyEvent;
import com.mojang.blaze3d.platform.InputConstants;

import java.util.ArrayList;
import java.util.List;

/**
 * Die oberste Ebene eines Screens: offene Menüs und Dialoge (als Stapel), der kurze Hinweis (Toast) und der Tooltip.
 * Alles hier wird nach {@code nextStratum} gezeichnet, liegt also sicher über dem Dashboard.
 */
public final class Overlays {
	private final List<Overlay> stack = new ArrayList<>();
	private Rect screen = Rect.ZERO, dash = Rect.ZERO;
	private Ctx pendingCtx;

	// Toast
	private String toastText;
	private Icon toastIcon;
	private Palette.Status toastStatus;
	private float toastLeft;
	private int toastW;
	private final Object toastKey = new Object();

	// Tooltip (Breite gemerkt, nicht pro Frame messen)
	private String tipText;
	private int tipW;

	public void place(Rect screen, Rect dash) {
		this.screen = screen;
		this.dash = dash;
		for (Overlay o : stack) o.place(screen, dash);
	}

	public void bind(Ctx x) {
		pendingCtx = x;
	}

	public void open(Overlay o) {
		stack.add(o);
		o.place(screen, dash);
		if (pendingCtx != null) {
			pendingCtx.motion.snap(o, 0f);
			pendingCtx.motion.snap(o.scrimKey, 0f);
		}
	}

	public void open(Overlay o, Runnable onClose) {
		o.onClose = onClose;
		open(o);
	}

	public void close(Overlay o) {
		if (stack.remove(o) && o.onClose != null) o.onClose.run();
	}

	public void closeAll() {
		while (!stack.isEmpty()) close(stack.getLast());
	}

	public boolean any() {
		return !stack.isEmpty();
	}

	public Overlay top() {
		return stack.isEmpty() ? null : stack.getLast();
	}

	/** Kurzer Hinweis unten im Dashboard (etwa drei Sekunden). */
	public void toast(String text, Icon icon, Palette.Status status) {
		toastText = text;
		toastIcon = icon;
		toastStatus = status;
		toastLeft = 2.8f;
		toastW = Typo.width(text, Typo.Role.BODY) + (icon != null ? Ui.ICON + Ui.S8 : 0) + 2 * Ui.S12;
		if (pendingCtx != null) pendingCtx.motion.snap(toastKey, 0f);
	}

	// ------------------------------------------------------------------ Eingaben

	public Widget hit(double mx, double my) {
		Overlay t = top();
		if (t == null) return null;
		Widget h = t.hit(mx, my);
		if (h != null) return h;
		return t.bounds().contains(mx, my) || t.modal() ? t : null;
	}

	/** True = verbraucht (dann nicht an das Dashboard weitergeben). */
	public boolean mouseDown(Ctx x, double mx, double my, int button) {
		Overlay t = top();
		if (t == null) return false;
		if (t.bounds().contains(mx, my)) {
			t.mouseDown(x, mx, my, button);
			return true;
		}
		if (!t.modal()) close(t);
		return true;
	}

	public boolean scroll(Ctx x, double mx, double my, double amount) {
		Overlay t = top();
		if (t == null) return false;
		if (t.bounds().contains(mx, my)) t.scroll(x, mx, my, amount);
		else if (!t.modal()) close(t);
		return true;
	}

	public boolean key(Ctx x, KeyEvent e) {
		Overlay t = top();
		if (t == null) return false;
		if (e.key() == InputConstants.KEY_ESCAPE) {
			if (t.modal()) x.focus(null); // Textfeld im Dialog verliert den Fokus mit dem Dialog
			close(t);
			return true;
		}
		if (e.key() == InputConstants.KEY_RETURN || e.key() == InputConstants.KEY_NUMPADENTER) {
			t.confirmKey(x);
			return true;
		}
		return t.key(x, e) || t.modal(); // erst das Overlay (z. B. Textfeld im Dialog), modal schluckt den Rest
	}

	// ------------------------------------------------------------------ Zeichnen

	public void render(Ctx x) {
		String tip = x.tooltip();
		if (toastLeft > 0) toastLeft -= x.motion.dt();
		boolean toast = toastText != null && (toastLeft > 0 || x.motion.spring(toastKey, 0f) > 0.01f);
		if (stack.isEmpty() && !toast && tip == null) return;
		x.c.nextLayer();
		for (Overlay o : stack) {
			if (o.modal()) {
				float t = x.motion.spring(o.scrimKey, 1f);
				x.c.rect(screen, Argb.fade(Palette.theme().scrim(), t));
			}
			o.render(x);
		}
		if (toast) renderToast(x);
		if (tip != null) renderTooltip(x, tip);
	}

	private void renderToast(Ctx x) {
		float t = x.motion.spring(toastKey, toastLeft > 0 ? 1f : 0f);
		if (t <= 0.01f) {
			if (toastLeft <= 0) toastText = null;
			return;
		}
		int h = 24;
		Rect r = new Rect(dash.x() + (dash.w() - toastW) / 2, Math.round(dash.bottom() - Ui.S24 - h + (1 - t) * 10), toastW, h);
		x.c.pushAlpha(t);
		x.c.shadow(r.x(), r.y(), r.w(), r.h(), h / 2f, 8, 3, Math.max(Palette.theme().shadow(), 0x30000000));
		x.c.round(r, h / 2f, Palette.raised());
		x.c.outline(r, h / 2f, x.c.hair(), Palette.line());
		int tx = r.x() + Ui.S12;
		if (toastIcon != null) {
			x.c.icon(toastIcon, tx, r.y() + (h - Ui.ICON) / 2f, 1, toastStatus.color());
			tx += Ui.ICON + Ui.S8;
		}
		x.c.text(toastText, tx, r.y() + (h - Typo.capHeight(Typo.Role.BODY)) / 2, Typo.Role.BODY, Palette.text1());
		x.c.popAlpha();
	}

	private void renderTooltip(Ctx x, String tip) {
		if (!tip.equals(tipText)) {
			tipText = tip;
			tipW = Typo.width(tip, Typo.Role.BODY);
		}
		int w = tipW + 2 * Ui.S8, h = 18;
		int tx = (int) Math.round(x.mouseX) + 10, ty = (int) Math.round(x.mouseY) + 12;
		if (tx + w > screen.right() - 4) tx = (int) Math.round(x.mouseX) - w - 4;
		if (ty + h > screen.bottom() - 4) ty = (int) Math.round(x.mouseY) - h - 4;
		Rect r = new Rect(tx, ty, w, h);
		drawTooltip(x, r, tip);
	}

	/** Tooltip-Kasten (auch für die Galerie). */
	public static void drawTooltip(Ctx x, Rect r, String text) {
		x.c.shadow(r.x(), r.y(), r.w(), r.h(), Ui.R_CONTROL, 5, 2, Math.max(Palette.theme().shadow(), 0x28000000));
		x.c.round(r, Ui.R_CONTROL, Palette.raised());
		x.c.outline(r, Ui.R_CONTROL, x.c.hair(), Palette.line());
		x.c.text(text, r.x() + Ui.S8, r.y() + (r.h() - Typo.capHeight(Typo.Role.BODY)) / 2, Typo.Role.BODY, Palette.text1());
	}

	/** Hinweis-Pille (für die Galerie). */
	public static void drawToast(Ctx x, Rect r, String text, Icon icon, Palette.Status s) {
		x.c.shadow(r.x(), r.y(), r.w(), r.h(), r.h() / 2f, 8, 3, Math.max(Palette.theme().shadow(), 0x30000000));
		x.c.round(r, r.h() / 2f, Palette.raised());
		x.c.outline(r, r.h() / 2f, x.c.hair(), Palette.line());
		int tx = r.x() + Ui.S12;
		if (icon != null) {
			x.c.icon(icon, tx, r.y() + (r.h() - Ui.ICON) / 2f, 1, s.color());
			tx += Ui.ICON + Ui.S8;
		}
		x.c.text(text, tx, r.y() + (r.h() - Typo.capHeight(Typo.Role.BODY)) / 2, Typo.Role.BODY, Palette.text1());
	}
}
