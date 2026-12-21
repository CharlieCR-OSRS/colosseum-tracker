package com.colosseumtracker;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** Play sessions: runs that follow each other with no long break between them. */
public final class Sessions
{
	/** A break longer than this ends the session. */
	public static final long GAP_MS = 60 * 60 * 1000L;

	/** The totals of one session. */
	public static final class Session
	{
		public int runs;
		public int kills;
		public int deaths;
		public long profit;
		/** First start to last end, in epoch milliseconds. */
		public long started;
		public long ended;

		public long durationMs()
		{
			return Math.max(0, ended - started);
		}
	}

	private Sessions()
	{
	}

	/** @return the most recent session among these runs (excluded runs ignored), or null if there are none */
	public static Session latest(List<Run> history)
	{
		List<Run> runs = new ArrayList<>(Stats.counted(history));
		runs.removeIf(r -> r.getOutcome() == Run.Outcome.IN_PROGRESS);
		if (runs.isEmpty())
		{
			return null;
		}
		runs.sort(Comparator.comparingLong(Run::getStarted));
		int first = runs.size() - 1;
		while (first > 0 && runs.get(first).getStarted() - endOf(runs.get(first - 1)) <= GAP_MS)
		{
			first--;
		}
		Session session = new Session();
		session.started = runs.get(first).getStarted();
		for (Run run : runs.subList(first, runs.size()))
		{
			session.runs++;
			session.kills += run.getOutcome() == Run.Outcome.COMPLETED ? 1 : 0;
			session.deaths += run.getOutcome() == Run.Outcome.DIED ? 1 : 0;
			session.profit += run.profit();
			session.ended = Math.max(session.ended, endOf(run));
		}
		return session;
	}

	private static long endOf(Run run)
	{
		return run.getEnded() > 0 ? run.getEnded() : run.getStarted();
	}
}
