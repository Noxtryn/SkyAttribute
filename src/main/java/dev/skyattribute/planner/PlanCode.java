package dev.skyattribute.planner;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.zip.DataFormatException;
import java.util.zip.Deflater;
import java.util.zip.Inflater;

/**
 * Plan teilen: ein Profil als kurzer Text "SKA1:" + Base64url(deflate(JSON)). Kennung "SKA" und Version 1; beim Lesen
 * wird beides geprüft, kaputte Codes werden sauber abgelehnt ({@link BadCode}). Ohne Minecraft.
 */
public final class PlanCode {
	public static final String PREFIX = "SKA";
	public static final int VERSION = 1;
	private static final int MAX_JSON = 256 * 1024;

	/** Ungültiger Code, mit verständlicher Nachricht. */
	public static final class BadCode extends Exception {
		public BadCode(String msg) {
			super(msg);
		}
	}

	private PlanCode() {}

	public static String encode(PlanProfile p) {
		byte[] json = p.toJson().getBytes(StandardCharsets.UTF_8);
		Deflater d = new Deflater(Deflater.BEST_COMPRESSION);
		d.setInput(json);
		d.finish();
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		byte[] buf = new byte[4096];
		while (!d.finished()) out.write(buf, 0, d.deflate(buf));
		d.end();
		return PREFIX + VERSION + ":" + Base64.getUrlEncoder().withoutPadding().encodeToString(out.toByteArray());
	}

	public static PlanProfile decode(String code) throws BadCode {
		if (code == null) throw new BadCode("No code.");
		String c = code.trim();
		if (!c.startsWith(PREFIX)) throw new BadCode("This is not a SkyAttribute plan code.");
		int colon = c.indexOf(':');
		if (colon < 0) throw new BadCode("The code is incomplete.");
		int version;
		try {
			version = Integer.parseInt(c.substring(PREFIX.length(), colon));
		} catch (NumberFormatException e) {
			throw new BadCode("The code has no version.");
		}
		if (version != VERSION) throw new BadCode("This code is from a newer version of SkyAttribute (" + version + ").");
		byte[] raw;
		try {
			raw = Base64.getUrlDecoder().decode(c.substring(colon + 1));
		} catch (IllegalArgumentException e) {
			throw new BadCode("The code is damaged (not readable).");
		}
		Inflater inf = new Inflater();
		inf.setInput(raw);
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		byte[] buf = new byte[4096];
		try {
			while (!inf.finished()) {
				int n = inf.inflate(buf);
				if (n == 0 && (inf.needsInput() || inf.needsDictionary())) throw new BadCode("The code is damaged (cut off).");
				out.write(buf, 0, n);
				if (out.size() > MAX_JSON) throw new BadCode("The code is too large.");
			}
		} catch (DataFormatException e) {
			throw new BadCode("The code is damaged.");
		} finally {
			inf.end();
		}
		try {
			PlanProfile p = PlanProfile.fromJson(out.toString(StandardCharsets.UTF_8));
			if (p.name == null || p.name.isBlank()) p.name = "Imported plan";
			return p;
		} catch (RuntimeException e) {
			throw new BadCode("The code does not contain a valid plan.");
		}
	}
}
