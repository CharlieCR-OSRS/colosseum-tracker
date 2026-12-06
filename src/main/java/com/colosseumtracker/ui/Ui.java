package com.colosseumtracker.ui;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.Font;
import lombok.Value;
import java.util.List;
import java.awt.FlowLayout;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GridLayout;
import java.awt.RenderingHints;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.function.BiConsumer;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.SwingConstants;
import net.runelite.client.ui.ColorScheme;
import net.runelite.client.ui.FontManager;

/** The look of the side panel: rounded cards, stat tiles, bars, tabs and buttons. */
class Ui
{
	static final Color CARD = ColorScheme.DARKER_GRAY_COLOR;
	static final Color RAISED = new Color(0x2B2B2B);
	static final Color HOVER = new Color(0x3A3A3A);
	static final Color TRACK = new Color(0x151515);
	static final Color MUTED = new Color(0x9A9A9A);
	static final Color ACCENT = ColorScheme.BRAND_ORANGE;
	private static final int ARC = 10;
	/** Marks a title that starts a new card. */
	private static final String STARTS_CARD = "starts-card";
	/** Marks something that stands on its own, outside any card. */
	private static final String LOOSE = "loose";

	/** Puts an item's picture on a label, where pictures are available. */
	static BiConsumer<JLabel, String> icons = (label, name) ->
	{
	};

	/** A panel with rounded corners. */
	static class Rounded extends JPanel
	{
		private Color fill;
		private Color stripe;

		Rounded(Color fill)
		{
			this.fill = fill;
			setOpaque(false);
		}

		void fill(Color colour)
		{
			fill = colour;
			repaint();
		}

		void stripe(Color colour)
		{
			stripe = colour;
		}

		@Override
		protected void paintComponent(Graphics graphics)
		{
			Graphics2D g = (Graphics2D) graphics.create();
			g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
			if (stripe == null)
			{
				g.setColor(fill);
				g.fillRoundRect(0, 0, getWidth(), getHeight(), ARC, ARC);
			}
			else
			{
				g.setColor(stripe);
				g.fillRoundRect(0, 0, getWidth(), getHeight(), ARC, ARC);
				g.setColor(fill);
				g.fillRoundRect(3, 0, getWidth() - 3, getHeight(), ARC - 4, ARC);
			}
			g.dispose();
			super.paintComponent(graphics);
		}
	}

	static Rounded card(Color fill)
	{
		Rounded card = new Rounded(fill);
		card.setLayout(new BoxLayout(card, BoxLayout.Y_AXIS));
		card.setBorder(BorderFactory.createEmptyBorder(7, 8, 8, 8));
		return card;
	}

	static <T extends JComponent> T loose(T component)
	{
		component.putClientProperty(LOOSE, true);
		return component;
	}

	/**
	 * Lays out a view: every section title and what follows it goes into a card, up to the next title or loose
	 * component.
	 */
	static void group(JPanel content)
	{
		Component[] parts = content.getComponents();
		content.removeAll();
		Rounded card = null;
		for (Component part : parts)
		{
			JComponent c = part instanceof JComponent ? (JComponent) part : null;
			if (c != null && c.getClientProperty(STARTS_CARD) != null)
			{
				card = card(CARD);
				content.add(card);
				content.add(Box.createVerticalStrut(7));
				card.add(c);
			}
			else if (card == null || c == null && part.getPreferredSize().height > 4
				|| c != null && c.getClientProperty(LOOSE) != null)
			{
				card = null;
				content.add(part);
			}
			else
			{
				card.add(part);
			}
		}
	}

