package com.colosseumtracker;

import java.util.Map;
import javax.inject.Inject;
import net.runelite.api.Client;
import net.runelite.api.EquipmentInventorySlot;
import net.runelite.api.Item;
import net.runelite.api.ItemContainer;
import net.runelite.api.Player;
import net.runelite.api.Projectile;
import net.runelite.api.gameval.InventoryID;
import net.runelite.api.gameval.ItemID;
import net.runelite.api.kit.KitType;
import net.runelite.client.game.ItemEquipmentStats;
import net.runelite.client.game.ItemManager;
import net.runelite.client.game.ItemStats;

/** Follows your own attacks during a run and records the charges they use. Only used from the client thread. */
class ChargeWatcher
{
	private static final String FURY = "Amulet of blood fury";
	/** A hit shows on the tick of its swing or the one after. */
	private static final int HIT_TICKS = 1;

	@Inject
	private Client client;
	@Inject
	private ItemManager itemManager;
	@Inject
	private SupplyWatcher supplies;

	/** A scythe swing waiting to see whether it does damage. */
	private Charges.Weapon pending;
	private int pendingTick;
	private int swingTick = -10;
	private Projectile lastDart;
	private int dart = -1;

	void clear()
	{
		pending = null;
		swingTick = -10;
		lastDart = null;
		dart = -1;
	}

	/** Your own animation changed. */
	void animation(int animation)
	{
		if (animation < 0)
		{
			return;
		}
		int weapon = worn(EquipmentInventorySlot.WEAPON);
		// on a tick with a switch, the weapon doing the animation may be the one still seen in your hands
		Player me = client.getLocalPlayer();
		if (Charges.of(weapon, animation) == null && me != null && me.getPlayerComposition() != null
			&& Charges.of(me.getPlayerComposition().getEquipmentId(KitType.WEAPON), animation) != null)
		{
			weapon = me.getPlayerComposition().getEquipmentId(KitType.WEAPON);
		}
		Charges.Weapon used = Charges.of(weapon, animation);
		if (used != null && used.isOnDamage())
		{
			pending = used;
			pendingTick = client.getTickCount();
		}
		else if (used != null)
		{
			charge(used);
		}
		else if (animation == Charges.BLOWPIPE_ATTACK && Charges.isBlowpipe(weapon))
		{
			shot();
		}
		if (melee(weapon))
		{
			swingTick = client.getTickCount();
		}
	}

	/** One of your hits did damage to an enemy. */
	void dealt()
	{
		int tick = client.getTickCount();
		if (pending != null && tick - pendingTick <= HIT_TICKS)
		{
			charge(pending);
			pending = null;
		}
		// blood fury uses a charge for every melee hit that lands
		if (tick - swingTick <= HIT_TICKS && worn(EquipmentInventorySlot.AMULET) == ItemID.BLOOD_AMULET)
		{
			supplies.spent(FURY + Charges.SUFFIX, 1, (double) itemManager.getItemPrice(ItemID.BLOOD_SHARD) / Charges.HITS_PER_SHARD);
		}
	}

	/** Remembers which dart your blowpipe fires, which is not otherwise shown. */
	void projectile(Projectile projectile)
	{
		Player me = client.getLocalPlayer();
		int found = Charges.dart(projectile.getId());
		if (found > 0 && projectile != lastDart && me != null && projectile.getSourceActor() == me)
		{
			lastDart = projectile;
			dart = found;
		}
	}

	private void shot()
	{
		use(ItemID.SNAKEBOSS_SCALE, Charges.SCALES_PER_SHOT);
		// the dart is known once one has been seen flying
		if (dart > 0)
		{
			use(dart, Charges.dartsLost(worn(EquipmentInventorySlot.CAPE)));
		}
	}

	private void use(int id, double units)
	{
		supplies.spent(itemManager.getItemComposition(id).getMembersName(), units, itemManager.getItemPrice(id));
	}

	private void charge(Charges.Weapon weapon)
	{
		double gp = 0;
		for (Map.Entry<Integer, Double> part : weapon.getParts().entrySet())
		{
			gp += part.getValue() * itemManager.getItemPrice(part.getKey());
		}
		supplies.spent(weapon.getName() + Charges.SUFFIX, 1, gp);
	}

	private int worn(EquipmentInventorySlot slot)
	{
		ItemContainer worn = client.getItemContainer(InventoryID.WORN);
		Item item = worn == null ? null : worn.getItem(slot.getSlotIdx());
		return item == null ? -1 : item.getId();
	}

	private boolean melee(int weapon)
	{
		ItemStats stats = weapon > 0 ? itemManager.getItemStats(weapon) : null;
		ItemEquipmentStats bonus = stats == null ? null : stats.getEquipment();
		return bonus != null && Math.max(bonus.getAstab(), Math.max(bonus.getAslash(), bonus.getAcrush()))
			> Math.max(bonus.getArange(), bonus.getAmagic());
	}
}
