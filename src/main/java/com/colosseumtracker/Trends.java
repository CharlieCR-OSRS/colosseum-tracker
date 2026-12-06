package com.colosseumtracker;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/** How runs have changed over time. Excluded runs are left out. */
public class Trends
{
	/** Kills in the "recent median" line. */
	public static final int MEDIAN_OF = 10;
	/** Most kills compared on each side of "early against recent". */
	private static final int COMPARED = 20;

	public static class Day
	{
		public int runs;
		public int kills;
		public int deaths;
		public long profit;
	}

	/** Total time of each full Sol kill, oldest first. */
	public double[] killTimes = new double[0];
	/** The median of the last {@link #MEDIAN_OF} kill times at each kill. */
	public double[] recentMedian = new double[0];
	/** How many kills are on each side of the comparison; 0 when there are too few. */
	public int compared;
	/** Median seconds per wave (index 1 to 12) in the first and the latest kills; 0 when unknown. */
	public final double[] earlyWaves = new double[RunTracker.SOL_WAVE + 1];
	public final double[] recentWaves = new double[RunTracker.SOL_WAVE + 1];
	public final TreeMap<LocalDate, Day> days = new TreeMap<>();
	/** Median seconds between waves in the first and the latest kills; 0 when unknown. */
	public double earlyBetween;
	public double recentBetween;
	/** Wave skips in the latest kills compared. */
	public int recentSkips;
	/** Loot less death fees, added up run by run. */
	public double[] runningProfit = new double[0];

	public static Trends of(List<Run> history, ZoneId zone)
	{
		Trends t = new Trends();
		List<Run> runs = Stats.counted(history);
		List<Run> kills = new ArrayList<>();
		t.runningProfit = new double[runs.size()];
		long total = 0;
		for (int i = 0; i < runs.size(); i++)
		{
			Run run = runs.get(i);
			total += run.profit();
			t.runningProfit[i] = total;
			Day day = t.days.computeIfAbsent(Instant.ofEpochMilli(run.getStarted()).atZone(zone).toLocalDate(),
				k -> new Day());
			day.runs++;
			day.profit += run.profit();
			day.deaths += run.getOutcome() == Run.Outcome.DIED ? 1 : 0;
			if (run.getOutcome() == Run.Outcome.COMPLETED)
			{
				day.kills++;
				if (!run.isPartial() && run.getTotalSeconds() > 0)
				{
					kills.add(run);
				}
			}
		}
		t.killTimes = kills.stream().mapToDouble(Run::getTotalSeconds).toArray();
		t.recentMedian = new double[t.killTimes.length];
		for (int i = 0; i < t.killTimes.length; i++)
		{
			t.recentMedian[i] = median(Arrays.copyOfRange(t.killTimes, Math.max(0, i + 1 - MEDIAN_OF), i + 1));
		}
		List<Run> timed = new ArrayList<>();
		for (Run run : kills)
		{
			if (run.getWaves().stream().anyMatch(w -> w.getSeconds() > 0))
			{
				timed.add(run);
			}
		}
		double[] between = kills.stream().mapToDouble(Run::getBetweenSeconds).filter(s -> s > 0).toArray();
		int sides = Math.min(COMPARED, between.length / 2);
		if (sides > 0)
		{
			t.earlyBetween = median(Arrays.copyOfRange(between, 0, sides));
			t.recentBetween = median(Arrays.copyOfRange(between, between.length - sides, between.length));
		}
		t.compared = Math.min(COMPARED, timed.size() / 2);
		t.recentSkips = (int) timed.subList(timed.size() - t.compared, timed.size()).stream()
			.flatMap(r -> r.getWaves().stream())
			.filter(Run::isSkip)
			.count();
		for (int wave = 1; wave <= RunTracker.SOL_WAVE && t.compared > 0; wave++)
		{
			t.earlyWaves[wave] = waveMedian(timed.subList(0, t.compared), wave);
			t.recentWaves[wave] = waveMedian(timed.subList(timed.size() - t.compared, timed.size()), wave);
		}
		return t;
	}

	private static double waveMedian(List<Run> runs, int number)
	{
		return median(runs.stream()
			.flatMap(r -> r.getWaves().stream())
			.filter(w -> w.getNumber() == number && w.getSeconds() > 0)
			.mapToDouble(Run.Wave::getSeconds)
			.toArray());
	}

	public static double median(double[] values)
	{
		if (values.length == 0)
		{
			return 0;
		}
		double[] sorted = values.clone();
		Arrays.sort(sorted);
		int mid = sorted.length / 2;
		return sorted.length % 2 == 1 ? sorted[mid] : (sorted[mid - 1] + sorted[mid]) / 2;
	}

	/** The latest days played, newest first. */
	public List<Map.Entry<LocalDate, Day>> latestDays(int count)
	{
		List<Map.Entry<LocalDate, Day>> out = new ArrayList<>(days.descendingMap().entrySet());
		return out.subList(0, Math.min(count, out.size()));
	}
}
