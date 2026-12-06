package com.colosseumtracker;

import java.util.ArrayList;
import java.util.List;
import lombok.Data;

/** One Colosseum attempt. Plain data, stored as JSON. */
@Data
public class Run
{
	public enum Outcome
	{
		IN_PROGRESS, COMPLETED, CASHED_OUT, DIED, TELEPORTED, LEFT
	}

	@Data
	public static class Wave
	{
		private int number;
		/** Seconds, from the game's completion message; 0 if the wave was not completed. */
		private double seconds;
		/** Hitpoints when the wave started, -1 if unknown. */
		private int hpIn = -1;
		/** -1 if unknown (imported runs). */
		private int damageTaken;
		private transient int startTick;
		private boolean completed;
		/** The modifier picked before this wave, null if unknown. */
		private String modifier;
		/** What was offered when it was picked, null if unknown. */
		private List<String> offered;
		/** Attacks on you a protection prayer could block, and how many you prayed right; -1 if unknown. */
		private int attacks = -1;
		private int prayedRight = -1;
		/** What made the wave's spawn notable, null if unknown. */
		private List<String> tags;
		/** The key this wave's recording is saved under, 0 if there is none. */
		private long recording;
		/** How the fight with Sol went; null for other waves or without a recording. */
		private Replay.Sol sol;
		/** The wave as it began: you as 0, x, y, then each enemy as id, x, y. Null if unknown. */
		private List<int[]> spawn;
	}

	@Data
	public static class Hit
	{
		private final int secondsIntoWave;
		private final int damage;
		/** Who probably dealt it, null if unknown. */
		private String by;
		/** For a hit that got through a wrong prayer: the prayer that would have stopped it, and the one showing. */
		private String needed;
		private String had;
		private boolean offPrayer;
		private transient int tick;
	}

	/** A hit taken because the right protection prayer was not up. */
	@Data
	public static class Slip
	{
		private final int wave;
		private final int secondsIntoWave;
		private final int damage;
		private final String enemy;
		/** The prayer that would have stopped it, null when two enemies fit. */
		private final String needed;
		/** The protection prayer that was showing, null for none. */
		private final String had;
	}

	@Data
	public static class GearItem
	{
		private final String name;
		private final int quantity;
		/** Value of the whole stack when seen. */
		private final long value;
		/** The game's item id, 0 if unknown. */
		private int id;
	}

	@Data
	public static class Supply
	{
		private final String name;
		/** Doses for potions, otherwise items. */
		private final double units;
		private final long gp;
		/** True if the units are potion doses or jewellery charges. */
		private final boolean dosed;
	}

	/** Epoch milliseconds. */
	private long started;
	private long ended;
	private Outcome outcome = Outcome.IN_PROGRESS;
	private final List<Wave> waves = new ArrayList<>();
	/** Total time from the game's message, for completed runs. */
	private double totalSeconds;
	private int killCount;
	private int deathSecondsIntoWave;
	/** For a teleport-out: how long you were in the unfinished wave. */
	private int leftSecondsIntoWave;
	/** Set by you: kept in the list but left out of all figures. */
	private boolean excluded;
	/** Seconds spent between waves, -1 if unknown. */
	private double betweenSeconds = -1;
	/** Value of the supplies used, -1 if unknown. */
	private long supplyGp = -1;
	private List<Supply> supplies = new ArrayList<>();
	/** Hits that got through a wrong prayer, all run long; null if never worked out. */
	private List<Slip> slips;
	/** What you carried into wave 1 that could be worn. */
	private List<GearItem> gear = new ArrayList<>();
	/** A short name for the armour set, null if unknown. */
	private String setup;
	/** Your own note, shown among gear changes. */
	private String note;
	/** The last few hits taken before a death. */
	private List<Hit> lastHits = new ArrayList<>();
	private long lootValue;
	private final List<String> loot = new ArrayList<>();
	private long deathFee;
	/** The account that played it, null for runs saved before accounts were told apart. */
	private String account;
	/** True when recording began after wave 1, so earlier waves are missing. */
	private boolean partial;

	/** Waves 2 to 11 cleared before their reinforcements arrive, about 39 seconds in. */
	public static boolean isSkip(Wave wave)
	{
		return wave.isCompleted() && wave.getNumber() > 1 && wave.getNumber() < RunTracker.SOL_WAVE
			&& wave.getSeconds() > 0 && wave.getSeconds() < 39;
	}

	public Wave currentWave()
	{
		return waves.isEmpty() ? null : waves.get(waves.size() - 1);
	}

	public int lastWaveNumber()
	{
		Wave w = currentWave();
		return w == null ? 0 : w.getNumber();
	}

	/** Time of the run: the game's total when known, otherwise completed waves plus the time spent in the last one. */
	public double durationSeconds()
	{
		if (totalSeconds > 0)
		{
			return totalSeconds;
		}
		double sum = 0;
		for (Wave w : waves)
		{
			sum += w.getSeconds();
		}
		return sum + (outcome == Outcome.DIED ? deathSecondsIntoWave : 0)
			+ (outcome == Outcome.TELEPORTED ? leftSecondsIntoWave : 0);
	}

	/** Loot less the death fee and, where known, the supplies. */
	public long profit()
	{
		return lootValue - deathFee - Math.max(0, supplyGp);
	}
}
