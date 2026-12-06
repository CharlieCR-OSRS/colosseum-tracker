package com.colosseumtracker.ui;

import com.colosseumtracker.Advisor;
import com.colosseumtracker.Dps;
import com.colosseumtracker.Extras;
import com.colosseumtracker.Fees;
import com.colosseumtracker.GearChanges;
import com.colosseumtracker.Run;
import com.colosseumtracker.Setups;
import com.colosseumtracker.Stats;
import java.awt.BorderLayout;
import java.awt.Color;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import javax.swing.BorderFactory;
import javax.swing.JComboBox;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import net.runelite.client.ui.ColorScheme;
import net.runelite.client.ui.FontManager;

/**
 * The Gear tab: pick a setup to see its value, what a death would cost and the upgrades you are saving for, all at
 * current prices; then fees paid and how results changed with your gear.
 */
class GearView
{
	static final String CARRIED = "Carried now";
	private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("d MMM", Locale.ENGLISH);
	private static final int CHANGES_SHOWN = 6;
	private static final long SHOWN_FROM = 100_000;
	private static final int RESULTS = 40;
	private static final String NOTHING = "(nothing, just added)";

	/** Everything the tab draws from, and where its buttons lead. */
	static class Model
	{
		Extras.State state = new Extras.State();
		List<Setups.Setup> setups = new ArrayList<>();
		Setups.Prices prices = name -> new Setups.Quote(0, 0);
		GearActions actions;
		/** The setup being looked at; null until one is picked, which means the automatic one if there is one. */
		String chosen;
		Advisor.Catalog catalog;
		Advisor.Track track = Advisor.Track.WAVES;
		Advisor.Order order = Advisor.Order.VALUE;
		Runnable redraw = () ->
		{
		};
	}

	static void show(JPanel content, List<Run> runs, Stats stats, Model model)
	{
		String wanted = model.chosen == null ? Setups.AUTO : model.chosen;
		Setups.Setup setup = model.setups.stream().filter(s -> s.getName().equals(wanted)).findFirst().orElse(null);
		List<Run.GearItem> items = Setups.priced(setup == null ? model.state.getGear() : setup.getItems(), model.prices);
		chooser(content, model, setup);
		Fees.Estimate fee = Fees.of(items, model.prices.protectItem());
		content.add(Ui.tiles(
			Ui.tile(items.isEmpty() ? "-" : brief(fee.getValue()), "Value", TrackerPanel.GOLD),
			Ui.tip(Ui.tile(items.isEmpty() ? "-" : brief(fee.fee()), "Death fee", TrackerPanel.DEATH),
				"Estimate. With Protect Item " + TrackerPanel.gp(Fees.of(items, true).fee()) + ", without "
					+ TrackerPanel.gp(Fees.of(items, false).fee())),
			Ui.tip(Ui.tile(model.state.getCash() < 0 ? "?" : brief(model.state.getCash()), "Cash", TrackerPanel.GOLD),
				"Coins and platinum tokens in your bank, read when you open it")));
		if (items.isEmpty())
		{
			content.add(Ui.title("No gear yet", "Log in wearing your Colosseum gear and open your bank once."));
			content.add(TrackerPanel.line("Wear your gear to start", "", Ui.MUTED));
		}
		else
		{
			death(content, fee);
			suggested(content, model, setup);
			ladder(content, model, setup, stats);
		}
		paid(content, stats);
		changes(content, runs);
	}

