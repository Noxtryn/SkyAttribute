package dev.skyattribute.assistant;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Antwort des Assistenten: Blöcke (Text, Shard-Chips, Tabellen, Balken, Knöpfe) und optional eine Änderung, die erst nach
 * "Apply" gilt. Ohne Minecraft.
 */
public record Reply(String intent, boolean understood, List<Block> blocks, Changeset pending, Source source, String thought, long thoughtMillis,
		Lang lang, String via) {
	/** Wer geantwortet hat (kleines Abzeichen im Panel): Regeln oder ein Modell ({@code via} = "local"/"cloud"). */
	public enum Source {LOCAL, MODEL}

	/** Sprache: die des Threads beim Bauen ({@link Texts#in}). */
	public Reply(String intent, boolean understood, List<Block> blocks, Changeset pending) {
		this(intent, understood, blocks, pending, Source.LOCAL, null, 0, Texts.lang(), "");
	}

	/** Gleiche Antwort, andere Quelle/Denkzeit/Blöcke. */
	public Reply with(Source s, String thought, long thoughtMillis, List<Block> blocks) {
		return new Reply(intent, understood, List.copyOf(blocks), pending, s, thought, thoughtMillis, lang, via);
	}

	/** Gleiche Antwort mit Weg des Modells ("local", "cloud"). */
	public Reply via(String v) {
		return new Reply(intent, understood, blocks, pending, source, thought, thoughtMillis, lang, v == null ? "" : v);
	}

	/** Gleiche Antwort in einer anderen Sprache (nur die Kennung; Texte entstehen beim Bauen). */
	public Reply withLang(Lang l) {
		return new Reply(intent, understood, blocks, pending, source, thought, thoughtMillis, l, via);
	}

	/** Ein Antwort-Block. */
	public sealed interface Block permits Text, Chips, Table, Progress, Actions {}

	public record Text(String text, boolean muted) implements Block {}

	/** Shard-Chips (Shard-IDs) mit Icon, anklickbar. */
	public record Chips(List<String> shardIds) implements Block {}

	public record Table(List<String> header, List<List<String>> rows) implements Block {}

	public record Progress(String label, double value) implements Block {}

	public record Actions(List<Action> actions) implements Block {}

	/** Ein Knopf. */
	public record Action(String label, Kind kind, String arg) {
		public enum Kind {
			/** Shard-Seite öffnen (arg = Shard-ID). */
			OPEN_SHARD,
			/** Fusion-Weg öffnen (arg = Shard-ID). */
			OPEN_PATH,
			/** Planner öffnen. */
			OPEN_PLANNER,
			/** Diese Frage stellen (arg = Text), z. B. bei Rückfragen. */
			ASK,
			/** Die vorgeschlagene Änderung übernehmen. */
			APPLY,
			/** Ziel auf dem HUD anheften (arg = Schlüssel des Ziels: Stat, Shard-ID oder Gruppe). */
			PIN_HUD,
			/** Noch nicht verfügbar. */
			SOON
		}
	}

	/** Werkzeug-Aufruf (auch für eine spätere echte KI). */
	public record ToolCall(String tool, Map<String, String> args) {}

	/** Eine vorgeschlagene Änderung: Beschreibung und die Werkzeug-Aufrufe, die "Apply" ausführt. */
	public record Changeset(String description, List<ToolCall> calls) {}

	/** Hilfsbau für Antworten. */
	public static final class Builder {
		private final String intent;
		private boolean understood = true;
		private final List<Block> blocks = new ArrayList<>();
		private Changeset pending;

		public Builder(String intent) {
			this.intent = intent;
		}

		public Builder notUnderstood() {
			understood = false;
			return this;
		}

		public Builder text(String t) {
			blocks.add(new Text(t, false));
			return this;
		}

		public Builder muted(String t) {
			blocks.add(new Text(t, true));
			return this;
		}

		public Builder chips(List<String> ids) {
			if (!ids.isEmpty()) blocks.add(new Chips(List.copyOf(ids)));
			return this;
		}

		public Builder table(List<String> header, List<List<String>> rows) {
			if (!rows.isEmpty()) blocks.add(new Table(List.copyOf(header), rows.stream().map(List::copyOf).toList()));
			return this;
		}

		public Builder progress(String label, double v) {
			blocks.add(new Progress(label, v));
			return this;
		}

		public Builder actions(Action... a) {
			if (a.length > 0) blocks.add(new Actions(List.of(a)));
			return this;
		}

		public Builder change(String description, ToolCall... calls) {
			pending = new Changeset(description, List.of(calls));
			return this;
		}

		public Reply build() {
			return new Reply(intent, understood, List.copyOf(blocks), pending);
		}
	}

	/** Alle Texte der Antwort (für Tests und den Bericht). */
	public String plainText() {
		return plainText(true);
	}

	/** Wie {@link #plainText()}; {@code chips = false} lässt die Shard-IDs der Chips weg (Daten für das Sprachmodell). */
	public String plainText(boolean chips) {
		StringBuilder sb = new StringBuilder();
		for (Block b : blocks) {
			switch (b) {
				case Text t -> sb.append(t.text()).append('\n');
				case Chips c -> {
					if (chips) sb.append("[chips] ").append(String.join(", ", c.shardIds())).append('\n');
				}
				case Table t -> {
					sb.append("[table] ").append(String.join(" | ", t.header())).append('\n');
					for (List<String> r : t.rows()) sb.append("        ").append(String.join(" | ", r)).append('\n');
				}
				case Progress p -> sb.append("[bar] ").append(p.label()).append(String.format(java.util.Locale.ROOT, " %.0f%%", p.value() * 100)).append('\n');
				case Actions a -> {
					sb.append("[buttons]");
					for (Action x : a.actions()) sb.append(" (").append(x.label()).append(')');
					sb.append('\n');
				}
			}
		}
		if (pending != null) sb.append("[preview] ").append(pending.description()).append(" – Apply?\n");
		return sb.toString();
	}
}
