package com.colosseumtracker;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import lombok.Value;

/**
 * Suggests upgrades for a set of gear: finds the best waves and Sol loadouts in what you have, then tries buying better
 * items one step at a time at current prices. It ranks damage only, not defence, healing or comfort.
 */
public class Advisor
{
	public enum Track
	{
		WAVES, SOL
	}

	public enum Order
	{
		VALUE, GAIN
	}

	/** Where item bonuses and prices come from. */
	public interface Catalog extends Setups.Prices
	{
		/** @return the item's bonuses, or null if unknown or not worn */
		Dps.Piece piece(String name);
	}

	@Value
	public static class Suggestion
	{
		List<String> buy;
		/** What comes off, in the same order as it was worn; may be empty. */
		List<String> replaces;
		/** Price less what is sold, after tax. */
		long cost;
		long total;
		/** Percent more damage than the step before, and than today. */
		double gain;
		double gainSoFar;
		long feeAfter;
		/** Something to know about this step, or null. */
		String note;
	}

	@Value
	public static class Advice
	{
		/** Why nothing can be said, or null. */
		String problem;
		/** The loadout found in your gear. */
		Map<Dps.Slot, Dps.Piece> loadout;
		double dps;
		List<Suggestion> steps;
	}

	private static final double LEAST_GAIN = 0.003;
	private static final int STEPS = 6;
	private static final long MOST_COMBINATIONS = 100_000;

	/** Items not sold as themselves: what to buy instead, and how many. */
	private static final Map<String, Object[]> BOUGHT_AS = new LinkedHashMap<>();
	private static final Map<String, String> NOTES = new LinkedHashMap<>();

	static
	{
		bought("Crystal helm", "Crystal armour seed", 1);
		bought("Crystal body", "Crystal armour seed", 3);
		bought("Crystal legs", "Crystal armour seed", 2);
		bought("Bow of faerdhinen", "Bow of Faerdhinen (inactive)", 1);
		bought("Blade of saeldor", "Blade of Saeldor (inactive)", 1);
		bought("Scythe of vitur", "Scythe of Vitur (uncharged)", 1);
		bought("Ferocious gloves", "Hydra leather", 1);
		NOTES.put("Dragon arrow", "arrows are a running cost");
		NOTES.put("Dragon bolts", "bolts are a running cost; special bolt effects are not counted");
		NOTES.put("Runite bolts", "bolts are a running cost; special bolt effects are not counted");
		NOTES.put("Crystal helm", "made from seeds; needs crystal shards and skill levels");
		NOTES.put("Crystal body", "made from seeds; needs crystal shards and skill levels");
		NOTES.put("Crystal legs", "made from seeds; needs crystal shards and skill levels");
		NOTES.put("Bow of faerdhinen", "needs crystal shards to run");
		NOTES.put("Blade of saeldor", "needs crystal shards to run");
		NOTES.put("Scythe of vitur", "costs blood runes and vials to run");
		NOTES.put("Soulreaper axe", "figured at 5 stacks, which cost hitpoints");
		NOTES.put("Archers ring (i)", "priced as the plain ring; imbue it yourself and it cannot be sold");
		NOTES.put("Berserker ring (i)", "priced as the plain ring; imbue it yourself and it cannot be sold");
		NOTES.put("Ferocious gloves", "needs 72 Crafting to make");
	}

	/** Made into something that cannot be sold on, whatever the price data says. */
	private static final Set<String> UNSELLABLE = new HashSet<>(Arrays.asList("crystal helm", "crystal body", "crystal legs",
		"archers ring (i)", "berserker ring (i)",
		"ferocious gloves"));

	private static void bought(String item, String as, int count)
	{
		BOUGHT_AS.put(item, new Object[]{as, count});
	}

	/**
	 * Levels needed to wear an item: attack, strength, ranged, defence (0 = none). Only figures that two sources agreed on
	 * are here; an item that is not listed is never held back, so a missing entry cannot hide a step.
	 */
	private static final Map<String, int[]> NEEDS = new LinkedHashMap<>();

