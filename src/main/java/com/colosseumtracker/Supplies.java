package com.colosseumtracker;

import java.util.regex.Matcher;
import java.util.regex.Pattern;
import lombok.Value;

/** Which items count as supplies, and in what units they are used up. */
public class Supplies
{
	private static final Pattern DOSED = Pattern.compile("^(.+?) ?\\((\\d)\\)$");
	private static final Pattern DRINK = Pattern.compile(
		"potion|restore|brew|serum|combat|ranging|magic|prayer|energy|stamina|venom|antidote|antifire|overload|bastion"
			+ "|battlemage|menaphite|forgotten|nectar|salts|ambrosia",
		Pattern.CASE_INSENSITIVE);
	/** Jewellery that is used up charge by charge. */
	private static final Pattern WORN_DOWN = Pattern.compile("^(Ring of dueling|Games necklace)$");
	private static final Pattern HALF = Pattern.compile("^(?:Half an? |1/2 )(.+)$");
	private static final Pattern AMMO = Pattern.compile(
		"(?:arrow|bolts|dart|chinchompa|javelin|thrownaxe| knife)(?: ?\\([a-z+]+\\))?$", Pattern.CASE_INSENSITIVE);

	@Value
	public static class Kind
	{
		/** The name the units are counted under, without any dose number. */
		String name;
		/** Units in one such item: doses of a potion, half for a half pie, otherwise 1. */
		double units;
		/** True for potions and charged jewellery, which are used one dose or charge at a time. */
		boolean dosed;
		/** True for what you drink or eat. */
		boolean swallowed;
	}

	/**
	 * @param item    the item's name
	 * @param actions its inventory actions, which may hold nulls
	 * @return how it counts as a supply, or null if it is not one
	 */
	public static Kind of(String item, String[] actions)
	{
		Matcher m = DOSED.matcher(item);
		if (m.find())
		{
			String base = m.group(1);
			boolean drink = DRINK.matcher(base).find() && !has(actions, "Wear") && !has(actions, "Wield");
			return drink || WORN_DOWN.matcher(base).find() ? new Kind(base, Integer.parseInt(m.group(2)), true, drink) : null;
		}
		if (has(actions, "Eat"))
		{
			Matcher half = HALF.matcher(item);
			if (half.find())
			{
				String whole = half.group(1);
				return new Kind(Character.toUpperCase(whole.charAt(0)) + whole.substring(1), 0.5, false, true);
			}
			return new Kind(item, 1, false, true);
		}
		boolean rune = item.endsWith(" rune");
		boolean ammo = AMMO.matcher(item).find() && !item.endsWith("(unf)"); // unfinished ammo cannot be fired
		boolean teleport = item.toLowerCase().contains("teleport");
		return rune || ammo || teleport ? new Kind(item, 1, false, false) : null;
	}

	private static boolean has(String[] actions, String wanted)
	{
		if (actions != null)
		{
			for (String action : actions)
			{
				if (wanted.equalsIgnoreCase(action))
				{
					return true;
				}
			}
		}
		return false;
	}
}
