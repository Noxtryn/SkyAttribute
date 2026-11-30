package dev.skyattribute.gui;

import dev.skyattribute.SkyAttribute;
import dev.skyattribute.assistant.Assistant;
import dev.skyattribute.assistant.Confirm;
import dev.skyattribute.assistant.Hints;
import dev.skyattribute.assistant.Lang;
import dev.skyattribute.assistant.LocalAssistant;
import dev.skyattribute.assistant.ModelAssistant;
import dev.skyattribute.assistant.ModelNames;
import dev.skyattribute.assistant.Reply;
import dev.skyattribute.assistant.Texts;
import dev.skyattribute.assistant.Tools;
import dev.skyattribute.assistant.llm.LlmClient;
import dev.skyattribute.config.Settings;
import dev.skyattribute.data.Shard;
import dev.skyattribute.data.ShardData;
import dev.skyattribute.data.ShardDb;
import dev.skyattribute.planner.Templates;
import dev.skyattribute.ui.Argb;
import dev.skyattribute.ui.Icon;
import dev.skyattribute.ui.Logo;
import dev.skyattribute.ui.Motion;
import dev.skyattribute.ui.Palette;
import dev.skyattribute.ui.Rect;
import dev.skyattribute.ui.Typo;
import dev.skyattribute.ui.Ui;
import dev.skyattribute.ui.widget.Button;
import dev.skyattribute.ui.widget.Chip;
import dev.skyattribute.ui.widget.Ctx;
import dev.skyattribute.ui.widget.IconButton;
import dev.skyattribute.ui.widget.Link;
import dev.skyattribute.ui.widget.Panel;
import dev.skyattribute.ui.widget.Pressable;
import dev.skyattribute.ui.widget.ProgressBar;
import dev.skyattribute.ui.widget.ScrollArea;
import dev.skyattribute.ui.widget.ShardIcon;
import dev.skyattribute.ui.widget.TableCard;
import dev.skyattribute.ui.widget.TextField;
import dev.skyattribute.ui.widget.Widget;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Supplier;

/**
 * Assistent-Spalte als Chat, "SkyAttribute AI" (Phase 16). Oben der Kopf: Symbol der Mod, Name, darunter die Statuszeile mit Punkt
 * (grün "Online · GPT-OSS 20B", blau "Lokal · Qwen 3.5 4B", grau "Offline · einfache Antworten") und rechts klein, was die Cloud für
 * heute noch frei meldet. Darunter eine Zeile "3 Tipps" zum Aufklappen (die Hinweise von sich aus), dann der Verlauf als Blasen:
 * Frage rechts im Akzent-Ton, Antwort links mit kleinem KI-Symbol; Tabellen als ruhige Karte mit umbrechenden Zeilen, Shard-Chips
 * und Knöpfe als Pillen. Während der Rechnung drei pulsierende Punkte (Senden wird Stopp), danach läuft die Antwort Wort für Wort
 * ein (Klick oder Enter zeigt alles; Effects Off sofort, Minimal kurz, Full mit weichem Einblenden). Leer: Begrüßung und drei
 * Vorschläge. Die Einwilligung für die Cloud ist die erste Nachricht der KI. Unten ein rundes Eingabefeld in der Sprache des
 * Gesprächs (Enter sendet, Pfeil hoch holt die letzte Frage). Antworttexte kommen von der Mod (abwechslungsreich, {@link Texts});
 * Änderungen erst nach "Apply", die letzte lässt sich mit "Undo" zurücknehmen.
 *
 * Leistung: Aufbau und Umbruch nur bei Änderungen (Verlauf, Sprache, Größe); die Bausteine einer Nachricht bleiben je Eintrag
 * erhalten. Pro Frame nur Zeichnen, Federn, die Punkte und der Stand des Einlaufens (eine Teilzeile, nur wenn sich die Wortzahl
 * ändert).
 */
final class AssistantPanel extends Panel {
	static {
		// Die Sätze der Mod wechseln in der Oberfläche ab (Tests und Benches sehen immer die erste Formulierung)
		Texts.vary(true);
	}

	private static final ExecutorService EXEC = Executors.newSingleThreadExecutor(r -> {
		Thread t = new Thread(r, "SkyAttribute assistant");
		t.setDaemon(true);
		return t;
	});
	private static final String NAME = "SkyAttribute AI";
	private static final int LOGO = 14;
	/** Zeilenhöhe im Verlauf (Schrift plus Abstand). */
	private static final int LINE = 11;
	/** Abstand zwischen Teilen in einer Blase und zwischen Frage und Antwort. */
	private static final int PART_GAP = 5, ROW_GAP = 6;

	/** Ein Eintrag im Verlauf. */
	private static final class Entry {
		final String user;
		Reply reply;
		boolean applied, undone;
		/** The change was turned down by a typed "no" (rc.6): no Apply button any more. */
		boolean dropped;
		/** Antwortet das Modell? Live-Zustand während des Rechnens (aus dem Arbeits-Thread geschrieben). */
		boolean model;
		volatile String status = "";
		volatile String stream = "";
		LlmClient.Cancel cancel;
		/** Hinweis des Assistenten ohne Frage (Cloud: Mod zu alt, Mitteilung); dann ist {@code user} null. */
		String note;
		/** Vor dieser Frage einmal um Erlaubnis für das Online-Modell gefragt; 0 = offen, 1 = erlaubt, 2 = lokal. */
		boolean consent;
		int consentDecided;
		Lang consentLang = Lang.DE;
		/** Einlaufen: Beginn (nanoTime; 0 = beim ersten Zeichnen), fertig = alles sichtbar; Stand für den Selbsttest. */
		long revealStart;
		boolean revealDone = true;
		volatile float revealShown, revealTotal;
		/** Zählt Änderungen; die Anzeige des Eintrags wird dann neu gebaut. */
		int version;

		/** When the question was asked and when the answer came (ms; redesign R4: the time under the answer). */
		long at = System.currentTimeMillis(), answeredAt;

		Entry(String user) {
			this.user = user;
		}

		/** Die Antwort (oder Nachricht) soll jetzt Wort für Wort einlaufen. */
		void startReveal() {
			revealStart = 0;
			revealDone = Motion.off();
			version++;
		}
	}

	/** Frage, die auf die Wahl in der Einwilligung wartet (sonst null). */
	private static Entry held;
	private static boolean heldKeep;
	// Verlauf der Sitzung: bleibt erhalten, wenn das Dashboard zu- und wieder aufgeht (bis zum Neustart)
	private static final List<Entry> history = new ArrayList<>();
	private static final List<String> inputs = new ArrayList<>();
	/** The last saved chat was put back once after the start ({@link ChatHistory}). */
	private static boolean restored;
	private static CompletableFuture<Reply> pending;
	private static Entry pendingEntry;
	private static long pendingSince;
	private static volatile String lastAnswer = "";
	private static Object undoSnapshot;
	private static Entry undoEntry;
	private static final Set<String> dismissed = new HashSet<>();
	/** "3 Tipps" aufgeklappt? (für die Sitzung) */
	private static boolean tipsOpen;
	/** Selbsttest: Einlaufen bei diesem Anteil anhalten (-1 = nicht). */
	private static volatile float hold = -1f;
	private static AssistantPanel instance;

	private final Ctx ctx;
	private final Nav nav;
	private final Supplier<Assistant.PageContext> page;
	private final LiveWorld world = new LiveWorld();
	private final LocalAssistant assistant = new LocalAssistant();
	private String queued;

	private final IconButton newChat = new IconButton(Icon.NEW_CHAT, "New chat");
	private final IconButton chats = new IconButton(Icon.CLOCK, "Your chats");
	private final IconButton wide = new IconButton(Icon.EXPAND, "Wide chat");
	private static final java.time.format.DateTimeFormatter TIME = java.time.format.DateTimeFormatter.ofPattern("HH:mm");
	private final TipLabel status = new TipLabel(Typo.Role.MUTED, true);
	private final TipLabel counter = new TipLabel(Typo.Role.MUTED, false);
	private final Tips tips = new Tips();
	private final TextField input = new TextField("…").pill().insetRight(Ui.CHAT_INPUT_H).maxLength(200);
	private final SendButton send = new SendButton();
	private final Panel messages = new Panel();
	private final ScrollArea scroll = new ScrollArea(messages);
	private final List<Chip> suggestions = new ArrayList<>();
	private final Map<Entry, EntryView> views = new IdentityHashMap<>();
	private EmptyView empty;
	private Lang curLang = Lang.DE;
	private String counterFull = "", counterShort = "";
	private String nameShown = NAME;
	private int nameX;
	private int seenSettings = -1, seenModelRev = -1, seenCloudRev = -1, seenPlan = -1;
	/** Zuletzt gesehene Seite, Shard und ob die Daten da sind (Vorschläge und Begrüßung neu, wenn sich etwas ändert). */
	private String lastPage, lastShard;
	private boolean lastData;
	private boolean scrollToLatest;
	private String shownStream = "";
	private long lastLive;

	AssistantPanel(Ctx ctx, Nav nav, Supplier<Assistant.PageContext> page) {
		this.ctx = ctx;
		this.nav = nav;
		this.page = page;
		instance = this;
		if (!restored) {
			restored = true;
			restore();
		}
		newChat.onClick(this::newChat);
		chats.onClick(this::openChatList);
		wide.onClick(() -> {
			Settings.get().assistantWide = !Settings.get().assistantWide;
			Settings.changed();
		});
		input.onSubmit(this::submit);
		input.onUp(() -> {
			if (!inputs.isEmpty()) input.value(inputs.get(inputs.size() - 1));
		});
		send.onClick(() -> {
			Entry pe = pendingEntry;
			if (pe != null && pe.model && pe.cancel != null) pe.cancel.cancel();
			else submit(input.value());
		});
		add(newChat);
		add(chats);
		add(wide);
		add(status);
		add(counter);
		add(tips);
		add(scroll);
		add(input);
		add(send);
		curLang = computeLang();
		applyLang();
		rebuildMessages();
	}

	// ------------------------------------------------------------------ für den Selbsttest und den Befehl

	/** Für den Selbsttest: wer die letzte Antwort gab und wie lange sie dauerte. */
	static String lastAnswer() {
		return lastAnswer;
	}

