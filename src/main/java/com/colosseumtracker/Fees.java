package com.colosseumtracker;

import java.util.ArrayList;
import java.util.List;
import lombok.Value;

/**
 * An estimate of the Colosseum death fee: your three most valuable items are kept (four with Protect Item), as is every
 * ornamented "(or)" item; each other item costs a fee by its value, capped in total. The game charges something for
 * untradeables that this counts as nothing, so treat it as an estimate.
 */
public class Fees
{
	public static final long CAP = 500_000;
	private static final int KEPT = 3;

	@Value
	public static class Line
	{
		Run.GearItem item;
		boolean kept;
		long fee;
	}

	@Value
	public static class Estimate
	{
		/** Most valuable first. */
		List<Line> lines;
		long value;
		/** What the items add up to, before the cap. */
		long uncapped;

		public long fee()
		{
			return Math.min(CAP, uncapped);
		}
	}

	public static Estimate of(List<Run.GearItem> items, boolean protectItem)
	{
		List<Run.GearItem> sorted = new ArrayList<>(items);
		sorted.sort((a, b) -> Long.compare(b.getValue(), a.getValue()));
		List<Line> lines = new ArrayList<>();
		long value = 0;
		long total = 0;
		int slots = protectItem ? KEPT + 1 : KEPT;
		for (Run.GearItem item : sorted)
		{
			boolean ornament = item.getName().contains("(or)");
			boolean kept = ornament || slots > 0;
			slots -= ornament ? 0 : 1;
			long fee = kept ? 0 : tier(item.getValue());
			lines.add(new Line(item, kept, fee));
			value += item.getValue();
			total += fee;
		}
		return new Estimate(lines, value, total);
	}

	static long tier(long value)
	{
		return value < 100_000 ? 0 : value < 1_000_000 ? 1_000 : value < 10_000_000 ? 10_000 : 100_000;
	}
}
