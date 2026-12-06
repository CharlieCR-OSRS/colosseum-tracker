package com.colosseumtracker;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.HashSet;
import lombok.extern.slf4j.Slf4j;

/**
 * Works out what was used up from what is carried, tick by tick. Moving things about (inventory, worn items, quiver,
 * rune pouch) can show as a loss and a gain a few ticks apart; those cancel out.
 */
@Slf4j
public class SupplyLedger
{
	/** A loss and a gain of the same supply this close together are one move. */
	static final int MOVE_TICKS = 5;

	private static class Change
	{
		String name;
		/** Positive for a loss, negative for a gain. */
		double units;
		int tick;
		long time;
	}

	private final List<Change> changes = new ArrayList<>();
	private Map<String, Double> carried;
	/** Supplies that can only be used one unit at a time: potion doses and jewellery charges. */
	private final Set<String> sipped = new HashSet<>();
	private final Set<String> clickNeeded = new HashSet<>();
	/** The tick each of those was last clicked on. */
	private final Map<String, Integer> clicks = new HashMap<>();

	public void oneAtATime(String name)
	{
		sipped.add(name);
	}

	/** Potions and food: these only count when you clicked Drink or Eat just before. */
	public void needsClick(String name)
	{
		clickNeeded.add(name);
	}

	/** You clicked Drink or Eat on one of these. */
	public void clicked(String name, int tick)
	{
		clicks.put(name, tick);
	}

	/** True once there is something to compare with. */
	public boolean watching()
	{
		return carried != null;
	}

	/** Forget what is carried, for example on logout; recorded use is kept. */
	public void reset()
	{
		carried = null;
	}

	/**
	 * @param now    units carried of each supply
	 * @param ignore true when changes are not use: a bank or shop is open, or you have just died
	 */
	public void update(Map<String, Double> now, boolean ignore, int tick, long time)
	{
		if (carried != null && ignore)
		{
			drunkAnyway(now, tick, time);
		}
		else if (carried != null)
		{
			Set<String> names = new HashSet<>(carried.keySet());
			names.addAll(now.keySet());
			for (String name : names)
			{
				double lost = carried.getOrDefault(name, 0.0) - now.getOrDefault(name, 0.0);
				if (Math.abs(lost) > 1 && sipped.contains(name))
				{
					// several doses at once is not drinking: a potion dropped, stored or picked up
					log.debug("supplies: {} {} left or arrived at once, not counted as use", lost, name);
				}
				else if (lost > 0 && clickNeeded.contains(name) && !justClicked(name, tick))
				{
					// gone without being drunk or eaten: stored or dropped
					log.debug("supplies: {} {} left without Drink or Eat, not counted as use", lost, name);
				}
				else if (lost > 0 || (lost < 0 && !clickNeeded.contains(name)))
				{
					if (lost > 0)
					{
						clicks.remove(name); // one click, one use
					}
					add(name, lost, tick, time);
				}
			}
		}
		carried = new HashMap<>(now);
	}

	/**
	 * A dose drunk or a bite taken right as a bank opens or closes still counts: Drink and Eat cannot be clicked with a
	 * bank open, so a click just before a single unit disappears means it was used.
	 */
	private void drunkAnyway(Map<String, Double> now, int tick, long time)
	{
		for (String name : clickNeeded)
		{
			double lost = carried.getOrDefault(name, 0.0) - now.getOrDefault(name, 0.0);
			if (lost > 0 && lost <= 1 && justClicked(name, tick))
			{
				clicks.remove(name);
				add(name, lost, tick, time);
			}
		}
	}

	private boolean justClicked(String name, int tick)
	{
		Integer clicked = clicks.get(name);
		return clicked != null && tick - clicked <= MOVE_TICKS;
	}

	private void add(String name, double units, int tick, long time)
	{
		for (int i = changes.size() - 1; i >= 0 && units != 0; i--)
		{
			Change old = changes.get(i);
			if (tick - old.tick > MOVE_TICKS)
			{
				break;
			}
			if (old.name.equals(name) && old.units * units < 0)
			{
				double moved = Math.min(Math.abs(old.units), Math.abs(units));
				old.units -= Math.signum(old.units) * moved;
				units -= Math.signum(units) * moved;
			}
		}
		if (units != 0)
		{
			Change change = new Change();
			change.name = name;
			change.units = units;
			change.tick = tick;
			change.time = time;
			changes.add(change);
		}
	}

	/** Records use that never shows in what is carried, such as a weapon's charges. */
	public void spent(String name, double units, int tick, long time)
	{
		Change change = new Change();
		change.name = name;
		change.units = units;
		change.tick = tick;
		change.time = time;
		changes.add(change);
	}

	/** Units used between two times, by supply. */
	public Map<String, Double> used(long from, long to)
	{
		Map<String, Double> out = new LinkedHashMap<>();
		for (Change change : changes)
		{
			if (change.units > 0 && change.time >= from && change.time <= to)
			{
				out.merge(change.name, change.units, Double::sum);
			}
		}
		return out;
	}

	/** Drop everything recorded up to this time. */
	public void forget(long until)
	{
		for (Iterator<Change> it = changes.iterator(); it.hasNext(); )
		{
			if (it.next().time <= until)
			{
				it.remove();
			}
		}
	}
}
