package dev.skyattribute.gui;

import dev.skyattribute.assistant.ToolTalk;
import dev.skyattribute.assistant.World;
import dev.skyattribute.data.ShardDb;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * SkyAttribute as a tool of SkyGlass AI, in the game (30.11.2026): what {@code compat.SkyGlassBridge} hands on. A sentence is
 * answered like in the assistant panel - a frozen copy of the stores is taken on the client thread, the answer is worked out on a
 * worker thread (a fusion plan may take a moment; the game does not wait for it), so "ask" returns a future. Applying and undoing
 * a proposed change happen on the client thread with the real stores, and only when the player clicked in SkyGlass.
 */
public final class AiBridge {
	private AiBridge() {
	}

	private static final LiveWorld WORLD = new LiveWorld();
	private static final ToolTalk TALK = new ToolTalk();
	private static final ExecutorService EXEC = Executors.newSingleThreadExecutor(r -> {
		Thread t = new Thread(r, "SkyAttribute tool");
		t.setDaemon(true);
		return t;
	});

	/** The shard data loads in the background, ready when the first question comes. */
	public static void ready() {
		ShardDb.request();
	}

	public static void begin() {
		ShardDb.request();
		TALK.begin();
	}

	/** {"text", "proposed"} for one sentence, later. Never fails. */
	public static CompletableFuture<Map<String, Object>> ask(String sentence) {
		World frozen;
		try {
			if (ShardDb.get() == null) return CompletableFuture.completedFuture(failed("the shard data is still loading"));
			frozen = WORLD.frozen();
		} catch (RuntimeException e) {
			return CompletableFuture.completedFuture(failed(e.getClass().getSimpleName()));
		}
		return CompletableFuture.supplyAsync(() -> {
			try {
				ToolTalk.Out out = TALK.ask(sentence, frozen);
				return Map.<String, Object>of("text", out.text(), "proposed", out.proposed());
			} catch (RuntimeException e) {
				return failed(e.getClass().getSimpleName());
			}
		}, EXEC);
	}

	private static Map<String, Object> failed(String why) {
		return Map.of("text", "SkyAttribute could not answer this (" + why + "). Answer from the wiki this time.", "proposed", "");
	}

	public static String pending() {
		return TALK.pending();
	}

	public static String apply() {
		try {
			return TALK.apply(WORLD);
		} catch (RuntimeException e) {
			return "";
		}
	}

	public static String undo() {
		try {
			return TALK.undo(WORLD);
		} catch (RuntimeException e) {
			return "";
		}
	}
}
