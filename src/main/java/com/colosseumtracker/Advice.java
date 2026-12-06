package com.colosseumtracker;

import java.util.ArrayList;
import java.util.List;
import lombok.Value;

/**
 * "What to work on": a few figures about finished runs, worst first. Each one is only given once there are enough runs
 * behind it.
 */
public class Advice
{
	private static final int MIN_REACHED = 20;
	private static final int MIN_DEATHS = 5;
	private static final int MIN_GROUP = 20;
	private static final int MIN_WEEK = 10;
	private static final double MIN_DIFFERENCE = 0.05;
	private static final long SAME_SESSION_MS = 60 * 60 * 1000L;
	private static final long WEEK_MS = 7 * 24 * 60 * 60 * 1000L;
	private static final int WALLS = 2;

	@Value
	public static class Insight
	{
		/** A few words, such as "Wave 11". */
		String title;
		/** The figure, such as "21% die". */
		String value;
		/** The whole story, for a hover tip. */
		String detail;
		boolean bad;
	}

	public static List<Insight> of(List<Run> history)
	{
		List<Run> runs = Stats.counted(history);
		List<Insight> out = new ArrayList<>();
		walls(runs, out);
		afterDeath(runs, out);
		lastWeek(runs, out);
		return out;
	}

	private static void walls(List<Run> runs, List<Insight> out)
	{
		Stats stats = Stats.of(runs);
		List<Integer> waves = new ArrayList<>();
		for (int wave = 1; wave < stats.waves.length; wave++)
		{
			if (stats.waves[wave].reached >= MIN_REACHED && stats.waves[wave].deaths >= MIN_DEATHS)
			{
				waves.add(wave);
			}
		}
		waves.sort((a, b) -> Double.compare(stats.waves[b].deathRate(), stats.waves[a].deathRate()));
		for (int wave : waves.subList(0, Math.min(WALLS, waves.size())))
		{
			Stats.WaveRow row = stats.waves[wave];
			String name = wave == RunTracker.SOL_WAVE ? "Sol" : "Wave " + wave;
			String detail = row.deaths + " deaths in the " + row.reached + " runs that reached it.";
			int[] groups = new int[Stats.DEATH_TIME_NAMES.length];
			int timed = 0;
			for (Run run : runs)
			{
				if (run.getOutcome() == Run.Outcome.DIED && run.lastWaveNumber() == wave && run.getDeathSecondsIntoWave() >= 0)
				{
					groups[Stats.deathTimeGroup(run.getDeathSecondsIntoWave())]++;
					timed++;
				}
			}
			if (timed >= MIN_DEATHS)
			{
				int most = 0;
				for (int i = 1; i < groups.length; i++)
				{
					most = groups[i] > groups[most] ? i : most;
				}
				detail += " Most often " + Stats.DEATH_TIME_NAMES[most].toLowerCase() + " in (" + groups[most] + " of " + timed
					+ " timed).";
			}
			out.add(new Insight(name, percent(row.deathRate()) + " die", detail, true));
		}
	}

	/** How the next run of the same session goes after a death, against after anything else. */
	private static void afterDeath(List<Run> runs, List<Insight> out)
	{
		int[] total = new int[2];
		int[] kills = new int[2];
		for (int i = 1; i < runs.size(); i++)
		{
			Run before = runs.get(i - 1);
			Run run = runs.get(i);
			if (before.getEnded() <= 0 || run.getStarted() - before.getEnded() > SAME_SESSION_MS)
			{
				continue;
			}
			int group = before.getOutcome() == Run.Outcome.DIED ? 0 : 1;
			total[group]++;
			kills[group] += run.getOutcome() == Run.Outcome.COMPLETED ? 1 : 0;
		}
		if (total[0] < MIN_GROUP || total[1] < MIN_GROUP)
		{
			return;
		}
		double after = (double) kills[0] / total[0];
		double otherwise = (double) kills[1] / total[1];
		if (Math.abs(after - otherwise) >= MIN_DIFFERENCE)
		{
			out.add(new Insight("After a death", percent(after) + " vs " + percent(otherwise),
				"Within an hour of a death the next run is a Sol kill " + percent(after) + " of the time, against "
					+ percent(otherwise) + " after other runs.", after < otherwise));
		}
	}

	/** The seven days up to the latest run, against the seven before them. */
	private static void lastWeek(List<Run> runs, List<Insight> out)
	{
		if (runs.isEmpty())
		{
			return;
		}
		long latest = runs.get(runs.size() - 1).getStarted();
		int[] total = new int[2];
		int[] kills = new int[2];
		for (Run run : runs)
		{
			long age = latest - run.getStarted();
			if (age >= 2 * WEEK_MS)
			{
				continue;
			}
			int group = age < WEEK_MS ? 0 : 1;
			total[group]++;
			kills[group] += run.getOutcome() == Run.Outcome.COMPLETED ? 1 : 0;
		}
		if (total[0] >= MIN_WEEK && total[1] >= MIN_WEEK)
		{
			double now = (double) kills[0] / total[0];
			double before = (double) kills[1] / total[1];
			out.add(new Insight("Last 7 days", percent(now) + " vs " + percent(before),
				"Sol kills in " + kills[0] + " of " + total[0] + " runs, against " + kills[1] + " of " + total[1]
					+ " in the 7 days before.", now < before));
		}
	}

	private static String percent(double share)
	{
		return Math.round(share * 100) + "%";
	}
}
