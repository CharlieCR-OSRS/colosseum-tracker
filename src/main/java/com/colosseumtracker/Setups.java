package com.colosseumtracker;

import java.util.ArrayList;
import java.util.List;
import lombok.Data;
import lombok.Value;

/**
 * Gear setups you have saved, each with the upgrades you are saving towards. Only names and ids are kept: every price
 * and total is worked out again from current prices.
 */
public class Setups
{
	@Data
	public static class Setup
	{
		private String name;
		private List<Run.GearItem> items = new ArrayList<>();
		/** In the order you mean to buy them. */
		private List<Upgrade> upgrades = new ArrayList<>();
	}

	@Data
	public static class Upgrade
	{
		private String item;
		/** The item in the setup it takes the place of, null if it is simply added. */
		private String replaces;
	}

	/** An item's id and current price for one of it. */
	@Value
	public static class Quote
	{
		int id;
		long price;
	}

	/** The setup the plugin keeps by itself from what you take into wave 1. */
	public static final String AUTO = "My Colosseum gear";

	public interface Prices
	{
		/** Whether death fees should be figured with the Protect Item prayer. */
		default boolean protectItem()
		{
			return false;
		}

		/** @return the quote for an item by name, never null: an unknown item has id 0 and price 0 */
		Quote of(String name);
	}

	@Value
	public static class Step
	{
		Upgrade upgrade;
		long price;
		/** What selling the replaced item brings in after Grand Exchange tax. */
		long resale;
		long net;
		/** Net cost of this step and all before it. */
		long total;
		/** The estimated death fee once this and the earlier steps are made. */
		long feeAfter;
	}

	private static final double TAX = 0.02;
	private static final long TAX_CAP = 5_000_000;
	private static final long UNTAXED_UNDER = 50;

	/**
	 * Takes upgrades you now own off the ladder. In a setup you saved yourself the bought item also takes the old one's
	 * place; the automatic setup is refreshed from your gear anyway.
	 *
	 * @return true if anything changed
	 */
	public static boolean tickOff(Setup setup, List<Run.GearItem> carried)
	{
		boolean changed = false;
		for (java.util.Iterator<Upgrade> it = setup.getUpgrades().iterator(); it.hasNext(); )
		{
			Upgrade upgrade = it.next();
			Run.GearItem bought = carried.stream()
				.filter(item -> plain(item.getName()).equals(plain(upgrade.getItem())))
				.findFirst()
				.orElse(null);
			if (bought == null)
			{
				continue;
			}
			it.remove();
			changed = true;
			if (!AUTO.equals(setup.getName()))
			{
				List<Run.GearItem> items = new ArrayList<>(setup.getItems());
				items.removeIf(item -> item.getName().equalsIgnoreCase(upgrade.getReplaces()));
				items.add(bought);
				setup.setItems(items);
			}
		}
		return changed;
	}

	private static String plain(String name)
	{
		return name.toLowerCase().replace(" (or)", "").replace(" (o)", "");
	}

	/** The items with their value at current prices. */
	public static List<Run.GearItem> priced(List<Run.GearItem> items, Prices prices)
	{
		List<Run.GearItem> out = new ArrayList<>();
		for (Run.GearItem item : items)
		{
			Quote quote = prices.of(item.getName());
			Run.GearItem now = new Run.GearItem(item.getName(), item.getQuantity(), quote.getPrice() * item.getQuantity());
			now.setId(item.getId() > 0 ? item.getId() : quote.getId());
			out.add(now);
		}
		return out;
	}

	static long afterTax(long price)
	{
		return price < UNTAXED_UNDER ? price : price - Math.min(TAX_CAP, (long) (price * TAX));
	}

	/** The upgrade list applied one step after another. */
	public static List<Step> ladder(Setup setup, Prices prices)
	{
		List<Run.GearItem> worn = priced(setup.getItems(), prices);
		List<Step> out = new ArrayList<>();
		long total = 0;
		for (Upgrade upgrade : setup.getUpgrades())
		{
			long resale = 0;
			for (int i = 0; i < worn.size(); i++)
			{
				Run.GearItem old = worn.get(i);
				if (old.getName().equalsIgnoreCase(upgrade.getReplaces()))
				{
					resale = afterTax(old.getValue() / Math.max(1, old.getQuantity())) * old.getQuantity();
					worn.remove(i);
					break;
				}
			}
			Quote quote = new Quote(prices.of(upgrade.getItem()).getId(), Advisor.price(upgrade.getItem(), prices));
			Run.GearItem bought = new Run.GearItem(upgrade.getItem(), 1, quote.getPrice());
			bought.setId(quote.getId());
			worn.add(bought);
			long net = quote.getPrice() - resale;
			total += net;
			out.add(new Step(upgrade, quote.getPrice(), resale, net, total, Fees.of(worn, prices.protectItem()).fee()));
		}
		return out;
	}
}
