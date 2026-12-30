package com.builtbroken.mc.testing.gameview;

import com.intellij.ide.util.PropertiesComponent;
import com.intellij.openapi.Disposable;
import com.intellij.openapi.components.Service;
import com.intellij.openapi.fileEditor.FileEditorManager;
import com.intellij.openapi.fileEditor.FileEditorOpenRequest;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.util.Disposer;
import com.intellij.openapi.wm.ToolWindow;
import com.intellij.openapi.wm.ToolWindowManager;
import com.intellij.ui.components.JBLabel;
import com.intellij.util.ui.WrapLayout;
import java.awt.BorderLayout;
import java.awt.FlowLayout;
import javax.swing.JButton;
import javax.swing.JPanel;

/**
 * Owns the single game view of a project and moves it between the tool window
 * and an editor tab. A game can only be embedded in one place.
 */
@Service(Service.Level.PROJECT)
final class GameViewService implements Disposable
{

	static final String TOOL_WINDOW_ID = "Minecraft";
	private static final String LOCATION_KEY = "testkit.gameview.location";

	private final Project project;
	private final GameViewFile file = new GameViewFile();
	private final JPanel toolWindowHolder = new JPanel(new BorderLayout());
	private final GameViewPanel panel;
	private OpenLocation location;

	GameViewService(Project project)
	{
		this.project = project;
		location = OpenLocation.EDITOR.name().equals(PropertiesComponent.getInstance(project).getValue(LOCATION_KEY))
				? OpenLocation.EDITOR
				: OpenLocation.TOOL_WINDOW;
		panel = new GameViewPanel(project, new Win32WindowSystem(), location, this::moveTo);
		Disposer.register(this, panel);
		fillToolWindow();
	}

	static GameViewService of(Project project)
	{
		return project.getService(GameViewService.class);
	}

	GameViewPanel panel()
	{
		return panel;
	}

	JPanel toolWindowHolder()
	{
		return toolWindowHolder;
	}

	OpenLocation location()
	{
		return location;
	}

	void openEditor()
	{
		FileEditorManager.getInstance(project).requestOpenFile(file, FileEditorOpenRequest.withFocus(true));
	}

	@Override
	public void dispose()
	{
		// The panel is disposed as a child of this service.
	}

	private void moveTo(OpenLocation target)
	{
		if (target == location)
		{
			return;
		}
		location = target;
		PropertiesComponent.getInstance(project).setValue(LOCATION_KEY, target.name());
		panel.showLocation(target);
		if (target == OpenLocation.EDITOR)
		{
			fillToolWindow();
			openEditor();
		} else
		{
			FileEditorManager.getInstance(project).closeFile(file);
			fillToolWindow();
			final ToolWindow toolWindow = ToolWindowManager.getInstance(project).getToolWindow(TOOL_WINDOW_ID);
			if (toolWindow != null)
			{
				toolWindow.activate(null);
			}
		}
	}

	private void fillToolWindow()
	{
		toolWindowHolder.removeAll();
		if (location == OpenLocation.TOOL_WINDOW)
		{
			toolWindowHolder.add(panel, BorderLayout.CENTER);
		} else
		{
			final JButton show = new JButton("Show editor tab");
			show.addActionListener(event -> openEditor());
			final JButton move = new JButton("Move here");
			move.addActionListener(event -> moveTo(OpenLocation.TOOL_WINDOW));
			final JPanel message = new JPanel(new WrapLayout(FlowLayout.LEFT));
			message.add(new JBLabel("The game view opens in an editor tab."));
			message.add(show);
			message.add(move);
			toolWindowHolder.add(message, BorderLayout.CENTER);
		}
		toolWindowHolder.revalidate();
		toolWindowHolder.repaint();
	}
}
