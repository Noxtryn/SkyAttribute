package dev.skyattribute.gui;

import com.mojang.blaze3d.platform.cursor.CursorTypes;
import dev.skyattribute.config.Settings;
import dev.skyattribute.input.SkyAttributeKeys;
import dev.skyattribute.ui.Canvas;
import dev.skyattribute.ui.Palette;
import dev.skyattribute.ui.Rect;
import dev.skyattribute.ui.UiScale;
import dev.skyattribute.ui.widget.Ctx;
import dev.skyattribute.ui.widget.Pressable;
import dev.skyattribute.ui.widget.TextField;
import dev.skyattribute.ui.widget.Widget;
import dev.skyattribute.util.Guard;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import com.mojang.blaze3d.platform.InputConstants;

/**
 * Das Dashboard. Zeichnet in eigener Größe ({@link UiScale}): die Pose skaliert Entwurfs-Einheiten auf ganze
 * Bildschirmpixel, Mauskoordinaten werden zurückgerechnet. Layout nur in init() / bei Einstellungsänderung.
 * Ein Fehler beim Zeichnen schließt das Dashboard, schreibt ihn einmal ins Log und schaltet es bis zum Neustart ab.
 */
public final class DashboardScreen extends Screen {
	public static final String GUARD = "dashboard";

	private final Ctx ctx = new Ctx();
	private final DashboardRoot root = new DashboardRoot(ctx);
	private final DashboardPage startPage;
	private final String startArg;
	private UiScale scale;

	/** Für den Selbsttest: Größe und Stufe des Dashboards. */
	UiScale uiScale() {
		return scale;
	}
	private int seenRevision = -1;
	private boolean started;
	private boolean closeRequested;
	private String ask;
	private boolean askFocus;

	/** Frage an den Assistenten nach dem Öffnen ({@code null}: nur Assistent öffnen und Eingabe fokussieren). */
	public void ask(String text) {
		ask = text;
		askFocus = text == null;
	}

	public DashboardScreen(DashboardPage page) {
		this(page, null);
	}

	/** Bildschirm, zu dem "Schließen" zurückführt (Mod Menu: die Mod-Liste); null = zurück ins Spiel. */
	private net.minecraft.client.gui.screens.Screen parent;

	public DashboardScreen parent(net.minecraft.client.gui.screens.Screen p) {
		this.parent = p;
		return this;
	}

	@Override
	public void onClose() {
		minecraft.gui.setScreen(parent);
	}

	/** {@code arg}: z. B. Shard-ID, wenn {@code page} die Shard-Seite ist. */
	public DashboardScreen(DashboardPage page, String arg) {
		super(Component.literal("SkyAttribute"));
		Settings s = Settings.get();
		DashboardPage start = page != null ? page : (s.rememberLastPage ? DashboardPage.byName(s.lastPage) : DashboardPage.HOME);
		if (start == DashboardPage.SHARD && arg == null) start = DashboardPage.SHARDS;
		this.startPage = start;
		this.startArg = arg;
	}

	DashboardRoot root() {
		return root;
	}

	Ctx ctx() {
		return ctx;
	}

	@Override
	protected void init() {
		// Modus "Auto": ist Ollama mit dem Modell bereit? (im Hintergrund, höchstens einmal pro Minute)
		ModelRuntime.checkSoon();
		guarded(this::relayout);
	}

	private void relayout() {
		scale = UiScale.compute(minecraft.getWindow());
		seenRevision = Settings.revision();
		ctx.overlays.bind(ctx);
		root.place(scale.dash());
		ctx.overlays.place(new Rect(0, 0, scale.designW(), scale.designH()), scale.dash());
		if (!started) {
			started = true;
			root.open(startPage, startArg);
			if (ask != null || askFocus) root.ask(ask);
		}
	}

	@Override
	public boolean isPauseScreen() {
		return false; // Das Dashboard pausiert das Spiel nie
	}

