package dev.skyattribute.gui.fusion;

import dev.skyattribute.config.FusionStore;
import dev.skyattribute.config.GameStore;
import dev.skyattribute.config.PlanStore;
import dev.skyattribute.config.Settings;
import dev.skyattribute.config.StockStore;
import dev.skyattribute.data.Shard;
import dev.skyattribute.data.ShardData;
import dev.skyattribute.data.ShardDb;
import dev.skyattribute.fusion.FusionCalculator;
import dev.skyattribute.fusionhelp.ClickGate;
import dev.skyattribute.fusionhelp.FuseQueue;
import dev.skyattribute.fusionhelp.FuseStep;
import dev.skyattribute.fusionhelp.FuseTracker;
import dev.skyattribute.fusionhelp.FusionCheck;
import dev.skyattribute.fusionhelp.FusionMenu;
import dev.skyattribute.gui.PlanCache;
import dev.skyattribute.input.SkyAttributeKeys;
import dev.skyattribute.mixin.ContainerScreenAccessor;
import dev.skyattribute.planner.PlanResult;
import dev.skyattribute.read.GameReader;
import dev.skyattribute.read.ItemView;
import dev.skyattribute.read.ReadApplier;
import dev.skyattribute.read.ReadToast;
import dev.skyattribute.util.Guard;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenKeyboardEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.BooleanSupplier;

/**
 * Fusion-Helfer an der Fusion Machine: liest das Menü (nur bei Änderung), hält die Warteschlange des Plans aktuell, zählt
 * Fusionen mit, hält falsche Klicks auf und klickt auf Tastendruck genau einmal den markierten Slot. Klickt nie von selbst,
 * wiederholt keinen Klick. Markierung, Schutz und Taste nur, wenn das Menü sicher erkannt ist (bisher nur der Nachbau); sonst
 * zeigt das Panel den nächsten Schritt nur als Text. Fehler schalten über Guard nur den Helfer ab.
 */
public final class FusionHelper {
	public static final String GUARD = "fusion";
	static final String SOURCE = "Fusion";

	static AbstractContainerScreen<?> screen;
	static FusionMenu.View view = FusionMenu.View.NONE;
	static FuseQueue queue = FuseQueue.EMPTY;
	static List<FuseStep> steps = List.of();
	/** Zählt jede Änderung der Anzeige (Panel neu anordnen). */
	static int revision;
	private static FuseTracker tracker;
	private static String trackerFor = "\u0000";
	private static Object planSeen;
	private static long stockSeen = Long.MIN_VALUE, planRevSeen = Long.MIN_VALUE;
	private static long menuSig = Long.MIN_VALUE;
	private static boolean dirty = true;
	private static int ticks;
	private static final Set<String> LEARNED = new HashSet<>(), CHECKED = new HashSet<>(), MISMATCH = new HashSet<>();
	// Hilfstaste: gedrückt halten löst nichts weiter aus
	private static boolean keyDown;
	private static long keyAt;
	// zuletzt gewähltes Paar (für Chat-Zeilen nach dem Bestätigen)
	private static Shard lastA, lastB;
	private static long lastSelAt;
	// Hinweis am Slot nach einem aufgehaltenen Klick
	static int noticeSlot = -1;
	static String noticeText = "";
	static long noticeAt;
	// Titel ("STEP DONE" klein, "PLAN FUSED" groß)
	static String title, titleSub;
	static boolean titleBig;
	static long titleAt;
	/** Für den Selbsttest: Zahl der Klicks der Hilfstaste. */
	static int keyClicks;

	private FusionHelper() {}

	public static void register() {
		ScreenEvents.AFTER_INIT.register((mc, s, w, h) -> {
			if (s instanceof AbstractContainerScreen<?> cs && FusionMenu.isFusionTitle(cs.getTitle().getString())) attach(cs);
		});
		ReadApplier.onFused = (result, amount) -> {
			boolean[] out = {false};
			Guard.run(GUARD, () -> out[0] = chatFused(result, amount));
			return out[0];
		};
	}

