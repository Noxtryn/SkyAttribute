import javax.imageio.ImageIO;
import java.awt.AlphaComposite;
import java.awt.Graphics2D;
import java.awt.Image;
import java.awt.RenderingHints;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;
import java.io.File;

/**
 * Erzeugt die Logo-Fassungen aus art/logo.png (Original bleibt außerhalb der Jar).
 * Aufruf aus dem Projektordner:   java tools/MakeLogo.java
 *   assets/skyattribute/icon.png               512 x 512, quadratisch (Mod-Icon)
 *   assets/skyattribute/textures/gui/logo_64.png   64 x 64, runde Ecken als Transparenz (Kopfzeile)
 *   assets/skyattribute/textures/gui/logo_128.png 128 x 128, runde Ecken (About)
 *   assets/skyattribute/textures/gui/logo_256.png 256 x 256, runde Ecken (groß bei hoher GUI-Skalierung, R5)
 * Verkleinert mit Flächenmittelung (kein Flimmern); die Rundung kostet so zur Laufzeit nichts.
 */
public class MakeLogo {
	public static void main(String[] args) throws Exception {
		BufferedImage src = ImageIO.read(new File("art/logo.png"));
		if (src == null) throw new IllegalStateException("art/logo.png not readable");
		String res = "src/main/resources/assets/skyattribute/";
		write(scale(src, 512, 0), res + "icon.png"); // 512 since redesign R5 (sharper in the mod list)
		write(scale(src, 64, 0.24f), res + "textures/gui/logo_64.png");
		write(scale(src, 128, 0.24f), res + "textures/gui/logo_128.png");
		write(scale(src, 256, 0.24f), res + "textures/gui/logo_256.png"); // redesign R5: large logos at high GUI scales
	}

	/** Verkleinern; {@code round} > 0: Ecken mit diesem Anteil der Kantenlänge abrunden (weiche Kante). */
	static BufferedImage scale(BufferedImage src, int size, float round) {
		Image scaled = src.getScaledInstance(size, size, Image.SCALE_AREA_AVERAGING);
		BufferedImage out = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB);
		Graphics2D g = out.createGraphics();
		g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
		if (round > 0) {
			float r = size * round * 2;
			g.fill(new RoundRectangle2D.Float(0, 0, size, size, r, r)); // Maske
			g.setComposite(AlphaComposite.SrcIn);
		}
		g.drawImage(scaled, 0, 0, null);
		g.dispose();
		return out;
	}

	static void write(BufferedImage img, String path) throws Exception {
		File f = new File(path);
		f.getParentFile().mkdirs();
		ImageIO.write(img, "png", f);
		System.out.println(path + " " + img.getWidth() + "x" + img.getHeight() + " " + f.length() + " bytes");
	}
}
