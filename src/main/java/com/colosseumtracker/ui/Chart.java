package com.colosseumtracker.ui;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.Path2D;
import java.util.Arrays;
import java.util.function.DoubleFunction;
import javax.swing.JPanel;
import net.runelite.client.ui.ColorScheme;
import net.runelite.client.ui.FontManager;

/** A small chart for the side panel: optional dots and a line, with the top and bottom values written in. */
class Chart extends JPanel
{
	private static final int HEIGHT = 96;
	private static final int PAD = 4;
	private static final int TEXT = 12;

	private final double[] dots;
	private final double[] line;
	private final Color colour;
	private final DoubleFunction<String> label;

	Chart(double[] dots, double[] line, Color colour, DoubleFunction<String> label)
	{
		this.dots = dots;
		this.line = line;
		this.colour = colour;
		this.label = label;
		setBackground(ColorScheme.DARKER_GRAY_COLOR);
		setPreferredSize(new Dimension(200, HEIGHT));
	}

	@Override
	protected void paintComponent(Graphics graphics)
	{
		super.paintComponent(graphics);
		if (line.length == 0)
		{
			return;
		}
		double[] all = Arrays.copyOf(line, line.length + (dots == null ? 0 : dots.length));
		if (dots != null)
		{
			System.arraycopy(dots, 0, all, line.length, dots.length);
		}
		Arrays.sort(all);
		double low = all[0];
		// with dots, a few very long runs (time away) would flatten the rest: they are drawn on the top edge instead
		double high = dots == null ? all[all.length - 1] : all[(int) ((all.length - 1) * 0.95)];
		double span = high > low ? high - low : 1;
		int width = getWidth() - 2 * PAD;
		int height = getHeight() - 2 * TEXT;
		Graphics2D g = (Graphics2D) graphics.create();
		g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
		if (dots != null)
		{
			g.setColor(ColorScheme.LIGHT_GRAY_COLOR);
			for (int i = 0; i < dots.length; i++)
			{
				g.fillOval((int) x(i, dots.length, width) - 1, (int) y(dots[i], low, span, height) - 1, 3, 3);
			}
		}
		Path2D path = new Path2D.Double();
		for (int i = 0; i < line.length; i++)
		{
			double px = x(i, line.length, width);
			double py = y(line[i], low, span, height);
			if (i == 0)
			{
				path.moveTo(px, py);
			}
			path.lineTo(px, py);
		}
		if (dots == null)
		{
			Path2D area = (Path2D) path.clone();
			area.lineTo(x(line.length - 1, line.length, width), TEXT + height);
			area.lineTo(x(0, line.length, width), TEXT + height);
			area.closePath();
			g.setColor(new Color(colour.getRed(), colour.getGreen(), colour.getBlue(), 45));
			g.fill(area);
		}
		g.setColor(colour);
		g.setStroke(new BasicStroke(1.8f));
		g.draw(path);
		g.setFont(FontManager.getRunescapeSmallFont());
		g.setColor(Color.WHITE);
		FontMetrics metrics = g.getFontMetrics();
		g.drawString(label.apply(high), PAD, TEXT - 2);
		g.drawString(label.apply(low), PAD, getHeight() - 2);
		String now = "now " + label.apply(line[line.length - 1]);
		g.setColor(colour);
		g.drawString(now, getWidth() - PAD - metrics.stringWidth(now), TEXT - 2);
		g.dispose();
	}

	private static double x(int i, int count, int width)
	{
		return PAD + (count < 2 ? width / 2.0 : (double) i * width / (count - 1));
	}

	private static double y(double value, double low, double span, int height)
	{
		return TEXT + height - Math.min(1, (value - low) / span) * height;
	}
}
