package com.colosseumtracker;

import java.util.EnumMap;
import java.util.Map;
import lombok.Value;

/**
 * Damage per second against the Colosseum's enemies with a given set of gear: a ranged figure for the waves and a
 * melee figure for Sol Heredit. Assumes a ranging potion with Rigour on rapid, or a super combat potion with Piety on
 * the best attack style. Only weapons whose behaviour is modelled are scored; see {@link #ranged} and {@link #melee}.
 */
public class Dps
{
	public enum Slot
	{
		HEAD, CAPE, NECK, WEAPON, BODY, SHIELD, LEGS, HANDS, FEET, RING, AMMO, ARROWS
	}

	/** One item's combat bonuses. */
	@Value
	public static class Piece
	{
		String name;
		Slot slot;
		int stab;
		int slash;
		int crush;
		int range;
		int strength;
		int rangedStrength;
		/** Attack speed in ticks, 0 unless a weapon. */
		int speed;
		boolean twoHanded;
	}

	@Value
	@lombok.AllArgsConstructor
	public static class Levels
	{
		int attack;
		int strength;
		int ranged;
		int defence;

		public Levels(int attack, int strength, int ranged)
		{
			this(attack, strength, ranged, 99);
		}
	}

	@Value
	private static class Enemy
	{
		/** Its share of the arrows fired in the waves. */
		int weight;
		int defence;
		/** The higher of its magic level and magic attack bonus, which the Twisted bow scales on. */
		int magic;
		int rangeDefence;
	}

	// Javelin, Manticore, Minotaur, Shaman, Shockwave, Jaguar: OSRS Wiki figures, weighted by shots seen in recordings
	private static final Enemy[] WAVES = {
		new Enemy(1207, 190, 225, 30), new Enemy(1203, 250, 300, 25), new Enemy(459, 190, 250, 12),
		new Enemy(419, 90, 220, 50), new Enemy(179, 150, 350, 35), new Enemy(156, 125, 100, 45)
	};
	private static final int SOL_DEFENCE = 200;
	private static final int SOL_STAB = 65;
	private static final int SOL_SLASH = 5;
	private static final int SOL_CRUSH = 30;
	private static final int SOULREAPER_STACKS = 5;
	private static final double SECONDS_PER_TICK = 0.6;

	private static final String[] RANGED_WEAPONS = {
		"twisted bow", "bow of faerdhinen", "crystal bow", "magic shortbow", "magic comp bow", "yew shortbow", "3rd age bow",
		"shortbow", "longbow", "composite bow", "venator bow", "dark bow", "crossbow"
	};
	private static final String[] MELEE_WEAPONS = {
		"soulreaper axe", "scythe of vitur", "blade of saeldor", "osmumten's fang", "ghrazi rapier", "abyssal tentacle",
		"abyssal whip", "noxious halberd", "abyssal bludgeon", "zamorakian hasta", "scimitar", "godsword", "dragon sword",
		"dragon longsword", "saradomin sword", "inquisitor's mace", "elder maul", "dragon hunter lance"
	};

	public static boolean ranged(Piece weapon)
	{
		return weapon != null && named(weapon, RANGED_WEAPONS) && !named(weapon, "ascension");
	}

	public static boolean melee(Piece weapon)
	{
		return weapon != null && named(weapon, MELEE_WEAPONS);
	}

	/** Crystal bows make their own arrows and are strengthened by crystal armour. */
	public static boolean crystalBow(Piece weapon)
	{
		return weapon != null && named(weapon, "bow of faerdhinen", "crystal bow");
	}

	/** Whether this ammunition fits the weapon: crossbows take bolts (the sunlight crossbow only antler bolts), bows arrows. */
	public static boolean fires(Piece weapon, Piece ammo)
	{
		if (weapon == null || ammo == null)
		{
			return false;
		}
		String shot = ammo.getName().toLowerCase();
		if (named(weapon, "sunlight crossbow"))
		{
			return shot.contains("antler bolt");
		}
		if (named(weapon, "karil's crossbow"))
		{
			return shot.contains("bolt rack");
		}
		if (named(weapon, "dorgeshuun crossbow"))
		{
			return shot.contains("bone bolt");
		}
		return named(weapon, "crossbow") ? shot.contains("bolt") : shot.contains("arrow");
	}

