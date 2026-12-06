package com.colosseumtracker;

import com.google.gson.Gson;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import javax.inject.Inject;
import javax.inject.Singleton;
import net.runelite.api.Actor;
import net.runelite.api.PlayerComposition;
import net.runelite.api.gameval.NpcID;
import net.runelite.api.gameval.SpotanimID;
import net.runelite.api.kit.KitType;
import net.runelite.api.Client;
import net.runelite.api.GraphicsObject;
import net.runelite.api.HeadIcon;
import net.runelite.api.NPC;
import net.runelite.api.Player;
import net.runelite.api.Prayer;
import net.runelite.api.Skill;
import net.runelite.api.WorldView;
import net.runelite.api.coords.LocalPoint;
import net.runelite.api.coords.WorldPoint;
import net.runelite.client.game.ItemManager;

/** Records each wave as it happens: where everyone is, what was done and what lay on the ground. Client thread only. */
@Singleton
class ArenaWatcher
{
	private static final int FIRST_ID = NpcID.COLOSSEUM_JAGUAR_WARRIOR;
	private static final int LAST_ID = NpcID.COLOSSEUM_SOLAR_FLARE;
	private static final int SOLARFLARE = NpcID.COLOSSEUM_SOLAR_FLARE;
	/** World coordinates of arena tile 0, 0; y counts southwards. */
	/** The arena's south-west corner in world coordinates; tiles are counted from here. */
	private static final int ORIGIN_X = 1808;
	private static final int ORIGIN_Y = 3123;
	private static final int MOST_FRAMES = 3000;
	/** The wave's enemies have all appeared by this many ticks in; later arrivals are reinforcements. */
	private static final int SPAWN_TICKS = 5;

	@Inject
	private Client client;
	@Inject
	private ItemManager itemManager;
	@Inject
	private Gson gson;

	private PlayerAttacks attacks;
	private Replay replay;
	private boolean taken;
	/** Events and ground effects since the last frame. */
	private final List<Replay.Event> noted = new ArrayList<>();
	private final List<int[]> marks = new ArrayList<>();
	private final Map<NPC, Integer> health = new WeakHashMap<>();
	private final SolGrapple grapple = new SolGrapple();
	/** Your animations since the last tick, to be named once the whole tick has arrived. */
	private final List<Integer> swings = new ArrayList<>();

	void clear()
	{
		replay = null;
		taken = false;
		noted.clear();
		marks.clear();
		swings.clear();
		grapple.clear();
	}

	/**
	 * @param over true if the wave being recorded has ended
	 * @return its recording, once; null while it runs or if already taken
	 */
	Replay take(boolean over)
	{
		if (replay == null || taken || !over || replay.getFrames().isEmpty())
		{
			return null;
		}
		nameSwings();
		flush(replay.getFrames().size() - 1);
		taken = true;
		return replay;
	}

	void tick(RunTracker tracker)
	{
		Run run = tracker.current();
		Run.Wave wave = run == null ? null : run.currentWave();
		Player player = client.getLocalPlayer();
		if (wave == null || wave.isCompleted() || player == null)
		{
			return;
		}
		if (replay == null || replay.getWave() != wave.getNumber())
		{
			replay = new Replay();
			replay.setWave(wave.getNumber());
			taken = false;
		}
		String grappled = grapple.tick(client.getTickCount());
		if (grappled != null)
		{
			note(Replay.SOL, grappled, 0);
		}
		nameSwings();
		Replay.Frame frame = new Replay.Frame();
		WorldView world = client.getTopLevelWorldView();
		// the tile the server has you on, not where you are drawn part way between two
		LocalPoint standing = LocalPoint.fromWorld(world, player.getWorldLocation());
		WorldPoint me = WorldPoint.fromLocalInstance(client, standing != null ? standing : player.getLocalLocation());
		frame.setMe(new int[]{me.getX() - ORIGIN_X, ORIGIN_Y - me.getY(), client.getBoostedSkillLevel(Skill.HITPOINTS),
			client.getBoostedSkillLevel(Skill.PRAYER), overhead(player), boost()});
		List<Integer> present = new ArrayList<>();
		for (NPC npc : world.npcs())
		{
			if (npc == null || npc.getId() < FIRST_ID || npc.getId() > LAST_ID || npc.isDead())
			{
				continue;
			}
			present.add(npc.getId());
			LocalPoint corner = LocalPoint.fromWorld(world, npc.getWorldLocation());
			if (corner != null)
			{
				WorldPoint at = WorldPoint.fromLocalInstance(client, corner);
				int x = at.getX() - ORIGIN_X;
				int y = ORIGIN_Y - at.getY();
				frame.getNpcs().add(new int[]{npc.getId(), x, y, hitpoints(npc)});
				if (npc.getId() == SOLARFLARE && Math.max(Math.abs(x - frame.getMe()[0]), Math.abs(y - frame.getMe()[1])) <= 2)
				{
					tracker.flare(client.getTickCount());
				}
			}
		}
		if (!marks.isEmpty())
		{
			frame.setMarks(new ArrayList<>(marks));
		}
		if (replay.getFrames().size() < MOST_FRAMES)
		{
			replay.getFrames().add(frame);
		}
		flush(replay.getFrames().size() - 1);
		if (client.getTickCount() - wave.getStartTick() <= SPAWN_TICKS)
		{
			tracker.makeUp(present);
			List<int[]> began = new ArrayList<>();
			began.add(new int[]{0, frame.getMe()[0], frame.getMe()[1]});
			for (int[] npc : frame.getNpcs())
			{
				began.add(new int[]{npc[0], npc[1], npc[2]});
			}
			tracker.spawn(began);
		}
	}

