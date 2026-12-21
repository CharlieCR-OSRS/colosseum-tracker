package com.colosseumtracker.ui;

import com.colosseumtracker.Advice;
import com.colosseumtracker.Advisor;
import com.colosseumtracker.Extras;
import com.colosseumtracker.Modifiers;
import com.colosseumtracker.Money;
import com.colosseumtracker.Sessions;
import com.colosseumtracker.LosTool;
import net.runelite.client.util.LinkBrowser;
import com.colosseumtracker.Charges;
import com.colosseumtracker.Replay;
import com.colosseumtracker.Run;
import com.colosseumtracker.RunTracker;
import com.colosseumtracker.Setups;
import com.colosseumtracker.Stats;
import com.colosseumtracker.Trends;
import java.awt.Component;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Cursor;
import java.awt.GridLayout;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.Consumer;
import javax.swing.JComboBox;
import javax.swing.SwingUtilities;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.BiConsumer;
import java.util.function.LongConsumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.SwingConstants;
import net.runelite.client.ui.ColorScheme;
import net.runelite.client.ui.FontManager;
import net.runelite.client.ui.PluginPanel;

/** The side panel: today's totals, all-time records and the recent runs, each expandable to its waves. */
public class TrackerPanel extends PluginPanel
{
	static final Color KILL = new Color(0x6FCF6F);
	static final Color DEATH = new Color(0xE0625A);
	static final Color GOLD = new Color(0xE0B84C);
	private static final DateTimeFormatter WHEN = DateTimeFormatter.ofPattern("d MMM HH:mm", Locale.ENGLISH);
	private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("d MMM", Locale.ENGLISH);
	private static final int DAYS_SHOWN = 14;
	private static final int MIN_WAVES = 50;
	private static final int ICONS_ACROSS = 8;
	private static final String QUIVER_SPLINTERS = "4,000";
	private boolean quivers = true;
	private static final Pattern LOOT_LINE = Pattern.compile("^(\\d+) x (.+)$");
	private static final int HITTERS_SHOWN = 20;

	private final JPanel content = new JPanel();
	private long expanded = -1;
	/** The card of the open run in the list, if it is showing. */
	private JPanel opened;
	private List<Run> runs;
	private int shown;
	private boolean readable = true;
	private View view = View.RUNS;
	private static final String ANY_RESULT = "Any result";
	private static final String ANY_WAVE = "Any wave";
	private static final String ANY_MODIFIER = "Any modifier";
	private String result = ANY_RESULT;
	private String wave = ANY_WAVE;
	private String modifier = ANY_MODIFIER;
	private Runnable export = () ->
	{
	};
	private BiConsumer<Long, String> note = (started, text) ->
	{
	};
	private BiConsumer<Long, Integer> replayWanted = (started, wave) ->
	{
	};
	private int replayWave;
	/** Figures for the runs now shown. */
	private Stats stats;
	private Extras.State state = new Extras.State();
	private final GearView.Model gearModel = new GearView.Model();
	private Options options = new Options(true, true, true);
	private long replayFor = -1;
	private boolean filtering;
	private boolean slipsOpen;
	private ReplayView replayView;
	private BiConsumer<Long, Boolean> exclude = (started, excluded) ->
	{
	};
	private LongConsumer delete = started ->
	{
	};

	/** What the player has switched on. */
	@lombok.Value
	public static class Options
	{
		boolean nextUpgrade;
		boolean spawns;
		boolean attackers;
	}

	private enum Period
	{
		TODAY("Today", 1), WEEK("7 days", 7), ALL("All", 0);

		private final String label;
		private final int days;

		Period(String label, int days)
		{
			this.label = label;
			this.days = days;
		}
	}

	private Period period = Period.ALL;

	public enum View
	{
		RUNS("Runs"), DEATHS("Deaths"), LOOT("Loot"), TRENDS("Trends"), GEAR("Gear"), SPAWNS("Spawns");

		private final String label;

		View(String label)
		{
			this.label = label;
		}
	}

	public TrackerPanel()
	{
		setLayout(new BorderLayout());
		content.setLayout(new BoxLayout(content, BoxLayout.Y_AXIS));
		content.setOpaque(false);
		add(content, BorderLayout.NORTH);
	}

	/** Must be called on the Swing thread. */
	public void show(List<Run> history, int runsShown, boolean historyReadable)
	{
		runs = history;
		shown = runsShown;
		readable = historyReadable;
		rebuild();
	}

	/** What the buttons in a run's detail do. */
	public void onEdit(BiConsumer<Long, Boolean> onExclude, LongConsumer onDelete)
	{
		exclude = onExclude;
		delete = onDelete;
	}

	public void onNote(BiConsumer<Long, String> action)
	{
		note = action;
	}

	public void onReplay(BiConsumer<Long, Integer> action)
	{
		replayWanted = action;
	}

	/** The latest cash and gear, saved setups and prices. Takes effect at the next {@link #show}. */
	public void extras(Extras.State latest, List<Setups.Setup> setups, Advisor.Catalog catalog)
	{
		state = latest;
		gearModel.state = latest;
		gearModel.setups = setups;
		gearModel.prices = catalog;
		gearModel.catalog = catalog;
	}

	public void gearActions(GearActions actions)
	{
		gearModel.actions = actions;
	}

	/** Whether chest totals count each quiver as splinters. */
	public void quivers(boolean counted)
	{
		quivers = counted;
	}

	/** Takes effect at the next {@link #show}. */
	public void options(Options chosen)
	{
		options = chosen;
		if (!options.isSpawns() && view == View.SPAWNS)
		{
			view = View.RUNS;
		}
	}

	/** Shows the Gear tab on this saved setup. */
	public void choose(String setup)
	{
		gearModel.chosen = setup;
		select(View.GEAR);
	}

