package com.colosseumtracker;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import javax.inject.Inject;
import lombok.Value;
import net.runelite.api.ActorSpotAnim;
import net.runelite.api.Client;
import net.runelite.api.HeadIcon;
import net.runelite.api.NPC;
import net.runelite.api.Player;
import net.runelite.api.gameval.AnimationID;
import net.runelite.api.gameval.NpcID;
import net.runelite.api.gameval.SpotanimID;

/**
 * Notes the attacks enemies have made, for the death review. Nothing is shown while you fight. The ids are those used
 * by Blert's open source plugin. Only used from the client thread.
 */
class EnemyWatcher
{
	private static final int MANTICORE = NpcID.COLOSSEUM_MANTICORE;
	private static final int MANTICORE_LOADING = AnimationID.NPC_MANTICORE_01_TRIPLE_CHARGE;
	private static final int MANTICORE_ATTACK = AnimationID.NPC_MANTICORE_01_TRIPLE_THROW;
	private static final int ORB_MAGE = SpotanimID.VFX_MANTICORE_01_PROJECTILE_MAGIC_01;
	private static final int ORB_RANGE = SpotanimID.VFX_MANTICORE_01_PROJECTILE_RANGED_01;
	private static final int ORB_MELEE = SpotanimID.VFX_MANTICORE_01_PROJECTILE_MELEE_01;

	private static class Manticore
	{
		String next;
		int orbsLeft;
	}

	/** An attack seen starting this tick, still waiting to be matched with your prayer. */
	@Value
	private static class Started
	{
		String enemy;
		String style;
		int tick;
	}

	@Inject
	private Client client;
	@Inject
	private ArenaWatcher arena;
	private final List<Started> started = new ArrayList<>();

	private final Map<NPC, Manticore> manticores = new HashMap<>();

	void clear()
	{
		manticores.clear();
		started.clear();
	}

	void despawned(NPC npc)
	{
		manticores.remove(npc);
	}

	/** An NPC's animation changed: record it if it is an attack. */
	void animation(NPC npc)
	{
		int id = npc.getId();
		int animation = npc.getAnimation();
		if (id == MANTICORE)
		{
			Manticore manticore = manticores.computeIfAbsent(npc, k -> new Manticore());
			if (animation == MANTICORE_ATTACK)
			{
				manticore.orbsLeft = 3;
			}
			return;
		}
		String enemy = null;
		String style = null;
		if (id == NpcID.COLOSSEUM_JAGUAR_WARRIOR && animation == AnimationID.NPC_JAGUAR_RANGER_CLAWS_ATTACK)
		{
			enemy = "Jaguar";
			style = Attacks.MELEE;
		}
		else if (id == NpcID.COLOSSEUM_STANDARD_MAGER && animation == AnimationID.NPC_SERPENT_MAGER_CASTING)
		{
			enemy = "Shaman";
			style = Attacks.MAGE;
		}
		else if ((id == NpcID.COLOSSEUM_MINOTAUR || id == NpcID.COLOSSEUM_MINOTAUR_ROUTEFIND) && animation == AnimationID.NPC_MINOTAUR_BOSS_ATTACK_MELEE)
		{
			enemy = "Minotaur";
			style = Attacks.MELEE;
		}
		else if (id == NpcID.COLOSSEUM_WARBANDER_RANGED_FEMALE && animation == AnimationID.NPC_FREMENNIK_WARBANDER_ARCHER_ATT_COLOSSEUM)
		{
			enemy = "Archer";
			style = Attacks.RANGE;
		}
		else if (id == NpcID.COLOSSEUM_WARBANDER_MAGE_MALE && animation == AnimationID.NPC_FREMENNIK_WARBANDER_MAGE_ZAROS_VERTICAL_CASTING_WALKMERGE)
		{
			enemy = "Seer";
			style = Attacks.MAGE;
		}
		else if (id == NpcID.COLOSSEUM_WARBANDER_MELEE_MALE && animation == AnimationID.NPC_FREMENNIK_WARBANDER_MELEE_HUMAN_SWORD_STAB)
		{
			enemy = "Berserker";
			style = Attacks.MELEE;
		}
		else if (id == NpcID.COLOSSEUM_JAVELIN_COLOSSUS && animation == AnimationID.NPC_COLOSSI_JAVELIN_01_RANGE_ATTACK)
		{
			enemy = "Javelin";
			style = Attacks.RANGE;
		}
		else if (id == NpcID.COLOSSEUM_JAVELIN_COLOSSUS && animation == AnimationID.NPC_COLOSSI_JAVELIN_01_ARTILLERY_ATTACK)
		{
			enemy = "Javelin toss"; // lands on your tile whatever you pray
		}
		else if (id == NpcID.COLOSSEUM_SHOCKWAVE_COLOSSUS && animation == AnimationID.NPC_COLOSSI_SHOCKWAVE_01_CLAPATTACK)
		{
			enemy = "Shockwave";
			style = Attacks.MAGE;
		}
		else if (id == NpcID.COLOSSEUM_SOL_P1)
		{
			// Sol's attacks are dodged rather than prayed away
			enemy = animation == AnimationID.NPC_COLOSSI_FINALBOSS_01_MELEE_ATTACK_TELEGRAPH ? "Sol thrust" : animation == AnimationID.NPC_COLOSSI_FINALBOSS_01_GRAPPLE_ATTACK_TELEGRAPH ? "Sol break" : animation == AnimationID.NPC_COLOSSI_FINALBOSS_01_SHIELDSLAM_TELEGRAPH ? "Sol slam"
				: animation == AnimationID.NPC_COLOSSI_FINALBOSS_TRIPLEATTACK || animation == AnimationID.NPC_COLOSSI_FINALBOSS_TRIPLEATTACK_SHORTER ? "Sol combo" : null;
		}
		if (enemy != null)
		{
			started.add(new Started(enemy, style, client.getTickCount()));
		}
	}