	static
	{
		need("Rune crossbow", 0, 0, 61, 0);
		need("Dragon crossbow", 0, 0, 64, 0);
		need("Armadyl crossbow", 0, 0, 70, 0);
		need("Zaryte crossbow", 0, 0, 80, 0);
		need("Bow of faerdhinen", 0, 0, 80, 0);
		need("Crystal helm", 0, 0, 0, 70);
		need("Crystal body", 0, 0, 0, 70);
		need("Crystal legs", 0, 0, 0, 70);
		for (String piece : new String[]{"Karil's coif", "Karil's leathertop", "Karil's leatherskirt", "Armadyl helmet",
			"Armadyl chestplate", "Armadyl chainskirt"})
		{
			need(piece, 0, 0, 70, 70);
		}
		for (String piece : new String[]{"Masori mask", "Masori body", "Masori chaps"})
		{
			need(piece, 0, 0, 80, 30);
			need(piece + " (f)", 0, 0, 80, 80);
		}
		need("Hunters' crossbow", 0, 0, 50, 0);
		need("Magic shortbow", 0, 0, 50, 0);
		need("Dragonfire ward", 0, 0, 70, 75);
		need("Twisted buckler", 0, 0, 75, 75);
		need("Dragonfire shield", 0, 0, 0, 75);
		need("Rondache", 0, 0, 0, 80);
		need("Toktz-ket-xil", 0, 5, 0, 60);
		need("Granite gloves", 0, 0, 0, 50);
		need("Dragonstone gauntlets", 0, 0, 0, 40);
		need("Ranger boots", 0, 0, 40, 0);
		need("Pegasian boots", 0, 0, 75, 0);
		need("Ava's assembler", 0, 0, 70, 0);
		need("Dragon scimitar", 60, 0, 0, 0);
		need("Zamorakian hasta", 70, 0, 0, 0);
		need("Abyssal bludgeon", 70, 70, 0, 0);
		for (String weapon : new String[]{"Ghrazi rapier", "Blade of saeldor", "Noxious halberd", "Inquisitor's mace"})
		{
			need(weapon, 80, 0, 0, 0);
		}
		need("Osmumten's fang", 82, 0, 0, 0);
		need("Soulreaper axe", 80, 80, 0, 0);
		need("Fighter torso", 0, 0, 0, 40);
		need("Bandos chestplate", 0, 0, 0, 65);
		need("Torva full helm", 0, 0, 0, 80);
		need("Torva platebody", 0, 0, 0, 80);
		need("Torva platelegs", 0, 0, 0, 80);
	}

	private static void need(String item, int attack, int strength, int ranged, int defence)
	{
		NEEDS.put(item.toLowerCase(), new int[]{attack, strength, ranged, defence});
	}

	/** Whether the levels allow wearing the item; true for anything not in the table. */
	static boolean allowed(String item, Dps.Levels levels)
	{
		int[] need = NEEDS.get(item.toLowerCase());
		return need == null || levels.getAttack() >= need[0] && levels.getStrength() >= need[1]
			&& levels.getRanged() >= need[2] && levels.getDefence() >= need[3];
	}

	private static final String[][] WAVE_BUYS = {
		{"Twisted bow", "Dragon arrow"}, {"Twisted bow", "Dragon arrow", "Masori mask", "Masori body", "Masori chaps"},
		{"Hunters' crossbow", "Runite bolts"}, {"Magic shortbow", "Dragon arrow"}, {"Dragonfire ward"}, {"Twisted buckler"},
		{"Rune crossbow", "Runite bolts"}, {"Dragon crossbow", "Dragon bolts"}, {"Armadyl crossbow", "Dragon bolts"},
		{"Zaryte crossbow", "Dragon bolts"}, {"Karil's coif"}, {"Karil's leathertop"}, {"Karil's leatherskirt"},
		{"Ranger boots"}, {"Archers ring"}, {"Archers ring (i)"}, {"Ava's assembler"},
		{"Bow of faerdhinen"}, {"Crystal helm"}, {"Crystal body"}, {"Crystal legs"},
		{"Crystal helm", "Crystal body", "Crystal legs"}, {"Bow of faerdhinen", "Crystal helm", "Crystal body", "Crystal legs"},
		{"Armadyl helmet"}, {"Armadyl chestplate"}, {"Armadyl chainskirt"}, {"Masori mask"}, {"Masori body"},
		{"Masori chaps"}, {"Masori mask (f)"}, {"Masori body (f)"}, {"Masori chaps (f)"}, {"Necklace of anguish"},
		{"Necklace of rupture"}, {"Zaryte vambraces"}, {"Pegasian boots"}, {"Venator ring"}
	};
	private static final String[][] SOL_BUYS = {
		{"Dragon scimitar"}, {"Dragon sword"}, {"Inquisitor's mace"}, {"Fighter torso"}, {"Dragon defender"},
		{"Dragon boots"}, {"Brimstone ring"}, {"Rondache"}, {"Dragonfire shield"}, {"Toktz-ket-xil"}, {"Granite gloves"},
		{"Dragonstone gauntlets"}, {"Berserker ring"}, {"Berserker ring (i)"}, {"Abyssal whip"}, {"Zamorakian hasta"}, {"Abyssal bludgeon"}, {"Ghrazi rapier"}, {"Blade of saeldor"},
		{"Osmumten's fang"}, {"Noxious halberd"}, {"Soulreaper axe"}, {"Scythe of vitur"}, {"Oathplate helm"},
		{"Oathplate chest"}, {"Oathplate legs"}, {"Bandos chestplate"}, {"Bandos tassets"}, {"Torva full helm"},
		{"Torva platebody"}, {"Torva platelegs"}, {"Amulet of fury"}, {"Amulet of torture"}, {"Amulet of rancour"},
		{"Ferocious gloves"}, {"Primordial boots"}, {"Bellator ring"}, {"Ultor ring"}
	};

