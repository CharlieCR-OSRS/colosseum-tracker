package com.colosseumtracker;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.runelite.api.gameval.NpcID;

/**
 * Turns game messages and events into {@link Run} records. It only looks backwards: nothing here predicts or
 * advises anything during a fight. No client dependencies, so it can be tested against recorded messages.
 */
public class RunTracker
{
	private static final Pattern TAGS = Pattern.compile("<[^>]*>|@\\w+@");
	private static final Pattern WAVE_START = Pattern.compile("^Wave: (\\d+)$");
	private static final Pattern SOL_START = Pattern.compile("^Sol Heredit jumps down from his seat");
	private static final Pattern WAVE_DONE = Pattern.compile("^Wave (\\d+) completed! Wave duration: ([\\d:.]+?)\\.?$");
	private static final Pattern KILL_COUNT = Pattern.compile("^Your Sol Heredit kill count is: ([\\d,]+)");
	private static final Pattern TOTAL = Pattern.compile("^Colosseum duration: (\\d+(?::\\d+)+(?:\\.\\d+)?)");
	private static final Pattern DEATH = Pattern.compile("^Oh dear, you are dead!");
	private static final Pattern FEE =
		Pattern.compile("^(?:Payment has been taken from your (?:bank|inventory|coffer)[^:]*:|Death charges you) ([\\d,]+) x Coins");

	public static final int SOL_WAVE = 12;
	private static final double SECONDS_PER_TICK = 0.6;
	private static final int HITS_KEPT = 6;
	/** About a minute outside the arena ends a run that produced no death or loot. */
	static final int TICKS_OUTSIDE_TO_END = 100;
	private static final long FEE_WINDOW_MS = 30 * 60 * 1000L;

	private final Consumer<Run> finished;
	private final Consumer<Run> amended;
	private final Deque<Run.Hit> recent = new ArrayDeque<>();
	private Run current;
	private Run lastDeath;
	private int ticksOutside;
	/** Damage shown since the last game tick. */
	private int sinceTick;
	/** Hitpoints at the last game tick, -1 if unknown. */
	private int lastHitpoints = -1;
	/** The tick on which hitpoints reached 0, -1 while alive. */
	private int fatalTick = -1;
	/** The first tick seen outside the arena, -1 while inside. */
	private int outsideSince = -1;
	/** The tick the last wave was completed on, -1 when a wave is running. */
	private int completedTick = -1;
	/** The modifiers on offer, until the wave they were picked for starts. */
	private List<String> offered;
	private final Attacks attacks = new Attacks();
	/** The most enemies seen at once as the current wave began. */
	private int present;
	private int waveStart;
	/** Ticks on which a solarflare orb was beside you. */
	private final Set<Integer> flared = new HashSet<>();
	/** Every hit of the wave being played, to work out afterwards who dealt it. */
	private final List<Run.Hit> waveHits = new ArrayList<>();
	/** 1 to the number offered once picked, otherwise 0. */
	private int picked;

	public RunTracker(Consumer<Run> finished, Consumer<Run> amended)
	{
		this.finished = finished;
		this.amended = amended;
	}

	public Run current()
	{
		return current;
	}

	public static String clean(String message)
	{
		return TAGS.matcher(message).replaceAll("").replace(' ', ' ').trim();
	}

	/** True for a message announcing a wave. Other content words it the same way, so check where you are. */
	public static boolean startsWave(String raw)
	{
		String message = clean(raw);
		return WAVE_START.matcher(message).find() || SOL_START.matcher(message).find();
	}

	static double seconds(String clock)
	{
		double total = 0;
		for (String part : clock.split(":"))
		{
			total = total * 60 + Double.parseDouble(part);
		}
		return total;
	}

