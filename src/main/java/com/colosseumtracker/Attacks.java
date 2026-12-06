package com.colosseumtracker;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import lombok.Value;

/**
 * Which enemy most likely dealt a hit. The game does not say, so this matches a hit with the attacks made shortly
 * before it: each enemy's hits land after a usual delay, and an attack you prayed against correctly did no damage.
 * Used only to describe fights that are over.
 */
public class Attacks
{
	public static final String MELEE = "melee";
	public static final String RANGE = "range";
	public static final String MAGE = "mage";
	private static final int KEPT = 200;

	@Value
	public static class Attack
	{
		String enemy;
		/** The prayer that would block it, or null if no prayer does. */
		String style;
		/** The protection prayer showing when it was made, or null. */
		String prayed;
		int tick;
	}

	private final Deque<Attack> made = new ArrayDeque<>();

	/** The attacks that a prayer could block, as "tick enemy needed/showing", for checking the counts. */
	public String describe(int fromTick)
	{
		StringBuilder out = new StringBuilder();
		for (Attack attack : made)
		{
			if (attack.getStyle() != null)
			{
				out.append(attack.getTick() - fromTick).append(' ').append(attack.getEnemy()).append(' ')
					.append(attack.getStyle()).append('/').append(attack.getPrayed()).append("; ");
			}
		}
		return out.toString();
	}

	public void clear()
	{
		made.clear();
	}

	public void add(Attack attack)
	{
		made.addLast(attack);
		if (made.size() > KEPT)
		{
			made.removeFirst();
		}
	}

	/**
	 * @return "likely Archer", "Archer or Seer?" or null when nothing or too much fits
	 */
	public String likely(int hitTick)
	{
		List<Attack> found = causes(hitTick);
		if (found.size() == 1)
		{
			return "likely " + found.get(0).getEnemy();
		}
		return found.size() == 2 ? found.get(0).getEnemy() + " or " + found.get(1).getEnemy() + "?" : null;
	}

	/** The latest attack of each enemy that could have caused a hit on this tick. */
	public List<Attack> causes(int hitTick)
	{
		List<Attack> found = fitting(hitTick, false);
		// only when nothing lands on time: orbs thrown close up or from afar, and long shockwaves
		return found.isEmpty() ? fitting(hitTick, true) : found;
	}

	private List<Attack> fitting(int hitTick, boolean late)
	{
		Map<String, Attack> enemies = new LinkedHashMap<>();
		for (Iterator<Attack> it = made.descendingIterator(); it.hasNext(); )
		{
			Attack attack = it.next();
			int after = hitTick - attack.getTick();
			boolean blocked = attack.getStyle() != null && attack.getStyle().equals(attack.getPrayed());
			if (!blocked && (late ? landsLate(attack.getEnemy(), after) : lands(attack.getEnemy(), after)))
			{
				enemies.putIfAbsent(attack.getEnemy(), attack);
			}
		}
		return new ArrayList<>(enemies.values());
	}

	/** Delays seen less often, which depend on how far away the enemy stood. */
	static boolean landsLate(String enemy, int after)
	{
		return enemy.equals("Manticore") ? after == 0 || after == 2 : enemy.equals("Shockwave") && (after == 5 || after == 6);
	}

	/** The usual number of ticks from an enemy's attack to its damage, measured on 160 recorded runs. */
	static boolean lands(String enemy, int after)
	{
		switch (enemy)
		{
			case "Jaguar":
				return after == 0;
			case "Minotaur":
				return after == 0 || after == 1;
			case "Berserker":
			case "Seer":
			case "Archer":
			case "Manticore":
				return after == 1;
			case "Javelin":
				return after == 3;
			case "Javelin toss":
				return after == 6 || after == 7;
			case "Sol combo":
				return after == 3 || after == 6;
			case "Sol break":
				return after == 4 || after == 5;
			case "Shaman":
			case "Shockwave":
			case "Sol thrust":
			case "Sol slam":
				return after == 3 || after == 4;
			default:
				return false;
		}
	}
}
