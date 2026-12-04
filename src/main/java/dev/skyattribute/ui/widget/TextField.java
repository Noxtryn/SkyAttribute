package dev.skyattribute.ui.widget;

import dev.skyattribute.ui.Argb;
import dev.skyattribute.ui.Icon;
import dev.skyattribute.ui.Palette;
import dev.skyattribute.ui.Rect;
import dev.skyattribute.ui.Typo;
import dev.skyattribute.ui.Ui;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.MouseButtonInfo;
import net.minecraft.network.chat.Component;
import com.mojang.blaze3d.platform.InputConstants;

import java.util.function.Consumer;

/**
 * Textfeld bzw. Suchfeld. Das Tippen (Cursor, Markieren, Zwischenablage, Strg+A/C/V/X) übernimmt Minecrafts EditBox,
 * wir zeichnen nur Hintergrund, Symbol, Platzhalter und Löschen-Knopf. Ausnahme von "Text nur über Typo": die EditBox
 * zeichnet ihren Text selbst (Minecraft-Schrift). Geprüft an 26.2: ohne Rahmen liegt ihr Text genau bei (x, y).
 */
public class TextField extends Widget {
	private final EditBox box;
	private String placeholder;
	private String shownPlaceholder = "";
	private Icon icon;
	private boolean clearable;
	private Consumer<String> onChange;
	private Consumer<String> onSubmit;
	private Runnable onUp;
	private boolean pill;
	private int insetRight;

	public TextField(String placeholder) {
		this.placeholder = placeholder;
		box = new EditBox(Minecraft.getInstance().font, 0, 0, 10, 9, Component.literal(placeholder));
		box.setBordered(false);
		box.setTextShadow(false);
		box.setMaxLength(256);
		box.setResponder(s -> {
			if (onChange != null) onChange.accept(s);
		});
	}

	/** Suchfeld: Lupe links, Löschen-Knopf rechts. */
	public static TextField search(String placeholder) {
		TextField t = new TextField(placeholder);
		t.icon = Icon.SEARCH;
		t.clearable = true;
		return t;
	}

	/** Inhalt verdeckt zeigen (Schlüssel): Sternchen statt Zeichen, auch beim Tippen. */
	public TextField masked() {
		box.addFormatter((s, off) -> net.minecraft.util.FormattedCharSequence.forward("*".repeat(s.length()), net.minecraft.network.chat.Style.EMPTY));
		return this;
	}

	public TextField icon(Icon i) {
		icon = i;
		return this;
	}

	public TextField onChange(Consumer<String> c) {
		onChange = c;
		return this;
	}

	public TextField onSubmit(Consumer<String> c) {
		onSubmit = c;
		return this;
	}

	/** Pfeil hoch (z. B. letzte Eingabe zurückholen). */
	public TextField onUp(Runnable r) {
		onUp = r;
		return this;
	}

	/** Runde Enden (Pille), z. B. das Eingabefeld der KI. */
	public TextField pill() {
		pill = true;
		return this;
	}

	/** Platz rechts im Feld frei lassen (für einen Knopf im Feld). */
	public TextField insetRight(int w) {
		insetRight = Math.max(0, w);
		return this;
	}

	/** Platzhalter ändern (z. B. in der Sprache des Gesprächs). */
	public void placeholder(String p) {
		if (p == null || p.equals(placeholder)) return;
		placeholder = p;
		layout();
	}

	public TextField maxLength(int n) {
		box.setMaxLength(n);
		return this;
	}

	public String value() {
		return box.getValue();
	}

	public void value(String v) {
		box.setValue(v);
	}

	@Override
	public int preferredHeight() {
		return Ui.CONTROL_H;
	}

	private int padLeft() {
		return (pill ? Ui.S12 - 2 : Ui.S8) + (icon != null ? Ui.ICON + Ui.S4 + 2 : 0);
	}

	private Rect clearRect() {
		return new Rect(b.right() - b.h(), b.y(), b.h(), b.h());
	}