	/** Must be called on the Swing thread. */
	public void showReplay(long started, int wave, Replay replay)
	{
		if (replay == null)
		{
			JOptionPane.showMessageDialog(this, "No replay was saved for this wave.", "Colosseum Tracker",
				JOptionPane.INFORMATION_MESSAGE);
			return;
		}
		replayFor = started;
		replayWave = wave;
		boolean death = runs.stream().anyMatch(r -> r.getStarted() == started && r.getOutcome() == Run.Outcome.DIED
			&& r.lastWaveNumber() == wave);
		replayView = new ReplayView(replay, death);
		rebuild();
	}

	/** Where item pictures come from; without this the panel shows names only. */
	public void icons(BiConsumer<JLabel, String> pictures)
	{
		Ui.icons = pictures;
	}

	/** Where game sprites come from, for the modifier icons. */
	public void sprites(BiConsumer<JLabel, Integer> pictures)
	{
		Ui.sprites = pictures;
	}

	/** What the export button does. */
	public void onExport(Runnable action)
	{
		export = action;
	}

	/** Must be called on the Swing thread. */
	public void exported(boolean done)
	{
		JOptionPane.showMessageDialog(this, done
			? "Saved runs.csv and waves.csv in\n.runelite/plugin-data/colosseum-tracker/export"
			: "The export could not be written; see the client log.", "Colosseum Tracker", JOptionPane.INFORMATION_MESSAGE);
	}

	/** Must be called on the Swing thread. */
	public void select(View chosen)
	{
		view = chosen;
		rebuild();
	}

	/** Moves the open replay to this tick. */
	public void scrubReplay(int tick)
	{
		if (replayView != null)
		{
			replayView.seek(tick);
		}
	}

	/** Shows the Spawns tab on its pillar stacks. */
	public void showStacks()
	{
		view = View.SPAWNS;
		SpawnView.pick(true, this::rebuild);
	}

	/** Opens or closes the open run's list of off-prayer hits. */
	public void toggleSlips()
	{
		slipsOpen = !slipsOpen;
		rebuild();
	}

	/** Opens the detail of the run that started at this time, whatever is open now; its Replay button is then at hand. */
	public void open(long started)
	{
		expanded = started;
		slipsOpen = false;
		view = View.RUNS; // whichever tab you were on
		opened = null;
		rebuild();
		JPanel card = opened;
		if (card != null)
		{
			// the sidebar keeps its scroll position, so bring the run into view
			SwingUtilities.invokeLater(() -> card.scrollRectToVisible(new java.awt.Rectangle(0, 0, card.getWidth(), card.getHeight())));
		}
	}

	/** Opens or closes the detail of the run that started at this time. */
	public void toggle(long started)
	{
		expanded = expanded == started ? -1 : started;
		slipsOpen = false;
		rebuild();
	}

	private void rebuild()
	{
		content.removeAll();
		if (!readable)
		{
			content.add(line("The saved history could not be read.", "", DEATH));
			content.add(line("New runs are not being saved.", "", DEATH));
		}
		content.add(tabs());
		stats = Stats.of(runs);
		if (view == View.DEATHS)
		{
			showDeaths(stats);
		}
		else if (view == View.LOOT)
		{
			showLoot(stats);
		}
		else if (view == View.TRENDS)
		{
			showTrends();
		}
		else if (view == View.GEAR)
		{
			gearModel.redraw = () -> SwingUtilities.invokeLater(this::rebuild);
			GearView.show(content, runs, stats, gearModel);
		}
		else if (view == View.SPAWNS)
		{
			SpawnView.show(content, stats, this::rebuild);
		}
		else
		{
			showRuns(stats);
		}
		Ui.group(content);
		content.revalidate();
		content.repaint();
	}

	/** One line about the latest play session: running now if the last run ended less than an hour ago. */
	private void showSession()
	{
		Sessions.Session session = Sessions.latest(runs);
		if (session == null)
		{
			return;
		}
		boolean now = System.currentTimeMillis() - session.ended <= Sessions.GAP_MS;
		String title = now ? "This session" : "Last session  ·  " + DAY.format(Instant.ofEpochMilli(session.started).atZone(ZoneId.systemDefault()));
		String counts = session.runs + " run" + (session.runs == 1 ? "" : "s") + ", " + session.kills + " kill"
			+ (session.kills == 1 ? "" : "s") + ", " + session.deaths + " death" + (session.deaths == 1 ? "" : "s");
		content.add(Ui.line(title, hours(session.durationMs() / 1000.0), Color.WHITE));
		content.add(Ui.line(counts, (session.profit > 0 ? "+" : "") + gp(session.profit), session.profit > 0 ? KILL : session.profit < 0 ? DEATH : Color.WHITE));
	}

