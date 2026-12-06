package com.colosseumtracker.ui;

import com.colosseumtracker.Stats;
import java.awt.GridLayout;
import java.util.Locale;
import javax.swing.BorderFactory;
import javax.swing.JPanel;
import net.runelite.client.ui.ColorScheme;

/** The Spawns tab: how finished waves went by their make-up, and attacks prayed correctly. */
class SpawnView
{
	private static final int MIN_WAVES = 20;

	/** Opens the stack diagrams or the results. */
	static void pick(boolean wanted, Runnable redraw)
	{
		stacks = wanted;
		redraw.run();
	}

	private static boolean stacks;

	static void show(JPanel content, Stats stats, Runnable redraw)
	{
		JPanel bar = new JPanel(new GridLayout(1, 2, 2, 0));
		bar.setOpaque(false);
		bar.setBorder(BorderFactory.createEmptyBorder(0, 0, 7, 0));
		bar.add(Ui.tab("Results", !stacks, () -> pick(false, redraw)));
		bar.add(Ui.tab("Pillar stacks", stacks, () -> pick(true, redraw)));
		content.add(Ui.loose(bar));
		if (stacks)
		{
			StackView.show(content);
			return;
		}
		content.add(Ui.title("Death rate by spawn", "Hover a line for waves, average damage and attacks prayed right."
			+ " Grey: under " + MIN_WAVES + " waves."));
		if (stats.tags.isEmpty())
		{
			content.add(TrackerPanel.line("None recorded yet", "", Ui.MUTED));
		}
		double worst = stats.tags.values().stream().filter(g -> g.waves >= MIN_WAVES)
			.mapToDouble(g -> (double) g.deaths / g.waves).max().orElse(1);
		stats.tags.entrySet().stream()
			.sorted((a, b) -> b.getValue().waves - a.getValue().waves)
			.forEach(entry ->
			{
				Stats.Group g = entry.getValue();
				double died = (double) g.deaths / g.waves;
				String help = "<html>" + entry.getKey() + ": " + g.waves + " waves"
					+ (g.damageWaves == 0 ? "" : "<br>Average damage " + Math.round((double) g.damage / g.damageWaves))
					+ (g.attacks == 0 ? "" : "<br>Prayed right " + TrackerPanel.percent((double) g.right / g.attacks, g.attacks))
					+ "</html>";
				String name = entry.getKey().replace("Double south ", "Dbl s. ").replace("manticore", "manti");
				content.add(Ui.tip(Ui.bar(name, 82, died / Math.max(0.01, worst), TrackerPanel.percent(died, g.waves),
					g.waves < MIN_WAVES ? ColorScheme.MEDIUM_GRAY_COLOR : TrackerPanel.DEATH), help));
			});
		content.add(Ui.title("Prayed right", "Attacks a protection prayer can block. Sol's are dodged, so wave 12 is left out."));
		for (int wave = 1; wave < 12; wave++)
		{
			Stats.Group g = stats.prayer[wave];
			double right = g.attacks == 0 ? 0 : (double) g.right / g.attacks;
			content.add(Ui.tip(Ui.bar(String.valueOf(wave), 16, right,
				g.attacks == 0 ? "-" : String.format(Locale.ENGLISH, "%.1f%%", 100 * right), TrackerPanel.KILL),
				g.right + " of " + g.attacks + " attacks"));
		}
	}
}
