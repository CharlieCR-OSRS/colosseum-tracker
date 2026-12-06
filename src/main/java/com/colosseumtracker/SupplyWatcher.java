package com.colosseumtracker;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import javax.inject.Inject;
import javax.inject.Singleton;
import lombok.extern.slf4j.Slf4j;
import net.runelite.api.Client;
import net.runelite.api.EnumComposition;
import net.runelite.api.EnumID;
import net.runelite.api.Item;
import net.runelite.api.ItemComposition;
import net.runelite.api.ItemContainer;
import net.runelite.api.Skill;
import net.runelite.api.gameval.InterfaceID;
import net.runelite.api.gameval.InventoryID;
import net.runelite.api.gameval.VarPlayerID;
import net.runelite.api.gameval.VarbitID;
import net.runelite.client.game.ItemManager;
import net.runelite.http.api.item.ItemPrice;

/**
 * Reads what you carry each tick and prices what got used. Only used from the client thread, except
 * {@link #charge}, which works from what was already read.
 */
@Slf4j
@Singleton
class SupplyWatcher
{
	/** Supplies used this long before wave 1, such as doses drunk on the way in, belong to the run. */
	private static final long BEFORE_RUN_MS = 5 * 60 * 1000L;
	private static final long KEPT_BETWEEN_RUNS_MS = 10 * 60 * 1000L;
	private static final int SETTLE_TICKS = 5;
	private static final int AFTER_CLOSE_TICKS = 2;
	private static final int AFTER_DEATH_TICKS = 15;
	/** While one of these is open, items leave without being used. */
	private static final int[] AWAY = {
		InterfaceID.BANKMAIN, InterfaceID.BANK_DEPOSITBOX, InterfaceID.GE_OFFERS, InterfaceID.SHOPMAIN,
		InterfaceID.TRADEMAIN, InterfaceID.TRADECONFIRM, InterfaceID.SEED_VAULT, InterfaceID.GRAVESTONE_GENERIC,
		InterfaceID.GRAVESTONE_RETRIEVAL, InterfaceID.DEATH_OFFICE
	};
	private static final int[] POUCH_TYPES = {
		VarbitID.RUNE_POUCH_TYPE_1, VarbitID.RUNE_POUCH_TYPE_2, VarbitID.RUNE_POUCH_TYPE_3, VarbitID.RUNE_POUCH_TYPE_4,
		VarbitID.RUNE_POUCH_TYPE_5, VarbitID.RUNE_POUCH_TYPE_6
	};
	private static final int[] POUCH_AMOUNTS = {
		VarbitID.RUNE_POUCH_QUANTITY_1, VarbitID.RUNE_POUCH_QUANTITY_2, VarbitID.RUNE_POUCH_QUANTITY_3,
		VarbitID.RUNE_POUCH_QUANTITY_4, VarbitID.RUNE_POUCH_QUANTITY_5, VarbitID.RUNE_POUCH_QUANTITY_6
	};

	@Inject
	private Client client;
	@Inject
	private ItemManager itemManager;

	private final SupplyLedger ledger = new SupplyLedger();
	private final Map<Integer, Optional<Supplies.Kind>> kinds = new HashMap<>();
	private final Map<String, Double> unitPrices = new HashMap<>();
	private final Set<String> doses = new HashSet<>();
	private int ignoreUntil;
	private int settle = SETTLE_TICKS;

	synchronized void reset()
	{
		ledger.reset();
		settle = SETTLE_TICKS;
	}

	/** Called when you click an inventory item's option. */
	synchronized void clicked(String option, int itemId)
	{
		if (itemId > 0 && ("Drink".equalsIgnoreCase(option) || "Eat".equalsIgnoreCase(option)))
		{
			kinds.computeIfAbsent(itemId, this::classify).ifPresent(kind ->
			{
				log.debug("supplies: {} {}", option, kind.getName());
				ledger.clicked(kind.getName(), client.getTickCount());
			});
		}
	}

	synchronized void tick(boolean running)
	{
		ItemContainer inventory = client.getItemContainer(InventoryID.INV);
		if (inventory == null || (settle > 0 && settle-- > 0))
		{
			return; // just logged in: containers are still arriving
		}
		int tick = client.getTickCount();
		long now = System.currentTimeMillis();
		for (int group : AWAY)
		{
			if (client.getWidget(group, 0) != null)
			{
				if (tick > ignoreUntil)
				{
					log.debug("supplies: not counting changes while interface {} is open", group);
				}
				ignoreUntil = Math.max(ignoreUntil, tick + AFTER_CLOSE_TICKS);
			}
		}
		if (client.getBoostedSkillLevel(Skill.HITPOINTS) == 0)
		{
			ignoreUntil = Math.max(ignoreUntil, tick + AFTER_DEATH_TICKS);
		}
		ledger.update(carried(inventory), tick <= ignoreUntil, tick, now);
		if (!running)
		{
			ledger.forget(now - KEPT_BETWEEN_RUNS_MS);
		}
	}