	private static void attach(AbstractContainerScreen<?> cs) {
		screen = cs;
		menuSig = Long.MIN_VALUE;
		keyDown = false;
		dirty = true;
		ScreenEvents.afterExtract(cs).register((s, g, mx, my, delta) -> Guard.run(GUARD, () -> FusionOverlay.render(cs, g, mx, my))); // #mc<26.4
		//#mc26.4 ScreenEvents.afterExtract(cs).register((s, g) -> Guard.run(GUARD, () -> FusionOverlay.render(cs, g, g.mouseX(), g.mouseY())));
		ScreenMouseEvents.allowMouseClick(cs).register((s, e) -> allow(() -> click(cs, e)));
		ScreenKeyboardEvents.allowKeyPress(cs).register((s, e) -> allow(() -> keyPress(cs, e)));
		ScreenKeyboardEvents.allowKeyRelease(cs).register((s, e) -> {
			KeyMapping km = SkyAttributeKeys.fusionKey();
			if (km != null && km.matches(e)) keyDown = false;
			return true;
		});
		ScreenEvents.remove(cs).register(s -> {
			if (screen == s) {
				screen = null;
				view = FusionMenu.View.NONE;
			}
			keyDown = false;
			dirty = true;
		});
	}

	/** Bei einem Fehler im Helfer: Spiel verhält sich wie ohne Mod (Klick/Taste geht durch). */
	private static boolean allow(BooleanSupplier f) {
		boolean[] o = {true};
		Guard.run(GUARD, () -> o[0] = f.getAsBoolean());
		return o[0];
	}

	// ------------------------------------------------------------------ Tick

	public static void tick(Minecraft mc) {
		Guard.run(GUARD, () -> update(mc));
	}

	private static void update(Minecraft mc) {
		ShardData d = ShardDb.get();
		if (d == null || mc.player == null) return;
		long now = System.currentTimeMillis();
		ticks++;
		String tk = GameStore.profile() + "|" + PlanStore.active().name;
		if (!tk.equals(trackerFor)) {
			trackerFor = tk;
			tracker = new FuseTracker(FusionStore.get(PlanStore.active().name));
			dirty = true;
		}
		PlanResult r = PlanCache.result();
		if (r != planSeen) {
			planSeen = r;
			steps = r == null ? List.of() : FuseStep.fromPlan(r.plan);
			dirty = true;
		}
		long sr = PlanCache.stockRevision();
		if (sr != stockSeen) {
			stockSeen = sr;
			dirty = true;
		}
		if (PlanCache.resultRevision() != planRevSeen) {
			planRevSeen = PlanCache.resultRevision();
			dirty = true;
		}
		if (screen != null && mc.gui.screen() == screen) readMenu(d, screen, now);
		else if (view != FusionMenu.View.NONE) {
			view = FusionMenu.View.NONE;
			dirty = true;
		}
		if (dirty) {
			dirty = false;
			Shard sa = view.first() == null ? null : view.first().shard(), sb = view.second() == null ? null : view.second().shard();
			queue = tracker.queue(steps, PlanCache.resultRevision(), StockStore.get()::count, d::byId, sa, sb, now);
			revision++;
			// Nachbau: Wahl-Liste folgt dem Plan (nur wenn sie sich ändert)
			if (screen instanceof FusionDemo.Screen && mc.gui.screen() == screen) FusionDemo.sync();
			if (Settings.get().fusionHint && r != null && !PlanCache.calculating()) {
				List<String> hints = tracker.readyHints(queue, now);
				if (!hints.isEmpty()) ReadToast.hint(hints.get(0) + (hints.size() > 1 ? " (+" + (hints.size() - 1) + " more)" : ""));
			}
		}
		if (ticks % 40 == 0) FusionStore.saveIfChanged();
	}

	private static void readMenu(ShardData d, AbstractContainerScreen<?> cs, long now) {
		long sig = cs.getTitle().getString().hashCode();
		for (Slot s : cs.getMenu().slots) {
			if (s.container instanceof Inventory) continue;
			ItemStack st = s.getItem();
			sig = sig * 31 + System.identityHashCode(st) * 7L + st.getCount();
		}
		if (sig == menuSig) return;
		menuSig = sig;
		List<ItemView> vs = new ArrayList<>();
		for (Slot s : cs.getMenu().slots) {
			if (s.container instanceof Inventory) continue;
			while (vs.size() < s.index) vs.add(null);
			vs.add(GameReader.view(s.getItem()));
		}
		String t = cs.getTitle().getString();
		FusionMenu.View v = FusionMenu.read(d, t, vs);
		view = v;
		dirty = true;
		if (v.first() != null && v.second() != null) {
			lastA = v.first().shard();
			lastB = v.second().shard();
			lastSelAt = now;
		}
		// echtes Menü: jede Form einmal mit allen Slots in den learn-Ordner
		if (!v.secure() && !v.learnKey().isEmpty() && LEARNED.add(v.learnKey())) {
			GameReader.learnAll("fusion", v.learnKey(), t, "state=" + v.state() + " notes=" + v.notes(), vs);
		}
		check(d, v);
	}

