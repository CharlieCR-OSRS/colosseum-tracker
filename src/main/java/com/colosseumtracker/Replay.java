package com.colosseumtracker;

import java.util.ArrayList;
import java.util.List;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import net.runelite.api.gameval.NpcID;

/**
 * One wave as it happened, tick by tick, in arena tiles (x to the east, y to the south). Only saved, and only viewable,
 * once the wave is over.
 */
@Data
public class Replay
{
	public static final String YOU = "you";
	public static final String ENEMY = "enemy";
	public static final String HIT = "hit";
	public static final String DIED = "died";
	public static final String SOL = "sol";

	/** Marks on the ground. */
	public static final int POOL = 0;
	public static final int SCAN = 1;
	public static final int BEAM = 2;
	public static final int DUST = 3;

	public static final int SOL_ID = NpcID.COLOSSEUM_SOL_P1;

	@Data
	public static class Frame
	{
		/** x, y, hitpoints, then if known prayer points, overhead (1 mage, 2 range, 3 melee) and boost prayer. */
		private int[] me;
		/** Each enemy as id, x, y of its south-west tile and, if known, its hitpoints in per cent. */
		private List<int[]> npcs = new ArrayList<>();
		/** Ground effects as kind, x, y; null when there are none. */
		private List<int[]> marks;
	}

	/** Something that happened on one tick. */
	@Data
	@NoArgsConstructor
	@AllArgsConstructor
	public static class Event
	{
		/** The frame it belongs to. */
		private int t;
		private String kind;
		private String text;
		/** Damage for a hit, the weapon for your attack, the enemy for a death. */
		private int value;
		/** The prayer an enemy attack needed, null if none would stop it. */
		private String style;
		/** True for an enemy attack made while the wrong prayer showed. */
		private boolean wrong;
	}

	/** How the fight with Sol Heredit went. */
	@Data
	public static class Sol
	{
		/** His hitpoints in per cent when last seen, -1 if never. */
		private int hpLeft = -1;
		private int attacks;
		private int lasers;
		private int pools;
		private int grappleHit;
		private int grappleDefended;
		private int grappleParried;
	}

	private int wave;
	private List<Frame> frames = new ArrayList<>();
	/** Null in recordings of deaths saved before events were noted. */
	private List<Event> events = new ArrayList<>();

	public List<Event> events()
	{
		return events == null ? new ArrayList<>() : events;
	}

	/** @return what the recording says about Sol, or null if this is not his wave */
	public Sol sol()
	{
		if (wave != RunTracker.SOL_WAVE)
		{
			return null;
		}
		Sol out = new Sol();
		for (Frame frame : frames)
		{
			for (int[] npc : frame.getNpcs())
			{
				if (npc[0] == SOL_ID && npc.length > 3 && npc[3] >= 0)
				{
					out.hpLeft = npc[3];
				}
			}
		}
		for (Event event : events())
		{
			String text = event.getText() == null ? "" : event.getText();
			if (ENEMY.equals(event.getKind()) && text.startsWith("Sol "))
			{
				out.attacks++;
			}
			else if (SOL.equals(event.getKind()))
			{
				out.lasers += text.equals("Lasers fire") ? 1 : 0;
				out.pools += text.equals("Pools") ? 1 : 0;
				out.grappleHit += text.startsWith("Grapple hit") ? 1 : 0;
				out.grappleDefended += text.startsWith("Grapple defended") ? 1 : 0;
				out.grappleParried += text.startsWith("Grapple parried") ? 1 : 0;
			}
		}
		return out;
	}
}
