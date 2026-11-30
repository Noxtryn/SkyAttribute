package dev.skyattribute.assistant;

import dev.skyattribute.data.Shard;
import dev.skyattribute.data.ShardData;
import java.util.ArrayList;
import java.util.List;

/**
 * SkyAttribute as a tool of SkyGlass AI (30.11.2026, the owner: "SkyAttribute nutzen"): Claude says one short sentence, the rules
 * answer it ({@link LocalAssistant}, no model, no network) and the answer goes back as plain text - where a shard is found, what a
 * goal needs, the fusion path, what to do now, all worked out by SkyAttribute from what the player owns. Nothing changes here: a
 * goal or a stock change is only proposed, and only {@link #apply} (the player's click in SkyGlass) makes it; the model can neither
 * apply nor undo. Several proposals of one question become one change. No Minecraft, tested.
 */
public final class ToolTalk {
	/** What goes back: the text for the model, and the change that waits for the player ("" when none). */
	public record Out(String text, String proposed) {
	}

	private static final String UNDERSTANDS = "SkyAttribute understands sentences like: \"how do I get Lizard King\" (where it is found, or its fusion path), "
			+ "\"where do I find Glacite Walker\", \"what is Megalith\", \"which shards give Magic Find\", \"what does Newt and Coralot make\", "
			+ "\"best shards for zombie slayer\", \"plan for mining\", \"max Hunter Fortune\" (a goal), \"I want 5 Lizard King\" (a goal with its whole path), "
			+ "\"what am I missing for Hunter Fortune\", \"how many Newt do I have\", \"what should I do now\", \"what is next\", "
			+ "\"how long will my plan take\", \"my traps\", \"my milestones\". Name the shard as it is written in the game.";
	private static final String PLAYERS_ONLY = "Only the player can apply, cancel or undo a change - with the button under your answer. Tell them that.";

	private final LocalAssistant local = new LocalAssistant();
	private Reply.Changeset pending;
	private Object undo;
	private String undoWhat = "";

	/** A new question: what was proposed for the last one and not applied is dropped. */
	public synchronized void begin() {
		pending = null;
	}

	/** Answers one sentence. {@code w} is only read (in the game: a frozen copy, on a worker thread). */
	public synchronized Out ask(String sentence, World w) {
		ShardData d = w.data();
		if (d == null) return new Out("SkyAttribute has not loaded its shard data yet. Answer from the wiki this time.", "");
		String t = sentence == null ? "" : sentence.strip();
		if (t.isEmpty()) return new Out(UNDERSTANDS, pending());
		if (Confirm.of(t, true) != null) return new Out(PLAYERS_ONLY, pending());
		Reply r = local.respond(t, List.of(), w, new Assistant.PageContext("", null, Lang.EN));
		if (!r.understood()) return new Out("SkyAttribute did not understand \"" + t + "\". " + UNDERSTANDS, pending());
		StringBuilder b = new StringBuilder();
		for (Reply.Block x : r.blocks()) {
			switch (x) {
				case Reply.Text tx -> b.append(tx.text().strip()).append('\n');
				case Reply.Chips ch -> { // the shards an answer shows as icons: their names
					List<String> names = new ArrayList<>();
					for (String id : ch.shardIds()) {
						Shard s = d.byId(id);
						if (s != null) names.add(s.name());
					}
					if (!names.isEmpty()) b.append("Shards: ").append(String.join(", ", names)).append('\n');
				}
				case Reply.Table tb -> {
					b.append(String.join(" | ", tb.header())).append('\n');
					for (List<String> row : tb.rows()) b.append(String.join(" | ", row)).append('\n');
				}
				case Reply.Progress p -> b.append(p.label()).append(String.format(java.util.Locale.ROOT, " (%.0f %%)", p.value() * 100)).append('\n');
				case Reply.Actions a -> {
				}
			}
		}
		if (r.pending() != null) { // several proposals of one question are one change (one button)
			if (pending == null) pending = r.pending();
			else {
				List<Reply.ToolCall> calls = new ArrayList<>(pending.calls());
				calls.addAll(r.pending().calls());
				pending = new Reply.Changeset(pending.description() + "; " + r.pending().description(), List.copyOf(calls));
			}
		}
		String proposed = pending();
		if (!proposed.isEmpty())
			b.append("\nPROPOSED, NOT DONE: ").append(proposed).append(". Only the player can apply it, with the button \"Apply in SkyAttribute\" under your answer - say so, never say it is done.");
		return new Out(b.toString().strip(), proposed);
	}

	/** The change that waits for the player, in words ("" when none). */
	public synchronized String pending() {
		return pending == null ? "" : pending.description();
	}

	/** The player's click: the waiting change is made on {@code w} (the real world, client thread). Returns what was done, "" when nothing waited. */
	public synchronized String apply(World w) {
		if (pending == null) return "";
		Reply.Changeset cs = pending;
		pending = null;
		undo = Tools.apply(cs, w);
		undoWhat = cs.description();
		return "Done: " + undoWhat;
	}

	/** The player's click on "Undo": the last applied change is taken back. */
	public synchronized String undo(World w) {
		if (undo == null) return "";
		w.restore(undo);
		undo = null;
		return "Undone: " + undoWhat;
	}
}
