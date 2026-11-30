package dev.skyattribute.chat;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;
import java.util.regex.Pattern;

/**
 * One saved chat in the format all three mods share (SkyGlass, SkyAttribute, SkyForge; SkyGlass AI reads the other two):
 * {@code config/<mod>/chats/<id>.json} =
 * <pre>
 * {"format":"skyglass-chat","version":1,"id":"20261130-153012-a1b2","mod":"skyforge","title":"…","project":"",
 *  "created":1764513012000,"updated":1764513100000,
 *  "messages":[{"role":"user","text":"…","at":…},{"role":"assistant","text":"…","at":…,"via":"cloud","items":["MITHRIL"]}]}
 * </pre>
 * {@code role} is {@code user} or {@code assistant}; {@code via} (answers only) says who answered (rules, local, key, cloud);
 * {@code items} are item ids shown as pictures; {@code images} (later, SkyGlass) are file names next to the chat. Readers ignore
 * fields they do not know. Pure Java (no Minecraft), so the tests check it.
 */
public final class ChatLog {
	public static final String FORMAT = "skyglass-chat";
	public static final int VERSION = 1;
	public static final int MAX_MESSAGES = 400, MAX_TEXT = 6000, MAX_TITLE = 60, MAX_ITEMS = 24;
	private static final Pattern ID = Pattern.compile("[a-z0-9][a-z0-9-]{0,47}");
	private static final DateTimeFormatter STAMP = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss").withZone(ZoneOffset.UTC);

	public record Message(String role, String text, long at, String via, List<String> items) {
		public Message {
			role = "assistant".equals(role) ? "assistant" : "user";
			text = cap(text == null ? "" : text, MAX_TEXT);
			via = via == null || via.isBlank() ? null : via;
			items = items == null ? List.of() : List.copyOf(items.size() > MAX_ITEMS ? items.subList(0, MAX_ITEMS) : items);
		}

		public boolean user() {
			return "user".equals(role);
		}
	}

	private final String id, mod;
	private final long created;
	private String title = "", project = "";
	private long updated;
	private final List<Message> messages = new ArrayList<>();

	public ChatLog(String id, String mod, long created) {
		if (!validId(id)) throw new IllegalArgumentException("bad chat id: " + id);
		this.id = id;
		this.mod = mod == null ? "" : mod;
		this.created = created;
		this.updated = created;
	}

	/** A new chat with a fresh id (time + four random letters, sorts by time). */
	public static ChatLog start(String mod, long now) {
		String rnd = Integer.toHexString(ThreadLocalRandom.current().nextInt(0x1000, 0x10000));
		return new ChatLog(STAMP.format(Instant.ofEpochMilli(now)) + "-" + rnd, mod, now);
	}

	/** Only these ids become file names (no paths, no dots). */
	public static boolean validId(String id) {
		return id != null && ID.matcher(id).matches();
	}

	public String id() {
		return id;
	}

	public String mod() {
		return mod;
	}

	public long created() {
		return created;
	}

	public long updated() {
		return updated;
	}

	public String title() {
		return title;
	}

	public String project() {
		return project;
	}

	public void title(String t) {
		title = cap(oneLine(t), MAX_TITLE);
	}

	public void project(String p) {
		project = cap(oneLine(p), MAX_TITLE);
	}

	public List<Message> messages() {
		return Collections.unmodifiableList(messages);
	}

	public boolean isEmpty() {
		return messages.isEmpty();
	}

	/** Adds a message; the first question becomes the title. The oldest messages fall out past {@link #MAX_MESSAGES}. */
	public void add(Message m) {
		messages.add(m);
		while (messages.size() > MAX_MESSAGES) messages.remove(0);
		updated = Math.max(updated, m.at());
		if (title.isEmpty() && m.user() && !m.text().isBlank()) title(m.text());
	}

	public void user(String text, long at) {
		add(new Message("user", text, at, null, null));
	}

	public void assistant(String text, long at, String via, List<String> items) {
		add(new Message("assistant", text, at, via, items));
	}

	public JsonObject toJson() {
		JsonObject o = new JsonObject();
		o.addProperty("format", FORMAT);
		o.addProperty("version", VERSION);
		o.addProperty("id", id);
		o.addProperty("mod", mod);
		o.addProperty("title", title);
		o.addProperty("project", project);
		o.addProperty("created", created);
		o.addProperty("updated", updated);
		JsonArray arr = new JsonArray();
		for (Message m : messages) {
			JsonObject j = new JsonObject();
			j.addProperty("role", m.role());
			j.addProperty("text", m.text());
			j.addProperty("at", m.at());
			if (m.via() != null) j.addProperty("via", m.via());
			if (!m.items().isEmpty()) {
				JsonArray it = new JsonArray();
				m.items().forEach(it::add);
				j.add("items", it);
			}
			arr.add(j);
		}
		o.add("messages", arr);
		return o;
	}

	/** Reads a chat; null when it is not one (other format, newer major version, bad id). Unknown fields are ignored. */
	public static ChatLog fromJson(JsonObject o) {
		if (o == null || !FORMAT.equals(str(o, "format")) || num(o, "version") < 1) return null;
		String id = str(o, "id");
		if (!validId(id)) return null;
		ChatLog c = new ChatLog(id, str(o, "mod"), num(o, "created"));
		c.title(str(o, "title"));
		c.project(str(o, "project"));
		if (o.get("messages") instanceof JsonArray arr) {
			for (JsonElement e : arr) {
				if (!(e instanceof JsonObject j)) continue;
				List<String> items = new ArrayList<>();
				if (j.get("items") instanceof JsonArray it) for (JsonElement x : it) if (x.isJsonPrimitive()) items.add(x.getAsString());
				c.messages.add(new Message(str(j, "role"), str(j, "text"), num(j, "at"), str(j, "via"), items));
			}
		}
		while (c.messages.size() > MAX_MESSAGES) c.messages.remove(0);
		c.updated = Math.max(c.created, num(o, "updated"));
		return c;
	}

	private static String str(JsonObject o, String k) {
		JsonElement e = o.get(k);
		return e != null && e.isJsonPrimitive() ? e.getAsString() : "";
	}

	private static long num(JsonObject o, String k) {
		try {
			JsonElement e = o.get(k);
			return e != null && e.isJsonPrimitive() ? e.getAsLong() : 0;
		} catch (NumberFormatException ex) {
			return 0;
		}
	}

	private static String oneLine(String s) {
		return s == null ? "" : s.replaceAll("\\s+", " ").strip();
	}

	private static String cap(String s, int max) {
		return s.length() <= max ? s : s.substring(0, max - 1).stripTrailing() + "…";
	}
}
