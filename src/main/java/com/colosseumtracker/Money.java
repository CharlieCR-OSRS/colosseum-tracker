package com.colosseumtracker;

import java.util.List;

/** Where the money came from and went over a stretch of time. */
public class Money
{
	public int kills;
	public int cashOuts;
	public int deaths;
	public long killLoot;
	public long cashLoot;
	public long otherLoot;
	public long fees;
	public long supplies;
	/** Runs whose supplies were not recorded. */
	public int unknownSupplies;

	public long net()
	{
		return killLoot + cashLoot + otherLoot - fees - supplies;
	}

	/** @param since only runs started at or after this time, in epoch milliseconds */
	public static Money of(List<Run> runs, long since)
	{
		Money out = new Money();
		for (Run r : Stats.counted(runs))
		{
			if (r.getStarted() < since)
			{
				continue;
			}
			if (r.getOutcome() == Run.Outcome.COMPLETED)
			{
				out.kills++;
				out.killLoot += r.getLootValue();
			}
			else if (r.getOutcome() == Run.Outcome.CASHED_OUT)
			{
				out.cashOuts++;
				out.cashLoot += r.getLootValue();
			}
			else
			{
				out.deaths += r.getOutcome() == Run.Outcome.DIED ? 1 : 0;
				out.otherLoot += r.getLootValue();
			}
			out.fees += r.getDeathFee();
			if (r.getSupplyGp() < 0)
			{
				out.unknownSupplies++;
			}
			else
			{
				out.supplies += r.getSupplyGp();
			}
		}
		return out;
	}
}