	@Override
	public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
		if (minecraft.level == null) {
			super.extractBackground(g, mouseX, mouseY, delta);
			return;
		}
		// Annahme (am Bytecode von Screen.extractBackground geprüft): in der Welt zeichnet Minecraft nur einen Verlauf,
		// Unschärfe kommt nur über extractBlurredBackground (einmal pro Frame erlaubt) und hängt an der Video-Option.
		if (Settings.BACKDROP_BLUR.equals(Settings.get().backdrop)) extractBlurredBackground(g);
		g.fill(0, 0, width, height, Palette.theme().backdrop());
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
		if (scale == null || closeRequested) return;
		dev.skyattribute.ui.SkyGlassLook.poll(); // SkyGlass's look, when it changed (redesign R2)
		if (Guard.disabled(GUARD)) {
			closeRequested = true;
			return;
		}
		if (seenRevision != Settings.revision()) {
			guarded(this::relayout);
		}
		long buildStart = System.nanoTime();
		boolean selfTest = SelfTest.running();
		if (selfTest) { // Selbsttest: keine Maus (kein Hover in den Bildern)
			ctx.mouseX = -10000;
			ctx.mouseY = -10000;
		}
		Canvas c = new Canvas(g, scale.s());
		g.pose().pushMatrix();
		try {
			g.pose().scale(scale.poseScale(), scale.poseScale());
			ctx.c = c;
			ctx.motion.frame();
			// Rückfall, falls kein mouseMoved kam: Frame-Koordinaten (ganze GUI-Pixel) nehmen, wenn sie abweichen
			double fx = dx(mouseX), fy = dx(mouseY), tol = scale.toDesign(1) + 0.5;
			if (!selfTest && (Math.abs(fx - ctx.mouseX) > tol || Math.abs(fy - ctx.mouseY) > tol)) {
				ctx.mouseX = fx;
				ctx.mouseY = fy;
			}
			// Hover einmal pro Frame
			Widget h = ctx.overlays.any() ? ctx.overlays.hit(ctx.mouseX, ctx.mouseY) : null;
			if (h == null && (ctx.overlays.top() == null || !ctx.overlays.top().modal())) h = root.hit(ctx.mouseX, ctx.mouseY);
			ctx.hover = h;
			ctx.tickHover();
			if (h instanceof Pressable && h.enabled) g.requestCursor(CursorTypes.POINTING_HAND);
			else if (h instanceof TextField && h.enabled) g.requestCursor(CursorTypes.IBEAM);

			root.render(ctx);
			c.flush();
			ctx.overlays.render(ctx);
			c.flush();
		} catch (Throwable t) {
			c.unwind();
			fail(t);
		} finally {
			g.pose().popMatrix();
		}
		if (selfTest) {
			SelfTest.frame(System.nanoTime() - buildStart);
			SelfTest.overlay(g);
		}
	}

	private void fail(Throwable t) {
		Guard.fail(GUARD, t);
		if (!closeRequested && minecraft.gui.hud != null) {
			minecraft.gui.hud.getChat().addClientSystemMessage(Component.literal("SkyAttribute: dashboard error, switched off (see log)"));
		}
		// nicht mitten im Zeichnen schließen, sondern im nächsten Tick
		closeRequested = true;
	}

	@Override
	public void tick() {
		if (closeRequested && minecraft.gui.screen() == this) minecraft.gui.setScreen(parent);
	}

	/** Führt Eingabe-Code abgesichert aus. */
	private boolean guarded(java.util.function.BooleanSupplier r) {
		try {
			return r.getAsBoolean();
		} catch (Throwable t) {
			fail(t);
			return true;
		}
	}

	private void guarded(Runnable r) {
		guarded(() -> {
			r.run();
			return true;
		});
	}

	private double dx(double guiX) {
		return scale.toDesign(guiX);
	}

	// ------------------------------------------------------------------ Eingaben

	@Override
	public void mouseMoved(double x, double y) {
		if (scale == null) return;
		ctx.mouseX = dx(x);
		ctx.mouseY = dx(y);
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent e, boolean doubleClick) {
		if (scale == null || SelfTest.running()) return false;
		return guarded(() -> {
			double mx = dx(e.x()), my = dx(e.y());
			ctx.mouseX = mx;
			ctx.mouseY = my;
			ctx.captureDy = 0;
			ctx.pressed = null;
			if (dev.skyattribute.util.Mc.button(e) == 3) { // Maus-Zurück-Taste
				ctx.overlays.closeAll();
				return root.back();
			}
			if (ctx.overlays.mouseDown(ctx, mx, my, dev.skyattribute.util.Mc.button(e))) return true;
			Widget before = ctx.focus;
			boolean used = root.mouseDown(ctx, mx, my, dev.skyattribute.util.Mc.button(e));
			// Klick daneben nimmt den Fokus weg
			if (before != null && ctx.focus == before && ctx.pressed != before) ctx.focus(null);
			return used;
		});
	}

	@Override
	public boolean mouseReleased(MouseButtonEvent e) {
		if (scale == null) return false;
		return guarded(() -> {
			Widget p = ctx.pressed;
			ctx.pressed = null;
			if (p != null) p.mouseUp(ctx, dx(e.x()), dx(e.y()) + ctx.captureDy, dev.skyattribute.util.Mc.button(e));
			return p != null;
		});
	}

	@Override
	public boolean mouseDragged(MouseButtonEvent e, double ddx, double ddy) {
		if (scale == null) return false;
		return guarded(() -> {
			ctx.mouseX = dx(e.x());
			ctx.mouseY = dx(e.y());
			if (ctx.pressed != null) ctx.pressed.mouseDrag(ctx, ctx.mouseX, ctx.mouseY + ctx.captureDy);
			return ctx.pressed != null;
		});
	}

	@Override
	public boolean mouseScrolled(double x, double y, double h, double v) {
		if (scale == null || SelfTest.running()) return false;
		return guarded(() -> {
			double mx = dx(x), my = dx(y);
			if (ctx.overlays.scroll(ctx, mx, my, v)) return true;
			return root.scroll(ctx, mx, my, v);
		});
	}

	@Override
	public boolean keyPressed(KeyEvent e) {
		if (scale == null) return super.keyPressed(e);
		if (SelfTest.running()) { // während des Selbsttests nur Esc (bricht ab)
			if (e.key() == InputConstants.KEY_ESCAPE && !Boolean.getBoolean("skyattribute.autotest")) SelfTest.cancel();
			return true;
		}
		Boolean r = null;
		try {
			if (ctx.overlays.key(ctx, e)) r = true;
			else if (e.key() == InputConstants.KEY_LEFT && e.hasAltDown()) {
				r = root.back();
			} else if (e.key() == InputConstants.KEY_F && e.hasControlDown()) {
				ctx.focus(root.search());
				r = true;
			} else if (ctx.focus != null && ctx.focus.key(ctx, e)) {
				r = true;
			} else if (ctx.focus == null && e.key() != InputConstants.KEY_ESCAPE && SkyAttributeKeys.openKey().matches(e)) {
				onClose(); // dieselbe Taste schließt wieder
				r = true;
			}
		} catch (Throwable t) {
			fail(t);
			return true;
		}
		return r != null ? r : super.keyPressed(e); // Esc schließt (Standard)
	}

	@Override
	public boolean charTyped(CharacterEvent e) {
		if (scale == null || SelfTest.running()) return false;
		return guarded(() -> ctx.focus != null && ctx.focus.chars(ctx, e));
	}

	@Override
	public void removed() {
		ctx.overlays.closeAll();
		super.removed();
	}
}