	static JPanel title(String text)
	{
		JPanel panel = new JPanel(new BorderLayout());
		panel.setOpaque(false);
		panel.setBorder(BorderFactory.createCompoundBorder(
			BorderFactory.createEmptyBorder(0, 0, 5, 0),
			BorderFactory.createCompoundBorder(BorderFactory.createMatteBorder(0, 0, 1, 0, HOVER),
				BorderFactory.createEmptyBorder(0, 0, 4, 0))));
		JLabel label = new JLabel(text);
		label.setFont(FontManager.getRunescapeBoldFont());
		label.setForeground(ACCENT);
		panel.add(label, BorderLayout.WEST);
		panel.putClientProperty(STARTS_CARD, true);
		return panel;
	}

	/** A heading inside a card. */
	static JPanel subtitle(String text)
	{
		JPanel panel = title(text);
		panel.putClientProperty(STARTS_CARD, null);
		panel.setBorder(BorderFactory.createEmptyBorder(8, 0, 3, 0));
		return panel;
	}

	/** A heading inside a card with a "?" that explains it. */
	static JPanel subtitle(String text, String help)
	{
		JPanel panel = title(text, help);
		panel.putClientProperty(STARTS_CARD, null);
		panel.setBorder(BorderFactory.createEmptyBorder(0, 0, 3, 0));
		return panel;
	}

	static JLabel label(String text, Color colour)
	{
		JLabel label = new JLabel(text);
		label.setFont(FontManager.getRunescapeSmallFont());
		label.setForeground(colour);
		return label;
	}

	static JPanel line(String left, String right, Color rightColour)
	{
		JPanel panel = new JPanel(new BorderLayout(6, 0));
		panel.setOpaque(false);
		panel.setBorder(BorderFactory.createEmptyBorder(1, 0, 1, 0));
		panel.add(label(left, right.isEmpty() ? rightColour : MUTED), BorderLayout.CENTER);
		panel.add(label(right, rightColour), BorderLayout.EAST);
		return panel;
	}

	/** A line with the item's picture in front. */
	static JPanel item(String name, String right, Color rightColour)
	{
		JPanel panel = line(name, right, rightColour);
		JLabel picture = new JLabel();
		picture.setPreferredSize(new Dimension(36, 32)); // the size of an item picture
		picture.setHorizontalAlignment(SwingConstants.CENTER);
		icons.accept(picture, name);
		panel.add(picture, BorderLayout.WEST);
		return panel;
	}

	static JPanel columns(Color colour, String... cells)
	{
		boolean header = colour == ColorScheme.LIGHT_GRAY_COLOR;
		JPanel panel = new JPanel(new GridLayout(1, cells.length, 2, 0));
		panel.setOpaque(false);
		panel.setBorder(header
			? BorderFactory.createCompoundBorder(BorderFactory.createMatteBorder(0, 0, 1, 0, HOVER),
			BorderFactory.createEmptyBorder(0, 0, 2, 0))
			: BorderFactory.createEmptyBorder(1, 0, 1, 0));
		for (String cell : cells)
		{
			panel.add(label(cell, header ? MUTED : colour));
		}
		return panel;
	}

	static JPanel paragraph(String text)
	{
		JPanel panel = new JPanel(new BorderLayout());
		panel.setOpaque(false);
		panel.setBorder(BorderFactory.createEmptyBorder(2, 0, 5, 0));
		panel.add(label("<html><body style='width:140px'>" + text + "</body></html>", ColorScheme.LIGHT_GRAY_COLOR),
			BorderLayout.CENTER);
		return panel;
	}

