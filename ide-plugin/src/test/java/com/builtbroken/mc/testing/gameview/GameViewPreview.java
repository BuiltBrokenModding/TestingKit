package com.builtbroken.mc.testing.gameview;

import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.util.Set;
import javax.swing.JFrame;
import javax.swing.SwingUtilities;
import javax.swing.Timer;

/**
 * Manual check: embeds a running game into a plain Swing window. Run with the
 * {@code preview} Gradle task.
 */
public class GameViewPreview
{

	public static void main(String[] args)
	{
		SwingUtilities.invokeLater(GameViewPreview::open);
	}

	private static void open()
	{
		final WindowSystem windows = new Win32WindowSystem();
		final GameWindowFinder finder = new GameWindowFinder(windows);
		final GameWindowEmbedder embedder = new GameWindowEmbedder(windows);
		final GameCanvas canvas = new GameCanvas(embedder);

		final JFrame frame = new JFrame("Game view preview");
		frame.add(canvas);
		frame.setBounds(50, 50, 1100, 700);
		frame.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
		frame.addWindowListener(new WindowAdapter()
		{
			@Override
			public void windowClosing(WindowEvent event)
			{
				embedder.release();
			}
		});
		frame.setVisible(true);

		new Timer(50, event ->
		{
			if (embedder.window() == 0)
			{
				final long window = finder.find(Set.of());
				if (window != 0)
				{
					embedder.attach(window, canvas.handle());
					System.out.println("Embedded window " + window);
				}
			}
			embedder.update();
		}).start();
	}
}
