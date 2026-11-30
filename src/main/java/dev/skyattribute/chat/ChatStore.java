package dev.skyattribute.chat;

import com.google.gson.JsonParser;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * The chats folder of one mod ({@code config/<mod>/chats/}): save (whole file, atomic), load, list newest first. No Minecraft, so
 * the tests use a temporary folder. Files that are not chats are skipped, never deleted.
 */
public final class ChatStore {
	private final Path dir;

	public ChatStore(Path dir) {
		this.dir = dir;
	}

	public Path dir() {
		return dir;
	}

	public void save(ChatLog chat) throws IOException {
		Files.createDirectories(dir);
		Path file = dir.resolve(chat.id() + ".json");
		Path tmp = dir.resolve(chat.id() + ".json.tmp");
		Files.writeString(tmp, chat.toJson().toString(), StandardCharsets.UTF_8);
		Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING);
	}

	public ChatLog load(String id) {
		if (!ChatLog.validId(id)) return null;
		Path file = dir.resolve(id + ".json");
		try {
			if (!Files.isRegularFile(file)) return null;
			return ChatLog.fromJson(JsonParser.parseString(Files.readString(file, StandardCharsets.UTF_8)).getAsJsonObject());
		} catch (Exception e) {
			return null;
		}
	}

	/** All chats, the most recently changed first. */
	public List<ChatLog> list() {
		List<ChatLog> out = new ArrayList<>();
		if (!Files.isDirectory(dir)) return out;
		try (DirectoryStream<Path> ds = Files.newDirectoryStream(dir, "*.json")) {
			for (Path p : ds) {
				String name = p.getFileName().toString();
				ChatLog c = load(name.substring(0, name.length() - 5));
				if (c != null) out.add(c);
			}
		} catch (IOException ignored) {
			// an unreadable folder lists nothing
		}
		out.sort(Comparator.comparingLong(ChatLog::updated).reversed().thenComparing(ChatLog::id, Comparator.reverseOrder()));
		return out;
	}

	/** The newest chat, or null. */
	public ChatLog latest() {
		List<ChatLog> all = list();
		return all.isEmpty() ? null : all.get(0);
	}
}