	private void showRuns(Stats stats)
	{
		LocalDate today = LocalDate.now();
		int todayRuns = 0, todayKills = 0, todayDeaths = 0;
		long todayLoot = 0, todayFees = 0, todaySupplies = 0, todayProfit = 0, profit = 0;
		double best = 0;
		for (Run r : Stats.counted(runs))
		{
			boolean kill = r.getOutcome() == Run.Outcome.COMPLETED;
			boolean death = r.getOutcome() == Run.Outcome.DIED;
			profit += r.profit();
			if (kill && !r.isPartial() && r.getTotalSeconds() > 0 && (best == 0 || r.getTotalSeconds() < best))
			{
				best = r.getTotalSeconds();
			}
			if (day(r).equals(today))
			{
				todayRuns++;
				todayKills += kill ? 1 : 0;
				todayDeaths += death ? 1 : 0;
				todayLoot += r.getLootValue();
				todayFees += r.getDeathFee();
				todaySupplies += Math.max(0, r.getSupplyGp());
				todayProfit += r.profit();
			}
		}
		gearModel.redraw = () -> SwingUtilities.invokeLater(this::rebuild);
		if (runs.isEmpty())
		{
			// nothing to total yet: only what helps someone starting out
			HomeCards.checklist(content, runs, state);
			if (options.isNextUpgrade())
			{
				HomeCards.nextUpgrade(content, gearModel, stats);
			}
			return;
		}
		content.add(Ui.tip(Ui.headline("Total profit", gp(profit),
				"Today " + (todayProfit > 0 ? "+" : "") + gp(todayProfit) + "  ·  " + todayKills + " kill" + (todayKills == 1 ? "" : "s")
					+ ", " + todayDeaths + " death" + (todayDeaths == 1 ? "" : "s"), profit >= 0 ? GOLD : DEATH),
			"<html>Today: chests " + gp(todayLoot) + ", fees " + gp(todayFees) + ", supplies " + gp(todaySupplies)
				+ "<br>All time: supplies " + gp(stats.supplyGp) + " (known for " + stats.runsWithSupplies + " of " + stats.runs
				+ " runs)</html>"));
		content.add(Ui.tiles(
			Ui.tip(Ui.tile(String.valueOf(stats.runs), "Runs", Color.WHITE), stats.teleports + " teleported out"),
			Ui.tile(String.valueOf(stats.kills), "Sol kills", KILL),
			Ui.tile(String.valueOf(stats.deaths), "Deaths", DEATH),
			Ui.tip(Ui.tile(percent(stats.successRate(), stats.runs), "Success", Color.WHITE),
				percent(stats.solKillRate(), stats.reachedSol) + " once at Sol"),
			Ui.tile(best > 0 ? clock(best).replaceAll("\\.\\d$", "") : "-", "Best", KILL),
			Ui.tip(Ui.tile(gp(stats.profitPerHour()).replaceAll("\\.(\\d)\\d", ".$1"), "Per hour", GOLD),
				hours(stats.seconds) + " inside the Colosseum")));
		showSession();
		HomeCards.checklist(content, runs, state);
		if (options.isNextUpgrade())
		{
			HomeCards.nextUpgrade(content, gearModel, stats);
		}
		HomeCards.workOn(content, runs);

		boolean filtered = !result.equals(ANY_RESULT) || !wave.equals(ANY_WAVE) || !modifier.equals(ANY_MODIFIER);
		JPanel heading = Ui.subtitle("Runs");
		heading.setBorder(BorderFactory.createEmptyBorder(4, 2, 5, 0));
		heading.add(Ui.strip(
			Ui.mini("Filter", filtered ? Ui.ACCENT : Color.WHITE, "Filter by result, wave or modifier", () ->
			{
				filtering = !filtering;
				rebuild();
			}),
			Ui.mini("CSV", Color.WHITE, "Export the history as CSV files", () -> export.run())), BorderLayout.EAST);
		content.add(Ui.loose(heading));
		if (filtering || filtered)
		{
			content.add(Ui.loose(filters()));
		}
		List<Run> matching = runs.stream().filter(this::matches).collect(Collectors.toList());
		if (filtered)
		{
			content.add(Ui.loose(line(matching.size() + " of " + runs.size() + " runs", "", Ui.MUTED)));
		}
		for (int i = matching.size() - 1; i >= Math.max(0, matching.size() - shown); i--)
		{
			Run run = matching.get(i);
			content.add(Ui.loose(entry(run)));
		}
	}

	/** A run in the list: its summary and, when open, its detail, in one card. */
	private JPanel entry(Run run)
	{
		Color colour = run.isExcluded() ? ColorScheme.MEDIUM_GRAY_COLOR
			: run.getOutcome() == Run.Outcome.COMPLETED ? KILL : run.getOutcome() == Run.Outcome.DIED ? DEATH : GOLD;
		Ui.Rounded card = Ui.card(Ui.CARD);
		card.stripe(colour);
		card.setBorder(BorderFactory.createEmptyBorder(0, 3, 0, 0));
		card.add(row(run, card));
		if (run.getStarted() == expanded)
		{
			card.add(detail(run));
		}
		JPanel wrap = new JPanel(new BorderLayout());
		wrap.setOpaque(false);
		wrap.setBorder(BorderFactory.createEmptyBorder(0, 0, 4, 0));
		wrap.add(card);
		if (run.getStarted() == expanded)
		{
			opened = wrap;
		}
		return wrap;
	}

	private boolean matches(Run run)
	{
		if (!result.equals(ANY_RESULT) && !endingName(run.getOutcome()).equals(result))
		{
			return false;
		}
		if (!wave.equals(ANY_WAVE) && !waveName(run.lastWaveNumber()).equals(wave.replace("Wave ", "")))
		{
			return false;
		}
		return modifier.equals(ANY_MODIFIER)
			|| run.getWaves().stream().anyMatch(w -> modifier.equals(w.getModifier()));
	}

	private JPanel filters()
	{
		JPanel box = new JPanel(new GridLayout(3, 1, 0, 2));
		box.setOpaque(false);
		box.setBorder(BorderFactory.createEmptyBorder(0, 0, 5, 0));
		List<String> results = new ArrayList<>(List.of(ANY_RESULT));
		for (Run.Outcome outcome : new Run.Outcome[]{Run.Outcome.COMPLETED, Run.Outcome.DIED, Run.Outcome.CASHED_OUT,
			Run.Outcome.TELEPORTED, Run.Outcome.LEFT})
		{
			results.add(endingName(outcome));
		}
		List<String> waves = new ArrayList<>(List.of(ANY_WAVE));
		for (int number = 1; number <= 12; number++)
		{
			waves.add(number == 12 ? "Sol" : "Wave " + number);
		}
		Set<String> seen = new TreeSet<>();
		runs.forEach(r -> r.getWaves().forEach(w ->
		{
			if (w.getModifier() != null)
			{
				seen.add(w.getModifier());
			}
		}));
		List<String> modifiers = new ArrayList<>(List.of(ANY_MODIFIER));
		modifiers.addAll(seen);
		box.add(choice(results, result, picked -> result = picked));
		box.add(choice(waves, wave, picked -> wave = picked));
		box.add(choice(modifiers, modifier, picked -> modifier = picked));
		return box;
	}

