package com.colosseumtracker;

import net.runelite.client.config.Config;
import net.runelite.client.config.ConfigGroup;
import net.runelite.client.config.ConfigItem;
import net.runelite.client.config.Range;

@ConfigGroup(ColosseumTrackerConfig.GROUP)
public interface ColosseumTrackerConfig extends Config
{
	String GROUP = "colosseumtracker";

	@Range(min = 5, max = 100)
	@ConfigItem(
		keyName = "runsShown",
		name = "Runs listed",
		description = "How many of your most recent runs the side panel lists")
	default int runsShown()
	{
		return 25;
	}

	@ConfigItem(
		keyName = "quiverAsSplinters",
		name = "Value quivers as splinters",
		description = "Count each Dizana's quiver in a chest as the 4,000 sunfire splinters it can be traded for",
		position = 1
	)
	default boolean quiverAsSplinters()
	{
		return true;
	}

	@ConfigItem(
		keyName = "autoSetup",
		name = "Keep my gear setup",
		description = "Save what you take into wave 1 as a setup, so value, death fee and upgrades need no work",
		position = 2
	)
	default boolean autoSetup()
	{
		return true;
	}

	@ConfigItem(
		keyName = "nextUpgrade",
		name = "Next upgrade on the main tab",
		description = "Show your goal, or the best value upgrade, with how close your cash is",
		position = 3
	)
	default boolean nextUpgrade()
	{
		return true;
	}

	@ConfigItem(
		keyName = "protectItem",
		name = "Fees with Protect Item",
		description = "Figure death fees as if you use the Protect Item prayer",
		position = 4
	)
	default boolean protectItem()
	{
		return false;
	}

	@ConfigItem(
		keyName = "showSpawns",
		name = "Spawns tab",
		description = "Results by wave make-up and attacks prayed correctly",
		position = 5
	)
	default boolean showSpawns()
	{
		return true;
	}

	@ConfigItem(
		keyName = "recordWaves",
		name = "Record every wave",
		description = "Keep each wave tick by tick so it can be replayed afterwards; a full run takes about 50 KB",
		position = 7
	)
	default boolean recordWaves()
	{
		return true;
	}

	@Range(min = 50, max = 10000)
	@ConfigItem(
		keyName = "recordingsMb",
		name = "Recordings limit (MB)",
		description = "The most disk space the wave recordings may take; the oldest are removed first. A run takes about 50 KB",
		position = 8
	)
	default int recordingsMb()
	{
		return 500;
	}

	@ConfigItem(
		keyName = "showAttackers",
		name = "Attacker names",
		description = "After a death, show which enemy probably dealt each of the last hits",
		position = 6
	)
	default boolean showAttackers()
	{
		return true;
	}

	@ConfigItem(
		keyName = "chatSummary",
		name = "Chat line after a run",
		description = "Show one line in the chat box when a run ends: how it ended, the time, the profit and any new records",
		position = 9
	)
	default boolean chatSummary()
	{
		return true;
	}
}