	/** Verlauf vergessen (Selbsttest: vor und nach der Sandbox; kein Undo über die Grenze). */
	static void resetSession() {
		history.clear();
		inputs.clear();
		pending = null;
		pendingEntry = null;
		undoSnapshot = null;
		undoEntry = null;
		dismissed.clear();
		held = null;
		tipsOpen = false;
		hold = -1f;
		if (instance != null) {
			instance.views.clear();
			instance.rebuildMessages();
		}
	}

	/** Für den Selbsttest: wartet eine Frage auf die Einwilligung? */
	static boolean consentOpen() {
		return held != null && held.consentDecided == 0;
	}

	/** Für den Selbsttest: Wahl in der Einwilligung (wie ein Klick). */
	static void testDecide(boolean allow) {
		if (held != null && instance != null) instance.decide(held, allow);
	}

	/** Für den Selbsttest: Sprache der Einwilligung. */
	static Lang consentLang() {
		return held == null ? null : held.consentLang;
	}

	/** Für den Selbsttest: die nächste Antwort neu abwarten. */
	static void clearLastAnswer() {
		lastAnswer = "";
	}

	/** Für den Selbsttest: Text der letzten Antwort (mit kleinen Gründen darunter). */
	static String lastReplyText() {
		for (int i = history.size() - 1; i >= 0; i--) if (history.get(i).reply != null) return history.get(i).reply.plainText();
		return "";
	}

	/** Für den Selbsttest: Hinweise des Assistenten ohne Frage (Cloud). */
	static int noteCount() {
		int n = 0;
		for (Entry e : history) if (e.note != null) n++;
		return n;
	}

	/** Hinweise, die {@code part} enthalten. */
	static int noteCount(String part) {
		int n = 0;
		for (Entry e : history) if (e.note != null && e.note.contains(part)) n++;
		return n;
	}

	static String lastNote() {
		for (int i = history.size() - 1; i >= 0; i--) if (history.get(i).note != null) return history.get(i).note;
		return "";
	}

	/** Rechnet gerade eine Antwort? */
	static boolean busy() {
		return pending != null;
	}

	/** Für den Selbsttest: läuft gerade eine Antwort ein? */
	static boolean typing() {
		for (Entry e : history) if (!e.revealDone) return true;
		return false;
	}

	/** Für den Selbsttest: Anteil der zuletzt einlaufenden Antwort, der schon zu sehen ist (1 = alles). */
	static float typingProgress() {
		for (int i = history.size() - 1; i >= 0; i--) {
			Entry e = history.get(i);
			if (e.reply != null || e.note != null || e.consent) return e.revealDone ? 1f : e.revealTotal <= 0 ? 0f : e.revealShown / e.revealTotal;
		}
		return 1f;
	}

	/** Für den Selbsttest: Einlaufen bei {@code f} anhalten (Bild in der Mitte); -1 lässt weiterlaufen. */
	static void holdTyping(float f) {
		hold = f;
	}

	/** Für den Selbsttest: Statuszeile und Zähler im Kopf ("Online · GPT-OSS 20B | 8 heute"). */
	static String header() {
		AssistantPanel p = instance;
		return p == null ? "" : p.status.shown + " | " + p.counter.shown;
	}

	/** Für den Selbsttest: Liegt im Kopf nichts übereinander (Name, Knopf, Statuszeile, Zähler) und alles in der Spalte? */
	static boolean headerClear() {
		AssistantPanel p = instance;
		if (p == null) return false;
		int nameRight = p.nameX + Typo.width(p.nameShown, Typo.Role.HEADING);
		boolean name = p.nameShown.equals(NAME) && nameRight <= p.newChat.bounds().x() - 2;
		int statusRight = p.status.bounds().x() + p.status.preferredWidthShown();
		boolean row = p.counter.shown.isEmpty() || statusRight + 4 <= p.counter.bounds().x();
		boolean inside = p.newChat.bounds().right() <= p.b.right() && p.counter.bounds().right() <= p.b.right();
		return name && row && inside && !p.status.shown.endsWith("…");
	}

	/** Für den Selbsttest: Zahl der Tipps und ob sie aufgeklappt sind. */
	static int tipCount() {
		AssistantPanel p = instance;
		return p == null ? 0 : p.tips.hints.size();
	}

	static void openTips(boolean open) {
		tipsOpen = open;
		if (instance != null) {
			instance.rebuildTips();
			instance.layout();
		}
	}

	static boolean tipsOpen() {
		return tipsOpen;
	}

	/** Für den Selbsttest: Zeigt die Spalte die Begrüßung (leerer Verlauf)? */
	static boolean emptyShown() {
		AssistantPanel p = instance;
		return p != null && history.isEmpty() && p.empty != null && p.messages.children().contains(p.empty);
	}

	/** Für den Selbsttest: Steht die Einwilligung ganz im sichtbaren Teil des Verlaufs (nichts abgeschnitten)? */
	static boolean consentFullyVisible() {
		AssistantPanel p = instance;
		if (p == null || held == null) return false;
		EntryView v = p.views.get(held);
		if (v == null || v.consentMsg == null) return false;
		Rect a = p.scroll.bounds();
		float top = a.y() + p.scroll.scrollTarget(), bottom = top + a.h();
		Rect m = v.consentMsg.bounds();
		return m.h() > 0 && m.y() >= top - 0.5f && m.bottom() <= bottom + 0.5f;
	}

	/** Für den Selbsttest: kleine Zeile unter der letzten Antwort ("einfache Antwort", Denkzeit) oder leer. */
	static String lastMarker() {
		AssistantPanel p = instance;
		if (p == null) return "";
		for (int i = history.size() - 1; i >= 0; i--) {
			EntryView v = p.views.get(history.get(i));
			if (v != null && v.ai != null && history.get(i).reply != null) return v.ai.marker;
		}
		return "";
	}

	/** Für den Selbsttest: Steht der Anfang des neuesten Eintrags (die Frage) im sichtbaren Teil des Verlaufs? */
	static boolean latestTopVisible() {
		AssistantPanel p = instance;
		if (p == null || history.isEmpty()) return false;
		EntryView v = p.views.get(history.get(history.size() - 1));
		if (v == null) return false;
		Rect a = p.scroll.bounds();
		float top = a.y() + p.scroll.scrollTarget(), bottom = top + a.h();
		return v.bounds().y() >= top - 0.5f && v.bounds().y() + Math.min(v.bounds().h(), 30) <= bottom + 0.5f;
	}

	/** Für den Selbsttest: Lage der Spalte in Bildschirm-Pixeln (für die Vorher-/Nachher-Bilder), "x,y,w,h". */
	static String screenRect(int pixelsPerUnit) {
		AssistantPanel p = instance;
		if (p == null) return "";
		Rect r = p.b;
		return (r.x() * pixelsPerUnit) + "," + (r.y() * pixelsPerUnit) + "," + (r.w() * pixelsPerUnit) + "," + (r.h() * pixelsPerUnit);
	}

	/** Für den Selbsttest: Platzhalter des Eingabefelds. */
	static String placeholder() {
		return instance == null ? "" : Texts.t(instance.curLang, "ai.placeholder");
	}

	TextField input() {
		return input;
	}

	// ------------------------------------------------------------------ Fragen und Antworten

	/** Frage stellen (Eingabe, Befehl /skyattribute ask). */
	void submit(String text) {
		submit(text, false);
	}

	/** Knopf, Vorschlag, Hinweis: die Sprache des Gesprächs bleibt (der Text des Knopfs ist keine neue Sprache). */
	void submitKeep(String text) {
		submit(text, true);
	}

	/** Sprache des Gesprächs: die der letzten Antwort (oder Einwilligung), sonst nach Einstellung (im Zweifel Deutsch). */
	Lang lang() {
		return curLang;
	}

	private static Lang computeLang() {
		for (int i = history.size() - 1; i >= 0; i--) {
			Entry e = history.get(i);
			if (e.reply != null) return e.reply.lang();
			if (e.consent) return e.consentLang;
		}
		return Lang.resolve(Settings.get().assistantLang, null, "");
	}

	/** Enter im leeren Feld, neue Frage: was gerade einläuft, ganz zeigen. */
	private static void finishTyping() {
		for (Entry e : history) e.revealDone = true;
	}

	private void submit(String text, boolean keep) {
		if (text == null || text.isBlank()) {
			finishTyping();
			return;
		}
		finishTyping();
		Lang.setting = Settings.get().assistantLang;
		LocalAssistant.rulesMode = Settings.ASSIST_RULES.equals(Settings.get().assistantMode);
		if (ShardDb.get() == null || pending != null) {
			queued = text; // beantworten, sobald die Daten geladen sind bzw. die letzte Antwort da ist
			input.value("");
			return;
		}
		if (held != null) {
			// neue Frage, ohne in der Einwilligung zu wählen: die wartende beantworten jetzt die Regeln (nichts gemerkt), die neue danach
			Entry h = held;
			held = null;
			h.version++;
			queued = text;
			input.value("");
			answer(h, heldKeep, false);
			return;
		}
		String t = text.trim();
		if (confirm(t)) return;
		inputs.add(t);
		input.value("");
		Entry e = new Entry(t);
		history.add(e);
		ChatHistory.user(t);
		if (ModelRuntime.shouldAskForCloud()) {
			// erstes Mal ohne lokales Modell: einmal fragen, ob das Online-Modell helfen darf; die Frage wartet auf die Wahl
			List<Assistant.Turn> turns = new ArrayList<>();
			for (Entry h : history) if (h.reply != null) turns.add(new Assistant.Turn(h.user, h.reply));
			e.consent = true;
			e.consentLang = Assistant.language(t, turns, keep ? page.get().keep(lang()) : page.get());
			e.startReveal();
			held = e;
			heldKeep = keep;
			scrollToLatest = true;
			rebuildMessages();
			return;
		}
		answer(e, keep, ModelRuntime.useModel());
	}