	private JComboBox<String> choice(List<String> options, String chosen, Consumer<String> pick)
	{
		JComboBox<String> box = new JComboBox<>(options.toArray(new String[0]));
		box.setSelectedItem(chosen);
		box.setFont(FontManager.getRunescapeSmallFont());
		box.addActionListener(e ->
		{
			pick.accept((String) box.getSelectedItem());
			SwingUtilities.invokeLater(this::rebuild);
		});
		return box;
	}

	private void showDeaths(Stats stats)
	{
		content.add(Ui.title("Work on", "The weakest spots in your finished runs. Hover a line for the numbers behind it."));
		List<Advice.Insight> advice = Advice.of(runs);
		if (advice.isEmpty())
		{
			content.add(line("Needs more runs", "", Ui.MUTED));
		}
		for (Advice.Insight insight : advice)
		{
			content.add(Ui.stat(insight.getTitle(), insight.getValue(), insight.isBad() ? DEATH : KILL, insight.getDetail()));
		}
		content.add(Ui.title("Death rate", "Of the runs that reached each wave, the share that ended there."));
		int worst = 0;
		for (int wave = 1; wave < stats.waves.length; wave++)
		{
			worst = stats.waves[wave].deathRate() > stats.waves[worst].deathRate() ? wave : worst;
		}
		double scale = Math.max(0.01, stats.waves[worst].deathRate());
		for (int wave = 1; wave < stats.waves.length; wave++)
		{
			Stats.WaveRow row = stats.waves[wave];
			content.add(Ui.tip(Ui.bar(waveName(wave), 22, row.deathRate() / scale, percent(row.deathRate(), row.reached),
				wave == worst ? DEATH : Ui.ACCENT), row.deaths + " deaths in " + row.reached + " runs"));
		}
		content.add(Ui.title("When in the wave", "Time into the wave at death; known for " + stats.timedDeaths + " of "
			+ stats.deaths + " deaths."));
		for (int i = 0; i < stats.deathTimes.length; i++)
		{
			double share = stats.timedDeaths == 0 ? 0 : (double) stats.deathTimes[i] / stats.timedDeaths;
			content.add(Ui.bar(Stats.DEATH_TIME_NAMES[i], 58, share, String.valueOf(stats.deathTimes[i]), Ui.ACCENT));
		}
		if (!stats.finalHits.isEmpty() && options.isAttackers())
		{
			content.add(Ui.title("Final hit", "Who probably dealt it, worked out from attack timing: the game does not say."));
			int most = stats.finalHits.values().stream().mapToInt(Integer::intValue).max().orElse(1);
			stats.finalHits.entrySet().stream()
				.sorted((a, b) -> b.getValue() - a.getValue())
				.limit(HITTERS_SHOWN)
				.forEach(e -> content.add(Ui.tip(Ui.bar(shortPair(e.getKey()), 92, (double) e.getValue() / most,
					String.valueOf(e.getValue()), e.getKey().equals("no match") ? ColorScheme.MEDIUM_GRAY_COLOR : DEATH),
					finalHitTip(e.getKey()))));
		}
		if (!stats.slipDamage.isEmpty() && options.isAttackers())
		{
			content.add(Ui.title("Off prayer", "Damage taken because the right prayer was not up, by enemy, across all runs"
				+ " with that detail."));
			int most = stats.slipDamage.values().stream().mapToInt(Integer::intValue).max().orElse(1);
			stats.slipDamage.entrySet().stream()
				.sorted((a, b) -> b.getValue() - a.getValue())
				.forEach(e -> content.add(Ui.bar(e.getKey(), 72, (double) e.getValue() / most, String.valueOf(e.getValue()),
					GOLD)));
		}
		if (stats.modifiers.isEmpty())
		{
			return;
		}
		content.add(Ui.title("Modifiers", "Share of the waves played with each that ended in death. Later waves carry more"
			+ " modifiers, so compare with care. Grey: under " + MIN_WAVES + " waves."));
		double top = stats.modifiers.values().stream().filter(m -> m.waves >= MIN_WAVES)
			.mapToDouble(Stats.Modifier::deathRate).max().orElse(1);
		stats.modifiers.forEach((name, m) ->
		{
			String help = name + ": " + m.deaths + " deaths in " + m.waves + " waves; picked " + m.picks + " times";
			JPanel line = new JPanel(new BorderLayout(4, 0));
			line.setOpaque(false);
			line.add(Ui.modifier(name, Modifiers.sprite(name, 1), false, help), BorderLayout.WEST);
			line.add(Ui.tip(Ui.bar(name, 72, m.deathRate() / Math.max(0.01, top), percent(m.deathRate(), m.waves),
				m.waves < MIN_WAVES ? ColorScheme.MEDIUM_GRAY_COLOR : Ui.ACCENT), help), BorderLayout.CENTER);
			content.add(line);
		});
	}

	static JPanel paragraph(String text)
	{
		return Ui.paragraph(text);
	}

	private static String units(double count)
	{
		return count == Math.rint(count) ? String.valueOf((long) count) : String.format(Locale.ENGLISH, "%.1f", count);
	}

	private static String hours(double seconds)
	{
		long minutes = Math.round(seconds / 60);
		return minutes < 60 ? minutes + "m" : minutes / 60 + "h " + minutes % 60 + "m";
	}

	/** Two names do not fit on a line unless they are cut down. */
	private static String shortPair(String name)
	{
		return !name.contains(" / ") ? name : name.replace("Javelin toss", "Toss").replace("Javelin", "Jav")
			.replace("Manticore", "Manti").replace("Minotaur", "Mino").replace("Jaguar", "Jag").replace("Berserker", "Zerk")
			.replace("Shockwave", "Shock").replace("Shaman", "Sham");
	}

	private static String finalHitTip(String name)
	{
		if (name.equals("no match"))
		{
			return "<html>No attack fits the timing: damage through a correct prayer,<br>"
				+ "Sol's pools and lasers, Doom, a Javelin toss or other hazards</html>";
		}
		if (name.contains(" / "))
		{
			return name + ": both attacked so that either could have dealt it";
		}
		return name.endsWith("?") ? "A solarflare orb was beside you and no attack fits" : "Attack timing points to " + name;
	}

