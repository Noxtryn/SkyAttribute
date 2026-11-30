package dev.skyattribute.gui.guide;

// Übernommen aus SkyGlass (dev.skyglass.nav.Sight, MIT, gleicher Autor; Freigabe Phase 12). Sicht unverändert bis auf das Paket.

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;

/**
 * Whether a block can be seen from a spot (1.59.25): "close to it" is not "at it" - a vein behind two blocks of rock was counted as
 * reached, and the path ended at the wall instead of going round through the entrance. A block is seen when a straight line from the
 * eye to one of its open sides passes through free cells only (looked at every fifth of a block).
 */
public final class Sight {
	private Sight() {
	}

	/** Which cells have nothing to bump into. */
	public interface Cells {
		boolean passable(int x, int y, int z);
	}

	/** The world itself, asked block by block (for the few checks of a tick; a search brings its own, remembered cells). */
	public static Cells of(ClientLevel level) {
		BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
		return (x, y, z) -> level.getBlockState(m.set(x, y, z)).getCollisionShape(level, m).isEmpty();
	}

	/** Whether an eye at (ex, ey, ez) sees one of the open sides of {@code block}. */
	public static boolean sees(Cells c, double ex, double ey, double ez, BlockPos block) {
		for (Direction d : Direction.values()) {
			BlockPos n = block.relative(d);
			if (!c.passable(n.getX(), n.getY(), n.getZ())) continue; // this side is closed
			if (open(c, ex, ey, ez, n.getX(), n.getY(), n.getZ())) return true;
		}
		return false;
	}

	/** A straight line from the eye to the middle of the free cell (nx, ny, nz), through free cells only. */
	private static boolean open(Cells c, double ex, double ey, double ez, int nx, int ny, int nz) {
		double dx = nx + 0.5 - ex, dy = ny + 0.5 - ey, dz = nz + 0.5 - ez;
		int steps = (int) Math.ceil(Math.sqrt(dx * dx + dy * dy + dz * dz) / 0.2);
		for (int i = 1; i < steps; i++) {
			double t = i / (double) steps;
			int x = (int) Math.floor(ex + dx * t), y = (int) Math.floor(ey + dy * t), z = (int) Math.floor(ez + dz * t);
			if (x == nx && y == ny && z == nz) return true; // in the free cell at the block's side
			if (!c.passable(x, y, z)) return false;
		}
		return true;
	}
}