	/** Wahl in der Einwilligung: merken (änderbar unter Settings › Assistant), dann die wartende Frage beantworten. */
	private void decide(Entry e, boolean allow) {
		Settings s = Settings.get();
		s.onlineModel = allow ? CloudRuntime.ON : CloudRuntime.OFF;
		Settings.changed();
		e.consentDecided = allow ? 1 : 2;
		e.revealDone = true;
		e.version++;
		if (allow) CloudRuntime.refresh();
		if (held == e) {
			held = null;
			if (pending == null) {
				answer(e, heldKeep, ModelRuntime.useModel());
				return;
			}
		}
		rebuildMessages();
	}

	private void answer(Entry e, boolean keep, boolean model) {
		String t = e.user;
		pendingEntry = e;
		pendingSince = System.nanoTime();
		var frozen = world.frozen();
		var pc = keep ? page.get().keep(lang()) : page.get();
		List<Assistant.Turn> turns = new ArrayList<>();
		for (Entry h : history) if (h.reply != null) turns.add(new Assistant.Turn(h.user, h.reply));
		e.version++;
		if (model) {
			var ma = ModelRuntime.assistant(assistant);
			var cancel = new LlmClient.Cancel();
			e.model = true;
			e.cancel = cancel;
			e.status = "";
			ModelAssistant.Listener l = new ModelAssistant.Listener() {
				@Override
				public void status(String s) {
					e.status = s;
				}

				@Override
				public void text(String soFar) {
					e.stream = soFar;
				}
			};
			pending = CompletableFuture.supplyAsync(() -> ma.respond(t, turns, frozen, pc, l, cancel), EXEC);
		} else {
			pending = CompletableFuture.supplyAsync(() -> assistant.respond(t, turns, frozen, pc), EXEC);
		}
		scrollToLatest = true;
		rebuildMessages();
	}

	private void finishPending() {
		if (pending == null || !pending.isDone()) return;
		Entry pe = pendingEntry;
		try {
			pe.reply = pending.getNow(null);
		} catch (Exception e) {
			SkyAttribute.LOG.error("SkyAttribute: assistant failed", e);
			pe.reply = Texts.in(lang(), () -> new Reply.Builder("ERROR").notUnderstood().text(Texts.t("err.panel")).build());
		}
		boolean model = pe.model;
		pe.answeredAt = System.currentTimeMillis();
		Reply done = pe.reply;
		lastAnswer = (done == null ? "?" : done.source() + (done.via() == null || done.via().isEmpty() ? "" : "(" + done.via() + ")") + " " + done.intent()
				+ " " + done.lang()) + String.format(Locale.ROOT, ", %.1f s",
				(System.nanoTime() - pendingSince) / 1e9) + (done != null && done.thoughtMillis() > 0 ? ", thought " + done.thoughtMillis() + " ms" : "");
		pending = null;
		pendingEntry = null;
		ChatHistory.answer(done);
		if (model) ModelRuntime.afterAnswer();
		pe.startReveal();
		scrollToLatest = true;
		rebuildMessages();
	}

	private void act(Reply.Action a, Entry e) {
		switch (a.kind()) {
			case OPEN_SHARD -> nav.openShard(a.arg());
			case OPEN_PATH -> nav.open(DashboardPage.FUSION, a.arg());
			case OPEN_PLANNER -> nav.open(DashboardPage.PLANNER, null);
			case ASK -> submitKeep(a.arg());
			case APPLY -> apply(e);
			case PIN_HUD -> {
				if (dev.skyattribute.gui.page.HudPage.pin(a.arg())) ctx.overlays.toast("Shown on the HUD", Icon.CHECK, Palette.Status.SUCCESS);
				else ctx.overlays.toast("Press Apply first – new goals are on the HUD", Icon.INFO, Palette.Status.INFO);
			}
			case SOON -> ctx.overlays.toast("Not available yet", Icon.INFO, Palette.Status.INFO);
		}
	}

	/** The last answer whose change still waits for Apply (not applied, not turned down), or null. */
	private static Entry waitingChange() {
		for (int i = history.size() - 1; i >= 0; i--) {
			Entry h = history.get(i);
			if (h.reply != null && h.reply.pending() != null) return h.applied || h.dropped ? null : h;
		}
		return null;
	}

	/**
	 * Typed "yes / no / undo" ({@link Confirm}, rc.6): applies, drops or undoes like the buttons and answers in one line. False when the
	 * sentence is something else - then it is a normal question.
	 */
	private boolean confirm(String t) {
		Entry waiting = waitingChange();
		Confirm.Kind k = Confirm.of(t, waiting != null);
		if (k == null) return false;
		if (k == Confirm.Kind.NO && waiting == null) return false; // a plain "no" without a change: the assistant answers it
		Lang l = lang();
		String line;
		switch (k) {
			case YES -> {
				if (waiting == null) line = Texts.t(l, "confirm.noChange");
				else {
					apply(waiting);
					line = Texts.t(l, "applied") + " " + waiting.reply.pending().description();
				}
			}
			case NO -> {
				waiting.dropped = true;
				waiting.version++;
				line = Texts.t(l, "confirm.kept");
			}
			default -> {
				if (undoSnapshot == null) line = Texts.t(l, "confirm.noUndo");
				else {
					String what = undoEntry != null && undoEntry.reply != null && undoEntry.reply.pending() != null ? " " + undoEntry.reply.pending().description() : "";
					undo();
					line = Texts.t(l, "undone") + what;
				}
			}
		}
		inputs.add(t);
		input.value("");
		Entry e = new Entry(t);
		String say = line;
		e.reply = Texts.in(l, () -> new Reply.Builder(k == Confirm.Kind.UNDO ? "UNDO" : k == Confirm.Kind.YES ? "APPLY" : "CANCEL").text(say).build());
		history.add(e);
		ChatHistory.user(t);
		ChatHistory.answer(e.reply);
		e.startReveal();
		scrollToLatest = true;
		rebuildMessages();
		return true;
	}

	private void apply(Entry e) {
		if (e.reply == null || e.reply.pending() == null || e.applied) return;
		try {
			undoSnapshot = Tools.apply(e.reply.pending(), world);
			undoEntry = e;
			e.applied = true;
			e.version++;
			ctx.overlays.toast(e.reply.pending().description(), Icon.CHECK, Palette.Status.SUCCESS);
		} catch (RuntimeException ex) {
			SkyAttribute.LOG.warn("SkyAttribute: assistant change failed", ex);
			ctx.overlays.toast("Could not apply: " + ex.getMessage(), Icon.WARNING, Palette.Status.WARNING);
		}
		rebuildMessages();
	}

	private void undo() {
		if (undoSnapshot == null || undoEntry == null) return;
		world.restore(undoSnapshot);
		undoEntry.undone = true;
		undoEntry.version++;
		undoSnapshot = null;
		undoEntry = null;
		ctx.overlays.toast("Undone", Icon.CHECK, Palette.Status.INFO);
		rebuildMessages();
	}

	/**
	 * The last chat after a restart (saved text and shard chips, no buttons), if it is from the last 24 hours. Answers without a
	 * question (notes) are not put back.
	 */
	private static void restore() {
		if (!history.isEmpty()) return;
		dev.skyattribute.chat.ChatLog last = ChatHistory.restore();
		if (last == null) return;
		load(last);
	}

	/** A saved chat into the talk (text and shard chips; buttons are not saved). */
	private static void load(dev.skyattribute.chat.ChatLog chat) {
		for (dev.skyattribute.chat.ChatLog.Message m : chat.messages()) {
			if (m.user()) {
				Entry u = new Entry(m.text());
				u.at = m.at();
				history.add(u);
				continue;
			}
			if (history.isEmpty() || history.getLast().reply != null) continue;
			Entry e = history.getLast();
			e.answeredAt = m.at();
			Lang l = Assistant.language(e.user, List.of(), null);
			e.reply = Texts.in(l, () -> {
				Reply.Builder b = new Reply.Builder("RESTORED");
				if (!m.text().isBlank()) b.text(m.text());
				if (!m.items().isEmpty()) b.chips(m.items());
				return b.build();
			}).via(m.via() == null || "rules".equals(m.via()) ? "" : m.via());
		}
		// a question whose answer never came is left out
		if (!history.isEmpty() && history.getLast().reply == null) history.removeLast();
	}

	/** The saved chats as a menu (redesign R4): title (or the first question) and when; one click opens it. */
	private void openChatList() {
		List<dev.skyattribute.ui.overlay.MenuOverlay.Item> items = new ArrayList<>();
		long now = System.currentTimeMillis();
		for (dev.skyattribute.chat.ChatLog c : ChatHistory.recent(12)) {
			if (c.isEmpty()) continue;
			String title = c.title().isBlank() ? c.messages().get(0).text() : c.title();
			items.add(dev.skyattribute.ui.overlay.MenuOverlay.Item.of(Typo.fit(title, 150, Typo.Role.BODY) + "  ·  " + ago(now - c.updated()), Icon.CHAT, false,
					() -> {
						if (pendingEntry != null) return;
						history.clear();
						views.clear();
						ChatHistory.open(c);
						load(c);
						undoSnapshot = null;
						undoEntry = null;
						held = null;
						scrollToLatest = true;
						rebuildMessages();
					}));
		}
		if (items.isEmpty()) items.add(dev.skyattribute.ui.overlay.MenuOverlay.Item.of("No saved chats yet", null, false, () -> {}));
		ctx.overlays.open(new dev.skyattribute.ui.overlay.MenuOverlay(chats.bounds(), items, () -> {}));
	}

	private static String ago(long ms) {
		long m = ms / 60_000;
		if (m < 1) return "now";
		if (m < 60) return m + " min";
		if (m < 48 * 60) return m / 60 + " h";
		return m / (24 * 60) + " d";
	}

	/** "12:34" or "12:34 · simple answer". */
	private static String withTime(String marker, long at) {
		if (at <= 0) return marker;
		String t = TIME.format(java.time.Instant.ofEpochMilli(at).atZone(java.time.ZoneId.systemDefault()));
		return marker.isEmpty() ? t : t + "  ·  " + marker;
	}

	/** Neuer Chat: Verlauf leeren (eine laufende Antwort des Modells wird abgebrochen). */
	private void newChat() {
		Entry pe = pendingEntry;
		if (pe != null && pe.cancel != null) pe.cancel.cancel();
		history.clear();
		views.clear();
		ChatHistory.newChat();
		undoSnapshot = null;
		undoEntry = null;
		held = null;
		rebuildMessages();
	}