	private void showTrends()
	{
		Trends trends = Trends.of(runs, ZoneId.systemDefault());
		content.add(Ui.title("Kill times", "Each dot is a Sol kill; the line is the median of the last " + Trends.MEDIAN_OF
			+ ". Very long runs sit on the top edge."));
		if (trends.killTimes.length == 0)
		{
			content.add(line("No full Sol kills yet", "", Ui.MUTED));
		}
		else
		{
			content.add(new Chart(trends.killTimes, trends.recentMedian, KILL, TrackerPanel::clock));
		}
		if (trends.compared > 0)
		{
			content.add(Ui.title("Wave times", "Median of your first " + trends.compared + " kills against your last "
				+ trends.compared + "."));
			content.add(columns(ColorScheme.LIGHT_GRAY_COLOR, "Wave", "First", "Last", "+/-"));
			for (int wave = 1; wave <= 12; wave++)
			{
				double early = trends.earlyWaves[wave];
				double recent = trends.recentWaves[wave];
				boolean both = early > 0 && recent > 0;
				content.add(columns(!both ? ColorScheme.MEDIUM_GRAY_COLOR : recent <= early ? KILL : DEATH,
					waveName(wave), early > 0 ? clock(early) : "-", recent > 0 ? clock(recent) : "-",
					both ? String.format(Locale.ENGLISH, "%+.0fs", recent - early) : "-"));
			}
			if (trends.recentBetween > 0)
			{
				content.add(Ui.stat("Between waves", clock(trends.recentBetween),
					trends.recentBetween <= trends.earlyBetween ? KILL : DEATH,
					"Per run, latest kills. Early kills: " + clock(trends.earlyBetween)));
			}
			Stats all = Stats.of(runs);
			content.add(Ui.stat("Wave skips", String.valueOf(trends.recentSkips), Color.WHITE,
				"In your last " + trends.compared + " kills. All time: " + all.skips + " in " + all.runsWithSkips + " runs"));
		}
		showBests();
		content.add(Ui.title("Days", "The last " + DAYS_SHOWN + " days you played."));
		content.add(columns(ColorScheme.LIGHT_GRAY_COLOR, "Day", "Kills", "Deaths", "Profit"));
		for (Map.Entry<LocalDate, Trends.Day> entry : trends.latestDays(DAYS_SHOWN))
		{
			Trends.Day day = entry.getValue();
			content.add(columns(day.profit >= 0 ? Color.WHITE : DEATH, DAY.format(entry.getKey()),
				String.valueOf(day.kills), String.valueOf(day.deaths), gp(day.profit)));
		}
	}

	private void showMoney()
	{
		LocalDate today = LocalDate.now();
		long since = period == Period.ALL ? Long.MIN_VALUE
			: today.minusDays(period.days - 1).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli();
		Money money = Money.of(runs, since);
		content.add(Ui.title("Profit and loss", "Chests against death fees and supplies."));
		JPanel bar = new JPanel(new GridLayout(1, 3, 2, 2));
		bar.setOpaque(false);
		for (Period each : Period.values())
		{
			bar.add(Ui.tab(each.label, each == period, () ->
			{
				period = each;
				rebuild();
			}));
		}
		bar.setBorder(BorderFactory.createEmptyBorder(0, 0, 4, 0));
		content.add(bar);
		content.add(line("Sol kills x" + money.kills, gp(money.killLoot), KILL));
		content.add(line("Cash-outs x" + money.cashOuts, gp(money.cashLoot), KILL));
		if (money.otherLoot > 0)
		{
			content.add(line("Other chests", gp(money.otherLoot), KILL));
		}
		content.add(line("Death fees x" + money.deaths, gp(-money.fees), DEATH));
		content.add(money.unknownSupplies == 0 ? line("Supplies", gp(-money.supplies), DEATH)
			: Ui.tip(line("Supplies *", gp(-money.supplies), DEATH), "Not recorded for " + money.unknownSupplies + " runs"));
		content.add(Ui.stat("Net", gp(money.net()), money.net() < 0 ? DEATH : GOLD, "Profit for this period"));
	}

	/** The fastest each wave has been cleared. */
	private void showBests()
	{
		content.add(Ui.title("Wave bests", "Your fastest clear of each wave."));
		content.add(columns(ColorScheme.LIGHT_GRAY_COLOR, "Wave", "Best", "When"));
		for (int number = 1; number <= RunTracker.SOL_WAVE; number++)
		{
			if (stats.best[number] < Double.MAX_VALUE)
			{
				content.add(columns(Color.WHITE, number == RunTracker.SOL_WAVE ? "Sol" : String.valueOf(number),
					clock(stats.best[number]), DAY.format(Instant.ofEpochMilli(stats.bestWhen[number]).atZone(ZoneId.systemDefault()))));
			}
		}
	}

	private void showLoot(Stats stats)
	{
		showMoney();
		double[] running = Trends.of(runs, ZoneId.systemDefault()).runningProfit;
		content.add(Ui.title("Profit", "Chests less death fees and known supplies, added up run by run."));
		if (running.length > 0)
		{
			content.add(new Chart(null, running, GOLD, value -> gp((long) value)));
		}
		content.add(Ui.title("Uniques", "Hover one for when it first dropped."));
		if (stats.uniques.isEmpty())
		{
			content.add(line("None yet", "", Ui.MUTED));
		}
		else
		{
			List<Ui.Cell> cells = new ArrayList<>();
			stats.uniques.forEach((name, unique) -> cells.add(new Ui.Cell(name, "x" + unique.count, GOLD, name + ", first "
				+ DAY.format(Instant.ofEpochMilli(unique.first).atZone(ZoneId.systemDefault())))));
			content.add(Ui.grid(cells, 5));
		}
		content.add(Ui.stat("Ralos dry", String.valueOf(stats.killsSinceRalos), Color.WHITE,
			"Sol kills " + (stats.hasRalos ? "since your last Tonalztics of ralos" : "without a Tonalztics of ralos")));
		content.add(title("By ending"));
		content.add(columns(ColorScheme.LIGHT_GRAY_COLOR, "Ended", "Runs", "Each", "Total"));
		stats.endings.forEach((outcome, ending) -> content.add(columns(ending.profit < 0 ? DEATH : Color.WHITE,
			endingName(outcome), String.valueOf(ending.runs), gp(ending.average()), gp(ending.profit))));
		content.add(Ui.title("Chests", "Claimed chests by the number of waves cleared."));
		content.add(columns(ColorScheme.LIGHT_GRAY_COLOR, "Waves", "Chests", "Each", "Total"));
		stats.chests.forEach((cleared, chest) -> content.add(columns(Color.WHITE,
			waveName(cleared), String.valueOf(chest.count), gp(chest.average()), gp(chest.total))));
	}

