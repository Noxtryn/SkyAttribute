package dev.skyattribute.gui;

import dev.skyattribute.SkyAttribute;
import dev.skyattribute.assistant.Reply;
import dev.skyattribute.chat.ChatLog;
import dev.skyattribute.chat.ChatStore;
import dev.skyattribute.config.ModPaths;

import java.util.ArrayList;
import java.util.List;

/**
 * Saves the assistant chat in the format shared with SkyForge and SkyGlass ({@code config/skyattribute/chats/<id>.json},
 * {@link ChatLog}; {@code items} are shard ids), so it survives a restart and SkyGlass AI can read it. "New chat" starts the next file.
 */
final class ChatHistory {
	static final String MOD = "skyattribute";
	/** The last chat comes back after a restart if it changed within this time. */
	static final long RESTORE_MS = 24L * 60 * 60 * 1000;
	private static ChatLog current;

	private ChatHistory() {
	}

	static ChatStore store() {
		return new ChatStore(ModPaths.root().resolve("chats"));
	}

	static void user(String text) {
		long now = System.currentTimeMillis();
		if (current == null) current = ChatLog.start(MOD, now);
		current.user(text, now);
		save();
	}

	static void answer(Reply r) {
		if (current == null || r == null) return;
		List<String> ids = new ArrayList<>();
		StringBuilder text = new StringBuilder();
		for (Reply.Block b : r.blocks()) {
			switch (b) {
				case Reply.Chips c -> ids.addAll(c.shardIds());
				case Reply.Text t -> text.append(t.text()).append('\n');
				case Reply.Table t -> {
					for (List<String> row : t.rows()) text.append(String.join(" | ", row)).append('\n');
				}
				case Reply.Progress p -> text.append(p.label()).append('\n');
				case Reply.Actions a -> {
					// buttons are not saved (they only work in the moment)
				}
			}
		}
		if (r.pending() != null) text.append(r.pending().description()).append('\n');
		String via = r.source() == Reply.Source.LOCAL ? "rules" : r.via() == null || r.via().isEmpty() ? "model" : r.via();
		current.assistant(text.toString().strip(), System.currentTimeMillis(), via, ids);
		save();
	}

	/** The saved chats, newest first (at most {@code max}), for the chat list (redesign R4). */
	static List<ChatLog> recent(int max) {
		try {
			List<ChatLog> all = store().list();
			return all.size() > max ? new ArrayList<>(all.subList(0, max)) : all;
		} catch (RuntimeException e) {
			return new ArrayList<>();
		}
	}

	/** Opens a saved chat: new messages go on in it. */
	static void open(ChatLog chat) {
		current = chat;
	}

	static void newChat() {
		current = null;
	}

	/** The newest chat if it is recent (once, at the first open after the start), else null. */
	static ChatLog restore() {
		try {
			ChatLog last = store().latest();
			if (last == null || System.currentTimeMillis() - last.updated() > RESTORE_MS) return null;
			current = last;
			return last;
		} catch (RuntimeException e) {
			SkyAttribute.LOG.warn("SkyAttribute: chats unreadable", e);
			return null;
		}
	}

	private static void save() {
		try {
			store().save(current);
		} catch (Exception e) {
			SkyAttribute.LOG.warn("SkyAttribute: chat could not be saved", e);
		}
	}
}