	// ------------------------------------------------------------------ Aufbau

	/** Sprache gewechselt: Platzhalter, Kopf, Vorschläge, Tipps in der Sprache des Gesprächs. */
	private void applyLang() {
		input.placeholder(Texts.t(curLang, "ai.placeholder"));
		newChat.tooltip = Texts.t(curLang, "ai.newChat");
		wide.active = Settings.get().assistantWide;
		wide.tooltip = Settings.get().assistantWide ? "Narrow chat" : "Wide chat";
		send.tooltip = Texts.t(curLang, send.stopMode ? "ai.stop" : "ai.send");
		updateHeader();
		rebuildSuggestions();
		rebuildTips();
	}

	/** Statuszeile und Zähler nach Weg und Modell (bei jeder Änderung der Einstellungen, des Modells oder der Cloud). */
	private void updateHeader() {
		Lang l = curLang;
		ModelRuntime.Route r = ModelRuntime.route();
		Settings s = Settings.get();
		if (r == ModelRuntime.Route.CLOUD || r == ModelRuntime.Route.KEY) {
			String name = ModelNames.display(r == ModelRuntime.Route.CLOUD ? CloudRuntime.model() : s.keyModel);
			status.set(name.isEmpty() ? Texts.t(l, "ai.onlineOnly") : Texts.t(l, "ai.online", name), 2, Texts.t(l, "ai.tip.cloud"));
		} else if (r == ModelRuntime.Route.LOCAL) {
			status.set(Texts.t(l, "ai.local", ModelNames.display(s.modelName)), 1, Texts.t(l, "ai.tip.local"));
		} else {
			status.set(Texts.t(l, "ai.offline"), 0, Texts.t(l, "ai.tip.rules"));
		}
		int left = CloudRuntime.left();
		boolean showLeft = CloudRuntime.allowed() && left >= 0 && (r == ModelRuntime.Route.CLOUD || r == null);
		counterFull = !showLeft ? "" : left == 1 ? Texts.t(l, "ai.left1") : Texts.t(l, "ai.left", left);
		counterShort = !showLeft ? "" : Texts.t(l, "ai.leftShort", left);
		counter.tooltip = showLeft ? Texts.t(l, "ai.leftTip") : null;
	}

	private void rebuildMessages() {
		Lang l = computeLang();
		if (l != curLang) {
			curLang = l;
			applyLang();
		}
		messages.clear();
		if (history.isEmpty()) {
			if (empty == null || empty.lang != curLang || !empty.key.equals(suggestionKey())) empty = new EmptyView(curLang);
			messages.add(empty);
		} else {
			empty = null;
			views.keySet().removeIf(k -> !history.contains(k));
		}
		for (Entry e : history) {
			EntryView v = views.get(e);
			if (v == null || v.version != e.version) {
				v = new EntryView(e);
				views.put(e, v);
			}
			messages.add(v);
		}
		layout();
	}

	/** Schlüssel der Vorschläge (Seite, Shard, Daten, Sprache), damit die Begrüßung neu gebaut wird, wenn sich etwas ändert. */
	private String suggestionKey() {
		Assistant.PageContext pc = page.get();
		return pc.page() + "|" + pc.shardId() + "|" + (ShardDb.get() != null) + "|" + curLang;
	}

	/** Vorschläge in der Sprache des Gesprächs: {Anzeige, Frage}. Auf einer Shard-Seite und im Planner passend dazu. */
	private List<String[]> suggestionList(Lang l) {
		ShardData d = ShardDb.get();
		List<String[]> list = new ArrayList<>();
		if (d == null) return list;
		Assistant.PageContext pc = page.get();
		Shard s = pc.shardId() != null ? d.byId(pc.shardId()) : null;
		if (s != null) {
			String n = s.name().toLowerCase(Locale.ROOT);
			list.add(new String[] {Texts.t(l, "sug.howGet"), Texts.t(l, "ask.howGet", n)});
			list.add(new String[] {Texts.t(l, "sug.addPlan"), Texts.t(l, "ask.to10", n)});
			list.add(new String[] {Texts.t(l, "sug.next"), Texts.t(l, "ask.next")});
		} else if (pc.page().equals(DashboardPage.PLANNER.name())) {
			list.add(new String[] {Texts.t(l, "sug.next"), Texts.t(l, "ask.next")});
			list.add(new String[] {Texts.t(l, "sug.howLong"), Texts.t(l, "ask.howLong")});
			list.add(new String[] {Texts.t(l, "sug.now"), Texts.t(l, "ask.now")});
		} else {
			for (Templates.Template tt : Templates.starters(d)) {
				String n = tt.name();
				if (n.startsWith("Max ")) {
					String stat = n.substring(4);
					list.add(new String[] {Texts.t(l, "sug.max", stat), Texts.t(l, "ask.max", stat.toLowerCase(Locale.ROOT))});
				} else {
					list.add(new String[] {n, n.toLowerCase(Locale.ROOT)});
				}
				if (list.size() >= 2) break;
			}
			list.add(new String[] {Texts.t(l, "sug.next"), Texts.t(l, "ask.next")});
		}
		return list;
	}

	/** Eine Zeile Vorschläge über der Eingabe, nur mit Verlauf und nur auf einer Shard-Seite oder im Planner (sonst die Begrüßung). */
	private void rebuildSuggestions() {
		for (Chip c : suggestions) children.remove(c);
		suggestions.clear();
		Assistant.PageContext pc = page.get();
		boolean context = pc.shardId() != null || pc.page().equals(DashboardPage.PLANNER.name());
		if (!context || history.isEmpty()) return;
		for (String[] x : suggestionList(curLang)) {
			Chip c = new Chip(x[0]);
			c.onClick(() -> submitKeep(x[1]));
			suggestions.add(c);
			children.add(c);
		}
	}

	private void rebuildTips() {
		tips.set(Texts.in(curLang, () -> Hints.compute(PlanCache.result(), dismissed)), curLang);
	}

	// ------------------------------------------------------------------ Layout

	@Override
	protected void layout() {
		if (b.w() < 60 || b.h() < 60) return; // noch nicht platziert oder eingeklappt
		int pad = Ui.S12;
		int x0 = b.x() + pad, right = b.right() - pad;
		int y0 = b.y();
		// Kopf: Symbol und Name, rechts "Neuer Chat"; darunter Punkt + Weg · Modell, rechts die Fragen für heute
		newChat.bounds(new Rect(right - Ui.CONTROL_H + 4, y0 + 5, Ui.CONTROL_H - 2, Ui.CONTROL_H - 2));
		chats.bounds(new Rect(newChat.bounds().x() - Ui.CONTROL_H, y0 + 5, Ui.CONTROL_H - 2, Ui.CONTROL_H - 2));
		wide.bounds(new Rect(chats.bounds().x() - Ui.CONTROL_H, y0 + 5, Ui.CONTROL_H - 2, Ui.CONTROL_H - 2));
		nameX = x0 + LOGO + 6;
		nameShown = Typo.fit(NAME, wide.bounds().x() - 4 - nameX, Typo.Role.HEADING);
		layoutStatusRow(x0, right, y0 + 24);
		int top = y0 + Ui.CHAT_HEAD_H + 4;
		// Tipps (eine Zeile, aufklappbar)
		tips.visible = !tips.hints.isEmpty();
		if (tips.visible) {
			int tw = b.w() - 2 * Ui.S8;
			int th = tips.heightFor(tw);
			tips.bounds(new Rect(b.x() + Ui.S8, top, tw, th));
			top += th + Ui.S4;
		}
		// Eingabe
		int inPad = Ui.S8 + 2;
		// a wide chat (redesign R4) reads better in a middle column of at most 460 px
		int colX = b.x() + inPad, colW = b.w() - 2 * inPad;
		if (b.w() > 2 * Ui.ASSIST_W) {
			colW = Math.min(colW, 460);
			colX = b.x() + (b.w() - colW) / 2;
		}
		int inputY = b.bottom() - inPad - Ui.CHAT_INPUT_H;
		input.bounds(new Rect(colX, inputY, colW, Ui.CHAT_INPUT_H));
		int sb = Ui.CHAT_INPUT_H - 4;
		send.bounds(new Rect(input.bounds().right() - sb - 2, inputY + 2, sb, sb));
		int bottom = inputY - Ui.S8;
		// Vorschläge: eine Zeile, nur was passt
		if (!suggestions.isEmpty()) {
			int sy = inputY - Chip.H - 6, sx = colX;
			for (Chip c : suggestions) {
				int cw = c.preferredWidth();
				c.visible = sx + cw <= colX + colW;
				if (c.visible) {
					c.bounds(new Rect(sx, sy, cw, Chip.H));
					sx += cw + 4;
				}
			}
			bottom = sy - 6;
		}
		// Verlauf
		boolean stick = scroll.atEnd();
		Rect area = new Rect(b.x() + 2, top, b.w() - 4, Math.max(20, bottom - top));
		scroll.bounds(area);
		int mx = colX, mw = colW - 3;
		int my = area.y() + Ui.S4;
		Widget last = null;
		for (Widget m : messages.children()) {
			int h = m instanceof EntryView ev ? ev.heightFor(mw) : m instanceof EmptyView em ? em.heightFor(mw, area.h() - 2 * Ui.S4) : 20;
			m.bounds(new Rect(mx, my, mw, h));
			last = m;
			my += h + Ui.S12;
		}
		int contentH = my - Ui.S12 + Ui.S8 - area.y();
		messages.bounds(new Rect(area.x(), area.y(), area.w(), contentH));
		scroll.contentHeight(contentH);
		if (scrollToLatest && last != null) {
			// die neueste Antwort im Blick: passt sie mit ihrer Frage, ganz nach unten; sonst die Frage oben (von vorn lesen)
			float end = Math.max(0, contentH - area.h());
			float topOfLast = last.bounds().y() - area.y() - Ui.S4;
			scroll.scrollTo(Math.min(end, Math.max(0, topOfLast)));
			scrollToLatest = false;
		} else if (stick) {
			scroll.scrollTo(Float.MAX_VALUE);
		}
	}