	private JPanel tabs()
	{
		JPanel bar = new JPanel(new GridLayout(2, 3, 2, 2));
		bar.setOpaque(false);
		bar.setBorder(BorderFactory.createEmptyBorder(0, 0, 8, 0));
		for (View each : View.values())
		{
			if (each != View.SPAWNS || options.isSpawns())
			{
				bar.add(Ui.tab(each.label, each == view, () -> select(each)));
			}
		}
		return Ui.loose(bar);
	}

	static JLabel link(String text, Color colour, Runnable action)
	{
		return Ui.button(text, colour, action);
	}

	private static String endingName(Run.Outcome outcome)
	{
		switch (outcome)
		{
			case COMPLETED:
				return "Sol kill";
			case CASHED_OUT:
				return "Cashed";
			case DIED:
				return "Died";
			case TELEPORTED:
				return "Teleport";
			default:
				return "Left";
		}
	}

	private static String waveName(int wave)
	{
		return wave == 12 ? "Sol" : String.valueOf(wave);
	}

	static String percent(double share, int of)
	{
		return of == 0 ? "-" : Math.round(share * 100) + "%";
	}

	private static LocalDate day(Run r)
	{
		return Instant.ofEpochMilli(r.getStarted()).atZone(ZoneId.systemDefault()).toLocalDate();
	}

	private static String what(Run r)
	{
		String wave = r.lastWaveNumber() == 12 ? "Sol" : "wave " + r.lastWaveNumber();
		switch (r.getOutcome())
		{
			case COMPLETED:
				return "Sol kill" + (r.getKillCount() > 0 ? " #" + r.getKillCount() : "");
			case CASHED_OUT:
				return "Cashed out, " + wave;
			case DIED:
				return "Died on " + wave;
			case TELEPORTED:
				return "Teleported, " + wave;
			case LEFT:
				return "Left on " + wave;
			default:
				return "In progress";
		}
	}

	private JPanel row(Run r, Ui.Rounded card)
	{
		Color colour = r.isExcluded() ? ColorScheme.MEDIUM_GRAY_COLOR
			: r.getOutcome() == Run.Outcome.COMPLETED ? KILL : r.getOutcome() == Run.Outcome.DIED ? DEATH : GOLD;
		JPanel row = new JPanel(new GridLayout(2, 1, 0, 2));
		row.setOpaque(false);
		row.setBorder(BorderFactory.createEmptyBorder(6, 7, 6, 8));
		JPanel top = line(what(r), clock(r.durationSeconds()), ColorScheme.LIGHT_GRAY_COLOR);
		((JLabel) top.getComponent(0)).setForeground(colour);
		row.add(top);
		long profit = r.profit();
		row.add(line(WHEN.format(Instant.ofEpochMilli(r.getStarted()).atZone(ZoneId.systemDefault()))
				+ (r.isExcluded() ? " (not counted)" : ""),
			r.getLootValue() == 0 && r.getDeathFee() == 0 && r.getSupplyGp() <= 0 ? "" : gp(profit), profit >= 0 ? GOLD : DEATH));
		row.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
		row.addMouseListener(new MouseAdapter()
		{
			@Override
			public void mousePressed(MouseEvent e)
			{
				toggle(r.getStarted());
			}

			@Override
			public void mouseEntered(MouseEvent e)
			{
				card.fill(Ui.RAISED);
			}

			@Override
			public void mouseExited(MouseEvent e)
			{
				card.fill(Ui.CARD);
			}
		});
		return row;
	}

	/** The hits that finished you: those landing within about a second of the last one. */
	private void killedBy(JPanel box, Run r)
	{
		List<Run.Hit> hits = r.getLastHits();
		int end = hits.get(hits.size() - 1).getSecondsIntoWave();
		List<Run.Hit> last = hits.stream().filter(h -> h.getSecondsIntoWave() >= end - 1).collect(Collectors.toList());
		JPanel heading = Ui.subtitle("Killed by");
		heading.add(Ui.label(last.stream().mapToInt(Run.Hit::getDamage).sum() + " dmg", DEATH), BorderLayout.EAST);
		box.add(heading);
		for (Run.Hit hit : last)
		{
			String enemy = !options.isAttackers() || hit.getBy() == null ? "Unknown" : hit.getBy().replace("likely ", "");
			box.add(line(enemy, String.valueOf(hit.getDamage()), DEATH));
			if (hit.getNeeded() != null)
			{
				box.add(line(prayers(hit.getNeeded(), hit.getHad()), "", Ui.MUTED));
			}
		}
	}

