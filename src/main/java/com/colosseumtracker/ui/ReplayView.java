package com.colosseumtracker.ui;

import com.colosseumtracker.LosTool;
import com.colosseumtracker.Replay;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GridLayout;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.ArrayList;
import java.util.List;
import javax.swing.BorderFactory;
import javax.swing.BoxLayout;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JSlider;
import javax.swing.Timer;
import net.runelite.api.gameval.NpcID;
import net.runelite.client.ui.ColorScheme;
import net.runelite.client.ui.FontManager;
import net.runelite.client.util.LinkBrowser;

/** Plays back one wave top down, with a timeline of what was done on each tick. */
class ReplayView extends JPanel
{
	private static final int TILES = 34;
	private static final int TILE = 6;
	private static final int SPAN = TILES * TILE;
	private static final int TICK_MS = 600;
	private static final int EVENT_LINES = 4;
	/** Enemy attacks, your attacks and damage taken each have a row of the timeline. */
	private static final int ROW = 11;
	private static final int[][] PILLARS = {{8, 10}, {23, 10}, {8, 25}, {23, 25}};
	private static final Color MAGE = new Color(0x5B8DEF);
	private static final Color RANGE = new Color(0x6FCF6F);
	private static final Color MELEE = new Color(0xE0625A);
	private static final Color OTHER = new Color(0xAAAAAA);
	private static final Color[] OVERHEADS = {null, MAGE, RANGE, MELEE};
	private static final String[] OVERHEAD_NAMES = {"none", "magic", "range", "melee"};
	private static final String[] BOOSTS = {"", "Piety", "Rigour", "Augury"};
	private static final Color[] MARKS = {new Color(0x90E0B84C, true), new Color(0x60FFFFFF, true),
		new Color(0xC0FF5050, true), new Color(0x80B09060, true)};

	private final Replay replay;
	private final JSlider slider;
	private final JLabel status = Ui.label("", Color.WHITE);
	private final JLabel prayers = Ui.label("", ColorScheme.LIGHT_GRAY_COLOR);
	private final JLabel[] happened = new JLabel[EVENT_LINES];
	private final Timer timer;

	/** @param death true for the wave you died on, which opens just before the end */
	ReplayView(Replay replay, boolean death)
	{
		this.replay = replay;
		int last = Math.max(0, replay.getFrames().size() - 1);
		slider = new JSlider(0, last, death ? Math.max(0, last - 20) : 0);
		slider.setOpaque(false);
		slider.setPreferredSize(new Dimension(SPAN, 20));
		setOpaque(false);
		setLayout(new BorderLayout());
		JPanel stack = new JPanel();
		stack.setOpaque(false);
		stack.setLayout(new BoxLayout(stack, BoxLayout.Y_AXIS));
		setBorder(BorderFactory.createEmptyBorder(4, 0, 6, 0));
		JPanel arena = canvas(SPAN, this::arena);
		JPanel timeline = canvas(3 * ROW + 2, this::timeline);
		timeline.setToolTipText("<html>Top: enemy attacks (red cap: prayed wrong)<br>"
			+ "Middle: your attacks<br>Bottom: damage you took<br>Click to jump there</html>");
		timeline.addMouseListener(new MouseAdapter()
		{
			@Override
			public void mousePressed(MouseEvent e)
			{
				int left = (timeline.getWidth() - SPAN) / 2;
				slider.setValue(Math.round((float) (e.getX() - left) / SPAN * slider.getMaximum()));
			}
		});
		timer = new Timer(TICK_MS, e ->
		{
			if (slider.getValue() >= slider.getMaximum())
			{
				((Timer) e.getSource()).stop();
			}
			else
			{
				slider.setValue(slider.getValue() + 1);
			}
		});
		slider.addChangeListener(e ->
		{
			describe();
			arena.repaint();
			timeline.repaint();
		});
		stack.add(arena);
		stack.add(timeline);
		stack.add(slider);
		stack.add(Ui.across(
			Ui.mini("<", Color.WHITE, "One tick back", () -> slider.setValue(slider.getValue() - 1)),
			Ui.mini("Play", Ui.ACCENT, "Play or pause", this::play),
			Ui.mini(">", Color.WHITE, "One tick on", () -> slider.setValue(slider.getValue() + 1)),
			Ui.mini("LoS", Ui.ACCENT, "Open this moment in the line of sight tool, on los.colosim.com", this::los)));
		JPanel text = new JPanel(new GridLayout(0, 1));
		text.setOpaque(false);
		text.add(status);
		text.add(prayers);
		for (int i = 0; i < EVENT_LINES; i++)
		{
			happened[i] = Ui.label(" ", Color.WHITE);
			text.add(happened[i]);
		}
		stack.add(text);
		// every part must be aligned alike, or the box shifts some of them sideways
		for (java.awt.Component part : stack.getComponents())
		{
			((javax.swing.JComponent) part).setAlignmentX(LEFT_ALIGNMENT);
		}
		add(stack, BorderLayout.NORTH);
		describe();
	}

