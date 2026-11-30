package dev.skyattribute.gui.fusion;

import dev.skyattribute.config.Settings;
import dev.skyattribute.data.Shard;
import dev.skyattribute.fusionhelp.FuseQueue;
import dev.skyattribute.fusionhelp.FuseStep;
import dev.skyattribute.input.SkyAttributeKeys;
import dev.skyattribute.mixin.ContainerScreenAccessor;
import dev.skyattribute.ui.Argb;
import dev.skyattribute.ui.Canvas;
import dev.skyattribute.ui.Icon;
import dev.skyattribute.ui.Palette;
import dev.skyattribute.ui.Rect;
import dev.skyattribute.ui.Typo;
import dev.skyattribute.ui.widget.Ctx;
import dev.skyattribute.ui.widget.ShardIcon;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;

import java.util.ArrayList;
import java.util.List;

/**
 * Zeichnet den Fusion-Helfer über dem Menü der Fusion Machine: Panel links oder rechts (wo Platz ist), Markierung des
 * nächsten Slots mit leicht abgedunkeltem Rest, Hinweis am Slot nach einem aufgehaltenen Klick, Titel. Das Layout entsteht
 * nur, wenn sich die Anzeige ändert; pro Frame nur Zeichnen. Alle Flächen bündelt der Canvas zu einem Element; Tooltips des
 * Spiels kommen danach und liegen deshalb immer darüber.
 */
final class FusionOverlay {
	static final int W = 172, PAD = 6, LINE = 11, ICON = 9;
	private static final long NOTICE_MILLIS = 1800, TITLE_SMALL = 2200, TITLE_BIG = 3200;
	private static final Ctx CTX = new Ctx();

	/** Ein Stück des Panels: Text (mit optionalem Icon), Balken, Trennlinie. Farben erst beim Zeichnen (Theme). */
	private record Op(int kind, String text, Shard icon, int x, int y, int w, Typo.Role role, int color, float value) {}

	private static final int TEXT = 0, BAR = 1, RULE = 2;
	private static final int C1 = 0, C2 = 1, C3 = 2, ACC = 3, OK = 4, WARN = 5, BAD = 6;
	private static final List<Op> OPS = new ArrayList<>();
	private static int laid = -1, laidSettings = -1, h;
	private static volatile long lastNanos;

	private FusionOverlay() {}

	static long lastNanos() {
		return lastNanos;
	}

	private static int color(int c) {
		return switch (c) {
			case C1 -> Palette.text1();
			case C2 -> Palette.text2();
			case C3 -> Palette.text3();
			case ACC -> Palette.accentText();
			case OK -> Palette.Status.SUCCESS.color();
			case WARN -> Palette.Status.WARNING.color();
			default -> Palette.Status.DANGER.color();
		};
	}

	private static void text(String s, Shard icon, int x, int y, Typo.Role r, int c) {
		OPS.add(new Op(TEXT, s, icon, x, y, 0, r, c, 0));
	}

	/** Zeilenumbruch nach Wörtern auf {@code w} Einheiten. */
	private static List<String> wrap(String s, int w, Typo.Role r) {
		List<String> out = new ArrayList<>();
		StringBuilder line = new StringBuilder();
		for (String word : s.split(" ")) {
			String next = line.isEmpty() ? word : line + " " + word;
			if (Typo.width(next, r) > w && !line.isEmpty()) {
				out.add(line.toString());
				line = new StringBuilder(word);
			} else line = new StringBuilder(next);
		}
		if (!line.isEmpty()) out.add(line.toString());
		return out;
	}