	/** Manticores throw their three orbs on consecutive ticks, each shown on the manticore before it flies. */
	void tick(RunTracker tracker)
	{
		// the prayer that counts is the one showing once the whole tick has arrived; while an animation is being
		// processed, a switch made this tick may not have been applied yet
		for (Started attack : started)
		{
			String showing = prayer();
			tracker.attack(attack.getEnemy(), attack.getStyle(), showing, attack.getTick());
			arena.enemy(attack.getEnemy(), attack.getStyle(), showing);
		}
		started.clear();
		for (Iterator<Map.Entry<NPC, Manticore>> it = manticores.entrySet().iterator(); it.hasNext(); )
		{
			Map.Entry<NPC, Manticore> entry = it.next();
			NPC npc = entry.getKey();
			Manticore manticore = entry.getValue();
			if (manticore.orbsLeft > 0 && !npc.isDead())
			{
				manticore.orbsLeft--;
				if (manticore.next != null)
				{
					String showing = prayer();
					tracker.attack("Manticore", manticore.next, showing, client.getTickCount());
					arena.enemy("Manticore", manticore.next, showing);
				}
				manticore.next = null;
			}
			// once seen, the next orb stays known through the pause between loading and throwing
			if (manticore.next == null
				&& (npc.getAnimation() == MANTICORE_LOADING || npc.getAnimation() == MANTICORE_ATTACK))
			{
				for (ActorSpotAnim spot : npc.getSpotAnims())
				{
					String style = spot.getId() == ORB_MAGE ? Attacks.MAGE : spot.getId() == ORB_RANGE ? Attacks.RANGE
						: spot.getId() == ORB_MELEE ? Attacks.MELEE : null;
					if (style != null)
					{
						manticore.next = style;
						break;
					}
				}
			}
		}
	}

	private String prayer()
	{
		Player player = client.getLocalPlayer();
		HeadIcon icon = player == null ? null : player.getOverheadIcon();
		if (icon == HeadIcon.MELEE)
		{
			return Attacks.MELEE;
		}
		if (icon == HeadIcon.RANGED)
		{
			return Attacks.RANGE;
		}
		return icon == HeadIcon.MAGIC ? Attacks.MAGE : null;
	}
}
