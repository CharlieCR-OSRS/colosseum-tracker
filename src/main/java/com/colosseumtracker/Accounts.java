package com.colosseumtracker;

import java.util.List;
import java.util.Objects;
import java.util.stream.Collectors;

/** Keeps each account's runs apart. */
public final class Accounts
{
	private Accounts()
	{
	}

	/**
	 * @param account the account being played, null if nobody has logged in yet
	 * @param owner   the account that runs saved without one belong to, null if not yet known
	 * @return the runs to show: those of the account being played, or of the owner before anyone logs in
	 */
	public static List<Run> of(List<Run> runs, String account, String owner)
	{
		String wanted = account != null ? account : owner;
		if (wanted == null)
		{
			return runs;
		}
		return runs.stream()
			.filter(r -> Objects.equals(r.getAccount() != null ? r.getAccount() : owner, wanted))
			.collect(Collectors.toList());
	}
}
