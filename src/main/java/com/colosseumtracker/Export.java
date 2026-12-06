package com.colosseumtracker;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;

/** The history as CSV text, one table of runs and one of waves. */
public class Export
{
	private static final DateTimeFormatter WHEN = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss", Locale.ENGLISH);

	public static String runs(List<Run> runs, ZoneId zone)
	{
		StringBuilder out = new StringBuilder(
			"run,started,outcome,last_wave,seconds,loot_gp,death_fee,supply_gp,profit_gp,death_seconds,between_waves_s,"
				+ "counted,loot\n");
		for (int i = 0; i < runs.size(); i++)
		{
			Run r = runs.get(i);
			out.append(i + 1).append(',').append(when(r, zone)).append(',').append(r.getOutcome()).append(',')
				.append(r.lastWaveNumber()).append(',').append(number(r.durationSeconds())).append(',')
				.append(r.getLootValue()).append(',').append(r.getDeathFee()).append(',')
				.append(known(r.getSupplyGp())).append(',').append(r.profit()).append(',')
				.append(r.getOutcome() == Run.Outcome.DIED ? known(r.getDeathSecondsIntoWave()) : "").append(',')
				.append(r.getBetweenSeconds() < 0 ? "" : number(r.getBetweenSeconds())).append(',')
				.append(r.isExcluded() ? "no" : "yes").append(',').append(quote(String.join("; ", r.getLoot())))
				.append('\n');
		}
		return out.toString();
	}

	public static String waves(List<Run> runs)
	{
		StringBuilder out = new StringBuilder("run,wave,completed,seconds,hp_in,damage_taken,modifier\n");
		for (int i = 0; i < runs.size(); i++)
		{
			for (Run.Wave w : runs.get(i).getWaves())
			{
				out.append(i + 1).append(',').append(w.getNumber()).append(',').append(w.isCompleted() ? "yes" : "no")
					.append(',').append(w.getSeconds() > 0 ? number(w.getSeconds()) : "").append(',')
					.append(known(w.getHpIn())).append(',').append(known(w.getDamageTaken())).append(',')
					.append(w.getModifier() == null ? "" : quote(w.getModifier())).append('\n');
			}
		}
		return out.toString();
	}

	private static String when(Run r, ZoneId zone)
	{
		return WHEN.format(Instant.ofEpochMilli(r.getStarted()).atZone(zone));
	}

	private static String known(long value)
	{
		return value < 0 ? "" : String.valueOf(value);
	}

	private static String number(double value)
	{
		return String.format(Locale.ENGLISH, "%.1f", value);
	}

	/** Quoted for CSV, and kept from being read as a formula by a spreadsheet. */
	private static String quote(String text)
	{
		String safe = text.isEmpty() || "=+-@".indexOf(text.charAt(0)) < 0 ? text : "'" + text;
		return '"' + safe.replace("\"", "\"\"") + '"';
	}
}
