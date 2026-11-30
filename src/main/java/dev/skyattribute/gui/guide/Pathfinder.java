package dev.skyattribute.gui.guide;

// Übernommen aus SkyGlass (dev.skyglass.nav.Pathfinder, MIT, gleicher Autor; Freigabe Phase 12). Wegsuche unverändert bis auf das Paket.

import it.unimi.dsi.fastutil.longs.Long2ByteOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2DoubleOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2LongOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.PriorityQueue;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * Walking paths on the world the client has loaded, found with A*: a spot is walkable when the feet and head blocks have nothing to bump
 * into and there is ground (or water) under it; from a spot you can walk to its eight neighbours (diagonals only when both sides are free),
 * jump one block up and drop up to four blocks down. Lava, unloaded chunks and the void are never stepped into. The search runs a few
 * thousand steps per tick, so it never stalls the game; when the goal is out of reach (not loaded yet, or blocked) the path goes to the
 * reachable spot closest to it, and is planned again as you walk.
 */
final class Pathfinder {
	// beyond that the goal is out of reach: the path goes as close as it gets, planned again as you walk (1.59.25: 60,000 before - the
	// way round a wall into a cave of the Glacite Tunnels did not fit; the search runs a few milliseconds a tick, so it only takes longer)
	private static final int MAX_NODES = 120_000;
	private static final double WEIGHT = 1.4; // greedy: far fewer spots looked at, still close to the shortest path (pulled tight afterwards)

	final ClientLevel level;
	private final int gx, gy, gz;
	private final double reach2;
	private final Long2DoubleOpenHashMap g = new Long2DoubleOpenHashMap();
	private final Long2LongOpenHashMap parent = new Long2LongOpenHashMap();
	private final LongOpenHashSet closed = new LongOpenHashSet();
	private final PriorityQueue<double[]> open = new PriorityQueue<>((a, b) -> Double.compare(a[0], b[0]));
	private long best;
	private double bestH = Double.MAX_VALUE;
	private int expanded;

	boolean done;
	boolean reached;
	List<BlockPos> path = List.of();

	/**
	 * Fly mode: the shortest way through open space - any free spot counts, ground or not (you can teleport or fly there), walls still
	 * block. Used for teleport items; the walking rules above are for going on foot.
	 */
	private final boolean fly;

	Pathfinder(ClientLevel level, BlockPos start, BlockPos goal, double reach) {
		this(level, start, goal, reach, false);
	}

	/**
	 * A block that has to be seen from where the path ends (1.59.25; null: being within reach is enough). A vein behind a wall is then not
	 * "reached" from the wrong side: the search goes on, round to where the block lies open.
	 */
	private final BlockPos see;

	Pathfinder(ClientLevel level, BlockPos start, BlockPos goal, double reach, boolean fly) {
		this(level, start, goal, reach, fly, null);
	}

	/**
	 * Jumps count as steps (1.59.28, for places you cross by parkour like the Belly of the Beast): from an edge over a gap of up to
	 * three blocks on the level, two blocks when the far side is one higher, four when it is lower - with free air on the way.
	 */
	private final boolean jumps;

	Pathfinder(ClientLevel level, BlockPos start, BlockPos goal, double reach, boolean fly, BlockPos see) {
		this(level, start, goal, reach, fly, see, false);
	}

	Pathfinder(ClientLevel level, BlockPos start, BlockPos goal, double reach, boolean fly, BlockPos see, boolean jumps) {
		this.jumps = jumps;
		this.see = see;
		this.fly = fly;
		this.level = level;
		this.gx = goal.getX();
		this.gy = goal.getY();
		this.gz = goal.getZ();
		this.reach2 = reach * reach;
		long s = start.asLong();
		g.defaultReturnValue(Double.MAX_VALUE);
		g.put(s, 0);
		parent.put(s, s);
		best = s;
		open.add(new double[] {h(start.getX(), start.getY(), start.getZ()) * WEIGHT, Double.longBitsToDouble(s)});
	}

	private double h(int x, int y, int z) {
		double dx = x - gx, dy = y - gy, dz = z - gz;
		if (fly) return Math.sqrt(dx * dx + dy * dy + dz * dz) * 1.2; // a little greedier: open space has many equal ways
		return Math.sqrt(dx * dx + dy * dy * 1.2 + dz * dz);
	}

	// ----------------------------------------------------------------------------------------------- world ---

	private final BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();

	/**
	 * What each block is for walking, read from the world once per search (1.55.4): every spot asks about its neighbours' feet, head and
	 * ground, so the same block was looked up many times over - this made long searches slow.
	 */
	private final Long2ByteOpenHashMap kinds = new Long2ByteOpenHashMap();
	private static final int SEEN = 1, PASS = 2, GROUND = 4, WATER = 8, CLIMB = 16;