	private static void chooser(JPanel content, Model model, Setups.Setup setup)
	{
		List<String> names = new ArrayList<>(List.of(CARRIED));
		model.setups.forEach(s -> names.add(s.getName()));
		JComboBox<String> box = new JComboBox<>(names.toArray(new String[0]));
		box.setSelectedItem(setup == null ? CARRIED : setup.getName());
		box.setFont(FontManager.getRunescapeSmallFont());
		box.addActionListener(e ->
		{
			model.chosen = (String) box.getSelectedItem();
			model.redraw.run();
		});
		List<javax.swing.JComponent> buttons = new ArrayList<>();
		buttons.add(Ui.mini("Save", Color.WHITE, "Save what you carry now as a setup", () ->
		{
			String name = ask(content, "Save what you carry now under which name?", setup == null ? "" : setup.getName());
			if (name != null && !name.equals(CARRIED) && model.actions != null)
			{
				model.chosen = name;
				model.actions.saveCarried(name);
			}
		}));
		buttons.add(Ui.mini("Prices", Color.WHITE, "Look prices up again", () ->
		{
			if (model.actions != null)
			{
				model.actions.reprice();
			}
		}));
		if (setup != null)
		{
			buttons.add(Ui.mini("Rename", Color.WHITE, "Rename this setup", () ->
			{
				String name = ask(content, "New name", setup.getName());
				if (name != null && !name.equals(CARRIED) && model.setups.stream().noneMatch(s -> s.getName().equals(name)))
				{
					setup.setName(name);
					model.chosen = name;
					keep(model);
				}
			}));
			buttons.add(Ui.mini("Delete", TrackerPanel.DEATH, "Delete this setup", () ->
			{
				if (JOptionPane.showConfirmDialog(content, "Delete the setup \"" + setup.getName() + "\"?", "Colosseum Tracker",
					JOptionPane.YES_NO_OPTION) == JOptionPane.YES_OPTION)
				{
					model.setups.remove(setup);
					model.chosen = CARRIED;
					keep(model);
				}
			}));
		}
		JPanel top = new JPanel(new BorderLayout(0, 2));
		top.setOpaque(false);
		top.setBorder(BorderFactory.createEmptyBorder(0, 0, 6, 0));
		top.add(box, BorderLayout.NORTH);
		top.add(Ui.across(buttons.toArray(new javax.swing.JComponent[0])), BorderLayout.CENTER);
		content.add(Ui.loose(top));
	}

	private static void death(JPanel content, Fees.Estimate fee)
	{
		content.add(Ui.title("On death", "Kept items come first, in green; the others show their fee. The total is capped at "
			+ TrackerPanel.gp(Fees.CAP) + " (before the cap: " + TrackerPanel.gp(fee.getUncapped())
			+ "). Items without a price count as nothing."));
		List<Ui.Cell> cells = new ArrayList<>();
		// kept items come first, each group still most valuable first (the sort is stable)
		List<Fees.Line> ordered = new ArrayList<>(fee.getLines());
		ordered.sort((a, b) -> Boolean.compare(b.isKept(), a.isKept()));
		for (Fees.Line line : ordered)
		{
			if (line.getItem().getValue() >= SHOWN_FROM)
			{
				cells.add(new Ui.Cell(line.getItem().getName(), line.isKept() ? "kept" : brief(line.getFee()),
					line.isKept() ? TrackerPanel.KILL : TrackerPanel.DEATH,
					line.getItem().getName() + ": " + TrackerPanel.gp(line.getItem().getValue())));
			}
		}
		content.add(Ui.grid(cells, 5));
	}

	private static void suggested(JPanel content, Model model, Setups.Setup setup)
	{
		if (model.catalog == null)
		{
			return;
		}
		Extras.State me = model.state;
		content.add(Ui.title("Upgrades", "Ranked by damage only, not defence or healing. Levels " + me.getAttack() + "/"
			+ me.getStrength() + "/" + me.getRanged() + ". Waves: ranging potion and Rigour. Sol: super combat and Piety,"
			+ " no special attacks. A step marked \"+ 2 more\" is bought together, such as a crossbow and its bolts; hover it for the list."));
		content.add(Ui.across(
			Ui.tab("Waves", model.track == Advisor.Track.WAVES, () -> pick(model, Advisor.Track.WAVES, model.order)),
			Ui.tab("Sol", model.track == Advisor.Track.SOL, () -> pick(model, Advisor.Track.SOL, model.order))));
		content.add(Ui.across(
			Ui.tab("Value", model.order == Advisor.Order.VALUE, () -> pick(model, model.track, Advisor.Order.VALUE)),
			Ui.tab("Gain", model.order == Advisor.Order.GAIN, () -> pick(model, model.track, Advisor.Order.GAIN))));
		Advisor.Advice advice = Advisor.of(setup == null ? me.getGear() : setup.getItems(), model.track, model.order,
			new Dps.Levels(me.getAttack(), me.getStrength(), me.getRanged(), me.getDefence()), model.catalog);
		if (advice.getProblem() != null)
		{
			content.add(Ui.tip(TrackerPanel.line("Can't rank this setup  (?)", "", Ui.MUTED), advice.getProblem()));
			return;
		}
		Dps.Piece weapon = advice.getLoadout().get(Dps.Slot.WEAPON);
		content.add(Ui.stat("DPS", String.format(Locale.ENGLISH, "%.2f", advice.getDps()), TrackerPanel.GOLD,
			"With " + weapon.getName() + " and the best of what is in this setup"));
		if (advice.getSteps().isEmpty())
		{
			content.add(TrackerPanel.line("Nothing better in the list", "", Ui.MUTED));
		}
		long cash = me.getCash();
		for (Advisor.Suggestion step : advice.getSteps())
		{
			boolean covered = cash >= 0 && step.getTotal() <= cash;
			String first = step.getBuy().get(0);
			String name = first + (step.getBuy().size() > 1 ? " + " + (step.getBuy().size() - 1) + " more" : "");
			String help = "<html>" + String.join(" + ", step.getBuy())
				+ (step.getReplaces().isEmpty() ? "" : "<br>for " + String.join(", ", step.getReplaces()))
				+ "<br>Net cost " + TrackerPanel.gp(step.getCost()) + ", " + TrackerPanel.gp(step.getTotal()) + " with the steps above"
				+ "<br>Death fee after " + TrackerPanel.gp(step.getFeeAfter())
				+ (step.getNote() == null ? "" : "<br>" + step.getNote()) + "</html>";
			content.add(Ui.row(first, name,
				String.format(Locale.ENGLISH, "+%.1f%%  %s", step.getGain(), brief(step.getCost())),
				covered ? TrackerPanel.KILL : Ui.MUTED,
				setup == null ? null : Ui.strip(Ui.mini("+", Ui.ACCENT, "Add to my ladder", () -> adopt(model, setup, step))), help));
			content.add(Ui.saving(cash, step.getCost()));
		}
	}