	/** Panel neu anordnen (nur bei neuer Anzeige oder Einstellung). */
	private static void layout() {
		OPS.clear();
		int inner = W - 2 * PAD, y = PAD;
		FuseQueue q = FusionHelper.queue;
		FuseQueue.Entry e = q.current();
		text("NEXT FUSION", null, PAD, y, Typo.Role.MUTED, C3);
		if (FusionHelper.mismatch()) text("?", null, W - PAD - Typo.width("?", Typo.Role.BODY), y, Typo.Role.BODY, WARN);
		y += LINE;
		if (e != null) {
			FuseStep s = e.step();
			String aLine = s.same() ? s.aPer() + " + " + s.bPer() + " " + s.a().name() : s.aPer() + " " + s.a().name();
			text(Typo.fit(aLine, inner - ICON - 3, Typo.Role.BODY), s.a(), PAD, y, Typo.Role.BODY, C1);
			y += LINE;
			if (!s.same()) {
				text(Typo.fit(s.bPer() + " " + s.b().name(), inner - ICON - 3, Typo.Role.BODY), s.b(), PAD, y, Typo.Role.BODY, C1);
				y += LINE;
			}
			text(Typo.fit("→ " + s.outPer() + " " + s.result().name(), inner - ICON - 3, Typo.Role.BODY), s.result(), PAD, y, Typo.Role.BODY, ACC);
			y += LINE + 3;
			String count = e.done() + " of " + e.total();
			text(count, null, PAD, y, Typo.Role.BODY, C1);
			int cw = Typo.width(count, Typo.Role.BODY) + 6;
			OPS.add(new Op(BAR, "", null, PAD + cw, y + 3, inner - cw, Typo.Role.BODY, e.state() == FuseQueue.State.TARGET_REACHED ? OK : ACC,
					e.total() <= 0 ? 1f : Math.min(1f, e.done() / (float) e.total())));
			y += LINE;
			int sc = switch (e.state()) {
				case READY -> OK;
				case MISSING -> WARN;
				case TARGET_REACHED -> ACC;
			};
			text(Typo.fit(e.status(), inner, Typo.Role.BODY), null, PAD, y, Typo.Role.BODY, sc);
			y += LINE;
			if (e.state() == FuseQueue.State.READY && e.canNow() < e.remaining()) {
				text("Shards for " + e.canNow() + " of " + e.remaining() + " now", null, PAD, y, Typo.Role.MUTED, C3);
				y += LINE;
			}
		} else {
			String msg = q.planDone() ? "All fusions of your plan are done" : "Nothing to fuse for your plan right now";
			for (String l : wrap(msg, inner, Typo.Role.BODY)) {
				text(l, null, PAD, y, Typo.Role.BODY, q.planDone() ? OK : C2);
				y += LINE;
			}
		}
		List<FuseQueue.Entry> next = q.next(3);
		if (!next.isEmpty()) {
			y += 2;
			OPS.add(new Op(RULE, "", null, PAD, y, inner, Typo.Role.BODY, C3, 0));
			y += 4;
			text("THEN", null, PAD, y, Typo.Role.MUTED, C3);
			y += LINE;
			for (FuseQueue.Entry n : next) {
				String right = n.done() + "/" + n.total();
				int rw = Typo.width(right, Typo.Role.MUTED);
				text(Typo.fit(n.step().label(), inner - ICON - 3 - rw - 4, Typo.Role.MUTED), n.step().result(), PAD, y, Typo.Role.MUTED, C2);
				text(right, null, W - PAD - rw, y, Typo.Role.MUTED, C3);
				y += LINE;
			}
		}
		List<String> foot = new ArrayList<>();
		if (!FusionHelper.view.secure()) foot.add("Menu not recognised for sure yet: text only, no markings.");
		if (q.otherSelected()) foot.add("This pair is not in your plan.");
		if (q.locked()) foot.add("Confirm is locked. Shift-click to fuse anyway.");
		else if (FusionHelper.view.secure() && Settings.get().fusionKey && FusionHelper.markSlot() >= 0 && SkyAttributeKeys.fusionKey() != null
				&& !SkyAttributeKeys.fusionKey().isUnbound()) {
			foot.add(SkyAttributeKeys.fusionKey().getTranslatedKeyMessage().getString() + ": click the marked slot.");
		}
		if (FusionHelper.mismatch()) foot.add("? The machine shows something else than our data (noted).");
		if (!foot.isEmpty()) {
			y += 2;
			OPS.add(new Op(RULE, "", null, PAD, y, inner, Typo.Role.BODY, C3, 0));
			y += 4;
			for (String f : foot) {
				for (String l : wrap(f, inner, Typo.Role.MUTED)) {
					text(l, null, PAD, y, Typo.Role.MUTED, f.startsWith("?") ? WARN : C3);
					y += LINE - 1;
				}
			}
		}
		h = y + PAD - 2;
	}

