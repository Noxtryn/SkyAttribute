import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.Arrays;

/**
 * Kontaktbögen aus den Selbsttest-Screenshots (nur für die Auswertung, nicht in der Jar):
 * java tools/ContactSheet.java &lt;selftest-ordner&gt; [proBogen=4]
 * Legt sheet-01.png … in &lt;ordner&gt;/sheets an: je 2×2 Bilder in halber Größe mit Nummer.
 */
public class ContactSheet {
	public static void main(String[] args) throws Exception {
		File dir = new File(args[0]);
		int per = args.length > 1 ? Integer.parseInt(args[1]) : 4;
		File[] shots = dir.listFiles((d, n) -> n.matches("\\d+\\.png"));
		Arrays.sort(shots);
		File out = new File(dir, "sheets");
		out.mkdirs();
		int cols = 2;
		for (int s = 0; s * per < shots.length; s++) {
			BufferedImage first = ImageIO.read(shots[s * per]);
			int w = first.getWidth() / 2, h = first.getHeight() / 2;
			int rows = (per + cols - 1) / cols;
			BufferedImage sheet = new BufferedImage(cols * w + (cols - 1) * 4, rows * h + (rows - 1) * 4, BufferedImage.TYPE_INT_RGB);
			Graphics2D g = sheet.createGraphics();
			g.setColor(Color.MAGENTA);
			g.fillRect(0, 0, sheet.getWidth(), sheet.getHeight());
			g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
			for (int i = 0; i < per && s * per + i < shots.length; i++) {
				BufferedImage img = ImageIO.read(shots[s * per + i]);
				int x = (i % cols) * (w + 4), y = (i / cols) * (h + 4);
				g.drawImage(img, x, y, w, h, null);
				g.setColor(new Color(0, 0, 0, 180));
				g.fillRect(x, y + h - 22, 48, 22);
				g.setColor(Color.YELLOW);
				g.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 16));
				g.drawString(shots[s * per + i].getName().replace(".png", ""), x + 6, y + h - 6);
			}
			g.dispose();
			ImageIO.write(sheet, "png", new File(out, String.format("sheet-%02d.png", s + 1)));
		}
		System.out.println("sheets: " + out);
	}
}
