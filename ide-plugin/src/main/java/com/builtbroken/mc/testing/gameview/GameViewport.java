package com.builtbroken.mc.testing.gameview;

import com.intellij.ui.components.JBScrollBar;
import java.awt.Adjustable;
import java.awt.BorderLayout;
import java.awt.GraphicsConfiguration;
import java.awt.event.ComponentAdapter;
import java.awt.event.ComponentEvent;
import java.awt.geom.AffineTransform;
import javax.swing.JPanel;
import javax.swing.JScrollBar;

/**
 * The game canvas with scrollbars for a game larger than it. The game is a
 * native window, which a scroll pane can not move, so the scrollbars move it
 * within the canvas instead. Their values are in physical pixels.
 */
class GameViewport extends JPanel
{

	private static final int SCROLL_STEP = 40;

	private final transient GameWindowEmbedder embedder;
	private final GameCanvas canvas;
	private final JScrollBar horizontal = new JBScrollBar(Adjustable.HORIZONTAL);
	private final JScrollBar vertical = new JBScrollBar(Adjustable.VERTICAL);

	GameViewport(GameWindowEmbedder embedder, GameCanvas canvas)
	{
		super(new BorderLayout());
		this.embedder = embedder;
		this.canvas = canvas;
		add(canvas, BorderLayout.CENTER);
		add(horizontal, BorderLayout.SOUTH);
		add(vertical, BorderLayout.EAST);
		for (JScrollBar bar : new JScrollBar[]
		{horizontal, vertical})
		{
			bar.setUnitIncrement(SCROLL_STEP);
			bar.setVisible(false);
			bar.addAdjustmentListener(event -> scroll());
		}
		addComponentListener(new ComponentAdapter()
		{
			@Override
			public void componentResized(ComponentEvent event)
			{
				refresh();
			}
		});
	}

	/** Call often. Keeps the scrollbars matched to the game and the view. */
	void refresh()
	{
		final GraphicsConfiguration configuration = getGraphicsConfiguration();
		final AffineTransform scale = configuration == null
				? new AffineTransform()
				: configuration.getDefaultTransform();
		final ScreenSize size = embedder.size();
		final boolean[] needed = embedder.isEmbedded()
				? size.overflows(physical(getWidth(), scale.getScaleX()), physical(getHeight(), scale.getScaleY()),
						physical(vertical.getPreferredSize().width, scale.getScaleX()))
				: new boolean[2];
		horizontal.setVisible(needed[0]);
		vertical.setVisible(needed[1]);
		range(horizontal, physical(canvas.getWidth(), scale.getScaleX()), size.width);
		range(vertical, physical(canvas.getHeight(), scale.getScaleY()), size.height);
		scroll();
		canvas.refresh();
	}

	private static int physical(int length, double scale)
	{
		return (int) Math.round(length * scale);
	}

	private static void range(JScrollBar bar, int visible, int total)
	{
		final int extent = Math.min(visible, total);
		bar.setValues(Math.min(bar.getValue(), total - extent), extent, 0, total);
		bar.setBlockIncrement(Math.max(extent, SCROLL_STEP));
	}

	private void scroll()
	{
		embedder.scrollTo(horizontal.getValue(), vertical.getValue());
		canvas.refresh();
	}
}