	/** Your animation changed. */
	void yourAnimation(int animation)
	{
		if (animation >= 0)
		{
			swings.add(animation);
		}
	}

	private void nameSwings()
	{
		swings.forEach(this::nameSwing);
		swings.clear();
	}

	/** Notes an animation of yours if it is an attack. */
	private void nameSwing(int animation)
	{
		Player player = client.getLocalPlayer();
		if (player == null)
		{
			return;
		}
		if (attacks == null)
		{
			attacks = new PlayerAttacks(gson);
		}
		int weapon = weapon();
		String name = attacks.find(weapon, animation, player::hasSpotAnim);
		if (name == null)
		{
			return;
		}
		if (name.isEmpty())
		{
			name = weapon > 0 ? itemManager.getItemComposition(weapon).getMembersName() : "Attack";
		}
		Actor target = player.getInteracting();
		if (target != null && target.getName() != null)
		{
			name += " on " + target.getName().replaceAll("<[^>]*>", "");
		}
		note(Replay.YOU, name, weapon);
	}

	/** An enemy attacked, with the protection prayer that was showing. */
	void enemy(String name, String style, String showing)
	{
		noted.add(new Replay.Event(0, Replay.ENEMY, name, 0, style, style != null && !style.equals(showing)));
	}

	/** You took damage. */
	void hit(int damage)
	{
		if (damage > 0)
		{
			note(Replay.HIT, null, damage);
		}
	}

	/** An NPC left the arena: note it if it was killed. */
	void gone(NPC npc)
	{
		if (npc.isDead() && npc.getId() >= FIRST_ID && npc.getId() <= LAST_ID && npc.getName() != null)
		{
			note(Replay.DIED, npc.getName(), npc.getId());
		}
	}

	void message(String text)
	{
		String grappled = grapple.message(text, client.getTickCount());
		if (grappled != null)
		{
			note(Replay.SOL, grappled, 0);
		}
	}

	/** A graphic appeared on the ground: Sol's pools, lasers and dust. */
	void graphic(GraphicsObject graphic)
	{
		int id = graphic.getId();
		int kind = id == SpotanimID.VFX_COLOSSEUM_SUNFIRE_LIGHTNING_01_BEAM_01 ? Replay.POOL : id >= SpotanimID.VFX_COLOSSEUM_CRYSTAL_CHARGE_01_BEAM_01 && id <= SpotanimID.VFX_COLOSSEUM_CRYSTAL_CHARGE_01_BEAM_03 ? Replay.SCAN
			: id >= SpotanimID.VFX_COLOSSEUM_CRYSTAL_ATTACK_01_BEAM_01 && id <= SpotanimID.VFX_COLOSSEUM_CRYSTAL_ATTACK_01_BEAM_03 ? Replay.BEAM : id >= SpotanimID.SPOTANIM_COLOSSI_FINALBOSS_01_MELEE && id <= SpotanimID.SPOTANIM_COLOSSI_FINALBOSS_03_MELEE ? Replay.DUST : -1;
		if (kind < 0)
		{
			return;
		}
		WorldPoint at = WorldPoint.fromLocalInstance(client, graphic.getLocation());
		marks.add(new int[]{kind, at.getX() - ORIGIN_X, ORIGIN_Y - at.getY()});
		String text = kind == Replay.POOL ? "Pools" : kind == Replay.SCAN ? "Lasers aim"
			: kind == Replay.BEAM ? "Lasers fire" : "Dust";
		if (noted.stream().noneMatch(e -> Replay.SOL.equals(e.getKind()) && text.equals(e.getText())))
		{
			note(Replay.SOL, text, 0);
		}
	}

	private void note(String kind, String text, int value)
	{
		noted.add(new Replay.Event(0, kind, text, value, null, false));
	}

	/** Gives what was noted its frame. */
	private void flush(int frame)
	{
		if (replay != null && !taken)
		{
			for (Replay.Event event : noted)
			{
				event.setT(frame);
				replay.getEvents().add(event);
			}
		}
		noted.clear();
		marks.clear();
	}

	/** Hitpoints in per cent; an enemy shows none until it is hurt, so the last figure seen is kept. */
	private int hitpoints(NPC npc)
	{
		int ratio = npc.getHealthRatio();
		int scale = npc.getHealthScale();
		if (ratio >= 0 && scale > 0)
		{
			health.put(npc, 100 * ratio / scale);
		}
		return health.getOrDefault(npc, 100);
	}

	private static int overhead(Player player)
	{
		HeadIcon icon = player.getOverheadIcon();
		return icon == HeadIcon.MAGIC ? 1 : icon == HeadIcon.RANGED ? 2 : icon == HeadIcon.MELEE ? 3 : 0;
	}

	private int boost()
	{
		return client.isPrayerActive(Prayer.PIETY) ? 1 : client.isPrayerActive(Prayer.RIGOUR) ? 2
			: client.isPrayerActive(Prayer.AUGURY) ? 3 : 0;
	}

	/** The weapon you are seen holding: on a tick with a switch, what you wear may already be the next one. */
	private int weapon()
	{
		Player player = client.getLocalPlayer();
		PlayerComposition looks = player == null ? null : player.getPlayerComposition();
		return looks == null ? -1 : looks.getEquipmentId(KitType.WEAPON);
	}
}