	/** Every item that might be suggested, for looking their bonuses and prices up ahead of time. */
	public static Set<String> candidates()
	{
		Set<String> out = new java.util.LinkedHashSet<>();
		for (String[][] list : Arrays.asList(WAVE_BUYS, SOL_BUYS))
		{
			for (String[] buy : list)
			{
				out.addAll(Arrays.asList(buy));
			}
		}
		return out;
	}

	/** The names whose prices are needed to cost the candidates. */
	public static Set<String> priced()
	{
		Set<String> out = candidates();
		BOUGHT_AS.values().forEach(as -> out.add((String) as[0]));
		return out;
	}

	public static long price(String item, Setups.Prices prices)
	{
		Object[] as = BOUGHT_AS.get(item);
		return as == null ? prices.of(item).getPrice() : prices.of((String) as[0]).getPrice() * (Integer) as[1];
	}

	public static Advice of(List<Run.GearItem> gear, Track track, Order order, Dps.Levels levels, Catalog catalog)
	{
		Map<Dps.Slot, Dps.Piece> loadout = best(gear, track, levels, catalog);
		if (loadout == null)
		{
			return new Advice(track == Track.WAVES
				? "Can't rank this setup for the waves: it needs a bow or crossbow the damage model knows (Twisted bow,"
				+ " Bow of faerdhinen, crystal bow, shortbows, crossbows), with arrows or bolts to fit it unless it is crystal."
				: "Can't rank this setup for Sol: it needs a melee weapon the damage model knows (for example whip, fang, rapier,"
				+ " Saeldor, Soulreaper axe or scythe).", null, 0, new ArrayList<>());
		}
		Map<Dps.Slot, Dps.Piece> other = best(gear, track == Track.WAVES ? Track.SOL : Track.WAVES, levels, catalog);
		Set<String> shared = new HashSet<>();
		if (other != null)
		{
			other.values().forEach(p -> shared.add(p.getName().toLowerCase()));
		}
		double start = score(loadout, track, levels);
		double now = start;
		Set<String> owned = new HashSet<>();
		gear.forEach(g -> own(owned, g.getName()));
		List<Run.GearItem> carried = new ArrayList<>(Setups.priced(gear, catalog));
		Map<Dps.Slot, Dps.Piece> current = Dps.copy(loadout);
		List<Suggestion> steps = new ArrayList<>();
		long total = 0;
		String[][] buys = track == Track.WAVES ? WAVE_BUYS : SOL_BUYS;
		while (steps.size() < STEPS)
		{
			Trial chosen = null;
			List<String[]> options = new ArrayList<>();
			List<String[]> weak = new ArrayList<>();
			for (String[] buy : buys)
			{
				Trial trial = attempt(buy, current, owned, shared, track, levels, catalog);
				if (trial == null)
				{
					continue;
				}
				if (trial.dps / now - 1 >= LEAST_GAIN)
				{
					chosen = better(chosen, trial, now, order);
				}
				else if (buy.length == 1)
				{
					weak.add(buy);
				}
			}
			// two items that add little alone can add a lot together, as maximum hits round down
			for (int i = 0; i < weak.size(); i++)
			{
				for (int j = i + 1; j < weak.size(); j++)
				{
					options.add(new String[]{weak.get(i)[0], weak.get(j)[0]});
				}
			}
			for (String[] pair : options)
			{
				Trial trial = attempt(pair, current, owned, shared, track, levels, catalog);
				if (trial != null && trial.dps / now - 1 >= 2 * LEAST_GAIN)
				{
					chosen = better(chosen, trial, now, order);
				}
			}
			if (chosen == null)
			{
				break;
			}
			total += Math.max(0, chosen.cost);
			for (String sold : chosen.replaced)
			{
				carried.removeIf(item -> item.getName().equalsIgnoreCase(sold) && !shared.contains(sold.toLowerCase()));
				disown(owned, sold);
			}
			List<String> notes = new ArrayList<>();
			for (String item : chosen.bought)
			{
				Run.GearItem added = new Run.GearItem(item, 1, price(item, catalog));
				carried.add(added);
				own(owned, item);
				String note = NOTES.get(item);
				if (note != null && !notes.contains(note))
				{
					notes.add(note);
				}
			}
			for (String sold : chosen.replaced)
			{
				if (shared.contains(sold.toLowerCase()))
				{
					notes.add("keep " + sold + " for your other loadout");
				}
			}
			steps.add(new Suggestion(chosen.bought, chosen.replaced, chosen.cost, total, 100 * (chosen.dps / now - 1),
				100 * (chosen.dps / start - 1), Fees.of(carried, catalog.protectItem()).fee(), notes.isEmpty() ? null : String.join("; ", notes)));
			current = chosen.loadout;
			now = chosen.dps;
		}
		return new Advice(null, loadout, start, steps);
	}

