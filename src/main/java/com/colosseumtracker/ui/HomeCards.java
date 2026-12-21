package com.colosseumtracker.ui;

import com.colosseumtracker.Advice;
import com.colosseumtracker.Advisor;
import com.colosseumtracker.Dps;
import com.colosseumtracker.Extras;
import com.colosseumtracker.Run;
import com.colosseumtracker.Setups;
import com.colosseumtracker.Stats;
import java.awt.Color;
import java.util.List;
import java.util.Locale;
import javax.swing.JPanel;

/** What the main tab offers without being asked: getting set up, and the next thing to buy. */
class HomeCards
{
	/** Steps a new player still has to take; nothing once they are all done. */
	static void checklist(JPanel content, List<Run> runs, Extras.State state)
	{
		boolean gear = !state.getGear().isEmpty();
		boolean bank = state.getCash() >= 0;
		boolean played = !runs.isEmpty();
		if (gear && bank && played)
		{
			return;
		}
		content.add(Ui.title("Get started", "Everything else is recorded by itself."));
		step(content, gear, "Wear your gear");
		step(content, bank, "Open your bank");
		step(content, played, "Do a run");
	}

	private static void step(JPanel content, boolean done, String text)
	{
		content.add(TrackerPanel.line(text, done ? "done" : "to do", done ? TrackerPanel.KILL : Ui.MUTED));
	}

	/** The weakest spot in your finished runs, with the rest on the Deaths tab; nothing until there are enough runs. */
	static void workOn(JPanel content, List<Run> runs)
	{
		List<Advice.Insight> advice = Advice.of(runs);
		if (advice.isEmpty())
		{
			return;
		}
		Advice.Insight top = advice.get(0);
		content.add(Ui.title("Work on", "The weakest spot in your finished runs. More on the Deaths tab."));
		content.add(Ui.stat(top.getTitle(), top.getValue(), top.isBad() ? TrackerPanel.DEATH : TrackerPanel.KILL, top.getDetail()));
	}

	/** The goal you set, or else the best value upgrade for your gear. */
	static void nextUpgrade(JPanel content, GearView.Model model, Stats stats)
	{
		if (model.catalog == null)
		{
			return;
		}
		Setups.Setup mine = model.setups.stream().filter(s -> s.getName().equals(Setups.AUTO)).findFirst().orElse(null);
		List<Run.GearItem> gear = new java.util.ArrayList<>(mine != null ? mine.getItems() : model.state.getGear());
		// the saved setup is what you took into your last run, so anything bought since still counts
		for (Run.GearItem carried : model.state.getGear())
		{
			if (gear.stream().noneMatch(each -> each.getName().equalsIgnoreCase(carried.getName())))
			{
				gear.add(carried);
			}
		}
		if (gear.isEmpty())
		{
			return;
		}
		if (mine != null && !mine.getUpgrades().isEmpty())
		{
			Setups.Step goal = Setups.ladder(mine, model.prices).get(0);
			String item = goal.getUpgrade().getItem();
			content.add(Ui.title("Goal", "The item you pinned. It clears itself once you own it."));
			card(content, model, stats, item, "death fee " + TrackerPanel.gp(goal.getFeeAfter()), Ui.MUTED, goal.getNet(),
				Ui.mini("x", TrackerPanel.DEATH, "Clear this goal", () ->
				{
					mine.getUpgrades().remove(0);
					GearView.keep(model);
				}), null);
			return;
		}
		Dps.Levels levels = new Dps.Levels(model.state.getAttack(), model.state.getStrength(), model.state.getRanged(),
			model.state.getDefence());
		Advisor.Suggestion best = null;
		Advisor.Track where = null;
		for (Advisor.Track track : Advisor.Track.values())
		{
			Advisor.Advice advice = Advisor.of(gear, track, Advisor.Order.VALUE, levels, model.catalog);
			if (!advice.getSteps().isEmpty())
			{
				Advisor.Suggestion first = advice.getSteps().get(0);
				if (best == null || worth(first) > worth(best))
				{
					best = first;
					where = track;
				}
			}
		}
		if (best == null)
		{
			return;
		}
		Advisor.Suggestion suggestion = best;
		content.add(Ui.title("Next upgrade", "The most damage gained per gp for the gear you take into wave 1, in the waves or"
			+ " on Sol, at current prices. Damage only."));
		String item = suggestion.getBuy().get(0) + (suggestion.getBuy().size() > 1 ? " +" + (suggestion.getBuy().size() - 1) : "");
		card(content, model, stats, suggestion.getBuy().get(0),
			String.format(Locale.ENGLISH, "+%.1f%% %s", suggestion.getGain(), where == Advisor.Track.SOL ? "on Sol" : "waves"),
			TrackerPanel.KILL, suggestion.getCost(),
			mine == null ? null : Ui.mini("Pin", Ui.ACCENT, "Set this as your goal", () -> GearView.adopt(model, mine, suggestion)),
			"<html>" + String.join(" + ", suggestion.getBuy())
				+ (suggestion.getReplaces().isEmpty() ? "" : "<br>for " + String.join(", ", suggestion.getReplaces()))
				+ (suggestion.getNote() == null ? "" : "<br>" + suggestion.getNote()) + "</html>");
		if (item.contains("+"))
		{
			content.add(TrackerPanel.line("bought together with " + (suggestion.getBuy().size() - 1) + " more", "", Ui.MUTED));
		}
	}

	private static double worth(Advisor.Suggestion s)
	{
		return s.getGain() / Math.max(1, s.getCost());
	}

	private static void card(JPanel content, GearView.Model model, Stats stats, String item, String under, Color colour,
		long cost, javax.swing.JComponent action, String help)
	{
		content.add(Ui.row(item, item, under, colour, action == null ? null : Ui.strip(action), help));
		long cash = Math.max(0, model.state.getCash());
		double share = cost <= 0 ? 1 : cash / (double) cost;
		content.add(Ui.tip(Ui.bar(cost <= 0 ? "free" : TrackerPanel.gp(cost), 52, share, Math.min(100, Math.round(share * 100)) + "%",
			TrackerPanel.GOLD), "Net cost, and how much of it your bank cash covers"));
		long hourly = stats.profitPerHour();
		if (share >= 1)
		{
			content.add(TrackerPanel.line("Affordable now", "", TrackerPanel.KILL));
		}
		else if (hourly > 0)
		{
			content.add(TrackerPanel.line("about " + Math.max(1, Math.round((double) (cost - cash) / hourly)) + "h of runs", "",
				Ui.MUTED));
		}
	}
}
