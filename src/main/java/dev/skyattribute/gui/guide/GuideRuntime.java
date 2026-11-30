package dev.skyattribute.gui.guide;

import dev.skyattribute.config.GameStore;
import dev.skyattribute.config.GuideStore;
import dev.skyattribute.config.Settings;
import dev.skyattribute.config.StockStore;
import dev.skyattribute.data.Shard;
import dev.skyattribute.data.ShardData;
import dev.skyattribute.data.ShardDb;
import dev.skyattribute.guide.Chooser;
import dev.skyattribute.hunt.Trap;
import dev.skyattribute.guide.GuideTarget;
import dev.skyattribute.guide.MobIndex;
import dev.skyattribute.guide.Places;
import dev.skyattribute.guide.Pos;
import dev.skyattribute.guide.Targets;
import dev.skyattribute.gui.hud.HudState;
import dev.skyattribute.util.Guard;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Führung im Spiel (Phase 12). Vier Mal pro Sekunde: Ziele der Region aus dem Plan, Mobs in der Nähe an ihrem Namensschild erkennen
 * (Zuordnung Schild-Text → Mob → Shard gemerkt), sichtbare Ziel-Mobs markieren (nur solange der Shard fehlt), Stellen lernen,
 * Ziel wählen ({@link Chooser}). Jeden Tick: Wegsuche mit festem Zeit-Budget ({@link Pathfinder}, aus SkyGlass), neu geplant, wenn
 * man den Weg verlässt oder das Ziel wandert. Die Mod zeigt nur – sie bewegt, zielt und klickt nie.
 */
public final class GuideRuntime {
	public static final String GUARD = "guide";
	static final int SCAN_TICKS = 5, RANGE = 48;

	private static boolean on;
	private static String pinned;
	private static int ticks;
	private static Object lastLevel;
	private static MobIndex index;
	private static ShardData indexFor;
	private static Places places;
	private static final Map<String, String> TAG_MOB = new HashMap<>();
	/** Markierte Mobs: Entity-ID → Shard-ID (nur sichtbare Ziel-Mobs). */
	private static final Int2ObjectOpenHashMap<String> MARKED = new Int2ObjectOpenHashMap<>();
	private static final Map<Integer, Long> LEARNED_AT = new HashMap<>();
	private static List<GuideTarget> targets = List.of();
	private static volatile Chooser.Choice choice = Chooser.Choice.NONE;
	// Weg
	private static Pathfinder search;
	private static boolean searchFly;
	private static List<Vec3> path = List.of();
	private static boolean partial;
	private static Vec3 plannedTo;
	private static long plannedAt;
	// Messung
	private static long searchNanosLast, searchNanosMax, scanNanosLast, scanNanosMax, pathFoundMillis;
	private static long searchStartedAt;
	private static int revision;

	private GuideRuntime() {}

	public static boolean on() {
		return on;
	}

	/** Taste "Guide": Führung an/aus. */
	public static void toggle() {
		on = !on;
		if (!on) stopPath();
		revision++;
	}

	/** Knopf "Show the way": diesen Shard festhalten und die Führung einschalten. */
	public static void showTheWay(String shardId) {
		pinned = shardId;
		on = true;
		stopPath();
		revision++;
	}

	public static void unpin() {
		pinned = null;
		revision++;
	}

	public static String pinned() {
		return pinned;
	}

	public static Chooser.Choice choice() {
		return choice;
	}

	public static int revision() {
		return revision;
	}

	public static List<Vec3> path() {
		return path;
	}

	public static boolean partial() {
		return partial;
	}

	/** Markierter Mob? (für das Zeichnen) */
	public static Int2ObjectOpenHashMap<String> marked() {
		return MARKED;
	}

	public static long searchNanosLast() {
		return searchNanosLast;
	}

	public static long searchNanosMax() {
		return searchNanosMax;
	}

	public static long scanNanosMax() {
		return scanNanosMax;
	}

	public static long pathFoundMillis() {
		return pathFoundMillis;
	}

	public static void resetStats() {
		searchNanosMax = 0;
		scanNanosMax = 0;
		pathFoundMillis = 0;
	}