	private static class Trial
	{
		Map<Dps.Slot, Dps.Piece> loadout;
		List<String> bought;
		List<String> replaced;
		long cost;
		double dps;
	}

	private static Trial better(Trial held, Trial trial, double now, Order order)
	{
		if (held == null)
		{
			return trial;
		}
		double a = trial.dps / now - 1;
		double b = held.dps / now - 1;
		if (order == Order.VALUE)
		{
			a /= Math.max(1, trial.cost);
			b /= Math.max(1, held.cost);
		}
		return a > b ? trial : held;
	}

	/** The loadout after buying these, or null if that is not possible or not wanted. */
	private static Trial attempt(String[] buy, Map<Dps.Slot, Dps.Piece> current, Set<String> owned, Set<String> shared,
		Track track, Dps.Levels levels, Catalog catalog)
	{
		Map<Dps.Slot, Dps.Piece> next = Dps.copy(current);
		List<String> bought = new ArrayList<>();
		Map<Dps.Slot, Dps.Piece> removed = new EnumMap<>(Dps.Slot.class);
		long cost = 0;
		for (String item : buy)
		{
			if (owned.contains(plain(item)))
			{
				continue; // part of a set you already have
			}
			if (!allowed(item, levels))
			{
				return null; // a step you could not wear yet is not offered
			}
			Dps.Piece piece = catalog.piece(item);
			long price = price(item, catalog);
			if (piece == null || price <= 0 || bought.stream().anyMatch(b -> catalog.piece(b).getSlot() == piece.getSlot()))
			{
				return null;
			}
			if (piece.getSlot() == Dps.Slot.ARROWS && next.containsKey(Dps.Slot.ARROWS)
				&& Dps.fires(next.get(Dps.Slot.WEAPON), next.get(Dps.Slot.ARROWS)))
			{
				continue; // only there for someone with no ammunition that fits yet
			}
			Dps.Piece worn = next.put(piece.getSlot(), piece);
			if (worn != null)
			{
				removed.put(worn.getSlot(), worn);
			}
			if (piece.isTwoHanded() && next.get(Dps.Slot.SHIELD) != null)
			{
				removed.put(Dps.Slot.SHIELD, next.remove(Dps.Slot.SHIELD));
			}
			bought.add(item);
			cost += price;
		}
		if (bought.isEmpty())
		{
			return null;
		}
		double dps = score(next, track, levels);
		if (dps <= 0)
		{
			return null;
		}
		Trial trial = new Trial();
		trial.replaced = new ArrayList<>();
		for (Dps.Piece worn : removed.values())
		{
			trial.replaced.add(worn.getName());
			if (!shared.contains(worn.getName().toLowerCase()) && !UNSELLABLE.contains(plain(worn.getName())))
			{
				cost -= Setups.afterTax(catalog.of(worn.getName()).getPrice());
			}
		}
		trial.loadout = next;
		trial.bought = bought;
		trial.cost = cost;
		trial.dps = dps;
		return trial;
	}

	/** Suffixes of versions that are strictly better than the plain item: imbued, fortified, recoloured, stalwart. */
	private static final String[] VERSIONS = {" (i)", " (f)", " (c)", " (s)"};

