package dev.skyattribute.read;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.phys.AABB;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Sucht nach dem Platzieren einer Falle ihr Objekt in der Welt: Taucht innerhalb von vier Sekunden ein neues Objekt (kein Spieler,
 * Item, Geschoss oder Mob; ein Rüstungsständer oder Display ist möglich) im Umkreis von sechs Blöcken auf, ist das die Falle, und
 * ihre Stelle ersetzt die des Spielers. Sonst bleibt die Stelle des Spielers. Was gefunden wurde (oder dass nichts kam), geht
 * einmal je Objektart in den learn-Ordner. Nur Lesen: es wird nichts angefasst. Annahme: die Falle ist ein Objekt; das Spiel
 * hat das noch nicht bestätigt.
 */
final class TrapWatch {
	private static final int TICKS = 80;
	private static final double RADIUS = 6;
	private static final Set<Integer> BEFORE = new HashSet<>();
	private static long trapId;
	private static int left;

	private TrapWatch() {}

	/** Beginnt die Suche: merkt sich, was jetzt schon in der Nähe steht. */
	static void start(Minecraft mc, long id) {
		trapId = id;
		left = TICKS;
		BEFORE.clear();
		for (Entity e : near(mc)) BEFORE.add(e.getId());
	}

	/** Aus dem Client-Tick (nur in den vier Sekunden nach dem Platzieren etwas zu tun). */
	static void tick(Minecraft mc) {
		if (trapId == 0) return;
		if (mc.player == null || mc.level == null) {
			trapId = 0;
			return;
		}
		Entity best = null;
		double bd = Double.MAX_VALUE;
		for (Entity e : near(mc)) {
			if (BEFORE.contains(e.getId()) || !candidate(e)) continue;
			double d = e.distanceToSqr(mc.player);
			if (d < bd) {
				bd = d;
				best = e;
			}
		}
		if (best != null) {
			BlockPos p = best.blockPosition();
			HuntApplier.position(trapId, p.getX(), p.getY(), p.getZ());
			String type = String.valueOf(BuiltInRegistries.ENTITY_TYPE.getKey(best.getType()));
			if (HuntApplier.learning()) Learn.write("trap-object", "found|" + type, "A new object appeared " + String.format(java.util.Locale.ROOT, "%.1f", Math.sqrt(bd))
					+ " blocks from the player after the chat line:\ntype: " + type + "\nname: " + best.getName().getString() + "\n", GameReader.names(mc));
			trapId = 0;
			return;
		}
		if (--left <= 0) {
			if (HuntApplier.learning()) Learn.write("trap-object", "none", "No new object (armor stand, display, ...) appeared within " + (int) RADIUS
					+ " blocks of the player in 4 s after the chat line. The player position is used.\n", GameReader.names(mc));
			trapId = 0;
		}
	}

	private static List<Entity> near(Minecraft mc) {
		List<Entity> out = new ArrayList<>();
		if (mc.player == null || mc.level == null) return out;
		AABB box = mc.player.getBoundingBox().inflate(RADIUS);
		for (Entity e : mc.level.getEntities(mc.player, box)) if (e.distanceToSqr(mc.player) <= RADIUS * RADIUS) out.add(e);
		return out;
	}

	private static boolean candidate(Entity e) {
		if (e instanceof Player || e instanceof ItemEntity || e instanceof ExperienceOrb || e instanceof Projectile) return false;
		return !(e instanceof LivingEntity) || e instanceof ArmorStand;
	}
}