	public static void tick(Minecraft mc) {
		Guard.run(GUARD, () -> update(mc));
	}

	private static void update(Minecraft mc) {
		ticks++;
		if (mc.level != lastLevel) {
			lastLevel = mc.level;
			MARKED.clear();
			LEARNED_AT.clear();
			stopPath();
		}
		if (mc.player == null || mc.level == null) return;
		ShardData d = ShardDb.get();
		if (d == null) return;
		if (index == null || indexFor != d) {
			index = new MobIndex(d);
			indexFor = d;
			places = Places.load();
		}
		Settings st = Settings.get();
		if (ticks % SCAN_TICKS == 0 && (on || st.guideMarks)) scan(mc, d, st);
		if (on) path(mc, st);
		if (ticks % 600 == 0) GuideStore.saveIfChanged();
	}

	private static String island() {
		String r = HudState.region();
		return r != null ? r : GameStore.island();
	}

	/** Vier Mal pro Sekunde: Ziele, Mobs am Schild, Sicht, Markierung, Stellen lernen, Ziel wählen. */
	private static void scan(Minecraft mc, ShardData d, Settings st) {
		long t0 = System.nanoTime();
		String island = island();
		targets = island == null ? List.of()
				: Targets.forRegion(HudState.planResult(), HudState.parents(d), island, HudState.planStock(), StockStore.get());
		Set<String> wanted = new HashSet<>();
		for (GuideTarget t : targets) if (!t.toPlace()) wanted.add(t.shard().id());
		MARKED.clear();
		List<Chooser.SeenMob> seen = new ArrayList<>();
		if (!wanted.isEmpty()) {
			Vec3 eye = mc.player.getEyePosition();
			double r2 = (double) RANGE * RANGE;
			for (Entity e : mc.level.entitiesForRendering()) {
				if (!(e instanceof ArmorStand) || !e.hasCustomName() || e.distanceToSqr(mc.player) > r2) continue;
				String plain = e.getCustomName().getString();
				String mob = TAG_MOB.get(plain);
				if (mob == null) {
					mob = MobIndex.mobName(plain.replaceAll("§.", ""));
					if (TAG_MOB.size() > 600) TAG_MOB.clear();
					TAG_MOB.put(plain, mob);
				}
				if (mob.isEmpty()) continue;
				Shard s = index.shardOf(mob);
				if (s == null || !wanted.contains(s.id())) continue;
				LivingEntity body = under(mc, e);
				if (body == null) continue;
				Vec3 c = body.getBoundingBox().getCenter();
				if (!visible(mc, eye, c)) continue; // nur sichtbare Mobs, nie durch Wände
				MARKED.put(body.getId(), s.id());
				seen.add(new Chooser.SeenMob(body.getId(), s.id(), new Pos(c.x, c.y, c.z)));
				learn(s.id(), island, body.position(), body.getId());
			}
		}
		if (!st.guideMarks) MARKED.clear();
		if (on && island != null) {
			Vec3 p = mc.player.position();
			List<GuideTarget> elsewhere = Targets.all(HudState.planResult(), HudState.planStock(), StockStore.get());
			Chooser.Choice c = trapChoice(d, st, p);
			if (c == null) c = Chooser.choose(targets, elsewhere, island, new Pos(p.x, p.y, p.z), seen, GuideStore.get(), places, pinned);
			if (!same(c, choice)) revision++;
			choice = c;
		} else if (choice != Chooser.Choice.NONE) {
			choice = Chooser.Choice.NONE;
			revision++;
		}
		scanNanosLast = System.nanoTime() - t0;
		scanNanosMax = Math.max(scanNanosMax, scanNanosLast);
	}