	void seek(int tick)
	{
		slider.setValue(tick);
	}

	private interface Painter
	{
		void paint(Graphics2D g);
	}

	/** A panel drawn in the middle of whatever width it is given. */
	private static JPanel canvas(int height, Painter painter)
	{
		JPanel panel = new JPanel()
		{
			@Override
			protected void paintComponent(Graphics graphics)
			{
				super.paintComponent(graphics);
				Graphics2D g = (Graphics2D) graphics.create();
				g.translate(Math.max(0, (getWidth() - SPAN) / 2), 0);
				painter.paint(g);
				g.dispose();
			}
		};
		panel.setOpaque(false);
		panel.setPreferredSize(new Dimension(SPAN, height));
		return panel;
	}

	@Override
	public void removeNotify()
	{
		timer.stop();
		super.removeNotify();
	}

	private void play()
	{
		if (timer.isRunning())
		{
			timer.stop();
			return;
		}
		if (slider.getValue() >= slider.getMaximum())
		{
			slider.setValue(0);
		}
		timer.start();
	}

	private void los()
	{
		Replay.Frame f = frame();
		String url = f == null ? null : LosTool.link(f.getMe()[0], f.getMe()[1], f.getNpcs(), slider.getValue() == 0);
		if (url != null)
		{
			LinkBrowser.browse(url);
		}
	}

	private Replay.Frame frame()
	{
		return replay.getFrames().isEmpty() ? null : replay.getFrames().get(slider.getValue());
	}

	private void describe()
	{
		Replay.Frame f = frame();
		if (f == null)
		{
			status.setText("empty");
			return;
		}
		int[] me = f.getMe();
		status.setText(String.format("%.0fs   HP %d%s", slider.getValue() * 0.6, me[2],
			me.length > 3 ? "   Prayer " + me[3] : ""));
		prayers.setText(me.length > 5 ? "Overhead " + OVERHEAD_NAMES[me[4]] + (me[5] > 0 ? "  +  " + BOOSTS[me[5]] : "")
			: " ");
		List<Replay.Event> now = new ArrayList<>();
		for (Replay.Event event : replay.events())
		{
			if (event.getT() == slider.getValue())
			{
				now.add(event);
			}
		}
		for (int i = 0; i < EVENT_LINES; i++)
		{
			Replay.Event e = i < now.size() ? now.get(i) : null;
			happened[i].setText(e == null ? " " : text(e));
			happened[i].setForeground(e == null ? Color.WHITE : colour(e));
			happened[i].setToolTipText(e == null ? null : text(e));
		}
	}

	private static String text(Replay.Event e)
	{
		if (Replay.HIT.equals(e.getKind()))
		{
			return "You took " + e.getValue();
		}
		if (Replay.DIED.equals(e.getKind()))
		{
			return e.getText() + " died";
		}
		if (Replay.ENEMY.equals(e.getKind()) && e.getStyle() != null)
		{
			return e.getText() + " (" + e.getStyle() + (e.isWrong() ? ", off prayer)" : ")");
		}
		return e.getText();
	}

	private static Color colour(Replay.Event e)
	{
		if (Replay.HIT.equals(e.getKind()) || e.isWrong())
		{
			return TrackerPanel.DEATH;
		}
		if (Replay.ENEMY.equals(e.getKind()))
		{
			return style(e.getStyle());
		}
		return Replay.SOL.equals(e.getKind()) ? TrackerPanel.GOLD
			: Replay.DIED.equals(e.getKind()) ? ColorScheme.LIGHT_GRAY_COLOR : Color.WHITE;
	}

	private static Color style(String style)
	{
		return "mage".equals(style) ? MAGE : "range".equals(style) ? RANGE : "melee".equals(style) ? MELEE : OTHER;
	}

	private void timeline(Graphics2D g)
	{
		g.setColor(ColorScheme.DARKER_GRAY_COLOR);
		g.fillRect(0, 0, SPAN, 3 * ROW + 2);
		float step = (float) (SPAN - 2) / Math.max(1, slider.getMaximum());
		int wide = Math.max(1, (int) step);
		for (Replay.Event e : replay.events())
		{
			int x = (int) (e.getT() * step);
			if (Replay.ENEMY.equals(e.getKind()))
			{
				g.setColor(style(e.getStyle()));
				g.fillRect(x, 3, wide, ROW - 4);
				if (e.isWrong())
				{
					g.setColor(Color.RED);
					g.fillRect(x, 0, Math.max(2, wide), 3);
				}
			}
			else if (Replay.YOU.equals(e.getKind()))
			{
				g.setColor(Color.WHITE);
				g.fillRect(x, ROW + 2, wide, ROW - 3);
			}
			else if (Replay.HIT.equals(e.getKind()))
			{
				int tall = Math.min(ROW - 1, 2 + e.getValue() / 5);
				g.setColor(TrackerPanel.DEATH);
				g.fillRect(x, 3 * ROW + 1 - tall, Math.max(2, wide), tall);
			}
		}
		g.setColor(Ui.ACCENT);
		g.fillRect((int) (slider.getValue() * step), 0, 1, 3 * ROW + 2);
	}

