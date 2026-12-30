package com.builtbroken.mc.testing.gameview;

import com.intellij.execution.ExecutionException;
import com.intellij.execution.configurations.GeneralCommandLine;
import com.intellij.execution.filters.TextConsoleBuilderFactory;
import com.intellij.execution.process.KillableColoredProcessHandler;
import com.intellij.execution.process.ProcessHandler;
import com.intellij.execution.process.ProcessTerminatedListener;
import com.intellij.execution.ui.ConsoleView;
import com.intellij.execution.ui.ConsoleViewContentType;
import com.intellij.ide.util.PropertiesComponent;
import com.intellij.openapi.Disposable;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.util.Disposer;
import com.intellij.ui.OnePixelSplitter;
import com.intellij.ui.components.JBLabel;
import com.intellij.ui.components.JBTextField;
import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.io.File;
import java.util.Set;
import javax.swing.JButton;
import javax.swing.JPanel;
import javax.swing.Timer;

/**
 * The tool window content: controls, the game, and the console of a game
 * launched from here.
 */
class GameViewPanel extends JPanel implements Disposable
{

	private static final String TASK_KEY = "testkit.gameview.gradleTask";
	private static final String DEFAULT_TASK = "runClient";
	private static final int UPDATE_MILLIS = 50;
	private static final int TASK_FIELD_COLUMNS = 16;
	private static final float GAME_PROPORTION = 0.75f;

	private final transient Project project;
	private final transient GameWindowFinder finder;
	private final transient GameWindowEmbedder embedder;
	private final GameCanvas canvas;
	private final transient ConsoleView console;
	private final JBTextField taskField = new JBTextField(TASK_FIELD_COLUMNS);
	private final Timer timer = new Timer(UPDATE_MILLIS, event -> update());
	private transient ProcessHandler process;
	/**
	 * Game windows to skip while waiting for one to embed; null when not waiting.
	 */
	private transient Set<Long> ignoredWindows;

	GameViewPanel(Project project, WindowSystem windows)
	{
		super(new BorderLayout());
		this.project = project;
		finder = new GameWindowFinder(windows);
		embedder = new GameWindowEmbedder(windows);
		canvas = new GameCanvas(embedder);
		console = TextConsoleBuilderFactory.getInstance().createBuilder(project).getConsole();
		Disposer.register(this, console);

		final OnePixelSplitter splitter = new OnePixelSplitter(true, GAME_PROPORTION);
		final JPanel gameArea = new JPanel(new BorderLayout());
		gameArea.add(canvas, BorderLayout.CENTER);
		splitter.setFirstComponent(gameArea);
		splitter.setSecondComponent(console.getComponent());
		add(createControls(), BorderLayout.NORTH);
		add(splitter, BorderLayout.CENTER);
		timer.start();
	}

	@Override
	public void dispose()
	{
		timer.stop();
		embedder.release();
		stop();
	}

	private JPanel createControls()
	{
		taskField.setText(PropertiesComponent.getInstance(project).getValue(TASK_KEY, DEFAULT_TASK));
		final JPanel controls = new JPanel(new FlowLayout(FlowLayout.LEFT));
		controls.add(new JBLabel("Gradle task:"));
		controls.add(taskField);
		controls.add(button("Launch", this::launch));
		controls.add(button("Stop", this::stop));
		controls.add(button("Attach running", () -> ignoredWindows = Set.of()));
		controls.add(button("Pop out", this::popOut));
		return controls;
	}

	private static JButton button(String text, Runnable action)
	{
		final JButton button = new JButton(text);
		button.addActionListener(event -> action.run());
		return button;
	}

	private void launch()
	{
		if (process != null && !process.isProcessTerminated())
		{
			print("The game is already running.\n");
			return;
		}
		final String task = taskField.getText().trim();
		final File wrapper = new File(project.getBasePath(), "gradlew.bat");
		if (task.isEmpty() || !wrapper.isFile())
		{
			print("A Gradle task and " + wrapper + " are required.\n");
			return;
		}
		PropertiesComponent.getInstance(project).setValue(TASK_KEY, task, DEFAULT_TASK);

		// Without a daemon the game is a descendant of this process, so Stop can end
		// it.
		final GeneralCommandLine command = new GeneralCommandLine("cmd.exe", "/c", wrapper.getPath())
				.withWorkDirectory(project.getBasePath());
		command.addParameters(task.split("\\s+"));
		command.addParameter("--no-daemon");
		try
		{
			console.clear();
			ignoredWindows = finder.openWindows();
			process = new KillableColoredProcessHandler(command);
			ProcessTerminatedListener.attach(process);
			console.attachToProcess(process);
			process.startNotify();
		} catch (ExecutionException e)
		{
			ignoredWindows = null;
			print("Could not launch: " + e.getMessage() + "\n");
		}
	}

	private void stop()
	{
		ignoredWindows = null;
		if (process != null)
		{
			process.destroyProcess();
		}
	}

	private void popOut()
	{
		ignoredWindows = null;
		embedder.release();
	}

	private void update()
	{
		if (ignoredWindows != null)
		{
			final long window = finder.find(ignoredWindows);
			if (window != 0)
			{
				ignoredWindows = null;
				embedder.attach(window, canvas.handle());
			}
		}
		embedder.update();
	}

	private void print(String message)
	{
		console.print(message, ConsoleViewContentType.SYSTEM_OUTPUT);
	}
}