	/**
	 * Eine volle Falle auf dieser Insel (laut Spiel) geht vor den Shards, solange kein Shard festgehalten ist: die nächste mit bekannter
	 * Stelle, sonst ehrlich "Stelle unbekannt". null = keine volle Falle oder abgeschaltet. Die Führung zeigt nur den Weg.
	 */
	private static Chooser.Choice trapChoice(ShardData d, Settings st, Vec3 p) {
		if (!st.guideTraps || pinned != null) return null;
		String isl = HudState.islandName(d);
		if (isl.isEmpty()) return null;
		Trap t = GameStore.state().traps.guideTarget(isl, p.x, p.y, p.z);
		if (t == null) return null;
		String name = t.number > 0 ? "Trap #" + t.number : "Full trap";
		if (!t.hasPos) return new Chooser.Choice(Chooser.Kind.TEXT, null, null, name + " is full, position not known", isl, -1);
		return new Chooser.Choice(Chooser.Kind.TRAP, null, new Pos(t.x + 0.5, t.y, t.z + 0.5), name, isl, -1);
	}

	private static boolean same(Chooser.Choice a, Chooser.Choice b) {
		return a.kind() == b.kind() && a.entityId() == b.entityId() && a.label().equals(b.label());
	}

	/** Der Körper unter einem Namensschild: das lebende Wesen direkt darunter (kein Spieler, kein Schild). */
	static LivingEntity under(Minecraft mc, Entity tag) {
		AABB box = new AABB(tag.getX() - 0.9, tag.getY() - 3.5, tag.getZ() - 0.9, tag.getX() + 0.9, tag.getY() + 0.2, tag.getZ() + 0.9);
		LivingEntity best = null;
		double bd = Double.MAX_VALUE;
		for (Entity e : mc.level.getEntities(tag, box)) {
			if (!(e instanceof LivingEntity le) || e instanceof ArmorStand || e instanceof Player || !le.isAlive()) continue;
			double d = e.distanceToSqr(tag);
			if (d < bd) {
				bd = d;
				best = le;
			}
		}
		return best;
	}

	/** Freie Sicht vom Auge zur Mitte des Mobs (Blöcke, die man sieht, verdecken; Flüssigkeiten nicht). */
	static boolean visible(Minecraft mc, Vec3 eye, Vec3 to) {
		var hit = mc.level.clip(new ClipContext(eye, to, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, mc.player));
		return hit.getType() == HitResult.Type.MISS || hit.getLocation().distanceToSqr(to) < 1.0;
	}

	/** Stelle eines Ziel-Mobs lernen (je Mob höchstens alle 30 s). */
	private static void learn(String shardId, String island, Vec3 at, int entityId) {
		if (island == null) return;
		long now = System.currentTimeMillis();
		Long last = LEARNED_AT.get(entityId);
		if (last != null && now - last < 30_000) return;
		LEARNED_AT.put(entityId, now);
		if (LEARNED_AT.size() > 500) LEARNED_AT.clear();
		GuideStore.get().learn(shardId, island, new Pos(at.x, at.y, at.z), now);
	}

	/** Ein Shard ist angekommen (Chat): hier war er zu holen. */
	public static void caught(String shardId) {
		Minecraft mc = Minecraft.getInstance();
		String island = island();
		if (mc.player == null || island == null) return;
		Vec3 p = mc.player.position();
		GuideStore.get().learn(shardId, island, new Pos(p.x, p.y, p.z), System.currentTimeMillis());
	}

	// ------------------------------------------------------------------ Weg

	private static void stopPath() {
		search = null;
		path = List.of();
		plannedTo = null;
		partial = false;
	}

	/** Ziel als Punkt in der Welt (lebender Mob: wo er jetzt ist), oder null. */
	public static Vec3 targetPos(Minecraft mc) {
		Chooser.Choice c = choice;
		if (c.kind() == Chooser.Kind.MOB && mc.level != null) {
			Entity e = mc.level.getEntity(c.entityId());
			if (e != null && e.isAlive()) return e.position();
		}
		return c.pos() == null ? null : new Vec3(c.pos().x(), c.pos().y(), c.pos().z());
	}

