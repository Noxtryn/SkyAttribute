package dev.skyattribute.ui;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.util.FormattedCharSequence;
import org.joml.Matrix3x2fStack;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Zeichenfläche des Design-Systems für einen Frame. Sammelt alle Flächen in einen {@link ShapeBatch} (ein GUI-Element)
 * und die Texte dahinter; {@link #flush} reicht beides an Minecraft weiter: erst die Flächen, dann die Texte darüber.
 * Geflusht wird automatisch bei jedem Wechsel von Clip oder Verschiebung, damit Pose und Scissor stimmen.
 *
 * Runde Ecken werden zeilenweise in Bildschirmpixeln gebaut (eine Zeile = 1/s Einheit) und an der Kante weich
 * ausgeblendet; dadurch sind sie bei jeder Stufe glatt und brauchen keine Textur.
 */
public final class Canvas {
	private final GuiGraphicsExtractor g;
	private final int s;
	private final float inv; // 1/s: Höhe einer Bildschirmpixel-Zeile in Einheiten

	private float[] q = new float[4 * 1024];
	private int[] col = new int[1024];
	private int n;

	private final List<TextOp> texts = new ArrayList<>();
	private int textCount;

	private float alpha = 1f;
	private final float[] alphaStack = new float[16];
	private int alphaDepth;

	private final Rect[] clipStack = new Rect[16];
	private int clipDepth;
	private int poseDepth;
	// Summe der Verschiebungen (für Clips in Bildschirm-Einheiten)
	private float tx, ty;
	private final float[] txStack = new float[16], tyStack = new float[16];

	public Canvas(GuiGraphicsExtractor g, int s) {
		this.g = g;
		this.s = Math.max(1, s);
		this.inv = 1f / this.s;
	}

	public GuiGraphicsExtractor graphics() {
		return g;
	}

	/** Bildschirmpixel pro Einheit. */
	public int pixelScale() {
		return s;
	}

	// ------------------------------------------------------------------ Zustand

	public void pushAlpha(float a) {
		if (alphaDepth < alphaStack.length) alphaStack[alphaDepth++] = alpha;
		alpha *= Math.max(0f, Math.min(1f, a));
	}

	public void popAlpha() {
		if (alphaDepth > 0) alpha = alphaStack[--alphaDepth];
	}

	public float alpha() {
		return alpha;
	}

	/** Nur Zeichnen innerhalb von {@code r} (verschachtelt: Schnittmenge). */
	public void pushClip(Rect r) {
		flush();
		// Minecraft verrechnet die Pose selbst und schneidet verschachtelte Scissor (geprüft an 26.2: ScissorStack.push)
		Rect screen = new Rect(Math.round(r.x() + tx), Math.round(r.y() + ty), r.w(), r.h());
		Rect c = clipDepth > 0 ? intersect(clipStack[Math.min(clipDepth, clipStack.length) - 1], screen) : screen;
		if (clipDepth < clipStack.length) clipStack[clipDepth] = c;
		clipDepth++;
		g.enableScissor(r.x(), r.y(), r.right(), r.bottom());
	}

	public void popClip() {
		if (clipDepth <= 0) return;
		flush();
		clipDepth--;
		g.disableScissor();
	}

	/** Aktueller Clip in Bildschirm-Einheiten (null = keiner). */
	public Rect clip() {
		return clipDepth > 0 ? clipStack[Math.min(clipDepth, clipStack.length) - 1] : null;
	}

	/** Verschiebt alles Folgende. {@code dy} wird auf ganze Bildschirmpixel gerundet, damit Text scharf bleibt. */
	public void pushTranslate(float dx, float dy) {
		flush();
		float rx = Math.round(dx * s) * inv, ry = Math.round(dy * s) * inv;
		g.pose().pushMatrix();
		g.pose().translate(rx, ry);
		if (poseDepth < txStack.length) {
			txStack[poseDepth] = tx;
			tyStack[poseDepth] = ty;
		}
		poseDepth++;
		tx += rx;
		ty += ry;
	}

	public void popTranslate() {
		if (poseDepth <= 0) return;
		flush();
		g.pose().popMatrix();
		poseDepth--;
		if (poseDepth < txStack.length) {
			tx = txStack[poseDepth];
			ty = tyStack[poseDepth];
		}
	}

	/** Stand der Stapel merken (vor einem abgesicherten Teil). */
	public int[] save() {
		return new int[] {clipDepth, poseDepth, alphaDepth};
	}

	/** Nach einem Fehler im abgesicherten Teil die Stapel auf den gemerkten Stand zurückbauen. */
	public void restore(int[] m) {
		n = 0;
		textCount = 0;
		while (clipDepth > m[0]) popClip();
		while (poseDepth > m[1]) popTranslate();
		while (alphaDepth > m[2]) popAlpha();
	}

	/** Neue oberste Ebene (Menüs, Tooltips, Dialoge): alles danach liegt sicher über allem davor. */
	public void nextLayer() {
		flush();
		g.nextStratum();
	}

	/** Räumt nach einem Fehler auf, damit Pose- und Scissor-Stapel von Minecraft heil bleiben. */
	public void unwind() {
		n = 0;
		textCount = 0;
		while (clipDepth > 0) {
			clipDepth--;
			g.disableScissor();
		}
		while (poseDepth > 0) {
			poseDepth--;
			g.pose().popMatrix();
		}
		tx = ty = 0;
		alpha = 1f;
		alphaDepth = 0;
	}

	// ------------------------------------------------------------------ Flächen

	/** Rechteck in Einheiten (Gleitkomma erlaubt). */
	public void rect(float x, float y, float w, float h, int argb) {
		if (w <= 0 || h <= 0) return;
		int c = Argb.fade(argb, alpha);
		if (Argb.a(c) == 0) return;
		quad(x, y, x + w, y + h, c);
	}

	public void rect(Rect r, int argb) {
		rect(r.x(), r.y(), r.w(), r.h(), argb);
	}

	/** Waagerechte bzw. senkrechte Haarlinie, genau ein Bildschirmpixel dick. */
	public void hline(float x, float y, float w, int argb) {
		rect(x, y, w, inv, argb);
	}

	public void vline(float x, float y, float h, int argb) {
		rect(x, y, inv, h, argb);
	}

	/** Abgerundetes Rechteck mit weicher Kante. */
	public void round(float x, float y, float w, float h, float r, int argb) {
		if (w <= 0 || h <= 0) return;
		int c = Argb.fade(argb, alpha);
		if (Argb.a(c) == 0) return;
		r = Math.max(0, Math.min(r, Math.min(w, h) / 2f));
		if (r * s < 1f) {
			quad(x, y, x + w, y + h, c);
			return;
		}
		// Eckzone auf ganze Zeilen gerundet; oben und unten dürfen sich nicht überlappen (Pillen ungerader Höhe)
		int rows = Math.min((int) Math.ceil(r * s), (int) Math.floor(h * s / 2f));
		float zone = rows * inv;
		for (int i = 0; i < rows; i++) {
			float y0 = i * inv;
			float yc = y0 + inv / 2f;
			float dy = r - yc;
			float dx = dy <= 0 ? 0 : r - (float) Math.sqrt(Math.max(0, r * r - dy * dy));
			span(x, y + y0, w, dx, c);
			span(x, y + h - y0 - inv, w, dx, c);
		}
		if (h - 2 * zone > 0) quad(x, y + zone, x + w, y + h - zone, c);
	}

	public void round(Rect r, float radius, int argb) {
		round(r.x(), r.y(), r.w(), r.h(), radius, argb);
	}

	/** Eine Bildschirmpixel-Zeile von x+inset bis x+w-inset, Kanten mit Teil-Deckung (weich). */
	private void span(float x, float y, float w, float inset, int c) {
		float l = (x + inset) * s, rr = (x + w - inset) * s;
		if (rr <= l) return;
		float lFull = (float) Math.ceil(l), rFull = (float) Math.floor(rr);
		if (rFull < lFull) { // schmaler als ein Pixel
			quad(l * inv, y, rr * inv, y + inv, Argb.fade(c, rr - l));
			return;
		}
		float covL = lFull - l, covR = rr - rFull;
		if (covL > 0.02f) quad((lFull - 1) * inv, y, lFull * inv, y + inv, Argb.fade(c, covL));
		if (rFull > lFull) quad(lFull * inv, y, rFull * inv, y + inv, c);
		if (covR > 0.02f) quad(rFull * inv, y, (rFull + 1) * inv, y + inv, Argb.fade(c, covR));
	}

	/** Linker Abstand der Rundung in Zeile {@code yc} (Einheiten), -1 = Zeile liegt außerhalb. */
	private static float insetAt(float x, float y, float w, float h, float r, float yc) {
		if (yc < y || yc > y + h) return -1;
		float dy = 0;
		if (yc < y + r) dy = y + r - yc;
		else if (yc > y + h - r) dy = yc - (y + h - r);
		if (dy <= 0) return 0;
		return r - (float) Math.sqrt(Math.max(0, r * r - dy * dy));
	}

	/**
	 * Ring: äußeres minus inneres abgerundetes Rechteck, zeilenweise, gleiche Zeilen werden zu einem Rechteck
	 * zusammengefasst (gerade Strecken kosten nur zwei Quads).
	 */
	private void ring(float ox, float oy, float ow, float oh, float orr, float ix, float iy, float iw, float ih, float ir, int c) {
		int rows = (int) Math.ceil(oh * s);
		float pa0 = 0, pa1 = 0, pb0 = 0, pb1 = 0, start = 0;
		int pk = -1; // Art der offenen Zeile: 0 = voll, 1 = zwei Teile, -1 = nichts
		for (int i = 0; i <= rows; i++) {
			int k = -1;
			float a0 = 0, a1 = 0, b0 = 0, b1 = 0;
			float y0 = oy + i * inv;
			if (i < rows) {
				float yc = y0 + inv / 2f;
				float oi = insetAt(ox, oy, ow, oh, orr, yc);
				if (oi >= 0) {
					a0 = snap(ox + oi);
					b1 = snap(ox + ow - oi);
					float ii = insetAt(ix, iy, iw, ih, ir, yc);
					if (ii < 0) {
						k = 0;
					} else {
						k = 1;
						a1 = snap(ix + ii);
						b0 = snap(ix + iw - ii);
					}
				}
			}
			boolean same = k == pk && a0 == pa0 && a1 == pa1 && b0 == pb0 && b1 == pb1;
			if (!same) {
				if (pk == 0) quad(pa0, start, pb1, y0, c);
				else if (pk == 1) {
					if (pa1 > pa0) quad(pa0, start, pa1, y0, c);
					if (pb1 > pb0) quad(pb0, start, pb1, y0, c);
				}
				pk = k;
				pa0 = a0;
				pa1 = a1;
				pb0 = b0;
				pb1 = b1;
				start = y0;
			}
		}
	}

	private float snap(float v) {
		return Math.round(v * s) * inv;
	}

	/** Umrandung einer abgerundeten Fläche, {@code t} Einheiten dick (Haarlinie: {@link #hair()}). */
	public void outline(float x, float y, float w, float h, float r, float t, int argb) {
		int c = Argb.fade(argb, alpha);
		if (Argb.a(c) == 0 || w <= 0 || h <= 0) return;
		r = Math.max(0, Math.min(r, Math.min(w, h) / 2f));
		ring(x, y, w, h, r, x + t, y + t, w - 2 * t, h - 2 * t, Math.max(0, r - t), c);
	}

	public void outline(Rect b, float r, float t, int argb) {
		outline(b.x(), b.y(), b.w(), b.h(), r, t, argb);
	}

	/** Dicke einer Haarlinie (ein Bildschirmpixel). */
	public float hair() {
		return inv;
	}

	/**
	 * Weicher Schatten um eine Fläche, nur außerhalb davon (halbtransparente Glas-Karten werden nicht dunkler).
	 * {@code argb} aus dem Theme; Alpha 0 = kein Schatten.
	 */
	public void shadow(float x, float y, float w, float h, float r, float spread, float dy, int argb) {
		if (Argb.a(argb) == 0 || w <= 0 || h <= 0) return;
		int layers = 4;
		int base = Argb.fade(argb, alpha / layers * 1.6f);
		r = Math.max(0, Math.min(r, Math.min(w, h) / 2f));
		for (int k = 1; k <= layers; k++) {
			float e = spread * k / layers;
			float off = dy * k / layers;
			ring(x - e, y - e + off, w + 2 * e, h + 2 * e, r + e, x, y, w, h, r, Argb.fade(base, 1f - (k - 1f) / (layers + 1f)));
		}
	}

	/** Karte: Schatten + Fläche + (bei Themes ohne Schatten) Haarlinie. Ein Aufruf, alles im selben Element. */
	public void card(Rect b, int fill) {
		Theme t = Palette.theme();
		shadow(b.x(), b.y(), b.w(), b.h(), Ui.R_CARD, 6, 2, t.shadow());
		round(b, Ui.R_CARD, fill);
		if (Argb.a(t.shadow()) == 0 || !t.dark()) outline(b, Ui.R_CARD, inv, t.line());
	}

	/** Symbol in einer Farbe, {@code scale} Einheiten pro Symbolpixel. */
	public void icon(Icon icon, float x, float y, float scale, int argb) {
		int c = Argb.fade(argb, alpha);
		if (Argb.a(c) == 0) return;
		int[] r = icon.runs;
		for (int i = 0; i < r.length; i += 3) {
			float yy = y + r[i] * scale;
			quad(x + r[i + 1] * scale, yy, x + r[i + 2] * scale, yy + scale, c);
		}
	}

	/** Symbol (9 x 9) mittig in {@code b}. */
	public void icon(Icon icon, Rect b, int argb) {
		icon(icon, b.x() + (b.w() - icon.w) / 2, b.y() + (b.h() - icon.h) / 2, 1, argb);
	}

	/**
	 * Item (z. B. Shard-Kopf) in {@code size} Einheiten Kantenlänge. Gibt vorher die Flächen ab, damit das Item darüber
	 * liegt; Text danach liegt wieder darüber. Am Quelltext geprüft: GuiGraphicsExtractor.item übernimmt die Pose.
	 */
	public void item(net.minecraft.world.item.ItemStack stack, float x, float y, float size) {
		if (stack == null || stack.isEmpty() || alpha < 0.5f) return; // Items können nicht halbtransparent gezeichnet werden
		flush();
		g.pose().pushMatrix();
		g.pose().translate(x, y);
		g.pose().scale(size / 16f, size / 16f);
		g.item(stack, 0, 0);
		g.pose().popMatrix();
	}

	/**
	 * The player's own skin face ({@code size} units, hat layer on it), like SkyGlass's profile circle (redesign R3). False while the
	 * game does not know the skin yet (then the caller draws something else).
	 */
	public boolean face(int x, int y, int size) {
		net.minecraft.client.Minecraft mc = net.minecraft.client.Minecraft.getInstance();
		if (mc.player == null || mc.getConnection() == null || alpha < 0.5f) return false;
		net.minecraft.client.multiplayer.PlayerInfo info = mc.getConnection().getPlayerInfo(mc.player.getUUID());
		if (info == null) return false;
		flush();
		net.minecraft.client.gui.components.PlayerFaceExtractor.extractRenderState(g, info.getSkin().body().texturePath(), x, y, size, true, false,
				0xFFFFFFFF);
		return true;
	}

	/**
	 * One cell of a texture sheet ({@code cell} pixels square at {@code u, v}) drawn {@code size} units big - the app icons (redesign
	 * R5). Like {@link #image}: shapes are given out first, text lies on top afterwards.
	 */
	public void sprite(net.minecraft.resources.Identifier texture, int texW, int texH, int u, int v, int cell, int x, int y, int size) {
		int c = Argb.fade(0xFFFFFFFF, alpha);
		if (Argb.a(c) < 8 || size <= 0) return;
		flush();
		g.blit(net.minecraft.client.renderer.RenderPipelines.GUI_TEXTURED, texture, x, y, u, v, size, size, cell, cell, texW, texH, c);
	}

	/**
	 * Bild (ganze Textur) als ein GUI-Element in {@code size} x {@code size} Einheiten. Minecraft lädt die Textur erst beim
	 * ersten Zeichnen (TextureManager.getTexture, am Quelltext geprüft). Gibt vorher die Flächen ab, Text liegt danach darüber.
	 */
	public void image(net.minecraft.resources.Identifier texture, int texSize, int x, int y, int size) {
		int c = Argb.fade(0xFFFFFFFF, alpha);
		if (Argb.a(c) < 8 || size <= 0) return;
		flush();
		g.blit(net.minecraft.client.renderer.RenderPipelines.GUI_TEXTURED, texture, x, y, 0, 0, size, size, texSize, texSize, texSize, texSize, c);
	}

	// ------------------------------------------------------------------ Text

	/** Text an (x, y) obere linke Ecke. Wird beim nächsten {@link #flush} über den Flächen gezeichnet. */
	public void text(String s, int x, int y, Typo.Role role, int argb) {
		if (s == null || s.isEmpty()) return;
		addText(s, null, x, y, role, argb);
	}

	public void text(FormattedCharSequence seq, int x, int y, Typo.Role role, int argb) {
		addText(null, seq, x, y, role, argb);
	}

	/** Text senkrecht mittig in {@code b}, links mit Abstand {@code padX}. */
	public void textMid(String s, Rect b, int padX, Typo.Role role, int argb) {
		text(s, b.x() + padX, b.y() + (b.h() - Typo.capHeight(role)) / 2, role, argb);
	}

	/** Text waagerecht und senkrecht mittig in {@code b}; {@code w} = vorher gemessene Breite. */
	public void textCenter(String s, int w, Rect b, Typo.Role role, int argb) {
		text(s, b.x() + (b.w() - w) / 2, b.y() + (b.h() - Typo.capHeight(role)) / 2, role, argb);
	}

	private void addText(String s, FormattedCharSequence seq, int x, int y, Typo.Role role, int argb) {
		int c = Argb.fade(argb, alpha);
		if (Argb.a(c) < 8) return;
		TextOp op;
		if (textCount < texts.size()) op = texts.get(textCount);
		else {
			op = new TextOp();
			texts.add(op);
		}
		textCount++;
		op.s = s;
		op.seq = seq;
		op.x = x;
		op.y = y;
		op.role = role;
		op.color = c;
	}

	private static final class TextOp {
		String s;
		FormattedCharSequence seq;
		int x, y, color;
		Typo.Role role;
	}

	// ------------------------------------------------------------------ Ausgabe

	private void quad(float x0, float y0, float x1, float y1, int c) {
		if (n == col.length) {
			col = Arrays.copyOf(col, n * 2);
			q = Arrays.copyOf(q, n * 8);
		}
		int o = n * 4;
		q[o] = x0;
		q[o + 1] = y0;
		q[o + 2] = x1;
		q[o + 3] = y1;
		col[n++] = c;
	}

	/** Gesammelte Flächen als ein Element, dann die Texte. */
	public void flush() {
		if (n > 0) {
			Matrix3x2fStack p = g.pose();
			float sx = p.m00(), sy = p.m11(), tx = p.m20(), ty = p.m21(); // nur Skalierung + Verschiebung
			float[] out = new float[n * 4];
			float minX = Float.MAX_VALUE, minY = Float.MAX_VALUE, maxX = -Float.MAX_VALUE, maxY = -Float.MAX_VALUE;
			for (int i = 0; i < n * 4; i += 4) {
				float x0 = q[i] * sx + tx, y0 = q[i + 1] * sy + ty, x1 = q[i + 2] * sx + tx, y1 = q[i + 3] * sy + ty;
				out[i] = x0;
				out[i + 1] = y0;
				out[i + 2] = x1;
				out[i + 3] = y1;
				minX = Math.min(minX, x0);
				minY = Math.min(minY, y0);
				maxX = Math.max(maxX, x1);
				maxY = Math.max(maxY, y1);
			}
			ScreenRectangle scissor = g.scissorStack.peek();
			int bx = (int) Math.floor(minX), by = (int) Math.floor(minY);
			ScreenRectangle bounds = new ScreenRectangle(bx, by, (int) Math.ceil(maxX) - bx, (int) Math.ceil(maxY) - by);
			if (scissor != null) bounds = bounds.intersection(scissor);
			if (bounds != null && bounds.width() > 0 && bounds.height() > 0) {
				g.guiRenderState.addGuiElement(new ShapeBatch(out, Arrays.copyOf(col, n), n, scissor, bounds));
			}
			n = 0;
		}
		for (int i = 0; i < textCount; i++) {
			TextOp t = texts.get(i);
			Typo.draw(g, t.s, t.seq, t.x, t.y, t.role, t.color);
			t.s = null;
			t.seq = null;
		}
		textCount = 0;
	}

	private static Rect intersect(Rect a, Rect b) {
		int x0 = Math.max(a.x(), b.x()), y0 = Math.max(a.y(), b.y());
		int x1 = Math.min(a.right(), b.right()), y1 = Math.min(a.bottom(), b.bottom());
		return new Rect(x0, y0, Math.max(0, x1 - x0), Math.max(0, y1 - y0));
	}
}
