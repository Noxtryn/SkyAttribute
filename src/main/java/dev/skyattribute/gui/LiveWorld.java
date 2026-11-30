package dev.skyattribute.gui;

import dev.skyattribute.assistant.World;
import dev.skyattribute.config.PlanStore;
import dev.skyattribute.config.PlaystyleStore;
import dev.skyattribute.config.StockStore;
import dev.skyattribute.data.ShardData;
import dev.skyattribute.data.ShardDb;
import dev.skyattribute.data.Source;
import dev.skyattribute.fusion.CostTable;
import dev.skyattribute.fusion.FusionService;
import dev.skyattribute.fusion.MutableStock;
import dev.skyattribute.fusion.Playstyle;
import dev.skyattribute.fusion.Stock;
import dev.skyattribute.planner.Goal;
import dev.skyattribute.planner.PlanProfile;

import java.util.List;

/**
 * Die echte Welt des Assistenten: liest und ändert die Speicher der Mod. Änderungen nur im Hauptthread ("Apply").
 * {@link #frozen()} liefert eine Momentaufnahme zum Lesen im Hintergrund (Antworten rechnen).
 */
final class LiveWorld implements World {
	@Override
	public ShardData data() {
		return ShardDb.get();
	}

	@Override
	public CostTable table() {
		CostTable t = FusionService.table(data(), PlaystyleStore.get());
		return t != null ? t : CostTable.compute(data(), PlaystyleStore.get().copy());
	}

	@Override
	public PlanProfile profile() {
		return PlanStore.active();
	}

	@Override
	public List<String> profileNames() {
		return PlanStore.all().stream().map(p -> p.name).toList();
	}

	@Override
	public MutableStock stock() {
		return StockStore.get();
	}

	@Override
	public Playstyle playstyle() {
		return PlaystyleStore.get();
	}

	@Override
	public World.Game game() {
		return gameNow();
	}

	@Override
	public World.Hunt hunt() {
		return huntNow();
	}

	static World.Hunt huntNow() {
		dev.skyattribute.config.GameStore.State s = dev.skyattribute.config.GameStore.state();
		boolean known = dev.skyattribute.config.GameStore.profile() != null;
		var session = dev.skyattribute.gui.hud.HudState.session();
		return new World.Hunt(known, dev.skyattribute.gui.hud.HudState.islandName(ShardDb.get()), s.traps.active(), s.traps.max(), s.traps.toolkitAt(),
				s.traps.tabAt(), s.milestones.rows(), s.milestones.readAt(), session.total(), session.islands(), System.currentTimeMillis(), s.traps.huntCount());
	}

	static World.Game gameNow() {
		dev.skyattribute.config.GameStore.State s = dev.skyattribute.config.GameStore.state();
		return new World.Game(dev.skyattribute.config.GameStore.profile(), s.skyblockLevel, java.util.Map.copyOf(s.skills),
				java.util.Map.copyOf(s.slayer), s.hunterFortune);
	}

	@Override
	public void addGoal(Goal g) {
		PlanStore.active().goals.add(g);
		PlanStore.changed();
	}

	@Override
	public void pauseGoal(String goalId, boolean paused) {
		PlanStore.active().goals.stream().filter(g -> g.id.equals(goalId)).forEach(g -> g.paused = paused);
		PlanStore.changed();
	}

	@Override
	public void deleteGoal(String goalId) {
		PlanStore.active().goals.removeIf(g -> g.id.equals(goalId));
		PlanStore.changed();
	}

	@Override
	public void setHunterFortune(int value) {
		PlanStore.active().hunterFortune = value;
		PlanStore.changed();
	}

	@Override
	public void setHuntingLevel(int level) {
		PlanStore.active().huntingLevel = level;
		PlanStore.changed();
	}

	@Override
	public void setActivity(Source.Activity a, boolean enabled) {
		if (enabled) PlaystyleStore.get().excludedActivities.remove(a);
		else PlaystyleStore.get().excludedActivities.add(a);
		PlaystyleStore.changed();
	}

	@Override
	public void setIsland(String island, boolean enabled) {
		if (enabled) PlaystyleStore.get().excludedIslands.remove(island);
		else PlaystyleStore.get().excludedIslands.add(island);
		PlaystyleStore.changed();
	}

	@Override
	public void createProfile(String name) {
		PlanStore.create(name);
	}

	@Override
	public void switchProfile(String name) {
		PlanStore.all().stream().filter(p -> p.name.equals(name)).findFirst().ifPresent(PlanStore::switchTo);
	}

	@Override
	public void renameProfile(String name) {
		PlanStore.rename(PlanStore.active(), name);
	}

	private record Snap(Object plans, Stock stock, Playstyle playstyle) {}

	@Override
	public Object snapshot() {
		return new Snap(PlanStore.snapshot(), StockStore.get().snapshot(), PlaystyleStore.get().copy());
	}

	@Override
	public void restore(Object snapshot) {
		Snap s = (Snap) snapshot;
		PlanStore.restore(s.plans);
		StockStore.get().restore(s.stock);
		PlaystyleStore.restore(s.playstyle);
	}

	/** Momentaufnahme zum Lesen im Hintergrund (Kopien; Änderungen darauf sind verboten). */
	World frozen() {
		ShardData d = data();
		PlanProfile prof = PlanProfile.fromJson(PlanStore.active().toJson());
		Stock.Simple stock = (Stock.Simple) StockStore.get().snapshot();
		Playstyle ps = PlaystyleStore.get().copy();
		List<String> names = profileNames();
		CostTable ready = FusionService.table(d, PlaystyleStore.get());
		World.Game game = gameNow();
		World.Hunt hunt = huntNow();
		return new World() {
			@Override
			public World.Game game() {
				return game;
			}

			@Override
			public World.Hunt hunt() {
				return hunt;
			}

			private CostTable table = ready;

			@Override
			public ShardData data() {
				return d;
			}

			@Override
			public CostTable table() {
				if (table == null) table = CostTable.compute(d, ps);
				return table;
			}

			@Override
			public PlanProfile profile() {
				return prof;
			}

			@Override
			public List<String> profileNames() {
				return names;
			}

			@Override
			public MutableStock stock() {
				return stock;
			}

			@Override
			public Playstyle playstyle() {
				return ps;
			}

			private UnsupportedOperationException ro() {
				return new UnsupportedOperationException("read only");
			}

			@Override
			public void addGoal(Goal g) {
				throw ro();
			}

			@Override
			public void pauseGoal(String goalId, boolean paused) {
				throw ro();
			}

			@Override
			public void deleteGoal(String goalId) {
				throw ro();
			}

			@Override
			public void setHunterFortune(int value) {
				throw ro();
			}

			@Override
			public void setHuntingLevel(int level) {
				throw ro();
			}

			@Override
			public void setActivity(Source.Activity a, boolean enabled) {
				throw ro();
			}

			@Override
			public void setIsland(String island, boolean enabled) {
				throw ro();
			}

			@Override
			public void createProfile(String name) {
				throw ro();
			}

			@Override
			public void switchProfile(String name) {
				throw ro();
			}

			@Override
			public void renameProfile(String name) {
				throw ro();
			}

			@Override
			public Object snapshot() {
				throw ro();
			}

			@Override
			public void restore(Object snapshot) {
				throw ro();
			}
		};
	}
}