	/** Closed until asked for: a long run has many of these. */
	private void offPrayer(JPanel box, Run r)
	{
		if (r.getSlips() == null || !options.isAttackers())
		{
			return;
		}
		int total = r.getSlips().stream().mapToInt(Run.Slip::getDamage).sum();
		String summary = r.getSlips().size() + " hits, " + total + " dmg";
		if (r.getSlips().isEmpty())
		{
			box.add(line("Off prayer", "none", KILL));
			return;
		}
		box.add(Box.createVerticalStrut(6));
		JLabel header = Ui.button((slipsOpen ? "v  " : ">  ") + "Off prayer: " + summary, GOLD, () ->
		{
			slipsOpen = !slipsOpen;
			rebuild();
		});
		header.setToolTipText("Hits that got through because the right protection prayer was not up");
		box.add(header);
		if (!slipsOpen)
		{
			return;
		}
		for (Run.Slip slip : r.getSlips())
		{
			String help = "<html>" + slip.getSecondsIntoWave() + "s into the wave"
				+ (slip.getNeeded() == null ? "" : "<br>" + prayers(slip.getNeeded(), slip.getHad()).trim()) + "</html>";
			box.add(Ui.tip(line((slip.getWave() == 12 ? "Sol" : "W" + slip.getWave()) + "  " + slip.getEnemy()
				+ (slip.getNeeded() == null ? "" : "  (" + slip.getNeeded() + ")"), String.valueOf(slip.getDamage()), Color.WHITE),
				help));
		}
	}

	private static String prayers(String needed, String had)
	{
		return "   needed " + needed + ", had " + (had == null ? "none" : had);
	}

	private JPanel detail(Run r)
	{
		JPanel box = new JPanel();
		box.setLayout(new BoxLayout(box, BoxLayout.Y_AXIS));
		box.setOpaque(false);
		box.setBorder(BorderFactory.createCompoundBorder(
			BorderFactory.createEmptyBorder(0, 6, 7, 6),
			BorderFactory.createCompoundBorder(BorderFactory.createMatteBorder(1, 0, 0, 0, Ui.HOVER),
				BorderFactory.createEmptyBorder(6, 0, 0, 0))));
		if (r.isPartial())
		{
			box.add(line("Recording began mid-run", "", GOLD));
		}
		if (r.getWaves().stream().anyMatch(w -> w.getSpawn() != null || w.getRecording() != 0))
		{
			box.add(Ui.subtitle("Waves", "<html>Click a wave with an <font color='#ffaa28'>orange number</font> to replay it,<br>"
				+ "and again to close it. The replay's LoS button opens that<br>moment on los.colosim.com.<br>"
				+ "A <font color='#e0b84c'>gold time</font> is your best for that wave.</html>"));
		}
		box.add(columns(ColorScheme.LIGHT_GRAY_COLOR, "Wave", "Time", "HP", "Dmg", "Pray"));
		for (Run.Wave w : r.getWaves())
		{
			boolean died = r.getOutcome() == Run.Outcome.DIED && w == r.currentWave();
			JPanel row = columns(died ? DEATH : Run.isSkip(w) ? KILL : Color.WHITE,
				w.getNumber() == 12 ? "Sol" : String.valueOf(w.getNumber()),
				w.isCompleted() ? w.getSeconds() > 0 ? clock(w.getSeconds()) : "-"
					: died ? r.getDeathSecondsIntoWave() < 0 ? "died" : "x " + r.getDeathSecondsIntoWave() + "s"
					: r.getOutcome() == Run.Outcome.TELEPORTED && w == r.currentWave() ? "left " + r.getLeftSecondsIntoWave() + "s"
					: "-",
				w.getHpIn() < 0 ? "-" : String.valueOf(w.getHpIn()),
				w.getDamageTaken() < 0 ? "-" : String.valueOf(w.getDamageTaken()),
				w.getAttacks() <= 0 ? "-" : w.getPrayedRight() + "/" + w.getAttacks());
			if (w.getRecording() != 0)
			{
				link(row, w, "Replay wave " + w.getNumber(), () -> toggleReplay(r.getStarted(), w.getNumber()));
			}
			else
			{
				linkSpawn(row, w);
			}
			if (stats != null && w.isCompleted() && !r.isPartial() && !r.isExcluded() && w.getSeconds() > 0
				&& w.getNumber() <= RunTracker.SOL_WAVE && w.getSeconds() <= stats.best[w.getNumber()])
			{
				JComponent time = (JComponent) row.getComponent(1);
				time.setForeground(GOLD);
				time.setToolTipText("Your best time for this wave");
			}
			box.add(row);
			List<Modifiers.Active> active = Modifiers.on(r, w);
			if (!active.isEmpty())
			{
				List<JLabel> icons = new ArrayList<>();
				for (Modifiers.Active m : active)
				{
					String help = "<html>" + m.title() + (m.isJustPicked() ? "<br>picked before this wave"
						+ (w.getOffered() == null ? "" : "<br>offered: " + String.join(", ", w.getOffered())) : "") + "</html>";
					icons.add(Ui.modifier(m.getName(), Modifiers.sprite(m.getName(), m.getLevel()), m.isJustPicked(), help));
				}
				box.add(Ui.icons(icons, ICONS_ACROSS));
			}
			if (replayFor == r.getStarted() && replayWave == w.getNumber() && replayView != null)
			{
				box.add(replayView);
			}
		}
		solLines(box, r);
		if (r.getBetweenSeconds() > 0)
		{
			box.add(line("Between waves", clock(r.getBetweenSeconds()), Color.WHITE));
		}
		if (r.getOutcome() == Run.Outcome.DIED && !r.getLastHits().isEmpty())
		{
			killedBy(box, r);
		}
		offPrayer(box, r);
		if (r.getDeathFee() > 0)
		{
			box.add(line("Death fee", gp(r.getDeathFee()), DEATH));
		}
		if (!r.getLoot().isEmpty() || r.getLootValue() > 0)
		{
			box.add(Ui.subtitle("Chest " + gp(r.getLootValue())));
			List<Ui.Cell> cells = new ArrayList<>();
			for (String entry : r.getLoot())
			{
				Matcher m = LOOT_LINE.matcher(entry);
				String item = m.find() ? m.group(2) : entry;
				boolean quiver = quivers && item.startsWith("Dizana's quiver");
				cells.add(new Ui.Cell(item, quiver ? "+4000" : m.matches() ? m.group(1) : "", quiver ? GOLD : Color.WHITE,
					quiver ? "<html>" + entry + "<br>Counted as " + QUIVER_SPLINTERS + " sunfire splinters,<br>included in the chest total</html>"
						: entry));
			}
			if (!cells.isEmpty())
			{
				box.add(Ui.grid(cells, 5));
			}
		}
		if (r.getSupplyGp() >= 0)
		{
			box.add(Ui.subtitle("Used " + gp(r.getSupplyGp())));
			List<Ui.Cell> cells = new ArrayList<>();
			for (Run.Supply supply : r.getSupplies())
			{
				boolean charged = supply.getName().endsWith(Charges.SUFFIX);
				String amount = units(supply.getUnits()) + (supply.isDosed() ? "d" : "");
				cells.add(new Ui.Cell(supply.getName(), amount, ColorScheme.LIGHT_GRAY_COLOR, units(supply.getUnits())
					+ (supply.isDosed() ? " doses of " : charged ? " " : " x ")
					+ (charged ? "charges of " + supply.getName().substring(0, supply.getName().length() - Charges.SUFFIX.length())
					: supply.getName()) + ": " + gp(supply.getGp())));
			}
			box.add(Ui.grid(cells, 5));
		}
		if (r.getNote() != null)
		{
			box.add(paragraph(r.getNote()));
		}
		List<JComponent> actions = new ArrayList<>();
		if (r.getOutcome() == Run.Outcome.DIED && (replayFor != r.getStarted() || replayView == null))
		{
			actions.add(Ui.mini("Replay", Ui.ACCENT, "Watch the wave you died on",
				() -> toggleReplay(r.getStarted(), r.lastWaveNumber())));
		}
		actions.add(Ui.mini("Note", Color.WHITE, "Add a note, for example a gear change", () ->
		{
			String text = (String) JOptionPane.showInputDialog(this, "Note for this run", "Colosseum Tracker",
				JOptionPane.PLAIN_MESSAGE, null, null, r.getNote() == null ? "" : r.getNote());
			if (text != null)
			{
				note.accept(r.getStarted(), text);
			}
		}));
		actions.add(Ui.mini(r.isExcluded() ? "Count" : "Skip", Color.WHITE,
			r.isExcluded() ? "Count this run again" : "Keep it, but leave it out of all figures",
			() -> exclude.accept(r.getStarted(), !r.isExcluded())));
		actions.add(Ui.mini("Delete", DEATH, "Delete this run for good", () ->
		{
			if (JOptionPane.showConfirmDialog(this, "Delete this run for good?", "Colosseum Tracker",
				JOptionPane.YES_NO_OPTION) == JOptionPane.YES_OPTION)
			{
				delete.accept(r.getStarted());
			}
		}));
		box.add(Ui.across(actions.toArray(new JComponent[0])));
		return box;
	}