	public void chat(String raw, long now, int tick, int hitpoints)
	{
		String message = clean(raw);
		Matcher m = WAVE_START.matcher(message);
		if (m.find())
		{
			startWave(Integer.parseInt(m.group(1)), now, tick, hitpoints);
			return;
		}
		if (SOL_START.matcher(message).find())
		{
			startWave(SOL_WAVE, now, tick, hitpoints);
			return;
		}
		if ((m = FEE.matcher(message)).find())
		{
			if (lastDeath != null && now - lastDeath.getEnded() <= FEE_WINDOW_MS)
			{
				lastDeath.setDeathFee(Long.parseLong(m.group(1).replace(",", "")));
				amended.accept(lastDeath);
				lastDeath = null;
			}
			return;
		}
		if (current == null)
		{
			if (DEATH.matcher(message).find())
			{
				lastDeath = null; // a fee paid from now on is for this death, not the Colosseum one
			}
			return;
		}
		if ((m = WAVE_DONE.matcher(message)).find())
		{
			Run.Wave wave = current.currentWave();
			if (wave != null && wave.getNumber() == Integer.parseInt(m.group(1)) && !wave.isCompleted())
			{
				review(wave.getNumber());
				double time = seconds(m.group(2));
				if (wave.getNumber() == SOL_WAVE)
				{
					// the game reports the whole run's time on the last wave; Sol's own time is what is left over
					current.setTotalSeconds(time);
					double before = 0;
					for (Run.Wave w : current.getWaves())
					{
						before += w == wave ? 0 : w.getSeconds();
					}
					time = current.isPartial() ? 0 : Math.max(0, Math.round((time - before) * 100) / 100.0);
				}
				wave.setSeconds(time);
				wave.setCompleted(true);
				completedTick = tick;
			}
		}
		else if ((m = KILL_COUNT.matcher(message)).find())
		{
			current.setKillCount(Integer.parseInt(m.group(1).replace(",", "")));
		}
		else if ((m = TOTAL.matcher(message)).find())
		{
			current.setTotalSeconds(seconds(m.group(1)));
			current.setOutcome(Run.Outcome.COMPLETED);
		}
		else if (DEATH.matcher(message).find() && current.getOutcome() == Run.Outcome.IN_PROGRESS)
		{
			Run.Wave wave = current.currentWave();
			if (wave != null)
			{
				// the message arrives a few seconds late: prefer the tick on which hitpoints reached 0
				int died = fatalTick >= 0 ? fatalTick : tick;
				current.setDeathSecondsIntoWave((int) Math.round((died - wave.getStartTick()) * SECONDS_PER_TICK));
			}
			if (wave != null && !wave.isCompleted())
			{
				review(wave.getNumber());
			}
			name(recent);
			current.setLastHits(new ArrayList<>(recent));
			lastDeath = current;
			end(Run.Outcome.DIED, now);
		}
	}

	private void startWave(int number, long now, int tick, int hitpoints)
	{
		if (current != null && number <= current.lastWaveNumber())
		{
			if (number == current.lastWaveNumber())
			{
				return;
			}
			// a new attempt began: close the old one
			end(current.getOutcome() == Run.Outcome.IN_PROGRESS ? Run.Outcome.LEFT : current.getOutcome(), now);
		}
		if (current == null)
		{
			current = new Run();
			current.setStarted(now);
			current.setPartial(number != 1);
		}
		Run.Wave wave = new Run.Wave();
		wave.setNumber(number);
		wave.setStartTick(tick);
		wave.setHpIn(hitpoints);
		if (current.getBetweenSeconds() < 0)
		{
			current.setBetweenSeconds(0);
		}
		if (completedTick >= 0 && !current.getWaves().isEmpty())
		{
			current.setBetweenSeconds(current.getBetweenSeconds() + (tick - completedTick) * SECONDS_PER_TICK);
		}
		completedTick = -1;
		if (offered != null && picked > 0)
		{
			wave.setModifier(offered.get(picked - 1));
			wave.setOffered(offered);
			offered = null;
			picked = 0;
		}
		wave.setAttacks(0);
		wave.setPrayedRight(0);
		current.getWaves().add(wave);
		attacks.clear();
		waveHits.clear();
		present = 0;
		waveStart = tick;
		flared.clear();
		recent.clear();
		ticksOutside = 0;
		sinceTick = 0;
		lastHitpoints = hitpoints;
		fatalTick = -1;
		outsideSince = -1;
	}

	/**
	 * Called once per game tick, after that tick's hits, with the hitpoints now. Reaching 0 marks the moment of death,
	 * and anything the final hits showed beyond the hitpoints that were left is removed.
	 */
	public void hitpoints(int now, int tick)
	{
		if (current != null && now == 0 && fatalTick < 0 && lastHitpoints > 0)
		{
			fatalTick = tick;
			trimOverkill(sinceTick - lastHitpoints);
		}
		lastHitpoints = now;
		sinceTick = 0;
	}

