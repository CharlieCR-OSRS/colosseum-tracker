package com.colosseumtracker;

import java.util.ArrayList;
import java.util.List;
import lombok.Data;

/** What the plugin keeps besides the runs. */
public class Extras
{
	/** The latest cash and gear seen, saved as state.json. */
	@Data
	public static class State
	{
		/** Coins plus platinum tokens in the bank, -1 until the bank has been opened. */
		private long cash = -1;
		private long cashAt;
		private List<Run.GearItem> gear = new ArrayList<>();
		private long gearAt;
		/** Your real levels, 99 until read. */
		private int attack = 99;
		private int strength = 99;
		private int ranged = 99;
		private int defence = 99;
		/** The account that runs saved without one belong to, null until someone logs in. */
		private String owner;

		public State copy()
		{
			State out = new State();
			out.cash = cash;
			out.cashAt = cashAt;
			out.gear = gear;
			out.gearAt = gearAt;
			out.attack = attack;
			out.strength = strength;
			out.ranged = ranged;
			out.defence = defence;
			out.owner = owner;
			return out;
		}
	}
}