	private int kind(int x, int y, int z) {
		long k = BlockPos.asLong(x, y, z);
		byte b = kinds.get(k);
		if (b != 0) return b;
		int v = SEEN;
		if (y > level.getMinY() && y < level.getMaxY() && level.isLoaded(m.set(x, y, z))) { // unloaded: neither free nor ground
			BlockState s = level.getBlockState(m);
			FluidState f = s.getFluidState();
			boolean lava = !f.isEmpty() && (f.getType() == Fluids.LAVA || f.getType() == Fluids.FLOWING_LAVA);
			if (!f.isEmpty() && (f.getType() == Fluids.WATER || f.getType() == Fluids.FLOWING_WATER)) v |= WATER;
			if (s.is(net.minecraft.tags.BlockTags.CLIMBABLE)) v |= CLIMB; // ladders and vines (1.59.28): you go up and down in them
			if (!lava) { // lava is never stepped into nor on
				VoxelShape sh = s.getCollisionShape(level, m);
				v |= sh.isEmpty() ? PASS : GROUND;
			}
		}
		kinds.put(k, (byte) v);
		return v;
	}

	private boolean water(int x, int y, int z) {
		return (kind(x, y, z) & WATER) != 0;
	}

	/** Nothing to bump into (and no lava). */
	boolean passable(int x, int y, int z) {
		return (kind(x, y, z) & PASS) != 0;
	}

	private boolean ground(int x, int y, int z) {
		return (kind(x, y, z) & GROUND) != 0;
	}

	private boolean climb(int x, int y, int z) {
		return (kind(x, y, z) & CLIMB) != 0;
	}

	boolean standable(int x, int y, int z) {
		return passable(x, y, z) && passable(x, y + 1, z) && (ground(x, y - 1, z) || water(x, y, z) || water(x, y - 1, z) || climb(x, y, z));
	}

	/** Every landing spot of a jump as {dx, dz}: 1.9 to 5 blocks away, straight, diagonal or in between. */
	private static final int[][] LEAPS;

	static {
		List<int[]> l = new ArrayList<>();
		for (int dx = -5; dx <= 5; dx++) {
			for (int dz = -5; dz <= 5; dz++) {
				double d = Math.hypot(dx, dz);
				if (d >= 1.9 && d <= 5.01) l.add(new int[] {dx, dz});
			}
		}
		LEAPS = l.toArray(new int[0][]);
	}

	/**
	 * The jumps from a spot (see {@link #jumps}). Only from an edge - where walking does not go on in some direction - and only to spots
	 * with ground: most candidates fall out at the first look, so the search stays quick.
	 */
	private void leap(long cur, int x, int y, int z, double base) {
		if (!ground(x, y - 1, z) || !passable(x, y + 2, z)) return; // a floor to push off from, room to jump
		boolean edge = false;
		for (int i = 0; i < 4 && !edge; i++) {
			int nx = x + DIRS[i][0], nz = z + DIRS[i][1];
			edge = !standable(nx, y, nz) && !standable(nx, y + 1, nz);
		}
		if (!edge) return;
		for (int[] l : LEAPS) {
			int nx = x + l[0], nz = z + l[1];
			double dist = Math.hypot(l[0], l[1]);
			for (int dy = 1; dy >= -3; dy--) {
				if (dy == 1 && dist > 3.01 || dy == 0 && dist > 4.3) continue; // higher: a gap of two; level: a gap of three
				if (!standable(nx, y + dy, nz)) continue;
				if (!flight(x, y, z, nx, nz, dy)) continue;
				relax(cur, nx, y + dy, nz, base + dist + 2.5 + (dy < 0 ? 0.3 * -dy : 0)); // a jump costs more than the same way on foot
				break; // the highest landing spot in this column is the one you reach
			}
		}
	}

	/** Free air for a jump from (x, y, z) to the column (nx, nz): three blocks high all the way, and down to the landing spot. */
	private boolean flight(int x, int y, int z, int nx, int nz, int dy) {
		double dx = nx - x, dz = nz - z, len = Math.hypot(dx, dz);
		int steps = (int) Math.ceil(len / 0.25);
		for (int i = 1; i < steps; i++) {
			double t = i / (double) steps, px = x + 0.5 + dx * t, pz = z + 0.5 + dz * t;
			for (int c = 0; c < 4; c++) { // your body is 0.6 wide: the cells under its four corners
				int bx = (int) Math.floor(px + ((c & 1) == 0 ? -0.3 : 0.3)), bz = (int) Math.floor(pz + ((c & 2) == 0 ? -0.3 : 0.3));
				if (bx == x && bz == z) continue; // where you take off
				if (bx == nx && bz == nz) continue; // where you land: looked at below
				if (!(passable(bx, y, bz) && passable(bx, y + 1, bz) && passable(bx, y + 2, bz))) return false;
			}
		}
		for (int yy = y + dy + 2; yy <= y + 2; yy++) if (!passable(nx, yy, nz)) return false; // the air over the landing spot
		return true;
	}