	/** Without a recording, a wave whose start is known opens in the line of sight tool. */
	private static void linkSpawn(JPanel row, Run.Wave w)
	{
		List<int[]> spawn = w.getSpawn();
		String url = spawn == null || spawn.size() < 2 ? null
			: LosTool.link(spawn.get(0)[1], spawn.get(0)[2], spawn.subList(1, spawn.size()), true);
		if (url != null)
		{
			link(row, w, "Open wave " + w.getNumber() + "'s spawn on los.colosim.com", () -> LinkBrowser.browse(url));
		}
	}

	/** Makes a wave's row clickable; its number is coloured to show it. */
	private static void link(JPanel row, Run.Wave w, String help, Runnable action)
	{
		row.getComponent(0).setForeground(Ui.ACCENT);
		MouseAdapter open = new MouseAdapter()
		{
			@Override
			public void mousePressed(MouseEvent e)
			{
				action.run();
			}
		};
		row.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
		for (Component cell : row.getComponents())
		{
			((JComponent) cell).setToolTipText(help);
			cell.addMouseListener(open);
		}
		row.addMouseListener(open);
	}

	private void toggleReplay(long started, int number)
	{
		if (replayFor == started && replayWave == number && replayView != null)
		{
			replayView = null;
			replayFor = -1;
			rebuild();
			return;
		}
		replayWanted.accept(started, number);
	}

	/** What the recording says about the fight with Sol. */
	private static void solLines(JPanel box, Run r)
	{
		for (Run.Wave w : r.getWaves())
		{
			Replay.Sol sol = w.getSol();
			if (sol == null)
			{
				continue;
			}
			box.add(Ui.subtitle("Sol Heredit"));
			if (!w.isCompleted() && sol.getHpLeft() >= 0)
			{
				box.add(line("Hitpoints left", sol.getHpLeft() + "%", GOLD));
			}
			box.add(line("His attacks", String.valueOf(sol.getAttacks()), Color.WHITE));
			box.add(line("Laser shots", String.valueOf(sol.getLasers()), Color.WHITE));
			box.add(line("Grapples parried", String.valueOf(sol.getGrappleParried()), KILL));
			box.add(line("Grapples defended", String.valueOf(sol.getGrappleDefended()), Color.WHITE));
			box.add(line("Grapples hit", String.valueOf(sol.getGrappleHit()), sol.getGrappleHit() > 0 ? DEATH : Color.WHITE));
		}
	}

	static JPanel title(String text)
	{
		return Ui.title(text);
	}

	static JPanel line(String left, String right, Color rightColour)
	{
		return Ui.line(left, right, rightColour);
	}

	static JPanel columns(Color colour, String... cells)
	{
		return Ui.columns(colour, cells);
	}

	static String clock(double seconds)
	{
		int minutes = (int) (seconds / 60);
		return String.format(Locale.ENGLISH, "%d:%04.1f", minutes, seconds - minutes * 60);
	}

	static String gp(long value)
	{
		long size = Math.abs(value);
		if (size >= 1_000_000)
		{
			return String.format(Locale.ENGLISH, "%.2fM", value / 1_000_000.0);
		}
		return size >= 1_000 ? String.format(Locale.ENGLISH, "%.1fk", value / 1_000.0) : String.valueOf(value);
	}
}
