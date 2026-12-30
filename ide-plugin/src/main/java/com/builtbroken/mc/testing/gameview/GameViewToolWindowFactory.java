package com.builtbroken.mc.testing.gameview;

import com.intellij.openapi.project.DumbAware;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.util.SystemInfo;
import com.intellij.openapi.wm.ToolWindow;
import com.intellij.openapi.wm.ToolWindowFactory;
import com.intellij.ui.content.Content;
import com.intellij.ui.content.ContentFactory;
import org.jetbrains.annotations.NotNull;

public class GameViewToolWindowFactory implements ToolWindowFactory, DumbAware
{

	@Override
	public boolean shouldBeAvailable(@NotNull Project project)
	{
		return SystemInfo.isWindows;
	}

	@Override
	public void createToolWindowContent(@NotNull Project project, @NotNull ToolWindow toolWindow)
	{
		final GameViewPanel panel = new GameViewPanel(project, new Win32WindowSystem());
		final Content content = ContentFactory.getInstance().createContent(panel, "", false);
		content.setDisposer(panel);
		toolWindow.getContentManager().addContent(content);
	}
}