	private static void path(Minecraft mc, Settings st) {
		Vec3 goal = targetPos(mc);
		if (goal == null) {
			stopPath();
			return;
		}
		Vec3 me = mc.player.position();
		if (me.distanceTo(goal) < 3) {
			path = List.of();
			return;
		}
		long budget = Math.max(1, Math.min(6, st.guideBudgetMs)) * 1_000_000L;
		if (search != null) {
			long t0 = System.nanoTime();
			// kleine Schritte, damit das Budget hält (400 Knoten dauerten kalt über 10 ms, 60 noch 7,9 ms)
			do search.step(16);
			while (!search.done && System.nanoTime() - t0 < budget);
			long used = System.nanoTime() - t0;
			searchNanosLast = used;
			searchNanosMax = Math.max(searchNanosMax, used);
			if (search.done) found();
			return;
		}
		boolean fly = Settings.GUIDE_TELEPORT.equals(st.guideMode);
		long ms = System.currentTimeMillis();
		boolean moved = plannedTo == null || plannedTo.distanceTo(goal) > 3;
		boolean off = offPath(me);
		boolean stale = partial && ms - plannedAt > 4000 || fly != searchFly && !path.isEmpty();
		if (moved || off || stale || path.isEmpty() && ms - plannedAt > 1500) {
			plannedAt = ms;
			plannedTo = goal;
			searchFly = fly;
			searchStartedAt = System.nanoTime();
			search = new Pathfinder(mc.level, mc.player.blockPosition(), BlockPos.containing(goal), 2.0, fly);
		}
	}

	private static void found() {
		Pathfinder s = search;
		search = null;
		List<Vec3> p = Curve.spline(searchFly ? s.pullFly(s.path) : s.pull(Pathfinder.smooth(s.path)));
		path = p;
		partial = !s.reached;
		pathFoundMillis = (System.nanoTime() - searchStartedAt) / 1_000_000;
		revision++;
	}

	/** Mehr als vier Blöcke neben dem Weg. */
	private static boolean offPath(Vec3 me) {
		if (path.size() < 2) return false;
		for (int k = 0; k + 1 < path.size(); k += 2) if (dist2(me, path.get(k), path.get(Math.min(path.size() - 1, k + 2))) <= 16) return false;
		return true;
	}

	private static double dist2(Vec3 p, Vec3 a, Vec3 b) {
		double abx = b.x - a.x, aby = b.y - a.y, abz = b.z - a.z;
		double len = abx * abx + aby * aby + abz * abz;
		double t = len == 0 ? 0 : Math.max(0, Math.min(1, ((p.x - a.x) * abx + (p.y - a.y) * aby + (p.z - a.z) * abz) / len));
		double dx = a.x + abx * t - p.x, dy = a.y + aby * t - p.y, dz = a.z + abz * t - p.z;
		return dx * dx + dy * dy + dz * dz;
	}

	// ------------------------------------------------------------------ Text für HUD und Seiten

	private static final String[] ARROWS = {"↑", "↗", "→", "↘", "↓", "↙", "←", "↖"};

	/** "↗ Glacite Walker · 36 m" (Pfeil relativ zur Blickrichtung), "Go to Galatea for Hideonleaf", oder "" ohne Führung. */
	public static String hudLine(Minecraft mc) {
		if (!on || mc.player == null) return "";
		Chooser.Choice c = choice;
		if (c.kind() == Chooser.Kind.NONE) return "Nothing left to find here";
		if (c.kind() == Chooser.Kind.OTHER_ISLAND || c.kind() == Chooser.Kind.TEXT) return c.label();
		Vec3 t = targetPos(mc);
		if (t == null) return c.label();
		Vec3 d = t.subtract(mc.player.position());
		double yawTo = Math.toDegrees(Math.atan2(-d.x, d.z));
		double rel = ((yawTo - mc.player.getYRot()) % 360 + 540) % 360 - 180;
		String arrow = ARROWS[(int) Math.floorMod(Math.round(rel / 45.0), 8)];
		return arrow + " " + (c.target() == null ? c.label() : c.target().shard().name()) + " · " + Math.round(d.length()) + " m";
	}

	/** Für den Selbsttest: alles vergessen. */
	public static void reset() {
		on = false;
		pinned = null;
		MARKED.clear();
		LEARNED_AT.clear();
		TAG_MOB.clear();
		choice = Chooser.Choice.NONE;
		stopPath();
		resetStats();
		revision++;
	}

	static String lower(String s) {
		return s.toLowerCase(Locale.ROOT);
	}
}