	// ----------------------------------------------------------------------------------------------- search ---

	private static final int[][] DIRS = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}, {1, 1}, {1, -1}, {-1, 1}, {-1, -1}};

	/** Runs at most {@code budget} expansions. */
	void step(int budget) {
		if (done) return;
		for (int n = 0; n < budget; n++) {
			double[] top = open.poll();
			if (top == null || expanded > MAX_NODES) {
				finish(false);
				return;
			}
			long cur = Double.doubleToRawLongBits(top[1]);
			if (!closed.add(cur)) continue;
			expanded++;
			int x = BlockPos.getX(cur), y = BlockPos.getY(cur), z = BlockPos.getZ(cur);
			double dx = x - gx, dy = y - gy, dz = z - gz;
			if (dx * dx + dy * dy + dz * dz <= reach2 && (see == null || Sight.sees(this::passable, x + 0.5, y + 1.62, z + 0.5, see))) {
				best = cur;
				finish(true);
				return;
			}
			double hh = h(x, y, z);
			if (hh < bestH) {
				bestH = hh;
				best = cur;
			}
			double base = g.get(cur);
			if (fly) {
				for (int ax = -1; ax <= 1; ax++) for (int ay = -1; ay <= 1; ay++) for (int az = -1; az <= 1; az++) {
					int moved = Math.abs(ax) + Math.abs(ay) + Math.abs(az);
					if (moved == 0 || moved == 3) continue;
					if (!room(x + ax, y + ay, z + az)) continue;
					// a diagonal step must not cut a corner: both straight steps it is made of have to be free as well
					if (moved == 2 && !((ax == 0 || room(x + ax, y, z)) && (ay == 0 || room(x, y + ay, z)) && (az == 0 || room(x, y, z + az)))) continue;
					relax(cur, x + ax, y + ay, z + az, base + (moved == 1 ? 1.0 : 1.414));
				}
				continue;
			}
			boolean inWater = water(x, y, z);
			for (int[] d : DIRS) {
				int nx = x + d[0], nz = z + d[1];
				boolean diag = d[0] != 0 && d[1] != 0;
				if (diag && !(passable(x + d[0], y, z) && passable(x + d[0], y + 1, z) && passable(x, y, z + d[1]) && passable(x, y + 1, z + d[1]))) continue;
				// water slows you down - and where the way goes by jumps (the stomach's acid) it is kept out of as far as possible
				double stepCost = (diag ? 1.414 : 1.0) * (inWater ? (jumps ? 4.0 : 1.6) : 1.0);
				if (standable(nx, y, nz)) {
					relax(cur, nx, y, nz, base + stepCost);
					continue;
				}
				// one block up: room above the head where we stand, and the spot up there is free
				if (passable(x, y + 2, z) && standable(nx, y + 1, nz)) {
					relax(cur, nx, y + 1, nz, base + stepCost + 0.6);
					continue;
				}
				// down: walk off the edge and fall
				if (passable(nx, y, nz) && passable(nx, y + 1, nz)) {
					for (int f = 1; f <= 4; f++) {
						if (!passable(nx, y - f, nz)) break;
						if (standable(nx, y - f, nz)) {
							relax(cur, nx, y - f, nz, base + stepCost + 0.3 * f);
							break;
						}
					}
				}
			}
			// straight up and down in water (swimming)
			if (inWater && standable(x, y + 1, z)) relax(cur, x, y + 1, z, base + 1.4);
			if (water(x, y - 1, z) && standable(x, y - 1, z)) relax(cur, x, y - 1, z, base + 1.2);
			// up and down a ladder or a vine
			if (climb(x, y, z) && standable(x, y + 1, z)) relax(cur, x, y + 1, z, base + 1.3);
			if (climb(x, y - 1, z) && standable(x, y - 1, z)) relax(cur, x, y - 1, z, base + 1.0);
			if (jumps && !inWater) leap(cur, x, y, z, base);
		}
	}

	private void relax(long from, int x, int y, int z, double cost) {
		long k = BlockPos.asLong(x, y, z);
		if (closed.contains(k) || cost >= g.get(k)) return;
		g.put(k, cost);
		parent.put(k, from);
		open.add(new double[] {cost + h(x, y, z) * WEIGHT, Double.longBitsToDouble(k)});
	}

	private void finish(boolean ok) {
		done = true;
		reached = ok;
		List<BlockPos> out = new ArrayList<>();
		long k = best;
		for (int guard = 0; guard < 100_000; guard++) {
			out.add(BlockPos.of(k));
			long p = parent.get(k);
			if (p == k) break;
			k = p;
		}
		Collections.reverse(out);
		path = out;
	}

	/** Room for you at this spot: feet and head free. */
	boolean room(int x, int y, int z) {
		return passable(x, y, z) && passable(x, y + 1, z);
	}

	/** Fly mode: nothing between a and b (checked every third of a block, for your whole body). */
	boolean clear(Vec3 a, Vec3 b) {
		double len = a.distanceTo(b);
		int steps = (int) Math.ceil(len / 0.33);
		for (int i = 1; i < steps; i++) {
			double t = i / (double) steps;
			double x = a.x + (b.x - a.x) * t, y = a.y + (b.y - a.y) * t, z = a.z + (b.z - a.z) * t;
			for (double ox : new double[] {-0.3, 0.3}) {
				for (double oz : new double[] {-0.3, 0.3}) {
					if (!room((int) Math.floor(x + ox), (int) Math.floor(y), (int) Math.floor(z + oz))) return false;
				}
			}
		}
		return true;
	}

	/** Fly mode: from each point straight to the farthest point with nothing in between - the shortest line around the walls. */
	List<Vec3> pullFly(List<BlockPos> nodes) {
		List<Vec3> pts = new ArrayList<>();
		for (BlockPos p : nodes) pts.add(new Vec3(p.getX() + 0.5, p.getY() + 0.12, p.getZ() + 0.5));
		if (pts.size() < 3) return pts;
		List<Vec3> out = new ArrayList<>();
		int i = 0;
		out.add(pts.get(0));
		while (i < pts.size() - 1) {
			int j = Math.min(pts.size() - 1, i + 48);
			while (j > i + 1 && !clear(pts.get(i), pts.get(j))) j--;
			out.add(pts.get(j));
			i = j;
		}
		return out;
	}

	/** Whether you can walk straight from a to b (same height, ground all the way, nothing in the way at feet and head). */
	boolean straight(Vec3 a, Vec3 b) {
		if (Math.abs(a.y - b.y) > 0.01) return false;
		int y = (int) Math.floor(a.y);
		double len = Math.hypot(b.x - a.x, b.z - a.z);
		int steps = (int) Math.ceil(len / 0.3);
		for (int i = 1; i < steps; i++) {
			double t = i / (double) steps;
			double x = a.x + (b.x - a.x) * t, z = a.z + (b.z - a.z) * t;
			// the player is 0.6 wide: check the cells under both edges as well
			for (double ox : new double[] {-0.3, 0, 0.3}) {
				for (double oz : new double[] {-0.3, 0, 0.3}) {
					int bx = (int) Math.floor(x + ox), bz = (int) Math.floor(z + oz);
					if (!standable(bx, y, bz)) return false;
				}
			}
		}
		return true;
	}

	/** Pulls the string tight: from each point, jump to the farthest point that can be walked to straight. */
	List<Vec3> pull(List<Vec3> pts) {
		if (pts.size() < 3) return pts;
		List<Vec3> out = new ArrayList<>();
		int i = 0;
		out.add(pts.get(0));
		while (i < pts.size() - 1) {
			int j = Math.min(pts.size() - 1, i + 24);
			while (j > i + 1 && !straight(pts.get(i), pts.get(j))) j--;
			out.add(pts.get(j));
			i = j;
		}
		return out;
	}

	/** Fewer points: drop the ones that continue in the same direction. */
	static List<Vec3> smooth(List<BlockPos> nodes) {
		List<Vec3> out = new ArrayList<>();
		for (int i = 0; i < nodes.size(); i++) {
			BlockPos p = nodes.get(i);
			if (i > 0 && i < nodes.size() - 1) {
				BlockPos a = nodes.get(i - 1), b = nodes.get(i + 1);
				if (p.getX() - a.getX() == b.getX() - p.getX() && p.getY() - a.getY() == b.getY() - p.getY() && p.getZ() - a.getZ() == b.getZ() - p.getZ()) continue;
			}
			out.add(new Vec3(p.getX() + 0.5, p.getY() + 0.12, p.getZ() + 0.5));
		}
		return out;
	}
}
