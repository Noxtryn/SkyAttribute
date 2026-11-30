package dev.skyattribute.config;

import java.io.InputStream;
import java.util.Properties;

/**
 * Adresse der SkyAttribute Cloud. Sie kommt beim Bauen in die Jar ({@code gradlew build -PcloudUrl=https://…}, Datei
 * {@code assets/skyattribute/cloud.properties}) und steht in keiner Einstellung und in keinem Text der Oberfläche. Leer = den
 * Cloud-Weg gibt es nicht. Nur für Entwickler: die Start-Eigenschaft {@code -Dskyattribute.cloudUrl=…} nimmt eine andere
 * Adresse (Testdienst), ohne neu zu bauen.
 */
public final class CloudConfig {
	public static final String DEV_PROPERTY = "skyattribute.cloudUrl";
	private static final String RESOURCE = "/assets/skyattribute/cloud.properties";
	private static volatile String builtIn;

	private CloudConfig() {}

	/** Adresse oder "" (kein Cloud-Weg). */
	public static String url() {
		String dev = System.getProperty(DEV_PROPERTY);
		if (dev != null && !dev.isBlank()) return clean(dev);
		return builtIn();
	}

	public static boolean available() {
		return !url().isEmpty();
	}

	/** Läuft gerade eine Entwickler-Adresse (Start-Eigenschaft)? */
	public static boolean devOverride() {
		String dev = System.getProperty(DEV_PROPERTY);
		return dev != null && !dev.isBlank();
	}

	static String builtIn() {
		String b = builtIn;
		if (b != null) return b;
		String v = "";
		try (InputStream in = CloudConfig.class.getResourceAsStream(RESOURCE)) {
			if (in != null) {
				Properties p = new Properties();
				p.load(in);
				v = clean(p.getProperty("url", ""));
			}
		} catch (Exception e) {
			v = "";
		}
		builtIn = v;
		return v;
	}

	/** Nur https (oder http auf diesem Rechner für Tests); sonst gilt die Adresse als leer. */
	static String clean(String s) {
		String u = s == null ? "" : s.trim();
		while (u.endsWith("/")) u = u.substring(0, u.length() - 1);
		if (u.startsWith("https://")) return u;
		if (u.startsWith("http://127.0.0.1:") || u.startsWith("http://localhost:")) return u;
		return "";
	}
}