	/** Abgleich: zeigt die Maschine für dieses Paar etwas anderes als unsere Daten? Einmal je Paar notieren, "?" im Panel. */
	private static void check(ShardData d, FusionMenu.View v) {
		if (!v.secure() || v.first() == null || v.second() == null || v.results().isEmpty()) return;
		Shard a = v.first().shard(), b = v.second().shard();
		String pk = pairKey(a, b);
		List<FusionCheck.Out> shown = new ArrayList<>();
		StringBuilder sig = new StringBuilder(pk).append('|').append(v.first().count()).append('|').append(v.second().count());
		for (FusionMenu.Result r : v.results()) {
			shown.add(new FusionCheck.Out(r.shard(), r.amount()));
			sig.append('|').append(r.shard().id()).append('x').append(r.amount());
		}
		// je Anblick einmal prüfen (zeigt die Maschine später etwas anderes, wird neu verglichen)
		if (!CHECKED.add(sig.toString())) return;
		List<FusionCheck.Out> data = new ArrayList<>();
		for (FusionCalculator.Outcome o : FusionCalculator.combine(d, a, b)) data.add(new FusionCheck.Out(o.result(), o.amount()));
		List<String> diff = FusionCheck.compare(a, b, v.first().count(), v.second().count(), shown, data);
		if (diff.isEmpty()) return;
		MISMATCH.add(pk);
		GameReader.learnNote("fusiondata", "DATA|" + pk, "pair: " + a.name() + " (" + a.id() + ") + " + b.name() + " (" + b.id() + ")\nlayout: "
				+ v.layout() + "\n" + String.join("\n", diff) + "\n");
	}

	static String pairKey(Shard a, Shard b) {
		return a.id().compareTo(b.id()) <= 0 ? a.id() + "+" + b.id() : b.id() + "+" + a.id();
	}

	/** Zeigt die Maschine für das gewählte Paar etwas anderes als die Daten? */
	static boolean mismatch() {
		return view.first() != null && view.second() != null && MISMATCH.contains(pairKey(view.first().shard(), view.second().shard()));
	}

	// ------------------------------------------------------------------ Markierung

	/** Der Slot, den der Spieler als Nächstes klicken soll (nur bei sicher erkanntem Menü), sonst -1. */
	static int markSlot() {
		FusionMenu.View v = view;
		FuseQueue.Entry e = queue.current();
		if (!v.secure() || e == null) return -1;
		FuseStep st = e.step();
		switch (v.state()) {
			case EMPTY -> {
				if (e.state() != FuseQueue.State.READY) return -1;
				FusionMenu.SlotShard c = v.choiceOf(st.a());
				return c == null ? -1 : c.slot();
			}
			case FIRST -> {
				Shard f = v.first().shard();
				Shard other = f.equals(st.a()) ? st.b() : f.equals(st.b()) ? st.a() : null;
				if (other == null || e.state() != FuseQueue.State.READY) return v.first().slot(); // falsche erste Zutat: zurücknehmen
				FusionMenu.SlotShard c = v.choiceOf(other);
				return c == null ? -1 : c.slot();
			}
			case BOTH -> {
				if (!e.selected()) return v.first().slot();
				if (queue.locked()) return v.first().slot();
				return v.showSlot();
			}
			case RESULTS, CONFIRM -> {
				if (!e.selected()) return v.first() == null ? -1 : v.first().slot();
				if (queue.locked()) return v.first().slot(); // Ziel erreicht: Auswahl zurücknehmen, weiter zum nächsten Schritt
				FusionMenu.Result chosen = v.chosenResult();
				if (chosen != null && chosen.shard().equals(st.result())) return v.confirmSlot();
				for (FusionMenu.Result r : v.results()) if (r.shard().equals(st.result())) return r.slot();
				return -1;
			}
			default -> {
				return -1;
			}
		}
	}

	/** Slot unter der Maus (gleiche Fläche wie im Spiel: 16×16 an slot.x/slot.y). */
	static Slot slotAt(AbstractContainerScreen<?> cs, double x, double y) {
		ContainerScreenAccessor a = (ContainerScreenAccessor) cs;
		double lx = x - a.skyattribute$leftPos(), ly = y - a.skyattribute$topPos();
		for (Slot s : cs.getMenu().slots) {
			if (!s.isActive()) continue;
			if (lx >= s.x - 1 && lx < s.x + 17 && ly >= s.y - 1 && ly < s.y + 17) return s;
		}
		return null;
	}