	/** A name, a bar filled to the given share, and a figure. */
	static JPanel bar(String name, int nameWidth, double share, String value, Color colour)
	{
		JPanel panel = new JPanel(new BorderLayout(5, 0));
		panel.setOpaque(false);
		panel.setBorder(BorderFactory.createEmptyBorder(2, 0, 2, 0));
		JLabel left = label(name, ColorScheme.LIGHT_GRAY_COLOR);
		left.setPreferredSize(new Dimension(nameWidth, 14));
		JPanel track = new JPanel()
		{
			@Override
			protected void paintComponent(Graphics graphics)
			{
				Graphics2D g = (Graphics2D) graphics.create();
				g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
				int top = getHeight() / 2 - 3;
				g.setColor(TRACK);
				g.fillRoundRect(0, top, getWidth(), 7, 7, 7);
				if (share > 0)
				{
					g.setColor(colour);
					g.fillRoundRect(0, top, Math.max(4, (int) Math.round(getWidth() * Math.min(1, share))), 7, 7, 7);
				}
				g.dispose();
			}
		};
		track.setOpaque(false);
		JLabel right = label(value, Color.WHITE);
		right.setHorizontalAlignment(SwingConstants.RIGHT);
		panel.add(left, BorderLayout.WEST);
		panel.add(track, BorderLayout.CENTER);
		panel.add(right, BorderLayout.EAST);
		return panel;
	}

	/** One figure with its name under it. */
	static JPanel tile(String value, String name, Color colour)
	{
		Rounded tile = card(CARD);
		tile.setBorder(BorderFactory.createEmptyBorder(6, 2, 6, 2));
		JLabel big = new JLabel(value);
		big.setFont(FontManager.getRunescapeBoldFont());
		big.setForeground(colour);
		JLabel small = label(name, MUTED);
		big.setAlignmentX(Component.CENTER_ALIGNMENT);
		small.setAlignmentX(Component.CENTER_ALIGNMENT);
		tile.add(big);
		tile.add(small);
		return tile;
	}

	static JPanel tiles(JPanel... tiles)
	{
		JPanel grid = new JPanel(new GridLayout(0, 3, 5, 5));
		grid.setOpaque(false);
		grid.setBorder(BorderFactory.createEmptyBorder(0, 0, 7, 0));
		for (JPanel tile : tiles)
		{
			grid.add(tile);
		}
		return loose(grid);
	}