	/** Statuszeile: Punkt unter dem Symbol, Text bündig mit dem Namen; der Zähler rechts so lang, wie es passt ("8 Fragen heute" → "8 heute"). */
	private void layoutStatusRow(int x0, int right, int y) {
		int textX = x0 + LOGO + 6;
		int avail = right - textX;
		int sw = Typo.width(status.text, Typo.Role.MUTED);
		String c = "";
		if (!counterFull.isEmpty()) {
			if (sw + 8 + Typo.width(counterFull, Typo.Role.MUTED) <= avail) c = counterFull;
			else c = counterShort;
		}
		int cw = Typo.width(c, Typo.Role.MUTED);
		counter.text = c;
		counter.bounds(new Rect(right - cw, y, cw, LINE));
		int statusRight = c.isEmpty() ? right : right - cw - 8;
		status.dotInset = LOGO + 6;
		status.bounds(new Rect(x0, y, Math.max(10, statusRight - x0), LINE));
	}

	// ------------------------------------------------------------------ Zeichnen

	@Override
	public void render(Ctx x) {
		long t0 = System.nanoTime();
		finishPending();
		if (seenSettings != Settings.revision() || seenModelRev != ModelRuntime.revision()) {
			seenSettings = Settings.revision();
			seenModelRev = ModelRuntime.revision();
			Lang l = computeLang();
			if (l != curLang) {
				curLang = l;
				applyLang();
			} else {
				updateHeader();
			}
			layout();
		}
		if (seenCloudRev != CloudRuntime.revision()) {
			// Cloud: Hinweise, die der Assistent genau einmal sagt (Mod zu alt, Mitteilung des Dienstes), und der Kopf
			seenCloudRev = CloudRuntime.revision();
			List<String> notes = CloudRuntime.takeNotes(lang());
			for (String n : notes) {
				Entry ne = new Entry(null);
				ne.note = n;
				ne.startReveal();
				history.add(ne);
			}
			updateHeader();
			if (!notes.isEmpty()) {
				scrollToLatest = true;
				rebuildMessages();
			} else layout();
		}
		Entry pe = pendingEntry;
		boolean live = pe != null && pe.model;
		if (send.stopMode != live) {
			send.stopMode = live;
			send.tooltip = Texts.t(curLang, live ? "ai.stop" : "ai.send");
		}
		// Text des Modells (Schritt 2, falls eingeschaltet) höchstens etwa 8-mal pro Sekunde neu setzen
		if (live && !pe.stream.equals(shownStream) && System.nanoTime() - lastLive > 120_000_000L) {
			lastLive = System.nanoTime();
			shownStream = pe.stream;
			pe.version++;
			scrollToLatest = true;
			rebuildMessages();
		}
		if (queued != null && pending == null && ShardDb.get() != null) {
			String q = queued;
			queued = null;
			submit(q);
		}
		PlanCache.poll();
		if (PlanCache.version() != seenPlan) {
			seenPlan = PlanCache.version();
			rebuildTips();
			layout();
		}
		Assistant.PageContext pc = page.get();
		boolean data = ShardDb.get() != null;
		if (!pc.page().equals(lastPage) || !java.util.Objects.equals(pc.shardId(), lastShard) || data != lastData) {
			lastPage = pc.page();
			lastShard = pc.shardId();
			lastData = data;
			rebuildSuggestions();
			if (history.isEmpty()) rebuildMessages();
			else layout();
		}
		x.c.rect(b, Palette.side());
		x.c.vline(b.x(), b.y(), b.h(), Palette.line());
		Logo.draw(x.c, b.x() + Ui.S12, b.y() + 7, LOGO);
		x.c.text(nameShown, nameX, b.y() + 7 + (LOGO - Typo.capHeight(Typo.Role.HEADING)) / 2, Typo.Role.HEADING, Palette.text1());
		x.c.hline(b.x() + Ui.S12, b.y() + Ui.CHAT_HEAD_H, b.w() - 2 * Ui.S12, Palette.line());
		renderChildren(x);
		SelfTest.assistantFrame(System.nanoTime() - t0);
	}

	// ------------------------------------------------------------------ Kopf

	/** Kurzer Text mit Tooltip (Kopf: Statuszeile mit Punkt, Zähler). Interaktiv nur für den Tooltip. */
	private static final class TipLabel extends Widget {
		private final Typo.Role role;
		private final boolean dot;
		String text = "", shown = "";
		/** 0 = Regeln (grau), 1 = lokal (blau), 2 = online (grün). */
		int kind;
		int dotInset = 8;

		TipLabel(Typo.Role role, boolean dot) {
			this.role = role;
			this.dot = dot;
		}

		void set(String text, int kind, String tip) {
			this.text = text;
			this.kind = kind;
			this.tooltip = tip;
		}

		int preferredWidthShown() {
			return (dot ? dotInset : 0) + Typo.width(shown, role);
		}

		@Override
		public boolean interactive() {
			return tooltip != null && !shown.isEmpty();
		}

		@Override
		protected void layout() {
			shown = Typo.fit(text, b.w() - (dot ? dotInset : 0), role);
		}

		@Override
		public void render(Ctx x) {
			int tx = b.x();
			int ty = b.y() + (b.h() - Typo.capHeight(role)) / 2;
			if (dot) {
				int c = kind == 2 ? Palette.Status.SUCCESS.color() : kind == 1 ? Palette.Status.INFO.color() : Palette.text3();
				float cx = b.x() + (LOGO - 5) / 2f;
				x.c.round(cx, b.y() + (b.h() - 5) / 2f, 5, 5, 2.5f, c | 0xFF000000);
				tx += dotInset;
			}
			x.c.text(shown, tx, ty, role, dot ? Palette.text2() : Palette.text3());
		}
	}

	/** Runder Senden-Knopf im Feld: Pfeil (Akzent, sobald Text da ist), während das Modell rechnet ein Stopp. */
	private final class SendButton extends Pressable {
		boolean stopMode;

		@Override
		public void render(Ctx x) {
			float hot = hoverT(x);
			boolean on = stopMode || !input.value().isBlank();
			int fill = on ? Argb.mix(Palette.accent(), Palette.accentHover(), hot) : Argb.mix(Palette.hover(), Palette.pressed(), hot);
			x.c.round(b, b.w() / 2f, fill);
			x.c.icon(stopMode ? Icon.STOP : Icon.ARROW_UP, b, on ? Palette.onAccent() : Palette.text3());
		}
	}

	// ------------------------------------------------------------------ Tipps

	/** Die Hinweise von sich aus als eine Zeile "3 Tipps", die aufklappt; nichts liegt über dem Verlauf. */
	private final class Tips extends Panel {
		List<Hints.Hint> hints = List.of();
		private final TipsHead head = new TipsHead();
		private final List<TipRow> rows = new ArrayList<>();

		void set(List<Hints.Hint> h, Lang l) {
			hints = h;
			children.clear();
			rows.clear();
			add(head);
			head.label = h.size() == 1 ? Texts.t(l, "ai.tips1") : Texts.t(l, "ai.tips", h.size());
			if (tipsOpen) for (Hints.Hint hint : h) rows.add(add(new TipRow(hint, l)));
		}

		int heightFor(int w) {
			int h = TipsHead.H;
			for (TipRow r : rows) h += 3 + r.heightFor(w);
			return h;
		}

		@Override
		protected void layout() {
			head.bounds(new Rect(b.x(), b.y(), b.w(), TipsHead.H));
			int y = b.y() + TipsHead.H;
			for (TipRow r : rows) {
				int h = r.heightFor(b.w());
				y += 3;
				r.bounds(new Rect(b.x(), y, b.w(), h));
				y += h;
			}
		}
	}

	private final class TipsHead extends Pressable {
		static final int H = 16;
		String label = "";

		TipsHead() {
			onClick(() -> {
				tipsOpen = !tipsOpen;
				rebuildTips();
				layout();
			});
		}

		@Override
		public void render(Ctx x) {
			float hot = hoverT(x);
			if (hot > 0) x.c.round(b, Ui.R_CONTROL, Argb.fade(Palette.hover(), hot * 1.6f));
			x.c.icon(Icon.SPARK, b.x() + 4, b.y() + (H - Ui.ICON) / 2f, 1, Palette.accentText());
			x.c.text(label, b.x() + 4 + Ui.ICON + 5, b.y() + (H - Typo.capHeight(Typo.Role.BODY)) / 2, Typo.Role.BODY, Palette.accentText());
			int lw = Typo.width(label, Typo.Role.BODY);
			x.c.icon(tipsOpen ? Icon.CHEVRON_UP : Icon.CHEVRON_DOWN, b.x() + 4 + Ui.ICON + 5 + lw + 3, b.y() + (H - Ui.ICON) / 2f, 1,
					Argb.mix(Palette.text3(), Palette.text2(), hot));
		}
	}

	/** Ein Tipp: Text (Klick fragt nach), ✕ blendet ihn aus. */
	private final class TipRow extends Panel {
		private final Hints.Hint h;
		private final IconButton close;
		private List<String> lines = List.of();
		private int measuredFor = -1;

		TipRow(Hints.Hint h, Lang l) {
			this.h = h;
			close = add(new IconButton(Icon.CROSS, Texts.t(l, "ai.dismiss")));
			close.onClick(() -> {
				dismissed.add(h.key());
				rebuildTips();
				layout();
			});
		}

		private void measure(int w) {
			if (w == measuredFor) return;
			measuredFor = w;
			List<String> all = Typo.wrapLines(h.text(), w - 40, Typo.Role.MUTED);
			if (all.size() > 2) {
				lines = List.of(all.get(0), Typo.fit(all.get(1) + " " + all.get(2), w - 40, Typo.Role.MUTED));
			} else lines = all;
		}

		int heightFor(int w) {
			measure(w);
			return Math.max(1, lines.size()) * 10 + 8;
		}

		@Override
		public boolean interactive() {
			return true;
		}

		@Override
		public boolean mouseDown(Ctx x, double mx, double my, int button) {
			if (super.mouseDown(x, mx, my, button)) return true;
			if (button == 0 && h.ask() != null) submitKeep(h.ask());
			return true;
		}

		@Override
		protected void layout() {
			measure(b.w());
			close.bounds(new Rect(b.right() - 18, b.y() + (b.h() - 16) / 2, 16, 16));
		}

