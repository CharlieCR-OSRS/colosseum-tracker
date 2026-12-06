package com.colosseumtracker;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import lombok.Value;

/** Points in the history where the gear changed, or where you left a note, with results before and after. */
public class GearChanges
{
	/** Runs compared on each side. */
	public static final int COMPARED = 20;

	@Value
	public static class Side
	{
		int runs;
		int kills;
		/** Median Sol kill time in seconds, 0 without a kill. */
		double killTime;
	}

	@Value
	public static class Change
	{
		/** Epoch milliseconds of the first run after the change. */
		long when;
		String what;
		Side before;
		Side after;
	}

	/** Cheaper things come and go without it meaning anything. */
	private static final long WORTH_NOTING = 100_000;

	/**
	 * A change in gear is only reported once it has lasted two runs, so a switch left in the bank once is not news.
	 *
	 * @return changes, newest first
	 */
	public static List<Change> of(List<Run> history)
	{
		List<Run> runs = Stats.counted(history);
		List<Integer> seen = new ArrayList<>();
		for (int i = 0; i < runs.size(); i++)
		{
			if (!runs.get(i).getGear().isEmpty())
			{
				seen.add(i);
			}
		}
		Map<Integer, List<String>> what = new TreeMap<>();
		for (int i = 0; i < runs.size(); i++)
		{
			if (runs.get(i).getNote() != null && !runs.get(i).getNote().isEmpty())
			{
				what.computeIfAbsent(i, k -> new ArrayList<>()).add(runs.get(i).getNote());
			}
		}
		Set<String> usual = seen.isEmpty() ? null : names(runs.get(seen.get(0)));
		for (int n = 1; n + 1 < seen.size(); n++)
		{
			Set<String> now = names(runs.get(seen.get(n)));
			Set<String> next = names(runs.get(seen.get(n + 1)));
			Set<String> added = new TreeSet<>(now);
			added.retainAll(next);
			added.removeAll(usual);
			Set<String> gone = new TreeSet<>(usual);
			gone.removeAll(now);
			gone.removeAll(next);
			if (added.isEmpty() && gone.isEmpty())
			{
				continue;
			}
			usual.addAll(added);
			usual.removeAll(gone);
			List<String> text = what.computeIfAbsent(seen.get(n), k -> new ArrayList<>());
			if (!added.isEmpty())
			{
				text.add("Now using " + String.join(", ", added));
			}
			if (!gone.isEmpty())
			{
				text.add("No longer " + String.join(", ", gone));
			}
		}
		List<Change> out = new ArrayList<>();
		what.forEach((i, text) -> out.add(0, new Change(runs.get(i).getStarted(), String.join(". ", text),
			side(runs.subList(Math.max(0, i - COMPARED), i)),
			side(runs.subList(i, Math.min(runs.size(), i + COMPARED))))));
		return out;
	}

	private static Set<String> names(Run run)
	{
		Set<String> out = new TreeSet<>();
		for (Run.GearItem item : run.getGear())
		{
			if (item.getValue() >= WORTH_NOTING && Supplies.of(item.getName(), new String[0]) == null)
			{
				out.add(item.getName());
			}
		}
		return out;
	}

	private static Side side(List<Run> runs)
	{
		double[] times = runs.stream()
			.filter(r -> r.getOutcome() == Run.Outcome.COMPLETED && !r.isPartial() && r.getTotalSeconds() > 0)
			.mapToDouble(Run::getTotalSeconds)
			.toArray();
		int kills = (int) runs.stream().filter(r -> r.getOutcome() == Run.Outcome.COMPLETED).count();
		return new Side(runs.size(), kills, Trends.median(times));
	}
}
