package dev.skyattribute.assistant;

import dev.skyattribute.data.ShardData;
import dev.skyattribute.data.Source;
import dev.skyattribute.fusion.CostTable;
import dev.skyattribute.fusion.MutableStock;
import dev.skyattribute.fusion.Playstyle;
import dev.skyattribute.planner.Goal;
import dev.skyattribute.planner.PlanProfile;

import java.util.List;

/**
 * Was der Assistent lesen und (nach "Apply") ändern darf. In der Mod umgesetzt über die Speicher (PlanStore, StockStore,
 * PlaystyleStore), in Tests im Speicher. Ohne Minecraft.
 */
public interface World {
	ShardData data();

	/** Aufwand-Tabelle für den aktuellen Playstyle (wird bei Bedarf gerechnet; nie null). */
	CostTable table();

	PlanProfile profile();

	List<String> profileNames();

	MutableStock stock();

	Playstyle playstyle();

	/** Was die Mod über das SkyBlock-Profil gelesen hat (-1 / leer = nicht gelesen). */
	record Game(String profile, int skyblockLevel, java.util.Map<String, Integer> skills, java.util.Map<String, Integer> slayer, int hunterFortune) {
		public static final Game NONE = new Game(null, -1, java.util.Map.of(), java.util.Map.of(), -1);

		public boolean known() {
			return profile != null || skyblockLevel >= 0 || !skills.isEmpty() || !slayer.isEmpty() || hunterFortune >= 0;
		}
	}

	default Game game() {
		return Game.NONE;
	}

	/**
	 * Was die Mod über Fallen, Milestones und die Jagd dieser Sitzung gelesen hat (Phase 14). {@code known}: das SkyBlock-Profil ist
	 * erkannt (sonst sind Fallen und Milestones leer). Zeiten in Millisekunden, {@code now} = Zeitpunkt der Momentaufnahme.
	 */
	record Hunt(boolean known, String island, List<dev.skyattribute.hunt.Trap> traps, int maxTraps, long toolkitAt, long tabAt,
			List<dev.skyattribute.hunt.Milestones.Row> milestones, long milestonesAt, dev.skyattribute.hunt.HuntSession.Part session,
			java.util.Map<String, dev.skyattribute.hunt.HuntSession.Part> islands, long now, int huntFull) {
		public static final Hunt NONE = new Hunt(false, "", List.of(), 0, 0, 0, List.of(), 0, dev.skyattribute.hunt.HuntSession.Part.ZERO,
				java.util.Map.of(), 0, 0);

		/** Ohne HUNT-Zeile (wie bis 1.0.0-rc.4). */
		public Hunt(boolean known, String island, List<dev.skyattribute.hunt.Trap> traps, int maxTraps, long toolkitAt, long tabAt,
				List<dev.skyattribute.hunt.Milestones.Row> milestones, long milestonesAt, dev.skyattribute.hunt.HuntSession.Part session,
				java.util.Map<String, dev.skyattribute.hunt.HuntSession.Part> islands, long now) {
			this(known, island, traps, maxTraps, toolkitAt, tabAt, milestones, milestonesAt, session, islands, now, 0);
		}

		/** Volle Fallen: einzeln bekannte oder die Zahl der HUNT-Zeile (was größer ist). */
		public int fullCount() {
			int f = 0;
			for (dev.skyattribute.hunt.Trap t : traps) if (t.full()) f++;
			return Math.max(f, huntFull);
		}
	}

	default Hunt hunt() {
		return Hunt.NONE;
	}

	// --- Änderungen (nur über Werkzeuge nach "Apply") ---
	void addGoal(Goal g);

	void pauseGoal(String goalId, boolean paused);

	void deleteGoal(String goalId);

	void setHunterFortune(int value);

	void setHuntingLevel(int level);

	void setActivity(Source.Activity a, boolean enabled);

	void setIsland(String island, boolean enabled);

	void createProfile(String name);

	void switchProfile(String name);

	void renameProfile(String name);

	/** Momentaufnahme für "Undo" (Profile, aktives Profil, Bestand, Playstyle). */
	Object snapshot();

	void restore(Object snapshot);
}