	/** Records use that does not leave the inventory, priced at what a unit costs now. */
	synchronized void spent(String name, double units, double unitGp)
	{
		unitPrices.put(name, unitGp);
		ledger.spent(name, units, client.getTickCount(), System.currentTimeMillis());
	}

	/** Prices what was used for a finished run and writes it into the run. */
	synchronized void charge(Run run, long now)
	{
		if (!ledger.watching())
		{
			return;
		}
		List<Run.Supply> list = new ArrayList<>();
		long total = 0;
		for (Map.Entry<String, Double> used : ledger.used(run.getStarted() - BEFORE_RUN_MS, now).entrySet())
		{
			long gp = Math.round(used.getValue() * unitPrices.getOrDefault(used.getKey(), 0.0));
			list.add(new Run.Supply(used.getKey(), used.getValue(), gp, doses.contains(used.getKey())));
			total += gp;
		}
		list.sort((a, b) -> Long.compare(b.getGp(), a.getGp()));
		run.setSupplies(list);
		run.setSupplyGp(total);
		ledger.forget(now);
	}

	private Map<String, Double> carried(ItemContainer inventory)
	{
		Map<String, Double> out = new HashMap<>();
		for (ItemContainer container : new ItemContainer[]{inventory, client.getItemContainer(InventoryID.WORN)})
		{
			if (container != null)
			{
				for (Item item : container.getItems())
				{
					count(out, item.getId(), item.getQuantity());
				}
			}
		}
		count(out, client.getVarpValue(VarPlayerID.DIZANAS_QUIVER_TEMP_AMMO),
			client.getVarpValue(VarPlayerID.DIZANAS_QUIVER_TEMP_AMMO_AMOUNT));
		EnumComposition runes = client.getEnum(EnumID.RUNEPOUCH_RUNE);
		for (int i = 0; i < POUCH_TYPES.length; i++)
		{
			int type = client.getVarbitValue(POUCH_TYPES[i]);
			if (type > 0)
			{
				count(out, runes.getIntValue(type), client.getVarbitValue(POUCH_AMOUNTS[i]));
			}
		}
		return out;
	}

	private void count(Map<String, Double> out, int id, int quantity)
	{
		if (id <= 0 || quantity <= 0)
		{
			return;
		}
		kinds.computeIfAbsent(id, this::classify).ifPresent(kind ->
			out.merge(kind.getName(), kind.getUnits() * quantity, Double::sum));
	}

	private Optional<Supplies.Kind> classify(int id)
	{
		ItemComposition item = itemManager.getItemComposition(id);
		if (item.getNote() != -1)
		{
			return Optional.empty(); // noted items cannot be used
		}
		Supplies.Kind kind = Supplies.of(item.getMembersName(), item.getInventoryActions());
		if (kind != null)
		{
			unitPrices.computeIfAbsent(kind.getName(), name -> unitPrice(name, id, kind.getUnits()));
			if (kind.isDosed())
			{
				ledger.oneAtATime(kind.getName());
				doses.add(kind.getName());
			}
			if (kind.isSwallowed())
			{
				ledger.needsClick(kind.getName());
			}
		}
		return Optional.ofNullable(kind);
	}

	/** Priced from the fullest version sold, e.g. a quarter of a (4) potion, falling back to the item seen. */
	private double unitPrice(String name, int seen, double seenUnits)
	{
		int best = -1;
		double units = 0;
		for (ItemPrice price : itemManager.search(name))
		{
			if (price.getName().equalsIgnoreCase(name) && units < 1)
			{
				best = price.getId();
				units = 1;
				continue;
			}
			Supplies.Kind kind = Supplies.of(price.getName(), new String[0]);
			if (kind != null && kind.getName().equalsIgnoreCase(name) && kind.getUnits() > units)
			{
				best = price.getId();
				units = kind.getUnits();
			}
		}
		return best < 0 ? itemManager.getItemPrice(seen) / seenUnits : itemManager.getItemPrice(best) / units;
	}
}
