package com.colosseumtracker;

import java.util.ArrayList;
import java.util.List;
import javax.inject.Inject;
import net.runelite.api.Client;
import net.runelite.api.EquipmentInventorySlot;
import net.runelite.api.Item;
import net.runelite.api.ItemComposition;
import net.runelite.api.ItemContainer;
import net.runelite.api.Skill;
import net.runelite.api.gameval.VarPlayerID;
import net.runelite.api.gameval.InventoryID;
import net.runelite.api.gameval.ItemID;
import net.runelite.client.game.ItemManager;

/** Reads the gear you carry and the cash in your bank. Client thread only. */
class GearWatcher
{
	private static final int TOKEN_COINS = 1000;

	@Inject
	private Client client;
	@Inject
	private ItemManager itemManager;

	/** Worn items, and anything in the inventory that could be worn, valued at current prices. */
	List<Run.GearItem> carried()
	{
		List<Run.GearItem> out = new ArrayList<>();
		add(out, client.getItemContainer(InventoryID.WORN), true);
		add(out, client.getItemContainer(InventoryID.INV), false);
		int arrows = client.getVarpValue(VarPlayerID.DIZANAS_QUIVER_TEMP_AMMO);
		int amount = client.getVarpValue(VarPlayerID.DIZANAS_QUIVER_TEMP_AMMO_AMOUNT);
		if (arrows > 0 && amount > 0)
		{
			add(out, new Item(arrows, amount));
		}
		return out;
	}

	/** A short name for the armour set, from what is worn on the body. */
	String setup()
	{
		ItemContainer worn = client.getItemContainer(InventoryID.WORN);
		Item body = worn == null ? null : worn.getItem(EquipmentInventorySlot.BODY.getSlotIdx());
		if (body == null || body.getId() <= 0)
		{
			return null;
		}
		String name = itemManager.getItemComposition(body.getId()).getMembersName();
		return name.toLowerCase().contains("void") ? "Void" : name.split(" ")[0];
	}

	/** Coins and platinum tokens in the bank. */
	long cash(ItemContainer bank)
	{
		long total = 0;
		for (Item item : bank.getItems())
		{
			if (item.getId() == ItemID.COINS)
			{
				total += item.getQuantity();
			}
			else if (item.getId() == ItemID.PLATINUM)
			{
				total += (long) item.getQuantity() * TOKEN_COINS;
			}
		}
		return total;
	}

	/** Writes your real combat levels into the state, if they have been read. */
	void levels(Extras.State state)
	{
		if (client.getRealSkillLevel(Skill.RANGED) > 1)
		{
			state.setAttack(client.getRealSkillLevel(Skill.ATTACK));
			state.setStrength(client.getRealSkillLevel(Skill.STRENGTH));
			state.setRanged(client.getRealSkillLevel(Skill.RANGED));
			state.setDefence(client.getRealSkillLevel(Skill.DEFENCE));
		}
	}

	private void add(List<Run.GearItem> out, Item item)
	{
		ItemComposition kind = itemManager.getItemComposition(item.getId());
		Run.GearItem seen = new Run.GearItem(kind.getMembersName(), item.getQuantity(),
			(long) itemManager.getItemPrice(item.getId()) * item.getQuantity());
		seen.setId(item.getId());
		out.add(seen);
	}

	private void add(List<Run.GearItem> out, ItemContainer container, boolean worn)
	{
		if (container == null)
		{
			return;
		}
		for (Item item : container.getItems())
		{
			if (item.getId() <= 0 || item.getQuantity() <= 0)
			{
				continue;
			}
			ItemComposition kind = itemManager.getItemComposition(item.getId());
			if (worn || wearable(kind.getInventoryActions()))
			{
				Run.GearItem seen = new Run.GearItem(kind.getMembersName(), item.getQuantity(),
					(long) itemManager.getItemPrice(item.getId()) * item.getQuantity());
				seen.setId(item.getId());
				out.add(seen);
			}
		}
	}

	private static boolean wearable(String[] actions)
	{
		for (String action : actions)
		{
			if ("Wear".equalsIgnoreCase(action) || "Wield".equalsIgnoreCase(action))
			{
				return true;
			}
		}
		return false;
	}
}
