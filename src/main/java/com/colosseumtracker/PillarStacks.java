package com.colosseumtracker;

import java.util.Arrays;
import java.util.List;
import lombok.Value;
import net.runelite.api.gameval.NpcID;

/**
 * Well-known ways of stacking large enemies behind the north-west pillar so they come into sight at different moments.
 * Tiles are as in {@link Replay}. Each was played through a line of sight simulation: nobody sees or moves while you
 * stand on the first tile, and walking the route brings them into sight in the order given.
 */
public final class PillarStacks
{
	/** The pillar's south-west tile; it is three tiles wide. */
	public static final int PILLAR_X = 8;
	public static final int PILLAR_Y = 10;

	@Value
	public static class Stack
	{
		String name;
		/** The south-west tile of each enemy, three tiles wide, as x, y. */
		int[][] enemies;
		/** When each comes into sight: 1 first, 0 not along this route. */
		int[] order;
		/** Where you stand first, then where you step, in turn. */
		int[][] route;

		/** The stack in the line of sight tool, shown with javelin colossi. */
		public String link()
		{
			List<int[]> npcs = new java.util.ArrayList<>();
			for (int[] at : enemies)
			{
				npcs.add(new int[]{NpcID.COLOSSEUM_JAVELIN_COLOSSUS, at[0], at[1]});
			}
			return LosTool.link(route[0][0], route[0][1], npcs, false);
		}
	}

	public static final List<Stack> ALL = Arrays.asList(
		new Stack("Line of 2", new int[][]{{11, 9}, {14, 9}}, new int[]{2, 1}, new int[][]{{7, 9}, {7, 11}}),
		new Stack("Line of 3", new int[][]{{11, 9}, {14, 9}, {17, 9}}, new int[]{2, 1, 1}, new int[][]{{7, 9}, {7, 11}}),
		new Stack("Line of 3, far start", new int[][]{{11, 9}, {14, 9}, {17, 9}}, new int[]{2, 2, 1},
			new int[][]{{5, 9}, {5, 11}}),
		new Stack("Line of 3, Z", new int[][]{{11, 9}, {14, 9}, {17, 9}}, new int[]{3, 2, 1},
			new int[][]{{6, 9}, {6, 11}, {7, 9}, {7, 11}}),
		new Stack("Triangle", new int[][]{{11, 9}, {14, 9}, {11, 12}}, new int[]{0, 2, 1}, new int[][]{{6, 9}, {6, 11}}),
		new Stack("T", new int[][]{{11, 9}, {11, 12}, {14, 9}, {17, 9}}, new int[]{0, 1, 2, 1},
			new int[][]{{6, 9}, {6, 11}}));

	private PillarStacks()
	{
	}
}