	private void trimOverkill(int excess)
	{
		Run.Wave wave = current.currentWave();
		if (wave == null || excess <= 0)
		{
			return;
		}
		wave.setDamageTaken(Math.max(0, wave.getDamageTaken() - excess));
		while (excess > 0 && !recent.isEmpty())
		{
			Run.Hit hit = recent.removeLast();
			if (hit.getDamage() > excess)
			{
				Run.Hit rest = new Run.Hit(hit.getSecondsIntoWave(), hit.getDamage() - excess);
				rest.setTick(hit.getTick());
				recent.addLast(rest);
			}
			excess -= hit.getDamage();
		}
	}

	/** An enemy attacked. */
	public void attack(String enemy, String style, String prayed, int tick)
	{
		if (current == null)
		{
			return;
		}
		attacks.add(new Attacks.Attack(enemy, style, prayed, tick));
		Run.Wave wave = current.currentWave();
		if (style != null && wave != null && !wave.isCompleted() && wave.getAttacks() >= 0)
		{
			wave.setAttacks(wave.getAttacks() + 1);
			wave.setPrayedRight(wave.getPrayedRight() + (style.equals(prayed) ? 1 : 0));
		}
	}

	/** A solarflare orb was within two tiles of you on this tick. */
	public void flare(int tick)
	{
		if (current != null)
		{
			flared.add(tick);
		}
	}

	/** The ids of the enemies present as the wave begins; the fullest sight of them decides its tags. */
	public void makeUp(List<Integer> ids)
	{
		Run.Wave wave = current == null ? null : current.currentWave();
		if (wave == null || wave.getNumber() == SOL_WAVE || ids.size() < present)
		{
			return;
		}
		present = ids.size();
		wave.setTags(tags(ids));
	}

	/** Keeps the fullest picture of how the wave began. */
	public void spawn(List<int[]> positions)
	{
		Run.Wave wave = current == null ? null : current.currentWave();
		if (wave != null && wave.getNumber() != SOL_WAVE && positions.size() > 1
			&& (wave.getSpawn() == null || positions.size() > wave.getSpawn().size()))
		{
			wave.setSpawn(positions);
		}
	}

	static List<String> tags(List<Integer> ids)
	{
		int[] doubled = {NpcID.COLOSSEUM_MANTICORE, NpcID.COLOSSEUM_JAVELIN_COLOSSUS, NpcID.COLOSSEUM_SHOCKWAVE_COLOSSUS, NpcID.COLOSSEUM_STANDARD_MAGER};
		String[] names = {"2× Manticore", "2× Javelin", "2× Shockwave", "2× Shaman"};
		List<String> out = new ArrayList<>();
		for (int i = 0; i < doubled.length; i++)
		{
			int id = doubled[i];
			if (ids.stream().filter(x -> x == id).count() >= 2)
			{
				out.add(names[i]);
			}
		}
		if (out.isEmpty())
		{
			out.add("No doubles");
		}
		return out;
	}

	private void name(Iterable<Run.Hit> hits)
	{
		for (Run.Hit hit : hits)
		{
			String by = attacks.likely(hit.getTick());
			boolean waves = current != null && current.lastWaveNumber() < SOL_WAVE;
			// a weaker clue than an attack: unexplained damage is twice as common with an orb this close
			hit.setBy(by == null && waves && flared.contains(hit.getTick()) ? "Solarflare?" : by);
			List<Attacks.Attack> causes = attacks.causes(hit.getTick());
			// off prayer: every attack that fits could have been blocked, and was not
			boolean slip = !causes.isEmpty() && causes.stream().allMatch(a -> a.getStyle() != null);
			hit.setNeeded(slip && causes.size() == 1 ? causes.get(0).getStyle() : null);
			hit.setHad(slip && causes.size() == 1 ? causes.get(0).getPrayed() : null);
			hit.setOffPrayer(slip);
		}
	}

