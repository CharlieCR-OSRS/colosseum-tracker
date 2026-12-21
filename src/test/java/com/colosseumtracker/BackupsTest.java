package com.colosseumtracker;

import java.time.LocalDate;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import static org.junit.Assert.assertEquals;
import org.junit.Test;

public class BackupsTest
{
	@Test
	public void namesCarryTheDate()
	{
		assertEquals("runs-2026-12-18.json", Backups.nameFor(LocalDate.of(2026, 12, 18)));
	}

	@Test
	public void fewCopiesAreAllKept()
	{
		assertEquals(Collections.emptyList(), Backups.stale(Arrays.asList(
			"runs-2026-12-16.json", "runs-2026-12-17.json", "runs-2026-12-18.json")));
	}

	@Test
	public void theOldestBeyondTheLimitGo()
	{
		List<String> names = Arrays.asList(
			"runs-2026-12-10.json", "runs-2026-12-09.json", "runs-2026-12-11.json", "runs-2026-12-12.json",
			"runs-2026-12-13.json", "runs-2026-12-14.json", "runs-2026-12-15.json", "runs-2026-12-16.json",
			"runs-2026-12-17.json");
		assertEquals(Arrays.asList("runs-2026-12-09.json", "runs-2026-12-10.json"), Backups.stale(names));
	}

	@Test
	public void otherFilesAreNeverListed()
	{
		List<String> names = Arrays.asList("notes.txt", "runs.json", "runs-latest.json", "runs-2026-12-01.json");
		assertEquals(Collections.emptyList(), Backups.stale(names));
	}
}
