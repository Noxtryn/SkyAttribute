package dev.skyattribute.ui;

import java.util.ArrayList;
import java.util.List;

/**
 * Eigene einfarbige Symbole als Pixel-Raster (9 x 9). Jede Zeile wird einmal in Läufe zerlegt, gezeichnet wird ein
 * Symbol als wenige Rechtecke im selben Batch wie die Flächen (kein eigenes GUI-Element), tönbar in jeder Farbe.
 */
public final class Icon {
	public final int w, h;
	/** Läufe als (Zeile, von, bis) hintereinander. */
	final int[] runs;

	private Icon(String... rows) {
		h = rows.length;
		int width = 0;
		List<Integer> r = new ArrayList<>();
		for (int y = 0; y < rows.length; y++) {
			String row = rows[y];
			width = Math.max(width, row.length());
			int x = 0;
			while (x < row.length()) {
				if (row.charAt(x) != '#') {
					x++;
					continue;
				}
				int start = x;
				while (x < row.length() && row.charAt(x) == '#') x++;
				r.add(y);
				r.add(start);
				r.add(x);
			}
		}
		w = width;
		runs = r.stream().mapToInt(Integer::intValue).toArray();
	}

	public static final Icon HOME = new Icon(
			"....#....",
			"...###...",
			"..#####..",
			".#######.",
			"#########",
			".##...##.",
			".##...##.",
			".##.#.##.",
			".#######.");
	public static final Icon SHARD = new Icon(
			"..#####..",
			".#.#.#.#.",
			"#########",
			".#.....#.",
			"..#...#..",
			"...#.#...",
			"....#....",
			".........",
			".........");
	public static final Icon BOX = new Icon(
			".........",
			"#########",
			"#.......#",
			"#########",
			".#.....#.",
			".#.###.#.",
			".#.....#.",
			".#######.",
			".........");
	public static final Icon TARGET = new Icon(
			"..#####..",
			".#.....#.",
			"#..###..#",
			"#.#...#.#",
			"#.#.#.#.#",
			"#.#...#.#",
			"#..###..#",
			".#.....#.",
			"..#####..");
	public static final Icon FUSION = new Icon(
			"###...###",
			"#.#...#.#",
			"###...###",
			".#.....#.",
			"..#...#..",
			"...###...",
			"...#.#...",
			"...###...",
			".........");
	public static final Icon HUD = new Icon(
			"#########",
			"#.......#",
			"#.###...#",
			"#.......#",
			"#.....###",
			"#.....#.#",
			"#.....###",
			"#.......#",
			"#########");
	public static final Icon TOOLS = new Icon(
			"......##.",
			".....#..#",
			".....#.#.",
			"....###..",
			"...###...",
			"..###....",
			".###.....",
			"###......",
			".#.......");
	public static final Icon GEAR = new Icon(
			"...#.#...",
			".#.###.#.",
			"..#####..",
			"###...###",
			".##...##.",
			"###...###",
			"..#####..",
			".#.###.#.",
			"...#.#...");
	public static final Icon SEARCH = new Icon(
			".####....",
			"#....#...",
			"#....#...",
			"#....#...",
			".####....",
			".....#...",
			"......#..",
			".......#.",
			"........#");
	public static final Icon CHECK = new Icon(
			".........",
			"........#",
			".......##",
			"......##.",
			"#....##..",
			"##..##...",
			".####....",
			"..##.....",
			".........");
	/** Anhalten (gefülltes Quadrat). */
	public static final Icon STOP = new Icon(
			".........",
			".........",
			"..#####..",
			"..#####..",
			"..#####..",
			"..#####..",
			"..#####..",
			".........",
			".........");
	public static final Icon CROSS = new Icon(
			".........",
			".#.....#.",
			"..#...#..",
			"...#.#...",
			"....#....",
			"...#.#...",
			"..#...#..",
			".#.....#.",
			".........");
	public static final Icon INFO = new Icon(
			"..#####..",
			".#.....#.",
			"#...#...#",
			"#.......#",
			"#...#...#",
			"#...#...#",
			"#...#...#",
			".#.....#.",
			"..#####..");
	public static final Icon WARNING = new Icon(
			"....#....",
			"...#.#...",
			"...#.#...",
			"..#.#.#..",
			"..#.#.#..",
			".#.....#.",
			".#..#..#.",
			"#.......#",
			"#########");
	public static final Icon ERROR = new Icon(
			"..#####..",
			".#######.",
			"####.####",
			"####.####",
			"####.####",
			"#########",
			"####.####",
			".#######.",
			"..#####..");
	public static final Icon CHEVRON_RIGHT = new Icon(
			".........",
			"..#......",
			"...#.....",
			"....#....",
			".....#...",
			"....#....",
			"...#.....",
			"..#......",
			".........");
	public static final Icon CHEVRON_LEFT = new Icon(
			".........",
			"......#..",
			".....#...",
			"....#....",
			"...#.....",
			"....#....",
			".....#...",
			"......#..",
			".........");
	public static final Icon CHEVRON_DOWN = new Icon(
			".........",
			".........",
			".#.....#.",
			"..#...#..",
			"...#.#...",
			"....#....",
			".........",
			".........",
			".........");
	public static final Icon PLUS = new Icon(
			".........",
			"....#....",
			"....#....",
			"....#....",
			".#######.",
			"....#....",
			"....#....",
			"....#....",
			".........");
	public static final Icon MINUS = new Icon(
			".........",
			".........",
			".........",
			".........",
			".#######.",
			".........",
			".........",
			".........",
			".........");
	public static final Icon USER = new Icon(
			"...###...",
			"..#####..",
			"..#####..",
			"..#####..",
			"...###...",
			".........",
			".#######.",
			"#########",
			"#########");
	public static final Icon CHAT = new Icon(
			".#######.",
			"#########",
			"##.#.#.##",
			"#########",
			".#######.",
			"...##....",
			"..##.....",
			".##......",
			".........");
	public static final Icon SPARK = new Icon(
			"....#....",
			"....#....",
			"...###...",
			"#########",
			"...###...",
			"....#....",
			"....#..#.",
			"......###",
			".......#.");
	public static final Icon PANEL_LEFT = new Icon(
			"#########",
			"#..#....#",
			"#..#....#",
			"#..#....#",
			"#..#....#",
			"#..#....#",
			"#..#....#",
			"#..#....#",
			"#########");
	public static final Icon PANEL_RIGHT = new Icon(
			"#########",
			"#....#..#",
			"#....#..#",
			"#....#..#",
			"#....#..#",
			"#....#..#",
			"#....#..#",
			"#....#..#",
			"#########");
	public static final Icon PALETTE = new Icon(
			"..#####..",
			".#.....#.",
			"#.##.##.#",
			"#.##.##.#",
			"#.......#",
			"#.##....#",
			"#.##..##.",
			".#...#...",
			"..###....");
	public static final Icon SLIDERS = new Icon(
			"..#......",
			"#####.###",
			"..#......",
			"......#..",
			"###.#####",
			"......#..",
			"...#.....",
			"#######.#",
			"...#.....");
	public static final Icon GRID = new Icon(
			"###.###.#",
			"###.###.#",
			"###.###.#",
			".........",
			"###.###.#",
			"###.###.#",
			"###.###.#",
			".........",
			"###.###.#");
	public static final Icon PIN = new Icon(
			"..#####..",
			".#######.",
			".##...##.",
			".##...##.",
			".#######.",
			"..#####..",
			"...###...",
			"....#....",
			"....#....");
	public static final Icon STAR = new Icon(
			"....#....",
			"....#....",
			"...###...",
			"#########",
			".#######.",
			"..#####..",
			"..##.##..",
			".##...##.",
			".#.....#.");
	public static final Icon LIST = new Icon(
			".........",
			"##.######",
			".........",
			".........",
			"##.######",
			".........",
			".........",
			"##.######",
			".........");
	public static final Icon EXTERNAL = new Icon(
			".....####",
			"......###",
			".....#.##",
			"####.#..#",
			"#..##....",
			"#........",
			"#.......#",
			"#.......#",
			"#########");
	public static final Icon STAR_OUTLINE = new Icon(
			"....#....",
			"....#....",
			"...#.#...",
			"###...###",
			".#.....#.",
			"..#...#..",
			"..#.#.#..",
			".#.#.#.#.",
			".##...##.");
	/** Neuer Chat: Sprechblase mit Plus. */
	public static final Icon NEW_CHAT = new Icon(
			".#######.",
			"#.......#",
			"#...#...#",
			"#..###..#",
			"#...#...#",
			"#.......#",
			".##.####.",
			"..##.....",
			"..#......");
	/** Senden im runden Knopf: Pfeil nach oben. */
	public static final Icon ARROW_UP = new Icon(
			"....#....",
			"...###...",
			"..#.#.#..",
			".#..#..#.",
			"....#....",
			"....#....",
			"....#....",
			"....#....",
			".........");
	public static final Icon CHEVRON_UP = new Icon(
			".........",
			".........",
			".........",
			"....#....",
			"...#.#...",
			"..#...#..",
			".#.....#.",
			".........",
			".........");
	public static final Icon SEND = new Icon(
			"#........",
			"###......",
			"#..##....",
			"#....##..",
			"#......##",
			"#....##..",
			"#..##....",
			"###......",
			"#........");
	/** Time and tasks: a clock. */
	public static final Icon CLOCK = new Icon(
			"..#####..",
			".#.....#.",
			"#...#...#",
			"#...#...#",
			"#...###.#",
			"#.......#",
			".#.....#.",
			"..#####..",
			".........");
	/** Copy: two sheets (redesign R4, the chat). */
	public static final Icon COPY = new Icon(
			"...######",
			"...#....#",
			"######..#",
			"#....#..#",
			"#....#..#",
			"#....####",
			"#....#...",
			"######...",
			".........");
	/** Wide view: two corners pointing out (redesign R4, the chat). */
	public static final Icon EXPAND = new Icon(
			"####.....",
			"##.......",
			"#.#......",
			"#..#.....",
			".........",
			".....#..#",
			"......#.#",
			".......##",
			".....####");
	/** Reset to the default (redesign R6): a round arrow. */
	public static final Icon RESET = new Icon(
			"..####...",
			".#....#..",
			"#......#.",
			"#.....###",
			"#......#.",
			"#........",
			".#....#..",
			"..####...",
			".........");
}
