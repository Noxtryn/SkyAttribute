package dev.skyattribute.gui.hud;

import dev.skyattribute.data.Shard;
import dev.skyattribute.data.ShardData;
import dev.skyattribute.hud.HudBuilder;
import dev.skyattribute.hunt.HuntHud;
import dev.skyattribute.hud.HudOptions;
import dev.skyattribute.ui.Argb;
import dev.skyattribute.ui.Icon;
import dev.skyattribute.ui.Motion;
import dev.skyattribute.ui.Palette;
import dev.skyattribute.ui.Rect;
import dev.skyattribute.ui.Typo;
import dev.skyattribute.ui.widget.Ctx;
import dev.skyattribute.ui.widget.ShardIcon;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Die HUD-Karte in Entwurfs-Einheiten: Kopf (Region, Fortschritt des Plans), je Shard eine Zeile (kompakt) oder zwei
 * (ausführlich), "+3 more", Fuß ("Next: …", "Fuse …"). Layout und Texte nur in {@link #layout}, wenn sich die Ansicht
 * ändert; pro Frame nur die gleitenden Werte. Eine Hintergrund-Fläche (Canvas bündelt alle Flächen), darüber Text und Icons,
 * nie Unschärfe. Wird im Spiel, im Bearbeiten-Modus und als Vorschau auf der HUD-Seite benutzt.
 */
public final class HudCard {
	static final int PAD = 5, ICON = 9, HEAD = 12, ROW_C = 14, ROW_D = 23, LINE = 10, BAR = 2;
	private static final long GLINT_MILLIS = 700;

	/** Eine Zeile, fertig gekürzt; Breiten einmal hier gemessen statt pro Frame. */
	private record RowL(HudBuilder.Row row, Shard shard, String name, String count, String detail, String right, int y, int countW, int rightW) {}

	private final List<RowL> rows = new ArrayList<>();
	private final List<String> foot = new ArrayList<>();
	/** Farbe je Fußzeile: 0 = gedämpft ("Next: …", Fallen ohne volle), 1 = Akzent (Aktionen, volle Fallen), 2 = leiser (Sitzung). */
	private final List<Integer> footKind = new ArrayList<>();
	private final Map<String, Object> keys = new HashMap<>();
	private String head = "", pct = "", more = "";
	/** Oberste Zeile: Führung ("↗ Glacite Walker · 36 m") oder im Einfach-Modus die nächste Handlung ("Catch 12 Verdant"). */
	private String top = "", topShown = "";

	/** Neue oberste Zeile; true, wenn sich etwas ändert (dann neu anordnen). */
	public boolean top(String t) {
		String n = t == null ? "" : t;
		if (n.equals(top)) return false;
		top = n;
		return true;
	}
	private int w, h, pctW;
	private HudBuilder.View view;

	public int width() {
		return w;
	}

	public int height() {
		return h;
	}

	public boolean empty() {
		return view == null || view.empty();
	}

	/** Texte kürzen und Zeilen anordnen (nur bei neuer Ansicht/Einstellung). */
	public void layout(HudBuilder.View v, HudOptions o, ShardData d) {
		layout(v, o, d, HuntHud.EMPTY);
	}

	/** Wie oben, mit den Zeilen der Jäger-Werkzeuge (Fallen dieser Insel, Sitzung) unter den Shard-Zeilen. */
	public void layout(HudBuilder.View v, HudOptions o, ShardData d, HuntHud hh) {
		view = v;
		rows.clear();
		foot.clear();
		footKind.clear();
		boolean det = o.detailed();
		w = det ? 182 : 148;
		int inner = w - 2 * PAD;
		String region = v.region() != null ? v.region() : hh.region() != null ? hh.region() : "Unknown area";
		pct = v.empty() ? "" : v.planPercent() + " %";
		pctW = Typo.width(pct, Typo.Role.BODY);
		head = Typo.fit(region, inner - pctW - (pctW > 0 ? 6 : 0), Typo.Role.BODY);
		int y = PAD + HEAD;
		topShown = top.isEmpty() ? "" : Typo.fit(top, inner, Typo.Role.BODY);
		if (!topShown.isEmpty()) y += LINE + 3;
		for (HudBuilder.Row r : v.rows()) {
			Shard s = d == null ? null : d.byId(r.shardId());
			String count = r.done() ? "done" : r.have() + "/" + r.need();
			int countW = Typo.width(count, Typo.Role.BODY);
			int nameW = inner - ICON - 4 - countW - 4;
			String name = Typo.fit(r.name(), nameW, Typo.Role.BODY);
			String detail = "", right = "";
			int rightW = 0;
			if (det) {
				// rechts die gemessene Rate und die Restzeit, links Art und Ort mit dem Rest der Breite
				List<String> parts = new ArrayList<>();
				if (o.showRate() && r.measured() && r.rate() > 0) parts.add(HudBuilder.rate(r.rate()));
				// grob, solange die Rate geschätzt ist (nicht gemessen, nicht von Hand): "~11 min"
				boolean rough = !r.measured() && !dev.skyattribute.config.PlaystyleStore.get().customRates.containsKey(r.shardId());
				if (o.showTime() && r.secondsLeft() > 0) parts.add((rough ? "~" : "") + HudBuilder.time(r.secondsLeft()));
				right = String.join(" · ", parts);
				rightW = right.isEmpty() ? 0 : Typo.width(right, Typo.Role.MUTED);
				int rw = right.isEmpty() ? 0 : rightW + 6;
				if (o.showPlace() && !r.place().isEmpty()) detail = Typo.fit(r.place(), inner - ICON - 4 - rw, Typo.Role.MUTED);
				if (detail.isEmpty() && !right.isEmpty()) detail = " ";
			}
			rows.add(new RowL(r, s, name, count, detail, right, y, countW, rightW));
			keys.computeIfAbsent(r.shardId(), k -> new Object());
			y += det ? ROW_D : ROW_C;
		}
		if (v.more() > 0) {
			more = "+" + v.more() + " more";
			y += LINE;
		} else more = "";
		if (v.next() != null) {
			foot.add("Next: " + v.next());
			footKind.add(0);
		}
		for (String a : v.actions()) {
			foot.add(a + " now");
			footKind.add(1);
		}
		if (!hh.traps().isEmpty()) {
			foot.add(hh.traps());
			footKind.add(hh.trapsFull() ? 1 : 0);
		}
		if (o.detailed() && !hh.session().isEmpty()) {
			foot.add(hh.session());
			footKind.add(2);
		}
		for (int i = 0; i < foot.size(); i++) foot.set(i, Typo.fit(foot.get(i), inner, Typo.Role.MUTED));
		if (!foot.isEmpty()) y += 3 + foot.size() * LINE;
		h = y + PAD - (v.rows().isEmpty() && foot.isEmpty() ? 0 : 2);
	}

	/** Zeichnen bei (left, top). {@code opacity}: Deckkraft des Hintergrunds. */
	public void render(Ctx x, int left, int top, double opacity, long now) {
		if (view == null) return;
		Rect card = new Rect(left, top, w, h);
		int bg = Argb.fade(Palette.window() | 0xFF000000, (float) Math.max(0.2, Math.min(1, opacity)));
		x.c.round(card, 4, bg);
		x.c.outline(card, 4, x.c.hair(), Palette.line());
		int inner = w - 2 * PAD;
		x.c.text(head, left + PAD, top + PAD, Typo.Role.BODY, Palette.text1());
		if (!pct.isEmpty()) x.c.text(pct, left + w - PAD - pctW, top + PAD, Typo.Role.BODY, Palette.accentText());
		if (!rows.isEmpty() || !foot.isEmpty() || !topShown.isEmpty()) x.c.hline(left + PAD, top + PAD + HEAD - 3, inner, Palette.line());
		if (!topShown.isEmpty()) x.c.text(topShown, left + PAD, top + PAD + HEAD, Typo.Role.BODY, Palette.accentText());
		for (RowL r : rows) {
			int ry = top + r.y;
			float alpha = 1;
			long ds = HudState.doneSince(r.row.shardId());
			if (r.row.done() && ds > 0) {
				long age = now - ds;
				alpha = age > HudBuilder.DONE_SHOW_MILLIS - 800 ? Math.max(0, (HudBuilder.DONE_SHOW_MILLIS - age) / 800f) : 1;
			}
			if (alpha < 1) x.c.pushAlpha(alpha);
			if (r.shard != null) ShardIcon.draw(x, r.shard, new Rect(left + PAD, ry, ICON, ICON));
			int tx = left + PAD + ICON + 4;
			x.c.text(r.name, tx, ry + 1, Typo.Role.BODY, Palette.text1());
			int cw = r.countW;
			int done = Palette.Status.SUCCESS.color();
			if (r.row.done()) {
				x.c.icon(Icon.CHECK, left + w - PAD - cw - 11, ry, 1, done);
				x.c.text(r.count, left + w - PAD - cw, ry + 1, Typo.Role.BODY, done);
			} else {
				x.c.text(r.count, left + w - PAD - cw, ry + 1, Typo.Role.BODY, Palette.text2());
			}
			int by = ry + (r.detail.isEmpty() ? 10 : 20);
			if (!r.detail.isEmpty()) x.c.text(r.detail, tx, ry + 11, Typo.Role.MUTED, Palette.text3());
			if (!r.right.isEmpty()) x.c.text(r.right, left + w - PAD - r.rightW, ry + 11, Typo.Role.MUTED, Palette.text2());
			// Balken gleitet zum neuen Wert
			Object key = keys.get(r.row.shardId());
			float shown = x.motion.spring(key, r.row.have());
			float frac = Math.max(0, Math.min(1, shown / Math.max(1f, r.row.need())));
			int bw = w - PAD - tx;
			x.c.round(tx, by, bw, BAR, 1, Palette.control());
			int fill = r.row.done() ? done : Palette.accent();
			if (frac > 0) x.c.round(tx, by, Math.max(BAR, bw * frac), BAR, 1, fill);
			// Glanz bei Effects "Full": kurzer heller Streifen über den Balken
			long g = HudState.glintSince(r.row.shardId());
			if (Motion.full() && g > 0 && now - g < GLINT_MILLIS) {
				float t = (now - g) / (float) GLINT_MILLIS;
				float gx = tx + (bw * frac) * t;
				x.c.round(Math.max(tx, gx - 6), by - 1, 12, BAR + 2, 1, Argb.fade(0xFFFFFFFF, 0.6f * (1 - t)));
			}
			if (alpha < 1) x.c.popAlpha();
		}
		// unter der letzten Zeile weiter (ohne Zeilen direkt unter dem Kopf)
		RowL last = rows.isEmpty() ? null : rows.get(rows.size() - 1);
		int y = last == null ? top + PAD + HEAD + (topShown.isEmpty() ? 0 : LINE + 3) : top + last.y + (last.detail.isEmpty() ? ROW_C : ROW_D);
		if (!more.isEmpty()) {
			x.c.text(more, left + PAD + ICON + 4, y, Typo.Role.MUTED, Palette.text3());
			y += LINE;
		}
		if (!foot.isEmpty()) {
			if (!rows.isEmpty() || !more.isEmpty()) x.c.hline(left + PAD, y, inner, Palette.line());
			y += 3;
			for (int i = 0; i < foot.size(); i++) {
				int kind = footKind.get(i);
				x.c.text(foot.get(i), left + PAD, y, Typo.Role.MUTED, kind == 1 ? Palette.accentText() : kind == 2 ? Palette.text3() : Palette.text2());
				y += LINE;
			}
		}
	}

	/** Beispiel-Zeilen der Jäger-Werkzeuge (Fallen, Sitzung) für Vorschau und Bearbeiten-Modus. */
	public static HuntHud sampleHunt() {
		return new HuntHud("Galatea", "Traps 3/5 · 2 full", true, "Session 142 shards · 3 h 05 min · 46/h", "Empty trap #2");
	}

	/** Beispiel-Ansicht für Vorschau und Bearbeiten-Modus (wenn das Spiel noch nichts zu zeigen hat). */
	public static HudBuilder.View sample(ShardData d) {
		List<HudBuilder.Row> rows = new ArrayList<>();
		String[][] ex = {{"Hideonleaf", "60", "160", "Hunting · Moonglade Marsh"}, {"Phanpyre", "21", "46", "Hunting · Lasso"},
				{"Verdant", "540", "760", "Trap · Murkwater Depths"}, {"Coralot", "120", "240", "Trap · Murkwater Depths"},
				{"Salmon", "120", "120", "Trap · Murkwater Depths"}};
		for (String[] e : ex) {
			Shard s = d == null ? null : d.byName(e[0]);
			int have = Integer.parseInt(e[1]), need = Integer.parseInt(e[2]);
			rows.add(new HudBuilder.Row(s == null ? e[0] : s.id(), e[0], have, need, have / (double) need, e[3], 36, true,
					have >= need ? 0 : (long) ((need - have) / 36.0 * 3600), have >= need));
		}
		return new HudBuilder.View("Galatea", 42, rows, 2, null, List.of("Fuse 12 × Leatherback"), false, List.of());
	}
}