	static void render(AbstractContainerScreen<?> cs, GuiGraphicsExtractor g, int mx, int my) {
		long t0 = System.nanoTime();
		Settings st = Settings.get();
		Minecraft mc = Minecraft.getInstance();
		if (FusionHelper.screen != cs) return;
		boolean marks = st.fusionMarks && FusionHelper.view.secure();
		long now = System.currentTimeMillis();
		boolean title = FusionHelper.title != null && now - FusionHelper.titleAt < (FusionHelper.titleBig ? TITLE_BIG : TITLE_SMALL);
		boolean notice = FusionHelper.view.secure() && now - FusionHelper.noticeAt < NOTICE_MILLIS && FusionHelper.noticeSlot >= 0;
		if (!st.fusionPanel && !marks && !title && !notice) return;
		if (FusionHelper.revision != laid || Settings.revision() != laidSettings) {
			layout();
			laid = FusionHelper.revision;
			laidSettings = Settings.revision();
		}
		ContainerScreenAccessor acc = (ContainerScreenAccessor) cs;
		int gui = Math.max(1, (int) Math.round(mc.getWindow().getGuiScale()));
		int left = acc.skyattribute$leftPos(), top = acc.skyattribute$topPos(), iw = acc.skyattribute$imageWidth();
		int sw = cs.width, sh = cs.height;
		// Einheit: so groß wie das Menü, kleiner, wenn das Panel sonst neben dem Menü keinen Platz hat
		int s = gui;
		int spaceR = sw - (left + iw) - 4, spaceL = left - 4;
		while (s > 1 && W * s / (float) gui > Math.max(spaceR, spaceL)) s--;
		float k = gui / (float) s; // GUI-Einheit -> Panel-Einheit
		g.pose().pushMatrix();
		Canvas c = new Canvas(g, s);
		try {
			g.pose().scale(1 / k, 1 / k);
			CTX.c = c;
			CTX.motion.frame();
			if (marks) drawMarks(c, cs, left, top, k);
			if (st.fusionPanel) {
				float pw = W / k;
				float px = spaceR >= pw || spaceR >= spaceL ? left + iw + 4 : Math.max(0, left - 4 - pw);
				int ux = Math.round(px * k), uy = Math.round(top * k);
				int maxY = Math.round(sh * k) - h - 2;
				uy = Math.max(2, Math.min(uy, maxY));
				drawPanel(c, ux, uy);
			}
			if (title) drawTitle(c, Math.round(sw * k), Math.round(sh * k), Math.round((left + iw / 2f) * k), Math.round(top * k), now);
			if (notice) {
				Rect avoid = title && FusionHelper.titleBig ? bigTitleBox(Math.round(sw * k), Math.round(sh * k)) : null;
				drawNotice(c, cs, left, top, iw, k, now, avoid);
			}
			c.flush();
		} catch (RuntimeException e) {
			c.unwind();
			throw e;
		} finally {
			g.pose().popMatrix();
		}
		lastNanos = System.nanoTime() - t0;
		dev.skyattribute.gui.SelfTest.hudFrame(lastNanos);
	}

	private static void drawPanel(Canvas c, int x, int y) {
		Rect card = new Rect(x, y, W, h);
		c.round(card, 4, Argb.fade(Palette.window() | 0xFF000000, 0.94f));
		c.outline(card, 4, c.hair(), Palette.line());
		for (Op o : OPS) {
			switch (o.kind) {
				case TEXT -> {
					int tx = x + o.x;
					if (o.icon != null) {
						ShardIcon.draw(CTX, o.icon, new Rect(tx, y + o.y, ICON, ICON));
						tx += ICON + 3;
					}
					c.text(o.text, tx, y + o.y + 1, o.role, color(o.color));
				}
				case BAR -> {
					c.round(x + o.x, y + o.y, o.w, 3, 1, Palette.control());
					if (o.value > 0) c.round(x + o.x, y + o.y, Math.max(3, o.w * o.value), 3, 1, color(o.color));
				}
				default -> c.hline(x + o.x, y + o.y, o.w, Palette.line());
			}
		}
	}

	private static void drawMarks(Canvas c, AbstractContainerScreen<?> cs, int left, int top, float k) {
		int mark = FusionHelper.markSlot();
		int lock = FusionHelper.queue.locked() ? FusionHelper.view.confirmSlot() : -1;
		int dim = 0x55000000;
		for (Slot s : cs.getMenu().slots) {
			if (!s.isActive()) continue;
			float x = (left + s.x) * k, y = (top + s.y) * k, w = 16 * k;
			boolean own = !(s.container instanceof Inventory);
			if (own && s.index == mark) continue;
			c.rect(x, y, w, w, dim);
		}
		if (mark >= 0) {
			Slot s = FusionHelper.slotByIndex(cs, mark);
			if (s != null) {
				float x = (left + s.x) * k, y = (top + s.y) * k, w = 16 * k;
				float t = Math.max(1, k);
				c.outline(x - t, y - t, w + 2 * t, w + 2 * t, 2, t, Palette.accent());
				c.outline(x - 2 * t, y - 2 * t, w + 4 * t, w + 4 * t, 3, t, Argb.fade(Palette.accent(), 0.45f));
			}
		}
		if (lock >= 0) {
			Slot s = FusionHelper.slotByIndex(cs, lock);
			if (s != null) {
				float x = (left + s.x) * k, y = (top + s.y) * k, w = 16 * k;
				float t = Math.max(1, k);
				int red = Palette.Status.DANGER.color();
				c.outline(x - t, y - t, w + 2 * t, w + 2 * t, 2, t, red);
				c.icon(Icon.CROSS, x + w - 6 * Math.max(1, k / 1.5f), y + 1, Math.max(1, k / 1.5f), red);
			}
		}
	}

	// Zeilen des Hinweises, nur neu bei anderem Text oder anderer Breite (nicht pro Frame)
	private static String noticeFor;
	private static int noticeMax = -1, noticeW;
	private static List<String> noticeLines = List.of();

