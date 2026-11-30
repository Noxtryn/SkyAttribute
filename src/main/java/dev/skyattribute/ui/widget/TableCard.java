package dev.skyattribute.ui.widget;

import dev.skyattribute.ui.Palette;
import dev.skyattribute.ui.Typo;
import dev.skyattribute.ui.Ui;

import java.util.ArrayList;
import java.util.List;

/**
 * Tabelle als ruhige Karte (Antworten der KI, Phase 16): Zellen brechen um statt gekürzt zu werden. Passen die Spalten nicht
 * nebeneinander (vier und mehr, oder eine Spalte würde zu schmal), wird jede Zeile ein Listeneintrag: die erste Zelle als Titel,
 * die übrigen als "Kopf: Wert · …" darunter. Umbruch und Spalten nur beim Messen (Breite geändert), nie pro Frame.
 */
public class TableCard extends Widget {
	private static final int PAD = 5, GAP = 8, MIN_COL = 34, ROW_GAP = 3;
	private static final int LINE = 11;

	private final List<String> header;
	private final List<List<String>> rows;

	private int measuredFor = -1, height;
	private boolean list;
	private int[] xs = new int[0];
	/** Je Zeile (im Tabellen-Modus der Kopf zuerst) je Spalte die umbrochenen Zeilen; im Listen-Modus [Titel, Details]. */
	private final List<List<List<String>>> cells = new ArrayList<>();
	private final List<Integer> rowTop = new ArrayList<>(), rowH = new ArrayList<>();
	private boolean headerRow;

	public TableCard(List<String> header, List<List<String>> rows) {
		this.header = List.copyOf(header);
		this.rows = rows.stream().map(List::copyOf).toList();
	}

	/** Liste statt Tabelle? (nach dem Messen; für Tests und den Selbsttest) */
	public boolean listMode() {
		return list;
	}

	public int heightFor(int w) {
		measure(w);
		return height;
	}

	@Override
	protected void layout() {
		measure(b.w());
	}

	private static String cell(List<String> r, int i) {
		return i < r.size() && r.get(i) != null ? r.get(i) : "";
	}

	private static List<String> wrap(String s, int w, Typo.Role role) {
		if (s == null || s.isBlank()) return List.of("");
		List<String> l = Typo.wrapLines(s, Math.max(10, w), role);
		return l.isEmpty() ? List.of("") : l;
	}

	private void measure(int w) {
		if (w == measuredFor || w <= 0) return;
		measuredFor = w;
		cells.clear();
		rowTop.clear();
		rowH.clear();
		int cols = Math.max(1, header.size());
		int avail = w - 2 * PAD;
		headerRow = header.stream().anyMatch(h -> h != null && !h.isBlank());
		int[] nat = new int[cols];
		for (int i = 0; i < cols; i++) nat[i] = Typo.width(cell(header, i), Typo.Role.MUTED);
		for (List<String> r : rows) for (int i = 0; i < cols; i++) nat[i] = Math.max(nat[i], Typo.width(cell(r, i), Typo.Role.BODY));
		int[] cw = new int[cols];
		list = cols >= 4;
		if (!list && cols > 1) {
			int inner = avail - GAP * (cols - 1);
			int need = 0;
			for (int n : nat) need += n;
			if (need <= inner) {
				System.arraycopy(nat, 0, cw, 0, cols);
				cw[cols - 1] += inner - need;
			} else {
				// schmale Spalten (Zahlen) behalten ihre Breite, die breiten teilen sich den Rest nach Inhalt
				int fair = inner / cols, fixed = 0, wideNat = 0;
				for (int n : nat) {
					if (n <= fair) fixed += n;
					else wideNat += n;
				}
				int rest = inner - fixed, used = 0, lastWide = -1;
				for (int i = 0; i < cols; i++) {
					if (nat[i] <= fair) cw[i] = nat[i];
					else {
						cw[i] = (int) ((long) rest * nat[i] / Math.max(1, wideNat));
						lastWide = i;
					}
					used += cw[i];
				}
				if (lastWide >= 0) cw[lastWide] += inner - used;
			}
			for (int c : cw) if (c < MIN_COL) list = true;
		} else if (!list) {
			cw[0] = avail;
		}
		int y = PAD;
		if (list) {
			for (List<String> r : rows) {
				StringBuilder d = new StringBuilder();
				for (int i = 1; i < cols; i++) {
					String v = cell(r, i);
					if (v.isBlank()) continue;
					if (!d.isEmpty()) d.append(" · ");
					String h = cell(header, i);
					d.append(h.isBlank() ? v : h + ": " + v);
				}
				List<List<String>> row = new ArrayList<>();
				row.add(wrap(cell(r, 0), avail, Typo.Role.BODY));
				row.add(d.isEmpty() ? List.of() : wrap(d.toString(), avail, Typo.Role.MUTED));
				int lines = row.get(0).size() + row.get(1).size();
				cells.add(row);
				rowTop.add(y);
				rowH.add(lines * LINE - 2);
				y += lines * LINE - 2 + ROW_GAP * 2 + 1;
			}
		} else {
			xs = new int[cols];
			for (int i = 1; i < cols; i++) xs[i] = xs[i - 1] + cw[i - 1] + GAP;
			List<List<String>> all = new ArrayList<>();
			if (headerRow) all.add(header);
			all.addAll(rows);
			for (int ri = 0; ri < all.size(); ri++) {
				boolean head = headerRow && ri == 0;
				List<List<String>> row = new ArrayList<>();
				int lines = 1;
				for (int i = 0; i < cols; i++) {
					List<String> c = wrap(cell(all.get(ri), i), cw[i], head ? Typo.Role.MUTED : Typo.Role.BODY);
					row.add(c);
					lines = Math.max(lines, c.size());
				}
				cells.add(row);
				rowTop.add(y);
				rowH.add(lines * LINE - 2);
				y += lines * LINE - 2 + ROW_GAP * 2 + 1;
			}
		}
		height = Math.max(LINE + 2 * PAD, y - ROW_GAP * 2 - 1 + PAD);
	}

	@Override
	public void render(Ctx x) {
		x.c.round(b, Ui.R_CONTROL, Palette.hover());
		int n = cells.size();
		for (int ri = 0; ri < n; ri++) {
			int top = b.y() + rowTop.get(ri);
			if (ri > 0) x.c.hline(b.x() + PAD, top - ROW_GAP - 1, b.w() - 2 * PAD, Palette.line());
			List<List<String>> row = cells.get(ri);
			if (list) {
				int y = top;
				for (String l : row.get(0)) {
					x.c.text(l, b.x() + PAD, y, Typo.Role.BODY, Palette.text1());
					y += LINE;
				}
				for (String l : row.get(1)) {
					x.c.text(l, b.x() + PAD, y, Typo.Role.MUTED, Palette.text2());
					y += LINE;
				}
				continue;
			}
			boolean head = headerRow && ri == 0;
			for (int c = 0; c < row.size() && c < xs.length; c++) {
				int y = top;
				for (String l : row.get(c)) {
					x.c.text(l, b.x() + PAD + xs[c], y, head ? Typo.Role.MUTED : Typo.Role.BODY, head ? Palette.text2() : Palette.text1());
					y += LINE;
				}
			}
		}
	}
}
