package com.colosseumtracker;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** The one line shown in the chat box when a run is over: how it ended, how long it took, what it made and any records. */
final class Summary
{
	private Summary()
	{
	}

	/**
	 * @param run    the run that just ended
	 * @param before the history without this run, of the same account
	 */
	static String line(Run run, List<Run> before)
	{
		StringBuilder text = new StringBuilder("Colosseum run: ").append(ending(run));
		text.append(" (").append(clock(run.durationSeconds())).append("), profit ").append(gp(run.profit())).append('.');
		if (run.isPartial())
		{
			return text.toString(); // missing the first waves, so no record can be claimed
		}
		List<Run> counted = Stats.counted(before);
		if (run.getOutcome() == Run.Outcome.COMPLETED && run.getTotalSeconds() > 0 && beatsAllRuns(run, counted))
		{
			text.append(" New best run time!");
		}
		List<Integer> fastest = fastestWaves(run, counted);
		if (!fastest.isEmpty())
		{
			text.append(fastest.size() == 1 ? " New best wave time: " : " New best wave times: ");
			for (int i = 0; i < fastest.size(); i++)
			{
				text.append(i == 0 ? "" : ", ").append(fastest.get(i));
			}
			text.append('.');
		}
		return text.toString();
	}

	private static String ending(Run run)
	{
		int wave = run.lastWaveNumber();
		switch (run.getOutcome())
		{
			case COMPLETED:
				return "Sol Heredit defeated";
			case DIED:
				return "died on wave " + wave;
			case CASHED_OUT:
				return "cashed out after wave " + wave;
			case TELEPORTED:
			case LEFT:
				return "left on wave " + wave;
			default:
				return "ended on wave " + wave;
		}
	}

	private static boolean beatsAllRuns(Run run, List<Run> counted)
	{
		for (Run each : counted)
		{
			if (each.getOutcome() == Run.Outcome.COMPLETED && !each.isPartial() && each.getTotalSeconds() > 0
				&& each.getTotalSeconds() <= run.getTotalSeconds())
			{
				return false;
			}
		}
		return true;
	}

	/** The numbers of the waves this run cleared faster than any earlier counted run did, or the first time at all. */
	private static List<Integer> fastestWaves(Run run, List<Run> counted)
	{
		double[] best = new double[13];
		java.util.Arrays.fill(best, Double.MAX_VALUE);
		for (Run each : counted)
		{
			if (each.isPartial())
			{
				continue;
			}
			for (Run.Wave w : each.getWaves())
			{
				if (cleared(w))
				{
					best[w.getNumber()] = Math.min(best[w.getNumber()], w.getSeconds());
				}
			}
		}
		List<Integer> out = new ArrayList<>();
		for (Run.Wave w : run.getWaves())
		{
			if (cleared(w) && w.getSeconds() < best[w.getNumber()])
			{
				out.add(w.getNumber());
			}
		}
		return out;
	}

	private static boolean cleared(Run.Wave w)
	{
		return w.isCompleted() && w.getSeconds() > 0 && w.getNumber() >= 1 && w.getNumber() <= 12;
	}

	static String clock(double seconds)
	{
		int minutes = (int) (seconds / 60);
		return String.format(Locale.ENGLISH, "%d:%04.1f", minutes, seconds - minutes * 60);
	}

	static String gp(long value)
	{
		long size = Math.abs(value);
		if (size >= 1_000_000)
		{
			return String.format(Locale.ENGLISH, "%.2fM", value / 1_000_000.0);
		}
		return size >= 1_000 ? String.format(Locale.ENGLISH, "%.1fk", value / 1_000.0) : String.valueOf(value);
	}
}
