package com.colosseumtracker;

import com.google.gson.Gson;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.function.IntPredicate;
import lombok.extern.slf4j.Slf4j;
import net.runelite.api.gameval.ItemID;

/** Which of your animations are attacks. The list is Blert's; see THIRD_PARTY.md. */
@Slf4j
public class PlayerAttacks
{
	private static class Definition
	{
		String name;
		int[] weaponIds;
		int[] animationIds;
		int[] attackerGraphicIds;
	}

	private static final int ELDRITCH_STAFF = ItemID.NIGHTMARE_STAFF_ELDRITCH;

	private final List<Definition> known;

	public PlayerAttacks(Gson gson)
	{
		List<Definition> read = Collections.emptyList();
		try (InputStream in = PlayerAttacks.class.getResourceAsStream("player_attacks.json");
			Reader reader = new InputStreamReader(in, StandardCharsets.UTF_8))
		{
			read = Arrays.asList(gson.fromJson(reader, Definition[].class));
		}
		catch (IOException | RuntimeException ex)
		{
			log.warn("Could not read the attack list; your attacks will not be recorded", ex);
		}
		known = read;
	}

	/**
	 * @param weapon  the worn weapon's id, -1 for none
	 * @param graphic tells whether you show a spot animation
	 * @return the attack's name, "" if it is an attack only the weapon can name, or null if it is not an attack
	 */
	public String find(int weapon, int animation, IntPredicate graphic)
	{
		List<Definition> fitting = new ArrayList<>();
		for (Definition each : known)
		{
			if (has(each.animationIds, animation) && (each.attackerGraphicIds == null || each.attackerGraphicIds.length == 0
				|| Arrays.stream(each.attackerGraphicIds).anyMatch(graphic::test)))
			{
				fitting.add(each);
			}
		}
		if (fitting.isEmpty())
		{
			return null;
		}
		for (Definition each : fitting)
		{
			if (has(each.weaponIds, weapon))
			{
				return pretty(each.name);
			}
		}
		// the staff's special is not in the list under the staff
		return weapon == ELDRITCH_STAFF ? "Eldritch spec" : "";
	}

	private static String pretty(String name)
	{
		String words = name.replace('_', ' ').toLowerCase(Locale.ENGLISH);
		return Character.toUpperCase(words.charAt(0)) + words.substring(1);
	}

	private static boolean has(int[] values, int wanted)
	{
		return values != null && Arrays.stream(values).anyMatch(v -> v == wanted);
	}
}
