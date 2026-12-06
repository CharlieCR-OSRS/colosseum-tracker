package com.colosseumtracker;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import lombok.Value;

/** The Colosseum's modifiers: their names by the game's id, their icons, and which are active on each wave. */
public class Modifiers
{
	private static final String[] NAMES = {
		"Mantimayhem", "Reentry", "Bees!", "Volatility", "Blasphemy", "Relentless", "Quartet", "Totemic", "Doom",
		"Dynamic duo", "Solarflare", "Myopia", "Frailty", "Red flag"
	};
	/** Each modifier's place in the game's icon sheets, in the same order as the names. */
	private static final int[] ICONS = {5, 2, 10, 0, 4, 1, 12, 8, 9, 11, 3, 13, 7, 6};
	/** The first sprite of the three icon sheets (bronze, silver and gold) and the sprites in each. */
	private static final int FIRST_SPRITE = 5534; // the API has no named constant for these sheets
	private static final int SHEET = 15;
	private static final int TIERS = 3;
	private static final String[] NUMERALS = {"", " II", " III"};

	@Value
	public static class Active
	{
		String name;
		/** 1 to 3: how many times it has been picked. */
		int level;
		/** True if it was picked, or raised, just before this wave. */
		boolean justPicked;

		public String title()
		{
			return name + NUMERALS[level - 1];
		}
	}

	public static String name(int id)
	{
		return id >= 0 && id < NAMES.length ? NAMES[id] : "Modifier " + id;
	}

	/** @return the sprite for a modifier at a level, or -1 for one this plugin does not know yet */
	public static int sprite(String name, int level)
	{
		for (int i = 0; i < NAMES.length; i++)
		{
			if (NAMES[i].equalsIgnoreCase(name))
			{
				return FIRST_SPRITE + (Math.max(1, Math.min(TIERS, level)) - 1) * SHEET + ICONS[i];
			}
		}
		return -1;
	}

	/** The modifiers in force on a wave of a run, in the order first picked. */
	public static List<Active> on(Run run, Run.Wave wave)
	{
		Map<String, Integer> levels = new LinkedHashMap<>();
		for (Run.Wave each : run.getWaves())
		{
			if (each.getModifier() != null)
			{
				levels.merge(each.getModifier(), 1, Integer::sum);
			}
			if (each == wave)
			{
				break;
			}
		}
		List<Active> out = new ArrayList<>();
		levels.forEach((name, level) -> out.add(new Active(name, Math.min(TIERS, level), name.equals(wave.getModifier()))));
		return out;
	}
}