	static Slot slotByIndex(AbstractContainerScreen<?> cs, int index) {
		for (Slot s : cs.getMenu().slots) if (s.index == index && !(s.container instanceof Inventory)) return s;
		return null;
	}

	// ------------------------------------------------------------------ Klicks und Taste

	/** Schutz: falsches Ergebnis und gesperrtes Ziel aufhalten (Shift lässt durch). Nur bei sicher erkanntem Menü. */
	private static boolean click(AbstractContainerScreen<?> cs, MouseButtonEvent e) {
		if (!view.secure()) return true;
		Slot slot = slotAt(cs, e.x(), e.y());
		if (slot == null || slot.container instanceof Inventory) return true;
		Settings s = Settings.get();
		boolean shift = e.hasShiftDown();
		FusionMenu.Result res = view.resultAt(slot.index);
		if (res != null && ClickGate.result(queue, res.shard(), shift, s.fusionGuardResult) != ClickGate.Verdict.ALLOW) {
			notice(slot.index, "Not your step · Shift-click to pick it");
			return false;
		}
		if (slot.index == view.confirmSlot() && ClickGate.confirm(queue, shift, s.fusionLockTarget) != ClickGate.Verdict.ALLOW) {
			notice(slot.index, "Target reached · Shift-click to fuse anyway");
			return false;
		}
		return true;
	}

	/** Hilfstaste: genau ein Klick auf den markierten Slot je Tastendruck; Halten (Wiederholung) löst nichts aus. */
	private static boolean keyPress(AbstractContainerScreen<?> cs, KeyEvent e) {
		KeyMapping km = SkyAttributeKeys.fusionKey();
		if (km == null || km.isUnbound() || !km.matches(e) || !Settings.get().fusionKey || !view.secure()) return true;
		long now = System.currentTimeMillis();
		boolean repeat = keyDown && now - keyAt < 1500;
		keyDown = true;
		keyAt = now;
		if (repeat) return false;
		int target = markSlot();
		Slot slot = target < 0 ? null : slotByIndex(cs, target);
		if (slot == null) return false;
		if (!ClickGate.key(queue, target == view.confirmSlot())) return false;
		((ContainerScreenAccessor) cs).skyattribute$slotClicked(slot, slot.index, 0, ContainerInput.PICKUP); // #mc<26.4
		//#mc26.4 ((ContainerScreenAccessor) cs).skyattribute$slotClicked(widget(cs, slot), slot.index, 0, ContainerInput.PICKUP);
		keyClicks++;
		return false;
	}

	/* #mc26.4
	// Ab 26.4 ist jeder Slot ein eigenes Bedienelement des Menüs; der Klick geht an dieses.
	private static net.minecraft.client.gui.components.inventory.SlotWidget widget(AbstractContainerScreen<?> cs, Slot slot) {
		for (var group : ((ContainerScreenAccessor) cs).skyattribute$slotGroups()) {
			for (var w : group.children()) if (w.slot() == slot) return w;
		}
		return null; // dann zählt die Nummer
	}
	#end */

	static void notice(int slot, String text) {
		noticeSlot = slot;
		noticeText = text;
		noticeAt = System.currentTimeMillis();
	}

	// ------------------------------------------------------------------ Mitzählen

	/** Schritt zu einer Fusion: gleiches Paar und Ergebnis; ohne Paar der einzige Schritt mit diesem Ergebnis. */
	private static FuseStep stepFor(Shard a, Shard b, Shard result) {
		List<FuseQueue.Entry> all = new ArrayList<>(queue.plan());
		all.addAll(queue.finished());
		FuseStep only = null;
		int n = 0;
		for (FuseQueue.Entry e : all) {
			if (!e.step().result().equals(result)) continue;
			if (a != null && b != null && e.step().pair(a, b)) return e.step();
			only = e.step();
			n++;
		}
		return a == null && n == 1 ? only : null;
	}