	/** The plain item behind a better version ("berserker ring (i)" gives "berserker ring"), or the name itself. */
	private static String base(String plain)
	{
		for (String suffix : VERSIONS)
		{
			if (plain.endsWith(suffix))
			{
				return plain.substring(0, plain.length() - suffix.length());
			}
		}
		return plain;
	}

	/** Owning a better version counts as owning the plain item, but not the other way round. */
	private static void own(Set<String> owned, String name)
	{
		owned.add(plain(name));
		owned.add(base(plain(name)));
	}

	private static void disown(Set<String> owned, String name)
	{
		owned.remove(plain(name));
		owned.remove(base(plain(name)));
	}

	/** Whether having this item means you already have what was wanted. */
	public static boolean counts(String have, String wanted)
	{
		return plain(have).equals(plain(wanted)) || base(plain(have)).equals(plain(wanted));
	}

	private static String plain(String name)
	{
		return name.toLowerCase().replace(" (or)", "").replace(" (o)", "");
	}

	private static double score(Map<Dps.Slot, Dps.Piece> loadout, Track track, Dps.Levels levels)
	{
		return track == Track.WAVES ? Dps.waves(loadout, levels) : Dps.melee(loadout, levels);
	}

	/** The strongest loadout for a track made of what you have, or null if none can be scored. */
	public static Map<Dps.Slot, Dps.Piece> best(List<Run.GearItem> gear, Track track, Dps.Levels levels, Catalog catalog)
	{
		Map<Dps.Slot, List<Dps.Piece>> choices = new EnumMap<>(Dps.Slot.class);
		for (Run.GearItem item : gear)
		{
			Dps.Piece piece = catalog.piece(item.getName());
			if (piece == null || piece.getSlot() == Dps.Slot.WEAPON
				&& !(track == Track.WAVES ? Dps.ranged(piece) : Dps.melee(piece)))
			{
				continue;
			}
			List<Dps.Piece> list = choices.computeIfAbsent(piece.getSlot(), k -> new ArrayList<>());
			if (!list.contains(piece))
			{
				list.add(piece);
			}
		}
		if (!choices.containsKey(Dps.Slot.WEAPON))
		{
			return null;
		}
		long combinations = 1;
		for (List<Dps.Piece> list : choices.values())
		{
			combinations = Math.min(MOST_COMBINATIONS + 1, combinations * list.size());
		}
		Map<Dps.Slot, Dps.Piece> found = combinations <= MOST_COMBINATIONS
			? every(new ArrayList<>(choices.values()), 0, new EnumMap<>(Dps.Slot.class), track, levels)
			: slotBySlot(choices, track, levels);
		return found != null && score(found, track, levels) > 0 ? found : null;
	}

	private static Map<Dps.Slot, Dps.Piece> every(List<List<Dps.Piece>> slots, int index, Map<Dps.Slot, Dps.Piece> held,
		Track track, Dps.Levels levels)
	{
		if (index == slots.size())
		{
			Map<Dps.Slot, Dps.Piece> out = Dps.copy(held);
			if (out.get(Dps.Slot.WEAPON) != null && out.get(Dps.Slot.WEAPON).isTwoHanded())
			{
				out.remove(Dps.Slot.SHIELD);
			}
			return out;
		}
		Map<Dps.Slot, Dps.Piece> best = null;
		double bestScore = -1;
		for (Dps.Piece piece : slots.get(index))
		{
			held.put(piece.getSlot(), piece);
			Map<Dps.Slot, Dps.Piece> found = every(slots, index + 1, held, track, levels);
			double value = score(found, track, levels);
			if (value > bestScore)
			{
				best = found;
				bestScore = value;
			}
			held.remove(piece.getSlot());
		}
		return best;
	}

	private static Map<Dps.Slot, Dps.Piece> slotBySlot(Map<Dps.Slot, List<Dps.Piece>> choices, Track track, Dps.Levels levels)
	{
		Map<Dps.Slot, Dps.Piece> held = new EnumMap<>(Dps.Slot.class);
		choices.forEach((slot, list) -> held.put(slot, list.get(0)));
		for (int pass = 0; pass < 3; pass++)
		{
			choices.forEach((slot, list) ->
			{
				for (Dps.Piece piece : list)
				{
					Map<Dps.Slot, Dps.Piece> trial = Dps.copy(held);
					trial.put(slot, piece);
					if (score(trial, track, levels) > score(held, track, levels))
					{
						held.put(slot, piece);
					}
				}
			});
		}
		return held;
	}
}