	private static boolean named(Piece piece, String... names)
	{
		String name = piece.getName().toLowerCase();
		for (String each : names)
		{
			if (name.contains(each))
			{
				return true;
			}
		}
		return false;
	}

	private static boolean wears(Map<Slot, Piece> gear, Slot slot, String... names)
	{
		return gear.get(slot) != null && named(gear.get(slot), names);
	}

	private static boolean voidSet(Map<Slot, Piece> gear, String helm)
	{
		return wears(gear, Slot.HEAD, helm) && wears(gear, Slot.BODY, "void knight top", "elite void top")
			&& wears(gear, Slot.LEGS, "void robe") && wears(gear, Slot.HANDS, "void knight gloves");
	}

	private static double hitChance(long attack, long defence)
	{
		return attack > defence ? 1 - (defence + 2) / (2.0 * (attack + 1)) : attack / (2.0 * (defence + 1));
	}

	/** @return damage per second over the waves' enemies, or 0 if this gear cannot be scored */
	public static double waves(Map<Slot, Piece> gear, Levels levels)
	{
		Piece weapon = gear.get(Slot.WEAPON);
		if (!ranged(weapon))
		{
			return 0;
		}
		boolean crystal = crystalBow(weapon);
		Piece arrows = crystal ? null : gear.get(Slot.ARROWS);
		if (!crystal && !fires(weapon, arrows))
		{
			return 0;
		}
		int range = 0;
		int strength = 0;
		for (Piece piece : gear.values())
		{
			if (piece.getSlot() == Slot.AMMO || piece.getSlot() == Slot.SHIELD && weapon.isTwoHanded())
			{
				continue; // javelins and darts are not fired from a bow, and a two-handed weapon leaves no hand for a shield
			}
			if (piece.getSlot() != Slot.ARROWS || !crystal)
			{
				range += piece.getRange();
				strength += piece.getRangedStrength();
			}
		}
		if (!crystal && arrows.getName().toLowerCase().contains("arrow")
			&& wears(gear, Slot.CAPE, "dizana's quiver", "dizana's max cape"))
		{
			range += 10; // a charged quiver strengthens the arrows fired from it
			strength += 1;
		}
		int level = levels.getRanged() + levels.getRanged() / 10 + 4;
		long attackLevel = (long) (level * 1.20) + 8;
		long strengthLevel = (long) (level * 1.23) + 8;
		if (voidSet(gear, "void ranger helm"))
		{
			attackLevel = (long) (attackLevel * 1.10);
			strengthLevel = (long) (strengthLevel * (wears(gear, Slot.BODY, "elite") ? 1.125 : 1.10));
		}
		long attack = attackLevel * (range + 64);
		long max = (long) (0.5 + strengthLevel * (strength + 64) / 640.0);
		if (crystal)
		{
			// tenths of a percent: helm 5 / 2.5, body 15 / 7.5, legs 10 / 5
			int accuracy = (wears(gear, Slot.HEAD, "crystal helm") ? 50 : 0)
				+ (wears(gear, Slot.BODY, "crystal body") ? 150 : 0) + (wears(gear, Slot.LEGS, "crystal legs") ? 100 : 0);
			attack = attack * (1000 + accuracy) / 1000;
			max = max * (2000 + accuracy) / 2000;
		}
		int ticks = weapon.getSpeed() - 1; // rapid
		int lowest = arrows != null && arrows.getName().startsWith("Seeking") ? 3 : 0;
		double time = 0;
		int shots = 0;
		for (Enemy enemy : WAVES)
		{
			long aim = attack;
			long hit = max;
			if (named(weapon, "twisted bow"))
			{
				int m = (int) Math.floor(3 * Math.min(enemy.getMagic(), 250) / 10.0);
				int accuracy = (int) Math.min(140, 140 + Math.floor((10 * m - 10) / 100.0) - Math.floor(Math.pow(m - 100, 2) / 100));
				int damage = (int) Math.min(250, 250 + Math.floor((10 * m - 14) / 100.0) - Math.floor(Math.pow(m - 140, 2) / 100));
				aim = aim * accuracy / 100;
				hit = hit * damage / 100;
			}
			double chance = hitChance(aim, (enemy.getDefence() + 9L) * (enemy.getRangeDefence() + 64));
			double sum = 0;
			for (int roll = 0; roll <= hit; roll++)
			{
				sum += Math.max(roll, lowest);
			}
			double dps = chance * (sum / (hit + 1)) / (ticks * SECONDS_PER_TICK);
			if (dps <= 0)
			{
				return 0;
			}
			time += enemy.getWeight() / dps;
			shots += enemy.getWeight();
		}
		return shots / time;
	}

