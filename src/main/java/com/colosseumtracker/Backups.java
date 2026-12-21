package com.colosseumtracker;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.regex.Pattern;

/** The rules for the daily copies of the run history: what they are called and which are old enough to remove. */
final class Backups
{
	/** How many days of copies are kept. */
	static final int KEEP = 7;

	private static final String PREFIX = "runs-";
	private static final String SUFFIX = ".json";
	private static final Pattern NAME = Pattern.compile("runs-[0-9]{4}-[0-9]{2}-[0-9]{2}[.]json");

	private Backups()
	{
	}

	static String nameFor(LocalDate day)
	{
		return PREFIX + day + SUFFIX;
	}

	/** @return the copies to remove so that only the newest {@link #KEEP} stay; files that are not ours are never listed */
	static List<String> stale(List<String> names)
	{
		List<String> ours = new ArrayList<>();
		for (String name : names)
		{
			if (NAME.matcher(name).matches())
			{
				ours.add(name);
			}
		}
		// the date is in the name, so the alphabetical order is the order in time
		Collections.sort(ours);
		return ours.size() <= KEEP ? new ArrayList<>() : new ArrayList<>(ours.subList(0, ours.size() - KEEP));
	}
}
