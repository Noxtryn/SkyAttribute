import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Vorher-/Nachher-Bilder der Assistent-Spalte (Phase 16, nur für die Auswertung, nicht in der Jar):
 * java tools/BeforeAfter.java &lt;neuer-selftest-ordner&gt; &lt;alter-selftest-ordner&gt; [altSpalte=1152,128,400,724]
 * Liest im neuen report.txt die Stationen mit "before NN" und "col=x,y,w,h" (Lage der Spalte in Pixeln), schneidet die Spalte aus
 * dem alten Bild NN.png (dort an der festen Stelle des alten Laufs: 1600 x 900, Dashboard 752 x 402, Stufe 2) und aus dem neuen
 * aus und legt beide nebeneinander: &lt;neu&gt;/before-after/NN.png, dazu Übersichten sheet-1.png … (je sechs Paare, halbe Größe).
 */
public class BeforeAfter {
	private static final Pattern LINE = Pattern.compile("^(\\d+)\\s+(.+?)\\s+\\d+\\s+[\\d.]+\\s+[\\d.]+\\s.*?(\\d+\\.png).*?before (\\S+?); col=(\\d+),(\\d+),(\\d+),(\\d+)");

	record Pair(int n, String name, String shot, String before, int[] col) {}

	public static void main(String[] args) throws Exception {
		File neu = new File(args[0]), alt = new File(args[1]);
		int[] oldCol = parse(args.length > 2 ? args[2] : "1152,128,400,724");
		List<Pair> pairs = new ArrayList<>();
		for (String l : Files.readAllLines(new File(neu, "report.txt").toPath(), StandardCharsets.UTF_8)) {
			Matcher m = LINE.matcher(l);
			if (!m.find()) continue;
			pairs.add(new Pair(Integer.parseInt(m.group(1)), m.group(2).trim(), m.group(3), m.group(4),
					new int[] {Integer.parseInt(m.group(5)), Integer.parseInt(m.group(6)), Integer.parseInt(m.group(7)), Integer.parseInt(m.group(8))}));
		}
		File out = new File(neu, "before-after");
		out.mkdirs();
		List<BufferedImage> made = new ArrayList<>();
		for (Pair p : pairs) {
			BufferedImage now = crop(ImageIO.read(new File(neu, p.shot())), p.col());
			File oldFile = p.before().equals("-") ? null : new File(alt, String.format("%02d.png", Integer.parseInt(p.before())));
			BufferedImage was = oldFile != null && oldFile.isFile() ? crop(ImageIO.read(oldFile), oldCol) : null;
			BufferedImage img = compose(p, was, now, alt.getName());
			ImageIO.write(img, "png", new File(out, String.format("%02d.png", p.n())));
			made.add(img);
			System.out.println(p.n() + " " + p.name() + " <- " + (was == null ? "(no old image)" : alt.getName() + "/" + p.before()));
		}
		for (int s = 0; s * 6 < made.size(); s++) sheet(made.subList(s * 6, Math.min(made.size(), s * 6 + 6)), new File(out, "sheet-" + (s + 1) + ".png"));
		System.out.println(made.size() + " pairs in " + out);
	}

	private static int[] parse(String s) {
		String[] p = s.split(",");
		return new int[] {Integer.parseInt(p[0].trim()), Integer.parseInt(p[1].trim()), Integer.parseInt(p[2].trim()), Integer.parseInt(p[3].trim())};
	}

	private static BufferedImage crop(BufferedImage img, int[] r) {
		int x = Math.max(0, r[0]), y = Math.max(0, r[1]);
		int w = Math.min(img.getWidth() - x, r[2]), h = Math.min(img.getHeight() - y, r[3]);
		return img.getSubimage(x, y, w, h);
	}

	private static BufferedImage compose(Pair p, BufferedImage was, BufferedImage now, String oldRun) {
		int gap = 16, top = 34, pad = 8;
		int cw = Math.max(now.getWidth(), was == null ? now.getWidth() : was.getWidth());
		int ch = Math.max(now.getHeight(), was == null ? now.getHeight() : was.getHeight());
		BufferedImage img = new BufferedImage(pad * 2 + cw * 2 + gap, top + ch + 24 + pad, BufferedImage.TYPE_INT_RGB);
		Graphics2D g = img.createGraphics();
		g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
		g.setColor(new Color(24, 26, 31));
		g.fillRect(0, 0, img.getWidth(), img.getHeight());
		g.setColor(Color.WHITE);
		g.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 16));
		g.drawString(p.n() + "  " + p.name(), pad, 22);
		g.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 14));
		int y = top;
		if (was != null) g.drawImage(was, pad, y, null);
		else {
			g.setColor(new Color(60, 62, 70));
			g.fillRect(pad, y, cw, ch);
			g.setColor(new Color(170, 170, 180));
			g.drawString("(kein altes Bild: neuer Zustand)", pad + 16, y + ch / 2);
		}
		g.drawImage(now, pad + cw + gap, y, null);
		g.setColor(new Color(170, 175, 185));
		g.drawString("vorher" + (was == null ? "" : " (" + oldRun + "/" + p.before() + ".png)"), pad, top + ch + 18);
		g.setColor(new Color(120, 220, 235));
		g.drawString("nachher (" + p.shot() + ")", pad + cw + gap, top + ch + 18);
		g.dispose();
		return img;
	}

	private static void sheet(List<BufferedImage> imgs, File f) throws Exception {
		int cols = 3, w = 0, h = 0;
		for (BufferedImage i : imgs) {
			w = Math.max(w, i.getWidth() / 2);
			h = Math.max(h, i.getHeight() / 2);
		}
		int rows = (imgs.size() + cols - 1) / cols;
		BufferedImage s = new BufferedImage(cols * w + (cols - 1) * 6, rows * h + (rows - 1) * 6, BufferedImage.TYPE_INT_RGB);
		Graphics2D g = s.createGraphics();
		g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
		g.setColor(new Color(10, 10, 12));
		g.fillRect(0, 0, s.getWidth(), s.getHeight());
		for (int i = 0; i < imgs.size(); i++) {
			BufferedImage im = imgs.get(i);
			g.drawImage(im, (i % cols) * (w + 6), (i / cols) * (h + 6), im.getWidth() / 2, im.getHeight() / 2, null);
		}
		g.dispose();
		ImageIO.write(s, "png", f);
	}
}