	private static void pick(Model model, Advisor.Track track, Advisor.Order order)
	{
		model.track = track;
		model.order = order;
		model.redraw.run();
	}

	static void adopt(Model model, Setups.Setup setup, Advisor.Suggestion step)
	{
		for (int i = 0; i < step.getBuy().size(); i++)
		{
			Setups.Upgrade upgrade = new Setups.Upgrade();
			upgrade.setItem(step.getBuy().get(i));
			upgrade.setReplaces(i < step.getReplaces().size() ? step.getReplaces().get(i) : null);
			setup.getUpgrades().add(upgrade);
		}
		keep(model);
	}

	private static void ladder(JPanel content, Model model, Setups.Setup setup, Stats stats)
	{
		if (setup == null)
		{
			return;
		}
		content.add(Ui.title("My ladder", "What you plan to buy, in order. Cost is the price less what the replaced item"
			+ " sells for after tax; green when your cash covers it. Hours use your profit per hour."));
		long cash = model.state.getCash();
		List<Setups.Step> steps = Setups.ladder(setup, model.prices);
		if (steps.size() > 1)
		{
			content.add(TrackerPanel.line("Whole ladder", brief(steps.get(steps.size() - 1).getTotal()), TrackerPanel.GOLD));
			content.add(Ui.saving(cash, steps.get(steps.size() - 1).getTotal()));
		}
		for (int i = 0; i < steps.size(); i++)
		{
			Setups.Step step = steps.get(i);
			int index = i;
			boolean covered = cash >= 0 && step.getTotal() <= cash;
			String item = step.getUpgrade().getItem();
			String replaces = step.getUpgrade().getReplaces();
			String help = "<html>" + item + (replaces == null ? "" : " for " + replaces)
				+ "<br>Total to here " + TrackerPanel.gp(step.getTotal()) + "<br>Death fee after "
				+ TrackerPanel.gp(step.getFeeAfter())
				+ "</html>";
			content.add(Ui.row(item, item,
				(step.getPrice() == 0 ? "no price" : brief(step.getNet()))
					+ (covered ? "  ready" : wait(step.getTotal() - Math.max(0, cash), stats)),
				covered ? TrackerPanel.KILL : Ui.MUTED,
				Ui.strip(Ui.mini("^", index == 0 ? Ui.MUTED : Color.WHITE, "Move up", () -> move(model, setup, index, -1)),
					Ui.mini("x", TrackerPanel.DEATH, "Remove", () ->
					{
						setup.getUpgrades().remove(index);
						keep(model);
					})), help));
			content.add(Ui.saving(cash, step.getTotal()));
		}
		content.add(Ui.across(Ui.button("+ Add item", Color.WHITE, () -> add(content, model, setup))));
	}

	private static String wait(long missing, Stats stats)
	{
		long hourly = stats.profitPerHour();
		return hourly <= 0 ? "" : "  ~" + Math.max(1, Math.round((double) missing / hourly)) + "h";
	}

	private static void move(Model model, Setups.Setup setup, int index, int by)
	{
		int to = index + by;
		if (to >= 0 && to < setup.getUpgrades().size())
		{
			setup.getUpgrades().add(to, setup.getUpgrades().remove(index));
			keep(model);
		}
	}

