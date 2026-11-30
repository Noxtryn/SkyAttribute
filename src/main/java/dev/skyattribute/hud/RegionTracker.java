package dev.skyattribute.hud;

/**
 * Hält die Region beim Inselwechsel kurz fest, damit das HUD nicht flackert: Eine neue Region (auch "unbekannt") gilt erst,
 * wenn sie {@link #HOLD_MILLIS} lang gleich gemeldet wird. Ohne Minecraft, getestet.
 */
public final class RegionTracker {
	public static final long HOLD_MILLIS = 1500;
	private String stable;
	private String candidate;
	private long since;
	private int revision;

	/** Neue Meldung (null = unbekannt). Gibt die stabile Region zurück (null = unbekannt). */
	public String update(String raw, long now) {
		String r = raw == null ? "" : raw;
		String st = stable == null ? "" : stable;
		if (r.equals(st)) {
			candidate = null;
			return stable;
		}
		if (!r.equals(candidate)) {
			candidate = r;
			since = now;
		}
		if (now - since >= HOLD_MILLIS) {
			stable = r.isEmpty() ? null : r;
			candidate = null;
			revision++;
		}
		return stable;
	}

	public String region() {
		return stable;
	}

	/** Sofort setzen (z. B. /skyattribute demo region). */
	public void force(String r) {
		stable = r == null || r.isEmpty() ? null : r;
		candidate = null;
		revision++;
	}

	/** Zählt jeden Wechsel der stabilen Region. */
	public int revision() {
		return revision;
	}
}