	/**
	 * Eine Fusion ist passiert (Nachbau: beim Bestätigen; echtes Spiel: aus dem Chat). Bestand anpassen (Verbrauch, Ergebnis,
	 * auch doppelt), Schritt weiterzählen, Titel. Die Hunting Box korrigiert beim nächsten Öffnen.
	 */
	public static void fused(Shard a, Shard b, Shard result, int outputs) {
		ShardData d = ShardDb.get();
		if (d == null || result == null) return;
		if (tracker == null) update(Minecraft.getInstance());
		FuseStep step = stepFor(a, b, result);
		StockStore st = StockStore.get();
		if (a != null && b != null) {
			int aPer = step != null ? step.aPer() : a.fuseAmount(), bPer = step != null ? step.bPer() : b.fuseAmount();
			st.addRead(a.id(), -aPer, SOURCE);
			st.addRead(b.id(), -bPer, SOURCE);
		}
		st.addRead(result.id(), Math.max(1, outputs), SOURCE);
		if (step != null && tracker != null) {
			long now = System.currentTimeMillis();
			for (FuseTracker.Event ev : tracker.fused(step, Math.max(1, outputs), PlanCache.stockRevision(), steps, st::count, d::byId, now)) {
				FuseQueue.Entry e = queue.find(step.key());
				int total = e == null ? tracker.progress().done(step.key()) : Math.max(e.total(), tracker.progress().done(step.key()));
				if (ev.kind() == FuseTracker.Kind.STEP_DONE) title("STEP DONE", step.result().name() + " · " + tracker.progress().done(step.key())
						+ " of " + total, false);
				else title("PLAN FUSED", "All fusions for " + PlanStore.active().name, true);
			}
			FusionStore.saveIfChanged();
		}
		dirty = true;
	}

	/** Fusion laut Chat: Paar aus dem Menü (wenn kurz vorher gewählt und passend), sonst aus dem Plan. */
	static boolean chatFused(Shard result, int amount) {
		ShardData d = ShardDb.get();
		if (d == null) return false;
		Shard a = null, b = null;
		if (System.currentTimeMillis() - lastSelAt < 15_000 && lastA != null && lastB != null) {
			Shard la = lastA, lb = lastB;
			boolean makes = FusionCalculator.combine(d, la, lb).stream().anyMatch(o -> o.result().equals(result));
			if (makes) {
				a = la;
				b = lb;
			}
		}
		if (a == null) {
			FuseStep s = stepFor(null, null, result);
			if (s == null) return false;
			a = s.a();
			b = s.b();
		}
		fused(a, b, result, amount);
		return true;
	}

	private static void title(String t, String sub, boolean big) {
		if (!Settings.get().fusionTitles) return;
		if (screen == null) {
			dev.skyattribute.gui.hud.HudState.showTitle(t, sub);
			return;
		}
		title = t;
		titleSub = sub;
		titleBig = big;
		titleAt = System.currentTimeMillis();
	}

	// ------------------------------------------------------------------ für Selbsttest und Seiten

	public static FuseQueue queue() {
		return queue;
	}

	public static FusionMenu.View view() {
		return view;
	}

	public static int keyClicks() {
		return keyClicks;
	}

	/** Markierter Slot (Selbsttest). */
	public static int marked() {
		return markSlot();
	}

	/** Zeichenzeit des Helfers im letzten Frame (Selbsttest, Seite). */
	public static long drawNanos() {
		return FusionOverlay.lastNanos();
	}

	public static boolean mismatchShown() {
		return mismatch();
	}

	/** Mitte eines Kasten-Slots in GUI-Koordinaten (Selbsttest: Klick prüfen), null = kein Menü/Slot. */
	public static double[] slotCenter(int index) {
		if (screen == null) return null;
		Slot s = slotByIndex(screen, index);
		if (s == null) return null;
		ContainerScreenAccessor a = (ContainerScreenAccessor) screen;
		return new double[] {a.skyattribute$leftPos() + s.x + 8, a.skyattribute$topPos() + s.y + 8};
	}

	/** Selbsttest: Taste so behandeln, als käme sie vom Spiel (Druck oder Wiederholung beim Halten). */
	public static boolean testKey(KeyEvent e) {
		return screen == null || allow(() -> keyPress(screen, e));
	}

	public static void testKeyRelease() {
		keyDown = false;
	}

	/** Selbsttest: Klick prüfen wie das Spiel (true = geht durch). */
	public static boolean testClick(double x, double y, boolean shift) {
		if (screen == null) return true;
		return allow(() -> click(screen, new MouseButtonEvent(x, y, new net.minecraft.client.input.MouseButtonInfo(0, shift ? 1 : 0))));
	}

	public static String titleText() {
		return title;
	}

	public static void reset() {
		FusionStore.reset();
		trackerFor = "\u0000";
		tracker = null;
		planSeen = null;
		queue = FuseQueue.EMPTY;
		view = FusionMenu.View.NONE;
		LEARNED.clear();
		CHECKED.clear();
		MISMATCH.clear();
		title = null;
		keyClicks = 0;
		lastA = lastB = null;
		dirty = true;
	}

	static void markDirty() {
		dirty = true;
	}
}