		@Override
		public void render(Ctx x) {
			boolean hot = x.hover == this;
			x.c.round(b, Ui.R_CONTROL, hot ? Argb.mix(Palette.surface(), Palette.text1(), 0.06f) : Palette.surface());
			x.c.icon(Icon.SPARK, b.x() + 5, b.y() + 4, 1, Palette.accentText());
			int y = b.y() + 4;
			for (int i = 0; i < lines.size(); i++) {
				x.c.text(lines.get(i), b.x() + 18, y, Typo.Role.MUTED, i == 0 ? Palette.text1() : Palette.text2());
				y += 10;
			}
			renderChildren(x);
		}
	}

	// ------------------------------------------------------------------ leerer Zustand

	/** Begrüßung mit Symbol und drei Vorschlägen, mittig im Verlauf. */
	private final class EmptyView extends Panel {
		static final int ICON_SIZE = 28;
		final Lang lang;
		final String key;
		private final String text;
		private final List<Chip> chips = new ArrayList<>();
		private List<String> lines = List.of();
		private int measuredFor = -1, natural;

		EmptyView(Lang l) {
			this.lang = l;
			this.key = suggestionKey();
			this.text = Texts.t(l, "ai.hello");
			for (String[] s : suggestionList(l)) {
				Chip c = add(new Chip(s[0]));
				c.onClick(() -> submitKeep(s[1]));
				chips.add(c);
				if (chips.size() >= 3) break;
			}
		}

		private void measure(int w) {
			if (w == measuredFor) return;
			measuredFor = w;
			lines = Typo.wrapLines(text, Math.max(40, w - 16), Typo.Role.BODY);
			natural = ICON_SIZE + 10 + lines.size() * LINE - 2 + 12 + chips.size() * (Chip.H + 5) - 5;
		}

		int heightFor(int w, int minH) {
			measure(w);
			return Math.max(minH, natural);
		}

		@Override
		protected void layout() {
			measure(b.w());
			int y = b.y() + Math.max(0, (b.h() - natural) / 2) + ICON_SIZE + 10 + lines.size() * LINE - 2 + 12;
			for (Chip c : chips) {
				int cw = Math.min(b.w(), c.preferredWidth());
				c.bounds(new Rect(b.x() + (b.w() - cw) / 2, y, cw, Chip.H));
				y += Chip.H + 5;
			}
		}

		@Override
		public void render(Ctx x) {
			int y = b.y() + Math.max(0, (b.h() - natural) / 2);
			Logo.draw(x.c, b.x() + (b.w() - ICON_SIZE) / 2, y, ICON_SIZE);
			y += ICON_SIZE + 10;
			for (String l : lines) {
				x.c.text(l, b.x() + (b.w() - Typo.width(l, Typo.Role.BODY)) / 2, y, Typo.Role.BODY, Palette.text2());
				y += LINE;
			}
			renderChildren(x);
		}
	}

	// ------------------------------------------------------------------ ein Eintrag: Frage und Antwort

	/** Ein Eintrag im Verlauf: Frage (rechts), Einwilligung bzw. Hinweis, Antwort (links). Gebaut je Fassung des Eintrags. */
	private final class EntryView extends Panel {
		final Entry e;
		final int version;
		final List<Widget> rows = new ArrayList<>();
		AiMsg ai, consentMsg;
		private int measuredFor = -1, height;

		EntryView(Entry e) {
			this.e = e;
			this.version = e.version;
			if (e.note != null) {
				ai = new AiMsg(e, List.of(new TextPart(e.note, false)), "", true);
				rows.add(add(ai));
				return;
			}
			rows.add(add(new UserMsg(e.user)));
			if (e.consent) {
				if (e.consentDecided == 0) {
					// erste Nachricht der KI: was hinausgeht, zwei Pillen, Verweis "Datenschutz" (läuft nur ein, solange keine Antwort da ist)
					consentMsg = new AiMsg(e, List.of(new TextPart(Texts.t(e.consentLang, "consent.ask"), false), consentButtons(e)), "", e.reply == null);
					rows.add(add(consentMsg));
				} else {
					rows.add(add(new SystemLine(Texts.t(e.consentLang, e.consentDecided == 1 ? "consent.allowed" : "consent.denied"))));
				}
				if (e.reply == null && held == e) return;
			}
			if (e.reply == null) {
				List<Part> parts = new ArrayList<>();
				String st = e.stream;
				if (e.model && !st.isEmpty()) parts.add(new TextPart(st, false));
				parts.add(new DotsPart());
				ai = new AiMsg(e, parts, "", false);
				rows.add(add(ai));
				return;
			}
			ai = new AiMsg(e, replyParts(e), withTime(marker(e.reply), e.answeredAt > 0 ? e.answeredAt : e.at), true);
			ai.copyable(e.reply.plainText(false));
			rows.add(add(ai));
		}

		int heightFor(int w) {
			if (w == measuredFor) return height;
			measuredFor = w;
			int h = 0;
			for (int i = 0; i < rows.size(); i++) {
				if (i > 0) h += ROW_GAP;
				h += rowHeight(rows.get(i), w);
			}
			height = h;
			return h;
		}

		private int rowHeight(Widget r, int w) {
			if (r instanceof UserMsg u) return u.heightFor(w);
			if (r instanceof AiMsg a) return a.heightFor(w);
			if (r instanceof SystemLine s) return s.heightFor(w);
			return 0;
		}

		@Override
		protected void layout() {
			int y = b.y();
			for (Widget r : rows) {
				int h = rowHeight(r, b.w());
				if (r instanceof UserMsg u) {
					int bw = u.bubbleW(b.w());
					r.bounds(new Rect(b.right() - bw, y, bw, h));
				} else {
					r.bounds(new Rect(b.x(), y, b.w(), h));
				}
				y += h + ROW_GAP;
			}
		}
	}

	/** Teile einer Antwort aus ihren Blöcken (Text, Karte, Chips, Balken, Knöpfe, Vorschau). */
	private List<Part> replyParts(Entry e) {
		Reply r = e.reply;
		List<Part> parts = new ArrayList<>();
		if (Settings.get().modelShowThinking && r.thought() != null && !r.thought().isBlank()) {
			String th = r.thought().replaceAll("\\s+", " ").trim();
			parts.add(new TextPart(th.length() > 900 ? th.substring(0, 900) + "…" : th, true));
		}
		for (Reply.Block b : r.blocks()) {
			switch (b) {
				case Reply.Text t -> parts.add(new TextPart(t.text(), t.muted()));
				case Reply.Chips c -> {
					ChipsPart cp = new ChipsPart(c.shardIds());
					if (!cp.chips.isEmpty()) parts.add(cp);
				}
				case Reply.Table t -> parts.add(new CardPart(new TableCard(t.header(), t.rows())));
				case Reply.Progress p -> parts.add(new ProgressPart(p.label() + ": " + Math.round(p.value() * 100) + " %", (float) p.value()));
				case Reply.Actions a -> {
					List<Widget> items = new ArrayList<>();
					for (Reply.Action act : a.actions()) {
						Button bt = new Button(act.label(), act.kind() == Reply.Action.Kind.SOON ? Button.Style.PLAIN : Button.Style.TINTED).pill();
						if (act.kind() == Reply.Action.Kind.SOON) bt.tooltip = "Soon";
						bt.onClick(() -> act(act, e));
						items.add(bt);
					}
					if (!items.isEmpty()) parts.add(new ButtonsPart(items));
				}
			}
		}
		if (r.pending() != null) parts.add(new PreviewPart(e));
		if (parts.isEmpty()) parts.add(new TextPart("…", true));
		return parts;
	}

	/**
	 * Kleine Zeile unter der Antwort: "einfache Antwort" bei den Regeln (nicht, wenn die Antwort den Grund schon nennt), bei einem
	 * denkenden Modell die Denkzeit; sonst nichts (welches Modell antwortet, steht im Kopf).
	 */
	private static String marker(Reply r) {
		Lang l = r.lang() == null ? Lang.EN : r.lang();
		if (r.source() != Reply.Source.LOCAL) {
			return r.thoughtMillis() > 0 ? Texts.t(l, "ai.thought", Math.max(1, Math.round(r.thoughtMillis() / 1000.0))) : "";
		}
		String m = Texts.t(l, "ai.simple");
		return r.plainText(false).toLowerCase(Locale.ROOT).contains(m.toLowerCase(Locale.ROOT)) ? "" : m;
	}

	/** Knöpfe der Einwilligung: "Online einschalten", "Nur lokal" und der Verweis "Datenschutz". */
	private ButtonsPart consentButtons(Entry e) {
		Lang l = e.consentLang;
		Button on = new Button(Texts.t(l, "consent.on"), Button.Style.FILLED).pill();
		Button local = new Button(Texts.t(l, "consent.local"), Button.Style.PLAIN).pill();
		Link privacy = new Link(Texts.t(l, "consent.link"));
		on.onClick(() -> decide(e, true));
		local.onClick(() -> decide(e, false));
		privacy.onClick(() -> ctx.overlays.open(new dev.skyattribute.ui.overlay.DialogOverlay(Texts.t(l, "consent.link"), CloudRuntime.privacy(l),
				"OK", false, null)));
		return new ButtonsPart(List.of(on, local, privacy));
	}

	/** Frage des Spielers: Blase rechts im Akzent-Ton. */
	private static final class UserMsg extends Widget {
		private final String text;
		private List<String> lines = List.of();
		private int measuredFor = -1, lineW;

		UserMsg(String text) {
			this.text = text == null ? "" : text;
		}

		private static int maxW(int w) {
			return w * 4 / 5;
		}

		private void measure(int w) {
			if (w == measuredFor) return;
			measuredFor = w;
			lines = Typo.wrapLines(text, maxW(w) - 2 * Ui.BUBBLE_PAD, Typo.Role.BODY);
			lineW = 0;
			for (String l : lines) lineW = Math.max(lineW, Typo.width(l, Typo.Role.BODY));
		}

		int bubbleW(int w) {
			measure(w);
			return Math.min(maxW(w), lineW + 2 * Ui.BUBBLE_PAD);
		}

		int heightFor(int w) {
			measure(w);
			return Math.max(1, lines.size()) * LINE - 2 + 10;
		}

