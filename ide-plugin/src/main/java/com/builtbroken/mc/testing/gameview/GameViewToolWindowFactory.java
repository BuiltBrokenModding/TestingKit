package com.builtbroken.mc.testing.gameview;

import com.intellij.openapi.application.ApplicationManager;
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
		final GameViewService view = GameViewService.of(project);
		final Content content = ContentFactory.getInstance().createContent(view.toolWindowHolder(), "", false);
		toolWindow.getContentManager().addContent(content);
		if (view.location() == OpenLocation.EDITOR)
		{
			ApplicationManager.getApplication().invokeLater(view::openEditor, project.getDisposed());
		}
	}
}
