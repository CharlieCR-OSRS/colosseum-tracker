package com.colosseumtracker;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Figures worked out from finished runs. Excluded runs are left out of all of them. */
public class Stats
{
	/** Each wave's fastest clear in seconds, by wave number; Double.MAX_VALUE if never cleared. */
	public final double[] best = unset();
	/** When each of those was set, in epoch milliseconds. */
	public final long[] bestWhen = new long[13];

	private static double[] unset()
	{
		double[] out = new double[13];
		java.util.Arrays.fill(out, Double.MAX_VALUE);
		return out;
	}

	private void bests(List<Run> runs)
	{
		for (Run r : counted(runs))
		{
			for (Run.Wave w : r.getWaves())
			{
				int n = w.getNumber();
				if (w.isCompleted() && !r.isPartial() && w.getSeconds() > 0 && n >= 1 && n <= 12 && w.getSeconds() < best[n])
				{
					best[n] = w.getSeconds();
					bestWhen[n] = r.getStarted();
				}
			}
		}
	}

	private static final String RALOS = "tonalztics of ralos";
	private static final String[] UNIQUES = {
		"Sunfire fanatic helm", "Sunfire fanatic cuirass", "Sunfire fanatic chausses", "Echo crystal",
		"Tonalztics of ralos"
	};
	private static final Pattern LOOT_LINE = Pattern.compile("^(\\d+) x (.+)$");
	/** Upper ends, in seconds, of the "how far into the wave" groups. */
	private static final int[] DEATH_TIME_ENDS = {30, 60, 120, Integer.MAX_VALUE};
	public static final String[] DEATH_TIME_NAMES = {"Under 30s", "30s to 1m", "1m to 2m", "Over 2m"};

	public static class WaveRow
	{
		public int reached;
		public int deaths;

		public double deathRate()
		{
			return reached == 0 ? 0 : (double) deaths / reached;
		}
	}

	public static class Chests
	{
		public int count;
		public long total;

		public long average()
		{
			return count == 0 ? 0 : total / count;
		}
	}

	public static class Ending
	{
		public int runs;
		public long profit;

		public long average()
		{
			return runs == 0 ? 0 : profit / runs;
		}
	}

	public static class Modifier
	{
		/** Times it was picked. */
		public int picks;
		/** Waves played while it was active. */
		public int waves;
		public int deaths;

		public double deathRate()
		{
			return waves == 0 ? 0 : (double) deaths / waves;
		}
	}

	public static class Group
	{
		public int waves;
		public int deaths;
		public int damage;
		/** Waves whose damage is known. */
		public int damageWaves;
		public int attacks;
		public int right;
	}

	public static class Unique
	{
		public int count;
		/** Epoch milliseconds of the run that gave the first one. */
		public long first;
	}

	public int runs;
	public int kills;
	public int deaths;
	public int teleports;
	public int reachedSol;
	/** Index is the wave number, 1 to 12. */
	public final WaveRow[] waves = new WaveRow[RunTracker.SOL_WAVE + 1];
	public final int[] deathTimes = new int[DEATH_TIME_ENDS.length];
	/** Deaths whose time into the wave is known. */
	public int timedDeaths;
	/** Claimed chests by the number of waves cleared. */
	public final Map<Integer, Chests> chests = new java.util.TreeMap<>();
	public final Map<String, Unique> uniques = new LinkedHashMap<>();
	public int killsSinceRalos;
	/** Damage taken off prayer, by enemy, over the runs where it was worked out. */
	public final Map<String, Integer> slipDamage = new java.util.TreeMap<>();
	/** Death fees by armour set; "profit" holds the total paid. */
	public final Map<String, Ending> setups = new java.util.TreeMap<>();
	public final Map<String, Group> tags = new java.util.TreeMap<>();
	/** Index is the wave number. */
	public final Group[] prayer = new Group[RunTracker.SOL_WAVE + 1];
	/** Who probably dealt the final hit, by deaths, for deaths where it is known. */
	public final Map<String, Integer> finalHits = new java.util.TreeMap<>();
	/** Time inside, and the profit of the runs that time covers. */
	public double seconds;
	public long supplyGp;
	/** Runs whose supplies are known. */
	public int runsWithSupplies;
	public long timedProfit;
	public int skips;
	public int runsWithSkips;
	public final Map<Run.Outcome, Ending> endings = new java.util.EnumMap<>(Run.Outcome.class);
	public final Map<String, Modifier> modifiers = new java.util.TreeMap<>();
	public boolean hasRalos;

	public long profitPerHour()
	{
		return seconds <= 0 ? 0 : Math.round(timedProfit / (seconds / 3600));
	}

	public static int deathTimeGroup(int secondsIntoWave)
	{
		int group = 0;
		while (secondsIntoWave >= DEATH_TIME_ENDS[group])
		{
			group++;
		}
		return group;
	}

	public double successRate()
	{
		return runs == 0 ? 0 : (double) kills / runs;
	}

	public double solKillRate()
	{
		return reachedSol == 0 ? 0 : (double) kills / reachedSol;
	}

	private void addWaves(Run run)
	{
		for (Run.Wave wave : run.getWaves())
		{
			if (wave.getNumber() < 1 || wave.getNumber() > RunTracker.SOL_WAVE)
			{
				continue;
			}
			boolean died = run.getOutcome() == Run.Outcome.DIED && wave == run.currentWave();
			if (wave.getAttacks() > 0)
			{
				prayer[wave.getNumber()].attacks += wave.getAttacks();
				prayer[wave.getNumber()].right += wave.getPrayedRight();
			}
			if (wave.getTags() == null)
			{
				continue;
			}
			for (String tag : wave.getTags())
			{
				Group g = tags.computeIfAbsent(tag, k -> new Group());
				g.waves++;
				g.deaths += died ? 1 : 0;
				if (wave.getDamageTaken() >= 0)
				{
					g.damage += wave.getDamageTaken();
					g.damageWaves++;
				}
				if (wave.getAttacks() > 0)
				{
					g.attacks += wave.getAttacks();
					g.right += wave.getPrayedRight();
				}
			}
		}
	}

