package com.colosseumtracker;

import java.util.List;
import java.util.Locale;
import net.runelite.api.gameval.NpcID;

/**
 * Links that open a position in the line of sight tool at los.colosim.com. It counts tiles as this plugin does: x to the
 * east, y to the south, an enemy placed by its south-west tile.
 */
public final class LosTool
{
	private static final String PAGE = "https://los.colosim.com/?";
	private static final int MANTICORE = NpcID.COLOSSEUM_MANTICORE;
	private static final int TILES = 34;

	private LosTool()
	{
	}

	/**
	 * @param x      your tile
	 * @param npcs   each enemy as id, x, y; others in the list are left out
	 * @param atStart true for a wave as it began
	 * @return the link, or null if there is no enemy the tool knows
	 */
	public static String link(int x, int y, List<int[]> npcs, boolean atStart)
	{
		StringBuilder enemies = new StringBuilder();
		for (int[] npc : npcs)
		{
			int type = type(npc[0]);
			if (type > 0 && npc[1] >= 0 && npc[1] < TILES && npc[2] >= 0 && npc[2] < TILES)
			{
				// a manticore that has not started attacking has no orb order yet
				enemies.append(String.format(Locale.ENGLISH, "%02d%02d%d%s.", npc[1], npc[2], type,
					atStart && npc[0] == MANTICORE ? "u" : ""));
			}
		}
		if (enemies.length() == 0)
		{
			return null;
		}
		return PAGE + enemies + "#" + (x + 256 * y) + (atStart ? "_ws" : "");
	}

	/** The tool's number for an enemy, 0 if it has none. */
	static int type(int id)
	{
		switch (id)
		{
			case NpcID.COLOSSEUM_STANDARD_MAGER:
				return 1;
			case NpcID.COLOSSEUM_JAVELIN_COLOSSUS:
				return 2;
			case NpcID.COLOSSEUM_JAGUAR_WARRIOR:
				return 3;
			case NpcID.COLOSSEUM_MANTICORE:
				return 4;
			case NpcID.COLOSSEUM_MINOTAUR:
			case NpcID.COLOSSEUM_MINOTAUR_ROUTEFIND:
				return 5;
			case NpcID.COLOSSEUM_SHOCKWAVE_COLOSSUS:
				return 6;
			default:
				return 0;
		}
	}
}