	/** Names the wave's hits and keeps the ones that got through a wrong prayer. */
	private void review(int wave)
	{
		name(waveHits);
		if (current.getSlips() == null)
		{
			current.setSlips(new ArrayList<>());
		}
		for (Run.Hit hit : waveHits)
		{
			if (hit.isOffPrayer())
			{
				current.getSlips().add(new Run.Slip(wave, hit.getSecondsIntoWave(), hit.getDamage(),
					hit.getBy() == null ? "?" : hit.getBy().replace("likely ", "").replace("?", ""), hit.getNeeded(), hit.getHad()));
			}
		}
	}

	/** The latest wave's attacks; stays readable just after a run ends. */
	public String waveAttacks()
	{
		return attacks.describe(waveStart);
	}

	/** The latest wave's hits as "seconds:damage by", once the wave is over; for checking the naming. */
	public String waveHits()
	{
		StringBuilder out = new StringBuilder();
		for (Run.Hit hit : waveHits)
		{
			out.append(hit.getSecondsIntoWave()).append("s:").append(hit.getDamage()).append(' ')
				.append(hit.getBy() == null ? "unknown" : hit.getBy()).append("; ");
		}
		return out.toString();
	}

	/** The game is offering these modifiers for the next wave. */
	public void offer(List<String> names)
	{
		offered = new ArrayList<>(names);
		picked = 0;
	}

	/** The game's record of which offer was picked, counted from 1; other values are ignored. */
	public void pick(int choice)
	{
		if (offered != null && choice >= 1 && choice <= offered.size())
		{
			picked = choice;
		}
	}

	/** Damage dealt to the player. */
	public void damage(int amount, int tick)
	{
		if (current == null || current.getOutcome() != Run.Outcome.IN_PROGRESS || amount <= 0 || fatalTick >= 0)
		{
			return;
		}
		Run.Wave wave = current.currentWave();
		if (wave == null || wave.isCompleted())
		{
			return;
		}
		wave.setDamageTaken(wave.getDamageTaken() + amount);
		sinceTick += amount;
		Run.Hit hit = new Run.Hit((int) Math.round((tick - wave.getStartTick()) * SECONDS_PER_TICK), amount);
		hit.setTick(tick);
		recent.addLast(hit);
		waveHits.add(hit);
		while (recent.size() > HITS_KEPT)
		{
			recent.removeFirst();
		}
	}

	/** The reward chest was claimed. */
	public void loot(long value, List<String> items, long now)
	{
		if (current == null)
		{
			return;
		}
		current.setLootValue(current.getLootValue() + value);
		current.getLoot().addAll(items);
		end(current.getOutcome() == Run.Outcome.COMPLETED ? Run.Outcome.COMPLETED : Run.Outcome.CASHED_OUT, now);
	}

	/** Called every game tick. */
	public void tick(boolean inArena, int tick, long now)
	{
		if (current == null || inArena)
		{
			ticksOutside = 0;
			outsideSince = -1;
			return;
		}
		outsideSince = outsideSince < 0 ? tick : outsideSince;
		if (++ticksOutside < TICKS_OUTSIDE_TO_END)
		{
			return;
		}
		Run.Outcome outcome = current.getOutcome();
		if (outcome == Run.Outcome.IN_PROGRESS)
		{
			Run.Wave wave = current.currentWave();
			// out of the arena with a wave unfinished and no death: you teleported
			if (wave != null && !wave.isCompleted())
			{
				outcome = Run.Outcome.TELEPORTED;
				current.setLeftSecondsIntoWave((int) Math.round((outsideSince - wave.getStartTick()) * SECONDS_PER_TICK));
			}
			else
			{
				outcome = Run.Outcome.LEFT;
			}
		}
		end(outcome, now);
	}

	/** Close whatever is running, for example on logout. */
	public void interrupt(long now)
	{
		offered = null;
		picked = 0;
		if (current != null)
		{
			end(current.getOutcome() == Run.Outcome.IN_PROGRESS ? Run.Outcome.LEFT : current.getOutcome(), now);
		}
	}

	private void end(Run.Outcome outcome, long now)
	{
		Run run = current;
		current = null;
		completedTick = -1;
		recent.clear();
		ticksOutside = 0;
		run.setOutcome(outcome);
		run.setEnded(now);
		finished.accept(run);
	}
}