	private static void add(JPanel content, Model model, Setups.Setup setup)
	{
		String text = ask(content, "Item to buy (part of its name)", "");
		if (text == null || model.actions == null)
		{
			return;
		}
		List<String> found = model.actions.search(text);
		if (found.isEmpty())
		{
			JOptionPane.showMessageDialog(content, "No tradeable item matches \"" + text + "\".", "Colosseum Tracker",
				JOptionPane.INFORMATION_MESSAGE);
			return;
		}
		String item = choose(content, "Which item?", found.subList(0, Math.min(RESULTS, found.size())));
		if (item == null)
		{
			return;
		}
		List<String> worn = new ArrayList<>(List.of(NOTHING));
		setup.getItems().forEach(i -> worn.add(i.getName()));
		// what earlier steps buy can be replaced too
		setup.getUpgrades().forEach(u -> worn.add(u.getItem()));
		String replaced = choose(content, "What does it replace (and you would sell)?", worn);
		if (replaced == null)
		{
			return;
		}
		Setups.Upgrade upgrade = new Setups.Upgrade();
		upgrade.setItem(item);
		upgrade.setReplaces(replaced.equals(NOTHING) ? null : replaced);
		setup.getUpgrades().add(upgrade);
		keep(model);
	}

	private static String ask(JPanel parent, String question, String start)
	{
		Object answer = JOptionPane.showInputDialog(parent, question, "Colosseum Tracker", JOptionPane.PLAIN_MESSAGE, null,
			null, start);
		return answer == null || answer.toString().trim().isEmpty() ? null : answer.toString().trim();
	}

	private static String choose(JPanel parent, String question, List<String> options)
	{
		return (String) JOptionPane.showInputDialog(parent, question, "Colosseum Tracker", JOptionPane.PLAIN_MESSAGE, null,
			options.toArray(), options.get(0));
	}

	static void keep(Model model)
	{
		if (model.actions != null)
		{
			model.actions.keep(model.setups);
		}
		model.redraw.run();
	}

	private static void paid(JPanel content, Stats stats)
	{
		if (stats.setups.isEmpty())
		{
			return;
		}
		content.add(Ui.title("Fees paid", "Death fees actually charged, by the armour you wore."));
		content.add(TrackerPanel.columns(ColorScheme.LIGHT_GRAY_COLOR, "Armour", "Deaths", "Each", "Total"));
		stats.setups.forEach((name, spent) -> content.add(TrackerPanel.columns(Color.WHITE, name,
			String.valueOf(spent.runs), TrackerPanel.gp(spent.average()), TrackerPanel.gp(spent.profit))));
	}

	private static void changes(JPanel content, List<Run> runs)
	{
		List<GearChanges.Change> changes = GearChanges.of(runs);
		if (changes.isEmpty())
		{
			return;
		}
		content.add(Ui.title("Changes", "Gear changes and your notes, with Sol kills and median kill time in the up to "
			+ GearChanges.COMPARED + " runs before and after. Hover one to read it all."));
		for (GearChanges.Change change : changes.subList(0, Math.min(CHANGES_SHOWN, changes.size())))
		{
			String day = DAY.format(Instant.ofEpochMilli(change.getWhen()).atZone(ZoneId.systemDefault()));
			String what = change.getWhat().length() > 24 ? change.getWhat().substring(0, 22) + "..." : change.getWhat();
			JPanel entry = new JPanel(new java.awt.GridLayout(2, 1));
			entry.setOpaque(false);
			entry.setBorder(BorderFactory.createEmptyBorder(1, 0, 5, 0));
			entry.add(TrackerPanel.line(day, what, Color.WHITE));
			entry.add(TrackerPanel.line(side(change.getBefore()), "now " + side(change.getAfter()), Ui.MUTED));
			content.add(Ui.tip(entry, "<html><body style='width:220px'>" + change.getWhat() + "</body></html>"));
		}
	}

	private static String side(GearChanges.Side side)
	{
		return side.getKills() + "/" + side.getRuns()
			+ (side.getKillTime() > 0 ? "  " + TrackerPanel.clock(side.getKillTime()).replaceAll("\\.\\d$", "") : "");
	}

	/** An amount short enough for a tile. */
	private static String brief(long value)
	{
		if (value < 0)
		{
			return "+" + brief(-value) + " back";
		}
		if (value >= 1_000_000_000)
		{
			return String.format(Locale.ENGLISH, "%.2fB", value / 1_000_000_000.0);
		}
		if (value >= 1_000_000)
		{
			return String.format(Locale.ENGLISH, "%.1fM", value / 1_000_000.0);
		}
		return value >= 1_000 ? value / 1_000 + "k" : String.valueOf(value);
	}
}
