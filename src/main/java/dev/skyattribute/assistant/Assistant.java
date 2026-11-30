package dev.skyattribute.assistant;

import java.util.List;

/**
 * Schnittstelle für einen Assistenten: Text und Verlauf hinein, Antwort-Blöcke und Werkzeug-Aufrufe heraus.
 * Einzige Umsetzung heute: {@link LocalAssistant} (lokal, ohne Internet, kein Sprachmodell). Eine echte KI kann später
 * dieselbe Schnittstelle und dieselben {@link Tools} benutzen.
 */
public interface Assistant {
	/** Ein Schritt im Verlauf. */
	record Turn(String user, Reply reply) {}

	/** Wo der Nutzer gerade ist (für Bezüge wie "this"). */
	/** {@code keep}: Sprache beibehalten (Klick auf einen Knopf oder Vorschlag ist keine neue Sprache), null = aus dem Satz. */
	record PageContext(String page, String shardId, Lang keep) {
		public static final PageContext NONE = new PageContext("", null, null);

		public PageContext(String page, String shardId) {
			this(page, shardId, null);
		}

		public PageContext keep(Lang l) {
			return new PageContext(page, shardId, l);
		}
	}

	/** Sprache dieser Eingabe: beibehalten (Knopf), sonst aus Satz und Gesprächssprache (letzte Antwort). */
	static Lang language(String text, List<Turn> history, PageContext page) {
		if (page != null && page.keep() != null) return page.keep();
		Lang prev = null;
		for (int i = history.size() - 1; i >= 0 && prev == null; i--) {
			Reply r = history.get(i).reply();
			if (r != null) prev = r.lang();
		}
		return Lang.resolve(prev, text);
	}

	Reply respond(String text, List<Turn> history, World world, PageContext page);
}
