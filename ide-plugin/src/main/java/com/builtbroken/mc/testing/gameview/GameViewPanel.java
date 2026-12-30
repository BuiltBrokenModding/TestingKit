package com.builtbroken.mc.testing.gameview;

import com.intellij.execution.ExecutionListener;
import com.intellij.execution.ExecutionManager;
import com.intellij.execution.ProgramRunnerUtil;
import com.intellij.execution.RunManager;
import com.intellij.execution.RunManagerListener;
import com.intellij.execution.RunnerAndConfigurationSettings;
import com.intellij.execution.executors.DefaultRunExecutor;
import com.intellij.execution.filters.TextConsoleBuilderFactory;
import com.intellij.execution.process.ProcessHandler;
import com.intellij.execution.runners.ExecutionEnvironment;
import com.intellij.execution.ui.ConsoleView;
import com.intellij.execution.ui.ConsoleViewContentType;
import com.intellij.icons.AllIcons;
import com.intellij.ide.util.PropertiesComponent;
import com.intellij.openapi.Disposable;
import com.intellij.openapi.application.ApplicationManager;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.ui.JBPopupMenu;
import com.intellij.openapi.util.Disposer;
import com.intellij.ui.OnePixelSplitter;
import com.intellij.ui.SimpleListCellRenderer;
import com.intellij.ui.components.JBLabel;
import com.intellij.util.messages.MessageBusConnection;
import com.intellij.util.ui.WrapLayout;
import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JList;
import javax.swing.JMenuItem;
import javax.swing.JPanel;
import javax.swing.JPopupMenu;
import javax.swing.Timer;
import org.jetbrains.annotations.NotNull;

/**
 * The content of the game view: controls, the game, and the console of the game
 * started by the chosen run configuration.
 */
class GameViewPanel extends JPanel implements Disposable
{

	private static final String PROFILE_KEY = "testkit.gameview.runConfiguration";
	private static final String SIZE_KEY = "testkit.gameview.screenSize";
	private static final int UPDATE_MILLIS = 50;
	private static final float GAME_PROPORTION = 0.75f;

	private final transient Project project;
	private final transient GameWindowFinder finder;
	private final transient GameWindowEmbedder embedder;
	private final GameCanvas canvas;
	private final GameViewport viewport;
	private final transient ConsoleView console;
	private final JComboBox<RunnerAndConfigurationSettings> profiles = new JComboBox<>();
	private final JComboBox<OpenLocation> locations = new JComboBox<>(OpenLocation.values());
	private final JComboBox<ScreenSize> sizes = new JComboBox<>(ScreenSize.values());
	private final Timer timer = new Timer(UPDATE_MILLIS, event -> update());
	private transient ProcessHandler process;
	/** True between pressing Launch and the process starting. */
	private boolean launching;
	private boolean reloading;
	/**
	 * Game windows to skip while waiting for one to embed; null when not waiting.
	 */
	private transient Set<Long> ignoredWindows;

	GameViewPanel(Project project, WindowSystem windows, OpenLocation location, Consumer<OpenLocation> move)
	{
		super(new BorderLayout());
		this.project = project;
		finder = new GameWindowFinder(windows);
		embedder = new GameWindowEmbedder(windows);
		canvas = new GameCanvas(embedder);
		viewport = new GameViewport(embedder, canvas);
		console = TextConsoleBuilderFactory.getInstance().createBuilder(project).getConsole();
		Disposer.register(this, console);

		final OnePixelSplitter splitter = new OnePixelSplitter(true, GAME_PROPORTION);
		splitter.setFirstComponent(viewport);
		splitter.setSecondComponent(console.getComponent());
		add(createControls(location, move), BorderLayout.NORTH);
		add(splitter, BorderLayout.CENTER);
		listen();
		timer.start();
	}

	void showLocation(OpenLocation location)
	{
		locations.setSelectedItem(location);
	}

	@Override
	public void dispose()
	{
		timer.stop();
		embedder.release();
	}

	private JPanel createControls(OpenLocation location, Consumer<OpenLocation> move)
	{
		profiles.setRenderer(new SimpleListCellRenderer<>()
		{
			@Override
			public void customize(@NotNull JList<? extends RunnerAndConfigurationSettings> list,
					RunnerAndConfigurationSettings profile, int index, boolean selected, boolean hasFocus)
			{
				setText(profile == null ? "No run configurations" : profile.getName());
			}
		});
		profiles.addActionListener(event -> rememberProfile());
		reloadProfiles();
		locations.setSelectedItem(location);
		// Later, because moving the panel removes the combo box that fired the event.
		locations.addActionListener(event -> ApplicationManager.getApplication()
				.invokeLater(() -> move.accept((OpenLocation) locations.getSelectedItem())));

		sizes.setSelectedItem(ScreenSize.named(PropertiesComponent.getInstance(project).getValue(SIZE_KEY)));
		sizes.addActionListener(event -> chooseSize());
		chooseSize();

		final JPanel controls = new JPanel(new WrapLayout(FlowLayout.LEFT));
		controls.add(new JBLabel("Run:"));
		controls.add(profiles);
		controls.add(button("Launch", this::launch));
		controls.add(button("Stop", this::stop));
		controls.add(new JBLabel("Size:"));
		controls.add(sizes);
		controls.add(new JBLabel("Open in:"));
		controls.add(locations);
		controls.add(moreButton());
		return controls;
	}

	private static JButton button(String text, Runnable action)
	{
		final JButton button = new JButton(text);
		button.addActionListener(event -> action.run());
		return button;
	}