	private void arena(Graphics2D g)
	{
		g.setColor(new Color(0x3A3428));
		g.fillRect(0, 0, SPAN, SPAN);
		g.setColor(ColorScheme.DARKER_GRAY_COLOR);
		for (int[] p : PILLARS)
		{
			// a pillar's tile is its south-west one: it reaches two rows north
			g.fillRect(p[0] * TILE, (p[1] - 2) * TILE, 3 * TILE, 3 * TILE);
		}
		Replay.Frame f = frame();
		if (f == null)
		{
			return;
		}
		if (f.getMarks() != null)
		{
			for (int[] mark : f.getMarks())
			{
				g.setColor(MARKS[mark[0]]);
				g.fillRect(mark[1] * TILE, mark[2] * TILE, TILE, TILE);
			}
		}
		g.setFont(FontManager.getRunescapeSmallFont());
		for (int[] npc : f.getNpcs())
		{
			int size = size(npc[0]);
			int x = npc[1] * TILE;
			int y = (npc[2] - size + 1) * TILE;
			g.setColor(colour(npc[0]));
			g.fillRect(x, y, size * TILE - 1, size * TILE - 1);
			g.setColor(Color.BLACK);
			g.drawString(letter(npc[0]), x + 1, y + size * TILE - 1);
			if (npc.length > 3 && npc[3] >= 0 && npc[3] < 100)
			{
				g.fillRect(x, y - 3, size * TILE - 1, 2);
				g.setColor(TrackerPanel.KILL);
				g.fillRect(x, y - 3, (size * TILE - 1) * npc[3] / 100, 2);
			}
		}
		int[] me = f.getMe();
		g.setColor(Color.WHITE);
		g.fillOval(me[0] * TILE, me[1] * TILE, TILE, TILE);
		if (me.length > 4 && OVERHEADS[me[4]] != null)
		{
			g.setColor(OVERHEADS[me[4]]);
			g.drawOval(me[0] * TILE - 2, me[1] * TILE - 2, TILE + 3, TILE + 3);
		}
	}

	private static int size(int id)
	{
		switch (id)
		{
			case NpcID.COLOSSEUM_JAGUAR_WARRIOR:
				return 2;
			case NpcID.COLOSSEUM_MINOTAUR:
			case NpcID.COLOSSEUM_MINOTAUR_ROUTEFIND:
			case NpcID.COLOSSEUM_JAVELIN_COLOSSUS:
			case NpcID.COLOSSEUM_MANTICORE:
			case NpcID.COLOSSEUM_SHOCKWAVE_COLOSSUS:
				return 3;
			case NpcID.COLOSSEUM_SOL_P1:
				return 5;
			default:
				return 1;
		}
	}

	private static String letter(int id)
	{
		switch (id)
		{
			case NpcID.COLOSSEUM_JAGUAR_WARRIOR:
				return "Jg";
			case NpcID.COLOSSEUM_STANDARD_MAGER:
				return "S";
			case NpcID.COLOSSEUM_MINOTAUR:
			case NpcID.COLOSSEUM_MINOTAUR_ROUTEFIND:
				return "Mn";
			case NpcID.COLOSSEUM_WARBANDER_RANGED_FEMALE:
				return "r";
			case NpcID.COLOSSEUM_WARBANDER_MAGE_MALE:
				return "m";
			case NpcID.COLOSSEUM_WARBANDER_MELEE_MALE:
				return "b";
			case NpcID.COLOSSEUM_JAVELIN_COLOSSUS:
				return "Jv";
			case NpcID.COLOSSEUM_MANTICORE:
				return "Mt";
			case NpcID.COLOSSEUM_SHOCKWAVE_COLOSSUS:
				return "Sw";
			case NpcID.COLOSSEUM_SOL_P1:
				return "Sol";
			default:
				return "";
		}
	}

	private static Color colour(int id)
	{
		switch (id)
		{
			case NpcID.COLOSSEUM_STANDARD_MAGER:
			case NpcID.COLOSSEUM_WARBANDER_MAGE_MALE:
			case NpcID.COLOSSEUM_SHOCKWAVE_COLOSSUS:
				return MAGE;
			case NpcID.COLOSSEUM_WARBANDER_RANGED_FEMALE:
			case NpcID.COLOSSEUM_JAVELIN_COLOSSUS:
				return RANGE;
			case NpcID.COLOSSEUM_JAGUAR_WARRIOR:
			case NpcID.COLOSSEUM_MINOTAUR:
			case NpcID.COLOSSEUM_MINOTAUR_ROUTEFIND:
			case NpcID.COLOSSEUM_WARBANDER_MELEE_MALE:
				return MELEE;
			case NpcID.COLOSSEUM_MANTICORE:
				return new Color(0xE08A3C);
			case NpcID.COLOSSEUM_SOL_P1:
				return new Color(0xE0B84C);
			default:
				return OTHER;
		}
	}
}
