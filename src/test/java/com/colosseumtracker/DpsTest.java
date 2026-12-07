package com.colosseumtracker;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class DpsTest
{
	private static final Dps.Levels MAXED = new Dps.Levels(99, 99, 99);

	/** Real item bonuses, with every price 10M so that ranking does not depend on today's market. */
	static Advisor.Catalog catalog()
	{
		JsonObject data = new JsonParser().parse(new InputStreamReader(
			DpsTest.class.getResourceAsStream("bonuses.json"), StandardCharsets.UTF_8)).getAsJsonObject();
		java.util.Map<String, Dps.Piece> pieces = new java.util.HashMap<>();
		for (Map.Entry<String, JsonElement> entry : data.entrySet())
		{
			JsonObject e = entry.getValue().getAsJsonObject();
			java.util.function.Function<String, Integer> n = key -> e.has(key) ? e.get(key).getAsInt() : 0;
			int number = n.apply("slot");
			Dps.Slot slot = number == 13 ? entry.getKey().contains("arrow") ? Dps.Slot.ARROWS : Dps.Slot.AMMO
				: new Dps.Slot[]{Dps.Slot.HEAD, Dps.Slot.CAPE, Dps.Slot.NECK, Dps.Slot.WEAPON, Dps.Slot.BODY, Dps.Slot.SHIELD,
				null, Dps.Slot.LEGS, null, Dps.Slot.HANDS, Dps.Slot.FEET, null, Dps.Slot.RING}[number];
			pieces.put(entry.getKey().toLowerCase(), new Dps.Piece(entry.getKey(), slot, n.apply("astab"), n.apply("aslash"),
				n.apply("acrush"), n.apply("arange"), n.apply("str"), n.apply("rstr"), n.apply("aspeed"), e.has("is2h")));
		}
		return new Advisor.Catalog()
		{
			@Override
			public Setups.Quote of(String name)
			{
				return new Setups.Quote(1, 10_000_000);
			}

			@Override
			public Dps.Piece piece(String name)
			{
				return pieces.get(name.toLowerCase());
			}
		};
	}

	static List<Run.GearItem> gear(String... names)
	{
		List<Run.GearItem> out = new ArrayList<>();
		for (String name : names)
		{
			out.add(new Run.GearItem(name, 1, 0));
		}
		return out;
	}

	private static final String[] MINE = {"Masori mask", "Blessed Dizana's quiver", "Necklace of anguish", "Twisted bow",
		"Masori body", "Masori chaps", "Barrows gloves", "Avernic treads (max)", "Lightbearer", "Rada's blessing 3",
		"Seeking dragon arrow", "Oathplate helm", "Fire cape", "Amulet of rancour", "Soulreaper axe", "Oathplate chest",
		"Oathplate legs", "Ferocious gloves"};

	/** The same gear scored by the colo log's Python model on 3 Dec: waves 10.547, Sol 10.362. */
	@Test
	public void matchesTheDashboard()
	{
		Advisor.Catalog catalog = catalog();
		Advisor.Advice waves = Advisor.of(gear("Masori mask", "Blessed Dizana's quiver", "Necklace of anguish", "Twisted bow",
			"Masori body", "Masori chaps", "Barrows gloves", "Avernic treads (max)", "Lightbearer", "Rada's blessing 3",
			"Seeking dragon arrow"), Advisor.Track.WAVES, Advisor.Order.GAIN, MAXED, catalog);
		assertNull(waves.getProblem());
		assertEquals(10.547, waves.getDps(), 0.001);
		Advisor.Advice sol = Advisor.of(gear("Oathplate helm", "Fire cape", "Amulet of rancour", "Soulreaper axe",
			"Oathplate chest", "Oathplate legs", "Ferocious gloves", "Avernic treads (max)", "Lightbearer",
			"Rada's blessing 3"), Advisor.Track.SOL, Advisor.Order.GAIN, MAXED, catalog);
		assertEquals(10.362, sol.getDps(), 0.001);
		// carried all together, each track picks its own pieces; a switch can only add damage
		assertTrue(Advisor.of(gear(MINE), Advisor.Track.WAVES, Advisor.Order.GAIN, MAXED, catalog).getDps() >= waves.getDps());
		Advisor.Advice both = Advisor.of(gear(MINE), Advisor.Track.SOL, Advisor.Order.GAIN, MAXED, catalog);
		assertEquals("Soulreaper axe", both.getLoadout().get(Dps.Slot.WEAPON).getName());
		assertEquals("Oathplate chest", both.getLoadout().get(Dps.Slot.BODY).getName());
	}

	@Test
	public void crystalSetAndUpgrades()
	{
		Advisor.Catalog catalog = catalog();
		List<Run.GearItem> bare = gear("Bow of faerdhinen", "Armadyl helmet", "Armadyl chestplate", "Armadyl chainskirt",
			"Necklace of anguish", "Barrows gloves", "Pegasian boots");
		List<Run.GearItem> crystal = gear("Bow of faerdhinen", "Crystal helm", "Crystal body", "Crystal legs",
			"Necklace of anguish", "Barrows gloves", "Pegasian boots");
		double before = Advisor.of(bare, Advisor.Track.WAVES, Advisor.Order.GAIN, MAXED, catalog).getDps();
		Advisor.Advice with = Advisor.of(crystal, Advisor.Track.WAVES, Advisor.Order.GAIN, MAXED, catalog);
		assertTrue(before + " " + with.getDps(), with.getDps() > before * 1.2); // the set bonus
		assertFalse(with.getSteps().isEmpty());
		assertTrue(with.getSteps().stream().anyMatch(s -> s.getBuy().contains("Twisted bow")));
		// someone in Armadyl with the bow is offered the crystal pieces
		Advisor.Advice offered = Advisor.of(bare, Advisor.Track.WAVES, Advisor.Order.VALUE, MAXED, catalog);
		assertTrue(offered.getSteps().stream().anyMatch(s -> s.getBuy().get(0).startsWith("Crystal")));
		// with a crystal bow the set bonus makes the crystal body beat the better-statted Masori body
		double crystalBody = Advisor.of(gear("Bow of faerdhinen", "Crystal body"), Advisor.Track.WAVES, Advisor.Order.GAIN,
			MAXED, catalog).getDps();
		double masoriBody = Advisor.of(gear("Bow of faerdhinen", "Masori body"), Advisor.Track.WAVES, Advisor.Order.GAIN,
			MAXED, catalog).getDps();
		assertTrue(crystalBody + " " + masoriBody, crystalBody > masoriBody);
		// lower levels, less damage
		assertTrue(Advisor.of(crystal, Advisor.Track.WAVES, Advisor.Order.GAIN, new Dps.Levels(80, 80, 80), catalog).getDps()
			< with.getDps());
		// nothing to score: say so rather than guess
		assertNotNull(Advisor.of(crystal, Advisor.Track.SOL, Advisor.Order.GAIN, MAXED, catalog).getProblem());
		assertNotNull(Advisor.of(gear("Twisted bow"), Advisor.Track.WAVES, Advisor.Order.GAIN, MAXED, catalog).getProblem());
		for (Advisor.Suggestion step : with.getSteps())
		{
			System.out.println("CRYSTAL " + step.getBuy() + " for " + step.getReplaces() + " +" + String.format("%.1f", step.getGain()));
		}
		for (Advisor.Suggestion step : Advisor.of(gear(MINE), Advisor.Track.SOL, Advisor.Order.GAIN, MAXED, catalog).getSteps())
		{
			System.out.println("SOL " + step.getBuy() + " for " + step.getReplaces() + " +" + String.format("%.1f", step.getGain()));
		}
	}

	@Test
	public void crossbowsNeedBoltsAndBowsNeedArrows()
	{
		Dps.Piece rune = new Dps.Piece("Rune crossbow", Dps.Slot.WEAPON, 0, 0, 0, 90, 0, 0, 5, false);
		Dps.Piece sunlight = new Dps.Piece("Hunters' sunlight crossbow", Dps.Slot.WEAPON, 0, 0, 0, 79, 0, 0, 4, false);
		Dps.Piece yew = new Dps.Piece("Yew shortbow", Dps.Slot.WEAPON, 0, 0, 0, 8, 0, 0, 4, false);
		Dps.Piece bolts = new Dps.Piece("Runite bolts", Dps.Slot.ARROWS, 0, 0, 0, 0, 0, 115, 0, false);
		Dps.Piece antler = new Dps.Piece("Sunlight antler bolts", Dps.Slot.ARROWS, 0, 0, 0, 0, 0, 55, 0, false);
		Dps.Piece arrows = new Dps.Piece("Rune arrow", Dps.Slot.ARROWS, 0, 0, 0, 0, 0, 49, 0, false);
		assertTrue(Dps.waves(Map.of(Dps.Slot.WEAPON, rune, Dps.Slot.ARROWS, bolts), MAXED) > 0);
		assertEquals(0, Dps.waves(Map.of(Dps.Slot.WEAPON, rune, Dps.Slot.ARROWS, arrows), MAXED), 0);
		assertEquals(0, Dps.waves(Map.of(Dps.Slot.WEAPON, yew, Dps.Slot.ARROWS, bolts), MAXED), 0);
		assertTrue(Dps.waves(Map.of(Dps.Slot.WEAPON, yew, Dps.Slot.ARROWS, arrows), MAXED) > 0);
		assertTrue(Dps.waves(Map.of(Dps.Slot.WEAPON, sunlight, Dps.Slot.ARROWS, antler), MAXED) > 0);
		assertEquals(0, Dps.waves(Map.of(Dps.Slot.WEAPON, sunlight, Dps.Slot.ARROWS, bolts), MAXED), 0);
	}

	@Test
	public void gearYouCannotWearYetIsNotOffered()
	{
		assertTrue(Advisor.allowed("Masori body", new Dps.Levels(99, 99, 99, 99)));
		assertFalse(Advisor.allowed("Masori body", new Dps.Levels(60, 60, 70, 99)));
		assertFalse(Advisor.allowed("Karil's coif", new Dps.Levels(99, 99, 99, 60)));
		assertFalse(Advisor.allowed("Dragon crossbow", new Dps.Levels(1, 1, 60, 99)));
		assertTrue(Advisor.allowed("Dragon crossbow", new Dps.Levels(1, 1, 64, 1)));
		assertTrue(Advisor.allowed("Item nobody listed", new Dps.Levels(1, 1, 1, 1)));
	}

	@Test
	public void someCrossbowsOnlyTakeTheirOwnAmmunition()
	{
		Dps.Piece karils = new Dps.Piece("Karil's crossbow", Dps.Slot.WEAPON, 0, 0, 0, 84, 0, 0, 4, true);
		Dps.Piece dorgeshuun = new Dps.Piece("Dorgeshuun crossbow", Dps.Slot.WEAPON, 0, 0, 0, 42, 0, 0, 5, false);
		Dps.Piece bolts = new Dps.Piece("Runite bolts", Dps.Slot.ARROWS, 0, 0, 0, 0, 0, 115, 0, false);
		Dps.Piece rack = new Dps.Piece("Bolt rack", Dps.Slot.ARROWS, 0, 0, 0, 0, 0, 55, 0, false);
		Dps.Piece bone = new Dps.Piece("Bone bolts", Dps.Slot.ARROWS, 0, 0, 0, 0, 0, 49, 0, false);
		assertFalse(Dps.fires(karils, bolts));
		assertTrue(Dps.fires(karils, rack));
		assertFalse(Dps.fires(dorgeshuun, bolts));
		assertTrue(Dps.fires(dorgeshuun, bone));
	}

	@Test
	public void aShieldAddsNothingToATwoHandedWeaponAndJavelinsAreNotAmmunition()
	{
		Dps.Piece bow = new Dps.Piece("Twisted bow", Dps.Slot.WEAPON, 0, 0, 0, 70, 0, 20, 6, true);
		Dps.Piece arrows = new Dps.Piece("Dragon arrow", Dps.Slot.ARROWS, 0, 0, 0, 0, 0, 60, 0, false);
		Dps.Piece ward = new Dps.Piece("Twisted buckler", Dps.Slot.SHIELD, 0, 0, 0, 18, 0, 10, 0, false);
		Dps.Piece javelin = new Dps.Piece("Dragon javelin", Dps.Slot.AMMO, 0, 0, 0, 0, 0, 150, 0, false);
		double plain = Dps.waves(Map.of(Dps.Slot.WEAPON, bow, Dps.Slot.ARROWS, arrows), MAXED);
		assertEquals(plain, Dps.waves(Map.of(Dps.Slot.WEAPON, bow, Dps.Slot.ARROWS, arrows, Dps.Slot.SHIELD, ward), MAXED), 0);
		assertEquals(plain, Dps.waves(Map.of(Dps.Slot.WEAPON, bow, Dps.Slot.ARROWS, arrows, Dps.Slot.AMMO, javelin), MAXED), 0);
	}

	@Test
	public void weaponsWhoseMechanicsAreNotModelledAreNotScored()
	{
		Dps.Piece ascension = new Dps.Piece("Ascension crossbows", Dps.Slot.WEAPON, 0, 0, 0, 34, 0, 0, 3, true);
		assertFalse(Dps.ranged(ascension));
	}
}
