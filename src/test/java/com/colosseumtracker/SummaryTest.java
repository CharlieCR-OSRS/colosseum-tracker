package com.colosseumtracker;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import org.junit.Test;

public class SummaryTest
{
	private static Run.Wave wave(int number, double seconds)
	{
		Run.Wave wave = new Run.Wave();
		wave.setNumber(number);
		wave.setSeconds(seconds);
		wave.setCompleted(true);
		return wave;
	}

	private static Run run(Run.Outcome outcome, double total, long loot, Run.Wave... waves)
	{
		Run run = new Run();
		run.setOutcome(outcome);
		run.setTotalSeconds(total);
		run.setLootValue(loot);
		run.getWaves().addAll(Arrays.asList(waves));
		return run;
	}

	@Test
	public void aFirstKillIsARecord()
	{
		Run now = run(Run.Outcome.COMPLETED, 1471.2, 3_500_000, wave(1, 40), wave(2, 50));
		now.setSupplyGp(300_000);
		assertEquals("Colosseum run: Sol Heredit defeated (24:31.2), profit 3.20M. New best run time!"
			+ " New best wave times: 1, 2.", Summary.line(now, Collections.emptyList()));
	}

	@Test
	public void aSlowerKillClaimsNothing()
	{
		Run old = run(Run.Outcome.COMPLETED, 1400, 0, wave(1, 30));
		Run now = run(Run.Outcome.COMPLETED, 1500, 1_000, wave(1, 35));
		now.setSupplyGp(0);
		assertEquals("Colosseum run: Sol Heredit defeated (25:00.0), profit 1.0k.",
			Summary.line(now, Collections.singletonList(old)));
	}

	@Test
	public void aDeathNamesTheWaveAndTakesTheFee()
	{
		Run now = run(Run.Outcome.DIED, 0, 0, wave(1, 60), wave(2, 0));
		now.getWaves().get(1).setCompleted(false);
		now.setDeathFee(2_000_000);
		String line = Summary.line(now, Collections.emptyList());
		assertTrue(line, line.startsWith("Colosseum run: died on wave 2 (1:00.0), profit -2.00M."));
	}

	@Test
	public void excludedRunsDoNotSetTheBar()
	{
		Run test = run(Run.Outcome.COMPLETED, 900, 0, wave(1, 20));
		test.setExcluded(true);
		Run now = run(Run.Outcome.COMPLETED, 1500, 0, wave(1, 35));
		assertTrue(Summary.line(now, Collections.singletonList(test)).contains("New best run time!"));
	}

	@Test
	public void aPartialRunClaimsNoRecords()
	{
		Run now = run(Run.Outcome.DIED, 0, 0, wave(5, 30));
		now.setPartial(true);
		assertFalse(Summary.line(now, new ArrayList<>()).contains("New best"));
	}

	@Test
	public void aSingleWaveRecordIsInTheSingular()
	{
		Run old = run(Run.Outcome.DIED, 0, 0, wave(1, 40), wave(2, 50));
		Run now = run(Run.Outcome.DIED, 0, 0, wave(1, 45), wave(2, 48));
		assertTrue(Summary.line(now, Collections.singletonList(old)).endsWith(" New best wave time: 2."));
	}
}
