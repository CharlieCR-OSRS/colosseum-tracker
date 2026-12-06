package com.colosseumtracker;

import java.util.Map;
import lombok.Value;
import net.runelite.api.gameval.AnimationID;
import net.runelite.api.gameval.ItemID;
import net.runelite.api.gameval.SpotanimID;

/**
 * What charged items use up. Nothing leaves your inventory when they do, so it is worked out from your own attacks.
 */
public final class Charges
{
	/** Ends the name a weapon's charges are recorded under. */
	public static final String SUFFIX = " charges";

	public static final int SCYTHE_ATTACK = AnimationID.SCYTHE_OF_VITUR_ATTACK;
	private static final int SHADOW_CAST = AnimationID.TOA_SOT_CAST_B;
	private static final int VENATOR_SHOT = AnimationID.HUMAN_WEAPON_BOW_VENATOR01_SHOOT;
	private static final int AYAK_CAST = AnimationID.HUMAN_EYE_OF_AYAK_NORMAL;
	private static final int AYAK_SPECIAL = AnimationID.HUMAN_EYE_OF_AYAK_SPECIAL;
	public static final int BLOWPIPE_ATTACK = AnimationID.SNAKEBOSS_BLOWPIPE_ATTACK;

	/** Blood fury charges in one blood shard. */
	public static final int HITS_PER_SHARD = 10_000;
	/** Zulrah's scales a blowpipe shot uses on average. */
	public static final double SCALES_PER_SHOT = 2.0 / 3;

	@Value
	public static class Weapon
	{
		String name;
		/** What one charge is made of: item id to how many of it. */
		Map<Integer, Double> parts;
		/** True if a charge is only used when the attack does damage. */
		boolean onDamage;
	}

	private static final Weapon SCYTHE = new Weapon("Scythe of vitur",
		Map.of(ItemID.BLOODRUNE, 2.0, ItemID.VIAL_BLOOD, 0.01), true);
	private static final Weapon SHADOW = new Weapon("Tumeken's shadow",
		Map.of(ItemID.SOULRUNE, 2.0, ItemID.CHAOSRUNE, 5.0), false);
	private static final Weapon VENATOR = new Weapon("Venator bow", Map.of(ItemID.ANCIENT_ESSENCE, 1.0), false);
	private static final Weapon AYAK = new Weapon("Eye of ayak", Map.of(ItemID.DEMON_TEAR, 1.0), false);

	private Charges()
	{
	}

	/** @return what this attack uses up, or null if it uses no charge that can be told from the animation */
	public static Weapon of(int weapon, int animation)
	{
		if (animation == SCYTHE_ATTACK
			&& (weapon == ItemID.SCYTHE_OF_VITUR || weapon == ItemID.SCYTHE_OF_VITUR_OR || weapon == ItemID.SCYTHE_OF_VITUR_BL))
		{
			return SCYTHE;
		}
		if (animation == SHADOW_CAST && weapon == ItemID.TUMEKENS_SHADOW)
		{
			return SHADOW;
		}
		if (animation == VENATOR_SHOT && weapon == ItemID.VENATOR_BOW)
		{
			return VENATOR;
		}
		if ((animation == AYAK_CAST || animation == AYAK_SPECIAL) && weapon == ItemID.EYE_OF_AYAK)
		{
			return AYAK;
		}
		return null;
	}

	public static boolean isBlowpipe(int weapon)
	{
		return weapon == ItemID.TOXIC_BLOWPIPE_LOADED || weapon == ItemID.TOXIC_BLOWPIPE_LOADED_ORNAMENT;
	}

	/** @return the dart this projectile is, or -1 */
	public static int dart(int projectile)
	{
		switch (projectile)
		{
			case SpotanimID.BRONZE_DART_TRAVEL:
				return ItemID.BRONZE_DART;
			case SpotanimID.IRON_DART_TRAVEL:
				return ItemID.IRON_DART;
			case SpotanimID.STEEL_DART_TRAVEL:
				return ItemID.STEEL_DART;
			case SpotanimID.MITHRIL_DART_TRAVEL:
				return ItemID.MITHRIL_DART;
			case SpotanimID.ADAMANT_DART_TRAVEL:
				return ItemID.ADAMANT_DART;
			case SpotanimID.RUNE_DART_TRAVEL:
				return ItemID.RUNE_DART;
			case SpotanimID.AMETHYST_DART_TRAVEL:
				return ItemID.AMETHYST_DART;
			case SpotanimID.II_DRAGON_DART_PROJANIM:
				return ItemID.DRAGON_DART;
			default:
				return -1;
		}
	}

	/** The share of darts lost per shot, by what is worn on the back. */
	public static double dartsLost(int cape)
	{
		if (cape == ItemID.AVAS_ASSEMBLER || cape == ItemID.SKILLCAPE_MAX_ASSEMBLER || cape == ItemID.DIZANAS_QUIVER_UNCHARGED
			|| cape == ItemID.DIZANAS_QUIVER_CHARGED || cape == ItemID.DIZANAS_QUIVER_INFINITE)
		{
			return 0.2;
		}
		if (cape == ItemID.ANMA_50_REWARD)
		{
			return 0.28;
		}
		return cape == ItemID.ANMA_30_REWARD ? 0.4 : 1;
	}
}