		@Override
		public void render(Ctx x) {
			x.c.round(b, Ui.BUBBLE_R, Palette.accentSoft());
			int y = b.y() + 5;
			for (String l : lines) {
				x.c.text(l, b.x() + Ui.BUBBLE_PAD, y, Typo.Role.BODY, Palette.text1());
				y += LINE;
			}
		}
	}

	/** Kleine Zeile in der Mitte (z. B. "Online-Modell erlaubt."). */
	private static final class SystemLine extends Widget {
		private final String text;
		private List<String> lines = List.of();
		private int measuredFor = -1;

		SystemLine(String text) {
			this.text = text;
		}

		int heightFor(int w) {
			if (w != measuredFor) {
				measuredFor = w;
				lines = Typo.wrapLines(text, w - 16, Typo.Role.MUTED);
			}
			return Math.max(1, lines.size()) * LINE - 2;
		}

		@Override
		public void render(Ctx x) {
			int y = b.y();
			for (String l : lines) {
				x.c.text(l, b.x() + (b.w() - Typo.width(l, Typo.Role.MUTED)) / 2, y, Typo.Role.MUTED, Palette.text3());
				y += LINE;
			}
		}
	}

	/**
	 * Nachricht der KI: kleines Symbol links, Blase mit den Teilen, bei einer Antwort der Regeln klein "einfache Antwort" darunter.
	 * Läuft beim ersten Zeigen Wort für Wort ein (Stand im Eintrag, damit ein Neuaufbau nicht von vorn beginnt); Klick zeigt alles.
	 */
	private final class AiMsg extends Panel {
		final Entry e;
		final List<Part> parts;
		final String marker;
		final boolean reveal;
		/** Beginn jedes Teils und Summe in Einheiten des Einlaufens; erst nach dem Umbruch bekannt (Wörter). */
		private final int[] start;
		private int total;
		private int measuredFor = -1, bubbleW, bubbleH, height;
		private Copy copy;

		/** A small copy button in the bubble's corner (redesign R4). */
		void copyable(String text) {
			if (text != null && !text.isBlank()) copy = add(new Copy(text));
		}

		AiMsg(Entry e, List<Part> parts, String marker, boolean reveal) {
			this.e = e;
			this.parts = parts;
			this.marker = marker;
			this.reveal = reveal;
			for (Part p : parts) add(p);
			start = new int[parts.size()];
			tooltip = null;
		}

		boolean typing() {
			return reveal && !e.revealDone && total > 0;
		}

		int heightFor(int w) {
			if (w == measuredFor) return height;
			measuredFor = w;
			int maxBubble = w - Ui.AVATAR - 4 - (copy != null ? 15 : 0);
			int inner = maxBubble - 2 * Ui.BUBBLE_PAD;
			int nat = 0;
			boolean compact = true;
			for (Part p : parts) {
				int n = p.naturalWidth(inner);
				if (n < 0) compact = false;
				else nat = Math.max(nat, n);
			}
			bubbleW = compact ? Math.min(maxBubble, Math.max(nat, 10) + 2 * Ui.BUBBLE_PAD) : maxBubble;
			int iw = bubbleW - 2 * Ui.BUBBLE_PAD;
			int h = 6;
			for (int i = 0; i < parts.size(); i++) {
				if (i > 0) h += PART_GAP;
				h += parts.get(i).heightFor(iw);
			}
			bubbleH = h + 6;
			// erst jetzt sind die Texte umbrochen und die Wörter gezählt
			int u = 0;
			for (int i = 0; i < parts.size(); i++) {
				start[i] = u;
				u += parts.get(i).units();
			}
			total = u;
			height = bubbleH + (marker.isEmpty() ? 0 : LINE + 1);
			return height;
		}

		@Override
		protected void layout() {
			heightFor(b.w());
			int bx = b.x() + Ui.AVATAR + 4, iw = bubbleW - 2 * Ui.BUBBLE_PAD, y = b.y() + 6;
			if (copy != null) copy.bounds(new Rect(bx + bubbleW + 3, b.y() + 1, 11, 11));
			for (Part p : parts) {
				int ph = p.heightFor(iw);
				p.bounds(new Rect(bx + Ui.BUBBLE_PAD, y, iw, ph));
				y += ph + PART_GAP;
			}
		}

		@Override
		public boolean interactive() {
			return typing();
		}

		@Override
		public Widget hit(double mx, double my) {
			// während des Einlaufens fängt die Nachricht jeden Klick (zeigt alles); unsichtbare Knöpfe bleiben stumm
			if (typing()) return visible && b.contains(mx, my) ? this : null;
			return super.hit(mx, my);
		}

		@Override
		public boolean mouseDown(Ctx x, double mx, double my, int button) {
			if (typing()) {
				e.revealDone = true;
				return true;
			}
			return super.mouseDown(x, mx, my, button);
		}

		@Override
		public void render(Ctx x) {
			float shown = total, alpha = 1f;
			if (typing()) {
				long now = System.nanoTime();
				if (e.revealStart == 0) e.revealStart = now;
				float el = (now - e.revealStart) / 1e9f;
				Motion.Level lv = Motion.level();
				if (lv == Motion.Level.OFF) {
					e.revealDone = true;
				} else {
					// schnell: Full etwa 60 Wörter pro Sekunde (höchstens 1,1 s), Minimal doppelt so schnell (höchstens 0,45 s)
					float rate = lv == Motion.Level.FULL ? Math.max(60f, total / 1.1f) : Math.max(120f, total / 0.45f);
					shown = el * rate;
					float h = hold;
					if (h >= 0f) shown = Math.min(shown, Math.max(1f, h * total));
					if (shown >= total) {
						shown = total;
						e.revealDone = true;
					}
					if (lv == Motion.Level.FULL) alpha = Math.min(1f, 0.25f + el / 0.2f);
				}
				e.revealShown = shown;
				e.revealTotal = total;
			}
			if (alpha < 1f) x.c.pushAlpha(alpha);
			int bx = b.x() + Ui.AVATAR + 4;
			x.c.round(b.x(), b.y() + 1, Ui.AVATAR, Ui.AVATAR, Ui.AVATAR / 2f, Palette.accentSoft());
			x.c.icon(Icon.SPARK, b.x() + (Ui.AVATAR - Ui.ICON) / 2f, b.y() + 1 + (Ui.AVATAR - Ui.ICON) / 2f, 1, Palette.accentText());
			x.c.round(bx, b.y(), bubbleW, bubbleH, Ui.BUBBLE_R, Palette.surface());
			for (int i = 0; i < parts.size(); i++) {
				Part p = parts.get(i);
				float local = shown - start[i];
				if (p.units() > 0 && local <= 0f) break;
				if (local >= p.units()) p.render(x);
				else p.renderRevealed(x, local);
			}
			if (!marker.isEmpty() && shown >= total) {
				x.c.text(marker, bx + 3, b.y() + bubbleH + 3, Typo.Role.MUTED, Palette.text3());
			}
			if (copy != null && shown >= total) copy.render(x);
			if (alpha < 1f) x.c.popAlpha();
		}
	}

	/** The copy button of an answer: faint, clearer under the mouse; a click copies and says so. */
	private static final class Copy extends Pressable {
		private final String text;

		Copy(String text) {
			this.text = text;
			tooltip = "Copy";
		}

		@Override
		protected void click(Ctx x) {
			net.minecraft.client.Minecraft.getInstance().keyboardHandler.setClipboard(text);
			x.overlays.toast("Copied", Icon.CHECK, Palette.Status.SUCCESS);
		}

		@Override
		public void render(Ctx x) {
			x.c.icon(Icon.COPY, b.x() + 1, b.y() + 1, 1, Argb.mix(Palette.text3(), Palette.text1(), hoverT(x)));
		}
	}

	// ------------------------------------------------------------------ Teile einer Nachricht

	/** Teil einer Nachricht der KI (in der Blase). */
	private abstract static class Part extends Panel {
		/** Breite, die der Teil braucht (höchstens {@code max}); -1 = volle Breite der Blase. */
		int naturalWidth(int max) {
			return -1;
		}

		abstract int heightFor(int w);

		/** Einheiten beim Einlaufen (bei Text die Wörter). */
		int units() {
			return 3;
		}

		/** Erst bis {@code local} (0 … units) sichtbar: in Full weich einblenden, sonst ganz zeigen. */
		void renderRevealed(Ctx x, float local) {
			float a = !Motion.full() ? 1f : Math.max(0f, Math.min(1f, local / Math.max(1, units())));
			if (a < 1f) x.c.pushAlpha(a);
			render(x);
			if (a < 1f) x.c.popAlpha();
		}
	}

	/** Text, umbrochen; läuft Wort für Wort ein (Teilzeile nur neu, wenn sich die Wortzahl ändert). */
	private static final class TextPart extends Part {
		private final String text;
		private final boolean muted;
		private List<String> lines = List.of();
		private int[][] starts = new int[0][], ends = new int[0][];
		private int words, natural, measuredFor = -1;
		private int shownWords = -1, partLine, newestX;
		private String settled = "", newest = "";

		TextPart(String text, boolean muted) {
			this.text = text == null ? "" : text;
			this.muted = muted;
		}

		private Typo.Role role() {
			return muted ? Typo.Role.MUTED : Typo.Role.BODY;
		}

		private void measure(int w) {
			if (w == measuredFor) return;
			measuredFor = w;
			lines = Typo.wrapLines(text, w, role());
			starts = new int[lines.size()][];
			ends = new int[lines.size()][];
			words = 0;
			natural = 0;
			for (int li = 0; li < lines.size(); li++) {
				String l = lines.get(li);
				natural = Math.max(natural, Typo.width(l, role()));
				List<Integer> st = new ArrayList<>(), en = new ArrayList<>();
				int i = 0, n = l.length();
				while (i < n) {
					while (i < n && l.charAt(i) == ' ') i++;
					if (i >= n) break;
					int a = i;
					while (i < n && l.charAt(i) != ' ') i++;
					st.add(a);
					en.add(i);
				}
				starts[li] = st.stream().mapToInt(Integer::intValue).toArray();
				ends[li] = en.stream().mapToInt(Integer::intValue).toArray();
				words += st.size();
			}
			shownWords = -1;
		}

		@Override
		int naturalWidth(int max) {
			measure(max);
			return natural;
		}