	/** The headline figure at the top of a view. */
	static JPanel headline(String name, String value, String under, Color colour)
	{
		Rounded card = card(CARD);
		card.stripe(colour);
		card.setBorder(BorderFactory.createEmptyBorder(7, 12, 8, 8));
		JLabel big = new JLabel(value)
		{
			@Override
			protected void paintComponent(Graphics graphics)
			{
				Graphics2D g = (Graphics2D) graphics.create();
				// smoothing and fractional spacing leave gaps in the doubled pixel font
				g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_OFF);
				g.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS, RenderingHints.VALUE_FRACTIONALMETRICS_OFF);
				super.paintComponent(g);
				g.dispose();
			}
		};
		Font bold = FontManager.getRunescapeBoldFont();
		// the pixel font stays sharp only at whole multiples of its size
		big.setFont(bold.deriveFont(bold.getSize2D() * 2));
		big.setForeground(colour);
		card.add(label(name, MUTED));
		card.add(big);
		card.add(label(under, ColorScheme.LIGHT_GRAY_COLOR));
		JPanel wrap = new JPanel(new BorderLayout());
		wrap.setOpaque(false);
		wrap.setBorder(BorderFactory.createEmptyBorder(0, 0, 7, 0));
		wrap.add(card);
		return loose(wrap);
	}

	static JLabel button(String text, Color colour, Runnable action)
	{
		return clickable(text, colour, RAISED, null, action);
	}

	static JLabel tab(String text, boolean chosen, Runnable action)
	{
		return clickable(text, chosen ? Color.WHITE : MUTED, chosen ? HOVER : CARD, chosen ? ACCENT : CARD, action);
	}

	private static JLabel clickable(String text, Color colour, Color fill, Color underline, Runnable action)
	{
		JLabel label = new JLabel(text, SwingConstants.CENTER);
		label.setFont(FontManager.getRunescapeSmallFont());
		label.setForeground(colour);
		label.setOpaque(true);
		label.setBackground(fill);
		label.setAlignmentX(Component.CENTER_ALIGNMENT);
		label.setMaximumSize(new Dimension(Integer.MAX_VALUE, 24));
		label.setBorder(underline == null ? BorderFactory.createEmptyBorder(5, 4, 5, 4)
			: BorderFactory.createCompoundBorder(BorderFactory.createMatteBorder(0, 0, 2, 0, underline),
			BorderFactory.createEmptyBorder(5, 2, 4, 2)));
		label.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
		label.addMouseListener(new MouseAdapter()
		{
			@Override
			public void mousePressed(MouseEvent e)
			{
				action.run();
			}

			@Override
			public void mouseEntered(MouseEvent e)
			{
				label.setBackground(HOVER);
			}

			@Override
			public void mouseExited(MouseEvent e)
			{
				label.setBackground(fill);
			}
		});
		return label;
	}

	/** One picture in a grid. */
	@Value
	static class Cell
	{
		String item;
		String caption;
		Color colour;
		String tip;
	}

	/** Shows this when the pointer rests on the component or anything in it. */
	static <T extends JComponent> T tip(T component, String text)
	{
		if (text != null)
		{
			component.setToolTipText(text);
			for (Component child : component.getComponents())
			{
				// a child with its own tip or its own clicks keeps them
				if (child instanceof JComponent && ((JComponent) child).getToolTipText() == null
					&& child.getMouseListeners().length == 0)
				{
					tip((JComponent) child, text);
				}
			}
		}
		return component;
	}

	/** A section title with the explanation tucked behind a question mark. */
	static JPanel title(String text, String help)
	{
		JPanel panel = title(text);
		JLabel mark = label("?", MUTED);
		mark.setBorder(BorderFactory.createEmptyBorder(0, 6, 0, 2));
		mark.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
		mark.setToolTipText("<html><body style='width:220px'>" + help + "</body></html>");
		panel.add(mark, BorderLayout.EAST);
		return panel;
	}

	/** Item pictures in rows, each with a few characters under it; the rest is on hover. */
	static JPanel grid(List<Cell> cells, int across)
	{
		JPanel grid = new JPanel(new GridLayout(0, across, 2, 4));
		grid.setOpaque(false);
		grid.setBorder(BorderFactory.createEmptyBorder(2, 0, 4, 0));
		for (Cell cell : cells)
		{
			JLabel picture = label(cell.getCaption(), cell.getColour());
			picture.setHorizontalAlignment(SwingConstants.CENTER);
			picture.setHorizontalTextPosition(SwingConstants.CENTER);
			picture.setVerticalTextPosition(SwingConstants.BOTTOM);
			picture.setIconTextGap(1);
			picture.setPreferredSize(new Dimension(38, 46));
			picture.setToolTipText(cell.getTip());
			icons.accept(picture, cell.getItem());
			grid.add(picture);
		}
		// keep the cells at their size when the last row is short
		for (int i = cells.size(); i % across != 0; i++)
		{
			grid.add(new JLabel());
		}
		return grid;
	}

	/** A picture, two short lines and, on the right, either a figure or buttons. */
	static JPanel row(String item, String name, String under, Color underColour, JComponent right, String help)
	{
		JPanel panel = new JPanel(new BorderLayout(5, 0));
		panel.setOpaque(false);
		panel.setBorder(BorderFactory.createEmptyBorder(1, 0, 3, 0));
		JLabel picture = new JLabel();
		picture.setPreferredSize(new Dimension(34, 32));
		picture.setHorizontalAlignment(SwingConstants.CENTER);
		icons.accept(picture, item);
		JPanel text = new JPanel(new GridLayout(2, 1));
		text.setOpaque(false);
		text.add(label(name, Color.WHITE));
		text.add(label(under, underColour));
		panel.add(picture, BorderLayout.WEST);
		panel.add(text, BorderLayout.CENTER);
		if (right != null)
		{
			panel.add(right, BorderLayout.EAST);
		}
		return tip(panel, help);
	}

	/** A small square button. */
	static JLabel mini(String text, Color colour, String help, Runnable action)
	{
		JLabel button = button(text, colour, action);
		button.setBorder(BorderFactory.createEmptyBorder(4, 5, 4, 5));
		button.setToolTipText(help);
		return button;
	}

	static JPanel strip(JComponent... buttons)
	{
		JPanel strip = new JPanel(new FlowLayout(FlowLayout.RIGHT, 2, 4));
		strip.setOpaque(false);
		for (JComponent button : buttons)
		{
			strip.add(button);
		}
		return strip;
	}

	/** Buttons sharing a row equally. */
	static JPanel across(JComponent... buttons)
	{
		JPanel row = new JPanel(new GridLayout(1, buttons.length, 2, 0));
		row.setOpaque(false);
		row.setBorder(BorderFactory.createEmptyBorder(2, 0, 2, 0));
		for (JComponent button : buttons)
		{
			row.add(button);
		}
		return row;
	}

	/** A large figure with a small name, for the few things worth reading at a glance. */
	static JPanel stat(String name, String value, Color colour, String help)
	{
		JPanel panel = new JPanel(new BorderLayout(6, 0));
		panel.setOpaque(false);
		panel.setBorder(BorderFactory.createEmptyBorder(2, 0, 2, 0));
		panel.add(label(name, ColorScheme.LIGHT_GRAY_COLOR), BorderLayout.CENTER);
		JLabel big = new JLabel(value);
		big.setFont(FontManager.getRunescapeBoldFont());
		big.setForeground(colour);
		panel.add(big, BorderLayout.EAST);
		return tip(panel, help);
	}

	/** How much of a cost your cash covers, with what is still missing. */
	static JPanel saving(long cash, long cost)
	{
		if (cash < 0)
		{
			return line("open your bank to see progress", "", MUTED);
		}
		double share = cost <= 0 ? 1 : Math.min(1, cash / (double) cost);
		boolean ready = share >= 1;
		JPanel bar = bar((int) Math.floor(share * 100) + "%", 30, share, ready ? "ready" : amount(cost - cash) + " left",
			ready ? TrackerPanel.KILL : TrackerPanel.GOLD);
		bar.setBorder(BorderFactory.createEmptyBorder(0, 0, 7, 0));
		return tip(bar, "Bank cash " + amount(cash) + " of " + amount(Math.max(0, cost)));
	}

	private static String amount(long value)
	{
		return value >= 1_000_000_000 ? String.format(java.util.Locale.ENGLISH, "%.2fB", value / 1_000_000_000.0)
			: TrackerPanel.gp(value);
	}

	/** Puts a game sprite on a label, where sprites are available. */
	static BiConsumer<JLabel, Integer> sprites = (label, sprite) ->
	{
	};

	/** A modifier's icon, with its initials until the picture arrives and its name on hover. */
	static JLabel modifier(String name, int sprite, boolean marked, String help)
	{
		JLabel label = label(name.substring(0, Math.min(2, name.length())), Color.WHITE);
		label.setHorizontalAlignment(SwingConstants.CENTER);
		label.setPreferredSize(new Dimension(22, 23));
		label.setBorder(BorderFactory.createMatteBorder(0, 0, 2, 0, marked ? ACCENT : new Color(0, true)));
		label.setToolTipText(help);
		if (sprite >= 0)
		{
			sprites.accept(label, sprite);
		}
		return label;
	}

	/** Small icons in rows. */
	static JPanel icons(List<JLabel> labels, int across)
	{
		JPanel grid = new JPanel(new GridLayout(0, across, 1, 1));
		grid.setOpaque(false);
		grid.setBorder(BorderFactory.createEmptyBorder(0, 0, 4, 0));
		labels.forEach(grid::add);
		for (int i = labels.size(); i % across != 0; i++)
		{
			grid.add(new JLabel());
		}
		return grid;
	}
}