	private JButton moreButton()
	{
		final JButton button = new JButton(AllIcons.Actions.More);
		button.setToolTipText("More actions");
		// Built on each click, because the items depend on where the game is.
		button.addActionListener(event -> moreMenu().show(button, 0, button.getHeight()));
		return button;
	}

	private JPopupMenu moreMenu()
	{
		final JPopupMenu menu = new JBPopupMenu();
		menu.add(item("Attach running", () -> ignoredWindows = Set.of()));
		if (embedder.canDock())
		{
			menu.add(item("Dock back", this::dock));
		} else
		{
			menu.add(item("Pop out", this::popOut)).setEnabled(embedder.window() != 0);
		}
		return menu;
	}

	private static JMenuItem item(String text, Runnable action)
	{
		final JMenuItem item = new JMenuItem(text);
		item.addActionListener(event -> action.run());
		return item;
	}

	private void chooseSize()
	{
		final ScreenSize size = (ScreenSize) sizes.getSelectedItem();
		PropertiesComponent.getInstance(project).setValue(SIZE_KEY, size.name());
		embedder.setSize(size);
		viewport.refresh();
	}

	private void listen()
	{
		final MessageBusConnection bus = project.getMessageBus().connect(this);
		bus.subscribe(RunManagerListener.TOPIC, new RunManagerListener()
		{
			@Override
			public void runConfigurationAdded(@NotNull RunnerAndConfigurationSettings settings)
			{
				reloadProfilesLater();
			}

			@Override
			public void runConfigurationRemoved(@NotNull RunnerAndConfigurationSettings settings)
			{
				reloadProfilesLater();
			}

			@Override
			public void runConfigurationChanged(@NotNull RunnerAndConfigurationSettings settings)
			{
				reloadProfilesLater();
			}
		});
		bus.subscribe(ExecutionManager.EXECUTION_TOPIC, new ExecutionListener()
		{
			@Override
			public void processStarting(@NotNull String executorId, @NotNull ExecutionEnvironment environment,
					@NotNull ProcessHandler handler)
			{
				starting(environment, handler);
			}

			@Override
			public void processNotStarted(@NotNull String executorId, @NotNull ExecutionEnvironment environment)
			{
				if (isChosen(environment))
				{
					launching = false;
				}
			}

			@Override
			public void processTerminated(@NotNull String executorId, @NotNull ExecutionEnvironment environment,
					@NotNull ProcessHandler handler, int exitCode)
			{
				ApplicationManager.getApplication().invokeLater(() -> terminated(handler));
			}
		});
	}

	private void reloadProfilesLater()
	{
		ApplicationManager.getApplication().invokeLater(this::reloadProfiles, project.getDisposed());
	}

	private void reloadProfiles()
	{
		final RunManager manager = RunManager.getInstance(project);
		final List<RunnerAndConfigurationSettings> all = manager.getAllSettings();
		final RunnerAndConfigurationSettings selected = manager.getSelectedConfiguration();
		reloading = true;
		profiles.removeAllItems();
		all.forEach(profiles::addItem);
		profiles.setSelectedItem(RunProfileChoice.choose(all, RunnerAndConfigurationSettings::getUniqueID,
				RunnerAndConfigurationSettings::getName, PropertiesComponent.getInstance(project).getValue(PROFILE_KEY),
				selected == null ? null : selected.getUniqueID()));
		reloading = false;
	}

	private RunnerAndConfigurationSettings chosenProfile()
	{
		return (RunnerAndConfigurationSettings) profiles.getSelectedItem();
	}

	private void rememberProfile()
	{
		final RunnerAndConfigurationSettings profile = chosenProfile();
		if (!reloading && profile != null)
		{
			PropertiesComponent.getInstance(project).setValue(PROFILE_KEY, profile.getUniqueID());
		}
	}

	private boolean isChosen(ExecutionEnvironment environment)
	{
		final RunnerAndConfigurationSettings profile = chosenProfile();
		final RunnerAndConfigurationSettings started = environment.getRunnerAndConfigurationSettings();
		return profile != null && started != null && profile.getUniqueID().equals(started.getUniqueID());
	}

	private void launch()
	{
		final RunnerAndConfigurationSettings profile = chosenProfile();
		if (profile == null)
		{
			print("Create a run configuration that starts the client first.\n");
			return;
		}
		launching = true;
		ProgramRunnerUtil.executeConfiguration(profile, DefaultRunExecutor.getRunExecutorInstance());
	}

	// Also reached when the chosen configuration is run or debugged with the IDE's
	// own buttons. That is only embedded while the game view is on screen, so the
	// game is never hidden by surprise.
	private void starting(ExecutionEnvironment environment, ProcessHandler handler)
	{
		if (!isChosen(environment) || !(launching || canvas.isShowing()))
		{
			return;
		}
		launching = false;
		process = handler;
		ignoredWindows = finder.openWindows();
		console.clear();
		console.attachToProcess(handler);
	}

	private void terminated(ProcessHandler handler)
	{
		if (handler == process)
		{
			process = null;
			ignoredWindows = null;
		}
	}

	// Killing the process skips the game's shutdown, so the world is not saved and
	// Gradle reports the run as failed. That is left for a second press, or for
	// when there is no window yet.
	private void stop()
	{
		launching = false;
		ignoredWindows = null;
		if (embedder.requestClose())
		{
			print("Asked the game to close. Press Stop again to force it.\n");
		} else if (process != null)
		{
			process.destroyProcess();
		}
	}

	private void popOut()
	{
		ignoredWindows = null;
		embedder.popOut();
	}

	private void dock()
	{
		ignoredWindows = null;
		embedder.dock(canvas.handle());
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
		viewport.refresh();
	}

	private void print(String message)
	{
		console.print(message, ConsoleViewContentType.SYSTEM_OUTPUT);
	}
}