	/** Picks stay active for the rest of the run, so only runs known from wave 1 are used. */
	private void addModifiers(Run run)
	{
		if (run.getWaves().isEmpty() || run.getWaves().get(0).getModifier() == null)
		{
			return;
		}
		java.util.Set<String> active = new java.util.LinkedHashSet<>();
		for (Run.Wave wave : run.getWaves())
		{
			if (wave.getModifier() != null)
			{
				active.add(wave.getModifier());
				modifiers.computeIfAbsent(wave.getModifier(), k -> new Modifier()).picks++;
			}
			boolean died = run.getOutcome() == Run.Outcome.DIED && wave == run.currentWave();
			for (String name : active)
			{
				Modifier m = modifiers.get(name);
				m.waves++;
				m.deaths += died ? 1 : 0;
			}
		}
	}

	/** The tally name for a final hit; the two sides of a two-way match are put in one order. */
	private static String finalHitName(String by)
	{
		if (by == null)
		{
			return "no match";
		}
		if (!by.contains(" or "))
		{
			return by.replace("likely ", "");
		}
		String[] two = by.replace("?", "").split(" or ");
		java.util.Arrays.sort(two);
		return two[0] + " / " + two[1];
	}

	/** @param history runs in the order they were played */
	public static Stats of(List<Run> history)
	{
		Stats s = new Stats();
		s.bests(history);
		for (int i = 0; i < s.waves.length; i++)
		{
			s.waves[i] = new WaveRow();
			s.prayer[i] = new Group();
		}
		for (Run run : counted(history))
		{
			s.add(run);
		}
		return s;
	}

	public static List<Run> counted(List<Run> history)
	{
		List<Run> out = new ArrayList<>();
		for (Run run : history)
		{
			if (!run.isExcluded())
			{
				out.add(run);
			}
		}
		return out;
	}

	private void add(Run run)
	{
		runs++;
		int last = Math.min(run.lastWaveNumber(), RunTracker.SOL_WAVE);
		for (int wave = 1; wave <= last; wave++)
		{
			waves[wave].reached++;
		}
		reachedSol += last == RunTracker.SOL_WAVE ? 1 : 0;
		if (run.getOutcome() == Run.Outcome.DIED && last > 0)
		{
			deaths++;
			waves[last].deaths++;
			if (!run.getLastHits().isEmpty())
			{
				String by = run.getLastHits().get(run.getLastHits().size() - 1).getBy();
				finalHits.merge(finalHitName(by), 1, Integer::sum);
			}
			if (run.getDeathSecondsIntoWave() >= 0)
			{
				deathTimes[deathTimeGroup(run.getDeathSecondsIntoWave())]++;
				timedDeaths++;
			}
		}
		teleports += run.getOutcome() == Run.Outcome.TELEPORTED ? 1 : 0;
		if (run.durationSeconds() > 0)
		{
			seconds += run.durationSeconds();
			timedProfit += run.profit();
		}
		if (run.getSupplyGp() >= 0)
		{
			supplyGp += run.getSupplyGp();
			runsWithSupplies++;
		}
		long skipped = run.getWaves().stream().filter(Run::isSkip).count();
		skips += skipped;
		runsWithSkips += skipped > 0 ? 1 : 0;
		Ending ending = endings.computeIfAbsent(run.getOutcome(), k -> new Ending());
		ending.runs++;
		ending.profit += run.profit();
		addModifiers(run);
		if (run.getSlips() != null)
		{
			for (Run.Slip slip : run.getSlips())
			{
				slipDamage.merge(slip.getEnemy().contains(" or ") ? "one of two" : slip.getEnemy(), slip.getDamage(), Integer::sum);
			}
		}
		addWaves(run);
		if (run.getDeathFee() > 0)
		{
			Ending paid = setups.computeIfAbsent(run.getSetup() == null ? "Unknown" : run.getSetup(), k -> new Ending());
			paid.runs++;
			paid.profit += run.getDeathFee();
		}
		if (run.getOutcome() == Run.Outcome.COMPLETED)
		{
			kills++;
			killsSinceRalos++;
		}
		if (run.getLootValue() > 0 || !run.getLoot().isEmpty())
		{
			int cleared = 0;
			for (Run.Wave wave : run.getWaves())
			{
				cleared = wave.isCompleted() ? wave.getNumber() : cleared;
			}
			Chests chest = chests.computeIfAbsent(cleared, k -> new Chests());
			chest.count++;
			chest.total += run.getLootValue();
		}
		for (String line : run.getLoot())
		{
			Matcher m = LOOT_LINE.matcher(line);
			if (!m.find())
			{
				continue;
			}
			String name = m.group(2).toLowerCase(Locale.ENGLISH);
			for (String unique : UNIQUES)
			{
				if (name.startsWith(unique.toLowerCase(Locale.ENGLISH)))
				{
					Unique u = uniques.computeIfAbsent(unique, k -> new Unique());
					u.count += Integer.parseInt(m.group(1));
					u.first = u.first == 0 ? run.getStarted() : u.first;
				}
			}
			if (name.startsWith(RALOS))
			{
				hasRalos = true;
				killsSinceRalos = 0;
			}
		}
	}
}