	@Override
	protected void layout() {
		int left = padLeft();
		int right = clearable ? b.h() : Math.max(Ui.S8, insetRight);
		int w = Math.max(4, b.w() - left - right);
		box.setX(b.x() + left);
		box.setY(b.y() + (b.h() - 8) / 2);
		box.setWidth(w);
		box.setHeight(9);
		// Wert vor dem Layout gesetzt (Breite 10): die EditBox hat ans Ende gescrollt und zeigt nur den Rest ("0" statt
		// "#40C8E0", Selbsttest Lauf 3). Ohne Fokus wieder von vorn anzeigen.
		box.moveCursorToStart(false);
		if (box.isFocused()) box.moveCursorToEnd(false);
		shownPlaceholder = Typo.fit(placeholder, w, Typo.Role.BODY);
	}

	@Override
	public boolean interactive() {
		return true;
	}

	@Override
	public boolean focusable() {
		return true;
	}

	@Override
	public void focusChanged(Ctx x, boolean focused) {
		box.setFocused(focused);
		// beim Fokussieren ans Ende (weiterschreiben), beim Verlassen wieder von vorn anzeigen
		if (focused) box.moveCursorToEnd(false);
		else box.moveCursorToStart(false);
	}

	@Override
	public boolean mouseDown(Ctx x, double mx, double my, int button) {
		if (!enabled) return false;
		if (clearable && !box.getValue().isEmpty() && clearRect().contains(mx, my)) {
			box.setValue("");
			x.focus(this);
			return true;
		}
		x.focus(this);
		x.capture(this);
		box.onClick(new MouseButtonEvent(mx, my, new MouseButtonInfo(button, 0)), false);
		return true;
	}

	@Override
	public boolean key(Ctx x, KeyEvent e) {
		if (!enabled) return false;
		if (e.key() == InputConstants.KEY_RETURN || e.key() == InputConstants.KEY_NUMPADENTER) {
			if (onSubmit != null) onSubmit.accept(box.getValue());
			return true;
		}
		if (e.key() == InputConstants.KEY_ESCAPE) return false;
		if (e.key() == InputConstants.KEY_UP && onUp != null) {
			onUp.run();
			box.moveCursorToEnd(false);
			return true;
		}
		box.keyPressed(e);
		return true; // getippte Tasten nie an das Spiel weitergeben
	}

	@Override
	public boolean chars(Ctx x, CharacterEvent e) {
		return enabled && box.charTyped(e);
	}

	@Override
	public void render(Ctx x) {
		boolean f = focused(x);
		float hot = hoverT(x);
		x.c.pushAlpha(enabledAlpha());
		int bg = Argb.mix(Palette.control(), Argb.mix(Palette.control(), Palette.text1(), 0.06f), hot);
		float r = pill ? b.h() / 2f : Ui.R_CONTROL;
		x.c.round(b, r, bg);
		if (f) x.c.outline(b.x() - 1, b.y() - 1, b.w() + 2, b.h() + 2, r + 1, 1, Palette.focusRing());
		if (icon != null) x.c.icon(icon, b.x() + Ui.S8, b.y() + (b.h() - Ui.ICON) / 2f, 1, f ? Palette.text2() : Palette.text3());
		boolean empty = box.getValue().isEmpty();
		if (empty && !f) {
			x.c.text(shownPlaceholder, b.x() + padLeft(), b.y() + (b.h() - Typo.capHeight(Typo.Role.BODY)) / 2, Typo.Role.BODY, Palette.text3());
		}
		if (clearable && !empty) {
			Rect cr = clearRect();
			boolean ch = x.hover == this && cr.contains(x.mx(), x.my());
			x.c.round(cr.center(12, 12), 6, ch ? Palette.text2() : Palette.text3());
			x.c.icon(Icon.CROSS, cr.x() + (cr.w() - 9) / 2f, cr.y() + (cr.h() - 9) / 2f, 1, Palette.window() | 0xFF000000);
		}
		x.c.popAlpha();
		if (!empty || f) {
			// EditBox zeichnet sofort: vorher Flächen abgeben, damit der Text darüber liegt
			x.c.flush();
			box.setEditable(enabled);
			box.setTextColor(Argb.fade(Palette.text1(), x.c.alpha() * enabledAlpha()));
			box.setTextColorUneditable(Argb.fade(Palette.text2(), x.c.alpha()));
			box.extractWidgetRenderState(x.c.graphics(), (int) x.mx(), (int) x.my(), 0);
		}
	}
}
