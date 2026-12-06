package com.colosseumtracker.ui;

import com.colosseumtracker.PillarStacks;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import javax.swing.JPanel;
import net.runelite.client.ui.FontManager;
import net.runelite.client.util.LinkBrowser;

/** The pillar stacks, drawn top down in the same colours throughout: when each enemy sees you, and your steps. */
class StackView extends JPanel
{
	private static final int TILE = 12;
	private static final int LEFT = 4;
	private static final int TOP = 5;
	private static final int ACROSS = 16;
	private static final Color SAND = new Color(0x3A3428);
	private static final Color GRID = new Color(255, 255, 255, 14);
	private static final Color STONE = new Color(0x8A8172);
	private static final Color STONE_LIGHT = new Color(0xA79D8B);
	private static final Color STONE_DARK = new Color(0x5C554A);
	/** Never seen on this route, then first, second and third. */
	private static final Color[] ORDER = {new Color(0x6B6B6B), new Color(0xE0B84C), new Color(0x9B6FE0), new Color(0x45B5AA)};
	private static final Color STEP = new Color(0xE0625A);

	private final PillarStacks.Stack stack;
	private final int rows;

	static void show(JPanel content)
	{
		for (PillarStacks.Stack stack : PillarStacks.ALL)
		{
			content.add(Ui.title(stack.getName(), "<html>Stand on A until they are stuck, then walk the letters.<br>"
				+ "Gold sees you first, purple second, teal third; grey stays blind.</html>"));
			content.add(new StackView(stack));
			content.add(Ui.across(Ui.mini("Try it in the LoS tool", Ui.ACCENT, "Opens los.colosim.com in your browser",
				() -> LinkBrowser.browse(stack.link()))));
		}
	}

	private StackView(PillarStacks.Stack stack)
	{
		this.stack = stack;
		int bottom = PillarStacks.PILLAR_Y;
		for (int[] at : stack.getEnemies())
		{
			bottom = Math.max(bottom, at[1]);
		}
		rows = bottom - TOP + 2;
		setOpaque(false);
		setPreferredSize(new Dimension(ACROSS * TILE, rows * TILE + 4));
	}

	@Override
	protected void paintComponent(Graphics graphics)
	{
		super.paintComponent(graphics);
		Graphics2D g = (Graphics2D) graphics.create();
		g.translate(Math.max(0, (getWidth() - ACROSS * TILE) / 2), 2);
		g.setColor(SAND);
		g.fillRoundRect(0, 0, ACROSS * TILE, rows * TILE, 8, 8);
		g.setColor(GRID);
		for (int x = 1; x < ACROSS; x++)
		{
			g.drawLine(x * TILE, 0, x * TILE, rows * TILE);
		}
		for (int y = 1; y < rows; y++)
		{
			g.drawLine(0, y * TILE, ACROSS * TILE, y * TILE);
		}
		g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
		pillar(g, left(PillarStacks.PILLAR_X), top(PillarStacks.PILLAR_Y - 2));
		g.setFont(FontManager.getRunescapeBoldFont());
		for (int i = 0; i < stack.getEnemies().length; i++)
		{
			int[] at = stack.getEnemies()[i];
			int order = stack.getOrder()[i];
			Color colour = ORDER[order];
			int x = left(at[0]);
			int y = top(at[1] - 2);
			g.setColor(new Color(colour.getRed(), colour.getGreen(), colour.getBlue(), 70));
			g.fillRoundRect(x + 1, y + 1, 3 * TILE - 2, 3 * TILE - 2, 8, 8);
			g.setColor(colour);
			g.setStroke(new BasicStroke(1.5f));
			g.drawRoundRect(x + 1, y + 1, 3 * TILE - 2, 3 * TILE - 2, 8, 8);
			g.fillOval(x + 3 * TILE / 2 - 9, y + 3 * TILE / 2 - 9, 18, 18);
			g.setColor(Color.BLACK);
			middle(g, order == 0 ? "-" : String.valueOf(order), x + 3 * TILE / 2, y + 3 * TILE / 2);
		}
		steps(g);
		g.dispose();
	}

	private void steps(Graphics2D g)
	{
		int[][] route = stack.getRoute();
		g.setColor(new Color(255, 255, 255, 150));
		g.setStroke(new BasicStroke(1.5f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND, 1, new float[]{2, 3}, 0));
		for (int i = 1; i < route.length; i++)
		{
			g.drawLine(centre(route[i - 1])[0], centre(route[i - 1])[1], centre(route[i])[0], centre(route[i])[1]);
		}
		g.setFont(FontManager.getRunescapeSmallFont());
		for (int i = 0; i < route.length; i++)
		{
			int x = left(route[i][0]);
			int y = top(route[i][1]);
			g.setColor(STEP);
			g.fillRoundRect(x, y, TILE, TILE, 4, 4);
			g.setColor(Color.WHITE);
			middle(g, String.valueOf((char) ('A' + i)), x + TILE / 2, y + TILE / 2);
		}
	}

	private static void pillar(Graphics2D g, int x, int y)
	{
		int size = 3 * TILE;
		g.setColor(STONE_DARK);
		g.fillRoundRect(x, y, size, size, 6, 6);
		g.setColor(STONE);
		g.fillRoundRect(x + 2, y + 2, size - 5, size - 5, 5, 5);
		g.setColor(STONE_LIGHT);
		g.fillOval(x + 7, y + 7, size - 15, size - 15);
		g.setColor(STONE_DARK);
		g.setFont(FontManager.getRunescapeSmallFont());
		middle(g, "NW", x + size / 2, y + size / 2);
	}

	private static void middle(Graphics2D g, String text, int x, int y)
	{
		FontMetrics metrics = g.getFontMetrics();
		g.drawString(text, x - metrics.stringWidth(text) / 2, y + metrics.getAscent() / 2 - 1);
	}

	private static int left(int x)
	{
		return (x - LEFT) * TILE;
	}

	private static int top(int y)
	{
		return (y - TOP) * TILE;
	}

	private static int[] centre(int[] tile)
	{
		return new int[]{left(tile[0]) + TILE / 2, top(tile[1]) + TILE / 2};
	}
}
