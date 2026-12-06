package com.colosseumtracker;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Follows Sol Heredit's grapples from his shouts and the game's replies. A shout with no reply was a hit. */
public class SolGrapple
{
	private static final Pattern TAGS = Pattern.compile("<[^>]*>|@\\w+@");
	private static final Pattern SHOUT = Pattern.compile("^Sol Heredit: I'LL \\w+ YOUR (\\w+)");
	private static final int REPLY_TICKS = 4;

	private String part;
	private int since;

	/** @return what to note for this message, or null */
	public String message(String raw, int tick)
	{
		String text = TAGS.matcher(raw).replaceAll("");
		Matcher shout = SHOUT.matcher(text);
		if (shout.find())
		{
			part = shout.group(1).toLowerCase(Locale.ENGLISH);
			since = tick;
			return null;
		}
		if (part == null || !text.contains("Sol Heredit's grapple"))
		{
			return null;
		}
		String how = text.startsWith("You perfectly parry") ? "parried"
			: text.startsWith("You successfully defend") ? "defended" : null;
		return how == null ? null : done(how);
	}

	/** @return a hit to note once a shout has gone unanswered, or null */
	public String tick(int tick)
	{
		return part == null || tick - since <= REPLY_TICKS ? null : done("hit");
	}

	public void clear()
	{
		part = null;
	}

	private String done(String how)
	{
		String note = "Grapple " + how + " (" + part + ")";
		part = null;
		return note;
	}
}
