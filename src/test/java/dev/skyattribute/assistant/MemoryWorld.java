package dev.skyattribute.assistant;

import dev.skyattribute.data.ShardData;
import dev.skyattribute.data.Source;
import dev.skyattribute.fusion.CostTable;
import dev.skyattribute.fusion.MutableStock;
import dev.skyattribute.fusion.Playstyle;
import dev.skyattribute.fusion.Stock;
import dev.skyattribute.planner.Goal;
import dev.skyattribute.planner.PlanProfile;

import java.util.ArrayList;
import java.util.List;

/** World im Speicher für Tests. */
final class MemoryWorld implements World {
	final ShardData data;
	final List<PlanProfile> profiles = new ArrayList<>();
	PlanProfile active;
	Stock.Simple stock = new Stock.Simple();
	Playstyle playstyle = new Playstyle();
	World.Game game = World.Game.NONE;
	/** Phase 14: gelesene Fallen, Milestones und die Jagd dieser Sitzung (leer = nichts gelesen). */
	World.Hunt hunt = World.Hunt.NONE;

	@Override
	public World.Hunt hunt() {
		return hunt;
	}

	@Override
	public World.Game game() {
		return game;
	}
	private CostTable table;
	private String tableKey = "";

	MemoryWorld(ShardData data) {
		this.data = data;
		active = new PlanProfile("Main goals");
		profiles.add(active);
	}

	@Override
	public ShardData data() {
		return data;
	}

	@Override
	public CostTable table() {
		if (table == null || !tableKey.equals(playstyle.key())) {
			table = CostTable.compute(data, playstyle);
			tableKey = playstyle.key();
		}
		return table;
	}

	@Override
	public PlanProfile profile() {
		return active;
	}

	@Override
	public List<String> profileNames() {
		return profiles.stream().map(p -> p.name).toList();
	}

	@Override
	public MutableStock stock() {
		return stock;
	}

	@Override
	public Playstyle playstyle() {
		return playstyle;
	}

	@Override
	public void addGoal(Goal g) {
		active.goals.add(g);
	}

	@Override
	public void pauseGoal(String goalId, boolean paused) {
		active.goals.stream().filter(g -> g.id.equals(goalId)).forEach(g -> g.paused = paused);
	}

	@Override
	public void deleteGoal(String goalId) {
		active.goals.removeIf(g -> g.id.equals(goalId));
	}

	@Override
	public void setHunterFortune(int value) {
		active.hunterFortune = value;
	}

	@Override
	public void setHuntingLevel(int level) {
		active.huntingLevel = level;
	}

	@Override
	public void setActivity(Source.Activity a, boolean enabled) {
		if (enabled) playstyle.excludedActivities.remove(a);
		else playstyle.excludedActivities.add(a);
	}

	@Override
	public void setIsland(String island, boolean enabled) {
		if (enabled) playstyle.excludedIslands.remove(island);
		else playstyle.excludedIslands.add(island);
	}

	@Override
	public void createProfile(String name) {
		active = new PlanProfile(name);
		profiles.add(active);
	}

	@Override
	public void switchProfile(String name) {
		profiles.stream().filter(p -> p.name.equals(name)).findFirst().ifPresent(p -> active = p);
	}

	@Override
	public void renameProfile(String name) {
		active.name = name;
	}

	private record Snap(List<String> profiles, String active, Stock.Simple stock, Playstyle playstyle) {}

	@Override
	public Object snapshot() {
		return new Snap(profiles.stream().map(PlanProfile::toJson).toList(), active.name, stock.copy(), playstyle.copy());
	}

	@Override
	public void restore(Object snapshot) {
		Snap s = (Snap) snapshot;
		profiles.clear();
		for (String j : s.profiles) profiles.add(PlanProfile.fromJson(j));
		active = profiles.stream().filter(p -> p.name.equals(s.active)).findFirst().orElse(profiles.get(0));
		stock = s.stock.copy();
		playstyle = s.playstyle.copy();
	}
}