	/** @return damage per second on Sol Heredit, or 0 if this gear cannot be scored */
	public static double melee(Map<Slot, Piece> gear, Levels levels)
	{
		Piece weapon = gear.get(Slot.WEAPON);
		if (!melee(weapon))
		{
			return 0;
		}
		int stab = 0;
		int slash = 0;
		int crush = 0;
		int strength = 0;
		for (Piece piece : gear.values())
		{
			if (piece.getSlot() != Slot.ARROWS && piece.getSlot() != Slot.AMMO
				&& !(piece.getSlot() == Slot.SHIELD && weapon.isTwoHanded()))
			{
				stab += piece.getStab();
				slash += piece.getSlash();
				crush += piece.getCrush();
				strength += piece.getStrength();
			}
		}
		int attackLevel = levels.getAttack() + levels.getAttack() * 15 / 100 + 5;
		int strengthLevel = levels.getStrength() + levels.getStrength() * 15 / 100 + 5;
		boolean voided = voidSet(gear, "void melee helm");
		int ticks = weapon.getSpeed() > 0 ? weapon.getSpeed() : 4;
		double best = 0;
		// accurate (+3 Attack), aggressive (+3 Strength) or controlled (+1 each)
		for (int[] style : new int[][]{{3, 0}, {0, 3}, {1, 1}})
		{
			long power = (long) (strengthLevel * 1.23) + style[1] + 8;
			long skill = (long) (attackLevel * 1.20) + style[0] + 8;
			if (voided)
			{
				power = (long) (power * 1.10);
				skill = (long) (skill * 1.10);
			}
			long max = (long) (0.5 + power * (strength + 64) / 640.0);
			if (named(weapon, "soulreaper axe"))
			{
				max = (long) (max * (1 + 0.06 * SOULREAPER_STACKS));
			}
			int[][] types = {{weapon.getStab(), stab, SOL_STAB}, {weapon.getSlash(), slash, SOL_SLASH},
				{weapon.getCrush(), crush, SOL_CRUSH}};
			for (int i = 0; i < types.length; i++)
			{
				if (types[i][0] <= 0 && i != 1)
				{
					continue;
				}
				double chance = hitChance(skill * (types[i][1] + 64), (SOL_DEFENCE + 9L) * (types[i][2] + 64));
				if (named(weapon, "osmumten's fang"))
				{
					chance = 1 - (1 - chance) * (1 - chance); // rolls accuracy twice
				}
				double damage;
				if (named(weapon, "scythe of vitur"))
				{
					damage = 0;
					for (int part : new int[]{1, 2, 4}) // three hits on a large target
					{
						damage += chance * (max / part) / 2;
					}
				}
				else
				{
					damage = chance * max / 2;
				}
				best = Math.max(best, damage / (ticks * SECONDS_PER_TICK));
			}
		}
		return best;
	}

	static Map<Slot, Piece> copy(Map<Slot, Piece> gear)
	{
		Map<Slot, Piece> out = new EnumMap<>(Slot.class);
		out.putAll(gear);
		return out;
	}
}