	/**
	 * Hinweis am geklickten Feld. Nie breiter als das Menü (sonst zwei Zeilen, getrennt am "·"), damit er nie über dem Panel
	 * daneben liegt; nie über dem großen Titel (dann unter dem Feld, sonst unter dem Titel).
	 */
	private static void drawNotice(Canvas c, AbstractContainerScreen<?> cs, int left, int top, int iw, float k, long now, Rect avoid) {
		Slot s = FusionHelper.slotByIndex(cs, FusionHelper.noticeSlot);
		if (s == null) return;
		float x0 = left * k + 2, x1 = (left + iw) * k - 2;
		int max = Math.max(40, Math.round(x1 - x0) - 10);
		String t = FusionHelper.noticeText;
		if (!t.equals(noticeFor) || max != noticeMax) {
			List<String> lines = new ArrayList<>();
			if (Typo.width(t, Typo.Role.BODY) <= max) lines.add(t);
			else for (String part : t.split(" · ")) lines.addAll(wrap(part.trim(), max, Typo.Role.BODY));
			int w = 0;
			for (String l : lines) w = Math.max(w, Typo.width(l, Typo.Role.BODY));
			noticeFor = t;
			noticeMax = max;
			noticeLines = lines;
			noticeW = w + 10;
		}
		int bw = noticeW, bh = 3 + 10 * noticeLines.size();
		float cx = (left + s.x + 8) * k;
		float bx = Math.max(x0, Math.min(cx - bw / 2f, x1 - bw));
		float by = (top + s.y) * k - bh - 3;
		if (avoid != null && avoid.intersects(box(bx, by, bw, bh))) by = (top + s.y + 16) * k + 3;
		if (avoid != null && avoid.intersects(box(bx, by, bw, bh))) by = avoid.y() + avoid.h() + 3;
		float a = Math.min(1, (NOTICE_MILLIS - (now - FusionHelper.noticeAt)) / 400f);
		c.pushAlpha(Math.max(0, a));
		c.round(bx, by, bw, bh, 3, Argb.fade(Palette.window() | 0xFF000000, 0.96f));
		c.outline(bx, by, bw, bh, 3, c.hair(), Palette.Status.WARNING.color());
		for (int i = 0; i < noticeLines.size(); i++)
			c.text(noticeLines.get(i), Math.round(bx + 5), Math.round(by + 3 + 10 * i), Typo.Role.BODY, Palette.text1());
		c.popAlpha();
	}

	private static Rect box(float x, float y, float w, float h) {
		return new Rect(Math.round(x), Math.round(y), Math.round(w), Math.round(h));
	}

	/** Fläche des großen Titels (Panel-Einheiten); der Hinweis weicht ihr aus. */
	private static Rect bigTitleBox(int sw, int sh) {
		String t = FusionHelper.title, sub = FusionHelper.titleSub == null ? "" : FusionHelper.titleSub;
		int bw = Math.max(Typo.width(t, Typo.Role.TITLE), Typo.width(sub, Typo.Role.BODY)) + 28;
		return new Rect((sw - bw) / 2, sh / 3 - 10, bw, 44);
	}

	private static void drawTitle(Canvas c, int sw, int sh, int cx, int topY, long now) {
		long age = now - FusionHelper.titleAt;
		long life = FusionHelper.titleBig ? TITLE_BIG : TITLE_SMALL;
		float a = age < 200 ? age / 200f : age > life - 500 ? Math.max(0, (life - age) / 500f) : 1;
		String t = FusionHelper.title, sub = FusionHelper.titleSub == null ? "" : FusionHelper.titleSub;
		c.pushAlpha(a);
		if (FusionHelper.titleBig) {
			int tw = Typo.width(t, Typo.Role.TITLE), uw = Typo.width(sub, Typo.Role.BODY), y = sh / 3;
			c.round(bigTitleBox(sw, sh), 6, Argb.fade(Palette.window() | 0xFF000000, 0.92f));
			c.text(t, (sw - tw) / 2, y, Typo.Role.TITLE, Palette.Status.SUCCESS.color());
			if (!sub.isEmpty()) c.text(sub, (sw - uw) / 2, y + 20, Typo.Role.BODY, Palette.text1());
		} else {
			String line = t + "  ·  " + sub;
			int tw = Typo.width(line, Typo.Role.BODY) + 14;
			int y = Math.max(2, topY - 18);
			c.round(cx - tw / 2f, y, tw, 14, 4, Argb.fade(Palette.window() | 0xFF000000, 0.94f));
			c.outline(cx - tw / 2f, y, tw, 14, 4, c.hair(), Palette.Status.SUCCESS.color());
			c.text(line, cx - tw / 2 + 7, y + 3, Typo.Role.BODY, Palette.Status.SUCCESS.color());
		}
		c.popAlpha();
	}
}