		@Override
		int heightFor(int w) {
			measure(w);
			return Math.max(1, lines.size()) * LINE - 2;
		}

		@Override
		int units() {
			return Math.max(1, words);
		}

		@Override
		protected void layout() {
			measure(b.w());
		}

		private int color() {
			return muted ? Palette.text2() : Palette.text1();
		}

		@Override
		public void render(Ctx x) {
			int y = b.y();
			int c = color();
			for (String l : lines) {
				x.c.text(l, b.x(), y, role(), c);
				y += LINE;
			}
		}

		@Override
		void renderRevealed(Ctx x, float local) {
			if (local >= words) {
				render(x);
				return;
			}
			int vis = Math.max(1, (int) Math.ceil(local));
			if (vis != shownWords) {
				shownWords = vis;
				int remaining = vis;
				partLine = Math.max(0, lines.size() - 1);
				settled = "";
				newest = "";
				newestX = 0;
				for (int li = 0; li < lines.size(); li++) {
					int n = ends[li].length;
					if (remaining <= n) {
						partLine = li;
						if (remaining > 0) {
							String l = lines.get(li);
							settled = l.substring(0, starts[li][remaining - 1]);
							newest = l.substring(starts[li][remaining - 1], ends[li][remaining - 1]);
							newestX = Typo.width(settled, role());
						}
						break;
					}
					remaining -= n;
				}
			}
			int c = color();
			int y = b.y();
			for (int li = 0; li < partLine; li++) {
				x.c.text(lines.get(li), b.x(), y, role(), c);
				y += LINE;
			}
			if (!settled.isEmpty()) x.c.text(settled, b.x(), y, role(), c);
			float fa = Motion.full() ? Math.max(0.2f, Math.min(1f, local - (vis - 1))) : 1f;
			x.c.text(newest, b.x() + newestX, y, role(), Argb.fade(c, fa));
		}
	}

	/** Drei pulsierende Punkte, solange gerechnet wird (Effects Off: ruhig). */
	private static final class DotsPart extends Part {
		@Override
		int naturalWidth(int max) {
			return 22;
		}

		@Override
		int heightFor(int w) {
			return 8;
		}

		@Override
		int units() {
			return 0;
		}

		@Override
		public void render(Ctx x) {
			double t = System.nanoTime() / 1e9;
			for (int i = 0; i < 3; i++) {
				float a = 0.6f, dy = 0f;
				if (!Motion.off()) {
					double ph = Math.sin((t * 1.4 - i * 0.18) * Math.PI * 2);
					a = 0.3f + 0.7f * (float) (0.5 + 0.5 * ph);
					if (Motion.full()) dy = (float) (-1.5 * Math.max(0, ph));
				}
				x.c.round(b.x() + 1 + i * 8, b.y() + 2 + dy, 4, 4, 2f, Argb.fade(Palette.text2(), a));
			}
		}
	}

	/** Tabelle als ruhige Karte. */
	private static final class CardPart extends Part {
		private final TableCard card;

		CardPart(TableCard card) {
			this.card = add(card);
		}

		@Override
		int heightFor(int w) {
			return card.heightFor(w);
		}

		@Override
		int units() {
			return 6;
		}

		@Override
		protected void layout() {
			card.bounds(b);
		}
	}

	/** Balken mit Beschriftung. */
	private static final class ProgressPart extends Part {
		private final String label;
		private final ProgressBar bar;

		ProgressPart(String label, float v) {
			this.label = label;
			this.bar = add(new ProgressBar(v));
		}

		@Override
		int heightFor(int w) {
			return LINE + ProgressBar.H + 1;
		}

		@Override
		int units() {
			return 2;
		}

		@Override
		protected void layout() {
			bar.bounds(new Rect(b.x(), b.y() + LINE, b.w(), ProgressBar.H));
		}

		@Override
		public void render(Ctx x) {
			x.c.text(Typo.fit(label, b.w(), Typo.Role.MUTED), b.x(), b.y(), Typo.Role.MUTED, Palette.text2());
			renderChildren(x);
		}
	}

	/** Pillen (Knöpfe, Verweise) im Fluss, umbrechend. */
	private static final class ButtonsPart extends Part {
		private final List<Widget> items;

		ButtonsPart(List<Widget> items) {
			this.items = items;
			for (Widget w : items) add(w);
		}

		private static int itemW(Widget w, int max) {
			return Math.min(max, w.preferredWidth());
		}

		@Override
		int heightFor(int w) {
			int x = 0, rows = items.isEmpty() ? 0 : 1;
			for (Widget it : items) {
				int iw = itemW(it, w);
				if (x > 0 && x + iw > w) {
					rows++;
					x = 0;
				}
				x += iw + 4;
			}
			return rows * (Ui.PILL_H + 4) - 4;
		}

		@Override
		protected void layout() {
			int x = b.x(), y = b.y();
			for (Widget it : items) {
				int iw = itemW(it, b.w());
				if (x > b.x() && x + iw > b.right()) {
					x = b.x();
					y += Ui.PILL_H + 4;
				}
				int ih = it instanceof Link ? it.preferredHeight() : Ui.PILL_H;
				it.bounds(new Rect(x, y + (Ui.PILL_H - ih) / 2, iw, ih));
				x += iw + (it instanceof Link ? 6 : 4);
			}
		}
	}

	/** Shard-Chips mit Symbol als Pillen, anklickbar (führen zur Shard-Seite). */
	private final class ChipsPart extends Part {
		final List<ShardChip> chips = new ArrayList<>();

		ChipsPart(List<String> ids) {
			ShardData d = ShardDb.get();
			for (String id : ids) {
				Shard s = d == null ? null : d.byId(id);
				if (s != null) chips.add(add(new ShardChip(s)));
			}
		}

		@Override
		int heightFor(int w) {
			int x = 0, rows = chips.isEmpty() ? 0 : 1;
			for (ShardChip c : chips) {
				int cw = Math.min(w, c.preferredWidth());
				if (x > 0 && x + cw > w) {
					rows++;
					x = 0;
				}
				x += cw + 4;
			}
			return rows * (Ui.PILL_H + 4) - 4;
		}

		@Override
		protected void layout() {
			int x = b.x(), y = b.y();
			for (ShardChip c : chips) {
				int cw = Math.min(b.w(), c.preferredWidth());
				if (x > b.x() && x + cw > b.right()) {
					x = b.x();
					y += Ui.PILL_H + 4;
				}
				c.bounds(new Rect(x, y, cw, Ui.PILL_H));
				x += cw + 4;
			}
		}
	}

	private final class ShardChip extends Pressable {
		private final Shard s;
		private final int w;
		private String shown;

		ShardChip(Shard s) {
			this.s = s;
			this.w = Typo.width(s.name(), Typo.Role.BODY) + 28;
			this.shown = s.name();
			tooltip = s.attributeName();
			onClick(() -> nav.openShard(s.id()));
		}

		@Override
		public int preferredWidth() {
			return w;
		}

		@Override
		protected void layout() {
			shown = Typo.fit(s.name(), b.w() - 26, Typo.Role.BODY);
		}

		@Override
		public void render(Ctx x) {
			float hot = hoverT(x);
			x.c.round(b, b.h() / 2f, Argb.mix(Palette.control(), Argb.mix(Palette.control(), Palette.text1(), 0.1f), hot));
			ShardIcon.draw(x, s, new Rect(b.x() + 3, b.y() + (b.h() - 14) / 2, 14, 14));
			x.c.text(shown, b.x() + 21, b.y() + (b.h() - Typo.capHeight(Typo.Role.BODY)) / 2, Typo.Role.BODY, Palette.text1());
		}
	}

	/** Vorschau einer Änderung als Karte: Beschreibung (umbrochen) und "Apply" (danach "Undo"). */
	private final class PreviewPart extends Part {
		private final Entry e;
		private final Button apply = new Button("Apply", Button.Style.FILLED).pill();
		private final Button undo = new Button("Undo", Button.Style.PLAIN).pill();
		private List<String> lines = List.of();
		private int measuredFor = -1;
		private String state = "";

		PreviewPart(Entry e) {
			this.e = e;
			apply.onClick(() -> AssistantPanel.this.apply(e));
			undo.onClick(AssistantPanel.this::undo);
			if (!e.applied && !e.dropped) add(apply);
			else if (e.applied && !e.undone && undoEntry == e) add(undo);
			if (e.applied || e.dropped) {
				Lang rl = e.reply.lang() == null ? Lang.EN : e.reply.lang();
				state = Texts.t(rl, e.dropped ? "dropped" : e.undone ? "undone" : "applied");
			}
		}

		private void measure(int w) {
			if (w == measuredFor) return;
			measuredFor = w;
			lines = Typo.wrapLines(e.reply.pending().description(), w - 12, Typo.Role.BODY);
		}

		@Override
		int heightFor(int w) {
			measure(w);
			return 6 + Math.max(1, lines.size()) * LINE - 2 + 6 + Ui.PILL_H + 6;
		}

		@Override
		protected void layout() {
			measure(b.w());
			int by = b.bottom() - 6 - Ui.PILL_H;
			apply.bounds(new Rect(b.x() + 6, by, Math.min(b.w() - 12, apply.preferredWidth()), Ui.PILL_H));
			undo.bounds(new Rect(b.x() + 6, by, Math.min(b.w() - 12, undo.preferredWidth()), Ui.PILL_H));
		}

		@Override
		public void render(Ctx x) {
			x.c.round(b, Ui.R_CONTROL + 2, Palette.hover());
			x.c.outline(b, Ui.R_CONTROL + 2, x.c.hair(), Argb.fade(Palette.accent(), 0.45f));
			int y = b.y() + 6;
			for (String l : lines) {
				x.c.text(l, b.x() + 6, y, Typo.Role.BODY, Palette.text1());
				y += LINE;
			}
			if (!state.isEmpty()) {
				int sx = children.contains(undo) ? undo.bounds().right() + 8 : b.x() + 6;
				x.c.text(state, sx, b.bottom() - 6 - Ui.PILL_H + (Ui.PILL_H - Typo.capHeight(Typo.Role.MUTED)) / 2, Typo.Role.MUTED, Palette.text2());
			}
			renderChildren(x);
		}
	}
}
