package com.colosseumtracker;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import org.junit.Test;

public class SessionsTest
{
	private static final long MIN = 60_000L;

	private static Run run(long startMin, long endMin, Run.Outcome outcome, long loot)
	{
		Run run = new Run();
		run.setStarted(startMin * MIN);
		run.setEnded(endMin * MIN);
		run.setOutcome(outcome);
		run.setLootValue(loot);
		return run;
	}

	@Test
	public void noRunsMeansNoSession()
	{
		assertNull(Sessions.latest(new ArrayList<>()));
		assertNull(Sessions.latest(Collections.singletonList(run(0, 0, Run.Outcome.IN_PROGRESS, 0))));
	}

	@Test
	public void aBreakOverAnHourStartsANewSession()
	{
		List<Run> runs = Arrays.asList(
			run(0, 20, Run.Outcome.DIED, 0),
			run(100, 120, Run.Outcome.COMPLETED, 3_000_000),
			run(130, 150, Run.Outcome.DIED, 0));
		Sessions.Session session = Sessions.latest(runs);
		assertEquals(2, session.runs);
		assertEquals(1, session.kills);
		assertEquals(1, session.deaths);
		assertEquals(3_000_000, session.profit);
		assertEquals(50 * MIN, session.durationMs());
	}

	@Test
	public void runsCloseTogetherAreOneSessionWhateverTheOrder()
	{
		List<Run> runs = Arrays.asList(
			run(60, 80, Run.Outcome.DIED, 0),
			run(0, 20, Run.Outcome.DIED, 0),
			run(30, 50, Run.Outcome.COMPLETED, 1_000_000));
		assertEquals(3, Sessions.latest(runs).runs);
	}

	@Test
	public void excludedRunsAreLeftOut()
	{
		Run test = run(100, 110, Run.Outcome.COMPLETED, 9_000_000);
		test.setExcluded(true);
		Sessions.Session session = Sessions.latest(Arrays.asList(run(0, 10, Run.Outcome.DIED, 0), test));
		assertEquals(1, session.runs);
		assertEquals(0, session.profit);
	}
}
